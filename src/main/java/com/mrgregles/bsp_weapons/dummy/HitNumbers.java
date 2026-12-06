package com.mrgregles.bsp_weapons.dummy;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The figures that jump off a Test Dummy when it is hit (D294), as a client has been told of them: which dummy, how
 * much, whether critical, where on it, and when. A bounded number of them, each kept for under a second. No client
 * class is used here, so the packet that fills it loads on a server too.
 */
public final class HitNumbers {
    /** Milliseconds a number is shown for. */
    public static final long LIFE = 900;
    /** The most numbers kept at once; past it the oldest go. */
    public static final int MAX = 64;

    public record Number(int dummy, float amount, boolean crit, float x, float y, float z, long at) {
    }

    private static final List<Number> NUMBERS = new ArrayList<>();

    private HitNumbers() {
    }

    public static synchronized void add(int dummy, float amount, boolean crit, float x, float y, float z, long now) {
        prune(now);
        while (NUMBERS.size() >= MAX) NUMBERS.remove(0);
        NUMBERS.add(new Number(dummy, amount, crit, x, y, z, now));
    }

    /** The numbers still showing for this dummy. */
    public static synchronized List<Number> of(int dummy, long now) {
        prune(now);
        if (NUMBERS.isEmpty()) return List.of();
        List<Number> out = new ArrayList<>();
        for (Number n : NUMBERS) if (n.dummy() == dummy) out.add(n);
        return out;
    }

    public static synchronized int count(long now) {
        prune(now);
        return NUMBERS.size();
    }

    public static synchronized void clear() {
        NUMBERS.clear();
    }

    private static void prune(long now) {
        for (Iterator<Number> i = NUMBERS.iterator(); i.hasNext(); ) {
            Number n = i.next();
            if (now - n.at() > LIFE || now < n.at()) i.remove();
        }
    }
}
