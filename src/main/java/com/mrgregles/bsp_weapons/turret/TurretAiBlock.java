package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

/**
 * The turret's AI block, a stack of lit blades (D762): a turret whose base is mounted on it, or joined to it by turret cable, works
 * by itself after the orders given here. An ordinary block model, whose lights are its state. While its turret stands, nobody but
 * the owner's side can mine it (D766).
 */
public class TurretAiBlock extends Block implements EntityBlock, Guarded {
    public enum Light implements StringRepresentable {
        OFF, WATCH, SHOOT, UNLINKED;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    /** Whether a Wireless Upgrade is in it, whose aerial then stands at a corner. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty WIRELESS = net.minecraft.world.level.block.state.properties.BooleanProperty.create("wireless");

    public TurretAiBlock(Properties properties) {
        super(properties);
        BlockState s = stateDefinition.any().setValue(LIGHT, Light.UNLINKED).setValue(WIRELESS, false);
        for (Direction d : Direction.values()) s = s.setValue(TurretCableBlock.side(d), false);
        registerDefaultState(s);
    }

    /** With a socket on every side a cable meets. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT, WIRELESS);
        for (Direction d : Direction.values()) builder.add(TurretCableBlock.side(d));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.values()) s = s.setValue(TurretCableBlock.side(d), ctx.getLevel().getBlockState(ctx.getClickedPos().relative(d)).is(ModBlocks.TURRET_CABLE.get()));
        return s;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction way, BlockState there, LevelAccessor level, BlockPos pos, BlockPos at) {
        return state.setValue(TurretCableBlock.side(way), there.is(ModBlocks.TURRET_CABLE.get()));
    }

    static Component says(String key, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".turret_ai." + key, args);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player p && level.getBlockEntity(pos) instanceof TurretAiBlockEntity be) be.own(p);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof TurretAiBlockEntity be) || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        ItemStack held = player.getItemInHand(hand);
        if (be.mayUse(player) && TurretHubBlockEntity.isUpgrade(held)) player.displayClientMessage(be.fit(held), true);
        else if (be.mayUse(player) && be.wireless() && held.isEmpty() && player.isSecondaryUseActive()) player.displayClientMessage(be.takeOut(player), true);
        else if (!be.mayUse(player)) player.displayClientMessage(says("not_yours", be.ownerName()), true);
        else NetworkHooks.openScreen(sp, be, buf -> TurretAiMenu.write(buf, be, null));
        return InteractionResult.CONSUME;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this)) {
            if (level.getBlockEntity(pos) instanceof TurretAiBlockEntity be) {
                be.dark();
                net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), be.upgrade().getStackInSlot(0)); // the thing itself: none is left behind
            }
            TurretLink.changed(level);
        }
        super.onRemove(state, level, pos, now, moving);
    }

    @Nullable
    private static TurretAiBlockEntity guarded(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TurretAiBlockEntity be && be.guarded() ? be : null;
    }

    @Override
    public boolean guarded(BlockGetter level, BlockPos pos, BlockState state) {
        return guarded(level, pos) != null;
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        TurretAiBlockEntity be = guarded(level, pos);
        return be != null && be.guards(player) ? 0 : Guarded.progress(state, player, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        TurretAiBlockEntity be = guarded(level, pos);
        if (be != null && be.guards(player)) player.displayClientMessage(TurretBaseBlock.says("shoot_it"), true);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return guarded(level, pos) != null ? TurretBaseBlock.PROOF : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return guarded(level, pos) == null && super.canEntityDestroy(state, level, pos, entity);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TurretAiBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.TURRET_AI_ENTITY.get() || level.isClientSide) return null;
        return (lvl, pos, st, be) -> ((TurretAiBlockEntity) be).serverTick();
    }
}
