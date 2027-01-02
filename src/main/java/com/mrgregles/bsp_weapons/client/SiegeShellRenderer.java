package com.mrgregles.bsp_weapons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.SiegeShellEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A Siege Shell in flight: its own item's shape, its nose along its way. */
public class SiegeShellRenderer extends EntityRenderer<SiegeShellEntity> {
    /** Its length in blocks is this; it just fits the bore. */
    private static final float SCALE = 0.7f;
    private static ItemStack shell = ItemStack.EMPTY;

    public SiegeShellRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(SiegeShellEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 way = e.getDeltaMovement();
        if (way.lengthSqr() < 1e-9) return;
        if (shell.isEmpty()) shell = new ItemStack(ModItems.SIEGE_SHELL.get());
        pose.pushPose();
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
        pose.mulPose(Axis.XP.rotation((float) (Math.PI / 2 - Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z))))); // it stands on its foot as an item
        pose.scale(SCALE, SCALE, SCALE);
        Minecraft.getInstance().getItemRenderer().renderStatic(shell, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, e.level(), 0);
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(SiegeShellEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
