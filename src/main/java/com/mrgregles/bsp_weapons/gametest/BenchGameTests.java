package com.mrgregles.bsp_weapons.gametest;

import com.mrgregles.bsp_weapons.BspWeapons;
import com.mrgregles.bsp_weapons.assembler.Bench;
import com.mrgregles.bsp_weapons.assembler.Plan;
import com.mrgregles.bsp_weapons.assembler.WeaponSeats;
import com.mrgregles.bsp_weapons.data.WeaponData;
import com.mrgregles.bsp_weapons.parts.PartKind;
import com.mrgregles.bsp_weapons.parts.PartType;
import com.mrgregles.bsp_weapons.parts.Pattern;
import com.mrgregles.bsp_weapons.parts.Sheet;
import com.mrgregles.bsp_weapons.parts.Stat;
import com.mrgregles.bsp_weapons.parts.WeaponMaterial;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

/**
 * The PLAN tab's Bench (D269 to D277), as far as it is numbers: where each part sits on each weapon when the weapon is
 * built from its parts' models, and the tab's layout and figures. What the tab looks like is the client's.
 */
@GameTestHolder(BspWeapons.MODID)
@PrefixGameTestTemplate(false)
public class BenchGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final ResourceLocation PISTOL = id("laser_pistol"), RIFLE = id("pulse_repeater_rifle"), LANCE = id("longshot_lance");

    private static ResourceLocation id(String path) {
        return new ResourceLocation(BspWeapons.MODID, path);
    }

    /** Whether two boxes meet: they share a face, an edge's length of face, or space. */
    private static boolean touches(WeaponSeats.Box a, WeaponSeats.Box b) {
        boolean x = a.x0() <= b.x1() && b.x0() <= a.x1(), y = a.y0() <= b.y1() && b.y0() <= a.y1(), z = a.z0() <= b.z1() && b.z0() <= a.z1();
        int inside = (a.x0() < b.x1() && b.x0() < a.x1() ? 1 : 0) + (a.y0() < b.y1() && b.y0() < a.y1() ? 1 : 0) + (a.z0() < b.z1() && b.z0() < a.z1() ? 1 : 0);
        return x && y && z && inside >= 2;
    }

    @GameTest(template = EMPTY, batch = "plan")
    public void every_part_has_a_seat_on_every_weapon_it_fits_and_meets_the_frame(GameTestHelper h) {
        h.assertTrue(WeaponSeats.parts().contains("weapon_core"), "the Core's shape is known");
        for (ResourceLocation type : WeaponData.partTypes().keySet()) if (!WeaponData.partType(type).kind().turret()) h.assertTrue(WeaponSeats.parts().contains(type.getPath()) != PendingLooks.SHAPES.contains(type.getPath()), "the shape of " + type.getPath() + " is known, unless it is still to be drawn");
        for (ResourceLocation pattern : WeaponData.patterns().keySet()) {
            WeaponSeats.Box frame = WeaponSeats.frameBox(pattern);
            if (PendingLooks.FRAMES.contains(pattern.getPath())) { h.assertTrue(frame == null, pattern.getPath() + " has no frame yet, and is listed as such"); continue; }
            ResourceLocation model = WeaponSeats.frameModel(pattern);
            h.assertTrue(frame != null && model != null, pattern.getPath() + " has a frame to build on");
            h.assertTrue(BenchGameTests.class.getResource("/assets/" + model.getNamespace() + "/models/" + model.getPath() + ".json") != null, "and the frame's model is among the mod's files: " + model);
            WeaponSeats.Box core = WeaponSeats.core(pattern);
            h.assertTrue(core != null && core.y0() == 4 && core.z0() > frame.z0() && core.z1() < frame.z1(), pattern.getPath() + ": the Core sits on the rail (its top is y 3), between its ends: " + core);
            for (PartKind kind : WeaponData.pattern(pattern).slots()) {
                for (PartType t : Plan.typesFor(pattern, kind)) {
                    WeaponSeats.Box b = WeaponSeats.seated(pattern, kind, t.id());
                    String where = t.id().getPath() + " on " + pattern.getPath() + " at " + b + ", the frame " + frame;
                    h.assertTrue(b != null, where);
                    if (kind == PartKind.BARREL) h.assertTrue(b.z0() == frame.z1(), "a barrel begins where the rail ends: " + where);
                    if (kind == PartKind.STOCK) h.assertTrue(b.z1() == frame.z0(), "a stock ends where the back block begins: " + where);
                    if (kind == PartKind.GRIP) h.assertTrue(b.y1() == 0 && b.z0() >= frame.z0() - 6 && b.z1() < frame.z1(), "a grip hangs under the rail (its underside is y 0), at its back: " + where);
                    if (kind == PartKind.OPTIC) h.assertTrue(touches(b, frame) || touches(b, core), "an optic rests on the frame or the Core, never beside them in the air: " + where);
                    if (kind == PartKind.CELL) h.assertTrue(b.y1() == 0 && b.z0() > frame.z0() && b.z1() <= frame.z1(), "a cell hangs under the rail: " + where);
                }
            }
        }
        // the shifts themselves: nothing moves on the pistol, the Lance's own rails and scope take places of their own
        h.assertTrue(WeaponSeats.shift(PISTOL, PartKind.BARREL, id("focused_barrel")).lengthSqr() == 0 && WeaponSeats.shift(LANCE, PartKind.BARREL, id("focused_barrel")).z == 2
                && WeaponSeats.shift(LANCE, PartKind.BARREL, id("longshot_rails")).z == 15 && WeaponSeats.shift(LANCE, PartKind.OPTIC, id("long_scope")).x == -5 && WeaponSeats.shift(RIFLE, PartKind.CELL, id("energy_cell")).z == 9,
                "a pistol barrel is two voxels further out on the Lance, its own rails start at its rail's end, its Long Scope hangs at its left side, and the rifle's cell is under its rail");
        h.assertTrue(WeaponSeats.frameModel(id("no_such_weapon")) == null && WeaponSeats.seated(PISTOL, PartKind.BARREL, id("no_such_part")) == null, "an unknown weapon or part has none");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "plan")
    public void the_bench_lays_out_its_card_its_pictures_and_its_metals(GameTestHelper h) {
        Pattern pistol = WeaponData.pattern(PISTOL), lance = WeaponData.pattern(LANCE);
        List<Stat> few = Bench.rows(pistol), many = Bench.rows(lance);
        h.assertTrue(few.size() == 10 && !few.contains(Stat.CHARGE_TIME) && !few.contains(Stat.BLOCK_DAMAGE) && few.contains(Stat.PIERCING) && few.get(0) == Stat.DAMAGE, "the pistol's card has ten rows, Damage first, Armour piercing though it has none: " + few);
        h.assertTrue(many.size() == 12 && many.indexOf(Stat.BLOCK_DAMAGE) == many.indexOf(Stat.DAMAGE) + 1 && many.indexOf(Stat.CHARGE_TIME) == many.indexOf(Stat.FIRE_RATE) + 1, "the Lance's has twelve, Block damage under Damage and Charge time under Fire rate: " + many);
        h.assertTrue(Bench.rowPitch(10) == 9 && Bench.rowPitch(12) == 8 && 17 + 10 * 9 <= Bench.VIEW_H && 15 + 12 * 8 <= Bench.VIEW_H, "ten rows at 9 px and twelve at 8 both fit the card");
        // the pieces of the tab do not overlap and stay inside it
        h.assertTrue(Bench.VIEW_X + Bench.VIEW_W < Bench.CARD_X && Bench.CARD_X + Bench.CARD_W <= Bench.W - 6 && Bench.VIEW_Y + Bench.VIEW_H < Bench.TABS_Y && Bench.TABS_Y + Bench.TAB_H < Bench.TILES_Y
                && Bench.TILES_Y + Bench.TILE_H < Bench.METALS_Y && Bench.METALS_Y + Bench.METAL_H < Bench.NAME_Y && Bench.SPENT_Y + 4 <= Bench.H && Bench.FROM_X + Bench.FROM_W <= Bench.W - 6 && Bench.FROM_Y + Bench.FROM_H <= Bench.H,
                "the window, the card, the tabs, the pictures, the metals and the foot follow one another inside 340 by 240");
        h.assertTrue(Bench.METALS_X + Bench.METALS_SHOWN * Bench.METAL_PITCH <= Bench.RIGHT_X && Bench.LEFT_X + Bench.ARROW_W < Bench.METALS_X && Bench.RIGHT_X + Bench.ARROW_W <= Bench.W - 6, "the metals shown lie between the two arrows");
        h.assertTrue(Bench.tileWidth(3) == 108 && Bench.tileWidth(4) == 80 && Bench.tileWidth(6) == 53 && Bench.tileWidth(7) == 45 && Bench.tileWidth(0) == Bench.TILE_MAX, "three pictures are 108 wide each, four 80, six 53, seven 45");
        for (int n = 1; n <= 16; n++) h.assertTrue(n * Bench.tileWidth(n) + (n - 1) * Bench.TILE_GAP <= Bench.TILES_W, n + " pictures fit the tray");
        // the figures
        Sheet sheet = new Sheet().set(Stat.DAMAGE, 5).set(Stat.FIRE_RATE, 3);
        h.assertTrue(Bench.firepower(sheet) == 15, "Firepower is Damage times Fire rate");
        h.assertTrue(Bench.pips(Stat.DAMAGE, 0) == 0 && Bench.pips(Stat.RANGE, 400) == Bench.PIPS && Bench.pips(Stat.RANGE, 100000) == Bench.PIPS && Bench.pips(Stat.RANGE, 100) == 4, "pips run from none to all eight; a quarter of the most is half of them");
        h.assertTrue(Bench.verdict(Stat.DAMAGE, 6, 5) == 1 && Bench.verdict(Stat.DAMAGE, 4, 5) == -1 && Bench.verdict(Stat.DAMAGE, 5, 5) == 0 && Bench.verdict(Stat.SPREAD, 0.5, 1) == 1 && Bench.verdict(Stat.CHARGE_TIME, 2, 1.5) == -1
                && Bench.verdict(Stat.RECHARGE, 60, 60.0001) == 0, "more is better, except where less is: a tighter Spread is a gain and a longer Charge time a loss");
        // the metals: the ones carried first, then lowest band, then by name
        List<WeaponMaterial> all = Plan.materialsFor(PartKind.BARREL);
        WeaponMaterial high = all.get(all.size() - 1);
        List<WeaponMaterial> order = Bench.metals(all, Set.of(high.id()));
        h.assertTrue(all.size() >= 3 && high.band() > all.get(0).band() && order.size() == all.size() && order.get(0).id().equals(high.id()) && order.get(1).id().equals(all.get(0).id()), "a carried metal of the highest band leads, then the rest as before: " + order.get(0).id() + ", " + order.get(1).id() + " against " + all.get(0).id() + ", " + all.get(1).id() + " of bands " + all.get(0).band() + ", " + all.get(1).band());
        for (int i = 2; i < order.size(); i++) h.assertTrue(order.get(i - 1).band() <= order.get(i).band(), "the rest run lowest band first");
        h.assertTrue(Bench.metals(all, Set.of()).equals(all), "with nothing carried the order is the band's");
        h.assertTrue(Bench.clampScroll(-3, 86) == 0 && Bench.clampScroll(500, 86) == 86 - Bench.METALS_SHOWN && Bench.clampScroll(5, 10) == 0, "the strip is never moved past its ends, and a short one never moves");
        // trying is done on a copy: the plan itself is not touched until a choice is kept
        Plan plan = new Plan(LANCE);
        plan.tier(2);
        h.assertTrue(plan.type(PartKind.BARREL, id("longshot_rails")), "a barrel is planned");
        Plan tried = plan.copy();
        h.assertTrue(tried.type(PartKind.BARREL, id("snap_rails")) && tried.part(PartKind.BARREL).type().equals(id("snap_rails")) && plan.part(PartKind.BARREL).type().equals(id("longshot_rails")), "Snap Rails tried on the copy leave the plan its Longshot Rails");
        tried.tier(5);
        tried.roll(com.mrgregles.bsp_weapons.parts.Rarity.S);
        h.assertTrue(plan.tier() == 2 && tried.tier() == 5 && plan.roll() == com.mrgregles.bsp_weapons.parts.Rarity.NORMAL, "and its tier and its roll");
        Plan same = tried.copy();
        h.assertTrue(same.pattern().equals(LANCE) && same.tier() == 5 && same.roll() == com.mrgregles.bsp_weapons.parts.Rarity.S && same.part(PartKind.BARREL).equals(tried.part(PartKind.BARREL)) && same.sheet().get(Stat.DAMAGE) == tried.sheet().get(Stat.DAMAGE),
                "a copy carries the weapon, the tier, the roll and every part");
        h.succeed();
    }
}
