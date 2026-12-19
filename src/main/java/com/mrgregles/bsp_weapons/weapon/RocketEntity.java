package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * The Siege Launcher's Blast Rocket in flight (D520, D538, D547, D554): it flies at its Shot speed until it has gone its Range,
 * and bursts where it meets a block or a creature, or where its Range ends. Any shot, arrow or blow that meets it sets it off
 * where it is, as its shooter's. Like every shot of this mod it never catches fire (D514). It hurts nothing by its touch: what
 * it does is its blast's, which {@link #burst} sets off.
 */
public class RocketEntity extends LaserBoltEntity {
    /** The ticks after launch during which it cannot be struck, so its shooter's own blow does not set it off at the muzzle. */
    public static final int UNSTRUCK_TICKS = 4;
    private double radius;
    /** Its course: speed and way, kept through anything that would push it (D520); only steering changes it. */
    @Nullable
    private Vec3 course;
    /** Whether its shooter still guides it: true from launch until the first tick they do not hold the trigger (D520). The server only. */
    private boolean guided = true;
    /** The shooter's press of the trigger that fired it: a later press lets it go (D520). The server only. */
    private int press;
    /** Who fired it: the blast is theirs only while they are still that one, alive and in this world. The server only. */
    @Nullable
    private LivingEntity firedBy;
    /** What its blast did, or null before it burst. The server only. */
    @Nullable
    private Blast.Result blast;
    /** Where it burst, or null while it flies. The server only. */
    @Nullable
    private Vec3 burstAt;

    public RocketEntity(EntityType<? extends RocketEntity> type, Level level) {
        super(type, level);
    }

    public RocketEntity(Level level, LivingEntity shooter, double damage, double range, int colour, double radius) {
        super(ModEntities.BLAST_ROCKET.get(), level, shooter, damage, 0, range, colour);
        this.radius = Double.isNaN(radius) ? 0 : Math.max(0, Math.min(Pattern.Blast.MAX_RADIUS, radius));
        this.press = Steering.presses(shooter);
        this.firedBy = shooter;
    }

    /** The blocks its blast reaches. */
    public double radius() {
        return radius;
    }

    /** Where it burst, or null while it has not. */
    @Nullable
    public Vec3 burstAt() {
        return burstAt;
    }

    @Override
    public void fly(Vec3 velocity) {
        super.fly(velocity);
        course = velocity;
    }

    /** Its course, or null for one never launched. */
    @Nullable
    public Vec3 course() {
        return course;
    }

    /** Whether its shooter still guides it; once let go it flies straight on for good (D520). */
    public boolean guided() {
        return guided;
    }

    @Override
    public void tick() {
        if (!level().isClientSide && course != null) steer();
        if (course != null) setDeltaMovement(course); // nothing pushes it off its course: a hook, a blast, water
        super.tick();
    }

    /**
     * While its shooter holds the trigger, its course turns towards the point under their aim, at most 4° a tick (D520,
     * D537). The first tick they do not, are gone, or have pressed the trigger again, it is let go and flies straight on for good.
     */
    private void steer() {
        if (!guided) return;
        if (!(getOwner() instanceof LivingEntity shooter) || shooter.isRemoved() || shooter.level() != level() || !Steering.holding(shooter) || Steering.presses(shooter) != press) {
            guided = false;
            return;
        }
        Vec3 aim = Steering.aimPoint(shooter, range(), this);
        course = Steering.turn(course, aim.subtract(position()), Steering.MAX_TURN_DEGREES);
        Steering.steered(shooter, level().getGameTime());
    }

    /** It flies until it has gone its Range at its speed (D554), and a little more to cover the last part of a step. */
    @Override
    protected int maxTicks() {
        double speed = course == null ? 0 : course.length();
        return speed < 0.05 ? 20 * 10 : (int) Math.ceil(range() / speed) + 2;
    }

    /** Flying into ground the server is not running, it bursts where it is rather than fading. */
    @Override
    protected void leftRunningGround() {
        burst(position());
    }

    /** At the end of its Range it bursts where it is (D538). */
    @Override
    protected void ended() {
        burst(position());
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        Entity e = hit.getEntity();
        if (e instanceof ArcGrenadeEntity grenade) grenade.struckBy(this);
        if (e instanceof RocketEntity rocket) rocket.struckBy(this);
        Vec3 from = position();
        burst(e.getBoundingBox().inflate(0.3).clip(from, from.add(getDeltaMovement())).orElse(from));
    }

    /** The block is told it was hit, as the game tells it of any projectile, then the rocket bursts at the point it met. */
    @Override
    protected void onHitBlock(BlockHitResult hit) {
        BlockState state = level().getBlockState(hit.getBlockPos());
        state.onProjectileHit(level(), state, hit, this);
        burst(hit.getLocation());
    }

    /** It can be aimed at, shot and struck while it flies (D547), from a few ticks after launch. */
    @Override
    public boolean isPickable() {
        return !isRemoved() && tickCount > UNSTRUCK_TICKS;
    }

    /** A blow, an arrow or a shot sets it off; harm with nobody and nothing behind it does not. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || tickCount <= UNSTRUCK_TICKS) return false;
        if (source.getEntity() == null && source.getDirectEntity() == null) return false;
        burst(position());
        return true;
    }

    /** Set off by a shot of this mod's that met it: the same as a blow. */
    public void struckBy(@Nullable Entity shot) {
        if (!level().isClientSide && !isRemoved()) burst(position());
    }

    /** Its shooter, if they are still the one who fired it, alive and in this world; otherwise null, and its blast is nobody's. */
    @Nullable
    public LivingEntity shooter() {
        Entity owner = getOwner();
        return owner != null && owner == firedBy && firedBy.isAlive() && !firedBy.isRemoved() && firedBy.level() == level() ? firedBy : null;
    }

    /** What its blast did, or null while it has not burst. */
    @Nullable
    public Blast.Result blast() {
        return blast;
    }

    /** It bursts here, once, and its blast goes off as its shooter's (D522 to D528). */
    public void burst(Vec3 at) {
        if (level().isClientSide || isRemoved()) return;
        setPos(at.x, at.y, at.z);
        burstAt = at;
        level().broadcastEntityEvent(this, (byte) 3);
        discard();
        if (level() instanceof net.minecraft.server.level.ServerLevel sl) blast = Blast.detonate(sl, at, radius, this, shooter(), damage(), blockDamage());
    }

    /** Drawn as far as it can fly while its shooter guides it: the game would stop drawing so small a thing at nineteen blocks. */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double far = 128 * getViewScale();
        return distance < far * far;
    }

    /** A rocket is never written to disk: one in ground that stops running is gone. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
