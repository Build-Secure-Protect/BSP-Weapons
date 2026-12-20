package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.network.BlastPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The Siege Launcher's blast as its onlookers see it (D548), as on the refined page: a burst of gold and white cubes flung out
 * to about its reach, a flash, smoke rolling up and debris from the ground it went off over, and a gold ring on the ground at
 * its radius that fades in a second and a half. The Frag flings more sparks, the Breacher more debris. Every broken block
 * popping out as its item is the server's doing. The client only.
 */
public final class BlastLook {
    private static final Vector3f GOLD = new Vector3f(1f, 0.82f, 0.23f), WHITE = new Vector3f(1f, 0.97f, 0.88f);
    /** How long the ring lasts: a second and a half. */
    private static final int RING_MILLIS = 1500, MOST_RINGS = 32;

    private record Ring(ClientLevel level, Vec3 at, double ground, float radius, long start) {
    }

    private static final List<Ring> RINGS = new ArrayList<>();

    private BlastLook() {
    }

    /** A blast went off near this player: its cubes, flash, smoke and debris now, and its ring for the next second and a half. */
    public static void show(BlastPacket p) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Vec3 at = p.at();
        float r = p.radius();
        RandomSource rand = level.random;
        // the player's particle setting is followed for all but the flash: everything, half, or a tenth
        double share = switch (mc.options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 0.5;
            case MINIMAL -> 0.1;
        };
        level.addParticle(ParticleTypes.FLASH, true, at.x, at.y, at.z, 0, 0, 0);
        // the cubes: flung out every way to about the blast's reach. The game's own speed for a new particle is thrown away and
        // set after it is made: to come to rest d away losing a twenty-fifth a tick over its life of L ticks, it starts at d / 25 / (1 - 0.96^L)
        int cubes = (int) ((40 + r * 12) * (p.warhead() == 2 ? 1.5 : 1) * share);
        for (int i = 0; i < cubes; i++) {
            Vec3 d = new Vec3(rand.nextGaussian(), rand.nextGaussian() * 0.7 + 0.25, rand.nextGaussian()).normalize();
            Particle cube = mc.particleEngine.createParticle(new DustParticleOptions(i % 3 == 0 ? WHITE : GOLD, 1.6f + rand.nextFloat()), at.x, at.y, at.z, 0, 0, 0);
            if (cube == null) continue;
            double reach = r * (0.6 + 0.45 * rand.nextDouble()), speed = reach * 0.04 / (1 - Math.pow(0.96, Math.max(1, cube.getLifetime())));
            cube.setParticleSpeed(d.x * speed, d.y * speed, d.z * speed);
        }
        // the smoke, rolling up from about the middle of the blast and soon gone; made as the cubes are, so it is seen as far as
        // they are and only the share above thins it (the level's own way drops smoke past 32 blocks and thins it a second time)
        for (int i = 0; i < (8 + r * 2) * share; i++) {
            double ox = (rand.nextDouble() - 0.5) * r, oz = (rand.nextDouble() - 0.5) * r;
            mc.particleEngine.createParticle(ParticleTypes.LARGE_SMOKE, at.x + ox * 0.5, at.y, at.z + oz * 0.5, ox * 0.02, 0.05 + rand.nextDouble() * 0.05, oz * 0.02);
        }
        // the debris: bits of the ground it went off over, thrown up and out
        double ground = groundBelow(level, at, r);
        BlockState under = level.getBlockState(BlockPos.containing(at.x, ground - 0.5, at.z));
        if (!under.isAir()) {
            int bits = (int) ((12 + r * 4) * (p.warhead() == 1 ? 2 : 1) * share);
            for (int i = 0; i < bits; i++) {
                double a = rand.nextDouble() * Math.PI * 2, out = rand.nextDouble() * r * 0.4;
                Particle bit = mc.particleEngine.createParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x + Math.cos(a) * out, ground + 0.1, at.z + Math.sin(a) * out, 0, 0, 0);
                if (bit != null) bit.setParticleSpeed(Math.cos(a) * (0.15 + 0.2 * rand.nextDouble()), 0.35 + rand.nextDouble() * 0.35, Math.sin(a) * (0.15 + 0.2 * rand.nextDouble()));
            }
        }
        if (RINGS.size() >= MOST_RINGS) RINGS.remove(0);
        RINGS.add(new Ring(level, at, ground + 0.03, r, Util.getMillis()));
    }

    /** The player has left the server: no ring outlives the world it was in. */
    public static void forget() {
        RINGS.clear();
    }

    /** The top of the first solid ground under the burst, down to its radius; the burst's own height where there is none that near. */
    private static double groundBelow(ClientLevel level, Vec3 at, float r) {
        BlockPos.MutableBlockPos p = BlockPos.containing(at).mutable();
        for (int i = 0; i <= Math.ceil(r); i++, p.move(Direction.DOWN)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = p.getY() + shape.max(Direction.Axis.Y);
            if (top <= at.y + 0.05) return top;
        }
        return at.y;
    }

    /** Draws the rings, fading, and forgets those that have run out or belong to a world this player has left. */
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || RINGS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            RINGS.clear();
            return;
        }
        long now = Util.getMillis(); // the clock, not the game's, which a lagging server pulls back
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f m = event.getPoseStack().last().pose();
        VertexConsumer v = mc.renderBuffers().bufferSource().getBuffer(GlowType.GLOW);
        RINGS.removeIf(ring -> ring.level() != level || now - ring.start() >= RING_MILLIS || now < ring.start());
        for (Ring ring : RINGS) {
            float alpha = (float) (0.7 * (1 - (now - ring.start()) / (double) RING_MILLIS));
            ring(v, m, ring.at().subtract(camera), ring.ground() - camera.y, ring.radius(), Math.max(0, Math.min(0.7f, alpha)));
        }
        mc.renderBuffers().bufferSource().endBatch(GlowType.GLOW);
    }

    /** A flat gold ring round {@code centre} (from the camera) at height {@code y} (from the camera), drawn from the camera in doubles. */
    private static void ring(VertexConsumer v, Matrix4f m, Vec3 centre, double y, float r, float a) {
        int n = 72;
        double w = 0.12, in = r - w, out = r + w;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
            v.vertex(m, (float) (centre.x + c0 * in), (float) y, (float) (centre.z + s0 * in)).color(1f, 0.82f, 0.23f, a).endVertex();
            v.vertex(m, (float) (centre.x + c0 * out), (float) y, (float) (centre.z + s0 * out)).color(1f, 0.82f, 0.23f, a).endVertex();
            v.vertex(m, (float) (centre.x + c1 * out), (float) y, (float) (centre.z + s1 * out)).color(1f, 0.82f, 0.23f, a).endVertex();
            v.vertex(m, (float) (centre.x + c1 * in), (float) y, (float) (centre.z + s1 * in)).color(1f, 0.82f, 0.23f, a).endVertex();
        }
    }
}
