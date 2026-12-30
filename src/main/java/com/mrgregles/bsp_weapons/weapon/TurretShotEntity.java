package com.mrgregles.bsp_weapons.weapon;

import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.network.HitPacket;
import com.mrgregles.bsp_weapons.network.StrikePacket;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.turret.FieldOfFire;
import com.mrgregles.bsp_weapons.turret.TurretMind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Everything a turret fires at one pull, as one thing in the world (D757): a bolt from each barrel, or from a Scatter barrel seven,
 * one ahead and six in a ring round it, that share one shot's damage. Each bolt flies its own straight line and stops at the first
 * thing it meets; what one barrel's bolts do to one target in a tick is one hit. They start inside the turret, whose own blocks they
 * pass, so a barrel dipped into a wall hits that wall and never what is behind it. No block is ever damaged by them (D760).
 */
public class TurretShotEntity extends LaserBoltEntity implements IEntityAdditionalSpawnData {
    /** Where a barrel's bolts start, from the gun's pivot, the way it points, and how its ring is turned. */
    public record Barrel(Vec3 from, Vec3 way, float spin) {
    }

    /** The most barrels and bolts a barrel that a client believes. */
    private static final int MOST_BARRELS = 4, MOST_PELLETS = 32;
    public static final ResourceLocation KIND = new ResourceLocation(com.mrgregles.bsp_weapons.BspWeapons.MODID, "turret");

    private BlockPos base = BlockPos.ZERO;
    private Direction facing = Direction.UP;
    private List<Barrel> barrels = List.of();
    private Vec3[] ways = {};
    private boolean[] spent = {};
    /** On a client: how far each bolt gets before the next wall it will meet, so that none is drawn beyond it. */
    private double[] ends = {};
    private Vec3 pivot = Vec3.ZERO;
    private int pellets = 1;
    private double ring, speed = 1, flown;
    private boolean heavy;
    /** A shot the turret fired by itself (D709): whose turret it was, whom it passes by unharmed, and its target, the one thing a client stops it at. */
    private boolean alone;
    @Nullable
    private UUID whose;
    private String whoseName = "";
    private Predicate<Entity> spares = e -> false;
    /** The Hub it was fired from by hand, or null: a third place where players must be free to fight. */
    @Nullable
    private BlockPos hub;
    private int target;

    public TurretShotEntity(EntityType<? extends TurretShotEntity> type, Level level) {
        super(type, level);
    }

    public TurretShotEntity(Level level, @Nullable LivingEntity gunner, BlockPos base, Direction facing, Vec3 pivot, List<Barrel> barrels, int pellets, double ring, double damage, double piercing, double range,
                            int colour, boolean heavy, double speed, Vec3 way) {
        super(ModEntities.TURRET_SHOT.get(), level, damage, piercing, range, colour);
        if (gunner != null) firedBy(gunner);
        this.base = base;
        this.facing = facing;
        this.barrels = List.copyOf(barrels);
        this.pellets = pellets;
        this.ring = ring;
        this.heavy = heavy;
        this.speed = speed;
        this.pivot = pivot;
        setPos(pivot);
        fly(way);
        lay();
    }

    /** Fired by the turret itself: it is nobody's weapon, so no kill counts as a player's, and the death line names the owner. */
    public void byItself(@Nullable UUID owner, String name, Predicate<Entity> spares, @Nullable Entity target) {
        alone = true;
        whose = owner;
        whoseName = name;
        this.spares = spares;
        this.target = target == null ? 0 : target.getId() + 1;
    }

    /** Fired by hand from a Hub, in a volley past whom {@code spares} names. */
    public void fromHub(BlockPos hub, Predicate<Entity> spares) {
        this.hub = hub;
        this.spares = spares;
    }

    /** The base whose turret fired it. */
    public BlockPos base() {
        return base;
    }

    public boolean isByItself() {
        return alone;
    }

    @Override
    protected boolean canHitEntity(Entity who) {
        return super.canHitEntity(who) && (level().isClientSide ? !alone || who.getId() + 1 == target : !spares.test(who));
    }

    /** What the death line calls it: its owner. */
    @Override
    public Component getName() {
        return !alone ? super.getName() : whoseName.isEmpty() ? Component.translatable("entity." + com.mrgregles.bsp_weapons.BspWeapons.MODID + ".turret_shot.nobody") : Component.literal(whoseName);
    }

    /** Every bolt's own way, worked out alike on the server and the clients. */
    private void lay() {
        ways = new Vec3[barrels.size() * pellets];
        spent = new boolean[ways.length];
        ends = new double[ways.length];
        for (int b = 0; b < barrels.size(); b++) for (int i = 0; i < pellets; i++) ways[b * pellets + i] = pellet(barrels.get(b), i, pellets, ring);
        ahead();
    }

