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
    /** Blocks another mod refuses the breaking of; and the explosions heard as game events. */
    private static final Set<BlockPos> REFUSE_BREAK = ConcurrentHashMap.newKeySet(), HEARD = ConcurrentHashMap.newKeySet();
    /** Rockets whose own blast, as another mod might, sets them off again while it goes off. */
    private static final Set<UUID> REBURST = ConcurrentHashMap.newKeySet();

    static {
        MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Start e) -> {
            if (STOP_AT.contains(BlockPos.containing(e.getExplosion().getPosition()))) e.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.level.BlockEvent.BreakEvent e) -> {
            if (REFUSE_BREAK.contains(e.getPos())) e.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.VanillaGameEvent e) -> {
            if (e.getVanillaEvent() == net.minecraft.world.level.gameevent.GameEvent.EXPLODE) HEARD.add(BlockPos.containing(e.getEventPosition()));
        });
        MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (e.getExplosion().getExploder() instanceof RocketEntity r && REBURST.remove(r.getUUID())) r.burst(r.position()); // once, so a rocket that did burst twice is counted, not looped on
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

    /** A step of a sequence in which anything thrown fails this test, not the whole test server. */
    private static Runnable guarded(Runnable body) {
        return () -> {
            try {
                body.run();
            } catch (net.minecraft.gametest.framework.GameTestAssertException e) {
                throw e;
            } catch (RuntimeException e) {
                throw new net.minecraft.gametest.framework.GameTestAssertException(e + (e.getStackTrace().length > 0 ? " at " + e.getStackTrace()[0] : ""));
            }
        };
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
        h.startSequence().thenWaitUntil(() -> h.assertTrue(inside.tickCount >= 2 && three.tickCount >= 2 && outside.tickCount >= 2, "the pigs here are ticking")).thenExecute(guarded(() -> {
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
        })).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 100)
    public void a_crowd_of_creatures_never_shields_a_player_from_the_blast(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        List<Pig> crowd = new java.util.ArrayList<>();
        for (int i = 0; i < Blast.MAX_TARGETS + 6; i++) crowd.add(pig(h, new Vec3(9.5 + i % 8, 2, 9.5 + i / 8)));
        Vec3 burst = new Vec3(12.5, 3.5, 12.5);
        // a player farther from the burst than every pig of the crowd, the shooter another player well away
        ServerPlayer victim = player(h, new Vec3(12.5, 2, 6.2), GameType.SURVIVAL), shooter = player(h, new Vec3(2.5, 2, 22.5), GameType.ADVENTURE);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(crowd.stream().allMatch(c -> c.tickCount >= 2), "the crowd is ticking")).thenExecute(guarded(() -> {
            boolean pvp = h.getLevel().getServer().isPvpAllowed();
            h.getLevel().getServer().setPvpAllowed(true); // the test server has PvP off
            try {
                double far = net.minecraft.world.phys.Vec3.ZERO.length();
                for (Pig c : crowd) far = Math.max(far, com.mrgregles.bsp_weapons.weapon.EmpBurst.distance(h.absoluteVec(burst), c));
                h.assertTrue(com.mrgregles.bsp_weapons.weapon.EmpBurst.distance(h.absoluteVec(burst), victim) > far, "the player is the farthest of all");
                float health = victim.getHealth();
                Blast.Result r = Blast.detonate(h.getLevel(), h.absoluteVec(burst), 7, null, shooter, 4, 0);
                h.assertTrue(r.hurt().contains(victim) && victim.getHealth() < health, "the player is hurt though more creatures than the most stand nearer");
                h.assertTrue(r.hurt().size() == Blast.MAX_TARGETS, "and no more than the most in all: " + r.hurt().size());
            } finally {
                h.getLevel().getServer().setPvpAllowed(pvp);
                victim.discard();
                shooter.discard();
                crowd.forEach(Pig::discard);
            }
        })).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 100)
    public void the_blast_breaks_soft_blocks_and_drops_them_cracks_hard_ones_and_spares_what_holds_things(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            items(h).forEach(Entity::discard);
            BlockPos stone = new BlockPos(12, 5, 14), cobble = new BlockPos(12, 5, 10), planks = new BlockPos(13, 5, 12), tnt = new BlockPos(12, 7, 12),
                    obsidian = new BlockPos(10, 5, 12), chest = new BlockPos(12, 5, 15), bedrock = new BlockPos(14, 4, 12), far = new BlockPos(12, 5, 17),
                    slab = new BlockPos(11, 5, 13), refused = new BlockPos(13, 5, 11), target = new BlockPos(14, 5, 14);
            h.setBlock(slab, Blocks.STONE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
            h.setBlock(refused, Blocks.STONE);
            h.setBlock(target, ModBlocks.RANGE_TARGET.get().defaultBlockState().setValue(RangeTargetBlock.FACING, Direction.WEST));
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
                RangeTargetBlockEntity read = (RangeTargetBlockEntity) h.getBlockEntity(target);
                h.assertTrue(read != null && read.hits() == 1 && read.blockDamage() == 0, "and a Range Target reads its hit but no block damage");
                REFUSE_BREAK.add(h.absolutePos(refused));
                Blast.Result r = Blast.detonate(level, h.absoluteVec(new Vec3(12.5, 5.5, 12.5)), 4, null, p, 0, 40);
                for (BlockPos soft : List.of(stone, cobble, planks, tnt))
                    h.assertTrue(h.getBlockState(soft).isAir() && r.broken().contains(h.absolutePos(soft)), "a block of resistance up to 6 breaks in one blast: " + soft);
                h.assertTrue(h.getBlockState(slab).is(Blocks.WATER) && r.broken().contains(h.absolutePos(slab)), "a waterlogged slab breaks and leaves its water");
                h.assertTrue(h.getBlockState(refused).is(Blocks.STONE) && !r.broken().contains(h.absolutePos(refused)), "a stone another mod refuses the breaking of stands");
                h.assertTrue(r.broken().size() == 5, "and only those: " + r.broken().size());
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
                REFUSE_BREAK.remove(h.absolutePos(refused));
                p.discard();
                stand.discard();
                for (BlockPos b : List.of(slab, refused, target, stone, cobble, planks, tnt, obsidian, chest, bedrock, far)) {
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
        h.startSequence().thenWaitUntil(() -> h.assertTrue(pig.tickCount >= 2 && husk.tickCount >= 2, "the pig and the husk are ticking")).thenExecute(guarded(() -> {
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
        })).thenSucceed();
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
        h.startSequence().thenWaitUntil(() -> h.assertTrue(a.tickCount >= 2 && b.tickCount >= 2, "the pigs are ticking")).thenExecute(guarded(() -> {
            try {
                STOP_AT.add(BlockPos.containing(burst));
                Blast.Result stopped = Blast.detonate(h.getLevel(), burst, 3, null, p, 8, 40);
                STOP_AT.remove(BlockPos.containing(burst));
                h.assertTrue(stopped.stopped() && near(a.getHealth(), 100) && near(b.getHealth(), 100) && h.getBlockState(stoneA).is(Blocks.STONE) && h.getBlockState(stoneB).is(Blocks.STONE)
                        && !HEARD.contains(BlockPos.containing(burst)), "stopped where it goes off (a region forbidding such blasts): nothing is hurt, broken or heard");
                SPARE_BLOCKS.add(h.absolutePos(stoneA));
                SPARE_BLOCKS.add(h.absolutePos(target));
                SPARE_ENTITIES.add(a.getUUID());
                Blast.Result spared = Blast.detonate(h.getLevel(), burst, 3, null, p, 8, 40);
                h.assertTrue(!spared.stopped() && h.getBlockState(stoneA).is(Blocks.STONE) && h.getBlockState(stoneB).isAir(), "a block a mod takes out of the blast (Fortify, a region) stands; the one beside it breaks");
                h.assertTrue(near(a.getHealth(), 100) && b.getHealth() < 100, "and a creature it takes out is unhurt; the other is not");
                h.assertTrue(HEARD.remove(BlockPos.containing(burst)), "the blast is heard as an explosion");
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
        })).thenSucceed();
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
        h.startSequence().thenWaitUntil(() -> h.assertTrue(pig.tickCount >= 10 && pig.onGround(), "the pig stands on the stone")).thenExecute(guarded(() -> {
            from[0] = pig.getX();
            Blast.Result r = Blast.detonate(h.getLevel(), h.absoluteVec(new Vec3(6.5, 2.45, 4.5)), 5, null, p, 1, 0);
            h.assertTrue(r.hurt().contains(pig), "the pig is hit");
        })).thenIdle(60).thenExecute(guarded(() -> {
            try {
                double moved = pig.getX() - from[0];
                h.assertTrue(Math.abs(moved - expected) < 0.5, "thrown about " + expected + " blocks, came to rest " + moved + " away");
            } finally {
                p.discard();
                pig.discard();
                for (int x = 2; x <= 22; x++) h.setBlock(new BlockPos(x, 1, 4), Blocks.AIR);
            }
        })).thenSucceed();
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
                // a store of sixteen: a seventeenth block's hit drops the oldest eighth, two
                BlockDamage.onServerStopped(null); // blocks other tests have cracked of late would take their places in it
                BlockDamage.limitForTest(16);
                long now = level.getGameTime();
                List<BlockPos> blocks = new java.util.ArrayList<>();
                for (int i = 0; i < 17; i++) blocks.add(h.absolutePos(new BlockPos(8 + i % 9, 2, 8 + i / 9)));
                try {
                    // stamped well back, so a total another test made this tick is newer and goes first as one that is not yet due
                    for (int i = 0; i < 16; i++) BlockDamage.hit(level, blocks.get(i), 5, p, now - 100 + i);
                    h.assertTrue(BlockDamage.hit(level, blocks.get(16), 5, p, now) == BlockDamage.Outcome.DAMAGED, "the seventeenth is cracked though the store was full");
                    h.assertTrue(BlockDamage.taken(level, blocks.get(0), now) == 0 && BlockDamage.taken(level, blocks.get(1), now) == 0 && BlockDamage.taken(level, blocks.get(2), now) == 5
                            && BlockDamage.taken(level, blocks.get(16), now) == 5, "and the oldest eighth, the two oldest, is dropped");
                } finally {
                    BlockDamage.limitForTest(0);
                }
                BlockDamage.onServerStopped(null);
                h.assertTrue(BlockDamage.tracked() == 0, "a server that stops keeps no total for the next world");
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

    @GameTest(template = EMPTY, batch = "launcher_blast", timeoutTicks = 200)
    public void a_blast_that_goes_off_is_shown_where_it_burst_and_one_stopped_or_none_is_not(GameTestHelper h) {
        // what the look carries, kept within its bounds whatever is sent
        com.mrgregles.bsp_weapons.network.BlastPacket wild = new com.mrgregles.bsp_weapons.network.BlastPacket(new Vec3(1.5, 2.5, 3.5), 99f, 7);
        net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        wild.encode(buf);
        com.mrgregles.bsp_weapons.network.BlastPacket read = com.mrgregles.bsp_weapons.network.BlastPacket.decode(buf);
        h.assertTrue(read.at().equals(new Vec3(1.5, 2.5, 3.5)) && read.radius() == 8f && read.warhead() == 2, "its place whole, its reach and warhead within their bounds: " + read);
        h.assertTrue(new com.mrgregles.bsp_weapons.network.BlastPacket(Vec3.ZERO, Float.NaN, -3).radius() == 0, "a reach that is no number is none");
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            BlockPos a = new BlockPos(14, 6, 6), b = new BlockPos(14, 6, 18), c = new BlockPos(14, 6, 12);
            for (BlockPos w : List.of(a, b, c)) h.setBlock(w, Blocks.STONE);
            STOP_AT.add(h.absolutePos(b)); // where b's rocket bursts, such blasts are forbidden
            ServerPlayer p = player(h, new Vec3(2.5, 2, 22.5), GameType.ADVENTURE); // breaks nothing of the test's
            List<com.mrgregles.bsp_weapons.network.BlastPacket> sent = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
            var before = com.mrgregles.bsp_weapons.network.BlastPacket.SENT;
            com.mrgregles.bsp_weapons.network.BlastPacket.SENT = x -> { sent.add(x); before.accept(x); };
            List<RocketEntity> rockets = new java.util.ArrayList<>();
            for (BlockPos w : List.of(a, b, c)) {
                RocketEntity r = new RocketEntity(level, p, 16, 40, 0x19D3B0, w == c ? 0 : 4).look(0xFFFFFF, 0xFFFFFF, 2);
                Vec3 from = h.absoluteVec(new Vec3(8.5, 6.5, w.getZ() + 0.5));
                r.setPos(from.x, from.y, from.z);
                r.fly(new Vec3(1, 0, 0));
                level.addFreshEntity(r);
                rockets.add(r);
            }
            REBURST.add(rockets.get(0).getUUID()); // the first, as its blast goes off, is set off again: it bursts once all the same
            h.startSequence().thenWaitUntil(() -> h.assertTrue(rockets.stream().allMatch(RocketEntity::isRemoved), "the three rockets have burst")).thenExecute(guarded(() -> {
                try {
                    AABB here = new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24)));
                    List<com.mrgregles.bsp_weapons.network.BlastPacket> mine = sent.stream().filter(x -> here.contains(x.at())).toList();
                    h.assertTrue(mine.size() == 1, "one blast's look is sent, once, not the stopped one's or the one with no blast: " + mine.size());
                    h.assertTrue(mine.get(0).at().distanceTo(rockets.get(0).burstAt()) < 0.11 && mine.get(0).at().x < rockets.get(0).burstAt().x && mine.get(0).radius() == 4f && mine.get(0).warhead() == 2,
                            "where it burst, a tenth of a block back off the face it met, with its reach and warhead: " + mine.get(0));
                    h.assertTrue(rockets.get(2).burstAt() != null, "the one with no blast did burst too");
                    h.assertTrue(rockets.get(1).blast() != null && rockets.get(1).blast().stopped(), "the stopped one did burst, and was stopped");
                    var boom = com.mrgregles.bsp_weapons.registry.ModSounds.BLAST_BOOM;
                    h.assertTrue(MachineSoundGameTests.heardNear(rockets.get(0).burstAt(), boom, 0.01) == 1 && MachineSoundGameTests.heardNear(rockets.get(1).burstAt(), boom, 0.01) == 0
                            && MachineSoundGameTests.heardNear(rockets.get(2).burstAt(), boom, 0.01) == 0, "a boom where the blast went off, once; none for the stopped one or the one with no blast");
                } finally {
                    com.mrgregles.bsp_weapons.network.BlastPacket.SENT = before;
                    rockets.forEach(r -> REBURST.remove(r.getUUID()));
                    STOP_AT.remove(h.absolutePos(b));
                    p.discard();
                    for (BlockPos w : List.of(a, b, c)) h.setBlock(w, Blocks.AIR);
                }
            })).thenSucceed();
        });
    }
}
