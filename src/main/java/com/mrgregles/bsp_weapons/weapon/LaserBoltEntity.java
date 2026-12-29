package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * The lance an energy weapon fires (D64, D65): flies straight at a set speed, no gravity, fades after its range, hurts
 * the first thing it meets and stops at a block. Damage, piercing and range come from the weapon's sheet at the shot;
 * the colour is synced for the renderer. Players are hurt only where Region Guard allows PvP for both ends of the shot.
 */
public class LaserBoltEntity extends Projectile {
    private static final EntityDataAccessor<Integer> COLOUR = SynchedEntityData.defineId(LaserBoltEntity.class, EntityDataSerializers.INT);
    private double damage = 4, piercing = 0, range = 24, travelled, push, blockDamage, passLoss;
    private int through, passed, disruptTicks;
    private final java.util.List<Entity> struck = new java.util.ArrayList<>();
    /** The shooter as they were when they fired it: one who has died and come back, or left and rejoined, is another entity and is shown no marker (D482). */
    @javax.annotation.Nullable
    private Entity firedBy;
    @javax.annotation.Nullable
    private net.minecraft.resources.ResourceLocation dealtAs;

    public LaserBoltEntity(EntityType<? extends LaserBoltEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public LaserBoltEntity(Level level, LivingEntity shooter, double damage, double piercing, double range, int colour) {
        this(ModEntities.LASER_BOLT.get(), level, shooter, damage, piercing, range, colour);
    }

    protected LaserBoltEntity(EntityType<? extends LaserBoltEntity> type, Level level, LivingEntity shooter, double damage, double piercing, double range, int colour) {
        this(type, level, damage, piercing, range, colour);
        firedBy(shooter);
        Vec3 eye = shooter.getEyePosition();
        setPos(eye.x, eye.y - 0.1, eye.z);
    }

    /** Whose it is, for one whose place is not at their eyes. */
    protected final void firedBy(LivingEntity shooter) {
        setOwner(shooter);
        firedBy = shooter;
    }

    /** One that nobody fired. */
    protected LaserBoltEntity(EntityType<? extends LaserBoltEntity> type, Level level, double damage, double piercing, double range, int colour) {
        this(type, level);
        this.damage = damage;
        this.piercing = piercing;
        this.range = range;
        entityData.set(COLOUR, colour);
    }

    /** The blocks a hit throws the target back along the shot, on top of the ordinary knockback of a hit (D74). */
    public void push(double blocks) {
        this.push = Math.max(0, blocks);
    }

    /** The ticks a hit that lands leaves its target Disrupted, and no more than Disrupted (D385): an EMP Cell's doing; 0 for none. */
    public void disrupt(int ticks) {
        this.disruptTicks = Math.max(0, Math.min(Disruption.MAX_DISRUPT_TICKS, ticks));
    }

    public int disruptTicks() {
        return disruptTicks;
    }

    /** The block damage a hit on a block adds to it (D26); none for a shot that does not damage blocks. */
    public void blockDamage(double amount) {
        this.blockDamage = Double.isNaN(amount) ? 0 : Math.max(0, amount);
    }

    public double blockDamage() {
        return blockDamage;
    }

    public double push() {
        return push;
    }

    /**
     * How many living things the shot goes on through, hurting each, and the share of its Damage it loses with each
     * (D323); none for a shot that stops in the first thing it hits. A Test Dummy, a block, a player it may not hurt
     * and anything not alive still stop it (D337), and so does a living thing met after the last it may hurt, unhurt.
     */
    public void through(int count, double loss) {
        this.through = Math.max(0, Math.min(com.mrgregles.bsp_weapons.parts.Pattern.MAX_THROUGH, count));
        this.passLoss = Double.isNaN(loss) ? 0 : Math.max(0, Math.min(1, loss));
    }

    public int through() {
        return through;
    }

    /** The kind of damage the shot's class names for its hits (D331); none for its own. */
    public void dealtAs(@javax.annotation.Nullable net.minecraft.resources.ResourceLocation type) {
        this.dealtAs = type;
    }

    @javax.annotation.Nullable
    public net.minecraft.resources.ResourceLocation dealtAs() {
        return dealtAs;
    }

    /** How many living things the shot has gone through so far. */
    public int passed() {
        return passed;
    }

    /** Sets the flight and faces along it, so the first frame drawn is already right. */
    public void fly(Vec3 velocity) {
        setDeltaMovement(velocity);
        updateRotation();
        yRotO = getYRot();
        xRotO = getXRot();
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(COLOUR, 0x19D3B0);
    }

    public int colour() {
        return entityData.get(COLOUR);
    }

    public double damage() {
        return damage;
    }

    public double piercing() {
        return piercing;
    }

    public double range() {
        return range;
    }

    /** Sets the Range a client draws it to, from its spawn data. */
    protected void range(double range) {
        this.range = range;
    }

    public double travelled() {
        return travelled;
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) return; // the game took it away (below the world): it does nothing more
        Vec3 move = getDeltaMovement();
        // a shot is never followed into ground the server is not running: looking for a hit there would load it
        if (level() instanceof ServerLevel sl && !sl.isPositionEntityTicking(net.minecraft.core.BlockPos.containing(position().add(move)))) {
            leftRunningGround();
            return;
        }
        // a shot that goes through what it hits may meet several things in one step: each is looked for in turn, nearest first
        for (int met = 0; met <= through; met++) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() == HitResult.Type.MISS) break;
            if (travelled + reach(hit) > range) { // what this step would meet lies past the Range: the shot ends short of it
                ended();
                return;
            }
            var result = net.minecraftforge.event.ForgeEventFactory.onProjectileImpactResult(this, hit);
            if (result == net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.SKIP_ENTITY) break; // it goes on past what a mod let it pass
            if (result != net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.DEFAULT) { // a mod stopped it here
                stoppedByMod(hit);
                return;
            }
            onHit(hit);
            if (isRemoved()) return;
            if (!(hit instanceof EntityHitResult e) || !struck.contains(e.getEntity())) break; // only a thing gone through is followed by a second look
        }
        Vec3 next = position().add(move);
        setPos(next.x, next.y, next.z);
        travelled += move.length();
        if (level().isClientSide) trail(move);
        updateRotation(); // yaw = atan2(x, z), pitch = atan2(y, h): the convention the renderer and the spawn packet share
        if (travelled >= range || tickCount > maxTicks()) ended();
    }

    /** What the shot does when its next step would take it into ground the server is not running: it fades there. */
    protected void leftRunningGround() {
        discard();
    }

    /** What the shot does when a mod stops it where it meets something: it ends there, doing nothing. */
    protected void stoppedByMod(HitResult hit) {
        strikeAt(hit instanceof EntityHitResult e ? HitLook.struckAt(e.getEntity(), position(), getDeltaMovement()) : hit.getLocation());
        discard();
    }

    /** What the shot does when it has gone its Range without meeting anything: it fades. */
    protected void ended() {
        discard();
    }

    /** The most ticks the shot flies, whatever its Range: ten seconds. */
    protected int maxTicks() {
        return 20 * 10;
    }

    /** How far along this step the hit lies: to the struck point of a block, to the near side of a creature's box. */
    private double reach(HitResult hit) {
        if (hit instanceof EntityHitResult e) {
            Vec3 move = getDeltaMovement();
            return e.getEntity().getBoundingBox().inflate(0.3).clip(position(), position().add(move)).map(p -> p.distanceTo(position())).orElse(0.0);
        }
        return hit.getLocation().distanceTo(position());
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        // shots pass through each other, but a rocket in flight can be shot (D547)
        return super.canHitEntity(target) && (!(target instanceof LaserBoltEntity) || target instanceof RocketEntity) && target != getOwner() && !struck.contains(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level().isClientSide) return;
        Entity target = hit.getEntity();
        Entity owner = getOwner();
        if (target instanceof RocketEntity rocket) { // D547: a rocket in flight is set off by the shot, which ends there
            rocket.struckBy(this);
            discard();
            return;
        }
        if (target instanceof ThrownGrenade grenade) { // D458: a grenade lying on the ground is set off by the shot, which ends there
            grenade.struckBy(this);
            discard();
            return;
        }
        Vec3 at = HitLook.struckAt(target, position(), getDeltaMovement());
        if (target instanceof LivingEntity living) {
            if (target instanceof Player) {
                // a player is hurt only by a shooter who is still here and allowed to, where either of them stands
                if (!(owner instanceof Player shooter) || !(level() instanceof ServerLevel sl)
                        || !RegionGuard.pvpAllowed(sl, shooter.blockPosition(), target.blockPosition(), shooter)) {
                    discard();
                    return;
                }
            }
            if (through > 0 && passed >= through) { // it has hurt all it may: the next living thing stops it, unhurt
                strikeAt(at);
                discard();
                return;
            }
            var source = source(owner);
            float amount = Damage.amountFor(living, damage, piercing);
            if (living instanceof com.mrgregles.bsp_weapons.dummy.TestDummyEntity dummy) dummy.expectUnarmoured(damage); // it shows the shot before armour beside what got through
            boolean hurt = living.hurt(source, amount); // armour takes no wear from a laser (hurtArmor is not reachable from here); noted in the audit
            if (hurt && owner != null && owner == firedBy && owner.level() == level()) com.mrgregles.bsp_weapons.network.HitPacket.mark(owner, java.util.List.of(living), colour()); // the shooter's marker (D599)
            if (hurt && disruptTicks > 0) Disruption.apply(living, owner, disruptTicks, false);
            if (hurt && push > 0 && living.isAlive()) { // a target that took nothing is not thrown either (D363)
                // the Knockback chip (D74): thrown back along the shot; vanilla's 0.4 of a hit is about a block, so a block of push is another 0.4
                Vec3 along = getDeltaMovement();
                double flat = Math.sqrt(along.x * along.x + along.z * along.z);
                if (flat > 1e-6) {
                    living.knockback(0.4 * push, -along.x / flat, -along.z / flat);
                    living.hurtMarked = true;
                }
            }
            if (passed < through && !(living instanceof com.mrgregles.bsp_weapons.dummy.TestDummyEntity)) {
                // it goes on, weaker (D323); a team mate is hurt and counted like anyone (D336), a dummy stops it (D337)
                passed++;
                struck.add(living);
                damage *= 1 - passLoss;
                strikeAt(at);
                return;
            }
        }
        strikeAt(at);
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (!level().isClientSide) {
            if (level() instanceof ServerLevel sl && !(getOwner() instanceof net.minecraft.server.level.ServerPlayer shooter && com.mrgregles.bsp_weapons.turret.TurretHits.shot(sl, hit.getBlockPos(), damage + blockDamage, hit.getLocation(), getDeltaMovement(), shooter))
                    && blockDamage > 0) BlockDamage.hit(sl, hit.getBlockPos(), blockDamage, getOwner());
            strikeAt(hit.getLocation()); // the shot stops at the block whether or not it broke (D220)
            discard();
        }
    }

    /** Whether it throws sparks where it strikes (D599): a lance and a slug do; a ball bursts instead (a rocket never comes here: it bursts on every hit). */
    protected boolean sparks() {
        return true;
    }

    /** The ring of motes every shot ends with (D64), and the sparks off the point it struck, sent to the players near (D599). */
    private void strikeAt(Vec3 at) {
        level().broadcastEntityEvent(this, (byte) 3);
        Entity owner = getOwner();
        if (sparks() && level() instanceof ServerLevel sl) com.mrgregles.bsp_weapons.network.StrikePacket.send(sl, at, getDeltaMovement(), colour(), owner != null && owner == firedBy ? owner : null); // a far shooter only as they fired it
    }

    /** What a hit is dealt as. */
    protected net.minecraft.world.damagesource.DamageSource source(@javax.annotation.Nullable Entity owner) {
        return Damage.laser(level(), this, owner);
    }

    /** What the shot leaves behind it each tick; the client only. */
    protected void trail(Vec3 move) {
        ring(position(), move.normalize(), 0.25 + Math.min(1.2, travelled * 0.15), 8);
    }

    /** A ring of pixel motes around a point in the plane across {@code axis} (D64); the client only. */
    protected void ring(Vec3 at, Vec3 axis, double radius, int count) {
        Vec3 right = Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : axis.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(axis).normalize();
        int c = colour();
        var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f), 0.6f);
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            Vec3 r = right.scale(Math.cos(a) * radius).add(up.scale(Math.sin(a) * radius));
            level().addParticle(dust, at.x + r.x, at.y + r.y, at.z + r.z, r.x * 0.05, r.y * 0.05, r.z * 0.05);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 3) ring(position(), getDeltaMovement().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : getDeltaMovement().normalize(), 0.5, 12);
        else super.handleEntityEvent(id);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("Damage", damage);
        tag.putDouble("Piercing", piercing);
        tag.putDouble("Range", range);
        tag.putDouble("Travelled", travelled);
        tag.putDouble("Push", push);
        tag.putDouble("BlockDamage", blockDamage);
        tag.putInt("Colour", colour());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        damage = tag.getDouble("Damage");
        piercing = tag.getDouble("Piercing");
        range = tag.getDouble("Range");
        travelled = tag.getDouble("Travelled");
        push = tag.getDouble("Push");
        blockDamage(tag.getDouble("BlockDamage"));
        entityData.set(COLOUR, tag.getInt("Colour"));
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    /** A shot never catches fire (D514): one through lava or fire comes out unlit, so it primes and lights nothing where it lands. */
    @Override
    public boolean fireImmune() {
        return true;
    }
}
