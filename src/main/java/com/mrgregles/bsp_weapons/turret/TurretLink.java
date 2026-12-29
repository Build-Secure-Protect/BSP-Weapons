package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How an AI block and a turret's base find each other (D768): the base is mounted on the AI block, or turret cable runs between
 * them, with the AI block and every cable of the way within five blocks of the base. Beside a base without cable is no link.
 */
public final class TurretLink {
    /** An AI block a base is joined to, and the cables between, from the base on. */
    public record Found(BlockPos ai, List<BlockPos> cables) {
    }

    private static final Map<ResourceKey<Level>, Integer> CHANGES = new HashMap<>(), JOINS = new HashMap<>();

    private TurretLink() {
    }

    /** A number that is another one whenever a base, an AI block or a cable of this world came or went. */
    static int changes(Level level) {
        return CHANGES.getOrDefault(level.dimension(), 0);
    }

    public static void changed(Level level) {
        if (!level.isClientSide) CHANGES.merge(level.dimension(), 1, Integer::sum);
    }

    /** As {@link #changes}, and another number too whenever a base is joined to another AI block or to none, or an AI block's upgrade is changed: what a Hub goes by. */
    static int joins(Level level) {
        return changes(level) + JOINS.getOrDefault(level.dimension(), 0);
    }

    static void joined(Level level) {
        if (!level.isClientSide) JOINS.merge(level.dimension(), 1, Integer::sum);
    }

    /** Whether a cable joins what stands {@code way} of it: another cable, an AI block, a Hub, or a base on any side but the turret's. */
    public static boolean joins(BlockState there, Direction way) {
        return there.is(ModBlocks.TURRET_CABLE.get()) || there.is(ModBlocks.TURRET_AI.get()) || TurretHubBlock.meets(there, way) || there.is(ModBlocks.TURRET_BASE.get()) && there.getValue(TurretBaseBlock.FACING) != way.getOpposite();
    }

    private static boolean within(BlockPos a, BlockPos b, int most) {
        return Math.abs(a.getX() - b.getX()) <= most && Math.abs(a.getY() - b.getY()) <= most && Math.abs(a.getZ() - b.getZ()) <= most;
    }

    /** Every AI block this base is joined to, the one it is mounted on first, then by the length of the cable. Looks only at ground that is loaded. */
    public static List<Found> find(LevelReader level, BlockPos base, Direction facing) {
        List<Found> out = new ArrayList<>();
        BlockPos under = base.relative(facing.getOpposite());
        if (level.hasChunkAt(under) && level.getBlockState(under).is(ModBlocks.TURRET_AI.get())) out.add(new Found(under, List.of()));
        int most = WeaponsConfig.TURRET_LINK_RANGE.get();
        Map<BlockPos, BlockPos> from = new HashMap<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        from.put(base, base);
        for (Direction d : Direction.values()) {
            BlockPos at = base.relative(d);
            if (d == facing || !level.hasChunkAt(at) || !level.getBlockState(at).is(ModBlocks.TURRET_CABLE.get())) continue;
            from.put(at, base);
            next.add(at);
        }
        while (!next.isEmpty()) {
            BlockPos cable = next.poll();
            for (Direction d : Direction.values()) {
                BlockPos at = cable.relative(d);
                if (from.containsKey(at) || !within(at, base, most) || !level.hasChunkAt(at)) continue;
                BlockState there = level.getBlockState(at);
                boolean ai = there.is(ModBlocks.TURRET_AI.get());
                if (!ai && !there.is(ModBlocks.TURRET_CABLE.get())) continue;
                from.put(at, cable);
                if (!ai) {
                    next.add(at);
                    continue;
                }
                if (at.equals(under)) continue;
                List<BlockPos> way = new ArrayList<>();
                for (BlockPos c = cable; !c.equals(base); c = from.get(c)) way.add(0, c);
                out.add(new Found(at, List.copyOf(way)));
            }
        }
        return out;
    }

    /** When a server stops, so that the next one in the same game starts clean. */
    public static void clear() {
        CHANGES.clear();
        JOINS.clear();
        TurretHubReach.clear();
    }
}
