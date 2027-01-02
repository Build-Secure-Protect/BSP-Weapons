#!/usr/bin/env python3
"""Writes the part system's data files under src/main/resources/data/bsp_weapons/weapons/: patterns, materials, bands,
part types, augments and catalysts (owner decisions D5 to D36), and the Weapon Fabricator's recipes under
data/bsp_weapons/recipes/ (D100 to D104, D112 to D118). Edit this script, never the output. The materials come from the
vault's materials survey (2026-11-16); a material's numbers are its band's defaults unless listed here.

  python3 tools/gen_weapon_data.py
"""
import json
import shutil
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/bsp_weapons/weapons"

KINDS = ["BARREL", "CELL", "GRIP", "OPTIC"]
TURRET_KINDS = ["CHASSIS", "TURRET_BARREL", "BORE", "FEED", "DRIVE", "SENSOR", "ARMOUR", "SHIELD", "LENS", "COOLANT"]  # D728: any metal the guns take, never a gem
METAL_KINDS = KINDS + ["STOCK", "WARHEAD"] + TURRET_KINDS  # D194: a stock is made of any metal a grip is, never a gem; D529: so is a warhead
GEM_KINDS = ["OPTIC"]  # D35: gems for optics (and cores and chips, which are not material parts)


def pct(**stats):
    return {k.upper(): {"percent": round(v, 2)} for k, v in stats.items()}


def flat(**stats):
    return {k.upper(): {"flat": v} for k, v in stats.items()}


def merge(*mods):
    out = {}
    for m in mods:
        for k, v in m.items():
            out.setdefault(k, {}).update(v)
    return out


# ---- bands: what a material of each band gives a part of each kind when it lists nothing of its own (D36) -----------------
BAND_PCT = {1: 0, 2: 8, 3: 16, 4: 26, 5: 38}
BAND_DURABILITY = {1: 0, 2: 60, 3: 140, 4: 260, 5: 420}
BAND_HEAT = {1: 0, 2: 6, 3: 12, 4: 20, 5: 30}
BAND_STOCK_SPREAD = {1: 0, 2: 3, 3: 6, 4: 9, 5: 12}  # D194: a stock's material steadies the weapon a little more with each band

FEED_RATE, DRIVE_TURN, SENSOR_RANGE = 40, 50, 8  # D736: what a turret's Feed, Drive and Sensor give in the plainest metal: per cent, per cent, blocks


def band(n):
    p = BAND_PCT[n]
    return {
        "band": n,
        "modifiers": {
            "BARREL": pct(damage=p, range=p),
            "CELL": merge(pct(capacity=p), pct(recharge=-p * 0.6)),
            "GRIP": merge(pct(fire_rate=p * 0.5), pct(spread=-p * 0.6)),
            "OPTIC": merge(pct(zoom=p * 0.5), pct(spread=-p * 0.4)),
            "STOCK": pct(spread=-BAND_STOCK_SPREAD[n]),
            "WARHEAD": pct(block_damage=p),  # a warhead of better metal breaks harder blocks sooner
            # D727 to D736: a turret's parts take only these. A Feed, Drive or Sensor gives its own gain that much over again; a
            # Siege Bore's metal steadies the shot and never adds damage, so two barrels of any metal stay ahead of it over time
            "CHASSIS": pct(health=p),
            "ARMOUR": pct(health=p),
            "SHIELD": pct(shield=p),
            "TURRET_BARREL": pct(damage=p, range=p),
            "BORE": pct(spread=-p * 0.6),
            "FEED": pct(fire_rate=FEED_RATE * p / 100),
            "DRIVE": pct(turn_rate=DRIVE_TURN * p / 100),
            "SENSOR": flat(range=round(SENSOR_RANGE * p / 100, 2)),
            "LENS": pct(mining=p),
            "COOLANT": pct(heat_cap=p * 0.5),
            "ANY": merge(flat(durability=BAND_DURABILITY[n]), flat(heat_cap=BAND_HEAT[n])),
        },
    }


# ---- materials: (name, tag, band, colour, lean modifiers, trait) ----------------------------------------------------------
# lean modifiers are per kind and come on top of the band's defaults; "trait" is a one-word id for later tasks.
def m(name, tag, band_, colour, kinds=METAL_KINDS, mods=None, trait=""):
    d = {"tag": tag, "band": band_, "colour": colour, "kinds": kinds}
    if mods:
        d["modifiers"] = mods
    if trait:
        d["trait"] = trait
    return name, d


