package com.mrgregles.bsp_weapons.mixin.ae2;

import com.mrgregles.bsp_weapons.compat.Ae2;
import com.mrgregles.bsp_weapons.compat.Ae2Node;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A block of Applied Energistics 2 that an EMP has stopped answers "not powered" (D664): the question most AE2 devices ask of
 * their place on the network before they work, so a drive, a terminal or a bus goes off as it does in a power cut, and the network
 * runs on. AE2's api has no way to turn one block off, so this mod reaches into another mod's own code here and in
 * the two mixins beside this one ({@link ManagedGridNodeMixin}, {@link TickManagerServiceMixin}), and nowhere else. They
 * are not applied without AE2 ({@link Ae2MixinPlugin}); where AE2 has changed and it does not take, {@link Ae2} says so in the log.
 */
@Pseudo
@Mixin(targets = "appeng.me.GridNode", remap = false)
public abstract class GridNodeMixin implements Ae2Node {
    @Inject(method = "isPowered", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void bspWeapons$offWhileStopped(CallbackInfoReturnable<Boolean> cir) {
        if (Ae2.anyOff() && Ae2.isOff(this)) cir.setReturnValue(false);
    }
}
