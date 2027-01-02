package com.mrgregles.bsp_weapons.turret;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * How a Siege turret moves (D919, Dead Weight): a shot slams its barrels straight back and rocks the house on its foot, the loading
 * wheel then turns on by one chamber to a hard stop, and its muzzles glow as they cool; a beam has it lean back and tremble. And what is
 * heard as it unfolds and folds up (D922). Nothing here needs a client, so the tests can ask it. Lengths are in pixels, times in seconds.
 */
public final class SiegeMotion {
    /** Seconds a shot's recoil lasts, all told; its muzzles glow for this long. */
    public static final double HOME = 1.5, COOLS = 2.6;
    /** How far the house tips back at the height of a shot, in radians, and the seconds over which it settles after. */
    static final double TIP = 0.018, SETTLES = 1.1;
    /** How far back it leans while it burns, as a share of a shot's, and how far it and its barrels tremble. */
    private static final double LEANS = 0.25, TREMBLES = 0.05, BARRELS = 0.13;
    /** How far a burning beam holds its barrels back. */
    private static final double HELD = 0.5;
    /** A full turn has six chambers, the Trident's three. */
    private static final double TAU = Math.PI * 2;
    /** How the Trident's chamber turns, in chambers a second: while it burns and while it stands ready. */
    public static final double BURNS = 1.2, IDLES = 0.1;

    /** What is heard as it unfolds or folds up. */
    public enum Sound {
        NONE, GROAN, STAMP, LOCK
    }

    /** At this share of the way out {@code out} is heard as it unfolds and {@code in} as it folds up. */
    public record Moment(double at, Sound out, Sound in) {
    }

    /** Its legs drop and stamp down, the house rises onto them, the barrels run out and lock. */
    public static final List<Moment> MOMENTS = List.of(
            new Moment(0.02, Sound.GROAN, Sound.LOCK), new Moment(0.13, Sound.GROAN, Sound.NONE), new Moment(0.25, Sound.GROAN, Sound.GROAN),
            new Moment(0.38, Sound.STAMP, Sound.STAMP), new Moment(0.48, Sound.GROAN, Sound.NONE), new Moment(0.59, Sound.STAMP, Sound.GROAN),
            new Moment(0.7, Sound.GROAN, Sound.NONE), new Moment(0.83, Sound.GROAN, Sound.GROAN), new Moment(0.97, Sound.LOCK, Sound.LOCK));

    private SiegeMotion() {
    }

    /** How far a shot has thrown the barrels back, 0 to 1: back in less than a tenth of a second, home in a second and a half. */
    public static double blow(double s) {
        return s < 0 ? 0 : s < 0.08 ? s / 0.08 : s < HOME ? Math.pow(1 - (s - 0.08) / (HOME - 0.08), 2.2) : 0;
    }

    /** How far the house is tipped back after a shot, as a share of the most: with the barrels, then it settles. It never tips forward. */
    public static double rocks(double s) {
        return blow(s) + (s > 0 && s < SETTLES ? Math.sin(s * 21) * Math.exp(-s * 4.5) * 0.35 * (1 - s / SETTLES) : 0);
    }

    /** How hot a shot has left the muzzles, 0 to 1. */
    public static double glows(double s) {
        return s < 0 ? 0 : 0.8 * Math.max(0, 1 - s / COOLS);
    }

    /** When the next round is brought round, in seconds after a shot: between the barrels' coming home and the next shot, however quick that is. */
    public static double[] loads(double reload) {
        return new double[]{Math.min(HOME, reload * 0.5), Math.min(2.4, reload * 0.85)};
    }

    /** How far the wheel has turned on since a shot, in chambers: faster and faster, then it hits its stop and springs back a little. */
    public static double turned(double s, double reload) {
        double[] at = loads(reload);
        if (s <= at[0]) return 0;
        double q = (s - at[0]) / (at[1] - at[0]);
        if (q < 1) return Math.pow(q, 2.4);
        double after = s - at[1];
        return 1 - 0.07 * Math.abs(Math.sin(after * 26)) * Math.exp(-after * 11);
    }

    /** The turn of one chamber, in radians. */
    public static double chamber(TurretSpec spec) {
        return TAU / (SiegeLook.triple(spec) ? 3 : 6);
    }

    /** How far a burning beam holds the barrels back at this moment, in the kick's own measure: straight back, and trembling. */
    public static double strains(TurretSpec spec, double now) {
        return (HELD + BARRELS * Math.sin(now * 60)) / SiegeLook.thrown(spec);
    }

    /**
     * Where a shot, or a burning beam, has moved the house and all it carries, in the turret's own frame; its foot and its legs stand as
     * they did. It slides back no further than its own space reaches, and tips over the back edge of its foot. A beam's only slides, so
     * that its barrels go on pointing where it burns.
     */
    public static Matrix4f house(TurretSpec spec, double turn, double rocks, double leans, double now) {
        double back = SiegeLook.slides(spec) * (rocks + LEANS * leans), side = TREMBLES * leans * Math.sin(now * 71);
        return TurretLook.yaw(turn).translate((float) side, 0, (float) -back)
                .translate(0, SiegeLook.heel(spec), -SiegeLook.EDGE).rotateX((float) (-TIP * rocks)).translate(0, -SiegeLook.heel(spec), SiegeLook.EDGE)
                .mul(TurretLook.yaw(-turn));
    }

    /** What it passed from one share of the way out to another, in the order it did. */
    public static List<Moment> passed(double from, double to) {
        List<Moment> all = new ArrayList<>();
        if (to > from) {
            for (Moment m : MOMENTS) if (m.at > from && m.at <= to) all.add(m);
        } else for (int i = MOMENTS.size() - 1; i >= 0; i--) if (MOMENTS.get(i).at <= from && MOMENTS.get(i).at > to) all.add(MOMENTS.get(i));
        return all;
    }
}
