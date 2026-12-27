package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_core.api.BspPlasma;
import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.FabricatingRecipe;
import com.mrgregles.bsp_weapons.fabricator.Fabrication;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.RecipePage;
import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * WP-17b, the Plasma Grenade and its Engram (D670, D671, D681): four are made from four Charged Magnatite and 8,000 mB of plasma,
 * only with their own Engram in ROLL, which stays; a cell stamped with Damage gives its level to the grenades, which then stack only
 * with their own level; the level is held to 0 to 10 whatever the tag says, and each adds a twentieth to the burst's damage.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaGrenadeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final int BATCH = 8000;
    private static final Job GRENADES = Job.recipe(id("plasma_grenade")), ENGRAM = Job.recipe(id("plasma_grenade_engram"));

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static String key(Component c) {
        return c == null ? "null" : c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static String line(String k) {
        return "fabricate." + BspWeapons.MODID + "." + k;
    }

    private static ItemStack charged(GameTestHelper h, int count) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "charged_magnatite_ingot"));
        if (item == null || item == Items.AIR) h.fail("bsp_core:charged_magnatite_ingot is not registered in the test run");
        return new ItemStack(item, count);
    }

    /** The cell or battery at this place in BSP-Core's list (three cells, then four batteries), with one batch in it. */
    private static ItemStack cell(GameTestHelper h, int index) {
        ItemStack stack = BspPlasma.containers().get(index);
        h.assertTrue(BspPlasma.fill(stack, BATCH, false) == BATCH, stack + " holds a batch");
        return stack;
    }

    private static ItemStack stamped(GameTestHelper h, String power, int level) {
        ItemStack stack = cell(h, 0);
        TotemUpgrades.Buff buff = BspTotems.upgrade(power);
        h.assertTrue(buff != null && BspPlasma.stamp(stack, buff, level), power + " " + level + " stamped on a cell");
        return stack;
    }

    private static ItemStackHandler stocked(GameTestHelper h, ItemStack cell) {
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        inv.setStackInSlot(Fabricating.MATERIAL, charged(h, 4));
        inv.setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.PLASMA_GRENADE_ENGRAM.get()));
        inv.setStackInSlot(Fabricating.EXTRA, cell);
        return inv;
    }

    private static MachineEnergy full() {
        return new MachineEnergy(20000, 1000, 20000);
    }

    private static ItemStack finish(ItemStackHandler inv, Fabrication state) {
        for (int i = 0; i < Fabricating.ticks(); i++) Fabricating.tick(state, inv);
        return inv.getStackInSlot(Fabricating.OUT);
    }

    /** Four grenades made from this cell. */
    private static ItemStack made(GameTestHelper h, ItemStack cell) {
        ItemStackHandler inv = stocked(h, cell);
        Fabrication state = new Fabrication();
        Component why = Fabricating.make(GRENADES, inv, full(), state, h.getLevel(), h.getLevel().random);
        h.assertTrue(why == null, "the batch starts from " + cell + ": " + key(why));
        ItemStack out = finish(inv, state);
        h.assertTrue(out.is(ModItems.PLASMA_GRENADE.get()) && out.getCount() == 4, "four Plasma Grenades come out, got " + out);
        return out;
    }

    private static ItemStack withTag(int level) {
        ItemStack stack = new ItemStack(ModItems.PLASMA_GRENADE.get());
        stack.getOrCreateTag().putInt(PlasmaGrenadeItem.POWER, level);
        return stack;
    }

    @GameTest(template = EMPTY, batch = "plasma_grenade")
    public void four_are_made_from_charged_magnatite_and_plasma_with_their_own_engram_which_stays(GameTestHelper h) {
        Level level = h.getLevel();
        FabricatingRecipe job = Fabricating.recipe(level, GRENADES.id());
        h.assertTrue(job != null && Need.ofTag("forge:ingots/charged_magnatite", 4).equals(job.material()) && job.extra() == null && job.plasma() == BATCH, "four Charged Magnatite and 8,000 mB (D671), got " + job);
        h.assertTrue(Fabricating.catalogue(level, Job.Tab.MORE).contains(GRENADES) && Fabricating.catalogue(level, Job.Tab.ENGRAM).contains(ENGRAM), "the grenade sits on MORE, its Engram on ENGRAM");
        h.assertTrue(new ItemStack(ModItems.PLASMA_GRENADE.get()).getMaxStackSize() == 4 && new ItemStack(ModItems.PLASMA_GRENADE_ENGRAM.get()).getMaxStackSize() == 1, "four to a slot, its Engram one");
        for (ItemStack wrong : new ItemStack[]{ItemStack.EMPTY, new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get()), new ItemStack(ModItems.CATALYST_ITEMS.get(0).get())}) {
            ItemStackHandler inv = stocked(h, cell(h, 0));
            inv.setStackInSlot(Fabricating.ROLL, wrong);
            MachineEnergy energy = full();
            Fabrication state = new Fabrication();
            Component why = Fabricating.make(GRENADES, inv, energy, state, level, level.random);
            h.assertTrue(key(why).equals(line("need_engram")) && !state.working() && energy.getEnergyStored() == 20000 && inv.getStackInSlot(Fabricating.MATERIAL).getCount() == 4 && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == BATCH, "with " + wrong + " in ROLL nothing is made or spent: " + key(why));
        }
        ItemStackHandler inv = stocked(h, cell(h, 0));
        Fabrication state = new Fabrication();
        MachineEnergy energy = full();
        Component why = Fabricating.make(GRENADES, inv, energy, state, level, level.random);
        h.assertTrue(why == null && energy.getEnergyStored() == 20000 - com.mrgregles.bsp_weapons.WeaponsConfig.OTHER_CHARGE.get(), "a batch draws the config's plain charge: " + key(why));
        ItemStack out = finish(inv, state);
        h.assertTrue(out.is(ModItems.PLASMA_GRENADE.get()) && out.getCount() == 4 && !out.hasTag(), "four plain grenades, got " + out + " " + out.getTag());
        h.assertTrue(inv.getStackInSlot(Fabricating.ROLL).is(ModItems.PLASMA_GRENADE_ENGRAM.get()) && inv.getStackInSlot(Fabricating.MATERIAL).isEmpty() && BspPlasma.isContainer(inv.getStackInSlot(Fabricating.EXTRA)) && BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == 0, "the Engram and the empty cell stay, the rest is spent");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plasma_grenade")
    public void its_engram_is_written_from_a_blank_and_opens_no_other_job(GameTestHelper h) {
        Level level = h.getLevel();
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        Fabrication state = new Fabrication();
        inv.setStackInSlot(Fabricating.MATERIAL, charged(h, 4));
        inv.setStackInSlot(Fabricating.EXTRA, new ItemStack(ModItems.BLANK_ENGRAM.get()));
        Component why = Fabricating.make(ENGRAM, inv, full(), state, level, level.random);
        ItemStack written = finish(inv, state);
        h.assertTrue(why == null && written.is(ModItems.PLASMA_GRENADE_ENGRAM.get()) && written.getCount() == 1 && inv.getStackInSlot(Fabricating.MATERIAL).isEmpty() && inv.getStackInSlot(Fabricating.EXTRA).isEmpty(), "a Blank Engram and four Charged Magnatite make it (D671), got " + written + " " + key(why));
        inv.setStackInSlot(Fabricating.OUT, ItemStack.EMPTY);
        inv.setStackInSlot(Fabricating.ROLL, written.copy());
        inv.setStackInSlot(Fabricating.MATERIAL, charged(h, 4));
        inv.setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.REDSTONE, 4));
        why = Fabricating.make(Job.recipe(id("arc_grenade")), inv, full(), state, level, level.random);
        h.assertTrue(key(why).equals(line("need_engram")), "it makes no Arc Grenades: " + key(why));
        List<Component> lines = new ArrayList<>();
        written.getItem().appendHoverText(written, level, lines, TooltipFlag.NORMAL);
        h.assertTrue(lines.size() == 1 && ((TranslatableContents) lines.get(0).getContents()).getArgs()[0].equals(ModItems.PLASMA_GRENADE.get().getDescription()), "and its tooltip names the Plasma Grenade: " + lines);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plasma_grenade")
    public void a_cells_damage_goes_to_the_grenades_and_stays_on_the_cell(GameTestHelper h) {
        TotemUpgrades.Buff damage = BspTotems.upgrade("DAMAGE");
        for (int level : new int[]{1, 7, 10}) {
            ItemStack cell = stamped(h, "DAMAGE", level), out = made(h, cell);
            h.assertTrue(PlasmaGrenadeItem.powerOf(out) == level, "a cell with Damage " + level + " makes grenades of that level, got " + PlasmaGrenadeItem.powerOf(out));
            h.assertTrue(BspPlasma.power(cell, damage) == level && BspPlasma.stored(cell) == 0, "and keeps it, its plasma gone");
        }
        h.assertTrue(!made(h, stamped(h, "SWIFTNESS", 3)).hasTag(), "another power makes plain ones");
        for (int i = 0; i < BspPlasma.containers().size(); i++) h.assertTrue(!made(h, cell(h, i)).hasTag(), "an unstamped cell or battery makes plain ones: " + i);
        // the level is the cell's as the job starts: another cell in the slot, or a restart, changes nothing
        ItemStackHandler inv = stocked(h, stamped(h, "DAMAGE", 4));
        Fabrication state = new Fabrication(), after = new Fabrication();
        h.assertTrue(Fabricating.make(GRENADES, inv, full(), state, h.getLevel(), h.getLevel().random) == null, "a batch starts");
        inv.setStackInSlot(Fabricating.EXTRA, stamped(h, "DAMAGE", 10));
        after.load(state.save());
        ItemStack out = finish(inv, after);
        h.assertTrue(PlasmaGrenadeItem.powerOf(out) == 4 && out.getCount() == 4, "four of the first cell's level, got " + out + " " + out.getTag());
        // what is no grenade gets no level
        ItemStack slug = new ItemStack(ModItems.HEAVY_SLUG.get());
        PlasmaGrenadeItem.setPower(slug, 5);
        h.assertTrue(!slug.hasTag() && PlasmaGrenadeItem.powerOf(slug) == 0, "a slug has no level");
        h.succeed();
    }

    /** The tests' own recipe, put among the server's for this one check: grenades for four iron, with no plasma. */
    @GameTest(template = EMPTY, batch = "plasma_grenade")
    public void a_job_that_takes_no_plasma_never_looks_at_the_cell(GameTestHelper h) {
        ResourceLocation id = id("test_plain_grenades");
        FabricatingRecipe recipe = new FabricatingRecipe.Serializer().fromJson(id, com.google.gson.JsonParser.parseString("{\"kind\": \"other\", \"material\": {\"tag\": \"forge:ingots/iron\", \"count\": 4}, \"result\": {\"item\": \"bsp_weapons:plasma_grenade\", \"count\": 4}}").getAsJsonObject());
        RecipeManager manager = h.getLevel().getRecipeManager();
        List<Recipe<?>> before = List.copyOf(manager.getRecipes()), more = new ArrayList<>(before);
        more.add(recipe);
        manager.replaceRecipes(more);
        try {
            ItemStackHandler inv = stocked(h, stamped(h, "DAMAGE", 5));
            inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 4));
            Fabrication state = new Fabrication();
            Component why = Fabricating.make(Job.recipe(id), inv, full(), state, h.getLevel(), h.getLevel().random);
            ItemStack out = finish(inv, state);
            h.assertTrue(why == null && out.is(ModItems.PLASMA_GRENADE.get()) && out.getCount() == 4 && !out.hasTag(), "a cell left in the slot gives them no level, got " + out + " " + out.getTag() + " " + key(why));
            h.assertTrue(BspPlasma.stored(inv.getStackInSlot(Fabricating.EXTRA)) == BATCH, "and no plasma is taken from it");
        } finally {
            manager.replaceRecipes(before);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plasma_grenade")
    public void grenades_stack_only_with_their_own_level(GameTestHelper h) {
        ItemStack cleared = stamped(h, "DAMAGE", 5);
        h.assertTrue(BspPlasma.stamp(cleared, BspTotems.upgrade("DAMAGE"), 0) && cleared.hasTag(), "a cell whose Damage was taken off again");
        ItemStack plain = made(h, cell(h, 0)), zero = made(h, cleared), five = made(h, stamped(h, "DAMAGE", 5)), six = made(h, stamped(h, "DAMAGE", 6));
        ItemStack bare = new ItemStack(ModItems.PLASMA_GRENADE.get());
        h.assertTrue(ItemHandlerHelper.canItemStacksStack(plain, bare) && ItemHandlerHelper.canItemStacksStack(zero, bare), "plain ones stack, whatever cell they came from");
        h.assertTrue(ItemHandlerHelper.canItemStacksStack(five, made(h, stamped(h, "DAMAGE", 5))), "and two batches of one level");
        h.assertTrue(!ItemHandlerHelper.canItemStacksStack(five, plain) && !ItemHandlerHelper.canItemStacksStack(five, six), "but not two levels");
        PlasmaGrenadeItem.setPower(six, 0);
        h.assertTrue(!six.hasTag(), "level 0 leaves no tag");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plasma_grenade")
    public void the_level_is_held_to_ten_and_the_damage_worked_out_from_it(GameTestHelper h) {
        h.assertTrue(PlasmaGrenadeItem.powerOf(withTag(99)) == 10 && PlasmaGrenadeItem.powerOf(withTag(Integer.MAX_VALUE)) == 10 && PlasmaGrenadeItem.powerOf(withTag(-3)) == 0, "a tag past the limits is held to them");
        ItemStack text = new ItemStack(ModItems.PLASMA_GRENADE.get());
        text.getOrCreateTag().put(PlasmaGrenadeItem.POWER, new CompoundTag());
        h.assertTrue(PlasmaGrenadeItem.powerOf(text) == 0 && PlasmaGrenadeItem.powerOf(ItemStack.EMPTY) == 0, "and one that is no number is none");
        ItemStack over = new ItemStack(ModItems.PLASMA_GRENADE.get());
        PlasmaGrenadeItem.setPower(over, 50);
        h.assertTrue(over.getTag().getInt(PlasmaGrenadeItem.POWER) == 10, "none is written past ten either");
        h.assertTrue(near(PlasmaGrenadeItem.burstDamage(0), 6) && near(PlasmaGrenadeItem.burstDamage(1), 6.3) && near(PlasmaGrenadeItem.burstDamage(10), 9), "6 plain, 5 % more a level, 9 at ten (D680, D681)");
        h.assertTrue(near(PlasmaGrenadeItem.burstDamage(99), 9) && near(PlasmaGrenadeItem.burstDamage(-9), 6), "and never past those");
        List<Component> plain = new ArrayList<>(), strong = new ArrayList<>();
        text.getItem().appendHoverText(new ItemStack(ModItems.PLASMA_GRENADE.get()), h.getLevel(), plain, TooltipFlag.NORMAL);
        text.getItem().appendHoverText(withTag(99), h.getLevel(), strong, TooltipFlag.NORMAL);
        h.assertTrue(plain.stream().noneMatch(c -> key(c).endsWith("plasma_grenade_power")), "a plain one's tooltip has no level");
        Component says = strong.stream().filter(c -> key(c).endsWith("plasma_grenade_power")).findFirst().orElse(null);
        h.assertTrue(says != null && ((TranslatableContents) says.getContents()).getArgs()[0].equals(10) && ((TranslatableContents) says.getContents()).getArgs()[1].equals(50), "a strong one's says its level and what it adds: " + strong);
        h.succeed();
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-9;
    }

    @GameTest(template = EMPTY, batch = "plasma_grenade")
    public void its_recipe_page_shows_the_engram_and_every_cell(GameTestHelper h) {
        RecipePage page = RecipePage.of(GRENADES, h.getLevel()), write = RecipePage.of(ENGRAM, h.getLevel());
        h.assertTrue(page != null && page.plasma() == BATCH && page.extras().size() == BspPlasma.containers().size() && page.engramInRoll() && page.catalysts().get(0).is(ModItems.PLASMA_GRENADE_ENGRAM.get()), "the cells in the second slot, its Engram in ROLL");
        h.assertTrue(page.outputs().size() == 1 && page.outputs().get(0).getCount() == 4 && !page.outputs().get(0).hasTag(), "and four plain grenades out");
        h.assertTrue(write != null && write.plasma() == 0 && write.extras().get(0).is(ModItems.BLANK_ENGRAM.get()) && write.outputs().get(0).is(ModItems.PLASMA_GRENADE_ENGRAM.get()), "its Engram has a page too");
        h.succeed();
    }
}
