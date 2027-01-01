package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.Modifiers;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;

import java.util.List;

/**
 * Works a turret's figures out from its build (D727 to D736): the pattern's base; its barrels, two of them counting as their mean;
 * then each other part in a fixed order, its type's and its metal's change taken together. A part's roll makes what the part
 * improves better and leaves what it costs alone. The Core multiplies damage by the tier's figure for every weapon, and
 * health and shield by the pattern's own; it changes neither the fire rate nor the turning. The caps come last.
 */
public final class TurretCalculator {
    /** The parts after the barrels, in the order they act: the chassis brings the health the armour's metal adds to. */
    private static final PartKind[] ORDER = {PartKind.BORE, PartKind.LENS, PartKind.CHASSIS, PartKind.ARMOUR, PartKind.SHIELD, PartKind.FEED, PartKind.COOLANT, PartKind.DRIVE, PartKind.SENSOR};
    /** The most of a hit armour can take, in per cent, whatever a datapack says. */
    public static final double MOST_ARMOUR = 80;

    private TurretCalculator() {
    }

    /** The figures; a build that does not validate still gets some from what can be read, so callers validate first. */
    public static TurretSheet compute(TurretSpec spec) {
        TurretPattern pattern = WeaponData.turret(spec.pattern());
        Sheet base = pattern == null ? new Sheet() : pattern.base();
        List<PartSpec> barrels = spec.all(PartKind.TURRET_BARREL);
        Sheet sheet = new Sheet(base);
        Sheet plain = new Sheet(base); // the same build in the plainest metal at a Normal roll with a Tier I Core, which the damage cap is counted from
        if (!barrels.isEmpty()) {
            sheet = mean(base, barrels, false);
            plain = mean(base, barrels, true);
        }
        for (PartKind kind : ORDER) {
            PartSpec p = spec.part(kind);
            if (p == null) continue;
            fit(sheet, p);
            typeOf(p).apply(plain);
        }
        double tier = WeaponsConfig.tierMultiplier(spec.coreTier()), tough = pattern == null ? 1 : pattern.toughness(spec.coreTier());
        sheet.set(Stat.DAMAGE, sheet.get(Stat.DAMAGE) * tier);
        sheet.set(Stat.HEALTH, sheet.get(Stat.HEALTH) * tough);
        sheet.set(Stat.SHIELD, sheet.get(Stat.SHIELD) * tough);
        TurretTraits first = barrels.isEmpty() ? null : traits(barrels.get(0));
        if (first != null && sheet.has(Stat.FIRE_RATE)) sheet.set(Stat.FIRE_RATE, sheet.get(Stat.FIRE_RATE) / (1 + first.slows() * (barrels.size() - 1)));
        for (Stat s : Stat.values()) if (sheet.has(s) && !(sheet.get(s) >= 0)) sheet.set(s, 0);
        if (pattern != null) {
            sheet.set(Stat.DAMAGE, Math.min(sheet.get(Stat.DAMAGE), Math.max(0, plain.get(Stat.DAMAGE)) * pattern.damageCap()));
            sheet.set(Stat.RANGE, Math.min(sheet.get(Stat.RANGE), pattern.rangeCap()));
        }
        sheet.set(Stat.PIERCING, Math.min(WeaponsConfig.PIERCING_CAP.get(), sheet.get(Stat.PIERCING)));
        sheet.set(Stat.ARMOUR, Math.min(MOST_ARMOUR, sheet.get(Stat.ARMOUR)));

        int energy = 0, rounds = 0, uses = 1;
        for (PartSpec b : barrels) {
            TurretTraits t = traits(b);
            if (t == null) continue;
            energy += t.energy();
            rounds += t.rounds();
        }
        TurretTraits bore = traits(spec.part(PartKind.BORE)), chassis = traits(spec.part(PartKind.CHASSIS)), shield = traits(spec.part(PartKind.SHIELD));
        if (bore != null) uses = bore.uses();
        boolean circle = false;
        for (PartSpec p : spec.parts()) {
            TurretTraits t = traits(p);
            circle |= t != null && t.fullCircle();
        }
        return new TurretSheet(sheet, barrels.size(), energy * uses, rounds * uses, weight(spec), chassis == null ? 0 : chassis.carries(), shield == null ? 0 : shield.arc(), circle);
    }

    /** What the parts weigh together; the chassis carries it and weighs nothing itself. */
    public static int weight(TurretSpec spec) {
        int sum = 0;
        for (PartSpec p : spec.parts()) {
            TurretTraits t = traits(p);
            if (t != null) sum += t.weight();
        }
        return sum;
    }

    /** A part's turret figures, or null for no part or one that is no turret's. */
    @javax.annotation.Nullable
    static TurretTraits traits(@javax.annotation.Nullable PartSpec p) {
        PartType type = p == null ? null : WeaponData.partType(p.type());
        return type == null ? null : type.turret();
    }

    private static Modifiers typeOf(PartSpec p) {
        PartType type = WeaponData.partType(p.type());
        return type == null ? Modifiers.NONE : type.modifiers();
    }

    private static Sheet mean(Sheet base, List<PartSpec> barrels, boolean plain) {
        Sheet out = new Sheet(base);
        for (int i = 0; i < barrels.size(); i++) {
            Sheet one = new Sheet(base);
            if (plain) typeOf(barrels.get(i)).apply(one);
            else fit(one, barrels.get(i));
            out = i == 0 ? one : out.blendTowards(one, 1.0 / (i + 1));
        }
        return out;
    }

    /** One part's change to the sheet: the whole of what it costs, and what it improves multiplied by its roll. */
    private static void fit(Sheet sheet, PartSpec p) {
        Sheet after = SheetCalculator.partModifiers(p).apply(new Sheet(sheet));
        double roll = WeaponsConfig.rarityPartMultiplier(p.rarity());
        for (Stat s : Stat.values()) {
            if (!after.has(s)) continue;
            double was = sheet.get(s), change = after.get(s) - was;
            boolean better = s.lowerIsBetter ? change < 0 : change > 0;
            sheet.set(s, was + change * (better ? roll : 1));
        }
    }
}
