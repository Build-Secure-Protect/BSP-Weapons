package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.registry.ModItems;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Which stored shapes make up a turret and where each stands (D718 to D739), in sixteenths of a block about the middle of its
 * base's underside, its front to +z. The shapes are written by tools/gen_turret_models.js from the approved page; a client draws
 * them (client/TurretShapes). Nothing here needs a client, so the tests see that every build names only shapes there are.
 */
public final class TurretLook {
    /** One shape at its place. */
    public interface Out {
        void piece(String shape, Matrix4f at);
    }

    /** Where a design's parts move: the height of its pivot, how far each of two barrels stands from the middle, how far a barrel reaches, and the belt's two ends and its bulge. */
    private record Design(String name, float pivot, float apart, float reach, Vector3f from, Vector3f to, Vector3f bulge, Vector3f eye, float[][] rams) {
    }

    private static final Design YOKE = new Design("yoke.", 16.6f, 3, 16, new Vector3f(0, 14.6f, -9.2f), new Vector3f(0, 4.3f, -3.4f), new Vector3f(0, 24, -6), new Vector3f(0, 5, 5.2f), new float[0][]);
    private static final Design MANTIS = new Design("mantis.", 17, 2, 16, new Vector3f(6.6f, 11.4f, -6.6f), new Vector3f(3.6f, 0.2f, -1), new Vector3f(8.6f, 17.4f, -6.4f), new Vector3f(0, 4.7f, 3.6f),
            new float[][]{{-4.2f, 9.8f, 2.6f, -3.2f, -2.6f, 4.2f}, {4.2f, 9.8f, 2.6f, 3.2f, -2.6f, 4.2f}});
    /** The belt's links. */
    public static final int LINKS = 11;
    /** Beyond this many blocks a turret is drawn by its outer shape alone. */
    public static final double FAR = 24;

    private TurretLook() {
    }

    /** Whether a build stands on the Light Chassis, the Mantis; any other stands as the Twin Yoke does, an empty base too (D718, D723). */
    public static boolean mantis(@Nullable TurretSpec spec) {
        PartSpec chassis = spec == null ? null : spec.part(PartKind.CHASSIS);
        return chassis != null && chassis.type().getPath().startsWith("light");
    }

    /** Whether a build is a Siege turret: a machine of its own size, which {@link SiegeLook} has the shapes of. */
    public static boolean siege(@Nullable TurretSpec spec) {
        return spec != null && spec.pattern().getPath().equals("siege_turret");
    }

    /** How high the gun's pivot stands above the foot of the base, in blocks. */
    public static double pivot(@Nullable TurretSpec spec) {
        if (siege(spec)) return SiegeLook.pivot(spec);
        return (mantis(spec) ? MANTIS : YOKE).pivot / 16.0;
    }

    /** Where its gunner looks from, in its gun's frame. */
    static Vector3f eye(@Nullable TurretSpec spec) {
        if (siege(spec)) return new Vector3f(0, 38, -12);
        return of(spec).eye;
    }

    /** How far each of two barrels stands from the middle, in sixteenths. */
    static float apart(@Nullable TurretSpec spec) {
        return of(spec).apart;
    }

    /** How far from the pivot a barrel ends, in blocks. */
    public static double reach(@Nullable TurretSpec spec) {
        if (siege(spec)) return SiegeLook.reach(spec);
        return of(spec).reach / 16.0;
    }

    private static Design of(@Nullable TurretSpec spec) {
        return mantis(spec) ? MANTIS : YOKE;
    }

    /** A barrel's shape: laser or cannon by what it fires, then Standard, Focused or Scatter. */
    private static String gun(PartSpec barrel) {
        PartType type = WeaponData.partType(barrel.type());
        boolean rounds = type != null && type.turret() != null && type.turret().rounds() > 0;
        String path = barrel.type().getPath();
        return (rounds ? "cannon" : "laser") + (path.contains("focused") ? 1 : path.contains("scatter") ? 2 : 0);
    }

    /** The turret's frame that turns with it. */
    public static Matrix4f yaw(double turn) {
        return new Matrix4f().rotateY((float) turn);
    }

    /** The frame of its gun: up is positive. */
    public static Matrix4f pitch(TurretSpec spec, double turn, double up) {
        if (siege(spec)) return SiegeLook.pitch(spec, turn, up);
        return yaw(turn).translate(0, of(spec).pivot, 0).rotateX((float) -up);
    }

    /**
     * Every shape of a build. {@code spin} turns the Mantis's drum of cells; {@code far} asks for the outer shape alone; {@code base}
     * says whether the base is drawn under it. A build with no chassis is its base alone.
     */
    public static void compose(TurretSpec spec, double turn, double up, double spin, boolean far, boolean base, Out out) {
        compose(spec, turn, up, spin, 0, far, base, out);
    }

