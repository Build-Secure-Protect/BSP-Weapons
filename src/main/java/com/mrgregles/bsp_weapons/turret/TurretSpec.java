package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything a turret remembers of its build: its pattern, its Core's tier and its parts, a second barrel being a second part of
 * the barrel kind. Its figures are never stored: {@link TurretCalculator} works them out on the server from this each time.
 */
public record TurretSpec(ResourceLocation pattern, int coreTier, List<PartSpec> parts) {
    public static final String TAG = "BspTurret";
    public static final int MAX_PARTS = 16;

    public TurretSpec {
        parts = List.copyOf(parts);
    }

    /** The first fitted part of a kind, or null. */
    @javax.annotation.Nullable
    public PartSpec part(PartKind kind) {
        for (PartSpec p : parts) if (p.kind() == kind) return p;
        return null;
    }

    /** Every fitted part of a kind, in order. */
    public List<PartSpec> all(PartKind kind) {
        return parts.stream().filter(p -> p.kind() == kind).toList();
    }

    public CompoundTag toTag() {
        CompoundTag t = new CompoundTag();
        t.putString("Pattern", pattern.toString());
        t.putInt("Core", coreTier);
        ListTag ps = new ListTag();
        for (PartSpec p : parts) ps.add(p.toTag());
        t.put("Parts", ps);
        return t;
    }

    /** Reads a turret; the list is capped so a forged tag cannot carry thousands of entries. Unknown ids are left for validation. */
    public static TurretSpec fromTag(CompoundTag t) {
        ResourceLocation pattern = ResourceLocation.tryParse(t.getString("Pattern"));
        List<PartSpec> parts = new ArrayList<>();
        ListTag ps = t.getList("Parts", Tag.TAG_COMPOUND);
        // one more than the most is kept, so a build over the most is seen as such and refused rather than cut down to one that passes
        for (int i = 0; i < Math.min(ps.size(), MAX_PARTS + 1); i++) parts.add(PartSpec.fromTag(ps.getCompound(i)));
        return new TurretSpec(pattern == null || t.getString("Pattern").isEmpty() ? new ResourceLocation(BspWeapons.MODID, "unknown") : pattern, t.getInt("Core"), parts);
    }
}
