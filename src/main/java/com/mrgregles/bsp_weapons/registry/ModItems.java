package com.mrgregles.bsp_weapons.registry;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.item.AugmentChipItem;
import com.mrgregles.bsp_weapons.item.BlankEngramItem;
import com.mrgregles.bsp_weapons.item.CatalystItem;
import com.mrgregles.bsp_weapons.parts.Augment;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import net.minecraft.world.item.BlockItem;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The mod's items: one part item per part type, the Weapon Core, the engrams and the Blank Engram, the catalysts, the rounds, the Augment Chip, the machines, and the BSP-Weapons creative tab. */
public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BspWeapons.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BspWeapons.MODID);

    /** The part types that are items, in creative-tab order; each name is also its model and its data file. */
    public static final String[][] PART_TYPES = {
            {"focused_barrel", "BARREL"}, {"scatter_barrel", "BARREL"}, {"thermal_barrel", "BARREL"}, {"pulse_barrel", "BARREL"},
            {"longshot_rails", "BARREL"}, {"snap_rails", "BARREL"}, {"breach_head", "BARREL"}, {"skewer_head", "BARREL"}, {"flood_cage", "BARREL"}, {"needle_coil", "BARREL"},
            {"wide_bore", "BARREL"}, {"long_tube", "BARREL"},
            {"energy_cell", "CELL"}, {"overcharge_cell", "CELL"}, {"magazine", "CELL"}, {"emp_cell", "CELL"},
            {"standard_grip", "GRIP"}, {"light_grip", "GRIP"}, {"heavy_grip", "GRIP"},
            {"iron_sight", "OPTIC"}, {"scope", "OPTIC"}, {"holo_sight", "OPTIC"}, {"long_scope", "OPTIC"},
            {"compact_stock", "STOCK"}, {"skeleton_stock", "STOCK"}, {"braced_stock", "STOCK"},
            {"standard_warhead", "WARHEAD"}, {"breacher_warhead", "WARHEAD"}, {"frag_warhead", "WARHEAD"},
            {"heavy_turret_chassis", "CHASSIS"}, {"light_turret_chassis", "CHASSIS"},
            {"turret_laser_barrel", "TURRET_BARREL"}, {"turret_focused_laser_barrel", "TURRET_BARREL"}, {"turret_scatter_laser_barrel", "TURRET_BARREL"},
            {"turret_autocannon_barrel", "TURRET_BARREL"}, {"turret_focused_autocannon_barrel", "TURRET_BARREL"}, {"turret_scatter_autocannon_barrel", "TURRET_BARREL"},
            {"turret_siege_bore", "BORE"}, {"turret_feed", "FEED"}, {"turret_drive", "DRIVE"}, {"turret_sensor", "SENSOR"},
            {"light_turret_armour", "ARMOUR"}, {"heavy_turret_armour", "ARMOUR"}, {"turret_full_shield", "SHIELD"}, {"turret_barrel_shield", "SHIELD"},
            // the Siege turret's (D907 to D918)
            {"dreadnought_chassis", "CHASSIS"}, {"artillery_chassis", "CHASSIS"}, {"beam_chassis", "CHASSIS"}, {"siege_barrel", "TURRET_BARREL"}, {"beam_barrel", "TURRET_BARREL"},
            {"cutting_lens_1", "LENS"}, {"cutting_lens_2", "LENS"}, {"cutting_lens_3", "LENS"}, {"auto_loader", "FEED"}, {"coolant_jacket", "COOLANT"}, {"siege_drive", "DRIVE"}, {"rangefinder", "SENSOR"},
            {"light_siege_armour", "ARMOUR"}, {"heavy_siege_armour", "ARMOUR"}, {"full_siege_shield", "SHIELD"}, {"siege_barrel_shield", "SHIELD"}
    };
    public static final List<RegistryObject<PartItem>> PARTS;
    public static final RegistryObject<CoreItem> WEAPON_CORE = ITEMS.register("weapon_core", () -> new CoreItem(new Item.Properties().stacksTo(16)));
    /** The weapon classes that are items, with their engrams; each name is a pattern data file and a weapon model. */
    public static final String[] WEAPONS = {"laser_pistol", "pulse_repeater_rifle", "longshot_lance", "mag_driver", "arc_disruptor", "siege_launcher"};
    public static final String[] CATALYSTS = {"lapis_catalyst", "magnatite_catalyst", "illyrium_catalyst", "allthemodium_catalyst"};
    public static final List<RegistryObject<WeaponItem>> WEAPON_ITEMS;
    public static final List<RegistryObject<EngramItem>> ENGRAMS;
    public static final List<RegistryObject<CatalystItem>> CATALYST_ITEMS;
    /** The Slate a class's Engram is written into at the Weapon Fabricator (D102, D110, R31). */
    public static final RegistryObject<BlankEngramItem> BLANK_ENGRAM = ITEMS.register("blank_engram", () -> new BlankEngramItem(new Item.Properties().stacksTo(16)));
    /** The punch card's two kinds (D651, D654, R1): blank, crafted; written at the Weapon Fabricator with one of its jobs. */
    public static final RegistryObject<Item> BLANK_JOB_CARD = ITEMS.register("blank_job_card", () -> new Item(new Item.Properties().stacksTo(16)) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".blank_job_card").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.JobCardItem> JOB_CARD = ITEMS.register("job_card", () -> new com.mrgregles.bsp_weapons.item.JobCardItem(new Item.Properties().stacksTo(16)));
    /** The round every magazine weapon loads (D68, D69). */
    public static final RegistryObject<Item> ENERGY_ROUND = ITEMS.register("energy_round", () -> new Item(new Item.Properties()) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".energy_round").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    /** The round the Longshot Lance and the Mag Driver load (D219, D226 to D228, D327). */
    public static final RegistryObject<Item> HEAVY_SLUG = ITEMS.register("heavy_slug", () -> new Item(new Item.Properties().stacksTo(32)) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".heavy_slug").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    /** The round the Siege Launcher loads (D521): four to a drum. */
    public static final RegistryObject<Item> BLAST_ROCKET = ITEMS.register("blast_rocket", () -> new Item(new Item.Properties().stacksTo(16)) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".blast_rocket").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    /** The round an autocannon turret fires (D710, D736): sixteen to a job at the Weapon Fabricator. */
    public static final RegistryObject<Item> TURRET_ROUND = ITEMS.register("turret_round", () -> new Item(new Item.Properties()) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".turret_round").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    /** Turns, picks up and repairs turrets (D775). */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.TurretWrenchItem> TURRET_WRENCH = ITEMS.register("turret_wrench", () -> new com.mrgregles.bsp_weapons.item.TurretWrenchItem(new Item.Properties().stacksTo(1)));
    /** The finished Anti-Personnel turret, made at the Turret Assembler. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.TurretItem> ANTI_PERSONNEL_TURRET = ITEMS.register("anti_personnel_turret",
            () -> new com.mrgregles.bsp_weapons.item.TurretItem(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, "anti_personnel_turret"), new Item.Properties()));

    /** The Siege turret (D901 to D918): it places the whole machine, and whoever carries one walks slower. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.SiegeTurretItem> SIEGE_TURRET = ITEMS.register("siege_turret",
            () -> new com.mrgregles.bsp_weapons.item.SiegeTurretItem(new ResourceLocation(BspWeapons.MODID, "siege_turret"), new Item.Properties()));
    /** Every kind of turret there is an item of. */
    public static final List<RegistryObject<? extends com.mrgregles.bsp_weapons.item.TurretItem>> TURRETS = List.of(ANTI_PERSONNEL_TURRET, SIEGE_TURRET);
    /** What a Siege Barrel fires, one a barrel a shot (D901). */
    public static final RegistryObject<Item> SIEGE_SHELL = ITEMS.register("siege_shell", () -> new Item(new Item.Properties().stacksTo(16)) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".siege_shell").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });

    /** The item of a turret pattern, or null for one that has none. */
    @javax.annotation.Nullable
    public static com.mrgregles.bsp_weapons.item.TurretItem turret(net.minecraft.resources.ResourceLocation pattern) {
        for (RegistryObject<? extends com.mrgregles.bsp_weapons.item.TurretItem> t : TURRETS) if (t.get().pattern().equals(pattern)) return t.get();
        return null;
    }

    /** Names the Anti-Personnel turret (D728): written at the Weapon Fabricator, never used up. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.TurretEngramItem> ANTI_PERSONNEL_TURRET_ENGRAM = ITEMS.register("anti_personnel_turret_engram",
            () -> new com.mrgregles.bsp_weapons.item.TurretEngramItem(new ResourceLocation(BspWeapons.MODID, "anti_personnel_turret"), new Item.Properties().stacksTo(1)));
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.TurretEngramItem> SIEGE_TURRET_ENGRAM = ITEMS.register("siege_turret_engram",
            () -> new com.mrgregles.bsp_weapons.item.TurretEngramItem(new ResourceLocation(BspWeapons.MODID, "siege_turret"), new Item.Properties().stacksTo(1)));
    /** What a Blast Rocket is made of (D551, D555, D556): a casing from the crafting table, filled with Blast Powder at the Weapon Fabricator. */
    public static final RegistryObject<Item> ROCKET_CASING = ITEMS.register("rocket_casing", () -> new Item(new Item.Properties()) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".rocket_casing").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    public static final RegistryObject<Item> BLAST_POWDER = ITEMS.register("blast_powder", () -> new Item(new Item.Properties()) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".blast_powder").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    /** The Arc Grenade (D449 to D463): an EMP thrown by hand, four to a slot, made at the Weapon Fabricator and used up. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.ArcGrenadeItem> ARC_GRENADE = ITEMS.register("arc_grenade", () -> new com.mrgregles.bsp_weapons.item.ArcGrenadeItem(new Item.Properties().stacksTo(4)));
    /** Lets a Weapon Fabricator make Arc Grenades from the catalyst slot, never used up (D460, D477, D478). */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.FabricatorEngramItem> ARC_GRENADE_ENGRAM = ITEMS.register("arc_grenade_engram",
            () -> new com.mrgregles.bsp_weapons.item.FabricatorEngramItem(BspWeapons.MODID + ":arc_grenade", new Item.Properties().stacksTo(1)));
    /** The Plasma Grenade (D667 to D692): made at the Weapon Fabricator from Wave Plasma, four to a slot and used up. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem> PLASMA_GRENADE = ITEMS.register("plasma_grenade", () -> new com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem(new Item.Properties().stacksTo(4)));
    /** Lets a Weapon Fabricator make Plasma Grenades from the catalyst slot, never used up (D671). */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.FabricatorEngramItem> PLASMA_GRENADE_ENGRAM = ITEMS.register("plasma_grenade_engram",
            () -> new com.mrgregles.bsp_weapons.item.FabricatorEngramItem(BspWeapons.MODID + ":plasma_grenade", new Item.Properties().stacksTo(1)));
    /** Places a Test Dummy (D280, D291). */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.TestDummyItem> TEST_DUMMY = ITEMS.register("test_dummy", () -> new com.mrgregles.bsp_weapons.item.TestDummyItem(new Item.Properties().stacksTo(16)));
    /** The one chip item, named and tinted by the augment in its tag (D71, D86). */
    public static final RegistryObject<AugmentChipItem> AUGMENT_CHIP = ITEMS.register("augment_chip", () -> new AugmentChipItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<BlockItem> WEAPON_ASSEMBLER = ITEMS.register("weapon_assembler", () -> new BlockItem(ModBlocks.WEAPON_ASSEMBLER.get(), new Item.Properties()));
    public static final RegistryObject<BlockItem> WEAPON_ENHANCER = ITEMS.register("weapon_enhancer", () -> new BlockItem(ModBlocks.WEAPON_ENHANCER.get(), new Item.Properties()) {
        /** What EXTRACT does (R7). */
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".weapon_enhancer_extract").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    public static final RegistryObject<BlockItem> WEAPON_FABRICATOR = ITEMS.register("weapon_fabricator", () -> new BlockItem(ModBlocks.WEAPON_FABRICATOR.get(), new Item.Properties()));
    /** An item with one grey line under its name that says what it does. */
    private static Item hinted(String name, int stack) {
        return new Item(new Item.Properties().stacksTo(stack)) {
            @Override
            public void appendHoverText(net.minecraft.world.item.ItemStack held, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
                lines.add(Component.translatable("tooltip." + BspWeapons.MODID + "." + name).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        };
    }

    /** A block's item with two grey lines under its name: what it is for, and where it goes, with the figures that line names. */
    @SafeVarargs
    private static BlockItem told(net.minecraft.world.level.block.Block block, String name, java.util.function.Supplier<Object>... figures) {
        return new BlockItem(block, new Item.Properties()) {
            @Override
            public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
                String key = "tooltip." + BspWeapons.MODID + "." + name;
                lines.add(Component.translatable(key + ".use").withStyle(net.minecraft.ChatFormatting.GRAY));
                lines.add(Component.translatable(key + ".place", java.util.Arrays.stream(figures).map(java.util.function.Supplier::get).toArray()).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            }
        };
    }

    public static final RegistryObject<BlockItem> TURRET_ASSEMBLER = ITEMS.register("turret_assembler", () -> new BlockItem(ModBlocks.TURRET_ASSEMBLER.get(), new Item.Properties()));
    /** The Component Factory (D826), its two kinds of upgrade, and the seven components it makes. */
    public static final RegistryObject<BlockItem> COMPONENT_FACTORY = ITEMS.register("component_factory", () -> told(ModBlocks.COMPONENT_FACTORY.get(), "component_factory"));
    public static final RegistryObject<Item> SECOND_LINE = ITEMS.register("second_line", () -> hinted("second_line", 16));
    public static final RegistryObject<Item> SPEED_UPGRADE = ITEMS.register("speed_upgrade", () -> hinted("speed_upgrade", 16));
    public static final java.util.Map<com.mrgregles.bsp_weapons.factory.TurretComponent, RegistryObject<Item>> COMPONENTS = new java.util.EnumMap<>(com.mrgregles.bsp_weapons.factory.TurretComponent.class);
    public static final RegistryObject<BlockItem> TURRET_BASE = ITEMS.register("turret_base", () -> told(ModBlocks.TURRET_BASE.get(), "turret_base"));
    public static final RegistryObject<BlockItem> SMALL_HIDDEN_BASE = ITEMS.register("small_hidden_base", () -> told(ModBlocks.SMALL_HIDDEN_BASE.get(), "small_hidden_base"));
    public static final RegistryObject<BlockItem> LARGE_HIDDEN_BASE = ITEMS.register("large_hidden_base", () -> told(ModBlocks.LARGE_HIDDEN_BASE.get(), "large_hidden_base"));
    public static final RegistryObject<BlockItem> SIEGE_HIDDEN_BASE = ITEMS.register("siege_hidden_base", () -> told(ModBlocks.SIEGE_HIDDEN_BASE.get(), "siege_hidden_base"));
    public static final RegistryObject<BlockItem> TURRET_AI = ITEMS.register("turret_ai", () -> told(ModBlocks.TURRET_AI.get(), "turret_ai"));
    public static final RegistryObject<BlockItem> ALARM_BEACON = ITEMS.register("alarm_beacon", () -> told(ModBlocks.ALARM_BEACON.get(), "alarm_beacon"));
    public static final RegistryObject<BlockItem> FOLD_OUT_ALARM = ITEMS.register("fold_out_alarm", () -> told(ModBlocks.FOLD_OUT_ALARM.get(), "fold_out_alarm"));
    /** The Turret Controller Hub (D807) and its three kinds of upgrade; the Wireless one goes in an AI block too. */
    public static final RegistryObject<BlockItem> TURRET_HUB = ITEMS.register("turret_hub", () -> told(ModBlocks.TURRET_HUB.get(), "turret_hub", () -> WeaponsConfig.HUB_TURRETS.get(), () -> WeaponsConfig.HUB_CABLE_REACH.get()));
    public static final RegistryObject<Item> WIRELESS_UPGRADE = ITEMS.register("wireless_upgrade", () -> hinted("wireless_upgrade", 16));
    public static final RegistryObject<Item> RADIUS_UPGRADE = ITEMS.register("radius_upgrade", () -> hinted("radius_upgrade", 16));
    public static final RegistryObject<Item> VOLLEY_UPGRADE = ITEMS.register("volley_upgrade", () -> hinted("volley_upgrade", 16));
    /** What goes in a hidden turret base's hollows: one has it up a second sooner, the other has it sense further (D866, D867). */
    public static final RegistryObject<Item> DEPLOYMENT_UPGRADE = ITEMS.register("deployment_upgrade", () -> hinted("deployment_upgrade", 16));
    public static final RegistryObject<Item> DETECTION_UPGRADE = ITEMS.register("detection_upgrade", () -> hinted("detection_upgrade", 16));
    public static final RegistryObject<BlockItem> TURRET_CABLE = ITEMS.register("turret_cable", () -> told(ModBlocks.TURRET_CABLE.get(), "turret_cable", () -> WeaponsConfig.TURRET_LINK_RANGE.get()));
    public static final RegistryObject<BlockItem> RANGE_TARGET = ITEMS.register("range_target", () -> new BlockItem(ModBlocks.RANGE_TARGET.get(), new Item.Properties()) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".range_target").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    /** The Faraday Warden and its three Damping Rings (D409, D410, D425). */
    public static final RegistryObject<BlockItem> FARADAY_WARDEN = ITEMS.register("faraday_warden", () -> new BlockItem(ModBlocks.FARADAY_WARDEN.get(), new Item.Properties()) {
        @Override
        public void appendHoverText(net.minecraft.world.item.ItemStack stack, @javax.annotation.Nullable net.minecraft.world.level.Level level, java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("tooltip." + BspWeapons.MODID + ".faraday_warden").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    });
    public static final List<RegistryObject<com.mrgregles.bsp_weapons.warden.DampingRingItem>> DAMPING_RINGS = List.of(
            ITEMS.register("damping_ring_1", () -> new com.mrgregles.bsp_weapons.warden.DampingRingItem(1, new Item.Properties().stacksTo(16))),
            ITEMS.register("damping_ring_2", () -> new com.mrgregles.bsp_weapons.warden.DampingRingItem(2, new Item.Properties().stacksTo(16))),
            ITEMS.register("damping_ring_3", () -> new com.mrgregles.bsp_weapons.warden.DampingRingItem(3, new Item.Properties().stacksTo(16))));
    /** The Grounding Charm (D413, D425): worn, it halves what an EMP does to its wearer. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.item.GroundingCharmItem> GROUNDING_CHARM = ITEMS.register("grounding_charm", () -> new com.mrgregles.bsp_weapons.item.GroundingCharmItem(new Item.Properties()));
    public static final RegistryObject<CreativeModeTab> TAB;

    static {
        List<RegistryObject<PartItem>> parts = new ArrayList<>();
        for (String[] t : PART_TYPES) {
            PartKind kind = PartKind.byId(t[1]);
            parts.add(ITEMS.register(t[0], () -> new PartItem(kind, t[0], new Item.Properties().stacksTo(16))));
        }
        PARTS = Collections.unmodifiableList(parts);
        for (com.mrgregles.bsp_weapons.factory.TurretComponent c : com.mrgregles.bsp_weapons.factory.TurretComponent.values()) COMPONENTS.put(c, ITEMS.register(c.id(), () -> new Item(new Item.Properties())));
        List<RegistryObject<WeaponItem>> weapons = new ArrayList<>();
        List<RegistryObject<EngramItem>> engrams = new ArrayList<>();
        for (String w : WEAPONS) {
            ResourceLocation id = new ResourceLocation(BspWeapons.MODID, w);
            weapons.add(ITEMS.register(w, () -> new WeaponItem(id, new Item.Properties().stacksTo(1))));
            engrams.add(ITEMS.register(w + "_engram", () -> new EngramItem(id, new Item.Properties().stacksTo(1))));
        }
        WEAPON_ITEMS = Collections.unmodifiableList(weapons);
        ENGRAMS = Collections.unmodifiableList(engrams);
        List<RegistryObject<CatalystItem>> catalysts = new ArrayList<>();
        for (String c : CATALYSTS) {
            ResourceLocation id = new ResourceLocation(BspWeapons.MODID, c);
            catalysts.add(ITEMS.register(c, () -> new CatalystItem(id, new Item.Properties().stacksTo(16))));
        }
        CATALYST_ITEMS = Collections.unmodifiableList(catalysts);
        TAB = TABS.register("bsp_weapons", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup." + BspWeapons.MODID))
                .icon(() -> WEAPON_CORE.get().of(2))
                .displayItems((parameters, output) -> {
                    output.accept(WEAPON_ASSEMBLER.get());
                    output.accept(WEAPON_ENHANCER.get());
                    output.accept(WEAPON_FABRICATOR.get());
                    output.accept(TURRET_ASSEMBLER.get());
                    output.accept(COMPONENT_FACTORY.get());
                    output.accept(SECOND_LINE.get());
                    output.accept(SPEED_UPGRADE.get());
                    for (RegistryObject<Item> c : COMPONENTS.values()) output.accept(c.get());
                    output.accept(TURRET_BASE.get());
                    output.accept(SMALL_HIDDEN_BASE.get());
                    output.accept(LARGE_HIDDEN_BASE.get());
                    output.accept(SIEGE_HIDDEN_BASE.get());
                    output.accept(DEPLOYMENT_UPGRADE.get());
                    output.accept(DETECTION_UPGRADE.get());
                    output.accept(TURRET_AI.get());
                    output.accept(TURRET_CABLE.get());
                    output.accept(ALARM_BEACON.get());
                    output.accept(FOLD_OUT_ALARM.get());
                    output.accept(TURRET_HUB.get());
                    output.accept(WIRELESS_UPGRADE.get());
                    output.accept(RADIUS_UPGRADE.get());
                    output.accept(VOLLEY_UPGRADE.get());
                    output.accept(TURRET_WRENCH.get());
                    output.accept(TEST_DUMMY.get());
                    output.accept(RANGE_TARGET.get());
                    output.accept(FARADAY_WARDEN.get());
                    for (RegistryObject<com.mrgregles.bsp_weapons.warden.DampingRingItem> ring : DAMPING_RINGS) output.accept(ring.get());
                    output.accept(GROUNDING_CHARM.get());
                    output.accept(BLANK_ENGRAM.get());
                    output.accept(BLANK_JOB_CARD.get());
                    for (RegistryObject<EngramItem> e : ENGRAMS) output.accept(e.get());
                    output.accept(ARC_GRENADE_ENGRAM.get());
                    output.accept(PLASMA_GRENADE_ENGRAM.get());
                    output.accept(ANTI_PERSONNEL_TURRET_ENGRAM.get());
                    output.accept(SIEGE_TURRET_ENGRAM.get());
                    for (RegistryObject<CatalystItem> c : CATALYST_ITEMS) output.accept(c.get());
                    output.accept(ENERGY_ROUND.get());
                    output.accept(HEAVY_SLUG.get());
                    output.accept(TURRET_ROUND.get());
                    output.accept(SIEGE_SHELL.get());
                    output.accept(ROCKET_CASING.get());
                    output.accept(BLAST_POWDER.get());
                    output.accept(BLAST_ROCKET.get());
                    output.accept(ARC_GRENADE.get());
                    output.accept(PLASMA_GRENADE.get());
                    // one chip per available augment (D73), Normal roll, in id order
                    WeaponData.augments().values().stream().filter(Augment::available).sorted(java.util.Comparator.comparing(a -> a.id().toString()))
                            .forEach(a -> output.accept(AUGMENT_CHIP.get().of(a.id(), Rarity.NORMAL)));
                    for (int tier = 1; tier <= CoreItem.ROMAN.length; tier++) output.accept(WEAPON_CORE.get().of(tier));
                    for (ItemStack part : tabParts()) output.accept(part);
                })
                .build());
    }

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    /**
     * The creative tab's parts (D127, D133): every part type in every material it can be made of on this server
     * ({@link Fabricating#materialsFor}), at a Normal roll, type by type in tab order and material by id. A kind with no
     * material known yet (the part data has not arrived) shows its parts in iron.
     */
    public static List<ItemStack> tabParts() {
        List<ItemStack> out = new ArrayList<>();
        ResourceLocation iron = new ResourceLocation(BspWeapons.MODID, "iron");
        for (RegistryObject<PartItem> p : PARTS) {
            List<WeaponMaterial> materials = Fabricating.materialsFor(p.get().kind());
            if (materials.isEmpty()) out.add(p.get().of(iron, Rarity.NORMAL));
            for (WeaponMaterial m : materials) out.add(p.get().of(m.id(), Rarity.NORMAL));
        }
        return out;
    }

    /** The weapon item of a pattern, or null. */
    public static WeaponItem weapon(ResourceLocation pattern) {
        for (RegistryObject<WeaponItem> w : WEAPON_ITEMS) if (w.get().pattern().equals(pattern)) return w.get();
        return null;
    }

    /** The part item of a type, or null. */
    public static PartItem part(ResourceLocation typeId) {
        for (RegistryObject<PartItem> p : PARTS) if (p.get().typeId().equals(typeId)) return p.get();
        return null;
    }
}
