package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock;
import com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.TotemWatch;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHits;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** WP-21f, what the Siege turret's audit found: what its item fits in, whose place at a totem it takes, and what asking its blocks costs. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SiegeAuditGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "siege_audit";

    @GameTest(template = EMPTY, batch = BATCH)
    public void it_fits_in_no_shulker_box_and_a_small_turret_does(GameTestHelper h) {
        ItemStack siege = SiegeShellGameTests.turret("dreadnought_chassis", "siege_barrel"), small = TurretAiGameTests.turret("light_turret_chassis", "turret_laser_barrel");
        BlockPos at = new BlockPos(5, 2, 5);
        h.setBlock(at, Blocks.SHULKER_BOX);
        ShulkerBoxBlockEntity box = (ShulkerBoxBlockEntity) h.getBlockEntity(at);
        h.assertTrue(!box.canPlaceItemThroughFace(0, siege, Direction.UP) && !siege.getItem().canFitInsideContainerItems(), "a Siege turret goes in no shulker box");
        h.assertTrue(box.canPlaceItemThroughFace(0, small, Direction.UP), "another turret does");
        h.setBlock(at, Blocks.AIR);
        h.succeed();
    }

    /** One beside a totem shoots nobody there by itself, being too close: the place is another turret's. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void one_too_close_to_a_totem_to_shoot_its_thief_takes_no_place_there(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 2.5, 2, 12);
            BlockPos at = new BlockPos(13, 2, 9), near = new BlockPos(9, 2, 9), far = new BlockPos(3, 2, 4);
            SiegeTurretBlockEntity siege = SiegeMindGameTests.stands(h, p, near, "dreadnought_chassis", "siege_barrel");
            TurretAiGameTests.ai(h, near.below(), p);
            TurretBaseBlockEntity small = TurretAiGameTests.base(h, far, TurretAiGameTests.turret("light_turret_chassis", "turret_laser_barrel", "turret_drive"), p);
            TurretAiGameTests.ai(h, far.below(), p);
            WeaponsConfig.TURRETS_PER_TOTEM.set(1);
            var totem = TurretAiGameTests.totem(h, at, p);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                h.assertTrue(siege.mind().ready() && small.mind().ready(), "both could shoot");
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(List.of(small.getBlockPos())), "the one place is the one's that can: " + TotemWatch.three(h.getLevel(), totem));
                h.assertTrue(!siege.mind().covers(9, 6) && siege.mind().covers(11, 6), "a Siege turret covers a spot of which some lies sixteen blocks off");
                h.assertTrue(siege.mind().covers(69, 6) && !siege.mind().covers(71, 6), "and none of which lies further than it sees, however far it shoots");
                h.assertTrue(small.mind().covers(0, 6), "any other one covers what is beside it");
                h.setBlock(at, Blocks.AIR);
                SiegeMindGameTests.end(h, p);
            }).thenSucceed();
        });
    }

    /** A pipe asks a block for what it holds every tick: that must not keep the chunk next to it loaded, where the machine's main space is. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void asking_a_space_of_a_big_machine_loads_no_other_chunk(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos here = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        int n = 0;
        for (Block block : List.of(ModBlocks.SIEGE_TURRET.get(), ModBlocks.TURRET_HUB_PART.get(), ModBlocks.SMALL_HIDDEN_BASE.get(), ModBlocks.LARGE_HIDDEN_BASE.get())) {
            for (int corner = 0; corner < 2; corner++) {
                ChunkPos chunk = new ChunkPos(here.x + 300 + 8 * n++, here.z + 300);
                BlockPos at = corner == 0 ? new BlockPos(chunk.getMinBlockX(), 100, chunk.getMinBlockZ()) : new BlockPos(chunk.getMaxBlockX(), 100, chunk.getMaxBlockZ());
                int asked = 0;
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    level.removeBlockEntity(at);
                    level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    BlockEntity be = level.getBlockEntity(at);
                    if (be == null) continue;
                    asked++;
                    for (Direction side : Direction.values()) be.getCapability(ForgeCapabilities.ENERGY, side);
                    be.getCapability(ForgeCapabilities.ITEM_HANDLER, null);
                    for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                        h.assertTrue(x == 0 && z == 0 || !level.hasChunk(chunk.x + x, chunk.z + z), "asked as " + state + " it has loaded the chunk beside it");
                }
                h.assertTrue(asked > 1, "it was asked: " + block);
            }
        }
        h.succeed();
    }

    /** An alarm joined to one by cable watches it as it watches any other turret. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_hit_on_one_sets_off_an_alarm_joined_to_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 2.5, 2, 12);
            SiegeTurretBlockEntity siege = SiegeMindGameTests.stands(h, p, new BlockPos(4, 2, 5), "dreadnought_chassis", "siege_barrel");
            BlockPos at = new BlockPos(9, 2, 5);
            h.setBlock(at, ModBlocks.ALARM_BEACON.get().defaultBlockState().setValue(AlarmBlock.FACING, Direction.UP));
            AlarmBlockEntity alarm = (AlarmBlockEntity) h.getBlockEntity(at);
            alarm.own(p);
            alarm.energy().set(10000);
            for (int x = 6; x <= 8; x++) TurretHubGameTests.cable(h, new BlockPos(x, 2, 5));
            h.startSequence().thenIdle(50).thenExecute(() -> {
                h.assertTrue(alarm.getBlockState().getValue(AlarmBlock.LIGHT) == AlarmBlock.Light.WATCH, "it watches: " + alarm.getBlockState());
                TurretHits.shot(h.getLevel(), siege.getBlockPos(), 0.001, Vec3.atCenterOf(siege.getBlockPos()), new Vec3(0, -1, 0), null);
            }).thenIdle(8).thenExecute(() -> {
                h.assertTrue(alarm.getBlockState().getValue(AlarmBlock.LIGHT) == AlarmBlock.Light.SOUND, "and the hit sets it off: " + alarm.getBlockState());
                SiegeMindGameTests.end(h, p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_page_shows_one_this_server_can_build(GameTestHelper h) {
        ItemStack plain = ModItems.SIEGE_TURRET.get().plain();
        h.assertTrue(TurretItem.specOf(plain) != null && TurretValidation.isValid(TurretItem.specOf(plain)), "a whole build: " + plain.getTag());
        h.succeed();
    }
}
