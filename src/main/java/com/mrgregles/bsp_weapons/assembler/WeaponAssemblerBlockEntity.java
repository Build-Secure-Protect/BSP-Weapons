package com.mrgregles.bsp_weapons.assembler;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.fabricator.JobLook;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.RandomSource;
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
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;

/**
 * The assembler's inventory: engram, core, four part slots, the roll slot and the output (see {@link Assembly} for the slot
 * numbers and rules), and the working state its look reads (R10; D162): an operation's result is in the slots at once, and
 * for {@link #WORKING_TICKS} afterwards the arms work and the machine takes no other operation. Clients are told what stands
 * in every slot but the roll slot (D163), and while the machine works the weapon the operation made or took apart.
 */
public class WeaponAssemblerBlockEntity extends BlockEntity implements MenuProvider, net.minecraft.world.Clearable {
    /** Ticks the arms work after an operation: about three seconds (D56). */
    public static final int WORKING_TICKS = 60;
    /** The ticks a client's clock may trail the server's when it hears of a look begun. */
    public static final int CLOCK_SLACK = 5;
    private final ItemStackHandler items = new ItemStackHandler(Assembly.SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            // a weapon put in carrying stamps from a clock far ahead (another world's) is brought back at once, as a shot would,
            // so the screen and TAKE APART agree on how long it is held back (D621)
            if (slot == Assembly.OUTPUT && level != null && !level.isClientSide) com.mrgregles.bsp_weapons.weapon.Firing.settleClock(getStackInSlot(slot), level.getGameTime());
            setChanged();
            if (slot != Assembly.ROLL) sync(); // the dome and the hologram show the slots; the catalyst is nobody's business
        }

