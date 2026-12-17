package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.Mekanism;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.EmpBurst;
import com.mrgregles.bsp_weapons.weapon.EmpDrain;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.Grounding;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * The energy an EMP destroys in what is held and worn (D380), and a Disrupted player's jetpack and suit held off for
 * ten seconds (D379). Mekanism's gear is tried only in a run that loads Mekanism ({@code -PwithMek}); Create Jetpack
 * and the Modular Powersuit are in no test run, so their two tags are tried only as far as their rules go.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class DrainGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack pistol(String cell) {
        WeaponSpec spec = new WeaponSpec(id("laser_pistol"), 2, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id(cell), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        ItemStack gun = ModItems.weapon(id("laser_pistol")).of(spec);
        if (WeaponEnergy.holdsEnergy(gun)) WeaponEnergy.setStored(gun, WeaponEnergy.capacity(gun));
        return gun;
    }

    private static Zombie husk(GameTestHelper h, BlockPos at) {
        Zombie z = h.spawn(EntityType.HUSK, at);
        z.setNoAi(true);
        return z;
    }

    @GameTest(template = EMPTY, batch = "emp_drain")
    public void an_emp_destroys_a_share_of_the_energy_in_what_is_held_and_worn_and_nothing_else(GameTestHelper h) {
        ItemStack gun = pistol("energy_cell"), mag = pistol("magazine");
        int full = WeaponEnergy.stored(gun);
        h.assertTrue(full > 0 && EmpDrain.drain(gun, 0.25) == full - (int) Math.floor(full * 0.75) && WeaponEnergy.stored(gun) == (int) Math.floor(full * 0.75), "a quarter of an energy weapon's store goes: " + WeaponEnergy.stored(gun) + " of " + full);
        h.assertTrue(EmpDrain.drain(mag, 0.25) == 0 && Firing.shots(mag) == Firing.shots(pistol("magazine")), "a weapon that loads rounds has no energy to lose");
        h.assertTrue(EmpDrain.drain(new ItemStack(Items.IRON_CHESTPLATE), 0.5) == 0 && EmpDrain.drain(ItemStack.EMPTY, 0.5) == 0, "nor has plain armour, nor an empty hand");
        h.assertTrue(EmpDrain.drain(gun, 0) == 0 && EmpDrain.drain(gun, -1) == 0 && EmpDrain.drain(gun, Double.NaN) == 0, "no share, nothing lost");
        int before = WeaponEnergy.stored(gun);
        h.assertTrue(EmpDrain.drain(gun, 7) == before && WeaponEnergy.stored(gun) == 0, "a share above the whole is the whole");

        // held and worn only: both hands lose, the same weapon in the pack does not
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        ItemStack main = pistol("energy_cell"), off = pistol("energy_cell"), packed = pistol("energy_cell");
        p.setItemSlot(EquipmentSlot.MAINHAND, main);
        p.setItemSlot(EquipmentSlot.OFFHAND, off);
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        p.getInventory().setItem(9, packed);
        h.assertTrue(EmpDrain.drain(p, 0.5) == 2, "two things held lost energy");
        h.assertTrue(WeaponEnergy.stored(main) == full / 2 && WeaponEnergy.stored(off) == full / 2 && WeaponEnergy.stored(packed) == full, "half from each hand, none from the pack");

        // a Forge store gives what it lets out, asked again while it gives a little a call, and not for ever
        EnergyStorage slow = new EnergyStorage(1000, 1000, 100, 800);
        h.assertTrue(EmpDrain.drain(slow, 0.25) == 200 && slow.getEnergyStored() == 600, "a quarter of 800, taken a hundred a call: " + slow.getEnergyStored());
        EnergyStorage shut = new EnergyStorage(1000, 1000, 0, 800);
        h.assertTrue(EmpDrain.drain(shut, 1) == 0 && shut.getEnergyStored() == 800, "a store that lets nothing out loses nothing");
        EnergyStorage drip = new EnergyStorage(100_000, 1000, 10, 100_000);
        h.assertTrue(EmpDrain.drain(drip, 1) == 10 * EmpDrain.MAX_ASKS && drip.getEnergyStored() == 100_000 - 10 * EmpDrain.MAX_ASKS, "a store that drips is asked sixteen times and no more");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "emp_drain")
    public void a_burst_drains_with_every_hit_that_lands_disrupted_anew_or_not(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Zombie z = husk(h, new BlockPos(4, 2, 4)), far = husk(h, new BlockPos(12, 2, 4));
        ItemStack gun = pistol("energy_cell"), other = pistol("energy_cell");
        int full = WeaponEnergy.stored(gun);
        z.setItemSlot(EquipmentSlot.MAINHAND, gun);
        far.setItemSlot(EquipmentSlot.MAINHAND, other);
        Vec3 at = z.position().add(0, 1, 0);
        // a test's first tick may come before the ground under it is ticking, and a mob spawned then is not yet found by a search of the place
        h.startSequence().thenWaitUntil(() -> h.assertTrue(z.tickCount >= 2 && far.tickCount >= 2, "the mobs here are ticking")).thenExecute(() -> {
        h.assertTrue(EmpBurst.detonate(h.getLevel(), at, 3, null, 2, 60, 0.5).contains(z) && WeaponEnergy.stored(gun) == full / 2, "the first burst takes half: " + WeaponEnergy.stored(gun));
        h.assertTrue(Disruption.disrupted(z) && EmpBurst.detonate(h.getLevel(), at, 3, null, 2, 60, 0.5).contains(z) && WeaponEnergy.stored(gun) == full / 4, "the second, on one already Disrupted, takes half again: " + WeaponEnergy.stored(gun));
        h.assertTrue(WeaponEnergy.stored(other) == full, "one out of the burst keeps its energy");
        int left = WeaponEnergy.stored(gun);
        h.assertTrue(EmpBurst.detonate(h.getLevel(), at, 3, null, 2, 60).contains(z) && WeaponEnergy.stored(gun) == left, "a burst that names no drain takes none");
        z.discard();
        far.discard();
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "emp_drain", timeoutTicks = 400)
    public void a_disrupted_player_is_grounded_for_ten_seconds_and_then_is_not(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(new Vec3(3.5, 2, 3.5));
        p.moveTo(pos.x, pos.y, pos.z, 0, 0);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        ItemStack plain = new ItemStack(Items.IRON_CHESTPLATE);
        p.setItemSlot(EquipmentSlot.CHEST, plain);
        long start = h.getLevel().getGameTime();
        h.assertTrue(Grounding.ticks() == 200 && !Grounding.grounded(p), "ten seconds, and nobody is held before the hit");
        h.assertTrue(Disruption.apply(p, null, 60) && Grounding.grounded(p) && p.getPersistentData().getLong(Grounding.UNTIL) == start + 200, "a Disruption of three seconds grounds for ten");
        h.assertTrue(!plain.is(Grounding.GROUNDED) && !plain.is(Grounding.EMPTIED) && !p.getCooldowns().isOnCooldown(Items.IRON_CHESTPLATE) && !Mekanism.isJetpack(plain) && (plain.getTag() == null || !plain.getTag().contains(Mekanism.DATA) && !plain.getTag().contains(Mekanism.HELD)), "plain armour is no jetpack and no suit: it is left as it was");
        ServerPlayer creative = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(creative, GameType.CREATIVE);
        h.assertTrue(!Disruption.apply(creative, null, 60) && !Grounding.grounded(creative), "a player who is not Disrupted is not grounded");
        h.succeedWhen(() -> {
            long now = h.getLevel().getGameTime();
            Grounding.tick(p); // a test's player is not ticked by the server
            if (now < start + 200) {
                h.assertTrue(Grounding.grounded(p), "held until the ten seconds are up, at " + (now - start));
                h.fail("not yet over at " + (now - start));
            }
            h.assertTrue(!Grounding.grounded(p) && !p.getPersistentData().contains(Grounding.UNTIL), "after ten seconds it is over and nothing of it is kept");
        });
    }

    @GameTest(template = EMPTY, batch = "emp_drain")
    public void mekanism_gear_is_drained_through_its_own_api_and_its_jetpack_is_held_off(GameTestHelper h) {
        Item tablet = ForgeRegistries.ITEMS.getValue(new ResourceLocation("mekanism", "energy_tablet")), suit = ForgeRegistries.ITEMS.getValue(new ResourceLocation("mekanism", "mekasuit_bodyarmor")),
                jetpack = ForgeRegistries.ITEMS.getValue(new ResourceLocation("mekanism", "jetpack"));
        if (!Mekanism.isLoaded() || tablet == null || tablet == Items.AIR) { // a run without Mekanism: the adapter answers "not mine" and nothing is touched
            ItemStack gun = pistol("energy_cell");
            h.assertTrue(Mekanism.drain(gun, 0.5) == -1 && Mekanism.stored(gun) == -1 && !Mekanism.fill(gun) && !Mekanism.isJetpack(gun) && !Mekanism.holdOff(gun) && !Mekanism.release(gun), "without Mekanism its adapter does nothing");
            h.succeed();
            return;
        }
        for (Item item : List.of(tablet, suit)) {
            ItemStack stack = new ItemStack(item);
            h.assertTrue(Mekanism.fill(stack) && Mekanism.stored(stack) > 0, item + " is filled");
            double full = Mekanism.stored(stack);
            double gone = EmpDrain.drain(stack, 0.25);
            h.assertTrue(Math.abs(gone - full * 0.25) < full * 1e-6 && Math.abs(Mekanism.stored(stack) - full * 0.75) < full * 1e-6, item + " lost a quarter: " + Mekanism.stored(stack) + " of " + full);
            h.assertTrue(Math.abs(EmpDrain.drain(stack, 1) - full * 0.75) < full * 1e-6 && Mekanism.stored(stack) == 0, item + " can be emptied");
        }
        ItemStack pack = new ItemStack(jetpack);
        h.assertTrue(Mekanism.isJetpack(pack) && !Mekanism.isJetpack(new ItemStack(suit)) && !Mekanism.isJetpack(new ItemStack(tablet)), "a jetpack is one; a suit with no Jetpack Unit and a tablet are not");
        pack.getOrCreateTagElement(Mekanism.DATA).putInt(Mekanism.MODE, 1); // hover
        h.assertTrue(Mekanism.holdOff(pack) && pack.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == Mekanism.DISABLED && pack.getTag().getInt(Mekanism.HELD) == 1, "held off, its mode kept");
        pack.getTagElement(Mekanism.DATA).putInt(Mekanism.MODE, 0); // its wearer switches it back on
        h.assertTrue(Mekanism.holdOff(pack) && pack.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == Mekanism.DISABLED && pack.getTag().getInt(Mekanism.HELD) == 1, "the next tick it is off again, and the mode kept is the first");
        h.assertTrue(Mekanism.release(pack) && pack.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == 1 && !pack.getTag().contains(Mekanism.HELD), "afterwards it hovers as before");
        h.assertTrue(!Mekanism.release(pack), "and there is nothing more to give back");
        h.succeed();
    }

    /**
     * D497: a Mekanism jetpack taken off or passed on while its wearer is grounded keeps the end of its hold on itself and
     * gets its old mode back once a second after that, in whichever player's inventory it is; if its new holder has set
     * its mode meanwhile, their mode stays. Driven through the player tick Forge sends (the test's players are not ticked
     * by the server).
     */
    @GameTest(template = EMPTY, batch = "emp_drain", timeoutTicks = 400)
    public void a_jetpack_taken_off_while_grounded_comes_back_on_afterwards(GameTestHelper h) {
        Item jetpack = ForgeRegistries.ITEMS.getValue(new ResourceLocation("mekanism", "jetpack"));
        if (!Mekanism.isLoaded() || jetpack == null || jetpack == Items.AIR) { // without Mekanism: nothing has a hold to end
            ItemStack gun = pistol("energy_cell");
            h.assertTrue(!Mekanism.releaseIfOver(gun, Long.MAX_VALUE) && !Mekanism.releaseIfOver(ItemStack.EMPTY, Long.MAX_VALUE), "without Mekanism nothing is touched");
            h.succeed();
            return;
        }
        ServerPlayer p = TestPlayers.mockServerPlayer(h), q = TestPlayers.mockServerPlayer(h);
        for (ServerPlayer one : List.of(p, q)) {
            Vec3 pos = h.absoluteVec(new Vec3(3.5, 2, 3.5));
            one.moveTo(pos.x, pos.y, pos.z, 0, 0);
            TestPlayers.setMode(one, GameType.SURVIVAL);
        }
        ItemStack kept = new ItemStack(jetpack), given = new ItemStack(jetpack), worn = new ItemStack(jetpack), old = new ItemStack(jetpack);
        for (ItemStack pack : List.of(kept, given, worn)) pack.getOrCreateTagElement(Mekanism.DATA).putInt(Mekanism.MODE, 1); // hover
        old.getOrCreateTagElement(Mekanism.DATA).putInt(Mekanism.MODE, Mekanism.DISABLED); // held off by a build before the end was marked: no end on it
        old.getOrCreateTag().putInt(Mekanism.HELD, 1);
        q.getInventory().setItem(10, old);
        int ticks = Grounding.ticks();
        p.setItemSlot(EquipmentSlot.CHEST, kept);
        long start = h.getLevel().getGameTime();
        h.assertTrue(Disruption.apply(p, null, 60) && Grounding.grounded(p), "the hit grounds its wearer");
        h.assertTrue(kept.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == Mekanism.DISABLED && kept.getTag().getLong(Mekanism.HELD_UNTIL) == start + ticks, "the worn jetpack is held off and marked with the end of its hold");

        // taken off into its wearer's pack; a second one put on, held, and handed to another player, who switches it on
        p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        p.getInventory().setItem(9, kept); // into the wearer's pack: setItem keeps this very stack, where add would store a copy
        p.setItemSlot(EquipmentSlot.CHEST, given);
        Grounding.tick(p);
        h.assertTrue(given.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == Mekanism.DISABLED && given.getTag().getLong(Mekanism.HELD_UNTIL) == start + ticks, "the second, put on, is held off too");
        p.setItemSlot(EquipmentSlot.CHEST, worn); // a third is put on and kept on
        q.getInventory().setItem(9, given); // handed to another player
        given.getTagElement(Mekanism.DATA).putInt(Mekanism.MODE, 0); // its new holder switches it on

        h.succeedWhen(() -> {
            long now = h.getLevel().getGameTime();
            for (ServerPlayer one : List.of(p, q)) Grounding.onPlayerTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(net.minecraftforge.event.TickEvent.Phase.END, one));
            if (now < start + ticks) {
                h.assertTrue(worn.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == Mekanism.DISABLED && worn.getTag().getLong(Mekanism.HELD_UNTIL) == start + ticks, "the one worn stays off for the whole hold, the scan of its wearer's inventory notwithstanding, at " + (now - start));
                h.assertTrue(kept.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == Mekanism.DISABLED && kept.getTag().contains(Mekanism.HELD), "the one in the pack stays off while the hold lasts, at " + (now - start));
                h.assertTrue(given.getTag().contains(Mekanism.HELD), "and the one handed on keeps its mark till then, at " + (now - start));
                h.fail("not yet over at " + (now - start));
            }
            h.assertTrue(kept.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == 1 && !kept.getTag().contains(Mekanism.HELD) && !kept.getTag().contains(Mekanism.HELD_UNTIL), "afterwards the one in the pack hovers as before, at " + (now - start));
            h.assertTrue(given.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == 0 && !given.getTag().contains(Mekanism.HELD) && !given.getTag().contains(Mekanism.HELD_UNTIL), "and the one handed on keeps the mode its new holder set, at " + (now - start));
            h.assertTrue(worn.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == 1 && !worn.getTag().contains(Mekanism.HELD) && !worn.getTag().contains(Mekanism.HELD_UNTIL), "the one worn hovers again at the end");
            h.assertTrue(old.getTagElement(Mekanism.DATA).getInt(Mekanism.MODE) == 1 && !old.getTag().contains(Mekanism.HELD), "and the one with an old mark and no end is freed");
            h.assertTrue(p.getInventory().getItem(9) == kept && q.getInventory().getItem(9) == given && q.getInventory().getItem(10) == old && p.getItemBySlot(EquipmentSlot.CHEST) == worn, "the stacks looked at are the ones in the inventories");
            h.assertTrue(now - start <= ticks + 20, "within a second of the end: " + (now - start));
        });
    }
}
