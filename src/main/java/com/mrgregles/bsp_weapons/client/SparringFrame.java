package com.mrgregles.bsp_weapons.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * The Test Dummy's shape (D293, D298), in the voxels of the refined mock-up ({@code tools/preview/dummy_target_refined.html}):
 * a base plate with a lit ring and a sprung post that stay still, and the body above it, which rocks. The front is +z;
 * the body stands on y 10. Armour is plates in the armour's own colour: a helmet shell, a chestplate with shoulder
 * plates, leggings as a hip guard, boots standing on the base either side of the post.
 */
final class SparringFrame {
    /** Indices into {@link #sprites}. */
    static final int GUNMETAL = 0, GOLD = 1, DARK = 2, GLOW = 3, METAL = 4;
    static final int WHITE = 0xFFFFFF, TEAL = 0x19D3B0, LIT = 0x7CFFE6, RED = 0xFF6B5C;
    /** Voxels from the feet to the top of the head, the height the entity's 1.8 blocks are drawn to. */
    static final float HEIGHT = 30;
    /** Where the body turns on the post. */
    static final float PIVOT = 10;

    record Pair(VoxelMesh base, VoxelMesh body) {
    }

    private static final Map<Long, Pair> BUILT = new HashMap<>();
    private static final Map<Item, Integer> COLOURS = new HashMap<>();

    private SparringFrame() {
    }

    static TextureAtlasSprite[] sprites(VoxelPen pen) {
        return new TextureAtlasSprite[]{pen.gunmetal, pen.gold, pen.dark, pen.glow, pen.metal};
    }

    /** The frame wearing armour of these colours (-1 for a slot with none), head first; built once for each set of colours. */
    static Pair of(int head, int chest, int legs, int feet) {
        long key = (colourKey(head) << 48) ^ (colourKey(chest) << 32) ^ (colourKey(legs) << 16) ^ colourKey(feet) ^ ((long) head * 31 + chest * 17L + legs * 7L + feet);
        Pair pair = BUILT.get(key);
        if (pair == null) {
            if (BUILT.size() > 64) BUILT.clear();
            BUILT.put(key, pair = new Pair(base(feet).mesh(), body(head, chest, legs).mesh()));
        }
        return pair;
    }

    private static long colourKey(int colour) {
        return colour < 0 ? 0xFFFF : ((colour >> 19) & 31) << 10 | ((colour >> 11) & 31) << 5 | ((colour >> 3) & 31);
    }

    private static int darker(int colour) {
        return ((int) (((colour >> 16) & 255) * 0.62f) << 16) | ((int) (((colour >> 8) & 255) * 0.62f) << 8) | (int) ((colour & 255) * 0.62f);
    }

