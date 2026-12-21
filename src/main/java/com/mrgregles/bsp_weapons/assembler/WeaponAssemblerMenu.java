package com.mrgregles.bsp_weapons.assembler;

import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * The assembler's container, laid out as the Rail screen (D52): the engram at the rail's end, the Core at its heart, the
 * Optic above, the Barrel ahead, the Grip and Cell below, the roll slot and the output at the right. 256 x 232.
 */
public class WeaponAssemblerMenu extends AbstractContainerMenu {
    /** Slot positions on the screen, by {@link Assembly} slot number: engram, core, barrel, cell, grip, optic, roll, output, stock. */
    public static final int[][] SLOT_XY = {{8, 48}, {119, 48}, {160, 48}, {119, 78}, {84, 78}, {92, 20}, {186, 78}, {218, 78}, {50, 48}};
    public static final int INVENTORY_X = 69, INVENTORY_Y = 150, HOTBAR_Y = 208;
    private final WeaponAssemblerBlockEntity blockEntity;
    private final ContainerLevelAccess access;
    private final BlockPos pos;
    private boolean slotsHidden;
    /** On a client, what the server last said of an EMP's stop: 1 while stopped (D511). */
    private int stoppedShown;

    public WeaponAssemblerMenu(int windowId, Inventory inventory, BlockPos pos) {
        this(windowId, inventory, inventory.player.level().getBlockEntity(pos) instanceof WeaponAssemblerBlockEntity be ? be
                : new WeaponAssemblerBlockEntity(pos, ModBlocks.WEAPON_ASSEMBLER.get().defaultBlockState())); // a client without the block entity gets a menu that stillValid closes
    }

    public WeaponAssemblerMenu(int windowId, Inventory inventory, WeaponAssemblerBlockEntity blockEntity) {
        super(ModBlocks.WEAPON_ASSEMBLER_MENU.get(), windowId);
        this.blockEntity = blockEntity;
        this.pos = blockEntity.getBlockPos();
        this.access = blockEntity.getLevel() == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(blockEntity.getLevel(), pos);
        ItemStackHandler items = blockEntity.items();
        for (int i = 0; i < Assembly.SLOTS; i++) {
            final int slot = i;
            addSlot(new SlotItemHandler(items, i, SLOT_XY[i][0] + 1, SLOT_XY[i][1] + 1) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return Assembly.fits(slot, stack) && (slot != Assembly.STOCK || Assembly.takes(items, PartKind.STOCK)); // the output takes a player's weapon, to take it apart (D620)
                }

                @Override
                public int getMaxStackSize() {
                    return slot == Assembly.OUTPUT ? 1 : super.getMaxStackSize();
                }

                @Override
                public boolean isActive() {
                    return !slotsHidden && (slot != Assembly.STOCK || Assembly.stockOffered(items));
                }

                /** A shift-click grows or shrinks a stack in place and tells only the slot: the machine is told here, so it is saved and shown as it is. */
                @Override
                public void setChanged() {
                    super.setChanged();
                    items.setStackInSlot(slot, getItem());
                }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlot(new Shown(inventory, col + row * 9 + 9, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 1 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Shown(inventory, col, INVENTORY_X + 1 + col * 18, HOTBAR_Y + 1));
        addDataSlot(new net.minecraft.world.inventory.DataSlot() { // the stop is held on the server alone: the screen hears of it here
            @Override
            public int get() {
                return blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide ? (com.mrgregles.bsp_weapons.machine.EmpStops.stopped(blockEntity.getLevel(), pos) ? 1 : 0) : stoppedShown;
            }

            @Override
            public void set(int value) {
                stoppedShown = value;
            }
        });
    }

    /** Whether an EMP has the machine stopped: asked of the stops on the server, as last heard on a client (D511). */
    public boolean stopped() {
        net.minecraft.world.level.Level level = blockEntity.getLevel();
        return level != null && !level.isClientSide ? com.mrgregles.bsp_weapons.machine.EmpStops.stopped(level, pos) : stoppedShown == 1;
    }

    /** On a client: the PLAN tab is open and draws over every slot, so none is shown or takes a click (D175). The items stay where they are. */
    public void hideSlots(boolean hidden) {
        slotsHidden = hidden;
    }

    private final class Shown extends Slot {
        Shown(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isActive() {
            return !slotsHidden;
        }
    }

    public WeaponAssemblerBlockEntity blockEntity() {
        return blockEntity;
    }

    public BlockPos pos() {
        return pos;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.WEAPON_ASSEMBLER.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < Assembly.SLOTS) {
            if (!moveItemStackTo(stack, Assembly.SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int i = 0; i < Assembly.SLOTS && !moved; i++) {
                if (slots.get(i).mayPlace(stack)) moved = moveItemStackTo(stack, i, i + 1, false);
            }
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return copy;
    }
}
