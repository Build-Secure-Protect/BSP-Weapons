package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.registry.ModEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * What an EMP does to a living thing (D379, D381, D401). It is Disrupted for the time the weapon gives: the energy
 * weapons in its hands will not fire and a raised scope drops. It is Shocked for the config's seconds: slowed, and hurt
 * a little each second as the shooter's doing. Neither is renewed or lengthened while Disruption lasts, and for the
 * config's seconds after Disruption ends the same thing cannot be Disrupted or Shocked again, whoever fires. The one
 * spell that is weaker is an EMP Cell's (D440, D444): set by a Disruption with no shock, it stops only a Disruption no
 * longer than that one, so a pulse still takes. The spell of safety is kept on the thing itself, so it is the victim's
 * and not any one shooter's. A Grounding Charm worn by the target halves each of the times (D413).
 */
public final class Disruption {
    /** In the thing's own saved data: the game time until which it cannot be Disrupted again, and who shocked it. */
    public static final String SAFE_UNTIL = "bsp_weapons:emp_safe_until", BY = "bsp_weapons:emp_by";
    /** Beside them, for a spell set by a Disruption with no shock (an EMP Cell's): that Disruption's ticks, which is as long a Disruption as such a spell stops (D440, D444). A whole pulse's spell keeps none and stops every one. */
    public static final String SAFE_FOR = "bsp_weapons:emp_safe_for";
    /** Beside them: set once a player's shock is refused (the regions say no, or the shooter is no player) to the game time that shock ends; till then it hurts no more and runs out by its time (D496). A new shock from a pulse clears it, and a Shocked put on after that time by anything else is not held to it. */
    public static final String SHOCK_OFF = "bsp_weapons:emp_shock_off";

    private Disruption() {
    }

    public static boolean disrupted(LivingEntity entity) {
        return entity.hasEffect(ModEffects.DISRUPTED.get());
    }

    /** Whether Disruption keeps this weapon from firing in these hands: an energy weapon's only; one that loads rounds fires as ever. */
    public static boolean locks(@Nullable LivingEntity holder, ItemStack weapon) {
        return holder != null && disrupted(holder) && WeaponEnergy.holdsEnergy(weapon);
    }

    /** Whether the thing is within its spell of safety at this game time. A time set further off than any spell could reach is no spell. */
    public static boolean safe(LivingEntity target, long now) {
        CompoundTag data = target.getPersistentData();
        if (!data.contains(SAFE_UNTIL)) return false;
        long until = data.getLong(SAFE_UNTIL);
        return until > now && until - now <= MAX_DISRUPT_TICKS + shockTicks() + safeTicks();
    }

    /** Whether the thing's spell of safety at this game time stops a Disruption of this many ticks: every one, unless the spell keeps a length (an EMP Cell's), and then one no longer than that (D440, D444). */
    public static boolean safeFrom(LivingEntity target, long now, int ticks) {
        if (!safe(target, now)) return false;
        CompoundTag data = target.getPersistentData();
        return !data.contains(SAFE_FOR) || ticks <= data.getInt(SAFE_FOR);
    }

    /** The longest any Disruption may last, whatever asks: thirty seconds. */
    public static final int MAX_DISRUPT_TICKS = 600;

    public static int shockTicks() {
        return (int) Math.round(WeaponsConfig.EMP_SHOCK_SECONDS.get() * 20);
    }

    public static int safeTicks() {
        return (int) Math.round(WeaponsConfig.EMP_SAFE_SECONDS.get() * 20);
    }

    /**
     * Disrupts and shocks the target for a hit that was allowed to land. Nothing happens to one already Disrupted, within
     * its spell of safety (an EMP Cell's spell stops only a Disruption no longer than the Cell's), dead, or a player in creative or spectator mode. Returns whether it took.
     */
    public static boolean apply(LivingEntity target, @Nullable Entity shooter, int disruptTicks) {
        return apply(target, shooter, disruptTicks, true);
    }

