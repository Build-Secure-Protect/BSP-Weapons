package com.mrgregles.bsp_weapons.turret;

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
    /** Ticks it stays up after the last reason to, and between two times it feels for someone. */
    public static final int STAYS = 100, FEELS = 10;
    /** What a hit does to a turret that is not up (D868). */
    private static final double SHUT_SHARE = 0.5;
    /** Half the turret's width and its height over the doors, in blocks. */
    private static final double HALF = 0.375, HIGH = 1.5;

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

    public HiddenBaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.HIDDEN_BASE_ENTITY.get(), pos, state);
    }

    /** Ticks from shut to up with this many Deployment Upgrades. */
    public static int openTicks(int upgrades) {
        return SLOWEST - QUICKER * Mth.clamp(upgrades, 0, MOST_QUICKER);
    }

    /** Blocks it senses with this many Detection Upgrades. */
    public static int senses(int upgrades) {
        return SENSES + FURTHER * Mth.clamp(upgrades, 0, MOST_FURTHER);
    }

    // ---- its shape

    public int size() {
        return getBlockState().getBlock() instanceof HiddenBaseBlock block ? block.size() : 2;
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
        return along(size() / 2.0);
    }

    @Override
    public Vec3 stand() {
        return along(size() + 0.5);
    }

    private AABB walls() {
        return new AABB(worldPosition).minmax(new AABB(((HiddenBaseBlock) getBlockState().getBlock()).cell(worldPosition, facing(), size() * size() * size() - 1)));
    }

    /** The space the raised turret fills. */
    private AABB raisedBox() {
        Vec3 from = along(size()), to = along(size() + HIGH);
        Vec3 wide = new Vec3(facing().getAxis() == Direction.Axis.X ? 0 : HALF, facing().getAxis() == Direction.Axis.Y ? 0 : HALF, facing().getAxis() == Direction.Axis.Z ? 0 : HALF);
        return new AABB(from.subtract(wide), to.add(wide)).minmax(new AABB(from.add(wide), to.subtract(wide)));
    }

    /** Every space of it. */
    public List<BlockPos> spaces() {
        return level == null ? List.of(worldPosition) : HiddenBaseBlock.spaces(level, worldPosition);
    }

    /** The spaces right before the doors: one of them blocked keeps them shut. */
    private List<BlockPos> before() {
        List<BlockPos> all = new ArrayList<>();
        for (int i = 0; i < size() * size(); i++) all.add(worldPosition.relative(HiddenBaseBlock.firstWay(facing()), i % size()).relative(HiddenBaseBlock.secondWay(facing()), i / size()).relative(facing(), size()));
        return all;
    }

    /** The spaces the raised turret takes up, the lower ones first. */
    public List<BlockPos> bodies() {
        List<BlockPos> low = size() == 2 ? before() : List.of(before().get(4)), all = new ArrayList<>(low);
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
        return up ? stand() : middle();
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

    private void wake() {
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
        else if (Math.floorMod(now + worldPosition.hashCode(), FEELS) == 0 && standing() && mind().senses(level, middle(), senses(0))) wake();
        boolean want = standing() && now < awake && awake - now <= STAYS;
        if (want && !up && blocked()) want = false;
        // a wreck stays as it fell; and nothing moves without power or under an EMP
        boolean moves = !stopped() && energy().getEnergyStored() > 0 && (turret().isEmpty() || standing());
        // what begins to come up comes all the way, and its time to stay counts from there
        if (want && open < 1 && (moves || open > 0)) wake();
        int then = !moves ? 0 : want ? open < 1 ? 1 : 0 : open > 0 ? -1 : 0;
        if (then < 0 && up) sink();
        if (then != 0) {
            open = Mth.clamp(open + then / (double) openTicks(0), 0, 1);
            if (open < 1e-9) open = 0;
            if (open > 1 - 1e-9) open = 1;
            setChanged();
        }
        if (open == 0 && then < 0) gun().rest();
        if (open >= 1 && want && moves && !up) rise(level);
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

    /** Puts the turret {@code player} holds into the well: the small one has room for the Light Chassis alone (D862). */
    @Nullable
    @Override
    public Component set(ItemStack held, Player player) {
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
        if (was != shut()) redraw();
    }

    /** What clients get: how it looks and how its doors stand; what is inside only while it is not shut, and never whose it is (D869). */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = hushed() ? new CompoundTag() : super.getUpdateTag();
        tag.remove("Owner");
        tag.remove("OwnerName");
        how(tag);
        tag.putByte("Going", (byte) going);
        tag.putBoolean("Up", up);
        return tag;
    }

    /** On a client: the doors go on by themselves between two words of the server. */
    void clientTick() {
        openBefore = open;
        if (going == 0) return;
        boolean was = shut();
        open = Mth.clamp(open + going / (double) openTicks(0), 0, 1);
        if (was != shut()) redraw();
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
        return walls().inflate(2);
    }
}
