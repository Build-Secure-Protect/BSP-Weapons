package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The Siege Launcher's guided rocket (D520, D537): while its shooter holds the trigger, the rocket's course turns towards
 * the point under their aim, at most {@link #MAX_TURN_DEGREES} a tick, its speed kept; once they let go it flies straight
 * on for good. The steering and its books are the server's; {@link #guides} and {@link #aimPoint} also serve the client's guide beam.
 */
public final class Steering {
    /** The most a guided rocket's course turns in a tick (D520). */
    public static final double MAX_TURN_DEGREES = 4;
    /** Who steered a rocket, and the game tick they last did: the walk reads it (D537). The server thread only. */
    private static final Map<LivingEntity, Long> GUIDED_AT = new WeakHashMap<>();
    /** How many times each shooter has pressed a launcher's trigger: a rocket is guided only by the press that fired it. The server thread only. */
    private static final Map<LivingEntity, Integer> PRESSES = new WeakHashMap<>();

    private Steering() {
    }

    /** Whether this weapon's class fires a rocket that is guided while the trigger is held: a class whose shot bursts as a blast. */
    public static boolean guides(ItemStack stack) {
        if (!(stack.getItem() instanceof WeaponItem item)) return false;
        Pattern pattern = WeaponData.pattern(item.pattern());
        return pattern != null && pattern.blast() != null;
    }

    /** Whether the shooter holds the trigger of a guiding weapon down: the use button kept on a launcher. */
    public static boolean holding(LivingEntity shooter) {
        return shooter.isAlive() && !shooter.isSpectator() && shooter.isUsingItem() && guides(shooter.getUseItem());
    }

    /** Books a press of a launcher's trigger: every rocket in flight from an earlier press is let go. */
    public static void press(LivingEntity shooter) {
        PRESSES.merge(shooter, 1, Integer::sum);
    }

    /** The shooter's presses so far: a rocket keeps the number it was fired on. */
    public static int presses(LivingEntity shooter) {
        return PRESSES.getOrDefault(shooter, 0);
    }

    /** Books that the shooter steered a rocket on this tick. */
    static void steered(LivingEntity shooter, long now) {
        GUIDED_AT.put(shooter, now);
    }

    /** Whether the shooter is guiding a rocket: one was steered for them on this tick or the last. */
    public static boolean guiding(LivingEntity shooter, long now) {
        Long at = GUIDED_AT.get(shooter);
        return at != null && at >= now - 1 && at <= now;
    }

    /**
     * The course turned towards {@code toward} by at most {@code maxDegrees}, its speed kept. A course already within that
     * angle of the way wanted takes it exactly; no way at all, or no course, leaves it as it is.
     */
    public static Vec3 turn(Vec3 course, Vec3 toward, double maxDegrees) {
        double speed = course.length(), length = toward.length();
        if (speed < 1e-9 || length < 1e-9 || Double.isNaN(length)) return course;
        Vec3 u = course.scale(1 / speed), v = toward.scale(1 / length);
        double cos = Math.max(-1, Math.min(1, u.dot(v)));
        double max = Math.toRadians(Math.max(0, maxDegrees));
        if (Math.acos(cos) <= max) return v.scale(speed);
        Vec3 side = v.subtract(u.scale(cos)); // the part of the way wanted that lies across the course
        if (side.length() < 1e-6) { // wanted straight back: turn upwards, or sideways for a course straight up or down
            side = u.cross(Math.abs(u.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(u);
        }
        side = side.scale(1 / side.length());
        return u.scale(Math.cos(max)).add(side.scale(Math.sin(max))).scale(speed);
    }

    /**
     * The point under the shooter's aim, out to {@code reach} blocks: the point on the first block or creature the look meets,
     * or the end of the reach. The look ends at the edge of ground that is not loaded and ready, and never loads or waits for it.
     * The rocket being steered and the shooter's other rockets are not aimed at.
     */
    public static Vec3 aimPoint(LivingEntity shooter, double reach, @Nullable Entity steered) {
        Level level = shooter.level();
        Vec3 eye = shooter.getEyePosition();
        Vec3 end = eye.add(shooter.getLookAngle().scale(Math.max(1, reach)));
        BlockHitResult block = clipLoaded(level, eye, end, shooter);
        Vec3 stop = block.getLocation();
        AABB box = new AABB(eye, stop).inflate(1);
        // the crosshair's own pick: the point on the creature's box the look meets, not where it stands
        EntityHitResult creature = ProjectileUtil.getEntityHitResult(shooter, eye, stop, box,
                e -> e != steered && e.isPickable() && !e.isSpectator() && !(e instanceof RocketEntity r && (r.getOwner() == shooter || r.shooterId() == shooter.getId())) && !e.isPassengerOfSameVehicle(shooter)
                        && !e.getBoundingBox().inflate(e.getPickRadius()).contains(eye), // one the shooter stands inside would turn the rocket back on them
                eye.distanceToSqr(stop));
        return creature != null ? creature.getLocation() : stop;
    }

    /**
     * A look along blocks, as the game's own, that stops where the ground is not loaded and ready: the chunk is read only if
     * it is already there, so the look never loads ground nor waits on ground still being made.
     */
    private static BlockHitResult clipLoaded(Level level, Vec3 from, Vec3 to, Entity viewer) {
        ClipContext context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer);
        return BlockGetter.traverseBlocks(from, to, context, (c, pos) -> {
            net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(net.minecraft.core.SectionPos.blockToSectionCoord(pos.getX()), net.minecraft.core.SectionPos.blockToSectionCoord(pos.getZ()));
            if (chunk == null) return BlockHitResult.miss(Vec3.atCenterOf(pos), Direction.UP, pos);
            BlockState state = chunk.getBlockState(pos);
            return level.clipWithInteractionOverride(c.getFrom(), c.getTo(), pos, c.getBlockShape(state, level, pos), state);
        }, c -> {
            Vec3 back = c.getFrom().subtract(c.getTo());
            return BlockHitResult.miss(c.getTo(), Direction.getNearest(back.x, back.y, back.z), BlockPos.containing(c.getTo()));
        });
    }
}
