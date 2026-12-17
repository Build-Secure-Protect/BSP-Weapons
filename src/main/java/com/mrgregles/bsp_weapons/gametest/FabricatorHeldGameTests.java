package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModItems;
import com.mrgregles.bsp_weapons.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * G3 (D493): a Fabricator job held because its Engram left ROLL is known as held, by the server and by what clients are
 * sent, once; while held its time stands and so does the progress a client runs on by the world's clock, and nothing more
 * is sent; with the Engram back it goes on, plays its start once more (no more than once a second) and finishes. The amber look on the printer and the screen runs in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class FabricatorHeldGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** The progress a client would show, from what the server would send it now; the block entity hears it as a client does. */
    private static float heardProgress(WeaponFabricatorBlockEntity be) {
        CompoundTag sent = be.getUpdateTag();
        sent.remove("Energy");
        be.load(sent);
        return be.shownProgress(0);
    }

    @GameTest(template = EMPTY, batch = "fabricator_held", timeoutTicks = 400)
    public void a_job_whose_engram_leaves_roll_shows_as_held_and_goes_on_when_it_is_back(GameTestHelper h) {
        Item charged = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "charged_magnatite_ingot"));
        if (charged == null || charged == Items.AIR) { h.fail("bsp_core:charged_magnatite_ingot is not registered in the test run"); return; }
        BlockPos tower = new BlockPos(5, 2, 5);
        TestGround.whenRunning(h, () -> {
            WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(tower), Direction.SOUTH);
            WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(tower);
            if (be == null) { h.fail("no Fabricator at " + tower); return; }
            ResourceLocation engramId = ForgeRegistries.ITEMS.getKey(ModItems.ARC_GRENADE_ENGRAM.get());
            be.energy().set(be.energy().getMaxEnergyStored());
            be.choose(Job.recipe(id("arc_grenade")));
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(charged, 4));
            be.items().setStackInSlot(Fabricating.EXTRA, new ItemStack(Items.REDSTONE, 4));
            be.items().setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get()));
            h.assertTrue(be.make() == null, "the grenade job starts");
            CompoundTag started = be.getUpdateTag();
            h.assertTrue(!be.held() && be.heldFor() == null && !started.getBoolean("Held") && engramId.toString().equals(started.getString("Needs")), "running with its Engram in ROLL it is not held, and clients are told the Engram it needs: " + started);
            int[] left = new int[1], syncs = new int[1];
            float[] shown = new float[1];
            h.startSequence()
                    .thenExecuteAfter(10, () -> {
                        syncs[0] = be.syncs();
                        be.items().setStackInSlot(Fabricating.ROLL, ItemStack.EMPTY);
                    })
                    .thenExecuteAfter(2, () -> {
                        h.assertTrue(be.held() && be.heldFor() == ModItems.ARC_GRENADE_ENGRAM.get(), "with ROLL empty the job is held for the Arc Grenade Engram");
                        h.assertTrue(be.syncs() == syncs[0] + 1 && be.getUpdateTag().getBoolean("Held"), "clients are sent the hold once, and told it is held: " + (be.syncs() - syncs[0]) + " sends");
                        left[0] = be.state().ticksLeft();
                        shown[0] = heardProgress(be);
                        h.assertTrue(left[0] > 0 && left[0] < Fabricating.ticks() && shown[0] > 0 && shown[0] < 1, "it was stopped part way: " + left[0] + " ticks left, shown at " + shown[0]);
                    })
                    .thenExecuteAfter(20, () -> {
                        h.assertTrue(be.state().ticksLeft() == left[0], "while held its time stands: " + be.state().ticksLeft() + " ticks left, was " + left[0]);
                        h.assertTrue(be.shownProgress(0) == shown[0], "and a client's printer stands with it: " + be.shownProgress(0) + ", was " + shown[0]);
                        h.assertTrue(be.syncs() == syncs[0] + 1, "nothing more is sent while it stays held: " + (be.syncs() - syncs[0]) + " sends");
                        h.assertTrue(MachineSoundGameTests.heard(h, tower, ModSounds.FABRICATOR_START) == 1 && MachineSoundGameTests.heardAny(h, tower) == 1, "being held plays nothing");
                        be.items().setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get()));
                    })
                    .thenExecuteAfter(2, () -> {
                        h.assertTrue(!be.held() && be.heldFor() == null && !be.getUpdateTag().getBoolean("Held"), "with the Engram back the job is no longer held, and clients are told");
                        h.assertTrue(be.syncs() == syncs[0] + 2, "the end of the hold is sent once: " + (be.syncs() - syncs[0]) + " sends");
                        h.assertTrue(be.state().ticksLeft() < left[0], "its time runs again: " + be.state().ticksLeft() + " ticks left, was " + left[0]);
                        h.assertTrue(MachineSoundGameTests.heard(h, tower, ModSounds.FABRICATOR_START) == 2, "going on plays the start once more");
                        be.items().setStackInSlot(Fabricating.ROLL, ItemStack.EMPTY);
                    })
                    .thenExecuteAfter(2, () -> {
                        h.assertTrue(be.held(), "out again, held again");
                        be.items().setStackInSlot(Fabricating.ROLL, new ItemStack(ModItems.ARC_GRENADE_ENGRAM.get()));
                    })
                    .thenExecuteAfter(2, () -> {
                        h.assertTrue(!be.held() && MachineSoundGameTests.heard(h, tower, ModSounds.FABRICATOR_START) == 2, "back again within the second: it goes on without a second start sound");
                        shown[0] = heardProgress(be);
                    })
                    .thenExecuteAfter(5, () -> h.assertTrue(be.shownProgress(0) > shown[0], "and a client's printer runs on: " + be.shownProgress(0) + ", was " + shown[0]))
                    .thenExecuteAfter(Fabricating.ticks(), () -> {
                        ItemStack out = be.items().getStackInSlot(Fabricating.OUT);
                        h.assertTrue(out.is(ModItems.ARC_GRENADE.get()) && out.getCount() == 4, "the job finishes: four grenades in OUT, got " + out);
                        h.assertTrue(!be.held() && MachineSoundGameTests.heard(h, tower, ModSounds.FABRICATOR_DONE) == 1 && MachineSoundGameTests.heard(h, tower, ModSounds.FABRICATOR_START) == 2, "the finish plays once and the start no more");
                    })
                    .thenSucceed();
        });
    }
}
