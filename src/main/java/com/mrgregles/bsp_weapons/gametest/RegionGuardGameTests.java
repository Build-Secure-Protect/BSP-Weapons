package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.BlockDamage.Outcome;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * BSP-Region Guard's answers reaching a shot. Only a run that loads the optional BSP mods ({@code -PwithBsp}) has Region
 * Guard to ask: there this test draws a region of its own, asks about it and removes it. Without the mod it checks that
 * everything is allowed and passes. Every use of Region Guard's own classes stays in the nested class, which is never
 * loaded without the mod.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class RegionGuardGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, REGION = "bsp_weapons_test";

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        return p;
    }

    @GameTest(template = EMPTY, batch = "region_guard")
    public void a_region_that_says_no_stops_a_shot_hurting_a_player_or_breaking_a_block(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new BlockPos(2, 2, 2));
        BlockPos inside = h.absolutePos(new BlockPos(12, 2, 4)), outside = h.absolutePos(new BlockPos(4, 2, 4));
        if (!RegionGuard.installed()) {
            h.assertTrue(RegionGuard.pvpAllowed(level, outside, inside, p) && RegionGuard.blockBreakAllowed(level, inside, p), "without Region Guard everything is allowed");
            h.succeed();
            return;
        }
        Rg.remove(level, REGION); // one a failed earlier run left in the kept test world
        try {
            // before the region is drawn, both spots are open ground: the answers below are the region's, not a failed question's
            h.assertTrue(RegionGuard.pvpAllowed(level, outside, inside, p) && RegionGuard.blockBreakAllowed(level, inside, p) && !RegionGuard.failed(), "open ground allows both");
            String made = Rg.protect(level, REGION, h.absolutePos(new BlockPos(10, 1, 2)), h.absolutePos(new BlockPos(14, 6, 6)));
            h.assertTrue(made == null, "the region is drawn: " + made);
            // a protected region lets nobody but its owners and members break its blocks, with no flag set
            h.assertTrue(!RegionGuard.blockBreakAllowed(level, inside, p) && RegionGuard.blockBreakAllowed(level, outside, p), "a stranger may not break a block inside, and may outside");
            h.setBlock(new BlockPos(12, 2, 4), Blocks.OAK_PLANKS);
            h.setBlock(new BlockPos(4, 2, 4), Blocks.OAK_PLANKS);
            BlockDamage.forget(level, inside);
            BlockDamage.forget(level, outside);
            long now = level.getGameTime();
            h.assertTrue(BlockDamage.hit(level, inside, 100, p, now) == Outcome.NONE && level.getBlockState(inside).is(Blocks.OAK_PLANKS) && BlockDamage.taken(level, inside, now) == 0,
                    "a shot at planks inside does nothing and counts nothing");
            h.assertTrue(BlockDamage.hit(level, outside, 100, p, now) == Outcome.BROKEN, "the same shot at planks outside breaks them");
            // PvP is allowed in a region until its flag says no; then a shot is stopped where either of the two stands
            h.assertTrue(RegionGuard.pvpAllowed(level, outside, inside, p), "a protected region allows PvP until told otherwise");
            String flagged = Rg.flag(level, REGION, "pvp", "deny");
            h.assertTrue(flagged == null, "pvp is denied in the region: " + flagged);
            h.assertTrue(!RegionGuard.pvpAllowed(level, outside, inside, p), "a shooter outside may not hurt a player inside");
            h.assertTrue(!RegionGuard.pvpAllowed(level, inside, outside, p), "nor a shooter inside a player outside");
            h.assertTrue(!RegionGuard.pvpAllowed(level, inside, inside, p) && RegionGuard.pvpAllowed(level, outside, outside, p), "nor both inside; both outside may");
            h.assertTrue(!RegionGuard.failed(), "every question reached Region Guard's api");
        } finally {
            Rg.remove(level, REGION);
            level.setBlockAndUpdate(inside, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(outside, Blocks.AIR.defaultBlockState());
            BlockDamage.forget(level, inside);
            BlockDamage.forget(level, outside);
        }
        h.assertTrue(RegionGuard.blockBreakAllowed(level, inside, p) && RegionGuard.pvpAllowed(level, outside, inside, p), "with the region gone the ground is open again");
        h.succeed();
    }

    /** Region Guard's own classes, for a run that has them. */
    private static final class Rg {
        private static com.mrgregles.bsp_region_guard.api.RegionGuardApi api() {
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get();
        }

        /** Draws a protected region between two corners; null when done, else why not. */
        static String protect(ServerLevel level, String id, BlockPos a, BlockPos b) {
            var made = api().admin().create(level, com.mrgregles.bsp_region_guard.api.RegionAdmin.NewRegion.protectedRegion(id, com.mrgregles.bsp_region_guard.api.Cuboid.of(a, b), 10), "bsp_weapons test");
            return made.ok() ? null : made.message();
        }

        static String flag(ServerLevel level, String id, String flag, String value) {
            var view = api().regions().view(level, id);
            if (view == null) return "no such region";
            var set = api().admin().setFlag(level, id, view.version(), "bsp_weapons test", flag, value, null);
            return set.ok() ? null : set.message();
        }

        static void remove(ServerLevel level, String id) {
            var view = api().regions().view(level, id);
            if (view != null) api().admin().remove(level, id, view.version(), "bsp_weapons test");
        }
    }
}
