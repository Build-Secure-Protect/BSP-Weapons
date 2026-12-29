package com.mrgregles.bsp_weapons.factory;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.registry.ModRecipes;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * What a Component Factory makes a component from: recipe type {@code bsp_weapons:component}, one or two needs and a result.
 * The factory asks for a component's recipe by its name ({@link TurretComponent#recipe}), so a datapack changes what a
 * component costs by a recipe of that name.
 */
public record ComponentRecipe(ResourceLocation id, List<Need> needs, ItemStack result) implements Recipe<Container> {
    /** The most kinds of ingredient one component takes: a line's spaces. */
    public static final int MOST = 2;

    public ComponentRecipe {
        if (needs.isEmpty() || needs.size() > MOST) throw new IllegalArgumentException(id + ": a component takes one or two kinds of ingredient, not " + needs.size());
        if (result.isEmpty() || result.getCount() > result.getMaxStackSize()) throw new IllegalArgumentException(id + ": the result must be one stack or less");
        needs = List.copyOf(needs);
    }

    /** This world's recipe for a component, or null when a datapack has taken it out. */
    @Nullable
    public static ComponentRecipe of(@Nullable Level level, @Nullable TurretComponent component) {
        return level == null || component == null ? null : level.getRecipeManager().byKey(component.recipe()).filter(ComponentRecipe.class::isInstance).map(ComponentRecipe.class::cast).orElse(null);
    }

    /** Every component this world's factories can make, in the screen's order: what the recipe pages show. */
    public static List<ComponentRecipe> all(Level level) {
        List<ComponentRecipe> out = new ArrayList<>();
        for (TurretComponent c : TurretComponent.values()) {
            ComponentRecipe r = of(level, c);
            if (r != null && r.needs.stream().allMatch(Need::obtainable)) out.add(r);
        }
        return out;
    }

    @Override
    public boolean matches(Container container, Level level) {
        for (int i = 0; i < needs.size(); i++) if (i >= container.getContainerSize() || !needs.get(i).satisfiedBy(container.getItem(i))) return false;
        return true;
    }

    @Override
    public ItemStack assemble(Container container, RegistryAccess access) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess access) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        for (Need n : needs) list.add(n.ingredient());
        return list;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.COMPONENT_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.COMPONENT.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static final class Serializer implements RecipeSerializer<ComponentRecipe> {
        @Override
        public ComponentRecipe fromJson(ResourceLocation id, JsonObject json) {
            JsonArray list = GsonHelper.getAsJsonArray(json, "ingredients");
            List<Need> needs = new ArrayList<>();
            for (JsonElement e : list) needs.add(Need.fromJson(GsonHelper.convertToJsonObject(e, "ingredient")));
            return new ComponentRecipe(id, needs, ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result")));
        }

        @Override
        public ComponentRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new ComponentRecipe(id, buf.readList(Need::read), buf.readItem());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ComponentRecipe recipe) {
            buf.writeCollection(recipe.needs, (b, n) -> n.write(b));
            buf.writeItem(recipe.result);
        }
    }
}
