package com.mrgregles.bsp_weapons.fabricator;

import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.BlankEngramItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Where the Gantry Printer's moving pieces are at a moment of a job (R25, R26): plain maths with no client class in it, so
 * the renderer, the spark particles and the tests read the same numbers. Positions are in the model's voxels as
 * {@code tools/gen_block_models.py} draws the machine: x 0 to 32 from the tower to the console, y up, z 0 at the front and
 * 16 at the back, sixteen to a block.
 */
public final class JobLook {
    /** The parked bridge's z, the parked head's x and the underside of its nozzle, as the item's model shows them. */
    public static final float PARKED_Z = 12, PARKED_X = 23, PARKED_Y = 9;
    /** The top of the bed, where a product's first step lies. */
    public static final float BED_Y = 7;
    /** Ticks the finished product flies to the tray, and ticks it then lies there (R25: two seconds). */
    public static final int LANDING = 12, LYING = 40;
    /** The engram's glyph, a dot at a time, on the Slate's ten by ten grid. */
    public static final int[][] GLYPH = {{1, 1}, {3, 1}, {5, 1}, {7, 1}, {1, 3}, {3, 3}, {5, 3}, {1, 5}, {7, 5}, {1, 7}, {3, 7}, {5, 7}, {7, 7}, {7, 3}};
    /** Where the Slate lies on the bed. */
    public static final float SLATE_X = 11, SLATE_Z = 3;

    /** What grows on the bed (R26), with the number of steps it grows in. */
    public enum Build {
        PART(3), CHIP(3), ENGRAM(GLYPH.length), CORE(4), STACK(3);

        public final int steps;

        Build(int steps) {
            this.steps = steps;
        }
    }

    // ---- the card reader on the console's top (R7), as READER in tools/gen_block_models.py -------------------------------------------------

    /** What stands in the reader, as clients are told it. */
    public static final int NO_CARD = 0, BLANK_CARD = 1, WRITTEN_CARD = 2;
    /** The reader's lamp: dark, waiting (teal), its job running (gold), short of charge (red). */
    public static final int LAMP_DARK = 0, LAMP_WAITS = 1, LAMP_RUNS = 2, LAMP_SHORT = 3;
    /** The reader's block and its lamp, each as x, y, z of the near lower corner and then of the far upper one. */
    public static final float[] READER = {27.9f, 10, 4.8f, 31.1f, 11.4f, 6.6f}, LAMP = {29, 10.4f, 4.6f, 30, 11.1f, 4.8f};
    /** The card's own pixels, as its item is drawn: fourteen by ten, this large in the reader. */
    public static final int CARD_COLUMNS = 14, CARD_ROWS = 10;
    public static final float PIXEL = 3 / 16f, CARD_X = 28.1875f, CARD_Z = 5.7f, CARD_BOTTOM = 10.9f;
    /** The holes of a written card, column and row from its upper left, as {@code job_card} in tools/gen_part_models.py punches them. */
    public static final int[][] HOLES = {{2, 3}, {4, 5}, {6, 2}, {8, 6}, {10, 4}, {12, 3}, {4, 7}, {10, 7}, {6, 5}};
    /** WRITE's dip: ticks down and back, how deep, and the tick at the bottom when the holes are punched and the click sounds. */
    public static final int DIP_TICKS = 10, PUNCH_TICK = 5;
    public static final float DIP = 1.6f;

    /** How far down the card is {@code age} ticks into a dip; 0 with no dip under way. */
    public static float dip(float age) {
        return age <= 0 || age >= DIP_TICKS ? 0 : DIP * Mth.sin(Mth.PI * age / DIP_TICKS);
    }

    /** Whether the card shows its holes: a written one, but in WRITE's dip only once it has been to the bottom. */
    public static boolean punched(int card, float age) {
        return card == WRITTEN_CARD && !(age >= 0 && age < PUNCH_TICK);
    }

    private JobLook() {
    }

