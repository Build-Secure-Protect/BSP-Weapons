package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlock;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * A Siege turret (D908, D915): its foot is an ordinary block model; its four legs, and the house and barrels that {@link TurretBaseRenderer}
 * draws as it does a small turret's, unfold once it is set down and fold as it is picked up.
 */
public class SiegeTurretRenderer implements BlockEntityRenderer<SiegeTurretBlockEntity> {
    public SiegeTurretRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public void render(SiegeTurretBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null || be.turret().isEmpty() || !be.getBlockState().hasProperty(SiegeTurretBlock.FACING)) return;
        TurretBaseRenderer.Shown shown = TurretBaseRenderer.Shown.of(be.turret());
        if (shown.spec() == null || !TurretLook.siege(shown.spec())) return;
        int lit = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        TurretLook.Unfolded u = TurretLook.unfolded(shown.spec(), be.out(partial));
        legs(be, shown, u.legs(), stack, buffers, lit);
        TurretBaseRenderer.turret(be, partial, stack, buffers, lit, u.down() / 16, u.out(), u.tuck());
    }

    private static void legs(SiegeTurretBlockEntity be, TurretBaseRenderer.Shown shown, double out, PoseStack stack, MultiBufferSource buffers, int lit) {
        double away = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(be.stand());
        boolean far = away > TurretLook.FAR * TurretLook.FAR || Shaders.shadows();
        if (Shaders.shadows() && away > TurretLook.FAR * TurretLook.FAR) return;
        Matrix4f frame = be.mount().frame();
        stack.pushPose();
        Vec3 stand = be.stand().subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        stack.translate(stand.x, stand.y, stand.z);
        stack.last().pose().mul(frame);
        stack.last().normal().mul(new Matrix3f(frame));
        stack.translate(0, -0.5, 0);
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        if (TurretMeshes.usable()) TurretLook.legs(shown.spec(), out, far, (shape, at) -> TurretMeshes.shape(stack, lit, shape, at, TurretBaseRenderer.DARK));
        else {
            TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), lit, false);
            brush.stood = new Matrix3f(frame);
            brush.cellColour = TurretBaseRenderer.DARK;
            VertexConsumer to = buffers.getBuffer(RenderType.solid());
            TurretLook.legs(shown.spec(), out, far, (shape, at) -> brush.draw(to, shape, at));
        }
        stack.popPose();
    }
}
