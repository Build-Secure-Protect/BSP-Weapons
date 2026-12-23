package com.mrgregles.bsp_weapons.compat;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Applied Energistics 2, when it is loaded (D644, D649, D650, D664). Its blocks work in the ticks of their network, not their own,
 * so a stop of the block's tick does not reach them: an EMP turns off each AE2 block in its reach by its place on the network (a
 * grid node), for as long as any machine there is stopped, while the network and every block out of reach run on. The nodes are
 * found through AE2's api; that a node answers "not powered" and its work is skipped are the mixins' ({@code mixin/ae2}). A
 * crafting CPU of many blocks is one device and stops whole. A bare cable is no device and is
 * left alone. An energy cell loses its share through the api. Every call to AE2 is in the nested class, so a missing or changed
 * AE2 costs the effect, never a crash.
 */
public final class Ae2 {
    private static final boolean LOADED = ModList.get().isLoaded("ae2");
    private static boolean broken, looked;
    /** The nodes turned off, each with the world it is in and the game time it is back; asked by AE2's own threads too. */
    private static final Map<Object, Off> OFF = new ConcurrentHashMap<>();

    private record Off(ServerLevel level, long until) {
        boolean now() {
            long left = until - level.getGameTime();
            return left > 0 && left <= EmpStops.MAX_TICKS;
        }
    }

    /** How far a crafting CPU of AE2's may run from any one of its blocks. */
    public static final int CPU_SPAN = 16;

    private Ae2() {
    }

    public static boolean isLoaded() {
        return LOADED && !broken;
    }

    private static void failed(String why) {
        if (!broken) BspWeapons.LOGGER.error("BSP-Weapons: this Applied Energistics 2 is not one this build knows; an EMP leaves its blocks alone ({})", why);
        broken = true;
    }

    /** Whether any node is off anywhere: the one thing asked of every node every time. */
    public static boolean anyOff() {
        return !OFF.isEmpty();
    }

    /** Whether an EMP has this node off now. */
    public static boolean isOff(Object node) {
        Off off = OFF.get(node);
        return off != null && off.now();
    }

    /** Whether the block is one of AE2's devices, or an addon's: it has a place on a network, and is more than a cable. */
    public static boolean isDevice(BlockEntity be) {
        if (!isLoaded() || be == null || be.getLevel() == null || be.getLevel().isClientSide) return false;
        try {
            return !Api.nodes(be).isEmpty();
        } catch (LinkageError e) {
            failed(e.toString());
            return false;
        } catch (RuntimeException e) { // this one block refused; the adapter is sound
            return false;
        }
    }

    /** Turns the block off for {@code ticks} from now, every device in it; one already off for longer keeps its longer time. */
    public static void stop(BlockEntity be, int ticks) {
        if (!isLoaded() || ticks <= 0 || !(be.getLevel() instanceof ServerLevel level)) return;
        if (!looked) {
            looked = true;
            if (!missing().isEmpty()) BspWeapons.LOGGER.error("BSP-Weapons: this Applied Energistics 2 is not one this build knows; an EMP leaves some of its blocks working ({})", missing());
        }
        try {
            long until = level.getGameTime() + Math.min(EmpStops.MAX_TICKS, ticks);
            List<Object> gone = new ArrayList<>();
            for (Object node : Api.nodes(be)) {
                if (!(node instanceof Ae2Node)) {
                    failed("its grid node was not reached");
                    return;
                }
                boolean was = isOff(node);
                OFF.merge(node, new Off(level, until), (a, b) -> a.now() && a.until() > b.until() ? a : b);
                if (!was) gone.add(node);
            }
            for (Object node : gone) {
                if (Api.powered(node)) {
                    giveUp("a stopped block still has power");
                    return;
                }
                Api.changed(node);
            }
        } catch (LinkageError e) {
            giveUp(e.toString());
        } catch (RuntimeException e) { // this one block refused; the adapter is sound
            BspWeapons.LOGGER.warn("BSP-Weapons: an Applied Energistics 2 block at {} refused an EMP's stop ({})", be.getBlockPos(), e.toString());
        }
    }

    /** Lets every block go again, each told, before the adapter is off for good: none is left dark by it. */
    private static void giveUp(String why) {
        failed(why);
        List<Object> all = new ArrayList<>(OFF.keySet());
        OFF.clear();
        tell(all);
    }

    private static void tell(List<Object> nodes) {
        for (Object node : nodes) {
            try {
                Api.changed(node);
            } catch (LinkageError | RuntimeException e) { // the block is gone, or AE2 is: nothing is left to tell
                BspWeapons.LOGGER.debug("An Applied Energistics 2 node was not told its stop is over", e);
            }
        }
    }

