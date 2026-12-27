package com.mrgregles.bsp_weapons.warden;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;

/**
 * A Faraday Warden's charges, its reserve of ingots and its three rings (see {@link Warding}). Whenever it holds fewer
 * than eight charges and an ingot is in reserve, the ingot becomes a charge at once (D430). Pipes and hoppers reach the
 * reserve alone, and only to put ingots in (D411, D433); the rings go in and out by hand. The block's state carries the
 * charges and the rings that count, so nothing else is sent to clients.
 */
public class FaradayWardenBlockEntity extends BlockEntity implements MenuProvider, net.minecraft.world.Clearable {
    private final ItemStackHandler items = new ItemStackHandler(Warding.SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            settle();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return Warding.fits(slot, stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == Warding.INGOTS ? 64 : 1;
        }
    };
    /** What a pipe or a hopper sees: the reserve, to put ingots into; nothing comes out. */
    private final IItemHandler feed = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? items.getStackInSlot(Warding.INGOTS) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot == 0 && Warding.fits(Warding.INGOTS, stack) ? items.insertItem(Warding.INGOTS, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && Warding.fits(Warding.INGOTS, stack);
        }
    };
    private LazyOptional<IItemHandler> feedCap = LazyOptional.of(() -> feed);
    private int charges;
    private boolean settling;

    public FaradayWardenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.FARADAY_WARDEN_ENTITY.get(), pos, state);
    }

    public ItemStackHandler items() {
        return items;
    }

    public int charges() {
        return charges;
    }

    /** The rings that count: the unbroken run from the first. */
    public int rings() {
        return Warding.rings(items);
    }

    /** Whether it covers anything now: a ring that counts and a charge (D419). */
    public boolean covering() {
        return charges > 0 && rings() > 0;
    }

    /** The ticks an EMP stops a machine it covers, never longer than an uncovered one's. */
    public int stopTicks() {
        return Math.min(EmpMachines.stopTicks(), Warding.seconds(rings()) * 20);
    }

    /** One pulse answered: a charge is spent, and an ingot in reserve takes its place. */
    public void spend() {
        if (charges <= 0) return;
        charges--;
        setChanged();
        settle();
    }

    /** For tests and commands: sets the charges held, with no ingot spent. */
    public void setCharges(int n) {
        charges = Math.max(0, Math.min(Warding.MAX_CHARGES, n));
        setChanged();
        settle();
    }

    /** Something in its slots changed in a way the store did not hear of (a stack grown in place by a shift-click): saved, and settled. */
    public void touched() {
        setChanged();
        settle();
    }

    /** Turns ingots in reserve into charges while there are fewer than eight, and sets the block's state to what it now holds. The server only. */
    private void settle() {
        if (level == null || level.isClientSide || settling || isRemoved()) return;
        settling = true;
        try {
            while (charges < Warding.MAX_CHARGES && Warding.isCharge(items.getStackInSlot(Warding.INGOTS)) && !items.extractItem(Warding.INGOTS, 1, false).isEmpty()) charges++;
        } finally {
            settling = false;
        }
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof FaradayWardenBlock) || isRemoved()) return;
        int rings = rings();
        if (state.getValue(FaradayWardenBlock.CHARGES) != charges || state.getValue(FaradayWardenBlock.RINGS) != rings) {
            level.setBlock(worldPosition, state.setValue(FaradayWardenBlock.CHARGES, charges).setValue(FaradayWardenBlock.RINGS, rings), 3);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        settle();
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) return feedCap.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        feedCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        feedCap = LazyOptional.of(() -> feed);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", items.serializeNBT());
        tag.putInt("Charges", charges);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Items")) {
            CompoundTag saved = tag.getCompound("Items");
            saved.putInt("Size", Warding.SLOTS); // a tag naming another size never resizes the store
            items.deserializeNBT(saved);
        }
        charges = Math.max(0, Math.min(Warding.MAX_CHARGES, tag.getInt("Charges")));
        // read into a block already standing in the world (a clone, a structure, a command): its state follows on the next tick
        if (level instanceof net.minecraft.server.level.ServerLevel server) server.getServer().tell(new net.minecraft.server.TickTask(server.getServer().getTickCount(), this::settle));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui." + BspWeapons.MODID + ".warden.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new FaradayWardenMenu(windowId, inventory, this);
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
