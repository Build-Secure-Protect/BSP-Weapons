package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.TurretEngramItem;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Turret Assembler's rules (D742 to D749), on an inventory and nothing else, so GameTests run them without a player.
 * Slots: 0 the Engram, 1 the Core, 2 the chassis, 3 the barrel, 4 a second barrel or the Siege Bore, then the Feed, the Drive,
 * the Sensor, the armour and the shield, 10 the finished turret, and for a Siege turret alone 11 a third barrel and 12 a Cutting Lens.
 */
public final class TurretAssembly {
    public static final int ENGRAM = 0, CORE = 1, CHASSIS = 2, BARREL = 3, SECOND = 4, FEED = 5, DRIVE = 6, SENSOR = 7, ARMOUR = 8, SHIELD = 9, OUTPUT = 10, THIRD = 11, LENS = 12, SLOTS = 13;
    /** The slots that hold parts, in the order the arms fit them. */
    public static final int[] PART_SLOTS = {CHASSIS, BARREL, SECOND, THIRD, LENS, FEED, DRIVE, SENSOR, ARMOUR, SHIELD};
    /** The slots a turret's barrels go in, the first one first. */
    static final int[] BARRELS = {BARREL, SECOND, THIRD};
    public static final int OP_BUILD = 0, OP_TAKE_APART = 1;

    private TurretAssembly() {
    }

    /** Whether a slot is one a part goes in. */
    public static boolean partSlot(int slot) {
        return slot >= CHASSIS && slot <= SHIELD || siege(slot);
    }

    /** Whether a slot is one only a turret of three barrels has. */
    public static boolean siege(int slot) {
        return slot == THIRD || slot == LENS;
    }

    /** Whether the slots of a turret of three barrels are there to use: its Engram names one. */
    public static boolean siege(IItemHandler inv) {
        TurretPattern named = inv.getStackInSlot(ENGRAM).getItem() instanceof TurretEngramItem e ? WeaponData.turret(e.turret()) : null;
        return named != null && named.barrels() > 2;
    }

    /** Whether a part of this kind goes in this slot. */
    public static boolean takes(int slot, PartKind kind) {
        return switch (slot) {
            case CHASSIS -> kind == PartKind.CHASSIS;
            case BARREL -> kind == PartKind.TURRET_BARREL;
            case SECOND -> kind == PartKind.TURRET_BARREL || kind == PartKind.BORE;
            case THIRD -> kind == PartKind.TURRET_BARREL;
            case LENS -> kind == PartKind.LENS;
            case FEED -> kind == PartKind.FEED || kind == PartKind.COOLANT;
            case DRIVE -> kind == PartKind.DRIVE;
            case SENSOR -> kind == PartKind.SENSOR;
            case ARMOUR -> kind == PartKind.ARMOUR;
            case SHIELD -> kind == PartKind.SHIELD;
            default -> false;
        };
    }

    /** Whether a stack may go in a slot, the menu's rule. Raid kit gear stays out (D693), and no pipe or hopper reaches any slot, as on the Weapon Assembler (D620). */
    public static boolean fits(int slot, ItemStack stack) {
        if (stack.isEmpty() || BspCore.isKit(stack)) return false;
        if (slot == ENGRAM) return stack.getItem() instanceof TurretEngramItem;
        if (slot == CORE) return stack.getItem() instanceof CoreItem;
        if (slot == OUTPUT) return stack.getItem() instanceof TurretItem;
        return stack.getItem() instanceof PartItem p && takes(slot, p.kind());
    }

    /** The parts in the slots, in the order the arms fit them. */
    public static List<PartSpec> parts(IItemHandler inv) {
        List<PartSpec> parts = new ArrayList<>();
        for (int slot : PART_SLOTS) {
            PartSpec p = PartItem.specOf(inv.getStackInSlot(slot));
            if (p != null && takes(slot, p.kind())) parts.add(p);
        }
        return parts;
    }

    /** What the slots would make, complete or not; null without an Engram that names a turret this server knows. */
    @Nullable
    public static TurretSpec preview(IItemHandler inv) {
        if (!(inv.getStackInSlot(ENGRAM).getItem() instanceof TurretEngramItem engram) || WeaponData.turret(engram.turret()) == null) return null;
        ItemStack core = inv.getStackInSlot(CORE);
        return new TurretSpec(engram.turret(), core.getItem() instanceof CoreItem ? CoreItem.tierOf(core) : 0, parts(inv));
    }

    /** The Forge Energy a build of this many parts draws (D749). */
    public static int charge(int parts) {
        return (int) Math.min(Integer.MAX_VALUE, (long) Math.max(0, parts) * WeaponsConfig.TURRET_CHARGE_PER_PART.get());
    }

