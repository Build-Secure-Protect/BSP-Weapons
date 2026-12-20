package com.mrgregles.bsp_weapons.client;

import com.mrgregles.bsp_weapons.network.MotionPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.event.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The moves the server has told this client of (WP-14a): for each entity, each hand's last shots and last reload, stamped on this
 * client's own animation clock. The animation reads them; nothing here is a rule. The reload's dip itself is read from the weapon
 * ({@code Firing.reloadSeconds}); the reload kept here is for the drum's snap back as it ends. Kept for the world they were told
 * in only: forgotten when the client lets a world go and on leaving the server; an entry no move has touched for a minute is dropped.
 */
public final class WeaponMotion {
    /** One entity's moves, by hand (main, off): the clock time each began, to the frame, and how long a reload lasts. */
    public static final class Moves {
        public final double[] fireAt = {-1e9, -1e9}, fireBefore = {-1e9, -1e9}, reloadAt = {-1, -1};
        public final int[] reloadTicks = new int[2];
        public double touched;
    }

    private static final Map<Integer, Moves> MOVES = new HashMap<>();
    /** Moves told since the last frame began, stamped as the next frame begins: the frame they are first drawn in. */
    private static final List<MotionPacket> PENDING = new ArrayList<>();
    private static final double FORGET_AFTER = 20 * 60;
    /** The animation clock: ticks counted while a world is shown and the game runs. The level's own game time is the server's and is pulled back when the server lags, so a kick or a snap could play twice on it. */
    private static long clockTicks;
    private static double prunedAt;

    private WeaponMotion() {
    }

    /** The clock counts a tick at the end of each of the client's ticks, not while the game is paused or no world is shown. */
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase == TickEvent.Phase.END && mc.level != null && !mc.isPaused()) clockTicks++;
    }

    /** The animation clock now, in ticks, to the frame. */
    public static double now(float partial) {
        return clockTicks + partial;
    }

    /** A move the server sent: held until the next frame begins, then stamped with that frame's time, so a kick's rise is never skipped. */
    public static void seen(MotionPacket p) {
        if (Minecraft.getInstance().level == null) return;
        if (PENDING.size() < 1024) PENDING.add(p);
    }

    /** A frame begins at {@code now} on the animation clock: the moves told since the last are stamped now. */
    public static void newFrame(double now) {
        if (now - prunedAt >= 20) { // at most once a second
            prunedAt = now;
            MOVES.values().removeIf(m -> now - m.touched > FORGET_AFTER);
        }
        for (MotionPacket p : PENDING) stamp(p, now);
        PENDING.clear();
    }

    private static void stamp(MotionPacket p, double at) {
        if (p.hand() != MotionPacket.MAIN && p.hand() != MotionPacket.OFF) return; // a weapon in no hand moves nothing drawn
        Moves m = MOVES.computeIfAbsent(p.who(), k -> new Moves());
        m.touched = at;
        int h = p.hand();
        switch (p.move()) {
            case MotionPacket.RELOAD -> { m.reloadAt[h] = at; m.reloadTicks[h] = p.ticks(); }
            case MotionPacket.FIRE -> { // each hand's shots its own, so two pistols kick apart
                m.fireBefore[h] = m.fireAt[h];
                m.fireAt[h] = at;
            }
            default -> { // an overheat lock: its pulse is read from the weapon itself (Firing.locked)
            }
        }
    }

    /** Seconds since a hand's last shot (or the one before), {@code now} on the animation clock; NaN for a hand that is no hand. */
    public static double sinceShot(Moves m, int hand, boolean before, double now) {
        if (hand != MotionPacket.MAIN && hand != MotionPacket.OFF) return Double.NaN;
        return (now - (before ? m.fireBefore[hand] : m.fireAt[hand])) / 20.0;
    }

    /** Ticks since a hand's last reload ended, by what the server said of it, {@code now} on the animation clock; NaN for none. */
    public static double sinceReloadEnd(Moves m, int hand, double now) {
        if (hand != MotionPacket.MAIN && hand != MotionPacket.OFF || m.reloadAt[hand] < 0) return Double.NaN;
        return now - (m.reloadAt[hand] + m.reloadTicks[hand]);
    }

    /** An entity's moves in the world shown now, or null for none. */
    @Nullable
    public static Moves of(int entity) {
        return MOVES.get(entity);
    }

    /** The client let a world go (a change of world, a respawn) or left the server: an id in the next world is another entity. */
    public static void forget() {
        MOVES.clear();
        PENDING.clear();
        prunedAt = 0;
        LauncherRenderer.forget(); // the drums' snaps, kept by entity too
    }
}
