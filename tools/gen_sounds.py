#!/usr/bin/env python3
"""Writes BSP-Weapons' sounds.json. Edit this script, never the output. Each of the mod's sound events (registry/ModSounds)
plays a sample the game already has, so a resource pack or a later version can give any of them its own recording;
tools/gen_lang.py writes the subtitles from the same table.

  python3 tools/gen_sounds.py && python3 tools/gen_lang.py
"""
import json
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_weapons/sounds.json"
MOD = "bsp_weapons"

# our event: (the game's event it plays, volume, pitch, subtitle[, the blocks it is heard to])
SOUNDS = {
    "assembler_work": ("minecraft:block.piston.extend", 0.6, 1.5, "Assembler arms move"),
    "assembler_weld": ("minecraft:block.fire.extinguish", 0.3, 1.8, "Assembler welds"),
    "enhancer_work": ("minecraft:block.beacon.activate", 0.7, 1.3, "Enhancer spins up"),
    "enhancer_land": ("minecraft:block.amethyst_block.chime", 1.0, 1.0, "Enhancer fits a piece"),
    "fabricator_start": ("minecraft:block.beacon.power_select", 0.6, 1.4, "Fabricator starts"),
    "fabricator_done": ("minecraft:entity.experience_orb.pickup", 0.5, 0.7, "Fabricator finishes"),
    "fabricator_punch": ("minecraft:block.tripwire.click_on", 0.7, 0.8, "Fabricator punches a card"),  # R7: at the bottom of WRITE's dip
    "weapon_fire": ("minecraft:entity.shulker.shoot", 0.7, 1.6, "Laser fires"),
    "weapon_overheat": ("minecraft:block.fire.extinguish", 0.8, 0.8, "Weapon overheats"),
    "weapon_charge": ("minecraft:block.beacon.activate", 0.6, 1.8, "Weapon charges"),
    "weapon_ready": ("minecraft:block.lever.click", 0.5, 1.9, "Weapon is charged"),
    # the Arc Grenade (D479): its tab flips as it leaves the hand; each blink beeps, higher as the fuse runs; it bursts
    "grenade_arm": ("minecraft:block.tripwire.click_on", 0.8, 1.6, "Grenade armed"),
    "grenade_beep": ("minecraft:block.note_block.bit", 0.6, 1.0, "Grenade beeps"),
    "emp_burst": ("minecraft:block.respawn_anchor.deplete", 1.0, 1.3, "EMP bursts"),
    # the Plasma Grenade (D678): a whine the client raises as the fuse runs, a deep thump heard to 64 blocks, and the pool's
    # crackle, played over and over from one place in it after another. All three samples are mono: the game does not quieten a
    # stereo one with distance
    "plasma_whine": ("minecraft:entity.guardian.attack", 1.0, 1.0, "Plasma Grenade whines"),
    "plasma_burst": (["minecraft:mob/warden/sonic_boom1", "minecraft:mob/warden/sonic_boom2", "minecraft:mob/warden/sonic_boom3", "minecraft:mob/warden/sonic_boom4"], 1.0, 0.7, "Plasma bursts", 64),
    "plasma_crackle": ("minecraft:block.fire.ambient", 1.0, 1.4, "Plasma crackles"),
    # the Siege Launcher (D549): a thump at launch heard to 48 blocks; a rising whistle in flight within 32 (the client raises
    # its pitch as it flies); a boom at the burst heard to 96; a click and a clunk for each rocket a reload takes in. A sound
    # heard further than the game's sixteen blocks names the game's sound files itself: a distance set on an entry that only
    # points at another event is not used, and each must be mono (mono() below)
    "launcher_fire": (["minecraft:fireworks/launch1"], 1.0, 0.55, "Siege Launcher thumps", 48),
    "rocket_whistle": (["minecraft:mob/guardian/attack_loop"], 1.0, 1.4, "Rocket whistles", 32),
    "blast_boom": (["minecraft:random/explode1", "minecraft:random/explode2", "minecraft:random/explode3", "minecraft:random/explode4"], 1.0, 0.7, "Blast booms", 96),
    "launcher_click": ("minecraft:block.lever.click", 0.6, 1.4, "Rocket clicks into the drum"),
    "launcher_clunk": ("minecraft:item.crossbow.loading_end", 0.7, 0.8, "Drum clunks round"),
    # the turrets (D793): a shot of each kind, heard about as far as a turret shoots, the Siege Bore's further; the head's motor,
    # a chirp as it finds someone, its power going and coming back, hits on its shield and its hull, its end, and the wrench's tap.
    # The shots, the motor and the chirp are played by each client, which hears only the nearest few (client/TurretNoise)
    "turret_laser": ([f"minecraft:entity/shulker/shoot{i}" for i in range(1, 5)], 0.7, 1.15, "Turret fires a laser", 48),
    "turret_cannon": (["minecraft:fireworks/blast1"], 0.9, 0.95, "Turret fires", 48),
    "turret_bore": (["minecraft:fireworks/largeblast1"], 1.0, 0.65, "Siege Bore thunders", 64),
    "turret_turn": ("minecraft:block.piston.contract", 0.22, 1.9, "Turret turns"),
    "turret_found": (["minecraft:note/bit"], 0.6, 1.7, "Turret finds a target", 24),
    "turret_power_down": ("minecraft:block.beacon.deactivate", 0.8, 1.5, "Turret loses power"),
    "turret_power_up": ("minecraft:block.beacon.activate", 0.7, 1.5, "Turret powers up"),
    "turret_shield_hit": ("minecraft:block.amethyst_block.hit", 1.0, 1.4, "Turret shield hit"),
    "turret_shield_break": ("minecraft:block.glass.break", 1.0, 0.7, "Turret shield breaks"),
    "turret_hit": ("minecraft:entity.iron_golem.damage", 0.5, 1.3, "Turret hit"),
    "turret_wreck": ([f"minecraft:random/explode{i}" for i in range(1, 5)], 0.8, 1.3, "Turret wrecked", 48),
    "turret_overheat": ("minecraft:block.fire.extinguish", 0.9, 0.6, "Turret overheats"),
    # the Component Factory (D826): the shutter that rolls up for a Second Line, and a weld now and then while it works
    "factory_shutter": ("minecraft:block.iron_trapdoor.open", 0.8, 0.7, "Factory shutter rolls"),
    "factory_weld": ("minecraft:block.fire.extinguish", 0.16, 1.9, "Component Factory welds"),
    # the Turret Controller Hub (D856): its pictures opening and closing, its controls taken, the next turret, a volley begun, an
    # order, an upgrade in or out, and a hum within four blocks, which each client plays for the nearest one (client/HubHum)
    "hub_on": ("minecraft:block.beacon.power_select", 0.5, 1.5, "Turret Hub powers up"),
    "hub_off": ("minecraft:block.beacon.deactivate", 0.6, 1.2, "Turret Hub powers down"),
    "hub_take": ("minecraft:item.armor.equip_netherite", 0.8, 0.8, "Turret controls taken"),
    "hub_next": ("minecraft:item.spyglass.use", 1.0, 0.9, "Turret changed"),
    "hub_volley": ("minecraft:block.piston.extend", 0.45, 0.7, "Volley lever thrown"),
    "hub_order": ("minecraft:block.note_block.hat", 0.7, 1.4, "Turret Hub clicks"),
    "hub_fit": ("minecraft:item.armor.equip_iron", 0.8, 0.8, "Upgrade clicks"),
    "hub_hum": (["minecraft:block/beacon/ambient"], 0.35, 0.6, "Turret Hub hums", 4),
    # the Siege turret (D919 to D922): its shot is heard as far as it shoots, and from 48 blocks on it is another, duller sound; the beam's
    # hum goes on for as long as it burns and climbs with its heat (client/SiegeNoise); it is heard unfolding within 32 blocks
    "siege_fire": (["minecraft:fireworks/largeblast1"], 1.0, 0.5, "Siege turret thunders", 128),
    "siege_fire_far": (["minecraft:fireworks/largeblast_far1"], 1.0, 0.55, "Siege turret thunders far off", 128),
    "siege_land": ([f"minecraft:random/explode{i}" for i in range(1, 5)], 1.0, 0.55, "Siege Shell bursts", 96),
    "siege_whistle": (["minecraft:mob/guardian/attack_loop"], 1.0, 1.0, "Siege Shell howls", 32),
    "siege_load": ("minecraft:block.anvil.land", 0.3, 0.5, "Siege turret loads"),
    "siege_beam_light": ([f"minecraft:block/beacon/power{i}" for i in range(1, 4)], 1.0, 0.8, "Siege beam lights", 48),
    "siege_beam": (["minecraft:mob/guardian/attack_loop"], 0.9, 0.7, "Siege beam burns", 48),
    "siege_beam_out": (["minecraft:block/beacon/deactivate"], 0.9, 1.1, "Siege beam goes out", 48),
    "siege_overheat": (["minecraft:random/fizz"], 1.0, 0.5, "Siege turret overheats", 48),
    "siege_groan": ([f"minecraft:block/grindstone/grindstone{i}" for i in range(1, 4)], 0.7, 0.5, "Siege turret groans", 32),
    "siege_stamp": (["minecraft:random/anvil_land"], 0.5, 0.5, "Siege turret stamps down", 32),
    "siege_lock": ([f"minecraft:block/iron_door/close{i}" for i in range(1, 5)], 1.0, 0.5, "Siege turret locks", 32),
    # a hidden turret base (D878): its doors drop, drag open and shut again, its lift climbs in three pulls and locks. Heavy, slow
    # metal and stone, heard within the game's sixteen blocks; each client plays them for the nearest few (client/HiddenBaseNoise)
    "hidden_unlatch": ("minecraft:block.iron_door.open", 0.9, 0.55, "Doors unlatch"),
    "hidden_slide": ("minecraft:block.grindstone.use", 0.55, 0.6, "Doors grind"),
    "hidden_lift": ("minecraft:block.piston.extend", 0.5, 0.6, "Lift climbs"),
    "hidden_lock": ("minecraft:block.anvil.land", 0.28, 0.6, "Lift locks"),
    "hidden_land": ("minecraft:block.iron_door.close", 1.0, 0.5, "Doors slam shut"),
    "hidden_fit": ("minecraft:item.armor.equip_iron", 0.8, 0.8, "Upgrade clicks"),
    # the two alarms (D885, D893): the four sirens, which client/AlarmSirens keeps going or strikes in time, heard within 32 blocks; the Fold-out Alarm's plates and lamp
    "alarm_wail": (["minecraft:mob/guardian/attack_loop"], 1.0, 1.0, "Alarm wails", 32),
    "alarm_klaxon": (["minecraft:note/didgeridoo"], 1.0, 1.0, "Alarm blares", 32),
    "alarm_two_tone": (["minecraft:note/bit"], 1.0, 1.0, "Alarm sounds high and low", 32),
    "alarm_bell": (["minecraft:note/bell"], 1.0, 0.6, "Alarm bell rings", 32),
    "alarm_open": ("minecraft:block.iron_trapdoor.open", 0.9, 0.7, "Alarm unfolds"),
    "alarm_rise": ("minecraft:block.piston.extend", 0.4, 1.1, "Alarm lamp rises"),
    "alarm_shut": ("minecraft:block.iron_trapdoor.close", 0.9, 0.65, "Alarm folds away"),
    "turret_wrench": ("minecraft:block.anvil.land", 0.22, 1.9, "Turret Wrench taps"),
}


