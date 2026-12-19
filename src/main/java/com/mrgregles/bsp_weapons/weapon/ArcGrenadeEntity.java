package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * A thrown Arc Grenade (D454, D455, D458, D459): it flies under the game's own throwable physics, bounces off blocks up to three
 * times losing speed each time, then rolls to a stop on the ground; one that meets a living thing drops at its feet. Three
 * seconds after it left the hand it bursts as a Tier I pulse reaching four blocks ({@link EmpBurst} on living things,
 * {@link EmpMachines} on machines), the thrower's burst. Lying on the ground, any shot or blow sets it off at once, still the
 * thrower's. A grenade whose thrower has gone (left, died, another world) bursts as nobody's: on creatures but no player, and on no machine,
 * as the Arc Disruptor's ball does; one read back from a save (a reloaded chunk, a portal, `/summon`) fades without bursting.
 */
public class ArcGrenadeEntity extends ThrowableItemProjectile {
    /** D455: three seconds from the release. */
    public static final int FUSE_TICKS = 60;
    /** D454: bounces before it can only roll. */
    public static final int MAX_BOUNCES = 3;
    /** A bounce keeps this share of the speed into the surface and of the speed along it. */
    public static final double BOUNCE = 0.55, SLIDE = 0.35;
    /** Rolling keeps this share of its speed each tick; below the least bounce it does not bounce, below the rest speed it stops.
     *  Together: a level throw goes on about a fifth as far again after it first lands (a full throw lands at 20 blocks and stops at
     *  about 24), bouncing three times, and is still about a quarter of a second before its fuse ends. */
    public static final double ROLL = 0.45, LEAST_BOUNCE = 0.05, REST_SPEED = 0.02;
    /** D459: a standard Tier I pulse (D382) reaching four blocks. */
    public static final double DAMAGE = 2, DRAIN = 0.25, BURST = 4;
    public static final int DISRUPT_TICKS = 60;
    /** Whether it has met a block yet: from then on its ring is drawn. Sent to clients. */
    private static final EntityDataAccessor<Boolean> LANDED = SynchedEntityData.defineId(ArcGrenadeEntity.class, EntityDataSerializers.BOOLEAN);
    /** Whether it lies on the ground (rolling or still), not in the air between bounces: only then can it be struck or shot (D458). Sent to clients, so a player can aim a blow at it. */
    private static final EntityDataAccessor<Boolean> LYING = SynchedEntityData.defineId(ArcGrenadeEntity.class, EntityDataSerializers.BOOLEAN);
    /** The game time it left the hand: the clients' clock for its blinking and beeps, whenever they began to see it. */
    private static final EntityDataAccessor<Long> THROWN_AT = SynchedEntityData.defineId(ArcGrenadeEntity.class, EntityDataSerializers.LONG);

    private int bounces;
    /** Where it first met a block, or null while it has not: the point a throw's distance is measured to. The server only. */
    @Nullable
    private Vec3 firstLanding;
    /** Whether somebody threw it; one summoned by a command acts on machines as nobody's. */
    private boolean thrown;
    /** The thrower as they were when they threw it: one who has died and come back, or left and rejoined, is another entity and is gone. */
    @Nullable
    private Entity thrownBy;
    private boolean spent, bursting;
    /** The block it last told of a hit: a block hears of it once, not at every bounce and every tick of rolling. */
    @Nullable
    private net.minecraft.core.BlockPos told;
    /** The speed a bounce gives it, put on after this tick's move so the bounce does not carry it into a block unchecked. */
    @Nullable
    private Vec3 afterBounce;

    /** D456: the blinking, the glow, the ring and the beeps are for those within sixteen blocks; the grenade itself is drawn to forty-eight. */
    public static final double WARNING_RANGE = 16, DRAWN_RANGE = 48;

