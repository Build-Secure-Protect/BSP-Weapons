package com.mrgregles.bsp_weapons.turret;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

/** What one space of a hidden base looks like: a block's state for each of its six faces, or none where it shows its own plates (D864). */
public final class Disguise {
    /** What the space's model draws, by the face's number; the array is never changed once it is handed out. */
    public static final ModelProperty<BlockState[]> FACES = new ModelProperty<>();
    /** The face the model leaves out: the doors, while they are open and drawn moving. */
    public static final ModelProperty<Direction> GAP = new ModelProperty<>();
    private static final String TAG = "Disguise";
    private final BlockEntity at;
    private BlockState[] faces = new BlockState[6];

    public Disguise(BlockEntity at) {
        this.at = at;
    }

    /** Whether a block can be a disguise: whole, seen through nowhere, drawn by its model alone, and with nothing kept in it. */
    public static boolean suits(BlockState state) {
        return !(state.getBlock() instanceof Disguising) && !state.hasBlockEntity() && state.getRenderShape() == RenderShape.MODEL
                && state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Nullable
    public BlockState face(Direction side) {
        return faces[side.ordinal()];
    }

    /** What it passes for as a whole, to a foot or a map: its upper face's disguise, else the first it has. */
    @Nullable
    public BlockState whole() {
        // the upper face comes first: no space has both an upper and a lower one on the outside
        for (BlockState s : faces) if (s != null) return s;
        return null;
    }

    /** Sets a face's disguise, or takes it off with null, and tells everyone near. */
    public void set(Direction side, @Nullable BlockState to) {
        if (faces[side.ordinal()] == to || to != null && !suits(to)) return;
        faces = faces.clone();
        faces[side.ordinal()] = to;
        at.setChanged();
        Level level = at.getLevel();
        if (level != null) level.sendBlockUpdated(at.getBlockPos(), at.getBlockState(), at.getBlockState(), 2);
    }

    /** Takes it off every face. */
    public void bare() {
        for (Direction d : Direction.values()) set(d, null);
    }

    public void save(CompoundTag tag) {
        CompoundTag out = new CompoundTag();
        for (Direction d : Direction.values()) if (face(d) != null) out.put(d.getName(), NbtUtils.writeBlockState(face(d)));
        if (!out.isEmpty()) tag.put(TAG, out);
    }

    public void load(CompoundTag tag) {
        CompoundTag in = tag.getCompound(TAG);
        BlockState[] read = new BlockState[6];
        for (Direction d : Direction.values()) {
            if (!in.contains(d.getName())) continue;
            BlockState s = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), in.getCompound(d.getName()));
            if (suits(s)) read[d.ordinal()] = s; // a block of a mod that is gone reads as air
        }
        if (java.util.Arrays.equals(faces, read)) return; // nothing to draw afresh
        faces = read;
        redraw();
    }

    /** On a client: has the space's model made afresh. */
    public void redraw() {
        Level level = at.getLevel();
        if (level == null || !level.isClientSide) return;
        at.requestModelDataUpdate();
        level.sendBlockUpdated(at.getBlockPos(), at.getBlockState(), at.getBlockState(), 8);
    }

    public ModelData model() {
        ModelData.Builder worn = ModelData.builder().with(FACES, faces);
        Direction gap = at instanceof Disguised it ? it.gap() : null;
        if (gap != null) return worn.with(GAP, gap).build();
        Level level = at.getLevel();
        HiddenBaseBlockEntity base = level == null ? null : HiddenBaseBlock.of(level, at.getBlockPos());
        return (base == null || base.shut() ? worn : worn.with(GAP, base.mount().facing())).build();
    }
}
