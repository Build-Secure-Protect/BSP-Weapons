package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.HiddenBaseMenu;
import com.mrgregles.bsp_weapons.turret.HiddenMotion;
import com.mrgregles.bsp_weapons.turret.HiddenMotion.Moment;
import com.mrgregles.bsp_weapons.turret.HiddenMotion.Sound;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

/**
 * How a hidden base moves and sounds (WP-20, 20d; D877 to D879): the way its doors and lift go, the moments heard and felt on it, which of
 * them a client tells its sounds of, and that a shut base makes no sound others hear. How it looks and sounds runs in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class HiddenMotionGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "hidden_motion";
    private static final BlockPos AT = new BlockPos(4, 2, 4);

    private static boolean is(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_doors_drop_then_drag_then_the_lift_climbs_in_three_pulls(GameTestHelper h) {
        h.assertTrue(is(HiddenMotion.drop(0), 0) && is(HiddenMotion.slide(0), 0) && is(HiddenMotion.lift(0), 0), "shut, nothing has moved");
        h.assertTrue(is(HiddenMotion.drop(1), 1) && is(HiddenMotion.slide(1), 1) && is(HiddenMotion.lift(1), 1), "up, all has moved");
        double slid = 0, up = 0, step = 0;
        int rests = 0;
        boolean resting = false;
        for (int i = 0; i <= 1000; i++) {
            double q = i / 1000.0, s = HiddenMotion.slide(q), l = HiddenMotion.lift(q), d = HiddenMotion.drop(q);
            h.assertTrue(s >= slid && l >= up, "neither the doors nor the lift goes back at " + q);
            h.assertTrue(q < 0.06 || d > 0.85 && d <= 1, "once down they bounce a little and no more, at " + q);
            h.assertTrue(s == 0 || d > 0.85, "the doors slide only once they have dropped, at " + q);
            h.assertTrue(l < 0.05 || s >= 1, "the lift comes up only once the doors are out of its way, at " + q);
            step = Math.max(step, Math.max(s - slid, l - up));
            boolean rest = l > 0 && l < 1 && l - up < 1e-9;
            if (rest && !resting) rests++;
            resting = rest;
            slid = s;
            up = l;
        }
        h.assertTrue(rests == HiddenMotion.PULLS - 1, "the lift rests between its three pulls: " + rests);
        h.assertTrue(step < 0.006, "nothing jumps: " + step);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void every_moment_comes_once_each_way_however_quick_the_base(GameTestHelper h) {
        for (int fitted = 0; fitted <= 4; fitted++) {
            int ticks = HiddenBaseBlockEntity.openTicks(3, fitted);
            List<Sound> opens = new ArrayList<>(), shuts = new ArrayList<>();
            List<Moment> there = new ArrayList<>(), back = new ArrayList<>();
            for (int i = 0; i < ticks; i++) {
                there.addAll(HiddenMotion.passed(i / (double) ticks, (i + 1) / (double) ticks));
                back.addAll(HiddenMotion.passed((ticks - i) / (double) ticks, (ticks - i - 1) / (double) ticks));
            }
            h.assertTrue(there.equals(HiddenMotion.MOMENTS), ticks + " ticks: opening passes every moment once, in order");
            java.util.Collections.reverse(back);
            h.assertTrue(back.equals(HiddenMotion.MOMENTS), ticks + " ticks: shutting passes them the other way round");
            java.util.Collections.reverse(back);
            there.stream().map(Moment::opens).filter(s -> s != Sound.NONE).forEach(opens::add);
            back.stream().map(Moment::shuts).filter(s -> s != Sound.NONE).forEach(shuts::add);
            h.assertTrue(opens.equals(List.of(Sound.UNLATCH, Sound.SLIDE, Sound.SLIDE, Sound.SLIDE, Sound.LIFT, Sound.LIFT, Sound.LIFT, Sound.LOCK)), "heard as it opens: " + opens);
            h.assertTrue(shuts.equals(List.of(Sound.LIFT, Sound.LIFT, Sound.LIFT, Sound.SLIDE, Sound.SLIDE, Sound.SLIDE, Sound.LAND)), "heard as it shuts: " + shuts);
        }
        for (RegistryObject<net.minecraft.sounds.SoundEvent> s : List.of(ModSounds.HIDDEN_UNLATCH, ModSounds.HIDDEN_SLIDE, ModSounds.HIDDEN_LIFT, ModSounds.HIDDEN_LOCK, ModSounds.HIDDEN_LAND, ModSounds.HIDDEN_FIT))
            h.assertTrue(s.get().getRange(1) == 16, s.getId() + " is heard within sixteen blocks");
        h.succeed();
    }

    private static HiddenBaseBlockEntity seen(double open, int going) {
        HiddenBaseBlockEntity be = new HiddenBaseBlockEntity(BlockPos.ZERO, ModBlocks.LARGE_HIDDEN_BASE.get().defaultBlockState());
        told(be, open, going);
        return be;
    }

    private static void told(HiddenBaseBlockEntity be, double open, int going) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("Open", open);
        tag.putByte("Going", (byte) going);
        be.load(tag);
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_client_hears_the_doors_it_sees_move_and_not_ones_it_comes_upon(GameTestHelper h) {
        HiddenBaseBlockEntity.Steps was = HiddenBaseBlockEntity.STEPS;
        List<Moment> heard = new ArrayList<>();
        try {
            HiddenBaseBlockEntity.STEPS = (base, from, to) -> heard.addAll(HiddenMotion.passed(from, to));
            HiddenBaseBlockEntity be = seen(0, 0);
            be.clientTick();
            told(be, 0.01, 1); // the server's word comes with its first step taken
            float most = 0;
            for (int i = 0; i < 97; i++) {
                be.clientTick();
                most = Math.max(most, be.shake(1));
            }
            h.assertTrue(heard.equals(HiddenMotion.MOMENTS) && most == 1, "it hears all of it, and the machine shakes at a knock: " + heard.size() + ", " + most);
            told(be, 1, 0); // its last word comes before this client's own clock is there
            for (int i = 0; i < 10; i++) be.clientTick();
            h.assertTrue(heard.size() == HiddenMotion.MOMENTS.size() && be.shake(1) == 0, "once up it is still and silent");
            heard.clear();
            HiddenBaseBlockEntity half = seen(0.9, 1);
            half.clientTick();
            h.assertTrue(heard.isEmpty() && half.shake(1) == 0, "one it comes upon half open tells nothing of what is past");
            HiddenBaseBlockEntity early = seen(0.2, 1);
            early.clientTick();
            h.assertTrue(heard.isEmpty() && early.shake(1) == 0, "nor one that has only begun");
            told(half, 0.1, -1);
            half.clientTick();
            h.assertTrue(heard.isEmpty(), "nor does a leap, as when the server has gone on without it");
            told(half, 0.05, 0);
            half.clientTick();
            h.assertTrue(heard.size() == 1 && heard.get(0).shuts() == Sound.LAND, "and it goes on from there");
        } finally {
            HiddenBaseBlockEntity.STEPS = was;
        }
        h.succeed();
    }

    /** What this player alone is told to hear. */
    private static List<ResourceLocation> ears(GameTestHelper h, ServerPlayer p) {
        List<ResourceLocation> all = new ArrayList<>();
        new ServerGamePacketListenerImpl(h.getLevel().getServer(), p.connection.connection, p) {
            @Override
            public void send(Packet<?> packet) {
                if (packet instanceof ClientboundSoundPacket s) all.add(s.getSound().value().getLocation());
            }
        };
        return all;
    }

    private static long others(HiddenBaseBlockEntity be, RegistryObject<net.minecraft.sounds.SoundEvent> sound) {
        return MachineSoundGameTests.heardNear(Vec3.atCenterOf(be.getBlockPos()), sound, 3);
    }

    @GameTest(template = EMPTY, batch = "hidden_quiet", timeoutTicks = 400)
    public void a_shut_base_is_silent_to_all_but_the_one_at_work_on_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.player(h, 2, 2, 2);
            p.getInventory().clearContent();
            List<ResourceLocation> ears = ears(h, p);
            HiddenBaseGameTests.stand(h, HiddenBaseGameTests.large(), AT, p);
            HiddenBaseBlockEntity be = (HiddenBaseBlockEntity) h.getBlockEntity(AT);
            be.energy().set(100000);
            h.assertTrue(be.set(TurretAiGameTests.yoke(), p) == null && be.hushed(), "a shut base with a turret in it");
            long fits = others(be, ModSounds.HIDDEN_FIT), taps = others(be, ModSounds.TURRET_WRENCH);
            HiddenBaseMenu menu = new HiddenBaseMenu(1, p.getInventory(), be);
            p.containerMenu = menu;
            int hollow = menu.slots.size() - 1 - menu.hollows();
            menu.setCarried(new ItemStack(ModItems.DEPLOYMENT_UPGRADE.get()));
            menu.clicked(hollow, 0, ClickType.PICKUP, p);
            h.assertTrue(be.opensIn() == 80 && ears.remove(ModSounds.HIDDEN_FIT.getId()) && others(be, ModSounds.HIDDEN_FIT) == fits, "who fits an upgrade to a shut base hears it, and nobody else");
            menu.clicked(hollow + 1, 0, ClickType.PICKUP, p);
            h.assertTrue(!ears.contains(ModSounds.HIDDEN_FIT.getId()), "a click that moves none is silent");
            h.assertTrue(be.wrench(TurretWrenchItem.Mode.TURN, p) == null, "the wrench turns it");
            h.runAfterDelay(TurretWrenchItem.LANDS + 3, () -> {
                h.assertTrue(ears.remove(ModSounds.TURRET_WRENCH.getId()) && others(be, ModSounds.TURRET_WRENCH) == taps, "who takes a wrench to a shut base hears it, and nobody else");
                h.assertTrue(be.run(HiddenBaseBlockEntity.OP_TRY, p) == null, "its doors are tried");
                h.runAfterDelay(5, () -> {
                    h.assertTrue(!be.hushed(), "it opens");
                    menu.clicked(hollow, 0, ClickType.PICKUP, p);
                    h.assertTrue(be.opensIn() == 100 && others(be, ModSounds.HIDDEN_FIT) == fits + 1, "at an open base everyone near hears an upgrade come out");
                    h.assertTrue(be.wrench(TurretWrenchItem.Mode.TURN, p) == null, "the wrench turns it again");
                    h.runAfterDelay(TurretWrenchItem.LANDS + 3, () -> {
                        h.assertTrue(others(be, ModSounds.TURRET_WRENCH) == taps + 1, "and everyone hears the wrench");
                        h.succeed();
                    });
                });
            });
        });
    }
}