    /**
     * The same; with {@code whole} false the target is Disrupted and no more: not Shocked, and a player keeps their jetpack
     * and suit (an EMP Cell's hit, D385). The spell of safety follows either kind.
     */
    public static boolean apply(LivingEntity target, @Nullable Entity shooter, int disruptTicks, boolean whole) {
        ItemStack charm = com.mrgregles.bsp_weapons.item.GroundingCharmItem.on(target);
        boolean took = apply(target, shooter, disruptTicks, whole, !charm.isEmpty());
        if (took) com.mrgregles.bsp_weapons.item.GroundingCharmItem.wear(target, charm); // one point for the pulse it softened (D414)
        return took;
    }

    /**
     * The same with the charm's part said by the caller, who also sees to its wear: {@code softened} halves the Disruption,
     * the shock and the time a player's jetpack and suit are off. The spell of safety is as long as ever after it.
     */
    public static boolean apply(LivingEntity target, @Nullable Entity shooter, int disruptTicks, boolean whole, boolean softened) {
        if (!(target.level() instanceof ServerLevel level) || disruptTicks <= 0 || !target.isAlive()) return false;
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        long now = level.getGameTime();
        int ticks = Math.min(MAX_DISRUPT_TICKS, disruptTicks);
        if (softened) ticks = com.mrgregles.bsp_weapons.item.GroundingCharmItem.halved(ticks);
        if (disrupted(target) || safeFrom(target, now, ticks)) return false;
        if (!target.addEffect(new MobEffectInstance(ModEffects.DISRUPTED.get(), ticks, 0, false, true, true), shooter)) return false;
        CompoundTag data = target.getPersistentData();
        data.putLong(SAFE_UNTIL, now + ticks + safeTicks());
        if (whole) data.remove(SAFE_FOR);
        else data.putInt(SAFE_FOR, ticks);
        if (shooter != null) data.putUUID(BY, shooter.getUUID());
        else data.remove(BY);
        int shock = softened ? com.mrgregles.bsp_weapons.item.GroundingCharmItem.halved(shockTicks()) : shockTicks();
        if (whole && shock > 0) {
            data.remove(SHOCK_OFF); // the new shooter is asked afresh, even where a longer shock still runs and this one does not replace it
            target.addEffect(new MobEffectInstance(ModEffects.SHOCKED.get(), shock, 0, false, true, true), shooter);
        }
        if (target instanceof Player player) {
            Scoping.set(player, false, now);
            if (whole) Grounding.ground(player, softened ? com.mrgregles.bsp_weapons.item.GroundingCharmItem.halved(Grounding.ticks()) : Grounding.ticks()); // their jetpack and suit are off for the config's seconds (D379)
        }
        return true;
    }

    /**
     * One second's shock. It is the shooter's hit while they are still in this world, asked of the regions like any other
     * between players and stopped for good where they say no; with the shooter gone it hurts as a shock of nobody's.
     * Stopped, it stays on the thing and runs out by its time, slowing as before but hurting no more: it is never taken
     * off here, since this runs inside the effect's own tick and taking it off there would skip the thing's other effects
     * for that tick (D496).
     */
    public static void shock(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level) || !target.isAlive()) return;
        float amount = WeaponsConfig.EMP_SHOCK_DAMAGE.get().floatValue();
        if (amount <= 0) return;
        CompoundTag data = target.getPersistentData();
        if (data.getLong(SHOCK_OFF) > level.getGameTime()) return;
        UUID by = data.hasUUID(BY) ? data.getUUID(BY) : null;
        Entity shooter = by == null ? null : level.getEntity(by);
        if (shooter != null && !shooter.isAlive()) shooter = null;
        if (shooter != null && shooter != target && target instanceof Player && (!(shooter instanceof Player attacker)
                || !RegionGuard.pvpAllowed(level, attacker.blockPosition(), target.blockPosition(), attacker))) {
            MobEffectInstance on = target.getEffect(ModEffects.SHOCKED.get());
            data.putLong(SHOCK_OFF, level.getGameTime() + (on == null ? 0 : on.getDuration()));
            return;
        }
        DamageSource source = shooter == null ? Damage.named(level, Damage.EMP_SHOCK.location(), null, null) : Damage.named(level, Damage.EMP.location(), shooter, shooter);
        if (source != null) Damage.hurtWithoutPush(target, source, amount); // a shock pushes nobody
    }
}