    /** Whether its lights are on this many seconds after the release (D469): two blinks a second at first, eight at the end of the fuse. */
    public static boolean blinkOn(double seconds) {
        double ph = 2 * seconds + seconds * seconds;
        return seconds >= 0 && ph - Math.floor(ph) < 0.5;
    }

    /** How far the ball has turned, in turns (D473): a quarter turn a second while carried; thrown, from half a turn a second to two over the fuse. */
    public static double ballTurns(double seconds, boolean burning) {
        if (!burning) return seconds * 0.25;
        double t = Math.min(seconds, FUSE_TICKS / 20.0), late = Math.max(0, seconds - FUSE_TICKS / 20.0);
        return 0.5 * t + 0.25 * t * t + 2 * late;
    }

    public ArcGrenadeEntity(EntityType<? extends ArcGrenadeEntity> type, Level level) {
        super(type, level);
    }

    public ArcGrenadeEntity(Level level, LivingEntity thrower) {
        super(ModEntities.ARC_GRENADE.get(), thrower, level);
        this.thrown = true;
        this.thrownBy = thrower;
        entityData.set(THROWN_AT, level.getGameTime());
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LANDED, false);
        entityData.define(LYING, false);
        entityData.define(THROWN_AT, 0L);
    }

    /** Seconds since it left the hand, by the game's clock, so a client that began to see it late blinks in step with its fuse. */
    public double seconds(float partial) {
        long at = entityData.get(THROWN_AT);
        return at <= 0 ? (tickCount + partial) / 20.0 : Math.max(0, level().getGameTime() - at + partial) / 20.0;
    }

    public boolean lying() {
        return entityData.get(LYING);
    }

    /** Its thrower, if they are still the one who threw it, alive and in this world; otherwise null and the burst is nobody's. */
    @Nullable
    public LivingEntity thrower() {
        Entity owner = getOwner();
        return thrown && owner != null && owner == thrownBy && owner instanceof LivingEntity l && l.isAlive() && l.level() == level() ? l : null;
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ARC_GRENADE.get();
    }

    public boolean landed() {
        return entityData.get(LANDED);
    }

    public int bounces() {
        return bounces;
    }

    @Nullable
    public Vec3 firstLanding() {
        return firstLanding;
    }

    /** Whether it lies still. */
    public boolean resting() {
        return isNoGravity() && getDeltaMovement().lengthSqr() == 0;
    }

    /**
     * Whether the machines in its burst are acted on: always for one nobody threw, and for one that was only while its
     * thrower is still there (see {@link #thrower()}); even then a thrower who is no player acts on none (D494, in
     * {@code EmpMachines.burst}).
     */
    public boolean actsOnMachines() {
        return !thrown || thrower() != null;
    }

    /** Drawn from further off than so small a thing would be by the game's own rule. */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double far = DRAWN_RANGE * getViewScale();
        return distance < far * far;
    }

    /** Once it has landed its ring of four blocks is drawn round it, so it is drawn whenever any of the ring may be seen. */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        return landed() ? getBoundingBox().inflate(BURST + 0.2, 0.5, BURST + 0.2) : super.getBoundingBoxForCulling();
    }

    @Override
    public void tick() {
        if (level().isClientSide) {
            double now = seconds(0);
            if (blinkOn(now) && !blinkOn(now - 0.05) && now < FUSE_TICKS / 20.0) {
                // a beep as each blink lights, higher as the fuse runs; the game's own range for a sound at this volume is sixteen blocks
                float pitch = (float) (0.8 + 0.8 * Math.min(1, now * 20 / FUSE_TICKS));
                level().playLocalSound(getX(), getY(), getZ(), com.mrgregles.bsp_weapons.registry.ModSounds.GRENADE_BEEP.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1f, pitch, false);
            }
        } else {
            if (spent) { // read back from a save: its moment has passed
                discard();
                return;
            }
            if (entityData.get(THROWN_AT) <= 0) entityData.set(THROWN_AT, level().getGameTime() - tickCount);
            // its fuse is the game's clock: frozen in ground that stopped ticking, it does not wait there as a mine
            if (fuseTicks() > FUSE_TICKS + 20) {
                discard();
                return;
            }
            boolean nothingUnder = level().noCollision(this, getBoundingBox().move(0, -0.05, 0));
            // still with nothing under it any more (the block was broken), or moved by water or a piston, it falls again
            if (isNoGravity() && (getDeltaMovement().lengthSqr() > 1e-6 || nothingUnder)) setNoGravity(false);
            // rolled off a ledge or lifted: in the air it is no longer lying where it can be struck
            if (lying() && !isNoGravity() && nothingUnder) entityData.set(LYING, false);
        }
        super.tick();
        if (afterBounce != null) {
            setDeltaMovement(afterBounce);
            afterBounce = null;
        }
        if (!level().isClientSide && !isRemoved() && fuseTicks() >= FUSE_TICKS) burst();
    }

    /** D458: it cannot be picked up, so a fishing hook does not catch it to reel it in; a shot or a blow still sets it off. */
    public static void onProjectileImpact(net.minecraftforge.event.entity.ProjectileImpactEvent event) {
        if (event.getProjectile() instanceof net.minecraft.world.entity.projectile.FishingHook
                && event.getRayTraceResult() instanceof EntityHitResult hit && (hit.getEntity() instanceof ArcGrenadeEntity || hit.getEntity() instanceof RocketEntity)) event.setCanceled(true);
    }

    /** Ticks since it left the hand, by the game's clock. */
    public long fuseTicks() {
        long at = entityData.get(THROWN_AT);
        return at <= 0 ? tickCount : level().getGameTime() - at;
    }

    /** As the game does, but the landing is heard only when a block is told of it (see {@link #onHitBlock}). */
    @Override
    protected void onHit(net.minecraft.world.phys.HitResult result) {
        if (result instanceof BlockHitResult block) {
            net.minecraft.core.BlockPos before = told;
            onHitBlock(block);
            if (told != null && !told.equals(before)) level().gameEvent(net.minecraft.world.level.gameevent.GameEvent.PROJECTILE_LAND, told, net.minecraft.world.level.gameevent.GameEvent.Context.of(this, level().getBlockState(told)));
        } else {
            super.onHit(result);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        // a block hears of it once, not at every bounce and every tick of rolling (a bell, a target, a sensor); another block does
        if (!hit.getBlockPos().equals(told)) {
            super.onHitBlock(hit);
            told = hit.getBlockPos();
        }
        if (!level().isClientSide) {
            entityData.set(LANDED, true);
            if (firstLanding == null) firstLanding = hit.getLocation();
        }
        Direction face = hit.getDirection();
        Vec3 n = Vec3.atLowerCornerOf(face.getNormal()), v = getDeltaMovement();
        double into = v.dot(n);
        Vec3 along = v.subtract(n.scale(into));
        // where it stands: on a top face its foot touches the block; against a side or a ceiling its body stays out of it
        double off = face == Direction.UP ? 0.01 : face == Direction.DOWN ? getBbHeight() + 0.01 : getBbWidth() / 2 + 0.01;
        Vec3 at = hit.getLocation().add(n.scale(off));
        setPos(at.x, at.y, at.z);
        Vec3 next;
        boolean onGround = false;
        if (bounces < MAX_BOUNCES && -into * BOUNCE >= LEAST_BOUNCE) {
            bounces++;
            next = along.scale(SLIDE).subtract(n.scale(into * BOUNCE));
        } else if (face == Direction.UP) {
            onGround = true;
            next = new Vec3(along.x * ROLL, 0, along.z * ROLL);
            if (next.horizontalDistance() < REST_SPEED) {
                setDeltaMovement(Vec3.ZERO);
                setNoGravity(true);
                if (!level().isClientSide) entityData.set(LYING, true);
                return;
            }
        } else {
            next = along.scale(SLIDE); // spent against a wall or a ceiling: it slides off and drops
        }
        if (!level().isClientSide) entityData.set(LYING, onGround);
        // this tick it stays where it met the block; the new speed carries it from the next, where the game looks for blocks again
        setDeltaMovement(Vec3.ZERO);
        afterBounce = next;
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        // it does not hurt; it drops at their feet from where its path met them (the game would leave it where this tick began)
        if (!(hit.getEntity() instanceof LivingEntity)) return;
        Vec3 from = position(), to = from.add(getDeltaMovement());
        Vec3 met = hit.getEntity().getBoundingBox().inflate(0.3).clip(from, to).orElse(from);
        setPos(met.x, met.y, met.z);
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
    }

    /** Lying on the ground, rolling or still, it can be struck and shot (D458); in the air, before it lands or between bounces, it cannot. */
    @Override
    public boolean isPickable() {
        return lying() && !isRemoved();
    }

    /** It never catches fire (D514), as the shots do not: one through lava or fire comes out unlit, so it primes and lights nothing where it lands. */
    @Override
    public boolean fireImmune() {
        return true;
    }

    /** A shot or a blow on a grenade lying on the ground sets it off at once; harm with nobody and nothing behind it (fire, a fall) does not. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || !lying()) return false;
        if (source.getEntity() == null && source.getDirectEntity() == null) return false;
        burst();
        return true;
    }

    /** Set off by a shot of this mod's that met it (the lance, the slug, the ball): the same as a blow. */
    public void struckBy(@Nullable Entity shot) {
        if (!level().isClientSide && !isRemoved() && lying()) burst();
    }

    /** The burst, where it lies, as its thrower's: a Tier I pulse reaching four blocks. */
    public void burst() {
        if (!(level() instanceof ServerLevel sl) || isRemoved() || bursting) return;
        bursting = true; // something the burst sets off cannot set it off again
        Vec3 at = position().add(0, getBbHeight() / 2, 0);
        LivingEntity thrower = thrower(); // gone (died, left, another world): the burst is nobody's
        EmpBurst.detonate(sl, at, BURST, thrower, DAMAGE, DISRUPT_TICKS, DRAIN);
        if (actsOnMachines()) EmpMachines.burst(sl, at, BURST, thrower);
        level().playSound(null, at.x, at.y, at.z, com.mrgregles.bsp_weapons.registry.ModSounds.EMP_BURST.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 2f, 1f);
        level().broadcastEntityEvent(this, (byte) 3);
        discard();
    }

    /** The burst: a shell of motes out to its reach and a ring on the level of the burst, as the Arc Disruptor's. The client only. */
    @Override
    public void handleEntityEvent(byte id) {
        if (id != 3) {
            super.handleEntityEvent(id);
            return;
        }
        var mote = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.49f, 1f, 0.9f), 1.2f);
        double r = BURST, cy = getY() + getBbHeight() / 2;
        for (int i = 0; i < 90; i++) { // points spread evenly over a sphere
            double y = 1 - 2 * (i + 0.5) / 90, ring = Math.sqrt(1 - y * y), a = i * 2.399963;
            double dx = Math.cos(a) * ring, dz = Math.sin(a) * ring;
            level().addParticle(mote, true, getX() + dx * r, cy + y * r, getZ() + dz * r, 0, 0, 0);
            if (i % 3 == 0) level().addParticle(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, getX() + dx * 0.4, cy + y * 0.4, getZ() + dz * 0.4, dx * 0.9, y * 0.9, dz * 0.9);
        }
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI * 2 / 48;
            level().addParticle(mote, true, getX() + Math.cos(a) * r, cy, getZ() + Math.sin(a) * r, 0, 0, 0);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Thrown", thrown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        thrown = !tag.contains("Thrown") || tag.getBoolean("Thrown"); // a saved grenade that does not say is taken as thrown
        spent = true;
    }
}
