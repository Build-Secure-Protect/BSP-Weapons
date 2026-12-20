package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The ball an EMP weapon throws (D377): it flies as the lance does, straight and without drop, at its class's own
 * speed, and where it meets a living thing or a block it bursts ({@link EmpBurst}) and is gone. At the end of its
 * Range it fades without bursting, as every shot does. It pierces nothing, throws nobody and does no block damage; a block it meets is told of the hit first, as of any shot (D512).
 */
public class PulseEntity extends LaserBoltEntity implements net.minecraftforge.entity.IEntityAdditionalSpawnData {
    private double burst = 3;
    private int disruptTicks = 60;
    private double drain;
    /** Whether somebody fired it. A ball that was fired and whose shooter has since gone acts on no machine: nobody is there to be asked (as a slug damages no block then). */
    private boolean fired;
    /** The shooter as they were when they fired it: one who has died and come back, or left and rejoined, is another entity and is gone (D482). */
    @javax.annotation.Nullable
    private net.minecraft.world.entity.Entity firedBy;
    private boolean spent;

    public PulseEntity(EntityType<? extends PulseEntity> type, Level level) {
        super(type, level);
    }

    public PulseEntity(Level level, LivingEntity shooter, double damage, double range, int colour, double burst, int disruptTicks) {
        super(ModEntities.EMP_PULSE.get(), level, shooter, damage, 0, range, colour);
        this.burst = Math.max(0, burst);
        this.disruptTicks = Math.max(0, disruptTicks);
        this.fired = true;
        this.firedBy = shooter;
    }

    /** Its shooter, if they are still the one who fired it, alive and in this world (D482); otherwise null and the burst is nobody's. */
    @javax.annotation.Nullable
    public LivingEntity shooter() {
        net.minecraft.world.entity.Entity owner = getOwner();
        return fired && owner != null && owner == firedBy && owner instanceof LivingEntity l && l.isAlive() && l.level() == level() ? l : null;
    }

    /**
     * Whether the machines in its burst are acted on: always for a ball nobody fired, and for one that was only while its
     * shooter is still there (see {@link #shooter()}); even then a shooter who is no player acts on none (D494, in
     * {@code EmpMachines.burst}).
     */
    public boolean actsOnMachines() {
        return !fired || shooter() != null;
    }

    /** Drawn from as far as it can fly: the game would stop drawing so small a thing at twenty-five blocks. */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double far = 128 * getViewScale();
        return distance < far * far;
    }

    /** The share of the energy in what a living thing holds and wears that the burst destroys (D380). */
    public PulseEntity drain(double share) {
        this.drain = Double.isNaN(share) ? 0 : Math.max(0, Math.min(1, share));
        return this;
    }

    public double drain() {
        return drain;
    }

    public double burst() {
        return burst;
    }

    public int disruptTicks() {
        return disruptTicks;
    }

    private void burstAt(Vec3 at) {
        if (level() instanceof ServerLevel sl) {
            LivingEntity shooter = shooter(); // gone (died, left, another world): the burst is nobody's (D482)
            com.mrgregles.bsp_weapons.network.HitPacket.mark(shooter, EmpBurst.detonate(sl, at, burst, shooter, damage(), disruptTicks, drain), colour()); // the shooter's marker (D599)
            if (actsOnMachines()) com.mrgregles.bsp_weapons.machine.EmpMachines.burst(sl, at, burst, shooter); // the machines in it stop and lose their energy (D398)
            level().playSound(null, at.x, at.y, at.z, com.mrgregles.bsp_weapons.registry.ModSounds.EMP_BURST.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 2f, 1f); // D481: as the grenade's
            level().broadcastEntityEvent(this, (byte) 3);
            discard();
        }
    }

    /** A ball bursts where it meets something, which is its look there: no sparks. */
    @Override
    protected boolean sparks() {
        return false;
    }

    /** In flight: arcs jumping off the ball. The client only. */
    @Override
    protected void trail(Vec3 move) {
        if (random.nextInt(2) == 0) {
            level().addParticle(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.2, getZ(), (random.nextDouble() - 0.5) * 0.6, (random.nextDouble() - 0.5) * 0.6, (random.nextDouble() - 0.5) * 0.6);
        }
    }

    /** The burst: a shell of motes out to its reach and a ring on the level of the burst. The client only. */
    @Override
    public void handleEntityEvent(byte id) {
        if (id != 3) {
            super.handleEntityEvent(id);
            return;
        }
        var mote = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.49f, 1f, 0.9f), 1.2f);
        double r = Math.max(0.5, burst);
        for (int i = 0; i < 90; i++) { // points spread evenly over a sphere
            double y = 1 - 2 * (i + 0.5) / 90, ring = Math.sqrt(1 - y * y), a = i * 2.399963;
            double dx = Math.cos(a) * ring, dz = Math.sin(a) * ring;
            level().addParticle(mote, true, getX() + dx * r, getY() + y * r, getZ() + dz * r, 0, 0, 0);
            if (i % 3 == 0) level().addParticle(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, getX() + dx * 0.4, getY() + y * 0.4, getZ() + dz * 0.4, dx * 0.9, y * 0.9, dz * 0.9);
        }
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI * 2 / 48;
            level().addParticle(mote, true, getX() + Math.cos(a) * r, getY(), getZ() + Math.sin(a) * r, 0, 0, 0);
        }
    }

    @Override
    public void writeSpawnData(net.minecraft.network.FriendlyByteBuf buf) {
        buf.writeFloat((float) burst);
    }

    @Override
    public void readSpawnData(net.minecraft.network.FriendlyByteBuf buf) {
        float b = buf.readFloat();
        burst = Float.isNaN(b) ? 3 : Math.max(0, Math.min(com.mrgregles.bsp_weapons.parts.Pattern.Pulse.MAX_BURST, b));
    }

    /** Where the ball met the thing: where its path enters the thing's box, or the ball's own place when it is already inside. */
    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (hit.getEntity() instanceof ArcGrenadeEntity grenade) grenade.struckBy(this); // D458: set off where it lies, as well as the ball bursting
        if (hit.getEntity() instanceof RocketEntity rocket) rocket.struckBy(this); // D547: a rocket in flight too
        Vec3 from = position();
        burstAt(hit.getEntity().getBoundingBox().inflate(0.3).clip(from, from.add(getDeltaMovement())).orElse(from));
    }

    /** A ball flies for a second or two. One read back from a save has outlived its shot and fades. */
    @Override
    public void tick() {
        if (spent && !level().isClientSide) {
            discard();
            return;
        }
        super.tick();
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        // the block is told it was hit before the ball bursts, as the game tells it of any projectile and as the lance does (D512): a Range Target reads it, a bell rings
        net.minecraft.world.level.block.state.BlockState state = level().getBlockState(hit.getBlockPos());
        state.onProjectileHit(level(), state, hit, this);
        burstAt(hit.getLocation());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("Burst", burst);
        tag.putInt("Disrupt", disruptTicks);
        tag.putDouble("Drain", drain);
        tag.putBoolean("Fired", fired);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        double b = tag.getDouble("Burst");
        burst = Double.isNaN(b) ? 0 : Math.max(0, Math.min(com.mrgregles.bsp_weapons.parts.Pattern.Pulse.MAX_BURST, b));
        disruptTicks = Math.max(0, Math.min(Disruption.MAX_DISRUPT_TICKS, tag.getInt("Disrupt")));
        drain(tag.getDouble("Drain"));
        fired = !tag.contains("Fired") || tag.getBoolean("Fired"); // a saved ball that does not say is taken as fired
        spent = true;
    }
}
