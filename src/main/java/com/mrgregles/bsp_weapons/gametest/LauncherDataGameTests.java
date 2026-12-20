package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.fabricator.Fabricating;
import com.mrgregles.bsp_weapons.fabricator.FabricatingRecipe;
import com.mrgregles.bsp_weapons.item.EngramItem;
import com.mrgregles.bsp_weapons.item.PartItem;
import com.mrgregles.bsp_weapons.item.WeaponItem;
import com.mrgregles.bsp_weapons.network.WeaponDataPacket;
import com.mrgregles.bsp_weapons.parts.Need;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.Validation;
import com.mrgregles.bsp_weapons.parts.WeaponKind;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * WP-13a, the Siege Launcher's data (D519 to D550): its class, its blast's reach by the roll and its two barrels, its three
 * warheads in the Optic's place, its rounds-only Cell, its fixed drum and rocket life, its items, recipes and loot share.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class LauncherDataGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation LAUNCHER = id("siege_launcher");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** A launcher of iron parts (band 1: its metal changes nothing that is tested here) with this barrel, cell and warhead. */
    private static WeaponSpec launcher(int tier, Rarity roll, String barrel, String cell, String warhead, Rarity partRoll) {
        ResourceLocation iron = id("iron");
        List<PartSpec> parts = List.of(new PartSpec(PartKind.BARREL, id(barrel), iron, partRoll), new PartSpec(PartKind.CELL, id(cell), iron, partRoll),
                new PartSpec(PartKind.GRIP, id("standard_grip"), iron, partRoll), new PartSpec(PartKind.WARHEAD, id(warhead), iron, partRoll),
                new PartSpec(PartKind.STOCK, id("skeleton_stock"), iron, partRoll));
        return new WeaponSpec(LAUNCHER, tier, parts, roll, List.of());
    }

    private static WeaponSpec launcher(Rarity roll, String barrel) {
        return launcher(1, roll, barrel, "magazine", "standard_warhead", Rarity.NORMAL);
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    @GameTest(template = EMPTY, batch = "launcher_data")
    public void the_siege_launcher_is_a_shoulder_class_with_a_warhead_in_the_optics_place(GameTestHelper h) {
        Pattern p = WeaponData.pattern(LAUNCHER);
        h.assertTrue(p != null && p.kind() == WeaponKind.PROJECTILE, "the class loads, a projectile class");
        h.assertTrue(p.slots().equals(List.of(PartKind.BARREL, PartKind.CELL, PartKind.GRIP, PartKind.WARHEAD, PartKind.STOCK)), "barrel, cell, grip, warhead and stock: " + p.slots());
        h.assertTrue(id("blast_rocket").equals(p.round()) && p.shoulder() && p.noSprint() && p.roundsOnly() && near(p.damageCap(), 40), "it loads Blast Rockets, rides the shoulder, is not sprinted with, takes a rounds cell, Damage to 40");
        h.assertTrue(p.blast() != null && p.blast().radius().equals(List.of(4.0, 5.0, 6.0, 8.0)) && near(p.base().get(Stat.RANGE), 160) && near(p.base().get(Stat.SHOT_SPEED), 1), "its blast: 4, 5, 6 and 8 blocks by the roll; its rocket a block a tick for 160 blocks at Tier I");
        h.assertTrue(Need.ofTag("forge:ingots/steel", 8).equals(p.signature()), "its Engram is written with eight steel: " + p.signature());
        Sheet b = p.base();
        h.assertTrue(near(b.get(Stat.DAMAGE), 16) && b.get(Stat.PIERCING) == 0 && near(b.get(Stat.FIRE_RATE), 0.67) && b.get(Stat.CHARGE_TIME) == 0 && b.get(Stat.CAPACITY) == 4 && near(b.get(Stat.RECHARGE), 60)
                && near(b.get(Stat.SPREAD), 0.5) && b.get(Stat.ZOOM) == 1 && b.get(Stat.HEAT_CAP) == 100 && near(b.get(Stat.BLOCK_DAMAGE), 20) && b.get(Stat.RICOCHETS) == 0 && b.get(Stat.DURABILITY) == 300 && near(b.get(Stat.BLAST_RADIUS), 4),
                "the sheet as decided (D521, D523): a shot every second and a half, four to a drum, three seconds' Recharge before the Magazine: " + b);
        h.assertTrue(p.shotHeat() == 20 && p.shotWear() == 3 && near(p.damageGrowth(), 0.4), "20 heat and three points a shot, two fifths of the usual growth");
        var blast = h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(com.mrgregles.bsp_weapons.weapon.Damage.BLAST);
        h.assertTrue(blast.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) && blast.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN), "the blast is an explosion to armour and enchantments, and hurts a creature hit a moment before");
        h.assertTrue(ModItems.weapon(LAUNCHER) != null && EngramItem.patternOf(new ItemStack(ModItems.ENGRAMS.get(5).get())) == p, "it is an item, and so is its Engram");
        h.assertTrue(ModItems.BLAST_ROCKET.get().getMaxStackSize(new ItemStack(ModItems.BLAST_ROCKET.get())) == 16, "Blast Rockets stack to sixteen");
        // every other class keeps its Optic, takes any Cell and has no blast
        for (String other : ModItems.WEAPONS) {
            Pattern o = WeaponData.pattern(id(other));
            if (o == p) continue;
            h.assertTrue(o.blast() == null && !o.roundsOnly() && !o.slots().contains(PartKind.WARHEAD), other + " has no blast, no warhead and takes any cell");
        }
        // clients are told
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        WeaponDataPacket.current().encode(buf);
        Pattern told = WeaponDataPacket.decode(buf).patterns().get(LAUNCHER);
        h.assertTrue(told != null && told.blast() != null && told.blast().equals(p.blast()) && told.roundsOnly() && told.slots().equals(p.slots()), "the packet carries the blast, the cell rule and the warhead slot to the client");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_data")
    public void a_launchers_blast_reaches_by_its_roll_and_its_barrel(GameTestHelper h) {
        double[] plain = {4, 5, 6, 8}, wide = {4.5, 5.5, 6.5, 8}, tube = {3, 3.75, 4.5, 6};
        for (Rarity roll : Rarity.values()) {
            int i = roll.ordinal();
            double p = SheetCalculator.compute(launcher(roll, "focused_barrel")).get(Stat.BLAST_RADIUS);
            double w = SheetCalculator.compute(launcher(roll, "wide_bore")).get(Stat.BLAST_RADIUS);
            double t = SheetCalculator.compute(launcher(roll, "long_tube")).get(Stat.BLAST_RADIUS);
            h.assertTrue(near(p, plain[i]) && near(w, wide[i]) && near(t, tube[i]), roll + ": " + p + ", with the Wide Bore " + w + ", with the Long Tube " + t);
        }
        // a Core's tier and a part's roll stretch none of it: the Wide Bore's half block is a half block on an S part
        double top = SheetCalculator.compute(launcher(5, Rarity.NORMAL, "wide_bore", "magazine", "standard_warhead", Rarity.S)).get(Stat.BLAST_RADIUS);
        h.assertTrue(near(top, 4.5), "Tier V and S parts at a Normal roll: 4.5, got " + top);
        // the drum holds four whatever else the weapon has; the Range grows with the tier like any weapon's (D554), the speed does not
        Sheet best = SheetCalculator.compute(launcher(5, Rarity.S, "focused_barrel", "magazine", "standard_warhead", Rarity.S));
        Sheet tubed = SheetCalculator.compute(launcher(1, Rarity.NORMAL, "long_tube", "magazine", "standard_warhead", Rarity.NORMAL));
        h.assertTrue(near(best.get(Stat.CAPACITY), 4) && best.get(Stat.RANGE) > 300 && best.get(Stat.RANGE) <= com.mrgregles.bsp_weapons.WeaponsConfig.RANGE_CAP.get() && near(best.get(Stat.SHOT_SPEED), 1), "Tier V, S everything: four rockets, a Range grown past 300 to the cap at most, still a block a tick: " + best.get(Stat.CAPACITY) + ", " + best.get(Stat.RANGE));
        h.assertTrue(near(tubed.get(Stat.SHOT_SPEED), 1.25) && near(tubed.get(Stat.RANGE), 200), "the Long Tube: a quarter faster and a quarter further, 200 blocks at Tier I: " + tubed.get(Stat.RANGE));
        h.assertTrue(!WeaponData.pattern(id("mag_driver")).base().has(Stat.BLAST_RADIUS), "the Mag Driver has no blast on its sheet");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_data")
    public void a_warhead_changes_damage_and_block_damage_whole(GameTestHelper h) {
        Sheet standard = SheetCalculator.compute(launcher(1, Rarity.NORMAL, "focused_barrel", "magazine", "standard_warhead", Rarity.NORMAL));
        Sheet breacher = SheetCalculator.compute(launcher(1, Rarity.NORMAL, "focused_barrel", "magazine", "breacher_warhead", Rarity.NORMAL));
        Sheet frag = SheetCalculator.compute(launcher(1, Rarity.NORMAL, "focused_barrel", "magazine", "frag_warhead", Rarity.NORMAL));
        h.assertTrue(near(standard.get(Stat.DAMAGE), 16) && near(standard.get(Stat.BLOCK_DAMAGE), 20), "Standard: 16 and 20 at Tier I, got " + standard.get(Stat.DAMAGE) + ", " + standard.get(Stat.BLOCK_DAMAGE));
        h.assertTrue(near(breacher.get(Stat.DAMAGE), 13.6) && near(breacher.get(Stat.BLOCK_DAMAGE), 30), "Breacher: 15 % less damage, half again the block damage, got " + breacher.get(Stat.DAMAGE) + ", " + breacher.get(Stat.BLOCK_DAMAGE));
        // the class takes four tenths of what its parts add to Damage, but a warhead's gain is the warhead's whole (D540)
        h.assertTrue(near(frag.get(Stat.DAMAGE), 20.8) && near(frag.get(Stat.BLOCK_DAMAGE), 10), "Frag: 30 % more damage, whole, and half the block damage, got " + frag.get(Stat.DAMAGE) + ", " + frag.get(Stat.BLOCK_DAMAGE));
        // a warhead of better metal breaks harder blocks sooner, and the class's ceiling still holds a Frag at the top
        WeaponMaterial steel = WeaponData.material(id("steel"));
        WeaponSpec steelHead = new WeaponSpec(LAUNCHER, 1, replace(launcher(Rarity.NORMAL, "focused_barrel").parts(), new PartSpec(PartKind.WARHEAD, id("standard_warhead"), id("steel"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        h.assertTrue(steel != null && steel.allows(PartKind.WARHEAD) && SheetCalculator.compute(steelHead).get(Stat.BLOCK_DAMAGE) > 20, "a steel warhead adds block damage");
        h.assertTrue(!WeaponData.material(id("diamond")).allows(PartKind.WARHEAD), "a gem makes no warhead");
        // the ceiling: the best metal, Tier V and S rolls reach 40 and no more, and a Frag adds nothing past it
        ResourceLocation best = id("unobtainium_allthemodium_alloy");
        List<PartSpec> bestParts = new ArrayList<>();
        for (PartSpec part : launcher(5, Rarity.S, "focused_barrel", "magazine", "standard_warhead", Rarity.S).parts()) bestParts.add(new PartSpec(part.kind(), part.type(), best, Rarity.S));
        double topStandard = SheetCalculator.compute(new WeaponSpec(LAUNCHER, 5, bestParts, Rarity.S, List.of())).get(Stat.DAMAGE);
        double topFrag = SheetCalculator.compute(new WeaponSpec(LAUNCHER, 5, replace(bestParts, new PartSpec(PartKind.WARHEAD, id("frag_warhead"), best, Rarity.S)), Rarity.S, List.of())).get(Stat.DAMAGE);
        double ironFrag = SheetCalculator.compute(launcher(5, Rarity.S, "focused_barrel", "magazine", "frag_warhead", Rarity.S)).get(Stat.DAMAGE);
        h.assertTrue(near(topStandard, 40) && near(topFrag, 40) && ironFrag < 40 && ironFrag > 35, "the very top stops at 40, the Frag's too; iron at the top is under it: " + topStandard + ", " + topFrag + ", " + ironFrag);
        h.succeed();
    }

    private static List<PartSpec> replace(List<PartSpec> parts, PartSpec with) {
        List<PartSpec> out = new ArrayList<>();
        for (PartSpec p : parts) out.add(p.kind() == with.kind() ? with : p);
        return out;
    }

    @GameTest(template = EMPTY, batch = "launcher_data")
    public void a_launcher_takes_only_a_cell_that_holds_rounds(GameTestHelper h) {
        h.assertTrue(Validation.isValid(launcher(Rarity.NORMAL, "focused_barrel")), "with a Magazine it is a weapon: " + Validation.problems(launcher(Rarity.NORMAL, "focused_barrel")));
        for (String cell : new String[]{"energy_cell", "overcharge_cell", "emp_cell"}) {
            List<String> problems = Validation.problems(launcher(1, Rarity.NORMAL, "focused_barrel", cell, "standard_warhead", Rarity.NORMAL));
            h.assertTrue(problems.contains("A siege launcher takes only a cell that holds rounds."), cell + " is refused: " + problems);
        }
        // the Mag Driver, which loads rounds whatever its Cell, still takes an Energy Cell
        ResourceLocation iron = id("iron");
        WeaponSpec driver = new WeaponSpec(id("mag_driver"), 1, List.of(new PartSpec(PartKind.BARREL, id("focused_barrel"), iron, Rarity.NORMAL), new PartSpec(PartKind.CELL, id("energy_cell"), iron, Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), iron, Rarity.NORMAL), new PartSpec(PartKind.OPTIC, id("iron_sight"), iron, Rarity.NORMAL), new PartSpec(PartKind.STOCK, id("skeleton_stock"), iron, Rarity.NORMAL)), Rarity.NORMAL, List.of());
        h.assertTrue(Validation.isValid(driver), "a Mag Driver with an Energy Cell is still a weapon: " + Validation.problems(driver));
        // a warhead fits no other class, and an optic no launcher
        WeaponSpec optic = new WeaponSpec(LAUNCHER, 1, replace(launcher(Rarity.NORMAL, "focused_barrel").parts(), new PartSpec(PartKind.WARHEAD, id("iron_sight"), iron, Rarity.NORMAL)), Rarity.NORMAL, List.of());
        h.assertTrue(!Validation.isValid(optic), "an Iron Sight is no warhead");
        h.assertTrue(!WeaponData.partType(id("frag_warhead")).allowedOn(id("mag_driver")) && !WeaponData.partType(id("wide_bore")).allowedOn(id("mag_driver")), "the launcher's own parts fit no other class");
        // the drum holds four whatever is fitted, so the Extended Cell, which adds only Capacity, fits no launcher; it still fits the Mag Driver
        var extended = WeaponData.augment(id("extended_cell"));
        h.assertTrue(!extended.allowedOn(WeaponData.pattern(LAUNCHER)) && extended.allowedOn(WeaponData.pattern(id("mag_driver"))) && WeaponData.augment(id("piercing")).allowedOn(WeaponData.pattern(LAUNCHER)), "no Extended Cell on a launcher; other chips fit");
        WeaponSpec chipped = new WeaponSpec(LAUNCHER, 3, launcher(Rarity.NORMAL, "focused_barrel").parts(), Rarity.NORMAL, List.of(new com.mrgregles.bsp_weapons.parts.FittedChip(id("extended_cell"), Rarity.NORMAL, 10)));
        h.assertTrue(Validation.problems(chipped).contains("The chip 'extended cell' does not fit a siege launcher."), "and a launcher carrying one is no weapon: " + Validation.problems(chipped));
        List<net.minecraft.network.chat.Component> lines = new ArrayList<>();
        ModItems.AUGMENT_CHIP.get().appendHoverText(ModItems.AUGMENT_CHIP.get().of(id("extended_cell"), Rarity.NORMAL), null, lines, net.minecraft.world.item.TooltipFlag.Default.NORMAL);
        h.assertTrue(lines.stream().anyMatch(l -> l.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("tooltip.bsp_weapons.chip_fits_but")
                && t.getArgs().length == 1 && t.getArgs()[0] instanceof net.minecraft.network.chat.Component named && named.getSiblings().size() == 1
                && named.getSiblings().get(0).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents n && n.getKey().equals("item.bsp_weapons.siege_launcher")), "its tooltip says it fits any weapon but the Siege Launcher: " + lines);
        // no class has both an optic and a warhead: they share one slot
        boolean refused = false;
        try {
            new Pattern(id("both"), WeaponKind.PROJECTILE, List.of(PartKind.BARREL, PartKind.OPTIC, PartKind.WARHEAD), new Sheet());
        } catch (IllegalArgumentException e) {
            refused = true;
        }
        h.assertTrue(refused, "a class with an optic and a warhead is refused");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_data")
    public void a_warhead_goes_in_the_optics_slot_and_a_launcher_is_assembled_and_taken_apart(GameTestHelper h) {
        ResourceLocation iron = id("iron");
        ItemStack warhead = ModItems.part(id("breacher_warhead")).of(iron, Rarity.NORMAL), sight = ModItems.part(id("iron_sight")).of(iron, Rarity.NORMAL);
        int opticSlot = Assembly.slotFor(PartKind.OPTIC);
        h.assertTrue(Assembly.slotFor(PartKind.WARHEAD) == opticSlot && Assembly.fits(opticSlot, warhead) && Assembly.fits(opticSlot, sight), "a warhead and an optic both go in the optic's slot");
        for (int slot = 0; slot < Assembly.SLOTS; slot++) if (slot != opticSlot) h.assertTrue(!Assembly.fits(slot, warhead), "a warhead goes in no other slot: " + slot);
        ItemStackHandler inv = new ItemStackHandler(Assembly.SLOTS);
        inv.setStackInSlot(Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(5).get()));
        inv.setStackInSlot(Assembly.CORE, ModItems.WEAPON_CORE.get().of(1));
        inv.setStackInSlot(Assembly.slotFor(PartKind.BARREL), ModItems.part(id("wide_bore")).of(iron, Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.CELL), ModItems.part(id("magazine")).of(iron, Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.GRIP), ModItems.part(id("standard_grip")).of(iron, Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.STOCK), ModItems.part(id("compact_stock")).of(iron, Rarity.NORMAL));
        inv.setStackInSlot(opticSlot, sight.copy());
        h.assertTrue("An optic is no warhead.".equals(Assembly.cannotAssemble(inv)), "an optic in its place is named as no warhead: " + Assembly.cannotAssemble(inv));
        inv.setStackInSlot(opticSlot, warhead.copy());
        h.assertTrue(Assembly.cannotAssemble(inv) == null, "with the warhead it can be assembled: " + Assembly.cannotAssemble(inv));
        h.assertTrue(Assembly.assemble(inv, RandomSource.create(1)) == null, "it is assembled");
        ItemStack made = inv.getStackInSlot(Assembly.OUTPUT);
        WeaponSpec spec = WeaponItem.specOf(made);
        h.assertTrue(made.is(ModItems.weapon(LAUNCHER)) && spec != null && spec.part(PartKind.WARHEAD) != null && spec.part(PartKind.WARHEAD).type().equals(id("breacher_warhead")) && inv.getStackInSlot(opticSlot).isEmpty(), "a Siege Launcher with its Breacher warhead; the slot is used");
        for (var c : ModItems.CATALYST_ITEMS) if (c.getId().getPath().equals("lapis_catalyst")) inv.setStackInSlot(Assembly.ROLL, new ItemStack(c.get()));
        h.assertTrue(Assembly.takeApart(inv, h.getLevel().getGameTime()) == null, "it is taken apart: " + Assembly.cannotTakeApart(inv, h.getLevel().getGameTime()));
        PartSpec back = PartItem.specOf(inv.getStackInSlot(opticSlot));
        h.assertTrue(back != null && back.kind() == PartKind.WARHEAD && back.type().equals(id("breacher_warhead")), "the warhead comes back to the optic's slot");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_data")
    public void the_fabricator_makes_the_launchers_parts_its_rockets_and_its_engram(GameTestHelper h) {
        h.assertTrue(Fabricating.materialsFor(PartKind.WARHEAD).stream().anyMatch(m -> m.id().equals(id("iron"))) && Fabricating.materialsFor(PartKind.WARHEAD).stream().noneMatch(m -> m.id().equals(id("diamond"))), "warheads are made of metal, not gems");
        for (String t : new String[]{"standard_warhead", "breacher_warhead", "frag_warhead"}) h.assertTrue(WeaponData.partType(id(t)).cost() == 2 && WeaponData.partType(id(t)).kind() == PartKind.WARHEAD, t + " is a warhead costing two ingots");
        for (String t : new String[]{"wide_bore", "long_tube"}) h.assertTrue(WeaponData.partType(id(t)).cost() == 3 && WeaponData.partType(id(t)).kind() == PartKind.BARREL, t + " is a barrel costing three ingots");
        // D555, D556: the casing and the powder on the crafting table, two of each to a craft
        var casing = h.getLevel().getRecipeManager().byKey(id("rocket_casing")).orElse(null);
        var powder = h.getLevel().getRecipeManager().byKey(id("blast_powder")).orElse(null);
        h.assertTrue(casing instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped && shaped.getWidth() == 3 && shaped.getHeight() == 3
                && casing.getResultItem(h.getLevel().registryAccess()).is(ModItems.ROCKET_CASING.get()) && casing.getResultItem(h.getLevel().registryAccess()).getCount() == 2, "the Rocket Casing: a shaped craft of two");
        h.assertTrue(casing.getIngredients().stream().filter(i -> i != net.minecraft.world.item.crafting.Ingredient.EMPTY).count() == 6 && casing.getIngredients().get(4).test(new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT))
                && casing.getIngredients().get(7).test(new ItemStack(net.minecraft.world.item.Items.REDSTONE)), "four steel round a copper ingot, a redstone below");
        for (int at : new int[]{0, 2, 3, 5}) h.assertTrue(casing.getIngredients().get(at).toJson().toString().contains("forge:ingots/steel"), "square " + at + " takes any mod's steel: " + casing.getIngredients().get(at).toJson());
        net.minecraft.world.item.Item charged = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new ResourceLocation("bsp_core", "charged_magnatite_ingot"));
        if (charged == null || charged == net.minecraft.world.item.Items.AIR) h.fail("bsp_core:charged_magnatite_ingot is not registered in the test run");
        h.assertTrue(powder instanceof net.minecraft.world.item.crafting.ShapelessRecipe && powder.getIngredients().size() == 3 && powder.getIngredients().get(0).test(new ItemStack(charged))
                && powder.getIngredients().get(1).test(new ItemStack(net.minecraft.world.item.Items.GUNPOWDER)) && powder.getIngredients().get(2).test(new ItemStack(net.minecraft.world.item.Items.GUNPOWDER))
                && powder.getResultItem(h.getLevel().registryAccess()).is(ModItems.BLAST_POWDER.get()) && powder.getResultItem(h.getLevel().registryAccess()).getCount() == 2, "Blast Powder: a Charged Magnatite ingot and two gunpowder make two");
        // D557: two casings filled with two powder make two rockets at the Fabricator; each goes in its own slot only
        FabricatingRecipe rocket = Fabricating.recipe(h.getLevel(), id("blast_rocket"));
        h.assertTrue(rocket != null && rocket.kind().equals(FabricatingRecipe.ROUND) && rocket.material().equals(Need.ofItem("bsp_weapons:rocket_casing", 2)) && Need.ofItem("bsp_weapons:blast_powder", 2).equals(rocket.extra())
                && rocket.result().is(ModItems.BLAST_ROCKET.get()) && rocket.result().getCount() == 2, "two Rocket Casings and two Blast Powder make two Blast Rockets");
        ItemStack casings = new ItemStack(ModItems.ROCKET_CASING.get(), 3), powders = new ItemStack(ModItems.BLAST_POWDER.get(), 3);
        h.assertTrue(Fabricating.fits(Fabricating.MATERIAL, casings) && !Fabricating.fits(Fabricating.EXTRA, casings) && !Fabricating.fits(Fabricating.ROLL, casings), "a casing goes in MATERIAL alone");
        h.assertTrue(Fabricating.fits(Fabricating.EXTRA, powders) && !Fabricating.fits(Fabricating.MATERIAL, powders) && !Fabricating.fits(Fabricating.ROLL, powders), "Blast Powder goes in the second slot alone");
        for (ItemStack loose : new ItemStack[]{new ItemStack(net.minecraft.world.item.Items.TNT), new ItemStack(net.minecraft.world.item.Items.GUNPOWDER)})
            h.assertTrue(!Fabricating.fits(Fabricating.MATERIAL, loose) && !Fabricating.fits(Fabricating.EXTRA, loose), loose + " is no ingredient of the Fabricator");
        ItemStackHandler inv = new ItemStackHandler(Fabricating.SLOTS);
        inv.setStackInSlot(Fabricating.MATERIAL, casings);
        inv.setStackInSlot(Fabricating.EXTRA, powders);
        var energy = new com.mrgregles.bsp_weapons.enhancer.MachineEnergy(20000, 1000, 20000);
        var state = new com.mrgregles.bsp_weapons.fabricator.Fabrication();
        var why = Fabricating.make(com.mrgregles.bsp_weapons.fabricator.Job.recipe(id("blast_rocket")), inv, energy, state, h.getLevel(), h.getLevel().random);
        if (why != null) h.fail("the rocket job is refused: " + why.getString());
        boolean done = false;
        for (int i = 1; i <= Fabricating.ticks() && !done; i++) done = Fabricating.tick(state, inv);
        ItemStack made = inv.getStackInSlot(Fabricating.OUT);
        h.assertTrue(done && made.is(ModItems.BLAST_ROCKET.get()) && made.getCount() == 2 && inv.getStackInSlot(Fabricating.MATERIAL).getCount() == 1 && inv.getStackInSlot(Fabricating.EXTRA).getCount() == 1, "two Blast Rockets for two casings and two powder, got " + made);
        FabricatingRecipe engram = Fabricating.recipe(h.getLevel(), id("siege_launcher_engram"));
        h.assertTrue(engram != null && engram.material().equals(Need.ofTag("forge:ingots/steel", 8)) && Need.ofItem("bsp_weapons:blank_engram", 1).equals(engram.extra()) && engram.result().is(ModItems.ENGRAMS.get(5).get()), "its Engram: eight steel and a Blank Engram");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "launcher_data")
    public void a_launchers_plan_offers_only_a_cell_that_holds_rounds(GameTestHelper h) {
        var cells = com.mrgregles.bsp_weapons.assembler.Plan.typesFor(LAUNCHER, PartKind.CELL);
        h.assertTrue(cells.size() == 1 && cells.get(0).id().equals(id("magazine")), "the PLAN tab offers a launcher the Magazine alone: " + cells);
        h.assertTrue(com.mrgregles.bsp_weapons.assembler.Plan.typesFor(id("mag_driver"), PartKind.CELL).size() == 4, "and the Mag Driver all four cells");
        var plan = new com.mrgregles.bsp_weapons.assembler.Plan(LAUNCHER);
        h.assertTrue(plan.material(PartKind.CELL, id("iron")) && plan.part(PartKind.CELL).type().equals(id("magazine")), "a metal chosen first for the empty cell fills it with a Magazine: " + plan.part(PartKind.CELL));
        h.assertTrue(!plan.type(PartKind.CELL, id("energy_cell")) && plan.part(PartKind.CELL).type().equals(id("magazine")), "an Energy Cell is refused");
        var driver = new com.mrgregles.bsp_weapons.assembler.Plan(id("mag_driver"));
        h.assertTrue(driver.type(PartKind.CELL, id("energy_cell")), "a Mag Driver plan takes an Energy Cell");
        driver.pattern(LAUNCHER);
        h.assertTrue(driver.part(PartKind.CELL) == null, "switched to a launcher, the Energy Cell is dropped: " + driver.part(PartKind.CELL));
        // the card shows the Blast radius (D529), right after the Block damage, and no other class's card gains a row
        var rows = com.mrgregles.bsp_weapons.assembler.Bench.rows(WeaponData.pattern(LAUNCHER));
        h.assertTrue(rows.indexOf(Stat.BLAST_RADIUS) == rows.indexOf(Stat.BLOCK_DAMAGE) + 1 && rows.size() <= 12, "the launcher's card shows its Blast radius: " + rows);
        for (String other : ModItems.WEAPONS) if (!other.equals("siege_launcher")) h.assertTrue(!com.mrgregles.bsp_weapons.assembler.Bench.rows(WeaponData.pattern(id(other))).contains(Stat.BLAST_RADIUS), other + " shows none");
        h.succeed();
    }
}