    /** The same, its gun thrown back by a shot: {@code kick} is 1 at the furthest, straight back along the barrels, which slide further than the body that holds them. */
    public static void compose(TurretSpec spec, double turn, double up, double spin, double kick, boolean far, boolean base, Out out) {
        compose(spec, turn, up, spin, kick, 0, far, base, out);
    }

    /** The same, its belt moved on by a share of one link. */
    public static void compose(TurretSpec spec, double turn, double up, double spin, double kick, double belt, boolean far, boolean base, Out out) {
        if (base && siege(spec)) SiegeLook.foot(spec, 1, out);
        else if (base) out.piece(of(spec).name + (far ? "far.base" : "base"), new Matrix4f());
        for (Group g : Group.values()) {
            Matrix4f at = frame(spec, g, turn, up, spin, kick);
            pieces(spec, g, up, belt, far, (shape, in) -> out.piece(shape, new Matrix4f(at).mul(in)));
        }
    }

    /** What of a turret moves as one: a client keeps each group's faces together and only moves the whole. The hinge is what bends between the turning part and the gun: the belt and the rams, whose shape goes by how far the gun is tipped. */
    public enum Group {
        YAW, HINGE, PITCH, DRUM, GUNS
    }

    /** A Siege turret's foot, its legs so far out, 0 to 1. */
    public static void foot(TurretSpec spec, double legs, Out out) {
        SiegeLook.foot(spec, legs, out);
    }

    /** Whether the beams of this Siege turret meet on one point. */
    public static boolean meets(TurretSpec spec) {
        return SiegeLook.meet(spec);
    }

    /** The foot a build stands on, for a screen: in the world that is the base's own block. */
    public static void foot(TurretSpec spec, boolean far, Out out) {
        if (siege(spec)) foot(spec, 1, out);
        else if (spec.part(PartKind.CHASSIS) != null) out.piece(of(spec).name + (far ? "far.base" : "base"), new Matrix4f());
    }

    /** Whether a build has anything in its hinge: a belt, or the Mantis's rams. */
    public static boolean bends(TurretSpec spec) {
        return !siege(spec) && (spec.part(PartKind.FEED) != null || of(spec).rams.length > 0);
    }

    /** How far, in pixels, a kick of 1 throws a muzzle back: the gun and the barrels in it. */
    public static final double THROW = 3.05;

    /** The same for this build. */
    public static double thrown(TurretSpec spec) {
        return siege(spec) ? SiegeLook.thrown(spec) : THROW;
    }

    /** How a Siege turret stands on its way from folded (0) to standing (1): how far its legs are out, how far its house is down and its barrels are drawn in, in pixels, and how far those have run out. */
    public record Unfolded(double legs, double down, double tuck, double out) {
    }

    public static Unfolded unfolded(TurretSpec spec, double share) {
        return new Unfolded(TurretSweep.ease(share / 0.4), SiegeLook.sink(spec) * (1 - TurretSweep.ease((share - 0.35) / 0.25)), SiegeLook.tuck(spec), TurretSweep.ease((share - 0.6) / 0.4));
    }

    /** How far its barrels are drawn in when folded, as a share of how far a shot drives them back. */
    public static double tucked(TurretSpec spec) {
        return SiegeLook.tucked(spec);
    }

    /** How far a Siege turret's shield is from its middle, and how far before the gun's pivot the middle of one its barrels wear is, in pixels. */
    public static double shell(TurretSpec spec) {
        return front(spec.part(PartKind.SHIELD)) ? SiegeLook.FRONT : SiegeLook.ROUND;
    }

    public static double dome(TurretSpec spec) {
        return SiegeLook.dome(spec);
    }

    /** A Siege turret's four legs, so far out. */
    public static void legs(TurretSpec spec, double out, boolean far, Out to) {
        SiegeLook.legs(spec, out, far, to);
    }

    /** A Siege turret folded up with its foot, as it is carried. */
    public static void folded(TurretSpec spec, Out out) {
        SiegeLook.folded(spec, out);
    }

    /** Where a group stands now. */
    public static Matrix4f frame(TurretSpec spec, Group group, double turn, double up, double spin, double kick) {
        if (siege(spec)) return SiegeLook.frame(spec, group, turn, up, spin, kick);
        if (group == Group.YAW || group == Group.HINGE) return yaw(turn);
        Matrix4f gun = pitch(spec, turn, up).translate(0, 0, (float) (-0.45 * kick));
        return group == Group.DRUM ? gun.rotateZ((float) spin) : group == Group.GUNS ? gun.translate(0, 0, (float) (-2.6 * kick)) : gun;
    }

