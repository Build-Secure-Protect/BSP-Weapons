package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlock;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorBlockEntity;
import com.mrgregles.bsp_weapons.fabricator.WeaponFabricatorMenu;
import com.mrgregles.bsp_weapons.item.JobCardItem;
import com.mrgregles.bsp_weapons.network.FabricatorActionPacket;
import com.mrgregles.bsp_weapons.network.WeaponsNetwork;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/**
 * The punch card (WP-16a; D651, D652, D654, D656, R1 to R3): the Blank Job Card and the Job Card, their recipes, the
 * Fabricator's CARD slot (one card, by hand only; a machine placed before gains it) and WRITE.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class JobCardGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static String key(Component c) {
        return c == null ? "null" : c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    private static String fabricateKey(String k) {
        return "fabricate." + BspWeapons.MODID + "." + k;
    }

    private static WeaponFabricatorBlockEntity place(GameTestHelper h, BlockPos tower) {
        WeaponFabricatorBlock.placeMachine(h.getLevel(), h.absolutePos(tower), Direction.SOUTH);
        WeaponFabricatorBlockEntity be = (WeaponFabricatorBlockEntity) h.getBlockEntity(tower);
        be.energy().set(be.energy().getMaxEnergyStored());
        return be;
    }

    @GameTest(template = EMPTY, batch = "job_card")
    public void a_job_card_names_its_job_and_cards_of_one_job_stack(GameTestHelper h) {
        Job barrel = Job.part(id("focused_barrel")), cell = Job.part(id("energy_cell"));
        ItemStack card = ModItems.JOB_CARD.get().of(barrel);
        h.assertTrue(barrel.equals(JobCardItem.jobOf(card)), "the card names its job: " + JobCardItem.jobOf(card));
        h.assertTrue(card.getHoverName().getString().equals("Job Card: Focused Barrel"), "and its name says it (R1): " + card.getHoverName().getString());
        h.assertTrue(new ItemStack(ModItems.BLANK_JOB_CARD.get()).getMaxStackSize() == 16 && card.getMaxStackSize() == 16, "cards stack to 16");
        h.assertTrue(ItemStack.isSameItemSameTags(card, ModItems.JOB_CARD.get().of(barrel)) && !ItemStack.isSameItemSameTags(card, ModItems.JOB_CARD.get().of(cell)), "cards of one job stack together, of two jobs never");
        h.assertTrue(JobCardItem.jobOf(new ItemStack(ModItems.BLANK_JOB_CARD.get())) == null && JobCardItem.jobOf(new ItemStack(Items.PAPER)) == null && JobCardItem.jobOf(new ItemStack(ModItems.JOB_CARD.get())) == null, "a blank card, paper, and a card with no job name none");
        h.assertTrue(JobCardItem.isCard(card) && JobCardItem.isCard(new ItemStack(ModItems.BLANK_JOB_CARD.get())) && !JobCardItem.isCard(new ItemStack(Items.PAPER)), "both kinds are cards, paper is not");
        Job recipe = Job.recipe(id("arc_grenade")), chip = Job.chip(id("piercing"));
        Job core = Job.recipe(id("weapon_core_4")); // a recipe whose id is not its result's
        h.assertTrue(ModItems.JOB_CARD.get().of(core).getHoverName().getString().equals("Job Card: " + Fabricating.name(core, h.getLevel()).getString()) && !ModItems.JOB_CARD.get().of(core).getHoverName().getString().contains(":weapon_core"),
                "a Core's card is named as its row is: " + ModItems.JOB_CARD.get().of(core).getHoverName().getString());
        h.assertTrue(ModItems.JOB_CARD.get().of(recipe).getHoverName().getString().equals("Job Card: Arc Grenade") && ModItems.JOB_CARD.get().of(chip).getHoverName().getString().equals("Job Card: Piercing Chip"),
                "a recipe's card and a chip's card name what they make: " + ModItems.JOB_CARD.get().of(recipe).getHoverName().getString() + " / " + ModItems.JOB_CARD.get().of(chip).getHoverName().getString());
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "job_card")
    public void the_recipes_make_a_blank_card_and_wipe_a_written_one(GameTestHelper h) {
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            TransientCraftingContainer grid = new TransientCraftingContainer(p.inventoryMenu, 3, 3);
            grid.setItem(0, new ItemStack(Items.PAPER));
            grid.setItem(4, new ItemStack(Items.REDSTONE));
            grid.setItem(8, new ItemStack(Items.IRON_NUGGET));
            var made = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel()).map(r -> r.assemble(grid, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
            h.assertTrue(made.is(ModItems.BLANK_JOB_CARD.get()) && made.getCount() == 1, "paper, a redstone dust and an iron nugget, anywhere in the grid, make one Blank Job Card (D651, R1): " + made);
            TransientCraftingContainer wipe = new TransientCraftingContainer(p.inventoryMenu, 2, 2);
            wipe.setItem(3, ModItems.JOB_CARD.get().of(Job.part(id("focused_barrel"))));
            var blank = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, wipe, h.getLevel()).map(r -> r.assemble(wipe, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
            h.assertTrue(blank.is(ModItems.BLANK_JOB_CARD.get()) && blank.getCount() == 1 && !blank.hasTag(), "a written card alone comes back blank, to be written again (D656): " + blank);
        } finally {
            p.discard();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "job_card")
    public void the_card_slot_takes_one_card_by_hand_only_and_an_old_machine_gains_it(GameTestHelper h) {
        BlockPos tower = new BlockPos(5, 2, 5);
        WeaponFabricatorBlockEntity be = place(h, tower);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            ItemStack blank = new ItemStack(ModItems.BLANK_JOB_CARD.get()), written = ModItems.JOB_CARD.get().of(Job.part(id("focused_barrel")));
            h.assertTrue(Fabricating.fits(Fabricating.CARD, blank) && Fabricating.fits(Fabricating.CARD, written), "CARD takes a blank card and a written one (R2)");
            h.assertTrue(!Fabricating.fits(Fabricating.CARD, new ItemStack(Items.PAPER)) && !Fabricating.fits(Fabricating.CARD, new ItemStack(Items.IRON_INGOT)), "and nothing else");
            for (int s = 0; s < Fabricating.CARD; s++) h.assertTrue(!Fabricating.fits(s, blank), "no other slot takes a card: " + s);
            WeaponFabricatorMenu menu = new WeaponFabricatorMenu(1, p.getInventory(), be);
            h.assertTrue(be.items().getSlotLimit(Fabricating.CARD) == 1 && menu.slots.get(Fabricating.CARD).getMaxStackSize() == 1, "one card at a time");
            p.getInventory().setItem(9, blank.copyWithCount(5));
            menu.quickMoveStack(p, Fabricating.SLOTS); // the first of the inventory's slots in the menu
            h.assertTrue(be.items().getStackInSlot(Fabricating.CARD).getCount() == 1 && p.getInventory().getItem(9).getCount() == 4, "a shift-click puts one card in CARD and keeps the rest: " + be.items().getStackInSlot(Fabricating.CARD));
            // no pipe, bus or hopper reaches CARD, from any side: none takes the card out, none puts one in an empty CARD
            for (Direction d : new Direction[] {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, null}) {
                IItemHandler pipe = be.getCapability(ForgeCapabilities.ITEM_HANDLER, d).orElse(null);
                h.assertTrue(pipe != null, "the machine has its pipe handler on " + d);
                be.items().setStackInSlot(Fabricating.CARD, blank.copy());
                h.assertTrue(pipe.extractItem(Fabricating.CARD, 1, false).isEmpty() && be.items().getStackInSlot(Fabricating.CARD).getCount() == 1, "no pipe takes the card out, from " + d);
                be.items().setStackInSlot(Fabricating.CARD, ItemStack.EMPTY);
                h.assertTrue(!pipe.isItemValid(Fabricating.CARD, written) && pipe.insertItem(Fabricating.CARD, written.copy(), false).getCount() == 1 && be.items().getStackInSlot(Fabricating.CARD).isEmpty(), "nor puts one in, from " + d);
            }
            // a machine saved before CARD existed: four slots in its tag
            ItemStackHandler old = new ItemStackHandler(4);
            old.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, 7));
            old.setStackInSlot(Fabricating.OUT, new ItemStack(Items.REDSTONE, 2));
            CompoundTag tag = be.saveWithoutMetadata();
            tag.put("Items", old.serializeNBT());
            be.load(tag);
            h.assertTrue(be.items().getSlots() == Fabricating.SLOTS && be.items().getStackInSlot(Fabricating.MATERIAL).getCount() == 7 && be.items().getStackInSlot(Fabricating.OUT).getCount() == 2
                    && be.items().getStackInSlot(Fabricating.CARD).isEmpty(), "a machine placed before gains CARD and keeps what it held: " + be.items().getSlots());
        } finally {
            p.getInventory().clearContent();
            p.discard();
            h.getLevel().destroyBlock(h.absolutePos(tower), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "job_card")
    public void write_punches_the_chosen_rows_job_on_the_card(GameTestHelper h) {
        BlockPos tower = new BlockPos(5, 2, 5);
        WeaponFabricatorBlockEntity be = place(h, tower);
        ServerPlayer p = TestPlayers.mockServerPlayer(h);
        try {
            Job barrel = Job.part(id("focused_barrel")), cell = Job.part(id("energy_cell"));
            h.assertTrue(key(be.write()).equals(fabricateKey("no_card")), "WRITE with no card: refused");
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            h.assertTrue(key(be.write()).equals(fabricateKey("no_row")) && be.items().getStackInSlot(Fabricating.CARD).is(ModItems.BLANK_JOB_CARD.get()), "with no row chosen: refused, the card blank");
            be.choose(barrel);
            h.assertTrue(be.write() == null && barrel.equals(JobCardItem.jobOf(be.items().getStackInSlot(Fabricating.CARD))) && be.items().getStackInSlot(Fabricating.CARD).getCount() == 1,
                    "with a row chosen the card is punched with its job, for nothing (D651, R3): " + be.items().getStackInSlot(Fabricating.CARD));
            be.choose(cell);
            h.assertTrue(key(be.write()).equals(fabricateKey("card_written")) && barrel.equals(JobCardItem.jobOf(be.items().getStackInSlot(Fabricating.CARD))), "a written card is not written over: it is crafted blank first (D656)");
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            be.choose(Job.part(id("no_such_part"))); // a row saved before its part type left the data
            h.assertTrue(key(be.write()).equals(fabricateKey("no_row")) && be.items().getStackInSlot(Fabricating.CARD).is(ModItems.BLANK_JOB_CARD.get()), "a row no longer in the catalogue is never punched");
            be.choose(cell);
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get(), 3)); // more than one, as only a command could put there
            h.assertTrue(be.write() == null && be.items().getStackInSlot(Fabricating.CARD).getCount() == 3, "however many cards sit there, none is lost: " + be.items().getStackInSlot(Fabricating.CARD));
            // through the action as the server runs it, for a player with this machine's screen open
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            BlockPos abs = h.absolutePos(tower);
            p.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() + 2.5);
            h.assertTrue(FabricatorActionPacket.apply(p, abs, FabricatorActionPacket.WRITE, 0) == null && be.items().getStackInSlot(Fabricating.CARD).is(ModItems.BLANK_JOB_CARD.get()), "with no screen open the action does nothing");
            p.containerMenu = new WeaponFabricatorMenu(1, p.getInventory(), be);
            int row = Fabricating.catalogue(h.getLevel()).indexOf(barrel);
            FabricatorActionPacket.apply(p, abs, FabricatorActionPacket.CHOOSE, row);
            h.assertTrue(FabricatorActionPacket.apply(p, abs, FabricatorActionPacket.WRITE, 0) == null && barrel.equals(JobCardItem.jobOf(be.items().getStackInSlot(Fabricating.CARD))), "WRITE by the action punches the chosen row's job");
            h.assertTrue(Integer.parseInt(WeaponsNetwork.PROTOCOL) >= 14, "the menu gained a slot and the action a key, so the protocol did: 14 or later");
            // an EMP's stop holds the reader as it holds MAKE
            be.items().setStackInSlot(Fabricating.CARD, new ItemStack(ModItems.BLANK_JOB_CARD.get()));
            com.mrgregles.bsp_weapons.machine.EmpStops.stop(h.getLevel(), abs, 100);
            h.assertTrue(key(be.write()).equals(fabricateKey("stopped")) && be.items().getStackInSlot(Fabricating.CARD).is(ModItems.BLANK_JOB_CARD.get()), "stopped: WRITE is refused, the card blank");
        } finally {
            com.mrgregles.bsp_weapons.machine.EmpStops.clear();
            p.discard();
            h.getLevel().destroyBlock(h.absolutePos(tower), false);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "job_card")
    public void the_cards_and_the_recipe_pages_tell_what_a_card_does(GameTestHelper h) throws java.io.IOException {
        String tip = "tooltip." + BspWeapons.MODID + ".";
        h.assertTrue(tips(h, new ItemStack(ModItems.BLANK_JOB_CARD.get())).equals(java.util.List.of(tip + "blank_job_card")), "a blank card says where it is written (R8)");
        h.assertTrue(tips(h, ModItems.JOB_CARD.get().of(Job.part(id("focused_barrel")))).equals(java.util.List.of(tip + "job_card", tip + "job_card_wipe")), "a written one what it does, and how it is blank again");
        for (ItemStack odd : new ItemStack[] {ModItems.JOB_CARD.get().of(Job.part(id("no_such_part"))), ModItems.JOB_CARD.get().of(Job.chip(id("ricochet")))})
            h.assertTrue(tips(h, odd).equals(java.util.List.of(tip + "job_card_unknown", tip + "job_card_wipe")), "one this server cannot make says so: " + tips(h, odd));
        h.assertTrue(tips(h, new ItemStack(ModItems.JOB_CARD.get())).equals(java.util.List.of(tip + "job_card", tip + "job_card_wipe")), "the card a recipe viewer shows, nothing on it, tells what cards do");
        com.google.gson.JsonObject lang;
        try (var in = JobCardGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/lang/en_us.json")) {
            lang = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        String[][] told = {{"weapon_fabricator", "Job Card", "CARD", "from below", "Leave the cell out of an Applied Energistics 2 pattern", "too little for another batch is taken out from below", "not stamped with Damage"}, {"job_card", "WRITE", "Leave the catalyst out of a pattern", "leave it out of the pattern too", "comes back blank", "by hand", "leave the cell out of the pattern as well", "too low for another batch is taken out from below", "use a cell not stamped with Damage"},
                {"arc_disruptor", "Applied Energistics 2", "each by itself"}, {"arc_grenade", "Applied Energistics 2"}, {"plasma_grenade", "three seconds", "within those 4 blocks", "server's own PvP setting", "hostile creatures only", "deals 6 damage at its centre", "lies for 8 seconds", "wait 20 seconds", " 8,000 mB", "stamped with Damage"}, {"faraday_warden", "Applied Energistics 2", "put a Warden by your drives", "whatever storage is left"}};
        for (String[] page : told) for (int i = 1; i < page.length; i++)
            h.assertTrue(lang.get("jei." + BspWeapons.MODID + ".info." + page[0]).getAsString().contains(page[i]), page[0] + "'s page tells of: " + page[i]);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "job_card")
    public void a_cards_row_is_brought_into_view_and_a_card_faces_who_looks_at_it(GameTestHelper h) throws java.io.IOException {
        h.assertTrue(Fabricating.scrollTo(28, 0, 10) == 19 && Fabricating.scrollTo(10, 0, 10) == 1, "a row below is the last in view (R4)");
        h.assertTrue(Fabricating.scrollTo(3, 12, 10) == 3 && Fabricating.scrollTo(0, 12, 10) == 0, "one above the first");
        h.assertTrue(Fabricating.scrollTo(9, 0, 10) == 0 && Fabricating.scrollTo(12, 12, 10) == 12 && Fabricating.scrollTo(-1, 7, 10) == 7, "one in view, or none, moves nothing");
        for (String card : new String[] {"blank_job_card", "job_card"}) {
            com.google.gson.JsonObject display;
            try (var in = JobCardGameTests.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/models/item/" + card + ".json")) {
                display = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("display");
            }
            // the card lies flat, its face up and its cut corner far left: a slot is looked at from the south, a frame's item from the north
            h.assertTrue(turned(display, "gui", 0, 1, 0).distance(0, 0, 1) < 1e-3 && turned(display, "gui", 0, 0, -1).distance(0, 1, 0) < 1e-3 && turned(display, "gui", -1, 0, 0).distance(-1, 0, 0) < 1e-3, card + " is face on and upright in a slot (R1)");
            h.assertTrue(turned(display, "fixed", 0, 1, 0).distance(0, 0, -1) < 1e-3 && turned(display, "fixed", 0, 0, -1).distance(0, 1, 0) < 1e-3 && turned(display, "fixed", -1, 0, 0).distance(1, 0, 0) < 1e-3, card + " too in an item frame");
        }
        h.succeed();
    }

    /** A direction of the model as the game turns it for that view. */
    private static org.joml.Vector3f turned(com.google.gson.JsonObject display, String view, float x, float y, float z) {
        var r = display.getAsJsonObject(view).getAsJsonArray("rotation");
        float rad = (float) Math.PI / 180;
        return new org.joml.Quaternionf().rotationXYZ(r.get(0).getAsFloat() * rad, r.get(1).getAsFloat() * rad, r.get(2).getAsFloat() * rad).transform(new org.joml.Vector3f(x, y, z));
    }

    private static java.util.List<String> tips(GameTestHelper h, ItemStack stack) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        stack.getItem().appendHoverText(stack, h.getLevel(), lines, net.minecraft.world.item.TooltipFlag.NORMAL);
        return lines.stream().map(JobCardGameTests::key).toList();
    }
}
