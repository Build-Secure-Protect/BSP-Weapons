package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * A shape of unit voxels drawn as its outer faces only, in the machines' textures a texel to the voxel, shaded as
 * {@link VoxelPen} shades its boxes. A voxel is a texture (an index into the sprites given at the draw), a colour that
 * tints it and whether it is lit. Built once and kept; nothing of a draw is kept.
 */
final class VoxelMesh {
    /** Builds the voxels: {@code fill} and {@code cut} take both corners inclusive, as the mock-ups' script does. */
    static final class Shape {
        private final Map<Long, Integer> voxels = new HashMap<>();

        private static long key(int x, int y, int z) {
            return ((long) (x + 512) << 40) | ((long) (y + 512) << 20) | (z + 512);
        }

        Shape fill(int x0, int y0, int z0, int x1, int y1, int z1, int texture, int colour, boolean lit) {
            int value = (lit ? 1 << 31 : 0) | (texture << 24) | (colour & 0xFFFFFF);
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) voxels.put(key(x, y, z), value);
            return this;
        }

        Shape cut(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) voxels.remove(key(x, y, z));
            return this;
        }

        /** Takes the twelve edges off a box. */
        Shape bevel(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int i = x0; i <= x1; i++) cut(i, y0, z0, i, y0, z0).cut(i, y1, z0, i, y1, z0).cut(i, y0, z1, i, y0, z1).cut(i, y1, z1, i, y1, z1);
            for (int i = y0; i <= y1; i++) cut(x0, i, z0, x0, i, z0).cut(x1, i, z0, x1, i, z0).cut(x0, i, z1, x0, i, z1).cut(x1, i, z1, x1, i, z1);
            for (int i = z0; i <= z1; i++) cut(x0, y0, i, x0, y0, i).cut(x1, y0, i, x1, y0, i).cut(x0, y1, i, x0, y1, i).cut(x1, y1, i, x1, y1, i);
            return this;
        }

        VoxelMesh mesh() {
            return new VoxelMesh(voxels);
        }
    }

    private static final int[][] SIDES = {{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final float[] SHADE = {1f, 0.5f, 0.8f, 0.8f, 0.6f, 0.6f};
    /** One entry a face: x, y, z of its voxel, its side, its voxel's value. */
    private final int[] faces;

    private VoxelMesh(Map<Long, Integer> voxels) {
        int[] out = new int[voxels.size() * 6 * 5];
        int n = 0;
        for (Map.Entry<Long, Integer> e : voxels.entrySet()) {
            long k = e.getKey();
            int x = (int) (k >> 40) - 512, y = (int) ((k >> 20) & 0xFFFFF) - 512, z = (int) (k & 0xFFFFF) - 512;
            for (int side = 0; side < 6; side++) {
                if (voxels.containsKey(Shape.key(x + SIDES[side][0], y + SIDES[side][1], z + SIDES[side][2]))) continue;
                out[n++] = x;
                out[n++] = y;
                out[n++] = z;
                out[n++] = side;
                out[n++] = e.getValue();
            }
        }
        faces = java.util.Arrays.copyOf(out, n);
    }

    int faceCount() {
        return faces.length / 5;
    }

    /** Draws into a buffer of the block format (position, colour, texture, light, normal), in the stack's present frame. */
    void draw(VertexConsumer out, PoseStack.Pose frame, TextureAtlasSprite[] sprites, int light) {
        Matrix4f pose = frame.pose();
        Matrix3f normal = frame.normal();
        for (int i = 0; i < faces.length; i += 5) {
            int x0 = faces[i], y0 = faces[i + 1], z0 = faces[i + 2], side = faces[i + 3], value = faces[i + 4];
            int x1 = x0 + 1, y1 = y0 + 1, z1 = z0 + 1;
            boolean lit = value < 0;
            TextureAtlasSprite sprite = sprites[Math.min(sprites.length - 1, (value >> 24) & 0x7F)];
            float shade = lit ? 1 : SHADE[side];
            float r = ((value >> 16) & 255) / 255f * shade, g = ((value >> 8) & 255) / 255f * shade, b = (value & 255) / 255f * shade;
            int l = lit ? LightTexture.FULL_BRIGHT : light;
            // a texel to the voxel, taken from the texture by where the voxel is
            int a = Math.floorMod(side < 2 ? x0 : side < 4 ? x0 : z0, 16), c = Math.floorMod(side < 2 ? z0 : y0, 16);
            float u0 = sprite.getU(a), u1 = sprite.getU(a + 1), v0 = sprite.getV(c), v1 = sprite.getV(c + 1);
            float nx = SIDES[side][0], ny = SIDES[side][1], nz = SIDES[side][2];
            switch (side) { // the corners in VoxelPen's order: counter-clockwise from outside
                case 0 -> quad(out, pose, normal, r, g, b, l, u0, u1, v0, v1, nx, ny, nz, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
                case 1 -> quad(out, pose, normal, r, g, b, l, u0, u1, v0, v1, nx, ny, nz, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
                case 2 -> quad(out, pose, normal, r, g, b, l, u0, u1, v0, v1, nx, ny, nz, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
                case 3 -> quad(out, pose, normal, r, g, b, l, u0, u1, v0, v1, nx, ny, nz, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
                case 4 -> quad(out, pose, normal, r, g, b, l, u0, u1, v0, v1, nx, ny, nz, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
                default -> quad(out, pose, normal, r, g, b, l, u0, u1, v0, v1, nx, ny, nz, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
            }
        }
    }

    private static void quad(VertexConsumer out, Matrix4f pose, Matrix3f normal, float r, float g, float b, int l, float u0, float u1, float v0, float v1, float nx, float ny, float nz,
                             float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        out.vertex(pose, ax, ay, az).color(r, g, b, 1).uv(u0, v0).uv2(l).normal(normal, nx, ny, nz).endVertex();
        out.vertex(pose, bx, by, bz).color(r, g, b, 1).uv(u0, v1).uv2(l).normal(normal, nx, ny, nz).endVertex();
        out.vertex(pose, cx, cy, cz).color(r, g, b, 1).uv(u1, v1).uv2(l).normal(normal, nx, ny, nz).endVertex();
        out.vertex(pose, dx, dy, dz).color(r, g, b, 1).uv(u1, v0).uv2(l).normal(normal, nx, ny, nz).endVertex();
    }
}
