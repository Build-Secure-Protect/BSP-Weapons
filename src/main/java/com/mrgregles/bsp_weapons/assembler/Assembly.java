package com.mrgregles.bsp_weapons.assembler;

import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.Catalyst;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Rolls;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The assembler's rules (D5, D17, D20, D21, D53, D54, D59), on an inventory and nothing else, so GameTests run them
 * without a player. Slots: 0 the engram, 1 the core, 2 to 5 the parts by kind (barrel, cell, grip, optic), 6 the roll
 * slot (a catalyst), 7 the finished weapon, 8 the stock. A warhead goes in the optic's slot: no weapon has both (D529).
 */
public final class Assembly {
    /** The two operations, as the action packet numbers them. */
    public static final int OP_ASSEMBLE = 0, OP_TAKE_APART = 1;
    /** What a click gets while the arms are still at work on the last operation. */
    public static final String BUSY = "The arms are at work.";
    /** Why a weapon is not taken apart while it is overheat-locked or reloading (D621): once it settles it is. */
    public static final String LOCKED = "Overheated: wait for it to cool.", RELOADING = "Reloading: wait for it to end.";
    /** Why nothing is done while an EMP has the machine stopped (D511). */
    public static final String STOPPED = "Stopped by an EMP.";
    /** What a click gets that names neither operation. */
    public static final String NO_SUCH_OPERATION = "No such operation.";
    public static final int ENGRAM = 0, CORE = 1, FIRST_PART = 2, ROLL = 6, OUTPUT = 7, STOCK = 8, SLOTS = 9;
    /** The slots that hold parts. The Stock's came later and stands after the output, so machines placed before it keep their items where they were (D197). */
    public static final int[] PART_SLOTS = {2, 3, 4, 5, STOCK};

    private Assembly() {
    }

    /** The slot a part of this kind goes in; the Core has its own slot, and a warhead the optic's. A turret's part goes in none, -1. */
    public static int slotFor(PartKind kind) {
        if (kind.turret()) return -1;
        return switch (kind) {
            case CORE -> CORE;
            case STOCK -> STOCK;
            case WARHEAD -> slotFor(PartKind.OPTIC);
            default -> FIRST_PART + kind.ordinal() - 1;
        };
    }

    /** The kind a part slot was first made for (the optic's slot also takes a warhead, see {@link #slotFor}), or null for a slot that holds no part. */
    public static PartKind kindOf(int slot) {
        if (slot == STOCK) return PartKind.STOCK;
        if (slot < FIRST_PART || slot >= ROLL) return null;
        return PartKind.values()[slot - FIRST_PART + 1];
    }

    /**
     * The kind a slot is named for, given the class of the weapon on the bench: the optic's slot is the WARHEAD slot for a
     * class that takes a warhead, and every other slot is named as {@link #kindOf} says. Null for a slot that holds no part.
     */
    @Nullable
    public static PartKind labelOf(int slot, @Nullable Pattern pattern) {
        PartKind kind = kindOf(slot);
        return kind == PartKind.OPTIC && pattern != null && pattern.slots().contains(PartKind.WARHEAD) ? PartKind.WARHEAD : kind;
    }

    /** The class on the bench: the Engram's, or with no Engram the class of the weapon in the output slot. */
    @Nullable
    public static Pattern benchPattern(IItemHandlerModifiable inv) {
        Pattern pattern = EngramItem.patternOf(inv.getStackInSlot(ENGRAM));
        if (pattern != null) return pattern;
        WeaponSpec out = WeaponItem.specOf(inv.getStackInSlot(OUTPUT));
        return out == null ? null : WeaponData.pattern(out.pattern());
    }

    /** What the inputs would make, whether or not it is complete: null only without an engram that names a known pattern. */
    @Nullable
    public static WeaponSpec preview(IItemHandlerModifiable inv) {
        Pattern pattern = EngramItem.patternOf(inv.getStackInSlot(ENGRAM));
        if (pattern == null) return null;
        ItemStack coreStack = inv.getStackInSlot(CORE);
        int tier = coreStack.getItem() instanceof CoreItem ? CoreItem.tierOf(coreStack) : 0;
        List<PartSpec> parts = new ArrayList<>();
        for (PartKind kind : pattern.slots()) {
            PartSpec p = PartItem.specOf(inv.getStackInSlot(slotFor(kind)));
            if (p != null && p.kind() == kind) parts.add(p);
        }
        return new WeaponSpec(pattern.id(), tier, parts, Rarity.NORMAL, List.of());
    }

