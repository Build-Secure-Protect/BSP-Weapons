package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretHubReach.Way;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * What a Turret Controller Hub holds (D801 to D812): its owner, its charge, four hollows for upgrades, and the turrets assigned to
 * it, eight at most. It takes the turrets of its owner's side that its cable or its wireless reaches, the nearest first. A turret
 * answers to one Hub at a time. One that is out of reach for a while, its cable cut, its ground not loaded or the turret off its base, keeps its place until
 * another turret needs it. The Hub sends a turret neither rounds nor charge.
 */
public class TurretHubBlockEntity extends BlockEntity implements Clearable {
    /** Its hollows: the cage, the two sockets and the bay. */
    public static final int WIRELESS = 0, RADIUS = 1, RADII = 2, VOLLEY = 3, SLOTS = 4;
    /** Ticks between two draws of charge, which are also the soonest it looks again after a change, and between two looks unasked. */
    static final int EVERY = 20, SEARCH = 200;
    /** Ticks after a hit on one of its turrets that its lights still warn. */
    private static final int WARNS = 100;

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
    /** Whether it could pay its last draw. */
    private boolean on;
    /** What {@link TurretLink#joins} said at its last look; -1 asks for another. */
    private int changes = -1;
    private long search;
    /** Whether it has looked since it was loaded: until then it speaks for every turret it was saved with. */
    private boolean looked;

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
            return TurretHubBlock.says("took", name);
        }
        return TurretHubBlock.says("nothing_in");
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
        if (then != was) server.setBlock(worldPosition, then, 2);
    }

    /** Told by {@link EmpStops} that an EMP has just stopped it: a stopped machine has no ticks to go dark in. */
    public void onStopped() {
        show();
    }

    /** What it says when it is asked without an upgrade in the hand. */
    Component tells() {
        if (stopped()) return TurretHubBlock.says("emp_holds");
        long reached = turrets.stream().filter(t -> t.way() != Way.NONE).count();
        return TurretHubBlock.says(on ? "tells" : "no_power", reached, WeaponsConfig.HUB_TURRETS.get(), String.format(java.util.Locale.ROOT, "%,d", energy.getEnergyStored()));
    }

    // ---- going, moving, saving

    /** It is broken: its upgrades drop, and its turrets are free for another Hub. */
    void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < SLOTS; i++) if (has(i)) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), upgrades.getStackInSlot(i).copy());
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
        tag.putLongArray("Turrets", turrets.stream().mapToLong(t -> t.base().asLong()).toArray());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        if (tag.contains("Upgrades")) upgrades.deserializeNBT(tag.getCompound("Upgrades"));
        energy.set(tag.getInt("Energy"));
        on = tag.getBoolean("On");
        List<Assigned> was = new ArrayList<>();
        for (long at : tag.getLongArray("Turrets")) was.add(new Assigned(BlockPos.of(at), Way.NONE));
        turrets = List.copyOf(was);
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
