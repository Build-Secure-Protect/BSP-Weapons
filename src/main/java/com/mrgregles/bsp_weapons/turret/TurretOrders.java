package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.compat.BspCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Whom a turret's AI shoots and whom it spares (D703, D704, D763): players, mobs or both; its owner's team and allies, names, and
 * everyone else; and every kind of mob. A kind follows its group, hostile or peaceful, unless it was turned the other way, so a mob
 * a mod brings later is judged by its group.
 */
public final class TurretOrders {
    public static final int PLAYERS = 0, MOBS = 1, BOTH = 2;
    /** The most names it spares, and the most kinds turned against their group. */
    public static final int MOST_NAMES = 32, MOST_KINDS = 4096;

    private int mode = BOTH;
    private boolean team = true, allies = true, others = true, hostile = true, peaceful;
    private final Set<ResourceLocation> turned = new TreeSet<>();
    private final Map<UUID, String> names = new LinkedHashMap<>();

    public int mode() {
        return mode;
    }

    public void mode(int to) {
        if (to >= PLAYERS && to <= BOTH) mode = to;
    }

    /** Whether the owner's team, or their allies, are spared, and whether everyone else is shot. */
    public boolean sparesTeam() {
        return team;
    }

    public boolean sparesAllies() {
        return allies;
    }

    public boolean shootsOthers() {
        return others;
    }

    // each is told where to stand, never to change over: a second click before the first is answered, or a mate's, undoes nothing
    public void team(boolean shot) {
        team = !shot;
    }

    public void allies(boolean shot) {
        allies = !shot;
    }

    public void others(boolean shot) {
        others = shot;
    }

    public Map<UUID, String> names() {
        return Collections.unmodifiableMap(names);
    }

    public boolean name(UUID who, String name) {
        if (names.size() >= MOST_NAMES && !names.containsKey(who)) return false;
        names.put(who, name);
        return true;
    }

    public void drop(UUID who) {
        names.remove(who);
    }

    // ---- kinds of mob

    /** Whether this is a kind of creature a turret can be told about: anything that lives, but players and armour stands. */
    public static boolean isKind(EntityType<?> type) {
        return type != EntityType.PLAYER && type != EntityType.ARMOR_STAND && DefaultAttributes.hasSupplier(type);
    }

    public static boolean isHostile(EntityType<?> type) {
        return !type.getCategory().isFriendly();
    }

    /** Whether this kind stands in the tray of those shot, whatever the mode. */
    public boolean shootsKind(EntityType<?> type) {
        return (isHostile(type) ? hostile : peaceful) != turned.contains(ForgeRegistries.ENTITY_TYPES.getKey(type));
    }

    public void kind(ResourceLocation id, boolean shot) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.containsKey(id) ? ForgeRegistries.ENTITY_TYPES.getValue(id) : null;
        if (type == null || !isKind(type) || shootsKind(type) == shot) return;
        if (!turned.remove(id) && turned.size() < MOST_KINDS) turned.add(id);
    }

    public void spareAllMobs() {
        hostile = peaceful = false;
        turned.clear();
    }

    /** Every hostile kind is shot; the peaceful ones stay as they were. */
    public void shootAllHostile() {
        hostile = true;
        turned.removeIf(id -> {
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
            return type == null || isHostile(type);
        });
    }

    // ---- the question

    /** Whether it shoots this creature, for a turret whose base and AI block belong to these two. On the server. */
    public boolean shoots(MinecraftServer server, LivingEntity who, @Nullable UUID base, @Nullable UUID ai) {
        if (who instanceof Player p) return mode != MOBS && !p.isCreative() && !p.isSpectator() && !spares(server, p.getUUID(), base, ai);
        if (mode == PLAYERS || !isKind(who.getType()) || !shootsKind(who.getType())) return false;
        // a pet is as safe as whoever it belongs to
        return !(who instanceof OwnableEntity pet) || pet.getOwnerUUID() == null || !spares(server, pet.getOwnerUUID(), base, ai);
    }

    /** Whether this player is spared: always the owners, then by name, by team, as an ally, or as anyone else. */
    public boolean spares(MinecraftServer server, UUID who, @Nullable UUID base, @Nullable UUID ai) {
        if (who.equals(base) || who.equals(ai) || names.containsKey(who)) return true;
        UUID owner = ai != null ? ai : base;
        if (owner != null && BspCore.sameTeam(server, owner, who)) return team;
        if (owner != null && BspCore.allied(server, owner, who)) return allies;
        return !others;
    }

    // ---- saving

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putByte("Mode", (byte) mode);
        t.putBoolean("Team", team);
        t.putBoolean("Allies", allies);
        t.putBoolean("Others", others);
        t.putBoolean("Hostile", hostile);
        t.putBoolean("Peaceful", peaceful);
        ListTag kinds = new ListTag(), named = new ListTag();
        for (ResourceLocation id : turned) kinds.add(StringTag.valueOf(id.toString()));
        names.forEach((id, name) -> {
            CompoundTag n = new CompoundTag();
            n.putUUID("Id", id);
            n.putString("Name", name);
            named.add(n);
        });
        t.put("Turned", kinds);
        t.put("Names", named);
        return t;
    }

    /** The orders saved in {@code t}; one that holds none is a fresh set. A kind no mod brings any more is kept, for the mod may come back. */
    public static TurretOrders load(CompoundTag t) {
        TurretOrders o = new TurretOrders();
        if (!t.contains("Mode")) return o;
        o.mode(t.getByte("Mode"));
        o.team = t.getBoolean("Team");
        o.allies = t.getBoolean("Allies");
        o.others = t.getBoolean("Others");
        o.hostile = t.getBoolean("Hostile");
        o.peaceful = t.getBoolean("Peaceful");
        for (Tag k : t.getList("Turned", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(k.getAsString());
            if (id != null && o.turned.size() < MOST_KINDS) o.turned.add(id);
        }
        for (Tag n : t.getList("Names", Tag.TAG_COMPOUND)) if (n instanceof CompoundTag c && c.hasUUID("Id")) o.name(c.getUUID("Id"), c.getString("Name"));
        return o;
    }
}
