package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** What a turret's base holds: its owner, eight stacks of Turret Rounds, its charge and the turret set on it. Pipes put rounds in from any side and take none out; cables only fill it. */
public class TurretBaseBlockEntity extends BlockEntity implements MenuProvider, Clearable {
    public static final int RACK = 8;
    /** The operations of the screen's two keys, by packet number. */
    public static final int OP_TURN = 0, OP_LIFT = 1;
    private static final int EVERY = 20;
    private final ItemStackHandler rounds = new ItemStackHandler(RACK) {
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return stack.is(ModItems.TURRET_ROUND.get()) && !BspCore.isKit(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    /** The rack as a pipe sees it: in, never out. */
    private final IItemHandler piped = new IItemHandler() {
        @Override
        public int getSlots() {
            return rounds.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return rounds.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return rounds.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return rounds.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return rounds.isItemValid(slot, stack);
        }
    };
    private final MachineEnergy energy = new MachineEnergy(WeaponsConfig.TURRET_BASE_CAPACITY.get(), WeaponsConfig.TURRET_BASE_MAX_RECEIVE.get());
    private LazyOptional<MachineEnergy> energyCap = LazyOptional.of(() -> energy);
    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> piped);
    private ItemStack turret = ItemStack.EMPTY;
    /** Whoever placed it; null for one no player placed, which anyone may use. */
    @Nullable
    private UUID owner;
    private String ownerName = "";
    private final TurretGun gun = new TurretGun(this);
    private final TurretMind mind = new TurretMind(this);
    private int lastStep = -1;
    /** Until when a client last heard an EMP holds it. */
    private long stoppedUntil;

    public TurretBaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.TURRET_BASE_ENTITY.get(), pos, state);
        energy.onChange(this::energyChanged);
    }

    public ItemStackHandler rounds() {
        return rounds;
    }

    public MachineEnergy energy() {
        return energy;
    }

    /** The gun of the turret standing here, and who fires it. */
    public TurretGun gun() {
        return gun;
    }

    /** What works the turret with nobody at its controls, where its base is joined to an AI block. */
    public TurretMind mind() {
        return mind;
    }

    /** The rounds in all its stacks. */
    public int roundsLeft() {
        int n = 0;
        for (int i = 0; i < rounds.getSlots(); i++) n += rounds.getStackInSlot(i).getCount();
        return n;
    }

    /** Takes rounds for a shot, from the last stack back. */
    void spendRounds(int n) {
        for (int i = rounds.getSlots() - 1; i >= 0 && n > 0; i--) n -= rounds.extractItem(i, n, false).getCount();
    }

    /** The turret standing here, or an empty stack. Never to be changed by the caller. */
    public ItemStack turret() {
        return turret;
    }

    public TurretMount mount() {
        return TurretBaseBlock.mount(getBlockState());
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
        sync();
    }

    /** Whether this player may open, load, turn and unload it (D751): the owner, their team, and an admin in creative. Asked on the server. */
    public boolean mayUse(Player player) {
        return owner == null || player.isCreative() || owner.equals(player.getUUID())
                || player.getServer() != null && BspCore.sameTeam(player.getServer(), owner, player.getUUID());
    }

    /** Whether the turret standing here keeps this player from mining it (D752); a client cannot tell, so it is only ever the server that says so. */
    boolean guards(Player player) {
        return level != null && !level.isClientSide && !turret.isEmpty() && !mayUse(player);
    }

    /** Tells a player who starts to mine a guarded base or turret why they get nowhere. */
    void warn(Player player) {
        if (guards(player)) player.displayClientMessage(TurretBaseBlock.says("shoot_it"), true);
    }

    /** The last word on any breaking by a player, a weapon's too, which goes by this event and not by mining speed. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        BlockState state = event.getState();
        TurretBaseBlockEntity base = state.is(ModBlocks.TURRET_BASE.get()) && event.getLevel().getBlockEntity(event.getPos()) instanceof TurretBaseBlockEntity be ? be
                : state.is(ModBlocks.TURRET_BODY.get()) ? TurretBodyBlock.base(event.getLevel(), event.getPos(), state) : null;
        if (base != null && base.guards(event.getPlayer())) event.setCanceled(true);
        if (state.is(ModBlocks.TURRET_AI.get()) && event.getLevel().getBlockEntity(event.getPos()) instanceof TurretAiBlockEntity ai && ai.guards(event.getPlayer())) event.setCanceled(true);
    }

    /** Whether this is a turret, the base one stands on or the AI block that runs one: no shot or blast breaks either as it would a block. */
    public static boolean stands(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state) {
        return state.is(ModBlocks.TURRET_BODY.get()) || state.is(ModBlocks.TURRET_BASE.get()) && TurretBaseBlock.manned(level, pos)
                || state.is(ModBlocks.TURRET_AI.get()) && level.getBlockEntity(pos) instanceof TurretAiBlockEntity ai && ai.guarded();
    }

    // ---- the turret

    /** Sets the turret {@code player} holds on the base: the refusal, or null when it stands. */
    @Nullable
    public Component set(ItemStack held, Player player) {
        if (!(level instanceof ServerLevel server) || !turret.isEmpty()) return TurretBaseBlock.says("has_turret");
        if (BspCore.isKit(held)) return TurretBaseBlock.says("kit");
        TurretSpec spec = TurretItem.specOf(held);
        if (spec == null || !TurretValidation.isValid(spec)) return TurretBaseBlock.says("no_build");
        Direction facing = getBlockState().getValue(TurretBaseBlock.FACING);
        BlockPos before = worldPosition.relative(facing);
        BlockState body = ModBlocks.TURRET_BODY.get().defaultBlockState().setValue(TurretBodyBlock.FACING, facing);
        if (level.isOutsideBuildHeight(before) || !level.getBlockState(before).canBeReplaced() || !level.isUnobstructed(body, before, CollisionContext.empty())) return TurretBaseBlock.says("no_room");
        if (!RegionGuard.blockPlaceAllowed(server, before, player)) return TurretBaseBlock.says("not_here");
        BlockSnapshot was = BlockSnapshot.create(level.dimension(), level, before);
        level.setBlock(before, body, 3);
        if (ForgeEventFactory.onBlockPlace(player, was, facing)) {
            was.restore(true, false);
            return TurretBaseBlock.says("not_here");
        }
        turret = player.getAbilities().instabuild ? held.copyWithCount(1) : held.split(1);
        look();
        return null;
    }

    /** Runs a key's operation: the refusal, or null when it ran. */
    @Nullable
    public Component run(int op, Player player) {
        if (level == null || level.isClientSide || !mayUse(player)) return TurretBaseBlock.says("not_yours", ownerName);
        if (op == OP_TURN) {
            level.setBlock(worldPosition, getBlockState().cycle(TurretBaseBlock.TURN), 3);
            return null;
        }
        if (op != OP_LIFT || turret.isEmpty()) return TurretBaseBlock.says("no_turret");
        ItemStack off = takeOff();
        BlockPos before = worldPosition.relative(getBlockState().getValue(TurretBaseBlock.FACING));
        if (level.getBlockState(before).is(ModBlocks.TURRET_BODY.get())) level.removeBlock(before, false);
        player.getInventory().placeItemBackInInventory(off);
        return null;
    }

    /** The turret's upper half was broken: the turret falls off, and the base keeps its rounds and charge. */
    void bodyBroken() {
        if (level != null && !turret.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), takeOff());
    }

    private ItemStack takeOff() {
        ItemStack off = turret;
        turret = ItemStack.EMPTY;
        gun.release(null);
        gun.rest();
        look();
        return off;
    }

    /** The base takes the look of what stands on it, and everyone is told. */
    private void look() {
        setChanged();
        BlockState now = getBlockState(), then = now.setValue(TurretBaseBlock.LIGHT, TurretLook.mantis(TurretItem.specOf(turret)));
        if (now != then && level != null) level.setBlock(worldPosition, then, 3);
        sync();
    }

    /** The figures of the turret standing here, or null when there is none. */
    @Nullable
    public TurretSheet sheet() {
        TurretSpec spec = TurretItem.specOf(turret);
        return spec == null || !TurretValidation.isValid(spec) ? null : TurretCalculator.compute(spec);
    }

    /** How many seconds a turret of these figures can keep firing on this charge and these rounds: none at all without charge, whatever it fires. */
    public static int lasts(TurretSheet s, int charge, int rounds) {
        double rate = s.get(Stat.FIRE_RATE), volleys = Double.MAX_VALUE;
        if (s.energy() > 0) volleys = charge / s.energy();
        if (s.rounds() > 0) volleys = Math.min(volleys, rounds / s.rounds());
        return rate <= 0 || charge <= 0 ? 0 : (int) Math.min(359999, volleys / rate);
    }

    /** One look a second, each base in its own tick: a standing turret draws its idle charge (D710). An empty base draws none. */
    public void serverTick() {
        if (level instanceof ServerLevel server) {
            mind.tick(server);
            if (!gun.idle()) gun.tick(server);
        }
        if (level == null || turret.isEmpty() || Math.floorMod(level.getGameTime() + worldPosition.hashCode(), EVERY) != 0) return;
        if (energy.getEnergyStored() > 0) energy.spend(WeaponsConfig.TURRET_IDLE_CHARGE.get() * EVERY);
    }

    // ---- telling, saving

    /** Whether an EMP holds it, as the server knows it or a client last heard it. */
    public boolean stopped() {
        if (level == null) return false;
        return level.isClientSide ? level.getGameTime() < stoppedUntil : EmpStops.stopped(level, worldPosition);
    }

    /** Told by {@link EmpStops} that an EMP has just stopped it. */
    public void onStopped() {
        gun.release(TurretBaseBlock.says("emp_holds")); // at once: a stopped machine has no ticks to find out in
        sync();
    }

    /** Saved at once; clients hear of it at every twentieth of the store, and as it runs out or gets its first charge. */
    private void energyChanged() {
        setChanged();
        int e = energy.getEnergyStored(), step = e == 0 ? 0 : 1 + (int) (20L * e / Math.max(1, energy.getMaxEnergyStored()));
        if (step == lastStep) return;
        lastStep = step;
        sync();
    }

    private void sync() {
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) return energyCap.cast();
        if (cap == ForgeCapabilities.ITEM_HANDLER) return itemCap.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
        itemCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energy);
        itemCap = LazyOptional.of(() -> piped);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Rounds", rounds.serializeNBT());
        shared(tag);
    }

    private void shared(CompoundTag tag) {
        tag.putInt("Energy", energy.getEnergyStored());
        if (!turret.isEmpty()) tag.put("Turret", turret.save(new CompoundTag()));
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
        tag.put("Gun", gun.save());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Rounds")) rounds.deserializeNBT(tag.getCompound("Rounds"));
        energy.set(tag.getInt("Energy"));
        turret = tag.contains("Turret") ? ItemStack.of(tag.getCompound("Turret")) : ItemStack.EMPTY;
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        gun.load(tag.getCompound("Gun"));
        stoppedUntil = (level == null ? 0 : level.getGameTime()) + tag.getInt("Stopped");
    }

    /** What clients get: all but the rounds, which the menu carries. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        shared(tag);
        if (level != null) tag.putInt("Stopped", EmpStops.left(level, worldPosition));
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The base, the turret and as far as its barrels swing: out of view, nothing of it is drawn. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1);
    }

    /** Broken, replaced or unloaded: nobody holds its controls. */
    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) gun.release(null);
        if (level instanceof ServerLevel server) mind.gone(server);
        super.setRemoved();
    }

    /** Drops the turret and the rounds; the charge is lost, as with every machine. */
    void dropContents(Level level, BlockPos pos) {
        Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), turret);
        turret = ItemStack.EMPTY;
        for (int i = 0; i < rounds.getSlots(); i++) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), rounds.getStackInSlot(i));
    }

    /** Empties it without dropping anything, for what replaces the block having copied it (D504). */
    @Override
    public void clearContent() {
        turret = ItemStack.EMPTY;
        for (int i = 0; i < rounds.getSlots(); i++) rounds.setStackInSlot(i, ItemStack.EMPTY);
        setChanged();
        sync();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_base.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new TurretBaseMenu(windowId, inventory, this);
    }
}
