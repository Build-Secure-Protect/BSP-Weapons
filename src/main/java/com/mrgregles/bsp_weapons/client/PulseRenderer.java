package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.joml.Matrix4f;

/**
 * An EMP's ball in flight (D403): a white-teal core inside a turning shell drawn as the twelve edges of a cube, full
 * bright like the lance. The arcs that jump off it and its burst are particles from the entity's own client tick.
 */
public class PulseRenderer extends LaserBoltRenderer {
    public PulseRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(LaserBoltEntity ball, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = (ball.tickCount + partial) / 20f;
        VertexConsumer v = buffers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(0, 0.2, 0);
        Matrix4f m = pose.last().pose();
        box(v, m, -0.16f, -0.16f, -0.16f, 0.16f, 0.16f, 0.16f, 0.85f, 1f, 0.97f, 0.95f);   // the core
        pose.mulPose(Axis.YP.rotation(t * 7f));
        pose.mulPose(Axis.XP.rotation(t * 5f));
        m = pose.last().pose();
        float r = 0.1f, g = 0.83f, b = 0.69f, h = 0.3f, w = 0.03f;
        for (int a = -1; a <= 1; a += 2) for (int c = -1; c <= 1; c += 2) {                      // the shell: a cube's edges
            box(v, m, -h, a * h - w, c * h - w, h, a * h + w, c * h + w, r, g, b, 0.8f);
            box(v, m, a * h - w, -h, c * h - w, a * h + w, h, c * h + w, r, g, b, 0.8f);
            box(v, m, a * h - w, c * h - w, -h, a * h + w, c * h + w, h, r, g, b, 0.8f);
        }
        pose.popPose();
    }
}
