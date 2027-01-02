package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;

/**
 * How a Siege Shell flies (D902): thrown by its barrel, it falls a little faster each tick and nothing else slows it. Its speed is
 * what carries it its reach from a barrel at 45 degrees, the highest a Siege turret tips, so each tip has one place it comes down.
 * The shell on the server, what a client draws and the gunner's mark all go by this.
 */
public final class ShellPath {
    /** What a shell's fall gains, in blocks a tick, each tick. */
    public static final double GRAVITY = 0.05;
    /** How far down and up a Siege turret's barrels tip, as it stands: one that hangs from a ceiling has the two the other way round. */
    public static final double LOWEST = Math.toRadians(-5), HIGHEST = Math.toRadians(45);
    /** The longest a shell is in the air, in ticks: a long way down a cliff. */
    public static final int LONGEST = 400;

    /** Where a shell comes down and how many ticks it takes. */
    public record Landing(Vec3 at, int ticks) {
    }

    /** How a turret's barrels must lie for a shell to come down on a point, and how many ticks it flies. */
    public record Lay(TurretAim.Pose pose, double ticks) {
    }

    /** How near to its mark a shell must come, in blocks. */
    private static final double NEAR = 1.5;

    private ShellPath() {
    }

    /** The speed that carries a shell {@code reach} blocks over level ground from 45 degrees. */
    public static double speed(double reach) {
        return Math.sqrt(GRAVITY * Math.max(0, reach));
    }

    /** The first tick's way of a shell thrown along {@code way}: half a tick's fall in, so that it is on the true curve at each tick's end. */
    public static Vec3 thrown(Vec3 way, double speed) {
        return way.normalize().scale(speed).subtract(0, GRAVITY / 2, 0);
    }

    /** The next tick's way. */
    public static Vec3 fall(Vec3 way) {
        return way.subtract(0, GRAVITY, 0);
    }

    /** As near to {@code pose} as the barrels of a Siege turret come. */
    public static TurretAim.Pose held(TurretAim.Pose pose) {
        return new TurretAim.Pose(pose.turn(), Mth.clamp(pose.up(), LOWEST, HIGHEST));
    }

    /** A Siege turret's middle mouth, in this pose. */
    public static Vec3 mouth(Vec3 stand, TurretMount mount, TurretSpec spec, TurretAim.Pose pose) {
        List<Vector3f> all = TurretLook.mouths(spec);
        float y = 0, z = 0;
        for (Vector3f m : all) {
            y += m.y / all.size();
            z += m.z / all.size();
        }
        return TurretAim.place(stand, mount, spec, pose, 0, y, z);
    }

    /** The lower of the two ways to lob a shell onto {@code mark}, or null when it lies out of reach of these barrels. */
    @Nullable
    public static Lay onto(Vec3 stand, TurretMount mount, TurretSpec spec, double speed, Vec3 mark, TurretAim.Pose now) {
        boolean hangs = mount.facing() == net.minecraft.core.Direction.DOWN; // its up is the world's down, and its barrels tip the other way (D932)
        double turn = TurretAim.towards(mount, mark.subtract(stand), true, now).turn(), up = 0, flat = 0, v = speed * speed;
        for (int i = 0; i < 5; i++) { // its mouth moves as its barrels tip
            Vec3 way = mark.subtract(mouth(stand, mount, spec, new TurretAim.Pose(turn, up)));
            flat = Math.sqrt(way.x * way.x + way.z * way.z);
            double under = v * v - GRAVITY * (GRAVITY * flat * flat + 2 * way.y * v);
            if (flat < 1 || under < 0) return null;
            up = Math.atan((v - Math.sqrt(under)) / (GRAVITY * flat)) * (hangs ? -1 : 1);
        }
        return up < LOWEST || up > HIGHEST ? null : new Lay(new TurretAim.Pose(turn, up), flat / (speed * Math.cos(up)));
    }

    /** Whether a shell thrown from {@code from} along {@code way} comes to {@code mark} before it meets a block. */
    public static boolean comes(Level level, Vec3 from, Vec3 way, double speed, Vec3 mark, BlockPos base) {
        Vec3 go = thrown(way, speed);
        for (int i = 0; i < LONGEST; i++) {
            Vec3 to = from.add(go);
            if (to.y < level.getMinBuildHeight() || !level.isLoaded(BlockPos.containing(to))) return false;
            BlockHitResult hit = FieldOfFire.first(level, from, to, base, base);
            Vec3 end = hit == null ? to : hit.getLocation(), line = end.subtract(from);
            double along = line.lengthSqr() < 1e-9 ? 0 : Mth.clamp(mark.subtract(from).dot(line) / line.lengthSqr(), 0, 1);
            if (from.add(line.scale(along)).distanceToSqr(mark) <= NEAR * NEAR) return true;
            if (hit != null) return false;
            from = to;
            go = fall(go);
        }
        return false;
    }

    /** Where a shell that leaves {@code from} by {@code way} meets a block, or null when it leaves the ground that is loaded first. {@code base} is the turret's own, looked through. */
    @Nullable
    public static Landing lands(Level level, Vec3 from, Vec3 way, BlockPos base) {
        for (int i = 1; i <= LONGEST; i++) {
            Vec3 to = from.add(way);
            if (to.y < level.getMinBuildHeight() || !level.isLoaded(BlockPos.containing(to))) return null;
            BlockHitResult hit = FieldOfFire.first(level, from, to, base, base);
            if (hit != null) return new Landing(hit.getLocation(), i);
            from = to;
            way = fall(way);
        }
        return null;
    }
}
