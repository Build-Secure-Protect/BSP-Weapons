package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Smoke and Sparks (D785): a turret smokes from half its health down, and from a quarter down smokes heavily and throws sparks; a
 * wreck smokes. Asked for by its renderer, so a turret nobody sees makes none, and all of them together make only so much a second.
 */
final class TurretSmoke {
    /** Milliseconds between two puffs from half health down, from a quarter down, and between two sparks. */
    private static final long PUFF = 600, HEAVY = 300, SPARK = 143;
    /** Puffs and sparks that all turrets in sight may make in one second. */
    private static final int MOST = 60;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(1, 0.77f, 0.4f), 0.6f);
    private static final Map<TurretBaseBlockEntity, long[]> NEXT = new WeakHashMap<>();
    private static long second;
    private static int made;

    private TurretSmoke() {
    }

    /** Milliseconds between puffs at this share of its health, or 0 for no smoke. */
    static long every(double left) {
        return left > 0.5 ? 0 : left > 0.25 ? PUFF : HEAVY;
    }

    static void over(TurretBaseBlockEntity be) {
        double left = be.health().left();
        long every = every(left);
        Minecraft mc = Minecraft.getInstance();
        if (every == 0 || mc.level == null || be.getLevel() != mc.level || mc.isPaused()) return;
        long now = Util.getMillis();
        if (now / 1000 != second) {
            second = now / 1000;
            made = 0;
        }
        long[] next = NEXT.computeIfAbsent(be, k -> new long[2]);
        RandomSource rand = mc.level.random;
        BlockPos at = be.getBlockPos();
        Vec3 up = Vec3.atLowerCornerOf(be.mount().facing().getNormal()), top = Vec3.atCenterOf(at).add(up.scale(0.75));
        if (now >= next[0] && made < MOST) {
            next[0] = now + every;
            made++;
            mc.level.addParticle(ParticleTypes.LARGE_SMOKE, true, top.x + rand.nextGaussian() * 0.15, top.y + rand.nextGaussian() * 0.1, top.z + rand.nextGaussian() * 0.15, 0, 0.03, 0);
        }
        if (left <= 0 || left > 0.25 || now < next[1] || made >= MOST) return;
        next[1] = now + SPARK;
        made++;
        Particle spark = mc.particleEngine.createParticle(EMBER, top.x + rand.nextGaussian() * 0.2, top.y + rand.nextGaussian() * 0.2, top.z + rand.nextGaussian() * 0.2, 0, 0, 0);
        if (spark == null) return;
        spark.setLifetime(8);
        spark.setColor(1, 0.77f, 0.4f);
        spark.setParticleSpeed(rand.nextGaussian() * 0.12, 0.1 + rand.nextDouble() * 0.12, rand.nextGaussian() * 0.12);
    }
}
