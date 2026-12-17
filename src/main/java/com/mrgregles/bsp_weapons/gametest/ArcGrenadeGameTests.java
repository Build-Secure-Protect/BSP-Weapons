package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.FabricatingRecipe;
import com.mrgregles.bsp_weapons.fabricator.Fabrication;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.RecipePage;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.FabricatorEngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * WP-12a, the Arc Grenade and its Engram (D449, D452, D460, D477, D478): the grenade stacks to four and is made four at a time
 * from four Charged Magnatite and four redstone, only with its Engram in the Fabricator's catalyst slot, which is never used up and
 * never spent on a part's roll; pipes may put the Engram in and never take it out; the Engram is written from a Blank Engram and
 * four Charged Magnatite and does not fit the Assembler; the recipe page shows it in ROLL.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ArcGrenadeGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static String key(Component c) {
        return c == null ? "null" : c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static ItemStack charged(GameTestHelper h, int count) {
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "charged_magnatite_ingot"));
        if (item == null || item == Items.AIR) h.fail("bsp_core:charged_magnatite_ingot is not registered in the test run");
        return new ItemStack(item, count);
    }

    private static ItemStack engram() {
        return new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get());
    }

    private static ItemStack finish(GameTestHelper h, ItemStackHandler inv, Fabrication state) {
        for (int i = 1; i < Fabricating.ticks(); i++) h.assertTrue(!Fabricating.tick(state, inv), "nothing reaches OUT before the time is up");
        h.assertTrue(Fabricating.tick(state, inv), "the product reaches OUT when the time is up");
        return inv.getStackInSlot(Fabricating.OUT);
    }

    @GameTest(template = EMPTY, batch = "arc_grenade")
    public void the_grenade_stacks_to_four_and_its_engram_fits_roll_alone(GameTestHelper h) {
        ItemStack grenade = new ItemStack(ModItems.ARC_GRENADE.get()), e = engram();
        h.assertTrue(grenade.getMaxStackSize() == 4, "four Arc Grenades to a slot (D452), got " + grenade.getMaxStackSize());
        h.assertTrue(e.getMaxStackSize() == 1 && e.getItem() instanceof FabricatorEngramItem && !(e.getItem() instanceof EngramItem), "its Engram is one to a slot and names no weapon class");
        h.assertTrue(Fabricating.fits(Fabricating.ROLL, e), "the Engram goes in the Fabricator's catalyst slot (D477)");
        h.assertTrue(!Fabricating.fits(Fabricating.MATERIAL, e) && !Fabricating.fits(Fabricating.EXTRA, e) && !Fabricating.fits(Fabricating.OUT, e), "and in no other slot of the Fabricator");
        h.assertTrue(!Assembly.fits(Assembly.ENGRAM, e), "nor in the Assembler's engram slot");
        h.assertTrue(!Fabricating.fits(Fabricating.ROLL, grenade) && !Fabricating.fits(Fabricating.ROLL, new ItemStack(ModItems.ENGRAMS.get(0).get())), "ROLL takes no grenade and no weapon's Engram");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "arc_grenade")
    public void the_two_recipes_load_and_sit_on_their_tabs(GameTestHelper h) {
        Level level = h.getLevel();
        FabricatingRecipe job = Fabricating.recipe(level, id("arc_grenade")), write = Fabricating.recipe(level, id("arc_grenade_engram"));
        h.assertTrue(job != null && write != null, "both recipes load");
        h.assertTrue(Need.ofTag("forge:ingots/charged_magnatite", 4).equals(job.material()) && Need.ofTag("forge:dusts/redstone", 4).equals(job.extra()), "four Charged Magnatite and four redstone (D460), got " + job.material() + " and " + job.extra());
        h.assertTrue(job.result().is(ModItems.ARC_GRENADE.get()) && job.result().getCount() == 4, "make four Arc Grenades, got " + job.result());
        h.assertTrue(job.engramItem() == ModItems.ARC_GRENADE_ENGRAM.get() && job.obtainable(), "with the grenade's Engram in ROLL; the job is one this server can make");
        h.assertTrue(job.getIngredients().size() == 3, "a recipe viewer sees the material, the extra and the Engram");
        h.assertTrue(write.kind().equals(FabricatingRecipe.ENGRAM) && Need.ofTag("forge:ingots/charged_magnatite", 4).equals(write.material()) && Need.ofItem("bsp_weapons:blank_engram", 1).equals(write.extra())
                && write.result().is(ModItems.ARC_GRENADE_ENGRAM.get()) && write.engram() == null, "its Engram is written from a Blank Engram and four Charged Magnatite (D478)");
        h.assertTrue(Fabricating.catalogue(level, Job.Tab.MORE).contains(Job.recipe(id("arc_grenade"))) && Fabricating.catalogue(level, Job.Tab.ENGRAM).contains(Job.recipe(id("arc_grenade_engram"))), "the grenade sits on MORE, its Engram on ENGRAM");
        h.assertTrue(Fabricating.engramNeed(Job.recipe(id("arc_grenade")), level) == ModItems.ARC_GRENADE_ENGRAM.get() && Fabricating.engramNeed(Job.recipe(id("energy_round")), level) == null
                && Fabricating.engramNeed(Job.part(id("focused_barrel")), level) == null, "only the grenade's job asks for an Engram");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "arc_grenade")
    public void no_engram_no_grenades_and_the_engram_is_never_used_up(GameTestHelper h) {
        Level level = h.getLevel();
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        MachineEnergy energy = new MachineEnergy(20000, 1000, 20000);
        Fabrication state = new Fabrication();
        Job grenades = Job.recipe(id("arc_grenade"));
        inv.setStackInSlot(Fabricating.MATERIAL, charged(h, 8));
        inv.setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.REDSTONE, 8));
        h.assertTrue(key(Fabricating.cannotMake(grenades, inv, energy, state, level)).equals("fabricate." + BspWeapons.MODID + ".need_engram"), "with ROLL empty the job is refused for want of its Engram");
        inv.setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get()));
        h.assertTrue(key(Fabricating.make(grenades, inv, energy, state, level, level.random)).equals("fabricate." + BspWeapons.MODID + ".need_engram") && !state.working(), "a catalyst is no Engram");
        h.assertTrue(inv.getStackInSlot(Fabricating.MATERIAL).getCount() == 8 && inv.getStackInSlot(Fabricating.EXTRA).getCount() == 8, "the refused job spent nothing");
        FabricatingRecipe recipe = Fabricating.recipe(level, grenades.id());
        h.assertTrue(!recipe.matches(new RecipeWrapper(inv), level), "the recipe does not match without the Engram");
        inv.setStackInSlot(Fabricating.ROLL, engram());
        h.assertTrue(recipe.matches(new RecipeWrapper(inv), level), "and does with it");
        for (int run = 1; run <= 2; run++) {
            int charge = energy.getEnergyStored();
            Component why = Fabricating.make(grenades, inv, energy, state, level, level.random);
            if (why != null) h.fail("run " + run + " refused: " + why.getString());
            h.assertTrue(energy.getEnergyStored() == charge - com.mrgregles.bsp_weapons.WeaponsConfig.OTHER_CHARGE.get() && Fabricating.cost(grenades, level) == com.mrgregles.bsp_weapons.WeaponsConfig.OTHER_CHARGE.get(), "a batch draws the config's plain charge (1,000 FE by default)");
            ItemStack made = finish(h, inv, state);
            h.assertTrue(made.is(ModItems.ARC_GRENADE.get()) && made.getCount() == 4, "run " + run + ": four Arc Grenades, got " + made);
            h.assertTrue(inv.getStackInSlot(Fabricating.ROLL).is(ModItems.ARC_GRENADE_ENGRAM.get()) && inv.getStackInSlot(Fabricating.ROLL).getCount() == 1, "run " + run + ": the Engram is still in ROLL (D477)");
            inv.setStackInSlot(Fabricating.OUT, ItemStack.EMPTY);
        }
        h.assertTrue(inv.getStackInSlot(Fabricating.MATERIAL).isEmpty() && inv.getStackInSlot(Fabricating.EXTRA).isEmpty(), "each run spent four of each");
        h.assertTrue(key(Fabricating.cannotMake(grenades, inv, energy, state, level)).equals("fabricate." + BspWeapons.MODID + ".need_material"), "with the Engram in and nothing else the job asks for its material");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "arc_grenade")
    public void the_engram_is_written_from_a_blank_and_never_spent_on_a_parts_roll(GameTestHelper h) {
        Level level = h.getLevel();
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        MachineEnergy energy = new MachineEnergy(20000, 1000, 20000);
        Fabrication state = new Fabrication();
        inv.setStackInSlot(Fabricating.MATERIAL, charged(h, 4));
        inv.setStackInSlot(Fabricating.EXTRA, new ItemStack(ModItems.BLANK_ENGRAM.get()));
        Component why = Fabricating.make(Job.recipe(id("arc_grenade_engram")), inv, energy, state, level, level.random);
        if (why != null) h.fail("writing the Engram refused: " + why.getString());
        ItemStack written = finish(h, inv, state);
        h.assertTrue(written.is(ModItems.ARC_GRENADE_ENGRAM.get()) && written.getCount() == 1, "an Arc Grenade Engram came out, got " + written);
        h.assertTrue(inv.getStackInSlot(Fabricating.MATERIAL).isEmpty() && inv.getStackInSlot(Fabricating.EXTRA).isEmpty(), "for four Charged Magnatite and the Blank Engram");
        // left in ROLL under a part's job, it is no catalyst: the part comes out Normal and the Engram stays
        inv.setStackInSlot(Fabricating.OUT, ItemStack.EMPTY);
        inv.setStackInSlot(Fabricating.ROLL, written.copy());
        inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 3));
        why = Fabricating.make(Job.part(id("focused_barrel")), inv, energy, state, level, level.random);
        if (why != null) h.fail("the barrel refused: " + why.getString());
        ItemStack barrel = finish(h, inv, state);
        h.assertTrue(barrel.getItem() instanceof PartItem && PartItem.rarityOf(barrel) == Rarity.NORMAL, "the barrel is Normal, got " + barrel.getTag());
        h.assertTrue(inv.getStackInSlot(Fabricating.ROLL).is(ModItems.ARC_GRENADE_ENGRAM.get()), "and the Engram is not spent on its roll");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "arc_grenade")
    public void a_pipe_puts_the_engram_in_and_never_takes_it_out(GameTestHelper h) {
        BlockPos tower = new BlockPos(5, 2, 5);
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(tower), Direction.SOUTH);
        WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(tower);
        if (be == null) h.fail("no Fabricator at " + tower);
        IItemHandler west = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElse(null), below = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.DOWN).orElse(null);
        h.assertTrue(west != null && below != null, "the Fabricator offers its slots to pipes");
        h.assertTrue(west.insertItem(Fabricating.ROLL, engram(), false).isEmpty() && be.items().getStackInSlot(Fabricating.ROLL).is(ModItems.ARC_GRENADE_ENGRAM.get()), "a side pipe puts the Engram in ROLL");
        h.assertTrue(west.extractItem(Fabricating.ROLL, 1, false).isEmpty() && below.extractItem(Fabricating.ROLL, 1, false).isEmpty(), "no pipe takes it back out");
        h.assertTrue(be.items().getStackInSlot(Fabricating.ROLL).getCount() == 1, "it is still there");
        be.items().setStackInSlot(Fabricating.ROLL, ItemStack.EMPTY);
        h.setBlock(WeaponFabricatorBlock.companionPos(tower, Direction.SOUTH), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        h.setBlock(tower, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "arc_grenade")
    public void the_recipe_page_shows_the_engram_in_roll(GameTestHelper h) {
        Level level = h.getLevel();
        RecipePage page = RecipePage.of(Job.recipe(id("arc_grenade")), level);
        h.assertTrue(page != null, "the grenade's job has a page");
        h.assertTrue(page.catalysts().size() == 1 && page.catalysts().get(0).is(ModItems.ARC_GRENADE_ENGRAM.get()) && page.engramInRoll(), "its ROLL slot shows the Engram, kept, got " + page.catalysts());
        h.assertTrue(page.outputs().size() == 1 && page.outputs().get(0).is(ModItems.ARC_GRENADE.get()) && page.outputs().get(0).getCount() == 4 && !page.extras().isEmpty(), "and four grenades from the material and the redstone");
        RecipePage round = RecipePage.of(Job.recipe(id("energy_round")), level), barrel = RecipePage.of(Job.part(id("focused_barrel")), level);
        h.assertTrue(round != null && round.catalysts().isEmpty() && !round.engramInRoll(), "a job with no Engram and no roll shows nothing in ROLL");
        h.assertTrue(barrel != null && !barrel.engramInRoll(), "a part's ROLL shows catalysts, not an Engram");
        h.succeed();
    }
}
