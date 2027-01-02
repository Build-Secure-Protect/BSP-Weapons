package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.SiegeMotion;
import com.mrgregles.bsp_weapons.turret.SiegeMotion.Moment;
import com.mrgregles.bsp_weapons.turret.SiegeMotion.Sound;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretCalculator;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.weapon.SiegeShellEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** WP-21e, how a Siege turret moves and what is heard of it (D919 to D922). */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SiegeMotionGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "siege_motion";
    private static final String D = "dreadnought_chassis", A = "artillery_chassis", T = "beam_chassis", SHELLS = "siege_barrel", BEAM = "beam_barrel";
    private static final String[][] BUILDS = {{D, SHELLS}, {D, SHELLS, SHELLS, SHELLS, "auto_loader", "heavy_siege_armour", "siege_barrel_shield"}, {D, SHELLS, SHELLS, "light_siege_armour", "siege_drive", "rangefinder"},
            {A, SHELLS}, {A, SHELLS, "auto_loader"}, {A, SHELLS, SHELLS, SHELLS, "auto_loader", "rangefinder"}, {D, BEAM, BEAM, "coolant_jacket"}, {T, BEAM, BEAM, BEAM, "coolant_jacket", "cutting_lens_2"}};

    private static TurretSpec spec(String... parts) {
        return TurretItem.specOf(SiegeShellGameTests.turret(parts));
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_shot_throws_the_barrels_straight_back_and_all_is_home_before_the_next(GameTestHelper h) {
        h.assertTrue(SiegeMotion.blow(0) == 0 && SiegeMotion.blow(0.08) == 1 && SiegeMotion.blow(SiegeMotion.HOME) == 0 && SiegeMotion.rocks(5) == 0, "still before a shot, all the way back in less than a tenth of a second, and home again");
        for (double s = 0; s < 3; s += 0.01) {
            h.assertTrue(SiegeMotion.rocks(s) >= 0 && SiegeMotion.rocks(s) < 1.25, "the house never tips forward, nor much further than the shot drove it, at " + s + ": " + SiegeMotion.rocks(s));
            h.assertTrue(s < 0.09 || SiegeMotion.blow(s + 0.01) <= SiegeMotion.blow(s), "and the barrels only come home, at " + s);
        }
        for (String[] build : BUILDS) {
            TurretSpec spec = spec(build);
            Matrix4f at = TurretLook.frame(spec, TurretLook.Group.GUNS, 0.7, 0.5, 0, 0), back = TurretLook.frame(spec, TurretLook.Group.GUNS, 0.7, 0.5, 0, 1);
            Vector3f way = at.transformDirection(new Vector3f(0, 0, 1)), moved = back.getTranslation(new Vector3f()).sub(at.getTranslation(new Vector3f()));
            h.assertTrue(moved.length() > 4 && moved.normalize().dot(way) < -0.9999, "straight back along the barrels: " + moved.dot(way));
            if (!TurretLook.lobs(spec)) continue;
            double reload = 1 / TurretCalculator.compute(spec).get(Stat.FIRE_RATE);
            h.assertTrue(reload > SiegeMotion.HOME, String.join(", ", build) + ": home before the next shot, " + reload);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void each_shot_turns_the_wheel_on_by_one_chamber_in_time_for_the_next(GameTestHelper h) {
        for (String[] build : BUILDS) {
            TurretSpec spec = spec(build);
            if (!TurretLook.lobs(spec)) continue;
            double reload = 1 / TurretCalculator.compute(spec).get(Stat.FIRE_RATE);
            double[] at = SiegeMotion.loads(reload);
            h.assertTrue(at[0] > 0.9 && at[0] < at[1] && at[1] < reload, String.join(", ", build) + ": it loads between the shots, " + at[0] + " to " + at[1] + " of " + reload);
            h.assertTrue(SiegeMotion.turned(at[0], reload) == 0 && Math.abs(SiegeMotion.turned(at[1], reload) - 1) < 1e-6, "from one chamber to the next");
            double was = 0;
            for (double s = at[0]; s < at[1]; s += 0.01) {
                h.assertTrue(SiegeMotion.turned(s, reload) >= was, "it only turns on, at " + s);
                was = SiegeMotion.turned(s, reload);
            }
            for (double s = at[1]; s < reload; s += 0.01) h.assertTrue(SiegeMotion.turned(s, reload) > 0.9 && SiegeMotion.turned(s, reload) <= 1, "it springs back a little from its stop, never past it, at " + s);
            h.assertTrue(Math.abs(SiegeMotion.turned(reload, reload) - 1) < 0.03, "and lies still by the next shot: " + SiegeMotion.turned(reload, reload));
        }
        h.assertTrue(Math.abs(SiegeMotion.chamber(spec(A, SHELLS)) - Math.PI / 3) < 1e-9 && Math.abs(SiegeMotion.chamber(spec(T, BEAM)) - Math.PI * 2 / 3) < 1e-9, "six chambers, and the Trident's three");
        h.succeed();
    }

    private static JsonObject shapes() {
        return JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(BspWeapons.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/turret_shapes.json")))).getAsJsonObject();
    }

    /** How far back its house and wheel reach, and how low, moved by {@code house}. */
    private static double[] reach(JsonObject all, TurretSpec spec, Matrix4f house) {
        double scale = all.get("scale").getAsDouble();
        double[] far = {0, 99};
        for (TurretLook.Group g : List.of(TurretLook.Group.YAW, TurretLook.Group.DRUM)) TurretLook.pieces(spec, g, 0, 0, false, (shape, at) -> {
            JsonArray q = all.getAsJsonObject("shapes").getAsJsonArray(shape.toString());
            Matrix4f m = new Matrix4f(house).mul(TurretLook.frame(spec, g, 0, 0, 0, 0)).mul(at);
            for (int i = 0; i < q.size(); i += 13) for (int k = 1; k < 13; k += 3) {
                Vector3f v = m.transformPosition(new Vector3f(q.get(i + k).getAsInt(), q.get(i + k + 1).getAsInt(), q.get(i + k + 2).getAsInt()).div((float) scale));
                far[0] = Math.min(far[0], v.z);
                far[1] = Math.min(far[1], v.y);
            }
        });
        return far;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_house_rocks_within_its_own_space_and_a_beam_keeps_its_line(GameTestHelper h) {
        JsonObject all = shapes();
        for (String[] build : BUILDS) {
            TurretSpec spec = spec(build);
            double[] rest = reach(all, spec, new Matrix4f());
            h.assertTrue(rest[0] < -10 && rest[0] >= -24.01, String.join(", ", build) + " reaches back to " + rest[0]);
            double most = 0;
            for (double s = 0; s < 1.5; s += 0.02) most = Math.max(most, SiegeMotion.rocks(s));
            double[] back = reach(all, spec, SiegeMotion.house(spec, 0, most, 0, 0)), burns = reach(all, spec, SiegeMotion.house(spec, 0, 0, 1, 0.3));
            h.assertTrue(back[0] >= -24.35 && burns[0] >= -24.35, String.join(", ", build) + " rocks no further back than its own space: " + back[0] + ", " + burns[0]);
            h.assertTrue(back[1] >= rest[1] - 0.3, "and not down into its foot: " + back[1] + " from " + rest[1]);
            Vector3f nose = SiegeMotion.house(spec, 0, 1, 0, 0).transformPosition(new Vector3f(0, 10, 20));
            h.assertTrue(nose.y > 10.4, "its front lifts: " + nose.y);
            for (double turn : new double[]{0, 1, 2.5}) {
                Vector3f way = TurretLook.yaw(turn).transformDirection(new Vector3f(0, 0, 1)), on = SiegeMotion.house(spec, turn, 0, 1, 0.3).transformDirection(new Vector3f(way));
                h.assertTrue(on.dot(way) > 0.999999, "a beam's house slides and does not tip, so the barrels go on pointing where it burns: " + on.dot(way));
                Vector3f tipped = SiegeMotion.house(spec, turn, 1, 0, 0).transformDirection(new Vector3f(way));
                h.assertTrue(tipped.y > 0.01 && tipped.y < 0.03, "a shot tips it back whichever way it has turned: " + tipped.y);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void it_is_heard_to_unfold_and_to_fold_up_each_moment_once(GameTestHelper h) {
        List<Moment> out = new ArrayList<>(), in = new ArrayList<>();
        for (int i = 0; i < 200; i++) out.addAll(SiegeMotion.passed(i / 200.0, (i + 1) / 200.0));
        for (int i = 60; i > 0; i--) in.addAll(SiegeMotion.passed(i / 60.0, (i - 1) / 60.0));
        h.assertTrue(out.equals(SiegeMotion.MOMENTS), "unfolding passes each moment once, in order: " + out.size());
        Collections.reverse(in);
        h.assertTrue(in.equals(SiegeMotion.MOMENTS), "folding up passes them the other way round: " + in.size());
        h.assertTrue(SiegeMotion.MOMENTS.get(0).at() <= 0.05 && SiegeMotion.MOMENTS.get(0).out() != Sound.NONE, "it is heard from the start, so that there is time to come out to it");
        h.assertTrue(out.get(out.size() - 1).out() == Sound.LOCK && in.get(0).in() == Sound.LOCK, "and it locks at either end");
        h.succeed();
    }

    private static void told(SiegeTurretBlockEntity be, double out, int going) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("Out", out);
        tag.putByte("Going", (byte) going);
        be.load(tag);
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_client_hears_one_it_sees_unfold_and_not_one_it_comes_upon(GameTestHelper h) {
        SiegeTurretBlockEntity.Steps was = SiegeTurretBlockEntity.STEPS;
        List<Moment> heard = new ArrayList<>();
        try {
            SiegeTurretBlockEntity.STEPS = (base, from, to) -> heard.addAll(SiegeMotion.passed(from, to));
            SiegeTurretBlockEntity be = new SiegeTurretBlockEntity(BlockPos.ZERO, ModBlocks.SIEGE_TURRET.get().defaultBlockState());
            told(be, 0, 1);
            for (int i = 0; i < 220; i++) be.clientTick();
            h.assertTrue(heard.equals(SiegeMotion.MOMENTS), "it hears all of it: " + heard.size());
            for (int i = 0; i < 20; i++) be.clientTick();
            h.assertTrue(heard.size() == SiegeMotion.MOMENTS.size(), "once it stands it is silent");
            heard.clear();
            SiegeTurretBlockEntity stands = new SiegeTurretBlockEntity(BlockPos.ZERO, ModBlocks.SIEGE_TURRET.get().defaultBlockState());
            told(stands, 1, 0);
            stands.clientTick();
            stands.clientTick();
            h.assertTrue(heard.isEmpty(), "one it comes upon tells nothing of what is past");
        } finally {
            SiegeTurretBlockEntity.STEPS = was;
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void each_sound_is_heard_as_far_as_settled(GameTestHelper h) {
        Map<RegistryObject<SoundEvent>, Integer> far = Map.ofEntries(Map.entry(ModSounds.SIEGE_FIRE, 128), Map.entry(ModSounds.SIEGE_FIRE_FAR, 128), Map.entry(ModSounds.SIEGE_LAND, 96), Map.entry(ModSounds.SIEGE_WHISTLE, 32),
                Map.entry(ModSounds.SIEGE_LOAD, 16), Map.entry(ModSounds.SIEGE_BEAM_LIGHT, 48), Map.entry(ModSounds.SIEGE_BEAM, 48), Map.entry(ModSounds.SIEGE_BEAM_OUT, 48), Map.entry(ModSounds.SIEGE_OVERHEAT, 48),
                Map.entry(ModSounds.SIEGE_GROAN, 32), Map.entry(ModSounds.SIEGE_STAMP, 32), Map.entry(ModSounds.SIEGE_LOCK, 32));
        JsonObject made = JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(BspWeapons.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/sounds.json")))).getAsJsonObject();
        far.forEach((sound, blocks) -> {
            h.assertTrue(sound.get().getRange(1) == blocks, sound.getId() + " is heard within " + blocks + ": " + sound.get().getRange(1));
            JsonObject first = made.getAsJsonObject(sound.getId().getPath()).getAsJsonArray("sounds").get(0).getAsJsonObject();
            h.assertTrue(blocks == 16 || first.get("attenuation_distance").getAsInt() == blocks, "and the game quietens it over as many");
            h.assertTrue(made.getAsJsonObject(sound.getId().getPath()).has("subtitle"), "and it has a subtitle");
        });
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "siege_motion_land", timeoutTicks = 100)
    public void a_shell_lands_with_a_sound_of_its_own(GameTestHelper h) {
        Vec3 at = h.absoluteVec(new Vec3(8.5, 6.5, 6.5));
        MachineSoundGameTests.heardNear(at, ModSounds.SIEGE_LAND, 1); // the ear is there from here on
        SiegeShellEntity shell = new SiegeShellEntity(h.getLevel(), 1, 0, 2);
        shell.moveTo(at.x, at.y, at.z);
        h.getLevel().addFreshEntity(shell);
        shell.burst(at);
        h.assertTrue(MachineSoundGameTests.heardNear(at, ModSounds.SIEGE_LAND, 0.1) == 1 && MachineSoundGameTests.heardNear(at, ModSounds.BLAST_BOOM, 0.1) == 0, "its own, once, and not a rocket's");
        h.succeed();
    }

    /** One that works by itself at a mob; the server sounds neither its shots nor its beam, nor that it unfolds. */
    private static void quiet(GameTestHelper h, boolean beam) {
        TurretAiGameTests.run(h, () -> {
            BlockPos at = new BlockPos(2, 2, 6);
            ServerPlayer p = TurretAiGameTests.player(h, 2.5, 2, 9);
            SiegeShellGameTests.look(p, new Vec3(1, 0, 0));
            int[] told = {0};
            var was = TurretPosePacket.SENT;
            BlockPos main = h.absolutePos(at);
            MachineSoundGameTests.heardNear(Vec3.atCenterOf(main), ModSounds.SIEGE_FIRE, 4); // the ear is there from here on
            SiegeTurretBlockEntity be = SiegeMindGameTests.stands(h, p, at, beam ? new String[]{T, BEAM} : new String[]{D, SHELLS});
            TurretPosePacket.SENT = t -> {
                if (t.pos().equals(main) && (beam ? t.burning() : t.fired())) told[0]++;
            };
            var ai = TurretAiGameTests.ai(h, at.below(), p);
            ai.orders().mode(TurretOrders.MOBS);
            ai.orders().shootAllHostile();
            TurretAiGameTests.mob(h, EntityType.ZOMBIE, 19.2, 6.5, 5000);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(told[0] >= 1, "it fires, and every client is told: " + be.mind().target())).thenExecute(() -> {
                TurretPosePacket.SENT = was;
                for (var s : List.of(ModSounds.SIEGE_FIRE, ModSounds.SIEGE_FIRE_FAR, ModSounds.SIEGE_BEAM, ModSounds.SIEGE_BEAM_LIGHT, ModSounds.SIEGE_GROAN, ModSounds.SIEGE_LOCK, ModSounds.TURRET_BORE, ModSounds.TURRET_LASER))
                    h.assertTrue(MachineSoundGameTests.heardNear(Vec3.atCenterOf(main), s, 4) == 0, "the server sounds none of it itself: " + s.getId());
                SiegeMindGameTests.end(h, p);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "siege_motion_shot", timeoutTicks = 500)
    public void its_shots_are_left_to_each_client_to_sound(GameTestHelper h) {
        quiet(h, false);
    }

    @GameTest(template = EMPTY, batch = "siege_motion_beam", timeoutTicks = 500)
    public void its_beam_is_left_to_each_client_to_sound(GameTestHelper h) {
        quiet(h, true);
    }
}
