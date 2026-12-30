package com.mrgregles.bsp_weapons.machine;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.compat.Ae2;
import com.mrgregles.bsp_weapons.compat.Mekanism;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity;
import com.mrgregles.bsp_weapons.warden.Warding;
import com.mrgregles.bsp_weapons.weapon.EmpDrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * What an EMP's burst does to the blocks in it (D398, D399, D407). A machine is a block that holds energy, Forge's or
 * Mekanism's, a device of Applied Energistics 2 ({@link Ae2}), or one of this mod's own machines (not the Faraday Warden, the Range Target or a machine's second block). Each machine within the burst's reach, the nearest first and no more
 * than {@link #MAX_BLOCKS} a burst (and {@link #MAX_AE2} AE2 devices that hold no Forge energy), is stopped for the config's seconds ({@link EmpStops}) and loses its energy
 * wherever the block lets it be taken: all of it, or the config's tenth for a block in the tag
 * {@code bsp_weapons:batteries}. No block is broken and the energy goes nowhere. A block in the tag
 * {@code bsp_weapons:emp_proof} is never touched, nor is one a shooter may not act on there: Region Guard's
 * {@code emp} flag where it is installed, the game's spawn protection where it is not; a burst nobody fired is not
 * asked. Create's kinetic blocks hold no energy and so are no machines here. A machine that a Faraday Warden covers
 * ({@link Warding}) is stopped for the Warden's shorter time and still loses its energy; each Warden that answers a
 * burst spends one charge for it, however many machines it covered; a Warden itself is never stopped.
 * <p>
 * An energy cable is no machine (D484 to D489): a block in the tag {@code bsp_weapons:cables} that offers energy, or
 * one of Mekanism's Universal Cables of any tier. Every cable in reach, the nearest first and no more than
 * {@link #MAX_CABLES} a burst, is stopped on top of the machines and uses none of their places; none is drained. A
 * stop holds back only a cable whose mod moves energy in the cable's own tick. A Warden covering a cable shortens its
 * stop, but only machines spend its charge.
 */
public final class EmpMachines {
    public static final TagKey<Block> PROOF = TagKey.create(Registries.BLOCK, new ResourceLocation(BspWeapons.MODID, "emp_proof"));
    public static final TagKey<Block> BATTERIES = TagKey.create(Registries.BLOCK, new ResourceLocation(BspWeapons.MODID, "batteries"));
    public static final TagKey<Block> CABLES = TagKey.create(Registries.BLOCK, new ResourceLocation(BspWeapons.MODID, "cables"));
    /** The most machines one burst acts on. */
    public static final int MAX_BLOCKS = 64;
    /** The most Applied Energistics 2 devices one burst turns off, on top of its machines, so a wall of them hides no generator (D488's reason). */
    public static final int MAX_AE2 = 64;
    /** The most cables one burst stops, on top of its machines (D488). */
    public static final int MAX_CABLES = 256;

    private EmpMachines() {
    }

    public static int stopTicks() {
        return (int) Math.max(0, Math.min(EmpStops.MAX_TICKS, Math.round(WeaponsConfig.EMP_MACHINE_SECONDS.get() * 20)));
    }

    /** The share of its energy a block there loses to one burst: the config's tenth for a battery, all of it for any other machine. */
    public static double share(BlockState state) {
        return state.is(BATTERIES) ? Math.max(0, Math.min(1, WeaponsConfig.EMP_BATTERY_SHARE.get())) : 1;
    }

    /** Whether the block is one of this mod's own. */
    private static boolean ours(BlockState state) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return id != null && BspWeapons.MODID.equals(id.getNamespace());
    }

    /** The Forge energy stores a block offers, from no side and from each side, each once. An AE2 cable's parts hold none: what an energy tunnel's end shows is a store elsewhere. */
    private static Set<IEnergyStorage> stores(BlockEntity be) {
        Set<IEnergyStorage> found = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        if (Ae2.isParts(be)) return found;
        be.getCapability(ForgeCapabilities.ENERGY, null).ifPresent(found::add);
        for (Direction side : Direction.values()) be.getCapability(ForgeCapabilities.ENERGY, side).ifPresent(found::add);
        return found;
    }

    /** Whether the block is a machine an EMP acts on: one that holds energy, is one of this mod's machines or is a device on an Applied Energistics 2 network (D649), and is no cable, no Warden, no Range Target and no machine's second block. */
    public static boolean isMachine(BlockEntity be) {
        BlockState state = be.getBlockState();
        if (state.is(PROOF) || be instanceof FaradayWardenBlockEntity || be instanceof MachinePartBlockEntity) return false; // a machine's second block holds nothing: its main block is the machine
        if (be instanceof com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity) return false; // it holds no energy and does no work a stop would halt (D510)
        if (isCable(be)) return false;
        return ours(state) || Mekanism.holdsEnergy(be) || !stores(be).isEmpty() || Ae2.isDevice(be);
    }

    /** Whether the block is an energy cable an EMP stops but never drains (D484, D485): a Mekanism Universal Cable, or a block in the tag that offers energy. */
    public static boolean isCable(BlockEntity be) {
        if (!cableKind(be)) return false;
        if (Mekanism.isCable(be)) return true;
        return !stores(be).isEmpty() || Mekanism.holdsEnergy(be); // a conduit bundle with no energy conduit in it is no cable
    }

    /** Whether the block is of a cable's kind, before asking whether it offers energy: never a proof block, a Warden, one of ours or a battery, whatever the tags say. */
    private static boolean cableKind(BlockEntity be) {
        BlockState state = be.getBlockState();
        if (state.is(PROOF) || state.is(BATTERIES) || be instanceof FaradayWardenBlockEntity || ours(state)) return false;
        return state.is(CABLES) || Mekanism.isCable(be);
    }

    /** Takes {@code share} of a machine's energy wherever it lets it be taken. Returns whether any went. */
    public static boolean drain(BlockEntity be, double share) {
        if (!(share > 0)) return false;
        boolean any = false;
        double mek = Mekanism.drain(be, share);
        if (mek > 0) any = true;
        if (mek >= 0) return any; // Mekanism's own: its Forge side would give nothing more
        if (Ae2.drain(be, share) > 0) any = true; // AE power, which its Forge side never gives
        Set<IEnergyStorage> stores = stores(be);
        long holds = 0;
        for (IEnergyStorage s : stores) holds = Math.max(holds, s.getEnergyStored()); // the sides of one block mostly show one store
        long want = Math.round(holds * Math.min(1, share)), got = 0;
        for (IEnergyStorage s : stores) {
            if (got >= want) break;
            if (s instanceof MachineEnergy own) { // this mod's machines give nothing out, so they are emptied directly
                int had = own.getEnergyStored(), take = (int) Math.min(had, want - got);
                own.spend(take);
                got += take;
            } else {
                int before = s.getEnergyStored();
                got += EmpDrain.drain(s, before <= 0 ? 0 : Math.min(1.0, (want - got) / (double) before));
            }
        }
        return any || got > 0;
    }

    private static boolean allowed(ServerLevel level, BlockPos pos, @Nullable LivingEntity shooter) {
        if (!(shooter instanceof Player player)) return true; // no shooter at all; a living one that is no player never gets here (see burst)
        if (player.isSpectator() || player.level() != level) return false;
        if (RegionGuard.installed()) return RegionGuard.empAllowed(level, pos, player);
        return !level.getServer().isUnderSpawnProtection(level, pos, player);
    }

    /** How far a machine is from the burst: a hidden base of many blocks by its nearest, for its main one may lie deep in the ground. */
    private static double gap(Vec3 at, BlockEntity be) {
        if (!(be instanceof com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity base)) return distance(at, be.getBlockPos());
        return base.spaces().stream().mapToDouble(space -> distance(at, space)).min().orElse(Double.MAX_VALUE);
    }

    /**
     * Sets the burst off on the blocks round {@code at}. Returns the places of the machines it stopped, nearest first; the
     * cables it stopped are not among them. A burst whose shooter is no player (a mob or another mod's NPC) acts on no
     * machine or cable (D494): only a player can be asked whether they may act where a machine stands.
     */
    public static List<BlockPos> burst(ServerLevel level, Vec3 at, double radius, @Nullable LivingEntity shooter) {
        List<BlockPos> stopped = new ArrayList<>();
        int ticks = stopTicks();
        if (!(radius > 0) || ticks <= 0 || shooter != null && !(shooter instanceof Player)) return stopped;
        double r = Math.min(com.mrgregles.bsp_weapons.parts.Pattern.Pulse.MAX_BURST, radius);
        AABB box = new AABB(at, at).inflate(r);
        List<BlockEntity> near = new ArrayList<>();
        List<FaradayWardenBlockEntity> wardens = new ArrayList<>(); // a Warden reaches four blocks, so one that far outside the burst may cover a machine inside it
        AABB wide = box.inflate(Warding.REACH + 1 + (Ae2.isLoaded() ? Ae2.CPU_SPAN : 0)); // or stand over the far end of a crafting CPU the burst touches
        ChunkPos low = new ChunkPos(BlockPos.containing(wide.minX, wide.minY, wide.minZ)), high = new ChunkPos(BlockPos.containing(wide.maxX, wide.maxY, wide.maxZ));
        for (int cx = low.x; cx <= high.x; cx++) for (int cz = low.z; cz <= high.z; cz++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz); // never loads ground to look in it
            if (chunk == null) continue;
            for (BlockEntity be : chunk.getBlockEntities().values()) {
                if (be.isRemoved()) continue;
                if (be instanceof FaradayWardenBlockEntity warden) {
                    // a Warden answers only a shooter who may act where it stands: its charges are not to be spent from the ground beside its region
                    if (warden.covering() && allowed(level, warden.getBlockPos(), shooter)) wardens.add(warden);
                } else if (gap(at, be) <= r) near.add(be);
            }
        }
        near.sort(Comparator.comparingDouble(be -> gap(at, be)));
        int acted = 0, tried = 0, cables = 0, cablesTried = 0, devices = 0, devicesTried = 0;
        Set<Object> wholes = java.util.Collections.newSetFromMap(new IdentityHashMap<>()); // crafting CPUs already stopped by one of their blocks
        Set<FaradayWardenBlockEntity> answered = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        Shared shared = new Shared();
        for (BlockEntity be : near) {
            boolean machinesDone = acted >= MAX_BLOCKS || tried >= MAX_BLOCKS * 4, cablesDone = cables >= MAX_CABLES || cablesTried >= MAX_CABLES * 4;
            boolean devicesDone = devices >= MAX_AE2 || devicesTried >= MAX_AE2 * 4;
            if (machinesDone && cablesDone && (devicesDone || !Ae2.isLoaded())) break;
            if (cableKind(be)) { // on top of the machines, never drained (D484, D487); a block of a cable's kind is never a machine
                if (cablesDone || !isCable(be)) continue;
                cablesTried++;
                BlockPos pos = be.getBlockPos();
                if (!allowed(level, pos, shooter)) continue;
                cables++;
                FaradayWardenBlockEntity warden = wardens.isEmpty() ? null : Warding.answering(wardens, pos);
                EmpStops.stop(level, pos, warden != null && warden.stopTicks() < ticks ? warden.stopTicks() : ticks); // a Warden shortens it and is paid nothing for it (D489)
                continue;
            }
            boolean device = Ae2.isDevice(be) && stores(be).isEmpty(); // AE2's own allowance; what also takes Forge energy is a machine like any other
            if (device ? devicesDone : machinesDone) continue;
            if (!isMachine(be)) continue;
            Object whole = Ae2.whole(be); // a crafting CPU stops whole, so a Warden over any of its blocks answers for it
            if (whole != null && wholes.contains(whole)) continue;
            if (device) devicesTried++; else tried++;
            BlockPos pos = be.getBlockPos();
            if (!allowed(level, pos, shooter)) continue; // a machine the shooter may not touch uses up nothing of the burst
            if (device) devices++; else acted++;
            if (whole != null) wholes.add(whole);
            FaradayWardenBlockEntity warden = wardens.isEmpty() ? null : Warding.answering(wardens, pos);
            if (whole != null && !wardens.isEmpty()) for (BlockPos of : Ae2.places(be)) {
                FaradayWardenBlockEntity w = Warding.answering(wardens, of);
                if (w != null && (warden == null || w.rings() > warden.rings())) warden = w;
            }
            // and over any block of a hidden base, whose main one nobody can tell from the others
            if (!wardens.isEmpty() && be instanceof com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity base) for (BlockPos of : base.spaces()) {
                FaradayWardenBlockEntity w = Warding.answering(wardens, of);
                if (w != null && (warden == null || w.rings() > warden.rings())) warden = w;
            }
            if (warden != null && warden.stopTicks() >= ticks) warden = null; // it would shorten nothing here: it does not answer, and pays nothing
            if (warden != null) answered.add(warden);
            int stop = warden == null ? ticks : warden.stopTicks();
            EmpStops.stop(level, pos, stop);
            Ae2.stop(be, stop); // its devices work in their network's ticks, not the block's
            BlockState state = be.getBlockState();
            boolean battery = state.is(BATTERIES);
            // the blocks of one multiblock battery show one store: it loses its tenth once a burst, not once a block (D407)
            if (!(battery && shared.seen(state.getBlock(), held(be))) && drain(be, share(state))) be.setChanged();
            if (battery) shared.left(state.getBlock(), held(be));
            stopped.add(pos.immutable());
        }
        for (FaradayWardenBlockEntity warden : answered) warden.spend(); // one charge a pulse, however many machines it covered (D411)
        return stopped;
    }

    /** The energy a block holds as an EMP reads it: Mekanism's where it keeps it, else the most any side's Forge store shows; -1 for none. */
    public static double held(BlockEntity be) {
        double mek = Mekanism.stored(be);
        if (mek >= 0) return mek;
        double most = -1;
        for (IEnergyStorage s : stores(be)) most = Math.max(most, s.getEnergyStored());
        return most;
    }

    /**
     * What one burst has left in the batteries it has drained, by kind of block. A battery of the same kind that already
     * holds exactly what another was left with is taken to be another face of the same store, and is not drained again.
     */
    public static final class Shared {
        private final java.util.Map<Block, Set<Double>> left = new java.util.HashMap<>();

        public boolean seen(Block block, double holds) {
            Set<Double> of = left.get(block);
            return holds > 0 && of != null && of.contains(holds);
        }

        public void left(Block block, double holds) {
            if (holds > 0) left.computeIfAbsent(block, b -> new java.util.HashSet<>()).add(holds);
        }
    }

    /** How far the point is from the nearest part of the block there; 0 inside it. */
    public static double distance(Vec3 at, BlockPos pos) {
        double dx = Math.max(0, Math.max(pos.getX() - at.x, at.x - (pos.getX() + 1))), dy = Math.max(0, Math.max(pos.getY() - at.y, at.y - (pos.getY() + 1))), dz = Math.max(0, Math.max(pos.getZ() - at.z, at.z - (pos.getZ() + 1)));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
