package com.mrgregles.bsp_weapons.parts;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A weapon class (D5, D17): the slots it needs besides the Core, how it hits, and its base sheet. {@code signature} is
 * the material the Weapon Fabricator writes a Blank Engram into a class's Engram with (D102; the Laser Pistol: four
 * Tetrium); a pattern without one has no engram recipe and its engram comes from loot alone. {@code shotHeat} is the heat one
 * shot adds (D195), 0 for the config's; {@code automatic} classes fire for as long as the button is held (D188);
 * {@code muzzles} is how many barrels its shots leave in turn (D196), a look only.
 */
public record Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                      double shotHeat, boolean automatic, int muzzles) {

    public Pattern {
        if (slots.contains(PartKind.CORE)) throw new IllegalArgumentException(id + ": the Core is every pattern's first slot and is not listed");
        for (PartKind k : slots) if (slots.indexOf(k) != slots.lastIndexOf(k)) throw new IllegalArgumentException(id + ": slot " + k + " listed twice");
        slots = List.copyOf(slots);
        if (Double.isNaN(shotHeat) || shotHeat < 0 || shotHeat > 1000) throw new IllegalArgumentException(id + ": shot_heat must be 0 to 1000, not " + shotHeat);
        if (muzzles < 1 || muzzles > 4) throw new IllegalArgumentException(id + ": muzzles must be 1 to 4, not " + muzzles);
    }

    /** A class that fires once a press, with the config's heat a shot and one muzzle. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature) {
        this(id, kind, slots, base, signature, 0, false, 1);
    }

    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base) {
        this(id, kind, slots, base, null);
    }
}
