package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.compat.RegionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Siege Launcher's blast (D522 to D528, D515), set off where its rocket bursts, and a Plasma Grenade's (D672 to D676). It is put to the game and every mod as
 * an explosion first: one stopped where it goes off (Region Guard's {@code other-explosion}) does nothing at all, and what
 * the others take out of it (Region Guard's regions, BSP-Core's Fortify and frozen ground) it leaves alone.
 * <ul>
 * <li>Every living thing within its radius is hurt as its shooter's blast: whole within a block of the burst, falling to a
 * quarter at the edge; the shooter takes half. A player other than the shooter is hurt only where Region Guard's PvP lets
 * the shooter, as for every shot; an armour stand only where the shooter may break blocks; with nobody behind the blast,
 * hostile creatures only. Each one hurt is thrown away from the burst, 3.5 blocks near it to 1 at the edge.</li>
 * <li>Every block within its radius of blast resistance up to 6 breaks, as the shooter's, asked of Region Guard's
 * {@code block-break}, the world's spawn protection and border, and every mod's answer to a block-break event; each one
 * drops all it would from an explosion, without an explosion's loss. Harder blocks take its Block damage, with the same
 * fall to the edge, which adds up as a slug's does, the nearest {@link #MAX_CRACKED} of them. A block that holds things (any
 * with a block entity: chests, machines) is never broken by it, but is cracked as far as its last crack. Never a totem, a
 * {@code shot_proof} block, an unbreakable one, a fluid, anything with no player behind the blast, or anything at all
 * while the server's {@code blockDamage} switch is off.</li>
 * <li>A Range Target within its radius reads what it would deal there.</li>
 * </ul>
 * Nothing is set alight and nothing set off (D514): TNT breaks and drops. Ground that is not loaded is left as it is.
 */
public final class Blast {
    /** The blast resistance of the hardest block one blast breaks outright (D526): stone and cobblestone have 6. */
    public static final double BREAKS_UP_TO = 6;
    /** The share of the hit at the edge of the blast (D523), and the share its own shooter takes (D524). */
    public static final double EDGE_SHARE = 0.25, SHOOTER_SHARE = 0.5;
    /** The blocks a hit throws near the burst and at the edge (D525, D541). */
    public static final double THROW_NEAR = 3.5, THROW_EDGE = 1;
    /** The most living things one blast hurts, the nearest first, so a blast into a crowd has a bounded cost. */
    public static final int MAX_TARGETS = 64;
    /** The most harder blocks (and blocks that hold things) one blast cracks, the nearest first: a bounded cost, and a bounded share of the block-damage store. */
    public static final int MAX_CRACKED = 128;

    /** What a blast did: the living things hurt, the blocks broken, the blocks damaged; {@code stopped} when it was stopped before it went off. */
    public record Result(List<LivingEntity> hurt, List<BlockPos> broken, List<BlockPos> damaged, boolean stopped) {
        static Result none(boolean stopped) {
            return new Result(List.of(), List.of(), List.of(), stopped);
        }
    }

    private static boolean underWay;

    /** Whether every mod is being told of one of these blasts just now. */
    public static boolean underWay() {
        return underWay;
    }

    private Blast() {
    }

    /** The share of the blast's hit at {@code distance} from the burst, for a blast of {@code radius}: whole within a block, a quarter at the edge. */
    public static double share(double distance, double radius) {
        return between(1, EDGE_SHARE, distance, radius);
    }

    /** The blocks a hit throws at {@code distance} from the burst: 3.5 within a block, 1 at the edge. */
    public static double thrown(double distance, double radius) {
        return between(THROW_NEAR, THROW_EDGE, distance, radius);
    }

    private static double between(double near, double edge, double distance, double radius) {
        if (!(radius > 1) || !(distance > 1)) return near;
        return near + (edge - near) * Math.min(1, (distance - 1) / (radius - 1));
    }

    /**
     * Sets the blast off at {@code at}. {@code rocket} is what went off (the explosion's cause, and the hit's direct
     * source), {@code shooter} the one whose blast it is, or null for a blast nobody's; {@code damage} and {@code blockDamage}
     * are its figures at the burst.
     */
    public static Result detonate(ServerLevel level, Vec3 at, double radius, @Nullable Entity rocket, @Nullable LivingEntity shooter, double damage, double blockDamage) {
        return detonate(level, at, radius, rocket, shooter, damage, blockDamage, Damage.BLAST);
    }

