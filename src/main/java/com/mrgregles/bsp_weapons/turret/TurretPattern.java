package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.parts.Sheet;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * A kind of turret, read from {@code weapons/turrets/}: the figures every one of its builds starts from, the most barrels it takes,
 * how many times over its Core, metals and rolls may raise a shot's damage, the furthest it may reach, and for each Core tier
 * what its health and shield are multiplied by (a tier past the list takes the last).
 */
public record TurretPattern(ResourceLocation id, Sheet base, int barrels, double damageCap, double rangeCap, List<Double> toughness) {
    public static final int MAX_BARRELS = 4;

    public TurretPattern {
        toughness = List.copyOf(toughness);
        if (barrels < 1 || barrels > MAX_BARRELS) throw new IllegalArgumentException(id + ": barrels must be 1 to " + MAX_BARRELS + ", not " + barrels);
        if (!(damageCap >= 1 && damageCap <= 1000)) throw new IllegalArgumentException(id + ": damage_cap must be 1 to 1000, not " + damageCap);
        if (!(rangeCap >= 1 && rangeCap <= 512)) throw new IllegalArgumentException(id + ": range_cap must be 1 to 512, not " + rangeCap);
        if (toughness.isEmpty() || toughness.size() > 16) throw new IllegalArgumentException(id + ": toughness lists 1 to 16 tiers, not " + toughness.size());
        for (double t : toughness) if (!(t > 0 && t <= 1000)) throw new IllegalArgumentException(id + ": toughness must be over 0 and at most 1000, not " + t);
    }

    /** What a Core of this tier multiplies health and shield by. */
    public double toughness(int tier) {
        return toughness.get(Math.max(1, Math.min(toughness.size(), tier)) - 1);
    }
}