MATERIALS = [
    # vanilla
    m("iron", "forge:ingots/iron", 1, "#B8B8B8", mods={"BARREL": pct(damage=0), "GRIP": flat(durability=40)}),
    m("copper", "forge:ingots/copper", 1, "#C47A4A", mods={"CELL": pct(recharge=-8)}),
    m("gold", "forge:ingots/gold", 1, "#F2D14A", mods={"GRIP": pct(fire_rate=8), "BARREL": flat(durability=-40)}, trait="soft"),
    m("netherite", "forge:ingots/netherite", 4, "#4A3F44", mods={"BARREL": pct(piercing=10), "GRIP": flat(durability=200)}, trait="fireproof"),
    # BSP-Core
    m("tetrium", "forge:ingots/tetrium", 2, "#6B4FA3", mods={"BARREL": pct(damage=6)}),
    m("magnatite", "forge:ingots/magnatite", 3, "#5C7FB8", mods={"BARREL": pct(range=8, piercing=6)}, trait="magnetic"),
    m("charged_magnatite", "forge:ingots/charged_magnatite", 4, "#6E7CFF", mods={"CELL": pct(capacity=12)}, trait="charged"),
    m("illyrium", "forge:ingots/illyrium", 5, "#19D3B0", mods={"BARREL": pct(damage=8), "CELL": pct(capacity=8), "GRIP": pct(fire_rate=4), "OPTIC": pct(zoom=8)}),
    # common tech metals
    m("tin", "forge:ingots/tin", 1, "#D5D9DD", mods={"GRIP": pct(spread=-6)}),
    m("zinc", "forge:ingots/zinc", 1, "#C9CFC4", mods={"GRIP": pct(fire_rate=6)}),
    m("lead", "forge:ingots/lead", 2, "#5B5F73", mods={"BARREL": flat(heat_cap=10), "GRIP": pct(fire_rate=-4)}),
    m("nickel", "forge:ingots/nickel", 2, "#C8C2A2", mods={"GRIP": flat(durability=60)}),
    m("silver", "forge:ingots/silver", 2, "#DDE6EE", mods={"CELL": pct(recharge=-8), "BARREL": pct(range=6)}),
    m("aluminum", "forge:ingots/aluminum", 2, "#CFD6D9", mods={"GRIP": pct(spread=-8)}),
    m("osmium", "forge:ingots/osmium", 2, "#8FA7BF", mods={"BARREL": pct(damage=6), "GRIP": flat(durability=40)}),
    m("uranium", "forge:ingots/uranium", 3, "#7FB84A", mods={"BARREL": pct(damage=10)}, trait="irradiates"),
    m("platinum", "forge:ingots/platinum", 3, "#D9E6F2", mods={"CELL": pct(recharge=-12)}),
    m("iridium", "forge:ingots/iridium", 4, "#E6E6F2", mods={"BARREL": pct(piercing=12), "GRIP": flat(durability=160)}),
    m("titanium", "forge:ingots/titanium", 3, "#A9B3B8", mods={"GRIP": merge(pct(spread=-8), flat(durability=100))}),
    m("chromium", "forge:ingots/chromium", 2, "#C4D0D8"),
    m("vanadium", "forge:ingots/vanadium", 3, "#9AA6A0"),
    m("molybdenum", "forge:ingots/molybdenum", 3, "#8A8F99", mods={"BARREL": flat(heat_cap=14)}),
    m("lithium", "forge:ingots/lithium", 2, "#E8E8D0", mods={"CELL": pct(capacity=10)}),
    # alloys
    m("bronze", "forge:ingots/bronze", 1, "#B87333", mods={"GRIP": flat(durability=40)}),
    m("brass", "forge:ingots/brass", 2, "#D4A84B", mods={"GRIP": pct(fire_rate=6, spread=-4)}),
    m("steel", "forge:ingots/steel", 2, "#8C949F", mods={"BARREL": pct(damage=4), "GRIP": flat(durability=80)}),
    m("invar", "forge:ingots/invar", 2, "#AEB6A6", mods={"BARREL": flat(heat_cap=12)}),
    m("electrum", "forge:ingots/electrum", 2, "#E8D27A", mods={"CELL": pct(recharge=-10)}),
    m("constantan", "forge:ingots/constantan", 2, "#C98A5E", mods={"BARREL": flat(heat_cap=12), "CELL": flat(heat_cap=8)}),
    m("signalum", "forge:ingots/signalum", 3, "#E0552E", mods={"GRIP": pct(fire_rate=10)}, trait="redstone_pulse"),
    m("lumium", "forge:ingots/lumium", 3, "#F2E88A", mods={"OPTIC": pct(zoom=12)}, trait="lights_target"),
    m("enderium", "forge:ingots/enderium", 4, "#1F8A7A", mods={"BARREL": pct(range=16)}),
    m("refined_obsidian", "forge:ingots/refined_obsidian", 4, "#4A3B6B", mods={"BARREL": pct(piercing=10), "GRIP": flat(durability=200)}),
    m("refined_glowstone", "forge:ingots/refined_glowstone", 3, "#F0C84A", mods={"OPTIC": pct(zoom=10), "CELL": pct(recharge=-8)}),
    m("cast_iron", "forge:ingots/cast_iron", 1, "#4D4F52", mods={"BARREL": flat(heat_cap=8)}),
    m("nethersteel", "forge:ingots/nethersteel", 3, "#6B3A3A", mods={"BARREL": merge(flat(heat_cap=16), pct(damage=4))}),
    m("compressed_iron", "forge:ingots/compressed_iron", 2, "#9CA3AD", mods={"GRIP": flat(durability=100)}),
    m("hslasteel", "forge:ingots/hslasteel", 3, "#7F8790", mods={"GRIP": flat(durability=140)}),
    m("stainlesssteel", "forge:ingots/stainlesssteel", 3, "#C7CDD3", mods={"BARREL": flat(heat_cap=12)}),
    m("vanadiumsteel", "forge:ingots/vanadiumsteel", 4, "#8E9AA0", mods={"GRIP": flat(durability=220)}),
    m("titaniumcarbide", "forge:ingots/titaniumcarbide", 4, "#5C6B74", mods={"BARREL": pct(piercing=8), "GRIP": flat(durability=240)}),
    m("superconductive", "forge:ingots/superconductive", 4, "#4AD6FF", mods={"CELL": pct(recharge=-18)}),
    m("rose_gold", "forge:ingots/rose_gold", 2, "#E8A0A0", mods={"GRIP": pct(fire_rate=6)}),
    m("pig_iron", "forge:ingots/pig_iron", 2, "#E0A8A0"),
    m("amethyst_bronze", "forge:ingots/amethyst_bronze", 3, "#B97AC8", mods={"OPTIC": pct(zoom=8)}),
    m("hepatizon", "forge:ingots/hepatizon", 3, "#6B4A6E", mods={"BARREL": pct(damage=8)}),
    m("manyullyn", "forge:ingots/manyullyn", 4, "#8A4FB0", mods={"BARREL": pct(damage=12)}),
    m("cobalt", "forge:ingots/cobalt", 3, "#3A6FD8", mods={"GRIP": pct(fire_rate=10)}),
    m("slimesteel", "forge:ingots/slimesteel", 2, "#6EC8C8", mods={"GRIP": pct(spread=-6)}, trait="bouncy"),
    m("knightslime", "forge:ingots/knightslime", 3, "#E08AC8", trait="bouncy"),
    m("queens_slime", "forge:ingots/queens_slime", 3, "#C8B04A", trait="bouncy"),
    m("cinderslime", "forge:ingots/cinderslime", 3, "#E06A3A", mods={"BARREL": flat(heat_cap=14)}),
    m("soulsteel", "forge:ingots/soulsteel", 4, "#3A5A6B", mods={"BARREL": pct(piercing=12)}),
    m("knightmetal", "forge:ingots/knightmetal", 4, "#7A9A4A", mods={"BARREL": pct(piercing=10), "GRIP": flat(durability=180)}),
    m("copper_alloy", "forge:ingots/copper_alloy", 2, "#C98A4A", mods={"CELL": pct(recharge=-6)}),
    m("conductive_alloy", "forge:ingots/conductive_alloy", 2, "#B0B0B8", mods={"CELL": pct(recharge=-10)}),
    m("energetic_alloy", "forge:ingots/energetic_alloy", 3, "#E88A2A", mods={"CELL": pct(capacity=14)}),
    m("vibrant_alloy", "forge:ingots/vibrant_alloy", 4, "#A8D83A", mods={"CELL": pct(capacity=16, recharge=-10)}),
    m("pulsating_alloy", "forge:ingots/pulsating_alloy", 3, "#6ADA8A", mods={"CELL": pct(recharge=-12)}),
    m("redstone_alloy", "forge:ingots/redstone_alloy", 2, "#C83A3A", mods={"GRIP": pct(fire_rate=8)}),
    m("dark_steel", "forge:ingots/dark_steel", 3, "#3A3A44", mods={"GRIP": flat(durability=160), "BARREL": pct(piercing=6)}),
    m("end_steel", "forge:ingots/end_steel", 5, "#D8D8A8", mods={"BARREL": pct(piercing=12), "GRIP": flat(durability=300)}),
    m("soularium", "forge:ingots/soularium", 3, "#7A5A3A", trait="mob_bane"),
    m("sky_steel", "forge:ingots/sky_steel", 3, "#A8C8E8", mods={"GRIP": pct(spread=-10)}),
    # exotic and endgame
    m("allthemodium", "forge:ingots/allthemodium", 4, "#F2C94A", mods={"BARREL": pct(damage=12), "GRIP": flat(durability=240)}),
    m("vibranium", "forge:ingots/vibranium", 5, "#3AD8C8", mods={"CELL": pct(capacity=16), "BARREL": pct(range=12)}),
    m("unobtainium", "forge:ingots/unobtainium", 5, "#C86AE8", mods={"BARREL": pct(piercing=14), "GRIP": flat(durability=400)}),
    m("unobtainium_allthemodium_alloy", "forge:ingots/unobtainium_allthemodium_alloy", 5, "#E0A0E8", mods={"BARREL": pct(damage=10, piercing=10)}),
    m("unobtainium_vibranium_alloy", "forge:ingots/unobtainium_vibranium_alloy", 5, "#8AE8E0", mods={"CELL": pct(capacity=14, recharge=-10)}),
    m("vibranium_allthemodium_alloy", "forge:ingots/vibranium_allthemodium_alloy", 5, "#A8E8A0", mods={"BARREL": pct(damage=8, range=10)}),
    m("gobber", "forge:ingots/gobber", 3, "#A8D83A", trait="regenerating"),
    m("gobber_nether", "forge:ingots/gobber_nether", 4, "#E86A3A", trait="regenerating"),
    m("gobber_end", "forge:ingots/gobber_end", 5, "#C8A8F0", trait="regenerating"),
    m("manasteel", "forge:ingots/manasteel", 2, "#4AA8E8", mods={"CELL": pct(recharge=-8)}),
    m("elementium", "forge:ingots/elementium", 3, "#E88AD8", mods={"GRIP": pct(spread=-10)}),
    m("terrasteel", "forge:ingots/terrasteel", 4, "#5AD86A", mods={"BARREL": pct(damage=12)}),
    m("yellorium", "forge:ingots/yellorium", 2, "#D8D83A", mods={"CELL": pct(capacity=8)}),
    m("cyanite", "forge:ingots/cyanite", 3, "#3AB8E8", mods={"BARREL": flat(heat_cap=14)}),
    m("blutonium", "forge:ingots/blutonium", 4, "#3A5AE8", mods={"CELL": pct(capacity=14)}),
    m("magentite", "forge:ingots/magentite", 4, "#E83AB8", mods={"CELL": pct(recharge=-14)}),
    m("graphite", "forge:ingots/graphite", 2, "#4A4A4A", mods={"BARREL": flat(heat_cap=12)}),
    m("inanite", "forge:ingots/inanite", 3, "#8A3A3A"),
    m("insanite", "forge:ingots/insanite", 4, "#B83A8A"),
    m("ridiculite", "forge:ingots/ridiculite", 5, "#E83A3A", mods={"BARREL": pct(damage=10)}),
    m("ludicrite", "forge:ingots/ludicrite", 5, "#E8E83A", mods={"CELL": pct(capacity=16, recharge=-12)}),
    m("plutonium", "forge:ingots/plutonium", 4, "#8AE83A", mods={"BARREL": pct(damage=14)}, trait="irradiates_strongly"),
    # gems (D35: optics only among the material parts)
    m("diamond", "forge:gems/diamond", 3, "#6AF0E8", GEM_KINDS, {"OPTIC": pct(spread=-12)}),
    m("emerald", "forge:gems/emerald", 3, "#3AD86A", GEM_KINDS, {"OPTIC": pct(zoom=8)}),
    m("lapis", "forge:gems/lapis", 1, "#2A4AC8", GEM_KINDS, {"OPTIC": pct(zoom=4)}),
    m("amethyst", "forge:gems/amethyst", 2, "#B07AE8", GEM_KINDS, {"OPTIC": pct(zoom=10)}),
    m("quartz", "forge:gems/quartz", 1, "#F0E8E0", GEM_KINDS, {"OPTIC": pct(zoom=6)}),
    m("prismarine", "forge:gems/prismarine", 2, "#6AC8B8", GEM_KINDS),
    m("certus_quartz", "forge:gems/certus_quartz", 2, "#C8E8F0", GEM_KINDS, {"OPTIC": pct(spread=-6)}),
    m("fluix", "forge:gems/fluix", 3, "#A05AE8", GEM_KINDS, {"OPTIC": pct(zoom=8, spread=-6)}),
    m("ruby", "forge:gems/ruby", 3, "#E83A4A", GEM_KINDS, {"OPTIC": pct(zoom=6)}),
    m("sapphire", "forge:gems/sapphire", 3, "#3A6AE8", GEM_KINDS, {"OPTIC": pct(zoom=12)}),
    m("peridot", "forge:gems/peridot", 3, "#9AD83A", GEM_KINDS),
    m("fluorite", "forge:gems/fluorite", 2, "#C8F0C8", GEM_KINDS),
    m("mana_diamond", "forge:gems/mana_diamond", 4, "#5AD8F0", GEM_KINDS, {"OPTIC": pct(zoom=14)}),
    m("dragonstone", "forge:gems/dragonstone", 5, "#E85AC8", GEM_KINDS, {"OPTIC": pct(zoom=18, spread=-12)}),
    m("ender_crystal", "forge:gems/ender_crystal", 3, "#3AD8A8", GEM_KINDS),
    m("vibrant_crystal", "forge:gems/vibrant_crystal", 4, "#A8E83A", GEM_KINDS, {"OPTIC": pct(zoom=12)}),
    m("pulsating_crystal", "forge:gems/pulsating_crystal", 3, "#6AE88A", GEM_KINDS),
    m("xychorium", "forge:gems/xychorium", 3, "#8AC8E8", GEM_KINDS),
]

