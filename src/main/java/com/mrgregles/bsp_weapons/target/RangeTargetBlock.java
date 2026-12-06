package com.mrgregles.bsp_weapons.target;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * The Range Target (D281, D291, D292, D299, D301, D302): a block that reads what lands on it. A shot or a swing is
 * written into its block entity, and it gives a redstone signal for a second, 1 at a face's edge to 15 at its centre.
 * No shot's block damage ever breaks it (the {@code shot_proof} tag); a pickaxe does, as it breaks any block.
 */
public class RangeTargetBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty POWER = BlockStateProperties.POWER;
    /** Ticks the signal lasts after the latest hit. */
    public static final int SIGNAL_TICKS = 20;

    public RangeTargetBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RangeTargetBlockEntity(pos, state);
    }

    /** The signal a hit at this point of this face gives: 15 at the face's centre, falling to 1 at its edge, as the game's own target. */
    public static int signalAt(Direction face, Vec3 at) {
        double x = Math.abs(Mth.frac(at.x) - 0.5), y = Math.abs(Mth.frac(at.y) - 0.5), z = Math.abs(Mth.frac(at.z) - 0.5);
        double off = face.getAxis() == Direction.Axis.Y ? Math.max(x, z) : face.getAxis() == Direction.Axis.Z ? Math.max(x, y) : Math.max(y, z);
        return Math.max(1, Mth.ceil(15 * Mth.clamp((0.5 - off) / 0.5, 0, 1)));
    }

    @Override
    public void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        if (!level.isClientSide && level.getBlockEntity(hit.getBlockPos()) instanceof RangeTargetBlockEntity target) target.shot(projectile, hit);
    }

    /** A swing (D301): the game tells a block it was struck when a player starts on it. */
    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RangeTargetBlockEntity target) target.swing(player);
    }

    /** An empty hand clears the figures (D283). */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RangeTargetBlockEntity target) target.clear();
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return state.getValue(POWER);
    }

    /** The signal ends a second after the latest hit. */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(POWER) == 0) return;
        long left = level.getBlockEntity(pos) instanceof RangeTargetBlockEntity target ? target.signalUntil() - level.getGameTime() : 0;
        if (left > 0) level.scheduleTick(pos, this, (int) Math.min(left, SIGNAL_TICKS));
        else level.setBlock(pos, state.setValue(POWER, 0), 3);
    }

    /** A target set down already giving a signal (by a command or a structure) stops after a second. */
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide && !state.is(old.getBlock()) && state.getValue(POWER) > 0 && !level.getBlockTicks().hasScheduledTick(pos, this)) level.scheduleTick(pos, this, SIGNAL_TICKS);
    }
}
