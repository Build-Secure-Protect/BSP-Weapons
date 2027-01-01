package com.mrgregles.bsp_weapons.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.client.HiddenBaseRenderer.Doors;
import com.mrgregles.bsp_weapons.client.HiddenBaseRenderer.Plan;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.HiddenBaseMenu;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The picture in a hidden base's screen (D875): the base cut open along its near side, live, with the blocks that stand beside it in the
 * world cut the same way. Its doors, its lift, its turret and its upgrades are where they are at that moment.
 */
final class HiddenBaseCutaway {
    /** How steep it is looked down at, and how much of it the picture is high, in sixteenths, for each size. */
    private static final float DOWN = 0.1f, SMALL_HIGH = 66, LARGE_HIGH = 84;
    /** How many blocks beside the base and behind it are shown. */
    private static final int BESIDE = 4, BEHIND = 2;

    /** A face of a block beside the base. */
    record Face(BakedQuad quad, BlockPos at, float r, float g, float b) {
    }

    private final HiddenBaseMenu menu;
    private List<Face> earth = List.of();
    private int looked;

    HiddenBaseCutaway(HiddenBaseMenu menu) {
        this.menu = menu;
    }

    /** Once a second it looks again at what stands beside the base. */
    void tick() {
        if (looked-- > 0) return;
        looked = 20;
        look();
    }

