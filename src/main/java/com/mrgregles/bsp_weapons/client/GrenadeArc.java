package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.item.GrenadeItem;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * The thrower's arc (D468): while the player here winds up a grenade, a faint dotted line in its colour runs from a little in front of
 * them to where the grenade would first meet a block if let go now, with a small ring there. Worked out by the same rules the
 * server throws by ({@link GrenadeThrow#launchVelocity}, {@link GrenadeThrow#predict}), so with no scatter the grenade lands where
 * the ring is. Only the thrower sees it; nothing is sent to anyone.
 */
public final class GrenadeArc {
    /** Blocks between dots, and the first stretch left clear so the line does not start in the thrower's face. */
    private static final double STEP = 0.45, CLEAR = 1.2;

    private GrenadeArc() {
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !player.isUsingItem() || !(player.getUseItem().getItem() instanceof GrenadeItem)) return;
        double wind = GrenadeThrow.wind(player.getTicksUsingItem());
        GrenadeThrow.Path path = GrenadeThrow.predict(mc.level, GrenadeThrow.launchPoint(player), GrenadeThrow.launchVelocity(player, wind), 200, player);
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer v = buffers.getBuffer(GlowType.GLOW);
        boolean plasma = player.getUseItem().getItem() instanceof com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem; // each in its own colour
        dots(v, m, path.points(), plasma ? PlasmaGrenadeRenderer.BLUE : ArcGrenadeRenderer.TEAL);
        if (path.landing() != null) {
            pose.pushPose();
            pose.translate(path.landing().x, path.landing().y, path.landing().z);
            GrenadeRenderer.ring(v, pose.last().pose(), 0.4f, 0.03f, plasma ? PlasmaGrenadeRenderer.BLUE : ArcGrenadeRenderer.RING);
            pose.popPose();
        }
        buffers.endBatch(GlowType.GLOW);
        pose.popPose();
    }

    /** A small dot every {@link #STEP} blocks along the path, after the first {@link #CLEAR}. */
    private static void dots(VertexConsumer v, Matrix4f m, List<Vec3> points, GrenadeRenderer.Tint c) {
        double along = 0, next = CLEAR;
        float h = 0.035f;
        for (int i = 1; i < points.size(); i++) {
            Vec3 a = points.get(i - 1), b = points.get(i);
            double len = a.distanceTo(b);
            while (len > 0 && next <= along + len) {
                Vec3 p = a.lerp(b, (next - along) / len);
                GrenadeRenderer.box(v, m, (float) p.x - h, (float) p.y - h, (float) p.z - h, (float) p.x + h, (float) p.y + h, (float) p.z + h, c.r(), c.g(), c.b(), 0.6f);
                next += STEP;
            }
            along += len;
        }
    }
}
