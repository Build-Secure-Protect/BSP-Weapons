package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

/**
 * D504, D508: an operator's /clone … move takes a machine's contents with it and leaves nothing behind. The game copies a
 * moved block's data first and then replaces the old block, whose removal drops what it holds; every machine of this
 * mod that holds items is Clearable, so it is emptied before that and nothing is doubled. A two-block machine's second
 * block may be replaced first, and its removal would break the main block with its drops: it is clearable too, and
 * a cleared one leaves the main block alone, to be moved on its own turn or to stand (D509).
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class CloneMoveGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    @GameTest(template = EMPTY, batch = "machines_clone")
    public void a_machine_moved_by_clone_takes_its_contents_and_leaves_none_behind(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            BlockPos warden = new BlockPos(2, 2, 2), assembler = new BlockPos(7, 2, 2), enhancer = new BlockPos(13, 2, 2), fabricator = new BlockPos(18, 2, 2);
            h.setBlock(warden, ModBlocks.FARADAY_WARDEN.get());
            WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(assembler), Direction.SOUTH);
            WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(enhancer), Direction.SOUTH);
            WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(fabricator), Direction.SOUTH);

            // the Fabricator also has a job under way, whose product its removal would drop too
            job((WeaponFabricatorBlockEntity) h.getBlockEntity(fabricator));
            h.assertTrue(((WeaponFabricatorBlockEntity) h.getBlockEntity(fabricator)).state().working(), "the Fabricator is at work");

            for (BlockPos at : new BlockPos[]{warden, assembler, enhancer, fabricator}) {
                String name = name(h.getBlockEntity(at));
                items(h.getBlockEntity(at)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
                BlockPos a = h.absolutePos(at.offset(-1, 0, -1)), b = h.absolutePos(at.offset(2, 1, 1)), to = h.absolutePos(at.offset(-1, 0, 9));
                String command = "clone " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " replace move";
                int moved = h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput(), command);
                h.assertTrue(moved > 0, name + ": the command moved its blocks: " + moved);
                BlockEntity there = h.getBlockEntity(at.offset(0, 0, 10));
                h.assertTrue(there != null && name(there).equals(name), name + " stands at the new spot: " + there);
                ItemStack kept = items(there).getStackInSlot(0);
                h.assertTrue(kept.is(Items.DIAMOND) && kept.getCount() == 5, name + " took its five diamonds with it: " + kept);
                int left = dropped(h, a, b, Items.DIAMOND);
                h.assertTrue(left == 0, name + " left no diamonds behind: " + left);
                h.assertTrue(h.getBlockEntity(at) == null, name + " is gone from the old spot");
                if (there instanceof WeaponFabricatorBlockEntity f) {
                    h.assertTrue(f.state().working() && f.state().product().is(Items.EMERALD) && f.state().product().getCount() == 3, "the Fabricator's job went with it: " + f.state().product());
                    h.assertTrue(dropped(h, a, b, Items.EMERALD) == 0, "and its product was not dropped at the old spot");
                }
            }
            h.succeed();
        });
    }

    /** D508: each two-block machine in each facing, with things in it, moved by a real command: nothing at all is dropped where it stood, and the whole machine stands at the new spot with its contents. */
    @GameTest(template = EMPTY, batch = "machines_clone")
    public void a_two_block_machine_moved_by_clone_in_any_facing_drops_nothing(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            Direction[] facings = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
            for (int m = 0; m < 3; m++) for (int f = 0; f < 4; f++) {
                BlockPos at = new BlockPos(3 + f * 5, 2, 3 + m * 3), abs = h.absolutePos(at);
                BlockPos part = place(h, m, abs, facings[f]);
                String name = (m == 0 ? "the Assembler" : m == 1 ? "the Enhancer" : "the Fabricator") + " facing " + facings[f];
                h.assertTrue(h.getLevel().getBlockEntity(part) instanceof com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity, name + ": its second block holds its own block entity");
                h.assertTrue(!com.mrgregles.bsp_weapons.machine.EmpMachines.isMachine(h.getLevel().getBlockEntity(part)) && com.mrgregles.bsp_weapons.machine.EmpMachines.isMachine(h.getBlockEntity(at)), name + ": an EMP counts its main block as the machine and its second block as none");
                items(h.getBlockEntity(at)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
                if (m == 2) job((WeaponFabricatorBlockEntity) h.getBlockEntity(at));
                BlockPos a = abs.offset(-1, 0, -1), b = abs.offset(1, 1, 1), to = a.offset(0, 6, 0);
                String command = "clone " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " replace move";
                h.assertTrue(h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput(), command) > 0, name + ": the command ran");
                java.util.List<ItemEntity> left = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a, b).inflate(1.5));
                h.assertTrue(left.isEmpty(), name + ": nothing was dropped where it stood: " + left.stream().map(e -> e.getItem().toString()).toList());
                BlockEntity there = h.getLevel().getBlockEntity(abs.above(6));
                h.assertTrue(there != null && items(there).getStackInSlot(0).getCount() == 5, name + ": it stands at the new spot with its five diamonds: " + there);
                h.assertTrue(h.getLevel().getBlockEntity(part.above(6)) instanceof com.mrgregles.bsp_weapons.machine.MachinePartBlockEntity, name + ": and its second block with it");
                if (there instanceof WeaponFabricatorBlockEntity moved) h.assertTrue(moved.state().working() && moved.state().product().getCount() == 3, name + ": its job went with it: " + moved.state().product());
                h.assertTrue(h.getLevel().getBlockState(abs).isAir() && h.getLevel().getBlockState(part).isAir(), name + ": the old spot is empty");
            }
            h.succeed();
        });
    }

    /** D508: breaking a two-block machine by its second block, as a player or an explosion does, still drops the machine and what it holds. */
    @GameTest(template = EMPTY, batch = "machines_clone")
    public void breaking_the_second_block_still_drops_the_machine_and_its_contents(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            for (int m = 0; m < 3; m++) {
                BlockPos at = new BlockPos(4 + m * 7, 2, 4), abs = h.absolutePos(at);
                BlockPos part = place(h, m, abs, Direction.SOUTH);
                String name = m == 0 ? "the Assembler" : m == 1 ? "the Enhancer" : "the Fabricator";
                items(h.getBlockEntity(at)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
                h.getLevel().destroyBlock(part, true);
                AABB around = new AABB(abs).inflate(2.5);
                int diamonds = h.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().filter(e -> e.getItem().is(Items.DIAMOND)).mapToInt(e -> e.getItem().getCount()).sum();
                Item machine = (m == 0 ? ModBlocks.WEAPON_ASSEMBLER.get() : m == 1 ? ModBlocks.WEAPON_ENHANCER.get() : ModBlocks.WEAPON_FABRICATOR.get()).asItem();
                int machines = h.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().filter(e -> e.getItem().is(machine)).mapToInt(e -> e.getItem().getCount()).sum();
                h.assertTrue(diamonds == 5 && machines == 1, name + ": broken by its second block it drops itself and its five diamonds: " + machines + " and " + diamonds);
                h.assertTrue(h.getLevel().getBlockState(abs).isAir(), name + ": and is gone");
                h.getLevel().getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
            }
            h.succeed();
        });
    }

    /**
     * D509: a command that takes only a machine's second block leaves its main block standing with what it holds, and
     * nothing is dropped; a /setblock that cleared the second block and then failed changes nothing afterwards (broken
     * a tick later the machine drops itself and its contents as ever); and a plain /clone leaves the original as it was.
     */
    @GameTest(template = EMPTY, batch = "machines_clone")
    public void a_command_that_takes_only_the_second_block_leaves_the_machine_standing(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            net.minecraft.commands.CommandSourceStack source = h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput();
            var commands = h.getLevel().getServer().getCommands();
            // /setblock on the Assembler's second block alone
            BlockPos a1 = h.absolutePos(new BlockPos(4, 2, 3));
            BlockPos p1 = place(h, 0, a1, Direction.NORTH);
            items(h.getLevel().getBlockEntity(a1)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
            h.assertTrue(commands.performPrefixedCommand(source, "setblock " + p1.getX() + " " + p1.getY() + " " + p1.getZ() + " minecraft:stone replace") > 0, "the second block is set to stone");
            h.assertTrue(h.getLevel().getBlockState(a1).is(ModBlocks.WEAPON_ASSEMBLER.get()) && items(h.getLevel().getBlockEntity(a1)).getStackInSlot(0).getCount() == 5, "the Assembler stands, its diamonds in it");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a1).inflate(2.5)).isEmpty(), "and nothing was dropped");
            // a move box holding the Fabricator's console alone
            BlockPos a2 = h.absolutePos(new BlockPos(10, 2, 3));
            BlockPos p2 = place(h, 2, a2, Direction.SOUTH);
            items(h.getLevel().getBlockEntity(a2)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
            job((WeaponFabricatorBlockEntity) h.getLevel().getBlockEntity(a2));
            h.assertTrue(commands.performPrefixedCommand(source, "clone " + p2.getX() + " " + p2.getY() + " " + p2.getZ() + " " + p2.getX() + " " + p2.getY() + " " + p2.getZ() + " " + p2.getX() + " " + (p2.getY() + 6) + " " + p2.getZ() + " replace move") > 0, "the console alone is moved");
            h.assertTrue(h.getLevel().getBlockEntity(a2) instanceof WeaponFabricatorBlockEntity f && items(f).getStackInSlot(0).getCount() == 5 && f.state().working(), "the Fabricator stands, its diamonds and job in it");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a2).inflate(2.5)).isEmpty(), "and nothing was dropped");
            // a plain /clone of the whole Enhancer: the original stays as it was
            BlockPos a3 = h.absolutePos(new BlockPos(16, 2, 3));
            place(h, 1, a3, Direction.SOUTH);
            items(h.getLevel().getBlockEntity(a3)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
            BlockPos lo = a3.offset(-1, 0, -1), hi = a3.offset(1, 1, 1);
            h.assertTrue(commands.performPrefixedCommand(source, "clone " + lo.getX() + " " + lo.getY() + " " + lo.getZ() + " " + hi.getX() + " " + hi.getY() + " " + hi.getZ() + " " + lo.getX() + " " + (lo.getY() + 6) + " " + lo.getZ()) > 0, "the Enhancer is copied");
            h.assertTrue(h.getLevel().getBlockState(a3).is(ModBlocks.WEAPON_ENHANCER.get()) && items(h.getLevel().getBlockEntity(a3)).getStackInSlot(0).getCount() == 5, "the original is untouched");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a3).inflate(2.5)).isEmpty(), "and nothing was dropped");
            // a /setblock that clears the Assembler's second block and then sets nothing (the same block is there)
            BlockPos a4 = h.absolutePos(new BlockPos(4, 2, 10));
            BlockPos p4 = place(h, 0, a4, Direction.SOUTH);
            items(h.getLevel().getBlockEntity(a4)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
            String same = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(ModBlocks.WEAPON_ASSEMBLER_PART.get()) + "[facing=" + h.getLevel().getBlockState(p4).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING).getName() + "]";
            commands.performPrefixedCommand(source, "setblock " + p4.getX() + " " + p4.getY() + " " + p4.getZ() + " " + same + " replace");
            h.assertTrue(h.getLevel().getBlockState(a4).is(ModBlocks.WEAPON_ASSEMBLER.get()) && items(h.getLevel().getBlockEntity(a4)).getStackInSlot(0).getCount() == 5, "a /setblock that set nothing leaves the Assembler as it was");
            h.runAtTickTime(h.getTick() + 2, () -> {
                h.getLevel().destroyBlock(p4, true);
                AABB around = new AABB(a4).inflate(2.5);
                int diamonds = h.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().filter(e -> e.getItem().is(Items.DIAMOND)).mapToInt(e -> e.getItem().getCount()).sum();
                int machines = h.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().filter(e -> e.getItem().is(ModBlocks.WEAPON_ASSEMBLER.get().asItem())).mapToInt(e -> e.getItem().getCount()).sum();
                h.assertTrue(machines == 1 && diamonds == 5, "broken by its second block later, it drops itself and its diamonds: " + machines + " and " + diamonds);
                h.getLevel().getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
                h.succeed();
            });
        });
    }

    /**
     * D509: what clears a block, takes its block entity away and only then replaces it (as a ship being assembled does),
     * second block first, still doubles nothing: the mark is read without the block entity. And a /fill over a whole
     * machine empties it with no drops, as it does a chest.
     */
    @GameTest(template = EMPTY, batch = "machines_clone")
    public void what_takes_the_block_entity_before_replacing_still_doubles_nothing(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            TestPlayers.removeMobs(h);
            BlockPos main = h.absolutePos(new BlockPos(4, 2, 4));
            BlockPos part = place(h, 0, main, Direction.NORTH);
            items(h.getLevel().getBlockEntity(main)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
            for (BlockPos at : new BlockPos[]{part, main}) { // the second block first
                net.minecraft.world.Clearable.tryClear(h.getLevel().getBlockEntity(at));
                h.getLevel().removeBlockEntity(at);
                h.getLevel().setBlock(at, net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(), 2);
            }
            java.util.List<ItemEntity> left = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(main).inflate(2.5));
            h.assertTrue(left.isEmpty(), "nothing was dropped: " + left.stream().map(e -> e.getItem().toString()).toList());
            h.assertTrue(h.getLevel().getBlockState(main).is(net.minecraft.world.level.block.Blocks.BARRIER) && h.getLevel().getBlockState(part).is(net.minecraft.world.level.block.Blocks.BARRIER), "both blocks were replaced");

            BlockPos enhancer = h.absolutePos(new BlockPos(12, 2, 4));
            place(h, 1, enhancer, Direction.SOUTH);
            items(h.getLevel().getBlockEntity(enhancer)).setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
            BlockPos lo = enhancer.offset(-1, 0, -1), hi = enhancer.offset(1, 1, 1);
            h.assertTrue(h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()).withSuppressedOutput(),
                    "fill " + lo.getX() + " " + lo.getY() + " " + lo.getZ() + " " + hi.getX() + " " + hi.getY() + " " + hi.getZ() + " minecraft:stone replace") > 0, "the Enhancer is filled over with stone");
            java.util.List<ItemEntity> filled = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(enhancer).inflate(2.5));
            h.assertTrue(filled.isEmpty() && h.getLevel().getBlockState(enhancer).is(net.minecraft.world.level.block.Blocks.STONE), "it is gone with nothing dropped, as a chest would be: " + filled.stream().map(e -> e.getItem().toString()).toList());
            h.succeed();
        });
    }

    /** Gives a Fabricator a job under way: three emeralds, half made. */
    private static void job(WeaponFabricatorBlockEntity f) {
        CompoundTag job = new CompoundTag();
        job.put("Product", new ItemStack(Items.EMERALD, 3).save(new CompoundTag()));
        job.putInt("TicksLeft", 100);
        job.putInt("TicksTotal", 200);
        f.state().load(job);
    }

    /** Places machine {@code m} (0 Assembler, 1 Enhancer, 2 Fabricator) at this absolute spot; returns where its second block stands. */
    private static BlockPos place(GameTestHelper h, int m, BlockPos abs, Direction facing) {
        if (m == 0) {
            WeaponAssemblerBlock.placeMachine(h.getLevel(), abs, facing);
            return WeaponAssemblerBlock.companionPos(abs, facing);
        }
        if (m == 1) {
            WeaponEnhancerBlock.placeMachine(h.getLevel(), abs, facing);
            return WeaponEnhancerBlock.companionPos(abs);
        }
        WeaponFabricatorBlock.placeMachine(h.getLevel(), abs, facing);
        return WeaponFabricatorBlock.companionPos(abs, facing);
    }

    private static int dropped(GameTestHelper h, BlockPos a, BlockPos b, Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a, b).inflate(2)).stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static ItemStackHandler items(BlockEntity be) {
        if (be instanceof FaradayWardenBlockEntity w) return w.items();
        if (be instanceof WeaponAssemblerBlockEntity w) return w.items();
        if (be instanceof WeaponEnhancerBlockEntity w) return w.items();
        if (be instanceof WeaponFabricatorBlockEntity w) return w.items();
        throw new IllegalArgumentException("no machine of this mod: " + be);
    }

    private static String name(BlockEntity be) {
        return be == null ? "nothing" : be.getClass().getSimpleName();
    }
}
