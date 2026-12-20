package com.mrgregles.bsp_weapons.weapon;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A hit as both ends see it (D599, way A of D605, R7 and R8 of D608): the shooter's crosshair flashes four ticks in the shot's
 * colour (its Core's tier colour), and eight sparks of that colour fly back off the point the shot struck. The figures are
 * here, where a test reads them; the client draws them. Players and mobs flinch and flash red as the game makes them.
 */
public final class HitLook {
    /** How long the marker shows, fading, in milliseconds: three tenths of a second, as on the page. */
    public static final int MARK_MILLIS = 300;
    /** Where each of the marker's four ticks runs, out from the crosshair's middle along a diagonal, in screen pixels. */
    public static final int MARK_FROM = 4, MARK_TO = 8;
    /** The sparks: how many, how many ticks they last (about a third of a second), how far back off the point they fly. */
    public static final int SPARKS = 8, SPARK_TICKS = 7;
    public static final double SPARK_REACH = 0.45;
    /** How much the game's particles slow each tick: they keep this share of their speed. */
    public static final double PARTICLE_KEEP = 0.96;

    private HitLook() {
    }

    /** How strongly the marker shows {@code millis} after the hit: full at once, gone after {@link #MARK_MILLIS}; nothing before the hit. */
    public static float markAlpha(long millis) {
        if (millis < 0 || millis >= MARK_MILLIS) return 0;
        return 1 - millis / (float) MARK_MILLIS;
    }

    /** The sparks drawn at the player's particle setting's share (everything 1, decreased a half, minimal a tenth): never fewer than one. */
    public static int sparks(double share) {
        if (!(share > 0)) return 1;
        return Math.max(1, Math.min(SPARKS, (int) Math.round(SPARKS * share)));
    }

    /**
     * The speed a spark starts at to come to rest {@code reach} blocks away, losing a twenty-fifth a tick over its life of
     * {@code ticks}: the sum of v, 0.96v, ... over the life is v (1 - 0.96^L) / 0.04.
     */
    public static double sparkSpeed(double reach, int ticks) {
        return reach * (1 - PARTICLE_KEEP) / (1 - Math.pow(PARTICLE_KEEP, Math.max(1, ticks)));
    }

    /** How far back off the face, at the least, a spark flies: never into the block or the creature it struck. */
    public static final double SPARK_BACK = 0.3;

    /**
     * A spark's course {@code d}, turned to fly at least {@link #SPARK_BACK} back along {@code back} (the way the shot came):
     * its share across {@code back} is kept in direction and the course made one block long again. Both are one block long.
     */
    public static Vec3 sparkCourse(Vec3 d, Vec3 back) {
        double along = d.dot(back);
        if (along >= SPARK_BACK) return d;
        Vec3 across = d.subtract(back.scale(along));
        double length = across.length();
        if (length < 1e-9) return back;
        return back.scale(SPARK_BACK).add(across.scale(Math.sqrt(1 - SPARK_BACK * SPARK_BACK) / length));
    }

    /**
     * Where a shot moving from {@code from} by {@code move} struck a thing: where its path enters the thing's own box; failing that
     * (a shot that grazed the edge the game widens a box by), where it enters the box widened as the game finds the hit; failing
     * that (already inside), the shot's own place.
     */
    public static Vec3 struckAt(Entity target, Vec3 from, Vec3 move) {
        AABB box = target.getBoundingBox();
        Vec3 to = from.add(move);
        return box.clip(from, to).or(() -> box.inflate(0.3).clip(from, to)).orElse(from);
    }

    /** Whether a hit that landed on {@code target} shows its shooter the marker: anything living but the shooter themselves. */
    public static boolean marks(Entity shooter, LivingEntity target) {
        return shooter != null && target != null && target != shooter;
    }
}