    private void ahead() {
        if (!level().isClientSide) return;
        for (int i = 0; i < ways.length; i++) {
            if (spent[i]) continue;
            Vec3 from = pivot.add(offset(i, flown));
            BlockHitResult wall = FieldOfFire.first(level(), from, pivot.add(offset(i, flown + speed)), base, base.relative(facing));
            ends[i] = wall == null ? Double.MAX_VALUE : flown + wall.getLocation().distanceTo(from);
        }
    }

    /** How far along its way a bolt is drawn at most. */
    public double end(int bolt) {
        return ends[bolt];
    }

    /** What one of its bolts does: what a block it meets is told. */
    @Override
    public double damage() {
        return super.damage() / pellets;
    }

    /** The way of one of a barrel's bolts: the first straight ahead, the rest evenly round it, {@code ring} radians off. */
    public static Vec3 pellet(Barrel barrel, int i, int pellets, double ring) {
        Vec3 ahead = barrel.way.normalize();
        if (i == 0 || pellets < 2) return ahead;
        Vec3 side = Math.abs(ahead.y) > 0.9 ? new Vec3(1, 0, 0).cross(ahead).normalize() : new Vec3(0, 1, 0).cross(ahead).normalize(), up = ahead.cross(side);
        double at = barrel.spin + (i - 1) * Math.PI * 2 / (pellets - 1), off = Math.tan(ring);
        return ahead.add(side.scale(Math.cos(at) * off)).add(up.scale(Math.sin(at) * off)).normalize();
    }

    public int bolts() {
        return ways.length;
    }

    public int pellets() {
        return pellets;
    }

    public boolean heavy() {
        return heavy;
    }

    public boolean spent(int bolt) {
        return spent[bolt];
    }

    public Vec3 way(int bolt) {
        return ways[bolt];
    }

    /** Where a bolt is after {@code far} blocks of flight, as an offset from the gun's pivot. */
    public Vec3 offset(int bolt, double far) {
        return barrels.get(bolt / pellets).from.add(ways[bolt].scale(far));
    }

    public Vec3 pivot() {
        return pivot;
    }

    public double speed() {
        return speed;
    }

    @Override
    public double travelled() {
        return flown;
    }

    @Override
    public void tick() {
        baseTick();
        if (isRemoved()) return;
        double to = Math.min(range(), flown + speed);
        Vec3 next = pivot.add(getDeltaMovement().normalize().scale(to));
        // never followed into ground the server is not running
        if (level() instanceof ServerLevel sl && !sl.isPositionEntityTicking(BlockPos.containing(next))) {
            discard();
            return;
        }
        Map<Entity, int[]> struck = new HashMap<>();
        boolean flying = false;
        for (int i = 0; i < ways.length; i++) {
            if (spent[i]) continue;
            Vec3 from = pivot.add(offset(i, flown)), end = pivot.add(offset(i, to));
            BlockHitResult wall = FieldOfFire.first(level(), from, end, base, base.relative(facing));
            if (wall != null) end = wall.getLocation();
            EntityHitResult who = ProjectileUtil.getEntityHitResult(level(), this, from, end, new AABB(from, end).inflate(1), this::canHitEntity);
            HitResult hit = who != null ? who : wall;
            if (hit == null) {
                flying = true;
                continue;
            }
            ProjectileImpactEvent.ImpactResult says = ForgeEventFactory.onProjectileImpactResult(this, hit);
            if (says == ProjectileImpactEvent.ImpactResult.SKIP_ENTITY) {
                flying = true;
                continue;
            }
            spent[i] = true;
            if (says != ProjectileImpactEvent.ImpactResult.DEFAULT) continue;
            if (who != null) struck.computeIfAbsent(who.getEntity(), e -> new int[barrels.size()])[i / pellets]++;
            else meets(wall, i);
        }
        if (level() instanceof ServerLevel sl) struck.forEach((who, by) -> strike(sl, who, by));
        if (isRemoved()) return;
        flown = to;
        setPos(next);
        ahead();
        if (!flying || flown >= range() || tickCount > maxTicks()) discard();
    }

    /** A block one of the bolts met: it hears of the shot, as of any, and is never harmed by it. The sparks are each client's own. */
    private void meets(BlockHitResult wall, int bolt) {
        if (level().isClientSide) {
            if (bolt % pellets % 3 == 0) StrikePacket.SHOWN.accept(new StrikePacket(wall.getLocation(), ways[bolt], colour()));
            return;
        }
        BlockState state = level().getBlockState(wall.getBlockPos());
        state.onProjectileHit(level(), state, wall, this);
        // another's turret is hurt by it as by any weapon; one that fires by itself does so in its owner's name
        Entity by = alone ? whose == null ? null : level().getPlayerByUUID(whose) : getOwner();
        if (by != null && level() instanceof ServerLevel sl && (alone || !(by instanceof Player gunner) || mayFire(sl, gunner, wall.getBlockPos()))) com.mrgregles.bsp_weapons.turret.TurretHits.shot(sl, wall.getBlockPos(), damage(), wall.getLocation(), ways[bolt], by);
    }

