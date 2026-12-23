package com.mrgregles.bsp_weapons.mixin.ae2;

import com.mrgregles.bsp_weapons.compat.Ae2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The same answer where AE2 asks a block's network for its power and passes its node by (D664): see {@link GridNodeMixin}. */
@Pseudo
@Mixin(targets = "appeng.me.ManagedGridNode", remap = false)
public abstract class ManagedGridNodeMixin {
    @Shadow(remap = false)
    public abstract appeng.api.networking.IGridNode getNode();

    @Inject(method = "isPowered", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void bspWeapons$offWhileStopped(CallbackInfoReturnable<Boolean> cir) {
        if (Ae2.anyOff() && getNode() != null && Ae2.isOff(getNode())) cir.setReturnValue(false);
    }
}
