package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.dummy.Readings;
import com.mrgregles.bsp_weapons.dummy.TestDummyEntity;
import com.mrgregles.bsp_weapons.item.TestDummyItem;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The Test Dummy's rules (D280, D282 to D284, D287, D290, D300, D303, D305): what a burst counts, a hit written down and
 * not taken, armour and what it stops, a shot of this mod's before and after armour, dressing by hand, picking up,
 * staying put, placing and the limit a chunk.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class DummyGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static AABB box(GameTestHelper h) {
        return new AABB(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(24, 10, 24)));
    }

    /** Removes the dummies and dropped items in this test's own space: the test world is kept between runs. */
    static void clear(GameTestHelper h) {
        h.getLevel().getEntitiesOfClass(TestDummyEntity.class, box(h)).forEach(TestDummyEntity::discard);
        h.getLevel().getEntitiesOfClass(ItemEntity.class, box(h)).forEach(ItemEntity::discard);
    }

    /** A dummy standing on a stone block of the test's own. */
    static TestDummyEntity dummy(GameTestHelper h, BlockPos at) {
        h.setBlock(at.below(), Blocks.STONE);
        TestDummyEntity d = ModEntities.TEST_DUMMY.get().create(h.getLevel());
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        d.moveTo(pos.x, pos.y, pos.z, 90f, 0f);
        h.getLevel().addFreshEntity(d);
        return d;
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f); // looks along +x
        return p;
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-3;
    }

    private static boolean sourceIs(TestDummyEntity d, String key) {
        return d.source().getContents() instanceof TranslatableContents t && t.getKey().equals("source." + BspWeapons.MODID + "." + key);
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void a_burst_counts_from_its_first_hit_and_ends_after_the_quiet_time(GameTestHelper h) {
        int quiet = 100;
        Readings r = new Readings();
        h.assertTrue(r.hits() == 0 && r.perSecond() == -1 && r.health(0, quiet) == 20 && r.downSeconds() == -1, "nothing yet");
        r.record(1000, 4, 4, false, quiet);
        h.assertTrue(r.hits() == 1 && r.last() == 4 && r.perSecond() == -1 && r.health(1000, quiet) == 16, "one hit: no rate yet, two hearts gone");
        r.record(1008, 4, 4, false, quiet);
        h.assertTrue(near(r.perSecond(), 10), "4 every 8 ticks is 10 a second from the second hit: " + r.perSecond());
        r.record(1016, 4, 4, true, quiet);
        h.assertTrue(near(r.perSecond(), 10) && r.total() == 12 && r.crit(), "and stays 10 a second: " + r.perSecond());
        r.record(1024, 4, 4, false, quiet);
        h.assertTrue(r.downSeconds() == -1 && !r.crit(), "four health left: not down");
        r.record(1032, 4, 6, false, quiet);
        h.assertTrue(r.health(1032, quiet) == 0 && near(r.downSeconds(), 1.6) && r.unarmoured() == 6, "the fifth hit empties the hearts 32 ticks after the first: " + r.downSeconds());
        r.record(1040, 4, 4, false, quiet);
        h.assertTrue(near(r.downSeconds(), 1.6) && r.hits() == 6, "a hit after that does not move the time");
        h.assertTrue(!r.quiet(1140, quiet) && r.health(1140, quiet) == 0, "the quiet time is not yet over at its last tick");
        h.assertTrue(r.quiet(1141, quiet) && r.health(1141, quiet) == 20 && r.hits() == 6 && r.last() == 4, "after it the hearts are whole and the figures stay");
        r.record(2000, 9, 9, false, quiet);
        h.assertTrue(r.hits() == 1 && r.total() == 9 && r.perSecond() == -1 && r.downSeconds() == -1 && r.health(2000, quiet) == 11, "the next hit starts a fresh burst");
        r.record(2000, 1, 1, false, quiet);
        h.assertTrue(r.perSecond() == -1, "two hits in one tick give no rate");
        r.record(2010, -5, Float.NaN, false, quiet);
        h.assertTrue(r.last() == 0 && r.unarmoured() == 0 && r.total() == 10, "a hit below nothing counts as nothing");
        r.record(2020, 3, 1, false, quiet);
        h.assertTrue(r.unarmoured() == 3, "the unarmoured figure is never below what got through");
        r.clear();
        h.assertTrue(r.hits() == 0 && r.health(2020, quiet) == 20, "cleared");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void a_hit_is_written_down_named_and_never_taken_from_the_dummy(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
        ServerPlayer p = player(h, new BlockPos(2, 2, 4));
        h.assertTrue(d.getMaxHealth() == 20 && d.hits() == 0 && d.hearts() == 20, "a new dummy has a player's health and no figures");
        h.assertTrue(d.hurt(level.damageSources().playerAttack(p), 7f), "a hit lands");
        h.assertTrue(d.hits() == 1 && d.lastHit() == 7 && d.unarmoured() == 7 && d.perSecond() == -1 && d.hearts() == 13 && d.total() == 7, "and is written down: " + d.lastHit());
        h.assertTrue(d.getHealth() == d.getMaxHealth() && d.isAlive(), "its own health is untouched");
        h.assertTrue(d.source().getString().equals(p.getName().getString()), "an empty-handed attacker is named: " + d.source().getString());
        // as on a player: inside half a second a smaller hit does nothing and a larger one adds the difference
        h.assertTrue(!d.hurt(level.damageSources().playerAttack(p), 5f) && d.hits() == 1, "a smaller hit straight after does nothing");
        h.assertTrue(d.hurt(level.damageSources().playerAttack(p), 10f) && d.hits() == 2 && d.lastHit() == 3, "a larger one adds the difference: " + d.lastHit());
        d.invulnerableTime = 0;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        d.hurt(level.damageSources().playerAttack(p), 8f);
        h.assertTrue(d.source().getString().equals(new ItemStack(Items.DIAMOND_SWORD).getHoverName().getString()), "the item in the attacker's hand is named: " + d.source().getString());
        d.invulnerableTime = 0;
        d.hurt(level.damageSources().lava(), 4f);
        h.assertTrue(sourceIs(d, "lava") && d.lastHit() == 4, "damage with nobody behind it is named by its kind: " + d.source());
        h.assertTrue(TestDummyEntity.plain("fallingBlock").equals("Falling block") && TestDummyEntity.plain("sonic_boom").equals("Sonic boom"), "a kind with no name of ours reads plainly");
        d.invulnerableTime = 0;
        d.hurt(level.damageSources().playerAttack(p), 1_000_000f);
        h.assertTrue(d.lastHit() == 1_000_000f && d.isAlive() && d.getHealth() == d.getMaxHealth() && d.hearts() == 0 && d.downSeconds() >= 0, "the largest hit is read whole and does not kill it");
        d.setHealth(0);
        h.assertTrue(d.isAlive(), "nothing sets its health to nothing");
        h.assertTrue(!d.shouldDropExperience() && !d.canBeSeenAsEnemy() && !d.canChangeDimensions(), "no experience, no mob's enemy, no portals");
        d.kill();
        h.assertTrue(d.isRemoved(), "a kill command removes it");
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box(h)).isEmpty(), "and it drops nothing");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dummy", timeoutTicks = 200)
    public void armour_takes_its_share_and_a_shot_of_this_mod_shows_both_figures(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            clear(h);
            ServerLevel level = h.getLevel();
            TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
            ServerPlayer p = player(h, new BlockPos(2, 2, 4));
            d.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            d.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            d.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            d.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            // armour counts from the next tick; a check that fails here fails the test
            h.runAfterDelay(2, () -> {
                h.assertTrue(d.getArmorValue() == 15, "full iron is 15 armour: " + d.getArmorValue());
                d.hurt(level.damageSources().playerAttack(p), 10f);
                float through = CombatRules.getDamageAfterAbsorb(10f, 15f, 0f);
                h.assertTrue(near(d.lastHit(), through) && near(through, 6) && d.unarmoured() == 10, "full iron lets 6 of 10 through, and the 10 is shown: " + d.lastHit());
                // a shot of this mod's: the pierced fifth whole, the rest through the armour, and the whole shot as the unarmoured figure
                d.invulnerableTime = 0;
                float shot = Damage.amountFor(d, 30, 20);
                d.expectUnarmoured(30);
                d.hurt(Damage.laser(level, null, p), shot);
                h.assertTrue(near(d.lastHit(), shot) && shot < 30 && d.unarmoured() == 30, "a shot of 30 with a fifth piercing: " + d.lastHit() + " of " + d.unarmoured());
                d.invulnerableTime = 0;
                d.hurt(level.damageSources().playerAttack(p), 10f);
                h.assertTrue(d.unarmoured() == 10, "the next hit is not taken for a shot");
                // armour is kept when the dummy is saved
                CompoundTag saved = new CompoundTag();
                d.saveWithoutId(saved);
                TestDummyEntity copy = ModEntities.TEST_DUMMY.get().create(level);
                copy.load(saved);
                h.assertTrue(copy.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE) && copy.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS) && copy.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                        && copy.getItemBySlot(EquipmentSlot.LEGS).is(Items.IRON_LEGGINGS), "a saved dummy keeps what it wears");
                // wear a hit or an enchantment puts on a worn piece is taken back off within a tick
                d.getItemBySlot(EquipmentSlot.CHEST).setDamageValue(40);
                // a piece that breaks (Thorns wears the piece it is on) is put back as it came
                ItemStack boots = d.getItemBySlot(EquipmentSlot.FEET);
                boots.setDamageValue(boots.getMaxDamage() - 1);
                boots.hurtAndBreak(2, d, e -> e.broadcastBreakEvent(EquipmentSlot.FEET));
                h.assertTrue(boots.isEmpty(), "the stack the game held has broken");
                ItemStack now = d.getItemBySlot(EquipmentSlot.FEET);
                h.assertTrue(now.is(Items.IRON_BOOTS) && now.getCount() == 1 && now.getDamageValue() == 0, "and the dummy wears the boots whole: " + now + " at " + now.getDamageValue());
                h.runAfterDelay(2, () -> {
                    h.assertTrue(d.getItemBySlot(EquipmentSlot.CHEST).getDamageValue() == 0, "worn armour takes no wear: " + d.getItemBySlot(EquipmentSlot.CHEST).getDamageValue());
                    h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box(h)).isEmpty(), "nothing fell from it");
                    d.discard();
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void a_kill_leaves_its_armour_and_thorns_and_difficulty_are_a_players(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
        ServerPlayer p = player(h, new BlockPos(7, 2, 4));
        Zombie zombie = EntityType.ZOMBIE.create(level);
        // damage that grows with difficulty is scaled as on a player; a player's own is not
        DamageSource bite = level.damageSources().mobAttack(zombie);
        h.assertTrue(TestDummyEntity.scaled(bite, 10, Difficulty.PEACEFUL) == 0 && TestDummyEntity.scaled(bite, 10, Difficulty.EASY) == 6 && TestDummyEntity.scaled(bite, 1, Difficulty.EASY) == 1
                && TestDummyEntity.scaled(bite, 10, Difficulty.NORMAL) == 10 && TestDummyEntity.scaled(bite, 10, Difficulty.HARD) == 15, "a mob's 10 is 0, 6, 10 and 15 by difficulty");
        h.assertTrue(TestDummyEntity.scaled(level.damageSources().playerAttack(p), 10, Difficulty.HARD) == 10 && TestDummyEntity.scaled(level.damageSources().lava(), 10, Difficulty.EASY) == 10, "a player's hit and lava are never scaled");
        float want = TestDummyEntity.scaled(bite, 10, level.getDifficulty());
        boolean landed = d.hurt(bite, 10f);
        h.assertTrue(want == 0 ? !landed && d.hits() == 0 : landed && d.lastHit() == want, "a mob's hit on the dummy reads as this world's difficulty makes it: " + d.lastHit() + " for " + want);
        // Thorns on what it wears hurts nobody; anyone else's Thorns is left alone
        ItemStack thorny = new ItemStack(Items.IRON_CHESTPLATE);
        thorny.enchant(Enchantments.THORNS, 3);
        d.setItemSlot(EquipmentSlot.CHEST, thorny);
        h.assertTrue(!ForgeHooks.onLivingAttack(zombie, level.damageSources().thorns(d), 4f), "a dummy's Thorns is refused on a mob");
        h.assertTrue(!ForgeHooks.onPlayerAttack(p, level.damageSources().thorns(d), 4f), "and on a player");
        h.assertTrue(ForgeHooks.onLivingAttack(zombie, level.damageSources().thorns(p), 4f) && ForgeHooks.onLivingAttack(zombie, level.damageSources().playerAttack(p), 4f), "a player's Thorns and an ordinary hit go through");
        // a kill command leaves what it wore
        d.kill();
        List<ItemEntity> left = level.getEntitiesOfClass(ItemEntity.class, box(h));
        h.assertTrue(d.isRemoved() && left.size() == 1 && ItemStack.isSameItemSameTags(left.get(0).getItem(), thorny), "killed, it leaves its chestplate and nothing else: " + left.size());
        left.forEach(ItemEntity::discard);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dummy_blast", timeoutTicks = 200)
    public void nothing_lifts_it_and_it_still_falls(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            clear(h);
            ServerLevel level = h.getLevel();
            TestDummyEntity d = dummy(h, new BlockPos(8, 2, 12));
            double y = d.getY();
            d.setDeltaMovement(1, 2, -1);
            h.assertTrue(d.getDeltaMovement().equals(Vec3.ZERO), "it takes no speed upward or sideways: " + d.getDeltaMovement());
            d.setDeltaMovement(0, -0.5, 0);
            h.assertTrue(d.getDeltaMovement().y == -0.5, "it takes speed downward");
            d.setDeltaMovement(Vec3.ZERO);
            d.move(MoverType.SELF, new Vec3(1, 1, 1));
            h.assertTrue(d.getY() == y && d.getX() == h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 2, 12))).x, "its own movement does not raise it");
            d.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 200, 3));
            level.explode(null, d.getX(), d.getY() - 0.2, d.getZ() + 1.5, 3f, Level.ExplosionInteraction.NONE);
            h.runAfterDelay(20, () -> {
                h.assertTrue(d.getY() <= y + 1e-6, "a blast beside it and Levitation leave it on the ground: " + (d.getY() - y));
                // the block under it goes: it falls
                h.setBlock(new BlockPos(8, 1, 12), Blocks.AIR);
                d.removeAllEffects();
                h.runAfterDelay(20, () -> {
                    h.assertTrue(d.getY() < y - 0.5, "with nothing under it, it falls: " + (d.getY() - y));
                    d.discard();
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void shots_of_this_mod_land_whole_inside_the_half_second(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
        ServerPlayer p = player(h, new BlockPos(2, 2, 4));
        for (int i = 0; i < 4; i++) h.assertTrue(d.hurt(Damage.laser(level, null, p), 5f), "shot " + (i + 1) + " of a burst in one tick lands");
        h.assertTrue(d.hits() == 4 && d.lastHit() == 5 && d.total() == 20, "four shots of 5 read 20 in all: " + d.total());
        h.assertTrue(d.hurt(Damage.slug(level, null, p), 3f) && d.hits() == 5 && d.lastHit() == 3, "a smaller slug straight after lands whole too");
        // an ordinary hit inside the half second does not
        h.assertTrue(!d.hurt(level.damageSources().playerAttack(p), 3f) && d.hits() == 5, "where an ordinary smaller hit does nothing");
        d.discard();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void creative_gets_the_old_piece_back_and_adventure_changes_nothing(GameTestHelper h) {
        clear(h);
        TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
        ServerPlayer p = player(h, new BlockPos(7, 2, 4));
        d.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        // the abilities a game mode gives are set by hand: a mock player's change of mode is not one every permissions mod can follow
        p.getAbilities().instabuild = true;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_CHESTPLATE));
        d.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(d.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE) && p.getMainHandItem().is(Items.DIAMOND_CHESTPLATE), "in creative the piece goes on and stays in the hand");
        h.assertTrue(p.getInventory().countItem(Items.IRON_CHESTPLATE) == 1, "and the piece it wore comes back: " + p.getInventory().countItem(Items.IRON_CHESTPLATE));
        // whoever may not build (adventure) dresses, strips and picks up nothing
        p.getInventory().clearContent();
        p.getAbilities().instabuild = false;
        p.getAbilities().mayBuild = false;
        h.assertTrue(!d.mayChange(p), "an adventure player may not change it");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HELMET));
        h.assertTrue(d.interact(p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && d.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && p.getMainHandItem().is(Items.IRON_HELMET), "their helmet stays in the hand");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setShiftKeyDown(true);
        h.assertTrue(d.interact(p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL && d.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "sneaking takes nothing off");
        h.assertTrue(!d.skipAttackInteraction(p) && !d.isRemoved(), "and their sneaking punch is a hit, not a pick-up");
        p.getAbilities().mayBuild = true;
        h.assertTrue(d.mayChange(p), "a survival player may");
        // the plate stands over the body, inside the space the game draws the dummy for
        AABB seen = d.getBoundingBoxForCulling();
        h.assertTrue(seen.maxY >= d.getY() + 4 && seen.minX <= d.getX() - 0.9 && seen.maxX >= d.getX() + 0.9 && seen.minY <= d.getY(), "the space it is drawn for covers the plate: " + seen);
        d.discard();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dummy_shot", timeoutTicks = 200)
    public void a_lance_fired_at_the_dummy_is_read_and_stops_there(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        for (int x = 1; x <= 20; x++) h.setBlock(new BlockPos(x, 1, 4), Blocks.STONE);
        TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
        ServerPlayer p = player(h, new BlockPos(2, 2, 4));
        boolean[] fired = {false};
        h.onEachTick(() -> {
            if (fired[0]) return;
            for (int x = 0; x <= 23; x++) if (!level.isPositionEntityTicking(h.absolutePos(new BlockPos(x, 3, 4)))) return;
            fired[0] = true;
            LaserBoltEntity bolt = new LaserBoltEntity(level, p, 12, 0, 40, 0x19D3B0);
            bolt.fly(new Vec3(2, 0, 0));
            level.addFreshEntity(bolt);
        });
        h.succeedWhen(() -> {
            h.assertTrue(d.hits() == 1 && d.lastHit() == 12 && d.unarmoured() == 12, "the lance's 12 is read: " + d.hits() + " hits, " + d.lastHit());
            h.assertTrue(level.getEntitiesOfClass(LaserBoltEntity.class, box(h)).stream().noneMatch(b -> b.getOwner() == p), "and the lance ends on the dummy");
            h.assertTrue(d.getHealth() == d.getMaxHealth(), "which keeps its health");
            d.discard();
        });
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void armour_goes_on_and_comes_off_by_hand_and_an_empty_hand_clears_the_figures(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
        ServerPlayer p = player(h, new BlockPos(7, 2, 4));
        d.hurt(level.damageSources().playerAttack(p), 5f);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        h.assertTrue(d.interact(p, InteractionHand.MAIN_HAND) == InteractionResult.PASS && d.hits() == 1, "something that is not worn does nothing");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_CHESTPLATE));
        h.assertTrue(d.interact(p, InteractionHand.OFF_HAND) == InteractionResult.PASS, "only the main hand dresses it");
        h.assertTrue(d.interact(p, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS, "a chestplate goes on");
        h.assertTrue(d.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE) && p.getMainHandItem().isEmpty(), "it is on the dummy and out of the hand");
        h.assertTrue(d.hits() == 0, "and the figures start again");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_CHESTPLATE));
        d.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(d.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE) && p.getMainHandItem().is(Items.IRON_CHESTPLATE), "a second chestplate swaps with the first");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HELMET));
        d.interact(p, InteractionHand.MAIN_HAND);
        d.invulnerableTime = 0;
        d.hurt(level.damageSources().playerAttack(p), 5f);
        h.assertTrue(d.hits() == 1 && p.getMainHandItem().isEmpty(), "hit again, hand empty");
        h.assertTrue(d.interact(p, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS && d.hits() == 0, "an empty hand clears the figures");
        h.assertTrue(d.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "and takes nothing off");
        p.setShiftKeyDown(true);
        d.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(p.getMainHandItem().is(Items.IRON_HELMET) && d.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && d.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "sneaking with an empty hand takes the topmost piece");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        d.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(p.getMainHandItem().is(Items.DIAMOND_CHESTPLATE), "then the next");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(d.interact(p, InteractionHand.MAIN_HAND) == InteractionResult.PASS, "and nothing when it wears nothing");
        d.discard();
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void a_sneaking_punch_picks_it_up_with_what_it_wears_and_any_other_punch_is_a_hit(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            clear(h);
            ServerLevel level = h.getLevel();
            TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
            ServerPlayer p = player(h, new BlockPos(7, 2, 4));
            d.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            h.assertTrue(!d.skipAttackInteraction(p) && !d.isRemoved(), "a standing player's punch is left to be a hit");
            p.setShiftKeyDown(true);
            h.assertTrue(d.skipAttackInteraction(p) && d.isRemoved(), "a sneaking player's punch picks it up");
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, box(h));
            h.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(ModItems.TEST_DUMMY.get())) && drops.stream().anyMatch(e -> e.getItem().is(Items.IRON_HELMET)) && drops.size() == 2,
                    "its item and its helmet lie there: " + drops.size());
            clear(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "dummy_blast", timeoutTicks = 200)
    public void it_stays_where_it_stands_and_is_solid(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            clear(h);
            ServerLevel level = h.getLevel();
            TestDummyEntity d = dummy(h, new BlockPos(8, 2, 8));
            double x = d.getX(), z = d.getZ();
            h.assertTrue(d.canBeCollidedWith() && !d.isPushable() && !d.isPushedByFluid(), "solid to players, pushed by nothing");
            h.assertTrue(!d.startRiding(h.spawn(net.minecraft.world.entity.EntityType.MINECART, new BlockPos(12, 2, 12)), true), "it rides nothing");
            d.knockback(5, 1, 0);
            d.push(1, 0.2, 1);
            d.setDeltaMovement(1, 0, 1);
            level.explode(null, x + 1.5, d.getY() + 1, z, 3f, Level.ExplosionInteraction.NONE);
            h.assertTrue(d.hits() == 1 && d.lastHit() > 0 && sourceIs(d, "explosion"), "a blast beside it is read: " + d.hits() + ", " + d.source());
            h.runAfterDelay(20, () -> {
                h.assertTrue(d.getX() == x && d.getZ() == z, "a second later it has not moved: " + (d.getX() - x) + ", " + (d.getZ() - z));
                h.assertTrue(d.isAlive() && d.getHealth() == d.getMaxHealth(), "and is whole");
                level.getEntitiesOfClass(net.minecraft.world.entity.vehicle.AbstractMinecart.class, box(h)).forEach(net.minecraft.world.entity.Entity::discard);
                d.discard();
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void a_critical_hit_is_marked(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            clear(h);
            ServerLevel level = h.getLevel();
            TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
            ServerPlayer p = player(h, new BlockPos(7, 2, 4));
            d.hurt(level.damageSources().playerAttack(p), 4f);
            h.assertTrue(!d.lastWasCritical(), "a plain hit is not marked");
            d.invulnerableTime = 0;
            net.minecraftforge.common.ForgeHooks.getCriticalHit(p, d, true, 1.5f); // what the game asks before a falling player's hit lands
            d.hurt(level.damageSources().playerAttack(p), 6f);
            h.assertTrue(d.lastWasCritical(), "a critical melee hit is marked");
            d.invulnerableTime = 0;
            d.hurt(level.damageSources().playerAttack(p), 4f);
            h.assertTrue(!d.lastWasCritical(), "and the hit after it is not");
            d.invulnerableTime = 0;
            Arrow arrow = new Arrow(level, p);
            arrow.setCritArrow(true);
            d.hurt(level.damageSources().arrow(arrow, p), 9f);
            h.assertTrue(d.lastWasCritical() && d.lastHit() == 9, "a fully drawn arrow is marked");
            d.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "dummy_slow", timeoutTicks = 300)
    public void an_effect_ticks_as_hits_and_the_hearts_fill_when_the_burst_ends(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        TestDummyEntity withered = dummy(h, new BlockPos(8, 2, 4)), struck = dummy(h, new BlockPos(8, 2, 12));
        withered.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
        struck.hurt(level.damageSources().generic(), 6f);
        h.assertTrue(struck.hearts() == 14, "three hearts gone");
        h.assertTrue(WeaponsConfig.DUMMY_QUIET_SECONDS.get() == 5, "the quiet time is five seconds");
        h.succeedWhen(() -> {
            h.assertTrue(withered.hits() >= 2 && sourceIs(withered, "wither") && withered.perSecond() > 0, "Wither ticks as hits with a rate: " + withered.hits());
            h.assertTrue(withered.getHealth() == withered.getMaxHealth(), "and takes nothing from the dummy");
            h.assertTrue(struck.hearts() == 20 && struck.hits() == 1 && struck.lastHit() == 6, "five seconds after its hit the other's hearts are whole and its figures stay: " + struck.hearts());
            withered.discard();
            struck.discard();
        });
    }

    @GameTest(template = EMPTY, batch = "dummy_numbers")
    public void a_hit_is_told_to_those_near_with_where_it_landed(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            clear(h);
            ServerLevel level = h.getLevel();
            TestDummyEntity d = dummy(h, new BlockPos(8, 2, 4));
            ServerPlayer p = player(h, new BlockPos(5, 2, 4)); // west of it, looking at it
            Vec3 melee = d.struckAt(level.damageSources().playerAttack(p));
            h.assertTrue(near(melee.x, d.getBoundingBox().minX) && near(melee.y, p.getEyeY()) && near(melee.z, d.getZ()), "a punch lands on the side facing the attacker, at eye height: " + melee);
            Arrow arrow = new Arrow(level, p);
            arrow.setPos(d.getX() - 0.5, d.getY() + 0.4, d.getZ() + 0.1);
            Vec3 shot = d.struckAt(level.damageSources().arrow(arrow, p));
            h.assertTrue(near(shot.x, d.getBoundingBox().minX) && near(shot.y, d.getY() + 0.4) && near(shot.z, d.getZ() + 0.1), "an arrow lands where it is: " + shot);
            Vec3 fire = d.struckAt(level.damageSources().lava());
            h.assertTrue(near(fire.x, d.getX()) && fire.y > d.getY() + 1 && fire.y < d.getY() + 1.8, "damage with nothing behind it shows at the chest");
            // the packet: what is sent arrives the same, and nonsense is not shown
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            var sent = new com.mrgregles.bsp_weapons.network.DummyHitPacket(d.getId(), 12.5f, true, -0.3f, 1.2f, 0.1f);
            sent.encode(buf);
            h.assertTrue(com.mrgregles.bsp_weapons.network.DummyHitPacket.decode(buf).equals(sent) && sent.sound(), "a hit reads back as it was written");
            h.assertTrue(!new com.mrgregles.bsp_weapons.network.DummyHitPacket(1, Float.NaN, false, 0, 0, 0).sound() && !new com.mrgregles.bsp_weapons.network.DummyHitPacket(1, 3, false, Float.POSITIVE_INFINITY, 0, 0).sound()
                    && !new com.mrgregles.bsp_weapons.network.DummyHitPacket(1, -1, false, 0, 0, 0).sound(), "an amount or a place that is no number is not shown");
            // the figures a client keeps: a bounded number, each for under a second
            com.mrgregles.bsp_weapons.dummy.HitNumbers.clear();
            long now = 1_000_000;
            for (int i = 0; i < 100; i++) com.mrgregles.bsp_weapons.dummy.HitNumbers.add(i % 2, i, false, 0, 1, 0, now);
            h.assertTrue(com.mrgregles.bsp_weapons.dummy.HitNumbers.count(now) == com.mrgregles.bsp_weapons.dummy.HitNumbers.MAX, "no more than 64 are kept");
            var mine = com.mrgregles.bsp_weapons.dummy.HitNumbers.of(1, now);
            h.assertTrue(mine.size() == 32 && mine.get(mine.size() - 1).amount() == 99, "a dummy's own are found, the newest kept: " + mine.size());
            h.assertTrue(com.mrgregles.bsp_weapons.dummy.HitNumbers.count(now + com.mrgregles.bsp_weapons.dummy.HitNumbers.LIFE) == 64 && com.mrgregles.bsp_weapons.dummy.HitNumbers.count(now + com.mrgregles.bsp_weapons.dummy.HitNumbers.LIFE + 1) == 0, "and all are gone after 900 milliseconds");
            d.discard();
            h.succeed();
        });
    }

    private static UseOnContext use(GameTestHelper h, ServerPlayer p, ItemStack stack, BlockPos on, Direction face) {
        BlockPos abs = h.absolutePos(on);
        return new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), face, abs, false));
    }

    @GameTest(template = EMPTY, batch = "dummy")
    public void the_item_places_a_dummy_facing_the_player_where_there_is_room(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        h.setBlock(new BlockPos(8, 1, 16), Blocks.STONE);
        ServerPlayer p = player(h, new BlockPos(5, 2, 16));
        ItemStack stack = new ItemStack(ModItems.TEST_DUMMY.get(), 4);
        h.assertTrue(ModItems.TEST_DUMMY.get().useOn(use(h, p, stack, new BlockPos(8, 1, 16), Direction.DOWN)) == InteractionResult.FAIL && stack.getCount() == 4, "not on a block's underside");
        h.assertTrue(ModItems.TEST_DUMMY.get().useOn(use(h, p, stack, new BlockPos(8, 1, 16), Direction.UP)).consumesAction() && stack.getCount() == 3, "used on a block's top, one is placed");
        List<TestDummyEntity> placed = level.getEntitiesOfClass(TestDummyEntity.class, box(h));
        h.assertTrue(placed.size() == 1 && placed.get(0).blockPosition().equals(h.absolutePos(new BlockPos(8, 2, 16))), "it stands on that block");
        h.assertTrue(placed.get(0).getYRot() == 90f, "turned to the player who looks along +x: " + placed.get(0).getYRot());
        h.assertTrue(ModItems.TEST_DUMMY.get().useOn(use(h, p, stack, new BlockPos(8, 1, 16), Direction.UP)) == InteractionResult.FAIL && stack.getCount() == 3, "no second one in the same place");
        h.setBlock(new BlockPos(10, 1, 16), Blocks.STONE);
        h.setBlock(new BlockPos(10, 3, 16), Blocks.STONE);
        h.assertTrue(ModItems.TEST_DUMMY.get().useOn(use(h, p, stack, new BlockPos(10, 1, 16), Direction.UP)) == InteractionResult.FAIL && stack.getCount() == 3, "nor where a block is in the way of its head");
        clear(h);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dummy_limit")
    public void a_chunk_takes_eight_dummies_and_no_more(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos chunk = new ChunkPos(h.absolutePos(new BlockPos(12, 2, 12)));
        AABB whole = new AABB(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(), chunk.getMaxBlockX() + 1, level.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1);
        level.getEntitiesOfClass(TestDummyEntity.class, whole).forEach(TestDummyEntity::discard);
        clear(h);
        List<BlockPos> spots = new ArrayList<>();
        for (int x = 2; x <= 21 && spots.size() < 9; x += 2) for (int z = 2; z <= 21 && spots.size() < 9; z += 2)
            if (new ChunkPos(h.absolutePos(new BlockPos(x, 2, z))).equals(chunk)) spots.add(new BlockPos(x, 1, z));
        h.assertTrue(spots.size() == 9, "nine spots of the test's own in one chunk: " + spots.size());
        h.assertTrue(WeaponsConfig.DUMMIES_PER_CHUNK.get() == 8, "the limit is eight");
        ServerPlayer p = player(h, new BlockPos(1, 2, 1));
        ItemStack stack = new ItemStack(ModItems.TEST_DUMMY.get(), 16);
        for (BlockPos spot : spots) h.setBlock(spot, Blocks.STONE);
        for (int i = 0; i < 8; i++) h.assertTrue(ModItems.TEST_DUMMY.get().useOn(use(h, p, stack, spots.get(i), Direction.UP)).consumesAction(), "dummy " + (i + 1) + " is placed");
        h.assertTrue(TestDummyItem.inChunk(level, h.absolutePos(spots.get(0))) == 8 && stack.getCount() == 8, "eight stand in the chunk");
        h.assertTrue(ModItems.TEST_DUMMY.get().useOn(use(h, p, stack, spots.get(8), Direction.UP)) == InteractionResult.FAIL && stack.getCount() == 8, "the ninth is refused and stays in the hand");
        level.getEntitiesOfClass(TestDummyEntity.class, whole).get(0).pickUp(false);
        h.assertTrue(ModItems.TEST_DUMMY.get().useOn(use(h, p, stack, spots.get(8), Direction.UP)).consumesAction(), "with one picked up there is room again");
        level.getEntitiesOfClass(TestDummyEntity.class, whole).forEach(TestDummyEntity::discard);
        clear(h);
        h.succeed();
    }
}
