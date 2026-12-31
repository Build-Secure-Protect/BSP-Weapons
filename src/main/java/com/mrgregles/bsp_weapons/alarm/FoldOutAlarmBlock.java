package com.mrgregles.bsp_weapons.alarm;

import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.Disguising;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Fold-out Alarm (D891, D896, D897): it takes a block's place in a floor, a wall or a ceiling, level with it, and folds out
 * when it goes off. Shut, it can wear any full block's look, and to anyone but its owner's side it is that block. A block before
 * it keeps it shut; it sounds all the same.
 */
public class FoldOutAlarmBlock extends AlarmBlock implements Disguising {
    public static final BooleanProperty OUT = BooleanProperty.create("out");

    public FoldOutAlarmBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(OUT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OUT);
    }

    @Override
    boolean folds() {
        return true;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.block();
    }

    // ---- its disguise

    @Override
    public BlockPos main(BlockPos pos, BlockState state) {
        return pos;
    }

    @Override
    public boolean outer(BlockState state, Direction side) {
        return true;
    }

    private static boolean worn(BlockGetter level, BlockPos pos) {
        return Disguising.whole(level, pos) != null;
    }

    /** A full block in the hand of its own side gives it that block's look, and is not used up. To anyone else it is, once disguised, the block it looks like. */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean ours = Disguising.ours(level, pos, state, player);
        if (!ours && worn(level, pos)) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof BlockItem)) return super.use(state, level, pos, player, hand, hit);
        BlockState as = ours && player.mayBuild() ? Disguising.disguiseOf(player, hand, held, hit) : null;
        if (as == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof Disguised it) for (Direction side : Direction.values()) it.disguise().set(side, as);
        SoundType sound = as.getSoundType(level, pos, player);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
        player.containerMenu.sendAllDataToRemote(); // a client not told yet whose it is has placed the block already
        return InteractionResult.CONSUME;
    }

    /** Dust does not turn towards one that is disguised; the signal is there all the same. */
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction side) {
        return side != null && !worn(level, pos);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        BlockState as = target instanceof BlockHitResult hit ? Disguising.passesFor(level, pos, hit.getDirection(), player) : null;
        return as == null ? super.getCloneItemStack(state, target, level, pos, player) : as.getCloneItemStack(target, level, pos, player);
    }

    @Override
    public BlockState getAppearance(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side, @Nullable BlockState queryState, @Nullable BlockPos queryPos) {
        BlockState as = level.getBlockEntity(pos) instanceof Disguised it ? it.disguise().face(side) : null;
        return as == null ? state : as;
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        BlockState as = Disguising.whole(level, pos);
        return as == null ? super.getSoundType(state, level, pos, entity) : as.getSoundType(level, pos, entity);
    }

    @Override
    public MapColor getMapColor(BlockState state, BlockGetter level, BlockPos pos, MapColor defaultColor) {
        BlockState as = Disguising.whole(level, pos);
        return as == null ? defaultColor : as.getMapColor(level, pos);
    }

    @Override
    public boolean addLandingEffects(BlockState state, ServerLevel level, BlockPos pos, BlockState state2, LivingEntity entity, int numberOfParticles) {
        return Disguising.landed(level, pos, entity, numberOfParticles);
    }
}
