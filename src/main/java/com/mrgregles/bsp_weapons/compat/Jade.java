package com.mrgregles.bsp_weapons.compat;

import com.mrgregles.bsp_weapons.turret.Disguising;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Jade, which shows the name of the block looked at: a hidden base or a disguised alarm of another side is, to it, the block it is disguised as (D869). Jade alone loads this class. */
@WailaPlugin
public final class Jade implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.addRayTraceCallback((hit, accessor, original) -> {
            if (!(accessor instanceof BlockAccessor block) || !(block.getBlock() instanceof Disguising)) return accessor;
            BlockState as = Disguising.passesFor(block.getLevel(), block.getPosition(), block.getSide(), block.getPlayer());
            return as == null ? accessor : registration.blockAccessor().from(block).blockState(as).blockEntity((BlockEntity) null).serverData(new CompoundTag()).build();
        });
    }
}
