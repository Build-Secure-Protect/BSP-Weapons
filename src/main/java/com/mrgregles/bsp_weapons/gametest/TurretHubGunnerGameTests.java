package com.mrgregles.bsp_weapons.gametest;

import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.HUB;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.ROW;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.clear;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.one;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.volley;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.why;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.gametest.TurretHubOrderGameTests.Base;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.GunnerOrderPacket;
import com.mrgregles.bsp_weapons.network.GunnerPacket;
import com.mrgregles.bsp_weapons.network.TurretHubActionPacket;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.TotemWatch;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.weapon.TurretShotEntity;
import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** WP-19c, turrets fired by hand from a Hub: one after another, and several at one point with the Volley Upgrade. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretHubGunnerGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_hub_gunner", TOTEM = "turret_hub_volley_totem", REGION = "turret_hub_pvp";
    private static boolean pvp;
    private static int limit;
    /** Where the gunner stands, before the console. */
    private static final Vec3 STAND = new Vec3(3.5, 2, 11.2);

    @BeforeBatch(batch = BATCH)
    public static void hubBegins(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true); // the test server has it off
    }

    @AfterBatch(batch = BATCH)
    public static void hubEnds(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @BeforeBatch(batch = TOTEM)
    public static void totemBegins(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true); // the test server has it off
        limit = WeaponsConfig.TURRETS_PER_TOTEM.get();
        WeaponsConfig.TURRETS_PER_TOTEM.set(2);
    }

    @AfterBatch(batch = TOTEM)
    public static void totemEnds(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
        WeaponsConfig.TURRETS_PER_TOTEM.set(limit); // whatever became of the test
    }

    @BeforeBatch(batch = REGION)
    public static void regionBegins(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true); // the test server has it off
    }

    @AfterBatch(batch = REGION)
    public static void regionEnds(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    /** A gunner who is in the world, before the Hub. */
    private static ServerPlayer gunner(GameTestHelper h) {
        return TurretAiGameTests.raider(h, STAND.x, STAND.y, STAND.z);
    }

    private static boolean holds(TurretBaseBlockEntity t, ServerPlayer p) {
        return p.getUUID().equals(t.gun().gunner()) && Gunners.base(p) == t;
    }

    /** Takes a turret from the Hub's screen: the refusal, or "". */
    private static String take(GameTestHelper h, Base x, ServerPlayer p, TurretBaseBlockEntity t) {
        TurretHubOrderGameTests.open(h, p, x.hub());
        return why(TurretHubActionPacket.of(x.hub().getBlockPos(), TurretHubActionPacket.TAKE, t.getBlockPos(), true).apply(p));
    }

    private static void order(ServerPlayer p, int order) {
        new GunnerOrderPacket(order).apply(p);
    }

    private static Pig pig(GameTestHelper h, double x, double z) {
        return TurretAiGameTests.mob(h, EntityType.PIG, x, z, 5000);
    }

    /** The shots now in the air that a hand fired from this turret. */
    private static int fired(GameTestHelper h, TurretBaseBlockEntity t) {
        return (int) TurretGunnerGameTests.shots(h).stream().filter(s -> !s.isByItself() && s.base().equals(t.getBlockPos())).count();
    }

    private static void end(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) Gunners.letGo(p);
        TurretAiGameTests.gone(players);
        clear(h);
        TestPlayers.removeMobs(h);
    }

    // ---- one turret

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void control_of_a_turret_is_taken_from_the_hubs_screen(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h), other = gunner(h), foe = gunner(h), unseen = TurretAiGameTests.player(h, STAND.x, STAND.y, STAND.z);
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                p.setYRot(33);
                h.assertTrue(take(h, x, p, x.bare()).isEmpty() && holds(x.bare(), p) && x.bare().gun().hub() == x.hub(), "the owner fires a turret fourteen blocks away");
                h.assertTrue(p.containerMenu == p.inventoryMenu, "the screen closes");
                h.assertTrue(p.getLookAngle().distanceTo(TurretAim.way(x.bare().mount(), x.bare().gun().pose())) < 0.01, "they look the way its barrels point: " + p.getLookAngle());
                TestPlayers.setMode(other, net.minecraft.world.level.GameType.CREATIVE); // an admin may use it
                h.assertTrue(take(h, x, other, x.bare()).equals("manned") && holds(x.bare(), p), "nobody takes it from them");
                h.assertTrue(take(h, x, other, x.a()).isEmpty() && holds(x.a(), other), "another turret of the Hub goes to another");
                Gunners.letGo(other);
                Gunners.letGo(p);
                h.assertTrue(TurretHubActionPacket.of(x.hub().getBlockPos(), TurretHubActionPacket.TAKE, x.a().getBlockPos(), true).apply(p) == null && Gunners.base(p) == null, "nothing without the screen open");
                x.a().energy().set(0);
                h.assertTrue(take(h, x, p, x.a()).equals("unpowered"), "not one without power");
                x.a().energy().set(100000);
                EmpStops.stop(h.getLevel(), x.a().getBlockPos(), 5);
                h.assertTrue(take(h, x, p, x.a()).equals("emp_holds"), "nor one an EMP holds");
                TurretHealthGameTests.wreck(h, x.b(), foe);
                h.assertTrue(take(h, x, p, x.b()).equals("wrecked"), "nor a wreck");
                TestPlayers.setMode(unseen, net.minecraft.world.level.GameType.CREATIVE);
                h.assertTrue(take(h, x, unseen, x.bare()).equals("too_far_to_see") && x.bare().gun().gunner() == null, "nor one whose ground their game does not have");
                x.hub().energy().set(0);
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(take(h, x, p, x.bare()).equals("no_answer") && Gunners.base(p) == null, "a dark Hub gives none");
                end(h, p, other, foe);
            }).thenSucceed();
        });
    }

    /** One who fires the far turret, and what then happens to them: whether they go on. */
    private static void after(GameTestHelper h, boolean stays, String say, Consumer<Object[]> then) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h);
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> h.assertTrue(take(h, x, p, x.bare()).isEmpty(), "they take it")).thenIdle(5).thenExecute(() -> {
                h.assertTrue(holds(x.bare(), p), "and hold it, far from it as they are");
                then.accept(new Object[]{x, p});
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(holds(x.bare(), p) == stays && (Gunners.base(p) == null) != stays, say);
                end(h, p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void at_the_hub_sneaking_lets_go(GameTestHelper h) {
        after(h, false, "sneaking lets go", o -> ((ServerPlayer) o[1]).setShiftKeyDown(true));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void at_the_hub_a_push_and_a_hit_do_not_let_go(GameTestHelper h) {
        after(h, true, "they hold on", o -> {
            ServerPlayer p = (ServerPlayer) o[1];
            p.setPos(h.absoluteVec(STAND.add(3, 0, 0)));
            p.setHealth(5);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void moved_away_from_the_hub_they_let_go_even_beside_the_turret(GameTestHelper h) {
        after(h, false, "away from the Hub they lose it", o -> ((ServerPlayer) o[1]).setPos(h.absoluteVec(new Vec3(17.5, 2, 9.5))));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void a_dead_gunner_lets_go(GameTestHelper h) {
        after(h, false, "death lets go", o -> ((ServerPlayer) o[1]).setHealth(0));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void a_hub_without_power_loses_the_turret(GameTestHelper h) {
        after(h, false, "without power the Hub loses it", o -> ((Base) o[0]).hub().energy().set(0));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void an_emp_on_the_hub_loses_the_turret(GameTestHelper h) {
        after(h, false, "an EMP on the Hub loses it", o -> EmpStops.stop(h.getLevel(), ((Base) o[0]).hub().getBlockPos(), 60));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void a_cut_cable_loses_the_turret(GameTestHelper h) {
        after(h, false, "a cut cable loses it", o -> h.setBlock(new BlockPos(14, 2, ROW), Blocks.AIR));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void a_mined_hub_loses_the_turret(GameTestHelper h) {
        after(h, false, "with the Hub gone it is lost", o -> h.setBlock(HUB, Blocks.AIR));
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void a_turret_whose_ground_they_no_longer_have_is_let_go(GameTestHelper h) {
        after(h, false, "out of their sight it is let go", o -> {
            ServerPlayer p = (ServerPlayer) o[1];
            p.tickCount = 10;
            Gunners.onTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
            h.assertTrue(holds(((Base) o[0]).bare(), p), "in sight it is not");
            SectionPos stood = p.getLastSectionPos();
            p.setLastSectionPos(SectionPos.of(stood.x() + 200, 0, 0));
            Gunners.onTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
            p.setLastSectionPos(stood);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void the_wheel_goes_to_the_next_turret_that_can_be_taken(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h);
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                List<BlockPos> row = x.hub().turrets().stream().map(TurretHubBlockEntity.Assigned::base).toList();
                TurretBaseBlockEntity[] t = row.stream().map(at -> (TurretBaseBlockEntity) h.getLevel().getBlockEntity(at)).toArray(TurretBaseBlockEntity[]::new);
                h.assertTrue(t.length == 3 && take(h, x, p, t[0]).isEmpty(), "the first of three");
                order(p, GunnerOrderPacket.NEXT);
                h.assertTrue(holds(t[1], p) && t[0].gun().gunner() == null, "the next in the row, and the first is free");
                order(p, GunnerOrderPacket.NEXT);
                order(p, GunnerOrderPacket.NEXT);
                h.assertTrue(holds(t[0], p), "after the last the first");
                order(p, GunnerOrderPacket.BEFORE);
                h.assertTrue(holds(t[2], p), "and back to the last");
                t[0].energy().set(0);
                order(p, GunnerOrderPacket.NEXT);
                h.assertTrue(holds(t[1], p), "one without power is passed over");
                t[2].energy().set(0);
                order(p, GunnerOrderPacket.NEXT);
                h.assertTrue(holds(t[1], p), "with no other to take they keep the one they have");
                Gunners.letGo(p);
                order(p, GunnerOrderPacket.NEXT);
                h.assertTrue(Gunners.base(p) == null, "nobody without a turret gets one");
                t[0].energy().set(100000);
                end(h, p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void going_from_turret_to_turret_fires_no_faster_than_one(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h);
            Base x = Base.of(h, p);
            boolean[] both = {false};
            x.ready(h).thenExecute(() -> {
                h.assertTrue(take(h, x, p, x.a()).isEmpty(), "the Mantis");
                Gunners.trigger(p, true);
            }).thenWaitUntil(() -> h.assertTrue(fired(h, x.a()) > 0, "it fires")).thenExecute(() -> {
                h.assertTrue(take(h, x, p, x.bare()).isEmpty(), "at once the next");
                Gunners.trigger(p, true);
            }).thenExecuteFor(2, () -> both[0] |= fired(h, x.bare()) > 0).thenExecute(() -> h.assertTrue(!both[0], "the next waits out the shot of the one before"))
                    .thenWaitUntil(() -> h.assertTrue(fired(h, x.bare()) > 0, "and then fires")).thenExecute(() -> end(h, p)).thenSucceed();
        });
    }

    // ---- a volley

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void the_marked_turrets_fire_at_one_point_each_from_its_own_stores(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h), other = gunner(h);
            Base x = Base.of(h, p);
            Pig pig = pig(h, 14.5, 11.5); // before the first two, behind the third
            int[] rounds = {0};
            Set<BlockPos> seen = new HashSet<>();
            Runnable watch = () -> TurretGunnerGameTests.shots(h).stream().filter(s -> !s.isByItself()).forEach(s -> seen.add(s.base()));
            x.ready(h).thenExecute(() -> {
                h.assertTrue(take(h, x, p, x.a()).isEmpty(), "the first");
                order(p, GunnerOrderPacket.VOLLEY);
                h.assertTrue(!x.a().gun().inVolley(), "no volley without its upgrade");
                x.hub().fit(one(volley()));
                x.hub().mark(p, x.bare().getBlockPos(), true);
                order(p, GunnerOrderPacket.VOLLEY);
                h.assertTrue(x.a().gun().inVolley() && x.bare().gun().follows(p) && !x.b().gun().follows(p), "the marked one joins, the other does not");
                h.assertTrue(x.hub().along(p).equals(List.of(x.bare().getBlockPos())) && Gunners.base(p) == x.a(), "and they still look from the first");
                x.hub().mark(p, x.b().getBlockPos(), true);
                rounds[0] = x.b().roundsLeft();
                TurretGunnerGameTests.look(p, x.a(), pig.getBoundingBox().getCenter());
            }).thenIdle(60).thenExecute(() -> {
                h.assertTrue(x.b().gun().follows(p), "one marked later joins within half a second");
                h.assertTrue(TurretGunnerGameTests.shots(h).isEmpty() && x.b().roundsLeft() == rounds[0], "none fires before the trigger is pulled");
                Gunners.trigger(p, true);
            }).thenExecuteFor(40, () -> {
                TurretGunnerGameTests.look(p, x.a(), pig.getBoundingBox().getCenter());
                watch.run();
            }).thenExecute(() -> {
                h.assertTrue(seen.equals(Set.of(x.a().getBlockPos(), x.b().getBlockPos())), "both that reach the point fire, the one that cannot holds its fire: " + seen);
                h.assertTrue(x.b().roundsLeft() < rounds[0] && x.b().gun().heat() > 0 && x.bare().gun().heat() == 0, "the second spends its own rounds and is hot itself");
                h.assertTrue(TurretAiGameTests.lost(pig) > 0, "and the pig is hit");
                h.assertTrue(why(x.hub().take(other, x.b().getBlockPos())).equals("no_answer") && Gunners.base(other) == null, "a stranger has no say");
                order(p, GunnerOrderPacket.NEXT);
                TurretBaseBlockEntity now = Gunners.base(p);
                h.assertTrue(now != x.a() && now != null && now.gun().inVolley() && now.gun().follows(p) == false && x.hub().along(p).size() == 1, "going to another, the volley goes on: " + x.hub().along(p));
                order(p, GunnerOrderPacket.ALONE);
            }).thenIdle(3).thenExecute(() -> {
                h.assertTrue(x.hub().along(p).isEmpty() && Gunners.base(p) != null, "alone again, the others are free");
                order(p, GunnerOrderPacket.VOLLEY);
                h.assertTrue(x.hub().along(p).size() == 1, "and again a volley");
                x.hub().upgrades().setStackInSlot(TurretHubBlockEntity.VOLLEY, ItemStack.EMPTY);
            }).thenIdle(3).thenExecute(() -> {
                h.assertTrue(x.hub().along(p).isEmpty() && !Gunners.base(p).gun().inVolley(), "its upgrade taken out, the volley is over");
                x.hub().fit(one(volley()));
                order(p, GunnerOrderPacket.VOLLEY);
                p.setShiftKeyDown(true);
            }).thenIdle(3).thenExecute(() -> {
                for (TurretBaseBlockEntity t : List.of(x.a(), x.b(), x.bare())) h.assertTrue(t.gun().gunner() == null, "letting go frees them all");
                end(h, p, other);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void only_turrets_nobody_fires_and_that_can_fire_join(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h), other = gunner(h);
            TestPlayers.setMode(other, net.minecraft.world.level.GameType.CREATIVE);
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                x.hub().fit(one(volley()));
                for (TurretBaseBlockEntity t : List.of(x.b(), x.bare())) x.hub().mark(p, t.getBlockPos(), true);
                h.assertTrue(take(h, x, other, x.b()).isEmpty() && take(h, x, p, x.a()).isEmpty(), "two gunners at one Hub");
                x.bare().energy().set(0);
                order(p, GunnerOrderPacket.VOLLEY);
                h.assertTrue(x.hub().along(p).isEmpty() && holds(x.b(), other), "neither one another fires nor one without power joins");
                x.bare().energy().set(100000);
            }).thenIdle(12).thenExecute(() -> {
                h.assertTrue(x.hub().along(p).equals(List.of(x.bare().getBlockPos())), "with power it does");
                x.hub().mark(p, x.bare().getBlockPos(), false);
            }).thenIdle(2).thenExecute(() -> {
                h.assertTrue(x.hub().along(p).isEmpty() && x.bare().gun().gunner() == null, "unmarked it is out");
                end(h, p, other);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 900)
    public static void a_volley_and_turrets_by_themselves_share_a_totems_limit(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h);
            Base x = Base.of(h, p);
            BlockPos at = new BlockPos(20, 2, 11);
            BspCore.Totem totem = TurretAiGameTests.totem(h, at, p);
            ServerPlayer thief = TurretAiGameTests.raider(h, 19.5, 2, 12.4);
            thief.getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000);
            thief.setHealth(5000);
            Set<BlockPos> hit = new HashSet<>(), shot = new HashSet<>();
            Consumer<LivingAttackEvent> hears = e -> {
                if (e.getEntity() == thief && e.getSource().getDirectEntity() instanceof TurretShotEntity s) hit.add(s.base());
            };
            MinecraftForge.EVENT_BUS.addListener(hears);
            Runnable aim = () -> {
                TurretGunnerGameTests.look(p, Gunners.base(p), thief.getBoundingBox().getCenter());
                TurretGunnerGameTests.shots(h).forEach(s -> shot.add(s.base()));
            };
            Set<BlockPos> two = Set.of(x.bare().getBlockPos(), x.b().getBlockPos());
            x.ready(h).thenExecute(() -> {
                x.hub().fit(one(volley()));
                x.hub().mark(p, x.b().getBlockPos(), true);
                h.assertTrue(take(h, x, p, x.bare()).isEmpty(), "the nearest, which has no AI block");
                order(p, GunnerOrderPacket.VOLLEY);
            }).thenIdle(80).thenExecute(() -> {
                hit.clear();
                h.assertTrue(new HashSet<>(TotemWatch.three(h.getLevel(), totem)).equals(two), "the two of the volley are the nearest: " + TotemWatch.three(h.getLevel(), totem));
                h.assertTrue(x.a().mind().target() == null, "so the third, by itself, leaves the thief alone");
                Gunners.trigger(p, true);
            }).thenExecuteFor(60, aim).thenExecute(() -> {
                h.assertTrue(hit.equals(two), "both hit the thief: " + hit);
                x.hub().mark(p, x.a().getBlockPos(), true);
                x.hub().mark(p, x.bare().getBlockPos(), true);
                h.assertTrue(x.hub().take(p, x.b().getBlockPos()) == null && x.bare().gun().follows(p), "from here on the nearest fires along"); // and all rest: an overheated one gives its place to the next
            }).thenExecuteFor(130, aim).thenExecute(() -> { // longer than between two searches for its AI block
                h.assertTrue(new HashSet<>(TotemWatch.three(h.getLevel(), totem)).equals(two), "the two are still the two: " + TotemWatch.three(h.getLevel(), totem));
                shot.clear();
                hit.clear();
                Gunners.trigger(p, true);
            }).thenExecuteFor(60, aim).thenExecute(() -> {
                h.assertTrue(shot.contains(x.a().getBlockPos()) && hit.equals(two), "in the volley the third fires, and its shots pass the thief by: " + shot + ", " + hit);
                order(p, GunnerOrderPacket.ALONE);
            }).thenIdle(28).thenExecute(() -> {
                List<BlockPos> then = TotemWatch.three(h.getLevel(), totem);
                MinecraftForge.EVENT_BUS.unregister(hears);
                h.assertTrue(!then.contains(x.bare().getBlockPos()), "out of the volley one without an AI block counts for no totem: " + then);
                h.setBlock(at, Blocks.AIR);
                end(h, p, thief);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = REGION, timeoutTicks = 600)
    public static void a_player_is_hurt_only_where_the_hub_too_may_fight(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h), victim = TurretAiGameTests.raider(h, 20.5, 2, 10.5);
            victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            victim.setHealth(1000);
            Base x = Base.of(h, p);
            for (var t : List.of(x.a(), x.b())) x.hub().hold(p, t.getBlockPos(), true);
            String region = "bsp_weapons_hub_test";
            boolean guard = RegionGuard.installed();
            Runnable aim = () -> TurretGunnerGameTests.look(p, x.bare(), victim.getBoundingBox().getCenter());
            x.ready(h).thenIdle(70).thenExecute(() -> {
                for (var t : List.of(x.a(), x.b())) x.hub().hold(p, t.getBlockPos(), true);
                if (guard) { // the Hub alone: its gunner, the turret and the target stand outside
                    RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                    String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(HUB.offset(-1, 0, 0)), h.absolutePos(HUB.offset(1, 1, 0)));
                    String flagged = made == null ? RegionGuardGameTests.Rg.flag(h.getLevel(), region, "pvp", "deny") : made;
                    h.assertTrue(flagged == null, "the region is drawn: " + flagged);
                }
                h.assertTrue(take(h, x, p, x.bare()).isEmpty(), "taken");
                Gunners.trigger(p, true);
                victim.setHealth(1000);
            }).thenExecuteFor(40, aim).thenExecute(() -> {
                float now = victim.getHealth();
                if (guard) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                h.assertTrue(guard ? now == 1000 : now < 1000, "a Hub where PvP is denied hurts no player; without a region it does: " + now);
                victim.setHealth(1000);
            }).thenExecuteFor(40, aim).thenExecute(() -> {
                h.assertTrue(victim.getHealth() < 1000, "with the region gone it does");
                end(h, p, victim);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void what_a_gunner_at_a_hub_is_told_goes_over_whole(GameTestHelper h) {
        GunnerPacket.AtHub hub = new GunnerPacket.AtHub("GATE", 3, true, List.of(new BlockPos(1, 2, 3), new BlockPos(-4, 5, -6)), -170.5f, 12);
        for (GunnerPacket p : List.of(new GunnerPacket(new BlockPos(9, 8, 7), 5, 600, 40, hub), new GunnerPacket(new BlockPos(9, 8, 7), 5, 600, 0, null), new GunnerPacket(null, 0, 0, 0, null))) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            p.encode(buf);
            h.assertTrue(GunnerPacket.decode(buf).equals(p) && buf.readableBytes() == 0, "" + p);
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new GunnerPacket(BlockPos.ZERO, 0, 0, 0, new GunnerPacket.AtHub("", 0, false, List.of(), Float.NaN, 1000)).encode(buf);
        GunnerPacket.AtHub got = GunnerPacket.decode(buf).hub();
        h.assertTrue(got.yaw() == 0 && got.pitch() == 90, "a look that is none is not believed: " + got);
        for (int o = 0; o < 4; o++) {
            FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
            new GunnerOrderPacket(o).encode(b);
            h.assertTrue(GunnerOrderPacket.decode(b).order() == o, "order " + o);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void orders_hard_upon_each_other_do_not_count(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h);
            Base x = Base.of(h, p);
            TurretBaseBlockEntity[] then = new TurretBaseBlockEntity[1];
            GunnerOrderPacket next = new GunnerOrderPacket(GunnerOrderPacket.NEXT);
            x.ready(h).thenExecute(() -> {
                h.assertTrue(take(h, x, p, x.bare()).isEmpty(), "taken");
                next.sent(p);
                then[0] = Gunners.base(p);
                h.assertTrue(then[0] != null && then[0] != x.bare(), "the first order counts");
                next.sent(p);
                h.assertTrue(Gunners.base(p) == then[0], "one in the same tick does not");
            }).thenIdle(4).thenExecute(() -> {
                next.sent(p);
                h.assertTrue(Gunners.base(p) != null && Gunners.base(p) != then[0], "four ticks on, as the wheel sends them, the next does");
                end(h, p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = REGION, timeoutTicks = 600)
    public static void anothers_turret_is_hurt_only_where_the_hub_too_may_fight(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h), foe = TurretAiGameTests.player(h, 22, 2, 14);
            Base x = Base.of(h, p);
            TurretBaseBlockEntity his = TurretAiGameTests.base(h, new BlockPos(19, 2, 10), TurretAiGameTests.mantis(), foe);
            String region = "bsp_weapons_hub_turret";
            boolean guard = RegionGuard.installed();
            Runnable aim = () -> TurretGunnerGameTests.look(p, x.bare(), Vec3.atCenterOf(his.getBlockPos().above()));
            x.ready(h).thenIdle(70).thenExecute(() -> {
                if (guard) {
                    RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                    String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(HUB.offset(-1, 0, 0)), h.absolutePos(HUB.offset(1, 1, 0)));
                    String flagged = made == null ? RegionGuardGameTests.Rg.flag(h.getLevel(), region, "pvp", "deny") : made;
                    h.assertTrue(flagged == null, "the region is drawn: " + flagged);
                }
                h.assertTrue(his.health().left() == 1 && take(h, x, p, x.bare()).isEmpty(), "taken");
                Gunners.trigger(p, true);
            }).thenExecuteFor(40, aim).thenExecute(() -> {
                double left = his.health().left();
                if (guard) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                h.assertTrue(guard ? left == 1 : left < 1, "a Hub where PvP is denied hurts nobody's turret; without a region it does: " + left);
            }).thenExecuteFor(40, aim).thenExecute(() -> {
                h.assertTrue(his.health().left() < 1, "with the region gone it does");
                end(h, p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 600)
    public static void a_turret_told_to_hold_its_fire_takes_no_place_at_a_totem(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = gunner(h);
            Base x = Base.of(h, p);
            BlockPos at = new BlockPos(20, 2, 11);
            BspCore.Totem totem = TurretAiGameTests.totem(h, at, p);
            BlockPos a = x.a().getBlockPos(), b = x.b().getBlockPos();
            x.ready(h).thenIdle(25).thenExecute(() -> {
                h.assertTrue(new HashSet<>(TotemWatch.three(h.getLevel(), totem)).equals(Set.of(a, b)), "both have a place: " + TotemWatch.three(h.getLevel(), totem));
                x.hub().hold(p, b, true);
            }).thenIdle(25).thenExecute(() -> {
                List<BlockPos> then = TotemWatch.three(h.getLevel(), totem); // the place left over may go to a turret of the test beside this one
                h.assertTrue(then.contains(a) && !then.contains(b), "the held one has none: " + then);
                h.setBlock(at, Blocks.AIR);
                end(h, p);
            }).thenSucceed();
        });
    }
}
