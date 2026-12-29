package com.mrgregles.bsp_weapons.factory;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/**
 * The Component Factory's rules. It has two lines, the second at work only with a Second Line in it; each makes the one
 * component a player set it to, over and over, from ingredients of its own spaces into a DONE space of its own, and pays its own
 * charge. A job takes its ingredients and its charge as it starts, so nothing runs out half way. A line stands while a redstone
 * signal is on, an EMP holds the machine or its DONE space is full, and goes on from where it stood.
 *
 * <p>On its back are three ports for other mods' pipes: one takes ingredients in, only what the lines ask for and no more of a
 * kind than its spaces hold, shared evenly where both lines want it; the other two give finished components out, each from the
 * line or lines it is set to. Nothing passes by any other side, but a cable's charge does.
 */
public class ComponentFactoryBlockEntity extends BlockEntity implements MenuProvider, Clearable {
    public static final int LINES = 2, SPEEDS = 2;
    /** The slots: two ingredients of line 1 and two of line 2, what each line has finished, the Second Line and the two Speed Upgrades. */
    public static final int DONE = LINES * ComponentRecipe.MOST, SECOND = DONE + LINES, SPEED = SECOND + 1, SLOTS = SPEED + SPEEDS;
    /** What an output port gives: line 1's, line 2's, both lines' or nothing. */
    public static final int LINE_1 = 0, LINE_2 = 1, BOTH = 2, SHUT = 3;
    /** Every so many ticks a line that stands looks again, for what no slot tells it of. */
    private static final int LOOK_EVERY = 20;
    /** How long a line's lamps stay blue once it has nothing to do: one fed piece by piece does not blink. */
    private static final int LAMP_HOLD = 40;

    /** What a line is doing, or why it does nothing. */
    public enum Status {
        NO_LINE, STOPPED, SIGNAL, WORKING, NO_COMPONENT, FULL, WAITING, NO_POWER;

        private static final Status[] ALL = values();
    }

    /** One of the two lines: what it is set to and the job under way with what that job took. */
    private static final class Line {
        @Nullable
        TurretComponent component;
        /** The job's product, empty with none under way, and what went into it. */
        ItemStack product = ItemStack.EMPTY;
        List<ItemStack> taken = List.of();
        int charge, left, total = 1;
        Status status = Status.NO_COMPONENT;
        int idle = LAMP_HOLD;

        boolean busy() {
            return !product.isEmpty();
        }

        void clearJob() {
            product = ItemStack.EMPTY;
            taken = List.of();
            charge = left = 0;
            total = 1;
        }
    }

