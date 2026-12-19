package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.PulseEntity;
import com.mrgregles.bsp_weapons.weapon.SlugEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * D514: a shot of this mod's never catches fire. A lance, a slug, an Arc Disruptor's ball and an Arc Grenade sent through
 * lava come out unlit, so where they land they prime no TNT and light no campfire and no candle.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class BurningShotGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** Three lanes along x, one for each thing the shot lands on, far enough apart that their lava never meets. */
    private static final int[] LANES = {4, 11, 18};
    private static final int TARGET_X = 14;
    /** A shot flies along its lane from x 3.5 at this height (inside the lava at x 7, low enough to meet a campfire and a single candle). */
    private static final BlockPos ALONG_LAVA = new BlockPos(7, 3, 0);
    private static final Vec3 ALONG_START = new Vec3(3.5, 3.2, 0.5);
    /** Its range: past what it is sent at (ten and a half blocks on), short of the next test's ground. */
    private static final double RANGE = 12;
    /** A grenade falls from just over a lava block hung above the thing it lands on; the lava only flows after thirty ticks, and it is gone long before. */
    private static final BlockPos OVER_LAVA = new BlockPos(TARGET_X, 6, 0);
    private static final Vec3 OVER_START = new Vec3(TARGET_X + 0.5, 7.6, 0.5);
    /** Every shot is through the lava by about the sixteenth tick, and lava flows from the thirtieth. */
    private static final int LAVA_TICKS = 22;

    @GameTest(template = EMPTY, batch = "burning_shots", timeoutTicks = 200)
    public void a_lance_through_lava_primes_and_lights_nothing(GameTestHelper h) {
        run(h, (level, shooter) -> new LaserBoltEntity(level, shooter, 4, 0, RANGE, 0x19D3B0), ALONG_LAVA, ALONG_START, new Vec3(1, 0, 0));
    }

    @GameTest(template = EMPTY, batch = "burning_shots", timeoutTicks = 200)
    public void a_slug_through_lava_primes_and_lights_nothing(GameTestHelper h) {
        run(h, (level, shooter) -> new SlugEntity(level, shooter, 4, 0, RANGE, 0x19D3B0), ALONG_LAVA, ALONG_START, new Vec3(1, 0, 0));
    }

    @GameTest(template = EMPTY, batch = "burning_shots", timeoutTicks = 200)
    public void an_arc_disruptor_ball_through_lava_primes_and_lights_nothing(GameTestHelper h) {
        run(h, (level, shooter) -> new PulseEntity(level, shooter, 2, RANGE, 0x19D3B0, 1, 20), ALONG_LAVA, ALONG_START, new Vec3(1, 0, 0));
    }

    @GameTest(template = EMPTY, batch = "burning_shots", timeoutTicks = 200)
    public void an_arc_grenade_through_lava_primes_and_lights_nothing(GameTestHelper h) {
        run(h, ArcGrenadeEntity::new, OVER_LAVA, OVER_START, Vec3.ZERO); // let fall: it drops through the lava onto the block
    }

    /**
     * Lays three lanes, each with a lava block and TNT, an unlit campfire or an unlit candle, sends one shot down each from
     * {@code start} (its lane's z added) through the lava at {@code lava}, and checks the shots went through the lava,
     * were never on fire, and left the three as they were.
     */
    private static void run(GameTestHelper h, BiFunction<ServerLevel, ServerPlayer, Projectile> make, BlockPos lava, Vec3 start, Vec3 velocity) {
        ServerLevel level = h.getLevel();
        BlockState[] targets = {
                Blocks.TNT.defaultBlockState(),
                Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false),
                Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, false)};
        ServerPlayer shooter = TestPlayers.mockServerPlayer(h);
        Vec3 corner = h.absoluteVec(new Vec3(0.5, 2, 0.5));
        shooter.moveTo(corner.x, corner.y, corner.z, -90f, 0f);
        List<Projectile> shots = new ArrayList<>();
        boolean[] inLava = new boolean[LANES.length], burning = {false};
        Vec3[] last = new Vec3[LANES.length];
        TestGround.whenRunning(h, () -> {
            for (int i = 0; i < LANES.length; i++) {
                int z = LANES[i];
                for (int x = 1; x <= 20; x++) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
                h.setBlock(lava.offset(0, 0, z), Blocks.LAVA);
                h.setBlock(new BlockPos(TARGET_X, 3, z), targets[i]);
                Projectile shot = make.apply(level, shooter);
                Vec3 at = h.absoluteVec(start.add(0, 0, z));
                shot.setPos(at.x, at.y, at.z);
                shot.setDeltaMovement(velocity);
                if (shot instanceof LaserBoltEntity bolt) bolt.fly(velocity);
                level.addFreshEntity(shot);
                shots.add(shot);
            }
            h.onEachTick(() -> {
                for (int i = 0; i < shots.size(); i++) {
                    Projectile shot = shots.get(i);
                    if (shot.isRemoved()) continue;
                    last[i] = shot.position();
                    if (shot.isInLava()) inLava[i] = true;
                    if (shot.isOnFire() || shot.getRemainingFireTicks() > 0) burning[0] = true; // never set alight at all, not only never drawn so
                }
            });
            // the lava goes at a set time, landed or not, before it can flow (thirty ticks) or set anything alight itself
            h.runAfterDelay(LAVA_TICKS, () -> unlava(h, lava));
            h.startSequence().thenWaitUntil(() -> {
                for (int i = 0; i < shots.size(); i++) {
                    Projectile shot = shots.get(i);
                    boolean landed = shot.isRemoved() || shot instanceof ArcGrenadeEntity g && g.firstLanding() != null;
                    boolean changed = !level.getBlockState(h.absolutePos(new BlockPos(TARGET_X, 3, LANES[i]))).equals(targets[i]);
                    h.assertTrue(landed || changed, "the shot down lane " + LANES[i] + " has landed");
                }
            }).thenExecute(() -> {
                List<PrimedTnt> primed = unlava(h, lava);
                List<String> wrong = new ArrayList<>();
                for (int i = 0; i < LANES.length; i++) {
                    if (!inLava[i]) wrong.add("the shot down lane " + LANES[i] + " never went through the lava");
                    Vec3 seen = last[i] == null ? null : h.relativeVec(last[i]);
                    if (seen == null || seen.distanceTo(new Vec3(TARGET_X + 0.5, 3.5, LANES[i] + 0.5)) > 2)
                        wrong.add("the shot down lane " + LANES[i] + " ended short of what it was sent at, last seen at " + seen);
                    BlockState now = level.getBlockState(h.absolutePos(new BlockPos(TARGET_X, 3, LANES[i])));
                    if (!now.equals(targets[i])) wrong.add("lane " + LANES[i] + " reads " + now);
                }
                if (burning[0]) wrong.add("a shot was on fire");
                if (!primed.isEmpty()) wrong.add(primed.size() + " TNT primed");
                for (Projectile shot : shots) shot.discard();
                clear(h);
                h.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
                h.succeed();
            });
        });
    }

    /** Takes the lava away and any TNT primed, so that a failure never blows up the test ground; gives the TNT found. */
    private static List<PrimedTnt> unlava(GameTestHelper h, BlockPos lava) {
        for (int z : LANES) h.setBlock(lava.offset(0, 0, z), Blocks.AIR);
        List<PrimedTnt> primed = h.getLevel().getEntitiesOfClass(PrimedTnt.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24))));
        primed.forEach(PrimedTnt::discard);
        return primed;
    }

    /** Takes away the lanes, the lava's flow and what the shots landed on. */
    private static void clear(GameTestHelper h) {
        for (int z : LANES) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int x = 0; x <= 23; x++) {
                    for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(x, y, z + dz), Blocks.AIR);
                }
            }
        }
    }
}