# ---- part types (D6): the shape and behaviour chosen at the parts machine ---------------------------------------------------
STOCK_CLASSES = ["bsp_weapons:pulse_repeater_rifle", "bsp_weapons:longshot_lance", "bsp_weapons:mag_driver", "bsp_weapons:arc_disruptor", "bsp_weapons:siege_launcher"]
SLUG_CLASSES = ["bsp_weapons:longshot_lance", "bsp_weapons:mag_driver"]  # D214, D328: the Lance's own parts fit the Mag Driver too
DRIVER_ONLY = ["bsp_weapons:mag_driver"]
EMP_ONLY = ["bsp_weapons:arc_disruptor"]
LAUNCHER_ONLY = ["bsp_weapons:siege_launcher"]
PART_TYPES = {
    "focused_barrel": {"kind": "BARREL", "modifiers": merge(pct(range=20), pct(spread=-30))},
    "scatter_barrel": {"kind": "BARREL", "modifiers": merge(pct(damage=15, spread=80), pct(range=-35))},
    "thermal_barrel": {"kind": "BARREL", "modifiers": merge(pct(damage=5), flat(heat_cap=-10))},
    "pulse_barrel": {"kind": "BARREL", "modifiers": merge(pct(fire_rate=25), pct(damage=-10))},
    "energy_cell": {"kind": "CELL", "modifiers": {}, "ammo": "energy"},
    "overcharge_cell": {"kind": "CELL", "modifiers": merge(pct(damage=12), pct(recharge=30, capacity=-25)), "ammo": "energy"},
    "magazine": {"kind": "CELL", "modifiers": merge(pct(capacity=20), pct(recharge=15)), "ammo": "rounds"},
    # D385: on a weapon with no Disruption of its own its hits Disrupt for a second; on the Arc Disruptor it adds half again
    "emp_cell": {"kind": "CELL", "modifiers": merge(pct(damage=-30), pct(capacity=10), pct(disruption=50)), "ammo": "energy", "disrupt": 1},
    "standard_grip": {"kind": "GRIP", "modifiers": {}},
    "light_grip": {"kind": "GRIP", "modifiers": merge(pct(fire_rate=12, spread=10), flat(durability=-60))},
    "heavy_grip": {"kind": "GRIP", "modifiers": merge(pct(spread=-20, fire_rate=-8), flat(durability=120))},
    "iron_sight": {"kind": "OPTIC", "modifiers": {}},
    "scope": {"kind": "OPTIC", "modifiers": merge(flat(zoom=3), pct(spread=-25), pct(fire_rate=-10))},
    "holo_sight": {"kind": "OPTIC", "modifiers": merge(flat(zoom=1), pct(spread=-10))},
    # D186, D187, D193: stocks fit only the weapons that have a Stock slot
    "compact_stock": {"kind": "STOCK", "modifiers": merge(pct(recharge=-15), pct(spread=10)), "classes": STOCK_CLASSES},
    "skeleton_stock": {"kind": "STOCK", "modifiers": pct(spread=-15), "classes": STOCK_CLASSES},
    "braced_stock": {"kind": "STOCK", "modifiers": merge(pct(spread=-30, fire_rate=-8), flat(durability=60)), "classes": STOCK_CLASSES, "cost": 3},
    # D214: the Longshot Lance's own rails and scope; every other barrel and optic fits it too
    "longshot_rails": {"kind": "BARREL", "modifiers": merge(pct(range=25), pct(charge_time=20)), "classes": SLUG_CLASSES},
    "snap_rails": {"kind": "BARREL", "modifiers": merge(pct(charge_time=-30), pct(damage=-15)), "classes": SLUG_CLASSES},
    "long_scope": {"kind": "OPTIC", "modifiers": merge(flat(zoom=6), pct(spread=-30), pct(charge_time=10)), "classes": SLUG_CLASSES},
    # D349: the Mag Driver's own barrels. The Breach Head's 6 makes the class's 14 block damage 20; the Skewer Head's slug
    # goes through one more living thing
    "breach_head": {"kind": "BARREL", "modifiers": merge(flat(block_damage=6), pct(damage=-10)), "classes": DRIVER_ONLY},
    "skewer_head": {"kind": "BARREL", "modifiers": pct(charge_time=20), "classes": DRIVER_ONLY, "passes_through": 1},
    # D405: the Arc Disruptor's own emitters. A burst that reaches a block further and a Range a quarter less; a ball half again as
    # fast and as far whose burst reaches a block less
    "flood_cage": {"kind": "BARREL", "modifiers": merge(flat(burst=1), pct(range=-25)), "classes": EMP_ONLY},
    "needle_coil": {"kind": "BARREL", "modifiers": merge(flat(burst=-1), pct(range=50, shot_speed=50)), "classes": EMP_ONLY},
    # D529, D539, D554: the Siege Launcher's own barrels. A blast half a block wider and a tenth less damage; a rocket a quarter
    # faster and a quarter further, whose blast reaches a quarter less
    "wide_bore": {"kind": "BARREL", "modifiers": merge(flat(blast_radius=0.5), pct(damage=-10)), "classes": LAUNCHER_ONLY},
    "long_tube": {"kind": "BARREL", "modifiers": pct(shot_speed=25, range=25, blast_radius=-25), "classes": LAUNCHER_ONLY},
    # D529, D540: its warheads, in the Optic's place. Standard changes nothing; the Breacher breaks blocks harder and hurts less;
    # the Frag hurts more and breaks blocks less
    "standard_warhead": {"kind": "WARHEAD", "modifiers": {}, "classes": LAUNCHER_ONLY},
    "breacher_warhead": {"kind": "WARHEAD", "modifiers": pct(block_damage=50, damage=-15), "classes": LAUNCHER_ONLY},
    "frag_warhead": {"kind": "WARHEAD", "modifiers": pct(damage=30, block_damage=-50), "classes": LAUNCHER_ONLY},
}
# ---- a turret's parts (D711, D718, D719, D724, D725, D727 to D736). "turret" holds what each weighs, a chassis carries, a barrel spends
# a shot (energy in FE, Turret Rounds), how many times over a Siege Bore spends it, the degrees a shield covers and the chassis a part is for
TURRET_BARRELS = {  # damage, shots a second, armour piercing, blocks; what a shot spends
    "laser": (dict(damage=2, fire_rate=3, piercing=20, range=32), {"energy": 250}, "energy"),
    "autocannon": (dict(damage=3.5, fire_rate=1.6, piercing=40, range=28), {"rounds": 1}, "rounds"),
}
TURRET_SORTS = {"": {}, "focused_": pct(range=20, spread=-40, damage=-10), "scatter_": pct(damage=20, spread=200, range=-40)}  # D733
PART_TYPES.update({
    "heavy_turret_chassis": {"kind": "CHASSIS", "modifiers": flat(health=200, turn_rate=80), "cost": 8, "turret": {"carries": 80}},
    "light_turret_chassis": {"kind": "CHASSIS", "modifiers": merge(flat(health=120, turn_rate=180), pct(damage=25)), "cost": 5, "turret": {"carries": 55}},
    **{f"turret_{sort}{gun}_barrel": {"kind": "TURRET_BARREL", "modifiers": merge(flat(**base), change), "ammo": ammo, "cost": 4, "turret": {"weight": 15, **spends, **({"pellets": 7} if sort == "scatter_" else {})}}
       for gun, (base, spends, ammo) in TURRET_BARRELS.items() for sort, change in TURRET_SORTS.items()},
    "turret_siege_bore": {"kind": "BORE", "modifiers": pct(damage=150, fire_rate=-45), "cost": 5, "turret": {"weight": 15, "uses": 2}},
    "turret_feed": {"kind": "FEED", "modifiers": pct(fire_rate=FEED_RATE), "cost": 3, "turret": {"weight": 10}},
    "turret_drive": {"kind": "DRIVE", "modifiers": pct(turn_rate=DRIVE_TURN), "cost": 3, "turret": {"weight": 8, "full_circle": True}},  # D732
    "turret_sensor": {"kind": "SENSOR", "modifiers": merge(flat(range=SENSOR_RANGE), pct(spread=-40)), "cost": 2, "turret": {"weight": 6}},
    "light_turret_armour": {"kind": "ARMOUR", "modifiers": flat(armour=25), "cost": 4, "turret": {"weight": 12}},
    "heavy_turret_armour": {"kind": "ARMOUR", "modifiers": flat(armour=45), "cost": 8, "turret": {"weight": 30, "chassis": ["bsp_weapons:heavy_turret_chassis"]}},  # D719
    "turret_full_shield": {"kind": "SHIELD", "modifiers": flat(shield=80), "cost": 4, "turret": {"weight": 20, "arc": 360}},  # D725
    "turret_barrel_shield": {"kind": "SHIELD", "modifiers": flat(shield=160), "cost": 4, "turret": {"weight": 16, "arc": 90}},
})
# ---- the Siege turret's parts (D907 to D918). "with" is the ammo of the barrels a part works with, "slows" how much each barrel past the first
# stretches the time between shots, "held" a beam that burns on and spends its energy a tick. Every turret's part names its turret in "classes"
for _t in PART_TYPES.values():
    if "turret" in _t:
        _t["classes"] = ["bsp_weapons:anti_personnel_turret"]
SIEGE = {
    "dreadnought_chassis": {"kind": "CHASSIS", "modifiers": flat(health=600, turn_rate=20), "cost": 16, "turret": {"carries": 140, "full_circle": True}},
    "artillery_chassis": {"kind": "CHASSIS", "modifiers": merge(flat(health=350, turn_rate=35, range=32), pct(fire_rate=50)), "cost": 12, "turret": {"carries": 120, "full_circle": True}},
    "beam_chassis": {"kind": "CHASSIS", "modifiers": merge(flat(health=350, turn_rate=35), pct(recharge=-50)), "cost": 12, "turret": {"carries": 125, "full_circle": True}},
    "siege_barrel": {"kind": "TURRET_BARREL", "modifiers": flat(damage=30, fire_rate=0.25, range=96, blast_radius=5), "ammo": "rounds", "cost": 8,
                     "turret": {"weight": 25, "rounds": 1, "slows": 0.5, "chassis": ["bsp_weapons:dreadnought_chassis", "bsp_weapons:artillery_chassis"]}},
    # a beam hurts twice a second; it burns heat_cap seconds and cools in recharge
    "beam_barrel": {"kind": "TURRET_BARREL", "modifiers": flat(damage=5, fire_rate=2, range=128, mining=4, heat_cap=10, recharge=10), "ammo": "energy", "cost": 8,
                    "turret": {"weight": 25, "energy": 1000, "held": True, "chassis": ["bsp_weapons:dreadnought_chassis", "bsp_weapons:beam_chassis"]}},
    **{f"cutting_lens_{n}": {"kind": "LENS", "modifiers": pct(mining=100 * n), "cost": 4, "turret": {"weight": 10, "with": "energy"}} for n in (1, 2, 3)},
    "auto_loader": {"kind": "FEED", "modifiers": pct(fire_rate=25), "cost": 6, "turret": {"weight": 15, "with": "rounds"}},
    "coolant_jacket": {"kind": "COOLANT", "modifiers": pct(heat_cap=50), "cost": 6, "turret": {"weight": 15, "with": "energy"}},
    "siege_drive": {"kind": "DRIVE", "modifiers": pct(turn_rate=50), "cost": 6, "turret": {"weight": 12}},
    "rangefinder": {"kind": "SENSOR", "modifiers": pct(spread=-40), "cost": 4, "turret": {"weight": 8}},
    "light_siege_armour": {"kind": "ARMOUR", "modifiers": flat(armour=25), "cost": 8, "turret": {"weight": 18}},
    "heavy_siege_armour": {"kind": "ARMOUR", "modifiers": flat(armour=45), "cost": 16, "turret": {"weight": 45, "chassis": ["bsp_weapons:dreadnought_chassis"]}},
    "full_siege_shield": {"kind": "SHIELD", "modifiers": flat(shield=200), "cost": 8, "turret": {"weight": 30, "arc": 360}},
    "siege_barrel_shield": {"kind": "SHIELD", "modifiers": flat(shield=400), "cost": 8, "turret": {"weight": 24, "arc": 90}},
}
for _t in SIEGE.values():
    _t["classes"] = ["bsp_weapons:siege_turret"]
PART_TYPES.update(SIEGE)
# D822: what a turret's part takes besides its metal, in the Fabricator's second slot
TURRET_EXTRAS = {
    "heavy_turret_chassis": ("servo_motor", 4), "light_turret_chassis": ("servo_motor", 2),
    **{f"turret_{sort}{gun}_barrel": (("emitter", 2) if gun == "laser" else ("servo_motor", 1)) for gun in TURRET_BARRELS for sort in TURRET_SORTS},
    "turret_siege_bore": ("turret_plate", 4), "turret_feed": ("servo_motor", 2), "turret_drive": ("servo_motor", 3), "turret_sensor": ("control_board", 2),
    "light_turret_armour": ("turret_plate", 4), "heavy_turret_armour": ("turret_plate", 8), "turret_full_shield": ("emitter", 4), "turret_barrel_shield": ("emitter", 3),
    # D918
    "dreadnought_chassis": ("turret_plate", 16), "artillery_chassis": ("servo_motor", 8), "beam_chassis": ("emitter", 8), "siege_barrel": ("turret_plate", 4), "beam_barrel": ("emitter", 4),
    "cutting_lens_1": ("emitter", 2), "cutting_lens_2": ("emitter", 4), "cutting_lens_3": ("emitter", 8), "auto_loader": ("servo_motor", 4), "coolant_jacket": ("field_coil", 4),
    "siege_drive": ("servo_motor", 6), "rangefinder": ("control_board", 4), "light_siege_armour": ("turret_plate", 8), "heavy_siege_armour": ("turret_plate", 16),
    "full_siege_shield": ("emitter", 8), "siege_barrel_shield": ("emitter", 6),
}
for _part, (_component, _n) in TURRET_EXTRAS.items():
    PART_TYPES[_part]["extra"] = {"item": f"bsp_weapons:{_component}", "count": _n}
