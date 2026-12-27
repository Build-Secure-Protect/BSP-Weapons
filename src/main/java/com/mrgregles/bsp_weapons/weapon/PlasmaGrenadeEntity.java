package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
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
 * A thrown Plasma Grenade (D672 to D692), flying and lying as every {@link ThrownGrenade} does. It bursts as a {@link Blast}
 * reaching four blocks: 6 damage at its centre, more by the grenade's Damage level, a quarter of it at the edge, half for its
 * thrower, everyone caught thrown back; blocks break, crack and are spared as by the Siege Launcher's. Then its plasma lies
 * where the burst reached a floor ({@link PlasmaPoolEntity}). A burst stopped where it goes off leaves no pool either. It does
 * nothing more to machines (D675) and sets nothing alight (D514).
 */
public class PlasmaGrenadeEntity extends ThrownGrenade {
    /** D672: how far it reaches; D674: the Block damage a block it does not break outright takes at its centre. */
    public static final double BURST = 4, BLOCK_DAMAGE = 10;

    @Nullable
    private Blast.Result blast;
    @Nullable
    private PlasmaPoolEntity pool;

    public PlasmaGrenadeEntity(EntityType<? extends PlasmaGrenadeEntity> type, Level level) {
        super(type, level);
    }

    public PlasmaGrenadeEntity(Level level, LivingEntity thrower) {
        super(ModEntities.PLASMA_GRENADE.get(), level, thrower);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.PLASMA_GRENADE.get();
    }

    @Override
    public double reach() {
        return BURST;
    }

    /** What its burst did, or null while it has not burst. */
    @Nullable
    public Blast.Result blast() {
        return blast;
    }

    /** The pool it left, or null while it has not burst and for a burst that left none. */
    @Nullable
    public PlasmaPoolEntity pool() {
        return pool;
    }

    @Override
    protected void goOff(ServerLevel level, Vec3 at, @Nullable LivingEntity thrower) {
        blast = Blast.detonate(level, at, BURST, this, thrower, PlasmaGrenadeItem.burstDamage(PlasmaGrenadeItem.powerOf(getItem())), BLOCK_DAMAGE, Damage.PLASMA);
        if (blast.stopped()) return;
        pool = PlasmaPoolEntity.spill(level, at, BURST, this, thrower, blast.hurt());
        level.playSound(null, at.x, at.y, at.z, com.mrgregles.bsp_weapons.registry.ModSounds.BLAST_BOOM.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1f, 1f);
    }

    /** The burst: a shell of blue motes out to its reach. The client only. */
    @Override
    protected void showBurst() {
        double cy = getY() + getBbHeight() / 2;
        for (int i = 0; i < 120; i++) { // points spread evenly over a sphere
            double y = 1 - 2 * (i + 0.5) / 120, ring = Math.sqrt(1 - y * y), a = i * 2.399963;
            level().addParticle(PlasmaPoolEntity.MOTE, true, getX() + Math.cos(a) * ring * BURST, cy + y * BURST, getZ() + Math.sin(a) * ring * BURST, 0, 0, 0);
        }
    }
}
