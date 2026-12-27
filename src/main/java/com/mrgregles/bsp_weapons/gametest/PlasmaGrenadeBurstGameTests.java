package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.item.GrenadeItem;
import com.mrgregles.bsp_weapons.item.PlasmaGrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.Blast;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WP-17c, the Plasma Grenade thrown (D672 to D677, D680, D681, D688 to D691): it is thrown as the Arc Grenade with a wait of its
 * own; its burst's damage by its level, its push and its thrower's half; the blocks it breaks, cracks and spares; where its pool
 * lies; whom the pool burns, how much, how often and for how long; two pools on one spot; and a pool whose thrower has gone.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaGrenadeBurstGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** A burn or a blast's hit that reached a living thing's health: when, how much, and as what. */
    record Hit(long at, float amount, String kind) {
    }

    /** The plasma hits taken by those the tests watch. */
    private static final Map<UUID, List<Hit>> HITS = new ConcurrentHashMap<>();
    /** How often plasma tried to hurt each of them, let land or not. */
    private static final Map<UUID, Integer> TRIED = new ConcurrentHashMap<>();
    /** Where a burst is stopped, as a region forbidding such explosions would. */
    static final Set<BlockPos> STOP_AT = ConcurrentHashMap.newKeySet();

    static {
        MinecraftForge.EVENT_BUS.addListener((LivingDamageEvent e) -> {
            List<Hit> hits = HITS.get(e.getEntity().getUUID());
            if (hits != null && e.getSource().getMsgId().startsWith("bsp_weapons.plasma")) hits.add(new Hit(e.getEntity().level().getGameTime(), e.getAmount(), e.getSource().getMsgId()));
        });
        // also those another mod refuses, which is what this counts
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST, true, LivingAttackEvent.class, e -> {
            if (HITS.containsKey(e.getEntity().getUUID()) && e.getSource().is(Damage.PLASMA_POOL)) TRIED.merge(e.getEntity().getUUID(), 1, Integer::sum);
        });
        MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Start e) -> {
            if (e.getExplosion().getExploder() instanceof PlasmaGrenadeEntity && STOP_AT.contains(BlockPos.containing(e.getExplosion().getPosition()))) e.setCanceled(true);
        });
    }

    static <E extends LivingEntity> E watched(E e) {
        HITS.put(e.getUUID(), new ArrayList<>());
        return e;
    }

    static List<Hit> hits(LivingEntity e, String kind) {
        return HITS.get(e.getUUID()).stream().filter(x -> x.kind().equals("bsp_weapons." + kind)).toList();
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-3;
    }

    private static void fill(GameTestHelper h, int y0, int y1, Block block) {
        for (int x = 0; x < 24; x++) for (int y = y0; y <= y1; y++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, y, z), block);
    }

    /**
     * Clears what an earlier, failed run left and lays a floor no burst breaks at y = 1. The ground about a test is the world's
     * own: barriers round and over the test keep its gravel and water from falling and running in, which would put plasma out.
     */
    static void hardFloor(GameTestHelper h) {
        TestPlayers.removeMobs(h);
        fill(h, 9, 9, Blocks.BARRIER);
        for (int y = 2; y < 9; y++) for (int i = 0; i < 24; i++) for (BlockPos side : List.of(new BlockPos(i, y, 0), new BlockPos(i, y, 23), new BlockPos(0, y, i), new BlockPos(23, y, i))) h.setBlock(side, Blocks.BARRIER);
        everything(h).forEach(Entity::discard);
        for (int x = 1; x < 23; x++) for (int y = 2; y < 9; y++) for (int z = 1; z < 23; z++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        fill(h, 1, 1, Blocks.OBSIDIAN);
    }

    private static List<Entity> everything(GameTestHelper h) {
        AABB box = new AABB(h.absolutePos(new BlockPos(-1, 0, -1)), h.absolutePos(new BlockPos(25, 12, 25)));
        List<Entity> out = new ArrayList<>(h.getLevel().getEntitiesOfClass(PlasmaPoolEntity.class, box));
        out.addAll(h.getLevel().getEntitiesOfClass(ThrownGrenade.class, box));
        out.addAll(h.getLevel().getEntitiesOfClass(ItemEntity.class, box));
        out.addAll(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, box));
        return out;
    }

    static void forget(Entity watched) {
        HITS.remove(watched.getUUID());
        TRIED.remove(watched.getUUID());
    }

    static void tidy(GameTestHelper h, Entity... gone) {
        for (Entity e : gone) {
            forget(e);
            e.discard();
        }
        everything(h).forEach(Entity::discard);
        fill(h, 1, 9, Blocks.AIR);
        for (int x = 0; x < 24; x++) for (int y = 1; y < 9; y++) for (int z = 0; z < 24; z++) BlockDamage.forget(h.getLevel(), h.absolutePos(new BlockPos(x, y, z)));
    }

    /** A test's player in the level, in this mode, past a new player's first safe seconds. */
    static ServerPlayer player(GameTestHelper h, Vec3 at, GameType mode) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        Vec3 abs = h.absoluteVec(at);
        p.moveTo(abs.x, abs.y, abs.z, 0, 0);
        TestPlayers.setMode(p, mode);
        try {
            java.lang.reflect.Field spawnSafe = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            spawnSafe.setAccessible(true);
            spawnSafe.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("the test cannot end its player's spawn safety", e);
        }
        h.getLevel().addNewPlayer(p);
        return watched(p);
    }

    static <M extends Mob> M mob(GameTestHelper h, EntityType<M> type, Vec3 at) {
        M mob = h.spawn(type, at);
        mob.setNoAi(true);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        mob.setHealth(200);
        return watched(mob);
    }

    /** A grenade of this level lying here, this thrower's or nobody's, not yet burst. */
    static PlasmaGrenadeEntity lay(GameTestHelper h, LivingEntity thrower, Vec3 at, int level) {
        PlasmaGrenadeEntity g = thrower == null ? new PlasmaGrenadeEntity(ModEntities.PLASMA_GRENADE.get(), h.getLevel()) : new PlasmaGrenadeEntity(h.getLevel(), thrower);
        ItemStack stack = new ItemStack(ModItems.PLASMA_GRENADE.get());
        PlasmaGrenadeItem.setPower(stack, level);
        g.setItem(stack);
        Vec3 abs = h.absoluteVec(at);
        g.setPos(abs.x, abs.y, abs.z);
        g.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    static PlasmaPoolEntity burst(GameTestHelper h, LivingEntity thrower, Vec3 at) {
        PlasmaGrenadeEntity g = lay(h, thrower, at, 0);
        g.burst();
        h.assertTrue(g.pool() != null, "the burst left a pool");
        return g.pool();
    }

    /** The same, for a test that has changed the server's settings: they are put back should the burst leave no pool. */
    private static PlasmaPoolEntity burst(GameTestHelper h, LivingEntity thrower, Vec3 at, Runnable putBack) {
        try {
            return burst(h, thrower, at);
        } catch (RuntimeException e) {
            putBack.run();
            throw e;
        }
    }

    /** Runs a step with PvP on (the test server has it off, and a player hurts even themselves only where it is on). */
    static Runnable pvp(GameTestHelper h, Runnable body) {
        return () -> {
            var server = h.getLevel().getServer();
            boolean was = server.isPvpAllowed();
            server.setPvpAllowed(true);
            try {
                body.run();
            } finally {
                server.setPvpAllowed(was);
            }
        };
    }

    private static boolean liesAt(GameTestHelper h, PlasmaPoolEntity pool, int x, double floor, int z) {
        BlockPos at = h.absolutePos(new BlockPos(x, 0, z));
        double y = h.absoluteVec(new Vec3(0, floor, 0)).y;
        return pool.spots().stream().anyMatch(s -> s.space().getX() == at.getX() && s.space().getZ() == at.getZ() && near(s.floor(), y));
    }

    private static boolean liesInColumn(GameTestHelper h, PlasmaPoolEntity pool, int x, int z) {
        BlockPos at = h.absolutePos(new BlockPos(x, 0, z));
        return pool.spots().stream().anyMatch(s -> s.space().getX() == at.getX() && s.space().getZ() == at.getZ());
    }

    // ---- the throw ----

    @GameTest(template = EMPTY, batch = "plasma_throw", timeoutTicks = 500)
    public void it_is_thrown_as_the_arc_grenade_with_a_wait_of_its_own(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            everything(h).forEach(Entity::discard);
            GrenadeItem plasma = ModItems.PLASMA_GRENADE.get(), arc = ModItems.ARC_GRENADE.get();
            ServerPlayer p = player(h, new Vec3(3.5, 2, 3.5), GameType.SURVIVAL);
            ItemStack stack = new ItemStack(plasma, 4), arcs = new ItemStack(arc, 4);
            PlasmaGrenadeItem.setPower(stack, 7);
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            h.assertTrue(stack.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME && p.isUsingItem(), "the use button winds it up");
            p.stopUsingItem();
            stack.releaseUsing(h.getLevel(), p, GrenadeItem.USE_TICKS - 20);
            List<PlasmaGrenadeEntity> thrown = h.getLevel().getEntitiesOfClass(PlasmaGrenadeEntity.class, p.getBoundingBox().inflate(4), g -> g.getOwner() == p);
            h.assertTrue(thrown.size() == 1 && stack.getCount() == 3 && PlasmaGrenadeItem.powerOf(thrown.get(0).getItem()) == 7 && thrown.get(0).thrower() == p, "a throw takes one, which carries its Damage level and is its thrower's");
            h.assertTrue(near(thrown.get(0).getDeltaMovement().length(), GrenadeThrow.FULL_SPEED), "at the Arc Grenade's speed: " + thrown.get(0).getDeltaMovement().length());
            h.assertTrue(GrenadeThrow.waitLeft(p, plasma) == GrenadeThrow.WAIT_TICKS && p.getCooldowns().isOnCooldown(plasma), "its own twenty seconds start");
            h.assertTrue(stack.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.FAIL && GrenadeThrow.release(p, stack, 20) == null && stack.getCount() == 3, "in which no other is thrown");
            // D677: the Arc Grenade's wait is another
            h.assertTrue(!GrenadeThrow.waiting(p, arc) && !p.getCooldowns().isOnCooldown(arc), "the Arc Grenade does not wait for it");
            h.assertTrue(GrenadeThrow.release(p, arcs, 20) instanceof ArcGrenadeEntity && GrenadeThrow.waiting(p, arc) && GrenadeThrow.waitLeft(p, plasma) == GrenadeThrow.WAIT_TICKS, "an Arc Grenade is thrown meanwhile and starts its own");
            // each wait outlasts dying and leaving by itself
            p.getPersistentData().putLong(plasma.readyAt(), h.getLevel().getGameTime() + 250);
            p.getPersistentData().putLong(arc.readyAt(), h.getLevel().getGameTime() + 90);
            ServerPlayer reborn = TestPlayers.mockServerPlayer(h);
            GrenadeThrow.onClone(new PlayerEvent.Clone(reborn, p, true));
            h.assertTrue(GrenadeThrow.waitLeft(reborn, plasma) == 250 && GrenadeThrow.waitLeft(reborn, arc) == 90 && reborn.getCooldowns().isOnCooldown(plasma) && reborn.getCooldowns().isOnCooldown(arc), "dying ends neither wait");
            ServerPlayer back = TestPlayers.mockServerPlayer(h);
            back.getPersistentData().putLong(plasma.readyAt(), h.getLevel().getGameTime() + 250);
            GrenadeThrow.onLogin(new PlayerEvent.PlayerLoggedInEvent(back));
            h.assertTrue(back.getCooldowns().isOnCooldown(plasma) && !back.getCooldowns().isOnCooldown(arc), "nor does leaving, and the hotbar shows the one that waits");
            HITS.remove(p.getUUID());
            p.discard();
            everything(h).forEach(Entity::discard);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_throw", timeoutTicks = 500)
    public void it_bursts_three_seconds_after_the_throw_or_when_struck_on_the_ground(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            PlasmaGrenadeEntity left = lay(h, p, new Vec3(7.5, 2.5, 7.5), 0), struck = lay(h, p, new Vec3(17.5, 2.5, 17.5), 0);
            long at = h.getLevel().getGameTime();
            h.assertTrue(!struck.hurt(h.getLevel().damageSources().playerAttack(p), 1) && !struck.isRemoved(), "in the air nothing sets it off");
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(struck.lying() && struck.resting(), "it comes to rest"))
                    .thenExecute(() -> h.assertTrue(struck.hurt(h.getLevel().damageSources().playerAttack(p), 1) && struck.isRemoved() && struck.pool() != null && h.getLevel().getGameTime() - at < ThrownGrenade.FUSE_TICKS, "a blow on it where it lies sets it off at once"))
                    .thenWaitUntil(() -> h.assertTrue(left.isRemoved(), "the other goes off by itself"))
                    .thenExecute(() -> {
                        long lived = h.getLevel().getGameTime() - at;
                        h.assertTrue(left.blast() != null && lived >= ThrownGrenade.FUSE_TICKS - 1 && lived <= ThrownGrenade.FUSE_TICKS + 2, "three seconds after it was thrown, got " + lived);
                        tidy(h, p);
                    })
                    .thenSucceed();
        });
    }

    // ---- the burst ----

    @GameTest(template = EMPTY, batch = "plasma_burst", timeoutTicks = 500)
    public void the_burst_hurts_by_its_level_its_thrower_half_and_pushes_everyone(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            // each pig's near side a set distance from the burst, the thrower two blocks off on another side
            Vec3 at = new Vec3(12.5, 2, 12.5);
            var one = mob(h, EntityType.PIG, new Vec3(13.45, 2, 12.5));
            var edge = mob(h, EntityType.PIG, new Vec3(8.2, 2, 12.5));
            var out = mob(h, EntityType.PIG, new Vec3(12.5, 2, 17.1));
            ServerPlayer p = player(h, new Vec3(12.5, 2, 10.2), GameType.ADVENTURE);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(one.tickCount >= 2 && edge.tickCount >= 2 && out.tickCount >= 2, "the pigs are ticking")).thenExecute(pvp(h, () -> {
                for (int level : new int[]{0, 10}) {
                    double full = level == 0 ? 6 : 9; // D680, D681
                    PlasmaGrenadeEntity g = lay(h, p, at, level);
                    float health = p.getHealth(), first = one.getHealth(), far = edge.getHealth();
                    Vec3 centre = g.position().add(0, g.getBbHeight() / 2, 0);
                    double dEdge = com.mrgregles.bsp_weapons.weapon.EmpBurst.distance(centre, edge), dThrower = com.mrgregles.bsp_weapons.weapon.EmpBurst.distance(centre, p);
                    g.burst();
                    h.assertTrue(near(first - one.getHealth(), full), "level " + level + ": whole near the burst, " + (first - one.getHealth()));
                    h.assertTrue(dEdge > 3.5 && dEdge < 4 && near(far - edge.getHealth(), full * Blast.share(dEdge, 4)) && far - edge.getHealth() < full * 0.4, "falling towards a quarter at four blocks, " + (far - edge.getHealth()));
                    h.assertTrue(near(health - p.getHealth(), full * Blast.share(dThrower, 4) / 2), "its thrower half of their share (D676), " + (health - p.getHealth()));
                    h.assertTrue(near(out.getHealth(), 200), "nobody past four blocks");
                    h.assertTrue(one.getDeltaMovement().x > 0.3 && edge.getDeltaMovement().x < -0.1 && p.getDeltaMovement().z < -0.2, "everyone caught is pushed away from it (D676): " + one.getDeltaMovement() + edge.getDeltaMovement() + p.getDeltaMovement());
                    var source = one.getLastDamageSource();
                    h.assertTrue(source != null && source.is(Damage.PLASMA) && source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypeTags.IS_FIRE) && source.getEntity() == p
                            && source.getLocalizedDeathMessage(one).getContents() instanceof TranslatableContents t && t.getKey().equals("death.attack.bsp_weapons.plasma"), "as its thrower's plasma, an explosion and no fire");
                    h.assertTrue(!one.isOnFire() && !p.isOnFire(), "nobody is set alight (D514)");
                    if (g.pool() != null) g.pool().discard();
                    for (LivingEntity e : List.of(one, edge, p)) e.setDeltaMovement(Vec3.ZERO);
                }
                // D689: armour counts against the burst
                one.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                one.getAttribute(Attributes.ARMOR).setBaseValue(20);
                float before = one.getHealth();
                lay(h, p, at, 0).burst();
                h.assertTrue(before - one.getHealth() < 3 && before - one.getHealth() > 0, "armour counts against the burst, " + (before - one.getHealth()));
                tidy(h, one, edge, out, p);
            })).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_burst", timeoutTicks = 500)
    public void it_breaks_soft_blocks_cracks_hard_ones_and_neither_breaks_nor_stops_a_machine(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerLevel level = h.getLevel();
            BlockPos stone = new BlockPos(14, 2, 12), planks = new BlockPos(12, 3, 14), machine = new BlockPos(11, 2, 11), past = new BlockPos(17, 2, 12), hard = new BlockPos(12, 1, 12), target = new BlockPos(12, 2, 9);
            h.setBlock(stone, Blocks.STONE);
            h.setBlock(planks, Blocks.OAK_PLANKS);
            h.setBlock(past, Blocks.STONE);
            h.setBlock(machine, ModBlocks.WEAPON_ENHANCER.get());
            h.setBlock(target, ModBlocks.RANGE_TARGET.get());
            WeaponEnhancerBlockEntity be = (WeaponEnhancerBlockEntity) h.getBlockEntity(machine);
            be.energy().set(5000);
            ServerPlayer p = player(h, new Vec3(2.5, 2, 2.5), GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_SWORD));
            Vec3 at = new Vec3(12.5, 2, 12.5);
            // one stopped where it goes off does nothing at all
            BlockPos off = BlockPos.containing(h.absoluteVec(at));
            STOP_AT.add(off);
            PlasmaGrenadeEntity stopped = lay(h, p, at, 0);
            stopped.burst();
            STOP_AT.remove(off);
            h.assertTrue(stopped.isRemoved() && stopped.blast().stopped() && stopped.pool() == null && h.getBlockState(stone).is(Blocks.STONE), "a burst another mod stops breaks nothing and leaves no pool");
            PlasmaGrenadeEntity g = lay(h, p, at, 0);
            g.burst();
            h.assertTrue(h.getBlockState(stone).isAir() && h.getBlockState(planks).isAir() && h.getBlockState(past).is(Blocks.STONE), "blocks as hard as stone break within four blocks (D674)");
            int cobble = level.getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(stone)).inflate(6), i -> i.getItem().is(Items.COBBLESTONE)).stream().mapToInt(i -> i.getItem().getCount()).sum();
            h.assertTrue(cobble == 1, "and drop, got " + cobble);
            Vec3 centre = g.position().add(0, g.getBbHeight() / 2, 0);
            double want = 10 * Blast.share(Vec3.atCenterOf(h.absolutePos(hard)).distanceTo(centre), 4), got = BlockDamage.taken(level, h.absolutePos(hard), level.getGameTime());
            h.assertTrue(h.getBlockState(hard).is(Blocks.OBSIDIAN) && near(got, want) && want == 10, "a harder block takes 10 Block damage, got " + got);
            h.assertTrue(h.getBlockEntity(machine) == be && be.energy().getEnergyStored() == 5000 && !com.mrgregles.bsp_weapons.machine.EmpStops.stopped(level, h.absolutePos(machine)), "a machine is not broken, emptied or stopped (D675)");
            var read = (com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity) h.getBlockEntity(target);
            h.assertTrue(read != null && read.hits() == 1 && read.source().getString().equals(g.getItem().getHoverName().getString()), "a Range Target reads it, by the grenade's name and not what is in the hand: " + (read == null ? null : read.source().getString()));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            read.shot(lay(h, p, at, 0), new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(h.absolutePos(target)), net.minecraft.core.Direction.SOUTH, h.absolutePos(target), false));
            h.assertTrue(read.source().getString().equals(g.getItem().getHoverName().getString()), "and one that bounces off it too: " + read.source().getString());
            for (int x = 6; x < 19; x++) for (int y = 1; y < 6; y++) for (int z = 6; z < 19; z++) h.assertTrue(!h.getBlockState(new BlockPos(x, y, z)).is(net.minecraft.tags.BlockTags.FIRE), "nothing is set alight");
            tidy(h, p);
            h.succeed();
        });
    }

    // ---- where the pool lies ----

    @GameTest(template = EMPTY, batch = "plasma_pool", timeoutTicks = 500)
    public void the_pool_lies_on_every_floor_the_burst_reached_and_not_behind_a_wall_that_stands(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.SURVIVAL);
            // a wall of obsidian two blocks east, a stone one two blocks west that the burst breaks; a chest south, water north
            for (int z = 8; z < 17; z++) for (int y = 2; y < 6; y++) {
                h.setBlock(new BlockPos(14, y, z), Blocks.OBSIDIAN);
                h.setBlock(new BlockPos(10, y, z), Blocks.STONE);
            }
            BlockPos chest = new BlockPos(12, 2, 14), water = new BlockPos(11, 2, 10);
            h.setBlock(chest, Blocks.CHEST);
            h.setBlock(water, Blocks.WATER);
            PlasmaPoolEntity pool = burst(h, p, new Vec3(12.5, 2, 12.5));
            h.assertTrue(liesAt(h, pool, 12, 2, 12) && liesAt(h, pool, 12, 2, 11) && liesAt(h, pool, 12, 2, 9) && liesAt(h, pool, 13, 2, 13), "on the open floor within four blocks");
            h.assertTrue(liesAt(h, pool, 12, 2, 8), "up to them");
            h.assertTrue(!liesInColumn(h, pool, 12, 7) && !liesInColumn(h, pool, 12, 17), "and not past them");
            h.assertTrue(liesAt(h, pool, 9, 2, 12), "past a wall the burst broke");
            h.assertTrue(!liesInColumn(h, pool, 15, 12) && !liesInColumn(h, pool, 15, 11) && !liesInColumn(h, pool, 15, 13), "but not behind one that still stands (D688)");
            h.assertTrue(liesAt(h, pool, 12, 2.875, 14), "on top of a chest that stands");
            h.assertTrue(!liesInColumn(h, pool, 11, 10), "not in water");
            for (PlasmaPoolEntity.Spot s : pool.spots()) h.assertTrue(s.space().getX() >= h.absolutePos(BlockPos.ZERO).getX(), "each within the test");
            tidy(h);
            // on soft ground: in the hole it made
            fill(h, 1, 6, Blocks.STONE);
            PlasmaPoolEntity hole = burst(h, p, new Vec3(12.5, 7, 12.5));
            h.assertTrue(h.getBlockState(new BlockPos(12, 4, 12)).isAir() && h.getBlockState(new BlockPos(12, 2, 12)).is(Blocks.STONE), "the burst dug a hole");
            StringBuilder missing = new StringBuilder();
            int columns = 0;
            for (int x = 8; x < 17; x++) for (int z = 8; z < 17; z++) {
                if (Math.hypot(x - 12, z - 12) > 3.9) continue;
                columns++;
                int y = 7;
                while (y > 1 && h.getBlockState(new BlockPos(x, y - 1, z)).isAir()) y--;
                if (!liesAt(h, hole, x, y, z)) missing.append(" (").append(x).append(',').append(y).append(',').append(z).append(')');
            }
            h.assertTrue(missing.length() == 0, "the pool covers the hole's floor, but for" + missing + " of " + columns);
            tidy(h, p);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_pool", timeoutTicks = 500)
    public void plasma_whose_floor_is_dug_away_built_over_or_flooded_lies_there_no_more(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            // what stands on the floor before the burst, which breaks nothing here
            var slab = Blocks.STONE_SLAB.defaultBlockState();
            h.setBlock(new BlockPos(10, 2, 12), slab);
            h.setBlock(new BlockPos(10, 2, 13), slab.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
            h.setBlock(new BlockPos(10, 2, 11), Blocks.WHITE_CARPET);
            h.setBlock(new BlockPos(14, 2, 12), Blocks.GLASS_PANE);
            h.setBlock(new BlockPos(14, 2, 14), Blocks.OAK_FENCE);
            PlasmaPoolEntity pool = burst(h, p, new Vec3(12.5, 2, 12.5));
            h.assertTrue(liesAt(h, pool, 10, 2.5, 12) && liesAt(h, pool, 10, 2.0625, 11), "it lies on a slab and on a carpet");
            h.assertTrue(!liesInColumn(h, pool, 10, 13), "not on a slab under water");
            h.assertTrue(liesAt(h, pool, 14, 2, 12) && liesAt(h, pool, 14, 2, 14), "round the foot of a pane and of a fence");
            h.assertTrue(!liesAt(h, pool, 14, 3, 12) && !liesAt(h, pool, 14, 3.5, 14) && !liesAt(h, pool, 14, 3, 14), "and not on top of them");
            var pig = mob(h, EntityType.PIG, new Vec3(12.5, 2, 12.5));
            h.assertTrue(pool.standsIn(pig), "a pig on the floor stands in it");
            // the pool is round: its outermost blocks are dry past four blocks from the burst
            Vec3 middle = h.absoluteVec(new Vec3(12.5, 2, 12.5));
            pig.setPos(middle.x, middle.y, middle.z - 4.4);
            h.assertTrue(pool.standsIn(pig), "a pig with a foot within four blocks stands in it");
            pig.setPos(middle.x, middle.y, middle.z - 4.5);
            h.assertTrue(!pool.standsIn(pig), "one a little further off does not");
            pig.setPos(middle.x, middle.y, middle.z);
            BlockPos under = new BlockPos(12, 1, 12), in = new BlockPos(12, 2, 12);
            h.setBlock(under, Blocks.AIR);
            h.assertTrue(!pool.standsIn(pig), "not where the floor is gone");
            h.setBlock(under, Blocks.OBSIDIAN);
            h.assertTrue(pool.standsIn(pig), "(the floor is back)");
            h.setBlock(in, Blocks.WATER);
            h.assertTrue(!pool.standsIn(pig), "nor where water has run in");
            for (var thin : List.of(Blocks.GLASS_PANE, Blocks.WHITE_CARPET, Blocks.OAK_FENCE)) {
                h.setBlock(in, thin);
                h.assertTrue(pool.standsIn(pig), "a thin block set in it does not put it out: " + thin);
            }
            h.setBlock(in, Blocks.STONE_SLAB);
            h.assertTrue(!pool.standsIn(pig), "a slab does");
            h.setBlock(in, Blocks.STONE);
            Vec3 on = h.absoluteVec(new Vec3(12.5, 3, 12.5));
            pig.setPos(on.x, on.y, on.z);
            h.assertTrue(!pool.standsIn(pig), "nor on a block set over it");
            h.setBlock(in, Blocks.AIR);
            pig.setPos(on.x, on.y - 0.7, on.z);
            h.assertTrue(!pool.standsIn(pig), "nor above it");
            // never written to disk
            h.assertTrue(!pool.getType().canSerialize() && !pool.save(new net.minecraft.nbt.CompoundTag()), "a pool is never saved");
            tidy(h, pig, p);
            h.succeed();
        });
    }

    // ---- whom it burns ----

    @GameTest(template = EMPTY, batch = "plasma_burn", timeoutTicks = 500)
    public void the_pool_burns_a_heart_a_second_for_eight_seconds_whatever_is_worn(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            // one caught by the burst, one who steps in after it, in the best armour there is
            var caught = mob(h, EntityType.PIG, new Vec3(12.5, 2, 13.5));
            caught.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            var later = mob(h, EntityType.HUSK, new Vec3(20.5, 2, 20.5));
            for (var worn : List.of(Map.entry(EquipmentSlot.HEAD, Items.NETHERITE_HELMET), Map.entry(EquipmentSlot.CHEST, Items.NETHERITE_CHESTPLATE), Map.entry(EquipmentSlot.LEGS, Items.NETHERITE_LEGGINGS), Map.entry(EquipmentSlot.FEET, Items.NETHERITE_BOOTS))) {
                ItemStack piece = new ItemStack(worn.getValue());
                piece.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
                later.setItemSlot(worn.getKey(), piece);
            }
            PlasmaPoolEntity[] pool = new PlasmaPoolEntity[1];
            long[] at = new long[1];
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(caught.tickCount >= 2 && later.tickCount >= 2, "they are ticking"))
                    .thenExecute(() -> {
                        pool[0] = burst(h, p, new Vec3(12.5, 2, 12.5));
                        at[0] = h.getLevel().getGameTime();
                    })
                    .thenExecuteAfter(10, () -> {
                        h.assertTrue(hits(caught, "plasma").size() == 1 && hits(caught, "plasma_pool").isEmpty(), "one the burst hurt is not burnt within a second of it");
                        Vec3 in = h.absoluteVec(new Vec3(11.5, 2, 12.5));
                        later.setPos(in.x, in.y, in.z);
                    })
                    .thenExecuteAfter(3, () -> h.assertTrue(hits(later, "plasma_pool").size() == 1, "one who steps in is burnt at once"))
                    .thenWaitUntil(() -> h.assertTrue(pool[0].isRemoved(), "the pool ends"))
                    .thenExecute(() -> {
                        long lasted = h.getLevel().getGameTime() - at[0];
                        h.assertTrue(lasted >= 160 && lasted <= 163, "after eight seconds (D673), got " + lasted);
                        List<Hit> a = hits(caught, "plasma_pool"), b = hits(later, "plasma_pool");
                        h.assertTrue(a.size() == 8, "one who stays in it from the burst is burnt eight times, got " + a);
                        h.assertTrue(b.size() == 8, "one who steps in half a second later eight times too, got " + b);
                        for (List<Hit> each : List.of(a, b)) for (int i = 0; i < each.size(); i++) {
                            h.assertTrue(near(each.get(i).amount(), 2), "a heart each time, whatever is worn (D689), got " + each.get(i));
                            if (i > 0) h.assertTrue(each.get(i).at() - each.get(i - 1).at() == 20, "a second apart, got " + each);
                        }
                        h.assertTrue(!caught.isOnFire() && !later.isOnFire(), "and nobody is on fire");
                        h.assertTrue(later.getDeltaMovement().horizontalDistance() < 1e-6, "nor pushed by it");
                        h.assertTrue(later.getLastDamageSource() != null && later.getLastDamageSource().is(DamageTypeTags.NO_IMPACT), "nor is a player's own movement checked by a burn");
                        h.assertTrue(later.getItemBySlot(EquipmentSlot.CHEST).getDamageValue() == 0, "nor is their armour worn down");
                        tidy(h, caught, later, p);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_burn", timeoutTicks = 500)
    public void two_pools_on_one_spot_burn_as_one(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE), other = player(h, new Vec3(22.5, 2, 1.5), GameType.ADVENTURE);
            burst(h, p, new Vec3(12.5, 2, 12.5));
            h.startSequence()
                    .thenExecuteAfter(7, () -> burst(h, other, new Vec3(13.5, 2, 12.5)))
                    .thenExecuteAfter(2, () -> mob(h, EntityType.PIG, new Vec3(12.5, 2, 13.5)).addTag("two_pools"))
                    .thenExecuteAfter(65, () -> {
                        var pig = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, new AABB(h.absolutePos(new BlockPos(12, 2, 13))).inflate(2), e -> e.getTags().contains("two_pools")).get(0);
                        List<Hit> burns = hits(pig, "plasma_pool");
                        h.assertTrue(burns.size() == 3 || burns.size() == 4, "in two pools a pig is burnt as in one, once a second (D690), got " + burns);
                        for (int i = 1; i < burns.size(); i++) h.assertTrue(burns.get(i).at() - burns.get(i - 1).at() >= 20, "never twice in a second, got " + burns);
                        tidy(h, pig, p, other);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_burn_players", timeoutTicks = 500)
    public void it_burns_its_thrower_in_full_and_another_player_only_while_pvp_lets_it(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerLevel level = h.getLevel();
            boolean was = level.getServer().isPvpAllowed();
            String region = "bsp_weapons_pool_test";
            boolean guarded = RegionGuard.installed();
            if (guarded) RegionGuardGameTests.Rg.remove(level, region);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE), other = player(h, new Vec3(1.5, 2, 3.5), GameType.ADVENTURE);
            Runnable[] end = {() -> {
                level.getServer().setPvpAllowed(was);
                if (guarded) RegionGuardGameTests.Rg.remove(level, region);
            }};
            h.startSequence()
                    .thenExecute(() -> {
                        level.getServer().setPvpAllowed(true);
                        burst(h, p, new Vec3(12.5, 2, 12.5), end[0]);
                        Vec3 a = h.absoluteVec(new Vec3(12.5, 2, 13.5)), b = h.absoluteVec(new Vec3(12.5, 2, 11.5));
                        p.moveTo(a.x, a.y, a.z);
                        other.moveTo(b.x, b.y, b.z);
                    })
                    .thenExecuteAfter(5, () -> {
                        boolean ok = hits(p, "plasma_pool").size() == 1 && near(hits(p, "plasma_pool").get(0).amount(), 2) && hits(other, "plasma_pool").size() == 1;
                        String got = HITS.get(p.getUUID()) + " and " + HITS.get(other.getUUID());
                        // the say changes while the pool lies: with Region Guard a region with PvP denied is drawn over it, without it the server's PvP goes off
                        String drawn = null;
                        if (guarded) {
                            drawn = RegionGuardGameTests.Rg.protect(level, region, h.absolutePos(new BlockPos(6, 1, 6)), h.absolutePos(new BlockPos(18, 6, 18)));
                            if (drawn == null) drawn = RegionGuardGameTests.Rg.flag(level, region, "pvp", "deny");
                        } else {
                            level.getServer().setPvpAllowed(false);
                        }
                        if (!ok || drawn != null) end[0].run();
                        h.assertTrue(drawn == null, "the region is drawn: " + drawn);
                        h.assertTrue(ok, "its thrower is burnt for a whole heart (D691), another player as well, got " + got);
                    })
                    .thenExecuteAfter(45, () -> {
                        int others = hits(other, "plasma_pool").size(), own = hits(p, "plasma_pool").size(), tried = TRIED.getOrDefault(other.getUUID(), 0);
                        end[0].run();
                        level.getServer().setPvpAllowed(true);
                        h.assertTrue(others == 1, "where PvP is refused meanwhile the other player is burnt no more, got " + others);
                        h.assertTrue(!guarded || tried == 1, "and is not even tried where a region says no, got " + tried);
                        h.assertTrue(own == (guarded ? 3 : 1), "its thrower burns on in their own pool where only a region says no, got " + own);
                    })
                    .thenExecuteAfter(15, () -> {
                        int others = hits(other, "plasma_pool").size();
                        level.getServer().setPvpAllowed(was);
                        h.assertTrue(others == 2, "and allowed again they are burnt again, got " + others + ": " + HITS.get(other.getUUID()) + ", tried " + TRIED.get(other.getUUID()) + ", at " + level.getGameTime() + ", ground running " + TestGround.running(h) + ", pools " + everything(h).stream().map(e -> e.getType().toShortString() + " " + e.tickCount).toList());
                        tidy(h, p, other);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_burn", timeoutTicks = 500)
    public void with_its_thrower_gone_the_burst_and_the_pool_are_nobodys(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.SURVIVAL), other = player(h, new Vec3(12.5, 2, 9.5), GameType.ADVENTURE);
            var husk = mob(h, EntityType.HUSK, new Vec3(12.5, 2, 14.5));
            var pig = mob(h, EntityType.PIG, new Vec3(10.5, 2, 12.5));
            for (Mob m : List.of(husk, pig)) m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            PlasmaPoolEntity[] pool = new PlasmaPoolEntity[1];
            int[] before = new int[2];
            boolean was = h.getLevel().getServer().isPvpAllowed();
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(husk.tickCount >= 2 && pig.tickCount >= 2, "they are ticking"))
                    .thenExecute(() -> {
                        h.getLevel().getServer().setPvpAllowed(true);
                        pool[0] = burst(h, p, new Vec3(12.5, 2, 12.5), () -> h.getLevel().getServer().setPvpAllowed(was));
                    })
                    .thenExecuteAfter(22, () -> {
                        before[0] = hits(pig, "plasma_pool").size();
                        before[1] = hits(other, "plasma_pool").size();
                        boolean theirs = pool[0].thrower() == p && before[0] == 1 && before[1] == 1 && hits(husk, "plasma_pool").size() == 1 && husk.getLastHurtByMob() == p;
                        p.setHealth(0); // dead: gone, whoever comes back in their name
                        if (!theirs) h.getLevel().getServer().setPvpAllowed(was);
                        h.assertTrue(theirs, "while its thrower is here the pool burns everyone, as theirs, got " + HITS.get(pig.getUUID()) + HITS.get(other.getUUID()) + HITS.get(husk.getUUID()));
                    })
                    .thenExecuteAfter(45, () -> {
                        h.getLevel().getServer().setPvpAllowed(was);
                        h.assertTrue(pool[0].thrower() == null && !pool[0].isRemoved(), "with its thrower dead the pool is nobody's");
                        h.assertTrue(hits(pig, "plasma_pool").size() == before[0] && hits(pig, "plasma_spill").isEmpty() && hits(other, "plasma_pool").size() == before[1] && hits(other, "plasma_spill").isEmpty(), "it burns no player and no animal");
                        h.assertTrue(hits(husk, "plasma_spill").size() == 2 && husk.getLastDamageSource() != null && husk.getLastDamageSource().getEntity() == null, "and hostile creatures as nobody's, got " + HITS.get(husk.getUUID()) + " by " + h.getLevel().getGameTime() + ", pool ticks " + pool[0].tickCount + ", husk ticks " + husk.tickCount + ", standing in it " + pool[0].standsIn(husk) + " at " + h.relativeVec(husk.position()));
                        // and a burst whose thrower has gone breaks nothing and hurts hostile creatures only
                        pool[0].discard();
                        h.setBlock(new BlockPos(14, 2, 12), Blocks.STONE);
                        float pigs = pig.getHealth(), husks = husk.getHealth(), others = other.getHealth();
                        lay(h, p, new Vec3(12.5, 2, 12.5), 0).burst();
                        h.assertTrue(pig.getHealth() == pigs && other.getHealth() == others && husk.getHealth() < husks && h.getBlockState(new BlockPos(14, 2, 12)).is(Blocks.STONE), "a dead thrower's burst is nobody's");
                        tidy(h, husk, pig, p, other);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_burn", timeoutTicks = 500)
    public void a_test_dummy_in_a_pool_names_it_and_an_armour_stand_is_left_alone(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_SWORD));
            burst(h, p, new Vec3(12.5, 2, 12.5));
            var dummy = DummyGameTests.dummy(h, new BlockPos(12, 2, 13));
            h.setBlock(new BlockPos(12, 1, 13), Blocks.OBSIDIAN);
            var stand = h.spawn(EntityType.ARMOR_STAND, new Vec3(12.5, 2, 11.5));
            h.startSequence().thenExecuteAfter(5, () -> {
                h.assertTrue(dummy.hits() == 1 && near(dummy.total(), 2) && near(dummy.unarmoured(), 2), "a Test Dummy reads a heart, got " + dummy.hits() + " hits of " + dummy.total());
                h.assertTrue(com.mrgregles.bsp_weapons.dummy.TestDummyEntity.nameOf(dummy.getLastDamageSource() == null ? h.getLevel().damageSources().generic() : dummy.getLastDamageSource()).getString()
                        .equals(ModEntities.PLASMA_POOL.get().getDescription().getString()), "by the pool's name, not what is in its thrower's hand");
                h.assertTrue(stand.isAlive(), "an armour stand is not anyone it burns");
                tidy(h, dummy, stand, p);
            }).thenSucceed();
        });
    }

    // ---- what a client is told ----

    @GameTest(template = EMPTY, batch = "plasma_pool", timeoutTicks = 500)
    public void a_client_is_sent_where_the_plasma_lies(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            PlasmaPoolEntity pool = burst(h, p, new Vec3(12.5, 2, 12.5));
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            pool.writeSpawnData(buf);
            PlasmaPoolEntity seen = new PlasmaPoolEntity(ModEntities.PLASMA_POOL.get(), h.getLevel());
            seen.readSpawnData(buf);
            h.assertTrue(seen.spots().equals(pool.spots()) && seen.radius() == 4 && pool.spots().size() > 40 && buf.readableBytes() == 0, "the same spots, " + pool.spots().size() + " of them");
            h.assertTrue(seen.getBoundingBoxForCulling().getXsize() > 7, "and it is drawn whenever any of them may be seen");
            h.assertTrue(pool.thrower() == p, "it is its thrower's");
            p.discard();
            h.assertTrue(pool.thrower() == null, "and nobody's once they have left");
            tidy(h, p);
            h.succeed();
        });
    }

    // ---- beside other hits, and beside a region ----

    /** A burn neither shields its victim from the next blow nor lets a second heavy one through. */
    @GameTest(template = EMPTY, batch = "plasma_burn", timeoutTicks = 500)
    public void a_burn_takes_no_part_in_how_other_hits_are_weighed(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            burst(h, p, new Vec3(12.5, 2, 12.5));
            var husk = mob(h, EntityType.HUSK, new Vec3(12.5, 2, 13.5));
            var magic = h.getLevel().damageSources().magic();
            float[] left = new float[1];
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(hits(husk, "plasma_pool").size() == 1, "it is burnt"))
                    .thenExecute(() -> {
                        left[0] = husk.getHealth();
                        husk.hurt(magic, 1);
                        h.assertTrue(near(left[0] - husk.getHealth(), 1), "a light blow right after a burn counts whole, got " + (left[0] - husk.getHealth()));
                    })
                    .thenExecuteAfter(14, () -> {
                        left[0] = husk.getHealth();
                        husk.hurt(magic, 6);
                        h.assertTrue(near(left[0] - husk.getHealth(), 6), "a heavy one before the next burn too, got " + (left[0] - husk.getHealth()));
                    })
                    .thenWaitUntil(() -> h.assertTrue(hits(husk, "plasma_pool").size() == 2, "it is burnt again"))
                    .thenExecute(() -> {
                        left[0] = husk.getHealth();
                        husk.hurt(magic, 6);
                        h.assertTrue(near(left[0] - husk.getHealth(), 0), "and a second heavy one within half a second of the first counts no more than without a burn, got " + (left[0] - husk.getHealth()));
                        tidy(h, husk, p);
                    })
                    .thenSucceed();
        });
    }

    /** With Region Guard loaded: where a region allows no blast, none of the plasma lies and nobody burns. */
    @GameTest(template = EMPTY, batch = "plasma_region", timeoutTicks = 500)
    public void no_plasma_lies_where_a_region_allows_no_blast(GameTestHelper h) {
        if (!RegionGuard.installed()) {
            h.succeed();
            return;
        }
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerLevel level = h.getLevel();
            String region = "bsp_weapons_plasma_region_test";
            RegionGuardGameTests.Rg.remove(level, region);
            String drawn = RegionGuardGameTests.Rg.protect(level, region, h.absolutePos(new BlockPos(14, 1, 6)), h.absolutePos(new BlockPos(20, 6, 18)));
            if (drawn == null) drawn = RegionGuardGameTests.Rg.flag(level, region, "other-explosion", "deny");
            if (drawn != null) RegionGuardGameTests.Rg.remove(level, region);
            h.assertTrue(drawn == null, "the region is drawn: " + drawn);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            PlasmaPoolEntity pool = burst(h, p, new Vec3(12.5, 2, 12.5));
            boolean outside = liesAt(h, pool, 13, 2, 12), inside = liesInColumn(h, pool, 14, 12) || liesInColumn(h, pool, 15, 12);
            // one stands outside, one inside with a foot over the edge
            var out = mob(h, EntityType.HUSK, new Vec3(12.5, 2, 14.5));
            var in = mob(h, EntityType.HUSK, new Vec3(14.2, 2, 12.5));
            boolean over = pool.standsIn(in);
            h.startSequence().thenExecuteAfter(30, () -> {
                RegionGuardGameTests.Rg.remove(level, region);
                h.assertTrue(outside && !inside, "it lies up to the region and not in it");
                h.assertTrue(over && hits(in, "plasma_pool").isEmpty(), "one who stands in the region is not burnt, got " + HITS.get(in.getUUID()));
                h.assertTrue(hits(out, "plasma_pool").size() == 2, "one outside it is, got " + HITS.get(out.getUUID()));
                tidy(h, out, in, p);
            }).thenSucceed();
        });
    }
}
