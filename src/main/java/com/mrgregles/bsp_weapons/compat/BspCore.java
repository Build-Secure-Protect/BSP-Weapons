package com.mrgregles.bsp_weapons.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * BSP-Core, which this mod requires: what its api says is a Shatter Totem. Every call to the api stays in the nested
 * class; if a BSP-Core without that call is ever loaded, the totem is known by its block's name instead, so the rule
 * that no weapon breaks a totem never depends on one method.
 */
public final class BspCore {
    private static final ResourceLocation TOTEM = new ResourceLocation("bsp_core", "shatter_totem");
    private static boolean broken;

    private BspCore() {
    }

    public static boolean isTotem(BlockState state) {
        if (!broken) {
            try {
                if (Api.isTotem(state)) return true;
            } catch (LinkageError e) {
                broken = true;
                com.mrgregles.bsp_weapons.BspWeapons.LOGGER.error("BSP-Weapons: BSP-Core's api is not the one this build knows; totems are told by their block's name ({})", e.toString());
            } catch (RuntimeException e) {
                return true; // the question failed: never break what might be a totem
            }
        }
        return TOTEM.equals(ForgeRegistries.BLOCKS.getKey(state.getBlock()));
    }

    private static final class Api {
        static boolean isTotem(BlockState state) {
            return com.mrgregles.bsp_core.api.BspTotems.isTotem(state);
        }
    }
}
