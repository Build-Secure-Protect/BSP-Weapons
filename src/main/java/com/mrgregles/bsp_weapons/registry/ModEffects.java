package com.mrgregles.bsp_weapons.registry;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * What an EMP leaves on whoever it hits (D379, D401): Disrupted, under which their energy weapons will not fire, and
 * Shocked, which slows them and hurts a little each second. Neither is cured by milk or by anything else.
 */
public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, BspWeapons.MODID);

    /** The share of walking speed a Shocked thing loses: the game's own Slowness I. */
    public static final double SHOCK_SLOW = 0.15;

    public static final RegistryObject<MobEffect> DISRUPTED = EFFECTS.register("disrupted", () -> new Uncured(0x19D3B0));
    public static final RegistryObject<MobEffect> SHOCKED = EFFECTS.register("shocked", () -> new Shocked()
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, "6c1f6d0e-3a52-4b7e-9d1b-5f0a7c2e8b41", -SHOCK_SLOW, AttributeModifier.Operation.MULTIPLY_TOTAL));

    private ModEffects() {
    }

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }

    /** A harmful effect nothing cures. */
    private static class Uncured extends MobEffect {
        Uncured(int colour) {
            super(MobEffectCategory.HARMFUL, colour);
        }

        @Override
        public List<ItemStack> getCurativeItems() {
            return List.of();
        }
    }

    /** Hurts once a second, on the last tick of each second, so the hit that brought it is a second old before the first. */
    private static final class Shocked extends Uncured {
        Shocked() {
            super(0xFFD23A);
        }

        @Override
        public boolean isDurationEffectTick(int duration, int amplifier) {
            return duration % 20 == 1;
        }

        @Override
        public void applyEffectTick(LivingEntity entity, int amplifier) {
            Disruption.shock(entity);
        }
    }
}
