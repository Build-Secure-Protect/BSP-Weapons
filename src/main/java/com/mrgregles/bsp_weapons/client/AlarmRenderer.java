package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock;
import com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity;
import com.mrgregles.bsp_weapons.alarm.AlarmMotion;
import com.mrgregles.bsp_weapons.alarm.FoldOutAlarmBlock;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.turret.Disguise;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What moves of the two alarms, as tools/preview/alarm_block_refined.html has them: the Beacon's lamp, and a Fold-out Alarm that is not
 * shut, whose plates carry its disguise out with them. The Beacon's body and a shut Fold-out Alarm are the chunk's alone, but for a
 * hairline seen from close by where a disguised one is. In sixteenths of a block about its middle, y out of its front.
 */
public class AlarmRenderer implements BlockEntityRenderer<AlarmBlockEntity> {
    private static final int EMBER = 0xFF6A2C, HOT = 0xFF7A34, ICE = 0x6FD0F2, DEAD = 0x24282B, PANE = 0x9FC9DA, DULL = 0x55595D;
    /** From how near the hairline is seen, how wide and how dark it is; from how near the works in the well are drawn, with a shader pack and without. */
    private static final double CLOSE = 5, SHADED_FAR = 12, FAR = 32;
    private static final float HAIR = 0.4f, DARKER = 0.5f;
    /** How far the opening goes from the middle, where a plate hangs, and how far its beams reach and spread. */
    private static final float OPENING = 6.3f, HINGE = 6.2f, SUNK = 0.35f, REACH = 66, SPREAD = 15;
    private static final float RED = (EMBER >> 16 & 255) / 255f, GREEN = (EMBER >> 8 & 255) / 255f, BLUE = (EMBER & 255) / 255f;
    private static final ResourceLocation WHITE = new ResourceLocation("textures/misc/white.png");
    private static final float[][] PLATE = {{-6, 6.14f}, {6, 6.14f}, {0, 0.12f}};

    /** With a shader pack: the beams of this frame, drawn once water and glass are. */
    private static final List<Consumer<VertexConsumer>> LATER = new ArrayList<>();

    public AlarmRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    static void later(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || LATER.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer to = buffers.getBuffer(RenderType.eyes(WHITE));
        LATER.forEach(beam -> beam.accept(to));
        LATER.clear();
        buffers.endBatch(RenderType.eyes(WHITE));
    }

    private interface Draw {
        void at(String shape, Matrix4f place, int cell);
    }

    @Override
    public void render(AlarmBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int packed, int overlay) {
        BlockState state = be.getBlockState();
        Level level = be.getLevel();
        if (level == null || !(state.getBlock() instanceof AlarmBlock)) return;
        Direction facing = state.getValue(AlarmBlock.FACING);
        AlarmBlock.Light light = state.getValue(AlarmBlock.LIGHT);
        boolean folds = state.getBlock() instanceof FoldOutAlarmBlock, shut = folds && be.gap() == null;
        double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        BlockState worn = folds ? be.disguise().face(facing) : null;
        BlockPos before = be.getBlockPos().relative(facing);
        if (shut && (worn == null || away > CLOSE || Shaders.shadows() || level.getBlockState(before).isSolidRender(level, before))) return;
        Matrix4f frame = turned(facing);
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        stack.last().pose().mul(frame);
        stack.last().normal().mul(new Matrix3f(frame));
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        stack.translate(0, folds ? 8 : -8, 0);
        int lit = LevelRenderer.getLightColor(level, folds ? before : be.getBlockPos());
        if (shut) seam(level, stack, buffers.getBuffer(RenderType.cutoutMipped()), frame, skin(be, state, facing, frame), lit);
        else {
            int cell = cell(level, light, partial);
            Draw draw = drawer(stack, buffers, frame, lit);
            Matrix4f head = new Matrix4f();
            if (folds) {
                double out = be.out(partial);
                if (worn != null) cover(level, stack, buffers.getBuffer(RenderType.cutoutMipped()), frame, skin(be, state, facing, frame), lit, out);
                fold(draw, worn != null, out, cell, away <= (Shaders.inUse() ? SHADED_FAR : FAR));
                head.translate(0, (float) AlarmMotion.lamp(out), 0);
            }
            lamp(stack, buffers, draw, head, folds, light, cell, (float) be.angle(partial), !folds || be.out(partial) > 0.75);
        }
        stack.popPose();
    }

