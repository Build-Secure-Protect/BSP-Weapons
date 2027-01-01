package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/** The Turret Assembler's container, laid out as the Exploded View (D743): a slot round the turret for every part, the Engram, the Core and OUT below right, the player's inventory below left. 340 x 240. */
public class TurretAssemblerMenu extends AbstractContainerMenu {
    /** The slots' frames by {@link TurretAssembly} number: engram, core, chassis, barrel, second, feed, drive, sensor, armour, shield, out; a Siege turret's third barrel and lens. Each frame is 23 wide with the item in its middle. */
    public static final int[][] SLOT_XY = {{175, 181}, {207, 181}, {211, 107}, {6, 47}, {6, 77}, {6, 107}, {211, 77}, {6, 17}, {211, 17}, {211, 47}, {303, 181}, {36, 77}, {36, 107}};
    public static final int FRAME = 23, INVENTORY_X = 6, INVENTORY_Y = 162, HOTBAR_Y = 218;
    private final TurretAssemblerBlockEntity blockEntity;
    private final BlockPos pos;
    private final ContainerLevelAccess access;
    private final ContainerData data;
    /** Whether the screen shows every part in place of the inventory, whose slots are then out of reach; a client's own affair. */
    public boolean planning;

    public TurretAssemblerMenu(int windowId, Inventory inventory, BlockPos pos) {
        this(windowId, inventory, inventory.player.level().getBlockEntity(pos) instanceof TurretAssemblerBlockEntity be ? be
                : new TurretAssemblerBlockEntity(pos, ModBlocks.TURRET_ASSEMBLER.get().defaultBlockState())); // a client without the block entity gets a menu that stillValid closes
    }

    public TurretAssemblerMenu(int windowId, Inventory inventory, TurretAssemblerBlockEntity be) {
        super(ModBlocks.TURRET_ASSEMBLER_MENU.get(), windowId);
        this.blockEntity = be;
        this.pos = be.getBlockPos();
        this.access = be.getLevel() == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(be.getLevel(), pos);
        ItemStackHandler items = be.items();
        for (int i = 0; i < TurretAssembly.SLOTS; i++) {
            final int slot = i;
            addSlot(new SlotItemHandler(items, i, SLOT_XY[i][0] + 4, SLOT_XY[i][1] + 4) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return items.isItemValid(slot, stack);
                }

                @Override
                public boolean isActive() {
                    return !TurretAssembly.siege(slot) || siege();
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                /** A shift-click changes a stack in place and tells only the slot: the machine is told here, so it is saved and shown as it is. */
                @Override
                public void setChanged() {
                    super.setChanged();
                    items.setStackInSlot(slot, getItem());
                }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlot(new Pack(inventory, col + row * 9 + 9, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 1 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Pack(inventory, col, INVENTORY_X + 1 + col * 18, HOTBAR_Y + 1));
        boolean server = be.getLevel() != null && !be.getLevel().isClientSide;
        data = server ? new ContainerData() {
            @Override
            public int get(int i) {
                if (i == 4) return EmpStops.stopped(be.getLevel(), pos) ? 1 : 0;
                int v = i < 2 ? be.energy().getEnergyStored() : be.energy().getMaxEnergyStored();
                return (i % 2 == 0 ? v : v >>> 16) & 0xFFFF;
            }

            @Override
            public void set(int i, int value) {
                // the server's store is written by the machine, never by a client
            }

            @Override
            public int getCount() {
                return 5;
            }
        } : new SimpleContainerData(5);
        addDataSlots(data);
    }

    /** An inventory slot, out of reach while the screen shows every part in its place. */
    private final class Pack extends Slot {
        Pack(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isActive() {
            return !planning;
        }
    }

    public TurretAssemblerBlockEntity blockEntity() {
        return blockEntity;
    }

    public BlockPos pos() {
        return pos;
    }

    public int energyStored() {
        return data.get(0) & 0xFFFF | (data.get(1) & 0xFFFF) << 16;
    }

    public int energyCapacity() {
        return data.get(2) & 0xFFFF | (data.get(3) & 0xFFFF) << 16;
    }

    public boolean stopped() {
        return data.get(4) == 1;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.TURRET_ASSEMBLER.get());
    }

    /** Whether the two slots of a Siege turret are shown: its Engram is in, or something was left in them. */
    public boolean siege() {
        ItemStackHandler items = blockEntity.items();
        return TurretAssembly.siege(items) || !items.getStackInSlot(TurretAssembly.THIRD).isEmpty() || !items.getStackInSlot(TurretAssembly.LENS).isEmpty();
    }

    /** Out of the machine into the pack; from the pack into the first empty slot that takes it, a second barrel into the second slot. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < TurretAssembly.SLOTS) {
            if (!moveItemStackTo(stack, TurretAssembly.SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int i = 0; i < TurretAssembly.SLOTS && !moved; i++) if (blockEntity.items().isItemValid(i, stack)) moved = moveItemStackTo(stack, i, i + 1, false);
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }
}
