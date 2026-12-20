package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** WP-13e, the Siege Launcher's sounds (D549): the thump at launch, the boom at the burst, a click and a clunk for each rocket a reload takes in, and how far each is heard. The whistle is the client's. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class LauncherSoundGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation LAUNCHER = id("siege_launcher");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack launcher() {
        ResourceLocation iron = id("iron");
        return ModItems.weapon(LAUNCHER).of(new WeaponSpec(LAUNCHER, 1, List.of(new PartSpec(PartKind.BARREL, id("focused_barrel"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("magazine"), iron, Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.WARHEAD, id("standard_warhead"), iron, Rarity.NORMAL), new PartSpec(PartKind.STOCK, id("skeleton_stock"), iron, Rarity.NORMAL)), Rarity.NORMAL, List.of()));
    }

    private static ServerPlayer shooter(GameTestHelper h, Vec3 at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, GameType.ADVENTURE); // its rockets' blasts break nothing of the test's
        Vec3 abs = h.absoluteVec(at);
        p.moveTo(abs.x, abs.y, abs.z, -90f, 0f);
        return p;
    }

    @GameTest(template = EMPTY, batch = "launcher_sound")
    public void each_sound_is_heard_as_far_as_decided(GameTestHelper h) {
        h.assertTrue(ModSounds.LAUNCHER_FIRE.get().getRange(1) == 48 && ModSounds.ROCKET_WHISTLE.get().getRange(1) == 32 && ModSounds.BLAST_BOOM.get().getRange(1) == 96,
                "the thump to 48 blocks, the whistle within 32, the boom to 96");
        h.assertTrue(ModSounds.LAUNCHER_CLICK.isPresent() && ModSounds.LAUNCHER_CLUNK.isPresent(), "the reload's click and clunk");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_sound", timeoutTicks = 200)
    public void the_launcher_thumps_and_its_blast_booms_where_it_bursts(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            ServerPlayer p = shooter(h, new Vec3(2.5, 3, 12.5));
            BlockPos wall = new BlockPos(14, 4, 12);
            h.setBlock(wall, Blocks.STONE);
            ItemStack gun = launcher();
            gun.getOrCreateTag().putInt(Firing.CHARGE, 4);
            Vec3 eye = p.getEyePosition();
            h.assertTrue(Firing.tryFire(level, p, gun) == Firing.Refusal.NONE, "it fires");
            h.assertTrue(MachineSoundGameTests.heardNear(eye, ModSounds.LAUNCHER_FIRE, 0.01) == 1 && MachineSoundGameTests.heardNear(eye, ModSounds.WEAPON_FIRE, 0.01) == 0, "a thump at the shooter, not the laser's sound");
            List<RocketEntity> out = level.getEntitiesOfClass(RocketEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40), r -> r.getOwner() == p);
            h.assertTrue(out.size() == 1, "one rocket");
            RocketEntity r = out.get(0);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(r.isRemoved(), "the rocket has burst")).thenExecute(() -> {
                try {
                    h.assertTrue(r.burstAt() != null && MachineSoundGameTests.heardNear(r.burstAt(), ModSounds.BLAST_BOOM, 0.01) == 1, "a boom where it burst");
                } finally {
                    h.setBlock(wall, Blocks.AIR);
                }
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_sound", timeoutTicks = 200)
    public void a_reload_clicks_and_clunks_once_for_each_rocket_it_takes_in(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer full = shooter(h, new Vec3(4.5, 2, 4.5)), short2 = shooter(h, new Vec3(16.5, 2, 16.5));
        ItemStack a = launcher(), b = launcher();
        full.getInventory().setItem(0, a);
        full.getInventory().add(new ItemStack(ModItems.BLAST_ROCKET.get(), 6));
        short2.getInventory().setItem(0, b);
        short2.getInventory().add(new ItemStack(ModItems.BLAST_ROCKET.get(), 2));
        // empty drums (a launcher is made full): the press starts the reload
        a.getOrCreateTag().putInt(Firing.CHARGE, 0);
        b.getOrCreateTag().putInt(Firing.CHARGE, 0);
        Firing.Refusal ra = Firing.check(a, level.getGameTime(), full), rb = Firing.check(b, level.getGameTime(), short2);
        h.assertTrue(ra == Firing.Refusal.EMPTY && rb == Firing.Refusal.EMPTY && Firing.reloading(a, level.getGameTime()) && Firing.reloading(b, level.getGameTime()),
                "both reload: " + ra + ", " + rb + ", carried " + Firing.roundsCarried(full, a) + ", " + Firing.roundsCarried(short2, b));
        long[] last = {-1};
        h.onEachTick(() -> { // the hotbar's tick, once a game tick, for the stack in hand
            if (level.getGameTime() == last[0]) return;
            last[0] = level.getGameTime();
            a.inventoryTick(level, full, 0, true);
            b.inventoryTick(level, short2, 0, true);
        });
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!Firing.reloading(a, level.getGameTime()) && !Firing.reloading(b, level.getGameTime()) && last[0] > 0, "the reloads are over")).thenExecute(() -> {
            Vec3 ea = full.getEyePosition(), eb = short2.getEyePosition();
            long ca = MachineSoundGameTests.heardNear(ea, ModSounds.LAUNCHER_CLICK, 0.01), ka = MachineSoundGameTests.heardNear(ea, ModSounds.LAUNCHER_CLUNK, 0.01);
            long cb = MachineSoundGameTests.heardNear(eb, ModSounds.LAUNCHER_CLICK, 0.01), kb = MachineSoundGameTests.heardNear(eb, ModSounds.LAUNCHER_CLUNK, 0.01);
            h.assertTrue(ca == 4 && ka == 4, "a full drum: four clicks and four clunks: " + ca + ", " + ka);
            h.assertTrue(cb == 2 && kb == 2 && Firing.charge(b) == 2, "two rockets carried: two of each, and two in the drum: " + cb + ", " + kb);
        }).thenSucceed();
    }
}
