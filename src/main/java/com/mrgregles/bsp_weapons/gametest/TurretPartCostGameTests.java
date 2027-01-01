package com.mrgregles.bsp_weapons.gametest;

import com.google.gson.JsonParser;
import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.enhancer.MachineEnergy;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.Fabrication;
import com.mrgregles.bsp_weapons.fabricator.Job;
import com.mrgregles.bsp_weapons.fabricator.RecipePage;
import com.mrgregles.bsp_weapons.factory.ComponentFactoryBlockEntity;
import com.mrgregles.bsp_weapons.factory.ComponentRecipe;
import com.mrgregles.bsp_weapons.factory.TurretComponent;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.registry.ModItems;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * WP-18n: a turret's parts take turret components beside their metal, and its base and AI block are crafted from them. That the
 * Fabricator's screen and JEI draw them needs a client.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class TurretPartCostGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY, BATCH = "turret_part_cost";

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static Item item(TurretComponent c) {
        return ModItems.COMPONENTS.get(c).get();
    }

    private static String key(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(c);
    }

    private static void use(Map<ResourceLocation, PartType> types) {
        WeaponData.acceptSync(WeaponData.materials(), WeaponData.bands(), types, WeaponData.patterns(), WeaponData.catalysts(), WeaponData.augments(), WeaponData.turrets());
    }

    /** What every turret part takes in the second slot, as settled. */
    private static Map<String, Need> settled() {
        Map<String, Need> m = new HashMap<>();
        Object[][] rows = {{"heavy_turret_chassis", "servo_motor", 4}, {"light_turret_chassis", "servo_motor", 2}, {"turret_siege_bore", "turret_plate", 4}, {"turret_feed", "servo_motor", 2},
                {"turret_drive", "servo_motor", 3}, {"turret_sensor", "control_board", 2}, {"light_turret_armour", "turret_plate", 4}, {"heavy_turret_armour", "turret_plate", 8},
                {"turret_full_shield", "emitter", 4}, {"turret_barrel_shield", "emitter", 3},
                // the Siege turret's (D918)
                {"dreadnought_chassis", "turret_plate", 16}, {"artillery_chassis", "servo_motor", 8}, {"beam_chassis", "emitter", 8}, {"siege_barrel", "turret_plate", 4}, {"beam_barrel", "emitter", 4},
                {"cutting_lens_1", "emitter", 2}, {"cutting_lens_2", "emitter", 4}, {"cutting_lens_3", "emitter", 8}, {"auto_loader", "servo_motor", 4}, {"coolant_jacket", "field_coil", 4},
                {"siege_drive", "servo_motor", 6}, {"rangefinder", "control_board", 4}, {"light_siege_armour", "turret_plate", 8}, {"heavy_siege_armour", "turret_plate", 16},
                {"full_siege_shield", "emitter", 8}, {"siege_barrel_shield", "emitter", 6}};
        for (Object[] r : rows) m.put((String) r[0], new Need(id((String) r[1]), false, (Integer) r[2]));
        for (String sort : new String[]{"", "focused_", "scatter_"}) {
            m.put("turret_" + sort + "laser_barrel", new Need(id("emitter"), false, 2));
            m.put("turret_" + sort + "autocannon_barrel", new Need(id("servo_motor"), false, 1));
        }
        return m;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void every_turret_part_and_no_weapon_part_takes_its_components(GameTestHelper h) {
        Map<String, Need> settled = settled();
        WeaponDataPacket sent = WeaponDataPacket.current();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        sent.encode(buf);
        WeaponDataPacket heard = WeaponDataPacket.decode(buf);
        h.assertTrue(buf.readableBytes() == 0, "a client reads all of it");
        int turret = 0;
        for (PartType t : WeaponData.partTypes().values()) {
            Need want = settled.get(t.id().getPath());
            h.assertTrue(t.kind().turret() == (want != null), t.id() + ": a turret's part is in the list, and only that");
            h.assertTrue(Objects.equals(t.extra(), want) && Objects.equals(Fabricating.extraNeed(Job.part(t.id()), h.getLevel()), want), t.id() + " takes " + want + ", got " + t.extra());
            PartType there = heard.partTypes().get(t.id());
            h.assertTrue(there != null && Objects.equals(there.extra(), want) && there.cost() == t.cost(), "and a client hears the same: " + there);
            if (want != null) turret++;
        }
        h.assertTrue(turret == settled.size() && turret == 32, "sixteen for each turret: " + turret);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void without_its_components_no_turret_part_is_made_and_nothing_is_spent(GameTestHelper h) {
        for (Map.Entry<String, Need> e : settled().entrySet()) {
            Job job = Job.part(id(e.getKey()));
            Need need = e.getValue();
            int cost = WeaponData.partType(job.id()).cost(), charge = Fabricating.cost(job, h.getLevel());
            Item right = BuiltInRegistries.ITEM.get(need.id()), wrong = item(TurretComponent.SERVO_GEAR);
            ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
            MachineEnergy energy = new MachineEnergy(20000, 1000, charge);
            Fabrication state = new Fabrication();
            inv.setStackInSlot(Fabricating.MATERIAL, new ItemStack(Items.IRON_INGOT, cost + 1));
            for (ItemStack extra : List.of(ItemStack.EMPTY, new ItemStack(wrong, 64), need.count() == 1 ? ItemStack.EMPTY : new ItemStack(right, need.count() - 1))) {
                inv.setStackInSlot(Fabricating.EXTRA, extra.copy());
                Component why = Fabricating.make(job, inv, energy, state, h.getLevel(), h.getLevel().random);
                h.assertTrue(key(why).equals("fabricate." + BspWeapons.MODID + ".need_extra") && ((TranslatableContents) why.getContents()).getArgs()[0].equals(need.count()), job + " with " + extra + " says what is missing: " + why);
                h.assertTrue(!state.working() && energy.getEnergyStored() == charge && inv.getStackInSlot(Fabricating.MATERIAL).getCount() == cost + 1 && ItemStack.matches(inv.getStackInSlot(Fabricating.EXTRA), extra), "nothing is spent");
            }
            inv.setStackInSlot(Fabricating.EXTRA, new ItemStack(right, need.count() + 1));
            h.assertTrue(Fabricating.make(job, inv, energy, state, h.getLevel(), h.getLevel().random) == null && state.working(), job + " starts with them in");
            h.assertTrue(inv.getStackInSlot(Fabricating.MATERIAL).getCount() == 1 && inv.getStackInSlot(Fabricating.EXTRA).getCount() == 1 && energy.getEnergyStored() == 0, "it takes " + cost + " of the metal, " + need.count() + " of the component and its charge: " + inv.getStackInSlot(Fabricating.EXTRA));
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_second_slot_takes_the_components_parts_ask_for(GameTestHelper h) {
        for (TurretComponent c : TurretComponent.values()) {
            boolean asked = settled().values().stream().anyMatch(n -> n.id().equals(id(c.id())));
            h.assertTrue(Fabricating.fits(Fabricating.EXTRA, new ItemStack(item(c))) == asked, c + " in the second slot: " + asked);
            for (int slot : new int[]{Fabricating.MATERIAL, Fabricating.ROLL, Fabricating.OUT, Fabricating.CARD}) h.assertTrue(!Fabricating.fits(slot, new ItemStack(item(c))), c + " goes in no other: " + slot);
        }
        // with a card in, pipes bring only the component its part takes
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        ItemStack card = ModItems.JOB_CARD.get().of(Job.part(id("turret_sensor")));
        inv.setStackInSlot(Fabricating.CARD, card);
        for (TurretComponent c : TurretComponent.values())
            h.assertTrue(Fabricating.pipeFits(Fabricating.EXTRA, new ItemStack(item(c)), inv, new Fabrication(), h.getLevel()) == (c == TurretComponent.CONTROL_BOARD), "a Sensor's card lets in Control Boards alone: " + c);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_part_whose_component_this_server_lacks_is_not_offered(GameTestHelper h) {
        Map<ResourceLocation, PartType> before = new HashMap<>(WeaponData.partTypes());
        ResourceLocation feed = id("turret_feed");
        PartType t = before.get(feed);
        h.assertTrue(Fabricating.offered(Job.part(feed), h.getLevel()), "a Feed is offered");
        Map<ResourceLocation, PartType> changed = new HashMap<>(before);
        changed.put(feed, new PartType(t.id(), t.kind(), t.modifiers(), t.classes(), t.ammo(), t.cost(), t.through(), t.disrupt(), t.turret(), Need.ofTag("bsp_weapons:no_such_thing", 1)));
        try {
            use(changed);
            h.assertTrue(!Fabricating.offered(Job.part(feed), h.getLevel()) && Fabricating.catalogue(h.getLevel()).stream().noneMatch(j -> j.equals(Job.part(feed))), "not when nothing here meets what it asks for");
        } finally {
            use(before);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_base_and_the_ai_block_are_crafted_from_components(GameTestHelper h) {
        ItemStack plate = new ItemStack(item(TurretComponent.TURRET_PLATE)), motor = new ItemStack(item(TurretComponent.SERVO_MOTOR)), board = new ItemStack(item(TurretComponent.CONTROL_BOARD));
        ItemStack redstone = new ItemStack(Items.REDSTONE_BLOCK), hopper = new ItemStack(Items.HOPPER), eye = new ItemStack(Items.OBSERVER), comparator = new ItemStack(Items.COMPARATOR);
        for (int tier = 1; tier <= 5; tier++) {
            ItemStack core = ModItems.WEAPON_CORE.get().of(tier);
            ItemStack base = CraftingGameTests.craft(h, plate, redstone, plate, motor, core, motor, plate, hopper, plate);
            h.assertTrue(base.is(ModItems.TURRET_BASE.get()) && base.getCount() == 1, "a base with a Core of tier " + tier + ": " + base);
            ItemStack ai = CraftingGameTests.craft(h, plate, eye, plate, board, core, board, plate, comparator, plate);
            h.assertTrue(tier == 2 ? ai.is(ModItems.TURRET_AI.get()) && ai.getCount() == 1 : ai.isEmpty(), "an AI block from a Tier II Core alone: " + tier + ", " + ai);
        }
        ItemStack core = ModItems.WEAPON_CORE.get().of(2);
        h.assertTrue(CraftingGameTests.craft(h, plate, redstone, plate, board, core, board, plate, hopper, plate).isEmpty(), "no base from Control Boards");
        Need steel = Need.ofTag("forge:ingots/steel", 1);
        if (steel.obtainable()) {
            ItemStack s = steel.ingredient().getItems()[0].copyWithCount(1);
            h.assertTrue(CraftingGameTests.craft(h, s, redstone, s, s, core, s, s, hopper, s).isEmpty() && CraftingGameTests.craft(h, s, eye, s, s, core, s, s, comparator, s).isEmpty(), "and neither from bare steel");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_recipe_pages_show_the_components_and_how_they_are_made(GameTestHelper h) {
        for (Map.Entry<String, Need> e : settled().entrySet()) {
            RecipePage page = RecipePage.of(Job.part(id(e.getKey())), h.getLevel());
            h.assertTrue(page != null && page.extras().size() == 1 && page.extras().get(0).is(BuiltInRegistries.ITEM.get(e.getValue().id())) && page.extras().get(0).getCount() == e.getValue().count(), e.getKey() + " shows " + e.getValue() + ": " + page);
        }
        List<TurretComponent> shown = new ArrayList<>();
        for (ComponentRecipe r : ComponentRecipe.all(h.getLevel())) {
            TurretComponent c = TurretComponent.byId(r.id().getPath().substring("component/".length()));
            h.assertTrue(c != null && r.result().is(item(c)), "a component's own: " + r.id());
            shown.add(c);
        }
        List<TurretComponent> want = new ArrayList<>(List.of(TurretComponent.values()));
        if (!Need.ofTag("forge:ingots/steel", 1).obtainable()) want.remove(TurretComponent.TURRET_PLATE); // steel comes from other mods
        h.assertTrue(shown.equals(want), "one page each, in the screen's order: " + shown);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_information_pages_say_the_figures_the_game_goes_by(GameTestHelper h) {
        var lang = JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(BspWeapons.class.getResourceAsStream("/assets/" + BspWeapons.MODID + "/lang/en_us.json")), StandardCharsets.UTF_8)).getAsJsonObject();
        String factory = lang.get("jei." + BspWeapons.MODID + ".info.component_factory").getAsString();
        String[] seconds = {"ten", "seven", "five"};
        int[] ticks = {200, 140, 100};
        for (int i = 0; i < 3; i++) {
            h.assertTrue(ComponentFactoryBlockEntity.jobTicks(i) == ticks[i], seconds[i] + " seconds with " + i + " Speed Upgrades");
            String fe = String.format(Locale.ROOT, "%,d FE", ComponentFactoryBlockEntity.jobCharge(i));
            h.assertTrue(factory.contains(seconds[i]) && factory.contains(fe), "it says " + seconds[i] + " and " + fe);
        }
        for (String w : List.of("Second Line", "Speed Upgrades", "on its back", "64 finished")) h.assertTrue(factory.contains(w), "it says " + w);
        for (TurretComponent c : TurretComponent.values()) {
            String name = lang.get("item." + BspWeapons.MODID + "." + c.id()).getAsString();
            h.assertTrue(factory.contains(name), "it names the " + name);
        }
        h.assertTrue(lang.get("jei." + BspWeapons.MODID + ".info.weapon_fabricator").getAsString().contains("turret components in the second slot"), "and the Fabricator's page says where they go");
        h.succeed();
    }
}
