package com.mrgregles.bsp_weapons.warden;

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
import net.minecraftforge.items.SlotItemHandler;

/**
 * The Warden's container, laid out as the Bench screen (D429): the ingot slot on the left, the three ring slots down the
 * right, the machine's part of the screen the top 148 rows and the player's inventory the rest; 300 x 232. The charges
 * reach the client as one number; the rings are the slots themselves.
 */
public class FaradayWardenMenu extends AbstractContainerMenu {
    /** Slot positions on the screen, by {@link Warding} slot number: the ingots, then rings I to III. */
    public static final int[][] SLOT_XY = {{33, 38}, {246, 38}, {246, 60}, {246, 82}};
    public static final int INVENTORY_X = 69, INVENTORY_Y = 150, HOTBAR_Y = 208;
    private final FaradayWardenBlockEntity blockEntity;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public FaradayWardenMenu(int windowId, Inventory inventory, BlockPos pos) {
        this(windowId, inventory, inventory.player.level().getBlockEntity(pos) instanceof FaradayWardenBlockEntity be ? be
                : new FaradayWardenBlockEntity(pos, ModBlocks.FARADAY_WARDEN.get().defaultBlockState())); // a client without the block entity gets a menu over nothing; the server's own decides whether it stays open
    }

    public FaradayWardenMenu(int windowId, Inventory inventory, FaradayWardenBlockEntity blockEntity) {
        super(ModBlocks.FARADAY_WARDEN_MENU.get(), windowId);
        this.blockEntity = blockEntity;
        this.access = blockEntity.getLevel() == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());
        for (int i = 0; i < Warding.SLOTS; i++) {
            final int slot = i;
            addSlot(new SlotItemHandler(blockEntity.items(), i, SLOT_XY[i][0] + 1, SLOT_XY[i][1] + 1) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return Warding.fits(slot, stack);
                }

                @Override
                public int getMaxStackSize() {
                    return slot == Warding.INGOTS ? 64 : 1;
                }

                /** Answered without the store being emptied and filled again to find out, which would set the block's state twice a click. */
                @Override
                public int getMaxStackSize(ItemStack stack) {
                    return Math.min(getMaxStackSize(), stack.getMaxStackSize());
                }

                /** A shift-click grows a stack in place and tells only the slot: the block is told here. */
                @Override
                public void setChanged() {
                    super.setChanged();
                    blockEntity.touched();
                }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 1 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, INVENTORY_X + 1 + col * 18, HOTBAR_Y + 1));
        // the server reads the charges live; a client keeps what the server sends it
        boolean server = blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide;
        this.data = server ? new ContainerData() {
            @Override
            public int get(int i) {
                return blockEntity.charges();
            }

            @Override
            public void set(int i, int value) {
                // the charges are the block's own, never a client's to write
            }

            @Override
            public int getCount() {
                return 1;
            }
        } : new SimpleContainerData(1);
        addDataSlots(data);
    }

    public FaradayWardenBlockEntity blockEntity() {
        return blockEntity;
    }

    /** The charges as the client last heard them. */
    public int charges() {
        return Math.max(0, Math.min(Warding.MAX_CHARGES, data.get(0)));
    }

    /** The rings that count, from the slots as this side sees them. */
    public int rings() {
        return Warding.rings(blockEntity.items());
    }

    @Override
    public boolean stillValid(Player player) {
        return !blockEntity.isRemoved() && stillValid(access, player, ModBlocks.FARADAY_WARDEN.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < Warding.SLOTS) {
            if (!moveItemStackTo(stack, Warding.SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int i = 0; i < Warding.SLOTS && !moved; i++) {
                if (Warding.fits(i, stack)) moved = moveItemStackTo(stack, i, i + 1, false);
            }
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return copy;
    }
}
