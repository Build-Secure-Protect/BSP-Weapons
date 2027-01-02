package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.weapon.SiegeShellEntity;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.FieldOfFire;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.ShellPath;
import com.mrgregles.bsp_weapons.turret.TotemWatch;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretHits;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** WP-23b: a Siege turret in the largest hidden base. What goes in, whom it opens for and how fast (D928, D929), how it aims from a ceiling (D932), and its place at a totem. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class HiddenSiegeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "hidden_siege", TOTEM = "hidden_siege_totem";
    /** Its lowest corner in a floor and its highest in a ceiling, at one end of the room. */
    private static final BlockPos AT = new BlockPos(1, 2, 2), HIGH = new BlockPos(1, 8, 2);
    private static final String D = "dreadnought_chassis", T = "beam_chassis", SHELLS = "siege_barrel", BEAM = "beam_barrel";
    private static final int OPENS = HiddenBaseBlockEntity.SIEGE_SLOWEST, FELT = HiddenBaseBlockEntity.FEELS + 2;
    private static boolean pvp;
    private static int limit;

    @BeforeBatch(batch = BATCH)
    public static void a(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
    }

    @AfterBatch(batch = BATCH)
    public static void b(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @BeforeBatch(batch = TOTEM)
    public static void c(ServerLevel level) {
        a(level);
        limit = WeaponsConfig.TURRETS_PER_TOTEM.get();
        WeaponsConfig.TURRETS_PER_TOTEM.set(0);
    }

    @AfterBatch(batch = TOTEM)
    public static void d(ServerLevel level) {
        b(level);
        WeaponsConfig.TURRETS_PER_TOTEM.set(limit);
    }

    // ---- what the tests are made of

    private static ServerPlayer owner(GameTestHelper h) {
        return TurretAiGameTests.player(h, 8.5, 2, 11.5);
    }

    private static HiddenBaseBlockEntity empty(GameTestHelper h, Direction facing, ServerPlayer owner) {
        HiddenBaseBlock block = HiddenBaseGameTests.siege();
        BlockPos at = h.absolutePos(facing == Direction.UP ? AT : HIGH);
        BlockState state = block.defaultBlockState().setValue(HiddenBaseBlock.FACING, facing);
        // its spaces may run either way from its own: shifted so that it lies in this end of the room
        int minX = 99, minZ = 99;
        for (int i = 0; i < block.cells(); i++) {
            BlockPos c = block.cell(BlockPos.ZERO, facing, i);
            minX = Math.min(minX, c.getX());
            minZ = Math.min(minZ, c.getZ());
        }
        at = at.offset(-minX, 0, -minZ);
        h.getLevel().setBlock(at, state, 3);
        block.setPlacedBy(h.getLevel(), at, state, owner, ItemStack.EMPTY);
        HiddenBaseBlockEntity be = HiddenBaseBlock.of(h.getLevel(), at);
        be.energy().set(500000);
        return be;
    }

    private static HiddenBaseBlockEntity hidden(GameTestHelper h, Direction facing, ServerPlayer owner, String... parts) {
        HiddenBaseBlockEntity be = empty(h, facing, owner);
        Component no = be.set(SiegeShellGameTests.turret(parts), owner);
        h.assertTrue(no == null, "the turret goes in: " + (no == null ? "" : no.getString()));
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().insertItem(i, new ItemStack(ModItems.SIEGE_SHELL.get(), 16), false);
        return be;
    }

    private static TurretAiBlockEntity mobs(GameTestHelper h, HiddenBaseBlockEntity be, ServerPlayer p) {
        BlockPos back = be.getBlockPos().relative(be.mount().facing().getOpposite());
        TurretAiBlockEntity ai = TurretAiGameTests.ai(h, back.subtract(h.absolutePos(BlockPos.ZERO)), p);
        ai.orders().mode(TurretOrders.MOBS);
        ai.orders().shootAllHostile();
        return ai;
    }

    private static Zombie foe(GameTestHelper h, double x, double y, double z) {
        Zombie foe = TurretAiGameTests.mob(h, EntityType.ZOMBIE, x, z, 5000);
        foe.setPos(h.absoluteVec(new Vec3(x, y, z)));
        return foe;
    }

    private static void knock(GameTestHelper h, HiddenBaseBlockEntity be) {
        TurretHits.shot(h.getLevel(), be.getBlockPos(), 0.001, be.middle(), new Vec3(0, -1, 0), null);
    }

    private static int bodies(GameTestHelper h, HiddenBaseBlockEntity be) {
        return (int) be.bodies().stream().filter(at -> h.getLevel().getBlockState(at).is(ModBlocks.TURRET_BODY.get())).count();
    }

    private static void end(GameTestHelper h, HiddenBaseBlockEntity be, ServerPlayer... players) {
        for (ServerPlayer p : players) Gunners.letGo(p);
        TurretAiGameTests.gone(players);
        h.getLevel().getEntitiesOfClass(SiegeShellEntity.class, new AABB(be.getBlockPos()).inflate(40)).forEach(SiegeShellEntity::discard);
        TestPlayers.removeMobs(h);
        h.getLevel().removeBlock(be.getBlockPos(), false);
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.02;
    }

    // ---- what goes in

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_takes_a_siege_turret_alone_and_only_what_that_fires(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = empty(h, Direction.UP, p);
            BlockPos side = be.getBlockPos();
            ItemStack yoke = TurretAiGameTests.yoke(), shells = new ItemStack(ModItems.SIEGE_SHELL.get(), 16), rounds = new ItemStack(ModItems.TURRET_ROUND.get(), 8);
            HiddenBaseGameTests.click(h, p, side, Direction.WEST, yoke, false);
            h.assertTrue(yoke.getCount() == 1 && be.turret().isEmpty(), "an Anti-Personnel Turret does not go in");
            HiddenBaseGameTests.click(h, p, side, Direction.WEST, shells, false);
            h.assertTrue(shells.getCount() == 16 && be.roundsLeft() == 0, "no shells before its turret");
            var pipe = h.getLevel().getBlockEntity(side).getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).resolve().orElseThrow();
            h.assertTrue(pipe.insertItem(0, new ItemStack(ModItems.SIEGE_SHELL.get()), false).getCount() == 1, "nor by a pipe");
            ItemStack siege = SiegeShellGameTests.turret(D, SHELLS);
            HiddenBaseGameTests.click(h, p, side, Direction.WEST, siege, false);
            h.assertTrue(siege.isEmpty() && !be.turret().isEmpty(), "a Siege Turret goes in by a click");
            HiddenBaseGameTests.click(h, p, side, Direction.WEST, rounds, false);
            h.assertTrue(rounds.getCount() == 8 && be.roundsLeft() == 0, "Turret Rounds do not: it does not fire them");
            HiddenBaseGameTests.click(h, p, side, Direction.WEST, shells, false);
            h.assertTrue(shells.isEmpty() && be.roundsLeft() == 16, "its shells do: " + be.roundsLeft());
            h.assertTrue(pipe.insertItem(1, new ItemStack(ModItems.SIEGE_SHELL.get()), false).isEmpty() && pipe.insertItem(1, new ItemStack(ModItems.TURRET_ROUND.get()), false).getCount() == 1, "and by a pipe, and nothing else");
            HiddenBaseGameTests.click(h, p, side, Direction.WEST, ItemStack.EMPTY, false);
            h.assertTrue(p.containerMenu == p.inventoryMenu, "it has no screen yet");
            end(h, be);
            HiddenBaseBlockEntity beams = hidden(h, Direction.UP, p, T, BEAM);
            h.assertTrue(beams.roundsLeft() == 0, "one that burns a beam takes no shells");
            end(h, beams);
            HiddenBaseGameTests.stand(h, HiddenBaseGameTests.large(), AT, p);
            HiddenBaseBlockEntity small = (HiddenBaseBlockEntity) h.getBlockEntity(AT);
            ItemStack again = SiegeShellGameTests.turret(D, SHELLS);
            h.assertTrue(small.set(again, p) != null && again.getCount() == 1 && small.turret().isEmpty(), "and no smaller base takes a Siege Turret");
            end(h, small);
            h.succeed();
        });
    }

    // ---- opening

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void each_upgrade_takes_a_second_off_eight_or_adds_sixteen_blocks_to_thirty_two(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, SHELLS);
            h.assertTrue(be.opensIn() == 160 && be.range() == 32, "with none: " + be.opensIn() + ", " + be.range());
            for (int i = 0; i < 4; i++) {
                be.upgrades().setStackInSlot(i, new ItemStack(ModItems.DEPLOYMENT_UPGRADE.get()));
                h.assertTrue(be.opensIn() == 140 - 20 * i, (i + 1) + " take it down to " + be.opensIn());
            }
            for (int i = 0; i < 2; i++) {
                be.upgrades().setStackInSlot(4 + i, new ItemStack(ModItems.DETECTION_UPGRADE.get()));
                h.assertTrue(be.range() == 48 + 16 * i, (i + 1) + " take it out to " + be.range());
            }
            be.run(HiddenBaseBlockEntity.OP_RANGE + 50, p);
            h.assertTrue(be.range() == 50, "it can be told to sense less far: " + be.range());
            HiddenBaseBlockEntity again = new HiddenBaseBlockEntity(be.getBlockPos(), be.getBlockState());
            again.load(be.saveWithoutMetadata());
            h.assertTrue(again.range() == 50, "and keeps to it: " + again.range());
            be.run(HiddenBaseBlockEntity.OP_RANGE + 65, p);
            h.assertTrue(be.range() == 50, "further than it reaches it cannot be told");
            end(h, be);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public void it_opens_in_eight_seconds_for_one_it_can_shoot_fires_at_once_and_shuts(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, SHELLS);
            mobs(h, be, p);
            Zombie foe = foe(h, 14.5, 5, 4.5);
            int had = be.roundsLeft();
            h.startSequence().thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.mind().ready() && be.shut(), "for one eleven blocks off, whom it could not shoot, it stays shut");
                for (int y = 2; y < 9; y++) for (int z = 1; z < 13; z++) h.setBlock(new BlockPos(12, y, z), Blocks.STONE);
                foe.setPos(h.absoluteVec(new Vec3(19.2, 5, 11.5)));
            }).thenIdle(FELT).thenExecute(() -> h.assertTrue(!be.shut(), "for one seventeen blocks off, behind a wall, it opens")).thenIdle(OPENS - FELT - 2).thenExecute(() -> {
                h.assertTrue(!be.raised() && bodies(h, be) == 0, "eight seconds it takes, not less: " + be.open(1));
                for (int y = 2; y < 9; y++) for (int z = 1; z < 13; z++) h.setBlock(new BlockPos(12, y, z), Blocks.AIR);
            }).thenIdle(FELT + 4).thenExecute(() -> h.assertTrue(be.raised() && bodies(h, be) == 18, "then it is up, three by three and two high: " + bodies(h, be)))
                    .thenIdle(110).thenExecute(() -> {
                        h.assertTrue(be.roundsLeft() < had && TurretAiGameTests.lost(foe) > 0, "and fires without ten seconds of unfolding first: " + (had - be.roundsLeft()) + ", " + TurretAiGameTests.lost(foe));
                        foe.discard();
                    }).thenIdle(HiddenBaseBlockEntity.STAYS + 25).thenExecute(() -> h.assertTrue(!be.raised() && !be.shut() && bodies(h, be) == 0, "five seconds after the last of them it sinks"))
                    .thenIdle(OPENS).thenExecute(() -> {
                        h.assertTrue(be.shut() && !be.turret().isEmpty(), "and is shut");
                        end(h, be);
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void without_shells_it_stays_shut(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, SHELLS);
            for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, ItemStack.EMPTY);
            mobs(h, be, p);
            foe(h, 19.2, 5, 11.5);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                h.assertTrue(be.shut() && !be.mind().ready(), "with nothing to fire it does not open");
                be.rounds().insertItem(0, new ItemStack(ModItems.SIEGE_SHELL.get(), 4), false);
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(!be.shut(), "with shells it does");
                end(h, be);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void any_block_before_its_doors_or_where_its_turret_comes_keeps_it_shut(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, SHELLS);
            h.assertTrue(!be.blocked(), "nothing is in its way");
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 3; y < 6; y++) {
                h.setBlock(AT.offset(x, y, z), Blocks.STONE_SLAB);
                boolean middle = x > 0 && x < 4 && z > 0 && z < 4;
                h.assertTrue(be.blocked() == (y == 3 || y == 4 && middle), "a slab " + x + ", " + y + ", " + z + (be.blocked() ? " keeps" : " does not keep") + " it shut");
                h.setBlock(AT.offset(x, y, z), Blocks.AIR);
            }
            end(h, be);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void up_it_fills_its_turrets_space_in_a_floor(GameTestHelper h) {
        up(h, Direction.UP);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void up_it_fills_its_turrets_space_in_a_ceiling(GameTestHelper h) {
        up(h, Direction.DOWN);
    }

    private static void up(GameTestHelper h, Direction facing) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            Level level = h.getLevel();
            HiddenBaseBlockEntity be = hidden(h, facing, p, D, SHELLS, SHELLS);
            Zombie on = foe(h, 2.6, 5, 4.5);
            on.setPos(be.middle().add(0.9, facing == Direction.UP ? 1.5 : -1.5 - on.getBbHeight(), 0));
            double stood = on.getY();
            knock(h, be);
            h.startSequence().thenIdle(OPENS + 5).thenExecute(() -> {
                h.assertTrue(be.raised() && bodies(h, be) == 18, "it is up: " + bodies(h, be));
                if (facing == Direction.UP) h.assertTrue(on.getY() - stood > 1.9, "whoever stood at the side of its doors is lifted onto it: " + (on.getY() - stood));
                AABB whole = null;
                double volume = 0;
                for (BlockPos at : be.bodies()) {
                    AABB box = level.getBlockState(at).getShape(level, at, CollisionContext.empty()).bounds().move(at);
                    volume += box.getXsize() * box.getYsize() * box.getZsize();
                    whole = whole == null ? box : whole.minmax(box);
                    h.assertTrue(TurretHits.at(level, at) == be, "each of its blocks is the turret");
                }
                double high = 1 + 15 / 16.0;
                h.assertTrue(near(volume, 9 * high) && near(whole.getXsize(), 3) && near(whole.getYsize(), high), "it is as large as a Siege Turret: " + whole);
                h.assertTrue(whole.getCenter().distanceTo(be.stand().add(0, facing.getStepY() * (high / 2 - 0.5), 0)) < 0.01, "in the middle before its doors");
                TurretSpec spec = TurretItem.specOf(be.turret());
                Vec3 mouth = ShellPath.mouth(be.stand(), be.mount(), spec, new TurretAim.Pose(0, 0)), heart = be.stand();
                h.assertTrue(FieldOfFire.first(level, heart, mouth, be.getBlockPos(), be.getBlockPos()) == null, "nothing of its own is in its shots' way");
                h.assertTrue(FieldOfFire.first(level, mouth, heart, BlockPos.ZERO, BlockPos.ZERO) != null, "but it is in everyone else's");
                end(h, be);
                h.assertTrue(bodies(h, be) == 0, "broken, it leaves nothing of its turret standing");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void shut_a_hit_does_half_and_a_raider_mines_nothing_of_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = TurretAiGameTests.player(h, 7.5, 2, 4.5);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, SHELLS);
            double all = be.sheet().get(Stat.HEALTH), had = be.health().left();
            BlockPos far = be.spaces().get(74);
            TurretHits.shot(h.getLevel(), far, 20, Vec3.atCenterOf(far), new Vec3(-1, 0, 0), raider);
            h.assertTrue(near((had - be.health().left()) * all, 10), "half of twenty: " + (had - be.health().left()) * all);
            raider.gameMode.destroyBlock(far);
            h.assertTrue(HiddenBaseGameTests.whole(h.getLevel(), HiddenBaseGameTests.siege(), be.getBlockPos(), Direction.UP), "a raider takes no block of it");
            h.startSequence().thenIdle(5).thenExecute(() -> {
                h.assertTrue(!be.shut(), "the hit opens it");
                end(h, be);
            }).thenSucceed();
        });
    }

    // ---- from a ceiling

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_hanging_one_aims_forty_five_degrees_down_and_five_up(GameTestHelper h) {
        TurretSpec spec = TurretItem.specOf(SiegeShellGameTests.turret(D, SHELLS, SHELLS, SHELLS));
        double speed = ShellPath.speed(96);
        int reached = 0;
        for (Direction facing : new Direction[]{Direction.UP, Direction.DOWN}) for (Direction front : Direction.Plane.HORIZONTAL) {
            TurretMount mount = new TurretMount(facing, front);
            Vec3 stand = new Vec3(0.5, 100.5, 0.5);
            int sign = facing == Direction.UP ? 1 : -1;
            for (double up : new double[]{-45, -30, -5, 0, 5, 30, 45}) {
                Vec3 way = TurretAim.way(mount, ShellPath.held(new TurretAim.Pose(0.4, Math.toRadians(up) * sign)));
                double got = Math.toDegrees(Math.asin(way.normalize().y)), want = facing == Direction.UP ? Math.max(-5, up) : Math.min(5, up);
                h.assertTrue(near(got, want), facing + " told " + up + " its barrels point " + got);
            }
            for (int far = 18; far <= 66; far += 12) for (int down = -24; down <= 24; down += 4) for (double round : new double[]{0.3, 2, 4.4}) {
                Vec3 mark = stand.add(Math.cos(round) * far, down, Math.sin(round) * far);
                ShellPath.Lay lay = ShellPath.onto(stand, mount, spec, speed, mark, new TurretAim.Pose(0, 0));
                if (lay == null) continue;
                reached++;
                h.assertTrue(lay.pose().up() >= ShellPath.LOWEST && lay.pose().up() <= ShellPath.HIGHEST, "within its limits");
                Vec3 at = ShellPath.mouth(stand, mount, spec, lay.pose()), go = ShellPath.thrown(TurretAim.way(mount, lay.pose()), speed);
                double nearest = 99;
                for (int i = 0; i < 200; i++, at = at.add(go), go = ShellPath.fall(go)) {
                    double along = Math.max(0, Math.min(1, mark.subtract(at).dot(go) / go.lengthSqr()));
                    nearest = Math.min(nearest, at.add(go.scale(along)).distanceTo(mark));
                }
                h.assertTrue(nearest < 0.3, facing + ", front " + front + ": a shell for " + far + " off and " + down + " up comes within " + nearest);
            }
            h.assertTrue(ShellPath.onto(stand, mount, spec, speed, stand.add(30, -12 * sign, 0), new TurretAim.Pose(0, 0)) == null, facing + " cannot point that far back over its own foot");
            h.assertTrue(ShellPath.onto(stand, mount, spec, speed, stand.add(30, 12 * sign, 0), new TurretAim.Pose(0, 0)) != null, facing + " reaches well out on its own side");
        }
        h.assertTrue(reached > 300, "many of them are in reach: " + reached);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public void in_a_ceiling_it_opens_and_shells_whoever_is_below(GameTestHelper h) {
        ceiling(h, D, SHELLS);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public void in_a_ceiling_it_burns_whoever_is_below(GameTestHelper h) {
        ceiling(h, T, BEAM, BEAM, BEAM);
    }

    private static void ceiling(GameTestHelper h, String... parts) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, Direction.DOWN, p, parts);
            mobs(h, be, p);
            Zombie foe = foe(h, 19.2, 2, 11.5);
            h.startSequence().thenIdle(OPENS + 50).thenExecute(() -> h.assertTrue(be.raised() && be.mind().target() == foe, "it is down and has whom it sees: " + be.raised() + ", " + be.mind().target()))
                    .thenWaitUntil(() -> h.assertTrue(TurretAiGameTests.lost(foe) > 0, "it hits: " + be.gun().pose())).thenExecute(() -> {
                        h.assertTrue(be.gun().pose().up() > 0, "its barrels tip away from the ceiling");
                        end(h, be);
                    }).thenSucceed();
        });
    }

    // ---- who commands it, and its place at a totem

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public void its_side_fires_it_by_hand_from_any_of_its_eighteen_blocks_and_it_stays_up(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, SHELLS);
            knock(h, be);
            h.startSequence().thenIdle(OPENS + 5).thenExecute(() -> {
                p.setPos(h.absoluteVec(new Vec3(7, 2, 4.5)));
                for (BlockPos at : be.bodies()) {
                    HiddenBaseGameTests.click(h, p, at, Direction.EAST, ItemStack.EMPTY, false);
                    h.assertTrue(Gunners.base(p) == be, "a click on " + at + " gives its controls");
                    Gunners.letGo(p);
                }
                HiddenBaseGameTests.click(h, p, be.bodies().get(0), Direction.EAST, ItemStack.EMPTY, false);
            }).thenIdle(HiddenBaseBlockEntity.STAYS + 20).thenExecute(() -> {
                h.assertTrue(be.raised() && Gunners.base(p) == be, "it stays up while someone fires it");
                Gunners.letGo(p);
            }).thenIdle(HiddenBaseBlockEntity.STAYS + 5).thenExecute(() -> {
                h.assertTrue(!be.raised(), "and sinks once they let go");
                end(h, be);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 600)
    public void it_takes_one_of_a_totems_places_and_opens_for_no_thief_without_one(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), thief = TurretAiGameTests.raider(h, 19.2, 2, 11.5);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, BEAM);
            TurretAiGameTests.ai(h, AT.below(), p);
            BlockPos at = new BlockPos(18, 2, 9);
            BspCore.Totem totem = TurretAiGameTests.totem(h, at, p);
            h.startSequence().thenIdle(60).thenExecute(() -> {
                h.assertTrue(be.mind().ready() && be.shut(), "with no place at the totem it stays shut for its thief");
                WeaponsConfig.TURRETS_PER_TOTEM.set(1);
            }).thenIdle(50).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(List.of(be.getBlockPos())), "the one place is its own, shut or not");
                h.assertTrue(!be.shut(), "and with it, it opens");
                h.setBlock(at, Blocks.AIR);
                end(h, be, thief);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void at_a_totem_its_distance_is_from_where_its_turret_stands(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, Direction.UP, p, D, BEAM);
            TurretAiGameTests.ai(h, AT.below(), p);
            BlockPos at = new BlockPos(18, 2, 9), beside = new BlockPos(2, 2, 12);
            var other = TurretAiGameTests.base(h, beside, TurretAiGameTests.yoke(), p);
            TurretAiGameTests.ai(h, beside.below(), p);
            BspCore.Totem totem = TurretAiGameTests.totem(h, at, p);
            Vec3 mid = Vec3.atCenterOf(totem.at());
            h.assertTrue(be.stand().distanceTo(mid) < other.stand().distanceTo(mid) && Vec3.atCenterOf(be.getBlockPos()).distanceTo(mid) > other.stand().distanceTo(mid), "its turret is nearer than the other, its corner further");
            h.startSequence().thenIdle(50).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).subList(0, 2).equals(List.of(be.getBlockPos(), other.getBlockPos())), "the nearer turret comes first: " + TotemWatch.three(h.getLevel(), totem));
                h.setBlock(at, Blocks.AIR);
                end(h, be);
            }).thenSucceed();
        });
    }
}
