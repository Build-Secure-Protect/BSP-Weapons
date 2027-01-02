package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.turret.ShellPath;
import com.mrgregles.bsp_weapons.turret.TurretFire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A Siege Shell in flight (D902, D904, D910): it is thrown, falls as {@link ShellPath} has it, and bursts where it comes down, or
 * where something meets it, with the blast of a Siege Launcher's rocket, as its gunner's. Nobody steers it. Besides what the blast
 * does, each shell counts towards breaking the hardest blocks right where it burst.
 */
public class SiegeShellEntity extends RocketEntity {
    /** How near a block's middle a shell must burst to have struck that spot, in blocks. */
    public static final double SPOT = 1.45;

    private TurretFire fire = TurretFire.PLAIN;

    public SiegeShellEntity(EntityType<? extends SiegeShellEntity> type, Level level) {
        super(type, level);
    }

    public SiegeShellEntity(Level level, LivingEntity gunner, double damage, double blockDamage, double radius) {
        super(ModEntities.SIEGE_SHELL.get(), level, gunner, damage, 1000, 0xFFD08A, radius); // it ends where it lands, not at a length of flight
        blockDamage(blockDamage);
        letGo();
    }

    /** One a turret fires by itself. */
    public SiegeShellEntity(Level level, double damage, double blockDamage, double radius) {
        super(ModEntities.SIEGE_SHELL.get(), level, damage, 1000, 0xFFD08A, radius);
        blockDamage(blockDamage);
        letGo();
    }

    public void fire(TurretFire fire) {
        this.fire = fire;
    }

    @Override
    protected Blast.Result goOff(ServerLevel level, Vec3 at) {
        return Blast.detonate(level, at, radius(), this, shooter(), damage(), blockDamage(), Damage.SIEGE, fire);
    }

    @Override
    protected net.minecraftforge.registries.RegistryObject<net.minecraft.sounds.SoundEvent> boom() {
        return com.mrgregles.bsp_weapons.registry.ModSounds.SIEGE_LAND;
    }

    /** What the death line calls it: its turret's owner. */
    @Override
    public Component getName() {
        return !fire.alone() ? super.getName() : fire.name().isEmpty() ? Component.translatable("entity." + BspWeapons.MODID + ".turret_shot.nobody") : Component.literal(fire.name());
    }

    @Override
    public void tick() {
        if (level().isClientSide && course() == null) fly(getDeltaMovement());
        super.tick();
        Vec3 way = course();
        if (!isRemoved() && way != null) course(ShellPath.fall(way));
    }

    /** The shells of one gunner fly side by side and do not meet each other; one a turret fires by itself goes past whoever it spares. */
    @Override
    protected boolean canHitEntity(Entity target) {
        return !(target instanceof SiegeShellEntity other && other.getOwner() == getOwner()) && !fire.passes().test(target) && super.canHitEntity(target);
    }

    @Override
    protected int maxTicks() {
        return ShellPath.LONGEST;
    }

    @Override
    protected void burstAt(ServerLevel level, Vec3 at, Blast.Result blast) {
        if (!(shooter() instanceof ServerPlayer gunner)) return;
        for (BlockPos pos : blast.damaged()) {
            if (Vec3.atCenterOf(pos).distanceToSqr(at) <= SPOT * SPOT + 1e-6) BlockDamage.shell(level, pos, gunner, WeaponsConfig.SIEGE_SHELLS.get(), WeaponsConfig.SIEGE_SHELL_SECONDS.get() * 20L);
        }
    }

    /** Smoke behind it; the client only. */
    @Override
    protected void trail(Vec3 move) {
        for (int i = 0; i < 2; i++) level().addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, xo + move.x * i / 2, yo + move.y * i / 2, zo + move.z * i / 2, 0, 0.01, 0);
    }
}
