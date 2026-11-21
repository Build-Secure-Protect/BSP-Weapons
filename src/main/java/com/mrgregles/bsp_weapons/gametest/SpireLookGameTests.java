package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.Enhancing;
import com.mrgregles.bsp_weapons.enhancer.SpireLook;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.parts.FittedChip;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * What the Spire's operations look like, as far as a server can check it (R16 to R19): what clients are told about the
 * weapon in the socket and the items in flight, and the maths the renderer reads. The drawing itself is client code and
 * runs in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SpireLookGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int[] OPERATIONS = {Enhancing.FIT, Enhancing.REMOVE, Enhancing.SWAP, Enhancing.OP_UPGRADE, Enhancing.OP_REPAIR};

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack pistol(int tier, List<FittedChip> chips) {
        return ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), tier, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, chips));
    }

    private static ItemStack told(CompoundTag tag, String key) {
        return ItemStack.of(tag.getCompound(key));
    }

    @GameTest(template = EMPTY, batch = "spire_look", timeoutTicks = 300)
    public void clients_hear_the_weapon_in_the_socket_and_the_items_in_flight_only_while_the_machine_works(GameTestHelper h) {
        BlockPos lower = new BlockPos(5, 2, 5);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(lower), Direction.SOUTH);
        WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(lower);
        be.energy().set(be.energy().getMaxEnergyStored());
        CompoundTag empty = be.getUpdateTag();
        h.assertTrue(!empty.contains("Weapon") && !empty.contains("In") && !empty.contains("Out") && !empty.contains("Items"), "an empty machine tells of no item");
        // a refused operation starts nothing
        h.assertTrue(!be.run(Enhancing.FIT, 0).ok() && !be.working() && be.progress(0) < 0, "FIT with no weapon is refused and nothing runs");
        be.items().setStackInSlot(Enhancing.WEAPON, pistol(3, List.of()));
        ItemStack chips = ModItems.AUGMENT_CHIP.get().of(id("piercing"), Rarity.RARE);
        chips.setCount(2);
        be.items().setStackInSlot(Enhancing.CHIP_IN, chips);
        be.items().setStackInSlot(Enhancing.CORE, ModItems.WEAPON_CORE.get().of(4));
        CompoundTag idle = be.getUpdateTag();
        h.assertTrue(told(idle, "Weapon").getItem() instanceof WeaponItem, "the weapon in the socket is told");
        h.assertTrue(!idle.contains("In") && !idle.contains("Out") && !idle.contains("Items"), "idle: no flight, and never the other slots");
        // FIT: one chip flies in, nothing out
        h.assertTrue(be.run(Enhancing.FIT, 0).ok() && be.working(), "FIT runs");
        CompoundTag fit = be.getUpdateTag();
        h.assertTrue(told(fit, "In").getItem() instanceof AugmentChipItem && told(fit, "In").getCount() == 1 && !fit.contains("Out"), "FIT tells one chip in and nothing out");
        h.assertTrue(WeaponItem.specOf(told(fit, "Weapon")).augments().size() == 1, "and the weapon as it now is, with its chip");
        h.assertTrue(!fit.contains("Items"), "still not the slots");
        float p = be.progress(0);
        h.assertTrue(p >= 0 && p < 0.1f, "the look has just begun: " + p);
        // a block entity that hears the tag shows the same
        WeaponEnhancerBlockEntity heard = new WeaponEnhancerBlockEntity(be.getBlockPos(), be.getBlockState());
        heard.load(fit);
        h.assertTrue(heard.flownIn().getItem() instanceof AugmentChipItem && heard.flownOut().isEmpty() && heard.lastOperation() == Enhancing.FIT, "the hearer has the chip in flight");
        // a save keeps the flight, so a stop mid-operation still shows it afterwards
        WeaponEnhancerBlockEntity saved = new WeaponEnhancerBlockEntity(be.getBlockPos(), be.getBlockState());
        saved.load(be.saveWithoutMetadata());
        h.assertTrue(saved.flownIn().getItem() instanceof AugmentChipItem && saved.lastOperation() == Enhancing.FIT && saved.workingUntil() == be.workingUntil(), "the flight survives a save");
        // SWAP: the single chip in CHIP IN goes in, the chip that was fitted comes out
        be.items().setStackInSlot(Enhancing.CHIP_IN, ModItems.AUGMENT_CHIP.get().of(id("coolant"), Rarity.NORMAL));
        h.assertTrue(be.run(Enhancing.SWAP, 0).ok(), "SWAP runs");
        CompoundTag swap = be.getUpdateTag();
        h.assertTrue(AugmentChipItem.chipOf(told(swap, "In")).augment().equals(id("coolant")) && AugmentChipItem.chipOf(told(swap, "Out")).augment().equals(id("piercing")), "SWAP tells the coolant chip in and the piercing chip out");
        // REPAIR: one ingot in, nothing out
        be.items().getStackInSlot(Enhancing.WEAPON).setDamageValue(5);
        be.items().setStackInSlot(Enhancing.REPAIR, new ItemStack(Items.IRON_INGOT, 3));
        h.assertTrue(be.run(Enhancing.OP_REPAIR, 0).ok(), "REPAIR runs");
        CompoundTag repair = be.getUpdateTag();
        h.assertTrue(told(repair, "In").is(Items.IRON_INGOT) && told(repair, "In").getCount() == 1 && !repair.contains("Out"), "REPAIR tells one ingot in and nothing out");
        // UPGRADE: the new Core in, the old one out
        h.assertTrue(be.run(Enhancing.OP_UPGRADE, 0).ok(), "UPGRADE runs");
        CompoundTag up = be.getUpdateTag();
        h.assertTrue(CoreItem.tierOf(told(up, "In")) == 4 && CoreItem.tierOf(told(up, "Out")) == 3, "UPGRADE tells Core IV in and Core III out");
        // REMOVE: the chip out, nothing in (CHIP IN must be empty to take it)
        be.items().setStackInSlot(Enhancing.CHIP_IN, ItemStack.EMPTY);
        h.assertTrue(be.run(Enhancing.REMOVE, 0).ok(), "REMOVE runs");
        CompoundTag remove = be.getUpdateTag();
        h.assertTrue(!remove.contains("In") && AugmentChipItem.chipOf(told(remove, "Out")).augment().equals(id("coolant")), "REMOVE tells the fitted chip out and nothing in");
        h.runAfterDelay(WeaponEnhancerBlockEntity.WORKING_TICKS + 2, () -> {
            CompoundTag after = be.getUpdateTag();
            h.assertTrue(!be.working() && be.progress(0) < 0, "three seconds on the machine is idle");
            h.assertTrue(!after.contains("In") && !after.contains("Out") && after.contains("Weapon"), "and tells only the weapon");
            be.items().setStackInSlot(Enhancing.WEAPON, ItemStack.EMPTY);
            h.assertTrue(!be.getUpdateTag().contains("Weapon"), "the weapon taken out, nothing is told");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "spire_look")
    public void the_ring_runs_the_weapons_length_and_parks_and_the_drum_ends_where_it_began(GameTestHelper h) {
        h.assertTrue(SpireLook.ringY(-1) == SpireLook.PARKED_Y && SpireLook.ringY(0) == SpireLook.PARKED_Y && SpireLook.ringY(1) == SpireLook.PARKED_Y, "the ring is parked when idle and at both ends");
        h.assertTrue(SpireLook.drumTurn(-1) == 0 && SpireLook.drumTurn(0) == 0 && SpireLook.drumTurn(1) == 0, "the drum is square when idle and at both ends");
        float lowest = SpireLook.PARKED_Y, turned = 0;
        for (int i = 1; i < 400; i++) {
            float p = i / 400f, y = SpireLook.ringY(p), turn = SpireLook.drumTurn(p);
            h.assertTrue(y >= SpireLook.LOW_Y - 1e-3 && y <= SpireLook.PARKED_Y + 1e-3, "the ring stays between the socket and the arm at " + p + ": " + y);
            h.assertTrue(turn >= turned && turn <= 360, "the drum only turns on, at " + p);
            lowest = Math.min(lowest, y);
            turned = turn;
        }
        h.assertTrue(lowest < SpireLook.LOW_Y + 0.1f, "the ring reaches the weapon's foot: " + lowest);
        h.assertTrue(turned > 359, "the drum makes its whole turn: " + turned);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "spire_look")
    public void each_operation_flies_its_item_between_its_own_port_and_the_weapon(GameTestHelper h) {
        h.assertTrue(SpireLook.port(Enhancing.FIT) == SpireLook.DRUM && SpireLook.port(Enhancing.REMOVE) == SpireLook.DRUM && SpireLook.port(Enhancing.SWAP) == SpireLook.DRUM, "chips at the drum");
        h.assertTrue(SpireLook.port(Enhancing.OP_UPGRADE) == SpireLook.HATCH && SpireLook.port(Enhancing.OP_REPAIR) == SpireLook.HOPPER, "Cores at the hatch, repair material at the hopper");
        h.assertTrue(SpireLook.HATCH.x < 1 && SpireLook.HOPPER.x > 15 && SpireLook.DRUM.y > 27, "the hatch is on the left, the hopper on the right, the drum on top");
        for (int op : OPERATIONS) {
            boolean in = false, out = false, overlap = false, outFirst = true;
            for (int i = 0; i <= 400; i++) {
                float p = i / 400f, a = SpireLook.flightIn(op, p), b = SpireLook.flightOut(op, p);
                h.assertTrue(a < 1 && b < 1 && (a < 0 ? a == -1 : a > 0) && (b < 0 ? b == -1 : b > 0), "a flight is strictly between 0 and 1, or -1");
                if (a >= 0 && b >= 0) overlap = true;
                if (a >= 0 && !out) outFirst = false;
                in |= a >= 0;
                out |= b >= 0;
            }
            h.assertTrue(SpireLook.flightIn(op, 0) < 0 && SpireLook.flightIn(op, 1) < 0 && SpireLook.flightOut(op, 0) < 0 && SpireLook.flightOut(op, 1) < 0, "nothing is in the air at either end");
            boolean wantIn = op != Enhancing.REMOVE, wantOut = op == Enhancing.REMOVE || op == Enhancing.SWAP || op == Enhancing.OP_UPGRADE;
            h.assertTrue(in == wantIn && out == wantOut, "operation " + op + " flies in " + in + ", out " + out);
            h.assertTrue((SpireLook.landsAt(op) > 0) == wantIn, "operation " + op + " lands when it brings something");
            if (op == Enhancing.SWAP) h.assertTrue(!overlap && outFirst, "SWAP: the old chip leaves before the new one comes");
            if (op == Enhancing.OP_UPGRADE) h.assertTrue(overlap, "UPGRADE: the Cores pass each other");
            Vec3 start = SpireLook.path(SpireLook.port(op), SpireLook.HEART, 0, op), end = SpireLook.path(SpireLook.port(op), SpireLook.HEART, 1, op);
            h.assertTrue(start.distanceTo(SpireLook.port(op)) < 1e-6 && end.distanceTo(SpireLook.HEART) < 1e-6, "the path runs from the port to the weapon's middle");
        }
        h.assertTrue(SpireLook.size(0) == 1 && SpireLook.size(0.8f) == 1 && SpireLook.size(1) < 1e-4f, "the item is whole on the way and gone inside the weapon");
        h.succeed();
    }
}
