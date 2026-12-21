package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * A weapon is mended only at the Weapon Enhancer (D28): an anvil, a grindstone and the crafting grid take no pair of weapons
 * (D640), through the game's own menus and recipes; one weapon alone still goes in an anvil or a grindstone.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class WeaponPairsGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** A Tier III Laser Pistol worn by {@code damage} points. */
    private static ItemStack pistol(int damage) {
        ItemStack gun = ModItems.weapon(id("laser_pistol")).of(new WeaponSpec(id("laser_pistol"), 3, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        gun.setDamageValue(damage);
        return gun;
    }

    @GameTest(template = EMPTY, batch = "weapon_pairs")
    public void an_anvil_takes_no_pair_of_weapons_but_one_weapon_still_goes_in(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            ItemStack worn = pistol(pistol(0).getMaxDamage() / 2), other = pistol(10);
            h.assertTrue(worn.getMaxDamage() > 20 && worn.isDamageableItem(), "the pistol wears: " + worn.getMaxDamage());
            AnvilMenu anvil = new AnvilMenu(1, p.getInventory(), ContainerLevelAccess.NULL);
            p.containerMenu = anvil; // open, as a player has it
            anvil.getSlot(AnvilMenu.INPUT_SLOT).set(worn.copy());
            anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(other.copy());
            h.assertTrue(anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem().isEmpty(), "two pistols make nothing: never mended there (D640): " + anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem());
            // a pair put in after a result stood: that result goes, with its cost, so it is never taken for the pair
            anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.MENDING, 1)));
            h.assertTrue(!anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem().isEmpty() && anvil.getCost() > 0, "the pistol and a book make a result: " + anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem());
            anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(other.copy());
            h.assertTrue(anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem().isEmpty() && anvil.getCost() == 0, "the book swapped for a second pistol: no result is left to take, and no cost: " + anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem() + ", " + anvil.getCost());
            // one weapon alone: renamed, or with an Enchanted Book
            anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(ItemStack.EMPTY);
            anvil.setItemName("Old Faithful");
            ItemStack named = anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem();
            h.assertTrue(!named.isEmpty() && named.getHoverName().getString().equals("Old Faithful") && named.getDamageValue() == worn.getDamageValue(), "one pistol is renamed, as worn as it was: " + named);
            anvil.setItemName("");
            anvil.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.UNBREAKING, 2)));
            ItemStack enchanted = anvil.getSlot(AnvilMenu.RESULT_SLOT).getItem();
            h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, enchanted) == 2 && enchanted.getDamageValue() == worn.getDamageValue(), "and takes an Enchanted Book, unmended: " + enchanted);
        } finally {
            p.discard();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "weapon_pairs")
    public void a_grindstone_takes_no_pair_of_weapons_but_grinds_one_weapons_enchantments_off(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            ItemStack worn = pistol(pistol(0).getMaxDamage() / 2), other = pistol(10);
            GrindstoneMenu grindstone = new GrindstoneMenu(1, p.getInventory(), ContainerLevelAccess.NULL);
            grindstone.getSlot(0).set(worn.copy());
            grindstone.getSlot(1).set(other.copy());
            h.assertTrue(grindstone.getSlot(2).getItem().isEmpty(), "two pistols make nothing (D640): " + grindstone.getSlot(2).getItem());
            ItemStack same = pistol(10);
            grindstone.getSlot(0).set(same.copy());
            grindstone.getSlot(1).set(same.copy());
            h.assertTrue(grindstone.getSlot(2).getItem().isEmpty(), "nor two alike: " + grindstone.getSlot(2).getItem());
            // the grindstone's own hook refuses the pair whatever the item says of repairs, and lets one weapon through
            h.assertTrue(net.minecraftforge.common.ForgeHooks.onGrindstoneChange(worn.copy(), other.copy(), new net.minecraft.world.SimpleContainer(1), 0) == -1, "the grindstone's event is refused for a pair of weapons");
            h.assertTrue(net.minecraftforge.common.ForgeHooks.onGrindstoneChange(worn.copy(), ItemStack.EMPTY, new net.minecraft.world.SimpleContainer(1), 0) != -1, "and not for one weapon");
            // one weapon alone: its enchantments ground off, its wear as it was
            ItemStack enchanted = worn.copy();
            enchanted.enchant(Enchantments.UNBREAKING, 3);
            grindstone.getSlot(1).set(ItemStack.EMPTY);
            grindstone.getSlot(0).set(enchanted);
            ItemStack out = grindstone.getSlot(2).getItem();
            h.assertTrue(!out.isEmpty() && EnchantmentHelper.getEnchantments(out).isEmpty() && out.getDamageValue() == worn.getDamageValue(), "one pistol has its enchantments ground off, unmended: " + out);
        } finally {
            p.discard();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "weapon_pairs")
    public void the_crafting_grid_repairs_no_pair_of_weapons(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            TransientCraftingContainer grid = new TransientCraftingContainer(p.inventoryMenu, 2, 2);
            grid.setItem(0, pistol(pistol(0).getMaxDamage() / 2));
            grid.setItem(1, pistol(10));
            h.assertTrue(h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel()).isEmpty(), "two pistols in the grid make nothing: no weapon is mended there, nor stripped of its parts (D640)");
        } finally {
            p.discard();
        }
        h.succeed();
    }
}
