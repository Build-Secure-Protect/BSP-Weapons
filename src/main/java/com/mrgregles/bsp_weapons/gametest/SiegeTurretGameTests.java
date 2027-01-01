package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.item.SiegeWeight;
import com.mrgregles.bsp_weapons.item.TurretItem;
import com.mrgregles.bsp_weapons.item.TurretWrenchItem;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlock;
import com.mrgregles.bsp_weapons.turret.SiegeTurretBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretAim;
import com.mrgregles.bsp_weapons.turret.TurretAssembly;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlock;
import com.mrgregles.bsp_weapons.turret.TurretAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretBaseBlockEntity;
import com.mrgregles.bsp_weapons.turret.TurretCalculator;
import com.mrgregles.bsp_weapons.turret.TurretHits;
import com.mrgregles.bsp_weapons.turret.TurretSheet;
import com.mrgregles.bsp_weapons.turret.TurretSpec;
import com.mrgregles.bsp_weapons.turret.TurretValidation;
import com.mrgregles.bsp_weapons.turret.TurretWreckEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** WP-21a, the Siege turret: its parts and what they come to (D907, D908, D912, D917), putting it together, carrying, placing and unfolding it (D906), and what it can take. */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class SiegeTurretGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "siege_turret", BUILD = "siege_build";
    /** The main space of one that stands, its front along x. */
    private static final BlockPos AT = new BlockPos(6, 2, 6);
    private static final String D = "dreadnought_chassis", A = "artillery_chassis", B = "beam_chassis", SHELLS = "siege_barrel", BEAM = "beam_barrel";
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

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static TurretSpec spec(String... parts) {
        List<PartSpec> specs = new ArrayList<>();
        for (String p : parts) specs.add(new PartSpec(WeaponData.partType(id(p)).kind(), id(p), id("iron"), Rarity.NORMAL));
        return new TurretSpec(id("siege_turret"), 1, specs);
    }

    private static ItemStack turret(String... parts) {
        return ((TurretItem) ModItems.SIEGE_TURRET.get()).of(spec(parts));
    }

    private static TurretSheet sheet(String... parts) {
        TurretSpec s = spec(parts);
        if (!TurretValidation.isValid(s)) throw new IllegalStateException(String.join(", ", parts) + ": " + TurretValidation.problems(s));
        return TurretCalculator.compute(s);
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.01;
    }

    private static void is(GameTestHelper h, double got, double want, String what) {
        h.assertTrue(near(got, want), what + ": " + got + ", not " + want);
    }

    private static void no(GameTestHelper h, String why, String... parts) {
        List<String> all = TurretValidation.problems(spec(parts));
        h.assertTrue(all.stream().anyMatch(p -> p.contains(why)), String.join(", ", parts) + " is refused for \"" + why + "\": " + all);
    }

    private static String why(Component c) {
        return TurretHealthGameTests.why(c);
    }

    private static ServerPlayer owner(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 9.5, 2, 6.5);
        p.setYRot(-90); // towards x, where one they set down will face
        return p;
    }

    private static ServerPlayer raider(GameTestHelper h) {
        return TurretAiGameTests.player(h, 14.5, 2, 10.5);
    }

    /** One set down by its owner with its middle at {@code at}, as a player's click does it; null when it was refused. */
    private static SiegeTurretBlockEntity place(GameTestHelper h, ServerPlayer p, ItemStack held, BlockPos at) {
        HiddenBaseGameTests.click(h, p, h.absolutePos(at.below()), Direction.UP, held, false);
        return SiegeTurretBlock.of(h.getLevel(), h.absolutePos(at));
    }

    /** The same, unfolded, full of power and shells. */
    private static SiegeTurretBlockEntity stands(GameTestHelper h, ServerPlayer p, String... parts) {
        SiegeTurretBlockEntity be = place(h, p, turret(parts), AT);
        h.assertTrue(be != null, "it stands");
        unfold(be);
        be.energy().set(500000);
        for (int i = 0; i < be.rounds().getSlots(); i++) be.rounds().insertItem(i, new ItemStack(ModItems.SIEGE_SHELL.get(), 16), false);
        return be;
    }

    private static void unfold(SiegeTurretBlockEntity be) {
        for (int i = 0; i < 200; i++) be.serverTick();
    }

    private static double lost(TurretBaseBlockEntity be) {
        return (1 - be.health().left()) * be.sheet().get(Stat.HEALTH);
    }

    /** A hit that would end in the middle of the machine, coming from {@code from}. */
    private static void hit(GameTestHelper h, SiegeTurretBlockEntity be, double amount, Vec3 from, Entity by) {
        TurretHits.shot(h.getLevel(), be.getBlockPos().above(), amount, Vec3.atCenterOf(be.getBlockPos()).add(0, 0.6, 0), from.scale(-1), by);
    }

    private static int spaces(GameTestHelper h) {
        int n = 0;
        for (BlockPos at : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 1, 0)), h.absolutePos(new BlockPos(20, 9, 13)))) if (h.getLevel().getBlockState(at).is(ModBlocks.SIEGE_TURRET.get())) n++;
        return n;
    }

    private static int lying(GameTestHelper h, net.minecraft.world.item.Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(20, 10, 13))).inflate(1)).stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static int has(ServerPlayer p, net.minecraft.world.item.Item item) {
        return p.getInventory().countItem(item);
    }

    // ---- its parts

    @GameTest(template = EMPTY, batch = BUILD)
    public void each_chassis_takes_its_own_barrels_and_armour_and_no_more_than_it_carries(GameTestHelper h) {
        for (String[] good : new String[][]{{D, SHELLS}, {D, BEAM}, {A, SHELLS}, {B, BEAM}, {D, SHELLS, SHELLS, SHELLS, "heavy_siege_armour", "auto_loader"}, {A, SHELLS, SHELLS, SHELLS, "light_siege_armour", "siege_barrel_shield"},
                {B, BEAM, BEAM, BEAM, "cutting_lens_3", "coolant_jacket", "light_siege_armour"}}) h.assertTrue(TurretValidation.isValid(spec(good)), String.join(", ", good) + ": " + TurretValidation.problems(spec(good)));
        no(h, "does not fit", A, BEAM);
        no(h, "does not fit", B, SHELLS);
        no(h, "does not fit", A, SHELLS, "heavy_siege_armour");
        no(h, "does not fit", B, BEAM, "heavy_siege_armour");
        no(h, "barrels at most", D, SHELLS, SHELLS, SHELLS, SHELLS);
        no(h, "of one sort", D, SHELLS, BEAM);
        no(h, "does nothing for shells", D, SHELLS, "cutting_lens_1");
        no(h, "does nothing for shells", D, SHELLS, "coolant_jacket");
        no(h, "does nothing for a beam", D, BEAM, "auto_loader");
        no(h, "no part of", D, "turret_laser_barrel");
        no(h, "no part of", D, SHELLS, "turret_drive");
        no(h, "needs a barrel", D);
        TurretSpec small = new TurretSpec(id("anti_personnel_turret"), 1, spec(D, SHELLS).parts());
        h.assertTrue(!TurretValidation.isValid(small), "and none of them goes on the small turret");
        is(h, sheet(D, SHELLS, SHELLS, SHELLS, "heavy_siege_armour").weight(), 120, "three barrels and heavy armour weigh");
        no(h, "Too heavy", D, SHELLS, SHELLS, SHELLS, "heavy_siege_armour", "siege_barrel_shield");
        no(h, "Too heavy", A, SHELLS, SHELLS, SHELLS, "light_siege_armour", "full_siege_shield");
        no(h, "Too heavy", B, BEAM, BEAM, BEAM, "cutting_lens_1", "coolant_jacket", "full_siege_shield");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BUILD)
    public void its_figures_are_the_ones_settled(GameTestHelper h) {
        String iron = "in iron, a ";
        double metal = sheet(D, SHELLS).get(Stat.HEALTH) / 600; // what iron itself does to health
        h.assertTrue(metal > 0.9 && metal < 1.2, "iron is near the plain figure: " + metal);
        is(h, sheet(A, SHELLS).get(Stat.HEALTH) / 350, metal, iron + "light machine's 350 health goes by the same share");
        double[] every = {4, 6, 8};
        String[][] one = {{D, SHELLS}, {D, SHELLS, SHELLS}, {D, SHELLS, SHELLS, SHELLS}}, open = {{A, SHELLS}, {A, SHELLS, SHELLS}, {A, SHELLS, SHELLS, SHELLS}};
        double rate = sheet(one[0]).get(Stat.FIRE_RATE) * 4;
        h.assertTrue(rate > 0.9 && rate < 1.2, "one barrel fires about every four seconds: " + rate);
        for (int i = 0; i < 3; i++) {
            is(h, 1 / sheet(one[i]).get(Stat.FIRE_RATE) * rate, every[i], (i + 1) + " barrels reload in");
            is(h, sheet(one[i]).get(Stat.FIRE_RATE) * 1.5 / sheet(open[i]).get(Stat.FIRE_RATE), 1, "the Open Breech takes a third less time with " + (i + 1));
            h.assertTrue(sheet(one[i]).rounds() == i + 1 && sheet(one[i]).energy() == 0, "a shell a barrel");
        }
        is(h, sheet(D, SHELLS, "auto_loader").get(Stat.FIRE_RATE) / sheet(D, SHELLS).get(Stat.FIRE_RATE), 1.25, "a loader takes a fifth off the time");
        is(h, sheet(D, SHELLS).get(Stat.RANGE), 96, "the Dreadnought's shells reach");
        is(h, sheet(A, SHELLS).get(Stat.RANGE), 128, "the Open Breech's");
        is(h, sheet(D, BEAM).get(Stat.RANGE), 128, "a beam");
        is(h, sheet(D, SHELLS).get(Stat.BLAST_RADIUS), 5, "a shell's blast");
        double mines = sheet(D, BEAM).get(Stat.MINING);
        for (int n = 1; n <= 3; n++) is(h, sheet(D, BEAM, "cutting_lens_" + n).get(Stat.MINING) / mines, n + 1, "a lens of grade " + n + " mines so many times as fast");
        is(h, mines, 4, "without one it mines at");
        is(h, sheet(B, BEAM).get(Stat.RECHARGE) / sheet(D, BEAM).get(Stat.RECHARGE), 0.5, "the Trident cools in half the time");
        is(h, sheet(D, BEAM, "coolant_jacket").get(Stat.HEAT_CAP) / sheet(D, BEAM).get(Stat.HEAT_CAP), 1.5, "coolant lets it burn half as long again");
        h.assertTrue(sheet(B, BEAM, BEAM, BEAM).energy() == 3000, "three beams spend 3,000 FE a tick");
        is(h, sheet(A, SHELLS).get(Stat.TURN_RATE) / sheet(D, SHELLS).get(Stat.TURN_RATE), 1.75, "the Dreadnought turns slowest");
        is(h, sheet(D, SHELLS, "siege_drive").get(Stat.TURN_RATE) / sheet(D, SHELLS).get(Stat.TURN_RATE), 1.5, "a drive turns it half again as fast");
        is(h, sheet(D, SHELLS, "light_siege_armour").get(Stat.ARMOUR), 25, "light armour takes");
        is(h, sheet(D, SHELLS, "heavy_siege_armour").get(Stat.ARMOUR), 45, "heavy armour takes");
        is(h, sheet(D, SHELLS, "siege_barrel_shield").get(Stat.SHIELD) / sheet(D, SHELLS, "full_siege_shield").get(Stat.SHIELD), 2, "the barrel shield is twice the full one");
        h.assertTrue(sheet(D, SHELLS, "full_siege_shield").shieldArc() == 360 && sheet(D, SHELLS, "siege_barrel_shield").shieldArc() < 360, "which covers every side");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BUILD, timeoutTicks = 200)
    public void the_assembler_puts_it_together_with_three_barrels_and_a_lens_and_takes_it_apart_again(GameTestHelper h) {
        BlockPos at = new BlockPos(4, 2, 5);
        TurretAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        TurretAssemblerBlockEntity be = (TurretAssemblerBlockEntity) h.getBlockEntity(at);
        var inv = be.items();
        ItemStack third = ModItems.part(id(BEAM)).of(id("copper"), Rarity.EPIC), lens = ModItems.part(id("cutting_lens_2")).of(id("iron"), Rarity.NORMAL);
        inv.setStackInSlot(TurretAssembly.ENGRAM, new ItemStack(ModItems.ANTI_PERSONNEL_TURRET_ENGRAM.get()));
        h.assertTrue(!inv.isItemValid(TurretAssembly.THIRD, third) && !inv.isItemValid(TurretAssembly.LENS, lens), "the small turret's Engram has no third barrel and no lens");
        inv.setStackInSlot(TurretAssembly.ENGRAM, new ItemStack(ModItems.SIEGE_TURRET_ENGRAM.get()));
        h.assertTrue(inv.isItemValid(TurretAssembly.THIRD, third) && inv.isItemValid(TurretAssembly.LENS, lens), "the Siege turret's has both");
        inv.setStackInSlot(TurretAssembly.CORE, ModItems.WEAPON_CORE.get().of(2));
        inv.setStackInSlot(TurretAssembly.CHASSIS, ModItems.part(id(B)).of(id("iron"), Rarity.NORMAL));
        inv.setStackInSlot(TurretAssembly.BARREL, ModItems.part(id(BEAM)).of(id("iron"), Rarity.NORMAL));
        inv.setStackInSlot(TurretAssembly.SECOND, ModItems.part(id(BEAM)).of(id("iron"), Rarity.RARE));
        inv.setStackInSlot(TurretAssembly.THIRD, third);
        inv.setStackInSlot(TurretAssembly.LENS, lens);
        List<ItemStack> had = new ArrayList<>();
        for (int i = 0; i < inv.getSlots(); i++) had.add(inv.getStackInSlot(i).copy());
        be.energy().set(20000);
        Component no = be.run(TurretAssembly.OP_BUILD);
        h.assertTrue(no == null, "it builds: " + (no == null ? "" : no.getString()));
        for (int i = 0; i < 1000 && be.working(); i++) be.serverTick();
        ItemStack made = inv.getStackInSlot(TurretAssembly.OUTPUT);
        h.assertTrue(made.is(ModItems.SIEGE_TURRET.get()) && made.getMaxStackSize() == 1, "a Siege turret, one to a slot: " + made);
        TurretSpec spec = TurretItem.specOf(made);
        h.assertTrue(spec.pattern().equals(id("siege_turret")) && spec.coreTier() == 2 && spec.all(PartKind.TURRET_BARREL).size() == 3 && spec.part(PartKind.LENS) != null && TurretValidation.isValid(spec), "with everything in it: " + spec);
        h.assertTrue(inv.getStackInSlot(TurretAssembly.THIRD).isEmpty() && inv.getStackInSlot(TurretAssembly.LENS).isEmpty(), "and nothing left in the slots");
        h.assertTrue(be.run(TurretAssembly.OP_TAKE_APART) == null, "it comes apart");
        for (int i = 0; i < 1000 && be.working(); i++) be.serverTick();
        for (int i = 0; i < inv.getSlots(); i++) h.assertTrue(ItemStack.matches(had.get(i), inv.getStackInSlot(i)), "slot " + i + " has what it had: " + inv.getStackInSlot(i));
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BUILD)
    public void each_part_costs_and_weighs_what_was_settled_and_the_shell_is_crafted(GameTestHelper h) {
        Object[][] list = {{D, 16, 0, 140}, {A, 12, 0, 120}, {B, 12, 0, 125}, {SHELLS, 8, 25, 0}, {BEAM, 8, 25, 0}, {"cutting_lens_1", 4, 10, 0}, {"cutting_lens_2", 4, 10, 0}, {"cutting_lens_3", 4, 10, 0}, {"auto_loader", 6, 15, 0},
                {"coolant_jacket", 6, 15, 0}, {"siege_drive", 6, 12, 0}, {"rangefinder", 4, 8, 0}, {"light_siege_armour", 8, 18, 0}, {"heavy_siege_armour", 16, 45, 0}, {"full_siege_shield", 8, 30, 0}, {"siege_barrel_shield", 8, 24, 0}};
        for (Object[] row : list) {
            var t = WeaponData.partType(id((String) row[0]));
            h.assertTrue(List.of(t.cost(), t.turret().weight(), t.turret().carries()).equals(List.of(row).subList(1, 4)) && t.classes().equals(java.util.Set.of(id("siege_turret"))), row[0] + ": ingots, weight, carries: " + t.cost() + " " + t.turret() + " " + t.classes());
        }
        h.assertTrue(WeaponData.partTypes().values().stream().filter(t -> t.classes().contains(id("siege_turret"))).count() == list.length, "and it has no other part");
        var recipe = (net.minecraft.world.item.crafting.CraftingRecipe) h.getLevel().getRecipeManager().byKey(id("siege_shell")).orElse(null);
        h.assertTrue(recipe != null, "there is a recipe");
        ItemStack made = recipe.getResultItem(h.getLevel().registryAccess());
        h.assertTrue(made.is(ModItems.SIEGE_SHELL.get()) && made.getCount() == 2 && made.getMaxStackSize() == 16, "two shells, sixteen to a stack: " + made);
        int tnt = 0, iron = 0;
        for (var in : recipe.getIngredients()) {
            if (in.test(new ItemStack(Items.TNT))) tnt++;
            if (in.test(new ItemStack(Items.IRON_INGOT))) iron++;
        }
        h.assertTrue(tnt == 2 && iron == 4, "of two TNT and four iron: " + tnt + ", " + iron);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BUILD)
    public void an_assembler_saved_with_fewer_slots_keeps_what_it_held_and_gains_the_two(GameTestHelper h) {
        BlockPos at = new BlockPos(4, 2, 5);
        TurretAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(at), Direction.SOUTH);
        TurretAssemblerBlockEntity be = (TurretAssemblerBlockEntity) h.getBlockEntity(at);
        be.items().setStackInSlot(TurretAssembly.OUTPUT, TurretAiGameTests.mantis());
        CompoundTag tag = be.saveWithoutMetadata();
        String key = tag.getAllKeys().stream().filter(k -> tag.get(k) instanceof CompoundTag c && c.contains("Size")).findFirst().orElseThrow();
        tag.getCompound(key).putInt("Size", 11);
        be.load(tag);
        h.assertTrue(be.items().getSlots() == TurretAssembly.SLOTS && be.items().getStackInSlot(TurretAssembly.OUTPUT).is(ModItems.ANTI_PERSONNEL_TURRET.get()), "its turret is where it was, and there are " + be.items().getSlots() + " slots");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void water_and_pistons_do_not_move_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            stands(h, owner(h), D, SHELLS);
            h.setBlock(AT.offset(0, 2, 0), Blocks.WATER);
            h.setBlock(AT.offset(2, 0, 0), Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING, Direction.WEST));
            h.setBlock(AT.offset(3, 0, 0), Blocks.REDSTONE_BLOCK);
            h.runAfterDelay(40, () -> {
                h.assertTrue(spaces(h) == 18 && lying(h, ModItems.SIEGE_TURRET.get()) == 0, "every space stands: " + spaces(h));
                h.succeed();
            });
        });
    }

    // ---- carrying and placing

    @GameTest(template = EMPTY, batch = BUILD)
    public void it_slows_whoever_carries_it_from_any_slot_and_a_second_slows_no_more(GameTestHelper h) {
        ServerPlayer p = TurretAiGameTests.player(h, 5, 3, 5);
        var speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        SiegeWeight.update(p);
        double free = speed.getValue();
        p.getInventory().setItem(30, turret(D, SHELLS));
        SiegeWeight.update(p);
        is(h, speed.getValue() / free, 0.7, "a Siege turret deep in the pack leaves this share of the walk");
        p.getInventory().setItem(3, turret(D, SHELLS));
        SiegeWeight.update(p);
        is(h, speed.getValue() / free, 0.7, "two leave as much");
        p.getInventory().clearContent();
        SiegeWeight.update(p);
        is(h, speed.getValue() / free, 1, "without one they walk as before");
        p.containerMenu.setCarried(turret(D, SHELLS));
        SiegeWeight.update(p);
        is(h, speed.getValue() / free, 0.7, "one on the cursor weighs as much");
        p.containerMenu.setCarried(ItemStack.EMPTY);
        net.minecraftforge.event.ForgeEventFactory.onPlayerPostTick(p);
        is(h, speed.getValue() / free, 1, "and the game's own tick looks after it");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_is_set_down_whole_on_a_floor_facing_as_its_player_looks(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            Level level = h.getLevel();
            // the side of a block that stands on the floor, with room and ground before it, and the underside of one
            BlockPos block = AT.offset(3, 0, 0);
            h.setBlock(block, Blocks.STONE);
            for (Direction face : new Direction[]{Direction.WEST, Direction.NORTH, Direction.DOWN}) {
                ItemStack held = turret(D, SHELLS);
                HiddenBaseGameTests.click(h, p, h.absolutePos(face == Direction.DOWN ? block.above(2) : block), face, held, false);
                h.assertTrue(spaces(h) == 0 && held.getCount() == 1, "it is not set against the " + face + " of a block");
                h.setBlock(block.above(2), Blocks.STONE);
            }
            h.setBlock(block, Blocks.AIR);
            h.setBlock(block.above(2), Blocks.AIR);
            ItemStack held = turret(A, SHELLS);
            SiegeTurretBlockEntity be = place(h, p, held, AT);
            h.assertTrue(be != null && held.isEmpty() && spaces(h) == 18, "eighteen spaces for one item: " + spaces(h));
            for (BlockPos at : BlockPos.betweenClosed(h.absolutePos(AT.offset(-1, 0, -1)), h.absolutePos(AT.offset(1, 1, 1)))) h.assertTrue(SiegeTurretBlock.of(level, at) == be && TurretBaseBlockEntity.of(level, at) == be, at + " is part of it");
            h.assertTrue(be.mount().front() == Direction.EAST && be.getBlockState().getValue(SiegeTurretBlock.LOOK) == SiegeTurretBlock.Look.BREECH, "its front the way they look, on its own foot");
            h.assertTrue(p.getUUID().equals(be.owner()) && be.turret().is(ModItems.SIEGE_TURRET.get()), "and it is theirs");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_needs_free_space_solid_ground_and_distance_from_any_base(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            p.setPos(h.absoluteVec(new Vec3(16.5, 2, 2.5)));
            ItemStack held = turret(D, SHELLS);
            // a pit three wide leaves it one place alone
            for (int x = 1; x < 20; x++) for (int z = 1; z < 13; z++) if (Math.abs(x - AT.getX()) > 1 || Math.abs(z - AT.getZ()) > 1) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            BlockPos corner = AT.offset(1, 1, -1);
            h.setBlock(corner, Blocks.STONE);
            h.assertTrue(place(h, p, held, AT) == null && spaces(h) == 0, "a block in its upper corner keeps it out");
            h.setBlock(corner, Blocks.AIR);
            h.setBlock(AT.below(), Blocks.AIR);
            HiddenBaseGameTests.click(h, p, h.absolutePos(AT.offset(1, -1, 0)), Direction.UP, held, false);
            h.assertTrue(spaces(h) == 0, "a hole under its middle does too");
            h.setBlock(AT.below(), Blocks.STONE);
            var pig = TurretAiGameTests.mob(h, net.minecraft.world.entity.EntityType.PIG, AT.getX() - 0.5, AT.getZ() + 1.5, 10);
            h.assertTrue(place(h, p, held, AT) == null && spaces(h) == 0, "and so does anyone standing there");
            pig.discard();
            h.setBlock(AT.offset(2, 2, 2), ModBlocks.TURRET_BASE.get());
            h.assertTrue(place(h, p, held, AT) == null && spaces(h) == 0 && held.getCount() == 1, "and a base that would touch it by a corner");
            h.setBlock(AT.offset(2, 2, 2), Blocks.AIR);
            CompoundTag mark = new CompoundTag();
            mark.putUUID("Kit", java.util.UUID.randomUUID());
            ItemStack kit = turret(D, SHELLS);
            kit.getOrCreateTag().put(com.mrgregles.bsp_core.api.BspRaidKits.MARK_TAG, mark);
            h.assertTrue(place(h, p, kit, AT) == null && spaces(h) == 0, "a raid kit's is not set down");
            ItemStack forged = turret(D, SHELLS, SHELLS, SHELLS, SHELLS);
            h.assertTrue(place(h, p, forged, AT) == null && spaces(h) == 0, "nor one this server would not make");
            h.assertTrue(place(h, p, held, AT) != null && spaces(h) == 18, "with nothing against it, it stands, in the one place there is");
            // and no base goes up against it
            h.setBlock(AT.offset(2, 0, 0), Blocks.AIR);
            HiddenBaseGameTests.click(h, p, h.absolutePos(AT.offset(2, -1, 0)), Direction.UP, new ItemStack(ModBlocks.TURRET_BASE.get()), false);
            h.assertTrue(h.getBlockState(AT.offset(2, 0, 0)).isAir(), "a small turret's base may not touch it");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "region_guard", timeoutTicks = 200)
    public void one_space_in_a_protected_region_keeps_it_out(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            boolean guarded = com.mrgregles.bsp_weapons.compat.RegionGuard.installed();
            String region = "siege_turret_test";
            ServerPlayer p = owner(h);
            ItemStack held = turret(D, SHELLS);
            for (int x = 1; x < 20; x++) for (int z = 1; z < 13; z++) if (Math.abs(x - AT.getX()) > 1 || Math.abs(z - AT.getZ()) > 1) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
            if (guarded) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
            try {
                BlockPos one = h.absolutePos(AT.offset(-1, 1, 1));
                if (guarded) RegionGuardGameTests.Rg.protect(h.getLevel(), region, one, one);
                if (guarded) { // it asks for every space itself, before Region Guard would undo it
                    BlockPos floor = h.absolutePos(AT.below());
                    var ctx = new net.minecraft.world.item.context.BlockPlaceContext(p, InteractionHand.MAIN_HAND, held, new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
                    h.assertTrue(why(SiegeTurretBlock.place(ctx, held)).equals("not_here") && spaces(h) == 0, "one space in the region is enough");
                }
                place(h, p, held, AT);
                h.assertTrue(spaces(h) == (guarded ? 0 : 18) && held.getCount() == (guarded ? 1 : 0), guarded ? "it is kept out, and its item stays" : "it stands");
            } finally {
                if (guarded) RegionGuardGameTests.Rg.remove(h.getLevel(), region);
            }
            h.succeed();
        });
    }

    // ---- unfolding and folding

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void it_unfolds_in_ten_seconds_without_a_shield_and_can_be_hurt_meanwhile(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            SiegeTurretBlockEntity be = place(h, p, turret(D, SHELLS, "full_siege_shield"), AT);
            be.energy().set(500000);
            h.assertTrue(!be.raised() && be.out(1) == 0, "it is set down folded");
            for (int i = 0; i < 100; i++) be.serverTick();
            h.assertTrue(near(be.out(1), 0.5) && !be.raised() && be.health().shield() == 0, "half way after five seconds, and no shield fills: " + be.out(1) + ", " + be.health().shield());
            hit(h, be, 50, new Vec3(1, 0, 0), raider);
            h.assertTrue(near(lost(be), 50), "a hit does all its damage: " + lost(be));
            for (int i = 0; i < 99; i++) be.serverTick();
            h.assertTrue(!be.raised(), "a tick before ten seconds it does not stand");
            be.serverTick();
            h.assertTrue(be.raised(), "at ten it does");
            h.getLevel().destroyBlock(be.getBlockPos(), false);
            h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(AT)).inflate(9)).forEach(Entity::discard);
            SiegeTurretBlockEntity quiet = place(h, p, turret(D, SHELLS, "full_siege_shield"), AT);
            quiet.energy().set(500000);
            h.startSequence().thenIdle(192).thenExecute(() -> h.assertTrue(!quiet.raised() && quiet.health().shield() == 0, "its shield waits for it to stand, however quiet it is: " + quiet.health().shield()))
                    .thenIdle(40).thenExecute(() -> h.assertTrue(quiet.raised() && quiet.health().shield() > 0, "and then it fills: " + quiet.health().shield())).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public void an_emp_holds_it_as_it_is_and_it_goes_on_unfolding_after(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = place(h, p, turret(D, SHELLS), AT);
            double[] was = {0};
            h.startSequence().thenIdle(20).thenExecute(() -> {
                was[0] = be.out(1);
                h.assertTrue(was[0] > 0.05, "it unfolds by the world's own ticks: " + was[0]);
                EmpStops.stop(h.getLevel(), be.getBlockPos(), 40);
                h.assertTrue(be.stopped() && why(be.wrench(TurretWrenchItem.Mode.PICK_UP, p)).equals("emp_holds"), "held, it does not fold up either");
            }).thenIdle(30).thenExecute(() -> h.assertTrue(Math.abs(be.out(1) - was[0]) < 0.011, "thirty ticks on it is as it was: " + was[0] + ", " + be.out(1))).thenIdle(40)
                    .thenExecute(() -> h.assertTrue(be.out(1) > was[0] + 0.05, "then it goes on: " + be.out(1))).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void the_wrench_folds_it_up_and_hands_it_over_with_its_shells(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretAiGameTests.online(p, true);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS, "siege_drive");
            int shells = be.roundsLeft();
            h.assertTrue(shells > 0, "it has shells");
            h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.PICK_UP, raider)).equals("not_yours"), "a raider takes nothing");
            h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.PICK_UP, p)).equals("folding") && has(p, ModItems.SIEGE_TURRET.get()) == 0, "asked for, it folds up first");
            for (int i = 0; i < 59; i++) be.serverTick();
            h.assertTrue(spaces(h) == 18 && !be.raised() && has(p, ModItems.SIEGE_TURRET.get()) == 0, "three seconds less a tick and it is not done");
            be.serverTick();
            h.assertTrue(spaces(h) == 0 && has(p, ModItems.SIEGE_TURRET.get()) == 1 && has(p, ModItems.SIEGE_SHELL.get()) == shells, "then it is in their pack, shells and all: " + has(p, ModItems.SIEGE_SHELL.get()) + " of " + shells);
            h.assertTrue(lying(h, ModItems.SIEGE_TURRET.get()) == 0 && lying(h, ModItems.SIEGE_SHELL.get()) == 0, "and nothing falls beside it");
            h.assertTrue(TurretItem.specOf(p.getInventory().items.stream().filter(s -> s.is(ModItems.SIEGE_TURRET.get())).findFirst().orElseThrow()).part(PartKind.DRIVE) != null, "the same turret");
            TurretAiGameTests.online(p, false);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void it_stands_up_again_when_it_is_hit_or_nobody_is_there_to_take_it(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            TurretAiGameTests.online(p, true);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
            for (int i = 0; i < 30; i++) be.serverTick();
            p.setPos(p.position().add(0, 30, 0));
            for (int i = 0; i < 30; i++) be.serverTick();
            h.assertTrue(spaces(h) == 18 && has(p, ModItems.SIEGE_TURRET.get()) == 0 && !be.turret().isEmpty(), "whoever asked has gone off: it stays");
            unfold(be);
            h.assertTrue(be.raised(), "and stands up again");
            p.setPos(p.position().add(0, -30, 0));
            be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
            TurretAiGameTests.online(p, false);
            for (int i = 0; i < 60; i++) be.serverTick();
            h.assertTrue(spaces(h) == 18 && !be.turret().isEmpty() && lying(h, ModItems.SIEGE_TURRET.get()) == 0 && has(p, ModItems.SIEGE_TURRET.get()) == 0, "nor does it go to one who has left the game, or fall on the ground");
            TurretAiGameTests.online(p, true);
            unfold(be);
            be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
            for (int i = 0; i < 30; i++) be.serverTick();
            hit(h, be, 20, new Vec3(1, 0, 0), raider);
            double low = be.out(1);
            be.serverTick();
            h.assertTrue(be.out(1) > low, "hit, it stops folding and comes up: " + low + ", " + be.out(1));
            unfold(be);
            h.assertTrue(be.raised() && spaces(h) == 18 && has(p, ModItems.SIEGE_TURRET.get()) == 0, "and is not taken out of a fight");
            h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.PICK_UP, p)).equals("in_fight"), "nor asked for in one");
            TurretAiGameTests.online(p, false);
            h.succeed();
        });
    }

    // ---- taking it down

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void broken_in_any_space_the_whole_goes_and_drops_once(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            for (BlockPos in : List.of(BlockPos.ZERO, new BlockPos(1, 1, -1), new BlockPos(-1, 0, 1))) {
                SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
                int shells = be.roundsLeft();
                h.getLevel().destroyBlock(h.absolutePos(AT.offset(in)), true);
                h.assertTrue(spaces(h) == 0, "broken at " + in + " no space is left: " + spaces(h));
                h.assertTrue(lying(h, ModItems.SIEGE_TURRET.get()) == 1 && lying(h, ModItems.SIEGE_SHELL.get()) == shells, "one turret and its " + shells + " shells fall: " + lying(h, ModItems.SIEGE_TURRET.get()) + ", " + lying(h, ModItems.SIEGE_SHELL.get()));
                h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(AT)).inflate(9)).forEach(Entity::discard);
            }
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            BlockPos cell = be.getBlockPos().offset(1, 1, 1);
            net.minecraft.world.Clearable.tryClear(h.getLevel().getBlockEntity(cell));
            h.getLevel().setBlock(cell, Blocks.AIR.defaultBlockState(), 2);
            h.assertTrue(!be.isRemoved() && lying(h, ModItems.SIEGE_TURRET.get()) == 0, "a space cleared by what replaces blocks breaks nothing and drops nothing");
            net.minecraft.world.Clearable.tryClear(be);
            h.getLevel().setBlock(be.getBlockPos(), Blocks.AIR.defaultBlockState(), 2);
            h.assertTrue(lying(h, ModItems.SIEGE_TURRET.get()) == 0 && lying(h, ModItems.SIEGE_SHELL.get()) == 0 && spaces(h) == 0, "and the main one copied away leaves nothing to take twice");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 300)
    public void while_it_works_nobody_else_mines_it_or_blows_it_up_and_a_wreck_lies_for_its_side(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            raider.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            BlockPos cell = be.getBlockPos().offset(1, 1, 0);
            BlockState state = h.getLevel().getBlockState(cell);
            h.assertTrue(state.getDestroyProgress(raider, h.getLevel(), cell) == 0 && state.getDestroyProgress(p, h.getLevel(), cell) > 0, "its owner mines it, a raider does not");
            h.assertTrue(state.getExplosionResistance(h.getLevel(), cell, null) > 1000, "no blast breaks it");
            hit(h, be, 100000, new Vec3(1, 0, 0), raider);
            h.assertTrue(be.health().wrecked() && spaces(h) == 18, "shot down it lies there as a wreck");
            h.assertTrue(state.getDestroyProgress(raider, h.getLevel(), cell) > 0 && state.getExplosionResistance(h.getLevel(), cell, null) < 1000, "and then anyone breaks it");
            h.getLevel().destroyBlock(cell, true);
            List<TurretWreckEntity> wrecks = h.getLevel().getEntitiesOfClass(TurretWreckEntity.class, new AABB(h.absolutePos(AT)).inflate(5));
            h.assertTrue(wrecks.size() == 1 && !wrecks.get(0).mayTake(raider) && wrecks.get(0).mayTake(p) && lying(h, ModItems.SIEGE_TURRET.get()) == 0, "its wreck is its own side's to take");
            wrecks.forEach(Entity::discard);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void a_wreck_is_taken_as_it_lies_and_mended_it_unfolds(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            SiegeTurretBlockEntity be = place(h, p, turret(D, SHELLS), AT);
            for (int i = 0; i < 50; i++) be.serverTick();
            hit(h, be, 100000, new Vec3(1, 0, 0), raider);
            double lay = be.out(1);
            for (int i = 0; i < 50; i++) be.serverTick();
            h.assertTrue(be.health().wrecked() && be.out(1) == lay, "a wreck unfolds no further");
            h.assertTrue(why(be.wrench(TurretWrenchItem.Mode.PICK_UP, p)).equals("in_fight") && spaces(h) == 18, "its side does not take it away in a fight, to set a fresh one there");
            SiegeTurretBlockEntity[] again = {null};
            h.startSequence().thenIdle(204).thenExecute(() -> {
                be.wrench(TurretWrenchItem.Mode.PICK_UP, p);
                h.assertTrue(has(p, ModItems.SIEGE_TURRET.get()) == 1 && spaces(h) == 0, "after it, it is taken at once: there is nothing to fold");
                ItemStack off = p.getInventory().items.stream().filter(s -> s.is(ModItems.SIEGE_TURRET.get())).findFirst().orElseThrow();
                h.assertTrue(TurretItem.hurtOf(off) >= 1, "a wreck still");
                again[0] = place(h, p, off.split(1), AT);
                h.assertTrue(again[0] != null && again[0].health().wrecked(), "and set down a wreck");
                p.getInventory().add(new ItemStack(Items.IRON_INGOT, 2));
            }).thenIdle(203).thenExecute(() -> {
                h.assertTrue(again[0].out(1) == 0, "which does not unfold: " + again[0].out(1));
                h.assertTrue(why(again[0].wrench(TurretWrenchItem.Mode.REPAIR, p)).equals("repaired") && near(again[0].health().left(), 0.25), "an ingot mends a quarter");
                unfold(again[0]);
                unfold(again[0]);
                h.assertTrue(again[0].raised(), "and then it does");
            }).thenSucceed();
        });
    }

    // ---- its store

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void it_takes_siege_shells_and_power_by_any_space_and_no_other_turret_or_round(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            SiegeTurretBlockEntity be = place(h, p, turret(D, SHELLS), AT);
            h.assertTrue(be.energy().getMaxEnergyStored() == 500000, "it stores 500,000 FE");
            for (BlockPos in : List.of(BlockPos.ZERO, new BlockPos(1, 1, 1), new BlockPos(-1, 0, 0))) {
                BlockEntity cell = h.getLevel().getBlockEntity(be.getBlockPos().offset(in));
                var items = cell.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.EAST).orElseThrow(IllegalStateException::new);
                var power = cell.getCapability(ForgeCapabilities.ENERGY, Direction.EAST).orElseThrow(IllegalStateException::new);
                int had = be.roundsLeft(), charge = be.energy().getEnergyStored();
                h.assertTrue(items.insertItem(0, new ItemStack(ModItems.SIEGE_SHELL.get(), 2), false).isEmpty() && be.roundsLeft() == had + 2, "a pipe at " + in + " brings shells");
                h.assertTrue(items.insertItem(1, new ItemStack(ModItems.TURRET_ROUND.get(), 2), false).getCount() == 2, "and no small rounds");
                h.assertTrue(power.receiveEnergy(3000, false) == 3000 && be.energy().getEnergyStored() == charge + 3000, "a cable at " + in + " brings power");
            }
            ItemStack shells = new ItemStack(ModItems.SIEGE_SHELL.get(), 5);
            int had = be.roundsLeft();
            HiddenBaseGameTests.click(h, raider, be.getBlockPos().above(), Direction.UP, shells, false);
            h.assertTrue(be.roundsLeft() == had && shells.getCount() == 5, "a raider's click loads nothing");
            HiddenBaseGameTests.click(h, p, be.getBlockPos().above(), Direction.UP, shells, false);
            h.assertTrue(be.roundsLeft() == had + 5 && shells.isEmpty(), "its owner's loads what they hold");
            TurretBaseBlockEntity small = TurretAiGameTests.base(h, new BlockPos(14, 2, 4), ItemStack.EMPTY, p);
            Component no = small.set(turret(D, SHELLS), p);
            h.assertTrue(why(no).equals("too_big") && small.turret().isEmpty(), "a small base takes no Siege turret: " + why(no));
            h.assertTrue(small.rounds().insertItem(0, new ItemStack(ModItems.SIEGE_SHELL.get()), true).getCount() == 1, "nor its shells");
            ItemStack wreckage = TurretAiGameTests.mantis();
            h.assertTrue(be.set(wreckage, p) != null && be.turret().is(ModItems.SIEGE_TURRET.get()) && wreckage.getCount() == 1, "nor does this one take a small turret");
            h.succeed();
        });
    }

    // ---- what it can take

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void armour_and_the_full_shield_stand_before_its_health(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS, "heavy_siege_armour", "full_siege_shield");
            hit(h, be, 100, new Vec3(1, 0, 0), raider);
            is(h, lost(be), 55, "heavy armour leaves this much of a hit of a hundred");
            hit(h, be, 100, new Vec3(1, 0, 0), p);
            is(h, lost(be), 55, "its own side's does nothing");
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() >= 60, "the shield fills")).thenExecute(() -> {
                for (Vec3 from : List.of(new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 1, 0))) {
                    double shield = be.health().shield(), had = lost(be);
                    hit(h, be, 10, from, raider);
                    h.assertTrue(near(be.health().shield(), shield - 10) && near(lost(be), had), "from " + from + " the shield takes it all: " + shield + " to " + be.health().shield());
                }
            }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 500)
    public void the_barrel_shield_covers_the_front_and_lets_its_own_barrels_look_out(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h), raider = raider(h);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS, SHELLS, SHELLS, "siege_barrel_shield");
            TurretSpec spec = TurretItem.specOf(be.turret());
            h.startSequence().thenWaitUntil(() -> h.assertTrue(be.health().shield() >= 60, "the shield fills")).thenExecute(() -> {
                TurretAim.Pose pose = be.gun().pose();
                Vec3 ahead = TurretAim.place(be.stand(), be.mount(), spec, pose, 0, 0, 16).subtract(TurretAim.place(be.stand(), be.mount(), spec, pose, 0, 0, 0)).normalize();
                double[] had = {be.health().shield(), lost(be)};
                // straight at each barrel, along it: there is no tile there
                for (double x : new double[]{-10.4, 0, 10.4}) {
                    Vec3 at = TurretAim.place(be.stand(), be.mount(), spec, pose, (float) x, 0, 10);
                    TurretHits.shot(h.getLevel(), be.getBlockPos().above(), 10, at, ahead.scale(-1), raider);
                    h.assertTrue(near(be.health().shield(), had[0]) && near(lost(be), had[1] + 10), "a shot down the barrel at " + x + " goes through: " + be.health().shield() + " of " + had[0]);
                    had[1] += 10;
                }
                Vec3 between = TurretAim.place(be.stand(), be.mount(), spec, pose, 0, 12, 10);
                TurretHits.shot(h.getLevel(), be.getBlockPos().above(), 10, between, ahead.scale(-1), raider);
                h.assertTrue(near(be.health().shield(), had[0] - 10) && near(lost(be), had[1]), "above them a tile takes it: " + be.health().shield() + ", " + lost(be));
                TurretHits.shot(h.getLevel(), be.getBlockPos().above(), 10, between, ahead, raider);
                h.assertTrue(near(be.health().shield(), had[0] - 10) && near(lost(be), had[1] + 10), "from behind nothing does");
            }).thenSucceed();
        });
    }

    // ---- saving, and what it is not joined to

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void a_save_keeps_how_far_it_has_unfolded_and_what_it_holds(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = place(h, p, turret(B, BEAM), AT);
            for (int i = 0; i < 80; i++) be.serverTick();
            be.energy().set(123456);
            be.rounds().setStackInSlot(0, new ItemStack(ModItems.SIEGE_SHELL.get(), 7));
            SiegeTurretBlockEntity again = new SiegeTurretBlockEntity(be.getBlockPos(), be.getBlockState());
            again.load(be.saveWithoutMetadata());
            h.assertTrue(near(again.out(1), 0.4) && again.energy().getEnergyStored() == 123456 && again.roundsLeft() == 7 && p.getUUID().equals(again.owner()), "all of it: " + again.out(1) + ", " + again.energy().getEnergyStored() + ", " + again.roundsLeft());
            h.assertTrue(ItemStack.matches(be.turret(), again.turret()), "and its turret");
            h.assertTrue(be.getUpdateTag().contains("Out"), "clients are told how far it is");
            CompoundTag bad = be.saveWithoutMetadata();
            bad.putDouble("Out", Double.NaN);
            again.load(bad);
            h.assertTrue(again.out(1) == 0, "a figure that is none counts as folded");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public void the_wrench_turns_it_a_quarter(GameTestHelper h) {
        TurretAiGameTests.run(h, () -> {
            ServerPlayer p = owner(h);
            SiegeTurretBlockEntity be = stands(h, p, D, SHELLS);
            be.wrench(TurretWrenchItem.Mode.TURN, p);
            SiegeTurretBlockEntity now = SiegeTurretBlock.of(h.getLevel(), h.absolutePos(AT));
            h.assertTrue(now == be && be.mount().front() == Direction.SOUTH && be.raised() && spaces(h) == 18 && be.roundsLeft() > 0, "it stands as it stood, its front a quarter on: " + be.mount().front());
            h.succeed();
        });
    }
}
