package com.mrgregles.bsp_weapons.assembler;

import com.mrgregles.bsp_weapons.parts.PartKind;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where the Assembler's moving pieces are at a moment of an operation (R10; D161 to D167): plain maths with no client class
 * in it, so the renderer, the sparks and the tests read the same numbers. Positions are in the model's voxels as
 * {@code tools/gen_block_models.py} draws the machine: x 0 to 32 from the pod to the console, y 0 to 24, z 0 at the front
 * and 16 at the back. Progress runs 0 to 1 over {@link WeaponAssemblerBlockEntity#WORKING_TICKS}; below 0 the machine is idle.
 */
public final class AssemblerLook {
    /** The two arms' middles across the machine, and the shoulder each upper arm turns about. */
    public static final float[] ARM_X = {3, 13};
    public static final float SHOULDER_Y = 23, SHOULDER_Z = 12;
    /** From the shoulder to the elbow joint when folded (a voxel down, five and a half forward), and the forearm's length from the elbow to the tip's end. */
    public static final float ELBOW_DOWN = 1, ELBOW_FORWARD = 5.5f, FOREARM = 8;
    /** How far the upper arm pitches down and the forearm swings in at the deepest of a dip, in degrees. */
    public static final float PITCH = 35, SWING = 30;
    /** The top of the lit plate, and the middle of the weapon lying on it under the dome. */
    public static final float PLATE_Y = 9;
    public static final Vec3 DOME = new Vec3(8, 10.1, 6);
    /** A weapon's voxel under the dome, in the machine's voxels: the forty-voxel pistol lies twelve long. */
    public static final float WEAPON_VOXEL = 0.3f;
    /** When the parts have closed into the weapon (ASSEMBLE) and when the weapon opens into its parts (TAKE APART). */
    public static final float JOINED_AT = 0.7f, OPENS_AT = 0.3f;
    /** How much further out than its place a part floats when fully spread, and how high it floats, in the machine's voxels. */
    public static final float SPREAD = 0.3f, LIFT = 4;

    /** The hologram's middle, over the console and in front of its panel, and the size of a weapon's voxel in it (R11; D166). */
    public static final Vec3 HOLO = new Vec3(24, 20, 7);
    public static final float HOLO_VOXEL = 0.18f;
    /** The hologram's colour and how much of it shows through. */
    public static final int HOLO_COLOUR = 0x5AE0D0;
    public static final float HOLO_ALPHA = 0.5f;

    private AssemblerLook() {
    }

    /** How deep the arms are in a dip, 0 folded to 1 at the work: two dips in an operation, at a quarter and three quarters of it. */
    public static float dip(float p) {
        if (p <= 0 || p >= 1) return 0;
        return 0.5f - 0.5f * Mth.cos(p * Mth.TWO_PI * 2);
    }

    /** The end of an arm's tip ({@code arm} 0 the left, 1 the right) at progress {@code p}. */
    public static Vec3 tip(int arm, float p) {
        float d = dip(p), pitch = PITCH * d * Mth.DEG_TO_RAD, swing = SWING * d * Mth.DEG_TO_RAD;
        float elbowY = -ELBOW_DOWN * Mth.cos(pitch) - ELBOW_FORWARD * Mth.sin(pitch);
        float elbowForward = -ELBOW_DOWN * Mth.sin(pitch) + ELBOW_FORWARD * Mth.cos(pitch);
        float inward = arm == 0 ? 1 : -1;
        return new Vec3(ARM_X[arm] + inward * FOREARM * Mth.sin(swing), SHOULDER_Y + elbowY - FOREARM * Mth.cos(swing), SHOULDER_Z - elbowForward);
    }

    private static final net.minecraft.resources.ResourceLocation RIFLE = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "pulse_repeater_rifle");
    /** The lengths the weapons are drawn to in voxels, and the model units the rifle's voxel takes (tools/gen_part_models.py: the rifle is 63 voxels with its longest stock, by which every rifle model is placed, and would overrun a model). */
    public static final float PISTOL_LENGTH = 40, RIFLE_LENGTH = 63, RIFLE_UNIT = 0.75f;
    private static final net.minecraft.resources.ResourceLocation LANCE = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "longshot_lance");
    /** The Longshot Lance: 83 voxels with its longest stock, drawn at 0.57 model units a voxel. */
    public static final float LANCE_LENGTH = 83, LANCE_UNIT = 0.57f;

    private static final net.minecraft.resources.ResourceLocation DRIVER = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "mag_driver");
    /** The Mag Driver: 121 voxels, drawn at 0.39 model units a voxel. */
    public static final float DRIVER_LENGTH = 121, DRIVER_UNIT = 0.39f;

    private static final net.minecraft.resources.ResourceLocation ARC = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "arc_disruptor");
    /** The Arc Disruptor: 84 voxels with its longest stock and emitter, drawn at 0.56 model units a voxel. */
    public static final float ARC_LENGTH = 84, ARC_UNIT = 0.56f;

    private static final net.minecraft.resources.ResourceLocation LAUNCHER = new net.minecraft.resources.ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "siege_launcher");
    /** The Siege Launcher: 183 voxels with the Long Tube, by which every one of its models is placed, drawn at 0.26 model units a voxel. */
    public static final float LAUNCHER_LENGTH = 183, LAUNCHER_UNIT = 0.26f;

    /** A weapon's voxel under the dome and in the hologram as a share of the pistol's: every weapon lies as long as the pistol does. */
    public static float voxel(@javax.annotation.Nullable net.minecraft.resources.ResourceLocation pattern) {
        return RIFLE.equals(pattern) ? PISTOL_LENGTH / RIFLE_LENGTH : LANCE.equals(pattern) ? PISTOL_LENGTH / LANCE_LENGTH : DRIVER.equals(pattern) ? PISTOL_LENGTH / DRIVER_LENGTH : ARC.equals(pattern) ? PISTOL_LENGTH / ARC_LENGTH
                : LAUNCHER.equals(pattern) ? PISTOL_LENGTH / LAUNCHER_LENGTH : 1;
    }

    /** How much the weapon's own item model is scaled to lie at {@link #voxel}: its model is drawn at fewer units a voxel than a part's. */
    public static float fit(@javax.annotation.Nullable net.minecraft.resources.ResourceLocation pattern) {
        return RIFLE.equals(pattern) ? voxel(pattern) / RIFLE_UNIT : LANCE.equals(pattern) ? voxel(pattern) / LANCE_UNIT : DRIVER.equals(pattern) ? voxel(pattern) / DRIVER_UNIT : ARC.equals(pattern) ? voxel(pattern) / ARC_UNIT
                : LAUNCHER.equals(pattern) ? voxel(pattern) / LAUNCHER_UNIT : 1;
    }

    /** Where a part's middle lies from the weapon's middle, in that weapon's own voxels (x its width, y up, z forward). */
    public static Vec3 place(@javax.annotation.Nullable net.minecraft.resources.ResourceLocation pattern, PartKind kind) {
        if (LANCE.equals(pattern)) {
            // measured from the middle of its longest model: the long prongs put that middle well ahead of the Core, and the scope
            // is on the weapon's left side; the stock is a little inside its true place so that, spread, it stays under the dome
            return switch (kind) {
                case CORE -> new Vec3(1.5, 7, -14.5);
                case BARREL -> new Vec3(1.5, 3.5, 23);
                case CELL -> new Vec3(1.5, -1.5, -4);
                case GRIP -> new Vec3(1.5, -4, -25);
                case OPTIC, WARHEAD -> new Vec3(-3, 6.5, -9);
                case STOCK -> new Vec3(1.5, 1.5, -33.5);
                default -> Vec3.ZERO; // a turret's part is on no weapon
            };
        }
        if (DRIVER.equals(pattern)) {
            // measured from the middle of its model (the generator's bounds: x -7 to 14, y -31 to 18, z -38 to 83): the barrel
            // out along the beam, the cell and the stock back in the hook, the grip under the beam, the optic at its sight's side
            return switch (kind) {
                case CORE -> new Vec3(-3.5, 20.5, -22.5);
                case BARREL -> new Vec3(-3.5, 11.5, 27.5);
                case CELL -> new Vec3(-3.5, -5.5, -50.5);
                case GRIP -> new Vec3(-3.5, -1.5, 5.5);
                case OPTIC, WARHEAD -> new Vec3(8, 18.5, 8.5);
                case STOCK -> new Vec3(-3.5, 4.5, -42.5);
                default -> Vec3.ZERO; // a turret's part is on no weapon
            };
        }
        if (ARC.equals(pattern)) {
            // measured from the middle of its longest model (the generator's bounds: x -5 to 5, y -10 to 11, z -29 to 55): the
            // long emitter puts that middle ahead of the cell; the stock a little inside its true place, as the Lance's is
            return switch (kind) {
                case CORE -> new Vec3(0, 5.5, -20);
                case BARREL -> new Vec3(0, 1.5, 13.5);
                case CELL -> new Vec3(0, -5.5, -10.5);
                case GRIP -> new Vec3(0, -5.5, -25.5);
                case OPTIC, WARHEAD -> new Vec3(0, 7, -7);
                case STOCK -> new Vec3(0, 0, -33.5);
                default -> Vec3.ZERO; // a turret's part is on no weapon
            };
        }
        if (LAUNCHER.equals(pattern)) {
            // measured from the middle of the box that holds all nine of its models (the generator's bounds: x -33 to 16, y -14 to
            // 27, z -46 to 136): the drum and the stock block side by side behind the shoulder, the Core in its cradle on top, the
            // grip under the tube, the barrel along the tube's front half and the warhead in its mouth
            return switch (kind) {
                case CORE -> new Vec3(4, 15.5, -44.5);
                case BARREL -> new Vec3(4, 2, 18);
                case CELL -> new Vec3(-14, 0, -68);
                case GRIP -> new Vec3(4, -15, -17);
                case OPTIC, WARHEAD -> new Vec3(4, 2, 56.5);
                case STOCK -> new Vec3(4, -14.5, -68);
                default -> Vec3.ZERO; // a turret's part is on no weapon
            };
        }
        if (!RIFLE.equals(pattern)) return place(kind);
        return switch (kind) {
            case CORE -> new Vec3(0, 6, -4.5);
            case BARREL -> new Vec3(0, 2.5, 22);
            case CELL -> new Vec3(0, -4, 2.5);
            case GRIP -> new Vec3(0, -5, -15);
            case OPTIC, WARHEAD -> new Vec3(0, 8, -12);
            case STOCK -> new Vec3(0, 0.5, -24.5);
            default -> Vec3.ZERO; // a turret's part is on no weapon
        };
    }

    /** The Laser Pistol's places, and those of any weapon without its own. */
    public static Vec3 place(PartKind kind) {
        return switch (kind) {
            case CORE -> new Vec3(0, 5, -7);
            case BARREL -> new Vec3(0, 2, 13.5);
            case CELL -> new Vec3(0, -4, -11);
            case GRIP -> new Vec3(0, -6, -16);
            case OPTIC, WARHEAD -> new Vec3(0, 7, -12);
            case STOCK -> new Vec3(0, 1, -16); // the pistol has none; a weapon that has one has its own places
            default -> Vec3.ZERO; // a turret's part is on no weapon
        };
    }

    /** Whether the whole weapon is on the plate at this moment of an operation; idle, it is whenever one is in the output. */
    public static boolean weaponShown(int operation, float p) {
        if (p < 0) return true;
        return operation == Assembly.OP_ASSEMBLE ? p >= JOINED_AT : p < OPENS_AT;
    }

    /** Whether the loose parts are in the air under the dome. */
    public static boolean partsShown(int operation, float p) {
        return p >= 0 && !weaponShown(operation, p);
    }

    /** How far the parts are spread, 0 in their places to 1 fully apart: closing while a weapon is assembled, opening while one is taken apart. */
    public static float spread(int operation, float p) {
        if (operation == Assembly.OP_ASSEMBLE) return 1 - ease((p - 0.15f) / (JOINED_AT - 0.15f));
        return ease((p - OPENS_AT) / (0.8f - OPENS_AT));
    }

    /** The loose parts' size: they grow in at the start of an assembly and shrink away at the end of a taking apart. */
    public static float partSize(int operation, float p) {
        if (operation == Assembly.OP_ASSEMBLE) return Mth.clamp(p / 0.1f, 0, 1);
        return Mth.clamp((1 - p) / 0.2f, 0, 1);
    }

    /** The hologram's turn in degrees at a time in ticks: one turn in twelve seconds. */
    public static float holoTurn(float ticks) {
        return (ticks * 1.5f) % 360;
    }

    /** The lamp's brightness when idle, breathing between about half and whole over four seconds. */
    public static float breath(float ticks) {
        return 0.775f + 0.225f * Mth.sin(ticks * Mth.TWO_PI / 80);
    }

    private static float ease(float e) {
        e = Mth.clamp(e, 0, 1);
        return e * e * (3 - 2 * e);
    }
}
