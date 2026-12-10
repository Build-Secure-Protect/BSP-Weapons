package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.compat.Mekanism;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * The energy an EMP destroys in what a living thing holds and wears (D380): both hands, the four pieces of armour and,
 * where Curios is installed, what it wears in its Curios slots; nothing else it carries. A share of each store goes, so a store of thousands and one of billions lose alike, and it
 * goes nowhere: nobody is given it. This mod's own weapons are emptied directly; Mekanism's gear through its api;
 * anything else through Forge's energy capability, which gives up only what the item lets out.
 */
public final class EmpDrain {
    /** The most times one store is asked for energy: an item that lets a little out a call is asked again, not for ever. */
    public static final int MAX_ASKS = 16;

    private EmpDrain() {
    }

    /** Destroys {@code share} of the energy in each thing held and worn. Returns how many of them lost any. */
    public static int drain(LivingEntity target, double share) {
        if (!(share > 0) || target.level().isClientSide) return 0;
        int lost = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) if (drain(target.getItemBySlot(slot), share) > 0) lost++;
        for (ItemStack worn : com.mrgregles.bsp_weapons.compat.Curios.worn(target)) if (drain(worn, share) > 0) lost++;
        return lost;
    }

    /** Destroys {@code share} of the energy in one item. Returns what went (in the store's own unit), 0 for an item with none to give. */
    public static double drain(ItemStack stack, double share) {
        if (stack.isEmpty() || !(share > 0)) return 0;
        double s = Math.min(1, share);
        if (stack.getItem() instanceof com.mrgregles.bsp_weapons.item.WeaponItem && WeaponEnergy.holdsEnergy(stack)) {
            int had = WeaponEnergy.stored(stack), left = (int) Math.floor(had * (1 - s));
            WeaponEnergy.setStored(stack, left);
            return had - WeaponEnergy.stored(stack);
        }
        double mek = Mekanism.drain(stack, s);
        if (mek >= 0) return mek;
        IEnergyStorage store = stack.getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
        return store == null ? 0 : drain(store, s);
    }

    /** Takes {@code share} of what a Forge energy store holds out of it, asking again while it gives a little a call. Returns what it gave. */
    public static int drain(IEnergyStorage store, double share) {
        if (!(share > 0) || !store.canExtract()) return 0;
        long want = Math.round(store.getEnergyStored() * Math.min(1, share));
        int got = 0;
        for (int ask = 0; ask < MAX_ASKS && got < want; ask++) {
            int gave = store.extractEnergy((int) Math.min(Integer.MAX_VALUE, want - got), false);
            if (gave <= 0) break;
            got += gave;
        }
        return got;
    }
}
