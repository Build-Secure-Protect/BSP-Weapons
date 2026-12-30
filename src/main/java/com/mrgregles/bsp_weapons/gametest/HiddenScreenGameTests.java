package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.network.TurretBaseActionPacket;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.Disguised;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlock;
import com.mrgregles.bsp_weapons.turret.HiddenBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.HiddenBaseMenu;
import com.mrgregles.bsp_weapons.turret.TurretAiBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretHits;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

/**
 * A hidden base's screen and its upgrades (WP-20, 20c): what its hollows take and what that does, how far its owner lets it sense, the
 * trying of its doors, the taking off of its disguise, who may ask for any of it, and that nothing in it is lost or doubled.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class HiddenScreenGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "hidden_screen";
    private static final BlockPos AT = new BlockPos(4, 2, 4);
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

    private static HiddenBaseBlockEntity empty(GameTestHelper h, HiddenBaseBlock block, ServerPlayer owner) {
        HiddenBaseGameTests.stand(h, block, AT, owner);
        HiddenBaseBlockEntity be = (HiddenBaseBlockEntity) h.getBlockEntity(AT);
        be.energy().set(100000);
        return be;
    }

    private static HiddenBaseBlockEntity armed(GameTestHelper h, HiddenBaseBlock block, ServerPlayer owner) {
        HiddenBaseBlockEntity be = empty(h, block, owner);
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().setStackInSlot(i, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
        h.assertTrue(be.set(block == HiddenBaseGameTests.small() ? TurretAiGameTests.mantis() : TurretAiGameTests.yoke(), owner) == null, "the turret goes in");
        return be;
    }

    private static ServerPlayer owner(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 2, 2, 2);
        p.getInventory().clearContent();
        return p;
    }

    private static ItemStack quick() {
        return new ItemStack(ModItems.DEPLOYMENT_UPGRADE.get());
    }

    private static ItemStack far() {
        return new ItemStack(ModItems.DETECTION_UPGRADE.get());
    }

    /** {@code P} for a Deployment Upgrade, {@code D} for a Detection Upgrade, {@code -} for none. */
    private static void fit(GameTestHelper h, HiddenBaseBlockEntity be, String what) {
        for (int i = 0; i < be.upgrades().getSlots(); i++) be.upgrades().setStackInSlot(i, ItemStack.EMPTY);
        for (int i = 0; i < what.length(); i++) if (what.charAt(i) != '-') h.assertTrue(be.upgrades().insertItem(i, what.charAt(i) == 'P' ? quick() : far(), false).isEmpty(), what + " goes in at " + i);
    }

    private static HiddenBaseMenu menu(ServerPlayer p, HiddenBaseBlockEntity be) {
        HiddenBaseMenu menu = new HiddenBaseMenu(1, p.getInventory(), be);
        p.containerMenu = menu;
        return menu;
    }

    private static void ask(ServerPlayer p, HiddenBaseBlockEntity be, int op) {
        new TurretBaseActionPacket(be.getBlockPos(), op).apply(p);
    }

    private static int covered(HiddenBaseBlockEntity be) {
        int n = 0;
        for (BlockPos at : be.spaces()) for (Direction d : Direction.values()) if (be.getLevel().getBlockEntity(at) instanceof Disguised it && it.disguise().face(d) != null) n++;
        return n;
    }

    private static int lying(Level level, BlockPos round, Item what) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(round).inflate(9)).stream().filter(e -> e.getItem().is(what)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static int bodies(HiddenBaseBlockEntity be) {
        return (int) be.bodies().stream().filter(at -> be.getLevel().getBlockState(at).is(ModBlocks.TURRET_BODY.get())).count();
    }

    // ---- the hollows

    @GameTest(template = EMPTY, batch = BATCH)
    public void each_hollow_takes_one_upgrade_of_its_kind_and_no_more_than_count(GameTestHelper h) {
        ServerPlayer p = owner(h);
        HiddenBaseGameTests.clear(h);
        ItemStackHandler small = empty(h, HiddenBaseGameTests.small(), p).upgrades();
        h.assertTrue(small.getSlots() == 4, "the small base has four hollows");
        for (int i = 0; i < 4; i++) h.assertTrue(small.isItemValid(i, quick()) && small.isItemValid(i, far()) && small.getSlotLimit(i) == 1 && !small.isItemValid(i, new ItemStack(ModItems.SPEED_UPGRADE.get())) && !small.isItemValid(i, new ItemStack(ModItems.TURRET_ROUND.get())), "either kind and nothing else in " + i);
        h.assertTrue(small.insertItem(0, new ItemStack(ModItems.DETECTION_UPGRADE.get(), 5), false).getCount() == 4, "one in a hollow");
        h.assertTrue(small.insertItem(3, far(), false).isEmpty() && !small.isItemValid(1, far()) && small.insertItem(2, far(), false).getCount() == 1, "a third Detection Upgrade would do nothing, and stays out");
        h.assertTrue(small.isItemValid(3, far()) && small.insertItem(1, quick(), false).isEmpty() && small.insertItem(2, quick(), false).isEmpty(), "the rest is free for the other kind");
        HiddenBaseGameTests.clear(h);
        ItemStackHandler large = empty(h, HiddenBaseGameTests.large(), p).upgrades();
        h.assertTrue(large.getSlots() == 6, "the large one has six");
        for (int i = 0; i < 6; i++) h.assertTrue(large.isItemValid(i, quick()) == i < 4 && large.isItemValid(i, far()) == i >= 4, "four for the doors and two for the senses: " + i);
        for (ItemStackHandler it : List.of(small, large)) {
            ItemStack kit = MachineSlotsGameTests.kit(quick()), other = MachineSlotsGameTests.kit(far());
            for (int i = 0; i < it.getSlots(); i++) h.assertTrue(!it.isItemValid(i, kit) && !it.isItemValid(i, other), "none of a raid kit's");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void each_deployment_upgrade_has_it_up_a_second_sooner(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            HiddenBaseBlockEntity be = armed(h, HiddenBaseGameTests.large(), owner(h));
            h.assertTrue(be.opensIn() == 100, "five seconds without one");
            int[] ticks = {80, 60, 40, 20};
            for (int n = 1; n <= 4; n++) {
                fit(h, be, "PPPP".substring(0, n));
                h.assertTrue(be.opensIn() == ticks[n - 1], n + " of them: " + be.opensIn());
            }
            TurretHits.shot(h.getLevel(), be.getBlockPos(), 0.001, be.middle(), new Vec3(0, -1, 0), null);
            h.startSequence().thenIdle(15).thenExecute(() -> h.assertTrue(!be.shut() && !be.raised(), "with four it is not up at once: " + be.open(1))).thenIdle(8).thenExecute(() -> {
                h.assertTrue(be.raised() && be.open(1) == 1, "but in a second: " + be.open(1));
            }).thenIdle(HiddenBaseBlockEntity.STAYS + 25).thenExecute(() -> h.assertTrue(be.shut(), "and shut in one again: " + be.open(1))).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_detection_upgrade_senses_further_and_its_owner_can_have_it_sense_less_far(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = armed(h, HiddenBaseGameTests.large(), p);
            TurretAiGameTests.ai(h, AT.offset(1, -1, 1), p);
            menu(p, be);
            ServerPlayer who = TurretAiGameTests.raider(h, 17.5, 2, 5.5);
            double off = who.getBoundingBox().getCenter().distanceTo(be.middle());
            h.assertTrue(off > 10 && off < 14, "the raider is between eight and sixteen blocks away: " + off);
            h.startSequence().thenIdle(45).thenExecute(() -> {
                h.assertTrue(be.shut() && be.mind().ready() && be.range() == 8, "without one it senses eight blocks");
                ask(p, be, HiddenBaseBlockEntity.OP_RANGE + 10);
                h.assertTrue(be.range() == 8, "and cannot be told more");
                fit(h, be, "----D");
                h.assertTrue(be.farthest() == 16 && be.range() == 16, "one that senses as far as it can goes on doing so with an upgrade: " + be.range());
                ask(p, be, HiddenBaseBlockEntity.OP_RANGE + 9);
                h.assertTrue(be.range() == 9, "set to nine");
            }).thenIdle(30).thenExecute(() -> {
                h.assertTrue(be.shut(), "it leaves whoever is further off alone");
                fit(h, be, "----DD");
                h.assertTrue(be.farthest() == 24 && be.range() == 9, "less far stays less far with another upgrade");
                CompoundTag kept = be.saveWithoutMetadata();
                HiddenBaseBlockEntity again = new HiddenBaseBlockEntity(be.getBlockPos(), be.getBlockState());
                again.load(kept);
                h.assertTrue(again.range() == 9 && again.farthest() == 24, "and is kept: " + again.range());
                ask(p, be, HiddenBaseBlockEntity.OP_RANGE);
                ask(p, be, HiddenBaseBlockEntity.OP_RANGE + 25);
                ask(p, be, -1);
                h.assertTrue(be.range() == 9, "no blocks, or more than any can sense, are not taken");
                ask(p, be, HiddenBaseBlockEntity.OP_RANGE + 13);
            }).thenIdle(14).thenExecute(() -> {
                h.assertTrue(!be.shut(), "set far enough it opens for them");
                fit(h, be, "");
                h.assertTrue(be.range() == 8, "with its upgrades out it senses what it can");
                TurretAiGameTests.gone(who);
            }).thenSucceed();
        });
    }

    // ---- trying the doors

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void its_doors_can_be_tried_and_it_shuts_again_after_a_second(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = armed(h, HiddenBaseGameTests.large(), p);
            fit(h, be, "PPPP");
            menu(p, be);
            ask(p, be, HiddenBaseBlockEntity.OP_TRY);
            h.startSequence().thenIdle(24).thenExecute(() -> h.assertTrue(be.raised() && be.open(1) == 1 && bodies(be) == 2, "it opens and raises its turret: " + be.open(1)))
                    .thenIdle(HiddenBaseBlockEntity.TRIED + 24).thenExecute(() -> {
                        h.assertTrue(be.shut() && bodies(be) == 0, "and is shut again soon after: " + be.open(1));
                        ask(p, be, HiddenBaseBlockEntity.OP_TRY);
                    }).thenIdle(9).thenExecute(() -> {
                        h.assertTrue(!be.shut() && be.open(1) < 1, "tried again, it is still opening: " + be.open(1));
                        TurretHits.shot(h.getLevel(), be.getBlockPos(), 0.001, be.middle(), new Vec3(0, -1, 0), null);
                    }).thenIdle(HiddenBaseBlockEntity.STAYS).thenExecute(() -> h.assertTrue(be.raised(), "a hit while it is tried keeps it up as ever")).thenIdle(50).thenExecute(() -> h.assertTrue(be.shut(), "and then it shuts")).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void an_empty_one_can_be_tried_too_and_raises_nothing(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = empty(h, HiddenBaseGameTests.small(), p);
            fit(h, be, "PPPP");
            menu(p, be);
            h.startSequence().thenIdle(12).thenExecute(() -> {
                h.assertTrue(be.shut(), "by itself it stays shut");
                ask(p, be, HiddenBaseBlockEntity.OP_TRY);
            }).thenIdle(24).thenExecute(() -> h.assertTrue(be.open(1) == 1 && !be.raised() && bodies(be) == 0, "it opens, and nothing stands on it: " + be.open(1)))
                    .thenIdle(HiddenBaseBlockEntity.TRIED + 24).thenExecute(() -> h.assertTrue(be.shut(), "and shuts: " + be.open(1))).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void they_are_not_tried_when_they_cannot_open_and_it_says_why(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = armed(h, HiddenBaseGameTests.large(), p);
            be.energy().set(0);
            h.assertTrue("no_power".equals(TurretHealthGameTests.why(be.run(HiddenBaseBlockEntity.OP_TRY, p))), "without power");
            be.energy().set(100000);
            h.setBlock(AT.offset(1, 3, 1), Blocks.STONE);
            h.assertTrue("blocked".equals(TurretHealthGameTests.why(be.run(HiddenBaseBlockEntity.OP_TRY, p))), "with a block on them");
            h.setBlock(AT.offset(1, 3, 1), Blocks.AIR);
            EmpStops.stop(h.getLevel(), be.getBlockPos(), 5);
            h.assertTrue("emp_holds".equals(TurretHealthGameTests.why(be.run(HiddenBaseBlockEntity.OP_TRY, p))), "under an EMP");
            h.startSequence().thenIdle(20).thenExecute(() -> {
                h.assertTrue(be.shut(), "none of it opened them");
                TurretHits.shot(h.getLevel(), be.getBlockPos(), 1e9, be.middle(), new Vec3(0, -1, 0), null);
                h.assertTrue("wrecked".equals(TurretHealthGameTests.why(be.run(HiddenBaseBlockEntity.OP_TRY, p))), "nor with a wreck in it");
            }).thenSucceed();
        });
    }

    // ---- who may ask, and for what

    @GameTest(template = EMPTY, batch = BATCH)
    public void only_its_side_opens_the_screen_and_only_from_it_is_anything_asked(GameTestHelper h) {
        ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 9, 2, 5);
        HiddenBaseGameTests.clear(h);
        HiddenBaseBlockEntity be = armed(h, HiddenBaseGameTests.large(), p);
        BlockPos cell = be.spaces().get(26);
        HiddenBaseGameTests.click(h, p, cell, Direction.UP, new ItemStack(Items.STONE), true);
        int all = covered(be);
        h.assertTrue(all == 9, "a side is disguised: " + all);
        HiddenBaseGameTests.click(h, foe, cell, Direction.UP, ItemStack.EMPTY, false);
        h.assertTrue(foe.containerMenu == foe.inventoryMenu, "to anyone else it is a stone, and a click does nothing");
        HiddenBaseGameTests.click(h, p, cell, Direction.UP, new ItemStack(Items.TORCH), false);
        h.assertTrue(p.containerMenu == p.inventoryMenu, "a block in the hand is placed, not a screen opened");
        for (ItemStack held : List.of(ItemStack.EMPTY, new ItemStack(Items.STICK))) {
            HiddenBaseGameTests.click(h, p, cell, Direction.UP, held, false);
            h.assertTrue(p.containerMenu instanceof HiddenBaseMenu m && m.blockEntity() == be, "its owner's click opens it: " + held);
            p.closeContainer();
        }
        ask(p, be, HiddenBaseBlockEntity.OP_BARE);
        h.assertTrue(covered(be) == all, "without the screen nothing is done");
        menu(foe, be);
        for (int op : new int[]{TurretBaseBlockEntity.OP_TURN, TurretBaseBlockEntity.OP_LIFT, HiddenBaseBlockEntity.OP_TRY, HiddenBaseBlockEntity.OP_BARE, HiddenBaseBlockEntity.OP_RANGE + 3}) {
            ask(foe, be, op);
            h.assertTrue("not_yours".equals(TurretHealthGameTests.why(be.run(op, foe))), "not theirs to ask: " + op);
        }
        h.assertTrue(covered(be) == all && be.range() == 8 && !be.turret().isEmpty(), "and nothing is done");
        menu(p, be);
        Vec3 stood = p.position();
        p.setPos(stood.x + 40, stood.y, stood.z);
        ask(p, be, HiddenBaseBlockEntity.OP_BARE);
        h.assertTrue(!p.containerMenu.stillValid(p) && covered(be) == all, "nor from far off");
        p.setPos(stood);
        h.assertTrue(p.containerMenu.stillValid(p), "near it the screen stays open");
        ask(p, be, HiddenBaseBlockEntity.OP_BARE);
        h.assertTrue(covered(be) == 0, "BARE WALLS takes off all of it: " + covered(be));
        ask(p, be, TurretBaseBlockEntity.OP_LIFT);
        h.assertTrue(be.turret().isEmpty() && p.getInventory().countItem(ModItems.ANTI_PERSONNEL_TURRET.get()) == 1, "TURRET OUT gives the turret back");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_turret_goes_in_from_the_cursor_and_from_the_pack_if_it_fits(GameTestHelper h) {
        ServerPlayer p = owner(h), foe = TurretAiGameTests.player(h, 9, 2, 5);
        HiddenBaseGameTests.clear(h);
        HiddenBaseBlockEntity be = empty(h, HiddenBaseGameTests.small(), p);
        HiddenBaseMenu menu = menu(p, be);
        menu.setCarried(new ItemStack(Items.STICK));
        ask(p, be, HiddenBaseBlockEntity.OP_PUT);
        h.assertTrue(be.turret().isEmpty() && menu.getCarried().is(Items.STICK), "a stick is no turret");
        menu.setCarried(TurretAiGameTests.yoke());
        ask(p, be, HiddenBaseBlockEntity.OP_PUT);
        h.assertTrue(be.turret().isEmpty() && menu.getCarried().getCount() == 1, "one with a Heavy Chassis stays on the cursor");
        menu.setCarried(TurretAiGameTests.mantis());
        ask(p, be, HiddenBaseBlockEntity.OP_PUT);
        h.assertTrue(!be.turret().isEmpty() && menu.getCarried().isEmpty() && ItemStack.matches(menu.turret(), be.turret()), "one that fits goes in, and the screen shows it");
        menu.setCarried(TurretAiGameTests.mantis());
        ask(p, be, HiddenBaseBlockEntity.OP_PUT);
        h.assertTrue(menu.getCarried().getCount() == 1, "a second one does not");
        menu.setCarried(ItemStack.EMPTY);
        ask(p, be, TurretBaseBlockEntity.OP_LIFT);
        p.getInventory().clearContent();
        int last = menu.slots.size() - 1, first = TurretBaseBlockEntity.RACK;
        p.getInventory().setItem(9, TurretAiGameTests.yoke());
        p.getInventory().setItem(10, TurretAiGameTests.mantis());
        menu.quickMoveStack(p, first);
        h.assertTrue(be.turret().isEmpty() && p.getInventory().getItem(9).getCount() == 1, "shift-clicked, the big one stays in the pack");
        HiddenBaseMenu theirs = menu(foe, be);
        foe.getInventory().setItem(9, TurretAiGameTests.mantis());
        theirs.quickMoveStack(foe, first);
        h.assertTrue(be.turret().isEmpty() && foe.getInventory().getItem(9).getCount() == 1, "nobody else's goes in");
        menu.quickMoveStack(p, first + 1);
        h.assertTrue(!be.turret().isEmpty() && p.getInventory().getItem(10).isEmpty(), "the one that fits goes in");
        h.assertTrue(menu.quickMoveStack(p, last).isEmpty() && !menu.getSlot(last).mayPickup(p) && !menu.getSlot(last).mayPlace(TurretAiGameTests.mantis()) && !be.turret().isEmpty(), "the turret the screen shows cannot be taken from there");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_shift_click_sorts_rounds_and_upgrades_and_brings_them_back(GameTestHelper h) {
        ServerPlayer p = owner(h);
        HiddenBaseGameTests.clear(h);
        HiddenBaseBlockEntity be = empty(h, HiddenBaseGameTests.large(), p);
        HiddenBaseMenu menu = menu(p, be);
        int first = TurretBaseBlockEntity.RACK, hollows = first + 36;
        p.getInventory().setItem(9, new ItemStack(ModItems.DEPLOYMENT_UPGRADE.get(), 6));
        p.getInventory().setItem(10, new ItemStack(ModItems.DETECTION_UPGRADE.get(), 3));
        p.getInventory().setItem(11, new ItemStack(ModItems.TURRET_ROUND.get(), 64));
        p.getInventory().setItem(12, new ItemStack(Items.STICK, 5));
        for (int i = 0; i < 4; i++) menu.clicked(first + i, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, p);
        h.assertTrue(p.getInventory().getItem(9).getCount() == 2 && p.getInventory().getItem(10).getCount() == 1 && be.opensIn() == 20 && be.farthest() == 24, "one to a hollow, the rest stays: " + p.getInventory().getItem(9) + ", " + p.getInventory().getItem(10));
        h.assertTrue(p.getInventory().getItem(11).isEmpty() && be.roundsLeft() == 64 && p.getInventory().getItem(12).getCount() == 5, "rounds go into the rack, sticks nowhere");
        for (int i = 0; i < 6; i++) menu.clicked(hollows + i, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, p);
        menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, p);
        h.assertTrue(p.getInventory().countItem(ModItems.DEPLOYMENT_UPGRADE.get()) == 6 && p.getInventory().countItem(ModItems.DETECTION_UPGRADE.get()) == 3 && p.getInventory().countItem(ModItems.TURRET_ROUND.get()) == 64, "and all of it comes back");
        h.assertTrue(be.opensIn() == 100 && be.farthest() == 8 && be.roundsLeft() == 0, "leaving the base as it was");
        h.succeed();
    }

    // ---- what is in it

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_upgrades_are_kept_given_back_and_out_of_a_pipes_reach(GameTestHelper h) {
        ServerPlayer p = owner(h);
        HiddenBaseGameTests.clear(h);
        Level level = h.getLevel();
        Item a = ModItems.DEPLOYMENT_UPGRADE.get(), b = ModItems.DETECTION_UPGRADE.get();
        HiddenBaseBlockEntity be = empty(h, HiddenBaseGameTests.large(), p);
        BlockPos abs = be.getBlockPos();
        fit(h, be, "PPP-DD");
        for (BlockPos at : be.spaces()) for (Direction d : Direction.values()) level.getBlockEntity(at).getCapability(ForgeCapabilities.ITEM_HANDLER, d).ifPresent(pipe -> {
            for (int i = 0; i < pipe.getSlots(); i++) h.assertTrue(HiddenBaseBlockEntity.kind(pipe.getStackInSlot(i)) == HiddenBaseBlockEntity.NONE && pipe.insertItem(i, quick(), true).getCount() == 1, "no pipe sees or fills a hollow");
        });
        HiddenBaseBlockEntity again = new HiddenBaseBlockEntity(abs, be.getBlockState());
        again.load(be.saveWithoutMetadata());
        h.assertTrue(again.opensIn() == 40 && again.farthest() == 24, "saved, it keeps them");
        CompoundTag odd = be.saveWithoutMetadata();
        ItemStackHandler many = new ItemStackHandler(9);
        for (int i = 0; i < 9; i++) many.setStackInSlot(i, new ItemStack(i == 5 ? Items.DIAMOND : a, 16));
        odd.put("Upgrades", many.serializeNBT());
        again.load(odd);
        int in = 0;
        for (int i = 0; i < again.upgrades().getSlots(); i++) in += again.upgrades().getStackInSlot(i).getCount();
        h.assertTrue(again.upgrades().getSlots() == 6 && in == 4 && again.opensIn() == 20, "whatever is written in it, it holds no more than its hollows do: " + in);
        level.destroyBlock(be.spaces().get(13), true);
        h.assertTrue(lying(level, abs, a) == 3 && lying(level, abs, b) == 2, "mined, it drops them: " + lying(level, abs, a) + ", " + lying(level, abs, b));
        HiddenBaseGameTests.dropped(level, abs, a);
        be = empty(h, HiddenBaseGameTests.large(), p);
        fit(h, be, "PP--D");
        p.getInventory().clearContent();
        p.getInventory().setItem(p.getInventory().selected, TurretHealthGameTests.wrench(TurretWrenchItem.Mode.PICK_UP));
        TurretHealthGameTests.use(h, p, be.spaces().get(26));
        h.assertTrue(HiddenBaseGameTests.left(level, abs) == 0, "the wrench picks it up");
        h.assertTrue(p.getInventory().countItem(a) == 2 && p.getInventory().countItem(b) == 1 && lying(level, abs, a) + lying(level, abs, b) == 0, "picked up, it gives them once");
        be = empty(h, HiddenBaseGameTests.large(), p);
        fit(h, be, "PPPPDD");
        be.clearContent();
        level.destroyBlock(abs, true);
        h.assertTrue(lying(level, abs, a) + lying(level, abs, b) == 0, "cleared, as a copying command does, it drops none");
        HiddenBaseGameTests.dropped(level, abs, a);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void shut_it_tells_only_whoever_has_its_screen_open_what_is_in_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            HiddenBaseBlockEntity be = armed(h, HiddenBaseGameTests.large(), p);
            fit(h, be, "PP--D");
            be.run(HiddenBaseBlockEntity.OP_RANGE + 5, p);
            CompoundTag tag = be.getUpdateTag();
            h.assertTrue(!tag.contains("Fitted") && !tag.contains("Upgrades") && !tag.contains("Senses") && !tag.contains("Turret"), "shut, nothing of its upgrades, range or turret goes out: " + tag.getAllKeys());
            HiddenBaseMenu menu = menu(p, be);
            h.assertTrue(ItemStack.matches(menu.turret(), be.turret()) && menu.opensIn() == 60 && menu.farthest() == 16 && menu.range() == 5 && !menu.blocked() && menu.noAi() && !menu.wrecked(), "its screen has all of it");
            h.setBlock(AT.offset(0, 3, 0), Blocks.STONE);
            h.assertTrue(menu.blocked(), "and what lies on its doors");
            h.setBlock(AT.offset(0, 3, 0), Blocks.AIR);
            TurretHits.shot(h.getLevel(), be.getBlockPos(), 0.001, be.middle(), new Vec3(0, -1, 0), null);
            h.startSequence().thenIdle(5).thenExecute(() -> {
                CompoundTag open = be.getUpdateTag();
                byte[] in = open.getByteArray("Fitted");
                h.assertTrue(in.length == 6 && in[0] == HiddenBaseBlockEntity.DEPLOYS && in[1] == HiddenBaseBlockEntity.DEPLOYS && in[2] == HiddenBaseBlockEntity.NONE && in[4] == HiddenBaseBlockEntity.DETECTS, "opening, its hollows can be seen");
                h.assertTrue(!open.contains("Upgrades") && !open.contains("Senses"), "but not how far it senses: " + open.getAllKeys());
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void both_upgrades_are_crafted_and_have_their_icons_and_shapes(GameTestHelper h) {
        Item gold = Items.GOLD_INGOT, motor = item("servo_motor"), plate = item("turret_plate"), emitter = item("emitter"), board = item("control_board");
        h.assertTrue(HiddenBaseGameTests.crafted(h, gold, motor, gold, Items.REDSTONE, plate, Items.REDSTONE, gold, motor, gold).is(ModItems.DEPLOYMENT_UPGRADE.get()), "a Deployment Upgrade");
        h.assertTrue(HiddenBaseGameTests.crafted(h, gold, emitter, gold, Items.AMETHYST_SHARD, board, Items.AMETHYST_SHARD, gold, emitter, gold).is(ModItems.DETECTION_UPGRADE.get()), "a Detection Upgrade");
        for (String up : List.of("deployment_upgrade", "detection_upgrade")) h.assertTrue(BspWeapons.class.getResource("/assets/bsp_weapons/models/item/" + up + ".json") != null, up + " has its icon");
        h.succeed();
    }

    private static Item item(String name) {
        return net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation(BspWeapons.MODID, name));
    }
}
