package com.mrgregles.bsp_weapons.mixin;

import com.mrgregles.bsp_weapons.client.HubHands;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Puts the hands of whoever fires from a Turret Controller Hub on its levers (D854). The game poses an arm only by the item it holds,
 * and these hold none; so as a model has taken its pose, {@link HubHands#pose} turns the arms of that one player, and changes nothing
 * for anyone else. The client only.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void bspWeapons$handsOnTheLevers(LivingEntity who, float walk, float walked, float age, float yaw, float pitch, CallbackInfo ci) {
        HubHands.pose((HumanoidModel<?>) (Object) this, who);
    }
}
