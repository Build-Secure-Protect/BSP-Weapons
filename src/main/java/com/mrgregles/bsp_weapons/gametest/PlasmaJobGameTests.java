package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_core.api.BspPlasma;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.FabricatingRecipe;
import com.mrgregles.bsp_weapons.fabricator.Fabrication;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.RecipePage;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorMenu;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.registry.ModItems;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * A Weapon Fabricator job that takes plasma (WP-17a; D667, D669): from the Power Cell or Plasma Battery in the second slot, once,
 * as the job starts; the cell stays with its powers, and a pipe may take it only when it is too low for another batch. The job is
 * the tests' own recipe, put among the server's for the length of a test: four iron and 8,000 mB make four slugs.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaJobGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos TOWER = new BlockPos(5, 2, 5);
    private static final int BATCH = 8000;
    private static final ResourceLocation ID = new ResourceLocation(BspWeapons.MODID, "test_plasma_job");
    private static final Job JOB = Job.recipe(ID);

    private static JsonObject json(String more) {
        return JsonParser.parseString("{\"kind\": \"other\", \"material\": {\"tag\": \"forge:ingots/iron\", \"count\": 4}, \"result\": {\"item\": \"bsp_weapons:heavy_slug\", \"count\": 4}" + more + "}").getAsJsonObject();
    }

    private static FabricatingRecipe read(String more) {
        return new FabricatingRecipe.Serializer().fromJson(ID, json(more));
    }

    /** Runs the test with one more recipe on the server, then puts the server's own back. */
    private static void with(GameTestHelper h, FabricatingRecipe recipe, Runnable test) {
        RecipeManager manager = h.getLevel().getRecipeManager();
        List<Recipe<?>> before = List.copyOf(manager.getRecipes()), more = new ArrayList<>(before);
        more.add(recipe);
        manager.replaceRecipes(more);
        try {
            test.run();
        } finally {
            manager.replaceRecipes(before);
        }
        h.succeed();
    }

    private static void withJob(GameTestHelper h, Runnable test) {
        with(h, read(", \"plasma\": " + BATCH), test);
    }

    /** The cell or battery at this place in BSP-Core's list (three cells, then four batteries), holding {@code mB}. */
    private static ItemStack cell(GameTestHelper h, int index, int mB) {
        ItemStack stack = BspPlasma.containers().get(index);
        h.assertTrue(BspPlasma.fill(stack, mB, false) == mB, stack + " holds " + mB + " mB");
        return stack;
    }

    private static String key(Component c) {
        return c == null ? "null" : c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static String line(String k) {
        return "fabricate." + BspWeapons.MODID + "." + k;
    }

    private static WeaponFabricatorBlockEntity place(GameTestHelper h) {
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(TOWER), Direction.SOUTH);
        WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(TOWER);
        be.energy().set(be.energy().getMaxEnergyStored());
        return be;
    }

    private static void remove(GameTestHelper h) {
        h.getLevel().destroyBlock(h.absolutePos(TOWER), false);
    }

    private static IItemHandler pipe(WeaponFabricatorBlockEntity be, Direction side) {
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElseThrow(IllegalStateException::new);
    }

    @GameTest(template = EMPTY, batch = "plasma_job")
    public void a_job_takes_its_plasma_once_as_it_starts_and_the_cell_stays_with_its_powers(GameTestHelper h) {
        withJob(h, () -> {
            ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
            MachineEnergy energy = new MachineEnergy(20000, 1000, 20000);
            Fabrication state = new Fabrication();
            ItemStack cell = cell(h, 1, 2 * BATCH + 1);
            TotemUpgrades.Buff damage = com.mrgregles.bsp_core.api.BspTotems.upgrade("DAMAGE");
            h.assertTrue(BspPlasma.stamp(cell, damage, 5), "Damage 5 stamped on the cell");
            inv.setStackInSlot(Fabricating.EXTRA, cell);
            inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 12));
            Component why = Fabricating.make(JOB, inv, energy, state, h.getLevel(), h.getLevel().random);
            h.assertTrue(why == null && state.working(), "the job starts: " + key(why));
            ItemStack left = inv.getStackInSlot(Fabricating.EXTRA);
            h.assertTrue(BspPlasma.stored(left) == BATCH + 1, "8,000 mB are gone as it starts: " + BspPlasma.stored(left));
            why = Fabricating.make(JOB, inv, energy, state, h.getLevel(), h.getLevel().random);
            h.assertTrue(key(why).equals(line("busy")) && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == BATCH + 1, "asked again while it runs, no more is: " + key(why));
            for (int i = 0; i < Fabricating.ticks(); i++) Fabricating.tick(state, inv);
            h.assertTrue(inv.getStackInSlot(Fabricating.OUT).getCount() == 4 && !state.working(), "four come out");
            left = inv.getStackInSlot(Fabricating.EXTRA);
            h.assertTrue(BspPlasma.stored(left) == BATCH + 1 && left.is(cell.getItem()) && left.getCount() == 1, "no more is taken as it runs or lands, and the cell stays");
            h.assertTrue(BspPlasma.power(left, damage) == 5, "with its powers");
            why = Fabricating.make(JOB, inv, energy, state, h.getLevel(), h.getLevel().random);
            h.assertTrue(key(why).equals(line("out_full")) && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == BATCH + 1, "with four still in OUT none is taken: " + key(why));
            inv.setStackInSlot(Fabricating.OUT, ItemStack.EMPTY);
            h.assertTrue(Fabricating.make(JOB, inv, energy, state, h.getLevel(), h.getLevel().random) == null && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == 1, "and gives a second batch");
            for (int i = 0; i < Fabricating.ticks(); i++) Fabricating.tick(state, inv);
            inv.setStackInSlot(Fabricating.OUT, ItemStack.EMPTY);
            why = Fabricating.make(JOB, inv, energy, state, h.getLevel(), h.getLevel().random);
            h.assertTrue(key(why).equals(line("low_plasma")) && !state.working() && inv.getStackInSlot(Fabricating.MATERIAL).getCount() == 4 && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == 1, "but no third: " + key(why));
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_job")
    public void a_job_starts_on_plasma_alone_and_a_refusal_spends_nothing(GameTestHelper h) {
        withJob(h, () -> {
            ItemStack kit = kit(h, 24000);
            refused(h, ItemStack.EMPTY, "need_plasma");
            refused(h, new ItemStack(Items.REDSTONE, 64), "need_plasma");
            refused(h, cell(h, 0, 0), "low_plasma");
            refused(h, cell(h, 2, BATCH - 1), "low_plasma");
            refused(h, cell(h, 1, 24000).copyWithCount(2), "one_cell");
            refused(h, kit, "kit_plasma");
            refused(h, kit(h, BATCH - 1), "kit_plasma"); // not "not enough": charging it would not help
            for (int i = 0; i < BspPlasma.containers().size(); i++) {
                ItemStackHandler inv = stocked(cell(h, i, BATCH));
                Fabrication state = new Fabrication();
                h.assertTrue(Fabricating.make(JOB, inv, new MachineEnergy(20000, 1000, 20000), state, h.getLevel(), h.getLevel().random) == null && state.working() && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == 0, "exactly a batch is enough, in any cell or battery: " + inv.getStackInSlot(Fabricating.EXTRA));
            }
            // refused for something else, the plasma stays
            ItemStackHandler inv = stocked(cell(h, 0, BATCH));
            Fabrication state = new Fabrication();
            Component why = Fabricating.make(JOB, inv, new MachineEnergy(20000, 1000, 0), state, h.getLevel(), h.getLevel().random);
            h.assertTrue(key(why).equals(line("no_power")) && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == BATCH, "with no charge no plasma is taken: " + key(why));
        });
    }

    /** A raid kit's Tier II cell. */
    private static ItemStack kit(GameTestHelper h, int mB) {
        ItemStack kit = cell(h, 1, mB);
        CompoundTag mark = new CompoundTag();
        mark.putString("kit", "test");
        kit.getOrCreateTag().put(BspRaidKits.MARK_TAG, mark);
        h.assertTrue(BspRaidKits.isKitItem(kit), "the test's cell is a raid kit's");
        return kit;
    }

    private static ItemStackHandler stocked(ItemStack second) {
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 4));
        inv.setStackInSlot(Fabricating.EXTRA, second);
        return inv;
    }

    private static void refused(GameTestHelper h, ItemStack second, String key) {
        ItemStackHandler inv = stocked(second);
        MachineEnergy energy = new MachineEnergy(20000, 1000, 20000);
        Fabrication state = new Fabrication();
        ItemStack before = second.copy();
        Component why = Fabricating.make(JOB, inv, energy, state, h.getLevel(), h.getLevel().random);
        h.assertTrue(key(why).equals(line(key)), before + " is refused with " + key + ", got " + key(why));
        h.assertTrue(!state.working() && energy.getEnergyStored() == 20000 && inv.getStackInSlot(Fabricating.MATERIAL).getCount() == 4 && ItemStack.matches(before, inv.getStackInSlot(Fabricating.EXTRA)), "and nothing is spent or changed: " + inv.getStackInSlot(Fabricating.EXTRA));
    }

    @GameTest(template = EMPTY, batch = "plasma_job")
    public void a_pipe_takes_a_cell_out_only_once_it_is_too_low_for_another_batch(GameTestHelper h) {
        withJob(h, () -> {
            WeaponFabricatorBlockEntity be = place(h);
            try {
                be.choose(JOB);
                be.items().setStackInSlot(Fabricating.EXTRA, cell(h, 1, BATCH));
                IItemHandler below = pipe(be, Direction.DOWN), above = pipe(be, Direction.UP);
                h.assertTrue(below.extractItem(Fabricating.EXTRA, 1, false).isEmpty(), "a cell with a batch in it stays");
                be.items().setStackInSlot(Fabricating.EXTRA, cell(h, 1, BATCH - 1));
                h.assertTrue(above.extractItem(Fabricating.EXTRA, 1, false).isEmpty(), "a low one never leaves by the top");
                be.choose(Job.recipe(new ResourceLocation(BspWeapons.MODID, "heavy_slug")));
                h.assertTrue(below.extractItem(Fabricating.EXTRA, 1, false).isEmpty(), "nor under a job that takes no plasma");
                be.choose(null);
                h.assertTrue(below.extractItem(Fabricating.EXTRA, 1, false).isEmpty(), "nor with no job chosen");
                be.choose(JOB);
                h.assertTrue(below.extractItem(Fabricating.EXTRA, 1, true).getCount() == 1 && !be.items().getStackInSlot(Fabricating.EXTRA).isEmpty(), "asked only, it is offered and stays");
                ItemStack out = below.extractItem(Fabricating.EXTRA, 1, false);
                h.assertTrue(BspPlasma.stored(out) == BATCH - 1 && be.items().getStackInSlot(Fabricating.EXTRA).isEmpty(), "it leaves from below, as it was: " + out);
                for (int mB : new int[] {24000, BATCH, BATCH - 1, 0}) {
                    be.items().setStackInSlot(Fabricating.EXTRA, kit(h, mB));
                    h.assertTrue(below.extractItem(Fabricating.EXTRA, 1, false).isEmpty() && !be.items().getStackInSlot(Fabricating.EXTRA).isEmpty(), "a raid kit's cell stays for its player, though the job cannot use it, with " + mB + " mB in it");
                }
                be.items().setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.REDSTONE, 5));
                be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 5));
                h.assertTrue(below.extractItem(Fabricating.EXTRA, 5, false).isEmpty() && below.extractItem(Fabricating.MATERIAL, 5, false).isEmpty(), "and nothing else leaves the inputs");
            } finally {
                remove(h);
            }
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_job")
    public void a_line_with_a_card_runs_on_cells_that_pipes_bring_and_take(GameTestHelper h) {
        withJob(h, () -> {
            WeaponFabricatorBlockEntity be = place(h);
            try {
                IItemHandler in = pipe(be, Direction.NORTH), below = pipe(be, Direction.DOWN);
                h.assertTrue(!in.isItemValid(Fabricating.EXTRA, cell(h, 1, 24000)), "with no card and no row chosen a cell stays with the pipe");
                be.choose(Job.recipe(new ResourceLocation(BspWeapons.MODID, "heavy_slug")));
                h.assertTrue(!in.isItemValid(Fabricating.EXTRA, cell(h, 1, 24000)) && ItemHandlerHelper.insertItem(in, cell(h, 1, 24000), false).getCount() == 1, "and with a row that takes no plasma, whose own second ingredient it would keep out");
                be.choose(JOB);
                h.assertTrue(!in.isItemValid(Fabricating.EXTRA, cell(h, 1, BATCH - 1)) && in.isItemValid(Fabricating.EXTRA, cell(h, 1, BATCH)), "with this row, one with a batch in it goes in");
                be.items().setStackInSlot(Fabricating.CARD, ModItems.JOB_CARD.get().of(JOB));
                expect(h, be, "auto_waits", Fabricating.Mood.WAITS);
                h.assertTrue(ItemHandlerHelper.insertItem(in, cell(h, 1, BATCH - 1), false).getCount() == 1, "with one, a cell too low for its job stays with the pipe too");
                h.assertTrue(ItemHandlerHelper.insertItem(in, new ItemStack(Items.REDSTONE), false).getCount() == 1, "and so does anything but a cell or battery");
                h.assertTrue(ItemHandlerHelper.insertItem(in, cell(h, 1, 2 * BATCH), false).isEmpty(), "one with two batches goes in");
                h.assertTrue(ItemHandlerHelper.insertItem(in, cell(h, 1, 2 * BATCH), false).getCount() == 1, "and one at a time");
                h.assertTrue(!in.isItemValid(Fabricating.EXTRA, kit(h, 24000)), "never a raid kit's");
                ItemStack mine = be.items().getStackInSlot(Fabricating.EXTRA);
                be.items().setStackInSlot(Fabricating.EXTRA, kit(h, BATCH - 1));
                expect(h, be, "kit_plasma", Fabricating.Mood.BAD);
                be.items().setStackInSlot(Fabricating.EXTRA, mine);
                ItemHandlerHelper.insertItem(in, new ItemStack(Items.IRON_INGOT, 12), false);
                for (int batch = 1; batch <= 2; batch++) {
                    be.serverTick();
                    h.assertTrue(be.state().working() && BspPlasma.stored(be.items().getStackInSlot(Fabricating.EXTRA)) == (2 - batch) * BATCH, "batch " + batch + " starts by itself and takes its plasma");
                    for (int i = 0; i < Fabricating.ticks(); i++) be.serverTick();
                    h.assertTrue(below.extractItem(Fabricating.OUT, 64, false).getCount() == 4, "and lands");
                }
                be.serverTick();
                h.assertTrue(!be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 4, "the cell empty, the third waits, nothing spent");
                expect(h, be, "auto_plasma", Fabricating.Mood.WAITS);
                h.assertTrue(below.extractItem(Fabricating.EXTRA, 1, false).getCount() == 1, "the empty cell leaves");
                h.assertTrue(ItemHandlerHelper.insertItem(in, cell(h, 3, BATCH), false).isEmpty(), "a charged battery comes");
                be.serverTick();
                h.assertTrue(be.state().working() && be.items().getStackInSlot(Fabricating.MATERIAL).isEmpty(), "and the line runs on");
                be.clearContent();
                be.items().setStackInSlot(Fabricating.CARD, ModItems.JOB_CARD.get().of(JOB));
                be.items().setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.REDSTONE));
                expect(h, be, "auto_wrong", Fabricating.Mood.BAD);
                be.items().setStackInSlot(Fabricating.EXTRA, kit(h, 24000));
                expect(h, be, "kit_plasma", Fabricating.Mood.BAD);
            } finally {
                remove(h);
            }
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_job")
    public void a_player_shift_clicks_a_cell_in_and_out_and_makes_the_job(GameTestHelper h) {
        withJob(h, () -> {
            WeaponFabricatorBlockEntity be = place(h);
            ServerPlayer p = TestPlayers.mockServerPlayer(h);
            try {
                p.getInventory().clearContent();
                WeaponFabricatorMenu menu = new WeaponFabricatorMenu(1, p.getInventory(), be);
                p.getInventory().setItem(9, cell(h, 1, BATCH));                                  // the inventory's first slot in the menu
                menu.quickMoveStack(p, Fabricating.SLOTS);
                h.assertTrue(BspPlasma.stored(be.items().getStackInSlot(Fabricating.EXTRA)) == BATCH && p.getInventory().getItem(9).isEmpty(), "the cell goes to the second slot");
                be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 4));
                be.choose(JOB);
                Component why = be.make();
                h.assertTrue(why == null && be.state().working() && BspPlasma.stored(be.items().getStackInSlot(Fabricating.EXTRA)) == 0, "MAKE takes its plasma: " + key(why));
                menu.quickMoveStack(p, Fabricating.EXTRA);
                int cells = 0;
                for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (BspPlasma.isContainer(p.getInventory().getItem(i))) cells++;
                h.assertTrue(cells == 1 && be.items().getStackInSlot(Fabricating.EXTRA).isEmpty() && be.state().working(), "the one cell comes back, empty, as the job runs on: " + cells);
            } finally {
                p.discard();
                remove(h);
            }
        });
    }

    private static void expect(GameTestHelper h, WeaponFabricatorBlockEntity be, String key, Fabricating.Mood mood) {
        Fabricating.Auto auto = Fabricating.auto(be.items(), be.energy(), h.getLevel());
        h.assertTrue(key(auto.line()).equals(line(key)) && auto.mood() == mood, "AUTO says " + key + " (" + mood + "), got " + key(auto.line()) + " (" + auto.mood() + ")");
    }

    @GameTest(template = EMPTY, batch = "plasma_job")
    public void a_recipes_plasma_is_read_sent_and_shown_and_a_wrong_one_is_refused(GameTestHelper h) {
        FabricatingRecipe recipe = read(", \"plasma\": " + BATCH), plain = read("");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        FabricatingRecipe.Serializer serializer = new FabricatingRecipe.Serializer();
        serializer.toNetwork(buf, recipe);
        serializer.toNetwork(buf, plain);
        h.assertTrue(recipe.plasma() == BATCH && serializer.fromNetwork(ID, buf).plasma() == BATCH && plain.plasma() == 0 && serializer.fromNetwork(ID, buf).plasma() == 0 && !buf.isReadable(), "the amount reaches a client, and none is none");
        h.assertTrue(Integer.parseInt(WeaponsNetwork.PROTOCOL) >= 15, "the recipe's packet changed, so the protocol did: 15 or later");
        for (String wrong : new String[]{", \"plasma\": -1", ", \"plasma\": 10000001", ", \"plasma\": 8000, \"extra\": {\"item\": \"minecraft:redstone\", \"count\": 1}"}) {
            boolean thrown = false;
            try {
                read(wrong);
            } catch (IllegalArgumentException e) {
                thrown = true;
            }
            h.assertTrue(thrown, "refused as it is read: " + wrong);
        }
        SimpleContainer slots = new SimpleContainer(Fabricating.SLOTS);
        slots.setItem(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 4));
        h.assertTrue(!recipe.matches(slots, h.getLevel()) && plain.matches(slots, h.getLevel()), "without a cell it does not match");
        slots.setItem(Fabricating.EXTRA, cell(h, 0, BATCH));
        h.assertTrue(recipe.matches(slots, h.getLevel()), "with a batch in one it does");
        int most = BspPlasma.containers().stream().mapToInt(BspPlasma::capacity).max().orElse(0);
        h.assertTrue(read(", \"plasma\": " + most).obtainable() && !read(", \"plasma\": " + (most + 1)).obtainable(), "a job for more than the largest battery holds is not offered on this server");
        with(h, recipe, () -> {
            h.assertTrue(Fabricating.catalogue(h.getLevel()).contains(JOB), "the job has a row");
            RecipePage page = RecipePage.of(JOB, h.getLevel());
            h.assertTrue(page != null && page.plasma() == BATCH && page.extras().size() == BspPlasma.containers().size(), "and a page with every cell and battery");
            for (ItemStack stack : page.extras()) h.assertTrue(BspPlasma.stored(stack) == BspPlasma.capacity(stack), "each full: " + stack);
            h.assertTrue(BspCore.plasmaHolders(BATCH + 1).size() == page.extras().size() - 1, "one too small for a batch is left out");
        });
    }
}
