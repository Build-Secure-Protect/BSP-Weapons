package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.compat.Shaders;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.RingBay;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlock;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The Turret Assembler's moving things (D742, D745): its two arms on the ring, the hatch, the lights that fill as a job goes
 * on, the part in the claw, the sparks of the weld and the turret on the plate. The frame itself is the block's own model. The
 * motion is {@link RingBay}'s. It is drawn only while the machine's own spaces are in view, and beyond {@link TurretLook#FAR}
 * blocks the turret is its outer shape.
 */
public class TurretAssemblerRenderer implements BlockEntityRenderer<TurretAssemblerBlockEntity> {
    private static final int CELL = 0x9FC4D2, DARK = 0x1B2226, WORK = 0xE8B45C, SPARK = 0xFFD98A, TORCH = 0xFFF2D0, TORCH_OFF = 0x6A4A30, EYE_OFF = 0x2A211C;
    private static final float[] LAMPS = {3.4f, 2.1f, 2.8f, 1.5f};
    private static final int SPARKS = 14;
    /** A Siege turret is shown at less than half its size, or it would not fit between the arms; and how high its house starts. */
    private static final float SIEGE_SIZE = 0.42f, SIEGE_FOOT = 9;

    public TurretAssemblerRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TurretAssemblerBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null || !be.getBlockState().hasProperty(TurretAssemblerBlock.FACING)) return;
        Direction facing = be.getBlockState().getValue(TurretAssemblerBlock.FACING);
        boolean stopped = be.stopped();
        float progress = be.progress(partial);
        TurretSpec job = be.job();
        boolean working = job != null && !job.parts().isEmpty() && progress >= 0;
        // the beat of its lights and of the torch; a machine that is stopped has none
        float now = stopped ? 0 : (be.getLevel().getGameTime() % 72000 + partial) / 20f;
        int parts = working ? job.parts().size() : 1;
        RingBay.Moment m = working ? RingBay.at(be.takingApart() ? 1 - progress : progress, parts, TurretLook.mantis(job), now * 3) : RingBay.REST;
        TurretSpec plate = working ? new TurretSpec(job.pattern(), job.coreTier(), job.parts().subList(0, m.placed())) : be.plate();
        if (plate != null && plate.part(PartKind.CHASSIS) == null) plate = null;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean far = eye.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) > TurretLook.FAR * TurretLook.FAR;

        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        stack.translate(0.5, 0, -0.5); // the middle of its floor
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        TurretShapes.Brush brush = new TurretShapes.Brush(stack.last(), light, facing.getAxis() == Direction.Axis.X);
        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        float pulse = 0.78f + 0.2f * Mth.sin(now * (working ? 5 : 1.8f));
        int cell = stopped ? DARK : mix(DARK, CELL, pulse);
        brush.cellColour = cell;
        // the arms and the hatch
        arm(brush, out, m.carrier(), "arm.claw");
        arm(brush, out, m.welder(), "arm.welder");
        for (int side = 0; side < 2; side++) {
            Matrix4f door = new Matrix4f();
            if (side == 1) door.translate(0, 0, -26.5f).rotateY(Mth.PI);
            brush.draw(out, "door", door.translate(3.9f * 0.9f * m.hatch(), 0, 0).scale(1 - 0.9f * m.hatch(), 1, 1));
        }
        // the bars of the four pillars, which fill as the job goes on, and the console's lamps
        for (int i = 0; i < 4; i++) {
            boolean lit = !working || progress * 4 > i + 0.02f;
            brush.cellColour = stopped ? DARK : mix(DARK, working ? WORK : CELL, lit ? pulse : 0.12f);
            for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) brush.draw(out, "cube", new Matrix4f().translate(a * 13.4f, 8.7f + i * 3.6f, b * 15.45f).scale(1.8f, 3, 0.5f));
        }
        brush.cellColour = cell;
        for (int i = 0; i < 4 && !far; i++) brush.draw(out, "cube", new Matrix4f().translate(-3.7f + LAMPS[i], 8.95f - i * 0.62f, 13.3f + i * 0.5f).rotateX(0.89f).scale(LAMPS[i] * 2, 0.2f, 0.45f));
        // the torch and its sparks
        boolean welding = working && !stopped && m.weld() > 0.5f;
        Vector3f hand = m.welder().hand();
        if (!far) {
            brush.cellColour = welding ? TORCH : TORCH_OFF;
            brush.draw(out, "cube", new Matrix4f().translate(hand).scale(0.6f));
        }
        if (welding && !far) {
            brush.cellColour = SPARK;
            for (int i = 0; i < SPARKS; i++) {
                float k = Mth.frac(now * 2.3f + i / (float) SPARKS);
                brush.draw(out, "cube", new Matrix4f().translate(hand.x + Mth.sin(i * 2.4f) * k * 6, hand.y + k * 3 - k * k * 11, hand.z + Mth.cos(i * 2.4f) * k * 6).scale(0.42f * (1 - k * 0.7f)));
            }
        }
        // the turret on the plate, small enough for the arms to go round it; the Mantis stands a little aside while they work
        boolean siege = TurretLook.siege(plate);
        Matrix4f place = new Matrix4f().translate(0, siege ? 5 - SIEGE_FOOT * SIEGE_SIZE : RingBay.PLATE, 0).scale(siege ? SIEGE_SIZE : RingBay.SIZE);
        double turn = working ? TurretLook.mantis(job) ? 0.6 : 0 : Math.sin(now * 0.6) * 0.32, spin = now * 0.5;
        if (plate != null) {
            ItemStack chassis = item(plate.part(PartKind.CHASSIS));
            int glow = PartItem.glowOf(chassis);
            TurretMeshes.Paint paint = new TurretMeshes.Paint(stopped ? DARK : mix(DARK, glow, 0.86f + 0.14f * Mth.sin(now * 3.2f)), stopped ? EYE_OFF : TurretShapes.EYE, 0, 1);
            stack.pushPose();
            stack.last().pose().mul(place); // the same size every way: the directions of its faces stay as they are
            TurretMeshes.turret(stack, buffers, light, plate, TurretMeshes.Build.of(plate, PartItem.colourOf(chassis)), paint, new TurretMeshes.Stance(turn, 0, spin, 0, 0), far, null, facing.getAxis() == Direction.Axis.X);
            stack.popPose();
        }
        // what comes after draws in buffers of its own, so the machine's is finished with here
        if (m.carried() >= 0 && !far) carried(job.parts().get(m.carried()), m.carrier(), stack, buffers, light);
        brush.panes = !Shaders.inUse();
        if (plate != null && !far && !stopped && plate.part(PartKind.SHIELD) != null) shield(brush, buffers.getBuffer(Sheets.translucentCullBlockSheet()), plate, turn, 0, now, place);
        stack.popPose();
    }

    /** The see-through shield, its panes breathing slowly. */
    static void shield(TurretShapes.Brush brush, VertexConsumer out, TurretSpec spec, double turn, double up, float now, Matrix4f place) {
        shield(brush, out, spec, turn, up, now, place, 1);
    }

    /** The same from the kept shapes, for a turret in the world. Only while they are usable. */
    static void shield(PoseStack stack, TurretSpec spec, int glow, double turn, double up, float now, float strength) {
        TurretLook.shield(spec, turn, up, (shape, at) -> TurretMeshes.haze(stack, shape, at, glow, breath(shape, now) * strength));
    }

    /** How strongly a shield's panes and lines show: they breathe slowly. */
    private static float breath(String shape, float now) {
        boolean line = shape.endsWith("line");
        return shape.startsWith("front") ? line ? 0.7f + 0.2f * Mth.sin(now * 2.2f + 1) : 0.22f + 0.05f * Mth.sin(now * 2.2f) : line ? 0.2f + 0.07f * Mth.sin(now * 2 + 1) : 0.08f + 0.04f * Mth.sin(now * 2);
    }

    /** The same at a share of its strength. */
    static void shield(TurretShapes.Brush brush, VertexConsumer out, TurretSpec spec, double turn, double up, float now, Matrix4f place, float strength) {
        int glow = PartItem.glowOf(item(spec.part(PartKind.CHASSIS)));
        TurretLook.shield(spec, turn, up, (shape, at) -> {
            if (brush.panes || shape.endsWith("line")) brush.haze(out, shape, new Matrix4f(place).mul(at), glow, bold(brush, breath(shape, now)) * strength);
        });
    }

    private static float bold(TurretShapes.Brush brush, float alpha) {
        return brush.panes ? alpha : Math.min(1, alpha * 3);
    }

    /** The shield of a turret in the world, with the Ripple (D786): light runs outward from where a hit met it, and as it breaks it opens from that point. {@code on} is that point in the shield's own frame. */
    static void shield(TurretShapes.Brush brush, VertexConsumer out, TurretSpec spec, double turn, double up, float now, Matrix4f place, float strength, org.joml.Vector3f on, double sinceMet, double sinceBroke) {
        int glow = PartItem.glowOf(item(spec.part(PartKind.CHASSIS)));
        TurretShapes.Glow look = (x, y, z) -> {
            double d = Math.sqrt((x - on.x) * (x - on.x) + (y - on.y) * (y - on.y) + (z - on.z) * (z - on.z));
            if (sinceBroke < BREAKS) {
                double q = sinceBroke * 40 - d;
                return q > 0 ? -1 : (float) Math.exp(-(q / 3) * (q / 3));
            }
            double ring = (d - sinceMet * 46) / 2.6;
            return (float) (Math.exp(-ring * ring) * (1 - sinceMet / RIPPLE));
        };
        TurretLook.shield(spec, turn, up, (shape, at) -> {
            boolean front = shape.startsWith("front"), line = shape.endsWith("line");
            if (!brush.panes && !line) return;
            float alpha = front ? line ? 0.7f : 0.22f : line ? 0.2f : 0.08f;
            brush.haze(out, shape, new Matrix4f(place).mul(at), glow, bold(brush, alpha) * strength, look);
        });
    }

    /** Seconds a ripple runs, and a breaking shield takes to be gone. */
    static final double RIPPLE = 0.7, BREAKS = 1.2;

    private static void arm(TurretShapes.Brush brush, VertexConsumer out, RingBay.Arm arm, String tip) {
        Matrix4f[] at = arm.frames();
        brush.draw(out, "arm.mount", at[0]);
        brush.draw(out, "arm.upper", at[1]);
        brush.draw(out, tip, at[2]);
    }

    /** The part in the claw: its own item, hung by its top and kept upright. */
    private static void carried(PartSpec part, RingBay.Arm arm, PoseStack stack, MultiBufferSource buffers, int light) {
        ItemStack item = item(part);
        if (item.isEmpty()) return;
        float[] size = TurretShapes.held(part.type());
        float scale = (part.kind() == PartKind.CHASSIS ? 0.72f : 0.6f) * Math.min(1, 15 / size[1]);
        Vector3f hand = arm.hand();
        stack.pushPose();
        stack.translate(hand.x, hand.y - size[0] * scale / 2 - 0.1f, hand.z);
        stack.mulPose(Axis.YP.rotation(arm.angle()));
        stack.scale(16 * scale, 16 * scale, 16 * scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(item, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, stack, buffers, null, 0);
        stack.popPose();
    }

    static ItemStack item(PartSpec part) {
        PartItem item = part == null ? null : ModItems.part(part.type());
        return item == null ? ItemStack.EMPTY : item.of(part.material(), part.rarity());
    }

    static int mix(int from, int to, float q) {
        float s = Mth.clamp(q, 0, 1);
        int r = Math.round(Mth.lerp(s, from >> 16 & 255, to >> 16 & 255)), g = Math.round(Mth.lerp(s, from >> 8 & 255, to >> 8 & 255)), b = Math.round(Mth.lerp(s, from & 255, to & 255));
        return r << 16 | g << 8 | b;
    }
}
