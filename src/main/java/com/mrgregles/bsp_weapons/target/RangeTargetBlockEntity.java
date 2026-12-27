package com.mrgregles.bsp_weapons.target;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.dummy.Readings;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * What a Range Target has read (D281). A block is told that something landed on it, not what that would have done to a
 * living thing, so it reads what can be worked out: a shot of this mod's carries its Damage and Block damage; an arrow
 * is its speed times its base damage, as the game works it out, with the game's own extra for a fully drawn one; a
 * trident is the game's 8; a snowball or an egg is nothing; a swing is the attacker's Attack Damage at the strength of
 * the swing. Anything else is a hit with no figure. The figures live for the session and are not saved.
 */
public class RangeTargetBlockEntity extends BlockEntity {
    private static final int NAME_CHARS = 512;
    private final Readings readings = new Readings();
    private int hits, signal;
    private float last, perSecond = -1, total, blockDamage, distance = -1;
    private boolean crit, unread;
    private Component source = Component.empty();
    private long signalUntil;
    /** The most marks kept and sent (D296). */
    public static final int MAX_MARKS = 12;
    /** Ticks a mark shows for. */
    public static final int MARK_TICKS = 40;

    /** Where a hit struck: the face, the place in the block (0 to 1 each way), and the game time. */
    public record Mark(Direction face, float x, float y, float z, long at) {
    }

    private final java.util.List<Mark> marks = new java.util.ArrayList<>();

    /** Where the latest hits struck, oldest first, twelve at most. */
    public java.util.List<Mark> marks() {
        return java.util.Collections.unmodifiableList(marks);
    }

    /** The plate floats over the block: it is drawn while any of that space is in view. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).expandTowards(0, 2.5, 0).inflate(1, 0, 1);
    }

    public RangeTargetBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.RANGE_TARGET_ENTITY.get(), pos, state);
    }

    // ---- what the figures say, on either side ----
    public int hits() {
        return hits;
    }

    public float lastHit() {
        return last;
    }

    /** Damage a second, or -1 when it cannot be told yet. */
    public float perSecond() {
        return perSecond;
    }

    public float total() {
        return total;
    }

    /** The Block damage the last shot carried, as it would count for that shooter here. */
    public float blockDamage() {
        return blockDamage;
    }

    /** The signal the last hit gave, 1 to 15. */
    public int signal() {
        return signal;
    }

    /** Blocks between the last hit and whoever dealt it, or -1 when nobody is known. */
    public float distance() {
        return distance;
    }

    public boolean lastWasCritical() {
        return crit;
    }

    /** Whether the last thing to land was something whose damage a block cannot work out. */
    public boolean unread() {
        return unread;
    }

    public Component source() {
        return source;
    }

    public long signalUntil() {
        return signalUntil;
    }

    // ---- hits ----
    /** The damage of a melee swing: the game's own sum for a hit that is not critical. */
    public static float swingDamage(double attackDamage, float enchantments, float strength) {
        strength = Mth.clamp(strength, 0, 1);
        return (float) attackDamage * (0.2f + strength * strength * 0.8f) + enchantments * strength;
    }

    public void shot(Projectile projectile, BlockHitResult hit) {
        if (!(level instanceof ServerLevel sl)) return;
        if (projectile instanceof com.mrgregles.bsp_weapons.weapon.RocketEntity) return; // a rocket's touch does nothing: what it does is its blast's
        Entity owner = projectile.getOwner();
        float amount = 0, block = 0;
        boolean critical = false, read = true;
        if (projectile instanceof LaserBoltEntity bolt) {
            amount = (float) bolt.damage();
            block = (float) (bolt.blockDamage() * (owner instanceof ServerPlayer player ? BlockDamage.miningShare(sl, worldPosition, getBlockState(), player) : 1));
        } else if (projectile.getType() == EntityType.TRIDENT) {
            amount = 8;
        } else if (projectile instanceof AbstractArrow arrow && (projectile.getType() == EntityType.ARROW || projectile.getType() == EntityType.SPECTRAL_ARROW)) {
            int damage = Mth.ceil(Mth.clamp(arrow.getDeltaMovement().length() * arrow.getBaseDamage(), 0, Integer.MAX_VALUE));
            if (arrow.isCritArrow()) {
                critical = true;
                damage = (int) Math.min((long) sl.random.nextInt(damage / 2 + 2) + damage, Integer.MAX_VALUE);
            }
            amount = damage;
        } else { // D311: anything else, another mod's arrow and a thrown item too, is a hit with no figure
            read = false;
        }
        ItemStack held = owner instanceof LivingEntity living ? living.getMainHandItem() : ItemStack.EMPTY;
        record(amount, critical, block, hit.getLocation(), hit.getDirection(), owner, projectile instanceof com.mrgregles.bsp_weapons.weapon.ThrownGrenade grenade ? grenade.getItem().getHoverName() : held.isEmpty() ? projectile.getType().getDescription() : held.getHoverName(), read);
    }

    /** A blast that reached it (D523), a Siege Launcher's or a Plasma Grenade's: it reads what the blast deals here, on its face towards the burst. */
    public void blasted(float amount, float block, Vec3 at, Direction face, @Nullable Entity shooter, @Nullable Entity rocket) {
        if (!(level instanceof ServerLevel)) return;
        ItemStack held = shooter instanceof LivingEntity living ? living.getMainHandItem() : ItemStack.EMPTY;
        Component name = rocket instanceof com.mrgregles.bsp_weapons.weapon.ThrownGrenade grenade ? grenade.getItem().getHoverName() // thrown: what is in the hand now is not what burst
                : !held.isEmpty() ? held.getHoverName() : rocket != null ? rocket.getType().getDescription() : Component.empty();
        record(Float.isFinite(amount) ? Math.max(0, amount) : 0, false, Float.isFinite(block) ? Math.max(0, block) : 0, at, face, shooter, name, true);
    }

