package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_core.api.BspTotems;
import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModEntities;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Blast;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.PlasmaGrenadeEntity;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * A raider's blasts and Fortify (D597): the Siege Launcher's rocket and the Plasma Grenade go off as their thrower's own
 * explosion, so BSP-Core's Fortify saves an enemy base's blocks from them, but not while that raider's Siege runs, and a
 * raider's own totem still saves its blocks from them then.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SiegeBlastGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos TOTEM = new BlockPos(6, 2, 12);
    private static final List<BlockPos> WALL = List.of(new BlockPos(14, 2, 12), new BlockPos(12, 2, 14), new BlockPos(12, 2, 10), new BlockPos(13, 3, 13), new BlockPos(10, 2, 12));

    /** Sets the wall up, bursts a rocket or a grenade of this player's in its midst, and tells how many of its blocks went. */
    private static int broken(GameTestHelper h, ServerPlayer by, boolean grenade) {
        ServerLevel level = h.getLevel();
        for (BlockPos p : WALL) {
            h.setBlock(p, Blocks.STONE);
            BlockDamage.forget(level, h.absolutePos(p));
        }
        Vec3 at = h.absoluteVec(new Vec3(12.5, 2.2, 12.5));
        Blast.Result blast;
        if (grenade) {
            PlasmaGrenadeEntity g = new PlasmaGrenadeEntity(level, by);
            g.setItem(new ItemStack(ModItems.PLASMA_GRENADE.get()));
            g.setPos(at.x, at.y, at.z);
            level.addFreshEntity(g);
            g.burst();
            blast = g.blast();
            if (g.pool() != null) g.pool().discard();
        } else {
            RocketEntity r = new RocketEntity(level, by, 16, 40, 0x19D3B0, 4);
            r.setPos(at.x, at.y, at.z);
            level.addFreshEntity(r);
            r.burst(at);
            blast = r.blast();
        }
        h.assertTrue(blast != null && !blast.stopped(), "it goes off");
        int gone = (int) WALL.stream().filter(p -> h.getBlockState(p).isAir()).count();
        level.getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(12, 2, 12))).inflate(10)).forEach(Entity::discard);
        return gone;
    }

    private static void siege(ServerPlayer p, int ticks) {
        p.getPersistentData().putLong("bsp_core:SiegeUntil", p.getServer().overworld().getGameTime() + ticks);
    }

    @GameTest(template = EMPTY, batch = "siege_blast", timeoutTicks = 500)
    public void a_raiders_rocket_and_grenade_pass_fortify_only_while_their_siege_runs(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            for (int x = 1; x < 23; x++) for (int z = 1; z < 23; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.OBSIDIAN);
                for (int y = 2; y < 8; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
            ServerPlayer raider = TestPlayers.mockServerPlayer(h), other = TestPlayers.mockServerPlayer(h);
            for (ServerPlayer p : List.of(raider, other)) {
                Vec3 far = h.absoluteVec(new Vec3(20.5, 2, 20.5));
                p.moveTo(far.x, far.y, far.z, 0, 0);
                TestPlayers.setMode(p, GameType.SURVIVAL);
                level.addNewPlayer(p);
            }
            for (boolean grenade : new boolean[]{false, true}) h.assertTrue(broken(h, raider, grenade) == WALL.size(), what(grenade) + ": with no totem near, the whole wall goes");
            h.setBlock(TOTEM, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
            ShatterTotemBlockEntity totem = (ShatterTotemBlockEntity) h.getBlockEntity(TOTEM);
            try {
                totem.setOwner(new TotemOwner(UUID.randomUUID(), "wp_owner"));
                totem.setTier(TotemUpgrades.MAX_TIER);
                totem.setUpgradeLevel(TotemUpgrades.Buff.FORTIFY, 10); // saves every block it covers
                for (BlockPos p : WALL) h.assertTrue(BspTotems.blastProtection(level, h.absolutePos(p)) == 1, "Fortify covers the wall at " + p);
                for (boolean grenade : new boolean[]{false, true}) {
                    int before = broken(h, raider, grenade);
                    siege(raider, 100);
                    int during = broken(h, raider, grenade), mates = broken(h, other, grenade);
                    totem.setOwner(new TotemOwner(raider.getUUID(), "wp_owner"));
                    int own = broken(h, raider, grenade);
                    totem.setOwner(new TotemOwner(UUID.randomUUID(), "wp_owner"));
                    siege(raider, -1);
                    int after = broken(h, raider, grenade);
                    h.assertTrue(before == 0, what(grenade) + ": without a Siege Fortify saves the wall, lost " + before);
                    h.assertTrue(during == WALL.size(), what(grenade) + ": under the raider's Siege it goes, lost " + during);
                    h.assertTrue(mates == 0, what(grenade) + ": another player's blast is resisted meanwhile, lost " + mates);
                    h.assertTrue(own == 0, what(grenade) + ": the raider's own totem still saves its blocks from them, lost " + own);
                    h.assertTrue(after == 0, what(grenade) + ": and once the Siege is over it is as before, lost " + after);
                }
            } finally {
                totem.setOwner(null);
                h.setBlock(TOTEM, Blocks.AIR);
                for (BlockPos p : WALL) h.setBlock(p, Blocks.AIR);
                raider.discard();
                other.discard();
            }
            h.succeed();
        });
    }

    private static String what(boolean grenade) {
        return grenade ? "a Plasma Grenade" : "a rocket";
    }
}
