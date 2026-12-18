package com.mrgregles.bsp_weapons.enhancer;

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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The Weapon Enhancer's upper space: invisible (the lower block draws the whole Spire), it opens the lower block's screen and takes it with it when broken. */
public class WeaponEnhancerTopBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 16, 16);

    public WeaponEnhancerTopBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    /** The lower block's position: the space below. */
    public static BlockPos masterPos(BlockPos pos) {
        return pos.below();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos master = masterPos(pos);
        BlockState ms = level.getBlockState(master);
        if (ms.is(ModBlocks.WEAPON_ENHANCER.get())) return ms.use(level, player, hand, hit.withPosition(master));
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !moving) {
            BlockPos master = masterPos(pos);
            // something replacing this part cleared it this tick (a command, a structure, a mod copying blocks): the main block is left alone, to be moved or cleared on its own turn or to stand (D508, D509)
            boolean command = com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity.cleared(level, pos);
            if (!command && level.getBlockState(master).is(ModBlocks.WEAPON_ENHANCER.get())) level.destroyBlock(master, true);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(ModBlocks.WEAPON_ENHANCER.get());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity(pos, state);
    }

}
