package com.mrgregles.bsp_weapons.enhancer;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where the Spire's moving pieces are at a moment of an operation (R17 to R19): plain maths with no client class in it, so
 * the renderer, the sparks and the tests read the same numbers. Positions are in the model's voxels as
 * {@code tools/gen_block_models.py} draws the machine: x 0 to 16 from the Core hatch to the repair hopper, y 0 to 32 up
 * through both spaces, z 0 at the front. Progress runs 0 to 1 over {@link WeaponEnhancerBlockEntity#WORKING_TICKS}; below 0
 * the machine is idle.
 */
public final class SpireLook {
    /** The ring's height parked under the arm, and the lowest it runs: the foot of the standing weapon. */
    public static final float PARKED_Y = 24, LOW_Y = 9;
    /** The middle of the standing weapon, where every flight ends or starts. */
    public static final Vec3 HEART = new Vec3(8, 15, 5);
    /** The drum's front bay, the Core hatch on the left and the repair hopper on the right. */
    public static final Vec3 DRUM = new Vec3(8, 30, 2), HATCH = new Vec3(-0.5, 4, 8), HOPPER = new Vec3(16.5, 4, 8);
    /** The drum's axis. */
    public static final float DRUM_X = 8, DRUM_Z = 5;
    /** The ledge's hinge, the base's front top edge (D634, R4); it reaches {@link #LEDGE_DEPTH} out in front, {@link #LEDGE_HALF} either side of the middle. */
    public static final Vec3 LEDGE_HINGE = new Vec3(8, 6.5, 0);
    public static final float LEDGE_DEPTH = 3, LEDGE_HALF = 4;
    /** Where the book lies on the ledge folded out, and where the motes end (R5). */
    public static final Vec3 BOOK = new Vec3(8, 7.45, -1.3);
    /** The book as drawn there, at {@link #BOOK_SCALE}: shut, half its width (the pages a little proud on one side), height and depth. */
    public static final float BOOK_SCALE = 1.2f, SHUT_HALF_W = 1.1f, PAGES_HALF_W = 1.15f, SHUT_HALF_H = 0.3f, SHUT_HALF_D = 1.4f;
    /** Ticks the ledge takes to fold out or away: a third of a second (R4). */
    public static final float FOLD_TICKS = 20 / 3f;
    /** The motes that spiral off the weapon into the book (R5), and the progress at which the book shuts as the chime sounds. */
    public static final int MOTES = 14;
    public static final float BOOK_SHUTS = 0.8f;

    private SpireLook() {
    }

    /** The ring's underside: parked when idle, twice down the weapon's length and back while working (R17). */
    public static float ringY(float p) {
        if (p <= 0 || p >= 1) return PARKED_Y;
        return PARKED_Y - (PARKED_Y - LOW_Y) * (0.5f - 0.5f * Mth.cos(p * Mth.TWO_PI * 2));
    }

    /** The drum's turn in degrees: one whole turn eased in and out, so its bays end where they began (R18). */
    public static float drumTurn(float p) {
        if (p <= 0 || p >= 1) return 0;
        return 360 * p * p * (3 - 2 * p);
    }

    /** How far the item going into the weapon has flown (0 to 1), or -1 while none is in the air. */
    public static float flightIn(int operation, float p) {
        return switch (operation) {
            case Enhancing.FIT, Enhancing.OP_UPGRADE, Enhancing.OP_REPAIR -> within(p, 0.15f, 0.6f);
            case Enhancing.SWAP -> within(p, 0.5f, 0.85f);
            default -> -1;
        };
    }

    /** How far the item leaving the weapon has flown (0 to 1), or -1 while none is in the air. */
    public static float flightOut(int operation, float p) {
        return switch (operation) {
            case Enhancing.REMOVE, Enhancing.OP_UPGRADE -> within(p, 0.15f, 0.6f);
            case Enhancing.SWAP -> within(p, 0.1f, 0.45f);
            default -> -1;
        };
    }

    /** The progress at which the incoming item reaches the weapon, or -1 for an operation that brings none. */
    public static float landsAt(int operation) {
        return switch (operation) {
            case Enhancing.FIT, Enhancing.OP_UPGRADE, Enhancing.OP_REPAIR -> 0.6f;
            case Enhancing.SWAP -> 0.85f;
            case Enhancing.OP_EXTRACT -> BOOK_SHUTS; // the book shuts and the chime sounds there (R5)
            default -> -1;
        };
    }

    /** Where the landing chime and its sparks are: at the book for EXTRACT, at the weapon's middle for the rest. */
    public static Vec3 landing(int operation) {
        return operation == Enhancing.OP_EXTRACT ? BOOK : HEART;
    }

    /**
     * How far the ledge is folded out, 0 (flat against the front) to 1 (level), {@code ticks} after the book in BOOK came or
     * went, starting from where it was then ({@code from}): it moves the whole way in {@link #FOLD_TICKS} (R4).
     */
    public static float fold(float from, boolean out, float ticks) {
        float step = Math.max(0, ticks) / FOLD_TICKS;
        return out ? Math.min(1, from + step) : Math.max(0, from - step);
    }

    /** The ledge's turn about its hinge in degrees for a fold: 90, hanging down the front, to 0, level, eased. */
    public static float ledgeAngle(float fold) {
        float f = Mth.clamp(fold, 0, 1);
        return 90 * (1 - f * f * (3 - 2 * f));
    }

    /** Whether the book lies on the ledge: only once it is nearly level. */
    public static boolean bookOnLedge(float fold) {
        return fold >= 0.95f;
    }

    /** Whether the book on the ledge lies shut and glowing: a filled one, but open while EXTRACT is still taking into it (R5). */
    public static boolean bookShut(boolean enchanted, int operation, float p) {
        return enchanted && !(operation == Enhancing.OP_EXTRACT && p >= 0 && p < BOOK_SHUTS);
    }

    /**
     * Mote {@code i} of {@link #MOTES} at progress {@code p} of an EXTRACT: spiralling off the weapon's middle, narrowing,
     * down through the middle of the book (R5); null when it is not in the air.
     */
    @javax.annotation.Nullable
    public static Vec3 mote(int i, float p) {
        float e = within(p, 0.15f + i * 0.02f, 0.6f + i * 0.014f); // the last is down before the book shuts (D638)
        if (e < 0) return null;
        double a = (double) i / MOTES * Math.PI * 2 + e * 5, rad = 2.5 * (1 - e) + 0.4;
        return new Vec3(HEART.x + Math.cos(a) * rad, HEART.y + (BOOK.y - HEART.y) * e, HEART.z - Math.sin(a) * rad + (BOOK.z - HEART.z) * e);
    }

    private static float within(float p, float from, float to) {
        if (p <= from || p >= to) return -1;
        float e = (p - from) / (to - from);
        return e * e * (3 - 2 * e);
    }

    /** Where an operation's item meets the block: chips at the drum, Cores at the hatch, repair material at the hopper (R19). */
    public static Vec3 port(int operation) {
        return switch (operation) {
            case Enhancing.OP_UPGRADE -> HATCH;
            case Enhancing.OP_REPAIR -> HOPPER;
            default -> DRUM;
        };
    }

    /** A point {@code e} of the way from {@code from} to {@code to}, lifted in an arc: low for a chip dropping from the drum, high for the sides. */
    public static Vec3 path(Vec3 from, Vec3 to, float e, int operation) {
        double arc = port(operation) == DRUM ? 2 : 10;
        return new Vec3(Mth.lerp(e, from.x, to.x), Mth.lerp(e, from.y, to.y) + Math.sin(Math.PI * e) * arc, Mth.lerp(e, from.z, to.z));
    }

    /** The flown item's size: whole for most of the way, shrinking to nothing over the last of it as it enters the weapon ({@code e} counted towards the weapon). */
    public static float size(float towardsWeapon) {
        return towardsWeapon < 0.85f ? 1 : Math.max(0, 1 - (towardsWeapon - 0.85f) / 0.15f);
    }
}
