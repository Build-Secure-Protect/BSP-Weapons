package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.WeaponsConfig;
import com.mrgregles.bsp_weapons.assembler.Assembly;
import com.mrgregles.bsp_weapons.assembler.Plan;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartSpec;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Rarity;
import com.mrgregles.bsp_weapons.parts.SheetCalculator;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import com.mrgregles.bsp_weapons.parts.WeaponSpec;
import com.mrgregles.bsp_weapons.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The plan behind the assembler's PLAN tab (D19, D174 to D182): what it starts from, that it spends and moves nothing,
 * which choices it takes, its sheet and what the Fabricator needs for it. The tab's drawing, its lists and where the plan
 * is kept are client code and run in no headless test.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class PlanGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation PISTOL = id("laser_pistol");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    private static ItemStackHandler filled() {
        ItemStackHandler inv = new ItemStackHandler(Assembly.SLOTS);
        inv.setStackInSlot(Assembly.ENGRAM, new ItemStack(ModItems.ENGRAMS.get(0).get()));
        inv.setStackInSlot(Assembly.CORE, ModItems.WEAPON_CORE.get().of(3));
        inv.setStackInSlot(Assembly.slotFor(PartKind.BARREL), ModItems.part(id("focused_barrel")).of(id("tetrium"), Rarity.RARE));
        inv.setStackInSlot(Assembly.slotFor(PartKind.CELL), ModItems.part(id("energy_cell")).of(id("steel"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.GRIP), ModItems.part(id("standard_grip")).of(id("magnatite"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.slotFor(PartKind.OPTIC), ModItems.part(id("iron_sight")).of(id("tetrium"), Rarity.NORMAL));
        inv.setStackInSlot(Assembly.ROLL, new ItemStack(ModItems.CATALYST_ITEMS.get(0).get(), 2));
        return inv;
    }

    private static List<CompoundTag> snapshot(ItemStackHandler inv) {
        List<CompoundTag> out = new ArrayList<>();
        for (int i = 0; i < inv.getSlots(); i++) out.add(inv.getStackInSlot(i).save(new CompoundTag()));
        return out;
    }

    @GameTest(template = EMPTY, batch = "plan")
    public void a_plan_starts_from_what_stands_in_the_assembler_and_spends_nothing(GameTestHelper h) {
        // nothing in the machine: an empty plan of the pistol, not a whole weapon
        Plan none = Plan.from(new ItemStackHandler(Assembly.SLOTS));
        h.assertTrue(none != null && none.pattern().equals(PISTOL) && none.tier() == 1 && none.roll() == Rarity.NORMAL, "an empty machine gives an empty Tier I plan of the first pattern");
        h.assertTrue(none.spec().parts().isEmpty() && none.problem() != null && none.needs().isEmpty(), "with every slot empty, a problem and nothing to make");
        // the slots filled: the same parts and tier, every roll the plan's own
        ItemStackHandler inv = filled();
        List<CompoundTag> was = snapshot(inv);
        Plan plan = Plan.from(inv);
        h.assertTrue(plan.tier() == 3 && plan.slots().equals(List.of(PartKind.BARREL, PartKind.CELL, PartKind.GRIP, PartKind.OPTIC)), "the Core's tier and the pattern's slots");
        h.assertTrue(plan.part(PartKind.BARREL).type().equals(id("focused_barrel")) && plan.part(PartKind.BARREL).material().equals(id("tetrium")) && plan.part(PartKind.GRIP).material().equals(id("magnatite")), "the parts in the slots");
        h.assertTrue(plan.problem() == null && plan.spec().parts().stream().allMatch(p -> p.rarity() == Rarity.NORMAL) && plan.spec().augments().isEmpty(), "a whole weapon, every part at the plan's one roll, no chips");
        plan.roll(Rarity.S);
        plan.tier(5);
        plan.material(PartKind.BARREL, id("iron"));
        plan.clear(PartKind.OPTIC);
        h.assertTrue(snapshot(inv).equals(was), "planning moves and spends nothing in the machine");
        // a slot left empty in the machine is empty in the plan
        inv.setStackInSlot(Assembly.slotFor(PartKind.CELL), ItemStack.EMPTY);
        Plan gap = Plan.from(inv);
        h.assertTrue(gap.part(PartKind.CELL) == null && gap.part(PartKind.GRIP) != null && gap.problem() != null, "an empty slot starts empty");
        // a finished weapon in the output wins, with its roll
        ItemStackHandler made = filled();
        made.setStackInSlot(Assembly.OUTPUT, ModItems.weapon(PISTOL).of(new WeaponSpec(PISTOL, 4, List.of(
                new PartSpec(PartKind.BARREL, id("pulse_barrel"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("heavy_grip"), id("iron"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("scope"), id("diamond"), Rarity.NORMAL)), Rarity.EPIC, List.of())));
        Plan fromWeapon = Plan.from(made);
        h.assertTrue(fromWeapon.tier() == 4 && fromWeapon.roll() == Rarity.EPIC && fromWeapon.part(PartKind.BARREL).type().equals(id("pulse_barrel")) && fromWeapon.part(PartKind.OPTIC).material().equals(id("diamond")), "the finished weapon is the plan");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plan")
    public void a_plan_takes_only_choices_the_data_allows_and_its_sheet_is_the_weapons(GameTestHelper h) {
        Plan plan = new Plan(PISTOL);
        // lists: only this kind's types, materials lowest band first and all allowed
        List<PartType> barrels = Plan.typesFor(PISTOL, PartKind.BARREL);
        h.assertTrue(barrels.size() == 4 && barrels.stream().allMatch(t -> t.kind() == PartKind.BARREL), "four barrel types: " + barrels.size());
        List<WeaponMaterial> forBarrel = Plan.materialsFor(PartKind.BARREL);
        h.assertTrue(!forBarrel.isEmpty() && forBarrel.stream().allMatch(m -> m.allows(PartKind.BARREL)), "every listed material may be a barrel");
        for (int i = 1; i < forBarrel.size(); i++) h.assertTrue(forBarrel.get(i - 1).band() <= forBarrel.get(i).band(), "materials run from the lowest band up");
        // a type on an empty slot takes the first material; a material on an empty slot the first type
        h.assertTrue(plan.type(PartKind.BARREL, id("scatter_barrel")) && plan.part(PartKind.BARREL).material().equals(forBarrel.get(0).id()), "a type alone takes the list's first material");
        h.assertTrue(plan.material(PartKind.GRIP, id("iron")) && plan.part(PartKind.GRIP).type().equals(Plan.typesFor(PISTOL, PartKind.GRIP).get(0).id()), "a material alone takes the first type");
        // what the data does not allow is not taken, and the plan stays as it was
        h.assertTrue(!plan.type(PartKind.BARREL, id("scope")) && !plan.type(PartKind.BARREL, id("no_such_part")) && plan.part(PartKind.BARREL).type().equals(id("scatter_barrel")), "an optic or an unknown type is no barrel");
        h.assertTrue(WeaponData.material(id("diamond")) != null && !plan.material(PartKind.BARREL, id("diamond")) && !plan.material(PartKind.BARREL, id("no_such_metal")), "a gem or an unknown material makes no barrel");
        h.assertTrue(!plan.type(PartKind.CORE, id("scatter_barrel")) && plan.part(PartKind.CORE) == null, "the Core is no slot of the plan");
        plan.tier(0);
        h.assertTrue(plan.tier() == 1, "no tier under I");
        plan.tier(99);
        h.assertTrue(plan.tier() == WeaponsConfig.tiers(), "no tier over the config's last");
        h.assertTrue(com.mrgregles.bsp_weapons.item.CoreItem.tierColour(6) == com.mrgregles.bsp_weapons.item.CoreItem.TIER_COLOURS[4] && com.mrgregles.bsp_weapons.item.CoreItem.tierColour(0) == com.mrgregles.bsp_weapons.item.CoreItem.TIER_COLOURS[0]
                && com.mrgregles.bsp_weapons.item.CoreItem.roman(6).equals("6"), "a sixth tier in the config has a colour and a name");
        plan.pattern(id("no_such_weapon"));
        h.assertTrue(plan.pattern().equals(PISTOL), "an unknown pattern is not taken");
        // the whole plan: its sheet is the calculator's for the same weapon, and the roll counts
        plan.tier(2);
        plan.type(PartKind.BARREL, id("focused_barrel"));
        plan.material(PartKind.BARREL, id("tetrium"));
        plan.type(PartKind.CELL, id("energy_cell"));
        plan.material(PartKind.CELL, id("steel"));
        plan.type(PartKind.GRIP, id("standard_grip"));
        plan.material(PartKind.GRIP, id("magnatite"));
        plan.type(PartKind.OPTIC, id("iron_sight"));
        plan.material(PartKind.OPTIC, id("tetrium"));
        h.assertTrue(plan.problem() == null, "a whole weapon: " + plan.problem());
        WeaponSpec same = new WeaponSpec(PISTOL, 2, List.of(
                new PartSpec(PartKind.BARREL, id("focused_barrel"), id("tetrium"), Rarity.NORMAL),
                new PartSpec(PartKind.CELL, id("energy_cell"), id("steel"), Rarity.NORMAL),
                new PartSpec(PartKind.GRIP, id("standard_grip"), id("magnatite"), Rarity.NORMAL),
                new PartSpec(PartKind.OPTIC, id("iron_sight"), id("tetrium"), Rarity.NORMAL)), Rarity.NORMAL, List.of());
        for (Stat s : Stat.values()) h.assertTrue(Math.abs(plan.sheet().get(s) - SheetCalculator.compute(same).get(s)) < 1e-9, "the plan's " + s + " is the weapon's");
        double normal = plan.sheet().get(Stat.DAMAGE);
        plan.roll(Rarity.S);
        h.assertTrue(plan.sheet().get(Stat.DAMAGE) > normal && plan.spec().roll() == Rarity.S && plan.spec().parts().stream().allMatch(p -> p.rarity() == Rarity.S), "an S plan rolls every part and the weapon S");
        // what the Fabricator needs: each material once, its parts' costs added, in slot order
        Map<ResourceLocation, Integer> needs = plan.needs();
        h.assertTrue(needs.equals(Map.of(id("tetrium"), 4, id("steel"), 2, id("magnatite"), 2)) && needs.keySet().iterator().next().equals(id("tetrium")), "4 tetrium, 2 steel, 2 magnatite: " + needs);
        plan.clear(PartKind.OPTIC);
        h.assertTrue(plan.needs().get(id("tetrium")) == 3 && plan.problem() != null, "without the optic: 3 tetrium and not a whole weapon");
        h.succeed();
    }
}
