package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.FabricatingRecipe;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.RecipePage;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Weapon Fabricator's recipe pages and the creative tab's parts (WP-7e; D127 to D129, D133 to D135): a page for every row
 * of the catalogue and no other; a part's page runs its materials and its products in step; chips and the fixed recipes show
 * their own needs; only jobs that roll show catalysts, and only catalysts this server can make; the tab lists every part in
 * every material it can be made of. The viewer's own drawing can only be seen in a client.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class RecipePageGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    @GameTest(template = EMPTY, batch = "recipe_pages")
    public void every_row_of_the_catalogue_has_a_page_and_nothing_else_does(GameTestHelper h) {
        Level level = h.getLevel();
        List<Job> catalogue = Fabricating.catalogue(level);
        List<RecipePage> pages = RecipePage.all(level);
        h.assertTrue(pages.size() == catalogue.size(), "one page a row: " + catalogue.size() + " rows, " + pages.size() + " pages");
        Set<ResourceLocation> uids = new HashSet<>();
        for (int i = 0; i < pages.size(); i++) {
            RecipePage p = pages.get(i);
            h.assertTrue(p.job().equals(catalogue.get(i)), "page " + i + " is row " + i + ": " + p.job() + " against " + catalogue.get(i));
            h.assertTrue(!p.materials().isEmpty() && !p.outputs().isEmpty(), p.job() + " shows something to put in and something that comes out");
            h.assertTrue(p.charge() == Fabricating.cost(p.job(), level) && p.ticks() == Fabricating.ticks(), p.job() + " shows the machine's own charge and time");
            h.assertTrue(uids.add(p.uid()), p.job() + " has a name of its own, " + p.uid());
            for (ItemStack s : p.materials()) h.assertTrue(!s.isEmpty(), p.job() + " shows no empty material");
            for (ItemStack s : p.outputs()) h.assertTrue(!s.isEmpty(), p.job() + " shows no empty product");
        }
        for (int tier = 1; tier <= 5; tier++) {
            FabricatingRecipe r = Fabricating.recipe(level, id("weapon_core_" + tier));
            Job job = Job.recipe(r.id());
            h.assertTrue(pages.stream().anyMatch(p -> p.job().equals(job)) == r.obtainable(), "Core " + tier + " has a page exactly when its items exist here (D129)");
        }
        h.assertTrue(RecipePage.of(Job.part(id("nothing")), level) == null && RecipePage.of(Job.chip(id("nothing")), level) == null && RecipePage.of(Job.recipe(id("nothing")), level) == null,
                "a job that names nothing has no page");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "recipe_pages")
    public void a_parts_page_runs_its_materials_and_products_in_step(GameTestHelper h) {
        Level level = h.getLevel();
        for (String[] t : ModItems.PART_TYPES) {
            PartType type = WeaponData.partType(id(t[0]));
            RecipePage p = RecipePage.of(Job.part(type.id()), level);
            h.assertTrue(p != null && p.inStep(), t[0] + " has a page that runs in step");
            h.assertTrue(p.materials().size() == p.outputs().size(), t[0] + ": as many products as materials, " + p.materials().size() + " and " + p.outputs().size());
            Set<ResourceLocation> seen = new HashSet<>();
            for (int i = 0; i < p.materials().size(); i++) {
                ItemStack in = p.materials().get(i), out = p.outputs().get(i);
                WeaponMaterial m = Fabricating.materialOf(in);
                h.assertTrue(m != null && m.allows(type.kind()), t[0] + " entry " + i + ": " + in + " is a material its kind allows");
                h.assertTrue(in.getCount() == type.cost(), t[0] + " entry " + i + ": " + type.cost() + " of the material, got " + in.getCount());
                h.assertTrue(out.getItem() == ModItems.part(type.id()) && PartItem.materialOf(out).equals(m.id()), t[0] + " entry " + i + ": the product is made of " + m.id() + ", got " + PartItem.materialOf(out));
                h.assertTrue(PartItem.rarityOf(out) == Rarity.NORMAL, t[0] + " entry " + i + ": the product is shown at a Normal roll (D135)");
                seen.add(m.id());
            }
            List<WeaponMaterial> allowed = Fabricating.materialsFor(type.kind());
            h.assertTrue(seen.size() == allowed.size(), t[0] + ": every material its kind takes is shown, " + allowed.size() + " allowed, " + seen.size() + " shown");
            h.assertTrue(p.extras().isEmpty() != type.kind().turret(), t[0] + " takes something in the second slot only if it is a turret's");
            h.assertTrue(p.charge() == WeaponsConfig.PART_CHARGE.get(), t[0] + " shows the part charge");
        }
        RecipePage barrel = RecipePage.of(Job.part(id("focused_barrel")), level);
        h.assertTrue(barrel.materials().stream().anyMatch(s -> s.is(Items.IRON_INGOT) && s.getCount() == 3), "a Focused Barrel's page shows three iron ingots");
        h.assertTrue(barrel.materials().stream().noneMatch(s -> s.is(Items.DIAMOND)), "a barrel's page shows no gem (D35)");
        RecipePage sight = RecipePage.of(Job.part(id("iron_sight")), level);
        h.assertTrue(sight.materials().stream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 1), "an optic's page shows one diamond");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "recipe_pages")
    public void chips_and_fixed_recipes_show_their_own_needs_and_only_rolling_jobs_show_catalysts(GameTestHelper h) {
        Level level = h.getLevel();
        List<ItemStack> catalysts = RecipePage.rollCatalysts(level);
        h.assertTrue(catalysts.size() >= 3, "the Lapis, Magnatite and Illyrium Catalysts can be made here, got " + catalysts.size());
        for (ItemStack c : catalysts) h.assertTrue(c.getItem() instanceof CatalystItem, c + " is a catalyst");
        boolean allthemodium = Need.ofTag("forge:ingots/allthemodium", 1).obtainable();
        h.assertTrue(catalysts.stream().anyMatch(c -> c.is(ModItems.CATALYST_ITEMS.get(3).get())) == allthemodium, "the Allthemodium Catalyst is shown exactly when it can be made here");

        RecipePage piercing = RecipePage.of(Job.chip(id("piercing")), level);
        h.assertTrue(piercing != null && !piercing.inStep(), "the Piercing Chip has a page");
        h.assertTrue(piercing.materials().stream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 1), "it shows one diamond");
        h.assertTrue(piercing.extras().stream().anyMatch(s -> s.is(Items.REDSTONE) && s.getCount() == 2), "and two redstone dust");
        h.assertTrue(piercing.outputs().size() == 1 && piercing.outputs().get(0).getItem() instanceof AugmentChipItem
                && id("piercing").toString().equals(piercing.outputs().get(0).getTag().getString(AugmentChipItem.AUGMENT)), "and makes one Piercing Chip");
        h.assertTrue(piercing.catalysts().size() == catalysts.size() && piercing.charge() == WeaponsConfig.CHIP_CHARGE.get(), "a chip's page shows the catalysts and the chip charge");
        h.assertTrue(RecipePage.of(Job.part(id("scope")), level).catalysts().size() == catalysts.size(), "a part's page shows the catalysts");

        RecipePage core3 = RecipePage.of(Job.recipe(id("weapon_core_3")), level);
        h.assertTrue(core3 != null && core3.outputs().size() == 1 && core3.outputs().get(0).getItem() instanceof CoreItem && CoreItem.tierOf(core3.outputs().get(0)) == 3, "Core III's page makes a Tier III Core");
        h.assertTrue(core3.materials().stream().allMatch(s -> s.getCount() == 4) && core3.extras().stream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 1), "from four Magnatite and a diamond");
        h.assertTrue(core3.catalysts().isEmpty(), "a Core's page shows no catalyst (D121, D128)");
        RecipePage engram = RecipePage.of(Job.recipe(id("laser_pistol_engram")), level);
        h.assertTrue(engram.extras().size() == 1 && engram.extras().get(0).is(ModItems.BLANK_ENGRAM.get()) && engram.outputs().get(0).is(ModItems.ENGRAMS.get(0).get()) && engram.catalysts().isEmpty(),
                "the engram's page takes a Blank Engram and shows no catalyst");
        RecipePage round = RecipePage.of(Job.recipe(id("energy_round")), level);
        h.assertTrue(round.outputs().get(0).is(ModItems.ENERGY_ROUND.get()) && round.outputs().get(0).getCount() == 8 && round.catalysts().isEmpty(), "the round's page makes eight and shows no catalyst");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "recipe_pages")
    public void the_creative_tab_lists_every_part_in_every_material_it_can_be_made_of(GameTestHelper h) {
        List<ItemStack> parts = ModItems.tabParts();
        int expected = 0;
        for (RegistryObject<PartItem> p : ModItems.PARTS) expected += Fabricating.materialsFor(p.get().kind()).size();
        h.assertTrue(parts.size() == expected && expected > ModItems.PARTS.size(), "one entry a part and material: expected " + expected + ", got " + parts.size());
        Set<String> seen = new HashSet<>();
        for (ItemStack s : parts) {
            h.assertTrue(s.getItem() instanceof PartItem, s + " is a part");
            PartItem item = (PartItem) s.getItem();
            WeaponMaterial m = WeaponData.material(PartItem.materialOf(s));
            h.assertTrue(m != null && m.allows(item.kind()), item.typeId() + " in " + PartItem.materialOf(s) + " is a part the machine can make");
            h.assertTrue(PartItem.rarityOf(s) == Rarity.NORMAL, "listed parts carry a Normal roll (D135)");
            h.assertTrue(seen.add(item.typeId() + "|" + m.id()), item.typeId() + " in " + m.id() + " is listed once");
        }
        h.assertTrue(seen.contains(id("focused_barrel") + "|" + id("iron")) && seen.contains(id("focused_barrel") + "|" + id("tetrium")), "a Focused Barrel is listed in iron and in Tetrium");
        h.assertTrue(seen.contains(id("scope") + "|" + id("diamond")) && !seen.contains(id("focused_barrel") + "|" + id("diamond")), "a Scope is listed in diamond and a barrel is not (D35)");
        int lastBarrel = -1, firstOptic = parts.size();
        for (int i = 0; i < parts.size(); i++) {
            PartKind kind = ((PartItem) parts.get(i).getItem()).kind();
            if (kind == PartKind.BARREL) lastBarrel = i;
            if (kind == PartKind.OPTIC && i < firstOptic) firstOptic = i;
        }
        h.assertTrue(lastBarrel < firstOptic, "the tab keeps the part types' order: barrels before optics");
        h.succeed();
    }
}