    private final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            due = true;
            if (slot >= SECOND) upgradesDue = true;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return fits(slot, stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= SECOND ? 1 : super.getSlotLimit(slot);
        }
    };
    private final MachineEnergy energy = new MachineEnergy(WeaponsConfig.FACTORY_CAPACITY.get(), WeaponsConfig.FACTORY_MAX_RECEIVE.get());
    private final Line[] lines = {new Line(), new Line()};
    private final int[] ports = {LINE_1, LINE_1};
    private LazyOptional<MachineEnergy> energyCap = LazyOptional.of(() -> energy);
    private LazyOptional<IItemHandler> inCap = LazyOptional.of(InPort::new);
    private final List<LazyOptional<IItemHandler>> outCaps = new ArrayList<>(List.of(LazyOptional.of(() -> new OutPort(0)), LazyOptional.of(() -> new OutPort(1))));
    private boolean due = true, upgradesDue = true, signalDue = true, signal, hadSecond;
    private long lastTick = Long.MIN_VALUE;
    /** What a client last heard, and when; and until when an EMP holds the machine. */
    private long heardAt, stoppedUntil;

    public ComponentFactoryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.COMPONENT_FACTORY_ENTITY.get(), pos, state);
        energy.onChange(() -> {
            setChanged();
            if (lines[0].status == Status.NO_POWER || lines[1].status == Status.NO_POWER) due = true;
        });
    }

    public ItemStackHandler items() {
        return items;
    }

    public MachineEnergy energy() {
        return energy;
    }

    // ---- what is in it

    public boolean second() {
        return items.getStackInSlot(SECOND).is(ModItems.SECOND_LINE.get());
    }

    public int speeds() {
        int n = 0;
        for (int i = 0; i < SPEEDS; i++) if (items.getStackInSlot(SPEED + i).is(ModItems.SPEED_UPGRADE.get())) n++;
        return n;
    }

    /** Whether a line can work at all: the first always, the second with its upgrade. */
    public boolean live(int line) {
        return line == 0 || line == 1 && second();
    }

    @Nullable
    public TurretComponent component(int line) {
        return lines[line].component;
    }

    @Nullable
    public ComponentRecipe recipe(int line) {
        return ComponentRecipe.of(level, lines[line].component);
    }

    public Status status(int line) {
        return lines[line].status;
    }

    public boolean busy(int line) {
        return lines[line].busy();
    }

    public int port(int port) {
        return ports[port];
    }

    /** The ticks and the charge of a job with so many Speed Upgrades. */
    public static int jobTicks(int speeds) {
        return WeaponsConfig.COMPONENT_TICKS[Mth.clamp(speeds, 0, SPEEDS)].get();
    }

    public static int jobCharge(int speeds) {
        return WeaponsConfig.COMPONENT_CHARGE[Mth.clamp(speeds, 0, SPEEDS)].get();
    }

    /** What may go into a slot: an ingredient only where its line's recipe asks for it, an upgrade in its own; nothing into DONE. */
    private boolean fits(int slot, ItemStack stack) {
        if (stack.isEmpty() || slot < 0 || slot >= SLOTS || BspCore.isKit(stack)) return false; // D693
        if (slot == SECOND) return stack.is(ModItems.SECOND_LINE.get());
        if (slot >= SPEED) return stack.is(ModItems.SPEED_UPGRADE.get());
        return slot < DONE && live(slot / ComponentRecipe.MOST) && wanted(slot, stack);
    }

    private boolean wanted(int slot, ItemStack stack) {
        ComponentRecipe recipe = recipe(slot / ComponentRecipe.MOST);
        int n = slot % ComponentRecipe.MOST;
        return recipe != null && n < recipe.needs().size() && recipe.needs().get(n).ingredient().test(stack);
    }

    // ---- a player's orders

    static Component says(String key, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".component_factory." + key, args);
    }

    /**
     * Sets what a line makes: the refusal, or null when it is done. What the line held for the old component goes to the player, a
     * job under way with it, whose ingredients and charge come back whole.
     */
    @Nullable
    public Component choose(int line, @Nullable TurretComponent component, Player player) {
        if (level == null || level.isClientSide || line < 0 || line >= LINES) return null;
        if (component == null) return says("no_component");
        if (!live(line)) return says("no_line");
        if (EmpStops.stopped(level, worldPosition)) return says("stopped");
        Line l = lines[line];
        if (l.component == component) return null;
        List<ItemStack> back = new ArrayList<>(l.taken);
        if (l.busy()) energy.set((int) Math.min(Integer.MAX_VALUE, (long) energy.getEnergyStored() + l.charge));
        l.clearJob();
        l.component = component;
        for (int n = 0; n < ComponentRecipe.MOST; n++) {
            int slot = line * ComponentRecipe.MOST + n;
            if (!items.getStackInSlot(slot).isEmpty() && !wanted(slot, items.getStackInSlot(slot))) back.add(empty(slot));
        }
        back.add(empty(DONE + line));
        for (ItemStack s : back) if (!s.isEmpty()) player.getInventory().placeItemBackInInventory(s);
        due = true;
        setChanged();
        look(line);
        sync();
        return null;
    }

    private ItemStack empty(int slot) {
        ItemStack was = items.getStackInSlot(slot);
        items.setStackInSlot(slot, ItemStack.EMPTY);
        return was;
    }

    /** Sets an output port to the next thing it can give: line 1, line 2, both, shut. */
    public void turnPort(int port) {
        if (level == null || level.isClientSide || port < 0 || port >= ports.length) return;
        do ports[port] = (ports[port] + 1) % 4; while (!second() && (ports[port] == LINE_2 || ports[port] == BOTH));
        setChanged();
        sync();
    }

    private boolean gives(int port, int line) {
        return ports[port] == line || ports[port] == BOTH;
    }

    // ---- the work

    /** Told that a block beside one of its four spaces changed: whether a signal is on is looked at in the next tick. */
    void signalChanged() {
        signalDue = true;
    }

    /** One server tick; a machine an EMP holds is not ticked at all, so its jobs go on from where they stood. */
    public void serverTick() {
        if (level == null || EmpStops.stopped(level, worldPosition)) return;
        long now = level.getGameTime();
        boolean changed = lastTick != Long.MIN_VALUE && now - lastTick > 1; // an EMP has let go of it
        lastTick = now;
        if (signalDue) {
            signalDue = false;
            boolean on = false;
            Direction facing = getBlockState().getValue(ComponentFactoryBlock.FACING);
            for (int part = 0; part <= ComponentFactoryBlock.PARTS && !on; part++) on = level.hasNeighborSignal(ComponentFactoryBlock.partPos(worldPosition, facing, part));
            if (on != signal) {
                signal = on;
                due = true;
            }
        }
        if (upgradesDue) {
            upgradesDue = false;
            boolean second = second();
            // fitted, the Second Line gets a way out of its own where both ports gave line 1 alone
            if (second && !hadSecond && ports[0] == LINE_1 && ports[1] == LINE_1) ports[1] = LINE_2;
            if (second != hadSecond) ModSounds.play(level, worldPosition, ModSounds.FACTORY_SHUTTER);
            hadSecond = second;
            changed = true;
        }
        boolean look = due || (now + worldPosition.hashCode()) % LOOK_EVERY == 0;
        due = false;
        for (int i = 0; i < LINES; i++) {
            Line l = lines[i];
            Status was = l.status;
            boolean stands = signal || !live(i);
            if (stands || !l.busy()) {
                if (look || changed) look(i);
            } else {
                l.status = Status.WORKING;
                l.left--;
                level.blockEntityChanged(worldPosition); // to be saved; nobody beside it need hear of every tick
            }
            boolean started = l.busy() && was != Status.WORKING && l.status == Status.WORKING;
            if (!stands && l.busy() && l.left <= 0) {
                finish(i);
                look(i); // the next one starts in the tick the last one ends
                started = true;
            }
            if (l.status != was || started) changed = true;
            l.idle = l.status == Status.WORKING ? 0 : Math.min(LAMP_HOLD, l.idle + 1);
        }
        if (changed) sync();
        shine();
    }

    /** What a line that stands is to do: starts its next job where it can, or says why not. */
    private void look(int line) {
        Line l = lines[line];
        l.status = next(line);
    }

    private Status next(int line) {
        Line l = lines[line];
        if (!live(line)) return Status.NO_LINE;
        if (signal) return Status.SIGNAL;
        if (l.busy()) return Status.WORKING;
        ComponentRecipe recipe = recipe(line);
        if (recipe == null) return Status.NO_COMPONENT;
        ItemStack done = items.getStackInSlot(DONE + line), made = recipe.result();
        if (!done.isEmpty() && (!ItemStack.isSameItemSameTags(done, made) || done.getCount() + made.getCount() > done.getMaxStackSize())) return Status.FULL;
        for (int n = 0; n < recipe.needs().size(); n++) if (!recipe.needs().get(n).satisfiedBy(items.getStackInSlot(line * ComponentRecipe.MOST + n))) return Status.WAITING;
        int speeds = speeds(), charge = jobCharge(speeds);
        if (energy.getEnergyStored() < charge) return Status.NO_POWER;
        List<ItemStack> taken = new ArrayList<>();
        for (int n = 0; n < recipe.needs().size(); n++) {
            Need need = recipe.needs().get(n);
            int slot = line * ComponentRecipe.MOST + n;
            ItemStack held = items.getStackInSlot(slot).copy();
            taken.add(held.split(need.count()));
            items.setStackInSlot(slot, held);
        }
        energy.spend(charge);
        l.taken = taken;
        l.product = made.copy();
        l.charge = charge;
        l.left = l.total = jobTicks(speeds);
        setChanged();
        return Status.WORKING;
    }

    private void finish(int line) {
        Line l = lines[line];
        ItemStack done = items.getStackInSlot(DONE + line);
        ItemStack all = done.isEmpty() ? l.product : done.copyWithCount(done.getCount() + l.product.getCount());
        l.clearJob();
        items.setStackInSlot(DONE + line, all);
        setChanged();
    }

    /** Puts the upgrades and the lamps into the block's state when they are not as it shows. */
    private void shine() {
        if (level == null) return;
        BlockState is = getBlockState();
        BlockState to = is.setValue(ComponentFactoryBlock.SECOND, second())
                .setValue(ComponentFactoryBlock.CELL_1, !items.getStackInSlot(SPEED).isEmpty()).setValue(ComponentFactoryBlock.CELL_2, !items.getStackInSlot(SPEED + 1).isEmpty())
                .setValue(ComponentFactoryBlock.LINE_1, lamp(0)).setValue(ComponentFactoryBlock.LINE_2, lamp(1));
        if (to != is) level.setBlock(worldPosition, to, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private ComponentFactoryBlock.Lamp lamp(int line) {
        Line l = lines[line];
        if (level != null && EmpStops.stopped(level, worldPosition) || l.status == Status.NO_LINE || l.status == Status.NO_POWER) return ComponentFactoryBlock.Lamp.OFF;
        return l.idle < LAMP_HOLD ? ComponentFactoryBlock.Lamp.WORK : ComponentFactoryBlock.Lamp.WAIT;
    }

    /** Told by {@link EmpStops} that an EMP has just stopped this machine: it goes dark at once. */
    public void onStopped() {
        shine();
        sync();
    }

    private void sync() {
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- what a client shows

    /** Whether an EMP holds the machine, as the server knows it or a client last heard it. */
    public boolean stopped() {
        if (level == null) return false;
        return level.isClientSide ? level.getGameTime() < stoppedUntil : EmpStops.stopped(level, worldPosition);
    }

    /** Whether a line's welders are at work this moment. */
    public boolean running(int line) {
        return lines[line].status == Status.WORKING && lines[line].busy() && !stopped();
    }

    /** A job's progress, 0 to 1, or 0 with none under way; a client runs it on from what it last heard. */
    public float progress(int line, float partial) {
        Line l = lines[line];
        if (!l.busy() || level == null) return 0;
        float since = level.isClientSide && running(line) ? Math.max(0, level.getGameTime() - Math.max(heardAt, stoppedUntil) + partial) : 0;
        return Mth.clamp(1 - (l.left - since) / l.total, 0, 1);
    }

    /** Ticks the shutter takes to roll up into the roof. */
    private static final float ROLLS = 14;
    /** On a client: whether the Second Line was in when last drawn, and when it went in. */
    @Nullable
    private Boolean drawnSecond;
    private long openedAt = Long.MIN_VALUE / 2;

    /** How far the shutter still hangs before the second chamber, 1 to 0: it rolls up as the Second Line goes in, seen by a client that watches. */
    public float shutter(float partial) {
        if (level == null) return 0;
        boolean second = getBlockState().getValue(ComponentFactoryBlock.SECOND);
        if (drawnSecond != null && second && !drawnSecond) openedAt = level.getGameTime();
        drawnSecond = second;
        return second ? Mth.clamp(1 - (level.getGameTime() - openedAt + partial) / ROLLS, 0, 1) : 0;
    }

    /** The last weld heard on this client, of whichever factory: a hall of them sounds like a few. */
    private static long lastWeld;

    void clientTick() {
        if (level == null || !running(0) && !running(1)) return;
        long now = level.getGameTime();
        if (Math.abs(now - lastWeld) < 5 || level.random.nextInt(12) != 0 || level.getNearestPlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 10, false) == null) return;
        lastWeld = now;
        ModSounds.playHere(level, Vec3.atCenterOf(worldPosition), ModSounds.FACTORY_WELD);
    }

    /** All four spaces, so what moves is drawn while any of them is in view, and nothing is when none is. */
    @Override
    public AABB getRenderBoundingBox() {
        return ComponentFactoryBlock.box(worldPosition, getBlockState().getValue(ComponentFactoryBlock.FACING));
    }

    // ---- ports and cables

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        return capability(cap, side, 0);
    }

    /** What one of the machine's spaces offers on a side: charge goes in anywhere, items pass only through the back of a port's own space. */
    <T> LazyOptional<T> capability(Capability<T> cap, @Nullable Direction side, int part) {
        if (cap == ForgeCapabilities.ENERGY) return energyCap.cast();
        if (cap == ForgeCapabilities.ITEM_HANDLER && side != null && side == getBlockState().getValue(ComponentFactoryBlock.FACING).getOpposite()) {
            if (part == ComponentFactoryBlock.IN) return inCap.cast();
            for (int p = 0; p < outCaps.size(); p++) if (part == ComponentFactoryBlock.OUT[p]) return outCaps.get(p).cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
        inCap.invalidate();
        outCaps.forEach(LazyOptional::invalidate);
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energy);
        inCap = LazyOptional.of(InPort::new);
        for (int p = 0; p < outCaps.size(); p++) {
            int port = p;
            outCaps.set(p, LazyOptional.of(() -> new OutPort(port)));
        }
    }

    /** The port for ingredients: the lines' own spaces, in only. Where both lines want a thing it is shared, the space that has less of it filled first. */
    private final class InPort implements IItemHandler {
        @Override
        public int getSlots() {
            return DONE;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot < 0 || slot >= DONE ? ItemStack.EMPTY : items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) return stack;
            int room = room(slot, stack);
            for (int other = 0; other < DONE; other++) {
                if (other / ComponentRecipe.MOST == slot / ComponentRecipe.MOST || room(other, stack) <= 0) continue;
                int here = items.getStackInSlot(slot).getCount(), there = items.getStackInSlot(other).getCount();
                room = Math.min(room, (here + there + stack.getCount() + 1) / 2 - here); // half of all there would be
            }
            int in = Math.min(stack.getCount(), room);
            if (in <= 0) return stack;
            ItemStack left = items.insertItem(slot, stack.copyWithCount(in), simulate);
            int kept = stack.getCount() - in + left.getCount();
            return kept == 0 ? ItemStack.EMPTY : stack.copyWithCount(kept);
        }

        /** How many more of it the space takes; none where it is not wanted or something else lies there. */
        private int room(int slot, ItemStack stack) {
            ItemStack held = items.getStackInSlot(slot);
            if (!fits(slot, stack) || !held.isEmpty() && !ItemStack.isSameItemSameTags(held, stack)) return 0;
            return Math.min(items.getSlotLimit(slot), stack.getMaxStackSize()) - held.getCount();
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(Mth.clamp(slot, 0, DONE - 1));
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot >= 0 && slot < DONE && fits(slot, stack);
        }
    }

    /** An output port: the DONE spaces of the lines it is set to, out only. */
    private final class OutPort implements IItemHandler {
        private final int port;

        OutPort(int port) {
            this.port = port;
        }

        private boolean open(int slot) {
            return slot >= 0 && slot < LINES && gives(port, slot);
        }

        @Override
        public int getSlots() {
            return LINES;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return open(slot) ? items.getStackInSlot(DONE + slot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return open(slot) ? items.extractItem(DONE + slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }

    // ---- saved, sent, dropped

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", items.serializeNBT());
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putBoolean("HadSecond", hadSecond);
        tag.put("Lines", saveLines(true));
        tag.putIntArray("Ports", ports);
    }

    private ListTag saveLines(boolean whole) {
        ListTag list = new ListTag();
        for (Line l : lines) {
            CompoundTag t = new CompoundTag();
            if (l.component != null) t.putString("Component", l.component.id());
            if (l.busy()) {
                t.putInt("Left", l.left);
                t.putInt("Total", l.total);
                t.put("Product", l.product.save(new CompoundTag()));
            }
            if (whole && l.busy()) {
                t.putInt("Charge", l.charge);
                ListTag taken = new ListTag();
                for (ItemStack s : l.taken) taken.add(s.save(new CompoundTag()));
                t.put("Taken", taken);
            } else if (!whole) t.putByte("Status", (byte) l.status.ordinal());
            list.add(t);
        }
        return list;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        boolean whole = tag.contains("Items");
        if (whole) items.deserializeNBT(tag.getCompound("Items"));
        if (tag.contains("Energy")) energy.set(tag.getInt("Energy"));
        hadSecond = tag.getBoolean("HadSecond");
        int[] saved = tag.getIntArray("Ports");
        for (int p = 0; p < ports.length; p++) ports[p] = p < saved.length ? Mth.clamp(saved[p], LINE_1, SHUT) : LINE_1;
        ListTag list = tag.getList("Lines", Tag.TAG_COMPOUND);
        for (int i = 0; i < LINES; i++) {
            Line l = lines[i];
            CompoundTag t = list.getCompound(i);
            l.component = TurretComponent.byId(t.getString("Component"));
            l.clearJob();
            l.product = t.contains("Product") ? ItemStack.of(t.getCompound("Product")) : ItemStack.EMPTY;
            if (l.busy()) {
                l.total = Math.max(1, t.getInt("Total"));
                l.left = Mth.clamp(t.getInt("Left"), 0, l.total);
                l.charge = Math.max(0, t.getInt("Charge"));
                l.taken = new ArrayList<>();
                for (Tag s : t.getList("Taken", Tag.TAG_COMPOUND)) l.taken.add(ItemStack.of((CompoundTag) s));
            }
            if (t.contains("Status")) l.status = Status.ALL[Mth.clamp(t.getByte("Status"), 0, Status.ALL.length - 1)];
        }
        if (whole) return;
        heardAt = level == null ? 0 : level.getGameTime(); // what a client hears, not a save
        stoppedUntil = heardAt + tag.getInt("Stopped");
    }

    /** What clients get: what each line makes and how far it is, the ports, and how long an EMP still holds the machine; the slots and the charge go with the menu, the upgrades and lamps with the block's state. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.put("Lines", saveLines(false));
        tag.putIntArray("Ports", ports);
        if (level != null) tag.putInt("Stopped", EmpStops.left(level, worldPosition));
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Drops what is in the slots, and what went into the jobs under way. */
    void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < items.getSlots(); i++) drop(level, pos, items.getStackInSlot(i));
        for (Line l : lines) for (ItemStack s : l.taken) drop(level, pos, s);
    }

    private static void drop(Level level, BlockPos pos, ItemStack stack) {
        if (!stack.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    /** Empties the machine without dropping anything, the jobs under way with it, for what replaces the block having copied it (D504). */
    @Override
    public void clearContent() {
        for (Line l : lines) l.clearJob();
        for (int i = 0; i < items.getSlots(); i++) items.setStackInSlot(i, ItemStack.EMPTY);
        setChanged();
        sync();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".component_factory.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new ComponentFactoryMenu(windowId, inventory, this);
    }
}
