package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The three Siege turrets' shapes and where each stands (D908, D915), as {@link TurretLook} has the smaller ones: the Dreadnought,
 * the Open Breech and the Trident, told apart by their chassis, in sixteenths of a block about the middle of the machine's floor,
 * its front to +z. Each unfolds: its legs go out, its house rises, its barrels run forward.
 */
final class SiegeLook {
    /**
     * A machine: its pivot's height and how far before the middle it is; where a barrel starts and ends from there; how far the house
     * sinks and the barrels draw in when it is folded; how far a shot throws a barrel back, and slides the house back; how high the house's
     * back edge is, over which it tips; how far before the pivot the middle of the
     * barrel shield's dome is; where a leg is hinged, or null for one that slides; and each barrel's place and bore, for one, two and three.
     */
    private record Design(String name, float pivot, float ahead, float from, float to, float sink, float tuck, float back, float slide, float heel, float dome, @Nullable Vector3f hinge, float[][][] bores) {
    }

    private static final Design DREADNOUGHT = new Design("dreadnought.", 17.6f, 9, -6.5f, 36, 4, 20, 8, 0.8f, 9, 8, null,
            new float[][][]{{{0, 0, 3.5f}}, {{-10.4f, 0, 2.75f}, {10.4f, 0, 2.75f}}, {{-10.4f, 0, 2.5f}, {0, 0, 2.5f}, {10.4f, 0, 2.5f}}});
    private static final Design BREECH = new Design("breech.", 21.6f, 6, -8, 39, 0, 19, 5, 0, 15.2f, 12, new Vector3f(0, 4.6f, 18.4f),
            new float[][][]{{{0, 0, 3.36f}}, {{-7.4f, 0, 2.64f}, {7.4f, 0, 2.64f}}, {{-7.4f, 0, 2.4f}, {0, 0, 2.4f}, {7.4f, 0, 2.4f}}});
    private static final Design TRIDENT = new Design("trident.", 19.4f, -1, 6, 46, 3, 24, 8, 0.8f, 9, 12, null,
            new float[][][]{{{0, 0, 3.7f}}, {{-4.6f, 0, 2.7f}, {4.6f, 0, 2.7f}}, {{0, 5, 2.5f}, {4.330127f, -2.5f, 2.5f}, {-4.330127f, -2.5f, 2.5f}}});

    /** The full shield: its radius and how high its middle is; and the stored shell it is drawn from. */
    static final float ROUND = 41, MIDDLE = 14;
    private static final float SHELL = 17.5f, SHELL_MIDDLE = 11.5f;
    /** The barrel shield: its radius, a tile's size, how far out tiles go and the plane they are laid out on. */
    static final float FRONT = 38;
    private static final double TILE = 4.2, WIDE = 26, PLANE = 35;

    private SiegeLook() {
    }

    private static Design of(TurretSpec spec) {
        PartSpec chassis = spec.part(PartKind.CHASSIS);
        String path = chassis == null ? "" : chassis.type().getPath();
        return path.startsWith("beam") ? TRIDENT : path.startsWith("artillery") ? BREECH : DREADNOUGHT;
    }

    /** The name its foot's block model goes by. */
    static SiegeTurretBlock.Look look(TurretSpec spec) {
        Design d = of(spec);
        return d == TRIDENT ? SiegeTurretBlock.Look.TRIDENT : d == BREECH ? SiegeTurretBlock.Look.BREECH : SiegeTurretBlock.Look.DREADNOUGHT;
    }

    private static int barrels(TurretSpec spec) {
        return Math.min(3, spec.all(PartKind.TURRET_BARREL).size());
    }

    /** Whether its barrels hold a beam; one with none yet is taken for what its chassis is made for. */
    static boolean beams(TurretSpec spec) {
        PartSpec barrel = spec.part(PartKind.TURRET_BARREL);
        if (barrel == null) return of(spec) == TRIDENT;
        PartType type = WeaponData.partType(barrel.type());
        return type != null && type.turret() != null && type.turret().held();
    }