    /** The same, its hits dealt as this kind of damage. */
    public static Result detonate(ServerLevel level, Vec3 at, double radius, @Nullable Entity rocket, @Nullable LivingEntity shooter, double damage, double blockDamage,
                                  net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> type) {
        return detonate(level, at, radius, rocket, shooter, damage, blockDamage, type, com.mrgregles.bsp_weapons.turret.TurretFire.PLAIN);
    }

    /** The same, set off by a turret's shell: {@code fire} says whom it spares, and whether the turret fired it by itself. */
    public static Result detonate(ServerLevel level, Vec3 at, double radius, @Nullable Entity rocket, @Nullable LivingEntity shooter, double damage, double blockDamage,
                                  net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> type, com.mrgregles.bsp_weapons.turret.TurretFire fire) {
        if (!(radius > 0) || Double.isNaN(damage) || Double.isNaN(blockDamage)) return Result.none(false);
        double r = Math.min(com.mrgregles.bsp_weapons.parts.Pattern.Blast.MAX_RADIUS, radius);
        // it breaks blocks, and every mod is told so, though the game's own explosion code never runs for it
        Explosion explosion = new Explosion(level, rocket, at.x, at.y, at.z, (float) r, false, Explosion.BlockInteraction.DESTROY);
        if (ForgeEventFactory.onExplosionStart(level, explosion)) return Result.none(true); // a region where such blasts are forbidden is spared whole
        // the blocks it reaches: within the radius of the burst, in ground that is loaded, neither air nor a fluid
        List<BlockPos> reached = explosion.getToBlow();
        List<BlockPos> targets = new ArrayList<>();
        int reach = (int) Math.ceil(r);
        BlockPos centre = BlockPos.containing(at);
        LevelChunk chunk = null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            pos.set(centre.getX() + dx, centre.getY(), centre.getZ() + dz);
            int cx = SectionPos.blockToSectionCoord(pos.getX()), cz = SectionPos.blockToSectionCoord(pos.getZ());
            if (chunk == null || chunk.getPos().x != cx || chunk.getPos().z != cz) chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            for (int dy = -reach; dy <= reach; dy++) {
                pos.setY(centre.getY() + dy);
                if (level.isOutsideBuildHeight(pos) || Vec3.atCenterOf(pos).distanceTo(at) > r) continue;
                BlockState state = chunk.getBlockState(pos);
                if (state.isAir() || state.getBlock() instanceof LiquidBlock) continue;
                reached.add(pos.immutable());
                if (chunk.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity) targets.add(pos.immutable());
            }
        }
        // the living things it reaches
        List<Entity> near = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
                e -> e.isAlive() && !e.isSpectator() && EmpBurst.distance(at, e) <= r));
        underWay = true; // what hears of explosions to hurt turrets leaves this one to the line below
        try {
            ForgeEventFactory.onExplosionDetonate(level, explosion, near, r * 2);
        } finally {
            underWay = false;
        } // every mod takes out what it protects
        level.gameEvent(rocket, GameEvent.EXPLODE, at); // heard as an explosion is, by sculk and wardens
        java.util.Set<BlockPos> left = new java.util.HashSet<>(reached);
        for (BlockPos t : targets) if (left.contains(t)) read(level, t, at, r, rocket, shooter, damage, blockDamage); // one a mod took out reads nothing
        // another's turret is hurt by it as by any weapon; one that fires by itself does so in its owner's name
        Entity by = !fire.alone() ? shooter : fire.whose() == null ? null : level.getPlayerByUUID(fire.whose());
        if (by != null) com.mrgregles.bsp_weapons.turret.TurretHits.blast(level, at, r, damage + blockDamage, by);
        List<LivingEntity> hurt = hurt(level, at, r, near, rocket, shooter, damage, type, fire);
        List<BlockPos> broken = new ArrayList<>(), damaged = new ArrayList<>();
        blocks(level, at, r, List.copyOf(reached), explosion, shooter, blockDamage, broken, damaged);
        return new Result(hurt, broken, damaged, false);
    }

    private static List<LivingEntity> hurt(ServerLevel level, Vec3 at, double r, List<Entity> near, @Nullable Entity rocket, @Nullable LivingEntity shooter, double damage,
                                           net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> type, com.mrgregles.bsp_weapons.turret.TurretFire fire) {
        boolean alone = fire.alone();
        List<LivingEntity> hurt = new ArrayList<>();
        List<LivingEntity> living = new ArrayList<>();
        for (Entity e : near) if (e instanceof LivingEntity l && l.isAlive()) living.add(l);
        // players first, then the nearest: the most it hurts never runs out on creatures before it reaches a player
        living.sort(Comparator.<LivingEntity>comparingInt(e -> e instanceof Player ? 0 : 1).thenComparingDouble(e -> EmpBurst.distance(at, e)));
        DamageSource source = alone ? Damage.aloneBlast(level, type, rocket) : Damage.blast(level, type, rocket, shooter);
        int tried = 0;
        for (LivingEntity target : living) {
            if (hurt.size() >= MAX_TARGETS || ++tried > MAX_TARGETS * 4) break;
            if (target != shooter && fire.spares().test(target)) continue;
            if (!alone && target instanceof Player && target != shooter && (!(shooter instanceof Player attacker)
                    || !RegionGuard.pvpAllowed(level, attacker.blockPosition(), target.blockPosition(), attacker))) continue;
            if (!alone && shooter == null && !(target instanceof net.minecraft.world.entity.monster.Enemy)) continue; // nobody behind it: hostile creatures only, nothing anyone protects
            // an armour stand is broken by any explosion, asked of nobody: it is broken only where its shooter may break blocks
            if (target instanceof net.minecraft.world.entity.decoration.ArmorStand && (alone || !BlockDamage.allowed(level, target.blockPosition(), shooter))) continue;
            double d = EmpBurst.distance(at, target);
            double amount = damage * share(d, r) * (target == shooter ? SHOOTER_SHARE : 1);
            if (!(amount > 0)) continue;
            if (target instanceof com.mrgregles.bsp_weapons.dummy.TestDummyEntity dummy) dummy.expectUnarmoured(amount);
            if (!Damage.hurtWithoutPush(target, source, (float) amount)) continue; // refused: invulnerable, in creative, or another mod said no
            hurt.add(target);
            if (target.isAlive()) fling(target, at, thrown(d, r));
        }
        return hurt;
    }

    /**
     * Throws a living thing about {@code blocks} away from the burst over open ground, through the game's knockback, so its
     * knockback resistance counts; Blast Protection damps it as it damps any explosion's push.
     */
    private static void fling(LivingEntity target, Vec3 at, double blocks) {
        double strength = net.minecraft.world.item.enchantment.ProtectionEnchantment.getExplosionKnockbackAfterDampener(target, strengthFor(blocks));
        if (!(strength > 0)) return;
        Vec3 away = target.getBoundingBox().getCenter().subtract(at);
        double flat = Math.sqrt(away.x * away.x + away.z * away.z);
        if (flat > 1e-6) {
            target.knockback(strength, -away.x / flat, -away.z / flat);
        } else { // straight over or under the burst: up only, as high as the same push would lift it, as far as its knockback resistance lets it
            double give = 1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            if (give > 0) target.setDeltaMovement(target.getDeltaMovement().add(0, Math.min(0.4, strength) * give, 0));
        }
        target.hurtMarked = true; // a player's own client is told
    }

    /**
     * The knockback strength that throws a creature standing on ordinary ground (friction 0.6) about {@code blocks} along
     * it: the game lifts a creature it knocks back, so it flies most of the way and slides the rest. Found by stepping the
     * game's own motion (gravity, drag, friction) for a trial strength and halving the range of strengths.
     */
    public static double strengthFor(double blocks) {
        if (!(blocks > 0)) return 0;
        double lo = 0, hi = 4;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            if (throwDistance(mid) < blocks) lo = mid;
            else hi = mid;
        }
        return (lo + hi) / 2;
    }

    /** How far a knockback of {@code strength} throws a creature at rest on ordinary ground, by the game's own motion. */
    public static double throwDistance(double strength) {
        double vx = strength, vy = Math.min(0.4, -0.0784 / 2 + strength), x = 0, y = 0;
        boolean onGround = true;
        for (int tick = 0; tick < 200; tick++) {
            double friction = onGround ? 0.6 * 0.91 : 0.91;
            x += vx;
            y += vy;
            if (y <= 0) {
                y = 0;
                vy = 0;
                onGround = true;
            } else {
                onGround = false;
            }
            vy = (vy - 0.08) * 0.98;
            vx *= friction;
            if (Math.abs(vx) < 0.003) vx = 0;
            if (vx == 0 && onGround) break;
        }
        return x;
    }

    private static void blocks(ServerLevel level, Vec3 at, double r, List<BlockPos> reached, Explosion explosion, @Nullable LivingEntity shooter,
                               double blockDamage, List<BlockPos> broken, List<BlockPos> damaged) {
        if (!(shooter instanceof ServerPlayer breaker)) return; // a blast with no player behind it breaks and damages nothing
        if (!BlockDamage.enabled()) return; // the server's switch for every weapon's effect on blocks
        long now = level.getGameTime();
        List<BlockPos> harder = new ArrayList<>();
        List<ItemStack> drops = new ArrayList<>();
        List<BlockPos> dropAt = new ArrayList<>();
        for (BlockPos pos : reached) {
            if (level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) == null) continue; // a mod added ground not loaded
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getBlock() instanceof LiquidBlock) continue; // gone already: the other half of a door
            boolean holds = level.getBlockEntity(pos) != null;
            if (!holds && state.getExplosionResistance(level, pos, explosion) <= BREAKS_UP_TO) {
                if (BlockDamage.proof(state, level, pos) || !BlockDamage.allowed(level, pos, breaker)) continue;
                if (BlockDamage.kept(level, pos, state, breaker)) continue; // another mod protects it
                for (ItemStack stack : Block.getDrops(state, level, pos, null, breaker, ItemStack.EMPTY)) merge(drops, dropAt, stack, pos); // as an explosion drops it, nothing lost
                state.spawnAfterBreak(level, pos, ItemStack.EMPTY, true);
                level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL); // a waterlogged block leaves its water
                level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(breaker, state));
                BlockDamage.gone(level, pos); // any cracks a slug left go with it
                broken.add(pos);
            } else if (!BlockDamage.proof(state, level, pos) && BlockDamage.allowed(level, pos, breaker)) { // only blocks it may crack count towards its most
                harder.add(pos);
            }
        }
        // the harder blocks and those that hold things: the nearest first, no more than the most
        harder.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(at)));
        for (int i = 0; i < Math.min(MAX_CRACKED, harder.size()); i++) {
            BlockPos pos = harder.get(i);
            double amount = blockDamage * share(Vec3.atCenterOf(pos).distanceTo(at), r);
            if (BlockDamage.hit(level, pos, amount, breaker, now, level.getBlockEntity(pos) == null) != BlockDamage.Outcome.NONE) damaged.add(pos);
        }
        for (int i = 0; i < drops.size(); i++) Block.popResource(level, dropAt.get(i), drops.get(i));
    }

    /** Adds a drop to the blast's, merged into a stack of the same where there is room, as an explosion's are: a few stacks, not a stack a block. */
    private static void merge(List<ItemStack> drops, List<BlockPos> dropAt, ItemStack stack, BlockPos pos) {
        if (stack.isEmpty()) return;
        for (ItemStack held : drops) {
            if (stack.isEmpty()) return;
            if (ItemEntity.areMergable(held, stack)) {
                int move = Math.min(stack.getCount(), held.getMaxStackSize() - held.getCount());
                held.grow(move);
                stack.shrink(move);
            }
        }
        if (!stack.isEmpty()) {
            drops.add(stack.copy());
            dropAt.add(pos);
        }
    }

    /** A Range Target in the blast reads what the blast deals where it stands, on its face towards the burst. */
    private static void read(ServerLevel level, BlockPos pos, Vec3 at, double r, @Nullable Entity rocket, @Nullable LivingEntity shooter, double damage, double blockDamage) {
        if (!(level.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity target)) return;
        AABB box = new AABB(pos);
        Vec3 nearest = new Vec3(Math.max(box.minX, Math.min(box.maxX, at.x)), Math.max(box.minY, Math.min(box.maxY, at.y)), Math.max(box.minZ, Math.min(box.maxZ, at.z)));
        double d = nearest.distanceTo(at);
        Vec3 towards = at.subtract(box.getCenter());
        Direction face = Direction.getNearest(towards.x, towards.y, towards.z);
        double block = !BlockDamage.enabled() ? 0 : blockDamage * share(d, r) * (shooter instanceof ServerPlayer player ? BlockDamage.miningShare(level, pos, level.getBlockState(pos), player) : 1);
        target.blasted((float) (damage * share(d, r)), (float) block, nearest, face, shooter, rocket);
    }
}
