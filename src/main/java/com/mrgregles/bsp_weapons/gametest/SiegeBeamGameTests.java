package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.turret.FieldOfFire;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.SiegeBeam;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.click;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.fill;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.holds;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.is;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.look;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.mortal;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.owner;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.pig;
import static com.mrgregles.bsp_weapons.gametest.SiegeShellGameTests.stands;

/** WP-21c, a Siege turret's beam: taking its controls, where it goes, its power and heat, what it hurts, and what it mines and how fast (D909, D912, D913). */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SiegeBeamGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "siege_beam";
    private static final String D = "dreadnought_chassis", T = "beam_chassis", BEAM = "beam_barrel";
    /** Those who took a turret: they let go when all is done, or theirs burn on through the tests that follow. */
    private static final List<ServerPlayer> GUNNERS = new ArrayList<>();
    private static boolean pvp;

    @BeforeBatch(batch = BATCH)
    public static void before(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
    }

    @AfterBatch(batch = BATCH)
    public static void after(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
        GUNNERS.forEach(Gunners::letGo);
        GUNNERS.clear();
    }

    private static TurretSpec spec(SiegeTurretBlockEntity be) {
        return TurretItem.specOf(be.turret());
    }

    /** Has its gunner look at a place until its barrels are on it. */
    private static void aim(GameTestHelper h, SiegeTurretBlockEntity be, ServerPlayer p, double x, double y, double z) {
        Vec3 to = h.absoluteVec(new Vec3(x, y, z));
        for (int i = 0; i < 200; i++) {
            look(p, to.subtract(TurretAim.eye(h.getLevel(), be, spec(be), be.gun().pose())));
            be.serverTick();
        }
    }

    /** One taken by its gunner, on the middle of a wall's face at x. */
    private static SiegeTurretBlockEntity manned(GameTestHelper h, ServerPlayer p, double x, String... parts) {
        SiegeTurretBlockEntity be = stands(h, p, parts);
        click(h, p);
        h.assertTrue(holds(be, p), "its controls are taken");
        GUNNERS.add(p);
        aim(h, be, p, x, 4.5, 6.5);
        return be;
    }

    private static List<SiegeBeam.Ray> rays(GameTestHelper h, SiegeTurretBlockEntity be, ServerPlayer p) {
        return SiegeBeam.rays(h.getLevel(), be, spec(be), be.sheet().get(Stat.RANGE), be.gun().pose(), p, e -> false);
    }

    /** Ticks its beam burns until the block is gone, or -1 when it stands after {@code most}. */
    private static int mined(GameTestHelper h, SiegeTurretBlockEntity be, ServerPlayer p, BlockPos at, int most) {
        Gunners.trigger(p, true);
        int n = 0;
        while (n < most && !h.getBlockState(at).isAir()) {
            be.energy().set(500000);
            be.serverTick();
            n++;
        }
        Gunners.trigger(p, false);
        be.serverTick();
        return h.getBlockState(at).isAir() ? n : -1;
    }

    private static int lying(GameTestHelper h, Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 24, 24))), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static void cool(SiegeTurretBlockEntity be) {
        for (int i = 0; i < 420 && be.gun().heat() > 0; i++) be.serverTick();
    }

    // ---- the controls, and where it goes

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void an_empty_hand_takes_it_and_an_emp_puts_it_out_at_once(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = manned(h, p, 18, D, BEAM);
            be.serverTick();
            h.assertTrue(!be.gun().burning(), "it waits for the trigger");
            List<Boolean> told = new ArrayList<>();
            Consumer<TurretPosePacket> was = TurretPosePacket.SENT;
            TurretPosePacket.SENT = k -> { if (k.pos().equals(be.getBlockPos()) && (told.isEmpty() || told.get(told.size() - 1) != k.burning())) told.add(k.burning()); };
            try {
                Gunners.trigger(p, true);
                for (int i = 0; i < 20; i++) be.serverTick();
                h.assertTrue(be.gun().burning() && told.equals(List.of(true)), "it burns, and everyone near hears of it: " + told);
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 100);
                h.assertTrue(!be.gun().burning() && !holds(be, p) && told.equals(List.of(true, false)), "it goes out, and that is told too: " + told);
            } finally {
                TurretPosePacket.SENT = was;
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void the_tridents_beams_meet_and_the_dreadnoughts_lie_side_by_side(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            fill(h, Blocks.BEDROCK, 18, 2, 2, 18, 8, 11);
            SiegeTurretBlockEntity be = manned(h, p, 18, T, BEAM, BEAM, BEAM);
            Vec3 to = h.absoluteVec(new Vec3(18, 4.5, 6.5));
            List<SiegeBeam.Ray> met = rays(h, be, p);
            h.assertTrue(met.size() == 3, "three of them");
            for (SiegeBeam.Ray r : met) h.assertTrue(r.wall() != null && r.end().distanceTo(to) < 0.06, "each on what its gunner looks at: " + r.end().distanceTo(to));
            h.getLevel().removeBlock(be.getBlockPos(), false);
            be = manned(h, p, 18, D, BEAM, BEAM, BEAM);
            List<SiegeBeam.Ray> apart = rays(h, be, p);
            h.assertTrue(apart.stream().anyMatch(r -> r.end().distanceTo(to) < 0.06), "the middle one on it");
            h.assertTrue(apart.stream().map(r -> r.wall().getBlockPos()).distinct().count() > 1 && apart.get(0).way().distanceTo(apart.get(1).way()) < 1e-6, "the others beside it");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_reaches_over_running_ground_only_and_loads_none(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerLevel level = h.getLevel();
            Vec3 from = h.absoluteVec(new Vec3(8.5, 200, 6.5)), to = from.add(6000, 0, 2500), end = FieldOfFire.running(level, from, to);
            h.assertTrue(end.distanceTo(from) < 5000 && level.isPositionEntityTicking(BlockPos.containing(end)), "it ends where the world stops running: " + end.distanceTo(from));
            Vec3 past = end.add(to.subtract(from).normalize().scale(0.03));
            h.assertTrue(!level.isPositionEntityTicking(BlockPos.containing(past)), "and not before");
            h.assertTrue(FieldOfFire.running(level, from, from.add(3, -1, 2)).equals(from.add(3, -1, 2)), "near by, all the way");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void under_a_low_ceiling_its_gunner_looks_from_below_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, D, BEAM);
            double open = TurretAim.eye(h.getLevel(), be, spec(be), be.gun().pose()).y;
            fill(h, Blocks.STONE, 1, 5, 3, 8, 5, 9);
            double under = TurretAim.eye(h.getLevel(), be, spec(be), be.gun().pose()).y;
            h.assertTrue(open > h.absolutePos(new BlockPos(0, 5, 0)).getY() && under < h.absolutePos(new BlockPos(0, 5, 0)).getY(), "above it in the open, below it here: " + open + ", " + under);
            h.succeed();
        });
    }

    // ---- power and heat

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void each_barrel_takes_its_charge_a_tick_and_it_is_lit_with_a_seconds_worth(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = manned(h, p, 18, T, BEAM, BEAM, BEAM);
            be.energy().set(200000);
            Gunners.trigger(p, true);
            for (int i = 0; i < 10; i++) be.gun().tickForTest(h.getLevel());
            h.assertTrue(be.energy().getEnergyStored() == 170000, "3,000 a tick for three: " + be.energy().getEnergyStored());
            be.energy().set(5000);
            be.gun().tickForTest(h.getLevel());
            h.assertTrue(be.gun().burning() && be.energy().getEnergyStored() == 2000, "it burns on with enough for a tick");
            be.gun().tickForTest(h.getLevel());
            h.assertTrue(!be.gun().burning() && be.energy().getEnergyStored() == 2000, "and goes out with less");
            be.energy().set(59000);
            be.gun().tickForTest(h.getLevel());
            h.assertTrue(!be.gun().burning(), "a second's charge lights it, not less");
            be.energy().set(60000);
            be.gun().tickForTest(h.getLevel());
            h.assertTrue(be.gun().burning(), "now it has that");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_burns_ten_seconds_or_fifteen_and_cools_at_its_chassis_pace(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            heats(h, 200, 200, D, BEAM);
            heats(h, 300, 200, D, BEAM, "coolant_jacket");
            heats(h, 200, 100, T, BEAM);
            h.succeed();
        });
    }

    private static void heats(GameTestHelper h, int burns, int cools, String... parts) {
        ServerPlayer p = owner(h);
        SiegeTurretBlockEntity be = manned(h, p, 18, parts);
        Gunners.trigger(p, true);
        for (int i = 0; i < 100; i++) be.serverTick();
        is(h, be.gun().heat(), 100.0 / burns, 1e-6, "its heat after five seconds");
        Gunners.trigger(p, false);
        double hot = be.gun().heat();
        for (int i = 0; i < 8; i++) be.serverTick();
        is(h, be.gun().heat(), hot, 1e-9, "a breath before it cools");
        int n = 0;
        while (be.gun().heat() > 0 && n < 1000) {
            be.serverTick();
            n++;
        }
        is(h, n, hot * cools, 1.01, "ticks to cool");
        double whole = be.health().left();
        Gunners.trigger(p, true);
        n = 0;
        while (!be.gun().locked() && n < 1000) {
            be.energy().set(500000);
            be.serverTick();
            n++;
        }
        is(h, n, burns, 1, "ticks until it is too hot");
        h.assertTrue(!be.gun().burning() && be.health().left() < whole, "it goes out, and it costs health");
        n = 0;
        while (be.gun().locked() && n < 1000) {
            be.serverTick();
            h.assertTrue(!be.gun().burning() || !be.gun().locked(), "locked, it does not burn");
            n++;
        }
        is(h, n, 100, 1, "five seconds' lock");
        is(h, be.gun().heat(), Math.max(0, 1 - 100.0 / cools), 0.02, "it comes out of it only as cool as it has become");
        Gunners.trigger(p, false);
        h.getLevel().removeBlock(be.getBlockPos(), false);
        p.discard();
    }

    // ---- what it hurts

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_does_ten_damage_a_second_for_each_barrel_to_the_first_it_meets(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = manned(h, p, 14, T, BEAM, BEAM, BEAM);
            Pig first = pig(h, 14, 4.1, 6.5), behind = pig(h, 17, 4.1, 6.5);
            aim(h, be, p, 13.6, 4.5, 6.5);
            Gunners.trigger(p, true);
            for (int i = 0; i < 40; i++) be.serverTick();
            is(h, 1000 - first.getHealth(), 60, 0.1, "three barrels for two seconds");
            for (int i = 0; i < 4; i++) be.serverTick();
            is(h, 1000 - first.getHealth(), 60, 0.1, "its hits come twice a second");
            Gunners.trigger(p, false);
            be.serverTick();
            is(h, 1000 - first.getHealth(), 66, 0.1, "and what was left as it goes out");
            h.assertTrue(behind.getHealth() == 1000, "nothing behind it is touched");
            h.assertTrue(first.getDeltaMovement().horizontalDistance() < 1e-6, "nobody is pushed");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_hurts_a_player_only_where_players_may_fight_and_never_its_gunner(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), other = mortal(TurretAiGameTests.raider(h, 12, 3.2, 6.5));
            SiegeTurretBlockEntity be = manned(h, p, 11.7, T, BEAM);
            other.setNoGravity(true);
            h.getLevel().getServer().setPvpAllowed(false);
            try {
                Gunners.trigger(p, true);
                for (int i = 0; i < 20; i++) be.serverTick();
                h.assertTrue(other.getHealth() == other.getMaxHealth(), "no fighting, no harm");
            } finally {
                h.getLevel().getServer().setPvpAllowed(true);
            }
            for (int i = 0; i < 20; i++) be.serverTick();
            h.assertTrue(other.getHealth() < other.getMaxHealth(), "else it hurts");
            Gunners.trigger(p, false);
            be.serverTick();
            other.discard();
            h.getLevel().addNewPlayer(p);
            p.setPos(h.absoluteVec(new Vec3(8, 3.2, 6.5)));
            aim(h, be, p, 18, 4.5, 6.5);
            h.assertTrue(rays(h, be, p).stream().allMatch(r -> r.who() == null), "it looks through its gunner");
            h.assertTrue(rays(h, be, null).stream().allMatch(r -> r.who() == p), "who does stand in its way");
            p.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_hurts_another_sides_turret_and_mines_none_of_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), other = TurretAiGameTests.player(h, 16.5, 2, 9);
            look(other, new Vec3(1, 0, 0));
            BlockPos at = new BlockPos(16, 2, 6);
            HiddenBaseGameTests.click(h, other, h.absolutePos(at.below()), net.minecraft.core.Direction.UP, SiegeShellGameTests.turret(D, BEAM), false);
            SiegeTurretBlockEntity theirs = com.mrgregles.bsp_weapons.turret.SiegeTurretBlock.of(h.getLevel(), h.absolutePos(at));
            SiegeTurretBlockEntity be = stands(h, p, T, BEAM, BEAM, BEAM, "cutting_lens_3");
            click(h, p);
            GUNNERS.add(p);
            aim(h, be, p, 15, 3, 6.5);
            double whole = theirs.health().left();
            Gunners.trigger(p, true);
            for (int i = 0; i < 40; i++) be.serverTick();
            is(h, (whole - theirs.health().left()) * theirs.sheet().get(Stat.HEALTH), 60, 1, "as much as it would do to anyone");
            h.assertTrue(be.gun().beam().mining() == 0 && theirs.health().left() > 0, "and it stands");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "region_guard", timeoutTicks = 300)
    public void a_turret_or_a_gunner_where_players_may_not_fight_hurts_none(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            boolean guard = com.mrgregles.bsp_weapons.compat.RegionGuard.installed(), was = h.getLevel().getServer().isPvpAllowed();
            String region = "bsp_weapons_beam_test";
            h.getLevel().getServer().setPvpAllowed(true);
            ServerPlayer p = owner(h), other = mortal(TurretAiGameTests.raider(h, 12, 3.2, 6.5));
            other.setNoGravity(true);
            SiegeTurretBlockEntity be = manned(h, p, 11.7, T, BEAM);
            BlockPos[][] where = {{new BlockPos(3, 1, 5), new BlockPos(5, 5, 7)}, {new BlockPos(3, 1, 8), new BlockPos(6, 5, 11)}};
            try {
                for (BlockPos[] w : where) {
                    if (guard) {
                        RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                        String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(w[0]), h.absolutePos(w[1]));
                        String flagged = made == null ? RegionGuardGameTests.Rg.flag(h.getLevel(), region, "pvp", "deny") : made;
                        h.assertTrue(flagged == null, "the region is drawn: " + flagged);
                    }
                    float health = other.getHealth();
                    Gunners.trigger(p, true);
                    for (int i = 0; i < 10; i++) be.serverTick();
                    Gunners.trigger(p, false);
                    be.serverTick();
                    h.assertTrue(guard ? other.getHealth() == health : other.getHealth() < health, "one stands where it is denied: " + other.getHealth());
                }
                if (guard) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                float health = other.getHealth();
                Gunners.trigger(p, true);
                for (int i = 0; i < 10; i++) be.serverTick();
                h.assertTrue(other.getHealth() < health, "with no region it hurts");
            } finally {
                if (guard) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                h.getLevel().getServer().setPvpAllowed(was);
                Gunners.letGo(p);
                other.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void no_barrel_reaches_through_a_wall(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = manned(h, p, 18, D, BEAM, "cutting_lens_3");
            BlockPos at = BlockPos.containing(h.relativeVec(rays(h, be, p).get(0).mouth())).west();
            h.setBlock(at, Blocks.BEDROCK);
            Pig pig = pig(h, 12, 4, 6.5);
            Gunners.trigger(p, true);
            for (int i = 0; i < 20; i++) be.serverTick();
            h.assertTrue(h.absolutePos(at).equals(rays(h, be, p).get(0).wall().getBlockPos()) && pig.getHealth() == 1000, "it ends in the block its barrel stands in");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_rocket_in_its_way_goes_off(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = manned(h, p, 18, D, BEAM);
            RocketEntity rocket = new RocketEntity(h.getLevel(), p, 4, 40, 0x19D3B0, 2);
            SiegeBeam.Ray ray = rays(h, be, p).get(0);
            rocket.setPos(ray.mouth().add(ray.way().scale(8)));
            rocket.tickCount = 20; // one just launched cannot be struck yet
            h.getLevel().addFreshEntity(rocket);
            Gunners.trigger(p, true);
            be.serverTick();
            h.assertTrue(rocket.isRemoved(), "the beam sets it off");
            h.succeed();
        });
    }

    // ---- what it mines

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_lens_sets_how_fast_it_mines(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            mines(h, 4, D, BEAM);
            mines(h, 8, D, BEAM, "cutting_lens_1");
            mines(h, 12, D, BEAM, "cutting_lens_2");
            mines(h, 16, D, BEAM, "cutting_lens_3");
            mines(h, 48, T, BEAM, BEAM, BEAM, "cutting_lens_3");
            h.succeed();
        });
    }

    private static void mines(GameTestHelper h, double speed, String... parts) {
        ServerPlayer p = owner(h);
        SiegeTurretBlockEntity be = null;
        BlockPos at = new BlockPos(18, 4, 6);
        for (Block b : List.of(Blocks.STONE, Blocks.IRON_BLOCK, Blocks.OBSIDIAN)) {
            int want = (int) Math.ceil(b.defaultDestroyTime() * 30 / speed - 1e-6);
            if (want > 199) continue; // longer than it may burn
            fill(h, Blocks.BEDROCK, 19, 2, 2, 19, 8, 11);
            h.setBlock(at, b);
            if (be == null) be = manned(h, p, 18, parts);
            else cool(be);
            is(h, mined(h, be, p, at, 400), want, 0, b + " at " + speed);
        }
        h.getLevel().removeBlock(be.getBlockPos(), false);
        p.discard();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void what_it_mines_drops_as_for_a_pickaxe(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(18, 4, 6);
            h.setBlock(at, Blocks.STONE);
            SiegeTurretBlockEntity be = manned(h, p, 18, D, BEAM, "cutting_lens_3");
            h.assertTrue(mined(h, be, p, at, 100) > 0 && lying(h, Items.COBBLESTONE) == 1, "stone as cobblestone, once: " + lying(h, Items.COBBLESTONE));
            h.setBlock(at, Blocks.REDSTONE_ORE);
            h.assertTrue(mined(h, be, p, at, 100) > 0 && lying(h, Items.REDSTONE) > 0, "ore as what is in it");
            int worth = h.getLevel().getEntitiesOfClass(ExperienceOrb.class, new AABB(h.absolutePos(at)).inflate(4)).stream().mapToInt(ExperienceOrb::getValue).sum();
            h.assertTrue(worth >= 1 && worth <= 5, "with its experience, once: " + worth);
            h.setBlock(at, Blocks.SNOW_BLOCK);
            h.assertTrue(mined(h, be, p, at, 100) > 0 && lying(h, Items.SNOWBALL) == 0, "snow asks for a shovel");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void chests_machines_and_bedrock_stand_and_so_does_all_with_block_damage_off(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(18, 4, 6);
            h.setBlock(at, Blocks.CHEST);
            SiegeTurretBlockEntity be = manned(h, p, 18.1, D, BEAM, "cutting_lens_3");
            for (Block b : List.of(Blocks.CHEST, Blocks.FURNACE, Blocks.BEDROCK)) {
                h.setBlock(at, b);
                h.assertTrue(rays(h, be, p).get(0).wall() != null && mined(h, be, p, at, 150) < 0, b + " stands");
                cool(be);
            }
            h.setBlock(at, Blocks.STONE);
            BlockDamage.switchOffForTest(true);
            try {
                h.assertTrue(mined(h, be, p, at, 100) < 0, "the server's switch keeps every block");
            } finally {
                BlockDamage.switchOffForTest(false);
            }
            h.assertTrue(mined(h, be, p, at, 100) > 0, "and lets them go again");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_block_it_leaves_is_whole_again(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(18, 4, 6);
            fill(h, Blocks.BEDROCK, 19, 2, 2, 19, 8, 11);
            h.setBlock(at, Blocks.IRON_BLOCK);
            SiegeTurretBlockEntity be = manned(h, p, 18, D, BEAM); // 38 ticks
            h.assertTrue(mined(h, be, p, at, 30) < 0 && be.gun().beam().mining() == 0, "let go, nothing is half mined");
            h.assertTrue(mined(h, be, p, at, 30) < 0, "it began again");
            h.setBlock(at, Blocks.STONE);
            int stone = mined(h, be, p, at, 100);
            h.assertTrue(stone == 12, "another block in its place begins at nothing: " + stone);
            h.setBlock(at, Blocks.IRON_BLOCK);
            Gunners.trigger(p, true);
            for (int i = 0; i < 30; i++) be.serverTick();
            h.setBlock(at, Blocks.GOLD_BLOCK); // 23 ticks: what the other had taken is not its
            for (int i = 0; i < 15; i++) be.serverTick();
            h.assertBlockPresent(Blocks.GOLD_BLOCK, at);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void another_mod_may_keep_a_block_and_is_asked_once(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(18, 4, 6), pos = h.absolutePos(at);
            h.setBlock(at, Blocks.STONE);
            SiegeTurretBlockEntity be = manned(h, p, 18, D, BEAM, "cutting_lens_3");
            int[] asked = new int[1];
            Consumer<BlockEvent.BreakEvent> veto = e -> {
                if (!e.getPos().equals(pos)) return;
                asked[0]++;
                e.setCanceled(true);
            };
            MinecraftForge.EVENT_BUS.addListener(veto);
            try {
                h.assertTrue(mined(h, be, p, at, 60) < 0 && asked[0] == 1, "it stands, and was asked about once: " + asked[0]);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(veto);
            }
            h.assertTrue(mined(h, be, p, at, 60) > 0, "left to it, it goes");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void fortify_slows_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(18, 4, 6), totemAt = new BlockPos(20, 2, 13);
            h.setBlock(at, Blocks.STONE);
            SiegeTurretBlockEntity be = manned(h, p, 18, D, BEAM);
            h.setBlock(totemAt, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
            ShatterTotemBlockEntity totem = (ShatterTotemBlockEntity) h.getBlockEntity(totemAt);
            try {
                totem.setOwner(new TotemOwner(UUID.randomUUID(), "wp_owner"));
                totem.setTier(TotemUpgrades.MAX_TIER);
                totem.setUpgradeLevel(TotemUpgrades.Buff.FORTIFY, 10);
                h.assertTrue(mined(h, be, p, at, 13) < 0, "near a fortified totem it takes longer");
            } finally {
                totem.setOwner(null);
                h.setBlock(totemAt, Blocks.AIR);
            }
            h.assertTrue(mined(h, be, p, at, 13) == 12, "and else no longer than it should");
            h.succeed();
        });
    }
}
