package com.mrgregles.bsp_weapons.mixin;

import com.mrgregles.bsp_weapons.turret.Guarded;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** How hard a block is belongs to its state and cannot depend on where it stands: a turret's blocks answer for themselves while they are guarded. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @Shadow
    public abstract Block getBlock();

    @Shadow
    protected abstract BlockState asState();

    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void bsp_weapons$guarded(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (getBlock() instanceof Guarded block && level instanceof ServerLevel && block.guarded(level, pos, asState())) cir.setReturnValue(-1f);
    }
}
