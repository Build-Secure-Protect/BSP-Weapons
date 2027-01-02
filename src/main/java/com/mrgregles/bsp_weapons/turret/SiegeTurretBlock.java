package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A Siege turret in the world (WP-21): three blocks wide, three deep and two high, its foot among them, placed whole by its own item
 * and on floors only. Every space is this same block: {@code PART} numbers it, 0 being the one in the middle below, which holds
 * everything, draws the foot by {@code LOOK} and points to {@code FACING}. The other spaces do not go by those two.
 */
public class SiegeTurretBlock extends Block implements EntityBlock, Guarded {
    public static final int CELLS = 18;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, CELLS - 1);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<Look> LOOK = EnumProperty.create("look", Look.class);

    /** Which of the three machines it is: that of its chassis. */
    public enum Look implements StringRepresentable {
        DREADNOUGHT, BREECH, TRIDENT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Above its foot the machine fills less the further out a space is: as far as its house reaches as it turns. */
    static final double HIGH = 15 / 16.0;
    private static final double SIDE = 14 / 16.0, CORNER = 10 / 16.0;
    private static final VoxelShape[] SHAPES = new VoxelShape[CELLS];

    static {
        for (int part = 0; part < CELLS; part++) {
            BlockPos at = offset(part);
            boolean corner = at.getX() != 0 && at.getZ() != 0;
            double far = corner ? CORNER : SIDE;
            SHAPES[part] = at.getY() == 0 ? Shapes.block() : Shapes.box(at.getX() < 0 ? 1 - far : 0, 0, at.getZ() < 0 ? 1 - far : 0, at.getX() > 0 ? far : 1, HIGH, at.getZ() > 0 ? far : 1);
        }
    }

    public SiegeTurretBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, 0).setValue(FACING, Direction.SOUTH).setValue(LOOK, Look.DREADNOUGHT));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, FACING, LOOK);
    }

    static Component says(String key, Object... args) {
        return Component.translatable("message." + BspWeapons.MODID + ".siege_turret." + key, args);
    }

    // ---- its spaces

    /** Where space {@code part} is, from the main one: the nine below first, the middle one of them being the first of all. */
    static BlockPos offset(int part) {
        int floor = part % 9, at = floor == 0 ? 4 : floor <= 4 ? floor - 1 : floor;
        return new BlockPos(at % 3 - 1, part / 9, at / 3 - 1);
    }

    /** All eighteen of its spaces. */
    static List<BlockPos> cells(BlockPos main) {
        List<BlockPos> all = new ArrayList<>();
        for (int part = 0; part < CELLS; part++) all.add(main.offset(offset(part)));
        return all;
    }

    static BlockPos main(BlockPos pos, BlockState state) {
        return pos.subtract(offset(state.getValue(PART)));
    }

    /** What holds the turret this space is of, or null where its main space is gone. */
    @Nullable
    public static SiegeTurretBlockEntity of(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof SiegeTurretBlock)) return null;
        BlockPos main = main(pos, state);
        BlockState there = level.getBlockState(main);
        return there.getBlock() == state.getBlock() && there.getValue(PART) == 0 && level.getBlockEntity(main) instanceof SiegeTurretBlockEntity be ? be : null;
    }

    private static boolean defended(BlockGetter level, BlockPos pos) {
        SiegeTurretBlockEntity be = of(level, pos);
        return be != null && be.standing();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(PART)];
    }

    // ---- placing

    /** Why none can stand with its main space at {@code main}, or null: a floor under its middle, every space free with nobody in it, and no base or other Siege turret touching it, not even by a corner. */
    @Nullable
    private static Component refusal(Level level, BlockPos main, BlockPlaceContext ctx) {
        BlockPos low = main.offset(-1, 0, -1), high = main.offset(1, 1, 1);
        for (BlockPos at : BlockPos.betweenClosed(low, high)) {
            if (level.isOutsideBuildHeight(at) || !level.getWorldBorder().isWithinBounds(at)) return says("no_room");
            BlockState there = level.getBlockState(at);
            if (!(at.equals(ctx.getClickedPos()) ? there.canBeReplaced(ctx) : there.canBeReplaced())) return says("no_room");
        }
        if (!level.getBlockState(main.below()).isFaceSturdy(level, main.below(), Direction.UP)) return says("no_floor");
        if (!level.isUnobstructed(null, Shapes.create(new AABB(low, high).expandTowards(1, 1, 1)))) return says("no_room");
        for (BlockPos at : BlockPos.betweenClosed(low.offset(-1, -1, -1), high.offset(1, 1, 1))) {
            if (!TurretBaseBlock.holdsTurret(level.getBlockState(at))) continue;
            return HiddenBaseBlock.unknown(TurretBaseBlockEntity.of(level, at), ctx.getPlayer()) ? TurretBaseBlock.says("not_here") : TurretBaseBlock.says("too_close");
        }
        if (level instanceof ServerLevel server && ctx.getPlayer() != null) {
            for (BlockPos at : BlockPos.betweenClosed(low, high)) if (!RegionGuard.blockPlaceAllowed(server, at, ctx.getPlayer())) return TurretBaseBlock.says("not_here");
        }
        return null;
    }

    /**
     * Sets a Siege turret down whole where {@code held} was used, its front the way its player looks: the refusal, or null when it
     * stands. Its middle is as near the click as there is room for. The game itself asks other mods about all its spaces at once.
     */
    @Nullable
    public static Component place(BlockPlaceContext ctx, ItemStack held) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        if (player == null || ctx.getClickedFace() != Direction.UP && !ctx.replacingClickedOnBlock()) return says("floor");
        if (com.mrgregles.bsp_weapons.compat.BspCore.isKit(held)) return TurretBaseBlock.says("kit");
        TurretSpec spec = com.mrgregles.bsp_weapons.item.TurretItem.specOf(held);
        if (spec == null || !TurretLook.siege(spec) || !TurretValidation.isValid(spec)) return TurretBaseBlock.says("no_build");
        BlockPos clicked = ctx.getClickedPos();
        Vec3 in = ctx.getClickLocation();
        List<BlockPos> mains = new ArrayList<>();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) mains.add(clicked.offset(x, 0, z));
        mains.sort(Comparator.comparingDouble(p -> Math.pow(p.getX() + 0.5 - in.x, 2) + Math.pow(p.getZ() + 0.5 - in.z, 2)));
        Component why = null;
        for (BlockPos main : mains) {
            Component no = refusal(level, main, ctx);
            if (no == null) {
                BlockState state = ModBlocks.SIEGE_TURRET.get().defaultBlockState();
                level.setBlock(main, state.setValue(FACING, ctx.getHorizontalDirection()).setValue(LOOK, SiegeLook.look(spec)), 3);
                for (int part = 1; part < CELLS; part++) level.setBlock(main.offset(offset(part)), state.setValue(PART, part), 3);
                if (level.getBlockEntity(main) instanceof SiegeTurretBlockEntity be) be.placed(held, player);
                return null;
            }
            if (why == null) why = no;
        }
        return why;
    }

    // ---- what joins it

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) TurretLink.changed(level);
    }

    // ---- taking down

    /** Broken in any space, the whole goes and its turret drops once. A space cleared this tick by what copies or replaces blocks leaves the rest to the main one's turn (D508, D509); one taken back because another mod forbade it drops nothing. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        boolean goes = !state.is(newState.getBlock()), drops = goes && !moving && !level.restoringBlockSnapshots, first = state.getValue(PART) == 0;
        if (goes) TurretLink.changed(level);
        if (drops && first && level.getBlockEntity(pos) instanceof SiegeTurretBlockEntity be) be.dropContents(level, pos);
        super.onRemove(state, level, pos, newState, moving);
        if (!drops) return;
        BlockPos main = main(pos, state);
        if (first) {
            for (int part = 1; part < CELLS; part++) {
                BlockPos at = main.offset(offset(part));
                BlockState there = level.getBlockState(at);
                if (there.is(this) && there.getValue(PART) == part) level.removeBlock(at, false);
            }
        } else if (!MachinePartBlockEntity.cleared(level, pos)) {
            BlockState there = level.getBlockState(main);
            if (there.is(this) && there.getValue(PART) == 0) level.removeBlock(main, false);
        }
    }

    // ---- what a working one does for its own blocks (D752)

    @Override
    public boolean guarded(BlockGetter level, BlockPos pos, BlockState state) {
        return defended(level, pos);
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        SiegeTurretBlockEntity be = of(level, pos);
        return be != null && be.keeps(player) ? 0 : Guarded.progress(state, player, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        SiegeTurretBlockEntity be = of(level, pos);
        if (be != null) be.warn(player);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return defended(level, pos) ? TurretBaseBlock.PROOF : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !defended(level, pos) && super.canEntityDestroy(state, level, pos, entity);
    }

    // ---- using it

    /** Whether this is a space of the Siege turret whose main one is {@code base}. */
    static boolean partOf(BlockPos at, BlockState state, BlockPos base) {
        return state.getBlock() instanceof SiegeTurretBlock && Math.abs(at.getX() - base.getX()) <= 1 && Math.abs(at.getZ() - base.getZ()) <= 1 && (at.getY() == base.getY() || at.getY() == base.getY() + 1);
    }

    /** For its own side: Siege Shells in hand go into its rack, an empty hand takes its controls, and sneaking or with anything else in hand its screen opens. */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        SiegeTurretBlockEntity be = of(level, pos);
        if (be == null) return InteractionResult.CONSUME;
        ItemStack held = player.getItemInHand(hand);
        if (be.mayUse(player) && !held.is(ModItems.SIEGE_SHELL.get()) && (!held.isEmpty() || player.isShiftKeyDown()) && player instanceof net.minecraft.server.level.ServerPlayer user) {
            net.minecraftforge.network.NetworkHooks.openScreen(user, be, be.getBlockPos());
            return InteractionResult.CONSUME;
        }
        Component said = !be.mayUse(player) ? TurretBaseBlock.says("not_yours", be.ownerName()) : held.is(ModItems.SIEGE_SHELL.get()) ? be.load(held, player)
                : player instanceof net.minecraft.server.level.ServerPlayer gunner ? be.gun().take(gunner) : be.tells();
        if (said != null) player.displayClientMessage(said, true);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        SiegeTurretBlockEntity be = of(level, pos);
        return be == null || be.turret().isEmpty() ? ModItems.SIEGE_TURRET.get().plain() : be.turret().copy();
    }

    /** Only the middle one below has a model: the foot. */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == 0 ? new SiegeTurretBlockEntity(pos, state) : new Cell(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModBlocks.SIEGE_TURRET_ENTITY.get()) return null;
        return level.isClientSide ? (lvl, pos, st, be) -> ((SiegeTurretBlockEntity) be).clientTick() : (lvl, pos, st, be) -> ((SiegeTurretBlockEntity) be).serverTick();
    }

    /** Any space but the main one. It holds nothing itself; what a pipe or cable finds here is the turret's. */
    public static class Cell extends MachinePartBlockEntity {
        public Cell(BlockPos pos, BlockState state) {
            super(ModBlocks.SIEGE_TURRET_CELL.get(), pos, state);
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            // a pipe that asks here each tick must not keep the next chunk loaded
            SiegeTurretBlockEntity be = level == null || isRemoved() || !level.isLoaded(main(worldPosition, getBlockState())) ? null : of(level, worldPosition);
            return be == null ? super.getCapability(cap, side) : be.getCapability(cap, side);
        }
    }
}