    static double pivot(TurretSpec spec) {
        return of(spec).pivot / 16.0;
    }

    static double reach(TurretSpec spec) {
        return of(spec).to / 16.0;
    }

    /** How far a kick of 1 throws the barrels back: a beam does not. */
    static double thrown(TurretSpec spec) {
        return of(spec).back;
    }

    /** How far back from the middle its own space reaches. */
    static final float EDGE = 24;

    /** How far back a shot slides the house: not at all where something of it, its wheel, loader or cooler, stands at the edge of its space as it is. */
    static float slides(TurretSpec spec) {
        return of(spec) == DREADNOUGHT && (spec.part(PartKind.FEED) != null || spec.part(PartKind.COOLANT) != null) ? 0 : of(spec).slide;
    }

    static float heel(TurretSpec spec) {
        return of(spec).heel;
    }

    /** Whether its chamber has three places, as the Trident's has; a loading wheel has six. */
    static boolean triple(TurretSpec spec) {
        return of(spec) == TRIDENT;
    }

    /** Whether it has a loading wheel that is seen. */
    static boolean wheel(TurretSpec spec) {
        return of(spec) == BREECH;
    }

    static double sink(TurretSpec spec) {
        return of(spec).sink;
    }

    /** The same as a share of how far a shot drives them back. */
    static double tucked(TurretSpec spec) {
        return of(spec).tuck / of(spec).back;
    }

    static double tuck(TurretSpec spec) {
        return of(spec).tuck;
    }

    static float dome(TurretSpec spec) {
        return of(spec).dome;
    }

    static Matrix4f pitch(TurretSpec spec, double turn, double up) {
        Design d = of(spec);
        return TurretLook.yaw(turn).translate(0, d.pivot, d.ahead).rotateX((float) -up);
    }

    static Matrix4f frame(TurretSpec spec, TurretLook.Group group, double turn, double up, double spin, double kick) {
        Design d = of(spec);
        return switch (group) {
            case YAW, HINGE -> TurretLook.yaw(turn);
            case PITCH -> pitch(spec, turn, up);
            case GUNS -> pitch(spec, turn, up).translate(0, 0, (float) (-d.back * kick));
            case DRUM -> d == TRIDENT ? pitch(spec, turn, up).translate(0, 0, -11.4f).rotateZ((float) spin) : TurretLook.yaw(turn).translate(0, 15.2f, -19).rotateX((float) spin);
        };
    }

    static void pieces(TurretSpec spec, TurretLook.Group group, boolean far, TurretLook.Out out) {
        if (spec.part(PartKind.CHASSIS) == null) return;
        Design d = of(spec);
        String at = far ? d.name + "far." : d.name;
        int barrels = barrels(spec), n = Math.max(1, barrels);
        PartSpec armour = spec.part(PartKind.ARMOUR), shield = spec.part(PartKind.SHIELD);
        switch (group) {
            case YAW -> {
                out.piece(at + "yaw." + n, new Matrix4f());
                if (armour != null) out.piece(d.name + "armour1.yaw", new Matrix4f());
                if (armour != null && d == DREADNOUGHT && armour.type().getPath().startsWith("heavy")) out.piece(d.name + "armour2.yaw", new Matrix4f());
                if (far) return;
                if (spec.part(PartKind.FEED) != null && d != TRIDENT) out.piece(d.name + "loader.yaw", new Matrix4f());
                if (spec.part(PartKind.COOLANT) != null && d != BREECH) out.piece(d.name + "coolant.yaw", new Matrix4f());
                if (spec.part(PartKind.DRIVE) != null) out.piece(d.name + "drive.yaw", new Matrix4f());
                if (spec.part(PartKind.SENSOR) != null && d == DREADNOUGHT) out.piece(d.name + "range.yaw", new Matrix4f());
                if (shield != null) out.piece(d.name + (TurretLook.front(shield) ? "front.yaw" : "full.yaw"), new Matrix4f());
            }
            case PITCH -> {
                out.piece(at + "pitch." + n, new Matrix4f());
                if (!far && spec.part(PartKind.SENSOR) != null && d != DREADNOUGHT) out.piece(d.name + "range.pitch", new Matrix4f());
            }
            case DRUM -> {
                if (!far && d != DREADNOUGHT) out.piece(d.name + "wheel", new Matrix4f());
            }
            case GUNS -> {
                if (barrels == 0) return;
                if (d == TRIDENT && n > 1) out.piece(at + "tie." + n, new Matrix4f());
                PartSpec lens = spec.part(PartKind.LENS);
                boolean beam = beams(spec) && d != BREECH;
                for (float[] b : d.bores[n - 1]) {
                    Matrix4f in = new Matrix4f().translate(b[0], b[1], 0);
                    out.piece(at + (beam || d == TRIDENT ? "beam." : "shell.") + n, in);
                    if (lens != null && !far && beam) out.piece(d.name + "lens" + grade(lens) + "." + n, in);
                }
            }
            case HINGE -> {
            }
        }
    }

