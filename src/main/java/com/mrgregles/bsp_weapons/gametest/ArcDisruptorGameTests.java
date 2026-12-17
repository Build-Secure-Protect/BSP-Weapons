package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModEffects;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.PulseEntity;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import com.mrgregles.bsp_weapons.assembler.AssemblerLook;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.weapon.BackCarry;
import com.mrgregles.bsp_weapons.weapon.ShoulderFit;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * The Arc Disruptor as data and an item (D374 to D406): its class and sheet, how its Disruption and Drain grow, its two
 * emitters, what a pulse costs, its overheat, and the EMP Cell's effect on it and on the other energy weapons (D385).
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ArcDisruptorGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation ARC = id("arc_disruptor"), PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static WeaponSpec arc(int tier, String barrel, String cell, Rarity roll) {
        return new WeaponSpec(ARC, tier, List.of(
                new PartSpec(PartKind.BARREL, id(barrel), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id(cell), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), roll, List.of());
    }

    private static ItemStack gun(WeaponSpec spec) {
        ItemStack stack = ModItems.weapon(spec.pattern()).of(spec);
        if (WeaponEnergy.holdsEnergy(stack)) WeaponEnergy.setStored(stack, WeaponEnergy.capacity(stack));
        return stack;
    }

    private static WeaponSpec pistol(String cell) {
        return new WeaponSpec(PISTOL, 1, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id(cell), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    private static ServerPlayer shooter(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f); // along +x
        TestPlayers.setMode(p, GameType.SURVIVAL);
        return p;
    }

    private static List<LaserBoltEntity> shotsOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(64)).stream().filter(b -> b.getOwner() == p).toList();
    }

    @GameTest(template = EMPTY, batch = "arc_disruptor")
    public void the_arc_disruptor_is_a_class_with_its_sheet_and_its_disruption_and_drain_grow_to_their_ceilings(GameTestHelper h) {
        Pattern p = WeaponData.pattern(ARC);
        h.assertTrue(p != null && p.pulse() != null && p.overheat() != null && p.noSprint() && !p.shoulder() && p.slung() && p.onBack() && p.earlyShot() == 0 && Damage.EMP.location().equals(p.damageType()), "the class is there: " + p);
        h.assertTrue(p.pulse().energy() == 4 && p.pulse().growth() == 0.475 && p.pulse().disruptCap() == 6 && p.pulse().drainCap() == 50 && p.overheat().coolSeconds() == 80 && p.overheat().lockTicks() == 200 && p.overheat().wear() == 15, "its pulse and its overheat as decided");
        h.assertTrue(p.signature() != null && p.signature().count() == 6 && p.slots().equals(List.of(PartKind.BARREL, PartKind.CELL, PartKind.GRIP, PartKind.OPTIC, PartKind.STOCK)), "six Charged Magnatite and the rifle's five slots");
        h.assertTrue(ModItems.weapon(ARC) != null && List.of(ModItems.WEAPONS).contains("arc_disruptor"), "it is an item");

        WeaponSpec plain = arc(1, "focused_barrel", "energy_cell", Rarity.NORMAL);
        h.assertTrue(Validation.isValid(plain), "a plain Tier I build is a weapon");
        Sheet base = p.base(), one = SheetCalculator.compute(plain);
        h.assertTrue(base.get(Stat.DAMAGE) == 2 && base.get(Stat.RANGE) == 32 && base.get(Stat.FIRE_RATE) == 0.5 && base.get(Stat.CHARGE_TIME) == 1 && base.get(Stat.CAPACITY) == 6 && base.get(Stat.HEAT_CAP) == 100 && base.get(Stat.DURABILITY) == 300 && base.get(Stat.PIERCING) == 0 && base.get(Stat.BLOCK_DAMAGE) == 0, "the class's sheet as decided");
        h.assertTrue(near(one.get(Stat.DISRUPTION), 3) && near(one.get(Stat.DRAIN), 25) && near(one.get(Stat.BURST), 3) && near(one.get(Stat.SHOT_SPEED), 1), "at Tier I: three seconds, a quarter, three blocks, a block a tick: " + one);

        // a Core's tier and the weapon's roll add the class's share; the top reaches the ceilings and stops there
        double tierFive = WeaponsConfig.tierMultiplier(5), s = WeaponsConfig.rarityWeaponMultiplier(Rarity.S);
        Sheet five = SheetCalculator.compute(arc(5, "focused_barrel", "energy_cell", Rarity.NORMAL)), top = SheetCalculator.compute(arc(5, "focused_barrel", "energy_cell", Rarity.S));
        double expected = 3 * (1 + (tierFive - 1) * 0.475);
        h.assertTrue(near(five.get(Stat.DISRUPTION), Math.min(6, expected)) && five.get(Stat.DISRUPTION) > 4 && five.get(Stat.DISRUPTION) < 6, "Tier V plain is between: " + five.get(Stat.DISRUPTION) + " for " + expected);
        h.assertTrue(near(five.get(Stat.DRAIN), Math.min(50, 25 * (1 + (tierFive - 1) * 0.475))), "its Drain by the same share: " + five.get(Stat.DRAIN));
        h.assertTrue(3 * (1 + (tierFive * s - 1) * 0.475) >= 6 - 0.05 && top.get(Stat.DISRUPTION) <= 6 + 1e-9 && top.get(Stat.DISRUPTION) > 5.9 && top.get(Stat.DRAIN) <= 50 + 1e-9 && top.get(Stat.DRAIN) > 49, "Tier V with an S roll is at the ceilings, six seconds and a half: " + top.get(Stat.DISRUPTION) + ", " + top.get(Stat.DRAIN));
        h.assertTrue(near(five.get(Stat.BURST), 3) && near(top.get(Stat.BURST), 3) && near(top.get(Stat.SHOT_SPEED), 1) && top.get(Stat.DAMAGE) < 5, "the burst and the ball's speed never grow, and its Damage stays small: " + top.get(Stat.DAMAGE));

        // its own emitters (D405)
        Sheet flood = SheetCalculator.compute(arc(1, "flood_cage", "energy_cell", Rarity.NORMAL)), needle = SheetCalculator.compute(arc(1, "needle_coil", "energy_cell", Rarity.NORMAL));
        h.assertTrue(near(flood.get(Stat.BURST), 4) && near(flood.get(Stat.RANGE), base.get(Stat.RANGE) * 0.75), "a Flood Cage reaches four blocks and a quarter less far: " + flood.get(Stat.BURST) + ", " + flood.get(Stat.RANGE));
        h.assertTrue(near(needle.get(Stat.BURST), 2) && near(needle.get(Stat.RANGE), base.get(Stat.RANGE) * 1.5) && near(needle.get(Stat.SHOT_SPEED), 1.5), "a Needle Coil reaches two, half again as far and as fast: " + needle.get(Stat.BURST) + ", " + needle.get(Stat.RANGE) + ", " + needle.get(Stat.SHOT_SPEED));
        List<PartSpec> wrong = new ArrayList<>(pistol("energy_cell").parts());
        wrong.set(0, new PartSpec(PartKind.BARREL, id("flood_cage"), id("iron"), Rarity.NORMAL));
        h.assertTrue(!Validation.isValid(new WeaponSpec(PISTOL, 1, wrong, Rarity.NORMAL, List.of())), "a Flood Cage on a pistol is no weapon");

        // the EMP Cell on it: half again of Disruption, thirty in a hundred less Damage (D385)
        Sheet cell = SheetCalculator.compute(arc(1, "focused_barrel", "emp_cell", Rarity.NORMAL));
        h.assertTrue(near(cell.get(Stat.DISRUPTION), 4.5) && near(cell.get(Stat.DRAIN), 25), "an EMP Cell makes three seconds four and a half: " + cell.get(Stat.DISRUPTION));
        h.assertTrue(SheetCalculator.compute(arc(5, "focused_barrel", "emp_cell", Rarity.S)).get(Stat.DISRUPTION) <= 6 + 1e-9, "and never past the ceiling");
        // no other class has these four
        Sheet other = SheetCalculator.compute(pistol("emp_cell"));
        h.assertTrue(other.get(Stat.DISRUPTION) == 0 && other.get(Stat.DRAIN) == 0 && other.get(Stat.BURST) == 0, "a pistol's sheet has none of them, EMP Cell or not: " + other);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "arc_disruptor")
    public void it_throws_a_ball_with_its_sheet_s_figures_spends_four_shots_of_energy_and_overheats_on_the_fifth(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ItemStack gun = gun(arc(1, "focused_barrel", "energy_cell", Rarity.NORMAL));
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 2));
            int perShot = WeaponEnergy.perShot(gun);
            h.assertTrue(perShot == 4 * WeaponsConfig.ENERGY_PER_SHOT.get() && WeaponEnergy.capacity(gun) == 6 * perShot && Firing.shots(gun) == 6, "a pulse costs four shots' worth and a full Cell is six: " + perShot + ", " + WeaponEnergy.capacity(gun));
            h.assertTrue(WeaponItem.charges(gun) && Firing.chargeTicks(gun) == 20, "it is charged for a second");
            h.assertTrue(Firing.coolSeconds(gun) == 80 && Firing.overheatLockTicks(gun) == 801 && Firing.overheatWear(gun) == 15, "its own cooling and cost, and no lock longer than two pulses' heat takes to go");
            h.assertTrue(Firing.overheatLock(gun, 100, 25, 100) == 401 && Firing.overheatLock(gun, 115, 25, 100) == 641 && Firing.overheatLock(gun, 125, 25, 100) == 801 && Firing.overheatLock(gun, 76, 25, 100) == 200, "an overheat locks it until there is room for a pulse: twenty seconds from full, longer from further over, never less than its ten (D445)");
            h.assertTrue(Firing.roomTicks(25, 100, 80) == 401 && Firing.roomTicks(25, 100, 8) == 41 && Firing.roomTicks(0, 100, 80) == 1 && Firing.roomTicks(500, 100, 80) == 1200 && Firing.roomTicks(25, 200, 80) == 201, "the lock is the time one pulse's heat takes to go, and a tick");
            long now = h.getLevel().getGameTime();
            for (int shot = 1; shot <= 5; shot++) {
                h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE, "pulse " + shot + " fires: " + Firing.check(gun, now, p));
                List<LaserBoltEntity> out = shotsOf(h, p);
                h.assertTrue(out.size() == 1 && out.get(0) instanceof PulseEntity, "one ball: " + out);
                PulseEntity ball = (PulseEntity) out.get(0);
                if (shot == 1) {
                    Sheet sheet = Firing.sheetOf(gun);
                    h.assertTrue(near(ball.burst(), 3) && ball.disruptTicks() == 60 && near(ball.drain(), 0.25) && near(ball.damage(), sheet.get(Stat.DAMAGE)) && near(ball.range(), sheet.get(Stat.RANGE)) && near(ball.getDeltaMovement().length(), 1.0),
                            "it carries the sheet's figures and flies a block a tick: " + ball.burst() + ", " + ball.disruptTicks() + ", " + ball.drain() + ", " + ball.damage() + ", " + ball.range());
                    h.assertTrue(Firing.shots(gun) == 5 && WeaponEnergy.stored(gun) == 5 * perShot && near(Firing.heat(gun, now), 25), "one pulse of energy and a quarter of its heat");
                }
                ball.discard();
                if (shot < 5) { // two seconds pass: its stamps are moved back, as the clock would move on
                    h.assertTrue(!Firing.locked(gun, now), "not overheated after pulse " + shot);
                    CompoundTag t = gun.getTag();
                    t.putLong(Firing.LAST_SHOT, t.getLong(Firing.LAST_SHOT) - 40);
                    t.putLong(Firing.HEAT_AT, t.getLong(Firing.HEAT_AT) - 40);
                }
            }
            h.assertTrue(Firing.locked(gun, now) && gun.getTag().getLong(Firing.LOCKED_UNTIL) == now + 641 && Math.abs(gun.getTag().getDouble(Firing.HEAT) - 115) < 1e-6 && Firing.check(gun, now, p) == Firing.Refusal.LOCKED, "the fifth pulse in a row overheats it until there is room for another");
            h.assertTrue(gun.getDamageValue() == 5 * 2 + 15, "five pulses of wear and the overheat's fifteen: " + gun.getDamageValue());
            // a tick before the lock ends it is still locked; when it ends, the next pulse fires and does not overheat it again (D445)
            CompoundTag stamps = gun.getTag();
            for (String stamp : new String[] {Firing.LOCKED_UNTIL, Firing.HEAT_AT, Firing.LAST_SHOT}) stamps.putLong(stamp, stamps.getLong(stamp) - 640);
            h.assertTrue(Firing.locked(gun, now) && Firing.check(gun, now, p) == Firing.Refusal.LOCKED, "thirty-two seconds on, with the heat it went over by still going, it is locked for one tick more");
            for (String stamp : new String[] {Firing.LOCKED_UNTIL, Firing.HEAT_AT, Firing.LAST_SHOT}) stamps.putLong(stamp, stamps.getLong(stamp) - 1);
            h.assertTrue(!Firing.locked(gun, now) && Firing.heat(gun, now) < 75 && Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE, "then it fires");
            h.assertTrue(!Firing.locked(gun, now) && Firing.heat(gun, now) < 100 && gun.getDamageValue() == 6 * 2 + 15, "and that pulse does not overheat it: " + Firing.heat(gun, now));
            shotsOf(h, p).forEach(LaserBoltEntity::discard);
            // the fastest rhythm the rules allow, overheats taken as they come: every pulse still has to be cooled off (D445)
            ItemStack driven = gun(arc(1, "focused_barrel", "energy_cell", Rarity.NORMAL));
            long waited = 0;
            int pulses = 40, overheats = 0;
            for (int n = 1; n <= pulses; n++) {
                CompoundTag t = driven.getOrCreateTag();
                long wait = n == 1 ? 0 : Math.max(60, t.getLong(Firing.LOCKED_UNTIL) - now); // the two-second wait and the second's charge, or the lock
                for (String stamp : new String[] {Firing.LOCKED_UNTIL, Firing.HEAT_AT, Firing.LAST_SHOT}) if (t.contains(stamp)) t.putLong(stamp, t.getLong(stamp) - wait);
                waited += wait;
                WeaponEnergy.setStored(driven, WeaponEnergy.capacity(driven));
                driven.setDamageValue(0);
                h.assertTrue(Firing.tryFire(h.getLevel(), p, driven) == Firing.Refusal.NONE, "pulse " + n + " fires when its wait is over");
                if (Firing.locked(driven, now)) overheats++;
                shotsOf(h, p).forEach(LaserBoltEntity::discard);
            }
            h.assertTrue(overheats >= 5 && waited >= (pulses - 6) * 400L, "forty pulses fired as fast as it lets them take as long as thirty-four at one every twenty seconds: " + waited + " ticks, " + overheats + " overheats");
            // a heat no weapon writes is taken as full, never as none
            driven.getTag().putDouble(Firing.HEAT, Double.NaN);
            driven.getTag().putLong(Firing.HEAT_AT, now);
            h.assertTrue(Firing.heat(driven, now) == 100, "a heat that is no number reads as full");
            // Disrupted hands cannot fire it: it is an energy weapon
            ItemStack fresh = gun(arc(1, "focused_barrel", "energy_cell", Rarity.NORMAL));
            h.assertTrue(Disruption.apply(p, null, 60) && Firing.check(fresh, now, p) == Firing.Refusal.DISRUPTED, "its own kind of hit locks it too");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "arc_disruptor", timeoutTicks = 200)
    public void an_emp_cell_on_another_energy_weapon_disrupts_for_a_second_and_no_more(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            h.assertTrue(WeaponData.partType(id("emp_cell")).disrupt() == 1 && WeaponData.partType(id("energy_cell")).disrupt() == 0, "the EMP Cell names a second; no other cell does");
            h.assertTrue(Firing.cellDisruptTicks(pistol("emp_cell")) == 20 && Firing.cellDisruptTicks(pistol("energy_cell")) == 0, "twenty ticks with it, none without");
            // what the tooltips say of it: the Cell names its second, a pistol built with one says its hits Disrupt, the Arc Disruptor says it throws a pulse
            java.util.function.Function<ItemStack, String> tip = stack -> {
                List<net.minecraft.network.chat.Component> lines = new ArrayList<>();
                stack.getItem().appendHoverText(stack, null, lines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
                StringBuilder keys = new StringBuilder();
                for (net.minecraft.network.chat.Component line : lines) if (line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) keys.append(t.getKey()).append(java.util.Arrays.toString(t.getArgs())).append(' ');
                return keys.toString();
            };
            String cell = tip.apply(ModItems.part(id("emp_cell")).of(id("iron"), Rarity.NORMAL)), plainCell = tip.apply(ModItems.part(id("energy_cell")).of(id("iron"), Rarity.NORMAL));
            h.assertTrue(cell.contains("tooltip.bsp_weapons.part_disrupt[1]") && !plainCell.contains("part_disrupt"), "the EMP Cell's tooltip names its second, no other cell's does: " + cell);
            String withTip = tip.apply(gun(pistol("emp_cell"))), withoutTip = tip.apply(gun(pistol("energy_cell"))), arcTip = tip.apply(gun(arc(1, "focused_barrel", "emp_cell", Rarity.NORMAL)));
            h.assertTrue(withTip.contains("tooltip.bsp_weapons.cell_disrupt[1]") && !withTip.contains("tooltip.bsp_weapons.pulse") && !withoutTip.contains("cell_disrupt"), "a pistol with an EMP Cell says its hits Disrupt for a second: " + withTip);
            h.assertTrue(arcTip.contains("tooltip.bsp_weapons.pulse") && !arcTip.contains("cell_disrupt") && arcTip.contains("stat.bsp_weapons.disruption") && arcTip.contains("stat.bsp_weapons.drain") && arcTip.contains("stat.bsp_weapons.burst"), "the Arc Disruptor says it throws a pulse and lists Disruption, Drain and Burst: " + arcTip);
            h.assertTrue(com.mrgregles.bsp_weapons.item.PartItem.seconds(1) .equals("1") && com.mrgregles.bsp_weapons.item.PartItem.seconds(1.5).equals("1.5"), "seconds are written whole where they are whole");
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 6));
            // a weapon that loads rounds is no energy weapon whatever its Cell: an EMP Cell gives its slug nothing (D385)
            ItemStack lance = ModItems.weapon(id("longshot_lance")).of(new WeaponSpec(id("longshot_lance"), 1, List.of(
                    new PartSpec(PartKind.BARREL, id("longshot_rails"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.CELL, id("emp_cell"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("long_scope"), id("iron"), Rarity.NORMAL),
                    new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
            h.assertTrue(!WeaponEnergy.holdsEnergy(lance) && !tip.apply(lance).contains("cell_disrupt"), "a Lance built with an EMP Cell loads rounds and says nothing of Disrupting: " + tip.apply(lance));
            Zombie z = h.spawn(EntityType.HUSK, new BlockPos(7, 2, 6));
            z.setNoAi(true);
            ItemStack with = gun(pistol("emp_cell")), without = gun(pistol("energy_cell")), rifle = gun(arc(1, "focused_barrel", "emp_cell", Rarity.NORMAL));
            h.assertTrue(Firing.tryFire(h.getLevel(), p, without) == Firing.Refusal.NONE && shotsOf(h, p).get(0).disruptTicks() == 0, "a plain pistol's lance Disrupts nobody");
            shotsOf(h, p).forEach(LaserBoltEntity::discard);
            h.assertTrue(Firing.tryFire(h.getLevel(), p, rifle) == Firing.Refusal.NONE && shotsOf(h, p).get(0) instanceof PulseEntity ball && ball.disruptTicks() == 90, "the Arc Disruptor with an EMP Cell Disrupts for four and a half seconds");
            shotsOf(h, p).forEach(LaserBoltEntity::discard);
            h.assertTrue(Firing.tryFire(h.getLevel(), p, with) == Firing.Refusal.NONE && shotsOf(h, p).size() == 1 && shotsOf(h, p).get(0).disruptTicks() == 20 && !(shotsOf(h, p).get(0) instanceof PulseEntity), "an EMP Cell pistol fires a lance that Disrupts for a second");
            h.succeedWhen(() -> {
                h.assertTrue(shotsOf(h, p).isEmpty(), "the lance has landed");
                h.assertTrue(z.getHealth() < z.getMaxHealth() && z.getLastDamageSource() != null && z.getLastDamageSource().is(Damage.LASER), "it hit the husk as a laser");
                h.assertTrue(z.getPersistentData().contains(Disruption.SAFE_UNTIL), "and Disrupted it");
                h.assertTrue(!z.hasEffect(ModEffects.SHOCKED.get()), "and no more than that: it is not Shocked");
                z.discard();
            });
        });
    }

    /** D395, D443: in the hands like the rifle, across the back while it waits in the hotbar; whole under the dome and on the PLAN tab. */
    @GameTest(template = EMPTY, batch = "arc_disruptor")
    public void it_hangs_across_the_back_in_the_hotbar_and_lies_under_the_dome_as_long_as_the_pistol(GameTestHelper h) {
        ResourceLocation lanceId = id("longshot_lance"), rifleId = id("pulse_repeater_rifle");
        h.assertTrue(!WeaponData.pattern(lanceId).onBack() && !WeaponData.pattern(rifleId).slung() && !WeaponData.pattern(PISTOL).onBack()
                && WeaponData.pattern(id("mag_driver")).onBack() && !WeaponData.pattern(id("mag_driver")).slung(), "no other class is slung; the Mag Driver is on the back as a shoulder weapon");
        ItemStack gun = gun(arc(1, "flood_cage", "energy_cell", Rarity.NORMAL));
        h.assertTrue(WeaponItem.onBack(gun) && !WeaponItem.shoulder(gun) && !WeaponItem.onShoulder(gun) && !WeaponItem.onBack(new ItemStack(gun.getItem())) && !WeaponItem.onBack(ChargeGameTests.lance()),
                "a built one hangs on a back and is never drawn on a shoulder; a bare item of its class and a Lance do not");
        ShoulderFit.Fit fit = ShoulderFit.of(ARC);
        h.assertTrue(fit != null && Math.abs(fit.unit() - AssemblerLook.ARC_UNIT) < 1e-6 && fit.length() == AssemblerLook.ARC_LENGTH && fit.middle().length == 3 && fit.depth() == 7 && ShoulderFit.of(id("mag_driver")).depth() == ShoulderFit.DEPTH && ShoulderFit.of(lanceId) == null,
                "where it lies on a back is known; the Mag Driver's depth is the usual one and the Lance has no fit");
        ServerPlayer p = shooter(h, new BlockPos(2, 2, 13));
        p.getInventory().selected = 0;
        gun.getOrCreateTag().putLong(Firing.HEAT_AT, 5);
        p.getInventory().setItem(4, gun);
        ItemStack shown = BackCarry.of(p);
        h.assertTrue(shown.getItem() == gun.getItem() && WeaponItem.emitterShape(shown) == 1 && !shown.getTag().contains(Firing.HEAT_AT) && !shown.getTag().contains(WeaponEnergy.ENERGY), "in the hotbar and out of the hands it is told, as its build alone: " + shown.getTag());
        p.getInventory().selected = 4;
        h.assertTrue(BackCarry.of(p).isEmpty(), "in the hand it is not on the back");
        p.getInventory().selected = 0;
        p.getInventory().setItem(4, ItemStack.EMPTY);
        p.getInventory().setItem(20, gun);
        h.assertTrue(BackCarry.of(p).isEmpty(), "nor from deeper in the inventory");
        BackCarry.seen(-7_301, shown);
        h.assertTrue(BackCarry.same(BackCarry.seenOn(-7_301), shown), "a client keeps a slung weapon it was told of");
        BackCarry.seen(-7_301, ItemStack.EMPTY);
        // the class's carry crosses to the client
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        h.assertTrue(read.patterns().get(ARC).slung() && !read.patterns().get(ARC).shoulder() && !read.patterns().get(lanceId).slung() && read.patterns().get(id("mag_driver")).shoulder(), "the packet says which classes are slung");
        // under the dome and in the hologram (D443): its whole model, as long as the pistol, its parts at their own places
        float voxel = AssemblerLook.voxel(ARC);
        h.assertTrue(Math.abs(voxel * AssemblerLook.ARC_LENGTH - AssemblerLook.PISTOL_LENGTH) < 1e-4 && Math.abs(AssemblerLook.fit(ARC) - voxel / AssemblerLook.ARC_UNIT) < 1e-6, "it lies as long as the pistol");
        for (PartKind kind : PartKind.values()) {
            Vec3 place = AssemblerLook.place(ARC, kind);
            for (float spread : new float[]{0, 1}) {
                double along = AssemblerLook.DOME.x + place.z * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                double deep = AssemblerLook.DOME.z + place.y * (1 + AssemblerLook.SPREAD * spread) * AssemblerLook.WEAPON_VOXEL * voxel;
                h.assertTrue(along > 1.5 && along < 14.5 && deep > 1.5 && deep < 9.5, "its " + kind + " at spread " + spread + " stays under the dome: " + along + ", " + deep);
            }
        }
        h.assertTrue(AssemblerLook.place(ARC, PartKind.STOCK).z < AssemblerLook.place(ARC, PartKind.GRIP).z && AssemblerLook.place(ARC, PartKind.GRIP).z < AssemblerLook.place(ARC, PartKind.CORE).z
                && AssemblerLook.place(ARC, PartKind.CORE).z < AssemblerLook.place(ARC, PartKind.CELL).z && AssemblerLook.place(ARC, PartKind.CELL).z < AssemblerLook.place(ARC, PartKind.OPTIC).z
                && AssemblerLook.place(ARC, PartKind.OPTIC).z < AssemblerLook.place(ARC, PartKind.BARREL).z, "stock, grip, Core, cell, sight, emitter from back to front");
        double reach = AssemblerLook.ARC_LENGTH / 2 * AssemblerLook.HOLO_VOXEL * voxel;
        h.assertTrue(AssemblerLook.HOLO.x - reach > 16 && AssemblerLook.HOLO.x + reach < 32 && AssemblerLook.HOLO.z + reach < 11 && AssemblerLook.HOLO.z - reach > 0, "turning, it stays over the console");
        h.succeed();
    }

    /** A part gives a pulse's own figures whole, whatever the part's roll (D405, D385). */
    @GameTest(template = EMPTY, batch = "arc_disruptor")
    public void a_parts_roll_does_not_stretch_the_burst_the_pulse_speed_or_the_disruption(GameTestHelper h) {
        for (Rarity roll : Rarity.values()) {
            java.util.function.BiFunction<String, String, Sheet> built = (barrel, cell) -> SheetCalculator.compute(new WeaponSpec(ARC, 1, List.of(
                    new PartSpec(PartKind.BARREL, id(barrel), id("iron"), roll), new PartSpec(PartKind.CELL, id(cell), id("iron"), roll),
                    new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), roll), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), roll),
                    new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), roll)), Rarity.NORMAL, List.of()));
            Sheet flood = built.apply("flood_cage", "energy_cell"), needle = built.apply("needle_coil", "energy_cell"), cell = built.apply("focused_barrel", "emp_cell");
            h.assertTrue(near(flood.get(Stat.BURST), 4) && near(flood.get(Stat.SHOT_SPEED), 1) && near(flood.get(Stat.DISRUPTION), 3) && near(flood.get(Stat.DRAIN), 25), "a Flood Cage of a " + roll + " roll bursts four blocks: " + flood.get(Stat.BURST));
            h.assertTrue(near(needle.get(Stat.BURST), 2) && near(needle.get(Stat.SHOT_SPEED), 1.5), "a Needle Coil of a " + roll + " roll bursts two blocks at half again the speed: " + needle.get(Stat.BURST) + ", " + needle.get(Stat.SHOT_SPEED));
            h.assertTrue(near(cell.get(Stat.DISRUPTION), 4.5) && near(cell.get(Stat.BURST), 3), "an EMP Cell of a " + roll + " roll adds half again to Disruption: " + cell.get(Stat.DISRUPTION));
        }
        h.succeed();
    }
}
