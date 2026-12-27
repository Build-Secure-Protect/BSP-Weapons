package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.ArcGrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * WP-12b, the throw (D452, D453, D455, D457): the wind-up runs from a tap to a full second; on a level throw over flat ground a tap
 * lands about six blocks off and a full wind-up about twenty, both through the item's own release; a throw takes one grenade (none
 * in creative) and starts a twenty-second wait in which nothing more is thrown; the wait outlasts leaving and dying; the grenade is
 * gone when its three-second fuse ends; one that meets a living thing drops at its feet.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class GrenadeThrowGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** A stone floor over the test's whole space at y = 1, so a throw lands on the top of it at y = 2. */
    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static void clearFloor(GameTestHelper h) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
    }

    /** A test's player standing on the floor at this spot, looking level along the space's diagonal (towards +x and +z). */
    private static ServerPlayer thrower(GameTestHelper h, double x, double z) {
        ServerPlayer player = TestPlayers.mockServerPlayer(h);
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        player.moveTo(at.x, at.y, at.z, -45f, 0f);
        player.setYHeadRot(-45f);
        player.setOnGround(true);
        return player;
    }

    /** Lets go after this many ticks held, through the item's own release. */
    private static void letGo(ServerPlayer player, ItemStack stack, int held) {
        stack.releaseUsing(player.level(), player, ArcGrenadeItem.USE_TICKS - held);
    }

    private static List<ArcGrenadeEntity> grenadesOf(GameTestHelper h, ServerPlayer player) {
        AABB box = new AABB(h.absolutePos(new BlockPos(-2, 0, -2)), h.absolutePos(new BlockPos(26, 12, 26)));
        return h.getLevel().getEntitiesOfClass(ArcGrenadeEntity.class, box, g -> g.getOwner() == player);
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    @GameTest(template = EMPTY, batch = "grenade_throw")
    public void the_wind_up_runs_from_a_tap_to_a_full_second(GameTestHelper h) {
        TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
        h.assertTrue(GrenadeThrow.wind(0) == 0 && GrenadeThrow.wind(GrenadeThrow.TAP_TICKS) == 0, "a tap is no wind-up");
        h.assertTrue(GrenadeThrow.wind(GrenadeThrow.FULL_TICKS) == 1 && GrenadeThrow.wind(600) == 1, "a second is a full wind-up, and holding on adds nothing (D455: no cooking)");
        double last = -1;
        for (int t = 0; t <= GrenadeThrow.FULL_TICKS; t++) { double w = GrenadeThrow.wind(t); h.assertTrue(w >= last, "the wind-up never falls back, at tick " + t); last = w; }
        h.assertTrue(Math.abs(GrenadeThrow.speed(0) - GrenadeThrow.TAP_SPEED) < 1e-9 && Math.abs(GrenadeThrow.speed(1) - GrenadeThrow.FULL_SPEED) < 1e-9, "a tap leaves at the tap's speed, a full wind-up at the full speed");
        ItemStack stack = new ItemStack(ModItems.ARC_GRENADE.get());
        h.assertTrue(stack.getUseAnimation() == UseAnim.SPEAR && stack.getUseDuration() == ArcGrenadeItem.USE_TICKS, "it is wound up with the arm drawn back over the shoulder (D467)");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "grenade_throw", timeoutTicks = 200)
    public void a_tap_lobs_it_about_six_blocks_and_a_full_second_about_twenty(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            ServerPlayer tapper = thrower(h, 1.5, 1.5), winder = thrower(h, 2.5, 1.5);
            ItemStack taps = new ItemStack(ModItems.ARC_GRENADE.get(), 4), winds = new ItemStack(ModItems.ARC_GRENADE.get(), 4);
            Vec3 tapFrom = tapper.position(), windFrom = winder.position();
            letGo(tapper, taps, 1);
            letGo(winder, winds, 25);
            ArcGrenadeEntity tap = grenadesOf(h, tapper).stream().findFirst().orElse(null), full = grenadesOf(h, winder).stream().findFirst().orElse(null);
            if (tap == null || full == null) { h.fail("each throw put a grenade in the world"); return; }
            h.succeedWhen(() -> {
                h.assertTrue(tap.firstLanding() != null && full.firstLanding() != null, "both grenades land");
                double near = flat(tap.firstLanding(), tapFrom), far = flat(full.firstLanding(), windFrom);
                h.assertTrue(near > 5 && near < 7, "a tap first lands about six blocks off, got " + near);
                h.assertTrue(far > 18.5 && far < 21.5, "a full wind-up about twenty, got " + far);
                h.assertTrue(Math.abs(tap.firstLanding().y - h.absoluteVec(new Vec3(0, 2, 0)).y) < 0.05 && Math.abs(full.firstLanding().y - h.absoluteVec(new Vec3(0, 2, 0)).y) < 0.05, "both land on the floor's top");
                tap.discard();
                full.discard();
                clearFloor(h);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_throw")
    public void a_throw_takes_one_and_nothing_more_is_thrown_for_twenty_seconds(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            ServerPlayer player = thrower(h, 3.5, 3.5);
            ItemStack stack = new ItemStack(ModItems.ARC_GRENADE.get(), 4);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            h.assertTrue(!GrenadeThrow.waiting(player, ModItems.ARC_GRENADE.get()) && stack.use(h.getLevel(), player, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME && player.isUsingItem(), "before a throw the use button winds it up");
            player.stopUsingItem();
            letGo(player, stack, 10);
            h.assertTrue(stack.getCount() == 3 && grenadesOf(h, player).size() == 1, "a throw takes one grenade from the stack and puts one in the world");
            int left = GrenadeThrow.waitLeft(player, ModItems.ARC_GRENADE.get());
            h.assertTrue(left == GrenadeThrow.WAIT_TICKS && player.getCooldowns().isOnCooldown(ModItems.ARC_GRENADE.get()), "the twenty-second wait starts, shown as the item's cooldown (D457, D471), got " + left);
            h.assertTrue(stack.use(h.getLevel(), player, InteractionHand.MAIN_HAND).getResult() == InteractionResult.FAIL && !player.isUsingItem(), "while it lasts the grenade cannot be wound up");
            letGo(player, stack, 20);
            h.assertTrue(stack.getCount() == 3 && grenadesOf(h, player).size() == 1, "and a release that slips through throws nothing");
            // the wait ends: the next throw goes, and starts a new wait
            player.getPersistentData().putLong(ModItems.ARC_GRENADE.get().readyAt(), h.getLevel().getGameTime());
            player.getCooldowns().removeCooldown(ModItems.ARC_GRENADE.get());
            letGo(player, stack, 20);
            h.assertTrue(stack.getCount() == 2 && grenadesOf(h, player).size() == 2 && GrenadeThrow.waitLeft(player, ModItems.ARC_GRENADE.get()) == GrenadeThrow.WAIT_TICKS, "after the wait the next throw goes and the wait starts again");
            // creative: nothing taken, the wait all the same
            ServerPlayer builder = thrower(h, 5.5, 3.5);
            TestPlayers.setMode(builder, GameType.CREATIVE);
            ItemStack free = new ItemStack(ModItems.ARC_GRENADE.get(), 1);
            letGo(builder, free, 10);
            h.assertTrue(free.getCount() == 1 && grenadesOf(h, builder).size() == 1 && GrenadeThrow.waiting(builder, ModItems.ARC_GRENADE.get()), "in creative the grenade is not used up, and the wait still starts");
            h.assertTrue(GrenadeThrow.release(builder, new ItemStack(Items.SNOWBALL), 10) == null, "nothing but a grenade is thrown this way");
            grenadesOf(h, player).forEach(ArcGrenadeEntity::discard);
            grenadesOf(h, builder).forEach(ArcGrenadeEntity::discard);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_throw")
    public void the_wait_outlasts_leaving_and_dying_and_a_stale_one_is_none(GameTestHelper h) {
        TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
        ServerPlayer player = thrower(h, 3.5, 3.5);
        long now = h.getLevel().getGameTime();
        player.getPersistentData().putLong(ModItems.ARC_GRENADE.get().readyAt(), now + 300);
        GrenadeThrow.onLogin(new PlayerEvent.PlayerLoggedInEvent(player));
        h.assertTrue(GrenadeThrow.waitLeft(player, ModItems.ARC_GRENADE.get()) == 300 && player.getCooldowns().isOnCooldown(ModItems.ARC_GRENADE.get()), "a player who left while waiting comes back still waiting, the hotbar showing it");
        ServerPlayer reborn = thrower(h, 4.5, 3.5);
        GrenadeThrow.onClone(new PlayerEvent.Clone(reborn, player, true));
        h.assertTrue(GrenadeThrow.waitLeft(reborn, ModItems.ARC_GRENADE.get()) == 300 && reborn.getCooldowns().isOnCooldown(ModItems.ARC_GRENADE.get()), "dying does not end the wait");
        ServerPlayer stale = thrower(h, 5.5, 3.5);
        stale.getPersistentData().putLong(ModItems.ARC_GRENADE.get().readyAt(), now + GrenadeThrow.WAIT_TICKS * 10L);
        GrenadeThrow.onLogin(new PlayerEvent.PlayerLoggedInEvent(stale));
        h.assertTrue(!GrenadeThrow.waiting(stale, ModItems.ARC_GRENADE.get()) && !stale.getPersistentData().contains(ModItems.ARC_GRENADE.get().readyAt()), "a saved time further off than one wait (another server's clock) is no wait and is cleared");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "grenade_throw", timeoutTicks = 200)
    public void the_grenade_is_gone_when_its_fuse_ends_and_one_that_meets_a_creature_drops_at_its_feet(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h); // the test world is kept between runs: a mob an earlier, failed run left here would stand in the way
            floor(h);
            ServerPlayer player = thrower(h, 1.5, 1.5);
            Pig pig = h.spawn(EntityType.PIG, new BlockPos(4, 2, 4));
            pig.setNoAi(true);
            ItemStack stack = new ItemStack(ModItems.ARC_GRENADE.get(), 2);
            ArcGrenadeEntity[] thrown = new ArcGrenadeEntity[1];
            long[] thrownAt = new long[1];
            Vec3[] pigAt = new Vec3[1];
            h.startSequence()
                    // a mob is found by a search only once it has ticked
                    .thenWaitUntil(() -> h.assertTrue(pig.tickCount >= 2, "the pig is ticking"))
                    .thenExecute(() -> {
                        pigAt[0] = pig.position();
                        // looking 35 degrees down, a full throw leaves about 15 degrees down, fast, at the pig four blocks along the diagonal
                        player.moveTo(player.getX(), player.getY(), player.getZ(), -45f, 35f);
                        letGo(player, stack, 20);
                        thrown[0] = grenadesOf(h, player).stream().findFirst().orElse(null);
                        h.assertTrue(thrown[0] != null, "the throw put a grenade in the world");
                        thrownAt[0] = h.getLevel().getGameTime();
                    })
                    .thenWaitUntil(() -> h.assertTrue(thrown[0].resting(), "the grenade comes to rest"))
                    .thenExecute(() -> {
                        ArcGrenadeEntity grenade = thrown[0];
                        double fromPig = flat(grenade.position(), pigAt[0]);
                        h.assertTrue(fromPig < 1.2 && fromPig > 0.5, "it lies at the pig's feet, on the side it came from: " + fromPig + " blocks from where the pig stood; grenade at " + h.relativeVec(grenade.position()) + ", pig at " + h.relativeVec(pig.position()));
                        h.assertTrue(pig.getHealth() == pig.getMaxHealth(), "the grenade does not hurt what it meets");
                        h.assertTrue(!grenade.isRemoved() && h.getLevel().getGameTime() - thrownAt[0] < ArcGrenadeEntity.FUSE_TICKS, "it is still there before its fuse ends");
                    })
                    .thenWaitUntil(() -> h.assertTrue(thrown[0].isRemoved(), "it is gone when the fuse ends"))
                    .thenExecute(() -> {
                        long lived = h.getLevel().getGameTime() - thrownAt[0];
                        h.assertTrue(lived >= ArcGrenadeEntity.FUSE_TICKS - 1 && lived <= ArcGrenadeEntity.FUSE_TICKS + 2, "three seconds from the release (D455), got " + lived + " ticks");
                        pig.discard();
                        clearFloor(h);
                    })
                    .thenSucceed();
        });
    }
}
