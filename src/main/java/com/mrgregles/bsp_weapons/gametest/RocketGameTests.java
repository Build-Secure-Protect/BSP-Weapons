package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.weapon.Firing;
import com.mrgregles.bsp_weapons.weapon.LaserBoltEntity;
import com.mrgregles.bsp_weapons.weapon.RocketEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * WP-13b1, the Siege Launcher's rocket (D520, D521, D538, D547, D554): fired from its drum of four at its Shot speed, reloaded
 * from the Blast Rockets carried; it bursts where it meets a block or a creature, or at the end of its Range, hurting nothing
 * by its touch; any shot, arrow or blow sets it off where it is.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class RocketGameTests {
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

    /** A test's player looking along +x, in adventure mode, so a rocket of theirs that is not caught breaks nothing of the test's. */
    private static ServerPlayer shooter(GameTestHelper h, BlockPos at) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, net.minecraft.world.level.GameType.ADVENTURE);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(pos.x, pos.y, pos.z, -90f, 0f); // looks along +x
        return p;
    }

    /** A rocket of this test's at a relative place, with a Range of {@code range} and no blast: these tests are of the rocket's own rules, its blast's are BlastGameTests'. */
    private static RocketEntity rocket(GameTestHelper h, ServerPlayer by, Vec3 at, Vec3 velocity, double range) {
        RocketEntity r = new RocketEntity(h.getLevel(), by, 16, range, 0x19D3B0, 0);
        Vec3 abs = h.absoluteVec(at);
        r.setPos(abs.x, abs.y, abs.z);
        r.fly(velocity);
        h.getLevel().addFreshEntity(r);
        return r;
    }

    /** This shooter's rockets: a test asserts only on its own, since tests of a batch run side by side. */
    private static List<RocketEntity> rockets(GameTestHelper h, ServerPlayer by) {
        return h.getLevel().getEntitiesOfClass(RocketEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40), r -> r.getOwner() == by);
    }

    @GameTest(template = EMPTY, batch = "launcher_rocket", timeoutTicks = 200)
    public void the_launcher_fires_its_drum_of_four_and_reloads_from_the_rockets_carried(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            ServerPlayer p = shooter(h, new BlockPos(2, 2, 12));
            ItemStack gun = launcher();
            gun.getOrCreateTag().putInt(Firing.CHARGE, 4);
            for (int shot = 1; shot <= 4; shot++) {
                Firing.Refusal why = Firing.tryFire(level, p, gun);
                h.assertTrue(why == Firing.Refusal.NONE, "rocket " + shot + " fires: " + why);
                gun.getTag().remove(Firing.LAST_SHOT); // the wait between shots is the rounds code's own; skipped here
            }
            List<RocketEntity> out = rockets(h, p);
            try {
                h.assertTrue(out.size() == 4 && Firing.charge(gun) == 0, "four rockets leave the drum and it is empty: " + out.size() + ", " + Firing.charge(gun));
                RocketEntity r = out.get(0);
                h.assertTrue(Math.abs(r.getDeltaMovement().length() - 1) < 1e-6 && Math.abs(r.radius() - 4) < 1e-6 && Math.abs(r.damage() - 16) < 1e-6 && r.range() > 150 && r.getOwner() == p && r.fireImmune(),
                        "a block a tick, a blast of 4, Damage 16, its Range, its shooter's, never alight: " + r.getDeltaMovement().length() + ", " + r.radius() + ", " + r.damage() + ", " + r.range());
            } finally {
                out.forEach(RocketEntity::discard); // never left flying through the neighbouring tests, though a check fails
            }
            h.assertTrue(Firing.tryFire(level, p, gun) == Firing.Refusal.EMPTY && !Firing.reloading(gun, level.getGameTime()), "a fifth is refused, and with no rockets carried nothing reloads");
            p.getInventory().add(new ItemStack(ModItems.BLAST_ROCKET.get(), 6));
            h.assertTrue(Firing.tryFire(level, p, gun) == Firing.Refusal.EMPTY && Firing.reloading(gun, level.getGameTime()), "with rockets carried the reload starts");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_rocket", timeoutTicks = 200)
    public void a_rocket_bursts_at_the_end_of_its_range_at_a_block_and_at_a_creature_hurting_nothing_by_its_touch(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer p = shooter(h, new BlockPos(1, 2, 1));
            for (int x = 0; x <= 23; x++) for (int z : new int[]{4, 12, 20}) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            // lane 4: open air, a Range of 12 from x 2.5
            RocketEntity far = rocket(h, p, new Vec3(2.5, 3.2, 4.5), new Vec3(1, 0, 0), 12);
            // lane 8: a Range Target at x 10, facing the rocket: it reads nothing, for the touch does nothing
            h.setBlock(new BlockPos(10, 3, 8), com.mrgregles.bsp_weapons.registry.ModBlocks.RANGE_TARGET.get().defaultBlockState().setValue(com.mrgregles.bsp_weapons.target.RangeTargetBlock.FACING, net.minecraft.core.Direction.WEST));
            for (int x = 0; x <= 23; x++) h.setBlock(new BlockPos(x, 1, 8), Blocks.STONE);
            RocketEntity read = rocket(h, p, new Vec3(2.5, 3.5, 8.5), new Vec3(1, 0, 0), 40);
            // lane 12: a target block at x 10
            h.setBlock(new BlockPos(10, 3, 12), Blocks.TARGET);
            RocketEntity wall = rocket(h, p, new Vec3(2.5, 3.5, 12.5), new Vec3(1, 0, 0), 40);
            // lane 20: a husk standing at x 10
            Zombie husk = h.spawn(EntityType.HUSK, new Vec3(10.5, 2, 20.5));
            husk.setNoAi(true);
            float health = husk.getHealth();
            RocketEntity creature = rocket(h, p, new Vec3(2.5, 3.0, 20.5), new Vec3(1, 0, 0), 40);
            // three ticks on, the first is shoved upward and sideways: it keeps its course
            h.runAfterDelay(3, () -> far.setDeltaMovement(0, 2, 1));
            h.startSequence().thenWaitUntil(() -> h.assertTrue(far.isRemoved() && wall.isRemoved() && creature.isRemoved() && read.isRemoved(), "the four rockets have burst")).thenExecute(() -> {
                var targetEntity = (com.mrgregles.bsp_weapons.target.RangeTargetBlockEntity) h.getBlockEntity(new BlockPos(10, 3, 8));
                h.assertTrue(read.burstAt() != null && targetEntity.hits() == 0, "the Range Target is met and reads nothing: " + targetEntity.hits());
                h.assertTrue(far.burstAt() != null && wall.burstAt() != null && creature.burstAt() != null, "each burst, none faded: " + far.burstAt() + ", " + wall.burstAt() + ", " + creature.burstAt());
                Vec3 a = h.relativeVec(far.burstAt()), b = h.relativeVec(wall.burstAt()), c = h.relativeVec(creature.burstAt());
                h.assertTrue(Math.abs(a.x - 14.5) <= 1.01 && Math.abs(a.y - 3.2) < 0.01 && Math.abs(a.z - 4.5) < 0.01, "the first, shoved on its way, keeps its course and bursts in the air where its Range of 12 ends: " + a);
                h.assertTrue(Math.abs(b.x - 10) < 0.01 && h.getBlockState(new BlockPos(10, 3, 12)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER) > 0, "the second at the target block's face, which is told of the hit: " + b);
                h.assertTrue(c.x > 9 && c.x < 10.5 && husk.isAlive() && husk.getHealth() == health, "the third at the husk, which its touch does not hurt: " + c + ", " + husk.getHealth());
                husk.discard();
                for (int x = 0; x <= 23; x++) for (int z : new int[]{4, 8, 12, 20}) h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
                h.setBlock(new BlockPos(10, 3, 12), Blocks.AIR);
                h.setBlock(new BlockPos(10, 3, 8), Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_rocket", timeoutTicks = 100)
    public void a_shot_an_arrow_or_a_blow_sets_a_rocket_off_and_fire_does_not(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerLevel level = h.getLevel();
            ServerPlayer p = shooter(h, new BlockPos(1, 2, 1));
            // hanging still where nothing else meets it
            RocketEntity shot = rocket(h, p, new Vec3(12.5, 4, 4.5), Vec3.ZERO, 40);
            RocketEntity arrowed = rocket(h, p, new Vec3(12.5, 4, 12.5), Vec3.ZERO, 40);
            RocketEntity struck = rocket(h, p, new Vec3(12.5, 4, 20.5), Vec3.ZERO, 40);
            h.assertTrue(!struck.isPickable() && !struck.hurt(level.damageSources().playerAttack(p), 1) && !struck.isRemoved(), "just launched, it cannot be struck: its shooter's blow does not set it off at the muzzle");
            h.runAfterDelay(RocketEntity.UNSTRUCK_TICKS + 2, () -> {
                h.assertTrue(struck.isPickable() && !struck.hurt(level.damageSources().inFire(), 4) && !struck.isRemoved(), "fire with nobody behind it does not set it off");
                h.assertTrue(struck.hurt(level.damageSources().playerAttack(p), 1) && struck.isRemoved() && struck.burstAt() != null, "a blow does");
            });
            ServerPlayer other = shooter(h, new BlockPos(2, 3, 4));
            LaserBoltEntity lance = new LaserBoltEntity(level, other, 4, 0, 40, 0x19D3B0);
            Vec3 from = h.absoluteVec(new Vec3(3.5, 4, 4.5));
            lance.setPos(from.x, from.y, from.z);
            lance.fly(new Vec3(1, 0, 0));
            level.addFreshEntity(lance);
            Arrow arrow = new Arrow(level, h.absoluteVec(new Vec3(3.5, 4.1, 12.5)).x, h.absoluteVec(new Vec3(3.5, 4.1, 12.5)).y, h.absoluteVec(new Vec3(3.5, 4.1, 12.5)).z);
            arrow.setOwner(other);
            arrow.setNoGravity(true);
            arrow.setDeltaMovement(1.5, 0, 0);
            level.addFreshEntity(arrow);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(shot.isRemoved() && arrowed.isRemoved(), "the lance and the arrow have set theirs off")).thenExecute(() -> {
                h.assertTrue(shot.burstAt() != null && arrowed.burstAt() != null && lance.isRemoved() && lance.travelled() < 12, "each burst, and the lance ended there: " + lance.travelled());
                h.assertTrue(h.relativeVec(shot.burstAt()).distanceTo(new Vec3(12.5, 4, 4.5)) < 0.01 && h.relativeVec(arrowed.burstAt()).distanceTo(new Vec3(12.5, 4, 12.5)) < 0.01 && shot.tickCount < 60 && arrowed.tickCount < 60,
                        "each where it hung, well before it would end by itself: " + shot.tickCount + ", " + arrowed.tickCount);
                arrow.discard();
            }).thenSucceed();
        });
    }

    /** Where a mod stops a shot at a block, as BSP-Core's frozen ground does: the impact is refused with no damage. */
    private static final java.util.Set<BlockPos> STOP_AT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.ProjectileImpactEvent e) -> {
            if (e.getRayTraceResult() instanceof net.minecraft.world.phys.BlockHitResult b && STOP_AT.contains(b.getBlockPos()))
                e.setImpactResult(net.minecraftforge.event.entity.ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_rocket", timeoutTicks = 100)
    public void a_rocket_a_mod_stops_ends_there_unburst_and_one_is_nobodys_once_its_shooter_is_gone(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            ServerPlayer p = shooter(h, new BlockPos(1, 2, 1));
            BlockPos held = new BlockPos(12, 3, 8);
            h.setBlock(held, Blocks.STONE);
            h.setBlock(new BlockPos(20, 3, 8), Blocks.STONE);
            STOP_AT.add(h.absolutePos(held));
            RocketEntity r = new RocketEntity(h.getLevel(), p, 16, 40, 0x19D3B0, 4);
            Vec3 from = h.absoluteVec(new Vec3(4.5, 3.5, 8.5));
            r.setPos(from.x, from.y, from.z);
            r.fly(new Vec3(1, 0, 0));
            h.getLevel().addFreshEntity(r);
            h.assertTrue(!r.shouldBeSaved(), "a rocket is never written to disk");
            h.assertTrue(r.shooter() == p, "its shooter's while they are here");
            h.startSequence().thenWaitUntil(() -> h.assertTrue(r.isRemoved(), "the rocket has ended")).thenExecute(() -> {
                try {
                    h.assertTrue(r.burstAt() == null && r.blast() == null && h.relativeVec(r.position()).x < 12.5, "stopped by a mod at the block it meets, it ends there and does not burst: " + h.relativeVec(r.position()));
                    h.assertTrue(h.getBlockState(held).is(Blocks.STONE) && h.getBlockState(new BlockPos(20, 3, 8)).is(Blocks.STONE), "and goes no further");
                    RocketEntity gone = new RocketEntity(h.getLevel(), p, 16, 40, 0x19D3B0, 4);
                    p.discard();
                    h.assertTrue(gone.shooter() == null, "once its shooter has gone, its blast is nobody's");
                } finally {
                    STOP_AT.remove(h.absolutePos(held));
                    h.setBlock(held, Blocks.AIR);
                    h.setBlock(new BlockPos(20, 3, 8), Blocks.AIR);
                }
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "launcher_rocket", timeoutTicks = 100)
    public void a_rocket_carries_its_launchers_look_and_its_shooter_to_the_client(GameTestHelper h) throws Exception {
        ServerLevel level = h.getLevel();
        ServerPlayer p = shooter(h, new BlockPos(2, 2, 12));
        ResourceLocation iron = id("iron"), copper = id("copper");
        ItemStack gun = ModItems.weapon(LAUNCHER).of(new WeaponSpec(LAUNCHER, 1, List.of(new PartSpec(PartKind.BARREL, id("focused_barrel"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("magazine"), iron, Rarity.NORMAL), new PartSpec(PartKind.GRIP, id("standard_grip"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.WARHEAD, id("frag_warhead"), copper, Rarity.NORMAL), new PartSpec(PartKind.STOCK, id("skeleton_stock"), iron, Rarity.NORMAL)), Rarity.NORMAL, List.of()));
        gun.getOrCreateTag().putInt(Firing.CHARGE, 4);
        h.assertTrue(Firing.tryFire(level, p, gun) == Firing.Refusal.NONE, "it fires");
        List<RocketEntity> out = rockets(h, p);
        try {
            h.assertTrue(out.size() == 1, "one rocket");
            RocketEntity r = out.get(0);
            int ironColour = com.mrgregles.bsp_weapons.data.WeaponData.material(iron).colour(), copperColour = com.mrgregles.bsp_weapons.data.WeaponData.material(copper).colour();
            h.assertTrue(r.bodyColour() == ironColour && r.headColour() == copperColour && r.warhead() == 2, "its body in the Cell's metal, its warhead in the Warhead's, the Frag");
            // what a client is sent as it appears, read back into a rocket as a client makes one
            net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            r.writeSpawnData(buf);
            RocketEntity seen = new RocketEntity(com.mrgregles.bsp_weapons.registry.ModEntities.BLAST_ROCKET.get(), level);
            seen.readSpawnData(buf);
            h.assertTrue(seen.bodyColour() == ironColour && seen.headColour() == copperColour && seen.warhead() == 2 && Math.abs(seen.radius() - r.radius()) < 1e-4
                    && Math.abs(seen.range() - r.range()) < 1e-3 && seen.shooterId() == p.getId(), "a client learns its look, its blast's reach, its Range and its shooter");
            seen.discard();
        } finally {
            out.forEach(RocketEntity::discard);
        }
        for (int war = 0; war < 3; war++) {
            var in = RocketGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/rocket_flight_" + war + ".json");
            h.assertTrue(in != null, "the rocket's model in flight for warhead " + war);
            String model = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            in.close();
            h.assertTrue(model.contains("\"tintindex\":0") && model.contains("\"tintindex\":1"), "its body and its warhead tinted");
        }
        h.succeed();
    }
}