    private static int grade(PartSpec lens) {
        String path = lens.type().getPath();
        return path.endsWith("3") ? 3 : path.endsWith("2") ? 2 : 1;
    }

    /** Its four legs, {@code out} of the way from folded (0) to standing (1). */
    static void legs(TurretSpec spec, double out, boolean far, TurretLook.Out to) {
        if (spec.part(PartKind.CHASSIS) == null) return;
        Design d = of(spec);
        float u = (float) out;
        for (int i = 0; i < 4; i++) {
            Matrix4f at = new Matrix4f().rotateY((float) (Math.PI / 4 + i * Math.PI / 2));
            if (d.hinge != null) at.translate(d.hinge).rotateX(-1.95f * (1 - u));
            else if (d == DREADNOUGHT) at.translate(0, 1.2f * (float) Math.sin(u * Math.PI), -3 - 5 * (1 - u));
            else at.translate(0, 0, -6.5f * (1 - u));
            to.piece(d.name + (far ? "far.leg" : "leg"), at);
        }
    }

    /** What it stands on: its foot and its legs out. */
    static void foot(TurretSpec spec, double legs, TurretLook.Out out) {
        if (spec.part(PartKind.CHASSIS) == null) return;
        out.piece(of(spec).name + "base", new Matrix4f());
        legs(spec, legs, false, out);
    }

    /** The whole machine folded, as it is carried. */
    static void folded(TurretSpec spec, TurretLook.Out out) {
        Design d = of(spec);
        foot(spec, 0, out);
        for (TurretLook.Group g : TurretLook.Group.values()) {
            Matrix4f at = new Matrix4f().translate(0, -d.sink, 0).mul(frame(spec, g, 0, 0, 0, d.tuck / d.back));
            pieces(spec, g, false, (shape, in) -> out.piece(shape, new Matrix4f(at).mul(in)));
        }
    }

    /** Whether its beams come together on one point, as the Trident's do. */
    static boolean meet(TurretSpec spec) {
        return of(spec) == TRIDENT;
    }

    /** Where each barrel lies beside the gun's middle line, and how far along it its mouth is, in pixels. */
    static List<Vector3f> mouths(TurretSpec spec) {
        Design d = of(spec);
        List<Vector3f> at = new ArrayList<>();
        if (barrels(spec) > 0) for (float[] b : d.bores[barrels(spec) - 1]) at.add(new Vector3f(b[0], b[1], d.to));
        return at;
    }

    static List<Matrix4f> muzzles(TurretSpec spec, double turn, double up, double kick) {
        Design d = of(spec);
        List<Matrix4f> at = new ArrayList<>();
        if (barrels(spec) > 0) for (float[] b : d.bores[barrels(spec) - 1]) at.add(pitch(spec, turn, up).translate(b[0], b[1], (float) (d.to - d.back * kick)));
        return at;
    }

