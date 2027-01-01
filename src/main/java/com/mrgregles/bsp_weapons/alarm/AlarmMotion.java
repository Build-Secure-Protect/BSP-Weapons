package com.mrgregles.bsp_weapons.alarm;

import net.minecraft.util.Mth;

/**
 * How an alarm moves (D891, D895), as tools/preview/alarm_block_refined.html has it. {@code out}: how far a Fold-out Alarm has come, 0
 * shut to 1 out. The four plates fall open against their stops first, then the lamp climbs between them in two pulls; shut runs it
 * backwards. The lamp turns quickly while it sounds, slowly while it is silenced, and runs down after.
 */
public final class AlarmMotion {
    /** How far a plate swings, how low the lamp stands when shut and how far it climbs, in pixels. */
    public static final double SWING = 1.75, LOW = -11.6, CLIMB = 11.8;
    /** Ticks it takes to come out and to go in, and the turns of the lamp, in radians a second. */
    public static final double OPENS = 18, SHUTS = 28, QUICK = 5.2, SLOW = 2;
    /** Where the plates strike their stops, where the lamp starts, and how far out it is before it turns. */
    public static final double STRUCK = 0.43, LIFTS = 0.42, TURNS = 0.9;

    private AlarmMotion() {
    }

    public static double plates(double out) {
        double p = Mth.clamp(out / 0.5, 0, 1);
        return SWING * (p < 0.86 ? Math.pow(p / 0.86, 1.7) : 1 - Math.sin((p - 0.86) / 0.14 * Math.PI) * 0.05);
    }

    /** The height of the lamp's foot over the surface, in pixels. */
    public static double lamp(double out) {
        double u = Mth.clamp((out - LIFTS) / (1 - LIFTS), 0, 1);
        return LOW + CLIMB * (u < 0.5 ? ease(u * 2) * 0.55 : 0.55 + ease(u * 2 - 1) * 0.45);
    }

    private static double ease(double k) {
        return k * k * (3 - 2 * k);
    }

    /** One tick further out or in. */
    public static double step(double out, boolean open) {
        return Mth.clamp(out + (open ? 1 / OPENS : -1 / SHUTS), 0, 1);
    }

    /** One tick of the lamp's turning, in radians a second: it gathers speed, and runs down when it is not to turn. */
    public static double speed(double was, AlarmBlock.Light light, double out) {
        double to = !light.tripped() || out < TURNS ? 0 : light == AlarmBlock.Light.SOUND ? QUICK : SLOW;
        return was + Mth.clamp(to - was, -3 / 20.0, 4 / 20.0);
    }
}
