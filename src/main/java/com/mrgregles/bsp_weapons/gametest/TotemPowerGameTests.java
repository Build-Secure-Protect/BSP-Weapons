package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_core.plasma.WaveEmitterItem;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import com.mrgregles.bsp_weapons.weapon.WeaponEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** BSP-Core's own totem powers and weapons: the carried Damage power (WP-R2, D695 to D697), and Fortify against a raider with Mining Speed (WP-R5, D698). */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TotemPowerGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static PartSpec part(PartKind kind, String part, String material, Rarity roll) {
        return new PartSpec(kind, id(part), id(material), roll);
    }

    private static ItemStack weapon(String pattern) {
        if (pattern.equals("siege_launcher")) return RocketGameTests.launcher();
        List<PartSpec> parts = new ArrayList<>(List.of(part(PartKind.BARREL, "focused_barrel", "iron", Rarity.NORMAL), part(PartKind.CELL, "energy_cell", "iron", Rarity.NORMAL),
                part(PartKind.GRIP, "standard_grip", "iron", Rarity.NORMAL), part(PartKind.OPTIC, "iron_sight", "iron", Rarity.NORMAL)));
        if (!pattern.equals("laser_pistol")) parts.add(part(PartKind.STOCK, "skeleton_stock", "iron", Rarity.NORMAL));
        return ModItems.weapon(id(pattern)).of(new WeaponSpec(id(pattern), 1, parts, Rarity.NORMAL, List.of()));
    }

    /** A Mag Driver built to its class's most Damage, 48 (D361). */
    private static ItemStack strongestDriver() {
        return ModItems.weapon(id("mag_driver")).of(new WeaponSpec(id("mag_driver"), 5, List.of(part(PartKind.BARREL, "scatter_barrel", "unobtainium", Rarity.S), part(PartKind.CELL, "overcharge_cell", "iron", Rarity.S),
                part(PartKind.GRIP, "standard_grip", "iron", Rarity.NORMAL), part(PartKind.OPTIC, "iron_sight", "iron", Rarity.NORMAL), part(PartKind.STOCK, "skeleton_stock", "iron", Rarity.NORMAL)), Rarity.S, List.of()));
    }

    private static ItemStack totem(TotemUpgrades.Buff power, int level) {
        ItemStack totem = new ItemStack(com.mrgregles.bsp_core.registry.ModItems.SHATTER_TOTEM.get());
        TotemUpgrades.setLevel(totem, power, level);
        return totem;
    }

    private static ServerPlayer player(GameTestHelper h, double x, double z) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        p.moveTo(at.x, at.y, at.z, -90f, 0f);
        return p;
    }

    /** The Damage a shot of {@code share} of a full one carries, fired from the main hand as if the weapon were fresh. */
    private static double fired(GameTestHelper h, ServerPlayer p, ItemStack gun, double share) {
        for (String key : List.of(Firing.LAST_SHOT, Firing.HEAT, Firing.LOCKED_UNTIL, Firing.SHOT_CARRY)) gun.getTag().remove(key);
        if (WeaponEnergy.holdsEnergy(gun)) WeaponEnergy.setStored(gun, WeaponEnergy.capacity(gun));
        else gun.getTag().putInt(Firing.CHARGE, 4);
        gun.setDamageValue(0);
        Firing.Refusal why = Firing.tryFire(h.getLevel(), p, gun, share);
        h.assertTrue(why == Firing.Refusal.NONE, "fired: " + why);
        List<LaserBoltEntity> shots = h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(8)).stream().filter(b -> b.getOwner() == p).toList();
        h.assertTrue(shots.size() == 1, "one shot: " + shots.size());
        double damage = shots.get(0).damage();
        shots.forEach(Entity::discard);
        return damage;
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-4;
    }

    @GameTest(template = EMPTY, batch = "totem_damage", timeoutTicks = 500)
    public void the_carried_damage_power_strengthens_every_weapon_five_percent_a_level(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            h.assertTrue(WeaponsConfig.DAMAGE_POWER_SHARE.get() == 0.0625 && com.mrgregles.bsp_core.BSPConfig.DAMAGE_PER_LEVEL.get() == 0.8, "both configs keep their defaults");
            ServerPlayer p = player(h, 2.5, 2.5);
            for (String pattern : List.of("laser_pistol", "pulse_repeater_rifle", "arc_disruptor", "longshot_lance", "mag_driver", "siege_launcher")) {
                ItemStack gun = weapon(pattern);
                double sheet = Firing.sheetOf(gun).get(Stat.DAMAGE);
                p.setItemInHand(InteractionHand.MAIN_HAND, gun);
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                double none = fired(h, p, gun, 1);
                h.assertTrue(near(none, sheet), pattern + ": with nothing carried, the sheet's " + sheet + ": " + none);
                for (int level : new int[]{1, 3, 10}) {
                    p.setItemInHand(InteractionHand.OFF_HAND, totem(TotemUpgrades.Buff.DAMAGE, level));
                    double shot = fired(h, p, gun, 1);
                    h.assertTrue(near(shot, sheet * (1 + 0.05 * level)), pattern + " with Damage " + level + " does " + sheet * (1 + 0.05 * level) + ": " + shot);
                }
            }
            ItemStack gun = weapon("longshot_lance");
            double sheet = Firing.sheetOf(gun).get(Stat.DAMAGE);
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            p.setItemInHand(InteractionHand.OFF_HAND, totem(TotemUpgrades.Buff.DAMAGE, 10));
            h.assertTrue(near(fired(h, p, gun, 0.5), sheet * 1.5 * 0.5), "half a charge does half of it");
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 0));
            h.assertTrue(near(fired(h, p, gun, 1), sheet * 1.5 * 0.8), "Weakness takes its fifth of the strengthened shot");
            p.removeAllEffects();
            // at its class's most Damage a weapon gains as much as any (D696)
            ItemStack top = strongestDriver();
            double most = Firing.sheetOf(top).get(Stat.DAMAGE);
            p.setItemInHand(InteractionHand.MAIN_HAND, top);
            double past = fired(h, p, top, 1);
            h.assertTrue(near(most, 48) && near(past, 72), "a Mag Driver at its most, " + most + ", does 72: " + past);
            // only what is in the offhand counts, as for a blow
            p.setItemInHand(InteractionHand.MAIN_HAND, gun);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.getInventory().add(totem(TotemUpgrades.Buff.DAMAGE, 10));
            h.assertTrue(near(fired(h, p, gun, 1), sheet), "a totem in the pack gives nothing");
            p.setItemInHand(InteractionHand.OFF_HAND, totem(TotemUpgrades.Buff.MINING_SPEED, 10));
            h.assertTrue(near(fired(h, p, gun, 1), sheet), "nor does another power");
            ItemStack cell = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "power_cell_3"))), emitter = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "wave_emitter")));
            h.assertTrue(com.mrgregles.bsp_core.api.BspPlasma.stamp(cell, TotemUpgrades.Buff.DAMAGE, 2) && com.mrgregles.bsp_core.api.BspPlasma.fill(cell, 1000, false) > 0, "a charged cell with Damage 2");
            WaveEmitterItem.setCell(emitter, cell);
            p.setItemInHand(InteractionHand.OFF_HAND, emitter);
            h.assertTrue(near(fired(h, p, gun, 1), sheet), "a Wave Emitter that is off gives nothing");
            WaveEmitterItem.setOn(p.getOffhandItem(), true);
            double run = fired(h, p, gun, 1);
            h.assertTrue(near(run, sheet * 1.1), "running, it gives its cell's two levels: " + run);
            Zombie husk = h.spawn(EntityType.HUSK, new Vec3(12.5, 2, 12.5));
            husk.setItemInHand(InteractionHand.OFF_HAND, totem(TotemUpgrades.Buff.DAMAGE, 10));
            double mob = Firing.damagePower(husk);
            husk.discard();
            h.assertTrue(mob == 1, "a mob holding a totem gets nothing from it: " + mob);
            p.discard();
            h.succeed();
        });
    }

    /** How much a grenade of this thrower's, burst a block from a husk, takes from it. */
    private static float burst(GameTestHelper h, ServerPlayer by, boolean plasma) {
        ServerLevel level = h.getLevel();
        Zombie husk = h.spawn(EntityType.HUSK, new Vec3(12.5, 2, 12.5));
        husk.setNoAi(true);
        ThrownGrenade g = plasma ? new PlasmaGrenadeEntity(level, by) : new ArcGrenadeEntity(level, by);
        g.setItem(new ItemStack(plasma ? ModItems.PLASMA_GRENADE.get() : ModItems.ARC_GRENADE.get()));
        Vec3 at = h.absoluteVec(new Vec3(13.5, 2.2, 12.5));
        g.setPos(at.x, at.y, at.z);
        level.addFreshEntity(g);
        float before = husk.getHealth();
        g.burst();
        if (g instanceof PlasmaGrenadeEntity p && p.pool() != null) p.pool().discard();
        float took = before - husk.getHealth();
        husk.discard();
        return took;
    }

    @GameTest(template = EMPTY, batch = "totem_damage_grenades", timeoutTicks = 500)
    public void the_carried_damage_power_gives_a_grenade_nothing(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            for (int x = 6; x < 20; x++) for (int z = 6; z < 19; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.OBSIDIAN);
            ServerPlayer p = player(h, 2.5, 2.5);
            h.getLevel().addNewPlayer(p);
            try {
                for (boolean plasma : new boolean[]{false, true}) {
                    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    float plain = burst(h, p, plasma);
                    p.setItemInHand(InteractionHand.OFF_HAND, totem(TotemUpgrades.Buff.DAMAGE, 10));
                    float carried = burst(h, p, plasma);
                    h.assertTrue(plain > 0.5f && near(plain, carried), (plasma ? "a Plasma" : "an Arc") + " Grenade hurts the same with Damage 10 carried: " + plain + ", " + carried);
                }
            } finally {
                p.discard();
            }
            h.succeed();
        });
    }

    /** The server's own record of who is online, which a test's player is not in. */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> online(GameTestHelper h) {
        try {
            var f = PlayerList.class.getDeclaredField("playersByUUID");
            f.setAccessible(true);
            return (Map<UUID, ServerPlayer>) f.get(h.getLevel().getServer().getPlayerList());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY, batch = "totem_fortify", timeoutTicks = 500)
    public void mining_speed_does_not_help_a_raiders_shots_past_fortify(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            BlockPos totemAt = new BlockPos(8, 2, 8), stone = new BlockPos(9, 2, 8), wall = h.absolutePos(stone);
            ServerPlayer raider = player(h, 2.5, 2.5), owner = player(h, 2.5, 4.5);
            for (ServerPlayer p : List.of(raider, owner)) p.setItemInHand(InteractionHand.OFF_HAND, totem(TotemUpgrades.Buff.MINING_SPEED, 10));
            h.setBlock(stone, Blocks.STONE);
            BlockDamage.forget(level, wall);
            h.setBlock(totemAt, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
            ShatterTotemBlockEntity totem = (ShatterTotemBlockEntity) h.getBlockEntity(totemAt);
            float[] slow = {1f};
            boolean[] forbid = {false};
            Consumer<PlayerEvent.BreakSpeed> other = e -> {
                if (e.getEntity() != raider) return;
                if (forbid[0]) e.setCanceled(true);
                else e.setNewSpeed(e.getNewSpeed() * slow[0]);
            };
            MinecraftForge.EVENT_BUS.addListener(other);
            try {
                totem.setOwner(new TotemOwner(owner.getUUID(), "wp_owner"));
                totem.setTier(TotemUpgrades.MAX_TIER);
                float mined = net.minecraftforge.event.ForgeEventFactory.getBreakSpeed(raider, Blocks.STONE.defaultBlockState(), 1f, wall);
                h.assertTrue(near(mined, 2) && share(level, wall, raider) == 1, "with no Fortify the raider mines at twice the speed, and a shot counts whole: " + mined);
                int[] levels = {1, 4, 5, 10};
                double[] leaves = {0.8, 0.5, 0.45, 0.2};
                for (int i = 0; i < levels.length; i++) {
                    totem.setUpgradeLevel(TotemUpgrades.Buff.FORTIFY, levels[i]);
                    double has = share(level, wall, raider);
                    h.assertTrue(near(has, leaves[i]), "Fortify " + levels[i] + " leaves a raider with Mining Speed 10 " + leaves[i] + " of a shot: " + has);
                    h.assertTrue(share(level, wall, owner) == 1, "and the owner the whole");
                }
                // at Fortify 10 a slug of 14 counts 2.8: stone, which needs 12, takes five
                long now = level.getGameTime();
                for (int i = 1; i <= 5; i++) {
                    BlockDamage.Outcome is = BlockDamage.hit(level, wall, 14, raider, now);
                    h.assertTrue(is == (i < 5 ? BlockDamage.Outcome.DAMAGED : BlockDamage.Outcome.BROKEN), "hit " + i + " of five: " + is);
                }
                h.setBlock(stone, Blocks.STONE);
                BlockDamage.forget(level, wall);
                // another mod's say still counts (the lower of the two), and its refusal ends it
                totem.setUpgradeLevel(TotemUpgrades.Buff.FORTIFY, 4);
                slow[0] = 0.1f;
                h.assertTrue(near(share(level, wall, raider), 0.1), "a mod that slows them further is heard: " + share(level, wall, raider));
                slow[0] = 1f;
                forbid[0] = true;
                h.assertTrue(share(level, wall, raider) == 0, "and one that forbids the mining");
                forbid[0] = false;
                // a Siege lifts Fortify from their shots while it runs
                raider.getPersistentData().putLong("bsp_core:SiegeUntil", level.getServer().overworld().getGameTime() + 100);
                online(h).put(raider.getUUID(), raider);
                h.assertTrue(share(level, wall, raider) == 1, "under Siege the shot counts whole: " + share(level, wall, raider));
                raider.getPersistentData().putLong("bsp_core:SiegeUntil", level.getServer().overworld().getGameTime() - 1);
                h.assertTrue(near(share(level, wall, raider), 0.5), "and once it is over, Fortify is back: " + share(level, wall, raider));
            } finally {
                online(h).remove(raider.getUUID());
                MinecraftForge.EVENT_BUS.unregister(other);
                totem.setOwner(null);
                h.setBlock(totemAt, Blocks.AIR);
                h.setBlock(stone, Blocks.AIR);
                BlockDamage.forget(level, wall);
                raider.discard();
                owner.discard();
            }
            h.succeed();
        });
    }

    private static double share(ServerLevel level, BlockPos pos, ServerPlayer p) {
        return BlockDamage.miningShare(level, pos, level.getBlockState(pos), p);
    }
}
