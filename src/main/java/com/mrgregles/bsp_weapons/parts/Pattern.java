package com.mrgregles.bsp_weapons.parts;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A weapon class (D5, D17): the slots it needs besides the Core, how it hits, and its base sheet. {@code signature} is
 * the material the Weapon Fabricator writes a Blank Engram into a class's Engram with (D102; the Laser Pistol: four
 * Tetrium); a pattern without one has no engram recipe and its engram comes from loot alone. {@code shotHeat} is the heat one
 * shot adds (D195), 0 for the config's; {@code shotWear} is the durability one shot costs (D212), 0 for the config's, and may
 * be a fraction: a third is a point every three shots; {@code hipSpread} is how many times wider the Spread is when the
 * weapon is fired without looking down its scope (D209), 1 for a class that fires the same either way; {@code automatic} classes fire for as long as the button is held (D188);
 * {@code muzzles} is how many barrels its shots leave in turn (D196), a look only; {@code damageGrowth} is the share
 * of the Damage a Core's tier, the parts and the rolls would add that this class takes (D229), 1 for all of it;
 * {@code round} is the item a weapon of this class loads when it loads rounds (D219), none named for the Energy Round.
 */
public record Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                      double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles,
                      double damageGrowth, @Nullable ResourceLocation round) {

    public Pattern {
        if (slots.contains(PartKind.CORE)) throw new IllegalArgumentException(id + ": the Core is every pattern's first slot and is not listed");
        for (PartKind k : slots) if (slots.indexOf(k) != slots.lastIndexOf(k)) throw new IllegalArgumentException(id + ": slot " + k + " listed twice");
        slots = List.copyOf(slots);
        if (Double.isNaN(shotHeat) || shotHeat < 0 || shotHeat > 1000) throw new IllegalArgumentException(id + ": shot_heat must be 0 to 1000, not " + shotHeat);
        if (Double.isNaN(shotWear) || shotWear < 0 || shotWear > 100) throw new IllegalArgumentException(id + ": shot_wear must be 0 to 100, not " + shotWear);
        if (Double.isNaN(hipSpread) || hipSpread < 1 || hipSpread > 100) throw new IllegalArgumentException(id + ": hip_spread must be 1 to 100, not " + hipSpread);
        if (Double.isNaN(damageGrowth) || damageGrowth <= 0 || damageGrowth > 1) throw new IllegalArgumentException(id + ": damage_growth must be above 0 and at most 1, not " + damageGrowth);
        if (muzzles < 1 || muzzles > 4) throw new IllegalArgumentException(id + ": muzzles must be 1 to 4, not " + muzzles);
    }

    /** A class whose Damage grows as every stat does and that loads the Energy Round. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature,
                   double shotHeat, double shotWear, double hipSpread, boolean automatic, int muzzles) {
        this(id, kind, slots, base, signature, shotHeat, shotWear, hipSpread, automatic, muzzles, 1, null);
    }

    /** A class that fires once a press, with the config's heat and wear a shot, the same spread scoped or not, and one muzzle. */
    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base, @Nullable Need signature) {
        this(id, kind, slots, base, signature, 0, 0, 1, false, 1);
    }

    public Pattern(ResourceLocation id, WeaponKind kind, List<PartKind> slots, Sheet base) {
        this(id, kind, slots, base, null);
    }
}
