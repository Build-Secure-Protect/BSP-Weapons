package com.mrgregles.bsp_weapons.mixin;

import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How strong an explosion is, which it tells nobody: a turret within it is hurt as a mob would be. */
@Mixin(Explosion.class)
public interface ExplosionAccess {
    @Accessor("radius")
    float bsp_weapons$radius();
}
