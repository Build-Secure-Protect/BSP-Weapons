package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.turret.TurretWreckEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

/** A turret's wreck on the ground: its item, larger than a dropped one, lying on its side and still. */
public class TurretWreckRenderer extends EntityRenderer<TurretWreckEntity> {
    private final ItemRenderer items;

    public TurretWreckRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
        shadowRadius = 0.25f;
    }

    @Override
    public void render(TurretWreckEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, 0.12, 0);
        pose.mulPose(Axis.YP.rotationDegrees(e.getId() * 47 % 360));
        pose.mulPose(Axis.ZP.rotationDegrees(24));
        pose.scale(1.7f, 1.7f, 1.7f);
        items.renderStatic(e.turret(), ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, pose, buffers, e.level(), e.getId());
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(TurretWreckEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
