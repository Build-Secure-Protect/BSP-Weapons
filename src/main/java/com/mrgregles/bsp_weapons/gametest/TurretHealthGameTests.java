package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretHealthPacket;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.TotemWatch;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlock;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAssembly;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHits;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretWreckEntity;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity;
import com.mrgregles.bsp_weapons.weapon.Blast;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** WP-18i: what a turret can take (D707, D725, D726, D731, D776 to D782), its wreck, and the Turret Wrench (D775, D787, D788). */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretHealthGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_health", GUARD = "region_guard_turret_health";
    /** The base, its front along x. */
    private static final BlockPos AT = new BlockPos(4, 2, 5);
    private static boolean pvp;

    @BeforeBatch(batch = BATCH)
    public static void a(ServerLevel level) {
        fight(level);
    }

    @BeforeBatch(batch = GUARD)
    public static void b(ServerLevel level) {
        fight(level);
    }

    @AfterBatch(batch = BATCH)
    public static void c(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @AfterBatch(batch = GUARD)
    public static void d(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    private static void fight(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
    }

    // ---- what the tests are made of

    private static ItemStack mantis() {
        return TurretAiGameTests.mantis();
    }

    private static ServerPlayer owner(GameTestHelper h) {
        return TurretAiGameTests.player(h, 3.5, 2, 8.5);
    }

    private static ServerPlayer raider(GameTestHelper h) {
        return TurretAiGameTests.player(h, 9.5, 2, 8.5);
    }

    private static TurretBaseBlockEntity base(GameTestHelper h, ItemStack turret, ServerPlayer owner) {
        return TurretAiGameTests.base(h, AT, turret, owner);
    }

    private static void run(GameTestHelper h, Runnable test) {
        TurretAiGameTests.run(h, test);
    }

    private static double whole(TurretBaseBlockEntity be) {
        return be.sheet().get(Stat.HEALTH);
    }

    /** The health the turret has lost, in points. */
    private static double lost(TurretBaseBlockEntity be) {
        return (1 - be.health().left()) * whole(be);
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.01;
    }

    private static Vec3 pivot(TurretBaseBlockEntity be) {
        return TurretAim.pivot(be.getBlockPos(), be.mount(), TurretItem.specOf(be.turret()));
    }

    /** A hit from {@code from}, given from the pivot, that would end at the pivot. */
    private static void hit(GameTestHelper h, TurretBaseBlockEntity be, double amount, Vec3 from, Entity by) {
        Vec3 at = pivot(be);
        TurretHits.shot(h.getLevel(), be.getBlockPos().above(), amount, at, from.scale(-1), by);
    }

    static void wreck(GameTestHelper h, TurretBaseBlockEntity be, ServerPlayer by) {
        hit(h, be, 100000, new Vec3(-5, 0, 0), by);
        h.assertTrue(be.health().wrecked(), "enough of a hit wrecks it");
    }

    static String why(Component c) {
        if (c == null) return "";
        return c.getContents() instanceof TranslatableContents t ? t.getKey().substring(t.getKey().lastIndexOf('.') + 1) : c.getString();
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        return p.getInventory().countItem(item);
    }

    private static List<TurretWreckEntity> wrecks(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(TurretWreckEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(20, 10, 13))).inflate(1));
    }

    static boolean breaks(GameTestHelper h, BlockPos at, ServerPlayer p) {
        BlockState state = h.getLevel().getBlockState(at);
        return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), at, state, p));
    }

    static InteractionResult use(GameTestHelper h, ServerPlayer p, BlockPos at) {
        ItemStack held = p.getMainHandItem();
        return held.onItemUseFirst(new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, held, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    static ItemStack wrench(TurretWrenchItem.Mode mode) {
        ItemStack s = new ItemStack(ModItems.TURRET_WRENCH.get());
        TurretWrenchItem.setMode(s, mode);
        return s;
    }

    // ---- hits

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_shot_hurts_it_by_its_damage_and_block_damage_together(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            Vec3 from = h.absoluteVec(new Vec3(12.5, 3.5, 5.5));
            Runnable shoot = () -> {
                LaserBoltEntity bolt = new LaserBoltEntity(h.getLevel(), raider, 10, 0, 40, 0x19D3B0);
                bolt.setPos(from);
                bolt.blockDamage(6);
                bolt.fly(new Vec3(-2, 0, 0));
                h.getLevel().addFreshEntity(bolt);
            };
            shoot.run();
            h.startSequence().thenWaitUntil(() -> h.assertTrue(lost(be) > 0, "the shot meets it")).thenIdle(5).thenExecute(() -> {
                h.assertTrue(near(lost(be), 16), "ten and six: " + lost(be));
                h.assertTrue(h.getBlockState(AT.above()).is(ModBlocks.TURRET_BODY.get()) && h.getBlockState(AT).is(ModBlocks.TURRET_BASE.get()), "and breaks no block of it");
                TurretHits.shot(h.getLevel(), h.absolutePos(AT), 4, Vec3.atCenterOf(h.absolutePos(AT)), new Vec3(-1, 0, 0), raider);
                h.assertTrue(near(lost(be), 20), "its base is part of it");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void armour_takes_its_share_of_every_hit(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.turret("heavy_turret_chassis", "turret_laser_barrel", "heavy_turret_armour"), p);
            double want = be.sheet().afterArmour(40);
            hit(h, be, 40, new Vec3(0, 0, -5), raider);
            h.assertTrue(want < 25 && near(lost(be), want), "forty comes to " + want + ": " + lost(be));
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void a_full_shield_takes_a_hit_first_from_every_side_and_the_rest_goes_on(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.turret("heavy_turret_chassis", "turret_laser_barrel", "turret_full_shield"), p);
            double whole = be.sheet().get(Stat.SHIELD);
            h.assertTrue(be.health().shield() == 0, "a turret just set has no shield yet");
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() >= whole, "it fills")).thenExecute(() -> {
                Vec3[] from = {new Vec3(5, 0, 0), new Vec3(-5, 0, 0), new Vec3(0, 5, 0), new Vec3(0, 0, 5), new Vec3(1, 1, -5)};
                for (Vec3 f : from) hit(h, be, 10, f, raider);
                h.assertTrue(lost(be) == 0 && near(be.health().shield(), whole - 50), "from the front, behind, above and the sides it takes them all: " + be.health().shield());
                hit(h, be, be.health().shield() + 12, from[0], raider);
                h.assertTrue(be.health().shield() == 0 && near(lost(be), be.sheet().afterArmour(12)), "what it cannot take reaches the turret: " + lost(be));
                hit(h, be, 5, from[0], raider);
                h.assertTrue(near(lost(be), be.sheet().afterArmour(12) + be.sheet().afterArmour(5)), "and once down it stops nothing");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void a_barrel_shield_covers_the_front_alone_and_its_middle_is_open(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.turret("heavy_turret_chassis", "turret_laser_barrel", "turret_barrel_shield"), p);
            double whole = be.sheet().get(Stat.SHIELD);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() >= whole, "it fills")).thenExecute(() -> {
                double none = be.sheet().afterArmour(10);
                hit(h, be, 10, new Vec3(5, 0, 2.5), raider);
                h.assertTrue(lost(be) == 0 && near(be.health().shield(), whole - 10), "a shot at its front meets it");
                hit(h, be, 10, new Vec3(5, 3.5, 0), raider);
                h.assertTrue(lost(be) == 0 && near(be.health().shield(), whole - 20), "from above the barrels as well");
                hit(h, be, 10, new Vec3(-5, 0, 0), raider);
                h.assertTrue(near(lost(be), none) && near(be.health().shield(), whole - 20), "one from behind does not, on its way to the turret");
                hit(h, be, 10, new Vec3(1, 0, 5), raider);
                h.assertTrue(near(lost(be), 2 * none), "nor one from the side");
                hit(h, be, 10, new Vec3(5, 0, 0), raider);
                h.assertTrue(near(lost(be), 3 * none) && near(be.health().shield(), whole - 20), "nor one through the open middle");
                hit(h, be, 10, new Vec3(5, 0, 1.4), raider);
                h.assertTrue(near(lost(be), 3 * none) && near(be.health().shield(), whole - 30), "just past the middle stands a tile");
                double was = be.health().shield();
                Vec3 before = pivot(be).add(2.5, 0, 0);
                TurretHits.blast(h.getLevel(), before, 4, 10, raider);
                h.assertTrue(near(lost(be), 3 * none) && be.health().shield() < was, "a blast does not slip through the middle");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void a_shield_fills_from_the_bases_power_after_eight_quiet_seconds(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.turret("heavy_turret_chassis", "turret_laser_barrel", "turret_full_shield"), p);
            double whole = be.sheet().get(Stat.SHIELD);
            int[] had = {0};
            long[] from = {h.getLevel().getGameTime()};
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() >= whole, "it fills")).thenExecute(() -> {
                long took = h.getLevel().getGameTime() - from[0];
                h.assertTrue(took >= 180 && took <= 215, "in ten seconds: " + took);
                double drew = 100000 - be.energy().getEnergyStored();
                h.assertTrue(drew >= whole * 50 && drew <= whole * 50 + 215 * 10 + 200, "for fifty FE a point, beside its idle charge: " + drew);
                hit(h, be, 30, new Vec3(5, 0, 0), raider);
            }).thenIdle(150).thenExecute(() -> h.assertTrue(near(be.health().shield(), whole - 30), "seven and a half seconds after a hit it has not begun")).thenIdle(25).thenExecute(() -> {
                h.assertTrue(be.health().shield() > whole - 30, "after eight it has");
                be.energy().spend(be.energy().getEnergyStored());
                h.assertTrue(be.health().shield() == 0, "without power it is down at once");
            }).thenIdle(30).thenExecute(() -> {
                h.assertTrue(be.health().shield() == 0, "and stays down");
                be.energy().set(100000);
            }).thenWaitUntil(() -> h.assertTrue(be.health().shield() > 0, "powered it comes back")).thenExecute(() -> {
                EmpStops.stop(h.getLevel(), h.absolutePos(AT), 40);
                h.assertTrue(be.health().shield() == 0 && be.energy().getEnergyStored() > 0, "an EMP drops it, whatever power is left");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void an_emp_drops_the_shield_and_stops_it_for_ten_seconds_and_a_warden_shortens_that(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.turret("heavy_turret_chassis", "turret_laser_barrel", "turret_full_shield"), p);
            int[] full = {0};
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() > 20, "a shield stands")).thenExecute(() -> {
                List<BlockPos> stopped = EmpMachines.burst(h.getLevel(), Vec3.atCenterOf(h.absolutePos(AT.above())), 3, raider);
                h.assertTrue(stopped.contains(h.absolutePos(AT)), "the burst stops the turret's base: " + stopped);
                full[0] = EmpStops.left(h.getLevel(), h.absolutePos(AT));
                h.assertTrue(be.stopped() && full[0] == EmpMachines.stopTicks() && full[0] > 100, "for its whole time: " + full[0]);
                h.assertTrue(be.health().shield() == 0 && be.energy().getEnergyStored() == 0, "its shield and its power are gone at once");
                h.assertTrue(lost(be) == 0, "and its health is whole: a pulse is no blow");
                hit(h, be, 10, new Vec3(5, 0, 0), raider);
                h.assertTrue(lost(be) > 0, "it can be hurt while it is stopped");
                EmpStops.clear();
                h.setBlock(AT.south(2), ModBlocks.FARADAY_WARDEN.get());
                FaradayWardenBlockEntity warden = (FaradayWardenBlockEntity) h.getBlockEntity(AT.south(2));
                warden.items().setStackInSlot(com.mrgregles.bsp_weapons.warden.Warding.RING_1, new ItemStack(ModItems.DAMPING_RINGS.get(0).get()));
                warden.setCharges(8);
                be.energy().set(50000);
            }).thenIdle(5).thenExecute(() -> {
                EmpMachines.burst(h.getLevel(), Vec3.atCenterOf(h.absolutePos(AT.above())), 3, raider);
                int left = EmpStops.left(h.getLevel(), h.absolutePos(AT));
                h.assertTrue(left == 140, "under a Faraday Warden with one ring it is stopped for seven seconds: " + left + " of " + full[0]);
                h.assertTrue(be.energy().getEnergyStored() == 0, "and loses its power all the same, as every machine does");
                EmpStops.clear();
            }).thenSucceed();
        });
    }

    // ---- who may hurt it, and what does

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void its_own_side_never_hurts_it_and_anyone_else_does(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), mate = raider(h), ally = raider(h), raider = raider(h);
            for (ServerPlayer s : new ServerPlayer[]{p, mate, ally, raider}) TurretAiGameTests.online(s, true);
            TurretAiGameTests.team(h, p, mate);
            TurretAiGameTests.team(h, ally);
            TurretAiGameTests.ally(h, p, ally);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            ServerLevel level = h.getLevel();
            h.assertTrue(!TurretHits.mayHurt(level, be, p) && !TurretHits.mayHurt(level, be, mate) && !TurretHits.mayHurt(level, be, ally), "not its owner, their team or their allies");
            h.assertTrue(TurretHits.mayHurt(level, be, raider), "a stranger does");
            var zombie = TurretAiGameTests.mob(h, EntityType.ZOMBIE, 12, 5.5, 20);
            h.assertTrue(TurretHits.mayHurt(level, be, zombie), "and so does a mob");
            h.assertTrue(TurretHits.mayHurt(level, be, null), "and a blast with nobody behind it");
            level.getServer().setPvpAllowed(false);
            boolean peace = !TurretHits.mayHurt(level, be, raider);
            level.getServer().setPvpAllowed(true);
            h.assertTrue(peace, "no player where the server allows no PvP");
            TestPlayers.setMode(raider, GameType.CREATIVE);
            h.assertTrue(!TurretHits.mayHurt(level, be, raider), "nor one in creative");
            for (ServerPlayer s : new ServerPlayer[]{p, mate, ally, raider}) TurretAiGameTests.online(s, false);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = GUARD, timeoutTicks = 400)
    public void a_region_that_protects_blocks_does_not_shelter_it_and_one_that_denies_pvp_does(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            ServerLevel level = h.getLevel();
            if (!RegionGuard.installed()) {
                h.assertTrue(TurretHits.mayHurt(level, be, raider), "without Region Guard a stranger hurts it");
                h.succeed();
                return;
            }
            String region = "bsp_weapons_turret_health_test";
            RegionGuardGameTests.Rg.remove(level, region);
            String made = RegionGuardGameTests.Rg.protect(level, region, h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(18, 8, 12)));
            boolean shut = !RegionGuard.blockPlaceAllowed(level, h.absolutePos(AT.north(2)), raider), open = TurretHits.mayHurt(level, be, raider);
            String flagged = made == null ? RegionGuardGameTests.Rg.flag(level, region, "pvp", "deny") : made;
            boolean peace = !TurretHits.mayHurt(level, be, raider);
            RegionGuardGameTests.Rg.remove(level, region);
            h.assertTrue(flagged == null, "the region is drawn: " + flagged);
            h.assertTrue(shut && open, "where they may break no block they still hurt a turret that may hurt them");
            h.assertTrue(peace, "and not where neither may hurt the other");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void arrows_and_other_shots_hurt_it_and_a_snowball_does_not(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            Vec3 from = h.absoluteVec(new Vec3(8.5, 3.4, 5.5));
            java.util.function.Consumer<Projectile> loose = s -> {
                s.setPos(from);
                s.setOwner(raider);
                s.setNoGravity(true);
                s.setDeltaMovement(-1.5, 0, 0);
                h.getLevel().addFreshEntity(s);
            };
            Snowball ball = new Snowball(h.getLevel(), raider);
            Arrow arrow = new Arrow(h.getLevel(), raider);
            double[] was = {0};
            loose.accept(ball);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(ball.isRemoved(), "the snowball lands")).thenExecute(() -> {
                h.assertTrue(lost(be) == 0, "a snowball does nothing");
                loose.accept(arrow);
            }).thenWaitUntil(() -> h.assertTrue(lost(be) > 0, "an arrow hurts it")).thenIdle(10).thenExecute(() -> {
                h.assertTrue(near(lost(be), 3), "at one and a half blocks a tick by three: " + lost(be));
                was[0] = lost(be);
                SmallFireball fire = new SmallFireball(h.getLevel(), from.x, from.y, from.z, -1, 0, 0);
                loose.accept(fire);
            }).thenWaitUntil(() -> h.assertTrue(lost(be) > was[0], "any other shot does")).thenIdle(10).thenExecute(() -> {
                h.assertTrue(near(lost(be) - was[0], 5), "by five: " + (lost(be) - was[0]));
                was[0] = lost(be);
                Arrow own = new Arrow(h.getLevel(), p);
                loose.accept(own);
                own.setOwner(p);
            }).thenIdle(20).thenExecute(() -> h.assertTrue(lost(be) == was[0], "its owner's arrow does not")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void an_explosion_hurts_it_by_how_near_it_is_and_not_through_a_wall(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.yoke(), p);
            var creeper = TurretAiGameTests.mob(h, EntityType.CREEPER, 16, 10.5, 20);
            Vec3 at = h.absoluteVec(new Vec3(7.5, 3, 5.5)), far = h.absoluteVec(new Vec3(9.5, 3, 5.5));
            h.getLevel().explode(creeper, far.x, far.y, far.z, 3, Level.ExplosionInteraction.NONE);
            double little = lost(be);
            h.getLevel().explode(creeper, at.x, at.y, at.z, 3, Level.ExplosionInteraction.NONE);
            double more = lost(be) - little;
            h.assertTrue(little > 0 && more > little * 1.5, "the nearer the more: " + little + ", " + more);
            for (int y = 2; y <= 6; y++) for (int z = 1; z <= 12; z++) h.setBlock(new BlockPos(6, y, z), Blocks.OBSIDIAN);
            double was = lost(be);
            h.getLevel().explode(creeper, at.x, at.y, at.z, 3, Level.ExplosionInteraction.NONE);
            h.assertTrue(lost(be) == was, "behind obsidian nothing reaches it");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_rockets_blast_hurts_it_once_by_both_its_damages(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.yoke(), p);
            Vec3 at = h.absoluteVec(new Vec3(4.5, 4.1, 5.5));
            Blast.detonate(h.getLevel(), at, 4, null, raider, 20, 30);
            h.assertTrue(near(lost(be), be.sheet().afterArmour(50)), "twenty and thirty, close by, once: " + lost(be));
            double was = lost(be);
            Blast.detonate(h.getLevel(), at.add(3, 0, 0), 4, null, raider, 20, 30);
            double less = lost(be) - was;
            h.assertTrue(less > 0 && less < 40, "less further off: " + less);
            was = lost(be);
            Blast.detonate(h.getLevel(), at, 4, null, p, 20, 30);
            h.assertTrue(lost(be) == was, "its owner's does nothing");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_blow_hurts_it_as_it_would_a_mob(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            BlockPos body = h.absolutePos(AT.above());
            for (ServerPlayer s : new ServerPlayer[]{p, raider}) {
                s.setPos(h.absoluteVec(new Vec3(6, 2, 5.5)));
                s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(9);
            }
            rested(raider);
            rested(p);
            ForgeHooks.onLeftClickBlock(p, body, Direction.EAST, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            h.assertTrue(lost(be) == 0, "its owner's blow does nothing");
            ForgeHooks.onLeftClickBlock(raider, body, Direction.EAST, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            double first = lost(be);
            h.assertTrue(near(first, 9), "a rested blow of nine: " + first);
            ForgeHooks.onLeftClickBlock(raider, body, Direction.EAST, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            for (int i = 0; i < 50; i++) ForgeHooks.onLeftClickBlock(raider, body, Direction.EAST, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            h.assertTrue(lost(be) == first, "no other counts straight after, however many come: " + (lost(be) - first));
            double was = lost(be);
            rested(raider);
            ForgeHooks.onLeftClickBlock(raider, body, Direction.EAST, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK);
            h.assertTrue(lost(be) == was, "letting go of the button is no blow");
            raider.setPos(h.absoluteVec(new Vec3(17, 2, 5.5)));
            ForgeHooks.onLeftClickBlock(raider, body, Direction.EAST, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            h.assertTrue(lost(be) == was, "nor one from out of reach");
            raider.setPos(h.absoluteVec(new Vec3(6, 2, 5.5)));
            h.runAfterDelay(11, () -> {
                rested(raider);
                ForgeHooks.onLeftClickBlock(raider, body, Direction.EAST, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
                h.assertTrue(near(lost(be) - was, 9), "half a second later the next does: " + (lost(be) - was));
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void tnt_nobody_lit_by_hand_and_an_end_crystal_hurt_it(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.yoke(), p);
            Vec3 at = h.absoluteVec(new Vec3(8.5, 2, 5.5));
            var tnt = new net.minecraft.world.entity.item.PrimedTnt(h.getLevel(), at.x, at.y, at.z, null);
            tnt.setFuse(2);
            h.getLevel().addFreshEntity(tnt);
            h.runAfterDelay(10, () -> {
                double by = lost(be);
                h.assertTrue(by > 0, "TNT lit by a dispenser or redstone");
                var crystal = new net.minecraft.world.entity.boss.enderdragon.EndCrystal(h.getLevel(), at.x, at.y, at.z);
                h.getLevel().addFreshEntity(crystal);
                crystal.hurt(h.getLevel().damageSources().playerAttack(raider), 1);
                h.assertTrue(lost(be) > by || be.health().wrecked(), "an end crystal: " + (lost(be) - by));
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void no_fresh_turret_takes_the_place_of_one_shot_down_while_the_fight_goes_on(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            wreck(h, be, raider);
            h.assertTrue(be.run(TurretBaseBlockEntity.OP_LIFT, p) == null, "the wreck comes off");
            ItemStack fresh = mantis();
            h.assertTrue(why(be.set(fresh, p)).equals("in_fight") && be.turret().isEmpty() && fresh.getCount() == 1, "a spare waits, and stays in the hand");
            h.runAfterDelay(203, () -> {
                h.assertTrue(be.set(fresh, p) == null && be.standing(), "ten seconds without a hit, and it goes on");
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_base_is_not_taken_down_and_set_again_for_a_fresh_turret_while_the_fight_goes_on(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h);
            takesTime(h, base(h, mantis(), p), p, raider(h));
        });
    }

    /** Shot down, a base stays where it is for ten seconds as far as its own side goes; a raider may take it at once. */
    static void takesTime(GameTestHelper h, TurretBaseBlockEntity be, ServerPlayer p, ServerPlayer foe) {
        TurretSheet s = be.sheet();
        TurretHits.shot(h.getLevel(), be.getBlockPos(), s.get(Stat.HEALTH) * 20, be.stand(), new Vec3(0, -1, 0), foe);
        TurretHits.shot(h.getLevel(), be.getBlockPos(), s.get(Stat.HEALTH) * 20, be.stand(), new Vec3(0, -1, 0), foe);
        h.assertTrue(be.health().wrecked(), "it is shot down");
        BlockPos at = be.getBlockPos();
        BlockState state = be.getBlockState();
        for (ServerPlayer one : List.of(p, foe)) one.getInventory().setItem(one.getInventory().selected, new ItemStack(Items.NETHERITE_PICKAXE));
        h.assertTrue(state.getDestroyProgress(p, h.getLevel(), at) == 0 && state.getDestroyProgress(foe, h.getLevel(), at) > 0, "its side cannot mine it from under the wreck, a raider can");
        h.assertTrue(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.BreakEvent(h.getLevel(), at, state, p)), "nor break it any other way");
        h.assertTrue(be.run(TurretBaseBlockEntity.OP_LIFT, p) == null && be.turret().isEmpty(), "the wreck comes off at once");
        h.assertTrue(state.getDestroyProgress(p, h.getLevel(), at) == 0, "nor the empty base");
        h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.PICK_UP, p)).equals("in_fight") && h.getLevel().getBlockState(at).is(state.getBlock()), "nor does the wrench pick it up, and it says how long to wait");
        h.runAfterDelay(204, () -> {
            h.assertTrue(state.getDestroyProgress(p, h.getLevel(), at) > 0, "ten seconds on it can be mined");
            h.assertTrue(be.wrench(TurretWrenchItem.Mode.PICK_UP, p) == null && !h.getLevel().getBlockState(at).is(state.getBlock()), "and picked up");
            h.succeed();
        });
    }

    /** As one who has not struck for a while. */
    private static void rested(ServerPlayer p) {
        try {
            var f = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.LivingEntity.class, "f_20922_");
            f.setInt(p, 100);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void a_strangers_turret_hurts_it_and_its_own_shots_do_not(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p), theirs = TurretAiGameTests.base(h, new BlockPos(1, 2, 5), mantis(), raider);
            // theirs fires past its front at the one before it
            BlockPos body = theirs.getBlockPos().above();
            raider.setPos(h.absoluteVec(new Vec3(2.5, 2, 8)));
            theirs.gun();
            h.getLevel().getBlockState(body).use(h.getLevel(), raider, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(body), Direction.UP, body, false));
            h.assertTrue(raider.getUUID().equals(theirs.gun().gunner()), "a raider takes the controls of their own turret");
            Vec3 way = pivot(be).subtract(pivot(theirs));
            raider.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            raider.setXRot(0);
            Gunners.trigger(raider, true);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(lost(be) > 0, "its shots hurt the other turret")).thenExecute(() -> {
                h.assertTrue(lost(theirs) == 0, "and not the one they left");
                Gunners.letGo(raider);
            }).thenSucceed();
        });
    }

    // ---- the wreck

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void out_of_health_it_stays_as_a_wreck_that_does_nothing(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 3.5, 2, 7.5), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            TurretAiGameTests.ai(h, AT.below(), p);
            var zombie = TurretAiGameTests.mob(h, EntityType.ZOMBIE, 12, 5.5, 5000);
            BlockPos body = h.absolutePos(AT.above());
            BlockHitResult at = new BlockHitResult(Vec3.atCenterOf(body), Direction.UP, body, false);
            int[] charge = {0};
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.mind().target() == zombie, "it works")).thenExecute(() -> {
                h.getLevel().getBlockState(body).use(h.getLevel(), p, InteractionHand.MAIN_HAND, at);
                h.assertTrue(p.getUUID().equals(be.gun().gunner()), "its owner fires it");
                wreck(h, be, raider);
                h.assertTrue(be.gun().gunner() == null, "wrecked, it drops its gunner");
                h.assertTrue(!be.turret().isEmpty() && h.getLevel().getBlockState(body).is(ModBlocks.TURRET_BODY.get()) && wrecks(h).isEmpty(), "it stays where it stood, with every part");
                h.getLevel().getBlockState(body).use(h.getLevel(), p, InteractionHand.MAIN_HAND, at);
                h.assertTrue(be.gun().gunner() == null, "nobody takes the controls of a wreck");
                h.assertTrue(!be.mind().ready(), "and its AI has nothing to fire");
                charge[0] = be.energy().getEnergyStored();
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.mind().target() == null && be.energy().getEnergyStored() == charge[0], "it aims at nothing and draws nothing");
                h.assertTrue(TurretHits.at(h.getLevel(), body) == null, "and there is nothing left to hurt");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void a_raider_mines_the_base_from_under_a_wreck_and_only_its_side_picks_it_up(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            var ai = TurretAiGameTests.ai(h, AT.below(), p);
            BlockPos at = h.absolutePos(AT);
            raider.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            h.startSequence().thenIdle(3).thenExecute(() -> {
                h.assertTrue(!breaks(h, at, raider) && !breaks(h, at.below(), raider), "while it stands a raider breaks neither its base nor its AI block");
                wreck(h, be, raider);
                h.assertTrue(breaks(h, at, raider) && h.getLevel().getBlockState(at).getDestroyProgress(raider, h.getLevel(), at) > 0, "a wreck does not keep them from its base");
                h.assertTrue(breaks(h, at.above(), raider), "nor from itself");
                h.assertTrue(breaks(h, at.below(), raider) && !ai.guarded(), "nor from its AI block");
                h.getLevel().destroyBlock(at, true, raider);
                h.assertTrue(h.getLevel().getBlockState(at.above()).isAir() && wrecks(h).size() == 1, "the base gone, the wreck falls: " + wrecks(h));
                TurretWreckEntity w = wrecks(h).get(0);
                h.assertTrue(TurretItem.hurtOf(w.turret()) == 1 && w.turret().is(ModItems.ANTI_PERSONNEL_TURRET.get()), "as it was");
                h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(6), e -> e.getItem().getItem() instanceof TurretItem).isEmpty(), "and no dropped item with it");
            }).thenIdle(20).thenExecute(() -> {
                TurretWreckEntity w = wrecks(h).get(0);
                w.playerTouch(raider);
                h.assertTrue(w.isAlive() && count(raider, ModItems.ANTI_PERSONNEL_TURRET.get()) == 0, "a raider cannot take it");
                w.hurt(h.getLevel().damageSources().lava(), 1000);
                w.hurt(h.getLevel().damageSources().playerAttack(raider), 1000);
                h.getLevel().explode(null, w.getX(), w.getY(), w.getZ(), 4, Level.ExplosionInteraction.NONE);
                w.tickCount = 72000;
                w.tick();
                h.assertTrue(w.isAlive(), "nothing destroys it, and an hour does not clear it away");
                CompoundTag saved = new CompoundTag();
                w.saveWithoutId(saved);
                TurretWreckEntity again = com.mrgregles.bsp_weapons.registry.ModEntities.TURRET_WRECK.get().create(h.getLevel());
                again.load(saved);
                h.assertTrue(ItemStack.matches(again.turret(), w.turret()) && p.getUUID().equals(again.owner()) && !again.mayTake(raider), "a save keeps it and whose it is");
                w.playerTouch(p);
                h.assertTrue(!w.isAlive() && count(p, ModItems.ANTI_PERSONNEL_TURRET.get()) == 1, "its owner picks it up by walking over it");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_blast_breaks_the_base_of_a_wreck_and_not_of_a_turret_that_stands(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            BlockPos at = h.absolutePos(AT);
            var level = h.getLevel();
            BlockState base = level.getBlockState(at), body = level.getBlockState(at.above());
            h.assertTrue(base.getExplosionResistance(level, at, null) > 1000 && body.getExplosionResistance(level, at.above(), null) > 1000 && TurretBaseBlockEntity.stands(level, at, base), "no blast or shot breaks it as a block while it stands");
            wreck(h, be, raider);
            h.assertTrue(base.getExplosionResistance(level, at, null) < 1000 && body.getExplosionResistance(level, at.above(), null) < 1000 && !TurretBaseBlockEntity.stands(level, at, base), "a wreck is a block like any other");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_wreck_over_the_void_waits_there(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            wreck(h, be, raider);
            h.getLevel().destroyBlock(h.absolutePos(AT), true);
            TurretWreckEntity w = wrecks(h).get(0);
            w.setPos(w.getX(), h.getLevel().getMinBuildHeight() - 40, w.getZ());
            for (int i = 0; i < 5; i++) w.tick();
            h.assertTrue(w.isAlive() && w.getY() >= h.getLevel().getMinBuildHeight(), "it comes to rest over the void: " + w.getY());
            w.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_health_totem", timeoutTicks = 400)
    public void a_wreck_is_none_of_a_totems_three(GameTestHelper h) {
        run(h, () -> {
            h.getLevel().getServer().setPvpAllowed(true);
            ServerPlayer p = owner(h), raider = raider(h);
            BspCore.Totem totem = TurretAiGameTests.totem(h, new BlockPos(9, 2, 5), p);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            TurretAiGameTests.ai(h, AT.below(), p);
            h.startSequence().thenIdle(5).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).contains(h.absolutePos(AT)), "a turret that works is one of them");
                wreck(h, be, raider);
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(!TotemWatch.three(h.getLevel(), totem).contains(h.absolutePos(AT)), "its wreck is not");
                h.setBlock(new BlockPos(9, 2, 5), Blocks.AIR);
            }).thenSucceed();
        });
    }

    // ---- lifting it off, overheating, and what stays with it

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void nobody_takes_it_down_within_ten_seconds_of_a_hit(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h), admin = owner(h);
            TestPlayers.setMode(admin, GameType.CREATIVE);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            BlockPos at = h.absolutePos(AT);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            hit(h, be, 10, new Vec3(-5, 0, 0), raider);
            h.assertTrue(why(be.run(TurretBaseBlockEntity.OP_LIFT, p)).equals("in_fight") && !be.turret().isEmpty(), "its screen says to wait");
            h.assertTrue(!breaks(h, at, p) && !breaks(h, at.above(), p) && h.getLevel().getBlockState(at).getDestroyProgress(p, h.getLevel(), at) == 0, "nor does its owner's pickaxe get it off");
            h.assertTrue(breaks(h, at, admin), "an admin in creative may");
            h.assertTrue(be.run(TurretBaseBlockEntity.OP_TURN, p) == null, "it can be turned all the same");
            h.startSequence().thenIdle(190).thenExecute(() -> h.assertTrue(why(be.run(TurretBaseBlockEntity.OP_LIFT, p)).equals("in_fight"), "nine and a half seconds are too few")).thenIdle(12).thenExecute(() -> {
                h.assertTrue(breaks(h, at, p), "after ten they mine it again");
                h.assertTrue(be.run(TurretBaseBlockEntity.OP_LIFT, p) == null && be.turret().isEmpty(), "and lift it off");
                ItemStack off = p.getInventory().items.stream().filter(s -> s.getItem() instanceof TurretItem).findFirst().orElse(ItemStack.EMPTY);
                h.assertTrue(near(TurretItem.hurtOf(off) * 120, 10), "as damaged as it was: " + TurretItem.hurtOf(off));
                h.assertTrue(be.set(off, p) == null && near(lost(be), 10), "and set again it still is");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void overheating_by_hand_costs_a_twentieth_and_never_the_last(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 3.5, 2, 7.5), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            BlockPos body = h.absolutePos(AT.above());
            h.getLevel().getBlockState(body).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(body), Direction.UP, body, false));
            p.setYRot(-90);
            p.setXRot(0);
            Gunners.trigger(p, true);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.gun().locked(), "it overheats")).thenExecute(() -> {
                h.assertTrue(near(lost(be), whole(be) * 0.05), "a twentieth: " + lost(be));
                h.assertTrue(be.health().fight() == 0, "which is no fight: it can be repaired at once");
                hit(h, be, whole(be) * 0.95 - 2, new Vec3(-5, 0, 0), raider);
            }).thenWaitUntil(() -> h.assertTrue(!be.gun().locked(), "it cools")).thenWaitUntil(() -> h.assertTrue(be.gun().locked(), "and overheats again")).thenExecute(() -> {
                h.assertTrue(near(whole(be) - lost(be), 1) && !be.health().wrecked(), "down to one, never to none: " + (whole(be) - lost(be)));
                Gunners.letGo(p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void taking_it_apart_mends_nothing(GameTestHelper h) {
        TurretAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(AT), Direction.SOUTH);
        TurretAssemblerBlockEntity be = (TurretAssemblerBlockEntity) h.getBlockEntity(AT);
        be.energy().set(20000);
        ItemStack hurt = mantis();
        TurretItem.setHurt(hurt, 0.4);
        be.items().setStackInSlot(TurretAssembly.ENGRAM, new ItemStack(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get()));
        be.items().setStackInSlot(TurretAssembly.OUTPUT, hurt);
        Component no = be.run(TurretAssembly.OP_TAKE_APART);
        h.assertTrue(no == null, "it is taken apart: " + why(no));
        for (int i = 0; i < 30; i++) be.serverTick();
        TurretAssemblerBlockEntity again = new TurretAssemblerBlockEntity(be.getBlockPos(), be.getBlockState());
        again.setLevel(h.getLevel());
        again.load(be.saveWithoutMetadata());
        for (int i = 0; i < 400; i++) again.serverTick();
        ItemStack chassis = again.items().getStackInSlot(TurretAssembly.CHASSIS);
        h.assertTrue(PartItem.wearOf(chassis) == 4000, "its chassis carries the damage, over a save as well: " + PartItem.wearOf(chassis));
        h.assertTrue(PartItem.wearOf(again.items().getStackInSlot(TurretAssembly.BARREL)) == 0, "and no other part");
        no = again.run(TurretAssembly.OP_BUILD);
        h.assertTrue(no == null, "it is built again: " + why(no));
        for (int i = 0; i < 400; i++) again.serverTick();
        ItemStack built = again.items().getStackInSlot(TurretAssembly.OUTPUT);
        h.assertTrue(built.getItem() instanceof TurretItem && Math.abs(TurretItem.hurtOf(built) - 0.4) < 1e-6, "as damaged as before: " + TurretItem.hurtOf(built));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void a_save_keeps_its_health_its_shield_and_the_fight(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.turret("heavy_turret_chassis", "turret_laser_barrel", "turret_barrel_shield"), p);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() >= be.sheet().get(Stat.SHIELD), "it fills")).thenExecute(() -> {
                hit(h, be, 25, new Vec3(-5, 0, 0), raider);
                hit(h, be, 15, new Vec3(5, 0, 2.5), raider);
            }).thenIdle(40).thenExecute(() -> {
                TurretBaseBlockEntity again = new TurretBaseBlockEntity(be.getBlockPos(), be.getBlockState());
                again.load(be.saveWithoutMetadata());
                again.setLevel(h.getLevel());
                h.assertTrue(near(lost(again), lost(be)) && lost(be) > 0, "its health");
                h.assertTrue(near(again.health().shield(), be.health().shield()) && be.health().shield() > 0, "its shield");
                h.assertTrue(again.health().fight() == be.health().fight() && be.health().fight() > 100, "and how long ago it was hit: " + again.health().fight());
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_health_told", timeoutTicks = 900)
    public void clients_are_told_of_every_hit_and_what_it_met(GameTestHelper h) {
        run(h, () -> {
            h.getLevel().getServer().setPvpAllowed(true);
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, TurretAiGameTests.turret("heavy_turret_chassis", "turret_laser_barrel", "turret_full_shield"), p);
            java.util.List<TurretHealthPacket> told = new java.util.ArrayList<>();
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() >= be.sheet().get(Stat.SHIELD), "it fills")).thenExecute(() -> {
                var was = TurretHealthPacket.SENT;
                TurretHealthPacket.SENT = told::add;
                hit(h, be, 10, new Vec3(0, 5, 0), raider);
                hit(h, be, 1000, new Vec3(5, 0, 0), raider);
                TurretHealthPacket.SENT = was;
                h.assertTrue(told.size() >= 1 && told.get(0).what() == TurretHealthPacket.MET && told.get(0).on().y > 0.99, "the first met the shield, from above: " + told);
                h.assertTrue(be.health().wrecked(), "the second wrecked it");
                TurretHealthPacket t = told.get(0);
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                t.encode(buf);
                TurretHealthPacket got = TurretHealthPacket.decode(buf);
                h.assertTrue(buf.readableBytes() == 0 && got.pos().equals(t.pos()) && got.what() == t.what() && near(got.hurt(), t.hurt()) && near(got.shield(), t.shield()) && got.on().distanceTo(t.on()) < 0.02, "the packet says the same at its other end");
                TurretBaseBlockEntity client = new TurretBaseBlockEntity(be.getBlockPos(), be.getBlockState());
                client.setLevel(h.getLevel());
                client.load(be.getUpdateTag());
                h.assertTrue(client.health().wrecked(), "a client that comes later sees the wreck");
                client.health().told(new TurretHealthPacket(t.pos(), TurretHealthPacket.BROKE, 0.25, 0, 0, new Vec3(0, 1, 0)));
                h.assertTrue(near(client.health().left(), 0.75) && client.health().sinceBroke() < 5 && client.health().fight() > 190, "and one that is told believes it");
            }).thenSucceed();
        });
    }

    // ---- the wrench

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void an_ingot_of_its_chassis_metal_mends_a_quarter_once_the_fight_is_over(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.REPAIR, p)).equals("whole"), "a whole turret takes no ingot");
            p.getInventory().add(new ItemStack(Items.GOLD_INGOT, 5));
            p.getInventory().add(new ItemStack(Items.IRON_INGOT, 2));
            wreck(h, be, raider);
            h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.REPAIR, p)).equals("in_fight") && count(p, Items.IRON_INGOT) == 2, "just hit, it takes none");
            h.assertTrue(be.run(TurretBaseBlockEntity.OP_LIFT, p) == null, "a wreck can be lifted off at once");
            ItemStack off = p.getInventory().items.stream().filter(s -> s.getItem() instanceof TurretItem).findFirst().orElse(ItemStack.EMPTY);
            TurretBaseBlockEntity second = TurretAiGameTests.base(h, new BlockPos(13, 2, 5), off, p);
            h.assertTrue(second.health().wrecked() && why(second.wrench(TurretWrenchItem.Mode.REPAIR, p)).equals("in_fight") && count(p, Items.IRON_INGOT) == 2, "and on another base it waits its ten seconds there");
            second.run(TurretBaseBlockEntity.OP_LIFT, p);
            off = p.getInventory().items.stream().filter(s -> s.getItem() instanceof TurretItem).findFirst().orElse(ItemStack.EMPTY);
            h.assertTrue(be.set(off, p) == null && be.health().wrecked(), "back where it was it is a wreck still");
            h.startSequence().thenIdle(203).thenExecute(() -> {
                h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.REPAIR, raider)).equals("not_yours") && be.health().wrecked(), "a raider repairs nothing");
                h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.REPAIR, p)).equals("repaired") && count(p, Items.IRON_INGOT) == 1 && count(p, Items.GOLD_INGOT) == 5, "one ingot of its own metal");
                h.assertTrue(near(be.health().left(), 0.25) && be.standing(), "and the wreck works again, at a quarter: " + be.health().left());
                be.wrench(TurretWrenchItem.Mode.REPAIR, p);
                h.assertTrue(near(be.health().left(), 0.5) && count(p, Items.IRON_INGOT) == 0, "another, another quarter");
                ItemStack kit = new ItemStack(Items.IRON_INGOT);
                CompoundTag mark = new CompoundTag();
                mark.putUUID("Kit", java.util.UUID.randomUUID());
                kit.getOrCreateTag().put(com.mrgregles.bsp_core.api.BspRaidKits.MARK_TAG, mark);
                h.assertTrue(BspCore.isKit(kit), "a raid kit's ingot");
                p.getInventory().add(kit);
                Component no = be.wrench(TurretWrenchItem.Mode.REPAIR, p);
                h.assertTrue(count(p, Items.IRON_INGOT) == 1, "is not theirs to spend");
                h.assertTrue(why(no).equals("missing") && near(be.health().left(), 0.5), "with none left it says so: " + no.getString());
                Object what = ((TranslatableContents) no.getContents()).getArgs()[0];
                h.assertTrue(what instanceof Component c && c.getString().equals(new ItemStack(Items.IRON_INGOT).getHoverName().getString()), "and names what is missing: " + what);
                TestPlayers.setMode(p, GameType.CREATIVE);
                be.wrench(TurretWrenchItem.Mode.REPAIR, p);
                be.wrench(TurretWrenchItem.Mode.REPAIR, p);
                h.assertTrue(be.health().left() == 1, "an admin in creative needs none, and four quarters are the whole");
                be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
                h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.REPAIR, p)).equals("nothing_here"), "an empty base has nothing to repair");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void the_wrench_turns_a_turret_and_picks_up_it_and_then_its_base(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretBaseBlockEntity be = base(h, mantis(), p);
            BlockPos at = h.absolutePos(AT);
            Direction front = be.mount().front();
            p.setItemInHand(InteractionHand.MAIN_HAND, wrench(TurretWrenchItem.Mode.TURN));
            p.setShiftKeyDown(true);
            h.assertTrue(use(h, p, at.above()) == InteractionResult.CONSUME && be.mount().front() != front && be.gun().gunner() == null, "a click on the turret turns it, sneaking or not, and takes no controls");
            Direction then = be.mount().front();
            use(h, p, at);
            h.assertTrue(be.mount().front() == then, "a button held down does not go on turning it at once");
            h.assertTrue(use(h, p, at.offset(3, -1, 0)) == InteractionResult.PASS, "on any other block it does nothing of its own");
            raider.setItemInHand(InteractionHand.MAIN_HAND, wrench(TurretWrenchItem.Mode.TURN));
            use(h, raider, at);
            raider.getCooldowns().removeCooldown(ModItems.TURRET_WRENCH.get());
            TurretWrenchItem.setMode(raider.getMainHandItem(), TurretWrenchItem.Mode.PICK_UP);
            use(h, raider, at);
            h.assertTrue(be.mount().front() == then && !be.turret().isEmpty(), "a raider's turns and takes nothing");
            hit(h, be, 5, new Vec3(-5, 0, 0), raider);
            h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.PICK_UP, p)).equals("in_fight") && !be.turret().isEmpty(), "just hit, it is not picked up");
            h.startSequence().thenIdle(203).thenExecute(() -> {
                p.getCooldowns().removeCooldown(ModItems.TURRET_WRENCH.get()); // a mock player's never run down
                TurretWrenchItem.setMode(p.getMainHandItem(), TurretWrenchItem.Mode.PICK_UP);
                int rounds = be.roundsLeft();
                use(h, p, at.above());
                h.assertTrue(be.turret().isEmpty() && count(p, ModItems.ANTI_PERSONNEL_TURRET.get()) == 1 && h.getLevel().getBlockState(at).is(ModBlocks.TURRET_BASE.get()), "the turret first");
                use(h, p, at);
                h.assertTrue(h.getLevel().getBlockState(at).is(ModBlocks.TURRET_BASE.get()), "the same press does not take the base too");
                p.getCooldowns().removeCooldown(ModItems.TURRET_WRENCH.get());
                use(h, p, at);
                h.assertTrue(h.getLevel().getBlockState(at).isAir() && count(p, ModItems.TURRET_BASE.get()) == 1 && count(p, ModItems.TURRET_ROUND.get()) == rounds, "then the base, with its rounds: " + count(p, ModItems.TURRET_ROUND.get()) + " of " + rounds);
                List<ItemEntity> fell = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)); // what would fall this very tick
                h.assertTrue(fell.isEmpty(), "and nothing falls beside them: " + fell);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_mode_changes_only_while_sneaking(GameTestHelper h) {
        ServerPlayer p = owner(h);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TURRET_WRENCH.get()));
        h.assertTrue(TurretWrenchItem.modeOf(p.getMainHandItem()) == TurretWrenchItem.Mode.TURN, "a fresh one turns");
        TurretWrenchItem.step(p, false);
        h.assertTrue(TurretWrenchItem.modeOf(p.getMainHandItem()) == TurretWrenchItem.Mode.TURN, "standing, the wheel changes nothing");
        p.setShiftKeyDown(true);
        TurretWrenchItem.step(p, false);
        h.assertTrue(TurretWrenchItem.modeOf(p.getMainHandItem()) == TurretWrenchItem.Mode.PICK_UP, "sneaking, one on");
        TurretWrenchItem.step(p, true);
        TurretWrenchItem.step(p, true);
        h.assertTrue(TurretWrenchItem.modeOf(p.getMainHandItem()) == TurretWrenchItem.Mode.REPAIR, "and back, round to the last");
        TurretWrenchItem.step(p, false);
        h.assertTrue(TurretWrenchItem.modeOf(p.getMainHandItem()) == TurretWrenchItem.Mode.TURN, "and on from the last to the first");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        TurretWrenchItem.step(p, false);
        h.assertTrue(!p.getMainHandItem().hasTag(), "with no wrench in hand nothing");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void it_is_made_of_three_steel_a_core_and_redstone(GameTestHelper h) {
        var recipe = h.getLevel().getRecipeManager().byKey(new ResourceLocation(BspWeapons.MODID, "turret_wrench")).orElse(null);
        h.assertTrue(recipe != null && recipe.getResultItem(h.getLevel().registryAccess()).is(ModItems.TURRET_WRENCH.get()) && recipe.getResultItem(h.getLevel().registryAccess()).getCount() == 1, "it has a recipe");
        long core = recipe.getIngredients().stream().filter(i -> i.test(ModItems.WEAPON_CORE.get().of(1)) && i.test(ModItems.WEAPON_CORE.get().of(5))).count();
        long redstone = recipe.getIngredients().stream().filter(i -> i.test(new ItemStack(Items.REDSTONE))).count();
        long filled = recipe.getIngredients().stream().filter(i -> i != net.minecraft.world.item.crafting.Ingredient.EMPTY).count();
        h.assertTrue(core == 1 && redstone == 1 && filled == 5, "any Weapon Core, one redstone and three more: " + core + ", " + redstone + ", " + filled);
        h.assertTrue(new ItemStack(ModItems.TURRET_WRENCH.get()).getMaxStackSize() == 1 && !new ItemStack(ModItems.TURRET_WRENCH.get()).isDamageableItem(), "it never wears out");
        h.succeed();
    }
}
