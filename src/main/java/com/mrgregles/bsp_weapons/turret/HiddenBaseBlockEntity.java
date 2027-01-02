package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.items.ItemStackHandler;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.client.model.data.ModelData;

/**
 * The main space of a hidden turret base: a Turret Base whose turret lies in a well behind two doors (WP-20). It senses whom its
 * turret would shoot through walls and floors, opens, raises the turret, and shuts again once nobody has given it a reason for a
 * while. A hit on its walls opens it too. Only raised does the turret turn, fire and wear its shield.
 */
public class HiddenBaseBlockEntity extends TurretBaseBlockEntity implements Disguised {
    /** Ticks its doors and lift take without an upgrade, what each Deployment Upgrade takes off, and how many count (D866). */
    public static final int SLOWEST = 100, QUICKER = 20, MOST_QUICKER = 4;
    /** Blocks it senses without an upgrade, what each Detection Upgrade puts on, and how many count (D867). */
    public static final int SENSES = 8, FURTHER = 8, MOST_FURTHER = 2;
    /** The same of the one for Siege turrets, a much heavier machine that looks further out (D928, D929). */
    public static final int SIEGE_SLOWEST = 160, SIEGE_SENSES = 32, SIEGE_FURTHER = 16;
    /** Ticks it stays up after the last reason to, and between two times it feels for someone. */
    public static final int STAYS = 100, FEELS = 10;
    /** Ticks it stays up when its doors are only tried. */
    public static final int TRIED = 20;
    /** What its screen asks for besides {@link #OP_TURN} and {@link #OP_LIFT}: its doors tried, its disguise off, the turret on the cursor put in; and from the last on, how far it is to sense. */
    public static final int OP_TRY = 2, OP_BARE = 3, OP_PUT = 4, OP_RANGE = 32;
    /** What a hollow holds, in {@link #fitted}. */
    public static final byte NONE = 0, DEPLOYS = 1, DETECTS = 2;
    /** What a hit does to a turret that is not up (D868). */
    private static final double SHUT_SHARE = 0.5;
    /** Half the turret's width and its height over the doors, in blocks. */
    private static final double HALF = 0.375, HIGH = 1.5, SIEGE_HALF = 1.5;

