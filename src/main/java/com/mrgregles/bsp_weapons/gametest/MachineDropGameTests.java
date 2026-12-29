package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/**
 * What a mined machine gives: the four machines and their other blocks ask for the right tool, and that tool is a
 * pickaxe, any pickaxe; mined with one a machine drops itself, and by hand or with an axe it drops nothing.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MachineDropGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    @GameTest(template = EMPTY, batch = "machine_drop")
    public void a_pickaxe_is_every_machines_tool_and_a_mined_machine_drops_itself(GameTestHelper h) {
        Map<Block, Item> machines = Map.of(
                ModBlocks.WEAPON_ASSEMBLER.get(), ModItems.WEAPON_ASSEMBLER.get(),
                ModBlocks.WEAPON_ENHANCER.get(), ModItems.WEAPON_ENHANCER.get(),
                ModBlocks.WEAPON_FABRICATOR.get(), ModItems.WEAPON_FABRICATOR.get(),
                ModBlocks.TURRET_ASSEMBLER.get(), ModItems.TURRET_ASSEMBLER.get(),
                ModBlocks.COMPONENT_FACTORY.get(), ModItems.COMPONENT_FACTORY.get());
        List<Block> halves = List.of(ModBlocks.WEAPON_ASSEMBLER_PART.get(), ModBlocks.WEAPON_ENHANCER_TOP.get(), ModBlocks.WEAPON_FABRICATOR_CONSOLE.get(), ModBlocks.TURRET_ASSEMBLER_PART.get(), ModBlocks.COMPONENT_FACTORY_PART.get());
        ItemStack pick = new ItemStack(Items.WOODEN_PICKAXE), axe = new ItemStack(Items.IRON_AXE);
        BlockPos at = h.absolutePos(new BlockPos(4, 2, 4));
        for (Map.Entry<Block, Item> machine : machines.entrySet()) {
            BlockState state = machine.getKey().defaultBlockState();
            h.assertTrue(state.requiresCorrectToolForDrops(), state + " asks for the right tool");
            h.assertTrue(pick.isCorrectToolForDrops(state), "a wooden pickaxe is the right tool for " + state);
            h.assertTrue(!axe.isCorrectToolForDrops(state) && !ItemStack.EMPTY.isCorrectToolForDrops(state), "an axe and a bare hand are not, for " + state);
            List<ItemStack> drops = Block.getDrops(state, h.getLevel(), at, null, null, pick);
            h.assertTrue(drops.size() == 1 && drops.get(0).is(machine.getValue()) && drops.get(0).getCount() == 1, state + " drops itself: " + drops);
        }
        for (Block half : halves) {
            BlockState state = half.defaultBlockState();
            h.assertTrue(pick.isCorrectToolForDrops(state) && !axe.isCorrectToolForDrops(state), "a pickaxe is the right tool for " + state);
            h.assertTrue(Block.getDrops(state, h.getLevel(), at, null, null, pick).isEmpty(), state + " has no drop of its own: the machine's is given by its other half");
        }
        h.succeed();
    }
}
