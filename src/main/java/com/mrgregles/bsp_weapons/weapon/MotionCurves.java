package com.mrgregles.bsp_weapons.weapon;

/**
 * Way A's moves as numbers (D605, D608): how far the kick, the reload dip, the overheat pulse and the idle sway have gone at a time
 * after each began, and the small turn that aims a held barrel at the point under the crosshair (R10). Plain maths with no client
 * class in it, so the first-person driver and the tests read the same figures. Times are in seconds; pace stretches every move
 * (1 is the pistol's), and each class has its own kick and pace ({@link #figures}).
 */
public final class MotionCurves {
    /** A class's own figures (D606, R9): how much larger its kick is than the pistol's, and how much slower every move of it plays. */
    public record Figures(double kick, double pace) {
    }

    /** The pistol's: the Lance and the Arc Disruptor kick as it does, and a class with no figures of its own moves as it does. */
    public static final Figures PISTOL = new Figures(1, 1);
    private static final java.util.Map<String, Figures> FIGURES = java.util.Map.of(
            "laser_pistol", PISTOL,
            "pulse_repeater_rifle", new Figures(1.2, 1.2),
            "arc_disruptor", new Figures(1, 1.3),
            "longshot_lance", new Figures(1, 1.4),
            "mag_driver", new Figures(2, 2.6),
            "siege_launcher", new Figures(2, 3));

    /** A weapon class's figures by its id's path: a fifth more kick on the rifle and twice on the Mag Driver and the launcher; the rifle 1.2 times the pistol's time, the Arc Disruptor 1.3, the Lance 1.4, the Mag Driver 2.6, the launcher 3. */
    public static Figures figures(String classPath) {
        return FIGURES.getOrDefault(classPath, PISTOL);
    }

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

    /** The launcher's drum (D607): a quarter turn, in degrees, and how long its snap takes, in seconds at the pistol's pace. */
    public static final double DRUM_STEP = 90, DRUM_SNAP = 0.08;
    /** The launcher's drum holds this many rockets, one chamber each. */
    public static final int DRUM_CHAMBERS = 4;

    /**
     * Where the launcher's drum rests, in degrees about its axis: a quarter turn for each rocket spent of its magazine, so a full
     * one rests as modelled and the next loaded chamber always stands at the same place.
     */
    public static double drumRest(int loaded, int capacity) {
        int spent = Math.max(0, capacity - Math.max(0, loaded));
        return DRUM_STEP * (spent % DRUM_CHAMBERS);
    }

    /** How far the drum's snap has gone, 0 to 1, at {@code t} seconds after it began: quickly, eased at both ends. */
    public static double drumSnap(double t, double pace) {
        if (!(t >= 0)) return 0;
        double length = DRUM_SNAP * Math.max(pace, 0.01);
        return smooth(t / length);
    }

    /** How recent, in ticks, a shot or a reload's end must be for a change of the drum's rest to snap; and how lately it must have been drawn. */
    public static final double DRUM_CAUSE = 10, DRUM_FRESH = 2;

    /**
     * Whether a drum whose rest moves from {@code from} to {@code to} snaps round (D607) or is simply there: it snaps only by one
     * chamber, only when a shot of that hand ({@code sinceShot} ticks ago) or a reload's end ({@code sinceReloadEnd} ticks from
     * now, either way) has just been seen, and only when it was drawn a moment ago ({@code sinceDrawn} ticks), so another launcher
     * taken in hand, or one that fired while out of view, never plays a snap it did not make. NaN for none seen.
     */
    public static boolean drumSnaps(double from, double to, double sinceDrawn, double sinceShot, double sinceReloadEnd) {
        if (!(Math.abs(Math.abs(turnBetween(from, to)) - DRUM_STEP) < 1e-6) || !(sinceDrawn >= 0 && sinceDrawn <= DRUM_FRESH)) return false;
        return (sinceShot >= 0 && sinceShot <= DRUM_CAUSE) || Math.abs(sinceReloadEnd) <= DRUM_CAUSE;
    }

    /** The point of its model, in its sixteen units, a weapon turns about for its moves: a shoulder weapon's own middle; null for a held one, which turns about the hand. */
    @javax.annotation.Nullable
    public static double[] turnsAbout(boolean shoulder) {
        return shoulder ? new double[]{8, 8, 8} : null;
    }

