package com.mrgregles.bsp_weapons.weapon;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The glints this client has been told of (D224): where each is and until when. The server repeats a glint for as long
 * as it would be seen, so one that is not repeated fades by itself. Holds no more than {@link #MAX}.
 */
public final class Glints {
    public static final int MAX = 64;
    /** Milliseconds a glint lasts after the server last named it: a little more than two of the server's looks. */
    public static final long LIFE = 50L * Scoping.GLINT_EVERY * 2 + 150;
    private static final Map<Integer, Glint> SEEN = new ConcurrentHashMap<>();

    public record Glint(Vec3 at, long until) {
    }

    private Glints() {
    }

    public static void seen(int who, Vec3 at, long nowMillis) {
        if (SEEN.size() >= MAX && !SEEN.containsKey(who)) SEEN.values().removeIf(g -> g.until() < nowMillis);
        if (SEEN.size() < MAX || SEEN.containsKey(who)) SEEN.put(who, new Glint(at, nowMillis + LIFE));
    }

    /** The glints still alight. */
    public static List<Glint> alight(long nowMillis) {
        SEEN.values().removeIf(g -> g.until() < nowMillis);
        return new ArrayList<>(SEEN.values());
    }

    public static void clear() {
        SEEN.clear();
    }
}