    public static Build of(ItemStack product) {
        if (product.getItem() instanceof PartItem) return Build.PART;
        if (product.getItem() instanceof AugmentChipItem) return Build.CHIP;
        if (product.getItem() instanceof EngramItem || product.getItem() instanceof BlankEngramItem || product.getItem() instanceof com.mrgregles.bsp_weapons.item.TurretEngramItem) return Build.ENGRAM;
        if (product.getItem() instanceof CoreItem) return Build.CORE;
        return Build.STACK;
    }

    /** How many of the build's steps stand finished at progress {@code p} (0 to 1): none at the start, all of them a little before the end. */
    public static int done(Build build, float p) {
        return Mth.clamp((int) Math.floor(p * (build.steps + 0.5f)), 0, build.steps);
    }

    /** How far the head has left its parking place: 0 parked, 1 at work; it runs out over the job's first sixteenth and home over its last. */
    static float out(float p) {
        return Mth.clamp(p * 16, 0, 1) * Mth.clamp((1 - p) * 16, 0, 1);
    }

    /** The head's x (its left edge; the head is two voxels square) at progress {@code p}. */
    public static float headX(Build build, float p) {
        return Mth.lerp(out(p), PARKED_X, workX(build, p));
    }

    /** The head's and the bridge's z (their front edge) at progress {@code p}. */
    public static float headZ(Build build, float p) {
        return Mth.lerp(out(p), PARKED_Z, workZ(build, p));
    }

    /**
     * The underside of the nozzle at progress {@code p}: a voxel over the step being made, so it rises with the work and
     * never sinks into what stands finished; it leaves and regains its parked height only near its parking place, clear of
     * every product.
     */
    public static float headY(Build build, float p) {
        float work = build == Build.ENGRAM ? BED_Y + 1 : BED_Y + 1 + Math.min(done(build, p), build.steps - 1);
        return Mth.lerp(Mth.clamp(out(p) * 4, 0, 1), PARKED_Y, work);
    }

    private static float workX(Build build, float p) {
        if (build == Build.ENGRAM) return SLATE_X + dot(p, 0) - 0.5f;
        float within = (p * build.steps) % 1;
        return 10 + 11 * (0.5f - 0.5f * Mth.cos(within * Mth.PI * 8));
    }

    private static float workZ(Build build, float p) {
        if (build == Build.ENGRAM) return SLATE_Z + dot(p, 1) - 0.5f;
        float within = (p * build.steps) % 1;
        return 5 + 2 * ((int) Math.floor(within * 8) % 4);
    }

    /** The glyph dot under the nozzle, gliding from each dot to the next as it is written. */
    private static float dot(float p, int axis) {
        float at = Mth.clamp(p * (GLYPH.length + 0.5f), 0, GLYPH.length - 1);
        int i = (int) Math.floor(at), j = Math.min(GLYPH.length - 1, i + 1);
        return Mth.lerp(Mth.clamp((at - i) * 2, 0, 1), GLYPH[i][axis], GLYPH[j][axis]);
    }

    /** Where the finished product is {@code e} (0 to 1) of the way from the bed to the tray, lifting over the console on the way. */
    public static Vec3 landing(float e) {
        float s = e * e * (3 - 2 * e);
        return new Vec3(Mth.lerp(s, 16, 29.5f), Mth.lerp(s, 8, 11.3f) + Mth.sin(Mth.PI * s) * 5, Mth.lerp(s, 7.5f, 13.5f));
    }

    /** A voxel position of a machine at {@code pos} facing {@code facing}, in the world. */
    public static Vec3 world(BlockPos pos, Direction facing, double x, double y, double z) {
        double mx = x / 16 - 0.5, mz = (16 - z) / 16 - 0.5; // the model's front is its south face
        double turn = Math.toRadians(-facing.toYRot()), cos = Math.cos(turn), sin = Math.sin(turn);
        return new Vec3(pos.getX() + 0.5 + mx * cos + mz * sin, pos.getY() + y / 16, pos.getZ() + 0.5 - mx * sin + mz * cos);
    }
}
