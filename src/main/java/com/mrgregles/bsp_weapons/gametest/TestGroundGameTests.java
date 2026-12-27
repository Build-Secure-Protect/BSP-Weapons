package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The tests' own ground: the world's gravel and water stay out of it ({@link TestGround#shelter}). */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TestGroundGameTests {
    @GameTest(template = SetupGameTests.EMPTY, batch = "test_ground", timeoutTicks = 200)
    public void gravel_over_a_tests_area_and_water_beside_it_stay_out(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE); // what comes in lies on it
            BlockPos over = new BlockPos(12, 11, 12), beside = new BlockPos(-1, 3, 12);
            h.setBlock(over, Blocks.STONE); // holds the gravel up until the ground is sheltered again, as the world's does
            for (int y = 12; y < 15; y++) h.setBlock(new BlockPos(12, y, 12), Blocks.GRAVEL);
            h.setBlock(beside, Blocks.WATER);
            h.setBlock(new BlockPos(5, 2, 5), Blocks.GRAVEL); // came in before
            h.setBlock(over, Blocks.AIR);
            // half way through the roof's layer as the barriers go in
            BlockPos through = h.absolutePos(new BlockPos(8, 11, 8));
            h.getLevel().removeBlock(through, false); // the barrier of the shelter there was
            var falling = net.minecraft.world.entity.item.FallingBlockEntity.fall(h.getLevel(), through, Blocks.GRAVEL.defaultBlockState());
            falling.setPos(falling.getX(), falling.getY() + 0.3, falling.getZ());
            TestGround.shelter(h);
            h.startSequence().thenIdle(40).thenExecute(() -> {
                for (int x = 0; x < 24; x++) for (int y = 2; y < 11; y++) for (int z = 0; z < 24; z++) {
                    BlockPos at = new BlockPos(x, y, z);
                    h.assertTrue(h.getBlockState(at).isAir(), "the area is empty, but there is " + h.getBlockState(at) + " at " + at.toShortString());
                }
                for (int y = 12; y < 15; y++) h.setBlock(new BlockPos(12, y, 12), Blocks.AIR);
                for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
            }).thenSucceed();
        });
    }
}
