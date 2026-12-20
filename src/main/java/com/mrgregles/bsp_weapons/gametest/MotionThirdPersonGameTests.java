package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.MotionCurves;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * WP-14d: a weapon as others see it (D602, R6), the same numbers the client's arm poses, in-hand turn and shoulder layer use: one
 * arm raised for the pistol and both for the rifle, the Lance and the Arc Disruptor, pointing where the player looks; the weapon
 * laid along the raised arm, muzzle ahead and top up, rolled inward as it reloads; three fifths of the kick and dip seen, lifting
 * and pushing back the arms or the shoulder weapon; the hand on a shoulder weapon's grip. How it looks in a client is TESTING's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MotionThirdPersonGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final List<String> HELD = List.of("laser_pistol", "pulse_repeater_rifle", "longshot_lance", "arc_disruptor");

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = EMPTY, batch = "motion_third")
    public void the_pistol_is_raised_with_one_arm_and_the_rifle_the_lance_and_the_arc_disruptor_with_both(GameTestHelper h) {
        h.assertTrue(!MotionCurves.twoArms("laser_pistol"), "the pistol in one hand");
        for (String c : List.of("pulse_repeater_rifle", "longshot_lance", "arc_disruptor")) h.assertTrue(MotionCurves.twoArms(c), c + " in both");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_third")
    public void a_raised_arm_points_where_its_player_looks_and_lifts_and_pushes_back_with_the_kick(GameTestHelper h) {
        for (int side : new int[]{1, -1}) for (double pitch : new double[]{-0.6, 0, 0.5}) for (double yaw : new double[]{-0.3, 0, 0.4}) {
            double[] hold = MotionCurves.aimedArm(true, side, pitch, yaw, MotionCurves.Seen.NONE), steady = MotionCurves.aimedArm(false, side, pitch, yaw, MotionCurves.Seen.NONE);
            // the arm's length runs where the head looks: a model part's down turned by its pitch and yaw
            double[] along = armDirection(hold), look = armDirection(new double[]{-Math.PI / 2 + pitch, yaw});
            h.assertTrue(angle(along, look) < Math.toDegrees(MotionCurves.HOLD_ARM_OUT) + 1e-6 && near(hold[2], 0), "the holding arm points where the head looks: " + angle(along, look));
            // a touch inward, as the game draws a bow: towards the player's middle (a model's right side is -x)
            double[] level = armDirection(MotionCurves.aimedArm(true, side, 0, 0, MotionCurves.Seen.NONE));
            h.assertTrue(side * level[0] > 0.05, "the holding arm turns a touch inward, not out: " + level[0]);
            h.assertTrue(near(steady[0], hold[0]) && near(steady[1] - yaw, side * MotionCurves.STEADY_ARM_IN) && near(hold[1] - yaw, -side * MotionCurves.HOLD_ARM_OUT), "the steadying arm raised as high, turned inward to the weapon");
        }
        MotionCurves.Seen kick = new MotionCurves.Seen(1.5, 0.06, 0), dip = new MotionCurves.Seen(-15, 0, 15);
        double[] rest = MotionCurves.aimedArm(true, 1, 0, 0, MotionCurves.Seen.NONE), kicked = MotionCurves.aimedArm(true, 1, 0, 0, kick), dipped = MotionCurves.aimedArm(true, 1, 0, 0, dip);
        h.assertTrue(kicked[0] < rest[0] && near(rest[0] - kicked[0], Math.toRadians(1.5)) && near(kicked[2], 0.06 * 16), "a shot lifts the arm by the muzzle's lift and pushes it back: " + kicked[0] + ", " + kicked[2]);
        h.assertTrue(dipped[0] > rest[0], "a reload lowers it");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_third")
    public void a_raised_weapon_lies_along_its_arm_muzzle_ahead_and_top_up_and_rolls_inward_as_it_reloads(GameTestHelper h) throws Exception {
        for (String weapon : HELD) {
            JsonObject display;
            try (var in = MotionThirdPersonGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/" + weapon + ".json")) {
                display = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("display");
            }
            for (int side : new int[]{1, -1}) {
                JsonArray r = display.getAsJsonObject(side > 0 ? "thirdperson_righthand" : "thirdperson_lefthand").getAsJsonArray("rotation");
                double[] rot = {r.get(0).getAsDouble(), r.get(1).getAsDouble() * side, r.get(2).getAsDouble() * side}; // the game turns a left hand's y and z the other way
                for (double pitch : new double[]{-0.6, 0, 0.5}) {
                    double[] arm = MotionCurves.aimedArm(true, side, pitch, 0.2, MotionCurves.Seen.NONE);
                    double[] muzzle = held(arm, MotionCurves.wrist(side, MotionCurves.Seen.NONE), rot, new double[]{0, 0, 1}), top = held(arm, MotionCurves.wrist(side, MotionCurves.Seen.NONE), rot, new double[]{0, 1, 0});
                    String where = weapon + (side < 0 ? ", left arm" : "") + ", looking " + pitch;
                    h.assertTrue(angle(muzzle, armDirection(arm)) < 1e-3, where + ": its muzzle runs along the raised arm, where its player looks: " + angle(muzzle, armDirection(arm)));
                    double[] up = MotionCurves.through(List.of(new MotionCurves.Step(MotionCurves.Step.ABOUT_Y, Math.toDegrees(arm[1]), 0, 0), new MotionCurves.Step(MotionCurves.Step.ABOUT_X, Math.toDegrees(arm[0] + Math.PI / 2), 0, 0)), new double[]{0, -1, 0});
                    h.assertTrue(angle(top, up) < 1e-3, where + ": its top is up, square to the look: " + angle(top, up));
                }
                // as it reloads it rolls inward: its top towards the player's middle (a model's right side is -x)
                double[] arm = MotionCurves.aimedArm(true, side, 0, 0, MotionCurves.Seen.NONE);
                double[] top = held(arm, MotionCurves.wrist(side, new MotionCurves.Seen(0, 0, 15)), rot, new double[]{0, 1, 0});
                h.assertTrue(side * top[0] > Math.sin(Math.toRadians(14)), weapon + (side < 0 ? ", left arm" : "") + ": it rolls its top inward as it reloads: " + top[0]);
            }
        }
        h.succeed();
    }

    /** A direction of a held weapon's model in the player model's space (x the player's left, y down, z back), as the game draws it in a hand. */
    private static double[] held(double[] arm, List<MotionCurves.Step> wrist, double[] display, double[] v) {
        // the item's display turn: about x, then y, then z, as the game's item transform applies it
        double[] p = MotionCurves.through(List.of(new MotionCurves.Step(MotionCurves.Step.ABOUT_X, display[0], 0, 0), new MotionCurves.Step(MotionCurves.Step.ABOUT_Y, display[1], 0, 0),
                new MotionCurves.Step(MotionCurves.Step.ABOUT_Z, display[2], 0, 0)), v);
        p = MotionCurves.through(wrist, p);
        // the game's own hold at the hand: a quarter back about x, a half about y; then the arm's own turn, its yaw over its pitch
        p = MotionCurves.through(List.of(new MotionCurves.Step(MotionCurves.Step.ABOUT_X, -90, 0, 0), new MotionCurves.Step(MotionCurves.Step.ABOUT_Y, 180, 0, 0)), p);
        return MotionCurves.through(List.of(new MotionCurves.Step(MotionCurves.Step.ABOUT_Y, Math.toDegrees(arm[1]), 0, 0), new MotionCurves.Step(MotionCurves.Step.ABOUT_X, Math.toDegrees(arm[0]), 0, 0)), p);
    }

    /** Where an arm's length runs (its own down) for a pitch and yaw as a model part takes them. */
    private static double[] armDirection(double[] arm) {
        return MotionCurves.through(List.of(new MotionCurves.Step(MotionCurves.Step.ABOUT_Y, Math.toDegrees(arm[1]), 0, 0), new MotionCurves.Step(MotionCurves.Step.ABOUT_X, Math.toDegrees(arm[0]), 0, 0)), new double[]{0, 1, 0});
    }

    private static double angle(double[] a, double[] b) {
        double dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2], la = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]), lb = Math.sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2]);
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot / (la * lb)))));
    }

    @GameTest(template = EMPTY, batch = "motion_third")
    public void others_see_three_fifths_of_the_kick_and_dip_and_the_whole_roll(GameTestHelper h) {
        MotionCurves.Figures launcher = MotionCurves.figures("siege_launcher");
        MotionCurves.Moves kick = MotionCurves.moves(launcher, true, true, MotionCurves.KICK_UP * launcher.pace(), Double.NaN, Double.NaN, 0, false, 0, false);
        MotionCurves.Seen s = MotionCurves.seen(kick);
        h.assertTrue(near(s.lift(), 0.6 * 2 * MotionCurves.KICK_RISE) && near(s.back(), 0.6 * 2 * MotionCurves.KICK_BACK) && s.roll() == 0, "the launcher's kick seen at three fifths, its own size: " + s);
        MotionCurves.Seen dip = MotionCurves.seen(MotionCurves.moves(MotionCurves.PISTOL, false, false, Double.NaN, Double.NaN, 1, 3, false, 0, false));
        h.assertTrue(near(dip.lift(), -0.6 * MotionCurves.RELOAD_DIP) && near(dip.roll(), MotionCurves.RELOAD_ROLL) && dip.back() == 0, "a reload seen as a dip of 15 degrees and the whole roll: " + dip);
        // on the shoulder: about the point it rests on, pushed back along it and its muzzle lifted
        List<MotionCurves.Step> steps = MotionCurves.onShoulder(s);
        double[] rest = MotionCurves.through(steps, new double[]{0, 0, 0}), muzzle = MotionCurves.through(steps, new double[]{0, 0, 1});
        h.assertTrue(near(rest[2], -s.back()) && near(rest[1], 0) && near(muzzle[1] - rest[1], Math.sin(Math.toRadians(s.lift()))), "a shoulder weapon is pushed back and its muzzle lifts about where it rests: " + java.util.Arrays.toString(muzzle));
        h.assertTrue(MotionCurves.through(MotionCurves.onShoulder(dip), new double[]{0, 0, 1})[1] < 0, "and dips as it reloads");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_third")
    public void a_shoulder_weapons_hand_is_on_its_grip_turned_with_the_head(GameTestHelper h) {
        double[] rest = MotionCurves.gripArm(0, 0.3, MotionCurves.Seen.NONE), kicked = MotionCurves.gripArm(0, 0.3, new MotionCurves.Seen(6, 0.1, 0)), up = MotionCurves.gripArm(-0.4, 0.3, MotionCurves.Seen.NONE);
        h.assertTrue(near(rest[0], Math.toRadians(-50)) && near(rest[1], 0.3), "forward and down to the grip, turned with the head: " + java.util.Arrays.toString(rest));
        h.assertTrue(near(up[0], rest[0] - 0.4), "pitched with the head as the weapon is, looking up or down");
        h.assertTrue(near(kicked[0], Math.toRadians(-50 - 0.3 * 6)), "lifting with three tenths of the weapon's lift");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "motion_third")
    public void only_a_player_aims_and_each_class_with_its_own_arms(GameTestHelper h) {
        net.minecraft.world.entity.player.Player player = h.makeMockPlayer();
        java.util.function.Function<String, net.minecraft.world.item.ItemStack> bare = c -> new net.minecraft.world.item.ItemStack(com.mrgregles.bsp_weapons.registry.ModItems.weapon(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, c)));
        h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(player, bare.apply("laser_pistol")) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_ONE_ARM, "the pistol with one arm");
        for (String c : List.of("pulse_repeater_rifle", "longshot_lance", "arc_disruptor")) h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(player, bare.apply(c)) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_TWO_ARMS, c + " with both");
        h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(player, ChargeGameTests.lance()) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_TWO_ARMS, "a built Lance with both");
        h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(player, LauncherLookGameTests.launcher("focused_barrel", "standard_warhead", "iron", "iron")) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_GRIP, "a built launcher on the shoulder, the hand on its grip");
        for (String c : List.of("mag_driver", "siege_launcher")) h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(player, bare.apply(c)) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_NONE, "an unbuilt " + c + ", drawn on no shoulder, is not aimed as a pistol");
        h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(null, bare.apply("laser_pistol")) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_NONE
                && com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_NONE, "nobody but a player, nothing but a weapon");
        // the weapon is laid along an arm only while that arm is still about where the pose raised it this frame
        h.assertTrue(MotionCurves.stillRaised(true, 0) && !MotionCurves.stillRaised(false, 0) && !MotionCurves.stillRaised(true, 0.3) && !MotionCurves.stillRaised(true, 1),
                "raised this frame: laid along it, however a swing or a crouch then moves the arm; not raised, or laid out by the game for swimming or crawling: left as it is");
        // the game lowers both arms crouching, after the poses: an aimed arm and a grip arm are set that much higher, so they still point where the head looks
        for (double pitch : new double[]{-1, 0, 0.8}) {
            double set = MotionCurves.crouched(MotionCurves.aimedArm(true, 1, pitch, 0, MotionCurves.Seen.NONE)[0], true);
            h.assertTrue(near(set + 0.4, MotionCurves.aimedArm(true, 1, pitch, 0, MotionCurves.Seen.NONE)[0]) && MotionCurves.crouched(set, false) == set, "crouching, the aim is where the head looks once the game lowers the arm: " + set);
        }
        // nobody else aims: a zombie and an armour stand holding a pistol, and a built Mag Driver is gripped on the shoulder as the launcher is
        net.minecraft.world.entity.monster.Zombie zombie = h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, new net.minecraft.core.BlockPos(2, 2, 2));
        net.minecraft.world.entity.decoration.ArmorStand stand = h.spawn(net.minecraft.world.entity.EntityType.ARMOR_STAND, new net.minecraft.core.BlockPos(4, 2, 2));
        try {
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(zombie, bare.apply("laser_pistol")) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_NONE
                    && com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(stand, bare.apply("pulse_repeater_rifle")) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_NONE, "a zombie and an armour stand hold weapons as the game holds anything");
        } finally {
            zombie.discard();
            stand.discard();
        }
        h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.heldPose(player, MagDriverGameTests.driver()) == com.mrgregles.bsp_weapons.item.WeaponItem.POSE_GRIP, "a built Mag Driver on the shoulder, the hand on its grip");
        h.succeed();
    }
}
