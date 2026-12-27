package com.mrgregles.bsp_weapons.dummy;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nullable;

/**
 * The Test Dummy (D280): a player-sized living thing that takes real hits from anything that can hurt one, and keeps
 * none of them. It never dies, moves, drops or gives experience; it is solid (D300). Every hit goes through the game's
 * own steps (the hurt event, armour, enchantments, the damage event), so other mods' weapons and effects count as they
 * would on a player, and the result is written into its {@link Readings} instead of taken from its health. The figures
 * are synced for whoever is near. It wears armour put on it by hand (D284), which takes no wear.
 */
public class TestDummyEntity extends LivingEntity {
    private static final EntityDataAccessor<Float> LAST = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> UNARMOURED = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> PER_SECOND = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TOTAL = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEARTS = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DOWN = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> HITS = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CRIT = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Component> SOURCE = SynchedEntityData.defineId(TestDummyEntity.class, EntityDataSerializers.COMPONENT);
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final NonNullList<ItemStack> armour = NonNullList.withSize(4, ItemStack.EMPTY);
    private final int[] wornDamage = new int[4];
    private final Readings readings = new Readings();
    private float expected = -1;
    private boolean critNext, wasQuiet;

    public TestDummyEntity(EntityType<? extends TestDummyEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    /** A critical melee hit is told to the dummy before the hit lands, so the hit can be marked (D294). */
    public static void onCriticalHit(CriticalHitEvent e) {
        if (e.getTarget() instanceof TestDummyEntity d && !d.level().isClientSide)
            d.critNext = e.getResult() == Event.Result.ALLOW || (e.getResult() == Event.Result.DEFAULT && e.isVanillaCritical());
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LAST, 0f);
        entityData.define(UNARMOURED, 0f);
        entityData.define(PER_SECOND, -1f);
        entityData.define(TOTAL, 0f);
        entityData.define(HEARTS, Readings.HEALTH);
        entityData.define(DOWN, -1f);
        entityData.define(HITS, 0);
        entityData.define(CRIT, false);
        entityData.define(SOURCE, Component.empty());
    }

    // ---- what the figures say, on either side ----
    public int hits() {
        return entityData.get(HITS);
    }

    public float lastHit() {
        return entityData.get(LAST);
    }

    public float unarmoured() {
        return entityData.get(UNARMOURED);
    }

    /** Damage a second, or -1 when it cannot be told yet. */
    public float perSecond() {
        return entityData.get(PER_SECOND);
    }

    public float total() {
        return entityData.get(TOTAL);
    }

    public float hearts() {
        return entityData.get(HEARTS);
    }

    /** Seconds the hearts lasted, or -1. */
    public float downSeconds() {
        return entityData.get(DOWN);
    }

    public boolean lastWasCritical() {
        return entityData.get(CRIT);
    }

    /** What dealt the last hit (D303). */
    public Component source() {
        return entityData.get(SOURCE);
    }

    private static int quietTicks() {
        return WeaponsConfig.DUMMY_QUIET_SECONDS.get() * 20;
    }

    private void publish() {
        long now = level().getGameTime();
        entityData.set(LAST, readings.last());
        entityData.set(UNARMOURED, readings.unarmoured());
        entityData.set(PER_SECOND, readings.perSecond());
        entityData.set(TOTAL, readings.total());
        entityData.set(HEARTS, readings.health(now, quietTicks()));
        entityData.set(DOWN, readings.downSeconds());
        entityData.set(HITS, readings.hits());
        entityData.set(CRIT, readings.crit());
        wasQuiet = readings.quiet(now, quietTicks());
    }

    /** Empties the figures (an empty-handed use, and whenever its armour changes, so like is compared with like). */
    public void clearReadings() {
        readings.clear();
        entityData.set(SOURCE, Component.empty());
        publish();
    }

    // ---- hits ----
    /**
     * A weapon of this mod works armour out itself and deals the rest through a type that skips armour, so the dummy
     * cannot see what the shot was before armour: the shot says so here, just before it lands.
     */
    public void expectUnarmoured(double damage) {
        expected = (float) damage;
    }

    /** Damage that grows with the world's difficulty (a mob's, mostly) is scaled as it is on a player (D309). */
    public static float scaled(DamageSource source, float amount, net.minecraft.world.Difficulty difficulty) {
        if (!source.scalesWithDifficulty()) return amount;
        return switch (difficulty) {
            case PEACEFUL -> 0;
            case EASY -> Math.min(amount / 2 + 1, amount);
            case HARD -> amount * 1.5f;
            default -> amount;
        };
    }

