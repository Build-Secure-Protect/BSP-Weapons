package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.network.HitPacket;
import com.mrgregles.bsp_weapons.network.StrikePacket;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import com.mrgregles.bsp_weapons.weapon.TurretShotEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * A Siege turret's held beam (D909, D912): each tick it burns, each of its barrels touches the first thing in its line. A creature or
 * a turret is hurt twice a second for as long as it was touched; a block is mined at the speed of the turret's lens, by every beam on
 * it together, and is whole again once none is. It breaks blocks in its gunner's name alone.
 */
public final class SiegeBeam {
    /** Ticks for which touches are gathered into one hit. */
    private static final int BLOW = 10;
    /** The nearest the beams of a turret whose barrels meet come together, in blocks from what it turns about. */
    private static final double MEET = 4;

    /** One barrel's beam: from its mouth to the first thing it meets, a block or a creature, or to its end. */
    public record Ray(Vec3 mouth, Vec3 end, Vec3 way, @Nullable BlockHitResult wall, @Nullable Entity who) {
    }

    private static final class Touch {
        private int ticks;
        private Vec3 at, way;
    }

    private static final class Dig {
        private final Block block;
        private double done;
        private int shown = -1;
        /** Another mod keeps it: it is not asked again while the beam stays. */
        private boolean kept;

        private Dig(Block block) {
            this.block = block;
        }
    }

    private final TurretBaseBlockEntity base;
    private final Map<LivingEntity, Touch> creatures = new HashMap<>();
    private final Map<BlockPos, Touch> turrets = new HashMap<>();
    private final Map<BlockPos, Dig> digs = new HashMap<>();
    private int gathered;
    /** In whose name it burned last. */
    private TurretFire fire = TurretFire.PLAIN;

    SiegeBeam(TurretBaseBlockEntity base) {
        this.base = base;
    }

    /** What each barrel's beam meets in this pose: the server hurts and mines by it, a client draws by it. {@code gunner} is looked through, and so is whoever it {@code passes}. */
    public static List<Ray> rays(Level level, TurretBaseBlockEntity base, TurretSpec spec, double range, TurretAim.Pose pose, @Nullable Entity gunner, Predicate<Entity> passes) {
        List<Ray> out = new ArrayList<>();
        TurretMount mount = base.mount();
        BlockPos at = base.getBlockPos();
        Vec3 stand = base.stand(), pivot = TurretAim.pivot(stand, mount, spec, pose), ahead = TurretAim.way(mount, pose), meet = null;
        if (SiegeLook.meet(spec)) {
            double far = TurretAim.sighted(level, pivot, ahead, range, at, mount, gunner, passes).distanceTo(pivot);
            meet = pivot.add(ahead.scale(Math.max(MEET, far)));
        }
        for (Vector3f m : TurretLook.mouths(spec)) {
            Vec3 root = TurretAim.place(stand, mount, spec, pose, m.x, m.y, 0), mouth = TurretAim.place(stand, mount, spec, pose, m.x, m.y, m.z);
            Vec3 way = meet == null ? ahead : meet.subtract(mouth).normalize();
            Vec3 end = FieldOfFire.running(level, mouth, mouth.add(way.scale(range)));
            BlockHitResult wall = FieldOfFire.first(level, root, mouth, at, at); // no barrel reaches through a wall
            if (wall == null) wall = FieldOfFire.first(level, mouth, end, at, at);
            if (wall != null) end = wall.getLocation();
            EntityHitResult who = ProjectileUtil.getEntityHitResult(level, gunner, root, end, new AABB(root, end).inflate(1), e -> e.canBeHitByProjectile() && !e.isSpectator() && !passes.test(e), 0.3f);
            out.add(who == null ? new Ray(mouth, end, way, wall, null) : new Ray(mouth, who.getEntity().getBoundingBox().inflate(0.3).clip(root, end).orElse(end), way, null, who.getEntity()));
        }
        return out;
    }

    /** One tick of it, by this gunner or, with none, by the turret itself. */
    void burn(ServerLevel level, @Nullable ServerPlayer gunner, TurretSpec spec, TurretSheet sheet, TurretAim.Pose pose, TurretFire by) {
        fire = by;
        Map<BlockPos, Integer> on = new HashMap<>();
        for (Ray ray : rays(level, base, spec, sheet.get(Stat.RANGE), pose, gunner, by.passes())) {
            if (ray.who instanceof RocketEntity rocket) rocket.struckBy(null);
            else if (ray.who instanceof ThrownGrenade grenade) grenade.struckBy(null);
            else if (ray.who instanceof LivingEntity living) touch(creatures, living, ray);
            if (ray.wall == null) continue;
            TurretBaseBlockEntity other = TurretHits.at(level, ray.wall.getBlockPos());
            if (other != null) touch(turrets, other.getBlockPos(), ray);
            else on.merge(ray.wall.getBlockPos().immutable(), 1, Integer::sum);
        }
        if (!base.gun().burning()) return; // what it set off has wrecked it
        if (gunner != null) mine(level, gunner, sheet.get(Stat.MINING), on);
        if (creatures.isEmpty() && turrets.isEmpty()) gathered = 0;
        else if (++gathered >= BLOW) strike(level, gunner, sheet);
    }

    private static <T> void touch(Map<T, Touch> all, T what, Ray ray) {
        Touch t = all.computeIfAbsent(what, k -> new Touch());
        t.ticks++;
        t.at = ray.end;
        t.way = ray.way;
    }

