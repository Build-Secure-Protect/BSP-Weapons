package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * WP-13f, the Siege Launcher's last looks and texts: the Weapon Assembler names the optic's slot WARHEAD for a class that takes
 * one, the launcher's tooltip says its rocket bursts and is steered, and its nine items' icons are tinted as the other items
 * are (a part by its metal, the rocket, casing, powder and Engram in fixed colours). How they look in a client is TESTING's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class LauncherTextsGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation LAUNCHER = id("siege_launcher"), PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack engram(String weapon) {
        return new ItemStack(ModItems.ENGRAMS.get(Arrays.asList(ModItems.WEAPONS).indexOf(weapon)).get());
    }

    private static ItemStack launcher() {
        ResourceLocation iron = id("iron");
        return ModItems.weapon(LAUNCHER).of(new WeaponSpec(LAUNCHER, 1, List.of(new PartSpec(PartKind.BARREL, id("wide_bore"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("magazine"), iron, Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.WARHEAD, id("frag_warhead"), iron, Rarity.NORMAL), new PartSpec(PartKind.STOCK, id("skeleton_stock"), iron, Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }

    /** The keys of a stack's tooltip lines, each with its arguments. */
    private static String tip(ItemStack stack) {
        List<Component> lines = new ArrayList<>();
        stack.getItem().appendHoverText(stack, null, lines, TooltipFlag.Default.NORMAL);
        StringBuilder keys = new StringBuilder();
        for (Component line : lines) if (line.getContents() instanceof TranslatableContents t) keys.append(t.getKey()).append(Arrays.toString(t.getArgs())).append(' ');
        return keys.toString();
    }

    @GameTest(template = EMPTY, batch = "launcher_texts")
    public void the_assemblers_optic_slot_reads_warhead_for_a_class_that_takes_one(GameTestHelper h) {
        int optic = Assembly.slotFor(PartKind.OPTIC);
        Pattern siege = WeaponData.pattern(LAUNCHER), pistol = WeaponData.pattern(PISTOL);
        h.assertTrue(siege != null && siege.slots().contains(PartKind.WARHEAD) && optic == Assembly.slotFor(PartKind.WARHEAD), "the launcher takes a warhead, in the optic's slot");
        h.assertTrue(Assembly.labelOf(optic, siege) == PartKind.WARHEAD, "for the launcher the optic's slot is the WARHEAD slot");
        h.assertTrue(pistol != null && Assembly.labelOf(optic, pistol) == PartKind.OPTIC && Assembly.labelOf(optic, null) == PartKind.OPTIC, "for a pistol, or with no class on the bench, it is the OPTIC slot");
        for (int slot = 0; slot < Assembly.SLOTS; slot++) {
            if (slot != optic) h.assertTrue(Assembly.labelOf(slot, siege) == Assembly.kindOf(slot), "every other slot keeps its name for the launcher: " + slot);
        }
        // the class on the bench: the Engram's, or with no Engram the class of the weapon in the output slot
        ItemStackHandler bench = new ItemStackHandler(Assembly.SLOTS);
        h.assertTrue(Assembly.benchPattern(bench) == null, "an empty bench has no class");
        bench.setStackInSlot(Assembly.ENGRAM, engram("siege_launcher"));
        h.assertTrue(Assembly.benchPattern(bench) == siege, "the launcher's Engram puts the launcher on the bench");
        bench.setStackInSlot(Assembly.ENGRAM, ItemStack.EMPTY);
        bench.setStackInSlot(Assembly.OUTPUT, launcher());
        h.assertTrue(Assembly.benchPattern(bench) == siege, "so does a launcher waiting to be taken apart");
        bench.setStackInSlot(Assembly.ENGRAM, engram("laser_pistol"));
        h.assertTrue(Assembly.benchPattern(bench) == pistol, "the Engram counts first");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_texts")
    public void the_launchers_tooltip_says_its_rocket_bursts_and_is_steered(GameTestHelper h) {
        String gun = tip(launcher());
        h.assertTrue(gun.contains("tooltip.bsp_weapons.rocket[]") && gun.contains("stat.bsp_weapons.blast_radius") && !gun.contains("tooltip.bsp_weapons.pulse"), "the launcher says its rocket bursts and is steered, and lists its Blast radius: " + gun);
        ItemStack pistol = ModItems.weapon(PISTOL).of(new WeaponSpec(PISTOL, 1, List.of(new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        h.assertTrue(!tip(pistol).contains("tooltip.bsp_weapons.rocket"), "a weapon with no blast does not");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_texts")
    public void the_launchers_items_are_tinted_as_the_other_items_are(GameTestHelper h) throws Exception {
        for (String part : new String[]{"wide_bore", "long_tube", "standard_warhead", "breacher_warhead", "frag_warhead"}) {
            h.assertTrue(ModItems.part(id(part)) != null, part + " is a part item");
            h.assertTrue(tints(part).contains(0), part + "'s icon takes its metal, as every part's does");
        }
        for (String fixed : new String[]{"blast_rocket", "rocket_casing", "blast_powder", "siege_launcher_engram"}) {
            h.assertTrue(tints(fixed).isEmpty(), fixed + "'s icon is drawn in fixed colours, with nothing tinted");
        }
        h.succeed();
    }

    /** The tint indexes an item model's faces ask for; fails if the item has no model. */
    private static List<Integer> tints(String item) throws Exception {
        var in = LauncherTextsGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/" + item + ".json");
        if (in == null) throw new IllegalStateException(item + " has no item model");
        JsonObject model;
        try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            model = JsonParser.parseReader(reader).getAsJsonObject();
        }
        List<Integer> out = new ArrayList<>();
        for (JsonElement e : model.getAsJsonArray("elements")) {
            for (var face : e.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                JsonObject f = face.getValue().getAsJsonObject();
                if (f.has("tintindex") && !out.contains(f.get("tintindex").getAsInt())) out.add(f.get("tintindex").getAsInt());
            }
        }
        return out;
    }
}
