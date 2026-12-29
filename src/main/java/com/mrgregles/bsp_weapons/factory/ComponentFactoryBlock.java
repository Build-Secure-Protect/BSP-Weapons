package com.mrgregles.bsp_weapons.factory;

import com.mrgregles.bsp_weapons.registry.ModBlocks;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.network.NetworkHooks;

/**
 * The Component Factory, the Twin Chambers (D826): two blocks wide, one deep and two high. This block is the low one on the
 * viewer's left and holds everything; three {@link ComponentFactoryPartBlock}s fill the other spaces. {@code FACING} is the way
 * its glass looks, and its three ports are on its back. What upgrades are in it and how its lines do are part of its state, so
 * the ground's own mesh shows them and only what moves is drawn anew.
 */
public class ComponentFactoryBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** A line's lamps: dark, slow amber while it waits, blue while it works. */
    public enum Lamp implements StringRepresentable {
        OFF, WAIT, WORK;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final BooleanProperty SECOND = BooleanProperty.create("second"), CELL_1 = BooleanProperty.create("cell_1"), CELL_2 = BooleanProperty.create("cell_2");
    public static final EnumProperty<Lamp> LINE_1 = EnumProperty.create("line_1", Lamp.class), LINE_2 = EnumProperty.create("line_2", Lamp.class);
    /** The spaces besides this one, numbered 1 to 3 by {@link #partPos}. */
    public static final int PARTS = 3;
    /** The spaces whose backs are the ports, by the same numbers with this block as 0: the one for ingredients, then those of ports 1 and 2. */
    public static final int IN = 3;
    public static final int[] OUT = {1, 0};

    public ComponentFactoryBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(SECOND, false).setValue(CELL_1, false).setValue(CELL_2, false).setValue(LINE_1, Lamp.OFF).setValue(LINE_2, Lamp.OFF));
    }

    /** The space numbered {@code part} of a machine whose main block is at {@code pos}: bit 1 is to the viewer's right, bit 2 above. */
    public static BlockPos partPos(BlockPos pos, Direction facing, int part) {
        BlockPos at = (part & 1) != 0 ? pos.relative(facing.getCounterClockWise()) : pos;
        return (part & 2) != 0 ? at.above() : at;
    }

    /** The main block of the machine whose space numbered {@code part} is at {@code pos}. */
    public static BlockPos mainPos(BlockPos pos, Direction facing, int part) {
        BlockPos at = (part & 1) != 0 ? pos.relative(facing.getClockWise()) : pos;
        return (part & 2) != 0 ? at.below() : at;
    }

    /** The four spaces as one box. */
    public static AABB box(BlockPos pos, Direction facing) {
        return new AABB(pos).minmax(new AABB(partPos(pos, facing, PARTS)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SECOND, CELL_1, CELL_2, LINE_1, LINE_2);
    }

    /** Placed only where all four spaces are free, inside the world and with nobody standing in them. */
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
        return ModBlocks.COMPONENT_FACTORY_PART.get().defaultBlockState().setValue(FACING, facing).setValue(ComponentFactoryPartBlock.PART, part);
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
        level.setBlock(pos, ModBlocks.COMPONENT_FACTORY.get().defaultBlockState().setValue(FACING, facing), 3);
        placeParts(level, pos, facing);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ComponentFactoryBlockEntity be) be.signalChanged();
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof ComponentFactoryBlockEntity be) be.dropContents(level, pos);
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
        if (level.getBlockEntity(pos) instanceof ComponentFactoryBlockEntity be && player instanceof ServerPlayer sp) NetworkHooks.openScreen(sp, be, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ComponentFactoryBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.COMPONENT_FACTORY_ENTITY.get()) return null;
        return level.isClientSide ? (lvl, pos, st, be) -> ((ComponentFactoryBlockEntity) be).clientTick() : (lvl, pos, st, be) -> ((ComponentFactoryBlockEntity) be).serverTick();
    }
}
