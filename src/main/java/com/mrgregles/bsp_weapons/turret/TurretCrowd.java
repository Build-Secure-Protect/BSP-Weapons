package com.mrgregles.bsp_weapons.turret;

import java.util.Arrays;

/**
 * Which of many turrets in sight are drawn in full (D794): the nearest few, by what was drawn the frame before, and any that stand as near as the last of them. Nothing here needs a
 * client, so the tests can ask it.
 */
public final class TurretCrowd {
    /** One already in full stays so until it is this much further, squared, than the last that would be: two at one distance do not flicker. */
    private static final double HOLD = 1.1;
    private double[] seen = new double[32];
    private int count;
    private long frame = Long.MIN_VALUE;
    private double cut = Double.MAX_VALUE;

    /** Whether one at this squared distance is drawn in full in this frame, when {@code most} may be. {@code was}: whether it was the last time. */
    public boolean full(long frame, double distance, int most, boolean was) {
        if (frame != this.frame) {
            cut = cut(seen, count, most);
            count = 0;
            this.frame = frame;
        }
        if (count == seen.length) seen = Arrays.copyOf(seen, count * 2);
        seen[count++] = distance;
        return most > 0 && distance <= (was ? cut * HOLD : cut);
    }

    /** The squared distance of the last of the {@code most} nearest; no limit with fewer than that. */
    static double cut(double[] seen, int count, int most) {
        if (most <= 0) return -1;
        if (count <= most) return Double.MAX_VALUE;
        double[] all = Arrays.copyOf(seen, count);
        Arrays.sort(all);
        return all[most - 1];
    }
}
