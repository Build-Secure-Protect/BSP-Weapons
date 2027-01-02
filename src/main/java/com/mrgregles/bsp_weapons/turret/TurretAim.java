package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.function.Predicate;

/**
 * Where a turret's gun points and how it gets there: a turn about its own up from its front and a tip above its own floor, both in
 * radians. The server moves the gun by it and a client draws by it, so the two cannot disagree.
 */
public final class TurretAim {
    /** How far the gun has turned to the left of its front, and how far it is tipped up. */
    public record Pose(double turn, double up) {
        public static final Pose REST = new Pose(0, 0);

        public Pose lerp(Pose to, double share) {
            return new Pose(turn + around(to.turn - turn) * share, up + (to.up - up) * share);
        }
    }

    /** The lowest a gun tips, as {@link TurretMount#reaches} has it, and the highest: straight up. */
    public static final double LOWEST = Math.asin(-0.35), HIGHEST = Math.PI / 2;
    /** Either side of its front, without a Drive. */
    public static final double HALF = Math.toRadians(TurretMount.HALF);
    /** How far a gunner's crosshair and a gun's own line are followed for something to point at, in blocks. */
    public static final double SIGHT = 64;
    /** A gun tips this share as fast as it turns. */
    private static final double TIP = 0.7;

    private TurretAim() {
    }

    /** An angle brought within half a circle either way. */
    public static double around(double angle) {
        return Math.atan2(Math.sin(angle), Math.cos(angle));
    }

    /** The way a gun in this pose points, in the world. */
    public static Vec3 way(TurretMount mount, Pose pose) {
        double flat = Math.cos(pose.up);
        return out(mount, Math.sin(pose.turn) * flat, Math.sin(pose.up), Math.cos(pose.turn) * flat);
    }

    private static Vec3 out(TurretMount mount, double right, double up, double ahead) {
        Vec3 u = Vec3.atLowerCornerOf(mount.facing().getNormal()), a = Vec3.atLowerCornerOf(mount.front().getNormal());
        return u.cross(a).scale(right).add(u.scale(up)).add(a.scale(ahead));
    }

    /** The pose that points along {@code way}, or as near to it as this turret gets. A way straight up leaves the turn as it is. */
    public static Pose towards(TurretMount mount, Vec3 way, boolean fullCircle, Pose now) {
        if (way.lengthSqr() < 1e-9) return now;
        Vec3 u = Vec3.atLowerCornerOf(mount.facing().getNormal()), a = Vec3.atLowerCornerOf(mount.front().getNormal());
        double right = way.dot(u.cross(a)), up = way.dot(u), ahead = way.dot(a), flat = Math.sqrt(right * right + ahead * ahead);
        double turn = flat < 1e-3 * way.length() ? now.turn : Math.atan2(right, ahead);
        if (!fullCircle) turn = Mth.clamp(turn, -HALF, HALF);
        return new Pose(turn, Mth.clamp(Math.atan2(up, flat), LOWEST, HIGHEST));
    }

    /** One step towards a pose, no further than {@code most} radians of turn. A turret that turns half a circle never goes round by its back. */
    public static Pose step(Pose now, Pose to, double most, boolean fullCircle) {
        double turn = fullCircle ? around(to.turn - now.turn) : to.turn - now.turn, then = now.turn + Mth.clamp(turn, -most, most);
        return new Pose(fullCircle ? around(then) : Mth.clamp(then, -HALF, HALF), Mth.clamp(now.up + Mth.clamp(to.up - now.up, -most * TIP, most * TIP), LOWEST, HIGHEST));
    }

    /** A point of the gun's own frame, in sixteenths of a block from its pivot with the barrels along z, as a place in the world. */
    public static Vec3 place(BlockPos base, TurretMount mount, TurretSpec spec, Pose pose, float x, float y, float z) {
        return place(Vec3.atCenterOf(base), mount, spec, pose, x, y, z);
    }

    /** The same for a turret whose foot fills the block about {@code stand} ({@link TurretBaseBlockEntity#stand}). */
    public static Vec3 place(Vec3 stand, TurretMount mount, TurretSpec spec, Pose pose, float x, float y, float z) {
        Vector3f at = TurretLook.pitch(spec, pose.turn, pose.up).transformPosition(new Vector3f(x, y, z)).div(16).sub(0, 0.5f, 0);
        Matrix4f frame = mount.frame();
        frame.transformPosition(at);
        return stand.add(at.x, at.y, at.z);
    }

