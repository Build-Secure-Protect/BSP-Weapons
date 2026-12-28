package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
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

import javax.annotation.Nullable;

/** One of the Turret Assembler's other seven spaces: it draws nothing (the main block draws the whole machine), opens the main block's screen, passes a cable's charge to it and takes the machine with it when broken. */
public class TurretAssemblerPartBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 1, TurretAssemblerBlock.PARTS);

    public TurretAssemblerPartBlock(Properties properties) {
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
        BlockPos main = TurretAssemblerBlock.mainPos(pos, state.getValue(FACING), state.getValue(PART));
        BlockState there = level.getBlockState(main);
        return there.is(ModBlocks.TURRET_ASSEMBLER.get()) && there.getValue(FACING) == state.getValue(FACING) ? main : null;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos main = main(level, pos, state);
        return main == null ? InteractionResult.PASS : level.getBlockState(main).use(level, player, hand, hit.withPosition(main));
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
        return new ItemStack(ModBlocks.TURRET_ASSEMBLER.get());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** Holds nothing itself; the energy it shows is the main block's own store. */
    public static class Entity extends MachinePartBlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(ModBlocks.TURRET_ASSEMBLER_PART_ENTITY.get(), pos, state);
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            if (cap == ForgeCapabilities.ENERGY && level != null && !isRemoved()) {
                BlockPos main = main(level, worldPosition, getBlockState());
                if (main != null && level.getBlockEntity(main) instanceof TurretAssemblerBlockEntity be) return be.getCapability(cap, side);
            }
            return super.getCapability(cap, side);
        }
    }
}
