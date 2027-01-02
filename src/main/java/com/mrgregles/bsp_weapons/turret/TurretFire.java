package com.mrgregles.bsp_weapons.turret;

import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * In whose name a Siege turret fires: its gunner's, or with {@code alone} its own. What it fires by itself is nobody's weapon: no
 * kill counts as a player's, the death line names its owner {@code whose}, and it harms no block (D914).
 *
 * @param passes what its shells and beams go past without a touch
 * @param spares what they do no harm, all it passes among them
 */
public record TurretFire(boolean alone, @Nullable UUID whose, String name, Predicate<Entity> passes, Predicate<Entity> spares) {
    /** For one whose gunner is asked about elsewhere. */
    public static final TurretFire PLAIN = new TurretFire(false, null, "", e -> false, e -> false);
}
