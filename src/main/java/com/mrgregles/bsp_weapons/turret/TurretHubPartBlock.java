package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;

/** One of the Turret Controller Hub's other five spaces: it draws nothing (the main block draws the whole console), answers as the main block does, passes on a cable's charge, and takes the console with it when it is broken. */
public class TurretHubPartBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 1, TurretHubBlock.PARTS);

    public TurretHubPartBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(PART, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    /** Where this space's main block is, or null when no machine stands there that this space is of. */
    @Nullable
    static BlockPos main(BlockGetter level, BlockPos pos, BlockState state) {
        BlockPos main = TurretHubBlock.mainPos(pos, state.getValue(FACING), state.getValue(PART));
        BlockState there = level.getBlockState(main);
        return there.is(ModBlocks.TURRET_HUB.get()) && there.getValue(FACING) == state.getValue(FACING) ? main : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos main = main(level, pos, state);
        return main == null ? InteractionResult.PASS : level.getBlockState(main).use(level, player, hand, hit.withPosition(main));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return TurretHubBlock.shape(state.getValue(FACING), state.getValue(PART));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    /** Broken, it breaks the machine; cleared this tick by what copies or replaces blocks, it leaves the main block to its own turn (D508, D509). */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !moving && !MachinePartBlockEntity.cleared(level, pos)) {
            BlockPos main = main(level, pos, state);
            if (main != null) level.destroyBlock(main, true);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(ModBlocks.TURRET_HUB.get());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** Holds nothing itself: the charge it shows is the main block's own. */
    public static class Entity extends MachinePartBlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(ModBlocks.TURRET_HUB_PART_ENTITY.get(), pos, state);
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            if (cap == ForgeCapabilities.ENERGY && level != null && !isRemoved() && level.isLoaded(TurretHubBlock.mainPos(worldPosition, getBlockState().getValue(FACING), getBlockState().getValue(PART)))) {
                BlockPos main = main(level, worldPosition, getBlockState());
                if (main != null && level.getBlockEntity(main) instanceof TurretHubBlockEntity be) return be.getCapability(cap, side);
            }
            return super.getCapability(cap, side);
        }
    }
}
