package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretHubShowPacket;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.TurretHubReach.Way;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

/**
 * What a Turret Controller Hub holds (D801 to D812): its owner, its charge, four hollows for upgrades, and the turrets assigned to
 * it, eight at most. It takes the turrets of its owner's side that its cable or its wireless reaches, the nearest first. A turret
 * answers to one Hub at a time. One that is out of reach for a while, its cable cut, its ground not loaded or the turret off its base, keeps its place until
 * another turret needs it. The Hub sends a turret neither rounds nor charge.
 */
public class TurretHubBlockEntity extends BlockEntity implements MenuProvider, Clearable {
    /** Its hollows: the cage, the two sockets and the bay. */
    public static final int WIRELESS = 0, RADIUS = 1, RADII = 2, VOLLEY = 3, SLOTS = 4;
    /** Ticks between two draws of charge, which are also the soonest it looks again after a change, and between two looks unasked. */
    static final int EVERY = 20, SEARCH = 200;
    /** Ticks after a hit on one of its turrets that its lights still warn. */
    private static final int WARNS = 100;
    /** How near a player is told what its pictures and levers show, in blocks: a little further than they are drawn moving. */
    public static final double SEEN = 20;
    /** Ticks between two words to them, between two looks at its turrets, and until the same is said again to one whose game may have missed it. */
    private static final int TELL = 2, LOOK = 10, AGAIN = 60;

    /** A turret assigned to it, by where its base stands, and how the Hub has it at present. */
    public record Assigned(BlockPos base, Way way) {
    }

