package com.mrgregles.bsp_weapons.turret;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.Mth;

/**
 * How a hidden base's doors and lift move between shut, 0, and up, 1 (D877): the doors drop, drag open and hit their stops, and the lift
 * climbs in three pulls and locks. And the moments of that which are heard and felt. Shutting is the same the other way round.
 */
public final class HiddenMotion {
    /** What is heard. */
    public enum Sound {UNLATCH, SLIDE, LIFT, LOCK, LAND, NONE}

    /** At {@code at} of the way open: what is heard there as it opens and as it shuts, and how hard it knocks the machine, 0 to 1. */
    public record Moment(double at, Sound opens, Sound shuts, float knock) {
    }

    private static final double DROPS = 0.1, SLIDES = 0.12, SLID = 0.48, LIFTS = 0.46, LIFTED = 0.92;
    /** Of each pull, the share it moves; the rest it gathers strength for the next. */
    private static final double PULL = 0.82;
    public static final int PULLS = 3;

    public static final List<Moment> MOMENTS = List.of(
            new Moment(0.06, Sound.UNLATCH, Sound.LAND, 1),
            new Moment(0.13, Sound.SLIDE, Sound.NONE, 0), new Moment(0.25, Sound.SLIDE, Sound.SLIDE, 0), new Moment(0.36, Sound.SLIDE, Sound.SLIDE, 0),
            new Moment(0.462, Sound.LIFT, Sound.NONE, 0),
            new Moment(SLID, Sound.NONE, Sound.SLIDE, 0.8f),
            new Moment(0.6, Sound.NONE, Sound.LIFT, 0.35f), new Moment(0.614, Sound.LIFT, Sound.NONE, 0),
            new Moment(0.76, Sound.NONE, Sound.LIFT, 0.35f), new Moment(0.767, Sound.LIFT, Sound.NONE, 0),
            new Moment(LIFTED, Sound.LOCK, Sound.LIFT, 1));

    private HiddenMotion() {
    }

    /** How far the doors have sunk under the rim: they fall, and settle after a small bounce. */
    public static double drop(double open) {
        double t = Mth.clamp(open / DROPS, 0, 1);
        return t < 0.6 ? t * t / 0.36 : 1 - 0.14 * Math.sin(Math.PI * (t - 0.6) / 0.4);
    }

    /** How far they have slid: they gather way, hold it, and stop dead. */
    public static double slide(double open) {
        double t = Mth.clamp((open - SLIDES) / (SLID - SLIDES), 0, 1);
        return t < 0.2 ? t * t / 0.36 : (t - 0.1) / 0.9;
    }

    /** How far the lift has climbed. */
    public static double lift(double open) {
        double t = Mth.clamp((open - LIFTS) / (LIFTED - LIFTS), 0, 1);
        if (t >= 1) return 1;
        int pull = (int) (t * PULLS);
        double f = Math.min(1, (t * PULLS - pull) / PULL);
        return (pull + f * f * (3 - 2 * f)) / PULLS;
    }

    /** The moments passed on the way from one place to another, in the order they come. */
    public static List<Moment> passed(double from, double to) {
        List<Moment> all = new ArrayList<>();
        for (Moment m : MOMENTS) {
            if (from < m.at && to >= m.at) all.add(m);
            else if (from >= m.at && to < m.at) all.add(0, m);
        }
        return all;
    }
}
