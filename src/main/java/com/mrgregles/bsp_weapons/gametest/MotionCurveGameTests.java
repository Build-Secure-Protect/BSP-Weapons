package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsClientConfig;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.weapon.MotionCurves;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * WP-14b: way A's moves as numbers (D605, D608), the same the first-person driver draws from: the kick's rise and fall, the reload
 * dip held for the reload's length, the overheat pulse between teal and red, the small sway, the barrel aimed at the point under
 * the crosshair, and the motion setting on by default (D604). How it looks in the hand is TESTING's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MotionCurveGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = EMPTY, batch = "motion_curves")
    public void the_kick_rises_at_once_and_settles_in_a_sixth_of_a_second_slower_at_a_slower_pace(GameTestHelper h) {
        h.assertTrue(MotionCurves.kick(0, 1) == 0 && near(MotionCurves.kick(0.03, 1), 1) && MotionCurves.kick(0.15, 1) == 0 && MotionCurves.kick(-1, 1) == 0 && MotionCurves.kick(1, 1) == 0,
                "nothing before the shot, all of it in three hundredths of a second, back by 0.15 s");
        h.assertTrue(MotionCurves.kick(0.09, 1) > 0 && MotionCurves.kick(0.09, 1) < 1 && MotionCurves.kick(0.15, 2) > 0 && near(MotionCurves.kick(0.06, 2), 1), "on its way back between; twice as slow at twice the pace");
        h.assertTrue(MotionCurves.KICK_BACK > 0.05 && MotionCurves.KICK_BACK < 0.15 && MotionCurves.KICK_RISE > 0 && MotionCurves.KICK_RISE <= 3, "mostly a push back along the barrel, a little rise (the owner's finding on the refined page)");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_curves")
    public void the_reload_dip_eases_in_holds_for_the_reload_and_eases_out_as_it_ends(GameTestHelper h) {
        double len = 3.45;
        h.assertTrue(MotionCurves.reload(0, len, 1) == 0 && near(MotionCurves.reload(0.25, len, 1), 1) && near(MotionCurves.reload(len / 2, len, 1), 1) && near(MotionCurves.reload(len - 0.25, len, 1), 1) && MotionCurves.reload(len, len, 1) == 0,
                "eased in over a quarter second, held, eased out to nothing as the reload ends");
        h.assertTrue(MotionCurves.reload(len + 0.1, len, 1) == 0 && MotionCurves.reload(-0.1, len, 1) == 0 && MotionCurves.reload(0.1, 0, 1) == 0, "nothing outside the reload, nor for one of no length");
        h.assertTrue(near(MotionCurves.reload(0.1, 0.2, 1), 1), "a reload shorter than both eases reaches the dip at its middle");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_curves")
    public void the_overheat_pulses_the_glow_red_and_the_sway_stays_small(GameTestHelper h) {
        int lo = 0xFFFFFF, hi = 0;
        boolean redder = false, tealer = false;
        for (int i = 0; i < 200; i++) {
            int c = WeaponItem.glowWhileLocked(i * 0.013);
            int r = (c >> 16) & 255;
            h.assertTrue(r >= 0x19 && r <= 0xFF, "between teal and red: " + Integer.toHexString(c));
            redder |= r > 0xE0;
            tealer |= r < 0x90;
        }
        h.assertTrue(redder && tealer, "it pulses: near red and back towards teal within a few seconds");
        double mostYaw = 0, mostPitch = 0;
        for (int i = 0; i < 400; i++) {
            double[] s = MotionCurves.sway(i * 0.05, 1);
            h.assertTrue(Math.abs(s[0]) < 0.5 && Math.abs(s[1]) < 0.5, "the sway stays under half a degree: " + s[0] + ", " + s[1]);
            mostYaw = Math.max(mostYaw, Math.abs(s[0]));
            mostPitch = Math.max(mostPitch, Math.abs(s[1]));
        }
        h.assertTrue(mostYaw > 0.3 && mostPitch > 0.2, "and it is seen: " + mostYaw + ", " + mostPitch);
        // a figure-eight: the pitch goes up and down twice for each time the yaw goes side to side
        double p = MotionCurves.SWAY_PERIOD;
        h.assertTrue(Math.abs(MotionCurves.sway(p / 4, 1)[1]) < 1e-9 && Math.abs(MotionCurves.sway(p / 8, 1)[1]) > 0.2 && Math.abs(MotionCurves.sway(p / 4, 1)[0]) > 0.3,
                "the pitch is level where the yaw is furthest out, and furthest between: a figure-eight");
        // with the motion setting off there is no sway, and with it on there is (D604)
        MotionCurves.Moves off = MotionCurves.moves(MotionCurves.PISTOL, false, false, Double.NaN, Double.NaN, Double.NaN, 0, false, p / 4, false);
        MotionCurves.Moves on = MotionCurves.moves(MotionCurves.PISTOL, false, false, Double.NaN, Double.NaN, Double.NaN, 0, false, p / 4, true);
        h.assertTrue(off.swayYaw() == 0 && off.swayPitch() == 0 && Math.abs(on.swayYaw()) > 0.3, "the setting off stills the sway: " + off + " against " + on);
        h.assertTrue(WeaponsClientConfig.WEAPON_MOTION.getDefault(), "the sway and the kick are on unless a player turns them off (D604)");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_curves")
    public void every_held_barrel_is_turned_so_its_own_bore_meets_the_point_under_the_crosshair(GameTestHelper h) throws Exception {
        for (String weapon : com.mrgregles.bsp_weapons.registry.ModItems.WEAPONS) {
            double[] bore = com.mrgregles.bsp_weapons.weapon.FirstPersonFit.bore(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, weapon));
            h.assertTrue(bore != null, weapon + " has its bore");
            com.google.gson.JsonObject display;
            try (var in = MotionCurveGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/" + weapon + ".json")) {
                display = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("display");
            }
            for (boolean left : new boolean[]{false, true}) {
                com.google.gson.JsonObject t = display.getAsJsonObject(left ? "firstperson_lefthand" : "firstperson_righthand");
                double[] tr = vec(t, "translation", 0), ro = vec(t, "rotation", 0), sc = vec(t, "scale", 1);
                for (int k = 0; k < 3; k++) tr[k] /= 16; // a model's translation is in sixteenths, as the game reads it
                double[] at = MotionCurves.placed(left, tr, ro, sc, bore), hand = {(left ? -1 : 1) * MotionCurves.HAND_X, MotionCurves.HAND_Y, MotionCurves.HAND_Z};
                for (double d : new double[]{1, MotionCurves.AIM_NEAREST, 20, 64, MotionCurves.AIM_FARTHEST, 1e6}) {
                    double[] turn = MotionCurves.aimAt(hand, at, d), miss = MotionCurves.missAt(hand, at, d, turn);
                    String where = weapon + (left ? ", left hand" : "") + ", " + d + " blocks: turned " + turn[0] + "°, " + turn[1] + "°, misses by " + miss[0] + ", " + miss[1];
                    h.assertTrue(Math.abs(miss[0]) < 1e-3 && Math.abs(miss[1]) < 1e-3, "its bore's line meets the crosshair's point: " + where);
                    h.assertTrue(Math.abs(turn[0]) < 6 && Math.abs(turn[1]) < 6, "and the turn is a few degrees at most, a wall in front aimed at no nearer than 8 blocks: " + where);
                }
                // turned straight ahead, every bore would miss: the aim is the turn, not the model's placement
                double[] straight = MotionCurves.missAt(hand, at, 20, new double[]{0, 0});
                h.assertTrue(Math.hypot(straight[0], straight[1]) > 0.05, weapon + ": straight ahead its bore passes the crosshair's point off to the side");
            }
        }
        // the pistol's bore, worked by hand from its display: about 0.62 right of the eye and 0.36 below, in the right hand
        double[] pistol = MotionCurves.placed(false, new double[]{1 / 16.0, 2 / 16.0, 0}, new double[]{0, 180, 0}, new double[]{0.3, 0.3, 0.3},
                com.mrgregles.bsp_weapons.weapon.FirstPersonFit.bore(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, "laser_pistol")));
        h.assertTrue(Math.abs(MotionCurves.HAND_X + pistol[0] - 0.6225) < 1e-3 && Math.abs(MotionCurves.HAND_Y + pistol[1] + 0.3575) < 1e-3 && pistol[2] < 0, "the pistol's bore is placed as the game places it: " + java.util.Arrays.toString(pistol));
        h.succeed();
    }

    private static double[] vec(com.google.gson.JsonObject t, String key, double none) {
        if (!t.has(key)) return new double[]{none, none, none};
        var a = t.getAsJsonArray(key);
        return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
    }
}
