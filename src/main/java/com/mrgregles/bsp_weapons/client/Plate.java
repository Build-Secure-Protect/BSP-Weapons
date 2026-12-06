package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

import java.util.Locale;

/**
 * The hologram plate over a Test Dummy or a Range Target: what both renderers share. A plate is drawn in a name tag's
 * frame (x to the viewer's right, y downwards, in the game font's pixels from its top left), a dark panel with a teal
 * edge, then pictures, then text a little nearer the viewer.
 */
final class Plate {
    /** A plate's width in font pixels; six are kept clear at each side. */
    static final float WIDTH = 112;
    static final int TEXT = 0xFFE6EBF2, MUTED = 0xFF9AA3B5, TEAL = 0xFF19D3B0, GOLD = 0xFFFFD23A, RED = 0xFFFF6B5C, PANEL = 0xCC081C20;

    private Plate() {
    }

    static String figure(float amount) {
        return amount >= 100 ? String.format(Locale.ROOT, "%.0f", amount) : String.format(Locale.ROOT, "%.1f", amount);
    }

    static String say(String key, Object... args) {
        return Component.translatable("plate." + BspWeapons.MODID + "." + key, args).getString();
    }

    /** The panel, its edge, its corners and the rule under the name. */
    static void panel(PoseStack pose, MultiBufferSource buffers, float height) {
        Matrix4f m = pose.last().pose();
        VertexConsumer back = buffers.getBuffer(RenderType.textBackground());
        rect(back, m, 0, 0, WIDTH, height, 0, PANEL);
        for (float[] r : new float[][]{{0, 0, WIDTH, 1}, {0, height - 1, WIDTH, height}, {0, 0, 1, height}, {WIDTH - 1, 0, WIDTH, height},
                {0, 0, 4, 4}, {WIDTH - 4, 0, WIDTH, 4}, {0, height - 4, 4, height}, {WIDTH - 4, height - 4, WIDTH, height}, {4, 13, WIDTH - 4, 14}})
            rect(back, m, r[0], r[1], r[2], r[3], -0.3f, TEAL);
    }

    /** A flat rectangle in the plate's frame, corners in the order the font draws a glyph's. */
    static void rect(VertexConsumer out, Matrix4f m, float x0, float y0, float x1, float y1, float z, int argb) {
        out.vertex(m, x0, y0, z).color(argb).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x0, y1, z).color(argb).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x1, y1, z).color(argb).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x1, y0, z).color(argb).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }

    /** A nine-pixel picture from the game's icons, as the font draws a glyph. */
    static void icon(VertexConsumer out, Matrix4f m, float x, float y, float z, int u, int v) {
        float u0 = u / 256f, u1 = (u + 9) / 256f, v0 = v / 256f, v1 = (v + 9) / 256f;
        out.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u0, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x, y + 9, z).color(255, 255, 255, 255).uv(u0, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x + 9, y + 9, z).color(255, 255, 255, 255).uv(u1, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        out.vertex(m, x + 9, y, z).color(255, 255, 255, 255).uv(u1, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }

    static void text(Font font, String s, float x, float y, float size, int colour, PoseStack pose, MultiBufferSource buffers) {
        if (s.isEmpty()) return;
        pose.pushPose();
        pose.translate(x, y, -0.6f); // a little towards whoever looks, off the panel
        pose.scale(size, size, 1);
        font.drawInBatch(s, 0, 0, colour, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
