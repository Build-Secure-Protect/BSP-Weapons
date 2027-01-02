package com.mrgregles.bsp_weapons.gametest;

import com.mojang.serialization.JsonOps;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.FabricatorEngramItem;
import com.mrgregles.bsp_weapons.loot.EngramLootModifier;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Engrams in chest loot (WP-7f; D17, D32): the two modifier files load; the ordinary one names every chest table of any mod but the
 * rare ones and our own, the rare one strongholds, bastions and end cities; a roll adds one engram at the chance given and
 * never more; nothing is added when engram loot is off or the table is not a chest's; real chest tables give engrams.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class EngramLootGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation rl(String id) {
        return new ResourceLocation(id);
    }

    /** The modifier a data file of ours holds, read from the server's own data as the game reads it. */
    private static EngramLootModifier modifier(GameTestHelper h, boolean rare) {
        ResourceLocation file = new ResourceLocation(BspWeapons.MODID, "loot_modifiers/engrams_" + (rare ? "rare" : "common") + ".json");
        try (java.io.Reader reader = h.getLevel().getServer().getResourceManager().getResourceOrThrow(file).openAsReader()) {
            IGlobalLootModifier m = IGlobalLootModifier.DIRECT_CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).getOrThrow(false, why -> { });
            if (m instanceof EngramLootModifier e && e.rare() == rare) return e;
            h.fail(file + " holds " + m);
        } catch (java.io.IOException | RuntimeException e) {
            h.fail(file + " does not load: " + e);
        }
        return null;
    }

    @GameTest(template = EMPTY, batch = "engram_loot")
    public void the_two_modifiers_load_and_name_the_right_tables(GameTestHelper h) {
        EngramLootModifier common = modifier(h, false), rare = modifier(h, true);
        for (EngramLootModifier m : List.of(common, rare)) {
            h.assertTrue(m.engrams().size() == ModItems.ENGRAMS.size() + 4 && m.weight(0) == 2 && m.weight(1) == 1, "a modifier draws from every engram, the pistol's twice as likely as the rifle's (D191), got " + m.engrams());
            h.assertTrue(m.engrams().get(5) == ModItems.ENGRAMS.get(5).get() && m.weight(5) == (m.rare() ? 1 : 0), "the Siege Launcher's Engram counts 1 in the rare chests and 0 in the ordinary ones (D530), got " + m.weight(5));
            h.assertTrue(m.weight(ModItems.ENGRAMS.size()) == (m.rare() ? 1 : 0), "the Arc Grenade's Engram counts 1 in the rare chests and 0 in the ordinary ones (D460), got " + m.weight(ModItems.ENGRAMS.size()));
            h.assertTrue(m.engrams().get(ModItems.ENGRAMS.size()) == ModItems.ARC_GRENADE_ENGRAM.get(), "the Arc Grenade's Engram comes after the weapons' (D460)");
            h.assertTrue(m.engrams().get(ModItems.ENGRAMS.size() + 1) == ModItems.PLASMA_GRENADE_ENGRAM.get() && m.weight(ModItems.ENGRAMS.size() + 1) == (m.rare() ? 1 : 0), "and the Plasma Grenade's after it, 1 in the rare chests and 0 in the ordinary ones (D671), got " + m.weight(ModItems.ENGRAMS.size() + 1));
            h.assertTrue(m.engrams().get(ModItems.ENGRAMS.size() + 2) == ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get() && m.weight(ModItems.ENGRAMS.size() + 2) == (m.rare() ? 1 : 0), "and the Anti-Personnel Turret's, 1 in the rare chests and 0 in the ordinary ones (D795), got " + m.weight(ModItems.ENGRAMS.size() + 2));
            h.assertTrue(m.engrams().get(ModItems.ENGRAMS.size() + 3) == ModItems.SIEGE_TURRET_ENGRAM.get() && m.weight(ModItems.ENGRAMS.size() + 3) == 1, "and the Siege Turret's last, 1 in the rare chests and in the ordinary ones (D924), got " + m.weight(ModItems.ENGRAMS.size() + 3));
            h.assertTrue(m.engrams().stream().allMatch(i -> i instanceof EngramItem || i instanceof FabricatorEngramItem || i instanceof com.mrgregles.bsp_weapons.item.TurretEngramItem), "and from nothing else");
        }
        for (String t : List.of("minecraft:chests/simple_dungeon", "minecraft:chests/abandoned_mineshaft", "minecraft:chests/village/village_weaponsmith", "minecraft:chests/ancient_city",
                "betterdungeons:skeleton_dungeon/chests/common", "betterdeserttemples:chests/lab")) {
            h.assertTrue(common.matches(rl(t)), "the ordinary modifier names " + t);
            h.assertTrue(!rare.matches(rl(t)), "the rare one does not name " + t);
        }
        for (String t : List.of("minecraft:chests/stronghold_library", "minecraft:chests/stronghold_corridor", "minecraft:chests/bastion_treasure", "minecraft:chests/bastion_other",
                "minecraft:chests/end_city_treasure", "betterstrongholds:chests/armoury")) {
            h.assertTrue(rare.matches(rl(t)), "the rare modifier names " + t);
            h.assertTrue(!common.matches(rl(t)), "the ordinary one leaves " + t + " to it, so a chest rolls once");
        }
        for (String t : List.of("minecraft:entities/zombie", "minecraft:blocks/stone", "minecraft:gameplay/fishing/treasure", "minecraft:archaeology/desert_pyramid",
                "bsp_weapons:chests/engrams", "bsp_weapons:blocks/weapon_fabricator")) {
            h.assertTrue(!common.matches(rl(t)) && !rare.matches(rl(t)), "neither names " + t);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "engram_loot")
    public void a_roll_adds_one_engram_at_the_chance_given_and_never_more(GameTestHelper h) {
        EngramLootModifier common = modifier(h, false);
        ResourceLocation dungeon = rl("minecraft:chests/simple_dungeon");
        RandomSource random = RandomSource.create(7031L);
        int added = 0;
        for (int i = 0; i < 2000; i++) {
            List<ItemStack> loot = new ArrayList<>(List.of(new ItemStack(Items.BREAD, 3)));
            boolean one = common.add(dungeon, loot, random, true, 0.5);
            h.assertTrue(loot.size() == (one ? 2 : 1) && loot.get(0).is(Items.BREAD) && loot.get(0).getCount() == 3, "the chest's own loot is kept and at most one stack is added");
            if (one) {
                h.assertTrue((loot.get(1).getItem() instanceof EngramItem || loot.get(1).is(ModItems.SIEGE_TURRET_ENGRAM.get())) && loot.get(1).getCount() == 1, "what is added is one engram, a weapon's or the Siege Turret's (the ordinary chests hold no grenade's Engram), got " + loot.get(1));
                added++;
            }
        }
        h.assertTrue(added > 880 && added < 1120, "at a chance of a half about half of 2,000 rolls add an engram, got " + added);
        // which engram: the pistol's twice as often as the rifle's (D191)
        int pistols = 0, rifles = 0, heavies = 0;
        for (int i = 0; i < 3000; i++) {
            ItemStack one = common.roll(random, 1.0);
            if (one.is(ModItems.ENGRAMS.get(0).get())) pistols++;
            else if (one.is(ModItems.ENGRAMS.get(1).get())) rifles++;
            else if (one.is(ModItems.SIEGE_TURRET_ENGRAM.get())) heavies++;
        }
        h.assertTrue(pistols + rifles + heavies == 3000 && rifles > 660 && rifles < 840 && heavies > 660 && heavies < 840, "of 3,000 engrams from the ordinary chests about a quarter are the rifle's and a quarter the Siege Turret's (D924), got " + rifles + ", " + heavies + " and " + pistols + " pistol's");
        // the rare chests' own: the two grenades' Engrams and the turret's as often as each other, one in eleven each (D460, D671, D795, D924)
        EngramLootModifier rare = modifier(h, true);
        int arcs = 0, plasmas = 0, turrets = 0, sieges = 0;
        for (int i = 0; i < 3000; i++) {
            ItemStack one = rare.roll(random, 1.0);
            if (one.is(ModItems.ARC_GRENADE_ENGRAM.get())) arcs++;
            else if (one.is(ModItems.PLASMA_GRENADE_ENGRAM.get())) plasmas++;
            else if (one.is(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get())) turrets++;
            else if (one.is(ModItems.SIEGE_TURRET_ENGRAM.get())) sieges++;
        }
        h.assertTrue(arcs > 205 && arcs < 340 && plasmas > 205 && plasmas < 340 && turrets > 205 && turrets < 340 && sieges > 205 && sieges < 340, "of 3,000 engrams from the rare chests about 273 are the Arc Grenade's, as many the Plasma Grenade's and as many the turret's, got " + arcs + ", " + plasmas + " and " + turrets);
        // weights as data: none written counts 1 each; nothing but noughts gives nothing
        EngramLootModifier even = new EngramLootModifier(new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0], false, "chests/", List.of(), List.of(), common.engrams());
        EngramLootModifier none = new EngramLootModifier(new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0], false, "chests/", List.of(), List.of(), common.engrams(), List.of(0, -4, 0, 0, 0, 0, 0, 0, 0, 0));
        int evenRifles = 0;
        for (int i = 0; i < 2000; i++) if (even.roll(random, 1.0).is(ModItems.ENGRAMS.get(1).get())) evenRifles++;
        h.assertTrue(common.engrams().size() == 10 && evenRifles > 145 && evenRifles < 255 && none.roll(random, 1.0).isEmpty() && none.weight(1) == 0, "no weights: each of the ten as likely as the next (" + evenRifles + " of 2,000); all nought: nothing");
        for (int i = 0; i < 200; i++) {
            List<ItemStack> loot = new ArrayList<>();
            h.assertTrue(!common.add(dungeon, loot, random, true, 0.0) && loot.isEmpty(), "a chance of nothing adds nothing");
            h.assertTrue(common.add(dungeon, loot, random, true, 1.0) && loot.size() == 1, "a chance of one always adds one");
            loot.clear();
            h.assertTrue(!common.add(dungeon, loot, random, false, 1.0) && loot.isEmpty(), "with engram loot off nothing is added");
            h.assertTrue(!common.add(rl("minecraft:entities/zombie"), loot, random, true, 1.0) && loot.isEmpty(), "a table that is no chest's gets nothing");
            h.assertTrue(!common.add(rl("minecraft:chests/stronghold_library"), loot, random, true, 1.0) && loot.isEmpty(), "the ordinary modifier adds nothing to a rare table");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "engram_loot")
    public void a_broken_blocks_or_a_killed_creatures_drops_are_no_container_roll_whatever_the_table_is_called(GameTestHelper h) {
        Vec3 here = Vec3.atCenterOf(h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1)));
        LootParams chest = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, here).create(LootContextParamSets.CHEST);
        LootParams block = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, here).withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withParameter(LootContextParams.BLOCK_STATE, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()).create(LootContextParamSets.BLOCK);
        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(h.getLevel());
        LootParams kill = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, here).withParameter(LootContextParams.THIS_ENTITY, zombie)
                .withParameter(LootContextParams.DAMAGE_SOURCE, h.getLevel().damageSources().generic()).create(LootContextParamSets.ENTITY);
        h.assertTrue(EngramLootModifier.containerRoll(new LootContext.Builder(chest).create(null)), "a chest's roll is a container's");
        h.assertTrue(!EngramLootModifier.containerRoll(new LootContext.Builder(block).create(null)), "a broken block's drops are not, so breaking a chest block gives no engram");
        h.assertTrue(!EngramLootModifier.containerRoll(new LootContext.Builder(kill).create(null)), "a killed creature's drops are not");
        h.succeed();
    }

    /** Rolls a real chest table through the game's own loot code, modifiers and all, and counts the engrams. */
    private static int engramsIn(GameTestHelper h, String table, int rolls) {
        LootTable t = h.getLevel().getServer().getLootData().getLootTable(rl(table));
        if (t == LootTable.EMPTY) h.fail(table + " is not a loot table here");
        LootParams params = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1)))).create(LootContextParamSets.CHEST);
        int total = 0;
        for (int i = 0; i < rolls; i++) {
            int here = 0;
            for (ItemStack s : t.getRandomItems(params)) if (s.getItem() instanceof EngramItem || s.getItem() instanceof FabricatorEngramItem || s.getItem() instanceof com.mrgregles.bsp_weapons.item.TurretEngramItem) here += s.getCount();
            h.assertTrue(here <= 1, table + " gives at most one engram a chest, got " + here);
            total += here;
        }
        return total;
    }

    @GameTest(template = EMPTY, batch = "engram_loot")
    public void real_chest_tables_give_engrams_at_about_the_config_chances(GameTestHelper h) {
        h.assertTrue(WeaponsConfig.ENGRAM_LOOT.get(), "engram loot is on by default");
        double ordinary = WeaponsConfig.ENGRAM_CHANCE.get(), rare = WeaponsConfig.RARE_ENGRAM_CHANCE.get();
        h.assertTrue(ordinary > 0 && rare > ordinary, "the rare chance is the higher: " + ordinary + " and " + rare);
        int rolls = 3000;
        int dungeon = engramsIn(h, "minecraft:chests/simple_dungeon", rolls), library = engramsIn(h, "minecraft:chests/stronghold_library", rolls), city = engramsIn(h, "minecraft:chests/end_city_treasure", rolls);
        h.assertTrue(dungeon > rolls * ordinary * 0.5 && dungeon < rolls * ordinary * 1.6, "a dungeon chest holds an engram about " + ordinary + " of the time: " + dungeon + " in " + rolls);
        h.assertTrue(library > rolls * rare * 0.7 && library < rolls * rare * 1.3, "a stronghold library chest about " + rare + " of the time, from the rare modifier alone: " + library + " in " + rolls);
        h.assertTrue(city > rolls * rare * 0.7 && city < rolls * rare * 1.3, "an end city chest about " + rare + " of the time: " + city + " in " + rolls);
        h.succeed();
    }
}
