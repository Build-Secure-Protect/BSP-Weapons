package com.mrgregles.bsp_weapons.parts;

import java.util.Locale;

/**
 * The slots a pattern can ask for. The Core is special: it carries a tier, not a type and material. New kinds go at the
 * end: the data packet sends a kind as its place in this list.
 */
public enum PartKind {
    CORE, BARREL, CELL, GRIP, OPTIC, STOCK,
    /** A launcher's warhead (D529): in the Optic's place, so it shares the Optic's slot in the Weapon Assembler. */
    WARHEAD;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static PartKind byId(String id) {
        for (PartKind k : values()) if (k.name().equalsIgnoreCase(id)) return k;
        return null;
    }
}