# the turrets themselves: the figures every build starts from, the most barrels (D712), how many times over its Core, metals and rolls
# may raise a shot's damage, the furthest it reaches, and what a Core of each tier multiplies its health and shield by (D727)
TURRETS = {
    "anti_personnel_turret": {"base": {"SPREAD": 1.5}, "barrels": 2, "damage_cap": 4, "range_cap": 48, "toughness": [1, 1.5, 2.25, 3.4, 5]},
    "siege_turret": {"base": {"SPREAD": 1.5}, "barrels": 3, "damage_cap": 4, "range_cap": 128, "toughness": [1, 1.5, 2.25, 3.4, 5]},
}
TURRET_SIGNATURES = {"anti_personnel_turret": {"tag": "forge:ingots/magnatite", "count": 6},  # D736: the rifle's price
                     "siege_turret": {"tag": "forge:ingots/magnatite", "count": 12}}
# D100: the ingots or gems of the chosen material one part costs at the Weapon Fabricator
PART_COST = {"BARREL": 3, "CELL": 2, "GRIP": 2, "OPTIC": 1, "STOCK": 2, "WARHEAD": 2}
for _t in PART_TYPES.values():
    _t.setdefault("cost", PART_COST.get(_t["kind"], 1))

# ---- patterns (D5, D17): the first class; the others come with their tasks ------------------------------------------------
PATTERNS = {
    "laser_pistol": {
        "kind": "ENERGY",
        "slots": ["BARREL", "CELL", "GRIP", "OPTIC"],
        "base": {"DAMAGE": 4.0, "PIERCING": 0, "RANGE": 24, "FIRE_RATE": 2.5, "CHARGE_TIME": 0, "CAPACITY": 24, "RECHARGE": 60,
                 "SPREAD": 2.0, "ZOOM": 1, "HEAT_CAP": 50, "BLOCK_DAMAGE": 0, "RICOCHETS": 0, "DURABILITY": 300},
        # D102: the Weapon Fabricator writes a Blank Engram into this class's Engram with its signature material
        "signature": {"tag": "forge:ingots/tetrium", "count": 4},
    },
    # D183 to D189: the Pulse Repeater Rifle, the first weapon with a Stock slot
    "pulse_repeater_rifle": {
        "kind": "ENERGY",
        "slots": ["BARREL", "CELL", "GRIP", "OPTIC", "STOCK"],
        "base": {"DAMAGE": 3.0, "PIERCING": 0, "RANGE": 40, "FIRE_RATE": 8.0, "CHARGE_TIME": 0, "CAPACITY": 60, "RECHARGE": 80,
                 "SPREAD": 3.0, "ZOOM": 1, "HEAT_CAP": 80, "BLOCK_DAMAGE": 0, "RICOCHETS": 0, "DURABILITY": 500},
        # D188, D195, D196: it fires while the button is held, a shot adds 5 heat (the config's 12 would overheat it in a second),
        # and its shots leave the two barrels in turn
        "automatic": True, "shot_heat": 5, "muzzles": 2,
        # D212: a point of durability for every three shots (a class that names no wear takes the config's point a shot)
        "shot_wear": 1 / 3,
        "signature": {"tag": "forge:ingots/magnatite", "count": 6},  # D190
    },
    # D202 to D229: the Longshot Lance, the first projectile weapon: held to charge, a Heavy Slug a shot, block damage
    "longshot_lance": {
        "kind": "PROJECTILE",
        "slots": ["BARREL", "CELL", "GRIP", "OPTIC", "STOCK"],
        "base": {"DAMAGE": 30.0, "PIERCING": 20, "RANGE": 400, "FIRE_RATE": 0.5, "CHARGE_TIME": 1.5, "CAPACITY": 6, "RECHARGE": 100,
                 "SPREAD": 0.1, "ZOOM": 4, "HEAT_CAP": 60, "BLOCK_DAMAGE": 8, "RICOCHETS": 0, "DURABILITY": 250},
        "shot_heat": 30, "shot_wear": 2,  # D216
        "hip_spread": 8,  # D209: eight times wider when not looking down the scope
        # D229: a Core's tier, the parts and the rolls add this share of the Damage they usually would: 30 becomes 50 at the top, not 134
        "damage_growth": 0.193,
        "damage_cap": 50,  # D361: the same ceiling for the Lance, at its decided 50
        "round": "bsp_weapons:heavy_slug",  # D219, D249: what it loads, whatever its Cell
        "signature": {"tag": "forge:ingots/illyrium", "count": 8},  # D213
    },
    # D321 to D352: the Mag Driver, carried on the shoulder: a short charge, a Heavy Slug that goes on through what it hits
    "mag_driver": {
        "kind": "PROJECTILE",
        "slots": ["BARREL", "CELL", "GRIP", "OPTIC", "STOCK"],
        # D326, D343: one shot every second and a half; D324: half of a hit skips armour; D325: stone in one shot
        "base": {"DAMAGE": 20.0, "PIERCING": 50, "RANGE": 80, "FIRE_RATE": 0.67, "CHARGE_TIME": 0.8, "CAPACITY": 8, "RECHARGE": 80,
                 "SPREAD": 0.6, "ZOOM": 1, "HEAT_CAP": 80, "BLOCK_DAMAGE": 14, "RICOCHETS": 0, "DURABILITY": 350},
        "shot_heat": 25, "shot_wear": 2,
        "damage_growth": 0.4,  # D343: 20 becomes about 48 at the very top, under the Lance's 50
        "round": "bsp_weapons:heavy_slug",  # D327
        "passes_through": 3, "pass_loss": 0.25,  # D323
        "early_shot": 0.5,  # D322: from half charge on, weaker in step
        "shove": 1, "kick": 0.5,  # D329: a hit throws the target a block; a full charge pushes the shooter half a block
        "no_sprint": True,  # D342
        "damage_type": "bsp_weapons:rail",  # D331
        "stock_rounds": 1,  # D347: a round more for each band of metal its stock is above the first
        "carry": "shoulder",  # D339, D345: on the shoulder in the hand, across the back in the hotbar
        "damage_cap": 48,  # D361: what its tier, parts and rolls can give it, before chips
        "charge_in_wait": True,  # D362: the charge may begin during the wait, so a full shot comes every second and a half
        "signature": {"tag": "forge:ingots/charged_magnatite", "count": 8},  # D331
    },
    # D374 to D406: the Arc Disruptor, the EMP rifle: a second of charge, a ball that bursts three blocks wide
    "arc_disruptor": {
        "kind": "ENERGY",
        "slots": ["BARREL", "CELL", "GRIP", "OPTIC", "STOCK"],
        # D382: little damage, a pulse every two seconds, six to a Cell; D406: heat 100 with 25 a pulse
        # its own four (D377, D382, D404): three seconds of Disruption, a quarter of the energy, a burst of three blocks, a block a tick
        "base": {"DAMAGE": 2.0, "PIERCING": 0, "RANGE": 32, "FIRE_RATE": 0.5, "CHARGE_TIME": 1.0, "CAPACITY": 6, "RECHARGE": 100,
                 "SPREAD": 1.0, "ZOOM": 1, "HEAT_CAP": 100, "BLOCK_DAMAGE": 0, "RICOCHETS": 0, "DURABILITY": 300,
                 "DISRUPTION": 3, "DRAIN": 25, "BURST": 3, "SHOT_SPEED": 1.0},
        "shot_heat": 25, "shot_wear": 2,
        "damage_growth": 0.25,  # D382: 2 becomes about 4 at the very top
        "no_sprint": True,  # D397
        "carry": "back",  # D395: in the hands like the rifle, across the back in the hotbar
        "damage_type": "bsp_weapons:emp",  # D389
        # D386: a pulse costs four shots' worth of energy; D382: Disruption to 6 s and Drain to 50 % at the very top (Tier V, an S roll)
        "pulse": {"energy": 4, "growth": 0.475, "disrupt_cap": 6, "drain_cap": 50},
        "overheat": {"cool_seconds": 80, "lock_ticks": 200, "wear": 15},  # D406
        "signature": {"tag": "forge:ingots/charged_magnatite", "count": 6},  # D389
    },
    # D519 to D550: the Siege Launcher, over the shoulder: four Blast Rockets in a drum, a rocket guided while the trigger is held,
    # a blast whose reach is set by the roll
    "siege_launcher": {
        "kind": "PROJECTILE",
        "slots": ["BARREL", "CELL", "GRIP", "WARHEAD", "STOCK"],  # D529: a Warhead in the Optic's place
        # D521: one shot every second and a half, four rockets, a three-second reload; D523: 16 at Tier I; D538: a block a tick;
        # D539: four blocks at a Normal roll; D554: its Range grows with the tier like any weapon's, and the rocket flies that far
        "base": {"DAMAGE": 16.0, "PIERCING": 0, "RANGE": 160, "FIRE_RATE": 0.67, "CHARGE_TIME": 0, "CAPACITY": 4, "RECHARGE": 60,
                 "SPREAD": 0.5, "ZOOM": 1, "HEAT_CAP": 100, "BLOCK_DAMAGE": 20, "RICOCHETS": 0, "DURABILITY": 300,
                 "SHOT_SPEED": 1.0, "BLAST_RADIUS": 4},
        "shot_heat": 20, "shot_wear": 3,
        "damage_growth": 0.4, "damage_cap": 40,  # D523: 16 grows with the tier to 40 at the very top
        "round": "bsp_weapons:blast_rocket",  # D521
        "no_sprint": True,  # D519, D536
        "carry": "shoulder",  # D532, D535: on the shoulder in the hand, across the back in the hotbar
        "blast": {"radius": [4, 5, 6, 8]},  # D539: Normal, Rare, Epic, S
        "cell": "rounds",  # D529: a Magazine, never an energy cell
        "signature": {"tag": "forge:ingots/steel", "count": 8},  # D530
    },
}

# ---- augments (D9, D25, D71, D73, D83): colour tints the chip, durability is a fresh chip's points, available false keeps a chip
# out of the creative tab and the machine until its effect exists ------------------------------------------------------------
AUGMENTS = {
    "piercing": {"modifiers": merge(flat(piercing=10), pct(piercing=15)), "colour": "#FFD23A", "durability": 10},
    "knockback": {"modifiers": pct(damage=-5), "colour": "#FF9A3A", "durability": 10, "push": 1.0},  # push: blocks a hit throws the target back (D74)
    "quick_draw": {"modifiers": pct(fire_rate=15), "colour": "#19D3B0", "durability": 10},
    "stabiliser": {"modifiers": pct(spread=-30), "colour": "#4DA3FF", "durability": 10},
    "overcharge": {"modifiers": merge(pct(damage=20), pct(heat_cap=-20)), "colour": "#FF6B5C", "durability": 8},
    "coolant": {"modifiers": pct(heat_cap=35), "colour": "#8AE8FF", "durability": 10},
    "extended_cell": {"modifiers": pct(capacity=30), "colour": "#B58CFF", "durability": 10},
    # D25: classes are set when the rifle, sniper and rail exist; D73: no block cutting or laser bounce yet, so not available
    "breacher": {"modifiers": flat(block_damage=4), "kinds": ["ENERGY"], "colour": "#C98A4B", "durability": 10, "available": False},
    "ricochet": {"modifiers": flat(ricochets=1), "kinds": ["ENERGY"], "colour": "#E6EBF2", "durability": 10, "available": False},
}
# D101, D118: one vanilla gem matched to the chip's colour and two redstone make a chip at the Weapon Fabricator
CHIP_GEM = {
    "piercing": "forge:gems/diamond", "knockback": "forge:gems/quartz", "quick_draw": "forge:gems/emerald", "stabiliser": "forge:gems/lapis",
    "overcharge": "forge:gems/quartz", "coolant": "forge:gems/prismarine", "extended_cell": "forge:gems/amethyst",
    "breacher": "forge:gems/diamond", "ricochet": "forge:gems/diamond",
}
for _name, _a in AUGMENTS.items():
    _a["ingredients"] = [{"tag": CHIP_GEM[_name], "count": 1}, {"tag": "forge:dusts/redstone", "count": 2}]

