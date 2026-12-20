package com.mrgregles.bsp_weapons.weapon;

/**
 * Way A's moves as numbers (D605, D608): how far the kick, the reload dip, the overheat pulse and the idle sway have gone at a time
 * after each began, and the small turn that aims a held barrel at the point under the crosshair (R10). Plain maths with no client
 * class in it, so the first-person driver and the tests read the same figures. Times are in seconds; pace stretches every move
 * (1 is the pistol's; the figures by class are 14c's).
 */
public final class MotionCurves {
    /** The kick: how far back along the barrel, in blocks, and how far the muzzle rises, in degrees, at its height. */
    public static final double KICK_BACK = 5 * 0.3 / 16, KICK_RISE = 2.5;
    /** The kick's rise and fall, in seconds at the pistol's pace. */
    public static final double KICK_UP = 0.03, KICK_DOWN = 0.12;
    /** The reload: how far the muzzle dips and the weapon rolls inward, in degrees, and how far it drops, in blocks; the ease in and out, in seconds. */
    public static final double RELOAD_DIP = 25, RELOAD_ROLL = 15, RELOAD_DROP = 2 * 0.3 / 16, RELOAD_EASE = 0.25;
    /** The idle sway: its period in seconds and its swing in degrees (yaw, pitch). */
    public static final double SWAY_PERIOD = 2.6, SWAY_YAW = 0.45, SWAY_PITCH = 0.3;
    /** How far a held weapon's barrel aims ahead when nothing is under the crosshair, and the nearest and farthest it aims, in blocks. */
    public static final double AIM_DEFAULT = 32, AIM_NEAREST = 8, AIM_FARTHEST = 128; // never nearer than 8: a wall in front must not swing a long weapon across the view
    /** The nearest a shoulder weapon aims: its long tube beside the eye stays two degrees or more off the crosshair (13d1's rule) however near the wall. */
    public static final double SHOULDER_AIM_NEAREST = 16;

    private MotionCurves() {
    }

    private static double smooth(double x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    /** The kick's share, 0 to 1, at {@code t} seconds after the shot: up quickly, back over a sixth of a second at the pistol's pace. */
    public static double kick(double t, double pace) {
        if (!(t >= 0) || !(pace > 0)) return 0;
        double up = KICK_UP * pace, down = KICK_DOWN * pace;
        return t < up ? smooth(t / up) : smooth(1 - (t - up) / down);
    }

    /** The reload dip's share, 0 to 1, at {@code t} seconds into a reload of {@code length} seconds: eased in, held, eased out as it ends. */
    public static double reload(double t, double length, double pace) {
        if (!(t >= 0) || !(length > 0) || t > length) return 0;
        double ease = Math.min(RELOAD_EASE * Math.max(pace, 0), length / 2);
        if (ease <= 0) return 1;
        return smooth(Math.min(t, length - t) / ease);
    }

    /** The overheat pulse, 0 to 1, at {@code t} seconds: how red the glow is while the lock lasts. */
    public static double lockPulse(double t, double pace) {
        return 0.55 + 0.45 * Math.sin(t * 12 / Math.max(pace, 0.01));
    }

    /** The idle sway at {@code t} seconds, a small figure-eight: {yaw, pitch} in degrees. */
    public static double[] sway(double t, double pace) {
        double w = 2 * Math.PI * t / (SWAY_PERIOD * Math.max(pace, 0.01));
        return new double[]{SWAY_YAW * Math.sin(w), SWAY_PITCH * Math.sin(2 * w)};
    }

    /** The place in the hand of the first person, from the eye, in blocks (x right, y up, z ahead negative): the game's own, for a right hand; a left hand's x is the other way. */
    public static final double HAND_X = 0.56, HAND_Y = -0.52, HAND_Z = -0.72;

    /** A distance held between the nearest and farthest the barrel aims, or the default for one that is no number. */
    public static double aimDistance(double distance) {
        return Double.isFinite(distance) ? Math.max(AIM_NEAREST, Math.min(AIM_FARTHEST, distance)) : AIM_DEFAULT;
    }

    /**
     * Where a point of a model ({@code point}, in the model's sixteen units) lies from the hand, as the game's item display transform
     * places it: its translation (in blocks; x the other way for a left hand), its turn (degrees about x, y and z in that order; y
     * and z the other way for a left hand), its scale, then the model's own half-block shift.
     */
    public static double[] placed(boolean left, double[] translation, double[] rotation, double[] scale, double[] point) {
        double[] p = {(point[0] / 16 - 0.5) * scale[0], (point[1] / 16 - 0.5) * scale[1], (point[2] / 16 - 0.5) * scale[2]};
        double ax = Math.toRadians(rotation[0]), ay = Math.toRadians(left ? -rotation[1] : rotation[1]), az = Math.toRadians(left ? -rotation[2] : rotation[2]);
        p = rotZ(p, az); // the quaternion of x, then y, then z turns a point by z first, then y, then x
        p = rotY(p, ay);
        p = rotX(p, ax);
        return new double[]{(left ? -translation[0] : translation[0]) + p[0], translation[1] + p[1], translation[2] + p[2]};
    }

    private static double[] rotZ(double[] v, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new double[]{v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2]};
    }

    private static double[] rotX(double[] v, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new double[]{v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c};
    }

    private static double[] rotY(double[] v, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new double[]{v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c};
    }

    /**
     * The turn about the hand that makes a barrel's line meet the point {@code distance} ahead under the crosshair (R10): the bore at
     * {@code bore} from the hand (blocks, as {@link #placed} gives it) and the barrel running ahead (-z), the hand at {@code hand}
     * from the eye. Returns {yaw, pitch} in degrees, applied as a turn about y and then about x at the hand. Worked again and again,
     * as turning the weapon moves its bore.
     */
    public static double[] aimAt(double[] hand, double[] bore, double distance) {
        double d = aimDistance(distance);
        double[] target = {-hand[0], -hand[1], -d - hand[2]};
        double yaw = 0, pitch = 0;
        for (int i = 0; i < 8; i++) {
            double[] b = rotY(rotX(bore, pitch), yaw);
            double dx = target[0] - b[0], dy = target[1] - b[1], dz = target[2] - b[2], len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            pitch = Math.asin(dy / len);
            yaw = Math.atan2(-dx, -dz);
        }
        return new double[]{Math.toDegrees(yaw), Math.toDegrees(pitch)};
    }

    /** A point from the hand, turned as {@link #aimAt}'s turn is applied (about y, then about x, at the hand). */
    public static double[] turned(double[] v, double[] turnDegrees) {
        return rotY(rotX(v, Math.toRadians(turnDegrees[1])), Math.toRadians(turnDegrees[0]));
    }

    /** Where a barrel's line, so turned, passes the target's distance: {x, y} from the crosshair's line, in blocks (0, 0 when aimed true). */
    public static double[] missAt(double[] hand, double[] bore, double distance, double[] turn) {
        double d = aimDistance(distance), yaw = Math.toRadians(turn[0]), pitch = Math.toRadians(turn[1]);
        double[] b = rotY(rotX(bore, pitch), yaw), dir = rotY(rotX(new double[]{0, 0, -1}, pitch), yaw);
        double k = (-d - hand[2] - b[2]) / dir[2];
        return new double[]{hand[0] + b[0] + dir[0] * k, hand[1] + b[1] + dir[1] * k};
    }
}
