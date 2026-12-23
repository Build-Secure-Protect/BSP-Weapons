package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Fabrication;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.JobLook;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.machine.EmpStops;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.io.IOException;
import java.nio.file.Files;

/**
 * The card reader on the Weapon Fabricator's console (WP-16c; D654, R7): what its lamp shows, what everyone near is told of it
 * and when, WRITE's dip, and that the drawn card and lamp stand where the block model's reader is.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class ReaderGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final BlockPos TOWER = new BlockPos(5, 2, 5);

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStack card(Job job) {
        return ModItems.JOB_CARD.get().of(job);
    }

    private static WeaponFabricatorBlockEntity place(GameTestHelper h) {
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(TOWER), Direction.SOUTH);
        WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(TOWER);
        be.energy().set(be.energy().getMaxEnergyStored());
        return be;
    }

    @GameTest(template = EMPTY, batch = "reader")
    public void the_lamp_tells_waiting_running_and_short_of_charge(GameTestHelper h) {
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        MachineEnergy full = new MachineEnergy(20000, 1, 20000), none = new MachineEnergy(20000, 1, 0);
        Fabrication idle = new Fabrication(), working = new Fabrication(), held = new Fabrication();
        CompoundTag job = new CompoundTag();
        job.put("Product", new ItemStack(Items.STICK).save(new CompoundTag()));
        job.putInt("TicksLeft", 40);
        job.putInt("TicksTotal", 80);
        working.load(job);
        job.putString("Needs", BspWeapons.MODID + ":arc_grenade_engram"); // and ROLL does not hold it
        held.load(job);
        h.assertTrue(Fabricating.lamp(inv, working, full, h.getLevel()) == JobLook.LAMP_DARK && Fabricating.cardLook(inv) == JobLook.NO_CARD, "no card: dark, a job of MAKE's running or not");
        inv.setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
        h.assertTrue(Fabricating.lamp(inv, idle, full, h.getLevel()) == JobLook.LAMP_DARK && Fabricating.cardLook(inv) == JobLook.BLANK_CARD, "a blank card: seen, the lamp dark");
        inv.setStackInSlot(Fabricating.CARD, card(Job.part(id("focused_barrel"))));
        h.assertTrue(Fabricating.cardLook(inv) == JobLook.WRITTEN_CARD, "a written one is seen as written");
        h.assertTrue(Fabricating.lamp(inv, idle, full, h.getLevel()) == JobLook.LAMP_WAITS, "waiting for inputs: teal");
        h.assertTrue(Fabricating.lamp(inv, idle, none, h.getLevel()) == JobLook.LAMP_SHORT, "short of charge: red");
        h.assertTrue(Fabricating.lamp(inv, working, none, h.getLevel()) == JobLook.LAMP_RUNS, "its job running: gold, the charge spent already");
        h.assertTrue(Fabricating.lamp(inv, held, full, h.getLevel()) == JobLook.LAMP_WAITS, "the job held for its Engram waits: teal");
        inv.setStackInSlot(Fabricating.CARD, card(Job.part(id("no_such_part"))));
        h.assertTrue(Fabricating.lamp(inv, idle, full, h.getLevel()) == JobLook.LAMP_DARK, "a job this server does not have: dark");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "reader")
    public void everyone_near_is_told_of_the_card_and_the_lamp_once_as_they_change(GameTestHelper h) {
        WeaponFabricatorBlockEntity be = place(h);
        try {
            be.getUpdatePacket(); // what those near hold
            int before = be.syncs();
            EmpStops.stop(h.getLevel(), h.absolutePos(TOWER), 100); // a stopped machine does not tick, its card is seen all the same
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("focused_barrel"))));
            CompoundTag told = be.getUpdateTag();
            h.assertTrue(be.syncs() == before + 1 && told.getByte("Card") == JobLook.WRITTEN_CARD && told.getByte("Lamp") == JobLook.LAMP_WAITS, "a card put in is told at once: " + (be.syncs() - before) + " sends, " + told);
            EmpStops.clear();
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("energy_cell"))));
            h.assertTrue(be.syncs() == before + 1, "another written card looks the same");
            be.items().setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 64));
            be.serverTick();
            h.assertTrue(be.state().working() && be.getUpdateTag().getByte("Lamp") == JobLook.LAMP_RUNS, "the job starts: gold is told with it");
            int running = be.syncs();
            h.assertTrue(running > before + 1, "and it is sent");
            be.items().setStackInSlot(Fabricating.CARD, ItemStack.EMPTY);
            CompoundTag out = be.getUpdateTag();
            h.assertTrue(be.syncs() == running + 1, "a card taken out is told at once too");
            h.assertTrue(out.getByte("Card") == JobLook.NO_CARD && out.getByte("Lamp") == JobLook.LAMP_DARK && out.getBoolean("Working"), "the card taken out mid-job: the reader empty and dark, the job still told");
        } finally {
            EmpStops.clear();
            h.getLevel().destroyBlock(h.absolutePos(TOWER), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "reader")
    public void the_lamp_goes_red_and_teal_with_the_charge_though_no_slot_changes(GameTestHelper h) {
        TestGround.whenRunning(h, () -> {
            WeaponFabricatorBlockEntity be = place(h);
            Job barrel = Job.part(id("focused_barrel"));
            int cost = Fabricating.cost(barrel, h.getLevel());
            be.items().setStackInSlot(Fabricating.CARD, card(barrel));
            be.energy().set(cost); // one charge step holds both figures, so the gauge's own telling says nothing of it
            int[] sends = new int[1];
            h.startSequence()
                    .thenExecuteAfter(15, () -> {
                        sends[0] = be.syncs();
                        be.energy().set(cost - 1);
                        be.getUpdateTag(); // a player's chunk is sent before the machine has looked: the others are still to be told
                        be.getUpdatePacket(); // and so is the packet Forge makes for one player whose break of it is refused
                    })
                    .thenExecuteAfter(15, () -> {
                        h.assertTrue(Fabricating.lamp(be.items(), be.state(), be.energy(), h.getLevel()) == JobLook.LAMP_SHORT, "one FE short is red");
                        h.assertTrue(be.syncs() > sends[0], "and told within ten ticks");
                        sends[0] = be.syncs();
                    })
                    .thenExecuteAfter(25, () -> {
                        h.assertTrue(be.syncs() == sends[0], "once, and nothing more while it only waits: " + (be.syncs() - sends[0]));
                        be.energy().set(cost);
                    })
                    .thenExecuteAfter(15, () -> h.assertTrue(be.syncs() == sends[0] + 1 && be.getUpdateTag().getByte("Lamp") == JobLook.LAMP_WAITS, "and teal again once the charge is back: " + (be.syncs() - sends[0])))
                    .thenExecute(() -> {
                        be.items().setStackInSlot(Fabricating.CARD, ItemStack.EMPTY);
                        sends[0] = be.syncs();
                    })
                    .thenExecuteAfter(25, () -> h.assertTrue(be.syncs() == sends[0], "an idle machine with no card sends nothing"))
                    .thenExecute(() -> h.getLevel().destroyBlock(h.absolutePos(TOWER), false))
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "reader")
    public void write_dips_the_card_for_those_who_see_it_and_nothing_else_does(GameTestHelper h) {
        WeaponFabricatorBlockEntity be = place(h);
        WeaponFabricatorBlockEntity seen = new WeaponFabricatorBlockEntity(h.absolutePos(TOWER), be.getBlockState()); // as a client hears it
        seen.setLevel(h.getLevel());
        try {
            be.choose(Job.part(id("focused_barrel")));
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            h.assertTrue(be.write() == null, "written before anyone looked");
            seen.load(be.getUpdateTag());
            h.assertTrue(seen.dipAge(0) == -1 && seen.cardShown() == JobLook.WRITTEN_CARD && seen.lampShown() == JobLook.LAMP_WAITS, "a machine come into view shows its card and lamp and no dip");
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            seen.load(be.getUpdateTag());
            h.assertTrue(seen.cardShown() == JobLook.BLANK_CARD && seen.dipAge(0) == -1, "a blank card put in: no dip");
            be.items().setStackInSlot(Fabricating.CARD, card(Job.part(id("energy_cell"))));
            seen.load(be.getUpdateTag());
            h.assertTrue(seen.cardShown() == JobLook.WRITTEN_CARD && seen.dipAge(0) == -1, "nor a written one put in its place by hand");
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            seen.load(be.getUpdateTag());
            h.assertTrue(be.write() == null, "WRITE");
            seen.load(be.getUpdateTag());
            h.assertTrue(seen.dipAge(0) == 0 && seen.cardShown() == JobLook.WRITTEN_CARD, "WRITE dips it: " + seen.dipAge(0));
            for (int i = 0; i < 3; i++) seen.clientTick();
            seen.load(be.getUpdateTag());
            h.assertTrue(seen.dipAge(0.5f) == 3.5f, "three ticks on, hearing of the machine again does not start it over: " + seen.dipAge(0.5f));
            for (int i = 3; i < JobLook.DIP_TICKS; i++) seen.clientTick();
            h.assertTrue(seen.dipAge(0) == -1, "over after its ten ticks");
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            h.assertTrue(be.write() == null, "another");
            seen.load(be.getUpdateTag());
            seen.clientTick();
            be.items().setStackInSlot(Fabricating.CARD, ItemStack.EMPTY);
            seen.load(be.getUpdateTag());
            h.assertTrue(seen.dipAge(0) == -1, "a card taken out as it dips ends the dip");
            CompoundTag fewer = be.getUpdateTag(); // the block replaced by another within a tick: its count starts again
            fewer.putByte("Card", (byte) JobLook.WRITTEN_CARD);
            fewer.putInt("Writes", 0);
            seen.load(fewer);
            h.assertTrue(seen.dipAge(0) == -1, "a count that falls is no dip");
        } finally {
            h.getLevel().destroyBlock(h.absolutePos(TOWER), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "reader")
    public void the_dip_goes_under_and_back_and_punches_at_the_bottom(GameTestHelper h) {
        h.assertTrue(JobLook.dip(-1) == 0 && JobLook.dip(0) == 0 && JobLook.dip(JobLook.DIP_TICKS) == 0, "up before and after");
        h.assertTrue(Math.abs(JobLook.dip(JobLook.PUNCH_TICK) - JobLook.DIP) < 0.001, "deepest as it is punched");
        for (float t = 0.5f; t <= JobLook.PUNCH_TICK; t += 0.5f) h.assertTrue(JobLook.dip(t) > JobLook.dip(t - 0.5f), "down all the way to it: " + t);
        float top = JobLook.CARD_BOTTOM + JobLook.CARD_ROWS * JobLook.PIXEL, lip = JobLook.READER[4] + 0.1f; // the slot's rim stands a tenth over the block
        h.assertTrue(top - JobLook.DIP < lip, "at the bottom the card is out of sight in the reader, so its holes never appear in view: " + (top - JobLook.DIP) + " under " + lip);
        h.assertTrue(!JobLook.punched(JobLook.WRITTEN_CARD, 0) && !JobLook.punched(JobLook.WRITTEN_CARD, JobLook.PUNCH_TICK - 0.1f) && JobLook.punched(JobLook.WRITTEN_CARD, JobLook.PUNCH_TICK), "blank going down, punched coming up");
        h.assertTrue(JobLook.punched(JobLook.WRITTEN_CARD, -1) && !JobLook.punched(JobLook.BLANK_CARD, -1), "at rest as the card is");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "reader")
    public void the_card_and_the_lamp_stand_where_the_models_reader_is(GameTestHelper h) throws IOException {
        for (String model : new String[] {"weapon_fabricator", "weapon_fabricator_parked"}) {
            JsonArray elements = JsonParser.parseString(Files.readString(ModList.get().getModFileById(BspWeapons.MODID).getFile().findResource("assets", BspWeapons.MODID, "models", "block", model + ".json"))).getAsJsonObject().getAsJsonArray("elements");
            h.assertTrue(has(elements, JobLook.READER) && has(elements, JobLook.LAMP), model + " has the reader and its lamp where the game draws the card and the light");
            boolean floor = true; // every whole voxel right under the reader is there, so it stands on the console
            for (int x = 28; x < 31; x++) for (int z = 4; z < 7; z++) {
                boolean there = false;
                for (JsonElement e : elements) {
                    float[] f = corner(e, "from"), t = corner(e, "to");
                    if (t[1] == JobLook.READER[1] && f[0] <= x && t[0] >= x + 1 && 16 - t[2] <= z && 16 - f[2] >= z + 1) there = true;
                }
                floor &= there;
            }
            h.assertTrue(floor, model + ": the reader stands on the console's top");
        }
        for (JsonElement e : JsonParser.parseString(Files.readString(ModList.get().getModFileById(BspWeapons.MODID).getFile().findResource("assets", BspWeapons.MODID, "models", "block", "weapon_fabricator.json"))).getAsJsonObject().getAsJsonArray("elements")) {
            float[] f = corner(e, "from"), t = corner(e, "to"); // from three blocks off, straight ahead of the console, at a standing eye: the lamp's middle is in sight
            float[] eye = {29.5f, 25.9f, -48}, lamp = {29.5f, 10.75f, JobLook.LAMP[2] - 0.05f};
            h.assertTrue(!crosses(eye, lamp, new float[] {f[0], f[1], 16 - t[2]}, new float[] {t[0], t[1], 16 - f[2]}), "nothing of the machine stands before the lamp: " + e);
        }
        float right = JobLook.CARD_X + JobLook.CARD_COLUMNS * JobLook.PIXEL;
        h.assertTrue(JobLook.CARD_X > 28 && right < 31, "the card is within the console's own width, so nothing shows beside it as it dips: " + JobLook.CARD_X + " to " + right);
        h.assertTrue(JobLook.CARD_Z > JobLook.READER[2] && JobLook.CARD_Z < JobLook.READER[5] && JobLook.CARD_BOTTOM > JobLook.READER[1] && JobLook.CARD_BOTTOM < JobLook.READER[4], "its foot in the reader");
        float top = JobLook.CARD_BOTTOM + JobLook.CARD_ROWS * JobLook.PIXEL, hidden = (JobLook.READER[4] + 0.1f - JobLook.CARD_BOTTOM) / (JobLook.CARD_ROWS * JobLook.PIXEL);
        h.assertTrue(top < 16 && hidden > 0.25f && hidden < 0.5f, "about a third of it in the reader, the rest in sight: " + hidden);
        for (int[] hole : JobLook.HOLES) h.assertTrue(hole[0] >= 0 && hole[0] < JobLook.CARD_COLUMNS && hole[1] >= 2 && hole[1] < JobLook.CARD_ROWS - 1, "every hole is in the paper");
        h.succeed();
    }

    /** Whether the model has the box, given front at z 0 as the machine's look is, the model's front being its south face. */
    private static boolean has(JsonArray elements, float[] box) {
        for (JsonElement e : elements) {
            float[] f = corner(e, "from"), t = corner(e, "to");
            if (near(f[0], box[0]) && near(f[1], box[1]) && near(16 - t[2], box[2]) && near(t[0], box[3]) && near(t[1], box[4]) && near(16 - f[2], box[5])) return true;
        }
        return false;
    }

    private static float[] corner(JsonElement e, String which) {
        JsonArray a = e.getAsJsonObject().getAsJsonArray(which);
        return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    /** Whether the line from a to b passes through the box. */
    private static boolean crosses(float[] a, float[] b, float[] low, float[] high) {
        float in = 0, out = 1;
        for (int i = 0; i < 3; i++) {
            float d = b[i] - a[i];
            if (Math.abs(d) < 1e-6f) {
                if (a[i] <= low[i] || a[i] >= high[i]) return false;
                continue;
            }
            float p = (low[i] - a[i]) / d, q = (high[i] - a[i]) / d;
            in = Math.max(in, Math.min(p, q));
            out = Math.min(out, Math.max(p, q));
        }
        return out - in > 1e-6f;
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.002f;
    }
}
