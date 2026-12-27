package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.ArcGrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * WP-12d, the rules the Arc Grenade's drawing and sounds go by (D456, D468, D469, D473, D479): the blink runs from two a second to
 * eight over the fuse; the ball turns a quarter turn a second carried and from half a turn to two thrown; the thrower's arc is worked
 * out by the server's own launch and lands where the real grenade lands, and stops at a wall; a landed grenade is drawn whenever its
 * ring may be seen; the three sounds exist. What is drawn and heard is untested here: the test server has no client.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class GrenadeLookGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ServerPlayer thrower(GameTestHelper h, double x, double z, float yaw) {
        ServerPlayer player = TestPlayers.mockServerPlayer(h);
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        player.moveTo(at.x, at.y, at.z, yaw, 0f);
        player.setYHeadRot(yaw);
        player.setOnGround(true);
        return player;
    }

    private static int risings(int from, int to) {
        int n = 0;
        for (int t = from; t < to; t++) if (ArcGrenadeEntity.blinkOn(t / 20.0) && !ArcGrenadeEntity.blinkOn((t - 1) / 20.0)) n++;
        return n;
    }

    @GameTest(template = EMPTY, batch = "grenade_look")
    public void the_blink_quickens_and_the_ball_turns_faster_over_the_fuse(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            h.assertTrue(ArcGrenadeEntity.blinkOn(0) && !ArcGrenadeEntity.blinkOn(-0.1), "lit the moment it leaves the hand");
            int first = risings(1, 21), last = risings(40, 60);
            h.assertTrue(first >= 1 && first <= 3, "about two blinks in the first second, got " + first);
            h.assertTrue(last >= 6 && last <= 9, "about seven in the last (two a second rising to eight, D469), got " + last);
            h.assertTrue(Math.abs(ArcGrenadeEntity.ballTurns(4, false) - 1) < 1e-9, "carried, a quarter turn a second (D473)");
            double early = ArcGrenadeEntity.ballTurns(0.1, true) / 0.1, late = (ArcGrenadeEntity.ballTurns(3, true) - ArcGrenadeEntity.ballTurns(2.9, true)) / 0.1;
            h.assertTrue(Math.abs(early - 0.5) < 0.05 && Math.abs(late - 2) < 0.05, "thrown, half a turn a second rising to two: " + early + " and " + late);
            h.assertTrue(ModSounds.GRENADE_ARM.isPresent() && ModSounds.GRENADE_BEEP.isPresent() && ModSounds.EMP_BURST.isPresent(), "the click, the beep and the burst are sound events (D479)");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_look", timeoutTicks = 200)
    public void the_throwers_arc_lands_where_the_grenade_lands(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            ServerPlayer player = thrower(h, 1.5, 1.5, -45f);
            double wind = GrenadeThrow.wind(14);
            Vec3 from = GrenadeThrow.launchPoint(player), v = GrenadeThrow.launchVelocity(player, wind);
            GrenadeThrow.Path path = GrenadeThrow.predict(h.getLevel(), from, v, 200, player);
            h.assertTrue(path.landing() != null, "the arc meets the floor");
            new ItemStack(ModItems.ARC_GRENADE.get()).releaseUsing(h.getLevel(), player, ArcGrenadeItem.USE_TICKS - 14);
            ArcGrenadeEntity g = h.getLevel().getEntitiesOfClass(ArcGrenadeEntity.class, player.getBoundingBox().inflate(3), e -> e.getOwner() == player).stream().findFirst().orElse(null);
            if (g == null) { h.fail("the throw put a grenade in the world"); return; }
            h.assertTrue(g.position().distanceTo(from) < 1e-6 && g.getDeltaMovement().distanceTo(v) < 1e-6, "the grenade leaves from the arc's start at the arc's speed: " + g.getDeltaMovement() + " and " + v);
            h.succeedWhen(() -> {
                h.assertTrue(g.firstLanding() != null, "the grenade lands");
                double off = g.firstLanding().distanceTo(path.landing());
                h.assertTrue(off < 0.05, "where the arc's ring is (D468): " + off + " blocks off, " + h.relativeVec(g.firstLanding()) + " and not " + h.relativeVec(path.landing()) + ", among " + BlockPos.betweenClosedStream(new AABB(g.position(), path.landing()).inflate(2))
                        .map(at -> h.getLevel().getBlockState(at)).filter(b -> !b.isAir()).map(b -> b.getBlock().getDescriptionId()).distinct().toList());
                h.assertTrue(g.landed() && g.getBoundingBoxForCulling().getXsize() > 2 * ArcGrenadeEntity.BURST, "landed, it is drawn whenever any of its four-block ring may be seen");
                g.discard();
                for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_look")
    public void the_arc_stops_at_a_wall_and_a_grenade_in_the_air_is_drawn_by_its_own_box(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            for (int x = 0; x < 24; x++) for (int y = 2; y < 9; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.STONE);
            ServerPlayer player = thrower(h, 12.5, 1.5, 0f);
            GrenadeThrow.Path path = GrenadeThrow.predict(h.getLevel(), GrenadeThrow.launchPoint(player), GrenadeThrow.launchVelocity(player, 1), 200, player);
            double wall = h.absoluteVec(new Vec3(0, 0, 6)).z;
            h.assertTrue(path.landing() != null && Math.abs(path.landing().z - wall) < 1e-6, "a full throw's arc ends on the wall's face, got " + path.landing());
            ArcGrenadeEntity g = new ArcGrenadeEntity(h.getLevel(), player);
            Vec3 at = h.absoluteVec(new Vec3(12.5, 2, 3.5));
            g.setPos(at.x, at.y, at.z);
            h.assertTrue(g.getBoundingBoxForCulling().getXsize() < 1, "in the air it is drawn by its own small box");
            g.discard();
            for (int x = 0; x < 24; x++) for (int y = 2; y < 9; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.AIR);
            h.succeed();
        });
    }
}
