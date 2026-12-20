package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.network.HitPacket;
import com.mrgregles.bsp_weapons.network.StrikePacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.weapon.HitLook;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.PulseEntity;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The hit as both ends see it (D599, 14e): which hits show their shooter the marker, in what colour, and where the sparks are
 * thrown. The marker and the sparks themselves are drawn by the client and are not seen here.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class HitMarkGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** Blocks where a mod stops a shot, as BSP-Core's frozen ground does: the impact refused with no damage. */
    private static final java.util.Set<BlockPos> STOP_AT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.ProjectileImpactEvent e) -> {
            if (e.getRayTraceResult() instanceof net.minecraft.world.phys.BlockHitResult b && STOP_AT.contains(b.getBlockPos()))
                e.setImpactResult(net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        });
    }

    @GameTest(template = EMPTY, batch = "hit_marks")
    public void the_marker_fades_in_three_tenths_and_the_sparks_follow_the_particle_setting(GameTestHelper h) {
        h.assertTrue(HitLook.markAlpha(0) == 1 && Math.abs(HitLook.markAlpha(150) - 0.5f) < 1e-6 && HitLook.markAlpha(300) == 0 && HitLook.markAlpha(-1) == 0,
                "full at the hit, half at 0.15 s, gone at 0.3 s, nothing before: " + HitLook.markAlpha(150));
        h.assertTrue(HitLook.MARK_FROM > 0 && HitLook.MARK_TO > HitLook.MARK_FROM && HitLook.MARK_TO <= 12, "four ticks clear of the crosshair's middle, short of a large gap");
        h.assertTrue(HitLook.sparks(1) == 8 && HitLook.sparks(0.5) == 4 && HitLook.sparks(0.1) == 1 && HitLook.sparks(Double.NaN) == 1 && HitLook.sparks(0) == 1,
                "eight sparks, four at decreased particles, one at minimal");
        // a spark started at this speed, slowed as the game slows a particle each tick, comes to rest the reach away within its life
        double reach = HitLook.SPARK_REACH, v = HitLook.sparkSpeed(reach, HitLook.SPARK_TICKS), gone = 0;
        for (int t = 0; t < HitLook.SPARK_TICKS; t++) {
            gone += v;
            v *= HitLook.PARTICLE_KEEP;
        }
        h.assertTrue(Math.abs(gone - reach) < 1e-9, "a spark goes its reach in its life: " + gone);
        h.assertTrue(HitLook.SPARK_TICKS * 50 >= 300 && HitLook.SPARK_TICKS * 50 <= 400, "a spark lasts about a third of a second, as on the page");
        h.assertTrue(Integer.parseInt(WeaponsNetwork.PROTOCOL) >= 12, "the protocol is 12 or later: a client without the hit's messages cannot join");
        // a spark's course: never into what it struck, always one block long
        Vec3 back = new Vec3(-1, 0, 0);
        net.minecraft.util.RandomSource rand = net.minecraft.util.RandomSource.create(7);
        for (int i = 0; i < 200; i++) {
            Vec3 d = new Vec3(rand.nextGaussian(), rand.nextGaussian(), rand.nextGaussian());
            if (d.lengthSqr() < 1e-6) continue;
            d = d.normalize();
            Vec3 c = HitLook.sparkCourse(d, back);
            h.assertTrue(c.dot(back) >= HitLook.SPARK_BACK - 1e-9 && Math.abs(c.length() - 1) < 1e-9, "a spark flies back off the face: " + d + " became " + c);
            if (d.dot(back) >= HitLook.SPARK_BACK) h.assertTrue(c.equals(d), "one already flying back is left as it is");
        }
        h.assertTrue(HitLook.sparkCourse(new Vec3(1, 0, 0), back).dot(back) >= HitLook.SPARK_BACK, "even one flying straight into it");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "hit_marks")
    public void the_messages_read_back_whole_and_keep_within_their_bounds(GameTestHelper h) {
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        new HitPacket(0xFF4DA3FF).encode(buf);
        h.assertTrue(HitPacket.decode(buf).colour() == 0x4DA3FF, "a marker's colour is a colour, nothing above it");
        buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        new StrikePacket(new Vec3(1.5, 2.25, -3.5), new Vec3(0, 0, -4), 0x19D3B0).encode(buf);
        StrikePacket read = StrikePacket.decode(buf);
        h.assertTrue(read.at().equals(new Vec3(1.5, 2.25, -3.5)) && read.course().distanceTo(new Vec3(0, 0, -1)) < 1e-6 && read.colour() == 0x19D3B0 && read.sound(),
                "a strike reads back with its place whole and its course one block long: " + read);
        h.assertTrue(new StrikePacket(Vec3.ZERO, Vec3.ZERO, 0).course().equals(new Vec3(0, 0, 1)) && new StrikePacket(Vec3.ZERO, new Vec3(Double.NaN, 0, 0), 0).course().equals(new Vec3(0, 0, 1)),
                "a course of no length or no number is taken as one way");
        h.assertTrue(!new StrikePacket(new Vec3(Double.NaN, 0, 0), Vec3.ZERO, 0).sound() && !new StrikePacket(new Vec3(0, Double.POSITIVE_INFINITY, 0), Vec3.ZERO, 0).sound(),
                "a place that is no number is no strike");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "hit_marks")
    public void a_shooter_is_marked_once_for_a_hit_on_anyone_but_themselves(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h), other = TestPlayers.mockServerPlayer(h);
        Pig a = pig(h, new Vec3(4.5, 2, 4.5)), b = pig(h, new Vec3(6.5, 2, 4.5));
        List<Object[]> marks = new ArrayList<>();
        BiConsumer<ServerPlayer, HitPacket> before = HitPacket.SENT;
        HitPacket.SENT = (to, packet) -> { marks.add(new Object[]{to, packet}); before.accept(to, packet); };
        try {
            HitPacket.mark(p, List.of(a, b), 0x4DA3FF);
            h.assertTrue(marks.size() == 1 && marks.get(0)[0] == p && ((HitPacket) marks.get(0)[1]).colour() == 0x4DA3FF, "one marker for two hit, to the shooter, in the shot's colour: " + marks.size());
            marks.clear();
            HitPacket.mark(p, List.of(p), 0x4DA3FF);
            h.assertTrue(marks.isEmpty(), "a hit on the shooter alone shows them nothing");
            HitPacket.mark(p, List.of(p, other), 0x4DA3FF);
            h.assertTrue(marks.size() == 1 && marks.get(0)[0] == p, "a hit on the shooter and another player shows the shooter the marker");
            marks.clear();
            HitPacket.mark(p, List.of(), 0x4DA3FF);
            HitPacket.mark(null, List.of(a), 0x4DA3FF);
            HitPacket.mark(b, List.of(a), 0x4DA3FF);
            HitPacket.mark(p, null, 0x4DA3FF);
            h.assertTrue(marks.isEmpty(), "nothing hit, nobody behind it, a shooter who is no player: no marker");
            net.minecraftforge.common.util.FakePlayer machine = net.minecraftforge.common.util.FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "wp_test_machine"));
            HitPacket.mark(machine, List.of(a), 0x4DA3FF);
            h.assertTrue(marks.isEmpty(), "a machine's stand-in player is sent nothing: it has nowhere to show it");
            other.setHealth(0);
            HitPacket.mark(other, List.of(a), 0x4DA3FF);
            h.assertTrue(marks.isEmpty(), "nor a shooter lying dead");
            // the sparks reach a far shooter of their own, for the scope; one near is sent them with those near
            ServerLevel level = h.getLevel();
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
            p.moveTo(at.x + 40, at.y, at.z);
            h.assertTrue(StrikePacket.farShooter(level, at, p), "a shooter forty blocks off is sent the sparks");
            p.moveTo(at.x + 10, at.y, at.z);
            h.assertTrue(!StrikePacket.farShooter(level, at, p), "one ten blocks off has them with the players near");
            machine.moveTo(at.x + 40, at.y, at.z);
            h.assertTrue(!StrikePacket.farShooter(level, at, machine) && !StrikePacket.farShooter(level, at, b) && !StrikePacket.farShooter(level, at, null),
                    "a machine's player, a pig and nobody are sent nothing of their own");
            ServerPlayer unconnected = new ServerPlayer(level.getServer(), level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "wp_test_unconnected"));
            unconnected.setPos(at.x + 40, at.y, at.z); // moveTo would ask its connection
            HitPacket.mark(unconnected, List.of(a), 0x4DA3FF);
            h.assertTrue(!StrikePacket.farShooter(level, at, unconnected) && marks.isEmpty(), "a player with no connection is sent nothing, rather than the server failing");
        } finally {
            HitPacket.SENT = before;
            a.discard();
            b.discard();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "hit_marks_flight", timeoutTicks = 200)
    public void every_shot_that_lands_marks_its_shooter_and_a_lance_or_slug_sparks_where_it_struck(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            ServerPlayer p = TestPlayers.mockServerPlayer(h);
            Vec3 stand = h.absoluteVec(new Vec3(1.5, 2, 1.5));
            p.moveTo(stand.x, stand.y, stand.z, 0, 0);
            TestPlayers.setMode(p, GameType.ADVENTURE); // breaks nothing of the test's
            final int LANCE = 0x4DA3FF, WALL = 0x19D3B0, MOBS = 0xB58CFF, REFUSED = 0xFFD23A, BALL = 0x9AA3B5, ROCKET = 0x123456, STOPPED = 0x777777, STOPPED_BALL = 0x888888, LATE = 0x999999;
            BlockPos stopLance = new BlockPos(12, 2, 5), stopBall = new BlockPos(12, 2, 9); // a mod stops a lance and a ball here
            for (BlockPos s : List.of(stopLance, stopBall)) {
                h.setBlock(s, Blocks.STONE);
                STOP_AT.add(h.absolutePos(s));
            }
            Pig lanced = pig(h, new Vec3(10.5, 2, 3.5)); // a lance hits it
            for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(12, y, 7), Blocks.STONE); // a lance strikes the wall
            Pig shooterPig = pig(h, new Vec3(1.5, 2, 11.5)), shotPig = pig(h, new Vec3(10.5, 2, 11.5)); // a pig's lance hits a pig
            Pig spared = pig(h, new Vec3(10.5, 2, 15.5)); // a lance lands on it and is refused
            Pig latePig = pig(h, new Vec3(10.5, 2, 13.5)); // a lance whose shooter has died and come back hits it
            spared.setInvulnerable(true);
            Pig balled = pig(h, new Vec3(6.5, 2, 19.5)); // a ball bursts on it
            Pig near = pig(h, new Vec3(12.5, 2, 22.5)), behind = pig(h, new Vec3(13.5, 2, 22.5)); // a rocket's blast hurts both
            List<Object[]> marks = Collections.synchronizedList(new ArrayList<>());
            List<StrikePacket> strikes = Collections.synchronizedList(new ArrayList<>());
            BiConsumer<ServerPlayer, HitPacket> beforeMarks = HitPacket.SENT;
            Consumer<StrikePacket> beforeStrikes = StrikePacket.SENT;
            HitPacket.SENT = (to, packet) -> { marks.add(new Object[]{to, packet}); beforeMarks.accept(to, packet); };
            StrikePacket.SENT = s -> { strikes.add(s); beforeStrikes.accept(s); };
            List<Entity> shots = new ArrayList<>();
            shots.add(launch(level, h, new LaserBoltEntity(level, p, 4, 0, 30, LANCE), 3.5, new Vec3(2, 0, 0)));
            shots.add(launch(level, h, new LaserBoltEntity(level, p, 4, 0, 30, WALL), 7.5, new Vec3(2, 0, 0)));
            shots.add(launch(level, h, new LaserBoltEntity(level, shooterPig, 4, 0, 30, MOBS), 11.5, new Vec3(2, 0, 0)));
            shots.add(launch(level, h, new LaserBoltEntity(level, p, 4, 0, 30, REFUSED), 15.5, new Vec3(2, 0, 0)));
            shots.add(launch(level, h, new PulseEntity(level, p, 2, 30, BALL, 1, 20), 19.5, new Vec3(1, 0, 0)));
            shots.add(launch(level, h, new RocketEntity(level, p, 4, 30, ROCKET, 2).look(0xFFFFFF, 0xFFFFFF, 0), 22.5, new Vec3(1, 0, 0)));
            shots.add(launch(level, h, new LaserBoltEntity(level, p, 4, 0, 30, STOPPED), 5.5, new Vec3(2, 0, 0)));
            LaserBoltEntity late = new LaserBoltEntity(level, p, 4, 0, 30, LATE);
            late.setOwner(TestPlayers.mockServerPlayer(h, p.getGameProfile())); // the shooter come back: another entity
            shots.add(launch(level, h, late, 13.5, new Vec3(2, 0, 0)));
            shots.add(launch(level, h, new PulseEntity(level, p, 2, 30, STOPPED_BALL, 1, 20), 9.5, new Vec3(1, 0, 0)));
            h.startSequence().thenWaitUntil(() -> h.assertTrue(shots.stream().allMatch(Entity::isRemoved), "every shot has ended")).thenExecute(() -> {
                try {
                    List<Integer> marked = new ArrayList<>();
                    synchronized (marks) { for (Object[] m : marks) marked.add(((HitPacket) m[1]).colour()); }
                    synchronized (marks) { h.assertTrue(marks.stream().allMatch(m -> m[0] == p), "every marker goes to the shooter"); }
                    Collections.sort(marked);
                    List<Integer> want = new ArrayList<>(List.of(LANCE, BALL, ROCKET));
                    Collections.sort(want);
                    h.assertTrue(marked.equals(want), "the lance, the ball and the rocket that landed mark their shooter once each, in their colours; the wall, the pig's shot, the refused hit, the stopped shots and the lance of a shooter come back mark nobody: " + marked);
                    h.assertTrue(latePig.getHealth() < latePig.getMaxHealth(), "the lance of the shooter come back did land");
                    AABB here = new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24)));
                    List<StrikePacket> mine = new ArrayList<>();
                    synchronized (strikes) { for (StrikePacket s : strikes) if (here.contains(s.at())) mine.add(s); }
                    h.assertTrue(mine.stream().noneMatch(s -> s.colour() == BALL || s.colour() == ROCKET || s.colour() == STOPPED_BALL), "a ball and a rocket burst there instead of sparking, a ball a mod stopped too");
                    h.assertTrue(Math.abs(one(h, mine, STOPPED).at().x - h.absolutePos(stopLance).getX()) < 1e-6, "a lance a mod stopped sparks on the face where it was stopped");
                    StrikePacket lance = one(h, mine, LANCE), wall = one(h, mine, WALL);
                    one(h, mine, MOBS);
                    one(h, mine, REFUSED);
                    h.assertTrue(Math.abs(lance.at().x - lanced.getBoundingBox().minX) < 1e-6 && lance.course().distanceTo(new Vec3(1, 0, 0)) < 1e-6,
                            "the lance sparks on the pig's own side, where it went in, not the step short of it: " + lance.at().x + " against " + lanced.getBoundingBox().minX);
                    h.assertTrue(Math.abs(wall.at().x - h.absolutePos(new BlockPos(12, 0, 0)).getX()) < 1e-6, "and on the wall's face: " + wall.at());
                    h.assertTrue(lanced.getHealth() < lanced.getMaxHealth() && spared.getHealth() == spared.getMaxHealth() && near.getHealth() < near.getMaxHealth()
                            && behind.getHealth() < near.getMaxHealth() && balled.getHealth() < balled.getMaxHealth(), "the hits that marked did land, on both of the rocket's, and the refused one did not");
                } finally {
                    HitPacket.SENT = beforeMarks;
                    StrikePacket.SENT = beforeStrikes;
                    for (Pig pig : List.of(lanced, shooterPig, shotPig, spared, latePig, balled, near, behind)) pig.discard();
                    for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(12, y, 7), Blocks.AIR);
                    for (BlockPos s : List.of(stopLance, stopBall)) {
                        STOP_AT.remove(h.absolutePos(s));
                        h.setBlock(s, Blocks.AIR);
                    }
                }
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "hit_marks_rules", timeoutTicks = 200)
    public void a_refused_lance_a_grenade_and_a_shooter_gone_to_another_world_show_nothing(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            final int REFUSED = 0x445566, TRAVELLER = 0x556677;
            List<Object[]> marks = Collections.synchronizedList(new ArrayList<>());
            List<StrikePacket> strikes = Collections.synchronizedList(new ArrayList<>());
            BiConsumer<ServerPlayer, HitPacket> beforeMarks = HitPacket.SENT;
            Consumer<StrikePacket> beforeStrikes = StrikePacket.SENT;
            HitPacket.SENT = (to, packet) -> { marks.add(new Object[]{to, packet}); beforeMarks.accept(to, packet); };
            StrikePacket.SENT = s -> { strikes.add(s); beforeStrikes.accept(s); };
            // D616: a pig's lance meets a player, whom only a player may hurt: it ends there, showing nothing
            ServerPlayer target = TestPlayers.mockServerPlayer(h);
            Vec3 stand = h.absoluteVec(new Vec3(10.5, 2, 3.5));
            target.moveTo(stand.x, stand.y, stand.z, 0, 0);
            TestPlayers.setMode(target, GameType.SURVIVAL);
            level.addNewPlayer(target);
            Pig pigShooter = pig(h, new Vec3(1.5, 2, 3.5));
            // D615: a thrown grenade bursts by a pig, its thrower a player
            ServerPlayer thrower = TestPlayers.mockServerPlayer(h);
            Vec3 throwFrom = h.absoluteVec(new Vec3(1.5, 2, 9.5));
            thrower.moveTo(throwFrom.x, throwFrom.y, throwFrom.z, 0, 0);
            Pig nearGrenade = pig(h, new Vec3(10.5, 2, 9.5));
            // a lance whose shooter has gone to another world before it lands
            ServerPlayer traveller = TestPlayers.mockServerPlayer(h);
            traveller.moveTo(throwFrom.x, throwFrom.y, throwFrom.z + 6, 0, 0);
            Pig travelled = pig(h, new Vec3(10.5, 2, 15.5));
            List<Entity> shots = new ArrayList<>();
            shots.add(launch(level, h, new LaserBoltEntity(level, pigShooter, 4, 0, 30, REFUSED), 3.5, new Vec3(2, 0, 0)));
            shots.add(launch(level, h, new LaserBoltEntity(level, traveller, 4, 0, 30, TRAVELLER), 15.5, new Vec3(2, 0, 0)));
            traveller.setServerLevel(level.getServer().getLevel(net.minecraft.world.level.Level.NETHER));
            com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity grenade = new com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity(level, thrower);
            Vec3 by = h.absoluteVec(new Vec3(9.5, 2.2, 9.5));
            grenade.setPos(by.x, by.y, by.z);
            level.addFreshEntity(grenade);
            grenade.burst();
            h.startSequence().thenWaitUntil(() -> h.assertTrue(shots.stream().allMatch(Entity::isRemoved), "every shot has ended")).thenExecute(() -> {
                try {
                    h.assertTrue(marks.isEmpty(), "no marker: not for a refused lance, a grenade (D615) or a shooter gone to another world: " + marks.size());
                    h.assertTrue(strikes.stream().noneMatch(s -> s.colour() == REFUSED), "a lance refused at a player throws no sparks (D616)");
                    h.assertTrue(target.getHealth() == target.getMaxHealth() && nearGrenade.getHealth() < nearGrenade.getMaxHealth() && travelled.getHealth() < travelled.getMaxHealth(),
                            "the player is unhurt; the grenade's burst and the traveller's lance did land: " + target.getHealth() + ", " + nearGrenade.getHealth() + ", " + travelled.getHealth());
                } finally {
                    HitPacket.SENT = beforeMarks;
                    StrikePacket.SENT = beforeStrikes;
                    target.discard();
                    for (Pig pig : List.of(pigShooter, nearGrenade, travelled)) pig.discard();
                }
            }).thenSucceed();
        });
    }

    /** The one strike of this colour. */
    private static StrikePacket one(GameTestHelper h, List<StrikePacket> strikes, int colour) {
        List<StrikePacket> of = strikes.stream().filter(s -> s.colour() == colour).toList();
        h.assertTrue(of.size() == 1, "one strike in " + Integer.toHexString(colour) + ": " + of.size());
        return of.get(0);
    }

    /** A shot set off along the lane at {@code z}, from x 3, at the height of a pig's middle. */
    private static Entity launch(ServerLevel level, GameTestHelper h, LaserBoltEntity shot, double z, Vec3 velocity) {
        Vec3 from = h.absoluteVec(new Vec3(3, 2.45, z));
        shot.setPos(from.x, from.y, from.z);
        shot.fly(velocity);
        level.addFreshEntity(shot);
        return shot;
    }

    /** A still pig with a hundred health, at a relative place. */
    private static Pig pig(GameTestHelper h, Vec3 at) {
        Pig pig = h.spawn(EntityType.PIG, at);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        pig.setHealth(100);
        return pig;
    }
}
