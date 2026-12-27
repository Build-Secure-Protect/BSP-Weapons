package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.item.GrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Blast;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.Damage;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.EmpBurst;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.PlasmaPoolEntity;
import com.mrgregles.bsp_weapons.weapon.ThrownGrenade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.burst;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.hardFloor;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.hits;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.lay;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.mob;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.near;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.player;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.pvp;
import static com.mrgregles.bsp_weapons.gametest.PlasmaGrenadeBurstGameTests.tidy;

/**
 * WP-17f, what the audit of the whole Plasma Grenade found wrong or held by no test: the wait on the hotbar after a death or in
 * another world, a burst that leaves no pool, Resistance, the most a pool burns at once, a thrower in another world, the fuse
 * in ground that stood still, three bounces, ground that is not loaded, a server without PvP, and a region's say on the burst.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PlasmaAuditGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** Those a Plasma Grenade's burst tried to hurt, whether another mod or the game then refused it or not. */
    private static final Set<UUID> BURST_TRIED = ConcurrentHashMap.newKeySet();

    static {
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST, true, LivingAttackEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer && e.getSource().is(Damage.PLASMA)) BURST_TRIED.add(e.getEntity().getUUID());
        });
    }

    /** Sets when a grenade left the hand, by the game's clock. */
    @SuppressWarnings("unchecked")
    private static void thrownAt(ThrownGrenade g, long time) {
        try {
            var field = ThrownGrenade.class.getDeclaredField("THROWN_AT");
            field.setAccessible(true);
            g.getEntityData().set((EntityDataAccessor<Long>) field.get(null), time);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("the test cannot set a grenade's clock", e);
        }
    }

    /** Tells of it as the game does, which shows that the mod listens; with the optional BSP mods loaded only the mod itself, since LuckPerms has no record of a test's player. */
    private static <E extends PlayerEvent> void tell(E event, java.util.function.Consumer<E> alone) {
        if (RegionGuard.installed()) alone.accept(event);
        else MinecraftForge.EVENT_BUS.post(event);
    }

    /** A client's player is another one after a death and in another world, with an empty hotbar's worth of waits: the server tells it again. */
    @GameTest(template = EMPTY, batch = "plasma_throw")
    public void the_hotbar_is_told_of_the_wait_again_after_a_death_and_in_another_world(GameTestHelper h) {
        GrenadeItem plasma = ModItems.PLASMA_GRENADE.get(), arc = ModItems.ARC_GRENADE.get();
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        p.getPersistentData().putLong(plasma.readyAt(), h.getLevel().getGameTime() + 250);
        h.assertTrue(!p.getCooldowns().isOnCooldown(plasma), "nothing shows yet");
        tell(new PlayerEvent.PlayerRespawnEvent(p, false), GrenadeThrow::onRespawn);
        h.assertTrue(p.getCooldowns().isOnCooldown(plasma) && !p.getCooldowns().isOnCooldown(arc), "after a death the kind that waits shows it, and only that one");
        p.getCooldowns().removeCooldown(plasma);
        tell(new PlayerEvent.PlayerChangedDimensionEvent(p, Level.OVERWORLD, Level.NETHER), GrenadeThrow::onChangedDimension);
        h.assertTrue(p.getCooldowns().isOnCooldown(plasma) && !p.getCooldowns().isOnCooldown(arc), "and in another world");
        h.assertTrue(GrenadeThrow.waitLeft(p, plasma) == 250, "the wait itself is as long as it was");
        h.succeed();
    }

    /** D690: the burst's hit is that second's burn even where it leaves no pool of its own. */
    @GameTest(template = EMPTY, batch = "plasma_burn", timeoutTicks = 500)
    public void a_burst_too_high_to_leave_a_pool_still_counts_as_that_seconds_burn(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            burst(h, p, new Vec3(8.5, 2, 8.5));
            Mob husk = mob(h, EntityType.HUSK, new Vec3(18.5, 5.5, 18.5));
            husk.setNoGravity(true);
            husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(husk.tickCount >= 2, "it is ticking"))
                    .thenExecute(() -> {
                        PlasmaGrenadeEntity g = lay(h, p, new Vec3(18.5, 8, 18.5), 0);
                        g.burst();
                        h.assertTrue(g.blast() != null && !g.blast().stopped() && g.pool() == null, "six blocks over the floor it leaves no pool");
                        h.assertTrue(hits(husk, "plasma").size() == 1, "and hurts one in the air beside it");
                        husk.setNoGravity(false);
                        Vec3 in = h.absoluteVec(new Vec3(8.5, 2, 9.5));
                        husk.setPos(in.x, in.y, in.z);
                    })
                    .thenExecuteAfter(12, () -> h.assertTrue(hits(husk, "plasma_pool").isEmpty(), "another pool does not burn it within a second of that, got " + hits(husk, "plasma_pool")))
                    .thenExecuteAfter(12, () -> {
                        h.assertTrue(hits(husk, "plasma_pool").size() == 1, "and does once the second is over, got " + hits(husk, "plasma_pool"));
                        tidy(h, husk, p);
                    })
                    .thenSucceed();
        });
    }

    /** D689 as built: nothing worn counts against the pool, Resistance does. */
    @GameTest(template = EMPTY, batch = "plasma_burn", timeoutTicks = 500)
    public void resistance_softens_the_pools_burn(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            burst(h, p, new Vec3(12.5, 2, 12.5));
            Mob husk = mob(h, EntityType.HUSK, new Vec3(12.5, 2, 13.5));
            husk.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 1));
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(hits(husk, "plasma_pool").size() == 1, "it is burnt"))
                    .thenExecute(() -> {
                        h.assertTrue(near(hits(husk, "plasma_pool").get(0).amount(), 1.2), "Resistance II takes two fifths of it, got " + hits(husk, "plasma_pool"));
                        tidy(h, husk, p);
                    })
                    .thenSucceed();
        });
    }

    // a batch of its own: it changes the server's PvP setting over several ticks
    @GameTest(template = EMPTY, batch = "plasma_burn_crowd", timeoutTicks = 500)
    public void a_pool_burns_sixty_four_at_once_and_players_first(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            boolean was = h.getLevel().getServer().isPvpAllowed();
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE), other = player(h, new Vec3(1.5, 2, 3.5), GameType.ADVENTURE);
            List<Mob> pigs = new ArrayList<>();
            burst(h, p, new Vec3(12.5, 2, 12.5));
            for (int i = 0; i < 80; i++) pigs.add(mob(h, EntityType.PIG, new Vec3(10.5 + i % 9 * 0.5, 2, 10.5 + i / 9 * 0.5)));
            Vec3 in = h.absoluteVec(new Vec3(12.5, 2, 14.5));
            other.moveTo(in.x, in.y, in.z);
            h.getLevel().getServer().setPvpAllowed(true); // last, so that nothing that fails before it leaves it on
            h.startSequence().thenExecuteAfter(8, () -> {
                h.getLevel().getServer().setPvpAllowed(was);
                List<LivingEntity> all = new ArrayList<>(pigs);
                all.add(other);
                h.assertTrue(all.stream().allMatch(e -> hits(e, "plasma_pool").size() == 1), "everyone is burnt, a few a tick later");
                long first = all.stream().mapToLong(e -> hits(e, "plasma_pool").get(0).at()).min().orElse(0);
                h.assertTrue(all.stream().filter(e -> hits(e, "plasma_pool").get(0).at() == first).count() == 64, "sixty-four in the first tick, got " + all.stream().filter(e -> hits(e, "plasma_pool").get(0).at() == first).count());
                h.assertTrue(hits(other, "plasma_pool").get(0).at() == first, "the player among them");
                pigs.forEach(PlasmaAuditGameTests::tidyOne);
                tidy(h, p, other);
            }).thenSucceed();
        });
    }

    private static void tidyOne(Mob mob) {
        PlasmaGrenadeBurstGameTests.forget(mob);
        mob.discard();
    }

    @GameTest(template = EMPTY, batch = "plasma_pool", timeoutTicks = 500)
    public void a_thrower_in_another_world_owns_neither_grenade_nor_pool(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            PlasmaPoolEntity pool = burst(h, p, new Vec3(12.5, 2, 12.5));
            PlasmaGrenadeEntity g = lay(h, p, new Vec3(4.5, 2, 12.5), 0);
            h.assertTrue(pool.thrower() == p && g.thrower() == p, "both are theirs");
            ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
            h.assertTrue(nether != null, "there is another world");
            p.setServerLevel(nether);
            boolean gone = pool.thrower() == null && g.thrower() == null;
            p.setServerLevel(h.getLevel());
            h.assertTrue(gone, "and nobody's while they are in another world");
            tidy(h, p);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_throw", timeoutTicks = 500)
    public void one_kept_still_past_its_fuse_is_gone_without_a_burst(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            PlasmaGrenadeEntity[] g = new PlasmaGrenadeEntity[2];
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(h.getLevel().getGameTime() > ThrownGrenade.FUSE_TICKS + 40, "the world is old enough for a throw so long ago")) // a time of 0 or less is no time at all
                    .thenExecute(() -> {
                        g[0] = lay(h, p, new Vec3(12.5, 2, 12.5), 0);
                        g[1] = lay(h, p, new Vec3(18.5, 2, 18.5), 0);
                        thrownAt(g[0], h.getLevel().getGameTime() - ThrownGrenade.FUSE_TICKS - 40); // as if its ground had stood still for two seconds past the fuse
                        thrownAt(g[1], h.getLevel().getGameTime() - ThrownGrenade.FUSE_TICKS + 5);
                    })
                    .thenWaitUntil(() -> h.assertTrue(g[0].isRemoved() && g[1].isRemoved(), "both are gone"))
                    .thenExecute(() -> {
                        h.assertTrue(g[0].blast() == null, "one whose moment has long passed did not burst");
                        h.assertTrue(g[1].blast() != null, "one on time did");
                        tidy(h, p);
                    })
                    .thenSucceed();
        });
    }

    /** D454: straight down hard enough for a fourth bounce, it makes three. */
    @GameTest(template = EMPTY, batch = "plasma_throw", timeoutTicks = 500)
    public void it_bounces_three_times_and_no_more(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.ADVENTURE);
            PlasmaGrenadeEntity g = lay(h, p, new Vec3(12.5, 3, 12.5), 0);
            thrownAt(g, h.getLevel().getGameTime() + 200); // time to come to rest before it goes off
            g.setDeltaMovement(0, -1, 0);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(g.resting(), "it comes to rest"))
                    .thenExecute(() -> {
                        h.assertTrue(g.bounces() == 3, "after three bounces, got " + g.bounces());
                        tidy(h, p);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "plasma_pool", timeoutTicks = 500)
    public void no_ground_is_loaded_for_a_pool(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        PlasmaGrenadeEntity g = lay(h, null, new Vec3(3.5, 3, 3.5), 0);
        Vec3 far = new Vec3(1_000_008.5, 64, 1_000_008.5);
        List<PlasmaPoolEntity.Spot> spots = PlasmaPoolEntity.floors(level, far, 4, g);
        g.discard();
        int chunk = SectionPos.blockToSectionCoord(1_000_008);
        h.assertTrue(spots.isEmpty() && level.getChunkSource().getChunkNow(chunk, chunk) == null, "where the ground is not loaded nothing lies, and it stays so");
        h.succeed();
    }

    // ---- the burst ----

    @GameTest(template = EMPTY, batch = "plasma_burst", timeoutTicks = 500)
    public void what_holds_things_takes_its_block_damage_and_stands(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.SURVIVAL);
            BlockPos chest = new BlockPos(14, 2, 12), ender = new BlockPos(10, 2, 12);
            h.setBlock(chest, Blocks.CHEST);
            h.setBlock(ender, Blocks.ENDER_CHEST); // it holds things too, and takes far more than one burst, so the whole of the hit is read on it
            PlasmaGrenadeEntity g = lay(h, p, new Vec3(12.5, 2, 12.5), 0);
            Vec3 centre = g.position().add(0, g.getBbHeight() / 2, 0);
            g.burst();
            long now = h.getLevel().getGameTime();
            double want = 10 * Blast.share(Vec3.atCenterOf(h.absolutePos(ender)).distanceTo(centre), 4), got = BlockDamage.taken(h.getLevel(), h.absolutePos(ender), now);
            h.assertTrue(h.getBlockState(ender).is(Blocks.ENDER_CHEST) && want > 6 && near(got, want), "an ender chest takes its share of 10 Block damage and stands (D674), got " + got + " of " + want);
            double needed = BlockDamage.needed(Blocks.CHEST.defaultBlockState()), taken = BlockDamage.taken(h.getLevel(), h.absolutePos(chest), now);
            h.assertTrue(h.getBlockState(chest).is(Blocks.CHEST) && taken < needed && taken > needed * 0.99, "a chest is cracked as far as its last crack and stands, got " + taken + " of " + needed);
            tidy(h, p);
            h.succeed();
        });
    }

    /** Where the server lets no player hurt another, it lets none hurt themselves: the burst neither hurts nor throws its thrower, and an EMP does nothing to its own. */
    @GameTest(template = EMPTY, batch = "plasma_burst", timeoutTicks = 500)
    public void where_the_server_has_pvp_off_a_burst_spares_its_own_thrower(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerPlayer p = player(h, new Vec3(12.5, 2, 10.2), GameType.ADVENTURE);
            Vec3 at = new Vec3(12.5, 2, 12.5);
            var server = h.getLevel().getServer();
            boolean was = server.isPvpAllowed();
            float health = p.getHealth();
            server.setPvpAllowed(false);
            try {
                p.setDeltaMovement(Vec3.ZERO);
                PlasmaGrenadeEntity g = lay(h, p, at, 0);
                g.burst();
                h.assertTrue(p.getHealth() == health && p.getDeltaMovement().equals(Vec3.ZERO) && g.blast() != null && g.blast().hurt().isEmpty(), "the burst neither hurts nor throws its thrower");
                EmpBurst.detonate(h.getLevel(), h.absoluteVec(at), 4, p, 1, 100);
                h.assertTrue(p.getHealth() == health && !Disruption.disrupted(p), "nor is one caught in their own EMP");
            } finally {
                server.setPvpAllowed(was);
            }
            pvp(h, () -> {
                lay(h, p, at, 0).burst();
                h.assertTrue(p.getHealth() < health && p.getDeltaMovement().horizontalDistance() > 0.1, "with it on, both");
                EmpBurst.detonate(h.getLevel(), h.absoluteVec(at), 4, p, 1, 100);
                h.assertTrue(Disruption.disrupted(p), "and the EMP takes them too");
            }).run();
            tidy(h, p);
            h.succeed();
        });
    }

    /** With Region Guard loaded: where a region denies PvP the burst does not even try another player, and one that goes off where a region denies such explosions does nothing. */
    @GameTest(template = EMPTY, batch = "plasma_region", timeoutTicks = 500)
    public void a_region_has_its_say_on_the_burst(GameTestHelper h) {
        if (!RegionGuard.installed()) {
            h.succeed();
            return;
        }
        TestGround.whenRunning(h, () -> {
            hardFloor(h);
            ServerLevel level = h.getLevel();
            String region = "bsp_weapons_plasma_burst_test";
            BlockPos a = h.absolutePos(new BlockPos(14, 1, 6)), b = h.absolutePos(new BlockPos(20, 6, 18)), stone = new BlockPos(18, 2, 12);
            ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), GameType.SURVIVAL), other = player(h, new Vec3(14.5, 2, 12.5), GameType.ADVENTURE);
            h.setBlock(stone, Blocks.STONE);
            boolean was = level.getServer().isPvpAllowed();
            try {
                level.getServer().setPvpAllowed(true);
                RegionGuardGameTests.Rg.remove(level, region);
                String drawn = RegionGuardGameTests.Rg.protect(level, region, a, b);
                if (drawn == null) drawn = RegionGuardGameTests.Rg.flag(level, region, "pvp", "deny");
                h.assertTrue(drawn == null, "the region is drawn: " + drawn);
                BURST_TRIED.remove(other.getUUID());
                lay(h, p, new Vec3(12.5, 2, 12.5), 0).burst();
                h.assertTrue(!BURST_TRIED.contains(other.getUUID()) && hits(other, "plasma").isEmpty(), "a player where PvP is denied is not tried");
                String flagged = RegionGuardGameTests.Rg.flag(level, region, "other-explosion", "deny");
                h.assertTrue(flagged == null, "such explosions are denied: " + flagged);
                PlasmaGrenadeEntity g = lay(h, p, new Vec3(17.5, 2, 12.5), 0);
                g.burst();
                h.assertTrue(g.blast() != null && g.blast().stopped() && g.pool() == null && h.getBlockState(stone).is(Blocks.STONE), "a burst inside does nothing and leaves no pool");
                RegionGuardGameTests.Rg.remove(level, region);
                lay(h, p, new Vec3(12.5, 2, 12.5), 0).burst();
                h.assertTrue(BURST_TRIED.contains(other.getUUID()) && hits(other, "plasma").size() == 1, "with the region gone the same burst hurts them");
            } finally {
                level.getServer().setPvpAllowed(was);
                RegionGuardGameTests.Rg.remove(level, region);
            }
            tidy(h, p, other);
            h.succeed();
        });
    }
}
