package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.alarm.AlarmBeams;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock;
import com.mrgregles.bsp_weapons.alarm.AlarmBlock.Light;
import com.mrgregles.bsp_weapons.alarm.AlarmBlockEntity;
import com.mrgregles.bsp_weapons.alarm.Siren;
import com.mrgregles.bsp_weapons.alarm.AlarmMotion;
import com.mrgregles.bsp_weapons.alarm.FoldOutAlarmBlock;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.HiddenSideAskPacket;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.Disguising;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretCableBlock;
import com.mrgregles.bsp_weapons.turret.TurretHits;
import com.mrgregles.bsp_weapons.turret.TurretHubBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import com.mrgregles.bsp_weapons.alarm.AlarmMenu;
import com.mrgregles.bsp_weapons.alarm.AlarmView;
import com.mrgregles.bsp_weapons.network.AlarmActionPacket;
import com.mrgregles.bsp_weapons.network.AlarmViewPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The two alarms (D883 to D898): what sets them off, what they are joined to, redstone, charge, silencing, folding out and the disguise. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class AlarmGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "alarm";
    /** A turret's base, and an alarm five blocks east of it, with room for cable between. */
    private static final BlockPos BASE = new BlockPos(4, 2, 5), AT = new BlockPos(9, 2, 5);
    /** By when an alarm has seen what is there to see, and how long it stays set off, with as much to spare. */
    private static final int SEEN = 30, STAYS = 200;
    private static boolean pvp;

    @BeforeBatch(batch = BATCH)
    public static void a(ServerLevel level) {
        pvp = level.getServer().isPvpAllowed();
        level.getServer().setPvpAllowed(true);
    }

    @AfterBatch(batch = BATCH)
    public static void b(ServerLevel level) {
        level.getServer().setPvpAllowed(pvp);
    }

    // ---- what the tests are made of

    private static AlarmBlockEntity alarm(GameTestHelper h, Block block, BlockPos at, Direction facing, ServerPlayer owner) {
        h.setBlock(at, block.defaultBlockState().setValue(AlarmBlock.FACING, facing));
        AlarmBlockEntity be = (AlarmBlockEntity) h.getBlockEntity(at);
        be.own(owner);
        be.energy().set(10000);
        return be;
    }

    private static AlarmBlockEntity beacon(GameTestHelper h, BlockPos at, ServerPlayer owner) {
        return alarm(h, ModBlocks.ALARM_BEACON.get(), at, Direction.UP, owner);
    }

    private static AlarmBlockEntity fold(GameTestHelper h, BlockPos at, ServerPlayer owner) {
        return alarm(h, ModBlocks.FOLD_OUT_ALARM.get(), at, Direction.UP, owner);
    }

    private static void cable(GameTestHelper h, int from, int to, int z) {
        for (int x = from; x <= to; x++) TurretHubGameTests.cable(h, new BlockPos(x, 2, z));
    }

    private static TurretBaseBlockEntity turret(GameTestHelper h, BlockPos at, ServerPlayer owner) {
        return TurretAiGameTests.base(h, at, TurretAiGameTests.mantis(), owner);
    }

    private static ServerPlayer owner(GameTestHelper h) {
        return TurretAiGameTests.player(h, 2, 2, 12);
    }

    private static Light light(AlarmBlockEntity be) {
        return be.getBlockState().getValue(AlarmBlock.LIGHT);
    }

    private static boolean out(AlarmBlockEntity be) {
        return be.getBlockState().getValue(FoldOutAlarmBlock.OUT);
    }

    /** What a block on {@code side} of it is given. */
    private static int gives(AlarmBlockEntity be, Direction side) {
        return be.getLevel().getSignal(be.getBlockPos(), side.getOpposite());
    }

    private static void knock(GameTestHelper h, TurretBaseBlockEntity base) {
        TurretHits.shot(h.getLevel(), base.getBlockPos(), 0.001, Vec3.atCenterOf(base.getBlockPos()), new Vec3(0, -1, 0), null);
    }

    private static InteractionResult click(GameTestHelper h, ServerPlayer p, AlarmBlockEntity be, ItemStack held, boolean sneak) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        p.setShiftKeyDown(sneak);
        BlockPos at = be.getBlockPos();
        return h.getLevel().getBlockState(at).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false));
    }

    private static InteractionResult click(GameTestHelper h, ServerPlayer p, AlarmBlockEntity be) {
        return click(h, p, be, ItemStack.EMPTY, false);
    }

    private static void change(AlarmBlockEntity be, java.util.function.Consumer<CompoundTag> how) {
        CompoundTag tag = be.saveWithoutMetadata();
        how.accept(tag);
        be.load(tag);
    }

    // ---- what sets it off

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public void a_turret_that_finds_someone_sets_it_off_and_it_stops_ten_seconds_after(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            TurretAiGameTests.ai(h, BASE.below(), p);
            turret(h, BASE, p);
            AlarmBlockEntity be = beacon(h, AT, p);
            cable(h, 5, 8, 5);
            ServerPlayer[] r = new ServerPlayer[1];
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(be.turrets().size() == 1, "it is joined to the turret");
                h.assertTrue(light(be) == Light.WATCH, "nobody is there: it watches, not " + light(be));
                for (Direction d : Direction.values()) h.assertTrue(gives(be, d) == 0, "and gives no signal " + d);
                r[0] = TurretAiGameTests.raider(h, 12, 2, 9);
                r[0].getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                r[0].setHealth(1000);
            }).thenIdle(SEEN + 20).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND, "the turret found someone: it sounds, not " + light(be));
                for (Direction d : Direction.values()) h.assertTrue(gives(be, d) == (d == Direction.DOWN ? 0 : 15), "it gives a full signal on every side but its back: " + d + " " + gives(be, d));
                TurretAiGameTests.gone(r[0]);
            }).thenIdle(STAYS - 30).thenExecute(() -> h.assertTrue(light(be) == Light.SOUND, "it sounds on for ten seconds")).thenIdle(60).thenExecute(() -> {
                h.assertTrue(light(be) == Light.WATCH, "and then stops: " + light(be));
                h.assertTrue(gives(be, Direction.EAST) == 0, "with its signal");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_hit_on_a_turret_sets_it_off(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            TurretBaseBlockEntity base = turret(h, BASE, p);
            AlarmBlockEntity be = beacon(h, AT, p);
            cable(h, 5, 8, 5);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(light(be) == Light.WATCH, "it watches");
                knock(h, base);
            }).thenIdle(8).thenExecute(() -> h.assertTrue(light(be) == Light.SOUND, "a hit on the turret sets it off, with no AI block there")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_hidden_base_sets_it_off_as_it_opens_but_not_by_a_test_of_its_doors(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos at = new BlockPos(4, 2, 4);
            HiddenBaseGameTests.stand(h, HiddenBaseGameTests.large(), at, p);
            HiddenBaseBlockEntity base = (HiddenBaseBlockEntity) h.getBlockEntity(at);
            base.energy().set(100000);
            for (int i = 0; i < base.rounds().getSlots(); i++) base.rounds().setStackInSlot(i, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
            h.assertTrue(base.set(TurretAiGameTests.yoke(), p) == null, "the turret goes in");
            TurretAiGameTests.ai(h, new BlockPos(5, 1, 5), p);
            AlarmBlockEntity be = beacon(h, new BlockPos(10, 2, 5), p);
            cable(h, 7, 9, 5);
            ServerPlayer[] r = new ServerPlayer[1];
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(be.turrets().size() == 1, "it is joined to the hidden base");
                h.assertTrue(base.run(HiddenBaseBlockEntity.OP_TRY, p) == null, "its doors are tried");
            }).thenIdle(20).thenExecute(() -> {
                h.assertTrue(!base.shut(), "the doors are being tested");
                h.assertTrue(light(be) == Light.WATCH, "which sets nothing off");
            }).thenIdle(230).thenExecute(() -> {
                h.assertTrue(base.shut(), "they are shut again");
                r[0] = TurretAiGameTests.raider(h, 12, 2, 9);
                r[0].getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                r[0].setHealth(1000);
            }).thenIdle(20).thenExecute(() -> {
                h.assertTrue(!base.raised() && !base.shut(), "it is still on its way up: raised " + base.raised() + ", shut " + base.shut());
                h.assertTrue(light(be) == Light.SOUND, "and has set the alarm off");
                TurretAiGameTests.gone(r[0]);
            }).thenSucceed();
        });
    }

    // ---- what it is joined to

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void cable_joins_it_on_any_side_but_its_front_and_only_to_its_owners_side(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), other = TurretAiGameTests.player(h, 3, 2, 12);
            turret(h, BASE, p);
            AlarmBlockEntity joined = beacon(h, AT, p);
            cable(h, 5, 8, 5);
            // by its front alone
            turret(h, new BlockPos(4, 2, 8), p);
            AlarmBlockEntity front = alarm(h, ModBlocks.ALARM_BEACON.get(), new BlockPos(9, 2, 8), Direction.WEST, p);
            cable(h, 5, 8, 8);
            // right beside, without cable
            turret(h, new BlockPos(13, 2, 5), p);
            AlarmBlockEntity beside = beacon(h, new BlockPos(14, 2, 5), p);
            // another side's turret
            turret(h, new BlockPos(13, 2, 8), other);
            AlarmBlockEntity others = beacon(h, new BlockPos(16, 2, 8), p);
            cable(h, 14, 15, 8);
            // by the AI block of a base
            TurretAiGameTests.ai(h, new BlockPos(13, 1, 11), p);
            turret(h, new BlockPos(13, 2, 11), p);
            AlarmBlockEntity byAi = beacon(h, new BlockPos(16, 1, 11), p);
            for (int x = 14; x <= 15; x++) TurretHubGameTests.cable(h, new BlockPos(x, 1, 11));
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(h.getBlockState(new BlockPos(8, 2, 5)).getValue(TurretCableBlock.side(Direction.EAST)), "the cable turns to the alarm");
                h.assertTrue(!h.getBlockState(new BlockPos(8, 2, 8)).getValue(TurretCableBlock.side(Direction.EAST)), "but not to its front");
                h.assertTrue(joined.turrets().size() == 1, "cable at its side joins it");
                h.assertTrue(front.turrets().isEmpty(), "at its front it does not");
                h.assertTrue(beside.turrets().isEmpty(), "nor does standing beside a base");
                h.assertTrue(others.turrets().isEmpty(), "another side's turret is not joined");
                h.assertTrue(byAi.turrets().size() == 1, "cable to an AI block joins its turret: " + byAi.turrets().size());
                h.setBlock(new BlockPos(6, 2, 5), Blocks.AIR);
            }).thenIdle(SEEN).thenExecute(() -> h.assertTrue(joined.turrets().isEmpty(), "cut, the cable joins nothing")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_has_the_nearest_eight_by_cable(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            cable(h, 3, 17, 7);
            List<TurretBaseBlockEntity> all = new ArrayList<>();
            for (int x : new int[]{4, 7, 10, 13, 16}) for (int z : new int[]{6, 8}) all.add(turret(h, new BlockPos(x, 2, z), p));
            AlarmBlockEntity be = beacon(h, new BlockPos(2, 2, 7), p);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(be.turrets().size() == 8, "eight of ten: " + be.turrets().size());
                h.assertTrue(!be.turrets().contains(all.get(8)) && !be.turrets().contains(all.get(9)), "the two furthest are left out");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void a_hub_joins_it_to_all_its_turrets_by_cable_or_by_a_wireless_upgrade_in_both(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), other = TurretAiGameTests.player(h, 3, 2, 12);
            TurretHubBlockEntity hub = TurretHubGameTests.hub(h, TurretHubGameTests.HUB, p);
            TurretHubGameTests.row(h, 1, 9);
            TurretBaseBlockEntity base = turret(h, new BlockPos(9, 2, 7), p);
            turret(h, new BlockPos(6, 2, 7), p);
            AlarmBlockEntity wired = beacon(h, new BlockPos(1, 2, 7), p), air = beacon(h, new BlockPos(15, 2, 4), p), others = beacon(h, new BlockPos(15, 2, 6), other), without = beacon(h, new BlockPos(15, 2, 10), p);
            TurretAiBlockEntity far = TurretAiGameTests.ai(h, new BlockPos(12, 2, 2), p); // a turret no cable reaches
            TurretAiGameTests.base(h, new BlockPos(12, 3, 2), TurretAiGameTests.mantis(), p);
            far.fit(TurretHubGameTests.one(TurretHubGameTests.wireless()));
            h.startSequence().thenIdle(SEEN + 20).thenExecute(() -> {
                h.assertTrue(hub.turrets().size() == 2, "the Hub has two turrets");
                h.assertTrue(wired.turrets().size() == 2, "on its cable the alarm has them once each: " + wired.turrets().size());
                h.assertTrue(air.turrets().isEmpty(), "without cable it has none");
                click(h, p, air, TurretHubGameTests.one(TurretHubGameTests.wireless()), false);
                click(h, other, others, TurretHubGameTests.one(TurretHubGameTests.wireless()), false);
                h.assertTrue(air.wireless() && others.wireless() && p.getMainHandItem().isEmpty(), "the upgrade goes in");
            }).thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(air.turrets().isEmpty(), "the Hub has no Wireless Upgrade yet");
                hub.fit(TurretHubGameTests.one(TurretHubGameTests.wireless()));
            }).thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(air.turrets().size() == 3, "with one in both it has the Hub's turrets: " + air.turrets().size());
                h.assertTrue(wired.turrets().size() == 3, "and so has the one on the Hub's cable, with the turret no cable reaches: " + wired.turrets().size());
                h.assertTrue(without.turrets().isEmpty(), "one without an upgrade has none");
                h.assertTrue(others.turrets().isEmpty(), "another side's alarm has not");
                knock(h, base);
            }).thenIdle(8).thenExecute(() -> {
                h.assertTrue(light(air) == Light.SOUND && light(others) == Light.WATCH, "and goes off for them");
                hub.energy().set(0);
            }).thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(air.turrets().isEmpty(), "a Hub without power joins it to nothing");
                open(h, p, air);
                order(p, AlarmBlockEntity.UPGRADE);
                h.assertTrue(!air.wireless() && p.getInventory().contains(TurretHubGameTests.one(TurretHubGameTests.wireless())), "its screen takes the upgrade out");
                TurretHubGameTests.clear(h);
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_hub_further_than_its_reach_does_not_join_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            int was = WeaponsConfig.HUB_WIRELESS_REACH.get();
            TurretHubBlockEntity hub = TurretHubGameTests.hub(h, TurretHubGameTests.HUB, p);
            TurretHubGameTests.row(h, 4, 5);
            turret(h, new BlockPos(5, 2, 7), p);
            hub.fit(TurretHubGameTests.one(TurretHubGameTests.wireless()));
            AlarmBlockEntity air = beacon(h, new BlockPos(15, 2, 9), p);
            click(h, p, air, TurretHubGameTests.one(TurretHubGameTests.wireless()), false);
            h.startSequence().thenIdle(SEEN + 20).thenExecute(() -> {
                h.assertTrue(air.turrets().size() == 1, "it is in reach");
                WeaponsConfig.HUB_WIRELESS_REACH.set(11);
                boolean none = air.turrets().isEmpty();
                WeaponsConfig.HUB_WIRELESS_REACH.set(was);
                h.assertTrue(none, "twelve blocks off, a reach of eleven does not join it");
                TurretHubGameTests.clear(h);
            }).thenSucceed();
        });
    }

    // ---- redstone

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 700)
    public void redstone_at_its_back_sets_it_off_for_as_long_as_it_is_there(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            AlarmBlockEntity be = beacon(h, AT, owner(h));
            h.setBlock(AT.east(), Blocks.REDSTONE_BLOCK);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(light(be) == Light.WATCH, "at its side it does nothing");
                h.setBlock(AT.east(), Blocks.AIR);
                h.setBlock(AT.below(), Blocks.REDSTONE_BLOCK);
                h.assertTrue(light(be) == Light.SOUND, "at its back it sets it off at once");
            }).thenIdle(STAYS).thenExecute(() -> be.energy().set(10000)).thenIdle(60).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND, "and keeps it so");
                be.energy().set(10000); // a full store lasts twelve seconds of sounding
                h.setBlock(AT.below(), Blocks.STONE);
            }).thenIdle(STAYS - 20).thenExecute(() -> h.assertTrue(light(be) == Light.SOUND, "ten seconds on")).thenIdle(40)
                    .thenExecute(() -> h.assertTrue(light(be) == Light.WATCH, "it stops: " + light(be))).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void its_own_signal_led_round_to_its_back_does_not_hold_it_on(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            BlockPos up = AT.above();
            h.setBlock(AT, Blocks.STONE);
            h.setBlock(AT.east(), Blocks.STONE);
            AlarmBlockEntity be = beacon(h, up, p);
            h.setBlock(up.east(), Blocks.REDSTONE_WIRE);
            for (BlockPos at : new BlockPos[]{new BlockPos(11, 2, 5), new BlockPos(11, 2, 6), new BlockPos(11, 2, 7), new BlockPos(10, 2, 7), new BlockPos(9, 2, 7)}) h.setBlock(at, Blocks.REDSTONE_WIRE);
            h.setBlock(AT.south(), Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.SOUTH));
            TurretBaseBlockEntity base = turret(h, new BlockPos(4, 3, 5), p);
            for (int x = 5; x <= 8; x++) TurretHubGameTests.cable(h, new BlockPos(x, 3, 5));
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(light(be) == Light.WATCH, "it watches");
                knock(h, base);
            }).thenIdle(20).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND, "it is set off");
                h.assertTrue(h.getLevel().hasSignal(h.absolutePos(AT), Direction.DOWN), "and its own signal is at its back");
            }).thenIdle(STAYS + 10).thenExecute(() -> h.assertTrue(light(be) == Light.WATCH, "it stops all the same")).thenIdle(80)
                    .thenExecute(() -> h.assertTrue(light(be) == Light.WATCH, "and is not set off by what is left of it")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void redstone_that_came_while_it_sounded_counts_once_its_own_signal_is_gone(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            TurretBaseBlockEntity base = turret(h, BASE, p);
            AlarmBlockEntity be = beacon(h, AT, p);
            cable(h, 5, 8, 5);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> knock(h, base)).thenIdle(20).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND, "it is set off");
                h.setBlock(AT.below(), Blocks.REDSTONE_BLOCK);
            }).thenIdle(STAYS).thenExecute(() -> h.assertTrue(light(be) == Light.WATCH, "it stops: that may have been its own signal")).thenIdle(60)
                    .thenExecute(() -> h.assertTrue(light(be) == Light.SOUND, "still there two seconds later, it was not")).thenSucceed();
        });
    }

    // ---- a click

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void its_own_side_silences_it_and_the_signal_with_it_while_its_light_goes_on(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), other = TurretAiGameTests.player(h, 3, 2, 12);
            AlarmBlockEntity be = fold(h, AT, p);
            h.setBlock(AT.below(), Blocks.REDSTONE_BLOCK);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND && out(be), "it sounds, folded out");
                click(h, other, be);
                h.assertTrue(light(be) == Light.SOUND, "a stranger's click does nothing");
                click(h, p, be);
                h.assertTrue(light(be) == Light.SILENT && out(be), "its owner's silences it, and it stays out");
                h.assertTrue(gives(be, Direction.EAST) == 0, "without its signal");
            }).thenIdle(40).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SILENT, "it stays silenced");
                int left = be.saveWithoutMetadata().getInt("Silence"), all = WeaponsConfig.ALARM_SILENCE.get() * 20;
                h.assertTrue(all == 6000 && left <= all - 40 && left > all - 60, "for five minutes: " + left);
                AlarmMenu m = open(h, p, be);
                h.assertTrue(light(be) == Light.SILENT, "a second click opens its screen and changes nothing");
                h.assertTrue(m.view().silenced() > 295 && m.view().silenced() <= 300, "which counts the time: " + m.view().silenced());
                order(p, AlarmBlockEntity.HEAR);
                h.assertTrue(light(be) == Light.SOUND && gives(be, Direction.EAST) == 15, "there it is heard again, with its signal");
                p.containerMenu = p.inventoryMenu;
                open(h, p, be);
                h.assertTrue(light(be) == Light.SOUND, "sneaking opens the screen of one that sounds, and silences nothing");
                order(p, AlarmBlockEntity.SILENCE);
                h.assertTrue(light(be) == Light.SILENT, "and silenced");
                change(be, tag -> tag.putInt("Silence", 10));
            }).thenIdle(20).thenExecute(() -> h.assertTrue(light(be) == Light.SOUND, "when its time is over it is heard again")).thenSucceed();
        });
    }

    // ---- charge, an EMP, being mined

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void it_draws_two_a_tick_watching_and_forty_sounding_and_does_nothing_without(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            AlarmBlockEntity be = fold(h, AT, owner(h));
            int[] had = new int[1];
            h.startSequence().thenIdle(SEEN).thenExecute(() -> had[0] = be.energy().getEnergyStored()).thenIdle(100).thenExecute(() -> {
                h.assertTrue(had[0] - be.energy().getEnergyStored() == 200, "two a tick: " + (had[0] - be.energy().getEnergyStored()));
                h.setBlock(AT.below(), Blocks.REDSTONE_BLOCK);
            }).thenIdle(10).thenExecute(() -> had[0] = be.energy().getEnergyStored()).thenIdle(100).thenExecute(() -> {
                h.assertTrue(had[0] - be.energy().getEnergyStored() == 4000, "forty a tick: " + (had[0] - be.energy().getEnergyStored()));
                be.energy().set(150);
            }).thenIdle(10).thenExecute(() -> {
                h.assertTrue(light(be) == Light.OFF && gives(be, Direction.EAST) == 0, "without enough it is dark and gives no signal: " + light(be));
                h.assertTrue(out(be), "and stays as far out as it was");
                be.energy().set(1000);
            }).thenIdle(10).thenExecute(() -> {
                h.assertTrue(light(be) == Light.OFF, "a little charge does not have it stutter");
                be.energy().set(5000);
            }).thenIdle(10).thenExecute(() -> h.assertTrue(light(be) == Light.SOUND, "with enough it comes back")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void an_emp_stops_it_at_once(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            AlarmBlockEntity be = beacon(h, AT, owner(h));
            h.setBlock(AT.below(), Blocks.REDSTONE_BLOCK);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND, "it sounds");
                h.assertTrue(com.mrgregles.bsp_weapons.machine.EmpMachines.isMachine(be), "an EMP counts it as a machine");
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 60);
                h.assertTrue(light(be) == Light.OFF && gives(be, Direction.EAST) == 0, "stopped, it is dark and gives no signal at once");
            }).thenIdle(40).thenExecute(() -> h.assertTrue(light(be) == Light.OFF, "for as long as it is stopped")).thenIdle(40)
                    .thenExecute(() -> h.assertTrue(light(be) == Light.SOUND, "and then goes on")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void anyone_can_mine_it_and_it_drops_with_its_upgrade(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), other = TurretAiGameTests.player(h, 9, 2, 7);
            turret(h, BASE, p);
            cable(h, 5, 8, 5);
            for (AlarmBlockEntity be : List.of(beacon(h, AT, p), fold(h, AT.east(3), p))) {
                click(h, p, be, TurretHubGameTests.one(TurretHubGameTests.wireless()), false);
                other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
                BlockPos at = be.getBlockPos();
                BlockState state = be.getBlockState();
                h.assertTrue(state.getDestroyProgress(other, h.getLevel(), at) > 0, "a stranger's pickaxe gets on with it");
                h.assertTrue(other.gameMode.destroyBlock(at) && h.getLevel().getBlockState(at).isAir(), "and mines it");
                List<ItemEntity> drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1));
                h.assertTrue(drops.stream().filter(e -> e.getItem().is(state.getBlock().asItem())).mapToInt(e -> e.getItem().getCount()).sum() == 1
                        && drops.stream().filter(e -> e.getItem().is(TurretHubGameTests.wireless())).mapToInt(e -> e.getItem().getCount()).sum() == 1, "it drops once, and its upgrade once");
                drops.forEach(e -> e.discard());
            }
            h.succeed();
        });
    }

    // ---- folding out, and the disguise

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public void a_block_before_it_keeps_it_shut_while_it_sounds(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            AlarmBlockEntity be = fold(h, AT, owner(h));
            h.setBlock(AT.above(), Blocks.STONE);
            h.setBlock(AT.below(), Blocks.REDSTONE_BLOCK);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND && gives(be, Direction.EAST) == 15, "covered, it sounds and gives its signal");
                h.assertTrue(!out(be), "but stays shut");
                h.setBlock(AT.above(), Blocks.AIR);
            }).thenIdle(10).thenExecute(() -> {
                h.assertTrue(out(be), "uncovered, it folds out");
                h.setBlock(AT.above(), Blocks.STONE);
            }).thenIdle(10).thenExecute(() -> {
                h.assertTrue(!out(be), "and in again for a block set before it");
                h.setBlock(AT.above(), Blocks.AIR);
                h.setBlock(AT.below(), Blocks.STONE);
                be.energy().set(10000);
            }).thenIdle(STAYS + 20).thenExecute(() -> h.assertTrue(light(be) == Light.WATCH && !out(be), "quiet again, it is shut: " + light(be) + ", out " + out(be))).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_full_block_disguises_it_and_a_stranger_finds_that_block(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerLevel level = h.getLevel();
            ServerPlayer p = owner(h), other = TurretAiGameTests.player(h, 9, 2, 7);
            AlarmBlockEntity be = fold(h, AT, p);
            BlockPos at = be.getBlockPos();
            p.setPos(Vec3.atCenterOf(at.south(3)));
            h.assertTrue(click(h, other, be, new ItemStack(Items.GRASS_BLOCK), false) == InteractionResult.PASS && be.disguise().whole() == null, "a stranger disguises nothing");
            h.assertTrue(click(h, p, be, new ItemStack(Items.TORCH), false) == InteractionResult.PASS && be.disguise().whole() == null, "a torch is no disguise");
            ItemStack grass = new ItemStack(Items.GRASS_BLOCK);
            h.assertTrue(click(h, p, be, grass, false).consumesAction() && grass.getCount() == 1, "its owner's block is taken for its look and not used up");
            BlockState state = be.getBlockState();
            for (Direction d : Direction.values()) {
                h.assertTrue(be.disguise().face(d) != null && be.disguise().face(d).is(Blocks.GRASS_BLOCK), "every face wears it: " + d);
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(at), d, at, false);
                h.assertTrue(Disguising.passesFor(level, at, d, other).is(Blocks.GRASS_BLOCK) && state.getCloneItemStack(hit, level, at, other).is(Items.GRASS_BLOCK), "a stranger is told grass");
                h.assertTrue(Disguising.passesFor(level, at, d, p) == null && state.getCloneItemStack(hit, level, at, p).is(ModItems.FOLD_OUT_ALARM.get()), "its owner what it is");
            }
            h.assertTrue(click(h, other, be) == InteractionResult.PASS, "a stranger's click passes over it, as over grass");
            h.assertTrue(HiddenSideAskPacket.answer(p, at) && !HiddenSideAskPacket.answer(other, at), "a game that asks is told only whether it is its player's side's");
            h.assertTrue(state.getSoundType(level, at, other) == SoundType.GRASS && state.getMapColor(level, at) == Blocks.GRASS_BLOCK.defaultMapColor(), "it sounds like grass, on a map too it is grass");
            h.assertTrue(!state.canRedstoneConnectTo(level, at, Direction.NORTH), "dust does not turn to it");
            CompoundTag told = be.getUpdateTag();
            h.assertTrue(told.getAllKeys().equals(java.util.Set.of("Disguise")), "nobody's game is told more than its look: " + told.getAllKeys());
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_is_saved_with_all_it_knows(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            AlarmBlockEntity be = fold(h, AT, p), copy = fold(h, AT.east(2), TurretAiGameTests.player(h, 3, 2, 12));
            click(h, p, be, new ItemStack(Items.STONE), false);
            click(h, p, be, TurretHubGameTests.one(TurretHubGameTests.wireless()), false);
            change(be, tag -> {
                tag.putInt("Trouble", 150);
                tag.putInt("Silence", 900);
            });
            CompoundTag was = be.saveWithoutMetadata();
            copy.load(was);
            h.assertTrue(copy.saveWithoutMetadata().equals(was), "what is saved is loaded: " + was + " / " + copy.saveWithoutMetadata());
            h.assertTrue(p.getUUID().equals(copy.owner()) && copy.wireless() && copy.disguise().whole().is(Blocks.STONE), "its owner, its upgrade and its look");
            change(copy, tag -> {
                tag.putInt("Trouble", 1_000_000);
                tag.putInt("Silence", 100_000_000);
            });
            CompoundTag cut = copy.saveWithoutMetadata();
            h.assertTrue(cut.getInt("Trouble") == STAYS && cut.getInt("Silence") == 6000, "no more than a full time of either");
            h.succeed();
        });
    }

    // ---- placing and making

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void either_is_placed_on_any_side_and_made_as_agreed(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            ServerLevel level = h.getLevel();
            for (Block block : new Block[]{ModBlocks.ALARM_BEACON.get(), ModBlocks.FOLD_OUT_ALARM.get()}) for (Direction face : Direction.values()) {
                h.setBlock(AT.above(3), Blocks.STONE);
                BlockPos on = h.absolutePos(AT.above(3)), at = on.relative(face);
                ItemStack held = new ItemStack(block);
                p.setItemInHand(InteractionHand.MAIN_HAND, held);
                held.useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).relative(face, 0.5), face, on, false)));
                h.assertTrue(level.getBlockState(at).is(block) && level.getBlockState(at).getValue(AlarmBlock.FACING) == face, "it is set on the side that was clicked: " + face);
                h.assertTrue(level.getBlockEntity(at) instanceof AlarmBlockEntity be && p.getUUID().equals(be.owner()), "and is whose who placed it");
                level.removeBlock(at, false);
            }
            for (String name : new String[]{"alarm_beacon", "fold_out_alarm"}) {
                var recipe = level.getRecipeManager().byKey(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, name)).orElse(null);
                h.assertTrue(recipe != null, "there is a recipe for " + name);
                int plates = 0, motors = 0, all = 0;
                for (var in : recipe.getIngredients()) {
                    if (in.isEmpty()) continue;
                    all++;
                    if (in.test(new ItemStack(ModItems.ALARM_BEACON.get()))) h.assertTrue(name.equals("fold_out_alarm"), "a Fold-out Alarm is made from a Beacon");
                    for (ItemStack s : in.getItems()) {
                        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
                        if (id.equals("turret_plate")) plates++;
                        if (id.equals("servo_motor")) motors++;
                    }
                }
                h.assertTrue(plates == 4 && motors == (name.equals("alarm_beacon") ? 1 : 2) && all == (name.equals("alarm_beacon") ? 9 : 7), name + ": " + plates + " plates, " + motors + " motors, " + all + " in all");
            }
            h.succeed();
        });
    }

    // ---- how it moves and sounds

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_plates_fall_open_and_then_its_lamp_climbs_in_two_pulls(GameTestHelper h) {
        h.assertTrue(AlarmMotion.plates(0) == 0 && AlarmMotion.lamp(0) == AlarmMotion.LOW, "shut, all lies as it does");
        h.assertTrue(Math.abs(AlarmMotion.plates(1) - AlarmMotion.SWING) < 1e-6 && Math.abs(AlarmMotion.lamp(1) - AlarmMotion.LOW - AlarmMotion.CLIMB) < 1e-6, "out, all has come");
        double up = AlarmMotion.LOW;
        for (int i = 0; i <= 1000; i++) {
            double out = i / 1000.0, now = AlarmMotion.lamp(out), swung = AlarmMotion.plates(out);
            h.assertTrue(now >= up, "the lamp never goes back as it comes out, at " + out);
            h.assertTrue(swung <= AlarmMotion.SWING + 1e-9, "no plate goes through its stop, at " + out);
            h.assertTrue(now == AlarmMotion.LOW || swung > AlarmMotion.SWING * 0.9, "the lamp climbs only once the plates are out of its way, at " + out);
            up = now;
        }
        double out = 0;
        int ticks = 0;
        for (; out < 1; ticks++) out = AlarmMotion.step(out, true);
        h.assertTrue(ticks == 18 || ticks == 19, "out in nine tenths of a second: " + ticks);
        for (ticks = 0; out > 0; ticks++) out = AlarmMotion.step(out, false);
        h.assertTrue(ticks == 28 || ticks == 29, "in in a second and four tenths: " + ticks);
        double speed = 0;
        for (int i = 0; i < 40; i++) speed = AlarmMotion.speed(speed, Light.SOUND, 1);
        h.assertTrue(speed == AlarmMotion.QUICK, "it turns quickly as it sounds");
        for (int i = 0; i < 40; i++) speed = AlarmMotion.speed(speed, Light.SILENT, 1);
        h.assertTrue(speed == AlarmMotion.SLOW, "slowly while it is silenced");
        h.assertTrue(AlarmMotion.speed(0, Light.SOUND, 0.5) == 0, "and not before it is out");
        for (int i = 0; i < 40; i++) speed = AlarmMotion.speed(speed, Light.WATCH, 1);
        h.assertTrue(speed == 0, "quiet, it stands");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_client_has_it_come_out_step_by_step_and_stand_without_power(GameTestHelper h) {
        ServerPlayer p = owner(h);
        AlarmBlockEntity be = fold(h, AT, p); // its own clock on a client goes by its state alone, so it is wound here by hand
        BlockState shut = be.getBlockState().setValue(AlarmBlock.LIGHT, Light.WATCH).setValue(FoldOutAlarmBlock.OUT, false), out = shut.setValue(AlarmBlock.LIGHT, Light.SOUND).setValue(FoldOutAlarmBlock.OUT, true);
        AlarmBlockEntity seen = new AlarmBlockEntity(be.getBlockPos(), shut);
        seen.clientTick();
        h.assertTrue(seen.out(1) == 0 && seen.gap() == null, "come upon shut, it is shut");
        seen.setBlockState(out);
        h.assertTrue(seen.gap() == Direction.UP && seen.out(1) == 0, "set off, its front is left to what moves, which starts from shut");
        for (int i = 0; i < 9; i++) seen.clientTick();
        double half = seen.out(1);
        h.assertTrue(half > 0.4 && half < 0.6 && seen.out(0) < half, "half a time later it is half out: " + half);
        seen.setBlockState(out.setValue(AlarmBlock.LIGHT, Light.OFF));
        for (int i = 0; i < 9; i++) seen.clientTick();
        h.assertTrue(seen.out(0) == half && seen.out(1) == half && seen.angle(0) == seen.angle(1), "without power it stands as it is");
        seen.setBlockState(out);
        for (int i = 0; i < 40; i++) seen.clientTick();
        h.assertTrue(seen.out(1) == 1 && seen.angle(1) > seen.angle(0), "then comes all the way, and turns");
        seen.setBlockState(out.setValue(AlarmBlock.LIGHT, Light.OFF));
        seen.clientTick();
        h.assertTrue(seen.angle(1) == seen.angle(0), "its lamp stops with its power");
        seen.setBlockState(shut);
        for (int i = 0; i < 9; i++) seen.clientTick();
        h.assertTrue(seen.gap() == Direction.UP && seen.out(1) > 0, "going in, its front is not the wall's yet");
        for (int i = 0; i < 30; i++) seen.clientTick();
        h.assertTrue(seen.gap() == null && seen.out(1) == 0, "in, it is");
        AlarmBlockEntity late = new AlarmBlockEntity(be.getBlockPos(), out);
        late.clientTick();
        h.assertTrue(late.out(0) == 1 && late.out(1) == 1, "one come upon while it is out does not come out again");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void each_siren_keeps_its_time_and_is_heard_within_thirty_two_blocks(GameTestHelper h) {
        int[] struck = new int[4];
        float low = 9, high = 0, was = Siren.WAIL.pitch(-1);
        for (long t = 0; t < 1320; t++) {
            for (Siren s : Siren.values()) {
                if (s.strikes(t)) struck[s.ordinal()]++;
                h.assertTrue(s.pitch(t) >= 0.5f && s.pitch(t) <= 2, "the game plays no pitch beyond these: " + s + " " + s.pitch(t));
            }
            float now = Siren.WAIL.pitch(t);
            h.assertTrue(Math.abs(now - was) < 0.05f, "the Wail glides: " + was + " to " + now);
            was = now;
            low = Math.min(low, now);
            high = Math.max(high, now);
        }
        h.assertTrue(high / low > 1.8f && Siren.WAIL.held() && struck[0] == 0, "it climbs near an octave, and is one sound: " + low + " to " + high);
        h.assertTrue(struck[1] == 120 && struck[2] == 132 && struck[3] == 220, "the others are struck in time: " + java.util.Arrays.toString(struck));
        h.assertTrue(Siren.TWO_TONE.pitch(0) > Siren.TWO_TONE.pitch(10) && Siren.TWO_TONE.pitch(0) == Siren.TWO_TONE.pitch(20), "high, low, high");
        try (var in = AlarmGameTests.class.getResourceAsStream("/assets/bsp_weapons/sounds.json")) {
            var all = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (Siren s : Siren.values()) {
                var sound = all.getAsJsonObject(s.sound.getId().getPath()).getAsJsonArray("sounds").get(0).getAsJsonObject();
                h.assertTrue(sound.get("attenuation_distance").getAsDouble() == Siren.HEARD, s + " fades to nothing by 32 blocks");
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void which_siren_it_sounds_is_kept_and_told(GameTestHelper h) {
        AlarmBlockEntity be = beacon(h, AT, owner(h));
        h.assertTrue(be.siren() == Siren.WAIL && be.getUpdateTag().isEmpty(), "it wails unless told otherwise");
        be.siren(Siren.BELL);
        AlarmBlockEntity again = new AlarmBlockEntity(be.getBlockPos(), be.getBlockState()), seen = new AlarmBlockEntity(be.getBlockPos(), be.getBlockState());
        again.load(be.saveWithoutMetadata());
        seen.handleUpdateTag(be.getUpdateTag());
        h.assertTrue(again.siren() == Siren.BELL, "it is saved");
        h.assertTrue(seen.siren() == Siren.BELL, "and told to who is near");
        CompoundTag odd = new CompoundTag();
        odd.putInt("Siren", -7);
        seen.handleUpdateTag(odd);
        h.assertTrue(seen.siren() == Siren.of(-7), "a number that is none of them is one of them all the same");
        h.succeed();
    }

    // ---- its screen

    /** Its owner's side opens its screen with an empty hand, sneaking if it sounds. */
    private static AlarmMenu open(GameTestHelper h, ServerPlayer p, AlarmBlockEntity be) {
        near(p, be);
        click(h, p, be, ItemStack.EMPTY, true);
        h.assertTrue(p.containerMenu instanceof AlarmMenu m && m.alarm() == be, "its screen opens");
        return (AlarmMenu) p.containerMenu;
    }

    private static void near(ServerPlayer p, AlarmBlockEntity be) {
        p.moveTo(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY(), be.getBlockPos().getZ() + 3.5);
    }

    private static Component order(ServerPlayer p, int order) {
        return new AlarmActionPacket(p.containerMenu.containerId, order).apply(p);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void its_screen_opens_for_its_own_side_alone(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), other = TurretAiGameTests.player(h, 3, 2, 12);
            AlarmBlockEntity be = beacon(h, AT, p), worn = fold(h, new BlockPos(6, 2, 9), p);
            worn.disguise().set(Direction.UP, Blocks.STONE.defaultBlockState());
            click(h, other, be);
            h.assertTrue(!(other.containerMenu instanceof AlarmMenu), "not for another side");
            h.assertTrue(click(h, other, worn) == InteractionResult.PASS && !(other.containerMenu instanceof AlarmMenu), "nor does a disguised one say there is one");
            near(p, be);
            near(other, be);
            click(h, p, be);
            h.assertTrue(p.containerMenu instanceof AlarmMenu m && m.alarm() == be && m.pos().equals(be.getBlockPos()), "a click of its owner opens it while it is quiet");
            AlarmMenu mine = (AlarmMenu) p.containerMenu;
            h.assertTrue(mine.stillValid(p) && !mine.stillValid(other), "and holds for its owner alone");
            p.moveTo(be.getBlockPos().getX() + 9, p.getY(), p.getZ());
            h.assertTrue(!mine.stillValid(p), "and only from near");
            click(h, p, worn);
            h.assertTrue(p.containerMenu instanceof AlarmMenu m && m.alarm() == worn, "a disguised one opens it for its owner");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void its_screen_gives_the_orders_and_only_from_there(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 3, 2, 12);
            AlarmBlockEntity be = fold(h, AT, p);
            for (Direction d : Direction.values()) be.disguise().set(d, Blocks.STONE.defaultBlockState());
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                order(p, AlarmBlockEntity.SIREN + 1);
                h.assertTrue(be.siren() == Siren.WAIL, "no order without its screen");
                near(foe, be);
                foe.containerMenu = new AlarmMenu(7, be, foe);
                for (int o : new int[]{AlarmBlockEntity.SIREN + 1, AlarmBlockEntity.TEST, AlarmBlockEntity.BARE}) order(foe, o);
                h.assertTrue(be.siren() == Siren.WAIL && light(be) == Light.WATCH && be.disguise().whole() != null, "none from another side");
                open(h, p, be);
                new AlarmActionPacket(p.containerMenu.containerId + 1, AlarmBlockEntity.SIREN + 1).apply(p);
                h.assertTrue(be.siren() == Siren.WAIL, "none for a screen that is closed already");
                for (Siren s : Siren.values()) {
                    order(p, AlarmBlockEntity.SIREN + s.ordinal());
                    h.assertTrue(be.siren() == s, "it takes the siren that is picked: " + s);
                }
                for (int o : new int[]{-1, 5, 7, AlarmBlockEntity.SIREN + 4, 127}) h.assertTrue(order(p, o) == null && be.siren() == Siren.BELL, "an order there is none of does nothing: " + o);
                h.assertTrue(order(p, AlarmBlockEntity.SILENCE) == null && be.saveWithoutMetadata().getInt("Silence") == 0, "a quiet one cannot be silenced beforehand");
                p.moveTo(p.getX(), p.getY(), p.getZ() + 9);
                order(p, AlarmBlockEntity.BARE);
                h.assertTrue(be.disguise().whole() != null, "none from too far off");
                near(p, be);
                order(p, AlarmBlockEntity.BARE);
                h.assertTrue(be.disguise().whole() == null && be.disguise().face(Direction.UP) == null, "its look comes off");
                p.getInventory().clearContent();
                h.assertTrue(order(p, AlarmBlockEntity.UPGRADE) != null && !be.wireless(), "no upgrade from nowhere");
                p.getInventory().setItem(20, TurretHubGameTests.one(TurretHubGameTests.wireless()));
                order(p, AlarmBlockEntity.UPGRADE);
                h.assertTrue(be.wireless() && p.getInventory().getItem(20).isEmpty(), "one from the pack goes in");
                order(p, AlarmBlockEntity.UPGRADE);
                h.assertTrue(!be.wireless() && p.getInventory().countItem(TurretHubGameTests.wireless()) == 1, "and comes out, once");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void a_test_sounds_for_three_seconds_with_its_signal(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            AlarmBlockEntity be = fold(h, AT, p);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                open(h, p, be);
                order(p, AlarmBlockEntity.TEST);
                h.assertTrue(light(be) == Light.SOUND && out(be) && gives(be, Direction.EAST) == 15, "it sounds, folds out and gives its signal");
                h.assertTrue(be.view().cause() == AlarmView.Cause.TEST, "and says that it is a test");
            }).thenIdle(50).thenExecute(() -> {
                h.assertTrue(light(be) == Light.SOUND, "it sounds on");
                order(p, AlarmBlockEntity.TEST);
            }).thenIdle(25).thenExecute(() -> {
                h.assertTrue(light(be) == Light.WATCH && gives(be, Direction.EAST) == 0, "for three seconds, and a second click makes it no longer");
                be.energy().set(0);
            }).thenIdle(12).thenExecute(() -> {
                order(p, AlarmBlockEntity.TEST);
                h.assertTrue(light(be) == Light.OFF && be.saveWithoutMetadata().getInt("Trouble") == 0, "without power there is none");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void its_screen_tells_what_set_it_off(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            TurretBaseBlockEntity gate = turret(h, BASE, p), roof = turret(h, new BlockPos(6, 2, 7), p);
            gate.name("GATE");
            AlarmBlockEntity be = fold(h, AT, p);
            cable(h, 5, 8, 5);
            TurretHubGameTests.cable(h, new BlockPos(6, 2, 6));
            List<AlarmView> told = new ArrayList<>();
            var was = AlarmViewPacket.SENT;
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                AlarmView v = open(h, p, be).view();
                h.assertTrue(v.rows().size() == 2 && v.more() == 0 && v.rows().stream().noneMatch(AlarmView.Row::hot), "both turrets, and neither of them trouble");
                h.assertTrue(v.cause() == AlarmView.Cause.NONE && v.works() && !v.stopped() && !v.wireless() && !v.covered() && v.silenced() == 0 && v.capacity() == be.energy().getMaxEnergyStored(), "all quiet: " + v);
                h.assertTrue(v.rows().stream().anyMatch(r -> r.name().equals("GATE") && ItemStack.isSameItemSameTags(r.turret(), gate.turret())), "by name, and as it was built");
                AlarmViewPacket.SENT = (to, packet) -> {
                    if (to == p && packet.window() == p.containerMenu.containerId) told.add(packet.view());
                    was.accept(to, packet);
                };
                knock(h, gate);
            }).thenIdle(12).thenExecute(() -> {
                p.containerMenu.broadcastChanges();
                for (int i = 0; i < 6; i++) p.containerMenu.broadcastChanges();
                AlarmViewPacket.SENT = was;
                h.assertTrue(!told.isEmpty(), "whoever has it open is told");
                AlarmView v = told.get(told.size() - 1);
                h.assertTrue(v.cause() == AlarmView.Cause.HIT && v.by().equals("GATE"), "GATE was hit: " + v.cause() + " " + v.by());
                for (AlarmView.Row r : v.rows()) h.assertTrue(r.hot() == r.name().equals("GATE"), "its line alone is hot");
            }).thenIdle(STAYS + 80).thenExecute(() -> {
                AlarmView v = be.view();
                h.assertTrue(v.cause() == AlarmView.Cause.NONE && v.by().isEmpty() && v.rows().stream().noneMatch(AlarmView.Row::hot), "when it stops nothing is hot");
                h.setBlock(AT.above(), Blocks.STONE);
                h.setBlock(AT.below(), Blocks.REDSTONE_BLOCK);
            }).thenIdle(12).thenExecute(() -> {
                AlarmView v = be.view();
                h.assertTrue(v.cause() == AlarmView.Cause.REDSTONE && v.redstone() && v.by().isEmpty() && v.rows().stream().noneMatch(AlarmView.Row::hot), "redstone did it: " + v);
                h.assertTrue(v.covered(), "and a block before it keeps it shut");
            }).thenSucceed();
        });
    }

    /** Its light stops at the first block that lets none by, whichever side it faces, and what is drawn of it reaches no further. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void its_light_stops_at_a_wall(GameTestHelper h) {
        BlockPos at = h.absolutePos(new BlockPos(7, 4, 7));
        ServerLevel level = h.getLevel();
        for (Direction facing : Direction.values()) {
            org.joml.Vector3f up = AlarmBlock.turned(facing).transformDirection(new org.joml.Vector3f(0, 1, 0));
            h.assertTrue(up.distance(facing.step()) < 1e-4, facing + " is the side it faces: " + up);
            org.joml.Vector3f v = AlarmBlock.turned(facing).transformDirection(new org.joml.Vector3f(1, 0, 0));
            Direction way = Direction.getNearest(v.x, v.y, v.z);
            BlockPos wall = at.relative(way, 2);
            AlarmBeams beams = new AlarmBeams();
            level.setBlock(at, Blocks.STONE.defaultBlockState(), 2);
            for (Block block : new Block[]{Blocks.GLASS, Blocks.STONE}) {
                level.setBlock(wall, block.defaultBlockState(), 2);
                beams.forget();
                beams.look(level, at, AlarmBlock.turned(facing), 0);
                boolean stone = block == Blocks.STONE;
                h.assertTrue(Math.abs(beams.far(0) - (stone ? 1.5 : AlarmBeams.REACH)) < 0.01, facing + ", " + block + ": " + beams.far(0));
                h.assertTrue(Math.abs(beams.far(Math.PI) - AlarmBeams.REACH) < 0.01, facing + ": nothing on its other side: " + beams.far(Math.PI));
            }
            level.setBlock(wall, Blocks.AIR.defaultBlockState(), 2);
            for (int i = 0; i < 8; i++) beams.look(level, at, AlarmBlock.turned(facing), 0);
            h.assertTrue(Math.abs(beams.far(0) - AlarmBeams.REACH) < 0.01, facing + ": the wall is gone within eight ticks: " + beams.far(0));
            for (Direction side : Direction.values()) if (side.getAxis() != facing.getAxis()) level.setBlock(at.relative(side), Blocks.STONE.defaultBlockState(), 2);
            beams.forget();
            beams.look(level, at, AlarmBlock.turned(facing), 0);
            AABB drawn = beams.with(at, facing, false);
            h.assertTrue(new AABB(at).inflate(0.8).contains(drawn.minX, drawn.minY, drawn.minZ) && drawn.maxX <= at.getX() + 1.8 && drawn.maxY <= at.getY() + 1.8 && drawn.maxZ <= at.getZ() + 1.8, facing + ": walled in, little more than its block is drawn: " + drawn);
            beams.forget();
            h.assertTrue(beams.with(at, facing, false).equals(new AABB(at)), "dark, its block alone");
            for (Direction side : Direction.values()) level.setBlock(at.relative(side), Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void its_screen_still_says_why_after_it_was_saved_and_loaded(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            TurretBaseBlockEntity base = turret(h, BASE, p);
            base.name("GATE");
            AlarmBlockEntity be = beacon(h, AT, p);
            cable(h, 5, 8, 5);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> knock(h, base)).thenIdle(20).thenExecute(() -> {
                h.assertTrue(be.view().cause() == AlarmView.Cause.HIT && be.view().by().equals("GATE"), "hit: " + be.view());
                change(be, tag -> { });
            }).thenIdle(8).thenExecute(() -> {
                AlarmView v = be.view();
                h.assertTrue(light(be) == Light.SOUND && v.cause() == AlarmView.Cause.HIT && v.by().equals("GATE") && v.rows().get(0).hot(), "it sounds on and its screen says why: " + v);
                change(be, tag -> tag.putInt("Cause", 99));
                h.assertTrue(be.view().cause() == AlarmView.Cause.NONE, "what is no cause is none");
                change(be, tag -> tag.putInt("Trouble", 0));
                h.assertTrue(!be.saveWithoutMetadata().contains("Cause") && be.view().cause() == AlarmView.Cause.NONE, "a quiet one has none");
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void water_and_lava_do_not_wash_it_away(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            AlarmBlockEntity[] all = {beacon(h, AT, p), fold(h, AT.north(4), p)};
            for (AlarmBlockEntity be : all) {
                BlockState state = be.getBlockState();
                h.assertTrue(!state.canBeReplaced(Fluids.WATER) && !state.canBeReplaced(Fluids.LAVA), "no liquid takes its place: " + state);
                h.getLevel().setBlockAndUpdate(be.getBlockPos().east(), Blocks.WATER.defaultBlockState());
            }
            h.startSequence().thenIdle(40).thenExecute(() -> {
                for (AlarmBlockEntity be : all) {
                    h.assertTrue(!be.isRemoved() && h.getLevel().getBlockState(be.getBlockPos()).getBlock() instanceof AlarmBlock, "it stands in a stream");
                    h.getLevel().setBlockAndUpdate(be.getBlockPos().east(), Blocks.AIR.defaultBlockState());
                }
            }).thenIdle(30).thenSucceed();
        });
    }

    private static int most;

    @BeforeBatch(batch = BATCH + "_ten")
    public static void ten(ServerLevel level) {
        most = WeaponsConfig.ALARM_TURRETS.get();
        WeaponsConfig.ALARM_TURRETS.set(10);
    }

    @AfterBatch(batch = BATCH + "_ten")
    public static void eight(ServerLevel level) {
        WeaponsConfig.ALARM_TURRETS.set(most);
    }

    @GameTest(template = EMPTY, batch = BATCH + "_ten", timeoutTicks = 300)
    public void its_screen_shows_eight_and_those_that_set_it_off_first(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            List<TurretBaseBlockEntity> all = new ArrayList<>();
            for (int i = 0; i < 10; i++) all.add(turret(h, new BlockPos(3 + i / 2, 2, i % 2 == 0 ? 4 : 6), p));
            AlarmBlockEntity be = beacon(h, AT, p);
            cable(h, 3, 8, 5);
            h.startSequence().thenIdle(SEEN).thenExecute(() -> {
                List<TurretBaseBlockEntity> joined = be.turrets();
                h.assertTrue(joined.size() == 10, "ten are joined: " + joined.size());
                TurretBaseBlockEntity last = joined.get(9);
                last.name("LAST");
                h.assertTrue(be.view().rows().size() == AlarmView.ROWS && be.view().more() == 2, "eight are shown, and how many more there are");
                knock(h, last);
            }).thenIdle(8).thenExecute(() -> h.assertTrue(be.view().rows().get(0).name().equals("LAST") && be.view().rows().get(0).hot(), "the one that was hit is shown, first")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void what_its_screen_shows_arrives_as_it_was_sent(GameTestHelper h) {
        ItemStack t = TurretAiGameTests.mantis();
        for (int i = 0; i < 32; i++) {
            AlarmView v = new AlarmView(List.of(new AlarmView.Row(t, "GATE", true), new AlarmView.Row(t, "", false)), 3, AlarmView.Cause.values()[i % 6], "GATE", (i & 1) != 0, (i & 2) != 0, (i & 4) != 0, (i & 8) != 0, (i & 16) != 0, 9876, 10000, 272);
            net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            new AlarmViewPacket(5, v).encode(buf);
            AlarmViewPacket back = AlarmViewPacket.decode(buf);
            h.assertTrue(buf.readableBytes() == 0 && back.window() == 5, "all of it is read");
            AlarmView b = back.view();
            h.assertTrue(ItemStack.matches(b.rows().get(0).turret(), t) && b.rows().get(0).hot() && b.rows().get(0).name().equals("GATE") && !b.rows().get(1).hot() && b.rows().size() == 2, "its turrets");
            h.assertTrue(new AlarmView(v.rows(), b.more(), b.cause(), b.by(), b.redstone(), b.works(), b.stopped(), b.covered(), b.wireless(), b.charge(), b.capacity(), b.silenced()).equals(v), "and the rest: " + b);
        }
        h.succeed();
    }
}
