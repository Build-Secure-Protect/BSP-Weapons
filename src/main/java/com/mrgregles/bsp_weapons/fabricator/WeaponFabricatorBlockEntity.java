package com.mrgregles.bsp_weapons.fabricator;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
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
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;

/**
 * The fabricator's inventory (see {@link Fabricating} for the slots), its Forge Energy store (D99, D114; capacity and
 * intake from the config, on every side, never giving charge out), its {@link Fabrication} (the chosen row and the job
 * under way, saved with the block, R30) and its item capability for pipes (D105): inputs go in from any side into their
 * slots, the product comes out of OUT from below, and so does a cell too low for another batch (D667). The server ticks the job; clients hear the charge at every twentieth and,
 * for the look (R25, R26), whether the machine is working, on what and for how long: they run the job's motion from that
 * by their own clock, and show the product on the tray for a moment when the work stops.
 */
public class WeaponFabricatorBlockEntity extends BlockEntity implements MenuProvider, net.minecraft.world.Clearable {
    private final ItemStackHandler items = new ItemStackHandler(Fabricating.SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            autoDue = true;
            if (slot == Fabricating.CARD && Fabricating.cardLook(this) != cardSent) sync(); // those near see the card come and go, an EMP's stop or not (R7)
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return Fabricating.fits(slot, stack);
        }

        /** One card in CARD (R2). */
        @Override
        public int getSlotLimit(int slot) {
            return slot == Fabricating.CARD ? 1 : super.getSlotLimit(slot);
        }

