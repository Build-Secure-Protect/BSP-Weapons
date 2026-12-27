package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.particles.DustParticleOptions;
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

    private static final byte FIZZLED = 4;
    /** BSP-Core's plasma blue. */
    private static final DustParticleOptions MOTE = new DustParticleOptions(new org.joml.Vector3f(0.31f, 0.72f, 1f), 1.2f);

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
        level.playSound(null, at.x, at.y, at.z, com.mrgregles.bsp_weapons.registry.ModSounds.PLASMA_BURST.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 1f, 1f); // a deep thump, heard to 64 blocks (D678)
    }

    /** Its whine tells of its fuse instead ({@code client/PlasmaWhine}). */
    @Override
    public boolean beeps() {
        return false;
    }

    /** The client's Bloom (D684), set by the client; it is given where the burst was. */
    public static java.util.function.Consumer<Vec3> SHOWN = at -> { };

    @Override
    protected void showBurst() {
        SHOWN.accept(position().add(0, getBbHeight() / 2, 0));
    }

    /** A burst that was stopped where it went off did nothing, so no dome says it did: a few motes where it was, as every shot ends with. */
    @Override
    protected byte shown() {
        return blast != null && blast.stopped() ? FIZZLED : super.shown();
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id != FIZZLED) {
            super.handleEntityEvent(id);
            return;
        }
        for (int i = 0; i < 12; i++) level().addParticle(MOTE, true, getX() + (random.nextDouble() - 0.5) * 0.5, getY() + random.nextDouble() * 0.5, getZ() + (random.nextDouble() - 0.5) * 0.5, 0, 0, 0);
    }
}
