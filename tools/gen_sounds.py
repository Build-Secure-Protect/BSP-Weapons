#!/usr/bin/env python3
"""Writes BSP-Weapons' sounds.json. Edit this script, never the output. Each of the mod's sound events (registry/ModSounds)
plays a sample the game already has, so a resource pack or a later version can give any of them its own recording;
tools/gen_lang.py writes the subtitles from the same table.

  python3 tools/gen_sounds.py && python3 tools/gen_lang.py
"""
import json
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_weapons/sounds.json"
MOD = "bsp_weapons"

# our event: (the game's event it plays, volume, pitch, subtitle)
SOUNDS = {
    "assembler_work": ("minecraft:block.piston.extend", 0.6, 1.5, "Assembler arms move"),
    "assembler_weld": ("minecraft:block.fire.extinguish", 0.3, 1.8, "Assembler welds"),
    "enhancer_work": ("minecraft:block.beacon.activate", 0.7, 1.3, "Enhancer spins up"),
    "enhancer_land": ("minecraft:block.amethyst_block.chime", 1.0, 1.0, "Enhancer fits a piece"),
    "fabricator_start": ("minecraft:block.beacon.power_select", 0.6, 1.4, "Fabricator starts"),
    "fabricator_done": ("minecraft:entity.experience_orb.pickup", 0.5, 0.7, "Fabricator finishes"),
    "weapon_fire": ("minecraft:entity.shulker.shoot", 0.7, 1.6, "Laser fires"),
    "weapon_overheat": ("minecraft:block.fire.extinguish", 0.8, 0.8, "Weapon overheats"),
    "weapon_charge": ("minecraft:block.beacon.activate", 0.6, 1.8, "Weapon charges"),
    "weapon_ready": ("minecraft:block.lever.click", 0.5, 1.9, "Weapon is charged"),
    # the Arc Grenade (D479): its tab flips as it leaves the hand; each blink beeps, higher as the fuse runs; it bursts
    "grenade_arm": ("minecraft:block.tripwire.click_on", 0.8, 1.6, "Grenade armed"),
    "grenade_beep": ("minecraft:block.note_block.bit", 0.6, 1.0, "Grenade beeps"),
    "emp_burst": ("minecraft:block.respawn_anchor.deplete", 1.0, 1.3, "EMP bursts"),
}


def main():
    data = {}
    for name, (sample, volume, pitch, _) in SOUNDS.items():
        data[name] = {
            "subtitle": f"subtitles.{MOD}.{name}",
            "sounds": [{"name": sample, "type": "event", "volume": volume, "pitch": pitch}],
        }
    OUT.write_text(json.dumps(data, indent=2) + "\n")
    print(f"{OUT.name}: {len(data)} sound events")


if __name__ == "__main__":
    main()
