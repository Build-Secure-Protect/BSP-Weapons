package com.mrgregles.bsp_weapons.parts;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;

/**
 * Works a weapon's sheet out from its spec, the layers in order (D7, D8, D9, D20, D29): the pattern's base sheet,
 * improved by the core tier; each part's type and material modifiers (the band's defaults plus the material's own),
 * each part's change scaled by its own roll; the weapon's roll; the class's share of the Damage gained so far (D229); the chips, each scaled by its own roll (D81); then the
 * caps. Server side, every time it is
 * needed; nothing is read back from the item but the spec.
 */
public final class SheetCalculator {
    private SheetCalculator() {
    }

    /** The sheet; a spec that does not validate still gets a sheet from what can be read, so callers validate first. */
    public static Sheet compute(WeaponSpec spec) {
        Pattern pattern = WeaponData.pattern(spec.pattern());
        Sheet sheet = pattern == null ? new Sheet() : new Sheet(pattern.base());
        sheet.improve(WeaponsConfig.tierMultiplier(spec.coreTier()));
        // a class may take only a share of the Damage its tier, parts and rolls add (D229). What a part's type or its metal takes
        // away is kept out of that sum and comes off whole afterwards (D258, D264), so a loss is never thinned by the gains beside it
        boolean shared = pattern != null && pattern.damageGrowth() < 1 && sheet.has(Stat.DAMAGE);
        double losses = 1;
        for (PartSpec part : spec.parts()) {
            Modifiers m = partModifiers(part);
            if (m.isEmpty()) continue;
            double before = sheet.get(Stat.DAMAGE), mult = WeaponsConfig.rarityPartMultiplier(part.rarity());
            Sheet after = m.apply(new Sheet(sheet));
            sheet.blendTowards(after, mult);
            if (!shared || !(before > 0)) continue;
            Modifiers gains = Modifiers.NONE;
            double loss = 1;
            for (Modifiers piece : pieces(part)) {
                double alone = damageWith(piece, before);
                if (alone < before) loss *= Math.max(0, 1 + (alone / before - 1) * mult);
                else gains = gains.plus(piece);
            }
            if (loss < 1) {
                sheet.set(Stat.DAMAGE, before + (damageWith(gains, before) - before) * mult);
                losses *= loss;
            }
        }
        sheet.improve(WeaponsConfig.rarityWeaponMultiplier(spec.roll()));
        if (shared) {
            double base = pattern.base().get(Stat.DAMAGE);
            double change = sheet.get(Stat.DAMAGE) - base;
            if (change > 0) sheet.set(Stat.DAMAGE, base + change * pattern.damageGrowth());
        }
        // a class's ceiling (D361): what its tier, parts and rolls give stops there; a part's loss then comes off whole, as it
        // does below the ceiling (D258), and the chips act on the result
        if (pattern != null && pattern.damageCap() > 0 && sheet.has(Stat.DAMAGE) && sheet.get(Stat.DAMAGE) > pattern.damageCap()) sheet.set(Stat.DAMAGE, pattern.damageCap());
        if (shared) sheet.set(Stat.DAMAGE, sheet.get(Stat.DAMAGE) * losses);
        // a class may hold more rounds for a stock of better metal (D347): whole rounds, one lot for each band above the first
        if (pattern != null && pattern.stockRounds() > 0 && sheet.has(Stat.CAPACITY)) {
            PartSpec stock = spec.part(PartKind.STOCK);
            WeaponMaterial metal = stock == null ? null : WeaponData.material(stock.material());
            if (metal != null && metal.band() > 1) sheet.set(Stat.CAPACITY, sheet.get(Stat.CAPACITY) + (metal.band() - 1) * pattern.stockRounds());
        }
        for (FittedChip chip : spec.augments()) {
            Augment a = WeaponData.augment(chip.augment());
            if (a == null || a.modifiers().isEmpty()) continue;
            Sheet after = a.modifiers().apply(new Sheet(sheet));
            sheet.blendTowards(after, WeaponsConfig.rarityPartMultiplier(chip.rarity()));
        }
        return clamp(sheet);
    }

    /** A part's changes in the two pieces a loss of Damage is looked for in: its type's, and its metal's (the band's and the metal's own). */
    public static java.util.List<Modifiers> pieces(PartSpec part) {
        PartType type = WeaponData.partType(part.type());
        WeaponMaterial material = WeaponData.material(part.material());
        return java.util.List.of(type == null ? Modifiers.NONE : type.modifiers(),
                material == null ? Modifiers.NONE : WeaponData.band(material.band()).forKind(part.kind()).plus(material.own(part.kind())));
    }

    private static double damageWith(Modifiers m, double damage) {
        return (damage + m.flatOf(Stat.DAMAGE)) * (1 + m.percentOf(Stat.DAMAGE) / 100.0);
    }

    /**
     * Whether a part's tooltip names its type's and its metal's Damage apart (D266): the type lowers Damage, the metal changes
     * it, and every class the type fits takes only a share of Damage gains, where the loss counts whole and one summed figure would mislead.
     */
    public static boolean damageShownApart(PartSpec part) {
        PartType type = WeaponData.partType(part.type());
        if (type == null || type.classes().isEmpty()) return false;
        for (net.minecraft.resources.ResourceLocation c : type.classes()) {
            Pattern p = WeaponData.pattern(c);
            if (p == null || p.damageGrowth() >= 1) return false;
        }
        java.util.List<Modifiers> pieces = pieces(part);
        return damageWith(pieces.get(0), 100) < 100 && damageWith(pieces.get(1), 100) != 100;
    }

    /** What one fitted part changes: its type's modifiers plus its material's for that kind (band defaults and own). */
    public static Modifiers partModifiers(PartSpec part) {
        Modifiers m = Modifiers.NONE;
        PartType type = WeaponData.partType(part.type());
        if (type != null) m = m.plus(type.modifiers());
        WeaponMaterial material = WeaponData.material(part.material());
        if (material != null) m = m.plus(WeaponData.band(material.band()).forKind(part.kind())).plus(material.own(part.kind()));
        return m;
    }

    /** No stat below zero; piercing and range under their caps. */
    public static Sheet clamp(Sheet sheet) {
        for (Stat s : Stat.values()) if (sheet.has(s) && sheet.get(s) < 0) sheet.set(s, 0);
        if (sheet.has(Stat.PIERCING)) sheet.set(Stat.PIERCING, Math.min(WeaponsConfig.PIERCING_CAP.get(), sheet.get(Stat.PIERCING)));
        if (sheet.has(Stat.RANGE)) sheet.set(Stat.RANGE, Math.min(WeaponsConfig.RANGE_CAP.get(), sheet.get(Stat.RANGE)));
        return sheet;
    }

    /** How many chips the weapon may carry: its core tier's slots, plus one for an S roll, never more than a tag holds. */
    public static int augmentSlots(WeaponSpec spec) {
        return Math.min(WeaponSpec.MAX_AUGMENTS, WeaponsConfig.tierAugmentSlots(spec.coreTier()) + (spec.roll() == Rarity.S && WeaponsConfig.S_EXTRA_AUGMENT_SLOT.get() ? 1 : 0));
    }
}
