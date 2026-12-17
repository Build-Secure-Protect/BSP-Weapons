package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.compat.RegionGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * An EMP's burst (D377, D379): everything alive within the burst's reach of the point it went off at is hit, through
 * walls and whoever fired it, its shooter too. Each is hurt as the shooter's EMP and, where that hit was let land, is
 * Disrupted and Shocked ({@link Disruption}). A player other than the shooter is hit only by a shooter who is a player
 * still here and allowed to, where either of them stands (Region Guard's PvP), as for every shot. The nearest are taken
 * first and no burst acts on more than {@link #MAX_TARGETS}, so one pulse into a crowd has a bounded cost. A Grounding
 * Charm worn by one of them halves its times and the share of energy it loses, and wears a point for the pulse if it
 * softened either (D413, D414).
 */
public final class EmpBurst {
    /** The most living things one burst acts on. */
    public static final int MAX_TARGETS = 16;
    /** The least a burst hurts for: a hit of nothing is refused by the game for a player, and the Disruption follows the hit. */
    public static final double MIN_HIT = 0.001;

    private EmpBurst() {
    }

    /** How far the point is from the nearest part of the thing's box; 0 inside it. */
    public static double distance(Vec3 at, LivingEntity target) {
        AABB b = target.getBoundingBox();
        double dx = Math.max(0, Math.max(b.minX - at.x, at.x - b.maxX)), dy = Math.max(0, Math.max(b.minY - at.y, at.y - b.maxY)), dz = Math.max(0, Math.max(b.minZ - at.z, at.z - b.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Sets the burst off. Returns the living things its hit was let land on, nearest first. */
    public static List<LivingEntity> detonate(ServerLevel level, Vec3 at, double radius, @Nullable LivingEntity shooter, double damage, int disruptTicks) {
        return detonate(level, at, radius, shooter, damage, disruptTicks, 0);
    }

    /** The same, destroying {@code drain} of the energy in what each of them holds and wears (D380): with every hit that lands, Disrupted anew or not (D381). */
    public static List<LivingEntity> detonate(ServerLevel level, Vec3 at, double radius, @Nullable LivingEntity shooter, double damage, int disruptTicks, double drain) {
        List<LivingEntity> landed = new ArrayList<>();
        if (!(radius > 0) || Double.isNaN(damage)) return landed;
        double r = Math.min(com.mrgregles.bsp_weapons.parts.Pattern.Pulse.MAX_BURST, radius);
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r), e -> e.isAlive() && !e.isSpectator() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand) && distance(at, e) <= r); // an armour stand takes no such hit, and would only use up the burst's count
        // the nearest first; of things as near as each other (everything the point is inside), players first, so a crowd of animals shields nobody
        near.sort(Comparator.<LivingEntity>comparingDouble(e -> distance(at, e)).thenComparingInt(e -> e instanceof Player ? 0 : 1));
        // the shooter is the hit's attacker and its source; a burst nobody's is the plain shock, whose death line names nobody
        DamageSource source = shooter == null ? Damage.named(level, Damage.EMP_SHOCK.location(), null, null) : Damage.named(level, Damage.EMP.location(), shooter, shooter);
        if (source == null) return landed;
        int tried = 0;
        for (LivingEntity target : near) {
            // only a hit that lands counts towards the cap, so things the burst may not touch shield nobody; the tries are bounded too
            if (landed.size() >= MAX_TARGETS || ++tried > MAX_TARGETS * 4) break;
            if (target instanceof Player && target != shooter && (!(shooter instanceof Player attacker) || attacker.level() != level
                    || !RegionGuard.pvpAllowed(level, attacker.blockPosition(), target.blockPosition(), attacker))) continue;
            if (target instanceof com.mrgregles.bsp_weapons.dummy.TestDummyEntity dummy) dummy.expectUnarmoured(damage);
            if (!Damage.hurtWithoutPush(target, source, (float) Math.max(MIN_HIT, damage))) continue; // refused: invulnerable, in creative, or another mod said no
            landed.add(target);
            net.minecraft.world.item.ItemStack charm = com.mrgregles.bsp_weapons.item.GroundingCharmItem.on(target);
            boolean softened = !charm.isEmpty();
            boolean took = Disruption.apply(target, shooter, disruptTicks, true, softened);
            int lost = drain > 0 ? EmpDrain.drain(target, softened ? drain * com.mrgregles.bsp_weapons.item.GroundingCharmItem.SHARE : drain) : 0;
            if (softened && (took || lost > 0)) com.mrgregles.bsp_weapons.item.GroundingCharmItem.wear(target, charm);
        }
        return landed;
    }
}
