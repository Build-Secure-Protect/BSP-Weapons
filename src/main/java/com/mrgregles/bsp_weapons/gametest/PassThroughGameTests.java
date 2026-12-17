package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.dummy.TestDummyEntity;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.SlugEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * A slug that goes on through what it hits (D323, D336, D337): up to a set count of living things, weaker after each,
 * stopped by a block, a Test Dummy, or a living thing met after the last it may hurt. Each test has a batch of its own:
 * they stand mobs in a lane and count what one slug did to each.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PassThroughGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ServerPlayer shooter(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f); // along +x
        return p;
    }

    /** A husk: a zombie the daylight does not burn, so its health is the slug's doing alone whatever the test world's hour. */
    private static Zombie zombie(GameTestHelper h, BlockPos at) {
        Zombie z = h.spawn(EntityType.HUSK, at);
        z.setNoAi(true);
        z.setBaby(false); // a child is shorter than the line of the shot
        z.setHealth(z.getMaxHealth());
        return z;
    }

    private static void floor(GameTestHelper h, int z) {
        for (int x = 1; x <= 22; x++) for (int dz = -1; dz <= 1; dz++) h.setBlock(new BlockPos(x, 1, z + dz), Blocks.STONE);
    }

    /** Runs {@code fire} once on the first tick the server is running the whole lane, after clearing mobs earlier runs left there. */
    private static void whenLaneRuns(GameTestHelper h, int z, boolean[] fired, Runnable fire, Zombie... keep) {
        h.onEachTick(() -> {
            if (fired[0]) return;
            for (int x = 0; x <= 23; x++) if (!h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(x, 3, z)))) return;
            TestPlayers.removeMobsExcept(h, keep);
            fired[0] = true;
            fire.run();
        });
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-3;
    }

    @GameTest(template = EMPTY, batch = "pass_through_line", timeoutTicks = 200)
    public void a_slug_goes_through_three_in_a_line_a_quarter_weaker_after_each_and_the_fourth_stops_it_unhurt(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            floor(h, 5);
            TestPlayers.removeMobs(h);
            // five in a line; a slug from x 2.5 at six blocks a tick meets the first three inside one step, the fourth in the next,
            // and would reach the fifth only in the step after that
            Zombie[] line = {zombie(h, new BlockPos(5, 2, 5)), zombie(h, new BlockPos(7, 2, 5)), zombie(h, new BlockPos(8, 2, 5)), zombie(h, new BlockPos(11, 2, 5)), zombie(h, new BlockPos(17, 2, 5))};
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 5));
            SlugEntity slug = new SlugEntity(h.getLevel(), p, 16, 100, 60, 0x19D3B0); // all of it skips armour, so each figure is exact whatever a zombie wears
            slug.through(3, 0.25);
            slug.push(1);
            slug.fly(new Vec3(6, 0, 0));
            boolean[] fired = {false};
            whenLaneRuns(h, 5, fired, () -> h.getLevel().addFreshEntity(slug), line);
            h.succeedWhen(() -> {
                h.assertTrue(fired[0], "the lane is not being run by the server yet");
                h.assertTrue(slug.isRemoved(), "the slug is gone");
                float full = line[0].getMaxHealth();
                String got = line[0].getHealth() + ", " + line[1].getHealth() + ", " + line[2].getHealth() + ", " + line[3].getHealth() + ", " + line[4].getHealth();
                h.assertTrue(near(full - line[0].getHealth(), 16) && near(full - line[1].getHealth(), 12) && near(full - line[2].getHealth(), 9), "16, then 12, then 9: " + got);
                h.assertTrue(line[3].getHealth() == full && line[4].getHealth() == full, "the fourth stops it unhurt and the fifth is never reached: " + got);
                // each one hurt is thrown along the shot, by more than a plain hit's 0.4 of speed; the one that stopped it is not
                for (int i = 0; i < 3; i++) h.assertTrue(line[i].getDeltaMovement().x > 0.5, "the shove is on each target it hurts: number " + (i + 1) + " has " + line[i].getDeltaMovement());
                h.assertTrue(line[3].getDeltaMovement().horizontalDistance() < 1e-6, "the fourth is not thrown: " + line[3].getDeltaMovement());
                h.assertTrue(slug.passed() == 3 && near(slug.damage(), 6.75), "it went through three and was left with 6.75: " + slug.passed() + ", " + slug.damage());
                h.assertTrue(slug.travelled() <= 12, "stopped at the fourth, inside its second step: " + slug.travelled());
                for (Zombie z : line) h.assertTrue(z == line[3] || z == line[4] || z.getLastDamageSource() != null && z.getLastDamageSource().getEntity() == p, "each hit is the shooter's");
                TestPlayers.removeMobs(h);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "pass_through_wall", timeoutTicks = 200)
    public void a_block_stops_a_slug_that_goes_through_and_takes_its_block_damage(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            floor(h, 5);
            TestPlayers.removeMobs(h);
            Zombie first = zombie(h, new BlockPos(5, 2, 5)), behind = zombie(h, new BlockPos(11, 2, 5));
            for (int y = 2; y <= 4; y++) for (int z = 4; z <= 6; z++) h.setBlock(new BlockPos(8, y, z), Blocks.OAK_PLANKS); // a plank wall
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 5));
            SlugEntity slug = new SlugEntity(h.getLevel(), p, 16, 100, 60, 0x19D3B0);
            slug.through(3, 0.25);
            slug.blockDamage(7); // planks break above 6 (D246): the whole 7 breaks them, three quarters of it would not
            slug.fly(new Vec3(6, 0, 0));
            boolean[] fired = {false};
            whenLaneRuns(h, 5, fired, () -> h.getLevel().addFreshEntity(slug), first, behind);
            h.succeedWhen(() -> {
                h.assertTrue(fired[0], "the lane is not being run by the server yet");
                h.assertTrue(slug.isRemoved(), "the slug is gone");
                h.assertTrue(near(first.getMaxHealth() - first.getHealth(), 16) && slug.passed() == 1, "it went through the first: " + first.getHealth());
                h.assertTrue(behind.getHealth() == behind.getMaxHealth(), "the wall kept the one behind it safe, though the slug had two more to go through");
                h.assertTrue(h.getBlockState(new BlockPos(8, 3, 5)).isAir(), "the block it stopped in took its whole block damage and broke: " + h.getBlockState(new BlockPos(8, 3, 5)));
                h.assertTrue(!h.getBlockState(new BlockPos(8, 3, 4)).isAir() && !h.getBlockState(new BlockPos(8, 3, 6)).isAir(), "one block, not the wall");
                TestPlayers.removeMobs(h);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "pass_through_dummy", timeoutTicks = 200)
    public void a_test_dummy_stops_a_slug_that_goes_through_and_reads_the_weakened_hit(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            floor(h, 5);
            TestPlayers.removeMobs(h);
            DummyGameTests.clear(h);
            Zombie first = zombie(h, new BlockPos(5, 2, 5)), behind = zombie(h, new BlockPos(11, 2, 5));
            TestDummyEntity dummy = DummyGameTests.dummy(h, new BlockPos(8, 2, 5));
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 5));
            SlugEntity slug = new SlugEntity(h.getLevel(), p, 16, 100, 60, 0x19D3B0);
            slug.through(3, 0.25);
            slug.fly(new Vec3(6, 0, 0));
            boolean[] fired = {false};
            whenLaneRuns(h, 5, fired, () -> h.getLevel().addFreshEntity(slug), first, behind);
            h.succeedWhen(() -> {
                h.assertTrue(fired[0], "the lane is not being run by the server yet");
                h.assertTrue(slug.isRemoved(), "the slug is gone");
                h.assertTrue(near(first.getMaxHealth() - first.getHealth(), 16), "the first was gone through: " + first.getHealth());
                h.assertTrue(dummy.hits() == 1 && near(dummy.lastHit(), 12) && near(dummy.unarmoured(), 12), "the dummy read the hit a quarter weaker: " + dummy.hits() + " hits, " + dummy.lastHit() + ", " + dummy.unarmoured());
                h.assertTrue(slug.passed() == 1 && behind.getHealth() == behind.getMaxHealth(), "the dummy stopped it: the one behind is unhurt");
                DummyGameTests.clear(h);
                TestPlayers.removeMobs(h);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "pass_through_unhurt", timeoutTicks = 200)
    public void a_target_that_takes_no_damage_is_gone_through_and_counted_but_not_thrown(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            floor(h, 5);
            TestPlayers.removeMobs(h);
            Zombie proof = zombie(h, new BlockPos(5, 2, 5)), next = zombie(h, new BlockPos(8, 2, 5));
            proof.setInvulnerable(true);
            Vec3 stood = proof.position();
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 5));
            SlugEntity slug = new SlugEntity(h.getLevel(), p, 16, 100, 12, 0x19D3B0);
            slug.through(3, 0.25);
            slug.push(3); // three blocks of shove: a thrown husk would be well off its spot
            slug.fly(new Vec3(6, 0, 0));
            boolean[] fired = {false};
            int[] waited = {0};
            whenLaneRuns(h, 5, fired, () -> h.getLevel().addFreshEntity(slug), proof, next);
            h.succeedWhen(() -> {
                h.assertTrue(fired[0], "the lane is not being run by the server yet");
                h.assertTrue(slug.isRemoved() && ++waited[0] > 10, "the slug is gone, and a thrown husk has had time to move");
                // a husk with no AI does not travel, so a throw is read from the speed it was given, which stays on it
                h.assertTrue(proof.getHealth() == proof.getMaxHealth() && proof.position().distanceTo(stood) < 0.05 && proof.getDeltaMovement().horizontalDistance() < 1e-6, "it took nothing and was not thrown (D363): " + proof.getDeltaMovement());
                h.assertTrue(slug.passed() == 2 && near(next.getMaxHealth() - next.getHealth(), 12) && next.getDeltaMovement().x > 0.2,
                        "it was gone through and counted all the same: the one behind took 12 and was thrown: " + next.getHealth() + ", " + next.getDeltaMovement());
                TestPlayers.removeMobs(h);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "pass_through_data")
    public void a_class_names_how_many_its_slug_goes_through_and_the_lance_names_none(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            h.assertTrue(h.getLevel().isNight() && h.getLevel().getDayTime() % 24000 == TestNight.MIDNIGHT && !h.getLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT), "the tests are run at night, the clock stopped: " + h.getLevel().getDayTime());
            Pattern lance = WeaponData.pattern(id("longshot_lance"));
            h.assertTrue(lance.through() == 0 && lance.passLoss() == 0 && WeaponData.pattern(id("laser_pistol")).through() == 0, "the Lance's slug stops in the first thing it hits, as before");
            Pattern driver = new Pattern(id("test_driver"), WeaponKind.PROJECTILE, List.of(PartKind.BARREL), new Sheet(), null, 0, 0, 1, false, 1, 1, null, 3, 0.25);
            h.assertTrue(driver.through() == 3 && driver.passLoss() == 0.25, "a class may name three and a quarter");
            for (int bad : new int[]{-1, Pattern.MAX_THROUGH + 1}) {
                try {
                    new Pattern(id("bad"), WeaponKind.PROJECTILE, List.of(PartKind.BARREL), new Sheet(), null, 0, 0, 1, false, 1, 1, null, bad, 0);
                    h.fail("a count of " + bad + " was taken");
                } catch (IllegalArgumentException expected) {
                    // refused
                }
            }
            for (double bad : new double[]{-0.1, 1.1, Double.NaN}) {
                try {
                    new Pattern(id("bad"), WeaponKind.PROJECTILE, List.of(PartKind.BARREL), new Sheet(), null, 0, 0, 1, false, 1, 1, null, 3, bad);
                    h.fail("a loss of " + bad + " was taken");
                } catch (IllegalArgumentException expected) {
                    // refused
                }
            }
            // the shot itself holds no more than the cap, whatever it is told, and a Lance's own slug is told none
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 5));
            SlugEntity wild = new SlugEntity(h.getLevel(), p, 16, 0, 12, 0x19D3B0);
            wild.through(900, Double.NaN);
            h.assertTrue(wild.through() == Pattern.MAX_THROUGH, "a shot goes through no more than the cap: " + wild.through());
            ItemStack held = ChargeGameTests.lance();
            h.assertTrue(Firing.tryFire(h.getLevel(), p, held) == Firing.Refusal.NONE, "the Lance fired");
            List<LaserBoltEntity> shots = h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(160)).stream().filter(b -> b.getOwner() == p).toList();
            h.assertTrue(shots.size() == 1 && shots.get(0).through() == 0, "its slug goes through nothing");
            shots.forEach(LaserBoltEntity::discard);
            h.succeed();
        });
    }
}
