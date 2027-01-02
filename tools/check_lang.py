#!/usr/bin/env python3
"""Checks the text: every key the code looks up exists in the language file, every data file that needs a name has one,
and no value breaks Minecraft's formatting. A missing key would show in game as the raw key, so it is caught here.

  python3 tools/gen_lang.py && python3 tools/check_lang.py
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "src/main/java/com/mrgregles/bsp_weapons"
LANG = ROOT / "src/main/resources/assets/bsp_weapons/lang/en_us.json"
DATA = ROOT / "src/main/resources/data/bsp_weapons/weapons"
SOUNDS = ROOT / "src/main/resources/assets/bsp_weapons/sounds.json"
MOD = "bsp_weapons"


def main():
    lang = json.loads(LANG.read_text())
    every = "\n".join(p.read_text() for p in SRC.rglob("*.java"))
    needed = set()
    # keys written whole: translatable("item.bsp_weapons.x")
    needed |= set(re.findall(r'translatable\("([a-z0-9_.]+)"\s*[,)]', every))
    # key bindings and their category, named whole where the binding is made
    needed |= set(re.findall(r'"(key\.[a-z0-9_.]+)"', every))
    # keys built from a prefix and an id: "tooltip." + MODID + ".part" -> the literal tail after the mod id
    for prefix, tail in re.findall(r'"([a-z]+)\." \+ BspWeapons\.MODID \+ "\.([a-z0-9_.]+)"', every):
        needed.add(f"{prefix}.{MOD}.{tail}")
    # ids from the data folders: every material, part type and stat needs a name
    for p in (DATA / "materials").glob("*.json"):
        needed.add(f"material.{MOD}.{p.stem}")
    for p in (DATA / "part_types").glob("*.json"):
        needed.add(f"item.{MOD}.{p.stem}")
    for stat in ("damage", "piercing", "range", "fire_rate", "charge_time", "capacity", "recharge", "spread", "zoom", "heat_cap", "block_damage", "ricochets", "durability", "disruption", "drain", "burst", "shot_speed", "blast_radius", "health", "turn_rate", "armour", "shield"):
        needed.add(f"stat.{MOD}.{stat}")
    for rarity in ("normal", "rare", "epic", "s"):
        needed.add(f"rarity.{MOD}.{rarity}")
    for key in ("core_tier", "core_slot", "core_slots", "part", "unknown_material", "stock_round", "stock_rounds"):
        needed.add(f"tooltip.{MOD}.{key}")
    for p in (DATA / "catalysts").glob("*.json"):
        needed.add(f"item.{MOD}.{p.stem}")
    for p in (DATA / "patterns").glob("*.json"):
        needed.add(f"item.{MOD}.{p.stem}")
        needed.add(f"item.{MOD}.{p.stem}_engram")
    for kind in ("engram", "core", "barrel", "cell", "grip", "optic", "stock", "warhead", "roll", "weapon", "part", "chip_in", "repair", "book", "material", "extra", "blank", "plasma", "out"):
        needed.add(f"slot.{MOD}.{kind}")
    for block in ("weapon_assembler", "weapon_assembler_part", "weapon_enhancer", "weapon_enhancer_top", "weapon_fabricator", "weapon_fabricator_console", "range_target", "faraday_warden", "turret_assembler", "turret_assembler_part", "turret_base", "turret_body", "turret_ai", "turret_cable", "component_factory", "component_factory_part"):
        needed.add(f"block.{MOD}.{block}")
    for key in ("laser", "laser.item", "laser.player", "slug", "slug.item", "slug.player", "rail", "rail.item", "rail.player", "turret", "turret.item", "turret.player", "emp", "emp.item", "emp.player", "emp_shock", "emp_shock.player", "blast", "blast.item", "blast.player",
                "plasma", "plasma.item", "plasma.player", "plasma_pool", "plasma_pool.item", "plasma_pool.player", "plasma_spill", "plasma_spill.player"):
        needed.add(f"death.attack.{MOD}.{key}")
    for key in ("disrupted", "shocked"):
        needed.add(f"effect.{MOD}.{key}")
    needed.add(f"item.{MOD}.energy_round")
    needed.add(f"item.{MOD}.heavy_slug")
    needed.add(f"item.{MOD}.blast_rocket")
    needed.add(f"item.{MOD}.rocket_casing")
    needed.add(f"item.{MOD}.blast_powder")
    needed.add(f"item.{MOD}.turret_round")
    for p in (DATA / "turrets").glob("*.json"):
        needed.add(f"item.{MOD}.{p.stem}_engram")
    # a turret part's lines are built as at + ".turret_x" in item/PartItem
    needed |= {f"tooltip.{MOD}.{k}" for k in re.findall(r'translatable\(at \+ "\.([a-z_]+)"', every)}
    # the Turret Wrench's words over the hand are asked for by their last part in client/WrenchClient
    needed |= {f"gui.{MOD}.turret_wrench.{k}" for k in ("turn", "take_turret", "take_base", "wait", "whole", "no_turret", "missing", "uses", "mode.turn", "mode.pick_up", "mode.repair")}
    needed |= {f"tooltip.{MOD}.turret_wrench.{k}" for k in ("mode", "use", "wheel")} | {f"item.{MOD}.turret_wrench", f"entity.{MOD}.turret_wreck", f"tooltip.{MOD}.chassis_wear"}
    for shot in ("heavy_slug", "laser_bolt", "turret_shot", "plasma_grenade", "plasma_pool"):
        needed.add(f"entity.{MOD}.{shot}")  # a kill whose shooter has gone names the shot
    for key in (f"item.{MOD}.test_dummy", f"entity.{MOD}.test_dummy", f"message.{MOD}.dummy_limit", f"source.{MOD}.inFire", f"source.{MOD}.magic",
                f"plate.{MOD}.idle", f"plate.{MOD}.hit", f"plate.{MOD}.hits", f"plate.{MOD}.in_all", f"plate.{MOD}.down", f"plate.{MOD}.unarmoured", f"plate.{MOD}.per_second",
                f"plate.{MOD}.shoot", f"plate.{MOD}.unread", f"plate.{MOD}.block", f"plate.{MOD}.signal", f"plate.{MOD}.from"):
        needed.add(key)
    for p in (DATA / "augments").glob("*.json"):
        needed.add(f"augment.{MOD}.{p.stem}")
    for kind in ("energy", "projectile", "thrown"):
        needed.add(f"kind.{MOD}.{kind}")
    needed.add(f"item.{MOD}.augment_chip")
    needed.add(f"item.{MOD}.augment_chip.named")
    # the enhancer's refusals are built as "enhance." + MODID + "." + key from Result.refused("key") and translatable(... ".key")
    needed |= {f"enhance.{MOD}.{k}" for k in re.findall(r'refus(?:ed|al)\("([a-z_]+)"', every)}
    needed |= {f"enhance.{MOD}.{k}" for k in re.findall(r'"enhance\." \+ BspWeapons\.MODID \+ "\.([a-z_]+)"', every)}
    for key in ("heat", "overheated", "reloading", "no_charge", "no_rounds", "disrupted"):
        needed.add(f"hud.{MOD}.{key}")
    # the fabricator's refusals are built as "fabricate." + MODID + "." + key from cannot("key"); part kinds as part_kind.<id>
    turret = "\n".join(p.read_text() for p in sorted((SRC / "turret").glob("*.java")) if not p.name.startswith(("TurretHub", "HiddenBase", "SiegeTurretBlock.")))
    others = "\n".join(p.read_text() for p in SRC.rglob("*.java") if p.parent.name != "turret")
    needed |= {f"fabricate.{MOD}.{k}" for k in re.findall(r'(?<!TurretAssembly\.)\bcannot\("([a-z_]+)"', others)}
    # the Turret Assembler's refusals are built the same way in turret/TurretAssembly, and its screen's words as words("tail")
    needed |= {f"message.{MOD}.turret_assembler.{k}" for k in re.findall(r'\bcannot\("([a-z_]+)"', turret) + re.findall(r'TurretAssembly\.cannot\("([a-z_]+)"', others)}
    screen = (SRC / "client/TurretAssemblerScreen.java").read_text()
    # a key chosen by a condition is written in the call or the row's line: every quoted word on such a line that is a key counts
    needed |= {f"gui.{MOD}.turret_assembler.{k}" for l in screen.splitlines() if "words(" in l for k in re.findall(r'"([a-z_]+)"', l.split(", ", 1)[1] if l.strip().startswith("row(") else l) if k not in ("item", "material")}
    needed |= {f"gui.{MOD}.turret_assembler.row.{k}" for l in screen.splitlines() if l.strip().startswith("row(") for k in re.findall(r'"([a-z_]+)"', l.split(", ")[0])}
    needed |= {f"gui.{MOD}.turret_assembler.slot.{k}" for k in re.findall(r'"([a-z]+)"', re.search(r"SLOT_NAMES = \{(.*?)\}", screen).group(1))}
    needed |= {f"hud.{MOD}.gunner.{k}" for k in ("overheated", "no_rounds", "no_power", "too_far", "end_of_turn", "undrawn", "let_go", "at_hub", "volley", "volley_empty")}
    # the base's refusals are says("key"), and its screen's words are named in words(...) or chosen on the lines of `say`
    needed |= {f"message.{MOD}.turret_base.{k}" for k in re.findall(r'(?<!TurretHubBlock\.)(?<!SiegeTurretBlock\.)\bsays\("([a-z_]+)"', turret)}
    siege = (SRC / "turret/SiegeTurretBlock.java").read_text(), (SRC / "turret/SiegeTurretBlockEntity.java").read_text()
    needed |= {f"message.{MOD}.siege_turret.{k}" for k in re.findall(r'(?<!TurretBaseBlock\.)\bsays\("([a-z_]+)"', siege[0]) + re.findall(r'SiegeTurretBlock\.says\("([a-z_]+)"', siege[1])}
    base = (SRC / "client/TurretBaseScreen.java").read_text()
    needed |= {f"gui.{MOD}.turret_base.{k}" for k in ["title"] + re.findall(r'words\("([a-z_]+)"', base) + re.findall(r'"([a-z_]+)"', re.search(r"String say = (.*?);", base, re.S).group(1))}
    needed |= {f"gui.{MOD}.turret_base.faces.{d}" for d in ("north", "south", "east", "west", "up", "down")}
    # the AI block's: its refusals from TurretAiBlock and the action packet, its screen's words by their quoted tails
    needed |= {f"message.{MOD}.turret_ai.{k}" for k in ["not_yours"] + re.findall(r'say\(player, "([a-z_]+)"', (SRC / "network/TurretAiActionPacket.java").read_text())}
    trays = (SRC / "client/TurretAiScreen.java").read_text()
    needed |= {f"gui.{MOD}.turret_ai.{k}" for k in ["title", "find", "type_name", "mode.0", "mode.1", "mode.2"] + [f"card.{c}" for c in ("you", "team", "allies", "friends", "others")] + [f"says.{c}" for c in ("team", "allies", "others")]}
    needed |= {f"gui.{MOD}.turret_ai.{k}" for l in trays.splitlines() if "words(" in l or "list(out" in l for k in re.findall(r'"([a-z_]+(?:\.[a-z_]+)?)"', l) if k not in ("others", "team", "allies", "you", "friends")}
    # the Component Factory's: the components and its two upgrades, its refusals says("key"), and its screen's words by their quoted tails
    factory = "\n".join(p.read_text() for p in sorted((SRC / "factory").glob("*.java")))
    floor = (SRC / "client/ComponentFactoryScreen.java").read_text()
    components = [k.lower() for k in re.findall(r"\b([A-Z]+_?[A-Z]*)\b(?=[,;])", re.search(r"enum TurretComponent \{(.*?;)", factory, re.S).group(1))]
    assert len(components) == 7, components
    needed |= {f"item.{MOD}.{k}" for k in components + ["second_line", "speed_upgrade"]} | {f"tooltip.{MOD}.{k}" for k in ("second_line", "speed_upgrade", "component_factory.use", "component_factory.place")}
    hub = "\n".join((SRC / f"turret/{n}.java").read_text() for n in ("TurretHubBlock", "TurretHubBlockEntity", "TurretAiBlockEntity"))
    needed |= {f"block.{MOD}.turret_hub", f"block.{MOD}.turret_hub_part", f"tooltip.{MOD}.turret_hub.use", f"tooltip.{MOD}.turret_hub.place"} | {f"{t}.{MOD}.{k}_upgrade" for t in ("item", "tooltip") for k in ("wireless", "radius", "volley")}
    needed |= {f"message.{MOD}.turret_hub.{k}" for k in ["no_room", "not_here", "no_answer", "no_ai", "lost", "hub_too_far", "too_far_to_see", "no_volley"] + re.findall(r'\bsays\("([a-z_]+)"', hub)}
    line = (SRC / "client/TurretHubScreen.java").read_text()
    needed |= {f"gui.{MOD}.turret_hub.{k}" for l in line.splitlines() if "words(" in l or "bar(" in l for k in re.findall(r'"([a-z_]+(?:\.[a-z_]+)?)"', l)} | {f"gui.{MOD}.turret_hub.title"}
    needed |= {f"message.{MOD}.component_factory.{k}" for k in re.findall(r'\bsays\("([a-z_]+)"', factory)}
    needed |= {f"gui.{MOD}.component_factory.{k}" for k in ["title"] + re.findall(r'words\("([a-z_.]+)"', floor) + re.findall(r'"([a-z_0-9]+)"', re.search(r"PORTS = \{(.*?)\}", floor).group(1))}
    needed.add(f"entity.{MOD}.turret_shot.nobody")
    needed |= {f"tooltip.{MOD}.turret.{k}" for k in re.findall(r'at \+ "([a-z_]+)"', (SRC / "item/TurretItem.java").read_text())}
    needed |= {f"item.{MOD}.anti_personnel_turret", f"jei.{MOD}.info.turret_assembler"}
    # the turret's base, AI block, cable and wrench: their pages, and the two lines ModItems.told builds from the block's name
    needed |= {f"jei.{MOD}.info.{t}" for t in ("turret_base", "turret_ai", "turret_wrench", "turret_hub", "hidden_base", "alarm", "component_factory")}
    needed |= {f"tooltip.{MOD}.{t}.{tail}" for t in ("turret_base", "turret_ai", "turret_cable") for tail in ("use", "place")}
    # the two alarms: their names, their two lines and what they say("key")
    needed |= {f"{t}.{MOD}.{b}{tail}" for b in ("alarm_beacon", "fold_out_alarm") for t, tail in (("block", ""), ("tooltip", ".use"), ("tooltip", ".place"))}
    alarm = "".join((SRC / f"alarm/{f}.java").read_text() for f in ("AlarmBlock", "AlarmBlockEntity"))
    needed |= {f"message.{MOD}.alarm.{k}" for k in re.findall(r'\bsays\((?:stopped\(\) \? )?"([a-z_]+)"', alarm)}
    screen = (SRC / "client/AlarmScreen.java").read_text()
    sirens = re.findall(r'"([a-z_]+)"', re.search(r"SIRENS = \{(.*?)\}", screen).group(1))
    own = re.sub(r'TurretBaseScreen\.words\("[a-z_]+"', "", screen)
    needed |= {f"gui.{MOD}.alarm.{k}" for k in re.findall(r'"([a-z_]+(?:\.[a-z_]+)?)"', own) if len(k) > 1} | {f"gui.{MOD}.alarm.{k}.like" for k in sirens}
    # the hidden turret bases: their names, their two lines and their refusals says("key")
    needed |= {f"{t}.{MOD}.{b}_hidden_base{tail}" for b in ("small", "large", "siege") for t, tail in (("block", ""), ("tooltip", ".use"), ("tooltip", ".place"))}
    needed |= {f"message.{MOD}.hidden_base.{k}" for k in re.findall(r'\bsays\("([a-z_]+)"', (SRC / "turret/HiddenBaseBlock.java").read_text())}
    for kind in ("core", "barrel", "cell", "grip", "optic", "stock", "warhead", "chassis", "turret_barrel", "bore", "feed", "drive", "sensor", "armour", "shield"):
        needed.add(f"part_kind.{MOD}.{kind}")
    needed.add(f"item.{MOD}.blank_engram")
    needed |= {f"item.{MOD}.blank_job_card", f"item.{MOD}.job_card"}  # the punch card's item names (D654)
    # the fabricator's tabs are built as "gui." + MODID + ".fabricator.tab." + tab.id(): a prefix ending in a dot names no key itself
    needed = {k for k in needed if not k.endswith(".")}
    for tab in ("parts", "chips", "engram", "more"):
        needed.add(f"gui.{MOD}.fabricator.tab.{tab}")
    # the PLAN tab's words are built as key("tail") in client/PlanTab
    for tail in re.findall(r'words\("([a-z_]+)"', (SRC / "client/PlanTab.java").read_text()):
        needed.add(f"gui.{MOD}.assembler.plan.{tail}")
    # the machines' information pages are built as "jei." + MODID + ".info." + the machine's item name
    for machine in ("weapon_assembler", "weapon_enhancer", "weapon_fabricator", "test_dummy", "range_target", "mag_driver", "arc_disruptor", "siege_launcher", "faraday_warden", "grounding_charm", "arc_grenade", "plasma_grenade", "job_card"):
        needed.add(f"jei.{MOD}.info.{machine}")
    for item in ("damping_ring_1", "damping_ring_2", "damping_ring_3", "grounding_charm", "arc_grenade", "arc_grenade_engram", "plasma_grenade", "plasma_grenade_engram"):
        needed.add(f"item.{MOD}.{item}")
    # every sound event the code registers has an entry in sounds.json (tools/gen_sounds.py), and every entry a subtitle
    sounds = json.loads(SOUNDS.read_text())
    registered = set(re.findall(r'\bsound\("([a-z_]+)"(?:\s*,[^)]*)?\)', (SRC / "registry/ModSounds.java").read_text()))  # a range may follow the name
    odd = 0
    for name in sorted(registered ^ set(sounds)):
        print("SOUND   ", name, "is registered without an entry in sounds.json" if name in registered else "is in sounds.json but not registered")
        odd += 1
    for name, entry in sounds.items():
        if entry.get("subtitle") != f"subtitles.{MOD}.{name}":
            print("SOUND   ", name, "has no subtitle of its own")
            odd += 1
        needed.add(f"subtitles.{MOD}.{name}")
    missing = sorted(k for k in needed if k not in lang)
    unused = sorted(k for k in lang if k not in needed and not k.startswith("itemGroup.") and k != f"{MOD}.name" and k != f"item.{MOD}.weapon_core")
    bad = 0
    for k, v in lang.items():
        if re.search(r"(?<!%)%(?!(\d+\$)?s|%)", v):  # %s, %1$s and %% are fine
            print("BAD %   ", k, repr(v), "(write %% for a percent sign)")
            bad += 1
    for k in missing:
        print("MISSING", k)
    for k in unused:
        print("unused ", k)
    print(f"{len(needed)} keys used, {len(missing)} missing, {len(unused)} unused")
    return 1 if missing or bad or odd else 0


if __name__ == "__main__":
    sys.exit(main())
