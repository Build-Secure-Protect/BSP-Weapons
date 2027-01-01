#!/usr/bin/env python3
"""Measures the screens' strings against the boxes they are drawn in, with Minecraft's own glyph widths (D123, Bug Log B1).
The mock-ups were drawn in a narrower pixel font, so a string that fitted there can overflow in the game; this fails the build
instead. Glyph widths come from the game's ascii.png in the Forge Gradle cache (space 4, every other glyph its last filled
column plus two, as the game measures); when the cache is missing the check is skipped with a note.

  python3 tools/gen_lang.py && python3 tools/check_text_widths.py
"""
import glob
import json
import os
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LANG = ROOT / "src/main/resources/assets/bsp_weapons/lang/en_us.json"
MOD = "bsp_weapons"
FONT_JAR = os.path.expanduser("~/.gradle/caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar")

# (lang key, sample arguments, the box's width in px, how many rows the screen gives it)
# the Rail (WeaponAssemblerScreen, 300 wide): title 150, keys w - 8, tabs 34, slot labels 40 (the optic's slot, which also reads WARHEAD, 44), one status or odds line of 160
# the Board (WeaponEnhancerScreen): title 140, keys w - 8, slot labels 36, one status line of 286, name 124
# the Catalogue (WeaponFabricatorScreen): title 123, tabs 36, slot labels 46, MAKE 34, price 68, need names 84, odds 162, status 162 x 2
BOXES = [
    # the plate over a Test Dummy (client/TestDummyRenderer, 112 wide with 6 a side): the count and what is right of it share a row of 100
    ("plate.idle", (), 100, 1), ("plate.hit", (), 34, 1), ("plate.hits", ("999",), 40, 1), ("plate.in_all", ("999.9",), 58, 1), ("plate.down", ("99.9",), 58, 1), ("plate.unarmoured", ("9999",), 100, 1), ("plate.per_second", (), 12, 1),
    # the plate over a Range Target (client/RangeTargetRenderer): the same width; Block and Signal share a row, the count (44) and the distance (56) another; a hit with no figure has that row to itself
    ("plate.shoot", (), 100, 1), ("plate.unread", (), 100, 1), ("plate.block", ("99.9",), 50, 1), ("plate.signal", ("15",), 50, 1), ("plate.from", ("99.9",), 56, 1), ("plate.from", ("999",), 56, 1),
    ("gui.assembler.title", (), 150, 1), ("gui.assembler.assemble", (), 52, 1), ("gui.assembler.take_apart", (), 122, 1),
    ("gui.assembler.build", (), 34, 1), ("gui.assembler.plan", (), 34, 1),
    # the PLAN tab, the Bench (client/PlanTab, 340 wide): half-scale strings in twice their box; the key 56
    ("gui.assembler.plan.tier", ("III",), 60, 1), ("gui.assembler.plan.firepower", (), 120, 1), ("gui.assembler.plan.firepower_sub", (), 120, 1),
    ("gui.assembler.plan.turn", (), 380, 1), ("gui.assembler.plan.trying", (), 380, 1), ("gui.assembler.plan.metal", (), 44, 1), ("gui.assembler.plan.band_n", ("5",), 60, 1),
    ("gui.assembler.plan.shown", ("25", "48", "86"), 160, 1), ("gui.assembler.plan.weapon_note", (), 640, 1), ("gui.assembler.plan.core_note", (), 640, 1), ("gui.assembler.plan.roll_note", (), 640, 1),
    ("gui.assembler.plan.fabricator_needs", (), 200, 1), ("gui.assembler.plan.not_complete", (), 200, 1), ("gui.assembler.plan.nothing_spent", (), 260, 1), ("gui.assembler.plan.from_build", (), 56, 1),
    ("gui.assembler.odds", ("70", "25", "5", "0"), 160, 1), ("gui.assembler.no_catalyst", (), 160, 1),
    ("slot.engram", (), 40, 1), ("slot.core", (), 40, 1), ("slot.barrel", (), 40, 1), ("slot.cell", (), 40, 1), ("slot.grip", (), 40, 1), ("slot.optic", (), 40, 1), ("slot.stock", (), 40, 1), ("slot.roll", (), 40, 1), ("slot.weapon", (), 36, 1), ("slot.part", (), 40, 1), ("slot.warhead", (), 44, 1),
    ("gui.enhancer.title", (), 140, 1), ("gui.enhancer.fit", (), 30, 1), ("gui.enhancer.swap", (), 30, 1), ("gui.enhancer.remove", (), 44, 1), ("gui.enhancer.upgrade", (), 46, 1), ("gui.enhancer.repair", (), 40, 1),
    ("slot.chip_in", (), 36, 1), ("slot.repair", (), 36, 1),
    ("gui.enhancer.fit_cost", ("SWAP", "400"), 286, 1), ("gui.enhancer.upgrade_cost", ("UPGRADE", "2,000"), 286, 1), ("gui.enhancer.chosen", ("4", "Extended Cell Chip"), 286, 1), ("gui.enhancer.idle", (), 286, 1),
    ("enhance.not_a_chip", (), 286, 1), ("enhance.unknown_chip", (), 286, 1), ("enhance.invalid_weapon", (), 286, 1), ("enhance.not_yet", ("Extended Cell Chip",), 286, 1), ("enhance.wrong_weapon", ("Extended Cell Chip",), 286, 1),
    ("enhance.already_fitted", ("Extended Cell Chip",), 286, 1), ("enhance.full", ("4", "4"), 286, 1), ("enhance.worn_out", ("Extended Cell Chip",), 286, 1), ("enhance.no_chip", (), 286, 1), ("enhance.no_weapon", (), 286, 1),
    ("enhance.no_chip_in", (), 286, 1), ("enhance.no_power", ("19,999", "20,000"), 286, 1), ("enhance.chip_in_full", (), 286, 1), ("enhance.one_at_a_time", (), 286, 1), ("enhance.no_core", (), 286, 1),
    # WP-15e: what TAKE APART loses, in the Assembler's status line of 160; the screen falls back to the short form, whose longest is checked
    ("gui.assembler.lost", ("roll, 4 enchantments, FE",), 160, 1),
    # WP-15c: EXTRACT (key 56 wide, BOOK's label 36, ENCHANTMENTS drawn at half size over a row of 60, so 120)
    ("gui.enhancer.extract", (), 48, 1), ("slot.book", (), 36, 1), ("gui.enhancer.enchantments", (), 120, 1),
    ("gui.enhancer.no_enchantments", (), 286, 1), ("gui.enhancer.only_curses", (), 286, 1), ("gui.enhancer.choose_enchantment", (), 286, 1),
    ("gui.enhancer.enchantment_chosen", ("Unbreaking III",), 286, 1), ("gui.enhancer.extract_cost", ("Unbreaking III", "400"), 286, 1),
    ("gui.enhancer.extracting", ("Unbreaking III",), 286, 1), ("gui.enhancer.extracted", ("Unbreaking III",), 286, 1),
    ("enhance.no_book", (), 286, 1), ("enhance.book_full", (), 286, 1), ("enhance.one_book_at_a_time", (), 286, 1), ("enhance.no_enchantment", (), 286, 1),
    ("enhance.curse", (), 286, 1), ("enhance.no_power_extract", ("400",), 286, 1), ("enhance.busy", (), 286, 1),
    ("enhance.one_core_at_a_time", (), 286, 1), ("enhance.core_not_higher", ("III",), 286, 1), ("enhance.no_ingot", (), 286, 1), ("enhance.wrong_material", ("Unobtainium-Allthemodium Alloy Ingot",), 286, 1), ("enhance.nothing_to_repair", (), 286, 1), ("gui.enhancer.repair_line", ("64", "Charged Magnatite Ingot", "10,000"), 286, 1), ("gui.enhancer.repair_line_chips", ("64", "Illyrium Ingot", "10,000"), 286, 1),
    ("gui.fabricator.title", (), 123, 1), ("gui.fabricator.tab.parts", (), 36, 1), ("gui.fabricator.tab.chips", (), 36, 1), ("gui.fabricator.tab.engram", (), 36, 1), ("gui.fabricator.tab.more", (), 36, 1),
    ("gui.fabricator.make", (), 34, 1), ("gui.fabricator.write", (), 34, 1), ("gui.fabricator.auto", (), 34, 1), ("gui.fabricator.price_short", ("12,000",), 48, 1), ("gui.fabricator.seconds", ("60",), 40, 1), ("gui.fabricator.write_line", ("Overcharge Cell",), 162, 2), ("fabricate.no_card", (), 162, 2), ("fabricate.no_row", (), 162, 2), ("fabricate.card_in", (), 162, 2), ("fabricate.card_written", (), 162, 2), ("fabricate.card_holds", (), 162, 2), ("fabricate.no_job_here", (), 162, 2),
    ("fabricate.auto_waits", ("Overcharge Cell",), 162, 2), ("fabricate.auto_power", ("2,000",), 162, 2), ("fabricate.auto_out", (), 162, 2), ("fabricate.auto_engram", ("Arc Grenade Engram",), 162, 2), ("fabricate.auto_wrong", ("Charged Magnatite Ingot",), 162, 2), ("fabricate.auto_wrong", ("Unobtainium-Allthemodium",), 162, 2), ("gui.fabricator.price", ("2,000", "4"), 68, 1), ("gui.fabricator.optional_roll", (), 84, 1), ("gui.fabricator.needs", (), 30, 1), ("gui.fabricator.nothing_chosen", (), 150, 1),
    ("slot.material", (), 46, 1), ("slot.extra", (), 46, 1), ("slot.blank", (), 46, 1), ("slot.out", (), 46, 1),
    ("gui.fabricator.odds", ("70", "25", "5", "0"), 162, 1), ("gui.fabricator.no_job", (), 162, 2), ("gui.fabricator.working", ("Allthemodium Catalyst", "3.2"), 162, 2),
    ("gui.fabricator.cost", ("2,500", "4 Illyrium Ingot, 1 Unobtainium Ingot"), 162, 2), ("gui.fabricator.cost", ("1,200", "1 Prismarine Crystals, 2 Redstone Dust"), 162, 2),
    ("fabricate.no_job", (), 162, 2), ("fabricate.busy", (), 162, 2), ("fabricate.out_full", (), 162, 2), ("fabricate.no_material", ("3",), 162, 2), ("fabricate.not_a_material", ("Unobtainium-Allthemodium Alloy Ingot",), 162, 2),
    ("fabricate.wrong_kind", ("Unobtainium-Allthemodium Alloy", "barrel"), 162, 2), ("fabricate.too_few", ("3", "Unobtainium-Allthemodium Alloy Ingot", "2"), 162, 2), ("fabricate.need_material", ("4", "Prismarine Crystals"), 162, 2),
    ("fabricate.need_extra", ("2", "Redstone Dust"), 162, 2), ("fabricate.no_power", ("19,999", "20,000"), 162, 2), ("fabricate.need_engram", ("Arc Grenade Engram",), 162, 2),
    # WP-17a: a job's plasma
    ("fabricate.need_plasma", ("10,000,000",), 162, 2), ("fabricate.low_plasma", ("9,999,999", "10,000,000"), 162, 2), ("fabricate.one_cell", (), 162, 2), ("fabricate.kit_plasma", (), 162, 2),
    ("fabricate.auto_plasma", ("9,999,999", "10,000,000"), 162, 2), ("gui.fabricator.plasma", ("8,000",), 84, 1), ("slot.plasma", (), 46, 1), ("gui.fabricator.cost", ("1,200", "4 Charged Magnatite Ingot, 8,000 mB"), 162, 2),
    # the Bench (FaradayWardenScreen): title 150, the left column 70, RINGS 64, a ring's seconds 24; the foot's row of 284: the status 164, a gap, A HIT COSTS 66 ending at 242, the large seconds 22 at twice the size
    ("gui.warden.title", (), 150, 1), ("gui.warden.charge", (), 70, 1), ("gui.warden.rings", (), 64, 1), ("gui.warden.count", ("8", "8"), 70, 1), ("gui.warden.seconds_short", ("7",), 24, 1),
    ("gui.warden.no_charge", (), 164, 1), ("gui.warden.no_ring", (), 164, 1), ("gui.warden.covering", ("4",), 164, 1), ("gui.warden.a_hit_costs", (), 66, 1), ("gui.warden.seconds", ("10",), 22, 1),
    # the Exploded View (TurretAssemblerScreen, 340 wide): title 150, tabs and keys 70, one line of 328; at half size a slot's name in 58, a figure's name in 100 beside its value, the metal's in 322
    ("gui.turret_assembler.title", (), 150, 1), ("gui.turret_assembler.your_pack", (), 70, 1), ("gui.turret_assembler.every_part", (), 70, 1), ("gui.turret_assembler.take_apart", (), 70, 1), ("gui.turret_assembler.build", (), 70, 1), ("gui.turret_assembler.damage_a_second", (), 186, 1),
    ("gui.turret_assembler.slot.engram", (), 58, 1), ("gui.turret_assembler.slot.core", (), 58, 1), ("gui.turret_assembler.slot.chassis", (), 58, 1), ("gui.turret_assembler.slot.barrel", (), 58, 1), ("gui.turret_assembler.slot.second", (), 58, 1), ("gui.turret_assembler.slot.feed", (), 58, 1), ("gui.turret_assembler.slot.drive", (), 58, 1), ("gui.turret_assembler.slot.sensor", (), 58, 1), ("gui.turret_assembler.slot.armour", (), 58, 1), ("gui.turret_assembler.slot.shield", (), 58, 1), ("gui.turret_assembler.slot.out", (), 58, 1),
    ("gui.turret_assembler.row.hit", (), 100, 1), ("gui.turret_assembler.row.shots", (), 100, 1), ("gui.turret_assembler.row.reach", (), 100, 1), ("gui.turret_assembler.row.health", (), 100, 1), ("gui.turret_assembler.row.shield", (), 100, 1), ("gui.turret_assembler.row.shield_front", (), 100, 1), ("gui.turret_assembler.row.armour", (), 100, 1), ("gui.turret_assembler.row.turns_front", (), 100, 1), ("gui.turret_assembler.row.turns_round", (), 100, 1), ("gui.turret_assembler.row.uses", (), 100, 1),
    ("gui.turret_assembler.blocks", ("48.8",), 58, 1), ("gui.turret_assembler.degrees", ("405",), 48, 1), ("gui.turret_assembler.rounds", ("4",), 52, 1), ("gui.turret_assembler.fe", ("1,000",), 52, 1), ("gui.turret_assembler.metal", ("UNOBTAINIUM-ALLTHEMODIUM ALLOY", "5"), 322, 1),
    ("gui.turret_assembler.ready", ("8,000",), 328, 1), ("gui.turret_assembler.built", (), 328, 1), ("gui.turret_assembler.working", ("13",), 328, 1), ("gui.turret_assembler.taking_apart", ("13",), 328, 1), ("gui.turret_assembler.power", ("20,000", "20,000"), 328, 1), ("gui.turret_assembler.pack_full", (), 328, 1), ("gui.turret_assembler.not_here", (), 328, 1),
    ("message.turret_assembler.no_engram", (), 328, 1), ("message.turret_assembler.unknown_engram", (), 328, 1), ("message.turret_assembler.out_full", (), 328, 1), ("message.turret_assembler.no_chassis", (), 328, 1), ("message.turret_assembler.no_barrel", (), 328, 1), ("message.turret_assembler.no_core", (), 328, 1), ("message.turret_assembler.no_turret", (), 328, 1), ("message.turret_assembler.not_ours", (), 328, 1), ("message.turret_assembler.slots_full", (), 328, 1), ("message.turret_assembler.no_operation", (), 328, 1), ("message.turret_assembler.stopped", (), 328, 1), ("message.turret_assembler.busy", (), 328, 1), ("message.turret_assembler.no_charge", ("8,000",), 328, 1),
    # the Field of Fire (TurretBaseScreen, 340 wide): title 150, one line of 152, TURN 32 and LIFT TURRET OFF 86; at half size the count in 200, the front in 200
    ("gui.turret_base.title", (), 150, 1), ("gui.turret_base.turn", (), 32, 1), ("gui.turret_base.lift", (), 86, 1), ("gui.turret_base.of", ("512", "512"), 200, 1), ("gui.turret_base.fe", ("100,000,000",), 200, 1), ("gui.turret_base.lasts", (), 300, 1), ("gui.turret_base.no_turret", (), 152, 1), ("gui.turret_base.stopped", (), 152, 1), ("gui.turret_base.no_power", (), 152, 1), ("gui.turret_base.no_rounds", (), 152, 1), ("gui.turret_base.ready", (), 152, 1), ("gui.turret_base.low_power", (), 152, 1), ("gui.turret_base.low_rounds", (), 152, 1), ("gui.turret_base.faces.north", (), 200, 1), ("gui.turret_base.faces.south", (), 200, 1), ("gui.turret_base.faces.east", (), 200, 1), ("gui.turret_base.faces.west", (), 200, 1), ("gui.turret_base.faces.up", (), 200, 1), ("gui.turret_base.faces.down", (), 200, 1),
    # the Two Trays (TurretAiScreen, 340 wide): at half size the state in 496, a tray's sweep in 200 beside its name, a card's name in 68, the names' row in 120; the sentence two lines of 248
    ("gui.turret_ai.title", (), 100, 1), ("gui.turret_ai.find", (), 97, 1), ("gui.turret_ai.type_name", (), 100, 1), ("gui.turret_ai.hint", (), 220, 1), ("gui.turret_ai.shoot", (), 40, 1), ("gui.turret_ai.spare", (), 40, 1),
    ("gui.turret_ai.spare_all", (), 200, 1), ("gui.turret_ai.shoot_all", (), 200, 1), ("gui.turret_ai.names", (), 120, 1), ("gui.turret_ai.add", (), 60, 1),
    ("gui.turret_ai.card.you", (), 68, 1), ("gui.turret_ai.card.team", (), 68, 1), ("gui.turret_ai.card.allies", (), 68, 1), ("gui.turret_ai.card.friends", (), 80, 1), ("gui.turret_ai.card.others", (), 80, 1),
    ("gui.turret_ai.state.unlinked", (), 496, 1), ("gui.turret_ai.state.shooting", ("Elder Guardian of the Deep",), 496, 1), ("gui.turret_ai.state.manned", (), 496, 1), ("gui.turret_ai.state.no_turret", (), 496, 1),
    ("gui.turret_ai.says.some", ("everyone you have not spared, every hostile mob, 12 kinds of peaceful creature", "your allies"), 248, 3),
    # the Factory Floor (ComponentFactoryScreen, 340 wide): title 230, a tab's name 34, a port's word 36, one line of 186; at half size IN 36, PORT 46, DONE 76 beside UPGRADES 110, the charge 150, the rate and the hint 206; a component's name in its card 76
    ("gui.component_factory.title", (), 230, 1), ("gui.component_factory.line_1", (), 34, 1), ("gui.component_factory.line_2", (), 34, 1), ("gui.component_factory.both", (), 36, 1), ("gui.component_factory.shut", (), 36, 1), ("gui.component_factory.in", ("2",), 36, 1), ("gui.component_factory.port", ("2",), 46, 1), ("gui.component_factory.done", (), 76, 1), ("gui.component_factory.upgrades", (), 110, 1), ("gui.component_factory.fe", ("20,000",), 150, 1), ("gui.component_factory.rate", ("10", "2,000"), 206, 1), ("gui.component_factory.hint", (), 206, 1), ("gui.component_factory.say.no_line", (), 186, 1), ("gui.component_factory.say.stopped", (), 186, 1), ("gui.component_factory.say.signal", (), 186, 1), ("gui.component_factory.say.working", ("Control Board",), 186, 1), ("gui.component_factory.say.no_component", (), 186, 1), ("gui.component_factory.say.full", (), 186, 1), ("gui.component_factory.say.waiting", ("2", "Obsidian Block of a Mod"), 186, 1), ("gui.component_factory.say.waiting_any", (), 186, 1), ("gui.component_factory.say.no_power", (), 186, 1),
    ("item.turret_plate", (), 76, 1), ("item.servo_gear", (), 76, 1), ("item.field_coil", (), 76, 1), ("item.logic_wafer", (), 76, 1), ("item.servo_motor", (), 76, 1), ("item.control_board", (), 76, 1), ("item.emitter", (), 76, 1),
    # the alarms' screen (AlarmScreen, 338 wide): a row 63, a key its width less 4, half-size texts in twice their box, what it says 220
    ("gui.alarm.free", (), 63, 1), ("gui.alarm.redstone", (), 63, 1), ("gui.alarm.turret", ('8',), 63, 1), ("gui.alarm.more", ('24',), 80, 1), ("gui.alarm.signal_on", (), 56, 1), ("gui.alarm.signal_off", (), 56, 1), ("gui.alarm.bare", (), 103, 1), ("gui.alarm.covered", (), 214, 1), ("gui.alarm.wireless", (), 118, 1), ("gui.alarm.wail", (), 58, 1), ("gui.alarm.klaxon", (), 58, 1), ("gui.alarm.two_tone", (), 58, 1), ("gui.alarm.bell", (), 58, 1), ("gui.alarm.wail.like", (), 116, 1), ("gui.alarm.klaxon.like", (), 116, 1), ("gui.alarm.two_tone.like", (), 116, 1), ("gui.alarm.bell.like", (), 116, 1), ("gui.alarm.silence", (), 106, 1), ("gui.alarm.sound_again", (), 106, 1), ("gui.alarm.test", (), 106, 1), ("gui.alarm.how_loud", (), 220, 1), ("gui.alarm.say.stopped", (), 220, 1), ("gui.alarm.say.no_power", (), 220, 1), ("gui.alarm.say.silenced", ('5:00',), 220, 1), ("gui.alarm.say.sees", ('ABCDEFGHWMNO',), 220, 1), ("gui.alarm.say.hit", ('ABCDEFGHWMNO',), 220, 1), ("gui.alarm.say.opens", ('ABCDEFGHWMNO',), 220, 1), ("gui.alarm.say.redstone", (), 220, 1), ("gui.alarm.say.alone", (), 220, 1), ("gui.alarm.say.quiet", (), 220, 1),
    ("message.alarm.none_held", ("Wireless Upgrade",), 220, 1), ("message.alarm.silenced", ("300",), 220, 1), ("message.alarm.fitted", ("Wireless Upgrade",), 220, 1), ("message.alarm.took", ("Wireless Upgrade",), 220, 1),
    # the recipe page (compat/Jei, 132 wide): the price line in 118
    ("gui.fabricator.price", ("2,500", "4"), 118, 1),
]


