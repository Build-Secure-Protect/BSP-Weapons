package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.Mekanism;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * Machines in an EMP's burst (D398, D399, D407): stopped by the game's own tick being held back, emptied where they
 * let energy go, a tenth for a battery; what is never touched; and who may. Mekanism's blocks are tried in a run that
 * loads Mekanism ({@code -PwithMek}), Region Guard's flag in one that loads the BSP mods ({@code -PwithBsp}).
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MachineStopGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, REGION = "bsp_weapons_emp_test";

    private static WeaponEnhancerBlockEntity enhancer(GameTestHelper h, BlockPos at, int energy) {
        h.setBlock(at, ModBlocks.WEAPON_ENHANCER.get());
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        be.energy().set(energy);
        return be;
    }

    private static int cookTime(BlockEntity furnace) {
        return furnace.saveWithoutMetadata().getShort("CookTime");
    }

    @GameTest(template = EMPTY, batch = "emp_machines", timeoutTicks = 400)
    public void a_stopped_block_is_not_ticked_until_its_time_is_up(GameTestHelper h) {
        BlockPos at = new BlockPos(3, 2, 3);
        h.setBlock(at, Blocks.FURNACE);
        AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) h.getBlockEntity(at);
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        furnace.setItem(1, new ItemStack(Items.COAL, 8));
        ServerLevel level = h.getLevel();
        BlockPos abs = h.absolutePos(at);
        h.assertTrue(!EmpStops.stopped(level, abs) && EmpStops.left(level, abs) == 0, "nothing is stopped at the start");
        int[] seen = {-1, 0};   // the cook time when it was stopped; the phase
        long[] when = {0};
        h.succeedWhen(() -> {
            long now = level.getGameTime();
            int cook = cookTime(furnace);
            if (seen[1] == 0) {
                h.assertTrue(cook >= 5, "the furnace is cooking: " + cook);
                EmpStops.stop(level, abs, 60);
                h.assertTrue(EmpStops.any() && EmpStops.stopped(level, abs) && EmpStops.left(level, abs) == 60 && !EmpStops.stopped(level, abs.above(3)), "it is stopped for sixty ticks, and only it");
                EmpStops.stop(level, abs, 20);
                h.assertTrue(EmpStops.left(level, abs) == 60, "a shorter stop does not shorten a longer one");
                seen[0] = cook;
                when[0] = now;
                seen[1] = 1;
            }
            if (seen[1] == 1) {
                if (now < when[0] + 60) {
                    h.assertTrue(cook == seen[0], "while stopped it cooks nothing: " + cook + " from " + seen[0] + " after " + (now - when[0]));
                    h.assertTrue(now >= when[0] + 40, "it has been watched stopped for two seconds");
                    seen[1] = 2;
                }
            }
            h.assertTrue(seen[1] == 2 && now > when[0] + 60, "the stop has run out");
            h.assertTrue(!EmpStops.stopped(level, abs) && cook > seen[0], "and it cooks again: " + cook + " from " + seen[0]);
        });
    }

    @GameTest(template = EMPTY, batch = "emp_machines", timeoutTicks = 400)
    public void a_burst_stops_and_empties_the_machines_in_it_and_nothing_else(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos near = new BlockPos(4, 2, 4), far = new BlockPos(14, 2, 4), stove = new BlockPos(5, 2, 6), bench = new BlockPos(3, 2, 7);
        WeaponEnhancerBlockEntity hit = enhancer(h, near, 5000), spared = enhancer(h, far, 5000);
        h.setBlock(stove, Blocks.FURNACE);
        h.setBlock(bench, Blocks.CHEST);
        h.assertTrue(EmpMachines.stopTicks() == 200 && EmpMachines.share(Blocks.FURNACE.defaultBlockState()) == 1 && EmpMachines.share(ModBlocks.WEAPON_ENHANCER.get().defaultBlockState()) == 1, "ten seconds, and a block that is no battery loses all");
        h.assertTrue(EmpMachines.isMachine(hit) && !EmpMachines.isMachine(h.getBlockEntity(stove)) && !EmpMachines.isMachine(h.getBlockEntity(bench)), "the Enhancer is a machine; a furnace and a chest hold no energy and are not");
        Vec3 at = h.absoluteVec(new Vec3(4.5, 4.5, 4.5)); // two blocks above the near Enhancer
        List<BlockPos> stopped = EmpMachines.burst(level, at, 3, null);
        h.assertTrue(stopped.contains(h.absolutePos(near)) && !stopped.contains(h.absolutePos(far)) && !stopped.contains(h.absolutePos(stove)) && !stopped.contains(h.absolutePos(bench)), "only the machine within reach: " + stopped);
        h.assertTrue(EmpStops.stopped(level, h.absolutePos(near)) && EmpStops.left(level, h.absolutePos(near)) == 200 && hit.energy().getEnergyStored() == 0, "it is stopped for ten seconds and emptied: " + hit.energy().getEnergyStored());
        h.assertTrue(!EmpStops.stopped(level, h.absolutePos(far)) && spared.energy().getEnergyStored() == 5000 && !EmpStops.stopped(level, h.absolutePos(stove)), "one ten blocks off keeps running and keeps its energy; the furnace runs on");
        h.assertTrue(level.getBlockState(h.absolutePos(near)).is(ModBlocks.WEAPON_ENHANCER.get()), "no block is broken");
        // a second burst while it is stopped keeps it stopped for ten seconds from then (D400), and there is nothing more to take
        hit.energy().set(1000);
        h.assertTrue(EmpMachines.burst(level, at, 3, null).contains(h.absolutePos(near)) && EmpStops.left(level, h.absolutePos(near)) == 200 && hit.energy().getEnergyStored() == 0, "hit again, stopped again from now and emptied again");
        h.assertTrue(EmpMachines.burst(level, at, 0, null).isEmpty() && Math.abs(EmpMachines.distance(new Vec3(0.5, 3.5, 0.5), BlockPos.ZERO) - 2.5) < 1e-9 && EmpMachines.distance(new Vec3(0.5, 0.5, 0.5), BlockPos.ZERO) == 0, "no reach, no burst; a block's distance is to its nearest face");
        // a player's burst outside every region and away from spawn is allowed
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        if (!RegionGuard.installed()) h.assertTrue(EmpMachines.burst(level, at, 3, p).contains(h.absolutePos(near)), "with no Region Guard a player's burst stops it too");
        EmpStops.clear();
        h.assertTrue(!EmpStops.any() && !EmpStops.stopped(level, h.absolutePos(near)), "cleared, nothing is stopped");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp_machines_npc")
    public void a_burst_whose_shooter_is_no_player_stops_no_machine_and_no_cable(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos near = new BlockPos(4, 2, 4), wire = new BlockPos(5, 2, 4);
        WeaponEnhancerBlockEntity machine = enhancer(h, near, 5000);
        Block cable = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("mekanism", "basic_universal_cable"));
        boolean withCable = Mekanism.isLoaded() && cable != null && cable != Blocks.AIR;
        if (withCable) h.setBlock(wire, cable);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 4.5, 4.5));
        net.minecraft.world.entity.monster.Zombie npc = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(10, 2, 10));
        h.assertTrue(EmpMachines.burst(level, at, 3, npc).isEmpty(), "a mob's burst stops no machine (D494)");
        h.assertTrue(!EmpStops.stopped(level, h.absolutePos(near)) && machine.energy().getEnergyStored() == 5000, "the machine runs on with all its energy: " + machine.energy().getEnergyStored());
        if (withCable) h.assertTrue(!EmpStops.stopped(level, h.absolutePos(wire)), "nor is a cable stopped");
        npc.discard();
        // unchanged: a burst with no shooter at all still acts on machines (none of this mod's paths makes one: a summoned ball or grenade fades unburst)
        h.assertTrue(EmpMachines.burst(level, at, 3, null).contains(h.absolutePos(near)) && machine.energy().getEnergyStored() == 0, "a burst nobody fired still stops and empties it");
        if (withCable) h.assertTrue(EmpStops.stopped(level, h.absolutePos(wire)), "and stops the cable");
        if (!RegionGuard.installed()) {
            EmpStops.clear();
            machine.energy().set(5000);
            h.assertTrue(EmpMachines.burst(level, at, 3, TestPlayers.mockServerPlayer(h)).contains(h.absolutePos(near)) && machine.energy().getEnergyStored() == 0, "and with no Region Guard a player's does too");
        }
        EmpStops.clear();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp_machines_mek")
    public void a_mekanism_machine_is_emptied_and_an_energy_cube_loses_a_tenth(GameTestHelper h) {
        Block cube = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("mekanism", "basic_energy_cube")), chamber = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("mekanism", "enrichment_chamber"));
        if (!Mekanism.isLoaded() || cube == null || cube == Blocks.AIR) { // a run without Mekanism
            h.setBlock(new BlockPos(2, 2, 2), Blocks.FURNACE);
            BlockEntity plain = h.getBlockEntity(new BlockPos(2, 2, 2));
            h.assertTrue(!Mekanism.holdsEnergy(plain) && Mekanism.drain(plain, 1) == -1 && Mekanism.stored(plain) == -1 && !Mekanism.fill(plain), "without Mekanism its adapter does nothing to a block");
            h.succeed();
            return;
        }
        BlockPos a = new BlockPos(4, 2, 4), b = new BlockPos(6, 2, 4);
        h.setBlock(a, cube);
        h.setBlock(b, chamber);
        BlockEntity cubeBe = h.getBlockEntity(a), chamberBe = h.getBlockEntity(b);
        h.assertTrue(Mekanism.fill(cubeBe) && Mekanism.fill(chamberBe) && Mekanism.stored(cubeBe) > 0 && Mekanism.stored(chamberBe) > 0, "both are filled");
        double cubeFull = Mekanism.stored(cubeBe);
        h.assertTrue(cubeBe.getBlockState().is(EmpMachines.BATTERIES) && !chamberBe.getBlockState().is(EmpMachines.BATTERIES) && Math.abs(EmpMachines.share(cubeBe.getBlockState()) - 0.1) < 1e-9, "the cube is a battery, the chamber a machine");
        h.assertTrue(EmpMachines.isMachine(cubeBe) && EmpMachines.isMachine(chamberBe), "both are machines an EMP acts on");
        // a block that lives inside a multiblock (an Induction Matrix's cell) is the matrix's own and is never acted on by itself
        Block cell = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("mekanism", "basic_induction_cell"));
        BlockPos c = new BlockPos(8, 2, 4);
        h.setBlock(c, cell);
        BlockEntity cellBe = h.getBlockEntity(c);
        h.assertTrue(cellBe != null && !Mekanism.holdsEnergy(cellBe) && Mekanism.drain(cellBe, 1) == -1 && !cellBe.getBlockState().is(EmpMachines.BATTERIES) && !EmpMachines.isMachine(cellBe), "an Induction Cell is not a machine or a battery of its own");
        h.setBlock(c, Blocks.AIR);
        List<BlockPos> stopped = EmpMachines.burst(h.getLevel(), h.absoluteVec(new Vec3(5.5, 3, 4.5)), 3, null);
        h.assertTrue(stopped.contains(h.absolutePos(a)) && stopped.contains(h.absolutePos(b)) && EmpStops.stopped(h.getLevel(), h.absolutePos(a)) && EmpStops.stopped(h.getLevel(), h.absolutePos(b)), "both are stopped: " + stopped);
        h.assertTrue(Math.abs(Mekanism.stored(cubeBe) - cubeFull * 0.9) < cubeFull * 1e-6, "the cube keeps nine tenths: " + Mekanism.stored(cubeBe) + " of " + cubeFull);
        h.assertTrue(Mekanism.stored(chamberBe) == 0, "the chamber is emptied: " + Mekanism.stored(chamberBe));
        EmpStops.clear();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp_machines_rg")
    public void region_guard_s_emp_flag_keeps_a_stranger_s_burst_off_a_region_s_machines(GameTestHelper h) {
        if (!RegionGuard.installed()) {
            h.assertTrue(RegionGuard.empAllowed(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), TestPlayers.mockServerPlayer(h)), "without Region Guard an EMP is allowed anywhere");
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        BlockPos in = new BlockPos(12, 2, 4), out = new BlockPos(4, 2, 4);
        WeaponEnhancerBlockEntity inside = enhancer(h, in, 5000), outside = enhancer(h, out, 5000);
        Rg.remove(level, REGION);
        try {
            h.assertTrue(Rg.hasFlag(RegionGuard.EMP_FLAG), "this mod's flag is registered with Region Guard");
            h.assertTrue(RegionGuard.empAllowed(level, h.absolutePos(in), p) && !RegionGuard.failed(), "open ground allows it");
            String made = Rg.protect(level, REGION, h.absolutePos(new BlockPos(10, 1, 2)), h.absolutePos(new BlockPos(14, 6, 6)));
            h.assertTrue(made == null, "the region is drawn: " + made);
            h.assertTrue(!RegionGuard.empAllowed(level, h.absolutePos(in), p) && RegionGuard.empAllowed(level, h.absolutePos(out), p), "a stranger's EMP is refused inside a protected region with no flag set, as building is");
            h.assertTrue(EmpMachines.burst(level, h.absoluteVec(new Vec3(12.5, 4, 4.5)), 3, p).isEmpty() && !EmpStops.stopped(level, h.absolutePos(in)) && inside.energy().getEnergyStored() == 5000, "the machine inside runs on with its energy");
            h.assertTrue(EmpMachines.burst(level, h.absoluteVec(new Vec3(4.5, 4, 4.5)), 3, p).contains(h.absolutePos(out)) && outside.energy().getEnergyStored() == 0, "the one outside is stopped and emptied");
            // a Warden inside the region covers the machine outside it by distance, but answers no stranger: its charges are not theirs to spend
            EmpStops.clear();
            BlockPos wardenAt = new BlockPos(10, 2, 4), beside = new BlockPos(8, 2, 4);
            h.setBlock(wardenAt, ModBlocks.FARADAY_WARDEN.get());
            com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity warden = (com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity) h.getBlockEntity(wardenAt);
            warden.items().setStackInSlot(com.mrgregles.bsp_weapons.warden.Warding.RING_1, new ItemStack(com.mrgregles.bsp_weapons.registry.ModItems.DAMPING_RINGS.get(0).get()));
            warden.setCharges(4);
            enhancer(h, beside, 5000);
            h.assertTrue(com.mrgregles.bsp_weapons.warden.Warding.covers(h.absolutePos(wardenAt), h.absolutePos(beside)) && !RegionGuard.empAllowed(level, h.absolutePos(wardenAt), p) && RegionGuard.empAllowed(level, h.absolutePos(beside), p), "the Warden is inside the region, the machine it reaches is outside");
            h.assertTrue(EmpMachines.burst(level, h.absoluteVec(new Vec3(8.5, 3.5, 4.5)), 1, p).contains(h.absolutePos(beside)) && EmpStops.left(level, h.absolutePos(beside)) == 200 && warden.charges() == 4, "the stranger's pulse stops that machine for the whole ten seconds and costs the Warden nothing");
            EmpStops.clear();
            h.assertTrue(EmpMachines.burst(level, h.absoluteVec(new Vec3(8.5, 3.5, 4.5)), 1, null).contains(h.absolutePos(beside)) && EmpStops.left(level, h.absolutePos(beside)) == 140 && warden.charges() == 3, "a burst nobody fired is answered as ever");
            h.setBlock(wardenAt, Blocks.AIR);
            h.setBlock(beside, Blocks.AIR);
            String flagged = Rg.flag(level, REGION, RegionGuard.EMP_FLAG, "allow");
            h.assertTrue(flagged == null, "emp is allowed in the region: " + flagged);
            h.assertTrue(RegionGuard.empAllowed(level, h.absolutePos(in), p) && EmpMachines.burst(level, h.absoluteVec(new Vec3(12.5, 4, 4.5)), 3, p).contains(h.absolutePos(in)) && inside.energy().getEnergyStored() == 0, "with the flag set to allow, the machine inside is stopped and emptied");
            h.assertTrue(!RegionGuard.failed(), "every question reached Region Guard's api");
        } finally {
            Rg.remove(level, REGION);
            EmpStops.clear();
        }
        h.succeed();
    }

    /** Whether this player's burst beside the machine stopped and emptied it; the machine is filled and running again before and after. */
    private static boolean stops(GameTestHelper h, WeaponEnhancerBlockEntity machine, ServerPlayer by) {
        ServerLevel level = h.getLevel();
        BlockPos at = machine.getBlockPos();
        EmpStops.clear();
        machine.energy().set(5000);
        boolean hit = EmpMachines.burst(level, Vec3.atCenterOf(at).add(0, 1.5, 0), 2, by).contains(at), stopped = EmpStops.stopped(level, at);
        int left = machine.energy().getEnergyStored();
        EmpStops.clear();
        h.assertTrue(hit == stopped && left == (hit ? 0 : 5000), "stopped and emptied, or neither: " + hit + ", " + stopped + ", " + left + " FE");
        return hit;
    }

    /**
     * The totem rule on this mod's flag (WP-R6, Region Guard 0.11.4): in a protected region a raider's EMP is refused, but not
     * within the steal radius of another player's placed totem, where they may build too; the region's own flag cannot refuse it there.
     */
    @GameTest(template = EMPTY, batch = "emp_machines_totem", timeoutTicks = 500)
    public void in_a_region_a_raiders_emp_works_near_another_players_totem_and_nowhere_else(GameTestHelper h) {
        if (!RegionGuard.installed()) {
            h.succeed();
            return;
        }
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            String region = "bsp_weapons_emp_totem_test";
            BlockPos totem = new BlockPos(2, 2, 12), near = new BlockPos(5, 2, 12), far = new BlockPos(21, 2, 12);
            ServerPlayer raider = TestPlayers.mockServerPlayer(h);
            WeaponEnhancerBlockEntity by = enhancer(h, near, 5000), off = enhancer(h, far, 5000);
            var ledger = com.mrgregles.bsp_core.data.TotemLedger.get(level.getServer());
            var where = net.minecraft.core.GlobalPos.of(level.dimension(), h.absolutePos(totem));
            int radius = com.mrgregles.bsp_core.api.BspTotems.stealRadius();
            Rg.remove(level, region);
            try {
                h.assertTrue(near.getX() - totem.getX() <= radius && far.getX() - totem.getX() > radius, "one machine within the steal radius, one beyond it: " + radius);
                String made = Rg.protect(level, region, h.absolutePos(new BlockPos(1, 1, 1)), h.absolutePos(new BlockPos(22, 8, 22)));
                h.assertTrue(made == null, "the region is drawn: " + made);
                h.assertTrue(!stops(h, by, raider) && !stops(h, off, raider), "with no totem a stranger's EMP is refused at both");
                h.setBlock(totem, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
                ledger.recordPlaced(java.util.UUID.randomUUID(), where, 0);
                h.assertTrue(stops(h, by, raider), "near another player's totem it stops the machine");
                h.assertTrue(!stops(h, off, raider), "beyond the steal radius it is refused as before");
                String flagged = Rg.flag(level, region, RegionGuard.EMP_FLAG, "deny");
                h.assertTrue(flagged == null, "emp is denied in the region: " + flagged);
                h.assertTrue(stops(h, by, raider) && !stops(h, off, raider), "a deny on the flag does not keep a raider off near the totem, and does beyond it");
                ledger.recordRemoved(where);
                ledger.recordPlaced(raider.getUUID(), where, 0);
                h.assertTrue(!stops(h, by, raider) && !stops(h, off, raider), "their own totem gives them nothing");
                h.assertTrue(!RegionGuard.failed(), "every question reached Region Guard's api");
            } finally {
                ledger.recordRemoved(where);
                Rg.remove(level, region);
                EmpStops.clear();
                for (BlockPos p : new BlockPos[] {totem, near, far}) h.setBlock(p, Blocks.AIR);
                raider.discard();
            }
            h.succeed();
        });
    }

    /** Region Guard's own classes, for a run that has them. */
    private static final class Rg {
        private static com.mrgregles.bsp_region_guard.api.RegionGuardApi api() {
            return com.mrgregles.bsp_region_guard.api.RegionGuardApi.get();
        }

        static boolean hasFlag(String name) {
            return api().regions().flags().stream().anyMatch(f -> f.toString().contains(name));
        }

        static String protect(ServerLevel level, String id, BlockPos a, BlockPos b) {
            var made = api().admin().create(level, com.mrgregles.bsp_region_guard.api.RegionAdmin.NewRegion.protectedRegion(id, com.mrgregles.bsp_region_guard.api.Cuboid.of(a, b), 10), "bsp_weapons test");
            return made.ok() ? null : made.message();
        }

        static String flag(ServerLevel level, String id, String flag, String value) {
            var view = api().regions().view(level, id);
            if (view == null) return "no such region";
            var set = api().admin().setFlag(level, id, view.version(), "bsp_weapons test", flag, value, null);
            return set.ok() ? null : set.message();
        }

        static void remove(ServerLevel level, String id) {
            var view = api().regions().view(level, id);
            if (view != null) api().admin().remove(level, id, view.version(), "bsp_weapons test");
        }
    }

    /** A ball whose shooter has gone acts on no machine; a spectator's pulse is refused; one store behind several blocks pays once. */
    @GameTest(template = EMPTY, batch = "emp_machines", timeoutTicks = 400)
    public void a_ball_whose_shooter_has_gone_leaves_machines_alone_and_a_shared_store_pays_once(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            ServerPlayer p = TestPlayers.mockServerPlayer(h);
            TestPlayers.setMode(p, net.minecraft.world.level.GameType.SURVIVAL);
            com.mrgregles.bsp_weapons.weapon.PulseEntity fired = new com.mrgregles.bsp_weapons.weapon.PulseEntity(level, p, 2, 32, 0x19D3B0, 3, 60);
            com.mrgregles.bsp_weapons.weapon.PulseEntity nobodys = new com.mrgregles.bsp_weapons.weapon.PulseEntity(com.mrgregles.bsp_weapons.registry.ModEntities.EMP_PULSE.get(), level);
            h.assertTrue(fired.actsOnMachines() && nobodys.actsOnMachines(), "a ball whose shooter is here acts on machines, and so does one nobody fired");
            // saved and read again, a fired ball is still a fired ball
            net.minecraft.nbt.CompoundTag saved = fired.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            com.mrgregles.bsp_weapons.weapon.PulseEntity read = new com.mrgregles.bsp_weapons.weapon.PulseEntity(com.mrgregles.bsp_weapons.registry.ModEntities.EMP_PULSE.get(), level);
            read.load(saved);
            h.assertTrue(saved.getBoolean("Fired") && !read.actsOnMachines(), "read back with its shooter nowhere in this world, it acts on none");
            saved.remove("Fired");
            read.load(saved);
            h.assertTrue(!read.actsOnMachines(), "a saved ball that does not say is taken as fired");
            p.discard();
            h.assertTrue(!fired.actsOnMachines(), "its shooter gone, the ball acts on no machine");
            // a ball read back from a save has outlived its shot: it fades on its first tick and bursts on nothing
            read.setPos(h.absoluteVec(new Vec3(2.5, 3.5, 2.5)));
            read.tick();
            h.assertTrue(read.isRemoved(), "a ball read from a save is gone on its first tick");
            // a spectator's pulse is refused where a player's is not
            BlockPos at = new BlockPos(4, 2, 10);
            WeaponEnhancerBlockEntity machine = enhancer(h, at, 5000);
            ServerPlayer watcher = TestPlayers.mockServerPlayer(h);
            TestPlayers.setMode(watcher, net.minecraft.world.level.GameType.SPECTATOR);
            Vec3 over = h.absoluteVec(new Vec3(4.5, 3.5, 10.5));
            h.assertTrue(EmpMachines.burst(level, over, 2, watcher).isEmpty() && machine.energy().getEnergyStored() == 5000 && !EmpStops.stopped(level, h.absolutePos(at)), "a spectator's burst touches no machine");
            // what one burst has left in batteries of a kind: a second block showing exactly that is the same store
            EmpMachines.Shared shared = new EmpMachines.Shared();
            h.assertTrue(!shared.seen(Blocks.FURNACE, 900), "nothing seen yet");
            shared.left(Blocks.FURNACE, 900);
            h.assertTrue(shared.seen(Blocks.FURNACE, 900) && !shared.seen(Blocks.FURNACE, 1000) && !shared.seen(Blocks.CHEST, 900), "the same kind holding the same is the same store; a fuller one, or another kind, is not");
            shared.left(Blocks.FURNACE, 0);
            h.assertTrue(!shared.seen(Blocks.FURNACE, 0) && !shared.seen(Blocks.FURNACE, -1), "an empty store is never taken for another");
            h.assertTrue(EmpMachines.held(machine) == 5000, "a machine's energy as an EMP reads it");
            h.setBlock(at, Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * The whole way: a ball in flight meets a machine and its burst stops and empties it; one whose shooter has gone bursts and leaves it
     * running. The balls are fired only once the ground they cross is running: a shot ends without a burst where the server is not
     * running the world, and the test's ground may still be loading when it starts.
     */
    @GameTest(template = EMPTY, batch = "emp_machines_flight", timeoutTicks = 400)
    public void a_ball_that_flies_into_a_machine_stops_and_empties_it_unless_its_shooter_has_gone(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        ServerLevel level = h.getLevel();
        BlockPos hitAt = new BlockPos(10, 2, 4), sparedAt = new BlockPos(10, 2, 14);
        WeaponEnhancerBlockEntity hit = enhancer(h, hitAt, 5000), spared = enhancer(h, sparedAt, 5000);
        ServerPlayer shooter = TestPlayers.mockServerPlayer(h); // a player: a mob's ball would stop no machine (D494)
        Vec3 stands = h.absoluteVec(new Vec3(3.5, 2, 4.5));
        shooter.moveTo(stands.x, stands.y, stands.z, -90f, 0f);
        com.mrgregles.bsp_weapons.weapon.PulseEntity[] balls = new com.mrgregles.bsp_weapons.weapon.PulseEntity[2];
        h.onEachTick(() -> {
            if (balls[0] != null) return;
            for (int x = 0; x <= 23; x++) for (int z : new int[] {4, 14}) if (!level.isPositionEntityTicking(h.absolutePos(new BlockPos(x, 2, z)))) return;
            com.mrgregles.bsp_weapons.weapon.PulseEntity ball = new com.mrgregles.bsp_weapons.weapon.PulseEntity(level, shooter, 0, 32, 0x19D3B0, 2, 60);
            ball.setPos(ball.getX(), h.absoluteVec(new Vec3(0, 2.5, 0)).y, ball.getZ());
            ball.fly(new Vec3(1, 0, 0));
            level.addFreshEntity(ball);
            ServerPlayer gone = TestPlayers.mockServerPlayer(h);
            Vec3 from = h.absoluteVec(new Vec3(3.5, 2.5, 14.5));
            gone.moveTo(from.x, from.y - 1.5, from.z, -90f, 0f);
            com.mrgregles.bsp_weapons.weapon.PulseEntity orphan = new com.mrgregles.bsp_weapons.weapon.PulseEntity(level, gone, 0, 32, 0x19D3B0, 2, 60);
            orphan.setPos(from.x, from.y, from.z);
            orphan.fly(new Vec3(1, 0, 0));
            level.addFreshEntity(orphan);
            gone.discard(); // the shooter leaves while their ball is in the air
            balls[0] = ball;
            balls[1] = orphan;
        });
        h.succeedWhen(() -> {
            com.mrgregles.bsp_weapons.weapon.PulseEntity ball = balls[0], orphan = balls[1];
            h.assertTrue(ball != null && ball.isRemoved() && orphan.isRemoved(), "both balls are fired and have landed");
            boolean met = EmpStops.stopped(level, h.absolutePos(hitAt)) && hit.energy().getEnergyStored() == 0;
            if (!met) h.fail("the ball met the machine, and its burst stopped and emptied it [stopped " + EmpStops.stopped(level, h.absolutePos(hitAt)) + ", energy " + hit.energy().getEnergyStored()
                    + ", shooter() " + ball.shooter() + ", shooter alive " + shooter.isAlive() + ", ball at " + h.relativeVec(ball.position()) + " after " + ball.travelled() + " blocks]");
            h.assertTrue(!EmpStops.stopped(level, h.absolutePos(sparedAt)) && spared.energy().getEnergyStored() == 5000, "the ball whose shooter had gone burst on the other and left it running with its energy");
            shooter.discard();
            h.setBlock(hitAt, Blocks.AIR);
            h.setBlock(sparedAt, Blocks.AIR);
        });
    }

    /** D512: a ball that bursts on a Range Target tells it of the hit first, so the target reads it, as it reads a lance or a grenade. */
    @GameTest(template = EMPTY, batch = "emp_machines_ball", timeoutTicks = 200)
    public void a_ball_that_bursts_on_a_range_target_is_read_by_it(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        ServerLevel level = h.getLevel();
        BlockPos targetAt = new BlockPos(10, 2, 4);
        h.setBlock(targetAt, com.mrgregles.bsp_weapons.registry.ModBlocks.RANGE_TARGET.get());
        com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity target = (com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity) h.getBlockEntity(targetAt);
        ServerPlayer shooter = TestPlayers.mockServerPlayer(h);
        Vec3 stands = h.absoluteVec(new Vec3(3.5, 2, 4.5));
        shooter.moveTo(stands.x, stands.y, stands.z, -90f, 0f);
        com.mrgregles.bsp_weapons.weapon.PulseEntity[] ball = new com.mrgregles.bsp_weapons.weapon.PulseEntity[1];
        TestGround.whenRunning(h, () -> {
            h.assertTrue(target.hits() == 0, "the target has read nothing yet");
            ball[0] = new com.mrgregles.bsp_weapons.weapon.PulseEntity(level, shooter, 0, 32, 0x19D3B0, 2, 60);
            ball[0].setPos(ball[0].getX(), h.absoluteVec(new Vec3(0, 2.5, 0)).y, ball[0].getZ());
            ball[0].fly(new Vec3(1, 0, 0));
            level.addFreshEntity(ball[0]);
        });
        h.succeedWhen(() -> {
            h.assertTrue(ball[0] != null && ball[0].isRemoved(), "the ball is fired and has burst");
            h.assertTrue(target.hits() == 1, "the target read the ball once: " + target.hits());
            shooter.discard();
            EmpStops.clear();
            h.setBlock(targetAt, Blocks.AIR);
        });
    }

    /** D399: BSP-Core's totems, Projector and plasma blocks are never acted on; its energy machines stop like any other. */
    @GameTest(template = EMPTY, batch = "emp_machines", timeoutTicks = 400)
    public void what_is_emp_proof_is_left_alone_and_bsp_cores_energy_blocks_are_not(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String name : new String[] {"shatter_totem", "anti_totem", "decoy_totem", "demo_totem", "totem_projector", "projector_base", "plasma_extractor", "plasma_injector", "plasma_interface", "plasma_repeater", "plasma_valve", "plasma_battery_1", "plasma_battery_4"}) {
            Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bsp_core", name));
            h.assertTrue(block != null && block != Blocks.AIR && block.defaultBlockState().is(EmpMachines.PROOF), "bsp_core:" + name + " is a block and is EMP proof");
        }
        BlockPos at = new BlockPos(6, 2, 18);
        h.setBlock(at, ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bsp_core", "plasma_battery_1")));
        BlockEntity battery = h.getBlockEntity(at);
        Vec3 over = h.absoluteVec(new Vec3(6.5, 3.5, 18.5));
        h.assertTrue((battery == null || !EmpMachines.isMachine(battery)) && EmpMachines.burst(level, over, 2, null).isEmpty() && !EmpStops.stopped(level, h.absolutePos(at)), "a Plasma Battery in a burst is not stopped");
        h.setBlock(at, Blocks.AIR);
        Block base = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bsp_core", "decoy_power_base"));
        h.assertTrue(base != null && base != Blocks.AIR && !base.defaultBlockState().is(EmpMachines.PROOF), "the Decoy Power Base is a block and is not EMP proof");
        h.setBlock(at, base);
        BlockEntity powered = h.getBlockEntity(at);
        h.assertTrue(powered != null && EmpMachines.isMachine(powered), "it holds energy, so it is a machine to an EMP");
        h.assertTrue(EmpMachines.burst(level, over, 2, null).contains(h.absolutePos(at)) && EmpStops.left(level, h.absolutePos(at)) == 200, "and a burst stops it for ten seconds like any other (D399)");
        h.getLevel().removeBlockEntity(h.absolutePos(at));
        h.setBlock(at, Blocks.AIR);
        h.succeed();
    }
}
