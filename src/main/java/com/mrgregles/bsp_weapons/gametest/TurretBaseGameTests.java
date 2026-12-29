package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretBaseActionPacket;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.FieldOfFire;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlock;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseMenu;
import com.mrgregles.bsp_weapons.turret.TurretBodyBlock;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * WP-18e, the turret's base (D750 to D754): where it may be placed and which way it points, what it stores and who fills it, a
 * turret set on it, turned and lifted off again, whose it is and who can mine it, an EMP, a break, a save, and the map of what
 * its turret can hit.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretBaseGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_base";
    private static final BlockPos AT = new BlockPos(4, 3, 4);
    private static int teams;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack turret(String... parts) {
        List<PartSpec> specs = new ArrayList<>();
        for (String p : parts) specs.add(new PartSpec(WeaponData.partType(id(p)).kind(), id(p), id("iron"), Rarity.NORMAL));
        return ((TurretItem) ModItems.ANTI_PERSONNEL_TURRET.get()).of(new TurretSpec(id("anti_personnel_turret"), 1, specs));
    }

    private static ItemStack yoke() {
        return turret("heavy_turret_chassis", "turret_autocannon_barrel");
    }

    private static ItemStack mantis() {
        return turret("light_turret_chassis", "turret_laser_barrel");
    }

    private static TurretBaseBlockEntity base(GameTestHelper h, BlockPos at, Direction facing, int turn) {
        h.setBlock(at, TurretBaseBlock.standing(TurretMount.of(facing, turn)));
        return (TurretBaseBlockEntity) h.getBlockEntity(at);
    }

    private static TurretBaseBlockEntity base(GameTestHelper h) {
        return base(h, AT, Direction.UP, 0);
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        p.setPos(Vec3.atBottomCenterOf(h.absolutePos(AT.offset(2, 0, 0))));
        return p;
    }

    private static String why(Component c) {
        if (c == null) return "";
        return c.getContents() instanceof TranslatableContents t ? t.getKey().substring(t.getKey().lastIndexOf('.') + 1) : c.getString();
    }

    /** Places a base's item against a block's side, as a player's click does. */
    private static boolean place(GameTestHelper h, ServerPlayer p, BlockPos at, Direction face) {
        ItemStack stack = new ItemStack(ModItems.TURRET_BASE.get());
        BlockPos against = h.absolutePos(at.relative(face.getOpposite()));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(against).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)), face, against, false);
        return ((BlockItem) stack.getItem()).place(new BlockPlaceContext(p, InteractionHand.MAIN_HAND, stack, hit)).consumesAction() && stack.isEmpty();
    }

    /** How many of an item lie about: one that drops onto the base slides off it, and is four blocks away within a second. */
    private static int lying(GameTestHelper h, Item item) {
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(AT)).inflate(8))) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }

    private static void sweep(GameTestHelper h) {
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(AT)).inflate(8)).forEach(ItemEntity::discard);
    }

    /** Puts two players in one team of BSP-Core's, by its own ledger: its api only reads. */
    private static void team(ServerPlayer leader, ServerPlayer mate) {
        try {
            com.mrgregles.bsp_core.team.Teams.create(leader, "Turret " + ++teams, net.minecraft.ChatFormatting.AQUA);
            com.mrgregles.bsp_core.team.TeamLedger ledger = com.mrgregles.bsp_core.team.TeamLedger.get(leader.server);
            com.mrgregles.bsp_core.team.Team team = ledger.teamOf(leader.getUUID());
            Method join = team.getClass().getDeclaredMethod("join", UUID.class, String.class, long.class), joined = ledger.getClass().getDeclaredMethod("joined", team.getClass(), UUID.class);
            join.setAccessible(true);
            joined.setAccessible(true);
            join.invoke(team, mate.getUUID(), mate.getGameProfile().getName(), 1L);
            joined.invoke(ledger, team, mate.getUUID());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- placing

    @GameTest(template = EMPTY, batch = BATCH)
    public void it_stands_on_floor_wall_and_ceiling_with_its_front_away_from_the_player(GameTestHelper h) {
        ServerPlayer p = player(h);
        for (Direction face : Direction.values()) for (Direction look : Direction.Plane.HORIZONTAL) {
            h.setBlock(AT.relative(face.getOpposite()), Blocks.STONE);
            p.setYRot(look.toYRot());
            h.assertTrue(place(h, p, AT, face), "placed on a " + face + " side");
            TurretMount m = TurretBaseBlock.mount(h.getBlockState(AT));
            h.assertTrue(m.facing() == face && m.front() == (face.getAxis().isVertical() ? look : Direction.DOWN), "looking " + look + " at a " + face + " side it stands " + m);
            h.assertTrue(p.getUUID().equals(((TurretBaseBlockEntity) h.getBlockEntity(AT)).owner()), "and is the one's who placed it");
            h.setBlock(AT, Blocks.AIR);
            h.setBlock(AT.relative(face.getOpposite()), Blocks.AIR);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void only_the_space_before_it_must_be_free(GameTestHelper h) {
        ServerPlayer p = player(h);
        for (Direction d : Direction.values()) h.setBlock(AT.relative(d), Blocks.STONE);
        h.assertFalse(place(h, p, AT, Direction.UP), "not with a block on top of it");
        h.assertBlockPresent(Blocks.AIR, AT);
        h.setBlock(AT.above(), Blocks.AIR);
        h.assertTrue(place(h, p, AT, Direction.UP), "walls on every side do not matter");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void two_bases_need_a_block_between_them(GameTestHelper h) {
        ServerPlayer p = player(h);
        for (BlockPos at : BlockPos.betweenClosed(AT.offset(-2, -1, -2), AT.offset(2, -1, 2))) h.setBlock(at.immutable(), Blocks.STONE);
        h.assertTrue(place(h, p, AT, Direction.UP), "the first");
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) h.assertFalse(place(h, p, AT.offset(o[0], 0, o[1]), Direction.UP), "none beside it at " + o[0] + ", " + o[1]);
        h.assertTrue(place(h, p, AT.offset(2, 0, 0), Direction.UP), "one with a block between them");
        h.succeed();
    }

    /** The game's own turn of each blockstate, worked out again here, puts the picture's foot and front where the mount says they are. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void the_bases_picture_stands_as_the_base_does(GameTestHelper h) throws Exception {
        JsonObject variants;
        try (InputStreamReader in = new InputStreamReader(TurretBaseGameTests.class.getResourceAsStream("/assets/bsp_weapons/blockstates/turret_base.json"), StandardCharsets.UTF_8)) {
            variants = JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("variants");
        }
        h.assertTrue(variants.size() == 48, "every way to stand has its picture: " + variants.size());
        for (Direction facing : Direction.values()) for (int turn = 0; turn < 4; turn++) for (boolean light : new boolean[]{false, true}) {
            TurretMount m = TurretMount.of(facing, turn);
            h.assertTrue(m.turn() == turn && m.front().getAxis() != facing.getAxis(), "a front square to " + facing);
            JsonObject v = variants.getAsJsonObject("facing=" + facing.getName() + ",light=" + light + ",turn=" + turn);
            String model = v.get("model").getAsString();
            h.assertTrue(model.contains(light ? "mantis" : "yoke"), model);
            float x = v.has("x") ? v.get("x").getAsFloat() : 0, y = v.has("y") ? v.get("y").getAsFloat() : 0;
            Matrix4f place = new Matrix4f().rotateY((float) Math.toRadians(-y)).rotateX((float) Math.toRadians(-x)).rotateY((float) Math.toRadians(90 * (model.charAt(model.length() - 1) - '0')));
            Vector3f up = place.transformDirection(new Vector3f(0, 1, 0)), ahead = place.transformDirection(new Vector3f(0, 0, 1));
            h.assertTrue(up.distance(facing.step()) < 1e-4 && ahead.distance(m.front().step()) < 1e-4, facing + " " + turn + " is drawn standing " + up + " and pointing " + ahead);
            Vector3f u = m.frame().transformDirection(new Vector3f(0, 1, 0)), a = m.frame().transformDirection(new Vector3f(0, 0, 1));
            h.assertTrue(u.distance(facing.step()) < 1e-4 && a.distance(m.front().step()) < 1e-4 && Math.abs(m.frame().determinant() - 1) < 1e-4, "and the turret on it the same, not mirrored");
        }
        h.succeed();
    }

    // ---- what it stores

    @GameTest(template = EMPTY, batch = BATCH)
    public void pipes_put_rounds_in_from_any_side_and_take_none_out(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        for (Direction d : Direction.values()) {
            IItemHandler in = be.getCapability(ForgeCapabilities.ITEM_HANDLER, d).orElseThrow(IllegalStateException::new);
            h.assertTrue(in.getSlots() == 8 && in.insertItem(0, new ItemStack(ModItems.TURRET_ROUND.get(), 2), false).isEmpty(), "in at the " + d);
            for (int i = 0; i < in.getSlots(); i++) h.assertTrue(in.extractItem(i, 64, false).isEmpty() && in.extractItem(i, 64, true).isEmpty(), "none out at the " + d);
        }
        h.assertTrue(be.rounds().getStackInSlot(0).getCount() == 12, "all twelve are there");
        IItemHandler in = be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElseThrow(IllegalStateException::new);
        for (Item other : new Item[]{Items.IRON_INGOT, ModItems.ENERGY_ROUND.get()}) h.assertTrue(in.insertItem(1, new ItemStack(other), false).getCount() == 1, "no " + other);
        ItemStack kit = new ItemStack(ModItems.TURRET_ROUND.get());
        CompoundTag mark = new CompoundTag();
        mark.putUUID("Kit", UUID.randomUUID());
        kit.getOrCreateTag().put(BspRaidKits.MARK_TAG, mark);
        h.assertTrue(BspRaidKits.isKitItem(kit) && !in.insertItem(1, kit, false).isEmpty(), "no raid kit's round");
        int left = 0;
        for (int i = 0; i < 8; i++) left += in.insertItem(i, new ItemStack(ModItems.TURRET_ROUND.get(), 64), false).getCount();
        h.assertTrue(left == 12, "it holds 512 and no more: " + left);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void cables_fill_it_and_take_nothing(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        for (Direction d : Direction.values()) {
            IEnergyStorage e = be.getCapability(ForgeCapabilities.ENERGY, d).orElseThrow(IllegalStateException::new);
            h.assertTrue(e.receiveEnergy(1000000, false) == 2000 && e.extractEnergy(100, false) == 0, "2,000 FE at a time at the " + d);
        }
        be.energy().set(99500);
        h.assertTrue(be.energy().receiveEnergy(2000, false) == 500 && be.energy().getEnergyStored() == 100000, "100,000 FE and no more");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_standing_turret_draws_ten_a_tick_and_an_empty_base_none(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        be.energy().set(5000);
        h.startSequence().thenIdle(45).thenExecute(() -> {
            h.assertTrue(be.energy().getEnergyStored() == 5000, "an empty base draws nothing");
            h.assertTrue(be.set(mantis(), player(h)) == null, "a turret on it");
        }).thenIdle(100).thenExecute(() -> {
            int spent = 5000 - be.energy().getEnergyStored();
            h.assertTrue(spent >= 800 && spent <= 1200, "in 100 ticks it drew " + spent);
            be.energy().set(50);
        }).thenIdle(45).thenExecute(() -> h.assertTrue(be.energy().getEnergyStored() == 0, "down to nothing and no further")).thenSucceed();
    }

    // ---- the turret on it

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_turret_is_set_on_it_and_lifted_off_as_it_was(GameTestHelper h) {
        for (Direction facing : Direction.values()) {
            TurretBaseBlockEntity be = base(h, AT, facing, 1);
            ServerPlayer p = player(h);
            be.own(p);
            be.energy().set(7000);
            be.rounds().setStackInSlot(3, new ItemStack(ModItems.TURRET_ROUND.get(), 40));
            ItemStack made = mantis().setHoverName(Component.literal("Greta")), was = made.copy();
            p.setItemInHand(InteractionHand.MAIN_HAND, made);
            h.getBlockState(AT).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(h.absolutePos(AT)), facing, h.absolutePos(AT), false));
            BlockState state = h.getBlockState(AT), body = h.getBlockState(AT.relative(facing));
            h.assertTrue(p.getMainHandItem().isEmpty() && ItemStack.matches(be.turret(), was), "the turret has gone from the hand to the base");
            h.assertTrue(state.getValue(TurretBaseBlock.LIGHT) && body.is(ModBlocks.TURRET_BODY.get()) && body.getValue(TurretBodyBlock.FACING) == facing, "the base has the Mantis's legs and the turret fills the space before it");
            h.assertTrue(TurretBaseBlock.mount(state).equals(TurretMount.of(facing, 1)), "and it points where it did");
            h.assertTrue(state.getCollisionShape(h.getLevel(), h.absolutePos(AT)).bounds().getSize() == 1, "and it is a whole block to walk into");
            h.assertTrue(why(be.set(yoke(), p)).equals("has_turret"), "no second one");
            h.assertTrue(h.getBlockEntity(AT.relative(facing)).getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new).getStackInSlot(3).getCount() == 40, "a pipe at the turret reaches the base");
            h.assertTrue(be.run(TurretBaseBlockEntity.OP_LIFT, p) == null, "lifted off");
            h.assertTrue(p.getInventory().countItem(ModItems.ANTI_PERSONNEL_TURRET.get()) == 1 && p.getInventory().items.stream().anyMatch(s -> ItemStack.matches(s, was)), "the very same turret is in the pack");
            h.assertTrue(be.turret().isEmpty() && !h.getBlockState(AT).getValue(TurretBaseBlock.LIGHT) && h.getBlockState(AT.relative(facing)).isAir(), "the base is empty and looks it");
            h.assertTrue(be.energy().getEnergyStored() == 7000 && be.rounds().getStackInSlot(3).getCount() == 40, "and keeps its charge and rounds");
            h.assertTrue(why(be.run(TurretBaseBlockEntity.OP_LIFT, p)).equals("no_turret") && p.getInventory().countItem(ModItems.ANTI_PERSONNEL_TURRET.get()) == 1, "there is no second to lift");
            be.rounds().setStackInSlot(3, ItemStack.EMPTY);
            h.setBlock(AT, Blocks.AIR);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_turret_that_cannot_stand_is_refused_and_stays_in_the_hand(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        h.assertTrue(h.getBlockState(AT).getCollisionShape(h.getLevel(), h.absolutePos(AT)).bounds().getYsize() < 0.6, "an empty base is low");
        ServerPlayer p = player(h);
        ItemStack two = turret("heavy_turret_chassis"), good = yoke(), kit = yoke();
        h.assertTrue(why(be.set(two, p)).equals("no_build") && two.getCount() == 1, "no turret without a barrel");
        h.assertTrue(why(be.set(new ItemStack(ModItems.ANTI_PERSONNEL_TURRET.get()), p)).equals("no_build"), "nor one with no build");
        CompoundTag mark = new CompoundTag();
        mark.putUUID("Kit", UUID.randomUUID());
        kit.getOrCreateTag().put(BspRaidKits.MARK_TAG, mark);
        h.assertTrue(why(be.set(kit, p)).equals("kit"), "nor a raid kit's");
        h.setBlock(AT.above(), Blocks.STONE);
        h.assertTrue(why(be.set(good, p)).equals("no_room") && good.getCount() == 1, "nor any with a block in its place");
        h.assertBlockPresent(Blocks.STONE, AT.above());
        h.setBlock(AT.above(), Blocks.AIR);
        var cow = h.spawn(net.minecraft.world.entity.EntityType.COW, AT.above());
        h.assertTrue(why(be.set(good, p)).equals("no_room"), "nor with somebody standing there");
        cow.discard();
        h.assertTrue(be.set(good, p) == null && good.isEmpty() && !h.getBlockState(AT).getValue(TurretBaseBlock.LIGHT), "then it stands, on the Yoke's base");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void turn_and_lift_are_pressed_only_in_its_own_open_screen(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer p = player(h);
        be.own(p);
        be.set(yoke(), p);
        BlockPos abs = h.absolutePos(AT);
        TurretBaseActionPacket turn = new TurretBaseActionPacket(abs, TurretBaseBlockEntity.OP_TURN);
        turn.apply(p);
        h.assertTrue(TurretBaseBlock.mount(h.getBlockState(AT)).front() == Direction.SOUTH, "nothing without the screen");
        p.containerMenu = new TurretBaseMenu(1, p.getInventory(), be);
        new TurretBaseActionPacket(abs.above(5), TurretBaseBlockEntity.OP_TURN).apply(p);
        h.assertTrue(TurretBaseBlock.mount(h.getBlockState(AT)).front() == Direction.SOUTH, "nor for another place");
        for (Direction want : new Direction[]{Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH}) {
            turn.apply(p);
            h.assertTrue(TurretBaseBlock.mount(h.getBlockState(AT)).front() == want && !be.turret().isEmpty() && h.getBlockState(AT.above()).is(ModBlocks.TURRET_BODY.get()), "a quarter turn, to the " + want);
        }
        p.setPos(p.getX() + 40, p.getY(), p.getZ());
        turn.apply(p);
        h.assertTrue(TurretBaseBlock.mount(h.getBlockState(AT)).front() == Direction.SOUTH, "nor from far away");
        p.containerMenu = p.inventoryMenu;
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void turned_its_barrels_point_where_they_did(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer p = player(h);
        be.own(p);
        be.set(yoke(), p);
        Vec3 was = com.mrgregles.bsp_weapons.turret.TurretAim.way(be.mount(), be.gun().pose());
        h.assertTrue(be.run(TurretBaseBlockEntity.OP_TURN, p) == null, "turned");
        Vec3 now = com.mrgregles.bsp_weapons.turret.TurretAim.way(be.mount(), be.gun().pose());
        h.assertTrue(be.mount().front() == Direction.WEST && was.dot(now) > 0.999, "its front has turned, its barrels swing at their own speed: " + was + ", " + now);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void rounds_put_in_by_a_shift_click_are_saved(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer p = player(h);
        be.own(p);
        be.rounds().setStackInSlot(0, new ItemStack(ModItems.TURRET_ROUND.get(), 10));
        p.getInventory().setItem(9, new ItemStack(ModItems.TURRET_ROUND.get(), 5));
        TurretBaseMenu menu = new TurretBaseMenu(1, p.getInventory(), be);
        var chunk = h.getLevel().getChunkAt(be.getBlockPos());
        chunk.setUnsaved(false);
        menu.quickMoveStack(p, TurretBaseBlockEntity.RACK);
        h.assertTrue(be.rounds().getStackInSlot(0).getCount() == 15 && chunk.isUnsaved(), "onto a stack that was there, and the world knows it has changed");
        h.succeed();
    }

    // ---- whose it is

    @GameTest(template = EMPTY, batch = BATCH)
    public void only_its_owner_and_their_team_may_use_it(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer owner = player(h), mate = player(h), other = player(h), admin = player(h);
        TestPlayers.setMode(admin, GameType.CREATIVE);
        h.assertTrue(be.mayUse(other), "one nobody placed is anyone's");
        be.own(owner);
        team(owner, mate);
        h.assertTrue(be.mayUse(owner) && be.mayUse(mate) && be.mayUse(admin) && !be.mayUse(other), "the owner, their team and an admin in creative, and no one else");
        TurretBaseMenu open = new TurretBaseMenu(1, other.getInventory(), be);
        h.assertFalse(open.stillValid(other), "a stranger's screen closes at once");
        h.assertTrue(new TurretBaseMenu(1, mate.getInventory(), be).stillValid(mate), "a team mate's stays");
        ItemStack theirs = yoke();
        other.setItemInHand(InteractionHand.MAIN_HAND, theirs);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(AT)), Direction.UP, h.absolutePos(AT), false);
        h.getBlockState(AT).use(h.getLevel(), other, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(be.turret().isEmpty() && theirs.getCount() == 1, "a stranger sets no turret on it");
        be.set(yoke(), mate);
        for (int op : new int[]{TurretBaseBlockEntity.OP_TURN, TurretBaseBlockEntity.OP_LIFT}) h.assertTrue(why(be.run(op, other)).equals("not_yours"), "and neither turns nor lifts one");
        h.assertFalse(be.turret().isEmpty(), "it still stands");
        h.assertTrue(be.run(TurretBaseBlockEntity.OP_LIFT, mate) == null, "a team mate lifts it");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_base_blast", timeoutTicks = 500) // by itself: its blast reaches past its own space
    public void a_stranger_cannot_mine_it_while_its_turret_stands(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer owner = player(h), other = player(h);
        be.own(owner);
        for (ServerPlayer p : new ServerPlayer[]{owner, other}) p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        be.set(yoke(), owner);
        BlockPos abs = h.absolutePos(AT);
        Level level = h.getLevel();
        for (BlockPos at : new BlockPos[]{abs, abs.above()}) {
            BlockState s = level.getBlockState(at);
            h.assertTrue(s.getDestroyProgress(other, level, at) == 0 && s.getDestroyProgress(owner, level, at) > 0, "no headway for a stranger on " + s);
            h.assertFalse(other.gameMode.destroyBlock(at), "nor when something breaks it for them");
            BlockDamage.hit(h.getLevel(), at, 1e6, other);
            BlockDamage.hit(h.getLevel(), at, 1e6, owner);
            h.assertTrue(level.getBlockState(at).is(s.getBlock()) && !be.turret().isEmpty(), "nor does shooting it as a block break it, the owner's shot neither");
        }
        level.explode(null, abs.getX() + 0.5, abs.getY() + 2.5, abs.getZ() + 0.5, 6, Level.ExplosionInteraction.TNT);
        level.explode(null, abs.getX() + 2, abs.getY() + 0.3, abs.getZ() + 0.5, 6, Level.ExplosionInteraction.TNT);
        h.assertTrue(level.getBlockState(abs).is(ModBlocks.TURRET_BASE.get()) && level.getBlockState(abs.above()).is(ModBlocks.TURRET_BODY.get()), "nor by any blast");
        long blast = level.getGameTime();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().fight() == 0, "ten seconds without a hit, " + be.health().fight() + " ticks to go")).thenExecute(() -> { // something wild may have shot it since
            h.assertTrue(level.getGameTime() - blast >= 200, "no turret is lifted off within ten seconds of a blast");
            Component no = be.run(TurretBaseBlockEntity.OP_LIFT, owner);
            h.assertTrue(no == null, "the owner lifts it: " + no + ", " + be.health().calm() + " ticks after the last hit");
            h.assertTrue(level.getBlockState(abs).getDestroyProgress(other, level, abs) > 0 && other.gameMode.destroyBlock(abs), "an empty base is mined like any machine");
            sweep(h);
            h.succeed();
        });
    }

    // ---- a break, a save, an EMP

    @GameTest(template = EMPTY, batch = BATCH)
    public void mined_it_drops_itself_its_turret_and_its_rounds_once(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer owner = player(h);
        be.own(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND, yoke());
        be.set(owner.getMainHandItem(), owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        be.rounds().setStackInSlot(0, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
        be.rounds().setStackInSlot(5, new ItemStack(ModItems.TURRET_ROUND.get(), 7));
        h.assertTrue(owner.gameMode.destroyBlock(h.absolutePos(AT)), "the owner mines it, turret and all");
        h.assertTrue(h.getBlockState(AT).isAir() && h.getBlockState(AT.above()).isAir(), "both halves are gone");
        h.runAfterDelay(20, () -> {
            h.assertTrue(lying(h, ModItems.TURRET_BASE.get()) == 1 && lying(h, ModItems.ANTI_PERSONNEL_TURRET.get()) == 1 && lying(h, ModItems.TURRET_ROUND.get()) == 71,
                    "on the ground: " + lying(h, ModItems.TURRET_BASE.get()) + " base, " + lying(h, ModItems.ANTI_PERSONNEL_TURRET.get()) + " turret, " + lying(h, ModItems.TURRET_ROUND.get()) + " rounds");
            sweep(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_upper_half_mined_the_turret_falls_off_and_the_base_stays(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer owner = player(h);
        be.own(owner);
        be.set(mantis(), owner);
        be.energy().set(3000);
        be.rounds().setStackInSlot(0, new ItemStack(ModItems.TURRET_ROUND.get(), 9));
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        h.assertTrue(owner.gameMode.destroyBlock(h.absolutePos(AT.above())), "mined");
        h.assertTrue(be.turret().isEmpty() && h.getBlockState(AT).is(ModBlocks.TURRET_BASE.get()) && !h.getBlockState(AT).getValue(TurretBaseBlock.LIGHT), "the base stays, empty");
        h.assertTrue(be.rounds().getStackInSlot(0).getCount() == 9 && be.energy().getEnergyStored() == 3000, "with what it held");
        h.runAfterDelay(20, () -> {
            h.assertTrue(lying(h, ModItems.ANTI_PERSONNEL_TURRET.get()) == 1 && lying(h, ModItems.TURRET_BASE.get()) == 0, "and one turret lies there");
            sweep(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void replaced_by_a_command_it_drops_nothing(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        be.set(yoke(), player(h));
        be.rounds().setStackInSlot(0, new ItemStack(ModItems.TURRET_ROUND.get(), 9));
        ((net.minecraft.world.Clearable) h.getBlockEntity(AT.above())).clearContent();
        h.setBlock(AT.above(), Blocks.AIR);
        h.assertFalse(be.turret().isEmpty(), "its upper half taken alone leaves the base to its own turn");
        be.clearContent();
        h.setBlock(AT, Blocks.AIR);
        h.runAfterDelay(20, () -> {
            h.assertTrue(lying(h, ModItems.ANTI_PERSONNEL_TURRET.get()) == 0 && lying(h, ModItems.TURRET_ROUND.get()) == 0, "nothing is doubled");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_save_keeps_everything_and_a_client_hears_all_but_the_rounds(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        ServerPlayer owner = player(h);
        be.own(owner);
        be.set(mantis(), owner);
        be.energy().set(43210);
        be.rounds().setStackInSlot(6, new ItemStack(ModItems.TURRET_ROUND.get(), 33));
        TurretBaseBlockEntity back = new TurretBaseBlockEntity(be.getBlockPos(), be.getBlockState());
        back.load(be.saveWithoutMetadata());
        h.assertTrue(ItemStack.matches(back.turret(), be.turret()) && back.energy().getEnergyStored() == 43210 && back.rounds().getStackInSlot(6).getCount() == 33 && owner.getUUID().equals(back.owner()) && back.ownerName().equals(be.ownerName()), "all of it comes back");
        CompoundTag heard = be.getUpdateTag();
        h.assertTrue(heard.contains("Turret") && heard.getInt("Energy") == 43210 && !heard.contains("Rounds"), "a client's share: " + heard.getAllKeys());
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void an_emp_stops_it_as_one_machine(GameTestHelper h) {
        TurretBaseBlockEntity be = base(h);
        be.set(mantis(), player(h));
        be.energy().set(50000);
        h.assertTrue(EmpMachines.isMachine(be) && !EmpMachines.isMachine(h.getBlockEntity(AT.above())), "the base is the machine, its turret no second one");
        h.assertTrue(EmpMachines.drain(be, 0.25) && be.energy().getEnergyStored() == 37500, "it loses a share of its charge: " + be.energy().getEnergyStored());
        EmpStops.stop(h.getLevel(), h.absolutePos(AT), 60);
        h.assertTrue(be.stopped() && be.getUpdateTag().getInt("Stopped") == 60, "and is held");
        h.startSequence().thenIdle(50).thenExecute(() -> h.assertTrue(be.energy().getEnergyStored() == 37500, "a held turret draws nothing")).thenIdle(50)
                .thenExecute(() -> h.assertTrue(be.energy().getEnergyStored() < 37500 && !be.stopped(), "and goes on afterwards")).thenSucceed();
    }

    // ---- what it can hit

    @GameTest(template = EMPTY, batch = BATCH)
    public void without_a_drive_it_covers_the_half_before_it(GameTestHelper h) {
        for (Direction facing : Direction.values()) for (int turn = 0; turn < 4; turn++) {
            TurretMount m = TurretMount.of(facing, turn);
            Vec3 up = Vec3.atLowerCornerOf(facing.getNormal()), ahead = Vec3.atLowerCornerOf(m.front().getNormal()), side = up.cross(ahead);
            h.assertTrue(m.reaches(ahead, false) && m.reaches(side, false) && m.reaches(side.reverse(), false) && m.reaches(up, false) && m.reaches(ahead.add(side).add(up), false), m + ": ahead, both sides and up");
            h.assertTrue(!m.reaches(ahead.reverse(), false) && !m.reaches(side.subtract(ahead.scale(0.2)), false), m + ": a blind side behind it");
            h.assertTrue(m.reaches(ahead.reverse(), true) && m.reaches(side.subtract(ahead), true), m + ": all round with a Drive");
            h.assertTrue(!m.reaches(up.reverse(), true) && !m.reaches(ahead.subtract(up), true), m + ": never down through what it stands on");
        }
        TurretSheet plain = TurretItem.specOf(yoke()) == null ? null : com.mrgregles.bsp_weapons.turret.TurretCalculator.compute(TurretItem.specOf(yoke()));
        TurretSheet drive = com.mrgregles.bsp_weapons.turret.TurretCalculator.compute(TurretItem.specOf(turret("heavy_turret_chassis", "turret_autocannon_barrel", "turret_drive")));
        h.assertTrue(plain != null && !plain.fullCircle() && drive.fullCircle(), "the Drive is what opens the circle");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_map_shows_walls_the_blind_side_and_what_is_behind_a_wall(GameTestHelper h) {
        for (BlockPos at : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(8, 2, 8))) h.setBlock(at.immutable(), Blocks.STONE);
        TurretBaseBlockEntity be = base(h); // its front to the south
        for (int y = 3; y < 6; y++) h.setBlock(new BlockPos(4, y, 6), Blocks.STONE);
        FieldOfFire none = FieldOfFire.of(be.getBlockPos(), be.mount(), null, null);
        BlockPos open = h.absolutePos(new BlockPos(6, 3, 6)), wall = h.absolutePos(new BlockPos(4, 3, 6)), hidden = h.absolutePos(new BlockPos(4, 3, 8)), behind = h.absolutePos(new BlockPos(4, 3, 2));
        h.assertTrue(none.look(h.getLevel(), open.getX(), open.getZ()) == FieldOfFire.SAFE && none.look(h.getLevel(), wall.getX(), wall.getZ()) == FieldOfFire.WALL, "an empty base hits nothing");
        be.set(yoke(), player(h));
        FieldOfFire f = FieldOfFire.of(be.getBlockPos(), be.mount(), TurretItem.specOf(be.turret()), be.sheet());
        h.assertTrue(f.look(h.getLevel(), open.getX(), open.getZ()) == FieldOfFire.HIT, "open ground before it");
        h.assertTrue(f.look(h.getLevel(), wall.getX(), wall.getZ()) == FieldOfFire.WALL, "a wall");
        h.assertTrue(f.look(h.getLevel(), hidden.getX(), hidden.getZ()) == FieldOfFire.SAFE, "ground behind the wall");
        h.assertTrue(f.look(h.getLevel(), behind.getX(), behind.getZ()) == FieldOfFire.SAFE, "its blind side");
        FieldOfFire round = new FieldOfFire(f.base(), f.mount(), f.eye(), f.range(), true), brief = new FieldOfFire(f.base(), f.mount(), f.eye(), 2, false);
        h.assertTrue(round.look(h.getLevel(), behind.getX(), behind.getZ()) == FieldOfFire.HIT && brief.look(h.getLevel(), open.getX(), open.getZ()) == FieldOfFire.SAFE, "a Drive opens the blind side, and nothing is hit past its range");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void how_long_it_keeps_firing_goes_by_what_runs_out_first(GameTestHelper h) {
        TurretSheet laser = com.mrgregles.bsp_weapons.turret.TurretCalculator.compute(TurretItem.specOf(mantis())), cannon = com.mrgregles.bsp_weapons.turret.TurretCalculator.compute(TurretItem.specOf(yoke()));
        double rate = laser.get(com.mrgregles.bsp_weapons.parts.Stat.FIRE_RATE);
        h.assertTrue(TurretBaseBlockEntity.lasts(laser, 100000, 0) == (int) (100000 / laser.energy() / rate), "a laser goes by its charge alone: " + TurretBaseBlockEntity.lasts(laser, 100000, 0));
        int full = TurretBaseBlockEntity.lasts(cannon, 100000, 512), few = TurretBaseBlockEntity.lasts(cannon, 100000, 16);
        h.assertTrue(few < full && few == (int) (16 / cannon.rounds() / cannon.get(com.mrgregles.bsp_weapons.parts.Stat.FIRE_RATE)), "a cannon by its rounds too: " + few + " of " + full);
        h.assertTrue(TurretBaseBlockEntity.lasts(cannon, 0, 512) == 0 && TurretBaseBlockEntity.lasts(cannon, 100000, 0) == 0, "and not at all without either");
        h.succeed();
    }
}