    /** What the gun turns about. */
    public static Vec3 pivot(BlockPos base, TurretMount mount, TurretSpec spec) {
        return pivot(Vec3.atCenterOf(base), mount, spec);
    }

    public static Vec3 pivot(Vec3 stand, TurretMount mount, TurretSpec spec) {
        return place(stand, mount, spec, Pose.REST, 0, 0, 0);
    }

    /** Where its barrels tip, in this pose: a Siege turret's hinge swings round with its house. */
    public static Vec3 pivot(Vec3 stand, TurretMount mount, TurretSpec spec, Pose pose) {
        return place(stand, mount, spec, pose, 0, 0, 0);
    }

    /** How it must point for the line of its barrels to go through {@code mark}: it turns about its own middle, and tips at the hinge that turn has brought round. */
    public static Pose onto(Vec3 stand, TurretMount mount, TurretSpec spec, Vec3 mark, boolean fullCircle, Pose now) {
        Pose round = towards(mount, mark.subtract(stand), fullCircle, now);
        return new Pose(round.turn, towards(mount, mark.subtract(pivot(stand, mount, spec, round)), true, now).up);
    }

    /** Where its gunner looks from: over its barrels. */
    public static Vec3 eye(BlockPos base, TurretMount mount, TurretSpec spec, Pose pose) {
        return eye(Vec3.atCenterOf(base), mount, spec, pose);
    }

    public static Vec3 eye(Vec3 stand, TurretMount mount, TurretSpec spec, Pose pose) {
        Vector3f eye = TurretLook.eye(spec);
        if (TurretLook.siege(spec)) pose = new Pose(pose.turn, 0); // over the muzzles, however far they tip
        return place(stand, mount, spec, pose, eye.x, eye.y, eye.z);
    }

    /** The same, no higher than there is room for: a big turret may stand under a low ceiling. */
    public static Vec3 eye(Level level, TurretBaseBlockEntity base, TurretSpec spec, Pose pose) {
        Vec3 eye = eye(base.stand(), base.mount(), spec, pose);
        if (!TurretLook.siege(spec)) return eye;
        Vec3 from = pivot(base.stand(), base.mount(), spec, pose);
        BlockHitResult wall = FieldOfFire.first(level, from, eye, base.getBlockPos(), base.getBlockPos());
        return wall == null ? eye : wall.getLocation().add(from.subtract(eye).normalize().scale(0.25));
    }

    /** The first thing a line from the turret meets within {@link #SIGHT}: a creature, a block, or the line's end. The turret itself and its gunner are looked through. */
    public static Vec3 sighted(Level level, Vec3 from, Vec3 way, BlockPos base, TurretMount mount, @Nullable Entity gunner) {
        return first(level, from, from.add(way.scale(SIGHT)), base, mount, gunner);
    }

    /** The same as far as {@code far}, and never over ground the server is not running. */
    public static Vec3 sighted(Level level, Vec3 from, Vec3 way, double far, BlockPos base, TurretMount mount, @Nullable Entity gunner) {
        return first(level, from, FieldOfFire.running(level, from, from.add(way.scale(far))), base, mount, gunner);
    }

    /** The same past whoever {@code passes} names. */
    static Vec3 sighted(Level level, Vec3 from, Vec3 way, double far, BlockPos base, TurretMount mount, @Nullable Entity gunner, Predicate<Entity> passes) {
        return first(level, from, FieldOfFire.running(level, from, from.add(way.scale(far))), base, mount, gunner, passes);
    }

    private static Vec3 first(Level level, Vec3 from, Vec3 to, BlockPos base, TurretMount mount, @Nullable Entity gunner) {
        return first(level, from, to, base, mount, gunner, e -> false);
    }

    private static Vec3 first(Level level, Vec3 from, Vec3 to, BlockPos base, TurretMount mount, @Nullable Entity gunner, Predicate<Entity> passes) {
        BlockHitResult wall = FieldOfFire.first(level, from, to, base, base.relative(mount.facing()));
        Vec3 end = wall == null ? to : wall.getLocation();
        double best = from.distanceToSqr(end);
        for (Entity e : level.getEntities(gunner, new AABB(from, end), e -> e.isPickable() && !e.isSpectator() && !passes.test(e))) {
            Vec3 at = e.getBoundingBox().clip(from, end).orElse(null);
            if (at == null || from.distanceToSqr(at) >= best) continue;
            best = from.distanceToSqr(at);
            end = at;
        }
        return end;
    }
}
