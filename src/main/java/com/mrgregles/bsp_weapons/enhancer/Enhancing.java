package com.mrgregles.bsp_weapons.enhancer;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.Tags;
import net.minecraftforge.items.IItemHandlerModifiable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Weapon Enhancer's operations on its inventory and charge (D75, D80, D88; R21, R23), with no block, player or
 * screen, so GameTests run them as they are. Slots: 0 the weapon, 1 the chip going in or coming out, 2 a Core for an
 * upgrade, 3 an ingot or gem for a repair, 4 a Book an enchantment is taken into (D628). The chips themselves live on the weapon; a socket number counts them in
 * fitting order. The rules of what may be fitted are {@link Enhancement}'s; this class moves items and charge.
 */
public final class Enhancing {
    public static final int WEAPON = 0, CHIP_IN = 1, CORE = 2, REPAIR = 3, BOOK = 4, SLOTS = 5;
    /** The operations, as the action packet names them. */
    public static final int FIT = 0, REMOVE = 1, SWAP = 2, OP_UPGRADE = 3, OP_REPAIR = 4, OP_EXTRACT = 5;

    /** What an operation left behind: whether it ran, and a message (a refusal when it did not, a notice such as a burnt-out chip when it did). */
    public record Report(boolean ok, @Nullable Component message) {
        static Report refused(Component why) {
            return new Report(false, why);
        }
    }

    private Enhancing() {
    }

    /** What each slot takes by hand: a weapon, a chip, a Core, an ingot, a gem or any weapon material, a plain Book (an Enchanted Book only comes out of BOOK, R2). */
    public static boolean fits(int slot, ItemStack stack) {
        if (com.mrgregles.bsp_weapons.compat.BspCore.isKit(stack)) return false; // D693
        return switch (slot) {
            case WEAPON -> stack.getItem() instanceof WeaponItem;
            case CHIP_IN -> stack.getItem() instanceof AugmentChipItem;
            case CORE -> stack.getItem() instanceof CoreItem;
            case REPAIR -> stack.is(Tags.Items.INGOTS) || stack.is(Tags.Items.GEMS) || com.mrgregles.bsp_weapons.fabricator.Fabricating.materialOf(stack) != null; // many mods' ingots are in their own forge:ingots/ tag alone (D660)
            case BOOK -> stack.is(net.minecraft.world.item.Items.BOOK);
            default -> false;
        };
    }

    /** The weapon in the machine as a spec, or null when the slot is empty or holds something that is no weapon. */
    @Nullable
    public static WeaponSpec weapon(IItemHandlerModifiable inv) {
        return WeaponItem.specOf(inv.getStackInSlot(WEAPON));
    }

    /** The charge a fit or a swap burns. */
    public static int fitCost() {
        return WeaponsConfig.FIT_CHARGE.get();
    }

    public static int upgradeCost() {
        return WeaponsConfig.UPGRADE_CHARGE.get();
    }

    public static int repairCost() {
        return WeaponsConfig.REPAIR_CHARGE.get();
    }

    /** The durability one ingot or gem restores: the config's share of the weapon's whole, at least a point. */
    public static int repairStep(ItemStack weapon) {
        return Math.max(1, (int) Math.round(weapon.getMaxDamage() * WeaponsConfig.REPAIR_SHARE.get()));
    }

    /** How many of the ingots or gems in REPAIR one repair takes: whole ones, as many as the wear asks for and no more than are there (D662). */
    public static int repairTakes(IItemHandlerModifiable inv) {
        ItemStack gun = inv.getStackInSlot(WEAPON);
        if (weapon(inv) == null || gun.getDamageValue() <= 0) return 0;
        int step = repairStep(gun);
        return Math.min(inv.getStackInSlot(REPAIR).getCount(), (gun.getDamageValue() + step - 1) / step);
    }

    /** What REPAIR will spend, said before the click (D662): the ingots or gems under {@code name}, the charge, and each fitted chip's point where there are chips. */
    public static Component repairLine(String name, IItemHandlerModifiable inv) {
        WeaponSpec spec = weapon(inv);
        boolean chips = spec != null && !spec.augments().isEmpty();
        return Component.translatable(chips ? "gui." + BspWeapons.MODID + ".enhancer.repair_line_chips" : "gui." + BspWeapons.MODID + ".enhancer.repair_line", repairTakes(inv), name, String.format(java.util.Locale.ROOT, "%,d", repairCost()));
    }

    /** Whether the stack is an ingot or gem of a material fitted on the weapon's parts (D77). */
    public static boolean fittedMaterial(WeaponSpec spec, ItemStack stack) {
        for (PartSpec p : spec.parts()) {
            WeaponMaterial m = WeaponData.material(p.material());
            if (m != null && stack.is(TagKey.create(Registries.ITEM, m.tag()))) return true;
        }
        return false;
    }

