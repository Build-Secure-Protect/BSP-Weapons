package com.mrgregles.bsp_weapons.warden;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.Collection;

/**
 * The Faraday Warden's rules (D409 to D412, D419 to D433), with no block or client class in them. It holds up to eight
 * charges, each made from one ingot of Charged Magnatite, with a stack of ingots in reserve; three Damping Rings, each in
 * its own slot; and it covers every machine no more than four blocks from it in each direction. A machine it covers is
 * stopped by an EMP for 7, 5 or 3 seconds, by the unbroken run of rings from the first, where an uncovered one is stopped
 * for ten. With no ring or no charge it covers nothing. Each pulse it answers costs it one charge, however many
 * machines it covers.
 */
public final class Warding {
    /** The slots: the ingots in reserve, then the three rings in order. */
    public static final int INGOTS = 0, RING_1 = 1, SLOTS = 4;
    public static final int MAX_CHARGES = 8, MAX_RINGS = 3, REACH = 4;
    /** The seconds a covered machine is stopped, by how many rings count: none, one, two, three. None is the uncovered time and is never used to shorten. */
    private static final int[] SECONDS = {10, 7, 5, 3};
    public static final TagKey<Item> CHARGE = TagKey.create(Registries.ITEM, new ResourceLocation("forge", "ingots/charged_magnatite"));

    private Warding() {
    }

    /** The seconds an EMP stops a machine covered by this many rings; ten with none. */
    public static int seconds(int rings) {
        return SECONDS[Math.max(0, Math.min(MAX_RINGS, rings))];
    }

    public static boolean isCharge(ItemStack stack) {
        return !stack.isEmpty() && stack.is(CHARGE);
    }

    /** Which ring an item is, 1 to 3, or 0 for anything else. */
    public static int ringTier(ItemStack stack) {
        return stack.getItem() instanceof DampingRingItem ring ? ring.tier() : 0;
    }

    /** Whether the slot takes the item: ingots of Charged Magnatite in the first, each ring only in its own. */
    public static boolean fits(int slot, ItemStack stack) {
        if (com.mrgregles.bsp_weapons.compat.BspCore.isKit(stack)) return false; // D693
        if (slot == INGOTS) return isCharge(stack);
        return slot >= RING_1 && slot < SLOTS && ringTier(stack) == slot - RING_1 + 1;
    }

    /** How many rings count: the unbroken run from the first slot (D431: I and III without II is I alone). */
    public static int rings(IItemHandler items) {
        int run = 0;
        while (run < MAX_RINGS && ringTier(items.getStackInSlot(RING_1 + run)) == run + 1) run++;
        return run;
    }

    /** Whether a block at {@code machine} is within a Warden's reach at {@code warden}: no more than four blocks off in each direction (D422). */
    public static boolean covers(BlockPos warden, BlockPos machine) {
        return Math.abs(warden.getX() - machine.getX()) <= REACH && Math.abs(warden.getY() - machine.getY()) <= REACH && Math.abs(warden.getZ() - machine.getZ()) <= REACH;
    }

    /** The Warden that answers for a machine (D423): of those that cover it with a ring and a charge, the one with the most rings, the nearest of equals. */
    @Nullable
    public static FaradayWardenBlockEntity answering(Collection<FaradayWardenBlockEntity> wardens, BlockPos machine) {
        FaradayWardenBlockEntity best = null;
        for (FaradayWardenBlockEntity w : wardens) {
            if (w.isRemoved() || !w.covering() || !covers(w.getBlockPos(), machine)) continue;
            if (best == null || w.rings() > best.rings() || (w.rings() == best.rings() && w.getBlockPos().distSqr(machine) < best.getBlockPos().distSqr(machine))) best = w;
        }
        return best;
    }
}
