package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/**
 * The Turret Assembler, the Ring Bay (D742): two blocks wide, two deep and two high. This block is the low front one on the
 * viewer's left and holds everything, the model included; seven {@link TurretAssemblerPartBlock}s fill the other spaces, open
 * the same screen and pass a cable's charge on. {@code FACING} is the way the console points. Breaking any block of it takes the
 * whole machine and drops this one item with what was inside.
 */
public class TurretAssemblerBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** The spaces besides this one, numbered 1 to 7 by {@link #partPos}. */
    public static final int PARTS = 7;

    public TurretAssemblerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    /** The space numbered {@code part} of a machine whose main block is at {@code pos}: bit 1 is to the viewer's right, bit 2 behind, bit 4 above. */
    public static BlockPos partPos(BlockPos pos, Direction facing, int part) {
        BlockPos at = pos;
        if ((part & 1) != 0) at = at.relative(facing.getCounterClockWise());
        if ((part & 2) != 0) at = at.relative(facing.getOpposite());
        if ((part & 4) != 0) at = at.above();
        return at;
    }

    /** The main block of the machine whose space numbered {@code part} is at {@code pos}. */
    public static BlockPos mainPos(BlockPos pos, Direction facing, int part) {
        BlockPos at = pos;
        if ((part & 1) != 0) at = at.relative(facing.getClockWise());
        if ((part & 2) != 0) at = at.relative(facing);
        if ((part & 4) != 0) at = at.below();
        return at;
    }

    /** The eight spaces as one box. */
    public static AABB box(BlockPos pos, Direction facing) {
        return new AABB(pos).minmax(new AABB(partPos(pos, facing, PARTS)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Placed only where all eight spaces are free, inside the world and with nobody standing in them. */
    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        Level level = ctx.getLevel();
        for (int part = 1; part <= PARTS; part++) {
            BlockPos at = partPos(ctx.getClickedPos(), facing, part);
            if (level.isOutsideBuildHeight(at) || !level.getWorldBorder().isWithinBounds(at) || !level.getBlockState(at).canBeReplaced(ctx)) return null;
            if (!level.isUnobstructed(part(facing, part), at, CollisionContext.empty())) return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    private static BlockState part(Direction facing, int part) {
        return ModBlocks.TURRET_ASSEMBLER_PART.get().defaultBlockState().setValue(FACING, facing).setValue(TurretAssemblerPartBlock.PART, part);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        placeParts(level, pos, state.getValue(FACING));
    }

    private static void placeParts(LevelAccessor level, BlockPos pos, Direction facing) {
        for (int part = 1; part <= PARTS; part++) level.setBlock(partPos(pos, facing, part), part(facing, part), 3);
    }

    /** Places the whole machine, its main block at {@code pos}. */
    public static void placeMachine(LevelAccessor level, BlockPos pos, Direction facing) {
        level.setBlock(pos, ModBlocks.TURRET_ASSEMBLER.get().defaultBlockState().setValue(FACING, facing), 3);
        placeParts(level, pos, facing);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof TurretAssemblerBlockEntity be) be.dropContents(level, pos);
            if (!moving) for (int part = 1; part <= PARTS; part++) {
                BlockPos at = partPos(pos, state.getValue(FACING), part);
                if (level.getBlockState(at) == part(state.getValue(FACING), part)) level.removeBlock(at, false);
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof TurretAssemblerBlockEntity be && player instanceof ServerPlayer sp) NetworkHooks.openScreen(sp, be, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TurretAssemblerBlockEntity(pos, state);
    }

    /** Only the server ticks a machine; a client's arms run by its clock. */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.TURRET_ASSEMBLER_ENTITY.get() || level.isClientSide) return null;
        return (lvl, pos, st, be) -> ((TurretAssemblerBlockEntity) be).serverTick();
    }
}