    /** Thorns on a dummy's armour hurts nobody (D313): the hit a dummy's Thorns would deal is refused. */
    public static void onAttacked(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.THORNS) && event.getSource().getEntity() instanceof TestDummyEntity) event.setCanceled(true);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        amount = scaled(source, amount, level().getDifficulty());
        if (amount <= 0 && source.scalesWithDifficulty()) return false; // peaceful: as on a player, no hit at all
        try {
            return super.hurt(source, amount);
        } finally {
            expected = -1;
            critNext = false;
        }
    }

    /** The game's own steps for a hit, with the result recorded and the health left alone. */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) return;
        float in = amount;
        amount = ForgeHooks.onLivingHurt(this, source, amount);
        if (amount <= 0) return;
        float before = expected >= 0 && in > 0 ? expected * (amount / in) : amount;
        amount = getDamageAfterArmorAbsorb(source, amount);
        amount = getDamageAfterMagicAbsorb(source, amount);
        amount = Math.max(0, ForgeHooks.onLivingDamage(this, source, amount));
        boolean crit = critNext || (source.getDirectEntity() instanceof AbstractArrow arrow && arrow.isCritArrow());
        readings.record(level().getGameTime(), amount, before, crit, quietTicks());
        entityData.set(SOURCE, nameOf(source));
        publish();
        Vec3 at = struckAt(source);
        com.mrgregles.bsp_weapons.network.WeaponsNetwork.CHANNEL.send(net.minecraftforge.network.PacketDistributor.NEAR.with(() -> new net.minecraftforge.network.PacketDistributor.TargetPoint(getX(), getY(), getZ(), SEEN_FROM, level().dimension())),
                new com.mrgregles.bsp_weapons.network.DummyHitPacket(getId(), amount, crit, (float) (at.x - getX()), (float) (at.y - getY()), (float) (at.z - getZ())));
        gameEvent(GameEvent.ENTITY_DAMAGE);
    }

    /** Blocks from which the figures are seen (D285). */
    public static final double SEEN_FROM = 32;

    /**
     * Where on the dummy a hit landed: the point of its box nearest to what struck it (a projectile where it is, an
     * attacker's eyes), or the middle of its chest when nothing did.
     */
    public Vec3 struckAt(DamageSource source) {
        Entity by = source.getDirectEntity();
        net.minecraft.world.phys.AABB box = getBoundingBox();
        if (by == null) return new Vec3(getX(), getY() + getBbHeight() * 0.6, getZ());
        Vec3 from = by instanceof LivingEntity ? by.getEyePosition() : by.position();
        return new Vec3(net.minecraft.util.Mth.clamp(from.x, box.minX, box.maxX), net.minecraft.util.Mth.clamp(from.y, box.minY, box.maxY), net.minecraft.util.Mth.clamp(from.z, box.minZ, box.maxZ));
    }

    /** The item in the attacker's hand, or the attacker, or the thing that struck, or the kind of damage (D303); a thrown grenade and its pool by their own names, since the hand holds something else by then. */
    public static Component nameOf(DamageSource source) {
        if (source.getDirectEntity() instanceof com.mrgregles.bsp_weapons.weapon.ThrownGrenade grenade) return grenade.getItem().getHoverName();
        if (source.getDirectEntity() instanceof com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity pool) return pool.getType().getDescription();
        if (source.getEntity() instanceof LivingEntity attacker) {
            ItemStack held = attacker.getMainHandItem();
            return held.isEmpty() ? attacker.getName() : held.getHoverName();
        }
        if (source.getEntity() != null) return source.getEntity().getType().getDescription();
        if (source.getDirectEntity() != null) return source.getDirectEntity().getType().getDescription();
        String id = source.getMsgId();
        return Component.translatableWithFallback("source." + BspWeapons.MODID + "." + id, plain(id));
    }

    /** "fallingBlock" or "falling_block" as "Falling block", for a kind of damage this mod has no name for. */
    public static String plain(String id) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < id.length() && out.length() < 40; i++) {
            char c = id.charAt(i);
            if (c == '_' || c == '.' || c == ':') out.append(' ');
            else if (Character.isUpperCase(c) && i > 0) out.append(' ').append(Character.toLowerCase(c));
            else out.append(out.length() == 0 ? Character.toUpperCase(c) : c);
        }
        return out.toString();
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public void setHealth(float health) {
        super.setHealth(Math.max(1, health));
    }

    @Override
    public void die(DamageSource source) {
    }

    @Override
    public void kill() {
        dropWorn();
        remove(RemovalReason.KILLED);
    }

    @Override
    protected void onBelowWorld() {
        dropWorn();
        discard();
    }

    /** What it wears is left where it stood (D307). */
    private void dropWorn() {
        if (level().isClientSide || isRemoved()) return;
        for (int i = 0; i < armour.size(); i++) {
            ItemStack piece = armour.set(i, ItemStack.EMPTY);
            if (!piece.isEmpty()) spawnAtLocation(piece);
        }
    }

    @Override
    protected void dropAllDeathLoot(DamageSource source) {
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    // ---- it stays where it is put ----
    @Override
    public void move(MoverType type, Vec3 by) {
        // a block pushed into it moves it out of the way, up too; nothing else lifts it (D308)
        boolean shoved = type == MoverType.PISTON || type == MoverType.SHULKER_BOX || type == MoverType.SHULKER;
        super.move(type, new Vec3(0, shoved ? by.y : Math.min(0, by.y), 0));
    }

    /** It only ever falls: a blast, a bubble column, a slime block or Levitation gives it no speed upward or sideways. */
    @Override
    public void setDeltaMovement(Vec3 speed) {
        super.setDeltaMovement(new Vec3(0, Math.min(0, speed.y), 0));
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public void push(Entity other) {
    }

    @Override
    protected void doPush(Entity other) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        // worn armour takes no wear (D284): whatever a hit or an enchantment took from a piece is put back
        for (int i = 0; i < armour.size(); i++) {
            ItemStack piece = armour.get(i);
            if (!piece.isEmpty() && piece.isDamageableItem() && piece.getDamageValue() != wornDamage[i]) piece.setDamageValue(wornDamage[i]);
        }
        if (readings.quiet(level().getGameTime(), quietTicks()) != wasQuiet) publish(); // the burst has ended: the hearts fill
    }

    // ---- armour, by hand ----
    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return armour;
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return slot.getType() == EquipmentSlot.Type.ARMOR ? armour.get(slot.getIndex()) : ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        verifyEquippedItem(stack);
        if (slot.getType() != EquipmentSlot.Type.ARMOR) return;
        onEquipItem(slot, armour.set(slot.getIndex(), stack), stack);
        wornDamage[slot.getIndex()] = stack.getDamageValue();
    }

    /**
     * A worn piece is breaking (Thorns wears the piece it sits on): the game calls this just before it takes the stack
     * away, so a copy at the wear it came with takes its place and nothing is lost (D284). No break is shown.
     */
    @Override
    public void broadcastBreakEvent(EquipmentSlot slot) {
        if (level().isClientSide || slot.getType() != EquipmentSlot.Type.ARMOR) return;
        int i = slot.getIndex();
        ItemStack piece = armour.get(i);
        if (piece.isEmpty()) return;
        ItemStack whole = piece.copy();
        whole.setDamageValue(wornDamage[i]);
        armour.set(i, whole);
    }

    /** The plate, the halo and the jumping figures stand over the body: it is drawn while any of that space is in view. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().expandTowards(0, 2.4, 0).inflate(1, 0, 1);
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    /** The armour slot an item goes in on the dummy, or null for anything that is not worn. */
    @Nullable
    public EquipmentSlot slotFor(ItemStack stack) {
        if (stack.isEmpty()) return null;
        EquipmentSlot slot = LivingEntity.getEquipmentSlotForItem(stack);
        return slot.getType() == EquipmentSlot.Type.ARMOR && stack.canEquip(slot, this) ? slot : null;
    }

    /** Whether this player may dress, strip or pick up the dummy: whoever may build at all and may break blocks where it stands (D287). */
    public boolean mayChange(Player player) {
        return player.mayBuild() && (!(level() instanceof ServerLevel sl) || RegionGuard.blockBreakAllowed(sl, blockPosition(), player));
    }

    /**
     * A piece of armour in the hand goes on (the piece it replaces comes back); sneaking with an empty hand takes the
     * topmost piece off; an empty hand alone clears the figures (D284, D283).
     */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSpectator() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        EquipmentSlot slot = slotFor(held);
        if (!held.isEmpty() && slot == null) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (slot != null) {
            if (!mayChange(player)) return InteractionResult.FAIL;
            ItemStack old = getItemBySlot(slot);
            boolean free = player.getAbilities().instabuild;
            setItemSlot(slot, free ? held.copyWithCount(1) : held.split(1));
            if (!old.isEmpty()) {
                if (player.getItemInHand(hand).isEmpty()) player.setItemInHand(hand, old);
                else if (!player.getInventory().add(old)) player.drop(old, false);
            }
            clearReadings();
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            if (!mayChange(player)) return InteractionResult.FAIL;
            for (EquipmentSlot worn : WORN) {
                ItemStack piece = getItemBySlot(worn);
                if (piece.isEmpty()) continue;
                setItemSlot(worn, ItemStack.EMPTY);
                player.setItemInHand(hand, piece);
                clearReadings();
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        clearReadings();
        return InteractionResult.SUCCESS;
    }

    /** A sneaking player's punch picks the dummy up, where that player may break blocks; any other punch is a hit. */
    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player && player.isShiftKeyDown() && !player.isSpectator() && mayChange(player)) {
            pickUp(!player.getAbilities().instabuild);
            return true;
        }
        return false;
    }

    /** Leaves as its item, with what it wears beside it. */
    public void pickUp(boolean withItem) {
        if (level().isClientSide || isRemoved()) return;
        dropWorn();
        if (withItem) spawnAtLocation(new ItemStack(ModItems.TEST_DUMMY.get()));
        playSound(SoundEvents.ARMOR_STAND_BREAK, 1f, 1f);
        discard();
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(ModItems.TEST_DUMMY.get());
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ARMOR_STAND_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ARMOR_STAND_BREAK;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ListTag list = new ListTag();
        for (ItemStack piece : armour) list.add(piece.save(new CompoundTag()));
        tag.put("ArmorItems", list);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ListTag list = tag.getList("ArmorItems", Tag.TAG_COMPOUND);
        for (int i = 0; i < armour.size(); i++) {
            ItemStack piece = i < list.size() ? ItemStack.of(list.getCompound(i)) : ItemStack.EMPTY;
            armour.set(i, piece);
            wornDamage[i] = piece.getDamageValue();
        }
    }
}
