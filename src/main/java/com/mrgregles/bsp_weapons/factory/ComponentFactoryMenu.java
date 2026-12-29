package com.mrgregles.bsp_weapons.factory;

import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import java.util.Comparator;
import java.util.stream.IntStream;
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

/** The Component Factory's container, laid out as the Factory Floor (D827): the lines' ingredients down the left, what is done and the upgrades on the right, the player's inventory below left. 340 x 240. */
public class ComponentFactoryMenu extends AbstractContainerMenu {
    /** The slots' frames, 18 square, by {@link ComponentFactoryBlockEntity}'s numbers. */
    public static final int[][] SLOT_XY = {{7, 27}, {7, 46}, {7, 77}, {7, 96}, {231, 73}, {250, 73}, {277, 73}, {296, 73}, {315, 73}};
    public static final int INVENTORY_X = 6, INVENTORY_Y = 161, HOTBAR_Y = 217;
    private final ComponentFactoryBlockEntity blockEntity;
    private final BlockPos pos;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public ComponentFactoryMenu(int windowId, Inventory inventory, BlockPos pos) {
        this(windowId, inventory, inventory.player.level().getBlockEntity(pos) instanceof ComponentFactoryBlockEntity be ? be
                : new ComponentFactoryBlockEntity(pos, ModBlocks.COMPONENT_FACTORY.get().defaultBlockState())); // a client without the block entity gets a menu that stillValid closes
    }

    public ComponentFactoryMenu(int windowId, Inventory inventory, ComponentFactoryBlockEntity be) {
        super(ModBlocks.COMPONENT_FACTORY_MENU.get(), windowId);
        this.blockEntity = be;
        this.pos = be.getBlockPos();
        this.access = be.getLevel() == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(be.getLevel(), pos);
        ItemStackHandler items = be.items();
        for (int i = 0; i < ComponentFactoryBlockEntity.SLOTS; i++) {
            final int slot = i;
            addSlot(new SlotItemHandler(items, i, SLOT_XY[i][0] + 1, SLOT_XY[i][1] + 1) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return items.isItemValid(slot, stack);
                }

                /** The second line's spaces show with its upgrade, or while something is still in them. */
                @Override
                public boolean isActive() {
                    return shows(slot);
                }

                /** A shift-click changes a stack in place and tells only the slot: the machine is told here, so it is saved and seen. */
                @Override
                public void setChanged() {
                    super.setChanged();
                    items.setStackInSlot(slot, getItem());
                }
            });
        }
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 1 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, INVENTORY_X + 1 + col * 18, HOTBAR_Y + 1));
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

    /** Whether a slot is on the screen: line 2's only with the Second Line, or while they hold something. */
    public boolean shows(int slot) {
        boolean second = slot >= ComponentRecipe.MOST && slot < ComponentFactoryBlockEntity.DONE || slot == ComponentFactoryBlockEntity.DONE + 1;
        return !second || blockEntity.second() || !blockEntity.items().getStackInSlot(slot).isEmpty();
    }

    public ComponentFactoryBlockEntity blockEntity() {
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
        return stillValid(access, player, ModBlocks.COMPONENT_FACTORY.get());
    }

    /** Out of the machine into the pack; from the pack into whichever space takes it and holds least of it. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        ItemStackHandler items = blockEntity.items();
        if (index < ComponentFactoryBlockEntity.SLOTS) {
            if (!moveItemStackTo(stack, ComponentFactoryBlockEntity.SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int i : IntStream.range(0, ComponentFactoryBlockEntity.SLOTS).boxed().filter(i -> items.isItemValid(i, stack)).sorted(Comparator.comparingInt(i -> items.getStackInSlot(i).getCount())).toList())
                if (!stack.isEmpty()) moved |= moveItemStackTo(stack, i, i + 1, false);
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }
}