        /** A machine saved before CARD existed has four slots in its tag: it is read into the five of today, its items where they were. */
        @Override
        public void deserializeNBT(CompoundTag nbt) {
            CompoundTag sized = nbt.copy();
            sized.putInt("Size", Fabricating.SLOTS);
            super.deserializeNBT(sized);
        }
    };
    private final MachineEnergy energy = new MachineEnergy(WeaponsConfig.FABRICATOR_CAPACITY.get(), WeaponsConfig.FABRICATOR_MAX_RECEIVE.get());
    private final Fabrication state = new Fabrication();
    private LazyOptional<MachineEnergy> energyCap = LazyOptional.of(() -> energy);
    private LazyOptional<IItemHandler> itemsAny = LazyOptional.of(() -> new Sided(true, true));
    private LazyOptional<IItemHandler> itemsIn = LazyOptional.of(() -> new Sided(true, false));
    private LazyOptional<IItemHandler> itemsOut = LazyOptional.of(() -> new Sided(false, true));
    /** Whether a written card's job is to be tried at the next tick: a slot changed. The charge and the data are looked at every {@link #AUTO_EVERY} ticks. */
    private boolean autoDue = true;
    private static final int AUTO_EVERY = 10;
    /** What all clients near were last sent of the reader (-1: nothing yet), and how many cards WRITE has punched here since the machine was loaded: each one more is a dip. */
    private int cardSent = -1, lampSent = -1, writes;
    /** What this client last heard of the reader, and its own ticks into the dip it shows, -1 with none: the world's clock is set back by a lagging server. */
    private int cardHeard, lampHeard, writesHeard = -1, dipTicks = -1;
    private int lastStep = -1;
    private boolean workingSynced, heldSynced, lastHeld, heldSent;
    private long resumedAt = -20;
    private int syncs;
    @Nullable
    private ResourceLocation needsSynced;
    private ItemStack shown = ItemStack.EMPTY, landed = ItemStack.EMPTY;
    private int shownLeft, shownTotal = 1;
    private long shownAt = -1, landedAt = -1;

    public WeaponFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.WEAPON_FABRICATOR_ENTITY.get(), pos, state);
        energy.onChange(this::energyChanged);
    }

    public ItemStackHandler items() {
        return items;
    }

    public MachineEnergy energy() {
        return energy;
    }

    public Fabrication state() {
        return state;
    }

    /** Whether a job is under way, as the server knows it or the client last heard it. */
    public boolean working() {
        return level != null && level.isClientSide ? workingSynced : state.working();
    }

    /** Whether the job under way is held for its Engram (D477, D493), as the server knows it or the client last heard it. */
    public boolean held() {
        return level != null && level.isClientSide ? workingSynced && heldSynced : Fabricating.held(state, items);
    }

    /** The Engram a held job waits for, or null when the job is not held. */
    @Nullable
    public net.minecraft.world.item.Item heldFor() {
        if (!held()) return null;
        ResourceLocation id = level != null && level.isClientSide ? needsSynced : state.needs();
        net.minecraft.world.item.Item item = id == null ? null : net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(id);
        return item == null || item == net.minecraft.world.item.Items.AIR ? null : item;
    }

    /** Chooses a catalogue row (R27); null clears it. */
    public void choose(@Nullable Job job) {
        state.choose(job);
        setChanged();
    }

    /** A player's click on a row (R27): the refusal while a written card holds the job (R4), or null when it is chosen. */
    @Nullable
    public Component chooseRow(@Nullable Job job) {
        if (Fabricating.carded(items)) return Fabricating.cannot("card_holds");
        choose(job);
        return null;
    }

    /** WRITE (D651, R3): the chosen row's job onto the card in CARD; the refusal, or null when it is written. */
    @Nullable
    public Component write() {
        if (level == null) return Fabricating.cannot("no_card");
        if (com.mrgregles.bsp_weapons.machine.EmpStops.stopped(level, worldPosition)) return Fabricating.cannot("stopped"); // an EMP's stop holds the reader too
        Component why = Fabricating.write(items, state, level);
        if (why == null) {
            writes++;
            setChanged();
            sync();
        }
        return why;
    }

    /** MAKE on the chosen row: the refusal, or null when the job started. With a card in CARD, blank or written, there is no MAKE (R3). */
    @Nullable
    public Component make() {
        if (level == null) return Fabricating.cannot("no_job");
        if (com.mrgregles.bsp_weapons.machine.EmpStops.stopped(level, worldPosition)) return Fabricating.cannot("stopped"); // an EMP's stop holds it (D513)
        if (com.mrgregles.bsp_weapons.item.JobCardItem.isCard(items.getStackInSlot(Fabricating.CARD))) return Fabricating.cannot("card_in");
        return start(state.chosen());
    }

    /** Starts the job if it can: the refusal, or null when it started, saved, told to clients and heard. */
    @Nullable
    private Component start(@Nullable Job job) {
        Component why = Fabricating.make(job, items, energy, state, level, level.random);
        if (why == null) {
            setChanged();
            sync();
            com.mrgregles.bsp_weapons.registry.ModSounds.play(level, worldPosition, com.mrgregles.bsp_weapons.registry.ModSounds.FABRICATOR_START);
        }
        return why;
    }

    /**
     * A written card's job, started by itself under MAKE's own rules as soon as they are met (R5): at the tick after a slot
     * changed, and at every tenth tick for what no slot tells of (the charge, the data).
     */
    private void auto() {
        if (level == null || !Fabricating.carded(items)) return;
        if (!autoDue && (level.getGameTime() + worldPosition.hashCode()) % AUTO_EVERY != 0) return;
        autoDue = false;
        if (items.getStackInSlot(Fabricating.MATERIAL).isEmpty() || !items.getStackInSlot(Fabricating.OUT).isEmpty()) return; // most idle ticks end here
        if (com.mrgregles.bsp_weapons.machine.EmpStops.stopped(level, worldPosition)) return;
        start(Fabricating.job(items, state));
    }

    /**
     * One server tick: a written card's job is started if it can be, and the job under way runs on, with the screen open or closed (R30). Clients hear when it lands and when it
     * is held for its Engram or goes on again (D493), so their look stops with it; going on plays the start once more.
     */
    public void serverTick() {
        if (level != null && (level.getGameTime() + worldPosition.hashCode()) % AUTO_EVERY == 0 && Fabricating.lamp(items, state, energy, level) != lampSent) sync();
        if (!state.working()) {
            lastHeld = false;
            auto();
            return;
        }
        boolean placed = Fabricating.tick(state, items);
        setChanged();
        boolean held = Fabricating.held(state, items), resumed = lastHeld && !held && !placed;
        lastHeld = held;
        if (placed || held != heldSent) sync();                                   // against what clients were last sent, which a charge step may have sent meanwhile
        if (level == null) return;
        if (placed) com.mrgregles.bsp_weapons.registry.ModSounds.play(level, worldPosition, com.mrgregles.bsp_weapons.registry.ModSounds.FABRICATOR_DONE);
        else if (resumed && level.getGameTime() - resumedAt >= 20) {               // at most once a second, however often the Engram goes in and out
            resumedAt = level.getGameTime();
            com.mrgregles.bsp_weapons.registry.ModSounds.play(level, worldPosition, com.mrgregles.bsp_weapons.registry.ModSounds.FABRICATOR_START);
        }
    }

    /** How many times clients have been sent the machine's state since it was loaded; read by the tests. */
    public int syncs() {
        return syncs;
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
        if (level != null && !level.isClientSide) {
            syncs++;
            sent();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** Notes what everyone near is told: only as it goes to all of them, never as one player's chunk or packet is made (Forge sends one to a player whose break is refused), or the others would miss a change. */
    private void sent() {
        cardSent = Fabricating.cardLook(items);
        lampSent = level == null ? JobLook.LAMP_DARK : Fabricating.lamp(items, state, energy, level);
        heldSent = Fabricating.held(state, items);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) return energyCap.cast();
        if (cap == ForgeCapabilities.ITEM_HANDLER) return (side == null ? itemsAny : side == Direction.DOWN ? itemsOut : itemsIn).cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
        itemsAny.invalidate();
        itemsIn.invalidate();
        itemsOut.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energy);
        itemsAny = LazyOptional.of(() -> new Sided(true, true));
        itemsIn = LazyOptional.of(() -> new Sided(true, false));
        itemsOut = LazyOptional.of(() -> new Sided(false, true));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", items.serializeNBT());
        tag.putInt("Energy", energy.getEnergyStored());
        tag.put("Job", state.save());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Items")) items.deserializeNBT(tag.getCompound("Items"));
        if (tag.contains("Energy")) energy.set(tag.getInt("Energy"));
        if (tag.contains("Job")) state.load(tag.getCompound("Job"));
        if (tag.contains("Working")) heard(tag);
        if (tag.contains("Card")) readerHeard(tag);
    }

    /** A client hears what stands in the reader and its lamp; one more card punched than it last heard is a dip (R7), a first hearing never. */
    private void readerHeard(CompoundTag tag) {
        cardHeard = tag.getByte("Card");
        lampHeard = tag.getByte("Lamp");
        int punched = tag.getInt("Writes");
        if (writesHeard >= 0 && punched > writesHeard) dipTicks = 0;
        if (cardHeard != JobLook.WRITTEN_CARD) dipTicks = -1; // taken out as it dipped: no click from an empty reader
        writesHeard = punched;
    }

    /** What a client last heard stands in the reader: {@link JobLook#NO_CARD}, a blank card or a written one. */
    public int cardShown() {
        return cardHeard;
    }

    /** The reader's lamp as a client last heard it. */
    public int lampShown() {
        return lampHeard;
    }

    /** Ticks since WRITE's dip began as this client shows it, or -1 with none under way. */
    public float dipAge(float partial) {
        return dipTicks < 0 ? -1 : dipTicks + partial;
    }

    /** A client hears the machine's state: a job's product and time, or that the work has stopped and the product lands. */
    private void heard(CompoundTag tag) {
        boolean was = workingSynced;
        workingSynced = tag.getBoolean("Working");
        heldSynced = workingSynced && tag.getBoolean("Held");
        needsSynced = workingSynced && tag.contains("Needs") ? ResourceLocation.tryParse(tag.getString("Needs")) : null;
        if (workingSynced) {
            shown = ItemStack.of(tag.getCompound("Product"));
            shownTotal = Math.max(1, tag.getInt("TicksTotal"));
            shownLeft = Mth.clamp(tag.getInt("TicksLeft"), 0, shownTotal);
            shownAt = level == null ? -1 : level.getGameTime(); // what landed before it stays its two seconds: under AUTO the next job starts at once
        } else {
            if (was && !shown.isEmpty() && level != null) {
                landed = shown;
                landedAt = level.getGameTime();
            }
            shown = ItemStack.EMPTY;
        }
    }

    /** The product a client last heard is being made; empty when idle. */
    public ItemStack shown() {
        return shown;
    }

    /** The job's progress as a client sees it, 0 to 1, run on from what it last heard by the world's clock; it stands while the job is held (D493). */
    public float shownProgress(float partial) {
        if (!workingSynced || level == null) return 0;
        if (shownAt < 0) shownAt = level.getGameTime();
        return progress(shownLeft, shownTotal, heldSynced ? 0 : level.getGameTime() - shownAt + partial);
    }

    /** Progress from the ticks left and in all when last heard and the ticks since, 0 to 1. */
    static float progress(int left, int total, float since) {
        return Mth.clamp(1 - (left - since) / Math.max(1, total), 0, 1);
    }

    /** The product on its way to the tray or lying on it (R25); empty once its two seconds are over. */
    public ItemStack landed() {
        if (!landed.isEmpty() && (level == null || level.getGameTime() - landedAt >= JobLook.LANDING + JobLook.LYING)) landed = ItemStack.EMPTY;
        return landed;
    }

    /** Ticks since the work stopped and the product left the bed. */
    public float landedFor(float partial) {
        return level == null ? 0 : level.getGameTime() - landedAt + partial;
    }

    /** One client tick: the click as WRITE's card is punched, and a spark at the nozzle while the head is out over the work. */
    public void clientTick() {
        if (dipTicks >= 0 && ++dipTicks >= JobLook.DIP_TICKS) dipTicks = -1;
        if (level != null && dipTicks == JobLook.PUNCH_TICK) {
            Vec3 at = JobLook.world(worldPosition, getBlockState().getValue(WeaponFabricatorBlock.FACING), JobLook.CARD_X + JobLook.CARD_COLUMNS * JobLook.PIXEL / 2, JobLook.READER[4], JobLook.CARD_Z);
            com.mrgregles.bsp_weapons.registry.ModSounds.playHere(level, at, com.mrgregles.bsp_weapons.registry.ModSounds.FABRICATOR_PUNCH);
        }
        if (level == null || !workingSynced || heldSynced || shown.isEmpty()) return;
        float p = shownProgress(0);
        JobLook.Build build = JobLook.of(shown);
        if (p >= 1 || JobLook.out(p) < 1 || level.random.nextInt(3) != 0) return;
        Vec3 at = JobLook.world(worldPosition, getBlockState().getValue(WeaponFabricatorBlock.FACING), JobLook.headX(build, p) + 1, 9, JobLook.headZ(build, p) + 1);
        level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, (level.random.nextDouble() - 0.5) * 0.4, 0.15 + level.random.nextDouble() * 0.2, (level.random.nextDouble() - 0.5) * 0.4);
    }

    /** The whole machine, both spaces, so the moving pieces are drawn while only the console's half is in view. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1, 0.25, 1);
    }

    /**
     * What clients get: the charge, the reader (its card, its lamp, the cards punched), whether the machine works and, while it does, the product, its time, whether it is held
     * and the Engram it needs; not the items in the slots (the menu carries those).
     */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putBoolean("Working", state.working());
        tag.putByte("Card", (byte) Fabricating.cardLook(items));
        tag.putByte("Lamp", (byte) (level == null ? JobLook.LAMP_DARK : Fabricating.lamp(items, state, energy, level)));
        tag.putInt("Writes", writes);
        if (state.working()) {
            tag.put("Product", state.product().save(new CompoundTag()));
            tag.putInt("TicksLeft", state.ticksLeft());
            tag.putInt("TicksTotal", state.ticksTotal());
            tag.putBoolean("Held", Fabricating.held(state, items));
            if (state.needs() != null) tag.putString("Needs", state.needs().toString());
        }
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Drops every item in the machine and the product under way; called when it is broken. */
    void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < items.getSlots(); i++) WeaponFabricatorBlock.drop(level, pos, items.getStackInSlot(i));
        if (state.working()) WeaponFabricatorBlock.drop(level, pos, state.product());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".fabricator.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new WeaponFabricatorMenu(windowId, inventory, this);
    }

    /** The slots as a pipe sees them from one side (D105, D506): inputs may go into MATERIAL, ROLL and the second slot, with a written card in only where its job wants them; only the product may come out of OUT, and a cell or battery out of the second slot once it holds too little plasma for the job (D667); CARD is the player's alone (D652). */
    private final class Sided implements IItemHandler {
        private final boolean in, out;

        Sided(boolean in, boolean out) {
            this.in = in;
            this.out = out;
        }

        @Override
        public int getSlots() {
            return items.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!in || !Fabricating.pipeFits(slot, stack, items, state, level)) return stack;
            return items.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!out || slot != Fabricating.OUT && !(slot == Fabricating.EXTRA && Fabricating.spentCell(items, state, level))) return ItemStack.EMPTY;
            return items.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return in && Fabricating.pipeFits(slot, stack, items, state, level);
        }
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
        state.takeProduct(); // a job under way goes with them: its product would be dropped too
        setChanged();
        sync(); // players near see it idle, should the block stay
    }
}
