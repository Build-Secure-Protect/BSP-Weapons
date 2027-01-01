package com.mrgregles.bsp_weapons.parts;

import java.util.Locale;

/**
 * The slots a pattern can ask for. The Core is special: it carries a tier, not a type and material. New kinds go at the
 * end: the data packet sends a kind as its place in this list.
 */
public enum PartKind {
    CORE, BARREL, CELL, GRIP, OPTIC, STOCK,
    /** A launcher's warhead (D529): in the Optic's place, so it shares the Optic's slot in the Weapon Assembler. */
    WARHEAD,
    /** A turret's parts (D711, D712, D724): none fits a weapon. A second barrel is a second TURRET_BARREL; the Siege Bore, a BORE, takes its place. */
    CHASSIS, TURRET_BARREL, BORE, FEED, DRIVE, SENSOR, ARMOUR, SHIELD,
    /** A Siege turret's Cutting Lens (D912) and Coolant Jacket, for its beam. */
    LENS, COOLANT;

    /** Whether this is a turret's part and not a weapon's. */
    public boolean turret() {
        return ordinal() >= CHASSIS.ordinal();
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static PartKind byId(String id) {
        for (PartKind k : values()) if (k.name().equalsIgnoreCase(id)) return k;
        return null;
    }
}
