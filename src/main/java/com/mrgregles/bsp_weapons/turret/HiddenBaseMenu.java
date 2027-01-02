package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

/**
 * A hidden base's screen (D875): the rack and the player's pack as in a Turret Base's, then its hollows, then the turret in it, which is
 * only shown. That one goes to whoever has the screen open and to nobody else: a shut base tells no one what it holds.
 */
public class HiddenBaseMenu extends TurretBaseMenu {
    public static final int HOLLOW_X = RACK_X, HOLLOW_Y = 86, HOLLOW_STEP = 25;
    private static final int PACK = TurretBaseBlockEntity.RACK, HOLLOWS = PACK + 36;
    private final HiddenBaseBlockEntity base;

    /** On a client; one that does not have the base's block gets a menu that {@link #stillValid} closes. */
    public HiddenBaseMenu(int windowId, Inventory inventory, BlockPos pos, int size) {
        this(windowId, inventory, inventory.player.level().getBlockEntity(pos) instanceof HiddenBaseBlockEntity be && be.size() == size ? be
                : new HiddenBaseBlockEntity(pos, (size == 2 ? ModBlocks.SMALL_HIDDEN_BASE : ModBlocks.LARGE_HIDDEN_BASE).get().defaultBlockState()));
    }

    public HiddenBaseMenu(int windowId, Inventory inventory, HiddenBaseBlockEntity be) {
        super(ModBlocks.HIDDEN_BASE_MENU.get(), windowId, inventory, be, 3);
        this.base = be;
        for (int i = 0; i < be.upgrades().getSlots(); i++) addSlot(new SlotItemHandler(be.upgrades(), i, HOLLOW_X + 1 + i * HOLLOW_STEP, HOLLOW_Y + 1));
        boolean server = be.getLevel() != null && !be.getLevel().isClientSide;
        addSlot(new Slot(new SimpleContainer(1) {
            @Override
            public ItemStack getItem(int slot) {
                return server ? be.turret() : super.getItem(slot);
            }
        }, 0, -10000, -10000) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return false;
            }

            @Override
            public boolean isActive() {
                return false;
            }
        });
    }

    @Override
    protected int tell(int i) {
        return base.told(i);
    }

    @Override
    protected boolean there(Player player) {
        return player.level().getBlockEntity(pos()) == base && base.inReach(player);
    }

    public HiddenBaseBlockEntity base() {
        return base;
    }

    public ItemStack turret() {
        return slots.get(slots.size() - 1).getItem();
    }

    public int hollows() {
        return slots.size() - 1 - HOLLOWS;
    }

    /** What each hollow holds, as {@link HiddenBaseBlockEntity#fitted} has it. */
    public byte[] fitted() {
        byte[] all = new byte[hollows()];
        for (int i = 0; i < all.length; i++) all[i] = HiddenBaseBlockEntity.kind(slots.get(HOLLOWS + i).getItem());
        return all;
    }

    private int count(byte kind) {
        int n = 0;
        for (byte b : fitted()) if (b == kind) n++;
        return n;
    }

    public int opensIn() {
        return HiddenBaseBlockEntity.openTicks(base.size(), count(HiddenBaseBlockEntity.DEPLOYS));
    }

    public int farthest() {
        return HiddenBaseBlockEntity.senses(base.size(), count(HiddenBaseBlockEntity.DETECTS));
    }

    public int range() {
        return told(0);
    }

    /** Whether something on its doors keeps them shut. */
    public boolean blocked() {
        return (told(1) & 1) != 0;
    }

    public boolean noAi() {
        return (told(1) & 2) != 0;
    }

    public boolean held() {
        return (told(1) & 4) != 0;
    }

    public boolean manned() {
        return (told(1) & 8) != 0;
    }

    public boolean wrecked() {
        return !turret().isEmpty() && told(2) == 0;
    }

    /** An upgrade that goes in or out clicks: at a shut base for the one who moves it alone (D879). */
    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (player.level().isClientSide) {
            super.clicked(slot, button, type, player);
            return;
        }
        byte[] was = fitted();
        super.clicked(slot, button, type, player);
        if (java.util.Arrays.equals(was, fitted())) return;
        if (base.hushed()) ModSounds.tell(player, ModSounds.HIDDEN_FIT);
        else ModSounds.play(player.level(), base.getBlockPos(), ModSounds.HIDDEN_FIT);
    }

    /** A turret goes into the well, rounds into the rack, an upgrade into a hollow it fits, and what is in those comes back to the pack. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || index == slots.size() - 1) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        boolean packs = index >= PACK && index < HOLLOWS;
        if (packs && stack.getItem() instanceof TurretItem) {
            if (player.level().isClientSide) return ItemStack.EMPTY;
            Component why = base.mayUse(player) ? base.set(stack, player) : null;
            if (why != null) player.displayClientMessage(why, true);
            slot.setChanged();
            return ItemStack.EMPTY;
        }
        boolean went = !packs ? moveItemStackTo(stack, PACK, HOLLOWS, true)
                : HiddenBaseBlockEntity.kind(stack) != HiddenBaseBlockEntity.NONE ? moveItemStackTo(stack, HOLLOWS, slots.size() - 1, false)
                : slots.get(0).mayPlace(stack) && moveItemStackTo(stack, 0, PACK, false);
        if (!went) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }
}
