package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.Mekanism;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity;
import com.mrgregles.bsp_weapons.warden.Warding;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Energy cables in an EMP's burst (D484 to D489): stopped on top of the burst's 64 machines, never among them, no more
 * than 256 a burst, nearest first, and none for a player the burst may not act for; a Warden shortens a cable's stop
 * and is paid nothing for it. A cable is never drained because it is never a machine, and only machines are drained;
 * a lone Universal Cable takes no energy in a test, so what a cable keeps is checked in a client. The pack's cables
 * are other mods' blocks, so the cable rules are tried in a run that loads Mekanism ({@code -PwithMek}) on its
 * Universal Cables; without it, each test checks only that a furnace and an Enhancer are no cables.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class CableStopGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The test burst's centre: over the middle of the template's floor. */
    private static final Vec3 MIDDLE = new Vec3(12.5, 3.5, 12.5);

    /** Mekanism's basic Universal Cable, or null in a run without Mekanism (the test then checks the plain rule and succeeds). */
    private static Block cable(GameTestHelper h) {
        Block cable = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("mekanism", "basic_universal_cable"));
        if (Mekanism.isLoaded() && cable != null && cable != Blocks.AIR) return cable;
        h.setBlock(new BlockPos(2, 2, 2), Blocks.FURNACE);
        h.setBlock(new BlockPos(4, 2, 2), ModBlocks.WEAPON_ENHANCER.get());
        BlockEntity furnace = h.getBlockEntity(new BlockPos(2, 2, 2)), enhancer = h.getBlockEntity(new BlockPos(4, 2, 2));
        h.assertTrue(!EmpMachines.isCable(furnace) && !EmpMachines.isCable(enhancer) && !Mekanism.isCable(enhancer) && EmpMachines.isMachine(enhancer), "without Mekanism nothing here is a cable, and the Enhancer is still a machine");
        h.setBlock(new BlockPos(2, 2, 2), Blocks.AIR);
        h.setBlock(new BlockPos(4, 2, 2), Blocks.AIR);
        h.succeed();
        return null;
    }

    private static WeaponEnhancerBlockEntity machine(GameTestHelper h, BlockPos at) {
        h.setBlock(at, ModBlocks.WEAPON_ENHANCER.get());
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        be.energy().set(5000);
        return be;
    }

    private static void clear(GameTestHelper h, List<BlockPos> placed) {
        for (BlockPos pos : placed) h.setBlock(pos, Blocks.AIR);
        EmpStops.clear();
    }

    @GameTest(template = EMPTY, batch = "emp_cables_count", timeoutTicks = 200)
    public void cables_are_stopped_on_top_of_the_64_machines_and_take_none_of_their_places(GameTestHelper h) {
        Block cable = cable(h);
        if (cable == null) return;
        ServerLevel level = h.getLevel();
        Vec3 at = h.absoluteVec(MIDDLE);
        List<BlockPos> cables = new ArrayList<>(), machines = new ArrayList<>(), placed = new ArrayList<>();
        // a cross of cables round the middle, nearer than every machine, so before D484 they took the first places
        for (int d = -2; d <= 2; d++) {
            cables.add(new BlockPos(12 + d, 2, 12));
            if (d != 0) cables.add(new BlockPos(12, 2, 12 + d));
        }
        for (BlockPos pos : cables) h.setBlock(pos, cable);
        // 96 Enhancers in the square ring three to five blocks out: more than a burst's 64, all within its eight blocks
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) < 3) continue;
            BlockPos pos = new BlockPos(12 + dx, 2, 12 + dz);
            machine(h, pos);
            machines.add(pos);
        }
        placed.addAll(cables);
        placed.addAll(machines);
        for (BlockPos pos : cables) {
            BlockEntity be = h.getBlockEntity(pos);
            h.assertTrue(be != null && Mekanism.isCable(be) && EmpMachines.isCable(be) && !EmpMachines.isMachine(be) && be.getBlockState().is(EmpMachines.CABLES), "a Universal Cable is a cable by its kind and by the tag, and no machine (D485)");
        }
        h.assertTrue(machines.size() == 96 && EmpMachines.distance(at, h.absolutePos(new BlockPos(17, 2, 17))) < 8, "96 machines, the farthest within reach");
        ServerPlayer watcher = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(watcher, GameType.SPECTATOR);
        h.assertTrue(EmpMachines.burst(level, at, 8, watcher).isEmpty(), "a spectator's burst stops no machine");
        for (BlockPos pos : cables) h.assertTrue(!EmpStops.stopped(level, h.absolutePos(pos)), "nor any cable: a cable the shooter may not act on is left alone");
        watcher.discard();
        List<BlockPos> stopped = EmpMachines.burst(level, at, 8, null);
        h.assertTrue(stopped.size() == EmpMachines.MAX_BLOCKS, "the burst still stops 64 machines with nine cables nearer: " + stopped.size());
        double farthestStopped = 0, nearestRunning = Double.MAX_VALUE;
        int emptied = 0;
        for (BlockPos pos : machines) {
            BlockPos abs = h.absolutePos(pos);
            double d = EmpMachines.distance(at, abs);
            WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(pos);
            if (stopped.contains(abs)) {
                farthestStopped = Math.max(farthestStopped, d);
                h.assertTrue(EmpStops.left(level, abs) == 200, "a stopped machine has its ten seconds");
                if (be.energy().getEnergyStored() == 0) emptied++;
            } else {
                nearestRunning = Math.min(nearestRunning, d);
                h.assertTrue(!EmpStops.stopped(level, abs) && be.energy().getEnergyStored() == 5000, "a machine past the 64 runs on with its energy");
            }
        }
        h.assertTrue(emptied == EmpMachines.MAX_BLOCKS && farthestStopped <= nearestRunning, "the 64 nearest machines are stopped and emptied: " + emptied + ", " + farthestStopped + " against " + nearestRunning);
        for (BlockPos pos : cables) {
            BlockPos abs = h.absolutePos(pos);
            h.assertTrue(!stopped.contains(abs) && EmpStops.left(level, abs) == 200, "every cable is stopped for the ten seconds, and is not among the machines: " + pos);
        }
        clear(h, placed);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp_cables_cap", timeoutTicks = 300)
    public void a_burst_stops_no_more_than_256_cables_the_nearest_first(GameTestHelper h) {
        Block cable = cable(h);
        if (cable == null) return;
        ServerLevel level = h.getLevel();
        Vec3 at = h.absoluteVec(MIDDLE);
        List<BlockPos> cables = new ArrayList<>();
        for (int y = 2; y <= 4; y++) for (int x = 6; x <= 18; x++) for (int z = 6; z <= 18; z++) {
            BlockPos pos = new BlockPos(x, y, z);
            h.setBlock(pos, cable);
            cables.add(pos);
        }
        BlockPos farAt = new BlockPos(12, 2, 20); // past the 256th cable (4.56 blocks) and touching none, still in reach
        WeaponEnhancerBlockEntity far = machine(h, farAt);
        int inReach = 0, stoppedCount = 0;
        double farthestStopped = 0, nearestRunning = Double.MAX_VALUE;
        List<BlockPos> stopped = EmpMachines.burst(level, at, 8, null);
        for (BlockPos pos : cables) {
            BlockPos abs = h.absolutePos(pos);
            double d = EmpMachines.distance(at, abs);
            if (d > 8) continue;
            inReach++;
            if (EmpStops.stopped(level, abs)) {
                stoppedCount++;
                farthestStopped = Math.max(farthestStopped, d);
            } else nearestRunning = Math.min(nearestRunning, d);
        }
        h.assertTrue(inReach > EmpMachines.MAX_CABLES, "more cables in reach than a burst stops: " + inReach);
        h.assertTrue(stoppedCount == EmpMachines.MAX_CABLES && farthestStopped <= nearestRunning, "256 cables stopped, the nearest: " + stoppedCount + ", " + farthestStopped + " against " + nearestRunning);
        h.assertTrue(EmpMachines.distance(at, far.getBlockPos()) > farthestStopped, "the machine lies past every cable stopped");
        h.assertTrue(stopped.size() == 1 && stopped.contains(far.getBlockPos()) && far.energy().getEnergyStored() == 0, "the machine beyond them is still stopped and emptied: " + stopped);
        List<BlockPos> placed = new ArrayList<>(cables);
        placed.add(farAt);
        clear(h, placed);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp_cables_warden")
    public void a_warden_shortens_a_cables_stop_and_only_machines_spend_its_charge(GameTestHelper h) {
        Block cable = cable(h);
        if (cable == null) return;
        ServerLevel level = h.getLevel();
        BlockPos wardenAt = new BlockPos(4, 2, 8), line = new BlockPos(6, 2, 8), enhancerAt = new BlockPos(8, 2, 8);
        h.setBlock(wardenAt, ModBlocks.FARADAY_WARDEN.get());
        FaradayWardenBlockEntity w = (FaradayWardenBlockEntity) h.getBlockEntity(wardenAt);
        w.items().setStackInSlot(Warding.RING_1, new ItemStack(ModItems.DAMPING_RINGS.get(0).get()));
        w.setCharges(2);
        h.setBlock(line, cable);
        Vec3 overCable = h.absoluteVec(new Vec3(6.5, 3.5, 8.5));
        EmpMachines.burst(level, overCable, 1, null);
        h.assertTrue(EmpStops.left(level, h.absolutePos(line)) == 140 && w.charges() == 2, "a covered cable is back after the Warden's seven seconds, and the Warden pays nothing for it: " + EmpStops.left(level, h.absolutePos(line)) + ", " + w.charges());
        EmpStops.clear();
        machine(h, enhancerAt);
        List<BlockPos> stopped = EmpMachines.burst(level, h.absoluteVec(new Vec3(7.5, 3.5, 8.5)), 2, null);
        h.assertTrue(stopped.size() == 1 && EmpStops.left(level, h.absolutePos(enhancerAt)) == 140 && EmpStops.left(level, h.absolutePos(line)) == 140 && w.charges() == 1, "with a machine covered too, the pulse costs its one charge: " + stopped + ", " + w.charges());
        EmpStops.clear();
        w.setCharges(0);
        EmpMachines.burst(level, overCable, 1, null);
        h.assertTrue(EmpStops.left(level, h.absolutePos(line)) == 200, "a Warden with no charge shortens nothing");
        clear(h, List.of(wardenAt, line, enhancerAt));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp_cables_text")
    public void the_recipe_pages_tell_of_cables(GameTestHelper h) {
        com.google.gson.JsonObject lang;
        try (var in = CableStopGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/lang/en_us.json")) {
            h.assertTrue(in != null, "the mod ships its English texts");
            lang = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("the English texts cannot be read", e);
        }
        String cables = "energy cables and Applied Energistics 2 blocks stop for ten seconds; machines lose their energy too.";
        for (String key : new String[] {"arc_grenade", "arc_disruptor"}) {
            h.assertTrue(lang.has("jei." + BspWeapons.MODID + ".info." + key), "the " + key + " page is there");
            String page = lang.get("jei." + BspWeapons.MODID + ".info." + key).getAsString();
            h.assertTrue(page.contains(cables), "the " + key + " page says cables stop and lose nothing (D492)");
        }
        h.assertTrue(lang.has("jei." + BspWeapons.MODID + ".info.faraday_warden") && lang.get("jei." + BspWeapons.MODID + ".info.faraday_warden").getAsString().contains("every machine, energy cable and Applied Energistics 2 block within 4 blocks"), "the Warden's page says it shortens the stop of cables (D492)");
        h.assertTrue(EmpMachines.stopTicks() == 200, "the pages' ten seconds are the burst's at the default config");
        h.succeed();
    }
}
