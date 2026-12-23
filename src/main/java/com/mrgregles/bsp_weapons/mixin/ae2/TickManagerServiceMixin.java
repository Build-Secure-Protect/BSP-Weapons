package com.mrgregles.bsp_weapons.mixin.ae2;

import appeng.api.networking.ticking.TickRateModulation;
import appeng.me.service.helpers.TickTracker;
import com.mrgregles.bsp_weapons.compat.Ae2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The work of a stopped AE2 block is skipped in its network's tick (D649, D664), as a machine's is in the game's: an assembler, an
 * inscriber, a charger and an annihilation plane never ask whether they have power, they take it. AE2 asks it again as soon as
 * it would have, so it is back at work as its stop ends. An ME tunnel is let through: its tick is where it lets go of its other end.
 */
@Pseudo
@Mixin(targets = "appeng.me.service.TickManagerService", remap = false)
public abstract class TickManagerServiceMixin {
    @Inject(method = "unsafeTickingRequest", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void bspWeapons$skipWhileStopped(TickTracker tracker, int ticks, CallbackInfoReturnable<TickRateModulation> cir) {
        if (Ae2.anyOff() && Ae2.isOff(tracker.getNode()) && !Ae2.isTunnel(tracker.getNode())) cir.setReturnValue(TickRateModulation.SAME);
    }
}
