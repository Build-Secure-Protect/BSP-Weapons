package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.AssemblerLook;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.MotionCurves;
import com.mrgregles.bsp_weapons.weapon.ShoulderFit;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * WP-13d1, the Siege Launcher's look (D532 to D544): a body for each barrel shape and warhead and a drum for each barrel, drawn by
 * code so the drum turns (WP-14c, D607), the shoulder layer drawing it for a player, the drum's pips and chambers and the rocket in the mouth following the rockets loaded, the strakes following the
 * held trigger, the warhead's metal on the optic's tint, and the model placed on the shoulder, across the back and in first person.
 * What it looks like in a client is TESTING's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class LauncherLookGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation LAUNCHER = id("siege_launcher");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** A launcher with the barrel, warhead, cell metal and warhead metal given. */
    static ItemStack launcher(String barrel, String warhead, String cellMetal, String warheadMetal) {
        ResourceLocation iron = id("iron");
        return ModItems.weapon(LAUNCHER).of(new WeaponSpec(LAUNCHER, 1, List.of(new PartSpec(PartKind.BARREL, id(barrel), iron, Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("magazine"), id(cellMetal), Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.WARHEAD, id(warhead), id(warheadMetal), Rarity.NORMAL), new PartSpec(PartKind.STOCK, id("skeleton_stock"), iron, Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }

    private static JsonObject json(String path) throws Exception {
        var in = LauncherLookGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/" + path);
        if (in == null) return null;
        try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static String body(int shape) {
        return "siege_launcher_body_" + shape;
    }

    private static String drum(int barrel) {
        return "siege_launcher_drum_b" + barrel;
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void it_is_drawn_by_code_from_a_body_for_each_barrel_and_warhead_and_a_drum_for_each_barrel(GameTestHelper h) throws Exception {
        JsonObject base = json("models/item/siege_launcher.json"), shouldered = json("models/item/siege_launcher_shouldered.json");
        h.assertTrue(base != null && base.get("parent").getAsString().equals("builtin/entity") && base.has("display"), "the launcher's own model says it is drawn by code (D607), with its display");
        JsonArray overrides = base.getAsJsonArray("overrides");
        h.assertTrue(overrides.size() == 1 && overrides.get(0).getAsJsonObject().getAsJsonObject("predicate").get("bsp_weapons:shouldered").getAsInt() == 1
                && overrides.get(0).getAsJsonObject().get("model").getAsString().equals("bsp_weapons:item/siege_launcher_shouldered"), "one override: a player's launcher, drawn by the shoulder layer");
        h.assertTrue(shouldered.get("parent").getAsString().equals("bsp_weapons:item/siege_launcher") && shouldered.getAsJsonObject("display").getAsJsonObject("thirdperson_righthand").getAsJsonArray("scale").get(0).getAsFloat() == 0,
                "the shouldered one draws nothing in a third-person hand, where the shoulder layer draws it");
        for (int n = 1; n < 9; n++) h.assertTrue(json("models/item/siege_launcher_" + n + ".json") == null, "no whole model a shape is left over: " + n);
        for (int n = 0; n < 9 + 3; n++) {
            String name = n < 9 ? body(n) : drum(n - 9);
            JsonObject m = json("models/item/" + name + ".json");
            h.assertTrue(m != null && !m.getAsJsonArray("elements").isEmpty(), name + " is among the mod's files");
            for (JsonElement el : m.getAsJsonArray("elements")) {
                JsonObject element = el.getAsJsonObject();
                for (String end : new String[]{"from", "to"}) for (JsonElement c : element.getAsJsonArray(end)) h.assertTrue(c.getAsFloat() >= -16 && c.getAsFloat() <= 32, "inside a model's room: " + c);
                for (var face : element.getAsJsonObject("faces").entrySet()) {
                    JsonObject f = face.getValue().getAsJsonObject();
                    if (f.has("tintindex")) h.assertTrue(f.get("tintindex").getAsInt() >= 0 && f.get("tintindex").getAsInt() < WeaponItem.TINT_COUNT, "every tint is one the item colours: " + f.get("tintindex"));
                }
            }
        }
        // the drum carries its chambers and their lights; the pips stay on the body as a gauge (D609)
        Set<Integer> drumTints = tints(json("models/item/" + drum(0) + ".json")), bodyTints = tints(json("models/item/" + body(0) + ".json"));
        for (int k = 0; k < WeaponItem.DRUM; k++) {
            h.assertTrue(drumTints.contains(WeaponItem.CHAMBER_TINT + k) && drumTints.contains(WeaponItem.CHAMBER_LIGHT_TINT + k) && !bodyTints.contains(WeaponItem.CHAMBER_TINT + k), "chamber " + k + " turns with the drum");
            h.assertTrue(bodyTints.contains(WeaponItem.ROUND_TINT + k) && !drumTints.contains(WeaponItem.ROUND_TINT + k), "pip " + k + " stays on the body");
        }
        h.succeed();
    }

    private static Set<Integer> tints(JsonObject model) {
        Set<Integer> out = new HashSet<>();
        for (JsonElement el : model.getAsJsonArray("elements")) for (var face : el.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
            JsonObject f = face.getValue().getAsJsonObject();
            if (f.has("tintindex")) out.add(f.get("tintindex").getAsInt());
        }
        return out;
    }

    /** Every element's eight corners in a model, the drum's turned {@code degrees} about {@code axis} (null for none). */
    private static double[][][] cornersOf(JsonObject model, double[] axis, double degrees) {
        JsonArray elements = model.getAsJsonArray("elements");
        double[][][] out = new double[elements.size()][][];
        for (int i = 0; i < out.length; i++) out[i] = corners(elements.get(i).getAsJsonObject(), axis, degrees);
        return out;
    }

    /** An element's eight corners in the model's units, the drum's turned {@code degrees} about its axis. */
    private static double[][] corners(JsonObject element, double[] axis, double degrees) {
        JsonArray from = element.getAsJsonArray("from"), to = element.getAsJsonArray("to");
        double[][] out = new double[8][];
        double a = Math.toRadians(degrees), c = Math.cos(a), s = Math.sin(a);
        for (int k = 0; k < 8; k++) {
            double x = ((k & 1) == 0 ? from : to).get(0).getAsDouble(), y = ((k & 2) == 0 ? from : to).get(1).getAsDouble(), z = ((k & 4) == 0 ? from : to).get(2).getAsDouble();
            if (degrees != 0) {
                double dx = x - axis[0], dy = y - axis[1];
                x = axis[0] + dx * c - dy * s;
                y = axis[1] + dx * s + dy * c;
            }
            out[k] = new double[]{x, y, z};
        }
        return out;
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void the_drum_turns_about_its_own_axis_and_never_meets_the_body_where_it_rests(GameTestHelper h) throws Exception {
        for (int bar = 0; bar < 3; bar++) {
            double[] axis = com.mrgregles.bsp_weapons.weapon.FirstPersonFit.launcherDrum(bar);
            h.assertTrue(axis != null, "barrel shape " + bar + " has its drum's axis");
            JsonObject d = json("models/item/" + drum(bar) + ".json");
            // the axis is the middle of the drum's gold end ring, its rearmost layer
            double rear = Double.MAX_VALUE;
            for (JsonElement el : d.getAsJsonArray("elements")) rear = Math.min(rear, el.getAsJsonObject().getAsJsonArray("from").get(2).getAsDouble());
            double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE};
            double ring = Double.MAX_VALUE;
            for (JsonElement el : d.getAsJsonArray("elements")) {
                double z = el.getAsJsonObject().getAsJsonArray("from").get(2).getAsDouble();
                if (z > rear + 1e-6) ring = Math.min(ring, z);
            }
            for (JsonElement el : d.getAsJsonArray("elements")) {
                JsonObject e = el.getAsJsonObject();
                if (Math.abs(e.getAsJsonArray("from").get(2).getAsDouble() - ring) > 1e-6) continue;
                for (String end : new String[]{"from", "to"}) for (int i = 0; i < 2; i++) {
                    double v = e.getAsJsonArray(end).get(i).getAsDouble();
                    lo[i] = Math.min(lo[i], v);
                    hi[i] = Math.max(hi[i], v);
                }
            }
            h.assertTrue(Math.abs((lo[0] + hi[0]) / 2 - axis[0]) < 1e-3 && Math.abs((lo[1] + hi[1]) / 2 - axis[1]) < 1e-3, "barrel " + bar + ": the drum turns about its ring's middle: " + java.util.Arrays.toString(axis));
            for (int war = 0; war < 3; war++) {
                JsonObject b = json("models/item/" + body(bar * 3 + war) + ".json");
                double unit = ShoulderFit.of(LAUNCHER).unit();
                for (int quarter = 0; quarter < 4; quarter++) { // a quarter turn keeps every box square to the axes: the test is exact
                    for (JsonElement de : d.getAsJsonArray("elements")) {
                        double[] dlo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, dhi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
                        for (double[] p : corners(de.getAsJsonObject(), axis, quarter * 90)) for (int i = 0; i < 3; i++) { dlo[i] = Math.min(dlo[i], p[i]); dhi[i] = Math.max(dhi[i], p[i]); }
                        for (JsonElement be : b.getAsJsonArray("elements")) {
                            JsonArray f = be.getAsJsonObject().getAsJsonArray("from"), t = be.getAsJsonObject().getAsJsonArray("to");
                            double overlap = Double.MAX_VALUE;
                            for (int i = 0; i < 3; i++) overlap = Math.min(overlap, Math.min(dhi[i], t.get(i).getAsDouble()) - Math.max(dlo[i], f.get(i).getAsDouble()));
                            h.assertTrue(overlap <= 1e-4, "barrel " + bar + ", warhead " + war + ": at a quarter turn (" + quarter * 90 + "°) the drum and the body share no room");
                        }
                    }
                }
                // between two rests a turned square's corner may graze its neighbour for a moment: each drum box swept right round
                // its axis, against each body box beside it along the length, never reaches in more than about a voxel
                double deepest = 0;
                for (JsonElement de : d.getAsJsonArray("elements")) {
                    double far = 0;
                    for (double[] p : corners(de.getAsJsonObject(), axis, 0)) far = Math.max(far, Math.hypot(p[0] - axis[0], p[1] - axis[1]));
                    JsonArray df = de.getAsJsonObject().getAsJsonArray("from"), dt = de.getAsJsonObject().getAsJsonArray("to");
                    for (JsonElement be : b.getAsJsonArray("elements")) {
                        JsonArray f = be.getAsJsonObject().getAsJsonArray("from"), t = be.getAsJsonObject().getAsJsonArray("to");
                        if (t.get(2).getAsDouble() <= df.get(2).getAsDouble() + 1e-6 || f.get(2).getAsDouble() >= dt.get(2).getAsDouble() - 1e-6) continue;
                        double cx = Math.max(f.get(0).getAsDouble(), Math.min(t.get(0).getAsDouble(), axis[0])), cy = Math.max(f.get(1).getAsDouble(), Math.min(t.get(1).getAsDouble(), axis[1]));
                        deepest = Math.max(deepest, far - Math.hypot(cx - axis[0], cy - axis[1]));
                    }
                }
                h.assertTrue(deepest <= 1.1 * unit, "barrel " + bar + ", warhead " + war + ": as it snaps round it grazes the body by about a voxel at most: " + deepest);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void the_model_follows_the_barrel_and_the_warhead_fitted(GameTestHelper h) {
        h.assertTrue(WeaponItem.launcherShape(launcher("focused_barrel", "standard_warhead", "iron", "iron")) == 0, "an ordinary barrel and the Standard: the first");
        h.assertTrue(WeaponItem.launcherShape(launcher("focused_barrel", "breacher_warhead", "iron", "iron")) == 1, "the Breacher: the second");
        h.assertTrue(WeaponItem.launcherShape(launcher("wide_bore", "standard_warhead", "iron", "iron")) == 3, "the Wide Bore: the fourth");
        h.assertTrue(WeaponItem.launcherShape(launcher("long_tube", "frag_warhead", "iron", "iron")) == 8, "the Long Tube and the Frag: the last");
        ItemStack pistol = new ItemStack(ModItems.weapon(id("laser_pistol")));
        h.assertTrue(WeaponItem.launcherShape(pistol) == 0 && !WeaponItem.launcher(pistol), "any other weapon: none");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void the_drum_and_the_mouth_show_the_rockets_loaded_and_the_strakes_the_guiding(GameTestHelper h) {
        ItemStack gun = launcher("focused_barrel", "standard_warhead", "iron", "copper");
        int warhead = WeaponData.material(id("copper")).colour(), cell = WeaponData.material(id("iron")).colour();
        h.assertTrue(WeaponItem.colourOf(gun, 3) == warhead, "the warhead's metal on the optic's tint");
        gun.getOrCreateTag().putInt(Firing.CHARGE, 2);
        for (int k = 0; k < WeaponItem.DRUM; k++) {
            boolean in = k < 2;
            h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.ROUND_TINT + k) == (in ? WeaponItem.NODE_LIT : WeaponItem.NODE_DARK), "pip " + k + (in ? " lit" : " dark") + " with two rockets in");
            h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.CHAMBER_TINT + k) == (in ? warhead : WeaponItem.LAMP_DARK), "chamber " + k + "'s cap" + (in ? " in the warhead's metal" : " dark"));
            h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.CHAMBER_LIGHT_TINT + k) == (in ? WeaponItem.LAUNCHER_TEAL : WeaponItem.LAMP_DARK), "chamber " + k + "'s light");
        }
        h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.LOAD_HEAD_TINT) == warhead && WeaponItem.colourOf(gun, WeaponItem.LOAD_BODY_TINT) == cell && WeaponItem.colourOf(gun, WeaponItem.LOAD_LIGHT_TINT) == WeaponItem.LAUNCHER_TEAL
                && WeaponItem.colourOf(gun, WeaponItem.LOAD_GOLD_TINT) == WeaponItem.LAUNCHER_GOLD, "the rocket in the mouth: its warhead in the Warhead's metal, its body in the Cell's, the Standard's tip teal, its collar gold");
        ItemStack frag = launcher("focused_barrel", "frag_warhead", "iron", "copper");
        frag.getOrCreateTag().putInt(Firing.CHARGE, 4);
        h.assertTrue(WeaponItem.colourOf(frag, WeaponItem.LOAD_LIGHT_TINT) == WeaponItem.EMBER && WeaponItem.colourOf(frag, WeaponItem.ROUND_TINT + 3) == WeaponItem.NODE_LIT, "a Frag's ring an ember; a full drum, four pips");
        gun.getOrCreateTag().putInt(Firing.CHARGE, 0);
        h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.LOAD_HEAD_TINT) == WeaponItem.LAMP_DARK && WeaponItem.colourOf(gun, WeaponItem.LOAD_BODY_TINT) == WeaponItem.LAMP_DARK
                && WeaponItem.colourOf(gun, WeaponItem.LOAD_LIGHT_TINT) == WeaponItem.LAMP_DARK && WeaponItem.colourOf(gun, WeaponItem.LOAD_GOLD_TINT) == WeaponItem.LAMP_DARK
                && WeaponItem.colourOf(gun, WeaponItem.ROUND_TINT) == WeaponItem.NODE_DARK, "an empty drum: the rocket in the mouth all dark, and no pip");
        ItemStack pistol = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 1, List.of(new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("scope"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        h.assertTrue(WeaponItem.colourOf(pistol, WeaponItem.CHAMBER_TINT) == 0xFFFFFF && WeaponItem.colourOf(pistol, WeaponItem.LOAD_GOLD_TINT) == 0xFFFFFF, "no other weapon works out the launcher's tints");
        h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.STRAKE_TINT) == WeaponItem.STRAKE_DIM, "the strakes dim with nobody guiding");
        var was = WeaponItem.GUIDING_OF;
        WeaponItem.GUIDING_OF = s -> s == gun;
        try {
            h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.STRAKE_TINT) == WeaponItem.STRAKE_LIT, "and bright while its holder guides");
        } finally {
            WeaponItem.GUIDING_OF = was;
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void its_tints_are_worked_out_all_at_once_as_one_at_a_time_and_its_parts_have_places_of_their_own_under_the_dome(GameTestHelper h) {
        // the client fills every tint of a stack at once, a launcher's drum and mouth from one reading of its rockets: the same colours
        ItemStack gun = launcher("wide_bore", "frag_warhead", "copper", "iron");
        for (int loaded : new int[]{0, 2, 4}) {
            gun.getOrCreateTag().putInt(Firing.CHARGE, loaded);
            int[] all = new int[WeaponItem.TINT_COUNT];
            WeaponItem.colours(gun, all);
            for (int i = 0; i < all.length; i++) h.assertTrue(all[i] == WeaponItem.colourOf(gun, i), "tint " + i + " with " + loaded + " loaded: " + Integer.toHexString(all[i]) + " against " + Integer.toHexString(WeaponItem.colourOf(gun, i)));
        }
        ItemStack pistol = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 1, List.of(new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        int[] plain = new int[WeaponItem.TINT_COUNT];
        WeaponItem.colours(pistol, plain);
        for (int i = 0; i < plain.length; i++) h.assertTrue(plain[i] == WeaponItem.colourOf(pistol, i), "the pistol's tint " + i);
        // under the dome and in the hologram its parts fly to places of its own, back to front, and stay under the dome spread out
        java.util.Set<net.minecraft.world.phys.Vec3> places = new java.util.HashSet<>();
        double voxel = AssemblerLook.voxel(LAUNCHER);
        for (PartKind kind : PartKind.values()) {
            if (kind != PartKind.CORE && !WeaponData.pattern(LAUNCHER).slots().contains(kind)) continue;
            net.minecraft.world.phys.Vec3 at = AssemblerLook.place(LAUNCHER, kind);
            h.assertTrue(places.add(at) && !at.equals(AssemblerLook.place(kind)), kind + " has a place of its own, not the pistol's: " + at);
            h.assertTrue(Math.abs(at.z) <= AssemblerLook.LAUNCHER_LENGTH / 2 && Math.abs(at.y) <= 21 && Math.abs(at.x) <= 25, kind + " lies inside the launcher's box about its middle (49 by 42 by 183 voxels): " + at);
            for (float spread : new float[]{0, 1}) {
                double along = AssemblerLook.DOME.x + at.z * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                double deep = AssemblerLook.DOME.z + at.y * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                h.assertTrue(along > 1.5 && along < 14.5 && deep > 1.5 && deep < 9.5, "the launcher's " + kind + " at spread " + spread + " stays under the dome: " + along + ", " + deep);
            }
        }
        java.util.function.Function<PartKind, Double> z = k -> AssemblerLook.place(LAUNCHER, k).z;
        h.assertTrue(z.apply(PartKind.WARHEAD) > z.apply(PartKind.BARREL) && z.apply(PartKind.BARREL) > z.apply(PartKind.GRIP) && z.apply(PartKind.GRIP) > z.apply(PartKind.CORE)
                && z.apply(PartKind.CORE) > z.apply(PartKind.STOCK) && z.apply(PartKind.CORE) > z.apply(PartKind.CELL), "from the mouth back: warhead, barrel, grip, Core, then the drum and the stock behind the shoulder");
        h.assertTrue(AssemblerLook.place(LAUNCHER, PartKind.CELL).x < AssemblerLook.place(LAUNCHER, PartKind.STOCK).x, "the drum beside the tube, on its outer side");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void it_sits_on_the_shoulder_across_the_back_and_in_first_person_where_the_shoulder_is(GameTestHelper h) throws Exception {
        ShoulderFit.Fit fit = ShoulderFit.of(LAUNCHER);
        h.assertTrue(fit != null && fit.depth() > 0 && fit.depth() <= 32 && fit.upright() && fit.mirrorLeft(), "its fit on the body is known: upright across the back, mirrored on the left shoulder");
        ItemStack gun = launcher("focused_barrel", "standard_warhead", "iron", "iron");
        h.assertTrue(WeaponItem.onShoulder(gun) && WeaponItem.onBack(gun), "drawn on the shoulder in hand, across the back in the hotbar");
        h.assertTrue(fit.length() == AssemblerLook.LAUNCHER_LENGTH && Math.abs(fit.unit() - AssemblerLook.LAUNCHER_UNIT) < 1e-6
                && Math.abs(AssemblerLook.voxel(LAUNCHER) * AssemblerLook.LAUNCHER_LENGTH - AssemblerLook.PISTOL_LENGTH) < 1e-3, "it lies under the dome as long as the pistol, by the model's own length");
        // first person: the game's place for a held item, then the model's own transform, puts the saddle's underside at the shoulder
        JsonObject display = json("models/item/siege_launcher.json").getAsJsonObject("display").getAsJsonObject("firstperson_righthand");
        JsonArray t = display.getAsJsonArray("translation"), r = display.getAsJsonArray("rotation");
        float k = display.getAsJsonArray("scale").get(0).getAsFloat();
        h.assertTrue(r.get(0).getAsFloat() == 0 && r.get(1).getAsFloat() == 180 && r.get(2).getAsFloat() == 0, "turned half about y, muzzle forward");
        float[] q = fit.shoulder();
        double[] at = {0.56 + t.get(0).getAsFloat() / 16 - k * q[0] / 16, -0.52 + t.get(1).getAsFloat() / 16 + k * q[1] / 16, -0.72 + t.get(2).getAsFloat() / 16 - k * q[2] / 16};
        h.assertTrue(Math.abs(at[0] - 0.36) < 0.01 && Math.abs(at[1] + 0.32) < 0.01 && Math.abs(at[2] - 0.1) < 0.01, "the saddle's underside sits where the Mag Driver's does: " + java.util.Arrays.toString(at));
        // the left hand: the game places it at -0.56 and turns the translation's x round, not the model; the saddle sits at the left shoulder
        JsonArray tl = json("models/item/siege_launcher.json").getAsJsonObject("display").getAsJsonObject("firstperson_lefthand").getAsJsonArray("translation");
        double leftX = -0.56 - tl.get(0).getAsFloat() / 16 - k * q[0] / 16;
        h.assertTrue(Math.abs(leftX + 0.49) < 0.01, "in the left hand by the left shoulder, further out: " + leftX);
        // nothing of the launcher lies on the crosshair in first person, in either hand, whatever the barrel and warhead: every
        // element of its body and of its drum (at rest and turned on its way round, D607) placed as the game places it, any part of
        // it ahead of the eye counted; with the turn that aims its bore at the crosshair's point (WP-14b) at the nearest a shoulder
        // weapon aims and the farthest; and so aimed, through its moves at its own figures (WP-14c): at the kick's height, through
        // the reload's full dip and roll about its own middle, both at once, with the sway (and, but for the reload, the tremble) at its furthest
        double[] bore = com.mrgregles.bsp_weapons.weapon.FirstPersonFit.bore(LAUNCHER);
        MotionCurves.Figures figures = MotionCurves.figures("siege_launcher");
        MotionCurves.Moves kick = MotionCurves.moves(figures, true, true, MotionCurves.KICK_UP * figures.pace(), Double.NaN, Double.NaN, 0, false, 0, false);
        MotionCurves.Moves reload = MotionCurves.moves(figures, true, false, Double.NaN, Double.NaN, 1.75, 3.5, false, 0, false);
        h.assertTrue(kick.back() > 0 && reload.dip() == MotionCurves.RELOAD_DIP && reload.roll() > 0, "the kick at its height and the reload at its deepest: " + kick + ", " + reload);
        java.util.List<MotionCurves.Moves> poses = new java.util.ArrayList<>(List.of(MotionCurves.Moves.NONE, kick));
        // the overheat's tremble goes with rest and the kick (the shot that locks it), never with a reload: a locked weapon
        // refuses the trigger before a reload can begin, and a reloading one fires no shot that could lock it
        double tremble = 0.15 * 0.3 / 16;
        for (double[] sway : new double[][]{{0, 0}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            double sy = sway[0] * MotionCurves.SWAY_YAW, sp = sway[1] * MotionCurves.SWAY_PITCH;
            for (double tr : new double[]{-tremble, tremble}) {
                poses.add(new MotionCurves.Moves(0, 0, 0, 0, 0, tr, sy, sp));
                poses.add(new MotionCurves.Moves(kick.back(), kick.rise(), 0, 0, 0, tr, sy, sp));
            }
            poses.add(new MotionCurves.Moves(0, 0, reload.dip(), reload.roll(), reload.drop(), 0, sy, sp));
            poses.add(new MotionCurves.Moves(kick.back(), kick.rise(), reload.dip(), reload.roll(), reload.drop(), 0, sy, sp));
        }
        JsonObject displays = json("models/item/siege_launcher.json").getAsJsonObject("display");
        double[][][][] bodies = new double[9][][][], drums = new double[3 * 8][][][];
        for (int n = 0; n < 9; n++) bodies[n] = cornersOf(json("models/item/" + body(n) + ".json"), null, 0);
        for (int bar = 0; bar < 3; bar++) for (int turn = 0; turn < 8; turn++) drums[bar * 8 + turn] = cornersOf(json("models/item/" + drum(bar) + ".json"), com.mrgregles.bsp_weapons.weapon.FirstPersonFit.launcherDrum(bar), turn * 45);
        double nearestOfAll = 180;
        for (int n = 0; n < 9; n++) for (int hand = 0; hand < 2; hand++) for (double aimed : new double[]{Double.NaN, MotionCurves.SHOULDER_AIM_NEAREST, MotionCurves.AIM_FARTHEST}) for (MotionCurves.Moves moved : poses) {
            if (Double.isNaN(aimed) && moved != MotionCurves.Moves.NONE) continue; // unaimed (no bore read) it is only ever checked at rest, as WP-14b did
            boolean left = hand == 1;
            int side = left ? -1 : 1;
            JsonObject d = displays.getAsJsonObject(left ? "firstperson_lefthand" : "firstperson_righthand");
            JsonArray dt = d.getAsJsonArray("translation");
            float s = d.getAsJsonArray("scale").get(0).getAsFloat();
            double[] tr = {dt.get(0).getAsDouble() / 16, dt.get(1).getAsDouble() / 16, dt.get(2).getAsDouble() / 16}, rot = {0, 180, 0}, sc = {s, s, s};
            double[] anchor = {side * MotionCurves.HAND_X, MotionCurves.HAND_Y, MotionCurves.HAND_Z}, aim = {0, 0};
            if (!Double.isNaN(aimed)) aim = MotionCurves.aimAt(anchor, MotionCurves.placed(left, tr, rot, sc, bore), aimed);
            List<MotionCurves.Step> steps = MotionCurves.steps(aim, moved, side, MotionCurves.placed(left, tr, rot, sc, new double[]{8, 8, 8}));
            String where = "shape " + n + (left ? ", left hand" : "") + (Double.isNaN(aimed) ? "" : ", aimed at " + aimed) + ", " + moved;
            double nearest = 180;
            for (int part = 0; part < 1 + 8; part++) {
                double[][][] elements = part == 0 ? bodies[n] : drums[(n / 3) * 8 + part - 1];
                for (double[][] element : elements) {
                    double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
                    for (double[] corner : element) {
                        double[] w = MotionCurves.through(steps, MotionCurves.placed(left, tr, rot, sc, corner));
                        for (int i = 0; i < 3; i++) { lo[i] = Math.min(lo[i], anchor[i] + w[i]); hi[i] = Math.max(hi[i], anchor[i] + w[i]); }
                    }
                    if (lo[2] >= 0) continue; // wholly behind the eye; a box reaching past it counts for its part ahead
                    h.assertTrue(!(lo[0] <= 0 && hi[0] >= 0 && lo[1] <= 0 && hi[1] >= 0), where + ": nothing on the crosshair");
                    double cx = Math.max(lo[0], Math.min(hi[0], 0)), cy = Math.max(lo[1], Math.min(hi[1], 0));
                    nearest = Math.min(nearest, Math.toDegrees(Math.atan2(Math.hypot(cx, cy), -lo[2])));
                }
            }
            h.assertTrue(nearest >= 2, where + ": the nearest of it at least two degrees off the crosshair: " + nearest);
            nearestOfAll = Math.min(nearestOfAll, nearest);
        }
        h.assertTrue(nearestOfAll < 3, "the check reaches the launcher at all (its nearest " + nearestOfAll + " degrees)");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void the_mag_driver_too_keeps_two_degrees_off_the_crosshair_through_its_moves(GameTestHelper h) throws Exception {
        // the Mag Driver rests on the shoulder as the launcher does: nothing of it within two degrees of the crosshair in first
        // person, in either hand, for each barrel's shape, aimed at the nearest a shoulder weapon aims and the farthest, at rest,
        // at the kick's height, through the reload's full dip and roll about its own middle, both at once, with the sway at its furthest
        ResourceLocation driver = new ResourceLocation(BspWeapons.MODID, "mag_driver");
        double[] bore = com.mrgregles.bsp_weapons.weapon.FirstPersonFit.bore(driver);
        h.assertTrue(bore != null, "its bore is known");
        MotionCurves.Figures figures = MotionCurves.figures("mag_driver");
        MotionCurves.Moves kick = MotionCurves.moves(figures, true, true, MotionCurves.KICK_UP * figures.pace(), Double.NaN, Double.NaN, 0, false, 0, false);
        MotionCurves.Moves reload = MotionCurves.moves(figures, true, false, Double.NaN, Double.NaN, 1.75, 3.5, false, 0, false);
        List<MotionCurves.Moves> poses = new java.util.ArrayList<>(List.of(MotionCurves.Moves.NONE, kick));
        double tremble = 0.15 * 0.3 / 16;
        for (double[] sway : new double[][]{{0, 0}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            double sy = sway[0] * MotionCurves.SWAY_YAW, sp = sway[1] * MotionCurves.SWAY_PITCH;
            for (double tr : new double[]{-tremble, tremble}) {
                poses.add(new MotionCurves.Moves(0, 0, 0, 0, 0, tr, sy, sp));
                poses.add(new MotionCurves.Moves(kick.back(), kick.rise(), 0, 0, 0, tr, sy, sp));
            }
            poses.add(new MotionCurves.Moves(0, 0, reload.dip(), reload.roll(), reload.drop(), 0, sy, sp));
            poses.add(new MotionCurves.Moves(kick.back(), kick.rise(), reload.dip(), reload.roll(), reload.drop(), 0, sy, sp));
        }
        double nearestOfAll = 180;
        for (String shape : List.of("mag_driver", "mag_driver_s1", "mag_driver_s2")) {
            JsonObject model = json("models/item/" + shape + ".json"), displays = model.getAsJsonObject("display");
            double[][][] elements = cornersOf(model, null, 0);
            for (int hand = 0; hand < 2; hand++) for (double aimed : new double[]{MotionCurves.SHOULDER_AIM_NEAREST, MotionCurves.AIM_FARTHEST}) for (MotionCurves.Moves moved : poses) {
                boolean left = hand == 1;
                int side = left ? -1 : 1;
                JsonObject d = displays.getAsJsonObject(left ? "firstperson_lefthand" : "firstperson_righthand");
                JsonArray dt = d.getAsJsonArray("translation"), dr = d.getAsJsonArray("rotation");
                float s = d.getAsJsonArray("scale").get(0).getAsFloat();
                double[] tr = {dt.get(0).getAsDouble() / 16, dt.get(1).getAsDouble() / 16, dt.get(2).getAsDouble() / 16}, rot = {dr.get(0).getAsDouble(), dr.get(1).getAsDouble(), dr.get(2).getAsDouble()}, sc = {s, s, s};
                double[] anchor = {side * MotionCurves.HAND_X, MotionCurves.HAND_Y, MotionCurves.HAND_Z};
                double[] aim = MotionCurves.aimAt(anchor, MotionCurves.placed(left, tr, rot, sc, bore), aimed);
                List<MotionCurves.Step> steps = MotionCurves.steps(aim, moved, side, MotionCurves.placed(left, tr, rot, sc, new double[]{8, 8, 8}));
                String where = shape + (left ? ", left hand" : "") + ", aimed at " + aimed + ", " + moved;
                double nearest = 180;
                for (double[][] element : elements) {
                    double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
                    for (double[] corner : element) {
                        double[] w = MotionCurves.through(steps, MotionCurves.placed(left, tr, rot, sc, corner));
                        for (int i = 0; i < 3; i++) { lo[i] = Math.min(lo[i], anchor[i] + w[i]); hi[i] = Math.max(hi[i], anchor[i] + w[i]); }
                    }
                    if (lo[2] >= 0) continue;
                    h.assertTrue(!(lo[0] <= 0 && hi[0] >= 0 && lo[1] <= 0 && hi[1] >= 0), where + ": nothing on the crosshair");
                    double cx = Math.max(lo[0], Math.min(hi[0], 0)), cy = Math.max(lo[1], Math.min(hi[1], 0));
                    nearest = Math.min(nearest, Math.toDegrees(Math.atan2(Math.hypot(cx, cy), -lo[2])));
                }
                h.assertTrue(nearest >= 2, where + ": the nearest of it at least two degrees off the crosshair: " + nearest);
                nearestOfAll = Math.min(nearestOfAll, nearest);
            }
        }
        h.assertTrue(nearestOfAll < 4, "the check reaches the Mag Driver at all (its nearest " + nearestOfAll + " degrees)");
        h.succeed();
    }
}
