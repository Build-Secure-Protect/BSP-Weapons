package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.WeaponsClientConfig;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock;
import com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity;
import com.mrgregles.bsp_weapons.alarm.AlarmMotion;
import com.mrgregles.bsp_weapons.alarm.Siren;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What a client hears of alarms: the sirens of the two nearest that sound within 32 blocks, and the Fold-out Alarm's plates and lamp from close by. */
final class AlarmSirens {
    /** Sirens heard at once, moves heard in one tick, and from how near a move is heard, squared. */
    private static final int FEW = 2, MOVES = 3;
    private static final double NEAR = 16 * 16;
    /** Ticks in which a Wail comes and goes, and between two tries to begin one. */
    private static final int FADE = 4, AGAIN = 5;

    private static final List<AlarmBlockEntity> LOUD = new ArrayList<>();
    private static final Map<AlarmBlockEntity, Wail> WAILS = new HashMap<>();
    private static List<AlarmBlockEntity> heard = List.of();
    private static int moves;

    private AlarmSirens() {
    }

    /** From each alarm's own tick on this client. */
    static void ticked(AlarmBlockEntity alarm, double from, double to) {
        if (alarm.getBlockState().getValue(AlarmBlock.LIGHT) == AlarmBlock.Light.SOUND && away(alarm) <= Siren.HEARD * Siren.HEARD) LOUD.add(alarm);
        if (from == to || moves >= MOVES || away(alarm) > NEAR) return;
        if (from <= 0) at(alarm, ModSounds.ALARM_OPEN);
        else if (from < AlarmMotion.LIFTS && to >= AlarmMotion.LIFTS) at(alarm, ModSounds.ALARM_RISE);
        else if (to <= 0) at(alarm, ModSounds.ALARM_SHUT);
        else return;
        moves++;
    }

    private static void at(AlarmBlockEntity alarm, net.minecraftforge.registries.RegistryObject<net.minecraft.sounds.SoundEvent> sound) {
        ModSounds.playHere(alarm.getLevel(), middle(alarm), sound);
    }

    private static Vec3 middle(AlarmBlockEntity alarm) {
        return Vec3.atCenterOf(alarm.getBlockPos());
    }

    private static double away(AlarmBlockEntity alarm) {
        return middle(alarm).distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    /** How loud this player has alarms, 0 to 1. */
    static float loud() {
        return WeaponsClientConfig.ALARM_VOLUME.get() / 10f;
    }

    // ---- a siren played to the one who picks it

    @javax.annotation.Nullable
    private static Siren sample;
    private static int left;

    /** Plays a siren for so many ticks to this player alone, in place of any other; none to stop. */
    static void sample(@javax.annotation.Nullable Siren siren, int ticks) {
        sample = siren;
        left = ticks;
    }

    @javax.annotation.Nullable
    static Siren sampled() {
        return sample;
    }

    private static void play(Minecraft mc, long time) {
        if (sample == null) return;
        if (left-- <= 0) sample = null;
        else if (sample.held()) {
            if (trial == null || !mc.getSoundManager().isActive(trial)) mc.getSoundManager().play(trial = new Trial());
        } else if (sample.strikes(time)) mc.getSoundManager().play(new SimpleSoundInstance(sample.sound.get().getLocation(), SoundSource.BLOCKS, loud(), sample.pitch(time), SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    @javax.annotation.Nullable
    private static Trial trial;

    /** The Wail as picked on the screen: from no place, for as long as it is sampled. */
    private static final class Trial extends AbstractTickableSoundInstance {
        Trial() {
            super(Siren.WAIL.sound.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            looping = true;
            relative = true;
            attenuation = Attenuation.NONE;
            tick();
        }

        @Override
        public void tick() {
            if (sample == null || !sample.held() || Minecraft.getInstance().level == null) {
                stop();
                return;
            }
            volume = loud();
            pitch = Siren.WAIL.pitch(Minecraft.getInstance().level.getGameTime());
        }
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            LOUD.clear();
            WAILS.clear();
            heard = List.of();
            sample = null;
            return;
        }
        if (mc.isPaused()) return;
        moves = 0;
        LOUD.sort(Comparator.comparingDouble(AlarmSirens::away));
        heard = List.copyOf(LOUD.subList(0, Math.min(FEW, LOUD.size())));
        LOUD.clear();
        WAILS.values().removeIf(w -> !mc.getSoundManager().isActive(w)); // it ended, or was never begun, with the sound turned off
        long time = mc.level.getGameTime();
        play(mc, time);
        for (AlarmBlockEntity alarm : heard) {
            Siren siren = alarm.siren();
            Vec3 at = middle(alarm);
            if (siren.held()) {
                if (WAILS.containsKey(alarm) || time % AGAIN != 0) continue;
                Wail wail = new Wail(alarm);
                WAILS.put(alarm, wail);
                mc.getSoundManager().play(wail);
            } else if (siren.strikes(time)) mc.level.playLocalSound(at.x, at.y, at.z, siren.sound.get(), SoundSource.BLOCKS, loud(), siren.pitch(time), false);
        }
    }

    /** One long sound, its pitch moved by the world's clock; it fades when its alarm is no longer among those heard. */
    private static final class Wail extends AbstractTickableSoundInstance {
        private final AlarmBlockEntity alarm;
        private final Level level;
        private int fading = FADE - 1;

        Wail(AlarmBlockEntity alarm) {
            super(Siren.WAIL.sound.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            this.alarm = alarm;
            level = alarm.getLevel();
            Vec3 at = middle(alarm);
            x = at.x;
            y = at.y;
            z = at.z;
            looping = true;
            delay = 0;
            heed();
        }

        private void heed() {
            volume = (1 - (float) fading / FADE) * loud();
            pitch = Siren.WAIL.pitch(level.getGameTime());
        }

        @Override
        public void tick() {
            if (level != Minecraft.getInstance().level) stop();
            else if (heard.contains(alarm) && alarm.siren().held()) fading = Math.max(0, fading - 1);
            else if (++fading >= FADE) stop();
            heed();
        }
    }
}
