package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * How a Siege Shell flies (D902): thrown by its barrel, it falls a little faster each tick and nothing else slows it. Its speed is
 * what carries it its reach from a barrel at 45 degrees, the highest a Siege turret tips, so each tip has one place it comes down.
 * The shell on the server, what a client draws and the gunner's mark all go by this.
 */
public final class ShellPath {
    /** What a shell's fall gains, in blocks a tick, each tick. */
    public static final double GRAVITY = 0.05;
    /** How far down and up a Siege turret's barrels tip. */
    public static final double LOWEST = Math.toRadians(-5), HIGHEST = Math.toRadians(45);
    /** The longest a shell is in the air, in ticks: a long way down a cliff. */
    public static final int LONGEST = 400;

    /** Where a shell comes down and how many ticks it takes. */
    public record Landing(Vec3 at, int ticks) {
    }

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
