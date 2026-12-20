package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.MotionCurves;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * WP-14c: the weapon motion's figures by class (D606, R9, D607, D610), the same the first-person driver and the launcher's
 * renderer draw from: each class's kick and pace, every move slower on a heavier class, a shoulder weapon turning about its own
 * middle, and the launcher's drum resting a quarter turn a rocket spent and snapping round with the shot. How it looks in the
 * hand is TESTING's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MotionFigureGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = EMPTY, batch = "motion_figures")
    public void every_class_has_its_own_kick_and_pace(GameTestHelper h) {
        double[][] want = {{1, 1}, {1.2, 1.2}, {1, 1.4}, {2, 2.6}, {1, 1.3}, {2, 3}};
        String[] classes = {"laser_pistol", "pulse_repeater_rifle", "longshot_lance", "mag_driver", "arc_disruptor", "siege_launcher"};
        for (int i = 0; i < classes.length; i++) {
            MotionCurves.Figures f = MotionCurves.figures(classes[i]);
            h.assertTrue(near(f.kick(), want[i][0]) && near(f.pace(), want[i][1]), classes[i] + ": kick " + want[i][0] + " times the pistol's, every move " + want[i][1] + " times its time, not " + f);
        }
        h.assertTrue(List.of(classes).containsAll(List.of(ModItems.WEAPONS)) && ModItems.WEAPONS.length == classes.length, "every weapon class is among them: " + List.of(ModItems.WEAPONS));
        h.assertTrue(MotionCurves.figures("no_such_class").equals(MotionCurves.PISTOL), "a class with no figures of its own moves as the pistol does");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_figures")
    public void the_kick_is_a_fifth_larger_on_the_rifle_and_twice_on_the_heavy_weapons(GameTestHelper h) {
        for (String c : ModItems.WEAPONS) {
            MotionCurves.Figures f = MotionCurves.figures(c);
            double peak = MotionCurves.KICK_UP * f.pace(); // the kick's height comes at its class's pace
            MotionCurves.Moves m = MotionCurves.moves(f, false, true, peak, Double.NaN, Double.NaN, 0, false, 0, false);
            h.assertTrue(near(m.back(), MotionCurves.KICK_BACK * f.kick()) && near(m.rise(), MotionCurves.KICK_RISE * f.kick()), c + ": pushed back and raised by its kick at the height: " + m);
            MotionCurves.Moves off = MotionCurves.moves(f, false, false, peak, Double.NaN, Double.NaN, 0, false, 0, false);
            h.assertTrue(off.back() == 0 && off.rise() == 0, c + ": no kick with the motion setting off (D604)");
        }
        double rifle = MotionCurves.moves(MotionCurves.figures("pulse_repeater_rifle"), false, true, 0.036, Double.NaN, Double.NaN, 0, false, 0, false).back();
        double launcher = MotionCurves.moves(MotionCurves.figures("siege_launcher"), false, true, 0.09, Double.NaN, Double.NaN, 0, false, 0, false).back();
        h.assertTrue(near(rifle, MotionCurves.KICK_BACK * 1.2) && near(launcher, 2 * MotionCurves.KICK_BACK), "the rifle's kick a fifth larger, the launcher's twice: " + rifle + ", " + launcher);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_figures")
    public void every_move_of_a_heavier_class_plays_slower_by_its_pace(GameTestHelper h) {
        MotionCurves.Figures launcher = MotionCurves.figures("siege_launcher"), pistol = MotionCurves.PISTOL;
        // the kick: at its height after 0.09 s, settled after 0.45 s, three times the pistol's 0.03 and 0.15
        h.assertTrue(near(kickAt(launcher, 0.09), 2) && kickAt(launcher, 0.15) > 0 && kickAt(launcher, 0.45) == 0 && kickAt(pistol, 0.15) == 0, "the launcher's kick takes three times as long to settle");
        // the reload: eased in over three quarters of a second, not a quarter
        MotionCurves.Moves early = MotionCurves.moves(launcher, true, false, Double.NaN, Double.NaN, 0.25, 3.5, false, 0, false);
        MotionCurves.Moves full = MotionCurves.moves(launcher, true, false, Double.NaN, Double.NaN, 0.75, 3.5, false, 0, false);
        h.assertTrue(early.dip() > 0 && early.dip() < MotionCurves.RELOAD_DIP && near(full.dip(), MotionCurves.RELOAD_DIP), "the launcher eases into its reload over 0.75 s: " + early.dip() + ", " + full.dip());
        // the sway: one figure-eight in 7.8 s, not 2.6
        MotionCurves.Moves sway = MotionCurves.moves(launcher, true, false, Double.NaN, Double.NaN, Double.NaN, 0, false, MotionCurves.SWAY_PERIOD * 3 / 4, true);
        double[] slow = MotionCurves.sway(MotionCurves.SWAY_PERIOD / 4, 1);
        h.assertTrue(near(sway.swayYaw(), slow[0]) && near(sway.swayPitch(), slow[1]), "the launcher sways a third as fast");
        // the overheat: the tremble and the red pulse a third as fast
        for (double t = 0; t < 4; t += 0.13) {
            MotionCurves.Moves tr = MotionCurves.moves(launcher, true, false, Double.NaN, Double.NaN, Double.NaN, 0, true, t, false);
            MotionCurves.Moves tp = MotionCurves.moves(pistol, false, false, Double.NaN, Double.NaN, Double.NaN, 0, true, t / 3, false);
            h.assertTrue(near(tr.tremble(), tp.tremble()), "the launcher trembles a third as fast at " + t);
            int paced = WeaponItem.glowWhileLocked(t, 3), quick = WeaponItem.glowWhileLocked(t / 3);
            for (int shift = 0; shift <= 16; shift += 8) h.assertTrue(Math.abs(((paced >> shift) & 255) - ((quick >> shift) & 255)) <= 1, "its glow pulses a third as fast at " + t);
        }
        h.assertTrue(MotionCurves.moves(launcher, true, false, Double.NaN, Double.NaN, Double.NaN, 0, false, 1.3, false).tremble() == 0, "no tremble without a lock");
        // the drum: round in a quarter of a second at the launcher's pace, not 0.08 s
        h.assertTrue(MotionCurves.drumSnap(0.08, 3) < 0.5 && near(MotionCurves.drumSnap(0.12, 3), 0.5) && near(MotionCurves.drumSnap(0.24, 3), 1) && near(MotionCurves.drumSnap(0.08, 1), 1), "the drum snaps round in 0.24 s");
        h.succeed();
    }

    private static double kickAt(MotionCurves.Figures f, double t) {
        return MotionCurves.moves(f, true, true, t, Double.NaN, Double.NaN, 0, false, 0, false).back() / MotionCurves.KICK_BACK;
    }

    @GameTest(template = EMPTY, batch = "motion_figures")
    public void a_shoulder_weapon_reloads_about_its_own_middle_and_rolls_a_fifth_as_far(GameTestHelper h) {
        MotionCurves.Figures driver = MotionCurves.figures("mag_driver");
        MotionCurves.Moves held = MotionCurves.moves(MotionCurves.PISTOL, false, false, Double.NaN, Double.NaN, 1, 3, false, 0, false);
        MotionCurves.Moves shoulder = MotionCurves.moves(driver, true, false, Double.NaN, Double.NaN, 1.5, 3, false, 0, false);
        h.assertTrue(near(held.dip(), 25) && near(held.roll(), 15), "a held weapon dips 25 degrees and rolls 15: " + held);
        h.assertTrue(near(shoulder.dip(), 25) && near(shoulder.roll(), 3) && near(shoulder.drop(), held.drop()), "a shoulder weapon dips as far and rolls a fifth, 3 degrees (D610): " + shoulder);
        double[] pivot = {-0.2, 0.25, 0.6}, aim = {2.5, 1.5};
        for (int side : new int[]{1, -1}) {
            List<MotionCurves.Step> about = MotionCurves.steps(aim, shoulder, side, pivot), atHand = MotionCurves.steps(aim, held, side, null);
            // the pivot moves only by the drop, then turns with the aim; a point beside it swings round it
            double[] p = MotionCurves.through(about, pivot), expect = MotionCurves.turned(new double[]{pivot[0], pivot[1] - shoulder.drop(), pivot[2]}, aim);
            h.assertTrue(dist(p, expect) < 1e-9, "a shoulder weapon's middle stays where it is as it dips and rolls: " + java.util.Arrays.toString(p));
            double[] muzzle = {pivot[0], pivot[1], pivot[2] - 1}, m = MotionCurves.through(about, muzzle), mid = MotionCurves.through(about, pivot);
            h.assertTrue(near(dist(m, mid), 1) && m[1] < mid[1] - Math.sin(Math.toRadians(20)), "and its muzzle, a block ahead of it, dips round it");
            // a held weapon turns about the hand: the hand's own point moves only by the drop
            double[] hand = MotionCurves.through(atHand, new double[]{0, 0, 0});
            h.assertTrue(dist(hand, MotionCurves.turned(new double[]{0, -held.drop(), 0}, aim)) < 1e-9, "a held weapon turns about the hand");
            // at rest the steps are the aim alone, as WP-14b drew it
            double[] q = {0.1, -0.2, -0.5};
            h.assertTrue(dist(MotionCurves.through(MotionCurves.steps(aim, MotionCurves.Moves.NONE, side, pivot), q), MotionCurves.turned(q, aim)) < 1e-9, "at rest only the aim turns it");
        }
        h.succeed();
    }

    private static double dist(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    @GameTest(template = EMPTY, batch = "motion_figures")
    public void the_launchers_drum_rests_a_quarter_turn_for_each_rocket_spent_and_snaps_round_with_the_shot(GameTestHelper h) {
        h.assertTrue(MotionCurves.drumRest(4, 4) == 0 && MotionCurves.drumRest(3, 4) == 90 && MotionCurves.drumRest(2, 4) == 180 && MotionCurves.drumRest(1, 4) == 270 && MotionCurves.drumRest(0, 4) == 0,
                "a quarter turn a rocket spent; full and empty alike rest as modelled");
        h.assertTrue(MotionCurves.drumRest(5, 5) == 0 && MotionCurves.drumRest(1, 5) == 0 && MotionCurves.drumRest(0, 5) == 90 && MotionCurves.drumRest(7, 4) == 0 && MotionCurves.drumRest(-1, 4) == 0,
                "a larger magazine turns on round the drum; a full one always rests as modelled");
        // chamber k sits at 45 + 90k degrees and is lit while k is below the rockets loaded: the next to fire, the highest lit,
        // stands at the same place whatever is left
        double spot = Double.NaN;
        for (int loaded = 4; loaded >= 1; loaded--) {
            double at = ((45 + 90 * (loaded - 1) + MotionCurves.drumRest(loaded, 4)) % 360 + 360) % 360;
            h.assertTrue(Double.isNaN(spot) || near(at, spot), "the next rocket stands where the last one did: " + at + " and " + spot);
            spot = at;
        }
        // the snap: the short way round, forward through a full drum's turn back to rest, eased at both ends
        h.assertTrue(MotionCurves.turnBetween(270, 0) == 90 && MotionCurves.turnBetween(0, 90) == 90 && MotionCurves.turnBetween(90, 0) == -90 && MotionCurves.turnBetween(0, 180) == 180,
                "a quarter on is forward, a quarter back is back");
        h.assertTrue(MotionCurves.drumSnap(-0.01, 1) == 0 && MotionCurves.drumSnap(0, 1) == 0 && near(MotionCurves.drumSnap(0.04, 1), 0.5) && near(MotionCurves.drumSnap(1, 1), 1) && MotionCurves.drumSnap(Double.NaN, 1) == 0,
                "none before the shot, half way in 0.04 s, round in 0.08 s at the pistol's pace");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_figures")
    public void a_weapons_locked_glow_pulses_at_its_class_pace_and_a_shoulder_weapon_turns_about_its_middle(GameTestHelper h) {
        net.minecraft.world.item.ItemStack launcher = LauncherLookGameTests.launcher("focused_barrel", "standard_warhead", "iron", "iron"), lance = ChargeGameTests.lance();
        for (double t = 0; t < 4; t += 0.17) {
            h.assertTrue(WeaponItem.lockedGlow(launcher, t) == WeaponItem.glowWhileLocked(t, 3) && WeaponItem.lockedGlow(lance, t) == WeaponItem.glowWhileLocked(t, 1.4), "each weapon's own glow pulses at its class's pace at " + t);
        }
        h.assertTrue(WeaponItem.lockedGlow(new net.minecraft.world.item.ItemStack(ModItems.weapon(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, "laser_pistol"))), 0.4) == WeaponItem.glowWhileLocked(0.4), "an unbuilt weapon at the pistol's");
        double[] about = MotionCurves.turnsAbout(true);
        h.assertTrue(about != null && about[0] == 8 && about[1] == 8 && about[2] == 8 && MotionCurves.turnsAbout(false) == null, "a shoulder weapon turns about its model's middle, a held one about the hand");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_figures")
    public void the_drum_snaps_only_for_a_shot_or_a_reloads_end_just_seen_on_a_launcher_drawn_a_moment_before(GameTestHelper h) {
        h.assertTrue(MotionCurves.drumSnaps(0, 90, 1, 2, Double.NaN) && MotionCurves.drumSnaps(270, 0, 0.5, 0, Double.NaN), "a quarter on with a shot just seen, round through a full turn too");
        h.assertTrue(MotionCurves.drumSnaps(90, 0, 1, Double.NaN, -1) && MotionCurves.drumSnaps(90, 0, 1, Double.NaN, 3), "a quarter back as a reload ends, a moment either side");
        h.assertTrue(!MotionCurves.drumSnaps(0, 90, 1, Double.NaN, Double.NaN) && !MotionCurves.drumSnaps(0, 270, 1, Double.NaN, Double.NaN), "another launcher taken in hand, a chamber apart, is simply there");
        h.assertTrue(!MotionCurves.drumSnaps(0, 90, 1, 40, 60), "nor after a shot or reload long gone");
        h.assertTrue(!MotionCurves.drumSnaps(0, 90, 100, 2, Double.NaN), "nor one that fired while it was not being drawn");
        h.assertTrue(!MotionCurves.drumSnaps(0, 180, 1, 2, Double.NaN) && !MotionCurves.drumSnaps(90, 90, 1, 2, Double.NaN), "nor by more or less than a chamber");
        h.succeed();
    }
}
