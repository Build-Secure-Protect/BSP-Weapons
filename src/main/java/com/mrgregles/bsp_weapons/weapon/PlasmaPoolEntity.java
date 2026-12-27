package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The plasma a Plasma Grenade's burst leaves lying (D673, D688 to D691). It lies for eight seconds on every floor within the
 * burst's four blocks that the burst, once it had broken what it breaks, had a clear line to: a wall that still stands shelters
 * what is behind it. Whoever stands in it burns for a heart a second, whatever they wear, with no fire and no push; its thrower as
 * anyone else. Pools that overlap burn as one: a living thing is burnt by pools once a second at most, whosever they are, and the
 * burst itself counts as that second's.
 * <p>
 * Each burn is asked for anew: a player burns only where Region Guard's PvP lets the thrower hurt them then, and once the
 * thrower has gone (left, died, another world) it burns hostile creatures only, as nobody's. Plasma whose floor is dug away, is
 * built over by more than a carpet or is flooded lies there no longer, and none lies where a region allows no blast. It is never saved, so a reloaded chunk has none.
 */
public class PlasmaPoolEntity extends Entity implements IEntityAdditionalSpawnData {
    /** D673: eight seconds. */
    public static final int LASTS = 160;
    /** A heart (D673), at most once in this many ticks (D690). */
    public static final float DAMAGE = 2;
    public static final int EVERY = 20;
    /** How deep the plasma lies: feet this near above its floor stand in it. */
    public static final double DEPTH = 0.25;
    /** Ticks before one it could not hurt (another mod's say, creative, no PvP there) is tried again. */
    private static final int RETRY = 10;
    /** The most it burns in one tick, players first: a bounded cost. */
    private static final int MAX_TARGETS = 64;
    /** BSP-Core's plasma blue. */
    public static final DustParticleOptions MOTE = new DustParticleOptions(new org.joml.Vector3f(0.31f, 0.72f, 1f), 1.2f);
    /** When each living thing was last burnt by any pool, by the game's clock. The server's thread only. */
    private static final Map<LivingEntity, Long> BURNT = new WeakHashMap<>();

    /** A block's space with plasma lying in it, and the height of the floor it lies on. */
    public record Spot(BlockPos space, double floor) {
        AABB box() {
            return new AABB(space.getX(), floor - 0.05, space.getZ(), space.getX() + 1, floor + DEPTH, space.getZ() + 1);
        }
    }

    private List<Spot> spots = List.of();
    private AABB bounds = new AABB(0, 0, 0, 0, 0, 0);
    /** How far from the burst it lies, in blocks: a round pool, whose outer blocks' far corners are dry. */
    private double radius;
    private long ends;
    /** The thrower as they were at the burst, or null for a burst that was nobody's. */
    @Nullable
    private LivingEntity thrownBy;
    private final Map<LivingEntity, Long> refused = new HashMap<>();

