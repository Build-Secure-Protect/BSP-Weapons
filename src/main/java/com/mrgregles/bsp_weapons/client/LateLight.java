package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.compat.Shaders;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * Light that fades, drawn with an entity or a block. A shader pack draws whatever comes with those solid, and what is faint as
 * black: with a pack on, such light waits until the world is drawn and is then drawn as the game draws a spider's eyes.
 */
final class LateLight {
    private static final RenderType EYES = RenderType.eyes(new ResourceLocation("textures/misc/white.png"));
    private static final List<Consumer<VertexConsumer>> WAITING = new ArrayList<>();
    /** Whether the world is being drawn: a screen's own picture has no end of the world to wait for. */
    private static boolean world;

    private LateLight() {
    }

    static void stage(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            world = true;
            WAITING.clear();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            world = false;
            if (WAITING.isEmpty()) return;
            MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            Eyes eyes = new Eyes(buffers.getBuffer(EYES));
            WAITING.forEach(draw -> draw.accept(eyes));
            WAITING.clear();
            buffers.endBatch(EYES);
        }
    }

    /** Whether light drawn at this moment has to wait. */
    static boolean waits() {
        return world && Shaders.inUse();
    }

    /** Draws quads of a place and a colour: as {@code plain} at once, or late with a shader pack. {@code draw} must hold its own copy of where it stands. */
    static void draw(MultiBufferSource buffers, RenderType plain, Consumer<VertexConsumer> draw) {
        if (Shaders.shadows()) return; // light throws no shadow
        if (waits()) WAITING.add(draw);
        else draw.accept(buffers.getBuffer(plain));
    }

    /** Takes quads of a place and a colour and gives them on as the eyes' type wants them, seen from both sides. They fade in their strength, which some packs go by, and by half in their colour, for those that do not. */
    private static final class Eyes implements VertexConsumer {
        private final VertexConsumer to;
        private final float[][] quad = new float[4][7];
        private int at;

        Eyes(VertexConsumer to) {
            this.to = to;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            quad[at][0] = (float) x;
            quad[at][1] = (float) y;
            quad[at][2] = (float) z;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            quad[at][3] = r / 255f;
            quad[at][4] = g / 255f;
            quad[at][5] = b / 255f;
            quad[at][6] = a / 255f;
            return this;
        }

        @Override
        public void endVertex() {
            if (++at < 4) return;
            at = 0;
            float most = 1e-3f;
            for (float[] c : quad) most = Math.max(most, c[6]);
            for (int i : new int[]{0, 1, 2, 3, 3, 2, 1, 0}) {
                float[] c = quad[i];
                float left = 0.5f + 0.5f * c[6] / most;
                to.vertex(c[0], c[1], c[2]).color(c[3] * left, c[4] * left, c[5] * left, c[6]).uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
            }
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }
}
