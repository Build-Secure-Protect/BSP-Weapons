package com.mrgregles.bsp_weapons.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mrgregles.bsp_weapons.client.ThirdPersonMotion;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A weapon raised to aim is laid along its arm (WP-14d, R6): the game hangs a held item from the hand for an arm that hangs, so
 * a raised arm would point it at the sky. Just before the game draws the item at the hand, a player's raised weapon is turned a
 * quarter at the wrist and rolled as it reloads ({@link ThirdPersonMotion#beforeItem}). The game offers no event there; this
 * injects before one call and changes nothing else. The client only.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    /** One whose hands are on a Hub's levers holds nothing else in them (D854). */
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void bspWeapons$handsAreFull(LivingEntity holder, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (com.mrgregles.bsp_weapons.client.HubHands.full(holder)) ci.cancel();
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"), require = 0)
    private void bspWeapons$layAlongTheArm(LivingEntity holder, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        ThirdPersonMotion.beforeItem(((net.minecraft.client.renderer.entity.layers.RenderLayer<?, ?>) (Object) this).getParentModel(), holder, stack, arm, pose);
    }
}