    static void shield(TurretSpec spec, PartSpec shield, double turn, double up, TurretLook.Out out) {
        boolean front = TurretLook.front(shield);
        String name = front ? "front." + of(spec).name + Math.max(1, barrels(spec)) : "shell";
        Matrix4f at = front ? pitch(spec, turn, up) : new Matrix4f().translate(0, MIDDLE, 0).scale(ROUND / SHELL).translate(0, -SHELL_MIDDLE, 0);
        out.piece(name + ".pane", at);
        out.piece(name + ".line", at);
    }

    /**
     * Whether the barrel shield has a tile where a line from the middle of its dome goes out: {@code x} to the gun's right, {@code y}
     * up, {@code z} ahead. It is laid out as the drawn one is, with no tile where a barrel's shot goes through; a {@code wide} hit, a
     * blast, does not slip through there.
     */
    static boolean tile(TurretSpec spec, double x, double y, double z, boolean wide) {
        if (z <= 0) return false;
        double px = x / z * PLANE, py = y / z * PLANE;
        // the six-sided tile this falls in: its row and column by the nearest of the three ways across
        double q = px / (TILE * 1.5), r = py / (TILE * 1.732) - q / 2, s = -q - r;
        long a = Math.round(q), b = Math.round(r), c = Math.round(s);
        if (Math.abs(a - q) > Math.abs(b - r) && Math.abs(a - q) > Math.abs(c - s)) a = -b - c;
        else if (Math.abs(b - r) > Math.abs(c - s)) b = -a - c;
        double tx = TILE * 1.5 * a, ty = TILE * 1.732 * (b + a / 2.0), far = Math.sqrt(tx * tx + ty * ty + PLANE * PLANE);
        if (Math.hypot(tx, ty) > WIDE) return false;
        if (wide) return true;
        for (float[] bore : of(spec).bores[Math.max(1, barrels(spec)) - 1]) {
            if (Math.hypot(tx / far * FRONT - bore[0], ty / far * FRONT - bore[1]) < TILE * 0.93 + bore[2] * 0.7) return false;
        }
        return true;
    }

    /** Where on the machine the part of a {@link TurretAssembly} slot sits. */
    static Vector3f anchor(TurretSpec spec, int slot, double turn) {
        Design d = of(spec);
        Matrix4f y = TurretLook.yaw(turn), q = pitch(spec, turn, 0);
        int n = Math.max(1, barrels(spec));
        return switch (slot) {
            case TurretAssembly.BARREL -> bore(d, q, n, 0, 22);
            case TurretAssembly.SECOND -> bore(d, q, n, 1, 22);
            case TurretAssembly.THIRD -> bore(d, q, n, 2, 22);
            case TurretAssembly.LENS -> bore(d, q, n, 0, d.to);
            case TurretAssembly.CHASSIS -> y.transformPosition(new Vector3f(18, 12, 4));
            case TurretAssembly.FEED -> y.transformPosition(d == BREECH ? new Vector3f(15, 14, -14) : d == TRIDENT ? new Vector3f(10, 9, -15) : new Vector3f(6, 18, -22));
            case TurretAssembly.DRIVE -> y.transformPosition(d == DREADNOUGHT ? new Vector3f(-15, 10, 14) : d == BREECH ? new Vector3f(-12.5f, 7.6f, 12.5f) : new Vector3f(-13, 4, 13));
            case TurretAssembly.SENSOR -> d == DREADNOUGHT ? y.transformPosition(new Vector3f(9, 31, -11)) : q.transformPosition(d == BREECH ? new Vector3f(0, 7, 5.5f) : new Vector3f(0, 11.4f, 11));
            case TurretAssembly.ARMOUR -> y.transformPosition(d == TRIDENT ? new Vector3f(18, 11, 12) : d == BREECH ? new Vector3f(17, 20, 14) : new Vector3f(21, 18, 8));
            default -> y.transformPosition(new Vector3f(-12, d == DREADNOUGHT ? 27 : 26, 0));
        };
    }

    private static Vector3f bore(Design d, Matrix4f gun, int n, int i, float along) {
        float[] b = d.bores[n - 1][Math.min(i, n - 1)];
        return gun.transformPosition(new Vector3f(b[0], b[1], along));
    }
}
