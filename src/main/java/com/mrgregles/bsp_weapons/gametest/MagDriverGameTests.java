package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.FabricatingRecipe;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.SlugEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.util.List;

/**
 * The Mag Driver as data and an item (D321 to D352): its class and sheet, how its Damage grows, its two barrels, the
 * rounds its stock adds, its Engram, and its own way of firing through the item: the early shot, the push, no
 * sprinting, and hits dealt as its own kind of damage. Its look is the client's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MagDriverGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation DRIVER = id("mag_driver"), LANCE = id("longshot_lance"), RIFLE = id("pulse_repeater_rifle"), PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static WeaponSpec spec(int tier, String barrel, String barrelMetal, Rarity barrelRoll, String stockMetal, Rarity roll) {
        return new WeaponSpec(DRIVER, tier, List.of(
                new PartSpec(PartKind.BARREL, id(barrel), id(barrelMetal), barrelRoll),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), id(stockMetal), Rarity.NORMAL)), roll, List.of());
    }

    private static WeaponSpec plain(int tier) {
        return spec(tier, "focused_barrel", "iron", Rarity.NORMAL, "iron", Rarity.NORMAL);
    }

    static ItemStack driver() {
        return ModItems.weapon(DRIVER).of(plain(1));
    }

    private static ServerPlayer shooter(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f); // along +x
        return p;
    }

    private static List<LaserBoltEntity> shotsOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(160)).stream().filter(b -> b.getOwner() == p).toList();
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    private static JsonObject modifier(GameTestHelper h, String name) throws Exception {
        var resource = h.getLevel().getServer().getResourceManager().getResource(new ResourceLocation(BspWeapons.MODID, "loot_modifiers/" + name + ".json"));
        try (var reader = new InputStreamReader(resource.orElseThrow().open())) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @GameTest(template = EMPTY, batch = "mag_driver")
    public void the_mag_driver_is_a_class_with_its_sheet_its_item_its_engram_and_its_loot(GameTestHelper h) throws Exception {
        Pattern p = WeaponData.pattern(DRIVER);
        h.assertTrue(p != null && p.kind() == WeaponKind.PROJECTILE && p.slots().equals(List.of(PartKind.BARREL, PartKind.CELL, PartKind.GRIP, PartKind.OPTIC, PartKind.STOCK)), "a projectile weapon of five slots");
        Sheet b = p.base();
        h.assertTrue(b.get(Stat.DAMAGE) == 20 && b.get(Stat.PIERCING) == 50 && b.get(Stat.RANGE) == 80 && b.get(Stat.FIRE_RATE) == 0.67 && b.get(Stat.CHARGE_TIME) == 0.8 && b.get(Stat.CAPACITY) == 8 && b.get(Stat.SPREAD) == 0.6
                && b.get(Stat.ZOOM) == 1 && b.get(Stat.HEAT_CAP) == 80 && b.get(Stat.BLOCK_DAMAGE) == 14 && b.get(Stat.RECHARGE) == 80 && b.get(Stat.DURABILITY) == 350, "the sheet as decided (D326, D343): " + b);
        h.assertTrue(p.shotHeat() == 25 && p.shotWear() == 2 && p.damageGrowth() == 0.4 && p.hipSpread() == 1 && id("heavy_slug").equals(p.round()) && !p.automatic(), "25 heat and two points a shot, two fifths of the usual growth, Heavy Slugs, no hip penalty");
        h.assertTrue(p.through() == 3 && p.passLoss() == 0.25 && p.earlyShot() == 0.5 && p.shove() == 1 && p.kick() == 0.5 && p.noSprint() && id("rail").equals(p.damageType()) && p.stockRounds() == 1, "through three at a quarter each, an early shot from half, a block of shove, half a block of kick, no sprinting, its own damage, a round a band");
        h.assertTrue(ModItems.WEAPONS[3].equals("mag_driver") && ModItems.weapon(DRIVER) != null && ModItems.weapon(DRIVER).pattern().equals(DRIVER) && EngramItem.patternOf(new ItemStack(ModItems.ENGRAMS.get(3).get())) == p, "it is an item and its Engram names it");
        h.assertTrue(Firing.roundOf(driver()) == ModItems.HEAVY_SLUG.get() && Validation.isValid(plain(1)) && Firing.cooldownTicks(SheetCalculator.compute(plain(1))) == 30, "it loads Heavy Slugs and waits a second and a half between shots");
        // its Engram's recipe and loot (D331)
        h.assertTrue(Need.ofTag("forge:ingots/charged_magnatite", 8).equals(p.signature()), "written with eight Charged Magnatite: " + p.signature());
        FabricatingRecipe engram = Fabricating.recipe(h.getLevel(), id("mag_driver_engram"));
        h.assertTrue(engram != null && engram.kind().equals(FabricatingRecipe.ENGRAM) && Need.ofTag("forge:ingots/charged_magnatite", 8).equals(engram.material()) && Need.ofItem("bsp_weapons:blank_engram", 1).equals(engram.extra())
                && engram.result().is(ModItems.ENGRAMS.get(3).get()), "its Engram's recipe: eight Charged Magnatite and a Blank Engram");
        JsonObject common = modifier(h, "engrams_common"), rare = modifier(h, "engrams_rare");
        int at = -1, lance = -1;
        for (int i = 0; i < common.getAsJsonArray("engrams").size(); i++) {
            String e = common.getAsJsonArray("engrams").get(i).getAsString();
            if (e.equals("bsp_weapons:mag_driver_engram")) at = i;
            if (e.equals("bsp_weapons:longshot_lance_engram")) lance = i;
        }
        // drawn, not only written: of 2,500 engrams from the rare rule about a ninth are the Mag Driver's and as many the Lance's
        try (java.io.Reader reader = h.getLevel().getServer().getResourceManager().getResourceOrThrow(new ResourceLocation(BspWeapons.MODID, "loot_modifiers/engrams_rare.json")).openAsReader()) {
            var loaded = (com.mrgregles.bsp_weapons.loot.EngramLootModifier) net.minecraftforge.common.loot.IGlobalLootModifier.DIRECT_CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, net.minecraft.util.GsonHelper.parse(reader)).getOrThrow(false, why -> { });
            int drivers = 0, lances = 0, arcs = 0;
            net.minecraft.util.RandomSource drawn = net.minecraft.util.RandomSource.create(5113L); // seeded, so the draw is the same every run
            for (int i = 0; i < 2500; i++) {
                ItemStack one = loaded.roll(drawn, 1.0);
                if (one.is(ModItems.ENGRAMS.get(3).get())) drivers++;
                else if (one.is(ModItems.ENGRAMS.get(2).get())) lances++;
                else if (one.is(ModItems.ENGRAMS.get(4).get())) arcs++;
            }
            h.assertTrue(drivers > 215 && drivers < 340 && lances > 215 && lances < 340 && arcs > 215 && arcs < 340, "a ninth each of the rare chests' engrams, the Arc Disruptor's too (the pistol's counts twice, the Siege Launcher's and both grenades' once): " + drivers + ", " + lances + " and " + arcs);
        }
        h.assertTrue(at >= 0 && common.getAsJsonArray("weights").get(at).getAsInt() == 0 && rare.getAsJsonArray("engrams").get(at).getAsString().equals("bsp_weapons:mag_driver_engram")
                && rare.getAsJsonArray("weights").get(at).getAsInt() == rare.getAsJsonArray("weights").get(lance).getAsInt(), "ordinary chests never hold its Engram; the rare ones do, at the Lance's weight: " + common.getAsJsonArray("weights") + " and " + rare.getAsJsonArray("weights"));
        // what fits it (D328, D349)
        for (String own : List.of("breach_head", "skewer_head")) {
            var type = WeaponData.partType(id(own));
            h.assertTrue(type != null && type.kind() == PartKind.BARREL && type.allowedOn(DRIVER) && !type.allowedOn(LANCE) && !type.allowedOn(RIFLE) && !type.allowedOn(PISTOL) && ModItems.part(id(own)) != null, own + " is a barrel for the Mag Driver only, and an item");
        }
        for (String any : List.of("focused_barrel", "scatter_barrel", "thermal_barrel", "pulse_barrel", "longshot_rails", "snap_rails", "long_scope", "scope", "iron_sight", "holo_sight", "compact_stock", "skeleton_stock", "braced_stock", "magazine"))
            h.assertTrue(WeaponData.partType(id(any)).allowedOn(DRIVER), any + " fits it too");
        h.assertTrue(!WeaponData.partType(id("longshot_rails")).allowedOn(RIFLE) && WeaponData.partType(id("longshot_rails")).allowedOn(LANCE), "the Lance's rails still fit no rifle");
        h.assertTrue(WeaponData.partType(id("skewer_head")).through() == 1 && WeaponData.partType(id("breach_head")).through() == 0 && WeaponData.partType(id("focused_barrel")).through() == 0, "only the Skewer Head adds a target");
        // what clients are told
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        Pattern told = read.patterns().get(DRIVER);
        h.assertTrue(told.through() == 3 && told.earlyShot() == 0.5 && told.noSprint() && told.shoulder() && !read.patterns().get(LANCE).shoulder() && id("rail").equals(told.damageType()) && told.stockRounds() == 1 && told.damageGrowth() == 0.4 && read.partTypes().get(id("skewer_head")).through() == 1
                && read.patterns().get(LANCE).damageType() == null && read.patterns().get(LANCE).stockRounds() == 0, "the packet carries its figures, and the Skewer Head's");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "mag_driver")
    public void its_damage_grows_from_20_to_about_48_its_barrels_and_its_stock_change_the_sheet(GameTestHelper h) {
        double tier1 = SheetCalculator.compute(plain(1)).get(Stat.DAMAGE), tier5 = SheetCalculator.compute(plain(5)).get(Stat.DAMAGE);
        double designed = SheetCalculator.compute(spec(5, "focused_barrel", "unobtainium", Rarity.S, "iron", Rarity.S)).get(Stat.DAMAGE);
        double lanceTop = SheetCalculator.compute(new WeaponSpec(LANCE, 5, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("unobtainium"), Rarity.S), new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.S, List.of())).get(Stat.DAMAGE);
        String figures = "Tier I plain " + tier1 + ", Tier V plain " + tier5 + ", the decided top " + designed + ", the Lance's " + lanceTop;
        h.assertTrue(Math.abs(tier1 - 20) < 0.01, "Tier I with plain parts is the base 20: " + figures);
        h.assertTrue(Math.abs(tier5 - 30.4) < 0.3, "Tier V with plain parts is about 30: " + figures);
        h.assertTrue(Math.abs(designed - 47.7) < 0.5 && designed < lanceTop, "Tier V with a band-5 barrel and S rolls is about 48, under the Lance's 50 (D343): " + figures);
        // the ceiling (D361): no barrel, cell, metal or roll takes it past 48 before chips; a chip then acts on the result
        double top = 0;
        String best = "";
        for (String barrel : List.of("focused_barrel", "scatter_barrel", "thermal_barrel", "pulse_barrel", "longshot_rails", "skewer_head")) {
            for (WeaponMaterial m : WeaponData.materials().values()) {
                if (m.band() != 5 || !m.id().getNamespace().equals(BspWeapons.MODID)) continue;
                WeaponSpec s = new WeaponSpec(DRIVER, 5, List.of(
                        new PartSpec(PartKind.BARREL, id(barrel), m.id(), Rarity.S), new PartSpec(PartKind.CELL, id("overcharge_cell"), id("iron"), Rarity.S),
                        new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                        new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.S, List.of());
                if (!Validation.isValid(s)) continue;
                double d = SheetCalculator.compute(s).get(Stat.DAMAGE);
                if (d > top) { top = d; best = barrel + " of " + m.id().getPath(); }
            }
        }
        h.assertTrue(WeaponData.pattern(DRIVER).damageCap() == 48 && WeaponData.pattern(LANCE).damageCap() == 50 && WeaponData.pattern(PISTOL).damageCap() == 0 && near(top, 48), "the strongest build stops at 48: " + top + " (" + best + ")");
        WeaponSpec capped = new WeaponSpec(DRIVER, 5, List.of(
                new PartSpec(PartKind.BARREL, id("scatter_barrel"), id("unobtainium"), Rarity.S), new PartSpec(PartKind.CELL, id("overcharge_cell"), id("iron"), Rarity.S),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.S, List.of(new com.mrgregles.bsp_weapons.parts.FittedChip(id("overcharge"), Rarity.NORMAL, 8)));
        h.assertTrue(Validation.isValid(capped) && Math.abs(SheetCalculator.compute(capped).get(Stat.DAMAGE) - 48 * 1.2) < 0.01, "an Overcharge chip adds its fifth to the 48: " + SheetCalculator.compute(capped).get(Stat.DAMAGE));
        // a part's loss comes off the ceiling (D258, D361): no build with a barrel that costs Damage passes the ceiling less that cost
        for (var lossy : java.util.Map.of("breach_head", 0.10, "snap_rails", 0.15).entrySet()) {
            double most = 0;
            for (WeaponMaterial m : WeaponData.materials().values()) {
                if (m.band() != 5 || !m.id().getNamespace().equals(BspWeapons.MODID)) continue;
                WeaponSpec s = new WeaponSpec(DRIVER, 5, List.of(
                        new PartSpec(PartKind.BARREL, id(lossy.getKey()), m.id(), Rarity.S), new PartSpec(PartKind.CELL, id("overcharge_cell"), id("iron"), Rarity.S),
                        new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                        new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.S, List.of());
                if (Validation.isValid(s)) most = Math.max(most, SheetCalculator.compute(s).get(Stat.DAMAGE));
            }
            h.assertTrue(most > 30 && most <= 48 * (1 - lossy.getValue()) + 1e-6, "the strongest build with " + lossy.getKey() + " stays under the ceiling less its cost, " + 48 * (1 - lossy.getValue()) + ": " + most);
        }
        // the two heads on another weapon are no weapon
        for (ResourceLocation other : List.of(LANCE, RIFLE)) for (String head : List.of("breach_head", "skewer_head")) {
            WeaponSpec wrong = new WeaponSpec(other, 1, List.of(
                    new PartSpec(PartKind.BARREL, id(head), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
            WeaponSpec right = new WeaponSpec(other, 1, List.of(
                    new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL), wrong.parts().get(1), wrong.parts().get(2), wrong.parts().get(3), wrong.parts().get(4)), Rarity.NORMAL, List.of());
            h.assertTrue(Validation.isValid(right) && !Validation.isValid(wrong), "a " + head + " makes no " + other.getPath());
        }
        h.assertTrue(Validation.isValid(spec(1, "breach_head", "iron", Rarity.NORMAL, "iron", Rarity.NORMAL)) && Validation.isValid(spec(1, "skewer_head", "iron", Rarity.NORMAL, "iron", Rarity.NORMAL)), "both make a Mag Driver");
        h.assertTrue(Damage.named(h.getLevel(), id("no_such_damage"), null, null) == null, "a kind of damage this server does not know is no source, and the slug's own is dealt instead");
        // Armour piercing does not grow with the Core or the weapon's roll (D360): 50 at every tier, the Lance's 20
        h.assertTrue(near(SheetCalculator.compute(plain(1)).get(Stat.PIERCING), 50) && near(SheetCalculator.compute(plain(5)).get(Stat.PIERCING), 50) && near(SheetCalculator.compute(spec(5, "focused_barrel", "iron", Rarity.NORMAL, "iron", Rarity.S)).get(Stat.PIERCING), 50)
                && near(SheetCalculator.compute(com.mrgregles.bsp_weapons.item.WeaponItem.specOf(ChargeGameTests.lance())).get(Stat.PIERCING), 20), "piercing 50 at Tier I and at Tier V with an S roll; a Lance's 20");
        // the Breach Head (D349): block damage 20 where the class has 14, a tenth of the Damage, counted whole
        Sheet base = SheetCalculator.compute(plain(1)), breach = SheetCalculator.compute(spec(1, "breach_head", "iron", Rarity.NORMAL, "iron", Rarity.NORMAL));
        h.assertTrue(near(base.get(Stat.BLOCK_DAMAGE), 14) && near(breach.get(Stat.BLOCK_DAMAGE), 20) && Math.abs(breach.get(Stat.DAMAGE) / base.get(Stat.DAMAGE) - 0.9) < 1e-6, "Breach Head: 20 block damage, Damage 18: " + breach);
        double breach5 = SheetCalculator.compute(spec(5, "breach_head", "iron", Rarity.NORMAL, "iron", Rarity.NORMAL)).get(Stat.DAMAGE);
        h.assertTrue(Math.abs(breach5 / tier5 - 0.9) < 0.01, "its tenth comes off whole at Tier V too: " + breach5 + " of " + tier5);
        // the Skewer Head: a fourth target, a charge a fifth longer
        WeaponSpec skewer = spec(1, "skewer_head", "iron", Rarity.NORMAL, "iron", Rarity.NORMAL);
        Sheet skewered = SheetCalculator.compute(skewer);
        h.assertTrue(Firing.throughOf(plain(1), WeaponData.pattern(DRIVER)) == 3 && Firing.throughOf(skewer, WeaponData.pattern(DRIVER)) == 4, "three, and four with a Skewer Head");
        h.assertTrue(Firing.chargeTicks(base) == 16 && Math.abs(skewered.get(Stat.CHARGE_TIME) / base.get(Stat.CHARGE_TIME) - 1.2) < 1e-6 && Firing.chargeTicks(skewered) == 20 && near(skewered.get(Stat.DAMAGE), base.get(Stat.DAMAGE)), "sixteen ticks of charge, twenty with a Skewer Head, the Damage untouched: " + skewered);
        h.assertTrue(Firing.throughOf(com.mrgregles.bsp_weapons.item.WeaponItem.specOf(ChargeGameTests.lance()), WeaponData.pattern(LANCE)) == 0, "a Lance's slug goes through nothing");
        // the stock's metal and the rounds (D347): 8 with a band-1 stock, one more a band, 12 at band 5
        h.assertTrue(near(base.get(Stat.CAPACITY), 8) && WeaponData.material(id("iron")).band() == 1, "eight rounds with an iron stock: " + base.get(Stat.CAPACITY));
        boolean[] seen = new boolean[6];
        for (WeaponMaterial m : WeaponData.materials().values()) {
            WeaponSpec s = spec(1, "focused_barrel", "iron", Rarity.NORMAL, m.id().getPath(), Rarity.NORMAL);
            if (!m.id().getNamespace().equals(BspWeapons.MODID) || !Validation.isValid(s) || !m.own(PartKind.STOCK).isEmpty()) continue;
            double rounds = SheetCalculator.compute(s).get(Stat.CAPACITY);
            h.assertTrue(near(rounds, 8 + (m.band() - 1)), "a stock of " + m.id().getPath() + " (band " + m.band() + ") holds " + (7 + m.band()) + ": " + rounds);
            seen[m.band()] = true;
        }
        h.assertTrue(seen[1] && seen[2] && seen[3] && seen[4] && seen[5], "a stock metal of every band was tried");
        // the same stock on a rifle or a Lance adds no rounds: it is this class's own rule
        WeaponSpec lance = com.mrgregles.bsp_weapons.item.WeaponItem.specOf(ChargeGameTests.lance());
        h.assertTrue(near(SheetCalculator.compute(lance).get(Stat.CAPACITY), 6), "a Lance holds its six");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "mag_driver")
    public void it_fires_from_half_charge_pushes_its_shooter_on_a_full_one_and_cannot_be_sprinted_with(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            // let go a tick short of half: nothing; at half: a half shot and no push
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 2));
            ItemStack gun = driver();
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            int full = Firing.shots(gun);
            h.assertTrue(full == 8 && Firing.chargeTicks(gun) == 16, "eight slugs, sixteen ticks of charge: " + full + ", " + Firing.chargeTicks(gun));
            gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            h.assertTrue(p.isUsingItem(), "the press starts the charge");
            gun.releaseUsing(h.getLevel(), p, 72000 - 7);
            h.assertTrue(shotsOf(h, p).isEmpty() && Firing.shots(gun) == full && gun.getDamageValue() == 0, "let go before half: nothing fired or spent");
            gun.releaseUsing(h.getLevel(), p, 72000 - 8);
            List<LaserBoltEntity> weak = shotsOf(h, p);
            h.assertTrue(weak.size() == 1 && weak.get(0) instanceof SlugEntity, "let go at half: one slug: " + weak);
            LaserBoltEntity s = weak.get(0);
            double reach = Firing.sheetOf(gun).get(Stat.RANGE), scale = com.mrgregles.bsp_weapons.WeaponsConfig.PUSH_SCALE.get(); // the class's 80 and what a Focused Barrel adds
            h.assertTrue(reach > 80 && reach <= 100, "its Range with a Focused Barrel: " + reach);
            h.assertTrue(near(s.damage(), 10) && near(s.range(), reach / 2) && near(s.blockDamage(), 7) && near(s.push(), 0.5 * scale) && near(s.piercing(), 50) && s.through() == 3 && id("rail").equals(s.dealtAs()),
                    "half the Damage, Range, block damage and shove, its piercing whole, through three, dealt as rail: " + s.damage() + ", " + s.range() + ", " + s.blockDamage() + ", " + s.push());
            h.assertTrue(Firing.shots(gun) == full - 1 && gun.getDamageValue() == 2 && p.getCooldowns().isOnCooldown(gun.getItem()) && p.getDeltaMovement().horizontalDistance() < 1e-9 && Firing.waitTicks(gun, Firing.sheetOf(gun)) == 30,
                    "it cost a whole slug and two points, the wait of a second and a half began, and the shooter was not pushed");
            s.discard();
            p.stopUsingItem();
            // the cadence (D362): the server refuses a shot until a second and a half after the last, and the hand is free again
            // sixteen ticks sooner, so a charge begun then is full exactly when the wait ends
            long shotAt = h.getLevel().getGameTime();
            h.assertTrue(Firing.check(gun, shotAt + 29, p) == Firing.Refusal.COOLDOWN && Firing.check(gun, shotAt + 30, p) == Firing.Refusal.NONE, "no shot sooner than thirty ticks after the last");
            h.assertTrue(WeaponData.pattern(DRIVER).chargeInWait() && !WeaponData.pattern(LANCE).chargeInWait() && p.getCooldowns().getCooldownPercent(gun.getItem(), 13.5f) > 0 && p.getCooldowns().getCooldownPercent(gun.getItem(), 14.5f) == 0,
                    "the hand is held for fourteen ticks, the wait less the charge: " + p.getCooldowns().getCooldownPercent(gun.getItem(), 0));
            ItemStack held = ChargeGameTests.lance();
            ServerPlayer lancer = shooter(h, new BlockPos(2, 2, 14));
            lancer.setItemInHand(InteractionHand.MAIN_HAND, held);
            held.releaseUsing(h.getLevel(), lancer, 72000 - 30);
            h.assertTrue(lancer.getCooldowns().getCooldownPercent(held.getItem(), 38.5f) > 0, "a Lance's hand is held for its whole wait, as before");
            shotsOf(h, lancer).forEach(LaserBoltEntity::discard);
            // a full charge: the whole shot, and the shooter pushed back
            ServerPlayer q = shooter(h, new BlockPos(2, 2, 5));
            ItemStack second = driver();
            q.setItemInHand(InteractionHand.MAIN_HAND, second);
            second.use(h.getLevel(), q, InteractionHand.MAIN_HAND);
            second.releaseUsing(h.getLevel(), q, 72000 - 16);
            List<LaserBoltEntity> whole = shotsOf(h, q);
            h.assertTrue(whole.size() == 1 && near(whole.get(0).damage(), 20) && near(whole.get(0).range(), reach) && near(whole.get(0).blockDamage(), 14) && near(whole.get(0).push(), scale), "a full charge fires the whole shot: " + whole);
            h.assertTrue(Math.abs(q.getDeltaMovement().x + 0.2 * scale) < 0.01 && q.hurtMarked, "and pushes its shooter back half a block's worth: " + q.getDeltaMovement());
            whole.forEach(LaserBoltEntity::discard);
            q.stopUsingItem();
            // a Skewer Head's slug is told four
            ServerPlayer r = shooter(h, new BlockPos(2, 2, 8));
            ItemStack skewer = ModItems.weapon(DRIVER).of(spec(1, "skewer_head", "iron", Rarity.NORMAL, "iron", Rarity.NORMAL));
            h.assertTrue(Firing.tryFire(h.getLevel(), r, skewer) == Firing.Refusal.NONE && shotsOf(h, r).get(0).through() == 4, "a Skewer Head's slug goes through four");
            shotsOf(h, r).forEach(LaserBoltEntity::discard);
            // no sprinting with it in either hand; in the hotbar only, it holds nobody back
            r.setItemInHand(InteractionHand.MAIN_HAND, skewer);
            r.setSprinting(true);
            skewer.inventoryTick(h.getLevel(), r, r.getInventory().selected, true);
            h.assertTrue(!r.isSprinting(), "in the main hand it stops a sprint");
            r.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            r.setItemInHand(InteractionHand.OFF_HAND, skewer);
            r.setSprinting(true);
            skewer.inventoryTick(h.getLevel(), r, 40, false);
            h.assertTrue(!r.isSprinting(), "and in the other hand");
            r.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            r.setSprinting(true);
            skewer.inventoryTick(h.getLevel(), r, 5, false);
            h.assertTrue(r.isSprinting(), "but not from a slot it is only carried in");
            // on foot only (D364): flying, the sprint is left alone
            r.setItemInHand(InteractionHand.MAIN_HAND, skewer);
            r.getAbilities().flying = true;
            r.setSprinting(true);
            skewer.inventoryTick(h.getLevel(), r, r.getInventory().selected, true);
            h.assertTrue(r.isSprinting(), "a flying player's speed is not touched");
            r.getAbilities().flying = false;
            r.setSprinting(false);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "mag_driver")
    public void it_is_a_shoulder_weapon_with_a_model_a_stock_and_it_is_told_to_others_when_it_hangs_on_a_back(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            h.assertTrue(WeaponData.pattern(DRIVER).shoulder() && !WeaponData.pattern(LANCE).shoulder() && com.mrgregles.bsp_weapons.item.WeaponItem.shoulder(driver()) && !com.mrgregles.bsp_weapons.item.WeaponItem.shoulder(ChargeGameTests.lance()), "the Mag Driver is carried on the shoulder, the Lance is not");
            for (String model : List.of("mag_driver", "mag_driver_s1", "mag_driver_s2"))
                h.assertTrue(MagDriverGameTests.class.getResource("/assets/" + BspWeapons.MODID + "/models/item/" + model + ".json") != null, "the model " + model + " is among the mod's files");
            var fit = com.mrgregles.bsp_weapons.weapon.ShoulderFit.of(DRIVER);
            h.assertTrue(fit != null && Math.abs(fit.unit() - 0.39f) < 1e-6 && fit.shoulder().length == 3 && fit.middle().length == 3 && fit.shoulder()[2] < fit.middle()[2] && com.mrgregles.bsp_weapons.weapon.ShoulderFit.of(LANCE) == null,
                    "where it meets the shoulder and the back is known, the shoulder behind its middle; the Lance has no such fit");
            // the magazine's windows (D351) and the lamps its model always carries
            var W = com.mrgregles.bsp_weapons.item.WeaponItem.class;
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(0, 8, 8) == 0 && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(8, 8, 8) == 8 && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(1, 8, 8) == 1 && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(4, 8, 8) == 4
                    && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(1, 12, 8) == 1 && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(12, 12, 5) == 5 && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(6, 12, 5) == 3 && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(99, 8, 8) == 8
                    && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(3, 0, 8) == 0, "the windows show the loaded share of the magazine, any round lighting one: " + W.getSimpleName());
            ItemStack gun = driver();
            int round = com.mrgregles.bsp_weapons.item.WeaponItem.ROUND_TINT, lit = com.mrgregles.bsp_weapons.item.WeaponItem.NODE_LIT, dark = com.mrgregles.bsp_weapons.item.WeaponItem.NODE_DARK;
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(gun) == 8 && com.mrgregles.bsp_weapons.item.WeaponItem.colourOf(gun, round) == lit && com.mrgregles.bsp_weapons.item.WeaponItem.colourOf(gun, round + 7) == lit, "a full magazine lights all eight");
            gun.getOrCreateTag().putInt(Firing.CHARGE, 3);
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(gun) == 3 && com.mrgregles.bsp_weapons.item.WeaponItem.colourOf(gun, round + 2) == lit && com.mrgregles.bsp_weapons.item.WeaponItem.colourOf(gun, round + 3) == dark, "three rounds of eight light three");
            ItemStack compact = ModItems.weapon(DRIVER).of(new WeaponSpec(DRIVER, 1, List.of(
                    new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.STOCK, id("compact_stock"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.stockShape(compact) == 0 && com.mrgregles.bsp_weapons.item.WeaponItem.stockShape(gun) == 1 && com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(compact) == 5, "the Compact Stock's short hook shows five windows");
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.colourOf(gun, com.mrgregles.bsp_weapons.item.WeaponItem.LAMP_TINT) == com.mrgregles.bsp_weapons.item.WeaponItem.LAMP_DARK
                    && com.mrgregles.bsp_weapons.item.WeaponItem.colourOf(ChargeGameTests.lance(), com.mrgregles.bsp_weapons.item.WeaponItem.LAMP_TINT) == 0xFFFFFF, "its unused lamps are dark; a Lance's model has none to colour");
            // across the back (D345): the first shoulder weapon in the hotbar that is in neither hand, told as its build alone
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 11));
            var back = com.mrgregles.bsp_weapons.weapon.BackCarry.class;
            h.assertTrue(com.mrgregles.bsp_weapons.weapon.BackCarry.of(p).isEmpty(), "nothing carried, nothing on the back: " + back.getSimpleName());
            gun.getOrCreateTag().putInt(Firing.HEAT, 40);
            gun.setDamageValue(7);
            p.getInventory().selected = 0;
            p.getInventory().setItem(3, gun);
            ItemStack shown = com.mrgregles.bsp_weapons.weapon.BackCarry.of(p);
            var chipped = com.mrgregles.bsp_weapons.item.WeaponItem.specOf(gun);
            com.mrgregles.bsp_weapons.item.WeaponItem.setSpec(gun, new WeaponSpec(chipped.pattern(), chipped.coreTier(), chipped.parts(), chipped.roll(), List.of(new com.mrgregles.bsp_weapons.parts.FittedChip(id("piercing"), Rarity.EPIC, 7), new com.mrgregles.bsp_weapons.parts.FittedChip(id("coolant"), Rarity.NORMAL, 0))));
            gun.getTag().getCompound(WeaponSpec.TAG).putString("Extra", "x");
            var told = com.mrgregles.bsp_weapons.item.WeaponItem.specOf(com.mrgregles.bsp_weapons.weapon.BackCarry.of(p));
            h.assertTrue(told.augments().size() == 2 && told.augments().get(0).durability() == 1 && told.augments().get(0).rarity() == Rarity.EPIC && told.augments().get(1).durability() == 0 && told.parts().equals(chipped.parts())
                    && !com.mrgregles.bsp_weapons.weapon.BackCarry.of(p).getTag().getCompound(WeaponSpec.TAG).contains("Extra"), "a chip's points are told as some or none, and nothing a tag holds beyond a build goes out: " + told.augments());
            com.mrgregles.bsp_weapons.item.WeaponItem.setSpec(gun, chipped);
            shown = com.mrgregles.bsp_weapons.weapon.BackCarry.of(p);
            h.assertTrue(shown.getItem() == gun.getItem() && shown != gun && shown.getTag().getAllKeys().equals(java.util.Set.of(WeaponSpec.TAG, Firing.CHARGE)) && shown.getTag().getInt(Firing.CHARGE) == 3 && shown.getTag().getCompound(WeaponSpec.TAG).equals(gun.getTag().getCompound(WeaponSpec.TAG)),
                    "in the hotbar and out of the hands it is on the back, told as its build and its three rounds and nothing else: " + shown.getTag());
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.litWindows(shown) == 3, "its windows on the back show the rounds in it");
            gun.getTag().putInt(Firing.CHARGE, 5);
            h.assertTrue(!com.mrgregles.bsp_weapons.weapon.BackCarry.same(shown, com.mrgregles.bsp_weapons.weapon.BackCarry.of(p)), "a round more or less is told");
            gun.getTag().putInt(Firing.CHARGE, 0);
            h.assertTrue(!com.mrgregles.bsp_weapons.weapon.BackCarry.of(p).getTag().contains(Firing.CHARGE), "an empty one is told with no rounds");
            gun.getTag().putInt(Firing.CHARGE, 3);
            // which stacks a player's shoulder draws: a built Mag Driver, never a bare item of its class or another weapon
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.onShoulder(gun) && !com.mrgregles.bsp_weapons.item.WeaponItem.onShoulder(new ItemStack(gun.getItem())) && !com.mrgregles.bsp_weapons.item.WeaponItem.onShoulder(ChargeGameTests.lance()) && !com.mrgregles.bsp_weapons.item.WeaponItem.onShoulder(ItemStack.EMPTY),
                    "a built Mag Driver is drawn on the shoulder; an item of its class with no build stays in the hand");
            p.getInventory().selected = 3;
            h.assertTrue(com.mrgregles.bsp_weapons.weapon.BackCarry.of(p).isEmpty(), "in the hand it is not on the back");
            p.getInventory().setItem(5, compact);
            h.assertTrue(com.mrgregles.bsp_weapons.item.WeaponItem.stockShape(com.mrgregles.bsp_weapons.weapon.BackCarry.of(p)) == 0, "a second one in the hotbar is, while the first is held");
            p.getInventory().setItem(5, ItemStack.EMPTY);
            p.getInventory().setItem(3, ItemStack.EMPTY);
            p.getInventory().setItem(20, gun);
            p.getInventory().setItem(4, ChargeGameTests.lance());
            h.assertTrue(com.mrgregles.bsp_weapons.weapon.BackCarry.of(p).isEmpty(), "one deeper in the inventory is not, and a Lance never is");
            // the packet, and what a client keeps
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            new com.mrgregles.bsp_weapons.network.BackCarryPacket(41, shown).encode(buf);
            var read = com.mrgregles.bsp_weapons.network.BackCarryPacket.decode(buf);
            h.assertTrue(read.who() == 41 && com.mrgregles.bsp_weapons.weapon.BackCarry.same(read.weapon(), shown) && !com.mrgregles.bsp_weapons.weapon.BackCarry.same(read.weapon(), compact) && com.mrgregles.bsp_weapons.weapon.BackCarry.same(ItemStack.EMPTY, ItemStack.EMPTY), "the packet carries who and what");
            int someone = 2_000_000_041;
            com.mrgregles.bsp_weapons.weapon.BackCarry.seen(someone, shown);
            h.assertTrue(com.mrgregles.bsp_weapons.weapon.BackCarry.same(com.mrgregles.bsp_weapons.weapon.BackCarry.seenOn(someone), shown), "a client keeps what it was told");
            com.mrgregles.bsp_weapons.weapon.BackCarry.seen(someone, ChargeGameTests.lance());
            h.assertTrue(com.mrgregles.bsp_weapons.weapon.BackCarry.seenOn(someone).isEmpty(), "a weapon that is not carried so is not kept, and clears what was");
            com.mrgregles.bsp_weapons.weapon.BackCarry.seen(someone, shown);
            com.mrgregles.bsp_weapons.weapon.BackCarry.seen(someone, ItemStack.EMPTY);
            h.assertTrue(com.mrgregles.bsp_weapons.weapon.BackCarry.seenOn(someone).isEmpty(), "nor is nothing");
            // nobody fires after their death
            ItemStack loaded = driver();
            p.setHealth(0);
            h.assertTrue(Firing.tryFire(h.getLevel(), p, loaded) == Firing.Refusal.INVALID && loaded.getTag().getInt(Firing.CHARGE) == 8 && shotsOf(h, p).isEmpty(), "a dead shooter's weapon does not fire or spend a round");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "mag_driver")
    public void its_barrels_have_their_own_shapes_it_lies_fitted_on_the_assembler_and_a_stock_says_what_it_adds(GameTestHelper h) {
        // the two barrels' own shapes (D353, D354): the Ram 26 voxels long, the Crown 24, neither the rails they stood in for
        var breach = com.mrgregles.bsp_weapons.assembler.WeaponSeats.seated(DRIVER, PartKind.BARREL, id("breach_head"));
        var skewer = com.mrgregles.bsp_weapons.assembler.WeaponSeats.seated(DRIVER, PartKind.BARREL, id("skewer_head"));
        var rails = com.mrgregles.bsp_weapons.assembler.WeaponSeats.seated(DRIVER, PartKind.BARREL, id("longshot_rails"));
        h.assertTrue(breach != null && skewer != null && rails != null && breach.z1() - breach.z0() == 26 && skewer.z1() - skewer.z0() == 24 && breach.x1() - breach.x0() == 12 && skewer.x1() - skewer.x0() == 10,
                "the Breach Head is 26 long and 12 wide, the Skewer Head 24 and 10: " + breach + ", " + skewer);
        // on the Assembler (D356): as long as the pistol, its model's own length and units, each kind of part with a place of its own
        var look = com.mrgregles.bsp_weapons.assembler.AssemblerLook.class;
        float voxel = com.mrgregles.bsp_weapons.assembler.AssemblerLook.voxel(DRIVER);
        h.assertTrue(Math.abs(voxel * com.mrgregles.bsp_weapons.assembler.AssemblerLook.DRIVER_LENGTH - com.mrgregles.bsp_weapons.assembler.AssemblerLook.PISTOL_LENGTH) < 1e-4
                && Math.abs(com.mrgregles.bsp_weapons.assembler.AssemblerLook.fit(DRIVER) - voxel / com.mrgregles.bsp_weapons.assembler.AssemblerLook.DRIVER_UNIT) < 1e-6
                && com.mrgregles.bsp_weapons.assembler.AssemblerLook.voxel(LANCE) > voxel && com.mrgregles.bsp_weapons.assembler.AssemblerLook.voxel(PISTOL) == 1, "it lies as long as the pistol does: " + look.getSimpleName());
        var fit = com.mrgregles.bsp_weapons.weapon.ShoulderFit.of(DRIVER);
        h.assertTrue(fit.length() == com.mrgregles.bsp_weapons.assembler.AssemblerLook.DRIVER_LENGTH && Math.abs(fit.unit() - com.mrgregles.bsp_weapons.assembler.AssemblerLook.DRIVER_UNIT) < 1e-6 && fit.height() == 49 && fit.length() * fit.unit() <= 48,
                "the layout's length and units are the generated model's own, and the model fits a model's 48 units: " + fit.length() + " at " + fit.unit());
        java.util.Set<Vec3> places = new java.util.HashSet<>();
        for (PartKind kind : PartKind.values()) {
            if (kind != PartKind.CORE && !WeaponData.pattern(DRIVER).slots().contains(kind)) continue; // a launcher's warhead is no Mag Driver's
            Vec3 at = com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, kind);
            h.assertTrue(places.add(at) && Math.abs(at.z) <= 61 && Math.abs(at.y) <= 25 && Math.abs(at.x) <= 11, kind + " has a place of its own inside the weapon: " + at);
        }
        var place = com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.BARREL);
        h.assertTrue(place.z > com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.GRIP).z && com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.GRIP).z > com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.CORE).z
                && com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.CORE).z > com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.STOCK).z
                && com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.STOCK).z > com.mrgregles.bsp_weapons.assembler.AssemblerLook.place(DRIVER, PartKind.CELL).z, "from the muzzle back: barrel, grip, Core, stock, cell");
        // a stock's tooltip (D357): what its metal adds on a Mag Driver, nothing for the lowest band
        WeaponMaterial better = null;
        for (WeaponMaterial m : WeaponData.materials().values()) if (m.band() == 3 && m.id().getNamespace().equals(BspWeapons.MODID) && Validation.isValid(spec(1, "focused_barrel", "iron", Rarity.NORMAL, m.id().getPath(), Rarity.NORMAL)) && (better == null || m.id().compareTo(better.id()) < 0)) better = m;
        h.assertTrue(better != null, "a band-3 metal a stock can be made of");
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        ItemStack stock = ModItems.part(id("skeleton_stock")).of(better.id(), Rarity.NORMAL);
        stock.getItem().appendHoverText(stock, null, lines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        long said = lines.stream().filter(l -> l.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("tooltip." + BspWeapons.MODID + ".stock_rounds") && "2".equals(t.getArgs()[1])
                && t.getArgs()[0] instanceof net.minecraft.network.chat.Component name && name.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents n && n.getKey().equals("item." + BspWeapons.MODID + ".mag_driver")).count();
        h.assertTrue(said == 1, "a band-3 stock says Mag Driver: +2 rounds, once: " + lines);
        lines.clear();
        ItemStack plainStock = ModItems.part(id("skeleton_stock")).of(id("iron"), Rarity.NORMAL);
        plainStock.getItem().appendHoverText(plainStock, null, lines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        h.assertTrue(lines.stream().noneMatch(l -> l.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().endsWith(".stock_rounds")), "an iron stock adds none and says nothing");
        lines.clear();
        ItemStack barrel = ModItems.part(id("skewer_head")).of(id("iron"), Rarity.NORMAL);
        barrel.getItem().appendHoverText(barrel, null, lines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        h.assertTrue(lines.stream().anyMatch(l -> l.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().endsWith(".part_through") && Integer.valueOf(1).equals(t.getArgs()[0])) && lines.stream().noneMatch(l -> l.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().endsWith(".stock_rounds")),
                "the Skewer Head says it goes through one more, and no barrel speaks of rounds");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "mag_driver_hit", timeoutTicks = 200)
    public void its_hit_is_dealt_as_rail_damage_with_half_of_it_past_armour(GameTestHelper h) {
        var types = h.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        var rail = types.getHolderOrThrow(Damage.RAIL);
        h.assertTrue(rail.is(DamageTypeTags.BYPASSES_ARMOR) && rail.is(DamageTypeTags.IS_PROJECTILE) && rail.is(DamageTypeTags.BYPASSES_COOLDOWN), "rail damage follows the slug's rules");
        for (int x = 1; x <= 22; x++) for (int z = 4; z <= 6; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        TestPlayers.removeMobs(h);
        Zombie target = h.spawn(EntityType.HUSK, new BlockPos(6, 2, 5)); // a husk does not burn by day
        target.setNoAi(true);
        target.setBaby(false);
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) target.setItemSlot(slot, ItemStack.EMPTY);
        ServerPlayer p = shooter(h, new BlockPos(2, 2, 5));
        ItemStack gun = driver();
        float before = target.getHealth();
        // a bare husk has 2 armour: 10 past it whole, 10 through it by the game's formula, 10 x (1 - 0.4 / 25) = 9.84
        float expected = 19.84f;
        h.assertTrue(target.getArmorValue() == 2 && target.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 0, "a bare husk: 2 armour, no toughness");
        boolean[] fired = {false};
        h.onEachTick(() -> {
            if (fired[0]) return;
            for (int x = 0; x <= 23; x++) if (!h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(x, 3, 5)))) return;
            TestPlayers.removeMobsExcept(h, target);
            fired[0] = true;
            h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE, "it fired");
        });
        h.succeedWhen(() -> {
            h.assertTrue(fired[0], "the lane is not being run by the server yet");
            h.assertTrue(target.getHealth() < before, "the husk was hit: " + target.getHealth());
            h.assertTrue(Math.abs((before - target.getHealth()) - expected) < 1e-3, "20 with half of it past its armour is 19.84: " + (before - target.getHealth()) + " against " + expected);
            h.assertTrue(target.getLastDamageSource() != null && target.getLastDamageSource().is(Damage.RAIL) && !target.getLastDamageSource().is(Damage.SLUG) && target.getLastDamageSource().getEntity() == p, "dealt as rail damage, the shooter's");
            shotsOf(h, p).forEach(LaserBoltEntity::discard);
            TestPlayers.removeMobs(h);
        });
    }
}
