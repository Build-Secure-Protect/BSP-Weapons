package com.mrgregles.bsp_weapons.compat;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.client.Text;
import com.mrgregles.bsp_weapons.client.ComponentFactoryScreen;
import com.mrgregles.bsp_weapons.client.WeaponFabricatorScreen;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.RecipePage;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity;
import com.mrgregles.bsp_weapons.factory.ComponentRecipe;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.RegistryObject;

import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The recipe pages for JEI (D106, D125 to D135), which EMI reads too. JEI finds this class by its annotation and only on a
 * client that has JEI, so nothing else in the mod names it and a pack without JEI never loads it. Two categories: the Component
 * Factory's, with a page per turret component ({@link ComponentRecipe}), and the Weapon Fabricator's, with a page per row of the machine's catalogue ({@link RecipePage}); parts, chips and Cores are told apart
 * by material, augment and tier; the three machines each carry a page saying what they do; a click on the Catalogue's
 * progress bar opens the category.
 */
@JeiPlugin
public final class Jei implements IModPlugin {
    public static final RecipeType<RecipePage> FABRICATING = RecipeType.create(BspWeapons.MODID, "fabricating", RecipePage.class);
    public static final RecipeType<ComponentRecipe> COMPONENTS = RecipeType.create(BspWeapons.MODID, "component", ComponentRecipe.class);
    private static final ResourceLocation UID = new ResourceLocation(BspWeapons.MODID, "jei");
    private static final String[] MACHINES = {"weapon_assembler", "weapon_enhancer", "weapon_fabricator"};

