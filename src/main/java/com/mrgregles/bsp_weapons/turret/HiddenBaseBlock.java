package com.mrgregles.bsp_weapons.turret;

import net.minecraftforge.network.NetworkHooks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

/**
 * A hidden turret base (WP-20), a cube of two or three blocks a side, or for Siege turrets five by five and three deep (WP-23), that
 * one item places whole (D863). Every space is this same block: {@code PART} numbers it, 0 being the main one, along its two level
 * ways and then along {@code FACING}, the way its doors look. {@code ACROSS} says which of the two ways the line between its doors runs. Each space wears a disguise on its outer
 * faces (D864), and to all but its owner's side it answers as the block it is disguised as (D869).
 */
public abstract class HiddenBaseBlock extends DirectionalBlock implements EntityBlock, Guarded, Disguising {
    public static final BooleanProperty ACROSS = BooleanProperty.create("across");

    /** Two blocks a side. */
    public static class Small extends HiddenBaseBlock {
        private static final IntegerProperty PART = IntegerProperty.create("part", 0, 7);

        public Small(Properties properties) {
            super(properties);
        }

        @Override
        public int size() {
            return 2;
        }

        @Override
        public IntegerProperty part() {
            return PART;
        }
    }

    /** Three blocks a side. */
    public static class Large extends HiddenBaseBlock {
        private static final IntegerProperty PART = IntegerProperty.create("part", 0, 26);

        public Large(Properties properties) {
            super(properties);
        }

        @Override
        public int size() {
            return 3;
        }

        @Override
        public IntegerProperty part() {
            return PART;
        }
    }

    /** Five blocks by five and three deep, in floors and ceilings alone (D927). */
    public static class Siege extends HiddenBaseBlock {
        private static final IntegerProperty PART = IntegerProperty.create("part", 0, 74);

        public Siege(Properties properties) {
            super(properties);
        }

        @Override
        public int size() {
            return 5;
        }

        @Override
        public int deep() {
            return 3;
        }

        @Override
        public boolean lies(Direction facing) {
            return facing.getAxis().isVertical();
        }

        @Override
        public IntegerProperty part() {
            return PART;
        }
    }

