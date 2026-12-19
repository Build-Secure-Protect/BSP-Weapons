package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.target.RangeTargetBlock;
import com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity;
import com.mrgregles.bsp_weapons.weapon.Blast;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WP-13c, the Siege Launcher's blast (D515, D522 to D528, D541): who it hurts and how much, how far it throws them, the
 * blocks it breaks, drops, cracks and spares, the mods that stop or spare it, and the Range Target that reads it.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class BlastGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** Where a blast this test sets off is stopped, as a region forbidding such blasts would; and what a mod spares from one. */
    private static final Set<BlockPos> STOP_AT = ConcurrentHashMap.newKeySet(), SPARE_BLOCKS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> SPARE_ENTITIES = ConcurrentHashMap.newKeySet();

    static {
        MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Start e) -> {
            if (STOP_AT.contains(BlockPos.containing(e.getExplosion().getPosition()))) e.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            e.getAffectedBlocks().removeIf(SPARE_BLOCKS::contains);
            e.getAffectedEntities().removeIf(x -> SPARE_ENTITIES.contains(x.getUUID()));
        });
    }

    /** A test's player, in the given mode, in the level so a blast's search finds them, safe from nothing. */
    private static ServerPlayer player(GameTestHelper h, Vec3 at, GameType mode) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 abs = h.absoluteVec(at);
        p.moveTo(abs.x, abs.y, abs.z, 0, 0);
        TestPlayers.setMode(p, mode);
        try { // a new player cannot be hurt for its first three seconds, which only the full player tick counts down
            java.lang.reflect.Field spawnSafe = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            spawnSafe.setAccessible(true);
            spawnSafe.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("the test cannot end its player's spawn safety", e);
        }
        h.getLevel().addNewPlayer(p);
        return p;
    }

    /** A still pig with a hundred health, its box's lowest corner nearest the middle of the test at a relative place. */
    private static Pig pig(GameTestHelper h, Vec3 at) {
        Pig pig = h.spawn(EntityType.PIG, at);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        pig.setHealth(100);
        return pig;
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-3;
    }

    private static List<ItemEntity> items(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24))));
    }

    private static int count(List<ItemEntity> items, net.minecraft.world.item.Item item) {
        return items.stream().filter(i -> i.getItem().is(item)).mapToInt(i -> i.getItem().getCount()).sum();
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 100)
    public void the_blast_hurts_whole_near_the_burst_a_quarter_at_the_edge_and_its_shooter_half_and_throws_them_away(GameTestHelper h) {
        h.assertTrue(near(Blast.share(0, 5), 1) && near(Blast.share(1, 5), 1) && near(Blast.share(3, 5), 0.625) && near(Blast.share(5, 5), 0.25),
                "whole within a block, falling to a quarter at the edge");
        h.assertTrue(near(Blast.thrown(0.5, 5), 3.5) && near(Blast.thrown(3, 5), 2.25) && near(Blast.thrown(5, 5), 1), "thrown 3.5 blocks near it, 1 at the edge");
        TestPlayers.removeMobs(h);
        Vec3 burst = new Vec3(12.5, 2.5, 12.5);
        // the burst inside the first pig; the second's side 3 blocks off; the third 6 blocks off, outside a blast of 5
        Pig inside = pig(h, new Vec3(12.5, 2, 12.5)), three = pig(h, new Vec3(15.95, 2, 12.5)), outside = pig(h, new Vec3(6.05, 2, 12.5));
        // the shooter 2 blocks off, in adventure mode so the blast breaks nothing of the test's ground
        ServerPlayer p = player(h, new Vec3(12.5, 2, 10.2), GameType.ADVENTURE);
        net.minecraft.world.entity.decoration.ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, new Vec3(12.5, 2, 14.5));
        stand.setNoGravity(true);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(inside.tickCount >= 2 && three.tickCount >= 2 && outside.tickCount >= 2, "the pigs here are ticking")).thenExecute(() -> {
            boolean pvp = h.getLevel().getServer().isPvpAllowed();
            h.getLevel().getServer().setPvpAllowed(true); // the test server has PvP off, and a player hurts even themselves only where it is on
            try {
                float health = p.getHealth();
                Blast.Result r = Blast.detonate(h.getLevel(), h.absoluteVec(burst), 5, null, p, 8, 0);
                h.assertTrue(!r.stopped() && r.hurt().contains(inside) && r.hurt().contains(three) && r.hurt().contains(p) && !r.hurt().contains(outside), "the three within reach are hurt: " + r.hurt().size());
                h.assertTrue(near(inside.getHealth(), 92), "whole at the burst: " + (100 - inside.getHealth()));
                h.assertTrue(near(three.getHealth(), 95), "five eighths 3 blocks off: " + (100 - three.getHealth()));
                h.assertTrue(near(outside.getHealth(), 100), "nothing past the edge");
                h.assertTrue(near(p.getHealth(), health - 8 * Blast.share(2, 5) * Blast.SHOOTER_SHARE), "its shooter half of their share: " + (health - p.getHealth()));
                var source = three.getLastDamageSource();
                h.assertTrue(source != null && source.is(Damage.BLAST) && source.is(DamageTypeTags.IS_EXPLOSION) && source.getEntity() == p,
                        "dealt as the shooter's blast, an explosion to every rule that asks");
                h.assertTrue(source.getLocalizedDeathMessage(three).getContents() instanceof TranslatableContents t && t.getKey().equals("death.attack.bsp_weapons.blast"), "with the blast's own death line");
                h.assertTrue(three.getDeltaMovement().x > 0.3 && p.getDeltaMovement().z < -0.3 && p.hurtMarked, "each thrown away from the burst: " + three.getDeltaMovement() + ", " + p.getDeltaMovement());
                h.assertTrue(outside.getDeltaMovement().lengthSqr() < 1e-6, "and nothing past the edge is moved");
                h.assertTrue(stand.isAlive() && !r.hurt().contains(stand), "an armour stand stands where its shooter may not break blocks");
            } finally {
                stand.discard();
                h.getLevel().getServer().setPvpAllowed(pvp);
                p.discard();
                for (Pig x : List.of(inside, three, outside)) x.discard();
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 100)
    public void the_blast_breaks_soft_blocks_and_drops_them_cracks_hard_ones_and_spares_what_holds_things(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            items(h).forEach(Entity::discard);
            BlockPos stone = new BlockPos(12, 5, 14), cobble = new BlockPos(12, 5, 10), planks = new BlockPos(13, 5, 12), tnt = new BlockPos(12, 7, 12),
                    obsidian = new BlockPos(10, 5, 12), chest = new BlockPos(12, 5, 15), bedrock = new BlockPos(14, 4, 12), far = new BlockPos(12, 5, 17);
            h.setBlock(stone, Blocks.STONE);
            h.setBlock(cobble, Blocks.COBBLESTONE);
            h.setBlock(planks, Blocks.OAK_PLANKS);
            h.setBlock(tnt, Blocks.TNT);
            h.setBlock(obsidian, Blocks.OBSIDIAN);
            h.setBlock(chest, Blocks.CHEST);
            h.setBlock(bedrock, Blocks.BEDROCK);
            h.setBlock(far, Blocks.STONE);
            ((Container) h.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 3));
            ServerPlayer p = player(h, new Vec3(2.5, 2, 2.5), GameType.SURVIVAL);
            net.minecraft.world.entity.decoration.ArmorStand stand = h.spawn(EntityType.ARMOR_STAND, new Vec3(11.5, 5, 11.5));
            stand.setNoGravity(true);
            try {
                // with the server's switch for blocks off, the blast breaks and cracks nothing
                BlockDamage.switchOffForTest(true);
                Blast.Result off;
                try {
                    off = Blast.detonate(level, h.absoluteVec(new Vec3(12.5, 5.5, 12.5)), 4, null, p, 1, 40); // a hit of 1 for the armour stand
                } finally {
                    BlockDamage.switchOffForTest(false);
                }
                h.assertTrue(off.broken().isEmpty() && off.damaged().isEmpty() && h.getBlockState(stone).is(Blocks.STONE), "with weapons' block damage switched off nothing is broken or cracked");
                h.assertTrue(!stand.isAlive(), "an armour stand is broken where its shooter may break blocks");
                Blast.Result r = Blast.detonate(level, h.absoluteVec(new Vec3(12.5, 5.5, 12.5)), 4, null, p, 0, 40);
                for (BlockPos soft : List.of(stone, cobble, planks, tnt))
                    h.assertTrue(h.getBlockState(soft).isAir() && r.broken().contains(h.absolutePos(soft)), "a block of resistance up to 6 breaks in one blast: " + soft);
                h.assertTrue(r.broken().size() == 4, "and only those: " + r.broken().size());
                h.assertTrue(level.getEntitiesOfClass(PrimedTnt.class, new AABB(h.absolutePos(tnt)).inflate(3)).isEmpty(), "the TNT is not set off");
                List<ItemEntity> dropped = items(h);
                h.assertTrue(count(dropped, Items.COBBLESTONE) == 2 && count(dropped, Items.OAK_PLANKS) == 1 && count(dropped, Items.TNT) == 1,
                        "every broken block drops, stone its cobblestone though no pick broke it: " + dropped.stream().map(i -> i.getItem().toString()).toList());
                h.assertTrue(dropped.stream().filter(i -> i.getItem().is(Items.COBBLESTONE)).count() == 1, "in one stack, not one a block");
                long now = level.getGameTime();
                h.assertTrue(h.getBlockState(obsidian).is(Blocks.OBSIDIAN) && near(BlockDamage.taken(level, h.absolutePos(obsidian), now), 40 * Blast.share(2, 4)), "obsidian is cracked by its share: " + BlockDamage.taken(level, h.absolutePos(obsidian), now));
                double needed = BlockDamage.needed(Blocks.CHEST.defaultBlockState()), taken = BlockDamage.taken(level, h.absolutePos(chest), now);
                h.assertTrue(h.getBlockState(chest).is(Blocks.CHEST) && taken < needed && taken > needed * 0.99 && ((Container) h.getBlockEntity(chest)).getItem(0).getCount() == 3,
                        "the chest stands, full, cracked as far as its last crack though the blast was more than enough: " + taken + " of " + needed);
                h.assertTrue(h.getBlockState(bedrock).is(Blocks.BEDROCK) && h.getBlockState(far).is(Blocks.STONE), "bedrock and the stone past the edge stand");
                h.assertTrue(BlockDamage.hit(level, h.absolutePos(chest), 1, p) == BlockDamage.Outcome.BROKEN, "the next hit that may break the chest does");
            } finally {
                p.discard();
                stand.discard();
                for (BlockPos b : List.of(stone, cobble, planks, tnt, obsidian, chest, bedrock, far)) {
                    h.setBlock(b, Blocks.AIR);
                    BlockDamage.forget(level, h.absolutePos(b));
                }
                items(h).forEach(Entity::discard);
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 100)
    public void a_blast_nobody_is_behind_hurts_hostile_creatures_only_and_breaks_nothing(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        Pig pig = pig(h, new Vec3(12.5, 2, 12.5));
        net.minecraft.world.entity.monster.Zombie husk = h.spawn(EntityType.HUSK, new Vec3(11.5, 2, 13.5));
        husk.setNoAi(true);
        husk.setNoGravity(true);
        ServerPlayer p = player(h, new Vec3(13.5, 2, 13.5), GameType.SURVIVAL);
        h.setBlock(new BlockPos(11, 2, 12), Blocks.STONE);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(pig.tickCount >= 2 && husk.tickCount >= 2, "the pig and the husk are ticking")).thenExecute(() -> {
            try {
                float health = p.getHealth(), huskHealth = husk.getHealth();
                Blast.Result r = Blast.detonate(h.getLevel(), h.absoluteVec(new Vec3(12.5, 2.5, 12.5)), 4, null, null, 8, 40);
                h.assertTrue(r.hurt().contains(husk) && husk.getHealth() < huskHealth && husk.getLastDamageSource().is(DamageTypeTags.IS_EXPLOSION) && husk.getLastDamageSource().getEntity() == null,
                        "a hostile creature is hurt, by the game's own explosion that names nobody");
                h.assertTrue(!r.hurt().contains(pig) && near(pig.getHealth(), 100), "a pig is not: no shooter is behind it to be asked whether they may");
                h.assertTrue(!r.hurt().contains(p) && p.getHealth() == health, "a player is not: no shooter may hurt them");
                h.assertTrue(r.broken().isEmpty() && r.damaged().isEmpty() && h.getBlockState(new BlockPos(11, 2, 12)).is(Blocks.STONE), "and no block is broken or cracked");
            } finally {
                p.discard();
                pig.discard();
                husk.discard();
                h.setBlock(new BlockPos(11, 2, 12), Blocks.AIR);
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 100)
    public void a_blast_stopped_where_it_goes_off_does_nothing_and_what_a_mod_spares_is_spared(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        // all of it a block up, so the blast reaches nothing of the test's floor
        Pig a = pig(h, new Vec3(6.5, 3, 6.5)), b = pig(h, new Vec3(8.5, 3, 6.5));
        BlockPos stoneA = new BlockPos(6, 4, 8), stoneB = new BlockPos(7, 4, 8), target = new BlockPos(8, 4, 8);
        h.setBlock(target, ModBlocks.RANGE_TARGET.get().defaultBlockState().setValue(RangeTargetBlock.FACING, Direction.NORTH));
        h.setBlock(stoneA, Blocks.STONE);
        h.setBlock(stoneB, Blocks.STONE);
        ServerPlayer p = player(h, new Vec3(20.5, 2, 20.5), GameType.SURVIVAL);
        Vec3 burst = h.absoluteVec(new Vec3(7.5, 4.5, 7.5));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(a.tickCount >= 2 && b.tickCount >= 2, "the pigs are ticking")).thenExecute(() -> {
            try {
                STOP_AT.add(BlockPos.containing(burst));
                Blast.Result stopped = Blast.detonate(h.getLevel(), burst, 3, null, p, 8, 40);
                STOP_AT.remove(BlockPos.containing(burst));
                h.assertTrue(stopped.stopped() && near(a.getHealth(), 100) && near(b.getHealth(), 100) && h.getBlockState(stoneA).is(Blocks.STONE) && h.getBlockState(stoneB).is(Blocks.STONE),
                        "stopped where it goes off (a region forbidding such blasts): nothing is hurt or broken");
                SPARE_BLOCKS.add(h.absolutePos(stoneA));
                SPARE_BLOCKS.add(h.absolutePos(target));
                SPARE_ENTITIES.add(a.getUUID());
                Blast.Result spared = Blast.detonate(h.getLevel(), burst, 3, null, p, 8, 40);
                h.assertTrue(!spared.stopped() && h.getBlockState(stoneA).is(Blocks.STONE) && h.getBlockState(stoneB).isAir(), "a block a mod takes out of the blast (Fortify, a region) stands; the one beside it breaks");
                h.assertTrue(near(a.getHealth(), 100) && b.getHealth() < 100, "and a creature it takes out is unhurt; the other is not");
                h.assertTrue(((RangeTargetBlockEntity) h.getBlockEntity(target)).hits() == 0, "a Range Target it takes out reads nothing");
            } finally {
                STOP_AT.remove(BlockPos.containing(burst));
                SPARE_BLOCKS.remove(h.absolutePos(stoneA));
                SPARE_BLOCKS.remove(h.absolutePos(target));
                h.setBlock(target, Blocks.AIR);
                SPARE_ENTITIES.remove(a.getUUID());
                p.discard();
                a.discard();
                b.discard();
                h.setBlock(stoneA, Blocks.AIR);
                h.setBlock(stoneB, Blocks.AIR);
                items(h).forEach(Entity::discard);
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 200)
    public void a_creature_is_thrown_about_as_far_as_the_blast_says(GameTestHelper h) {
        // the motion goes in whole ticks, so a strength lands within a few hundredths of the distance asked, not on it
        h.assertTrue(Math.abs(Blast.throwDistance(Blast.strengthFor(1)) - 1) < 0.1 && Math.abs(Blast.throwDistance(Blast.strengthFor(3.5)) - 3.5) < 0.1,
                "the strength found throws as far as asked, by the game's own motion: " + Blast.throwDistance(Blast.strengthFor(1)) + ", " + Blast.throwDistance(Blast.strengthFor(3.5)));
        TestPlayers.removeMobs(h);
        for (int x = 2; x <= 22; x++) h.setBlock(new BlockPos(x, 1, 4), Blocks.STONE);
        // a pig that stands still on stone, its motion its own: no wandering, gravity and friction as ever
        Pig pig = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 4.5));
        pig.goalSelector.removeAllGoals(g -> true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        pig.setHealth(100);
        ServerPlayer p = player(h, new Vec3(2.5, 2, 20.5), GameType.ADVENTURE);
        double[] from = new double[1];
        double expected = Blast.thrown(1.55, 5); // the burst a block and a half from the pig's side
        h.startSequence().thenWaitUntil(() -> h.assertTrue(pig.tickCount >= 10 && pig.onGround(), "the pig stands on the stone")).thenExecute(() -> {
            from[0] = pig.getX();
            Blast.Result r = Blast.detonate(h.getLevel(), h.absoluteVec(new Vec3(6.5, 2.45, 4.5)), 5, null, p, 1, 0);
            h.assertTrue(r.hurt().contains(pig), "the pig is hit");
        }).thenIdle(60).thenExecute(() -> {
            try {
                double moved = pig.getX() - from[0];
                h.assertTrue(Math.abs(moved - expected) < 0.5, "thrown about " + expected + " blocks, came to rest " + moved + " away");
            } finally {
                p.discard();
                pig.discard();
                for (int x = 2; x <= 22; x++) h.setBlock(new BlockPos(x, 1, 4), Blocks.AIR);
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 100)
    public void a_blast_cracks_no_more_than_its_most_and_the_store_of_cracks_drops_its_oldest_when_full(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            Vec3 centre = new Vec3(12.5, 5.5, 12.5);
            // obsidian, with a heart of bedrock (the 33 blocks within two of the burst), which no blast cracks
            for (int x = 8; x <= 16; x++) for (int y = 2; y <= 9; y++) for (int z = 8; z <= 16; z++)
                h.setBlock(new BlockPos(x, y, z), Vec3.atCenterOf(new BlockPos(x, y, z)).distanceTo(centre) <= 2 ? Blocks.BEDROCK : Blocks.OBSIDIAN);
            ServerPlayer p = player(h, new Vec3(2.5, 2, 2.5), GameType.SURVIVAL);
            try {
                Blast.Result r = Blast.detonate(level, h.absoluteVec(centre), 4, null, p, 0, 40);
                h.assertTrue(r.damaged().size() == Blast.MAX_CRACKED && r.broken().isEmpty(), "a blast in obsidian cracks its most, the bedrock it cannot crack taking none of them: " + r.damaged().size());
                h.assertTrue(r.damaged().stream().allMatch(b -> level.getBlockState(b).is(Blocks.OBSIDIAN)), "all of them obsidian");
                double nearest = r.damaged().stream().mapToDouble(b -> Vec3.atCenterOf(b).distanceTo(h.absoluteVec(new Vec3(12.5, 5.5, 12.5)))).max().orElse(99);
                h.assertTrue(nearest <= 3.4, "the nearest: the farthest cracked is " + nearest + " off");
                for (int x = 8; x <= 16; x++) for (int y = 2; y <= 9; y++) for (int z = 8; z <= 16; z++) BlockDamage.forget(level, h.absolutePos(new BlockPos(x, y, z)));
                // a store of two: a third block's hit drops the oldest
                BlockDamage.limitForTest(2);
                long now = level.getGameTime();
                BlockPos one = h.absolutePos(new BlockPos(8, 2, 8)), two = h.absolutePos(new BlockPos(9, 2, 8)), three = h.absolutePos(new BlockPos(10, 2, 8));
                try {
                    // stamped well back, so a total another test made this tick is newer and goes first as one that is not yet due
                    BlockDamage.hit(level, one, 5, p, now - 100);
                    BlockDamage.hit(level, two, 5, p, now - 99);
                    h.assertTrue(BlockDamage.hit(level, three, 5, p, now) == BlockDamage.Outcome.DAMAGED, "the third is cracked though the store was full");
                    h.assertTrue(BlockDamage.taken(level, one, now) == 0 && BlockDamage.taken(level, two, now) == 5 && BlockDamage.taken(level, three, now) == 5, "and the oldest is dropped");
                } finally {
                    BlockDamage.limitForTest(0);
                }
            } finally {
                p.discard();
                for (int x = 8; x <= 16; x++) for (int y = 2; y <= 9; y++) for (int z = 8; z <= 16; z++) {
                    BlockDamage.forget(level, h.absolutePos(new BlockPos(x, y, z)));
                    h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 200)
    public void a_rocket_sets_its_blast_off_where_it_bursts_and_a_range_target_reads_it(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            items(h).forEach(Entity::discard);
            BlockPos wall = new BlockPos(14, 6, 12), target = new BlockPos(14, 6, 14); // high enough that the blast reaches nothing of the test's floor
            h.setBlock(wall, Blocks.STONE);
            h.setBlock(target, ModBlocks.RANGE_TARGET.get().defaultBlockState().setValue(RangeTargetBlock.FACING, Direction.WEST));
            ServerPlayer p = player(h, new Vec3(2.5, 2, 12.5), GameType.SURVIVAL);
            RocketEntity rocket = new RocketEntity(level, p, 16, 40, 0x19D3B0, 4);
            rocket.blockDamage(20);
            Vec3 from = h.absoluteVec(new Vec3(8.5, 6.5, 12.5));
            rocket.setPos(from.x, from.y, from.z);
            rocket.fly(new Vec3(1, 0, 0));
            level.addFreshEntity(rocket);
            h.assertTrue(rocket.shooter() == p, "the rocket is its shooter's");
            h.startSequence().thenWaitUntil(() -> h.assertTrue(rocket.isRemoved(), "the rocket has burst")).thenExecute(() -> {
                try {
                    Blast.Result r = rocket.blast();
                    h.assertTrue(r != null && r.broken().contains(h.absolutePos(wall)) && h.getBlockState(wall).isAir(), "its blast went off as its shooter's and broke the stone it met");
                    RangeTargetBlockEntity t = (RangeTargetBlockEntity) h.getBlockEntity(target);
                    h.assertTrue(h.getBlockState(target).is(ModBlocks.RANGE_TARGET.get()), "the Range Target stands: no blast breaks it");
                    double d = new AABB(h.absolutePos(target)).distanceToSqr(rocket.burstAt());
                    double expected = 16 * Blast.share(Math.sqrt(d), 4);
                    h.assertTrue(t.hits() == 1 && near(t.lastHit(), expected) && t.blockDamage() > 0, "it reads the blast's hit where it stands: " + t.lastHit() + ", not " + expected);
                } finally {
                    p.discard();
                    h.setBlock(wall, Blocks.AIR);
                    h.setBlock(target, Blocks.AIR);
                    items(h).forEach(Entity::discard);
                }
            }).thenSucceed();
        });
    }
}