    public PlasmaPoolEntity(EntityType<? extends PlasmaPoolEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /**
     * Leaves a pool where a burst at {@code at} reached a floor, or none where it reached none. {@code hurt} are those the burst
     * itself has just hurt: that counts as this second's burn. Returns the pool, or null.
     */
    @Nullable
    public static PlasmaPoolEntity spill(ServerLevel level, Vec3 at, double radius, Entity grenade, @Nullable LivingEntity thrower, Collection<? extends LivingEntity> hurt) {
        List<Spot> spots = floors(level, at, radius, grenade);
        if (spots.isEmpty()) return null;
        PlasmaPoolEntity pool = new PlasmaPoolEntity(ModEntities.PLASMA_POOL.get(), level);
        pool.setPos(at.x, at.y, at.z);
        pool.lay(spots, radius);
        pool.thrownBy = thrower;
        long now = level.getGameTime();
        pool.ends = now + LASTS;
        if (!level.addFreshEntity(pool)) return null;
        for (LivingEntity e : hurt) if (due(e, now)) BURNT.put(e, now);
        return pool;
    }

    private void lay(List<Spot> on, double radius) {
        this.radius = radius;
        spots = List.copyOf(on);
        AABB all = null;
        for (Spot s : spots) all = all == null ? s.box() : all.minmax(s.box());
        if (all != null) bounds = all;
    }

    /** How far from the burst it lies, in blocks. */
    public double radius() {
        return radius;
    }

    /** Where the plasma lies. */
    public List<Spot> spots() {
        return spots;
    }

    /**
     * The floors a burst at {@code at} leaves plasma on: every block's space with any of its width, halfway up, within {@code radius} that rests on a
     * floor (a block's flat top, a slab's or a carpet's), with no fluid in it, to which the burst has a clear line, and where Region
     * Guard lets a blast act. A crater's
     * floor counts: the burst broke the block above it.
     */
    public static List<Spot> floors(ServerLevel level, Vec3 at, double radius, Entity grenade) {
        List<Spot> out = new ArrayList<>();
        java.util.Set<Vec3> seen = new java.util.HashSet<>();
        int reach = (int) Math.ceil(radius);
        BlockPos centre = BlockPos.containing(at);
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            int x = centre.getX() + dx, z = centre.getZ() + dz;
            // the ground here and any the line may cross must be loaded: nothing is loaded for a pool
            if (!loaded(level, x, z) || !loaded(level, x, centre.getZ()) || !loaded(level, centre.getX(), z)) continue;
            for (int dy = -reach; dy <= reach; dy++) {
                BlockPos space = new BlockPos(x, centre.getY() + dy, z);
                if (level.isOutsideBuildHeight(space) || Math.hypot(flat(at, x, z, x + 1, z + 1), space.getY() + 0.5 - at.y) > radius) continue;
                double floor = floorIn(level, space);
                if (Double.isNaN(floor) || !RegionGuard.explosionAllowed(level, space) || !clear(level, at, space, floor, grenade)) continue;
                if (seen.add(new Vec3(x, floor, z))) out.add(new Spot(space, floor));
            }
        }
        return out;
    }

    /** How far, level, a point is from the nearest part of a box's width. */
    private static double flat(Vec3 from, double x0, double z0, double x1, double z1) {
        return Math.hypot(Math.max(0, Math.max(x0 - from.x, from.x - x1)), Math.max(0, Math.max(z0 - from.z, from.z - z1)));
    }

