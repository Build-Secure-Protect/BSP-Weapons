package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * A thrown grenade (D469, D473 to D475, D683 to D687): its voxel model scaled to its true size, tumbling end over end while it
 * flies and bounces and standing upright on its foot once it lies still. Seen from within sixteen blocks (D456) its lights blink,
 * two blinks a second rising to eight, and once it has landed a faint ring on the ground shows how far its burst will reach; from
 * further off it is drawn dark and without the ring.
 */
public abstract class GrenadeRenderer<T extends ThrownGrenade> extends EntityRenderer<T> {
    /** The model's sixteen units scaled to the grenade's true size: a voxel at the family's scale, where a player is 118 of them. */
    public static final float SCALE = 0.244f;

    /** A colour of light, for the ring, the glow and the thrower's arc. */
    public record Tint(float r, float g, float b) {
    }

    private final float half;
    private final Tint ring;

    /** {@code voxels} is the model's height: the grenade turns about its middle and stands on its foot. */
    protected GrenadeRenderer(EntityRendererProvider.Context context, int voxels, Tint ring) {
        super(context);
        this.shadowRadius = 0.1f;
        this.half = voxels / 32f;
        this.ring = ring;
    }

    /** The grenade itself, in its model's own block of space; {@code near} when its warning is seen from here. */
    protected abstract void draw(T grenade, double seconds, boolean near, PoseStack pose, MultiBufferSource buffers, int light);

    @Override
    public void render(T g, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        double seconds = g.seconds(partial);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean near = eye.distanceToSqr(g.getX(), g.getY(), g.getZ()) <= ThrownGrenade.WARNING_RANGE * ThrownGrenade.WARNING_RANGE;
        pose.pushPose();
        pose.translate(0, SCALE * half, 0);
        if (!g.isNoGravity()) { // in flight or bouncing: end over end, about the axis across its path
            Vec3 v = g.getDeltaMovement();
            if (v.horizontalDistanceSqr() > 1e-6) pose.mulPose(Axis.YP.rotation((float) Math.atan2(v.x, v.z)));
            pose.mulPose(Axis.XP.rotation((float) (seconds * 12)));
        }
        pose.scale(SCALE, SCALE, SCALE);
        pose.translate(-0.5, -0.5, -0.5);
        draw(g, seconds, near, pose, buffers, light);
        pose.popPose();
        if (near && g.landed()) { // on the ground under it, whether it lies there or is between bounces
            double y = Mth.lerp(partial, g.yOld, g.getY()), ground = groundBelow(g, y);
            if (!Double.isNaN(ground)) {
                Matrix4f m = new Matrix4f(pose.last().pose());
                float r = (float) g.reach(), at = (float) (ground - y + 0.03);
                LateLight.draw(buffers, GlowType.GLOW, v -> ring(v, m, r, at, ring));
            }
        }
        super.render(g, yaw, partial, pose, buffers, light);
    }

    /** The top of the first solid block at or under the grenade, up to four blocks down; NaN when there is none that near. */
    private static double groundBelow(ThrownGrenade g, double y) {
        var level = g.level();
        net.minecraft.core.BlockPos.MutableBlockPos p = net.minecraft.core.BlockPos.containing(g.getX(), y + 0.02, g.getZ()).mutable();
        for (int i = 0; i < 5; i++, p.move(net.minecraft.core.Direction.DOWN)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top <= y + 0.05) return top;
        }
        return Double.NaN;
    }

    /** A faint flat ring of this radius (the glow type draws both sides). */
    static void ring(VertexConsumer v, Matrix4f m, float r, float y, Tint c) {
        int n = 64;
        float w = 0.06f, a = 0.35f, in = r - w, out = r + w;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            float x0 = (float) Math.cos(a0), z0 = (float) Math.sin(a0), x1 = (float) Math.cos(a1), z1 = (float) Math.sin(a1);
            v.vertex(m, x0 * in, y, z0 * in).color(c.r(), c.g(), c.b(), a).endVertex();
            v.vertex(m, x0 * out, y, z0 * out).color(c.r(), c.g(), c.b(), a).endVertex();
            v.vertex(m, x1 * out, y, z1 * out).color(c.r(), c.g(), c.b(), a).endVertex();
            v.vertex(m, x1 * in, y, z1 * in).color(c.r(), c.g(), c.b(), a).endVertex();
        }
    }

    /** A box of six faces in one colour, for a glow. */
    static void box(VertexConsumer v, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b, float a) {
        float[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] faces = {{0, 3, 2, 1}, {4, 5, 6, 7}, {0, 4, 7, 3}, {1, 2, 6, 5}, {3, 7, 6, 2}, {0, 1, 5, 4}};
        for (int[] f : faces) for (int i : f) v.vertex(m, c[i][0], c[i][1], c[i][2]).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(T g) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
