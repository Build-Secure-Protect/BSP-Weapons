package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorMenu;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.FabricatorActionPacket;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

/**
 * A written Job Card in the Weapon Fabricator (WP-16b; D645, D646, D652, D653, R3 to R6): the machine makes the card's job by
 * itself under MAKE's rules, the card holds the row, pipes put each input where the job wants it, and AUTO says what it waits for.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class AutoJobGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos TOWER = new BlockPos(5, 2, 5);

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static String key(Component c) {
        return c == null ? "null" : c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static String line(String k) {
        return "fabricate." + BspWeapons.MODID + "." + k;
    }

    private static ItemStack card(Job job) {
        return ModItems.JOB_CARD.get().of(job);
    }

    private static WeaponFabricatorBlockEntity place(GameTestHelper h) {
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(TOWER), Direction.SOUTH);
        WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(TOWER);
        be.energy().set(be.energy().getMaxEnergyStored());
        return be;
    }

    private static IItemHandler pipe(WeaponFabricatorBlockEntity be, Direction side) {
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElseThrow(IllegalStateException::new);
    }

    private static void remove(GameTestHelper h) {
        h.getLevel().destroyBlock(h.absolutePos(TOWER), false);
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void a_written_card_makes_its_job_by_itself_from_piped_inputs_again_and_again(GameTestHelper h) {
        WeaponFabricatorBlockEntity be = place(h);
        try {
            be.choose(Job.part(id("energy_cell"))); // the player's own row, which the card's stands before
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("focused_barrel"))));
            be.serverTick();
            h.assertTrue(!be.state().working(), "with no inputs nothing starts");
            ItemStack left = ItemHandlerHelper.insertItem(pipe(be, Direction.UP), new ItemStack(Items.IRON_INGOT, 2), false);
            be.serverTick();
            h.assertTrue(left.isEmpty() && !be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 2, "two ingots of three: it waits, nothing spent");
            ItemHandlerHelper.insertItem(pipe(be, Direction.NORTH), new ItemStack(Items.IRON_INGOT, 4), false);
            int charge = be.energy().getEnergyStored();
            be.serverTick();
            h.assertTrue(be.state().working() && be.state().product().is(ModItems.part(id("focused_barrel"))), "with its inputs in, the card's job starts by itself (R5), not the player's row: " + be.state().product());
            h.assertTrue(be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 3 && be.energy().getEnergyStored() == charge - Fabricating.cost(Job.part(id("focused_barrel")), h.getLevel()), "for MAKE's own price: three ingots and the charge");
            for (int i = 0; i < Fabricating.ticks(); i++) be.serverTick();
            h.assertTrue(!be.state().working() && be.items().getStackInSlot(Fabricating.OUT).getCount() == 1, "the part reaches OUT");
            for (int i = 0; i < 3; i++) be.serverTick();
            h.assertTrue(!be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 3, "with OUT full the next waits, its inputs untouched");
            h.assertTrue(pipe(be, Direction.DOWN).extractItem(Fabricating.OUT, 64, false).getCount() == 1, "taken from below, as a pipe takes it (D646)");
            be.serverTick();
            h.assertTrue(be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).isEmpty(), "and the next starts at once");
            // the card taken out: the job under way runs on, and no other starts
            be.items().setStackInSlot(Fabricating.CARD, ItemStack.EMPTY);
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 9));
            for (int i = 0; i < Fabricating.ticks(); i++) be.serverTick();
            h.assertTrue(be.items().getStackInSlot(Fabricating.OUT).is(ModItems.part(id("focused_barrel"))), "the job under way lands though its card is gone: " + be.items().getStackInSlot(Fabricating.OUT));
            be.items().setStackInSlot(Fabricating.OUT, ItemStack.EMPTY);
            be.serverTick();
            h.assertTrue(!be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 9, "with no card the machine waits for MAKE as before");
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            be.serverTick();
            h.assertTrue(!be.state().working(), "and with a blank card nothing starts by itself");
        } finally {
            remove(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void a_cards_job_waits_for_its_charge_and_starts_once_it_comes(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            WeaponFabricatorBlockEntity be = place(h);
            Job barrel = Job.part(id("focused_barrel"));
            be.energy().set(Fabricating.cost(barrel, h.getLevel()) - 1);
            be.items().setStackInSlot(Fabricating.CARD, card(barrel));
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 3));
            h.startSequence()
                    .thenExecuteAfter(25, () -> {
                        h.assertTrue(!be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 3, "one FE short: it waits");
                        be.energy().set(Fabricating.cost(barrel, h.getLevel()));
                    })
                    .thenExecuteAfter(12, () -> h.assertTrue(be.state().working(), "the charge in, no slot touched: it starts within ten ticks, ticked by the world"))
                    .thenExecute(() -> remove(h))
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void a_cards_job_spends_a_catalyst_for_its_roll_and_waits_for_its_engram_and_an_emps_stop(GameTestHelper h) {
        WeaponFabricatorBlockEntity be = place(h);
        try {
            ItemStack catalyst = new ItemStack(ModItems.CATALYST_ITEMS.get(0).get(), 2);
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("focused_barrel"))));
            ItemHandlerHelper.insertItem(pipe(be, Direction.UP), catalyst.copy(), false);
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 3));
            EmpStops.stop(h.getLevel(), h.absolutePos(TOWER), 100);
            be.serverTick();
            h.assertTrue(!be.state().working(), "stopped by an EMP, nothing starts");
            EmpStops.clear();
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 3));
            be.serverTick();
            h.assertTrue(be.state().working() && be.items().getStackInSlot(Fabricating.ROLL).getCount() == 1, "one catalyst is spent for the roll, as at MAKE (D653): " + be.items().getStackInSlot(Fabricating.ROLL));
            be.clearContent();
            Job grenade = Job.recipe(id("arc_grenade"));
            be.items().setStackInSlot(Fabricating.CARD, card(grenade));
            be.items().setStackInSlot(Fabricating.MATERIAL, Fabricating.materialNeed(grenade, h.getLevel()).stacks().get(0));
            be.items().setStackInSlot(Fabricating.EXTRA, Fabricating.extraNeed(grenade, h.getLevel()).stacks().get(0));
            be.serverTick();
            h.assertTrue(!be.state().working(), "a job that needs an Engram waits for it (R5)");
            h.assertTrue(!pipe(be, Direction.UP).isItemValid(Fabricating.ROLL, catalyst), "whose slot no pipe fills with a catalyst meanwhile");
            h.assertTrue(ItemHandlerHelper.insertItem(pipe(be, Direction.UP), new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get()), false).isEmpty(), "and which a pipe fills with the Engram");
            be.serverTick();
            h.assertTrue(be.state().working() && be.items().getStackInSlot(Fabricating.ROLL).is(ModItems.ARC_GRENADE_ENGRAM.get()), "with it in ROLL the job starts and the Engram stays");
        } finally {
            EmpStops.clear();
            remove(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void a_card_holds_the_row_and_the_keys_and_the_players_row_is_back_without_it(GameTestHelper h) {
        WeaponFabricatorBlockEntity be = place(h);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            BlockPos at = be.getBlockPos();
            p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
            WeaponFabricatorMenu menu = new WeaponFabricatorMenu(1, p.getInventory(), be);
            p.containerMenu = menu;
            var rows = Fabricating.catalogue(h.getLevel());
            int barrel = rows.indexOf(Job.part(id("focused_barrel"))), cell = rows.indexOf(Job.part(id("energy_cell")));
            h.assertTrue(FabricatorActionPacket.apply(p, at, FabricatorActionPacket.CHOOSE, cell) == null && menu.chosenIndex() == cell, "with no card a row is chosen");
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("focused_barrel"))));
            h.assertTrue(menu.chosenIndex() == barrel, "a written card's row is the chosen one (R4): " + menu.chosenIndex());
            h.assertTrue(key(FabricatorActionPacket.apply(p, at, FabricatorActionPacket.CHOOSE, cell)).equals(line("card_holds")) && menu.chosenIndex() == barrel, "and no other can be chosen: the click says why");
            h.assertTrue(key(FabricatorActionPacket.apply(p, at, FabricatorActionPacket.MAKE, 0)).equals(line("card_in")), "MAKE is refused with a written card in");
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 64));
            h.assertTrue(key(FabricatorActionPacket.apply(p, at, FabricatorActionPacket.MAKE, 0)).equals(line("card_in")) && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 64, "and with a blank one, nothing spent (R3)");
            h.assertTrue(menu.chosenIndex() == cell && FabricatorActionPacket.apply(p, at, FabricatorActionPacket.CHOOSE, barrel) == null && menu.chosenIndex() == barrel, "with a blank card the player's row is back and free to change");
            be.items().setStackInSlot(Fabricating.CARD, ItemStack.EMPTY);
            h.assertTrue(FabricatorActionPacket.apply(p, at, FabricatorActionPacket.MAKE, 0) == null && be.state().working(), "with no card MAKE works as before");
        } finally {
            p.discard();
            remove(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void with_a_card_in_pipes_put_each_input_where_its_job_wants_it(GameTestHelper h) {
        WeaponFabricatorBlockEntity be = place(h);
        try {
            Job slug = Job.recipe(id("heavy_slug")); // iron in MATERIAL and Tetrium in the second slot, which both slots take
            ItemStack iron = new ItemStack(Items.IRON_INGOT), tetrium = Fabricating.extraNeed(slug, h.getLevel()).stacks().get(0).copyWithCount(1);
            IItemHandler in = pipe(be, Direction.WEST);
            h.assertTrue(ItemHandlerHelper.insertItem(in, tetrium.copy(), false).isEmpty() && be.items().getStackInSlot(Fabricating.MATERIAL).is(tetrium.getItem()), "with no card the first slot that takes ingots gets them, as before");
            be.clearContent();
            be.items().setStackInSlot(Fabricating.CARD, card(slug));
            h.assertTrue(ItemHandlerHelper.insertItem(in, tetrium.copy(), false).isEmpty() && ItemHandlerHelper.insertItem(in, iron.copy(), false).isEmpty(), "with a Heavy Slug's card both go in, the Tetrium first");
            h.assertTrue(be.items().getStackInSlot(Fabricating.MATERIAL).is(Items.IRON_INGOT) && be.items().getStackInSlot(Fabricating.EXTRA).is(tetrium.getItem()), "each in its own slot: " + be.items().getStackInSlot(Fabricating.MATERIAL) + ", " + be.items().getStackInSlot(Fabricating.EXTRA));
            h.assertTrue(ItemHandlerHelper.insertItem(in, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get()), false).getCount() == 1, "a catalyst stays with the pipe: slugs have no roll to spend it on");
            be.serverTick();
            h.assertTrue(be.state().working(), "and the slugs are made");
            be.clearContent();
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("focused_barrel"))));
            h.assertTrue(ItemHandlerHelper.insertItem(in, iron.copyWithCount(64), false).isEmpty() && ItemHandlerHelper.insertItem(in, iron.copyWithCount(6), false).getCount() == 6 && be.items().getStackInSlot(Fabricating.EXTRA).isEmpty(), "ingots past a full MATERIAL stay with the pipe, never in the second slot");
            h.assertTrue(ItemHandlerHelper.insertItem(in, new ItemStack(Items.REDSTONE), false).getCount() == 1, "nor does anything the job has no use for go in");
            be.items().setStackInSlot(Fabricating.MATERIAL, ItemStack.EMPTY);
            h.assertTrue(ItemHandlerHelper.insertItem(in, new ItemStack(Items.QUARTZ), false).getCount() == 1, "a gem that makes no barrel stays out");
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("no_such_part"))));
            h.assertTrue(ItemHandlerHelper.insertItem(in, iron.copy(), false).getCount() == 1, "and nothing goes in for a job this server does not have");
            Job shelved = Job.chip(id("ricochet")); // in the data with its ingredients, but not made on this server
            h.assertTrue(!Fabricating.offered(shelved, h.getLevel()) && Fabricating.materialNeed(shelved, h.getLevel()) != null, "Ricochet has ingredients and is not offered");
            be.items().setStackInSlot(Fabricating.CARD, card(shelved));
            h.assertTrue(ItemHandlerHelper.insertItem(in, Fabricating.materialNeed(shelved, h.getLevel()).stacks().get(0).copyWithCount(1), false).getCount() == 1, "nor for one it has but does not offer");
        } finally {
            remove(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void a_card_swapped_mid_job_leaves_it_be_and_a_card_is_kept_by_a_save(GameTestHelper h) {
        WeaponFabricatorBlockEntity be = place(h);
        try {
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("focused_barrel"))));
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 64));
            be.serverTick();
            h.assertTrue(be.state().working(), "the barrel starts");
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("energy_cell"))));
            be.serverTick();
            h.assertTrue(be.state().product().is(ModItems.part(id("focused_barrel"))) && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 61, "the card swapped, the barrel under way goes on and nothing more is spent");
            var saved = be.saveWithoutMetadata();
            be.clearContent();
            be.load(saved);
            h.assertTrue(be.state().working() && Fabricating.job(be.items(), be.state()).equals(Job.part(id("energy_cell"))), "saved and loaded, the job and the card are there");
            for (int i = 0; i < Fabricating.ticks(); i++) be.serverTick();
            h.assertTrue(be.items().getStackInSlot(Fabricating.OUT).is(ModItems.part(id("focused_barrel"))), "the barrel lands");
            be.items().setStackInSlot(Fabricating.OUT, ItemStack.EMPTY);
            be.serverTick();
            h.assertTrue(be.state().product().is(ModItems.part(id("energy_cell"))), "and the card in the machine makes the next: " + be.state().product());
        } finally {
            remove(h);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void a_job_is_offered_exactly_when_it_is_in_the_catalogue(GameTestHelper h) {
        var rows = Fabricating.catalogue(h.getLevel());
        for (Job job : rows) h.assertTrue(Fabricating.offered(job, h.getLevel()), job + " is a row and offered");
        for (var a : com.mrgregles.bsp_weapons.data.WeaponData.augments().keySet()) {
            var augment = com.mrgregles.bsp_weapons.data.WeaponData.augment(a);
            boolean made = augment.available() && !augment.ingredients().isEmpty() && augment.ingredients().stream().allMatch(com.mrgregles.bsp_weapons.parts.Need::obtainable);
            h.assertTrue(rows.contains(Job.chip(a)) == made && Fabricating.offered(Job.chip(a), h.getLevel()) == made, a + ": a row, and offered, when this server's augment can be had");
        }
        for (var r : h.getLevel().getRecipeManager().getAllRecipesFor(com.mrgregles.bsp_weapons.registry.ModRecipes.FABRICATING.get())) h.assertTrue(Fabricating.offered(Job.recipe(r.getId()), h.getLevel()) == rows.contains(Job.recipe(r.getId())), r.getId() + ": offered as it is a row or not");
        h.assertTrue(!Fabricating.offered(null, h.getLevel()) && !Fabricating.offered(Job.part(id("no_such_part")), h.getLevel()), "none, and a part no one has, are not");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void every_input_of_every_job_goes_in_its_slot_by_hand_and_by_pipe(GameTestHelper h) {
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        int checked = 0;
        for (Job job : Fabricating.catalogue(h.getLevel())) {
            inv.setStackInSlot(Fabricating.CARD, card(job));
            java.util.List<ItemStack> materials = new java.util.ArrayList<>(), extras = new java.util.ArrayList<>();
            if (job.kind() == Job.Kind.PART) {
                for (var m : Fabricating.materialsFor(com.mrgregles.bsp_weapons.data.WeaponData.partType(job.id()).kind())) materials.addAll(new com.mrgregles.bsp_weapons.parts.Need(m.tag(), true, 1).stacks());
            } else {
                materials.addAll(Fabricating.materialNeed(job, h.getLevel()).stacks());
                if (Fabricating.extraNeed(job, h.getLevel()) != null) extras.addAll(Fabricating.extraNeed(job, h.getLevel()).stacks());
            }
            for (ItemStack s : materials) {
                h.assertTrue(Fabricating.fits(Fabricating.MATERIAL, s) && Fabricating.pipeFits(Fabricating.MATERIAL, s, inv, null, h.getLevel()), job + ": " + s + " goes in MATERIAL");
                checked++;
            }
            for (ItemStack s : extras) {
                h.assertTrue(Fabricating.fits(Fabricating.EXTRA, s) && Fabricating.pipeFits(Fabricating.EXTRA, s, inv, null, h.getLevel()), job + ": " + s + " goes in the second slot");
                checked++;
            }
        }
        h.assertTrue(checked > 60, "every job's inputs were looked at: " + checked);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "auto_job")
    public void auto_says_what_it_waits_for(GameTestHelper h) {
        Job barrel = Job.part(id("focused_barrel")), grenade = Job.recipe(id("arc_grenade"));
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        MachineEnergy full = new MachineEnergy(20000, 1, 20000), none = new MachineEnergy(20000, 1, 0);
        inv.setStackInSlot(Fabricating.CARD, card(barrel));
        expect(h, inv, full, "auto_waits", Fabricating.Mood.WAITS);
        h.assertTrue(Fabricating.auto(inv, full, h.getLevel()).line().getString().equals("AUTO: Focused Barrel when its inputs are in."), "in the page's own words (R6): " + Fabricating.auto(inv, full, h.getLevel()).line().getString());
        inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 1));
        expect(h, inv, full, "auto_waits", Fabricating.Mood.WAITS);
        inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.QUARTZ));
        expect(h, inv, full, "auto_wrong", Fabricating.Mood.BAD);
        inv.setStackInSlot(Fabricating.OUT, new ItemStack(Items.STICK));
        expect(h, inv, full, "auto_out", Fabricating.Mood.HELD);
        expect(h, inv, none, "auto_power", Fabricating.Mood.BAD);
        ItemStackHandler engram = new ItemStackHandler(Fabricating.SLOTS);
        engram.setStackInSlot(Fabricating.CARD, card(grenade));
        expect(h, engram, full, "auto_engram", Fabricating.Mood.HELD);
        engram.setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get()));
        expect(h, engram, full, "auto_waits", Fabricating.Mood.WAITS);
        engram.setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.IRON_INGOT));
        expect(h, engram, full, "auto_wrong", Fabricating.Mood.BAD);
        ItemStackHandler left = new ItemStackHandler(Fabricating.SLOTS);
        left.setStackInSlot(Fabricating.CARD, card(barrel));
        left.setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get())); // left there from another job
        expect(h, left, full, "auto_wrong", Fabricating.Mood.BAD);
        left.setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get()));
        expect(h, left, full, "auto_waits", Fabricating.Mood.WAITS);
        left.setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.REDSTONE));
        expect(h, left, full, "auto_waits", Fabricating.Mood.WAITS); // a part has no use for the second slot, so what lies there is in no one's way
        // a card from a server with other data, and one with nothing punched
        WeaponFabricatorBlockEntity be = place(h);
        try {
            for (ItemStack odd : new ItemStack[] {card(Job.part(id("no_such_part"))), new ItemStack(ModItems.JOB_CARD.get())}) {
                be.items().setStackInSlot(Fabricating.CARD, odd);
                be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 64));
                be.choose(barrel);
                be.serverTick();
                expect(h, (ItemStackHandler) be.items(), full, "no_job_here", Fabricating.Mood.BAD);
                h.assertTrue(!be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 64, "a card that names no job here starts nothing");
                h.assertTrue(new WeaponFabricatorMenu(1, TestPlayers.mockServerPlayer(h).getInventory(), be).chosenIndex() == -1, "and no row is chosen");
            }
        } finally {
            remove(h);
        }
        h.succeed();
    }

    private static void expect(GameTestHelper h, ItemStackHandler inv, MachineEnergy energy, String key, Fabricating.Mood mood) {
        Fabricating.Auto auto = Fabricating.auto(inv, energy, h.getLevel());
        h.assertTrue(key(auto.line()).equals(line(key)) && auto.mood() == mood, "AUTO says " + key + " (" + mood + "), got " + key(auto.line()) + " (" + auto.mood() + ")");
    }
}
