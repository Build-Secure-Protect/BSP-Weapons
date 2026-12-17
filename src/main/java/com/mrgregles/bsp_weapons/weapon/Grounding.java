package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.Curios;
import com.mrgregles.bsp_weapons.compat.Mekanism;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A Disrupted player's jetpack and powered suit are off for the config's seconds (D379), however long the Disruption
 * itself is. Three kinds are known. A jetpack in the item tag {@code bsp_weapons:emp_grounded} is put on the game's own
 * item cooldown (Create Jetpack will not fly a jetpack on cooldown). A Mekanism jetpack, or a MekaSuit's Jetpack Unit,
 * has its mode held at disabled each tick, since its wearer can switch it back, and is given its old mode afterwards.
 * Gear in the item tag {@code bsp_weapons:emp_emptied} (the Modular Powersuit's pieces) is emptied of energy and kept
 * empty each tick, which stops every part of it that runs on energy. Only the players being held are looked at.
 * What a player wears in a Curios slot is held the same way as what they wear as armour (a jetpack on the back).
 */
public final class Grounding {
    public static final TagKey<Item> GROUNDED = TagKey.create(Registries.ITEM, new ResourceLocation(BspWeapons.MODID, "emp_grounded"));
    public static final TagKey<Item> EMPTIED = TagKey.create(Registries.ITEM, new ResourceLocation(BspWeapons.MODID, "emp_emptied"));
    /** In the player's own saved data: the game time their jetpack and suit come back. */
    public static final String UNTIL = "bsp_weapons:emp_grounded_until";
    /** The longest a grounding may last, whatever the config or a saved time says: a minute. */
    public static final int MAX_TICKS = 1200;
    private static final Map<UUID, Long> HELD = new ConcurrentHashMap<>();
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private Grounding() {
    }

    public static int ticks() {
        return (int) Math.max(0, Math.min(MAX_TICKS, Math.round(WeaponsConfig.EMP_GROUND_SECONDS.get() * 20)));
    }

    public static boolean grounded(Player player) {
        Long until = HELD.get(player.getUUID());
        return until != null && until > player.level().getGameTime();
    }

    /** Takes a player's jetpack and suit away for the config's seconds from now. Called when a Disruption takes. */
    public static void ground(Player player) {
        ground(player, ticks());
    }

    /** The same for this many ticks, never more than the longest a grounding may last. */
    public static void ground(Player player, int forTicks) {
        int ticks = Math.min(MAX_TICKS, forTicks);
        if (ticks <= 0 || player.level().isClientSide) return;
        long until = player.level().getGameTime() + ticks;
        HELD.put(player.getUUID(), until);
        player.getPersistentData().putLong(UNTIL, until);
        for (EquipmentSlot slot : WORN) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.is(GROUNDED)) player.getCooldowns().addCooldown(stack.getItem(), ticks);
        }
        for (ItemStack stack : Curios.worn(player)) if (stack.is(GROUNDED)) player.getCooldowns().addCooldown(stack.getItem(), ticks);
        hold(player);
    }

    /** One tick of holding: Mekanism's jetpacks kept off, the suit kept empty, and a jetpack put on since the hit grounded for what is left. */
    static void hold(Player player) {
        Long until = HELD.get(player.getUUID());
        int left = until == null ? 0 : (int) Math.max(0, Math.min(MAX_TICKS, until - player.level().getGameTime()));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            if (left > 0 && slot.getType() == EquipmentSlot.Type.ARMOR && stack.is(GROUNDED) && !player.getCooldowns().isOnCooldown(stack.getItem())) player.getCooldowns().addCooldown(stack.getItem(), left);
            if (slot.getType() == EquipmentSlot.Type.ARMOR && until != null) Mekanism.holdOff(stack, until);
            if (stack.is(EMPTIED)) stack.getCapability(ForgeCapabilities.ENERGY).ifPresent(store -> EmpDrain.drain(store, 1));
        }
        for (ItemStack stack : Curios.worn(player)) {
            if (left > 0 && stack.is(GROUNDED) && !player.getCooldowns().isOnCooldown(stack.getItem())) player.getCooldowns().addCooldown(stack.getItem(), left);
            if (until != null) Mekanism.holdOff(stack, until);
            if (stack.is(EMPTIED)) stack.getCapability(ForgeCapabilities.ENERGY).ifPresent(store -> EmpDrain.drain(store, 1));
        }
    }

    /** The end of it: Mekanism's jetpacks get their old mode back. A cooldown ends by itself; an emptied suit stays empty until charged. */
    static void release(Player player) {
        HELD.remove(player.getUUID());
        player.getPersistentData().remove(UNTIL);
        for (EquipmentSlot slot : WORN) Mekanism.release(player.getItemBySlot(slot));
        for (ItemStack stack : Curios.worn(player)) Mekanism.release(stack);
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        Player player = event.player;
        if (!HELD.isEmpty()) tick(player);
        if ((player.level().getGameTime() + player.getId()) % 20 == 0) releaseStray(player);
    }

    /**
     * Once a second for every player: a Mekanism jetpack anywhere in their inventory, worn or carried, whose hold is over
     * gets its old mode back, so one taken off or passed on while its wearer was grounded comes back on (D497).
     */
    public static void releaseStray(Player player) {
        long now = player.level().getGameTime();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) Mekanism.releaseIfOver(inventory.getItem(i), now);
        for (ItemStack stack : Curios.worn(player)) Mekanism.releaseIfOver(stack, now);
    }

    /** What a held player's tick does; nothing for anyone else. */
    public static void tick(Player player) {
        Long until = HELD.get(player.getUUID());
        if (until == null) return;
        long now = player.level().getGameTime();
        if (until <= now || until - now > MAX_TICKS || !player.isAlive()) release(player);
        else hold(player);
    }

    /** A player who left while held is still held when they come back, for what is left of the time. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        if (!player.getPersistentData().contains(UNTIL)) return;
        long until = player.getPersistentData().getLong(UNTIL), now = player.level().getGameTime();
        if (until > now && until - now <= MAX_TICKS) HELD.put(player.getUUID(), until);
        else release(player);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HELD.remove(event.getEntity().getUUID()); // the saved time stays on the player
    }
}
