package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import java.util.Locale;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;

/**
 * The Turret Controller Hub, the Command Arc (D807, D811): three blocks wide, one deep, a block and a half high at its sides and
 * a block and three quarters in the middle. This block is the low one in the middle and holds everything; five
 * {@link TurretHubPartBlock}s fill the other spaces. {@code FACING} is the way whoever works it stands. Each upgrade in it shows in
 * a hollow of its own, and with the lights is part of its state, so the ground's own mesh draws all of it.
 */
public class TurretHubBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** Its lights and pictures: dark, blue, or orange while one of its turrets fights. */
    public enum Light implements StringRepresentable {
        OFF, WATCH, SHOOT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    public static final BooleanProperty WIRELESS = BooleanProperty.create("wireless"), RADIUS_1 = BooleanProperty.create("radius_1"), RADIUS_2 = BooleanProperty.create("radius_2"), VOLLEY = BooleanProperty.create("volley");
    /** The spaces besides this one, numbered 1 to 5 by {@link #partPos}. */
    public static final int PARTS = 5;

    public TurretHubBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(LIGHT, Light.OFF).setValue(WIRELESS, false).setValue(RADIUS_1, false).setValue(RADIUS_2, false).setValue(VOLLEY, false));
    }

    static Component says(String key, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".turret_hub." + key, args);
    }

    // ---- its spaces

    /** The way from the middle to the column of a space: 1 is to the viewer's left, 2 to the right. */
    @Nullable
    private static Direction aside(Direction facing, int part) {
        return switch (part % 3) {
            case 1 -> facing.getClockWise();
            case 2 -> facing.getCounterClockWise();
            default -> null;
        };
    }

    /** The space numbered {@code part} of a console whose main block is at {@code pos}: 0 to 2 below, 3 to 5 above, each the middle, the left and the right. */
    public static BlockPos partPos(BlockPos pos, Direction facing, int part) {
        Direction aside = aside(facing, part);
        BlockPos at = aside == null ? pos : pos.relative(aside);
        return part >= 3 ? at.above() : at;
    }

    /** The main block of the console whose space numbered {@code part} is at {@code pos}. */
    public static BlockPos mainPos(BlockPos pos, Direction facing, int part) {
        Direction aside = aside(facing, part);
        BlockPos at = aside == null ? pos : pos.relative(aside.getOpposite());
        return part >= 3 ? at.below() : at;
    }

    private static final VoxelShape[][] SHAPES = new VoxelShape[3][4];

    /** A box of a space, its front to the south, turned to {@code facing}. */
    private static VoxelShape turned(Direction facing, double y0, double y1, double z0, double z1) {
        return switch (facing) {
            case NORTH -> Shapes.box(0, y0, 1 - z1, 1, y1, 1 - z0);
            case EAST -> Shapes.box(z0, y0, 0, z1, y1, 1);
            case WEST -> Shapes.box(1 - z1, y0, 0, 1 - z0, y1, 1);
            default -> Shapes.box(0, y0, z0, 1, y1, z1);
        };
    }

    static {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            int i = facing.get2DDataValue();
            SHAPES[0][i] = Shapes.or(turned(facing, 0, 0.8125, 0, 1), turned(facing, 0.8125, 1, 0, 0.625)); // the desk, and what stands on it behind the keys
            SHAPES[1][i] = turned(facing, 0, 0.5, 0, 0.625);
            SHAPES[2][i] = turned(facing, 0, 0.75, 0, 0.625);
        }
    }

    /** What a space is to walk into and to point at: the desk below, the screens above, lower at the sides. */
    static VoxelShape shape(Direction facing, int part) {
        return SHAPES[part < 3 ? 0 : part == 3 ? 2 : 1][facing.get2DDataValue()];
    }

    /** Whether a cable that comes {@code way} meets a console there: at its low spaces, from below, behind or beside it. */
    static boolean meets(BlockState there, Direction way) {
        boolean low = there.is(ModBlocks.TURRET_HUB.get()) || there.is(ModBlocks.TURRET_HUB_PART.get()) && there.getValue(TurretHubPartBlock.PART) < 3;
        return low && way != Direction.DOWN && way != there.getValue(FACING).getOpposite();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIGHT, WIRELESS, RADIUS_1, RADIUS_2, VOLLEY);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shape(state.getValue(FACING), 0);
    }

    /** Placed only where all six spaces are free, inside the world and with nobody standing in them. */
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
        return ModBlocks.TURRET_HUB_PART.get().defaultBlockState().setValue(FACING, facing).setValue(TurretHubPartBlock.PART, part);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        placeParts(level, pos, state.getValue(FACING));
        if (placer instanceof Player p && level.getBlockEntity(pos) instanceof TurretHubBlockEntity be) be.own(p);
    }

    private static void placeParts(LevelAccessor level, BlockPos pos, Direction facing) {
        for (int part = 1; part <= PARTS; part++) level.setBlock(partPos(pos, facing, part), part(facing, part), 3);
    }

    /** Places the whole console, its main block at {@code pos}. */
    public static void placeMachine(LevelAccessor level, BlockPos pos, Direction facing) {
        level.setBlock(pos, ModBlocks.TURRET_HUB.get().defaultBlockState().setValue(FACING, facing), 3);
        placeParts(level, pos, facing);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof TurretHubBlockEntity be) be.dropContents(level, pos);
            if (!moving) for (int part = 1; part <= PARTS; part++) {
                BlockPos at = partPos(pos, state.getValue(FACING), part);
                if (level.getBlockState(at) == part(state.getValue(FACING), part)) level.removeBlock(at, false);
            }
            TurretLink.changed(level);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    /** An upgrade in the hand goes into its hollow; sneaking with an empty hand takes the last one out; else its screen opens. */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof TurretHubBlockEntity be)) return InteractionResult.CONSUME;
        ItemStack held = player.getItemInHand(hand);
        Component said = !be.mayUse(player) ? says("not_yours", be.ownerName()) : TurretHubBlockEntity.isUpgrade(held) ? be.fit(held)
                : player.isSecondaryUseActive() && held.isEmpty() ? be.takeOut(player) : null;
        if (said != null) player.displayClientMessage(said, true);
        else if (player instanceof ServerPlayer sp) open(sp, be);
        return InteractionResult.CONSUME;
    }

    /** Opens its screen, with what it shows already in it. */
    public static void open(ServerPlayer player, TurretHubBlockEntity be) {
        NetworkHooks.openScreen(player, be, buf -> {
            buf.writeBlockPos(be.getBlockPos());
            be.view(player.serverLevel()).write(buf);
        });
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TurretHubBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.TURRET_HUB_ENTITY.get() || level.isClientSide) return null;
        return (lvl, pos, st, be) -> ((TurretHubBlockEntity) be).serverTick();
    }
}
