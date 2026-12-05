package com.mrgregles.bsp_weapons.assembler;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.parts.PartKind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Where each piece of a weapon sits when the weapon is built from its parts' own models (D273): the PLAN tab's weapon. A
 * part's model is drawn about the middle of its own voxels; this says where that middle lies on each weapon. The numbers
 * are {@code weapon_seats.json}, written by {@code tools/gen_part_models.py} from the same voxels as the models, and read
 * once from the mod's own files. Plain maths with no client class in it, so the renderer and the tests read the same.
 * x is the weapon's width, y up, z forward, in voxels.
 */
public final class WeaponSeats {
    /** A box of voxels, the far faces counted. */
    public record Box(double x0, double y0, double z0, double x1, double y1, double z1) {
        public Vec3 centre() {
            return new Vec3((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2);
        }

        public Box moved(Vec3 by) {
            return new Box(x0 + by.x, y0 + by.y, z0 + by.z, x1 + by.x, y1 + by.y, z1 + by.z);
        }

        public Box with(Box o) {
            return new Box(Math.min(x0, o.x0), Math.min(y0, o.y0), Math.min(z0, o.z0), Math.max(x1, o.x1), Math.max(y1, o.y1), Math.max(z1, o.z1));
        }
    }

    private record Frame(ResourceLocation model, Box box) {
    }

    private static final Map<String, Box> PARTS = new HashMap<>();
    private static final Map<String, Frame> FRAMES = new HashMap<>();
    private static final Map<String, Map<PartKind, Vec3>> SEATS = new HashMap<>();
    private static final Map<String, Vec3> OWN = new HashMap<>();
    private static boolean loaded;

    private WeaponSeats() {
    }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try (InputStream in = WeaponSeats.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/weapon_seats.json")) {
            if (in == null) throw new IllegalStateException("weapon_seats.json is not in the mod's files");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("parts").entrySet()) PARTS.put(e.getKey(), box(e.getValue().getAsJsonArray()));
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("frames").entrySet()) {
                JsonObject f = e.getValue().getAsJsonObject();
                FRAMES.put(e.getKey(), new Frame(new ResourceLocation(BspWeapons.MODID, "item/" + f.get("model").getAsString()), box(f.getAsJsonArray("box"))));
            }
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("seats").entrySet()) {
                Map<PartKind, Vec3> by = new EnumMap<>(PartKind.class);
                for (Map.Entry<String, JsonElement> k : e.getValue().getAsJsonObject().entrySet()) by.put(PartKind.valueOf(k.getKey()), vec(k.getValue().getAsJsonArray()));
                SEATS.put(e.getKey(), by);
            }
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("own").entrySet()) OWN.put(e.getKey(), vec(e.getValue().getAsJsonArray()));
        } catch (Exception e) {
            PARTS.clear(); FRAMES.clear(); SEATS.clear(); OWN.clear(); // all or nothing: half a file would seat parts wrongly
            BspWeapons.LOGGER.error("BSP-Weapons: the weapon seats could not be read; the PLAN tab draws no weapon ({})", e.toString());
        }
    }

    private static Box box(JsonArray a) {
        return new Box(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(), a.get(3).getAsDouble(), a.get(4).getAsDouble(), a.get(5).getAsDouble());
    }

    private static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    /** The weapon classes that have a frame to build on. */
    public static Set<String> frames() {
        load();
        return FRAMES.keySet();
    }

    /** The part types and the Core whose boxes are known. */
    public static Set<String> parts() {
        load();
        return PARTS.keySet();
    }

    /** The model of a weapon's frame (its rail, back block and trigger), or null for a weapon with none. */
    @Nullable
    public static ResourceLocation frameModel(ResourceLocation pattern) {
        load();
        Frame f = FRAMES.get(pattern.getPath());
        return f == null ? null : f.model();
    }

    @Nullable
    public static Box frameBox(ResourceLocation pattern) {
        load();
        Frame f = FRAMES.get(pattern.getPath());
        return f == null ? null : f.box();
    }

    /** How far a part's own voxels are moved to sit on this weapon: a part with a place of its own takes that, any other its kind's. */
    public static Vec3 shift(ResourceLocation pattern, PartKind kind, ResourceLocation type) {
        load();
        Vec3 own = OWN.get(type.getPath());
        if (own != null) return own;
        Map<PartKind, Vec3> by = SEATS.get(pattern.getPath());
        Vec3 at = by == null ? null : by.get(kind);
        return at == null ? Vec3.ZERO : at;
    }

    /** A part's box on this weapon, or null for a part with no known shape. */
    @Nullable
    public static Box seated(ResourceLocation pattern, PartKind kind, ResourceLocation type) {
        load();
        Box own = PARTS.get(type.getPath());
        return own == null ? null : own.moved(shift(pattern, kind, type));
    }

    /** The Core's box on this weapon. */
    @Nullable
    public static Box core(ResourceLocation pattern) {
        return seated(pattern, PartKind.CORE, new ResourceLocation(BspWeapons.MODID, "weapon_core"));
    }
}
