package com.mrgregles.bsp_weapons.registry;

import com.mojang.serialization.Codec;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.loot.EngramLootModifier;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The mod's loot modifier types: {@code bsp_weapons:engrams}, engrams in chest loot (D32). */
public final class ModLoot {
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> MODIFIERS = DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, BspWeapons.MODID);
    public static final RegistryObject<Codec<EngramLootModifier>> ENGRAMS = MODIFIERS.register("engrams", EngramLootModifier.CODEC);

    private ModLoot() {
    }

    public static void register(IEventBus modBus) {
        MODIFIERS.register(modBus);
    }
}
