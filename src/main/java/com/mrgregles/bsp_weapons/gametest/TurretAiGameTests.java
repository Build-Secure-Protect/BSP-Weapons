package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_core.team.Alliances;
import com.mrgregles.bsp_core.team.Teams;
import com.mrgregles.bsp_core.totem.TotemOwner;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.compat.BspCore;
import com.mrgregles.bsp_weapons.compat.RegionGuard;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretAiActionPacket;
import com.mrgregles.bsp_weapons.network.TurretOrdersPacket;
import com.mrgregles.bsp_weapons.network.TurretPosePacket;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.Gunners;
import com.mrgregles.bsp_weapons.turret.TotemWatch;
import com.mrgregles.bsp_weapons.turret.TurretAiBlock;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAiMenu;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlock;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretCableBlock;
import com.mrgregles.bsp_weapons.turret.TurretMount;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.weapon.TurretShotEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * WP-18h, the turret that works by itself (D703 to D709, D762 to D773): how it is joined to its AI block, whom it shoots and whom it
 * spares, what its shots do and whose they are, and that turrets never make a totem impossible to steal. Each test stands in a
 * closed room of its own, so that no turret sees into the next.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretAiGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_ai", TOTEM = "turret_ai_totem", STEAL = "turret_ai_steal", GUARD = "region_guard_turret_ai";
    /** The base, its front along x, on its AI block in the floor. */
    private static final BlockPos AT = new BlockPos(4, 2, 5), UNDER = AT.below();
    private static final int WALL = 20;
    private static int teams;
    private static boolean pvp;

    @BeforeBatch(batch = BATCH)
    public static void a(ServerLevel level) {
        fight(level);
    }

    @BeforeBatch(batch = TOTEM)
    public static void b(ServerLevel level) {
        fight(level);
    }

    @BeforeBatch(batch = STEAL)
    public static void c(ServerLevel level) {
        fight(level);
    }

    @BeforeBatch(batch = GUARD)
    public static void d(ServerLevel level) {
        fight(level);
    }

    @AfterBatch(batch = BATCH)
    public static void e(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @AfterBatch(batch = TOTEM)
    public static void f(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @AfterBatch(batch = STEAL)
    public static void g(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    @AfterBatch(batch = GUARD)
    public static void i(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    private static void fight(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
    }

    // ---- what the tests are made of

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    static ItemStack turret(String... parts) {
        List<PartSpec> specs = new ArrayList<>();
        for (String p : parts) specs.add(new PartSpec(WeaponData.partType(id(p)).kind(), id(p), id("iron"), Rarity.NORMAL));
        return ((TurretItem) ModItems.ANTI_PERSONNEL_TURRET.get()).of(new TurretSpec(id("anti_personnel_turret"), 1, specs));
    }

    static ItemStack mantis() {
        return turret("light_turret_chassis", "turret_laser_barrel");
    }

    static ItemStack yoke() {
        return turret("heavy_turret_chassis", "turret_autocannon_barrel");
    }

    private static int turn(Direction facing, Direction front) {
        for (int i = 0; i < 4; i++) if (TurretMount.of(facing, i).front() == front) return i;
        throw new IllegalArgumentException(front + " is no front of a base facing " + facing);
    }

    private static void room(GameTestHelper h) {
        for (int x = 0; x <= WALL; x++) for (int y = 1; y <= 9; y++) for (int z = 0; z <= 13; z++) {
            boolean shell = x == 0 || x == WALL || y == 1 || y == 9 || z == 0 || z == 13;
            h.setBlock(new BlockPos(x, y, z), shell ? Blocks.STONE : Blocks.AIR);
        }
    }

    static TurretBaseBlockEntity base(GameTestHelper h, BlockPos at, TurretMount mount, ItemStack turret, ServerPlayer owner) {
        h.setBlock(at, TurretBaseBlock.standing(mount));
        TurretBaseBlockEntity be = (TurretBaseBlockEntity) h.getBlockEntity(at);
        be.own(owner);
        be.energy().set(100000);
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
        if (turret.isEmpty()) return be;
        var no = be.set(turret, owner);
        h.assertTrue(no == null, "the turret is set: " + (no == null ? "" : no.getString()));
        return be;
    }

    static TurretBaseBlockEntity base(GameTestHelper h, BlockPos at, ItemStack turret, ServerPlayer owner) {
        return base(h, at, TurretMount.of(Direction.UP, turn(Direction.UP, Direction.EAST)), turret, owner);
    }

    static TurretAiBlockEntity ai(GameTestHelper h, BlockPos at, ServerPlayer owner) {
        h.setBlock(at, ModBlocks.TURRET_AI.get());
        TurretAiBlockEntity be = (TurretAiBlockEntity) h.getBlockEntity(at);
        be.own(owner);
        return be;
    }

    static void cable(GameTestHelper h, BlockPos... at) {
        for (BlockPos p : at) h.setBlock(p, ((TurretCableBlock) ModBlocks.TURRET_CABLE.get()).lying(h.getLevel(), h.absolutePos(p)));
    }

    static ServerPlayer player(GameTestHelper h, double x, double y, double z) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(x, y, z)));
        return p;
    }

    /** A player who is in the world, as one a turret can see must be. */
    static ServerPlayer raider(GameTestHelper h, double x, double y, double z) {
        ServerPlayer p = player(h, x, y, z);
        h.getLevel().addNewPlayer(p);
        p.setPos(h.absoluteVec(new Vec3(x, y, z)));
        return p;
    }

    /** Whether the server counts a test's player among those online: BSP-Core ends a steal whose thief is not, and a name is looked up among them. */
    @SuppressWarnings("unchecked")
    static void online(ServerPlayer p, boolean on) {
        try {
            var list = p.server.getPlayerList();
            var all = net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
            var byId = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
            all.setAccessible(true);
            byId.setAccessible(true);
            ((List<ServerPlayer>) all.get(list)).remove(p);
            ((java.util.Map<UUID, ServerPlayer>) byId.get(list)).remove(p.getUUID());
            if (!on) return;
            ((List<ServerPlayer>) all.get(list)).add(p);
            ((java.util.Map<UUID, ServerPlayer>) byId.get(list)).put(p.getUUID(), p);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void gone(ServerPlayer... players) {
        for (ServerPlayer p : players) online(p, false);
        for (ServerPlayer p : players) p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }

    static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z, double health) {
        T m = type.create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        m.moveTo(at.x, at.y, at.z, 0, 0);
        m.setNoAi(true);
        m.setNoGravity(true);
        m.setPersistenceRequired();
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        m.setHealth((float) health);
        if (m.getAttribute(Attributes.ARMOR) != null) m.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /** Runs the test in an empty room, on ground that is running. */
    static void run(GameTestHelper h, Runnable test) {
        TestPlayers.removeMobs(h);
        TestGround.whenRunning(h, () -> {
            room(h);
            test.run();
        });
    }

    /** Puts two players in one team of BSP-Core's. */
    static void team(GameTestHelper h, ServerPlayer leader, ServerPlayer... mates) {
        h.assertTrue(Teams.create(leader, "Ai " + Long.toString(System.nanoTime() % 100_000_000L, 36) + ++teams, net.minecraft.ChatFormatting.AQUA).ok(), "a team");
        for (ServerPlayer m : mates) h.assertTrue(Teams.invite(leader, m).ok() && Teams.accept(m).ok(), "a mate joins it");
    }

    static void ally(GameTestHelper h, ServerPlayer a, ServerPlayer b) {
        h.assertTrue(Alliances.create(a, "Pact " + Long.toString(System.nanoTime() % 100_000_000L, 36)).ok(), "an alliance");
        h.assertTrue(Alliances.invite(a, Teams.teamOf(a.server, b.getUUID()).id, b).ok() && Alliances.accept(b).ok(), "the other team joins it");
    }

    private static boolean linked(TurretBaseBlockEntity be, TurretAiBlockEntity ai) {
        return be.mind().ai() == ai && ai.base() == be;
    }

    static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    static List<TurretShotEntity> shots(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(TurretShotEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(24, 10, 24))).inflate(1));
    }

    // ---- the link

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_base_on_it_is_joined_and_one_beside_it_is_not(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            BlockPos beside = new BlockPos(10, 2, 5), wall = new BlockPos(1, 5, 9), ceiling = new BlockPos(15, 8, 5);
            TurretBaseBlockEntity on = base(h, AT, mantis(), p), next = base(h, beside, mantis(), p),
                    side = base(h, wall, TurretMount.of(Direction.EAST, 0), mantis(), p), under = base(h, ceiling, TurretMount.of(Direction.DOWN, 0), mantis(), p);
            TurretAiBlockEntity a = ai(h, UNDER, p), b = ai(h, beside.east(), p), c = ai(h, wall.west(), p), d = ai(h, ceiling.above(), p);
            h.startSequence().thenIdle(3).thenExecute(() -> {
                h.assertTrue(linked(on, a), "a base on its AI block is joined to it");
                h.assertTrue(next.mind().ai() == null && b.base() == null, "one beside it is not");
                h.assertTrue(linked(side, c) && linked(under, d), "behind a base on a wall, and above one on a ceiling, as well");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void cable_joins_it_within_five_blocks_of_the_base_and_no_further(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            for (int x = 5; x <= 8; x++) cable(h, new BlockPos(x, 2, 5));
            TurretAiBlockEntity near = ai(h, new BlockPos(9, 2, 5), p);
            h.startSequence().thenIdle(2).thenExecute(() -> {
                h.assertTrue(linked(be, near) && be.mind().cables().size() == 4, "five blocks off, along four cables");
                h.setBlock(new BlockPos(9, 2, 5), Blocks.AIR);
                cable(h, new BlockPos(9, 2, 5));
            }).thenExecute(() -> ai(h, new BlockPos(10, 2, 5), p)).thenIdle(2).thenExecute(() -> {
                h.assertTrue(be.mind().ai() == null, "six blocks off is too far, however good the cable");
                h.setBlock(new BlockPos(10, 2, 5), Blocks.AIR);
                // back to a block near the base, but by a way that leaves its five blocks
                for (int x = 5; x <= 9; x++) h.setBlock(new BlockPos(x, 2, 5), Blocks.AIR);
                for (BlockPos c : new BlockPos[]{new BlockPos(5, 2, 5), new BlockPos(5, 2, 6), new BlockPos(5, 2, 7), new BlockPos(5, 2, 8), new BlockPos(5, 2, 9), new BlockPos(5, 2, 10), new BlockPos(5, 2, 11),
                        new BlockPos(6, 2, 11), new BlockPos(7, 2, 11), new BlockPos(7, 2, 10), new BlockPos(7, 2, 9)}) cable(h, c);
                ai(h, new BlockPos(7, 2, 8), p);
            }).thenIdle(2).thenExecute(() -> h.assertTrue(be.mind().ai() == null, "nor does a cable that runs further off than that on its way")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void cutting_the_cable_stops_it_and_mending_it_starts_it_again(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2), raider = player(h, 5, 2, 7);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            BlockPos[] way = {new BlockPos(4, 2, 6), new BlockPos(4, 2, 7), new BlockPos(5, 2, 7)};
            cable(h, way);
            TurretAiBlockEntity ai = ai(h, new BlockPos(6, 2, 7), p);
            var pig = mob(h, EntityType.ZOMBIE, 14, 5, 1000);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.mind().target() == pig, "it shoots")).thenExecute(() -> {
                BlockPos cut = h.absolutePos(way[1]);
                BlockState cable = h.getLevel().getBlockState(cut);
                h.assertTrue(cable.getDestroyProgress(raider, h.getLevel(), cut) > 0 && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), cut, cable, raider)), "a raider may cut the cable");
                h.destroyBlock(way[1]);
            }).thenIdle(2).thenExecute(() -> h.assertTrue(be.mind().ai() == null && be.mind().target() == null, "cut, it stops at once")).thenIdle(8).thenExecute(() -> {
                h.assertTrue(shots(h).isEmpty(), "and fires no more");
                cable(h, way[1]);
            }).thenIdle(2).thenExecute(() -> h.assertTrue(linked(be, ai), "mended, it is joined again")).thenWaitUntil(() -> h.assertTrue(be.mind().target() == pig, "and shoots")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void an_ai_block_runs_one_turret_and_only_its_own_sides(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2), mate = player(h, 2, 2, 2), stranger = player(h, 2, 2, 2);
            team(h, p, mate);
            BlockPos second = new BlockPos(8, 2, 5);
            TurretBaseBlockEntity one = base(h, AT, mantis(), p);
            TurretBaseBlockEntity[] two = {null};
            cable(h, new BlockPos(5, 2, 5), new BlockPos(6, 2, 5), new BlockPos(7, 2, 5));
            TurretAiBlockEntity[] ai = {ai(h, new BlockPos(6, 2, 6), p)};
            h.startSequence().thenIdle(3).thenExecute(() -> {
                h.assertTrue(linked(one, ai[0]), "it runs the base on its cable");
                two[0] = base(h, second, mantis(), p);
            }).thenIdle(3).thenExecute(() -> h.assertTrue(linked(one, ai[0]) && two[0].mind().ai() == null, "a second base on the same cable does not take it over")).thenIdle(130).thenExecute(() -> {
                h.assertTrue(linked(one, ai[0]) && two[0].mind().ai() == null, "nor when it asks again");
                h.setBlock(AT, Blocks.AIR);
            }).thenIdle(2).thenExecute(() -> {
                h.assertTrue(linked(two[0], ai[0]), "until the first is gone: then the other");
                h.setBlock(new BlockPos(6, 2, 6), Blocks.AIR);
                ai[0] = ai(h, new BlockPos(6, 2, 6), stranger);
            }).thenIdle(2).thenExecute(() -> {
                h.assertTrue(ai[0].base() == null, "a stranger's AI block never runs a turret of yours");
                ai[0].own(mate);
            }).thenIdle(2).thenExecute(() -> h.assertTrue(ai[0].base() != null, "a team mate's does")).thenSucceed();
        });
    }

    // ---- the orders

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_new_ai_block_shoots_strangers_and_hostile_mobs_and_spares_the_rest(GameTestHelper h) {
        ServerPlayer owner = player(h, 2, 2, 2), placer = player(h, 2, 2, 2), mate = player(h, 2, 2, 2), ally = player(h, 2, 2, 2), other = player(h, 2, 2, 2), admin = player(h, 2, 2, 2), ghost = player(h, 2, 2, 2);
        team(h, owner, placer, mate);
        team(h, ally);
        ally(h, owner, ally);
        TestPlayers.setMode(admin, GameType.CREATIVE);
        TestPlayers.setMode(ghost, GameType.SPECTATOR);
        TurretOrders o = new TurretOrders();
        UUID a = owner.getUUID(), b = placer.getUUID();
        var server = h.getLevel().getServer();
        h.assertTrue(o.shoots(server, other, a, b), "a stranger");
        h.assertTrue(!o.shoots(server, mate, a, b) && !o.shoots(server, ally, a, b), "not the team, nor allies");
        o.team(true);
        o.allies(true);
        h.assertTrue(o.shoots(server, mate, a, b) && o.shoots(server, ally, a, b), "either can be shot when told so");
        h.assertTrue(!o.shoots(server, owner, a, b) && !o.shoots(server, placer, a, b), "but never whoever owns the base or the AI block");
        h.assertTrue(!o.shoots(server, admin, a, b) && !o.shoots(server, ghost, a, b), "nor an admin in creative or a spectator");
        o.name(other.getUUID(), "other");
        o.name(mate.getUUID(), "mate");
        h.assertTrue(!o.shoots(server, other, a, b) && !o.shoots(server, mate, a, b), "nor anyone named");
        o.drop(other.getUUID());
        h.assertTrue(o.shoots(server, other, a, b), "until the name is taken off");
        o.others(false);
        h.assertTrue(!o.shoots(server, other, a, b), "strangers can be spared too");
        o.others(true);

        LivingEntity zombie = EntityType.ZOMBIE.create(h.getLevel()), cow = EntityType.COW.create(h.getLevel()), villager = EntityType.VILLAGER.create(h.getLevel()), stand = EntityType.ARMOR_STAND.create(h.getLevel());
        Wolf wolf = EntityType.WOLF.create(h.getLevel());
        h.assertTrue(o.shoots(server, zombie, a, b) && !o.shoots(server, cow, a, b) && !o.shoots(server, villager, a, b) && !o.shoots(server, wolf, a, b), "hostile mobs, and no others");
        ResourceLocation stands = new ResourceLocation("armor_stand"), wolves = new ResourceLocation("wolf");
        o.kind(stands, true);
        h.assertTrue(!o.shoots(server, stand, a, b), "an armour stand is no creature");
        o.kind(wolves, true);
        h.assertTrue(o.shoots(server, wolf, a, b), "a peaceful kind that was picked is");
        wolf.setOwnerUUID(a);
        h.assertTrue(!o.shoots(server, wolf, a, b), "but not the owner's own");
        wolf.setOwnerUUID(other.getUUID());
        h.assertTrue(o.shoots(server, wolf, a, b), "a stranger's is");
        o.mode(TurretOrders.PLAYERS);
        h.assertTrue(o.shoots(server, other, a, b) && !o.shoots(server, zombie, a, b) && !o.shoots(server, wolf, a, b), "PLAYERS: players alone");
        o.mode(TurretOrders.MOBS);
        h.assertTrue(!o.shoots(server, other, a, b) && o.shoots(server, zombie, a, b), "MOBS: mobs alone");
        o.mode(7);
        h.assertTrue(o.mode() == TurretOrders.MOBS, "no other mode");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void only_creepers_is_three_clicks_and_a_save_keeps_the_orders(GameTestHelper h) {
        TurretOrders o = new TurretOrders();
        o.mode(TurretOrders.MOBS);
        o.spareAllMobs();
        o.kind(new ResourceLocation("creeper"), true);
        o.kind(new ResourceLocation("nobody", "knows"), true);
        o.allies(true);
        UUID friend = UUID.randomUUID();
        o.name(friend, "Robin");
        TurretOrders again = TurretOrders.load(o.save());
        for (TurretOrders t : new TurretOrders[]{o, again}) {
            h.assertTrue(t.shootsKind(EntityType.CREEPER) && !t.shootsKind(EntityType.ZOMBIE) && !t.shootsKind(EntityType.COW), "creepers alone");
            h.assertTrue(t.mode() == TurretOrders.MOBS && t.sparesTeam() && !t.sparesAllies() && "Robin".equals(t.names().get(friend)), "the mode, the groups and the names");
        }
        again.kind(new ResourceLocation("cow"), true);
        again.shootAllHostile();
        h.assertTrue(again.shootsKind(EntityType.ZOMBIE) && again.shootsKind(EntityType.CREEPER) && again.shootsKind(EntityType.COW), "every hostile kind, and the peaceful ones as they were");
        TurretOrders many = new TurretOrders();
        for (int i = 0; i < TurretOrders.MOST_NAMES; i++) h.assertTrue(many.name(UUID.randomUUID(), "n" + i), "a name");
        h.assertTrue(!many.name(friend, "Robin"), "and no more than it holds");
        TurretOrders fresh = TurretOrders.load(new CompoundTag());
        h.assertTrue(fresh.shootsKind(EntityType.ZOMBIE) && fresh.sparesTeam() && fresh.shootsOthers() && fresh.mode() == TurretOrders.BOTH, "none saved: a fresh set");
        h.succeed();
    }

    // ---- whom it takes

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void the_weakest_in_sight_comes_first(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            var strong = mob(h, EntityType.ZOMBIE, 9, 5, 900);
            var weak = mob(h, EntityType.ZOMBIE, 15, 8, 500);
            var hidden = mob(h, EntityType.ZOMBIE, 17, 2, 20);
            for (int x = 12; x <= 14; x++) for (int y = 2; y < 9; y++) for (int z = 1; z < 4; z++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            ai(h, UNDER, p);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.mind().target() != null, "it finds someone")).thenExecute(() -> h.assertTrue(be.mind().target() == weak, "the one with the least health it can see"))
                    .thenWaitUntil(() -> h.assertTrue(lost(weak) > 0, "it is hit")).thenExecute(() -> {
                        h.assertTrue(lost(strong) == 0 && lost(hidden) == 0, "and nobody else is");
                        strong.setHealth(100);
                    }).thenIdle(25).thenExecute(() -> {
                        h.assertTrue(be.mind().target() == strong, "a look a second later it goes over to one who has become weaker");
                        for (int y = 2; y < 9; y++) for (int z = 1; z < 13; z++) h.setBlock(new BlockPos(7, y, z), Blocks.STONE);
                    }).thenIdle(12).thenExecute(() -> h.assertTrue(be.mind().target() == null, "behind a wall there is nobody")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void sixteen_hidden_mobs_do_not_hide_the_seventeenth(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            for (int x = 14; x <= 14; x++) for (int y = 2; y < 9; y++) for (int z = 1; z < 7; z++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            for (int i = 0; i < 20; i++) mob(h, EntityType.ZOMBIE, 16 + i % 4 * 0.8, 1.5 + i / 4 * 0.7, 20);
            var seen = mob(h, EntityType.ZOMBIE, 12, 10, 900);
            ai(h, UNDER, p);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.mind().target() == seen, "twenty weaker ones behind a wall are passed over")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void it_stays_in_its_reach_and_its_half_circle(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            BlockPos middle = new BlockPos(10, 2, 6);
            TurretBaseBlockEntity be = base(h, middle, mantis(), p);
            var behind = mob(h, EntityType.ZOMBIE, 4, 6.5, 900);
            ai(h, middle.below(), p);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                h.assertTrue(be.mind().target() == null, "without a Drive it does not look behind itself");
                be.run(TurretBaseBlockEntity.OP_TURN, p);
                be.run(TurretBaseBlockEntity.OP_TURN, p);
            }).thenWaitUntil(() -> h.assertTrue(be.mind().target() == behind, "turned round it does")).thenExecute(() -> {
                double range = be.sheet().get(Stat.RANGE);
                Vec3 far = h.absoluteVec(new Vec3(10.5 - range - 1, 3, 6.5));
                behind.setPos(far.x, far.y, far.z);
            }).thenIdle(2).thenExecute(() -> {
                boolean lets = be.mind().target() == null;
                behind.discard(); // it stands in the next test's room
                h.assertTrue(lets, "beyond its reach it is let go");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void an_invisible_player_is_unseen_until_they_come_close_or_strike(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            ServerPlayer raider = raider(h, 14.5, 2, 5.5);
            raider.setInvisible(true);
            raider.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            raider.setHealth(1000);
            ai(h, UNDER, p);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                h.assertTrue(be.mind().target() == null, "ten blocks off nobody sees them");
                raider.setPos(h.absoluteVec(new Vec3(8.5, 2, 5.5)));
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(be.mind().target() == raider, "four blocks off the turret does");
                raider.setPos(h.absoluteVec(new Vec3(14.5, 2, 5.5)));
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(be.mind().target() == null, "gone again, further off");
                MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(raider, raider));
            }).thenIdle(25).thenExecute(() -> h.assertTrue(be.mind().target() == raider, "a blow gives them away")).thenIdle(65).thenExecute(() -> {
                h.assertTrue(be.mind().target() == null, "for three seconds");
                var arrow = new net.minecraft.world.entity.projectile.Arrow(h.getLevel(), raider);
                h.getLevel().addFreshEntity(arrow);
                arrow.discard();
            }).thenIdle(25).thenExecute(() -> {
                boolean seen = be.mind().target() == raider;
                gone(raider);
                h.assertTrue(seen, "and so does a shot");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void it_leads_a_target_that_runs(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            var runner = mob(h, EntityType.ZOMBIE, 16, 1.5, 1000);
            ai(h, UNDER, p);
            java.util.Set<UUID> flown = new java.util.HashSet<>();
            float[] before = {0};
            h.onEachTick(() -> { // as fast as a player who sprints and jumps, there and back
                double t = h.getTick() * 0.36 % 20, z = 1.5 + (t < 10 ? t : 20 - t);
                Vec3 at = h.absoluteVec(new Vec3(16, 2, z));
                runner.setPos(at.x, at.y, at.z);
                shots(h).forEach(s -> flown.add(s.getUUID()));
            });
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.mind().target() == runner, "it sees them")).thenIdle(40).thenExecute(() -> {
                flown.clear();
                before[0] = lost(runner);
            }).thenIdle(200).thenExecute(() -> {
                double hits = (lost(runner) - before[0]) / be.sheet().get(Stat.DAMAGE), fired = flown.size();
                h.assertTrue(fired >= 5 && hits >= fired * 0.5, "at least half of its shots hit a player who sprints across: " + hits + " of " + fired);
            }).thenSucceed();
        });
    }

    // ---- its shots

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public void it_fires_at_its_sheets_rate_never_heats_and_draws_on_its_base(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, yoke(), p);
            var zombie = mob(h, EntityType.ZOMBIE, 12, 5.5, 100000);
            ai(h, UNDER, p);
            int[] rounds = {0};
            float[] before = {0};
            h.startSequence().thenWaitUntil(() -> h.assertTrue(lost(zombie) > 0, "it hits")).thenExecute(() -> {
                rounds[0] = be.roundsLeft();
                before[0] = lost(zombie);
            }).thenIdle(200).thenExecute(() -> {
                double rate = be.sheet().get(Stat.FIRE_RATE);
                int spent = rounds[0] - be.roundsLeft();
                h.assertTrue(Math.abs(spent - rate * 10) <= 1.01, "in ten seconds its sheet's shots, no quarter more: " + spent + " at " + rate);
                h.assertTrue(be.gun().heat() == 0, "and no heat");
                double hits = (lost(zombie) - before[0]) / be.sheet().get(Stat.DAMAGE);
                h.assertTrue(Math.abs(hits - spent) <= 1.01, "each its sheet's damage: " + hits + " of " + spent);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_shot_passes_those_it_spares(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            ServerPlayer owner = raider(h, 9.5, 2, 5.5), friend = raider(h, 7.5, 2, 5.5);
            be.own(owner);
            var cow = mob(h, EntityType.COW, 11.5, 5.5, 100);
            var zombie = mob(h, EntityType.ZOMBIE, 14.5, 5.5, 1000);
            TurretAiBlockEntity ai = ai(h, UNDER, owner);
            ai.orders().name(friend.getUUID(), "friend");
            h.startSequence().thenIdle(70).thenWaitUntil(() -> h.assertTrue(lost(zombie) > 0, "the zombie behind them is hit")).thenIdle(40).thenExecute(() -> {
                boolean whole = lost(cow) == 0 && lost(owner) == 0 && lost(friend) == 0;
                gone(owner, friend);
                h.assertTrue(whole && be.mind().target() == zombie, "the cow, the owner and a friend in the line of fire are not");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public void its_kill_is_nobodys_and_names_its_owner(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            ServerPlayer raider = raider(h, 10.5, 2, 5.5);
            ai(h, UNDER, p);
            DamageSource[] died = {null}, hurt = {null};
            Consumer<LivingDeathEvent> death = e -> {
                if (e.getEntity() == raider) died[0] = e.getSource();
            };
            Consumer<LivingHurtEvent> hit = e -> {
                if (e.getEntity() == raider) hurt[0] = e.getSource();
            };
            MinecraftForge.EVENT_BUS.addListener(death);
            MinecraftForge.EVENT_BUS.addListener(hit);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(died[0] != null, "a raider dies of it")).thenExecute(() -> {
                MinecraftForge.EVENT_BUS.unregister(death);
                MinecraftForge.EVENT_BUS.unregister(hit);
                String line = died[0].getLocalizedDeathMessage(raider).getString();
                gone(raider);
                h.assertTrue(died[0].getEntity() == null && hurt[0].getEntity() == null, "the kill is no player's: nobody's rank, powers or bounty hear of it");
                h.assertTrue(line.contains(p.getGameProfile().getName()) || line.contains("death.attack.bsp_weapons.turret"), "but its line names the turret's owner: " + line);
                h.assertTrue(died[0].getDirectEntity() != null && died[0].getDirectEntity().getDisplayName().getString().equals(p.getGameProfile().getName()), "as the shot is called by their name");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void where_the_server_allows_no_pvp_it_shoots_no_player(GameTestHelper h) {
        ServerPlayer p = player(h, 2, 2, 2), victim = player(h, 4, 2, 2);
        ServerLevel level = h.getLevel();
        boolean was = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(false);
        boolean denied = !com.mrgregles.bsp_weapons.turret.TurretMind.mayFight(level, h.absolutePos(AT), victim, p.getUUID());
        level.getServer().setPvpAllowed(true);
        boolean allowed = com.mrgregles.bsp_weapons.turret.TurretMind.mayFight(level, h.absolutePos(AT), victim, p.getUUID());
        level.getServer().setPvpAllowed(was);
        h.assertTrue(denied && allowed, "the server's own switch counts");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = GUARD, timeoutTicks = 900)
    public void a_region_that_denies_pvp_spares_the_player_in_it(GameTestHelper h) {
        run(h, () -> {
            boolean guard = RegionGuard.installed();
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            ServerPlayer raider = raider(h, 14.5, 2, 5.5);
            String region = "bsp_weapons_turret_ai_test";
            if (guard) {
                RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                String made = RegionGuardGameTests.Rg.protect(h.getLevel(), region, h.absolutePos(new BlockPos(12, 1, 3)), h.absolutePos(new BlockPos(17, 6, 8)));
                String flagged = made == null ? RegionGuardGameTests.Rg.flag(h.getLevel(), region, "pvp", "deny") : made;
                h.assertTrue(flagged == null, "the region is drawn: " + flagged);
            }
            ai(h, UNDER, p);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                boolean aims = be.mind().target() == raider;
                if (guard) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
                h.assertTrue(aims != guard, "no turret aims at a player where PvP is denied; without a region it does");
            }).thenWaitUntil(() -> h.assertTrue(be.mind().target() == raider, "nor spares them once it is not")).thenExecute(() -> gone(raider)).thenSucceed();
        });
    }

    // ---- what stops it

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public void it_waits_while_someone_fires_it(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 3.5, 2, 7.5);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            var zombie = mob(h, EntityType.ZOMBIE, 12, 5.5, 1000);
            TurretAiBlockEntity ai = ai(h, UNDER, p);
            float[] was = {0};
            h.startSequence().thenWaitUntil(() -> h.assertTrue(lost(zombie) > 0, "it shoots")).thenExecute(() -> {
                BlockPos body = h.absolutePos(AT.above());
                h.getLevel().getBlockState(body).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(body), Direction.UP, body, false));
                h.assertTrue(p.getUUID().equals(be.gun().gunner()), "its owner takes the controls");
            }).thenIdle(12).thenExecute(() -> was[0] = lost(zombie)).thenIdle(40).thenExecute(() -> {
                h.assertTrue(lost(zombie) == was[0] && be.mind().target() == null && ai.doing() == TurretAiBlockEntity.MANNED, "and while they hold them it does nothing itself");
                Gunners.letGo(p);
            }).thenWaitUntil(() -> h.assertTrue(lost(zombie) > was[0], "let go, it goes on")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void without_power_rounds_or_under_an_emp_it_does_nothing(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, yoke(), p);
            var zombie = mob(h, EntityType.ZOMBIE, 12, 5.5, 5000);
            TurretAiBlockEntity ai = ai(h, UNDER, p);
            Runnable still = () -> h.assertTrue(be.mind().target() == null, "it has no target");
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.mind().target() == zombie, "it shoots")).thenExecute(() -> {
                h.assertTrue(ai.doing() == TurretAiBlockEntity.SHOOTING && ai.target() == zombie, "and says so");
                be.energy().set(0);
            }).thenIdle(3).thenExecute(() -> {
                still.run();
                h.assertTrue(ai.doing() == TurretAiBlockEntity.NO_POWER, "no power, says its screen");
                be.energy().set(100000);
            }).thenWaitUntil(() -> h.assertTrue(be.mind().target() == zombie, "powered, it goes on")).thenExecute(() -> {
                for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, ItemStack.EMPTY);
            }).thenIdle(3).thenExecute(() -> {
                still.run();
                h.assertTrue(ai.doing() == TurretAiBlockEntity.NO_ROUNDS, "no rounds, says its screen");
                be.rounds().setStackInSlot(0, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
            }).thenWaitUntil(() -> h.assertTrue(be.mind().target() == zombie, "loaded, it goes on")).thenExecute(() -> EmpStops.stop(h.getLevel(), h.absolutePos(UNDER), 60)).thenIdle(3).thenExecute(() -> {
                still.run();
                h.assertTrue(ai.doing() == TurretAiBlockEntity.STOPPED && ai.getBlockState().getValue(TurretAiBlock.LIGHT) == TurretAiBlock.Light.OFF, "an EMP on the AI block alone holds it, and it goes dark at once");
            }).thenWaitUntil(() -> h.assertTrue(be.mind().target() == zombie, "it passes")).thenExecute(() -> {
                h.assertTrue(EmpMachines.isMachine(ai), "a burst counts the AI block among its machines");
                float[] was = {lost(zombie)};
                EmpStops.stop(h.getLevel(), h.absolutePos(AT), 60);
                h.runAfterDelay(8, () -> was[0] = lost(zombie));
                h.runAfterDelay(50, () -> h.assertTrue(lost(zombie) == was[0], "an EMP on the base holds its fire"));
            }).thenIdle(58).thenSucceed();
        });
    }

    // ---- the block

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void nobody_mines_or_blasts_it_under_a_turret_but_its_owners_side(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 3.5, 2, 7.5), raider = player(h, 3.5, 2, 7.5);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            TurretAiBlockEntity ai = ai(h, UNDER, p);
            BlockPos at = h.absolutePos(UNDER);
            for (ServerPlayer s : new ServerPlayer[]{p, raider}) s.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            h.startSequence().thenIdle(3).thenExecute(() -> {
                BlockState state = h.getLevel().getBlockState(at);
                h.assertTrue(state.getDestroyProgress(raider, h.getLevel(), at) == 0 && state.getDestroyProgress(p, h.getLevel(), at) > 0, "a raider gets nowhere with a pickaxe, its owner does");
                h.assertTrue(MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), at, state, raider)) && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), at, state, p)),
                        "nor by any other break of theirs");
                h.assertTrue(TurretBaseBlockEntity.stands(h.getLevel(), at, state), "nor with a weapon");
                Vec3 by = Vec3.atCenterOf(at);
                h.getLevel().explode(null, by.x + 1, by.y + 1, by.z, 6, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
                h.assertTrue(h.getLevel().getBlockState(at).is(ModBlocks.TURRET_AI.get()), "nor with a blast");
            }).thenIdle(210).thenExecute(() -> { // no turret is lifted off within ten seconds of a blast
                be.run(TurretBaseBlockEntity.OP_LIFT, p);
                BlockState state = h.getLevel().getBlockState(at);
                h.assertTrue(state.getDestroyProgress(raider, h.getLevel(), at) > 0 && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), at, state, raider)), "with no turret on its base it is a block like any other");
                h.assertTrue(!ai.guarded(), "and guarded no more");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void its_lights_and_the_cables_say_what_it_does(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            BlockPos a = new BlockPos(5, 2, 5), b = new BlockPos(6, 2, 5), stub = new BlockPos(5, 2, 6), at = new BlockPos(7, 2, 5);
            cable(h, a, b, stub);
            ai(h, at, p);
            java.util.function.Function<BlockPos, Object> cable = c -> h.getBlockState(c).getValue(TurretCableBlock.LIGHT);
            java.util.function.Supplier<Object> light = () -> h.getBlockState(at).getValue(TurretAiBlock.LIGHT);
            h.assertTrue(light.get() == TurretAiBlock.Light.UNLINKED, "one just placed is joined to nothing");
            h.assertTrue(h.getBlockState(a).getValue(TurretCableBlock.JOINT) && !h.getBlockState(b).getValue(TurretCableBlock.JOINT) && h.getBlockState(at).getValue(TurretCableBlock.side(Direction.WEST)),
                    "a crossing has a joint, a straight run none, and the AI block a socket where a cable meets it");
            var zombie = new Entity[1];
            h.startSequence().thenWaitUntil(() -> h.assertTrue(light.get() == TurretAiBlock.Light.WATCH, "watching")).thenExecute(() -> {
                h.assertTrue(cable.apply(a) == TurretCableBlock.Light.WATCH && cable.apply(b) == TurretCableBlock.Light.WATCH && cable.apply(stub) == TurretCableBlock.Light.OFF, "its cable is lit, and a loose end is not");
                zombie[0] = mob(h, EntityType.ZOMBIE, 14, 5.5, 5000);
            }).thenWaitUntil(() -> h.assertTrue(light.get() == TurretAiBlock.Light.SHOOT && cable.apply(a) == TurretCableBlock.Light.SHOOT, "shooting")).thenExecute(() -> h.setBlock(a, Blocks.AIR))
                    .thenWaitUntil(() -> h.assertTrue(light.get() == TurretAiBlock.Light.UNLINKED && cable.apply(b) == TurretCableBlock.Light.OFF, "cut, it says so, and what is left of the cable goes dark"))
                    .thenExecute(() -> cable(h, a)).thenWaitUntil(() -> h.assertTrue(cable.apply(b) == TurretCableBlock.Light.SHOOT, "mended")).thenExecute(() -> {
                        h.setBlock(at, Blocks.AIR);
                        h.assertTrue(cable.apply(b) == TurretCableBlock.Light.OFF, "its cable goes dark with it");
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void only_its_owners_side_opens_it_and_every_click_is_the_servers(GameTestHelper h) {
        ServerPlayer p = player(h, 3.5, 2, 7.5), mate = player(h, 3.5, 2, 7.5), stranger = player(h, 3.5, 2, 7.5);
        team(h, p, mate);
        h.setBlock(UNDER, Blocks.AIR);
        TurretAiBlockEntity ai = ai(h, UNDER, p);
        BlockPos at = h.absolutePos(UNDER);
        h.assertTrue(ai.mayUse(p) && ai.mayUse(mate) && !ai.mayUse(stranger), "the owner and their team");
        for (ServerPlayer s : new ServerPlayer[]{p, mate, stranger})
            h.getLevel().getBlockState(at).use(h.getLevel(), s, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        h.assertTrue(p.containerMenu instanceof TurretAiMenu && mate.containerMenu instanceof TurretAiMenu && !(stranger.containerMenu instanceof TurretAiMenu), "open for them alone");
        List<ServerPlayer> told = new ArrayList<>();
        var was = TurretOrdersPacket.SENT;
        TurretOrdersPacket.SENT = (to, packet) -> told.add(to);
        try {
            h.getLevel().addNewPlayer(p);
            stranger.containerMenu = new TurretAiMenu(9, stranger.getInventory(), ai);
            new TurretAiActionPacket(at, TurretAiActionPacket.TEAM, "", true).apply(stranger);
            h.assertTrue(ai.orders().sparesTeam() && told.isEmpty(), "a stranger with its screen open somehow changes nothing");
            stranger.containerMenu = stranger.inventoryMenu;
            new TurretAiActionPacket(at.above(), TurretAiActionPacket.TEAM, "", true).apply(p);
            h.assertTrue(ai.orders().sparesTeam(), "nor does a click for another block");
            new TurretAiActionPacket(at, TurretAiActionPacket.TEAM, "", true).apply(p);
            new TurretAiActionPacket(at, TurretAiActionPacket.ALLIES, "", true).apply(p);
            new TurretAiActionPacket(at, TurretAiActionPacket.OTHERS, "").apply(p);
            new TurretAiActionPacket(at, TurretAiActionPacket.MODE, "1").apply(p);
            new TurretAiActionPacket(at, TurretAiActionPacket.KIND, "minecraft:cow", true).apply(p);
            h.assertTrue(!ai.orders().sparesTeam() && !ai.orders().sparesAllies() && !ai.orders().shootsOthers() && ai.orders().mode() == TurretOrders.MOBS && ai.orders().shootsKind(EntityType.COW), "its owner's clicks do");
            h.assertTrue(told.size() == 5 && told.stream().allMatch(t -> t == p), "and those in the world who look at it are told each time: " + told.size());
            for (int i = 0; i < 2; i++) { // a mate, or an impatient finger, clicks the same cards again
                new TurretAiActionPacket(at, TurretAiActionPacket.TEAM, "", true).apply(p);
                new TurretAiActionPacket(at, TurretAiActionPacket.ALLIES, "", true).apply(p);
                new TurretAiActionPacket(at, TurretAiActionPacket.OTHERS, "").apply(p);
                new TurretAiActionPacket(at, TurretAiActionPacket.KIND, "minecraft:cow", true).apply(p);
                h.assertTrue(!ai.orders().sparesTeam() && !ai.orders().sparesAllies() && !ai.orders().shootsOthers() && ai.orders().shootsKind(EntityType.COW), "a click made twice leaves each card where the first put it");
            }
            new TurretAiActionPacket(at, TurretAiActionPacket.MODE, "9").apply(p);
            new TurretAiActionPacket(at, TurretAiActionPacket.KIND, "not a kind!").apply(p);
            new TurretAiActionPacket(at, TurretAiActionPacket.UNNAME, "nonsense").apply(p);
            new TurretAiActionPacket(at, 99, "").apply(p);
            h.assertTrue(ai.orders().mode() == TurretOrders.MOBS && ai.orders().names().isEmpty(), "nonsense is let pass");
            new TurretAiActionPacket(at, TurretAiActionPacket.SPARE_MOBS, "").apply(p);
            h.assertTrue(!ai.orders().shootsKind(EntityType.COW) && !ai.orders().shootsKind(EntityType.ZOMBIE), "spare all mobs");
            new TurretAiActionPacket(at, TurretAiActionPacket.SHOOT_HOSTILE, "").apply(p);
            h.assertTrue(!ai.orders().shootsKind(EntityType.COW) && ai.orders().shootsKind(EntityType.ZOMBIE), "shoot all hostile");
            // names
            String name = stranger.getGameProfile().getName();
            new TurretAiActionPacket(at, TurretAiActionPacket.NAME, name).apply(p);
            h.assertTrue(ai.orders().names().isEmpty(), "a name nobody here bears is not taken on trust");
            online(stranger, true);
            try {
                new TurretAiActionPacket(at, TurretAiActionPacket.NAME, " " + name.toUpperCase(java.util.Locale.ROOT) + " ").apply(p);
            } finally {
                online(stranger, false);
            }
            h.assertTrue(name.equals(ai.orders().names().get(stranger.getUUID())), "that of someone here is, as they write it: " + ai.orders().names());
            new TurretAiActionPacket(at, TurretAiActionPacket.UNNAME, stranger.getUUID().toString()).apply(p);
            h.assertTrue(ai.orders().names().isEmpty(), "and taken off again");
        } finally {
            TurretOrdersPacket.SENT = was;
            gone(p);
        }
        // the packets, and what a client's menu makes of them
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        TurretAiMenu.write(buf, ai, null);
        TurretAiMenu client = new TurretAiMenu(3, mate.getInventory(), buf);
        h.assertTrue(client.pos().equals(at) && client.orders().mode() == TurretOrders.MOBS && client.owner().equals(p.getGameProfile().getName()), "a client's screen opens with the orders as they are");
        FriendlyByteBuf two = new FriendlyByteBuf(Unpooled.buffer());
        new TurretAiActionPacket(at, TurretAiActionPacket.KIND, "minecraft:cow", true).encode(two);
        h.assertTrue(TurretAiActionPacket.decode(two).equals(new TurretAiActionPacket(at, TurretAiActionPacket.KIND, "minecraft:cow", true)), "a click travels whole");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_save_keeps_its_owner_its_orders_and_its_turret(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, mantis(), p);
            TurretAiBlockEntity ai = ai(h, UNDER, p);
            ai.orders().mode(TurretOrders.MOBS);
            h.startSequence().thenIdle(3).thenExecute(() -> {
                TurretAiBlockEntity again = new TurretAiBlockEntity(ai.getBlockPos(), ai.getBlockState());
                again.load(ai.saveWithoutMetadata());
                h.assertTrue(p.getUUID().equals(again.owner()) && again.ownerName().equals(ai.ownerName()) && again.orders().mode() == TurretOrders.MOBS && be.getBlockPos().equals(again.runs()), "all of it");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void both_are_crafted_and_drop_themselves(GameTestHelper h) {
        AbstractContainerMenu none = new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int i) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player player) {
                return true;
            }
        };
        var steel = net.minecraft.tags.ItemTags.create(new ResourceLocation("forge", "ingots/steel"));
        // where no mod of the test server brings steel the recipe is still there; its grid is read from the recipe itself
        var recipes = h.getLevel().getRecipeManager();
        for (String name : new String[]{"turret_ai", "turret_cable"}) {
            var recipe = recipes.byKey(id(name)).orElse(null);
            h.assertTrue(recipe != null && recipe.getResultItem(h.getLevel().registryAccess()).is(name.equals("turret_ai") ? ModItems.TURRET_AI.get() : ModItems.TURRET_CABLE.get()), name + " has a recipe");
            h.assertTrue(recipe.getResultItem(h.getLevel().registryAccess()).getCount() == (name.equals("turret_ai") ? 1 : 6), "one AI block, six cables");
            NonNullList<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
            boolean known = net.minecraftforge.registries.ForgeRegistries.ITEMS.tags().getTag(steel).size() > 0;
            if (!known) continue;
            for (int i = 0; i < 9; i++) grid.set(i, recipe.getIngredients().get(i).getItems()[0].copy());
            TransientCraftingContainer table = new TransientCraftingContainer(none, 3, 3);
            for (int i = 0; i < 9; i++) table.setItem(i, grid.get(i));
            h.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, table, h.getLevel()).map(r -> r.getId().equals(id(name))).orElse(false), name + " is made from its grid");
        }
        for (var block : List.of(ModBlocks.TURRET_AI.get(), ModBlocks.TURRET_CABLE.get())) {
            var drops = net.minecraft.world.level.block.Block.getDrops(block.defaultBlockState(), h.getLevel(), h.absolutePos(AT), null, null, new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()), "it drops itself: " + drops);
            h.assertTrue(new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(block.defaultBlockState()), "to a pickaxe");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_ai_told", timeoutTicks = 600)
    public void clients_are_told_of_its_turning_every_third_tick_at_most(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TurretBaseBlockEntity be = base(h, AT, yoke(), p);
            var zombie = mob(h, EntityType.ZOMBIE, 8, 11, 1000);
            h.onEachTick(() -> { // near, and always on the move, so that the gun never rests
                double t = h.getTick() * 0.3 % 16;
                Vec3 to = h.absoluteVec(new Vec3(8, 2, 1.5 + (t < 8 ? t : 16 - t)));
                zombie.setPos(to.x, to.y, to.z);
            });
            int[] told = {0}, fired = {0};
            var was = TurretPosePacket.SENT;
            ai(h, UNDER, p);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.mind().target() == zombie, "it sees it")).thenExecute(() -> TurretPosePacket.SENT = packet -> {
                if (!packet.pos().equals(be.getBlockPos())) return; // one another test left standing
                told[0]++;
                if (packet.fired()) fired[0]++;
            }).thenIdle(60).thenExecute(() -> {
                TurretPosePacket.SENT = was;
                h.assertTrue(told[0] - fired[0] <= 21 && told[0] - fired[0] >= 10, "in sixty ticks of turning: " + told[0] + " of which " + fired[0] + " told of a shot");
                h.assertTrue(fired[0] > 0, "every shot is told of");
            }).thenSucceed();
        });
    }

    // ---- the totem

    static BspCore.Totem totem(GameTestHelper h, BlockPos at, ServerPlayer owner) {
        h.setBlock(at, com.mrgregles.bsp_core.registry.ModBlocks.SHATTER_TOTEM.get());
        ((com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at)).setOwner(new TotemOwner(owner.getUUID(), owner.getGameProfile().getName()));
        return new BspCore.Totem(owner.getUUID(), h.absolutePos(at));
    }

    private static final BlockPos[] FIVE = {new BlockPos(10, 2, 11), new BlockPos(7, 2, 11), new BlockPos(5, 2, 9), new BlockPos(3, 2, 6), new BlockPos(3, 2, 3)};

    /** Five of the defender's turrets, each on its own AI block, further and further from the totem. */
    private static List<TurretBaseBlockEntity> five(GameTestHelper h, ServerPlayer owner) {
        List<TurretBaseBlockEntity> all = new ArrayList<>();
        for (BlockPos at : FIVE) {
            all.add(base(h, at, turret("light_turret_chassis", "turret_laser_barrel", "turret_drive"), owner));
            ai(h, at.below(), owner);
        }
        return all;
    }

    private static List<BlockPos> places(GameTestHelper h, int... of) {
        return Arrays.stream(of).mapToObj(i -> h.absolutePos(FIVE[i])).toList();
    }

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 900)
    public void three_turrets_at_most_shoot_whoever_comes_for_a_totem(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            BspCore.Totem totem = totem(h, new BlockPos(13, 2, 9), p);
            List<TurretBaseBlockEntity> all = five(h, p);
            ServerPlayer thief = raider(h, 13.5, 2, 7.5);
            thief.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            thief.setHealth(1000);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(places(h, 0, 1, 2)), "the three nearest the totem");
                for (int i = 0; i < 5; i++) h.assertTrue((all.get(i).mind().target() == thief) == (i < 3), "and turret " + i + (i < 3 ? " shoots" : " leaves them alone"));
                thief.setPos(h.absoluteVec(new Vec3(18.5, 2, 2.5)));
            }).thenIdle(45).thenExecute(() -> {
                for (int i = 0; i < 5; i++) h.assertTrue(all.get(i).mind().target() == thief, "away from the totem every one shoots: " + i);
                all.get(1).energy().set(0);
                thief.setPos(h.absoluteVec(new Vec3(13.5, 2, 7.5)));
            }).thenIdle(50).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(places(h, 0, 2, 3)), "one without power is none of the three");
                h.assertTrue(all.get(3).mind().target() == thief && all.get(4).mind().target() == null, "the next takes its place");
                gone(thief);
                h.setBlock(new BlockPos(13, 2, 9), Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 900)
    public void the_defenders_come_before_any_others_and_the_owners_side_is_no_thief(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2), mate = player(h, 2, 2, 2), ally = player(h, 2, 2, 2), other = player(h, 2, 2, 2);
            team(h, p, mate);
            team(h, ally);
            ally(h, p, ally);
            BspCore.Totem totem = totem(h, new BlockPos(13, 2, 9), p);
            List<TurretBaseBlockEntity> all = five(h, p);
            int[] whose = {0, 1, 2, 3, 4};
            ServerPlayer[] owners = {other, other, mate, ally, p}; // the two nearest are a stranger's
            for (int i : whose) {
                all.get(i).own(owners[i]);
                ((TurretAiBlockEntity) h.getBlockEntity(FIVE[i].below())).own(owners[i]);
            }
            h.startSequence().thenIdle(5).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(places(h, 2, 3, 4)), "the owner's, their team's and their allies' together, before a stranger's nearer ones");
                mate.setPos(Vec3.atCenterOf(totem.at().north(2)));
                h.assertTrue(TotemWatch.allows(h.getLevel(), h.absolutePos(FIVE[0]), mate), "a team mate at the totem is no thief: the rule says nothing of them");
                ServerPlayer thief = player(h, 13.5, 2, 7.5);
                h.assertTrue(!TotemWatch.allows(h.getLevel(), h.absolutePos(FIVE[0]), thief) && TotemWatch.allows(h.getLevel(), h.absolutePos(FIVE[4]), thief), "a stranger's turret stands back from a thief, the owner's does not");
                h.setBlock(new BlockPos(13, 2, 9), Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_ai_two_steals", timeoutTicks = 900) // by itself: turrets of the next test's ground reach this totem
    public void each_steal_picks_its_own_three_and_a_spare_is_none_of_them(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            TestPlayers.setMode(p, GameType.CREATIVE); // no fight holds an admin's hand
            BlockPos at = new BlockPos(13, 2, 9);
            BspCore.Totem totem = totem(h, at, p);
            List<TurretBaseBlockEntity> all = five(h, p);
            ServerPlayer thief = raider(h, 13.5, 2, 7.5);
            thief.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            thief.setHealth(1000);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                online(thief, true);
                ((com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at)).tryStartSteal(thief);
                TurretBaseBlockEntity second = all.get(1);
                h.assertTrue(second.run(TurretBaseBlockEntity.OP_LIFT, p) == null && second.set(mantis(), p) == null, "a spare on the second base");
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(places(h, 0, 2)), "shoots at no thief of this steal: " + TotemWatch.three(h.getLevel(), totem));
                for (int i = 0; i < 3; i++) h.setBlock(FIVE[i], Blocks.AIR);
                h.setBlock(at, Blocks.AIR);
                totem(h, at, p); // the steal is over, and before any turret has looked again the next one begins
                ((com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at)).tryStartSteal(thief);
                h.assertTrue(BspCore.beingStolen(h.getLevel(), totem.at()), "a second steal runs");
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(places(h, 3, 4)), "with those that stand now, not those of the first: " + TotemWatch.three(h.getLevel(), totem));
                gone(thief);
                h.setBlock(at, Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 900)
    public void one_lost_during_a_steal_is_not_replaced(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            BlockPos at = new BlockPos(13, 2, 9);
            BspCore.Totem totem = totem(h, at, p);
            List<TurretBaseBlockEntity> all = five(h, p);
            ServerPlayer thief = raider(h, 13.5, 2, 7.5);
            thief.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            thief.setHealth(1000);
            h.startSequence().thenIdle(50).thenExecute(() -> {
                online(thief, true);
                ((com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at)).tryStartSteal(thief);
                h.assertTrue(BspCore.beingStolen(h.getLevel(), totem.at()), "a steal runs");
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(places(h, 0, 1, 2)), "past the three");
                h.setBlock(FIVE[1], Blocks.AIR);
            }).thenIdle(50).thenExecute(() -> {
                h.assertTrue(all.get(0).mind().target() == thief && all.get(2).mind().target() == thief, "the two that are left go on");
                h.assertTrue(all.get(3).mind().target() == null && all.get(4).mind().target() == null, "and nobody takes the place of the third");
                h.setBlock(at, Blocks.AIR);
                totem(h, at, p); // the steal is over
            }).thenIdle(50).thenExecute(() -> {
                h.assertTrue(TotemWatch.three(h.getLevel(), totem).equals(places(h, 0, 2, 3)), "over, there are three again");
                gone(thief);
                h.setBlock(at, Blocks.AIR);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = TOTEM, timeoutTicks = 900)
    public void a_shot_at_another_passes_a_thief_its_turret_must_leave_alone(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            BlockPos at = new BlockPos(13, 2, 9);
            totem(h, at, p);
            List<TurretBaseBlockEntity> all = five(h, p);
            // in the way of the fourth turret, on its line to a zombie beyond
            ServerPlayer thief = raider(h, 11.5, 2, 6.5);
            thief.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            thief.setHealth(1000);
            for (int i = 0; i < 3; i++) all.get(i).energy().set(100000);
            var zombie = mob(h, EntityType.ZOMBIE, 17.5, 6.5, 500);
            h.startSequence().thenIdle(5).thenExecute(() -> {
                for (int i = 0; i < 3; i++) ((TurretAiBlockEntity) h.getBlockEntity(FIVE[i].below())).orders().mode(TurretOrders.PLAYERS);
                for (int i = 0; i < 3; i++) ((TurretAiBlockEntity) h.getBlockEntity(FIVE[i].below())).orders().name(thief.getUUID(), "thief"); // so that every hurt is the fourth's
                h.setBlock(FIVE[4], Blocks.AIR);
            }).thenIdle(70).thenWaitUntil(() -> h.assertTrue(lost(zombie) > 0, "the zombie behind them is hit")).thenIdle(20).thenExecute(() -> {
                float hurt = lost(thief);
                gone(thief);
                h.setBlock(at, Blocks.AIR);
                h.assertTrue(hurt == 0 && all.get(3).mind().target() == zombie, "they are not: " + hurt);
            }).thenSucceed();
        });
    }

    /** Three turrets with everything a Tier V metal gives them, over a totem. */
    private static List<TurretBaseBlockEntity> strong(GameTestHelper h, ServerPlayer owner) {
        List<PartSpec> specs = new ArrayList<>();
        for (String part : new String[]{"light_turret_chassis", "turret_laser_barrel", "turret_laser_barrel", "turret_feed", "turret_drive"}) specs.add(new PartSpec(WeaponData.partType(id(part)).kind(), id(part), id("iron"), Rarity.S));
        ItemStack best = ((TurretItem) ModItems.ANTI_PERSONNEL_TURRET.get()).of(new TurretSpec(id("anti_personnel_turret"), 5, specs));
        List<TurretBaseBlockEntity> all = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            all.add(base(h, FIVE[i], best.copy(), owner));
            ai(h, FIVE[i].below(), owner);
        }
        return all;
    }

    /**
     * The pack's rule: no totem is ever impossible to steal. In the open the three kill anyone; behind cover the thief built, which no
     * turret's shot breaks and BSP-Core lets a thief build near a totem in any region, the steal runs on untouched.
     */
    @GameTest(template = EMPTY, batch = STEAL, timeoutTicks = 1500)
    public void a_totem_is_stolen_past_three_strong_turrets_from_behind_cover(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            BlockPos at = new BlockPos(13, 2, 9);
            BspCore.Totem totem = totem(h, at, p);
            List<TurretBaseBlockEntity> all = strong(h, p);
            ServerPlayer thief = raider(h, 15.5, 2, 9.5);
            thief.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);
            thief.setHealth(300);
            // a dirt box round them, one block thick, with the totem outside it
            for (int x = 14; x <= 16; x++) for (int y = 2; y <= 4; y++) for (int z = 8; z <= 10; z++) if (!(x == 15 && z == 9 && y < 4)) h.setBlock(new BlockPos(x, y, z), Blocks.DIRT);
            float[] left = {0};
            h.startSequence().thenIdle(65).thenExecute(() -> {
                online(thief, true);
                ((com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at)).tryStartSteal(thief);
                h.assertTrue(BspCore.beingStolen(h.getLevel(), totem.at()), "a steal runs");
            }).thenIdle(300).thenExecute(() -> {
                var steal = com.mrgregles.bsp_core.api.BspTotems.thiefAt(h.getLevel(), totem.at());
                h.assertTrue(lost(thief) == 0 && steal.isPresent() && steal.get().fractionLeft() < 1, "after fifteen seconds the thief is whole and the steal goes on");
                h.assertTrue(all.stream().allMatch(b -> b.mind().target() == null), "no turret wastes a shot on the box");
                for (int y = 2; y <= 3; y++) for (int x = 14; x <= 16; x++) h.setBlock(new BlockPos(x, y, 8), Blocks.AIR);
                for (int y = 2; y <= 4; y++) for (int z = 8; z <= 10; z++) h.setBlock(new BlockPos(14, y, z), Blocks.AIR);
                left[0] = thief.getHealth();
            }).thenWaitUntil(() -> h.assertTrue(lost(thief) > 0 || thief.isDeadOrDying(), "the box open, they are shot")).thenIdle(100).thenExecute(() -> {
                boolean dead = thief.isDeadOrDying();
                gone(thief);
                h.setBlock(at, Blocks.AIR);
                h.assertTrue(dead, "and three such turrets kill 300 health in the open within five seconds");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = STEAL, timeoutTicks = 1500)
    public void a_totem_is_stolen_past_three_strong_turrets_by_someone_unseen(GameTestHelper h) {
        run(h, () -> {
            ServerPlayer p = player(h, 2, 2, 2);
            BlockPos at = new BlockPos(16, 2, 5);
            BspCore.Totem totem = totem(h, at, p);
            strong(h, p);
            ServerPlayer thief = raider(h, 17.5, 2, 3.5);
            thief.setInvisible(true);
            h.startSequence().thenIdle(65).thenExecute(() -> {
                online(thief, true);
                ((com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity) h.getBlockEntity(at)).tryStartSteal(thief);
            }).thenIdle(200).thenExecute(() -> {
                boolean steals = BspCore.beingStolen(h.getLevel(), totem.at()), whole = lost(thief) == 0;
                gone(thief);
                h.setBlock(at, Blocks.AIR);
                h.assertTrue(steals && whole, "an invisible thief more than five blocks from every turret steals on");
            }).thenSucceed();
        });
    }
}
