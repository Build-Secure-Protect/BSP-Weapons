package com.mrgregles.bsp_weapons.enhancer;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.fabricator.JobLook;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;

/**
 * The enhancer's inventory (see {@link Enhancing} for the slots), its Forge Energy store (D75; capacity and intake from
 * the config, exposed on every side, never giving charge out) and the working state the Spire's look reads: which
 * operation ran last and until when the ring runs (R17, R19). Clients are told the weapon standing in the socket (R16, R18)
 * and, while the machine works, the one item flying in and the one flying out; never the other slots.
 */
public class WeaponEnhancerBlockEntity extends BlockEntity implements MenuProvider, net.minecraft.world.Clearable {
    /** Ticks the machine shows as working after an operation: about three seconds. */
    public static final int WORKING_TICKS = 60;
    /** The ticks a client's clock may trail the server's when it hears of a look begun. */
    public static final int CLOCK_SLACK = 5;
    private final ItemStackHandler items = new ItemStackHandler(Enhancing.SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (Enhancing.shownToAll(slot)) sync(); // the weapon stands in the socket, the book lies on the ledge, for all to see (R4)
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return Enhancing.fits(slot, stack);
        }

        /** One Book at a time in BOOK (R2); the weapon's slot holds one weapon. */
        @Override
        public int getSlotLimit(int slot) {
            return slot == Enhancing.BOOK || slot == Enhancing.WEAPON ? 1 : super.getSlotLimit(slot);
        }

