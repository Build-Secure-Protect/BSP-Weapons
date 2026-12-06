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
        for (int i = 0; i < grid.length; i++) if (grid[i] != null) table.setItem(i, new ItemStack(grid[i]));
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
        for (String name : new String[] {"test_dummy", "range_target"}) {
            ResourceLocation recipe = new ResourceLocation(BspWeapons.MODID, name);
            Advancement unlock = h.getLevel().getServer().getAdvancements().getAdvancement(new ResourceLocation(BspWeapons.MODID, "recipes/misc/" + name));
            h.assertTrue(unlock != null, name + " has an unlock");
            h.assertTrue(unlock.getRewards().getRecipes().length == 1 && unlock.getRewards().getRecipes()[0].equals(recipe), name + "'s unlock gives its recipe");
            h.assertTrue(h.getLevel().getRecipeManager().byKey(recipe).isPresent(), "and that recipe exists");
            h.assertTrue(unlock.getCriteria().containsKey("has_item") && unlock.getCriteria().containsKey("has_the_recipe") && unlock.getRequirements().length == 1, name + " unlocks on either");
        }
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
}
