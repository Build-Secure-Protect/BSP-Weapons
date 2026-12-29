package com.mrgregles.bsp_weapons.fabricator;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.parts.Augment;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModRecipes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One job of the Weapon Fabricator laid out for a recipe viewer (D106, D127 to D129, D134, D135): what may sit in MATERIAL,
 * in the second slot and in ROLL, and what comes out, with the job's charge and time. One page per row of the catalogue,
 * so a job this server cannot make has no page (D122, D129). A part's page lists every item of every material its kind
 * allows, and {@code outputs} holds the part in that same material at the same index, at a Normal roll, so a viewer can
 * cycle the two in step and pin both to one material; every other page has one output. {@code catalysts} holds the job's
 * Engram where the job needs one in the catalyst slot (D477), and is otherwise empty for a
 * job that rolls nothing (D121, D128). {@code plasma} is the mB a job takes from the cell or battery in the second slot, which
 * {@code extras} then lists, each full (D667); 0 for none. Built from the synced data alone, with no screen or viewer class.
 */
public record RecipePage(Job job, List<ItemStack> materials, List<ItemStack> extras, List<ItemStack> catalysts, List<ItemStack> outputs, int charge, int ticks, int plasma) {

    public RecipePage {
        materials = List.copyOf(materials);
        extras = List.copyOf(extras);
        catalysts = List.copyOf(catalysts);
        outputs = List.copyOf(outputs);
    }

    /** Whether what the page shows in ROLL is the job's Engram, kept, rather than catalysts that would be spent on a roll (D477). */
    public boolean engramInRoll() {
        return !catalysts.isEmpty() && catalysts.get(0).getItem() instanceof com.mrgregles.bsp_weapons.item.FabricatorEngramItem;
    }

    /** Whether MATERIAL and OUT run in step: entry n of one belongs with entry n of the other (a part's page). */
    public boolean inStep() {
        return job.kind() == Job.Kind.PART;
    }

    /** A name for the page that no other page shares: {@code bsp_weapons:fabricating/part/bsp_weapons/focused_barrel}. */
    public ResourceLocation uid() {
        return new ResourceLocation(BspWeapons.MODID, "fabricating/" + job.kind().name().toLowerCase(Locale.ROOT) + "/" + job.id().getNamespace() + "/" + job.id().getPath());
    }

    /** A page for every job in the catalogue, in catalogue order. */
    public static List<RecipePage> all(Level level) {
        List<ItemStack> catalysts = rollCatalysts(level);
        List<RecipePage> pages = new ArrayList<>();
        for (Job job : Fabricating.catalogue(level)) {
            RecipePage page = of(job, level, catalysts);
            if (page != null) pages.add(page);
        }
        return pages;
    }

    /** The page of one job, or null when the job names nothing this server knows or has nothing to be made from. */
    @Nullable
    public static RecipePage of(Job job, Level level) {
        return of(job, level, rollCatalysts(level));
    }

    @Nullable
    private static RecipePage of(Job job, Level level, List<ItemStack> catalysts) {
        List<ItemStack> materials = new ArrayList<>(), extras = new ArrayList<>(), outputs = new ArrayList<>(), roll = job.rolls() ? catalysts : List.of();
        switch (job.kind()) {
            case PART -> {
                PartType type = WeaponData.partType(job.id());
                PartItem item = ModItems.part(job.id());
                if (type == null || item == null) return null;
                for (WeaponMaterial m : Fabricating.materialsFor(type.kind())) {
                    for (ItemStack stack : new Need(m.tag(), true, type.cost()).stacks()) {
                        materials.add(stack);
                        outputs.add(item.of(m.id(), Rarity.NORMAL));
                    }
                }
                if (type.extra() != null) extras.addAll(type.extra().stacks());
            }
            case CHIP -> {
                Augment a = WeaponData.augment(job.id());
                if (a == null || a.ingredients().isEmpty()) return null;
                materials.addAll(a.ingredients().get(0).stacks());
                if (a.ingredients().size() > 1) extras.addAll(a.ingredients().get(1).stacks());
                outputs.add(ModItems.AUGMENT_CHIP.get().of(a.id(), Rarity.NORMAL));
            }
            default -> {
                FabricatingRecipe r = Fabricating.recipe(level, job.id());
                if (r == null) return null;
                materials.addAll(r.material().stacks());
                if (r.extra() != null) extras.addAll(r.extra().stacks());
                if (r.plasma() > 0) extras.addAll(com.mrgregles.bsp_weapons.compat.BspCore.plasmaHolders(r.plasma()));
                outputs.add(r.result().copy());
                if (r.engramItem() != null) roll = List.of(new ItemStack(r.engramItem()));   // D477: the job's Engram sits where a catalyst would
            }
        }
        if (materials.isEmpty() || outputs.isEmpty()) return null;
        return new RecipePage(job, materials, extras, roll, outputs, Fabricating.cost(job, level), Fabricating.ticks(), Fabricating.plasmaNeed(job, level));
    }

    /** The catalysts a player on this server can come by: those a listed job makes, in the items' order. */
    public static List<ItemStack> rollCatalysts(Level level) {
        List<FabricatingRecipe> recipes = level.getRecipeManager().getAllRecipesFor(ModRecipes.FABRICATING.get());
        List<ItemStack> out = new ArrayList<>();
        for (RegistryObject<CatalystItem> c : ModItems.CATALYST_ITEMS) {
            for (FabricatingRecipe r : recipes) {
                if (r.obtainable() && r.result().is(c.get())) {
                    out.add(new ItemStack(c.get()));
                    break;
                }
            }
        }
        return out;
    }
}
