package com.mrgregles.bsp_weapons.machine;

import com.mrgregles.bsp_weapons.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/**
 * Held by the second block of a two-block machine for one thing only (D508, D509): what copies blocks and then replaces
 * them clears each one first (the game's /clone, /setblock and /fill other than in destroy mode, structures placing a
 * block with data, and other mods doing the same: Region Guard's plots, Create's and Mekanism's operator commands, a
 * ship being assembled), and this part may be replaced before its main block. Cleared, it is marked for that tick, and
 * its removal in that tick leaves the main block alone instead of breaking it with its drops: a machine moved whole is
 * cleared and moved by its main block's own turn, so nothing is doubled, and one that takes this part alone leaves the
 * main block standing with what it holds. A player breaking either half and an explosion never clear it, and the
 * machine breaks with its drops as ever; the mark is good for its tick only, so a command that cleared this part and
 * then did not replace it changes nothing afterwards. The mark is kept beside the block entity, not in it, so that it
 * is still read where the block entity is taken away before the block is replaced. It holds nothing, keeps nothing on
 * disk and is no machine an EMP acts on.
 */
public class MachinePartBlockEntity extends BlockEntity implements Clearable {
    /** The parts cleared in the tick {@link #markedTick}, by dimension; emptied when a later tick marks one. */
    private static final Map<ResourceKey<Level>, LongOpenHashSet> MARKED = new HashMap<>();
    private static long markedTick = Long.MIN_VALUE;

    public MachinePartBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlocks.MACHINE_PART_ENTITY.get(), pos, state);
    }

    protected MachinePartBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Whether the part at this spot was cleared in this very tick, for something replacing it. */
    public static boolean cleared(Level level, BlockPos pos) {
        if (level.isClientSide || markedTick != level.getGameTime()) return false;
        LongOpenHashSet here = MARKED.get(level.dimension());
        return here != null && here.contains(pos.asLong());
    }

    @Override
    public void clearContent() {
        if (level == null || level.isClientSide) return;
        long now = level.getGameTime();
        if (now != markedTick) {
            MARKED.clear();
            markedTick = now;
        }
        MARKED.computeIfAbsent(level.dimension(), key -> new LongOpenHashSet()).add(worldPosition.asLong());
    }
}
