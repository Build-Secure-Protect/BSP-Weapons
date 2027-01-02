package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.turret.SiegeBeam;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** A Siege turret's held beam as it is seen: a white core in its cells' colour from each mouth to what it meets, a glow there, and what flies off it. */
final class SiegeBeamLight {
    private static final double CORE = 0.055, HALO = 0.2;
    /** What flies off is shown only this near, squared. */
    private static final double NEAR = 64 * 64;
    /** The turrets whose beams burn, each with the tick its sparks last flew in. */
    private static final Map<TurretBaseBlockEntity, Long> LIT = new WeakHashMap<>();

    private SiegeBeamLight() {
    }

    /** The server has told how this turret stands. */
    static void told(TurretBaseBlockEntity be) {
        if (be.gun().burning()) LIT.putIfAbsent(be, -1L);
    }

    /** Beams are drawn by themselves, not with their turrets: one is seen with its turret out of view, and the game skips that. */
    static void stage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || LIT.isEmpty() || Shaders.shadows()) return;
        Minecraft mc = Minecraft.getInstance();
        LIT.keySet().removeIf(be -> be.isRemoved() || be.getLevel() != mc.level || !be.gun().burning());
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (TurretBaseBlockEntity be : List.copyOf(LIT.keySet())) {
            TurretBaseRenderer.Shown shown = be.turret().isEmpty() ? null : TurretBaseRenderer.Shown.of(be.turret());
            TurretSpec spec = shown == null ? null : shown.spec();
            if (spec == null || shown.sheet() == null || be.health().left() <= 0 || be.stopped() || !TurretLook.beams(spec)) continue;
            Vec3 corner = Vec3.atLowerCornerOf(be.getBlockPos()), eye = e.getCamera().getPosition();
            PoseStack stack = e.getPoseStack();
            stack.pushPose();
            stack.translate(corner.x - eye.x, corner.y - eye.y, corner.z - eye.z);
            draw(be, stack, buffers, spec, shown.sheet(), be.gun().shown(), shown.glow(), GunnerClient.manning(be.getBlockPos()));
            stack.popPose();
        }
        buffers.endBatch(GlowType.GLOW);
    }

    /** {@code stack} stands at the corner of the turret's main space. */
    private static void draw(TurretBaseBlockEntity be, PoseStack stack, MultiBufferSource buffers, TurretSpec spec, TurretSheet sheet, TurretAim.Pose pose, int glow, boolean mine) {
        Minecraft mc = Minecraft.getInstance();
        Level level = be.getLevel();
        if (level == null) return;
        List<SiegeBeam.Ray> rays = SiegeBeam.rays(level, be, spec, sheet.get(Stat.RANGE), pose, mine ? mc.player : null, be.gun().beamed() == 0 ? e -> false : e -> e.getId() + 1 != be.gun().beamed());
        Vec3 corner = Vec3.atLowerCornerOf(be.getBlockPos()), eye = mc.gameRenderer.getMainCamera().getPosition();
        Matrix4f at = new Matrix4f(stack.last().pose());
        double t = System.nanoTime() / 1e9 % 3600, wide = 1 + 0.12 * Math.sin(t * 47) + 0.08 * Math.sin(t * 31);
        float r = (glow >> 16 & 255) / 255f, g = (glow >> 8 & 255) / 255f, b = (glow & 255) / 255f, strong = mine ? 0.45f : 0.75f;
        java.util.function.Consumer<VertexConsumer> light = to -> {
            for (SiegeBeam.Ray ray : rays) {
                if (ray.end().subtract(ray.mouth()).dot(ray.way()) <= 0) continue; // its mouth is in a wall
                strip(to, at, corner, eye, ray, HALO * wide, r, g, b, strong);
                strip(to, at, corner, eye, ray, CORE * wide, 1, 1, 1, 0.95f);
                if (ray.wall() != null || ray.who() != null) star(to, at, corner, eye, ray.end().subtract(ray.way().scale(0.05)), (mine ? 0.45 : 0.7) * wide, r, g, b);
            }
        };
        LateLight.draw(buffers, GlowType.GLOW, light);
        long now = level.getGameTime();
        Long last = LIT.put(be, now);
        if (last != null && last == now || mc.isPaused()) return;
        if (now % 10 == 0) TurretNoise.burns(be, spec);
        for (SiegeBeam.Ray ray : rays) if (ray.end().distanceToSqr(eye) <= NEAR) sparks(level, ray);
    }

    /** Two quads side by side that face the camera, bright along the middle and gone at the edges. */
    private static void strip(VertexConsumer to, Matrix4f at, Vec3 corner, Vec3 eye, SiegeBeam.Ray ray, double wide, float r, float g, float b, float a) {
        Vec3 from = ray.mouth(), end = ray.end(), side0 = ray.way().cross(eye.subtract(from)), side1 = ray.way().cross(eye.subtract(end));
        if (side0.lengthSqr() < 1e-8 || side1.lengthSqr() < 1e-8) return;
        side0 = side0.normalize().scale(wide);
        side1 = side1.normalize().scale(wide);
        if (side0.dot(side1) < 0) side1 = side1.scale(-1);
        for (int s = -1; s <= 1; s += 2) {
            put(to, at, from.subtract(corner), r, g, b, a);
            put(to, at, from.add(side0.scale(s)).subtract(corner), r, g, b, 0);
            put(to, at, end.add(side1.scale(s)).subtract(corner), r, g, b, 0);
            put(to, at, end.subtract(corner), r, g, b, a);
        }
    }

    private static void star(VertexConsumer to, Matrix4f at, Vec3 corner, Vec3 eye, Vec3 mid, double size, float r, float g, float b) {
        Vec3 look = eye.subtract(mid).normalize(), x = Math.abs(look.y) > 0.99 ? new Vec3(1, 0, 0) : look.cross(new Vec3(0, 1, 0)).normalize(), y = look.cross(x);
        for (int i = 0; i < 8; i++) {
            double p = i * Math.PI / 4, q = (i + 0.5) * Math.PI / 4, n = (i + 1) * Math.PI / 4;
            put(to, at, mid.subtract(corner), 1, 1, 1, 0.9f);
            for (double[] e : new double[][]{{p, 1}, {q, 0.8}, {n, 1}}) put(to, at, mid.add(x.scale(Math.cos(e[0]) * size * e[1])).add(y.scale(Math.sin(e[0]) * size * e[1])).subtract(corner), r, g, b, 0);
        }
    }

    private static void put(VertexConsumer to, Matrix4f at, Vec3 p, float r, float g, float b, float a) {
        to.vertex(at, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();
    }

    private static void sparks(Level level, SiegeBeam.Ray ray) {
        if (ray.wall() == null && ray.who() == null) return;
        Vec3 at = ray.end().subtract(ray.way().scale(0.1));
        var rand = level.random;
        if (ray.wall() != null) {
            BlockState state = level.getBlockState(ray.wall().getBlockPos());
            if (!state.isAir()) for (int i = 0; i < 2; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, at.x, at.y, at.z, -ray.way().x * 0.2 + spread(rand), 0.1 + spread(rand), -ray.way().z * 0.2 + spread(rand));
        }
        level.addParticle(ParticleTypes.ELECTRIC_SPARK, true, at.x, at.y, at.z, -ray.way().x + spread(rand) * 4, spread(rand) * 4, -ray.way().z + spread(rand) * 4);
    }

    private static double spread(net.minecraft.util.RandomSource rand) {
        return (rand.nextDouble() - 0.5) * 0.3;
    }
}