    @Nullable
    private UUID owner;
    private String ownerName = "";
    private final ItemStackHandler upgrades = new ItemStackHandler(SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            changes = -1;
            told++;
            show();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(kind(slot)) && !BspCore.isKit(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }
    };
    private final MachineEnergy energy = new MachineEnergy(WeaponsConfig.HUB_CAPACITY.get(), WeaponsConfig.HUB_MAX_RECEIVE.get());
    private final LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energy);
    private List<Assigned> turrets = List.of();
    /** Those of its turrets it has hold their fire, and those that join in a volley, by where their bases stand. */
    private final Set<BlockPos> held = new HashSet<>(), marked = new HashSet<>();
    /** Goes up when an order has changed something, so that open screens show it at once. */
    private int told;
    /** Whether it could pay its last draw. */
    private boolean on;
    /** What {@link TurretLink#joins} said at its last look; -1 asks for another. */
    private int changes = -1;
    private long search;
    /** Whether it has looked since it was loaded: until then it speaks for every turret it was saved with. */
    private boolean looked;
    /** Whether its owner's side has turned its hum off. A client knows this much of it. */
    private boolean quiet;
    /** Goes up with each shot fired from it. */
    private int shots;
    private long clicked = Long.MIN_VALUE;

    /** What a player near by was last told of it, when, and whether they may use it. */
    private static final class Viewer {
        private TurretHubShow last;
        private long at;
        private boolean may;
    }

    private final Map<UUID, Viewer> viewers = new HashMap<>();
    /** Its turrets as its pictures show them, looked at twice a second while someone is there to see. */
    private List<TurretHubShow.Mark> marks = List.of();

    public TurretHubBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.TURRET_HUB_ENTITY.get(), pos, state);
        energy.onChange(this::setChanged);
    }

    // ---- whose it is

    @Nullable
    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void own(Player player) {
        owner = player.getUUID();
        ownerName = player.getGameProfile().getName();
        changes = -1;
        setChanged();
    }

    /** The owner, their team, and an admin in creative, as with a turret's base. Asked on the server. */
    public boolean mayUse(Player player) {
        return owner == null || player.isCreative() || owner.equals(player.getUUID())
                || player.getServer() != null && BspCore.sameTeam(player.getServer(), owner, player.getUUID());
    }

    /** Whether a turret is its owner's or their team's: no Hub takes another side's. */
    private boolean sides(ServerLevel server, TurretBaseBlockEntity base) {
        return Objects.equals(owner, base.owner()) || owner != null && base.owner() != null && BspCore.sameTeam(server.getServer(), base.owner(), owner);
    }

    // ---- its upgrades

    private static Item kind(int slot) {
        return slot == WIRELESS ? ModItems.WIRELESS_UPGRADE.get() : slot == VOLLEY ? ModItems.VOLLEY_UPGRADE.get() : ModItems.RADIUS_UPGRADE.get();
    }

    public static boolean isUpgrade(ItemStack stack) {
        return stack.is(ModItems.WIRELESS_UPGRADE.get()) || stack.is(ModItems.RADIUS_UPGRADE.get()) || stack.is(ModItems.VOLLEY_UPGRADE.get());
    }

    public ItemStackHandler upgrades() {
        return upgrades;
    }

    public boolean has(int slot) {
        return !upgrades.getStackInSlot(slot).isEmpty();
    }

    /** One upgrade of the stack goes into the first empty hollow it fits. */
    public Component fit(ItemStack held) {
        Component name = held.getHoverName();
        boolean fits = false;
        for (int i = 0; i < SLOTS; i++) {
            if (!upgrades.isItemValid(i, held)) continue;
            fits = true;
            if (has(i)) continue;
            upgrades.setStackInSlot(i, held.split(1));
            sound(ModSounds.HUB_FIT);
            return TurretHubBlock.says("fitted", name);
        }
        return TurretHubBlock.says(fits ? "no_room" : "not_here", name);
    }

    /** The last upgrade it has, by the order of its hollows, back to the player. */
    public Component takeOut(Player player) {
        for (int i = SLOTS - 1; i >= 0; i--) {
            ItemStack out = upgrades.extractItem(i, 1, false);
            if (out.isEmpty()) continue;
            Component name = out.getHoverName();
            ItemHandlerHelper.giveItemToPlayer(player, out);
            sound(ModSounds.HUB_FIT);
            return TurretHubBlock.says("took", name);
        }
        return TurretHubBlock.says("nothing_in");
    }

    /** From a screen: the player's own upgrade goes into this hollow, or comes back to them. */
    @Nullable
    public Component upgrade(Player player, int slot, boolean in) {
        if (!mayUse(player) || slot < 0 || slot >= SLOTS) return null;
        boolean was = has(slot);
        Component why = move(upgrades, slot, kind(slot), player, in);
        if (was != has(slot)) sound(ModSounds.HUB_FIT);
        return why;
    }

    /** One upgrade from the player's inventory into a hollow, or out of it back to the player; the reason it did not, or null. The caller asked whether they may. */
    @Nullable
    static Component move(ItemStackHandler hollows, int slot, Item kind, Player player, boolean in) {
        if (in == !hollows.getStackInSlot(slot).isEmpty()) return null; // as asked already: a second click before the first is answered
        if (!in) {
            ItemHandlerHelper.giveItemToPlayer(player, hollows.extractItem(slot, 1, false));
            return null;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack has = player.getInventory().getItem(i);
            if (has.isEmpty() || !hollows.isItemValid(slot, has)) continue;
            hollows.setStackInSlot(slot, has.split(1));
            player.getInventory().setChanged();
            return null;
        }
        return TurretHubBlock.says("none_carried", kind.getDescription());
    }

    // ---- its charge

    public MachineEnergy energy() {
        return energy;
    }

    /** What it draws a tick: its own, and a share for each turret it has wirelessly. */
    public int draw() {
        int n = 0;
        for (Assigned t : turrets) if (t.way() == Way.WIRELESS) n++;
        return WeaponsConfig.HUB_CHARGE.get() + n * WeaponsConfig.HUB_WIRELESS_CHARGE.get();
    }

    public boolean stopped() {
        return EmpStops.stopped(level, worldPosition);
    }

    /** Whether it works: it has its charge, and no EMP holds it. */
    public boolean works() {
        return on && !stopped();
    }

    // ---- its turrets

    /** How far it reaches without cable, in blocks; 0 without a Wireless Upgrade. */
    public int wirelessReach() {
        if (!has(WIRELESS)) return 0;
        int n = 0;
        for (int i = 0; i < RADII; i++) if (has(RADIUS + i)) n++;
        return WeaponsConfig.HUB_WIRELESS_REACH.get() + n * WeaponsConfig.HUB_RADIUS_REACH.get();
    }

    /** The turrets assigned to it, those out of reach among them. */
    public List<Assigned> turrets() {
        return turrets;
    }

    /** The turret there, if the Hub works and has it in reach; null else, and then nobody commands it from here. */
    @Nullable
    public TurretBaseBlockEntity controls(BlockPos base) {
        if (!works() || !(level instanceof ServerLevel server)) return null;
        for (Assigned t : turrets) if (t.way() != Way.NONE && t.base().equals(base)) return mine(server, base);
        return null;
    }

    // ---- its orders. Each goes through controls: what the Hub does not have, it does not command

    /** The turret there, if this player may command it from here. */
    @Nullable
    TurretBaseBlockEntity commands(Player player, BlockPos base) {
        TurretBaseBlockEntity it = mayUse(player) ? controls(base) : null;
        return it != null && it.mayUse(player) ? it : null;
    }

    /** The AI block that runs the turret there, if this player may order it from here. */
    @Nullable
    TurretAiBlockEntity trays(Player player, BlockPos base) {
        TurretBaseBlockEntity it = commands(player, base);
        TurretAiBlockEntity ai = it == null ? null : it.mind().ai();
        return ai != null && ai.mayUse(player) ? ai : null;
    }

    private Component refused(Player player, BlockPos base) {
        return TurretHubBlock.says(commands(player, base) == null ? "no_answer" : "no_ai");
    }

    /** Whether it has the turret there hold its fire, and can. Just loaded, it has not looked yet what it reaches, and its orders stand until it has. */
    boolean holds(BlockPos base) {
        return held.contains(base) && (looked ? controls(base) != null : works() && level instanceof ServerLevel server && mine(server, base) != null);
    }

    /** Whether the turret there joins in a volley: marked for it, in reach, and the upgrade in its bay. */
    public boolean volleys(BlockPos base) {
        return has(VOLLEY) && marked.contains(base) && controls(base) != null;
    }

    /** Has a turret hold its fire or lets it shoot again. Only one that shoots by itself has any to hold. */
    @Nullable
    public Component hold(Player player, BlockPos base, boolean on) {
        if (trays(player, base) == null) return refused(player, base);
        order(held, base, on);
        return null;
    }

    /** The same for every turret it commands. */
    public void holdAll(Player player, boolean on) {
        for (Assigned t : turrets) if (trays(player, t.base()) != null) order(held, t.base(), on);
    }

    @Nullable
    public Component mark(Player player, BlockPos base, boolean on) {
        if (commands(player, base) == null) return refused(player, base);
        if (!has(VOLLEY)) return TurretHubBlock.says("no_volley");
        order(marked, base, on);
        return null;
    }

    /** Gives a player at its screen the controls of a turret; with none open, they stay as they are. */
    @Nullable
    public Component take(ServerPlayer player, BlockPos base) {
        TurretBaseBlockEntity it = commands(player, base);
        if (it == null) return refused(player, base);
        Component why = it.gun().take(player, this);
        if (why == null) {
            sound(ModSounds.HUB_TAKE, player);
            player.closeContainer();
        }
        return why;
    }

    /** The turrets that fire along with the one this player fires from here. */
    public List<BlockPos> along(Player player) {
        List<BlockPos> all = new ArrayList<>();
        if (level instanceof ServerLevel server) for (Assigned t : turrets) if (server.isLoaded(t.base()) && server.getBlockEntity(t.base()) instanceof TurretBaseBlockEntity it && it.gun().follows(player)) all.add(t.base());
        return all;
    }

    private void order(Set<BlockPos> of, BlockPos base, boolean on) {
        if (!(on ? of.add(base.immutable()) : of.remove(base))) return;
        told++;
        click();
        setChanged();
    }

    @Nullable
    public Component rename(Player player, BlockPos base, String name) {
        TurretBaseBlockEntity it = commands(player, base);
        if (it == null) return refused(player, base);
        it.name(name);
        told++;
        click();
        return null;
    }

    /** Gives one turret's AI settings to others; those it does not command, or that have no AI block, are passed over. */
    @Nullable
    public Component copy(Player player, BlockPos from, List<BlockPos> to) {
        TurretAiBlockEntity its = trays(player, from);
        if (its == null) return refused(player, from);
        for (BlockPos at : to) {
            TurretAiBlockEntity ai = trays(player, at);
            if (ai == null || ai == its) continue;
            ai.copy(its.orders());
            click();
        }
        return null;
    }

    /** Opens the AI settings of one of its turrets, for as long as the Hub has it. */
    @Nullable
    public Component openTrays(ServerPlayer player, BlockPos base) {
        TurretAiBlockEntity ai = trays(player, base);
        if (ai == null) return refused(player, base);
        NetworkHooks.openScreen(player, new SimpleMenuProvider((window, inventory, p) -> new TurretAiMenu(window, inventory, ai, this), ai.getDisplayName()), buf -> TurretAiMenu.write(buf, ai, this));
        return null;
    }

    /** What its screen shows of it now. */
    TurretHubView view(ServerLevel server) {
        List<TurretHubView.Row> rows = new ArrayList<>();
        for (Assigned t : turrets) {
            TurretBaseBlockEntity base = mine(server, t.base());
            int away = (int) Math.round(Math.sqrt(t.base().distSqr(worldPosition)));
            boolean on = held.contains(t.base()), in = marked.contains(t.base());
            if (base == null) {
                rows.add(new TurretHubView.Row(t.base(), Way.NONE, away, TurretHubView.OUT, false, on, in, false, "", 0, 0, 0, 0, ItemStack.EMPTY));
                continue;
            }
            TurretAiBlockEntity ai = base.mind().ai();
            TurretSheet s = base.mind().sheet();
            int whole = s == null ? 0 : (int) Math.round(s.get(com.mrgregles.bsp_weapons.parts.Stat.HEALTH));
            rows.add(new TurretHubView.Row(t.base(), t.way(), away, t.way() == Way.NONE ? TurretHubView.OUT : TurretAiBlockEntity.doing(base, ai), ai != null, on, in,
                    !base.turret().isEmpty() && base.health().calm() < WARNS, base.name(), (int) Math.ceil(base.health().left() * whole), whole, base.roundsLeft(), base.energy().getEnergyStored() / 1000, base.turret()));
        }
        int fitted = 0;
        for (int i = 0; i < SLOTS; i++) if (has(i)) fitted |= 1 << i;
        return new TurretHubView(works(), stopped(), works() && fights(server), quiet, draw(), wirelessReach(), fitted, List.copyOf(rows));
    }

    int told() {
        return told;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_hub.title");
    }

    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        TurretHubMenu menu = new TurretHubMenu(windowId, this);
        if (player instanceof ServerPlayer sp) menu.by(sp);
        return menu;
    }

    /** The base there, if it is loaded, of its owner's side and assigned to it. */
    @Nullable
    private TurretBaseBlockEntity mine(ServerLevel server, BlockPos at) {
        return server.isLoaded(at) && server.getBlockEntity(at) instanceof TurretBaseBlockEntity base && worldPosition.equals(base.hub()) && sides(server, base) ? base : null;
    }

    /** Whether it keeps a turret from other Hubs. */
    private boolean keeps(BlockPos base) {
        for (Assigned t : turrets) if (t.base().equals(base)) return !looked || t.way() != Way.NONE;
        return false;
    }

    /** Whether a base may be assigned to it: to no Hub yet, or to one that is gone or has it out of reach. A Hub on ground not loaded keeps its turrets. */
    private boolean free(ServerLevel server, TurretBaseBlockEntity base) {
        BlockPos hub = base.hub();
        if (hub == null || hub.equals(worldPosition)) return true;
        return server.isLoaded(hub) && !(server.getBlockEntity(hub) instanceof TurretHubBlockEntity other && other.keeps(base.getBlockPos()));
    }

    /** Looks at what it reaches, and sets its list to it. */
    public void look(ServerLevel server) {
        changes = TurretLink.joins(server);
        search = server.getGameTime() + SEARCH;
        Map<BlockPos, Way> reach = TurretHubReach.find(server, worldPosition, getBlockState().getValue(TurretHubBlock.FACING), WeaponsConfig.HUB_CABLE_REACH.get(), wirelessReach(), TurretHubReach.MOST_CABLES);
        List<Assigned> now = new ArrayList<>();
        for (Assigned t : turrets) if (!server.isLoaded(t.base()) || mine(server, t.base()) != null) now.add(new Assigned(t.base(), stands(server, t.base()) ? reach.getOrDefault(t.base(), Way.NONE) : Way.NONE));
        int most = WeaponsConfig.HUB_TURRETS.get();
        while (now.size() > most) let(server, now.remove(now.size() - 1));
        for (Map.Entry<BlockPos, Way> e : reach.entrySet()) {
            BlockPos at = e.getKey();
            if (now.stream().anyMatch(t -> t.base().equals(at)) || !(server.getBlockEntity(at) instanceof TurretBaseBlockEntity base) || base.turret().isEmpty() || !sides(server, base) || !free(server, base)) continue;
            Assigned it = new Assigned(at.immutable(), e.getValue());
            if (now.size() < most) now.add(it);
            else {
                int out = -1;
                for (int i = 0; i < now.size() && out < 0; i++) if (now.get(i).way() == Way.NONE) out = i;
                if (out < 0) break; // all its places are taken by turrets in reach
                let(server, now.set(out, it));
            }
            base.assign(worldPosition);
        }
        looked = true;
        if (now.equals(turrets)) return;
        turrets = List.copyOf(now);
        for (Set<BlockPos> of : List.of(held, marked)) of.removeIf(at -> turrets.stream().noneMatch(t -> t.base().equals(at)));
        setChanged();
    }

    /** Whether a turret, sound or wrecked, is on the base there. A base without one keeps its place only until another turret needs it. */
    private static boolean stands(ServerLevel server, BlockPos at) {
        return server.isLoaded(at) && server.getBlockEntity(at) instanceof TurretBaseBlockEntity base && !base.turret().isEmpty();
    }

    private void let(ServerLevel server, Assigned t) {
        TurretBaseBlockEntity base = mine(server, t.base());
        if (base != null) base.assign(null);
    }

    // ---- its tick

    /** Once a second it pays for the next, and looks for turrets if anything changed. */
    public void serverTick() {
        if (level instanceof ServerLevel shown) tell(shown);
        if (!(level instanceof ServerLevel server) || Math.floorMod(server.getGameTime() + worldPosition.hashCode(), EVERY) != 0 || stopped()) return;
        if (changes != TurretLink.joins(server) || server.getGameTime() >= search || search > server.getGameTime() + SEARCH) look(server);
        int cost = draw() * EVERY;
        on = energy.getEnergyStored() >= cost;
        if (on && cost > 0) energy.spend(cost);
        show();
    }

    /** Whether one of the turrets it has shoots at someone, or was hit a moment ago. */
    private boolean fights(ServerLevel server) {
        for (Assigned t : turrets) {
            TurretBaseBlockEntity base = controls(t.base());
            if (base != null && (base.mind().target() != null || base.health().calm() < WARNS)) return true;
        }
        return false;
    }

    /** Its lights and its hollows take after what it does and holds. */
    void show() {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        BlockState was = getBlockState();
        if (!was.is(ModBlocks.TURRET_HUB.get())) return;
        BlockState then = was.setValue(TurretHubBlock.LIGHT, !works() ? TurretHubBlock.Light.OFF : fights(server) ? TurretHubBlock.Light.SHOOT : TurretHubBlock.Light.WATCH)
                .setValue(TurretHubBlock.WIRELESS, has(WIRELESS)).setValue(TurretHubBlock.RADIUS_1, has(RADIUS)).setValue(TurretHubBlock.RADIUS_2, has(RADIUS + 1)).setValue(TurretHubBlock.VOLLEY, has(VOLLEY));
        if (then == was) return;
        server.setBlock(worldPosition, then, 2);
        boolean lit = then.getValue(TurretHubBlock.LIGHT) != TurretHubBlock.Light.OFF;
        if (lit != (was.getValue(TurretHubBlock.LIGHT) != TurretHubBlock.Light.OFF)) sound(lit ? ModSounds.HUB_ON : ModSounds.HUB_OFF);
    }

    // ---- what is heard and seen of it by those who stand near

    private void sound(RegistryObject<SoundEvent> sound) {
        sound(sound, null);
    }

    /** Heard at the console by all but {@code gunner}, whose ears are at a turret: their own game plays it to them. */
    void sound(RegistryObject<SoundEvent> sound, @Nullable Player gunner) {
        if (level != null) level.playSound(gunner, worldPosition, sound.get(), SoundSource.BLOCKS, 1, 1);
    }

    /** An order given at it is heard, and several at once are heard as one. */
    private void click() {
        if (level == null || level.getGameTime() == clicked) return;
        clicked = level.getGameTime();
        sound(ModSounds.HUB_ORDER);
    }

    public boolean quiet() {
        return quiet;
    }

    /** Turns its hum on or off for everyone who stands near it. */
    public void hum(Player player, boolean on) {
        if (!mayUse(player) || quiet != on) return;
        quiet = !on;
        told++;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    /** A turret was fired from here. */
    void fired() {
        shots = shots + 1 & 255;
    }

    /** Tells those who stand near what its pictures and levers show each of them, when that is another thing than they know. */
    private void tell(ServerLevel server) {
        long now = server.getGameTime();
        if (Math.floorMod(now + worldPosition.hashCode(), TELL) != 0) return;
        Vec3 here = Vec3.atCenterOf(worldPosition);
        List<ServerPlayer> near = null;
        for (ServerPlayer p : server.players()) if (p.position().distanceToSqr(here) <= SEEN * SEEN) (near == null ? near = new ArrayList<>() : near).add(p);
        if (near == null) {
            viewers.clear();
            return;
        }
        boolean look = Math.floorMod(now + worldPosition.hashCode(), LOOK) == 0, fresh = viewers.isEmpty(), any = false;
        Set<UUID> there = new HashSet<>();
        for (ServerPlayer p : near) {
            there.add(p.getUUID());
            Viewer v = viewers.computeIfAbsent(p.getUUID(), id -> new Viewer());
            if (look || v.last == null) v.may = mayUse(p);
            any |= v.may;
        }
        viewers.keySet().retainAll(there);
        if (any && (look || fresh || marks.size() != turrets.size())) marks = marks(server);
        TurretGun gun = gun(server);
        for (ServerPlayer p : near) {
            Viewer v = viewers.get(p.getUUID());
            TurretHubShow show = show(gun, v.may);
            if (show.equals(v.last) && now - v.at < AGAIN && now >= v.at) continue;
            v.last = show;
            v.at = now;
            TurretHubShowPacket.send(p, worldPosition, show);
        }
    }

    /** The gun fired from here: the one its gunner looks from. */
    @Nullable
    private TurretGun gun(ServerLevel server) {
        for (Assigned t : turrets) {
            TurretBaseBlockEntity base = mine(server, t.base());
            if (base != null && base.gun().hub() == this && !base.gun().along()) return base.gun();
        }
        return null;
    }

    private TurretHubShow show(@Nullable TurretGun gun, boolean may) {
        Player p = gun == null || level == null || gun.gunner() == null ? null : level.getPlayerByUUID(gun.gunner());
        return new TurretHubShow(p == null ? -1 : p.getId(), shots, p != null && gun.inVolley(), may ? marks : null);
    }

    /** What this player was last told its pictures and levers show; null for one who is not near. */
    @Nullable
    public TurretHubShow shown(Player player) {
        Viewer v = viewers.get(player.getUUID());
        return v == null ? null : v.last;
    }

    private List<TurretHubShow.Mark> marks(ServerLevel server) {
        List<TurretHubShow.Mark> all = new ArrayList<>();
        for (Assigned t : turrets) {
            TurretBaseBlockEntity base = controls(t.base());
            TurretSpec spec = base == null || base.turret().isEmpty() ? null : TurretItem.specOf(base.turret());
            if (spec == null) {
                all.add(new TurretHubShow.Mark(t.base(), 0, 0, 0, false, true, null));
                continue;
            }
            Vec3 way = TurretAim.way(base.mount(), base.gun().pose());
            boolean rounds = TurretLook.firesRounds(spec) || TurretLook.lobs(spec);
            double left = base.health().left(), supply = rounds ? base.roundsLeft() / (double) TurretLook.racks(spec) : (double) base.energy().getEnergyStored() / Math.max(1, base.energy().getMaxEnergyStored());
            var foe = base.mind().target();
            all.add(new TurretHubShow.Mark(t.base(), (int) Math.round(Math.atan2(-way.x, way.z) / (2 * Math.PI) * 256) & 255, left <= 0 ? 0 : Math.max(1, (int) Math.round(Math.min(1, left) * 100)),
                    (int) Math.round(Math.max(0, Math.min(1, supply)) * 100), rounds, false, foe == null ? null : foe.blockPosition()));
        }
        return List.copyOf(all);
    }

    /** A client is told whether it hums, and nothing else of what is saved: the rest of it is its owner's. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Quiet", quiet);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        quiet = tag.getBoolean("Quiet");
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() != null) handleUpdateTag(packet.getTag());
    }

    /** On a client: what its pictures and levers show this player, and when that last came. */
    private TurretHubShow seen = TurretHubShow.NOTHING;

    public TurretHubShow seen() {
        return seen;
    }

    public void seen(TurretHubShow show) {
        seen = show;
    }

    /** All its spaces: it is drawn while any of them is in view. */
    @Override
    public AABB getRenderBoundingBox() {
        Direction.Axis along = getBlockState().hasProperty(TurretHubBlock.FACING) ? getBlockState().getValue(TurretHubBlock.FACING).getClockWise().getAxis() : Direction.Axis.X;
        return new AABB(worldPosition).inflate(along == Direction.Axis.X ? 1 : 0, 0, along == Direction.Axis.Z ? 1 : 0).expandTowards(0, 1, 0);
    }

    /** Told by {@link EmpStops} that an EMP has just stopped it: a stopped machine has no ticks to go dark in. */
    public void onStopped() {
        show();
    }

    // ---- going, moving, saving

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) TurretHubReach.hub(server, worldPosition, true);
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) TurretHubReach.hub(server, worldPosition, false);
        super.setRemoved();
    }

    /** It is broken: its upgrades drop, and its turrets are free for another Hub. */
    void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < SLOTS; i++) if (has(i)) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), upgrades.getStackInSlot(i));
        if (level instanceof ServerLevel server) for (Assigned t : turrets) let(server, t);
    }

    /** Empties it without dropping anything, for what replaces the block having copied it. */
    @Override
    public void clearContent() {
        for (int i = 0; i < SLOTS; i++) upgrades.setStackInSlot(i, ItemStack.EMPTY);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.put("Upgrades", upgrades.serializeNBT());
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putBoolean("On", on);
        tag.putBoolean("Quiet", quiet);
        tag.putLongArray("Turrets", turrets.stream().mapToLong(t -> t.base().asLong()).toArray());
        tag.putLongArray("Held", held.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLongArray("Volley", marked.stream().mapToLong(BlockPos::asLong).toArray());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        if (tag.contains("Upgrades")) upgrades.deserializeNBT(tag.getCompound("Upgrades"));
        energy.set(tag.getInt("Energy"));
        on = tag.getBoolean("On");
        quiet = tag.getBoolean("Quiet");
        List<Assigned> was = new ArrayList<>();
        for (long at : tag.getLongArray("Turrets")) was.add(new Assigned(BlockPos.of(at), Way.NONE));
        turrets = List.copyOf(was);
        held.clear();
        marked.clear();
        for (long at : tag.getLongArray("Held")) held.add(BlockPos.of(at));
        for (long at : tag.getLongArray("Volley")) marked.add(BlockPos.of(at));
        looked = false;
        changes = -1;
    }

    // ---- cables

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        return cap == ForgeCapabilities.ENERGY && !isRemoved() ? energyCap.cast() : super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }
}