    @Nullable
    public static Component cannotUpgrade(IItemHandlerModifiable inv, MachineEnergy energy) {
        WeaponSpec spec = weapon(inv);
        if (spec == null) return refusal("no_weapon");
        ItemStack core = inv.getStackInSlot(CORE);
        if (!(core.getItem() instanceof CoreItem)) return refusal("no_core");
        if (core.getCount() != 1) return refusal("one_core_at_a_time");
        if (CoreItem.tierOf(core) <= spec.coreTier()) return refusal("core_not_higher", CoreItem.roman(spec.coreTier()));
        Component low = charge(energy, upgradeCost());
        if (low != null) return low;
        if (!Validation.isValid(spec) || !Validation.isValid(withTier(spec, CoreItem.tierOf(core)))) return refusal("invalid_weapon");
        return null;
    }

    @Nullable
    public static Component cannotRepair(IItemHandlerModifiable inv, MachineEnergy energy) {
        WeaponSpec spec = weapon(inv);
        if (spec == null) return refusal("no_weapon");
        ItemStack ingot = inv.getStackInSlot(REPAIR);
        if (!fits(REPAIR, ingot)) return refusal("no_ingot");
        if (!fittedMaterial(spec, ingot)) return refusal("wrong_material", ingot.getHoverName());
        if (inv.getStackInSlot(WEAPON).getDamageValue() <= 0) return refusal("nothing_to_repair");
        Component low = charge(energy, repairCost());
        if (low != null) return low;
        if (!Validation.isValid(spec)) return refusal("invalid_weapon");
        return null;
    }

    // ---- the checks: why an operation cannot run right now, or null. The screen shows these before a key is pressed; the moves run them first. ----

    @Nullable
    public static Component cannotFit(IItemHandlerModifiable inv, MachineEnergy energy) {
        WeaponSpec spec = weapon(inv);
        if (spec == null) return refusal("no_weapon");
        ItemStack chip = inv.getStackInSlot(CHIP_IN);
        if (!(chip.getItem() instanceof AugmentChipItem)) return refusal("no_chip_in");
        Component low = charge(energy, fitCost());
        if (low != null) return low;
        return Enhancement.fitProblem(spec, AugmentChipItem.chipOf(chip), -1);
    }

    @Nullable
    public static Component cannotRemove(IItemHandlerModifiable inv, int socket) {
        WeaponSpec spec = weapon(inv);
        if (spec == null) return refusal("no_weapon");
        if (!inv.getStackInSlot(CHIP_IN).isEmpty()) return refusal("chip_in_full");
        if (!Validation.isValid(spec)) return refusal("invalid_weapon");
        if (socket < 0 || socket >= spec.augments().size()) return refusal("no_chip");
        return null;
    }

    @Nullable
    public static Component cannotSwap(IItemHandlerModifiable inv, MachineEnergy energy, int socket) {
        WeaponSpec spec = weapon(inv);
        if (spec == null) return refusal("no_weapon");
        ItemStack chip = inv.getStackInSlot(CHIP_IN);
        if (!(chip.getItem() instanceof AugmentChipItem)) return refusal("no_chip_in");
        if (chip.getCount() != 1) return refusal("one_at_a_time");
        Component low = charge(energy, fitCost());
        if (low != null) return low;
        if (!Validation.isValid(spec)) return refusal("invalid_weapon");
        if (socket < 0 || socket >= spec.augments().size()) return refusal("no_chip");
        return Enhancement.fitProblem(spec, AugmentChipItem.chipOf(chip), socket);
    }

    /** Whether everyone near is told of a slot's change: the weapon stands in the socket, the book lies on the ledge (R4); the other slots are the menu's alone. */
    public static boolean shownToAll(int slot) {
        return slot == WEAPON || slot == BOOK;
    }

    /** The enchantments on the weapon in the machine, in the order the weapon holds them; empty with no weapon. */
    public static java.util.Map<net.minecraft.world.item.enchantment.Enchantment, Integer> enchantments(IItemHandlerModifiable inv) {
        ItemStack gun = inv.getStackInSlot(WEAPON);
        return weapon(inv) == null ? java.util.Map.of() : net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(gun);
    }

    /** Whether the weapon in the machine holds an enchantment EXTRACT may take: one that is no curse (D631). */
    public static boolean anyToExtract(IItemHandlerModifiable inv) {
        for (var e : enchantments(inv).keySet()) if (!e.isCurse()) return true;
        return false;
    }

