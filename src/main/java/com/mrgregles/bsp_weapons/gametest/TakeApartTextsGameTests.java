package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * What the player is told of taking apart and EXTRACT (WP-15e; D626, R7, D622, D637): what TAKE APART loses, a part's wear
 * and its mark of having been in a weapon on its tooltip, EXTRACT on the Enhancer's tooltip and on both machines' JEI pages.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TakeApartTextsGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack pistol() {
        return ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 3, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.RARE, List.<FittedChip>of()));
    }

    /** The translation keys of a tooltip's lines, with their first argument where there is one. */
    private static List<String> keys(List<Component> lines) {
        List<String> out = new ArrayList<>();
        for (Component c : lines) if (c.getContents() instanceof TranslatableContents t) out.add(t.getKey() + (t.getArgs().length > 0 ? "=" + t.getArgs()[0] : ""));
        return out;
    }

    private static JsonObject lang() throws Exception {
        try (var in = TakeApartTextsGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/lang/en_us.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @GameTest(template = EMPTY, batch = "take_apart_texts")
    public void take_apart_names_what_it_loses_its_enchantments_but_curses_and_its_stored_energy(GameTestHelper h) {
        ItemStack gun = pistol();
        Assembly.Losses whole = Assembly.losses(gun);
        h.assertTrue(whole != null && whole.enchantments() == 0 && whole.energy() == WeaponEnergy.capacity(gun) && whole.energy() > 0, "a charged pistol loses its charge, no enchantments: " + whole);
        gun.enchant(Enchantments.UNBREAKING, 3);
        gun.enchant(Enchantments.MENDING, 1);
        gun.enchant(Enchantments.VANISHING_CURSE, 1);
        WeaponEnergy.setStored(gun, 1234);
        Assembly.Losses enchanted = Assembly.losses(gun);
        h.assertTrue(enchanted.enchantments() == 2 && enchanted.energy() == 1234, "two enchantments (the curse is not counted) and 1,234 FE: " + enchanted);
        WeaponEnergy.setStored(gun, 0);
        h.assertTrue(Assembly.losses(gun).energy() == 0, "drained, no energy to lose");
        // a weapon that loads rounds (a pistol with a Magazine, D263) gives them back, so loses no energy
        ItemStack rounds = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 3, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("magazine"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.<FittedChip>of()));
        rounds.getOrCreateTag().putInt(Firing.CHARGE, 3);
        WeaponEnergy.setStored(rounds, 500); // whatever a tag claims, a weapon with no energy cell holds none
        h.assertTrue(!WeaponEnergy.holdsEnergy(rounds) && Assembly.losses(rounds).energy() == 0 && !Assembly.loadedRounds(rounds).isEmpty(), "a weapon of rounds loses no energy: its rounds come back");
        h.assertTrue(Assembly.losses(new ItemStack(Items.STICK)) == null && Assembly.losses(ItemStack.EMPTY) == null, "no weapon, nothing to say");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart_texts")
    public void a_parts_tooltip_gives_its_wear_and_that_it_came_out_of_a_weapon(GameTestHelper h) {
        h.assertTrue(PartItem.wearPercent(0) == 0 && PartItem.wearPercent(1) == 1 && PartItem.wearPercent(100) == 1 && PartItem.wearPercent(101) == 2 && PartItem.wearPercent(4000) == 40
                && PartItem.wearPercent(PartItem.WEAR_SCALE) == 100 && PartItem.wearPercent(-3) == 0 && PartItem.wearPercent(99999) == 100, "whole percent, rounded up: any wear shows");
        PartItem barrel = ModItems.part(id("focused_barrel"));
        List<Component> fresh = new ArrayList<>(), worn = new ArrayList<>(), whole = new ArrayList<>();
        barrel.appendHoverText(barrel.of(id("tetrium"), Rarity.NORMAL), h.getLevel(), fresh, TooltipFlag.NORMAL);
        barrel.appendHoverText(barrel.takenOut(id("tetrium"), Rarity.NORMAL, 3950), h.getLevel(), worn, TooltipFlag.NORMAL);
        barrel.appendHoverText(barrel.takenOut(id("tetrium"), Rarity.NORMAL, 0), h.getLevel(), whole, TooltipFlag.NORMAL);
        String wear = "tooltip." + BspWeapons.MODID + ".part_wear", used = "tooltip." + BspWeapons.MODID + ".part_used";
        h.assertTrue(keys(fresh).stream().noneMatch(k -> k.startsWith(wear) || k.startsWith(used)), "a part from the Fabricator says nothing of wear: " + keys(fresh));
        h.assertTrue(keys(worn).contains(wear + "=40") && keys(worn).contains(used), "a worn part out of a weapon: 40 % worn, and out of a weapon: " + keys(worn));
        h.assertTrue(keys(whole).contains(used) && keys(whole).stream().noneMatch(k -> k.startsWith(wear)), "a whole part out of a weapon: out of a weapon, no wear: " + keys(whole));
        List<Component> unknown = new ArrayList<>();
        barrel.appendHoverText(barrel.takenOut(id("no_such_metal"), Rarity.NORMAL, 9990), h.getLevel(), unknown, TooltipFlag.NORMAL);
        h.assertTrue(keys(unknown).contains(wear + "=100") && keys(unknown).contains(used), "a part of a metal the server does not know says so too: " + keys(unknown));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "take_apart_texts")
    public void extract_and_taking_apart_are_told_on_the_tooltip_and_the_jei_pages(GameTestHelper h) throws Exception {
        List<Component> lines = new ArrayList<>();
        ModItems.WEAPON_ENHANCER.get().appendHoverText(new ItemStack(ModItems.WEAPON_ENHANCER.get()), h.getLevel(), lines, TooltipFlag.NORMAL);
        h.assertTrue(keys(lines).contains("tooltip." + BspWeapons.MODID + ".weapon_enhancer_extract"), "the Enhancer's tooltip tells of EXTRACT (R7): " + keys(lines));
        JsonObject lang = lang();
        String M = BspWeapons.MODID;
        String enhancer = lang.get("jei." + M + ".info.weapon_enhancer").getAsString(), assembler = lang.get("jei." + M + ".info.weapon_assembler").getAsString(), tip = lang.get("tooltip." + M + ".weapon_enhancer_extract").getAsString();
        h.assertTrue(enhancer.contains("EXTRACT") && enhancer.contains("Book") && enhancer.contains("curse"), "the Enhancer's JEI page tells of EXTRACT: " + enhancer);
        h.assertTrue(tip.contains("EXTRACT") && tip.contains("curse"), "and its tooltip: " + tip);
        h.assertTrue(assembler.contains("wear") && assembler.contains("chips") && assembler.contains("enchantments") && assembler.contains("stored energy") && assembler.contains("Weapon Enhancer"),
                "the Assembler's JEI page tells what TAKE APART gives back and loses, and where to take enchantments off first: " + assembler);
        for (String key : new String[] {"gui." + M + ".assembler.lost", "gui." + M + ".assembler.lost_roll", "gui." + M + ".assembler.lost_roll_short", "gui." + M + ".assembler.lost_enchantment", "gui." + M + ".assembler.lost_enchantments",
                "gui." + M + ".assembler.lost_fe", "gui." + M + ".assembler.lost_fe_short", "tooltip." + M + ".part_wear", "tooltip." + M + ".part_used"}) {
            h.assertTrue(lang.has(key), "the line exists: " + key);
            String text = " " + lang.get(key).getAsString().toLowerCase(java.util.Locale.ROOT) + " ";
            h.assertTrue(!text.matches(".*\\b(new|now|added)\\b.*"), "player-facing text says no new, now or added: " + key + " " + text);
        }
        for (String text : new String[] {enhancer, assembler, tip}) h.assertTrue(!(" " + text.toLowerCase(java.util.Locale.ROOT) + " ").matches(".*\\b(new|now|added)\\b.*"), "nor these: " + text);
        h.succeed();
    }
}
