package com.mrgregles.bsp_weapons.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Where the model of a weapon drawn on its carrier meets them, read from {@code assets/bsp_weapons/shoulder_weapons.json},
 * which the model generator writes beside the models: the model units a voxel takes, and two points measured from the
 * model's middle in model units, the one that rests on the shoulder and the one that lies on the middle of the back. A
 * weapon that only hangs across the back (D395) names no shoulder point.
 */
public final class ShoulderFit {
    /** {@code unit}: model units a voxel. {@code shoulder} and {@code middle}: x, y, z from the model's middle, in model units; the middle's own for a weapon with no shoulder point. {@code length} and {@code height}: the model's, in voxels. {@code depth}: the voxels from the middle point to the side that lies on the back. */
    public record Fit(float unit, float[] shoulder, float[] middle, float length, float height, float depth, boolean upright, boolean mirrorLeft) {
        /** {@code upright}: across the back it lies with its underside on the back and its top away (the Siege Launcher, D544), not on its side. {@code mirrorLeft}: on the left shoulder it is drawn mirrored, so what is outboard on the right stays outboard. */
    }

    /** A player is 32 pixels tall and a weapon's voxel is the Laser Pistol's in the hand: 0.27 of a pixel (D40). */
    public static final float VOXEL_PIXELS = 0.27f;
    /** The depth of a weapon whose fit names none: the Mag Driver's seven voxels. */
    public static final float DEPTH = 7;
    private static final Map<String, Fit> FITS = new HashMap<>();

    static {
        try (InputStream in = ShoulderFit.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/shoulder_weapons.json")) {
            if (in != null) {
                JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (var e : root.entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    float unit = o.get("unit").getAsFloat();
                    float[] middle = point(o.getAsJsonArray("middle"));
                    float depth = o.has("depth") ? o.get("depth").getAsFloat() : DEPTH;
                    boolean upright = o.has("upright") && o.get("upright").getAsBoolean(), mirrorLeft = o.has("mirror_left") && o.get("mirror_left").getAsBoolean();
                    if (unit > 0 && unit <= 1 && depth >= 0 && depth <= 32) FITS.put(e.getKey(), new Fit(unit, o.has("shoulder") ? point(o.getAsJsonArray("shoulder")) : middle, middle, o.get("length").getAsFloat(), o.get("height").getAsFloat(), depth, upright, mirrorLeft));
                }
            }
        } catch (Exception e) {
            BspWeapons.LOGGER.error("BSP-Weapons: the fit of the weapons drawn on the body could not be read; they are not drawn there ({})", e.toString());
        }
    }

    private ShoulderFit() {
    }

    private static float[] point(JsonArray a) {
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    @Nullable
    public static Fit of(ResourceLocation pattern) {
        return BspWeapons.MODID.equals(pattern.getNamespace()) ? FITS.get(pattern.getPath()) : null;
    }
}
