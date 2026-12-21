package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlock;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerBlockEntity;
import com.mrgregles.bsp_weapons.assembler.WeaponAssemblerMenu;
import com.mrgregles.bsp_weapons.enhancer.Enhancing;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlock;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerBlockEntity;
import com.mrgregles.bsp_weapons.enhancer.WeaponEnhancerMenu;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorMenu;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * A shift-click that grows or shrinks a machine's stack in place tells the machine, so the chunk is saved with it and those
 * near see it: otherwise the machine would load again with what it held before, items made or lost (WP-15f).
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class MachineSlotsGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** The chunk marked saved, then one shift-click of the menu's slot {@code index}: whether the chunk is to be saved again. */
    private static boolean savedAfter(GameTestHelper h, BlockPos at, AbstractContainerMenu menu, ServerPlayer p, int index) {
        LevelChunk chunk = h.getLevel().getChunkAt(h.absolutePos(at));
        chunk.setUnsaved(false);
        menu.quickMoveStack(p, index);
        return chunk.isUnsaved();
    }

    @GameTest(template = EMPTY, batch = "machine_slots")
    public void a_shift_click_that_merges_into_or_out_of_a_machines_stack_is_saved(GameTestHelper h) {
        BlockPos assembler = new BlockPos(1, 2, 1), enhancer = new BlockPos(5, 2, 1), fabricator = new BlockPos(1, 2, 5);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(assembler), Direction.SOUTH);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(enhancer), Direction.SOUTH);
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(fabricator), Direction.SOUTH);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            // the Assembler: ten barrels in, ten more shift-clicked: six merge into its stack in place
            WeaponAssemblerBlockEntity a = (WeaponAssemblerBlockEntity) h.getBlockEntity(assembler);
            ItemStack barrel = ModItems.part(id("focused_barrel")).of(id("tetrium"), Rarity.NORMAL);
            int barrels = Assembly.slotFor(PartKind.BARREL), most = barrel.getMaxStackSize();
            a.items().setStackInSlot(barrels, barrel.copyWithCount(most - 6));
            WeaponAssemblerMenu am = new WeaponAssemblerMenu(1, p.getInventory(), a);
            p.getInventory().clearContent();
            p.getInventory().setItem(9, barrel.copyWithCount(10));
            h.assertTrue(savedAfter(h, assembler, am, p, Assembly.SLOTS) && a.items().getStackInSlot(barrels).getCount() == most && p.getInventory().getItem(9).getCount() == 4,
                    "into the Assembler: the machine's stack grows and the chunk is to be saved: " + a.items().getStackInSlot(barrels));
            // and out again, with room for only part of it: the machine's stack shrinks in place
            p.getInventory().clearContent();
            for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            p.getInventory().setItem(9, barrel.copyWithCount(most - 3));
            h.assertTrue(savedAfter(h, assembler, am, p, barrels) && a.items().getStackInSlot(barrels).getCount() == most - 3 && p.getInventory().getItem(9).getCount() == most,
                    "out of the Assembler: three leave, the rest stay, and the chunk is to be saved: " + a.items().getStackInSlot(barrels));
            // the Enhancer: ingots merging into REPAIR
            WeaponEnhancerBlockEntity e = (WeaponEnhancerBlockEntity) h.getBlockEntity(enhancer);
            e.items().setStackInSlot(Enhancing.REPAIR, new ItemStack(Items.IRON_INGOT, 60));
            WeaponEnhancerMenu em = new WeaponEnhancerMenu(1, p.getInventory(), e);
            p.getInventory().clearContent();
            p.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 10));
            h.assertTrue(savedAfter(h, enhancer, em, p, Enhancing.SLOTS) && e.items().getStackInSlot(Enhancing.REPAIR).getCount() == 64,
                    "into the Enhancer: the chunk is to be saved: " + e.items().getStackInSlot(Enhancing.REPAIR));
            // the Fabricator: gems merging into MATERIAL
            WeaponFabricatorBlockEntity f = (WeaponFabricatorBlockEntity) h.getBlockEntity(fabricator);
            f.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.DIAMOND, 60));
            WeaponFabricatorMenu fm = new WeaponFabricatorMenu(1, p.getInventory(), f);
            p.getInventory().clearContent();
            p.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 10));
            h.assertTrue(savedAfter(h, fabricator, fm, p, Fabricating.SLOTS) && f.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 64,
                    "into the Fabricator: the chunk is to be saved: " + f.items().getStackInSlot(Fabricating.MATERIAL));
        } finally {
            p.getInventory().clearContent();
            p.discard();
            for (BlockPos at : new BlockPos[] {assembler, enhancer, fabricator}) h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }
}
