package com.mrgregles.bsp_weapons.weapon;

import net.minecraft.util.Mth;

/**
 * How a Plasma Grenade, its burst and its pool look at each moment (D684 to D686), as on the confirmed page: figures only, so the
 * renderers ({@code client/PlasmaFlask}, {@code client/PlasmaBloom}, {@code client/PlasmaPoolRenderer}) and the tests share them.
 * Times are in seconds, from the release for the grenade and from the burst for the rest.
 */
public final class PlasmaLook {
    /** The plasma as it is carried, blinked on, blinked off, and on in the fuse's last second, when it is nearly white. */
    public enum Look {
        REST, LIT, DARK, WHITE;

        /** What its pieces' models end with. */
        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** The tube's axis and the lever's hinge, in the model's block of space: the pieces are placed by the whole flask, whose lever stands out to one side. */
    public static final float AXIS_X = 7.5f / 16, AXIS_Z = 0.5f, HINGE_X = 9.5f / 16, HINGE_Y = 14f / 16;

    /** The Bloom: how long it is drawn, and how many cubes make its dome. */
    public static final double BLOOM = 1;
    public static final int CUBES = 700;
    private static final double LAST_SECOND = ThrownGrenade.FUSE_TICKS / 20.0 - 1;

    private PlasmaLook() {
    }

    // ---- the grenade ----

    /** A thrown grenade's look; from further off than its warning carries (D456) it is drawn dark. */
    public static Look thrown(double seconds, boolean near) {
        if (!near || !ThrownGrenade.blinkOn(seconds)) return Look.DARK;
        return seconds > LAST_SECOND ? Look.WHITE : Look.LIT;
    }

    /** How far the plasma has turned about the tube's axis, in radians: steadily while carried, faster and faster over the fuse. */
    public static double turned(double seconds, boolean burning) {
        return burning ? 1.2 * seconds + 1.4 * seconds * seconds : 1.2 * seconds;
    }

    /** How far the lever has sprung open, in radians: all the way within 0.15 seconds of leaving the hand. */
    public static double lever(double seconds) {
        return 1.9 * Mth.clamp(seconds / 0.15, 0, 1);
    }

    /** D685: how many of the five lamps are lit at this Damage level, one for every two. */
    public static int lamps(int power) {
        return Mth.clamp(power / 2, 0, 5);
    }

    // ---- the burst ----

    /** The dome's size as a share of the burst's reach: all of it after three tenths of a second. */
    public static double swell(double b) {
        return 1 - Math.pow(1 - Mth.clamp(b / 0.3, 0, 1), 3);
    }

    /** How far the dome has fallen flat, 0 to 1. */
    public static double fallen(double b) {
        return Mth.clamp((b - 0.35) / 0.6, 0, 1);
    }

    // ---- the pool ----

    /**
     * Whether a patch of the pool is seen: it appears as the dome comes down and dries up in the pool's last moments, the edge
     * before the middle. {@code away} is its distance from the burst as a share of the pool's radius, {@code roll} its own chance.
     */
    public static boolean patch(double b, double away, float roll) {
        double left = PlasmaPoolEntity.LASTS / 20.0 - b;
        return b >= 0.55 + 0.35 * roll && left >= 1.6 * (1 - away * 0.6) * roll + away * 0.5;
    }

    /** The plasma's swell at a place in the world, about -3 to 3. It follows the world and not the pool, so pools that overlap show as one. */
    public static double wave(double x, double z, double time) {
        return Math.sin(x * 2.6 + time * 1.7) + Math.sin(z * 2.9 - time * 1.3) + Math.sin((x + z) * 1.9 + time);
    }

    /** How high the plasma stands above its floor there. */
    public static double height(double wave) {
        return 0.05 + 0.05 * Mth.clamp(wave / 2 + 0.5, 0, 1);
    }

    /** A chance of 0 to 1 that is always the same for the same three numbers. */
    public static float roll(int x, int y, int z) {
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        h = (h ^ h >>> 13) * 1274126177;
        return Integer.remainderUnsigned(h ^ h >>> 16, 1000) / 1000f;
    }
}
