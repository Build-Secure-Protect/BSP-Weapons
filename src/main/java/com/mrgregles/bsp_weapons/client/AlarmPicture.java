package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock;
import com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity;
import com.mrgregles.bsp_weapons.alarm.FoldOutAlarmBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/** The alarm itself in its screen, as it moves at this moment, on the blocks it stands among: from before a wall, from over a floor, from under a ceiling. */
final class AlarmPicture {
    /** How far round it is seen from, and from how high; how much of the picture's height a block takes. */
    private static final float ROUND = 0.55f, OVER = 0.42f, UNDER = -0.36f, BLOCK = 0.52f;
    private static final int AROUND = 3;

    private final BlockPos pos;
    private List<HiddenBaseCutaway.Face> wall = List.of(), own = List.of();
    private BlockState was;
    private int looked;

    AlarmPicture(BlockPos pos) {
        this.pos = pos;
    }

    /** Once a second it looks again at what the alarm stands among. */
    void tick() {
        if (looked-- > 0) return;
        looked = 20;
        was = null;
    }

    void draw(GuiGraphics g, int x, int y, int w, int h, float partial) {
        Level level = Minecraft.getInstance().level;
        if (level == null || !(level.getBlockEntity(pos) instanceof AlarmBlockEntity be) || !(level.getBlockState(pos).getBlock() instanceof AlarmBlock)) return;
        BlockState state = be.getBlockState();
        Direction facing = state.getValue(AlarmBlock.FACING);
        if (was != state || be.gap() == null != shut) look(level, be, state, facing);
        PoseStack pose = g.pose();
        g.flush();
        g.enableScissor(x, y, x + w, y + h);
        pose.pushPose();
        pose.translate(x + w / 2f, y + h / 2f, 200);
        float scale = h * BLOCK;
        pose.mulPoseMatrix(new Matrix4f().scaling(scale, -scale, scale)); // the screen's y runs down, a block's up
        pose.mulPose(Axis.XP.rotation(facing == Direction.DOWN ? UNDER : OVER));
        pose.mulPose(Axis.YP.rotation(-ROUND));
        if (facing.getAxis().isHorizontal()) pose.mulPose(Axis.YP.rotationDegrees(facing.toYRot()));
        float in = state.getBlock() instanceof FoldOutAlarmBlock ? 0.5f : 0;
        pose.translate(-0.5 - facing.getStepX() * in, -0.5 - facing.getStepY() * in, -0.5 - facing.getStepZ() * in);
        VertexConsumer faces = g.bufferSource().getBuffer(RenderType.cutoutMipped());
        put(pose, faces, wall);
        put(pose, faces, own);
        g.flush();
        AlarmRenderer.picture(be, state, level, pose, g.bufferSource(), partial);
        g.flush();
        pose.popPose();
        g.disableScissor();
    }

    private void put(PoseStack pose, VertexConsumer to, List<HiddenBaseCutaway.Face> faces) {
        for (HiddenBaseCutaway.Face f : faces) {
            pose.pushPose();
            pose.translate(f.at().getX() - pos.getX(), f.at().getY() - pos.getY(), f.at().getZ() - pos.getZ());
            to.putBulkData(pose.last(), f.quad(), f.r(), f.g(), f.b(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    private boolean shut;

    private void look(Level level, AlarmBlockEntity be, BlockState state, Direction facing) {
        was = state;
        shut = be.gap() == null;
        boolean folds = state.getBlock() instanceof FoldOutAlarmBlock;
        List<HiddenBaseCutaway.Face> wall = new ArrayList<>(), own = new ArrayList<>();
        BlockPos middle = folds ? pos : pos.relative(facing.getOpposite());
        for (int i = -AROUND; i <= AROUND; i++) for (int j = -AROUND; j <= AROUND; j++) {
            BlockPos at = switch (facing.getAxis()) {
                case X -> middle.offset(0, i, j);
                case Y -> middle.offset(i, 0, j);
                case Z -> middle.offset(i, j, 0);
            };
            if (at.equals(pos)) continue;
            BlockState there = level.getBlockState(at);
            if (there.isCollisionShapeFullBlock(level, at)) HiddenBaseCutaway.faces(wall, level, there, at, facing);
        }
        HiddenBaseCutaway.faces(own, level, state, pos, folds ? new Direction[]{facing} : Direction.values());
        this.wall = wall;
        this.own = own;
    }
}