    protected HiddenBaseBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(ACROSS, false).setValue(part(), 0));
    }

    /** How many blocks it is along each side of its doors' face. */
    public abstract int size();

    /** How many blocks it is from its back to its doors. */
    public int deep() {
        return size();
    }

    /** Whether one can lie with its doors looking this way. */
    public boolean lies(Direction facing) {
        return true;
    }

    public abstract IntegerProperty part();

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACROSS, part());
    }

    static Component says(String key, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".hidden_base." + key, args);
    }

    // ---- its spaces

    /** The two ways square to {@code facing} along which its spaces are counted, both towards greater numbers. */
    public static Direction firstWay(Direction facing) {
        return facing.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
    }

    public static Direction secondWay(Direction facing) {
        return facing.getAxis().isVertical() ? Direction.SOUTH : Direction.UP;
    }

    /** Where space {@code part} is of a base whose main space is at {@code main}. */
    public BlockPos cell(BlockPos main, Direction facing, int part) {
        int n = size();
        return main.relative(firstWay(facing), part % n).relative(secondWay(facing), part / n % n).relative(facing, part / (n * n));
    }

    /** Where the main space is of the base this space, by its state, is of. */
    public BlockPos main(BlockPos pos, BlockState state) {
        int n = size(), part = state.getValue(part());
        Direction facing = state.getValue(FACING);
        return pos.relative(firstWay(facing), -(part % n)).relative(secondWay(facing), -(part / n % n)).relative(facing, -(part / (n * n)));
    }

    public int cells() {
        return size() * size() * deep();
    }

    /** Whether this side of the space is on the outside of the whole. */
    public boolean outer(BlockState state, Direction side) {
        int n = size(), part = state.getValue(part());
        Direction facing = state.getValue(FACING);
        int at = side.getAxis() == facing.getAxis() ? part / (n * n) : side.getAxis() == firstWay(facing).getAxis() ? part % n : part / n % n;
        boolean onward = side == facing || side.getAxis() != facing.getAxis() && side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return at == (onward ? (side.getAxis() == facing.getAxis() ? deep() : n) - 1 : 0);
    }

    /** What holds the base this space is of, or null where its main space is gone. */
    @Nullable
    public static HiddenBaseBlockEntity of(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof HiddenBaseBlock block)) return null;
        BlockPos main = block.main(pos, state);
        BlockState there = level.getBlockState(main);
        return there == state.setValue(block.part(), 0) && level.getBlockEntity(main) instanceof HiddenBaseBlockEntity be ? be : null;
    }

    /** Every space of the base or the Siege turret whose main space is at {@code main}; for any other block, that block alone. */
    static List<BlockPos> spaces(BlockGetter level, BlockPos main) {
        BlockState state = level.getBlockState(main);
        if (state.getBlock() instanceof SiegeTurretBlock) return SiegeTurretBlock.cells(main);
        if (!(state.getBlock() instanceof HiddenBaseBlock block)) return List.of(main);
        List<BlockPos> all = new ArrayList<>();
        for (int i = 0; i < block.cells(); i++) all.add(block.cell(main, state.getValue(FACING), i));
        return all;
    }

    /** Whether the block here is a space of the hidden base whose main space is at {@code base}, or its raised turret. */
    static boolean partOf(BlockGetter level, BlockPos at, BlockState state, BlockPos base) {
        if (state.getBlock() instanceof HiddenBaseBlock block) return block.main(at, state).equals(base);
        return state.getBlock() instanceof TurretBodyBlock && TurretBodyBlock.base(level, at, state) instanceof HiddenBaseBlockEntity be && be.getBlockPos().equals(base);
    }

    // ---- what a working turret inside does for its walls (D752)

    private static boolean defended(BlockGetter level, BlockPos pos) {
        HiddenBaseBlockEntity be = of(level, pos);
        return be != null && be.standing();
    }

    @Override
    public boolean guarded(BlockGetter level, BlockPos pos, BlockState state) {
        return defended(level, pos);
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        HiddenBaseBlockEntity be = of(level, pos);
        return be != null && be.keeps(player) ? 0 : Guarded.progress(state, player, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        HiddenBaseBlockEntity be = of(level, pos);
        if (be != null) be.warn(player);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return defended(level, pos) ? TurretBaseBlock.PROOF : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !defended(level, pos) && super.canEntityDestroy(state, level, pos, entity);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.HIDDEN_BASE_ENTITY.get()) return null;
        return level.isClientSide ? (lvl, pos, st, be) -> ((HiddenBaseBlockEntity) be).clientTick() : (lvl, pos, st, be) -> ((HiddenBaseBlockEntity) be).serverTick();
    }

    /** Whether this is a hidden base that passes, to this player, for the block it looks like: shut, and not of their side (D869). */
    public static boolean unknown(@Nullable TurretBaseBlockEntity base, @Nullable Player player) {
        return base instanceof HiddenBaseBlockEntity it && it.shut() && (player == null || !(player.level().isClientSide ? Disguising.Known.TEST.test(it.getBlockPos()) : it.mayUse(player)));
    }

    // ---- placing

    /** Why none can stand with its main space at {@code main}, or null when one can: every space free with nobody in it, and no other base touching it, not even by a corner (D754). */
    @Nullable
    Component refusal(Level level, BlockPos main, Direction facing, BlockPlaceContext ctx) {
        BlockPos far = cell(main, facing, cells() - 1);
        for (BlockPos at : BlockPos.betweenClosed(main, far)) {
            BlockState there = level.getBlockState(at);
            if (level.isOutsideBuildHeight(at) || !level.getWorldBorder().isWithinBounds(at) || !(at.equals(ctx.getClickedPos()) ? there.canBeReplaced(ctx) : there.canBeReplaced())) return says("no_room", size(), deep());
        }
        AABB whole = new AABB(main, far).expandTowards(1, 1, 1);
        if (!level.isUnobstructed(null, Shapes.create(whole))) return says("no_room", size(), deep());
        AABB round = whole.inflate(1);
        for (BlockPos at : BlockPos.betweenClosed((int) round.minX, (int) round.minY, (int) round.minZ, (int) round.maxX - 1, (int) round.maxY - 1, (int) round.maxZ - 1)) {
            if (TurretBaseBlock.holdsTurret(level.getBlockState(at))) return unknown(of(level, at), ctx.getPlayer()) ? says("not_here") : says("too_close");
        }
        if (level instanceof ServerLevel server && ctx.getPlayer() != null) {
            for (BlockPos at : BlockPos.betweenClosed(main, far)) if (!RegionGuard.blockPlaceAllowed(server, at, ctx.getPlayer())) return says("not_here");
        }
        return null;
    }

    /**
     * It stands on the face that was clicked and grows away from it, its doors on the far side. Sideways it lies as near the
     * middle of the click as it has room for, so in a hole of its own size it fits wherever the floor is clicked.
     */
    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getClickedFace(), a = firstWay(facing), b = secondWay(facing);
        BlockPos at = ctx.getClickedPos();
        Vec3 in = ctx.getClickLocation().subtract(Vec3.atLowerCornerOf(at));
        int n = size();
        double x = Math.max(0, Math.min(1, in.get(a.getAxis()))), y = Math.max(0, Math.min(1, in.get(b.getAxis())));
        List<Integer> parts = new ArrayList<>();
        for (int i = 0; i < n * n; i++) parts.add(i);
        parts.sort(Comparator.comparingDouble(i -> Math.pow(i % n + x - n / 2.0, 2) + Math.pow(i / n + y - n / 2.0, 2)));
        Component why = lies(facing) ? null : says("no_wall");
        if (why != null) parts.clear();
        for (int part : parts) {
            BlockState state = defaultBlockState().setValue(FACING, facing).setValue(part(), part)
                    .setValue(ACROSS, TurretMount.placed(facing, ctx.getHorizontalDirection()).front().getAxis() == a.getAxis());
            Component no = refusal(ctx.getLevel(), main(at, state), facing, ctx);
            if (no == null) return state;
            if (why == null) why = no;
        }
        if (ctx.getPlayer() instanceof ServerPlayer p) p.displayClientMessage(why, true);
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Direction facing = state.getValue(FACING);
        BlockPos main = main(pos, state);
        for (int part = 0; part < cells(); part++) {
            BlockPos at = cell(main, facing, part);
            if (!at.equals(pos)) level.setBlock(at, state.setValue(part(), part), 3);
        }
        if (level.getBlockEntity(main) instanceof HiddenBaseBlockEntity be) be.placed(placer instanceof Player p ? p : null, TurretMount.placed(facing, placer == null ? Direction.SOUTH : placer.getDirection()));
    }

    // ---- taking down

    /** Broken in any space, the whole goes and drops once. A space cleared this tick by what copies or replaces blocks leaves the rest to the main one's turn (D508, D509). */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        boolean goes = !state.is(newState.getBlock());
        if (goes && !moving && state.getValue(part()) == 0 && level.getBlockEntity(pos) instanceof HiddenBaseBlockEntity be) {
            be.clearBody();
            be.dropContents(level, pos);
        }
        super.onRemove(state, level, pos, newState, moving);
        if (goes) TurretLink.changed(level);
        if (!goes || moving) return;
        Direction facing = state.getValue(FACING);
        BlockPos main = main(pos, state);
        if (state.getValue(part()) == 0) {
            for (int part = 1; part < cells(); part++) {
                BlockPos at = cell(main, facing, part);
                if (level.getBlockState(at) == state.setValue(part(), part)) level.removeBlock(at, false);
            }
        } else if (!MachinePartBlockEntity.cleared(level, pos) && level.getBlockState(main) == state.setValue(part(), 0)) level.destroyBlock(main, true);
    }

    /** Taken down in creative or with the wrong tool it drops nothing, whichever of its spaces is broken. */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        super.playerWillDestroy(level, pos, state, player);
        BlockPos main = main(pos, state);
        if (!level.isClientSide && state.getValue(part()) != 0 && (player.isCreative() || !player.hasCorrectToolForDrops(state)) && of(level, pos) != null) level.removeBlock(main, false);
    }

    // ---- the disguise

    /** A full block in the hand of its own side disguises the clicked face, or with a sneak the whole side, and is not used up; with no block in the hand its screen opens. To anyone else it is the block it looks like. */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        Direction side = hit.getDirection();
        if (!outer(state, side) || !Disguising.ours(level, pos, state, player)) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof TurretItem || held.is(ModItems.TURRET_ROUND.get()) || size() == 5 && held.is(ModItems.SIEGE_SHELL.get())) return level.isClientSide ? InteractionResult.SUCCESS : fill(of(level, pos), held, player);
        if (!(held.getItem() instanceof BlockItem)) {
            if (size() == 5) return InteractionResult.PASS; // its screen is still to come (23d)
            HiddenBaseBlockEntity be = of(level, pos);
            if (player instanceof ServerPlayer sp && be != null) NetworkHooks.openScreen(sp, be, buf -> buf.writeBlockPos(be.getBlockPos()).writeByte(size()));
            return level.isClientSide ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        }
        BlockState as = player.mayBuild() ? Disguising.disguiseOf(player, hand, held, hit) : null;
        if (as == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) {
            BlockPos main = main(pos, state);
            for (int part = 0; part < cells(); part++) {
                if (outer(state.setValue(part(), part), side) && level.getBlockEntity(cell(main, state.getValue(FACING), part)) instanceof Disguised it) it.disguise().set(side, as);
            }
        } else if (level.getBlockEntity(pos) instanceof Disguised it) it.disguise().set(side, as);
        SoundType sound = as.getSoundType(level, pos, player);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
        // a client not told yet whose base it is has placed the block already: it gets its pack back as it is
        player.containerMenu.sendAllDataToRemote();
        return InteractionResult.CONSUME;
    }

    /** A finished turret goes into the well, and rounds into the rack. */
    private static InteractionResult fill(@Nullable HiddenBaseBlockEntity be, ItemStack held, Player player) {
        if (be == null) return InteractionResult.CONSUME;
        if (held.getItem() instanceof TurretItem) {
            Component why = be.set(held, player);
            if (why != null) player.displayClientMessage(why, true);
            return InteractionResult.CONSUME;
        }
        if (be.size() == 5 && !be.loads(held)) {
            player.displayClientMessage(says(be.turret().isEmpty() ? "turret_first" : "not_fired"), true);
            return InteractionResult.CONSUME;
        }
        ItemStack left = held.copy();
        for (int i = 0; i < be.rounds().getSlots() && !left.isEmpty(); i++) left = be.rounds().insertItem(i, left, false);
        if (!player.getAbilities().instabuild) held.setCount(left.getCount());
        return InteractionResult.CONSUME;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        BlockState as = target instanceof BlockHitResult hit ? Disguising.passesFor(level, pos, hit.getDirection(), player) : null;
        return as == null ? super.getCloneItemStack(state, target, level, pos, player) : as.getCloneItemStack(target, level, pos, player);
    }

    /** Joined textures and the like take each face for what it shows. */
    @Override
    public BlockState getAppearance(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side, @Nullable BlockState queryState, @Nullable BlockPos queryPos) {
        BlockState as = level.getBlockEntity(pos) instanceof Disguised it ? it.disguise().face(side) : null;
        return as == null ? state : as;
    }

    /** It sounds underfoot and under a pickaxe like what it shows. */
    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        BlockState as = Disguising.whole(level, pos);
        return as == null ? super.getSoundType(state, level, pos, entity) : as.getSoundType(level, pos, entity);
    }

    @Override
    public MapColor getMapColor(BlockState state, BlockGetter level, BlockPos pos, MapColor defaultColor) {
        BlockState as = Disguising.whole(level, pos);
        return as == null ? defaultColor : as.getMapColor(level, pos);
    }

    /** The dust of a fall is sent by its state alone, so it goes out as the disguise's. */
    @Override
    public boolean addLandingEffects(BlockState state, ServerLevel level, BlockPos pos, BlockState state2, LivingEntity entity, int numberOfParticles) {
        return Disguising.landed(level, pos, entity, numberOfParticles);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(part()) == 0 ? new HiddenBaseBlockEntity(pos, state) : new HiddenBaseCell(pos, state);
    }
}
