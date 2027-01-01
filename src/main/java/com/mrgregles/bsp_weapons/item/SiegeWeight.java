package com.mrgregles.bsp_weapons.item;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;

import java.util.UUID;

/** A Siege turret's weight (D906): whoever has one anywhere in their pack or on their cursor walks slower, no slower for a second one. Set and taken away by the server like a Siege Launcher's ({@link com.mrgregles.bsp_weapons.weapon.LauncherWalk}), and never saved. */
public final class SiegeWeight {
    public static final UUID MODIFIER = UUID.fromString("5b0c3a0e-6b0c-4f0b-9a53-0d5a7c1be921");

    private SiegeWeight() {
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide) update(event.player);
    }

    private static boolean carries(Player player) {
        Inventory pack = player.getInventory();
        for (int i = 0; i < pack.getContainerSize(); i++) if (pack.getItem(i).getItem() instanceof SiegeTurretItem) return true;
        return player.containerMenu.getCarried().getItem() instanceof SiegeTurretItem;
    }

    public static void update(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double amount = carries(player) ? WeaponsConfig.SIEGE_WALK.get() - 1 : 0;
        AttributeModifier now = speed.getModifier(MODIFIER);
        if (now == null ? amount == 0 : Math.abs(now.getAmount() - amount) < 1e-9) return;
        if (now != null) speed.removeModifier(MODIFIER);
        if (amount != 0) speed.addTransientModifier(new AttributeModifier(MODIFIER, "Siege turret's weight", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
}
