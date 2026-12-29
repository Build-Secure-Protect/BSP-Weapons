package com.mrgregles.bsp_weapons.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlock;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseMenu;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.weapon.TurretShotEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * WP-18f, a turret fired by hand (D755 to D760): who may take its controls and what makes them let go, a gun that follows their
 * look at its own speed and in its own arc, its rate, its cost, its heat, and what its shots do and do not do.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretGunnerGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_gunner";
    /** The base, its front along x, and the wall that stops its shots at the end of the test's own space. */
    private static final BlockPos AT = new BlockPos(4, 3, 5);
    private static final int WALL = 20;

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

    private static int turn(Direction facing, Direction front) {
        for (int i = 0; i < 4; i++) if (TurretMount.of(facing, i).front() == front) return i;
        throw new IllegalArgumentException(front + " is no front of a base facing " + facing);
    }

    /** A loaded, powered turret on a base at {@code at}, its front along x, with the wall behind its targets. */
    private static TurretBaseBlockEntity manned(GameTestHelper h, BlockPos at, ItemStack turret, ServerPlayer owner) {
        for (int y = 1; y < 9; y++) for (int z = 0; z < 12; z++) h.setBlock(new BlockPos(WALL, y, z), Blocks.STONE);
        h.setBlock(at, TurretBaseBlock.standing(TurretMount.of(Direction.UP, turn(Direction.UP, Direction.EAST))));
        TurretBaseBlockEntity be = (TurretBaseBlockEntity) h.getBlockEntity(at);
        be.own(owner);
        var no = be.set(turret, owner);
        h.assertTrue(no == null, "the turret is set: " + (no == null ? "" : no.getString()));
        be.energy().set(100000);
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
        return be;
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(3.5, 3, 7.5)));
        return p;
    }

    /** Right-clicks a block with an empty hand, as the server hears it. */
    private static void click(GameTestHelper h, ServerPlayer p, BlockPos at) {
        BlockPos pos = h.absolutePos(at);
        h.getLevel().getBlockState(pos).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static boolean holds(TurretBaseBlockEntity be, ServerPlayer p) {
        return p.getUUID().equals(be.gun().gunner()) && Gunners.base(p) == be;
    }

    /** Turns the player's look so that, from over the barrels, it is on {@code target}. */
    private static void look(ServerPlayer p, TurretBaseBlockEntity be, Vec3 target) {
        TurretSpec spec = TurretItem.specOf(be.turret());
        BlockPos at = be.getBlockPos();
        TurretAim.Pose there = TurretAim.towards(be.mount(), target.subtract(TurretAim.pivot(at, be.mount(), spec)), true, TurretAim.Pose.REST);
        look(p, target.subtract(TurretAim.eye(at, be.mount(), spec, there)));
    }

    private static void look(ServerPlayer p, Vec3 way) {
        p.setYRot((float) -Math.toDegrees(Math.atan2(way.x, way.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z))));
    }

    private static double off(TurretBaseBlockEntity be, Vec3 target) {
        Vec3 to = target.subtract(TurretAim.pivot(be.getBlockPos(), be.mount(), TurretItem.specOf(be.turret()))).normalize();
        return Math.toDegrees(Math.acos(Math.min(1, to.dot(TurretAim.way(be.mount(), be.gun().pose())))));
    }

    private static Pig pig(GameTestHelper h, double x, double y, double z) {
        Pig pig = EntityType.PIG.create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        pig.moveTo(at.x, at.y, at.z, 0, 0);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        pig.setHealth(1000);
        h.getLevel().addFreshEntity(pig);
        return pig;
    }

    private static List<TurretShotEntity> shots(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(TurretShotEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24))).inflate(1));
    }

    private static void run(GameTestHelper h, Runnable test) {
        TestPlayers.removeMobs(h);
        TestGround.whenRunning(h, test);
    }

    private static boolean near(double a, double b, double by) {
        return Math.abs(a - b) <= by;
    }

    // ---- the controls

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_click_on_the_turret_gives_its_controls_and_one_on_its_base_its_screen(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
            p.startUsingItem(InteractionHand.MAIN_HAND);
            click(h, p, AT.above());
            h.assertTrue(holds(be, p) && !(p.containerMenu instanceof TurretBaseMenu), "the turret itself gives its controls and no screen");
            h.assertTrue(!p.isUsingItem(), "and what was drawn in the hand is let down");
            click(h, p, AT.above());
            h.assertTrue(holds(be, p), "a second click keeps them");
            Gunners.letGo(p);
            h.assertTrue(be.gun().gunner() == null && Gunners.base(p) == null, "let go");
            click(h, p, AT);
            h.assertTrue(p.containerMenu instanceof TurretBaseMenu && be.gun().gunner() == null, "the base opens its screen");
            p.closeContainer();
            p.setShiftKeyDown(true);
            click(h, p, AT.above());
            h.assertTrue(p.containerMenu instanceof TurretBaseMenu && be.gun().gunner() == null, "and so does the turret to one who sneaks");
            p.closeContainer();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_stranger_a_machine_and_a_second_gunner_are_refused(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer owner = player(h), stranger = player(h), admin = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), owner);
            click(h, stranger, AT.above());
            h.assertTrue(be.gun().gunner() == null, "a stranger gets nothing");
            click(h, FakePlayerFactory.get(h.getLevel(), new GameProfile(owner.getUUID(), "machine")), AT.above());
            h.assertTrue(be.gun().gunner() == null, "nor does a machine that clicks in the owner's name");
            TestPlayers.setMode(admin, GameType.CREATIVE);
            click(h, admin, AT.above());
            h.assertTrue(holds(be, admin), "an admin does");
            click(h, owner, AT.above());
            h.assertTrue(holds(be, admin) && Gunners.base(owner) == null, "and while they hold it nobody else can, its owner either");
            Gunners.letGo(admin);
            click(h, owner, AT.above());
            h.assertTrue(holds(be, owner), "then its owner can");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void one_player_holds_one_turret(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            BlockPos other = AT.offset(0, 0, 4);
            TurretBaseBlockEntity a = manned(h, AT, yoke(), p), b = manned(h, other, mantis(), p);
            click(h, p, AT.above());
            click(h, p, other.above());
            h.assertTrue(holds(b, p) && a.gun().gunner() == null, "taking the second lets the first go");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void with_no_charge_or_under_an_emp_it_cannot_be_taken(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            be.energy().set(0);
            click(h, p, AT.above());
            h.assertTrue(be.gun().gunner() == null, "a turret without charge does nothing");
            be.energy().set(100000);
            EmpStops.stop(h.getLevel(), h.absolutePos(AT), 40);
            click(h, p, AT.above());
            h.assertTrue(be.gun().gunner() == null, "nor one an EMP holds");
            h.startSequence().thenIdle(45).thenExecute(() -> {
                click(h, p, AT.above());
                h.assertTrue(holds(be, p), "until it is over");
            }).thenSucceed();
        });
    }

    /** Takes the controls, lets one thing happen and asks two ticks later whether they are still held. */
    private static void after(GameTestHelper h, boolean kept, String what, Consumer<ServerPlayer> then, Consumer<TurretBaseBlockEntity> to) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            click(h, p, AT.above());
            h.startSequence().thenIdle(3).thenExecute(() -> {
                h.assertTrue(holds(be, p), "held at first");
                then.accept(p);
                to.accept(be);
            }).thenIdle(3).thenExecute(() -> h.assertTrue(holds(be, p) == kept && (Gunners.base(p) == be) == kept, what)).thenSucceed();
        });
    }

    private static final Consumer<ServerPlayer> NOBODY = p -> {
    };
    private static final Consumer<TurretBaseBlockEntity> NOTHING = be -> {
    };

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void sneaking_lets_go(GameTestHelper h) {
        after(h, false, "a gunner who sneaks lets go", p -> p.setShiftKeyDown(true), NOTHING);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_hit_does_not_make_them_let_go(GameTestHelper h) {
        after(h, true, "a gunner who is hurt stays on it", p -> {
            p.setHealth(10);
            p.hurt(p.damageSources().generic(), 4);
        }, NOTHING);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void death_lets_go(GameTestHelper h) {
        after(h, false, "the dead hold nothing", p -> p.setHealth(0), NOTHING);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void leaving_the_world_lets_go(GameTestHelper h) {
        after(h, false, "nor do those who have left", p -> p.setRemoved(Entity.RemovalReason.UNLOADED_WITH_PLAYER), NOTHING);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void moved_a_little_they_hold_on(GameTestHelper h) {
        after(h, true, "pushed two blocks they hold on", p -> p.setPos(p.position().add(0, 0, 2)), NOTHING);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void moved_away_they_let_go(GameTestHelper h) {
        after(h, false, "moved ten blocks off they do not", p -> p.setPos(p.position().add(0, 0, 10)), NOTHING);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_spectator_lets_go(GameTestHelper h) {
        after(h, false, "a spectator holds nothing", p -> TestPlayers.setMode(p, GameType.SPECTATOR), NOTHING);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void its_charge_gone_they_let_go(GameTestHelper h) {
        after(h, false, "a turret out of charge has no gunner", NOBODY, be -> be.energy().set(0));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void an_emp_makes_them_let_go(GameTestHelper h) {
        after(h, false, "nor has one an EMP holds", NOBODY, be -> EmpStops.stop(h.getLevel(), be.getBlockPos(), 60));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void lifted_off_or_broken_it_has_no_gunner(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            click(h, p, AT.above());
            h.assertTrue(be.run(TurretBaseBlockEntity.OP_LIFT, p) == null && be.gun().gunner() == null && Gunners.base(p) == null, "lifted off, at once");
            be.set(yoke(), p);
            click(h, p, AT.above());
            h.assertTrue(holds(be, p), "set again and taken again");
            be.clearContent();
            h.setBlock(AT, Blocks.AIR);
            h.assertTrue(Gunners.base(p) == null && be.gun().gunner() == null, "broken, at once");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_gunners_hands_do_nothing_else(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            manned(h, AT, yoke(), p);
            Pig pig = pig(h, 6.5, 3, 8.5);
            BlockPos stone = h.absolutePos(new BlockPos(3, 3, 8));
            h.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
            for (boolean held : new boolean[]{false, true}) {
                if (held) click(h, p, AT.above());
                h.assertTrue(MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(p, pig)) == held, "hitting, held " + held);
                h.assertTrue(MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND)) == held, "using an item, held " + held);
                h.assertTrue(MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, pig)) == held, "using a creature, held " + held);
                h.assertTrue(MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, stone, new BlockHitResult(Vec3.atCenterOf(stone), Direction.UP, stone, false))) == held, "using a block, held " + held);
                h.assertTrue(MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), stone, Blocks.STONE.defaultBlockState(), p)) == held, "mining, held " + held);
            }
            Gunners.letGo(p);
            pig.discard();
            h.succeed();
        });
    }

    // ---- aim

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void the_gun_follows_the_look_at_its_own_speed(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            click(h, p, AT.above());
            look(p, new Vec3(0, 0, 1)); // a quarter turn from its front
            double each = Math.toRadians(be.sheet().get(Stat.TURN_RATE)) / 20;
            int[] ticks = {0};
            double[] last = {0};
            h.onEachTick(() -> {
                if (be.gun().gunner() == null) return;
                double now = Math.abs(be.gun().pose().turn());
                h.assertTrue(now - last[0] <= each + 1e-6, "no tick turns it further than it can: " + Math.toDegrees(now - last[0]));
                last[0] = now;
                ticks[0]++;
            });
            h.startSequence().thenIdle(10).thenExecute(() -> h.assertTrue(last[0] > each * 7 && last[0] < Math.PI / 2 * 0.6, "it is on its way: " + Math.toDegrees(last[0])))
                    .thenIdle(30).thenExecute(() -> h.assertTrue(near(last[0], Math.PI / 2, 0.02), "and gets there: " + Math.toDegrees(last[0]))).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void it_points_at_what_is_under_the_crosshair(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, mantis(), p);
            click(h, p, AT.above());
            Vec3 wall = h.absoluteVec(new Vec3(WALL, 6.3, 8.7));
            Pig pig = pig(h, 8.5, 4, 7.5);
            Vec3 body = pig.getBoundingBox().getCenter();
            look(p, be, wall);
            h.startSequence().thenIdle(30).thenExecute(() -> {
                h.assertTrue(off(be, wall) < 0.1, "at a place on the wall: " + off(be, wall));
                look(p, be, body);
            }).thenIdle(30).thenExecute(() -> {
                Vec3 pivot = TurretAim.pivot(be.getBlockPos(), be.mount(), TurretItem.specOf(be.turret())), way = TurretAim.way(be.mount(), be.gun().pose());
                h.assertTrue(pig.getBoundingBox().clip(pivot, pivot.add(way.scale(20))).isPresent() && off(be, body) < 1.2, "at a creature before the wall, not at the wall behind it: " + off(be, body));
                pig.discard();
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void every_mount_points_where_it_is_told_and_only_within_its_arc(GameTestHelper h) {
        double half = TurretAim.HALF;
        for (Direction facing : Direction.values()) for (int t = 0; t < 4; t++) {
            TurretMount mount = TurretMount.of(facing, t);
            for (Vec3 way : List.of(new Vec3(3, 1, 2), new Vec3(-2, 0.4, 1), new Vec3(1, -0.3, -5), new Vec3(0.2, 5, 0.1), new Vec3(-1, -4, 2))) {
                TurretAim.Pose all = TurretAim.towards(mount, way, true, TurretAim.Pose.REST), front = TurretAim.towards(mount, way, false, TurretAim.Pose.REST);
                h.assertTrue(Math.abs(front.turn()) <= half + 1e-9 && front.up() >= TurretAim.LOWEST - 1e-9 && front.up() <= TurretAim.HIGHEST + 1e-9, "never out of its arc");
                boolean pointed = TurretAim.way(mount, all).dot(way.normalize()) > 0.999999, reaches = mount.reaches(way, true);
                h.assertTrue(pointed == reaches, facing + " " + t + " " + way + ": points at it " + pointed + ", the map says " + reaches);
                if (mount.reaches(way, false)) h.assertTrue(TurretAim.way(mount, front).dot(way.normalize()) > 0.999999, "and at all of its front half without a Drive");
            }
        }
        // from one end of the half circle to the other it goes by the front; a Drive takes the short way
        TurretAim.Pose left = new TurretAim.Pose(Math.toRadians(80), 0), right = new TurretAim.Pose(Math.toRadians(-80), 0), back = new TurretAim.Pose(Math.toRadians(-170), 0), other = new TurretAim.Pose(Math.toRadians(170), 0);
        h.assertTrue(TurretAim.step(left, right, 0.1, false).turn() < left.turn(), "by the front");
        h.assertTrue(near(TurretAim.step(new TurretAim.Pose(half, 0), new TurretAim.Pose(3, 0), 0.1, false).turn(), half, 1e-9), "and never past its side");
        TurretAim.Pose over = TurretAim.step(other, back, Math.toRadians(30), true);
        h.assertTrue(near(over.turn(), back.turn(), 1e-6), "by the back with a Drive: " + Math.toDegrees(over.turn()));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void without_a_drive_it_stops_at_its_side(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            BlockPos other = AT.offset(0, 0, 4);
            TurretBaseBlockEntity plain = manned(h, AT, mantis(), p), full = manned(h, other, turret("light_turret_chassis", "turret_laser_barrel", "turret_drive"), p);
            ServerPlayer q = player(h);
            TestPlayers.setMode(q, GameType.CREATIVE);
            click(h, p, AT.above());
            click(h, q, other.above());
            Vec3 behind = new Vec3(-1, 0, 0.4);
            look(p, behind);
            look(q, behind);
            h.startSequence().thenIdle(40).thenExecute(() -> {
                h.assertTrue(near(Math.abs(plain.gun().pose().turn()), Math.PI / 2, 1e-6), "a quarter turn: " + Math.toDegrees(plain.gun().pose().turn()));
                h.assertTrue(Math.abs(full.gun().pose().turn()) > Math.toRadians(150), "a Drive goes on round: " + Math.toDegrees(full.gun().pose().turn()));
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_gunner_told", timeoutTicks = 300)
    public void clients_are_told_only_when_something_changes(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, mantis(), p);
            AtomicInteger told = new AtomicInteger();
            Consumer<TurretPosePacket> before = TurretPosePacket.SENT;
            TurretPosePacket.SENT = t -> { if (t.pos().equals(be.getBlockPos())) told.incrementAndGet(); };
            click(h, p, AT.above());
            look(p, be, h.absoluteVec(new Vec3(WALL, 6, 9)));
            int[] moving = {0};
            h.startSequence().thenIdle(30).thenExecute(() -> {
                moving[0] = told.getAndSet(0);
                h.assertTrue(moving[0] > 2, "told while it turns: " + moving[0]);
            }).thenIdle(30).thenExecute(() -> {
                int still = told.get();
                TurretPosePacket.SENT = before;
                h.assertTrue(still == 0, "and not while it is held still: " + still);
            }).thenSucceed();
        });
    }

    // ---- firing

    private static int rounds(TurretBaseBlockEntity be) {
        return be.roundsLeft();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void it_fires_a_quarter_faster_by_hand_and_spends_a_round_a_barrel(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h), q = player(h);
            TestPlayers.setMode(q, GameType.CREATIVE);
            BlockPos other = AT.offset(0, 0, 4);
            TurretBaseBlockEntity one = manned(h, AT, yoke(), p), two = manned(h, other, turret("heavy_turret_chassis", "turret_laser_barrel", "turret_laser_barrel"), p);
            click(h, p, AT.above());
            click(h, q, other.above());
            look(p, new Vec3(1, 0, 0));
            look(q, new Vec3(1, 0, 0));
            int had = rounds(one);
            int[] left = {0};
            h.startSequence().thenIdle(5).thenExecute(() -> {
                h.assertTrue(rounds(one) == had && shots(h).isEmpty(), "nothing is fired before the trigger is pulled");
                Gunners.trigger(p, true);
                Gunners.trigger(q, true);
                two.energy().set(100000);
            }).thenIdle(100).thenExecute(() -> {
                Gunners.trigger(p, false);
                Gunners.trigger(q, false);
                double rate = one.sheet().get(Stat.FIRE_RATE) * 1.25 * 5;
                h.assertTrue(near(had - rounds(one), rate, 1.01), "in five seconds " + (had - rounds(one)) + " of " + rate);
                h.assertTrue(WeaponsConfig.TURRET_HAND_RATE.get() == 1.25 && had - rounds(one) > one.sheet().get(Stat.FIRE_RATE) * 5 + 1, "more than it fires by itself");
                double volleys = two.sheet().get(Stat.FIRE_RATE) * 1.25 * 5;
                int spent = 100000 - two.energy().getEnergyStored();
                h.assertTrue(two.sheet().energy() == 500 && near(spent, volleys * 500 + 1000, 1050), "two laser barrels spend 500 a volley: " + spent);
                left[0] = rounds(one);
            }).thenIdle(25).thenExecute(() -> h.assertTrue(left[0] == rounds(one), "let go, it stops")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void only_the_gunners_finger_counts_and_letting_go_ends_it(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h), stranger = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            Gunners.trigger(p, true);
            click(h, p, AT.above());
            Gunners.trigger(stranger, true);
            look(p, new Vec3(1, 0, 0));
            int had = rounds(be);
            int[] then = {0};
            h.startSequence().thenIdle(25).thenExecute(() -> {
                h.assertTrue(rounds(be) == had, "neither a stranger's finger nor one pulled before the controls were held");
                Gunners.trigger(p, true);
            }).thenIdle(15).thenExecute(() -> {
                h.assertTrue(rounds(be) < had, "the gunner's fires it");
                Gunners.letGo(p);
                then[0] = rounds(be);
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(rounds(be) == then[0], "and nothing fires once they have let go");
                click(h, p, AT.above());
            }).thenIdle(25).thenExecute(() -> h.assertTrue(rounds(be) == then[0], "nor when they take it again with the trigger let go")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void short_of_a_volley_it_does_not_fire_or_heat(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h), q = player(h);
            TestPlayers.setMode(q, GameType.CREATIVE);
            BlockPos other = AT.offset(0, 0, 4);
            TurretBaseBlockEntity guns = manned(h, AT, turret("heavy_turret_chassis", "turret_autocannon_barrel", "turret_autocannon_barrel"), p), laser = manned(h, other, mantis(), p);
            for (int i = 0; i < guns.rounds().getSlots(); i++) guns.rounds().setStackInSlot(i, ItemStack.EMPTY);
            guns.rounds().setStackInSlot(0, new ItemStack(ModItems.TURRET_ROUND.get(), 1));
            laser.energy().set(249);
            click(h, p, AT.above());
            click(h, q, other.above());
            Gunners.trigger(p, true);
            Gunners.trigger(q, true);
            h.startSequence().thenIdle(15).thenExecute(() -> {
                h.assertTrue(rounds(guns) == 1 && guns.gun().heat() == 0, "one round is no volley for two barrels");
                h.assertTrue(laser.energy().getEnergyStored() > 0 && laser.gun().heat() == 0 && shots(h).isEmpty(), "249 FE is no shot for a laser: " + laser.energy().getEnergyStored());
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public void ten_seconds_overheat_it_and_five_let_it_go_on(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            click(h, p, AT.above());
            look(p, new Vec3(1, 0, 0));
            Gunners.trigger(p, true);
            int[] left = {0};
            double[] at = {0};
            h.startSequence().thenIdle(190).thenExecute(() -> h.assertTrue(!be.gun().locked() && be.gun().heat() > 0.9, "nearly ten seconds: " + be.gun().heat()))
                    .thenIdle(15).thenExecute(() -> {
                        h.assertTrue(be.gun().locked() && holds(be, p), "ten overheat it, and its gunner stays on it");
                        left[0] = rounds(be);
                        at[0] = be.gun().pose().turn();
                        look(p, new Vec3(0, 0, 1));
                    }).thenIdle(70).thenExecute(() -> h.assertTrue(be.gun().locked() && rounds(be) == left[0] && be.gun().pose().turn() == at[0], "it neither fires nor turns"))
                    .thenIdle(30).thenExecute(() -> {
                        h.assertTrue(!be.gun().locked() && rounds(be) < left[0] && be.gun().pose().turn() != at[0] && be.gun().heat() < 0.3, "five seconds later it does both, from cold: " + be.gun().heat());
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_tapped_trigger_heats_it_as_much_as_a_held_one(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, turret("heavy_turret_chassis", "turret_autocannon_barrel", "turret_siege_bore"), p);
            click(h, p, AT.above());
            look(p, new Vec3(1, 0, 0));
            int every = (int) Math.ceil(20 / (be.sheet().get(com.mrgregles.bsp_weapons.parts.Stat.FIRE_RATE) * WeaponsConfig.TURRET_HAND_RATE.get())) + 1, had = rounds(be), start = (int) h.getTick();
            h.onEachTick(() -> Gunners.trigger(p, h.getTick() - start <= 100 && (h.getTick() - start) % every == 0)); // one tick for each shot
            h.runAfterDelay(100, () -> {
                double shots = (had - rounds(be)) / (double) be.sheet().rounds(), held = shots * (every - 1) / WeaponsConfig.TURRET_HEAT_TICKS.get();
                h.assertTrue(shots >= 3 && be.gun().heat() > held * 0.7, "as hot as its shots make it: " + be.gun().heat() + " after " + shots);
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void whoever_leaves_the_world_or_the_server_has_their_hands_back(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            // asked straight: other mods that hear of a real change of world know nothing of a test's player
            for (Runnable gone : new Runnable[]{
                    () -> Gunners.onAway(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(p, net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER)),
                    () -> Gunners.onLeave(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p))}) {
                click(h, p, AT.above());
                h.assertTrue(holds(be, p), "at the controls");
                gone.run();
                h.assertTrue(Gunners.base(p) == null && be.gun().gunner() == null, "off them at once, whether or not the turret's own ground still runs");
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void it_cools_in_five_seconds_with_nobody_on_it(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            click(h, p, AT.above());
            look(p, new Vec3(1, 0, 0));
            Gunners.trigger(p, true);
            double[] hot = {0};
            h.startSequence().thenIdle(100).thenExecute(() -> {
                hot[0] = be.gun().heat();
                h.assertTrue(near(hot[0], 0.5, 0.03), "five seconds are half of it: " + hot[0]);
                Gunners.letGo(p);
            }).thenIdle(20).thenExecute(() -> { // the last shot's own time heats it still, and a breath follows
                h.assertTrue(be.gun().heat() < hot[0] + 0.06, "it heats no further than its last shot: " + be.gun().heat());
                hot[0] = be.gun().heat();
            }).thenIdle(20).thenExecute(() -> h.assertTrue(near(be.gun().heat(), hot[0] - 0.2, 0.03), "a fifth is gone in a second: " + be.gun().heat()))
                    .thenIdle(40).thenExecute(() -> h.assertTrue(be.gun().heat() == 0, "and all of it soon")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_save_keeps_its_aim_and_its_heat(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            click(h, p, AT.above());
            look(p, new Vec3(1, 0.3, 1));
            Gunners.trigger(p, true);
            h.startSequence().thenIdle(30).thenExecute(() -> {
                TurretAim.Pose pose = be.gun().pose();
                double heat = be.gun().heat();
                h.assertTrue(Math.abs(pose.turn()) > 0.3 && pose.up() > 0.1 && heat > 0.1, "it has turned and heated");
                for (CompoundTag tag : List.of(be.saveWithFullMetadata(), be.getUpdateTag())) {
                    TurretBaseBlockEntity read = new TurretBaseBlockEntity(be.getBlockPos(), be.getBlockState());
                    read.load(tag);
                    h.assertTrue(read.gun().pose().equals(pose) && near(read.gun().heat(), heat, 1e-6), "a save and a client that arrives hear both");
                }
                CompoundTag bad = be.saveWithFullMetadata();
                bad.getCompound("Gun").putDouble("Turn", Double.NaN);
                bad.getCompound("Gun").putDouble("Heat", 1e9);
                TurretBaseBlockEntity read = new TurretBaseBlockEntity(be.getBlockPos(), be.getBlockState());
                read.load(bad);
                h.assertTrue(read.gun().pose().turn() == 0 && read.gun().heat() == 1, "nonsense is not believed");
            }).thenSucceed();
        });
    }

    // ---- its shots

    /** A shot of {@code pellets} bolts from each of {@code guns} barrels, from the turret at {@link #AT}, straight along x at the height of its gun. */
    private static TurretShotEntity shoot(GameTestHelper h, TurretBaseBlockEntity be, ServerPlayer gunner, int guns, int pellets, double ring, double damage, double range) {
        Vec3 pivot = TurretAim.pivot(be.getBlockPos(), be.mount(), TurretItem.specOf(be.turret())), way = new Vec3(1, 0, 0);
        List<TurretShotEntity.Barrel> barrels = new ArrayList<>();
        for (int i = 0; i < guns; i++) barrels.add(new TurretShotEntity.Barrel(new Vec3(0, 0, guns == 1 ? 0 : i == 0 ? -0.15 : 0.15), way, 0.4f));
        TurretShotEntity shot = new TurretShotEntity(h.getLevel(), gunner, be.getBlockPos(), Direction.UP, pivot, barrels, pellets, ring, damage, 100, range, 0xFFFFFF, false, 2.4, way);
        h.getLevel().addFreshEntity(shot);
        return shot;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_volley_hurts_as_its_sheet_says_and_counts_as_its_gunners(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, turret("heavy_turret_chassis", "turret_autocannon_barrel", "turret_autocannon_barrel"), p);
            click(h, p, AT.above());
            Pig pig = pig(h, 8.5, 3.6, 5.5);
            look(p, be, pig.getBoundingBox().getCenter());
            int had = rounds(be);
            boolean[] pulled = {false};
            h.onEachTick(() -> { if (pulled[0] && rounds(be) < had) Gunners.trigger(p, false); });
            h.startSequence().thenIdle(20).thenExecute(() -> {
                Gunners.trigger(p, true);
                pulled[0] = true;
            }).thenIdle(20).thenExecute(() -> {
                double took = 1000 - pig.getHealth(), one = be.sheet().get(Stat.DAMAGE);
                h.assertTrue(had - rounds(be) == 2, "one volley: " + (had - rounds(be)));
                h.assertTrue(near(took, one * 2, 0.02), "both barrels hit for " + one + " each: " + took);
                h.assertTrue(pig.getLastHurtByMob() == p && pig.getLastDamageSource() != null && pig.getLastDamageSource().getMsgId().equals("bsp_weapons.turret") && pig.getLastDamageSource().getEntity() == p, "in its gunner's name, by a turret's shot");
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
                pig.setHealth(1000);
                pulled[0] = false;
                Gunners.trigger(p, true);
            }).thenIdle(2).thenExecute(() -> Gunners.trigger(p, false)).thenIdle(15).thenExecute(() -> {
                double took = 1000 - pig.getHealth(), one = be.sheet().get(Stat.DAMAGE) * com.mrgregles.bsp_weapons.weapon.Firing.weaknessShare(p);
                h.assertTrue(one < be.sheet().get(Stat.DAMAGE) && near(took, one * 2, 0.02), "and a weak gunner's do less, as with a gun: " + took + " of " + one * 2);
                p.removeAllEffects();
                ItemStack totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
                TotemUpgrades.setLevel(totem, TotemUpgrades.Buff.DAMAGE, 4);
                p.setItemInHand(InteractionHand.OFF_HAND, totem);
                pig.setHealth(1000);
                Gunners.trigger(p, true);
            }).thenIdle(2).thenExecute(() -> Gunners.trigger(p, false)).thenIdle(15).thenExecute(() -> {
                double took = 1000 - pig.getHealth(), power = com.mrgregles.bsp_weapons.weapon.Firing.damagePower(p), one = be.sheet().get(Stat.DAMAGE) * power;
                h.assertTrue(power > 1.1 && near(took, one * 2, 0.02), "and a totem's Damage power strengthens them, as it does a gun: " + took + " of " + one * 2);
                pig.discard();
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_scatter_barrel_fires_seven_that_share_one_shots_damage(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, turret("light_turret_chassis", "turret_scatter_laser_barrel"), p);
            h.assertTrue(WeaponData.partType(id("turret_scatter_laser_barrel")).turret().pellets() == 7 && WeaponData.partType(id("turret_scatter_autocannon_barrel")).turret().pellets() == 7
                    && WeaponData.partType(id("turret_laser_barrel")).turret().pellets() == 1 && WeaponData.partType(id("turret_focused_laser_barrel")).turret().pellets() == 1, "seven from a Scatter barrel, one from any other");
            TurretShotEntity.Barrel barrel = new TurretShotEntity.Barrel(Vec3.ZERO, new Vec3(0.3, 0.2, 1), 1.1f);
            Vec3 ahead = TurretShotEntity.pellet(barrel, 0, 7, 0.05);
            h.assertTrue(ahead.dot(new Vec3(0.3, 0.2, 1).normalize()) > 0.9999999, "the first straight ahead");
            Vec3 sum = Vec3.ZERO;
            for (int i = 1; i < 7; i++) {
                Vec3 way = TurretShotEntity.pellet(barrel, i, 7, 0.05), next = TurretShotEntity.pellet(barrel, i % 6 + 1, 7, 0.05);
                h.assertTrue(near(Math.acos(way.dot(ahead)), 0.05, 1e-6) && near(way.distanceTo(next), Math.sin(0.05), 1e-3), "six evenly round it");
                sum = sum.add(way);
            }
            h.assertTrue(sum.normalize().dot(ahead) > 0.9999999, "on every side");
            Pig pig = pig(h, 6.5, 3.6, 5.5);
            click(h, p, AT.above());
            look(p, be, pig.getBoundingBox().getCenter());
            boolean[] fired = {false};
            h.onEachTick(() -> {
                if (shots(h).stream().anyMatch(s -> s.getOwner() == p)) {
                    fired[0] = true;
                    h.assertTrue(shots(h).stream().allMatch(s -> s.pellets() == 7 && s.bolts() == 7), "the turret's own shot is seven bolts in one");
                    Gunners.trigger(p, false);
                }
            });
            h.startSequence().thenIdle(20).thenExecute(() -> Gunners.trigger(p, true)).thenIdle(5).thenExecute(() -> {
                Gunners.trigger(p, false);
                double one = be.sheet().get(Stat.DAMAGE), took = 1000 - pig.getHealth(), volleys = took / one;
                h.assertTrue(fired[0] && volleys > 0.99 && volleys < 2.1 && near(volleys, Math.round(volleys), 0.02), "all seven at two blocks are one shot's damage, not seven: " + took + " of " + one);
                pig.discard();
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void each_bolt_stops_at_the_first_thing_it_meets(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            Pig first = pig(h, 8.5, 3.6, 5.5), second = pig(h, 11.5, 3.6, 5.5);
            shoot(h, be, p, 1, 1, 0, 10, 30);
            h.startSequence().thenIdle(12).thenExecute(() -> {
                h.assertTrue(near(first.getHealth(), 990, 0.01) && second.getHealth() == 1000, "the first creature stops it");
                first.discard();
                shoot(h, be, p, 1, 1, 0, 10, 5);
            }).thenIdle(12).thenExecute(() -> {
                h.assertTrue(second.getHealth() == 1000, "one that flies five blocks does not reach seven");
                shoot(h, be, p, 1, 1, 0, 10, 30);
            }).thenIdle(12).thenExecute(() -> {
                h.assertTrue(near(second.getHealth(), 990, 0.01) && shots(h).stream().noneMatch(s -> s.getOwner() == p), "one that flies further does, and none is left in the air");
                second.setHealth(1000);
                Pig near = pig(h, 8.5, 3.6, 5.5);
                shoot(h, be, p, 1, 7, 0.4, 70, 30); // six pass the near one by, and fly on
                h.startSequence().thenIdle(12).thenExecute(() -> {
                    h.assertTrue(near(near.getHealth(), 990, 0.01) && second.getHealth() == 1000, "a bolt that is spent is spent, whatever the others do: " + near.getHealth() + ", " + second.getHealth());
                    near.discard();
                    second.discard();
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_barrel_in_a_wall_hits_the_wall_and_no_shot_harms_a_block(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            // the block right before the turret, which its barrels reach into, and a creature on its other side
            for (int y = 3; y < 7; y++) for (int z = 4; z < 7; z++) h.setBlock(new BlockPos(5, y, z), Blocks.GLASS);
            Pig pig = pig(h, 6.7, 3.6, 5.5);
            for (int i = 0; i < 5; i++) shoot(h, be, p, 2, 7, 0.05, 50, 30);
            h.startSequence().thenIdle(8).thenExecute(() -> {
                h.assertTrue(pig.getHealth() == 1000, "nothing gets behind a wall its barrels are in: " + pig.getHealth());
                for (int y = 3; y < 7; y++) for (int z = 4; z < 7; z++) h.assertBlockPresent(Blocks.GLASS, new BlockPos(5, y, z));
                for (int y = 3; y < 7; y++) for (int z = 4; z < 7; z++) h.setBlock(new BlockPos(5, y, z), Blocks.AIR);
                pig.discard();
                for (int y = 3; y < 6; y++) for (int z = 4; z < 7; z++) {
                    h.setBlock(new BlockPos(9, y, z), Blocks.END_STONE);
                    h.setBlock(new BlockPos(8, y, z), Blocks.AIR);
                }
                for (int y = 3; y < 6; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(8, y, 5)), Blocks.CHORUS_FLOWER.defaultBlockState(), 2);
                shoot(h, be, p, 1, 1, 0, 50, 30);
            }).thenIdle(8).thenExecute(() -> {
                int flowers = 0;
                for (int y = 3; y < 6; y++) if (h.getBlockState(new BlockPos(8, y, 5)).is(Blocks.CHORUS_FLOWER)) flowers++;
                h.assertTrue(flowers == 3, "nor is a chorus flower broken, as an arrow breaks it: " + flowers);
                for (int y = 3; y < 6; y++) for (int z = 4; z < 7; z++) for (int x = 8; x < 10; x++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_gunner_in_the_way_is_not_hurt(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            p.setPos(h.absoluteVec(new Vec3(6.5, 3, 5.5)));
            h.getLevel().addNewPlayer(p);
            Pig pig = pig(h, 9.5, 3.6, 5.5);
            shoot(h, be, p, 1, 1, 0, 10, 30);
            h.startSequence().thenIdle(8).thenExecute(() -> {
                float health = p.getHealth();
                h.getLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
                h.assertTrue(health == 20 && near(pig.getHealth(), 990, 0.01), "it flies through the one who fires it: " + health + ", " + pig.getHealth());
                pig.discard();
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_gunner_impact", timeoutTicks = 300)
    public void another_mod_may_stop_a_bolt_or_let_it_pass(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            Pig pig = pig(h, 8.5, 3.6, 5.5);
            AtomicBoolean on = new AtomicBoolean(true);
            Consumer<ProjectileImpactEvent> stop = e -> { if (on.get() && e.getProjectile() instanceof TurretShotEntity) e.setImpactResult(ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE); };
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, ProjectileImpactEvent.class, stop);
            shoot(h, be, p, 1, 1, 0, 10, 30);
            h.startSequence().thenIdle(8).thenExecute(() -> {
                on.set(false);
                MinecraftForge.EVENT_BUS.unregister(stop);
                h.assertTrue(pig.getHealth() == 1000, "a mod that forbids the hit is heard");
                pig.discard();
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_range_target_reads_each_bolt_by_its_share(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            for (int y = 3; y < 6; y++) for (int z = 4; z < 7; z++) h.setBlock(new BlockPos(8, y, z), ModBlocks.RANGE_TARGET.get());
            shoot(h, be, p, 1, 7, 0.01, 21, 30);
            h.startSequence().thenIdle(8).thenExecute(() -> {
                double total = 0;
                for (int y = 3; y < 6; y++) for (int z = 4; z < 7; z++) total += ((RangeTargetBlockEntity) h.getBlockEntity(new BlockPos(8, y, z))).total();
                h.assertTrue(near(total, 21, 0.01), "seven bolts are one shot's damage: " + total);
                for (int y = 3; y < 6; y++) for (int z = 4; z < 7; z++) h.setBlock(new BlockPos(8, y, z), Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_client_works_out_the_same_flight_and_no_shot_is_saved(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            TurretShotEntity shot = shoot(h, be, p, 2, 7, 0.04, 10, 30), read = new TurretShotEntity(ModEntities.TURRET_SHOT.get(), h.getLevel());
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            shot.writeSpawnData(buf);
            read.readSpawnData(buf);
            h.assertTrue(buf.readableBytes() == 0 && read.bolts() == 14 && read.pellets() == 7 && near(read.speed(), 2.4, 1e-5) && read.range() == 30, "all of it is read");
            for (int i = 0; i < 14; i++) h.assertTrue(read.way(i).distanceTo(shot.way(i)) < 1e-6 && read.offset(i, 9).distanceTo(shot.offset(i, 9)) < 1e-5, "bolt " + i + " flies alike");
            h.assertTrue(!shot.shouldBeSaved() && !ModEntities.TURRET_SHOT.get().trackDeltas(), "and it is neither saved nor told of again");
            shot.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "region_guard", timeoutTicks = 300)
    public void a_player_is_hurt_only_where_both_the_gunner_and_the_turret_may_fight(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h), victim = player(h);
            TurretBaseBlockEntity be = manned(h, AT, yoke(), p);
            String region = "bsp_weapons_turret_test";
            boolean guard = RegionGuard.installed();
            p.setPos(h.absoluteVec(new Vec3(4.5, 3, 11.5)));
            victim.setPos(h.absoluteVec(new Vec3(8.5, 3, 5.5)));
            h.getLevel().addNewPlayer(victim);
            float[] health = {victim.getHealth()};
            if (guard) {
                RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                // the region holds the turret alone: neither the gunner nor their target stands in it
                String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(AT.offset(-1, -1, -1)), h.absolutePos(AT.offset(1, 3, 1)));
                String flagged = made == null ? RegionGuardGameTests.Rg.flag(h.getLevel(), region, "pvp", "deny") : made;
                h.assertTrue(flagged == null, "the region is drawn: " + flagged);
            }
            boolean was = h.getLevel().getServer().isPvpAllowed();
            h.getLevel().getServer().setPvpAllowed(true);
            h.startSequence().thenIdle(70).thenExecute(() -> { // a player who has just come in cannot be hurt for three seconds
                victim.setPos(h.absoluteVec(new Vec3(8.5, 3, 5.5)));
                shoot(h, be, p, 1, 1, 0, 3, 30);
            }).thenIdle(8).thenExecute(() -> {
                float now = victim.getHealth();
                if (guard) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                h.assertTrue(guard ? now == health[0] : now < health[0], "a turret that stands where PvP is denied hurts no player; without a region it does: " + now);
                health[0] = now;
                if (guard) { // then a region that holds the gunner alone
                    String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(new BlockPos(3, 2, 10)), h.absolutePos(new BlockPos(6, 6, 13)));
                    String flagged = made == null ? RegionGuardGameTests.Rg.flag(h.getLevel(), region, "pvp", "deny") : made;
                    h.assertTrue(flagged == null, "the second region is drawn: " + flagged);
                }
                shoot(h, be, p, 1, 1, 0, 3, 30);
            }).thenIdle(12).thenExecute(() -> {
                float now = victim.getHealth();
                if (guard) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                h.assertTrue(guard ? now == health[0] : now < health[0], "nor does a gunner who stands where it is denied: " + now);
                health[0] = now;
                shoot(h, be, p, 1, 1, 0, 3, 30);
            }).thenIdle(12).thenExecute(() -> {
                h.getLevel().getServer().setPvpAllowed(was);
                float now = victim.getHealth();
                h.getLevel().removePlayerImmediately(victim, Entity.RemovalReason.DISCARDED);
                h.assertTrue(now < health[0], "with the region gone it does: " + now);
            }).thenSucceed();
        });
    }
}
