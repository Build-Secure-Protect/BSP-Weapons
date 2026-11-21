package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.Augment;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The weapon's breech lamps, as far as a server can check them (D153 to D157): how many lamps a weapon's chips light and in
 * which colours, and that the generated item models have a model for each count with those lamps on the tints the code
 * colours. The drawing itself is client code and runs in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ChipLampGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String[] AUGMENTS = {"piercing", "coolant", "overcharge", "stabiliser", "knockback", "quick_draw", "extended_cell", "breacher", "ricochet"};

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack pistol(List<FittedChip> chips) {
        return ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 5, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, chips));
    }

    private static int colour(String augment) {
        return WeaponData.augment(id(augment)).colour();
    }

    @GameTest(template = EMPTY, batch = "chip_lamps")
    public void a_weapon_lights_a_lamp_for_each_fitted_chip_in_its_colour_and_none_for_an_empty_slot(GameTestHelper h) {
        ItemStack bare = pistol(List.of());
        h.assertTrue(WeaponItem.lampCount(bare) == 0, "no chip, no lamp, however many slots the core gives");
        h.assertTrue(WeaponItem.lampCount(new ItemStack(ModItems.AUGMENT_CHIP.get())) == 0 && WeaponItem.lampCount(ItemStack.EMPTY) == 0, "what is no weapon lights none");
        h.assertTrue(WeaponItem.lampCount(new ItemStack(ModItems.weapon(id("laser_pistol")))) == 0, "nor does a weapon item with no spec");
        ItemStack two = pistol(List.of(new FittedChip(id("piercing"), Rarity.NORMAL, 10), new FittedChip(id("coolant"), Rarity.S, 3)));
        h.assertTrue(WeaponItem.lampCount(two) == 2, "two chips, two lamps");
        h.assertTrue(WeaponItem.colourOf(two, WeaponItem.LAMP_TINT) == colour("piercing") && WeaponItem.colourOf(two, WeaponItem.LAMP_TINT + 1) == colour("coolant"), "in fitting order, each in its augment's colour whatever its roll");
        h.assertTrue(colour("piercing") == 0xFFD23A && colour("coolant") == 0x8AE8FF, "which are the data's gold and ice blue");
        h.assertTrue(WeaponItem.colourOf(two, WeaponItem.LAMP_TINT + 2) == 0xFFFFFF, "a lamp with no chip has no colour of its own");
        // the tints below the lamps are untouched: the barrel's material, the core's tier
        h.assertTrue(WeaponItem.colourOf(two, 0) == WeaponItem.colourOf(bare, 0) && WeaponItem.colourOf(two, 4) == WeaponItem.colourOf(bare, 4), "chips change no other tint");
        // the first chip taken out: the second moves up to the first lamp
        ItemStack one = pistol(List.of(new FittedChip(id("coolant"), Rarity.S, 3)));
        h.assertTrue(WeaponItem.lampCount(one) == 1 && WeaponItem.colourOf(one, WeaponItem.LAMP_TINT) == colour("coolant"), "lamps follow the fitted order");
        // a chip with no points left keeps its lamp, dark with a trace of its colour; an unknown augment's is the default grey
        ItemStack burnt = pistol(List.of(new FittedChip(id("piercing"), Rarity.NORMAL, 0), new FittedChip(id("no_such_augment"), Rarity.NORMAL, 5)));
        int dim = WeaponItem.colourOf(burnt, WeaponItem.LAMP_TINT);
        h.assertTrue(WeaponItem.lampCount(burnt) == 2, "a burnt-out chip still has its lamp");
        h.assertTrue(dim != colour("piercing") && ((dim >> 16) & 255) < 0x40 && ((dim >> 16) & 255) > ((dim) & 255), "dark, and still more red than blue as gold is: " + Integer.toHexString(dim));
        h.assertTrue(WeaponItem.colourOf(burnt, WeaponItem.LAMP_TINT + 1) == Augment.DEFAULT_COLOUR, "an unknown augment's lamp is the default colour");
        // as many chips as a tag can hold: never more lamps than the model has
        List<FittedChip> many = new ArrayList<>();
        for (String a : AUGMENTS) many.add(new FittedChip(id(a), Rarity.NORMAL, 5));
        ItemStack full = pistol(many);
        int lit = WeaponItem.lampCount(full);
        h.assertTrue(lit == Math.min(WeaponItem.LAMPS, WeaponSpec.MAX_AUGMENTS), "every chip a tag holds has a lamp: " + lit);
        for (int i = 0; i < lit; i++) h.assertTrue(WeaponItem.colourOf(full, WeaponItem.LAMP_TINT + i) == colour(AUGMENTS[i]), "lamp " + i + " is " + AUGMENTS[i]);
        h.succeed();
    }

    private static JsonObject model(String name) {
        var in = ChipLampGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/" + name + ".json");
        if (in == null) throw new IllegalStateException("no model " + name);
        return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** The lamp tints a model's elements carry, checking each lamp element is full-bright and no other element is. */
    private static Set<Integer> lampTints(GameTestHelper h, String name) {
        Set<Integer> tints = new HashSet<>();
        for (JsonElement e : model(name).getAsJsonArray("elements")) {
            JsonObject element = e.getAsJsonObject();
            int tint = -1;
            for (var face : element.getAsJsonObject("faces").entrySet()) {
                JsonObject f = face.getValue().getAsJsonObject();
                if (f.has("tintindex")) tint = f.get("tintindex").getAsInt();
            }
            boolean lamp = tint >= WeaponItem.LAMP_TINT;
            boolean bright = element.has("forge_data") && element.getAsJsonObject("forge_data").get("block_light").getAsInt() == 15 && element.getAsJsonObject("forge_data").get("sky_light").getAsInt() == 15;
            h.assertTrue(lamp == bright, name + ": lamps and only lamps are full-bright (tint " + tint + ")");
            if (lamp) tints.add(tint);
        }
        return tints;
    }

    @GameTest(template = EMPTY, batch = "chip_lamps")
    public void the_pistols_models_have_one_for_each_number_of_lamps_on_the_tints_the_code_colours(GameTestHelper h) {
        h.assertTrue(lampTints(h, "laser_pistol").isEmpty(), "the plain pistol has no lamp");
        JsonArray overrides = model("laser_pistol").getAsJsonArray("overrides");
        h.assertTrue(overrides.size() == WeaponItem.LAMPS, "an override for each count from one to " + WeaponItem.LAMPS);
        for (int n = 1; n <= WeaponItem.LAMPS; n++) {
            JsonObject o = overrides.get(n - 1).getAsJsonObject();
            h.assertTrue(o.getAsJsonObject("predicate").get(BspWeapons.MODID + ":chips").getAsInt() == n, "overrides rise in order, so the highest count a weapon reaches wins");
            String name = "laser_pistol_chips_" + n;
            h.assertTrue(o.get("model").getAsString().equals(BspWeapons.MODID + ":item/" + name), "count " + n + " picks " + name);
            Set<Integer> want = new HashSet<>();
            for (int i = 0; i < n; i++) want.add(WeaponItem.LAMP_TINT + i);
            h.assertTrue(lampTints(h, name).equals(want), name + " lights lamps 1 to " + n + " and no other");
            h.assertTrue(model(name).has("display"), name + " is held and shown as the plain pistol is");
        }
        h.succeed();
    }
}
