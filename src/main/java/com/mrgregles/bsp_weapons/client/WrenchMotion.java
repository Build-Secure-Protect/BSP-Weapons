package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.turret.TurretSweep;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/** The Tap (D791): the wrench is raised and brought down on the turret as this player uses it. And its worm wheel, which turns with each tap and each change of mode. */
public final class WrenchMotion {
    private static final double RAISED = 0.175, DOWN = 0.275, WHOLE = TurretWrenchItem.TAP / 20.0;
    /** How far the wheel turns for one mode on, and for a tap; and how fast it follows, as the share of the way left it goes in a second. */
    private static final double STEP = Math.PI / 3, TURN = Math.PI / 2, FOLLOW = 9;
    private static long usedAt, seenAt;
    private static double wheel, extra;
    private static int mode = -1;
    private static double goal;

    private WrenchMotion() {
    }

    static void register() {
        TurretWrenchItem.USED = () -> {
            if (seconds() < WHOLE) return; // a button held down
            usedAt = System.nanoTime();
            extra += TURN;
        };
    }

    private static double seconds() {
        return usedAt == 0 ? 1e9 : (System.nanoTime() - usedAt) / 1e9;
    }

    /** How far the held wrench's wheel has turned. */
    static double wheel(ItemStack stack) {
        long now = System.nanoTime();
        int n = TurretWrenchItem.modeOf(stack).ordinal(), all = TurretWrenchItem.Mode.values().length;
        if (mode < 0) mode = n;
        if (n != mode) {
            goal += (Math.floorMod(n - mode, all) == 1 ? 1 : -1) * STEP;
            mode = n;
        }
        double dt = Math.min(0.1, (now - seenAt) / 1e9), to = goal + extra;
        seenAt = now;
        return wheel += (to - wheel) * (1 - Math.exp(-FOLLOW * dt));
    }

    /** First person: the game's own place for the hand with the tap on it, or false for no tap, which leaves the hand to the game. */
    public static boolean apply(PoseStack pose, HumanoidArm arm) {
        double t = seconds();
        if (t >= WHOLE) return false;
        float lift = (float) (t < RAISED ? TurretSweep.ease(t / RAISED) : t < DOWN ? 1 - TurretSweep.ease((t - RAISED) / (DOWN - RAISED)) : 0);
        float hit = (float) (t < RAISED ? 0 : t < DOWN ? Math.pow((t - RAISED) / (DOWN - RAISED), 2) : 1 - TurretSweep.ease((t - DOWN) / (WHOLE - DOWN)));
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(side * (0.56f - 0.15f * hit), -0.52f + 0.15f * lift + 0.057f * hit, -0.72f - 0.265f * hit);
        pose.mulPose(new Quaternionf().rotateX(0.6f * lift - 0.75f * hit));
        return true;
    }
}
