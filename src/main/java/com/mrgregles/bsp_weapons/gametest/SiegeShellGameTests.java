package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.ShellPath;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlock;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.weapon.BlockDamage;
import com.mrgregles.bsp_weapons.weapon.SiegeShellEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_core.totem.TotemUpgrades;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** WP-21b, a Siege turret's shells: taking its controls, laying its barrels, the arc (D902), the reload (D917), the blast and what it does to blocks (D904, D910). */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SiegeShellGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "siege_shell";
    /** The main space of one that stands, its front along x. */
    private static final BlockPos AT = new BlockPos(4, 2, 6);
    private static final String D = "dreadnought_chassis", A = "artillery_chassis", SHELLS = "siege_barrel";
    private static boolean pvp;

    @BeforeBatch(batch = BATCH)
    public static void before(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
    }

    @AfterBatch(batch = BATCH)
    public static void after(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    // ---- what the tests are made of

    private static ItemStack turret(String... parts) {
        List<PartSpec> specs = new ArrayList<>();
        for (String p : parts) {
            ResourceLocation id = new ResourceLocation(BspWeapons.MODID, p);
            specs.add(new PartSpec(WeaponData.partType(id).kind(), id, new ResourceLocation(BspWeapons.MODID, "iron"), Rarity.NORMAL));
        }
        return ((TurretItem) ModItems.SIEGE_TURRET.get()).of(new TurretSpec(new ResourceLocation(BspWeapons.MODID, "siege_turret"), 1, specs));
    }

    private static ServerPlayer owner(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 4.5, 2, 9);
        look(p, new Vec3(1, 0, 0)); // towards x, where one they set down will face
        return p;
    }

    private static SiegeTurretBlockEntity folded(GameTestHelper h, ServerPlayer p, String... parts) {
        HiddenBaseGameTests.click(h, p, h.absolutePos(AT.below()), Direction.UP, turret(parts), false);
        SiegeTurretBlockEntity be = SiegeTurretBlock.of(h.getLevel(), h.absolutePos(AT));
        h.assertTrue(be != null, "it stands");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        be.energy().set(500000);
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().insertItem(i, new ItemStack(ModItems.SIEGE_SHELL.get(), 16), false);
        return be;
    }

    /** One that stands unfolded, full of power and shells. */
    private static SiegeTurretBlockEntity stands(GameTestHelper h, ServerPlayer p, String... parts) {
        SiegeTurretBlockEntity be = folded(h, p, parts);
        for (int i = 0; i < 200; i++) be.serverTick();
        return be;
    }

    private static void click(GameTestHelper h, ServerPlayer p) {
        BlockPos pos = h.absolutePos(AT.offset(0, 1, 1));
        h.getLevel().getBlockState(pos).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
    }

    private static boolean holds(SiegeTurretBlockEntity be, ServerPlayer p) {
        return p.getUUID().equals(be.gun().gunner()) && Gunners.base(p) == be;
    }

    /** Ends the grace a player has after they come into the world: a hit counts. */
    private static ServerPlayer mortal(ServerPlayer p) {
        try {
            java.lang.reflect.Field safe = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            safe.setAccessible(true);
            safe.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return p;
    }

    private static void look(ServerPlayer p, Vec3 way) {
        p.setYRot((float) -Math.toDegrees(Math.atan2(way.x, way.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z))));
    }

    private static List<SiegeShellEntity> shells(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(SiegeShellEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 24, 24))).inflate(2));
    }

    private static Pig pig(GameTestHelper h, double x, double y, double z) {
        Pig pig = EntityType.PIG.create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        pig.moveTo(at.x, at.y, at.z, 0, 0);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        pig.setHealth(1000);
        h.getLevel().addFreshEntity(pig);
        return pig;
    }

    private static SiegeShellEntity shell(GameTestHelper h, LivingEntity gunner, double x, double y, double z) {
        SiegeShellEntity s = new SiegeShellEntity(h.getLevel(), gunner, 30, 30, 5);
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        s.moveTo(at.x, at.y, at.z);
        h.getLevel().addFreshEntity(s);
        return s;
    }

    private static void burst(GameTestHelper h, LivingEntity gunner, double x, double y, double z) {
        shell(h, gunner, x, y, z).burst(h.absoluteVec(new Vec3(x, y, z)));
    }

    private static void fill(GameTestHelper h, Block block, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            h.setBlock(new BlockPos(x, y, z), block);
            BlockDamage.forget(h.getLevel(), h.absolutePos(new BlockPos(x, y, z)));
        }
    }

    private static void is(GameTestHelper h, double got, double want, double by, String what) {
        h.assertTrue(Math.abs(got - want) <= by, what + ": " + got + ", not " + want);
    }

    // ---- the controls

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void an_empty_hand_takes_the_controls_of_one_that_stands_and_throws_shells(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = TurretAiGameTests.player(h, 4.5, 2, 9);
            SiegeTurretBlockEntity be = folded(h, p, D, SHELLS);
            click(h, p);
            h.assertTrue(!holds(be, p), "not before it has unfolded");
            for (int i = 0; i < 200; i++) be.serverTick();
            click(h, raider);
            h.assertTrue(!holds(be, raider), "a raider is refused");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.STONE));
            click(h, p);
            h.assertTrue(!holds(be, p), "nor with something in hand");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            click(h, p);
            h.assertTrue(holds(be, p), "its owner's empty hand takes them");
            be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
            be.serverTick();
            h.assertTrue(!holds(be, p), "and they are let go as it folds up");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void without_power_or_under_an_emp_nobody_takes_it_and_a_beam_does_not_fire_yet(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity beam = stands(h, p, D, "beam_barrel");
            click(h, p);
            h.assertTrue(!holds(beam, p), "a beam has no controls yet");
            h.getLevel().removeBlock(beam.getBlockPos(), false);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            be.energy().set(0);
            click(h, p);
            h.assertTrue(!holds(be, p), "no power, no controls");
            be.energy().set(1000);
            click(h, p);
            h.assertTrue(holds(be, p), "with power they are taken");
            EmpStops.stop(h.getLevel(), be.getBlockPos(), 100);
            be.serverTick();
            h.assertTrue(!holds(be, p), "an EMP has them let go");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void the_barrels_follow_the_look_at_its_own_speed_and_tip_only_so_far(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            click(h, p);
            look(p, new Vec3(0, 0, -1)); // a quarter to one side
            for (int i = 0; i < 20; i++) be.serverTick();
            is(h, Math.abs(Math.toDegrees(be.gun().pose().turn())), 20, 0.01, "in a second it turns 20 degrees");
            for (int i = 0; i < 80; i++) be.serverTick();
            is(h, Math.abs(Math.toDegrees(be.gun().pose().turn())), 90, 0.01, "and comes round to the look");
            look(p, new Vec3(0, 1, -0.05));
            for (int i = 0; i < 200; i++) be.serverTick();
            is(h, Math.toDegrees(be.gun().pose().up()), 45, 0.01, "no further up than 45 degrees");
            look(p, new Vec3(0, -1, -0.05));
            for (int i = 0; i < 200; i++) be.serverTick();
            is(h, Math.toDegrees(be.gun().pose().up()), -5, 0.01, "nor further down than 5");
            look(p, new Vec3(0, Math.tan(Math.toRadians(20)), -1));
            for (int i = 0; i < 200; i++) be.serverTick();
            is(h, Math.toDegrees(be.gun().pose().up()), 20, 0.01, "between them as the gunner looks, whatever is under the crosshair");
            h.succeed();
        });
    }

    // ---- the arc

    @GameTest(template = EMPTY, batch = BATCH)
    public void from_45_degrees_a_shell_reaches_what_its_sheet_says(GameTestHelper h) {
        for (double reach : new double[]{96, 128}) {
            double best = 0, at45 = 0;
            for (int up = 5; up <= 45; up += 5) {
                double a = Math.toRadians(up);
                Vec3 way = ShellPath.thrown(new Vec3(Math.cos(a), Math.sin(a), 0), ShellPath.speed(reach)), at = Vec3.ZERO, last = at;
                while (at.y >= 0) {
                    last = at;
                    at = at.add(way);
                    way = ShellPath.fall(way);
                }
                double x = last.x + (at.x - last.x) * last.y / (last.y - at.y);
                h.assertTrue(x > best, "the further up, the further it goes: " + up);
                best = x;
                if (up == 45) at45 = x;
            }
            is(h, at45, reach, 1, "over level ground");
        }
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            is(h, stands(h, p, D, SHELLS).sheet().get(Stat.RANGE), 96, 0.01, "the Dreadnought's");
            h.getLevel().removeBlock(h.absolutePos(AT), false);
            is(h, stands(h, p, A, SHELLS).sheet().get(Stat.RANGE), 128, 0.01, "the Open Breech's");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void it_flies_over_a_wall_and_bursts_where_the_mark_says(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            fill(h, Blocks.OBSIDIAN, 1, 1, 12, 22, 1, 16);
            fill(h, Blocks.OBSIDIAN, 10, 2, 12, 10, 4, 16);
            SiegeShellEntity s = shell(h, p, 3.5, 2.5, 14.5);
            Vec3 from = s.position(), way = ShellPath.thrown(new Vec3(1, 1, 0), ShellPath.speed(14));
            ShellPath.Landing mark = ShellPath.lands(h.getLevel(), from, way, h.absolutePos(new BlockPos(0, 20, 0)));
            h.assertTrue(mark != null && h.relativeVec(mark.at()).x > 15, "the mark lies behind the wall: " + (mark == null ? null : h.relativeVec(mark.at())));
            s.fly(way);
            h.assertTrue(!s.guided() && !s.guidedSeen(), "nobody steers it");
            h.startSequence().thenWaitUntil(() -> h.assertTrue(s.burstAt() != null, "it comes down")).thenExecute(() -> {
                h.assertTrue(s.burstAt().distanceTo(mark.at()) < 0.05, "where the mark was: " + s.burstAt() + ", " + mark.at());
                is(h, s.tickCount, mark.ticks(), 1, "when it said");
                h.assertBlockPresent(Blocks.OBSIDIAN, new BlockPos(10, 4, 14));
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_shell_in_flight_can_be_shot_down_but_not_by_those_beside_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), q = TurretAiGameTests.player(h, 20, 2, 20);
            SiegeShellEntity one = shell(h, p, 8.5, 10, 8.5), two = shell(h, p, 10.5, 10, 8.5), other = shell(h, q, 8.5, 10, 14.5), meets = shell(h, p, 10.5, 10, 14.5);
            for (SiegeShellEntity s : List.of(two, meets)) for (int i = 0; i < 6; i++) s.tickCount++; // past the ticks in which nothing strikes it
            one.fly(new Vec3(3, 0, 0));
            other.fly(new Vec3(3, 0, 0));
            one.tick();
            other.tick();
            h.assertTrue(one.burstAt() == null && two.burstAt() == null, "one gunner's shells pass each other");
            h.assertTrue(other.burstAt() != null, "another's is met");
            h.assertTrue(two.hurt(h.getLevel().damageSources().playerAttack(q), 1) && two.burstAt() != null, "a blow sets it off");
            shells(h).forEach(Entity::discard);
            h.succeed();
        });
    }

    // ---- firing

    /** Ticks between two salvos of a turret of these parts, its trigger held; checks what each salvo spends. */
    private static int reload(GameTestHelper h, ServerPlayer p, int barrels, String... parts) {
        SiegeTurretBlockEntity be = stands(h, p, parts);
        click(h, p);
        look(p, new Vec3(1, 1, 0));
        Gunners.trigger(p, true);
        int had = be.roundsLeft(), first = -1, second = -1;
        for (int i = 0; i < 400 && second < 0; i++) {
            be.serverTick();
            int spent = had - be.roundsLeft();
            if (spent == 0) continue;
            h.assertTrue(spent == barrels && shells(h).size() == barrels, "one shell a barrel: " + spent + " spent, " + shells(h).size() + " in the air, of " + barrels);
            shells(h).forEach(Entity::discard);
            had -= spent;
            if (first < 0) first = i;
            else second = i;
        }
        h.assertTrue(be.gun().heat() == 0, "shells do not heat it");
        Gunners.trigger(p, false);
        Gunners.letGo(p);
        h.getLevel().removeBlock(be.getBlockPos(), false);
        return second - first;
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void each_barrel_fires_a_shell_and_more_of_them_reload_slower(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            is(h, reload(h, p, 1, D, SHELLS), 80, 1, "one barrel, in ticks");
            is(h, reload(h, p, 2, D, SHELLS, SHELLS), 120, 1, "two");
            is(h, reload(h, p, 3, D, SHELLS, SHELLS, SHELLS), 160, 1, "three");
            is(h, reload(h, p, 1, A, SHELLS), 80 / 1.5, 1, "the Open Breech's one");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void short_of_a_shell_a_barrel_it_does_not_fire_nor_sooner_by_a_tapped_trigger(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS, SHELLS);
            for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, ItemStack.EMPTY);
            be.rounds().insertItem(0, new ItemStack(ModItems.SIEGE_SHELL.get()), false);
            click(h, p);
            look(p, new Vec3(1, 1, 0));
            Gunners.trigger(p, true);
            for (int i = 0; i < 20; i++) be.serverTick();
            h.assertTrue(be.roundsLeft() == 1 && shells(h).isEmpty(), "one shell is no salvo for two barrels");
            be.rounds().insertItem(0, new ItemStack(ModItems.SIEGE_SHELL.get(), 9), false);
            for (int i = 0; i < 100; i++) {
                Gunners.trigger(p, i % 2 == 0);
                be.serverTick();
            }
            h.assertTrue(be.roundsLeft() == 8, "a tapped trigger is no faster: " + be.roundsLeft());
            shells(h).forEach(Entity::discard);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void shells_leave_the_mouths_along_the_barrels_and_a_rangefinder_keeps_them_closer(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            double[] worst = new double[2];
            for (int kind = 0; kind < 2; kind++) {
                SiegeTurretBlockEntity be = kind == 0 ? stands(h, p, D, SHELLS, SHELLS, SHELLS) : stands(h, p, D, SHELLS, SHELLS, SHELLS, "rangefinder");
                is(h, be.sheet().get(Stat.SPREAD), kind == 0 ? 1.5 : 0.9, 0.001, "its spread in degrees");
                click(h, p);
                look(p, new Vec3(1, 1, 0));
                for (int i = 0; i < 100; i++) be.serverTick();
                Vec3 way = TurretAim.way(be.mount(), be.gun().pose());
                Gunners.trigger(p, true);
                for (int i = 0; i < 160 * 12; i++) {
                    be.serverTick();
                    for (SiegeShellEntity s : shells(h)) {
                        double off = Math.toDegrees(Math.acos(Math.min(1, s.course().add(0, ShellPath.GRAVITY / 2, 0).normalize().dot(way))));
                        worst[kind] = Math.max(worst[kind], off);
                        h.assertTrue(off < be.sheet().get(Stat.SPREAD) * 0.9, "along its barrel: " + off);
                        is(h, s.course().add(0, ShellPath.GRAVITY / 2, 0).length(), ShellPath.speed(96), 1e-6, "its speed");
                        double out = s.position().subtract(TurretAim.pivot(be.stand(), be.mount(), TurretItem.specOf(be.turret()))).dot(way);
                        is(h, out, 36 / 16.0, 0.35, "it leaves the mouth");
                        s.discard();
                    }
                    be.rounds().insertItem(0, new ItemStack(ModItems.SIEGE_SHELL.get(), 16), false);
                }
                Gunners.letGo(p);
                h.getLevel().removeBlock(be.getBlockPos(), false);
            }
            h.assertTrue(worst[1] < worst[0], "closer with a Rangefinder: " + worst[0] + ", " + worst[1]);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_barrel_in_a_wall_bursts_its_shell_at_the_wall(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            mortal(p);
            h.getLevel().addNewPlayer(p);
            fill(h, Blocks.OBSIDIAN, 6, 2, 3, 6, 6, 9);
            Pig pig = pig(h, 20.5, 3, 6.5);
            click(h, p);
            Gunners.trigger(p, true);
            be.serverTick();
            h.assertTrue(be.roundsLeft() % 16 == 15 && shells(h).stream().allMatch(Entity::isRemoved), "the shell is spent and gone");
            h.assertTrue(pig.getHealth() == 1000, "and nothing flew on");
            h.assertTrue(p.getHealth() < p.getMaxHealth(), "its gunner stood in the blast");
            p.discard();
            h.succeed();
        });
    }

    // ---- the blast

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void its_blast_hurts_as_a_rockets_and_asks_the_same_leave(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = TurretAiGameTests.raider(h, 2.5, 2, 2.5), raider = mortal(TurretAiGameTests.raider(h, 12.5, 2, 12.5));
            Pig near = pig(h, 12.5, 2, 14), far = pig(h, 12.5, 2, 20);
            burst(h, p, 12.5, 2.2, 13);
            h.assertTrue(near.getHealth() < 1000 && near.getHealth() >= 970, "no more than 30 at its middle: " + (1000 - near.getHealth()));
            h.assertTrue(far.getHealth() == 1000, "nothing past five blocks");
            h.assertTrue(raider.getHealth() < raider.getMaxHealth(), "a player where players fight");
            raider.setHealth(raider.getMaxHealth());
            raider.invulnerableTime = 0;
            h.getLevel().getServer().setPvpAllowed(false);
            try {
                burst(h, p, 12.5, 2.2, 13);
            } finally {
                h.getLevel().getServer().setPvpAllowed(true);
            }
            h.assertTrue(raider.getHealth() == raider.getMaxHealth(), "and not where they do not");
            p.discard();
            raider.discard();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_breaks_stone_and_spares_what_holds_things(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            fill(h, Blocks.STONE, 12, 2, 12, 14, 3, 14);
            h.setBlock(new BlockPos(13, 4, 13), Blocks.CHEST);
            for (int i = 0; i < 8; i++) burst(h, p, 12.5, 4.1, 12.5);
            h.assertBlockPresent(Blocks.AIR, new BlockPos(12, 3, 12));
            h.assertBlockPresent(Blocks.CHEST, new BlockPos(13, 4, 13));
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void six_shells_on_a_spot_break_obsidian_and_only_there(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            fill(h, Blocks.OBSIDIAN, 10, 1, 10, 16, 3, 16);
            h.setBlock(new BlockPos(13, 3, 14), Blocks.BEDROCK);
            BlockPos hit = new BlockPos(13, 3, 13);
            for (int i = 0; i < 5; i++) burst(h, p, 13.5, 4, 13.5);
            h.assertBlockPresent(Blocks.OBSIDIAN, hit);
            burst(h, p, 13.5, 4, 13.5);
            h.assertBlockPresent(Blocks.AIR, hit);
            h.assertBlockPresent(Blocks.OBSIDIAN, hit.below());
            h.assertBlockPresent(Blocks.OBSIDIAN, hit.east(2));
            h.assertBlockPresent(Blocks.BEDROCK, hit.south());
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void the_count_ends_with_its_minute_and_asks_every_mod_before_it_breaks(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(13, 2, 13), pos = h.absolutePos(at);
            h.assertTrue(WeaponsConfig.SIEGE_SHELLS.get() == 6 && WeaponsConfig.SIEGE_SHELL_SECONDS.get() == 60, "six within a minute");
            fill(h, Blocks.OBSIDIAN, 13, 2, 13, 13, 2, 13);
            h.startSequence().thenExecute(() -> {
                for (int i = 0; i < 5; i++) BlockDamage.shell(h.getLevel(), pos, p, 6, 3);
            }).thenIdle(6).thenExecute(() -> {
                BlockDamage.shell(h.getLevel(), pos, p, 6, 3);
                h.assertBlockPresent(Blocks.OBSIDIAN, at);
                for (int i = 0; i < 4; i++) BlockDamage.shell(h.getLevel(), pos, p, 6, 1200);
                Consumer<BlockEvent.BreakEvent> veto = e -> { if (e.getPos().equals(pos)) e.setCanceled(true); };
                MinecraftForge.EVENT_BUS.addListener(veto);
                try {
                    h.assertTrue(BlockDamage.shell(h.getLevel(), pos, p, 6, 1200) == BlockDamage.Outcome.NONE, "another mod keeps it");
                } finally {
                    MinecraftForge.EVENT_BUS.unregister(veto);
                }
                h.assertBlockPresent(Blocks.OBSIDIAN, at);
                BlockDamage.forget(h.getLevel(), pos);
                for (int i = 0; i < 6; i++) BlockDamage.shell(h.getLevel(), pos, p, 6, 1200);
                h.assertBlockPresent(Blocks.AIR, at);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void fired_from_the_controls_it_breaks_blocks_which_its_gunners_hands_do_not(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            fill(h, Blocks.STONE, 18, 2, 4, 18, 6, 9);
            h.setBlock(new BlockPos(2, 2, 14), Blocks.STONE);
            click(h, p);
            look(p, new Vec3(1, 0, 0));
            Gunners.trigger(p, true);
            h.startSequence().thenIdle(25).thenExecute(() -> {
                h.assertTrue(holds(be, p), "its gunner still holds it");
                int gone = 0;
                for (int y = 2; y <= 6; y++) for (int z = 4; z <= 9; z++) if (h.getBlockState(new BlockPos(18, y, z)).isAir()) gone++;
                h.assertTrue(gone > 10, "its shell opens the wall: " + gone);
                h.assertTrue(!p.gameMode.destroyBlock(h.absolutePos(new BlockPos(2, 2, 14))) && !h.getBlockState(new BlockPos(2, 2, 14)).isAir(), "their hands break nothing meanwhile");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void fortify_keeps_obsidian_from_six_shells(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos totemAt = new BlockPos(18, 2, 13), hit = new BlockPos(13, 2, 13);
            fill(h, Blocks.OBSIDIAN, 13, 2, 13, 13, 2, 13);
            h.setBlock(totemAt, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
            ShatterTotemBlockEntity totem = (ShatterTotemBlockEntity) h.getBlockEntity(totemAt);
            try {
                totem.setOwner(new TotemOwner(UUID.randomUUID(), "wp_owner"));
                totem.setTier(TotemUpgrades.MAX_TIER);
                totem.setUpgradeLevel(TotemUpgrades.Buff.FORTIFY, 10);
                for (int i = 0; i < 8; i++) burst(h, p, 13.5, 3, 13.5);
                h.assertBlockPresent(Blocks.OBSIDIAN, hit);
            } finally {
                totem.setOwner(null);
                h.setBlock(totemAt, Blocks.AIR);
            }
            for (int i = 0; i < 6; i++) burst(h, p, 13.5, 3, 13.5);
            h.assertBlockPresent(Blocks.AIR, hit);
            h.succeed();
        });
    }
}