# ---- catalysts (D21, D30): lapis plus one ingredient; odds Normal / Rare / Epic / S -----------------------------------------
# colour: the ingredient's, which tints the vial's motes (D62)
CATALYSTS = {
    "lapis_catalyst": {"ingredient": "forge:dusts/redstone", "odds": [70, 25, 5, 0], "colour": "#E03A3A"},
    "magnatite_catalyst": {"ingredient": "forge:ingots/magnatite", "odds": [20, 55, 25, 0], "colour": "#5C7FB8"},
    "illyrium_catalyst": {"ingredient": "forge:ingots/illyrium", "odds": [0, 0, 85, 15], "colour": "#19D3B0"},
    "allthemodium_catalyst": {"ingredient": "forge:ingots/allthemodium", "odds": [0, 0, 40, 60], "colour": "#F2C94A"},
}


# ---- the Weapon Fabricator's fixed recipes (D102 to D104, D112 to D117): recipe type bsp_weapons:fabricating; "kind" picks
# the charge in the config; "material" goes in MATERIAL, "extra" in the second slot (D113), "plasma" is mB from a cell there (D667) ---------------------------------
def fabricating(kind, material, result, extra=None, plasma=0):
    r = {"type": "bsp_weapons:fabricating", "kind": kind, "material": material, "result": result}
    if extra:
        r["extra"] = extra
    if plasma:
        r["plasma"] = plasma
    return r


def need(tag_or_item, count):
    return {"tag" if ":" in tag_or_item and "/" in tag_or_item else "item": tag_or_item, "count": count}


CORE_RECIPES = {  # D103, D115: tier -> (material, extra or None)
    1: (need("forge:ingots/iron", 4), need("forge:dusts/redstone", 2)),
    2: (need("forge:ingots/tetrium", 4), None),
    3: (need("forge:ingots/magnatite", 4), need("forge:gems/diamond", 1)),
    4: (need("forge:ingots/allthemodium", 4), None),
    5: (need("forge:ingots/illyrium", 4), need("forge:ingots/unobtainium", 1)),
}


def shaped(pattern, key, result, count=1):
    return {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern, "key": key, "result": {"item": result, "count": count}}


# D820: the turret components, how many a job makes and what of; in the order of factory/TurretComponent
COMPONENTS = {
    "turret_plate": (2, ("forge:ingots/steel", 3), ("minecraft:obsidian", 1)),
    "servo_gear": (2, ("forge:ingots/iron", 2), ("forge:ingots/copper", 1)),
    "field_coil": (2, ("forge:ingots/copper", 3), ("forge:dusts/redstone", 2)),
    "logic_wafer": (1, ("forge:ingots/gold", 1), ("forge:gems/quartz", 1)),
    "servo_motor": (1, ("bsp_weapons:servo_gear", 2), ("bsp_weapons:field_coil", 1)),
    "control_board": (1, ("bsp_weapons:logic_wafer", 2), ("bsp_weapons:field_coil", 1)),
    "emitter": (1, ("bsp_weapons:field_coil", 2), ("minecraft:amethyst_shard", 1)),
}


