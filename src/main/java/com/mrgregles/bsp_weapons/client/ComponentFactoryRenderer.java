package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlock;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity;
import com.mrgregles.bsp_weapons.factory.ComponentRecipe;
import com.mrgregles.bsp_weapons.factory.TurretComponent;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * What moves in a Component Factory (D826): in each working chamber the piece that grows on its plinth, the ring that scans it and
 * two welders, and the shutter as it rolls up. Everything else, its lights with it, is the ground's own mesh. Each motion is a
 * whole number of turns of one job, so it runs faster with the job, stands with it and meets itself where the next begins. It is
 * drawn only near by and while the machine's own spaces are in view, from shapes kept on the graphics card.
 */
public class ComponentFactoryRenderer implements BlockEntityRenderer<ComponentFactoryBlockEntity> {
    private static final int CELL = 0x9FC4D2, DARK = 0x1B2226, TORCH = 0xFFD9A0, TORCH_OFF = 0x4A3A2C;
    /** The middle of a chamber, to either side of the machine's own, and a sixteenth's share of a block. */
    private static final float ROOM = 8.4f, PIXEL = 1 / 16f;
    /** The size a component is shown at: the widest of them, some 22 of its own voxels, is as wide as the plinth. */
    private static final float PIECE = 0.42f * 16;
    /** With a shader pack each face is sent every frame, which costs ten times as much: then only this near. */
    private static final double PLAIN_FAR = 12;

    public ComponentFactoryRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return (int) TurretLook.FAR;
    }

    @Override
    public void render(ComponentFactoryBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null || !be.getBlockState().hasProperty(ComponentFactoryBlock.FACING)) return;
        if (!TurretMeshes.usable() && !Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().closerThan(Vec3.atCenterOf(be.getBlockPos()), PLAIN_FAR)) return;
        Direction facing = be.getBlockState().getValue(ComponentFactoryBlock.FACING);
        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        stack.translate(0.5, 0, 0); // the middle of its floor
        stack.scale(PIXEL, PIXEL, PIXEL);
        moving(be, partial, stack, buffers, light, facing.getAxis() == Direction.Axis.X);
        stack.popPose();
    }

    /** What moves, in sixteenths about the middle of the machine's floor with its glass to +z: in the world and on the machine's screen. */
    static void moving(ComponentFactoryBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, boolean sideways) {
        boolean kept = TurretMeshes.usable();
        TurretShapes.Brush brush = kept ? null : new TurretShapes.Brush(stack.last(), light, sideways);
        VertexConsumer out = kept ? null : buffers.getBuffer(RenderType.solid());
        Draw draw = (shape, at, cell) -> {
            if (brush == null) TurretMeshes.shape(stack, light, shape, at, cell);
            else {
                brush.cellColour = cell;
                brush.draw(out, shape, at);
            }
        };
        for (int line = 0; line < ComponentFactoryBlockEntity.LINES; line++) {
            if (line == 1 && !be.getBlockState().getValue(ComponentFactoryBlock.SECOND)) continue;
            boolean on = be.running(line);
            float x = line == 0 ? -ROOM : ROOM, p = be.progress(line, partial), a = p * Mth.TWO_PI;
            draw.at("factory.ring", new Matrix4f().translate(x, 9.6f + 8 * (0.5f - 0.5f * Mth.cos(a * 2)), 1), on ? TurretAssemblerRenderer.mix(DARK, CELL, 0.8f + 0.2f * Mth.sin(a * 5)) : DARK);
            for (int s = -1; s <= 1; s += 2) {
                Matrix4f arm = new Matrix4f().translate(x + s * 3.6f, 26, 1).rotateZ(-s * (0.28f + 0.2f * Mth.sin(a * 3 + s))).rotateX(0.25f * Mth.sin(a * 3 + s * 2));
                draw.at("factory.arm", arm, DARK);
                draw.at("factory.tip", arm, on && Mth.sin(a * 14 + s) > -0.3f ? TORCH : TORCH_OFF);
            }
        }
        float hangs = be.shutter(partial);
        if (hangs > 0) for (int i = 0; i < 6; i++) {
            float up = (1 - hangs) * 21;
            if (8.1f + i * 3.56f + up < 28) draw.at("factory.slat." + i, new Matrix4f().translate(0, up, 0), DARK);
        }
        // the pieces last: they draw in a buffer of their own
        for (int line = 0; line < ComponentFactoryBlockEntity.LINES; line++) {
            if (line == 1 && !be.getBlockState().getValue(ComponentFactoryBlock.SECOND) || !be.busy(line)) continue;
            ComponentRecipe recipe = be.recipe(line);
            TurretComponent component = be.component(line);
            if (recipe == null || component == null) continue;
            ItemStack piece = recipe.result();
            float p = be.progress(line, partial), grown = Math.min(1, p * 1.15f), size = PIECE * (0.35f + 0.65f * grown * grown * (3 - 2 * grown));
            boolean flat = component == TurretComponent.TURRET_PLATE || component == TurretComponent.LOGIC_WAFER || component == TurretComponent.CONTROL_BOARD;
            Matrix4f at = new Matrix4f().translate(line == 0 ? -ROOM : ROOM, 14.4f, 1).rotateY(p * Mth.TWO_PI).rotateX(flat ? 0.5f : 0).rotateY(-0.5f).scale(size).translate(-0.5f, -0.5f, -0.5f);
            if (kept) TurretMeshes.model(stack, light, piece, at);
            else {
                stack.pushPose();
                stack.last().pose().mul(at);
                stack.last().normal().mul(at.normalize3x3(new org.joml.Matrix3f()));
                TurretMeshes.model(stack, buffers.getBuffer(Sheets.cutoutBlockSheet()), light, piece);
                stack.popPose();
            }
        }
    }

    private interface Draw {
        void at(String shape, Matrix4f place, int cell);
    }
}
