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
 * WP-13d1, the Siege Launcher's look (D532 to D544): a model for each barrel shape and warhead, one the shoulder layer draws for
 * a player, the drum's pips and chambers and the rocket in the mouth following the rockets loaded, the strakes following the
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
    private static ItemStack launcher(String barrel, String warhead, String cellMetal, String warheadMetal) {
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

    private static String name(int shape) {
        return shape == 0 ? "siege_launcher" : "siege_launcher_" + shape;
    }

    @GameTest(template = EMPTY, batch = "launcher_look")
    public void a_model_for_each_barrel_and_warhead_and_one_the_shoulder_draws_for_a_player(GameTestHelper h) throws Exception {
        JsonObject base = json("models/item/siege_launcher.json");
        h.assertTrue(base != null && base.has("overrides"), "the launcher's own model, with its overrides");
        Set<String> picks = new HashSet<>();
        boolean shoulderedSeen = false;
        int lastPlain = 0, lastShouldered = -1;
        for (JsonElement e : base.getAsJsonArray("overrides")) {
            JsonObject o = e.getAsJsonObject(), p = o.getAsJsonObject("predicate");
            int shape = p.get("bsp_weapons:launcher").getAsInt();
            boolean shouldered = p.has("bsp_weapons:shouldered");
            String model = o.get("model").getAsString();
            // the last match wins: every shouldered entry after every plain one, or a player's launcher would be drawn in the hand too
            h.assertTrue(shouldered || !shoulderedSeen, "the plain entries first, then the shouldered: " + model);
            shoulderedSeen |= shouldered;
            // each predicate is "at least", so within each group the shapes rise, or a lower one listed later would win
            h.assertTrue(shouldered ? shape > lastShouldered : shape > lastPlain, "the shapes rise within each group: " + model);
            if (shouldered) lastShouldered = shape;
            else lastPlain = shape;
            h.assertTrue(model.equals("bsp_weapons:item/" + name(shape) + (shouldered ? "_shouldered" : "")), "each override picks its own model: " + model);
            picks.add(shape + (shouldered ? "s" : ""));
        }
        Set<String> wanted = new HashSet<>();
        for (int n = 1; n < 9; n++) wanted.add(String.valueOf(n));
        for (int n = 0; n < 9; n++) wanted.add(n + "s");
        h.assertTrue(picks.equals(wanted), "a model for each of nine shapes, and its shouldered one: " + picks);
        for (int n = 0; n < 9; n++) {
            JsonObject m = json("models/item/" + name(n) + ".json"), s = json("models/item/" + name(n) + "_shouldered.json");
            h.assertTrue(m != null && s != null, "shape " + n + " has both models");
            h.assertTrue(s.get("parent").getAsString().equals("bsp_weapons:item/" + name(n)) && s.getAsJsonObject("display").getAsJsonObject("thirdperson_righthand").getAsJsonArray("scale").get(0).getAsFloat() == 0,
                    "the shouldered one is the same model drawing nothing in a third-person hand, where the shoulder layer draws it");
            for (JsonElement el : m.getAsJsonArray("elements")) {
                JsonObject element = el.getAsJsonObject();
                for (String end : new String[]{"from", "to"}) for (JsonElement c : element.getAsJsonArray(end)) h.assertTrue(c.getAsFloat() >= -16 && c.getAsFloat() <= 32, "inside a model's room: " + c);
                for (var face : element.getAsJsonObject("faces").entrySet()) {
                    JsonObject f = face.getValue().getAsJsonObject();
                    if (f.has("tintindex")) h.assertTrue(f.get("tintindex").getAsInt() >= 0 && f.get("tintindex").getAsInt() < WeaponItem.TINT_COUNT, "every tint is one the item colours: " + f.get("tintindex"));
                }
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
        // nothing of any of the nine models lies on the crosshair in first person, in either hand, whatever the barrel: every
        // element placed as the game places it, any part of it ahead of the eye counted
        // and with the turn that aims its bore at the crosshair's point (WP-14b), at the nearest a shoulder weapon aims and the farthest
        double[] bore = com.mrgregles.bsp_weapons.weapon.FirstPersonFit.bore(LAUNCHER);
        for (int n = 0; n < 9; n++) for (int hand = 0; hand < 2; hand++) for (double aimed : new double[]{Double.NaN, com.mrgregles.bsp_weapons.weapon.MotionCurves.SHOULDER_AIM_NEAREST, com.mrgregles.bsp_weapons.weapon.MotionCurves.AIM_FARTHEST}) {
            boolean left = hand == 1;
            JsonObject m = json("models/item/" + name(n) + ".json");
            JsonObject d = m.getAsJsonObject("display").getAsJsonObject(left ? "firstperson_lefthand" : "firstperson_righthand");
            JsonArray dt = d.getAsJsonArray("translation");
            float s = d.getAsJsonArray("scale").get(0).getAsFloat();
            double baseX = left ? -0.56 : 0.56, tx = (left ? -1 : 1) * dt.get(0).getAsFloat() / 16;
            double[] anchor = {baseX, -0.52, -0.72}, turn = {0, 0};
            if (!Double.isNaN(aimed)) {
                double[] boreAt = com.mrgregles.bsp_weapons.weapon.MotionCurves.placed(left, new double[]{dt.get(0).getAsDouble() / 16, dt.get(1).getAsDouble() / 16, dt.get(2).getAsDouble() / 16},
                        new double[]{0, 180, 0}, new double[]{s, s, s}, bore);
                turn = com.mrgregles.bsp_weapons.weapon.MotionCurves.aimAt(anchor, boreAt, aimed);
            }
            double nearest = 180;
            for (JsonElement el : m.getAsJsonArray("elements")) {
                JsonArray from = el.getAsJsonObject().getAsJsonArray("from"), to = el.getAsJsonObject().getAsJsonArray("to");
                double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
                for (int c = 0; c < 8; c++) {
                    double mx = ((c & 1) == 0 ? from : to).get(0).getAsDouble(), my = ((c & 2) == 0 ? from : to).get(1).getAsDouble(), mz = ((c & 4) == 0 ? from : to).get(2).getAsDouble();
                    // the game's place, the model's translation, half a turn about y, the scale, about the model's middle
                    double[] p = {baseX + tx - s * (mx - 8) / 16, -0.52 + dt.get(1).getAsFloat() / 16 + s * (my - 8) / 16, -0.72 + dt.get(2).getAsFloat() / 16 - s * (mz - 8) / 16};
                    double[] tq = com.mrgregles.bsp_weapons.weapon.MotionCurves.turned(new double[]{p[0] - anchor[0], p[1] - anchor[1], p[2] - anchor[2]}, turn);
                    p = new double[]{anchor[0] + tq[0], anchor[1] + tq[1], anchor[2] + tq[2]};
                    for (int i = 0; i < 3; i++) { lo[i] = Math.min(lo[i], p[i]); hi[i] = Math.max(hi[i], p[i]); }
                }
                if (lo[2] >= 0) continue; // wholly behind the eye; a box reaching past it counts for its part ahead
                h.assertTrue(!(lo[0] <= 0 && hi[0] >= 0 && lo[1] <= 0 && hi[1] >= 0), "shape " + n + (left ? ", left hand" : "") + (Double.isNaN(aimed) ? "" : ", aimed at " + aimed) + ": nothing on the crosshair");
                double cx = Math.max(lo[0], Math.min(hi[0], 0)), cy = Math.max(lo[1], Math.min(hi[1], 0));
                nearest = Math.min(nearest, Math.toDegrees(Math.atan2(Math.hypot(cx, cy), -lo[2])));
            }
            h.assertTrue(nearest >= 2, "shape " + n + (left ? ", left hand" : "") + (Double.isNaN(aimed) ? "" : ", aimed at " + aimed) + ": the nearest of it at least two degrees off the crosshair: " + nearest);
        }
        h.succeed();
    }
}
