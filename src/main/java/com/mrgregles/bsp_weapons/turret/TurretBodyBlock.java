package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.Nullable;

/** The upper half of a turret, in the space before its base: it is there only while a turret stands, draws nothing itself, gives whoever clicks it the turret's controls (D758), or the base's screen if they sneak, and passes pipes and cables on to it. Mined, it lifts the turret off; the base stays. */
public class TurretBodyBlock extends DirectionalBlock implements EntityBlock, Guarded {
    private static final VoxelShape[] SHAPES = new VoxelShape[6];

    static {
        for (Direction d : Direction.values()) {
            double a = 0.125, lo = 0, hi = 0.5; // the half the turret fills, against its base
            SHAPES[d.ordinal()] = switch (d) {
                case UP -> Shapes.box(a, lo, a, 1 - a, hi, 1 - a);
                case DOWN -> Shapes.box(a, 1 - hi, a, 1 - a, 1, 1 - a);
                case SOUTH -> Shapes.box(a, a, lo, 1 - a, 1 - a, hi);
                case NORTH -> Shapes.box(a, a, 1 - hi, 1 - a, 1 - a, 1);
                case EAST -> Shapes.box(lo, a, a, hi, 1 - a, 1 - a);
                case WEST -> Shapes.box(1 - hi, a, a, 1, 1 - a, 1 - a);
            };
        }
    }

    public TurretBodyBlock(Properties properties) {
        super(properties.dynamicShape()); // before a hidden base its shape goes by where it stands, which the game must not keep once for all
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        HiddenBaseBlockEntity hidden = hidden(level, pos, state);
        if (hidden != null) return hidden.bodyShape(pos);
        return SHAPES[state.getValue(FACING).ordinal()];
    }

    /** The hidden base whose raised turret fills this space, or null: it stands two blocks high before the doors, so there may be another of these between. */
    @Nullable
    private static HiddenBaseBlockEntity hidden(BlockGetter level, BlockPos pos, BlockState state) {
        Direction back = state.getValue(FACING).getOpposite();
        BlockPos at = pos.relative(back);
        if (level.getBlockState(at) == state) at = at.relative(back);
        HiddenBaseBlockEntity it = level.getBlockState(at).getBlock() instanceof HiddenBaseBlock ? HiddenBaseBlock.of(level, at) : null;
        return it != null && it.mount().facing() == state.getValue(FACING) && it.bodies().contains(pos) ? it : null;
    }

    /** The base this is the turret of, or null when none stands behind it. */
    @Nullable
    static TurretBaseBlockEntity base(BlockGetter level, BlockPos pos, BlockState state) {
        HiddenBaseBlockEntity hidden = hidden(level, pos, state);
        if (hidden != null) return hidden;
        BlockPos at = pos.relative(state.getValue(FACING).getOpposite());
        BlockState there = level.getBlockState(at);
        return there.is(ModBlocks.TURRET_BASE.get()) && there.getValue(FACING) == state.getValue(FACING) && level.getBlockEntity(at) instanceof TurretBaseBlockEntity be ? be : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        TurretBaseBlockEntity base = base(level, pos, state);
        if (base == null) return InteractionResult.PASS;
        if (player.isSecondaryUseActive() && !(base instanceof HiddenBaseBlockEntity)) return base.getBlockState().use(level, player, hand, hit.withPosition(base.getBlockPos()));
        if (player instanceof ServerPlayer gunner) {
            Component why = base.gun().take(gunner);
            if (why != null) player.displayClientMessage(why, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Broken, it drops its turret from the base; cleared this tick by what copies or replaces blocks, it leaves the base to its own turn. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !moving && !MachinePartBlockEntity.cleared(level, pos)) {
            TurretBaseBlockEntity base = base(level, pos, state);
            if (base != null) base.bodyBroken();
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public boolean guarded(BlockGetter level, BlockPos pos, BlockState state) {
        TurretBaseBlockEntity base = base(level, pos, state);
        return base != null && base.standing();
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        TurretBaseBlockEntity base = base(level, pos, state);
        return base != null && base.holds(player) ? 0 : Guarded.progress(state, player, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        TurretBaseBlockEntity base = base(level, pos, state);
        if (base != null && base.holds(player)) base.warn(player);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        TurretBaseBlockEntity base = base(level, pos, state);
        return base != null && base.standing() ? TurretBaseBlock.PROOF : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        TurretBaseBlockEntity base = base(level, pos, state);
        return (base == null || !base.standing()) && super.canEntityDestroy(state, level, pos, entity);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        TurretBaseBlockEntity base = base(level, pos, state);
        return base == null || base.turret().isEmpty() ? new ItemStack(ModBlocks.TURRET_BASE.get()) : base.turret().copy();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Body(pos, state);
    }

    /** Holds nothing itself; what a pipe or cable finds here is the base's. */
    public static class Body extends MachinePartBlockEntity {
        public Body(BlockPos pos, BlockState state) {
            super(ModBlocks.TURRET_BODY_ENTITY.get(), pos, state);
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            TurretBaseBlockEntity base = level == null || isRemoved() ? null : base(level, worldPosition, getBlockState());
            return base == null ? super.getCapability(cap, side) : base.getCapability(cap, side);
        }
    }
}