    /** It has gone out: what it touched since its last hit is hurt for that, and the blocks it was mining are whole again. */
    void out(ServerLevel level, @Nullable ServerPlayer gunner, @Nullable TurretSheet sheet) {
        if ((gunner != null || fire.alone()) && sheet != null) strike(level, gunner, sheet);
        creatures.clear();
        turrets.clear();
        gathered = 0;
        digs.forEach((at, dig) -> BlockDamage.cracksOfBeam(level, at, -1));
        digs.clear();
    }

    // ---- what it hurts

    private void strike(ServerLevel level, @Nullable ServerPlayer gunner, TurretSheet sheet) {
        gathered = 0;
        // its damage is a barrel's for half a second
        double each = sheet.get(Stat.DAMAGE) * (gunner == null ? 1 : Firing.damagePower(gunner) * Firing.weaknessShare(gunner)) / BLOW;
        int colour = TurretItem.glowOf(base.turret());
        List<LivingEntity> hurt = new ArrayList<>();
        Map<LivingEntity, Touch> now = Map.copyOf(creatures);
        creatures.clear();
        now.forEach((who, t) -> {
            if (who.isRemoved() || who.level() != level || fire.spares().test(who) || gunner != null && who instanceof Player && !mayHurt(level, gunner, who.blockPosition())) return;
            double damage = each * t.ticks;
            if (who instanceof com.mrgregles.bsp_weapons.dummy.TestDummyEntity dummy) dummy.expectUnarmoured(damage);
            StrikePacket.send(level, t.at, t.way, colour, gunner);
            if (Damage.burn(who, source(level, gunner), Damage.amountFor(who, damage, sheet.get(Stat.PIERCING)))) hurt.add(who);
        });
        if (!hurt.isEmpty() && gunner != null && gunner.level() == level) HitPacket.mark(gunner, hurt, colour);
        Map<BlockPos, Touch> others = Map.copyOf(turrets);
        turrets.clear();
        // one that fires by itself hurts another's turret in its owner's name
        Entity by = gunner != null ? gunner : fire.whose() == null ? null : level.getPlayerByUUID(fire.whose());
        if (by != null) others.forEach((at, t) -> {
            if (gunner == null || RegionGuard.pvpAllowed(level, base.getBlockPos(), at, gunner)) TurretHits.shot(level, at, each * t.ticks, t.at, t.way, by);
        });
    }

    private boolean mayHurt(ServerLevel level, ServerPlayer gunner, BlockPos victim) {
        return RegionGuard.pvpAllowed(level, gunner.blockPosition(), victim, gunner) && RegionGuard.pvpAllowed(level, base.getBlockPos(), victim, gunner);
    }

    /** The gunner's, or nobody's but named after its owner, and it comes from the turret: a shield held towards that stops it. */
    private DamageSource source(ServerLevel level, @Nullable ServerPlayer gunner) {
        DamageSource named = Damage.named(level, TurretShotEntity.KIND, null, gunner);
        Vec3 from = base.heart();
        return new DamageSource((named != null ? named : gunner == null ? level.damageSources().magic() : level.damageSources().playerAttack(gunner)).typeHolder(), null, gunner) {
            @Override
            public Vec3 getSourcePosition() {
                return from;
            }

            @Override
            public Component getLocalizedDeathMessage(LivingEntity dead) {
                if (gunner != null) return super.getLocalizedDeathMessage(dead);
                return Component.translatable("death.attack." + type().msgId(), dead.getDisplayName(),
                        fire.name().isEmpty() ? Component.translatable("entity." + BspWeapons.MODID + ".turret_shot.nobody") : Component.literal(fire.name()));
            }
        };
    }

    // ---- what it mines

    private void mine(ServerLevel level, ServerPlayer gunner, double speed, Map<BlockPos, Integer> on) {
        for (Iterator<Map.Entry<BlockPos, Dig>> it = digs.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<BlockPos, Dig> e = it.next();
            if (on.containsKey(e.getKey()) && level.getBlockState(e.getKey()).is(e.getValue().block)) continue;
            BlockDamage.cracksOfBeam(level, e.getKey(), -1);
            it.remove();
        }
        on.forEach((at, beams) -> {
            BlockState state = level.getBlockState(at);
            Dig dig = digs.computeIfAbsent(at, k -> new Dig(state.getBlock()));
            if (dig.kept) return;
            double share = BlockDamage.beamShare(level, at, state, gunner);
            if (!(share > 0)) return;
            double hard = state.getDestroySpeed(level, at) * 30;
            dig.done += hard <= 0 ? 1 : beams * speed * share / hard;
            if (dig.done >= 1 - 1e-9) {
                if (BlockDamage.mined(level, at, state, gunner)) digs.remove(at);
                else dig.kept = true;
            }
            int stage = Math.min(9, (int) (dig.done * 10));
            if (digs.get(at) == dig && stage != dig.shown) BlockDamage.cracksOfBeam(level, at, dig.shown = stage);
        });
    }

    /** How far through a block it is, 0 to 1: of several the one nearest to breaking. */
    double done() {
        double most = 0;
        for (Dig d : digs.values()) if (!d.kept) most = Math.max(most, d.done);
        return Math.min(1, most);
    }

    /** For a test: how many blocks it is mining. */
    public int mining() {
        return digs.size();
    }
}
