package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.registry.ModEffects;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.EmpBurst;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.PulseEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An EMP's ball and its burst (D377, D379, D404), and a class's own cooling and overheat (D406). The ball is thrown
 * and the burst set off here as a shot would; the Arc Disruptor's own tests fire it from the item.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PulseGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static Zombie husk(GameTestHelper h, BlockPos at) {
        Zombie z = h.spawn(EntityType.HUSK, at);
        z.setNoAi(true);
        return z;
    }

    private static Pattern emp(Pattern.Pulse pulse, Pattern.Overheat overheat) {
        return new Pattern(id("test_emp"), WeaponKind.ENERGY, List.of(PartKind.BARREL), new Sheet(), null, 25, 2, 1, false, 1, 1, null, 0, 0, 0, 0, 0, true, Damage.EMP.location(), 0, false, 0, false, pulse, overheat);
    }

    private static boolean throwsOn(Runnable make) {
        try {
            make.run();
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    @GameTest(template = EMPTY, batch = "pulse_data")
    public void a_class_names_its_pulse_and_its_overheat_and_clients_are_told_both(GameTestHelper h) {
        for (String name : List.of("laser_pistol", "pulse_repeater_rifle", "longshot_lance", "mag_driver")) {
            Pattern p = WeaponData.pattern(id(name));
            h.assertTrue(p != null && p.pulse() == null && p.overheat() == null, name + " fires no pulse and cools by the config");
        }
        Pattern emp = emp(new Pattern.Pulse(4, 0.475, 6, 50), new Pattern.Overheat(80, 200, 15));
        h.assertTrue(emp.pulse().energy() == 4 && emp.pulse().growth() == 0.475 && emp.pulse().disruptCap() == 6 && emp.pulse().drainCap() == 50 && emp.overheat().coolSeconds() == 80 && emp.overheat().lockTicks() == 200 && emp.overheat().wear() == 15, "a class may name all seven");
        for (double bad : new double[]{0.5, 65, Double.NaN}) h.assertTrue(throwsOn(() -> new Pattern.Pulse(bad, 0.5, 6, 50)), "a cost of " + bad + " shots is refused");
        for (double bad : new double[]{-0.1, 1.1, Double.NaN}) h.assertTrue(throwsOn(() -> new Pattern.Pulse(4, bad, 6, 50)), "a growth of " + bad + " is refused");
        for (double bad : new double[]{-1, Pattern.Pulse.MAX_DISRUPT + 1, Double.NaN}) h.assertTrue(throwsOn(() -> new Pattern.Pulse(4, 0.5, bad, 50)), "a Disruption ceiling of " + bad + " is refused");
        for (double bad : new double[]{-1, 101, Double.NaN}) h.assertTrue(throwsOn(() -> new Pattern.Pulse(4, 0.5, 6, bad)), "a Drain ceiling of " + bad + " is refused");
        for (double bad : new double[]{0, 601, Double.NaN}) h.assertTrue(throwsOn(() -> new Pattern.Overheat(bad, 200, 15)), "a cooling of " + bad + " is refused");
        h.assertTrue(throwsOn(() -> new Pattern.Overheat(80, 0, 15)) && throwsOn(() -> new Pattern.Overheat(80, Pattern.Overheat.MAX_LOCK_TICKS + 1, 15)) && throwsOn(() -> new Pattern.Overheat(80, 200, -1)), "a lock or a wear out of bounds is refused");

        h.assertTrue(Integer.parseInt(WeaponsNetwork.PROTOCOL) >= 10, "the packet changed, so the protocol did (10, and later ones since)");
        Map<ResourceLocation, Pattern> patterns = new HashMap<>(WeaponData.patterns());
        patterns.put(emp.id(), emp);
        WeaponDataPacket current = WeaponDataPacket.current();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new WeaponDataPacket(current.materials(), current.bands(), current.partTypes(), patterns, current.catalysts(), current.augments(), current.turrets()).encode(buf);
        WeaponDataPacket read = WeaponDataPacket.decode(buf);
        Pattern told = read.patterns().get(emp.id()), driver = read.patterns().get(id("mag_driver"));
        h.assertTrue(told != null && emp.pulse().equals(told.pulse()) && emp.overheat().equals(told.overheat()), "the packet carries the pulse and the overheat: " + told);
        h.assertTrue(driver.pulse() == null && driver.overheat() == null && driver.damageCap() == 48 && driver.chargeInWait(), "and neither for the Mag Driver, whose other figures still arrive");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "pulse_data")
    public void a_class_with_its_own_cooling_overheats_on_the_fifth_pulse_and_keeps_one_up_every_twenty_seconds(GameTestHelper h) {
        // D406: capacity 100, 25 a pulse, cold from full in 80 seconds, a pulse every two seconds
        double heat = 0;
        int overheatedOn = 0;
        for (int shot = 1; shot <= 6 && overheatedOn == 0; shot++) {
            if (shot > 1) heat = Firing.cooled(heat, 40, 100, 80);
            heat += 25;
            if (heat >= 100) overheatedOn = shot;
        }
        h.assertTrue(overheatedOn == 5, "five pulses one after another overheat it: " + overheatedOn);
        heat = 0;
        for (int shot = 1; shot <= 50; shot++) {
            if (shot > 1) heat = Firing.cooled(heat, 400, 100, 80);
            heat += 25;
            h.assertTrue(heat < 100, "a pulse every twenty seconds never overheats it: " + heat + " at pulse " + shot);
        }
        h.assertTrue(Math.abs(Firing.cooled(100, 800, 100, 80) - 50) < 1e-9 && Firing.cooled(100, 1600, 100, 80) == 0 && Firing.cooled(100, 100_000, 100, 80) == 0, "half cold in forty seconds, cold in eighty, never below nothing");
        h.assertTrue(Firing.cooled(100, 60, 100, 3) == 0 && Firing.cooled(50, -5, 100, 3) == 50, "the config's three seconds as before; no time, no cooling");
        // the weapons there are keep the config's cooling, lock and cost
        var pistol = com.mrgregles.bsp_weapons.registry.ModItems.weapon(id("laser_pistol")).of(new com.mrgregles.bsp_weapons.parts.WeaponSpec(id("laser_pistol"), 1, List.of(
                new com.mrgregles.bsp_weapons.parts.PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), com.mrgregles.bsp_weapons.parts.Rarity.NORMAL),
                new com.mrgregles.bsp_weapons.parts.PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), com.mrgregles.bsp_weapons.parts.Rarity.NORMAL),
                new com.mrgregles.bsp_weapons.parts.PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), com.mrgregles.bsp_weapons.parts.Rarity.NORMAL),
                new com.mrgregles.bsp_weapons.parts.PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), com.mrgregles.bsp_weapons.parts.Rarity.NORMAL)), com.mrgregles.bsp_weapons.parts.Rarity.NORMAL, List.of()));
        for (var gun : List.of(pistol, ChargeGameTests.lance())) {
            h.assertTrue(Firing.coolSeconds(gun) == WeaponsConfig.HEAT_COOL_SECONDS.get() && Firing.overheatLockTicks(gun) == WeaponsConfig.OVERHEAT_LOCK_TICKS.get() && Firing.overheatWear(gun) == WeaponsConfig.OVERHEAT_DURABILITY.get(),
                    "a class that names no overheat keeps the config's");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "pulse")
    public void a_burst_hits_everything_within_its_reach_through_a_wall_and_its_own_shooter(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Zombie shooter = husk(h, new BlockPos(10, 2, 12)), close = husk(h, new BlockPos(12, 2, 10)), walled = husk(h, new BlockPos(8, 2, 10)), far = husk(h, new BlockPos(15, 2, 10));
        for (int y = 2; y <= 4; y++) for (int z = 9; z <= 11; z++) h.setBlock(new BlockPos(9, y, z), Blocks.STONE); // a wall between the burst and one husk
        Vec3 at = h.absoluteVec(new Vec3(10.5, 3, 10.5));
        // a test's first tick may come before the ground under it is ticking, and a mob spawned then is not yet found by a search of the place
        h.startSequence().thenWaitUntil(() -> h.assertTrue(close.tickCount >= 2 && shooter.tickCount >= 2 && walled.tickCount >= 2 && far.tickCount >= 2, "the mobs here are ticking")).thenExecute(() -> {
        float full = close.getHealth();
        List<LivingEntity> landed = EmpBurst.detonate(h.getLevel(), at, 3, shooter, 2, 60);
        h.assertTrue(landed.size() == 3 && landed.contains(close) && landed.contains(walled) && landed.contains(shooter), "the near one, the one behind the wall and the shooter: " + landed);
        h.assertTrue(!landed.contains(far) && far.getHealth() == far.getMaxHealth() && !Disruption.disrupted(far), "one five blocks off is untouched");
        for (Zombie z : List.of(close, walled, shooter)) {
            h.assertTrue(Disruption.disrupted(z) && z.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 60 && z.hasEffect(ModEffects.SHOCKED.get()), "each is Disrupted for the time given and Shocked");
            h.assertTrue(z.getLastDamageSource() != null && z.getLastDamageSource().is(Damage.EMP) && z.getLastDamageSource().getEntity() == shooter && z.getLastDamageSource().getDirectEntity() == shooter, "hurt as the shooter's EMP, the shooter its source as well as its author");
        }
        float lost = full - close.getHealth();
        h.assertTrue(lost > 1.5 && lost <= 2.0001, "2 damage, less a husk's armour: " + lost);
        // a second burst at once hurts again but Disrupts nobody anew (D381)
        float before = close.getHealth();
        List<LivingEntity> again = EmpBurst.detonate(h.getLevel(), at, 3, shooter, 2, 200);
        h.assertTrue(again.contains(close) && close.getHealth() < before && close.getEffect(ModEffects.DISRUPTED.get()).getDuration() == 60, "the second hurts and leaves the first Disruption as it was");
        // no reach, no burst; a reach past the most is the most
        h.assertTrue(EmpBurst.detonate(h.getLevel(), at, 0, shooter, 2, 60).isEmpty() && EmpBurst.detonate(h.getLevel(), at, Double.NaN, shooter, 2, 60).isEmpty(), "no reach hits nobody");
        h.assertTrue(EmpBurst.distance(close.position().add(0, 1, 0), close) == 0 && Math.abs(EmpBurst.distance(close.position().add(0, 5, 0), close) - (5 - close.getBbHeight())) < 1e-6, "the distance is to the nearest part of its box, nothing inside it");
        for (Zombie z : List.of(shooter, close, walled, far)) z.discard();
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "pulse")
    public void a_burst_spares_a_player_its_shooter_may_not_hurt_and_acts_on_no_more_than_its_most(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Zombie shooter = husk(h, new BlockPos(20, 2, 20));
        ServerPlayer bystander = TestPlayers.mockServerPlayer(h);
        Vec3 at = h.absoluteVec(new Vec3(6.5, 3, 6.5));
        bystander.moveTo(at.x + 1, at.y - 1, at.z, 0, 0);
        TestPlayers.setMode(bystander, GameType.SURVIVAL);
        h.getLevel().addNewPlayer(bystander); // so the burst's search finds them
        List<Zombie> crowd = new java.util.ArrayList<>();
        for (int i = 0; i < EmpBurst.MAX_TARGETS + 4; i++) crowd.add(husk(h, new BlockPos(5 + i % 3, 2, 5 + (i / 3) % 3)));
        // a test's first tick may come before the ground under it is ticking, and a mob spawned then is not yet found by a search of the place
        h.startSequence().thenWaitUntil(() -> h.assertTrue(crowd.stream().allMatch(c -> c.tickCount >= 2), "the mobs here are ticking")).thenExecute(() -> {
        try {
            List<LivingEntity> landed = EmpBurst.detonate(h.getLevel(), at, 3, shooter, 2, 60);
            // a mob is no player: it may not hurt one, so the bystander is passed over and is not one of the most
            h.assertTrue(!landed.contains(bystander) && !Disruption.disrupted(bystander) && bystander.getHealth() == bystander.getMaxHealth(), "a player a shooter may not hurt is left alone");
            h.assertTrue(landed.size() == EmpBurst.MAX_TARGETS, "no more than the most are acted on: " + landed.size());
            long disrupted = crowd.stream().filter(Disruption::disrupted).count();
            h.assertTrue(disrupted == EmpBurst.MAX_TARGETS, "and only they are Disrupted: " + disrupted);
            crowd.forEach(Zombie::discard);
        } finally {
            bystander.discard();
            shooter.discard();
        }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "pulse", timeoutTicks = 200)
    public void the_ball_flies_at_its_own_speed_bursts_on_what_it_meets_and_fades_at_its_range(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            Zombie shooter = husk(h, new BlockPos(2, 2, 6)), struck = husk(h, new BlockPos(10, 2, 6)), beside = husk(h, new BlockPos(10, 2, 8)), behind = husk(h, new BlockPos(16, 2, 6));
            shooter.moveTo(shooter.getX(), shooter.getY(), shooter.getZ(), -90f, 0f);
            Vec3 along = new Vec3(1, 0, 0);
            PulseEntity ball = new PulseEntity(h.getLevel(), shooter, 2, 32, 0x19D3B0, 3, 60);
            ball.setPos(ball.getX(), struck.getY() + 1, ball.getZ());
            ball.fly(along.scale(1.0)); // a block a tick: 20 blocks a second (D404)
            h.getLevel().addFreshEntity(ball);
            h.assertTrue(ball.burst() == 3 && ball.disruptTicks() == 60 && ball.piercing() == 0 && ball.blockDamage() == 0 && ball.through() == 0, "it carries its burst and its Disruption, pierces nothing and damages no block");
            // a second ball, thrown the other way with a Range of five: a husk stands a block and a half past where it will fade
            Zombie pastRange = husk(h, new BlockPos(2, 2, 14));
            Zombie thrower = husk(h, new BlockPos(9, 2, 14));
            PulseEntity shortBall = new PulseEntity(h.getLevel(), thrower, 2, 5, 0x19D3B0, 3, 60);
            shortBall.setPos(shortBall.getX(), pastRange.getY() + 1, shortBall.getZ());
            shortBall.fly(new Vec3(-1, 0, 0));
            h.getLevel().addFreshEntity(shortBall);
            int[] flown = {0};
            h.succeedWhen(() -> {
                flown[0]++;
                h.assertTrue(ball.isRemoved() && shortBall.isRemoved(), "both balls are gone");
                h.assertTrue(flown[0] >= 5 && flown[0] <= 14, "the first took about eight ticks to cross eight blocks: " + flown[0]);
                h.assertTrue(Disruption.disrupted(struck) && Disruption.disrupted(beside), "the one it met and the one two blocks beside it are Disrupted");
                h.assertTrue(!Disruption.disrupted(behind) && behind.getHealth() == behind.getMaxHealth(), "one six blocks behind is not");
                h.assertTrue(!Disruption.disrupted(shooter), "its shooter, eight blocks back, is out of its own burst");
                h.assertTrue(!Disruption.disrupted(pastRange) && pastRange.getHealth() == pastRange.getMaxHealth() && !Disruption.disrupted(thrower), "a ball that reaches its Range fades without bursting");
                for (Zombie z : List.of(shooter, struck, beside, behind, pastRange, thrower)) z.discard();
            });
        });
    }
}