    /** The turn from one angle to another the short way round, in degrees between -180 and 180 (half a turn counts forward). */
    public static double turnBetween(double from, double to) {
        double d = ((to - from) % 360 + 360) % 360;
        return d > 180 ? d - 360 : d;
    }

    /** One step of a pose, applied as a pose stack applies it: a move (x, y, z in blocks) or a turn about x, y or z (x in degrees). */
    public record Step(int kind, double x, double y, double z) {
        public static final int MOVE = 0, ABOUT_X = 1, ABOUT_Y = 2, ABOUT_Z = 3;
    }

    /** How far each of a weapon's moves has gone this frame: blocks back along the barrel and down, degrees of rise, dip, roll and sway, blocks of tremble. */
    public record Moves(double back, double rise, double dip, double roll, double drop, double tremble, double swayYaw, double swayPitch) {
        public static final Moves NONE = new Moves(0, 0, 0, 0, 0, 0, 0, 0);
    }

    /**
     * A shoulder weapon rolls this share of a held one's while it reloads (D610): its long body leans a little inward as it dips.
     * The page's half would bring the launcher's guide box within 1.4 degrees of the crosshair; a fifth keeps it two degrees off,
     * 13d1's rule.
     */
    public static final double SHOULDER_ROLL = 0.2;

    /**
     * A class's moves this frame (D605, D606, R4, R5, R9): the kick from the larger of its last two shots ({@code sinceShot} and
     * {@code sinceShotBefore} seconds ago) when {@code kickOn}; the reload's dip, roll and drop {@code sinceReload} seconds into
     * one of {@code reloadLength} (NaN for none); the tremble while {@code locked}; the sway at {@code time} when {@code swayOn}.
     */
    public static Moves moves(Figures f, boolean shoulder, boolean kickOn, double sinceShot, double sinceShotBefore, double sinceReload, double reloadLength,
                              boolean locked, double time, boolean swayOn) {
        double k = kickOn ? Math.max(kick(sinceShot, f.pace()), kick(sinceShotBefore, f.pace())) * f.kick() : 0;
        double e = Double.isNaN(sinceReload) ? 0 : reload(sinceReload, reloadLength, f.pace());
        double tremble = locked ? 0.15 * 0.3 / 16 * Math.sin(time * 60 / Math.max(f.pace(), 0.01)) : 0; // part of the overheat, which always shows
        double[] sway = swayOn ? sway(time, f.pace()) : new double[]{0, 0};
        return new Moves(KICK_BACK * k, KICK_RISE * k, RELOAD_DIP * e, RELOAD_ROLL * e * (shoulder ? SHOULDER_ROLL : 1), RELOAD_DROP * e, tremble, sway[0], sway[1]);
    }

    /**
     * The steps after the game's own placement in the hand (R10, D605): the turn that aims the bore ({@code aim}, {yaw, pitch}),
     * then the tremble, the drop and the push back along the barrel, then the sway, the rise less the dip and the roll, turned
     * about {@code pivot} from the hand (a shoulder weapon's own middle; null for the hand itself). {@code side} is 1 for the
     * right hand, -1 for the left.
     */
    public static java.util.List<Step> steps(double[] aim, Moves m, int side, @javax.annotation.Nullable double[] pivot) {
        java.util.List<Step> out = new java.util.ArrayList<>(9);
        out.add(new Step(Step.ABOUT_Y, aim[0], 0, 0));
        out.add(new Step(Step.ABOUT_X, aim[1], 0, 0));
        out.add(new Step(Step.MOVE, m.tremble(), -m.drop(), m.back()));
        if (pivot != null) out.add(new Step(Step.MOVE, pivot[0], pivot[1], pivot[2]));
        out.add(new Step(Step.ABOUT_Y, side * m.swayYaw(), 0, 0));
        out.add(new Step(Step.ABOUT_X, m.rise() - m.dip() + m.swayPitch(), 0, 0));
        out.add(new Step(Step.ABOUT_Z, side * m.roll(), 0, 0));
        if (pivot != null) out.add(new Step(Step.MOVE, -pivot[0], -pivot[1], -pivot[2]));
        return out;
    }

    /** A point from the hand as the steps place it: the last step first, as a pose stack places a model's points. */
    public static double[] through(java.util.List<Step> steps, double[] point) {
        double[] p = point.clone();
        for (int i = steps.size() - 1; i >= 0; i--) {
            Step s = steps.get(i);
            double a = Math.toRadians(s.x());
            p = switch (s.kind()) {
                case Step.ABOUT_X -> rotX(p, a);
                case Step.ABOUT_Y -> rotY(p, a);
                case Step.ABOUT_Z -> rotZ(p, a);
                default -> new double[]{p[0] + s.x(), p[1] + s.y(), p[2] + s.z()};
            };
        }
        return p;
    }

