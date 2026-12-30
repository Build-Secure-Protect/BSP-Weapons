package com.mrgregles.bsp_weapons.gametest;

import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.HUB;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.ROW;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.clear;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.one;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.volley;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.gametest.TurretHubOrderGameTests.Base;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.GunnerOrderPacket;
import com.mrgregles.bsp_weapons.network.TurretHubActionPacket;
import com.mrgregles.bsp_weapons.network.TurretHubShowPacket;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubShow;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

/** WP-19d, what those who stand near a Hub are told of it, its sounds and its hum. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretHubShowGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_hub_show";
    private static final Vec3 STAND = new Vec3(3.5, 2, 11.2);
    /** The sounds heard at each place while these tests run. */
    private static final Map<BlockPos, List<SoundEvent>> HEARD = new ConcurrentHashMap<>();
    private static boolean listening, pvp;

    @BeforeBatch(batch = BATCH)
    public static void begins(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
        if (listening) return;
        listening = true;
        MinecraftForge.EVENT_BUS.addListener((PlayLevelSoundEvent.AtPosition e) -> {
            if (e.getSound() != null && !e.getLevel().isClientSide()) HEARD.computeIfAbsent(BlockPos.containing(e.getPosition()), k -> new ArrayList<>()).add(e.getSound().value());
        });
    }

    @AfterBatch(batch = BATCH)
    public static void ends(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    private static int heard(TurretHubBlockEntity hub, RegistryObject<SoundEvent> sound) {
        return (int) HEARD.getOrDefault(hub.getBlockPos(), List.of()).stream().filter(s -> s == sound.get()).count();
    }

    private static ServerPlayer near(GameTestHelper h) {
        return TurretAiGameTests.raider(h, STAND.x, STAND.y, STAND.z);
    }

    private static TurretHubShow.Mark mark(TurretHubBlockEntity hub, ServerPlayer p, TurretBaseBlockEntity t) {
        return hub.shown(p).marks().stream().filter(m -> m.base().equals(t.getBlockPos())).findFirst().orElseThrow();
    }

    private static void end(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) Gunners.letGo(p);
        TurretAiGameTests.gone(players);
        clear(h);
        TestPlayers.removeMobs(h);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void only_those_who_may_use_a_hub_are_told_of_its_turrets(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = near(h), raider = near(h), away = near(h);
            Base x = Base.of(h, p);
            for (TurretBaseBlockEntity t : List.of(x.a(), x.b())) t.energy().set(0); // nobody is shot here
            away.setPos(h.absoluteVec(STAND).add(0, TurretHubBlockEntity.SEEN + 3, 0));
            x.ready(h).thenIdle(12).thenExecute(() -> {
                h.assertTrue(x.hub().shown(p).marks() != null && x.hub().shown(p).marks().size() == 3, "its owner is told of all three: " + x.hub().shown(p));
                h.assertTrue(x.hub().shown(raider) != null && x.hub().shown(raider).marks() == null, "a stranger beside them of none: " + x.hub().shown(raider));
                h.assertTrue(x.hub().shown(away) == null, "one too far off is told nothing");
                TestPlayers.setMode(raider, GameType.CREATIVE);
            }).thenIdle(12).thenExecute(() -> {
                h.assertTrue(x.hub().shown(raider).marks() != null, "one who may use it is told");
                TestPlayers.setMode(raider, GameType.SURVIVAL);
            }).thenIdle(12).thenExecute(() -> {
                h.assertTrue(x.hub().shown(raider).marks() == null, "and no more when they may not");
                CompoundTag tag = x.hub().getUpdateTag();
                h.assertTrue(tag.getAllKeys().equals(java.util.Set.of("Quiet")) && x.hub().getUpdatePacket().getTag() != null && x.hub().getUpdatePacket().getTag().getAllKeys().equals(tag.getAllKeys()),
                        "what comes with the ground names neither its owner nor its turrets: " + tag);
                p.setPos(h.absoluteVec(STAND).add(0, TurretHubBlockEntity.SEEN + 3, 0));
            }).thenIdle(4).thenExecute(() -> {
                h.assertTrue(x.hub().shown(p) == null && x.hub().shown(raider) != null, "who walks away is told no more");
                end(h, p, raider, away);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void the_pictures_tell_of_each_turret_as_it_is(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = near(h), raider = near(h);
            Base x = Base.of(h, p);
            Husk[] foe = new Husk[1];
            x.ready(h).thenExecute(() -> {
                x.hub().hold(p, x.a().getBlockPos(), true);
                x.hub().hold(p, x.b().getBlockPos(), true);
                x.bare().energy().set(x.bare().energy().getMaxEnergyStored() / 4);
                TurretHealthGameTests.wreck(h, x.b(), raider);
                TestPlayers.setMode(raider, GameType.CREATIVE); // and is shot at by none
            }).thenIdle(12).thenExecute(() -> {
                TurretHubShow.Mark bare = mark(x.hub(), p, x.bare()), b = mark(x.hub(), p, x.b()), a = mark(x.hub(), p, x.a());
                h.assertTrue(bare.health() == 100 && Math.abs(bare.supply() - 25) <= 1 && !bare.rounds() && !bare.out() && bare.foe() == null, "whole, a quarter charged and at peace: " + bare);
                Vec3 way = TurretAim.way(x.bare().mount(), x.bare().gun().pose());
                double yaw = bare.turn() / 256.0 * 2 * Math.PI;
                h.assertTrue(Math.abs(-Math.sin(yaw) - way.x) < 0.05 && Math.abs(Math.cos(yaw) - way.z) < 0.05, "it points where it points: " + bare + " " + way);
                h.assertTrue(b.health() == 0 && !b.out(), "a wreck has nothing left: " + b);
                h.assertTrue(a.foe() == null, "one that holds its fire shoots at nobody");
                x.hub().hold(p, x.a().getBlockPos(), false);
                foe[0] = TurretAiGameTests.mob(h, EntityType.HUSK, 15, 3.5, 100000);
            }).thenWaitUntil(() -> h.assertTrue(mark(x.hub(), p, x.a()).foe() != null, "it is seen to shoot")).thenExecute(() -> {
                h.assertTrue(mark(x.hub(), p, x.a()).foe().closerThan(foe[0].blockPosition(), 2.5), "at the husk where it stands: " + mark(x.hub(), p, x.a()));
                h.setBlock(new BlockPos(14, 2, ROW), Blocks.AIR);
            }).thenIdle(35).thenExecute(() -> {
                TurretHubShow.Mark bare = mark(x.hub(), p, x.bare());
                h.assertTrue(bare.out() && bare.health() == 0 && bare.supply() == 0 && bare.foe() == null, "of one it does not reach it knows only the place: " + bare);
                end(h, p, raider);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void whoever_fires_from_it_is_seen_at_its_levers_by_all(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = near(h), raider = near(h);
            Base x = Base.of(h, p);
            for (TurretBaseBlockEntity t : List.of(x.a(), x.b())) x.hub().hold(p, t.getBlockPos(), true);
            int[] shots = new int[1];
            x.ready(h).thenIdle(4).thenExecute(() -> {
                for (TurretBaseBlockEntity t : List.of(x.a(), x.b())) x.hub().hold(p, t.getBlockPos(), true);
                h.assertTrue(x.hub().shown(raider).gunner() == -1, "nobody yet");
                x.hub().fit(one(volley()));
                x.hub().mark(p, x.a().getBlockPos(), true);
                h.assertTrue(x.bare().gun().hub() == null && x.hub().take(p, x.bare().getBlockPos()) == null, "they take it");
                shots[0] = x.hub().shown(p).shots();
            }).thenIdle(4).thenExecute(() -> {
                for (ServerPlayer who : List.of(p, raider)) h.assertTrue(x.hub().shown(who).gunner() == p.getId() && !x.hub().shown(who).volley() && x.hub().shown(who).shots() == shots[0], "seen by all, still: " + x.hub().shown(who));
                h.assertTrue(x.hub().shown(raider).marks() == null, "and the stranger still sees no turrets");
                Gunners.trigger(p, true);
            }).thenIdle(30).thenExecute(() -> {
                Gunners.trigger(p, false);
                new GunnerOrderPacket(GunnerOrderPacket.VOLLEY).apply(p);
            }).thenIdle(4).thenExecute(() -> {
                h.assertTrue(x.hub().shown(raider).shots() > shots[0] && x.hub().shown(raider).volley(), "its shots and the volley too: " + x.hub().shown(raider));
                Gunners.letGo(p);
            }).thenIdle(4).thenExecute(() -> {
                h.assertTrue(x.hub().shown(raider).gunner() == -1 && !x.hub().shown(raider).volley(), "and that they let go");
                end(h, p, raider);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void its_hum_is_turned_off_at_its_screen_by_its_side_alone(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = near(h), raider = near(h);
            Base x = Base.of(h, p);
            BlockPos at = x.hub().getBlockPos();
            x.ready(h).thenExecute(() -> {
                h.assertTrue(!x.hub().quiet(), "it hums as it is placed");
                TurretHubActionPacket.hum(at, false).apply(p);
                h.assertTrue(!x.hub().quiet(), "nothing without its screen open");
                x.hub().hum(raider, false);
                h.assertTrue(!x.hub().quiet(), "nor for a stranger");
                var menu = TurretHubOrderGameTests.open(h, p, x.hub());
                menu.broadcastChanges();
                for (int i = 0; i < 2; i++) TurretHubActionPacket.hum(at, false).apply(p);
                h.assertTrue(x.hub().quiet() && x.hub().getUpdateTag().getBoolean("Quiet"), "off, for everyone, and a click made twice changes nothing");
                menu.broadcastChanges();
                h.assertTrue(menu.view().quiet(), "its screen says so at once");
                TurretHubBlockEntity loaded = new TurretHubBlockEntity(at, x.hub().getBlockState());
                loaded.load(x.hub().saveWithoutMetadata());
                h.assertTrue(loaded.quiet(), "it stays off when the ground is loaded again");
                TurretHubActionPacket.hum(at, true).apply(p);
                h.assertTrue(!x.hub().quiet() && !x.hub().getUpdateTag().getBoolean("Quiet"), "and on again");
                end(h, p, raider);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public static void it_is_heard_at_what_it_does(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = near(h);
            HEARD.remove(h.absolutePos(HUB));
            Base x = Base.of(h, p);
            TurretHubBlockEntity hub = x.hub();
            x.ready(h).thenIdle(45).thenExecute(() -> {
                h.assertTrue(heard(hub, ModSounds.HUB_ON) == 1 && heard(hub, ModSounds.HUB_OFF) == 0, "once as it wakes, and no more while it works");
                hub.hold(p, x.a().getBlockPos(), true);
                h.assertTrue(heard(hub, ModSounds.HUB_ORDER) == 1, "an order clicks");
                hub.hold(p, x.b().getBlockPos(), true);
                h.assertTrue(heard(hub, ModSounds.HUB_ORDER) == 1, "several at once are heard as one");
                hub.fit(one(volley()));
                h.assertTrue(heard(hub, ModSounds.HUB_FIT) == 1, "an upgrade clicks in");
                hub.upgrade(p, TurretHubBlockEntity.VOLLEY, false);
                hub.upgrade(p, TurretHubBlockEntity.VOLLEY, false);
                h.assertTrue(heard(hub, ModSounds.HUB_FIT) == 2, "and out, once");
                hub.upgrade(p, TurretHubBlockEntity.VOLLEY, true);
            }).thenIdle(2).thenExecute(() -> {
                hub.hold(p, x.a().getBlockPos(), true);
                h.assertTrue(heard(hub, ModSounds.HUB_ORDER) == 1, "one that changes nothing is not heard");
                hub.rename(p, x.a().getBlockPos(), "GATE");
                h.assertTrue(heard(hub, ModSounds.HUB_ORDER) == 2, "a name is");
                h.assertTrue(hub.take(p, x.bare().getBlockPos()) == null && heard(hub, ModSounds.HUB_TAKE) == 1 && heard(hub, ModSounds.HUB_NEXT) == 0, "its controls are taken");
                new GunnerOrderPacket(GunnerOrderPacket.NEXT).apply(p);
                h.assertTrue(heard(hub, ModSounds.HUB_NEXT) == 1 && heard(hub, ModSounds.HUB_TAKE) == 1, "the next turret");
                for (int i = 0; i < 2; i++) new GunnerOrderPacket(GunnerOrderPacket.VOLLEY).apply(p);
                h.assertTrue(heard(hub, ModSounds.HUB_VOLLEY) == 1, "a volley begins once");
                Gunners.letGo(p);
                EmpStops.stop(h.getLevel(), hub.getBlockPos(), 30);
                h.assertTrue(heard(hub, ModSounds.HUB_OFF) == 1, "an EMP puts it out");
            }).thenIdle(60).thenExecute(() -> {
                h.assertTrue(heard(hub, ModSounds.HUB_ON) == 2, "and it wakes again");
                hub.energy().set(0);
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(heard(hub, ModSounds.HUB_OFF) == 2, "as it does without power");
                end(h, p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void the_word_of_a_hub_reads_as_it_was_written(GameTestHelper h) {
        BlockPos at = new BlockPos(-5, 70, 12);
        for (TurretHubShow show : List.of(TurretHubShow.NOTHING, new TurretHubShow(41, 255, true, List.of()), new TurretHubShow(0, 3, false,
                List.of(new TurretHubShow.Mark(at, 200, 100, 7, true, false, at.above(9)), new TurretHubShow.Mark(at.below(), 0, 0, 0, false, true, null))))) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            TurretHubShowPacket packet = new TurretHubShowPacket(at, show);
            packet.encode(buf);
            h.assertTrue(TurretHubShowPacket.decode(buf).equals(packet) && buf.readableBytes() == 0, "as written: " + show);
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        TurretHubActionPacket hum = TurretHubActionPacket.hum(at, true);
        hum.encode(buf);
        h.assertTrue(TurretHubActionPacket.decode(buf).equals(hum), "and the key for its hum");
        h.succeed();
    }
}
