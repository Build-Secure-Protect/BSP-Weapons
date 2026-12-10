package com.mrgregles.bsp_weapons.mixin;

import com.mrgregles.bsp_weapons.machine.EmpStops;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A machine an EMP has stopped is not ticked until its time is up (D398): the game's own call of a block's ticker is
 * skipped at its head, for whatever mod the block is from. With nothing stopped anywhere this costs one read of a flag
 * a tick a block. The game offers no event for a block's tick, so this is the mod's one mixin; it injects at the head
 * of a method and redirects nothing.
 */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin {
    @Shadow
    @Final
    private BlockEntity blockEntity;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
    private void bspWeapons$skipWhileStopped(CallbackInfo ci) {
        if (EmpStops.any() && EmpStops.stopped(blockEntity.getLevel(), blockEntity.getBlockPos())) ci.cancel();
    }
}