    /** The shapes of one group, each where it stands in the group's own frame. Only the hinge's go by {@code up} and by {@code belt}, the share of one link the belt has moved on. */
    public static void pieces(TurretSpec spec, Group group, double up, double belt, boolean far, Out out) {
        if (spec.part(PartKind.CHASSIS) == null) return;
        if (siege(spec)) {
            SiegeLook.pieces(spec, group, far, out);
            return;
        }
        Design d = of(spec);
        String at = far ? d.name + "far." : d.name;
        PartSpec armour = spec.part(PartKind.ARMOUR), shield = spec.part(PartKind.SHIELD);
        boolean heavy = d == YOKE && armour != null && armour.type().getPath().startsWith("heavy");
        List<PartSpec> barrels = spec.all(PartKind.TURRET_BARREL);
        switch (group) {
            case YAW -> {
                out.piece(at + "yaw", new Matrix4f());
                if (spec.part(PartKind.FEED) != null) out.piece(d.name + "feed", new Matrix4f());
                if (far) return;
                if (armour != null) out.piece(d.name + "armour1.yaw", new Matrix4f());
                if (heavy) out.piece("yoke.armour2.yaw", new Matrix4f());
                if (spec.part(PartKind.DRIVE) != null) out.piece(d.name + "drive.yaw", new Matrix4f());
                if (shield != null && !front(shield)) out.piece(d.name + "shield.yaw", new Matrix4f());
            }
            case PITCH -> {
                out.piece(at + "pitch", new Matrix4f());
                if (far) return;
                if (armour != null) out.piece(d.name + "armour1.pitch", new Matrix4f());
                if (heavy) out.piece("yoke.armour2.pitch", new Matrix4f());
                if (spec.part(PartKind.SENSOR) != null) out.piece(d.name + "sensor.pitch", new Matrix4f());
                if (shield != null && front(shield)) out.piece(d.name + "front.pitch", new Matrix4f());
            }
            case DRUM -> {
                if (d == MANTIS && !far) out.piece("mantis.drum", new Matrix4f());
            }
            case GUNS -> {
                boolean bore = spec.part(PartKind.BORE) != null;
                int guns = bore ? Math.min(1, barrels.size()) : Math.min(2, barrels.size());
                for (int i = 0; i < guns; i++) {
                    Matrix4f gun = new Matrix4f().translate(guns == 1 ? 0 : i == 0 ? -d.apart : d.apart, 0, 0);
                    if (far) out.piece(d.name + "far.barrel", bore ? gun.scale(1.7f, 1.7f, 1) : gun);
                    else out.piece(d.name + (bore ? "bore." : guns == 2 ? "two." : "one.") + gun(barrels.get(i)), gun);
                }
            }
            case HINGE -> {
                if (far) return;
                Matrix4f tilt = pitch(spec, 0, up); // the gun's frame within the turning one
                for (float[] r : d.rams) {
                    Vector3f a = new Vector3f(r[0], r[1], r[2]), b = tilt.transformPosition(new Vector3f(r[3], r[4], r[5])), along = new Vector3f(b).sub(a).normalize();
                    out.piece("ram.a", new Matrix4f().translate(a).rotate(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), along)));
                    out.piece("ram.b", new Matrix4f().translate(b).rotate(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), along.negate())));
                }
                if (spec.part(PartKind.FEED) == null) return;
                String link = !barrels.isEmpty() && gun(barrels.get(0)).startsWith("cannon") ? "link.cannon" : "link.laser";
                Vector3f end = tilt.transformPosition(new Vector3f(d.to));
                for (int i = 0; i < LINKS; i++) {
                    float q = (float) (i + belt) / LINKS;
                    Vector3f along = belt(d, end, Math.min(1, q + 0.02f)).sub(belt(d, end, Math.max(0, q - 0.02f))).normalize();
                    out.piece(link, new Matrix4f().translate(belt(d, end, q)).rotate(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), along)));
                }
            }
        }
    }

    /** Whether a build's first barrel fires Turret Rounds. */
    public static boolean firesRounds(TurretSpec spec) {
        PartSpec barrel = spec.part(PartKind.TURRET_BARREL);
        return barrel != null && gun(barrel).startsWith("cannon");
    }

    /** Whether it is a Siege turret that throws shells. */
    public static boolean lobs(@Nullable TurretSpec spec) {
        return spec != null && siege(spec) && spec.part(PartKind.TURRET_BARREL) != null && !SiegeLook.beams(spec);
    }

    /** How many rounds or shells the racks of such a turret's base hold, and how much charge its base stores. */
    public static int racks(TurretSpec spec) {
        return TurretBaseBlockEntity.RACK * (lobs(spec) ? ModItems.SIEGE_SHELL : ModItems.TURRET_ROUND).get().getMaxStackSize();
    }

    public static int store(TurretSpec spec) {
        return siege(spec) ? WeaponsConfig.SIEGE_CAPACITY.get() : WeaponsConfig.TURRET_BASE_CAPACITY.get();
    }

    /** Whether it is a Siege turret that burns with a held beam. */
    public static boolean beams(@Nullable TurretSpec spec) {
        return spec != null && siege(spec) && spec.part(PartKind.TURRET_BARREL) != null && SiegeLook.beams(spec);
    }

    /** The mouths of a Siege turret's barrels in its gun's own frame, in pixels. */
    public static List<Vector3f> mouths(TurretSpec spec) {
        return SiegeLook.mouths(spec);
    }

    /** Where each barrel's shots leave it, with the barrel along z. */
    public static List<Matrix4f> muzzles(TurretSpec spec, double turn, double up, double kick) {
        if (siege(spec)) return SiegeLook.muzzles(spec, turn, up, kick);
        Design d = of(spec);
        int guns = spec.part(PartKind.BORE) != null ? 1 : Math.min(2, spec.all(PartKind.TURRET_BARREL).size());
        List<Matrix4f> at = new java.util.ArrayList<>();
        for (int i = 0; i < guns; i++) at.add(pitch(spec, turn, up).translate(guns == 1 ? 0 : i == 0 ? -d.apart : d.apart, 0, (float) (d.reach - 3.05 * kick)));
        return at;
    }

    /** The belt's curve from the feed to the gun. */
    private static Vector3f belt(Design d, Vector3f end, float q) {
        return new Vector3f(d.from).mul((1 - q) * (1 - q)).add(new Vector3f(d.bulge).mul(2 * q * (1 - q))).add(new Vector3f(end).mul(q * q));
    }

    /** The see-through shield of a build: its panes and the lines round them, all round or before the gun. Nothing for a build with no shield. */
    public static void shield(TurretSpec spec, double turn, double up, Out out) {
        PartSpec shield = spec.part(PartKind.CHASSIS) == null ? null : spec.part(PartKind.SHIELD);
        if (shield == null) return;
        if (siege(spec)) {
            SiegeLook.shield(spec, shield, turn, up, out);
            return;
        }
        boolean front = front(shield);
        Matrix4f at = front ? pitch(spec, turn, up) : new Matrix4f();
        out.piece(front ? "front.pane" : "shell.pane", at);
        out.piece(front ? "front.line" : "shell.line", at);
    }

    /** Whether a shield covers the front alone. */
    public static boolean front(PartSpec shield) {
        PartType type = WeaponData.partType(shield.type());
        return type != null && type.turret() != null && type.turret().arc() < TurretTraits.FULL_ARC;
    }

    /** Where on the turret the part of a {@link TurretAssembly} slot sits: the far end of the screen's line to it. */
    public static Vector3f anchor(TurretSpec spec, int slot, double turn) {
        if (siege(spec)) return SiegeLook.anchor(spec, slot, turn);
        boolean m = mantis(spec);
        Matrix4f y = yaw(turn), q = pitch(spec, turn, 0);
        Design d = of(spec);
        boolean two = spec.part(PartKind.BORE) == null && spec.all(PartKind.TURRET_BARREL).size() > 1;
        PartSpec shield = spec.part(PartKind.SHIELD);
        return switch (slot) {
            case TurretAssembly.CHASSIS -> y.transformPosition(m ? new Vector3f(5, 10, 3) : new Vector3f(9, 10, 4));
            case TurretAssembly.BARREL -> q.transformPosition(new Vector3f(two ? -d.apart : 0, 0, 13));
            case TurretAssembly.SECOND -> q.transformPosition(new Vector3f(two ? d.apart : 0, 0, two ? 13 : 9));
            case TurretAssembly.FEED -> y.transformPosition(new Vector3f(d.from).sub(0, 2, 0));
            case TurretAssembly.DRIVE -> y.transformPosition(new Vector3f(m ? 5 : 7, 9.4f, m ? 4 : 5));
            case TurretAssembly.SENSOR -> q.transformPosition(m ? new Vector3f(-2.9f, 4.6f, 2.4f) : new Vector3f(-4.4f, 6.4f, 0));
            case TurretAssembly.ARMOUR -> m ? q.transformPosition(new Vector3f(4, 0, 2)) : y.transformPosition(new Vector3f(11, 15, 3));
            default -> shield != null && front(shield) ? q.transformPosition(new Vector3f(m ? 5 : 6.5f, 0, 9)) : y.transformPosition(new Vector3f(m ? 11 : 9.3f, 21.5f, 0));
        };
    }
}
