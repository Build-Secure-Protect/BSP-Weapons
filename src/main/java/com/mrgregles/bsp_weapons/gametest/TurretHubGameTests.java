package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.factory.TurretComponent;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretAiBlock;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretCableBlock;
import com.mrgregles.bsp_weapons.turret.TurretHubBlock;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubReach;
import com.mrgregles.bsp_weapons.turret.TurretHubReach.Way;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * WP-19a, the Turret Controller Hub (D801 to D812, D822): its six spaces, its four hollows and what goes in them, its charge, and
 * which turrets are assigned to it by cable and wirelessly.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretHubGameTests {
    static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_hub";
    /** The main block, who works it to the south; and a row of cable behind it, along x. */
    static final BlockPos HUB = new BlockPos(3, 2, 9);
    static final int ROW = 8;
    /** A place in a chunk no test loads. */
    private static final BlockPos FAR = new BlockPos(1_000_000, 64, 1_000_000);

    // ---- what the tests are made of

    static TurretHubBlockEntity hub(GameTestHelper h, BlockPos at, ServerPlayer owner) {
        TurretHubBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        TurretHubBlockEntity be = (TurretHubBlockEntity) h.getBlockEntity(at);
        be.own(owner);
        be.energy().set(50000);
        return be;
    }

    static void cable(GameTestHelper h, BlockPos... at) {
        for (BlockPos p : at) h.setBlock(p, ((TurretCableBlock) ModBlocks.TURRET_CABLE.get()).lying(h.getLevel(), h.absolutePos(p)));
    }

    /** Cable along x behind the Hub, from {@code from} to {@code to}. */
    static void row(GameTestHelper h, int from, int to) {
        for (int x = from; x <= to; x++) cable(h, new BlockPos(x, 2, ROW));
    }

    static TurretBaseBlockEntity turret(GameTestHelper h, int x, int z, ServerPlayer owner) {
        return TurretAiGameTests.base(h, new BlockPos(x, 2, z), TurretAiGameTests.mantis(), owner);
    }

    static Way way(TurretHubBlockEntity hub, TurretBaseBlockEntity base) {
        for (TurretHubBlockEntity.Assigned t : hub.turrets()) if (t.base().equals(base.getBlockPos())) return t.way();
        return null;
    }

    static String why(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey().substring(t.getKey().lastIndexOf('.') + 1) : "";
    }

    static ItemStack one(Item item) {
        return new ItemStack(item);
    }

    static Item wireless() {
        return ModItems.WIRELESS_UPGRADE.get();
    }

    static Item radius() {
        return ModItems.RADIUS_UPGRADE.get();
    }

    static Item volley() {
        return ModItems.VOLLEY_UPGRADE.get();
    }

    static void click(GameTestHelper h, ServerPlayer p, BlockPos abs, ItemStack held, boolean sneak) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        p.setShiftKeyDown(sneak);
        h.getLevel().getBlockState(abs).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.SOUTH, abs, false));
    }

    /** Nothing of a test stays standing: a turret with its AI block would count for a totem of a later test near by. */
    static void clear(GameTestHelper h) {
        for (BlockPos at : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(19, 8, 12))) {
            if (h.getBlockEntity(at) instanceof net.minecraft.world.Clearable c) c.clearContent();
        }
        for (BlockPos at : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(19, 8, 12))) h.setBlock(at, Blocks.AIR);
    }

    private static JsonObject read(String path) {
        try (var in = new InputStreamReader(Objects.requireNonNull(BspWeapons.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- the console

    @GameTest(template = EMPTY, batch = BATCH)
    public static void it_stands_in_six_spaces_and_only_where_all_are_free(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TurretHubBlock block = (TurretHubBlock) ModBlocks.TURRET_HUB.get();
        BlockPos abs = h.absolutePos(new BlockPos(10, 2, 7));
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Set<BlockPos> spaces = new HashSet<>();
            for (int part = 0; part <= TurretHubBlock.PARTS; part++) {
                BlockPos at = TurretHubBlock.partPos(abs, facing, part);
                spaces.add(at);
                h.assertTrue(TurretHubBlock.mainPos(at, facing, part).equals(abs), facing + ", space " + part + " knows its main block");
            }
            h.assertTrue(spaces.size() == 6 && spaces.contains(abs.relative(facing.getClockWise())) && spaces.contains(abs.relative(facing.getCounterClockWise()).above()), facing + ": three wide and two high: " + spaces);
            p.moveTo(abs.getX() + 0.5 + facing.getStepX() * 6, abs.getY(), abs.getZ() + 0.5 + facing.getStepZ() * 6, facing.getOpposite().toYRot(), 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, one(ModItems.TURRET_HUB.get()));
            BlockPlaceContext ctx = new BlockPlaceContext(p, InteractionHand.MAIN_HAND, p.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
            BlockState state = block.getStateForPlacement(ctx);
            h.assertTrue(state != null && state.getValue(TurretHubBlock.FACING) == facing, facing + ": its keys face the player: " + state);
            for (int part = 1; part <= TurretHubBlock.PARTS; part++) {
                BlockPos at = TurretHubBlock.partPos(abs, facing, part);
                h.getLevel().setBlock(at, Blocks.STONE.defaultBlockState(), 3);
                h.assertTrue(block.getStateForPlacement(ctx) == null, facing + ": not with stone in space " + part);
                h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            }
            h.getLevel().setBlock(abs, state, 3);
            block.setPlacedBy(h.getLevel(), abs, state, p, p.getMainHandItem());
            h.assertTrue(p.getUUID().equals(((TurretHubBlockEntity) h.getLevel().getBlockEntity(abs)).owner()), "it is whose who placed it");
            for (int part = 0; part <= TurretHubBlock.PARTS; part++) {
                BlockPos at = TurretHubBlock.partPos(abs, facing, part);
                BlockEntity there = h.getLevel().getBlockEntity(at);
                h.assertTrue(part == 0 ? EmpMachines.isMachine(there) : there instanceof MachinePartBlockEntity && !EmpMachines.isMachine(there), facing + ": an EMP counts it once: " + there);
                h.assertTrue(there.getCapability(ForgeCapabilities.ENERGY, Direction.DOWN).isPresent(), facing + ": a power cable fits space " + part);
                double high = h.getLevel().getBlockState(at).getShape(h.getLevel(), at).max(Direction.Axis.Y);
                h.assertTrue(high == (part < 3 ? 1 : part == 3 ? 0.75 : 0.5), facing + ": space " + part + " is " + high + " high");
            }
            int broken = facing.get2DDataValue() + 1; // whichever of its spaces is broken, all six go
            h.getLevel().destroyBlock(TurretHubBlock.partPos(abs, facing, broken), true);
            for (BlockPos at : spaces) h.assertTrue(h.getLevel().getBlockState(at).isAir(), facing + ": all six go together");
            List<ItemEntity> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(3), e -> e.getItem().is(ModItems.TURRET_HUB.get()));
            h.assertTrue(dropped.size() == 1 && dropped.get(0).getItem().getCount() == 1, facing + ": one Hub drops: " + dropped.size());
            dropped.forEach(ItemEntity::discard);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void each_upgrade_goes_in_its_own_hollow_and_comes_out_again(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12), other = TurretAiGameTests.player(h, 4, 2, 12);
        TurretHubBlockEntity be = hub(h, HUB, p);
        BlockPos abs = be.getBlockPos(), side = TurretHubBlock.partPos(abs, Direction.SOUTH, 4);
        for (int slot = 0; slot < TurretHubBlockEntity.SLOTS; slot++) for (Item up : List.of(wireless(), radius(), volley(), Items.REDSTONE)) {
            boolean fits = up == (slot == TurretHubBlockEntity.WIRELESS ? wireless() : slot == TurretHubBlockEntity.VOLLEY ? volley() : radius());
            h.assertTrue(be.upgrades().isItemValid(slot, one(up)) == fits, up + " in hollow " + slot + ": " + fits);
        }
        click(h, other, abs, new ItemStack(wireless(), 2), false);
        h.assertTrue(!be.has(TurretHubBlockEntity.WIRELESS) && other.getMainHandItem().getCount() == 2, "nobody else puts anything in");
        click(h, p, side, new ItemStack(wireless(), 2), false);
        h.assertTrue(be.has(TurretHubBlockEntity.WIRELESS) && p.getMainHandItem().getCount() == 1, "one goes in, by any of its spaces");
        h.assertTrue(why(be.fit(p.getMainHandItem())).equals("no_room") && p.getMainHandItem().getCount() == 1, "a second has no place");
        ItemStack radii = new ItemStack(radius(), 3);
        h.assertTrue(why(be.fit(radii)).equals("fitted") && be.getBlockState().getValue(TurretHubBlock.RADIUS_1) && !be.getBlockState().getValue(TurretHubBlock.RADIUS_2), "the first socket shows its upgrade");
        h.assertTrue(why(be.fit(radii)).equals("fitted") && why(be.fit(radii)).equals("no_room") && radii.getCount() == 1, "two Radius Upgrades and no third");
        be.fit(one(volley()));
        BlockState s = h.getLevel().getBlockState(abs);
        h.assertTrue(s.getValue(TurretHubBlock.WIRELESS) && s.getValue(TurretHubBlock.RADIUS_1) && s.getValue(TurretHubBlock.RADIUS_2) && s.getValue(TurretHubBlock.VOLLEY), "the console shows all four: " + s);
        click(h, other, abs, ItemStack.EMPTY, true);
        h.assertTrue(be.has(TurretHubBlockEntity.VOLLEY), "nobody else takes anything out");
        p.getInventory().clearContent();
        click(h, p, abs, ItemStack.EMPTY, true);
        h.assertTrue(!be.has(TurretHubBlockEntity.VOLLEY) && p.getInventory().countItem(volley()) == 1 && !h.getLevel().getBlockState(abs).getValue(TurretHubBlock.VOLLEY), "sneaking with an empty hand takes the last one out");
        h.getLevel().destroyBlock(abs, true);
        List<ItemEntity> on = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(3));
        int ups = on.stream().filter(e -> TurretHubBlockEntity.isUpgrade(e.getItem())).mapToInt(e -> e.getItem().getCount()).sum();
        h.assertTrue(ups == 3, "mined, it drops the three it held: " + ups);
        on.forEach(ItemEntity::discard);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void it_draws_its_charge_and_commands_nothing_without(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            TurretHubBlockEntity be = hub(h, HUB, p);
            row(h, 3, 6);
            TurretBaseBlockEntity t = turret(h, 6, 7, p);
            be.energy().set(0);
            h.assertTrue(be.energy().receiveEnergy(100000, false) == 1000 && be.energy().getMaxEnergyStored() == 50000, "1,000 FE a tick, 50,000 in all");
            be.energy().set(850);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.energy().getEnergyStored() == 450, "a second costs 400 FE: " + be.energy().getEnergyStored())).thenExecute(() -> {
                h.assertTrue(be.works() && way(be, t) == Way.CABLE && be.controls(t.getBlockPos()) == t, "it works and has its turret: " + be.turrets());
                h.assertTrue(be.getBlockState().getValue(TurretHubBlock.LIGHT) == TurretHubBlock.Light.WATCH, "its lights are on");
            }).thenWaitUntil(() -> h.assertTrue(be.energy().getEnergyStored() == 50, "the next second")).thenWaitUntil(() -> h.assertTrue(!be.works(), "50 FE pay for no third")).thenExecute(() -> {
                h.assertTrue(be.energy().getEnergyStored() == 50 && be.controls(t.getBlockPos()) == null && way(be, t) == Way.CABLE, "it commands nothing, and keeps its turret");
                h.assertTrue(be.getBlockState().getValue(TurretHubBlock.LIGHT) == TurretHubBlock.Light.OFF, "its lights are out");
                be.energy().set(50000);
            }).thenWaitUntil(() -> h.assertTrue(be.works(), "charged, it goes on")).thenExecute(() -> {
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 60);
                h.assertTrue(!be.works() && be.controls(t.getBlockPos()) == null && h.getLevel().getBlockState(be.getBlockPos()).getValue(TurretHubBlock.LIGHT) == TurretHubBlock.Light.OFF, "an EMP puts it out at once");
            }).thenWaitUntil(() -> h.assertTrue(be.works() && be.controls(t.getBlockPos()) == t, "and it comes back by itself")).thenExecute(() -> clear(h)).thenSucceed();
        });
    }

    // ---- by cable

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void its_cable_joins_turrets_of_its_own_side(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12), mate = TurretAiGameTests.player(h, 4, 2, 12), foe = TurretAiGameTests.player(h, 5, 2, 12);
        TurretAiGameTests.run(h, () -> {
            boolean teams = net.minecraftforge.fml.ModList.get().isLoaded("bsp_core");
            if (teams) TurretAiGameTests.team(h, p, mate);
            TurretHubBlockEntity be = hub(h, HUB, p);
            row(h, 3, 13);
            TurretBaseBlockEntity mine = turret(h, 6, 7, p), theirs = turret(h, 9, 7, mate), his = turret(h, 12, 7, foe), apart = turret(h, 8, 4, p);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, new BlockPos(14, 2, ROW), p); // a turret on its AI block, which alone the cable meets
            TurretBaseBlockEntity over = TurretAiGameTests.base(h, new BlockPos(14, 3, ROW), TurretAiGameTests.mantis(), p);
            TurretBaseBlockEntity bare = TurretAiGameTests.base(h, new BlockPos(10, 2, 9), ItemStack.EMPTY, p);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(way(be, over) == Way.CABLE && ai.base() == over, "by its AI block: " + be.turrets())).thenExecute(() -> {
                h.assertTrue(way(be, mine) == Way.CABLE && be.getBlockPos().equals(mine.hub()), "the cable comes to its base");
                h.assertTrue(!teams || way(be, theirs) == Way.CABLE, "a team mate's is of its side");
                h.assertTrue(way(be, his) == null && his.hub() == null, "nobody else's is taken");
                h.assertTrue(way(be, apart) == null, "nor one no cable comes to");
                h.assertTrue(way(be, bare) == null, "a base without a turret takes no place");
                h.assertTrue(be.draw() == 20, "cable costs no more charge: " + be.draw());
                h.setBlock(new BlockPos(5, 2, ROW), Blocks.AIR); // cut
            }).thenWaitUntil(() -> h.assertTrue(way(be, mine) == Way.NONE, "cut off")).thenExecute(() -> {
                h.assertTrue(be.works() && be.controls(mine.getBlockPos()) == null && be.getBlockPos().equals(mine.hub()), "it cannot be commanded, and keeps its place");
                cable(h, new BlockPos(5, 2, ROW));
            }).thenWaitUntil(() -> h.assertTrue(be.controls(mine.getBlockPos()) == mine, "mended")).thenExecute(() -> h.destroyBlock(new BlockPos(6, 2, 7)))
                    .thenWaitUntil(() -> h.assertTrue(way(be, mine) == null, "a base that is gone is off the list")).thenExecute(() -> clear(h)).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void a_cable_meets_it_behind_beside_and_below_and_reaches_so_far(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            BlockPos at = new BlockPos(9, 4, 6);
            TurretHubBlockEntity be = hub(h, at, p);
            BlockPos abs = be.getBlockPos();
            record Try(BlockPos cable, BlockPos base, boolean meets) { }
            for (Try t : List.of(new Try(at.north(), at.north(2), true), new Try(at.west().north(), at.west().north(2), true), new Try(at.west(2), at.west(3), true), new Try(at.east(2), at.east(3), true),
                    new Try(at.below(), at.below().west(), true), new Try(at.south(), at.south(2), false), new Try(at.above(2), at.above(2).west(), false), new Try(at.above().north(), at.above().north(2), false))) {
                cable(h, t.cable());
                TurretBaseBlockEntity b = TurretAiGameTests.base(h, t.base(), ItemStack.EMPTY, p);
                boolean got = TurretHubReach.find(h.getLevel(), abs, Direction.SOUTH, 64, 0, 4096).containsKey(b.getBlockPos());
                h.assertTrue(got == t.meets(), "a cable at " + t.cable().subtract(at) + " meets it: " + got);
                boolean plug = h.getBlockState(t.cable()).getValue(TurretCableBlock.side(way(t.cable(), at)));
                h.assertTrue(plug == t.meets(), "and is drawn so: " + plug);
                h.setBlock(t.base(), Blocks.AIR);
                h.setBlock(t.cable(), Blocks.AIR);
            }
            h.assertTrue(WeaponsConfig.HUB_CABLE_REACH.get() == 64 && WeaponsConfig.HUB_TURRETS.get() == 8, "64 blocks of cable, eight turrets");
            for (int x = 11; x <= 17; x++) cable(h, new BlockPos(x, 4, 6));
            TurretBaseBlockEntity end = TurretAiGameTests.base(h, new BlockPos(18, 4, 6), ItemStack.EMPTY, p); // nine blocks from the main block, on the seventh cable
            h.assertTrue(TurretHubReach.find(h.getLevel(), abs, Direction.SOUTH, 9, 0, 4096).containsKey(end.getBlockPos()), "at the end of its reach");
            h.assertTrue(TurretHubReach.find(h.getLevel(), abs, Direction.SOUTH, 8, 0, 4096).isEmpty(), "not a block beyond it");
            h.assertTrue(TurretHubReach.find(h.getLevel(), abs, Direction.SOUTH, 64, 0, 7).size() == 1 && TurretHubReach.find(h.getLevel(), abs, Direction.SOUTH, 64, 0, 6).isEmpty(), "and no further than so many cables");
            clear(h);
            h.succeed();
        });
    }

    /** The way from a cable to the nearest of the Hub's spaces that adjoins it. */
    private static Direction way(BlockPos cable, BlockPos hub) {
        for (int part = 0; part <= TurretHubBlock.PARTS; part++) for (Direction d : Direction.values()) if (cable.relative(d).equals(TurretHubBlock.partPos(hub, Direction.SOUTH, part))) return d;
        throw new IllegalArgumentException(cable + " adjoins no space");
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void eight_turrets_at_most_the_nearest_first(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            row(h, 3, 19);
            List<TurretBaseBlockEntity> all = new ArrayList<>();
            for (int x = 19; x >= 3; x -= 2) all.add(turret(h, x, 7, p));
            TurretHubBlockEntity be = hub(h, HUB, p);
            be.look(h.getLevel());
            h.assertTrue(all.size() == 9 && be.turrets().size() == 8 && way(be, all.get(0)) == null && way(be, all.get(1)) == Way.CABLE, "the furthest of nine is left out: " + be.turrets());
            be.look(h.getLevel());
            h.assertTrue(way(be, all.get(0)) == null, "and stays so");
            // the nearest turret is lifted off: its place is the ninth's, for a base without a turret holds none against one that needs it
            TurretBaseBlockEntity near = all.get(8);
            h.assertTrue(near.run(TurretBaseBlockEntity.OP_LIFT, p) == null, "lifted off");
            be.look(h.getLevel());
            h.assertTrue(way(be, near) == null && near.hub() == null && way(be, all.get(0)) == Way.CABLE && be.turrets().size() == 8, "the ninth takes its place: " + be.turrets());
            clear(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void a_turret_answers_to_one_hub_at_a_time(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            row(h, 3, 14);
            TurretBaseBlockEntity t = turret(h, 8, 7, p);
            TurretHubBlockEntity a = hub(h, HUB, p), b = hub(h, new BlockPos(14, 2, 9), p);
            a.look(h.getLevel());
            b.look(h.getLevel());
            h.assertTrue(way(a, t) == Way.CABLE && way(b, t) == null, "the first that has it keeps it");
            h.setBlock(new BlockPos(5, 2, ROW), Blocks.AIR);
            a.look(h.getLevel());
            h.assertTrue(way(a, t) == Way.NONE, "cut off from the first");
            b.look(h.getLevel());
            a.look(h.getLevel());
            h.assertTrue(way(b, t) == Way.CABLE && way(a, t) == null && b.getBlockPos().equals(t.hub()), "the other takes it, and the first lets go");
            cable(h, new BlockPos(5, 2, ROW));
            a.look(h.getLevel());
            h.assertTrue(way(a, t) == null, "nor takes it back while the other has it");
            // a Hub just read from disk speaks for every turret it was saved with, until it has looked
            b.load(b.saveWithoutMetadata());
            a.look(h.getLevel());
            h.assertTrue(way(a, t) == null && b.turrets().size() == 1, "a Hub just loaded keeps its turrets");
            h.getLevel().destroyBlock(b.getBlockPos(), false);
            h.assertTrue(t.hub() == null, "a Hub that is mined lets its turrets go");
            a.look(h.getLevel());
            h.assertTrue(way(a, t) == Way.CABLE, "and the other has it");
            t.assign(FAR);
            a.look(h.getLevel());
            h.assertTrue(way(a, t) == null, "a Hub on ground that is not loaded keeps its turrets too");
            t.assign(h.absolutePos(new BlockPos(14, 2, 9)));
            a.look(h.getLevel());
            h.assertTrue(way(a, t) == Way.CABLE, "a Hub that is no more keeps none");
            clear(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void a_base_on_its_ai_block_keeps_it_on_a_shared_cable(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, new BlockPos(8, 2, ROW), p);
            row(h, 3, 7);
            TurretBaseBlockEntity by = turret(h, 6, 7, p); // joined by cable first
            TurretBaseBlockEntity[] on = {null};
            h.startSequence().thenWaitUntil(() -> h.assertTrue(ai.base() == by, "a turret near by has it by cable")).thenExecute(() -> on[0] = TurretAiGameTests.base(h, new BlockPos(8, 3, ROW), TurretAiGameTests.mantis(), p))
                    .thenWaitUntil(() -> h.assertTrue(ai.base() == on[0] && by.mind().ai() == null, "one set on it comes first"))
                    .thenExecute(() -> h.assertTrue(on[0].run(TurretBaseBlockEntity.OP_LIFT, p) == null, "its turret is lifted off")).thenIdle(130)
                    .thenExecute(() -> h.assertTrue(ai.base() == on[0] && by.mind().ai() == null, "a base set on it keeps it without a turret too"))
                    .thenExecute(() -> { // a saved AI block that still names the other turret, as both come back with their ground
                        CompoundTag tag = ai.saveWithoutMetadata();
                        tag.put("Runs", net.minecraft.nbt.NbtUtils.writeBlockPos(by.getBlockPos()));
                        h.setBlock(new BlockPos(8, 2, ROW), Blocks.AIR);
                        TurretAiGameTests.ai(h, new BlockPos(8, 2, ROW), p).load(tag);
                    }).thenIdle(20).thenExecute(() -> h.assertTrue(((TurretAiBlockEntity) h.getBlockEntity(new BlockPos(8, 2, ROW))).base() == on[0], "it comes first from the start"))
                    .thenExecute(() -> TurretAiGameTests.base(h, new BlockPos(8, 2, ROW - 1), com.mrgregles.bsp_weapons.turret.TurretMount.of(Direction.NORTH, 0), ItemStack.EMPTY, p)).thenIdle(20)
                    .thenExecute(() -> h.assertTrue(((TurretAiBlockEntity) h.getBlockEntity(new BlockPos(8, 2, ROW))).base() == on[0], "and a second base set on it does not take it")).thenExecute(() -> clear(h)).thenSucceed();
        });
    }

    // ---- wirelessly

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void it_reaches_wirelessly_with_an_upgrade_at_both_ends(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12), foe = TurretAiGameTests.player(h, 5, 2, 12);
        TurretAiGameTests.run(h, () -> {
            TurretHubBlockEntity be = hub(h, HUB, p);
            BlockPos under = new BlockPos(10, 2, 4), his = new BlockPos(14, 2, 4);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, under, p), other = TurretAiGameTests.ai(h, his, foe);
            TurretBaseBlockEntity t = TurretAiGameTests.base(h, under.above(), TurretAiGameTests.mantis(), p), u = TurretAiGameTests.base(h, his.above(), TurretAiGameTests.mantis(), foe);
            h.assertTrue(be.wirelessReach() == 0, "no reach without its upgrade");
            h.assertTrue(why(ai.fit(one(radius()))).equals("not_here") && why(ai.fit(one(volley()))).equals("not_here"), "an AI block takes the Wireless Upgrade alone");
            click(h, foe, ai.getBlockPos(), one(wireless()), false);
            h.assertTrue(!ai.wireless(), "and only from its owner's side");
            click(h, p, ai.getBlockPos(), new ItemStack(wireless(), 2), false);
            h.assertTrue(ai.wireless() && p.getMainHandItem().getCount() == 1 && h.getBlockState(under).getValue(TurretAiBlock.WIRELESS) && why(ai.fit(p.getMainHandItem())).equals("no_room"), "one, and its aerial shows");
            other.fit(one(wireless()));
            h.startSequence().thenWaitUntil(() -> h.assertTrue(ai.base() == t && other.base() == u, "both turrets have their AI blocks")).thenExecute(() -> {
                be.look(h.getLevel());
                h.assertTrue(be.turrets().isEmpty(), "the Hub needs one as well");
                be.fit(one(wireless()));
            }).thenWaitUntil(() -> h.assertTrue(way(be, t) == Way.WIRELESS, "both have one")).thenExecute(() -> {
                h.assertTrue(be.turrets().size() == 1 && u.hub() == null, "nobody else's is taken");
                h.assertTrue(be.draw() == 30, "each turret so reached costs 10 FE a tick: " + be.draw());
                h.assertTrue(be.wirelessReach() == 32, "32 blocks");
                be.fit(one(radius()));
                h.assertTrue(be.wirelessReach() == 48, "48 with a Radius Upgrade");
                be.fit(one(radius()));
                h.assertTrue(be.wirelessReach() == 64, "64 with two");
                double far = Math.sqrt(ai.getBlockPos().distSqr(be.getBlockPos()));
                h.assertTrue(TurretHubReach.find(h.getLevel(), be.getBlockPos(), Direction.SOUTH, 64, (int) Math.ceil(far), 4096).containsKey(t.getBlockPos()) && !TurretHubReach.find(h.getLevel(), be.getBlockPos(), Direction.SOUTH, 64, (int) Math.floor(far - 0.01), 4096).containsKey(t.getBlockPos()), "so far and no further: " + far);
                click(h, p, ai.getBlockPos(), ItemStack.EMPTY, true);
                h.assertTrue(!ai.wireless() && !h.getBlockState(under).getValue(TurretAiBlock.WIRELESS), "it comes out again");
            }).thenWaitUntil(() -> h.assertTrue(way(be, t) == Way.NONE && be.draw() == 20, "and the turret is out of reach")).thenExecute(() -> {
                ai.fit(one(wireless()));
                row(h, 3, 10);
                for (int z = 5; z < ROW; z++) cable(h, new BlockPos(10, 2, z));
            }).thenWaitUntil(() -> h.assertTrue(way(be, t) == Way.CABLE && be.draw() == 20, "reached both ways, it is by cable")).thenExecute(() -> {
                h.getLevel().destroyBlock(t.getBlockPos().above(), false);
                h.getLevel().destroyBlock(ai.getBlockPos(), false);
                List<ItemEntity> on = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(ai.getBlockPos()).inflate(2), e -> e.getItem().is(wireless()));
                h.assertTrue(on.size() == 1, "an AI block that is mined drops its upgrade: " + on.size());
                on.forEach(ItemEntity::discard);
            }).thenExecute(() -> clear(h)).thenSucceed();
        });
    }

    // ---- what it shows, and what it keeps

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public static void its_lights_warn_while_a_turret_of_its_own_is_hit(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            TurretHubBlockEntity be = hub(h, HUB, p);
            row(h, 3, 6);
            TurretBaseBlockEntity t = turret(h, 6, 7, p);
            java.util.function.Supplier<TurretHubBlock.Light> light = () -> h.getLevel().getBlockState(be.getBlockPos()).getValue(TurretHubBlock.LIGHT);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(light.get() == TurretHubBlock.Light.WATCH && way(be, t) == Way.CABLE, "quiet"))
                    .thenExecute(() -> h.getLevel().explode(null, t.getBlockPos().getX() + 2.5, t.getBlockPos().getY() + 1, t.getBlockPos().getZ() + 0.5, 2, net.minecraft.world.level.Level.ExplosionInteraction.NONE))
                    .thenWaitUntil(() -> h.assertTrue(light.get() == TurretHubBlock.Light.SHOOT, "hit, it warns")).thenWaitUntil(() -> h.assertTrue(light.get() == TurretHubBlock.Light.WATCH, "and is quiet again")).thenExecute(() -> clear(h)).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void it_is_saved_and_moved_whole(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            TurretHubBlockEntity be = hub(h, HUB, p);
            for (Item up : List.of(wireless(), radius(), volley())) be.fit(one(up));
            row(h, 3, 6);
            TurretBaseBlockEntity t = turret(h, 6, 7, p);
            be.look(h.getLevel());
            CompoundTag tag = be.saveWithoutMetadata();
            TurretHubBlockEntity loaded = new TurretHubBlockEntity(be.getBlockPos(), be.getBlockState());
            loaded.load(tag);
            h.assertTrue(p.getUUID().equals(loaded.owner()) && loaded.ownerName().equals(be.ownerName()) && loaded.energy().getEnergyStored() == be.energy().getEnergyStored() && loaded.wirelessReach() == 48 && loaded.has(TurretHubBlockEntity.VOLLEY), "whose, how full and what is in it: " + tag);
            h.assertTrue(loaded.turrets().size() == 1 && loaded.turrets().get(0).base().equals(t.getBlockPos()), "and its turrets");
            // a turret on ground that is not loaded keeps its place, out of reach
            tag.putLongArray("Turrets", new long[] {t.getBlockPos().asLong(), FAR.asLong()});
            be.load(tag);
            be.look(h.getLevel());
            h.assertTrue(be.turrets().size() == 2 && way(be, t) == Way.CABLE && be.turrets().get(1).way() == Way.NONE && be.controls(FAR) == null, "it waits for the far one: " + be.turrets());
            BlockPos a = be.getBlockPos().west(), b = be.getBlockPos().east().above(), to = a.above(4);
            String command = "clone " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " replace move";
            int moved = h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput(), command);
            h.assertTrue(moved == 6 && h.getLevel().getBlockEntity(be.getBlockPos().above(4)) instanceof TurretHubBlockEntity, "six blocks moved: " + moved);
            TurretHubBlockEntity there = (TurretHubBlockEntity) h.getLevel().getBlockEntity(be.getBlockPos().above(4));
            h.assertTrue(there.has(TurretHubBlockEntity.WIRELESS) && there.has(TurretHubBlockEntity.VOLLEY) && there.energy().getEnergyStored() == 50000, "with all it held");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a, b).inflate(5), e -> TurretHubBlockEntity.isUpgrade(e.getItem()) || e.getItem().is(ModItems.TURRET_HUB.get())).isEmpty(), "and nothing dropped");
            clear(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void everything_it_is_drawn_from_is_there(GameTestHelper h) {
        String assets = "/assets/" + BspWeapons.MODID + "/";
        Set<String> models = new HashSet<>();
        for (String block : List.of("turret_hub", "turret_ai")) for (JsonElement e : read(assets + "blockstates/" + block + ".json").getAsJsonArray("multipart")) models.add(e.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString().split(":")[1]);
        h.assertTrue(models.stream().filter(m -> m.startsWith("block/turret_hub")).count() == 25 && models.contains("block/turret_ai_aerial"), "25 pieces, and the AI block's aerial: " + models.size());
        JsonObject drawn = read(assets + "turret_shapes.json"); // and what moves on it
        for (String s : List.of("ring.0", "ring.1", "ring.2", "lever", "grip", "dish", "keys.0", "keys.1", "keys.2", "keys.3", "keys.4", "screen.left", "screen.mid", "screen.right"))
            h.assertTrue(drawn.getAsJsonObject("shapes").has("hub." + s), "a shape for its " + s);
        h.assertTrue(drawn.getAsJsonObject("shapes").keySet().stream().filter(s -> s.startsWith("hub.")).count() == 14, "and none that is not drawn");
        for (String s : List.of("ring.0", "ring.1", "ring.2", "lever.0", "lever.1", "dish.0", "dish.1", "grip"))
            h.assertTrue(drawn.getAsJsonObject("places").getAsJsonArray("hub." + s).size() == 12, "a place for its " + s);
        for (JsonElement e : read(assets + "models/item/turret_hub.json").getAsJsonObject("children").asMap().values()) models.add(e.getAsJsonObject().get("parent").getAsString().split(":")[1]);
        for (String m : models) {
            JsonObject model = read(assets + "models/" + m + ".json");
            if (model.has("model")) h.assertTrue(BspWeapons.class.getResource(assets + model.get("model").getAsString().split(":")[1]) != null, m + " has its shape");
            for (Map.Entry<String, JsonElement> t : model.getAsJsonObject("textures").entrySet()) if (!t.getValue().getAsString().startsWith("#")) h.assertTrue(BspWeapons.class.getResource(assets + "textures/" + t.getValue().getAsString().split(":")[1] + ".png") != null, m + " has its picture " + t.getValue());
        }
        for (String up : List.of("wireless_upgrade", "radius_upgrade", "volley_upgrade")) h.assertTrue(read(assets + "models/item/" + up + ".json").has("elements"), up + " has its icon");
        h.succeed();
    }

    /** What the game takes for no solid block, a bucket or a stream washes away; the console's low side screens were such. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void neither_water_nor_lava_washes_a_machine_away(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            List<String> soft = new ArrayList<>();
            for (var block : net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValues()) {
                if (!net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(block).getNamespace().equals(BspWeapons.MODID)) continue;
                for (BlockState s : block.getStateDefinition().getPossibleStates()) if (!s.blocksMotion() && !soft.contains(block.getDescriptionId())) soft.add(block.getDescriptionId());
            }
            h.assertTrue(soft.isEmpty(), "every block of this mod stands in a flood: " + soft);
            TurretHubBlockEntity be = hub(h, HUB, p);
            for (BlockPos at : List.of(HUB.above(2), HUB.above().east(2), HUB.above().west(2), HUB.above().south(), HUB.north())) h.setBlock(at, Blocks.WATER);
            h.runAfterDelay(80, () -> {
                for (int part = 0; part <= TurretHubBlock.PARTS; part++) {
                    BlockState there = h.getLevel().getBlockState(TurretHubBlock.partPos(be.getBlockPos(), Direction.SOUTH, part));
                    h.assertTrue(there.is(part == 0 ? ModBlocks.TURRET_HUB.get() : ModBlocks.TURRET_HUB_PART.get()), "space " + part + " still stands: " + there);
                }
                clear(h);
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void the_hub_and_its_upgrades_are_made_on_the_table(GameTestHelper h) {
        java.util.function.Function<TurretComponent, ItemStack> c = k -> one(ModItems.COMPONENTS.get(k).get());
        ItemStack plate = c.apply(TurretComponent.TURRET_PLATE), motor = c.apply(TurretComponent.SERVO_MOTOR), board = c.apply(TurretComponent.CONTROL_BOARD), emitter = c.apply(TurretComponent.EMITTER);
        ItemStack pane = one(Items.GLASS_PANE), pearl = one(Items.ENDER_PEARL), none = ItemStack.EMPTY, two = ModItems.WEAPON_CORE.get().of(2), three = ModItems.WEAPON_CORE.get().of(3);
        h.assertTrue(CraftingGameTests.craft(h, pane, pane, pane, board, two, board, plate, one(Items.COMPARATOR), plate).is(ModItems.TURRET_HUB.get()), "the Hub");
        h.assertTrue(CraftingGameTests.craft(h, pane, pane, pane, board, ModItems.WEAPON_CORE.get().of(1), board, plate, one(Items.COMPARATOR), plate).isEmpty(), "not from a Tier I Core");
        h.assertTrue(CraftingGameTests.craft(h, one(Items.LIGHTNING_ROD), pearl, none, emitter, board, none, none, none, none).is(wireless()), "the Wireless Upgrade");
        h.assertTrue(CraftingGameTests.craft(h, emitter, pearl, emitter, none, none, none, none, none, none).is(radius()), "the Radius Upgrade");
        h.assertTrue(CraftingGameTests.craft(h, plate, board, plate, motor, three, motor, plate, board, plate).is(volley()), "the Volley Upgrade");
        h.assertTrue(CraftingGameTests.craft(h, plate, board, plate, motor, two, motor, plate, board, plate).isEmpty(), "not from a Tier II Core");
        h.succeed();
    }

    /** A screen left open on an AI block that was mined and set anew commands neither: what the first held is on the ground, and only there. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void a_mined_ai_blocks_upgrade_is_there_once(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 9, 2, 4);
        BlockPos at = new BlockPos(10, 2, 4);
        TurretAiBlockEntity first = TurretAiGameTests.ai(h, at, p);
        first.fit(one(wireless()));
        com.mrgregles.bsp_weapons.turret.TurretAiMenu menu = new com.mrgregles.bsp_weapons.turret.TurretAiMenu(1, p.getInventory(), first);
        p.containerMenu = menu;
        h.assertTrue(menu.stillValid(p), "its screen is open");
        h.getLevel().destroyBlock(first.getBlockPos(), false);
        TurretAiGameTests.ai(h, at, p);
        h.assertTrue(!menu.stillValid(p), "the screen of the one that is gone is closed");
        h.assertTrue(first.upgrade().getStackInSlot(0).isEmpty(), "and it holds nothing any more");
        new com.mrgregles.bsp_weapons.network.TurretAiActionPacket(first.getBlockPos(), com.mrgregles.bsp_weapons.network.TurretAiActionPacket.UPGRADE, "", false).apply(p);
        List<ItemEntity> on = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(first.getBlockPos()).inflate(2), e -> e.getItem().is(wireless()));
        h.assertTrue(on.size() == 1 && on.get(0).getItem().getCount() == 1 && p.getInventory().countItem(wireless()) == 0, "one upgrade: " + on.size() + " on the ground, " + p.getInventory().countItem(wireless()) + " in the pack");
        on.forEach(ItemEntity::discard);
        p.containerMenu = p.inventoryMenu;
        clear(h);
        h.succeed();
    }

    /** A clone or a structure sets the block first and fills it after: a Hub hears its upgrade all the same. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void an_ai_block_filled_where_it_stands_is_heard(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 3, 2, 12);
        TurretAiGameTests.run(h, () -> {
            TurretHubBlockEntity be = hub(h, HUB, p);
            be.fit(one(wireless()));
            BlockPos under = new BlockPos(10, 2, 4);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, under, p);
            TurretBaseBlockEntity t = TurretAiGameTests.base(h, under.above(), TurretAiGameTests.mantis(), p);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(ai.base() == t, "the turret has its AI block")).thenExecute(() -> {
                ai.fit(one(wireless()));
                CompoundTag full = ai.saveWithoutMetadata();
                ai.clearContent();
                be.look(h.getLevel());
                h.assertTrue(way(be, t) != Way.WIRELESS, "empty, it is not heard");
                ai.load(full);
                be.look(h.getLevel());
                h.assertTrue(ai.wireless() && way(be, t) == Way.WIRELESS, "filled, it is");
            }).thenExecute(() -> clear(h)).thenSucceed();
        });
    }
}
