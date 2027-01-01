package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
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
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Turret Assembler's inventory (see {@link TurretAssembly} for the slots), its Forge Energy store and the job under way
 * (D746). A build takes its charge, its Core and its parts as it starts, and the turret stands in OUT only when the arms have
 * finished; taking one apart draws nothing and gives the Core and the parts back when the arms have finished (D747). An EMP
 * holds the job where it is, broken at work the machine drops the Core and every part, and the job is saved with the block.
 * Clients are told what stands on the plate, the charge at every twentieth, and the job's turret, time and stop: they run the
 * arms from that by their own clock.
 */
public class TurretAssemblerBlockEntity extends BlockEntity implements MenuProvider, Clearable {
    private final ItemStackHandler items = new ItemStackHandler(TurretAssembly.SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (slot != TurretAssembly.ENGRAM) sync(); // those near see the parts stand on the plate
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return (slot == TurretAssembly.ENGRAM || !working()) && (!TurretAssembly.siege(slot) || TurretAssembly.siege(this)) && TurretAssembly.fits(slot, stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }
    };
    private final MachineEnergy energy = new MachineEnergy(WeaponsConfig.TURRET_ASSEMBLER_CAPACITY.get(), WeaponsConfig.TURRET_ASSEMBLER_MAX_RECEIVE.get());
    private LazyOptional<MachineEnergy> energyCap = LazyOptional.of(() -> energy);
    /** The turret being built or taken apart, or null when idle. */
    @Nullable
    private TurretSpec job;
    private boolean apart;
    /** The damage the turret of this job has, as its chassis carries it. */
    private int wear;
    private int ticksLeft, ticksTotal = 1, lastStep = -1;
    private long lastTick = Long.MIN_VALUE;
    /** What a client last heard: the turret on the plate, when it heard of the job, and until when an EMP holds the machine. */
    @Nullable
    private TurretSpec shown;
    private long heardAt, stoppedUntil;

