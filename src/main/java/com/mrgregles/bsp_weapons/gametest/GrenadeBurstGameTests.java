package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.item.ArcGrenadeItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;


/**
 * WP-12c, the thrown grenade (D454, D455, D458, D459): it bounces up to three times, rolls on and comes to rest on the floor, and
 * comes back off a wall; three seconds after the release it bursts as a Tier I pulse reaching four blocks, on living things and
 * machines; with its thrower gone it leaves machines alone; lying on the ground a blow, an arrow or a lance sets it off at once,
 * harm with nothing behind it does not, and in the air nothing does; read back from a save it fades without bursting.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class GrenadeBurstGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static void clear(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int y = 1; y < 9; y++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
    }

    private static ServerPlayer thrower(GameTestHelper h, double x, double z, float yaw) {
        ServerPlayer player = TestPlayers.mockServerPlayer(h);
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        player.setYHeadRot(yaw);
        player.setOnGround(true);
        return player;
    }

    /** A grenade of this thrower's let fall from half a block over the floor here, as if it had been thrown there. */
    private static ArcGrenadeEntity drop(GameTestHelper h, ServerPlayer thrower, double x, double z) {
        ArcGrenadeEntity g = new ArcGrenadeEntity(h.getLevel(), thrower);
        Vec3 at = h.absoluteVec(new Vec3(x, 2.5, z));
        g.setPos(at.x, at.y, at.z);
        g.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    private static Zombie husk(GameTestHelper h, double x, double z) {
        Zombie husk = h.spawn(EntityType.HUSK, new Vec3(x, 2, z));
        husk.setNoAi(true);
        return husk;
    }

    private static WeaponEnhancerBlockEntity enhancer(GameTestHelper h, BlockPos at, int energy) {
        h.setBlock(at, ModBlocks.WEAPON_ENHANCER.get());
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        be.energy().set(energy);
        return be;
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    @GameTest(template = EMPTY, batch = "grenade_flight", timeoutTicks = 200)
    public void it_bounces_up_to_three_times_rolls_on_and_comes_to_rest_on_the_floor(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            ServerPlayer player = thrower(h, 1.5, 1.5, -45f);
            Vec3 from = player.position();
            ItemStack stack = new ItemStack(ModItems.ARC_GRENADE.get(), 1);
            stack.releaseUsing(h.getLevel(), player, ArcGrenadeItem.USE_TICKS - 25);
            ArcGrenadeEntity g = h.getLevel().getEntitiesOfClass(ArcGrenadeEntity.class, player.getBoundingBox().inflate(3), e -> e.getOwner() == player).stream().findFirst().orElse(null);
            if (g == null) { h.fail("the throw put a grenade in the world"); return; }
            int[] most = {0};
            h.onEachTick(() -> most[0] = Math.max(most[0], g.bounces()));
            h.succeedWhen(() -> {
                h.assertTrue(g.resting(), "the grenade comes to rest");
                double landed = flat(g.firstLanding(), from), rest = flat(g.position(), from);
                h.assertTrue(most[0] >= 1 && most[0] <= ArcGrenadeEntity.MAX_BOUNCES, "it bounced once to three times (D454), got " + most[0]);
                h.assertTrue(rest > landed + 0.5 && rest < landed + 6, "it went on past where it first landed, but not far: landed at " + landed + ", rests at " + rest);
                h.assertTrue(Math.abs(g.getY() - h.absoluteVec(new Vec3(0, 2, 0)).y) < 0.05, "it rests on the floor's top, at " + h.relativeVec(g.position()));
                g.discard();
                clear(h);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_flight", timeoutTicks = 200)
    public void off_a_wall_it_comes_back(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            for (int x = 0; x < 24; x++) for (int y = 2; y < 9; y++) h.setBlock(new BlockPos(x, y, 9), Blocks.STONE);
            ServerPlayer player = thrower(h, 12.5, 2.5, 0f);
            ItemStack stack = new ItemStack(ModItems.ARC_GRENADE.get(), 1);
            stack.releaseUsing(h.getLevel(), player, ArcGrenadeItem.USE_TICKS - 25);
            ArcGrenadeEntity g = h.getLevel().getEntitiesOfClass(ArcGrenadeEntity.class, player.getBoundingBox().inflate(3), e -> e.getOwner() == player).stream().findFirst().orElse(null);
            if (g == null) { h.fail("the throw put a grenade in the world"); return; }
            double wall = h.absoluteVec(new Vec3(0, 0, 9)).z;
            double[] furthest = {Double.NEGATIVE_INFINITY};
            h.onEachTick(() -> furthest[0] = Math.max(furthest[0], g.getZ()));
            h.succeedWhen(() -> {
                h.assertTrue(g.resting() || g.isRemoved(), "the grenade comes to rest or bursts");
                h.assertTrue(furthest[0] > wall - 0.5 && furthest[0] < wall, "it reached the wall and did not go into it: furthest " + (furthest[0] - wall) + " from its face");
                h.assertTrue(g.getZ() < furthest[0] - 1, "and came back off it, at least a block: at " + h.relativeVec(g.position()));
                g.discard();
                clear(h);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_burst", timeoutTicks = 200)
    public void three_seconds_after_the_release_it_bursts_as_a_tier_one_pulse_reaching_four_blocks(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            ServerPlayer player = thrower(h, 2.5, 2.5, 0f);
            // the burst's middle is about (12.5, 2.1, 12.5): a husk 2.2 and one 3.4 blocks off (to their boxes) are in reach, one 4.5 is not;
            // a machine 1.5 and one 3.5 blocks off are, one 4.5 is not, so a reach of 3 would fail
            Zombie near = husk(h, 15, 12), edge = husk(h, 16.2, 12.5), far = husk(h, 17.3, 12.5);
            WeaponEnhancerBlockEntity hit = enhancer(h, new BlockPos(12, 2, 14), 5000), edgeMachine = enhancer(h, new BlockPos(12, 2, 16), 5000), spared = enhancer(h, new BlockPos(12, 2, 17), 5000);
            ArcGrenadeEntity[] g = new ArcGrenadeEntity[1];
            long[] at = new long[1];
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(near.tickCount >= 2 && edge.tickCount >= 2 && far.tickCount >= 2, "the husks are ticking"))
                    .thenExecute(() -> { g[0] = drop(h, player, 12.5, 12.5); at[0] = h.getLevel().getGameTime(); })
                    .thenWaitUntil(() -> h.assertTrue(g[0].isRemoved(), "the grenade bursts"))
                    .thenExecute(() -> {
                        long lived = h.getLevel().getGameTime() - at[0];
                        h.assertTrue(lived >= ArcGrenadeEntity.FUSE_TICKS - 1 && lived <= ArcGrenadeEntity.FUSE_TICKS + 2, "three seconds after it left the hand (D455), got " + lived);
                        h.assertTrue(near.getMaxHealth() - near.getHealth() > 1.9 && near.getMaxHealth() - near.getHealth() < 2.1 && Disruption.disrupted(near), "a husk three blocks off takes 2 and is Disrupted (D459): " + near.getHealth());
                        h.assertTrue(near.getDeltaMovement().horizontalDistance() < 0.01, "and is not pushed away from the thrower: an EMP throws nobody (E1), moving " + near.getDeltaMovement());
                        h.assertTrue(Disruption.disrupted(edge) && edge.getHealth() < edge.getMaxHealth(), "one 3.4 blocks off is hit too: the reach is four, not the rifle's three");
                        h.assertTrue(far.getHealth() == far.getMaxHealth() && !Disruption.disrupted(far), "one 4.5 blocks off is untouched");
                        BlockPos hitAt = h.absolutePos(new BlockPos(12, 2, 14)), sparedAt = h.absolutePos(new BlockPos(12, 2, 17));
                        h.assertTrue(EmpStops.stopped(h.getLevel(), hitAt) && hit.energy().getEnergyStored() == 0, "a machine two blocks off is stopped and emptied");
                        h.assertTrue(EmpStops.stopped(h.getLevel(), h.absolutePos(new BlockPos(12, 2, 16))) && edgeMachine.energy().getEnergyStored() == 0, "and one 3.5 blocks off");
                        h.assertTrue(!EmpStops.stopped(h.getLevel(), sparedAt) && spared.energy().getEnergyStored() == 5000, "one 4.5 blocks off runs on with its energy");
                        near.discard();
                        edge.discard();
                        far.discard();
                        clear(h);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_burst", timeoutTicks = 200)
    public void with_its_thrower_gone_it_leaves_machines_alone_but_still_bursts_on_creatures(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            ServerPlayer player = thrower(h, 2.5, 2.5, 0f);
            Zombie near = husk(h, 15, 12);
            WeaponEnhancerBlockEntity machine = enhancer(h, new BlockPos(12, 2, 14), 5000);
            ArcGrenadeEntity[] g = new ArcGrenadeEntity[1];
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(near.tickCount >= 2, "the husk is ticking"))
                    .thenExecute(() -> {
                        g[0] = drop(h, player, 12.5, 12.5);
                        player.remove(Entity.RemovalReason.KILLED); // the thrower dies (or leaves) while it lies there
                        h.assertTrue(g[0].getOwner() == null && !g[0].actsOnMachines(), "with its thrower gone it acts on no machine");
                    })
                    .thenWaitUntil(() -> h.assertTrue(g[0].isRemoved(), "the grenade bursts"))
                    .thenExecute(() -> {
                        h.assertTrue(Disruption.disrupted(near) && near.getHealth() < near.getMaxHealth(), "the husk is still hit, as nobody's: creatures are, players are not");
                        BlockPos machineAt = h.absolutePos(new BlockPos(12, 2, 14));
                        h.assertTrue(!EmpStops.stopped(h.getLevel(), machineAt) && machine.energy().getEnergyStored() == 5000, "the machine is not stopped and keeps its energy");
                        near.discard();
                        clear(h);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_burst", timeoutTicks = 200)
    public void lying_on_the_ground_a_blow_an_arrow_or_a_lance_sets_it_off_and_nothing_else_does(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            ServerPlayer player = thrower(h, 2.5, 2.5, 0f);
            ArcGrenadeEntity blow = drop(h, player, 4.5, 8.5), arrow = drop(h, player, 10.5, 8.5), lance = drop(h, player, 16.5, 8.5);
            ArcGrenadeEntity flying = new ArcGrenadeEntity(h.getLevel(), player);
            Vec3 high = h.absoluteVec(new Vec3(20.5, 8.5, 20.5));
            flying.setPos(high.x, high.y, high.z);
            flying.setDeltaMovement(0, 0.6, 0);
            h.getLevel().addFreshEntity(flying);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(blow.lying() && arrow.lying() && lance.lying(), "the three grenades are lying on the floor"))
                    .thenExecute(() -> {
                        h.assertTrue(!flying.lying() && !flying.isPickable() && !flying.hurt(h.getLevel().damageSources().playerAttack(player), 1f) && !flying.isRemoved(), "in the air nothing sets it off and nothing can aim at it");
                        h.assertTrue(!blow.hurt(h.getLevel().damageSources().inFire(), 1f) && !blow.hurt(h.getLevel().damageSources().fall(), 1f) && !blow.isRemoved(), "fire and a fall, with nothing behind them, do not");
                        h.assertTrue(blow.isPickable(), "lying, it can be aimed at");
                        player.attack(blow);
                        h.assertTrue(blow.isRemoved() && blow.tickCount < ArcGrenadeEntity.FUSE_TICKS, "a blow sets it off at once (D458)");
                        Arrow shot = new Arrow(h.getLevel(), arrow.getX(), arrow.getY() + 3, arrow.getZ());
                        shot.setDeltaMovement(0, -2, 0);
                        h.getLevel().addFreshEntity(shot);
                        Vec3 above = lance.position().add(0, 4, 0);
                        LaserBoltEntity bolt = new LaserBoltEntity(h.getLevel(), player, 1, 0, 30, 0x19D3B0);
                        bolt.setPos(above.x, above.y, above.z);
                        bolt.setDeltaMovement(0, -2.5, 0);
                        h.getLevel().addFreshEntity(bolt);
                    })
                    .thenWaitUntil(() -> h.assertTrue(arrow.isRemoved() && lance.isRemoved(), "an arrow and a lance set theirs off"))
                    .thenExecute(() -> {
                        h.assertTrue(arrow.tickCount < ArcGrenadeEntity.FUSE_TICKS && lance.tickCount < ArcGrenadeEntity.FUSE_TICKS, "before their fuses ran out");
                        flying.discard();
                        h.getLevel().getEntitiesOfClass(Arrow.class, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24)))).forEach(Entity::discard);
                        clear(h);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_burst", timeoutTicks = 100)
    public void one_read_back_from_a_save_fades_without_bursting(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            ServerPlayer player = thrower(h, 2.5, 2.5, 0f);
            Zombie near = husk(h, 13.5, 12.5);
            ArcGrenadeEntity[] copy = new ArcGrenadeEntity[1];
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(near.tickCount >= 2, "the husk is ticking"))
                    .thenExecute(() -> {
                        ArcGrenadeEntity g = drop(h, player, 12.5, 12.5);
                        CompoundTag saved = g.saveWithoutId(new CompoundTag());
                        g.discard();
                        copy[0] = ModEntities.ARC_GRENADE.get().create(h.getLevel());
                        copy[0].load(saved);
                        h.getLevel().addFreshEntity(copy[0]);
                    })
                    .thenWaitUntil(() -> h.assertTrue(copy[0].isRemoved(), "the grenade read back from a save is gone"))
                    .thenExecute(() -> {
                        h.assertTrue(copy[0].tickCount < 5, "at once, got " + copy[0].tickCount + " ticks");
                        h.assertTrue(near.getHealth() == near.getMaxHealth() && !Disruption.disrupted(near), "and burst on nobody");
                        near.discard();
                        clear(h);
                    })
                    .thenSucceed();
        });
    }
}
