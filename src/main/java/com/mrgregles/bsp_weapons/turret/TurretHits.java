package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.mixin.ExplosionAccess;
import com.mrgregles.bsp_weapons.weapon.Blast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Everything that hurts a turret (D731, D779): this mod's shots and blasts, which count their Damage and Block damage together,
 * and from any mod explosions, arrows, other shots and blows. A turret is blocks, so each is caught where it meets them. Its
 * owner's side and allies never hurt it, and anyone else does wherever it could hurt them, whatever a region says about blocks (D780).
 */
public final class TurretHits {
    /** Things thrown that do a turret no harm: snowballs, eggs, pearls and the like. */
    public static final TagKey<EntityType<?>> HARMLESS = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(BspWeapons.MODID, "harmless_to_turrets"));
    /** How far back along a shot's flight its line is followed to where it came in through a shield. */
    private static final double BACK = 4;
    /** Ticks between two blows of one player that count, as a mob that was just struck is safe for a while. */
    private static final int BLOW = 10;
    private static final Map<Player, Long> STRUCK = new WeakHashMap<>();

    private TurretHits() {
    }

    /** The turret this block is part of, if it stands and is no wreck; else null. */
    @Nullable
    public static TurretBaseBlockEntity at(BlockGetter level, BlockPos pos) {
        TurretBaseBlockEntity base = TurretBaseBlockEntity.of(level, pos);
        return base != null && base.standing() ? base : null;
    }

    /** Whether {@code by} may hurt this turret; null is nobody: a dispenser, a blast without a cause. */
    public static boolean mayHurt(ServerLevel level, TurretBaseBlockEntity base, @Nullable Entity by) {
        BlockPos pos = base.getBlockPos();
        if (by instanceof OwnableEntity pet && pet.getOwner() != null) by = pet.getOwner();
        if (by == null) return RegionGuard.explosionAllowed(level, pos);
        if (!(by instanceof Player player)) return !by.isRemoved();
        if (player.isSpectator() || player.level() != level || friend(level, base, player)) return false;
        return level.getServer().isPvpAllowed() && RegionGuard.pvpAllowed(level, player.blockPosition(), pos, player) || TurretMind.mayFight(level, pos, player, base.owner());
    }

    /** Its owner, their team and allies, and an admin in creative. A turret nobody placed has no friends. */
    private static boolean friend(ServerLevel level, TurretBaseBlockEntity base, Player player) {
        UUID owner = base.owner();
        return player.isCreative() || owner != null && (base.mayUse(player) || BspCore.allied(level.getServer(), owner, player.getUUID()));
    }

    /** A shot met a block: whether that was a turret, which takes the hit if the shooter may hurt it. */
    public static boolean shot(ServerLevel level, BlockPos pos, double amount, Vec3 at, Vec3 way, @Nullable Entity by) {
        TurretBaseBlockEntity base = at(level, pos);
        if (base == null) return false;
        if (mayHurt(level, base, by)) base.health().hit(level, amount, at, way, false);
        return true;
    }

    /** One of this mod's blasts at {@code at}: each turret within it takes the blast's share there, once. */
    public static void blast(ServerLevel level, Vec3 at, double radius, double amount, @Nullable Entity by) {
        for (TurretBaseBlockEntity base : within(level, at, radius)) {
            if (mayHurt(level, base, by)) wide(level, base, amount * Blast.share(gap(base, at), radius), at);
        }
    }

    private static void wide(ServerLevel level, TurretBaseBlockEntity base, double amount, Vec3 from) {
        Vec3 middle = body(base).getCenter();
        base.health().hit(level, amount, middle, middle.subtract(from), true);
    }

    /** The space its two blocks fill. */
    private static AABB body(TurretBaseBlockEntity base) {
        BlockPos at = base.getBlockPos();
        return new AABB(at).minmax(new AABB(at.relative(base.mount().facing())).deflate(0.125));
    }

    private static double gap(TurretBaseBlockEntity base, Vec3 at) {
        return Math.sqrt(body(base).distanceToSqr(at));
    }

    private static List<TurretBaseBlockEntity> within(ServerLevel level, Vec3 at, double radius) {
        List<TurretBaseBlockEntity> found = new ArrayList<>();
        int x0 = SectionPos.blockToSectionCoord(at.x - radius - 1), x1 = SectionPos.blockToSectionCoord(at.x + radius + 1), z0 = SectionPos.blockToSectionCoord(at.z - radius - 1), z1 = SectionPos.blockToSectionCoord(at.z + radius + 1);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk == null) continue;
            for (BlockEntity be : chunk.getBlockEntities().values()) if (be instanceof TurretBaseBlockEntity base && base.standing() && gap(base, at) <= radius) found.add(base);
        }
        return found;
    }

    // ---- what other mods and the game itself throw at it

    /** An arrow or any other shot that is not this mod's. An arrow does what it would do to an unarmoured mob, anything else a fixed amount. */
    public static void onImpact(ProjectileImpactEvent e) {
        Projectile shot = e.getProjectile();
        if (!(shot.level() instanceof ServerLevel level) || !(e.getRayTraceResult() instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        if (e.getImpactResult() == ProjectileImpactEvent.ImpactResult.SKIP_ENTITY || shot.getType().is(HARMLESS)) return;
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(shot.getType());
        if (id != null && id.getNamespace().equals(BspWeapons.MODID)) return; // these say for themselves what they do
        double amount = WeaponsConfig.TURRET_OTHER_SHOT.get();
        if (shot instanceof ThrownTrident) amount = 8;
        else if (shot instanceof AbstractArrow arrow) {
            int whole = Mth.ceil(Mth.clamp(arrow.getDeltaMovement().length() * arrow.getBaseDamage(), 0, Integer.MAX_VALUE));
            amount = whole + (arrow.isCritArrow() ? level.random.nextInt(whole / 2 + 2) : 0);
        }
        shot(level, hit.getBlockPos(), amount, hit.getLocation(), shot.getDeltaMovement(), shot.getOwner());
    }

    /** An explosion of the game's or another mod's: what it would do to a mob in the turret's place, by how much of the turret it can see. */
    public static void onExplosion(ExplosionEvent.Detonate e) {
        if (!(e.getLevel() instanceof ServerLevel level) || Blast.underWay()) return;
        Explosion blast = e.getExplosion();
        double reach = 2 * ((ExplosionAccess) blast).bsp_weapons$radius();
        Vec3 at = blast.getPosition();
        LivingEntity by = blast.getIndirectSourceEntity();
        for (TurretBaseBlockEntity base : within(level, at, reach)) {
            double felt = (1 - gap(base, at) / reach) * seen(level, base, at);
            // one nobody living set off, as TNT lit by redstone, is nobody's; what blew up is gone by now and cannot be asked
            if (felt > 0 && mayHurt(level, base, by)) wide(level, base, Math.floor((felt * felt + felt) / 2 * 7 * reach + 1), at);
        }
    }

    /** The share of three points up the turret that nothing hides from the blast. */
    private static double seen(ServerLevel level, TurretBaseBlockEntity base, Vec3 from) {
        BlockPos at = base.getBlockPos(), over = at.relative(base.mount().facing());
        Vec3 foot = Vec3.atCenterOf(at), up = Vec3.atLowerCornerOf(base.mount().facing().getNormal());
        int n = 0;
        for (int i = 0; i < 3; i++) {
            Vec3 to = foot.add(up.scale(i * 0.45));
            BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
            if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(at) || hit.getBlockPos().equals(over)) n++;
        }
        return n / 3.0;
    }

    /** A blow with whatever the player holds, as strong as it would be against a mob: one at most in half a second, weaker the sooner after the last. */
    public static void onStrike(PlayerInteractEvent.LeftClickBlock e) {
        if (e.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START || !(e.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) return;
        TurretBaseBlockEntity base = at(level, e.getPos());
        if (base == null || !player.canReach(e.getPos(), 1.5) || !mayHurt(level, base, player)) return;
        Long last = STRUCK.get(player);
        long now = level.getGameTime();
        if (last != null && now >= last && now - last < BLOW) return;
        STRUCK.put(player, now);
        ItemStack held = player.getMainHandItem();
        float ready = player.getAttackStrengthScale(0.5f);
        double amount = player.getAttributeValue(Attributes.ATTACK_DAMAGE) * (0.2 + ready * ready * 0.8) + EnchantmentHelper.getDamageBonus(held, MobType.UNDEFINED) * ready;
        Vec3 eye = player.getEyePosition(), at = Vec3.atCenterOf(e.getPos());
        player.resetAttackStrengthTicker();
        base.health().hit(level, amount, at, at.subtract(eye), false);
    }
}
