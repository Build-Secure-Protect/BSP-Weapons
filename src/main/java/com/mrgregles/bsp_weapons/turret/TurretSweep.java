package com.mrgregles.bsp_weapons.turret;

/** The Sweep (D789): while a turret that works by itself sees nobody to shoot, its head swings from side to side and rests a moment at each end. A look only: the server's gun stays where it is. */
public final class TurretSweep {
    /** How far to each side it swings, in radians: less than the half circle of a turret without a Drive. */
    public static final double SIDE = 0.8;
    /** Seconds of one swing there and back. */
    public static final double ROUND = 6;
    private static final double UP = 0.02;

    private TurretSweep() {
    }

    /** Where the head is {@code seconds} into it. Turrets that stand together are given their own {@code start}, 0 to 1, so they do not swing as one. */
    public static TurretAim.Pose at(double seconds, double start) {
        double u = seconds / ROUND + start;
        u -= Math.floor(u);
        double side = u < 0.4 ? -1 + 2 * ease(u / 0.4) : u < 0.5 ? 1 : u < 0.9 ? 1 - 2 * ease((u - 0.5) / 0.4) : -1;
        return new TurretAim.Pose(side * SIDE, UP);
    }

    /** From 0 to 1, slow at both ends. */
    public static double ease(double q) {
        double s = Math.max(0, Math.min(1, q));
        return s * s * (3 - 2 * s);
    }
}