    /** The same in its screen, where no mesh waits for the end of the frame and no shader pack has a say. What the block's own model shows is drawn already. */
    static void picture(AlarmBlockEntity be, BlockState state, Level level, PoseStack stack, MultiBufferSource.BufferSource buffers, float partial) {
        Direction facing = state.getValue(AlarmBlock.FACING);
        AlarmBlock.Light light = state.getValue(AlarmBlock.LIGHT);
        boolean folds = state.getBlock() instanceof FoldOutAlarmBlock;
        if (folds && be.gap() == null) return;
        Matrix4f frame = turned(facing), head = new Matrix4f();
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        stack.last().pose().mul(frame);
        stack.last().normal().mul(new Matrix3f(frame));
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        stack.translate(0, folds ? 8 : -8, 0);
        int cell = cell(level, light, partial);
        Draw draw = (shape, at, glow) -> TurretMeshes.onScreen(stack, shape, at, glow);
        if (folds) {
            boolean worn = be.disguise().face(facing) != null;
            double out = be.out(partial);
            if (worn) {
                cover(level, stack, buffers.getBuffer(RenderType.cutoutMipped()), frame, skin(be, state, facing, frame), LightTexture.FULL_BRIGHT, out);
                buffers.endBatch();
            }
            fold(draw, worn, out, cell, true);
            head.translate(0, (float) AlarmMotion.lamp(out), 0);
        }
        String of = folds ? "alarm.fold." : "alarm.beacon.";
        Matrix4f turner = new Matrix4f(head).rotateY((float) be.angle(partial));
        draw.at(of + "turner", turner, cell);
        boolean lit = light.tripped();
        new TurretShapes.Brush(stack.last(), LightTexture.FULL_BRIGHT, false).haze(buffers.getBuffer(net.minecraft.client.renderer.Sheets.translucentCullBlockSheet()), of + "glass", head,
                light == AlarmBlock.Light.OFF ? DULL : lit ? EMBER : PANE, lit ? 0.3f : 0.16f);
        if (lit && (!folds || be.out(partial) > 0.75)) beams(plain(buffers.getBuffer(GlowType.GLOW)), new Matrix4f(stack.last().pose()).mul(turner).translate(0, folds ? 5.9f : 9.2f, 0), light == AlarmBlock.Light.SOUND ? 0.5f : 0.24f);
        buffers.endBatch();
        stack.popPose();
    }

    private static int cell(Level level, AlarmBlock.Light light, float partial) {
        float beat = 0.75f + 0.25f * Mth.sin((level.getGameTime() % 72000 + partial) / 20 * (light.tripped() ? 9 : 2.4f));
        return light == AlarmBlock.Light.OFF ? DEAD : TurretAssemblerRenderer.mix(0, light.tripped() ? HOT : ICE, beat);
    }

    /** As the block's own model is turned for the side it faces. */
    static Matrix4f turned(Direction facing) {
        BlockModelRotation how = switch (facing) {
            case UP -> BlockModelRotation.X0_Y0;
            case DOWN -> BlockModelRotation.X180_Y0;
            case NORTH -> BlockModelRotation.X90_Y0;
            case SOUTH -> BlockModelRotation.X90_Y180;
            case WEST -> BlockModelRotation.X90_Y270;
            case EAST -> BlockModelRotation.X90_Y90;
        };
        return new Matrix4f(how.getRotation().getMatrix());
    }

