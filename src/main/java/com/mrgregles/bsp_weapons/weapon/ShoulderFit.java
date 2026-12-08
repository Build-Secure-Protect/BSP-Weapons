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
 * Where a shoulder weapon's model meets its carrier, read from {@code assets/bsp_weapons/shoulder_weapons.json}, which
 * the model generator writes beside the models: the model units a voxel takes, and two points measured from the model's
 * middle in model units, the one that rests on the shoulder and the one that lies on the middle of the back.
 */
public final class ShoulderFit {
    /** {@code unit}: model units a voxel. {@code shoulder} and {@code middle}: x, y, z from the model's middle, in model units. {@code length} and {@code height}: the model's, in voxels. */
    public record Fit(float unit, float[] shoulder, float[] middle, float length, float height) {
    }

    /** A player is 32 pixels tall and a weapon's voxel is the Laser Pistol's in the hand: 0.27 of a pixel (D40). */
    public static final float VOXEL_PIXELS = 0.27f;
    private static final Map<String, Fit> FITS = new HashMap<>();

    static {
        try (InputStream in = ShoulderFit.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/shoulder_weapons.json")) {
            if (in != null) {
                JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (var e : root.entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    float unit = o.get("unit").getAsFloat();
                    if (unit > 0 && unit <= 1) FITS.put(e.getKey(), new Fit(unit, point(o.getAsJsonArray("shoulder")), point(o.getAsJsonArray("middle")), o.get("length").getAsFloat(), o.get("height").getAsFloat()));
                }
            }
        } catch (Exception e) {
            BspWeapons.LOGGER.error("BSP-Weapons: the shoulder weapons' fit could not be read; they are not drawn on the body ({})", e.toString());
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
