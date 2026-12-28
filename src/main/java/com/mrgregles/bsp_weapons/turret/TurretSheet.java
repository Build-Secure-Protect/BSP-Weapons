package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;

/**
 * A turret's figures. In the sheet, DAMAGE is one barrel's shot and FIRE_RATE how often a second every barrel fires together; the
 * energy and rounds are what all the barrels spend each time. {@code shieldArc} is the degrees the shield covers, 0 for no shield.
 */
public record TurretSheet(Sheet sheet, int barrels, int energy, int rounds, int weight, int carries, int shieldArc, boolean fullCircle) {

    public double get(Stat s) {
        return sheet.get(s);
    }

    /** The damage of all the barrels firing once. */
    public double volley() {
        return get(Stat.DAMAGE) * barrels;
    }

    /** The damage a second, before armour, for as long as it fires. */
    public double damagePerSecond() {
        return volley() * get(Stat.FIRE_RATE);
    }

    /** What is left of a hit once the armour has taken its share. */
    public double afterArmour(double damage) {
        return damage * (1 - get(Stat.ARMOUR) / 100);
    }
}
