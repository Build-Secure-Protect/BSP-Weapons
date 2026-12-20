package com.mrgregles.bsp_weapons.weapon;

import com.google.gson.JsonElement;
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
 * Where each weapon class's bore leaves its model (WP-14b, R10), in the model's sixteen units: {@code first_person.json}, written by
 * {@code tools/gen_part_models.py} from the same voxels as the models and read once from the mod's own files. The first-person
 * motion aims this point's line at the point under the crosshair; and the axis the launcher's drum turns about (D607). Plain data with no client class in it, so the tests read it too.
 */
public final class FirstPersonFit {
    private static final Map<String, double[]> BORES = new HashMap<>();
    private static final java.util.List<double[]> DRUMS = new java.util.ArrayList<>();
    private static boolean loaded;

    private FirstPersonFit() {
    }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try (InputStream in = FirstPersonFit.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/first_person.json")) {
            if (in == null) throw new IllegalStateException("first_person.json is not in the mod's files");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("bores").entrySet()) {
                var a = e.getValue().getAsJsonArray();
                BORES.put(e.getKey(), new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()});
            }
            for (JsonElement d : root.getAsJsonArray("launcher_drums")) {
                var a = d.getAsJsonArray();
                DRUMS.add(new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble()});
            }
        } catch (Exception e) {
            BORES.clear(); // all or nothing
            DRUMS.clear();
            BspWeapons.LOGGER.error("BSP-Weapons: the first-person fit could not be read; held weapons aim straight ahead ({})", e.toString());
        }
    }

    /** Where the launcher's drum turns about for a barrel shape (0 any ordinary, 1 the Wide Bore, 2 the Long Tube), in its model's units: x, y (it turns about z); null if unknown. */
    @Nullable
    public static double[] launcherDrum(int barrelShape) {
        load();
        return barrelShape < 0 || barrelShape >= DRUMS.size() ? null : DRUMS.get(barrelShape).clone();
    }

    /** A class's bore in its model's units, or null for a class with none. */
    @Nullable
    public static double[] bore(ResourceLocation pattern) {
        load();
        double[] b = BORES.get(pattern.getPath());
        return b == null ? null : b.clone();
    }
}