    /** The colour armour is drawn in: the average of its item picture's pixels, worked out once an item. */
    static int colourOf(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        Integer known = COLOURS.get(stack.getItem());
        if (known != null) return known;
        int colour = 0xB0B4BA;
        try {
            TextureAtlasSprite sprite = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0).getParticleIcon();
            long r = 0, g = 0, b = 0, n = 0;
            int w = sprite.contents().width(), h = sprite.contents().height();
            for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) {
                int abgr = sprite.getPixelRGBA(0, x, y);
                if ((abgr >>> 24) < 128) continue;
                r += abgr & 255;
                g += (abgr >> 8) & 255;
                b += (abgr >> 16) & 255;
                n++;
            }
            if (n > 0) colour = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        } catch (RuntimeException e) {
            // a picture that cannot be read: the plain grey above
        }
        if (COLOURS.size() > 512) COLOURS.clear();
        COLOURS.put(stack.getItem(), colour);
        return colour;
    }

    private static VoxelMesh.Shape base(int boots) {
        VoxelMesh.Shape v = new VoxelMesh.Shape();
        v.fill(-6, 0, -6, 5, 1, 5, GUNMETAL, WHITE, false).bevel(-6, 0, -6, 5, 1, 5);
        v.fill(-5, 2, -5, 4, 2, 4, DARK, WHITE, false).fill(-4, 2, -4, 3, 2, 3, GLOW, TEAL, true).fill(-3, 2, -3, 2, 2, 2, DARK, WHITE, false);
        for (int[] p : new int[][]{{-5, -5}, {4, -5}, {-5, 4}, {4, 4}}) v.fill(p[0], 2, p[1], p[0], 2, p[1], GOLD, WHITE, false);
        for (int y = 3; y <= 9; y++) {
            if (y % 2 == 1) v.fill(-2, y, -2, 1, y, 1, GOLD, WHITE, false);
            v.fill(-1, y, -1, 0, y, 0, DARK, WHITE, false);
        }
        v.fill(-1, 2, -5, 0, 3, -4, DARK, WHITE, false).fill(-1, 4, -4, 0, 4, -3, METAL, RED, false); // the cable at the back
        if (boots >= 0) {
            int trim = darker(boots);
            for (int x : new int[]{-5, 2})
                v.fill(x, 3, -2, x + 2, 6, 1, METAL, boots, false).fill(x, 3, 2, x + 2, 4, 3, METAL, boots, false).fill(x, 6, -2, x + 2, 6, 1, METAL, trim, false).fill(x, 3, -2, x + 2, 3, 3, METAL, trim, false);
        }
        return v;
    }

    private static VoxelMesh.Shape body(int helmet, int chestplate, int leggings) {
        VoxelMesh.Shape v = new VoxelMesh.Shape();
        if (helmet >= 0) {
            int trim = darker(helmet);
            v.fill(-4, 27, -4, 3, 30, 3, METAL, helmet, false).fill(-4, 27, -4, 3, 27, 3, METAL, trim, false).cut(-2, 27, 3, 1, 28, 3).fill(-1, 31, -3, 0, 31, 2, METAL, trim, false);
        }
        if (chestplate >= 0) {
            int trim = darker(chestplate);
            v.fill(-5, 14, -3, 4, 22, 2, METAL, chestplate, false).fill(-5, 14, -3, 4, 14, 2, METAL, trim, false).cut(-1, 18, 2, 0, 19, 2);
            v.fill(-8, 21, -3, -5, 23, 2, METAL, chestplate, false).fill(4, 21, -3, 7, 23, 2, METAL, chestplate, false).fill(-8, 23, -3, -5, 23, 2, METAL, trim, false).fill(4, 23, -3, 7, 23, 2, METAL, trim, false);
        }
        if (leggings >= 0) {
            int trim = darker(leggings);
            v.fill(-5, 9, -3, 4, 12, 2, METAL, leggings, false).cut(-2, 9, -3, 1, 9, 2).fill(-5, 9, -3, -3, 9, 2, METAL, trim, false).fill(2, 9, -3, 4, 9, 2, METAL, trim, false).fill(-5, 12, -3, 4, 12, 2, METAL, trim, false);
        }
        v.fill(-4, 10, -2, 3, 12, 1, GUNMETAL, WHITE, false).fill(-4, 10, -2, 3, 10, 1, DARK, WHITE, false);
        v.fill(-4, 13, -2, 3, 22, 1, GUNMETAL, WHITE, false).cut(-4, 13, -2, -4, 13, 1).cut(3, 13, -2, 3, 13, 1);
        v.fill(-3, 15, 1, 2, 15, 1, DARK, WHITE, false).fill(-2, 17, 1, 1, 20, 1, GOLD, WHITE, false).fill(-1, 18, 1, 0, 19, 1, GLOW, LIT, true);
        v.fill(-4, 16, -1, -4, 16, 0, DARK, WHITE, false).fill(3, 16, -1, 3, 16, 0, DARK, WHITE, false).fill(-4, 19, -1, -4, 19, 0, DARK, WHITE, false).fill(3, 19, -1, 3, 19, 0, DARK, WHITE, false);
        v.fill(-6, 21, -2, 5, 22, 1, GUNMETAL, WHITE, false).fill(-6, 22, -2, -6, 22, 1, GOLD, WHITE, false).fill(5, 22, -2, 5, 22, 1, GOLD, WHITE, false);
        v.fill(-6, 13, -1, -5, 20, 0, DARK, WHITE, false).fill(4, 13, -1, 5, 20, 0, DARK, WHITE, false).fill(-6, 12, -1, -5, 12, 0, GOLD, WHITE, false).fill(4, 12, -1, 5, 12, 0, GOLD, WHITE, false);
        v.fill(-1, 23, -1, 0, 23, 0, DARK, WHITE, false);
        v.fill(-3, 24, -3, 2, 29, 2, GUNMETAL, WHITE, false);
        for (int[] p : new int[][]{{-3, -3}, {2, -3}, {-3, 2}, {2, 2}}) v.cut(p[0], 29, p[1], p[0], 29, p[1]);
        v.fill(-2, 26, 2, 1, 27, 2, DARK, WHITE, false).fill(-2, 27, 2, 1, 27, 2, GLOW, LIT, true);
        v.fill(-2, 14, -2, 1, 21, -2, DARK, WHITE, false).fill(-1, 14, -2, 0, 21, -2, GOLD, WHITE, false); // the spine, and vents across it
        for (int y : new int[]{15, 17, 19}) v.fill(-3, y, -2, 2, y, -2, DARK, WHITE, false);
        for (int[] p : new int[][]{{-4, 21}, {3, 21}, {-4, 14}, {3, 14}}) v.fill(p[0], p[1], 1, p[0], p[1], 1, GOLD, WHITE, false);
        if (helmet < 0) v.fill(2, 30, -1, 2, 32, -1, GOLD, WHITE, false).fill(2, 33, -1, 2, 33, -1, GLOW, LIT, true);
        return v;
    }
}
