package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.JobLook;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * What the Gantry Printer's job looks like, as far as a server can check it (R25, R26): what clients are told about a job,
 * and the maths the renderer and the sparks read. The drawing itself is client code and runs in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class JobLookGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    @GameTest(template = EMPTY, batch = "job_look", timeoutTicks = 400)
    public void clients_hear_the_product_and_its_time_while_a_job_runs_and_nothing_of_it_when_idle(GameTestHelper h) {
        BlockPos tower = new BlockPos(5, 2, 5);
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(tower), Direction.SOUTH);
        WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(tower);
        be.energy().set(be.energy().getMaxEnergyStored());
        CompoundTag idle = be.getUpdateTag();
        h.assertTrue(!idle.getBoolean("Working") && !idle.contains("Product") && !idle.contains("TicksLeft"), "idle: no product is told");
        h.assertTrue(!idle.contains("Items") && !idle.contains("Job"), "the slots and the chosen row are never told this way");
        be.choose(Job.part(id("focused_barrel")));
        be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 3));
        h.assertTrue(be.make() == null, "the job starts");
        CompoundTag working = be.getUpdateTag();
        h.assertTrue(working.getBoolean("Working") && ItemStack.matches(ItemStack.of(working.getCompound("Product")), be.state().product()), "working: the product under way is told");
        h.assertTrue(working.getInt("TicksLeft") == be.state().ticksLeft() && working.getInt("TicksTotal") == Fabricating.ticks(), "with its ticks left and in all");
        h.assertTrue(!working.contains("Items") && !working.contains("Job"), "and still not the slots");
        // a block entity that hears the tag shows that product, and none once it hears the machine has stopped
        WeaponFabricatorBlockEntity heard = new WeaponFabricatorBlockEntity(be.getBlockPos(), be.getBlockState());
        heard.setLevel(h.getLevel());
        heard.load(working);
        ItemStack barrel = be.state().product().copy();
        h.assertTrue(ItemStack.matches(heard.shown(), barrel), "the hearer shows the barrel");
        h.assertTrue(heard.shownProgress(0) == 0 && heard.landed().isEmpty(), "at the job's start, with nothing on the tray");
        int half = Fabricating.ticks() / 2;
        h.runAfterDelay(half, () -> {
            float p = heard.shownProgress(0);
            h.assertTrue(Math.abs(p - half / (float) Fabricating.ticks()) < 0.05f, "half way by its own clock the hearer is half way: " + p);
        });
        h.runAfterDelay(Fabricating.ticks() + 3 + JobLook.LANDING + JobLook.LYING + 1, () -> h.assertTrue(heard.landed().isEmpty(), "two seconds on the tray is bare"));
        h.assertTrue(JobLook.of(heard.shown()) == JobLook.Build.PART, "as a part's build");
        h.runAfterDelay(Fabricating.ticks() + 3, () -> {
            CompoundTag stopped = be.getUpdateTag();
            h.assertTrue(!stopped.getBoolean("Working") && !stopped.contains("Product"), "after the job: nothing is told");
            h.assertTrue(!be.items().getStackInSlot(Fabricating.OUT).isEmpty(), "the product is in OUT at once, whatever the tray shows");
            h.assertTrue(heard.shownProgress(0) == 1, "left unheard, the hearer waits at the end");
            heard.load(stopped);
            h.assertTrue(heard.shown().isEmpty(), "the hearer shows nothing on the bed");
            h.assertTrue(ItemStack.matches(heard.landed(), barrel) && heard.landedFor(0) == 0, "and the barrel starting for the tray");
            heard.load(working);
            h.assertTrue(ItemStack.matches(heard.landed(), barrel) && ItemStack.matches(heard.shown(), barrel), "a card's next job, begun at once, leaves it on its way (R25)");
        });
        h.runAfterDelay(Fabricating.ticks() + 3 + JobLook.LANDING + JobLook.LYING + 2, h::succeed);
    }

    @GameTest(template = EMPTY, batch = "job_look")
    public void each_product_has_its_build_and_the_head_parks_rasters_over_the_bed_and_parks_again(GameTestHelper h) {
        h.assertTrue(JobLook.of(new ItemStack(ModItems.part(id("focused_barrel")))) == JobLook.Build.PART, "a part");
        h.assertTrue(JobLook.of(new ItemStack(ModItems.AUGMENT_CHIP.get())) == JobLook.Build.CHIP, "a chip");
        h.assertTrue(JobLook.of(new ItemStack(ModItems.BLANK_ENGRAM.get())) == JobLook.Build.ENGRAM, "a slate");
        h.assertTrue(JobLook.of(new ItemStack(ModItems.WEAPON_CORE.get())) == JobLook.Build.CORE, "a Core");
        h.assertTrue(JobLook.of(new ItemStack(ModItems.ENERGY_ROUND.get(), 8)) == JobLook.Build.STACK && JobLook.of(new ItemStack(ModItems.CATALYST_ITEMS.get(0).get())) == JobLook.Build.STACK, "rounds and catalysts as a stack");
        for (JobLook.Build b : JobLook.Build.values()) {
            h.assertTrue(JobLook.done(b, 0) == 0 && JobLook.done(b, 1) == b.steps, b + ": nothing stands at the start, everything at the end");
            h.assertTrue(JobLook.headX(b, 0) == JobLook.PARKED_X && JobLook.headZ(b, 0) == JobLook.PARKED_Z && JobLook.headY(b, 0) == JobLook.PARKED_Y, b + ": parked at the start");
            h.assertTrue(JobLook.headX(b, 1) == JobLook.PARKED_X && JobLook.headZ(b, 1) == JobLook.PARKED_Z && JobLook.headY(b, 1) == JobLook.PARKED_Y, b + ": parked at the end");
            int last = 0;
            for (int i = 0; i <= 400; i++) {
                float p = i / 400f, x = JobLook.headX(b, p), z = JobLook.headZ(b, p);
                h.assertTrue(x >= 6 && x + 2 <= 26 && z >= 3 && z + 2 <= 14, b + " at " + p + ": the head stays between the posts, got " + x + ", " + z);
                int done = JobLook.done(b, p);
                float y = JobLook.headY(b, p);
                h.assertTrue(y >= JobLook.BED_Y + 1 && y + 5 <= 16, b + " at " + p + ": the head stays over the bed and inside the block's height, nozzle at " + y);
                if (b != JobLook.Build.ENGRAM) h.assertTrue(y >= JobLook.BED_Y + done || z >= 10.25f, b + " at " + p + ": the nozzle is never inside what stands finished (nozzle " + y + ", " + done + " steps, z " + z + ")");
                h.assertTrue(done >= last && done <= b.steps, b + " at " + p + ": steps only ever add");
                last = done;
            }
        }
        Vec3 from = JobLook.landing(0), to = JobLook.landing(1);
        h.assertTrue(from.y < 9 && from.x > 6 && from.x < 26, "the product leaves from the bed");
        h.assertTrue(to.x > 28 && to.x < 31 && to.z > 12 && to.z < 15 && to.y >= 11 && to.y < 12.5, "and ends in the tray at the back right, got " + to);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "job_look")
    public void the_models_voxels_land_in_the_right_block_whichever_way_the_machine_faces(GameTestHelper h) {
        BlockPos tower = new BlockPos(40, 70, -12);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlockPos console = WeaponFabricatorBlock.companionPos(tower, facing);
            h.assertTrue(BlockPos.containing(JobLook.world(tower, facing, 2, 8, 8)).equals(tower), facing + ": the tower's voxels are in the tower's space");
            h.assertTrue(BlockPos.containing(JobLook.world(tower, facing, 29, 8, 8)).equals(console), facing + ": the console's voxels are in the console's space");
            Vec3 front = JobLook.world(tower, facing, 8, 8, 0), back = JobLook.world(tower, facing, 8, 8, 16);
            Vec3 way = front.subtract(back);
            h.assertTrue(Math.abs(way.x - facing.getStepX()) < 1e-6 && Math.abs(way.z - facing.getStepZ()) < 1e-6 && Math.abs(way.y) < 1e-6, facing + ": z 0 is the front, a block ahead of z 16");
            h.assertTrue(Math.abs(front.y - (tower.getY() + 0.5)) < 1e-6, facing + ": sixteen voxels to the block in height");
        }
        h.succeed();
    }
}
