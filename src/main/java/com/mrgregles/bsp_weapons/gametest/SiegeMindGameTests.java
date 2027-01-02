package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.TurretBaseActionPacket;
import com.mrgregles.bsp_weapons.network.TurretHubActionPacket;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.ShellPath;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlock;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.SiegeTurretMenu;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.turret.TotemWatch;
import com.mrgregles.bsp_weapons.turret.TurretCableBlock;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretFire;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.weapon.Blast;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.SiegeShellEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** WP-21d, a Siege turret by itself and at a Hub: what joins it, whom it shoots (D903), how it lobs, that it breaks no block alone (D914), and volleys with it. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SiegeMindGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "siege_mind", HUB = "siege_hub", PEACE = "siege_peace";
    /** The main space of one whose front is along x, as far from the other end of the room as it goes: seventeen blocks. */
    private static final BlockPos AT = new BlockPos(2, 2, 6);
    private static final String D = "dreadnought_chassis", A = "artillery_chassis", T = "beam_chassis", SHELLS = "siege_barrel", BEAM = "beam_barrel";
    private static boolean pvp;

    private static void fight(ServerLevel level, boolean on) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(on);
    }

    @BeforeBatch(batch = BATCH)
    public static void a(ServerLevel level) {
        fight(level, true);
    }

    @AfterBatch(batch = BATCH)
    public static void b(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @BeforeBatch(batch = HUB)
    public static void c(ServerLevel level) {
        fight(level, true);
    }

    @AfterBatch(batch = HUB)
    public static void d(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @BeforeBatch(batch = PEACE)
    public static void e(ServerLevel level) {
        fight(level, false);
    }

    @AfterBatch(batch = PEACE)
    public static void f(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    // ---- what the tests are made of

    private static ServerPlayer owner(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 2.5, 2, 9);
        SiegeShellGameTests.look(p, new Vec3(1, 0, 0));
        return p;
    }

    private static SiegeTurretBlockEntity stands(GameTestHelper h, ServerPlayer p, BlockPos at, String... parts) {
        HiddenBaseGameTests.click(h, p, h.absolutePos(at.below()), Direction.UP, SiegeShellGameTests.turret(parts), false);
        SiegeTurretBlockEntity be = SiegeTurretBlock.of(h.getLevel(), h.absolutePos(at));
        h.assertTrue(be != null, "it stands");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        be.energy().set(500000);
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().insertItem(i, new ItemStack(com.mrgregles.bsp_weapons.registry.ModItems.SIEGE_SHELL.get(), 16), false);
        for (int i = 0; i < 200; i++) be.serverTick();
        return be;
    }

    private static List<SiegeShellEntity> shells(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(SiegeShellEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 24, 24))).inflate(2));
    }

    private static boolean joined(TurretBaseBlockEntity be, TurretAiBlockEntity ai) {
        return be.mind().ai() == ai && ai.base() == be;
    }

    private static float lost(net.minecraft.world.entity.LivingEntity e) {
        return TurretAiGameTests.lost(e);
    }

    private static Zombie foe(GameTestHelper h, double x, double z) {
        return TurretAiGameTests.mob(h, EntityType.ZOMBIE, x, z, 5000);
    }

    private static TurretAiBlockEntity mobs(GameTestHelper h, BlockPos at, ServerPlayer p) {
        TurretAiBlockEntity ai = TurretAiGameTests.ai(h, at, p);
        ai.orders().mode(TurretOrders.MOBS);
        ai.orders().shootAllHostile();
        return ai;
    }

    private static TurretSpec spec(TurretBaseBlockEntity be) {
        return TurretItem.specOf(be.turret());
    }

    private static void end(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) Gunners.letGo(p);
        TurretAiGameTests.gone(players);
        shells(h).forEach(SiegeShellEntity::discard);
        TestPlayers.removeMobs(h);
        h.setBlock(AT, Blocks.AIR);
    }

    // ---- what joins it

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void an_ai_block_under_any_of_its_nine_blocks_runs_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS);
            TurretAiBlockEntity[] ai = {TurretAiGameTests.ai(h, AT.offset(1, -1, -1), p)};
            h.startSequence().thenIdle(3).thenExecute(() -> {
                h.assertTrue(joined(be, ai[0]), "under a corner of it");
                h.setBlock(AT.offset(1, -1, -1), Blocks.STONE);
                ai[0] = TurretAiGameTests.ai(h, AT.offset(2, 0, 0), p);
            }).thenIdle(3).thenExecute(() -> {
                h.assertTrue(be.mind().ai() == null, "beside it joins nothing without cable");
                end(h);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void set_on_an_ai_block_by_a_corner_it_takes_it_from_a_turret_on_a_cable(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, AT.offset(1, -1, 1), p);
            TurretAiGameTests.cable(h, AT.offset(2, -1, 1), AT.offset(3, -1, 1), AT.offset(4, -1, 1));
            TurretBaseBlockEntity other = TurretAiGameTests.base(h, AT.offset(4, 0, 1), TurretAiGameTests.mantis(), p);
            SiegeTurretBlockEntity[] be = {null};
            h.startSequence().thenWaitUntil(() -> h.assertTrue(joined(other, ai), "the cable joins the other one")).thenExecute(() -> be[0] = stands(h, p, AT, D, SHELLS))
                    .thenIdle(25).thenExecute(() -> {
                        h.assertTrue(joined(be[0], ai) && !joined(other, ai), "what stands on it comes first");
                        end(h);
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void cable_joins_it_on_any_side_but_its_top(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, AT.offset(7, 0, 1), p);
            BlockPos[] way = new BlockPos[5];
            for (int i = 0; i < 5; i++) way[i] = AT.offset(2 + i, 0, 1);
            TurretAiGameTests.cable(h, way);
            h.startSequence().thenIdle(3).thenExecute(() -> {
                h.assertTrue(be.mind().ai() == null, "six blocks from its nearest block is too far");
                h.setBlock(AT.offset(7, 0, 1), Blocks.AIR);
                h.setBlock(AT.offset(6, 0, 1), Blocks.AIR);
                TurretAiGameTests.ai(h, AT.offset(6, 0, 1), p);
            }).thenIdle(3).thenExecute(() -> {
                h.assertTrue(be.mind().ai() != null && be.mind().cables().size() == 4, "five along its lowest corner's side");
                for (int i = 0; i < 5; i++) h.setBlock(AT.offset(2 + i, 0, 1), Blocks.AIR);
                TurretAiGameTests.cable(h, AT.offset(0, 2, 0));
                TurretAiGameTests.ai(h, AT.offset(0, 3, 0), p);
            }).thenIdle(3).thenExecute(() -> {
                h.assertTrue(be.mind().ai() == null, "not on its top, where its barrels turn");
                h.assertTrue(!h.getBlockState(AT.offset(0, 2, 0)).getValue(TurretCableBlock.side(Direction.DOWN)), "nor does the cable reach for it there");
                end(h);
            }).thenSucceed();
        });
    }

    // ---- by itself

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void by_itself_it_lobs_shells_at_a_raider_and_spares_its_owner_and_every_block(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.raider(h, 2.5, 2, 9), raider = TurretAiGameTests.raider(h, 19.2, 2, 6.5);
            SiegeShellGameTests.look(p, new Vec3(1, 0, 0));
            for (ServerPlayer one : new ServerPlayer[]{p, raider}) {
                SiegeShellGameTests.mortal(one);
                one.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                one.setHealth(1000);
            }
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS, SHELLS);
            be.own(p);
            TurretAiGameTests.ai(h, AT.below(), p);
            SiegeShellGameTests.fill(h, Blocks.GLASS, 17, 2, 2, 17, 3, 3);
            p.setPos(h.absoluteVec(new Vec3(18.5, 2, 8)));
            int had = be.roundsLeft();
            h.startSequence().thenWaitUntil(() -> h.assertTrue(lost(raider) > 0, "the raider is hit: " + be.mind().target() + ", " + be.gun().pose() + ", sees " + be.mind().ready())).thenIdle(2).thenExecute(() -> {
                h.assertTrue(be.roundsLeft() == had - 2 || be.roundsLeft() == had - 4, "a shell a barrel: " + (had - be.roundsLeft()));
                h.assertTrue(lost(p) == 0, "its owner, beside the raider, is not hurt: " + lost(p));
                for (int y = 2; y <= 3; y++) for (int z = 2; z <= 3; z++) h.assertBlockPresent(Blocks.GLASS, new BlockPos(17, y, z));
                for (int z = 1; z < 13; z++) h.assertBlockPresent(Blocks.STONE, new BlockPos(20, 2, z));
                h.assertTrue(raider.getLastHurtByMob() == null && raider.getLastDamageSource() != null && raider.getLastDamageSource().is(Damage.SIEGE), "it is nobody's hit: " + raider.getLastDamageSource());
                h.assertTrue(raider.getLastDamageSource().getLocalizedDeathMessage(raider).getString().contains(be.ownerName()), "and the death line names its owner");
                end(h, p, raider);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void by_itself_its_beam_burns_past_its_owner_and_mines_nothing(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.raider(h, 2.5, 2, 9), raider = TurretAiGameTests.raider(h, 19.2, 2, 6.5);
            SiegeShellGameTests.look(p, new Vec3(1, 0, 0));
            for (ServerPlayer one : new ServerPlayer[]{p, raider}) {
                SiegeShellGameTests.mortal(one);
                one.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                one.setHealth(1000);
            }
            SiegeTurretBlockEntity be = stands(h, p, AT, T, BEAM, BEAM, BEAM);
            TurretAiGameTests.ai(h, AT.below(), p);
            p.setPos(h.absoluteVec(new Vec3(12.5, 2, 6.5)));
            h.startSequence().thenWaitUntil(() -> h.assertTrue(lost(raider) > 20, "the raider burns: " + lost(raider) + ", " + be.gun().burning() + ", " + be.mind().target())).thenExecute(() -> {
                h.assertTrue(be.gun().burning() && be.gun().beamed() == raider.getId() + 1, "its clients are told whom it is on");
                h.assertTrue(lost(p) == 0, "its owner, in the beam, is not hurt: " + lost(p));
                h.assertTrue(raider.getLastDamageSource().getEntity() == null && raider.getLastDamageSource().getLocalizedDeathMessage(raider).getString().contains(be.ownerName()), "nobody's hit, its owner named");
                raider.setPos(h.absoluteVec(new Vec3(19.2, 2, 11.5)));
                h.setBlock(new BlockPos(19, 2, 6), Blocks.DIRT);
            }).thenIdle(100).thenExecute(() -> {
                h.assertBlockPresent(Blocks.DIRT, new BlockPos(19, 2, 6));
                for (int z = 1; z < 13; z++) for (int y = 2; y < 6; y++) h.assertBlockPresent(Blocks.STONE, new BlockPos(20, y, z));
                end(h, p, raider);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public void by_itself_its_beam_overheats_and_costs_it_health(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, BEAM);
            mobs(h, AT.below(), p);
            foe(h, 19.2, 6.5);
            h.startSequence().thenWaitUntil(() -> {
                be.energy().set(500000);
                h.assertTrue(be.gun().locked(), "it gets too hot: " + be.gun().heat());
            }).thenExecute(() -> {
                h.assertTrue(!be.gun().burning() && be.health().left() < 1, "it goes out, and that costs it health: " + be.health().left());
                end(h);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void by_itself_it_shoots_nobody_nearer_than_sixteen_blocks(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS);
            mobs(h, AT.below(), p);
            Zombie near = foe(h, 16.5, 6.5);
            h.startSequence().thenIdle(60).thenExecute(() -> {
                h.assertTrue(be.mind().ready() && be.mind().target() == null, "fourteen blocks away it is left alone");
                near.setPos(h.absoluteVec(new Vec3(19.2, 2, 6.5)));
            }).thenWaitUntil(() -> h.assertTrue(be.mind().target() == near, "seventeen away it is shot at")).thenExecute(() -> end(h)).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void by_itself_it_sees_sixty_four_blocks_and_a_rangefinder_adds_sixteen(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeShellGameTests.is(h, stands(h, p, AT, D, SHELLS).mind().sight(), 64, 0, "without one");
            h.setBlock(AT, Blocks.AIR);
            SiegeShellGameTests.is(h, stands(h, p, AT, D, SHELLS, "rangefinder").mind().sight(), 80, 0, "with one");
            end(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = PEACE, timeoutTicks = 400)
    public void where_players_may_not_fight_it_shoots_none_of_them_and_its_blast_harms_none(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = SiegeShellGameTests.mortal(TurretAiGameTests.raider(h, 19.2, 2, 6.5));
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, AT.below(), p);
            ai.orders().mode(TurretOrders.BOTH);
            ai.orders().shootAllHostile();
            h.startSequence().thenIdle(60).thenExecute(() -> {
                h.assertTrue(be.mind().ready() && be.mind().target() == null, "it leaves the player alone");
                foe(h, 19.2, 7.5);
            }).thenWaitUntil(() -> h.assertTrue(!h.getLevel().getEntitiesOfClass(Zombie.class, new AABB(h.absolutePos(new BlockPos(18, 1, 5)), h.absolutePos(new BlockPos(21, 5, 10))), z -> lost(z) > 0).isEmpty(), "the mob beside them is hit"))
                    .thenExecute(() -> {
                        h.assertTrue(lost(raider) == 0, "and they are not: " + lost(raider));
                        end(h, raider);
                    }).thenSucceed();
        });
    }

    // ---- the arc

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void its_barrels_are_laid_so_that_a_shell_comes_down_on_the_mark(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            TurretSpec spec = TurretItem.specOf(SiegeShellGameTests.turret(D, SHELLS, SHELLS));
            TurretMount mount = new TurretMount(Direction.UP, Direction.EAST);
            Vec3 stand = new Vec3(0.5, 64.5, 0.5);
            double speed = ShellPath.speed(96);
            int laid = 0;
            for (double far : new double[]{16, 30, 47, 64, 80, 90}) for (double up : new double[]{-20, -6, 0, 3, 12}) for (double round : new double[]{0, 1, 2.5, -2}) {
                Vec3 mark = stand.add(far * Math.cos(round), up, far * Math.sin(round));
                ShellPath.Lay lay = ShellPath.onto(stand, mount, spec, speed, mark, TurretAim.Pose.REST);
                if (lay == null) continue;
                laid++;
                Vec3 at = ShellPath.mouth(stand, mount, spec, lay.pose()), go = ShellPath.thrown(TurretAim.way(mount, lay.pose()), speed);
                double best = 1e9;
                int ticks = 0;
                for (int i = 1; i < ShellPath.LONGEST; i++) {
                    Vec3 to = at.add(go), line = to.subtract(at);
                    double share = Math.max(0, Math.min(1, mark.subtract(at).dot(line) / line.lengthSqr())), gap = at.add(line.scale(share)).distanceTo(mark);
                    if (gap < best) {
                        best = gap;
                        ticks = i;
                    }
                    at = to;
                    go = ShellPath.fall(go);
                }
                h.assertTrue(best < 0.15, "from " + far + " blocks off and " + up + " up it misses by " + best);
                h.assertTrue(Math.abs(ticks - lay.ticks()) <= 1.5, "and it takes as long as it said: " + ticks + ", " + lay.ticks());
            }
            h.assertTrue(laid > 80, "most of them are in its reach: " + laid);
            h.assertTrue(ShellPath.onto(stand, mount, spec, speed, stand.add(120, 0, 0), TurretAim.Pose.REST) == null, "what is further than it throws is not");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void the_line_of_its_barrels_goes_through_the_mark_whichever_way_it_faces(GameTestHelper h) {
        Vec3 stand = new Vec3(0.5, 64.5, 0.5);
        for (String chassis : new String[]{D, A, T}) for (Direction front : Direction.Plane.HORIZONTAL) for (double far : new double[]{4, 16, 90}) for (double round = -3; round < 3.2; round += 0.7) {
            TurretSpec spec = TurretItem.specOf(SiegeShellGameTests.turret(chassis, chassis.equals(A) ? SHELLS : BEAM));
            TurretMount mount = new TurretMount(Direction.UP, front);
            Vec3 mark = stand.add(far * Math.cos(round), far * 0.2, far * Math.sin(round));
            TurretAim.Pose pose = TurretAim.onto(stand, mount, spec, mark, true, TurretAim.Pose.REST);
            Vec3 to = mark.subtract(TurretAim.place(stand, mount, spec, pose, 0, 0, 0)), way = TurretAim.way(mount, pose);
            double off = to.subtract(way.scale(to.dot(way))).length();
            h.assertTrue(to.dot(way) > 0 && off < 0.01, chassis + " " + front + ", " + far + " off, turned " + round + ": misses by " + off);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_block_in_the_shells_way_is_seen(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            Vec3 from = h.absoluteVec(new Vec3(2.5, 3, 6.5)), mark = h.absoluteVec(new Vec3(17.5, 3, 6.5));
            double speed = ShellPath.speed(20), up = Math.asin(15 / 20.0) / 2;
            Vec3 way = new Vec3(Math.cos(up), Math.sin(up), 0);
            BlockPos none = h.absolutePos(AT);
            h.assertTrue(ShellPath.comes(h.getLevel(), from, way, speed, mark, none), "with nothing in its way it comes");
            SiegeShellGameTests.fill(h, Blocks.STONE, 10, 4, 6, 10, 6, 6);
            h.assertTrue(!ShellPath.comes(h.getLevel(), from, way, speed, mark, none), "a wall that hangs over the straight line stops it");
            h.succeed();
        });
    }

    // ---- its blast

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_blast_of_its_own_spares_whom_it_is_told_to_and_all_blocks(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            Pig hit = SiegeShellGameTests.pig(h, 9, 2, 6.5), spared = SiegeShellGameTests.pig(h, 11, 2, 6.5);
            h.setBlock(new BlockPos(10, 2, 8), Blocks.DIRT);
            SiegeShellEntity shell = new SiegeShellEntity(h.getLevel(), 30, 30, 5);
            shell.fire(new TurretFire(true, null, "", e -> e == spared, e -> e == spared));
            Blast.Result r = Blast.detonate(h.getLevel(), h.absoluteVec(new Vec3(10, 2.5, 6.5)), 5, shell, null, 30, 30, Damage.SIEGE, new TurretFire(true, null, "", e -> e == spared, e -> e == spared));
            h.assertTrue(lost(hit) > 0 && lost(spared) == 0, "one is hurt, the other is not: " + lost(hit) + ", " + lost(spared));
            h.assertTrue(r.broken().isEmpty() && r.damaged().isEmpty(), "no block is broken or cracked");
            h.assertBlockPresent(Blocks.DIRT, new BlockPos(10, 2, 8));
            TestPlayers.removeMobs(h);
            h.succeed();
        });
    }

    // ---- at a totem

    private static boolean fights;
    private static int limit;

    @BeforeBatch(batch = "siege_totem")
    public static void totemBegins(ServerLevel level) {
        fights = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true); // the test server has it off
        limit = WeaponsConfig.TURRETS_PER_TOTEM.get();
        WeaponsConfig.TURRETS_PER_TOTEM.set(0);
    }

    @AfterBatch(batch = "siege_totem")
    public static void totemEnds(ServerLevel level) {
        level.getServer().setPvpAllowed(fights);
        WeaponsConfig.TURRETS_PER_TOTEM.set(limit); // whatever became of the test
    }

    @GameTest(template = EMPTY, batch = "siege_totem", timeoutTicks = 600)
    public void it_takes_one_of_a_totems_places_and_shoots_no_thief_without_one(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = TurretAiGameTests.raider(h, 19.2, 2, 6.5);
            SiegeShellGameTests.mortal(raider);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, BEAM);
            TurretAiGameTests.ai(h, AT.below(), p);
            BlockPos at = new BlockPos(19, 2, 9);
            var totem = TurretAiGameTests.totem(h, at, p);
            h.startSequence().thenIdle(80).thenExecute(() -> {
                h.assertTrue(be.mind().ai() != null && be.mind().target() == null && lost(raider) == 0, "no place at the totem, no shot at its thief: " + be.mind().target());
                WeaponsConfig.TURRETS_PER_TOTEM.set(1);
            }).thenWaitUntil(() -> h.assertTrue(lost(raider) > 0, "with a place it shoots")).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(List.of(be.getBlockPos())), "the one place is its own");
                h.setBlock(at, Blocks.AIR);
                end(h, p, raider);
            }).thenSucceed();
        });
    }

    // ---- the Gun Deck

    private static void click(GameTestHelper h, ServerPlayer p, ItemStack held, boolean sneak) {
        HiddenBaseGameTests.click(h, p, h.absolutePos(AT.offset(0, 1, 1)), Direction.SOUTH, held, sneak);
    }

    private static String press(ServerPlayer p, SiegeTurretBlockEntity be, int op) {
        var no = new TurretBaseActionPacket(be.getBlockPos(), op).apply(p);
        return no == null ? "" : ((net.minecraft.network.chat.contents.TranslatableContents) no.getContents()).getKey().replaceAll(".*\\.", "");
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void sneaking_or_with_something_in_hand_its_screen_opens_for_its_own_side_alone(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = TurretAiGameTests.player(h, 2.5, 2, 9);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS);
            click(h, p, ItemStack.EMPTY, true);
            h.assertTrue(p.containerMenu instanceof SiegeTurretMenu m && m.siege() == be && m.stillValid(p) && Gunners.base(p) == null, "sneaking, its screen");
            p.closeContainer();
            click(h, p, new ItemStack(Blocks.STONE), false);
            h.assertTrue(p.containerMenu instanceof SiegeTurretMenu, "with a stone in hand as well");
            SiegeTurretMenu menu = (SiegeTurretMenu) p.containerMenu;
            p.setPos(h.absoluteVec(new Vec3(18, 2, 9)));
            h.assertTrue(!menu.stillValid(p), "too far off it closes");
            p.setPos(h.absoluteVec(new Vec3(2.5, 2, 9)));
            p.closeContainer();
            click(h, raider, ItemStack.EMPTY, true);
            h.assertTrue(!(raider.containerMenu instanceof SiegeTurretMenu), "not for a raider");
            h.assertTrue(press(raider, be, SiegeTurretBlockEntity.OP_TAKE).isEmpty() && be.gun().gunner() == null, "whose keys do nothing");
            h.assertTrue(!be.run(SiegeTurretBlockEntity.OP_TAKE, raider).getString().isEmpty() && be.gun().gunner() == null, "nor would they if it opened");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void its_screen_gives_the_controls_and_folds_it_up_and_out_again(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS);
            click(h, p, ItemStack.EMPTY, true);
            h.assertTrue(press(p, be, SiegeTurretBlockEntity.OP_TAKE).isEmpty() && Gunners.base(p) == be && p.containerMenu == p.inventoryMenu, "TAKE CONTROL gives them and the screen closes");
            Gunners.letGo(p);
            click(h, p, ItemStack.EMPTY, true);
            press(p, be, TurretBaseBlockEntity.OP_LIFT);
            h.assertTrue(be.folding(), "FOLD UP begins");
            for (int i = 0; i < 20; i++) be.serverTick();
            h.assertTrue(!press(p, be, SiegeTurretBlockEntity.OP_TAKE).isEmpty() && Gunners.base(p) == null, "no controls as it folds");
            h.assertTrue(press(p, be, SiegeTurretBlockEntity.OP_UNFOLD).isEmpty() && be.unfolding(), "UNFOLD has it come out again");
            for (int i = 0; i < 200; i++) be.serverTick();
            h.assertTrue(be.raised() && !be.folding() && !be.turret().isEmpty(), "and it stands");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void its_screen_takes_shells_by_shift_click_and_tells_the_reload(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, SHELLS);
            be.rounds().setStackInSlot(0, ItemStack.EMPTY);
            p.getInventory().setItem(9, new ItemStack(com.mrgregles.bsp_weapons.registry.ModItems.SIEGE_SHELL.get(), 5));
            click(h, p, ItemStack.EMPTY, true);
            SiegeTurretMenu m = (SiegeTurretMenu) p.containerMenu;
            m.quickMoveStack(p, TurretBaseBlockEntity.RACK);
            h.assertTrue(be.rounds().getStackInSlot(0).getCount() == 5 && p.getInventory().getItem(9).isEmpty(), "the shells go into its rack");
            SiegeShellGameTests.is(h, be.gun().reloaded(), 1, 0, "loaded");
            press(p, be, SiegeTurretBlockEntity.OP_TAKE);
            Gunners.trigger(p, true);
            for (int i = 0; i < 41; i++) be.gun().tickForTest(h.getLevel());
            SiegeShellGameTests.is(h, be.gun().reloaded(), 0.5, 0.05, "two seconds of four after a shot");
            end(h, p);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void its_gunner_is_told_how_far_through_a_block_the_beam_is(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, AT, D, BEAM);
            SiegeShellGameTests.fill(h, Blocks.OBSIDIAN, 12, 2, 5, 12, 5, 8);
            click(h, p, ItemStack.EMPTY, true);
            press(p, be, SiegeTurretBlockEntity.OP_TAKE);
            SiegeShellGameTests.look(p, new Vec3(1, 0, 0));
            int[] most = {0};
            h.startSequence().thenIdle(100).thenExecute(() -> Gunners.trigger(p, true)).thenExecuteFor(100, () -> {
                h.assertTrue(be.gun().mined() >= most[0], "it only grows while the beam stays");
                most[0] = be.gun().mined();
            }).thenExecute(() -> {
                h.assertTrue(most[0] > 20 && most[0] < 32, "five of nineteen seconds through obsidian: " + most[0]);
                Gunners.trigger(p, false);
            }).thenIdle(4).thenExecute(() -> {
                h.assertTrue(be.gun().mined() == 0, "and nothing once it is out");
                end(h, p);
            }).thenSucceed();
        });
    }

    // ---- at a Hub

    /** A Hub, and on its cable a Siege turret with an AI block under it and a Mantis without one. */
    private record Row(TurretHubBlockEntity hub, SiegeTurretBlockEntity siege, TurretBaseBlockEntity mantis, TurretAiBlockEntity ai) {
    }

    private static void hub(GameTestHelper h, ServerPlayer p, Consumer<Row> then, int idle, Consumer<Row> last, String... parts) {
        TurretAiGameTests.run(h, () -> {
            SiegeShellGameTests.look(p, new Vec3(1, 0, 0));
            BlockPos hubAt = new BlockPos(10, 2, 11);
            TurretHubBlockEntity hub = TurretHubGameTests.hub(h, hubAt, p);
            SiegeTurretBlockEntity siege = stands(h, p, AT, parts);
            TurretAiBlockEntity ai = mobs(h, AT.below(), p);
            TurretHubGameTests.row(h, 4, 14);
            TurretHubGameTests.cable(h, new BlockPos(4, 2, 7), new BlockPos(10, 2, 9), new BlockPos(10, 2, 10));
            TurretBaseBlockEntity mantis = TurretAiGameTests.base(h, new BlockPos(14, 2, 7), TurretAiGameTests.mantis(), p);
            Row x = new Row(hub, siege, mantis, ai);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(hub.works() && hub.controls(siege.getBlockPos()) == siege && hub.controls(mantis.getBlockPos()) == mantis && joined(siege, ai), "the Hub has both: " + hub.turrets()))
                    .thenExecute(() -> then.accept(x)).thenIdle(idle).thenExecute(() -> {
                        last.accept(x);
                        end(h, p);
                    }).thenSucceed();
        });
    }

    private static void act(GameTestHelper h, ServerPlayer p, Row x, int what, TurretBaseBlockEntity t, boolean on) {
        TurretHubOrderGameTests.open(h, p, x.hub());
        var no = TurretHubActionPacket.of(x.hub().getBlockPos(), what, t.getBlockPos(), on).apply(p);
        h.assertTrue(no == null, "the Hub heeds them: " + (no == null ? "" : no.getString()));
    }

    private static ServerPlayer gunner(GameTestHelper h) {
        return TurretAiGameTests.raider(h, 12.5, 2, 12.2);
    }

    @GameTest(template = EMPTY, batch = HUB, timeoutTicks = 600)
    public void a_hub_has_it_hold_its_fire(GameTestHelper h) {
        ServerPlayer p = gunner(h);
        hub(h, p, x -> {
            act(h, p, x, TurretHubActionPacket.HOLD, x.siege(), true);
            foe(h, 19.2, 6.5);
        }, 80, x -> {
            h.assertTrue(x.siege().held() && x.siege().mind().target() == null && x.siege().roundsLeft() == 128, "held, it shoots at nobody: " + x.siege().mind().target());
            act(h, p, x, TurretHubActionPacket.HOLD, x.siege(), false);
            h.assertTrue(!x.siege().held(), "and it is let go on");
        }, D, SHELLS);
    }

    @GameTest(template = EMPTY, batch = HUB, timeoutTicks = 600)
    public void from_a_hub_its_shells_break_blocks_and_its_gunner_is_far_off(GameTestHelper h) {
        ServerPlayer p = gunner(h);
        hub(h, p, x -> {
            SiegeShellGameTests.fill(h, Blocks.DIRT, 18, 2, 3, 18, 5, 9);
            act(h, p, x, TurretHubActionPacket.TAKE, x.siege(), true);
            h.assertTrue(Gunners.base(p) == x.siege() && x.siege().gun().hub() == x.hub(), "they fire it from the Hub");
            SiegeShellGameTests.look(p, new Vec3(1, 0, 0));
            Gunners.trigger(p, true);
        }, 60, x -> {
            int left = 0;
            for (int y = 2; y <= 5; y++) for (int z = 3; z <= 9; z++) if (h.getBlockState(new BlockPos(18, y, z)).is(Blocks.DIRT)) left++;
            h.assertTrue(x.siege().roundsLeft() < 128 && left < 20, "the wall is down: " + left + " blocks of it stand, " + x.siege().roundsLeft() + " shells");
        }, D, SHELLS);
    }

    @GameTest(template = EMPTY, batch = HUB, timeoutTicks = 600)
    public void in_a_volley_a_lobbed_shell_and_a_laser_go_to_one_point(GameTestHelper h) {
        ServerPlayer p = gunner(h);
        hub(h, p, x -> {
            x.hub().fit(TurretHubGameTests.one(TurretHubGameTests.volley()));
            act(h, p, x, TurretHubActionPacket.MARK, x.siege(), true);
            act(h, p, x, TurretHubActionPacket.MARK, x.mantis(), true);
            act(h, p, x, TurretHubActionPacket.TAKE, x.mantis(), true);
            Gunners.volley(p, true);
            Vec3 eye = TurretAim.eye(h.getLevel(), x.mantis(), spec(x.mantis()), x.mantis().gun().pose());
            SiegeShellGameTests.look(p, h.absoluteVec(new Vec3(19.9, 3.5, 4.5)).subtract(eye));
        }, 60, x -> {
            h.assertTrue(x.siege().gun().follows(p), "the Siege turret joins in");
            TurretSpec s = spec(x.siege());
            ShellPath.Landing at = ShellPath.lands(h.getLevel(), ShellPath.mouth(x.siege().stand(), x.siege().mount(), s, x.siege().gun().pose()),
                    ShellPath.thrown(TurretAim.way(x.siege().mount(), x.siege().gun().pose()), ShellPath.speed(x.siege().sheet().get(Stat.RANGE))), x.siege().getBlockPos());
            Vec3 want = h.absoluteVec(new Vec3(20, 3.5, 4.5));
            h.assertTrue(at != null && at.at().distanceTo(want) < 1, "its shells come down where the other points: " + (at == null ? null : at.at()) + ", not " + want);
            // and the other way about: what it lobs, the Mantis shoots at
            act(h, p, x, TurretHubActionPacket.TAKE, x.siege(), true);
            h.assertTrue(Gunners.base(p) == x.siege() && x.mantis().gun().follows(p), "the volley goes on from the Siege turret");
        }, D, SHELLS);
    }

    @GameTest(template = EMPTY, batch = HUB, timeoutTicks = 600)
    public void a_shells_reload_holds_up_no_turret_of_another_kind(GameTestHelper h) {
        ServerPlayer p = gunner(h);
        int[] had = {0};
        hub(h, p, x -> {
            act(h, p, x, TurretHubActionPacket.TAKE, x.siege(), true);
            Gunners.trigger(p, true);
        }, 5, x -> {
            h.assertTrue(x.siege().roundsLeft() == 127, "it has fired");
            act(h, p, x, TurretHubActionPacket.TAKE, x.mantis(), true);
            Gunners.trigger(p, true);
            had[0] = x.mantis().energy().getEnergyStored();
            for (int i = 0; i < 20; i++) x.mantis().gun().tickForTest(h.getLevel());
            h.assertTrue(x.mantis().energy().getEnergyStored() < had[0], "the laser fires at once");
        }, D, SHELLS);
    }
}
