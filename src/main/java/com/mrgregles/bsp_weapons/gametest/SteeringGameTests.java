package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LauncherWalk;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import com.mrgregles.bsp_weapons.weapon.Steering;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * WP-13b2, the Siege Launcher's steering and walk (D520, D536, D537): while the trigger is held the rocket's course turns
 * towards the point under its shooter's aim, at most 4° a tick; let go, it flies straight on for good. Its holder walks at
 * seven tenths of their speed, and at half while guiding a rocket.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SteeringGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation LAUNCHER = id("siege_launcher");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack launcher() {
        ResourceLocation iron = id("iron");
        ItemStack gun = ModItems.weapon(LAUNCHER).of(new WeaponSpec(LAUNCHER, 1, List.of(new PartSpec(PartKind.BARREL, id("focused_barrel"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("magazine"), iron, Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.WARHEAD, id("standard_warhead"), iron, Rarity.NORMAL), new PartSpec(PartKind.STOCK, id("skeleton_stock"), iron, Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        gun.getOrCreateTag().putInt(Firing.CHARGE, 4);
        return gun;
    }

    /** A test's player standing at a relative place, looking along +x, with the launcher in hand; in adventure mode, so their rockets' blasts break nothing of the test's. */
    private static ServerPlayer shooter(GameTestHelper h, BlockPos at, ItemStack gun) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, net.minecraft.world.level.GameType.ADVENTURE);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        look(p, -90f);
        p.setItemInHand(InteractionHand.MAIN_HAND, gun);
        return p;
    }

    /** Turns the player's look level to a yaw: -90 along +x, 0 along +z. */
    private static void look(ServerPlayer p, float yaw) {
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setYHeadRot(yaw);
        p.yHeadRotO = yaw;
        p.setXRot(0);
        p.xRotO = 0;
    }

    /** This shooter's rockets: a test asserts only on its own, since tests of a batch run side by side. */
    private static List<RocketEntity> rockets(GameTestHelper h, ServerPlayer by) {
        return h.getLevel().getEntitiesOfClass(RocketEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40), r -> r.getOwner() == by);
    }

    /** The angle between two courses, in degrees. */
    private static double degrees(Vec3 a, Vec3 b) {
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, a.normalize().dot(b.normalize())))));
    }

    /** A stone wall across the test's ground: along x at {@code z} when {@code alongX}, else along z at {@code x}. */
    private static void wall(GameTestHelper h, int at, boolean alongX, net.minecraft.world.level.block.Block block) {
        for (int i = 0; i <= 23; i++) for (int y = 2; y <= 6; y++) h.setBlock(alongX ? new BlockPos(i, y, at) : new BlockPos(at, y, i), block);
    }

    @GameTest(template = EMPTY, batch = "launcher_steer", timeoutTicks = 200)
    public void a_guided_rocket_turns_at_most_four_degrees_a_tick_towards_the_point_under_the_aim(GameTestHelper h) {
        // the turn itself: within the most it may turn it takes the way wanted; beyond, 4° and its speed kept, even straight back
        Vec3 c = new Vec3(1, 0, 0);
        h.assertTrue(Steering.turn(c, new Vec3(1, 0.05, 0), 4).distanceTo(new Vec3(1, 0.05, 0).normalize()) < 1e-9, "a way within 4° is taken exactly");
        Vec3 side = Steering.turn(c.scale(1.5), new Vec3(0, 0, 1), 4), back = Steering.turn(c, new Vec3(-1, 0, 0), 4);
        h.assertTrue(Math.abs(degrees(c, side) - 4) < 1e-6 && Math.abs(side.length() - 1.5) < 1e-9 && side.z > 0, "a way at right angles: 4° towards it, the speed kept: " + side);
        h.assertTrue(Math.abs(degrees(c, back) - 4) < 1e-6 && Math.abs(back.length() - 1) < 1e-9, "straight back: 4° all the same: " + back);
        h.assertTrue(Steering.turn(c, Vec3.ZERO, 4).equals(c), "no way at all leaves it as it is");
        TestGround.whenRunning(h, () -> {
            wall(h, 22, true, Blocks.STONE);
            ItemStack gun = launcher();
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 2), gun);
            h.assertTrue(gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult().consumesAction() && p.isUsingItem() && gun.getUseDuration() == 72000,
                    "the press fires and holds the launcher in use, like a drawn bow");
            List<RocketEntity> out = rockets(h, p);
            h.assertTrue(out.size() == 1 && Firing.charge(gun) == 3, "one rocket left the drum: " + out.size());
            RocketEntity r = out.get(0);
            Map<Integer, Vec3> courses = new TreeMap<>();
            courses.put(r.tickCount, r.course());
            look(p, 0f); // the shooter turns to the wall at their right, at right angles to the rocket's course
            h.onEachTick(() -> { if (!r.isRemoved()) courses.put(r.tickCount, r.course()); });
            h.startSequence().thenWaitUntil(() -> h.assertTrue(r.isRemoved(), "the rocket has burst")).thenExecute(() -> {
                Integer[] ticks = courses.keySet().toArray(new Integer[0]);
                h.assertTrue(ticks.length > 20, "its course was seen on each tick: " + ticks.length);
                int full = 0;
                for (int i = 1; i < ticks.length; i++) {
                    Vec3 a = courses.get(ticks[i - 1]), b = courses.get(ticks[i]);
                    double turned = degrees(a, b) / (ticks[i] - ticks[i - 1]);
                    h.assertTrue(turned <= Steering.MAX_TURN_DEGREES + 1e-6, "never more than 4° a tick: " + turned + " at tick " + ticks[i]);
                    h.assertTrue(Math.abs(b.length() - 1) < 1e-6, "its speed kept: " + b.length());
                    if (Math.abs(turned - Steering.MAX_TURN_DEGREES) < 1e-3) full++;
                }
                h.assertTrue(degrees(courses.get(ticks[0]), courses.get(ticks[1])) > 3.999, "the first tick turns it the whole 4°");
                h.assertTrue(full >= 20, "a right angle takes it more than twenty ticks of 4°: " + full);
                Vec3 at = r.burstAt() == null ? null : h.relativeVec(r.burstAt());
                h.assertTrue(at != null && Math.abs(at.z - 22) < 0.01, "it bursts on the wall it was turned to: " + at);
                wall(h, 22, true, Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_steer", timeoutTicks = 200)
    public void a_rocket_let_go_flies_straight_on_and_a_second_press_does_not_take_it_back(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            wall(h, 23, false, Blocks.STONE);
            ItemStack gun = launcher();
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 12), gun);
            gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            List<RocketEntity> out = rockets(h, p);
            h.assertTrue(out.size() == 1 && p.isUsingItem(), "fired, the trigger held");
            RocketEntity r = out.get(0);
            Map<Integer, Vec3> courses = new TreeMap<>();
            int[] letGo = {-1};
            h.runAfterDelay(3, () -> {
                h.assertTrue(r.guided() && r.guidedSeen() && !r.isRemoved(), "guided while the trigger is held, and its shooter's client told so");
                p.releaseUsingItem(); // let go, then look away to the right
                look(p, 0f);
                letGo[0] = r.tickCount;
                courses.put(r.tickCount, r.course());
            });
            h.onEachTick(() -> { if (letGo[0] >= 0 && !r.isRemoved()) courses.put(r.tickCount, r.course()); });
            h.runAfterDelay(8, () -> {
                // a second press: too soon for another rocket, but the trigger is held again, and the aim is still away
                gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
                h.assertTrue(p.isUsingItem() && rockets(h, p).size() == 1, "the second press holds the trigger and fires nothing in the wait");
            });
            h.startSequence().thenWaitUntil(() -> h.assertTrue(r.isRemoved(), "the rocket has burst")).thenExecute(() -> {
                h.assertTrue(letGo[0] >= 0 && courses.size() > 8, "its course was seen after the let-go: " + courses.size());
                Vec3 kept = courses.get(letGo[0]);
                for (Map.Entry<Integer, Vec3> e : courses.entrySet())
                    h.assertTrue(e.getValue().equals(kept), "let go, its course never changes, though the trigger is pressed again: " + e.getValue() + " at tick " + e.getKey() + ", not " + kept);
                h.assertTrue(!r.guided() && !r.guidedSeen(), "and it is no longer guided, and its shooter's client is told so");
                Vec3 at = r.burstAt() == null ? null : h.relativeVec(r.burstAt());
                h.assertTrue(at != null && Math.abs(at.x - 23) < 0.01 && Math.abs(at.z - 12.5) < 0.2, "it bursts on the wall straight ahead: " + at);
                p.stopUsingItem();
                wall(h, 23, false, Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_steer", timeoutTicks = 100)
    public void the_aim_is_the_point_on_the_creature_or_block_under_the_crosshair(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            // lane 4: a husk standing at x 10; lane 8: a stone at x 15
            net.minecraft.world.entity.monster.Zombie husk = h.spawn(net.minecraft.world.entity.EntityType.HUSK, new Vec3(10.5, 2, 4.5));
            husk.setNoAi(true);
            h.setBlock(new BlockPos(15, 3, 8), Blocks.STONE);
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 4), ItemStack.EMPTY), q = shooter(h, new BlockPos(2, 2, 8), ItemStack.EMPTY);
            Vec3 eye = h.relativeVec(p.getEyePosition());
            Vec3 a = h.relativeVec(Steering.aimPoint(p, 40, null)), b = h.relativeVec(Steering.aimPoint(q, 40, null));
            h.assertTrue(Math.abs(a.y - eye.y) < 1e-6 && Math.abs(a.x - (10.5 - husk.getBbWidth() / 2)) < 0.01 && Math.abs(a.z - 4.5) < 1e-6,
                    "the husk is aimed at where the look meets its side, at eye height, not at its feet: " + a);
            h.assertTrue(Math.abs(b.x - 15) < 1e-6 && Math.abs(b.y - eye.y) < 1e-6, "the stone at the face the look meets: " + b);
            Vec3 c = h.relativeVec(Steering.aimPoint(q, 5, null));
            h.assertTrue(Math.abs(c.x - 7.5) < 1e-6, "nothing within the reach: the end of the reach: " + c);
            // lane 12: the shooter stands inside a husk; the stone beyond it is aimed at, not the shooter's own eye
            net.minecraft.world.entity.monster.Zombie around = h.spawn(net.minecraft.world.entity.EntityType.HUSK, new Vec3(2.5, 2, 12.5));
            around.setNoAi(true);
            h.setBlock(new BlockPos(15, 3, 12), Blocks.STONE);
            ServerPlayer inside = shooter(h, new BlockPos(2, 2, 12), ItemStack.EMPTY);
            Vec3 d = h.relativeVec(Steering.aimPoint(inside, 40, null));
            h.assertTrue(Math.abs(d.x - 15) < 1e-6, "standing inside a creature, the aim goes on past it to the stone: " + d);
            husk.discard();
            around.discard();
            h.setBlock(new BlockPos(15, 3, 8), Blocks.AIR);
            h.setBlock(new BlockPos(15, 3, 12), Blocks.AIR);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_steer", timeoutTicks = 200)
    public void a_press_guides_only_the_rocket_it_fired(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            wall(h, 23, false, Blocks.STONE);
            wall(h, 22, true, Blocks.STONE); // the second, turned to the right, meets this one and flies nowhere near another test
            ItemStack gun = launcher();
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 6), gun);
            gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            RocketEntity first = rockets(h, p).get(0);
            Map<Integer, Vec3> courses = new TreeMap<>();
            RocketEntity[] second = {null};
            h.runAfterDelay(3, () -> {
                // let go and pressed again between two of the rocket's ticks, as a late packet and a quick finger can
                p.releaseUsingItem();
                gun.getTag().remove(Firing.LAST_SHOT);
                p.getCooldowns().removeCooldown(gun.getItem());
                gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
                look(p, 0f);
                List<RocketEntity> both = rockets(h, p);
                h.assertTrue(both.size() == 2 && p.isUsingItem(), "the second press fires a second rocket and holds the trigger: " + both.size());
                second[0] = both.get(0) == first ? both.get(1) : both.get(0);
                courses.put(first.tickCount, first.course());
            });
            h.onEachTick(() -> { if (second[0] != null && !first.isRemoved()) courses.put(first.tickCount, first.course()); });
            h.startSequence().thenWaitUntil(() -> h.assertTrue(first.isRemoved() && second[0] != null && second[0].isRemoved(), "both have burst")).thenExecute(() -> {
                Vec3 kept = courses.values().iterator().next();
                for (Map.Entry<Integer, Vec3> e : courses.entrySet())
                    h.assertTrue(e.getValue().equals(kept), "the first is let go by the second press and keeps its course: " + e.getValue() + " at tick " + e.getKey());
                h.assertTrue(courses.size() > 8 && !first.guided(), "seen over its flight, and no longer guided: " + courses.size());
                Vec3 at = second[0].burstAt() == null ? null : h.relativeVec(second[0].burstAt());
                h.assertTrue(at != null && Math.abs(at.z - 22) < 0.01, "the second follows the aim turned away to the right, to the wall there: " + at);
                p.stopUsingItem();
                wall(h, 23, false, Blocks.AIR);
                wall(h, 22, true, Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_steer", timeoutTicks = 200)
    public void the_launcher_slows_its_holder_to_seven_tenths_and_to_half_while_guiding(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ItemStack gun = launcher();
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 20), ItemStack.EMPTY);
            AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
            double base = speed.getBaseValue();
            LauncherWalk.update(p);
            h.assertTrue(speed.getModifier(LauncherWalk.MODIFIER) == null && Math.abs(speed.getValue() - base) < 1e-9, "empty-handed: their own speed");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.STONE));
            LauncherWalk.update(p);
            h.assertTrue(Math.abs(speed.getValue() - base) < 1e-9, "with anything else in hand: their own speed");
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            LauncherWalk.update(p);
            h.assertTrue(Math.abs(speed.getValue() - base * 0.7) < 1e-9, "with the launcher in hand: seven tenths: " + speed.getValue() / base);
            p.setSprinting(true);
            h.assertTrue(Firing.holdBack(p, WeaponData.pattern(LAUNCHER)) && !p.isSprinting(), "and no sprint");
            gun.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            List<RocketEntity> out = rockets(h, p);
            h.assertTrue(out.size() == 1, "a rocket fired");
            RocketEntity r = out.get(0);
            h.runAfterDelay(2, () -> {
                try {
                    LauncherWalk.update(p);
                    h.assertTrue(r.guided() && Steering.guiding(p, h.getLevel().getGameTime()) && Math.abs(speed.getValue() - base * 0.5) < 1e-9,
                            "guiding the rocket: half: " + speed.getValue() / base);
                    p.releaseUsingItem();
                } catch (RuntimeException e) {
                    r.discard(); // never left flying through the neighbouring tests
                    throw e;
                }
            });
            h.runAfterDelay(5, () -> {
                LauncherWalk.update(p);
                h.assertTrue(!r.guided() && Math.abs(speed.getValue() - base * 0.7) < 1e-9, "let go: seven tenths again: " + speed.getValue() / base);
                r.discard();
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.OFF_HAND, gun);
                LauncherWalk.update(p);
                h.assertTrue(Math.abs(speed.getValue() - base * 0.7) < 1e-9, "in the off hand: seven tenths");
                p.setSprinting(true);
                gun.inventoryTick(h.getLevel(), p, 40, false);
                h.assertTrue(!p.isSprinting(), "and no sprint with it in the off hand either");
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                LauncherWalk.update(p);
                h.assertTrue(speed.getModifier(LauncherWalk.MODIFIER) == null && Math.abs(speed.getValue() - base) < 1e-9, "put away: their own speed, the modifier gone");
                h.succeed();
            });
        });
    }
}
