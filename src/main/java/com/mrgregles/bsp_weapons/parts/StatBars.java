package com.mrgregles.bsp_weapons.parts;

/**
 * How long a stat's bar is drawn on the machines' screens. The weapons' figures lie far apart (a pistol's Damage of 4
 * and a Longshot Lance's of 50, a Range of 24 and one of 400), so a bar's length is the square root of the stat's share
 * of the most any weapon has: a small figure still shows a bar, a larger one is always longer, and the largest fills it.
 */
public final class StatBars {
    private StatBars() {
    }

    /** The figure that fills a stat's bar: about the most any weapon reaches. */
    public static double most(Stat s) {
        return switch (s) {
            case DAMAGE -> 70;
            case PIERCING -> 75;
            case RANGE -> 400;
            case FIRE_RATE -> 12;
            case CHARGE_TIME -> 3;
            case CAPACITY -> 100;
            case RECHARGE -> 120;
            case SPREAD -> 6;
            case ZOOM -> 12;
            case HEAT_CAP -> 200;
            case BLOCK_DAMAGE -> 16;
            case RICOCHETS -> 4;
            case DURABILITY -> 2000;
            case DISRUPTION -> 6;
            case DRAIN -> 50;
            case BURST -> 5;
            case SHOT_SPEED -> 2;
            case BLAST_RADIUS -> 8;
            case HEALTH -> 2000;
            case TURN_RATE -> 360;
            case ARMOUR -> 100;
            case SHIELD -> 1000;
            case MINING -> 32;
        };
    }

    /** The share of its bar a figure fills, 0 to 1. */
    public static double share(Stat s, double value) {
        if (Double.isNaN(value) || value <= 0) return 0;
        return Math.min(1, Math.sqrt(value / most(s)));
    }
}
