package com.mrgregles.bsp_weapons.mixin;

import com.mrgregles.bsp_weapons.item.WeaponItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A weapon's shot is not a re-equip (WP-14): the game drops a used item out of view and brings it back up after each use, as a
 * snowball thrown, which on a weapon hides the kick under a dip of half a block with every click. For a weapon in that hand
 * the drop is skipped; anything else is as the game has it. The client only.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemUsedMixin {
    @Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
    private void bspWeapons$noDropOnAShot(InteractionHand hand, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getItemInHand(hand).getItem() instanceof WeaponItem) ci.cancel();
    }
}
