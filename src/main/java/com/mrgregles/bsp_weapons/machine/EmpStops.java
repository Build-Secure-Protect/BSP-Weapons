package com.mrgregles.bsp_weapons.machine;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * The machines an EMP has stopped, by world and place, each with the game time it starts again (D398). Only the
 * server's worlds are kept; a client ticks its own copy of a block as ever. Nothing is saved: a stop is seconds long,
 * and a server that restarts starts with none. All of it is read and written on the server's own thread.
 */
public final class EmpStops {
    /** The longest any stop may last, whatever asks: a minute. */
    public static final int MAX_TICKS = 1200;
    private static final Map<ResourceKey<Level>, Long2LongOpenHashMap> STOPS = new HashMap<>();
    private static volatile boolean any;

    private EmpStops() {
    }

    /** Whether anything is stopped anywhere: the one thing asked of every block every tick. */
    public static boolean any() {
        return any;
    }

    /** Stops the block there for {@code ticks} from now. A block already stopped for longer keeps its longer time. */
    public static void stop(ServerLevel level, BlockPos pos, int ticks) {
        if (ticks <= 0) return;
        long until = level.getGameTime() + Math.min(MAX_TICKS, ticks);
        Long2LongOpenHashMap map = STOPS.computeIfAbsent(level.dimension(), k -> new Long2LongOpenHashMap());
        long key = pos.asLong();
        if (map.get(key) < until) map.put(key, until);
        any = true;
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.turret.TurretAssemblerBlockEntity assembler) assembler.onStopped(); // players near see it go dark
        else if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity base) base.onStopped();
        else if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity ai) ai.onStopped();
        else if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity factory) factory.onStopped();
        else if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity hub) hub.onStopped();
        else if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity alarm) alarm.onStopped();
    }

    /** Whether the block there is stopped now. A time further off than any stop could be is no stop. */
    public static boolean stopped(@Nullable Level level, BlockPos pos) {
        if (level == null || level.isClientSide || !any) return false;
        Long2LongOpenHashMap map = STOPS.get(level.dimension());
        if (map == null) return false;
        long until = map.get(pos.asLong()), now = level.getGameTime();
        return until > now && until - now <= MAX_TICKS;
    }

    /** The ticks left of the stop there; 0 for a block that is running. */
    public static int left(Level level, BlockPos pos) {
        if (!stopped(level, pos)) return 0;
        return (int) (STOPS.get(level.dimension()).get(pos.asLong()) - level.getGameTime());
    }

    /** Once a second, on the server: stops whose time is up are forgotten, and with none left the flag is lowered. */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !any || event.getServer().getTickCount() % 20 != 0) return;
        boolean left = false;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            Long2LongOpenHashMap map = STOPS.get(level.dimension());
            if (map == null) continue;
            long now = level.getGameTime();
            map.values().removeIf(until -> until <= now || until - now > MAX_TICKS);
            if (!map.isEmpty()) left = true;
        }
        STOPS.keySet().removeIf(key -> event.getServer().getLevel(key) == null);
        any = left;
    }

    /** Forgets every stop; when a server stops, so that the next one in the same game starts clean. */
    public static void clear() {
        STOPS.clear();
        any = false;
    }
}
