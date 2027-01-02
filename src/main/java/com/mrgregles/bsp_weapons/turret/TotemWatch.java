package com.mrgregles.bsp_weapons.turret;

import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.parts.Stat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * No totem may be made impossible to steal (D706, D767): someone close enough to steal a totem, and not on its owner's side, is
 * shot by three turrets at most of those that work by themselves or fire in a volley from a Hub (D810): those nearest the totem that stand, are powered and are loaded, the defenders' before any
 * other's. The rest leave that player alone while they are there. During a steal the three stay the three: one that is lost has no
 * successor until it is over.
 */
public final class TotemWatch {
    private static final int EVERY = 20;
    private static final Map<ResourceKey<Level>, Set<BlockPos>> TURRETS = new HashMap<>();
    private static final Map<GlobalPos, Watch> WATCHES = new HashMap<>();
    private static final Map<UUID, Near> NEAR = new HashMap<>();

    private record Watch(List<BlockPos> turrets, long at, boolean steal) {
    }

    private record Near(ResourceKey<Level> level, long at, List<BspCore.Totem> totems) {
    }

    private TotemWatch() {
    }

    static void on(ServerLevel level, BlockPos base) {
        TURRETS.computeIfAbsent(level.dimension(), k -> new LinkedHashSet<>()).add(base.immutable());
    }

    static void off(ServerLevel level, BlockPos base) {
        Set<BlockPos> all = TURRETS.get(level.dimension());
        if (all != null) all.remove(base);
    }

    static void clear() {
        TURRETS.clear();
        WATCHES.clear();
        NEAR.clear();
    }

    /** Whether the turret on this base, by itself or in a volley, may shoot this player as far as totems go. */
    public static boolean allows(ServerLevel level, BlockPos base, Player who) {
        for (BspCore.Totem t : near(level, who)) if (!side(level.getServer(), t.owner(), who.getUUID()) && !three(level, t).contains(base)) return false;
        return true;
    }

    /** The totems this player stands close enough to to steal, asked at most twice a second for each player. */
    private static List<BspCore.Totem> near(ServerLevel level, Player who) {
        long now = level.getGameTime();
        Near n = NEAR.get(who.getUUID());
        if (n == null || n.level != level.dimension() || now - n.at >= EVERY / 2 || now < n.at) {
            if (NEAR.size() > 1000) NEAR.clear();
            NEAR.put(who.getUUID(), n = new Near(level.dimension(), now, BspCore.totemsNear(level, who.blockPosition(), BspCore.stealRadius() + 1)));
        }
        return n.totems;
    }

    private static boolean side(MinecraftServer server, @Nullable UUID owner, UUID who) {
        return owner != null && (owner.equals(who) || BspCore.sameTeam(server, owner, who) || BspCore.allied(server, owner, who));
    }

    /** The bases whose turrets may shoot whoever comes for this totem. */
    public static List<BlockPos> three(ServerLevel level, BspCore.Totem totem) {
        GlobalPos key = GlobalPos.of(level.dimension(), totem.at());
        long now = level.getGameTime();
        boolean steal = BspCore.beingStolen(level, totem.at());
        Watch w = WATCHES.get(key);
        if (w != null && now >= w.at) {
            if (steal && w.steal) return w.turrets;
            if (!w.steal && now - w.at < EVERY) {
                if (steal) WATCHES.put(key, w = new Watch(w.turrets, now, true)); // before the word of its start came
                return w.turrets;
            }
        }
        if (WATCHES.size() > 1000) WATCHES.values().removeIf(old -> !old.steal);
        WATCHES.put(key, w = new Watch(new ArrayList<>(list(level, totem)), now, steal));
        return w.turrets;
    }

    /** A steal has just begun: the three are picked now, whoever sees the thief and when, and those of an earlier steal are forgotten. */
    public static void begun(ServerLevel level, BspCore.Totem totem) {
        WATCHES.put(GlobalPos.of(level.dimension(), totem.at()), new Watch(new ArrayList<>(list(level, totem)), level.getGameTime(), true));
    }

    /** This base's turret is gone: another set on it is not the one that was picked. A wreck that is still there may be mended and go on. */
    static void lost(ServerLevel level, BlockPos base) {
        WATCHES.forEach((totem, w) -> {
            if (totem.dimension() == level.dimension()) w.turrets.remove(base);
        });
    }

    private static List<BlockPos> list(ServerLevel level, BspCore.Totem totem) {
        record One(BlockPos at, boolean defends, double far) {
        }
        List<One> all = new ArrayList<>();
        for (BlockPos at : TURRETS.getOrDefault(level.dimension(), Set.of())) {
            if (!level.isLoaded(at) || !(level.getBlockEntity(at) instanceof TurretBaseBlockEntity be) || !be.gun().ready() && (!be.mind().ready() || be.held())) continue; // one told to hold its fire takes no other's place
            double far = be.stand().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(totem.at())); // from where it stands: a large hidden base's own block is its corner
            if (be.gun().ready() ? far > be.mind().sheet().get(Stat.RANGE) + BspCore.stealRadius() + 1 : !be.mind().covers(far, BspCore.stealRadius() + 1)) continue; // one that reaches no thief there takes no other's place
            all.add(new One(at, be.owner() != null && side(level.getServer(), totem.owner(), be.owner()), far));
        }
        all.sort(Comparator.comparing((One o) -> !o.defends).thenComparingDouble(One::far).thenComparing(One::at));
        return all.stream().limit(WeaponsConfig.TURRETS_PER_TOTEM.get()).map(One::at).toList();
    }
}
