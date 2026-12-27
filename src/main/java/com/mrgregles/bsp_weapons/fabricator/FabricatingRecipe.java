package com.mrgregles.bsp_weapons.fabricator;

import com.google.gson.JsonObject;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.registry.ModRecipes;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * A fixed product of the Weapon Fabricator (D112): an engram, a Weapon Core, a catalyst or rounds. Read from
 * {@code data/<namespace>/recipes/} as recipe type {@code bsp_weapons:fabricating}, so datapacks, KubeJS, CraftTweaker
 * and JEI see it like any machine's recipe. {@code kind} names the charge the job draws (D114): {@code engram},
 * {@code core} (per tier of the Core made), {@code catalyst}, {@code round}, or anything else for the plain charge.
 * {@code material} goes in the machine's MATERIAL slot and {@code extra}, if any, in its second slot (D113). {@code engram},
 * if any, is an item id that must sit in the catalyst slot while the job runs and is never used up (D477). {@code plasma}, if
 * any, is how many mB of BSP-Core's Wave Plasma the job takes from the Power Cell or Plasma Battery in the second slot, which
 * stays there (D667, D669); such a recipe has no {@code extra}. Parts and chips are not recipes: they come from the part-type and augment data.
 */
public record FabricatingRecipe(ResourceLocation id, String kind, Need material, @Nullable Need extra, ItemStack result, @Nullable ResourceLocation engram, int plasma) implements Recipe<Container> {
    public static final String ENGRAM = "engram", CORE = "core", CATALYST = "catalyst", ROUND = "round";
    public static final int MAX_PLASMA = 10_000_000;

    public FabricatingRecipe {
        if (plasma < 0 || plasma > MAX_PLASMA) throw new IllegalArgumentException(id + ": plasma must be 0 to " + MAX_PLASMA + " mB, not " + plasma);
        if (plasma > 0 && extra != null) throw new IllegalArgumentException(id + ": plasma comes from a cell in the second slot, so a recipe has plasma or an extra, not both");
    }

    /** Whether this server has the items the recipe asks for and makes (D122), its Engram and a cell or battery that holds its plasma included. */
    public boolean obtainable() {
        return material.obtainable() && (extra == null || extra.obtainable()) && !result.isEmpty() && (engram == null || engramItem() != null) && (plasma == 0 || BspCore.canHold(plasma));
    }

    /** The item that must sit in the catalyst slot for this job, or null when the job asks for none or names an item this server lacks. */
    @Nullable
    public Item engramItem() {
        if (engram == null) return null;
        Item item = ForgeRegistries.ITEMS.getValue(engram);
        return item == null || item == Items.AIR ? null : item;
    }

    /** The container's MATERIAL slot holds enough material, its second slot enough of the extra or the plasma and its catalyst slot the Engram, where the recipe asks for them. */
    @Override
    public boolean matches(Container container, Level level) {
        if (!material.satisfiedBy(container.getItem(Fabricating.MATERIAL))) return false;
        if (engram != null && (engramItem() == null || !container.getItem(Fabricating.ROLL).is(engramItem()))) return false;
        if (plasma > 0) return BspCore.canDrain(container.getItem(Fabricating.EXTRA), plasma);
        return extra == null || extra.satisfiedBy(container.getItem(Fabricating.EXTRA));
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
        list.add(material.ingredient());
        if (extra != null) list.add(extra.ingredient());
        if (plasma > 0) list.add(Ingredient.of(BspCore.plasmaHolders(plasma).stream()));
        if (engramItem() != null) list.add(Ingredient.of(engramItem()));
        return list;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.FABRICATING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.FABRICATING.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static final class Serializer implements RecipeSerializer<FabricatingRecipe> {
        @Override
        public FabricatingRecipe fromJson(ResourceLocation id, JsonObject json) {
            String kind = GsonHelper.getAsString(json, "kind");
            if (!kind.matches("[a-z_]{1,32}")) throw new IllegalArgumentException(id + ": kind must be a short lower-case word, not '" + kind + "'");
            Need material = Need.fromJson(GsonHelper.getAsJsonObject(json, "material"));
            Need extra = json.has("extra") ? Need.fromJson(GsonHelper.getAsJsonObject(json, "extra")) : null;
            ItemStack result = ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result"));
            if (result.isEmpty()) throw new IllegalArgumentException(id + ": the result is empty");
            ResourceLocation engram = json.has("engram") ? new ResourceLocation(GsonHelper.getAsString(json, "engram")) : null;
            return new FabricatingRecipe(id, kind, material, extra, result, engram, GsonHelper.getAsInt(json, "plasma", 0));
        }

        @Override
        public FabricatingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            String kind = buf.readUtf(32);
            Need material = Need.read(buf);
            Need extra = buf.readBoolean() ? Need.read(buf) : null;
            ItemStack result = buf.readItem();
            ResourceLocation engram = buf.readBoolean() ? buf.readResourceLocation() : null;
            return new FabricatingRecipe(id, kind, material, extra, result, engram, buf.readVarInt());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, FabricatingRecipe recipe) {
            buf.writeUtf(recipe.kind, 32);
            recipe.material.write(buf);
            buf.writeBoolean(recipe.extra != null);
            if (recipe.extra != null) recipe.extra.write(buf);
            buf.writeItem(recipe.result);
            buf.writeBoolean(recipe.engram != null);
            if (recipe.engram != null) buf.writeResourceLocation(recipe.engram);
            buf.writeVarInt(recipe.plasma);
        }
    }
}
