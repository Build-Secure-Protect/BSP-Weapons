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
import javax.annotation.Nullable;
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

    /** The loaded Hubs, for what is joined to one without cable. */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> HUBS = new HashMap<>();

    /** What an alarm's cable comes to: bases, the nearest first, and Hubs, whoever owns them. */
    public record Met(List<BlockPos> bases, Set<BlockPos> hubs) {
    }

    private TurretHubReach() {
    }

    /** An AI block has a Wireless Upgrade, or has none or is gone. */
    static void wireless(ServerLevel level, BlockPos ai, boolean on) {
        Set<BlockPos> here = WIRELESS.computeIfAbsent(level.dimension(), key -> new HashSet<>());
        if (on ? here.add(ai.immutable()) : here.remove(ai)) TurretLink.joined(level);
    }

    /** A Hub is there, or is gone. */
    static void hub(ServerLevel level, BlockPos hub, boolean on) {
        Set<BlockPos> here = HUBS.computeIfAbsent(level.dimension(), key -> new HashSet<>());
        if (on ? here.add(hub.immutable()) : here.remove(hub)) TurretLink.joined(level);
    }

    public static Set<BlockPos> hubs(ServerLevel level) {
        return Set.copyOf(HUBS.getOrDefault(level.dimension(), Set.of()));
    }

    /** What the cable from an alarm at {@code at} comes to, within {@code most} blocks of it. */
    public static Met from(ServerLevel level, BlockPos at, Direction facing, int most) {
        List<BlockPos> starts = new ArrayList<>();
        for (Direction d : Direction.values()) if (d != facing) starts.add(at.relative(d));
        Map<BlockPos, Way> found = new HashMap<>();
        Set<BlockPos> hubs = new HashSet<>();
        walk(level, at, starts, most, MOST_CABLES, found, hubs);
        return new Met(sorted(found.keySet(), at), hubs);
    }

    private static List<BlockPos> sorted(Set<BlockPos> found, BlockPos from) {
        List<BlockPos> near = new ArrayList<>(found);
        near.sort(Comparator.<BlockPos>comparingDouble(at -> at.distSqr(from)).thenComparing(Comparator.naturalOrder()));
        return near;
    }

    static void clear() {
        HUBS.clear();
        WIRELESS.clear();
    }

    /** Every base in reach of a Hub at {@code hub}, the nearest first, whoever owns it. A turret reached both ways is reached by cable, which costs less. {@code wireless} is 0 without a Wireless Upgrade; {@code cables} is the most a walk follows. */
    public static Map<BlockPos, Way> find(ServerLevel level, BlockPos hub, Direction facing, int cable, int wireless, int cables) {
        Map<BlockPos, Way> found = new HashMap<>();
        List<BlockPos> starts = new ArrayList<>();
        for (int part = 0; part < 3; part++) for (Direction d : Direction.values()) {
            if (d != facing && d != Direction.UP) starts.add(TurretHubBlock.partPos(hub, facing, part).relative(d));
        }
        walk(level, hub, starts, cable, cables, found, null);
        if (wireless > 0) for (BlockPos at : WIRELESS.getOrDefault(level.dimension(), Set.of())) {
            if (at.distSqr(hub) <= (double) wireless * wireless) add(level, at, found, Way.WIRELESS);
        }
        Map<BlockPos, Way> out = new LinkedHashMap<>();
        for (BlockPos at : sorted(found.keySet(), hub)) out.put(at, found.get(at));
        return out;
    }

    /** The base the AI block at {@code ai} runs. */
    private static void add(ServerLevel level, BlockPos ai, Map<BlockPos, Way> found, Way way) {
        if (!level.isLoaded(ai) || !(level.getBlockEntity(ai) instanceof TurretAiBlockEntity be)) return;
        TurretBaseBlockEntity base = be.base();
        if (base != null) found.putIfAbsent(base.getBlockPos(), way);
    }

    /** Follows the cable from those of {@code starts} that are cable. {@code hubs} takes the Hubs it meets, where they are asked for. */
    private static void walk(ServerLevel level, BlockPos from, List<BlockPos> starts, int most, int cables, Map<BlockPos, Way> found, @Nullable Set<BlockPos> hubs) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        for (BlockPos at : starts) if (level.isLoaded(at) && level.getBlockState(at).is(ModBlocks.TURRET_CABLE.get()) && seen.add(at)) next.add(at);
        double far = (double) most * most;
        int left = cables - next.size();
        while (!next.isEmpty()) {
            BlockPos cable = next.poll();
            for (Direction d : Direction.values()) {
                BlockPos at = cable.relative(d);
                if (seen.contains(at) || at.distSqr(from) > far || !level.isLoaded(at)) continue;
                BlockState there = level.getBlockState(at);
                if (there.is(ModBlocks.TURRET_CABLE.get())) {
                    seen.add(at);
                    if (left-- > 0) next.add(at);
                } else if (there.is(ModBlocks.TURRET_AI.get())) {
                    seen.add(at);
                    add(level, at, found, Way.CABLE);
                } else if (hubs != null && TurretHubBlock.meets(there, d)) {
                    BlockPos main = there.is(ModBlocks.TURRET_HUB.get()) ? at : TurretHubPartBlock.main(level, at, there);
                    if (main != null) hubs.add(main.immutable());
                } else if ((TurretBaseBlock.isBase(there) || there.getBlock() instanceof SiegeTurretBlock) && TurretLink.joins(there, d)) {
                    TurretBaseBlockEntity base = TurretBaseBlockEntity.of(level, at);
                    if (base != null) found.put(base.getBlockPos(), Way.CABLE); // not marked as seen: another cable may meet it on a side that counts
                }
            }
        }
    }
}