    /** Why the inputs cannot be assembled right now, as one plain sentence, or null when they can. */
    @Nullable
    public static String cannotAssemble(IItemHandlerModifiable inv) {
        if (!(inv.getStackInSlot(ENGRAM).getItem() instanceof EngramItem)) return "Put an engram in the engram slot.";
        WeaponSpec spec = preview(inv);
        if (spec == null) return "That engram names no weapon this server knows.";
        if (!(inv.getStackInSlot(CORE).getItem() instanceof CoreItem)) return "The core slot is empty.";
        // one slot holds an optic or a warhead (D529): a part of the other kind left there is named as such, not as an empty slot
        Pattern pattern = WeaponData.pattern(spec.pattern());
        if (pattern != null) for (PartKind kind : pattern.slots()) {
            if (inv.getStackInSlot(slotFor(kind)).getItem() instanceof PartItem p && p.kind() != kind) return ("aeiou".indexOf(p.kind().id().charAt(0)) >= 0 ? "An " : "A ") + p.kind().id() + " is no " + kind.id() + ".";
        }
        List<String> problems = Validation.problems(spec);
        if (!problems.isEmpty()) return problems.get(0);
        if (!inv.getStackInSlot(OUTPUT).isEmpty()) return "Take the finished weapon out first.";
        return null;
    }

    /** Makes the weapon: the core and one of each part are used, the catalyst (if any) is used for the roll, the engram stays. It is as worn as its most worn part (D622), and empty if any part came out of a weapon (D625). */
    @Nullable
    public static String assemble(IItemHandlerModifiable inv, RandomSource random) {
        String why = cannotAssemble(inv);
        if (why != null) return why;
        WeaponSpec spec = preview(inv);
        Catalyst catalyst = CatalystItem.catalystOf(inv.getStackInSlot(ROLL));
        Rarity roll = Rolls.roll(random, catalyst);
        WeaponSpec made = new WeaponSpec(spec.pattern(), spec.coreTier(), spec.parts(), roll, spec.augments());
        WeaponItem item = ModItems.weapon(made.pattern());
        if (item == null) return "No weapon item exists for that engram yet.";
        int wear = 0;
        boolean used = false;
        for (PartSpec p : made.parts()) {
            wear = Math.max(wear, PartItem.wearOf(inv.getStackInSlot(slotFor(p.kind()))));
            used |= PartItem.usedOf(inv.getStackInSlot(slotFor(p.kind())));
        }
        inv.getStackInSlot(CORE).shrink(1);
        for (PartSpec p : made.parts()) inv.getStackInSlot(slotFor(p.kind())).shrink(1);
        if (catalyst != null) inv.getStackInSlot(ROLL).shrink(1);
        ItemStack weapon = item.of(made);
        // a weapon that loads rounds leaves empty, whatever the config says of a charge (D263): its rounds are items, made and carried
        if (!com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(weapon)) weapon.getOrCreateTag().putInt(com.mrgregles.bsp_weapons.weapon.Firing.CHARGE, 0);
        if (wear > 0) weapon.setDamageValue(damageFor(wear, weapon.getMaxDamage()));
        // a weapon's stored energy is lost when it is taken apart (D625): one built again from its parts leaves empty, whatever assembledFull says
        if (used && com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(weapon)) com.mrgregles.bsp_weapons.weapon.WeaponEnergy.setStored(weapon, 0);
        inv.setStackInSlot(OUTPUT, weapon);
        return null;
    }

    /** Why the weapon in the output cannot be taken apart at game time {@code now}, or null. */
    @Nullable
    public static String cannotTakeApart(IItemHandlerModifiable inv, long now) {
        WeaponSpec spec = WeaponItem.specOf(inv.getStackInSlot(OUTPUT));
        if (spec == null) return "Put a weapon in the output slot to take it apart.";
        if (!Validation.isValid(spec) || ModItems.weapon(spec.pattern()) != inv.getStackInSlot(OUTPUT).getItem()) return "Not one this server would make.";
        String settling = settling(inv.getStackInSlot(OUTPUT), now);
        if (settling != null) return settling;
        for (PartSpec p : spec.parts()) if (ModItems.part(p.type()) == null) return "No part item exists for '" + p.type() + "'.";
        if (CatalystItem.catalystOf(inv.getStackInSlot(ROLL)) == null) return "Put a catalyst in the roll slot.";
        if (!inv.getStackInSlot(CORE).isEmpty()) return "Empty the core slot first.";
        for (PartSpec p : spec.parts()) if (!inv.getStackInSlot(slotFor(p.kind())).isEmpty()) return "Empty the " + p.kind().id() + " slot first.";
        return null;
    }