def read_png(data):
    assert data[:8] == b'\x89PNG\r\n\x1a\n'
    pos, idat, pal, trns = 8, b'', None, None
    while pos < len(data):
        n, = struct.unpack('>I', data[pos:pos + 4]); kind = data[pos + 4:pos + 8]; body = data[pos + 8:pos + 8 + n]; pos += 12 + n
        if kind == b'IHDR': w, h, depth, ctype, _, _, _ = struct.unpack('>IIBBBBB', body)
        elif kind == b'IDAT': idat += body
        elif kind == b'PLTE': pal = body
        elif kind == b'tRNS': trns = body
    bpp = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    raw = zlib.decompress(idat); stride = w * bpp; rows = []; prev = bytearray(stride); p = 0
    for _ in range(h):
        f = raw[p]; line = bytearray(raw[p + 1:p + 1 + stride]); p += 1 + stride
        for i in range(stride):
            a = line[i - bpp] if i >= bpp else 0; b = prev[i]; c = prev[i - bpp] if i >= bpp else 0
            if f == 1: line[i] = (line[i] + a) & 255
            elif f == 2: line[i] = (line[i] + b) & 255
            elif f == 3: line[i] = (line[i] + (a + b) // 2) & 255
            elif f == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else (b if pb <= pc else c))) & 255
        rows.append(bytes(line)); prev = line

    def alpha(x, y):
        px = rows[y][x * bpp:(x + 1) * bpp]
        if ctype == 6: return px[3]
        if ctype == 4: return px[1]
        if ctype == 3: return trns[px[0]] if trns and px[0] < len(trns) else 255
        return 255 if any(px) else 0
    return w, h, alpha


