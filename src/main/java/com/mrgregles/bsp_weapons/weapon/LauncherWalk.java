package com.mrgregles.bsp_weapons.weapon;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.TickEvent;

import java.util.UUID;

/**
 * The Siege Launcher's weight (D536, D537): whoever holds one walks at seven tenths of their walking speed, and at half
 * while guiding a rocket. A movement modifier, set and taken away on each of the holder's ticks by the server, which tells
 * their client; it is never saved. That they cannot sprint with it is the class's no-sprint rule (D342).
 */
public final class LauncherWalk {
    /** The share of walking speed kept with a launcher in hand (D536), and while guiding a rocket (D537). */
    public static final double HELD = 0.7, GUIDING = 0.5;
    public static final UUID MODIFIER = UUID.fromString("d3597886-3ee6-413b-ae55-ddecb279db1f");

    private LauncherWalk() {
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide) update(event.player);
    }

    /** The share of walking speed the holder keeps now: 1 with no launcher in either hand. */
    public static double share(LivingEntity holder) {
        if (!Steering.guides(holder.getMainHandItem()) && !Steering.guides(holder.getOffhandItem())) return 1;
        return Steering.guiding(holder, holder.level().getGameTime()) ? GUIDING : HELD;
    }

    /** Sets the holder's modifier to what they carry now, changing it only when it must change. */
    public static void update(LivingEntity holder) {
        AttributeInstance speed = holder.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double share = share(holder);
        AttributeModifier now = speed.getModifier(MODIFIER);
        if (share >= 1) {
            if (now != null) speed.removeModifier(MODIFIER);
            return;
        }
        double amount = share - 1;
        if (now != null && Math.abs(now.getAmount() - amount) < 1e-9) return;
        if (now != null) speed.removeModifier(MODIFIER);
        speed.addTransientModifier(new AttributeModifier(MODIFIER, "Siege Launcher's weight", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
}
