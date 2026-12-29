package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.advancements.Advancement;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The crafting table's recipes for the Test Dummy and the Range Target (D306): each grid gives one of its item, the same
 * grid short of a piece or with the wrong piece gives nothing, and neither is made from a mix of the two.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class CraftingGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** What the crafting table gives for a 3×3 grid, row by row; null leaves a square empty. */
    private static ItemStack craft(GameTestHelper h, Item... grid) {
        ItemStack[] stacks = new ItemStack[grid.length];
        for (int i = 0; i < grid.length; i++) stacks[i] = grid[i] == null ? ItemStack.EMPTY : new ItemStack(grid[i]);
        return craft(h, stacks);
    }

    static ItemStack craft(GameTestHelper h, ItemStack... grid) {
        CraftingContainer table = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < grid.length; i++) table.setItem(i, grid[i].copy());
        return h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, table, h.getLevel())
                .map(r -> r.assemble(table, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }

    @GameTest(template = EMPTY, batch = "crafting")
    public void a_hay_bale_an_armour_stand_two_iron_and_redstone_make_a_test_dummy(GameTestHelper h) {
        ItemStack made = craft(h,
                null, Items.HAY_BLOCK, null,
                Items.IRON_INGOT, Items.ARMOR_STAND, Items.IRON_INGOT,
                null, Items.REDSTONE, null);
        h.assertTrue(made.is(ModItems.TEST_DUMMY.get()) && made.getCount() == 1, "the grid makes one Test Dummy, made " + made);
        h.assertTrue(craft(h,
                null, Items.HAY_BLOCK, null,
                Items.IRON_INGOT, Items.ARMOR_STAND, Items.IRON_INGOT,
                null, null, null).isEmpty(), "without the redstone it makes nothing");
        h.assertTrue(craft(h,
                null, Items.WHEAT, null,
                Items.IRON_INGOT, Items.ARMOR_STAND, Items.IRON_INGOT,
                null, Items.REDSTONE, null).isEmpty(), "wheat is no hay bale");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "crafting")
    public void a_target_three_iron_and_redstone_make_a_range_target(GameTestHelper h) {
        ItemStack made = craft(h,
                null, Items.IRON_INGOT, null,
                Items.IRON_INGOT, Items.TARGET, Items.IRON_INGOT,
                null, Items.REDSTONE, null);
        h.assertTrue(made.is(ModItems.RANGE_TARGET.get()) && made.getCount() == 1, "the grid makes one Range Target, made " + made);
        h.assertTrue(craft(h,
                null, null, null,
                Items.IRON_INGOT, Items.TARGET, Items.IRON_INGOT,
                null, Items.REDSTONE, null).isEmpty(), "without the ingot on top it makes nothing");
        h.assertTrue(craft(h,
                null, Items.IRON_INGOT, null,
                Items.IRON_INGOT, Items.HAY_BLOCK, Items.IRON_INGOT,
                null, Items.REDSTONE, null).isEmpty(), "a hay bale is no Target");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "crafting")
    public void each_recipe_is_unlocked_in_the_recipe_book_by_holding_its_main_piece(GameTestHelper h) {
        for (String name : new String[] {"test_dummy", "range_target", "weapon_fabricator", "weapon_assembler", "weapon_enhancer", "turret_assembler", "component_factory", "second_line", "speed_upgrade", "blank_engram", "faraday_warden", "damping_ring_1", "damping_ring_2", "damping_ring_3", "grounding_charm"}) {
            ResourceLocation recipe = new ResourceLocation(BspWeapons.MODID, name);
            Advancement unlock = h.getLevel().getServer().getAdvancements().getAdvancement(new ResourceLocation(BspWeapons.MODID, "recipes/misc/" + name));
            h.assertTrue(unlock != null, name + " has an unlock");
            h.assertTrue(unlock.getRewards().getRecipes().length == 1 && unlock.getRewards().getRecipes()[0].equals(recipe), name + "'s unlock gives its recipe");
            h.assertTrue(h.getLevel().getRecipeManager().byKey(recipe).isPresent(), "and that recipe exists");
            h.assertTrue(unlock.getCriteria().containsKey("has_item") && unlock.getCriteria().containsKey("has_the_recipe") && unlock.getRequirements().length == 1, name + " unlocks on either");
        }
        h.succeed();
    }

    private static ItemStack s(Item item) {
        return new ItemStack(item);
    }

    @GameTest(template = EMPTY, batch = "crafting")
    public void the_three_machines_are_made_on_the_table(GameTestHelper h) {
        Item tetriumItem = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "tetrium_ingot"));
        if (tetriumItem == null || tetriumItem == Items.AIR) h.fail("bsp_core:tetrium_ingot is not registered in the test run");
        ItemStack i = s(Items.IRON_INGOT), t = s(tetriumItem), table = s(Items.CRAFTING_TABLE), redstone = s(Items.REDSTONE_BLOCK);
        ItemStack made = craft(h, i, redstone, i, i, s(Items.PISTON), i, i, table, i);
        h.assertTrue(made.is(ModItems.WEAPON_FABRICATOR.get()) && made.getCount() == 1, "the Fabricator from the game's own materials: " + made);
        h.assertTrue(craft(h, i, redstone, i, i, s(Items.STICKY_PISTON), i, i, table, i).isEmpty(), "a sticky piston is not a piston");
        // the Assembler takes a Core of any tier, and one with no tag, which is Tier I
        for (ItemStack core : new ItemStack[] {ModItems.WEAPON_CORE.get().of(1), ModItems.WEAPON_CORE.get().of(3), s(ModItems.WEAPON_CORE.get())}) {
            made = craft(h, i, s(Items.GLASS_PANE), i, i, core, i, i, table, i);
            h.assertTrue(made.is(ModItems.WEAPON_ASSEMBLER.get()) && made.getCount() == 1, "the Assembler round a Core " + core.getTag() + ": " + made);
        }
        h.assertTrue(craft(h, i, s(Items.GLASS_PANE), i, i, redstone, i, i, table, i).isEmpty(), "and nothing without a Core");
        // the Enhancer takes a Tier II Core and Tetrium
        made = craft(h, t, s(Items.AMETHYST_SHARD), t, t, ModItems.WEAPON_CORE.get().of(2), t, t, redstone, t);
        h.assertTrue(made.is(ModItems.WEAPON_ENHANCER.get()) && made.getCount() == 1, "the Enhancer round a Tier II Core: " + made);
        h.assertTrue(craft(h, t, s(Items.AMETHYST_SHARD), t, t, ModItems.WEAPON_CORE.get().of(1), t, t, redstone, t).isEmpty(), "a Tier I Core makes no Enhancer");
        h.assertTrue(craft(h, t, s(Items.AMETHYST_SHARD), t, t, s(ModItems.WEAPON_CORE.get()), t, t, redstone, t).isEmpty(), "nor a Core with no tag");
        h.assertTrue(craft(h, i, s(Items.AMETHYST_SHARD), i, i, ModItems.WEAPON_CORE.get().of(2), i, i, redstone, i).isEmpty(), "nor iron in place of Tetrium");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "crafting")
    public void neither_recipe_is_made_from_the_other_s_grid(GameTestHelper h) {
        ItemStack made = craft(h,
                null, Items.HAY_BLOCK, null,
                Items.IRON_INGOT, Items.TARGET, Items.IRON_INGOT,
                null, Items.REDSTONE, null);
        h.assertTrue(made.isEmpty(), "a hay bale over a Target makes nothing, made " + made);
        h.succeed();
    }

    /** D415, D424: the Faraday Warden round a Tier IV Core, and each Damping Ring round its own Core with its own metal. */
    @GameTest(template = EMPTY, batch = "crafting")
    public void the_faraday_warden_and_its_three_rings_are_made_on_the_table(GameTestHelper h) {
        Item[] metal = new Item[3];
        String[] names = {"magnatite_ingot", "charged_magnatite_ingot", "illyrium_ingot"};
        for (int n = 0; n < 3; n++) {
            metal[n] = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", names[n]));
            if (metal[n] == null || metal[n] == Items.AIR) h.fail("bsp_core:" + names[n] + " is not registered in the test run");
        }
        ItemStack charged = s(metal[1]), illyrium = s(metal[2]), none = ItemStack.EMPTY;
        ItemStack made = craft(h, illyrium, charged, illyrium, charged, ModItems.WEAPON_CORE.get().of(4), charged, illyrium, charged, illyrium);
        h.assertTrue(made.is(ModItems.FARADAY_WARDEN.get()) && made.getCount() == 1, "four Illyrium, four Charged Magnatite and a Tier IV Core make one Warden: " + made);
        h.assertTrue(craft(h, illyrium, charged, illyrium, charged, ModItems.WEAPON_CORE.get().of(3), charged, illyrium, charged, illyrium).isEmpty()
                && craft(h, illyrium, charged, illyrium, charged, ModItems.WEAPON_CORE.get().of(5), charged, illyrium, charged, illyrium).isEmpty(), "a Tier III Core makes none, nor a Tier V");
        h.assertTrue(craft(h, charged, charged, charged, charged, ModItems.WEAPON_CORE.get().of(4), charged, charged, charged, charged).isEmpty(), "nor does Charged Magnatite alone");
        // D415: the Grounding Charm, the same eight ingots round a Nether Star
        made = craft(h, illyrium, charged, illyrium, charged, s(Items.NETHER_STAR), charged, illyrium, charged, illyrium);
        h.assertTrue(made.is(ModItems.GROUNDING_CHARM.get()) && made.getCount() == 1 && made.getDamageValue() == 0, "four Illyrium, four Charged Magnatite and a Nether Star make one whole Grounding Charm: " + made);
        h.assertTrue(craft(h, illyrium, charged, illyrium, charged, s(Items.DIAMOND_BLOCK), charged, illyrium, charged, illyrium).isEmpty(), "a diamond block is no Nether Star");
        int[] tier = {2, 3, 5};
        for (int n = 0; n < 3; n++) {
            ItemStack m = s(metal[n]);
            made = craft(h, none, m, none, m, ModItems.WEAPON_CORE.get().of(tier[n]), m, none, m, none);
            h.assertTrue(made.is(ModItems.DAMPING_RINGS.get(n).get()) && made.getCount() == 1, "Damping Ring " + (n + 1) + " round a Tier " + tier[n] + " Core: " + made);
            h.assertTrue(craft(h, none, m, none, m, ModItems.WEAPON_CORE.get().of(tier[n] - 1), m, none, m, none).isEmpty(), "and not round the Core a tier below");
        }
        h.assertTrue(craft(h, none, s(metal[0]), none, s(metal[0]), ModItems.WEAPON_CORE.get().of(5), s(metal[0]), none, s(metal[0]), none).isEmpty(), "Magnatite round a Tier V Core is no third ring");
        h.succeed();
    }
}
