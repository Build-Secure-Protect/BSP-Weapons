package com.mrgregles.bsp_weapons.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Fabrication;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.item.ArcGrenadeItem;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.ArcGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.Disruption;
import com.mrgregles.bsp_weapons.weapon.GrenadeThrow;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WP-12f, the audit's fixes (S1 to S4, S6, S7 of the 2026-12-17 audit): a thrower who has died, or come back as a new player with
 * the same name, is gone, so the burst is nobody's and leaves machines alone; a throw another mod refuses costs nothing; a
 * Fabricator job whose Engram is taken out waits until it is back; a still grenade moved by something regains its weight; a grenade
 * in the air between bounces cannot be set off.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class GrenadeAuditGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** Players whose grenades another mod refuses to let into the world, for the test of a refused throw. */
    private static final Set<UUID> REFUSED = ConcurrentHashMap.newKeySet();

    static {
        MinecraftForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (e.getEntity() instanceof ArcGrenadeEntity g && g.getOwner() != null && REFUSED.contains(g.getOwner().getUUID())) e.setCanceled(true);
        });
    }

    private static ServerPlayer thrower(GameTestHelper h, double x, double z) {
        ServerPlayer player = TestPlayers.mockServerPlayer(h);
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        player.setOnGround(true);
        return player;
    }

    private static ArcGrenadeEntity drop(GameTestHelper h, ServerPlayer by, double x, double y, double z) {
        ArcGrenadeEntity g = new ArcGrenadeEntity(h.getLevel(), by);
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        g.setPos(at.x, at.y, at.z);
        g.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    @GameTest(template = EMPTY, batch = "grenade_audit")
    public void a_thrower_who_died_or_came_back_as_a_new_player_is_gone(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer player = thrower(h, 3.5, 3.5);
            ArcGrenadeEntity g = new ArcGrenadeEntity(h.getLevel(), player);
            h.assertTrue(g.thrower() == player && g.actsOnMachines(), "with its thrower here, the burst is theirs and acts on machines");
            // the same player back after a death or a reconnect is a new entity with the same name and UUID
            ServerPlayer again = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(player.getUUID(), player.getGameProfile().getName()));
            g.setOwner(again);
            h.assertTrue(g.getOwner() == again && g.thrower() == null && !g.actsOnMachines(), "the player come back is not the thrower: the burst is nobody's and stops no machine (S1)");
            g.setOwner(player);
            player.setHealth(0);
            h.assertTrue(!player.isAlive() && g.thrower() == null && !g.actsOnMachines(), "a thrower lying dead is gone too, so no kill is theirs (S2)");
            ArcGrenadeEntity summoned = new ArcGrenadeEntity(com.mrgregles.bsp_weapons.registry.ModEntities.ARC_GRENADE.get(), h.getLevel());
            h.assertTrue(summoned.thrower() == null && summoned.actsOnMachines(), "one nobody threw acts on machines as nobody's, as the ball does");
            g.discard();
            summoned.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_audit")
    public void the_arc_disruptors_ball_has_the_same_rule_for_a_shooter_who_has_gone(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer player = thrower(h, 3.5, 3.5);
            com.mrgregles.bsp_weapons.weapon.PulseEntity ball = new com.mrgregles.bsp_weapons.weapon.PulseEntity(h.getLevel(), player, 2, 32, 0x19D3B0, 3, 60);
            h.assertTrue(ball.shooter() == player && ball.actsOnMachines(), "with its shooter here, the burst is theirs and acts on machines");
            ServerPlayer again = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(player.getUUID(), player.getGameProfile().getName()));
            ball.setOwner(again);
            h.assertTrue(ball.shooter() == null && !ball.actsOnMachines(), "the player come back is not the shooter: the burst is nobody's (D482)");
            ball.setOwner(player);
            player.setHealth(0);
            h.assertTrue(ball.shooter() == null && !ball.actsOnMachines(), "nor a shooter lying dead");
            ball.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_audit_burst", timeoutTicks = 200)
    public void a_dead_throwers_grenade_and_a_dead_shooters_ball_burst_as_nobodys(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            ServerPlayer player = thrower(h, 2.5, 2.5);
            net.minecraft.world.entity.monster.Zombie byGrenade = h.spawn(net.minecraft.world.entity.EntityType.HUSK, new Vec3(7.5, 2, 6.5)), byBall = h.spawn(net.minecraft.world.entity.EntityType.HUSK, new Vec3(17.5, 2, 16.5));
            byGrenade.setNoAi(true);
            byBall.setNoAi(true);
            h.setBlock(new BlockPos(5, 2, 7), com.mrgregles.bsp_weapons.registry.ModBlocks.WEAPON_ENHANCER.get());
            h.setBlock(new BlockPos(15, 2, 17), com.mrgregles.bsp_weapons.registry.ModBlocks.WEAPON_ENHANCER.get());
            var m1 = (com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity) h.getBlockEntity(new BlockPos(5, 2, 7));
            var m2 = (com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity) h.getBlockEntity(new BlockPos(15, 2, 17));
            m1.energy().set(5000);
            m2.energy().set(5000);
            ArcGrenadeEntity[] g = new ArcGrenadeEntity[1];
            com.mrgregles.bsp_weapons.weapon.PulseEntity[] ball = new com.mrgregles.bsp_weapons.weapon.PulseEntity[1];
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(byGrenade.tickCount >= 2 && byBall.tickCount >= 2, "the husks are ticking"))
                    .thenExecute(() -> {
                        g[0] = drop(h, player, 5.5, 2.5, 5.5);
                        ball[0] = new com.mrgregles.bsp_weapons.weapon.PulseEntity(h.getLevel(), player, 2, 32, 0x19D3B0, 3, 60);
                        Vec3 above = h.absoluteVec(new Vec3(15.5, 6, 15.5));
                        ball[0].setPos(above.x, above.y, above.z);
                        ball[0].setDeltaMovement(0, -1, 0);
                        player.setHealth(0); // dead, still in the world: the body is not the thrower (S2, D482)
                        h.getLevel().addFreshEntity(ball[0]);
                    })
                    .thenWaitUntil(() -> h.assertTrue(g[0].isRemoved() && ball[0].isRemoved(), "both burst"))
                    .thenExecute(() -> {
                        h.assertTrue(Disruption.disrupted(byGrenade) && Disruption.disrupted(byBall), "the husks are hit, as nobody's");
                        h.assertTrue(byGrenade.getLastHurtByMob() == null && byBall.getLastHurtByMob() == null, "and nobody is credited with the hit");
                        h.assertTrue(!com.mrgregles.bsp_weapons.machine.EmpStops.stopped(h.getLevel(), h.absolutePos(new BlockPos(5, 2, 7))) && m1.energy().getEnergyStored() == 5000
                                && !com.mrgregles.bsp_weapons.machine.EmpStops.stopped(h.getLevel(), h.absolutePos(new BlockPos(15, 2, 17))) && m2.energy().getEnergyStored() == 5000, "no machine is stopped or emptied");
                        byGrenade.discard();
                        byBall.discard();
                        for (int x = 0; x < 24; x++) for (int y = 1; y < 4; y++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "grenade_audit")
    public void a_throw_another_mod_refuses_costs_nothing(GameTestHelper h) {
        ServerPlayer player = thrower(h, 3.5, 3.5);
        REFUSED.add(player.getUUID());
        try {
            ItemStack stack = new ItemStack(ModItems.ARC_GRENADE.get(), 2);
            stack.releaseUsing(h.getLevel(), player, ArcGrenadeItem.USE_TICKS - 20);
            h.assertTrue(stack.getCount() == 2 && !GrenadeThrow.waiting(player, ModItems.ARC_GRENADE.get()) && !player.getCooldowns().isOnCooldown(ModItems.ARC_GRENADE.get()), "refused, no grenade is used and no wait starts (S3)");
        } finally {
            REFUSED.remove(player.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "grenade_audit")
    public void a_fabricator_job_waits_while_its_engram_is_out(GameTestHelper h) {
        Item charged = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "charged_magnatite_ingot"));
        if (charged == null || charged == Items.AIR) { h.fail("bsp_core:charged_magnatite_ingot is not registered in the test run"); return; }
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        MachineEnergy energy = new MachineEnergy(20000, 1000, 20000);
        Fabrication state = new Fabrication();
        inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(charged, 4));
        inv.setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.REDSTONE, 4));
        inv.setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get()));
        h.assertTrue(Fabricating.make(Job.recipe(new ResourceLocation(BspWeapons.MODID, "arc_grenade")), inv, energy, state, h.getLevel(), h.getLevel().random) == null, "the job starts");
        ItemStack engram = inv.getStackInSlot(Fabricating.ROLL).copy();
        inv.setStackInSlot(Fabricating.ROLL, ItemStack.EMPTY); // taken out straight after MAKE, to start another Fabricator
        int left = state.ticksLeft();
        for (int i = 0; i < Fabricating.ticks() + 20; i++) h.assertTrue(!Fabricating.tick(state, inv), "nothing comes out while the Engram is away");
        h.assertTrue(state.ticksLeft() == left && inv.getStackInSlot(Fabricating.OUT).isEmpty(), "the job's time is held, not run down (S4, D477)");
        Fabrication reloaded = new Fabrication();
        reloaded.load(state.save());
        h.assertTrue(reloaded.needs() != null && reloaded.needs().equals(ForgeRegistries.ITEMS.getKey(ModItems.ARC_GRENADE_ENGRAM.get())), "a saved job remembers the Engram it needs");
        inv.setStackInSlot(Fabricating.ROLL, engram);
        boolean placed = false;
        for (int i = 0; i < Fabricating.ticks() + 1 && !placed; i++) placed = Fabricating.tick(state, inv);
        h.assertTrue(placed && inv.getStackInSlot(Fabricating.OUT).is(ModItems.ARC_GRENADE.get()) && inv.getStackInSlot(Fabricating.OUT).getCount() == 4, "with the Engram back the job finishes: four grenades");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "grenade_audit", timeoutTicks = 200)
    public void in_the_air_between_bounces_it_cannot_be_set_off_and_a_still_one_moved_regains_its_weight(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            ServerPlayer player = thrower(h, 3.5, 3.5);
            ArcGrenadeEntity g = drop(h, player, 12.5, 4.5, 12.5);
            double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
            boolean[] sawAir = {false};
            h.onEachTick(() -> {
                if (g.isRemoved() || g.bounces() == 0 || g.getY() < floor + 0.15) return;
                sawAir[0] = true; // after a bounce, up in the air
                h.assertTrue(!g.lying() && !g.isPickable() && !g.hurt(h.getLevel().damageSources().playerAttack(player), 1f), "between bounces it cannot be aimed at or set off (S7)");
            });
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(g.resting() && g.lying() && g.isPickable(), "it comes to rest lying on the floor, where it can be set off"))
                    .thenExecute(() -> {
                        h.assertTrue(sawAir[0], "it bounced up into the air on the way");
                        g.setDeltaMovement(0.2, 0, 0); // pushed, as water or a piston would
                    })
                    .thenIdle(2)
                    .thenExecute(() -> {
                        h.assertTrue(!g.isNoGravity(), "a still grenade that is moved has its weight again (S6)");
                        g.discard();
                        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
                    })
                    .thenSucceed();
        });
    }
}
