package com.mrgregles.bsp_weapons.factory;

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
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;

/** One of the Component Factory's other three spaces: it draws nothing (the main block draws the whole machine), opens the main block's screen, passes on a cable's charge, a port's items and a redstone signal, and takes the machine with it when broken. */
public class ComponentFactoryPartBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 1, ComponentFactoryBlock.PARTS);

    public ComponentFactoryPartBlock(Properties properties) {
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
        BlockPos main = ComponentFactoryBlock.mainPos(pos, state.getValue(FACING), state.getValue(PART));
        BlockState there = level.getBlockState(main);
        return there.is(ModBlocks.COMPONENT_FACTORY.get()) && there.getValue(FACING) == state.getValue(FACING) ? main : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos main = main(level, pos, state);
        return main == null ? InteractionResult.PASS : level.getBlockState(main).use(level, player, hand, hit.withPosition(main));
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (level.isClientSide) return;
        BlockPos main = main(level, pos, state);
        if (main != null && level.getBlockEntity(main) instanceof ComponentFactoryBlockEntity be) be.signalChanged();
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
        return new ItemStack(ModBlocks.COMPONENT_FACTORY.get());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** Holds nothing itself: the charge and the port it shows are the main block's own. */
    public static class Entity extends MachinePartBlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(ModBlocks.COMPONENT_FACTORY_PART_ENTITY.get(), pos, state);
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            if ((cap == ForgeCapabilities.ENERGY || cap == ForgeCapabilities.ITEM_HANDLER) && level != null && !isRemoved()) {
                BlockPos main = main(level, worldPosition, getBlockState());
                if (main != null && level.getBlockEntity(main) instanceof ComponentFactoryBlockEntity be) return be.capability(cap, side, getBlockState().getValue(PART));
            }
            return super.getCapability(cap, side);
        }
    }
}
