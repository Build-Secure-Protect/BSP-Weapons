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
public class RocketEntity extends LaserBoltEntity implements net.minecraftforge.entity.IEntityAdditionalSpawnData {
    /** Whether its shooter still guides it, as the server says: its shooter's client draws the guide beam from it (D546). */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> GUIDED = net.minecraft.network.syncher.SynchedEntityData.defineId(RocketEntity.class, net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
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
    /** Its look (D545): the Cell's metal on its body, the Warhead's on its warhead, and which warhead (0 Standard, 1 Breacher, 2 Frag). Sent to clients as it appears. */
    private int bodyColour = 0x8C949F, headColour = 0x8C949F, warhead;
    /** Its shooter's entity id as a client knows it, or -1: whose guide beam it is (D546). */
    private int shooterId = -1;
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

    /** For a kind of its own that flies and bursts as a rocket does. */
    protected RocketEntity(EntityType<? extends RocketEntity> type, Level level, LivingEntity shooter, double damage, double range, int colour, double radius) {
        super(type, level, shooter, damage, 0, range, colour);
        this.radius = Double.isNaN(radius) ? 0 : Math.max(0, Math.min(Pattern.Blast.MAX_RADIUS, radius));
        this.firedBy = shooter;
    }

    /** The same, fired by nobody. */
    protected RocketEntity(EntityType<? extends RocketEntity> type, Level level, double damage, double range, int colour, double radius) {
        super(type, level, damage, 0, range, colour);
        this.radius = Double.isNaN(radius) ? 0 : Math.max(0, Math.min(Pattern.Blast.MAX_RADIUS, radius));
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

    /** Another course from here on. */
    protected void course(Vec3 way) {
        course = way;
    }

    /** Nobody guides it. */
    protected void letGo() {
        guided = false;
        entityData.set(GUIDED, false);
    }

    /** Its blast has gone off. */
    protected void burstAt(net.minecraft.server.level.ServerLevel level, Vec3 at, Blast.Result blast) {
    }

    /** Whether its shooter still guides it; once let go it flies straight on for good (D520). */
    public boolean guided() {
        return guided;
    }

    /** Whether its shooter still guides it, as a client is told. */
    public boolean guidedSeen() {
        return entityData.get(GUIDED);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(GUIDED, true);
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
            entityData.set(GUIDED, false);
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
        if (e instanceof ThrownGrenade grenade) grenade.struckBy(this);
        if (e instanceof RocketEntity rocket) rocket.struckBy(this);
        Vec3 from = position();
        burst(e.getBoundingBox().inflate(0.3).clip(from, from.add(getDeltaMovement())).orElse(from));
    }

    /**
     * A mod stopped it where it met something (a region keeping its paintings and item frames from the shooter, frozen ground):
     * it bursts there all the same (D596), and its blast is asked of every mod again as any explosion is, so what the mod keeps
     * stays kept. The mod may already have taken it out of the world, as Region Guard does: it bursts even so, once.
     */
    @Override
    protected void stoppedByMod(net.minecraft.world.phys.HitResult hit) {
        Vec3 from = position();
        Vec3 at = hit instanceof EntityHitResult e ? e.getEntity().getBoundingBox().inflate(0.3).clip(from, from.add(getDeltaMovement())).orElse(from) : hit.getLocation();
        burst(at, true);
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

    /** Gives it the look of the launcher that fired it: its Cell's metal, its Warhead's metal and which warhead. */
    public RocketEntity look(int body, int head, int warheadShape) {
        this.bodyColour = body;
        this.headColour = head;
        this.warhead = Math.max(0, Math.min(2, warheadShape));
        return this;
    }

    public int bodyColour() {
        return bodyColour;
    }

    public int headColour() {
        return headColour;
    }

    public int warhead() {
        return warhead;
    }

    /** The id of the one who fired it, as sent to a client; -1 for none. */
    public int shooterId() {
        return shooterId;
    }

    @Override
    public void writeSpawnData(net.minecraft.network.FriendlyByteBuf buf) {
        buf.writeInt(bodyColour);
        buf.writeInt(headColour);
        buf.writeByte(warhead);
        buf.writeFloat((float) radius);
        buf.writeFloat((float) range());
        Entity owner = getOwner();
        buf.writeInt(owner == null ? -1 : owner.getId());
    }

    @Override
    public void readSpawnData(net.minecraft.network.FriendlyByteBuf buf) {
        bodyColour = buf.readInt() & 0xFFFFFF;
        headColour = buf.readInt() & 0xFFFFFF;
        warhead = Math.max(0, Math.min(2, buf.readByte()));
        float r = buf.readFloat(), reach = buf.readFloat();
        radius = Float.isFinite(r) ? Math.max(0, Math.min(Pattern.Blast.MAX_RADIUS, r)) : 0;
        if (Float.isFinite(reach) && reach > 0) range(Math.min(1000, reach));
        shooterId = buf.readInt();
    }

    /** The ember at its tail and its trail of smoke (D545); the client only. */
    @Override
    protected void trail(Vec3 move) {
        if (move.lengthSqr() < 1e-9) return;
        Vec3 dir = move.normalize(), tail = new Vec3(xo, yo, zo).subtract(dir.scale(0.45)); // behind where it was drawn as the tick began
        level().addAlwaysVisibleParticle(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1f, 0.54f, 0.24f), 1.2f), tail.x, tail.y, tail.z, 0, 0, 0);
        level().addParticle(tickCount % 2 == 0 ? net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE : net.minecraft.core.particles.ParticleTypes.SMOKE,
                tail.x - dir.x * 0.2, tail.y - dir.y * 0.2, tail.z - dir.z * 0.2, -dir.x * 0.02, 0.01, -dir.z * 0.02);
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

    /**
     * It bursts here, once, and its blast goes off as its shooter's (D522 to D528); the players near are sent the blast's look
     * (D548). A blast stopped where it goes off, or none at all, shows only the ring of motes every shot ends with.
     */
    public void burst(Vec3 at) {
        burst(at, false);
    }

    /** Its blast, as its shooter's. */
    protected Blast.Result goOff(net.minecraft.server.level.ServerLevel level, Vec3 at) {
        return Blast.detonate(level, at, radius, this, shooter(), damage(), blockDamage());
    }

    /** What is heard where it bursts. */
    protected net.minecraftforge.registries.RegistryObject<net.minecraft.sounds.SoundEvent> boom() {
        return com.mrgregles.bsp_weapons.registry.ModSounds.BLAST_BOOM;
    }

    /** stopped: a mod stopped it and may have taken it out of the world already; it bursts all the same. */
    private void burst(Vec3 at, boolean stopped) {
        if (level().isClientSide || isRemoved() && !stopped || burstAt != null) return; // once: not again from anything its own blast sets off
        setPos(at.x, at.y, at.z);
        burstAt = at;
        if (level() instanceof net.minecraft.server.level.ServerLevel sl) {
            blast = goOff(sl, at);
            burstAt(sl, at, blast);
            com.mrgregles.bsp_weapons.network.HitPacket.mark(shooter(), blast.hurt(), colour()); // the shooter's marker (D599)
            // its look a little back along its course, off the face of whatever it met, so the onlookers' ground is found in front of it
            Vec3 seen = course == null || course.lengthSqr() < 1e-9 ? at : at.subtract(course.normalize().scale(0.1));
            if (radius > 0 && !blast.stopped()) {
                com.mrgregles.bsp_weapons.network.BlastPacket.send(sl, seen, radius, warhead);
                sl.playSound(null, at.x, at.y, at.z, boom().get(), net.minecraft.sounds.SoundSource.PLAYERS, 1, 1); // the boom, heard to 96 blocks (D549)
            }
            else if (!isRemoved()) level().broadcastEntityEvent(this, (byte) 3); // sent while it is still here to be told of
            else { // a mod has already taken it away, so no client is told of it: its ring of motes is sent by place instead
                int c = colour();
                sl.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f), 1f), at.x, at.y, at.z, 12, 0.25, 0.25, 0.25, 0);
            }
        }
        discard();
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
