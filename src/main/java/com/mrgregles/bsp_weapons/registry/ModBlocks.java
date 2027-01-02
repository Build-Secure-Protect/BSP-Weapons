package com.mrgregles.bsp_weapons.registry;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerMenu;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerPartBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerMenu;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerTopBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorConsoleBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The mod's blocks, block entities and menus. */
public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BspWeapons.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, BspWeapons.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, BspWeapons.MODID);

    private static BlockBehaviour.Properties machine() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6.0f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(s -> 7)
                .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK); // pistons never move half a machine
    }

    public static final RegistryObject<WeaponAssemblerBlock> WEAPON_ASSEMBLER = BLOCKS.register("weapon_assembler", () -> new WeaponAssemblerBlock(machine()));
    public static final RegistryObject<WeaponAssemblerPartBlock> WEAPON_ASSEMBLER_PART = BLOCKS.register("weapon_assembler_part", () -> new WeaponAssemblerPartBlock(machine().noLootTable()));
    public static final RegistryObject<BlockEntityType<WeaponAssemblerBlockEntity>> WEAPON_ASSEMBLER_ENTITY = BLOCK_ENTITIES.register("weapon_assembler",
            () -> BlockEntityType.Builder.of(WeaponAssemblerBlockEntity::new, WEAPON_ASSEMBLER.get()).build(null));
    public static final RegistryObject<MenuType<WeaponAssemblerMenu>> WEAPON_ASSEMBLER_MENU = MENUS.register("weapon_assembler",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new WeaponAssemblerMenu(windowId, inventory, data.readBlockPos())));

    public static final RegistryObject<WeaponEnhancerBlock> WEAPON_ENHANCER = BLOCKS.register("weapon_enhancer", () -> new WeaponEnhancerBlock(machine()));
    public static final RegistryObject<WeaponEnhancerTopBlock> WEAPON_ENHANCER_TOP = BLOCKS.register("weapon_enhancer_top", () -> new WeaponEnhancerTopBlock(machine().noLootTable()));
    public static final RegistryObject<BlockEntityType<WeaponEnhancerBlockEntity>> WEAPON_ENHANCER_ENTITY = BLOCK_ENTITIES.register("weapon_enhancer",
            () -> BlockEntityType.Builder.of(WeaponEnhancerBlockEntity::new, WEAPON_ENHANCER.get()).build(null));
    public static final RegistryObject<MenuType<WeaponEnhancerMenu>> WEAPON_ENHANCER_MENU = MENUS.register("weapon_enhancer",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new WeaponEnhancerMenu(windowId, inventory, data.readBlockPos())));

    public static final RegistryObject<WeaponFabricatorBlock> WEAPON_FABRICATOR = BLOCKS.register("weapon_fabricator", () -> new WeaponFabricatorBlock(machine()));
    public static final RegistryObject<WeaponFabricatorConsoleBlock> WEAPON_FABRICATOR_CONSOLE = BLOCKS.register("weapon_fabricator_console", () -> new WeaponFabricatorConsoleBlock(machine().noLootTable()));
    public static final RegistryObject<BlockEntityType<WeaponFabricatorBlockEntity>> WEAPON_FABRICATOR_ENTITY = BLOCK_ENTITIES.register("weapon_fabricator",
            () -> BlockEntityType.Builder.of(WeaponFabricatorBlockEntity::new, WEAPON_FABRICATOR.get()).build(null));
    public static final RegistryObject<MenuType<WeaponFabricatorMenu>> WEAPON_FABRICATOR_MENU = MENUS.register("weapon_fabricator",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new WeaponFabricatorMenu(windowId, inventory, data.readBlockPos())));

    /** The Turret Assembler (D742): eight blocks, of which the low front left one holds everything. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretAssemblerBlock> TURRET_ASSEMBLER = BLOCKS.register("turret_assembler", () -> new com.mrgregles.bsp_weapons.turret.TurretAssemblerBlock(machine()));
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretAssemblerPartBlock> TURRET_ASSEMBLER_PART = BLOCKS.register("turret_assembler_part", () -> new com.mrgregles.bsp_weapons.turret.TurretAssemblerPartBlock(machine().noLootTable()));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.TurretAssemblerBlockEntity>> TURRET_ASSEMBLER_ENTITY = BLOCK_ENTITIES.register("turret_assembler",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.TurretAssemblerBlockEntity::new, TURRET_ASSEMBLER.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.TurretAssemblerPartBlock.Entity>> TURRET_ASSEMBLER_PART_ENTITY = BLOCK_ENTITIES.register("turret_assembler_part",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.TurretAssemblerPartBlock.Entity::new, TURRET_ASSEMBLER_PART.get()).build(null));
    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.turret.TurretAssemblerMenu>> TURRET_ASSEMBLER_MENU = MENUS.register("turret_assembler",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new com.mrgregles.bsp_weapons.turret.TurretAssemblerMenu(windowId, inventory, data.readBlockPos())));

    /** The Component Factory (D826): four blocks, of which the low left one holds everything. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.factory.ComponentFactoryBlock> COMPONENT_FACTORY = BLOCKS.register("component_factory", () -> new com.mrgregles.bsp_weapons.factory.ComponentFactoryBlock(machine()));
    public static final RegistryObject<com.mrgregles.bsp_weapons.factory.ComponentFactoryPartBlock> COMPONENT_FACTORY_PART = BLOCKS.register("component_factory_part", () -> new com.mrgregles.bsp_weapons.factory.ComponentFactoryPartBlock(machine().noLootTable()));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity>> COMPONENT_FACTORY_ENTITY = BLOCK_ENTITIES.register("component_factory",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity::new, COMPONENT_FACTORY.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.factory.ComponentFactoryPartBlock.Entity>> COMPONENT_FACTORY_PART_ENTITY = BLOCK_ENTITIES.register("component_factory_part",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.factory.ComponentFactoryPartBlock.Entity::new, COMPONENT_FACTORY_PART.get()).build(null));
    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.factory.ComponentFactoryMenu>> COMPONENT_FACTORY_MENU = MENUS.register("component_factory",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new com.mrgregles.bsp_weapons.factory.ComponentFactoryMenu(windowId, inventory, data.readBlockPos())));

    /** The Turret Controller Hub (D807): six blocks, of which the low one in the middle holds everything. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretHubBlock> TURRET_HUB = BLOCKS.register("turret_hub", () -> new com.mrgregles.bsp_weapons.turret.TurretHubBlock(machine()));
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretHubPartBlock> TURRET_HUB_PART = BLOCKS.register("turret_hub_part", () -> new com.mrgregles.bsp_weapons.turret.TurretHubPartBlock(machine().noLootTable().forceSolidOn()));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity>> TURRET_HUB_ENTITY = BLOCK_ENTITIES.register("turret_hub",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity::new, TURRET_HUB.get()).build(null));
    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.turret.TurretHubMenu>> TURRET_HUB_MENU = MENUS.register("turret_hub",
            () -> IForgeMenuType.create(com.mrgregles.bsp_weapons.turret.TurretHubMenu::new));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.TurretHubPartBlock.Entity>> TURRET_HUB_PART_ENTITY = BLOCK_ENTITIES.register("turret_hub_part",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.TurretHubPartBlock.Entity::new, TURRET_HUB_PART.get()).build(null));

    /** The base a turret stands on, and the turret's upper half in the space before it (D700). */
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretBaseBlock> TURRET_BASE = BLOCKS.register("turret_base", () -> new com.mrgregles.bsp_weapons.turret.TurretBaseBlock(machine().dynamicShape().forceSolidOn()));
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretBodyBlock> TURRET_BODY = BLOCKS.register("turret_body", () -> new com.mrgregles.bsp_weapons.turret.TurretBodyBlock(machine().noLootTable().forceSolidOn().lightLevel(s -> 0)));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity>> TURRET_BASE_ENTITY = BLOCK_ENTITIES.register("turret_base",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity::new, TURRET_BASE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.TurretBodyBlock.Body>> TURRET_BODY_ENTITY = BLOCK_ENTITIES.register("turret_body",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.TurretBodyBlock.Body::new, TURRET_BODY.get()).build(null));
    /** A Siege turret (WP-21): eighteen spaces of one block, set down and taken up by its own item. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.SiegeTurretBlock> SIEGE_TURRET = BLOCKS.register("siege_turret", () -> new com.mrgregles.bsp_weapons.turret.SiegeTurretBlock(machine().noLootTable().forceSolidOn()));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity>> SIEGE_TURRET_ENTITY = BLOCK_ENTITIES.register("siege_turret",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity::new, SIEGE_TURRET.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.SiegeTurretBlock.Cell>> SIEGE_TURRET_CELL = BLOCK_ENTITIES.register("siege_turret_cell",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.SiegeTurretBlock.Cell::new, SIEGE_TURRET.get()).build(null));
    /** The hidden turret bases (WP-20): whole blocks to light, sound and foot, so that nothing gives them away; each space is the same block. */
    private static BlockBehaviour.Properties hidden() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6.0f).sound(SoundType.METAL).requiresCorrectToolForDrops()
                .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
    }

    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.HiddenBaseBlock> SMALL_HIDDEN_BASE = BLOCKS.register("small_hidden_base", () -> new com.mrgregles.bsp_weapons.turret.HiddenBaseBlock.Small(hidden()));
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.HiddenBaseBlock> LARGE_HIDDEN_BASE = BLOCKS.register("large_hidden_base", () -> new com.mrgregles.bsp_weapons.turret.HiddenBaseBlock.Large(hidden()));
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.HiddenBaseBlock> SIEGE_HIDDEN_BASE = BLOCKS.register("siege_hidden_base", () -> new com.mrgregles.bsp_weapons.turret.HiddenBaseBlock.Siege(hidden()));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity>> HIDDEN_BASE_ENTITY = BLOCK_ENTITIES.register("hidden_base",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity::new, SMALL_HIDDEN_BASE.get(), LARGE_HIDDEN_BASE.get(), SIEGE_HIDDEN_BASE.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.HiddenBaseCell>> HIDDEN_BASE_CELL = BLOCK_ENTITIES.register("hidden_base_cell",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.HiddenBaseCell::new, SMALL_HIDDEN_BASE.get(), LARGE_HIDDEN_BASE.get(), SIEGE_HIDDEN_BASE.get()).build(null));
    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.turret.TurretBaseMenu>> TURRET_BASE_MENU = MENUS.register("turret_base",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new com.mrgregles.bsp_weapons.turret.TurretBaseMenu(windowId, inventory, data.readBlockPos())));

    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.turret.HiddenBaseMenu>> HIDDEN_BASE_MENU = MENUS.register("hidden_base",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new com.mrgregles.bsp_weapons.turret.HiddenBaseMenu(windowId, inventory, data.readBlockPos(), data.readByte())));

    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.turret.SiegeTurretMenu>> SIEGE_TURRET_MENU = MENUS.register("siege_turret",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new com.mrgregles.bsp_weapons.turret.SiegeTurretMenu(windowId, inventory, data.readBlockPos())));

    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.alarm.AlarmMenu>> ALARM_MENU = MENUS.register("alarm",
            () -> IForgeMenuType.create(com.mrgregles.bsp_weapons.alarm.AlarmMenu::new));

    /** The two alarms (D891): one on a surface, one level with it that folds out. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.alarm.AlarmBlock> ALARM_BEACON = BLOCKS.register("alarm_beacon", () -> new com.mrgregles.bsp_weapons.alarm.AlarmBlock(machine().forceSolidOn()
            .lightLevel(s -> s.getValue(com.mrgregles.bsp_weapons.alarm.AlarmBlock.LIGHT).tripped() ? 12 : s.getValue(com.mrgregles.bsp_weapons.alarm.AlarmBlock.LIGHT) == com.mrgregles.bsp_weapons.alarm.AlarmBlock.Light.OFF ? 0 : 4)));
    public static final RegistryObject<com.mrgregles.bsp_weapons.alarm.FoldOutAlarmBlock> FOLD_OUT_ALARM = BLOCKS.register("fold_out_alarm", () -> new com.mrgregles.bsp_weapons.alarm.FoldOutAlarmBlock(hidden()
            .lightLevel(s -> s.getValue(com.mrgregles.bsp_weapons.alarm.FoldOutAlarmBlock.OUT) && s.getValue(com.mrgregles.bsp_weapons.alarm.AlarmBlock.LIGHT).tripped() ? 12 : 0)));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity>> ALARM_ENTITY = BLOCK_ENTITIES.register("alarm",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity::new, ALARM_BEACON.get(), FOLD_OUT_ALARM.get()).build(null));

    /** What makes a turret work by itself, and the cable that joins it to a base further off (D768). */
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretAiBlock> TURRET_AI = BLOCKS.register("turret_ai", () -> new com.mrgregles.bsp_weapons.turret.TurretAiBlock(machine()));
    public static final RegistryObject<com.mrgregles.bsp_weapons.turret.TurretCableBlock> TURRET_CABLE = BLOCKS.register("turret_cable", () -> new com.mrgregles.bsp_weapons.turret.TurretCableBlock(machine().strength(1.5f, 6).noOcclusion().forceSolidOn()));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity>> TURRET_AI_ENTITY = BLOCK_ENTITIES.register("turret_ai",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity::new, TURRET_AI.get()).build(null));
    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.turret.TurretAiMenu>> TURRET_AI_MENU = MENUS.register("turret_ai",
            () -> IForgeMenuType.create(com.mrgregles.bsp_weapons.turret.TurretAiMenu::new));

    /** The second block of each two-block machine, so that a command replacing it takes the whole machine cleanly (D508). */
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity>> MACHINE_PART_ENTITY = BLOCK_ENTITIES.register("machine_part",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity::new, WEAPON_ASSEMBLER_PART.get(), WEAPON_ENHANCER_TOP.get(), WEAPON_FABRICATOR_CONSOLE.get()).build(null));

    /** The Range Target (D281, D299): an iron block's hardness, mined with a pickaxe. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.target.RangeTargetBlock> RANGE_TARGET = BLOCKS.register("range_target",
            () -> new com.mrgregles.bsp_weapons.target.RangeTargetBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(5.0f, 6.0f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())); // its edges are cut: what is behind it shows
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity>> RANGE_TARGET_ENTITY = BLOCK_ENTITIES.register("range_target",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity::new, RANGE_TARGET.get()).build(null));

    /** The Faraday Warden (D409): a machine's hardness, mined with a pickaxe; it gives light only while it holds a charge. */
    public static final RegistryObject<com.mrgregles.bsp_weapons.warden.FaradayWardenBlock> FARADAY_WARDEN = BLOCKS.register("faraday_warden",
            () -> new com.mrgregles.bsp_weapons.warden.FaradayWardenBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6.0f).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(s -> s.getValue(com.mrgregles.bsp_weapons.warden.FaradayWardenBlock.CHARGES) > 0 ? com.mrgregles.bsp_weapons.warden.FaradayWardenBlock.GLOW : 0)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    public static final RegistryObject<BlockEntityType<com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity>> FARADAY_WARDEN_ENTITY = BLOCK_ENTITIES.register("faraday_warden",
            () -> BlockEntityType.Builder.of(com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity::new, FARADAY_WARDEN.get()).build(null));
    public static final RegistryObject<MenuType<com.mrgregles.bsp_weapons.warden.FaradayWardenMenu>> FARADAY_WARDEN_MENU = MENUS.register("faraday_warden",
            () -> IForgeMenuType.create((windowId, inventory, data) -> new com.mrgregles.bsp_weapons.warden.FaradayWardenMenu(windowId, inventory, data.readBlockPos())));

    private ModBlocks() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
    }
}
