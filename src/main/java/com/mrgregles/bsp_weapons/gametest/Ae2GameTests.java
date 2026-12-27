package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.Ae2;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Applied Energistics 2's own blocks against this mod's (WP-16d), run with {@code -PwithAe2}; without AE2 each test passes with
 * nothing to look at. Every AE2 class is named in the nested class alone, so the tests load without it.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class Ae2GameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos TOWER = new BlockPos(5, 2, 5);

    private static boolean loaded() {
        return ModList.get().isLoaded("ae2");
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static Block ae2(String path) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation("ae2", path));
    }

    /** A Fabricator with a card in, a pattern provider on its tower and a creative energy cell on that. */
    private static WeaponFabricatorBlockEntity fed(GameTestHelper h, Job job) {
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(TOWER), Direction.SOUTH);
        WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(TOWER);
        be.energy().set(be.energy().getMaxEnergyStored());
        be.items().setStackInSlot(Fabricating.CARD, ModItems.JOB_CARD.get().of(job));
        h.setBlock(TOWER.above(), ae2("pattern_provider"));
        h.setBlock(TOWER.above(2), ae2("creative_energy_cell"));
        return be;
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 400)
    public void a_pattern_provider_feeds_a_carded_fabricator_whatever_the_patterns_order(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            Job slug = Job.recipe(id("heavy_slug"));
            WeaponFabricatorBlockEntity be = fed(h, slug);
            ItemStack iron = new ItemStack(Items.IRON_INGOT), tetrium = Fabricating.extraNeed(slug, h.getLevel()).stacks().get(0), made = Fabricating.recipe(h.getLevel(), slug.id()).result().copy();
            h.startSequence()
                    .thenExecuteAfter(5, () -> Api.pattern(h, TOWER.above(), made, tetrium, iron)) // Tetrium first: MATERIAL would take it with no card in
                    .thenExecuteAfter(60, () -> h.assertTrue(Api.push(h, TOWER.above()), "the provider, powered, pushes its pattern into the Fabricator"))
                    .thenExecuteAfter(15, () -> h.assertTrue(be.state().working() && be.state().product().is(made.getItem()), "and the card's job starts by itself: " + be.items().getStackInSlot(Fabricating.MATERIAL) + ", " + be.items().getStackInSlot(Fabricating.EXTRA)))
                    .thenExecuteAfter(Fabricating.ticks(), () -> h.assertTrue(Api.same(be.items().getStackInSlot(Fabricating.OUT), made) && be.items().getStackInSlot(Fabricating.OUT).getCount() == made.getCount(), "what comes out is what the pattern names, to AE2: " + be.items().getStackInSlot(Fabricating.OUT)))
                    .thenExecute(() -> clear(h))
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 400)
    public void a_part_without_a_catalyst_is_the_patterns_part_and_a_rolled_one_is_another(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            Job job = Job.part(id("focused_barrel"));
            WeaponFabricatorBlockEntity be = fed(h, job);
            ItemStack iron = new ItemStack(Items.IRON_INGOT, 3), made = ModItems.part(id("focused_barrel")).of(id("iron"), Rarity.NORMAL);
            h.assertTrue(!Api.same(made, ModItems.part(id("focused_barrel")).of(id("iron"), Rarity.RARE)), "a rolled barrel is another item to AE2, so a pattern with a catalyst may never see its product (R5, D653)");
            h.startSequence()
                    .thenExecuteAfter(5, () -> Api.pattern(h, TOWER.above(), made, iron))
                    .thenExecuteAfter(60, () -> h.assertTrue(Api.push(h, TOWER.above()), "pushed"))
                    .thenExecuteAfter(15 + Fabricating.ticks(), () -> h.assertTrue(Api.same(be.items().getStackInSlot(Fabricating.OUT), made), "a barrel made with no catalyst is the very item the pattern names: " + be.items().getStackInSlot(Fabricating.OUT).getTag() + " / " + made.getTag()))
                    .thenExecute(() -> clear(h))
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 700)
    public void a_burst_turns_off_the_drive_in_its_reach_and_the_network_runs_on(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            BlockPos hit = new BlockPos(2, 2, 2), cell = new BlockPos(3, 2, 2), far = new BlockPos(4, 2, 2);
            h.setBlock(hit, ae2("drive"));
            h.setBlock(cell, ae2("creative_energy_cell"));
            h.setBlock(far, ae2("drive"));
            h.startSequence()
                    .thenExecuteAfter(5, () -> { Api.fill(h, hit, Items.DIAMOND, 10); Api.fill(h, far, Items.IRON_INGOT, 20); })
                    .thenExecuteAfter(60, () -> {
                        h.assertTrue(Api.stored(h, far, Items.DIAMOND) == 10 && Api.stored(h, far, Items.IRON_INGOT) == 20, "a network of two drives: " + Api.stored(h, far, Items.DIAMOND) + ", " + Api.stored(h, far, Items.IRON_INGOT));
                        var stopped = EmpMachines.burst(h.getLevel(), h.absolutePos(hit).getCenter(), 0.4, null);
                        h.assertTrue(stopped.equals(java.util.List.of(h.absolutePos(hit))), "the burst acts on the drive in reach alone: " + stopped);
                        h.assertTrue(!Api.active(h, hit) && Api.active(h, far), "it is off, the other on");
                    })
                    .thenExecuteAfter(3, () -> h.assertTrue(Api.stored(h, far, Items.DIAMOND) == 0 && Api.stored(h, far, Items.IRON_INGOT) == 20, "its items are out of reach and the network goes on with the rest: " + Api.stored(h, far, Items.DIAMOND) + ", " + Api.stored(h, far, Items.IRON_INGOT)))
                    .thenExecuteAfter(EmpMachines.stopTicks() - 10, () -> h.assertTrue(!Api.active(h, hit) && Api.stored(h, far, Items.DIAMOND) == 0, "still, near the end of a machine's stop"))
                    .thenExecuteAfter(12, () -> h.assertTrue(Api.active(h, hit) && Api.stored(h, far, Items.DIAMOND) == 10, "then it is back by itself, its items with it: " + Api.stored(h, far, Items.DIAMOND)))
                    .thenExecute(() -> { for (BlockPos at : new BlockPos[] {hit, cell, far}) h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 700)
    public void a_burst_holds_a_bus_and_it_works_again_by_itself(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            BlockPos chest = new BlockPos(1, 2, 5), bus = new BlockPos(2, 2, 5), drive = new BlockPos(3, 2, 5), cell = new BlockPos(4, 2, 5), bare = new BlockPos(3, 3, 5);
            h.setBlock(chest, net.minecraft.world.level.block.Blocks.CHEST);
            h.setBlock(drive, ae2("drive"));
            h.setBlock(cell, ae2("creative_energy_cell"));
            Api.part(h, bus, null, "fluix_glass_cable");
            Api.part(h, bus, Direction.WEST, "import_bus");
            Api.part(h, bare, null, "fluix_glass_cable");
            var box = (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getBlockEntity(chest);
            h.startSequence()
                    .thenExecuteAfter(5, () -> Api.fill(h, drive, Items.IRON_INGOT, 1))
                    .thenExecuteAfter(60, () -> {
                        h.assertTrue(!Ae2.isDevice(h.getBlockEntity(bare)) && Ae2.isDevice(h.getBlockEntity(bus)), "a cable alone is no device, one with a bus on it is");
                        h.assertTrue(EmpMachines.burst(h.getLevel(), h.absolutePos(bus).getCenter(), 0.4, null).size() == 1, "the burst acts on the bus's block");
                        box.setItem(0, new ItemStack(Items.DIAMOND, 10));
                    })
                    .thenExecuteAfter(EmpMachines.stopTicks() - 10, () -> h.assertTrue(box.getItem(0).getCount() == 10 && Api.active(h, drive), "the bus takes nothing while it is stopped, the drive beside it running: " + box.getItem(0)))
                    .thenExecuteAfter(140, () -> h.assertTrue(box.getItem(0).getCount() < 10 && Api.stored(h, drive, Items.DIAMOND) + box.getItem(0).getCount() == 10, "and takes from the chest again afterwards, untouched, nothing lost: " + box.getItem(0) + ", " + Api.stored(h, drive, Items.DIAMOND)))
                    .thenExecute(() -> { for (BlockPos at : new BlockPos[] {chest, bus, drive, cell, bare}) h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 700)
    public void a_stopped_provider_pushes_nothing_and_an_energy_cell_loses_its_tenth(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            Job job = Job.part(id("focused_barrel"));
            WeaponFabricatorBlockEntity be = fed(h, job);
            BlockPos provider = TOWER.above(), cell = new BlockPos(1, 2, 1);
            h.setBlock(cell, ae2("energy_cell"));
            h.startSequence()
                    .thenExecuteAfter(5, () -> { Api.pattern(h, provider, ModItems.part(id("focused_barrel")).of(id("iron"), Rarity.NORMAL), new ItemStack(Items.IRON_INGOT, 3)); Api.charge(h, cell); })
                    .thenExecuteAfter(60, () -> {
                        EmpMachines.burst(h.getLevel(), h.absolutePos(provider).getCenter(), 0.4, null);
                        h.assertTrue(!Api.push(h, provider) && be.items().getStackInSlot(Fabricating.MATERIAL).isEmpty(), "a stopped provider pushes nothing");
                        double held = Api.power(h, cell);
                        EmpMachines.burst(h.getLevel(), h.absolutePos(cell).getCenter(), 0.4, null);
                        h.assertTrue(held > 1000 && Math.abs(Api.power(h, cell) - held * 0.9) < 1, "an energy cell loses a battery's tenth (D407, D649): " + held + " to " + Api.power(h, cell));
                    })
                    .thenExecuteAfter(EmpMachines.stopTicks() + 5, () -> h.assertTrue(Api.push(h, provider), "and the provider pushes again after"))
                    .thenExecute(() -> { clear(h); h.setBlock(cell, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 1500)
    public void a_device_that_never_asks_for_power_stops_too_and_a_crafting_cpu_stops_whole(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            BlockPos charger = new BlockPos(2, 2, 2), cell = new BlockPos(3, 2, 2), unit = new BlockPos(4, 2, 2), storage = new BlockPos(5, 2, 2);
            h.setBlock(cell, ae2("creative_energy_cell"));
            h.setBlock(charger, ae2("charger"));
            h.setBlock(unit, ae2("crafting_unit"));
            h.setBlock(storage, ae2("1k_crafting_storage"));
            net.minecraft.world.item.Item raw = ForgeRegistries.ITEMS.getValue(new ResourceLocation("ae2", "certus_quartz_crystal")), charged = ForgeRegistries.ITEMS.getValue(new ResourceLocation("ae2", "charged_certus_quartz_crystal"));
            h.startSequence()
                    .thenExecuteAfter(60, () -> {
                        h.assertTrue(Ae2.whole(h.getBlockEntity(unit)) != null && Ae2.whole(h.getBlockEntity(unit)) == Ae2.whole(h.getBlockEntity(storage)), "two blocks make one crafting CPU");
                        h.assertTrue(EmpMachines.burst(h.getLevel(), h.absolutePos(unit).getCenter().add(0.3, 0, 0), 0.4, null).size() == 1, "a burst on both counts it once");
                        h.assertTrue(!Api.active(h, unit) && !Api.active(h, storage), "and both its blocks are off");
                        h.assertTrue(EmpMachines.burst(h.getLevel(), h.absolutePos(charger).getCenter(), 0.4, null).size() == 1, "a burst on the charger");
                        Api.slot(h, charger).setItemDirect(0, new ItemStack(raw));
                    })
                    .thenExecuteAfter(EmpMachines.stopTicks() - 5, () -> h.assertTrue(Api.slot(h, charger).getStackInSlot(0).is(raw), "it charges nothing while it is stopped, the network's power beside it"))
                    // AE2's charger finishes a crystal by chance, one try in five, a try every ten ticks: no fixed wait is long enough every time
                    .thenWaitUntil(() -> h.assertTrue(Api.slot(h, charger).getStackInSlot(0).is(charged) && Api.active(h, unit) && Api.active(h, storage), "and works again by itself, the CPU too: " + Api.slot(h, charger).getStackInSlot(0) + ", on: unit " + Api.active(h, unit) + ", storage " + Api.active(h, storage) + ", charger " + Api.active(h, charger)))
                    .thenExecute(() -> { for (BlockPos at : new BlockPos[] {charger, cell, unit, storage}) h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 400)
    public void a_wall_of_drives_hides_no_machine_and_a_controller_loses_a_tenth(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            for (int x = 0; x < 5; x++) for (int y = 2; y < 5; y++) for (int z = 0; z < 5; z++) h.setBlock(new BlockPos(x, y, z), ae2("drive"));
            BlockPos far = new BlockPos(6, 2, 6);
            WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(far), Direction.SOUTH);
            h.startSequence()
                    .thenExecuteAfter(20, () -> {
                        var stopped = EmpMachines.burst(h.getLevel(), h.absolutePos(new BlockPos(2, 3, 2)).getCenter(), 8, null);
                        long drives = stopped.stream().filter(at -> h.getLevel().getBlockState(at).is(ae2("drive"))).count();
                        h.assertTrue(stopped.contains(h.absolutePos(far)) && drives == EmpMachines.MAX_AE2, "seventy-five drives nearer than it, sixty-four of them stopped, and the Fabricator is too: " + drives + " of " + stopped.size());
                        h.assertTrue(EmpMachines.share(ae2("controller").defaultBlockState()) == EmpMachines.share(ae2("energy_cell").defaultBlockState()) && EmpMachines.share(ae2("controller").defaultBlockState()) < 1, "a controller gives up a battery's share, not all, so the network keeps its power (D649)");
                    })
                    .thenExecute(() -> {
                        for (int x = 0; x < 5; x++) for (int y = 2; y < 5; y++) for (int z = 0; z < 5; z++) h.setBlock(new BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.AIR);
                        h.getLevel().destroyBlock(h.absolutePos(far), false);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 700)
    public void a_burst_on_the_controller_leaves_the_network_running(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            BlockPos controller = new BlockPos(2, 2, 2), drive = new BlockPos(3, 2, 2);
            h.setBlock(controller, ae2("controller"));
            h.setBlock(drive, ae2("drive"));
            double[] held = new double[1];
            h.startSequence()
                    .thenExecuteAfter(5, () -> { Api.charge(h, controller); Api.fill(h, drive, Items.DIAMOND, 10); })
                    .thenExecuteAfter(60, () -> {
                        held[0] = Api.power(h, controller);
                        h.assertTrue(held[0] > 4000 && Api.active(h, drive) && Api.stored(h, drive, Items.DIAMOND) == 10, "a network with its power in the controller alone: " + held[0]);
                        h.assertTrue(EmpMachines.burst(h.getLevel(), h.absolutePos(controller).getCenter(), 0.4, null).size() == 1 && !Api.active(h, controller), "a burst on the controller turns it off");
                        h.assertTrue(Math.abs(Api.power(h, controller) - held[0] * 0.9) < 1, "it loses a tenth: " + held[0] + " to " + Api.power(h, controller));
                    })
                    .thenExecuteAfter(3, () -> h.assertTrue(Api.active(h, drive) && Api.stored(h, drive, Items.DIAMOND) == 10, "and the network runs on (D649)"))
                    .thenExecuteAfter(EmpMachines.stopTicks() - 10, () -> h.assertTrue(!Api.active(h, controller) && Api.active(h, drive) && Api.stored(h, drive, Items.DIAMOND) == 10, "to the end of the stop, on the power the controller has left: " + Api.power(h, controller)))
                    .thenExecuteAfter(12, () -> h.assertTrue(Api.active(h, controller) && Api.active(h, drive), "and the controller is back by itself"))
                    .thenExecute(() -> { for (BlockPos at : new BlockPos[] {controller, drive}) h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 700)
    public void a_warden_shortens_a_drives_stop_for_one_charge(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            BlockPos drive = new BlockPos(2, 2, 2), cell = new BlockPos(3, 2, 2), at = new BlockPos(2, 2, 5);
            h.setBlock(drive, ae2("drive"));
            h.setBlock(cell, ae2("creative_energy_cell"));
            h.setBlock(at, com.mrgregles.bsp_weapons.registry.ModBlocks.FARADAY_WARDEN.get());
            var warden = (com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity) h.getBlockEntity(at);
            warden.items().setStackInSlot(com.mrgregles.bsp_weapons.warden.Warding.RING_1, new ItemStack(ModItems.DAMPING_RINGS.get(0).get()));
            warden.setCharges(4);
            h.startSequence()
                    .thenExecuteAfter(60, () -> {
                        h.assertTrue(warden.stopTicks() < EmpMachines.stopTicks() - 40 && Api.active(h, drive), "a Warden with one ring, and a drive on");
                        EmpMachines.burst(h.getLevel(), h.absolutePos(drive).getCenter(), 0.4, null);
                        h.assertTrue(!Api.active(h, drive) && warden.charges() == 3, "the drive is off and the Warden a charge down (D650): " + warden.charges());
                    })
                    .thenExecuteAfter(warden.stopTicks() - 10, () -> h.assertTrue(!Api.active(h, drive), "off to near the end of the Warden's time"))
                    .thenExecuteAfter(12, () -> h.assertTrue(Api.active(h, drive), "and back at its end, long before a bare drive's"))
                    .thenExecute(() -> { for (BlockPos b : new BlockPos[] {drive, cell, at}) h.setBlock(b, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 700)
    public void a_device_that_asks_its_network_and_not_its_node_is_off_too(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            BlockPos at = new BlockPos(3, 3, 3);
            h.setBlock(at, ae2("growth_accelerator"));
            for (Direction side : Direction.values()) h.setBlock(at.relative(side), ae2("creative_energy_cell")); // it joins a network by two of its sides
            h.startSequence()
                    .thenExecuteAfter(60, () -> {
                        h.assertTrue(Api.accelerates(h, at), "a growth accelerator with power");
                        EmpMachines.burst(h.getLevel(), h.absolutePos(at).getCenter(), 0.4, null);
                        h.assertTrue(!Api.accelerates(h, at) && Api.active(h, at.above()), "off, with the cells round it on");
                    })
                    .thenExecuteAfter(EmpMachines.stopTicks() + 2, () -> h.assertTrue(Api.accelerates(h, at), "and on again by itself"))
                    .thenExecute(() -> { for (Direction side : Direction.values()) h.setBlock(at.relative(side), net.minecraft.world.level.block.Blocks.AIR); h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 400)
    public void a_burst_on_an_energy_tunnels_far_end_leaves_the_battery_behind_it_alone(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            BlockPos battery = new BlockPos(0, 2, 5), in = new BlockPos(1, 2, 5), cell = new BlockPos(2, 2, 5), mid = new BlockPos(3, 2, 5), out = new BlockPos(4, 2, 5);
            var store = new net.minecraftforge.energy.EnergyStorage(1_000_000, 1_000_000, 1_000_000, 1_000_000);
            java.util.function.Consumer<net.minecraftforge.event.AttachCapabilitiesEvent<net.minecraft.world.level.block.entity.BlockEntity>> give = e -> { // a barrel stands in for a battery
                if (e.getObject() instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity) e.addCapability(id("test_battery"), new net.minecraftforge.common.capabilities.ICapabilityProvider() {
                    @Override
                    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, Direction side) {
                        return net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY.orEmpty(cap, net.minecraftforge.common.util.LazyOptional.of(() -> store));
                    }
                });
            };
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addGenericListener(net.minecraft.world.level.block.entity.BlockEntity.class, give);
            try {
                h.setBlock(battery, net.minecraft.world.level.block.Blocks.BARREL);
                h.getBlockEntity(battery);
            } finally {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(give);
            }
            h.setBlock(cell, ae2("creative_energy_cell"));
            for (BlockPos at : new BlockPos[] {in, mid, out}) Api.part(h, at, null, "fluix_glass_cable");
            Api.part(h, in, Direction.WEST, "fe_p2p_tunnel");
            Api.part(h, out, Direction.EAST, "fe_p2p_tunnel");
            h.startSequence()
                    .thenExecuteAfter(40, () -> Api.link(h, in, Direction.WEST, out, Direction.EAST))
                    .thenExecuteAfter(20, () -> {
                        var end = h.getBlockEntity(out).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY, Direction.EAST).resolve().orElseThrow();
                        h.assertTrue(end.getEnergyStored() == 1_000_000 && end.canExtract(), "the far end shows the battery and gives from it: " + end.getEnergyStored());
                        h.assertTrue(EmpMachines.burst(h.getLevel(), h.absolutePos(out).getCenter(), 0.4, null).size() == 1, "the burst acts on that end alone");
                        h.assertTrue(store.getEnergyStored() == 1_000_000, "the battery, out of its reach, keeps its energy: " + store.getEnergyStored());
                    })
                    .thenExecute(() -> { for (BlockPos at : new BlockPos[] {battery, in, cell, mid, out}) h.setBlock(at, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "ae2", timeoutTicks = 400)
    public void a_busy_interface_works_again_as_its_stop_ends_and_a_warden_over_part_of_a_cpu_answers_for_it(GameTestHelper h) {
        if (!loaded()) { h.succeed(); return; }
        TestGround.whenRunning(h, () -> {
            h.assertTrue(Ae2.missing().isEmpty(), "this AE2 has all that the mixins hold on to: " + Ae2.missing());
            BlockPos drive = new BlockPos(1, 2, 5), cell = new BlockPos(2, 2, 5), face = new BlockPos(3, 2, 5);
            BlockPos unit = new BlockPos(1, 2, 2), storage = new BlockPos(2, 2, 2), at = new BlockPos(6, 2, 2);
            h.setBlock(drive, ae2("drive"));
            h.setBlock(cell, ae2("creative_energy_cell"));
            h.setBlock(face, ae2("interface"));
            h.setBlock(unit, ae2("crafting_unit"));
            h.setBlock(storage, ae2("1k_crafting_storage"));
            h.setBlock(at, com.mrgregles.bsp_weapons.registry.ModBlocks.FARADAY_WARDEN.get());
            var warden = (com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity) h.getBlockEntity(at);
            warden.items().setStackInSlot(com.mrgregles.bsp_weapons.warden.Warding.RING_1, new ItemStack(ModItems.DAMPING_RINGS.get(0).get()));
            warden.setCharges(4);
            h.startSequence()
                    .thenExecuteAfter(5, () -> Api.fill(h, drive, Items.DIAMOND, 10))
                    .thenExecuteAfter(60, () -> {
                        EmpMachines.burst(h.getLevel(), h.absolutePos(unit).getCenter(), 0.4, null);
                        h.assertTrue(com.mrgregles.bsp_weapons.machine.EmpStops.left(h.getLevel(), h.absolutePos(unit)) == warden.stopTicks() && warden.charges() == 3, "the Warden reaches the CPU's other block alone, and the CPU stops whole: its time, for a charge");
                        Api.want(h, face, Items.DIAMOND, 5);
                        Ae2.stop(h.getBlockEntity(face), 40);
                    })
                    .thenExecuteAfter(38, () -> h.assertTrue(Api.has(h, face) == 0, "a stopped interface fetches nothing"))
                    .thenExecuteAfter(20, () -> h.assertTrue(Api.has(h, face) == 5, "and is at it again as its stop ends, not seconds later: " + Api.has(h, face)))
                    .thenExecute(() -> { for (BlockPos b : new BlockPos[] {drive, cell, face, unit, storage, at}) h.setBlock(b, net.minecraft.world.level.block.Blocks.AIR); })
                    .thenSucceed();
        });
    }

    private static void clear(GameTestHelper h) {
        for (int y = 2; y >= 0; y--) h.getLevel().destroyBlock(h.absolutePos(TOWER.above(y)), false);
    }

    /** Everything that names an AE2 class. */
    private static final class Api {
        static appeng.helpers.patternprovider.PatternProviderLogic logic(GameTestHelper h, BlockPos at) {
            return ((appeng.blockentity.crafting.PatternProviderBlockEntity) h.getBlockEntity(at)).getLogic();
        }

        static void pattern(GameTestHelper h, BlockPos at, ItemStack out, ItemStack... in) {
            appeng.api.stacks.GenericStack[] inputs = new appeng.api.stacks.GenericStack[in.length];
            for (int i = 0; i < in.length; i++) inputs[i] = appeng.api.stacks.GenericStack.fromItemStack(in[i]);
            ItemStack pattern = appeng.api.crafting.PatternDetailsHelper.encodeProcessingPattern(inputs, new appeng.api.stacks.GenericStack[] {appeng.api.stacks.GenericStack.fromItemStack(out)});
            logic(h, at).getPatternInv().setItemDirect(0, pattern);
            logic(h, at).updatePatterns();
        }

        /** As a crafting CPU does it: the pattern's inputs handed to the provider, which sends them into the block beside it. */
        static boolean push(GameTestHelper h, BlockPos at) {
            var logic = logic(h, at);
            if (logic.getAvailablePatterns().isEmpty()) return false;
            var pattern = logic.getAvailablePatterns().get(0);
            var needs = pattern.getInputs();
            appeng.api.stacks.KeyCounter[] inputs = new appeng.api.stacks.KeyCounter[needs.length];
            for (int i = 0; i < needs.length; i++) {
                inputs[i] = new appeng.api.stacks.KeyCounter();
                var one = needs[i].getPossibleInputs()[0];
                inputs[i].add(one.what(), one.amount() * needs[i].getMultiplier());
            }
            return logic.pushPattern(pattern, inputs);
        }

        static void fill(GameTestHelper h, BlockPos at, net.minecraft.world.item.Item item, int count) {
            ItemStack disk = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("ae2", "item_storage_cell_1k")));
            appeng.api.storage.StorageCells.getCellInventory(disk, null).insert(appeng.api.stacks.AEItemKey.of(item), count, appeng.api.config.Actionable.MODULATE, appeng.api.networking.security.IActionSource.empty());
            ((appeng.blockentity.storage.DriveBlockEntity) h.getBlockEntity(at)).getInternalInventory().setItemDirect(0, disk);
        }

        static appeng.api.networking.IGridNode node(GameTestHelper h, BlockPos at) {
            return ((appeng.api.networking.security.IActionHost) h.getBlockEntity(at)).getActionableNode();
        }

        static long stored(GameTestHelper h, BlockPos at, net.minecraft.world.item.Item item) {
            return node(h, at).getGrid().getStorageService().getInventory().getAvailableStacks().get(appeng.api.stacks.AEItemKey.of(item));
        }

        static boolean active(GameTestHelper h, BlockPos at) {
            return node(h, at).isActive();
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        static void part(GameTestHelper h, BlockPos at, Direction side, String item) {
            appeng.api.parts.PartHelper.setPart(h.getLevel(), h.absolutePos(at), side, null, (appeng.api.parts.IPartItem) ForgeRegistries.ITEMS.getValue(new ResourceLocation("ae2", item)));
        }

        /** Links two tunnels as a memory card does: the first the input, the second its output. */
        static void link(GameTestHelper h, BlockPos in, Direction inSide, BlockPos out, Direction outSide) {
            var from = (appeng.parts.p2p.P2PTunnelPart<?>) ((appeng.api.parts.IPartHost) h.getBlockEntity(in)).getPart(inSide);
            var to = (appeng.parts.p2p.P2PTunnelPart<?>) ((appeng.api.parts.IPartHost) h.getBlockEntity(out)).getPart(outSide);
            try {
                var set = appeng.parts.p2p.P2PTunnelPart.class.getDeclaredMethod("setOutput", boolean.class);
                set.setAccessible(true);
                set.invoke(to, true);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            var tunnels = appeng.me.service.P2PService.get(from.getGridNode().getGrid());
            short frequency = tunnels.newFrequency();
            tunnels.updateFreq(from, frequency);
            tunnels.updateFreq(to, frequency);
        }

        static void want(GameTestHelper h, BlockPos at, net.minecraft.world.item.Item item, int count) {
            ((appeng.blockentity.misc.InterfaceBlockEntity) h.getBlockEntity(at)).getInterfaceLogic().getConfig().setStack(0, new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(item), count));
        }

        static long has(GameTestHelper h, BlockPos at) {
            return ((appeng.blockentity.misc.InterfaceBlockEntity) h.getBlockEntity(at)).getInterfaceLogic().getStorage().getAmount(0);
        }

        static boolean accelerates(GameTestHelper h, BlockPos at) {
            return ((appeng.blockentity.misc.GrowthAcceleratorBlockEntity) h.getBlockEntity(at)).isPowered();
        }

        static appeng.api.inventories.InternalInventory slot(GameTestHelper h, BlockPos at) {
            return ((appeng.blockentity.misc.ChargerBlockEntity) h.getBlockEntity(at)).getInternalInventory();
        }

        static void charge(GameTestHelper h, BlockPos at) {
            ((appeng.api.networking.energy.IAEPowerStorage) h.getBlockEntity(at)).injectAEPower(100000, appeng.api.config.Actionable.MODULATE);
        }

        static double power(GameTestHelper h, BlockPos at) {
            return ((appeng.api.networking.energy.IAEPowerStorage) h.getBlockEntity(at)).getAECurrentPower();
        }

        static boolean same(ItemStack a, ItemStack b) {
            return !a.isEmpty() && java.util.Objects.equals(appeng.api.stacks.AEItemKey.of(a), appeng.api.stacks.AEItemKey.of(b));
        }
    }
}
