package com.mrgregles.bsp_weapons.parts;

import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/**
 * A part's shape and behaviour (D6): a Focused barrel, an Energy cell. {@code classes} empty means any pattern. For a cell,
 * {@code ammo} is what it holds (D10): {@code energy} (Forge Energy, charged in any FE charger) or {@code rounds}.
 * {@code cost} is how many ingots or gems of the chosen material the Weapon Fabricator takes for one part (D100).
 * {@code through} is how many more living things a slug goes through with this part fitted (D349). {@code disrupt} is the
 * seconds a hit Disrupts for with this part on a weapon whose class has no Disruption of its own (D385): the EMP Cell's one.
 * {@code turret} is what a turret's part weighs, carries and spends; a weapon's part has none.
 * {@code extra} is what the Fabricator takes in its second slot besides the material, or null: a turret part's components (D822).
 */
public record PartType(ResourceLocation id, PartKind kind, Modifiers modifiers, Set<ResourceLocation> classes, String ammo, int cost, int through, double disrupt,
                       @javax.annotation.Nullable com.mrgregles.bsp_weapons.turret.TurretTraits turret, @javax.annotation.Nullable Need extra) {
    public static final String ENERGY = "energy", ROUNDS = "rounds";

    public PartType {
        if (cost < 1 || cost > Need.MAX_COUNT) throw new IllegalArgumentException(id + ": cost must be 1 to " + Need.MAX_COUNT + ", not " + cost);
        if (through < 0 || through > Pattern.MAX_THROUGH) throw new IllegalArgumentException(id + ": passes_through must be 0 to " + Pattern.MAX_THROUGH + ", not " + through);
        if (Double.isNaN(disrupt) || disrupt < 0 || disrupt > Pattern.Pulse.MAX_DISRUPT) throw new IllegalArgumentException(id + ": disrupt must be 0 to " + Pattern.Pulse.MAX_DISRUPT + ", not " + disrupt);
        if ((turret != null) != kind.turret()) throw new IllegalArgumentException(id + ": a turret's part, and no other, names its turret figures");
    }

    public PartType(ResourceLocation id, PartKind kind, Modifiers modifiers, Set<ResourceLocation> classes, String ammo, int cost, int through, double disrupt,
                    @javax.annotation.Nullable com.mrgregles.bsp_weapons.turret.TurretTraits turret) {
        this(id, kind, modifiers, classes, ammo, cost, through, disrupt, turret, null);
    }

    public PartType(ResourceLocation id, PartKind kind, Modifiers modifiers, Set<ResourceLocation> classes, String ammo, int cost, int through, double disrupt) {
        this(id, kind, modifiers, classes, ammo, cost, through, disrupt, null);
    }

    public PartType(ResourceLocation id, PartKind kind, Modifiers modifiers, Set<ResourceLocation> classes, String ammo, int cost, int through) {
        this(id, kind, modifiers, classes, ammo, cost, through, 0);
    }

    public PartType(ResourceLocation id, PartKind kind, Modifiers modifiers, Set<ResourceLocation> classes, String ammo, int cost) {
        this(id, kind, modifiers, classes, ammo, cost, 0);
    }

    public PartType(ResourceLocation id, PartKind kind, Modifiers modifiers, Set<ResourceLocation> classes) {
        this(id, kind, modifiers, classes, ENERGY, defaultCost(kind));
    }

    public PartType(ResourceLocation id, PartKind kind, Modifiers modifiers, Set<ResourceLocation> classes, String ammo) {
        this(id, kind, modifiers, classes, ammo, defaultCost(kind));
    }

    /** The cost a part type's JSON leaves unsaid (D100): barrels 3, cells 2, grips 2, optics 1. */
    public static int defaultCost(PartKind kind) {
        return switch (kind) {
            case BARREL -> 3;
            case OPTIC -> 1;
            default -> 2;
        };
    }

    public boolean holdsEnergy() {
        return !ROUNDS.equals(ammo);
    }

    public boolean allowedOn(ResourceLocation pattern) {
        return turret == null && (classes.isEmpty() || classes.contains(pattern));
    }

    /** Whether this type may fill its slot on a weapon of this class: the type allows the class, and a class that takes only rounds is offered no energy cell (D529). */
    public boolean fits(Pattern pattern) {
        return allowedOn(pattern.id()) && !(pattern.roundsOnly() && kind == PartKind.CELL && holdsEnergy());
    }
}