        /** A machine saved before the BOOK slot existed has four slots in its tag: it is read into the five of today. */
        @Override
        public void deserializeNBT(CompoundTag nbt) {
            CompoundTag sized = nbt.copy();
            sized.putInt("Size", Enhancing.SLOTS);
            super.deserializeNBT(sized);
        }
    };
    private final MachineEnergy energy = new MachineEnergy(WeaponsConfig.ENHANCER_CAPACITY.get(), WeaponsConfig.ENHANCER_MAX_RECEIVE.get());
    private LazyOptional<MachineEnergy> energyCap = LazyOptional.of(() -> energy);
    private long workingUntil;
    private int lastOperation = -1;
    private int lastStep = -1;
    private ItemStack flownIn = ItemStack.EMPTY, flownOut = ItemStack.EMPTY, shownWeapon = ItemStack.EMPTY;
    private float lastProgress = -1;
    /** What lies in BOOK as clients see it: {@link #NO_BOOK}, {@link #PLAIN_BOOK} or {@link #FILLED_BOOK}; and the ledge's fold when it last changed, at which game time. */
    public static final int NO_BOOK = 0, PLAIN_BOOK = 1, FILLED_BOOK = 2;
    private int shownBook = NO_BOOK;
    private float foldFrom;
    private long foldChanged = Long.MIN_VALUE;
    private boolean bookHeard;

    public WeaponEnhancerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.WEAPON_ENHANCER_ENTITY.get(), pos, state);
        energy.onChange(this::energyChanged);
    }

    public ItemStackHandler items() {
        return items;
    }

    public MachineEnergy energy() {
        return energy;
    }

    public long workingUntil() {
        return workingUntil;
    }

    public int lastOperation() {
        return lastOperation;
    }

    /**
     * Whether the look still runs; an end further off than one look (a machine brought from a world whose clock ran ahead) is
     * none. A client whose clock trails the server's by a few ticks hears of a look a little longer than one: it still runs.
     */
    public boolean working() {
        if (level == null) return false;
        long left = workingUntil - level.getGameTime();
        return left > 0 && left <= WORKING_TICKS + CLOCK_SLACK;
    }

    /** Runs an operation by its packet number on this machine; a success starts the look, with the item that went in and the item that came out. */
    public Enhancing.Report run(int action, int socket) {
        return run(action, socket, null);
    }

    /** Runs an operation by its packet number on this machine; EXTRACT takes the enchantment named {@code enchantment}, and waits while the ring is at work (R3). */
    public Enhancing.Report run(int action, int socket, @Nullable net.minecraft.resources.ResourceLocation enchantment) {
        if (com.mrgregles.bsp_weapons.machine.EmpStops.stopped(level, worldPosition)) return Enhancing.Report.refused(Enhancing.refusal("stopped")); // an EMP's stop holds it (D513)
        if (action == Enhancing.OP_EXTRACT && working()) return Enhancing.Report.refused(Enhancing.refusal("busy"));
        ItemStack in = switch (action) {
            case Enhancing.FIT, Enhancing.SWAP -> items.getStackInSlot(Enhancing.CHIP_IN).copyWithCount(1);
            case Enhancing.OP_UPGRADE -> items.getStackInSlot(Enhancing.CORE).copyWithCount(1);
            case Enhancing.OP_REPAIR -> items.getStackInSlot(Enhancing.REPAIR).copyWithCount(1);
            default -> ItemStack.EMPTY;
        };
        Enhancing.Report report = Enhancing.run(action, items, energy, socket, enchantment);
        if (!report.ok()) return report;
        flownIn = in;
        flownOut = switch (action) {
            case Enhancing.REMOVE, Enhancing.SWAP -> items.getStackInSlot(Enhancing.CHIP_IN).copyWithCount(1);
            case Enhancing.OP_UPGRADE -> items.getStackInSlot(Enhancing.CORE).copyWithCount(1);
            default -> ItemStack.EMPTY;
        };
        startWorking(action);
        return report;
    }

    /** What lies in BOOK, as the server holds it or a client last heard it: no book, a plain Book or an Enchanted Book. */
    public int bookShown() {
        if (level != null && level.isClientSide) return shownBook;
        ItemStack book = items.getStackInSlot(Enhancing.BOOK);
        return book.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) ? FILLED_BOOK : book.isEmpty() ? NO_BOOK : PLAIN_BOOK;
    }

    /** How far a client's ledge is folded out at game time {@code now} plus {@code partial}, 0 to 1, from what it last heard of BOOK (R4); a ledge first seen is already where it rests. */
    public float fold(long now, float partial) {
        if (foldChanged == Long.MIN_VALUE) return shownBook == NO_BOOK ? 0 : 1;
        return SpireLook.fold(foldFrom, shownBook != NO_BOOK, now - foldChanged + partial);
    }

    /** What a client last heard lies in BOOK. */
    public int heardBook() {
        return shownBook;
    }

    /** A client hears what lies in BOOK: the first time, the ledge rests where it belongs (a machine come into view); a book come or gone starts it folding from where it was. */
    void bookHeard(int book) {
        boolean wasOut = shownBook != NO_BOOK, out = book != NO_BOOK;
        if (!bookHeard || level == null) foldChanged = Long.MIN_VALUE;
        else if (wasOut != out) {
            long now = level.getGameTime();
            foldFrom = foldChanged == Long.MIN_VALUE ? (wasOut ? 1 : 0) : SpireLook.fold(foldFrom, wasOut, now - foldChanged);
            foldChanged = now;
        }
        bookHeard = true;
        shownBook = book;
    }

    /** The weapon in the socket, as the server holds it or a client last heard it. */
    public ItemStack weaponShown() {
        return level != null && level.isClientSide ? shownWeapon : items.getStackInSlot(Enhancing.WEAPON);
    }

    /** The item flying into the weapon during the operation under way; empty for an operation that brings none. */
    public ItemStack flownIn() {
        return flownIn;
    }

    /** The item flying out of the weapon during the operation under way. */
    public ItemStack flownOut() {
        return flownOut;
    }

    /** The operation's progress for the look, 0 to 1 by the world's clock, or -1 when idle. */
    public float progress(float partial) {
        if (level == null) return -1;
        float left = workingUntil - level.getGameTime() - partial;
        if (left > WORKING_TICKS && left <= WORKING_TICKS + CLOCK_SLACK) return 0; // a client a tick behind: just begun, so a filled book lies open, not shut for a tick
        return left <= 0 || left > WORKING_TICKS ? -1 : 1 - left / WORKING_TICKS;
    }

    /** One client tick: sparks and a sound where the incoming item lands, at the weapon's middle, or at the book as it shuts (R5). */
    public void clientTick() {
        if (level == null) return;
        float p = progress(0), lands = SpireLook.landsAt(lastOperation);
        if (lands > 0 && lastProgress >= 0 && lastProgress < lands && p >= lands) {
            Vec3 point = SpireLook.landing(lastOperation); // the weapon's middle, or the book for EXTRACT (R5)
            Vec3 at = JobLook.world(worldPosition, getBlockState().getValue(WeaponEnhancerBlock.FACING), point.x, point.y, point.z);
            com.mrgregles.bsp_weapons.registry.ModSounds.playHere(level, at, com.mrgregles.bsp_weapons.registry.ModSounds.ENHANCER_LAND);
            for (int i = 0; i < 8; i++) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, (level.random.nextDouble() - 0.5) * 0.6, level.random.nextDouble() * 0.4, (level.random.nextDouble() - 0.5) * 0.6);
            }
        }
        lastProgress = p;
    }

    /** Both spaces, so the ring and drum are drawn while only one half is in view. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).expandTowards(0, 1, 0).inflate(0.5, 0, 0.5);
    }

    /** After an operation: the look runs for {@link #WORKING_TICKS} and clients hear of it. */
    public void startWorking(int operation) {
        if (level == null) return;
        workingUntil = level.getGameTime() + WORKING_TICKS;
        lastOperation = operation;
        setChanged();
        sync();
        com.mrgregles.bsp_weapons.registry.ModSounds.play(level, worldPosition, com.mrgregles.bsp_weapons.registry.ModSounds.ENHANCER_WORK);
    }

    /** Charge changes are saved at once; clients hear of them at every twentieth of the store, not every tick. */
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
        tag.putLong("WorkingUntil", workingUntil);
        tag.putInt("LastOperation", lastOperation);
        if (!flownIn.isEmpty()) tag.put("In", flownIn.save(new CompoundTag())); // so an operation cut short by a stop still shows its item afterwards
        if (!flownOut.isEmpty()) tag.put("Out", flownOut.save(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Items")) items.deserializeNBT(tag.getCompound("Items"));
        if (tag.contains("Energy")) energy.set(tag.getInt("Energy"));
        workingUntil = tag.getLong("WorkingUntil");
        lastOperation = tag.contains("LastOperation") ? tag.getInt("LastOperation") : -1;
        flownIn = ItemStack.of(tag.getCompound("In"));
        flownOut = ItemStack.of(tag.getCompound("Out"));
        if (!tag.contains("Items")) { // what a client hears, not a save
            shownWeapon = ItemStack.of(tag.getCompound("Weapon"));
            bookHeard(tag.getByte("Book"));
        }
    }

    /** What clients get: the charge, the working state, the weapon in the socket and, while the machine works, the items in flight; not the other slots (the menu carries those). */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putLong("WorkingUntil", workingUntil);
        tag.putInt("LastOperation", lastOperation);
        ItemStack weapon = items.getStackInSlot(Enhancing.WEAPON);
        if (!weapon.isEmpty()) tag.put("Weapon", weapon.save(new CompoundTag()));
        tag.putByte("Book", (byte) bookShown());
        if (working()) {
            if (!flownIn.isEmpty()) tag.put("In", flownIn.save(new CompoundTag()));
            if (!flownOut.isEmpty()) tag.put("Out", flownOut.save(new CompoundTag()));
        }
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < items.getSlots(); i++) WeaponEnhancerBlock.drop(level, pos, items.getStackInSlot(i));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".enhancer.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new WeaponEnhancerMenu(windowId, inventory, this);
    }

    /**
     * Empties the machine without dropping anything (D504). It is called on a block about to be replaced by what has
     * already copied it or means to replace it (the game's /clone, /setblock and /fill other than in destroy mode,
     * structures, other mods copying blocks): without it the removal would drop the contents as well, and a move would
     * double them.
     */
    @Override
    public void clearContent() {
        for (int i = 0; i < items.getSlots(); i++) items.setStackInSlot(i, net.minecraft.world.item.ItemStack.EMPTY);
    }
}
