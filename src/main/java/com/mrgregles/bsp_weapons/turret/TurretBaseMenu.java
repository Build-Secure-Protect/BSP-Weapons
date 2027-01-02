package com.mrgregles.bsp_weapons.turret;

import net.minecraft.world.inventory.MenuType;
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
import net.minecraftforge.items.SlotItemHandler;

/** The base's container, laid out as the Field of Fire (D750): the rack of eight stacks at the top right, the player's inventory under the map. */
public class TurretBaseMenu extends AbstractContainerMenu {
    public static final int RACK_X = 180, RACK_Y = 34, RACK_STEP = 19, INVENTORY_X = 6, INVENTORY_Y = 158, HOTBAR_Y = 215;
    private final TurretBaseBlockEntity blockEntity;
    private final BlockPos pos;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public TurretBaseMenu(int windowId, Inventory inventory, BlockPos pos) {
        this(windowId, inventory, inventory.player.level().getBlockEntity(pos) instanceof TurretBaseBlockEntity be ? be
                : new TurretBaseBlockEntity(pos, ModBlocks.TURRET_BASE.get().defaultBlockState())); // a client without the block entity gets a menu that stillValid closes
    }

    public TurretBaseMenu(int windowId, Inventory inventory, TurretBaseBlockEntity be) {
        this(ModBlocks.TURRET_BASE_MENU.get(), windowId, inventory, be, 0);
    }

    /** {@code more}: how many further numbers {@link #tell} has for the client. */
    protected TurretBaseMenu(MenuType<?> type, int windowId, Inventory inventory, TurretBaseBlockEntity be, int more) {
        this(type, windowId, inventory, be, more, RACK_X, RACK_Y);
    }

    protected TurretBaseMenu(MenuType<?> type, int windowId, Inventory inventory, TurretBaseBlockEntity be, int more, int rackX, int rackY) {
        super(type, windowId);
        this.blockEntity = be;
        this.pos = be.getBlockPos();
        this.access = be.getLevel() == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(be.getLevel(), pos);
        for (int i = 0; i < TurretBaseBlockEntity.RACK; i++) addSlot(new SlotItemHandler(be.rounds(), i, rackX + 1 + i * RACK_STEP, rackY + 1) {
            @Override
            public boolean isActive() {
                return racked() || hasItem();
            }

            /** A shift-click changes a stack in place and tells only the slot: the base is told here, so that it is saved. */
            @Override
            public void setChanged() {
                super.setChanged();
                be.setChanged();
            }
        });
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 1 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, INVENTORY_X + 1 + col * 18, HOTBAR_Y + 1));
        boolean server = be.getLevel() != null && !be.getLevel().isClientSide;
        data = server ? new ContainerData() {
            @Override
            public int get(int i) {
                if (i > 4) return tell(i - 5);
                if (i == 4) return EmpStops.stopped(be.getLevel(), pos) ? 1 : 0;
                int v = i < 2 ? be.energy().getEnergyStored() : be.energy().getMaxEnergyStored();
                return (i % 2 == 0 ? v : v >>> 16) & 0xFFFF;
            }

            @Override
            public void set(int i, int value) {
                // the server's store is written by the base, never by a client
            }

            @Override
            public int getCount() {
                return 5 + more;
            }
        } : new SimpleContainerData(5 + more);
        addDataSlots(data);
    }

    /** Whether its rack is shown: a turret that fires on power alone has no use for one. */
    protected boolean racked() {
        return true;
    }

    protected int tell(int i) {
        return 0;
    }

    protected int told(int i) {
        return data.get(5 + i);
    }

    /** Whether the base still stands where this menu was opened, and the player near it. */
    protected boolean there(Player player) {
        return stillValid(access, player, ModBlocks.TURRET_BASE.get());
    }

    public TurretBaseBlockEntity blockEntity() {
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

    /** How many rounds the rack holds, as this side sees the slots. */
    public int rounds() {
        int n = 0;
        for (int i = 0; i < TurretBaseBlockEntity.RACK; i++) n += slots.get(i).getItem().getCount();
        return n;
    }

    /** Closed the moment its player may no longer use the base, as when they leave the owner's team. */
    @Override
    public boolean stillValid(Player player) {
        return !blockEntity.isRemoved() && there(player) && (player.level().isClientSide || blockEntity.mayUse(player));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        int rack = TurretBaseBlockEntity.RACK;
        if (!(index < rack ? moveItemStackTo(stack, rack, slots.size(), true) : slots.get(0).mayPlace(stack) && moveItemStackTo(stack, 0, rack, false))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }
}
