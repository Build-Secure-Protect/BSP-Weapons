package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_core.api.BspRaidKits;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.CoreItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.machine.EmpMachines;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity;
import com.mrgregles.bsp_weapons.network.TurretAssemblerActionPacket;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.RingBay;
import com.mrgregles.bsp_weapons.turret.TurretAssembly;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlock;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerMenu;
import com.mrgregles.bsp_weapons.turret.TurretFitting;
import com.mrgregles.bsp_weapons.turret.TurretLook;
import com.mrgregles.bsp_weapons.turret.TurretPattern;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * WP-18d, the Turret Assembler (D742 to D749): what each slot takes, what a build needs and draws, how long the arms work, what
 * TAKE APART gives back, an EMP, a break and a save in the middle of a job, the eight spaces it stands in, who may press its
 * keys, and that every turret there can be is drawn from shapes there are.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretAssemblerGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos AT = new BlockPos(4, 2, 5);

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack part(String type, String metal, Rarity roll) {
        return ModItems.part(id(type)).of(id(metal), roll);
    }

    private static ItemStack part(String type) {
        return part(type, "iron", Rarity.NORMAL);
    }

    private static TurretAssemblerBlockEntity machine(GameTestHelper h, BlockPos at) {
        TurretAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        return (TurretAssemblerBlockEntity) h.getBlockEntity(at);
    }

    /** An Engram, a Tier III Core and five parts with rolls of their own: a heavy turret with two barrels, a Feed and a shield. */
    private static void fill(ItemStackHandler inv) {
        inv.setStackInSlot(TurretAssembly.ENGRAM, new ItemStack(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get()));
        inv.setStackInSlot(TurretAssembly.CORE, ModItems.WEAPON_CORE.get().of(3));
        inv.setStackInSlot(TurretAssembly.CHASSIS, part("heavy_turret_chassis", "tetrium", Rarity.RARE));
        inv.setStackInSlot(TurretAssembly.BARREL, part("turret_laser_barrel", "iron", Rarity.EPIC));
        inv.setStackInSlot(TurretAssembly.SECOND, part("turret_laser_barrel", "copper", Rarity.NORMAL));
        inv.setStackInSlot(TurretAssembly.FEED, part("turret_feed", "iron", Rarity.S));
        inv.setStackInSlot(TurretAssembly.SHIELD, part("turret_barrel_shield", "iron", Rarity.NORMAL));
    }

    private static final int PARTS = 5;

    private static List<ItemStack> copy(ItemStackHandler inv) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < inv.getSlots(); i++) out.add(inv.getStackInSlot(i).copy());
        return out;
    }

    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return a.size() == b.size();
    }

    /** The last word of a refusal's key, or its plain sentence. */
    private static String why(Component c) {
        if (c == null) return "";
        return c.getContents() instanceof TranslatableContents t ? t.getKey().substring(t.getKey().lastIndexOf('.') + 1) : c.getString();
    }

    private static void work(TurretAssemblerBlockEntity be, int ticks) {
        for (int i = 0; i < ticks; i++) be.serverTick();
    }

    // ---- the slots

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void each_slot_takes_its_own_kind_and_nothing_of_a_raid_kits(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TurretAssemblerMenu menu = new TurretAssemblerMenu(1, p.getInventory(), be);
        Object[][] goes = {{"heavy_turret_chassis", Set.of(TurretAssembly.CHASSIS)}, {"turret_scatter_autocannon_barrel", Set.of(TurretAssembly.BARREL, TurretAssembly.SECOND)}, {"turret_siege_bore", Set.of(TurretAssembly.SECOND)},
                {"turret_feed", Set.of(TurretAssembly.FEED)}, {"turret_drive", Set.of(TurretAssembly.DRIVE)}, {"turret_sensor", Set.of(TurretAssembly.SENSOR)}, {"light_turret_armour", Set.of(TurretAssembly.ARMOUR)},
                {"turret_full_shield", Set.of(TurretAssembly.SHIELD)}, {"focused_barrel", Set.of()}};
        List<ItemStack> stacks = new ArrayList<>();
        List<Set<?>> slots = new ArrayList<>();
        for (Object[] g : goes) {
            stacks.add(part((String) g[0]));
            slots.add((Set<?>) g[1]);
        }
        stacks.add(new ItemStack(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get()));
        slots.add(Set.of(TurretAssembly.ENGRAM));
        stacks.add(ModItems.WEAPON_CORE.get().of(2));
        slots.add(Set.of(TurretAssembly.CORE));
        fill(be.items());
        TurretSpec spec = TurretAssembly.preview(be.items());
        stacks.add(ModItems.ANTI_PERSONNEL_TURRET.get().of(spec));
        slots.add(Set.of(TurretAssembly.OUTPUT));
        stacks.add(new ItemStack(ModItems.ENGRAMS.get(0).get()));
        slots.add(Set.of());
        stacks.add(new ItemStack(Items.IRON_INGOT));
        slots.add(Set.of());
        be.clearContent();
        for (int i = 0; i < stacks.size(); i++) for (int s = 0; s < TurretAssembly.SLOTS; s++) {
            boolean takes = slots.get(i).contains(s);
            h.assertTrue(menu.getSlot(s).mayPlace(stacks.get(i)) == takes, stacks.get(i) + " in slot " + s + ": " + takes);
            ItemStack kit = stacks.get(i).copy();
            CompoundTag mark = new CompoundTag();
            mark.putString("kit", "test");
            kit.getOrCreateTag().put(BspRaidKits.MARK_TAG, mark);
            h.assertTrue(BspRaidKits.isKitItem(kit) && !menu.getSlot(s).mayPlace(kit), "a raid kit's " + kit + " stays out of slot " + s);
        }
        for (Direction side : Direction.values()) h.assertTrue(!be.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(), "no pipe reaches its slots from " + side);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void a_shift_click_puts_one_in_each_slot_it_fits_and_nothing_is_lost(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        h.assertTrue(be.items().insertItem(TurretAssembly.FEED, part("turret_feed").copyWithCount(5), true).getCount() == 4, "a slot holds one");
        p.getInventory().clearContent();
        p.getInventory().setItem(9, part("turret_laser_barrel").copyWithCount(5));
        TurretAssemblerMenu menu = new TurretAssemblerMenu(1, p.getInventory(), be);
        int from = TurretAssembly.SLOTS;
        menu.quickMoveStack(p, from);
        h.assertTrue(be.items().getStackInSlot(TurretAssembly.BARREL).getCount() == 1 && be.items().getStackInSlot(TurretAssembly.SECOND).isEmpty() && menu.getSlot(from).getItem().getCount() == 4, "one barrel goes in: " + copy(be.items()));
        menu.quickMoveStack(p, from);
        menu.quickMoveStack(p, from);
        h.assertTrue(be.items().getStackInSlot(TurretAssembly.SECOND).getCount() == 1 && menu.getSlot(from).getItem().getCount() == 3, "a second beside it, and no third");
        menu.quickMoveStack(p, TurretAssembly.BARREL);
        h.assertTrue(be.items().getStackInSlot(TurretAssembly.BARREL).isEmpty() && p.getInventory().countItem(part("turret_laser_barrel").getItem()) == 4, "and one comes back out: " + p.getInventory().countItem(part("turret_laser_barrel").getItem()));
        h.succeed();
    }

    // ---- building

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void a_build_is_refused_for_each_thing_it_lacks_and_takes_nothing(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT);
        ItemStackHandler inv = be.items();
        int charge = TurretAssembly.charge(PARTS);
        h.assertTrue(charge == 5000 && be.energy().getMaxEnergyStored() == 20000, "a thousand FE a part out of twenty: " + charge);
        String[] want = {"no_engram", "no_chassis", "no_barrel", "no_core"};
        int[] empty = {TurretAssembly.ENGRAM, TurretAssembly.CHASSIS, TurretAssembly.BARREL, TurretAssembly.CORE};
        for (int i = 0; i < want.length; i++) {
            fill(inv);
            be.energy().set(charge);
            inv.setStackInSlot(empty[i], ItemStack.EMPTY);
            if (empty[i] == TurretAssembly.BARREL) inv.setStackInSlot(TurretAssembly.SECOND, ItemStack.EMPTY);
            refused(h, be, want[i]);
        }
        fill(inv);
        be.energy().set(charge - 1);
        refused(h, be, "no_charge");
        be.energy().set(charge);
        inv.setStackInSlot(TurretAssembly.OUTPUT, ModItems.ANTI_PERSONNEL_TURRET.get().of(TurretAssembly.preview(inv)));
        refused(h, be, "out_full");
        inv.setStackInSlot(TurretAssembly.OUTPUT, ItemStack.EMPTY);
        // too heavy for its chassis, and barrels of two sorts: the rules of every turret, in their own words
        inv.setStackInSlot(TurretAssembly.CHASSIS, part("light_turret_chassis"));
        refused(h, be, "Too heavy");
        inv.setStackInSlot(TurretAssembly.CHASSIS, part("heavy_turret_chassis"));
        inv.setStackInSlot(TurretAssembly.SECOND, part("turret_autocannon_barrel"));
        refused(h, be, "Its barrels");
        fill(inv);
        h.assertTrue(why(be.run(7)).equals("no_operation") && !be.working(), "there is no other operation");
        h.assertTrue(be.run(TurretAssembly.OP_BUILD) == null && be.working(), "and with everything there it starts");
        h.succeed();
    }

    private static void refused(GameTestHelper h, TurretAssemblerBlockEntity be, String want) {
        List<ItemStack> before = copy(be.items());
        int charge = be.energy().getEnergyStored();
        String why = why(be.run(TurretAssembly.OP_BUILD));
        h.assertTrue(why.startsWith(want), "refused for " + want + ": " + why);
        h.assertTrue(!be.working() && same(before, copy(be.items())) && be.energy().getEnergyStored() == charge, want + ": and nothing was taken");
    }

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void a_build_draws_its_charge_at_once_and_gives_the_turret_when_the_arms_are_done(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT);
        ItemStackHandler inv = be.items();
        fill(inv);
        be.energy().set(12000);
        TurretSpec want = TurretAssembly.preview(inv);
        h.assertTrue(want.parts().size() == PARTS && want.coreTier() == 3 && TurretValidation.isValid(want), "a whole build: " + want);
        h.assertTrue(be.run(TurretAssembly.OP_BUILD) == null, "it starts");
        h.assertTrue(be.energy().getEnergyStored() == 7000, "the whole charge is drawn at the start: " + be.energy().getEnergyStored());
        for (int s = 1; s < TurretAssembly.SLOTS; s++) h.assertTrue(inv.getStackInSlot(s).isEmpty(), "the Core and the parts are taken, and OUT is empty: slot " + s);
        h.assertTrue(!inv.getStackInSlot(TurretAssembly.ENGRAM).isEmpty(), "the Engram stays");
        h.assertTrue(be.ticksTotal() == 32 * PARTS, "32 ticks a part: " + be.ticksTotal());
        // while the arms work both keys wait and no slot but the Engram's takes anything
        h.assertTrue(why(be.run(TurretAssembly.OP_BUILD)).equals("busy") && why(be.run(TurretAssembly.OP_TAKE_APART)).equals("busy"), "both keys wait");
        h.assertTrue(!inv.isItemValid(TurretAssembly.CHASSIS, part("heavy_turret_chassis")) && !inv.isItemValid(TurretAssembly.CORE, ModItems.WEAPON_CORE.get().of(1)) && inv.isItemValid(TurretAssembly.ENGRAM, new ItemStack(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get())), "the slots wait too");
        work(be, 32 * PARTS - 1);
        h.assertTrue(be.working() && inv.getStackInSlot(TurretAssembly.OUTPUT).isEmpty(), "nothing is in OUT a tick before the end");
        work(be, 1);
        ItemStack made = inv.getStackInSlot(TurretAssembly.OUTPUT);
        h.assertTrue(!be.working() && made.is(ModItems.ANTI_PERSONNEL_TURRET.get()) && made.getCount() == 1 && want.equals(TurretItem.specOf(made)), "then the turret, each part with its own roll: " + made.getTag());
        h.assertTrue(be.energy().getEnergyStored() == 7000, "and no more was drawn");
        work(be, 200);
        h.assertTrue(inv.getStackInSlot(TurretAssembly.OUTPUT).getCount() == 1, "one turret and no more");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void taking_apart_is_free_and_gives_back_the_core_and_every_part(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT);
        ItemStackHandler inv = be.items();
        fill(inv);
        List<ItemStack> before = copy(inv);
        TurretSpec spec = TurretAssembly.preview(inv);
        h.assertTrue(why(be.run(TurretAssembly.OP_TAKE_APART)).equals("no_turret"), "with nothing in OUT there is nothing to take apart");
        ItemStack turret = ModItems.ANTI_PERSONNEL_TURRET.get().of(spec);
        inv.setStackInSlot(TurretAssembly.OUTPUT, turret.copy());
        h.assertTrue(why(be.run(TurretAssembly.OP_TAKE_APART)).equals("slots_full"), "not over what is in the slots");
        for (int s = TurretAssembly.CORE; s <= TurretAssembly.SHIELD; s++) inv.setStackInSlot(s, ItemStack.EMPTY);
        inv.setStackInSlot(TurretAssembly.ARMOUR, part("light_turret_armour"));
        h.assertTrue(why(be.run(TurretAssembly.OP_TAKE_APART)).equals("slots_full"), "nor with a part in a slot it does not fill");
        inv.setStackInSlot(TurretAssembly.ARMOUR, ItemStack.EMPTY);
        inv.setStackInSlot(TurretAssembly.CORE, ModItems.WEAPON_CORE.get().of(5));
        h.assertTrue(why(be.run(TurretAssembly.OP_TAKE_APART)).equals("slots_full"), "nor over another Core");
        inv.setStackInSlot(TurretAssembly.CORE, ItemStack.EMPTY);
        be.energy().set(0);
        h.assertTrue(be.run(TurretAssembly.OP_TAKE_APART) == null && be.takingApart(), "it needs no power");
        h.assertTrue(inv.getStackInSlot(TurretAssembly.OUTPUT).isEmpty() && be.ticksTotal() == 32 * PARTS, "the turret is taken and the arms work as long as for a build");
        work(be, 32 * PARTS - 1);
        h.assertTrue(inv.getStackInSlot(TurretAssembly.CHASSIS).isEmpty(), "nothing is back before the end");
        work(be, 1);
        h.assertTrue(same(before, copy(inv)), "the Core and every part are back, each with its roll: " + copy(inv));
        // a lone barrel and its bore go back where a build has them
        TurretSpec bore = new TurretSpec(spec.pattern(), 1, List.of(PartItem.specOf(part("heavy_turret_chassis")), PartItem.specOf(part("turret_autocannon_barrel")), PartItem.specOf(part("turret_siege_bore"))));
        ItemStackHandler other = new ItemStackHandler(TurretAssembly.SLOTS);
        TurretAssembly.giveBack(other, bore, 0);
        h.assertTrue(PartItem.specOf(other.getStackInSlot(TurretAssembly.BARREL)).kind() == PartKind.TURRET_BARREL && PartItem.specOf(other.getStackInSlot(TurretAssembly.SECOND)).kind() == PartKind.BORE, "the bore beside its barrel");
        h.succeed();
    }

    /** What a tag says is not trusted: a turret nobody could have built gives nothing back. */
    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void a_turret_with_a_forged_build_is_not_taken_apart(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT);
        PartSpec chassis = PartItem.specOf(part("heavy_turret_chassis")), barrel = PartItem.specOf(part("turret_laser_barrel")), armour = PartItem.specOf(part("heavy_turret_armour")), shield = PartItem.specOf(part("turret_full_shield"));
        ResourceLocation pattern = ModItems.ANTI_PERSONNEL_TURRET.get().pattern();
        List<TurretSpec> forged = List.of(new TurretSpec(pattern, 9, List.of(chassis, barrel)), new TurretSpec(pattern, 1, List.of(chassis, barrel, barrel, barrel)), new TurretSpec(pattern, 1, List.of(chassis, barrel, armour, armour)),
                new TurretSpec(pattern, 1, List.of(barrel)), new TurretSpec(id("no_such_turret"), 1, List.of(chassis, barrel)), new TurretSpec(pattern, 1, List.of(chassis, barrel, barrel, armour, shield, PartItem.specOf(part("turret_feed")))));
        for (TurretSpec f : forged) {
            be.items().setStackInSlot(TurretAssembly.OUTPUT, ModItems.ANTI_PERSONNEL_TURRET.get().of(f));
            h.assertTrue(why(be.run(TurretAssembly.OP_TAKE_APART)).equals("not_ours") && !be.working(), "refused: " + f);
        }
        be.items().setStackInSlot(TurretAssembly.OUTPUT, new ItemStack(ModItems.ANTI_PERSONNEL_TURRET.get()));
        h.assertTrue(why(be.run(TurretAssembly.OP_TAKE_APART)).equals("no_turret"), "and one with no build is no turret");
        h.succeed();
    }

    // ---- in the middle of a job

    @GameTest(template = EMPTY, batch = "turret_assembler", timeoutTicks = 400)
    public void an_emp_holds_a_build_where_it_is_and_it_goes_on_afterwards(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT);
        ItemStackHandler inv = be.items();
        BlockPos abs = h.absolutePos(AT);
        fill(inv);
        be.energy().set(5000);
        EmpStops.stop(h.getLevel(), abs, 5);
        h.assertTrue(why(be.run(TurretAssembly.OP_BUILD)).equals("stopped") && be.energy().getEnergyStored() == 5000, "nothing starts while it is stopped");
        int[] at = {0, 0};
        h.startSequence().thenIdle(8).thenExecute(() -> {
            h.assertTrue(be.run(TurretAssembly.OP_BUILD) == null, "afterwards it starts");
        }).thenIdle(20).thenExecute(() -> {
            at[0] = be.ticksLeft();
            h.assertTrue(at[0] < 32 * PARTS && at[0] > 32 * PARTS - 30, "the arms are at work by themselves: " + at[0]);
            EmpStops.stop(h.getLevel(), abs, 40);
            h.assertTrue(be.stopped() && be.getUpdateTag().getInt("Stopped") == 40, "and clients are told how long it is held: " + be.getUpdateTag().getInt("Stopped"));
        }).thenIdle(30).thenExecute(() -> {
            h.assertTrue(at[0] - be.ticksLeft() <= 1 && be.working(), "held, the job stands where it was: " + at[0] + " and " + be.ticksLeft());
            for (int s = 1; s < TurretAssembly.SLOTS; s++) h.assertTrue(inv.getStackInSlot(s).isEmpty(), "and nothing has come of it yet");
        }).thenWaitUntil(() -> h.assertTrue(TurretItem.specOf(inv.getStackInSlot(TurretAssembly.OUTPUT)) != null, "the turret is finished afterwards")).thenSucceed();
    }

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void broken_at_work_it_drops_the_core_and_every_part_once(GameTestHelper h) {
        h.runAfterDelay(20, () -> { // things on the ground can be counted once the server has loaded what lies there
            TestPlayers.removeMobs(h);
            for (int part = 0; part <= TurretAssemblerBlock.PARTS; part++) for (boolean apart : new boolean[]{false, true}) {
                TurretAssemblerBlockEntity be = machine(h, AT);
                BlockPos abs = h.absolutePos(AT);
                fill(be.items());
                TurretSpec spec = TurretAssembly.preview(be.items());
                List<ItemStack> want = new ArrayList<>(copy(be.items()).stream().filter(s -> !s.isEmpty()).toList()); // the Engram, the Core and the parts as they went in
                want.add(new ItemStack(ModItems.TURRET_ASSEMBLER.get()));
                be.energy().set(5000);
                if (apart) {
                    for (int s = TurretAssembly.CORE; s <= TurretAssembly.SHIELD; s++) be.items().setStackInSlot(s, ItemStack.EMPTY);
                    be.items().setStackInSlot(TurretAssembly.OUTPUT, ModItems.ANTI_PERSONNEL_TURRET.get().of(spec));
                }
                h.assertTrue(be.run(apart ? TurretAssembly.OP_TAKE_APART : TurretAssembly.OP_BUILD) == null, "at work");
                work(be, 40);
                h.getLevel().destroyBlock(TurretAssemblerBlock.partPos(abs, Direction.SOUTH, part), true);
                AABB around = TurretAssemblerBlock.box(abs, Direction.SOUTH).inflate(2.5);
                List<ItemStack> left = h.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().map(ItemEntity::getItem).toList();
                String what = "broken by space " + part + (apart ? ", taking apart: " : ", building: ") + left;
                h.assertTrue(left.size() == want.size() && left.stream().allMatch(s -> s.getCount() == 1), what);
                for (ItemStack w : want) h.assertTrue(left.stream().filter(s -> ItemStack.matches(s, w)).count() == want.stream().filter(s -> ItemStack.matches(s, w)).count(), what + ": " + w);
                for (int s = 0; s <= TurretAssemblerBlock.PARTS; s++) h.assertTrue(h.getLevel().getBlockState(TurretAssemblerBlock.partPos(abs, Direction.SOUTH, s)).isAir(), "every space is empty: " + s);
                h.getLevel().getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void a_job_is_saved_with_the_machine_and_moved_with_it(GameTestHelper h) {
        h.runAfterDelay(20, () -> { // things on the ground can be counted once the server has loaded what lies there
            TestPlayers.removeMobs(h);
            TurretAssemblerBlockEntity be = machine(h, AT);
            fill(be.items());
            TurretSpec spec = TurretAssembly.preview(be.items());
            be.energy().set(9000);
            be.run(TurretAssembly.OP_BUILD);
            work(be, 50);
            TurretAssemblerBlockEntity loaded = new TurretAssemblerBlockEntity(be.getBlockPos(), be.getBlockState());
            loaded.load(be.saveWithoutMetadata());
            h.assertTrue(spec.equals(loaded.job()) && loaded.ticksLeft() == 32 * PARTS - 50 && loaded.ticksTotal() == 32 * PARTS && !loaded.takingApart() && loaded.energy().getEnergyStored() == 4000, "the job, its time and the charge: " + loaded.ticksLeft());
            h.assertTrue(!loaded.items().getStackInSlot(TurretAssembly.ENGRAM).isEmpty(), "and the slots");
            // what a client hears names the turret and the time, and never the slots
            CompoundTag heard = be.getUpdateTag();
            h.assertTrue(heard.contains("Job") && heard.getInt("TicksLeft") == 32 * PARTS - 50 && !heard.contains("Items"), "a client is told of the job alone: " + heard.getAllKeys());
            // an operator's clone … move takes it all along and leaves nothing behind
            BlockPos abs = h.absolutePos(AT), a = abs.offset(0, 0, -1), b = abs.offset(1, 1, 0), to = a.offset(0, 6, 0);
            String command = "clone " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " replace move";
            int moved = h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput(), command);
            h.assertTrue(moved == 8, "eight blocks moved: " + moved);
            List<ItemEntity> left = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a, b).inflate(2));
            h.assertTrue(left.isEmpty(), "nothing was dropped: " + left.stream().map(e -> e.getItem().toString()).toList());
            h.assertTrue(h.getLevel().getBlockEntity(abs.above(6)) instanceof TurretAssemblerBlockEntity there && spec.equals(there.job()), "the job goes on at the other spot");
            for (int s = 0; s <= TurretAssemblerBlock.PARTS; s++) {
                h.assertTrue(h.getLevel().getBlockState(TurretAssemblerBlock.partPos(abs, Direction.SOUTH, s)).isAir(), "the old spot is empty");
                h.assertTrue(!h.getLevel().getBlockState(TurretAssemblerBlock.partPos(abs.above(6), Direction.SOUTH, s)).isAir(), "and all eight stand at the other");
            }
            h.succeed();
        });
    }

    // ---- the block

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void it_stands_in_eight_spaces_and_only_where_all_are_free(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        TurretAssemblerBlock block = (TurretAssemblerBlock) ModBlocks.TURRET_ASSEMBLER.get();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Set<BlockPos> spaces = new HashSet<>();
            BlockPos abs = h.absolutePos(new BlockPos(10, 2, 10));
            for (int part = 0; part <= TurretAssemblerBlock.PARTS; part++) {
                BlockPos at = TurretAssemblerBlock.partPos(abs, facing, part);
                spaces.add(at);
                h.assertTrue(TurretAssemblerBlock.mainPos(at, facing, part).equals(abs), facing + ", space " + part + " knows its main block");
            }
            AABB box = TurretAssemblerBlock.box(abs, facing);
            h.assertTrue(spaces.size() == 8 && box.getXsize() == 2 && box.getYsize() == 2 && box.getZsize() == 2, facing + ": two by two by two");
            for (BlockPos at : spaces) h.assertTrue(box.contains(Vec3.atCenterOf(at)), facing + ": the box holds " + at);
            // a player who looks at its front puts it down, unless any of the other seven spaces is taken
            p.moveTo(abs.getX() + 0.5 + facing.getStepX() * 6, abs.getY(), abs.getZ() + 0.5 + facing.getStepZ() * 6, facing.getOpposite().toYRot(), 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TURRET_ASSEMBLER.get()));
            BlockPlaceContext ctx = new BlockPlaceContext(p, InteractionHand.MAIN_HAND, p.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
            var state = block.getStateForPlacement(ctx);
            h.assertTrue(state != null && state.getValue(TurretAssemblerBlock.FACING) == facing, facing + ": its console faces the player: " + state);
            for (int part = 1; part <= TurretAssemblerBlock.PARTS; part++) {
                BlockPos at = TurretAssemblerBlock.partPos(abs, facing, part);
                h.getLevel().setBlock(at, Blocks.STONE.defaultBlockState(), 3);
                h.assertTrue(block.getStateForPlacement(ctx) == null, facing + ": not with stone in space " + part);
                h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            }
            h.getLevel().setBlock(abs, state, 3);
            block.setPlacedBy(h.getLevel(), abs, state, p, p.getMainHandItem());
            TurretAssemblerBlockEntity be = (TurretAssemblerBlockEntity) h.getLevel().getBlockEntity(abs);
            be.energy().set(0);
            for (int part = 1; part <= TurretAssemblerBlock.PARTS; part++) {
                BlockPos at = TurretAssemblerBlock.partPos(abs, facing, part);
                BlockEntity there = h.getLevel().getBlockEntity(at);
                h.assertTrue(there instanceof MachinePartBlockEntity && !EmpMachines.isMachine(there), facing + ": space " + part + " is filled, and an EMP counts the machine once: " + there);
                IEnergyStorage store = there.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElse(null);
                h.assertTrue(store != null && store.receiveEnergy(5000, false) == 1000 && be.energy().getEnergyStored() == 1000 * part, facing + ": a cable on space " + part + " fills it, a thousand at a time: " + be.energy().getEnergyStored());
                h.assertTrue(!store.canExtract() && store.extractEnergy(100, false) == 0, "and takes nothing out");
            }
            h.assertTrue(EmpMachines.isMachine(be), "the main block is the machine");
            h.getLevel().destroyBlock(abs, false);
            for (BlockPos at : spaces) h.assertTrue(h.getLevel().getBlockState(at).isAir(), facing + ": all eight go together");
        }
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(10, 2, 10))).inflate(4)).forEach(ItemEntity::discard);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void its_keys_work_for_who_has_its_screen_open_and_in_reach(GameTestHelper h) {
        TurretAssemblerBlockEntity be = machine(h, AT), other = machine(h, new BlockPos(10, 2, 5));
        BlockPos abs = h.absolutePos(AT);
        for (TurretAssemblerBlockEntity m : List.of(be, other)) {
            fill(m.items());
            m.energy().set(5000);
        }
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        p.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 2.5);
        TurretAssemblerActionPacket build = new TurretAssemblerActionPacket(abs, TurretAssembly.OP_BUILD);
        build.apply(p);
        h.assertTrue(!be.working(), "not with no screen open");
        p.containerMenu = new TurretAssemblerMenu(1, p.getInventory(), other);
        build.apply(p);
        h.assertTrue(!be.working() && !other.working(), "not with another machine's open");
        p.containerMenu = new TurretAssemblerMenu(1, p.getInventory(), be);
        p.moveTo(abs.getX() + 40.5, abs.getY(), abs.getZ() + 2.5);
        build.apply(p);
        h.assertTrue(!be.working(), "not from out of reach");
        p.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 2.5);
        h.assertTrue(build.apply(p) == null && be.working() && !other.working(), "with its screen open and in reach it starts");
        h.assertTrue(why(build.apply(p)).equals("busy"), "and a refusal comes back to be told");
        p.containerMenu = p.inventoryMenu;
        h.succeed();
    }

    // ---- the screen's fitting

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void a_clicked_part_goes_to_its_slot_and_pushes_out_what_it_replaces(GameTestHelper h) {
        TurretPattern pattern = WeaponData.turret(ModItems.ANTI_PERSONNEL_TURRET.get().pattern());
        PartSpec heavy = PartItem.specOf(part("heavy_turret_chassis")), light = PartItem.specOf(part("light_turret_chassis")), laser = PartItem.specOf(part("turret_laser_barrel")),
                laser2 = PartItem.specOf(part("turret_laser_barrel", "copper", Rarity.RARE)), cannon = PartItem.specOf(part("turret_autocannon_barrel")), bore = PartItem.specOf(part("turret_siege_bore")),
                plates = PartItem.specOf(part("heavy_turret_armour")), shield = PartItem.specOf(part("turret_full_shield")), feed = PartItem.specOf(part("turret_feed"));
        PartSpec[] none = new PartSpec[TurretAssembly.SLOTS];
        h.assertTrue(TurretFitting.fit(pattern, none, laser).why().startsWith("Start with a chassis"), "a chassis comes first");
        PartSpec[] b = fit(h, pattern, none, heavy, TurretAssembly.CHASSIS);
        h.assertTrue(none[TurretAssembly.CHASSIS] == null, "the build it was asked about is left as it was");
        b = fit(h, pattern, b, laser, TurretAssembly.BARREL);
        PartSpec[] two = fit(h, pattern, b, laser2, TurretAssembly.SECOND);
        h.assertTrue(two[TurretAssembly.BARREL] == laser, "a second of the same sort stands beside the first");
        h.assertTrue(TurretFitting.fit(pattern, two, laser).why() != null, "and there is no third");
        PartSpec[] swapped = fit(h, pattern, two, cannon, TurretAssembly.BARREL);
        h.assertTrue(swapped[TurretAssembly.SECOND] == null, "one of another sort takes the place of both");
        PartSpec[] bored = fit(h, pattern, two, bore, TurretAssembly.SECOND);
        bored = fit(h, pattern, bored, cannon, TurretAssembly.BARREL);
        h.assertTrue(bored[TurretAssembly.SECOND] == bore, "but leaves a Siege Bore");
        bored = fit(h, pattern, bored, cannon, TurretAssembly.BARREL);
        h.assertTrue(bored[TurretAssembly.SECOND] == bore, "as does another of the same sort");
        PartSpec[] full = fit(h, pattern, two, plates, TurretAssembly.ARMOUR); // 60 of 80
        full = fit(h, pattern, full, shield, TurretAssembly.SHIELD); // 80 of 80
        h.assertTrue(Objects.requireNonNull(TurretFitting.fit(pattern, full, feed).why()).startsWith("Too heavy"), "no more than the chassis carries");
        h.assertTrue(TurretFitting.fit(pattern, full, light).why() != null, "nor a lighter chassis under it");
        h.assertTrue(TurretFitting.fit(pattern, b, PartItem.specOf(part("focused_barrel"))).why() != null, "and no gun's part");
        // the screen shows figures of a build before it is whole: they are numbers, and none of them below nothing
        for (PartSpec[] some : List.of(none, fit(h, pattern, none, light, TurretAssembly.CHASSIS), b, full)) for (ResourceLocation of : List.of(pattern.id(), id("unknown"))) {
            com.mrgregles.bsp_weapons.turret.TurretSheet sheet = com.mrgregles.bsp_weapons.turret.TurretCalculator.compute(new TurretSpec(of, 1, TurretFitting.list(some)));
            for (com.mrgregles.bsp_weapons.parts.Stat stat : com.mrgregles.bsp_weapons.parts.Stat.values()) h.assertTrue(Double.isFinite(sheet.get(stat)) && sheet.get(stat) >= 0, stat + " of " + of + " is a number: " + sheet.get(stat));
            h.assertTrue(Double.isFinite(sheet.damagePerSecond()) && sheet.damagePerSecond() >= 0 && sheet.weight() >= 0, "and its damage a second: " + sheet.damagePerSecond());
        }
        h.succeed();
    }

    private static PartSpec[] fit(GameTestHelper h, TurretPattern pattern, PartSpec[] now, PartSpec part, int slot) {
        TurretFitting.Result r = TurretFitting.fit(pattern, now, part);
        h.assertTrue(r.why() == null && r.slot() == slot && r.parts()[slot] == part, part + " goes to slot " + slot + ": " + r.slot() + " " + r.why());
        return r.parts();
    }

    // ---- the look

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void every_turret_is_drawn_from_shapes_there_are(GameTestHelper h) {
        JsonObject all = JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(BspWeapons.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/turret_shapes.json")), StandardCharsets.UTF_8)).getAsJsonObject();
        Set<String> shapes = all.getAsJsonObject("shapes").keySet(), used = new HashSet<>();
        for (var t : all.getAsJsonArray("textures")) h.assertTrue(BspWeapons.class.getResource("/assets/" + BspWeapons.MODID + "/textures/item/" + t.getAsString() + ".png") != null, "the texture " + t);
        for (var p : ModItems.PARTS) if (p.get().kind().turret()) h.assertTrue(all.getAsJsonObject("held").has(p.getId().getPath()), "the claw knows the size of " + p.getId());
        String[] kinds = {null, "turret_feed", "turret_drive", "turret_sensor", "light_turret_armour", "heavy_turret_armour", "turret_full_shield", "turret_barrel_shield"};
        int[] count = {0};
        for (String chassis : new String[]{"heavy_turret_chassis", "light_turret_chassis"}) for (String gun : new String[]{"laser", "autocannon"}) for (String sort : new String[]{"", "focused_", "scatter_"}) for (int guns = 0; guns < 4; guns++) for (String kind : kinds) {
            List<PartSpec> parts = new ArrayList<>(List.of(PartItem.specOf(part(chassis))));
            PartSpec barrel = PartItem.specOf(part("turret_" + sort + gun + "_barrel"));
            if (guns > 0) parts.add(barrel);
            if (guns == 2) parts.add(barrel);
            if (guns == 3) parts.add(PartItem.specOf(part("turret_siege_bore")));
            if (kind != null) parts.add(PartItem.specOf(part(kind)));
            TurretSpec spec = new TurretSpec(id("anti_personnel_turret"), 1, parts);
            for (boolean far : new boolean[]{false, true}) {
                int[] barrels = {0};
                TurretLook.compose(spec, 0.4, 0.2, 1, far, true, (shape, at) -> {
                    h.assertTrue(shapes.contains(shape), "there is a shape " + shape);
                    h.assertTrue(at.isFinite(), shape + " has a place");
                    used.add(shape);
                    if (shape.matches(".*(laser|cannon)[012]|.*far\\.barrel")) barrels[0]++;
                    count[0]++;
                });
                h.assertTrue(barrels[0] == (guns == 2 ? 2 : Math.min(1, guns)), "each barrel is drawn once: " + barrels[0] + " of " + spec);
            }
            TurretLook.shield(spec, 0, 0, (shape, at) -> {
                h.assertTrue(shapes.contains(shape), "there is a shape " + shape);
                used.add(shape);
            });
        }
        String[] with = {null, "cutting_lens_1", "cutting_lens_2", "cutting_lens_3", "auto_loader", "coolant_jacket", "siege_drive", "rangefinder", "light_siege_armour", "heavy_siege_armour", "full_siege_shield", "siege_barrel_shield"};
        for (String[] m : new String[][]{{"dreadnought_chassis", "siege_barrel"}, {"dreadnought_chassis", "beam_barrel"}, {"artillery_chassis", "siege_barrel"}, {"beam_chassis", "beam_barrel"}}) for (int guns = 0; guns < 4; guns++) for (String kind : with) {
            List<PartSpec> parts = new ArrayList<>(List.of(PartItem.specOf(part(m[0]))));
            for (int i = 0; i < guns; i++) parts.add(PartItem.specOf(part(m[1])));
            if (kind != null) parts.add(PartItem.specOf(part(kind)));
            TurretSpec spec = new TurretSpec(id("siege_turret"), 1, parts);
            TurretLook.Out to = (shape, at) -> {
                h.assertTrue(shapes.contains(shape), "there is a shape " + shape);
                h.assertTrue(at.isFinite(), shape + " has a place");
                used.add(shape);
            };
            for (boolean far : new boolean[]{false, true}) {
                TurretLook.compose(spec, 0.4, 0.2, 1, far, true, to);
                for (double out : new double[]{0, 0.5, 1}) TurretLook.legs(spec, out, far, to);
            }
            TurretLook.folded(spec, to);
            if (guns > 0) TurretLook.shield(spec, 0, 0, to);
        }
        for (String size : new String[]{"small", "large"}) for (String part : new String[]{"rim", "rim.bare", "well", "far", "far.plate", "lamp", "door", "door.bare", "plate", "arm.0", "arm.1", "cut.rim", "cut.rim.bare", "cut.well", "cut.lamp"}) { // what HiddenBaseRenderer draws
            h.assertTrue(shapes.contains("hidden." + size + "." + part), "there is a shape hidden." + size + "." + part);
            used.add("hidden." + size + "." + part);
        }
        for (String part : new String[]{"rim", "rim.bare", "well", "far", "far.plate", "lamp", "door0", "door1", "door2", "door0.bare", "door1.bare", "door2.bare", "plate", "stage0", "stage1", "stage2", "stage3", "collar0", "collar1", "collar2", "collar3"}) { // the largest one's leaves and ram
            h.assertTrue(shapes.contains("hidden.siege." + part), "there is a shape hidden.siege." + part);
            used.add("hidden.siege." + part);
        }
        for (String s : new String[]{"hidden.fit.deploy", "hidden.fit.detect", "alarm.beacon.turner", "alarm.beacon.glass", "alarm.fold.rim", "alarm.fold.rim.worn", "alarm.fold.well", "alarm.fold.petal", "alarm.fold.petal.worn",
                "alarm.fold.head", "alarm.fold.turner", "alarm.fold.glass", "alarm.fold.ram"}) { // and AlarmRenderer
            h.assertTrue(shapes.contains(s), "there is a shape " + s);
            used.add(s);
        }
        for (String s : new String[]{"beacon.turner", "fold.rim", "fold.rim.worn", "fold.well", "fold.petal", "fold.petal.worn", "fold.head", "fold.turner"}) { // what stands for them from further off under a shader pack
            h.assertTrue(shapes.contains("alarm." + s + ".plain"), "there is a plainer shape for alarm." + s);
            used.add("alarm." + s + ".plain");
        }
        for (String s : shapes) h.assertTrue(used.contains(s) || s.startsWith("arm.") || s.startsWith("factory.") || s.startsWith("hub.") || s.equals("door") || s.equals("cube"), "no shape is left unused: " + s);
        // a turret aimed at a point has its barrels along the line to it
        TurretSpec yoke = new TurretSpec(id("anti_personnel_turret"), 1, List.of(PartItem.specOf(part("heavy_turret_chassis")), PartItem.specOf(part("turret_laser_barrel"))));
        Vector3f way = TurretLook.pitch(yoke, 0.7, 0.3).transformDirection(new Vector3f(0, 0, 1));
        h.assertTrue(way.distance(new Vector3f((float) (Math.sin(0.7) * Math.cos(0.3)), (float) Math.sin(0.3), (float) (Math.cos(0.7) * Math.cos(0.3)))) < 1e-4, "turned and raised as asked: " + way);
        TurretLook.compose(new TurretSpec(id("plate"), 0, List.of()), 0, 0, 0, false, true, (shape, at) -> h.assertTrue(shape.equals("yoke.base"), "an empty base is the Yoke's: " + shape));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void the_arms_carry_each_part_from_the_hatch_to_the_turret_and_weld_it(GameTestHelper h) {
        for (int parts : new int[]{2, 8}) for (boolean low : new boolean[]{false, true}) {
            int placed = 0;
            Vector3f[] was = {null, null};
            Set<Integer> carried = new HashSet<>();
            int steps = parts * 320;
            for (int i = 0; i <= steps; i++) {
                float p = (float) i / steps;
                RingBay.Moment m = RingBay.at(p, parts, low, i * 0.015f);
                String at = "at " + p + " of " + parts;
                RingBay.Arm[] arms = {m.carrier(), m.welder()};
                for (int a = 0; a < 2; a++) {
                    // the hand is where the job asks for it: the arm bends and never stretches
                    Vector3f hand = arms[a].hand();
                    h.assertTrue(Math.abs(Math.hypot(hand.x, hand.z) - arms[a].out()) < 0.02 && Math.abs(hand.y - arms[a].high()) < 0.02, at + " arm " + a + " reaches its place: " + hand + " for " + arms[a]);
                    h.assertTrue(hand.y > 3.3, at + " and stays off the deck: " + hand);
                    if (was[a] != null) h.assertTrue(was[a].distance(hand) < 0.75, at + " arm " + a + " moves smoothly: " + was[a].distance(hand));
                    was[a] = hand;
                }
                h.assertTrue(m.placed() >= placed && m.placed() <= parts && m.placed() - placed <= 1, at + " the parts are set one by one");
                placed = m.placed();
                if (m.carried() >= 0) {
                    carried.add(m.carried());
                    h.assertTrue(m.carried() == placed, at + " the claw holds the next part, never one that stands already");
                }
                if (m.weld() > 0) h.assertTrue(m.placed() > 0 && m.carried() < 0, at + " the torch burns on what has been set");
                h.assertTrue(m.carrier().high() > 9 || m.hatch() > 0.99f, at + " the hatch is open while the hand is in it: " + m);
            }
            h.assertTrue(placed == parts && carried.size() == parts, "all " + parts + " are carried and set: " + carried);
        }
        h.assertTrue(RingBay.at(0, 5, false, 0).placed() == 0 && RingBay.at(1, 5, false, 0).placed() == 5 && RingBay.REST.carried() < 0, "nothing at the start, all of it at the end");
        h.succeed();
    }

    /** Its recipe, a Tier II Core among six Tetrium. */
    @GameTest(template = EMPTY, batch = "turret_assembler")
    public void it_is_made_from_six_tetrium_a_piston_a_tier_two_core_and_an_iron_block(GameTestHelper h) {
        Item tetrium = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "tetrium_ingot"));
        ItemStack t = new ItemStack(tetrium), piston = new ItemStack(Items.PISTON), iron = new ItemStack(Items.IRON_BLOCK);
        h.assertTrue(CraftingGameTests.craft(h, t, piston, t, t, ModItems.WEAPON_CORE.get().of(2), t, t, iron, t).is(ModItems.TURRET_ASSEMBLER.get()), "made with a Tier II Core");
        for (int tier : new int[]{1, 3}) h.assertTrue(CraftingGameTests.craft(h, t, piston, t, t, ModItems.WEAPON_CORE.get().of(tier), t, t, iron, t).isEmpty(), "and with no other: " + tier);
        h.assertTrue(CoreItem.tierOf(ModItems.WEAPON_CORE.get().of(2)) == 2, "that Core is Tier II");
        h.succeed();
    }
}