def recipes():
    out = [
        # R32: the Blank Engram on the crafting table
        ("blank_engram", {"type": "minecraft:crafting_shapeless",
                          "ingredients": [{"tag": "forge:ingots/iron"}] * 4 + [{"tag": "forge:dusts/redstone"}, {"tag": "forge:glass_panes"}],
                          "result": {"item": "bsp_weapons:blank_engram", "count": 1}}),
        # D651, R1: the Blank Job Card on the crafting table; D656: a Job Card alone comes back blank
        ("blank_job_card", {"type": "minecraft:crafting_shapeless",
                            "ingredients": [{"item": "minecraft:paper"}, {"tag": "forge:dusts/redstone"}, {"tag": "forge:nuggets/iron"}],
                            "result": {"item": "bsp_weapons:blank_job_card", "count": 1}}),
        ("job_card_wipe", {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": "bsp_weapons:job_card"}],
                           "result": {"item": "bsp_weapons:blank_job_card", "count": 1}}),
        # D306: the Test Dummy and the Range Target on the crafting table
        ("test_dummy", shaped([" H ", "IAI", " R "], {"H": {"item": "minecraft:hay_block"}, "A": {"item": "minecraft:armor_stand"}, "I": {"tag": "forge:ingots/iron"}, "R": {"tag": "forge:dusts/redstone"}}, "bsp_weapons:test_dummy")),
        ("range_target", shaped([" I ", "ITI", " R "], {"T": {"item": "minecraft:target"}, "I": {"tag": "forge:ingots/iron"}, "R": {"tag": "forge:dusts/redstone"}}, "bsp_weapons:range_target")),
        # D315: the machines on the crafting table. The Fabricator from the game's own materials; the Assembler takes a
        # Weapon Core of any tier (a Core with no tag is Tier I, so no tier is asked); the Enhancer a Tier II Core and Tetrium
        ("weapon_fabricator", shaped(["IRI", "IPI", "ICI"], {"I": {"tag": "forge:ingots/iron"}, "R": {"tag": "forge:storage_blocks/redstone"}, "P": {"item": "minecraft:piston"}, "C": {"item": "minecraft:crafting_table"}}, "bsp_weapons:weapon_fabricator")),
        ("weapon_assembler", shaped(["IGI", "IWI", "ICI"], {"I": {"tag": "forge:ingots/iron"}, "G": {"tag": "forge:glass_panes"}, "W": {"item": "bsp_weapons:weapon_core"}, "C": {"item": "minecraft:crafting_table"}}, "bsp_weapons:weapon_assembler")),
        # D415: the Faraday Warden: four Illyrium, four Charged Magnatite and a Tier IV Weapon Core
        ("faraday_warden", shaped(["ICI", "CWC", "ICI"], {"I": {"tag": "forge:ingots/illyrium"}, "C": {"tag": "forge:ingots/charged_magnatite"}, "W": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 4}}}, "bsp_weapons:faraday_warden")),
        # D424: its three Damping Rings, each a Weapon Core and four ingots: Tier II and Magnatite, Tier III and Charged Magnatite, Tier V and Illyrium
        ("damping_ring_1", shaped([" M ", "MWM", " M "], {"M": {"tag": "forge:ingots/magnatite"}, "W": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 2}}}, "bsp_weapons:damping_ring_1")),
        ("damping_ring_2", shaped([" M ", "MWM", " M "], {"M": {"tag": "forge:ingots/charged_magnatite"}, "W": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 3}}}, "bsp_weapons:damping_ring_2")),
        ("damping_ring_3", shaped([" M ", "MWM", " M "], {"M": {"tag": "forge:ingots/illyrium"}, "W": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 5}}}, "bsp_weapons:damping_ring_3")),
        # D415: the Grounding Charm: four Illyrium, four Charged Magnatite and a Nether Star
        ("grounding_charm", shaped(["ICI", "CNC", "ICI"], {"I": {"tag": "forge:ingots/illyrium"}, "C": {"tag": "forge:ingots/charged_magnatite"}, "N": {"item": "minecraft:nether_star"}}, "bsp_weapons:grounding_charm")),
        # D555: the Rocket Casing, four steel round a copper ingot with a redstone fuse below, two to a craft
        ("rocket_casing", {**shaped(["S S", "SCS", " R "], {"S": {"tag": "forge:ingots/steel"}, "C": {"tag": "forge:ingots/copper"}, "R": {"tag": "forge:dusts/redstone"}}, "bsp_weapons:rocket_casing"), "result": {"item": "bsp_weapons:rocket_casing", "count": 2}}),
        # D556: Blast Powder, a Charged Magnatite ingot and two gunpowder, two to a craft
        ("blast_powder", {"type": "minecraft:crafting_shapeless", "category": "misc",
                          "ingredients": [{"tag": "forge:ingots/charged_magnatite"}, {"item": "minecraft:gunpowder"}, {"item": "minecraft:gunpowder"}],
                          "result": {"item": "bsp_weapons:blast_powder", "count": 2}}),
        # D748: the Turret Assembler, a piston over a Tier II Core and an iron block between six Tetrium
        ("turret_assembler", shaped(["TPT", "TCT", "TIT"], {"T": {"tag": "forge:ingots/tetrium"}, "P": {"item": "minecraft:piston"}, "C": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 2}}, "I": {"tag": "forge:storage_blocks/iron"}}, "bsp_weapons:turret_assembler")),
        # D832, D833: the Component Factory, a Tier II Core among glass, pistons, redstone and four steel; its Second Line and its Speed Upgrade, from its own components
        ("component_factory", shaped(["SGS", "PCP", "SRS"], {"S": {"tag": "forge:ingots/steel"}, "G": {"tag": "forge:glass"}, "P": {"item": "minecraft:piston"}, "C": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 2}}, "R": {"tag": "forge:storage_blocks/redstone"}}, "bsp_weapons:component_factory")),
        ("second_line", shaped(["PGP", "MBM", "PCP"], {"P": {"item": "bsp_weapons:turret_plate"}, "G": {"tag": "forge:glass"}, "M": {"item": "bsp_weapons:servo_motor"}, "B": {"item": "bsp_weapons:control_board"}, "C": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 2}}}, "bsp_weapons:second_line")),
        ("speed_upgrade", shaped(["GRG", "FEF", "GRG"], {"G": {"tag": "forge:ingots/gold"}, "R": {"tag": "forge:dusts/redstone"}, "F": {"item": "bsp_weapons:field_coil"}, "E": {"item": "bsp_weapons:emitter"}}, "bsp_weapons:speed_upgrade")),
        # D710, D822: the turret's base, a Core of any tier between a redstone block and a hopper, two Servo Motors beside it and four Turret Plates
        ("turret_base", shaped(["PRP", "MCM", "PHP"], {"P": {"item": "bsp_weapons:turret_plate"}, "M": {"item": "bsp_weapons:servo_motor"}, "R": {"tag": "forge:storage_blocks/redstone"}, "C": {"item": "bsp_weapons:weapon_core"}, "H": {"item": "minecraft:hopper"}}, "bsp_weapons:turret_base")),
        # D876: the hidden turret bases, the small one round a Turret Base, the large one round a small one and a Control Board
        ("small_hidden_base", shaped(["PMP", "PTP", "PMP"], {"P": {"item": "bsp_weapons:turret_plate"}, "M": {"item": "bsp_weapons:servo_motor"}, "T": {"item": "bsp_weapons:turret_base"}}, "bsp_weapons:small_hidden_base")),
        ("deployment_upgrade", shaped(["GMG", "RPR", "GMG"], {"G": {"tag": "forge:ingots/gold"}, "R": {"tag": "forge:dusts/redstone"}, "M": {"item": "bsp_weapons:servo_motor"}, "P": {"item": "bsp_weapons:turret_plate"}}, "bsp_weapons:deployment_upgrade")),
        ("detection_upgrade", shaped(["GEG", "ABA", "GEG"], {"G": {"tag": "forge:ingots/gold"}, "A": {"tag": "forge:gems/amethyst"}, "E": {"item": "bsp_weapons:emitter"}, "B": {"item": "bsp_weapons:control_board"}}, "bsp_weapons:detection_upgrade")),
        ("large_hidden_base", shaped(["PBP", "MSM", "PPP"], {"P": {"item": "bsp_weapons:turret_plate"}, "B": {"item": "bsp_weapons:control_board"}, "M": {"item": "bsp_weapons:servo_motor"}, "S": {"item": "bsp_weapons:small_hidden_base"}}, "bsp_weapons:large_hidden_base")),
        # D935: the one for Siege turrets, round a large one
        ("siege_hidden_base", shaped(["PBP", "MLM", "PMP"], {"P": {"item": "bsp_weapons:turret_plate"}, "B": {"item": "bsp_weapons:control_board"}, "M": {"item": "bsp_weapons:servo_motor"}, "L": {"item": "bsp_weapons:large_hidden_base"}}, "bsp_weapons:siege_hidden_base")),
        # D772, D822: the AI block, a Tier II Core between an observer and a comparator, two Control Boards beside it and four Turret Plates
        ("turret_ai", shaped(["POP", "BCB", "PRP"], {"P": {"item": "bsp_weapons:turret_plate"}, "B": {"item": "bsp_weapons:control_board"}, "O": {"item": "minecraft:observer"}, "C": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 2}}, "R": {"item": "minecraft:comparator"}}, "bsp_weapons:turret_ai")),
        # D773: six turret cables from five steel, a lapis lazuli and three redstone
        ("turret_wrench", shaped(["S S", "RC ", " S "], {"S": {"tag": "forge:ingots/steel"}, "C": {"item": "bsp_weapons:weapon_core"}, "R": {"tag": "forge:dusts/redstone"}}, "bsp_weapons:turret_wrench")),  # D788
        ("turret_cable", shaped(["SLS", "RRR", "SSS"], {"S": {"tag": "forge:ingots/steel"}, "L": {"tag": "forge:gems/lapis"}, "R": {"tag": "forge:dusts/redstone"}}, "bsp_weapons:turret_cable", 6)),
        # D822: the Turret Controller Hub, a Tier II Core between two Control Boards under three panes, a comparator and two Turret Plates below; and its three upgrades
        ("turret_hub", shaped(["GGG", "BCB", "PRP"], {"G": {"tag": "forge:glass_panes"}, "B": {"item": "bsp_weapons:control_board"}, "C": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 2}}, "P": {"item": "bsp_weapons:turret_plate"}, "R": {"item": "minecraft:comparator"}}, "bsp_weapons:turret_hub")),
        ("alarm_beacon", shaped(["PLP", "NBN", "PSP"], {"P": {"item": "bsp_weapons:turret_plate"}, "L": {"item": "minecraft:redstone_lamp"}, "N": {"item": "minecraft:note_block"}, "B": {"item": "bsp_weapons:control_board"}, "S": {"item": "bsp_weapons:servo_motor"}}, "bsp_weapons:alarm_beacon")),
        ("fold_out_alarm", shaped(["PSP", " A ", "PSP"], {"P": {"item": "bsp_weapons:turret_plate"}, "S": {"item": "bsp_weapons:servo_motor"}, "A": {"item": "bsp_weapons:alarm_beacon"}}, "bsp_weapons:fold_out_alarm")),
        ("wireless_upgrade", shaped(["LN", "EB"], {"L": {"item": "minecraft:lightning_rod"}, "N": {"item": "minecraft:ender_pearl"}, "E": {"item": "bsp_weapons:emitter"}, "B": {"item": "bsp_weapons:control_board"}}, "bsp_weapons:wireless_upgrade")),
        ("radius_upgrade", shaped(["ENE"], {"E": {"item": "bsp_weapons:emitter"}, "N": {"item": "minecraft:ender_pearl"}}, "bsp_weapons:radius_upgrade")),
        ("volley_upgrade", shaped(["PBP", "MCM", "PBP"], {"P": {"item": "bsp_weapons:turret_plate"}, "B": {"item": "bsp_weapons:control_board"}, "M": {"item": "bsp_weapons:servo_motor"}, "C": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 3}}}, "bsp_weapons:volley_upgrade")),
        ("weapon_enhancer", shaped(["TAT", "TWT", "TRT"], {"T": {"tag": "forge:ingots/tetrium"}, "A": {"item": "minecraft:amethyst_shard"}, "W": {"type": "forge:partial_nbt", "item": "bsp_weapons:weapon_core", "nbt": {"Tier": 2}}, "R": {"tag": "forge:storage_blocks/redstone"}}, "bsp_weapons:weapon_enhancer")),
    ]
    for name, p in PATTERNS.items():  # D102: a class's Engram from a Blank Engram and its signature material
        if "signature" in p:
            out.append((f"{name}_engram", fabricating("engram", p["signature"], {"item": f"bsp_weapons:{name}_engram"}, need("bsp_weapons:blank_engram", 1))))
    for tier, (material, extra) in CORE_RECIPES.items():
        out.append((f"weapon_core_{tier}", fabricating("core", material, {"item": "bsp_weapons:weapon_core", "nbt": "{Tier:%d}" % tier}, extra)))
    for name, c in CATALYSTS.items():  # D104, D116: two lapis and the ingredient
        out.append((name, fabricating("catalyst", need("forge:gems/lapis", 2), {"item": f"bsp_weapons:{name}"}, need(c["ingredient"], 1))))
    out.append(("heavy_slug", fabricating("round", need("forge:ingots/iron", 1), {"item": "bsp_weapons:heavy_slug", "count": 4}, need("forge:ingots/tetrium", 1))))  # D227
    # D557: two Blast Rockets from two Rocket Casings in MATERIAL filled with two Blast Powder in the second slot
    out.append(("blast_rocket", fabricating("round", need("bsp_weapons:rocket_casing", 2), {"item": "bsp_weapons:blast_rocket", "count": 2}, need("bsp_weapons:blast_powder", 2))))
    for name, signature in TURRET_SIGNATURES.items():  # D728: a turret's Engram, written as a weapon's
        out.append((f"{name}_engram", fabricating("engram", signature, {"item": f"bsp_weapons:{name}_engram"}, need("bsp_weapons:blank_engram", 1))))
    for name, (made, *needs) in COMPONENTS.items():  # D820: what the Component Factory makes, each found by its name
        out.append((f"component/{name}", {"type": "bsp_weapons:component", "ingredients": [need(i, n) for i, n in needs], "result": {"item": f"bsp_weapons:{name}", "count": made}}))
    out.append(("turret_round", fabricating("round", need("forge:ingots/iron", 1), {"item": "bsp_weapons:turret_round", "count": 16}, need("minecraft:gunpowder", 1))))  # D710, D736
    out.append(("siege_shell", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["ITI", " M ", "ITI"], "key": {"I": {"tag": "forge:ingots/iron"}, "T": {"item": "minecraft:tnt"}, "M": {"tag": "forge:ingots/charged_magnatite"}}, "result": {"item": "bsp_weapons:siege_shell", "count": 2}}))  # D918
    out.append(("energy_round", fabricating("round", need("forge:ingots/iron", 1), {"item": "bsp_weapons:energy_round", "count": 8}, need("forge:dusts/redstone", 1))))  # D104, D117
    # D460, D477: four Arc Grenades from four Charged Magnatite and four redstone, with the grenade's Engram in the catalyst slot, kept
    out.append(("arc_grenade", {**fabricating("grenade", need("forge:ingots/charged_magnatite", 4), {"item": "bsp_weapons:arc_grenade", "count": 4}, need("forge:dusts/redstone", 4)), "engram": "bsp_weapons:arc_grenade_engram"}))
    # D478: its Engram is written like a weapon's, from a Blank Engram and four Charged Magnatite
    out.append(("arc_grenade_engram", fabricating("engram", need("forge:ingots/charged_magnatite", 4), {"item": "bsp_weapons:arc_grenade_engram"}, need("bsp_weapons:blank_engram", 1))))
    # D671: four Plasma Grenades from four Charged Magnatite and 8,000 mB of plasma, with their own Engram in the catalyst slot, kept; the Engram as the Arc Grenade's
    out.append(("plasma_grenade", {**fabricating("grenade", need("forge:ingots/charged_magnatite", 4), {"item": "bsp_weapons:plasma_grenade", "count": 4}, plasma=8000), "engram": "bsp_weapons:plasma_grenade_engram"}))
    out.append(("plasma_grenade_engram", fabricating("engram", need("forge:ingots/charged_magnatite", 4), {"item": "bsp_weapons:plasma_grenade_engram"}, need("bsp_weapons:blank_engram", 1))))
    return out


# the recipe book shows a crafting recipe once the player has held one of these (the game's own recipes work the same way)
# a list is what the player must hold, every entry at once
UNLOCKS = {
    "test_dummy": [{"items": ["minecraft:armor_stand", "minecraft:hay_block"]}],
    "range_target": [{"items": ["minecraft:target"]}],
    "weapon_fabricator": [{"items": ["minecraft:piston"]}],
    "weapon_assembler": [{"items": ["bsp_weapons:weapon_core"]}],
    "weapon_enhancer": [{"tag": "forge:ingots/tetrium"}],
    "turret_assembler": [{"tag": "forge:ingots/tetrium"}],
    "component_factory": [{"items": ["bsp_weapons:turret_assembler"]}],
    "second_line": [{"items": ["bsp_weapons:component_factory"]}],
    "speed_upgrade": [{"items": ["bsp_weapons:component_factory"]}],
    "turret_base": [{"items": ["bsp_weapons:turret_assembler"]}],
    "turret_ai": [{"items": ["bsp_weapons:turret_base"]}],
    "small_hidden_base": [{"items": ["bsp_weapons:turret_base"]}],
    "large_hidden_base": [{"items": ["bsp_weapons:small_hidden_base"]}],
    "siege_hidden_base": [{"items": ["bsp_weapons:large_hidden_base"]}],
    "deployment_upgrade": [{"items": ["bsp_weapons:small_hidden_base"]}],
    "detection_upgrade": [{"items": ["bsp_weapons:small_hidden_base"]}],
    "turret_cable": [{"items": ["bsp_weapons:turret_ai"]}],
    "turret_wrench": [{"items": ["bsp_weapons:turret_base"]}],
    "turret_hub": [{"items": ["bsp_weapons:turret_ai"]}],
    "alarm_beacon": [{"items": ["bsp_weapons:turret_base"]}],
    "fold_out_alarm": [{"items": ["bsp_weapons:alarm_beacon"]}],
    "wireless_upgrade": [{"items": ["bsp_weapons:turret_hub"]}],
    "radius_upgrade": [{"items": ["bsp_weapons:turret_hub"]}],
    "volley_upgrade": [{"items": ["bsp_weapons:turret_hub"]}],
    "faraday_warden": [{"tag": "forge:ingots/illyrium"}],
    "grounding_charm": [{"items": ["minecraft:nether_star"]}],
    "damping_ring_1": [{"items": ["bsp_weapons:faraday_warden"]}],
    "damping_ring_2": [{"items": ["bsp_weapons:faraday_warden"]}],
    "damping_ring_3": [{"items": ["bsp_weapons:faraday_warden"]}],
    "blank_engram": [{"tag": "forge:ingots/iron"}, {"tag": "forge:dusts/redstone"}],
    "blank_job_card": [{"items": ["minecraft:paper"]}],
    "job_card_wipe": [{"items": ["bsp_weapons:job_card"]}],
    "rocket_casing": [{"tag": "forge:ingots/steel"}],
    "blast_powder": [{"items": ["minecraft:gunpowder"]}],
}


