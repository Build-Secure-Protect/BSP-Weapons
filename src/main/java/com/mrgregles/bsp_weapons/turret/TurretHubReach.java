package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.registry.ModBlocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which turrets a Hub reaches (D803, D809): those its cable comes to, at their base or at the AI block that runs them, and those
 * whose AI block holds a Wireless Upgrade near enough. Looks only at ground that is loaded, and loads none.
 */
public final class TurretHubReach {
    /** How a Hub has a turret: not at all for now, by cable, or wirelessly. */
    public enum Way { NONE, CABLE, WIRELESS }

    /** The most cables one walk follows, so that no heap of cable costs the server more. */
    static final int MOST_CABLES = 4096;
    /** The loaded AI blocks with a Wireless Upgrade in them. */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> WIRELESS = new HashMap<>();

    private TurretHubReach() {
    }

    /** An AI block has a Wireless Upgrade, or has none or is gone. */
    static void wireless(ServerLevel level, BlockPos ai, boolean on) {
        Set<BlockPos> here = WIRELESS.computeIfAbsent(level.dimension(), key -> new HashSet<>());
        if (on ? here.add(ai.immutable()) : here.remove(ai)) TurretLink.joined(level);
    }

    static void clear() {
        WIRELESS.clear();
    }

    /** Every base in reach of a Hub at {@code hub}, the nearest first, whoever owns it. A turret reached both ways is reached by cable, which costs less. {@code wireless} is 0 without a Wireless Upgrade; {@code cables} is the most a walk follows. */
    public static Map<BlockPos, Way> find(ServerLevel level, BlockPos hub, Direction facing, int cable, int wireless, int cables) {
        Map<BlockPos, Way> found = new HashMap<>();
        walk(level, hub, facing, cable, cables, found);
        if (wireless > 0) for (BlockPos at : WIRELESS.getOrDefault(level.dimension(), Set.of())) {
            if (at.distSqr(hub) <= (double) wireless * wireless) add(level, at, found, Way.WIRELESS);
        }
        List<BlockPos> near = new ArrayList<>(found.keySet());
        near.sort(Comparator.<BlockPos>comparingDouble(at -> at.distSqr(hub)).thenComparing(Comparator.naturalOrder()));
        Map<BlockPos, Way> out = new LinkedHashMap<>();
        for (BlockPos at : near) out.put(at, found.get(at));
        return out;
    }

    /** The base the AI block at {@code ai} runs. */
    private static void add(ServerLevel level, BlockPos ai, Map<BlockPos, Way> found, Way way) {
        if (!level.isLoaded(ai) || !(level.getBlockEntity(ai) instanceof TurretAiBlockEntity be)) return;
        TurretBaseBlockEntity base = be.base();
        if (base != null) found.putIfAbsent(base.getBlockPos(), way);
    }

    private static void walk(ServerLevel level, BlockPos hub, Direction facing, int most, int cables, Map<BlockPos, Way> found) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        for (int part = 0; part < 3; part++) {
            BlockPos space = TurretHubBlock.partPos(hub, facing, part);
            for (Direction d : Direction.values()) {
                BlockPos at = space.relative(d);
                if (d == facing || d == Direction.UP || !level.isLoaded(at) || !level.getBlockState(at).is(ModBlocks.TURRET_CABLE.get()) || !seen.add(at)) continue;
                next.add(at);
            }
        }
        double far = (double) most * most;
        int left = cables - next.size();
        while (!next.isEmpty()) {
            BlockPos cable = next.poll();
            for (Direction d : Direction.values()) {
                BlockPos at = cable.relative(d);
                if (seen.contains(at) || at.distSqr(hub) > far || !level.isLoaded(at)) continue;
                BlockState there = level.getBlockState(at);
                if (there.is(ModBlocks.TURRET_CABLE.get())) {
                    seen.add(at);
                    if (left-- > 0) next.add(at);
                } else if (there.is(ModBlocks.TURRET_AI.get())) {
                    seen.add(at);
                    add(level, at, found, Way.CABLE);
                } else if (TurretBaseBlock.isBase(there) && TurretLink.joins(there, d)) {
                    TurretBaseBlockEntity base = TurretBaseBlockEntity.of(level, at);
                    if (base != null) found.put(base.getBlockPos(), Way.CABLE); // not marked as seen: another cable may meet it on a side that counts
                }
            }
        }
    }
}