    // ---- as others see it (WP-14d, D602, R6) ----

    /** How much of a move others see, as on the confirmed page: the muzzle's rise and dip and the push back at three fifths, the roll whole. */
    public static final double SEEN_SHARE = 0.6;
    /** A shoulder weapon's hand on its grip: the arm forward and down this far, in degrees, rising with this share of the weapon's lift. */
    public static final double GRIP_ARM = -50, GRIP_ARM_LIFT = 0.3;
    /** A raised arm's turn in from the look, in radians: the holding arm a touch inward, the steadying arm well inward to the weapon, as the game draws a bow. */
    public static final double HOLD_ARM_OUT = 0.1, STEADY_ARM_IN = 0.5;
    private static final java.util.Set<String> TWO_ARMS = java.util.Set.of("pulse_repeater_rifle", "longshot_lance", "arc_disruptor");

    /** What others see of a weapon's moves: the muzzle's lift in degrees (the rise less the dip), the push back in blocks, the roll in degrees. */
    public record Seen(double lift, double back, double roll) {
        public static final Seen NONE = new Seen(0, 0, 0);
    }

    public static Seen seen(Moves m) {
        return new Seen(SEEN_SHARE * (m.rise() - m.dip()), SEEN_SHARE * m.back(), m.roll());
    }

    /** Whether a held class is raised with both arms (D602): the rifle, the Lance and the Arc Disruptor; the pistol with one. */
    public static boolean twoArms(String classPath) {
        return TWO_ARMS.contains(classPath);
    }

    /**
     * A raised arm holding or steadying a held weapon (R6): {xRot, yRot} in radians as a model part takes them, and how far back
     * it is pushed in pixels. It points where the head looks, lifted by the weapon's lift; the holding arm a touch inward, the
     * steadying one well inward. {@code side} is 1 for the right arm, -1 for the left.
     */
    public static double[] aimedArm(boolean holding, int side, double headX, double headY, Seen s) {
        return new double[]{-Math.PI / 2 + headX - Math.toRadians(s.lift()), headY + side * (holding ? -HOLD_ARM_OUT : STEADY_ARM_IN), s.back() * 16};
    }

    /** The arm whose hand is on a shoulder weapon's grip (R6): {xRot, yRot} in radians, pitched and turned with the head as the weapon is. */
    public static double[] gripArm(double headX, double headY, Seen s) {
        return new double[]{Math.toRadians(GRIP_ARM - GRIP_ARM_LIFT * s.lift()) + headX, headY};
    }

    /** How far the game lowers both arms while crouching, after the poses: an aimed arm is raised that much more, so it still points where the head looks. */
    public static final double CROUCH_ARM = 0.4;

    /** An arm's turn about x set by a pose, for a model crouching or not: the game then adds {@link #CROUCH_ARM} while crouching. */
    public static double crouched(double xRot, boolean crouching) {
        return crouching ? xRot - CROUCH_ARM : xRot;
    }

    /**
     * Whether an arm raised this frame ({@code raisedNow}) still holds its weapon raised, so the weapon is laid along it: unless
     * the game lays the arms out after the poses for swimming or crawling ({@code swimAmount} above 0). A swing or a crouch
     * moves the raised arm and the weapon follows it.
     */
    public static boolean stillRaised(boolean raisedNow, double swimAmount) {
        return raisedNow && !(swimAmount > 0);
    }

    /**
     * The turns at the hand that lay a held weapon along its raised arm, the game's own hold being for an arm that hangs: a
     * quarter turn back at the wrist, then its roll inward about the barrel. Applied after the game has placed the item at the hand.
     */
    public static java.util.List<Step> wrist(int side, Seen s) {
        return java.util.List.of(new Step(Step.ABOUT_X, -90, 0, 0), new Step(Step.ABOUT_Y, -side * s.roll(), 0, 0));
    }

    /** A shoulder weapon's kick as others see it, about the point on the shoulder it rests on: pushed back along it and its muzzle lifted. */
    public static java.util.List<Step> onShoulder(Seen s) {
        return java.util.List.of(new Step(Step.MOVE, 0, 0, -s.back()), new Step(Step.ABOUT_X, -s.lift(), 0, 0));
    }
}