    /**
     * Why a weapon is held back from being taken apart at game time {@code now}: overheat-locked or reloading (D621), or null.
     * A weapon from a world whose clock ran far ahead says so only for as long as its own lock or a reload could last
     * ({@code Firing.settleClock}), as it would when fired.
     */
    @Nullable
    public static String settling(ItemStack weapon, long now) {
        if (com.mrgregles.bsp_weapons.weapon.Firing.locked(weapon, now)) return LOCKED;
        if (com.mrgregles.bsp_weapons.weapon.Firing.reloading(weapon, now)) return RELOADING;
        return null;
    }

    /**
     * Takes the weapon apart at game time {@code now}: the catalyst is used, the core and parts come back with their own rolls,
     * each part carrying the weapon's wear (D622), and the weapon's roll and stored energy are lost (D53, D625). The machine
     * gives back the rounds that were loaded ({@link #loadedRounds}) and the chips that were fitted ({@link #fittedChips}, D623).
     */
    @Nullable
    public static String takeApart(IItemHandlerModifiable inv, long now) {
        com.mrgregles.bsp_weapons.weapon.Firing.settleClock(inv.getStackInSlot(OUTPUT), now); // a stamp from a clock far ahead is brought back, as a shot would
        String why = cannotTakeApart(inv, now);
        if (why != null) return why;
        WeaponSpec spec = WeaponItem.specOf(inv.getStackInSlot(OUTPUT));
        int wear = wearOf(inv.getStackInSlot(OUTPUT));
        inv.getStackInSlot(ROLL).shrink(1);
        inv.setStackInSlot(CORE, ModItems.WEAPON_CORE.get().of(spec.coreTier()));
        for (PartSpec p : spec.parts()) {
            PartItem part = ModItems.part(p.type());
            if (part != null) inv.setStackInSlot(slotFor(p.kind()), part.takenOut(p.material(), p.rarity(), wear));
        }
        inv.setStackInSlot(OUTPUT, ItemStack.EMPTY);
        return null;
    }

    /** The rounds loaded in a weapon, as the items they are: what taking it apart gives back (D263). Empty for an energy weapon or an empty magazine. */
    public static ItemStack loadedRounds(ItemStack weapon) {
        if (WeaponItem.specOf(weapon) == null || com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(weapon)) return ItemStack.EMPTY;
        int rounds = com.mrgregles.bsp_weapons.weapon.Firing.charge(weapon);
        return rounds <= 0 ? ItemStack.EMPTY : new ItemStack(com.mrgregles.bsp_weapons.weapon.Firing.roundOf(weapon), rounds);
    }

    /** What taking a weapon apart loses (D626): always its roll; the enchantments it holds that are no curse, unless taken off first at the Enhancer (D624); its stored energy (D625). */
    public record Losses(int enchantments, int energy) {
    }

    /** What taking this weapon apart would lose, or null for a stack that is no weapon. */
    @Nullable
    public static Losses losses(ItemStack weapon) {
        if (WeaponItem.specOf(weapon) == null) return null;
        int enchantments = 0;
        for (var e : net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(weapon).keySet()) if (!e.isCurse()) enchantments++;
        int energy = com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(weapon) ? Math.max(0, com.mrgregles.bsp_weapons.weapon.WeaponEnergy.stored(weapon)) : 0;
        return new Losses(enchantments, energy);
    }

