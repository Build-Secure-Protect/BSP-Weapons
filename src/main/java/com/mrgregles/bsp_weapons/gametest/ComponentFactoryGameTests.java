package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlock;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlock.Lamp;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity.Status;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryMenu;
import com.mrgregles.bsp_weapons.factory.ComponentRecipe;
import com.mrgregles.bsp_weapons.factory.TurretComponent;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.network.ComponentFactoryActionPacket;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModRecipes;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

/**
 * WP-18m, the Component Factory (D820 to D833): what each space takes, its three ports and what they are set to, a job's
 * ingredients, time and charge, everything that makes a line stand, the Second Line and the Speed Upgrades, and that nothing is
 * lost or doubled by a change of component, an EMP, a break, a save or a move.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ComponentFactoryGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "component_factory";
    private static final BlockPos AT = new BlockPos(4, 2, 5);
    private static final int DONE = ComponentFactoryBlockEntity.DONE, SECOND = ComponentFactoryBlockEntity.SECOND, SPEED = ComponentFactoryBlockEntity.SPEED;

    private static ComponentFactoryBlockEntity machine(GameTestHelper h, BlockPos at) {
        ComponentFactoryBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        return (ComponentFactoryBlockEntity) h.getBlockEntity(at);
    }

    private static Item item(TurretComponent c) {
        return ModItems.COMPONENTS.get(c).get();
    }

    private static ItemStack of(Item item, int n) {
        return new ItemStack(item, n);
    }

    private static void work(ComponentFactoryBlockEntity be, int ticks) {
        for (int i = 0; i < ticks; i++) be.serverTick();
    }

    /** The last word of a refusal's key. */
    private static String why(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey().substring(t.getKey().lastIndexOf('.') + 1) : "";
    }

    private static int in(ComponentFactoryBlockEntity be, int slot) {
        return be.items().getStackInSlot(slot).getCount();
    }

    private static void fit(ComponentFactoryBlockEntity be, int speeds, boolean second) {
        for (int i = 0; i < ComponentFactoryBlockEntity.SPEEDS; i++) be.items().setStackInSlot(SPEED + i, i < speeds ? of(ModItems.SPEED_UPGRADE.get(), 1) : ItemStack.EMPTY);
        be.items().setStackInSlot(SECOND, second ? of(ModItems.SECOND_LINE.get(), 1) : ItemStack.EMPTY);
    }

    private static IItemHandler port(GameTestHelper h, ComponentFactoryBlockEntity be, int part) {
        Direction facing = be.getBlockState().getValue(ComponentFactoryBlock.FACING);
        BlockEntity there = h.getLevel().getBlockEntity(ComponentFactoryBlock.partPos(be.getBlockPos(), facing, part));
        return there == null ? null : there.getCapability(ForgeCapabilities.ITEM_HANDLER, facing.getOpposite()).orElse(null);
    }

    /** Every item of these stacks by its name and number, empty ones left out. */
    private static Map<String, Integer> count(Iterable<ItemStack> stacks) {
        Map<String, Integer> out = new TreeMap<>();
        for (ItemStack s : stacks) if (!s.isEmpty()) out.merge(s.getItem().toString(), s.getCount(), Integer::sum);
        return out;
    }

    private static List<ItemStack> slots(ComponentFactoryBlockEntity be) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < ComponentFactoryBlockEntity.SLOTS; i++) out.add(be.items().getStackInSlot(i).copy());
        return out;
    }

    private static ItemStack kit(ItemStack stack) {
        CompoundTag mark = new CompoundTag();
        mark.putString("kit", "test");
        stack.getOrCreateTag().put(BspRaidKits.MARK_TAG, mark);
        return stack;
    }

    // ---- what goes in

    @GameTest(template = EMPTY, batch = BATCH)
    public void each_space_takes_only_what_it_is_for_and_nothing_of_a_raid_kits(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        ComponentFactoryMenu menu = new ComponentFactoryMenu(1, p.getInventory(), be);
        ItemStackHandler inv = be.items();
        ItemStack gear = of(item(TurretComponent.SERVO_GEAR), 1), coil = of(item(TurretComponent.FIELD_COIL), 1), wafer = of(item(TurretComponent.LOGIC_WAFER), 1), motor = of(item(TurretComponent.SERVO_MOTOR), 1);
        ItemStack second = of(ModItems.SECOND_LINE.get(), 1), speed = of(ModItems.SPEED_UPGRADE.get(), 1);
        for (int s = 0; s < DONE + 2; s++) for (ItemStack x : List.of(gear, coil, wafer, motor, of(Items.IRON_INGOT, 1))) h.assertTrue(!menu.getSlot(s).mayPlace(x), "set to nothing, space " + s + " takes no " + x);
        h.assertTrue(be.choose(0, TurretComponent.SERVO_MOTOR, p) == null, "line 1 makes motors");
        h.assertTrue(why(be.choose(1, TurretComponent.CONTROL_BOARD, p)).equals("no_line") && be.component(1) == null, "line 2 is not there without its upgrade");
        h.assertTrue(why(be.choose(0, null, p)).equals("no_component"), "and there is no eighth component");
        Object[][] goes = {{gear, Set.of(0)}, {coil, Set.of(1)}, {wafer, Set.of()}, {motor, Set.of()}, {second, Set.of(SECOND)}, {speed, Set.of(SPEED, SPEED + 1)}, {of(Items.IRON_INGOT, 1), Set.of()}};
        check(h, menu, goes, "one line");
        fit(be, 0, true);
        h.assertTrue(be.choose(1, TurretComponent.CONTROL_BOARD, p) == null && be.component(1) == TurretComponent.CONTROL_BOARD, "with it, line 2 makes boards");
        goes[1][1] = Set.of(1, 3);
        goes[2][1] = Set.of(2);
        check(h, menu, goes, "two lines");
        h.assertTrue(inv.insertItem(SPEED, speed.copyWithCount(5), true).getCount() == 4 && inv.insertItem(1, coil.copyWithCount(64), true).isEmpty(), "one upgrade a space, a stack of an ingredient");
        h.succeed();
    }

    private static void check(GameTestHelper h, ComponentFactoryMenu menu, Object[][] goes, String when) {
        for (Object[] g : goes) for (int s = 0; s < ComponentFactoryBlockEntity.SLOTS; s++) {
            ItemStack x = (ItemStack) g[0];
            boolean takes = ((Set<?>) g[1]).contains(s);
            h.assertTrue(menu.getSlot(s).mayPlace(x) == takes, when + ": " + x + " in space " + s + ": " + takes);
            ItemStack kit = kit(x.copy());
            h.assertTrue(BspRaidKits.isKitItem(kit) && !menu.getSlot(s).mayPlace(kit), when + ": a raid kit's " + x + " stays out of space " + s);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_ports_are_on_its_back_alone_and_a_cable_fits_every_side(GameTestHelper h) {
        BlockPos abs = h.absolutePos(new BlockPos(10, 2, 10));
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            ComponentFactoryBlock.placeMachine(h.getLevel(), abs, facing);
            ComponentFactoryBlockEntity be = (ComponentFactoryBlockEntity) h.getLevel().getBlockEntity(abs);
            be.energy().set(0);
            int taken = 0;
            for (int part = 0; part <= ComponentFactoryBlock.PARTS; part++) {
                BlockEntity there = h.getLevel().getBlockEntity(ComponentFactoryBlock.partPos(abs, facing, part));
                for (Direction side : Direction.values()) {
                    boolean port = side == facing.getOpposite() && (part == ComponentFactoryBlock.IN || part == ComponentFactoryBlock.OUT[0] || part == ComponentFactoryBlock.OUT[1]);
                    h.assertTrue(there.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent() == port, facing + ", space " + part + ", " + side + ": a port: " + port);
                    IEnergyStorage store = there.getCapability(ForgeCapabilities.ENERGY, side).orElse(null);
                    h.assertTrue(store != null && !store.canExtract() && store.extractEnergy(10, false) == 0 && store.receiveEnergy(500, false) == 500, facing + ", space " + part + ", " + side + ": charge goes in and not out");
                    taken += 500;
                }
                h.assertTrue(!there.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(), "nor is there a way in from no side at all");
            }
            h.assertTrue(be.energy().getEnergyStored() == taken && be.energy().getMaxEnergyStored() == 20000 && be.energy().receiveEnergy(5000, true) == 1000, facing + ": one store of 20,000, a thousand at a time: " + be.energy().getEnergyStored());
            // the three ports by where they are: the one for ingredients behind the viewer's right, above; a player's left and right as they look at its glass
            h.assertTrue(ComponentFactoryBlock.partPos(abs, facing, ComponentFactoryBlock.IN).equals(abs.above().relative(facing.getCounterClockWise())), "ingredients go in above");
            h.getLevel().destroyBlock(abs, false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_ingredient_port_takes_what_is_asked_for_and_gives_nothing_back(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        be.choose(0, TurretComponent.SERVO_GEAR, p);
        IItemHandler in = port(h, be, ComponentFactoryBlock.IN);
        h.assertTrue(ItemHandlerHelper.insertItem(in, of(Items.DIRT, 64), false).getCount() == 64, "it takes no dirt");
        h.assertTrue(ItemHandlerHelper.insertItem(in, of(ModItems.SPEED_UPGRADE.get(), 2), false).getCount() == 2, "nor an upgrade");
        h.assertTrue(ItemHandlerHelper.insertItem(in, kit(of(Items.IRON_INGOT, 3)), false).getCount() == 3, "nor a raid kit's iron");
        h.assertTrue(in.isItemValid(0, of(Items.IRON_INGOT, 1)) && !in.isItemValid(0, of(Items.COPPER_INGOT, 1)) && !in.isItemValid(0, of(Items.DIRT, 1)), "and a pipe that asks is told so");
        h.assertTrue(ItemHandlerHelper.insertItem(in, of(Items.IRON_INGOT, 64), true).isEmpty() && in(be, 0) == 0, "trying puts nothing in");
        for (int i = 0; i < 3; i++) ItemHandlerHelper.insertItem(in, of(Items.IRON_INGOT, 40), false);
        h.assertTrue(in(be, 0) == 64 && in(be, 1) == 0, "iron fills its own space to a stack and leaves copper's free: " + slots(be));
        h.assertTrue(ItemHandlerHelper.insertItem(in, of(Items.COPPER_INGOT, 70), false).getCount() == 6 && in(be, 1) == 64, "so copper still gets in, and what is over comes back");
        for (int s = 0; s < in.getSlots(); s++) h.assertTrue(in.extractItem(s, 64, false).isEmpty(), "nothing comes out of it");
        for (int port : ComponentFactoryBlock.OUT) {
            IItemHandler out = port(h, be, port);
            h.assertTrue(ItemHandlerHelper.insertItem(out, of(Items.IRON_INGOT, 1), false).getCount() == 1 && out.extractItem(0, 64, false).isEmpty(), "an output port takes nothing in, and gives no ingredient");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void an_ingredient_both_lines_want_is_shared_between_them(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        fit(be, 0, true);
        be.choose(0, TurretComponent.SERVO_MOTOR, p);
        be.choose(1, TurretComponent.CONTROL_BOARD, p);
        IItemHandler in = port(h, be, ComponentFactoryBlock.IN);
        Item coil = item(TurretComponent.FIELD_COIL);
        h.assertTrue(ItemHandlerHelper.insertItem(in, of(coil, 40), false).isEmpty() && in(be, 1) == 20 && in(be, 3) == 20, "forty coils, twenty each: " + slots(be));
        for (int i = 0; i < 10; i++) ItemHandlerHelper.insertItem(in, of(coil, 1), false);
        h.assertTrue(in(be, 1) == 25 && in(be, 3) == 25, "one by one it is the same: " + slots(be));
        be.items().setStackInSlot(1, ItemStack.EMPTY);
        ItemHandlerHelper.insertItem(in, of(coil, 15), false);
        h.assertTrue(in(be, 1) == 15 && in(be, 3) == 25, "the line that has less is filled first: " + slots(be));
        h.assertTrue(ItemHandlerHelper.insertItem(in, of(coil, 64), false).isEmpty() && in(be, 1) == 52 && in(be, 3) == 52, "until both have as much: " + slots(be));
        h.assertTrue(ItemHandlerHelper.insertItem(in, of(coil, 64), false).getCount() == 40 && in(be, 1) == 64 && in(be, 3) == 64, "and full, what is over comes back: " + slots(be));
        h.succeed();
    }

    // ---- the work

    /** What every component is made of and gives, as the owner settled it. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void the_seven_components_cost_and_give_what_was_settled(GameTestHelper h) {
        String[][] want = {{"turret_plate", "3 forge:ingots/steel", "1 minecraft:obsidian", "2"}, {"servo_gear", "2 forge:ingots/iron", "1 forge:ingots/copper", "2"}, {"field_coil", "3 forge:ingots/copper", "2 forge:dusts/redstone", "2"},
                {"logic_wafer", "1 forge:ingots/gold", "1 forge:gems/quartz", "1"}, {"servo_motor", "2 bsp_weapons:servo_gear", "1 bsp_weapons:field_coil", "1"}, {"control_board", "2 bsp_weapons:logic_wafer", "1 bsp_weapons:field_coil", "1"},
                {"emitter", "2 bsp_weapons:field_coil", "1 minecraft:amethyst_shard", "1"}};
        h.assertTrue(TurretComponent.values().length == want.length, "seven of them");
        for (int i = 0; i < want.length; i++) {
            TurretComponent c = TurretComponent.values()[i];
            ComponentRecipe r = ComponentRecipe.of(h.getLevel(), c);
            h.assertTrue(r != null && c.id().equals(want[i][0]) && r.result().is(item(c)) && r.result().getCount() == Integer.parseInt(want[i][3]), c + " gives " + want[i][3] + ": " + r);
            h.assertTrue(r.needs().stream().map(n -> n.count() + " " + n.id()).toList().equals(List.of(want[i][1], want[i][2])), c + " takes " + r.needs());
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            ModRecipes.COMPONENT_SERIALIZER.get().toNetwork(buf, r);
            ComponentRecipe heard = ModRecipes.COMPONENT_SERIALIZER.get().fromNetwork(r.id(), buf);
            h.assertTrue(heard.needs().equals(r.needs()) && ItemStack.matches(heard.result(), r.result()) && buf.readableBytes() == 0, c + ": a client hears the same");
        }
        for (String bad : new String[]{"[]", "[{\"item\":\"minecraft:dirt\"},{\"item\":\"minecraft:clay\"},{\"item\":\"minecraft:sand\"}]", "[{\"item\":\"minecraft:dirt\",\"count\":65}]"}) {
            boolean refused = false;
            try {
                ModRecipes.COMPONENT_SERIALIZER.get().fromJson(new ResourceLocation("test", "bad"), JsonParser.parseString("{\"ingredients\":" + bad + ",\"result\":{\"item\":\"minecraft:stone\"}}").getAsJsonObject());
            } catch (IllegalArgumentException e) {
                refused = true;
            }
            h.assertTrue(refused, "a datapack's recipe the machine has no spaces for is refused: " + bad);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_job_takes_its_ingredients_and_charge_at_once_and_gives_its_piece_at_the_end(GameTestHelper h) {
        int[] ticks = {200, 140, 100}, charge = {1000, 1500, 2000};
        for (int speeds = 0; speeds <= 2; speeds++) {
            ComponentFactoryBlockEntity be = machine(h, AT);
            be.choose(0, TurretComponent.SERVO_GEAR, TestPlayers.mockServerPlayer(h));
            fit(be, speeds, false);
            be.items().setStackInSlot(0, of(Items.IRON_INGOT, 5));
            be.items().setStackInSlot(1, of(Items.COPPER_INGOT, 5));
            be.energy().set(10000);
            String what = speeds + " Speed Upgrades: ";
            work(be, 1);
            h.assertTrue(be.busy(0) && be.status(0) == Status.WORKING && in(be, 0) == 3 && in(be, 1) == 4 && be.energy().getEnergyStored() == 10000 - charge[speeds], what + "a job takes two iron, one copper and " + charge[speeds] + " FE at its start: " + slots(be) + " " + be.energy().getEnergyStored());
            work(be, ticks[speeds] - 1);
            h.assertTrue(in(be, DONE) == 0 && be.progress(0, 0) > 0.9f, what + "nothing is done a tick before the end");
            work(be, 1);
            h.assertTrue(in(be, DONE) == 2 && be.items().getStackInSlot(DONE).is(item(TurretComponent.SERVO_GEAR)), what + "two gears after " + ticks[speeds] + " ticks: " + slots(be));
            h.assertTrue(be.busy(0) && in(be, 0) == 1 && in(be, 1) == 3, what + "and the next job starts in the same tick");
            work(be, ticks[speeds]);
            h.assertTrue(in(be, DONE) == 4 && !be.busy(0) && be.status(0) == Status.WAITING && in(be, 0) == 1 && in(be, 1) == 3, what + "with one iron left it waits: " + slots(be) + " " + be.status(0));
            work(be, 500);
            h.assertTrue(in(be, DONE) == 4 && be.energy().getEnergyStored() == 10000 - 2 * charge[speeds], what + "and uses nothing while it does");
            h.getLevel().removeBlockEntity(be.getBlockPos());
            h.getLevel().setBlock(be.getBlockPos(), Blocks.AIR.defaultBlockState(), 2);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_line_says_why_it_stands_and_takes_nothing_while_it_does(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        be.energy().set(20000);
        work(be, 1);
        h.assertTrue(be.status(0) == Status.NO_COMPONENT && be.status(1) == Status.NO_LINE, "set to nothing: " + be.status(0) + ", " + be.status(1));
        be.choose(0, TurretComponent.SERVO_GEAR, p);
        h.assertTrue(be.status(0) == Status.WAITING, "without ingredients it waits at once: " + be.status(0));
        be.items().setStackInSlot(0, of(Items.IRON_INGOT, 64));
        work(be, 1);
        h.assertTrue(be.status(0) == Status.WAITING, "with one of its two too");
        be.items().setStackInSlot(1, of(Items.COPPER_INGOT, 64));
        be.energy().set(999);
        work(be, 1);
        h.assertTrue(be.status(0) == Status.NO_POWER && in(be, 0) == 64 && be.energy().getEnergyStored() == 999, "a thousand FE a job, and 999 buy nothing: " + be.status(0));
        be.energy().receiveEnergy(1, false);
        work(be, 1);
        h.assertTrue(be.status(0) == Status.WORKING && be.energy().getEnergyStored() == 0, "the last one starts it: " + be.status(0));
        // it stops where the next piece would not fit
        be.items().setStackInSlot(DONE, of(item(TurretComponent.SERVO_GEAR), 61));
        be.energy().set(20000);
        work(be, 200);
        h.assertTrue(in(be, DONE) == 63 && be.status(0) == Status.FULL && !be.busy(0) && in(be, 0) == 62, "63 gears, and two more would not fit: " + slots(be) + " " + be.status(0));
        port(h, be, ComponentFactoryBlock.OUT[0]).extractItem(0, 1, false);
        work(be, 1);
        h.assertTrue(be.status(0) == Status.WORKING, "one taken, it goes on");
        work(be, 200);
        h.assertTrue(in(be, DONE) == 64 && be.status(0) == Status.FULL, "and stands at 64: " + slots(be));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_redstone_signal_at_any_of_its_spaces_holds_it(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        fit(be, 0, true);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        for (int line = 0; line < 2; line++) {
            be.choose(line, TurretComponent.SERVO_GEAR, p);
            be.items().setStackInSlot(line * 2, of(Items.IRON_INGOT, 64));
            be.items().setStackInSlot(line * 2 + 1, of(Items.COPPER_INGOT, 64));
        }
        be.energy().set(20000);
        work(be, 50);
        for (int part = 0; part <= ComponentFactoryBlock.PARTS; part++) {
            BlockPos lever = ComponentFactoryBlock.partPos(be.getBlockPos(), Direction.SOUTH, part).relative(Direction.SOUTH);
            float at = be.progress(0, 0);
            h.getLevel().setBlock(lever, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            work(be, 30);
            h.assertTrue(be.status(0) == Status.SIGNAL && be.status(1) == Status.SIGNAL && be.progress(0, 0) == at && at > 0, "a signal at space " + part + " holds both lines where they are: " + be.status(0) + " " + be.status(1));
            h.getLevel().setBlock(lever, Blocks.AIR.defaultBlockState(), 3);
            work(be, 10);
            h.assertTrue(be.status(0) == Status.WORKING && be.status(1) == Status.WORKING && be.progress(0, 0) > at, "and without it they go on from there");
        }
        h.succeed();
    }

    // ---- a player's orders

    @GameTest(template = EMPTY, batch = BATCH)
    public void another_component_gives_everything_of_the_last_one_back(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        p.getInventory().clearContent();
        be.choose(0, TurretComponent.SERVO_GEAR, p);
        be.items().setStackInSlot(0, of(Items.IRON_INGOT, 10));
        be.items().setStackInSlot(1, of(Items.COPPER_INGOT, 10));
        be.items().setStackInSlot(DONE, of(item(TurretComponent.SERVO_GEAR), 7));
        be.energy().set(5000);
        work(be, 100);
        h.assertTrue(be.busy(0) && be.energy().getEnergyStored() == 4000, "at work");
        h.assertTrue(be.choose(0, TurretComponent.SERVO_GEAR, p) == null && be.busy(0) && p.getInventory().isEmpty(), "the same one again changes nothing");
        EmpStops.stop(h.getLevel(), be.getBlockPos(), 5);
        h.assertTrue(why(be.choose(0, TurretComponent.FIELD_COIL, p)).equals("stopped") && be.component(0) == TurretComponent.SERVO_GEAR, "nothing is set while an EMP holds it");
        EmpStops.clear();
        be.choose(0, TurretComponent.FIELD_COIL, p);
        h.assertTrue(!be.busy(0) && be.component(0) == TurretComponent.FIELD_COIL && be.energy().getEnergyStored() == 5000, "the job is off and its charge is back: " + be.energy().getEnergyStored());
        List<ItemStack> all = new ArrayList<>(p.getInventory().items);
        h.assertTrue(count(all).equals(count(List.of(of(Items.IRON_INGOT, 10), of(Items.COPPER_INGOT, 10), of(item(TurretComponent.SERVO_GEAR), 7)))), "ten iron, ten copper and the seven gears are the player's: " + count(all));
        h.assertTrue(count(slots(be)).isEmpty(), "and nothing is left in the machine: " + slots(be));
        // an ingredient the next component takes in the same space stays there
        be.items().setStackInSlot(0, of(Items.COPPER_INGOT, 8));
        be.items().setStackInSlot(1, of(Items.REDSTONE, 8));
        be.choose(0, TurretComponent.LOGIC_WAFER, p);
        h.assertTrue(count(slots(be)).isEmpty() && p.getInventory().countItem(Items.COPPER_INGOT) == 18 && p.getInventory().countItem(Items.REDSTONE) == 8, "what the wafer has no use for comes back too");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_port_gives_out_what_it_is_set_to(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        work(be, 1);
        h.assertTrue(be.port(0) == ComponentFactoryBlockEntity.LINE_1 && be.port(1) == ComponentFactoryBlockEntity.LINE_1, "both give line 1 at first");
        be.turnPort(0);
        h.assertTrue(be.port(0) == ComponentFactoryBlockEntity.SHUT, "without a Second Line a port is open or shut");
        be.turnPort(0);
        be.turnPort(7);
        h.assertTrue(be.port(0) == ComponentFactoryBlockEntity.LINE_1 && be.port(1) == ComponentFactoryBlockEntity.LINE_1, "and open again");
        fit(be, 0, true);
        work(be, 1);
        h.assertTrue(be.port(0) == ComponentFactoryBlockEntity.LINE_1 && be.port(1) == ComponentFactoryBlockEntity.LINE_2, "a Second Line gets the second port");
        be.choose(0, TurretComponent.SERVO_GEAR, p);
        be.choose(1, TurretComponent.FIELD_COIL, p);
        Item gear = item(TurretComponent.SERVO_GEAR), coil = item(TurretComponent.FIELD_COIL);
        for (int port = 0; port < 2; port++) for (int turn = 0; turn < 4; turn++) {
            be.items().setStackInSlot(DONE, of(gear, 9));
            be.items().setStackInSlot(DONE + 1, of(coil, 9));
            int set = be.port(port);
            IItemHandler out = port(h, be, ComponentFactoryBlock.OUT[port]);
            boolean one = set == ComponentFactoryBlockEntity.LINE_1 || set == ComponentFactoryBlockEntity.BOTH, two = set == ComponentFactoryBlockEntity.LINE_2 || set == ComponentFactoryBlockEntity.BOTH;
            h.assertTrue(out.getStackInSlot(0).isEmpty() != one && out.getStackInSlot(1).isEmpty() != two, "port " + port + " set to " + set + " shows what it gives");
            ItemStack a = out.extractItem(0, 5, false), b = out.extractItem(1, 5, false);
            h.assertTrue(a.getCount() == (one ? 5 : 0) && b.getCount() == (two ? 5 : 0) && in(be, DONE) == (one ? 4 : 9) && in(be, DONE + 1) == (two ? 4 : 9), "port " + port + " set to " + set + " gives " + a + " and " + b);
            be.turnPort(port);
            h.assertTrue(be.port(port) == (set + 1) % 4, "a click sets the next: " + be.port(port));
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_second_line_works_beside_the_first_at_full_speed(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        fit(be, 2, true);
        be.choose(0, TurretComponent.SERVO_GEAR, p);
        be.choose(1, TurretComponent.FIELD_COIL, p);
        be.items().setStackInSlot(0, of(Items.IRON_INGOT, 20));
        be.items().setStackInSlot(1, of(Items.COPPER_INGOT, 20));
        be.items().setStackInSlot(2, of(Items.COPPER_INGOT, 20));
        be.items().setStackInSlot(3, of(Items.REDSTONE, 20));
        be.energy().set(20000);
        work(be, 1);
        h.assertTrue(be.energy().getEnergyStored() == 16000, "each line pays for its own job: " + be.energy().getEnergyStored());
        work(be, 100);
        h.assertTrue(in(be, DONE) == 2 && in(be, DONE + 1) == 2, "both are done after five seconds: " + slots(be));
        h.assertTrue(in(be, 1) == 18 && in(be, 2) == 14, "each from its own copper: " + slots(be));
        // taken out in the middle of a job, the second line stands and loses nothing
        work(be, 40);
        float at = be.progress(1, 0);
        be.items().setStackInSlot(SECOND, ItemStack.EMPTY);
        work(be, 200);
        h.assertTrue(be.status(1) == Status.NO_LINE && be.busy(1) && be.progress(1, 0) == at && in(be, DONE + 1) == 2 && in(be, DONE) >= 4, "the second line stands with its job, the first goes on: " + be.status(1) + " " + slots(be));
        h.assertTrue(!be.items().isItemValid(3, of(Items.REDSTONE, 1)), "nothing more goes to it");
        fit(be, 2, true);
        be.energy().set(20000);
        work(be, 100);
        h.assertTrue(in(be, DONE + 1) == 4, "put back, it finishes: " + slots(be));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_state_shows_its_upgrades_and_its_lines(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        work(be, 60);
        shows(h, be, false, false, false, Lamp.WAIT, Lamp.OFF, "bare");
        be.choose(0, TurretComponent.SERVO_GEAR, p);
        be.items().setStackInSlot(0, of(Items.IRON_INGOT, 2));
        be.items().setStackInSlot(1, of(Items.COPPER_INGOT, 2));
        work(be, 1);
        shows(h, be, false, false, false, Lamp.OFF, Lamp.OFF, "without power");
        be.energy().set(20000);
        be.items().setStackInSlot(SPEED + 1, of(ModItems.SPEED_UPGRADE.get(), 1));
        work(be, 1);
        shows(h, be, false, false, true, Lamp.WORK, Lamp.OFF, "at work with one cell");
        fit(be, 2, true);
        work(be, 140);
        shows(h, be, true, true, true, Lamp.WORK, Lamp.WAIT, "with every upgrade, just done");
        work(be, 60);
        shows(h, be, true, true, true, Lamp.WAIT, Lamp.WAIT, "and a while later");
        EmpStops.stop(h.getLevel(), be.getBlockPos(), 5);
        shows(h, be, true, true, true, Lamp.OFF, Lamp.OFF, "an EMP puts it out at once");
        EmpStops.clear();
        h.succeed();
    }

    private static void shows(GameTestHelper h, ComponentFactoryBlockEntity be, boolean second, boolean cell1, boolean cell2, Lamp one, Lamp two, String when) {
        BlockState s = h.getLevel().getBlockState(be.getBlockPos());
        BlockState want = s.setValue(ComponentFactoryBlock.SECOND, second).setValue(ComponentFactoryBlock.CELL_1, cell1).setValue(ComponentFactoryBlock.CELL_2, cell2).setValue(ComponentFactoryBlock.LINE_1, one).setValue(ComponentFactoryBlock.LINE_2, two);
        h.assertTrue(s == want, when + ": " + s);
    }

    // ---- in the middle of a job

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void an_emp_holds_a_job_where_it_is_and_it_goes_on_afterwards(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        be.choose(0, TurretComponent.SERVO_GEAR, TestPlayers.mockServerPlayer(h));
        be.items().setStackInSlot(0, of(Items.IRON_INGOT, 2));
        be.items().setStackInSlot(1, of(Items.COPPER_INGOT, 1));
        be.energy().set(1000);
        float[] at = {0};
        h.startSequence().thenIdle(30).thenExecute(() -> {
            at[0] = be.progress(0, 0);
            h.assertTrue(at[0] > 0.1f && at[0] < 0.2f, "it works by itself: " + at[0]);
            EmpStops.stop(h.getLevel(), be.getBlockPos(), 40);
            h.assertTrue(be.stopped() && be.getUpdateTag().getInt("Stopped") == 40, "clients are told how long it is held: " + be.getUpdateTag().getInt("Stopped"));
            work(be, 10);
            h.assertTrue(be.progress(0, 0) == at[0], "ticked or not, it does nothing");
        }).thenIdle(30).thenExecute(() -> h.assertTrue(be.progress(0, 0) - at[0] < 0.011f && be.busy(0), "held, the job stands where it was: " + at[0] + " and " + be.progress(0, 0)))
                .thenWaitUntil(() -> h.assertTrue(in(be, DONE) == 2, "it is finished afterwards")).thenExecute(() -> h.assertTrue(count(slots(be)).size() == 1 && be.energy().getEnergyStored() == 0, "one job and no more")).thenSucceed();
    }

    /** Both lines at work with every upgrade in: all that ever went in. */
    private static ComponentFactoryBlockEntity full(GameTestHelper h, List<ItemStack> all, Direction facing) {
        ComponentFactoryBlock.placeMachine(h.getLevel(), h.absolutePos(AT), facing);
        ComponentFactoryBlockEntity be = (ComponentFactoryBlockEntity) h.getBlockEntity(AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        fit(be, 2, true);
        be.choose(0, TurretComponent.SERVO_GEAR, p);
        be.choose(1, TurretComponent.FIELD_COIL, p);
        ItemStack[] in = {of(Items.IRON_INGOT, 9), of(Items.COPPER_INGOT, 8), of(Items.COPPER_INGOT, 7), of(Items.REDSTONE, 6), of(item(TurretComponent.SERVO_GEAR), 5), of(item(TurretComponent.FIELD_COIL), 4)};
        for (int i = 0; i < in.length; i++) be.items().setStackInSlot(i, in[i].copy());
        all.addAll(slots(be));
        be.energy().set(9000);
        work(be, 30);
        return be;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void broken_at_work_it_drops_everything_that_went_in_once(GameTestHelper h) {
        h.runAfterDelay(20, () -> { // things on the ground can be counted once the server has loaded what lies there
            TestPlayers.removeMobs(h);
            for (int part = 0; part <= ComponentFactoryBlock.PARTS; part++) {
                List<ItemStack> want = new ArrayList<>();
                ComponentFactoryBlockEntity be = full(h, want, Direction.SOUTH);
                h.assertTrue(be.busy(0) && be.busy(1), "both lines at work");
                want.add(of(ModItems.COMPONENT_FACTORY.get(), 1));
                BlockPos abs = be.getBlockPos();
                h.getLevel().destroyBlock(ComponentFactoryBlock.partPos(abs, Direction.SOUTH, part), true);
                AABB around = ComponentFactoryBlock.box(abs, Direction.SOUTH).inflate(2.5);
                List<ItemEntity> left = h.getLevel().getEntitiesOfClass(ItemEntity.class, around);
                Map<String, Integer> got = count(left.stream().map(ItemEntity::getItem).toList());
                h.assertTrue(got.equals(count(want)), "broken by space " + part + ": " + got + ", not " + count(want));
                for (int s = 0; s <= ComponentFactoryBlock.PARTS; s++) h.assertTrue(h.getLevel().getBlockState(ComponentFactoryBlock.partPos(abs, Direction.SOUTH, s)).isAir(), "every space is empty: " + s);
                left.forEach(ItemEntity::discard);
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_jobs_are_saved_with_it_and_moved_with_it(GameTestHelper h) {
        h.runAfterDelay(20, () -> {
            TestPlayers.removeMobs(h);
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                List<ItemStack> all = new ArrayList<>();
                ComponentFactoryBlockEntity be = full(h, all, facing);
                be.turnPort(0);
                ComponentFactoryBlockEntity loaded = new ComponentFactoryBlockEntity(be.getBlockPos(), be.getBlockState());
                loaded.load(be.saveWithoutMetadata());
                same(h, be, loaded, "saved and read again");
                CompoundTag heard = be.getUpdateTag();
                h.assertTrue(heard.contains("Lines") && !heard.contains("Items") && !heard.contains("Energy") && !heard.toString().contains("Taken"), "a client hears of the lines, not of the spaces: " + heard);
                ComponentFactoryBlockEntity client = new ComponentFactoryBlockEntity(be.getBlockPos(), be.getBlockState());
                client.load(heard);
                for (int line = 0; line < 2; line++) h.assertTrue(client.component(line) == be.component(line) && client.busy(line) && client.status(line) == Status.WORKING, "and knows what each does: " + client.status(line));
                // an operator's clone … move takes it all along and leaves nothing behind
                BlockPos abs = be.getBlockPos(), far = ComponentFactoryBlock.partPos(abs, facing, ComponentFactoryBlock.PARTS), a = new BlockPos(Math.min(abs.getX(), far.getX()), abs.getY(), Math.min(abs.getZ(), far.getZ())), b = new BlockPos(Math.max(abs.getX(), far.getX()), far.getY(), Math.max(abs.getZ(), far.getZ())), to = a.above(6);
                String command = "clone " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " replace move";
                int moved = h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput(), command);
                h.assertTrue(moved == 4, facing + ": four blocks moved: " + moved);
                List<ItemEntity> left = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a, b).inflate(2));
                h.assertTrue(left.isEmpty(), "nothing was dropped: " + left.stream().map(e -> e.getItem().toString()).toList());
                h.assertTrue(h.getLevel().getBlockEntity(abs.above(6)) instanceof ComponentFactoryBlockEntity, "it stands at the other spot");
                same(h, loaded, (ComponentFactoryBlockEntity) h.getLevel().getBlockEntity(abs.above(6)), "moved");
                for (int s = 0; s <= ComponentFactoryBlock.PARTS; s++) h.assertTrue(h.getLevel().getBlockState(ComponentFactoryBlock.partPos(abs, facing, s)).isAir() && !h.getLevel().getBlockState(ComponentFactoryBlock.partPos(abs.above(6), facing, s)).isAir(), "all four of them: " + s);
                ((ComponentFactoryBlockEntity) h.getLevel().getBlockEntity(abs.above(6))).clearContent();
                h.getLevel().destroyBlock(abs.above(6), false);
            }
            h.succeed();
        });
    }

    private static void same(GameTestHelper h, ComponentFactoryBlockEntity a, ComponentFactoryBlockEntity b, String what) {
        h.assertTrue(count(slots(a)).equals(count(slots(b))) && a.energy().getEnergyStored() == b.energy().getEnergyStored() && a.port(0) == b.port(0) && a.port(1) == b.port(1), what + ": its spaces, charge and ports: " + slots(b));
        CompoundTag x = a.saveWithoutMetadata(), y = b.saveWithoutMetadata();
        h.assertTrue(x.get("Lines").equals(y.get("Lines")) && x.getList("Lines", 10).getCompound(0).contains("Taken"), what + ": its jobs and what went into them: " + y.get("Lines"));
    }

    // ---- the block, its screen and its look

    @GameTest(template = EMPTY, batch = BATCH)
    public void it_stands_in_four_spaces_and_only_where_all_are_free(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        ComponentFactoryBlock block = (ComponentFactoryBlock) ModBlocks.COMPONENT_FACTORY.get();
        BlockPos abs = h.absolutePos(new BlockPos(10, 2, 10));
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Set<BlockPos> spaces = new HashSet<>();
            for (int part = 0; part <= ComponentFactoryBlock.PARTS; part++) {
                BlockPos at = ComponentFactoryBlock.partPos(abs, facing, part);
                spaces.add(at);
                h.assertTrue(ComponentFactoryBlock.mainPos(at, facing, part).equals(abs), facing + ", space " + part + " knows its main block");
            }
            AABB box = ComponentFactoryBlock.box(abs, facing);
            h.assertTrue(spaces.size() == 4 && box.getXsize() * box.getZsize() == 2 && box.getYsize() == 2, facing + ": two wide, one deep, two high");
            for (BlockPos at : spaces) h.assertTrue(box.contains(Vec3.atCenterOf(at)), facing + ": the box holds " + at);
            p.moveTo(abs.getX() + 0.5 + facing.getStepX() * 6, abs.getY(), abs.getZ() + 0.5 + facing.getStepZ() * 6, facing.getOpposite().toYRot(), 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.COMPONENT_FACTORY.get()));
            BlockPlaceContext ctx = new BlockPlaceContext(p, InteractionHand.MAIN_HAND, p.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
            BlockState state = block.getStateForPlacement(ctx);
            h.assertTrue(state != null && state.getValue(ComponentFactoryBlock.FACING) == facing, facing + ": its glass faces the player: " + state);
            for (int part = 1; part <= ComponentFactoryBlock.PARTS; part++) {
                BlockPos at = ComponentFactoryBlock.partPos(abs, facing, part);
                h.getLevel().setBlock(at, Blocks.STONE.defaultBlockState(), 3);
                h.assertTrue(block.getStateForPlacement(ctx) == null, facing + ": not with stone in space " + part);
                h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            }
            h.getLevel().setBlock(abs, state, 3);
            block.setPlacedBy(h.getLevel(), abs, state, p, p.getMainHandItem());
            for (int part = 1; part <= ComponentFactoryBlock.PARTS; part++) {
                BlockEntity there = h.getLevel().getBlockEntity(ComponentFactoryBlock.partPos(abs, facing, part));
                h.assertTrue(there instanceof MachinePartBlockEntity && !EmpMachines.isMachine(there), facing + ": space " + part + " is filled, and an EMP counts the machine once: " + there);
            }
            h.assertTrue(EmpMachines.isMachine(h.getLevel().getBlockEntity(abs)), "the main block is the machine");
            h.getLevel().destroyBlock(abs, false);
            for (BlockPos at : spaces) h.assertTrue(h.getLevel().getBlockState(at).isAir(), facing + ": all four go together");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void its_screens_clicks_count_only_from_its_own_open_screen(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        BlockPos abs = be.getBlockPos();
        p.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 2.5);
        ComponentFactoryActionPacket gear = new ComponentFactoryActionPacket(abs, ComponentFactoryActionPacket.CHOOSE, 0, TurretComponent.SERVO_GEAR.ordinal()), port = new ComponentFactoryActionPacket(abs, ComponentFactoryActionPacket.PORT, 0, 0);
        gear.apply(p);
        gear.apply(null);
        h.assertTrue(be.component(0) == null, "not with no screen open");
        p.containerMenu = new ComponentFactoryMenu(1, p.getInventory(), be);
        new ComponentFactoryActionPacket(abs.above(3), ComponentFactoryActionPacket.CHOOSE, 0, 1).apply(p);
        TestPlayers.setMode(p, GameType.SPECTATOR);
        gear.apply(p);
        TestPlayers.setMode(p, GameType.SURVIVAL);
        p.moveTo(abs.getX() + 20, abs.getY(), abs.getZ());
        gear.apply(p);
        port.apply(p);
        h.assertTrue(be.component(0) == null && be.port(0) == ComponentFactoryBlockEntity.LINE_1, "nor for another place, a spectator or one who has walked off");
        p.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 2.5);
        for (int[] bad : new int[][]{{0, 0, 7}, {0, 0, -1}, {0, 5, 1}, {0, -1, 1}, {1, 9, 0}, {1, -1, 0}, {6, 0, 1}}) new ComponentFactoryActionPacket(abs, bad[0], bad[1], bad[2]).apply(p);
        h.assertTrue(be.component(0) == null && be.component(1) == null && be.port(0) == ComponentFactoryBlockEntity.LINE_1, "nor for a line, a port or a component there is not");
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        gear.encode(buf);
        h.assertTrue(ComponentFactoryActionPacket.decode(buf).equals(gear) && gear.apply(p) == null && be.component(0) == TurretComponent.SERVO_GEAR, "from its own screen it is set");
        port.apply(p);
        h.assertTrue(be.port(0) == ComponentFactoryBlockEntity.SHUT, "and the port turned");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_shift_click_fills_the_space_that_has_less_and_loses_nothing(GameTestHelper h) {
        ComponentFactoryBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        p.getInventory().clearContent();
        fit(be, 0, true);
        be.choose(0, TurretComponent.SERVO_MOTOR, p);
        be.choose(1, TurretComponent.CONTROL_BOARD, p);
        Item coil = item(TurretComponent.FIELD_COIL);
        ComponentFactoryMenu menu = new ComponentFactoryMenu(1, p.getInventory(), be);
        int first = ComponentFactoryBlockEntity.SLOTS;
        be.items().setStackInSlot(1, of(coil, 10));
        p.getInventory().setItem(9, of(coil, 30));
        p.getInventory().setItem(10, of(ModItems.SPEED_UPGRADE.get(), 3));
        p.getInventory().setItem(11, of(Items.DIRT, 3));
        menu.quickMoveStack(p, first);
        h.assertTrue(in(be, 3) == 30 && in(be, 1) == 10, "the empty one is filled: " + slots(be));
        menu.quickMoveStack(p, first + 1);
        h.assertTrue(be.speeds() == 2 && p.getInventory().countItem(ModItems.SPEED_UPGRADE.get()) == 1, "two Speed Upgrades go in and one stays");
        h.assertTrue(menu.quickMoveStack(p, first + 2).isEmpty() && p.getInventory().countItem(Items.DIRT) == 3, "dirt goes nowhere");
        be.items().setStackInSlot(DONE, of(item(TurretComponent.SERVO_MOTOR), 12));
        menu.quickMoveStack(p, DONE);
        menu.quickMoveStack(p, 3);
        h.assertTrue(in(be, DONE) == 0 && in(be, 3) == 0 && p.getInventory().countItem(item(TurretComponent.SERVO_MOTOR)) == 12 && p.getInventory().countItem(coil) == 30, "and out they come: " + slots(be));
        // line 2's spaces go from the screen with its upgrade, but not while something lies in them
        be.items().setStackInSlot(3, of(coil, 2));
        be.items().setStackInSlot(SECOND, ItemStack.EMPTY);
        h.assertTrue(menu.shows(3) && !menu.shows(2) && !menu.shows(DONE + 1) && menu.shows(1), "a space with something in it stays in sight");
        h.succeed();
    }

    /** Every model its state asks for, the shapes its renderer draws and the pictures both use are in the mod. */
    @GameTest(template = EMPTY, batch = BATCH)
    public void everything_it_is_drawn_from_is_there(GameTestHelper h) {
        String assets = "/assets/" + BspWeapons.MODID + "/";
        JsonObject states = read(assets + "blockstates/component_factory.json");
        Set<String> models = new HashSet<>();
        for (JsonElement e : states.getAsJsonArray("multipart")) models.add(e.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString().split(":")[1]);
        models.add("block/component_factory_parked");
        h.assertTrue(models.size() == 23 && states.getAsJsonArray("multipart").size() == 22 * 4, "22 pieces in four turns: " + models.size());
        for (String m : models) {
            JsonObject model = read(assets + "models/" + m + ".json");
            h.assertTrue(BspWeapons.class.getResource(assets + model.get("model").getAsString().split(":")[1]) != null, m + " has its shape");
            for (Map.Entry<String, JsonElement> t : model.getAsJsonObject("textures").entrySet()) h.assertTrue(BspWeapons.class.getResource(assets + "textures/" + t.getValue().getAsString().split(":")[1] + ".png") != null, m + " has its picture " + t.getValue());
        }
        JsonObject shapes = read(assets + "turret_shapes.json").getAsJsonObject("shapes");
        List<String> drawn = List.of("factory.ring", "factory.arm", "factory.tip", "factory.slat.0", "factory.slat.1", "factory.slat.2", "factory.slat.3", "factory.slat.4", "factory.slat.5");
        h.assertTrue(shapes.keySet().stream().filter(s -> s.startsWith("factory.")).collect(java.util.stream.Collectors.toSet()).equals(Set.copyOf(drawn)), "each shape it draws is there, and none is left unused: " + shapes.keySet());
        h.succeed();
    }

    private static JsonObject read(String at) {
        return JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(BspWeapons.class.getResourceAsStream(at), at), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_factory_and_its_upgrades_are_made_on_the_table(GameTestHelper h) {
        ItemStack plate = of(item(TurretComponent.TURRET_PLATE), 1), motor = of(item(TurretComponent.SERVO_MOTOR), 1), board = of(item(TurretComponent.CONTROL_BOARD), 1), coil = of(item(TurretComponent.FIELD_COIL), 1), emitter = of(item(TurretComponent.EMITTER), 1);
        ItemStack glass = of(Items.GLASS, 1), gold = of(Items.GOLD_INGOT, 1), dust = of(Items.REDSTONE, 1), core = ModItems.WEAPON_CORE.get().of(2);
        ItemStack made = CraftingGameTests.craft(h, plate, glass, plate, motor, board, motor, plate, core, plate);
        h.assertTrue(made.is(ModItems.SECOND_LINE.get()) && made.getCount() == 1, "the Second Line: " + made);
        h.assertTrue(CraftingGameTests.craft(h, plate, glass, plate, motor, board, motor, plate, ModItems.WEAPON_CORE.get().of(1), plate).isEmpty(), "not from a Tier I Core");
        made = CraftingGameTests.craft(h, gold, dust, gold, coil, emitter, coil, gold, dust, gold);
        h.assertTrue(made.is(ModItems.SPEED_UPGRADE.get()) && made.getCount() == 1, "the Speed Upgrade: " + made);
        // the factory takes steel, which only other mods add: its recipe is read, and made where some mod does
        JsonObject recipe = read("/data/" + BspWeapons.MODID + "/recipes/component_factory.json");
        h.assertTrue(recipe.get("pattern").toString().equals("[\"SGS\",\"PCP\",\"SRS\"]") && recipe.getAsJsonObject("key").getAsJsonObject("S").get("tag").getAsString().equals("forge:ingots/steel"), "four steel at its corners: " + recipe);
        Need steel = Need.ofTag("forge:ingots/steel", 1);
        if (steel.obtainable()) {
            ItemStack s = steel.ingredient().getItems()[0].copyWithCount(1), piston = of(Items.PISTON, 1);
            made = CraftingGameTests.craft(h, s, glass, s, piston, core, piston, s, of(Items.REDSTONE_BLOCK, 1), s);
            h.assertTrue(made.is(ModItems.COMPONENT_FACTORY.get()) && made.getCount() == 1, "the factory: " + made);
        }
        h.succeed();
    }
}
