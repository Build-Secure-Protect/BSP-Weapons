package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaLook;
import com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The Plasma Grenade's look and sounds (D678, D684 to D686), as far as a headless game can tell: the figures the client draws from,
 * the models it draws, where a client is told the pool lies and how old it is, and the sounds the server plays. How any of it
 * looks and sounds runs in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaLookGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static JsonArray elements(String piece) {
        var in = PlasmaLookGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/plasma_grenade_" + piece + ".json");
        if (in == null) return new JsonArray();
        try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("elements");
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** A piece's bounds in its model's block of space: the least x, y and z, then the most. */
    private static double[] bounds(String piece) {
        double[] out = {9, 9, 9, -9, -9, -9};
        for (var e : elements(piece)) {
            JsonObject o = e.getAsJsonObject();
            for (int i = 0; i < 3; i++) {
                out[i] = Math.min(out[i], o.getAsJsonArray("from").get(i).getAsDouble() / 16);
                out[i + 3] = Math.max(out[i + 3], o.getAsJsonArray("to").get(i).getAsDouble() / 16);
            }
        }
        return out;
    }

    private static int lit(String piece) {
        int n = 0;
        for (var e : elements(piece)) if (e.getAsJsonObject().has("forge_data")) n++;
        return n;
    }

    @GameTest(template = EMPTY, batch = "plasma_look")
    public void the_flask_blinks_whitens_and_turns_faster_over_the_fuse(GameTestHelper h) {
        h.assertTrue(PlasmaLook.thrown(0.1, true) == PlasmaLook.Look.LIT && PlasmaLook.thrown(0.4, true) == PlasmaLook.Look.DARK, "it blinks as the Arc Grenade does");
        boolean lit = false, white = false;
        for (int t = 0; t < 60; t++) {
            double s = t / 20.0;
            PlasmaLook.Look look = PlasmaLook.thrown(s, true);
            h.assertTrue((look == PlasmaLook.Look.DARK) != PlasmaGrenadeEntity.blinkOn(s) && look != PlasmaLook.Look.REST, "on and off with the fuse's blink at " + s);
            h.assertTrue(look != PlasmaLook.Look.WHITE || s > 2, "nearly white in the last second only (D686), at " + s);
            h.assertTrue(look != PlasmaLook.Look.LIT || s <= 2, "and always then, at " + s);
            lit |= look == PlasmaLook.Look.LIT;
            white |= look == PlasmaLook.Look.WHITE;
            h.assertTrue(PlasmaLook.thrown(s, false) == PlasmaLook.Look.DARK, "dark from further off than its warning carries (D456)");
        }
        h.assertTrue(lit && white, "it is seen lit and white");
        double carried = PlasmaLook.turned(5, false) - PlasmaLook.turned(4, false), first = PlasmaLook.turned(0.1, true) / 0.1, last = (PlasmaLook.turned(3, true) - PlasmaLook.turned(2.9, true)) / 0.1;
        h.assertTrue(Math.abs(carried - 1.2) < 1e-9 && first > 1.2 && last > 5 * first, "its plasma turns steadily while carried and faster and faster thrown: " + carried + ", " + first + ", " + last);
        h.assertTrue(PlasmaLook.lever(0) == 0 && PlasmaLook.lever(0.15) == 1.9 && PlasmaLook.lever(3) == 1.9, "its lever springs open and stays so");
        int[] lamps = IntStream.rangeClosed(0, 10).map(PlasmaLook::lamps).toArray();
        h.assertTrue(java.util.Arrays.equals(lamps, new int[]{0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5}) && PlasmaLook.lamps(99) == 5 && PlasmaLook.lamps(-3) == 0, "a lamp for every two Damage levels (D685)");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plasma_look")
    public void every_piece_of_the_flask_is_there_and_turns_about_its_own_middle(GameTestHelper h) {
        List<String> pieces = new ArrayList<>(List.of("frame", "lever", "glass", "glass_lit"));
        for (PlasmaLook.Look look : PlasmaLook.Look.values()) {
            pieces.add("core_" + look.id());
            pieces.add("stud_" + look.id());
            double[] b = bounds("core_" + look.id());
            h.assertTrue(Math.abs((b[0] + b[3]) / 2 - PlasmaLook.AXIS_X) < 1e-6 && Math.abs((b[2] + b[5]) / 2 - PlasmaLook.AXIS_Z) < 1e-6, "the plasma turns about the tube's axis, in " + look);
        }
        for (int i = 0; i < 6; i++) {
            pieces.add("lamps_" + i);
            h.assertTrue(lit("lamps_" + i) == 2 * i && elements("lamps_" + i).size() == 10, i + " lamps lit up the front and up the back, got " + lit("lamps_" + i));
        }
        for (String piece : pieces) h.assertTrue(elements(piece).size() > 0, "the model of the " + piece);
        double[] frame = bounds("frame"), lever = bounds("lever");
        h.assertTrue(PlasmaLook.HINGE_X >= lever[0] && PlasmaLook.HINGE_X <= frame[3] && PlasmaLook.HINGE_Y > lever[1] && PlasmaLook.HINGE_Y <= lever[4], "the lever's hinge is on the lever and over the cap");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plasma_look")
    public void the_dome_reaches_as_far_as_the_burst_and_the_pool_follows_it_down(GameTestHelper h) {
        h.assertTrue(PlasmaLook.swell(0) == 0 && PlasmaLook.swell(0.3) == 1 && PlasmaLook.swell(0.9) == 1, "the dome swells to the whole reach (D684)");
        h.assertTrue(PlasmaLook.fallen(0.35) == 0 && PlasmaLook.fallen(0.95) >= 1 - 1e-9 && PlasmaLook.BLOOM >= 0.95, "then falls flat before it is gone");
        double ends = PlasmaPoolEntity.LASTS / 20.0;
        for (int i = 0; i <= 100; i++) for (double away : new double[]{0, 0.5, 1}) {
            float roll = i / 100f;
            h.assertTrue(!PlasmaLook.patch(0.5, away, roll) && PlasmaLook.patch(1, away, roll), "every patch is there within a second of the burst, none before the dome falls");
            h.assertTrue(PlasmaLook.patch(ends - 1.61, away, roll) && !PlasmaLook.patch(ends + 0.01, away, roll), "and lies until the pool's last moments, never after");
        }
        h.assertTrue(PlasmaLook.patch(ends - 0.3, 0, 0.1f) && !PlasmaLook.patch(ends - 0.3, 1, 0.1f), "the edge dries before the middle");
        for (int i = 0; i < 2000; i++) {
            double y = PlasmaLook.height(PlasmaLook.wave(i * 0.37 - 300, i * 0.11, i * 0.05));
            h.assertTrue(y >= 0.05 && y <= 0.1 && y < PlasmaPoolEntity.DEPTH, "it is never drawn deeper than it burns: " + y);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plasma_look", timeoutTicks = 500)
    public void the_pool_is_drawn_where_it_burns_and_as_old_as_it_is(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            PlasmaGrenadeBurstGameTests.hardFloor(h);
            ServerPlayer p = PlasmaGrenadeBurstGameTests.player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            PlasmaPoolEntity pool = PlasmaGrenadeBurstGameTests.burst(h, p, new Vec3(12.5, 2, 12.5));
            h.startSequence().thenIdle(40).thenExecute(() -> {
                PlasmaPoolEntity seen = seen(h, pool);
                h.assertTrue(Math.abs(seen.seconds(0) - 2) < 0.11, "one who comes two seconds late sees it two seconds old, got " + seen.seconds(0));
                List<PlasmaPoolEntity.Patch> patches = seen.patches();
                h.assertTrue(pool.shouldRenderAtSqrDistance(90 * 90) && !pool.shouldRenderAtSqrDistance(100 * 100), "it is drawn to 96 blocks off, as far as clients are told of it");
                h.assertTrue(patches.size() > 750 && patches.size() < 860, "sixteen patches a block over a round pool of four blocks, got " + patches.size());
                int[] on = new int[seen.spots().size()];
                for (int i = 0; i < patches.size(); i++) {
                    var q = patches.get(i);
                    BlockPos space = seen.spots().get(q.spot()).space();
                    h.assertTrue(q.x() > space.getX() && q.x() < space.getX() + 1 && q.z() > space.getZ() && q.z() < space.getZ() + 1, "each on its own block");
                    h.assertTrue(Math.hypot(q.x() - pool.getX(), q.z() - pool.getZ()) <= pool.radius() && q.away() <= 1, "none past the pool's edge");
                    for (int side = 0; side < 4; side++) {
                        int n = q.beside()[side];
                        if (n < 0) continue;
                        var o = patches.get(n);
                        h.assertTrue(o.beside()[(side + 2) % 4] == i && Math.abs(Math.hypot(o.x() - q.x(), o.z() - q.z()) - 0.25) < 1e-6, "patches beside each other know it of each other");
                    }
                    if (q.away() < 0.9) for (int n : q.beside()) h.assertTrue(n >= 0, "a patch inside the pool has one on every side");
                    on[q.spot()]++;
                }
                h.assertTrue(IntStream.of(on).filter(n -> n == 16).count() > 30, "the inner blocks are covered whole");
                // where it lies no longer it is not drawn, and on ground that things sink into it is not drawn inside the block
                BlockPos covered = new BlockPos(12, 2, 14), sinking = new BlockPos(14, 1, 12), snow = new BlockPos(11, 2, 11);
                h.setBlock(covered, Blocks.STONE);
                h.setBlock(snow, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1));
                seen = seen(h, pool);
                double floor = h.absolutePos(new BlockPos(0, 2, 0)).getY();
                h.assertTrue(Double.isNaN(at(h, seen, covered)) && at(h, seen, new BlockPos(12, 2, 11)) == floor, "a block set on it puts it out there and nowhere else");
                h.assertTrue(at(h, seen, snow) == floor + 0.125, "on a layer of snow it is drawn on the snow, got " + (at(h, seen, snow) - floor));
                h.setBlock(sinking, Blocks.SOUL_SAND);
                var spot = new PlasmaPoolEntity.Spot(h.absolutePos(sinking.above()), PlasmaPoolEntity.floorIn(h.getLevel(), h.absolutePos(sinking.above())));
                h.assertTrue(spot.floor() == floor - 0.125 && PlasmaPoolEntity.seenFloor(h.getLevel(), spot) == floor, "on soul sand it lies where feet are and is drawn on top");
                h.setBlock(sinking.above(), Blocks.GRASS);
                h.assertTrue(PlasmaPoolEntity.seenFloor(h.getLevel(), spot) == floor, "grass standing in it does not lift it");
                PlasmaGrenadeBurstGameTests.tidy(h, p);
            }).thenSucceed();
        });
    }

    /** The pool as a client is told of it at this moment. */
    private static PlasmaPoolEntity seen(GameTestHelper h, PlasmaPoolEntity pool) {
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        pool.writeSpawnData(buf);
        PlasmaPoolEntity seen = new PlasmaPoolEntity(ModEntities.PLASMA_POOL.get(), h.getLevel());
        seen.setPos(pool.position()); // the packet's place is set before the rest is read
        seen.readSpawnData(buf);
        return seen;
    }

    private static double at(GameTestHelper h, PlasmaPoolEntity seen, BlockPos space) {
        for (int i = 0; i < seen.spots().size(); i++) if (seen.spots().get(i).space().equals(h.absolutePos(space))) return seen.seenAt(i);
        throw new IllegalStateException("no plasma was ever at " + space);
    }

    @GameTest(template = EMPTY, batch = "plasma_look", timeoutTicks = 500)
    public void the_burst_thumps_once_and_one_that_was_stopped_is_neither_heard_nor_shown(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            h.assertTrue(ModSounds.PLASMA_BURST.get().getRange(1) == 64 && ModSounds.PLASMA_WHINE.get().getRange(1) == 16 && ModSounds.PLASMA_CRACKLE.get().getRange(1) == 16, "the thump is heard to 64 blocks, the whine and the crackle within sixteen");
            PlasmaGrenadeBurstGameTests.hardFloor(h);
            ServerPlayer p = PlasmaGrenadeBurstGameTests.player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            Vec3 at = new Vec3(12.5, 2, 12.5), abs = h.absoluteVec(at);
            BlockPos off = BlockPos.containing(abs);
            List<Byte> sent = new ArrayList<>(); // what a client near is told of each grenade's end
            new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(), p.connection.connection, p) {
                @Override
                public void send(net.minecraft.network.protocol.Packet<?> packet) {
                    if (packet instanceof net.minecraft.network.protocol.game.ClientboundEntityEventPacket e && e.getEntity(p.level()) instanceof PlasmaGrenadeEntity) sent.add(e.getEventId());
                }
            };
            long before = MachineSoundGameTests.heardNear(abs, ModSounds.PLASMA_BURST, 1);
            PlasmaGrenadeBurstGameTests.STOP_AT.add(off);
            PlasmaGrenadeEntity stopped = PlasmaGrenadeBurstGameTests.lay(h, p, at, 0);
            stopped.burst();
            PlasmaGrenadeBurstGameTests.STOP_AT.remove(off);
            h.assertTrue(stopped.blast().stopped() && sent.equals(List.of((byte) 4)) && MachineSoundGameTests.heardNear(abs, ModSounds.PLASMA_BURST, 1) == before, "a stopped burst is silent and shows no dome");
            long boom = MachineSoundGameTests.heardNear(abs, ModSounds.BLAST_BOOM, 1);
            PlasmaGrenadeEntity g = PlasmaGrenadeBurstGameTests.lay(h, p, at, 0);
            g.burst();
            h.assertTrue(sent.equals(List.of((byte) 4, (byte) 3)) && MachineSoundGameTests.heardNear(abs, ModSounds.PLASMA_BURST, 1) == before + 1 && MachineSoundGameTests.heardNear(abs, ModSounds.BLAST_BOOM, 1) == boom, "one that goes off shows its dome and thumps once, and not as the Siege Launcher's: " + sent);
            h.assertTrue(!g.beeps() && new com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity(h.getLevel(), p).beeps(), "it whines where the Arc Grenade beeps");
            PlasmaGrenadeBurstGameTests.tidy(h, p);
            h.succeed();
        });
    }
}
