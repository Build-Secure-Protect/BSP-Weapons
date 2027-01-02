package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.BspWeapons;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * How a weapon's hit becomes damage (D11, D23). The laser damage type bypasses vanilla armour, and this class applies the
 * armour itself to the share the weapon does not pierce, with vanilla's own formula (armour and toughness), so a 50 %
 * piercing weapon has half its hit ignore armour. Protection enchantments, the Resistance effect and BSP-Core's totem
 * Resistance still see the whole hit, since none of those is armour. The shooter is the source's entity, so a kill is
 * the player's (BSP-RankUp counts it) and the death message names them.
 */
public final class Damage {
    public static final ResourceKey<DamageType> LASER = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "laser"));

    /** A projectile weapon's slug (D204): the same rules as the laser, its own name in a death message. */
    public static final ResourceKey<DamageType> SLUG = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "slug"));

    /** The Mag Driver's slug (D331): the same rules again, its own name in a death message. */
    public static final ResourceKey<DamageType> RAIL = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "rail"));

    /** An EMP's pulse and the shocks that follow it while their shooter is here (D389): armour counts against it whole. */
    public static final ResourceKey<DamageType> EMP = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "emp"));

    /** The Siege Launcher's blast (D11, D523): armour counts against it whole, and Blast Protection softens it, as for any explosion. */
    public static final ResourceKey<DamageType> BLAST = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "blast"));

    /** A Plasma Grenade's burst (D11, D680): a blast's rules under its own name. */
    public static final ResourceKey<DamageType> SIEGE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "siege"));

    /** A Plasma Grenade's blast. */
    public static final ResourceKey<DamageType> PLASMA = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "plasma"));

    /** The pool it leaves (D689): nothing worn counts against it, neither armour nor its enchantments; Resistance does. */
    public static final ResourceKey<DamageType> PLASMA_POOL = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "plasma_pool"));

    /** A pool whose thrower has gone: the same, nobody's, with a death line that names nobody. */
    public static final ResourceKey<DamageType> PLASMA_SPILL = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "plasma_spill"));

    /** A shock whose shooter has gone: nobody's hit, with a death line that names nobody. */
    public static final ResourceKey<DamageType> EMP_SHOCK = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspWeapons.MODID, "emp_shock"));

    private Damage() {
    }

    /** The amount to deal through an armour-bypassing type: the pierced share whole, the rest after the target's armour. */
    public static float amount(double damage, double piercingPercent, double armour, double toughness) {
        double p = Math.max(0, Math.min(1, piercingPercent / 100.0));
        double pierced = damage * p, rest = damage * (1 - p);
        double restAfter = CombatRules.getDamageAfterAbsorb((float) rest, (float) armour, (float) toughness);
        return (float) (pierced + restAfter);
    }

    public static float amountFor(LivingEntity target, double damage, double piercingPercent) {
        return amount(damage, piercingPercent, target.getArmorValue(), target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
    }

    public static DamageSource slug(Level level, @Nullable Entity slug, @Nullable Entity shooter) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SLUG), slug, shooter);
    }

    /** A hit dealt as the named kind of damage, or null where this server knows no such kind. */
    @Nullable
    /** Set while an EMP's hit is being dealt: an EMP pushes nobody (the game would push its victim away from the shooter, wherever they stand). */
    private static final ThreadLocal<int[]> QUIET = ThreadLocal.withInitial(() -> new int[1]);

    /** Hurts without the push the game gives a hit with an attacker behind it. */
    public static boolean hurtWithoutPush(net.minecraft.world.entity.LivingEntity target, DamageSource source, float amount) {
        int[] depth = QUIET.get();
        depth[0]++;
        try {
            return target.hurt(source, amount);
        } finally {
            depth[0]--;
        }
    }

    /**
     * A burn that comes on top of whatever else hits: no push, and no part in the half second in which the game weighs one hit
     * against the last. It would otherwise shield its victim from a blow that follows, or let a second heavy one through.
     */
    public static boolean burn(LivingEntity target, DamageSource source, float amount) {
        int left = target.invulnerableTime;
        var last = target instanceof com.mrgregles.bsp_weapons.mixin.LastHurtAccess access ? access : null;
        float weighed = last == null ? 0 : last.bsp_weapons$lastHurt();
        try {
            return hurtWithoutPush(target, source, amount);
        } finally {
            target.invulnerableTime = left;
            if (last != null) last.bsp_weapons$lastHurt(weighed);
        }
    }

    /** The game's push from a hit dealt by {@link #hurtWithoutPush} is cancelled. */
    public static void onKnockBack(net.minecraftforge.event.entity.living.LivingKnockBackEvent event) {
        if (QUIET.get()[0] > 0) event.setCanceled(true);
    }

    public static DamageSource named(Level level, ResourceLocation type, @Nullable Entity shot, @Nullable Entity shooter) {
        return level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, type))
                .map(holder -> new DamageSource(holder, shot, shooter)).orElse(null);
    }

    /** A blast's hit: its shooter's, by their rocket; a blast whose shooter is gone is the game's own explosion, its death line naming nobody. */
    public static DamageSource blast(Level level, @Nullable Entity rocket, @Nullable Entity shooter) {
        return blast(level, BLAST, rocket, shooter);
    }

    /** The same, as another kind of blast (a Plasma Grenade's). */
    public static DamageSource blast(Level level, ResourceKey<DamageType> type, @Nullable Entity rocket, @Nullable Entity shooter) {
        if (shooter == null) return level.damageSources().explosion(null, null);
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), rocket, shooter);
    }

    /** A blast a turret set off by itself: no player's, and {@code shell} says whose turret it was. */
    public static DamageSource aloneBlast(Level level, ResourceKey<DamageType> type, @Nullable Entity shell) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), shell, null);
    }

    /** A plasma pool's burn: its thrower's, or nobody's once they have gone. */
    public static DamageSource pool(Level level, Entity pool, @Nullable Entity thrower) {
        var types = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        return thrower == null ? new DamageSource(types.getHolderOrThrow(PLASMA_SPILL)) : new DamageSource(types.getHolderOrThrow(PLASMA_POOL), pool, thrower);
    }

    public static DamageSource laser(Level level, @Nullable Entity bolt, @Nullable Entity shooter) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(LASER), bolt, shooter);
    }
}
