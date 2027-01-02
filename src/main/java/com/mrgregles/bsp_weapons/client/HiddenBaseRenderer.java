package com.mrgregles.bsp_weapons.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.WeaponsClientConfig;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.turret.Disguise;
import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.HiddenMotion;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A hidden base that is not shut: its rim and its two doors with the disguise they wear, the well, the lift and the turret on it, as
 * tools/preview/hidden_base_refined.html has them. Shut, it is the chunk's alone, but for a hairline round its doors seen from close by (D871).
 * All in sixteenths of a block about the middle of its floor, y out of the doors and z along the line between them.
 */
public class HiddenBaseRenderer extends TurretBaseRenderer {
    /** The housing's measures for a size, as the page has them: half its width, half the opening, where the doors run down, the bend they take, their thickness, the rim's, the lift's lowest place and an arm's length. */
    record Plan(String id, float r, float o, float w, float bend, float th, float rim, float low, float arm, int arms, float drawn) {
        float height() {
            return this == SIEGE ? 48 : r * 2;
        }

        static Plan of(HiddenBaseBlockEntity be) {
            return be.size() == 2 ? SMALL : be.size() == 3 ? LARGE : SIEGE;
        }

        /** Two doors, or four leaves that part from the middle (D930), and the sections each is made of. */
        int leaves() {
            return this == SIEGE ? 4 : 2;
        }

        int sections() {
            return this == SIEGE ? 3 : 2;
        }

        /** Which way leaf {@code i} runs, as a turn about the middle. */
        float way(int i) {
            return this == SIEGE ? i * Mth.HALF_PI : Mth.HALF_PI + i * Mth.PI;
        }
    }

    static final Plan SMALL = new Plan("hidden.small.", 16, 12.2f, 13.3f, 1.6f, 1.3f, 1.6f, 2.4f, 13, 3, 7.4f), LARGE = new Plan("hidden.large.", 24, 18, 19.9f, 3, 2, 2.4f, 8, 14, 4, 0),
            SIEGE = new Plan("hidden.siege.", 40, 30, 35.2f, 3, 2, 2.4f, 8.4f, 0, 0, 0);
    /** The largest one's hollows, in its two back corners where no leaf runs: four for Deployment Upgrades, then two for Detection. */
    private static final float[][] HOLLOWS = {{-34.3f, 9.6f}, {-34.3f, 17}, {-34.3f, 24.4f}, {-34.3f, 31.8f}, {34.3f, 24.4f}, {34.3f, 31.8f}};
    private static final int STAGES = 4;
    /** The way open at which a Siege turret begins to unfold on the rising deck. */
    private static final double UNFOLDS = 0.72;
    /** The lit fronts of the two upgrades. */
    private static final int DEPLOYS = 0xFFA63D, DETECTS = 0x8FDCF5;
    static final int CELL = 0x9FC4D2;
    private static final int LAMP = 0xC24A1A, MOVING = 0xFF6A2A, UNLIT = 0x3A1D10;
    /** From how near the hairline is seen, in blocks, how wide it is, and how dark. */
    private static final double CLOSE = 6;
    /** With a shader pack nothing can be drawn from a stored shape, so the lift and the pipes are drawn only within this. */
    private static final double PLAIN_FAR = 12;
    private static final float HAIR = 0.4f, SHADED = 0.5f;

    /** A piece of the disguise on the doors' side: where it lies, how its texture lies on it, its colour, and whose space it is. */
    record Piece(float x0, float x1, float z0, float z1, float u, float ux, float uz, float v, float vx, float vz, int colour, BlockPos front) {
    }

    /** {@code lights}: how each piece is lit, asked again every few ticks and not for every patch of every frame. */
    record Skin(long made, boolean bare, List<Piece> pieces, int[] lights, long[] lit) {
        private static final int HOLDS = 4;

        int light(Level level, int i) {
            long now = level.getGameTime();
            if (now - lit[0] >= HOLDS || now < lit[0]) {
                lit[0] = now;
                for (int k = 0; k < lights.length; k++) lights[k] = LevelRenderer.getLightColor(level, pieces.get(k).front);
            }
            return lights[i];
        }
    }