    /** The chips fitted in a weapon, each as the chip item it was, with its own roll and points left (D623); a chip with no points left is gone, as it is from a weapon. */
    public static List<ItemStack> fittedChips(ItemStack weapon) {
        WeaponSpec spec = WeaponItem.specOf(weapon);
        List<ItemStack> chips = new ArrayList<>();
        if (spec != null) for (com.mrgregles.bsp_weapons.parts.FittedChip c : spec.augments()) if (!c.burntOut()) {
            // no more points than the augment's own data gives a chip, whatever the weapon's tag claims
            com.mrgregles.bsp_weapons.parts.Augment a = WeaponData.augment(c.augment());
            chips.add(ModItems.AUGMENT_CHIP.get().of(c.augment(), c.rarity(), a == null ? c.durability() : Math.min(c.durability(), a.durability())));
        }
        return chips;
    }

    /**
     * How worn a weapon is, as a part carries it (D622): the share of its working life used, in {@link PartItem#WEAR_SCALE}ths,
     * rounded up. A weapon stops firing a point short of its durability, so its working life is one less than that, and a
     * weapon that no longer fires is worn out (one of a single point, which never fires, has no life to wear). Rounding up, and {@link #damageFor} rounding up again, taking a weapon apart
     * and building it again never mends it, whatever its new roll makes its durability.
     */
    public static int wearOf(ItemStack weapon) {
        int max = weapon.getMaxDamage();
        if (max <= 0) return 0;
        long life = max - 1L;
        if (life <= 0) return 0; // a weapon of one point never fires, used or not: it has no working life to wear
        long damage = Math.max(0, Math.min(life, weapon.getDamageValue()));
        return (int) ((damage * PartItem.WEAR_SCALE + life - 1) / life);
    }

    /** The damage a weapon of durability {@code max} is built with from parts this worn ({@link #wearOf}): never more than leaves it unable to fire. */
    public static int damageFor(int wear, int max) {
        if (max <= 0) return 0;
        long life = max - 1L, w = Math.max(0, Math.min(PartItem.WEAR_SCALE, wear));
        return (int) Math.min(life, (w * life + PartItem.WEAR_SCALE - 1) / PartItem.WEAR_SCALE);
    }

    /**
     * The damage of a weapon whose durability goes from {@code from} to {@code to}: the same share of its working life used,
     * rounded up, so a change never mends it, and a weapon worn out stays worn out. A weapon that had no working life (a
     * durability of one or none), or has none now, keeps the damage it had, so passing through one never mends it either.
     */
    public static int rescaled(int damage, int from, int to) {
        if (from <= 1 || to <= 1 || damage <= 0) return damage;
        long was = from - 1L, now = to - 1L, d = Math.min(was, damage);
        return (int) Math.min(now, (d * now + was - 1) / was);
    }

    /** Whether the weapon the engram in the machine names has a slot of this kind; with no engram, or one of an unknown weapon, none. */
    public static boolean takes(IItemHandlerModifiable inv, PartKind kind) {
        Pattern pattern = EngramItem.patternOf(inv.getStackInSlot(ENGRAM));
        return pattern != null && pattern.slots().contains(kind);
    }

    /** Whether the Stock slot is offered: the engram's weapon has a stock, or something still lies in the slot to be taken out (D197). */
    public static boolean stockOffered(IItemHandlerModifiable inv) {
        return takes(inv, PartKind.STOCK) || !inv.getStackInSlot(STOCK).isEmpty();
    }

    /** Whether a stack may go in a slot by hand, the menu's rule. No hopper or pipe reaches any slot (D620): a weapon in the output is put there by a player or made there. */
    public static boolean fits(int slot, ItemStack stack) {
        if (com.mrgregles.bsp_weapons.compat.BspCore.isKit(stack)) return false; // D693
        if (slot == ENGRAM) return stack.getItem() instanceof EngramItem;
        if (slot == CORE) return stack.getItem() instanceof CoreItem;
        if (slot == ROLL) return stack.getItem() instanceof CatalystItem;
        if (slot == OUTPUT) return stack.getItem() instanceof WeaponItem;
        return kindOf(slot) != null && stack.getItem() instanceof PartItem p && p.kind() != PartKind.CORE && slotFor(p.kind()) == slot;
    }

    /** The data the catalyst in the roll slot stands for, for the screen's odds line. */
    @Nullable
    public static Catalyst rollCatalyst(IItemHandlerModifiable inv) {
        return CatalystItem.catalystOf(inv.getStackInSlot(ROLL));
    }

    static boolean hasData() {
        return !WeaponData.patterns().isEmpty();
    }
}