    private static boolean loaded(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)) != null;
    }

    /**
     * The height of the floor plasma in this block's space would lie on, or NaN where it would not lie: no floor, a full block, a
     * fluid. A thin block in the space (a ladder, a pane, an open door, a fence) leaves the floor under it as it is.
     */
    public static double floorIn(Level level, BlockPos space) {
        BlockState state = level.getBlockState(space);
        if (!state.getFluidState().isEmpty()) return Double.NaN;
        VoxelShape shape = state.getCollisionShape(level, space);
        if (covers(shape)) { // a slab, a carpet: on top of it, in the same space
            double top = shape.max(Direction.Axis.Y);
            return top < 1 ? space.getY() + top : Double.NaN;
        }
        BlockPos under = space.below();
        BlockState below = level.getBlockState(under);
        VoxelShape floor = below.getCollisionShape(level, under);
        if (!covers(floor)) return Double.NaN;
        double top = floor.max(Direction.Axis.Y);
        // nothing lies on a wall, nor on a slab that is under water
        return top > 1 || top < 1 && !below.getFluidState().isEmpty() ? Double.NaN : under.getY() + top;
    }

    /** Whether a block is a floor rather than a thin thing standing on one: from above it covers at least half its space. */
    private static boolean covers(VoxelShape shape) {
        if (shape.isEmpty()) return false;
        List<AABB> boxes = shape.toAabbs();
        int covered = 0;
        for (int i = 0; i < 64; i++) {
            double x = (i % 8 + 0.5) / 8, z = (i / 8 + 0.5) / 8;
            for (AABB b : boxes) if (x >= b.minX && x < b.maxX && z >= b.minZ && z < b.maxZ) {
                covered++;
                break;
            }
        }
        return covered >= 32;
    }

    /** Whether the plasma still lies there: its floor is where it was, or no more than a carpet higher. */
    private boolean lies(Spot s) {
        return Math.abs(floorIn(level(), s.space()) - s.floor()) < 0.1;
    }

    /** Whether the burst has a clear line to the space over this floor: to its middle, or to any of four points about it. */
    private static boolean clear(ServerLevel level, Vec3 at, BlockPos space, double floor, Entity grenade) {
        double y = (Math.max(floor, space.getY()) + space.getY() + 1) / 2;
        for (double[] d : new double[][]{{0, 0}, {0.3, 0.3}, {0.3, -0.3}, {-0.3, 0.3}, {-0.3, -0.3}}) {
            Vec3 to = new Vec3(space.getX() + 0.5 + d[0], y, space.getZ() + 0.5 + d[1]);
            if (level.clip(new ClipContext(at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, grenade)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    /** Its thrower, if they are still the one who threw it, alive and in this world; otherwise null and it is nobody's. */
    @Nullable
    public LivingEntity thrower() {
        return thrownBy != null && thrownBy.isAlive() && !thrownBy.isRemoved() && thrownBy.level() == level() ? thrownBy : null;
    }

    private static boolean due(LivingEntity e, long now) {
        Long last = BURNT.get(e);
        return last == null || now - last >= EVERY || last > now;
    }

    /** Whether this living thing stands in the plasma, where it still lies. */
    public boolean standsIn(LivingEntity e) {
        AABB body = e.getBoundingBox();
        if (flat(position(), body.minX, body.minZ, body.maxX, body.maxZ) > radius) return false;
        for (Spot s : spots) if (s.box().intersects(body) && lies(s)) return true;
        return false;
    }

    @Override
    public void tick() {
        if (level().isClientSide) {
            motes();
            return;
        }
        long now = level().getGameTime();
        if (now > ends || spots.isEmpty()) {
            discard();
            return;
        }
        ServerLevel level = (ServerLevel) level();
        List<LivingEntity> in = level.getEntitiesOfClass(LivingEntity.class, bounds, e -> e.isAlive() && !e.isSpectator()
                && due(e, now) && now >= refused.getOrDefault(e, 0L) && standsIn(e));
        if (in.isEmpty()) return;
        in.sort(Comparator.comparingInt(e -> e instanceof Player ? 0 : 1)); // the most it burns never runs out on creatures before it reaches a player
        LivingEntity thrower = thrower();
        for (LivingEntity target : in.subList(0, Math.min(MAX_TARGETS, in.size()))) {
            if (burns(level, target, thrower)) BURNT.put(target, now);
            else refused.put(target, now + RETRY);
        }
    }

    private boolean burns(ServerLevel level, LivingEntity target, @Nullable LivingEntity thrower) {
        if (target instanceof Player && target != thrower && (!(thrower instanceof Player attacker)
                || !RegionGuard.pvpAllowed(level, attacker.blockPosition(), target.blockPosition(), attacker))) return false;
        if (!RegionGuard.explosionAllowed(level, target.blockPosition())) return false; // where a region spares them the burst, it spares them this
        if (thrower == null && !(target instanceof Enemy)) return false; // nobody's: hostile creatures only, nothing anyone protects
        if (target instanceof com.mrgregles.bsp_weapons.dummy.TestDummyEntity dummy) dummy.expectUnarmoured(DAMAGE);
        return Damage.burn(target, Damage.pool(level, this, thrower), DAMAGE);
    }

    /** Blue motes rising off it. The client only. */
    private void motes() {
        if (spots.isEmpty()) return;
        for (int i = 0; i <= spots.size() / 6; i++) {
            Spot s = spots.get(random.nextInt(spots.size()));
            double x = s.space().getX() + random.nextDouble(), z = s.space().getZ() + random.nextDouble();
            if (Math.hypot(x - getX(), z - getZ()) <= radius && lies(s))
                level().addParticle(MOTE, true, x, s.floor() + 0.05 + random.nextDouble() * 0.1, z, 0, 0.02, 0);
        }
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buf) {
        buf.writeFloat((float) radius);
        buf.writeCollection(spots, (b, s) -> {
            b.writeBlockPos(s.space());
            b.writeDouble(s.floor());
        });
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buf) {
        float reach = buf.readFloat();
        lay(buf.readList(b -> new Spot(b.readBlockPos(), b.readDouble())), Float.isFinite(reach) ? reach : 0);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return bounds;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    /** Nothing puts it out, moves it or takes it along. */
    @Override
    public boolean ignoreExplosion() {
        return true;
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
