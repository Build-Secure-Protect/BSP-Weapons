package com.mrgregles.bsp_weapons.item;

import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.GrindstoneEvent;

/**
 * A weapon is mended only at the Weapon Enhancer (D28): an anvil or a grindstone takes no pair of weapons (D640). One weapon
 * alone still goes in either, to be renamed, to take an Enchanted Book, or to have its enchantments ground off.
 * {@link WeaponItem#isRepairable} refuses the crafting grid's repair of two like items and the grindstone's too; the
 * grindstone's event is refused as well, so a pair stays refused whatever another mod makes of repairs.
 */
public final class WeaponPairs {
    private WeaponPairs() {
    }

    /** Whether the two stacks are both weapons: the pair an anvil or a grindstone refuses. */
    public static boolean refused(ItemStack a, ItemStack b) {
        return a.getItem() instanceof WeaponItem && b.getItem() instanceof WeaponItem;
    }

    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        if (!refused(event.getLeft(), event.getRight())) return;
        event.setCanceled(true);
        // a refused change leaves the anvil's last result and cost where they were (a weapon and its book, say): cleared here,
        // on the server and the client alike, so nothing stale can be taken for the pair
        if (event.getPlayer() != null && event.getPlayer().containerMenu instanceof AnvilMenu menu && menu.getSlot(AnvilMenu.INPUT_SLOT).getItem() == event.getLeft()) {
            menu.getSlot(AnvilMenu.RESULT_SLOT).set(ItemStack.EMPTY);
            menu.setMaximumCost(0);
        }
    }

    public static void onGrindstonePlace(GrindstoneEvent.OnPlaceItem event) {
        if (refused(event.getTopItem(), event.getBottomItem())) event.setCanceled(true);
    }
}
