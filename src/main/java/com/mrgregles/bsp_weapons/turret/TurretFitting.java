package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.mrgregles.bsp_weapons.turret.TurretAssembly.BARREL;
import static com.mrgregles.bsp_weapons.turret.TurretAssembly.BARRELS;
import static com.mrgregles.bsp_weapons.turret.TurretAssembly.PART_SLOTS;
import static com.mrgregles.bsp_weapons.turret.TurretAssembly.SECOND;
import static com.mrgregles.bsp_weapons.turret.TurretAssembly.SLOTS;

/**
 * Where a part goes when a player clicks it in the Turret Assembler's screen, and what it pushes out (D743). A first barrel goes
 * in the barrel's slot and a second of the same sort beside it; one of another sort takes the place of both, since barrels are
 * of one sort. The screen refuses here what BUILD would refuse for certain, so a player hears it as they choose; what counts is
 * still the server's own look at the slots.
 */
public final class TurretFitting {
    /** The build with the part in it, by {@link TurretAssembly} slot, and the slot it went to; or {@code why} it does not go. */
    public record Result(@Nullable PartSpec[] parts, int slot, @Nullable String why) {
    }

    private TurretFitting() {
    }

    /** {@code now} holds the fitted part of every slot, null where there is none, and is left as it is. */
    public static Result fit(TurretPattern pattern, PartSpec[] now, PartSpec part) {
        PartSpec[] to = Arrays.copyOf(now, SLOTS);
        int slot = -1;
        if (part.kind() == PartKind.TURRET_BARREL) {
            boolean bore = to[SECOND] != null && to[SECOND].kind() == PartKind.BORE;
            slot = BARREL;
            if (to[BARREL] != null && to[BARREL].type().equals(part.type())) {
                int free = -1;
                for (int i = pattern.barrels() - 1; i > 0; i--) if (i < BARRELS.length && to[BARRELS[i]] == null) free = BARRELS[i];
                if (free >= 0) slot = free;
                else if (!bore) return refuse((pattern.barrels() > 2 ? "Three" : "Two") + " barrels at most. Take one off to change it.");
            } else for (int s : BARRELS) if (s != BARREL && to[s] != null && to[s].kind() == PartKind.TURRET_BARREL && !to[s].type().equals(part.type())) to[s] = null;
        } else for (int s : PART_SLOTS) if (slot < 0 && TurretAssembly.takes(s, part.kind())) slot = s;
        if (slot < 0) return refuse("That is no part of a turret.");
        to[slot] = part;
        if (to[TurretAssembly.CHASSIS] == null) return refuse("Start with a chassis: it carries everything else.");
        for (String problem : TurretValidation.problems(new TurretSpec(pattern.id(), 1, list(to)))) if (!problem.equals(TurretValidation.NO_BARREL)) return refuse(problem);
        return new Result(to, slot, null);
    }

    private static Result refuse(String why) {
        return new Result(null, -1, why);
    }

    /** The fitted parts in the order the arms fit them. */
    public static List<PartSpec> list(PartSpec[] slots) {
        List<PartSpec> out = new ArrayList<>();
        for (int s : PART_SLOTS) if (slots[s] != null) out.add(slots[s]);
        return out;
    }
}
