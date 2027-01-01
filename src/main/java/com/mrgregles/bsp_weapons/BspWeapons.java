package com.mrgregles.bsp_weapons;

import com.mojang.logging.LogUtils;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Entry point for BSP-Weapons: sci-fi weapons for the Build Secure Protect modpack, built from interchangeable parts.
 * Features live in their own packages and are wired up here. Other BSP mods and Mekanism are reached only through one
 * adapter class each in {@code compat/}.
 */
@Mod(BspWeapons.MODID)
public class BspWeapons {
    /** Mod id. Must match {@code mod_id} in gradle.properties and {@code modId} in mods.toml. */
    public static final String MODID = "bsp_weapons";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BspWeapons(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.SERVER, WeaponsConfig.SPEC);
        context.registerConfig(ModConfig.Type.CLIENT, WeaponsClientConfig.SPEC); // a player's own: the weapon motion (D604)
        // the part system's data (patterns, materials, bands, part types, augments, catalysts) from every datapack
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> WeaponData.register(e));
        com.mrgregles.bsp_weapons.registry.ModBlocks.register(context.getModEventBus());
        ModItems.register(context.getModEventBus());
        com.mrgregles.bsp_weapons.registry.ModRecipes.register(context.getModEventBus());
        com.mrgregles.bsp_weapons.registry.ModEntities.register(context.getModEventBus());
        com.mrgregles.bsp_weapons.registry.ModLoot.register(context.getModEventBus());
        com.mrgregles.bsp_weapons.registry.ModSounds.register(context.getModEventBus());
        com.mrgregles.bsp_weapons.registry.ModEffects.register(context.getModEventBus());
        WeaponsNetwork.register();
        MinecraftForge.EVENT_BUS.addListener(WeaponsNetwork::onDatapackSync);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.Scoping::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.Scoping::onLogout);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.BackCarry::onPlayerTick);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.BackCarry::onStartTracking);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.BackCarry::onLogout);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.BackCarry::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.machine.EmpStops::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity::onBreak);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.turret.Disguising::onRightClick);
        com.mrgregles.bsp_weapons.compat.BspCore.hearSteals();
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, com.mrgregles.bsp_weapons.turret.TurretHits::onImpact);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, com.mrgregles.bsp_weapons.turret.TurretHits::onExplosion);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, com.mrgregles.bsp_weapons.turret.TurretHits::onStrike);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.compat.Ae2::onServerTick);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStoppedEvent e) -> com.mrgregles.bsp_weapons.compat.Ae2.clear());
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStoppedEvent e) -> com.mrgregles.bsp_weapons.machine.EmpStops.clear());
        context.getModEventBus().addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(com.mrgregles.bsp_weapons.compat.RegionGuard::registerFlags));
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.Grounding::onPlayerTick);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.LauncherWalk::onPlayerTick);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.item.SiegeWeight::onPlayerTick);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.BlockDamage::onServerStopped);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.Grounding::onLogin);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.Grounding::onLogout);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.GrenadeThrow::onLogin);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.Damage::onKnockBack);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.ThrownGrenade::onProjectileImpact);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.GrenadeThrow::onClone);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.GrenadeThrow::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.weapon.GrenadeThrow::onChangedDimension);
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.item.WeaponPairs::onAnvilUpdate); // no pair of weapons at an anvil or a grindstone (D640)
        MinecraftForge.EVENT_BUS.addListener(com.mrgregles.bsp_weapons.item.WeaponPairs::onGrindstonePlace);
        if (FMLEnvironment.dist == Dist.CLIENT) com.mrgregles.bsp_weapons.client.ClientSetup.register(context.getModEventBus());
        LOGGER.info("BSP-Weapons loaded");
    }
}
