package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;

import javax.annotation.Nullable;

/**
 * The slug a projectile weapon fires (D204, D217): the lance's rules (straight, no drop, the first thing it meets, a
 * block stops it, gone at its range) at the config's slug speed, dealt as its own damage type. Each tick's whole path
 * is searched for a hit, a line for blocks and a swept box for creatures, so at six blocks a tick it passes through
 * nothing. Its speed is beyond what the game's own spawn and motion packets carry (3.9 blocks a tick an axis), so the
 * true flight goes to clients with the spawn and the type takes no motion updates. A slug is never written to disk.
 */
public class SlugEntity extends LaserBoltEntity implements IEntityAdditionalSpawnData {
    public SlugEntity(EntityType<? extends SlugEntity> type, Level level) {
        super(type, level);
    }

    public SlugEntity(Level level, LivingEntity shooter, double damage, double piercing, double range, int colour) {
        super(ModEntities.HEAVY_SLUG.get(), level, shooter, damage, piercing, range, colour);
    }

    @Override
    protected DamageSource source(@Nullable Entity owner) {
        DamageSource named = dealtAs() == null ? null : Damage.named(level(), dealtAs(), this, owner);
        return named != null ? named : Damage.slug(level(), this, owner);
    }

    /** Blocks between the rings a slug leaves behind it (D243). */
    public static final double RING_EVERY = 3;
    private static final int RING_COLOUR = 0x7CFFE6, LINE_COLOUR = 0x19D3B0;

    /** How far along a flight the rings fall on the stretch from {@code before} to {@code after} blocks travelled: every {@link #RING_EVERY}, the end counted, the start not. */
    public static double[] ringsBetween(double before, double after) {
        if (!(after > before) || !Double.isFinite(before) || !Double.isFinite(after) || after - before > 64) return new double[0];
        long first = (long) Math.floor(before / RING_EVERY + 1e-9) + 1, last = (long) Math.floor(after / RING_EVERY + 1e-9);
        double[] at = new double[(int) Math.max(0, last - first + 1)];
        for (int i = 0; i < at.length; i++) at[i] = (first + i) * RING_EVERY;
        return at;
    }

    /** Trail B (D223, D243): a thin line of motes along the stretch just flown and a ring at every third block, widening as it fades; seen from any distance. */
    @Override
    protected void trail(Vec3 move) {
        double step = move.length();
        if (step < 1e-6) return;
        Vec3 along = move.scale(1 / step), from = position().subtract(move);
        double before = travelled() - step;
        var line = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((LINE_COLOUR >> 16) & 255) / 255f, ((LINE_COLOUR >> 8) & 255) / 255f, (LINE_COLOUR & 255) / 255f), 0.4f);
        for (double d = 0.375; d < step; d += 0.75) {
            Vec3 p = from.add(along.scale(d));
            level().addParticle(line, true, p.x, p.y, p.z, 0, 0, 0);
        }
        var mote = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((RING_COLOUR >> 16) & 255) / 255f, ((RING_COLOUR >> 8) & 255) / 255f, (RING_COLOUR & 255) / 255f), 0.7f);
        Vec3 right = Math.abs(along.y) > 0.9 ? new Vec3(1, 0, 0) : along.cross(new Vec3(0, 1, 0)).normalize(), up = right.cross(along).normalize();
        for (double at : ringsBetween(before, travelled())) {
            Vec3 c = from.add(along.scale(at - before));
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI * 2 / 10;
                Vec3 r = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                level().addParticle(mote, true, c.x + r.x * 0.3, c.y + r.y * 0.3, c.z + r.z * 0.3, r.x * 0.03, r.y * 0.03, r.z * 0.03);
            }
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buf) {
        Vec3 v = getDeltaMovement();
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buf) {
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) && x * x + y * y + z * z <= 400) fly(new Vec3(x, y, z)); // no faster than the config allows
    }
}
