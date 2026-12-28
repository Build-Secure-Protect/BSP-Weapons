package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * How a base stands: {@code facing} is the way its turret rises from it (up on a floor, down on a ceiling, away from a wall) and
 * {@code front} the way the turret points at rest, always square to it. Seen from the turret, up is {@code facing}, ahead is
 * {@code front}. The front is kept as a number of quarter turns from the south, or on a wall from straight down.
 */
public record TurretMount(Direction facing, Direction front) {
    /** Without a Drive a turret turns this many degrees to either side of its front (D732). */
    public static final double HALF = 90;

    public static TurretMount of(Direction facing, int turn) {
        Direction front = rest(facing);
        for (int i = 0; i < (turn & 3); i++) front = front.getClockWise(facing.getAxis());
        return new TurretMount(facing, front);
    }

    /** The mount a player gets: on a floor or ceiling the front points the way they look, on a wall straight down. */
    public static TurretMount placed(Direction facing, Direction look) {
        return new TurretMount(facing, facing.getAxis().isVertical() ? look : Direction.DOWN);
    }

    private static Direction rest(Direction facing) {
        return facing.getAxis().isVertical() ? Direction.SOUTH : Direction.DOWN;
    }

    /** The quarter turns from rest to this front. */
    public int turn() {
        for (int i = 0; i < 4; i++) if (of(facing, i).front == front) return i;
        throw new IllegalStateException(front + " is not square to " + facing);
    }

    /** The turret's own frame in the world: its right hand, its up and its ahead. */
    public Matrix4f frame() {
        Vec3 up = Vec3.atLowerCornerOf(facing.getNormal()), ahead = Vec3.atLowerCornerOf(front.getNormal()), right = up.cross(ahead);
        return new Matrix4f((float) right.x, (float) right.y, (float) right.z, 0, (float) up.x, (float) up.y, (float) up.z, 0,
                (float) ahead.x, (float) ahead.y, (float) ahead.z, 0, 0, 0, 0, 1);
    }

    /** Whether a turret here can turn to point along {@code way}: never back through what it stands on, and only within its half circle unless it turns all the way round. */
    public boolean reaches(Vec3 way, boolean fullCircle) {
        double up = way.dot(Vec3.atLowerCornerOf(facing.getNormal()));
        if (way.lengthSqr() < 1e-9 || up < -0.35 * way.length()) return false;
        return fullCircle || way.dot(Vec3.atLowerCornerOf(front.getNormal())) >= -1e-6;
    }
}
