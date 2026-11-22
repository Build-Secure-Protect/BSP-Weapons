package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.weapon.SlugEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The slug in flight (D226, D242): the Dart, twelve voxels from its fins to its gold nose and three across, a block
 * long, lying along its flight with the nose forward. Plain colours shaded by face and drawn at full light, since it is
 * seen for a moment at most. The trail behind it is particles from the entity's client tick.
 */
public class SlugRenderer extends EntityRenderer<SlugEntity> {
    private static final int DARK = 0x14181E, GUNMETAL = 0x2E343D, GOLD = 0xD9B23A;
    private static final float VOXEL = 1 / 12f;

    public SlugRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(SlugEntity slug, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        var dir = slug.getDeltaMovement();
        float flightYaw = (float) Math.toDegrees(Mth.atan2(dir.x, dir.z)), flightPitch = (float) Math.toDegrees(Mth.atan2(dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z)));
        pose.mulPose(Axis.YP.rotationDegrees(flightYaw - 90));
        pose.mulPose(Axis.ZP.rotationDegrees(flightPitch));
        pose.scale(VOXEL, VOXEL, VOXEL);
        pose.translate(-6, -1.5, -1.5); // the Dart's middle on the entity; its length runs along x from the fins at 0 to the nose at 12
        VertexConsumer v = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f m = pose.last().pose();
        // a plus-shaped bar: the middle column whole, and one voxel out on each of the four sides
        plus(v, m, 1, 10, DARK);
        plus(v, m, 0, 2, GUNMETAL);   // the four fins at the tail
        plus(v, m, 5, 6, GOLD);       // the band
        plus(v, m, 10, 11, GOLD);     // the nose's shoulder
        box(v, m, 11, 1, 1, 12, 2, 2, GOLD); // and its point
        pose.popPose();
        super.render(slug, yaw, partial, pose, buffers, light);
    }

    /** A length of the plus-shaped bar from x0 to x1: three voxels tall through the middle, three wide through the middle. */
    private static void plus(VertexConsumer v, Matrix4f m, float x0, float x1, int colour) {
        box(v, m, x0, 0, 1, x1, 3, 2, colour);
        box(v, m, x0, 1, 0, x1, 2, 3, colour);
    }

    private static void box(VertexConsumer v, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int colour) {
        quad(v, m, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, colour, 0.7f);
        quad(v, m, x1, y0, z1, x1, y1, z1, x1, y1, z0, x1, y0, z0, colour, 0.7f);
        quad(v, m, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, colour, 0.5f);
        quad(v, m, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, colour, 1.0f);
        quad(v, m, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, colour, 0.85f);
        quad(v, m, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, colour, 0.85f);
    }

    private static void quad(VertexConsumer v, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int colour, float shade) {
        float r = ((colour >> 16) & 255) / 255f * shade, g = ((colour >> 8) & 255) / 255f * shade, b = (colour & 255) / 255f * shade;
        v.vertex(m, ax, ay, az).color(r, g, b, 1f).endVertex();
        v.vertex(m, bx, by, bz).color(r, g, b, 1f).endVertex();
        v.vertex(m, cx, cy, cz).color(r, g, b, 1f).endVertex();
        v.vertex(m, dx, dy, dz).color(r, g, b, 1f).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(SlugEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