    private static final Map<HiddenBaseBlockEntity, Skin> SKINS = new WeakHashMap<>();

    public HiddenBaseRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(TurretBaseBlockEntity of, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        if (!(of instanceof HiddenBaseBlockEntity be) || be.getLevel() == null || !(be.getBlockState().getBlock() instanceof HiddenBaseBlock)) return;
        double open = be.open(partial);
        boolean shut = be.shut() && open <= 0;
        Vec3 face = be.along(be.deep());
        if (shut && (Shaders.shadows() || !Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().closerThan(face, CLOSE + be.size() / 2.0))) return;
        Plan plan = Plan.of(be);
        Matrix4f frame = frame(be.getBlockState());
        Vec3 floor = be.along(0).subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        stack.pushPose();
        stack.translate(floor.x, floor.y, floor.z);
        stack.last().pose().mul(frame);
        stack.last().normal().mul(new Matrix3f(frame));
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        Skin skin = skin(be, frame, floor);
        VertexConsumer faces = buffers.getBuffer(RenderType.cutoutMipped());
        if (shut) hairline(be.getLevel(), stack, faces, frame, skin, plan);
        else {
            Doors doors = Doors.at(plan, open);
            double reach = WeaponsClientConfig.TURRET_DETAIL.get(), away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(be.stand());
            boolean near = away <= reach * reach, shadow = Shaders.shadows();
            // in full with its turret, which counts among the nearest (see TurretCrowd); the others show a plain well and no lift
            boolean full = near && !shadow && be.gun().drawnInFull && (!Shaders.inUse() || away <= PLAIN_FAR * PLAIN_FAR);
            // the well throws no shadow anyone sees, and from behind the doors' side none of it is seen
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(face);
            boolean before = eye.dot(Vec3.atLowerCornerOf(be.mount().facing().getNormal())) > 0;
            if (!shadow && before) {
                cover(be.getLevel(), stack, faces, frame, skin, plan, doors, plan.r, WORLD);
                inside(be, stack, buffers, frame, plan, skin.bare, open, doors, full, jolt(be, partial));
            }
            stack.popPose();
            stack.pushPose();
            int lit = LevelRenderer.getLightColor(be.getLevel(), BlockPos.containing(be.stand()));
            double sunk = ((plan.height() - plan.low) * (1 - doors.up) - jolt(be, partial)) / 16;
            TurretSpec spec = plan != SIEGE || be.turret().isEmpty() ? null : TurretBaseRenderer.Shown.of(be.turret()).spec();
            if (spec != null) {
                TurretLook.Unfolded u = TurretLook.unfolded(spec, unfolds(open));
                if (before || doors.up > 0) turret(be, partial, stack, buffers, lit, sunk + u.down() / 16, u.out(), u.tuck());
            } else if (before || doors.up > 0) turret(be, partial, stack, buffers, lit, sunk, ready(open), plan.drawn);
        }
        stack.popPose();
    }

    /** How the doors and the lift stand when it is open so far: the doors sunk, slid along their way, and the lift's share of its rise. */
    record Doors(float drop, float slide, float up) {
        static Doors at(Plan p, double open) {
            return new Doors((float) HiddenMotion.drop(open), (float) HiddenMotion.slide(open) * (p.o + p.bend + 1.2f), (float) HiddenMotion.lift(open));
        }
    }

    /** How far a knock has the machine off its place at this moment, in pixels. */
    static float jolt(HiddenBaseBlockEntity be, float partial) {
        float hard = be.shake(partial);
        return hard <= 0 ? 0 : hard * hard * 0.9f * Mth.sin((be.getLevel().getGameTime() % 24000 + partial) / 20f * 83);
    }

    /** How far the turret has gone over from how it is stowed to how it works. */
    static double ready(double open) {
        return open >= 1 ? 1 : Math.min(0.999, ease((open - 0.88) / 0.12));
    }

    /** How much of a Siege turret has unfolded on its way up: it stands ready as the deck locks. */
    static double unfolds(double open) {
        return open >= 1 ? 1 : Math.min(0.999, ease((open - UNFOLDS) / (1 - UNFOLDS)));
    }

