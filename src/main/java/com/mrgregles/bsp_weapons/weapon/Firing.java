package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * The server's side of a shot (D28, D45, D65): the weapon's charge, heat, lock and reload live in its tag and are read
 * and written only here. A shot needs the weapon valid, not locked, not reloading, off cooldown and with charge; it
 * spawns the lance, is heard, adds heat, spends charge and wear, and locks the weapon with extra wear when the heat reaches the
 * capacity. An empty weapon starts its reload (the sheet's Recharge in ticks) and is full when it ends.
 */
public final class Firing {
    public static final String CHARGE = "Charge", HEAT = "Heat", HEAT_AT = "HeatAt", LAST_SHOT = "LastShot", LOCKED_UNTIL = "LockedUntil", RELOAD_UNTIL = "ReloadUntil", RELOAD_FOR = "ReloadFor",
            SHOT_CARRY = "ShotCarry", MUZZLE = "Muzzle", WEAR_CARRY = "WearCarry";
    /** How far apart two stacked muzzles are where the lance starts, in blocks (D196). */
    public static final double MUZZLE_GAP = 0.09;

    private Firing() {
    }

    public enum Refusal { NONE, INVALID, LOCKED, RELOADING, COOLDOWN, EMPTY, BROKEN, DISRUPTED }

    /** Shots left: for an energy cell, whole shots' worth of stored FE; for a magazine, the rounds in it. */
    public static int shots(ItemStack stack) {
        return WeaponEnergy.holdsEnergy(stack) ? WeaponEnergy.stored(stack) / Math.max(1, WeaponEnergy.perShot(stack)) : charge(stack);
    }

    /** Heat as of now: what was recorded, cooled by the time since. */
    public static double heat(ItemStack stack, long now) {
        CompoundTag t = stack.getTag();
        if (t == null || !t.contains(HEAT)) return 0;
        double heat = t.getDouble(HEAT);
        long since = Math.max(0, now - t.getLong(HEAT_AT));
        Sheet sheet = sheetOf(stack);
        double cap = sheet == null ? 50 : Math.max(1, sheet.get(Stat.HEAT_CAP));
        if (Double.isNaN(heat) || heat < 0 || heat > cap * 4) heat = cap; // a figure no weapon writes: taken as full, never as none
        return cooled(heat, since, cap, coolSeconds(stack));
    }

    /** What is left of {@code heat} after {@code ticks} of cooling, for a weapon that cools from {@code cap} to nothing in {@code coolSeconds}. */
    public static double cooled(double heat, long ticks, double cap, double coolSeconds) {
        double perTick = Math.max(1, cap) / (Math.max(0.1, coolSeconds) * 20);
        return Math.max(0, heat - Math.max(0, ticks) * perTick);
    }

    @Nullable
    private static com.mrgregles.bsp_weapons.parts.Pattern.Overheat overheatOf(ItemStack stack) {
        WeaponSpec spec = WeaponItem.specOf(stack);
        com.mrgregles.bsp_weapons.parts.Pattern pattern = spec == null ? null : com.mrgregles.bsp_weapons.data.WeaponData.pattern(spec.pattern());
        return pattern == null ? null : pattern.overheat();
    }

    /** Seconds the weapon takes to cool from its heat capacity to nothing: its class's own (D406), or the config's. */
    public static double coolSeconds(ItemStack stack) {
        com.mrgregles.bsp_weapons.parts.Pattern.Overheat own = overheatOf(stack);
        return own != null ? own.coolSeconds() : WeaponsConfig.HEAT_COOL_SECONDS.get();
    }

    /**
     * The longest an overheat can lock the weapon: the config's ticks, or for a class with an overheat of its own (D406)
     * its own ticks and never fewer than {@link #overheatLock} can ask at the most heat such a weapon holds.
     */
    public static int overheatLockTicks(ItemStack stack) {
        com.mrgregles.bsp_weapons.parts.Pattern.Overheat own = overheatOf(stack);
        if (own == null) return WeaponsConfig.OVERHEAT_LOCK_TICKS.get();
        WeaponSpec spec = com.mrgregles.bsp_weapons.item.WeaponItem.specOf(stack);
        Sheet sheet = spec == null ? null : sheetOf(stack);
        if (sheet == null) return own.lockTicks();
        return Math.max(own.lockTicks(), roomTicks(2 * shotHeat(spec), sheet.get(Stat.HEAT_CAP), own.coolSeconds()));
    }

    /**
     * The ticks this overheat locks the weapon (D445), given the heat it reached with the shot that overheated it. A class
     * with an overheat of its own keeps what went over its capacity, and stays locked until it has cooled far enough that
     * one more shot's heat stays under the capacity: twenty seconds for an Arc Disruptor that just reached it, longer for
     * one driven further over. So no rhythm of firing gets more shots out of it than its cooling allows.
     */
    public static int overheatLock(ItemStack stack, double heat, double shotHeat, double cap) {
        com.mrgregles.bsp_weapons.parts.Pattern.Overheat own = overheatOf(stack);
        if (own == null) return WeaponsConfig.OVERHEAT_LOCK_TICKS.get();
        return Math.max(own.lockTicks(), roomTicks(heat - (cap - shotHeat), cap, own.coolSeconds()));
    }

    /** The ticks a weapon takes to shed this much heat, and a tick, so that it ends just under where it must be; never more than the longest lock. */
    public static int roomTicks(double toShed, double cap, double coolSeconds) {
        double perTick = Math.max(1, cap) / (Math.max(0.1, coolSeconds) * 20);
        double ticks = Math.ceil(Math.max(0, Math.min(toShed, 2 * Math.max(1, cap))) / perTick - 1e-9) + 1;
        return (int) Math.min(com.mrgregles.bsp_weapons.parts.Pattern.Overheat.MAX_LOCK_TICKS, ticks);
    }

    /** Durability an overheat costs the weapon: its class's own (D406), or the config's. */
    public static int overheatWear(ItemStack stack) {
        com.mrgregles.bsp_weapons.parts.Pattern.Overheat own = overheatOf(stack);
        return own != null ? own.wear() : WeaponsConfig.OVERHEAT_DURABILITY.get();
    }

    public static int charge(ItemStack stack) {
        CompoundTag t = stack.getTag();
        Sheet sheet = sheetOf(stack);
        int cap = sheet == null ? 0 : (int) Math.round(sheet.get(Stat.CAPACITY));
        return t == null || !t.contains(CHARGE) ? 0 : Math.max(0, Math.min(cap, t.getInt(CHARGE)));
    }

    /**
     * The stamps on a weapon are game-time ticks, and a weapon carried to another server (BSP-InventorySync copies the
     * tag) meets a clock that may be far ahead or behind. A stamp in the future is pulled back to now, so a lock, a
     * reload or a cooldown lasts at most its own window from the moment the weapon arrives, never hours.
     */
    static void normalise(ItemStack stack, CompoundTag t, long now) {
        for (String key : new String[]{LAST_SHOT, HEAT_AT}) if (t.contains(key) && t.getLong(key) > now) t.putLong(key, now);
        int lock = overheatLockTicks(stack);
        if (t.contains(LOCKED_UNTIL) && t.getLong(LOCKED_UNTIL) > now + lock) t.putLong(LOCKED_UNTIL, now + lock);
        if (t.contains(RELOAD_UNTIL) && t.getLong(RELOAD_UNTIL) > now + 20 * 60) t.putLong(RELOAD_UNTIL, now + 20 * 60);
        if (t.contains(RELOAD_FOR) && (t.getLong(RELOAD_FOR) > 20 * 60 || t.getLong(RELOAD_FOR) < 0)) t.putLong(RELOAD_FOR, 20 * 60);
    }

    /**
     * Seconds since the reload under way began, {@code now} in game ticks (a client's to the frame): read from the weapon itself,
     * its end and its length, so whoever sees it, whenever they came to, sees the same dip (D608 R4). NaN while it is not
     * reloading or does not say how long its reload is. A look only: nothing here decides when the reload ends.
     */
    public static double reloadSeconds(ItemStack stack, double now) {
        CompoundTag t = stack.getTag();
        if (t == null || !(t.getLong(RELOAD_UNTIL) > now)) return Double.NaN;
        long length = t.getLong(RELOAD_FOR);
        if (length <= 0) return Double.NaN;
        return Math.max(0, now - (t.getLong(RELOAD_UNTIL) - Math.min(length, 20 * 60))) / 20.0;
    }

    /** How long the reload under way lasts, in seconds, as the weapon says; 0 for none. */
    public static double reloadLength(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t == null ? 0 : Math.max(0, Math.min(20 * 60, t.getLong(RELOAD_FOR))) / 20.0;
    }

    /** Brings a weapon's stamps from a clock far ahead back within their own windows at {@code now}, as a shot does: a lock lasts at most its own length from now, a reload a minute. */
    public static void settleClock(ItemStack stack, long now) {
        if (stack.getItem() instanceof com.mrgregles.bsp_weapons.item.WeaponItem && stack.getTag() != null) normalise(stack, stack.getTag(), now);
    }

    public static boolean locked(ItemStack stack, long now) {
        CompoundTag t = stack.getTag();
        return t != null && t.getLong(LOCKED_UNTIL) > now;
    }

    public static boolean reloading(ItemStack stack, long now) {
        CompoundTag t = stack.getTag();
        return t != null && t.getLong(RELOAD_UNTIL) > now;
    }

    /** Settles a reload that has ended: a player's magazine takes up to Capacity rounds from their inventory (D70); anyone else's is simply full. */
    public static void settle(ItemStack stack, long now, @Nullable LivingEntity holder) {
        CompoundTag t = stack.getTag();
        if (t == null || !t.contains(RELOAD_UNTIL)) return;
        if (t.getLong(RELOAD_UNTIL) <= now && t.getLong(RELOAD_UNTIL) > 0) {
            Sheet sheet = sheetOf(stack);
            int capacity = sheet == null ? 0 : (int) Math.round(sheet.get(Stat.CAPACITY));
            t.putInt(CHARGE, holder instanceof net.minecraft.world.entity.player.Player player ? takeRounds(player, capacity, stack) : capacity);
            t.remove(RELOAD_UNTIL);
            t.remove(RELOAD_FOR);
        }
    }

    public static void settle(ItemStack stack, long now) {
        settle(stack, now, null);
    }

    /** The item a weapon loads when it loads rounds: its class's own (D219), or the Energy Round for a class that names none or one unknown. */
    public static net.minecraft.world.item.Item roundOf(ItemStack weapon) {
        WeaponSpec spec = WeaponItem.specOf(weapon);
        com.mrgregles.bsp_weapons.parts.Pattern pattern = spec == null ? null : com.mrgregles.bsp_weapons.data.WeaponData.pattern(spec.pattern());
        net.minecraft.world.item.Item named = pattern == null || pattern.round() == null ? null : net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(pattern.round());
        return named == null || named == net.minecraft.world.item.Items.AIR ? com.mrgregles.bsp_weapons.registry.ModItems.ENERGY_ROUND.get() : named;
    }

    /** Energy Rounds in a player's inventory. */
    public static int roundsCarried(net.minecraft.world.entity.player.Player player) {
        int n = 0;
        for (ItemStack s : player.getInventory().items) if (s.is(com.mrgregles.bsp_weapons.registry.ModItems.ENERGY_ROUND.get())) n += s.getCount();
        return n;
    }

    /** Whether the weapon loads the stack: its own round, and a raid kit's only into a kit's own weapon (D694). Reads the two stacks alone, so client and server agree. */
    private static boolean loads(ItemStack weapon, net.minecraft.world.item.Item round, ItemStack stack) {
        return stack.is(round) && (!com.mrgregles.bsp_weapons.compat.BspCore.isKit(stack) || com.mrgregles.bsp_weapons.compat.BspCore.isKit(weapon));
    }

    /** The rounds this weapon loads that the player carries. */
    public static int roundsCarried(net.minecraft.world.entity.player.Player player, ItemStack weapon) {
        net.minecraft.world.item.Item round = roundOf(weapon);
        int n = 0;
        for (ItemStack s : player.getInventory().items) if (loads(weapon, round, s)) n += s.getCount();
        return n;
    }

    /** Removes up to {@code wanted} of the rounds the weapon loads from the inventory and returns how many were taken: a raid kit's first, as they go with the raid, then the player's own. */
    private static int takeRounds(net.minecraft.world.entity.player.Player player, int wanted, ItemStack weapon) {
        net.minecraft.world.item.Item round = roundOf(weapon);
        int taken = 0;
        for (boolean kits : new boolean[] {true, false}) for (ItemStack s : player.getInventory().items) {
            if (taken >= wanted) return taken;
            if (!loads(weapon, round, s) || com.mrgregles.bsp_weapons.compat.BspCore.isKit(s) != kits) continue;
            int n = Math.min(wanted - taken, s.getCount());
            s.shrink(n);
            taken += n;
        }
        return taken;
    }

    public static int cooldownTicks(Sheet sheet) {
        double rate = Math.max(0.1, sheet.get(Stat.FIRE_RATE));
        return Math.max(1, (int) Math.round(20.0 / rate));
    }

    /** The ticks between shots as the sheet has them, a fraction and all: eight a second is two and a half. */
    static double interval(Sheet sheet) {
        return Math.max(1, 20.0 / Math.max(0.1, sheet.get(Stat.FIRE_RATE)));
    }

    /**
     * The whole ticks the weapon waits after its last shot. A rate that does not divide the second evenly is kept on average:
     * what one wait rounds up is carried and taken off the next, so two and a half ticks become three, two, three, two.
     */
    public static int waitTicks(ItemStack stack, Sheet sheet) {
        CompoundTag t = stack.getTag();
        double carry = t == null ? 0 : Math.max(0, Math.min(1, t.getDouble(SHOT_CARRY)));
        return Math.max(1, (int) Math.ceil(interval(sheet) - carry - 1e-9));
    }

    /** The heat one shot adds: the weapon class's own (D195), or the config's for a class that names none. */
    public static double shotHeat(WeaponSpec spec) {
        com.mrgregles.bsp_weapons.parts.Pattern pattern = com.mrgregles.bsp_weapons.data.WeaponData.pattern(spec.pattern());
        return pattern != null && pattern.shotHeat() > 0 ? pattern.shotHeat() : WeaponsConfig.SHOT_HEAT.get();
    }

    /** The ticks the use button is held before the weapon will fire (D206): the sheet's Charge time, 0 for a weapon that fires at once. */
    public static int chargeTicks(@Nullable Sheet sheet) {
        double seconds = sheet == null ? 0 : sheet.get(Stat.CHARGE_TIME);
        return seconds > 0 ? Math.max(1, (int) Math.ceil(seconds * 20 - 1e-9)) : 0;
    }

    public static int chargeTicks(ItemStack stack) {
        return chargeTicks(sheetOf(stack));
    }

    /**
     * Whether a charge may begin: the weapon is whole, not locked, not reloading and has a shot in it. Reads the weapon
     * and changes nothing, so the client and the server answer alike; the wait between shots is the hotbar's cooldown.
     */
    public static boolean ready(ItemStack stack, long now) {
        if (sheetOf(stack) == null) return false;
        if (stack.getMaxDamage() > 0 && stack.getDamageValue() >= stack.getMaxDamage() - 1) return false;
        return !locked(stack, now) && !reloading(stack, now) && shots(stack) > 0;
    }

    /** The Spread a shot is fired with, in degrees: the sheet's down the scope, and the class's hip-fire share wider without (D209). */
    public static double spread(Sheet sheet, @Nullable com.mrgregles.bsp_weapons.parts.Pattern pattern, boolean scoped) {
        return sheet.get(Stat.SPREAD) * (scoped || pattern == null ? 1 : pattern.hipSpread());
    }

    /** The durability one shot costs: the weapon class's own (D212), or the config's for a class that names none. */
    public static double shotWear(WeaponSpec spec) {
        com.mrgregles.bsp_weapons.parts.Pattern pattern = com.mrgregles.bsp_weapons.data.WeaponData.pattern(spec.pattern());
        return pattern != null && pattern.shotWear() > 0 ? pattern.shotWear() : WeaponsConfig.WEAR_PER_SHOT.get();
    }

    /**
     * The whole points of durability this shot costs. A class's wear may be a fraction of a point: what is not yet a whole
     * point is carried in the tag and added to the next shot's, so a third of a point is one point on every third shot.
     */
    public static int wearPoints(CompoundTag t, double perShot) {
        double carry = t.getDouble(WEAR_CARRY);
        if (Double.isNaN(carry) || carry < 0) carry = 0;
        double due = Math.min(1, carry) + (Double.isNaN(perShot) ? 0 : Math.max(0, Math.min(100, perShot)));
        int whole = (int) Math.floor(due + 1e-9);
        double left = due - whole;
        if (left < 1e-9) t.remove(WEAR_CARRY);
        else t.putDouble(WEAR_CARRY, left);
        return whole;
    }

    @Nullable
    public static Sheet sheetOf(ItemStack stack) {
        WeaponSpec spec = WeaponItem.specOf(stack);
        return spec == null || !Validation.isValid(spec) ? null : SheetCalculator.compute(spec);
    }

    public static Refusal check(ItemStack stack, long now) {
        return check(stack, now, null);
    }

    /** Why the weapon will not fire now, or NONE. Also starts the reload of an empty magazine when its holder has rounds. */
    public static Refusal check(ItemStack stack, long now, @Nullable LivingEntity holder) {
        if (stack.getTag() != null) normalise(stack, stack.getTag(), now);
        settle(stack, now, holder);
        Sheet sheet = sheetOf(stack);
        if (sheet == null) return Refusal.INVALID;
        if (stack.getTag() != null && stack.getTag().getBoolean("Unbreakable")) return Refusal.INVALID; // a forged tag: no weapon of ours is unbreakable
        if (stack.getMaxDamage() > 0 && stack.getDamageValue() >= stack.getMaxDamage() - 1) return Refusal.BROKEN;
        if (Disruption.locks(holder, stack)) return Refusal.DISRUPTED; // an energy weapon in Disrupted hands (D379)
        if (locked(stack, now)) return Refusal.LOCKED;
        if (reloading(stack, now)) return Refusal.RELOADING;
        CompoundTag t = stack.getOrCreateTag();
        if (t.contains(LAST_SHOT) && now - t.getLong(LAST_SHOT) < waitTicks(stack, sheet)) return Refusal.COOLDOWN;
        if (WeaponEnergy.holdsEnergy(stack)) {
            if (WeaponEnergy.stored(stack) < WeaponEnergy.perShot(stack)) return Refusal.EMPTY; // charge it: an energy cell never refills on its own
            return Refusal.NONE;
        }
        if (charge(stack) <= 0) {
            boolean hasRounds = !(holder instanceof net.minecraft.world.entity.player.Player player) || roundsCarried(player, stack) > 0;
            if (hasRounds) {
                long reload = Math.max(1, Math.round(sheet.get(Stat.RECHARGE)));
                t.putLong(RELOAD_UNTIL, now + reload);
                t.putLong(RELOAD_FOR, reload); // its length, for the dip as anyone sees it
                com.mrgregles.bsp_weapons.network.MotionPacket.send(holder, stack, com.mrgregles.bsp_weapons.network.MotionPacket.RELOAD, reload); // the reload move lasts the reload (D608)
            }
            return Refusal.EMPTY;
        }
        return Refusal.NONE;
    }

    /** Fires if it can: spawns the lance along the shooter's look, books the shot on the weapon. Returns the refusal, NONE on a shot. */
    /** The blocks the weapon's chips throw a target back (D74): each chip's push, scaled by its own roll (D81) and the config. */
    public static double pushOf(WeaponSpec spec) {
        double push = 0;
        for (com.mrgregles.bsp_weapons.parts.FittedChip c : spec.augments()) {
            com.mrgregles.bsp_weapons.parts.Augment a = com.mrgregles.bsp_weapons.data.WeaponData.augment(c.augment());
            if (a != null) push += a.push() * WeaponsConfig.rarityPartMultiplier(c.rarity());
        }
        return push * WeaponsConfig.PUSH_SCALE.get();
    }

    /**
     * The share of a shot's Damage a weakened shooter keeps: each level of Weakness takes the config's share away, as it
     * takes from a blow struck by hand. BSP-Core's Ward lays Weakness I to III on intruders near a warded totem, so a
     * weapon fired inside one hits softer; a potion's Weakness does the same.
     */
    public static double weaknessShare(LivingEntity shooter) {
        net.minecraft.world.effect.MobEffectInstance weakness = shooter.getEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
        if (weakness == null) return 1;
        return Math.max(0, Math.min(1, 1 - WeaponsConfig.WEAKNESS_SHOT_DAMAGE.get() * (weakness.getAmplifier() + 1))); // never more than the whole, whatever level another mod invents
    }

    /**
     * How many times its Damage a shot does for what its shooter carries: BSP-Core's Damage power, on a totem or a running
     * Wave Emitter in the offhand, strengthens every weapon by the same share a level (D695), a weapon at its class's most
     * Damage too (D696). Read as the shot is fired; a grenade has none of it (D697).
     */
    public static double damagePower(LivingEntity shooter) {
        double share = WeaponsConfig.DAMAGE_POWER_SHARE.get();
        return share > 0 && shooter instanceof net.minecraft.world.entity.player.Player player ? 1 + share * com.mrgregles.bsp_weapons.compat.BspCore.damageBonus(player) : 1;
    }

    /**
     * The share of a full shot that a charge held for {@code held} ticks fires (D322, D335): 1 at the whole Charge time
     * or with no Charge time at all; for a class with an early shot, the share held once that least share is reached;
     * 0 for a charge let go too soon, which fires nothing.
     */
    public static double chargedShare(int held, int needed, double earlyShot) {
        if (needed <= 0 || held >= needed) return 1;
        if (Double.isNaN(earlyShot) || earlyShot <= 0 || held <= 0) return 0;
        double share = held / (double) needed;
        return share + 1e-9 >= Math.min(1, earlyShot) ? share : 0;
    }

    /** The ticks a hit of this weapon Disrupts for by its parts alone (D385): the most any of them names; none for most weapons. */
    public static int cellDisruptTicks(WeaponSpec spec) {
        double seconds = 0;
        for (com.mrgregles.bsp_weapons.parts.PartSpec part : spec.parts()) {
            com.mrgregles.bsp_weapons.parts.PartType type = com.mrgregles.bsp_weapons.data.WeaponData.partType(part.type());
            if (type != null) seconds = Math.max(seconds, type.disrupt());
        }
        return (int) Math.round(seconds * 20);
    }

    /** How many living things this weapon's slug goes through: its class's count and what its parts add (D349), never above the cap. */
    public static int throughOf(WeaponSpec spec, @Nullable com.mrgregles.bsp_weapons.parts.Pattern pattern) {
        if (pattern == null || pattern.kind() != com.mrgregles.bsp_weapons.parts.WeaponKind.PROJECTILE) return 0;
        int through = pattern.through();
        for (com.mrgregles.bsp_weapons.parts.PartSpec part : spec.parts()) {
            com.mrgregles.bsp_weapons.parts.PartType type = com.mrgregles.bsp_weapons.data.WeaponData.partType(part.type());
            if (type != null) through += type.through();
        }
        return Math.max(0, Math.min(com.mrgregles.bsp_weapons.parts.Pattern.MAX_THROUGH, through));
    }

    /** The blocks a hit of this weapon throws its target back: its chips' push and its class's shove (D329), by the config's scale. */
    public static double pushOf(WeaponSpec spec, @Nullable com.mrgregles.bsp_weapons.parts.Pattern pattern) {
        return pushOf(spec) + (pattern == null ? 0 : pattern.shove() * WeaponsConfig.PUSH_SCALE.get());
    }

    /**
     * The push a fully charged shot gives its own shooter (D329): back along the level of their aim, about the class's
     * kick in blocks; none for a weaker shot, for a class with no kick, or for an aim straight up or down.
     */
    public static boolean kick(LivingEntity shooter, @Nullable com.mrgregles.bsp_weapons.parts.Pattern pattern, double share) {
        if (pattern == null || pattern.kick() <= 0 || share < 1) return false;
        Vec3 look = shooter.getLookAngle();
        double flat = Math.sqrt(look.x * look.x + look.z * look.z);
        if (flat < 1e-6) return false;
        double speed = 0.4 * pattern.kick() * WeaponsConfig.PUSH_SCALE.get(); // 0.4 of speed is about a block along the ground, as for a hit's knockback
        shooter.push(-look.x / flat * speed, 0, -look.z / flat * speed);
        shooter.hurtMarked = true; // the shooter's own client is told
        return true;
    }

    /** Stops a holder sprinting with a weapon whose class forbids it in hand (D342); true when it did. */
    public static boolean holdBack(LivingEntity holder, @Nullable com.mrgregles.bsp_weapons.parts.Pattern pattern) {
        if (pattern == null || !pattern.noSprint() || !holder.isSprinting()) return false;
        // on foot only (D364): the game's one flag also drives swimming and a flying player's speed, which are left alone; wading is on foot
        if (holder.isSwimming() || holder.isUnderWater() || holder.isFallFlying() || holder instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().flying) return false;
        holder.setSprinting(false);
        return true;
    }

    public static Refusal tryFire(ServerLevel level, LivingEntity shooter, ItemStack stack) {
        return tryFire(level, shooter, stack, 1);
    }

    /** Fires a shot of {@code share} of the weapon's full one: its Damage, Range, block damage and push in step (D335). The shot costs the same whatever its share. */
    public static Refusal tryFire(ServerLevel level, LivingEntity shooter, ItemStack stack, double share) {
        if (Double.isNaN(share) || share <= 0 || !shooter.isAlive()) return Refusal.INVALID; // nobody fires after their death
        share = Math.min(1, share);
        long now = level.getGameTime();
        Refusal why = check(stack, now, shooter);
        if (why != Refusal.NONE) return why;
        Sheet sheet = sheetOf(stack);
        CompoundTag t = stack.getOrCreateTag();
        WeaponSpec spec = WeaponItem.specOf(stack);
        int colour = CoreItem.TIER_COLOURS[Math.max(1, Math.min(CoreItem.TIER_COLOURS.length, spec.coreTier())) - 1];
        com.mrgregles.bsp_weapons.parts.Pattern fired = com.mrgregles.bsp_weapons.data.WeaponData.pattern(spec.pattern());
        boolean rocket = fired != null && fired.blast() != null; // a class whose round bursts as a blast fires a Blast Rocket (D520)
        boolean slug = fired != null && fired.kind() == com.mrgregles.bsp_weapons.parts.WeaponKind.PROJECTILE; // a projectile weapon fires a slug, any other the lance
        double damage = sheet.get(Stat.DAMAGE) * damagePower(shooter) * weaknessShare(shooter) * share, range = sheet.get(Stat.RANGE) * share;
        com.mrgregles.bsp_weapons.parts.Pattern.Pulse pulse = fired == null ? null : fired.pulse(); // a class whose shot is a ball that bursts (D377)
        LaserBoltEntity bolt = rocket ? new RocketEntity(level, shooter, damage, range, colour, sheet.get(Stat.BLAST_RADIUS))
                : pulse != null ? new PulseEntity(level, shooter, damage, range, colour, sheet.get(Stat.BURST), (int) Math.round(sheet.get(Stat.DISRUPTION) * 20)).drain(sheet.get(Stat.DRAIN) / 100.0)
                : slug ? new SlugEntity(level, shooter, damage, sheet.get(Stat.PIERCING), range, colour)
                : new LaserBoltEntity(level, shooter, damage, sheet.get(Stat.PIERCING), range, colour);
        Vec3 look = shooter.getLookAngle();
        double spread = Math.toRadians(spread(sheet, com.mrgregles.bsp_weapons.data.WeaponData.pattern(spec.pattern()), Scoping.scoped(shooter, stack)));
        if (spread > 0) {
            look = look.add((level.random.nextDouble() - 0.5) * spread, (level.random.nextDouble() - 0.5) * spread, (level.random.nextDouble() - 0.5) * spread).normalize();
        }
        if (bolt instanceof RocketEntity r) { // its look: the Cell's metal, the Warhead's, its warhead (D545)
            com.mrgregles.bsp_weapons.parts.PartSpec cell = spec.part(com.mrgregles.bsp_weapons.parts.PartKind.CELL), head = spec.part(com.mrgregles.bsp_weapons.parts.PartKind.WARHEAD);
            com.mrgregles.bsp_weapons.parts.WeaponMaterial cm = cell == null ? null : com.mrgregles.bsp_weapons.data.WeaponData.material(cell.material()), hm = head == null ? null : com.mrgregles.bsp_weapons.data.WeaponData.material(head.material());
            r.look(cm == null ? 0x8C949F : cm.colour(), hm == null ? 0x8C949F : hm.colour(), WeaponItem.warheadShape(stack));
        }
        bolt.push(pushOf(spec, fired) * share);
        if (slug) bolt.blockDamage(sheet.get(Stat.BLOCK_DAMAGE) * share); // every projectile weapon damages blocks (D13); an energy weapon's lance does not
        if (slug) bolt.through(throughOf(spec, fired), fired.passLoss()); // a class's slug may go on through what it hits (D323)
        if (slug) bolt.dealtAs(fired.damageType());
        if (pulse == null && WeaponEnergy.holdsEnergy(stack)) bolt.disrupt(cellDisruptTicks(spec)); // an EMP Cell on a weapon with no Disruption of its own (D385)
        bolt.fly(look.scale((pulse != null || rocket) && sheet.get(Stat.SHOT_SPEED) > 0 ? sheet.get(Stat.SHOT_SPEED) : slug ? WeaponsConfig.SLUG_SPEED.get() : WeaponsConfig.BOLT_SPEED.get()));
        com.mrgregles.bsp_weapons.parts.Pattern pattern = com.mrgregles.bsp_weapons.data.WeaponData.pattern(spec.pattern());
        int muzzles = pattern == null ? 1 : pattern.muzzles();
        if (muzzles > 1) { // the shots leave the stacked barrels in turn, the first from the top (D196): where the lance starts, nothing more
            int muzzle = Math.floorMod(t.getInt(MUZZLE), muzzles);
            bolt.setPos(bolt.getX(), bolt.getY() + MUZZLE_GAP * ((muzzles - 1) / 2.0 - muzzle), bolt.getZ());
            t.putInt(MUZZLE, (muzzle + 1) % muzzles);
        }
        level.addFreshEntity(bolt);
        kick(shooter, fired, share);
        com.mrgregles.bsp_weapons.network.MotionPacket.send(shooter, stack, com.mrgregles.bsp_weapons.network.MotionPacket.FIRE, 0); // the kick, in hand and as others see it (D605)
        com.mrgregles.bsp_weapons.registry.ModSounds.play(shooter, rocket ? com.mrgregles.bsp_weapons.registry.ModSounds.LAUNCHER_FIRE : com.mrgregles.bsp_weapons.registry.ModSounds.WEAPON_FIRE); // the launcher's thump (D549)
        // a shot on the tick it was first allowed carries what its wait was rounded up by; a later one starts afresh
        int waited = waitTicks(stack, sheet);
        boolean prompt = t.contains(LAST_SHOT) && now - t.getLong(LAST_SHOT) == waited;
        t.putDouble(SHOT_CARRY, prompt ? Math.max(0, Math.min(1, waited - (interval(sheet) - t.getDouble(SHOT_CARRY)))) : 0);
        t.putLong(LAST_SHOT, now);
        if (WeaponEnergy.holdsEnergy(stack)) WeaponEnergy.setStored(stack, WeaponEnergy.stored(stack) - WeaponEnergy.perShot(stack));
        else t.putInt(CHARGE, charge(stack) - 1);
        double heat = heat(stack, now) + shotHeat(spec);
        double cap = Math.max(1, sheet.get(Stat.HEAT_CAP));
        if (heat >= cap) {
            double shot = shotHeat(spec);
            long lock = overheatLock(stack, heat, shot, cap);
            t.putLong(LOCKED_UNTIL, now + lock);
            com.mrgregles.bsp_weapons.network.MotionPacket.send(shooter, stack, com.mrgregles.bsp_weapons.network.MotionPacket.LOCK, lock); // the red pulse lasts the lock (D608)
            heat = overheatOf(stack) == null ? cap : Math.min(heat, cap + shot); // a class with its own overheat keeps what went over, to be cooled off before it fires again
            wear(stack, shooter, overheatWear(stack));
            com.mrgregles.bsp_weapons.registry.ModSounds.play(shooter, com.mrgregles.bsp_weapons.registry.ModSounds.WEAPON_OVERHEAT);
        }
        t.putDouble(HEAT, heat);
        t.putLong(HEAT_AT, now);
        wear(stack, shooter, wearPoints(t, shotWear(spec)));
        return Refusal.NONE;
    }

    /** Wear never breaks the weapon: it stops at its last point, where {@link #check} refuses to fire (BROKEN). */
    private static void wear(ItemStack stack, LivingEntity shooter, int amount) {
        if (amount <= 0 || stack.getMaxDamage() <= 0) return;
        int room = stack.getMaxDamage() - 1 - stack.getDamageValue();
        if (room <= 0) return;
        stack.hurtAndBreak(Math.min(amount, room), shooter, s -> s.broadcastBreakEvent(EquipmentSlot.MAINHAND));
    }
}
