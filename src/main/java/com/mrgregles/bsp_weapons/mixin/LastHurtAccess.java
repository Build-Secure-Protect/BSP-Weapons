package com.mrgregles.bsp_weapons.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How hard the last hit on a living thing was, which the game weighs the next one against: a pool's burn puts it back as it was. */
@Mixin(LivingEntity.class)
public interface LastHurtAccess {
    @Accessor("lastHurt")
    float bsp_weapons$lastHurt();

    @Accessor("lastHurt")
    void bsp_weapons$lastHurt(float amount);
}
