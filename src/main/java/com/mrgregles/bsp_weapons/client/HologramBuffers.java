package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;

/**
 * Buffers that turn whatever is drawn through them into a hologram: every vertex goes to the translucent sheet of the
 * block atlas in one colour, as bright as the vertex's own colour was, at one alpha and full light. An item's model drawn
 * through these keeps its shape and its light and dark, and loses its colours.
 */
final class HologramBuffers implements MultiBufferSource {
    private final MultiBufferSource buffers;
    private final int red, green, blue, alpha;

    HologramBuffers(MultiBufferSource buffers, int colour, float alpha) {
        this.buffers = buffers;
        this.red = (colour >> 16) & 255;
        this.green = (colour >> 8) & 255;
        this.blue = colour & 255;
        this.alpha = Math.round(alpha * 255);
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return new Tinted(buffers.getBuffer(Sheets.translucentCullBlockSheet()));
    }

    private final class Tinted implements VertexConsumer {
        private final VertexConsumer out;

        Tinted(VertexConsumer out) {
            this.out = out;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        /** The vertex's own brightness (half its weight, so dark parts still show) on the hologram's colour. */
        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            float bright = 0.5f + 0.5f * (r + g + b) / 765f;
            out.color((int) (red * bright), (int) (green * bright), (int) (blue * bright), alpha);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(LightTexture.FULL_BRIGHT & 0xFFFF, LightTexture.FULL_BRIGHT >> 16 & 0xFFFF);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            out.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            out.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor(r, g, b, a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }
}