ASSETS = Path.home() / ".gradle/caches/forge_gradle/assets"  # the game's own sounds, where the build keeps them


def mono(files):
    """The game quietens a sound with distance, and places it, only if its file has one channel: refuses any other. Says so when the files are not here to read."""
    indexes = sorted(ASSETS.glob("indexes/*.json"))
    if not indexes:
        print("not checked for one channel: the game's sounds are not in", ASSETS)
        return
    objects = json.loads(indexes[-1].read_text())["objects"]
    for f in files:
        digest = objects[f"minecraft/sounds/{f.removeprefix('minecraft:')}.ogg"]["hash"]
        head = (ASSETS / "objects" / digest[:2] / digest).read_bytes()[:256]
        channels = head[head.index(b"\x01vorbis") + 11]  # the identification header: its type and "vorbis", four bytes of version, then the channels
        if channels != 1:
            sys.exit(f"{f} has {channels} channels: it would be as loud at any distance")


def main():
    data = {}
    mono([f for sample, *_ in SOUNDS.values() if isinstance(sample, list) for f in sample])
    for name, (sample, volume, pitch, _, *reach) in SOUNDS.items():
        assert isinstance(sample, list) == bool(reach), f"{name}: a sound heard further names files and its distance, and only such a sound does"
        if isinstance(sample, list):  # the game's own files, heard as far as given
            sounds = [{"name": f, "volume": volume, "pitch": pitch, "attenuation_distance": reach[0]} for f in sample]
        else:
            sounds = [{"name": sample, "type": "event", "volume": volume, "pitch": pitch}]
        data[name] = {
            "subtitle": f"subtitles.{MOD}.{name}",
            "sounds": sounds,
        }
    OUT.write_text(json.dumps(data, indent=2) + "\n")
    print(f"{OUT.name}: {len(data)} sound events")


if __name__ == "__main__":
    main()
