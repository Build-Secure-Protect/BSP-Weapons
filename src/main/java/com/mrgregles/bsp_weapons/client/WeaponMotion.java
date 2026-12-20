package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.network.MotionPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * The moves the server has told this client of (WP-14a): for each entity, its last shot and the reload and overheat lock under
 * way, by the client's game time, and which hand holds the weapon. The animation driver (14b) reads them; nothing here is a rule.
 * Kept for the world they were told in only: forgotten when the client lets a world go and on leaving the server, so no old world
 * is held in memory; an entry no move has touched for a minute is dropped.
 */
public final class WeaponMotion {
    /** One entity's moves: the game time each began, to the frame (the last two shots; a reload or lock -1 for none), how long a reload or lock lasts, and the hand of the last move. */
    public static final class Moves {
        public double fireAt = -1e9, fireBefore = -1e9, reloadAt = -1, lockAt = -1;
        public long touched;
        public int reloadTicks, lockTicks, hand = MotionPacket.NONE;
    }

    private static final Map<Integer, Moves> MOVES = new HashMap<>();
    private static final long FORGET_AFTER = 20 * 60;
    private static long prunedAt;

    private WeaponMotion() {
    }

    /** A move the server sent: noted against its entity at this client's game time. */
    public static void seen(MotionPacket p) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        double at = now + Minecraft.getInstance().getPartialTick(); // to the frame, so a kick's rise is never skipped
        if (now - prunedAt >= 20 || now < prunedAt) { // at most once a second
            prunedAt = now;
            MOVES.values().removeIf(m -> now - m.touched > FORGET_AFTER || now < m.touched);
        }
        Moves m = MOVES.computeIfAbsent(p.who(), k -> new Moves());
        m.touched = now;
        m.hand = p.hand();
        switch (p.move()) {
            case MotionPacket.RELOAD -> { m.reloadAt = at; m.reloadTicks = p.ticks(); }
            case MotionPacket.LOCK -> { m.lockAt = at; m.lockTicks = p.ticks(); }
            default -> { m.fireBefore = m.fireAt; m.fireAt = at; }
        }
    }

    /** An entity's moves in the world shown now, or null for none. */
    @Nullable
    public static Moves of(int entity) {
        return MOVES.get(entity);
    }

    /** The client let a world go (a change of world, a respawn) or left the server: an id in the next world is another entity. */
    public static void forget() {
        MOVES.clear();
        prunedAt = 0;
        LauncherRenderer.forget(); // the drums' snaps, kept by entity too
    }
}
