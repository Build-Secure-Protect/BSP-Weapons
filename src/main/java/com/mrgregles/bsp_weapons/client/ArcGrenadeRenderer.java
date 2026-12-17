package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A thrown Arc Grenade (D469, D473 to D475): the Cage Orb with its tab flipped out, its voxel model scaled to its true size, tumbling end over end while it flies and bounces and standing upright on its foot once it lies still. Its ball
 * turns faster and faster over the fuse. Seen from within sixteen blocks (D456) its ball and lamps blink, two blinks a second
 * rising to eight, with a glow round it while lit, and once it has landed a faint ring on the ground shows the four blocks its
 * burst will reach; from further off it is drawn dark and without the ring.
 */
public class ArcGrenadeRenderer extends EntityRenderer<ArcGrenadeEntity> {
    /** The model's sixteen units scaled to the grenade's true size: its 13 voxels at the family's scale, where a player is 118, are about a fifth of a block. */
    public static final float SCALE = 0.244f;
    /** Half the model's height (13 of its 16 units): the grenade turns about its middle and stands on its foot. */
    private static final float HALF = 6.5f / 16f;

    public ArcGrenadeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.1f;
    }

    @Override
    public void render(ArcGrenadeEntity g, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        double seconds = g.seconds(partial);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean near = eye.distanceToSqr(g.getX(), g.getY(), g.getZ()) <= ArcGrenadeEntity.WARNING_RANGE * ArcGrenadeEntity.WARNING_RANGE;
        boolean lit = near && ArcGrenadeEntity.blinkOn(seconds);
        pose.pushPose();
        pose.translate(0, SCALE * HALF, 0);
        if (!g.isNoGravity()) { // in flight or bouncing: end over end, about the axis across its path
            Vec3 v = g.getDeltaMovement();
            if (v.horizontalDistanceSqr() > 1e-6) pose.mulPose(Axis.YP.rotation((float) Math.atan2(v.x, v.z)));
            pose.mulPose(Axis.XP.rotation((float) (seconds * 12)));
        }
        pose.scale(SCALE, SCALE, SCALE);
        pose.translate(-0.5, -0.5, -0.5);
        VertexConsumer out = buffers.getBuffer(Sheets.cutoutBlockSheet());
        var items = Minecraft.getInstance().getItemRenderer();
        // the body at the light where it is: its lamps and stud carry their own full light when lit
        items.renderModelLists(GrenadeItemRenderer.model(lit ? GrenadeItemRenderer.THROWN_ON : GrenadeItemRenderer.THROWN_OFF), g.getItem(), light, OverlayTexture.NO_OVERLAY, pose, out);
        GrenadeItemRenderer.drawBall(pose, lit ? GrenadeItemRenderer.BALL : GrenadeItemRenderer.BALL_OFF, ArcGrenadeEntity.ballTurns(seconds, true), g.getItem(), lit ? LightTexture.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, out);
        if (lit) { // the glow round it
            Vector3f c = GrenadeItemRenderer.ballCentre();
            VertexConsumer glow = buffers.getBuffer(GlowType.GLOW);
            float h = 0.42f;
            box(glow, pose.last().pose(), c.x - h, c.y - h, c.z - h, c.x + h, c.y + h, c.z + h, 0.49f, 1f, 0.9f, 0.22f);
        }
        pose.popPose();
        if (near && g.landed()) { // on the ground under it, whether it lies there or is between bounces
            double y = Mth.lerp(partial, g.yOld, g.getY()), ground = groundBelow(g, y);
            if (!Double.isNaN(ground)) ring(buffers.getBuffer(GlowType.GLOW), pose.last().pose(), (float) ArcGrenadeEntity.BURST, (float) (ground - y + 0.03));
        }
        super.render(g, yaw, partial, pose, buffers, light);
    }

    /** The top of the first solid block at or under the grenade, up to four blocks down; NaN when there is none that near. */
    static double groundBelow(ArcGrenadeEntity g, double y) {
        var level = g.level();
        net.minecraft.core.BlockPos.MutableBlockPos p = net.minecraft.core.BlockPos.containing(g.getX(), y + 0.02, g.getZ()).mutable();
        for (int i = 0; i < 5; i++, p.move(net.minecraft.core.Direction.DOWN)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top <= y + 0.05) return top;
        }
        return Double.NaN;
    }

    /** A faint flat ring round the grenade at its burst's reach (the glow type draws both sides). */
    static void ring(VertexConsumer v, Matrix4f m, float r, float y) {
        int n = 64;
        float w = 0.06f, red = 0.1f, green = 0.83f, blue = 0.69f, a = 0.35f, in = r - w, out = r + w;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            float x0 = (float) Math.cos(a0), z0 = (float) Math.sin(a0), x1 = (float) Math.cos(a1), z1 = (float) Math.sin(a1);
            v.vertex(m, x0 * in, y, z0 * in).color(red, green, blue, a).endVertex();
            v.vertex(m, x0 * out, y, z0 * out).color(red, green, blue, a).endVertex();
            v.vertex(m, x1 * out, y, z1 * out).color(red, green, blue, a).endVertex();
            v.vertex(m, x1 * in, y, z1 * in).color(red, green, blue, a).endVertex();
        }
    }

    /** A box of six faces in one colour, for the glow. */
    static void box(VertexConsumer v, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b, float a) {
        float[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] faces = {{0, 3, 2, 1}, {4, 5, 6, 7}, {0, 4, 7, 3}, {1, 2, 6, 5}, {3, 7, 6, 2}, {0, 1, 5, 4}};
        for (int[] f : faces) for (int i : f) v.vertex(m, c[i][0], c[i][1], c[i][2]).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(ArcGrenadeEntity g) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
