package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlock;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.parts.PartKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** The turret on its base, at rest: its cells pulse with charge, and with none, or held by an EMP, they go dark and its barrels droop. The base is an ordinary block and an empty one costs nothing here; beyond {@link TurretLook#FAR} blocks only the outer shape is drawn. */
public class TurretBaseRenderer implements BlockEntityRenderer<TurretBaseBlockEntity> {
    private static final int DARK = 0x15181B, EYE_OFF = 0x3A2A22;
    private static final float DROOP = -0.35f;
    /** As far as the longest a turret can shoot, so that what fires at a player can be seen. */
    private static final int SEEN = 128;

    public TurretBaseRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public int getViewDistance() {
        return SEEN;
    }

    @Override
    public void render(TurretBaseBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        TurretSpec spec = TurretItem.specOf(be.turret());
        if (spec == null || spec.part(PartKind.CHASSIS) == null || be.getLevel() == null || !be.getBlockState().hasProperty(TurretBaseBlock.TURN)) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean far = eye.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > TurretLook.FAR * TurretLook.FAR;
        boolean live = !be.stopped() && be.energy().getEnergyStored() > 0;
        float now = (be.getLevel().getGameTime() % 72000 + partial) / 20f;
        Matrix4f frame = be.mount().frame();
        // the base is a full block to light, so the turret is lit by the space it stands in
        int lit = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(be.mount().facing()));
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        stack.last().pose().mul(frame);
        stack.last().normal().mul(new Matrix3f(frame));
        stack.translate(0, -0.5, 0);
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), lit, false);
        brush.stood = new Matrix3f(frame);
        ItemStack chassis = TurretItem.chassisOf(be.turret());
        brush.metalColour = TurretItem.colourOf(be.turret());
        brush.cellColour = live ? TurretAssemblerRenderer.mix(DARK, TurretItem.glowOf(be.turret()), 0.8f + 0.2f * Mth.sin(now * 2.2f)) : DARK;
        if (!live || chassis.isEmpty()) brush.eyeColour = EYE_OFF;
        double up = live ? 0 : DROOP;
        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        TurretLook.compose(spec, 0, up, live ? now * 0.5 : 0, far, false, (shape, at) -> brush.draw(out, shape, at));
        if (live && !far && spec.part(PartKind.SHIELD) != null) TurretAssemblerRenderer.shield(brush, buffers.getBuffer(Sheets.translucentCullBlockSheet()), spec, 0, up, now, new Matrix4f());
        stack.popPose();
    }
}