    /** What {@code by[barrel]} bolts of each barrel do to a thing they met. */
    private void strike(ServerLevel level, Entity target, int[] by) {
        Entity owner = getOwner();
        if (target instanceof RocketEntity rocket) {
            rocket.struckBy(this);
            return;
        }
        if (target instanceof ThrownGrenade grenade) {
            grenade.struckBy(this);
            return;
        }
        Vec3 at = HitLook.struckAt(target, position(), getDeltaMovement().normalize().scale(speed));
        StrikePacket.send(level, at, getDeltaMovement(), colour(), owner);
        if (!(target instanceof LivingEntity living)) return;
        if (target instanceof Player && !(alone ? TurretMind.mayFight(level, base, (Player) target, whose) : owner instanceof Player gunner && mayHurt(level, gunner, target.blockPosition()))) return;
        DamageSource source = source(owner);
        boolean hurt = false;
        for (int n : by) {
            if (n == 0) continue;
            double damage = damage() * n;
            if (living instanceof com.mrgregles.bsp_weapons.dummy.TestDummyEntity dummy) dummy.expectUnarmoured(damage);
            hurt |= living.hurt(source, Damage.amountFor(living, damage, piercing()));
        }
        if (hurt && owner != null && owner.level() == level) HitPacket.mark(owner, List.of(living), colour());
    }

    /** Players may be fought where the gunner stands, where the turret does, and where the Hub does it was fired from. */
    private boolean mayHurt(ServerLevel level, Player gunner, BlockPos victim) {
        return RegionGuard.pvpAllowed(level, gunner.blockPosition(), victim, gunner) && mayFire(level, gunner, victim);
    }

    /** The same for the turret and the Hub alone: a shot at another's turret asks where its gunner stands by itself. */
    private boolean mayFire(ServerLevel level, Player gunner, BlockPos victim) {
        return RegionGuard.pvpAllowed(level, base, victim, gunner) && (hub == null || RegionGuard.pvpAllowed(level, hub, victim, gunner));
    }

    @Override
    protected DamageSource source(@Nullable Entity owner) {
        DamageSource named = Damage.named(level(), KIND, this, owner);
        return named != null ? named : super.source(owner);
    }

    /** A turret's shot leaves no rings of motes behind it: many turrets fire at once. */
    @Override
    protected void trail(Vec3 move) {
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id != 3) super.handleEntityEvent(id);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        discard(); // one read from a world has no turret behind it
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buf) {
        Entity owner = getOwner();
        buf.writeVarInt(owner == null ? 0 : owner.getId() + 1);
        buf.writeBoolean(alone);
        buf.writeVarInt(target);
        buf.writeBlockPos(base);
        buf.writeByte(facing.get3DDataValue());
        point(buf, pivot);
        point(buf, getDeltaMovement());
        buf.writeFloat((float) range());
        buf.writeFloat((float) speed);
        buf.writeFloat((float) ring);
        buf.writeFloat((float) flown);
        buf.writeBoolean(heavy);
        buf.writeByte(pellets);
        buf.writeByte(barrels.size());
        for (Barrel b : barrels) {
            point(buf, b.from);
            point(buf, b.way);
            buf.writeFloat(b.spin);
        }
    }

    private static void point(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 point(FriendlyByteBuf buf) {
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) ? new Vec3(x, y, z) : Vec3.ZERO;
    }

    private static double within(float v, double least, double most) {
        return Float.isFinite(v) ? Mth.clamp(v, least, most) : least;
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buf) {
        int who = buf.readVarInt() - 1;
        Entity owner = who < 0 ? null : level().getEntity(who);
        if (owner != null) setOwner(owner);
        alone = buf.readBoolean();
        target = buf.readVarInt();
        base = buf.readBlockPos();
        facing = Direction.from3DDataValue(buf.readByte());
        pivot = point(buf);
        fly(point(buf));
        range(within(buf.readFloat(), 0, 256));
        speed = within(buf.readFloat(), 0.1, 20);
        ring = within(buf.readFloat(), 0, 1);
        flown = within(buf.readFloat(), 0, 256);
        heavy = buf.readBoolean();
        pellets = Mth.clamp(buf.readByte(), 1, MOST_PELLETS);
        int n = Mth.clamp(buf.readByte(), 0, MOST_BARRELS);
        List<Barrel> in = new ArrayList<>();
        for (int i = 0; i < n; i++) in.add(new Barrel(point(buf), point(buf), buf.readFloat()));
        barrels = List.copyOf(in);
        lay();
    }
}
