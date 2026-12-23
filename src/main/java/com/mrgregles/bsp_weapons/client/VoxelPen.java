package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Draws a machine's moving pieces as boxes of the machines' own textures, in the model's voxels as
 * {@code tools/gen_block_models.py} draws them (z 0 at the machine's front, the model's south face), so they sit beside the
 * baked body and look like it: a texel to the voxel, shaded as the game shades block faces, or full bright when lit. One
 * pen per renderer; {@link #begin} sets it for a draw and nothing is kept across draws.
 */
final class VoxelPen {
    static final int WHITE = 0xFFFFFF;
    /** The machines' textures, looked up at each draw so a resource reload is never behind. */
    TextureAtlasSprite gunmetal, gold, dark, teal, metal, glow, paper, paperEdge, paperRule, ink;
    /** The light the unlit boxes are drawn in. */
    int light;
    private VertexConsumer out;
    private MultiBufferSource buffers;
    private float alpha = 1;
    /** Whether the buffer written is the entity sheet, which takes an overlay coordinate. */
    private boolean entitySheet;
    private Matrix4f pose;
    private Matrix3f normal;
    private boolean turned;
    private float front;

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(new ResourceLocation(BspWeapons.MODID, "item/" + name));
    }

    /** Starts a draw in the stack's present frame, sixteen voxels to its unit; {@code turned} says the machine faces east or west. */
    void begin(MultiBufferSource buffers, PoseStack stack, int light, boolean turned) {
        this.buffers = buffers;
        out = buffers.getBuffer(RenderType.solid());
        alpha = 1;
        entitySheet = false;
        gunmetal = sprite("part_gunmetal");
        gold = sprite("part_gold");
        dark = sprite("part_dark");
        teal = sprite("part_teal");
        metal = sprite("part_metal");
        glow = sprite("part_glow");
        paper = sprite("part_paper");
        paperEdge = sprite("part_paper_edge");
        paperRule = sprite("part_paper_rule");
        ink = sprite("part_ink");
        this.light = light;
        this.turned = turned;
        frame(stack, 16);
    }

    /** Moves the pen into the stack's present frame, where the voxels' z 0 lies at the frame's z {@code front}. */
    void frame(PoseStack stack, float front) {
        pose = stack.last().pose();
        normal = stack.last().normal();
        this.front = front;
    }

    /** A box from (x0, y0, pz0) to (x1, y1, pz1), the upper corner exclusive. One longer than a texture is drawn in lengths of sixteen, so no texel is stretched. */
    void box(float x0, float y0, float pz0, float x1, float y1, float pz1, TextureAtlasSprite sprite, int colour, boolean lit) {
        if (x1 - x0 > 16) {
            box(x0, y0, pz0, x0 + 16, y1, pz1, sprite, colour, lit);
            box(x0 + 16, y0, pz0, x1, y1, pz1, sprite, colour, lit);
            return;
        }
        float z0 = front - pz1, z1 = front - pz0;
        float w = x1 - x0, h = Math.min(16, y1 - y0), d = Math.min(16, z1 - z0);
        float side = lit ? 1 : turned ? 0.8f : 0.6f, face = lit ? 1 : turned ? 0.6f : 0.8f;
        int l = lit ? LightTexture.FULL_BRIGHT : light;
        quad(sprite, colour, 1, l, w, d, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(sprite, colour, lit ? 1 : 0.5f, l, w, d, 0, -1, 0, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        quad(sprite, colour, face, l, w, h, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(sprite, colour, face, l, w, h, 0, 0, 1, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
        quad(sprite, colour, side, l, d, h, -1, 0, 0, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
        quad(sprite, colour, side, l, d, h, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    /**
     * A see-through box of the glow texture tinted {@code colour}, full bright, {@code alpha} opaque: a glow about something
     * (the filled book, R5). Drawn on the translucent block sheet, as the hologram is, which every graphics setting keeps.
     */
    void haze(float x0, float y0, float pz0, float x1, float y1, float pz1, int colour, float alpha) {
        VertexConsumer solid = out;
        try {
            out = buffers.getBuffer(net.minecraft.client.renderer.Sheets.translucentCullBlockSheet());
            entitySheet = true;
            this.alpha = Math.max(0, Math.min(1, alpha));
            box(x0, y0, pz0, x1, y1, pz1, glow, colour, true);
        } finally {
            this.alpha = 1;
            entitySheet = false;
            out = solid;
        }
    }

    /** One face, corners counter-clockwise from outside; the first edge (a to b) runs along the {@code vs} extent, the second along {@code us}. */
    private void quad(TextureAtlasSprite sprite, int colour, float shade, int l, float us, float vs, float nx, float ny, float nz,
                      float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        float r = ((colour >> 16) & 255) / 255f * shade, g = ((colour >> 8) & 255) / 255f * shade, b = (colour & 255) / 255f * shade;
        float u0 = sprite.getU(0), u1 = sprite.getU(us), v0 = sprite.getV(0), v1 = sprite.getV(vs);
        corner(ax, ay, az, r, g, b, u0, v0, l, nx, ny, nz);
        corner(bx, by, bz, r, g, b, u0, v1, l, nx, ny, nz);
        corner(cx, cy, cz, r, g, b, u1, v1, l, nx, ny, nz);
        corner(dx, dy, dz, r, g, b, u1, v0, l, nx, ny, nz);
    }

    private void corner(float x, float y, float z, float r, float g, float b, float u, float v, int l, float nx, float ny, float nz) {
        VertexConsumer c = out.vertex(pose, x, y, z).color(r, g, b, alpha).uv(u, v);
        if (entitySheet) c = c.overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        c.uv2(l).normal(normal, nx, ny, nz).endVertex();
    }
}
