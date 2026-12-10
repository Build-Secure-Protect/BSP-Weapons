package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.BackCarryPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A shoulder weapon, and one of a class that is slung (D395), hangs across its carrier's back while it is in their hotbar and in neither hand (D345). A client is
 * told only what is in other players' hands, so the server tells everyone who can see a player which weapon is on their
 * back: the first such weapon in the hotbar, as a copy that carries its build and the rounds in it, which its magazine's windows show as
 * they do in the hand, and nothing else (no heat, wear or enchantments, and each chip's points told only as some or
 * none). It looks every other tick and speaks only when the answer changes, and tells a player who starts to see
 * another what that one carries. The client's side keeps what it was told, by entity.
 */
public final class BackCarry {
    private static final Map<ServerPlayer, ItemStack> SENT = new WeakHashMap<>();
    private static final Map<Integer, ItemStack> SEEN = new ConcurrentHashMap<>();
    private static final int EVERY = 2;

    private BackCarry() {
    }

    /** The weapon on a player's back as others are told it, or the empty stack. */
    public static ItemStack of(Player player) {
        Inventory inv = player.getInventory();
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack.isEmpty() || stack == player.getMainHandItem() || stack == player.getOffhandItem()) continue;
            if (stack.getItem() instanceof WeaponItem item && backClass(item) && WeaponItem.onBack(stack)) return shown(stack);
        }
        return ItemStack.EMPTY;
    }

    /** The cheap look first: the item's own class, with no reading of its tag. */
    private static boolean backClass(WeaponItem item) {
        com.mrgregles.bsp_weapons.parts.Pattern p = com.mrgregles.bsp_weapons.data.WeaponData.pattern(item.pattern());
        return p != null && p.onBack();
    }

    /** Whether two answers are the same weapon of the same build with as many rounds in it. */
    public static boolean same(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return a.isEmpty() && b.isEmpty();
        // by the build alone: a stack that has crossed the network has gained a wear count of nought, which is no difference
        return a.getItem() == b.getItem() && java.util.Objects.equals(build(a), build(b)) && rounds(a) == rounds(b);
    }

    private static int rounds(ItemStack stack) {
        return stack.getTag() == null ? 0 : Math.max(0, Math.min(Short.MAX_VALUE, stack.getTag().getInt(Firing.CHARGE)));
    }

    @javax.annotation.Nullable
    private static net.minecraft.nbt.CompoundTag build(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains(WeaponSpec.TAG) ? stack.getTag().getCompound(WeaponSpec.TAG) : null;
    }

    /** A weapon as it is told to others: the item, its build and the rounds in it. */
    public static ItemStack shown(ItemStack weapon) {
        ItemStack copy = new ItemStack(weapon.getItem());
        if (weapon.getTag() != null && weapon.getTag().contains(WeaponSpec.TAG)) {
            // read and written again, so nothing a tag holds beyond a build goes out; a chip's points are told as some or none
            WeaponSpec spec = WeaponSpec.fromTag(weapon.getTag().getCompound(WeaponSpec.TAG));
            java.util.List<com.mrgregles.bsp_weapons.parts.FittedChip> chips = spec.augments().stream().map(c -> new com.mrgregles.bsp_weapons.parts.FittedChip(c.augment(), c.rarity(), Math.min(1, c.durability()))).toList();
            copy.getOrCreateTag().put(WeaponSpec.TAG, new WeaponSpec(spec.pattern(), spec.coreTier(), spec.parts(), spec.roll(), chips).toTag());
            if (rounds(weapon) > 0) copy.getTag().putInt(Firing.CHARGE, rounds(weapon));
        }
        return copy;
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % EVERY != 0) return;
        ItemStack now = of(player), before = SENT.getOrDefault(player, ItemStack.EMPTY);
        if (same(now, before)) return;
        SENT.put(player, now);
        WeaponsNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new BackCarryPacket(player.getId(), now));
    }

    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer seen) || !(event.getEntity() instanceof ServerPlayer watcher)) return;
        // "nothing" is told too: the watcher may still hold what this player carried when they last saw them
        WeaponsNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher), new BackCarryPacket(seen.getId(), SENT.getOrDefault(seen, ItemStack.EMPTY)));
    }

    /** A respawned player is a new player to the server and the same one to every client: the answer is told afresh, "nothing" too. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack now = of(player);
        SENT.put(player, now);
        WeaponsNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new BackCarryPacket(player.getId(), now));
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SENT.remove(player);
    }

    /** The client: what a player was last said to carry on their back. */
    public static void seen(int entity, ItemStack stack) {
        if (stack.isEmpty() || !WeaponItem.onBack(stack)) SEEN.remove(entity);
        else {
            if (SEEN.size() >= 1024 && !SEEN.containsKey(entity)) SEEN.clear(); // a long session's leftovers; whoever is in view is told again when their answer changes
            SEEN.put(entity, stack);
        }
    }

    public static ItemStack seenOn(int entity) {
        return SEEN.getOrDefault(entity, ItemStack.EMPTY);
    }

    public static void forget() {
        SEEN.clear();
    }
}
