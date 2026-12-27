package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * A thrown Arc Grenade (D454, D455, D458, D459), flying and lying as every {@link ThrownGrenade} does: it bursts as a Tier I
 * pulse reaching four blocks ({@link EmpBurst} on living things, {@link EmpMachines} on machines), the thrower's burst. One whose
 * thrower has gone bursts as nobody's: on creatures but no player, and on no machine, as the Arc Disruptor's ball does.
 */
public class ArcGrenadeEntity extends ThrownGrenade {
    /** D459: a standard Tier I pulse (D382) reaching four blocks. */
    public static final double DAMAGE = 2, DRAIN = 0.25, BURST = 4;
    public static final int DISRUPT_TICKS = 60;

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
        super(ModEntities.ARC_GRENADE.get(), level, thrower);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ARC_GRENADE.get();
    }

    @Override
    public double reach() {
        return BURST;
    }

    /**
     * Whether the machines in its burst are acted on: always for one nobody threw, and for one that was only while its
     * thrower is still there (see {@link #thrower()}); even then a thrower who is no player acts on none (D494, in
     * {@code EmpMachines.burst}).
     */
    public boolean actsOnMachines() {
        return !wasThrown() || thrower() != null;
    }

    /** The burst, where it lies: a Tier I pulse reaching four blocks. */
    @Override
    protected void goOff(ServerLevel level, Vec3 at, @Nullable LivingEntity thrower) {
        EmpBurst.detonate(level, at, BURST, thrower, DAMAGE, DISRUPT_TICKS, DRAIN);
        if (actsOnMachines()) EmpMachines.burst(level, at, BURST, thrower);
        level.playSound(null, at.x, at.y, at.z, com.mrgregles.bsp_weapons.registry.ModSounds.EMP_BURST.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 2f, 1f);
    }

    /** The burst: a shell of motes out to its reach and a ring on the level of the burst, as the Arc Disruptor's. The client only. */
    @Override
    protected void showBurst() {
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
}