    /**
     * Why EXTRACT cannot take the enchantment named {@code id} off the weapon into the Book in BOOK, or null (D628 to D633,
     * R2, R3): the weapon, the slot holding a filled book still, a plain Book, the enchantment on the weapon and no curse,
     * the fit charge.
     */
    @Nullable
    public static Component cannotExtract(IItemHandlerModifiable inv, MachineEnergy energy, @Nullable net.minecraft.resources.ResourceLocation id) {
        if (weapon(inv) == null) return refusal("no_weapon");
        ItemStack book = inv.getStackInSlot(BOOK);
        if (book.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)) return refusal("book_full");
        if (!book.is(net.minecraft.world.item.Items.BOOK)) return refusal("no_book");
        if (book.getCount() != 1) return refusal("one_book_at_a_time");
        net.minecraft.world.item.enchantment.Enchantment chosen = id == null ? null : net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getValue(id);
        if (chosen == null || !enchantments(inv).containsKey(chosen)) return refusal("no_enchantment");
        if (chosen.isCurse()) return refusal("curse");
        if (energy.getEnergyStored() < fitCost()) return refusal("no_power_extract", String.format(java.util.Locale.ROOT, "%,d", fitCost()));
        return null;
    }

    /**
     * EXTRACT: the chosen enchantment leaves the weapon, at its level, into an Enchanted Book in BOOK, which the plain Book
     * becomes; the fit charge is spent (D632). The weapon keeps every other enchantment and all else it carries (R6), and
     * no fitted chip wears (D633). Its list is edited in place: only the entries naming the chosen enchantment leave, the
     * book taking the level the weapon used (the first entry's, as the game reads it); each entry is read through the
     * registry, so one under a renamed id counts and an entry the game no longer knows (a mod since removed) stays as it was.
     */
    @Nullable
    public static Component extract(IItemHandlerModifiable inv, MachineEnergy energy, @Nullable net.minecraft.resources.ResourceLocation id) {
        Component why = cannotExtract(inv, energy, id);
        if (why != null) return why;
        ItemStack gun = inv.getStackInSlot(WEAPON);
        net.minecraft.world.item.enchantment.Enchantment chosen = net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getValue(id);
        net.minecraft.nbt.ListTag list = gun.getEnchantmentTags();
        int level = 0;
        for (int i = 0; i < list.size(); i++) {
            if (names(list.getCompound(i), chosen)) { level = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(list.getCompound(i)); break; }
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            if (names(list.getCompound(i), chosen)) list.remove(i);
        }
        if (list.isEmpty()) gun.removeTagKey(ItemStack.TAG_ENCH);
        energy.spend(fitCost());
        inv.setStackInSlot(WEAPON, gun);
        inv.setStackInSlot(BOOK, net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(chosen, level)));
        return null;
    }

    /**
     * Whether a weapon's enchantment entry names {@code chosen} as the game reads it: through the registry, so an entry
     * under a name a mod has since renamed (an alias) is the same enchantment, and an entry the game no longer knows is none.
     */
    private static boolean names(net.minecraft.nbt.CompoundTag entry, net.minecraft.world.item.enchantment.Enchantment chosen) {
        net.minecraft.resources.ResourceLocation at = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentId(entry);
        return at != null && net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getValue(at) == chosen;
    }

    // ---- the moves -------------------------------------------------------------------------------------------------------------------

    /** FIT: the chip in CHIP IN goes into the weapon's first free socket; one chip and the fit charge are spent. */
    @Nullable
    public static Component fit(IItemHandlerModifiable inv, MachineEnergy energy) {
        Component why = cannotFit(inv, energy);
        if (why != null) return why;
        ItemStack chip = inv.getStackInSlot(CHIP_IN);
        Enhancement.Result r = Enhancement.fit(weapon(inv), chip);
        if (!r.ok()) return r.problem();
        energy.spend(fitCost());
        chip.shrink(1);
        inv.setStackInSlot(CHIP_IN, chip);
        WeaponItem.setSpec(inv.getStackInSlot(WEAPON), r.spec());
        return null;
    }

    /** REMOVE: the chosen socket's chip comes out into CHIP IN with its points (D91); no charge (D88). */
    @Nullable
    public static Component remove(IItemHandlerModifiable inv, MachineEnergy energy, int socket) {
        Component why = cannotRemove(inv, socket);
        if (why != null) return why;
        Enhancement.Result r = Enhancement.remove(weapon(inv), socket);
        if (!r.ok()) return r.problem();
        inv.setStackInSlot(CHIP_IN, r.chip());
        WeaponItem.setSpec(inv.getStackInSlot(WEAPON), r.spec());
        return null;
    }

    /** SWAP: the single chip in CHIP IN (D92) takes the chosen socket and the chip that was there comes out into CHIP IN; the fit charge is spent. */
    @Nullable
    public static Component swap(IItemHandlerModifiable inv, MachineEnergy energy, int socket) {
        Component why = cannotSwap(inv, energy, socket);
        if (why != null) return why;
        Enhancement.Result r = Enhancement.swap(weapon(inv), socket, inv.getStackInSlot(CHIP_IN));
        if (!r.ok()) return r.problem();
        energy.spend(fitCost());
        inv.setStackInSlot(CHIP_IN, r.chip());
        WeaponItem.setSpec(inv.getStackInSlot(WEAPON), r.spec());
        return null;
    }

    /** UPGRADE: the single higher Core in CORE becomes the weapon's; the old Core takes its place in the slot (D76); every chip wears a point (D83). */
    public static Report upgrade(IItemHandlerModifiable inv, MachineEnergy energy) {
        Component why = cannotUpgrade(inv, energy);
        if (why != null) return Report.refused(why);
        WeaponSpec spec = weapon(inv);
        int newTier = CoreItem.tierOf(inv.getStackInSlot(CORE));
        Enhancement.Worn worn = Enhancement.wear(withTier(spec, newTier));
        energy.spend(upgradeCost());
        inv.setStackInSlot(CORE, ModItems.WEAPON_CORE.get().of(spec.coreTier()));
        WeaponItem.setSpec(inv.getStackInSlot(WEAPON), worn.spec());
        return new Report(true, burnt(worn));
    }

    /** REPAIR: as many ingots or gems from REPAIR as the weapon needs, each restoring the config's share, up to full (D77); every chip wears a point (D83). */
    public static Report repair(IItemHandlerModifiable inv, MachineEnergy energy) {
        Component why = cannotRepair(inv, energy);
        if (why != null) return Report.refused(why);
        ItemStack gun = inv.getStackInSlot(WEAPON), ingot = inv.getStackInSlot(REPAIR);
        int step = repairStep(gun), damage = gun.getDamageValue(), take = repairTakes(inv);
        gun.setDamageValue(Math.max(0, damage - take * step));
        ingot.shrink(take);
        inv.setStackInSlot(REPAIR, ingot);
        Enhancement.Worn worn = Enhancement.wear(weapon(inv));
        energy.spend(repairCost());
        WeaponItem.setSpec(gun, worn.spec());
        return new Report(true, burnt(worn));
    }

    /** Runs an operation by its packet number. */
    public static Report run(int action, IItemHandlerModifiable inv, MachineEnergy energy, int socket) {
        return run(action, inv, energy, socket, null);
    }

    /** Runs an operation by its packet number; EXTRACT takes the enchantment named {@code enchantment}. */
    public static Report run(int action, IItemHandlerModifiable inv, MachineEnergy energy, int socket, @Nullable net.minecraft.resources.ResourceLocation enchantment) {
        Component why;
        switch (action) {
            case FIT -> why = fit(inv, energy);
            case REMOVE -> why = remove(inv, energy, socket);
            case SWAP -> why = swap(inv, energy, socket);
            case OP_UPGRADE -> { return upgrade(inv, energy); }
            case OP_REPAIR -> { return repair(inv, energy); }
            case OP_EXTRACT -> why = extract(inv, energy, enchantment);
            default -> why = refusal("no_such_operation");
        }
        return new Report(why == null, why);
    }

    /** The notice naming the chips that burnt out, or null when none did. */
    @Nullable
    static Component burnt(Enhancement.Worn worn) {
        if (worn.burnt().isEmpty()) return null;
        List<Component> names = new ArrayList<>();
        for (FittedChip c : worn.burnt()) {
            var a = WeaponData.augment(c.augment());
            names.add(a == null ? Component.translatable("tooltip." + BspWeapons.MODID + ".chip_unknown") : Component.translatable(a.nameKey()));
        }
        var joined = Component.empty();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) joined.append(", ");
            joined.append(names.get(i));
        }
        return refusal("burnt_out", joined);
    }

    static WeaponSpec withTier(WeaponSpec spec, int tier) {
        return new WeaponSpec(spec.pattern(), tier, spec.parts(), spec.roll(), spec.augments());
    }

    @Nullable
    static Component charge(MachineEnergy energy, int cost) {
        return energy.getEnergyStored() >= cost ? null : refusal("no_power", String.format(java.util.Locale.ROOT, "%,d", energy.getEnergyStored()), String.format(java.util.Locale.ROOT, "%,d", cost));
    }

    public static Component refusal(String key, Object... args) {
        return Component.translatable("enhance." + BspWeapons.MODID + "." + key, args);
    }
}
