package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Whether a build is a turret the server would make: a chassis and a barrel, at most the barrels its pattern takes and all of one
 * sort, a Siege Bore only on a single barrel, one of every other part, every type and metal known and allowed, each a part of
 * this turret and of use to its barrels, and no more
 * weight than the chassis carries. Each problem is a plain sentence; an empty list means valid.
 */
public final class TurretValidation {
    /** What a build says that has no barrel yet, the one thing a chassis on its own is short of. */
    public static final String NO_BARREL = "It needs a barrel.";

    private TurretValidation() {
    }

    public static List<String> problems(TurretSpec spec) {
        List<String> out = new ArrayList<>();
        TurretPattern pattern = WeaponData.turret(spec.pattern());
        if (pattern == null) {
            out.add("No turret pattern '" + spec.pattern() + "'.");
            return out;
        }
        if (spec.parts().size() > TurretSpec.MAX_PARTS) {
            out.add("Too many parts: " + TurretSpec.MAX_PARTS + " at most.");
            return out;
        }
        if (spec.coreTier() < 1 || spec.coreTier() > WeaponsConfig.tiers()) out.add("Core tier " + spec.coreTier() + " does not exist (1 to " + WeaponsConfig.tiers() + ").");
        PartSpec chassis = spec.part(PartKind.CHASSIS), first = spec.part(PartKind.TURRET_BARREL);
        PartType barrel = first == null ? null : WeaponData.partType(first.type());
        for (PartSpec part : spec.parts()) {
            PartType type = WeaponData.partType(part.type());
            if (!part.kind().turret()) { out.add(a(part.kind().id()) + " is a weapon's part, not a turret's."); continue; }
            if (type == null) { out.add("No part type '" + part.type() + "'."); continue; }
            if (type.kind() != part.kind()) out.add("'" + part.type() + "' does not go in the " + name(part.kind()) + " slot.");
            if (!type.classes().isEmpty() && !type.classes().contains(spec.pattern())) { out.add(a(name(part.type())) + " is no part of a " + name(spec.pattern()) + "."); continue; }
            if (type.turret() == null) out.add("'" + part.type() + "' has no turret figures.");
            else if (chassis != null && part.kind() != PartKind.CHASSIS && !type.turret().fits(chassis.type())) out.add("'" + name(part.type()) + "' does not fit a " + name(chassis.type()) + ".");
            else if (barrel != null && !type.turret().works(barrel)) out.add(a(name(part.type())) + (barrel.holdsEnergy() ? " does nothing for a beam." : " does nothing for shells."));
            WeaponMaterial material = WeaponData.material(part.material());
            if (material == null) out.add("No material '" + part.material() + "'.");
            else if (!material.allows(part.kind())) out.add(a(name(part.kind())) + " cannot be made of " + name(material.id()) + ".");
        }
        List<PartSpec> barrels = spec.all(PartKind.TURRET_BARREL);
        if (chassis == null) out.add("It needs a chassis.");
        if (barrels.isEmpty()) out.add(NO_BARREL);
        if (barrels.size() > pattern.barrels()) out.add("It takes " + pattern.barrels() + " barrels at most, not " + barrels.size() + ".");
        if (barrels.stream().map(PartSpec::type).distinct().count() > 1) out.add("Its barrels must be of one sort.");
        if (barrels.size() > 1 && spec.part(PartKind.BORE) != null) out.add("A Siege Bore takes the second barrel's place.");
        for (PartKind kind : PartKind.values()) {
            if (kind.turret() && kind != PartKind.TURRET_BARREL && spec.all(kind).size() > 1) out.add("Two parts fill the " + name(kind) + " slot.");
        }
        PartType chassisType = chassis == null ? null : WeaponData.partType(chassis.type());
        if (chassisType != null && chassisType.turret() != null) {
            int weight = TurretCalculator.weight(spec), carries = chassisType.turret().carries();
            if (weight > carries) out.add("Too heavy: its parts weigh " + weight + " and the chassis carries " + carries + ".");
        }
        return out;
    }

    public static boolean isValid(TurretSpec spec) {
        return problems(spec).isEmpty();
    }

    private static String a(String what) {
        return ("aeiou".indexOf(what.charAt(0)) >= 0 ? "An " : "A ") + what;
    }

    private static String name(PartKind kind) {
        return kind.id().replace('_', ' ');
    }

    private static String name(ResourceLocation id) {
        return id.getPath().replace('_', ' ');
    }
}
