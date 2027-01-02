package com.mrgregles.bsp_weapons.registry;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.dummy.TestDummyEntity;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.SlugEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The mod's entities: the energy weapons' lance, the projectile weapons' slug and the Test Dummy. */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, BspWeapons.MODID);
    public static final RegistryObject<EntityType<LaserBoltEntity>> LASER_BOLT = ENTITIES.register("laser_bolt",
            () -> EntityType.Builder.<LaserBoltEntity>of(LaserBoltEntity::new, MobCategory.MISC).sized(0.2f, 0.2f).clientTrackingRange(8).updateInterval(1).build("laser_bolt"));

    /** A projectile weapon's slug: seen from further off than the lance, and its speed is told at the spawn, not by motion updates. */
    public static final RegistryObject<EntityType<SlugEntity>> HEAVY_SLUG = ENTITIES.register("heavy_slug",
            () -> EntityType.Builder.<SlugEntity>of(SlugEntity::new, MobCategory.MISC).sized(0.2f, 0.2f).clientTrackingRange(16).updateInterval(1).setShouldReceiveVelocityUpdates(false).build("heavy_slug"));

    /** Everything a turret fires at one pull (D757): seen from as far as a slug, its flight told at the spawn. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.weapon.TurretShotEntity>> TURRET_SHOT = ENTITIES.register("turret_shot",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.weapon.TurretShotEntity>of(com.mrgregles.bsp_weapons.weapon.TurretShotEntity::new, MobCategory.MISC).sized(0.2f, 0.2f).clientTrackingRange(16).updateInterval(Integer.MAX_VALUE).setShouldReceiveVelocityUpdates(false).build("turret_shot"));

    /** A turret's wreck lying where its base was mined (D778): seen from as far as a dropped item. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.turret.TurretWreckEntity>> TURRET_WRECK = ENTITIES.register("turret_wreck",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.turret.TurretWreckEntity>of(com.mrgregles.bsp_weapons.turret.TurretWreckEntity::new, MobCategory.MISC).sized(0.4f, 0.4f).clientTrackingRange(6).updateInterval(20).fireImmune().build("turret_wreck"));

    /** An EMP's ball (D377): slower than the lance and seen from as far as a slug. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.weapon.PulseEntity>> EMP_PULSE = ENTITIES.register("emp_pulse",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.weapon.PulseEntity>of(com.mrgregles.bsp_weapons.weapon.PulseEntity::new, MobCategory.MISC).sized(0.4f, 0.4f).clientTrackingRange(16).updateInterval(1).build("emp_pulse"));

    /** The Siege Launcher's Blast Rocket in flight (D520, D538): seen from as far as a slug. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.weapon.RocketEntity>> BLAST_ROCKET = ENTITIES.register("blast_rocket",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.weapon.RocketEntity>of(com.mrgregles.bsp_weapons.weapon.RocketEntity::new, MobCategory.MISC).sized(0.3f, 0.3f).clientTrackingRange(16).updateInterval(1).build("blast_rocket"));

    /** A Siege turret's shell in flight (D902): seen from as far as it flies. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.weapon.SiegeShellEntity>> SIEGE_SHELL = ENTITIES.register("siege_shell",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.weapon.SiegeShellEntity>of(com.mrgregles.bsp_weapons.weapon.SiegeShellEntity::new, MobCategory.MISC).sized(0.4f, 0.4f).clientTrackingRange(16).updateInterval(1).build("siege_shell"));

    /** A thrown Arc Grenade (WP-12b): small, seen from four chunks off so its warning carries (D456), its motion sent every other tick. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity>> ARC_GRENADE = ENTITIES.register("arc_grenade",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity>of(com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity::new, MobCategory.MISC).sized(0.25f, 0.25f).clientTrackingRange(4).updateInterval(2).build("arc_grenade"));

    /** A thrown Plasma Grenade (WP-17c), as small and seen from as far as the Arc Grenade. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity>> PLASMA_GRENADE = ENTITIES.register("plasma_grenade",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity>of(com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity::new, MobCategory.MISC).sized(0.25f, 0.25f).clientTrackingRange(4).updateInterval(2).build("plasma_grenade"));

    /** The pool a Plasma Grenade leaves (D673): it never moves, is never saved, and only a burst makes one. */
    public static final RegistryObject<EntityType<com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity>> PLASMA_POOL = ENTITIES.register("plasma_pool",
            () -> EntityType.Builder.<com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity>of(com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity::new, MobCategory.MISC).sized(0.1f, 0.1f).clientTrackingRange(6).updateInterval(20).fireImmune().noSave().noSummon().build("plasma_pool"));

    /** The Test Dummy (D280, D297): a player's height and width. */
    public static final RegistryObject<EntityType<TestDummyEntity>> TEST_DUMMY = ENTITIES.register("test_dummy",
            () -> EntityType.Builder.<TestDummyEntity>of(TestDummyEntity::new, MobCategory.MISC).sized(0.6f, 1.8f).clientTrackingRange(8).updateInterval(3).build("test_dummy"));

    private ModEntities() {
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent e) -> e.put(TEST_DUMMY.get(), TestDummyEntity.attributes().build()));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(TestDummyEntity::onCriticalHit);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(TestDummyEntity::onAttacked);
    }
}