    /** The ticks the arms work on this many parts. */
    public static int ticks(int parts) {
        return Math.max(1, Math.max(1, parts) * WeaponsConfig.TURRET_TICKS_PER_PART.get());
    }

    /** Why the slots cannot be built into a turret with this much energy stored, or null when they can. */
    @Nullable
    public static Component cannotBuild(IItemHandler inv, int stored) {
        if (!(inv.getStackInSlot(ENGRAM).getItem() instanceof TurretEngramItem)) return cannot("no_engram");
        TurretSpec spec = preview(inv);
        if (spec == null || ModItems.turret(spec.pattern()) == null) return cannot("unknown_engram");
        if (!inv.getStackInSlot(OUTPUT).isEmpty()) return cannot("out_full");
        if (spec.part(PartKind.CHASSIS) == null) return cannot("no_chassis");
        if (spec.part(PartKind.TURRET_BARREL) == null) return cannot("no_barrel");
        if (!(inv.getStackInSlot(CORE).getItem() instanceof CoreItem)) return cannot("no_core");
        List<String> problems = TurretValidation.problems(spec);
        if (!problems.isEmpty()) return Component.literal(problems.get(0));
        int charge = charge(spec.parts().size());
        return stored < charge ? cannot("no_charge", String.format(java.util.Locale.ROOT, "%,d", charge)) : null;
    }

    /** Why the turret in OUT cannot be taken apart, or null when it can: it is free, and every slot it fills must be empty (D747). */
    @Nullable
    public static Component cannotTakeApart(IItemHandler inv) {
        ItemStack stack = inv.getStackInSlot(OUTPUT);
        TurretSpec spec = TurretItem.specOf(stack);
        if (spec == null) return cannot("no_turret");
        if (!TurretValidation.isValid(spec) || ModItems.turret(spec.pattern()) != stack.getItem()) return cannot("not_ours");
        for (PartSpec p : spec.parts()) if (ModItems.part(p.type()) == null) return cannot("not_ours");
        if (!inv.getStackInSlot(CORE).isEmpty()) return cannot("slots_full");
        for (int slot : PART_SLOTS) if (!inv.getStackInSlot(slot).isEmpty()) return cannot("slots_full");
        return null;
    }

    /** Takes the Core and the parts out of the slots for a build: the turret they make. The Engram stays. Ask {@link #cannotBuild} first. */
    public static TurretSpec take(IItemHandlerModifiable inv) {
        TurretSpec spec = preview(inv);
        inv.getStackInSlot(CORE).shrink(1);
        inv.setStackInSlot(CORE, inv.getStackInSlot(CORE));
        for (int slot : PART_SLOTS) {
            ItemStack left = inv.getStackInSlot(slot);
            left.shrink(1);
            inv.setStackInSlot(slot, left);
        }
        return spec;
    }

    /** A turret's damage as its chassis carries it, in ten-thousandths and rounded up, so that taking one apart never mends it. */
    public static int wearOf(ItemStack turret) {
        return (int) Math.ceil(TurretItem.hurtOf(turret) * PartItem.WEAR_SCALE - 1e-9);
    }

    /** Puts a turret's Core and parts back in their slots, each part with its own roll, and the turret's damage with its chassis, as a weapon's wear goes with its parts. */
    public static void giveBack(IItemHandlerModifiable inv, TurretSpec spec, int wear) {
        inv.setStackInSlot(CORE, ModItems.WEAPON_CORE.get().of(spec.coreTier()));
        boolean[] filled = new boolean[SLOTS];
        for (PartSpec p : spec.parts()) {
            PartItem item = ModItems.part(p.type());
            if (item == null) continue;
            int slot = -1;
            for (int s : PART_SLOTS) if (slot < 0 && takes(s, p.kind()) && !filled[s]) slot = s;
            if (slot < 0) continue;
            filled[slot] = true;
            inv.setStackInSlot(slot, item.of(p.material(), p.rarity(), p.kind() == PartKind.CHASSIS ? wear : 0));
        }
    }

    /** A turret's Core and parts as items: what a machine broken at work drops. */
    public static List<ItemStack> pieces(TurretSpec spec, int wear) {
        List<ItemStack> out = new ArrayList<>();
        out.add(ModItems.WEAPON_CORE.get().of(spec.coreTier()));
        for (PartSpec p : spec.parts()) {
            PartItem item = ModItems.part(p.type());
            if (item != null) out.add(item.of(p.material(), p.rarity(), p.kind() == PartKind.CHASSIS ? wear : 0));
        }
        return out;
    }

    public static Component cannot(String why, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".turret_assembler." + why, args);
    }
}
