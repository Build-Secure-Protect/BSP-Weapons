package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_core.api.BspRaidKits;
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
import com.mrgregles.bsp_weapons.registry.ModBlocks;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.warden.FaradayWardenBlockEntity;
import com.mrgregles.bsp_weapons.warden.FaradayWardenMenu;
import com.mrgregles.bsp_weapons.warden.Warding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.BiPredicate;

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

    /** The stack as BSP-Core marks raid kit gear. */
    static ItemStack kit(ItemStack stack) {
        CompoundTag mark = new CompoundTag();
        mark.putString("kit", "test");
        ItemStack kit = stack.copy();
        kit.getOrCreateTag().put(BspRaidKits.MARK_TAG, mark);
        return kit;
    }

    /**
     * Every item in the game that the slot takes is refused once it is a raid kit's: by the slot's rule, by the menu's slot, by a
     * shift-click and, where {@code pipes} is not null, by every pipe. {@code closed} is a slot that takes nothing by hand.
     */
    private static void refusesKits(GameTestHelper h, String machine, int slots, int closed, BiPredicate<Integer, ItemStack> fits, IItemHandler items, AbstractContainerMenu menu,
                                    ServerPlayer p, @javax.annotation.Nullable net.minecraft.world.level.block.entity.BlockEntity pipes) {
        for (int slot = 0; slot < slots; slot++) {
            int taken = 0;
            for (Item item : ForgeRegistries.ITEMS) {
                ItemStack plain = new ItemStack(item);
                if (plain.isEmpty() || !fits.test(slot, plain)) continue;
                taken++;
                ItemStack kit = kit(plain);
                String what = machine + ", slot " + slot + ", " + ForgeRegistries.ITEMS.getKey(item);
                h.assertTrue(BspRaidKits.isKitItem(kit), what + ": marked as a kit's");
                h.assertTrue(!fits.test(slot, kit), what + ": a raid kit's is refused");
                h.assertTrue(menu.getSlot(slot).mayPlace(plain) && !menu.getSlot(slot).mayPlace(kit), what + ": by the menu's slot too, which takes a plain one");
                p.getInventory().clearContent();
                p.getInventory().setItem(9, kit.copy());
                menu.quickMoveStack(p, slots);
                if (pipes != null) for (Direction side : new Direction[] {null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                    IItemHandler pipe = pipes.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElseThrow(IllegalStateException::new);
                    for (int into = 0; into < pipe.getSlots(); into++) {
                        h.assertTrue(!pipe.isItemValid(into, kit), what + ": a pipe is told so, from " + side);
                        h.assertTrue(pipe.insertItem(into, kit.copy(), false).getCount() == kit.getCount(), what + ": and brings none, from " + side);
                    }
                }
                // the player still has it: a Warden's ingot is used up at once, so an empty slot alone proves nothing
                h.assertTrue(p.getInventory().countItem(item) == 1, what + ": a shift-click leaves it with the player");
                for (int i = 0; i < items.getSlots(); i++) h.assertTrue(!BspRaidKits.isKitItem(items.getStackInSlot(i)), what + ": nothing got in: " + items.getStackInSlot(i));
            }
            h.assertTrue(slot == closed ? taken == 0 : taken > 0, machine + ", slot " + slot + " takes " + taken + " items that are no kit's");
        }
    }

    @GameTest(template = EMPTY, batch = "machine_kits")
    public void no_slot_of_the_four_machines_takes_raid_kit_gear_by_hand_shift_click_or_pipe(GameTestHelper h) {
        BlockPos assembler = new BlockPos(1, 2, 1), enhancer = new BlockPos(5, 2, 1), fabricator = new BlockPos(1, 2, 5), warden = new BlockPos(5, 2, 5);
        WeaponAssemblerBlock.placeMachine(h.getLevel(), h.absolutePos(assembler), Direction.SOUTH);
        WeaponEnhancerBlock.placeMachine(h.getLevel(), h.absolutePos(enhancer), Direction.SOUTH);
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(fabricator), Direction.SOUTH);
        h.setBlock(warden, ModBlocks.FARADAY_WARDEN.get());
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            WeaponAssemblerBlockEntity a = (WeaponAssemblerBlockEntity) h.getBlockEntity(assembler);
            for (var engram : ModItems.ENGRAMS) if (!Assembly.takes(a.items(), PartKind.STOCK)) a.items().setStackInSlot(Assembly.ENGRAM, new ItemStack(engram.get())); // the Stock's slot opens only for a weapon that has one
            h.assertTrue(Assembly.takes(a.items(), PartKind.STOCK), "the bench holds the Engram of a weapon with a stock");
            refusesKits(h, "Assembler", Assembly.SLOTS, -1, Assembly::fits, a.items(), new WeaponAssemblerMenu(1, p.getInventory(), a), p, null);
            WeaponEnhancerBlockEntity e = (WeaponEnhancerBlockEntity) h.getBlockEntity(enhancer);
            refusesKits(h, "Enhancer", Enhancing.SLOTS, -1, Enhancing::fits, e.items(), new WeaponEnhancerMenu(1, p.getInventory(), e), p, null);
            WeaponFabricatorBlockEntity f = (WeaponFabricatorBlockEntity) h.getBlockEntity(fabricator);
            refusesKits(h, "Fabricator", Fabricating.SLOTS, Fabricating.OUT, Fabricating::fits, f.items(), new WeaponFabricatorMenu(1, p.getInventory(), f), p, f);
            FaradayWardenBlockEntity w = (FaradayWardenBlockEntity) h.getBlockEntity(warden);
            refusesKits(h, "Warden", Warding.SLOTS, -1, Warding::fits, w.items(), new FaradayWardenMenu(1, p.getInventory(), w), p, w);
            h.assertTrue(w.charges() == 0, "and no kit's ingot became the Warden's charge");
            // the same ways in are open to what is no kit's
            p.getInventory().clearContent();
            p.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 3));
            new WeaponFabricatorMenu(1, p.getInventory(), f).quickMoveStack(p, Fabricating.SLOTS);
            h.assertTrue(f.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 3, "a plain ingot goes in by shift-click");
            IItemHandler top = f.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
            h.assertTrue(top.insertItem(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 2), false).isEmpty(), "and by pipe");
        } finally {
            p.getInventory().clearContent();
            p.discard();
            for (BlockPos at : new BlockPos[] {assembler, enhancer, fabricator, warden}) h.getLevel().destroyBlock(h.absolutePos(at), false);
        }
        h.succeed();
    }
}
