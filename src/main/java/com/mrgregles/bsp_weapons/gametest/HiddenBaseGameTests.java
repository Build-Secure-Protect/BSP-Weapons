package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.network.HiddenSideAskPacket;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** WP-20a, the hidden turret bases (D862 to D864, D869, D876): placed whole, taken down whole, disguised, and named as their disguise to all but their own side. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class HiddenBaseGameTests {
    static final String EMPTY = SetupGameTests.EMPTY, BATCH = "hidden_base";

    // ---- what the tests are made of

    static HiddenBaseBlock small() {
        return ModBlocks.SMALL_HIDDEN_BASE.get();
    }

    static HiddenBaseBlock large() {
        return ModBlocks.LARGE_HIDDEN_BASE.get();
    }

    static List<HiddenBaseBlock> both() {
        return List.of(small(), large());
    }

    static HiddenBaseBlock siege() {
        return ModBlocks.SIEGE_HIDDEN_BASE.get();
    }

    static List<HiddenBaseBlock> all() {
        return List.of(small(), large(), siege());
    }

    /** How many blocks of it show on this side of one in a floor. */
    static int showing(HiddenBaseBlock block, Direction side) {
        return block.size() * (side.getAxis().isVertical() ? block.size() : block.deep());
    }

    static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        Vec3 at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1)));
        p.setPos(at.x, at.y, at.z);
        return p;
    }

    /** A click as a player makes it, by the server's own way through the block's use, the item's and Forge's events. {@code in} is where on the block. */
    static void click(GameTestHelper h, ServerPlayer p, BlockPos abs, Direction face, Vec3 in, ItemStack held, boolean sneak) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        p.setShiftKeyDown(sneak);
        p.gameMode.useItemOn(p, h.getLevel(), held, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atLowerCornerOf(abs).add(in), face, abs, false));
        p.setShiftKeyDown(false);
    }

    static Vec3 middle(Direction face) {
        return new Vec3(0.5 + face.getStepX() * 0.5, 0.5 + face.getStepY() * 0.5, 0.5 + face.getStepZ() * 0.5);
    }

    static void click(GameTestHelper h, ServerPlayer p, BlockPos abs, Direction face, ItemStack held, boolean sneak) {
        click(h, p, abs, face, middle(face), held, sneak);
    }

    /** A base of this owner's on the floor, its main space here. */
    static BlockPos stand(GameTestHelper h, HiddenBaseBlock block, BlockPos at, ServerPlayer owner) {
        BlockPos abs = h.absolutePos(at);
        BlockState state = block.defaultBlockState();
        h.getLevel().setBlock(abs, state, 3);
        block.setPlacedBy(h.getLevel(), abs, state, owner, ItemStack.EMPTY);
        return abs;
    }

    static boolean whole(Level level, HiddenBaseBlock block, BlockPos main, Direction facing) {
        for (int i = 0; i < block.cells(); i++) {
            BlockState s = level.getBlockState(block.cell(main, facing, i));
            if (!s.is(block) || s.getValue(block.part()) != i || s.getValue(HiddenBaseBlock.FACING) != facing || !(level.getBlockEntity(block.cell(main, facing, i)) instanceof Disguised)) return false;
        }
        return HiddenBaseBlock.of(level, block.cell(main, facing, block.cells() - 1)) != null;
    }

    static int left(Level level, BlockPos round) {
        int n = 0;
        for (BlockPos at : BlockPos.betweenClosed(round.offset(-4, -4, -4), round.offset(6, 6, 6))) if (level.getBlockState(at).getBlock() instanceof HiddenBaseBlock) n++;
        return n;
    }

    static int dropped(Level level, BlockPos round, Item what) {
        List<ItemEntity> all = level.getEntitiesOfClass(ItemEntity.class, new AABB(round).inflate(9));
        int n = all.stream().filter(e -> e.getItem().is(what)).mapToInt(e -> e.getItem().getCount()).sum();
        all.forEach(ItemEntity::discard);
        return n;
    }

    /** An empty plot with a stone floor under it. */
    static void clear(GameTestHelper h) {
        for (BlockPos at : BlockPos.betweenClosed(new BlockPos(1, 1, 1), new BlockPos(19, 8, 12))) h.setBlock(at, at.getY() == 1 ? Blocks.STONE : Blocks.AIR);
        dropped(h.getLevel(), h.absolutePos(new BlockPos(9, 4, 6)), Items.AIR);
    }

    static BlockState face(Level level, BlockPos at, Direction side) {
        return level.getBlockEntity(at) instanceof Disguised it ? it.disguise().face(side) : null;
    }

    static void fill(GameTestHelper h, BlockPos a, BlockPos b, Block with) {
        for (BlockPos at : BlockPos.betweenClosed(a, b)) h.setBlock(at, with);
    }

    // ---- placing

    @GameTest(template = EMPTY, batch = BATCH)
    public void one_item_places_the_whole_base_on_a_floor_a_wall_or_a_ceiling(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos on = h.absolutePos(new BlockPos(9, 5, 6));
        for (HiddenBaseBlock block : all()) for (Direction facing : Direction.values()) {
            if (!block.lies(facing)) continue;
            level.setBlockAndUpdate(on, Blocks.STONE.defaultBlockState());
            ItemStack held = new ItemStack(block, 2);
            click(h, p, on, facing, held, false);
            BlockState s = level.getBlockState(on.relative(facing));
            h.assertTrue(s.is(block) && s.getValue(HiddenBaseBlock.FACING) == facing && s.getValue(block.part()) < block.size() * block.size(), block + " stands on the " + facing + " face, that face's space in its lowest layer");
            BlockPos main = block.main(on.relative(facing), s);
            h.assertTrue(whole(level, block, main, facing) && left(level, on) == block.cells(), block + " on " + facing + ": every space is there, once");
            if (block == large()) h.assertTrue(s.getValue(block.part()) == 4, "clicked in the middle, the large one lies about the middle");
            if (block == siege()) h.assertTrue(s.getValue(block.part()) == 12 && block.cells() == 75, "and so does the largest, of 75 spaces");
            HiddenBaseBlockEntity be = HiddenBaseBlock.of(level, on.relative(facing));
            h.assertTrue(p.getUUID().equals(be.owner()) && be.mount().facing() == facing, "it knows who placed it and how it lies");
            h.assertTrue(held.getCount() == 1, "one item was used");
            level.removeBlock(main, false);
            h.assertTrue(left(level, on) == 0, "its main space gone, all of it is");
        }
        // the line between its doors runs the way its turret will point at rest
        for (float yaw : new float[]{0, 90}) {
            p.setYRot(yaw);
            click(h, p, on, Direction.UP, new ItemStack(small()), false);
            HiddenBaseBlockEntity be = HiddenBaseBlock.of(level, on.above());
            h.assertTrue(level.getBlockState(on.above()).getValue(HiddenBaseBlock.ACROSS) == (be.mount().front().getAxis() == Direction.Axis.X), "the doors part to the sides of the turret");
            h.assertTrue(be.mount().front() == p.getDirection(), "whose front points away from whoever placed it");
            level.removeBlock(be.getBlockPos(), false);
        }
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void in_a_hole_of_its_own_size_it_fits_wherever_the_floor_is_clicked(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        for (HiddenBaseBlock block : all()) {
            int n = block.size(), d = block.deep();
            BlockPos lo = new BlockPos(6, 2, 4);
            fill(h, lo.offset(-1, 0, -1), lo.offset(n, d - 1, n), Blocks.STONE);
            fill(h, lo, lo.offset(n - 1, d - 1, n - 1), Blocks.AIR);
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) for (double in : new double[]{0.05, 0.95}) {
                click(h, p, h.absolutePos(lo.offset(x, -1, z)), Direction.UP, new Vec3(in, 1, 1 - in), new ItemStack(block), false);
                h.assertTrue(whole(level, block, h.absolutePos(lo), Direction.UP), block + ": clicked at " + x + ", " + z + " it fills the hole");
                level.removeBlock(h.absolutePos(lo), false);
            }
            // what gives way to any block gives way to it
            h.setBlock(lo, Blocks.GRASS);
            click(h, p, h.absolutePos(lo.offset(n - 1, -1, n - 1)), Direction.UP, new ItemStack(block), false);
            h.assertTrue(whole(level, block, h.absolutePos(lo), Direction.UP), "grass in the hole is no hindrance");
            level.removeBlock(h.absolutePos(lo), false);
            // one block in any corner, or anyone inside, and it does not go in
            for (BlockPos in : new BlockPos[]{lo.offset(n - 1, d - 1, n - 1), lo.offset(0, d - 1, 0), lo.offset(n - 1, 0, 0)}) {
                h.setBlock(in, Blocks.GLASS);
                ItemStack held = new ItemStack(block);
                click(h, p, h.absolutePos(lo.offset(0, -1, n - 1)), Direction.UP, held, false);
                h.assertTrue(left(level, h.absolutePos(lo)) == 0 && held.getCount() == 1, block + ": a block at " + in + " keeps it out, and nothing is used up");
                h.setBlock(in, Blocks.AIR);
            }
            var pig = h.spawnWithNoFreeWill(EntityType.PIG, lo.offset(n - 1, d - 1, n - 1));
            click(h, p, h.absolutePos(lo.offset(0, -1, 0)), Direction.UP, new ItemStack(block), false);
            h.assertTrue(left(level, h.absolutePos(lo)) == 0, block + ": nor does it close over a pig");
            pig.discard();
            clear(h);
        }
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_block_is_left_between_any_two_bases(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos at = new BlockPos(8, 2, 6);
        for (HiddenBaseBlock block : all()) {
            BlockPos main = stand(h, block, at, p);
            int n = block.size();
            for (Item other : List.of(ModItems.SMALL_HIDDEN_BASE.get(), ModItems.LARGE_HIDDEN_BASE.get(), ModItems.SIEGE_HIDDEN_BASE.get(), ModItems.TURRET_BASE.get())) {
                for (BlockPos near : new BlockPos[]{at.offset(n, -1, 0), at.offset(-1, -1, 1), at.offset(n, -1, n), at.offset(-1, -1, -1)}) {
                    ItemStack held = new ItemStack(other);
                    click(h, p, h.absolutePos(near), Direction.UP, held, false);
                    h.assertTrue(held.getCount() == 1 && level.isEmptyBlock(h.absolutePos(near.above())), other + " does not stand touching " + block + ", at " + near);
                }
                BlockPos away = h.absolutePos(at.offset(n + 1, -1, 0));
                click(h, p, away, Direction.UP, new ItemStack(other), false);
                h.assertTrue(!level.isEmptyBlock(away.above()), other + " stands a block away from " + block);
                BlockState s = level.getBlockState(away.above());
                level.removeBlock(s.getBlock() instanceof HiddenBaseBlock b ? b.main(away.above(), s) : away.above(), false);
            }
            level.removeBlock(main, false);
        }
        // and the other way round, beside a Turret Base
        h.setBlock(at, ModBlocks.TURRET_BASE.get());
        for (HiddenBaseBlock block : all()) {
            click(h, p, h.absolutePos(at.offset(1, -1, 1)), Direction.UP, new ItemStack(block), false);
            h.assertTrue(left(level, h.absolutePos(at)) == 0, block + " does not touch a Turret Base, not even by a corner");
        }
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    /** With Region Guard loaded, no space of it goes into ground its placer may not build on; without it, everywhere is allowed. */
    @GameTest(template = EMPTY, batch = "region_guard")
    public void no_space_of_it_reaches_into_a_region_closed_to_its_placer(GameTestHelper h) {
        clear(h);
        ServerPlayer p = player(h);
        BlockPos at = new BlockPos(8, 2, 5);
        for (HiddenBaseBlock block : List.of(small(), siege())) regioned(h, p, block, at);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    private static void regioned(GameTestHelper h, ServerPlayer p, HiddenBaseBlock block, BlockPos at) {
        int n = block.size(), d = block.deep();
        String region = "weapons_test_hidden_base";
        boolean guarded = com.mrgregles.bsp_weapons.compat.RegionGuard.installed();
        if (guarded) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
        try {
            // the region takes in one column of the hole, not the floor that is clicked; stone leaves it no other way to lie
            fill(h, at.offset(-1, 0, -1), at.offset(n, d - 1, n), Blocks.STONE);
            fill(h, at, at.offset(n - 1, d - 1, n - 1), Blocks.AIR);
            if (guarded) {
                String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(at.offset(n - 1, d - 1, n - 1)), h.absolutePos(at.offset(n - 1, d - 1, n - 1)));
                h.assertTrue(made == null, "the region is drawn: " + made);
            }
            ItemStack held = new ItemStack(block);
            BlockPos floor = h.absolutePos(at.below());
            var ctx = new net.minecraft.world.item.context.BlockPlaceContext(p, InteractionHand.MAIN_HAND, held, new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
            h.assertTrue((block.getStateForPlacement(ctx) == null) == guarded, "the base itself asks for every space of it, before Region Guard would undo it");
            click(h, p, h.absolutePos(at.below()), Direction.UP, held, false);
            h.assertTrue(left(h.getLevel(), h.absolutePos(at)) == (guarded ? 0 : block.cells()) && held.getCount() == (guarded ? 1 : 0), guarded ? "one space in the region keeps it out" : "it stands");
        } finally {
            if (guarded) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
            clear(h);
        }
    }

    /** The largest lies in floors and ceilings alone (D927), and says what it needs. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void the_largest_goes_in_a_floor_or_a_ceiling_and_in_no_wall(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos on = h.absolutePos(new BlockPos(9, 5, 6));
        level.setBlockAndUpdate(on, Blocks.STONE.defaultBlockState());
        for (Direction facing : Direction.values()) {
            ItemStack held = new ItemStack(siege());
            click(h, p, on, facing, held, false);
            boolean stands = facing.getAxis().isVertical();
            h.assertTrue(left(level, on) == (stands ? 75 : 0) && held.getCount() == (stands ? 0 : 1), "on the " + facing + " face it " + (stands ? "stands" : "does not stand, and is not used up") + ": " + left(level, on));
            BlockState s = level.getBlockState(on.relative(facing));
            if (!stands) continue;
            BlockPos main = siege().main(on.relative(facing), s), last = siege().cell(main, facing, 74);
            h.assertTrue(Math.abs(last.getX() - main.getX()) == 4 && Math.abs(last.getZ() - main.getZ()) == 4 && last.getY() - main.getY() == 2 * facing.getStepY(), "five blocks by five and three deep");
            HiddenBaseBlockEntity be = HiddenBaseBlock.of(level, last);
            h.assertTrue(be.middle().distanceTo(Vec3.atCenterOf(on.relative(facing, 2))) < 1e-6 && be.stand().distanceTo(Vec3.atCenterOf(on.relative(facing, 4))) < 1e-6, "its middle and the place before its doors are where they should be: " + be.middle() + ", " + be.stand());
            level.removeBlock(main, false);
        }
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    /** Its store is a Siege Turret's; with no turret on its deck it takes power and no ammunition, by pipe or by hand, and never a turret the smaller ones take. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void the_largest_takes_power_and_nothing_else_without_its_turret(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos main = stand(h, siege(), new BlockPos(8, 2, 5), p);
        HiddenBaseBlockEntity be = HiddenBaseBlock.of(level, main);
        h.assertTrue(be.energy().getMaxEnergyStored() == com.mrgregles.bsp_weapons.WeaponsConfig.SIEGE_CAPACITY.get(), "it stores what a Siege Turret does: " + be.energy().getMaxEnergyStored());
        for (int part : new int[]{0, 37, 74}) for (Direction side : Direction.values()) {
            BlockEntity cell = level.getBlockEntity(siege().cell(main, Direction.UP, part));
            var power = cell.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY, side).resolve();
            h.assertTrue(power.isPresent() == (part == 0 || side != Direction.UP), "a cable reaches space " + part + " from " + side + (power.isPresent() ? "" : " not"));
            var items = cell.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, side).resolve();
            for (Item what : List.of(ModItems.TURRET_ROUND.get(), ModItems.SIEGE_SHELL.get())) items.ifPresent(in -> h.assertTrue(in.insertItem(0, new ItemStack(what), false).getCount() == 1, "no pipe puts " + what + " in"));
        }
        for (ItemStack held : List.of(TurretAiGameTests.yoke(), new ItemStack(ModItems.TURRET_ROUND.get(), 8), ItemStack.EMPTY)) {
            int had = held.getCount();
            click(h, p, main, Direction.WEST, held, false);
            h.assertTrue(held.getCount() == had && be.turret().isEmpty() && be.rounds().getStackInSlot(0).isEmpty() && p.containerMenu == p.inventoryMenu, "a click with " + held + " does nothing");
        }
        ItemStack yoke = TurretAiGameTests.yoke();
        h.assertTrue(be.set(yoke, p) != null && yoke.getCount() == 1 && be.turret().isEmpty(), "nor does a turret go in any other way");
        level.removeBlock(main, false);
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    // ---- taking down

    @GameTest(template = EMPTY, batch = BATCH)
    public void broken_in_any_space_it_goes_whole_and_drops_once(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos at = new BlockPos(8, 2, 5);
        for (HiddenBaseBlock block : all()) {
            for (int part = 0; part < block.cells(); part++) {
                BlockPos main = stand(h, block, at, p);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                h.assertTrue(p.gameMode.destroyBlock(block.cell(main, Direction.UP, part)), "mined");
                int left = left(level, main), drops = dropped(level, main, block.asItem());
                h.assertTrue(left == 0 && drops == 1, block + " broken at space " + part + ": " + left + " left, " + drops + " dropped");
            }
            for (int part : new int[]{0, block.cells() - 1}) {
                BlockPos main = stand(h, block, at, p);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.gameMode.destroyBlock(block.cell(main, Direction.UP, part));
                h.assertTrue(left(level, main) == 0 && dropped(level, main, block.asItem()) == 0, block + ", space " + part + ": by hand it goes and drops nothing, like any metal block");
                stand(h, block, at, p);
                TestPlayers.setMode(p, GameType.CREATIVE);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
                p.gameMode.destroyBlock(block.cell(main, Direction.UP, part));
                TestPlayers.setMode(p, GameType.SURVIVAL);
                h.assertTrue(left(level, main) == 0 && dropped(level, main, block.asItem()) == 0, block + ", space " + part + ": in creative it drops nothing");
            }
            BlockPos main = stand(h, block, at, p);
            level.explode(null, main.getX() + 1, main.getY() + 1.5, main.getZ() + 1, 6, Level.ExplosionInteraction.BLOCK);
            h.assertTrue(left(level, main) == 0 && dropped(level, main, block.asItem()) <= 1, block + ": a blast takes it whole, and leaves one at the most");
            h.assertTrue(block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE) && block.defaultBlockState().getPistonPushReaction() == PushReaction.BLOCK, "a pickaxe mines it and no piston moves it");
            h.assertTrue(block.defaultBlockState().is(BlockTags.create(new net.minecraft.resources.ResourceLocation("forge", "relocation_not_supported"))), "nor do other mods' machines");
        }
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void commands_that_copy_or_replace_double_nothing(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        var source = level.getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput();
        var commands = level.getServer().getCommands();
        for (HiddenBaseBlock block : all()) {
            BlockPos main = stand(h, block, new BlockPos(4, 2, 4), p), far = block.cell(main, Direction.UP, block.cells() - 1), to = h.absolutePos(new BlockPos(11, 2, 4));
            click(h, p, far, Direction.UP, new ItemStack(Blocks.STONE), true);
            h.assertTrue(commands.performPrefixedCommand(source, "clone " + say(main) + " " + say(far) + " " + say(to) + " replace move") > 0, "moved");
            h.assertTrue(whole(level, block, to, Direction.UP) && level.isEmptyBlock(main) && level.isEmptyBlock(far), block + " moved by a command stands whole, and nothing is left behind");
            BlockPos there = block.cell(to, Direction.UP, block.cells() - 1);
            h.assertTrue(p.getUUID().equals(HiddenBaseBlock.of(level, to).owner()) && Blocks.STONE.defaultBlockState() == face(level, there, Direction.UP), "with its owner and its disguise");
            h.assertTrue(dropped(level, to, block.asItem()) == 0, "and dropped nothing");
            h.assertTrue(commands.performPrefixedCommand(source, "setblock " + say(there) + " minecraft:stone replace") > 0, "one space is set to stone");
            h.assertTrue(level.getBlockState(to).is(block) && dropped(level, to, block.asItem()) == 0, "which drops nothing while the main space stands");
            level.removeBlock(to, false);
            h.assertTrue(left(level, to) == 0 && level.getBlockState(there).is(Blocks.STONE), "and the stone stays when the base goes");
            clear(h);
        }
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    private static String say(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    // ---- the disguise

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_full_block_disguises_one_face_or_with_a_sneak_the_whole_side(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        for (HiddenBaseBlock block : all()) {
            int n = block.size();
            BlockPos main = stand(h, block, new BlockPos(8, 2, 5), p);
            ItemStack stone = new ItemStack(Blocks.STONE, 3);
            click(h, p, main, Direction.WEST, stone, false);
            h.assertTrue(face(level, main, Direction.WEST) == Blocks.STONE.defaultBlockState() && stone.getCount() == 3 && level.isEmptyBlock(main.west()), "the face shows stone, which is not used up nor placed");
            h.assertTrue(face(level, main, Direction.NORTH) == null && face(level, main.above(), Direction.WEST) == null, "no other face of it does");
            for (Direction side : Direction.values()) {
                BlockPos on = block.cell(main, Direction.UP, side == Direction.UP || side == Direction.SOUTH || side == Direction.EAST ? block.cells() - 1 : 0);
                click(h, p, on, side, new ItemStack(Blocks.OAK_PLANKS), true);
                int showing = 0;
                for (int i = 0; i < block.cells(); i++) {
                    BlockPos cell = block.cell(main, Direction.UP, i);
                    boolean outside = block.outer(level.getBlockState(cell), side);
                    BlockState as = face(level, cell, side);
                    h.assertTrue((as == Blocks.OAK_PLANKS.defaultBlockState()) == outside && (outside || as == null), "sneaking, every outer face of " + side + " shows planks and no inner one");
                    if (outside) showing++;
                }
                h.assertTrue(showing == showing(block, side), "all " + showing(block, side));
            }
            // kept through a save, each face its own; and what a client is sent says nothing of whose it is
            click(h, p, main, Direction.NORTH, new ItemStack(Blocks.DIRT), false);
            for (int i : new int[]{0, block.cells() - 1}) {
                BlockEntity be = level.getBlockEntity(block.cell(main, Direction.UP, i));
                CompoundTag kept = be.saveWithFullMetadata(), sent = be.getUpdateTag();
                for (CompoundTag tag : List.of(kept, sent)) {
                    BlockEntity again = i == 0 ? new HiddenBaseBlockEntity(be.getBlockPos(), be.getBlockState()) : new com.mrgregles.bsp_weapons.turret.HiddenBaseCell(be.getBlockPos(), be.getBlockState());
                    again.load(tag);
                    for (Direction d : Direction.values()) h.assertTrue(((Disguised) again).disguise().face(d) == ((Disguised) be).disguise().face(d), "the face " + d + " is as it was");
                    if (i == 0 && tag == kept) h.assertTrue(p.getUUID().equals(((HiddenBaseBlockEntity) again).owner()), "and so is its owner");
                }
                h.assertTrue(!sent.contains("Owner") && !sent.contains("OwnerName") && !sent.toString().contains(p.getGameProfile().getName()), "a client is not told whose it is");
            }
            level.removeBlock(main, false);
        }
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void only_a_block_that_fills_its_space_is_a_disguise(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos main = stand(h, small(), new BlockPos(8, 2, 5), p);
        for (Block no : List.of(Blocks.GLASS, Blocks.OAK_LEAVES, Blocks.STONE_SLAB, Blocks.OAK_STAIRS, Blocks.CHEST, Blocks.FURNACE, Blocks.TORCH, Blocks.ICE, Blocks.OAK_FENCE, small(), large())) {
            click(h, p, main, Direction.WEST, new ItemStack(no), false);
            if (no == Blocks.STONE_SLAB) h.assertTrue(level.getBlockState(main.west()).is(no), "a slab goes against it instead");
            click(h, p, main, Direction.WEST, new ItemStack(no), true);
            h.assertTrue(face(level, main, Direction.WEST) == null, no + " is no disguise");
            for (BlockPos at : BlockPos.betweenClosed(main.offset(-3, 0, -2), main.offset(-1, 3, 3))) level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        }
        click(h, p, main, Direction.WEST, new ItemStack(Items.STICK), false);
        h.assertTrue(face(level, main, Direction.WEST) == null, "nor is a stick");
        for (Block yes : List.of(Blocks.GRASS_BLOCK, Blocks.GLOWSTONE, Blocks.SAND, Blocks.BOOKSHELF, Blocks.OBSIDIAN)) {
            click(h, p, main, Direction.WEST, new ItemStack(yes), false);
            h.assertTrue(face(level, main, Direction.WEST) == yes.defaultBlockState(), yes + " is one");
        }
        click(h, p, main, Direction.WEST, new ItemStack(Blocks.OAK_LOG), false);
        h.assertTrue(face(level, main, Direction.WEST).getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X, "a log lies as it would when placed there");
        BlockState lit = level.getBlockState(main);
        click(h, p, main, Direction.WEST, new ItemStack(Blocks.GLOWSTONE), true);
        h.assertTrue(lit.getLightEmission(level, main) == 0, "a glowing block's look does not glow");
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void to_anyone_else_it_is_the_block_it_looks_like(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer owner = player(h), mate = player(h), other = player(h), admin = player(h);
        TurretBaseGameTests.team(owner, mate);
        TestPlayers.setMode(admin, GameType.CREATIVE);
        for (HiddenBaseBlock block : List.of(small(), siege())) {
            BlockPos main = stand(h, block, new BlockPos(8, 2, 5), owner), top = block.cell(main, Direction.UP, block.cells() - 1);
            click(h, owner, main, Direction.WEST, new ItemStack(Blocks.GRASS_BLOCK), true);
            // their block goes against the wall, as it does against grass
            for (boolean sneak : new boolean[]{false, true}) {
                ItemStack stone = new ItemStack(Blocks.STONE);
                click(h, other, main, Direction.WEST, stone, sneak);
                h.assertTrue(level.getBlockState(main.west()).is(Blocks.STONE) && stone.isEmpty() && face(level, main, Direction.WEST).is(Blocks.GRASS_BLOCK), "a stranger's block is placed and disguises nothing");
                level.setBlockAndUpdate(main.west(), Blocks.AIR.defaultBlockState());
            }
            // what a middle click gives, and what others' mods name it by
            BlockHitResult west = new BlockHitResult(Vec3.atCenterOf(main), Direction.WEST, main, false), up = new BlockHitResult(Vec3.atCenterOf(top), Direction.UP, top, false);
            BlockState state = level.getBlockState(main);
            h.assertTrue(state.getCloneItemStack(west, level, main, other).is(Items.GRASS_BLOCK), "a stranger picks grass");
            h.assertTrue(com.mrgregles.bsp_weapons.turret.Disguising.passesFor(level, main, Direction.WEST, other).is(Blocks.GRASS_BLOCK), "and is told grass");
            h.assertTrue(com.mrgregles.bsp_weapons.turret.Disguising.passesFor(level, top, Direction.UP, other) == null && level.getBlockState(top).getCloneItemStack(up, level, top, other).is(block.asItem()), "a bare face hides nothing");
            for (ServerPlayer ours : List.of(owner, mate, admin)) {
                h.assertTrue(com.mrgregles.bsp_weapons.turret.Disguising.passesFor(level, main, Direction.WEST, ours) == null && state.getCloneItemStack(west, level, main, ours).is(block.asItem()), "its own side, and an admin in creative, see what it is");
                h.assertTrue(HiddenSideAskPacket.answer(ours, main), "and their games are told so");
            }
            h.assertTrue(!HiddenSideAskPacket.answer(other, main) && !HiddenSideAskPacket.answer(owner, main.east()), "a stranger's is not, nor of a block that is no base");
            owner.setPos(owner.getX(), owner.getY() + 100, owner.getZ());
            h.assertTrue(!HiddenSideAskPacket.answer(owner, main), "nor is anyone's from far off");
            // a mate disguises it too
            click(h, mate, main, Direction.WEST, new ItemStack(Blocks.STONE), false);
            h.assertTrue(face(level, main, Direction.WEST).is(Blocks.STONE), "its owner's team may disguise it");
            owner.setPos(owner.getX(), owner.getY() - 100, owner.getZ());
            level.removeBlock(main, false);
        }
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void it_sounds_and_maps_as_its_disguise(GameTestHelper h) {
        clear(h);
        Level level = h.getLevel();
        ServerPlayer p = player(h);
        BlockPos main = stand(h, small(), new BlockPos(8, 2, 5), p), top = main.above();
        h.assertTrue(level.getBlockState(top).getSoundType(level, top, p) == SoundType.METAL, "bare, it sounds of metal");
        click(h, p, top, Direction.WEST, new ItemStack(Blocks.OAK_PLANKS), false);
        h.assertTrue(level.getBlockState(top).getSoundType(level, top, p) == SoundType.WOOD, "with one face disguised it sounds like that");
        click(h, p, top, Direction.UP, new ItemStack(Blocks.GRASS_BLOCK), false);
        h.assertTrue(level.getBlockState(top).getSoundType(level, top, p) == SoundType.GRASS, "and with its top disguised, like its top");
        h.assertTrue(level.getBlockState(top).getMapColor(level, top) == Blocks.GRASS_BLOCK.defaultMapColor(), "a map shows grass");
        h.assertTrue(level.getBlockState(top).getAppearance(level, top, Direction.UP, null, null).is(Blocks.GRASS_BLOCK), "and joined textures take it for grass");
        h.assertTrue(level.getBlockState(top).addLandingEffects(h.getLevel(), top, level.getBlockState(top), p, 5) && !level.getBlockState(main).addLandingEffects(h.getLevel(), main, level.getBlockState(main), p, 5), "a fall raises its disguise's dust");
        clear(h);
        fill(h, new BlockPos(1, 1, 1), new BlockPos(19, 1, 12), Blocks.AIR);
        h.succeed();
    }

    // ---- its recipes

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_small_one_is_made_round_a_turret_base_and_the_large_one_round_the_small(GameTestHelper h) {
        Item plate = item("turret_plate"), motor = item("servo_motor"), board = item("control_board");
        h.assertTrue(crafted(h, plate, motor, plate, plate, ModItems.TURRET_BASE.get(), plate, plate, motor, plate).is(small().asItem()), "the small one");
        h.assertTrue(crafted(h, plate, board, plate, motor, small().asItem(), motor, plate, plate, plate).is(large().asItem()), "the large one");
        h.assertTrue(crafted(h, plate, board, plate, motor, large().asItem(), motor, plate, motor, plate).is(siege().asItem()), "and the one for Siege turrets round the large");
        h.assertTrue(!crafted(h, plate, board, plate, motor, small().asItem(), motor, plate, motor, plate).is(siege().asItem()), "not round the small");
        h.succeed();
    }

    private static Item item(String name) {
        return net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, name));
    }

    static ItemStack crafted(GameTestHelper h, Item... nine) {
        NonNullList<ItemStack> in = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < 9; i++) in.set(i, new ItemStack(nine[i]));
        TransientCraftingContainer grid = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player player) {
                return true;
            }
        }, 3, 3, in);
        return h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel()).map(r -> r.assemble(grid, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }
}
