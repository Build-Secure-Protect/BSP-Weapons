package com.mrgregles.bsp_weapons.alarm;

import com.mrgregles.bsp_weapons.registry.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * The four sirens (D893). Each goes by the world's clock, so that two of a kind sound as one: the Wail is one long sound whose pitch
 * climbs and falls, the others are struck in time.
 */
public enum Siren {
    WAIL(ModSounds.ALARM_WAIL), KLAXON(ModSounds.ALARM_KLAXON), TWO_TONE(ModSounds.ALARM_TWO_TONE), BELL(ModSounds.ALARM_BELL);

    /** From how near any is heard, in blocks (D885); sounds.json has them fade to nothing by there. */
    public static final double HEARD = 32;
    private static final int WAVE = 64, BLAST = 22, SECOND = 5, TONE = 10, RING = 6;
    private static final Siren[] ALL = values();
    public final RegistryObject<SoundEvent> sound;

    Siren(RegistryObject<SoundEvent> sound) {
        this.sound = sound;
    }

    public static Siren of(int number) {
        return ALL[Math.floorMod(number, ALL.length)];
    }

    /** Whether it is one sound kept going, not struck. */
    public boolean held() {
        return this == WAIL;
    }

    public boolean strikes(long time) {
        return switch (this) {
            case WAIL -> false;
            case KLAXON -> Math.floorMod(time, BLAST) == 0 || Math.floorMod(time, BLAST) == SECOND;
            case TWO_TONE -> Math.floorMod(time, TONE) == 0;
            case BELL -> Math.floorMod(time, RING) == 0;
        };
    }

    public float pitch(long time) {
        return switch (this) {
            case WAIL -> (float) (0.65 + 0.7 * (0.5 - 0.5 * Math.cos(Math.floorMod(time, WAVE) * 2 * Math.PI / WAVE)));
            case TWO_TONE -> Math.floorMod(time, TONE * 2) < TONE ? 4 / 3f : 1;
            case KLAXON, BELL -> 1;
        };
    }
}