    public void swing(Player player) {
        if (level == null || level.isClientSide || player.isSpectator()) return;
        float strength = player.getAttackStrengthScale(0.5f);
        ItemStack held = player.getMainHandItem();
        float amount = swingDamage(player.getAttributeValue(Attributes.ATTACK_DAMAGE), EnchantmentHelper.getDamageBonus(held, MobType.UNDEFINED), strength);
        Direction face = getBlockState().getValue(RangeTargetBlock.FACING);
        Vec3 at = Vec3.atCenterOf(worldPosition).add(face.getStepX() * 0.5, 0, face.getStepZ() * 0.5);
        if (player.pick(player.getBlockReach(), 1f, false) instanceof BlockHitResult looked && looked.getBlockPos().equals(worldPosition)) {
            at = looked.getLocation();
            face = looked.getDirection();
        }
        record(amount, false, 0, at, face, player, held.isEmpty() ? player.getName() : held.getHoverName(), true);
    }

    private void record(float amount, boolean critical, float block, Vec3 at, Direction face, @Nullable Entity from, Component name, boolean read) {
        long now = level.getGameTime();
        int quiet = WeaponsConfig.DUMMY_QUIET_SECONDS.get() * 20;
        if (read) readings.record(now, amount, amount, critical, quiet);
        else if (readings.quiet(now, quiet)) readings.clear();
        unread = !read;
        blockDamage = read ? block : 0;
        distance = from == null ? -1 : (float) from.getEyePosition().distanceTo(at);
        source = name;
        signal = RangeTargetBlock.signalAt(face, at);
        while (marks.size() >= MAX_MARKS) marks.remove(0);
        marks.add(new Mark(face, unit(at.x - worldPosition.getX()), unit(at.y - worldPosition.getY()), unit(at.z - worldPosition.getZ()), now));
        signalUntil = now + RangeTargetBlock.SIGNAL_TICKS;
        publish();
        BlockState state = getBlockState();
        if (!level.getBlockTicks().hasScheduledTick(worldPosition, state.getBlock())) level.scheduleTick(worldPosition, state.getBlock(), RangeTargetBlock.SIGNAL_TICKS);
        if (state.getValue(RangeTargetBlock.POWER) != signal) level.setBlock(worldPosition, state.setValue(RangeTargetBlock.POWER, signal), 3);
    }

    private static float unit(double v) {
        return Double.isFinite(v) ? (float) Mth.clamp(v, 0, 1) : 0.5f;
    }

    public void clear() {
        marks.clear();
        readings.clear();
        blockDamage = 0;
        distance = -1;
        signal = 0;
        unread = false;
        source = Component.empty();
        publish();
    }

    private void publish() {
        hits = readings.hits();
        last = readings.last();
        perSecond = readings.perSecond();
        total = readings.total();
        crit = readings.crit();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    // ---- to whoever is near; nothing is written to disk ----
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        CompoundTag f = new CompoundTag();
        f.putInt("Hits", hits);
        f.putFloat("Last", last);
        f.putFloat("PerSecond", perSecond);
        f.putFloat("Total", total);
        f.putFloat("BlockDamage", blockDamage);
        f.putFloat("Distance", distance);
        f.putInt("Signal", signal);
        f.putBoolean("Crit", crit);
        f.putBoolean("Unread", unread);
        String name = Component.Serializer.toJson(source);
        if (name.length() <= NAME_CHARS) f.putString("Source", name);
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        long now = level == null ? 0 : level.getGameTime();
        for (Mark mark : marks) {
            if (list.size() >= MAX_MARKS || now - mark.at() > MARK_TICKS) continue; // one that has faded is not sent
            CompoundTag m = new CompoundTag();
            m.putByte("Face", (byte) mark.face().get3DDataValue());
            m.putFloat("X", mark.x());
            m.putFloat("Y", mark.y());
            m.putFloat("Z", mark.z());
            m.putLong("At", mark.at());
            list.add(m);
        }
        f.put("Marks", list);
        tag.put("Figures", f);
        return tag;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (!tag.contains("Figures", Tag.TAG_COMPOUND)) return;
        CompoundTag f = tag.getCompound("Figures");
        hits = Math.max(0, f.getInt("Hits"));
        last = f.getFloat("Last");
        perSecond = f.getFloat("PerSecond");
        total = f.getFloat("Total");
        blockDamage = f.getFloat("BlockDamage");
        distance = f.getFloat("Distance");
        signal = Mth.clamp(f.getInt("Signal"), 0, 15);
        crit = f.getBoolean("Crit");
        unread = f.getBoolean("Unread");
        Component name = null;
        String json = f.getString("Source");
        if (!json.isEmpty() && json.length() <= NAME_CHARS) {
            try {
                name = Component.Serializer.fromJson(json);
            } catch (RuntimeException e) {
                name = null;
            }
        }
        source = name == null ? Component.empty() : name;
        marks.clear();
        net.minecraft.nbt.ListTag list = f.getList("Marks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && marks.size() < MAX_MARKS; i++) {
            CompoundTag m = list.getCompound(i);
            marks.add(new Mark(Direction.from3DDataValue(m.getByte("Face")), unit(m.getFloat("X")), unit(m.getFloat("Y")), unit(m.getFloat("Z")), m.getLong("At")));
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
