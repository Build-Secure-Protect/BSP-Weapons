package com.mrgregles.bsp_weapons.alarm;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.TurretLink;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The Alarm Beacon (D883 to D898): it stands on a floor, a wall or a ceiling and goes off when a turret joined to it finds, senses
 * or is hit by someone, or for redstone at its back, the side it is set on. While it sounds it gives a full signal on every other
 * side. The two sides are kept apart so that its own signal does not hold it on.
 */
public class AlarmBlock extends DirectionalBlock implements EntityBlock {
    /** Without power or under an EMP, watching, sounding, and set off but silenced. */
    public enum Light implements StringRepresentable {
        OFF, WATCH, SOUND, SILENT;

        /** Whether it is set off, heard or not. */
        public boolean tripped() {
            return this == SOUND || this == SILENT;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    private static final VoxelShape[] SHAPES = {
            box(1.5, 1, 1.5, 14.5, 16, 14.5), box(1.5, 0, 1.5, 14.5, 15, 14.5), box(1.5, 1.5, 1, 14.5, 14.5, 16),
            box(1.5, 1.5, 0, 14.5, 14.5, 15), box(1, 1.5, 1.5, 16, 14.5, 14.5), box(0, 1.5, 1.5, 15, 14.5, 14.5)};

    public AlarmBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(LIGHT, Light.OFF));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIGHT);
    }

    static Component says(String key, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".alarm." + key, args);
    }

    /** Whether a cable that comes {@code way} meets an alarm there: on any side but its front. */
    public static boolean meets(BlockState there, Direction way) {
        return there.getBlock() instanceof AlarmBlock && there.getValue(FACING) != way.getOpposite();
    }

    /** Whether it folds out of its place when it goes off. */
    boolean folds() {
        return false;
    }

    // ---- placing and going

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getClickedFace());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player p && level.getBlockEntity(pos) instanceof AlarmBlockEntity be) be.own(p);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this)) {
            if (level.getBlockEntity(pos) instanceof AlarmBlockEntity be && !moving) be.dropContents(level, pos);
            TurretLink.changed(level);
        }
        super.onRemove(state, level, pos, now, moving);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation by) {
        return state.setValue(FACING, by.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror by) {
        return state.rotate(by.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(FACING).ordinal()];
    }

    // ---- a click

    /** Its owner's side fits or takes out its upgrade, silences it, or hears what it is doing. */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof AlarmBlockEntity be)) return InteractionResult.CONSUME;
        ItemStack held = player.getItemInHand(hand);
        Component says = !be.mayUse(player) ? says("not_yours", be.ownerName()) : held.is(ModItems.WIRELESS_UPGRADE.get()) ? be.fit(held)
                : player.isSecondaryUseActive() ? null : be.run(AlarmBlockEntity.SILENCE, player); // one that does not sound has nothing to silence
        if (says != null) player.displayClientMessage(says, true);
        else if (player instanceof ServerPlayer to) be.open(to);
        return InteractionResult.CONSUME;
    }

    // ---- redstone: in at its back, out at every other side while it sounds

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return state.getValue(LIGHT) == Light.SOUND && side != state.getValue(FACING) ? 15 : 0; // the side is the way the asker looks, so its back is asked along its facing
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block from, BlockPos at, boolean moving) {
        super.neighborChanged(state, level, pos, from, at, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AlarmBlockEntity be) be.feel();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AlarmBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.ALARM_ENTITY.get()) return null;
        return level.isClientSide ? (lvl, pos, st, be) -> ((AlarmBlockEntity) be).clientTick() : (lvl, pos, st, be) -> ((AlarmBlockEntity) be).serverTick();
    }

    /** As the block's own model is turned for the side it faces: "up" to that side. */
    public static Matrix4f turned(Direction facing) {
        float x = facing == Direction.UP ? 0 : facing == Direction.DOWN ? 180 : 90;
        float y = facing == Direction.SOUTH ? 180 : facing == Direction.WEST ? 270 : facing == Direction.EAST ? 90 : 0;
        return new Matrix4f().rotateYXZ(-y * Mth.DEG_TO_RAD, -x * Mth.DEG_TO_RAD, 0);
    }
}