    private final Disguise disguise = new Disguise(this);
    /** The turret's front, in quarter turns as {@link TurretMount} counts them. */
    private int turn;
    /** How far it is open: 0 shut, 1 with the turret up. And which way it goes: 1 open, -1 shut, 0 neither. */
    private double open, openBefore;
    private int going;
    /** Whether the raised turret fills its place before the doors. */
    private boolean up;
    private boolean clearing;
    private long awake = Long.MIN_VALUE;
    /** Whether it opens because its owner tries its doors, not for anyone (D875). */
    private boolean trying;
    /** Within how many blocks its owner lets it sense, or 0 for as far as it can. */
    private int chosen;
    /** The small one's hollows take either upgrade, the large one has four for one and two for the other (D872). */
    private final ItemStackHandler upgrades = new ItemStackHandler(size() == 2 ? MOST_QUICKER : MOST_QUICKER + MOST_FURTHER) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (BspCore.isKit(stack)) return false;
            if (stack.is(ModItems.DEPLOYMENT_UPGRADE.get())) return slot < MOST_QUICKER;
            if (!stack.is(ModItems.DETECTION_UPGRADE.get())) return false;
            if (getSlots() > MOST_QUICKER) return slot >= MOST_QUICKER;
            int others = 0;
            for (int i = 0; i < getSlots(); i++) if (i != slot && getStackInSlot(i).is(ModItems.DETECTION_UPGRADE.get())) others++;
            return others < MOST_FURTHER;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level != null && !level.isClientSide && !hushed()) sync();
        }
    };
    /** On a client: told each step the doors take, from where and to where, for what is heard and what falls from them. */
    public interface Steps {
        void moved(HiddenBaseBlockEntity base, double from, double to);
    }

    public static Steps STEPS = (base, from, to) -> {
    };
    /** A step longer than this is not one the doors took: this client has only just been told of the base. */
    private static final double LEAP = 0.3;
    /** What a knock loses in a tick. */
    private static final float SETTLES = 0.18f;
    /** On a client: how far it was open when last looked at, a leap away before that, and how hard the machine still shakes from a knock. */
    private double stood = -1;
    private float shake, shakeBefore;
    /** On a client: what is in each hollow of one that is not shut, as {@link #fitted} has it. */
    private byte[] seen = {};

    public HiddenBaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.HIDDEN_BASE_ENTITY.get(), pos, state, siege(state) ? WeaponsConfig.SIEGE_CAPACITY.get() : WeaponsConfig.TURRET_BASE_CAPACITY.get(), siege(state) ? WeaponsConfig.SIEGE_MAX_RECEIVE.get() : WeaponsConfig.TURRET_BASE_MAX_RECEIVE.get());
    }

    private static boolean siege(BlockState state) {
        return state.getBlock() instanceof HiddenBaseBlock.Siege;
    }

    /** The one for Siege turrets takes only what the turret on its deck fires, and so nothing while that is empty or burns a beam. */
    @Override
    boolean loads(ItemStack stack) {
        return siege(getBlockState()) ? stack.is(ModItems.SIEGE_SHELL.get()) && TurretLook.lobs(com.mrgregles.bsp_weapons.item.TurretItem.specOf(turret())) : super.loads(stack);
    }

    /** What its deck carries: a Siege turret, which no other base does (D926). */
    @Override
    boolean takes(TurretSpec spec) {
        return siege(getBlockState()) ? TurretLook.siege(spec) : super.takes(spec);
    }

    /** Ticks a base so many blocks wide takes from shut to up with this many Deployment Upgrades. */
    public static int openTicks(int size, int upgrades) {
        return (size == 5 ? SIEGE_SLOWEST : SLOWEST) - QUICKER * Mth.clamp(upgrades, 0, MOST_QUICKER);
    }

    /** Blocks it senses with this many Detection Upgrades. */
    public static int senses(int size, int upgrades) {
        return (size == 5 ? SIEGE_SENSES : SENSES) + (size == 5 ? SIEGE_FURTHER : FURTHER) * Mth.clamp(upgrades, 0, MOST_FURTHER);
    }

    // ---- its upgrades

    public ItemStackHandler upgrades() {
        return upgrades;
    }

    @Override
    List<ItemStackHandler> stores() {
        return List.of(rounds(), upgrades);
    }

    public static byte kind(ItemStack stack) {
        return stack.is(ModItems.DEPLOYMENT_UPGRADE.get()) ? DEPLOYS : stack.is(ModItems.DETECTION_UPGRADE.get()) ? DETECTS : NONE;
    }

    /** What each hollow holds: on a client, of one that is not shut. */
    public byte[] fitted() {
        if (level != null && level.isClientSide) return seen;
        byte[] all = new byte[upgrades.getSlots()];
        for (int i = 0; i < all.length; i++) all[i] = kind(upgrades.getStackInSlot(i));
        return all;
    }

    private int count(byte kind) {
        int n = 0;
        for (byte b : fitted()) if (b == kind) n++;
        return n;
    }

    /** Ticks its doors and lift take as it is fitted. */
    public int opensIn() {
        return openTicks(size(), count(DEPLOYS));
    }

    /** Blocks it can sense as it is fitted. */
    public int farthest() {
        return senses(size(), count(DETECTS));
    }

    /** Blocks it does sense: as far as it can, unless its owner has set less. */
    public int range() {
        return chosen == 0 ? farthest() : Math.min(chosen, farthest());
    }

    // ---- what its screen asks for

    @Nullable
    @Override
    public Component run(int op, Player player) {
        if (op < OP_TRY) return super.run(op, player);
        if (level == null || level.isClientSide || !mayUse(player)) return TurretBaseBlock.says("not_yours", ownerName());
        if (op == OP_TRY) return tryDoors();
        if (op == OP_BARE) {
            for (BlockPos at : spaces()) if (level.getBlockEntity(at) instanceof Disguised it) it.disguise().bare();
        } else if (op == OP_PUT) {
            ItemStack held = player.containerMenu.getCarried();
            return held.getItem() instanceof com.mrgregles.bsp_weapons.item.TurretItem ? set(held, player) : null;
        } else if (op > OP_RANGE && op <= OP_RANGE + senses(size(), MOST_FURTHER)) {
            int to = op - OP_RANGE;
            chosen = to >= farthest() ? 0 : to; // all the way stays all the way when another upgrade goes in
            setChanged();
        }
        return null;
    }

    /** Opens once and shuts again, with a turret in it or none; whoever it would open for ends the trial and keeps it up. */
    @Nullable
    private Component tryDoors() {
        if (!turret().isEmpty() && !standing()) return TurretBaseBlock.says("wrecked");
        if (stopped()) return TurretBaseBlock.says("emp_holds");
        if (energy().getEnergyStored() <= 0) return HiddenBaseBlock.says("no_power");
        if (!up && blocked()) return HiddenBaseBlock.says("blocked");
        if (up || open >= 1) return null;
        trying = true;
        awake = level.getGameTime() + TRIED;
        return null;
    }

    /** What its menu tells: how far it senses, what keeps it from opening, and the turret's health in thousandths. */
    int told(int i) {
        if (i == 0) return range();
        if (i == 2) return turret().isEmpty() ? 0 : (int) Math.ceil(health().left() * 1000 - 1e-9);
        return (!up && blocked() ? 1 : 0) | (mind().ai() == null ? 2 : 0) | (held() ? 4 : 0) | (gun().gunner() != null ? 8 : 0);
    }

    /** Whether a player stands near enough to any of it to have its screen open. */
    boolean inReach(Player player) {
        AABB all = walls();
        double x = Math.max(0, Math.max(all.minX - player.getX(), player.getX() - all.maxX)), y = Math.max(0, Math.max(all.minY - player.getEyeY(), player.getY() - all.maxY)), z = Math.max(0, Math.max(all.minZ - player.getZ(), player.getZ() - all.maxZ));
        return x * x + y * y + z * z <= 64;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new HiddenBaseMenu(windowId, inventory, this);
    }

    // ---- its shape

    public int size() {
        return getBlockState().getBlock() instanceof HiddenBaseBlock block ? block.size() : 2;
    }

    /** How many blocks it is from its back to its doors. */
    public int deep() {
        return getBlockState().getBlock() instanceof HiddenBaseBlock block ? block.deep() : 2;
    }

    private Direction facing() {
        return getBlockState().getValue(HiddenBaseBlock.FACING);
    }

    @Override
    public Disguise disguise() {
        return disguise;
    }

    @Override
    public TurretMount mount() {
        return TurretMount.of(facing(), turn);
    }

    /** A point on the line through the middle of the doors, so many blocks from the back of the base. */
    public Vec3 along(double deep) {
        double side = (size() - 1) / 2.0;
        Vec3 a = Vec3.atLowerCornerOf(HiddenBaseBlock.firstWay(facing()).getNormal()), b = Vec3.atLowerCornerOf(HiddenBaseBlock.secondWay(facing()).getNormal());
        return Vec3.atCenterOf(worldPosition).add(a.add(b).scale(side)).add(Vec3.atLowerCornerOf(facing().getNormal()).scale(deep - 0.5));
    }

    /** The middle of the whole. */
    public Vec3 middle() {
        return along(deep() / 2.0);
    }

    @Override
    public Vec3 stand() {
        return along(deep() + 0.5);
    }

    private AABB walls() {
        return new AABB(worldPosition).minmax(new AABB(((HiddenBaseBlock) getBlockState().getBlock()).cell(worldPosition, facing(), size() * size() * deep() - 1)));
    }

    /** The space the raised turret fills. */
    private AABB raisedBox() {
        boolean siege = size() == 5;
        double half = siege ? SIEGE_HALF : HALF;
        Vec3 from = along(deep()), to = along(deep() + (siege ? 1 + SiegeTurretBlock.HIGH : HIGH));
        Vec3 wide = new Vec3(facing().getAxis() == Direction.Axis.X ? 0 : half, facing().getAxis() == Direction.Axis.Y ? 0 : half, facing().getAxis() == Direction.Axis.Z ? 0 : half);
        return new AABB(from.subtract(wide), to.add(wide)).minmax(new AABB(from.add(wide), to.subtract(wide)));
    }

    /** Every space of it. */
    public List<BlockPos> spaces() {
        return level == null ? List.of(worldPosition) : HiddenBaseBlock.spaces(level, worldPosition);
    }

    /** The spaces right before the doors: one of them blocked keeps them shut. */
    private List<BlockPos> before() {
        List<BlockPos> all = new ArrayList<>();
        for (int i = 0; i < size() * size(); i++) all.add(worldPosition.relative(HiddenBaseBlock.firstWay(facing()), i % size()).relative(HiddenBaseBlock.secondWay(facing()), i / size()).relative(facing(), deep()));
        return all;
    }

    /** The spaces the raised turret takes up, the lower ones first. */
    public List<BlockPos> bodies() {
        List<BlockPos> wide = before(), low = size() == 2 ? wide : size() == 3 ? List.of(wide.get(4)) : List.of(wide.get(6), wide.get(7), wide.get(8), wide.get(11), wide.get(12), wide.get(13), wide.get(16), wide.get(17), wide.get(18)), all = new ArrayList<>(low);
        for (BlockPos at : low) all.add(at.relative(facing()));
        return all;
    }

    /** The part of the raised turret that lies in this space. */
    VoxelShape bodyShape(BlockPos at) {
        AABB box = raisedBox(), cell = new AABB(at);
        return box.intersects(cell) ? Shapes.create(box.intersect(cell).move(-at.getX(), -at.getY(), -at.getZ())) : Shapes.empty();
    }

    @Override
    AABB body() {
        return up ? walls().minmax(raisedBox()) : walls();
    }

    @Override
    Vec3 heart() {
        return !up ? middle() : size() == 5 ? along(deep() + 1) : stand();
    }

    @Override
    Vec3 foot() {
        return heart();
    }

    @Override
    boolean own(BlockPos at) {
        return level != null && HiddenBaseBlock.partOf(level, at, level.getBlockState(at), worldPosition);
    }

    @Override
    boolean restsOn(BlockPos at) {
        BlockPos in = at.relative(facing());
        return level != null && !own(at) && own(in) && level.getBlockState(in).getBlock() instanceof HiddenBaseBlock;
    }

    // ---- how it stands

    /** How far it is open, 0 to 1, for a client between two ticks. */
    public double open(float partial) {
        return Mth.lerp(partial, openBefore, open);
    }

    public boolean shut() {
        return open <= 0;
    }

    @Override
    public boolean raised() {
        return up;
    }

    @Override
    public boolean hushed() {
        return shut() && going == 0;
    }

    @Override
    double open() {
        return up ? 1 : SHUT_SHARE;
    }

    @Override
    void struck() {
        wake();
    }

    @Nullable
    @Override
    Component keptIn() {
        return !up && blocked() ? HiddenBaseBlock.says("blocked") : null;
    }

    /** It opens for a hit, unless it cannot; then nobody hears that there is a turret in it (D879). */
    @Override
    boolean mute() {
        return hushed() && (stopped() || energy().getEnergyStored() <= 0 || blocked());
    }

    /** Before the doors, where the turret stood. */
    @Override
    Vec3 drops() {
        return stand();
    }

    /** Its doors stand still at once, for clients too, which move them on by what they last heard. */
    @Override
    public void onStopped() {
        going = 0;
        super.onStopped();
    }

    /** Shut, it does not say to a stranger who digs at it that there is a turret in it (D869). */
    @Override
    void warn(Player player) {
        if (!hushed() || mayUse(player)) super.warn(player);
    }

    /** When it last sensed someone. */
    private long sensed = Long.MIN_VALUE;

    /** Not for a test of its doors, nor for whoever fires it by hand. */
    @Override
    public boolean roused() {
        if (level == null || sensed == Long.MIN_VALUE || hushed()) return false;
        long since = level.getGameTime() - sensed;
        return since >= 0 && since <= FEELS;
    }

    private void wake() {
        trying = false;
        if (level != null) awake = level.getGameTime() + STAYS;
    }

    /** Whether something before the doors keeps them from opening. */
    public boolean blocked() {
        if (level == null) return false;
        List<BlockPos> all = new ArrayList<>(before());
        all.addAll(bodies());
        for (BlockPos at : all) {
            BlockState there = level.getBlockState(at);
            if (level.isOutsideBuildHeight(at) || !there.canBeReplaced() && !own(at)) return true;
        }
        return false;
    }

    @Override
    public void serverTick() {
        super.serverTick();
        if (level instanceof ServerLevel server) doors(server);
    }

    private void doors(ServerLevel level) {
        long now = level.getGameTime();
        if (gun().gunner() != null || mind().target() != null) wake();
        else if (Math.floorMod(now + worldPosition.hashCode(), FEELS) == 0 && standing() && mind().senses(level, middle(), range())) {
            sensed = now;
            wake();
        }
        boolean want = (standing() || trying && turret().isEmpty()) && now < awake && awake - now <= STAYS;
        if (want && !up && blocked()) want = false;
        // a wreck stays as it fell; and nothing moves without power or under an EMP
        boolean moves = !stopped() && energy().getEnergyStored() > 0 && (turret().isEmpty() || standing());
        // what begins to come up comes all the way, and its time to stay counts from there
        if (want && open < 1 && (moves || open > 0)) awake = now + (trying ? TRIED : STAYS);
        if (!want) trying = false;
        int then = !moves ? 0 : want ? open < 1 ? 1 : 0 : open > 0 ? -1 : 0;
        if (then < 0 && up) sink();
        if (then != 0) {
            open = Mth.clamp(open + then / (double) opensIn(), 0, 1);
            if (open < 1e-9) open = 0;
            if (open > 1 - 1e-9) open = 1;
            setChanged();
        }
        if (open == 0 && then < 0) gun().rest();
        if (open >= 1 && want && moves && !up && standing()) rise(level);
        if (then != going || then != 0 && (open == 0 || open == 1)) {
            going = open == 0 || open == 1 ? 0 : then;
            sync();
        }
    }

    /** The turret is up: it fills its place, and whoever stood there stands on it, or before it on a wall or ceiling. */
    private void rise(ServerLevel level) {
        AABB box = raisedBox();
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !e.isSpectator() && !e.noPhysics && !e.isPassenger())) {
            AABB its = e.getBoundingBox();
            Vec3 by = switch (facing()) {
                case UP -> new Vec3(0, box.maxY - its.minY, 0);
                case DOWN -> new Vec3(0, box.minY - its.maxY, 0);
                case SOUTH -> new Vec3(0, 0, box.maxZ - its.minZ);
                case NORTH -> new Vec3(0, 0, box.minZ - its.maxZ);
                case EAST -> new Vec3(box.maxX - its.minX, 0, 0);
                case WEST -> new Vec3(box.minX - its.maxX, 0, 0);
            };
            if (level.noCollision(e, its.move(by).deflate(1e-4))) e.teleportTo(e.getX() + by.x, e.getY() + by.y, e.getZ() + by.z);
        }
        up = true;
        BlockState body = ModBlocks.TURRET_BODY.get().defaultBlockState().setValue(TurretBodyBlock.FACING, facing());
        for (BlockPos at : bodies()) level.setBlock(at, body, 3);
        setChanged();
    }

    private void sink() {
        clearBody();
        up = false;
        gun().release(null);
        setChanged();
    }

    @Override
    void clearBody() {
        if (level == null || !up) return;
        clearing = true;
        for (BlockPos at : bodies()) {
            BlockState there = level.getBlockState(at);
            if (there.is(ModBlocks.TURRET_BODY.get()) && there.getValue(TurretBodyBlock.FACING) == facing()) level.removeBlock(at, false);
        }
        clearing = false;
        up = false;
    }

    @Override
    void bodyBroken() {
        if (clearing) return;
        clearBody();
        super.bodyBroken();
    }

    // ---- the turret

    /** Told as it is placed: whose it is, and how it lies. */
    void placed(@Nullable Player by, TurretMount mount) {
        turn = mount.turn();
        if (by != null) own(by);
        setChanged();
    }

    @Override
    void quarter() {
        turn = turn + 1 & 3;
        setChanged();
        sync();
    }

    /** Puts the turret {@code player} holds into the well: the small one has room for the Light Chassis alone (D862), and on the largest one's deck a Siege turret stands. */
    @Nullable
    @Override
    public Component set(ItemStack held, Player player) {
        if (siege(getBlockState()) && held.getItem() instanceof com.mrgregles.bsp_weapons.item.TurretItem && !TurretLook.siege(com.mrgregles.bsp_weapons.item.TurretItem.specOf(held))) return HiddenBaseBlock.says("siege_only");
        Component why = unfit(held, player);
        if (why != null) return why;
        if (size() == 2 && !TurretLook.mantis(com.mrgregles.bsp_weapons.item.TurretItem.specOf(held))) return HiddenBaseBlock.says("too_big");
        if (level instanceof ServerLevel server) for (BlockPos at : bodies()) if (!RegionGuard.blockPlaceAllowed(server, at, player)) return TurretBaseBlock.says("not_here");
        lay(held, player);
        return null;
    }

    @Override
    void look() {
        setChanged();
        sync();
    }

    // ---- telling, saving

    @Override
    public ModelData getModelData() {
        return disguise.model();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        how(tag);
        tag.putBoolean("Up", up);
        tag.put("Upgrades", upgrades.serializeNBT());
        if (chosen > 0) tag.putInt("Senses", chosen);
    }

    private void how(CompoundTag tag) {
        tag.putByte("Turn", (byte) turn);
        tag.putDouble("Open", open);
        disguise.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        boolean was = shut();
        super.load(tag);
        turn = tag.getByte("Turn") & 3;
        double o = tag.getDouble("Open");
        open = Double.isFinite(o) ? Mth.clamp(o, 0, 1) : 0;
        going = tag.getByte("Going");
        up = tag.getBoolean("Up");
        if (level == null || !level.isClientSide) openBefore = open;
        disguise.load(tag);
        if (tag.contains("Upgrades")) {
            ItemStackHandler in = new ItemStackHandler();
            in.deserializeNBT(tag.getCompound("Upgrades"));
            for (int i = 0; i < upgrades.getSlots(); i++) {
                ItemStack it = i < in.getSlots() ? in.getStackInSlot(i) : ItemStack.EMPTY;
                upgrades.setStackInSlot(i, it.isEmpty() || !upgrades.isItemValid(i, it) ? ItemStack.EMPTY : it.copyWithCount(1));
            }
        }
        chosen = Mth.clamp(tag.getInt("Senses"), 0, senses(size(), MOST_FURTHER));
        seen = tag.getByteArray("Fitted");
        if (was != shut()) redraw();
    }

    /** What clients get: how it looks and how its doors stand; what is inside only while it is not shut, and never whose it is (D869). */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = hushed() ? new CompoundTag() : super.getUpdateTag();
        tag.remove("Owner");
        tag.remove("OwnerName");
        how(tag);
        if (!hushed()) tag.putByteArray("Fitted", fitted());
        tag.putByte("Going", (byte) going);
        tag.putBoolean("Up", up);
        return tag;
    }

    /** On a client: the doors go on by themselves between two words of the server. */
    public void clientTick() {
        openBefore = open;
        shakeBefore = shake;
        shake = Math.max(0, shake - SETTLES);
        if (going != 0) {
            boolean was = shut();
            open = Mth.clamp(open + going / (double) opensIn(), 0, 1);
            if (was != shut()) redraw();
        }
        if (size() != 5 && stood != open && Math.abs(open - stood) <= LEAP) { // the largest one's knocks and sounds are still to come (23e)
            for (HiddenMotion.Moment m : HiddenMotion.passed(stood, open)) shake = Math.max(shake, m.knock());
            STEPS.moved(this, stood, open);
        }
        stood = open;
    }

    /** How hard the machine shakes, 0 to 1, for a client between two ticks. */
    public float shake(float partial) {
        return Mth.lerp(partial, shakeBefore, shake);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!shut()) redraw();
    }

    /** The spaces before the well leave their doors to the renderer while it is open. */
    private void redraw() {
        if (level == null || !level.isClientSide || !(getBlockState().getBlock() instanceof HiddenBaseBlock block)) return;
        for (int i = block.cells() - size() * size(); i < block.cells(); i++) {
            BlockPos at = block.cell(worldPosition, facing(), i);
            if (level.getBlockEntity(at) instanceof Disguised it) it.disguise().redraw();
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return walls().inflate(size() == 5 ? 3 : 2); // a Siege turret's barrels reach further out
    }
}
