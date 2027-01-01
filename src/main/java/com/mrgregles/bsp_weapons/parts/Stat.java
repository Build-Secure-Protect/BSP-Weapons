package com.mrgregles.bsp_weapons.parts;

import java.util.Locale;

/**
 * The numbers on a weapon's sheet. {@code lowerIsBetter} says which way an improvement goes when a multiplier (a core
 * tier, a rarity) is applied: a Tier V core makes a charge time shorter, not longer.
 */
public enum Stat {
    DAMAGE(false), PIERCING(false), RANGE(false), FIRE_RATE(false), CHARGE_TIME(true), CAPACITY(false), RECHARGE(true),
    SPREAD(true), ZOOM(false), HEAT_CAP(false), BLOCK_DAMAGE(false), RICOCHETS(false), DURABILITY(false),
    /** An EMP class's own (D377, D382, D404): seconds of Disruption, the percentage of energy drained, the burst's reach in blocks, the ball's blocks a tick. */
    DISRUPTION(false), DRAIN(false), BURST(false), SHOT_SPEED(false),
    /** A launcher's (D522, D539): the blocks its blast reaches, set by the weapon's roll and changed by its parts. */
    BLAST_RADIUS(false),
    /** A turret's own (D719, D725): the health of the turret, the degrees a second it turns, the percentage its armour takes off a hit, its shield's health. */
    HEALTH(false), TURN_RATE(false), ARMOUR(false), SHIELD(false),
    /** How fast a Siege turret's beam mines, on the scale of a tool's speed (D912). */
    MINING(false);

    /** Whether only a turret has this figure. */
    public boolean turret() {
        return ordinal() >= HEALTH.ordinal();
    }

    /** Whether a core's tier and a roll leave this stat alone: a share or a size that parts and chips alone change, or one a class grows by its own rule. */
    public boolean fixed() {
        return this == PIERCING || this == DISRUPTION || this == DRAIN || this == BURST || this == SHOT_SPEED || this == BLAST_RADIUS;
    }

    public final boolean lowerIsBetter;

    Stat(boolean lowerIsBetter) {
        this.lowerIsBetter = lowerIsBetter;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The stat with this id (upper or lower case), or null. */
    public static Stat byId(String id) {
        for (Stat s : values()) if (s.name().equalsIgnoreCase(id)) return s;
        return null;
    }
}
