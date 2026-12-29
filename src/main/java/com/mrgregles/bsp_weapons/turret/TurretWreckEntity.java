package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A turret's wreck lying where its base was mined (D778). It looks like a dropped item and is none, so that no hopper, magnet or
 * clearing of dropped items takes it: only its owner's side picks it up, by walking over it, and nothing destroys it, the void included.
 */
public class TurretWreckEntity extends Entity {
    private static final EntityDataAccessor<ItemStack> TURRET = SynchedEntityData.defineId(TurretWreckEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final int WAIT = 10;
    @Nullable
    private UUID owner;
    private String ownerName = "";

    public TurretWreckEntity(EntityType<? extends TurretWreckEntity> type, Level level) {
        super(type, level);
    }

    /** Lays a wreck down at {@code at}, for {@code owner}'s side. */
    static void lay(Level level, Vec3 at, ItemStack turret, UUID owner, String ownerName) {
        TurretWreckEntity e = new TurretWreckEntity(ModEntities.TURRET_WRECK.get(), level);
        e.setPos(at.x, at.y - 0.125, at.z);
        e.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.1, 0.2, (level.random.nextDouble() - 0.5) * 0.1);
        e.entityData.set(TURRET, turret.copy());
        e.owner = owner;
        e.ownerName = ownerName;
        level.addFreshEntity(e);
    }

    public ItemStack turret() {
        return entityData.get(TURRET);
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    /** Whether this player may pick it up: the owner, their team, and an admin in creative. Asked on the server. */
    public boolean mayTake(Player player) {
        return owner == null || player.isCreative() || owner.equals(player.getUUID())
                || player.getServer() != null && BspCore.sameTeam(player.getServer(), owner, player.getUUID());
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(TURRET, ItemStack.EMPTY);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && turret().isEmpty()) {
            discard();
            return;
        }
        if (getY() < level().getMinBuildHeight() + 1) { // it comes to rest over the void
            setPos(getX(), level().getMinBuildHeight() + 1, getZ());
            setDeltaMovement(Vec3.ZERO);
            setNoGravity(true);
            return;
        }
        if (!isNoGravity()) setDeltaMovement(getDeltaMovement().add(0, isInWater() || isInLava() ? -0.01 : -0.04, 0));
        noPhysics = !level().noCollision(this, getBoundingBox().deflate(1.0E-7));
        if (noPhysics) moveTowardsClosestSpace(getX(), (getBoundingBox().minY + getBoundingBox().maxY) / 2, getZ());
        if (!onGround() || getDeltaMovement().horizontalDistanceSqr() > 1.0E-5 || (tickCount + getId()) % 4 == 0) {
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().multiply(onGround() ? 0.6 : 0.98, 0.98, onGround() ? 0.6 : 0.98));
        }
    }

    @Override
    public void playerTouch(Player player) {
        if (level().isClientSide || tickCount < WAIT || !isAlive() || player.isSpectator() || !mayTake(player)) return;
        ItemStack turret = turret().copy();
        if (turret.isEmpty() || !player.getInventory().add(turret)) return;
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.3f, 1);
        discard();
    }

    // ---- nothing destroys it, moves it to another world or strikes it

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean ignoreExplosion() {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public void handleInsidePortal(net.minecraft.core.BlockPos pos) {
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    protected void onBelowWorld() {
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(TURRET, ItemStack.of(tag.getCompound("Turret")));
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (!turret().isEmpty()) tag.put("Turret", turret().save(new CompoundTag()));
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("OwnerName", ownerName);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
