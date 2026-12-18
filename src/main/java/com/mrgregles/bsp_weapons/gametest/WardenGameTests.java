package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlock;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity;
import com.mrgregles.bsp_weapons.warden.FaradayWardenMenu;
import com.mrgregles.bsp_weapons.warden.Warding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * The Faraday Warden (D409 to D412, D419 to D433): its charges and reserve, its rings, what pipes may do, its reach,
 * which of two answers, what a pulse costs it, and that a covered machine is back sooner and still loses its energy.
 * Each test has its own corner of the batch's ground: bursts are small and kept well apart.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class WardenGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static Item ingot(GameTestHelper h) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "charged_magnatite_ingot"));
        if (item == null || item == Items.AIR) h.fail("bsp_core:charged_magnatite_ingot is not registered in the test run");
        return item;
    }

    private static ItemStack ring(int tier) {
        return new ItemStack(ModItems.DAMPING_RINGS.get(tier - 1).get());
    }

    private static FaradayWardenBlockEntity warden(GameTestHelper h, BlockPos at, int charges, int rings) {
        h.setBlock(at, ModBlocks.FARADAY_WARDEN.get());
        FaradayWardenBlockEntity be = (FaradayWardenBlockEntity) h.getBlockEntity(at);
        for (int r = 1; r <= rings; r++) be.items().setStackInSlot(Warding.RING_1 + r - 1, ring(r));
        be.setCharges(charges);
        return be;
    }

    private static WeaponEnhancerBlockEntity machine(GameTestHelper h, BlockPos at) {
        h.setBlock(at, ModBlocks.WEAPON_ENHANCER.get());
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(at);
        be.energy().set(5000);
        return be;
    }

    private static int left(GameTestHelper h, BlockPos at) {
        return EmpStops.left(h.getLevel(), h.absolutePos(at));
    }

    @GameTest(template = EMPTY, batch = "warden")
    public void its_rings_count_in_an_unbroken_run_and_each_slot_takes_only_its_own_thing(GameTestHelper h) {
        h.assertTrue(Warding.seconds(0) == 10 && Warding.seconds(1) == 7 && Warding.seconds(2) == 5 && Warding.seconds(3) == 3 && Warding.seconds(9) == 3 && Warding.seconds(-1) == 10, "ten seconds bare, then seven, five and three");
        ItemStack charge = new ItemStack(ingot(h));
        h.assertTrue(Warding.fits(Warding.INGOTS, charge) && !Warding.fits(Warding.INGOTS, new ItemStack(Items.IRON_INGOT)) && !Warding.fits(Warding.INGOTS, ring(1)), "the first slot takes Charged Magnatite and nothing else");
        for (int slot = 1; slot <= 3; slot++) for (int tier = 1; tier <= 3; tier++)
            h.assertTrue(Warding.fits(slot, ring(tier)) == (slot == tier), "ring " + tier + " in slot " + slot);
        h.assertTrue(!Warding.fits(Warding.RING_1, charge) && !Warding.fits(7, ring(1)) && !Warding.fits(-1, ring(1)), "no ingot in a ring's slot, and no slot beyond the four");
        BlockPos at = new BlockPos(2, 2, 2);
        FaradayWardenBlockEntity w = warden(h, at, 0, 0);
        h.assertTrue(w.rings() == 0 && !w.covering() && w.stopTicks() == 200, "bare, it covers nothing");
        w.items().setStackInSlot(Warding.RING_1, ring(1));
        w.items().setStackInSlot(Warding.RING_1 + 2, ring(3));
        h.assertTrue(w.rings() == 1 && h.getBlockState(at).getValue(FaradayWardenBlock.RINGS) == 1, "I and III without II count as I alone (D431)");
        w.items().setStackInSlot(Warding.RING_1 + 1, ring(2));
        h.assertTrue(w.rings() == 3 && h.getBlockState(at).getValue(FaradayWardenBlock.RINGS) == 3, "with II in, all three count, and the block's state says so");
        h.assertTrue(!w.covering(), "three rings and no charge still cover nothing (D419)");
        w.setCharges(1);
        h.assertTrue(w.covering() && w.stopTicks() == 60, "with a charge it covers, and a hit costs three seconds");
        w.items().setStackInSlot(Warding.RING_1, ItemStack.EMPTY);
        h.assertTrue(w.rings() == 0 && !w.covering() && h.getBlockState(at).getValue(FaradayWardenBlock.RINGS) == 0, "the first ring out, none counts");
        h.assertTrue(w.items().insertItem(Warding.RING_1, ring(2), true).getCount() == 1 && w.items().insertItem(Warding.RING_1, new ItemStack(ModItems.DAMPING_RINGS.get(0).get(), 3), false).getCount() == 2, "a slot refuses another ring and holds one of its own");
        // mined with a pickaxe it drops itself; by hand, nothing
        BlockState standing = h.getBlockState(at);
        List<ItemStack> mined = net.minecraft.world.level.block.Block.getDrops(standing, h.getLevel(), h.absolutePos(at), w, null, new ItemStack(Items.WOODEN_PICKAXE));
        h.assertTrue(mined.size() == 1 && mined.get(0).is(ModItems.FARADAY_WARDEN.get()) && mined.get(0).getCount() == 1, "a pickaxe gets the Warden itself: " + mined);
        h.assertTrue(standing.requiresCorrectToolForDrops() && !new ItemStack(Items.WOODEN_SHOVEL).isCorrectToolForDrops(standing) && new ItemStack(Items.WOODEN_PICKAXE).isCorrectToolForDrops(standing), "and only a pickaxe does");
        h.getLevel().removeBlockEntity(h.absolutePos(at));
        h.setBlock(at, Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "warden")
    public void ingots_become_charges_up_to_eight_with_a_stack_in_reserve_and_pipes_only_put_ingots_in(GameTestHelper h) {
        Item ingot = ingot(h);
        BlockPos at = new BlockPos(6, 2, 2);
        FaradayWardenBlockEntity w = warden(h, at, 0, 1);
        BlockState dark = h.getBlockState(at);
        h.assertTrue(w.charges() == 0 && dark.getValue(FaradayWardenBlock.CHARGES) == 0 && dark.getLightEmission(h.getLevel(), h.absolutePos(at)) == 0, "empty, its state says no charge and it gives no light");
        IItemHandler pipe = w.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElse(null);
        h.assertTrue(pipe != null && pipe == w.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.DOWN).orElse(null) && pipe.getSlots() == 1, "a pipe on any side sees one slot");
        h.assertTrue(pipe.insertItem(0, new ItemStack(ingot, 3), false).isEmpty() && w.charges() == 3 && w.items().getStackInSlot(Warding.INGOTS).isEmpty(), "three ingots piped in become three charges at once");
        BlockState lit = h.getBlockState(at);
        h.assertTrue(lit.getValue(FaradayWardenBlock.CHARGES) == 3 && lit.getLightEmission(h.getLevel(), h.absolutePos(at)) == FaradayWardenBlock.GLOW, "its state follows and it gives light");
        h.assertTrue(pipe.insertItem(0, new ItemStack(ingot, 20), false).isEmpty() && w.charges() == 8 && w.items().getStackInSlot(Warding.INGOTS).getCount() == 15, "twenty more: eight charges and fifteen in reserve (D430)");
        h.assertTrue(pipe.insertItem(0, new ItemStack(ingot, 64), false).getCount() == 15 && w.items().getStackInSlot(Warding.INGOTS).getCount() == 64, "the reserve holds a stack and no more");
        h.assertTrue(pipe.insertItem(0, ring(2), false).getCount() == 1 && pipe.insertItem(0, new ItemStack(Items.IRON_INGOT), false).getCount() == 1 && w.items().getStackInSlot(Warding.RING_1 + 1).isEmpty(), "a pipe puts in no ring and no other ingot (D433)");
        h.assertTrue(pipe.extractItem(0, 64, false).isEmpty() && pipe.getStackInSlot(0).getCount() == 64 && !pipe.isItemValid(0, ring(1)) && pipe.isItemValid(0, new ItemStack(ingot)), "and takes nothing out");
        w.spend();
        h.assertTrue(w.charges() == 8 && w.items().getStackInSlot(Warding.INGOTS).getCount() == 63, "a charge spent is made good from the reserve");
        // the container: the charges as a number, the slots' rules, shift-click to the right slot
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        FaradayWardenMenu menu = new FaradayWardenMenu(1, p.getInventory(), w);
        h.assertTrue(menu.charges() == 8 && menu.rings() == 1 && menu.slots.size() == Warding.SLOTS + 36, "the screen's container reads the charges and the rings");
        BlockState before = h.getBlockState(at);
        h.assertTrue(menu.getSlot(Warding.RING_1).getMaxStackSize(ring(1)) == 1 && menu.getSlot(Warding.INGOTS).getMaxStackSize(new ItemStack(ingot)) == 64 && h.getBlockState(at) == before && w.rings() == 1, "asking a slot how much it takes changes nothing in the block");
        h.assertTrue(menu.stillValid(p) || p.distanceToSqr(Vec3.atCenterOf(h.absolutePos(at))) > 64, "the container is open on a standing Warden");
        h.assertTrue(menu.getSlot(Warding.RING_1 + 1).mayPlace(ring(2)) && !menu.getSlot(Warding.RING_1 + 1).mayPlace(ring(3)) && !menu.getSlot(Warding.INGOTS).mayPlace(ring(1)) && menu.getSlot(Warding.RING_1).getMaxStackSize() == 1, "its slots keep the same rules");
        p.getInventory().setItem(9, ring(2));
        menu.quickMoveStack(p, Warding.SLOTS);
        h.assertTrue(w.rings() == 2 && p.getInventory().getItem(9).isEmpty(), "a shift-clicked ring goes to its own slot");
        h.assertTrue(h.getBlockState(at).getMenuProvider(h.getLevel(), h.absolutePos(at)) == w && Blocks.STONE.defaultBlockState().getMenuProvider(h.getLevel(), h.absolutePos(at)) == null, "the block names its container, so a mod that gates containers gates it (D432)");
        // a shift-click that only grows the reserve's stack is heard by the block too
        w.setCharges(3);
        h.assertTrue(w.charges() == 8 && w.items().getStackInSlot(Warding.INGOTS).getCount() == 58, "the reserve fills the charges back up");
        p.getInventory().setItem(10, new ItemStack(ingot, 4));
        menu.quickMoveStack(p, Warding.SLOTS + 1);
        h.assertTrue(w.items().getStackInSlot(Warding.INGOTS).getCount() == 62 && p.getInventory().getItem(10).isEmpty(), "four more ingots shift-clicked onto the reserve");
        w.setCharges(8);
        // saved and read again
        FaradayWardenBlockEntity copy = new FaradayWardenBlockEntity(w.getBlockPos(), w.getBlockState());
        copy.load(w.saveWithoutMetadata());
        h.assertTrue(copy.charges() == 8 && copy.rings() == 2 && copy.items().getStackInSlot(Warding.INGOTS).getCount() == 62, "what it holds is saved");
        // broken, it drops its reserve and its rings; the charges are lost
        h.getLevel().destroyBlock(h.absolutePos(at), false);
        List<ItemEntity> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(at)).inflate(2));
        int ingots = dropped.stream().filter(e -> e.getItem().is(ingot)).mapToInt(e -> e.getItem().getCount()).sum();
        long rings = dropped.stream().filter(e -> Warding.ringTier(e.getItem()) > 0).count();
        h.assertTrue(ingots == 62 && rings == 2, "broken, the reserve and the rings fall out: " + ingots + " ingots, " + rings + " rings");
        dropped.forEach(ItemEntity::discard);
        h.assertTrue(!menu.stillValid(p), "a container open on a Warden that is gone is no longer valid");
        w.items().setStackInSlot(Warding.INGOTS, new ItemStack(ingot, 5));
        w.setCharges(0);
        h.assertTrue(w.charges() == 0 && w.items().getStackInSlot(Warding.INGOTS).getCount() == 5, "and a Warden that is gone turns no ingot into a charge");
        h.assertTrue(ModBlocks.FARADAY_WARDEN.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE) && ModBlocks.FARADAY_WARDEN.get().defaultBlockState().is(EmpMachines.PROOF), "a pickaxe mines it, and no EMP touches it");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "warden")
    public void a_covered_machine_is_back_sooner_still_loses_its_energy_and_a_pulse_costs_one_charge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos wardenAt = new BlockPos(4, 2, 8), a = new BlockPos(3, 2, 8), b = new BlockPos(5, 2, 8);
        FaradayWardenBlockEntity w = warden(h, wardenAt, 2, 1);
        WeaponEnhancerBlockEntity first = machine(h, a), second = machine(h, b);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 3.5, 8.5)); // just over the Warden, both machines in reach
        h.assertTrue(!EmpMachines.isMachine(w), "the Warden is no machine to an EMP (D412)");
        List<BlockPos> stopped = EmpMachines.burst(level, at, 2, null);
        h.assertTrue(stopped.size() == 2 && left(h, a) == 140 && left(h, b) == 140 && left(h, wardenAt) == 0, "with ring I both come back after seven seconds, and the Warden is not stopped: " + stopped);
        h.assertTrue(first.energy().getEnergyStored() == 0 && second.energy().getEnergyStored() == 0, "covered machines still lose their energy (D410)");
        h.assertTrue(w.charges() == 1 && h.getBlockState(wardenAt).getValue(FaradayWardenBlock.CHARGES) == 1, "one pulse costs one charge, however many machines it covered (D411)");
        // rings II and III: five seconds, then three
        EmpStops.clear();
        w.items().setStackInSlot(Warding.RING_1 + 1, ring(2));
        w.setCharges(8);
        EmpMachines.burst(level, at, 2, null);
        h.assertTrue(left(h, a) == 100 && left(h, b) == 100 && w.charges() == 7, "with II, five seconds");
        EmpStops.clear();
        w.items().setStackInSlot(Warding.RING_1 + 2, ring(3));
        EmpMachines.burst(level, at, 2, null);
        h.assertTrue(left(h, a) == 60 && left(h, b) == 60 && w.charges() == 6, "with III, three seconds");
        // a pulse that reaches no machine costs it nothing
        EmpStops.clear();
        h.assertTrue(EmpMachines.burst(level, h.absoluteVec(new Vec3(4.5, 8.5, 8.5)), 2, null).isEmpty() && w.charges() == 6, "a pulse that stops no machine spends no charge");
        // out of charge, it covers nothing: ten seconds again
        w.setCharges(0);
        EmpMachines.burst(level, at, 2, null);
        h.assertTrue(left(h, a) == 200 && left(h, b) == 200 && w.charges() == 0, "with no charge the machines are stopped for ten seconds");
        // with a charge and no ring that counts, nothing either, and the charge is kept
        EmpStops.clear();
        w.items().setStackInSlot(Warding.RING_1, ItemStack.EMPTY);
        w.setCharges(3);
        EmpMachines.burst(level, at, 2, null);
        h.assertTrue(left(h, a) == 200 && w.charges() == 3, "with no first ring it covers nothing and spends nothing");
        EmpStops.clear();
        for (BlockPos pos : new BlockPos[] {wardenAt, a, b}) h.setBlock(pos, Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "warden")
    public void it_covers_four_blocks_each_way_and_of_two_the_better_upgraded_answers_and_pays(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = new BlockPos(8, 6, 14);
        h.assertTrue(Warding.covers(origin, origin.offset(4, 4, 4)) && Warding.covers(origin, origin.offset(-4, 0, 4)) && !Warding.covers(origin, origin.offset(5, 0, 0)) && !Warding.covers(origin, origin.offset(0, -5, 0)) && !Warding.covers(origin, origin.offset(4, 4, 5)),
                "its reach is a box: four blocks off in each direction, corners too, and not five (D422)");
        // a machine at the box's corner is covered; one five blocks off along a line is not
        BlockPos wardenAt = new BlockPos(2, 2, 12), corner = new BlockPos(6, 6, 16), beyond = new BlockPos(7, 2, 12);
        FaradayWardenBlockEntity w = warden(h, wardenAt, 4, 3);
        machine(h, corner);
        machine(h, beyond);
        EmpMachines.burst(level, h.absoluteVec(new Vec3(6.5, 7.5, 16.5)), 1, null);
        h.assertTrue(left(h, corner) == 60 && w.charges() == 3, "the machine at the corner of its box is covered though the Warden is outside the burst");
        EmpMachines.burst(level, h.absoluteVec(new Vec3(7.5, 3.5, 12.5)), 1, null);
        h.assertTrue(left(h, beyond) == 200 && w.charges() == 3, "the one five blocks off is not, and costs it nothing");
        for (BlockPos pos : new BlockPos[] {wardenAt, corner, beyond}) h.setBlock(pos, Blocks.AIR);
        EmpStops.clear();
        // two Wardens over one machine (D423): the better upgraded with a charge answers, and only it pays
        BlockPos one = new BlockPos(12, 2, 12), three = new BlockPos(14, 2, 14), shared = new BlockPos(13, 2, 13), lone = new BlockPos(10, 2, 9);
        FaradayWardenBlockEntity weak = warden(h, one, 5, 1), strong = warden(h, three, 5, 3);
        machine(h, shared);
        h.assertTrue(Warding.answering(List.of(weak, strong), h.absolutePos(shared)) == strong && Warding.answering(List.of(strong, weak), h.absolutePos(shared)) == strong, "the Warden with three rings answers, whichever is asked first");
        Vec3 over = h.absoluteVec(new Vec3(13.5, 3.5, 13.5));
        EmpMachines.burst(level, over, 1, null);
        h.assertTrue(left(h, shared) == 60 && strong.charges() == 4 && weak.charges() == 5, "three seconds, and only the better one spends a charge");
        // of two with as many rings, the nearer answers
        FaradayWardenBlockEntity alike = warden(h, new BlockPos(16, 2, 16), 5, 3);
        h.assertTrue(Warding.covers(h.absolutePos(new BlockPos(16, 2, 16)), h.absolutePos(shared)) && Warding.answering(List.of(alike, strong), h.absolutePos(shared)) == strong && Warding.answering(List.of(strong, alike), h.absolutePos(shared)) == strong, "of two with three rings each, the nearer one answers");
        h.getLevel().removeBlockEntity(h.absolutePos(new BlockPos(16, 2, 16)));
        h.setBlock(new BlockPos(16, 2, 16), Blocks.AIR);
        // the better one out of charge: the other answers
        EmpStops.clear();
        strong.setCharges(0);
        EmpMachines.burst(level, over, 1, null);
        h.assertTrue(left(h, shared) == 140 && weak.charges() == 4 && strong.charges() == 0, "with the better one empty, the other answers at its own seven seconds");
        // a machine only the weaker covers, in the same burst as one both cover: each Warden answers for its own and each pays once
        EmpStops.clear();
        strong.setCharges(5);
        machine(h, lone); // two off the weak one in x and three in z; five from the strong one in z
        h.assertTrue(Warding.covers(h.absolutePos(one), h.absolutePos(lone)) && !Warding.covers(h.absolutePos(three), h.absolutePos(lone)), "the lone machine is in the weaker one's box only");
        EmpMachines.burst(level, h.absoluteVec(new Vec3(12, 3.5, 11.5)), 3.5, null);
        h.assertTrue(left(h, shared) == 60 && left(h, lone) == 140 && strong.charges() == 4 && weak.charges() == 3, "one burst over both machines: three seconds and seven, a charge from each");
        EmpStops.clear();
        for (BlockPos pos : new BlockPos[] {one, three, shared, lone}) h.setBlock(pos, Blocks.AIR);
        h.succeed();
    }

    /** What a Warden holds read into a block already standing (a clone, a structure, a command): its state follows. */
    @GameTest(template = EMPTY, batch = "warden", timeoutTicks = 100)
    public void a_warden_whose_contents_are_read_in_after_it_is_placed_shows_them(GameTestHelper h) {
        BlockPos from = new BlockPos(2, 2, 2), to = new BlockPos(5, 2, 2);
        FaradayWardenBlockEntity source = warden(h, from, 6, 2);
        net.minecraft.nbt.CompoundTag saved = source.saveWithoutMetadata();
        h.setBlock(to, ModBlocks.FARADAY_WARDEN.get());
        FaradayWardenBlockEntity copy = (FaradayWardenBlockEntity) h.getBlockEntity(to);
        h.assertTrue(h.getBlockState(to).getValue(FaradayWardenBlock.CHARGES) == 0 && copy.charges() == 0, "placed, it is empty");
        copy.load(saved);
        h.assertTrue(copy.charges() == 6 && copy.rings() == 2 && copy.covering(), "read in, it holds six charges and two rings");
        // a slot holding what is no charge (a tag that changed, an edited save) is never turned into one
        FaradayWardenBlockEntity odd = warden(h, new BlockPos(8, 2, 2), 0, 0);
        net.minecraft.nbt.CompoundTag forged = odd.saveWithoutMetadata();
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        net.minecraft.nbt.CompoundTag iron = new ItemStack(Items.IRON_INGOT, 8).save(new net.minecraft.nbt.CompoundTag());
        iron.putInt("Slot", Warding.INGOTS);
        list.add(iron);
        forged.getCompound("Items").put("Items", list);
        odd.load(forged);
        h.succeedWhen(() -> {
            BlockState state = h.getBlockState(to);
            h.assertTrue(state.getValue(FaradayWardenBlock.CHARGES) == 6 && state.getValue(FaradayWardenBlock.RINGS) == 2, "its lamps and seats follow what it holds: " + state);
            h.assertTrue(odd.charges() == 0 && odd.items().getStackInSlot(Warding.INGOTS).getCount() == 8, "iron in the reserve is left as it is and gives no charge");
            for (BlockPos pos : new BlockPos[] {from, to, new BlockPos(8, 2, 2)}) h.getLevel().removeBlockEntity(h.absolutePos(pos));
            for (BlockPos pos : new BlockPos[] {from, to, new BlockPos(8, 2, 2)}) h.setBlock(pos, Blocks.AIR);
        });
    }

    /** D510: a Range Target is no machine to an EMP: a burst over it and a machine stops the machine alone, and a Warden covering only a target spends nothing. */
    @GameTest(template = EMPTY, batch = "warden")
    public void a_range_target_is_no_machine_to_an_emp(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos targetAt = new BlockPos(3, 2, 4), wardenAt = new BlockPos(4, 2, 4), machineAt = new BlockPos(5, 2, 4);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 3.5, 4.5));
        h.setBlock(targetAt, ModBlocks.RANGE_TARGET.get());
        machine(h, machineAt);
        h.assertTrue(!EmpMachines.isMachine(h.getBlockEntity(targetAt)), "the Range Target is no machine to an EMP");
        List<BlockPos> stopped = EmpMachines.burst(level, at, 2, null);
        h.assertTrue(stopped.equals(List.of(h.absolutePos(machineAt))) && left(h, targetAt) == 0 && left(h, machineAt) == 200, "a burst over both stops the machine alone: " + stopped);
        EmpStops.clear();
        h.setBlock(machineAt, Blocks.AIR);
        FaradayWardenBlockEntity w = warden(h, wardenAt, 2, 1);
        h.assertTrue(EmpMachines.burst(level, at, 2, null).isEmpty() && w.charges() == 2, "a Warden covering only a target spends nothing: " + w.charges());
        EmpStops.clear();
        for (BlockPos pos : new BlockPos[] {targetAt, wardenAt}) h.setBlock(pos, Blocks.AIR);
        h.succeed();
    }
}
