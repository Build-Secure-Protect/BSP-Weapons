package com.mrgregles.bsp_weapons.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The turrets' and the Turret Assembler's moving shapes: read once from turret_shapes.json (tools/gen_turret_models.js), each
 * face's corners, direction and texels worked out then and kept, so a draw only moves them. Shaded as the game shades a block's
 * faces, by which way each points in the machine's own space.
 */
final class TurretShapes {
    /** A face: 12 for its corners, 3 for its direction, 8 for its texels, 1 for its size. */
    private static final int STRIDE = 24, SIZE = 23;
    /** How far past edge-on, in blocks, a face may look away from the camera and still be drawn: the view bobs a little. */
    private static final float ASIDE = 0.15f;
    private static final Map<String, float[]> FACES = new HashMap<>();
    private static final Map<String, byte[]> TEXTURES = new HashMap<>();
    private static final Map<String, float[]> HELD = new HashMap<>();
    private static final Map<String, Matrix4f> PLACES = new HashMap<>();
    private static String[] names = {};
    private static int metal = -1, cell = -1, eye = -1, muzzle = -1;
    /** The orange of a turret's eyes. */
    static final int EYE = 0xFFB070;

    static {
        try (InputStream in = TurretShapes.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/turret_shapes.json")) {
            if (in == null) throw new IllegalStateException("turret_shapes.json is not in the mod");
            read(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (java.io.IOException e) {
            throw new IllegalStateException("turret_shapes.json cannot be read", e);
        }
    }

    private TurretShapes() {
    }

    private static void read(JsonObject all) {
        JsonArray textures = all.getAsJsonArray("textures");
        names = new String[textures.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = textures.get(i).getAsString();
            if (names[i].equals("part_metal")) metal = i;
            if (names[i].equals("part_glow")) cell = i;
            if (names[i].equals("part_ember")) eye = i;
        }
        muzzle = all.get("heat").getAsInt();
        float scale = all.get("scale").getAsFloat();
        for (Map.Entry<String, JsonElement> e : all.getAsJsonObject("held").entrySet()) {
            JsonArray size = e.getValue().getAsJsonArray();
            HELD.put(e.getKey(), new float[]{size.get(0).getAsFloat(), size.get(1).getAsFloat()});
        }
        for (Map.Entry<String, JsonElement> e : all.getAsJsonObject("places").entrySet()) {
            JsonArray m = e.getValue().getAsJsonArray(); // row by row, where the game's matrices go column by column
            float[] v = new float[12];
            for (int i = 0; i < 12; i++) v[i] = m.get(i).getAsFloat();
            PLACES.put(e.getKey(), new Matrix4f(v[0], v[4], v[8], 0, v[1], v[5], v[9], 0, v[2], v[6], v[10], 0, v[3], v[7], v[11], 1));
        }
        for (Map.Entry<String, JsonElement> e : all.getAsJsonObject("shapes").entrySet()) {
            JsonArray in = e.getValue().getAsJsonArray();
            int n = in.size() / 13;
            float[] out = new float[n * STRIDE];
            byte[] texture = new byte[n];
            for (int i = 0; i < n; i++) {
                texture[i] = in.get(i * 13).getAsByte();
                int at = i * STRIDE;
                for (int k = 0; k < 12; k++) out[at + k] = in.get(i * 13 + 1 + k).getAsFloat() / scale;
                measure(out, at);
            }
            FACES.put(e.getKey(), out);
            TEXTURES.put(e.getKey(), texture);
        }
    }

    /** A face's direction, from both its halves so a triangle written as four corners has one too, and its texels: one to a sixteenth of a block, held within the texture. */
    private static void measure(float[] f, int at) {
        Vector3f a = corner(f, at, 0), b = corner(f, at, 1).sub(a), c = corner(f, at, 2).sub(a), d = corner(f, at, 3).sub(a);
        Vector3f n = new Vector3f(b).cross(c).add(new Vector3f(c).cross(d));
        f[at + SIZE] = n.length() / 2;
        if (n.lengthSquared() < 1e-12f) n.set(0, 1, 0);
        n.normalize();
        f[at + 12] = n.x;
        f[at + 13] = n.y;
        f[at + 14] = n.z;
        float x = Math.abs(n.x), y = Math.abs(n.y), z = Math.abs(n.z);
        int u = x > y && x > z ? 2 : 0, v = y >= x && y >= z ? 2 : 1;
        for (int k = 0; k < 2; k++) {
            int axis = k == 0 ? u : v;
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                lo = Math.min(lo, f[at + i * 3 + axis]);
                hi = Math.max(hi, f[at + i * 3 + axis]);
            }
            float span = Math.min(16, hi - lo), from = Math.min(lo - 16 * (float) Math.floor(lo / 16), 16 - span), stretch = hi - lo > 16 ? 16 / (hi - lo) : 1;
            for (int i = 0; i < 4; i++) f[at + 15 + i * 2 + k] = from + (f[at + i * 3 + axis] - lo) * stretch;
        }
    }

    private static Vector3f corner(float[] f, int at, int i) {
        return new Vector3f(f[at + i * 3], f[at + i * 3 + 1], f[at + i * 3 + 2]);
    }

    /** How tall and how wide a part's own item model is, in its units. */
    static float[] held(ResourceLocation part) {
        return HELD.getOrDefault(part.getPath(), new float[]{16, 16});
    }

    /** Where a piece that moves has its middle in its machine, and how it is turned there, in sixteenths. */
    static Matrix4f place(String piece) {
        return new Matrix4f(PLACES.get(piece));
    }

    /** Several shapes, each at its place, as one that is drawn at once; made the first time it is asked for. */
    static String joined(String name, Supplier<Map<Matrix4f, String>> pieces) {
        if (FACES.containsKey(name)) return name;
        Map<Matrix4f, String> all = pieces.get();
        int n = 0, at = 0;
        for (String s : all.values()) n += TEXTURES.get(s).length;
        float[] out = new float[n * STRIDE];
        byte[] texture = new byte[n];
        Vector3f v = new Vector3f();
        for (Map.Entry<Matrix4f, String> e : all.entrySet()) {
            float[] f = FACES.get(e.getValue());
            byte[] t = TEXTURES.get(e.getValue());
            System.arraycopy(t, 0, texture, at, t.length);
            System.arraycopy(f, 0, out, at * STRIDE, f.length);
            for (int i = 0; i < t.length; i++) for (int k = 0; k < 5; k++) { // its corners, then which way it faces
                int o = (at + i) * STRIDE + k * 3;
                if (k == 4) e.getKey().transformDirection(v.set(out[o], out[o + 1], out[o + 2])).normalize();
                else e.getKey().transformPosition(v.set(out[o], out[o + 1], out[o + 2]));
                out[o] = v.x;
                out[o + 1] = v.y;
                out[o + 2] = v.z;
            }
            at += t.length;
        }
        FACES.put(name, out);
        TEXTURES.put(name, texture);
        return name;
    }

    /** The corners of a shape that is one face: its lower left, lower right, upper right and upper left as one looks at it. */
    static Vector3f[] corners(String shape) {
        float[] f = FACES.get(shape);
        return new Vector3f[]{corner(f, 0, 0), corner(f, 0, 1), corner(f, 0, 2), corner(f, 0, 3)};
    }

    /** How much light a hit throws on the pane whose middle is here, 0 to 1, or less than nothing where the shield has opened. */
    interface Glow {
        float at(float x, float y, float z);
    }

    /** One draw of any number of shapes into one buffer: the colours of the metal's inlay and of the cells, and the light they all stand in. */
    static final class Brush {
        private final TextureAtlasSprite[] sprites = new TextureAtlasSprite[names.length];
        private final Matrix4f pose, full = new Matrix4f();
        private final Matrix3f normal, spun = new Matrix3f(), turned = new Matrix3f();
        private final Vector3f v = new Vector3f(), n = new Vector3f();
        private final int light;
        /** Whether the machine faces east or west: the game shades those sides darker than north and south. */
        private final boolean sideways;
        /** The turn of the frame itself, for one that stands on a wall or a ceiling, so that its sides are lit as the world's are; null for one upright. */
        @javax.annotation.Nullable
        Matrix3f stood;
        int metalColour = 0xFFFFFF, cellColour = 0xFFFFFF, eyeColour = EYE;
        /** How hot its muzzles are, 0 to 1: they glow orange as they heat. */
        float heat;
        /** How much of its own colour is left on it: a wreck is scorched. */
        float clean = 1;
        /** Whether a shield shows its panes. Not in the world with a shader pack, which may draw faint panes solid and hide the turret in them: it is then its lines alone, drawn stronger. */
        boolean panes = true;
        /** Whether to leave out faces that look away from the camera, for a frame in the camera's own space: nobody sees them, and with a shader pack each costs time to write. */
        boolean culls;
        /** Faces smaller than this are left out, in square sixteenths of a block. */
        float least;

        Brush(PoseStack.Pose frame, int light, boolean sideways) {
            this.pose = new Matrix4f(frame.pose());
            this.normal = new Matrix3f(frame.normal());
            this.light = light;
            this.sideways = sideways;
            var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            for (int i = 0; i < names.length; i++) sprites[i] = atlas.apply(new ResourceLocation(BspWeapons.MODID, "item/" + names[i]));
        }

        /** Draws a shape at a place of the frame, to {@code RenderType.solid()}. */
        void draw(VertexConsumer out, String shape, Matrix4f at) {
            float[] f = FACES.get(shape);
            if (f == null) return;
            byte[] texture = TEXTURES.get(shape);
            place(at);
            for (int i = 0; i < texture.length; i++) {
                int t = texture[i], o = i * STRIDE;
                if (f[o + SIZE] < least) continue;
                if (culls) {
                    normal.transform(turned.transform(n.set(f[o + 12], f[o + 13], f[o + 14]))).normalize();
                    if (full.transformPosition(f[o], f[o + 1], f[o + 2], v).dot(n) > ASIDE) continue;
                }
                boolean hot = t == muzzle && heat > 0.02f, lit = t == cell || t == eye || hot;
                int colour = t == cell ? cellColour : t == eye ? eyeColour : t == metal ? metalColour : hot ? TurretAssemblerRenderer.mix(0xB0A8A0, 0xFF6A20, heat) : 0xFFFFFF;
                n.set(f[o + 12], f[o + 13], f[o + 14]);
                turned.transform(n).normalize();
                float shade = lit ? 1 : stood == null ? shade(n) : shade(stood.transform(n, v));
                normal.transform(n).normalize();
                if (!lit) shade *= clean;
                float r = (colour >> 16 & 255) / 255f * shade, g = (colour >> 8 & 255) / 255f * shade, b = (colour & 255) / 255f * shade;
                TextureAtlasSprite sprite = sprites[hot ? cell : t];
                for (int k = 0; k < 4; k++) {
                    full.transformPosition(f[o + k * 3], f[o + k * 3 + 1], f[o + k * 3 + 2], v);
                    out.vertex(v.x, v.y, v.z).color(r, g, b, 1).uv(sprite.getU(f[o + 15 + k * 2]), sprite.getV(f[o + 16 + k * 2])).uv2(lit ? LightTexture.FULL_BRIGHT : light).normal(n.x, n.y, n.z).endVertex();
                }
            }
        }

        /** Those faces of a shape that a kept mesh of this kind holds, unshaded: what is lit by the world for an entity layer, in its own colours, the rest white for {@code RenderType.solid()}. */
        void plain(VertexConsumer out, String shape, Matrix4f at, TurretMeshes.Faces faces) {
            float[] f = FACES.get(shape);
            if (f == null) return;
            byte[] texture = TEXTURES.get(shape);
            place(at);
            for (int i = 0; i < texture.length; i++) {
                int t = texture[i], o = i * STRIDE;
                boolean mine = switch (faces) {
                    case BODY -> t != cell && t != eye && t != muzzle;
                    case CELLS -> t == cell;
                    case EYES -> t == eye;
                    case COLD, HOT -> t == muzzle;
                };
                if (!mine) continue;
                int colour = t == metal ? metalColour : 0xFFFFFF;
                n.set(f[o + 12], f[o + 13], f[o + 14]);
                turned.transform(n).normalize();
                float r = (colour >> 16 & 255) / 255f, g = (colour >> 8 & 255) / 255f, b = (colour & 255) / 255f;
                TextureAtlasSprite sprite = sprites[faces == TurretMeshes.Faces.HOT ? cell : t];
                for (int k = 0; k < 4; k++) {
                    full.transformPosition(f[o + k * 3], f[o + k * 3 + 1], f[o + k * 3 + 2], v);
                    out.vertex(v.x, v.y, v.z).color(r, g, b, 1).uv(sprite.getU(f[o + 15 + k * 2]), sprite.getV(f[o + 16 + k * 2]));
                    if (faces.lit()) out.overlayCoords(OverlayTexture.NO_OVERLAY);
                    out.uv2(faces.lit() ? light : LightTexture.FULL_BRIGHT).normal(n.x, n.y, n.z).endVertex();
                }
            }
        }

        /** Draws a see-through shape in one colour, evenly bright, to the translucent block sheet. */
        void haze(VertexConsumer out, String shape, Matrix4f at, int colour, float alpha) {
            float[] f = FACES.get(shape);
            if (f == null) return;
            place(at);
            n.set(0, 1, 0);
            normal.transform(n).normalize(); // every face lit as one that looks up is
            float r = (colour >> 16 & 255) / 255f, g = (colour >> 8 & 255) / 255f, b = (colour & 255) / 255f;
            TextureAtlasSprite sprite = sprites[cell];
            for (int o = 0; o < f.length; o += STRIDE) for (int k = 0; k < 4; k++) {
                full.transformPosition(f[o + k * 3], f[o + k * 3 + 1], f[o + k * 3 + 2], v);
                out.vertex(v.x, v.y, v.z).color(r, g, b, alpha).uv(sprite.getU(8), sprite.getV(8)).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(n.x, n.y, n.z).endVertex();
            }
        }

        /** The same with each pane as bright as the last hit leaves it: {@code look} gives its strength and how white it is from where its middle is. */
        void haze(VertexConsumer out, String shape, Matrix4f at, int colour, float alpha, Glow look) {
            float[] f = FACES.get(shape);
            if (f == null) return;
            place(at);
            n.set(0, 1, 0);
            normal.transform(n).normalize();
            float r = (colour >> 16 & 255) / 255f, g = (colour >> 8 & 255) / 255f, b = (colour & 255) / 255f;
            TextureAtlasSprite sprite = sprites[cell];
            for (int o = 0; o < f.length; o += STRIDE) {
                float lit = look.at((f[o] + f[o + 3] + f[o + 6] + f[o + 9]) / 4, (f[o + 1] + f[o + 4] + f[o + 7] + f[o + 10]) / 4, (f[o + 2] + f[o + 5] + f[o + 8] + f[o + 11]) / 4);
                if (lit < 0) continue; // this pane is gone
                float a = Math.min(0.92f, alpha + lit * 0.7f), w = lit * 0.6f;
                for (int k = 0; k < 4; k++) {
                    full.transformPosition(f[o + k * 3], f[o + k * 3 + 1], f[o + k * 3 + 2], v);
                    out.vertex(v.x, v.y, v.z).color(r + (1 - r) * w, g + (1 - g) * w, b + (1 - b) * w, a).uv(sprite.getU(8), sprite.getV(8)).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(n.x, n.y, n.z).endVertex();
                }
            }
        }

        private void place(Matrix4f at) {
            pose.mul(at, full);
            at.normal(spun);
            turned.set(spun);
        }

        /** The game's own share of light for a face that points this way: 1 up, 0.5 down, 0.8 north and south, 0.6 east and west, and between them in between. */
        private float shade(Vector3f way) {
            float x = sideways ? 0.8f : 0.6f, z = sideways ? 0.6f : 0.8f;
            return Math.min(1, way.x * way.x * x + way.y * way.y * (3 + way.y) / 4 + way.z * way.z * z);
        }
    }
}
