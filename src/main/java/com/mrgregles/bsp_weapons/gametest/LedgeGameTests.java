package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.Enhancing;
import com.mrgregles.bsp_weapons.enhancer.SpireLook;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The ledge and the look of EXTRACT (WP-15d; D634, R4, R5): the ledge folds out of the base's front in a third of a second
 * while a book is in BOOK and away when it is taken, the book lies on it once level, open, or shut and glowing once filled,
 * the motes spiral off the weapon into the book, the chime sounds at the book as it shuts; everyone near hears what lies in
 * BOOK. The numbers are {@link SpireLook}'s, which the renderer draws; the drawing itself is untested headless.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class LedgeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final double EPS = 1e-4;

    @GameTest(template = EMPTY, batch = "ledge")
    public void the_ledge_folds_out_in_a_third_of_a_second_and_away_again(GameTestHelper h) {
        h.assertTrue(Math.abs(SpireLook.FOLD_TICKS / 20 - 1 / 3.0) < EPS, "a third of a second (R4): " + SpireLook.FOLD_TICKS);
        h.assertTrue(SpireLook.fold(0, true, 0) == 0 && Math.abs(SpireLook.fold(0, true, SpireLook.FOLD_TICKS / 2) - 0.5) < EPS && SpireLook.fold(0, true, SpireLook.FOLD_TICKS) == 1 && SpireLook.fold(0, true, 1000) == 1, "out from flat: half way at half the time, level at the end, and no further");
        h.assertTrue(SpireLook.fold(1, false, 0) == 1 && Math.abs(SpireLook.fold(1, false, SpireLook.FOLD_TICKS / 2) - 0.5) < EPS && SpireLook.fold(1, false, SpireLook.FOLD_TICKS) == 0 && SpireLook.fold(1, false, 1000) == 0, "away from level the same way");
        h.assertTrue(Math.abs(SpireLook.fold(0.4f, true, SpireLook.FOLD_TICKS / 2) - 0.9) < EPS && Math.abs(SpireLook.fold(0.4f, false, SpireLook.FOLD_TICKS / 4) - 0.15) < EPS, "turned back half way, from where it was");
        h.assertTrue(SpireLook.fold(0, true, -5) == 0, "no time, no move");
        h.assertTrue(SpireLook.ledgeAngle(0) == 90 && SpireLook.ledgeAngle(1) == 0 && Math.abs(SpireLook.ledgeAngle(0.5f) - 45) < EPS && Math.abs(SpireLook.ledgeAngle(0.25f) - 75.9375) < EPS && SpireLook.ledgeAngle(2) == 0 && SpireLook.ledgeAngle(-1) == 90, "flat down the front at 90 degrees, level at 0, eased between");
        h.assertTrue(!SpireLook.bookOnLedge(0.94f) && SpireLook.bookOnLedge(0.95f) && SpireLook.bookOnLedge(1), "the book lies on it once it is nearly level");
        // where it is: on the base's front, hanging clear of the ground folded, short enough to stay in the block's drawn box level
        h.assertTrue(SpireLook.LEDGE_HINGE.z == 0 && SpireLook.LEDGE_HINGE.y - SpireLook.LEDGE_DEPTH > 0 && SpireLook.LEDGE_DEPTH < 8 && SpireLook.LEDGE_HINGE.x == 8, "hinged at the front's middle, clear of the ground folded, within half a block of the front level");
        // the book on it, as drawn: above the tray, inside the rims, on the ledge's depth
        double rise = SpireLook.BOOK.y - SpireLook.LEDGE_HINGE.y, out = SpireLook.LEDGE_HINGE.z - SpireLook.BOOK.z, k = SpireLook.BOOK_SCALE;
        h.assertTrue(rise - SpireLook.SHUT_HALF_H * k >= 0.55 - EPS && SpireLook.PAGES_HALF_W * k < SpireLook.LEDGE_HALF - 0.5 && out + SpireLook.SHUT_HALF_D * k <= SpireLook.LEDGE_DEPTH + EPS, "the book rests on the tray, inside the rims, not past the front: " + rise + ", " + out);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "ledge")
    public void the_motes_spiral_off_the_weapon_down_into_the_book_and_it_shuts_as_the_chime_sounds(GameTestHelper h) {
        h.assertTrue(SpireLook.MOTES == 14, "fourteen motes");
        for (int i = 0; i < SpireLook.MOTES; i++) {
            float from = 0.15f + i * 0.02f, to = 0.6f + i * 0.014f;
            h.assertTrue(SpireLook.mote(i, -1) == null && SpireLook.mote(i, from) == null && SpireLook.mote(i, to) == null && SpireLook.mote(i, 1) == null, "mote " + i + " is in the air only inside its window");
            Vec3 start = SpireLook.mote(i, from + 0.001f), end = SpireLook.mote(i, to - 0.001f);
            double startOff = Math.hypot(start.x - SpireLook.HEART.x, start.z - SpireLook.HEART.z), endOff = end.distanceTo(SpireLook.BOOK);
            h.assertTrue(Math.abs(start.y - SpireLook.HEART.y) < 0.01 && Math.abs(startOff - 2.9) < 0.01, "mote " + i + " leaves the weapon's middle, wide: " + start);
            h.assertTrue(endOff < 0.45, "and ends in the middle of the book: " + end + ", " + endOff);
            for (float p = from + 0.01f; p < to; p += 0.01f) {
                Vec3 m = SpireLook.mote(i, p);
                h.assertTrue(m.y <= SpireLook.HEART.y + EPS && m.y >= SpireLook.BOOK.y - EPS, "always between the weapon and the book: " + m);
            }
        }
        for (int i = 0; i < SpireLook.MOTES; i++) h.assertTrue(SpireLook.mote(i, SpireLook.BOOK_SHUTS - 0.01f) == null, "mote " + i + " is down in the book before it shuts");
        int inAir = 0;
        for (int i = 0; i < SpireLook.MOTES; i++) if (SpireLook.mote(i, 0.5f) != null) inAir++;
        h.assertTrue(inAir == SpireLook.MOTES, "half way through, all fourteen are in the air: " + inAir);
        // the chime and the shutting book, together
        h.assertTrue(SpireLook.landsAt(Enhancing.OP_EXTRACT) == SpireLook.BOOK_SHUTS && SpireLook.BOOK_SHUTS == 0.8f, "the chime sounds as the book shuts, four fifths through (R5)");
        h.assertTrue(SpireLook.landing(Enhancing.OP_EXTRACT).equals(SpireLook.BOOK) && SpireLook.landing(Enhancing.FIT).equals(SpireLook.HEART) && SpireLook.landing(Enhancing.OP_UPGRADE).equals(SpireLook.HEART), "at the book for EXTRACT, at the weapon for the rest");
        h.assertTrue(!SpireLook.bookShut(true, Enhancing.OP_EXTRACT, 0.5f) && SpireLook.bookShut(true, Enhancing.OP_EXTRACT, 0.8f) && SpireLook.bookShut(true, Enhancing.OP_EXTRACT, -1)
                && SpireLook.bookShut(true, Enhancing.FIT, 0.5f) && !SpireLook.bookShut(false, Enhancing.OP_EXTRACT, 0.9f) && !SpireLook.bookShut(false, -1, -1), "a filled book lies shut, open only while EXTRACT is still taking into it; a plain one lies open");
        h.assertTrue(SpireLook.flightIn(Enhancing.OP_EXTRACT, 0.5f) < 0 && SpireLook.flightOut(Enhancing.OP_EXTRACT, 0.5f) < 0, "nothing flies for EXTRACT but the motes");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "ledge")
    public void everyone_near_hears_what_lies_in_book_and_the_ledge_folds_from_where_it_was(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        try {
            h.assertTrue(be.getUpdateTag().getByte("Book") == WeaponEnhancerBlockEntity.NO_BOOK, "no book");
            be.items().setStackInSlot(Enhancing.BOOK, new ItemStack(Items.BOOK));
            CompoundTag plain = be.getUpdateTag();
            h.assertTrue(plain.getByte("Book") == WeaponEnhancerBlockEntity.PLAIN_BOOK && be.bookShown() == WeaponEnhancerBlockEntity.PLAIN_BOOK, "a plain Book is told");
            be.items().setStackInSlot(Enhancing.BOOK, EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.MENDING, 1)));
            CompoundTag filled = be.getUpdateTag();
            h.assertTrue(filled.getByte("Book") == WeaponEnhancerBlockEntity.FILLED_BOOK, "an Enchanted Book is told as filled");
            h.assertTrue(!filled.contains("Items"), "and nothing of the other slots");
            h.assertTrue(Enhancing.shownToAll(Enhancing.WEAPON) && Enhancing.shownToAll(Enhancing.BOOK) && !Enhancing.shownToAll(Enhancing.CHIP_IN) && !Enhancing.shownToAll(Enhancing.CORE) && !Enhancing.shownToAll(Enhancing.REPAIR),
                    "a change in WEAPON or BOOK is told to everyone near; the other slots stay the menu's");
            // a machine as a client sees it: the first time it hears, the ledge rests where it belongs
            WeaponEnhancerBlockEntity seen = new WeaponEnhancerBlockEntity(be.getBlockPos(), be.getBlockState());
            seen.setLevel(h.getLevel());
            long now = h.getLevel().getGameTime();
            seen.load(plain);
            h.assertTrue(seen.heardBook() == WeaponEnhancerBlockEntity.PLAIN_BOOK && seen.fold(now, 0) == 1 && seen.fold(now + 100, 0) == 1, "a machine come into view with a book shows the ledge level at once");
            // the book taken out: it folds away over a third of a second from now
            CompoundTag none = new CompoundTag();
            none.putByte("Book", (byte) WeaponEnhancerBlockEntity.NO_BOOK);
            seen.load(none);
            h.assertTrue(seen.heardBook() == WeaponEnhancerBlockEntity.NO_BOOK && seen.fold(now, 0) == 1 && Math.abs(seen.fold(now, SpireLook.FOLD_TICKS / 2) - 0.5) < EPS && seen.fold(now, SpireLook.FOLD_TICKS) == 0, "taken out, the ledge folds away in a third of a second");
            // a book again: from level, nothing moves; a plain one turned filled moves nothing either
            seen.load(filled);
            h.assertTrue(seen.heardBook() == WeaponEnhancerBlockEntity.FILLED_BOOK && seen.fold(now, 0) == 1, "put back at once, it is still level and stays so");
            seen.load(plain);
            h.assertTrue(seen.fold(now + 1, 0) == 1, "a book changed for a book leaves the ledge as it is");
            // a machine first heard with no book rests folded
            WeaponEnhancerBlockEntity bare = new WeaponEnhancerBlockEntity(be.getBlockPos(), be.getBlockState());
            bare.setLevel(h.getLevel());
            bare.load(none);
            h.assertTrue(bare.fold(now + 3, 0) == 0, "with no book, folded");
        } finally {
            h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }
}
