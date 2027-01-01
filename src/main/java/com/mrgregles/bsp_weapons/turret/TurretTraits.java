package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.parts.PartType;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/**
 * What a turret part has besides its changes to the sheet (D711, D727 to D736). {@code weight} is what it takes of the weight a
 * chassis {@code carries}; {@code chassis} names the chassis types it fits, empty for any. A barrel spends {@code energy}
 * (Forge Energy) and {@code rounds} (Turret Rounds) on a shot, and a Siege Bore multiplies both by {@code uses}. {@code arc}
 * is how many degrees a shield covers, 360 all round. A barrel's shot is that many {@code pellets}, which share its damage. A turret turns the full circle only with a part whose {@code fullCircle} is set.
 * {@code with} is the ammo of the barrels this part works with, empty for any (D907): a loader is for shells, a lens for beams. Each barrel past the
 * first stretches the time between shots by {@code slows}. A {@code held} barrel's beam burns on, and spends its energy a tick.
 */
public record TurretTraits(int weight, int carries, Set<ResourceLocation> chassis, int energy, int rounds, int uses, int arc, boolean fullCircle, int pellets,
                           String with, double slows, boolean held) {
    /** The most of any one figure a file or a packet may name. */
    public static final int MAX_WEIGHT = 10_000, MAX_ENERGY = 1_000_000, MAX_ROUNDS = 64, MAX_USES = 16, FULL_ARC = 360, MAX_PELLETS = 16, MAX_SLOWS = 16;

    public TurretTraits {
        chassis = Set.copyOf(chassis);
        within("weight", weight, 0, MAX_WEIGHT);
        within("carries", carries, 0, MAX_WEIGHT);
        within("energy", energy, 0, MAX_ENERGY);
        within("rounds", rounds, 0, MAX_ROUNDS);
        within("uses", uses, 1, MAX_USES);
        within("arc", arc, 0, FULL_ARC);
        within("pellets", pellets, 1, MAX_PELLETS);
        if (!with.isEmpty() && !with.equals(PartType.ENERGY) && !with.equals(PartType.ROUNDS)) throw new IllegalArgumentException("a turret part works with energy or rounds, not " + with);
        if (!(slows >= 0 && slows <= MAX_SLOWS)) throw new IllegalArgumentException("turret slows must be 0 to " + MAX_SLOWS + ", not " + slows);
    }

    public TurretTraits(int weight, int carries, Set<ResourceLocation> chassis, int energy, int rounds, int uses, int arc, boolean fullCircle, int pellets) {
        this(weight, carries, chassis, energy, rounds, uses, arc, fullCircle, pellets, "", 0, false);
    }

    private static void within(String what, int v, int least, int most) {
        if (v < least || v > most) throw new IllegalArgumentException("turret " + what + " must be " + least + " to " + most + ", not " + v);
    }

    /** Whether this part fits a turret on that chassis. */
    public boolean fits(ResourceLocation chassisType) {
        return chassis.isEmpty() || chassis.contains(chassisType);
    }

    /** Whether this part works with barrels of this type. */
    public boolean works(PartType barrel) {
        return with.isEmpty() || with.equals(barrel.ammo());
    }
}
