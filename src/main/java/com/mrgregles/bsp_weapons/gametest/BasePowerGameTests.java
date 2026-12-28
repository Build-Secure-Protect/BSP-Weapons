package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.BlockDamage.Outcome;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.Consumer;

/**
 * A base's powers against weapons (D267, D268). BSP-Core's Fortify slows the mining of blocks near a fortified totem
 * for everyone but the totem's side, and its Ward lays Weakness on intruders. A shot's
 * block damage follows whatever is done to the shooter's mining speed at that block, and a shot's Damage follows the
 * shooter's Weakness. These tests stand in for the totem with a listener of their own and an effect of their own; what
 * BSP-Core itself is asked (Fortify's own share, the Damage power) is tested with a real totem in {@link TotemPowerGameTests}.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class BasePowerGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f);
        return p;
    }

    private static ItemStack weapon(String pattern, boolean stock) {
        ResourceLocation p = id(pattern);
        List<PartSpec> parts = new java.util.ArrayList<>(List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.CELL, id("energy_cell"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("iron"), Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), id("iron"), Rarity.NORMAL)));
        if (stock) parts.add(new PartSpec(PartKind.STOCK, id("skeleton_stock"), id("iron"), Rarity.NORMAL));
        return ModItems.weapon(p).of(new WeaponSpec(p, 1, parts, Rarity.NORMAL, List.of()));
    }

    @GameTest(template = EMPTY, batch = "base_powers")
    public void a_shots_block_damage_is_cut_by_what_slows_the_shooters_mining_there(GameTestHelper h) {
        h.assertTrue(WeaponsConfig.BLOCK_DAMAGE_MINING_RULES.get(), "the test server keeps the rule on");
        ServerLevel level = h.getLevel();
        ServerPlayer raider = player(h, new BlockPos(2, 2, 2)), owner = player(h, new BlockPos(2, 2, 4));
        BlockPos wall = h.absolutePos(new BlockPos(8, 2, 2)), free = h.absolutePos(new BlockPos(8, 2, 6));
        for (BlockPos pos : List.of(wall, free)) {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            BlockDamage.forget(level, pos);
        }
        long now = level.getGameTime();
        h.assertTrue(BlockDamage.miningShare(level, wall, level.getBlockState(wall), raider) == 1, "nothing slows anyone here yet");
        // as Fortify does at its fifth level: everyone but the owner mines this one block at 0.45 of their speed
        float[] slow = {0.45f};
        boolean[] forbid = {false};
        Consumer<PlayerEvent.BreakSpeed> fortify = e -> {
            if (e.getPosition().isEmpty() || !e.getPosition().get().equals(wall) || e.getEntity() == owner) return;
            if (forbid[0]) e.setCanceled(true);
            else e.setNewSpeed(e.getNewSpeed() * slow[0]);
        };
        MinecraftForge.EVENT_BUS.addListener(fortify);
        try {
            h.assertTrue(Math.abs(BlockDamage.miningShare(level, wall, level.getBlockState(wall), raider) - 0.45) < 1e-6 && BlockDamage.miningShare(level, wall, level.getBlockState(wall), owner) == 1
                    && BlockDamage.miningShare(level, free, level.getBlockState(free), raider) == 1, "the raider's share at the wall is 0.45, the owner's is whole, and so is the raider's elsewhere");
            // stone needs 12: two hits of 8 break it for anyone; slowed, 8 counts 3.6 and it takes four
            h.assertTrue(BlockDamage.hit(level, wall, 8, raider, now) == Outcome.DAMAGED && Math.abs(BlockDamage.taken(level, wall, now) - 3.6) < 1e-6, "a raider's hit of 8 counts 3.6: " + BlockDamage.taken(level, wall, now));
            h.assertTrue(BlockDamage.hit(level, wall, 8, raider, now) == Outcome.DAMAGED && BlockDamage.hit(level, wall, 8, raider, now) == Outcome.DAMAGED && level.getBlockState(wall).is(Blocks.STONE), "three such hits leave it standing");
            h.assertTrue(BlockDamage.hit(level, wall, 8, raider, now) == Outcome.BROKEN, "the fourth breaks it");
            h.assertTrue(BlockDamage.hit(level, free, 8, raider, now) == Outcome.DAMAGED && BlockDamage.hit(level, free, 8, raider, now) == Outcome.BROKEN, "stone nothing guards still goes in two");
            // the owner's own shots are not slowed
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            BlockDamage.forget(level, wall);
            h.assertTrue(BlockDamage.hit(level, wall, 8, owner, now) == Outcome.DAMAGED && BlockDamage.taken(level, wall, now) == 8 && BlockDamage.hit(level, wall, 8, owner, now) == Outcome.BROKEN, "the owner's hits count whole");
            // a rule that speeds mining up adds nothing to a shot; one that forbids it stops the shot's damage
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            BlockDamage.forget(level, wall);
            slow[0] = 3f;
            h.assertTrue(BlockDamage.miningShare(level, wall, level.getBlockState(wall), raider) == 1 && BlockDamage.hit(level, wall, 8, raider, now) == Outcome.DAMAGED && BlockDamage.taken(level, wall, now) == 8, "a faster miner's shot counts whole and no more");
            forbid[0] = true;
            h.assertTrue(BlockDamage.miningShare(level, wall, level.getBlockState(wall), raider) == 0 && BlockDamage.hit(level, wall, 100, raider, now) == Outcome.NONE && BlockDamage.taken(level, wall, now) == 8 && level.getBlockState(wall).is(Blocks.STONE),
                    "where mining is forbidden a shot adds nothing");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(fortify);
            for (BlockPos pos : List.of(wall, free)) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                BlockDamage.forget(level, pos);
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "base_powers")
    public void a_weakened_shooters_shot_does_less_damage(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            h.assertTrue(WeaponsConfig.WEAKNESS_SHOT_DAMAGE.get() == 0.2, "the test server keeps a fifth a level");
            ServerPlayer p = player(h, new BlockPos(2, 2, 2));
            h.assertTrue(Firing.weaknessShare(p) == 1, "a shooter who is not weakened keeps the whole");
            for (String pattern : List.of("laser_pistol", "longshot_lance")) {
                ItemStack gun = weapon(pattern, pattern.equals("longshot_lance"));
                p.setItemInHand(InteractionHand.MAIN_HAND, gun);
                double sheet = Firing.sheetOf(gun).get(Stat.DAMAGE);
                p.removeAllEffects();
                h.assertTrue(Math.abs(fired(h, p, gun) - sheet) < 1e-6, pattern + ": unweakened, the shot carries the sheet's Damage " + sheet);
                // Ward's three strengths, and one past them
                double[] keeps = {0.8, 0.6, 0.4, 0.2, 0, 0};
                for (int level = 0; level < keeps.length; level++) {
                    p.removeAllEffects();
                    p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, level, true, false, true));
                    h.assertTrue(Math.abs(Firing.weaknessShare(p) - keeps[level]) < 1e-9, "Weakness " + (level + 1) + " leaves " + keeps[level] + ": " + Firing.weaknessShare(p));
                    double shot = fired(h, p, gun);
                    h.assertTrue(Math.abs(shot - sheet * keeps[level]) < 1e-6, pattern + " under Weakness " + (level + 1) + " fires " + sheet * keeps[level] + ", got " + shot);
                }
                // a level no potion has, which another mod might give: never more than the whole Damage
                p.removeAllEffects();
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, -3, true, false, true));
                h.assertTrue(Firing.weaknessShare(p) <= 1, "a Weakness below nothing adds no Damage: " + Firing.weaknessShare(p));
                // another effect is not Weakness
                p.removeAllEffects();
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 3));
                h.assertTrue(Math.abs(fired(h, p, gun) - sheet) < 1e-6, "Slowness takes nothing from a shot");
            }
            p.removeAllEffects();
            h.succeed();
        });
    }

    /** Fires the weapon as if fresh and returns the Damage its shot carries. */
    private static double fired(GameTestHelper h, ServerPlayer p, ItemStack gun) {
        for (String key : List.of(Firing.LAST_SHOT, Firing.HEAT, Firing.LOCKED_UNTIL, Firing.SHOT_CARRY)) gun.getTag().remove(key);
        if (!com.mrgregles.bsp_weapons.weapon.WeaponEnergy.holdsEnergy(gun)) gun.getTag().putInt(Firing.CHARGE, 6);
        gun.setDamageValue(0);
        h.assertTrue(Firing.tryFire(h.getLevel(), p, gun) == Firing.Refusal.NONE, "fired");
        List<LaserBoltEntity> shots = h.getLevel().getEntitiesOfClass(LaserBoltEntity.class, p.getBoundingBox().inflate(8)).stream().filter(b -> b.getOwner() == p).toList();
        h.assertTrue(shots.size() == 1, "one shot: " + shots.size());
        double damage = shots.get(0).damage();
        shots.forEach(net.minecraft.world.entity.Entity::discard);
        return damage;
    }
}
