package com.mrgregles.bsp_weapons.warden;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/**
 * The Faraday Warden (D409, D417, D425): one block, the Ground Anvil. Its state says how many charges it holds and how
 * many rings count, so its top, its eight lamps and its ring seats are lit by the block's own models and every client
 * sees them with nothing more sent; it gives light only while it holds a charge. Using it opens its screen.
 */
public class FaradayWardenBlock extends Block implements EntityBlock {
    public static final IntegerProperty CHARGES = IntegerProperty.create("charges", 0, Warding.MAX_CHARGES);
    public static final IntegerProperty RINGS = IntegerProperty.create("rings", 0, Warding.MAX_RINGS);
    /** The light it gives with a charge in it. */
    public static final int GLOW = 10;

    public FaradayWardenBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CHARGES, 0).setValue(RINGS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGES, RINGS);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof FaradayWardenBlockEntity be && player instanceof ServerPlayer sp) NetworkHooks.openScreen(sp, be, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FaradayWardenBlockEntity be) {
            for (int i = 0; i < be.items().getSlots(); i++) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), be.items().getStackInSlot(i));
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    /** Named so that a mod asking whether this block opens a container hears yes: Region Guard gates it as it gates a chest (D432). */
    @Nullable
    @Override
    public net.minecraft.world.MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FaradayWardenBlockEntity be ? be : null;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FaradayWardenBlockEntity(pos, state);
    }
}
