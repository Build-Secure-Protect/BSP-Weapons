package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretHealthPacket;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.FieldOfFire;
import com.mrgregles.bsp_weapons.turret.Guarded;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TotemWatch;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHits;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * A hidden base with a turret in it (WP-20, 20b): whom it opens for and when it shuts, what keeps its doors, what hits do to it shut
 * and up, who can mine it, what joins it, what others are told of it, and its place among the three turrets at a totem.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class HiddenDoorGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "hidden_door", TOTEM = "hidden_door_totem";
    /** Its lowest corner, on the room's floor. */
    private static final BlockPos AT = new BlockPos(4, 2, 4);
    private static final int OPENS = HiddenBaseBlockEntity.SLOWEST, FELT = HiddenBaseBlockEntity.FEELS + 2;
    private static boolean pvp;

    @BeforeBatch(batch = BATCH)
    public static void a(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
    }

    @BeforeBatch(batch = TOTEM)
    public static void b(ServerLevel level) {
        a(level);
    }

    @AfterBatch(batch = BATCH)
    public static void c(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @AfterBatch(batch = TOTEM)
    public static void d(ServerLevel level) {
        c(level);
    }

    // ---- what the tests are made of

    private static HiddenBaseBlockEntity hidden(GameTestHelper h, HiddenBaseBlock block, BlockPos at, ItemStack turret, ServerPlayer owner) {
        HiddenBaseGameTests.stand(h, block, at, owner);
        HiddenBaseBlockEntity be = (HiddenBaseBlockEntity) h.getBlockEntity(at);
        be.energy().set(100000);
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
        if (turret.isEmpty()) return be;
        Component no = be.set(turret, owner);
        h.assertTrue(no == null, "the turret goes in: " + (no == null ? "" : no.getString()));
        return be;
    }

    private static HiddenBaseBlockEntity hidden(GameTestHelper h, ServerPlayer owner) {
        return hidden(h, HiddenBaseGameTests.large(), AT, TurretAiGameTests.yoke(), owner);
    }

    private static ServerPlayer owner(GameTestHelper h) {
        return TurretAiGameTests.player(h, 2, 2, 2);
    }

    private static ServerPlayer raider(GameTestHelper h, double x, double z) {
        ServerPlayer p = TurretAiGameTests.raider(h, x, 2, z);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        p.setHealth(1000);
        return p;
    }

    /** A hit that opens it without anyone near: from nobody, and next to nothing. */
    private static void knock(GameTestHelper h, HiddenBaseBlockEntity be) {
        TurretHits.shot(h.getLevel(), be.getBlockPos(), 0.001, be.middle(), new Vec3(0, -1, 0), null);
    }

    private static double lost(TurretBaseBlockEntity be) {
        return (1 - be.health().left()) * be.sheet().get(Stat.HEALTH);
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.02;
    }

    private static int bodies(GameTestHelper h, HiddenBaseBlockEntity be) {
        return (int) be.bodies().stream().filter(at -> h.getLevel().getBlockState(at).is(ModBlocks.TURRET_BODY.get())).count();
    }

    // ---- opening and shutting

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public void it_opens_for_someone_behind_a_wall_waits_shoots_once_it_sees_them_and_shuts(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, p);
            TurretAiGameTests.ai(h, AT.offset(1, -1, 1), p);
            for (int y = 2; y < 9; y++) for (int z = 1; z < 13; z++) h.setBlock(new BlockPos(9, y, z), Blocks.STONE);
            ServerPlayer[] who = new ServerPlayer[1];
            h.startSequence().thenIdle(40).thenExecute(() -> {
                h.assertTrue(be.shut() && be.mind().ready(), "with nobody near it stays shut, its owner beside it, though it could shoot");
                who[0] = raider(h, 11.5, 5.5);
            }).thenIdle(FELT).thenExecute(() -> h.assertTrue(!be.shut(), "through a wall it senses them, and opens")).thenIdle(OPENS - FELT - 2).thenExecute(() -> {
                h.assertTrue(!be.raised() && be.open(1) < 1 && bodies(h, be) == 0, "five seconds it takes, not less: " + be.open(1));
            }).thenIdle(FELT + 4).thenExecute(() -> {
                h.assertTrue(be.raised() && be.open(1) == 1 && bodies(h, be) == 2, "then the turret is up");
            }).thenIdle(40).thenExecute(() -> {
                h.assertTrue(be.raised() && be.mind().target() == null && TurretAiGameTests.lost(who[0]) == 0, "and waits: whom it does not see it does not shoot");
                h.setBlock(new BlockPos(7, 4, 10), Blocks.STONE); // a turret aims down only so far, and this one stands over the floor
                who[0].setPos(h.absoluteVec(new Vec3(7.5, 5, 10.5)));
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.mind().target() == who[0] && TurretAiGameTests.lost(who[0]) > 0, "before the wall it shoots them");
                TurretAiGameTests.gone(who[0]);
            }).thenIdle(HiddenBaseBlockEntity.STAYS - 15).thenExecute(() -> h.assertTrue(be.raised(), "it stays up a while after the last of them")).thenIdle(35).thenExecute(() -> {
                h.assertTrue(!be.raised() && !be.shut() && bodies(h, be) == 0, "then it sinks, and leaves nothing in its place");
            }).thenIdle(OPENS).thenExecute(() -> h.assertTrue(be.shut() && !be.turret().isEmpty(), "and is shut, its turret in it")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void it_opens_only_for_those_it_would_shoot_within_eight_blocks(GameTestHelper h) {
        h.assertTrue(HiddenBaseBlockEntity.openTicks(3, 0) == 100 && HiddenBaseBlockEntity.openTicks(3, 1) == 80 && HiddenBaseBlockEntity.openTicks(3, 4) == 20 && HiddenBaseBlockEntity.openTicks(3, 9) == 20, "each upgrade takes a second off five, down to one");
        h.assertTrue(HiddenBaseBlockEntity.senses(3, 0) == 8 && HiddenBaseBlockEntity.senses(3, 1) == 16 && HiddenBaseBlockEntity.senses(3, 2) == 24 && HiddenBaseBlockEntity.senses(3, 5) == 24, "each puts eight blocks on eight, up to 24");
        h.assertTrue(HiddenBaseBlockEntity.STAYS == 100, "and it stays up five seconds after the last of them");
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), mate = raider(h, 7.5, 9.5);
            TurretAiGameTests.team(h, p, mate);
            HiddenBaseBlockEntity be = hidden(h, HiddenBaseGameTests.small(), AT, TurretAiGameTests.mantis(), p);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, AT.below(), p);
            ServerPlayer[] who = new ServerPlayer[1];
            Vec3 mid = be.middle();
            h.startSequence().thenIdle(40).thenExecute(() -> {
                h.assertTrue(be.shut() && be.mind().ready(), "not for a team mate");
                who[0] = raider(h, 14.1, 5);
                double far = who[0].getBoundingBox().getCenter().distanceTo(mid);
                h.assertTrue(far > 8 && far < 9.5, "the raider stands just out of its reach: " + far);
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(be.shut(), "not for a raider more than eight blocks off");
                who[0].setInvisible(true);
                who[0].setPos(h.absoluteVec(new Vec3(12, 2, 5)));
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(be.shut(), "not for one nobody can see, seven blocks off");
                who[0].setInvisible(false);
                ai.orders().mode(TurretOrders.MOBS);
                ai.ordered();
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(be.shut(), "not for a player when it is told to shoot mobs");
                TurretAiGameTests.mob(h, EntityType.COW, 9.5, 8.5, 500);
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(be.shut(), "not for a mob it spares");
                TurretAiGameTests.mob(h, EntityType.ZOMBIE, 12, 5, 500);
            }).thenIdle(FELT).thenExecute(() -> {
                h.assertTrue(!be.shut(), "for one it does not, seven blocks off");
                TurretAiGameTests.gone(who[0], mate);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public void a_block_on_its_doors_keeps_them_shut_and_no_power_or_an_emp_stops_them_where_they_are(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = hidden(h, owner(h));
            double[] at = new double[1];
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                h.setBlock(AT.offset(x, 3, z), Blocks.STONE_SLAB);
                h.assertTrue(be.blocked(), "a slab on " + x + ", " + z + " is on its doors");
                h.setBlock(AT.offset(x, 3, z), Blocks.AIR);
            }
            h.setBlock(AT.offset(1, 4, 1), Blocks.GLASS);
            h.assertTrue(be.blocked(), "and so is a block where the turret's head comes to");
            h.setBlock(AT.offset(1, 4, 1), Blocks.AIR);
            h.assertTrue(!be.blocked(), "and nothing else");
            h.setBlock(AT.offset(2, 3, 0), Blocks.STONE);
            knock(h, be);
            h.startSequence().thenIdle(30).thenExecute(() -> {
                h.assertTrue(be.shut(), "a block over a corner of its doors keeps them shut");
                h.setBlock(AT.offset(2, 3, 0), Blocks.AIR);
                knock(h, be);
            }).thenIdle(30).thenExecute(() -> {
                h.assertTrue(!be.shut() && be.open(1) < 0.35, "off, they open");
                h.setBlock(AT.offset(2, 3, 0), Blocks.STONE);
                at[0] = be.open(1);
            }).thenIdle(10).thenExecute(() -> {
                h.assertTrue(be.open(1) < at[0], "and shut again when one is put there");
                h.setBlock(AT.offset(2, 3, 0), Blocks.AIR);
                knock(h, be);
            }).thenIdle(20).thenExecute(() -> {
                be.energy().set(0);
                at[0] = be.open(1);
            }).thenIdle(20).thenExecute(() -> {
                h.assertTrue(at[0] > 0 && Math.abs(be.open(1) - at[0]) < 0.011, "without power they stay where they are: " + at[0] + ", " + be.open(1));
                be.energy().set(100000);
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 25);
                at[0] = be.open(1);
            }).thenIdle(20).thenExecute(() -> {
                h.assertTrue(Math.abs(be.open(1) - at[0]) < 0.011, "under an EMP as well");
                knock(h, be);
            }).thenIdle(95).thenExecute(() -> {
                h.assertTrue(be.raised(), "with power they go on until it is up");
                be.energy().set(0);
            }).thenIdle(HiddenBaseBlockEntity.STAYS + 10).thenExecute(() -> {
                h.assertTrue(be.raised() && bodies(h, be) == 2, "up without power it stays up");
                be.energy().set(100000);
            }).thenIdle(20).thenExecute(() -> h.assertTrue(!be.raised(), "and sinks once it has some")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void an_emp_reaches_it_by_its_nearest_block(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = hidden(h, owner(h));
            Vec3 top = Vec3.atCenterOf(h.absolutePos(AT.offset(2, 4, 2)));
            h.assertTrue(EmpMachines.burst(h.getLevel(), top, 2, null).equals(List.of(be.getBlockPos())) && be.stopped() && be.energy().getEnergyStored() < 100000, "a burst on its doors stops the whole, once");
            EmpStops.stop(h.getLevel(), be.getBlockPos(), 1);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void it_works_in_floors_walls_and_ceilings(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            List<HiddenBaseBlockEntity> all = new ArrayList<>();
            Direction[] ways = Direction.values();
            BlockPos[] places = {new BlockPos(3, 6, 3), new BlockPos(8, 3, 3), new BlockPos(15, 4, 5), new BlockPos(3, 3, 7), new BlockPos(10, 4, 9), new BlockPos(14, 3, 8)};
            for (int i = 0; i < 6; i++) { // in the air: what they lie in does not matter to them
                BlockPos at = places[i];
                HiddenBaseBlock block = i % 2 == 0 ? HiddenBaseGameTests.small() : HiddenBaseGameTests.large();
                BlockState s = block.defaultBlockState().setValue(HiddenBaseBlock.FACING, ways[i]);
                h.setBlock(at, s);
                block.setPlacedBy(h.getLevel(), h.absolutePos(at), s, p, ItemStack.EMPTY);
                HiddenBaseBlockEntity be = (HiddenBaseBlockEntity) h.getBlockEntity(at);
                be.energy().set(100000);
                h.assertTrue(be.set(TurretAiGameTests.mantis(), p) == null, "a turret goes in facing " + ways[i]);
                all.add(be);
            }
            for (HiddenBaseBlockEntity be : all) knock(h, be);
            h.startSequence().thenIdle(OPENS + 5).thenExecute(() -> {
                for (HiddenBaseBlockEntity be : all) {
                    Direction facing = be.mount().facing();
                    Level level = h.getLevel();
                    h.assertTrue(be.raised() && bodies(h, be) == (be.size() == 2 ? 8 : 2), "it comes up facing " + facing + ": " + bodies(h, be));
                    AABB whole = null;
                    double volume = 0;
                    for (BlockPos at : be.bodies()) {
                        VoxelShape shape = level.getBlockState(at).getShape(level, at, CollisionContext.empty());
                        AABB box = shape.bounds().move(at);
                        volume += box.getXsize() * box.getYsize() * box.getZsize();
                        whole = whole == null ? box : whole.minmax(box);
                        h.assertTrue(TurretHits.at(level, at) == be, "each of its blocks is the turret");
                    }
                    Vec3 out = Vec3.atLowerCornerOf(facing.getNormal());
                    h.assertTrue(near(volume, 0.75 * 0.75 * 1.5) && whole.getCenter().distanceTo(be.stand().add(out.scale(0.25))) < 1e-6, "a turret's size, in the middle before its doors: " + volume);
                    Vec3 pivot = be.stand().add(out.scale(0.4));
                    Direction side = facing.getAxis().isVertical() ? Direction.EAST : Direction.UP;
                    Vec3 low = pivot.add(Vec3.atLowerCornerOf(side.getNormal()).scale(2.2)).subtract(out.scale(1.5));
                    h.assertTrue(FieldOfFire.first(level, pivot, pivot.add(out.scale(1.4)), be.getBlockPos(), be.getBlockPos().relative(facing)) == null, "nothing of its own is in its shots' way facing " + facing);
                    h.assertTrue(FieldOfFire.first(level, low, pivot, BlockPos.ZERO, BlockPos.ZERO) != null, "but it is in everyone else's");
                }
                // whoever breaks the turret's place by a command has it fall out, once, and nothing of it is left standing
                HiddenBaseBlockEntity one = all.get(0);
                h.getLevel().removeBlock(one.bodies().get(3), false);
                h.assertTrue(one.turret().isEmpty() && bodies(h, one) == 0 && !one.raised() && HiddenBaseGameTests.dropped(h.getLevel(), one.getBlockPos(), ModItems.ANTI_PERSONNEL_TURRET.get()) == 1, "its place broken, it falls out");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void whoever_stands_on_its_doors_is_lifted_and_its_side_can_fire_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, p);
            Zombie on = TurretAiGameTests.mob(h, EntityType.ZOMBIE, 5.5, 5.5, 20);
            Vec3 up = h.absoluteVec(new Vec3(5.5, 5, 5.5));
            on.setPos(up);
            knock(h, be);
            h.startSequence().thenIdle(105).thenExecute(() -> {
                h.assertTrue(be.raised() && near(on.getY(), up.y + 1.5), "it is lifted onto the turret: " + (on.getY() - up.y));
                for (BlockPos at : be.bodies()) h.assertTrue(h.getLevel().getBlockState(at).getCollisionShape(h.getLevel(), at).bounds().equals(h.getLevel().getBlockState(at).getShape(h.getLevel(), at).bounds()), "whoever walks into it meets the shape it has");
                on.discard();
                p.setPos(h.absoluteVec(new Vec3(8.2, 2, 8.2)));
                BlockPos top = be.bodies().get(1);
                InteractionResult r = h.getLevel().getBlockState(top).use(h.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(top), Direction.UP, top, false));
                h.assertTrue(r.consumesAction() && Gunners.base(p) == be, "a click on the raised turret gives its controls");
            }).thenIdle(HiddenBaseBlockEntity.STAYS + 20).thenExecute(() -> {
                h.assertTrue(be.raised() && Gunners.base(p) == be, "it stays up while someone fires it");
                Gunners.letGo(p);
            }).thenIdle(HiddenBaseBlockEntity.STAYS + 5).thenExecute(() -> h.assertTrue(!be.raised(), "and sinks once they let go")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_hub_reaches_it_by_cable_and_taking_control_opens_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.raider(h, 12.5, 2, 11.2); // in the world: only then does their game have the turret
            TurretHubBlockEntity hub = TurretHubGameTests.hub(h, new BlockPos(12, 2, 9), p);
            HiddenBaseBlockEntity be = hidden(h, p);
            for (int x = 7; x <= 12; x++) TurretHubGameTests.cable(h, new BlockPos(x, 2, 8)); // to the Hub's back
            TurretHubGameTests.cable(h, new BlockPos(7, 2, 7), new BlockPos(7, 2, 6)); // and to the far side of the base from its main space
            TurretAiGameTests.ai(h, AT.below(), p);
            ServerPlayer[] foe = new ServerPlayer[1];
            h.startSequence().thenIdle(45).thenExecute(() -> {
                h.assertTrue(TurretHubGameTests.way(hub, be) != null, "the Hub's cable joins it at any of its blocks");
                TurretHubOrderGameTests.open(h, p, hub);
                h.assertTrue(com.mrgregles.bsp_weapons.network.TurretHubActionPacket.of(hub.getBlockPos(), com.mrgregles.bsp_weapons.network.TurretHubActionPacket.HOLD, be.getBlockPos(), true).apply(p) == null && be.held(), "the Hub has it hold its fire");
                foe[0] = raider(h, 8.5, 5.5);
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.mind().ai() != null && be.shut(), "told to hold its fire it opens for nobody");
                TurretAiGameTests.gone(foe[0]);
                TurretHubOrderGameTests.open(h, p, hub);
                Component no = com.mrgregles.bsp_weapons.network.TurretHubActionPacket.of(hub.getBlockPos(), com.mrgregles.bsp_weapons.network.TurretHubActionPacket.TAKE, be.getBlockPos(), true).apply(p);
                h.assertTrue(Gunners.base(p) == be && be.shut(), "its controls are taken while it is shut: " + TurretHealthGameTests.why(no));
                Gunners.trigger(p, true);
            }).thenIdle(40).thenExecute(() -> {
                h.assertTrue(!be.shut() && !be.raised() && TurretAiGameTests.shots(h).isEmpty() && be.gun().heat() == 0, "it opens, and does not fire on its way");
                Gunners.trigger(p, true);
            }).thenIdle(OPENS - 30).thenExecute(() -> {
                h.assertTrue(be.raised() && be.gun().heat() > 0, "up, it fires");
                Gunners.letGo(p);
                TurretAiGameTests.gone(p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_hub_gives_no_control_of_one_that_cannot_open(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.raider(h, 12.5, 2, 11.2);
            TurretHubBlockEntity hub = TurretHubGameTests.hub(h, new BlockPos(12, 2, 9), p);
            hub.fit(TurretHubGameTests.one(TurretHubGameTests.volley()));
            HiddenBaseBlockEntity be = hidden(h, p);
            for (int x = 7; x <= 12; x++) TurretHubGameTests.cable(h, new BlockPos(x, 2, 8));
            TurretHubGameTests.cable(h, new BlockPos(7, 2, 7), new BlockPos(7, 2, 6), new BlockPos(10, 2, 7));
            TurretBaseBlockEntity other = TurretAiGameTests.base(h, new BlockPos(10, 2, 6), TurretAiGameTests.yoke(), p);
            BlockPos lid = AT.offset(0, 3, 0);
            h.setBlock(lid, Blocks.STONE);
            h.startSequence().thenIdle(45).thenExecute(() -> {
                h.assertTrue(TurretHubGameTests.way(hub, be) != null && TurretHubGameTests.way(hub, other) != null, "the Hub has both");
                h.assertTrue(TurretHubGameTests.why(hub.take(p, be.getBlockPos())).equals("blocked") && Gunners.base(p) == null, "a block on its doors: no control, and it says why");
                hub.mark(p, be.getBlockPos(), true);
                h.assertTrue(hub.take(p, other.getBlockPos()) == null, "the one in the open is taken");
                Gunners.volley(p, true);
                h.assertTrue(other.gun().inVolley() && !be.gun().inVolley(), "and the shut one joins no volley");
                Gunners.letGo(p);
                h.setBlock(lid, Blocks.AIR);
                h.assertTrue(hub.take(p, be.getBlockPos()) == null && Gunners.base(p) == be, "with its doors free it is taken");
            }).thenIdle(20).thenExecute(() -> {
                h.assertTrue(!be.shut() && !be.raised() && Gunners.base(p) == be, "it opens");
                h.setBlock(lid, Blocks.STONE);
            }).thenIdle(3).thenExecute(() -> {
                h.assertTrue(Gunners.base(p) == null, "a block set on its doors as they open: its gunner is let go");
                TurretAiGameTests.gone(p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_warden_over_any_block_of_it_answers_for_the_whole(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = hidden(h, owner(h));
            Vec3 top = Vec3.atCenterOf(h.absolutePos(AT.offset(2, 4, 2)));
            for (int off : new int[]{6, 7}) { // six from its main space is four from its far side
                BlockPos at = AT.offset(off, 0, 0);
                com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity warden = WardenGameTests.warden(h, at, 2, 1);
                EmpMachines.burst(h.getLevel(), top, 2, null);
                int left = EmpStops.left(h.getLevel(), be.getBlockPos());
                h.assertTrue(warden.charges() == (off == 6 ? 1 : 2), "it answers from " + off + " blocks: " + warden.charges());
                h.assertTrue(left == (off == 6 ? 140 : 200), "a covered one is stopped for seven seconds, another for ten: " + left);
                h.setBlock(at, Blocks.AIR);
            }
            EmpStops.stop(h.getLevel(), be.getBlockPos(), 1);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void shut_it_does_not_tell_a_stranger_who_digs_that_a_turret_is_in_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 8, 2, 5);
            HiddenBaseBlockEntity be = hidden(h, p);
            List<String> told = lines(h, foe);
            BlockPos wall = be.spaces().get(2);
            be.getBlockState().getBlock().attack(h.getLevel().getBlockState(wall), h.getLevel(), wall, foe);
            h.assertTrue(told.isEmpty(), "shut, it says nothing: " + told);
            knock(h, be);
            h.runAfterDelay(5, () -> {
                be.getBlockState().getBlock().attack(h.getLevel().getBlockState(wall), h.getLevel(), wall, foe);
                h.assertTrue(!be.hushed() && told.equals(List.of("message.bsp_weapons.turret_base.shoot_it")), "open, it says why they get nowhere: " + told);
                h.succeed();
            });
        });
    }

    /** What is said to this player over their hotbar or in chat, by its key. */
    private static List<String> lines(GameTestHelper h, ServerPlayer p) {
        List<String> all = new ArrayList<>();
        new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(), p.connection.connection, p) {
            @Override
            public void send(net.minecraft.network.protocol.Packet<?> packet) {
                send(packet, null);
            }

            @Override
            public void send(net.minecraft.network.protocol.Packet<?> packet, @javax.annotation.Nullable net.minecraft.network.PacketSendListener after) {
                if (packet instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket s && s.content().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) all.add(t.getKey());
            }
        };
        return all;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void neither_a_wrench_nor_a_base_set_beside_it_tells_a_stranger_what_it_is(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 9, 2, 5);
            HiddenBaseBlockEntity be = hidden(h, p);
            h.assertTrue(HiddenBaseBlock.unknown(be, foe) && !HiddenBaseBlock.unknown(be, p), "shut, only its own side knows it");
            List<String> foes = lines(h, foe), ours = lines(h, p);
            for (ServerPlayer who : List.of(foe, p)) for (net.minecraft.world.level.block.Block b : List.of(ModBlocks.TURRET_BASE.get(), HiddenBaseGameTests.small())) {
                BlockPos ground = h.absolutePos(new BlockPos(7, 1, 5));
                var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false);
                h.assertTrue(b.getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(who, net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(b), hit)) == null, "no base goes beside it");
            }
            h.assertTrue(foes.equals(List.of("message.bsp_weapons.turret_base.not_here", "message.bsp_weapons.hidden_base.not_here")), "a stranger is not told that a base is near: " + foes);
            h.assertTrue(ours.equals(List.of("message.bsp_weapons.turret_base.too_close", "message.bsp_weapons.hidden_base.too_close")), "its own side is: " + ours);
            knock(h, be);
            h.runAfterDelay(5, () -> {
                h.assertTrue(!be.shut() && !HiddenBaseBlock.unknown(be, foe), "open, everyone sees what it is");
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_turret_knocked_off_it_falls_before_its_doors(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = hidden(h, owner(h));
            knock(h, be);
            h.startSequence().thenIdle(OPENS + 5).thenExecute(() -> {
                h.assertTrue(be.raised(), "it is up");
                h.getLevel().removeBlock(be.bodies().get(0), false);
                List<net.minecraft.world.entity.item.ItemEntity> fell = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(6), i -> i.getItem().is(ModItems.ANTI_PERSONNEL_TURRET.get()));
                h.assertTrue(fell.size() == 1 && be.turret().isEmpty(), "it falls off, once: " + fell.size());
                h.assertTrue(fell.get(0).position().distanceTo(be.stand()) < 1 && !be.spaces().contains(fell.get(0).blockPosition()), "where it stood, not in the machine: " + fell.get(0).position() + ", it stood at " + be.stand());
                fell.get(0).discard();
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void stopped_as_it_opens_its_doors_stand_still_for_clients_too(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = hidden(h, owner(h));
            knock(h, be);
            h.startSequence().thenIdle(20).thenExecute(() -> {
                h.assertTrue(!be.shut() && !be.raised() && be.getUpdateTag().getByte("Going") == 1, "it opens");
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 60);
                h.assertTrue(be.stopped() && be.getUpdateTag().getByte("Going") == 0, "an EMP: clients are told that its doors stand");
            }).thenIdle(70).thenExecute(() -> h.assertTrue(!be.stopped() && be.getUpdateTag().getByte("Going") != 0, "and that they move again after it")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "hidden_door_quiet", timeoutTicks = 400)
    public void a_hit_on_one_that_cannot_open_is_not_heard(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = hidden(h, owner(h));
            Vec3 at = Vec3.atCenterOf(be.getBlockPos());
            BlockPos lid = AT.offset(0, 3, 0);
            h.setBlock(lid, Blocks.STONE);
            long before = MachineSoundGameTests.heardNear(at, ModSounds.TURRET_HIT, 3);
            knock(h, be);
            h.assertTrue(lost(be) > 0 && MachineSoundGameTests.heardNear(at, ModSounds.TURRET_HIT, 3) == before, "a block on its doors: hurt, and nobody hears it");
            h.setBlock(lid, Blocks.AIR);
            knock(h, be);
            h.assertTrue(MachineSoundGameTests.heardNear(at, ModSounds.TURRET_HIT, 3) == before + 1, "one that opens for it is heard");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void shut_it_sends_nothing_as_its_charge_goes_up_and_down(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = hidden(h, owner(h));
            h.runAfterDelay(2, () -> {
                be.energy().spend(40000);
                h.assertTrue(!told(h, be), "shut, its charge is nobody's business");
                knock(h, be);
                h.runAfterDelay(5, () -> {
                    be.energy().spend(40000);
                    h.assertTrue(!be.shut() && told(h, be), "open, it is told");
                    h.succeed();
                });
            });
        });
    }

    /** Whether clients will be sent this block's news at the end of the tick. */
    private static boolean told(GameTestHelper h, HiddenBaseBlockEntity be) {
        try {
            BlockPos at = be.getBlockPos();
            var map = h.getLevel().getChunkSource().chunkMap;
            var find = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(net.minecraft.server.level.ChunkMap.class, "m_140327_", long.class);
            Object holder = find.invoke(map, new net.minecraft.world.level.ChunkPos(at).toLong());
            var f = net.minecraft.server.level.ChunkHolder.class.getDeclaredField("changedBlocksPerSection");
            f.setAccessible(true);
            var all = (it.unimi.dsi.fastutil.shorts.ShortSet[]) f.get(holder);
            var here = all[h.getLevel().getSectionIndex(at.getY())];
            return here != null && here.contains(net.minecraft.core.SectionPos.sectionRelativePos(at));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void its_own_side_does_not_take_it_down_in_a_fight_to_set_it_up_afresh(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 9, 2, 5);
            HiddenBaseBlockEntity be = hidden(h, p);
            TurretHealthGameTests.takesTime(h, be, p, foe);
        });
    }

    // ---- hits

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void shut_a_hit_does_half_and_opens_it_and_up_it_does_all(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 15, 2, 5);
            HiddenBaseBlockEntity be = hidden(h, HiddenBaseGameTests.large(), AT, TurretAiGameTests.turret("light_turret_chassis", "turret_laser_barrel", "turret_full_shield"), p);
            Level level = h.getLevel();
            for (BlockPos at : be.spaces()) h.assertTrue(TurretHits.at(level, at) == be, "every wall of it is it");
            Vec3 way = new Vec3(-1, 0, 0);
            double shield = be.sheet().get(Stat.SHIELD);
            h.assertTrue(shield > 10 && be.health().shield() == 0 || be.health().shield() > 0, "it has a shield");
            h.startSequence().thenIdle(200).thenExecute(() -> {
                double had = be.health().shield();
                h.assertTrue(had > 5 && be.shut(), "charged while it is shut: " + had);
                BlockPos wall = be.spaces().get(2);
                TurretHits.shot(h.getLevel(), wall, 10, Vec3.atCenterOf(wall), way, p);
                h.assertTrue(lost(be) == 0, "its own side does it no harm");
                TurretHits.shot(h.getLevel(), wall, 10, Vec3.atCenterOf(wall), way, foe);
                h.assertTrue(near(lost(be), 5) && be.health().shield() == had, "a shot at a shut wall does half, past the folded shield: " + lost(be));
                TurretHits.blast(h.getLevel(), be.stand(), 4, 10, foe);
                double felt = lost(be) - 5;
                h.assertTrue(felt > 0 && felt < 5.01, "a blast on its doors does half as well: " + felt);
                TurretHits.blast(h.getLevel(), Vec3.atCenterOf(be.spaces().get(26)).add(0.9, 0, 0), 1, 10, foe);
                h.assertTrue(lost(be) - 5 - felt > 0.5, "and a small one at the corner furthest from its main space: " + (lost(be) - 5 - felt));
            }).thenIdle(3).thenExecute(() -> h.assertTrue(!be.shut(), "it opens for a hit, with nobody it senses and no AI block")).thenIdle(OPENS).thenExecute(() -> {
                h.assertTrue(be.raised(), "it is up");
                double had = be.health().shield(), was = lost(be);
                TurretHits.shot(h.getLevel(), be.bodies().get(0), 4, be.stand(), way, foe);
                h.assertTrue(near(be.health().shield(), had - 4) && near(lost(be), was), "up, its shield takes the hit, and all of it");
                TurretHits.shot(h.getLevel(), be.bodies().get(0), 1000000, be.stand(), way, foe);
                h.assertTrue(be.health().wrecked() || be.health().shield() == 0, "and gives way");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void nobody_else_mines_it_while_a_working_turret_is_in_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 8, 2, 5);
            for (ServerPlayer x : new ServerPlayer[]{p, foe}) x.getInventory().setItem(x.getInventory().selected, new ItemStack(net.minecraft.world.item.Items.NETHERITE_PICKAXE));
            HiddenBaseBlockEntity be = hidden(h, p);
            ServerLevel level = h.getLevel();
            Explosion blast = new Explosion(level, null, 0, 0, 0, 4, false, Explosion.BlockInteraction.DESTROY);
            WitherBoss wither = EntityType.WITHER.create(level);
            for (BlockPos at : be.spaces()) {
                BlockState s = level.getBlockState(at);
                h.assertTrue(s.getDestroyProgress(foe, level, at) == 0 && !TurretHealthGameTests.breaks(h, at, foe), "a raider makes no headway on any of it");
                h.assertTrue(s.getDestroyProgress(p, level, at) > 0 && TurretHealthGameTests.breaks(h, at, p), "its owner does");
                h.assertTrue(s.getExplosionResistance(level, at, blast) == 3600000 && !s.canEntityDestroy(level, at, wither) && ((Guarded) s.getBlock()).guarded(level, at, s), "no blast, Wither or machine takes it either");
            }
            level.explode(null, be.stand().x, be.stand().y, be.stand().z, 6, Level.ExplosionInteraction.TNT);
            h.assertTrue(HiddenBaseGameTests.left(level, be.getBlockPos()) == 27 && lost(be) > 0, "TNT on its doors hurts the turret and breaks nothing");
            BlockPos corner = be.spaces().get(26);
            h.assertTrue(level.getBlockState(corner).getDestroyProgress(p, level, corner) == 0, "just hit, its own side cannot mine it either");
            TurretHits.shot(level, corner, 1e6, be.middle(), new Vec3(1, 0, 0), foe);
            h.assertTrue(be.health().wrecked(), "wrecked");
            BlockState s = level.getBlockState(corner);
            h.assertTrue(s.getDestroyProgress(foe, level, corner) > 0 && TurretHealthGameTests.breaks(h, corner, foe) && s.getExplosionResistance(level, corner, blast) < 100 && s.canEntityDestroy(level, corner, wither), "with a wreck in it anyone does");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void mined_it_gives_back_itself_its_turret_and_its_rounds_and_a_copy_doubles_nothing(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, p);
            Level level = h.getLevel();
            int rounds = be.roundsLeft();
            knock(h, be);
            h.startSequence().thenIdle(105).thenExecute(() -> {
                h.assertTrue(be.raised() && bodies(h, be) == 2, "it is up");
                HiddenBaseGameTests.dropped(level, be.getBlockPos(), ModItems.TURRET_ROUND.get());
                level.destroyBlock(be.spaces().get(13), true);
                h.assertTrue(HiddenBaseGameTests.left(level, be.getBlockPos()) == 0 && !level.getBlockState(h.absolutePos(AT.offset(1, 3, 1))).is(ModBlocks.TURRET_BODY.get()) && !level.getBlockState(h.absolutePos(AT.offset(1, 4, 1))).is(ModBlocks.TURRET_BODY.get()), "all of it goes, the turret's place too");
                List<ItemStack> all = new ArrayList<>();
                for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(be.getBlockPos()).inflate(9))) {
                    all.add(e.getItem());
                    e.discard();
                }
                h.assertTrue(count(all, HiddenBaseGameTests.large().asItem()) == 1 && count(all, ModItems.ANTI_PERSONNEL_TURRET.get()) == 1 && rounds > 0 && count(all, ModItems.TURRET_ROUND.get()) == rounds, "one base, one turret, its rounds: " + all);
                HiddenBaseBlockEntity other = hidden(h, p);
                other.clearContent();
                h.setBlock(AT, Blocks.AIR);
                h.assertTrue(HiddenBaseGameTests.dropped(level, be.getBlockPos(), ModItems.ANTI_PERSONNEL_TURRET.get()) == 0, "one whose content is cleared, as a copying command does, drops none");
            }).thenSucceed();
        });
    }

    private static int count(List<ItemStack> all, net.minecraft.world.item.Item item) {
        return all.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    // ---- using it

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void its_side_puts_a_turret_and_rounds_in_and_takes_the_turret_out(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 8, 2, 5);
            BlockPos at = h.absolutePos(AT);
            HiddenBaseGameTests.stand(h, HiddenBaseGameTests.small(), AT, p);
            HiddenBaseBlockEntity be = (HiddenBaseBlockEntity) h.getBlockEntity(AT);
            BlockPos cell = be.spaces().get(7);
            ItemStack big = TurretAiGameTests.yoke(), small = TurretAiGameTests.mantis();
            HiddenBaseGameTests.click(h, p, cell, Direction.UP, big, false);
            h.assertTrue(be.turret().isEmpty() && big.getCount() == 1 && "too_big".equals(TurretHealthGameTests.why(be.set(big, p))), "the small one has no room for a Heavy Chassis");
            HiddenBaseGameTests.click(h, foe, cell, Direction.UP, small, false);
            h.assertTrue(be.turret().isEmpty() && small.getCount() == 1, "nobody else puts one in");
            HiddenBaseGameTests.click(h, p, cell, Direction.UP, small, false);
            h.assertTrue(!be.turret().isEmpty() && small.isEmpty() && be.shut(), "a click with a turret puts it in");
            ItemStack rounds = new ItemStack(ModItems.TURRET_ROUND.get(), 40);
            HiddenBaseGameTests.click(h, p, cell, Direction.UP, rounds, false);
            h.assertTrue(rounds.isEmpty() && be.roundsLeft() == 40, "a click with rounds loads them");
            for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
            rounds = new ItemStack(ModItems.TURRET_ROUND.get(), 40);
            HiddenBaseGameTests.click(h, p, cell, Direction.UP, rounds, false);
            h.assertTrue(rounds.getCount() == 40, "as many as there is room for");
            foe.getInventory().setItem(foe.getInventory().selected, TurretHealthGameTests.wrench(TurretWrenchItem.Mode.PICK_UP));
            h.assertTrue(TurretHealthGameTests.use(h, foe, cell) == InteractionResult.PASS && !be.turret().isEmpty(), "to anyone else a wrench does nothing on it, as on the block it looks like");
            p.getInventory().clearContent();
            p.getInventory().setItem(p.getInventory().selected, TurretHealthGameTests.wrench(TurretWrenchItem.Mode.TURN));
            Direction front = be.mount().front();
            TurretHealthGameTests.use(h, p, cell);
            h.assertTrue(be.mount().front() != front && be.mount().facing() == Direction.UP, "the wrench turns the turret");
            p.getCooldowns().removeCooldown(ModItems.TURRET_WRENCH.get());
            p.getInventory().setItem(p.getInventory().selected, TurretHealthGameTests.wrench(TurretWrenchItem.Mode.PICK_UP));
            TurretHealthGameTests.use(h, p, cell);
            h.assertTrue(be.turret().isEmpty() && p.getInventory().countItem(ModItems.ANTI_PERSONNEL_TURRET.get()) == 1, "takes it out");
            p.getCooldowns().removeCooldown(ModItems.TURRET_WRENCH.get());
            TurretHealthGameTests.use(h, p, cell);
            h.assertTrue(HiddenBaseGameTests.left(h.getLevel(), at) == 0 && p.getInventory().countItem(HiddenBaseGameTests.small().asItem()) == 1 && p.getInventory().countItem(ModItems.TURRET_ROUND.get()) == 512, "and then the whole base and its rounds");
            h.succeed();
        });
    }

    /** With Region Guard loaded, no turret goes in that would come up in ground its side may not build on; without it, everywhere is allowed. */
    @GameTest(template = EMPTY, batch = "region_guard", timeoutTicks = 400)
    public void no_turret_goes_in_that_would_rise_into_a_region_closed_to_them(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            String region = "weapons_test_hidden_door";
            boolean guarded = com.mrgregles.bsp_weapons.compat.RegionGuard.installed();
            HiddenBaseBlockEntity be = hidden(h, HiddenBaseGameTests.large(), AT, ItemStack.EMPTY, p);
            if (guarded) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
            try {
                if (guarded) {
                    String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(AT.offset(1, 4, 1)), h.absolutePos(AT.offset(1, 4, 1)));
                    h.assertTrue(made == null, "the region is drawn: " + made);
                }
                h.assertTrue((be.set(TurretAiGameTests.yoke(), p) != null) == guarded && be.turret().isEmpty() == guarded, guarded ? "its head would be in the region" : "it goes in");
            } finally {
                if (guarded) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void ai_blocks_cables_and_pipes_join_it_on_every_side_but_its_doors(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, p);
            for (BlockPos in : be.spaces()) for (Direction d : Direction.values()) {
                if (be.spaces().contains(in.relative(d))) continue;
                var there = h.getLevel().getBlockEntity(in);
                boolean open = d != Direction.UP;
                h.assertTrue(there.getCapability(ForgeCapabilities.ENERGY, d).isPresent() == open && there.getCapability(ForgeCapabilities.ITEM_HANDLER, d).isPresent() == open, "pipes and cables reach it by its " + d + " side" + (open ? "" : " not"));
            }
            BlockPos over = AT.offset(1, 3, 1);
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, new BlockPos(9, 2, 5), p);
            TurretAiGameTests.cable(h, new BlockPos(8, 2, 5), new BlockPos(8, 3, 5), new BlockPos(8, 4, 5), new BlockPos(8, 5, 5), new BlockPos(7, 5, 5), new BlockPos(6, 5, 5));
            h.startSequence().thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.mind().ai() == null, "a cable on its doors does not join it");
                TurretAiGameTests.cable(h, new BlockPos(7, 4, 5));
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.mind().ai() == ai && ai.base() == be, "one on its side does, at any of its blocks");
                TurretAiGameTests.ai(h, AT.offset(2, -1, 2), p);
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.mind().ai() == h.getBlockEntity(AT.offset(2, -1, 2)), "and an AI block under any of them comes first");
            }).thenSucceed();
        });
    }

    // ---- what others are told

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void shut_it_tells_no_client_of_its_turret_and_never_whose_it_is(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = hidden(h, p);
            AtomicInteger told = new AtomicInteger();
            Consumer<TurretPosePacket> pose = TurretPosePacket.SENT;
            Consumer<TurretHealthPacket> health = TurretHealthPacket.SENT;
            TurretPosePacket.SENT = pose.andThen(x -> { if (x.pos().equals(be.getBlockPos())) told.incrementAndGet(); });
            TurretHealthPacket.SENT = health.andThen(x -> { if (x.pos().equals(be.getBlockPos())) told.incrementAndGet(); });
            TurretAiGameTests.ai(h, AT.below(), p);
            CompoundTag tag = be.getUpdateTag();
            h.assertTrue(java.util.Set.of("Turn", "Open", "Going", "Up").containsAll(tag.getAllKeys()), "a client is told how it lies and that it is shut, and no more: " + tag.getAllKeys());
            h.startSequence().thenIdle(60).thenExecute(() -> {
                TurretPosePacket.send(h.getLevel(), be, true);
                TurretHealthPacket.send(h.getLevel(), be, 0, Vec3.ZERO);
                h.assertTrue(be.mind().ready() && told.get() == 0, "nothing is told of a turret that works in it");
                knock(h, be);
            }).thenIdle(3).thenExecute(() -> {
                TurretPosePacket.SENT = pose;
                TurretHealthPacket.SENT = health;
                CompoundTag open = be.getUpdateTag();
                h.assertTrue(told.get() == 0 && open.contains("Turret") && open.getByte("Going") == 1, "opening, they are told of the turret");
                h.assertTrue(!open.contains("Owner") && !open.contains("OwnerName"), "but not whose it is");
                CompoundTag kept = be.saveWithoutMetadata();
                HiddenBaseBlockEntity again = new HiddenBaseBlockEntity(be.getBlockPos(), be.getBlockState());
                again.load(kept);
                h.assertTrue(p.getUUID().equals(again.owner()) && again.open(1) == be.open(1) && again.open(1) > 0 && !again.turret().isEmpty() && again.mount().equals(be.mount()), "saved, it keeps all of it");
            }).thenSucceed();
        });
    }

    // ---- the totem

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 500)
    public void shut_or_up_it_is_one_of_the_three_at_a_totem_and_opens_for_no_thief_it_may_not_shoot(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(13, 2, 9);
            BspCore.Totem totem = TurretAiGameTests.totem(h, at, p);
            BlockPos[] three = {new BlockPos(10, 2, 11), new BlockPos(16, 2, 11), new BlockPos(16, 2, 6)};
            List<TurretBaseBlockEntity> all = new ArrayList<>();
            for (BlockPos b : three) {
                all.add(TurretAiGameTests.base(h, b, TurretAiGameTests.turret("light_turret_chassis", "turret_laser_barrel", "turret_drive"), p));
                TurretAiGameTests.ai(h, b.below(), p);
            }
            HiddenBaseBlockEntity be = hidden(h, HiddenBaseGameTests.small(), new BlockPos(7, 2, 7), TurretAiGameTests.turret("light_turret_chassis", "turret_laser_barrel", "turret_drive"), p);
            TurretAiGameTests.ai(h, new BlockPos(7, 1, 7), p);
            ServerPlayer thief = raider(h, 13.5, 7.5);
            h.startSequence().thenIdle(45).thenExecute(() -> {
                List<BlockPos> now = TotemWatch.three(h.getLevel(), totem);
                h.assertTrue(now.size() == 3 && !now.contains(be.getBlockPos()) && be.mind().ready(), "it is the fourth: " + now);
                h.assertTrue(be.middle().distanceTo(thief.getBoundingBox().getCenter()) < 8 && be.shut(), "and stays shut for the thief beside it");
                all.get(0).energy().set(0);
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).contains(be.getBlockPos()), "with one of them out of power, it is one of the three, shut or not");
                h.assertTrue(!be.shut(), "and opens");
                TurretAiGameTests.gone(thief);
                h.setBlock(at, Blocks.AIR);
            }).thenSucceed();
        });
    }
}
