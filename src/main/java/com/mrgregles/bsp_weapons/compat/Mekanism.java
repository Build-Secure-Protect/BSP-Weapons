package com.mrgregles.bsp_weapons.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Mekanism, when it is loaded. Its gear refuses to give energy up through Forge's energy capability, so an EMP takes
 * it through Mekanism's own api (D384); every call to that api is in the nested class, so a missing or older Mekanism
 * costs the drain, never a crash. Its jetpacks burn hydrogen, not energy: an EMP holds their mode at "disabled"
 * instead, and Mekanism offers no api for that, so the mode is written where Mekanism keeps it in the item's own data.
 * That part reads no Mekanism class and is the one piece that a change in Mekanism's saved data could silence.
 */
public final class Mekanism {
    private static final boolean LOADED = ModList.get().isLoaded("mekanism");
    private static boolean broken;

    /** Where Mekanism keeps an item's data, and a jetpack's mode in it: 0 normal, 1 hover, 2 disabled. */
    public static final String DATA = "mekData", MODE = "mode", MODULES = "modules", JETPACK_UNIT = "mekanism:jetpack_unit", UNIT_MODE = "jetpack_mode";
    public static final int DISABLED = 2;
    /** On the item itself: the mode it had before an EMP held it off, to give back afterwards. */
    public static final String HELD = "bsp_weapons_emp_mode";
    /** Beside it: the game time the hold ends, so a jetpack taken off or carried away while held turns itself back on afterwards (D497). */
    public static final String HELD_UNTIL = "bsp_weapons_emp_until";

    private Mekanism() {
    }

    public static boolean isLoaded() {
        return LOADED && !broken;
    }

    /** Mekanism's api is not the one this build knows: the adapter is off from here on, and the log says so once. */
    private static void failed(LinkageError e) {
        if (!broken) com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: Mekanism's api is not the one this build knows; an EMP takes no energy from Mekanism's gear and machines while it is loaded ({})", e.toString());
        broken = true;
    }

    /**
     * Takes {@code share} of the energy out of an item Mekanism keeps the energy of. Returns what was destroyed, in
     * Mekanism's joules, or -1 where the item is not Mekanism's to ask (no Mekanism, or no such store on the item).
     */
    public static double drain(ItemStack stack, double share) {
        if (!isLoaded() || stack.isEmpty()) return -1;
        try {
            return Api.drain(stack, share);
        } catch (LinkageError e) {
            failed(e);
            return -1;
        } catch (RuntimeException e) { // this one thing refused; the adapter is sound
            return -1;
        }
    }

    /** The energy Mekanism keeps on the item, in its joules; -1 where it keeps none. */
    public static double stored(ItemStack stack) {
        if (!isLoaded() || stack.isEmpty()) return -1;
        try {
            return Api.stored(stack);
        } catch (LinkageError e) {
            failed(e);
            return -1;
        } catch (RuntimeException e) { // this one thing refused; the adapter is sound
            return -1;
        }
    }

    /** Fills the item's Mekanism energy to the brim; for the tests that run with Mekanism loaded. */
    public static boolean fill(ItemStack stack) {
        if (!isLoaded() || stack.isEmpty()) return false;
        try {
            return Api.fill(stack);
        } catch (LinkageError e) {
            failed(e);
            return false;
        } catch (RuntimeException e) { // this one thing refused; the adapter is sound
            return false;
        }
    }

    /** The kind every Universal Cable is, Mekanism's own tiers and any an addon adds to them; read by name, so nothing past the api is linked. */
    private static final String UNIVERSAL_CABLE = "mekanism.common.tile.transmitter.TileEntityUniversalCable";

