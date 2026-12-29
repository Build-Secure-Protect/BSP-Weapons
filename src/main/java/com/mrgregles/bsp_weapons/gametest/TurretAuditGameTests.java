package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlock;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * WP-18l, what the turrets' audit found: water and lava wash no part of a turret away, a machine that breaks blocks without asking
 * anyone finds a guarded one as hard as bedrock while its owner still mines it, nothing moves half a turret, and a gun's wait for
 * its next shot runs out while it has nobody to shoot.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretAuditGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_audit";
    private static final BlockPos AT = new BlockPos(6, 2, 6), BARE = new BlockPos(12, 2, 6), AI = new BlockPos(6, 2, 12), CABLE = new BlockPos(12, 2, 12);

    private static void floor(GameTestHelper h) {
        for (int x = 1; x < 20; x++) for (int z = 1; z < 20; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static void clear(GameTestHelper h) {
        for (int y = 6; y >= 1; y--) for (int x = 1; x < 20; x++) for (int z = 1; z < 20; z++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void neither_water_nor_lava_washes_any_of_it_away(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            floor(h);
            ServerLevel level = h.getLevel();
            ServerPlayer owner = TurretAiGameTests.player(h, 8.5, 2, 9.5);
            TurretBaseBlockEntity base = TurretAiGameTests.base(h, AT, TurretAiGameTests.mantis(), owner);
            h.setBlock(BARE, TurretBaseBlock.standing(TurretMount.of(Direction.UP, 0)));
            h.setBlock(AI, ModBlocks.TURRET_AI.get());
            h.setBlock(CABLE, ModBlocks.TURRET_CABLE.get());
            List<BlockPos> all = List.of(AT, AT.above(), BARE, AI, CABLE);
            List<Block> were = all.stream().map(p -> h.getBlockState(p).getBlock()).toList();
            for (BlockPos p : all) for (var bucket : List.of(Items.WATER_BUCKET, Items.LAVA_BUCKET)) {
                ((BucketItem) bucket).emptyContents(null, level, h.absolutePos(p), null);
                h.assertTrue(h.getBlockState(p).is(were.get(all.indexOf(p))), "a bucket emptied into " + were.get(all.indexOf(p)) + " leaves it standing, got " + h.getBlockState(p));
            }
            // and what flows against them from every side
            for (BlockPos p : all) h.setBlock(p.north(), p.equals(BARE) ? Blocks.LAVA : Blocks.WATER);
            h.runAfterDelay(80, () -> {
                for (int i = 0; i < all.size(); i++) h.assertTrue(h.getBlockState(all.get(i)).is(were.get(i)), were.get(i) + " still stands in the flood, got " + h.getBlockState(all.get(i)));
                h.assertTrue(!base.turret().isEmpty(), "with its turret");
                clear(h);
                TurretAiGameTests.gone(owner);
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_machine_finds_a_guarded_turret_as_hard_as_bedrock_and_its_owner_mines_it(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            floor(h);
            ServerLevel level = h.getLevel();
            ServerPlayer owner = TurretAiGameTests.player(h, 8.5, 2, 9.5);
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            BlockPos ai = AT.below();
            TurretAiGameTests.ai(h, ai, owner);
            TurretBaseBlockEntity base = TurretAiGameTests.base(h, AT, TurretAiGameTests.mantis(), owner);
            h.runAfterDelay(5, () -> {
                for (BlockPos p : List.of(AT, AT.above(), ai)) {
                    BlockPos at = h.absolutePos(p);
                    BlockState s = level.getBlockState(at);
                    h.assertTrue(s.getDestroySpeed(level, at) == -1, "a machine that asks how hard " + s.getBlock() + " is leaves it be, got " + s.getDestroySpeed(level, at));
                    BlockState iron = Blocks.IRON_BLOCK.defaultBlockState();
                    double want = owner.getDigSpeed(s, at) / 3.5 / 30;
                    h.assertTrue(Math.abs(s.getDestroyProgress(owner, level, at) - want) < 1e-6 && iron.getDestroySpeed(level, at) == 5, "its owner mines it as fast as any machine: " + s.getDestroyProgress(owner, level, at) + " of " + want);
                }
                var brain = (com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity) level.getBlockEntity(h.absolutePos(ai));
                h.assertTrue(brain.doing() == com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity.WATCHING, "its AI block watches: " + brain.doing());
                com.mrgregles.bsp_weapons.item.TurretItem.setHurt(base.turret(), 1);
                h.assertTrue(brain.doing() == com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity.WRECKED, "over a wreck it says so, and watches for nobody: " + brain.doing());
                for (BlockPos p : List.of(AT, AT.above(), ai)) {
                    BlockPos at = h.absolutePos(p);
                    h.assertTrue(level.getBlockState(at).getDestroySpeed(level, at) == 3.5f, "under a wreck nothing is guarded: " + level.getBlockState(at).getBlock());
                }
                clear(h);
                TurretAiGameTests.gone(owner);
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void nothing_moves_a_part_of_a_turret_or_its_assembler(GameTestHelper h) {
        TagKey<Block> fixed = TagKey.create(Registries.BLOCK, new ResourceLocation("forge", "relocation_not_supported"));
        for (Block b : List.of(ModBlocks.TURRET_BASE.get(), ModBlocks.TURRET_BODY.get(), ModBlocks.TURRET_AI.get(), ModBlocks.TURRET_ASSEMBLER.get(), ModBlocks.TURRET_ASSEMBLER_PART.get(), ModBlocks.COMPONENT_FACTORY.get(), ModBlocks.COMPONENT_FACTORY_PART.get()))
            h.assertTrue(b.defaultBlockState().is(fixed), b + " is told to every mover of blocks as one that stays");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_guns_wait_runs_out_while_it_has_nobody_to_shoot(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            floor(h);
            ServerPlayer owner = TurretAiGameTests.player(h, 8.5, 2, 9.5);
            TurretBaseBlockEntity base = TurretAiGameTests.base(h, AT, TurretAiGameTests.mantis(), owner);
            java.lang.reflect.Field wait;
            try {
                wait = base.gun().getClass().getDeclaredField("wait");
                wait.setAccessible(true);
                wait.setDouble(base.gun(), 30); // as after a Siege Bore's shot that felled the last one there was
                h.assertTrue(base.run(TurretBaseBlockEntity.OP_LIFT, owner) == null && base.set(TurretAiGameTests.mantis(), owner) == null, "a turret lifted off and set again");
                h.assertTrue(wait.getDouble(base.gun()) == 30, "waits no less for it: " + wait.getDouble(base.gun()));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            h.runAfterDelay(40, () -> {
                try {
                    h.assertTrue(wait.getDouble(base.gun()) <= 0, "ready at once for the next: " + wait.getDouble(base.gun()));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
                clear(h);
                TurretAiGameTests.gone(owner);
                h.succeed();
            });
        });
    }
}
