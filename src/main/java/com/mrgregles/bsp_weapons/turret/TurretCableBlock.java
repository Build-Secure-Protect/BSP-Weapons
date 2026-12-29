package com.mrgregles.bsp_weapons.turret;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The twin lines between a turret's base and its AI block (D768, D769): an ordinary block model, which anyone may cut (D771). Its beads light up while a turret answers along it. */
public class TurretCableBlock extends Block {
    public enum Light implements StringRepresentable {
        OFF, WATCH, SHOOT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);
    /** A bend, an end or a crossing, which has a box in its middle; a straight run has a bracket. */
    public static final BooleanProperty JOINT = BooleanProperty.create("joint");
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    static {
        for (int i = 0; i < 64; i++) {
            VoxelShape s = Shapes.box(0.3, 0.3, 0.3, 0.7, 0.7, 0.7);
            for (Direction d : Direction.values()) {
                if ((i >> d.ordinal() & 1) == 0) continue;
                double lo = 0.3125, hi = 0.6875;
                s = Shapes.or(s, switch (d) {
                    case DOWN -> Shapes.box(lo, 0, lo, hi, lo, hi);
                    case UP -> Shapes.box(lo, hi, lo, hi, 1, hi);
                    case NORTH -> Shapes.box(lo, lo, 0, hi, hi, lo);
                    case SOUTH -> Shapes.box(lo, lo, hi, hi, hi, 1);
                    case WEST -> Shapes.box(0, lo, lo, lo, hi, hi);
                    case EAST -> Shapes.box(hi, lo, lo, 1, hi, hi);
                });
            }
            SHAPES[i] = s;
        }
    }

    public TurretCableBlock(Properties properties) {
        super(properties);
        BlockState s = stateDefinition.any().setValue(LIGHT, Light.OFF).setValue(JOINT, true);
        for (Direction d : Direction.values()) s = s.setValue(side(d), false);
        registerDefaultState(s);
    }

    public static BooleanProperty side(Direction d) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(d);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT, JOINT);
        for (Direction d : Direction.values()) builder.add(side(d));
    }

    private static BlockState joint(BlockState s) {
        int n = 0;
        boolean through = false;
        for (Direction d : Direction.values()) {
            if (!s.getValue(side(d))) continue;
            n++;
            through |= s.getValue(side(d.getOpposite()));
        }
        return s.setValue(JOINT, n != 2 || !through);
    }

    /** The state of a cable lying here, by what is round it. */
    public BlockState lying(BlockGetter level, BlockPos pos) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.values()) s = s.setValue(side(d), TurretLink.joins(level.getBlockState(pos.relative(d)), d));
        return joint(s);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return lying(ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction way, BlockState there, LevelAccessor level, BlockPos pos, BlockPos at) {
        return joint(state.setValue(side(way), TurretLink.joins(there, way)));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        super.onRemove(state, level, pos, now, moving);
        if (!now.is(this)) TurretLink.changed(level);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int i = 0;
        for (Direction d : Direction.values()) if (state.getValue(side(d))) i |= 1 << d.ordinal();
        return SHAPES[i];
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
