package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.weapon.TurretShotEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Each bolt of a turret's shot as a bright bar along its own flight, from the muzzle on; a Scatter barrel's seven are smaller. None is wide enough to touch the tiles of a barrel shield, whose middle is open. */
public class TurretShotRenderer extends EntityRenderer<TurretShotEntity> {
    /** Half the width of a bolt, in blocks; two barrels leave a bolt 0.0625 before it touches a tile. */
    static final float BOLT = 0.036f, PELLET = 0.022f, HEAVY = 2.2f;
    /** Where the muzzle ends, along a bolt's flight from inside the turret. */
    private static final double MUZZLE = 1;

    public TurretShotRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /** Its bolts spread away from where it stands itself, so it is not left out for its own small box being out of view. */
    @Override
    public boolean shouldRender(TurretShotEntity shot, Frustum view, double x, double y, double z) {
        return shot.shouldRender(x, y, z) && view.isVisible(shot.getBoundingBox().inflate(4));
    }

    @Override
    public void render(TurretShotEntity shot, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        double far = Math.min(shot.range(), shot.travelled() + shot.speed() * partial);
        if (far <= MUZZLE) return;
        boolean scatter = shot.pellets() > 1;
        float half = (scatter ? PELLET : BOLT) * (shot.heavy() ? HEAVY : 1);
        double length = Math.min(scatter ? 0.8 : 1.3, far - MUZZLE);
        int c = shot.colour();
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Vec3 here = shot.getPosition(partial);
        for (int i = 0; i < shot.bolts(); i++) {
            if (shot.spent(i)) continue;
            Vec3 at = shot.pivot().add(shot.offset(i, Math.min(far, shot.end(i)))).subtract(here), way = shot.way(i);
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            stack.mulPose(Axis.YP.rotation((float) (Mth.atan2(way.x, way.z) - Math.PI / 2)));
            stack.mulPose(Axis.ZP.rotation((float) Mth.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z))));
            var m = stack.last().pose();
            LaserBoltRenderer.box(out, m, (float) -length, -half, -half, 0, half, half, r, g, b, 0.9f);
            LaserBoltRenderer.box(out, m, (float) -length * 0.7f, -half * 0.5f, -half * 0.5f, 0.02f, half * 0.5f, half * 0.5f, 1, 1, 1, 0.9f);
            stack.popPose();
        }
    }

    @Override
    public ResourceLocation getTextureLocation(TurretShotEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