def unlocks():
    d = OUT.parent / "advancements/recipes/misc"
    if d.exists():
        shutil.rmtree(d)
    d.mkdir(parents=True)
    for name, items in UNLOCKS.items():
        recipe = f"bsp_weapons:{name}"
        (d / f"{name}.json").write_text(json.dumps({
            "parent": "minecraft:recipes/root",
            "criteria": {
                "has_item": {"trigger": "minecraft:inventory_changed", "conditions": {"items": items}},
                "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": recipe}},
            },
            "requirements": [["has_item", "has_the_recipe"]],
            "rewards": {"recipes": [recipe]},
            "sends_telemetry_event": False,
        }, indent=2) + "\n")
    print(f"recipe unlocks: {len(UNLOCKS)}")


def write(folder, items, root=None):
    d = (root or OUT) / folder
    if d.exists():
        shutil.rmtree(d)
    d.mkdir(parents=True)
    for name, data in sorted(items):
        (d / f"{name}.json").parent.mkdir(exist_ok=True)
        (d / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n")
    print(f"{folder}: {len(items)}")


# ---- engrams in chest loot (D17, D32): two global loot modifiers of type bsp_weapons:engrams. The ordinary one adds to every
# table whose path holds "chests/", whatever mod it is from; the rare one to strongholds, bastions and end cities, which the
# ordinary one leaves alone. The chances are in the server config. chests/engrams is a loot table of our own for packs that
# hand engrams out through another mod instead (docs/LOOT.md); neither modifier adds to it. ----------------------------------
RARE_TABLES = ["minecraft:chests/stronghold_*", "minecraft:chests/bastion_*", "minecraft:chests/end_city_treasure", "betterstrongholds:chests/*"]


# D191: how likely each class's Engram is against the others when a chest gives one: the rifle's half as likely as the pistol's
LOOT_WEIGHT = {"laser_pistol": 2, "pulse_repeater_rifle": 1, "longshot_lance": 1, "mag_driver": 1, "arc_disruptor": 1, "siege_launcher": 1}  # D331, D530: at the Lance's chance
# D213: the classes whose Engram the ordinary chests never hold; the rare chests' rule and the mod's own table do
RARE_ONLY = {"longshot_lance", "mag_driver", "arc_disruptor", "arc_grenade", "plasma_grenade", "siege_launcher", "anti_personnel_turret"}  # D389, D530: at the Lance's chance
# the Engrams that open a Fabricator job rather than a weapon class (D477), drawn from the same chests
JOB_ENGRAMS = ["arc_grenade", "plasma_grenade"]
# and a turret's, which the Turret Assembler builds from (D795)
TURRET_ENGRAMS = ["anti_personnel_turret", "siege_turret"]
LOOT_WEIGHT["arc_grenade"] = 1  # D460: in the rare chests at the Arc Disruptor's chance
LOOT_WEIGHT["plasma_grenade"] = 1  # D671: at the Arc Grenade's chance
LOOT_WEIGHT["anti_personnel_turret"] = 1  # D795: at the Lance's chance
LOOT_WEIGHT["siege_turret"] = 1  # D924: in the ordinary chests too


def fixed_blocks():
    # nothing that moves blocks takes half a turret or half a machine along (Create, spatial storage and others ask this tag)
    tag = Path(__file__).resolve().parent.parent / "src/main/resources/data/forge/tags/blocks/relocation_not_supported.json"
    tag.parent.mkdir(parents=True, exist_ok=True)
    tag.write_text(json.dumps({"replace": False, "values": [f"bsp_weapons:{b}" for b in ("turret_base", "turret_body", "turret_ai", "turret_assembler", "turret_assembler_part", "component_factory", "component_factory_part", "turret_hub", "turret_hub_part", "small_hidden_base", "large_hidden_base", "siege_hidden_base", "alarm_beacon", "fold_out_alarm", "siege_turret")]}, indent=2) + "\n")


def loot_modifiers():
    data = Path(__file__).resolve().parent.parent / "src/main/resources/data"
    names = list(PATTERNS) + JOB_ENGRAMS + TURRET_ENGRAMS
    engrams = [f"bsp_weapons:{name}_engram" for name in names]
    weights = [LOOT_WEIGHT[name] for name in names]
    mods = data / "bsp_weapons/loot_modifiers"
    mods.mkdir(parents=True, exist_ok=True)
    (mods / "engrams_common.json").write_text(json.dumps({
        "type": "bsp_weapons:engrams", "conditions": [], "rare": False, "contains": "chests/", "except": RARE_TABLES + ["bsp_weapons:*"], "engrams": engrams, "weights": [0 if name in RARE_ONLY else LOOT_WEIGHT[name] for name in names]}, indent=2) + "\n")
    (mods / "engrams_rare.json").write_text(json.dumps({
        "type": "bsp_weapons:engrams", "conditions": [], "rare": True, "tables": RARE_TABLES, "engrams": engrams, "weights": weights}, indent=2) + "\n")
    forge = data / "forge/loot_modifiers"
    forge.mkdir(parents=True, exist_ok=True)
    (forge / "global_loot_modifiers.json").write_text(json.dumps({"replace": False, "entries": ["bsp_weapons:engrams_common", "bsp_weapons:engrams_rare"]}, indent=2) + "\n")
    chests = data / "bsp_weapons/loot_tables/chests"
    chests.mkdir(parents=True, exist_ok=True)
    (chests / "engrams.json").write_text(json.dumps({
        "type": "minecraft:chest",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": e, "weight": w} for e, w in zip(engrams, weights)] + [{"type": "minecraft:empty", "weight": 9 * sum(weights)}]}],
    }, indent=2) + "\n")
    print("loot modifiers: 2 (+ the list in data/forge, + chests/engrams)")


LOOT = Path(__file__).resolve().parent.parent / "src/main/resources/data/bsp_weapons/loot_tables/blocks"


EMP_PROOF = ['bsp_core:shatter_totem', 'bsp_core:anti_totem', 'bsp_core:decoy_totem', 'bsp_core:demo_totem', 'bsp_core:plasma_injector', 'bsp_core:totem_projector', 'bsp_core:projector_base', 'bsp_core:plasma_extractor', 'bsp_core:plasma_interface', 'bsp_core:plasma_repeater', 'bsp_core:plasma_valve', 'bsp_core:plasma_battery_1', 'bsp_core:plasma_battery_2', 'bsp_core:plasma_battery_3', 'bsp_core:plasma_battery_4']

# an Induction Matrix is reached through its port alone: its cells and providers are inside it, and its casing holds nothing
BATTERIES = ['mekanism:basic_energy_cube', 'mekanism:advanced_energy_cube', 'mekanism:elite_energy_cube', 'mekanism:ultimate_energy_cube', 'mekanism:creative_energy_cube', 'mekanism:induction_port', 'evolvedmekanism:overclocked_energy_cube', 'evolvedmekanism:quantum_energy_cube', 'evolvedmekanism:dense_energy_cube', 'evolvedmekanism:multiversal_energy_cube', 'thermal:energy_cell', 'powah:energy_cell_starter', 'powah:energy_cell_basic', 'powah:energy_cell_hardened', 'powah:energy_cell_blazing', 'powah:energy_cell_niotic', 'powah:energy_cell_spirited', 'powah:energy_cell_nitro', 'powah:energy_cell_creative', 'powah:ender_cell_starter', 'powah:ender_cell_basic', 'powah:ender_cell_hardened', 'powah:ender_cell_blazing', 'powah:ender_cell_niotic', 'powah:ender_cell_spirited', 'powah:ender_cell_nitro', 'enderio:basic_capacitor_bank', 'enderio:advanced_capacitor_bank', 'enderio:vibrant_capacitor_bank', 'rftoolspower:cell1', 'rftoolspower:cell2', 'rftoolspower:cell3', 'rftoolspower:dimensionalcell_simple', 'rftoolspower:dimensionalcell', 'rftoolspower:dimensionalcell_advanced', 'rftoolspower:dimensionalcell_creative', 'fluxnetworks:basic_flux_storage', 'fluxnetworks:herculean_flux_storage', 'fluxnetworks:gargantuan_flux_storage', 'ae2:energy_cell', 'ae2:dense_energy_cell', 'ae2:creative_energy_cell', 'ae2:controller', 'megacells:mega_energy_cell', 'electrodynamics:batterybox', 'electrodynamics:lithiumbatterybox', 'electrodynamics:carbynebatterybox', 'createaddition:accumulator', 'createaddition:modular_accumulator', 'integrateddynamics:energy_battery', 'integrateddynamics:energy_battery_creative', 'wormhole:basic_energy_cell', 'wormhole:advanced_energy_cell', 'wormhole:creative_energy_cell', 'nuclearscience:quantumcapacitor', 'railcraft:nickel_iron_battery', 'railcraft:nickel_zinc_battery', 'railcraft:zinc_carbon_battery', 'railcraft:zinc_silver_battery']


# D484, D485: the pack's energy cables, each read in its jar to offer Forge energy (Mekanism's are known by their kind as
# well, so an addon's tiers need no line). A burst stops the nearest 256 in reach on top of its 64 machines and drains
# none; a block also in emp_proof or batteries is never a cable.
# Left out: endpoints that keep a store (Flux Plug and Point, Crafts & Additions' connectors, XNet's connectors) are
# machines (D486); Electrodynamics' wires carry Voltaic's own energy, not Forge's
CABLES = ['mekanism:basic_universal_cable', 'mekanism:advanced_universal_cable', 'mekanism:elite_universal_cable', 'mekanism:ultimate_universal_cable', 'evolvedmekanism:overclocked_universal_cable', 'evolvedmekanism:quantum_universal_cable', 'evolvedmekanism:dense_universal_cable', 'evolvedmekanism:multiversal_universal_cable', 'evolvedmekanism:creative_universal_cable', 'thermal:energy_duct', 'powah:energy_cable_starter', 'powah:energy_cable_basic', 'powah:energy_cable_hardened', 'powah:energy_cable_blazing', 'powah:energy_cable_niotic', 'powah:energy_cable_spirited', 'powah:energy_cable_nitro', 'enderio:conduit']


def main():
    LOOT.mkdir(parents=True, exist_ok=True)
    (LOOT / "weapon_assembler.json").write_text(json.dumps({
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_weapons:weapon_assembler"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    }, indent=2) + "\n")
    (LOOT / "weapon_enhancer.json").write_text(json.dumps({
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_weapons:weapon_enhancer"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    }, indent=2) + "\n")
    (LOOT / "turret_assembler.json").write_text(json.dumps({
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_weapons:turret_assembler"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    }, indent=2) + "\n")
    (LOOT / "turret_base.json").write_text(json.dumps({
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_weapons:turret_base"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    }, indent=2) + "\n")
    for name in ("turret_ai", "turret_cable", "component_factory", "turret_hub", "alarm_beacon", "fold_out_alarm"):
        (LOOT / f"{name}.json").write_text(json.dumps({
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"bsp_weapons:{name}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        }, indent=2) + "\n")
    for name in ("small_hidden_base", "large_hidden_base", "siege_hidden_base"):  # every space is the same block; the main one alone drops it
        (LOOT / f"{name}.json").write_text(json.dumps({
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"bsp_weapons:{name}"}], "conditions": [{"condition": "minecraft:survives_explosion"}, {"condition": "minecraft:block_state_property", "block": f"bsp_weapons:{name}", "properties": {"part": "0"}}]}],
        }, indent=2) + "\n")
    (LOOT / "weapon_fabricator.json").write_text(json.dumps({
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_weapons:weapon_fabricator"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    }, indent=2) + "\n")
    (LOOT / "range_target.json").write_text(json.dumps({
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_weapons:range_target"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    }, indent=2) + "\n")
    (LOOT / "faraday_warden.json").write_text(json.dumps({
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "bsp_weapons:faraday_warden"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    }, indent=2) + "\n")
    # D299: the Range Target is mined with a pickaxe, any pickaxe; so are the machines and their second halves, which ask for
    # the right tool and dropped nothing while no tag named one
    mineable = Path(__file__).resolve().parent.parent / "src/main/resources/data/minecraft/tags/blocks/mineable"
    mineable.mkdir(parents=True, exist_ok=True)
    (mineable / "pickaxe.json").write_text(json.dumps({"replace": False, "values": ["bsp_weapons:range_target", "bsp_weapons:faraday_warden"] + [f"bsp_weapons:{b}" for b in (
        "weapon_assembler", "weapon_assembler_part", "weapon_enhancer", "weapon_enhancer_top", "weapon_fabricator", "weapon_fabricator_console", "turret_assembler", "turret_assembler_part", "component_factory", "component_factory_part", "turret_hub", "turret_hub_part", "turret_base", "turret_body", "turret_ai", "turret_cable", "small_hidden_base", "large_hidden_base", "siege_hidden_base", "alarm_beacon", "fold_out_alarm", "siege_turret")]}, indent=2) + "\n")
    print("loot_tables: 8 (+1 mining tag)")
    dt = OUT.parent / "damage_type"
    dt.mkdir(parents=True, exist_ok=True)
    for name in ("laser", "slug", "rail", "turret"):  # the lance of an energy weapon; the slug of a projectile weapon (D204); the Mag Driver's (D331); a turret's shot
        (dt / f"{name}.json").write_text(json.dumps({"message_id": f"bsp_weapons.{name}", "exhaustion": 0.1, "scaling": "when_caused_by_living_non_player"}, indent=2) + "\n")
    # the pierced share skips armour by the maths in Damage, so the type itself bypasses armour; Projectile Protection applies
    tags = Path(__file__).resolve().parent.parent / "src/main/resources/data/minecraft/tags/damage_type"
    tags.mkdir(parents=True, exist_ok=True)
    # D389: an EMP's pulse, and a shock whose shooter has gone. Armour counts against both whole, so neither bypasses it
    for name in ("emp", "emp_shock"):
        (dt / f"{name}.json").write_text(json.dumps({"message_id": f"bsp_weapons.{name}", "exhaustion": 0.1, "scaling": "when_caused_by_living_non_player"}, indent=2) + "\n")
    # D11, D523: the Siege Launcher's blast. Armour counts against it whole and Blast Protection softens it, as for any explosion
    (dt / "blast.json").write_text(json.dumps({"message_id": "bsp_weapons.blast", "exhaustion": 0.1, "scaling": "when_caused_by_living_non_player"}, indent=2) + "\n")
    # D11, D680, D689: a Plasma Grenade's burst, a blast under its own name; its pool, which nothing worn counts against and which does
    # not push whoever it burns; and a pool whose thrower has gone
    # a Siege turret's shell: the same under its own name
    for name in ("plasma", "plasma_pool", "plasma_spill", "siege"):
        (dt / f"{name}.json").write_text(json.dumps({"message_id": f"bsp_weapons.{name}", "exhaustion": 0.1, "scaling": "when_caused_by_living_non_player"}, indent=2) + "\n")
    pools = ["bsp_weapons:plasma_pool", "bsp_weapons:plasma_spill"]
    for tag in ("bypasses_enchantments", "no_impact"):
        (tags / f"{tag}.json").write_text(json.dumps({"replace": False, "values": pools}, indent=2) + "\n")
    for tag in ("bypasses_armor", "is_projectile", "bypasses_cooldown"):
        # an EMP's two kinds are told from a refused hit by whether they hurt, so they too land whatever was hit a moment before; so does a blast
        values = ["bsp_weapons:laser", "bsp_weapons:slug", "bsp_weapons:rail", "bsp_weapons:turret"] + (["bsp_weapons:emp", "bsp_weapons:emp_shock", "bsp_weapons:blast", "bsp_weapons:plasma", "bsp_weapons:siege"] + pools if tag == "bypasses_cooldown" else pools if tag == "bypasses_armor" else [])
        (tags / f"{tag}.json").write_text(json.dumps({"replace": False, "values": values}, indent=2) + "\n")
    (tags / "is_explosion.json").write_text(json.dumps({"replace": False, "values": ["bsp_weapons:blast", "bsp_weapons:plasma", "bsp_weapons:siege"]}, indent=2) + "\n")
    # D379: what an EMP grounds or empties on a Disrupted player. Other mods' items are optional entries, so the tags load without them
    item_tags = OUT.parent / "tags" / "items"
    item_tags.mkdir(parents=True, exist_ok=True)
    for tag, ids in (("emp_grounded", ("create_jetpack:jetpack", "create_jetpack:netherite_jetpack")),
                     ("emp_emptied", ("powersuits:powerarmor_head", "powersuits:powerarmor_torso", "powersuits:powerarmor_legs", "powersuits:powerarmor_feet", "powersuits:powerfist"))):
        (item_tags / f"{tag}.json").write_text(json.dumps({"replace": False, "values": [{"id": i, "required": False} for i in ids]}, indent=2) + "\n")
    # D557: what the Weapon Fabricator's MATERIAL slot takes besides ingots and gems (the Rocket Casing), and its second slot
    # besides dusts, ingots, gems and Blank Engrams (Blast Powder, and the gunpowder of a Turret Round). The second slot asks for forge:ingots, which
    # does not hold BSP-Core's metals (they have only their own forge:ingots/ tags), so those are named for it here and every other
    # machine's tag stays as it was. MATERIAL takes any weapon material by the material's own tag
    metals = [{"id": f"#forge:ingots/{name}", "required": False} for name in ("tetrium", "magnatite", "charged_magnatite", "illyrium")]
    (item_tags / "fabricator_materials.json").write_text(json.dumps({"replace": False, "values": ["bsp_weapons:rocket_casing"]}, indent=2) + "\n")
    (item_tags / "fabricator_extras.json").write_text(json.dumps({"replace": False, "values": ["bsp_weapons:blast_powder", "minecraft:gunpowder"] + sorted({t["extra"]["item"] for t in PART_TYPES.values() if "extra" in t}) + metals}, indent=2) + "\n")
    # D413, D416: Curios gives players no slot by itself, so this mod's data gives them one charm slot, and the Grounding Charm
    # goes in it by Curios' own tag. Without Curios the game reads neither file
    curios = OUT.parent / "curios" / "entities"
    curios.mkdir(parents=True, exist_ok=True)
    (curios / "charm.json").write_text(json.dumps({"entities": ["player"], "slots": ["charm"]}, indent=2) + "\n")
    curio_tags = OUT.parent.parent / "curios" / "tags" / "items"
    curio_tags.mkdir(parents=True, exist_ok=True)
    (curio_tags / "charm.json").write_text(json.dumps({"replace": False, "values": ["bsp_weapons:grounding_charm"]}, indent=2) + "\n")
    print("damage_type: 9 (+6 tags, +4 item tags); curios: 1 slot file, 1 tag")
    # D26: blocks no shot ever breaks, whatever the regions say; a datapack can add to it. BSP-Core's are named as optional
    # entries, so the tag loads without that mod's blocks too
    proof = Path(__file__).resolve().parent.parent / "src/main/resources/data/bsp_weapons/tags/blocks"
    proof.mkdir(parents=True, exist_ok=True)
    (proof / "shot_proof.json").write_text(json.dumps({"replace": False, "values": [
        {"id": "bsp_core:shatter_totem", "required": False}, {"id": "bsp_core:anti_totem", "required": False}, "bsp_weapons:range_target"]}, indent=2) + "\n")
    # D399: blocks no EMP stops or empties, whatever they hold: BSP-Core's totems, its Projector and its plasma blocks. A pack maker can add to it
    (proof / "emp_proof.json").write_text(json.dumps({"replace": False, "values": [{"id": i, "required": False} for i in EMP_PROOF] + ["bsp_weapons:faraday_warden"]}, indent=2) + "\n")  # D412: nor a Warden
    # D407, D426: the pack's energy storage blocks, which lose a tenth of what they hold to a burst where a machine loses all
    (proof / "batteries.json").write_text(json.dumps({"replace": False, "values": [{"id": i, "required": False} for i in BATTERIES]}, indent=2) + "\n")
    (proof / "cables.json").write_text(json.dumps({"replace": False, "values": [{"id": i, "required": False} for i in CABLES]}, indent=2) + "\n")
    # D779: every shot hurts a turret but these, which are thrown to do something else. A pack maker can add to it
    kinds = OUT.parent / "tags" / "entity_types"
    kinds.mkdir(parents=True, exist_ok=True)
    (kinds / "harmless_to_turrets.json").write_text(json.dumps({"replace": False, "values": [f"minecraft:{i}" for i in (
        "snowball", "egg", "ender_pearl", "eye_of_ender", "experience_bottle", "potion", "fishing_bobber", "llama_spit")]}, indent=2) + "\n")
    print("block tags: 4, entity tags: 1")
    loot_modifiers()
    fixed_blocks()
    write("bands", [(f"band_{n}", band(n)) for n in range(1, 6)])
    write("materials", MATERIALS)
    write("part_types", list(PART_TYPES.items()))
    write("patterns", list(PATTERNS.items()))
    write("augments", list(AUGMENTS.items()))
    write("catalysts", list(CATALYSTS.items()))
    write("turrets", list(TURRETS.items()))
    write("recipes", recipes(), root=OUT.parent)
    unlocks()


if __name__ == "__main__":
    main()
