package com.mrgregles.bsp_weapons.assembler;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A weapon planned on the assembler's PLAN tab (D19, D174 to D182): a pattern, a Core tier, one roll for the whole plan
 * and a type and material for each of the pattern's slots, any of them left empty. It holds no items and spends none; its
 * sheet is worked out by the same {@link SheetCalculator} as a real weapon's, and a choice the server's data does not
 * allow (a type of another kind or class, a material that cannot be made into that part) is not taken.
 */
public final class Plan {
    private ResourceLocation pattern;
    private int tier = 1;
    private Rarity roll = Rarity.NORMAL;
    private final EnumMap<PartKind, PartSpec> parts = new EnumMap<>(PartKind.class);

    public Plan(ResourceLocation pattern) {
        this.pattern = pattern;
    }

    /** An empty plan for the Laser Pistol, the first weapon, or for the first pattern by name on a server whose data has no pistol; null when it knows none. */
    @Nullable
    public static Plan empty() {
        ResourceLocation pistol = new ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "laser_pistol");
        if (WeaponData.patterns().containsKey(pistol)) return new Plan(pistol);
        return WeaponData.patterns().keySet().stream().min(Comparator.comparing(ResourceLocation::toString)).map(Plan::new).orElse(null);
    }

    /**
     * A plan of what stands in the assembler (D176): the finished weapon in the output with its roll, else the engram's
     * pattern with the Core's tier and the parts in the slots, empty slots left empty; with no engram, an empty plan.
     */
    @Nullable
    public static Plan from(IItemHandlerModifiable inv) {
        WeaponSpec spec = WeaponItem.specOf(inv.getStackInSlot(Assembly.OUTPUT));
        if (spec == null) spec = Assembly.preview(inv);
        if (spec == null || WeaponData.pattern(spec.pattern()) == null) return empty();
        Plan plan = new Plan(spec.pattern());
        plan.tier(spec.coreTier());
        plan.roll = spec.roll();
        for (PartSpec p : spec.parts()) if (plan.takes(p.kind(), p.type(), p.material())) plan.parts.put(p.kind(), p);
        return plan;
    }

    /** The same plan again, to try a change on without touching this one. */
    public Plan copy() {
        Plan c = new Plan(pattern);
        c.tier = tier;
        c.roll = roll;
        c.parts.putAll(parts);
        return c;
    }

    public ResourceLocation pattern() {
        return pattern;
    }

    public int tier() {
        return tier;
    }

    public Rarity roll() {
        return roll;
    }

    /** The slots the plan's pattern has, in its order; none for a pattern the server no longer knows. */
    public List<PartKind> slots() {
        Pattern p = WeaponData.pattern(pattern);
        return p == null ? List.of() : p.slots();
    }

    @Nullable
    public PartSpec part(PartKind kind) {
        return parts.get(kind);
    }

    /** Another pattern: parts whose slot or type it does not take are dropped. */
    public void pattern(ResourceLocation id) {
        if (WeaponData.pattern(id) == null) return;
        pattern = id;
        parts.values().removeIf(p -> !takes(p.kind(), p.type(), p.material()));
    }

    public void tier(int tier) {
        this.tier = Math.max(1, Math.min(WeaponsConfig.tiers(), tier));
    }

    public void roll(Rarity roll) {
        this.roll = roll;
    }

    /** Chooses a slot's type; a slot that was empty takes the first material allowed for it. */
    public boolean type(PartKind kind, ResourceLocation type) {
        PartSpec now = parts.get(kind);
        ResourceLocation material = now != null ? now.material() : materialsFor(kind).stream().findFirst().map(WeaponMaterial::id).orElse(null);
        if (material == null || !takes(kind, type, material)) return false;
        parts.put(kind, new PartSpec(kind, type, material, roll));
        return true;
    }

    /** Chooses a slot's material; a slot that was empty takes the first type that fits it. */
    public boolean material(PartKind kind, ResourceLocation material) {
        PartSpec now = parts.get(kind);
        ResourceLocation type = now != null ? now.type() : typesFor(pattern, kind).stream().findFirst().map(PartType::id).orElse(null);
        if (type == null || !takes(kind, type, material)) return false;
        parts.put(kind, new PartSpec(kind, type, material, roll));
        return true;
    }

    public void clear(PartKind kind) {
        parts.remove(kind);
    }

    private boolean takes(PartKind kind, ResourceLocation type, ResourceLocation material) {
        PartType t = WeaponData.partType(type);
        WeaponMaterial m = WeaponData.material(material);
        Pattern p = WeaponData.pattern(pattern);
        return slots().contains(kind) && t != null && t.kind() == kind && p != null && t.fits(p) && m != null && m.allows(kind);
    }

    /** The plan as a weapon: every part and the weapon itself at the plan's one roll (D178), no chips (D181). */
    public WeaponSpec spec() {
        List<PartSpec> list = new ArrayList<>();
        for (PartKind kind : slots()) {
            PartSpec p = parts.get(kind);
            if (p != null) list.add(new PartSpec(kind, p.type(), p.material(), roll));
        }
        return new WeaponSpec(pattern, tier, list, roll, List.of());
    }

    public Sheet sheet() {
        return SheetCalculator.compute(spec());
    }

    /** Why the plan is not a whole weapon yet, as one sentence, or null. */
    @Nullable
    public String problem() {
        List<String> problems = Validation.problems(spec());
        return problems.isEmpty() ? null : problems.get(0);
    }

    /** What the Weapon Fabricator needs for the planned parts (D182): each material and how many ingots or gems of it, in slot order. */
    public Map<ResourceLocation, Integer> needs() {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        for (PartKind kind : slots()) {
            PartSpec p = parts.get(kind);
            PartType t = p == null ? null : WeaponData.partType(p.type());
            if (t != null) out.merge(p.material(), t.cost(), Integer::sum);
        }
        return out;
    }

    /** The part types a slot of this pattern may take, by id. */
    public static List<PartType> typesFor(ResourceLocation pattern, PartKind kind) {
        List<PartType> out = new ArrayList<>();
        Pattern p = WeaponData.pattern(pattern);
        for (PartType t : WeaponData.partTypes().values()) if (t.kind() == kind && (p == null ? t.allowedOn(pattern) : t.fits(p))) out.add(t);
        out.sort(Comparator.comparing(t -> t.id().toString()));
        return out;
    }

    /** The materials a part of this kind can be made of on this server, lowest band first (D179). */
    public static List<WeaponMaterial> materialsFor(PartKind kind) {
        List<WeaponMaterial> out = new ArrayList<>(Fabricating.materialsFor(kind));
        out.sort(Comparator.comparingInt(WeaponMaterial::band).thenComparing(m -> m.id().toString()));
        return out;
    }
}
