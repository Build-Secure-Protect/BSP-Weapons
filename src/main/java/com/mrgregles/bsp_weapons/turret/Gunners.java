package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Who holds which turret's controls, on the server: one player, one turret. Their hands are on it, so they can hit, use and mine nothing else. */
@Mod.EventBusSubscriber(modid = BspWeapons.MODID)
public final class Gunners {
    private static final Map<UUID, TurretBaseBlockEntity> AT = new HashMap<>();

    private Gunners() {
    }

    static void took(ServerPlayer player, TurretBaseBlockEntity base) {
        AT.put(player.getUUID(), base);
    }

    static void left(UUID player, TurretBaseBlockEntity base) {
        AT.remove(player, base);
    }

    /** The base whose turret this player fires, or null. Always null on a client. */
    @Nullable
    public static TurretBaseBlockEntity base(Player player) {
        if (AT.isEmpty() || player.level().isClientSide) return null;
        TurretBaseBlockEntity base = AT.get(player.getUUID());
        return base != null && !base.isRemoved() && player.level() == base.getLevel() && player.getUUID().equals(base.gun().gunner()) ? base : null;
    }

    /** Takes this player off whatever turret they hold. */
    public static void letGo(ServerPlayer player) {
        TurretBaseBlockEntity base = AT.get(player.getUUID());
        if (base != null) base.gun().release(null);
        AT.remove(player.getUUID());
    }

    /** The gunner pulls the trigger or lets it go. */
    public static void trigger(ServerPlayer player, boolean down) {
        TurretBaseBlockEntity base = base(player);
        if (base != null) base.gun().trigger(player, down);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteract(PlayerInteractEvent event) {
        if (event.isCancelable() && base(event.getEntity()) != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        if (base(event.getEntity()) != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() != null && base(event.getPlayer()) != null) event.setCanceled(true);
    }

    /** The base may have no ticks of its own to find out in. */
    @SubscribeEvent
    public static void onAway(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) letGo(player);
    }

    @SubscribeEvent
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) letGo(player);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        AT.clear();
    }
}
