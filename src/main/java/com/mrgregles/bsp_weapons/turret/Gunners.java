package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.BspWeapons;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Who holds which turret's controls, on the server: one player, one turret. Their hands are on it, so they can hit, use and mine nothing else. */
@Mod.EventBusSubscriber(modid = BspWeapons.MODID)
public final class Gunners {
    private static final Map<UUID, TurretBaseBlockEntity> AT = new HashMap<>();
    /** The last shot of each who fires from a Hub: which turret's, and until when that turret's next one would have to wait. */
    private static final Map<UUID, Shot> SHOTS = new HashMap<>();
    /** The same for shells, whose reload takes far longer: it holds up no other kind of turret. */
    private static final Map<UUID, Shot> SHELLS = new HashMap<>();

    /** When each of them last gave an order at a Hub. */
    private static final Map<UUID, Long> ORDERS = new HashMap<>();
    /** Ticks between two orders that count. The game itself leaves four between two turns of the wheel. */
    private static final int ORDER = 2;

    private record Shot(BlockPos base, long until) {
    }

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

    // ---- at a Hub

    /** Whether an order sent by this player's game counts: not one hard upon the last. */
    public static boolean heeds(ServerPlayer player) {
        if (base(player) == null) return false;
        long now = player.level().getGameTime();
        Long last = ORDERS.get(player.getUUID());
        if (last != null && now >= last && now - last < ORDER) return false;
        ORDERS.put(player.getUUID(), now);
        return true;
    }

    /** The next turret of the Hub this player fires from, or the one before, that they can take: {@code by} says which way. */
    public static void step(ServerPlayer player, int by) {
        TurretBaseBlockEntity base = base(player);
        TurretHubBlockEntity hub = base == null ? null : base.gun().hub();
        if (hub == null || by == 0) return;
        List<TurretHubBlockEntity.Assigned> all = hub.turrets();
        int n = all.size(), i = 0;
        while (i < n && !all.get(i).base().equals(base.getBlockPos())) i++;
        for (int k = 1; k < n; k++) {
            TurretBaseBlockEntity it = hub.commands(player, all.get(Math.floorMod(i + Integer.signum(by) * k, n)).base());
            if (it != null && it != base && it.gun().take(player, hub) == null) {
                hub.sound(com.mrgregles.bsp_weapons.registry.ModSounds.HUB_NEXT, player);
                return;
            }
        }
    }

    /** Whether the marked turrets fire along with the one this player fires from a Hub. */
    public static void volley(ServerPlayer player, boolean on) {
        TurretBaseBlockEntity base = base(player);
        Component why = base == null ? null : base.gun().volley(player, on);
        if (why != null) player.displayClientMessage(why, true);
    }

    /** Whether a turret far from this player can be fired by them: its ground runs, and their game has it to show. */
    static boolean sees(ServerPlayer player, BlockPos at) {
        ServerLevel level = player.serverLevel();
        return level.isPositionEntityTicking(at) && level.getChunkSource().chunkMap.getPlayers(new ChunkPos(at), false).contains(player);
    }

    /** One who goes from turret to turret fires no faster than with one: the next waits out the last one's shot. */
    static boolean rested(ServerPlayer player, TurretBaseBlockEntity base) {
        Shot last = kind(base).get(player.getUUID());
        long now = player.level().getGameTime();
        return last == null || last.base.equals(base.getBlockPos()) || now >= last.until || last.until - now > 1200;
    }

    private static Map<UUID, Shot> kind(TurretBaseBlockEntity base) {
        return TurretLook.lobs(TurretItem.specOf(base.turret())) ? SHELLS : SHOTS;
    }

    static void fired(ServerPlayer player, TurretBaseBlockEntity base, double wait) {
        kind(base).put(player.getUUID(), new Shot(base.getBlockPos(), player.level().getGameTime() + (long) Math.ceil(wait)));
    }

    /** A turret far off may be on ground that has stopped, and then never finds out by itself that its gunner has gone. */
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || AT.isEmpty() || event.player.tickCount % 10 != 0 || !(event.player instanceof ServerPlayer player)) return;
        TurretBaseBlockEntity base = AT.get(player.getUUID());
        if (base != null && base.gun().hub() != null && (base(player) == null || !sees(player, base.getBlockPos()))) {
            letGo(player);
            player.displayClientMessage(TurretHubBlock.says("lost"), true);
        }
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
        if (event.getPlayer() != null && !com.mrgregles.bsp_weapons.weapon.BlockDamage.asking() && base(event.getPlayer()) != null) event.setCanceled(true);
    }

    /** The base may have no ticks of its own to find out in. */
    @SubscribeEvent
    public static void onAway(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) letGo(player);
    }

    @SubscribeEvent
    public static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) letGo(player);
        SHOTS.remove(event.getEntity().getUUID());
        SHELLS.remove(event.getEntity().getUUID());
        ORDERS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        AT.clear();
        SHOTS.clear();
        SHELLS.clear();
        ORDERS.clear();
    }
}
