package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretOrdersPacket;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** What an AI block holds: its owner, its orders, and the one base it runs (D768). It has no power of its own: it works on its base's. */
public class TurretAiBlockEntity extends BlockEntity implements MenuProvider, Clearable {
    /** What its screen says it is doing. */
    public static final int UNLINKED = 0, NO_TURRET = 1, STOPPED = 2, NO_POWER = 3, NO_ROUNDS = 4, WATCHING = 5, SHOOTING = 6, MANNED = 7, WRECKED = 8, HELD = 9;
    private static final int EVERY = 20;
    @Nullable
    private UUID owner;
    private String ownerName = "";
    private TurretOrders orders = new TurretOrders();
    @Nullable
    private BlockPos runs;
    /** The cables it lit. */
    private List<BlockPos> lit = List.of();
    private final ItemStackHandler upgrade = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            heard();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ModItems.WIRELESS_UPGRADE.get()) && !BspCore.isKit(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }
    };

    public TurretAiBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.TURRET_AI_ENTITY.get(), pos, state);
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
        setChanged();
        TurretLink.changed(player.level());
    }

    /** The owner, their team, and an admin in creative, as with the base (D751). Asked on the server. */
    public boolean mayUse(Player player) {
        return owner == null || player.isCreative() || owner.equals(player.getUUID())
                || player.getServer() != null && BspCore.sameTeam(player.getServer(), owner, player.getUUID());
    }

    /** Whether it runs a turret that stands: nothing but its owner's side breaks it then (D766). */
    public boolean guarded() {
        TurretBaseBlockEntity base = base();
        return base != null && base.standing(); // a wreck guards nothing (D778)
    }

    boolean guards(Player player) {
        return guarded() && !mayUse(player);
    }

    // ---- the base it runs

    /** Where the base stands that it runs, or null. */
    @Nullable
    public BlockPos runs() {
        return runs;
    }

    /** The base that answers to it. */
    @Nullable
    public TurretBaseBlockEntity base() {
        return level instanceof ServerLevel server && runs != null && server.isLoaded(runs) && server.getBlockEntity(runs) instanceof TurretBaseBlockEntity be && be.mind().ai() == this ? be : null;
    }

    /** A base asks to be run by it: it runs one alone, and only a base of its own owner or their team, so nobody turns a turret against its owner. */
    boolean claim(TurretBaseBlockEntity base) {
        if (!(level instanceof ServerLevel server) || !sides(server, base)) return false;
        BlockPos at = base.getBlockPos();
        boolean mounted = mounted(at, base);
        if (at.equals(runs)) return true;
        // a base set on it takes it from one on a cable, and nobody takes it from a base set on it
        boolean was = runs != null && server.isLoaded(runs) && server.getBlockEntity(runs) instanceof TurretBaseBlockEntity b && mounted(runs, b);
        if ((!mounted || was) && runs != null && server.isLoaded(runs) && server.getBlockEntity(runs) instanceof TurretBaseBlockEntity other && sides(server, other)
                && TurretLink.find(server, runs, other.mount().facing()).stream().anyMatch(f -> f.ai().equals(worldPosition))) return false;
        runs = at.immutable();
        setChanged();
        return true;
    }

    private boolean mounted(BlockPos at, TurretBaseBlockEntity base) {
        return at.relative(base.mount().facing().getOpposite()).equals(worldPosition);
    }

    private boolean sides(ServerLevel server, TurretBaseBlockEntity base) {
        return Objects.equals(owner, base.owner()) || owner != null && base.owner() != null && BspCore.sameTeam(server.getServer(), base.owner(), owner);
    }

    void letGo(BlockPos base) {
        if (!base.equals(runs)) return;
        runs = null;
        setChanged();
    }

    // ---- its upgrade

    /** Its one hollow, for a Wireless Upgrade. */
    public ItemStackHandler upgrade() {
        return upgrade;
    }

    public boolean wireless() {
        return upgrade.getStackInSlot(0).is(ModItems.WIRELESS_UPGRADE.get());
    }

    /** The upgrade went in or came out, or the block came into the world: its aerial and the list of those a Hub can hear follow. */
    private void heard() {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        TurretHubReach.wireless(server, worldPosition, wireless());
        BlockState s = getBlockState();
        if (s.getValue(TurretAiBlock.WIRELESS) != wireless()) server.setBlock(worldPosition, s.setValue(TurretAiBlock.WIRELESS, wireless()), 2);
    }

    public Component fit(ItemStack held) {
        if (wireless()) return TurretHubBlock.says("no_room", held.getHoverName());
        if (!upgrade.isItemValid(0, held)) return TurretHubBlock.says("not_here", held.getHoverName());
        Component name = held.getHoverName();
        upgrade.setStackInSlot(0, held.split(1));
        return TurretHubBlock.says("fitted", name);
    }

    public Component takeOut(Player player) {
        ItemStack out = upgrade.extractItem(0, 1, false);
        if (out.isEmpty()) return TurretHubBlock.says("nothing_in");
        Component name = out.getHoverName();
        ItemHandlerHelper.giveItemToPlayer(player, out);
        return TurretHubBlock.says("took", name);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) TurretHubReach.wireless(server, worldPosition, wireless());
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) TurretHubReach.wireless(server, worldPosition, false);
        super.setRemoved();
    }

    @Override
    public void clearContent() {
        upgrade.setStackInSlot(0, ItemStack.EMPTY);
    }

    /** From its screen: the player's own Wireless Upgrade goes in, or comes back to them. */
    @Nullable
    public Component upgrade(Player player, boolean in) {
        return TurretHubBlockEntity.move(upgrade, 0, ModItems.WIRELESS_UPGRADE.get(), player, in);
    }

    // ---- the orders

    /** Its orders. A caller that changes them says so with {@link #ordered}. */
    public TurretOrders orders() {
        return orders;
    }

    /** Takes over a copy of another's orders, names and all. */
    void copy(TurretOrders from) {
        orders = TurretOrders.load(from.save());
        ordered();
    }

    /** The orders changed: saved, and shown to everyone who has its screen open. */
    public void ordered() {
        setChanged();
        if (level instanceof ServerLevel server)
            for (ServerPlayer p : server.players()) if (p.containerMenu instanceof TurretAiMenu menu && menu.blockEntity() == this) TurretOrdersPacket.send(p, menu.containerId, orders);
    }

    // ---- what it shows

    /** One of the words above. */
    public int doing() {
        TurretBaseBlockEntity base = base();
        return base == null ? UNLINKED : doing(base, this);
    }

    /** What the turret of a base does: {@link #UNLINKED} for one that could shoot, but has no AI block to do so by itself. */
    static int doing(TurretBaseBlockEntity base, @Nullable TurretAiBlockEntity ai) {
        if (base.turret().isEmpty()) return NO_TURRET;
        TurretSheet s = base.mind().sheet();
        if (s == null || !base.standing()) return WRECKED;
        if (base.stopped() || ai != null && EmpStops.stopped(ai.level, ai.worldPosition)) return STOPPED;
        if (base.energy().getEnergyStored() < Math.max(1, s.energy())) return NO_POWER;
        if (base.roundsLeft() < s.rounds()) return NO_ROUNDS;
        return base.gun().gunner() != null ? MANNED : ai == null ? UNLINKED : base.held() ? HELD : base.mind().target() != null ? SHOOTING : WATCHING;
    }

    /** Whom its turret shoots at now. */
    @Nullable
    public LivingEntity target() {
        TurretBaseBlockEntity base = base();
        return base == null ? null : base.mind().target();
    }

    /** Once a second its lights, and those of the cable, take after what it does. */
    public void serverTick() {
        if (level != null && Math.floorMod(level.getGameTime() + worldPosition.hashCode(), EVERY) == 0) show();
    }

    public void show() {
        if (level == null || level.isClientSide || isRemoved()) return;
        TurretBaseBlockEntity base = base();
        TurretAiBlock.Light then = switch (doing()) {
            case UNLINKED -> TurretAiBlock.Light.UNLINKED;
            case SHOOTING -> TurretAiBlock.Light.SHOOT;
            case WATCHING, MANNED -> TurretAiBlock.Light.WATCH;
            default -> TurretAiBlock.Light.OFF;
        };
        List<BlockPos> cables = base == null ? List.of() : base.mind().cables();
        boolean other = getBlockState().getValue(TurretAiBlock.LIGHT) != then;
        if (other) level.setBlock(worldPosition, getBlockState().setValue(TurretAiBlock.LIGHT, then), 2);
        if (!other && cables.equals(lit)) return;
        for (BlockPos at : lit) if (!cables.contains(at)) light(at, TurretCableBlock.Light.OFF);
        for (BlockPos at : cables) light(at, then == TurretAiBlock.Light.SHOOT ? TurretCableBlock.Light.SHOOT : then == TurretAiBlock.Light.WATCH ? TurretCableBlock.Light.WATCH : TurretCableBlock.Light.OFF);
        lit = List.copyOf(cables);
        setChanged();
    }

    private void light(BlockPos at, TurretCableBlock.Light to) {
        if (level == null || !level.isLoaded(at)) return;
        BlockState s = level.getBlockState(at);
        if (s.is(ModBlocks.TURRET_CABLE.get()) && s.getValue(TurretCableBlock.LIGHT) != to) level.setBlock(at, s.setValue(TurretCableBlock.LIGHT, to), 2);
    }

    /** It is going: the cable goes dark. */
    void dark() {
        for (BlockPos at : lit) light(at, TurretCableBlock.Light.OFF);
        lit = List.of();
    }

    /** Told by {@link EmpStops} that an EMP has just stopped it: a stopped machine has no ticks to go dark in. */
    public void onStopped() {
        show();
    }

    // ---- saving

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.put("Orders", orders.save());
        tag.put("Upgrade", upgrade.serializeNBT());
        if (runs != null) tag.put("Runs", NbtUtils.writeBlockPos(runs));
        tag.putLongArray("Lit", lit.stream().mapToLong(BlockPos::asLong).toArray());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        orders = TurretOrders.load(tag.getCompound("Orders"));
        if (tag.contains("Upgrade")) upgrade.deserializeNBT(tag.getCompound("Upgrade"));
        runs = tag.contains("Runs") ? NbtUtils.readBlockPos(tag.getCompound("Runs")) : null;
        lit = java.util.Arrays.stream(tag.getLongArray("Lit")).mapToObj(BlockPos::of).toList();
        if (level instanceof ServerLevel server && !isRemoved()) TurretHubReach.wireless(server, worldPosition, wireless()); // filled where it stands, as by a clone
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_ai.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new TurretAiMenu(windowId, inventory, this);
    }
}