    public TurretAssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.TURRET_ASSEMBLER_ENTITY.get(), pos, state);
        energy.onChange(this::energyChanged);
    }

    public ItemStackHandler items() {
        return items;
    }

    public MachineEnergy energy() {
        return energy;
    }

    /** Whether the arms are at work on a job, held by an EMP or not. */
    public boolean working() {
        return job != null;
    }

    /** The turret being built or taken apart, or null when idle. */
    @Nullable
    public TurretSpec job() {
        return job;
    }

    /** Whether the job under way takes a turret apart. */
    public boolean takingApart() {
        return job != null && apart;
    }

    public int ticksLeft() {
        return job == null ? 0 : ticksLeft;
    }

    public int ticksTotal() {
        return ticksTotal;
    }

    /** Whether an EMP holds the machine, as the server knows it or a client last heard it. */
    public boolean stopped() {
        if (level == null) return false;
        return level.isClientSide ? level.getGameTime() < stoppedUntil : EmpStops.stopped(level, worldPosition);
    }

    /** Runs a key's operation by its packet number: the refusal, or null when the job started. */
    @Nullable
    public Component run(int action) {
        if (level == null || level.isClientSide || action != TurretAssembly.OP_BUILD && action != TurretAssembly.OP_TAKE_APART) return TurretAssembly.cannot("no_operation");
        if (EmpStops.stopped(level, worldPosition)) return TurretAssembly.cannot("stopped");
        if (working()) return TurretAssembly.cannot("busy");
        boolean takeApart = action == TurretAssembly.OP_TAKE_APART;
        Component why = takeApart ? TurretAssembly.cannotTakeApart(items) : TurretAssembly.cannotBuild(items, energy.getEnergyStored());
        if (why != null) return why;
        TurretSpec spec;
        if (takeApart) {
            spec = TurretItem.specOf(items.getStackInSlot(TurretAssembly.OUTPUT));
            wear = TurretAssembly.wearOf(items.getStackInSlot(TurretAssembly.OUTPUT));
            items.setStackInSlot(TurretAssembly.OUTPUT, ItemStack.EMPTY);
        } else {
            wear = com.mrgregles.bsp_weapons.item.PartItem.wearOf(items.getStackInSlot(TurretAssembly.CHASSIS));
            spec = TurretAssembly.take(items);
            energy.spend(TurretAssembly.charge(spec.parts().size()));
        }
        job = spec;
        apart = takeApart;
        ticksTotal = ticksLeft = TurretAssembly.ticks(spec.parts().size());
        setChanged();
        sync();
        ModSounds.play(level, worldPosition, ModSounds.ASSEMBLER_WORK);
        return null;
    }

    /** One server tick of the job; a machine an EMP holds is not ticked at all, so it goes on from where it stood and clients are told so. */
    public void serverTick() {
        if (level == null || EmpStops.stopped(level, worldPosition)) return;
        long now = level.getGameTime();
        boolean resumed = lastTick != Long.MIN_VALUE && now - lastTick > 1;
        lastTick = now;
        if (job == null) return;
        if (resumed) sync();
        setChanged();
        if (--ticksLeft > 0) return;
        TurretSpec done = job;
        job = null;
        if (apart) TurretAssembly.giveBack(items, done, wear);
        else {
            TurretItem item = ModItems.turret(done.pattern());
            if (item != null) {
                ItemStack built = item.of(done);
                TurretItem.setHurt(built, (double) wear / com.mrgregles.bsp_weapons.item.PartItem.WEAR_SCALE);
                items.setStackInSlot(TurretAssembly.OUTPUT, built);
            } else TurretAssembly.giveBack(items, done, wear); // a datapack change took the turret away meanwhile
        }
        setChanged();
        sync();
        ModSounds.play(level, worldPosition, ModSounds.FABRICATOR_DONE);
    }

    /** What stands on the plate: on the server the parts in the slots once there is a chassis, else the turret in OUT; on a client what it last heard. Null for an empty plate. */
    @Nullable
    public TurretSpec plate() {
        if (level != null && level.isClientSide) return shown;
        List<com.mrgregles.bsp_weapons.parts.PartSpec> parts = TurretAssembly.parts(items);
        for (com.mrgregles.bsp_weapons.parts.PartSpec p : parts) if (p.kind() == PartKind.CHASSIS) return new TurretSpec(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, "plate"), 0, parts);
        return TurretItem.specOf(items.getStackInSlot(TurretAssembly.OUTPUT));
    }

    /** The job's progress, 0 to 1, or -1 when idle; a client runs it on from what it last heard and stands still while an EMP holds it. */
    public float progress(float partial) {
        if (job == null || level == null) return -1;
        float since = level.isClientSide && !stopped() ? Math.max(0, level.getGameTime() - Math.max(heardAt, stoppedUntil) + partial) : 0;
        return Math.max(0, Math.min(1, 1 - (ticksLeft - since) / ticksTotal));
    }

    /** Told by {@link EmpStops} that an EMP has just stopped this machine, so clients see it go dark. */
    public void onStopped() {
        sync();
    }

    /** Charge changes are saved at once; clients hear of them at every twentieth of the store. */
    private void energyChanged() {
        setChanged();
        int step = energy.getMaxEnergyStored() == 0 ? 0 : (int) (20L * energy.getEnergyStored() / energy.getMaxEnergyStored());
        if (step != lastStep) {
            lastStep = step;
            sync();
        }
    }

    private void sync() {
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) return energyCap.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energy);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", items.serializeNBT());
        tag.putInt("Energy", energy.getEnergyStored());
        saveJob(tag);
    }

    private void saveJob(CompoundTag tag) {
        if (job == null) return;
        tag.put("Job", job.toTag());
        tag.putBoolean("Apart", apart);
        tag.putInt("Wear", wear);
        tag.putInt("TicksLeft", ticksLeft);
        tag.putInt("TicksTotal", ticksTotal);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Items")) {
            CompoundTag held = tag.getCompound("Items").copy();
            held.remove("Size"); // one saved before there was a Siege turret has two slots fewer
            items.deserializeNBT(held);
        }
        if (tag.contains("Energy")) energy.set(tag.getInt("Energy"));
        job = tag.contains("Job") ? TurretSpec.fromTag(tag.getCompound("Job")) : null;
        apart = tag.getBoolean("Apart");
        wear = tag.getInt("Wear");
        ticksTotal = Math.max(1, tag.getInt("TicksTotal"));
        ticksLeft = Math.max(0, Math.min(ticksTotal, tag.getInt("TicksLeft")));
        if (tag.contains("Items")) return;
        shown = tag.contains("Plate") ? TurretSpec.fromTag(tag.getCompound("Plate")) : null; // what a client hears, not a save
        heardAt = level == null ? 0 : level.getGameTime();
        stoppedUntil = heardAt + tag.getInt("Stopped");
    }

    /** What clients get: the charge, the turret on the plate, the job and how long an EMP still holds it; not the slots, which the menu carries. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Energy", energy.getEnergyStored());
        TurretSpec plate = plate();
        if (plate != null) tag.put("Plate", plate.toTag());
        if (level != null) tag.putInt("Stopped", EmpStops.left(level, worldPosition));
        saveJob(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** All eight spaces, so the arms are drawn while only one of them is in view, and nothing is when none is. */
    @Override
    public AABB getRenderBoundingBox() {
        return TurretAssemblerBlock.box(worldPosition, getBlockState().getValue(TurretAssemblerBlock.FACING));
    }

    /** Drops what is in the slots, and the Core and parts of a job under way. */
    void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < items.getSlots(); i++) drop(level, pos, items.getStackInSlot(i));
        if (job != null) for (ItemStack piece : TurretAssembly.pieces(job, wear)) drop(level, pos, piece);
    }

    private static void drop(Level level, BlockPos pos, ItemStack stack) {
        if (!stack.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    /** Empties the machine without dropping anything, the job under way with it, for what replaces the block having copied it (D504). */
    @Override
    public void clearContent() {
        job = null;
        for (int i = 0; i < items.getSlots(); i++) items.setStackInSlot(i, ItemStack.EMPTY);
        setChanged();
        sync();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".turret_assembler.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new TurretAssemblerMenu(windowId, inventory, this);
    }
}