    /** What a block is one piece of, for a crafting CPU of many blocks, which a burst counts and stops once; null for any other. */
    @javax.annotation.Nullable
    public static Object whole(BlockEntity be) {
        if (!isLoaded()) return null;
        try {
            return Api.cluster(be);
        } catch (LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** Where the blocks of the crafting CPU stand that {@code be} is one of; none for any other block. */
    public static List<BlockPos> places(BlockEntity be) {
        if (!isLoaded()) return List.of();
        try {
            return Api.places(be);
        } catch (LinkageError | RuntimeException e) {
            return List.of();
        }
    }

    /** Whether the block is an AE2 cable's, which holds parts and no energy of its own. */
    public static boolean isParts(BlockEntity be) {
        if (!LOADED) return false;
        try {
            return Api.parts(be);
        } catch (LinkageError e) {
            return false;
        }
    }

    /** Whether the node is an ME tunnel's end; asked by the mixin, so only with AE2 there. */
    public static boolean isTunnel(Object node) {
        try {
            return Api.tunnel(node);
        } catch (LinkageError e) { // AE2 has moved its tunnels: one stopped may be slow to let go of its other end
            return false;
        }
    }

    /** What the mixins hold on to in AE2 besides a node's own power, which {@link #stop} tries out: a class and a method of it each. */
    private static final String[][] HOLDS = {{"appeng.me.ManagedGridNode", "isPowered"}, {"appeng.me.service.TickManagerService", "unsafeTickingRequest"}};

    /** Those of {@link #HOLDS} this AE2 does not have, so that its assemblers, chargers and the like run on through a stop. */
    public static List<String> missing() {
        List<String> gone = new ArrayList<>();
        for (String[] hold : HOLDS) {
            boolean there = false;
            try {
                for (java.lang.reflect.Method m : Class.forName(hold[0]).getDeclaredMethods()) there |= m.getName().equals(hold[1]);
            } catch (ReflectiveOperationException | LinkageError e) {
                there = false;
            }
            if (!there) gone.add(hold[0] + "." + hold[1]);
        }
        return gone;
    }

    /** Takes {@code share} of the AE power an energy cell or a controller holds. Returns what went, 0 for a block that holds none. */
    public static double drain(BlockEntity be, double share) {
        if (!isLoaded() || !(share > 0)) return 0;
        try {
            return Api.drain(be, Math.min(1, share));
        } catch (LinkageError e) {
            failed(e.toString());
            return 0;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Each server tick: a node whose time is up is forgotten and AE2 told, so the block comes back on the tick it should. */
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || OFF.isEmpty()) return;
        List<Object> back = new ArrayList<>();
        OFF.forEach((node, off) -> { if (!off.now()) back.add(node); });
        back.forEach(OFF::remove);
        tell(back);
    }

    /** Forgets every stop; when a server stops. */
    public static void clear() {
        OFF.clear();
    }

    private static final class Api {
        /** The network nodes of the devices in the block: of each part on a cable, or of the block itself; none for a cable alone. */
        static java.util.Set<Object> nodes(BlockEntity be) {
            java.util.Set<Object> found = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            if (be instanceof appeng.api.parts.IPartHost host) {
                for (Direction side : Direction.values()) {
                    appeng.api.parts.IPart part = host.getPart(side);
                    if (part == null) continue;
                    if (part.getGridNode() != null) found.add(part.getGridNode());
                    if (part.getExternalFacingNode() != null) found.add(part.getExternalFacingNode());
                }
                return found;
            }
            if (cluster(be) instanceof appeng.me.cluster.implementations.CraftingCPUCluster cpu) { // it works by one of its blocks' nodes, whichever was hit
                for (var blocks = cpu.getBlockEntities(); blocks.hasNext(); ) {
                    appeng.api.networking.IGridNode node = blocks.next().getActionableNode();
                    if (node != null) found.add(node);
                }
                return found;
            }
            if (be instanceof appeng.api.networking.IInWorldGridNodeHost host) {
                for (Direction side : Direction.values()) if (host.getGridNode(side) != null) found.add(host.getGridNode(side));
            }
            if (be instanceof appeng.api.networking.security.IActionHost host && host.getActionableNode() != null) found.add(host.getActionableNode());
            return found;
        }

        @javax.annotation.Nullable
        static Object cluster(BlockEntity be) {
            return be instanceof appeng.blockentity.crafting.CraftingBlockEntity block ? block.getCluster() : null;
        }

        static List<BlockPos> places(BlockEntity be) {
            List<BlockPos> at = new ArrayList<>();
            if (cluster(be) instanceof appeng.me.cluster.implementations.CraftingCPUCluster cpu) for (var blocks = cpu.getBlockEntities(); blocks.hasNext(); ) at.add(blocks.next().getBlockPos());
            return at;
        }

        static boolean parts(BlockEntity be) {
            return be instanceof appeng.api.parts.IPartHost;
        }

        static boolean tunnel(Object node) {
            return ((appeng.api.networking.IGridNode) node).getOwner() instanceof appeng.parts.p2p.MEP2PTunnelPart;
        }

        static boolean powered(Object node) {
            return ((appeng.api.networking.IGridNode) node).isPowered();
        }

        /** AE2's own word to a device that its power has come or gone: a drive mounts or lets go of its cells on it, a tunnel looks at its ends. */
        static void changed(Object node) {
            appeng.me.GridNode at = (appeng.me.GridNode) node;
            at.notifyStatusChange(appeng.api.networking.IGridNodeListener.State.POWER);
            if (at.getGrid() != null) appeng.me.service.P2PService.get(at.getGrid()).wakeInputTunnels(); // else a tunnel that let go in the stop stays shut
        }

        static double drain(BlockEntity be, double share) {
            if (!(be instanceof appeng.api.networking.energy.IAEPowerStorage store) || be instanceof appeng.blockentity.storage.ChestBlockEntity) return 0; // an ME Chest gives the network's power, not its own
            double holds = store.getAECurrentPower();
            return holds > 0 ? store.extractAEPower(holds * share, appeng.api.config.Actionable.MODULATE, appeng.api.config.PowerMultiplier.ONE) : 0;
        }
    }
}