    static Matrix4f frame(BlockState state) {
        Direction facing = state.getValue(HiddenBaseBlock.FACING), line = state.getValue(HiddenBaseBlock.ACROSS) ? HiddenBaseBlock.firstWay(facing) : HiddenBaseBlock.secondWay(facing);
        Vec3 y = Vec3.atLowerCornerOf(facing.getNormal()), z = Vec3.atLowerCornerOf(line.getNormal()), x = y.cross(z);
        return new Matrix4f((float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0, (float) z.x, (float) z.y, (float) z.z, 0, 0, 0, 0, 1);
    }

    static float ease(double x) {
        double c = Mth.clamp(x, 0, 1);
        return (float) (c * c * (3 - 2 * c));
    }

    /** Where a door's middle line is, {@code s} along its way: level, then round the bend, then down the wall. */
    private static float[] way(Plan p, float s) {
        float end = p.w - p.bend, y = p.height() - p.rim - p.th / 2 - 0.35f, arc = p.bend * Mth.HALF_PI;
        if (s <= end) return new float[]{s, y};
        if (s < end + arc) return new float[]{end + Mth.sin((s - end) / p.bend) * p.bend, y - (1 - Mth.cos((s - end) / p.bend)) * p.bend};
        return new float[]{p.w, y - p.bend - (s - end - arc)};
    }

    /** Section {@code i} of leaf {@code leaf}, in its own frame: its upper face at y 0, its middle at z 0. */
    private static Matrix4f section(Plan p, int leaf, int i, float drop, float slide) {
        float half = p.o / (2 * p.sections()), mid = half + i * half * 2;
        float[] a = way(p, mid - half + slide), b = way(p, mid + half + slide);
        return new Matrix4f().rotateY(p.way(leaf)).translate(0, (a[1] + b[1]) / 2 + p.th / 2 + (p.rim + 0.35f) * (1 - drop), (a[0] + b[0]) / 2).rotateX((float) Math.atan2(a[1] - b[1], b[0] - a[0]));
    }

    // ---- what wears the disguise

    /** For {@link #cover}: each piece lit as its place in the world is. */
    private static final int WORLD = -1;

    /** {@code front}: how far the rim goes on the near side, which the screen cuts off. */
    static void cover(Level level, PoseStack stack, VertexConsumer out, Matrix4f frame, Skin skin, Plan p, Doors doors, float front, int light) {
        Matrix4f top = new Matrix4f().translate(0, p.height(), 0);
        patch(level, stack, out, frame, skin, top, -p.r, p.r, -p.r, -p.o, 1, light);
        patch(level, stack, out, frame, skin, top, -p.r, p.r, p.o, front, 1, light);
        patch(level, stack, out, frame, skin, top, -p.r, -p.o, -p.o, p.o, 1, light);
        patch(level, stack, out, frame, skin, top, p.o, p.r, -p.o, p.o, 1, light);
        for (int leaf = 0; leaf < p.leaves(); leaf++) for (int i = 0; i < p.sections(); i++) {
            float half = p.o / (2 * p.sections()), mid = half + i * half * 2, from = i * half * 2, to = from + half * 2;
            if (mid - half + doors.slide >= p.w - p.bend + p.bend * Mth.HALF_PI) continue; // run down behind the wall, its disguise faces it
            // the disguise is where it lies on the shut doors, so it goes from there into the section's own frame first
            Matrix4f at = section(p, leaf, i, doors.drop, doors.slide).translate(0, 0, -mid).rotateY(-p.way(leaf));
            if (p == SIEGE) { // a piece of a wedge: as wide at each place as it is far from the middle
                float sx = Math.round(Mth.sin(p.way(leaf))), sz = Math.round(Mth.cos(p.way(leaf)));
                wedge(level, stack, out, frame, skin, at, new float[][]{{-sx, -sz, -from}, {sx, sz, to}, {sz - sx, -sx - sz, 0}, {-sz - sx, sx - sz, 0}}, -p.o, p.o, 1, light);
                continue;
            }
            patch(level, stack, out, frame, skin, at, leaf == 0 ? from : -to, leaf == 0 ? to : -from, -p.o, p.o, 1, light);
        }
    }

    private static void hairline(Level level, PoseStack stack, VertexConsumer out, Matrix4f frame, Skin skin, Plan p) {
        Matrix4f over = new Matrix4f().translate(0, p.height() + 0.03f, 0);
        float h = HAIR / 2, o = p.o;
        if (p == SIEGE) for (int d = -1; d <= 1; d += 2) wedge(level, stack, out, frame, skin, over, new float[][]{{1, d, h * Mth.SQRT_OF_TWO}, {-1, -d, h * Mth.SQRT_OF_TWO}}, -o, o, SHADED, WORLD);
        else patch(level, stack, out, frame, skin, over, -h, h, -o, o, SHADED, WORLD);
        for (int s = -1; s <= 1; s += 2) {
            patch(level, stack, out, frame, skin, over, s * o - h, s * o + h, -o - h, o + h, SHADED, WORLD);
            patch(level, stack, out, frame, skin, over, -o + h, o - h, s * o - h, s * o + h, SHADED, WORLD);
        }
    }

    /** The disguise between these bounds, laid at {@code at}, shaded like a block's face that looks the same way. */
    private static void patch(Level level, PoseStack stack, VertexConsumer out, Matrix4f frame, Skin skin, Matrix4f at, float x0, float x1, float z0, float z1, float dark, int light) {
        Matrix4f full = new Matrix4f(stack.last().pose()).mul(at);
        Vector3f way = frame.transformDirection(at.transformDirection(new Vector3f(0, 1, 0))).normalize(), n = stack.last().normal().transform(at.transformDirection(new Vector3f(0, 1, 0))).normalize(), v = new Vector3f();
        float shade = level.getShade(way.x, way.y, way.z, true) * dark;
        for (int i = 0; i < skin.pieces.size(); i++) {
            Piece p = skin.pieces.get(i);
            float a = Math.max(x0, p.x0), b = Math.min(x1, p.x1), c = Math.max(z0, p.z0), d = Math.min(z1, p.z1);
            if (b - a < 1e-3f || d - c < 1e-3f) continue;
            int lit = light == WORLD ? skin.light(level, i) : light;
            float r = (p.colour >> 16 & 255) / 255f * shade, g = (p.colour >> 8 & 255) / 255f * shade, bl = (p.colour & 255) / 255f * shade;
            for (int k = 0; k < 4; k++) {
                float x = k < 2 ? a : b, z = k == 0 || k == 3 ? c : d;
                full.transformPosition(x, 0, z, v);
                out.vertex(v.x, v.y, v.z).color(r, g, bl, 1).uv(p.u + p.ux * x + p.uz * z, p.v + p.vx * x + p.vz * z).uv2(lit).normal(n.x, n.y, n.z).endVertex();
            }
        }
    }

    /** The same within a square and on the near side of some lines: of each, {@code x * l[0] + z * l[1] <= l[2]}. */
    private static void wedge(Level level, PoseStack stack, VertexConsumer out, Matrix4f frame, Skin skin, Matrix4f at, float[][] lines, float low, float high, float dark, int light) {
        Matrix4f full = new Matrix4f(stack.last().pose()).mul(at);
        Vector3f way = frame.transformDirection(at.transformDirection(new Vector3f(0, 1, 0))).normalize(), n = stack.last().normal().transform(at.transformDirection(new Vector3f(0, 1, 0))).normalize(), v = new Vector3f();
        float shade = level.getShade(way.x, way.y, way.z, true) * dark;
        for (int i = 0; i < skin.pieces.size(); i++) {
            Piece p = skin.pieces.get(i);
            float a = Math.max(low, p.x0), b = Math.min(high, p.x1), c = Math.max(low, p.z0), d = Math.min(high, p.z1);
            if (b - a < 1e-3f || d - c < 1e-3f) continue;
            float[] shape = {a, c, a, d, b, d, b, c};
            for (float[] line : lines) shape = cut(shape, line);
            int corners = shape.length / 2;
            if (corners < 3) continue;
            int lit = light == WORLD ? skin.light(level, i) : light;
            float r = (p.colour >> 16 & 255) / 255f * shade, g = (p.colour >> 8 & 255) / 255f * shade, bl = (p.colour & 255) / 255f * shade;
            for (int first = 1; first < corners - 1; first += 2) for (int k = 0; k < 4; k++) { // four corners at a time, all with the first one
                int corner = k == 0 ? 0 : Math.min(first + k - 1, corners - 1);
                float x = shape[corner * 2], z = shape[corner * 2 + 1];
                full.transformPosition(x, 0, z, v);
                out.vertex(v.x, v.y, v.z).color(r, g, bl, 1).uv(p.u + p.ux * x + p.uz * z, p.v + p.vx * x + p.vz * z).uv2(lit).normal(n.x, n.y, n.z).endVertex();
            }
        }
    }

    /** What is left of a shape, corner after corner, on the near side of a line. */
    static float[] cut(float[] shape, float[] line) {
        int n = shape.length / 2, kept = 0;
        float[] left = new float[shape.length + 4];
        for (int i = 0; i < n; i++) {
            float x = shape[i * 2], z = shape[i * 2 + 1], to = shape[(i + 1) % n * 2], tz = shape[(i + 1) % n * 2 + 1];
            float a = x * line[0] + z * line[1] - line[2], b = to * line[0] + tz * line[1] - line[2];
            if (a <= 0) {
                left[kept++] = x;
                left[kept++] = z;
            }
            if (a < 0 && b > 0 || a > 0 && b < 0) {
                left[kept++] = x + (to - x) * a / (a - b);
                left[kept++] = z + (tz - z) * a / (a - b);
            }
        }
        return java.util.Arrays.copyOf(left, kept);
    }

    /** What its model shows on the doors' side, read once a second at most. */
    static Skin skin(HiddenBaseBlockEntity be, Matrix4f frame, Vec3 floor) {
        Level level = be.getLevel();
        long now = level.getGameTime();
        Skin was = SKINS.get(be);
        if (was != null && now - was.made < 20 && now >= was.made) return was;
        BlockState main = be.getBlockState();
        HiddenBaseBlock block = (HiddenBaseBlock) main.getBlock();
        Direction facing = main.getValue(HiddenBaseBlock.FACING);
        Minecraft mc = Minecraft.getInstance();
        Matrix4f back = new Matrix4f(frame).invert();
        RandomSource rand = RandomSource.create();
        List<Piece> pieces = new ArrayList<>();
        boolean bare = true;
        for (int part = block.cells() - block.size() * block.size(); part < block.cells(); part++) {
            BlockPos at = block.cell(be.getBlockPos(), facing, part);
            BlockState state = main.setValue(block.part(), part);
            BlockState[] faces = new BlockState[6];
            if (level.getBlockEntity(at) instanceof Disguised it) faces[facing.ordinal()] = it.disguise().face(facing);
            bare &= faces[facing.ordinal()] == null;
            rand.setSeed(state.getSeed(at)); // the turn a block's texture takes here, as the chunk has it
            Vec3 off = Vec3.atLowerCornerOf(at.subtract(be.getBlockPos())).subtract(floor);
            for (BakedQuad q : mc.getBlockRenderer().getBlockModel(state).getQuads(state, facing, rand, ModelData.builder().with(Disguise.FACES, faces).build(), null)) {
                int colour = q.isTinted() ? mc.getBlockColors().getColor(state, level, at, q.getTintIndex()) : -1;
                Piece p = piece(q, back, off, colour, at.relative(facing));
                if (p != null) pieces.add(p);
            }
        }
        Skin skin = new Skin(now, bare, pieces, new int[pieces.size()], new long[]{Long.MIN_VALUE / 2});
        SKINS.put(be, skin);
        return skin;
    }

    static Piece piece(BakedQuad q, Matrix4f back, Vec3 off, int colour, BlockPos front) {
        int[] d = q.getVertices();
        int step = d.length / 4;
        float[] x = new float[4], z = new float[4], u = new float[4], v = new float[4];
        for (int i = 0; i < 4; i++) {
            Vector3f p = back.transformDirection(new Vector3f((float) (Float.intBitsToFloat(d[i * step]) + off.x), (float) (Float.intBitsToFloat(d[i * step + 1]) + off.y), (float) (Float.intBitsToFloat(d[i * step + 2]) + off.z))).mul(16);
            x[i] = p.x;
            z[i] = p.z;
            u[i] = Float.intBitsToFloat(d[i * step + 4]);
            v[i] = Float.intBitsToFloat(d[i * step + 5]);
        }
        float ax = x[1] - x[0], az = z[1] - z[0], bx = x[3] - x[0], bz = z[3] - z[0], det = ax * bz - az * bx;
        if (Math.abs(det) < 1e-4f) return null;
        float ux = ((u[1] - u[0]) * bz - (u[3] - u[0]) * az) / det, uz = ((u[3] - u[0]) * ax - (u[1] - u[0]) * bx) / det;
        float vx = ((v[1] - v[0]) * bz - (v[3] - v[0]) * az) / det, vz = ((v[3] - v[0]) * ax - (v[1] - v[0]) * bx) / det;
        return new Piece(Math.min(x[0], x[2]), Math.max(x[0], x[2]), Math.min(z[0], z[2]), Math.max(z[0], z[2]), u[0] - ux * x[0] - uz * z[0], ux, uz, v[0] - vx * x[0] - vz * z[0], vx, vz, colour, front);
    }

    // ---- the well, the doors' undersides and the lift

    interface Draw {
        void at(String shape, Matrix4f place, int cell);
    }

    private static void inside(HiddenBaseBlockEntity be, PoseStack stack, MultiBufferSource buffers, Matrix4f frame, Plan p, boolean bare, double open, Doors doors, boolean full, float jolt) {
        int light = LevelRenderer.getLightColor(be.getLevel(), BlockPos.containing(be.stand()));
        boolean live = !be.stopped() && be.energy().getEnergyStored() > 0;
        float beat = 0.7f + 0.3f * Mth.sin((be.getLevel().getGameTime() % 72000) / 20f * 3);
        int cell = live ? TurretAssemblerRenderer.mix(DARK, CELL, beat) : DARK;
        Draw draw;
        if (TurretMeshes.usable()) draw = (shape, at, c) -> TurretMeshes.shape(stack, light, shape, at, c);
        else {
            TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), light, false);
            brush.stood = new Matrix3f(frame);
            VertexConsumer out = buffers.getBuffer(RenderType.solid());
            draw = (shape, at, c) -> {
                brush.cellColour = c;
                brush.draw(out, shape, at);
            };
        }
        machine(draw, p, bare, live, open, doors, cell, be.fitted(), full, false, jolt);
        if (!be.turret().isEmpty()) {
            TurretBaseRenderer.Shown shown = TurretBaseRenderer.Shown.of(be.turret());
            if (shown.spec() == null) return;
            // the turret's foot, which a Turret Base has in its block
            Matrix4f turned = new Matrix4f(frame).invert().mul(be.mount().frame()), foot = new Matrix4f().translate(0, height(p, doors) + jolt, 0).mul(turned);
            TurretLook.Out to = (shape, at) -> draw.at(shape, new Matrix4f(foot).mul(at), live ? shown.glow() : DARK);
            if (p == SIEGE) TurretLook.foot(shown.spec(), TurretLook.unfolded(shown.spec(), unfolds(open)).legs(), to);
            else TurretLook.foot(shown.spec(), !full, to);
        }
    }

    /** How high the lift's plate is. */
    static float height(Plan p, Doors doors) {
        return p.low + (p.height() - p.low) * doors.up;
    }

    /** The machine without its turret: the well, the doors' undersides, the lift and the upgrades in their hollows. {@code cut}: with its near wall left out. The rim and the walls hold when a knock shakes the rest. */
    static void machine(Draw to, Plan p, boolean bare, boolean live, double open, Doors doors, int cell, byte[] fitted, boolean full, boolean cut, float jolt) {
        String edge = bare ? ".bare" : "", of = p.id + (cut ? "cut." : "");
        to.at(of + "rim" + edge, new Matrix4f(), cell);
        to.at(full ? of + "well" : p.id + "far", new Matrix4f(), cell);
        Draw draw = jolt == 0 ? to : (shape, at, c) -> to.at(shape, new Matrix4f().translate(0, jolt, 0).mul(at), c);
        // with a shader pack every face is worked out anew each frame, so far off the doors go once they are down along the walls
        if (full || doors.up <= 0 || !Shaders.inUse()) for (int leaf = 0; leaf < p.leaves(); leaf++) for (int i = 0; i < p.sections(); i++) draw.at(p.id + "door" + (p == SIEGE ? i : "") + edge, section(p, leaf, i, doors.drop, doors.slide), cell);
        float y = height(p, doors);
        draw.at(p.id + (full ? "plate" : "far.plate"), new Matrix4f().translate(0, y, 0), cell);
        if (!full) return;
        to.at(of + "lamp", new Matrix4f(), !live ? UNLIT : open > 0 && open < 1 ? MOVING : LAMP);
        if (p == SIEGE) {
            ram(draw, p, y, cell);
            for (int i = 0; i < Math.min(HOLLOWS.length, fitted.length); i++) {
                if (fitted[i] == HiddenBaseBlockEntity.NONE) continue;
                boolean deploys = fitted[i] == HiddenBaseBlockEntity.DEPLOYS;
                Matrix4f in = new Matrix4f().translate(HOLLOWS[i][0], HOLLOWS[i][1], 3.9f - p.r).scale(1.15f);
                if (deploys) in.rotateZ((float) open * 9);
                draw.at("hidden.fit." + (deploys ? "deploy" : "detect"), in, !live ? DARK : deploys ? DEPLOYS : DETECTS);
            }
            return;
        }
        float lift = Math.max(0.1f, y - 3.5f) / p.arms, flat = Mth.sqrt(Math.max(1, p.arm * p.arm - lift * lift)), lean = (float) Math.atan2(lift, flat);
        for (int i = 0; i < p.arms; i++) for (int d = -1; d <= 1; d += 2) for (int z = -1; z <= 1; z += 2) {
            draw.at(p.id + "arm." + (d > 0 ? 1 : 0), new Matrix4f().translate(0, 1.9f + lift * (i + 0.5f), z * 6 + d * 0.45f).rotateZ(d * lean), cell);
        }
        int count = p == SMALL ? 4 : 6; // the hollows, in the back wall under the rim; a motor's gear turns with the doors and the lift
        for (int i = 0; i < Math.min(count, fitted.length); i++) {
            if (fitted[i] == HiddenBaseBlockEntity.NONE) continue;
            boolean deploys = fitted[i] == HiddenBaseBlockEntity.DEPLOYS;
            Matrix4f in = new Matrix4f().translate((i - (count - 1) / 2f) * 6.3f, p.height() - p.rim - 5, p.rim + 1.6f - p.r);
            if (deploys) in.rotateZ(doors.slide * 0.35f + y * 0.12f);
            draw.at("hidden.fit." + (deploys ? "deploy" : "detect"), in, !live ? DARK : deploys ? DEPLOYS : DETECTS);
        }
    }

    /** The ram under the deck: each stage slides out of the one below it, with a gold collar where it comes out. */
    private static void ram(Draw draw, Plan p, float y, int cell) {
        for (int i = 0; i < STAGES; i++) {
            float from = 2 + Math.max(0, y - 6) * i / STAGES, to = 2 + (y - 4) * (i + 1) / STAGES;
            draw.at(p.id + "stage" + i, new Matrix4f().translate(0, from, 0).scale(1, Math.max(0.5f, to - from + (i == STAGES - 1 ? 0 : 2)), 1), cell);
            draw.at(p.id + "collar" + i, new Matrix4f().translate(0, Math.max(2, Math.min(y - 3.2f, from)), 0), cell);
        }
    }
}
