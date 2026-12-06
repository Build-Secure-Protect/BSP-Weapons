package com.mrgregles.bsp_weapons.dummy;

/**
 * What a Test Dummy has taken in its present burst (D282, D283, D295). A burst starts with a hit and ends when no hit
 * has come for the quiet time; the next hit after that starts a fresh one. Damage a second is counted from the first
 * hit to the latest: the first hit starts the clock and the hits after it are what is counted, so steady fire reads
 * its true rate from the second hit on. The hearts are a player's twenty health, emptied by the burst and whole again
 * once it has ended. Times are game ticks. No world, entity or client class is used here.
 */
public final class Readings {
    /** A player's health: ten hearts. */
    public static final float HEALTH = 20;
    private int hits;
    private float total, first, last, unarmoured, health = HEALTH;
    private long firstAt, lastAt;
    private boolean crit;
    private long downTicks = -1;

    /** Takes a hit: {@code amount} is what got through, {@code unarmoured} what it was before armour took its share. */
    public void record(long now, float amount, float unarmoured, boolean crit, int quietTicks) {
        if (!Float.isFinite(amount) || amount < 0) amount = 0;
        if (!Float.isFinite(unarmoured) || unarmoured < amount) unarmoured = amount;
        if (hits > 0 && quiet(now, quietTicks)) clear();
        if (hits == 0) {
            first = amount;
            firstAt = now;
        }
        hits++;
        total += amount;
        last = amount;
        lastAt = now;
        this.unarmoured = unarmoured;
        this.crit = crit;
        health = Math.max(0, health - amount);
        if (health <= 0 && downTicks < 0) downTicks = now - firstAt;
    }

    public void clear() {
        hits = 0;
        total = first = last = unarmoured = 0;
        health = HEALTH;
        firstAt = lastAt = 0;
        crit = false;
        downTicks = -1;
    }

    /** Whether the burst has ended: there is one, and its latest hit is more than the quiet time ago. */
    public boolean quiet(long now, int quietTicks) {
        return hits > 0 && now - lastAt > quietTicks;
    }

    /** Damage a second over the burst, or -1 when it cannot be told yet (fewer than two hits, or all in one tick). */
    public float perSecond() {
        return hits >= 2 && lastAt > firstAt ? (total - first) / ((lastAt - firstAt) / 20f) : -1;
    }

    /** The health the hearts show: what the burst has left, and whole again once it has ended. */
    public float health(long now, int quietTicks) {
        return quiet(now, quietTicks) ? HEALTH : health;
    }

    /** Seconds from the burst's first hit to the one that emptied the hearts, or -1 while they are not empty. */
    public float downSeconds() {
        return downTicks < 0 ? -1 : downTicks / 20f;
    }

    public int hits() {
        return hits;
    }

    public float total() {
        return total;
    }

    public float last() {
        return last;
    }

    public float unarmoured() {
        return unarmoured;
    }

    public boolean crit() {
        return crit;
    }
}
