package com.mrgregles.bsp_weapons.gametest;

import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.HUB;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.ROW;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.cable;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.clear;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.click;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.hub;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.one;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.radius;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.volley;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.way;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.why;
import static com.mrgregles.bsp_weapons.gametest.TurretHubGameTests.wireless;

import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretAiActionPacket;
import com.mrgregles.bsp_weapons.network.TurretHubActionPacket;
import com.mrgregles.bsp_weapons.network.TurretHubViewPacket;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAiMenu;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHubMenu;
import com.mrgregles.bsp_weapons.turret.TurretHubReach.Way;
import com.mrgregles.bsp_weapons.turret.TurretHubView;
import com.mrgregles.bsp_weapons.turret.TurretOrders;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** WP-19b, the orders given from a Hub's screen: what it shows, and that the server alone says who commands which turret. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretHubOrderGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_hub_orders";

    /** A Hub with three turrets on its cable: a Mantis and a Yoke, each on an AI block of its own, and a Mantis without one, too far along the cable to be run by either. */
    record Base(TurretHubBlockEntity hub, TurretBaseBlockEntity a, TurretBaseBlockEntity b, TurretBaseBlockEntity bare, TurretAiBlockEntity aiA, TurretAiBlockEntity aiB) {
        static Base of(GameTestHelper h, ServerPlayer p) {
            TurretHubBlockEntity hub = TurretHubGameTests.hub(h, HUB, p);
            TurretHubGameTests.row(h, 3, 17);
            BlockPos a = new BlockPos(6, 2, ROW), b = new BlockPos(10, 2, ROW);
            TurretAiBlockEntity aiA = TurretAiGameTests.ai(h, a, p), aiB = TurretAiGameTests.ai(h, b, p);
            cable(h, new BlockPos(6, 2, ROW - 1), new BlockPos(5, 2, ROW - 1), new BlockPos(7, 2, ROW - 1), new BlockPos(9, 2, ROW - 1), new BlockPos(10, 2, ROW - 1), new BlockPos(11, 2, ROW - 1)); // past the AI blocks, through which no cable runs
            return new Base(hub, TurretAiGameTests.base(h, a.above(), TurretAiGameTests.mantis(), p), TurretAiGameTests.base(h, b.above(), TurretAiGameTests.yoke(), p),
                    TurretAiGameTests.base(h, new BlockPos(17, 2, 7), TurretAiGameTests.mantis(), p), aiA, aiB);
        }

        /** Begins once the Hub works and has all three, and each AI block its turret. */
        GameTestSequence ready(GameTestHelper h) {
            return h.startSequence().thenWaitUntil(() -> h.assertTrue(hub.works() && hub.controls(a.getBlockPos()) == a && hub.controls(b.getBlockPos()) == b && hub.controls(bare.getBlockPos()) == bare
                    && a.mind().ai() == aiA && b.mind().ai() == aiB, "the Hub has its turrets: " + hub.turrets()));
        }

        TurretHubView.Row row(TurretHubMenu m, TurretBaseBlockEntity t) {
            return m.view().rows().stream().filter(r -> r.base().equals(t.getBlockPos())).findFirst().orElseThrow();
        }

        TurretHubActionPacket hold(TurretBaseBlockEntity t, boolean on) {
            return TurretHubActionPacket.of(hub.getBlockPos(), TurretHubActionPacket.HOLD, t.getBlockPos(), on);
        }
    }

    static TurretHubMenu open(GameTestHelper h, ServerPlayer p, TurretHubBlockEntity hub) {
        click(h, p, hub.getBlockPos(), ItemStack.EMPTY, false);
        h.assertTrue(p.containerMenu instanceof TurretHubMenu, "its screen opens");
        return (TurretHubMenu) p.containerMenu;
    }

    private static TurretHubMenu look(ServerPlayer p) {
        TurretHubMenu m = (TurretHubMenu) p.containerMenu;
        for (int i = 0; i < 10; i++) m.broadcastChanges();
        return m;
    }

    private static ServerPlayer player(GameTestHelper h) {
        return TurretAiGameTests.player(h, 3.5, 2, 10.5);
    }

    // ---- what it shows

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void its_screen_opens_for_its_side_and_shows_each_turret(GameTestHelper h) {
        ServerPlayer p = player(h), foe = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            for (var up : List.of(wireless(), radius())) x.hub.fit(one(up));
            click(h, foe, x.hub.getBlockPos(), ItemStack.EMPTY, false);
            h.assertTrue(!(foe.containerMenu instanceof TurretHubMenu), "not for another side");
            x.ready(h).thenIdle(25).thenExecute(() -> {
                TurretHubMenu m = open(h, p, x.hub);
                h.assertTrue(m.view().works() && !m.view().stopped() && m.view().draw() == 20 && m.view().reach() == 48 && m.view().fitted() == 3, "the console: " + m.view());
                h.assertTrue(m.energyCapacity() == 50000 && m.energyStored() == x.hub.energy().getEnergyStored(), "and its charge");
                TurretHubView.Row a = x.row(m, x.a), b = x.row(m, x.b), bare = x.row(m, x.bare);
                h.assertTrue(m.view().rows().size() == 3 && a.way() == Way.CABLE && a.ai() && a.doing() == TurretAiBlockEntity.WATCHING && a.health() == a.whole() && a.whole() > 0, "the Mantis watches: " + a);
                h.assertTrue(b.rounds() == 512 && b.charge() == x.b.energy().getEnergyStored() / 1000 && ItemStack.isSameItemSameTags(b.turret(), x.b.turret()), "the Yoke as it was built: " + b);
                h.assertTrue(!bare.ai() && bare.doing() == TurretAiBlockEntity.UNLINKED, "one without an AI block is fired by hand only: " + bare);
                // told again only when something changed, and an order at once
                List<TurretHubViewPacket> told = new ArrayList<>();
                BiConsumer<ServerPlayer, TurretHubViewPacket> was = TurretHubViewPacket.SENT;
                TurretHubViewPacket.SENT = (to, packet) -> {
                    if (to == p) told.add(packet);
                };
                try {
                    look(p);
                    told.clear();
                    look(p);
                    h.assertTrue(told.isEmpty(), "nothing is sent while nothing changes");
                    x.hold(x.a, true).apply(p);
                    m.broadcastChanges();
                    h.assertTrue(told.size() == 1 && x.row(m, x.a).held() && x.row(m, x.a).doing() == TurretAiBlockEntity.HELD, "an order shows at once");
                } finally {
                    TurretHubViewPacket.SENT = was;
                }
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                m.view().write(buf);
                TurretHubView read = TurretHubView.read(buf);
                h.assertTrue(buf.readableBytes() == 0 && read.rows().size() == 3 && read.works() && read.reach() == 48 && read.fitted() == 3 && read.draw() == 20, "it travels whole: " + read);
                for (int i = 0; i < 3; i++) {
                    TurretHubView.Row r = read.rows().get(i), s = m.view().rows().get(i);
                    h.assertTrue(ItemStack.isSameItemSameTags(r.turret(), s.turret()) && new TurretHubView.Row(r.base(), r.way(), r.away(), r.doing(), r.ai(), r.held(), r.marked(), r.hit(), r.name(), r.health(), r.whole(), r.rounds(), r.charge(), s.turret()).equals(s), "row " + i + ": " + r);
                }
                TurretHubActionPacket copy = TurretHubActionPacket.copy(x.hub.getBlockPos(), x.a.getBlockPos(), List.of(x.b.getBlockPos()));
                FriendlyByteBuf two = new FriendlyByteBuf(Unpooled.buffer());
                copy.encode(two);
                h.assertTrue(TurretHubActionPacket.decode(two).equals(copy), "and so does a click");
                p.setPos(p.position().add(0, 0, 40));
                h.assertTrue(!m.stillValid(p), "it closes for one who walks off");
                x.hub.energy().set(0);
            }).thenWaitUntil(() -> h.assertTrue(!x.hub.works(), "without charge")).thenExecute(() -> {
                p.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2, 10.5)));
                TurretHubMenu m = look(p);
                h.assertTrue(m.stillValid(p) && !m.view().works() && !m.view().stopped(), "it says it is dark");
                EmpStops.stop(h.getLevel(), x.hub.getBlockPos(), 60);
                h.assertTrue(look(p).view().stopped(), "or held by an EMP");
                clear(h);
                h.assertTrue(!m.stillValid(p), "and closes with the Hub gone");
            }).thenSucceed();
        });
    }

    // ---- hold fire

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 800)
    public static void a_held_turret_shoots_nobody_until_let_go_and_only_while_the_hub_has_it(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                open(h, p, x.hub);
                h.assertTrue(x.hold(x.a, true).apply(p) == null && x.a.held() && !x.b.held(), "one holds, the other does not");
                TurretAiGameTests.mob(h, EntityType.ZOMBIE, 15, 3.5, 100000);
            }).thenWaitUntil(() -> h.assertTrue(x.b.mind().target() != null, "the other shoots")).thenIdle(40).thenExecute(() -> {
                h.assertTrue(x.a.mind().target() == null && x.a.energy().getEnergyStored() > 0 && x.aiA.doing() == TurretAiBlockEntity.HELD, "the held one does not");
                h.assertTrue(x.hold(x.a, true).apply(p) == null && x.a.held(), "a click made twice leaves it as the first put it");
                x.hold(x.a, false).apply(p);
            }).thenWaitUntil(() -> h.assertTrue(x.a.mind().target() != null, "let go, it shoots")).thenExecute(() -> {
                x.hold(x.a, true).apply(p);
            }).thenIdle(2).thenExecute(() -> {
                h.assertTrue(x.a.mind().target() == null, "held again, it stops at once");
                h.setBlock(new BlockPos(4, 2, ROW), Blocks.AIR); // cut before the first turret
            }).thenWaitUntil(() -> h.assertTrue(!x.a.held() && x.a.mind().target() != null, "a Hub cut off from it keeps it quiet no longer")).thenExecute(() -> cable(h, new BlockPos(4, 2, ROW)))
                    .thenWaitUntil(() -> h.assertTrue(x.a.held(), "mended, it holds again")).thenExecute(() -> x.hub.energy().set(0))
                    .thenWaitUntil(() -> h.assertTrue(!x.a.held() && x.a.mind().target() != null, "nor does a Hub without charge")).thenExecute(() -> x.hub.energy().set(50000))
                    .thenWaitUntil(() -> h.assertTrue(x.a.held(), "charged, it holds again")).thenExecute(() -> {
                        h.getLevel().removeBlock(x.hub.getBlockPos(), false);
                        h.assertTrue(!x.a.held(), "and none that is gone");
                        clear(h);
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void all_hold_fire_asks_every_turret_with_an_ai_block(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                TurretHubMenu m = open(h, p, x.hub);
                x.hold(x.b, true).apply(p);
                TurretHubActionPacket.all(x.hub.getBlockPos(), true).apply(p);
                h.assertTrue(x.a.held() && x.b.held(), "both hold, the one that did already too");
                look(p);
                h.assertTrue(!x.row(m, x.bare).held(), "one fired by hand has nothing to hold");
                TurretHubActionPacket.all(x.hub.getBlockPos(), false).apply(p);
                h.assertTrue(!x.a.held() && !x.b.held(), "and both are let go");
                clear(h);
            }).thenSucceed();
        });
    }

    // ---- who commands what

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void an_order_needs_its_screen_its_side_and_a_turret_in_reach(GameTestHelper h) {
        ServerPlayer p = player(h), foe = player(h), mate = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            TurretBaseBlockEntity his = TurretAiGameTests.base(h, new BlockPos(13, 2, 7), TurretAiGameTests.mantis(), foe);
            x.ready(h).thenExecute(() -> {
                BlockPos at = x.hub.getBlockPos(), a = x.a.getBlockPos();
                x.hold(x.a, true).apply(p);
                h.assertTrue(!x.a.held(), "nothing without the screen open");
                foe.containerMenu = new TurretHubMenu(9, x.hub);
                for (TurretHubActionPacket each : List.of(x.hold(x.a, true), TurretHubActionPacket.all(at, true), TurretHubActionPacket.name(at, a, "MINE"), TurretHubActionPacket.of(at, TurretHubActionPacket.TRAYS, a, true), TurretHubActionPacket.upgrade(at, 0, true))) each.apply(foe);
                h.assertTrue(!x.a.held() && !x.b.held() && x.a.name().isEmpty() && foe.containerMenu instanceof TurretHubMenu, "nor by one of another side with it open somehow");
                h.assertTrue(x.hub.hold(foe, a, true) != null && x.hub.rename(foe, a, "MINE") != null && x.hub.copy(foe, a, List.of(x.b.getBlockPos())) != null && x.hub.openTrays(foe, a) != null && x.hub.mark(foe, a, true) != null, "the Hub itself refuses them each time");
                foe.getInventory().add(one(wireless()));
                x.hub.upgrade(foe, 0, true);
                h.assertTrue(!x.hub.has(0), "and their upgrades");
                open(h, p, x.hub);
                TurretHubActionPacket.of(at.above(), TurretHubActionPacket.HOLD, a, true).apply(p);
                h.assertTrue(!x.a.held(), "nor for another Hub");
                h.assertTrue(why(x.hold(his, true).apply(p)).equals("no_answer") && why(TurretHubActionPacket.name(at, his.getBlockPos(), "MINE").apply(p)).equals("no_answer") && his.name().isEmpty(), "a turret that is not its own does not answer");
                h.assertTrue(why(x.hold(x.bare, true).apply(p)).equals("no_ai") && why(TurretHubActionPacket.of(at, TurretHubActionPacket.TRAYS, x.bare.getBlockPos(), true).apply(p)).equals("no_ai")
                        && why(TurretHubActionPacket.copy(at, x.bare.getBlockPos(), List.of(a)).apply(p)).equals("no_ai"), "one without an AI block has no orders");
                h.assertTrue(TurretHubActionPacket.of(at, 99, a, true).apply(p) == null && TurretHubActionPacket.upgrade(at, 99, true).apply(p) == null && TurretHubActionPacket.upgrade(at, -1, true).apply(p) == null, "nonsense is let pass");
                h.setBlock(new BlockPos(4, 2, ROW), Blocks.AIR);
            }).thenWaitUntil(() -> h.assertTrue(way(x.hub, x.a) == Way.NONE, "cut off")).thenExecute(() -> {
                BlockPos at = x.hub.getBlockPos(), a = x.a.getBlockPos();
                h.assertTrue(why(x.hold(x.a, true).apply(p)).equals("no_answer") && why(TurretHubActionPacket.name(at, a, "FAR").apply(p)).equals("no_answer")
                        && why(TurretHubActionPacket.of(at, TurretHubActionPacket.TRAYS, a, true).apply(p)).equals("no_answer") && x.a.name().isEmpty(), "out of reach, it does not answer");
                h.assertTrue(x.row(look(p), x.a).out() && x.row(look(p), x.a).whole() > 0, "and its screen says so, with what it knows of it");
                cable(h, new BlockPos(4, 2, ROW));
                if (!net.minecraftforge.fml.ModList.get().isLoaded("bsp_core")) return;
                TurretAiGameTests.team(h, p, mate);
                open(h, mate, x.hub);
            }).thenWaitUntil(() -> h.assertTrue(way(x.hub, x.a) == Way.CABLE, "mended")).thenExecute(() -> {
                if (mate.containerMenu instanceof TurretHubMenu) h.assertTrue(x.hold(x.a, true).apply(mate) == null && x.a.held(), "a team mate commands them too");
                clear(h);
            }).thenSucceed();
        });
    }

    // ---- names

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void a_name_is_cleaned_cut_and_kept_with_its_place(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                TurretHubMenu m = open(h, p, x.hub);
                BlockPos at = x.hub.getBlockPos(), a = x.a.getBlockPos();
                TurretHubActionPacket.name(at, a, "  gate left ").apply(p);
                h.assertTrue(x.a.name().equals("GATE LEFT") && x.b.name().isEmpty() && x.row(look(p), x.a).name().equals("GATE LEFT"), "named: " + x.a.name());
                TurretHubActionPacket.name(at, a, "\u00a7cthe northern tower\n").apply(p);
                h.assertTrue(x.a.name().equals("CTHE NORTHER"), "twelve letters, no colours and no new line: " + x.a.name());
                TurretHubActionPacket.name(at, a, "\ud83d\ude00".repeat(14)).apply(p);
                h.assertTrue(x.a.name().equals("\ud83d\ude00".repeat(12)), "no letter is cut in half");
                TurretHubActionPacket.name(at, a, "GATE").apply(p);
                TurretBaseBlockEntity again = new TurretBaseBlockEntity(a, x.a.getBlockState());
                again.load(x.a.saveWithoutMetadata());
                h.assertTrue(again.name().equals("GATE"), "it is saved");
                h.assertTrue(x.a.run(TurretBaseBlockEntity.OP_LIFT, p) == null && x.a.name().equals("GATE"), "and stays when its turret is lifted off");
                TurretHubActionPacket.name(at, x.b.getBlockPos(), "B").apply(p);
                TurretHubActionPacket.name(at, x.b.getBlockPos(), "  ").apply(p);
                h.assertTrue(x.b.name().isEmpty(), "an empty name takes it off");
                clear(h);
            }).thenSucceed();
        });
    }

    // ---- the AI's orders

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void ai_settings_are_copied_to_the_turrets_ticked(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                open(h, p, x.hub);
                UUID friend = UUID.randomUUID();
                x.aiA.orders().mode(TurretOrders.MOBS);
                x.aiA.orders().kind(net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(EntityType.COW), true);
                x.aiA.orders().name(friend, "Friend");
                BlockPos at = x.hub.getBlockPos(), a = x.a.getBlockPos(), b = x.b.getBlockPos();
                TurretHubActionPacket.copy(at, a, List.of(a, x.bare.getBlockPos())).apply(p);
                h.assertTrue(x.aiB.orders().mode() == TurretOrders.BOTH && x.aiA.orders().mode() == TurretOrders.MOBS, "one not ticked keeps its own");
                h.assertTrue(TurretHubActionPacket.copy(at, a, List.of(x.bare.getBlockPos(), b)).apply(p) == null, "copied, past one that has none");
                TurretOrders to = x.aiB.orders();
                h.assertTrue(to.mode() == TurretOrders.MOBS && to.shootsKind(EntityType.COW) && to.names().containsKey(friend), "all of them");
                x.aiA.orders().mode(TurretOrders.PLAYERS);
                h.assertTrue(to.mode() == TurretOrders.MOBS && x.aiB.orders() != x.aiA.orders(), "a copy, each its own from then on");
                clear(h);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void the_trays_of_a_turret_open_at_the_hub_while_it_has_it(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                open(h, p, x.hub);
                BlockPos at = x.hub.getBlockPos(), b = x.b.getBlockPos(), ai = x.aiB.getBlockPos();
                p.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 11.5))); // by the Hub, and too far from the AI block to open that
                h.assertTrue(TurretHubActionPacket.of(at, TurretHubActionPacket.TRAYS, b, true).apply(p) == null && p.containerMenu instanceof TurretAiMenu, "the trays open");
                TurretAiMenu m = (TurretAiMenu) p.containerMenu;
                h.assertTrue(m.blockEntity() == x.aiB && m.hub() == x.hub && m.stillValid(p) && !new TurretAiMenu(8, p.getInventory(), x.aiB).stillValid(p), "of the turret asked for, from where the block itself is out of reach");
                new TurretAiActionPacket(ai, TurretAiActionPacket.MODE, "1").apply(p);
                h.assertTrue(x.aiB.orders().mode() == TurretOrders.MOBS, "a card moved there counts");
                p.getInventory().add(one(wireless()));
                new TurretAiActionPacket(ai, TurretAiActionPacket.UPGRADE, "", true).apply(p);
                h.assertTrue(!x.aiB.wireless() && p.getInventory().countItem(wireless()) == 1, "its hollow is out of reach from here");
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                TurretAiMenu.write(buf, x.aiB, x.hub);
                TurretAiMenu client = new TurretAiMenu(3, p.getInventory(), buf);
                h.assertTrue(at.equals(client.hubPos()) && client.pos().equals(ai) && buf.readableBytes() == 0, "a client knows the way back");
                TurretHubActionPacket.of(at.above(), TurretHubActionPacket.BACK, b, true).apply(p);
                h.assertTrue(p.containerMenu == m, "to that Hub alone");
                TurretHubActionPacket.of(at, TurretHubActionPacket.BACK, b, true).apply(p);
                h.assertTrue(p.containerMenu instanceof TurretHubMenu, "and goes back to it");
                TurretHubActionPacket.of(at, TurretHubActionPacket.TRAYS, b, true).apply(p);
                h.setBlock(new BlockPos(4, 2, ROW), Blocks.AIR);
            }).thenWaitUntil(() -> h.assertTrue(way(x.hub, x.b) == Way.NONE, "cut off")).thenExecute(() -> {
                TurretAiMenu m = (TurretAiMenu) p.containerMenu;
                h.assertTrue(!m.stillValid(p), "cut off, they close");
                new TurretAiActionPacket(x.aiB.getBlockPos(), TurretAiActionPacket.MODE, "0").apply(p);
                TurretHubActionPacket.of(x.hub.getBlockPos(), TurretHubActionPacket.BACK, x.b.getBlockPos(), true).apply(p);
                h.assertTrue(x.aiB.orders().mode() == TurretOrders.MOBS && p.containerMenu == m, "and nothing more is taken from them");
                clear(h);
            }).thenSucceed();
        });
    }

    // ---- upgrades and the volley

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void upgrades_go_in_and_out_from_the_screen(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            TurretHubBlockEntity be = hub(h, HUB, p);
            BlockPos at = be.getBlockPos();
            open(h, p, be);
            h.assertTrue(why(TurretHubActionPacket.upgrade(at, 0, true).apply(p)).equals("none_carried") && !be.has(0), "none carried, none put in");
            ItemStack kit = one(wireless());
            CompoundTag mark = new CompoundTag();
            mark.putUUID("Kit", UUID.randomUUID());
            kit.getOrCreateTag().put(BspRaidKits.MARK_TAG, mark);
            p.getInventory().add(kit);
            h.assertTrue(why(TurretHubActionPacket.upgrade(at, 0, true).apply(p)).equals("none_carried") && !be.has(0), "no raid kit's");
            p.getInventory().clearContent();
            p.getInventory().add(new ItemStack(radius(), 3));
            p.getInventory().add(one(volley()));
            h.assertTrue(why(TurretHubActionPacket.upgrade(at, 0, true).apply(p)).equals("none_carried"), "another kind does not fit");
            for (int i = 0; i < 2; i++) h.assertTrue(TurretHubActionPacket.upgrade(at, 2, true).apply(p) == null, "a click made twice");
            h.assertTrue(be.has(2) && !be.has(1) && p.getInventory().countItem(radius()) == 2, "puts one into the hollow clicked, and one alone");
            TurretHubActionPacket.upgrade(at, 3, true).apply(p);
            h.assertTrue(be.has(3) && p.getInventory().countItem(volley()) == 0 && look(p).view().fitted() == 12, "and the Volley Upgrade: " + look(p).view());
            for (int i = 0; i < 2; i++) TurretHubActionPacket.upgrade(at, 2, false).apply(p);
            h.assertTrue(!be.has(2) && p.getInventory().countItem(radius()) == 3, "it comes back once");
            // the AI block's own hollow
            TurretAiBlockEntity ai = TurretAiGameTests.ai(h, new BlockPos(6, 2, 10), p);
            click(h, p, ai.getBlockPos(), ItemStack.EMPTY, false);
            new TurretAiActionPacket(ai.getBlockPos(), TurretAiActionPacket.UPGRADE, "", true).apply(p);
            h.assertTrue(!ai.wireless(), "nor does an AI block get one from nowhere");
            p.getInventory().add(one(wireless()));
            for (int i = 0; i < 2; i++) new TurretAiActionPacket(ai.getBlockPos(), TurretAiActionPacket.UPGRADE, "", true).apply(p);
            h.assertTrue(ai.wireless() && p.getInventory().countItem(wireless()) == 0, "it takes the player's");
            for (int i = 0; i < 2; i++) new TurretAiActionPacket(ai.getBlockPos(), TurretAiActionPacket.UPGRADE, "", false).apply(p);
            h.assertTrue(!ai.wireless() && p.getInventory().countItem(wireless()) == 1, "and gives it back");
            clear(h);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void turrets_are_marked_for_a_volley_and_the_hub_remembers(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                open(h, p, x.hub);
                BlockPos at = x.hub.getBlockPos(), a = x.a.getBlockPos(), bare = x.bare.getBlockPos();
                h.assertTrue(why(TurretHubActionPacket.of(at, TurretHubActionPacket.MARK, a, true).apply(p)).equals("no_volley") && !x.hub.volleys(a), "not without its upgrade");
                x.hub.fit(one(volley()));
                for (BlockPos t : List.of(a, bare)) h.assertTrue(TurretHubActionPacket.of(at, TurretHubActionPacket.MARK, t, true).apply(p) == null && x.hub.volleys(t), "marked, with an AI block or without");
                h.assertTrue(!x.hub.volleys(x.b.getBlockPos()) && x.row(look(p), x.a).marked() && !x.row(look(p), x.b).marked(), "and no other");
                x.hold(x.b, true).apply(p);
                TurretHubBlockEntity loaded = new TurretHubBlockEntity(at, x.hub.getBlockState());
                loaded.load(x.hub.saveWithoutMetadata());
                CompoundTag once = x.hub.saveWithoutMetadata(), twice = loaded.saveWithoutMetadata();
                h.assertTrue(once.getLongArray("Held").length == 1 && once.getLongArray("Volley").length == 2 && java.util.Arrays.equals(once.getLongArray("Held"), twice.getLongArray("Held")) && twice.getLongArray("Volley").length == 2, "both are saved: " + twice);
                TurretHubActionPacket.of(at, TurretHubActionPacket.MARK, a, false).apply(p);
                h.assertTrue(!x.hub.volleys(a) && x.hub.volleys(bare), "taken out again");
                x.hub.upgrades().setStackInSlot(TurretHubBlockEntity.VOLLEY, ItemStack.EMPTY);
                h.assertTrue(!x.hub.volleys(bare), "none joins without the upgrade");
                x.hub.fit(one(volley()));
                h.assertTrue(x.hub.volleys(bare), "the marks come back with it");
                h.destroyBlock(new BlockPos(17, 2, 7));
                h.destroyBlock(new BlockPos(10, 3, ROW));
                x.hub.look(h.getLevel());
                CompoundTag after = x.hub.saveWithoutMetadata();
                h.assertTrue(after.getLongArray("Volley").length == 0 && after.getLongArray("Held").length == 0, "a turret that has left its list takes its orders with it: " + after);
                clear(h);
            }).thenSucceed();
        });
    }

    /** From the moment it is loaded, before it has looked what it reaches. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public static void a_hold_stands_from_the_moment_the_hub_is_loaded(GameTestHelper h) {
        ServerPlayer p = player(h);
        TurretAiGameTests.run(h, () -> {
            Base x = Base.of(h, p);
            x.ready(h).thenExecute(() -> {
                open(h, p, x.hub);
                x.hold(x.a, true).apply(p);
                x.hub.load(x.hub.saveWithoutMetadata());
                h.assertTrue(x.hub.controls(x.a.getBlockPos()) == null && x.a.held() && !x.b.held(), "just loaded it commands nothing yet, and the hold stands");
                x.hub.energy().set(0);
            }).thenWaitUntil(() -> h.assertTrue(!x.hub.works(), "without charge")).thenExecute(() -> {
                x.hub.load(x.hub.saveWithoutMetadata());
                h.assertTrue(!x.a.held(), "one that was dark when it was saved holds nothing");
                clear(h);
            }).thenSucceed();
        });
    }
}
