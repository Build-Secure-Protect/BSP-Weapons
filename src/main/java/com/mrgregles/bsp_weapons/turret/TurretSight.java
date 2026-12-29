package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What a turret's AI cannot see (D765): an invisible player, until they come close or give themselves away with a blow, a shot or a throw. */
@Mod.EventBusSubscriber(modid = BspWeapons.MODID)
public final class TurretSight {
    /** Ticks an invisible player who struck or shot stays seen. */
    public static final int GIVEN_AWAY = 60;
    private static final Map<UUID, Long> SEEN = new HashMap<>();

    private TurretSight() {
    }

    static boolean hidden(Player who, double far) {
        if (!who.isInvisible() || far <= WeaponsConfig.TURRET_UNSEEN_RANGE.get()) return false;
        Long at = SEEN.get(who.getUUID());
        long now = who.level().getGameTime();
        return at == null || now - at > GIVEN_AWAY || now < at;
    }

    private static void seen(Player who) {
        if (!who.level().isClientSide && who.isInvisible()) SEEN.put(who.getUUID(), who.level().getGameTime());
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        seen(event.getEntity());
    }

    @SubscribeEvent
    public static void onShot(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof Projectile shot && shot.getOwner() instanceof Player who) seen(who);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SEEN.clear();
        TurretLink.clear();
        TotemWatch.clear();
    }
}
