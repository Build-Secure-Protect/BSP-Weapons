package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

/**
 * The base a turret stands on (D700): placed first on a floor, wall or ceiling, it holds the rounds and the charge, and a finished
 * turret is then set on it. An ordinary block model, like stone; {@code LIGHT} gives it the Mantis's legs under a turret on a Light
 * Chassis (D720). Only its owner and their team may use it (D751), and while a turret stands nobody else can mine it (D752).
 */
public class TurretBaseBlock extends DirectionalBlock implements EntityBlock, Guarded {
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);
    public static final BooleanProperty LIGHT = BooleanProperty.create("light");
    /** What a base under a turret, and the turret itself, stand up to: any blast, for a turret is brought down by being shot. */
    static final float PROOF = 3600000;
    private static final VoxelShape[] SHAPES = new VoxelShape[6];

    static {
        for (Direction d : Direction.values()) {
            double h = 0.5625;
            SHAPES[d.ordinal()] = switch (d) {
                case UP -> Shapes.box(0, 0, 0, 1, h, 1);
                case DOWN -> Shapes.box(0, 1 - h, 0, 1, 1, 1);
                case SOUTH -> Shapes.box(0, 0, 0, 1, 1, h);
                case NORTH -> Shapes.box(0, 0, 1 - h, 1, 1, 1);
                case EAST -> Shapes.box(0, 0, 0, h, 1, 1);
                case WEST -> Shapes.box(1 - h, 0, 0, 1, 1, 1);
            };
        }
    }

    public TurretBaseBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(TURN, 0).setValue(LIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TURN, LIGHT);
    }

    public static TurretMount mount(BlockState state) {
        return TurretMount.of(state.getValue(FACING), state.getValue(TURN));
    }

    /** The state of a base with this mount and no turret. */
    public static BlockState standing(TurretMount mount) {
        return ModBlocks.TURRET_BASE.get().defaultBlockState().setValue(FACING, mount.facing()).setValue(TURN, mount.turn());
    }

    static boolean manned(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be && !be.turret().isEmpty();
    }

    /** Whether a turret stands here that still works: a wreck protects neither itself nor its base (D778). */
    static boolean defended(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be && be.standing();
    }

    /** The whole block under a turret, whose lower half fills it; an empty base only as high as it is. */
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return manned(level, pos) ? Shapes.block() : SHAPES[state.getValue(FACING).ordinal()];
    }

    /** Why no base may be placed here, or null when one may: the space before it must be free (D753) and no other base may touch it, not even by a corner (D754). */
    @Nullable
    public static Component cannotStand(LevelReader level, BlockPos pos, Direction facing) {
        return cannotStand(level, pos, facing, null);
    }

    /** As it is said to this player: near a hidden base that is not of their side it does not say that a base is there. */
    @Nullable
    static Component cannotStand(LevelReader level, BlockPos pos, Direction facing, @Nullable Player player) {
        BlockPos before = pos.relative(facing);
        if (level.isOutsideBuildHeight(before) || !level.getWorldBorder().isWithinBounds(before) || !level.getBlockState(before).canBeReplaced()) return says("no_room");
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (at.equals(pos) || !holdsTurret(level.getBlockState(at))) continue;
            return player != null && HiddenBaseBlock.unknown(TurretBaseBlockEntity.of(level, at), player) ? says("not_here") : says("too_close");
        }
        return null;
    }

    /** Whether this is a base of any kind, or a Siege turret, which is its own; no two may touch. */
    static boolean holdsTurret(BlockState state) {
        return isBase(state) || state.getBlock() instanceof SiegeTurretBlock;
    }

    /** Whether this is a base of any kind that an AI block, a cable or a Hub is joined to. */
    static boolean isBase(BlockState state) {
        return state.is(ModBlocks.TURRET_BASE.get()) || state.getBlock() instanceof HiddenBaseBlock;
    }

    static Component says(String key, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".turret_base." + key, args);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getClickedFace();
        Component why = cannotStand(ctx.getLevel(), ctx.getClickedPos(), facing, ctx.getPlayer());
        if (why != null) {
            if (ctx.getPlayer() instanceof ServerPlayer p) p.displayClientMessage(why, true);
            return null;
        }
        return standing(TurretMount.placed(facing, ctx.getHorizontalDirection()));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player p && level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be) be.own(p);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be) || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        if (!be.mayUse(player)) {
            player.displayClientMessage(says("not_yours", be.ownerName()), true);
            return InteractionResult.CONSUME;
        }
        if (held.getItem() instanceof TurretItem && be.turret().isEmpty()) {
            Component why = be.set(held, player);
            if (why != null) player.displayClientMessage(why, true);
            return InteractionResult.CONSUME;
        }
        NetworkHooks.openScreen(sp, be, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            TurretLink.changed(level);
            boolean stood = manned(level, pos);
            if (level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be) be.dropContents(level, pos);
            super.onRemove(state, level, pos, newState, moving);
            BlockPos before = pos.relative(state.getValue(FACING));
            BlockState body = level.getBlockState(before);
            if (stood && !moving && body.is(ModBlocks.TURRET_BODY.get()) && body.getValue(FACING) == state.getValue(FACING)) level.removeBlock(before, false);
            return;
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public boolean guarded(BlockGetter level, BlockPos pos, BlockState state) {
        return defended(level, pos);
    }

    /** Nobody but the owner's side makes any headway on a base under a turret. */
    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be && be.keeps(player) ? 0 : Guarded.progress(state, player, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof TurretBaseBlockEntity be) be.warn(player);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return defended(level, pos) ? PROOF : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !defended(level, pos) && super.canEntityDestroy(state, level, pos, entity);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TurretBaseBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.TURRET_BASE_ENTITY.get() || level.isClientSide) return null;
        return (lvl, pos, st, be) -> ((TurretBaseBlockEntity) be).serverTick();
    }
}
