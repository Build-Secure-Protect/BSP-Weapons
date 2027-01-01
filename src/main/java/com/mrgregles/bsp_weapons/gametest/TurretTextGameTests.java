package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.alarm.Siren;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * WP-18k, the turrets' texts: the base, the AI block and the cable say what they are for and where they go, and each information page says
 * the figures the game goes by. That JEI shows the pages needs a client.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretTextGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_texts";

    private static JsonObject lang() {
        try (InputStream in = TurretTextGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/lang/en_us.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String page(GameTestHelper h, JsonObject lang, String name) {
        String key = "jei." + BspWeapons.MODID + ".info." + name;
        h.assertTrue(lang.has(key), "there is a page for " + name);
        return lang.get(key).getAsString();
    }

    private static void says(GameTestHelper h, String page, String... words) {
        for (String w : words) h.assertTrue(page.contains(w), "it says \"" + w + "\": " + page);
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_base_the_ai_block_and_the_cable_say_what_they_are_for_and_where_they_go(GameTestHelper h) {
        JsonObject lang = lang();
        for (Item item : List.of(ModItems.TURRET_BASE.get(), ModItems.TURRET_AI.get(), ModItems.TURRET_CABLE.get())) {
            List<Component> lines = new ArrayList<>();
            item.appendHoverText(new ItemStack(item), h.getLevel(), lines, TooltipFlag.NORMAL);
            h.assertTrue(lines.size() == 2, "two lines: " + lines);
            for (int i = 0; i < 2; i++) {
                String want = item.getDescriptionId().replace("block.", "tooltip.") + (i == 0 ? ".use" : ".place");
                h.assertTrue(lines.get(i).getContents() instanceof TranslatableContents t && t.getKey().equals(want) && lang.has(want), "its own, and written: " + want + ", got " + lines.get(i));
            }
            Object[] figures = ((TranslatableContents) lines.get(1).getContents()).getArgs();
            boolean cable = item == ModItems.TURRET_CABLE.get();
            h.assertTrue(cable ? figures.length == 1 && figures[0].equals(WeaponsConfig.TURRET_LINK_RANGE.get()) : figures.length == 0, "the cable's reach is this server's: " + List.of(figures));
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void each_page_says_the_figures_the_game_goes_by(GameTestHelper h) {
        JsonObject lang = lang();
        int rounds = TurretBaseBlockEntity.RACK * new ItemStack(ModItems.TURRET_ROUND.get()).getMaxStackSize();
        h.assertTrue(WeaponsConfig.TURRET_HEAT_TICKS.getDefault() == 200 && WeaponsConfig.TURRET_FIGHT_TICKS.getDefault() == 200, "ten seconds each");
        says(h, page(h, lang, "turret_base"), rounds + " Turret Rounds", String.format(Locale.ROOT, "%,d FE", WeaponsConfig.TURRET_BASE_CAPACITY.getDefault()), "Ten seconds of steady fire", "Turret Wrench");
        String[] numbers = {"no", "one", "two", "three", "four"};
        says(h, page(h, lang, "turret_ai"), "within " + WeaponsConfig.TURRET_LINK_RANGE.getDefault() + " blocks of the base", "come within " + WeaponsConfig.TURRET_UNSEEN_RANGE.getDefault() + " blocks",
                "At most " + numbers[WeaponsConfig.TURRETS_PER_TOTEM.getDefault()] + " turrets", "SHOOT", "SPARE", "Turret Cable");
        h.assertTrue(WeaponsConfig.TURRET_REPAIR_SHARE.getDefault() == 0.25, "a quarter an ingot");
        says(h, page(h, lang, "turret_wrench"), "TURN", "PICK UP", "REPAIR", "one ingot of the chassis's metal for a quarter", "Wait ten seconds");
        says(h, page(h, lang, "weapon_fabricator"), "turret parts", "Turret Rounds");
        h.assertTrue(WeaponsConfig.HUB_TURRETS.getDefault() == 8 && TurretHubBlockEntity.RADII == 2, "eight turrets, two Radius Upgrades");
        says(h, page(h, lang, "turret_hub"), "up to eight turrets", "up to " + WeaponsConfig.HUB_CABLE_REACH.getDefault() + " blocks away", "reach " + WeaponsConfig.HUB_WIRELESS_REACH.getDefault() + " blocks",
                "two at most, " + WeaponsConfig.HUB_RADIUS_REACH.getDefault() + " further", WeaponsConfig.HUB_CHARGE.getDefault() + " FE a tick, and " + WeaponsConfig.HUB_WIRELESS_CHARGE.getDefault() + " more",
                "Volley Upgrade", "At most " + numbers[WeaponsConfig.TURRETS_PER_TOTEM.getDefault()] + " turrets of a volley", "can be hurt", "Turret Cable");
        h.assertTrue(HiddenBaseBlockEntity.SLOWEST == 100 && HiddenBaseBlockEntity.STAYS == 100 && HiddenBaseBlockEntity.QUICKER == 20, "five seconds to open and to stay, one less an upgrade");
        says(h, page(h, lang, "hidden_base"), "2 x 2 x 2", "Light Chassis", "3 x 3 x 3", rounds + " Turret Rounds", String.format(Locale.ROOT, "%,d FE", WeaponsConfig.TURRET_BASE_CAPACITY.getDefault()),
                "within " + HiddenBaseBlockEntity.senses(0) + " blocks", "shuts five seconds after", "opens in five seconds, one less for each Deployment Upgrade, " + numbers[HiddenBaseBlockEntity.MOST_QUICKER] + " at most",
                "Each Detection Upgrade, " + numbers[HiddenBaseBlockEntity.MOST_FURTHER] + " at most, has it sense " + HiddenBaseBlockEntity.FURTHER + " blocks further", "half its damage", "Turret AI Block", "Turret Cable");
        h.assertTrue(WeaponsConfig.ALARM_STAYS.getDefault() == 10 && WeaponsConfig.ALARM_SILENCE.getDefault() == 300 && WeaponsConfig.ALARM_TURRETS.getDefault() == 8 && Siren.values().length == 4, "ten seconds, five minutes, eight turrets, four sirens");
        says(h, page(h, lang, "alarm"), "ten seconds after", "up to " + WeaponsConfig.ALARM_CABLE_REACH.getDefault() + " blocks away", "nearest eight turrets", "within " + Math.round(Siren.HEARD) + " blocks", "for five minutes", "one of four sirens",
                String.format(Locale.ROOT, "%,d FE", WeaponsConfig.ALARM_CAPACITY.getDefault()), WeaponsConfig.ALARM_CHARGE.getDefault() + " FE a tick, or " + WeaponsConfig.ALARM_SOUND_CHARGE.getDefault() + " while", "Wireless Upgrade", "Turret Cable", "every side but its back", "Anyone can mine it");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_page_shows_a_turret_this_server_can_build(GameTestHelper h) {
        ItemStack plain = ModItems.ANTI_PERSONNEL_TURRET.get().plain();
        TurretSpec spec = TurretItem.specOf(plain);
        h.assertTrue(spec != null && TurretValidation.isValid(spec), "a whole build and no empty item: " + plain.getTag());
        h.succeed();
    }
}
