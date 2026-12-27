package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.assembler.AssemblerLook;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.FabricatingRecipe;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.StatBars;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.Scoping;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * The Longshot Lance as data and items (D202 to D229, D249, D253): its class, its sheet and how its Damage grows, the
 * three part types only it takes, the Heavy Slug it loads whatever its Cell, and its recipes and loot. Its charge, its
 * slug's flight and block damage are in the charge and block damage tests; its look is the client's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class LanceGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation LANCE = id("longshot_lance"), RIFLE = id("pulse_repeater_rifle"), PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static WeaponSpec spec(int tier, String barrel, String barrelMaterial, Rarity barrelRoll, String optic, Rarity roll, List<FittedChip> chips) {
        return new WeaponSpec(LANCE, tier, List.of(
                new PartSpec(PartKind.BARREL, id(barrel), id(barrelMaterial), barrelRoll),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id(optic), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), roll, chips);
    }

    private static WeaponSpec plain(int tier) {
        return spec(tier, "focused_barrel", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of());
    }

    static ItemStack lance() {
        return ModItems.weapon(LANCE).of(plain(1));
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void the_lance_is_a_projectile_class_with_its_sheet_and_three_parts_of_its_own(GameTestHelper h) {
        Pattern p = WeaponData.pattern(LANCE);
        h.assertTrue(p != null && p.kind() == WeaponKind.PROJECTILE && p.slots().equals(List.of(PartKind.BARREL, PartKind.CELL, PartKind.GRIP, PartKind.OPTIC, PartKind.STOCK)), "a projectile weapon of the rifle's five slots");
        Sheet b = p.base();
        h.assertTrue(b.get(Stat.DAMAGE) == 30 && b.get(Stat.PIERCING) == 20 && b.get(Stat.RANGE) == 400 && b.get(Stat.SPREAD) == 0.1 && b.get(Stat.CHARGE_TIME) == 1.5 && b.get(Stat.FIRE_RATE) == 0.5 && b.get(Stat.CAPACITY) == 6
                && b.get(Stat.ZOOM) == 4 && b.get(Stat.HEAT_CAP) == 60 && b.get(Stat.RECHARGE) == 100 && b.get(Stat.DURABILITY) == 250 && b.get(Stat.BLOCK_DAMAGE) == 8, "the sheet as decided (D216, D220): " + b);
        h.assertTrue(p.shotHeat() == 30 && p.shotWear() == 2 && p.hipSpread() == 8 && p.damageGrowth() == 0.193 && id("heavy_slug").equals(p.round()) && !p.automatic() && p.muzzles() == 1, "30 heat and 2 wear a shot, eight times the spread from the hip, a fifth of the usual growth, Heavy Slugs");
        h.assertTrue(Need.ofTag("forge:ingots/illyrium", 8).equals(p.signature()), "its Engram is written with eight Illyrium: " + p.signature());
        h.assertTrue(WeaponData.pattern(PISTOL).damageGrowth() == 1 && WeaponData.pattern(PISTOL).round() == null && WeaponData.pattern(RIFLE).damageGrowth() == 1, "the pistol and the rifle grow as before and load the Energy Round");
        // its own parts fit it and nothing else; every other barrel and optic, and the stocks, fit it too
        for (String own : List.of("longshot_rails", "snap_rails", "long_scope")) {
            var type = WeaponData.partType(id(own));
            h.assertTrue(type != null && type.allowedOn(LANCE) && !type.allowedOn(RIFLE) && !type.allowedOn(PISTOL), own + " fits the Longshot Lance only");
        }
        h.assertTrue(WeaponData.partType(id("longshot_rails")).kind() == PartKind.BARREL && WeaponData.partType(id("snap_rails")).kind() == PartKind.BARREL && WeaponData.partType(id("long_scope")).kind() == PartKind.OPTIC, "two barrels and an optic");
        for (String any : List.of("focused_barrel", "scatter_barrel", "scope", "iron_sight", "compact_stock", "skeleton_stock", "braced_stock")) h.assertTrue(WeaponData.partType(id(any)).allowedOn(LANCE), any + " fits it too");
        h.assertTrue(Validation.isValid(plain(1)) && Validation.isValid(spec(1, "longshot_rails", "iron", Rarity.NORMAL, "long_scope", Rarity.NORMAL, List.of())), "a Lance of plain parts and one of its own parts are both whole weapons");
        WeaponSpec onRifle = new WeaponSpec(RIFLE, 1, new ArrayList<>(spec(1, "snap_rails", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of()).parts()), Rarity.NORMAL, List.of());
        h.assertTrue(!Validation.isValid(onRifle), "Snap Rails on a rifle are no weapon");
        // the item, and what clients are told
        h.assertTrue(ModItems.weapon(LANCE) != null && ModItems.weapon(LANCE).pattern().equals(LANCE) && ModItems.HEAVY_SLUG.get().getMaxStackSize() == 32, "the Lance is an item and its slug stacks to 32");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        Pattern told = read.patterns().get(LANCE);
        h.assertTrue(told.kind() == WeaponKind.PROJECTILE && told.damageGrowth() == 0.193 && id("heavy_slug").equals(told.round()) && told.hipSpread() == 8 && told.shotWear() == 2 && read.patterns().get(PISTOL).round() == null && read.patterns().get(PISTOL).damageGrowth() == 1,
                "the packet carries the growth and the round");
        for (double bad : new double[]{0, -0.2, 1.5, Double.NaN}) {
            boolean refused = false;
            try {
                new Pattern(id("bad"), WeaponKind.PROJECTILE, List.of(PartKind.BARREL), new Sheet(), null, 0, 0, 1, false, 1, bad, null);
            } catch (IllegalArgumentException e) {
                refused = true;
            }
            h.assertTrue(refused, "a damage growth of " + bad + " is refused");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void its_damage_grows_from_30_to_about_50_and_its_own_parts_change_the_sheet(GameTestHelper h) {
        h.assertTrue(WeaponsConfig.RANGE_CAP.get() == 400, "the test server's range cap is the 400 of the config's default: " + WeaponsConfig.RANGE_CAP.get());
        double tier1 = SheetCalculator.compute(plain(1)).get(Stat.DAMAGE), tier5 = SheetCalculator.compute(plain(5)).get(Stat.DAMAGE);
        // the best the parts and rolls give: Tier V, a band-5 barrel at an S roll, an S weapon
        double top = 0;
        String best = "";
        for (String barrel : List.of("focused_barrel", "scatter_barrel", "thermal_barrel", "pulse_barrel", "longshot_rails")) {
            for (var m : WeaponData.materials().values()) {
                if (m.band() != 5) continue;
                WeaponSpec s = spec(5, barrel, m.id().getPath(), Rarity.S, "iron_sight", Rarity.S, List.of());
                if (!m.id().getNamespace().equals(BspWeapons.MODID) || !Validation.isValid(s)) continue;
                double d = SheetCalculator.compute(s).get(Stat.DAMAGE);
                if (d > top) { top = d; best = barrel + " of " + m.id().getPath(); }
            }
        }
        // the point the growth was set by (D229): Tier V, a band-5 barrel whose metal adds no Damage of its own, S rolls on the barrel and the weapon
        double designed = SheetCalculator.compute(spec(5, "focused_barrel", "unobtainium", Rarity.S, "iron_sight", Rarity.S, List.of())).get(Stat.DAMAGE);
        String figures = "Tier I plain " + tier1 + ", Tier V plain " + tier5 + ", the decided top " + designed + ", the very best " + top + " (" + best + ")";
        h.assertTrue(Math.abs(tier1 - 30) < 0.01, "Tier I with plain parts is the base 30: " + figures);
        h.assertTrue(Math.abs(tier5 - 37.5) < 0.2, "Tier V with plain parts is about 37.5: " + figures);
        h.assertTrue(Math.abs(designed - 50) < 0.2, "Tier V with a band-5 barrel and S rolls is 50: " + figures);
        h.assertTrue(top >= designed && top < 56, "a barrel type and a metal that add Damage of their own take it a little past that, to about 55, never to the 134 of the usual sums: " + figures);
        // the growth is the class's share of what the tier, parts and rolls add; a chip then acts on the result in full
        double chipped = SheetCalculator.compute(spec(1, "focused_barrel", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of(new FittedChip(id("overcharge"), Rarity.NORMAL, 8)))).get(Stat.DAMAGE);
        h.assertTrue(Math.abs(chipped / tier1 - 1.2) < 0.01, "an Overcharge chip still adds its whole fifth: " + chipped + " on " + tier1);
        // its own parts
        Sheet plain = SheetCalculator.compute(plain(1));
        Sheet rails = SheetCalculator.compute(spec(1, "longshot_rails", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of()));
        Sheet snap = SheetCalculator.compute(spec(1, "snap_rails", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of()));
        Sheet scoped = SheetCalculator.compute(spec(1, "focused_barrel", "iron", Rarity.NORMAL, "long_scope", Rarity.NORMAL, List.of()));
        h.assertTrue(rails.get(Stat.RANGE) == 400 && rails.get(Stat.CHARGE_TIME) > plain.get(Stat.CHARGE_TIME) * 1.15, "Longshot Rails: a longer charge, and a Range the cap holds at 400: " + rails);
        h.assertTrue(snap.get(Stat.CHARGE_TIME) < plain.get(Stat.CHARGE_TIME) * 0.75 && snap.get(Stat.DAMAGE) < plain.get(Stat.DAMAGE) && Firing.chargeTicks(snap) < Firing.chargeTicks(plain), "Snap Rails: a quicker charge for less Damage: " + snap);
        h.assertTrue(Math.abs(snap.get(Stat.DAMAGE) / plain.get(Stat.DAMAGE) - 0.85) < 1e-6, "and the Damage they cost is counted whole, not as the class's share of it: " + snap.get(Stat.DAMAGE) + " of " + plain.get(Stat.DAMAGE));
        // at any tier, and beside a metal and rolls that add Damage: the gains take the class's share, the 15 % comes off the result whole
        double snap5 = SheetCalculator.compute(spec(5, "snap_rails", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of())).get(Stat.DAMAGE);
        h.assertTrue(Math.abs(snap5 / tier5 - 0.85) < 1e-6, "Snap Rails cost 15 % at Tier V too: " + snap5 + " of " + tier5);
        int metals = 0;
        for (var m : WeaponData.materials().values()) {
            if (!m.id().getNamespace().equals(BspWeapons.MODID)) continue;
            WeaponSpec with = spec(5, "snap_rails", m.id().getPath(), Rarity.NORMAL, "iron_sight", Rarity.S, List.of()), without = spec(5, "focused_barrel", m.id().getPath(), Rarity.NORMAL, "iron_sight", Rarity.S, List.of());
            if (!Validation.isValid(with) || !Validation.isValid(without)) continue;
            double a = SheetCalculator.compute(with).get(Stat.DAMAGE), b = SheetCalculator.compute(without).get(Stat.DAMAGE);
            h.assertTrue(Math.abs(a / b - 0.85) < 1e-6, "Snap Rails of " + m.id().getPath() + " cost 15 % of what a plain barrel of it gives: " + a + " of " + b);
            metals++;
        }
        h.assertTrue(metals >= 80, "at least eighty metals a barrel can be made of were tried: " + metals);
        // a part's roll scales what it changes, a loss too: an S Snap Rails costs 15 % times the S multiplier
        double sMult = WeaponsConfig.rarityPartMultiplier(Rarity.S);
        double snapS = SheetCalculator.compute(spec(5, "snap_rails", "iron", Rarity.S, "iron_sight", Rarity.NORMAL, List.of())).get(Stat.DAMAGE);
        h.assertTrue(sMult > 1 && Math.abs(snapS / tier5 - (1 - 0.15 * sMult)) < 1e-6, "an S-rolled Snap Rails costs " + 15 * sMult + " %: " + snapS + " of " + tier5);
        // the Pulse Barrel's 10 % comes off whole as well, and two losing parts multiply: Snap Rails with an EMP Cell (30 %)
        double pulse = SheetCalculator.compute(spec(5, "pulse_barrel", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of())).get(Stat.DAMAGE);
        h.assertTrue(Math.abs(pulse / tier5 - 0.90) < 1e-6, "a Pulse Barrel costs its 10 % at Tier V: " + pulse + " of " + tier5);
        List<PartSpec> both = new ArrayList<>(spec(5, "snap_rails", "iron", Rarity.NORMAL, "iron_sight", Rarity.NORMAL, List.of()).parts());
        both.set(1, new PartSpec(PartKind.CELL, id("emp_cell"), id("iron"), Rarity.NORMAL));
        WeaponSpec emp = new WeaponSpec(LANCE, 5, both, Rarity.NORMAL, List.of());
        h.assertTrue(Validation.isValid(emp) && Math.abs(SheetCalculator.compute(emp).get(Stat.DAMAGE) / tier5 - 0.85 * 0.70) < 1e-6, "Snap Rails and an EMP Cell cost 15 % and then 30 %: " + SheetCalculator.compute(emp).get(Stat.DAMAGE) + " of " + tier5);
        // what the part's tooltip says: Snap Rails name the part's loss and the metal's gain apart where the metal changes Damage; no other part does
        h.assertTrue(!SheetCalculator.damageShownApart(new PartSpec(PartKind.BARREL, id("snap_rails"), id("iron"), Rarity.NORMAL)), "iron adds no Damage: one line");
        PartSpec strong = null;
        for (var m : WeaponData.materials().values()) {
            PartSpec candidate = new PartSpec(PartKind.BARREL, id("snap_rails"), m.id(), Rarity.NORMAL);
            if (m.id().getNamespace().equals(BspWeapons.MODID) && SheetCalculator.pieces(candidate).get(1).percentOf(Stat.DAMAGE) > 0) strong = candidate;
        }
        h.assertTrue(strong != null && SheetCalculator.damageShownApart(strong) && SheetCalculator.pieces(strong).get(0).percentOf(Stat.DAMAGE) == -15, "Snap Rails of a metal that adds Damage show the part's -15 % and the metal's gain apart");
        h.assertTrue(!SheetCalculator.damageShownApart(new PartSpec(PartKind.BARREL, id("pulse_barrel"), strong.material(), Rarity.NORMAL)) && !SheetCalculator.damageShownApart(new PartSpec(PartKind.BARREL, id("longshot_rails"), strong.material(), Rarity.NORMAL)),
                "a Pulse Barrel fits weapons that take Damage whole, and Longshot Rails lower none: both keep the one line");
        List<net.minecraft.network.chat.Component> tip = new ArrayList<>();
        ModItems.part(id("snap_rails")).of(strong.material(), Rarity.NORMAL).getItem().appendHoverText(ModItems.part(id("snap_rails")).of(strong.material(), Rarity.NORMAL), h.getLevel(), tip, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        List<net.minecraft.network.chat.Component> damageLines = tip.stream().filter(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("stat.bsp_weapons." + Stat.DAMAGE.id())).toList();
        java.util.function.Function<net.minecraft.network.chat.Component, String> label = c -> c.getSiblings().isEmpty() || !(c.getSiblings().get(c.getSiblings().size() - 1).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) ? "" : t.getKey();
        h.assertTrue(damageLines.size() == 2, "its tooltip has two Damage lines: " + tip.stream().map(net.minecraft.network.chat.Component::getString).toList());
        h.assertTrue(label.apply(damageLines.get(0)).equals("tooltip.bsp_weapons.from_part") && damageLines.get(0).getSiblings().get(0).getString().trim().equals("-15%"), "the first is the part's -15%, said to be the part's: " + damageLines.get(0).getString());
        h.assertTrue(label.apply(damageLines.get(1)).equals("tooltip.bsp_weapons.from_metal") && damageLines.get(1).getSiblings().get(0).getString().trim().startsWith("+"), "the second is the metal's gain, said to be the metal's: " + damageLines.get(1).getString());
        h.assertTrue(scoped.get(Stat.ZOOM) >= 10 && scoped.get(Stat.SPREAD) < plain.get(Stat.SPREAD) && scoped.get(Stat.CHARGE_TIME) > plain.get(Stat.CHARGE_TIME), "Long Scope: Zoom 10, a tighter Spread, a longer charge: " + scoped);
        // from the hip and down the scope
        ItemStack gun = ModItems.weapon(LANCE).of(plain(1));
        h.assertTrue(Scoping.zoomOf(gun) >= 4 && Math.abs(Firing.spread(plain, WeaponData.pattern(LANCE), false) / Firing.spread(plain, WeaponData.pattern(LANCE), true) - 8) < 1e-9, "its own Zoom is a scope to look down, and its Spread is eight times wider when it is not used");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void it_loads_heavy_slugs_whatever_its_cell_and_never_energy(GameTestHelper h) {
        ItemStack gun = ModItems.weapon(LANCE).of(plain(1));
        h.assertTrue(!WeaponEnergy.holdsEnergy(gun) && !gun.getCapability(ForgeCapabilities.ENERGY).isPresent() && WeaponEnergy.stored(gun) == 0, "with an Energy Cell fitted it still holds no energy and takes none from a charger");
        h.assertTrue(Firing.roundOf(gun) == ModItems.HEAVY_SLUG.get() && Firing.charge(gun) == 6 && Firing.shots(gun) == 6, "it loads Heavy Slugs, six of them");
        ItemStack pistol = ModItems.weapon(PISTOL).of(new WeaponSpec(PISTOL, 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.CELL, id("magazine"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        h.assertTrue(Firing.roundOf(pistol) == ModItems.ENERGY_ROUND.get(), "a pistol with a Magazine loads Energy Rounds as before");
        // empty, with only Energy Rounds in the pockets: nothing to load
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        p.setItemInHand(InteractionHand.MAIN_HAND, gun);
        p.getInventory().add(new ItemStack(ModItems.ENERGY_ROUND.get(), 64));
        gun.getTag().putInt(Firing.CHARGE, 0);
        long now = h.getLevel().getGameTime();
        h.assertTrue(Firing.check(gun, now, p) == Firing.Refusal.EMPTY && !Firing.reloading(gun, now) && Firing.roundsCarried(p, gun) == 0 && Firing.roundsCarried(p, pistol) == 64, "Energy Rounds do not load it");
        // with Heavy Slugs: the reload starts, and when it ends it has taken what the weapon holds and no more
        p.getInventory().add(new ItemStack(ModItems.HEAVY_SLUG.get(), 10));
        h.assertTrue(Firing.check(gun, now, p) == Firing.Refusal.EMPTY && Firing.reloading(gun, now) && Firing.roundsCarried(p, gun) == 10, "Heavy Slugs do: the reload starts");
        gun.getTag().putLong(Firing.RELOAD_UNTIL, now);
        Firing.settle(gun, now, p);
        h.assertTrue(Firing.charge(gun) == 6 && Firing.roundsCarried(p, gun) == 4 && Firing.roundsCarried(p, pistol) == 64 && !Firing.reloading(gun, now), "six slugs loaded, four left, the Energy Rounds untouched: " + Firing.charge(gun) + ", " + Firing.roundsCarried(p, gun));
        // fewer slugs than it holds: it loads what there is
        gun.getTag().putInt(Firing.CHARGE, 0);
        gun.getTag().putLong(Firing.RELOAD_UNTIL, now);
        Firing.settle(gun, now, p);
        h.assertTrue(Firing.charge(gun) == 4 && Firing.roundsCarried(p, gun) == 0, "the last four go in");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void a_shot_from_the_hip_goes_wide_and_one_down_a_raised_scope_does_not(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer p = TestPlayers.mockServerPlayer(h);
            Vec3 pos = h.absoluteVec(new Vec3(2.5, 2, 2.5));
            p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
            ItemStack gun = ModItems.weapon(LANCE).of(plain(1));
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            Sheet sheet = Firing.sheetOf(gun);
            // the widest a shot can leave the aim down the scope: the sheet's Spread, half of it each way on three axes
            double tight = Math.toRadians(Firing.spread(sheet, WeaponData.pattern(LANCE), true)) * Math.sqrt(3) / 2 * 1.01;
            long now = h.getLevel().getGameTime();
            h.assertTrue(widest(h, p, gun) > tight, "twenty shots from the hip: some leave the aim by more than the scope allows");
            h.assertTrue(Scoping.set(p, true, now), "they ask to look down it");
            h.assertTrue(widest(h, p, gun) > tight, "and until it is raised the shots are still from the hip");
            Scoping.set(p, false);
            Scoping.set(p, true, now - Scoping.RAISE_TICKS);
            double raised = widest(h, p, gun);
            h.assertTrue(raised <= tight, "down the raised scope every one of twenty stays within the sheet's Spread: " + raised + " against " + tight);
            Scoping.set(p, false);
            h.succeed();
        });
    }

    /** Fires the weapon twenty times as if fresh each time and returns the widest angle, in radians, any shot left the shooter's aim by. */
    private static double widest(GameTestHelper h, ServerPlayer p, ItemStack gun) {
        double widest = 0;
        for (int i = 0; i < 20; i++) {
            for (String key : List.of(Firing.LAST_SHOT, Firing.HEAT, Firing.LOCKED_UNTIL, Firing.SHOT_CARRY)) gun.getTag().remove(key);
            gun.getTag().putInt(Firing.CHARGE, 6);
            gun.setDamageValue(0);
            h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE, "fired");
            var shots = h.getLevel().getEntitiesOfClass(com.mrgregles.bsp_weapons.weapon.LaserBoltEntity.class, p.getBoundingBox().inflate(8)).stream().filter(b -> b.getOwner() == p).toList();
            h.assertTrue(shots.size() == 1, "one slug: " + shots.size());
            double cos = shots.get(0).getDeltaMovement().normalize().dot(p.getLookAngle());
            widest = Math.max(widest, Math.acos(Math.max(-1, Math.min(1, cos))));
            shots.forEach(net.minecraft.world.entity.Entity::discard);
        }
        return widest;
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void it_leaves_the_assembler_empty_gives_its_slugs_back_and_a_finished_reload_is_settled_in_the_hand(GameTestHelper h) {
        // assembled: no slugs in it, whatever the config says of a charge; an energy pistol still leaves full
        h.assertTrue(WeaponsConfig.ASSEMBLED_FULL.get(), "the test server assembles energy weapons full");
        net.minecraftforge.items.ItemStackHandler inv = new net.minecraftforge.items.ItemStackHandler(com.mrgregles.bsp_weapons.assembler.Assembly.SLOTS);
        inv.setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(2).get()));
        inv.setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.CORE, ModItems.WEAPON_CORE.get().of(1));
        for (PartSpec part : plain(1).parts()) inv.setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.slotFor(part.kind()), ModItems.part(part.type()).of(part.material(), part.rarity()));
        String why = com.mrgregles.bsp_weapons.assembler.Assembly.assemble(inv, net.minecraft.util.RandomSource.create(3));
        ItemStack made = inv.getStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.OUTPUT);
        h.assertTrue(why == null && WeaponItem.specOf(made) != null && Firing.charge(made) == 0 && Firing.shots(made) == 0, "an assembled Lance holds no slug: " + why + ", " + Firing.charge(made));
        h.assertTrue(com.mrgregles.bsp_weapons.assembler.Assembly.loadedRounds(made).isEmpty(), "so taking it apart gives none");
        // taken apart loaded: the slugs in it, as items
        ItemStack loaded = ModItems.weapon(LANCE).of(plain(1));
        loaded.getTag().putInt(Firing.CHARGE, 4);
        ItemStack back = com.mrgregles.bsp_weapons.assembler.Assembly.loadedRounds(loaded);
        h.assertTrue(back.is(ModItems.HEAVY_SLUG.get()) && back.getCount() == 4, "four loaded slugs come back as four Heavy Slugs: " + back);
        loaded.getTag().putInt(Firing.CHARGE, 99);
        h.assertTrue(com.mrgregles.bsp_weapons.assembler.Assembly.loadedRounds(loaded).getCount() == 6, "never more than the weapon holds");
        ItemStack energy = ModItems.weapon(PISTOL).of(new WeaponSpec(PISTOL, 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        h.assertTrue(WeaponEnergy.stored(energy) == WeaponEnergy.capacity(energy) && com.mrgregles.bsp_weapons.assembler.Assembly.loadedRounds(energy).isEmpty() && com.mrgregles.bsp_weapons.assembler.Assembly.loadedRounds(new ItemStack(net.minecraft.world.item.Items.STICK)).isEmpty(),
                "an energy pistol is full of energy and holds no rounds to give back");
        // through the machine: an energy pistol leaves full, a pistol with a Magazine empty
        for (String cell : List.of("energy_cell", "magazine")) {
            net.minecraftforge.items.ItemStackHandler bench = new net.minecraftforge.items.ItemStackHandler(com.mrgregles.bsp_weapons.assembler.Assembly.SLOTS);
            bench.setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(0).get()));
            bench.setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.CORE, ModItems.WEAPON_CORE.get().of(1));
            for (String[] part : new String[][]{{"focused_barrel"}, {cell}, {"standard_grip"}, {"iron_sight"}}) {
                var item = ModItems.part(id(part[0]));
                bench.setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.slotFor(item.kind()), item.of(id("iron"), Rarity.NORMAL));
            }
            String refused = com.mrgregles.bsp_weapons.assembler.Assembly.assemble(bench, net.minecraft.util.RandomSource.create(7));
            ItemStack out = bench.getStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.OUTPUT);
            h.assertTrue(refused == null && WeaponItem.specOf(out) != null, "a pistol with a " + cell + " is assembled: " + refused);
            if (cell.equals("energy_cell")) h.assertTrue(WeaponEnergy.holdsEnergy(out) && WeaponEnergy.stored(out) == WeaponEnergy.capacity(out) && WeaponEnergy.capacity(out) > 0, "with an Energy Cell it leaves the machine full");
            else h.assertTrue(!WeaponEnergy.holdsEnergy(out) && Firing.charge(out) == 0 && Firing.sheetOf(out).get(Stat.CAPACITY) > 0, "with a Magazine it leaves the machine empty");
        }
        // a reload that has run its time is settled in the hand, so the next press charges
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        ItemStack gun = ModItems.weapon(LANCE).of(plain(1)), pocketed = ModItems.weapon(LANCE).of(plain(1));
        p.setItemInHand(InteractionHand.MAIN_HAND, gun);
        p.getInventory().add(new ItemStack(ModItems.HEAVY_SLUG.get(), 20));
        long now = h.getLevel().getGameTime();
        for (ItemStack s : List.of(gun, pocketed)) {
            s.getTag().putInt(Firing.CHARGE, 0);
            s.getTag().putLong(Firing.RELOAD_UNTIL, now + 5);
        }
        gun.inventoryTick(h.getLevel(), p, 0, true);
        h.assertTrue(Firing.charge(gun) == 0 && !Firing.ready(gun, now), "a reload still running is left alone");
        for (ItemStack s : List.of(gun, pocketed)) s.getTag().putLong(Firing.RELOAD_UNTIL, now);
        h.assertTrue(!Firing.ready(gun, now), "run out but not settled: no charge can begin");
        gun.inventoryTick(h.getLevel(), p, 0, true);
        pocketed.inventoryTick(h.getLevel(), p, 5, false);
        h.assertTrue(Firing.charge(gun) == 6 && Firing.roundsCarried(p, gun) == 14 && Firing.ready(gun, now), "the weapon in the hand is loaded as its reload ends: " + Firing.charge(gun));
        h.assertTrue(Firing.charge(pocketed) == 0 && pocketed.getTag().contains(Firing.RELOAD_UNTIL), "one put away is not, until it is held again");
        gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(p.isUsingItem() && p.getUseItem() == gun, "and the first press after the reload starts the charge");
        p.stopUsingItem();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void taking_a_loaded_weapon_apart_at_the_machine_drops_its_rounds_in_stacks_of_their_own_size(GameTestHelper h) {
        net.minecraft.core.BlockPos rel = new net.minecraft.core.BlockPos(3, 2, 3);
        h.setBlock(rel, com.mrgregles.bsp_weapons.registry.ModBlocks.WEAPON_ASSEMBLER.get());
        if (!(h.getBlockEntity(rel) instanceof com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity machine)) throw new net.minecraft.gametest.framework.GameTestAssertException("the Assembler has its block entity");
        net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(h.absolutePos(rel)).inflate(3);
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around).forEach(net.minecraft.world.entity.Entity::discard);
        // a rifle with a Magazine holds more rounds than one stack of them
        ItemStack rifle = ModItems.weapon(RIFLE).of(new WeaponSpec(RIFLE, 5, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.CELL, id("magazine"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.S, List.of()));
        int capacity = (int) Math.round(Firing.sheetOf(rifle).get(Stat.CAPACITY));
        rifle.getTag().putInt(Firing.CHARGE, capacity);
        int most = ModItems.ENERGY_ROUND.get().getMaxStackSize();
        h.assertTrue(capacity > most, "the rifle holds more than a stack of rounds: " + capacity + " against " + most);
        machine.items().setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.OUTPUT, rifle);
        machine.items().setStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get()));
        boolean rule = h.getLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS);
        String why;
        try {
            h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS).set(false, h.getLevel().getServer()); // the rule for block drops does not decide these
            why = machine.run(com.mrgregles.bsp_weapons.assembler.Assembly.OP_TAKE_APART, net.minecraft.util.RandomSource.create(1));
        } finally {
            h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS).set(rule, h.getLevel().getServer());
        }
        h.assertTrue(why == null && machine.items().getStackInSlot(com.mrgregles.bsp_weapons.assembler.Assembly.OUTPUT).isEmpty(), "taken apart: " + why);
        List<net.minecraft.world.entity.item.ItemEntity> drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around);
        int total = drops.stream().mapToInt(d -> d.getItem().getCount()).sum();
        h.assertTrue(total == capacity && drops.stream().allMatch(d -> d.getItem().is(ModItems.ENERGY_ROUND.get()) && d.getItem().getCount() <= most), "every round comes back, none in a stack over " + most + ": " + drops.stream().map(d -> d.getItem().getCount()).toList() + " of " + capacity);
        drops.forEach(net.minecraft.world.entity.Entity::discard);
        for (int i = 0; i < com.mrgregles.bsp_weapons.assembler.Assembly.SLOTS; i++) machine.items().setStackInSlot(i, ItemStack.EMPTY);
        h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void its_slug_and_engram_have_recipes_and_its_engram_is_in_the_rare_chests_only(GameTestHelper h) throws Exception {
        FabricatingRecipe slug = Fabricating.recipe(h.getLevel(), id("heavy_slug"));
        h.assertTrue(slug != null && slug.kind().equals(FabricatingRecipe.ROUND) && Need.ofTag("forge:ingots/iron", 1).equals(slug.material()) && Need.ofTag("forge:ingots/tetrium", 1).equals(slug.extra())
                && slug.result().is(ModItems.HEAVY_SLUG.get()) && slug.result().getCount() == 4, "one Iron and one Tetrium make four Heavy Slugs: " + (slug == null ? null : slug.material() + " + " + slug.extra() + " -> " + slug.result()));
        FabricatingRecipe engram = Fabricating.recipe(h.getLevel(), id("longshot_lance_engram"));
        h.assertTrue(engram != null && engram.kind().equals(FabricatingRecipe.ENGRAM) && Need.ofTag("forge:ingots/illyrium", 8).equals(engram.material()) && Need.ofItem("bsp_weapons:blank_engram", 1).equals(engram.extra())
                && engram.result().is(ModItems.ENGRAMS.get(2).get()), "its Engram: eight Illyrium and a Blank Engram");
        JsonObject common = modifier(h, "engrams_common"), rare = modifier(h, "engrams_rare");
        int at = -1;
        for (int i = 0; i < common.getAsJsonArray("engrams").size(); i++) if (common.getAsJsonArray("engrams").get(i).getAsString().equals("bsp_weapons:longshot_lance_engram")) at = i;
        h.assertTrue(at >= 0 && common.getAsJsonArray("weights").get(at).getAsInt() == 0 && rare.getAsJsonArray("engrams").get(at).getAsString().equals("bsp_weapons:longshot_lance_engram") && rare.getAsJsonArray("weights").get(at).getAsInt() == 1,
                "ordinary chests never hold its Engram; the rare ones do: " + common.getAsJsonArray("weights") + " and " + rare.getAsJsonArray("weights"));
        h.assertTrue(common.getAsJsonArray("weights").get(0).getAsInt() == 2 && common.getAsJsonArray("weights").get(1).getAsInt() == 1, "the pistol's and the rifle's weights in ordinary chests are as they were");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void every_item_has_a_model_and_the_lances_nodes_light_with_its_charge(GameTestHelper h) {
        // a model file for every item of the mod: an item without one is drawn as the game's missing-model cube
        List<String> missing = new ArrayList<>();
        for (var entry : net.minecraftforge.registries.ForgeRegistries.ITEMS.getEntries()) {
            ResourceLocation item = entry.getKey().location();
            if (item.getNamespace().equals(BspWeapons.MODID) && LanceGameTests.class.getResource("/assets/" + BspWeapons.MODID + "/models/item/" + item.getPath() + ".json") == null) missing.add(item.getPath());
        }
        h.assertTrue(new java.util.HashSet<>(missing).equals(PendingLooks.MODELS), "items with no model are those whose look is still to be drawn, and no other: " + missing);
        for (int stock = 0; stock < 3; stock++) for (int chips = 0; chips <= WeaponItem.LAMPS; chips++) {
            String name = stock == 0 && chips == 0 ? "longshot_lance" : "longshot_lance_s" + stock + "_c" + chips;
            h.assertTrue(LanceGameTests.class.getResource("/assets/" + BspWeapons.MODID + "/models/item/" + name + ".json") != null, "the Lance's model for stock " + stock + " and " + chips + " lamps");
        }
        // the nodes: dark, then lit one by one from the breech, then all gold
        h.assertTrue(WeaponItem.NODE_TINT == 16 && WeaponItem.NODES == 5 && WeaponItem.ROUND_TINT == 21 && WeaponItem.STRAKE_TINT == 29 && WeaponItem.TINT_COUNT == 42, "the nodes are tints 16 to 20, after the stock's, a magazine's windows 21 to 28, and the Siege Launcher's own 29 to 41");
        int[] lit = new int[6];
        double[] at = {0, 0.1, 0.39, 0.41, 0.99, 1};
        for (int i = 0; i < at.length; i++) for (int n = 0; n < 5; n++) if (WeaponItem.nodeColour(n, at[i]) != WeaponItem.NODE_DARK) lit[i]++;
        h.assertTrue(java.util.Arrays.equals(lit, new int[]{0, 1, 2, 3, 5, 5}), "none, then one more for each fifth of the charge: " + java.util.Arrays.toString(lit));
        h.assertTrue(WeaponItem.nodeColour(0, 0.5) == WeaponItem.NODE_LIT && WeaponItem.nodeColour(4, 0.5) == WeaponItem.NODE_DARK && WeaponItem.nodeColour(0, 1) == WeaponItem.NODE_FULL && WeaponItem.nodeColour(4, 1) == WeaponItem.NODE_FULL && WeaponItem.nodeColour(2, Double.NaN) == WeaponItem.NODE_DARK,
                "lit from the breech forward, every one gold when the charge is complete");
        ItemStack gun = ModItems.weapon(LANCE).of(plain(1));
        h.assertTrue(WeaponItem.colourOf(gun, WeaponItem.NODE_TINT) == WeaponItem.NODE_DARK && WeaponItem.colourOf(gun, WeaponItem.NODE_TINT + 4) == WeaponItem.NODE_DARK, "a Lance nobody is charging shows its nodes dark");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "lance")
    public void it_lies_under_the_dome_as_long_as_the_pistol_and_the_bars_hold_its_figures(GameTestHelper h) throws Exception {
        float voxel = AssemblerLook.voxel(LANCE);
        h.assertTrue(Math.abs(voxel * AssemblerLook.LANCE_LENGTH - AssemblerLook.PISTOL_LENGTH) < 1e-4 && Math.abs(AssemblerLook.fit(LANCE) - voxel / AssemblerLook.LANCE_UNIT) < 1e-6, "the Lance's voxel is smaller still, so it lies as long as the pistol");
        // the lengths the layout uses are the generated model's own: its longest model is LANCE_LENGTH voxels at LANCE_UNIT a voxel
        JsonObject model;
        try (var reader = new InputStreamReader(LanceGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/longshot_lance_s2_c9.json"))) {
            model = JsonParser.parseReader(reader).getAsJsonObject();
        }
        double front = -1e9, back = 1e9;
        for (var e : model.getAsJsonArray("elements")) {
            front = Math.max(front, e.getAsJsonObject().getAsJsonArray("to").get(2).getAsDouble());
            back = Math.min(back, e.getAsJsonObject().getAsJsonArray("from").get(2).getAsDouble());
        }
        h.assertTrue(Math.abs((front - back) - AssemblerLook.LANCE_LENGTH * AssemblerLook.LANCE_UNIT) < 1e-3 && back >= -16 && front <= 32, "the longest model is 83 voxels at 0.57 units and inside a model's bounds: " + back + " to " + front);
        for (PartKind kind : PartKind.values()) {
            Vec3 place = AssemblerLook.place(LANCE, kind);
            for (float spread : new float[]{0, 1}) {
                double along = AssemblerLook.DOME.x + place.z * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                double deep = AssemblerLook.DOME.z + place.y * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                h.assertTrue(along > 1.5 && along < 14.5 && deep > 1.5 && deep < 9.5, "the Lance's " + kind + " at spread " + spread + " stays under the dome: " + along + ", " + deep);
            }
        }
        h.assertTrue(AssemblerLook.place(LANCE, PartKind.STOCK).z < AssemblerLook.place(LANCE, PartKind.GRIP).z && AssemblerLook.place(LANCE, PartKind.GRIP).z < AssemblerLook.place(LANCE, PartKind.CORE).z
                && AssemblerLook.place(LANCE, PartKind.CORE).z < AssemblerLook.place(LANCE, PartKind.CELL).z && AssemblerLook.place(LANCE, PartKind.CELL).z < AssemblerLook.place(LANCE, PartKind.BARREL).z, "stock, grip, Core, cell, prongs from back to front");
        h.assertTrue(AssemblerLook.place(LANCE, PartKind.OPTIC).x < AssemblerLook.place(LANCE, PartKind.CORE).x, "the scope is off to the weapon's left");
        double reach = AssemblerLook.LANCE_LENGTH / 2 * AssemblerLook.HOLO_VOXEL * voxel;
        h.assertTrue(AssemblerLook.HOLO.x - reach > 16 && AssemblerLook.HOLO.x + reach < 32 && AssemblerLook.HOLO.z + reach < 11 && AssemblerLook.HOLO.z - reach > 0, "the turning Lance stays over the console, clear of the panel");
        h.assertTrue(AssemblerLook.voxel(RIFLE) > voxel && AssemblerLook.voxel(PISTOL) == 1, "the rifle and the pistol are as they were");
        // the bars: every weapon's figure shows, a larger one is longer, and none runs off the end
        Sheet lance = SheetCalculator.compute(plain(1));
        double pistolDamage = WeaponData.pattern(PISTOL).base().get(Stat.DAMAGE), pistolRange = WeaponData.pattern(PISTOL).base().get(Stat.RANGE);
        h.assertTrue(StatBars.share(Stat.DAMAGE, pistolDamage) > 0.2 && StatBars.share(Stat.DAMAGE, lance.get(Stat.DAMAGE)) > StatBars.share(Stat.DAMAGE, pistolDamage) && StatBars.share(Stat.DAMAGE, lance.get(Stat.DAMAGE)) < 0.7 && StatBars.share(Stat.DAMAGE, 55.2) < 1,
                "Damage: the pistol's 4 still shows, the Lance's 30 is longer, the best of 55 does not fill it: " + StatBars.share(Stat.DAMAGE, pistolDamage) + ", " + StatBars.share(Stat.DAMAGE, lance.get(Stat.DAMAGE)));
        h.assertTrue(StatBars.share(Stat.RANGE, pistolRange) > 0.2 && StatBars.share(Stat.RANGE, lance.get(Stat.RANGE)) == 1 && StatBars.share(Stat.RANGE, 1000) == 1, "Range: the pistol's 24 shows and the Lance's 400 fills the bar and no more");
        for (Stat stat : Stat.values()) {
            h.assertTrue(StatBars.most(stat) > 0 && StatBars.share(stat, 0) == 0 && StatBars.share(stat, -3) == 0 && StatBars.share(stat, Double.NaN) == 0 && StatBars.share(stat, StatBars.most(stat)) == 1 && StatBars.share(stat, StatBars.most(stat) / 4) == 0.5,
                    stat + ": nothing is no bar, the most fills it, a quarter of the most is half a bar");
            for (ResourceLocation weapon : List.of(PISTOL, RIFLE, LANCE)) h.assertTrue(WeaponData.pattern(weapon).base().get(stat) <= StatBars.most(stat), weapon + "'s base " + stat + " is within its bar");
        }
        // the tooltip lists Charge time and Block damage for a weapon that has them, and not for one that has not
        List<net.minecraft.network.chat.Component> lines = new ArrayList<>(), pistolLines = new ArrayList<>();
        ItemStack gun = ModItems.weapon(LANCE).of(plain(1));
        gun.getItem().appendHoverText(gun, null, lines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        ItemStack pistol = ModItems.weapon(PISTOL).of(new WeaponSpec(PISTOL, 1, plain(1).parts().subList(0, 4), Rarity.NORMAL, List.of()));
        pistol.getItem().appendHoverText(pistol, null, pistolLines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        h.assertTrue(has(lines, "stat.bsp_weapons.charge_time") && has(lines, "stat.bsp_weapons.block_damage") && !has(pistolLines, "stat.bsp_weapons.charge_time") && !has(pistolLines, "stat.bsp_weapons.block_damage") && pistolLines.size() + 3 == lines.size(),
                "the Lance's tooltip names its Charge time and Block damage; the pistol's is as it was (the Lance has a stock's line more): " + lines.size() + " and " + pistolLines.size());
        h.succeed();
    }

    private static boolean has(List<net.minecraft.network.chat.Component> lines, String key) {
        return lines.stream().anyMatch(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals(key));
    }

    private static JsonObject modifier(GameTestHelper h, String name) throws Exception {
        var resource = h.getLevel().getServer().getResourceManager().getResourceOrThrow(new ResourceLocation(BspWeapons.MODID, "loot_modifiers/" + name + ".json"));
        try (var reader = new InputStreamReader(resource.open())) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
