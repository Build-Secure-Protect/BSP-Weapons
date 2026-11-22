package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.GlintPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Who is looking down a scope, as the server knows it (D208, D209, D224). A player's client asks; the server agrees only
 * while that player holds a weapon whose sheet has a Zoom of at least {@link #MIN_ZOOM}, and forgets it the moment they do not. Nothing of it
 * is kept on the item or past a logout. Two rules read it: a shot's Spread ({@link Firing#spread}) and the glint, which
 * is told only to a player who would see it, a few times a second, and never through a wall.
 */
public final class Scoping {
    /** How often the server looks for watchers, in ticks; a client keeps a glint a little longer than this. */
    public static final int GLINT_EVERY = 4;
    /** The least Zoom that is a scope to look down: a Holo Sight's 2 is one, the trace of Zoom an optic's material gives an Iron Sight is not. */
    public static final double MIN_ZOOM = 1.5;
    /** The ticks between a player's asking and their shots being fired down the scope (D260): raising it takes half a second. */
    public static final int RAISE_TICKS = 10;
    /** Who is looking down a scope, and the game time they asked at. */
    private static final Map<UUID, Raised> SCOPED = new HashMap<>();

    /** When a player asked, and the weapon they were looking down then: another weapon has to be raised afresh. */
    private record Raised(long since, ItemStack weapon) {
    }

    /** Starts the count again for a player who now looks down another weapon than the one they raised. */
    private static void follow(Player player, long now) {
        Raised r = SCOPED.get(player.getUUID());
        if (r == null) return;
        ItemStack weapon = scopeWeapon(player);
        if (!weapon.isEmpty() && weapon != r.weapon()) SCOPED.put(player.getUUID(), new Raised(now, weapon));
    }

    private Scoping() {
    }

    /** The sheet's Zoom, 1 for anything that is not a valid weapon. */
    public static double zoomOf(ItemStack stack) {
        Sheet sheet = Firing.sheetOf(stack);
        return sheet == null ? 1 : Math.max(1, sheet.get(Stat.ZOOM));
    }

    /** The weapon a holder would look down: the main hand's if it has the Zoom for it, else the other hand's, else nothing. */
    public static ItemStack scopeWeapon(LivingEntity holder) {
        for (ItemStack stack : new ItemStack[]{holder.getMainHandItem(), holder.getOffhandItem()}) {
            if (stack.getItem() instanceof WeaponItem && zoomOf(stack) >= MIN_ZOOM) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean may(Player player) {
        return player.isAlive() && !player.isSpectator() && !scopeWeapon(player).isEmpty();
    }

    /** A client's request to look down the scope or to stop. Returns what the server now holds for that player. */
    public static boolean set(Player player, boolean on) {
        return set(player, on, player.level().getGameTime());
    }

    /** The same at a given game time. Asking again while already looking changes nothing: the first asking is the one that counts. */
    public static boolean set(Player player, boolean on, long now) {
        if (on && may(player)) {
            Raised r = SCOPED.get(player.getUUID());
            if (r == null || r.since() > now) SCOPED.put(player.getUUID(), new Raised(now, scopeWeapon(player)));
            else follow(player, now);
        } else SCOPED.remove(player.getUUID());
        return SCOPED.containsKey(player.getUUID());
    }

    /** Whether the player is looking down a scope now: asked for, and still holding a weapon that has one. */
    public static boolean scoped(Player player) {
        if (!SCOPED.containsKey(player.getUUID())) return false;
        if (may(player)) return true;
        SCOPED.remove(player.getUUID());
        return false;
    }

    /** Whether this shot is fired down the scope: the shooter has been scoped for the time raising it takes, and this is the weapon they are looking down. */
    public static boolean scoped(LivingEntity shooter, ItemStack weapon) {
        return scoped(shooter, weapon, shooter.level().getGameTime());
    }

    public static boolean scoped(LivingEntity shooter, ItemStack weapon, long now) {
        if (!(shooter instanceof Player player) || !scoped(player) || scopeWeapon(player) != weapon) return false;
        follow(player, now);
        Raised r = SCOPED.get(player.getUUID());
        return r != null && now - r.since() >= RAISE_TICKS;
    }

    /**
     * Whether the watcher catches the glint of someone looking down a scope where {@code scoped} stands: in the same
     * world, the scoped player not invisible, within the config's range, the watcher's aim within the config's angle of the scoped player's eyes, and
     * nothing that blocks sight between their eyes (glass does not). Ground that is not loaded shows nothing.
     */
    public static boolean sees(Player watcher, Player scoped) {
        double range = WeaponsConfig.GLINT_RANGE.get();
        if (range <= 0 || watcher == scoped || watcher.level() != scoped.level() || scoped.isInvisible()) return false; // the unseen give off no glint (D261)
        Vec3 from = watcher.getEyePosition(), to = scoped.getEyePosition();
        Vec3 line = to.subtract(from);
        double distance = line.length();
        if (distance > range || distance < 1e-6) return false;
        if (watcher.getLookAngle().dot(line.scale(1 / distance)) < Math.cos(Math.toRadians(WeaponsConfig.GLINT_ANGLE.get())) - 1e-9) return false;
        Level level = watcher.level();
        for (double d = 0; d <= distance; d += 8) { // a sight line is never followed into chunks that would have to be loaded for it
            Vec3 p = from.add(line.scale(d / distance));
            if (!level.hasChunk((int) Math.floor(p.x) >> 4, (int) Math.floor(p.z) >> 4)) return false;
        }
        return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, watcher)).getType() == HitResult.Type.MISS;
    }

    /** A few times a second: forget anyone who may no longer be scoped, and tell each player who would see a glint where it is. */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SCOPED.isEmpty()) return;
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % GLINT_EVERY != 0) return;
        round(server);
    }

    /** One round of the above. */
    public static void round(MinecraftServer server) {
        double range = WeaponsConfig.GLINT_RANGE.get();
        java.util.List<ServerPlayer> changed = new java.util.ArrayList<>();
        for (Iterator<UUID> it = SCOPED.keySet().iterator(); it.hasNext(); ) {
            ServerPlayer scoped = server.getPlayerList().getPlayer(it.next());
            if (scoped == null || !may(scoped)) {
                it.remove();
                continue;
            }
            changed.add(scoped);
            if (range <= 0) continue;
            for (ServerPlayer watcher : scoped.serverLevel().players()) {
                if (watcher == scoped || watcher.distanceToSqr(scoped) > (range + 2) * (range + 2)) continue; // the cheap test first
                if (sees(watcher, scoped)) WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher), new GlintPacket(scoped.getId(), scoped.getEyePosition()));
            }
        }
        for (ServerPlayer p : changed) follow(p, p.level().getGameTime()); // after the walk: this may put a fresh entry in the map
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SCOPED.remove(event.getEntity().getUUID());
    }
}
