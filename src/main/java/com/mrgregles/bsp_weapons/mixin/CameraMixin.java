package com.mrgregles.bsp_weapons.mixin;

import com.mrgregles.bsp_weapons.client.GunnerClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player who fires a turret looks from over its barrels (D702): the camera stands there, turned by the player's own look, and
 * counts as apart from the player, so their body is drawn where it stands. The client only.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 at);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void bspWeapons$fromTheTurret(BlockGetter level, Entity entity, boolean thirdPerson, boolean mirrored, float partial, CallbackInfo ci) {
        if (entity != Minecraft.getInstance().player) return;
        Vec3 eye = GunnerClient.eye();
        if (eye == null) return;
        setRotation(entity.getViewYRot(partial), GunnerClient.tipped(entity.getViewXRot(partial)));
        setPosition(eye);
        detached = true;
    }
}
