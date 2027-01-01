package com.mrgregles.bsp_weapons.alarm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * How far an alarm's light gets each way round it before a block stops it, on a client: light does not go through walls, and an
 * alarm whose light stays behind one need not be drawn. It looks a few ways each tick, not at every frame.
 */
public final class AlarmBeams {
    /** How far the light reaches where nothing stops it, in blocks. */
    public static final double REACH = 66 / 16.0;
    static final int WAYS = 32;
    private static final int EACH_TICK = 4;
    private final float[] far = new float[WAYS];
    private boolean known;
    private int next;
    private AABB box;

    /** Looks a few ways further round; all of them the first time. {@code frame} turns "up" to the side the alarm faces, {@code height} is the lamp's over the block's middle. */
    public void look(Level level, BlockPos pos, Matrix4f frame, double height) {
        Vector3f up = frame.transformDirection(new Vector3f(0, 1, 0));
        Vec3 from = Vec3.atCenterOf(pos).add(up.x * height, up.y * height, up.z * height);
        for (int i = known ? EACH_TICK : WAYS; i > 0; i--, next = (next + 1) % WAYS) far[next] = (float) clear(level, pos, from, way(frame, next));
        known = true;
        double x0 = from.x, y0 = from.y, z0 = from.z, x1 = x0, y1 = y0, z1 = z0;
        for (int i = 0; i < WAYS; i++) {
            Vec3 end = from.add(way(frame, i).scale(far[i]));
            x0 = Math.min(x0, end.x);
            y0 = Math.min(y0, end.y);
            z0 = Math.min(z0, end.z);
            x1 = Math.max(x1, end.x);
            y1 = Math.max(y1, end.y);
            z1 = Math.max(z1, end.z);
        }
        box = new AABB(x0, y0, z0, x1, y1, z1);
    }

    /** Dark: what it knew of the blocks round it is out of date. */
    public void forget() {
        known = false;
        box = null;
    }

    /** How far the light gets at this angle round the lamp, in blocks. */
    public double far(double angle) {
        if (!known) return REACH;
        double at = Mth.positiveModulo(angle / (2 * Math.PI), 1) * WAYS;
        int i = (int) at % WAYS;
        return Mth.lerp(at - Math.floor(at), far[i], far[(i + 1) % WAYS]);
    }

    /** What is drawn of an alarm: its own block, the plates and the lamp before it if it folds out, and its light. */
    public AABB with(BlockPos pos, Direction facing, boolean folds) {
        AABB all = new AABB(pos);
        if (folds) all = all.minmax(new AABB(pos.relative(facing))).inflate(0.5);
        return box == null ? all : all.minmax(box);
    }

    private static Vec3 way(Matrix4f frame, int i) {
        double a = i * 2 * Math.PI / WAYS;
        Vector3f v = frame.transformDirection(new Vector3f((float) Math.cos(a), 0, (float) -Math.sin(a)));
        return new Vec3(v.x, v.y, v.z);
    }

    /** Up to the first block that is not its own and lets no light by; glass does. */
    static double clear(BlockGetter level, BlockPos self, Vec3 from, Vec3 way) {
        Vec3 to = from.add(way.scale(REACH));
        return BlockGetter.traverseBlocks(from, to, level, (l, at) -> {
            if (at.equals(self)) return null;
            BlockHitResult hit = ClipContext.Block.VISUAL.get(l.getBlockState(at), l, at, CollisionContext.empty()).clip(from, to, at);
            return hit == null ? null : hit.getLocation().distanceTo(from);
        }, l -> REACH);
    }
}