    /** Whether the block is one of Mekanism's Universal Cables, of any tier (D485). */
    public static boolean isCable(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!isLoaded() || be == null) return false;
        for (Class<?> c = be.getClass(); c != null; c = c.getSuperclass()) if (UNIVERSAL_CABLE.equals(c.getName())) return true;
        return false;
    }

    /** Whether Mekanism keeps energy in the block: one of its machines, cubes or turrets. */
    public static boolean holdsEnergy(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!isLoaded()) return false;
        try {
            return Api.stored(be) >= 0;
        } catch (LinkageError e) {
            failed(e);
            return false;
        } catch (RuntimeException e) { // this one thing refused; the adapter is sound
            return false;
        }
    }

    /** Takes {@code share} of the energy Mekanism keeps in the block. Returns what went, in its joules, or -1 where the block is not Mekanism's to ask. */
    public static double drain(net.minecraft.world.level.block.entity.BlockEntity be, double share) {
        if (!isLoaded()) return -1;
        try {
            return Api.drain(be, share);
        } catch (LinkageError e) {
            failed(e);
            return -1;
        } catch (RuntimeException e) { // this one thing refused; the adapter is sound
            return -1;
        }
    }

    /** The energy Mekanism keeps in the block, in its joules; -1 where it keeps none. */
    public static double stored(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!isLoaded()) return -1;
        try {
            return Api.stored(be);
        } catch (LinkageError e) {
            failed(e);
            return -1;
        } catch (RuntimeException e) { // this one thing refused; the adapter is sound
            return -1;
        }
    }

    /** Fills the block's Mekanism energy to the brim; for the tests that run with Mekanism loaded. */
    public static boolean fill(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!isLoaded()) return false;
        try {
            return Api.fill(be);
        } catch (LinkageError e) {
            failed(e);
            return false;
        } catch (RuntimeException e) { // this one thing refused; the adapter is sound
            return false;
        }
    }

    private static String path(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && "mekanism".equals(id.getNamespace()) ? id.getPath() : "";
    }

    /** The tag a jetpack's mode lives in and its key there, or null for an item that is no Mekanism jetpack. Makes nothing. */
    private static CompoundTag modeTag(ItemStack stack) {
        String path = path(stack);
        CompoundTag tag = stack.getTag();
        if (path.equals("jetpack") || path.equals("jetpack_armored")) return stack.getOrCreateTagElement(DATA);
        if (path.equals("mekasuit_bodyarmor") && tag != null && tag.contains(DATA, Tag.TAG_COMPOUND)) {
            CompoundTag modules = tag.getCompound(DATA).getCompound(MODULES);
            return modules.contains(JETPACK_UNIT, Tag.TAG_COMPOUND) ? modules.getCompound(JETPACK_UNIT) : null; // the suit has a Jetpack Unit fitted
        }
        return null;
    }

    private static String modeKey(ItemStack stack) {
        return path(stack).equals("mekasuit_bodyarmor") ? UNIT_MODE : MODE;
    }

    /** Whether the item is a Mekanism jetpack or a MekaSuit chest piece with a Jetpack Unit. */
    public static boolean isJetpack(ItemStack stack) {
        return !stack.isEmpty() && modeTag(stack) != null;
    }

    /** Holds a Mekanism jetpack's mode at disabled, keeping the mode it had; true for a jetpack. Called each tick while the EMP's ten seconds last, since its wearer can switch it back. */
    public static boolean holdOff(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CompoundTag at = modeTag(stack);
        if (at == null) return false;
        String key = modeKey(stack);
        int mode = at.getInt(key);
        CompoundTag own = stack.getOrCreateTag();
        if (!own.contains(HELD)) own.putInt(HELD, mode == DISABLED ? DISABLED : mode);
        if (mode != DISABLED) at.putInt(key, DISABLED);
        return true;
    }

    /** The same, marking on the item the game time its hold ends: called for what a grounded player wears. */
    public static boolean holdOff(ItemStack stack, long until) {
        if (!holdOff(stack)) return false;
        CompoundTag own = stack.getOrCreateTag();
        if (own.getLong(HELD_UNTIL) != until) own.putLong(HELD_UNTIL, until);
        return true;
    }

    /**
     * A jetpack that was held off and whose hold is over, wherever it went meanwhile (taken off, put in a chest, given to
     * another player): it gets its old mode back. If someone has set its mode since, the mark is taken away and their
     * mode is left. True where a mark was taken away. Called for each thing in a player's inventory once a second (D497).
     */
    public static boolean releaseIfOver(ItemStack stack, long now) {
        CompoundTag own = stack.isEmpty() ? null : stack.getTag();
        if (own == null || !own.contains(HELD) || own.getLong(HELD_UNTIL) > now) return false;
        CompoundTag at = modeTag(stack);
        if (at != null && at.getInt(modeKey(stack)) != DISABLED) {
            own.remove(HELD);
            own.remove(HELD_UNTIL);
            return true;
        }
        release(stack);
        return true;
    }

    /** Gives a jetpack the mode it had before it was held off; true where there was one to give back. */
    public static boolean release(ItemStack stack) {
        CompoundTag own = stack.isEmpty() ? null : stack.getTag();
        if (own == null || !own.contains(HELD)) return false;
        int was = own.getInt(HELD);
        own.remove(HELD);
        own.remove(HELD_UNTIL);
        CompoundTag at = modeTag(stack);
        if (at == null) return false;
        at.putInt(modeKey(stack), was < 0 || was > DISABLED ? 0 : was);
        return true;
    }

    /** Every call to Mekanism's api. Loaded only when Mekanism is. */
    /** Mekanism's class for a block that lives inside a multiblock; named, since it is not in its api. */
    private static final String INTERNAL = "mekanism.common.tile.prefab.TileEntityInternalMultiblock";

    private static final class Api {
        private static final net.minecraftforge.common.capabilities.Capability<mekanism.api.energy.IStrictEnergyHandler> ENERGY =
                net.minecraftforge.common.capabilities.CapabilityManager.get(new net.minecraftforge.common.capabilities.CapabilityToken<>() {
                });

        static double stored(ItemStack stack) {
            mekanism.api.energy.IStrictEnergyHandler h = stack.getCapability(ENERGY).resolve().orElse(null);
            if (h == null || h.getEnergyContainerCount() == 0) return -1;
            double sum = 0;
            for (int i = 0; i < h.getEnergyContainerCount(); i++) sum += h.getEnergy(i).doubleValue();
            return sum;
        }

        static double drain(ItemStack stack, double share) {
            mekanism.api.energy.IStrictEnergyHandler h = stack.getCapability(ENERGY).resolve().orElse(null);
            if (h == null || h.getEnergyContainerCount() == 0) return -1;
            double s = Math.max(0, Math.min(1, share)), gone = 0;
            for (int i = 0; i < h.getEnergyContainerCount(); i++) {
                double had = h.getEnergy(i).doubleValue(), left = had * (1 - s);
                h.setEnergy(i, s >= 1 ? mekanism.api.math.FloatingLong.ZERO : mekanism.api.math.FloatingLong.create(left));
                gone += had - h.getEnergy(i).doubleValue();
            }
            return gone;
        }

        /** A Mekanism block gives its own containers to a caller that names no side, which the capability's proxy would not. */
        private static java.util.List<mekanism.api.energy.IEnergyContainer> containers(net.minecraft.world.level.block.entity.BlockEntity be) {
            // a block inside a multiblock (an Induction Matrix's cells and providers) is the multiblock's own: changed by itself, the matrix's count goes wrong
            for (Class<?> c = be.getClass(); c != null; c = c.getSuperclass()) if (INTERNAL.equals(c.getName())) return java.util.List.of();
            return be instanceof mekanism.api.energy.IMekanismStrictEnergyHandler h ? h.getEnergyContainers(null) : java.util.List.of();
        }

        static double stored(net.minecraft.world.level.block.entity.BlockEntity be) {
            java.util.List<mekanism.api.energy.IEnergyContainer> list = containers(be);
            if (list.isEmpty()) return -1;
            double sum = 0;
            for (mekanism.api.energy.IEnergyContainer c : list) sum += c.getEnergy().doubleValue();
            return sum;
        }

        static double drain(net.minecraft.world.level.block.entity.BlockEntity be, double share) {
            java.util.List<mekanism.api.energy.IEnergyContainer> list = containers(be);
            if (list.isEmpty()) return -1;
            double s = Math.max(0, Math.min(1, share)), gone = 0;
            for (mekanism.api.energy.IEnergyContainer c : list) {
                double had = c.getEnergy().doubleValue();
                if (!(had > 0)) continue;
                // taken out as a hand would take it: some stores (an Induction Matrix's) refuse to have their energy set
                c.extract(mekanism.api.math.FloatingLong.create(had * s), mekanism.api.Action.EXECUTE, mekanism.api.AutomationType.MANUAL);
                double left = c.getEnergy().doubleValue();
                if (left > had * (1 - s) + 1e-6) { // it gave less than asked: set what should be left, where the store allows that
                    try {
                        if (s >= 1) c.setEmpty();
                        else c.setEnergy(mekanism.api.math.FloatingLong.create(had * (1 - s)));
                    } catch (RuntimeException refused) {
                        // it keeps what it would not give
                    }
                    left = c.getEnergy().doubleValue();
                }
                gone += Math.max(0, had - left);
            }
            return gone;
        }

        static boolean fill(net.minecraft.world.level.block.entity.BlockEntity be) {
            java.util.List<mekanism.api.energy.IEnergyContainer> list = containers(be);
            for (mekanism.api.energy.IEnergyContainer c : list) c.setEnergy(c.getMaxEnergy());
            return !list.isEmpty();
        }

        static boolean fill(ItemStack stack) {
            mekanism.api.energy.IStrictEnergyHandler h = stack.getCapability(ENERGY).resolve().orElse(null);
            if (h == null || h.getEnergyContainerCount() == 0) return false;
            for (int i = 0; i < h.getEnergyContainerCount(); i++) h.setEnergy(i, h.getMaxEnergy(i));
            return true;
        }
    }
}