    private static final IIngredientSubtypeInterpreter<ItemStack> BY_MATERIAL = (stack, context) -> PartItem.materialOf(stack).toString();
    private static final IIngredientSubtypeInterpreter<ItemStack> BY_AUGMENT = (stack, context) -> {
        CompoundTag t = stack.getTag();
        return t == null ? IIngredientSubtypeInterpreter.NONE : t.getString(AugmentChipItem.AUGMENT);
    };
    private static final IIngredientSubtypeInterpreter<ItemStack> BY_TIER = (stack, context) -> String.valueOf(CoreItem.tierOf(stack));

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    /** A part is its material, a chip its augment, a Core its tier (D130): rolls and wear do not make a different item to look up. */
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        for (RegistryObject<PartItem> p : ModItems.PARTS) registration.registerSubtypeInterpreter(p.get(), BY_MATERIAL);
        registration.registerSubtypeInterpreter(ModItems.AUGMENT_CHIP.get(), BY_AUGMENT);
        registration.registerSubtypeInterpreter(ModItems.WEAPON_CORE.get(), BY_TIER);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper()), new Components(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        Level level = Minecraft.getInstance().level;
        if (level != null) registration.addRecipes(FABRICATING, RecipePage.all(level));
        if (level != null) registration.addRecipes(COMPONENTS, ComponentRecipe.all(level));
        // a component has no page of words: asked how it is made, JEI opens on its recipe
        registration.addIngredientInfo(java.util.List.of(new ItemStack(ModItems.COMPONENT_FACTORY.get()), new ItemStack(ModItems.SECOND_LINE.get()), new ItemStack(ModItems.SPEED_UPGRADE.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("component_factory"));
        registration.addIngredientInfo(ModItems.WEAPON_ASSEMBLER.get(), info(MACHINES[0]));
        registration.addIngredientInfo(ModItems.WEAPON_ENHANCER.get(), info(MACHINES[1]));
        registration.addIngredientInfo(ModItems.WEAPON_FABRICATOR.get(), info(MACHINES[2]));
        registration.addIngredientInfo(java.util.List.of(new ItemStack(ModItems.TURRET_ASSEMBLER.get()), new ItemStack(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get()), new ItemStack(ModItems.SIEGE_TURRET_ENGRAM.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("turret_assembler"));
        // the turret's base, its AI block with the cable, and its wrench (WP-18k); the finished turret is told of with its base
        registration.addIngredientInfo(java.util.List.of(new ItemStack(ModItems.TURRET_BASE.get()), ModItems.ANTI_PERSONNEL_TURRET.get().plain()), mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("turret_base"));
        // the Siege turret with its Engram and its shell (WP-21f)
        registration.addIngredientInfo(java.util.List.of(ModItems.SIEGE_TURRET.get().plain(), new ItemStack(ModItems.SIEGE_TURRET_ENGRAM.get()), new ItemStack(ModItems.SIEGE_SHELL.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("siege_turret"));
        registration.addIngredientInfo(java.util.List.of(new ItemStack(ModItems.TURRET_AI.get()), new ItemStack(ModItems.TURRET_CABLE.get())), mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("turret_ai"));
        registration.addIngredientInfo(ModItems.TURRET_WRENCH.get(), info("turret_wrench"));
        // the Turret Controller Hub with its three upgrades (WP-19e)
        registration.addIngredientInfo(java.util.List.of(new ItemStack(ModItems.TURRET_HUB.get()), new ItemStack(ModItems.WIRELESS_UPGRADE.get()), new ItemStack(ModItems.RADIUS_UPGRADE.get()), new ItemStack(ModItems.VOLLEY_UPGRADE.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("turret_hub"));
        // the two hidden turret bases with their upgrades (WP-20e)
        registration.addIngredientInfo(java.util.List.of(new ItemStack(ModItems.SMALL_HIDDEN_BASE.get()), new ItemStack(ModItems.LARGE_HIDDEN_BASE.get()), new ItemStack(ModItems.DEPLOYMENT_UPGRADE.get()), new ItemStack(ModItems.DETECTION_UPGRADE.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("hidden_base"));
        // the two alarms (WP-22d)
        registration.addIngredientInfo(java.util.List.of(new ItemStack(ModItems.ALARM_BEACON.get()), new ItemStack(ModItems.FOLD_OUT_ALARM.get())), mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("alarm"));
        registration.addIngredientInfo(java.util.List.of(new net.minecraft.world.item.ItemStack(ModItems.BLANK_JOB_CARD.get()), new net.minecraft.world.item.ItemStack(ModItems.JOB_CARD.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("job_card"));
        registration.addIngredientInfo(ModItems.TEST_DUMMY.get(), info("test_dummy"));
        registration.addIngredientInfo(ModItems.RANGE_TARGET.get(), info("range_target"));
        // the Mag Driver, the Arc Disruptor and the Siege Launcher, each with its Engram (D358): how it is carried and fired, and what its shot does
        for (int i = 0; i < ModItems.WEAPONS.length; i++) {
            if (!INFO_WEAPONS.contains(ModItems.WEAPONS[i])) continue;
            registration.addIngredientInfo(java.util.List.of(new net.minecraft.world.item.ItemStack(ModItems.WEAPON_ITEMS.get(i).get()), new net.minecraft.world.item.ItemStack(ModItems.ENGRAMS.get(i).get())),
                    mezz.jei.api.constants.VanillaTypes.ITEM_STACK, Component.translatable("jei." + BspWeapons.MODID + ".info." + ModItems.WEAPONS[i]));
        }
        // the Faraday Warden with its three Damping Rings, and the Grounding Charm
        java.util.List<net.minecraft.world.item.ItemStack> warden = new java.util.ArrayList<>();
        warden.add(new net.minecraft.world.item.ItemStack(ModItems.FARADAY_WARDEN.get()));
        for (var ring : ModItems.DAMPING_RINGS) warden.add(new net.minecraft.world.item.ItemStack(ring.get()));
        registration.addIngredientInfo(warden, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("faraday_warden"));
        registration.addIngredientInfo(ModItems.GROUNDING_CHARM.get(), info("grounding_charm"));
        // the Arc Grenade and its Engram (WP-12)
        registration.addIngredientInfo(java.util.List.of(new net.minecraft.world.item.ItemStack(ModItems.ARC_GRENADE.get()), new net.minecraft.world.item.ItemStack(ModItems.ARC_GRENADE_ENGRAM.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("arc_grenade"));
        // the Plasma Grenade and its Engram (WP-17)
        registration.addIngredientInfo(java.util.List.of(new net.minecraft.world.item.ItemStack(ModItems.PLASMA_GRENADE.get()), new net.minecraft.world.item.ItemStack(ModItems.PLASMA_GRENADE_ENGRAM.get())),
                mezz.jei.api.constants.VanillaTypes.ITEM_STACK, info("plasma_grenade"));
    }

    /** The weapon classes with a page of their own. */
    public static final java.util.List<String> INFO_WEAPONS = java.util.List.of("mag_driver", "arc_disruptor", "siege_launcher");

    private static Component info(String machine) {
        return Component.translatable("jei." + BspWeapons.MODID + ".info." + machine);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModItems.WEAPON_FABRICATOR.get()), FABRICATING);
        registration.addRecipeCatalyst(new ItemStack(ModItems.COMPONENT_FACTORY.get()), COMPONENTS);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(WeaponFabricatorScreen.class, WeaponFabricatorScreen.PROGRESS_X, WeaponFabricatorScreen.PROGRESS_Y,
                WeaponFabricatorScreen.PROGRESS_W, WeaponFabricatorScreen.PROGRESS_H, FABRICATING);
        registration.addRecipeClickArea(ComponentFactoryScreen.class, ComponentFactoryScreen.PAGES_X, ComponentFactoryScreen.PAGES_Y, ComponentFactoryScreen.PAGES_W, ComponentFactoryScreen.PAGES_H, COMPONENTS);
    }

    /**
     * The Fabricator's page (D126): the Catalogue's job panel in small on the dark board. The product's name on top; MATERIAL,
     * ROLL and the second slot in the machine's own order, each drawn only when the job uses it; a teal arrow filling over the
     * job's time; OUT; the charge and time under them.
     */
    private static final class Category implements IRecipeCategory<RecipePage> {
        private static final int W = 132, H = 52;
        private static final int PANEL = 0xFF10151C, SLOT = 0xFF0C0E12, DIM = 0xFF2A2F3A, MUTED = 0xFF9AA3B5, TEXT = 0xFFE6EBF2, TEAL = 0xFF19D3B0;
        private static final int SLOT_Y = 18, MATERIAL_X = 8, ROLL_X = 30, EXTRA_X = 52, OUT_X = 108, ARROW_X = 76, ARROW_Y = 20, ARROW_W = 20, NAME_Y = 5, PRICE_Y = 40, TEXT_X = 7, TEXT_W = W - 14;
        private final IDrawable icon;
        private final Component title = Component.translatable("block." + BspWeapons.MODID + ".weapon_fabricator");
        /** The name and price lines of the pages drawn so far, worked out once a page. */
        private final Map<RecipePage, String[]> lines = new IdentityHashMap<>();

        Category(IGuiHelper gui) {
            this.icon = gui.createDrawableItemStack(new ItemStack(ModItems.WEAPON_FABRICATOR.get()));
        }

        @Override
        public RecipeType<RecipePage> getRecipeType() {
            return FABRICATING;
        }

        @Override
        public Component getTitle() {
            return title;
        }

        @Override
        public int getWidth() {
            return W;
        }

        @Override
        public int getHeight() {
            return H;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public ResourceLocation getRegistryName(RecipePage page) {
            return page.uid();
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, RecipePage page, IFocusGroup focuses) {
            IRecipeSlotBuilder material = builder.addSlot(RecipeIngredientRole.INPUT, MATERIAL_X, SLOT_Y).addItemStacks(page.materials());
            if (!page.catalysts().isEmpty()) {
                builder.addSlot(RecipeIngredientRole.INPUT, ROLL_X, SLOT_Y).addItemStacks(page.catalysts())
                        .addRichTooltipCallback((view, tooltip) -> tooltip.add((page.engramInRoll() ? Component.translatable("jei." + BspWeapons.MODID + ".engram_kept") : Component.translatable("jei." + BspWeapons.MODID + ".roll")).withStyle(ChatFormatting.LIGHT_PURPLE)));
            }
            if (!page.extras().isEmpty()) builder.addSlot(RecipeIngredientRole.INPUT, EXTRA_X, SLOT_Y).addItemStacks(page.extras())
                    .addRichTooltipCallback((view, tooltip) -> { if (page.plasma() > 0) tooltip.add(Component.translatable("jei." + BspWeapons.MODID + ".plasma", Fabricating.mB(page.plasma())).withStyle(ChatFormatting.AQUA)); });
            IRecipeSlotBuilder out = builder.addSlot(RecipeIngredientRole.OUTPUT, OUT_X, SLOT_Y).addItemStacks(page.outputs());
            if (page.inStep() && page.materials().size() == page.outputs().size()) builder.createFocusLink(material, out);
        }

        @Override
        public void draw(RecipePage page, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
            Font font = Minecraft.getInstance().font;
            String[] text = lines.get(page);
            if (text == null) {
                if (lines.size() > 256) lines.clear();
                Level level = Minecraft.getInstance().level;
                String name = level == null ? "" : Text.cut(font, Fabricating.name(page.job(), level), TEXT_W);
                String price = Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".fabricator.price",
                        String.format(Locale.ROOT, "%,d", page.charge()), String.format(Locale.ROOT, "%.0f", page.ticks() / 20.0)), TEXT_W);
                lines.put(page, text = new String[]{name, price});
            }
            g.fill(0, 0, W, H, PANEL);
            g.fill(0, 0, W, 1, DIM);
            g.fill(0, H - 1, W, H, DIM);
            g.fill(0, 0, 1, H, DIM);
            g.fill(W - 1, 0, W, H, DIM);
            g.drawString(font, text[0], TEXT_X, NAME_Y, TEXT, false);
            slot(g, MATERIAL_X);
            if (!page.catalysts().isEmpty()) slot(g, ROLL_X);
            if (!page.extras().isEmpty()) slot(g, EXTRA_X);
            slot(g, OUT_X);
            long span = Math.max(1, page.ticks()) * 50L;
            int done = (int) ((System.currentTimeMillis() % span) * (ARROW_W + 1) / span);
            for (int x = 0; x < ARROW_W; x++) {
                int half = x < 14 ? 1 : ARROW_W - 1 - x;
                g.fill(ARROW_X + x, ARROW_Y + 6 - half, ARROW_X + x + 1, ARROW_Y + 7 + half, x < done ? TEAL : DIM);
            }
            g.drawString(font, text[1], TEXT_X, PRICE_Y, MUTED, false);
        }

        private static void slot(GuiGraphics g, int x) {
            g.fill(x - 1, SLOT_Y - 1, x + 17, SLOT_Y + 17, DIM);
            g.fill(x, SLOT_Y, x + 16, SLOT_Y + 16, SLOT);
        }
    }

    /**
     * The Component Factory's page: a component's name; its one or two ingredients; an arrow that fills in gold over a job's
     * time; the component; the charge and time with no upgrade, in the greys and gold of the machine's own screen.
     */
    private static final class Components implements IRecipeCategory<ComponentRecipe> {
        private static final int W = 132, H = 52, PANEL = 0xFF1B1C1E, EDGE = 0xFF4A4D51, SLOT = 0xFF101112, DIM = 0xFF3A3D41, MUTED = 0xFFB0B2B4, TEXT = 0xFFF0EEE9, GOLD = 0xFFD0A652;
        private static final int SLOT_Y = 18, IN_X = 8, STEP = 22, OUT_X = 108, ARROW_X = 66, ARROW_Y = 20, ARROW_W = 26, TEXT_X = 7, TEXT_W = W - 14;
        private final IDrawable icon;
        private final Component title = Component.translatable("block." + BspWeapons.MODID + ".component_factory");

        Components(IGuiHelper gui) {
            this.icon = gui.createDrawableItemStack(new ItemStack(ModItems.COMPONENT_FACTORY.get()));
        }

        @Override
        public RecipeType<ComponentRecipe> getRecipeType() {
            return COMPONENTS;
        }

        @Override
        public Component getTitle() {
            return title;
        }

        @Override
        public int getWidth() {
            return W;
        }

        @Override
        public int getHeight() {
            return H;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public ResourceLocation getRegistryName(ComponentRecipe recipe) {
            return recipe.id();
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, ComponentRecipe recipe, IFocusGroup focuses) {
            for (int i = 0; i < recipe.needs().size(); i++) builder.addSlot(RecipeIngredientRole.INPUT, IN_X + i * STEP, SLOT_Y).addItemStacks(recipe.needs().get(i).stacks());
            builder.addSlot(RecipeIngredientRole.OUTPUT, OUT_X, SLOT_Y).addItemStack(recipe.result().copy());
        }

        @Override
        public void draw(ComponentRecipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
            Font font = Minecraft.getInstance().font;
            g.fill(0, 0, W, H, EDGE);
            g.fill(1, 1, W - 1, H - 1, PANEL);
            g.fill(1, 1, W - 1, 2, GOLD);
            g.drawString(font, Text.cut(font, recipe.result().getHoverName(), TEXT_W), TEXT_X, 6, TEXT, false);
            for (int i = 0; i < recipe.needs().size(); i++) slot(g, IN_X + i * STEP);
            slot(g, OUT_X);
            int ticks = Math.max(1, ComponentFactoryBlockEntity.jobTicks(0));
            long span = ticks * 50L;
            int done = (int) ((System.currentTimeMillis() % span) * (ARROW_W + 1) / span);
            for (int x = 0; x < ARROW_W; x++) {
                int half = x < ARROW_W - 6 ? 1 : ARROW_W - 1 - x;
                g.fill(ARROW_X + x, ARROW_Y + 6 - half, ARROW_X + x + 1, ARROW_Y + 7 + half, x < done ? GOLD : DIM);
            }
            g.drawString(font, Text.cut(font, Component.translatable("gui." + BspWeapons.MODID + ".fabricator.price", String.format(Locale.ROOT, "%,d", ComponentFactoryBlockEntity.jobCharge(0)),
                    String.format(Locale.ROOT, "%.0f", ticks / 20.0)), TEXT_W), TEXT_X, 40, MUTED, false);
        }

        private static void slot(GuiGraphics g, int x) {
            g.fill(x - 1, SLOT_Y - 1, x + 17, SLOT_Y + 17, DIM);
            g.fill(x, SLOT_Y, x + 16, SLOT_Y + 16, SLOT);
        }
    }
}