        /** A machine saved before the Stock slot existed has eight slots in its tag: it is read into the nine of today. */
        @Override
        public void deserializeNBT(CompoundTag nbt) {
            CompoundTag sized = nbt.copy();
            sized.putInt("Size", Assembly.SLOTS);
            super.deserializeNBT(sized);
        }
    };
    private long workingUntil;
    private int lastOperation = -1;
    private ItemStack worked = ItemStack.EMPTY;
    private final ItemStack[] shown = new ItemStack[Assembly.SLOTS];
    private float lastProgress = -1;

    public WeaponAssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.WEAPON_ASSEMBLER_ENTITY.get(), pos, state);
        java.util.Arrays.fill(shown, ItemStack.EMPTY);
    }

    public ItemStackHandler items() {
        return items;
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

    /** Runs ASSEMBLE or TAKE APART by its packet number; returns why not (an EMP's stop, the arms at work, the slots), or null when it is done and the arms have started. */
    @Nullable
    public String run(int action, RandomSource random) {
        if (com.mrgregles.bsp_weapons.machine.EmpStops.stopped(level, worldPosition)) return Assembly.STOPPED; // an EMP's stop holds the arms (D511)
        if (working()) return Assembly.BUSY;
        if (action != Assembly.OP_ASSEMBLE && action != Assembly.OP_TAKE_APART) return Assembly.NO_SUCH_OPERATION; // only the two keys: a forged number never takes a weapon apart without giving its chips and rounds back
        ItemStack before = items.getStackInSlot(Assembly.OUTPUT).copy();
        String why = action == Assembly.OP_ASSEMBLE ? Assembly.assemble(items, random) : Assembly.takeApart(items, level == null ? 0 : level.getGameTime());
        if (why != null || level == null) return why;
        if (action == Assembly.OP_TAKE_APART) {
            ItemStack rounds = Assembly.loadedRounds(before);
            // in stacks of the round's own size, and whatever the game's rule for block drops says: these are the player's items
            while (!rounds.isEmpty()) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(), rounds.split(rounds.getMaxStackSize()));
            // the chips that were fitted, each as it was (D623)
            for (ItemStack chip : Assembly.fittedChips(before)) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(), chip);
        }
        worked = action == Assembly.OP_ASSEMBLE ? items.getStackInSlot(Assembly.OUTPUT).copy() : before;
        workingUntil = level.getGameTime() + WORKING_TICKS;
        lastOperation = action;
        setChanged();
        sync();
        com.mrgregles.bsp_weapons.registry.ModSounds.play(level, worldPosition, com.mrgregles.bsp_weapons.registry.ModSounds.ASSEMBLER_WORK);
        return null;
    }

    /** What stands in a slot, as the server holds it or a client last heard it; a client never hears the roll slot. */
    public ItemStack shown(int slot) {
        return level != null && level.isClientSide ? shown[slot] : items.getStackInSlot(slot);
    }

    /** The finished weapon the hologram shows whole: the one in the output, or nothing (R11). */
    public ItemStack hologramWeapon() {
        ItemStack out = shown(Assembly.OUTPUT);
        return out.getItem() instanceof com.mrgregles.bsp_weapons.item.WeaponItem ? out : ItemStack.EMPTY;
    }

    /** The loose pieces the hologram shows when no weapon is finished: the Core and each part that is in its slot, so what is missing is missing. */
    public java.util.List<ItemStack> hologramParts() {
        java.util.List<ItemStack> parts = new java.util.ArrayList<>();
        if (!hologramWeapon().isEmpty()) return parts;
        if (shown(Assembly.CORE).getItem() instanceof com.mrgregles.bsp_weapons.item.CoreItem) parts.add(shown(Assembly.CORE));
        for (int slot : Assembly.PART_SLOTS) {
            if (shown(slot).getItem() instanceof com.mrgregles.bsp_weapons.item.PartItem p && Assembly.kindOf(slot) != null && Assembly.slotFor(p.kind()) == slot) parts.add(shown(slot));
        }
        return parts;
    }

    /** The weapon of the operation under way: the one made, or the one taken apart. */
    public ItemStack worked() {
        return worked;
    }

    /** The operation's progress for the look, 0 to 1 by the world's clock, or -1 when idle. */
    public float progress(float partial) {
        if (level == null) return -1;
        float left = workingUntil - level.getGameTime() - partial;
        return left <= 0 || left > WORKING_TICKS ? -1 : 1 - left / WORKING_TICKS;
    }

    /** One client tick: sparks and the weld's sound at both tips at the deepest of each dip. */
    public void clientTick() {
        if (level == null) return;
        float p = progress(0);
        for (float deep : new float[]{0.25f, 0.75f}) {
            if (lastProgress >= 0 && lastProgress < deep && p >= deep) {
                for (int arm = 0; arm < 2; arm++) {
                    Vec3 tip = AssemblerLook.tip(arm, deep);
                    Vec3 at = JobLook.world(worldPosition, getBlockState().getValue(WeaponAssemblerBlock.FACING), tip.x, tip.y, tip.z);
                    com.mrgregles.bsp_weapons.registry.ModSounds.playHere(level, at, com.mrgregles.bsp_weapons.registry.ModSounds.ASSEMBLER_WELD);
                    for (int i = 0; i < 4; i++) level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, (level.random.nextDouble() - 0.5) * 0.3, level.random.nextDouble() * 0.2, (level.random.nextDouble() - 0.5) * 0.3);
                }
            }
        }
        lastProgress = p;
    }

    /** Both spaces and the arms above them, so the moving pieces are drawn while only a part of the machine is in view. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1, 0.5, 1);
    }

    private void sync() {
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", items.serializeNBT());
        tag.putLong("WorkingUntil", workingUntil);
        tag.putInt("LastOperation", lastOperation);
        if (!worked.isEmpty()) tag.put("Worked", worked.save(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Items")) items.deserializeNBT(tag.getCompound("Items"));
        workingUntil = tag.getLong("WorkingUntil");
        lastOperation = tag.contains("LastOperation") ? tag.getInt("LastOperation") : -1;
        worked = ItemStack.of(tag.getCompound("Worked"));
        if (!tag.contains("Items")) { // what a client hears, not a save
            java.util.Arrays.fill(shown, ItemStack.EMPTY);
            ListTag list = tag.getList("Shown", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                int slot = t.getByte("Slot");
                if (slot >= 0 && slot < shown.length && slot != Assembly.ROLL) shown[slot] = ItemStack.of(t);
            }
        }
    }

    /** What clients get: the working state, every slot but the roll slot, and while the machine works the operation's weapon. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("WorkingUntil", workingUntil);
        tag.putInt("LastOperation", lastOperation);
        ListTag list = new ListTag();
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (i == Assembly.ROLL || stack.isEmpty()) continue;
            CompoundTag t = stack.save(new CompoundTag());
            t.putByte("Slot", (byte) i);
            list.add(t);
        }
        tag.put("Shown", list);
        if (working() && !worked.isEmpty()) tag.put("Worked", worked.save(new CompoundTag()));
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < items.getSlots(); i++) WeaponAssemblerBlock.drop(level, pos, items.getStackInSlot(i));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".assembler.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new WeaponAssemblerMenu(windowId, inventory, this);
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
