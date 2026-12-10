package com.mrgregles.bsp_weapons.compat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.util.ArrayList;
import java.util.List;

/**
 * Curios, when it is loaded (D416): the slots a living thing wears things in besides its armour. Every call to its api
 * is in the nested class, so a missing or older Curios costs the slots, never a crash. This mod's data gives players one
 * charm slot there ({@code data/bsp_weapons/curios/entities}) and puts the Grounding Charm in the tag {@code curios:charm}.
 */
public final class Curios {
    private static final boolean LOADED = ModList.get().isLoaded("curios");
    private static boolean broken;
    /** The most worn things looked at on one living thing. */
    public static final int MAX_STACKS = 64;

    private Curios() {
    }

    public static boolean isLoaded() {
        return LOADED && !broken;
    }

    /** Curios' api is not the one this build knows: the adapter is off from here on, and the log says so once. */
    private static void failed(LinkageError e) {
        if (!broken) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Curios' api is not the one this build knows; nothing worn in its slots is looked at while it is loaded ({})", e.toString());
        broken = true;
    }

    /** What the living thing wears in its Curios slots, the stacks themselves; none without Curios. */
    public static List<ItemStack> worn(LivingEntity entity) {
        if (!isLoaded()) return List.of();
        try {
            return Api.worn(entity);
        } catch (LinkageError e) {
            failed(e);
            return List.of();
        } catch (RuntimeException e) { // this one living thing could not be read; the adapter is sound
            return List.of();
        }
    }

    /** The first of this item worn in a Curios slot, the stack itself, or the empty stack. */
    public static ItemStack find(LivingEntity entity, Item item) {
        for (ItemStack stack : worn(entity)) if (stack.is(item)) return stack;
        return ItemStack.EMPTY;
    }

    /** For the tests that run with Curios loaded: puts a stack in the first slot of a kind. Returns whether the living thing had such a slot. */
    public static boolean wear(LivingEntity entity, String slot, ItemStack stack) {
        if (!isLoaded()) return false;
        try {
            return Api.wear(entity, slot, stack);
        } catch (LinkageError e) {
            failed(e);
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static final class Api {
        static List<ItemStack> worn(LivingEntity entity) {
            var inventory = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(entity).resolve().orElse(null);
            if (inventory == null) return List.of();
            IItemHandlerModifiable all = inventory.getEquippedCurios();
            List<ItemStack> out = new ArrayList<>();
            for (int i = 0; i < all.getSlots() && out.size() < MAX_STACKS; i++) {
                ItemStack stack = all.getStackInSlot(i);
                if (!stack.isEmpty()) out.add(stack);
            }
            return out;
        }

        static boolean wear(LivingEntity entity, String slot, ItemStack stack) {
            var inventory = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(entity).resolve().orElse(null);
            if (inventory == null) return false;
            var handler = inventory.getStacksHandler(slot).orElse(null);
            if (handler == null || handler.getSlots() < 1) return false;
            handler.getStacks().setStackInSlot(0, stack);
            return true;
        }
    }
}
