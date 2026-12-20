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
 * motion aims this point's line at the point under the crosshair. Plain data with no client class in it, so the tests read it too.
 */
public final class FirstPersonFit {
    private static final Map<String, double[]> BORES = new HashMap<>();
    private static boolean loaded;

    private FirstPersonFit() {
    }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try (InputStream in = FirstPersonFit.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/first_person.json")) {
            if (in == null) throw new IllegalStateException("first_person.json is not in the mod's files");
            JsonObject bores = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("bores");
            for (Map.Entry<String, JsonElement> e : bores.entrySet()) {
                var a = e.getValue().getAsJsonArray();
                BORES.put(e.getKey(), new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()});
            }
        } catch (Exception e) {
            BORES.clear(); // all or nothing
            BspWeapons.LOGGER.error("BSP-Weapons: the first-person fit could not be read; held weapons aim straight ahead ({})", e.toString());
        }
    }

    /** A class's bore in its model's units, or null for a class with none. */
    @Nullable
    public static double[] bore(ResourceLocation pattern) {
        load();
        double[] b = BORES.get(pattern.getPath());
        return b == null ? null : b.clone();
    }
}