    void draw(GuiGraphics g, int x, int y, int w, int h, float partial) {
        HiddenBaseBlockEntity be = menu.base();
        Level level = be.getLevel();
        if (level == null || !(level.getBlockState(be.getBlockPos()).getBlock() instanceof HiddenBaseBlock)) return;
        BlockState state = be.getBlockState();
        Plan plan = be.size() == 2 ? HiddenBaseRenderer.SMALL : HiddenBaseRenderer.LARGE;
        Matrix4f frame = HiddenBaseRenderer.frame(state);
        Vec3 floor = be.along(0);
        HiddenBaseRenderer.Skin skin = HiddenBaseRenderer.skin(be, frame, floor.subtract(Vec3.atLowerCornerOf(be.getBlockPos())));
        double open = be.open(partial);
        Doors doors = Doors.at(plan, open);
        boolean live = !menu.stopped() && menu.energyStored() > 0;
        PoseStack pose = g.pose();
        g.flush();
        g.enableScissor(x, y, x + w, y + h);
        pose.pushPose();
        pose.translate(x + w / 2f, y + h / 2f, 120);
        float scale = h / (be.size() == 2 ? SMALL_HIGH : LARGE_HIGH);
        pose.mulPoseMatrix(new Matrix4f().scaling(scale, -scale, scale)); // the screen's y runs down, a model's up
        pose.mulPose(Axis.XP.rotation(state.getValue(HiddenBaseBlock.FACING) == Direction.DOWN ? -DOWN : DOWN));
        pose.mulPose(Axis.ZP.rotation(round(state, frame)));
        pose.translate(0, -plan.height() * 0.77f, 0);
        float jolt = HiddenBaseRenderer.jolt(be, partial);
        VertexConsumer faces = g.bufferSource().getBuffer(RenderType.cutoutMipped());
        pose.pushPose();
        pose.mulPoseMatrix(new Matrix4f(frame).transpose());
        pose.scale(16, 16, 16);
        for (Face f : earth) {
            pose.pushPose();
            pose.translate(f.at.getX() - floor.x, f.at.getY() - floor.y, f.at.getZ() - floor.z);
            faces.putBulkData(pose.last(), f.quad, f.r, f.g, f.b, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
        HiddenBaseRenderer.cover(level, pose, faces, frame, skin, plan, doors, plan.o() + 1.2f, LightTexture.FULL_BRIGHT);
        g.flush();
        HiddenBaseRenderer.machine((shape, at, cell) -> TurretMeshes.onScreen(pose, shape, at, cell), plan, skin.bare(), live, open, doors, live ? HiddenBaseRenderer.CELL : TurretBaseRenderer.DARK, menu.fitted(), true, true, jolt);
        pose.translate(0, jolt, 0);
        turret(be, pose, frame, plan, open, doors, live, partial);
        pose.popPose();
        g.disableScissor();
    }

    /** Upright in the world is upright in the picture; one in a wall whose cut lies level is seen from above. */
    private static float round(BlockState state, Matrix4f frame) {
        Direction facing = state.getValue(HiddenBaseBlock.FACING);
        if (facing.getAxis().isVertical()) return facing == Direction.UP ? 0 : (float) Math.PI;
        return (float) (frame.transformDirection(new Vector3f(1, 0, 0)).y > 0.5f ? Math.PI / 2 : -Math.PI / 2);
    }

    /** The turret on its lift, as {@link TurretBaseRenderer#turret} has it in the world. */
    private void turret(HiddenBaseBlockEntity be, PoseStack pose, Matrix4f frame, Plan plan, double open, Doors doors, boolean live, float partial) {
        if (menu.turret().isEmpty()) return;
        TurretBaseRenderer.Shown shown = TurretBaseRenderer.Shown.of(menu.turret());
        if (shown.spec() == null || shown.build() == null) return;
        boolean wreck = menu.wrecked();
        double ready = HiddenBaseRenderer.ready(open);
        float now = (be.getLevel().getGameTime() % 72000 + partial) / 20f;
        TurretAim.Pose at = live && !wreck && ready >= 1 ? be.gun().drawn(now) : be.gun().shown();
        if (!live || wreck) at = new TurretAim.Pose(at.turn(), TurretBaseRenderer.DROOP);
        if (ready < 1) at = new TurretAim.Pose(0, plan.drawn() > 0 ? Math.PI / 2 : 0).lerp(at, ready);
        double kick = TurretBaseRenderer.kick(be.gun().sinceFired()) + plan.drawn() / TurretLook.THROW * (1 - ready);
        TurretMount mount = be.mount();
        pose.pushPose();
        pose.translate(0, HiddenBaseRenderer.height(plan, doors), 0);
        pose.mulPoseMatrix(new Matrix4f(frame).invert().mul(mount.frame()));
        TurretMeshes.stood(pose, shown.spec(), shown.build(), live && !wreck ? shown.glow() : TurretBaseRenderer.DARK, wreck, at.turn(), at.up(), kick);
        pose.popPose();
    }

    // ---- what stands beside it

    /** The faces that show of the full blocks beside, behind and under the base: those that look out as the doors do, and those along the cut. */
    private void look() {
        HiddenBaseBlockEntity be = menu.base();
        Level level = be.getLevel();
        if (level == null || !(be.getBlockState().getBlock() instanceof HiddenBaseBlock)) return;
        Matrix4f frame = HiddenBaseRenderer.frame(be.getBlockState());
        Vec3 floor = be.along(0);
        int n = be.size();
        List<Face> found = new ArrayList<>();
        Direction out = way(frame, 0, 1, 0), near = way(frame, 0, 0, 1);
        for (int i = -BESIDE; i < n + BESIDE; i++) for (int j = -1; j < n; j++) for (int k = -BEHIND; k < n; k++) {
            if (i >= 0 && i < n && j >= 0 && k >= 0) continue; // the base itself
            boolean top = j == n - 1, front = k == n - 1;
            if (!top && !front) continue;
            Vector3f in = frame.transformDirection(new Vector3f(i - (n - 1) / 2f, j + 0.5f, k - (n - 1) / 2f));
            BlockPos at = BlockPos.containing(floor.x + in.x, floor.y + in.y, floor.z + in.z);
            BlockState state = level.getBlockState(at);
            if (state.getRenderShape() != RenderShape.MODEL || !state.isCollisionShapeFullBlock(level, at)) continue;
            faces(found, level, state, at, top ? out : null, front ? near : null);
        }
        earth = found;
    }

    /** A block's faces that look these ways, as it is drawn in the world. */
    static void faces(List<Face> to, Level level, BlockState state, BlockPos at, Direction... sides) {
        if (state.getRenderShape() != RenderShape.MODEL) return;
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        ModelData kept = level.getModelDataManager() == null ? null : level.getModelDataManager().getAt(at), data = model.getModelData(level, at, state, kept == null ? ModelData.EMPTY : kept);
        RandomSource rand = RandomSource.create();
        for (Direction side : sides) {
            if (side == null) continue;
            rand.setSeed(state.getSeed(at));
            for (BakedQuad q : model.getQuads(state, side, rand, data, null)) add(to, mc, level, state, at, q);
            rand.setSeed(state.getSeed(at));
            for (BakedQuad q : model.getQuads(state, null, rand, data, null)) if (q.getDirection() == side) add(to, mc, level, state, at, q);
        }
    }

    private static Direction way(Matrix4f frame, float x, float y, float z) {
        Vector3f v = frame.transformDirection(new Vector3f(x, y, z));
        return Direction.getNearest(v.x, v.y, v.z);
    }

    private static void add(List<Face> to, Minecraft mc, Level level, BlockState state, BlockPos at, BakedQuad q) {
        int colour = q.isTinted() ? mc.getBlockColors().getColor(state, level, at, q.getTintIndex()) : -1;
        float shade = level.getShade(q.getDirection(), q.isShade());
        to.add(new Face(q, at, (colour >> 16 & 255) / 255f * shade, (colour >> 8 & 255) / 255f * shade, (colour & 255) / 255f * shade));
    }
}
