package com.mrgregles.bsp_weapons.turret;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * How the Turret Assembler's two arms, its hatch and its lights move through a job (D742, D745), in sixteenths of a block about
 * the middle of its floor, the console to +z and the hatch at the back. One arm lifts each part through the hatch and sets it in
 * place, then the other, which swung round meanwhile, welds it. Taking a turret apart is the same run backwards. It is worked out
 * from the job's progress alone, so every client shows the same and a machine an EMP holds stands still.
 */
public final class RingBay {
    /** The arms' two lengths, how far out their shoulders ride on the ring and how high, and the size of the turret between them. */
    public static final float UPPER = 8.4f, FORE = 8.6f, RAIL = 12.4f, HANG = 25.4f, SIZE = 0.86f;
    /** How much higher than the floor the turret's underside is: its base is not there, so its deck is where the plate is. */
    public static final float PLATE = 5 - 6 * SIZE;
    /** Within a part's share of the job: when the claw has it, when it is set in place, and when the weld starts and ends. */
    public static final float GRIPPED = 0.15f, PLACED = 0.72f, WELDED = 0.93f;
    /** The carrying arm's hand through one part: how far through, how far out from the middle, how high. */
    private static final float[][] PATH = {{0, 13.4f, 20}, {0.14f, 13.4f, 8.6f}, {0.2f, 13.4f, 8.6f}, {0.42f, 13.4f, 21}, {0.6f, 4.2f, 22}, {0.7f, 4.2f, 20.6f}, {0.74f, 4.2f, 20.6f}, {0.8f, 4.2f, 22}, {1, 13.4f, 20}};
    /** The welding arm's place on the ring, to one side and the other by turns. */
    private static final float SIDE = (float) Math.PI * 0.42f;

    /** An arm: where on the ring, how far out from the middle and how high its hand is. */
    public record Arm(float angle, float out, float high) {
        /** The shoulder's and the elbow's bends, in radians. */
        public float[] bends() {
            float x = RAIL - out, h = HANG - high, d = clamp((float) Math.hypot(x, h), 1, UPPER + FORE - 0.02f);
            float shoulder = (float) (Math.atan2(x, h) + Math.acos(clamp((UPPER * UPPER + d * d - FORE * FORE) / (2 * UPPER * d), -1, 1)));
            float elbow = (float) (Math.PI - Math.acos(clamp((UPPER * UPPER + FORE * FORE - d * d) / (2 * UPPER * FORE), -1, 1)));
            return new float[]{shoulder, -elbow};
        }

        /** The frames of its mount on the ring, its upper arm and its forearm. */
        public Matrix4f[] frames() {
            float[] b = bends();
            Matrix4f mount = new Matrix4f().rotateY(angle), upper = new Matrix4f(mount).translate(0, HANG, RAIL).rotateX(b[0]), fore = new Matrix4f(upper).translate(0, -UPPER, 0).rotateX(b[1]);
            return new Matrix4f[]{mount, upper, fore};
        }

        /** Where its hand is. */
        public Vector3f hand() {
            return frames()[2].transformPosition(new Vector3f(0, -FORE, 0));
        }
    }

    /**
     * The machine at one moment. {@code placed} parts stand on the plate; {@code carried} is the number of the part in the claw, or
     * -1; {@code hatch} is how far open it is and {@code weld} how hard the torch burns, both 0 to 1.
     */
    public record Moment(Arm carrier, Arm welder, int placed, int carried, float hatch, float weld) {
    }

    private RingBay() {
    }

    /** At rest, both hands folded in over their mounts. */
    public static final Moment REST = new Moment(new Arm((float) Math.PI, 13.4f, 20), new Arm(SIDE, 13.4f, 20), 0, -1, 0, 0);

    /**
     * The machine at {@code progress} (0 to 1) of building a turret of {@code parts} parts; {@code low} says the turret is the
     * Mantis, whose welds are lower down, and {@code sway} is the torch's small wander, in radians of its beat.
     */
    public static Moment at(float progress, int parts, boolean low, float sway) {
        float through = clamp(progress, 0, 1) * parts;
        int step = Math.min(parts - 1, (int) through);
        float f = through - step, out = PATH[0][1], high = PATH[0][2];
        for (int i = 1; i < PATH.length; i++) {
            if (f > PATH[i][0]) continue;
            float[] a = PATH[i - 1], b = PATH[i];
            float q = (f - a[0]) / (b[0] - a[0]);
            out = mix(a[1], b[1], q);
            high = mix(a[2], b[2], q);
            break;
        }
        float side = step % 2 == 0 ? SIDE : -SIDE, was = step == 0 ? side : -side;
        float weld = clamp((f - PLACED) / 0.05f, 0, 1) * (1 - clamp((f - WELDED) / 0.07f, 0, 1));
        float in = Math.max(weld, clamp((f - 0.6f) / 0.12f, 0, 1) * (f < WELDED ? 1 : 1 - (f - WELDED) / 0.07f));
        Arm welder = new Arm(mix(was, side, f / 0.55f), 13.4f + (8.4f + (float) Math.sin(sway) * 0.7f - 13.4f) * in, 21.6f + ((low ? 17.6f : 20.2f) - 21.6f) * weld);
        float hatch = clamp(f / 0.06f, 0, 1) * (1 - clamp((f - 0.36f) / 0.08f, 0, 1));
        return new Moment(new Arm((float) Math.PI, out, high), welder, f >= PLACED ? step + 1 : step, f > GRIPPED && f < PLACED ? step : -1, hatch, weld);
    }

    private static float clamp(float v, float least, float most) {
        return Math.max(least, Math.min(most, v));
    }

    private static float mix(float a, float b, float q) {
        float s = clamp(q, 0, 1);
        return a + (b - a) * s * s * (3 - 2 * s);
    }
}
