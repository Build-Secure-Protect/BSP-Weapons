package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** What a turret on a base can hit: the one answer both the base's map and the turret's own aim go by. */
public record FieldOfFire(BlockPos base, TurretMount mount, Vec3 eye, double range, boolean fullCircle) {
    /** What a square of the map shows: nothing to stand on, a wall, ground out of its reach, ground it can hit. */
    public static final byte NOTHING = 0, WALL = 1, SAFE = 2, HIT = 3;
    private static final int DEEP = 16;

    /** The field of a base with this turret; with none, of nothing at all: its range is 0. */
    public static FieldOfFire of(BlockPos base, TurretMount mount, @Nullable TurretSpec spec, @Nullable TurretSheet sheet) {
        return of(base, Vec3.atCenterOf(base), mount, spec, sheet);
    }

    /** The same for a turret whose foot fills the block about {@code stand}, which need not be its base's. */
    public static FieldOfFire of(BlockPos base, Vec3 stand, TurretMount mount, @Nullable TurretSpec spec, @Nullable TurretSheet sheet) {
        Vec3 up = Vec3.atLowerCornerOf(mount.facing().getNormal());
        return new FieldOfFire(base, mount, stand.add(up.scale(TurretLook.pivot(spec) - 0.5)), sheet == null ? 0 : sheet.get(com.mrgregles.bsp_weapons.parts.Stat.RANGE), sheet != null && sheet.fullCircle());
    }

    /** The same, looking no further than {@code most} blocks. */
    FieldOfFire within(double most) {
        return new FieldOfFire(base, mount, eye, Math.min(range, most), fullCircle);
    }

    /** Whether the turret can turn to {@code target}, reach it, and see it with no block in the way. */
    public boolean hits(BlockGetter level, Vec3 target) {
        Vec3 way = target.subtract(eye);
        return way.lengthSqr() <= range * range && mount.reaches(way, fullCircle) && clear(level, target);
    }

    /** Whether nothing solid but the turret itself stands between its gun and there. */
    private boolean clear(BlockGetter level, Vec3 target) {
        return first(level, eye, target, base, base.relative(mount.facing())) == null;
    }

    /** Where a line from a turret first meets something solid, its own base and body looked through, or null when it meets nothing: what its aim, its shots and the map all go by. */
    @Nullable
    public static BlockHitResult first(BlockGetter level, Vec3 from, Vec3 to, BlockPos base, BlockPos body) {
        return BlockGetter.traverseBlocks(from, to, level, (l, at) -> {
            if (at.equals(base) || at.equals(body)) return null;
            BlockState state = l.getBlockState(at);
            if (state.isAir() || HiddenBaseBlock.partOf(l, at, state, base) || SiegeTurretBlock.partOf(at, state, base)) return null;
            VoxelShape shape = state.getCollisionShape(l, at);
            return shape.isEmpty() ? null : shape.clip(from, to, at);
        }, l -> null);
    }

    /** How far a line gets before it leaves the ground this server is running, which nothing that fires may load; on a client, all the way. */
    public static Vec3 running(net.minecraft.world.level.Level level, Vec3 from, Vec3 to) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return to;
        Vec3 way = to.subtract(from);
        java.util.TreeSet<Double> steps = new java.util.TreeSet<>(); // where it goes from one chunk into the next
        edges(steps, from.x, way.x);
        edges(steps, from.z, way.z);
        steps.add(1.0);
        double last = 0;
        for (double t : steps) {
            if (!server.isPositionEntityTicking(BlockPos.containing(from.add(way.scale((last + t) / 2))))) return from.add(way.scale(Math.max(0, last - 0.01 / way.length())));
            last = t;
        }
        return to;
    }

    private static void edges(java.util.Set<Double> out, double from, double way) {
        if (Math.abs(way) < 1e-9) return;
        int a = (int) Math.floor(from / 16), b = (int) Math.floor((from + way) / 16);
        for (int i = Math.min(a, b) + 1; i <= Math.max(a, b); i++) out.add(Math.min(1, Math.max(0, (i * 16 - from) / way)));
    }

    /** The map's square over this column: a player standing there, seen from the height of the gun down. */
    public byte look(BlockGetter level, int x, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, (int) Math.floor(eye.y), z);
        if (at.getX() == base.getX() && at.getZ() == base.getZ()) return SAFE;
        if (!open(level, at)) return WALL;
        for (int i = 0; i < DEEP; i++) {
            at.setY(at.getY() - 1);
            if (open(level, at)) continue;
            return hits(level, new Vec3(x + 0.5, at.getY() + 1.9, z + 0.5)) ? HIT : SAFE;
        }
        return NOTHING;
    }

    private static boolean open(BlockGetter level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return state.isAir() || state.getCollisionShape(level, at).isEmpty();
    }
}