def advances():
    import zipfile
    with zipfile.ZipFile(FONT_JAR) as z:
        w, h, alpha = read_png(z.read("assets/minecraft/textures/font/ascii.png"))
    cell = w // 16
    adv = {}
    for code in range(32, 127):
        cx, cy = (code % 16) * cell, (code // 16) * cell
        last = max((x for x in range(cell) if any(alpha(cx + x, cy + y) > 0 for y in range(cell))), default=-1)
        adv[chr(code)] = 4 if code == 32 else (last + 2 if last >= 0 else 0)
    adv["×"] = adv["x"]
    adv["·"] = 2
    return adv


def main():
    if not os.path.exists(FONT_JAR):
        print(f"check_text_widths: no font sheet at {FONT_JAR}; skipped")
        return 0
    adv = advances()
    lang = json.loads(LANG.read_text())
    bad = 0
    for key, args, box, rows in BOXES:
        full = key.split(".", 1)
        full = f"{full[0]}.{MOD}.{full[1]}"
        if full not in lang:
            print("MISSING ", full); bad += 1; continue
        text = lang[full]
        for a in args: text = text.replace("%s", str(a), 1)
        text = text.replace("%%", "%")
        width = sum(adv.get(ch, 6) for ch in text)
        if rows == 1 and width > box or rows > 1 and width > box * rows * 0.9:  # wrapping loses a little at the breaks
            print(f"TOO WIDE {full}: {width} px for {box} x {rows}: {text!r}"); bad += 1
    print(f"{len(BOXES)} strings measured, {bad} too wide")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
