package com.mrgregles.bsp_weapons.parts;

import java.util.EnumMap;
import java.util.Map;

/** What a material of a band gives a part of each kind when the material lists nothing of its own (D36). */
public record BandDefaults(int band, Map<PartKind, Modifiers> byKind, Modifiers any) {

    public BandDefaults {
        EnumMap<PartKind, Modifiers> copy = new EnumMap<>(PartKind.class); // an EnumMap copy of an empty plain map throws
        copy.putAll(byKind);
        byKind = copy;
    }

    /** The band's modifiers for a kind: the kind's own plus the ones for any kind; a turret's part takes only its kind's own, as it has no durability or heat for the others to change. */
    public Modifiers forKind(PartKind kind) {
        Modifiers m = byKind.get(kind);
        if (kind.turret()) return m == null ? Modifiers.NONE : m;
        return (m == null ? Modifiers.NONE : m).plus(any);
    }
}
