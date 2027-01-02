package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretCrowd;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretSweep;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix4f;

import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** WP-18j: what clients are told so that a turret may sweep, find and power down (D789, D793), when the wrench lands (D791), which of many are drawn in full (D794) and how a turret's shapes are grouped. How any of it looks or sounds runs in no headless test. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretMotionGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_motion";
    private static final BlockPos AT = new BlockPos(4, 2, 5), UNDER = AT.below();

    private static int shown(TurretCrowd crowd, long frame, double[] away, boolean[] was, int most) {
        int full = 0;
        for (int i = 0; i < away.length; i++) if (was[i] = crowd.full(frame, away[i], most, was[i])) full++;
        return full;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_nearest_of_a_crowd_are_drawn_in_full(GameTestHelper h) {
        TurretCrowd crowd = new TurretCrowd();
        double[] away = new double[64];
        for (int i = 0; i < 64; i++) away[i] = Math.pow(1.2, i * 37 % 64); // all well apart, in no order
        boolean[] was = new boolean[64];
        shown(crowd, 1, away, was, 16);
        h.assertTrue(shown(crowd, 2, away, was, 16) == 16, "sixteen of sixty-four, by the frame before");
        for (int i = 0; i < 64; i++) h.assertTrue(was[i] == i * 37 % 64 < 16, "and those are the nearest");
        double[] few = {4, 90, 400};
        boolean[] all = new boolean[3];
        shown(crowd, 3, few, all, 16);
        h.assertTrue(shown(crowd, 4, few, all, 16) == 3, "fewer than sixteen are all in full");
        h.assertTrue(shown(crowd, 5, few, all, 0) == 0, "none where none may be");
        // two that change places by a hair do not flicker
        double[] pair = {100, 101};
        boolean[] one = new boolean[2];
        shown(crowd, 6, pair, one, 1);
        shown(crowd, 7, pair, one, 1);
        h.assertTrue(one[0] && !one[1], "the nearer of two");
        shown(crowd, 8, new double[]{101, 100}, one, 1);
        shown(crowd, 9, new double[]{101, 100}, one, 1);
        h.assertTrue(one[0], "keeps its place until the other is clearly nearer");
        shown(crowd, 10, new double[]{140, 100}, one, 1);
        shown(crowd, 11, new double[]{140, 100}, one, 1);
        h.assertTrue(!one[0] && one[1], "and then gives it up");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_sweep_goes_from_side_to_side_without_a_jump(GameTestHelper h) {
        double least = 9, most = -9, fastest = 0, last = TurretSweep.at(0, 0.3).turn();
        for (double t = 0.01; t <= 2 * TurretSweep.ROUND; t += 0.01) {
            double now = TurretSweep.at(t, 0.3).turn();
            least = Math.min(least, now);
            most = Math.max(most, now);
            fastest = Math.max(fastest, Math.abs(now - last) / 0.01);
            last = now;
        }
        h.assertTrue(Math.abs(most - TurretSweep.SIDE) < 1e-3 && Math.abs(least + TurretSweep.SIDE) < 1e-3, "as far to one side as to the other: " + least + " to " + most);
        h.assertTrue(TurretSweep.SIDE < Math.PI / 2, "and never behind a turret without a Drive");
        h.assertTrue(fastest < 1.1, "a slow head with no jump in it: " + fastest + " radians a second");
        h.assertTrue(TurretSweep.at(1, 0.1).turn() != TurretSweep.at(1, 0.4).turn(), "turrets that start apart do not swing as one");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_motion_told", timeoutTicks = 600)
    public void clients_are_told_when_it_watches_and_when_it_finds_someone(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 2, 2, 2);
            TurretBaseBlockEntity be = TurretAiGameTests.base(h, AT, TurretAiGameTests.mantis(), p);
            List<TurretPosePacket> told = new ArrayList<>();
            var was = TurretPosePacket.SENT;
            TurretPosePacket.SENT = t -> {
                if (t.pos().equals(be.getBlockPos())) told.add(t);
            };
            var zombie = new net.minecraft.world.entity.Mob[1];
            h.startSequence().thenIdle(5).thenExecute(() -> {
                h.assertTrue(told.isEmpty() && !be.gun().watching(), "with no AI block it watches for nobody");
                TurretAiGameTests.ai(h, UNDER, p);
            }).thenWaitUntil(() -> h.assertTrue(be.gun().watching(), "with one it does")).thenIdle(30).thenExecute(() -> {
                h.assertTrue(told.size() == 1 && told.get(0).watching() && !told.get(0).hunting(), "said once, not each tick: " + told.size());
                h.assertTrue(be.gun().pose().equals(TurretAim.Pose.REST), "and the server's own gun does not sweep");
                h.assertTrue(be.getUpdateTag().getByte("Doing") == 1, "one who comes later hears of it with the chunk");
                zombie[0] = TurretAiGameTests.mob(h, EntityType.ZOMBIE, 12, 5, 900);
            }).thenWaitUntil(() -> h.assertTrue(be.gun().hunting(), "it finds someone")).thenExecute(() -> {
                h.assertTrue(!be.gun().watching() && told.stream().anyMatch(t -> t.hunting() && !t.watching()), "and says so");
                zombie[0].discard();
            }).thenWaitUntil(() -> h.assertTrue(be.gun().watching() && !be.gun().hunting(), "then watches again")).thenExecute(() -> {
                be.energy().set(0);
            }).thenIdle(3).thenExecute(() -> {
                TurretPosePacket.SENT = was;
                h.assertTrue(!be.gun().watching() && !told.get(told.size() - 1).watching(), "without power it watches no more");
                be.energy().set(100000);
            }).thenWaitUntil(() -> h.assertTrue(be.gun().watching(), "and with it again")).thenExecute(() -> {
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 40);
                h.assertTrue(!be.gun().watching(), "nor while an EMP has stopped it");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void every_word_of_a_turret_comes_through_whole(GameTestHelper h) {
        for (int i = 0; i < 32; i++) {
            TurretPosePacket p = new TurretPosePacket(new BlockPos(i, 70, -i), new TurretAim.Pose(0.5, -0.25), 1, (i & 1) != 0, (i & 2) != 0, (i & 4) != 0, (i & 8) != 0, (i & 16) != 0, (i & 16) != 0 ? i * 300 : 0);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            p.encode(buf);
            h.assertTrue(TurretPosePacket.decode(buf).equals(p) && buf.readableBytes() == 0, "the same after the wire: " + p);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_motion_power", timeoutTicks = 600)
    public void it_is_heard_losing_its_power_and_getting_it_back(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 2, 2, 2);
            TurretBaseBlockEntity be = TurretAiGameTests.base(h, AT, TurretAiGameTests.mantis(), p);
            h.startSequence().thenIdle(5).thenExecute(() -> {
                h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_POWER_DOWN) + MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_POWER_UP) == 0, "setting one with power makes neither sound");
                be.energy().set(0);
            }).thenIdle(3).thenExecute(() -> {
                h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_POWER_DOWN) == 1, "it winds down once");
                be.energy().set(1000);
            }).thenIdle(3).thenExecute(() -> be.energy().set(0)).thenIdle(3).thenExecute(() -> {
                h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_POWER_DOWN) == 1 && MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_POWER_UP) == 0, "one that flickers keeps quiet for five seconds");
            }).thenIdle(100).thenExecute(() -> be.energy().set(100000)).thenIdle(3).thenExecute(() -> {
                h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_POWER_UP) == 1, "then it is heard to come back");
            }).thenIdle(100).thenExecute(() -> {
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 40);
                h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_POWER_DOWN) == 2, "an EMP is heard at once, for a stopped base has no ticks");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_motion_tap", timeoutTicks = 200)
    public void the_wrench_is_heard_as_it_lands_and_only_for_work_done(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 2, 2, 2), other = TurretAiGameTests.player(h, 8, 2, 8);
            TurretBaseBlockEntity be = TurretAiGameTests.base(h, AT, TurretAiGameTests.mantis(), p);
            be.wrench(TurretWrenchItem.Mode.REPAIR, p);
            be.wrench(TurretWrenchItem.Mode.TURN, other);
            h.startSequence().thenIdle(TurretWrenchItem.LANDS + 3).thenExecute(() -> {
                h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_WRENCH) == 0, "a refusal makes no sound");
                be.wrench(TurretWrenchItem.Mode.TURN, p);
                h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_WRENCH) == 0, "it is raised first");
            }).thenIdle(TurretWrenchItem.LANDS - 2).thenExecute(() -> h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_WRENCH) == 0, "and still in the air"))
                    .thenIdle(5).thenExecute(() -> {
                        h.assertTrue(MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_WRENCH) == 1, "then it lands, once");
                        be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
                    }).thenIdle(TurretWrenchItem.LANDS + 2).thenExecute(() -> {
                        h.assertTrue(be.turret().isEmpty() && MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_WRENCH) == 2, "the turret comes off");
                        be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
                        h.assertTrue(be.isRemoved() && MachineSoundGameTests.heard(h, AT, ModSounds.TURRET_WRENCH) == 3, "a base that is gone is heard at once");
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_motion_shot", timeoutTicks = 300)
    public void a_shot_is_left_to_each_client_to_sound(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 2, 2, 2);
            TurretBaseBlockEntity be = TurretAiGameTests.base(h, AT, TurretAiGameTests.mantis(), p);
            int[] fired = {0};
            var was = TurretPosePacket.SENT;
            TurretPosePacket.SENT = t -> {
                if (t.pos().equals(be.getBlockPos()) && t.fired()) fired[0]++;
            };
            var at = net.minecraft.world.phys.Vec3.atCenterOf(be.getBlockPos());
            MachineSoundGameTests.heardNear(at, ModSounds.TURRET_LASER, 3); // the ear is there from here on
            TurretAiGameTests.mob(h, EntityType.ZOMBIE, 12, 5, 900);
            TurretAiGameTests.ai(h, UNDER, p);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(fired[0] >= 3, "it fires")).thenExecute(() -> {
                TurretPosePacket.SENT = was;
                for (var s : List.of(ModSounds.TURRET_LASER, ModSounds.TURRET_CANNON, ModSounds.TURRET_BORE, ModSounds.WEAPON_FIRE)) h.assertTrue(MachineSoundGameTests.heardNear(at, s, 3) == 0, "the server sounds no shot itself: " + s.getId());
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void what_moves_as_one_is_kept_as_one(GameTestHelper h) {
        for (String[] build : new String[][]{{"heavy_turret_chassis", "turret_laser_barrel", "turret_laser_barrel", "turret_feed", "heavy_turret_armour", "turret_drive", "turret_sensor", "turret_full_shield"},
                {"light_turret_chassis", "turret_autocannon_barrel", "turret_siege_bore", "turret_feed", "light_turret_armour"}}) {
            TurretSpec spec = TurretItem.specOf(TurretAiGameTests.turret(build));
            for (TurretLook.Group g : TurretLook.Group.values()) {
                List<String> a = pieces(spec, g, 0, 0), b = pieces(spec, g, 0.4, 0.5);
                h.assertTrue(a.size() == b.size() && (g == TurretLook.Group.HINGE || a.equals(b)), g + " does not change with how the gun is tipped, so one stored shape serves");
                h.assertTrue(g != TurretLook.Group.HINGE || !a.equals(b), "and the hinge does");
            }
            h.assertTrue(TurretLook.bends(spec), "a build with a belt has a hinge");
            // the belt runs on: moved by one whole link it lies as it did
            List<String> still = pieces(spec, TurretLook.Group.HINGE, 0.1, 0), on = pieces(spec, TurretLook.Group.HINGE, 0.1, 1);
            still.removeIf(s -> !s.startsWith("link"));
            on.removeIf(s -> !s.startsWith("link"));
            h.assertTrue(still.size() > 3 && still.subList(1, still.size()).equals(on.subList(0, on.size() - 1)), "each link comes to lie where the next one was");
            // a shot throws the gun straight back along its barrels, and nothing else
            Matrix4f rest = TurretLook.frame(spec, TurretLook.Group.GUNS, 0.7, 0.3, 0, 0), back = TurretLook.frame(spec, TurretLook.Group.GUNS, 0.7, 0.3, 0, 1);
            var way = rest.transformDirection(new org.joml.Vector3f(0, 0, 1));
            var moved = back.getTranslation(new org.joml.Vector3f()).sub(rest.getTranslation(new org.joml.Vector3f()));
            h.assertTrue(Math.abs(moved.dot(way) + moved.length()) < 1e-4 && moved.length() > 2, "straight back: " + moved);
            h.assertTrue(TurretLook.frame(spec, TurretLook.Group.YAW, 0.7, 0.3, 0, 1).equals(TurretLook.frame(spec, TurretLook.Group.YAW, 0.7, 0, 0, 0)), "what only turns stays where it is");
        }
        for (String chassis : List.of("heavy_turret_chassis", "light_turret_chassis")) {
            TurretSpec bare = TurretItem.specOf(TurretAiGameTests.turret(chassis, "turret_laser_barrel"));
            h.assertTrue(TurretLook.bends(bare) == !pieces(bare, TurretLook.Group.HINGE, 0, 0).isEmpty(), "and one without says rightly whether it has: " + chassis);
        }
        h.succeed();
    }

    private static List<String> pieces(TurretSpec spec, TurretLook.Group group, double up, double belt) {
        List<String> all = new ArrayList<>();
        TurretLook.pieces(spec, group, up, belt, false, (shape, at) -> all.add(shape + " " + at.getTranslation(new org.joml.Vector3f()).mul(100).round()));
        return all;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_turret_and_the_wrench_have_what_code_draws_them_from(GameTestHelper h) {
        for (String drawn : List.of("anti_personnel_turret", "turret_wrench")) {
            JsonObject model = model(drawn);
            h.assertTrue(model.get("parent").getAsString().equals("builtin/entity") && model.getAsJsonObject("display").has("gui") && model.getAsJsonObject("display").has("firstperson_righthand"), drawn + " is drawn by code, with a place in each view");
        }
        for (String piece : List.of("turret_wrench_body", "turret_wrench_wheel")) h.assertTrue(model(piece).getAsJsonArray("elements").size() > 0, piece + " is there");
        h.succeed();
    }

    private static JsonObject model(String name) {
        var in = TurretMotionGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/" + name + ".json");
        if (in == null) throw new IllegalStateException("no model " + name);
        return JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject();
    }
}