    private static Draw drawer(PoseStack stack, MultiBufferSource buffers, Matrix4f frame, int light) {
        if (TurretMeshes.usable()) return (shape, at, cell) -> TurretMeshes.shape(stack, light, shape, at, cell);
        TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), light, false);
        brush.stood = new Matrix3f(frame);
        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        return (shape, at, cell) -> {
            brush.cellColour = cell;
            brush.draw(out, shape, at);
        };
    }

    private static void fold(Draw draw, boolean worn, double out, int cell, boolean full) {
        String look = worn ? ".worn" : "";
        draw.at("alarm.fold.rim" + look, new Matrix4f(), cell);
        for (int i = 0; i < 4; i++) draw.at("alarm.fold.petal" + look, plate(i, AlarmMotion.plates(out)), cell);
        draw.at("alarm.fold.well", new Matrix4f(), cell); // without it the block is seen through
        float up = (float) AlarmMotion.lamp(out);
        if (full) draw.at("alarm.fold.ram", new Matrix4f().translate(0, -14, 0).scale(1, up + 14, 1), cell);
        draw.at("alarm.fold.head", new Matrix4f().translate(0, up, 0), cell);
    }

    private static Matrix4f plate(int i, double swung) {
        return new Matrix4f().rotateY(i * Mth.HALF_PI).translate(0, -SUNK, HINGE).rotateX((float) swung);
    }

    private static void lamp(PoseStack stack, MultiBufferSource buffers, Draw draw, Matrix4f head, boolean folds, AlarmBlock.Light light, int cell, float angle, boolean clear) {
        String of = folds ? "alarm.fold." : "alarm.beacon.";
        Matrix4f turner = new Matrix4f(head).rotateY(angle);
        draw.at(of + "turner", turner, cell);
        boolean lit = light.tripped();
        if (Shaders.shadows()) return;
        // a shader pack may draw a faint pane solid, and hide the lamp in it
        if (TurretMeshes.usable()) TurretMeshes.haze(stack, of + "glass", head, light == AlarmBlock.Light.OFF ? DULL : lit ? EMBER : PANE, lit ? 0.3f : 0.16f);
        if (!lit || !clear) return;
        Matrix4f at = new Matrix4f(stack.last().pose()).mul(turner).translate(0, folds ? 5.9f : 9.2f, 0);
        float bright = light == AlarmBlock.Light.SOUND ? 0.5f : 0.24f;
        // a shader pack may draw whatever comes with the blocks solid: its beams wait until the world is drawn
        if (Shaders.inUse()) LATER.add(to -> beams(new Eyes(to), at, bright));
        else TurretMeshes.after(buffers, to -> beams(plain(to.getBuffer(GlowType.GLOW)), at, bright));
    }

    private interface Light {
        void quad(Matrix4f at, float[][] corners, float bright);
    }

    private static Light plain(VertexConsumer to) {
        return (at, corners, bright) -> {
            for (int i = 0; i < 4; i++) to.vertex(at, corners[i][0], corners[i][1], corners[i][2]).color(RED, GREEN, BLUE, i < 2 ? bright : 0).endVertex();
        };
    }

    /** Light as the game draws a spider's eyes, from both sides. It fades in its strength, which some packs go by, and by half in its colour, for those that do not. */
    private record Eyes(VertexConsumer to) implements Light {
        @Override
        public void quad(Matrix4f at, float[][] corners, float bright) {
            for (int i : new int[]{0, 1, 2, 3, 3, 2, 1, 0}) {
                float left = i < 2 ? 1 : 0.5f;
                to.vertex(at, corners[i][0], corners[i][1], corners[i][2]).color(RED * left, GREEN * left, BLUE * left, i < 2 ? bright : 0).uv(0.5f, 0.5f)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
            }
        }
    }

    /** Two beams, each two fans of light crossed, bright at the lamp and gone at the far end. */
    private static void beams(Light to, Matrix4f at, float bright) {
        for (int way = -1; way <= 1; way += 2) {
            fan(to, at, way, 0, 1.2f, 0, SPREAD, bright);
            fan(to, at, way, 1.2f, 0, SPREAD * 0.6f, 0, bright);
        }
    }

    private static void fan(Light to, Matrix4f at, int way, float y0, float z0, float y1, float z1, float bright) {
        to.quad(at, new float[][]{{0, -y0, -z0}, {0, y0, z0}, {way * REACH, y1, z1}, {way * REACH, -y1, -z1}}, bright);
    }

    // ---- what wears the disguise

    /** Its disguise's front as it lies here, in the frame. */
    private static List<HiddenBaseRenderer.Piece> skin(AlarmBlockEntity be, BlockState state, Direction facing, Matrix4f frame) {
        Minecraft mc = Minecraft.getInstance();
        BlockState[] faces = new BlockState[6];
        faces[facing.ordinal()] = be.disguise().face(facing);
        Matrix4f back = new Matrix4f(frame).invert();
        RandomSource rand = RandomSource.create(state.getSeed(be.getBlockPos())); // the turn a block's texture takes here, as the chunk has it
        List<HiddenBaseRenderer.Piece> pieces = new ArrayList<>();
        for (BakedQuad q : mc.getBlockRenderer().getBlockModel(state).getQuads(state, facing, rand, ModelData.builder().with(Disguise.FACES, faces).build(), null)) {
            int colour = q.isTinted() ? mc.getBlockColors().getColor(state, be.getLevel(), be.getBlockPos(), q.getTintIndex()) : -1;
            HiddenBaseRenderer.Piece p = HiddenBaseRenderer.piece(q, back, new Vec3(-0.5, -0.5, -0.5), colour, be.getBlockPos().relative(facing));
            if (p != null) pieces.add(p);
        }
        return pieces;
    }

    private static float[][] slab(float x0, float x1, float z0, float z1) {
        return new float[][]{{x0, z0}, {x0, z1}, {x1, z1}, {x1, z0}};
    }

    /** The rim, and the four plates where they have swung to. */
    private static void cover(Level level, PoseStack stack, VertexConsumer to, Matrix4f frame, List<HiddenBaseRenderer.Piece> skin, int light, double out) {
        Matrix4f flat = new Matrix4f();
        for (int s = -1; s <= 1; s += 2) {
            drape(level, stack, to, frame, skin, flat, slab(-8, 8, s < 0 ? -8 : OPENING, s < 0 ? -OPENING : 8), 1, light);
            drape(level, stack, to, frame, skin, flat, slab(s < 0 ? -8 : OPENING, s < 0 ? -OPENING : 8, -OPENING, OPENING), 1, light);
        }
        double swung = AlarmMotion.plates(out);
        for (int i = 0; i < 4; i++) {
            float[][] lies = new float[3][];
            Matrix4f round = new Matrix4f().rotateY(i * Mth.HALF_PI);
            for (int k = 0; k < 3; k++) {
                Vector3f v = round.transformPosition(PLATE[k][0], 0, PLATE[k][1], new Vector3f());
                lies[k] = new float[]{v.x, v.z};
            }
            drape(level, stack, to, frame, skin, plate(i, swung).mul(plate(i, 0).invert()), lies, 1, light);
        }
    }

    /** Where a shut one's plates meet each other and the rim. */
    private static void seam(Level level, PoseStack stack, VertexConsumer to, Matrix4f frame, List<HiddenBaseRenderer.Piece> skin, int light) {
        Matrix4f over = new Matrix4f().translate(0, 0.03f, 0);
        float h = HAIR / 2, o = OPENING, d = h * Mth.SQRT_OF_TWO;
        for (int s = -1; s <= 1; s += 2) {
            drape(level, stack, to, frame, skin, over, slab(-o - h, o + h, s * o - h, s * o + h), DARKER, light);
            drape(level, stack, to, frame, skin, over, slab(s * o - h, s * o + h, -o + h, o - h), DARKER, light);
            drape(level, stack, to, frame, skin, over, new float[][]{{-o, s * -o - d}, {-o, s * -o + d}, {o, s * o + d}, {o, s * o - d}}, DARKER, light);
        }
    }

    /** The disguise within a shape on the front, laid at {@code at}, shaded like a block's face that looks the same way. */
    private static void drape(Level level, PoseStack stack, VertexConsumer to, Matrix4f frame, List<HiddenBaseRenderer.Piece> skin, Matrix4f at, float[][] within, float dark, int light) {
        Matrix4f full = new Matrix4f(stack.last().pose()).mul(at);
        Vector3f up = at.transformDirection(new Vector3f(0, 1, 0)), way = frame.transformDirection(up, new Vector3f()).normalize(), n = stack.last().normal().transform(up, new Vector3f()).normalize(), v = new Vector3f();
        float shade = level.getShade(way.x, way.y, way.z, true) * dark;
        for (HiddenBaseRenderer.Piece p : skin) {
            float[][] cut = clip(clip(clip(clip(within, 0, p.x0(), 1), 0, p.x1(), -1), 1, p.z0(), 1), 1, p.z1(), -1);
            float r = (p.colour() >> 16 & 255) / 255f * shade, g = (p.colour() >> 8 & 255) / 255f * shade, b = (p.colour() & 255) / 255f * shade;
            for (int i = 1; i + 1 < cut.length; i += 2) {
                for (float[] c : new float[][]{cut[0], cut[i], cut[i + 1], cut[Math.min(i + 2, cut.length - 1)]}) {
                    full.transformPosition(c[0], 0, c[1], v);
                    to.vertex(v.x, v.y, v.z).color(r, g, b, 1).uv(p.u() + p.ux() * c[0] + p.uz() * c[1], p.v() + p.vx() * c[0] + p.vz() * c[1]).uv2(light).normal(n.x, n.y, n.z).endVertex();
                }
            }
        }
    }

    /** What of a convex shape lies on one side of a line: {@code axis} 0 for x and 1 for z, {@code side} 1 for beyond the line and -1 for before it. */
    static float[][] clip(float[][] shape, int axis, float line, int side) {
        List<float[]> out = new ArrayList<>();
        for (int i = 0; i < shape.length; i++) {
            float[] a = shape[i], b = shape[(i + 1) % shape.length];
            float da = (a[axis] - line) * side, db = (b[axis] - line) * side;
            if (da >= 0) out.add(a);
            if (da < 0 != db < 0) {
                float k = da / (da - db);
                out.add(new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k});
            }
        }
        return out.toArray(new float[0][]);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
