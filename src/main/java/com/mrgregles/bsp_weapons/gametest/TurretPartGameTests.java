package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Fabrication;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.Modifiers;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretCalculator;
import com.mrgregles.bsp_weapons.turret.TurretPattern;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretTraits;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The parts of a turret, the figures of a build and what makes a build one (WP-18b; D711, D712, D719, D722, D724 to D736).
 * Each figure is written out here from the owner's list, not read back from the data.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretPartGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation TURRET = id("anti_personnel_turret");
    private static final String YOKE = "heavy_turret_chassis", MANTIS = "light_turret_chassis", LASER = "turret_laser_barrel", CANNON = "turret_autocannon_barrel";

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static PartSpec part(String type, String metal, Rarity roll) {
        return new PartSpec(WeaponData.partType(id(type)).kind(), id(type), id(metal), roll);
    }

    private static TurretSpec build(int tier, String metal, Rarity roll, String... types) {
        List<PartSpec> parts = new ArrayList<>();
        for (String t : types) parts.add(part(t, metal, roll));
        return new TurretSpec(TURRET, tier, parts);
    }

    /** A Tier I Core and Normal iron parts: the figures as the list gives them. */
    private static TurretSpec iron(String... types) {
        return build(1, "iron", Rarity.NORMAL, types);
    }

    private static void is(GameTestHelper h, double got, double want, String what) {
        h.assertTrue(Math.abs(got - want) < 1e-6 * Math.max(1, Math.abs(want)), what + ": " + want + ", got " + got);
    }

    /** The metal the guns take that is highest or lowest in the list of bands. */
    private static String metalOf(int band) {
        return WeaponData.materials().values().stream().filter(m -> m.band() == band && m.allows(PartKind.CHASSIS)).map(m -> m.id().getPath()).sorted().findFirst().orElseThrow();
    }

    private static String key(Component c) {
        return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void each_part_has_its_kind_cost_weight_and_uses(GameTestHelper h) {
        // type, kind, ingots, weight, carries, energy a shot, rounds a shot, times over, degrees covered
        Object[][] list = {
                {YOKE, PartKind.CHASSIS, 8, 0, 80, 0, 0, 1, 0}, {MANTIS, PartKind.CHASSIS, 5, 0, 55, 0, 0, 1, 0},
                {LASER, PartKind.TURRET_BARREL, 4, 15, 0, 250, 0, 1, 0}, {"turret_focused_laser_barrel", PartKind.TURRET_BARREL, 4, 15, 0, 250, 0, 1, 0}, {"turret_scatter_laser_barrel", PartKind.TURRET_BARREL, 4, 15, 0, 250, 0, 1, 0},
                {CANNON, PartKind.TURRET_BARREL, 4, 15, 0, 0, 1, 1, 0}, {"turret_focused_autocannon_barrel", PartKind.TURRET_BARREL, 4, 15, 0, 0, 1, 1, 0}, {"turret_scatter_autocannon_barrel", PartKind.TURRET_BARREL, 4, 15, 0, 0, 1, 1, 0},
                {"turret_siege_bore", PartKind.BORE, 5, 15, 0, 0, 0, 2, 0}, {"turret_feed", PartKind.FEED, 3, 10, 0, 0, 0, 1, 0}, {"turret_drive", PartKind.DRIVE, 3, 8, 0, 0, 0, 1, 0}, {"turret_sensor", PartKind.SENSOR, 2, 6, 0, 0, 0, 1, 0},
                {"light_turret_armour", PartKind.ARMOUR, 4, 12, 0, 0, 0, 1, 0}, {"heavy_turret_armour", PartKind.ARMOUR, 8, 30, 0, 0, 0, 1, 0},
                {"turret_full_shield", PartKind.SHIELD, 4, 20, 0, 0, 0, 1, 360}, {"turret_barrel_shield", PartKind.SHIELD, 4, 16, 0, 0, 0, 1, 90}};
        for (Object[] row : list) {
            PartType t = WeaponData.partType(id((String) row[0]));
            h.assertTrue(t != null && t.kind() == row[1] && t.turret() != null, row[0] + " is a " + row[1]);
            TurretTraits u = t.turret();
            h.assertTrue(List.of(t.cost(), u.weight(), u.carries(), u.energy(), u.rounds(), u.uses(), u.arc()).equals(List.of(row).subList(2, 9)), row[0] + ": cost, weight, carries, energy, rounds, uses, arc: " + t.cost() + " " + u);
            h.assertTrue(u.fullCircle() == (t.kind() == PartKind.DRIVE), "only a Drive opens the full circle: " + row[0]);
            h.assertTrue(u.chassis().equals(row[0].equals("heavy_turret_armour") ? Set.of(id(YOKE)) : Set.of()), "only the heavy armour is for one chassis alone (D719), a shield fits both (D722): " + row[0]);
        }
        h.assertTrue(WeaponData.partTypes().values().stream().filter(t -> t.kind().turret() && t.classes().contains(id("anti_personnel_turret"))).count() == list.length, "and the small turret has no other part");
        for (WeaponMaterial m : WeaponData.materials().values()) for (PartKind kind : PartKind.values())
            if (kind.turret()) h.assertTrue(m.allows(kind) == m.allows(PartKind.BARREL), "a turret's " + kind + " is made of what a gun's barrel is, and no gem: " + m.id());
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void a_plain_builds_figures_are_the_listed_ones(GameTestHelper h) {
        // chassis and barrel; damage of a barrel, shots a second, piercing, reach, spread, health, turning, energy, rounds
        Object[][] list = {
                {YOKE, LASER, 2.0, 3.0, 20.0, 32.0, 1.5, 200.0, 80.0, 250, 0}, {MANTIS, LASER, 2.5, 3.0, 20.0, 32.0, 1.5, 120.0, 180.0, 250, 0},
                {YOKE, CANNON, 3.5, 1.6, 40.0, 28.0, 1.5, 200.0, 80.0, 0, 1}, {MANTIS, CANNON, 4.375, 1.6, 40.0, 28.0, 1.5, 120.0, 180.0, 0, 1},
                {YOKE, "turret_focused_laser_barrel", 1.8, 3.0, 20.0, 38.4, 0.9, 200.0, 80.0, 250, 0}, {YOKE, "turret_scatter_laser_barrel", 2.4, 3.0, 20.0, 19.2, 4.5, 200.0, 80.0, 250, 0},
                {YOKE, "turret_focused_autocannon_barrel", 3.15, 1.6, 40.0, 33.6, 0.9, 200.0, 80.0, 0, 1}, {YOKE, "turret_scatter_autocannon_barrel", 4.2, 1.6, 40.0, 16.8, 4.5, 200.0, 80.0, 0, 1}};
        Stat[] stats = {Stat.DAMAGE, Stat.FIRE_RATE, Stat.PIERCING, Stat.RANGE, Stat.SPREAD, Stat.HEALTH, Stat.TURN_RATE};
        for (Object[] row : list) {
            TurretSheet s = TurretCalculator.compute(iron((String) row[0], (String) row[1]));
            for (int i = 0; i < stats.length; i++) is(h, s.get(stats[i]), (Double) row[i + 2], row[0] + " with " + row[1] + ", " + stats[i]);
            h.assertTrue(s.energy() == (Integer) row[9] && s.rounds() == (Integer) row[10] && s.barrels() == 1, row[1] + " spends " + row[9] + " FE and " + row[10] + " rounds: " + s);
            h.assertTrue(s.get(Stat.ARMOUR) == 0 && s.get(Stat.SHIELD) == 0 && s.shieldArc() == 0 && !s.fullCircle(), "and has no armour, shield or full circle: " + s);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void each_added_part_changes_what_it_should_and_nothing_else(GameTestHelper h) {
        TurretSheet one = TurretCalculator.compute(iron(YOKE, LASER));
        Map<String, Map<Stat, Double>> changed = Map.of(
                "turret_feed", Map.of(Stat.FIRE_RATE, 4.2), "turret_drive", Map.of(Stat.TURN_RATE, 120.0), "turret_sensor", Map.of(Stat.RANGE, 40.0, Stat.SPREAD, 0.9),
                "light_turret_armour", Map.of(Stat.ARMOUR, 25.0), "heavy_turret_armour", Map.of(Stat.ARMOUR, 45.0), "turret_full_shield", Map.of(Stat.SHIELD, 80.0), "turret_barrel_shield", Map.of(Stat.SHIELD, 160.0),
                "turret_siege_bore", Map.of(Stat.DAMAGE, 5.0, Stat.FIRE_RATE, 1.65));
        for (var e : changed.entrySet()) {
            TurretSheet s = TurretCalculator.compute(iron(YOKE, LASER, e.getKey()));
            for (Stat stat : Stat.values()) is(h, s.get(stat), e.getValue().getOrDefault(stat, one.get(stat)), e.getKey() + ", " + stat);
            h.assertTrue(s.fullCircle() == e.getKey().equals("turret_drive"), "the full circle comes with the Drive (D732): " + e.getKey());
            h.assertTrue(s.shieldArc() == (e.getKey().equals("turret_full_shield") ? 360 : e.getKey().equals("turret_barrel_shield") ? 90 : 0), "what the shield covers (D725): " + e.getKey() + ", " + s.shieldArc());
            h.assertTrue(s.energy() == (e.getKey().equals("turret_siege_bore") ? 500 : 250), "a Siege Bore's shot takes twice the energy: " + e.getKey() + ", " + s.energy());
            h.assertTrue(s.carries() == 80 && s.weight() == 15 + WeaponData.partType(id(e.getKey())).turret().weight(), "the weight is the barrel's and the part's, the chassis weighs nothing: " + s.weight());
        }
        TurretSheet two = TurretCalculator.compute(iron(YOKE, LASER, LASER)), cannons = TurretCalculator.compute(iron(YOKE, CANNON, CANNON)), bored = TurretCalculator.compute(iron(YOKE, CANNON, "turret_siege_bore"));
        h.assertTrue(two.barrels() == 2 && two.energy() == 500 && cannons.rounds() == 2 && bored.rounds() == 2, "two barrels spend twice as much, and so does a Siege Bore");
        is(h, two.get(Stat.DAMAGE), 2, "two barrels leave each shot as it was");
        is(h, two.volley(), 4, "and fire two at once");
        is(h, two.damagePerSecond(), 12, "twice the damage a second");
        is(h, TurretCalculator.compute(iron(YOKE, LASER, "heavy_turret_armour")).afterArmour(20), 11, "heavy armour takes 45% off a hit of 20");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void the_core_the_metal_and_the_roll_raise_what_they_should(GameTestHelper h) {
        double[] tough = {1, 1.5, 2.25, 3.4, 5};
        TurretSheet plain = TurretCalculator.compute(iron(YOKE, LASER, "turret_barrel_shield"));
        for (int tier = 1; tier <= 5; tier++) {
            TurretSheet s = TurretCalculator.compute(build(tier, "iron", Rarity.NORMAL, YOKE, LASER, "turret_barrel_shield"));
            is(h, s.get(Stat.DAMAGE), 2 * WeaponsConfig.tierMultiplier(tier), "tier " + tier + " damage");
            is(h, s.get(Stat.HEALTH), 200 * tough[tier - 1], "tier " + tier + " health");
            is(h, s.get(Stat.SHIELD), 160 * tough[tier - 1], "tier " + tier + " shield");
            for (Stat same : new Stat[] {Stat.FIRE_RATE, Stat.TURN_RATE, Stat.RANGE, Stat.PIERCING, Stat.SPREAD}) is(h, s.get(same), plain.get(same), "a Core leaves " + same + " alone");
        }
        double[] band = {0, 8, 16, 26, 38};
        for (int b = 1; b <= 5; b++) {
            String metal = metalOf(b);
            double p = band[b - 1] / 100;
            TurretSheet s = TurretCalculator.compute(build(1, metal, Rarity.NORMAL, YOKE, LASER, "turret_feed", "turret_drive", "turret_full_shield"));
            is(h, s.get(Stat.DAMAGE), 2 * (1 + p), metal + " barrel's damage");
            is(h, s.get(Stat.RANGE), 32 * (1 + p), metal + " barrel's reach");
            is(h, s.get(Stat.HEALTH), 200 * (1 + p), metal + " chassis's health");
            is(h, s.get(Stat.SHIELD), 80 * (1 + p), metal + " shield");
            is(h, s.get(Stat.FIRE_RATE), 3 * (1 + 0.4 * (1 + p)), metal + " feed");
            is(h, s.get(Stat.TURN_RATE), 80 * (1 + 0.5 * (1 + p)), metal + " drive");
            h.assertTrue(!s.sheet().has(Stat.DURABILITY) && !s.sheet().has(Stat.HEAT_CAP), "a turret's metal adds no durability or heat: " + s.sheet());
            TurretSheet armoured = TurretCalculator.compute(new TurretSpec(TURRET, 1, List.of(part(YOKE, "iron", Rarity.NORMAL), part(LASER, "iron", Rarity.NORMAL), part("light_turret_armour", metal, Rarity.NORMAL))));
            is(h, armoured.get(Stat.HEALTH), 200 * (1 + p), "better armour metal adds health");
            is(h, armoured.get(Stat.ARMOUR), 25, "and takes no more off a hit");
        }
        // a roll makes what a part improves better and leaves its cost as it was
        double s = WeaponsConfig.rarityPartMultiplier(Rarity.S);
        h.assertTrue(s > 1, "an S part is better than a Normal one: " + s);
        TurretSheet bored = TurretCalculator.compute(new TurretSpec(TURRET, 1, List.of(part(YOKE, "iron", Rarity.NORMAL), part(LASER, "iron", Rarity.NORMAL), part("turret_siege_bore", "iron", Rarity.S))));
        is(h, bored.get(Stat.DAMAGE), 2 * (1 + 1.5 * s), "an S Siege Bore's gain in damage");
        is(h, bored.get(Stat.FIRE_RATE), 1.65, "its loss of rate is no more for the roll");
        // two barrels of different metals count as their mean
        TurretSheet mixed = TurretCalculator.compute(new TurretSpec(TURRET, 1, List.of(part(YOKE, "iron", Rarity.NORMAL), part(LASER, "iron", Rarity.NORMAL), part(LASER, metalOf(5), Rarity.NORMAL))));
        is(h, mixed.get(Stat.DAMAGE), 2 * 1.19, "an iron barrel and one 38% better");
        is(h, mixed.volley(), 2 * 2 * 1.19, "fired together");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void damage_stops_at_four_times_the_plain_builds_and_reach_at_48(GameTestHelper h) {
        String best = metalOf(5);
        for (String[] types : new String[][] {{MANTIS, LASER, "turret_siege_bore"}, {MANTIS, "turret_focused_autocannon_barrel", "turret_siege_bore"}}) {
            TurretSheet top = TurretCalculator.compute(build(5, best, Rarity.S, types)), plain = TurretCalculator.compute(iron(types));
            is(h, top.get(Stat.DAMAGE), 4 * plain.get(Stat.DAMAGE), "the best " + String.join(" + ", types));
        }
        // short of that limit, every better roll on the best barrels is more damage
        for (String[] types : new String[][] {{YOKE, LASER}, {MANTIS, LASER}, {MANTIS, CANNON, CANNON}, {MANTIS, "turret_scatter_autocannon_barrel"}}) {
            double was = 3 * TurretCalculator.compute(iron(types)).get(Stat.DAMAGE);
            for (Rarity roll : Rarity.values()) {
                double damage = TurretCalculator.compute(build(5, best, roll, types)).get(Stat.DAMAGE);
                h.assertTrue(roll == Rarity.NORMAL || damage > was, roll + " on " + String.join(" + ", types) + " hits harder than the roll below it: " + damage + ", " + was);
                was = damage;
            }
        }
        TurretSheet far = TurretCalculator.compute(build(1, best, Rarity.NORMAL, YOKE, "turret_focused_laser_barrel", "turret_sensor"));
        is(h, far.get(Stat.RANGE), 48, "32 blocks, 58% further and a Sensor stop at 48");
        // what a datapack or config can break is held too: a share is never the whole of a hit
        h.assertTrue(TurretCalculator.MOST_ARMOUR < 100 && far.get(Stat.PIERCING) <= WeaponsConfig.PIERCING_CAP.get(), "armour and piercing are never the whole of a hit");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void a_siege_bore_hits_harder_than_two_barrels_and_never_does_more_over_time(GameTestHelper h) {
        for (String barrel : new String[] {LASER, CANNON, "turret_focused_laser_barrel", "turret_scatter_autocannon_barrel"}) for (int tier = 1; tier <= 5; tier++) for (int band = 1; band <= 5; band++) for (Rarity roll : Rarity.values()) {
            String metal = metalOf(band), where = barrel + ", tier " + tier + ", " + metal + ", " + roll;
            TurretSheet two = TurretCalculator.compute(build(tier, metal, roll, YOKE, barrel, barrel)), bore = TurretCalculator.compute(build(tier, metal, roll, YOKE, barrel, "turret_siege_bore"));
            h.assertTrue(bore.volley() > two.volley(), where + ": one heavy shot beats both barrels' (" + bore.volley() + ", " + two.volley() + ")");
            h.assertTrue(bore.damagePerSecond() < two.damagePerSecond(), where + ": two barrels do more over time (" + bore.damagePerSecond() + ", " + two.damagePerSecond() + ")");
        }
        h.succeed();
    }

    private static void refused(GameTestHelper h, TurretSpec spec, String why) {
        List<String> problems = TurretValidation.problems(spec);
        h.assertTrue(problems.equals(List.of(why)), "refused only because \"" + why + "\": " + problems);
        h.assertTrue(!TurretValidation.isValid(spec), "and so no turret");
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void only_a_whole_build_the_chassis_can_carry_is_a_turret(GameTestHelper h) {
        for (TurretSpec good : List.of(iron(YOKE, LASER), iron(MANTIS, CANNON, CANNON), iron(MANTIS, LASER, "turret_siege_bore", "turret_barrel_shield"), iron(YOKE, LASER, LASER, "heavy_turret_armour", "turret_full_shield"),
                build(5, "illyrium", Rarity.S, MANTIS, LASER, "turret_feed", "turret_drive", "turret_sensor", "light_turret_armour"), iron(MANTIS, LASER, "turret_full_shield")))
            h.assertTrue(TurretValidation.problems(good).isEmpty(), "a good build: " + TurretValidation.problems(good));
        refused(h, iron(LASER), "It needs a chassis.");
        refused(h, iron(YOKE), "It needs a barrel.");
        refused(h, iron(YOKE, LASER, LASER, LASER), "It takes 2 barrels at most, not 3.");
        refused(h, iron(YOKE, LASER, CANNON), "Its barrels must be of one sort.");
        refused(h, iron(YOKE, LASER, "turret_focused_laser_barrel"), "Its barrels must be of one sort.");
        refused(h, iron(YOKE, LASER, LASER, "turret_siege_bore"), "A Siege Bore takes the second barrel's place.");
        refused(h, iron(YOKE, LASER, "turret_full_shield", "turret_barrel_shield"), "Two parts fill the shield slot.");
        refused(h, iron(YOKE, LASER, "turret_feed", "turret_feed"), "Two parts fill the feed slot.");
        refused(h, iron(YOKE, YOKE, LASER), "Two parts fill the chassis slot.");
        refused(h, iron(MANTIS, LASER, "heavy_turret_armour"), "'heavy turret armour' does not fit a light turret chassis.");
        // the weight: 55 is carried and 56 is not
        h.assertTrue(TurretValidation.isValid(iron(MANTIS, LASER, LASER, "turret_feed", "turret_drive", "turret_sensor")) && TurretCalculator.weight(iron(MANTIS, LASER, LASER, "turret_feed", "turret_drive", "turret_sensor")) == 54, "54 on a Mantis");
        refused(h, iron(MANTIS, LASER, LASER, "turret_barrel_shield", "turret_feed"), "Too heavy: its parts weigh 56 and the chassis carries 55.");
        h.assertTrue(TurretValidation.isValid(iron(YOKE, LASER, LASER, "turret_full_shield", "heavy_turret_armour")) && TurretCalculator.weight(iron(YOKE, LASER, LASER, "turret_full_shield", "heavy_turret_armour")) == 80, "a Yoke carries the whole 80");
        refused(h, iron(YOKE, LASER, LASER, "turret_full_shield", "heavy_turret_armour", "turret_sensor"), "Too heavy: its parts weigh 86 and the chassis carries 80.");
        // the Core, the metals and ids a server does not know
        refused(h, build(0, "iron", Rarity.NORMAL, YOKE, LASER), "Core tier 0 does not exist (1 to " + WeaponsConfig.tiers() + ").");
        refused(h, build(WeaponsConfig.tiers() + 1, "iron", Rarity.NORMAL, YOKE, LASER), "Core tier " + (WeaponsConfig.tiers() + 1) + " does not exist (1 to " + WeaponsConfig.tiers() + ").");
        refused(h, new TurretSpec(TURRET, 1, List.of(part(YOKE, "iron", Rarity.NORMAL), part(LASER, "diamond", Rarity.NORMAL))), "A turret barrel cannot be made of diamond.");
        refused(h, new TurretSpec(TURRET, 1, List.of(part(YOKE, "iron", Rarity.NORMAL), part(LASER, "nothing", Rarity.NORMAL))), "No material 'bsp_weapons:nothing'.");
        refused(h, new TurretSpec(id("nothing"), 1, iron(YOKE, LASER).parts()), "No turret pattern 'bsp_weapons:nothing'.");
        List<PartSpec> odd = new ArrayList<>(iron(YOKE, LASER).parts());
        odd.add(new PartSpec(PartKind.FEED, id("nothing"), id("iron"), Rarity.NORMAL));
        refused(h, new TurretSpec(TURRET, 1, odd), "No part type 'bsp_weapons:nothing'.");
        odd.set(2, new PartSpec(PartKind.FEED, id("turret_drive"), id("iron"), Rarity.NORMAL));
        refused(h, new TurretSpec(TURRET, 1, odd), "'bsp_weapons:turret_drive' does not go in the feed slot.");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void a_turrets_parts_and_a_guns_never_mix(GameTestHelper h) {
        List<PartSpec> withScope = new ArrayList<>(iron(YOKE, LASER).parts());
        withScope.add(part("scope", "diamond", Rarity.NORMAL));
        refused(h, new TurretSpec(TURRET, 1, withScope), "An optic is a weapon's part, not a turret's.");
        for (PartItem item : ModItems.PARTS.stream().map(r -> r.get()).filter(p -> p.kind().turret()).toList()) {
            ItemStack stack = item.of(id("iron"), Rarity.NORMAL);
            for (int slot = 0; slot < Assembly.SLOTS; slot++) h.assertTrue(!Assembly.fits(slot, stack), item.typeId() + " does not go in the Weapon Assembler's slot " + slot);
            h.assertTrue(Assembly.slotFor(item.kind()) == -1, item.kind() + " has no slot there");
            for (ResourceLocation gun : WeaponData.patterns().keySet()) h.assertTrue(!WeaponData.partType(item.typeId()).allowedOn(gun), item.typeId() + " fits no " + gun);
        }
        WeaponSpec forged = new WeaponSpec(id("laser_pistol"), 1, List.of(part(LASER, "iron", Rarity.NORMAL)), Rarity.NORMAL, List.of());
        h.assertTrue(!Validation.problems(forged).isEmpty(), "a pistol with a turret's barrel is refused");
        ItemStack engram = new ItemStack(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get());
        for (int slot = 0; slot < Assembly.SLOTS; slot++) h.assertTrue(!Assembly.fits(slot, engram), "nor does the turret's Engram go in slot " + slot);
        h.assertTrue(engram.getMaxStackSize() == 1 && ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get().turret().equals(TURRET) && WeaponData.turret(TURRET) != null, "the Engram names a turret this server has");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void a_build_is_remembered_by_its_parts_and_a_forged_tag_is_refused(GameTestHelper h) {
        TurretSpec spec = new TurretSpec(TURRET, 3, List.of(part(YOKE, "tetrium", Rarity.RARE), part(LASER, "iron", Rarity.S), part(LASER, "illyrium", Rarity.EPIC), part("turret_full_shield", "iron", Rarity.NORMAL)));
        h.assertTrue(TurretSpec.fromTag(spec.toTag()).equals(spec), "the tag gives the same build back: " + TurretSpec.fromTag(spec.toTag()));
        h.assertTrue(spec.toTag().getAllKeys().equals(Set.of("Pattern", "Core", "Parts")), "and holds no figure: " + spec.toTag().getAllKeys());
        String[] many = new String[200];
        java.util.Arrays.fill(many, "turret_feed");
        many[0] = YOKE;
        many[1] = LASER;
        TurretSpec read = TurretSpec.fromTag(iron(many).toTag());
        h.assertTrue(read.parts().size() == TurretSpec.MAX_PARTS + 1, "a list of 200 parts is cut short as it is read: " + read.parts().size());
        refused(h, read, "Too many parts: 16 at most.");
        h.assertTrue(!TurretValidation.isValid(TurretSpec.fromTag(new net.minecraft.nbt.CompoundTag())), "an empty tag is no turret");
        TurretCalculator.compute(TurretSpec.fromTag(new net.minecraft.nbt.CompoundTag())); // and working out its figures does not throw
        h.succeed();
    }

    private static ItemStack made(GameTestHelper h, Job job, ItemStack material, ItemStack extra) {
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        h.assertTrue(Fabricating.fits(Fabricating.MATERIAL, material) && (extra.isEmpty() || Fabricating.fits(Fabricating.EXTRA, extra)), job + ": its inputs go in their slots");
        inv.setStackInSlot(Fabricating.MATERIAL, material);
        inv.setStackInSlot(Fabricating.EXTRA, extra);
        Fabrication state = new Fabrication();
        Component why = Fabricating.make(job, inv, new MachineEnergy(20000, 1000, 20000), state, h.getLevel(), h.getLevel().random);
        h.assertTrue(why == null, job + " starts: " + (why == null ? "" : key(why)));
        for (int i = 0; i < Fabricating.ticks(); i++) Fabricating.tick(state, inv);
        h.assertTrue(inv.getStackInSlot(Fabricating.MATERIAL).isEmpty() && inv.getStackInSlot(Fabricating.EXTRA).isEmpty(), job + " uses exactly what it asks for");
        return inv.getStackInSlot(Fabricating.OUT);
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void the_fabricator_makes_the_parts_the_engram_and_the_rounds(GameTestHelper h) {
        for (PartType t : WeaponData.partTypes().values()) {
            if (!t.kind().turret()) continue;
            ItemStack out = made(h, Job.part(t.id()), new ItemStack(Items.IRON_INGOT, t.cost()), t.extra().stacks().get(0));
            h.assertTrue(PartItem.specOf(out) != null && PartItem.specOf(out).equals(new PartSpec(t.kind(), t.id(), id("iron"), Rarity.NORMAL)), t.id() + " of iron: " + PartItem.specOf(out));
        }
        ItemStackHandler gem = new ItemStackHandler(Fabricating.SLOTS);
        gem.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.DIAMOND, 8));
        Fabrication idle = new Fabrication();
        h.assertTrue(Fabricating.make(Job.part(id(YOKE)), gem, new MachineEnergy(20000, 1000, 20000), idle, h.getLevel(), h.getLevel().random) != null && !idle.working(), "no turret part is made of a gem");
        ItemStack magnatite = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "magnatite_ingot")), 6);
        ItemStack engram = made(h, Job.recipe(id("anti_personnel_turret_engram")), magnatite, new ItemStack(ModItems.BLANK_ENGRAM.get()));
        h.assertTrue(engram.is(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get()) && engram.getCount() == 1, "six Magnatite and a Blank Engram make the turret's Engram: " + engram);
        ItemStack rounds = made(h, Job.recipe(id("turret_round")), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GUNPOWDER));
        h.assertTrue(rounds.is(ModItems.TURRET_ROUND.get()) && rounds.getCount() == 16 && rounds.getMaxStackSize() == 64, "an iron ingot and a gunpowder make sixteen Turret Rounds: " + rounds);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void the_client_is_told_of_the_turrets_and_their_parts(GameTestHelper h) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        h.assertTrue(buf.readableBytes() < 64 * 1024, "the packet stays small: " + buf.readableBytes());
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        h.assertTrue(buf.readableBytes() == 0, "and is read to its end");
        for (PartType t : WeaponData.partTypes().values()) h.assertTrue(java.util.Objects.equals(t.turret(), read.partTypes().get(t.id()).turret()), t.id() + " arrives with its weight and uses: " + read.partTypes().get(t.id()).turret());
        for (WeaponMaterial m : WeaponData.materials().values()) h.assertTrue(read.materials().get(m.id()).kinds().equals(m.kinds()), m.id() + " arrives with every kind it is made into: " + read.materials().get(m.id()).kinds());
        TurretPattern a = WeaponData.turret(TURRET), b = read.turrets().get(TURRET);
        h.assertTrue(b != null && b.barrels() == 2 && b.damageCap() == a.damageCap() && b.rangeCap() == a.rangeCap() && b.toughness().equals(a.toughness()) && b.base().get(Stat.SPREAD) == 1.5, "the turret arrives whole: " + b);
        h.succeed();
    }

    private static boolean throwsBad(Runnable r) {
        try {
            r.run();
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void a_data_file_with_figures_no_turret_can_have_is_refused(GameTestHelper h) {
        TurretTraits fine = new TurretTraits(15, 0, Set.of(), 250, 0, 1, 0, false, 1);
        h.assertTrue(throwsBad(() -> new TurretTraits(-1, 0, Set.of(), 0, 0, 1, 0, false, 1)) && throwsBad(() -> new TurretTraits(0, -1, Set.of(), 0, 0, 1, 0, false, 1)) && throwsBad(() -> new TurretTraits(0, 0, Set.of(), -1, 0, 1, 0, false, 1))
                && throwsBad(() -> new TurretTraits(0, 0, Set.of(), 0, -1, 1, 0, false, 1)) && throwsBad(() -> new TurretTraits(0, 0, Set.of(), 0, 0, 0, 0, false, 1)) && throwsBad(() -> new TurretTraits(0, 0, Set.of(), 0, 0, 1, 361, false, 1))
                && throwsBad(() -> new TurretTraits(0, 0, Set.of(), 0, 0, 1, 0, false, 0)) && throwsBad(() -> new TurretTraits(0, 0, Set.of(), 0, 0, 1, 0, false, 17)), "a weight, a use, an arc or a count of bolts out of bounds");
        h.assertTrue(throwsBad(() -> new PartType(id("x"), PartKind.FEED, Modifiers.NONE, Set.of(), null, 1, 0, 0, null)), "a turret's part with no weight is refused");
        h.assertTrue(throwsBad(() -> new PartType(id("x"), PartKind.BARREL, Modifiers.NONE, Set.of(), null, 1, 0, 0, fine)), "and a gun's part with one");
        Sheet base = new Sheet();
        h.assertTrue(throwsBad(() -> new TurretPattern(id("x"), base, 0, 3, 48, List.of(1.0))) && throwsBad(() -> new TurretPattern(id("x"), base, 2, 0.5, 48, List.of(1.0))) && throwsBad(() -> new TurretPattern(id("x"), base, 2, 3, 0, List.of(1.0)))
                && throwsBad(() -> new TurretPattern(id("x"), base, 2, 3, 48, List.of())) && throwsBad(() -> new TurretPattern(id("x"), base, 2, 3, 48, List.of(0.0))), "and a turret with no barrel, cap, reach or health");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void a_parts_tooltip_tells_its_weight_and_what_it_does(GameTestHelper h) {
        Map<String, List<String>> want = Map.of(
                YOKE, List.of("stat.bsp_weapons.health", "stat.bsp_weapons.turn_rate", "tooltip.bsp_weapons.turret_carries"),
                LASER, List.of("stat.bsp_weapons.damage", "tooltip.bsp_weapons.turret_energy", "tooltip.bsp_weapons.turret_weight"),
                CANNON, List.of("tooltip.bsp_weapons.turret_rounds", "tooltip.bsp_weapons.turret_weight"),
                "turret_siege_bore", List.of("tooltip.bsp_weapons.turret_uses", "tooltip.bsp_weapons.turret_bore"),
                "turret_drive", List.of("tooltip.bsp_weapons.turret_full_circle"),
                "heavy_turret_armour", List.of("stat.bsp_weapons.armour", "tooltip.bsp_weapons.turret_only"),
                "turret_full_shield", List.of("stat.bsp_weapons.shield", "tooltip.bsp_weapons.turret_all_round"),
                "turret_barrel_shield", List.of("tooltip.bsp_weapons.turret_front"));
        for (var e : want.entrySet()) {
            PartItem item = ModItems.part(id(e.getKey()));
            List<Component> lines = new ArrayList<>();
            item.appendHoverText(item.of(id("iron"), Rarity.NORMAL), null, lines, TooltipFlag.Default.NORMAL);
            List<String> keys = lines.stream().map(TurretPartGameTests::key).toList();
            h.assertTrue(keys.containsAll(e.getValue()), e.getKey() + " tells " + e.getValue() + ": " + keys);
            h.assertTrue(!keys.contains("stat.bsp_weapons.durability") && !keys.contains("stat.bsp_weapons.heat_cap"), e.getKey() + " has no durability or heat to tell of: " + keys);
        }
        h.succeed();
    }

    /** A mesh's faces, those of its metal and those of its cells. */
    private static int[] mesh(GameTestHelper h, String model) {
        String at = "/assets/" + BspWeapons.MODID + "/" + model.substring(model.indexOf(':') + 1);
        try (var in = TurretPartGameTests.class.getResourceAsStream(at); var with = TurretPartGameTests.class.getResourceAsStream(at.substring(0, at.lastIndexOf('/')) + "/siege_items.mtl")) {
            h.assertTrue(in != null && with != null, model + " is there, and its materials");
            String known = new String(with.readAllBytes(), StandardCharsets.UTF_8), now = "";
            int[] n = new int[3];
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                if (line.startsWith("usemtl ")) {
                    now = line.substring(7).trim();
                    h.assertTrue(known.contains("newmtl " + now + "\n"), model + " draws no face without its material: " + now);
                }
                if (!line.startsWith("f ")) continue;
                n[0]++;
                if (now.equals("metal")) n[1]++;
                if (now.equals("cell")) n[2]++;
            }
            return n;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonObject model(GameTestHelper h, String item) {
        try (var in = TurretPartGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/" + item + ".json")) {
            h.assertTrue(in != null, item + " has its model");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void every_turret_item_is_drawn_in_its_own_shape_with_the_metal_as_an_inlay(GameTestHelper h) {
        Set<String> parts = new TreeSet<>();
        for (PartType t : WeaponData.partTypes().values()) if (t.kind().turret()) parts.add(t.id().getPath());
        h.assertTrue(parts.size() == 32, "sixteen parts of the small turret and sixteen of the Siege turret: " + parts);
        Set<String> items = new TreeSet<>(parts), glowing = new TreeSet<>();
        items.addAll(List.of("turret_round", "anti_personnel_turret_engram", "siege_shell", "siege_turret_engram"));
        Map<String, String> shapes = new HashMap<>();
        for (String item : items) {
            JsonObject model = model(h, item), textures = model.getAsJsonObject("textures");
            boolean mesh = model.has("loader"); // a Siege turret's parts are meshes, and their materials say what takes which colour
            int[] of = mesh ? mesh(h, model.get("model").getAsString()) : null;
            for (var texture : textures.entrySet()) {
                String name = texture.getValue().getAsString();
                h.assertTrue(name.startsWith("bsp_weapons:item/") && TurretPartGameTests.class.getResource("/assets/" + BspWeapons.MODID + "/textures/item/" + name.substring(17) + ".png") != null, item + "'s texture is there: " + name);
            }
            int faces = mesh ? of[0] : 0, inlay = mesh ? of[1] : 0, cells = mesh ? of[2] : 0;
            if (!mesh) for (JsonElement e : model.getAsJsonArray("elements")) for (var face : e.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                JsonObject f = face.getValue().getAsJsonObject();
                h.assertTrue(textures.has(f.get("texture").getAsString().substring(1)), item + " draws no face without its texture: " + f);
                int tint = f.has("tintindex") ? f.get("tintindex").getAsInt() : -1;
                h.assertTrue(tint >= -1 && tint <= 1, item + " asks for no other colour: " + tint);
                faces++;
                if (tint == 0) inlay++;
                if (tint == 1) cells++;
            }
            h.assertTrue(faces > 0 && faces <= (mesh ? 1200 : 900), item + " draws few enough faces for a full chest of them: " + faces);
            boolean part = parts.contains(item);
            h.assertTrue(part ? inlay > 0 && inlay * (mesh ? 2 : 5) < faces : inlay == 0 && cells == 0, item + (part ? " shows its metal, and only as an inlay: " : " is made of no metal of the player's: ") + inlay + " of " + faces);
            if (cells > 0) glowing.add(item);
            String same = shapes.put(model.get(mesh ? "model" : "elements").toString(), item);
            h.assertTrue(same == null, item + " does not look like " + same);
        }
        h.assertTrue(glowing.containsAll(List.of("turret_laser_barrel", "turret_focused_laser_barrel", "turret_scatter_laser_barrel", "turret_full_shield", "turret_barrel_shield", "heavy_turret_chassis", "light_turret_chassis")), "the lasers, shields and chassis have cells that glow: " + glowing);
        h.assertTrue(!glowing.contains("turret_autocannon_barrel") && !glowing.contains("turret_focused_autocannon_barrel") && !glowing.contains("turret_scatter_autocannon_barrel"), "a barrel that fires rounds has none: " + glowing);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_parts")
    public void a_turret_parts_cells_glow_in_its_metals_hue(GameTestHelper h) {
        PartItem barrel = ModItems.part(id(LASER));
        for (WeaponMaterial m : WeaponData.materials().values()) {
            if (!m.kinds().contains(PartKind.TURRET_BARREL)) continue;
            ItemStack stack = barrel.of(m.id(), Rarity.NORMAL);
            int metal = PartItem.colourOf(stack), glow = PartItem.glowOf(stack);
            float[] a = java.awt.Color.RGBtoHSB(metal >> 16 & 255, metal >> 8 & 255, metal & 255, null), b = java.awt.Color.RGBtoHSB(glow >> 16 & 255, glow >> 8 & 255, glow & 255, null);
            int light = Math.max(glow >> 16 & 255, Math.max(glow >> 8 & 255, glow & 255)) + Math.min(glow >> 16 & 255, Math.min(glow >> 8 & 255, glow & 255));
            h.assertTrue(metal == m.colour() && Math.abs(light - 0.72 * 510) <= 2, m.id() + "'s glow is bright whatever its metal's shade: " + Integer.toHexString(glow));
            float turn = Math.abs(a[0] - b[0]);
            h.assertTrue(a[1] < 0.05 || Math.min(turn, 1 - turn) < 0.02, m.id() + "'s glow has its metal's hue: " + Integer.toHexString(metal) + " and " + Integer.toHexString(glow));
        }
        ItemStack iron = barrel.of(id("iron"), Rarity.NORMAL), copper = barrel.of(id("copper"), Rarity.NORMAL);
        int grey = PartItem.glowOf(iron), warm = PartItem.glowOf(copper);
        h.assertTrue(grey == 0xB8B8B8, "a grey metal glows pale grey, not in a colour: " + Integer.toHexString(grey));
        h.assertTrue((warm >> 16 & 255) - (warm & 255) >= 100, "a coloured one plainly in its own: " + Integer.toHexString(warm));
        h.succeed();
    }
}
