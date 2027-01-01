#!/usr/bin/env python3
"""Writes the part items' models and textures (owner decision D48: a part's icon is its own voxel model). Every part
type and the Weapon Core is a table of voxel boxes below, the same shapes as tools/preview/parts_system_refined.html;
this script merges the voxels into as few cubes as it can and writes a JSON item model per part under
assets/bsp_weapons/models/item/, plus the handful of 16 x 16 textures the cubes use under textures/item/ (a PNG writer is
built in, so no image library is needed). The material tints the 'mat' faces in code (tint index 0); the Core's glow
takes the tier colour (tint index 1). Edit this script, never the output.

  python3 tools/gen_part_models.py
"""
import json
import math
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_weapons"

# ---- colours and roles ------------------------------------------------------------------------------------------------------
GUNMETAL, GOLD, DARK, TEAL, RED, VIOLET, LIGHT, GLASS, LAPIS = "gunmetal", "gold", "dark", "teal", "red", "violet", "light", "glass", "lapis"
MAT, GLOW, ING = "mat", "glow", "ing"  # tinted in code: material colour (0), core tier colour (1), a catalyst's ingredient (2)
MAT_SLOT = ["mat_barrel", "mat_cell", "mat_grip", "mat_optic"]  # an assembled weapon: one tint per slot (0 to 3), the core glow is 4
TEXTURES = {  # name: (base colour, the three pixel shades as factors)
    "part_metal": (0xFFFFFF, (1.0, 0.84, 0.68)),
    "part_glow": (0xFFFFFF, (1.0, 0.8, 1.0)),
    "part_gunmetal": (0x2E343D, (1.0, 0.86, 0.72)),
    "part_gold": (0xD9B23A, (1.0, 0.86, 0.72)),
    "part_dark": (0x14181E, (1.0, 0.9, 0.8)),
    "part_teal": (0x19D3B0, (1.0, 0.85, 1.0)),
    "part_red": (0xFF6B5C, (1.0, 0.85, 1.0)),
    "part_violet": (0xB58CFF, (1.0, 0.85, 1.0)),
    "part_light": (0x5A6270, (1.0, 0.86, 0.72)),
    "part_lapis": (0x2A4AC8, (1.0, 0.86, 0.72)),
    # the Job Card (D654, R1): paper, its shaded edge, its ruled columns and the punched holes
    "part_paper": (0xE8DDBF, (1.0, 0.95, 0.9)),
    "part_paper_edge": (0xC9BC98, (1.0, 0.95, 0.9)),
    "part_paper_rule": (0xD9CDAA, (1.0, 0.95, 0.9)),
    "part_ink": (0x5B4A2E, (1.0, 0.9, 0.8)),
    # the Faraday Warden (D417, D428): dull metals, and each light as a lit and an unlit texture
    "part_brass": (0x4E4630, (1.0, 0.86, 0.72)),
    "part_bronze": (0x3F3027, (1.0, 0.88, 0.76)),
    "part_bronze_dark": (0x33271F, (1.0, 0.88, 0.76)),
    "part_iron": (0x3A414B, (1.0, 0.86, 0.72)),
    "part_lamp_on": (0x2E7F73, (1.0, 0.9, 1.0)),
    "part_lamp_off": (0x10262A, (1.0, 0.9, 0.8)),
    "part_seat": (0x1D222A, (1.0, 0.9, 0.8)),
    "part_ring_1": (0x0F7868, (1.0, 0.9, 1.0)),
    "part_ring_2": (0x2C5E96, (1.0, 0.9, 1.0)),
    "part_ring_3": (0x94791F, (1.0, 0.9, 1.0)),
    "part_core_on": (0xD8FFF8, (1.0, 0.94, 1.0)),
    "part_core_off": (0x1A2126, (1.0, 0.9, 0.8)),
    "part_halo_on": (0x7CFFE6, (1.0, 0.9, 1.0)),
    "part_halo_off": (0x161C21, (1.0, 0.9, 0.8)),
    # the Siege Launcher (D542): its exhaust's ember and its guide screen's reticle
    "part_ember": (0xFF8A3C, (1.0, 0.85, 1.0)),
    "part_reticle": (0x7CFFE6, (1.0, 0.9, 1.0)),
    # the Plasma Grenade (D678, D683, D685): BSP-Core's plasma blue, its white-hot thread and a power lamp that is not lit
    "part_plasma": (0x4FB8FF, (1.0, 0.92, 1.0)),
    "part_plasma_hot": (0xFFFFFF, (1.0, 0.94, 1.0)),
    "part_power_off": (0x2B2719, (1.0, 0.9, 0.8)),
    # the same as it blinks (D686): lit, nearly white in the fuse's last second, and dark between; a power lamp that is lit
    "part_plasma_lit": (0xA6DCFF, (1.0, 0.94, 1.0)),
    "part_plasma_white": (0xE6F5FF, (1.0, 0.96, 1.0)),
    "part_plasma_dark": (0x173E5E, (1.0, 0.9, 0.8)),
    "part_plasma_hot_dark": (0x4F86AD, (1.0, 0.94, 1.0)),
    "part_power_on": (0xFFE27A, (1.0, 0.94, 1.0)),
    # the turrets (D713, D739): near black and dark greys, muted gold edges, pipes and brass; the metal is only an inlay and the glow
    "part_turret_ink": (0x17181A, (1.0, 0.93, 0.86)),
    "part_turret_coal": (0x232527, (1.0, 0.93, 0.86)),
    "part_turret_slate": (0x34373A, (1.0, 0.93, 0.86)),
    "part_turret_ash": (0x4B4F53, (1.0, 0.93, 0.86)),
    "part_turret_steel": (0x6E7377, (1.0, 0.93, 0.86)),
    "part_turret_gold": (0x9A7434, (1.0, 0.93, 0.86)),
    "part_turret_pale": (0xB8914A, (1.0, 0.93, 0.86)),
    "part_turret_pipe": (0x4A4034, (1.0, 0.93, 0.86)),
    "part_turret_brass": (0x86693A, (1.0, 0.93, 0.86)),
    "part_turret_copper": (0x8E5A3A, (1.0, 0.93, 0.86)),
    "part_turret_rust": (0x6E4229, (1.0, 0.93, 0.86)),
    "part_turret_cell": (0x9FC4D2, (1.0, 0.96, 1.0)),
    "part_turret_void": (0x050506, (1.0, 0.93, 0.86)),
    "part_turret_glyph": (0xC99B48, (1.0, 0.93, 0.86)),
}
GLASS_TEXTURES = [("part_glass", 0x8AE8DC, 120), ("part_plasma_glass", 0x4FB8FF, 66), ("part_plasma_glass_lit", 0xA6DCFF, 66), ("part_turret_field", 0xFFFFFF, 90)]  # translucent
ROLE_TEXTURE = {MAT: "part_metal", GLOW: "part_glow", GUNMETAL: "part_gunmetal", GOLD: "part_gold", DARK: "part_dark",
                TEAL: "part_teal", RED: "part_red", VIOLET: "part_violet", LIGHT: "part_light", GLASS: "part_glass", LAPIS: "part_lapis", ING: "part_glow"}
for _r in ("paper", "paper_edge", "paper_rule", "ink"):
    ROLE_TEXTURE[_r] = "part_" + _r
for _r in ("plasma", "plasma_hot", "power_off", "plasma_glass", "plasma_lit", "plasma_white", "plasma_dark", "plasma_hot_dark", "power_on", "plasma_glass_lit"):
    ROLE_TEXTURE[_r] = "part_" + _r
for i, r in enumerate(MAT_SLOT):
    ROLE_TEXTURE[r] = "part_metal"
# the Faraday Warden's own roles: a role is its texture's name without "part_"
WARDEN_ROLES = ["brass", "bronze", "bronze_dark", "iron", "lamp_on", "lamp_off", "seat", "ring_1", "ring_2", "ring_3", "core_on", "core_off", "halo_on", "halo_off"]
WARDEN_LIT = {"lamp_on", "ring_1", "ring_2", "ring_3", "core_on", "halo_on"}
for r in WARDEN_ROLES:
    ROLE_TEXTURE[r] = f"part_{r}"
# the turrets' own roles; a cell and a shield's field take the metal's glow (tint 1, as a Core's glow does on a Core)
INK, COAL, SLATE, ASH, STEEL, EDGE, PALE, PIPE, BRASS, VOID, GLYPH = TURRET_ROLES = ["turret_" + c for c in ("ink", "coal", "slate", "ash", "steel", "gold", "pale", "pipe", "brass", "void", "glyph")]
for r in TURRET_ROLES:
    ROLE_TEXTURE[r] = f"part_{r}"
WOUND, UNDER, LAMP = "turret_copper", "turret_rust", "turret_lamp"  # the components' windings and their own light, which takes no metal's colour
ROLE_TEXTURE[WOUND], ROLE_TEXTURE[UNDER], ROLE_TEXTURE[LAMP] = "part_turret_copper", "part_turret_rust", "part_turret_cell"
CELL, FIELD = "turret_cell", "turret_field"
ROLE_TEXTURE["turret_eye"] = "part_ember"
ROLE_TEXTURE[CELL], ROLE_TEXTURE[FIELD] = "part_glow", "part_turret_field"
SEE_THROUGH = {GLASS, "plasma_glass", "plasma_glass_lit", FIELD}
TINT = {MAT: 0, GLOW: 1, ING: 2, CELL: 1, FIELD: 1}
for i, r in enumerate(MAT_SLOT):
    TINT[r] = i
TINT_CORE_IN_WEAPON = 4


def hash01(x, y, z=0):
    h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791)
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return (h % 1000) / 1000


# ---- voxels -----------------------------------------------------------------------------------------------------------------
class Part:
    """Whole voxels (x, y, z) with a role each; forward is +z, up is +y, x is the width."""

    def __init__(self, name):
        self.name = name
        self.cubes = {}

    def fill(self, x0, y0, z0, x1, y1, z1, role):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.cubes[(x, y, z)] = role
        return self

    def cut(self, x0, y0, z0, x1, y1, z1):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.cubes.pop((x, y, z), None)
        return self

    def boxes(self):
        """Greedy merge of same-role voxels into boxes: along x, then y, then z. Returns (x0, y0, z0, x1, y1, z1, role), inclusive."""
        left = dict(self.cubes)
        out = []
        for key in sorted(left):
            if key not in left:
                continue
            role = left[key]
            x0, y0, z0 = key
            x1 = x0
            while (x1 + 1, y0, z0) in left and left[(x1 + 1, y0, z0)] == role:
                x1 += 1
            y1 = y0
            while all((x, y1 + 1, z0) in left and left[(x, y1 + 1, z0)] == role for x in range(x0, x1 + 1)):
                y1 += 1
            z1 = z0
            while all((x, y, z1 + 1) in left and left[(x, y, z1 + 1)] == role for x in range(x0, x1 + 1) for y in range(y0, y1 + 1)):
                z1 += 1
            for x in range(x0, x1 + 1):
                for y in range(y0, y1 + 1):
                    for z in range(z0, z1 + 1):
                        del left[(x, y, z)]
            out.append((x0, y0, z0, x1, y1, z1, role))
        return out


def barrel_tube(p, z0, z1):
    p.fill(-2, 1, z0, 1, 4, z1, MAT)
    p.fill(-1, 2, z1 + 1, 0, 3, z1 + 1, TEAL)                      # the bore at the muzzle
    p.fill(-3, 0, z1 - 1, 2, 5, z1 - 1, GOLD).cut(-2, 1, z1 - 1, 1, 4, z1 - 1)  # muzzle ring
    p.fill(-3, 0, z0, 2, 5, z0 + 1, GOLD).cut(-2, 1, z0, 1, 4, z0 + 1)          # clamp ring
    return p


def grip(p, width, rows, step_every=2):
    x0 = -2
    x1 = x0 + width - 1
    for i in range(rows):
        y = -1 - i
        back = i // step_every
        p.fill(x0, y, -10 - back, x1, y, -6 - back, MAT)
    for groove in (2, 5, 8):
        if groove < rows:
            back = groove // step_every
            p.cut(x0, -1 - groove, -6 - back, x1, -1 - groove, -6 - back).fill(x0, -1 - groove, -7 - back, x1, -1 - groove, -7 - back, DARK)
    base_back = (rows - 1) // step_every
    p.fill(x0, -1 - rows, -14 - base_back + 4, x1, -1 - rows, -10 - base_back + 4, DARK)
    return p


def parts():
    out = []
    core = Part("weapon_core")
    core.fill(-3, 4, -4, 2, 7, -4, GOLD).fill(-3, 4, 1, 2, 7, 1, GOLD).cut(-2, 5, -4, 1, 7, -4).cut(-2, 5, 1, 1, 7, 1)
    core.fill(-2, 4, -3, 1, 7, 0, GLOW).fill(-2, 4, -3, 1, 4, 0, GUNMETAL).fill(-2, 7, -3, 1, 7, 0, GUNMETAL).cut(-1, 7, -2, 0, 7, -1).fill(-1, 7, -2, 0, 7, -1, GLOW)
    out.append(core)

    b = barrel_tube(Part("focused_barrel"), 13, 24)
    b.fill(-3, 1, 16, -3, 4, 16, MAT).fill(-3, 1, 18, -3, 4, 18, MAT).fill(2, 1, 16, 2, 4, 16, MAT).fill(2, 1, 18, 2, 4, 18, MAT).fill(-1, 5, 15, 0, 5, 21, DARK)
    out.append(b)
    b = barrel_tube(Part("scatter_barrel"), 13, 19)
    b.fill(-3, 0, 20, 2, 5, 21, MAT).cut(-2, 1, 20, 1, 4, 21).fill(-2, 1, 21, 1, 4, 21, TEAL)  # the flared mouth, open and lit
    out.append(b)
    b = barrel_tube(Part("thermal_barrel"), 13, 23)
    for z in (15, 17, 19, 21):
        b.fill(-1, 5, z, 0, 5, z, RED).fill(-1, 0, z, 0, 0, z, RED)                             # vents above and below
    out.append(b)
    b = barrel_tube(Part("pulse_barrel"), 13, 23)
    for z in (16, 19, 22):
        b.fill(-1, 5, z, 0, 5, z, TEAL)                                                        # three charge bands on top
    out.append(b)

    c = Part("energy_cell").fill(-2, -6, -8, 1, -1, -3, MAT)
    c.fill(-2, -4, -7, -2, -2, -4, TEAL).fill(1, -4, -7, 1, -2, -4, TEAL).fill(-2, -6, -8, 1, -6, -3, DARK).fill(-2, -1, -3, 1, -1, -3, GOLD)
    out.append(c)
    c = Part("overcharge_cell").fill(-2, -6, -8, 1, -1, -3, MAT)
    c.fill(-2, -4, -7, -2, -2, -4, RED).fill(1, -4, -7, 1, -2, -4, RED).fill(-2, -6, -8, 1, -6, -3, DARK).fill(-2, -1, -8, 1, -1, -3, GOLD)
    out.append(c)
    c = Part("magazine").fill(-2, -6, -8, 1, -1, -3, MAT)
    c.fill(-2, -3, -8, -2, -3, -3, DARK).fill(1, -3, -8, 1, -3, -3, DARK).fill(-2, -5, -8, -2, -5, -3, DARK).fill(1, -5, -8, 1, -5, -3, DARK)
    c.fill(-2, -6, -8, 1, -6, -3, GOLD).fill(-2, -1, -3, 1, -1, -3, GOLD)
    out.append(c)
    c = Part("emp_cell").fill(-2, -6, -8, 1, -1, -3, MAT)
    for i, z in enumerate(range(-7, -3)):
        y = -4 if i % 2 == 0 else -3
        c.fill(-2, y, z, -2, y, z, VIOLET).fill(1, y, z, 1, y, z, VIOLET)                      # a zigzag of violet on each side
    c.fill(-2, -6, -8, 1, -6, -3, DARK).fill(-2, -1, -3, 1, -1, -3, GOLD)
    out.append(c)

    out.append(grip(Part("standard_grip"), 4, 9))
    out.append(grip(Part("light_grip"), 3, 8))
    g = grip(Part("heavy_grip"), 4, 11)
    g.fill(-3, -12, -16, 2, -12, -9, DARK)                                                       # a wider base plate
    out.append(g)

    o = Part("iron_sight").fill(-1, 4, -9, 0, 6, -6, DARK)
    o.fill(-1, 7, -9, 0, 8, -8, MAT).fill(-2, 7, -4, -2, 8, -4, MAT).fill(1, 7, -4, 1, 8, -4, MAT).fill(-1, 7, -4, 0, 7, -4, GOLD)  # rear blade, front posts
    out.append(o)
    o = Part("scope").fill(-1, 4, -9, 0, 7, -6, DARK)
    o.fill(-1, 8, -10, 0, 10, -4, MAT).fill(-1, 8, -3, 0, 9, -3, TEAL).fill(-1, 11, -9, 0, 11, -9, GOLD).fill(-2, 9, -7, -2, 9, -7, GOLD).fill(1, 9, -7, 1, 9, -7, GOLD)
    out.append(o)
    o = Part("holo_sight").fill(-1, 4, -9, 0, 5, -6, DARK)
    o.fill(-2, 6, -6, 1, 9, -6, MAT).cut(-1, 7, -6, 0, 8, -6).fill(-1, 7, -6, 0, 8, -6, TEAL).fill(-1, 6, -8, 0, 6, -7, GOLD)       # a lit square frame
    out.append(o)
    # D193: the three stocks. Each clamps behind a back block that ends at z = -15, so its ring is at z -17..-16.
    def clamp(p):
        return p.fill(-3, 0, -17, 2, 5, -16, GOLD).cut(-2, 1, -17, 1, 4, -16).fill(-2, 1, -17, 1, 4, -16, MAT)

    s = clamp(Part("compact_stock"))
    s.fill(-1, 2, -21, 0, 4, -18, MAT).fill(-1, -1, -21, 0, 1, -21, MAT).fill(-2, -2, -23, 1, 5, -22, DARK).fill(-2, 4, -23, 1, 4, -22, GOLD)
    out.append(s)
    s = clamp(Part("skeleton_stock"))
    s.fill(-1, 3, -26, 0, 4, -18, MAT)
    for i in range(9):
        s.fill(-1, -(i // 2) - 1, -18 - i, 0, -(i // 2), -18 - i, MAT)                           # the lower strut
    s.fill(-2, -5, -28, 1, 5, -27, DARK).fill(-2, 4, -28, 1, 4, -27, GOLD).fill(-2, -4, -28, 1, -4, -27, GOLD).fill(-1, 1, -26, 0, 2, -26, GOLD)
    out.append(s)
    s = clamp(Part("braced_stock"))
    for z in range(-18, -28, -1):
        s.fill(-2, -min(4, (-18 - z) // 2), z, 1, 4, z, MAT)                                      # a solid body, deeper towards the butt
    s.fill(-1, 5, -26, 0, 5, -19, DARK).fill(-2, -1, -24, -2, 2, -21, DARK).fill(1, -1, -24, 1, 2, -21, DARK)
    s.fill(-2, -5, -29, 1, 5, -28, DARK).fill(-2, 4, -29, 1, 4, -28, GOLD).fill(-2, -4, -29, 1, -4, -28, GOLD)
    out.append(s)

    # D254 to D257: the Longshot Lance's own parts. The rails are the Stout Pair: two thick prongs on a deep breech block with lit
    # nodes between; the Longshot's are long with gold range fins at the tip, the Snap's short with a lit coil round each prong.
    def stout_rails(name, length, nodes):
        r = Part(name).fill(-1, 4, 0, 0, 6, length, MAT).fill(-1, -2, 0, 0, 0, length, MAT)
        r.fill(-2, -3, 0, 1, 7, 2, GOLD).fill(-1, 4, 0, 0, 6, 2, MAT).fill(-1, -2, 0, 0, 0, 2, MAT).fill(-1, 1, 0, 0, 3, 2, DARK)
        for z in range(3, length + 1, 4):
            r.fill(-1, 6, z, 0, 6, z, DARK).fill(-1, -2, z, 0, -2, z, DARK)                           # grooves along each prong
        for z in nodes:
            r.fill(-1, 2, z, 0, 2, z, TEAL).fill(-1, 3, z, 0, 3, z, DARK).fill(-1, 1, z, 0, 1, z, DARK)
        return r

    r = stout_rails("longshot_rails", 22, (6, 12, 18))
    r.fill(-1, 7, 19, 0, 8, 22, GOLD).cut(-1, 8, 19, 0, 8, 19).fill(-1, -4, 19, 0, -3, 22, GOLD).cut(-1, -4, 19, 0, -4, 19)   # range fins, raked
    r.fill(-1, 4, 23, 0, 6, 24, GOLD).fill(-1, -2, 23, 0, 0, 24, GOLD)
    out.append(r)
    r = stout_rails("snap_rails", 14, (7, 10, 13))
    for z in (4, 6):
        for y0, y1 in ((3, 7), (-3, 1)):
            r.fill(-2, y0, z, 1, y1, z, TEAL).fill(-1, y0 + 1, z, 0, y1 - 1, z, MAT)                    # a lit coil round each prong
    r.fill(-1, 4, 15, 0, 6, 15, GOLD).fill(-1, -2, 15, 0, 0, 15, GOLD)
    out.append(r)
    # the Mag Driver's two barrels (D353, D354), drawn in a space of their own like the Lance's rails: each begins at z 0
    def bevel(p, x0, y0, z0, x1, y1, z1):
        return p.cut(x0, y0, z0, x0, y0, z1).cut(x1, y0, z0, x1, y0, z1).cut(x0, y1, z0, x0, y1, z1).cut(x1, y1, z0, x1, y1, z1)

    # the Breach Head, the Ram: a short stub of the beam, a ribbed head, a stepped gold ram narrowing to a dark point
    b = Part("breach_head").fill(-4, 0, 0, 3, 9, 7, MAT)
    bevel(b, -4, 0, 0, 3, 9, 7)
    b.fill(-5, -1, 0, 4, 10, 1, GOLD)
    bevel(b, -5, -1, 0, 4, 10, 1).fill(-4, 0, 0, 3, 9, 1, GUNMETAL)
    b.fill(-4, 4, 3, -4, 5, 6, DARK).fill(3, 4, 3, 3, 5, 6, DARK).fill(-4, 4, 4, -4, 5, 6, TEAL).fill(3, 4, 4, 3, 5, 6, TEAL)
    b.fill(-6, -2, 8, 5, 11, 16, MAT)
    bevel(b, -6, -2, 8, 5, 11, 16)
    for z in (9, 12, 15):
        b.fill(-6, -1, z, -6, 10, z, DARK).fill(5, -1, z, 5, 10, z, DARK).fill(-5, 11, z, 4, 11, z, DARK)       # ribs
    b.fill(-5, -1, 17, 4, 10, 18, GOLD).fill(-4, 0, 19, 3, 9, 20, GOLD).fill(-3, 1, 21, 2, 8, 22, MAT).fill(-2, 2, 23, 1, 7, 23, GOLD).fill(-1, 3, 24, 0, 6, 25, DARK)
    for x, y in ((-5, -1), (4, -1), (-5, 10), (4, 10)):
        b.fill(x, y, 19, x, y, 19, TEAL)
    out.append(b)
    # the Skewer Head, the Crown: a fluted slab, a gold band, four gold-tipped corner spikes round a lit centre
    s = Part("skewer_head").fill(-4, 0, 0, 3, 9, 15, MAT)
    bevel(s, -4, 0, 0, 3, 9, 15)
    s.fill(-5, -1, 0, 4, 10, 1, GOLD)
    bevel(s, -5, -1, 0, 4, 10, 1).fill(-4, 0, 0, 3, 9, 1, GUNMETAL)
    for y in (2, 5, 7):
        s.fill(-4, y, 3, -4, y, 14, DARK).fill(3, y, 3, 3, y, 14, DARK)                                     # flutes
    for x in (-2, 1):
        s.fill(x, 9, 3, x, 9, 14, DARK)
    s.fill(-4, 0, 16, 3, 9, 16, GOLD)
    bevel(s, -4, 0, 16, 3, 9, 16)
    for x, y in ((-4, 1), (2, 1), (-4, 7), (2, 7)):
        s.fill(x, y, 17, x + 1, y + 1, 21, MAT).fill(x, y, 22, x + 1, y + 1, 23, GOLD)                      # the crown
    s.fill(-2, 3, 17, 1, 6, 17, DARK).fill(-1, 4, 17, 0, 5, 18, TEAL)
    out.append(s)
    # the Long Scope, Drawn Out: three widening stages, a gold ring at each joint, the widest open on a lit lens
    o = Part("long_scope").fill(-1, 0, 0, 0, 1, 8, MAT).fill(-1, 0, -1, 0, 1, -1, TEAL)
    o.fill(-2, -1, 9, 1, 2, 17, MAT).fill(-3, -2, 18, 2, 3, 24, MAT).cut(-2, -1, 24, 1, 2, 24).fill(-2, -1, 23, 1, 2, 23, TEAL)
    o.fill(-2, -1, 8, 1, 2, 8, GOLD).fill(-3, -2, 17, 2, 3, 17, GOLD).fill(-3, -2, 24, 2, 3, 24, GOLD).cut(-2, -1, 24, 1, 2, 24)
    o.fill(-1, 3, 12, 0, 3, 13, GOLD).fill(-1, -3, 11, 0, -2, 14, DARK).fill(-1, -4, 10, 0, -4, 15, GUNMETAL)
    for z in (2, 4, 6):
        o.fill(-1, 1, z, 0, 1, z, DARK)
    out.append(o)
    return out + launcher_parts()


# ---- the Siege Launcher's items (D582 to D591): option A of each row of tools/preview/launcher_icons_concepts.html, confirmed as
# drawn on tools/preview/launcher_icons_refined.html. The parts are round about the z axis, forward +z, as on the page.
COPPER, POWDER, SPARK = "copper", "powder", "spark"
TEXTURES["part_copper"] = (0xC47A4A, (1.0, 0.86, 0.72))
TEXTURES["part_powder"] = (0x3B3F46, (1.0, 0.86, 0.72))
TEXTURES["part_spark"] = (0xFFD23A, (1.0, 0.85, 1.0))
ROLE_TEXTURE[COPPER] = "part_copper"
ROLE_TEXTURE[POWDER] = "part_powder"
ROLE_TEXTURE[SPARK] = "part_spark"


def ball(p, xc, yc, zc, r, role, groove=None):
    """A ball of voxels whose middles lie within r of (xc, yc, zc); groove(x, y, z) marks the outer shell's voxels to draw dark."""
    for x in range(math.floor(xc - r - 1), math.floor(xc + r) + 1):
        for y in range(math.floor(yc - r - 1), math.floor(yc + r) + 1):
            for z in range(math.floor(zc - r - 1), math.floor(zc + r) + 1):
                d = math.hypot(x + 0.5 - xc, y + 0.5 - yc, z + 0.5 - zc)
                if d <= r:
                    p.fill(x, y, z, x, y, z, DARK if groove and d > r - 1 and groove(x, y, z) else role)
    return p


def four_fins(p, z0, z1):
    """The rocket's four dark fins, a cross five voxels out from the axis."""
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        p.fill(min(0, dx * 5), min(0, dy * 5), z0, max(-1, dx * 5), max(-1, dy * 5), z1, DARK)
    return p


def launcher_parts():
    out = []
    # D582, the Wide Bore's Flared Bell: a short fat tube widening to a gold-lipped bell, a gold collar, four strakes
    b = Part("wide_bore")
    tube_ring(b, 0, 0, 0, 12, 6, 4.5, MAT)
    for z in range(13, 18):
        tube_ring(b, 0, 0, z, z, 6 + (z - 12) * 0.6, 4.5, MAT)
    tube_ring(b, 0, 0, 18, 18, 9.4, 7, GOLD)
    tube_ring(b, 0, 0, 2, 3, 6.8, 4.5, GOLD)
    for x, y in ((0, 6), (0, -7), (6, 0), (-7, 0)):
        b.fill(x, y, 5, x, y, 11, TEAL)
    out.append(b)
    # D583, the Long Tube's Banded Rail: a slim longer tube, gold bands, a teal sight line
    t = Part("long_tube")
    tube_ring(t, 0, 0, 0, 26, 4, 2.5, MAT)
    for z in range(2, 25, 6):
        tube_ring(t, 0, 0, z, z, 4.8, 2.5, GOLD)
    t.fill(0, 4, 3, 0, 4, 23, TEAL)
    tube_ring(t, 0, 0, 26, 26, 4.6, 2.5, GOLD)
    out.append(t)
    # D584, the Standard Warhead's Round Nose: as on the launcher, a rounded nose on a gold collar, a teal tip
    s = Part("standard_warhead")
    for i in range(10):
        tube_ring(s, 0, 0, 12 - i, 12 - i, 5 * math.sqrt(min(1, i / 9 * 1.15)) + 0.01, -1, MAT)
    tube_ring(s, 0, 0, 2, 2, 5.01, -1, GOLD)
    tube_ring(s, 0, 0, 0, 1, 4.2, -1, GUNMETAL)
    tube_ring(s, 0, 0, 12, 12, 1.8, -1, TEAL)
    out.append(s)
    # D585, the Breacher Warhead's Fluted Spike: as on the launcher, a long fluted spike, a gold point
    k = Part("breacher_warhead")
    for i in range(14):
        r = max(0.7, 5 * i / 13)
        tube_ring(k, 0, 0, 14 - i, 14 - i, r + 0.01, -1, MAT)
        if i % 3 == 1:
            tube_ring(k, 0, 0, 14 - i, 14 - i, r + 0.01, r - 1.2, DARK)
    tube_ring(k, 0, 0, 0, 0, 5.01, -1, GOLD)
    tube_ring(k, 0, 0, 14, 14, 0.8, -1, GOLD)
    out.append(k)
    # D586, the Frag Warhead's Grooved Ball: as on the launcher, a ball scored into segments, an ember ring
    f = Part("frag_warhead")
    ball(f, 0, 0, 6, 5.5, MAT, lambda x, y, z: z % 2 == 0 or x == 0)
    tube_ring(f, 0, 0, 3, 3, 5.6, 4.6, "ember")
    tube_ring(f, 0, 0, 0, 0, 4, -1, GOLD)
    out.append(f)
    return out


def blast_rocket():
    """D587, the Upright Round: the flight rocket standing on its fins, a grey body, gold bands, a red tip."""
    p = Part("blast_rocket")
    tube_ring(p, 0, 0, -10, 6, 3, -1, LIGHT)
    tube_ring(p, 0, 0, -5, -5, 3.2, -1, GOLD)
    tube_ring(p, 0, 0, 3, 3, 3.2, -1, GOLD)
    for i in range(6):
        tube_ring(p, 0, 0, 12 - i, 12 - i, 3 * math.sqrt(min(1, i / 5)) + 0.01, -1, RED)
    return four_fins(p, -11, -7)


def rocket_casing():
    """D588, the Open Shell: an empty finned shell, open at the top, its dark inside showing, a copper band."""
    p = Part("rocket_casing")
    tube_ring(p, 0, 0, -10, 8, 3.4, 2, LIGHT)
    tube_ring(p, 0, 0, -10, -10, 3.4, -1, LIGHT)
    tube_ring(p, 0, 0, -4, -4, 3.6, 2, COPPER)
    return four_fins(p, -11, -6)


def blast_powder():
    """D589, the Heap: a small grey heap flecked with charged gold sparks."""
    p = Part("blast_powder")
    for y in range(5):
        tube_ring(p, 0, 0, y, y, 5 - y + 0.2, -1, POWDER)
    for x, y, z in ((2, 0, 1), (-2, 1, 2), (0, -2, 3), (1, 2, 1), (-1, -1, 4), (3, -1, 0)):
        p.fill(x, y, z, x, y, z, SPARK)
    return p


def damping_ring(tier):
    """D410, D425: a Damping Ring, the cartridge that sits in a Faraday Warden's side: an iron body between brass caps, with
    one lit band for the first ring, two for the second, three for the third, in the ring's own colour."""
    p = Part(f"damping_ring_{tier}")
    disc_y(p, 0, 11, 3.2, "iron")
    disc_y(p, 0, 1, 3.6, "brass")
    disc_y(p, 10, 11, 3.6, "brass")
    disc_y(p, 12, 12, 1.6, DARK)
    for band in range(tier):
        disc_y(p, 3 + band * 2, 3 + band * 2, 3.6, f"ring_{tier}", 2.6)
    return p


CHARM_WEAR = (10, 20, 25)  # the points of wear at which a piece of the Grounding Charm's bead goes dark


def grounding_charm(wear=0):
    """D418: the Grounding Charm, the Cage Locket of tools/preview/emp_protection_refined.html: a tiny cage of six bars between
    gold caps, a lit bead inside, on a gold loop. The bead dims piece by piece as the charm wears: wear is the points gone."""
    p = Part("grounding_charm" if wear == 0 else f"grounding_charm_w{wear}")
    disc_y(p, -6, -5, 3.3, GOLD)
    disc_y(p, -7, -7, 1.6, GOLD)
    disc_y(p, 4, 5, 3.3, GOLD)
    disc_y(p, 6, 6, 2.2, GOLD)
    for i in range(6):
        ang = i * math.pi / 3 + 0.3
        x, z = math.floor(3.1 * math.cos(ang)), math.floor(3.1 * math.sin(ang))
        p.fill(x, -4, z, x, 3, z, LIGHT)

    def bead(worn_at):
        return "halo_on" if wear < worn_at else "lamp_off"

    for x in range(-3, 3):
        for y in range(-3, 3):
            for z in range(-3, 3):
                if ((x + 0.5) ** 2 + (y + 0.5 + 1) ** 2 + (z + 0.5) ** 2) ** 0.5 <= 1.2:
                    p.fill(x, y, z, x, y, z, bead(10))
                if ((x + 0.5) ** 2 + (y + 0.5) ** 2 + (z + 0.5) ** 2) ** 0.5 <= 0.9:
                    p.fill(x, y, z, x, y, z, bead(20))
    p.fill(-1, -3, -1, 0, -3, 0, bead(25)).fill(-1, 1, -1, 0, 1, 0, bead(20))
    p.fill(-1, 7, 0, 0, 10, 0, GOLD).cut(-1, 8, 0, 0, 9, 0).fill(-2, 8, 0, -2, 9, 0, GOLD).fill(1, 8, 0, 1, 9, 0, GOLD)   # the loop
    return p


def disc_y(p, y0, y1, r, role, r0=0.0):
    """An upright round section about x = 0, z = 0; r0 leaves a hole."""
    reach = int(r) + 2
    for x in range(-reach, reach):
        for z in range(-reach, reach):
            d = ((x + 0.5) ** 2 + (z + 0.5) ** 2) ** 0.5
            if r0 <= d <= r:
                p.fill(x, y0, z, x, y1, z, role)
    return p


def engram(name="laser_pistol_engram", twin=False, prongs=False, hammer=False, cage=False, throw=False, tube=False, dome=False):
    """D61: the Data Chip. A gunmetal cartridge, gold contacts along one end, a notch, a teal glyph window; the rifle's glyph is
    two bars, the Longshot Lance's two prongs running the other way with a node between them (D252)."""
    p = Part(name).fill(0, 0, 0, 7, 1, 9, GUNMETAL).cut(0, 0, 0, 0, 1, 0).fill(1, 1, 1, 6, 1, 8, LIGHT)
    for x in (1, 3, 5):
        p.fill(x, 0, 9, x, 1, 9, GOLD).fill(x, 1, 8, x, 1, 8, GOLD)
    p.fill(2, 2, 2, 5, 2, 5, DARK).fill(2, 1, 6, 5, 1, 6, GOLD)
    if throw:  # the Arc Grenade's (D476): the arc of a throw from the lower left to a gold dot where it lands
        p.fill(2, 2, 4, 2, 2, 5, TEAL).fill(2, 2, 3, 2, 2, 3, TEAL).fill(3, 2, 2, 4, 2, 2, TEAL).fill(5, 2, 3, 5, 2, 3, TEAL).fill(5, 2, 5, 5, 2, 5, GOLD)
    elif dome:  # the Plasma Grenade's (D692): a dome over a pool, with a gold heart
        p.fill(3, 2, 2, 4, 2, 2, TEAL).fill(2, 2, 3, 2, 2, 3, TEAL).fill(5, 2, 3, 5, 2, 3, TEAL).fill(3, 2, 4, 4, 2, 4, GOLD).fill(2, 2, 5, 5, 2, 5, TEAL)
    elif cage:  # the Arc Disruptor's (D439): a cage round a dot
        p.fill(2, 2, 2, 5, 2, 5, TEAL).fill(3, 2, 3, 4, 2, 4, DARK).fill(3, 2, 3, 3, 2, 3, GOLD)
    elif hammer:  # the Mag Driver's: a beam with a hammer head
        p.fill(2, 2, 3, 4, 2, 4, TEAL).fill(5, 2, 2, 5, 2, 5, GOLD)
    elif tube:  # the Siege Launcher's (D590, D591), as confirmed: a tube with a gold blast dot at its mouth
        p.fill(2, 2, 3, 4, 2, 4, TEAL).fill(5, 2, 2, 5, 2, 5, GOLD)
    elif prongs:
        p.fill(2, 2, 2, 2, 2, 5, TEAL).fill(5, 2, 2, 5, 2, 5, TEAL).fill(3, 2, 3, 4, 2, 3, GOLD)
    elif twin:
        p.fill(2, 2, 2, 5, 2, 2, TEAL).fill(2, 2, 4, 5, 2, 4, TEAL)
    else:
        p.fill(3, 2, 3, 4, 2, 4, TEAL)
    return p


def catalyst():
    """D62: the Vial. Glass, a gold cap, lapis liquid, motes tinted by the ingredient (tint 2)."""
    p = Part("catalyst").fill(1, 0, 1, 4, 6, 4, GLASS).fill(1, 0, 1, 4, 0, 4, LAPIS).fill(2, 1, 2, 3, 4, 3, LAPIS)
    p.fill(2, 2, 2, 2, 2, 2, ING).fill(3, 3, 3, 3, 3, 3, ING).fill(2, 4, 3, 2, 4, 3, ING)
    p.fill(1, 7, 1, 4, 7, 4, GOLD).fill(2, 8, 2, 3, 8, 3, GOLD).fill(2, 7, 2, 3, 7, 3, DARK)
    return p


def arc_grenade(name="arc_grenade", ball=TEAL, lamps=TEAL, tab_open=False):
    """D464, D473: the Cage Orb, about 13 voxels tall. A dark foot with a gold rim, four curved gunmetal ribs tipped with gold, a
    gold band round the middle with four lamps, a ball of light inside, a cap with a lit stud and a gold tab lying against it.
    ball: the ball's role, or None to leave it out (client/GrenadeItemRenderer and ArcGrenadeRenderer turn it as a model of its
    own); lamps: the role of the four band lamps and the stud (lit or dark as the thrown grenade blinks); tab_open: the tab flipped
    out sideways, as it is once thrown (D474)."""
    p = Part(name)
    c = 5  # the axis runs through the corner of voxels (c - 1, c) in x and z

    def layer(y, r, r0, role):
        for x in range(-6, 6):
            for z in range(-6, 6):
                d = math.hypot(x + 0.5, z + 0.5)
                if r0 <= d <= r:
                    p.fill(c + x, y, c + z, c + x, y, c + z, role)
    layer(0, 2.4, 0, DARK)
    layer(1, 2.9, 2.0, GOLD)
    layer(1, 2.0, 0, DARK)
    for x in range(-3, 3):  # the ball
        for y in range(3, 9):
            for z in range(-3, 3):
                if ball and math.sqrt((x + 0.5) ** 2 + (y - 5.5) ** 2 + (z + 0.5) ** 2) <= 2.7:
                    p.fill(c + x, y, c + z, c + x, y, c + z, ball)
    for i in range(25):  # four curved ribs, foot to cap
        t = i / 24
        yy, rr = round(2 + 8 * t), 2.0 + 2.4 * math.sin(math.pi * t)
        for a in range(4):
            ang = math.pi / 4 + a * math.pi / 2
            x, z = math.floor(rr * math.cos(ang)), math.floor(rr * math.sin(ang))
            p.fill(c + x, yy, c + z, c + x, yy, c + z, GOLD if t < 0.1 or t > 0.9 else GUNMETAL)
    layer(6, 4.7, 3.9, GOLD)  # the band and its lamps
    for x0, z0, x1, z1 in ((4, -1, 4, 0), (-5, -1, -5, 0), (-1, 4, 0, 4), (-1, -5, 0, -5)):
        p.fill(c + x0, 6, c + z0, c + x1, 6, c + z1, lamps)
    layer(10, 2.2, 0, GUNMETAL)
    layer(10, 2.2, 1.6, GOLD)
    layer(11, 1.4, 0, DARK)
    p.fill(c - 1, 12, c - 1, c, 12, c, lamps)  # the stud
    if tab_open:  # flipped out sideways from its hinge on the cap's edge
        return p.fill(c + 1, 12, c - 5, c + 1, 12, c - 2, GOLD).fill(c + 1, 13, c - 5, c + 1, 13, c - 5, GOLD)
    return p.fill(c + 1, 11, c - 3, c + 1, 12, c - 2, GOLD)  # the tab, shut


def arc_grenade_ball(name="arc_grenade_ball", role=TEAL):
    """The ball alone, in the same frame as the whole grenade, for the renderers to turn about its middle (D473)."""
    p = Part(name)
    for x in range(-3, 3):
        for y in range(3, 9):
            for z in range(-3, 3):
                d = math.sqrt((x + 0.5) ** 2 + (y - 5.5) ** 2 + (z + 0.5) ** 2)
                if d <= 2.7:  # two darker bands show it turning
                    p.fill(5 + x, y, 5 + z, 5 + x, y, 5 + z, role if role != TEAL or not ((x == -1 or z == 0) and d > 1.8) else "lamp_on")
    return p


# the Plasma Grenade's plasma and its thread in each look (D686): carried, blinked on, blinked off, and on in the last second
PLASMA_LOOKS = {"rest": ("plasma", "plasma_hot"), "lit": ("plasma_lit", "plasma_hot"), "dark": ("plasma_dark", "plasma_hot_dark"), "white": ("plasma_white", "plasma_hot")}


def plasma_grenade():
    """D683, D685, D686: the Cell Flask, 15 voxels tall. Two dark caps with gunmetal rings edged in gold, a tube of plasma glass
    between them with a white-hot thread and two spirals of plasma inside, four gunmetal struts, five power lamps up the front
    strut and five up the back, a lit stud on top and a gold lever down one side. Returns the whole, which only places the
    others, and the pieces client/PlasmaFlask draws: the frame, the lever, the glass (plain and lit), the plasma that turns and
    the stud in each look, and the lamps with none to all five lit."""
    pieces = {}

    def piece(name):
        return pieces.setdefault(name, Part(f"plasma_grenade_{name}"))

    def disc(p, y, r, r0, role):
        for x in range(-5, 5):
            for z in range(-5, 5):
                if r0 <= math.hypot(x + 0.5, z + 0.5) <= r:
                    p.fill(x, y, z, x, y, z, role)
    f = piece("frame")
    disc(f, 0, 2.9, 0, DARK)
    disc(f, 1, 3.7, 0, GUNMETAL)
    disc(f, 1, 3.7, 3.0, GOLD)
    disc(f, 2, 3.3, 0, DARK)
    f.fill(-1, 3, 3, 0, 10, 3, GUNMETAL).fill(-1, 3, -4, 0, 10, -4, GUNMETAL).fill(3, 3, -1, 3, 10, 0, GUNMETAL).fill(-4, 3, -1, -4, 10, 0, GUNMETAL)
    disc(f, 11, 3.3, 0, DARK)
    disc(f, 12, 3.7, 0, GUNMETAL)
    disc(f, 12, 3.7, 3.0, GOLD)
    disc(f, 13, 2.4, 0, DARK)
    for y in range(2, 11, 2):  # the lamps' places
        f.cut(-1, y, 3, 0, y, 3).cut(-1, y, -4, 0, y, -4)
    for lit in range(6):
        for k, y in enumerate(range(2, 11, 2)):
            role = "power_on" if k < lit else "power_off"
            piece(f"lamps_{lit}").fill(-1, y, 3, 0, y, 3, role).fill(-1, y, -4, 0, y, -4, role)
    for name in ("glass", "glass_lit"):
        for y in range(3, 11):
            disc(piece(name), y, 3.1, 2.2, "plasma_" + name)
        for at in list(piece(name).cubes):  # the struts stand in the glass
            if at in f.cubes or at in piece("lamps_0").cubes:
                del piece(name).cubes[at]
    for look, (plasma, hot) in PLASMA_LOOKS.items():
        core = piece(f"core_{look}")
        for y in range(3, 11):
            disc(core, y, 0.9, 0, hot)
        for i in range(41):  # the two spirals, a turn and a half each
            for a in range(2):
                w = i / 40 * math.pi * 3 + a * math.pi
                x, y, z = math.floor(1.7 * math.cos(w)), 3 + math.floor(i / 40 * 7 + 0.5), math.floor(1.7 * math.sin(w))
                core.fill(x, y, z, x, y, z, plasma)
        disc(piece(f"stud_{look}"), 14, 1.2, 0, plasma)
    piece("lever").fill(2, 13, -1, 4, 13, 0, GOLD).fill(4, 9, -1, 4, 12, 0, GOLD)
    whole = Part("plasma_grenade")
    for name in ("frame", "lamps_0", "glass", "core_rest", "stud_rest", "lever"):
        whole.cubes.update(pieces[name].cubes)
    return whole, list(pieces.values())


def blank_engram():
    """D110, R31: the Slate. A flat board 10 x 2 x 10: a dark grid etched with light lines on a gunmetal plate, a gunmetal rim
    with glass in it, a gold tab over the corner and a gold pin beside it."""
    p = Part("blank_engram").fill(0, 0, 0, 9, 0, 9, GUNMETAL).fill(1, 0, 1, 8, 0, 8, DARK)
    for line in (3, 6):
        p.fill(1, 0, line, 8, 0, line, LIGHT).fill(line, 0, 1, line, 0, 8, LIGHT)
    p.fill(0, 1, 0, 9, 1, 9, GUNMETAL).fill(1, 1, 1, 8, 1, 8, GLASS)
    p.fill(8, 0, 0, 9, 1, 1, GOLD).fill(7, 1, 1, 7, 1, 1, GOLD)
    return p


def job_card(written):
    """D654, R1: the punch card. A flat paper card 14 x 1 x 10 with a corner cut, its far edge shaded and six columns ruled;
    written, its holes are punched (the same pattern for every job) and a mark is inked at its foot."""
    p = Part("job_card" if written else "blank_job_card").fill(0, 0, 0, 13, 0, 9, "paper").cut(0, 0, 0, 1, 0, 0).cut(0, 0, 1, 0, 0, 1)
    p.fill(0, 0, 9, 13, 0, 9, "paper_edge").fill(13, 0, 1, 13, 0, 8, "paper_edge")
    for x in range(2, 13, 2):
        p.fill(x, 0, 2, x, 0, 7, "paper_rule")
    if written:
        for x, z in ((2, 3), (4, 5), (6, 2), (8, 6), (10, 4), (12, 3), (4, 7), (10, 7), (6, 5)):
            p.fill(x, 0, z, x, 0, z, "ink")
        p.fill(9, 0, 8, 12, 0, 8, "ink")
    else:
        p.fill(9, 0, 8, 12, 0, 8, "paper_edge")
    return p


def card_display(data):
    """R1: a card is drawn face on in a slot and an item frame, its cut corner top left, as flat items are; in the hand as the rest."""
    data["gui_light"] = "front"
    data["display"]["gui"] = {"rotation": [90, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
    data["display"]["fixed"] = {"rotation": [-90, 180, 0], "scale": [1, 1, 1]}


def energy_round():
    """D68: the Capsule. A short gunmetal cartridge, a teal cap, a gold band."""
    return Part("energy_round").fill(0, 0, 0, 1, 1, 6, GUNMETAL).fill(0, 0, 7, 1, 1, 8, TEAL).fill(0, 0, 2, 1, 1, 2, GOLD).fill(0, 0, 0, 1, 1, 0, DARK)


def test_dummy():
    """D293: the Sparring Frame as an item, small: a base plate, a sprung post, a body with a lit core, shoulders, a head with a visor."""
    p = Part("test_dummy").fill(0, 0, 0, 5, 0, 5, GUNMETAL).fill(1, 0, 1, 4, 0, 4, DARK)
    p.fill(2, 1, 2, 3, 3, 3, GOLD).fill(2, 2, 2, 3, 2, 3, DARK)
    p.fill(1, 4, 2, 4, 8, 3, GUNMETAL).fill(2, 6, 3, 3, 7, 3, TEAL).fill(0, 8, 2, 5, 8, 3, GUNMETAL).fill(0, 5, 2, 0, 7, 3, DARK).fill(5, 5, 2, 5, 7, 3, DARK)
    return p.fill(2, 9, 1, 3, 11, 4, GUNMETAL).fill(2, 10, 4, 3, 10, 4, TEAL).fill(0, 8, 2, 0, 8, 3, GOLD).fill(5, 8, 2, 5, 8, 3, GOLD)


def heavy_slug():
    """D226: the Dart. A dark bar of plus-shaped section, twelve voxels long, four fins at the tail, a gold band, a gold nose."""
    p = Part("heavy_slug")
    for z0, z1, role in ((1, 9, DARK), (0, 1, GUNMETAL), (5, 5, GOLD), (10, 10, GOLD)):
        p.fill(0, 1, z0, 2, 1, z1, role).fill(1, 0, z0, 1, 2, z1, role)
    return p.fill(1, 1, 10, 1, 1, 11, GOLD)


def augment_chip():
    """D86: the Shard Key. A gunmetal clasp on a dark base, two gold teeth below, a gold band, a keyway, a gold index pin, and
    the crystal tapering in four tiers: its body tinted by the augment (tint 0), its corner edges the brighter glow (tint 1)."""
    c = Part("augment_chip").fill(0, 1, 0, 7, 3, 3, GUNMETAL).fill(0, 1, 0, 7, 1, 3, DARK)
    c.fill(1, 0, 1, 2, 0, 2, GOLD).fill(5, 0, 1, 6, 0, 2, GOLD)
    c.cut(3, 1, 0, 4, 2, 0).fill(3, 1, 1, 4, 2, 1, DARK)
    c.fill(7, 2, 0, 7, 3, 0, GOLD).fill(6, 2, 0, 6, 2, 0, GOLD)
    c.fill(0, 4, 0, 7, 4, 3, GOLD).cut(1, 4, 1, 6, 4, 2).fill(1, 4, 1, 6, 4, 2, MAT)
    c.fill(1, 5, 0, 6, 6, 3, MAT).fill(2, 7, 1, 5, 10, 2, MAT).fill(2, 11, 1, 5, 12, 2, MAT).fill(3, 13, 1, 4, 13, 2, MAT).fill(3, 14, 1, 3, 14, 1, MAT)
    c.fill(1, 5, 0, 1, 6, 0, GLOW).fill(6, 5, 3, 6, 6, 3, GLOW).fill(6, 5, 0, 6, 5, 0, GLOW).fill(1, 6, 3, 1, 6, 3, GLOW)
    c.fill(2, 7, 1, 2, 10, 1, GLOW).fill(5, 8, 2, 5, 10, 2, GLOW).fill(5, 7, 1, 5, 7, 1, GLOW)
    c.fill(2, 11, 2, 2, 12, 2, GLOW).fill(5, 11, 1, 5, 12, 1, GLOW).fill(4, 13, 1, 4, 13, 1, GLOW).fill(3, 14, 1, 3, 14, 1, GLOW)
    return c


# D153 to D157, R1 to R3: a breech lamp for each fitted chip on the frame's back block, in fitting order: (x0, x1, y), z from
# -12. The six corner lamps run two voxels along the side; the three pads down the middle face the shooter only.
LAMPS = [(-2, -2, 4), (1, 1, 4), (-2, -2, 2), (1, 1, 2), (-2, -2, 0), (1, 1, 0), (-1, 0, 3), (-1, 0, 1), (-1, 0, 5)]
TINT_LAMP = 6  # lamp i takes tint 6 + i: its chip's colour


def weapon(name, part_list, chips=0):
    """An assembled weapon: the parts merged into one model, each slot's metal tinted on its own index, the core glow on 4,
    and a lit lamp for each of its first {chips} chips."""
    w = Part(name)
    slot_of = {"focused_barrel": "mat_barrel", "energy_cell": "mat_cell", "standard_grip": "mat_grip", "scope": "mat_optic"}
    for part in part_list:
        for (x, y, z), role in part.cubes.items():
            if role == MAT:
                role = slot_of[part.name]
            elif role == GLOW:
                role = "core_glow"
            elif role == TEAL:
                role = "weapon_teal"
            w.cubes[(x, y, z)] = role
    for i, (x0, x1, y) in enumerate(LAMPS[:chips]):
        w.fill(x0, y, -12, x1, y, -11 if x0 == x1 else -12, f"lamp{i}")
    return w


ROLE_TEXTURE["core_glow"] = "part_glow"
TINT["core_glow"] = TINT_CORE_IN_WEAPON
ROLE_TEXTURE["weapon_teal"] = "part_glow"
TINT["weapon_teal"] = 5
LIT = set(WARDEN_LIT) | {"plasma", "plasma_hot", "plasma_lit", "plasma_white", "plasma_hot_dark", "power_on", CELL, FIELD, GLYPH, LAMP, "turret_eye"}  # roles drawn at full brightness whatever the light
for i in range(len(LAMPS)):
    ROLE_TEXTURE[f"lamp{i}"] = "part_glow"
    TINT[f"lamp{i}"] = TINT_LAMP + i
    LIT.add(f"lamp{i}")


# ---- the Pulse Repeater Rifle (D183): two stacked barrels, a drum, a fore grip; the stock is whichever of the three is fitted ----
RIFLE_STOCKS = ["compact_stock", "skeleton_stock", "braced_stock"]  # the item's "stock" property picks the model by this order
# breech lamps on the back block: six on its sides (two voxels long), three on its top beside the cap; (x0, x1, y, z0, z1)
RIFLE_LAMPS = [(-3, -3, 4, -15, -14), (2, 2, 4, -15, -14), (-3, -3, 2, -15, -14), (2, 2, 2, -15, -14), (-3, -3, 0, -15, -14), (2, 2, 0, -15, -14),
               (-2, -2, 6, -14, -14), (1, 1, 6, -14, -14), (-1, 0, 6, -13, -13)]
RIFLE_UNIT = 0.75  # model units a voxel: 62 voxels would overrun a model's 48 units, so the rifle is drawn at three quarters and held a third larger
TINT_STOCK = 15


def rifle(stock_part, chips=0):
    w = Part("pulse_repeater_rifle")
    w.fill(-2, 0, -12, 1, 3, 14, GUNMETAL).cut(-1, 3, -12, 0, 3, 14)                                   # the rail
    for z in range(-10, 15, 4):
        w.cut(-2, 3, z, 1, 3, z)
    w.fill(-3, 1, -11, -3, 2, 13, GOLD).fill(2, 1, -11, 2, 2, 13, GOLD)
    w.fill(-2, 0, -15, 1, 5, -13, GUNMETAL).fill(-1, 6, -15, 0, 6, -14, GOLD)                          # back block and cap
    w.fill(-2, -2, -7, 1, -1, -4, DARK).cut(-1, -2, -6, 0, -1, -5).fill(-1, -2, -6, 0, -1, -6, GOLD)     # trigger
    w.fill(-3, 4, -5, 2, 7, -5, GOLD).fill(-3, 4, 0, 2, 7, 0, GOLD).cut(-2, 5, -5, 1, 7, -5).cut(-2, 5, 0, 1, 7, 0)   # the Core's cradle
    w.fill(-2, 4, -4, 1, 7, -1, "core_glow").fill(-2, 4, -4, 1, 4, -1, GUNMETAL).fill(-2, 7, -4, 1, 7, -1, GUNMETAL).fill(-1, 7, -3, 0, 7, -2, "core_glow")
    w.fill(-1, 3, 15, 0, 5, 32, "mat_barrel").fill(-1, -1, 15, 0, 1, 32, "mat_barrel")                 # the two barrels and their bores
    w.fill(-1, 4, 33, 0, 4, 33, "weapon_teal").fill(-1, 0, 33, 0, 0, 33, "weapon_teal")
    for z in (15, 23, 31):                                                                            # three gold clamps
        w.fill(-2, -2, z, 1, 6, z + 1, GOLD).fill(-1, 3, z, 0, 5, z + 1, "mat_barrel").fill(-1, -1, z, 0, 1, z + 1, "mat_barrel").fill(-1, 2, z, 0, 2, z + 1, DARK)
    w.fill(-1, -7, 19, 0, -3, 21, DARK).fill(-1, -7, 18, 0, -7, 22, GUNMETAL)                          # fore grip
    w.fill(-3, -8, 1, 2, -1, 8, "mat_cell").cut(-3, -8, 1, 2, -8, 1).cut(-3, -8, 8, 2, -8, 8).cut(-3, -1, 1, 2, -1, 1).cut(-3, -1, 8, 2, -1, 8)   # the drum
    w.fill(-3, -6, 3, -3, -3, 6, "weapon_teal").fill(2, -6, 3, 2, -3, 6, "weapon_teal").fill(-3, -5, 4, -3, -4, 5, GOLD).fill(2, -5, 4, 2, -4, 5, GOLD).fill(-3, -8, 2, 2, -8, 7, DARK)
    for i in range(9):                                                                                # the grip
        w.fill(-2, -1 - i, -13 - i // 2, 1, -1 - i, -9 - i // 2, "mat_grip")
    for groove in (2, 5, 8):
        w.fill(-2, -1 - groove, -10 - groove // 2, 1, -1 - groove, -10 - groove // 2, DARK).cut(-2, -1 - groove, -9 - groove // 2, 1, -1 - groove, -9 - groove // 2)
    w.fill(-2, -10, -17, 1, -10, -13, DARK)
    w.fill(-1, 4, -11, 0, 5, -9, DARK).fill(-2, 6, -10, 1, 9, -10, "mat_optic").cut(-1, 7, -10, 0, 8, -10)   # ring sight and front post
    w.fill(-1, 6, 10, 0, 7, 10, "mat_optic").fill(-1, 8, 10, 0, 8, 10, GOLD)
    for (x, y, z), role in stock_part.cubes.items():
        w.cubes[(x, y, z)] = "mat_stock" if role == MAT else role
    for i, (x0, x1, y, z0, z1) in enumerate(RIFLE_LAMPS[:chips]):
        w.fill(x0, y, z0, x1, y, z1, f"lamp{i}")
    return w


ROLE_TEXTURE["mat_stock"] = "part_metal"
TINT["mat_stock"] = TINT_STOCK


# ---- the Arc Disruptor (D391, D403): the Coil Cage. The family's rail and back block, three dark coils on a thin rod with a
# gap after each that lights as it charges, and four ribs round a ball at the muzzle; the stock is whichever of the three is
# fitted, and the emitter the standard cage, the Flood Cage (six ribs, a larger ball) or the Needle Coil (a fourth coil, a
# narrow cage, a long tip). Its nine breech lamps are always on the model and dark where no chip is fitted.
ARC_EMITTERS = ["cage", "flood_cage", "needle_coil"]  # the item's "emitter" property picks the model by this order
ARC_UNIT = 0.56  # 84 voxels with the Braced Stock and the Needle Coil: 47 of a model's 48 units
ARC_BACK = (0, 1, 8)  # the point of it that lies on the middle of a back (D395): on the rail, about the middle of its length
ARC_DEPTH = 7  # the voxels from there to the side on the back: its coils reach six, the Flood Cage's ribs nine up past the shoulder


def disc(w, z0, z1, r, role, r0=0.0, cy=2):
    """A round section about the weapon's middle line (x = 0, y = cy); r0 leaves a hole."""
    reach = int(r) + 2
    for x in range(-reach, reach):
        for y in range(-reach, reach):
            d = ((x + 0.5) ** 2 + (y + 0.5) ** 2) ** 0.5
            if r0 <= d <= r:
                w.fill(x, cy + y, z0, x, cy + y, z1, role)
    return w


def arc_cage(w, z0, length, amp, ribs, ball, rib="mat_barrel", lit="node4"):
    import math
    centre = round(z0 + length / 2)
    for i in range(length * 4 + 1 if rib else 0):
        t = i / (length * 4)
        z, rr = round(z0 + length * t), 2.2 + amp * math.sin(math.pi * t)
        for a in range(ribs):
            ang = math.pi / ribs + a * 2 * math.pi / ribs
            for r in (rr, rr - 1):
                x, y = math.floor(r * math.cos(ang)), math.floor(2 + r * math.sin(ang))
                w.fill(x, y, z, x, y, z, rib)
    reach = int(ball) + 2 if lit else 0
    for x in range(-reach, reach):
        for y in range(-reach, reach):
            for z in range(-reach, reach):
                if ((x + 0.5) ** 2 + (y + 0.5) ** 2 + (z + 0.5) ** 2) ** 0.5 <= ball:
                    w.fill(x, 2 + y, centre + z, x, 2 + y, centre + z, lit)   # the ball: the last to light
    if rib:
        disc(w, z0 + length, z0 + length + 1, 2.2, GOLD)


ARC_CAGES = [(13, 5.6, 4, 3.3), (15, 7.6, 6, 4.3), (14, 3.2, 4, 2.3)]  # an emitter's cage: its length, its swell, its ribs, its ball


def arc_orb(emitter):
    """The ball alone, where it sits in the weapon: a model of its own, so the client can turn it in its cage (D403)."""
    p = Part(f"arc_orb_e{emitter}")
    end = (26 if emitter == 2 else 21) + 5
    length, amp, ribs, ball = ARC_CAGES[emitter]
    arc_cage(p, end + 1, length, amp, ribs, ball, rib=None, lit="node4")
    return p


def arc_emitter(name, emitter):
    """D438: an emitter as a part of its own: the emitter end of the weapon (its last coil, the collar and the cage), cut off at the
    body. Like every barrel it begins at z 13, where the pistol's rail ends, so a weapon's seat puts it at the end of its own rail."""
    p, z = Part(name), 13
    disc(p, z, z + 6, 1.6, MAT)
    disc(p, z + 1, z + 3, 5.3, DARK, 1.6)
    disc(p, z + 1, z + 1, 5.3, GOLD, 4.3)
    disc(p, z + 3, z + 3, 5.3, GOLD, 4.3)
    disc(p, z + 4, z + 5, 2.7, TEAL, 1.6)
    disc(p, z + 6, z + 7, 3.2, GOLD)
    if emitter == 1:
        arc_cage(p, z + 7, 15, 7.6, 6, 4.3, MAT, TEAL)
        disc(p, z + 24, z + 24, 1.2, TEAL)
    else:
        arc_cage(p, z + 7, 14, 3.2, 4, 2.3, MAT, TEAL)
        disc(p, z + 23, z + 27, 1.2, DARK)
        disc(p, z + 28, z + 29, 1.2, TEAL)
    return p


def arc_disruptor(stock_part, emitter=0, ball=True):
    w = Part("arc_disruptor")
    w.fill(-2, 0, -12, 1, 3, 9, GUNMETAL).cut(-1, 3, -12, 0, 3, 9)                                     # the rail
    for z in range(-10, 10, 4):
        w.cut(-2, 3, z, 1, 3, z)
    w.fill(-3, 1, -11, -3, 2, 8, GOLD).fill(2, 1, -11, 2, 2, 8, GOLD)
    w.fill(-2, 0, -15, 1, 5, -13, GUNMETAL).fill(-1, 6, -15, 0, 6, -14, GOLD)                          # back block and cap
    w.fill(-2, -2, -7, 1, -1, -4, DARK).cut(-1, -2, -6, 0, -1, -5).fill(-1, -2, -6, 0, -1, -6, GOLD)     # trigger
    w.fill(-3, 4, -10, 2, 7, -10, GOLD).fill(-3, 4, -5, 2, 7, -5, GOLD).cut(-2, 5, -10, 1, 7, -10).cut(-2, 5, -5, 1, 7, -5)   # the Core's cradle
    w.fill(-2, 4, -9, 1, 7, -6, "core_glow").fill(-2, 4, -9, 1, 4, -6, GUNMETAL).fill(-2, 7, -9, 1, 7, -6, GUNMETAL).fill(-1, 7, -8, 0, 7, -7, "core_glow")
    w.fill(-2, -2, -2, 1, -1, 7, GUNMETAL).fill(-2, -2, -2, 1, -2, 7, DARK)                             # the belly
    w.fill(-4, -8, -2, 3, -3, 6, "mat_cell").cut(-4, -8, -2, -4, -8, 6).cut(3, -8, -2, 3, -8, 6).cut(-4, -3, -2, -4, -3, 6).cut(3, -3, -2, 3, -3, 6)   # the cell
    w.fill(-4, -6, 0, -4, -5, 4, "weapon_teal").fill(3, -6, 0, 3, -5, 4, "weapon_teal").fill(-3, -8, 2, 2, -8, 2, GOLD)
    for i in range(9):                                                                                # the grip
        w.fill(-2, -1 - i, -13 - i // 2, 1, -1 - i, -9 - i // 2, "mat_grip")
    for groove in (2, 5, 8):
        w.fill(-2, -1 - groove, -10 - groove // 2, 1, -1 - groove, -10 - groove // 2, DARK).cut(-2, -1 - groove, -9 - groove // 2, 1, -1 - groove, -9 - groove // 2)
    w.fill(-2, -10, -17, 1, -10, -13, DARK)
    coils = [11, 16, 21, 26] if emitter == 2 else [11, 16, 21]
    end = coils[-1] + 5
    disc(w, 10, end, 1.6, "mat_barrel")                                                               # the rod
    for n, z in enumerate(coils):                                                                     # the coils, a lit gap after each
        disc(w, z, z + 2, 5.3, DARK, 1.6)
        disc(w, z, z, 5.3, GOLD, 4.3)
        disc(w, z + 2, z + 2, 5.3, GOLD, 4.3)
        disc(w, z + 3, z + 4, 2.7, f"node{min(3, n)}", 1.6)
    disc(w, end, end + 1, 3.2, GOLD)
    lit = "node4" if ball else None
    if emitter == 1:
        arc_cage(w, end + 1, 15, 7.6, 6, 4.3, lit=lit)
        disc(w, end + 18, end + 18, 1.2, "node4")
    elif emitter == 2:
        arc_cage(w, end + 1, 14, 3.2, 4, 2.3, lit=lit)
        disc(w, end + 17, end + 21, 1.2, DARK)
        disc(w, end + 22, end + 23, 1.2, "node4")
    else:
        arc_cage(w, end + 1, 13, 5.6, 4, 3.3, lit=lit)
        disc(w, end + 16, end + 16, 1.2, "node4")
    w.fill(-3, 4, 5, 2, 10, 6, "mat_optic").cut(-2, 5, 5, 1, 9, 6)                                      # the ring sight
    for (x, y) in ((-3, 4), (2, 4), (-3, 10), (2, 10)):
        w.cut(x, y, 5, x, y, 6)
    w.fill(-1, 7, 5, 0, 7, 5, "weapon_teal")
    for (x, y, z), role in stock_part.cubes.items():
        w.cubes[(x, y, z)] = "mat_stock" if role == MAT else role
    for i, (x0, x1, y, z0, z1) in enumerate(RIFLE_LAMPS):
        w.fill(x0, y, z0, x1, y, z1, f"lamp{i}")
    return w



# ---- the Longshot Lance (D202, D250): the Split Rail. Whatever barrel and optic are fitted it shows the long rails and the side
# scope; the stock is whichever of the three is fitted, clamped two voxels further back than on the rifle. Its five nodes are
# tinted one by one in code as it charges (D244).
LANCE_UNIT = 0.57  # 83 voxels with the Braced Stock: 47.3 of a model's 48 units
LANCE_NODES = [20, 26, 37, 43, 48]
TINT_NODE = 16  # node i takes tint 16 + i
LANCE_LAMPS = [(x0, x1, y, z0 - 2, z1 - 2) for (x0, x1, y, z0, z1) in RIFLE_LAMPS]


def lance(stock_part, chips=0):
    w = Part("longshot_lance")
    w.fill(-2, 0, -14, 1, 3, 14, GUNMETAL).cut(-1, 3, -14, 0, 3, 14)                                   # the rail
    for z in range(-12, 15, 4):
        w.cut(-2, 3, z, 1, 3, z)
    w.fill(-3, 1, -13, -3, 2, 13, GOLD).fill(2, 1, -13, 2, 2, 13, GOLD)
    w.fill(-2, 0, -17, 1, 5, -15, GUNMETAL).fill(-1, 6, -17, 0, 6, -16, GOLD)                          # back block and cap
    w.fill(-2, -2, -9, 1, -1, -6, DARK).cut(-1, -2, -8, 0, -1, -7).fill(-1, -2, -8, 0, -1, -8, GOLD)     # trigger
    w.fill(-3, 4, -7, 2, 7, -7, GOLD).fill(-3, 4, -2, 2, 7, -2, GOLD).cut(-2, 5, -7, 1, 7, -7).cut(-2, 5, -2, 1, 7, -2)   # the Core's cradle
    w.fill(-2, 4, -6, 1, 7, -3, "core_glow").fill(-2, 4, -6, 1, 4, -3, GUNMETAL).fill(-2, 7, -6, 1, 7, -3, GUNMETAL).fill(-1, 7, -5, 0, 7, -4, "core_glow")
    for i in range(9):                                                                                # the grip
        w.fill(-2, -1 - i, -15 - i // 2, 1, -1 - i, -11 - i // 2, "mat_grip")
    for groove in (2, 5, 8):
        w.fill(-2, -1 - groove, -12 - groove // 2, 1, -1 - groove, -12 - groove // 2, DARK).cut(-2, -1 - groove, -11 - groove // 2, 1, -1 - groove, -11 - groove // 2)
    w.fill(-2, -10, -19, 1, -10, -15, DARK)
    end, mid = 49, 32                                                                                  # the two prongs
    w.fill(-1, 4, 15, 0, 5, end, "mat_barrel").fill(-1, -1, 15, 0, 0, end, "mat_barrel")
    w.fill(-2, -2, 15, 1, 6, 16, GOLD).fill(-1, 4, 15, 0, 5, 16, "mat_barrel").fill(-1, -1, 15, 0, 0, 16, "mat_barrel").fill(-1, 1, 15, 0, 3, 16, DARK)
    w.fill(-2, 3, mid, 1, 6, mid + 1, GOLD).fill(-1, 4, mid, 0, 5, mid + 1, "mat_barrel").fill(-2, -2, mid, 1, 1, mid + 1, GOLD).fill(-1, -1, mid, 0, 0, mid + 1, "mat_barrel")
    w.fill(-1, 4, end + 1, 0, 5, end + 2, GOLD).fill(-1, -1, end + 1, 0, 0, end + 2, GOLD)
    for n, z in enumerate(LANCE_NODES):                                                               # the nodes between them
        w.fill(-1, 2, z, 0, 2, z, f"node{n}").fill(-1, 3, z, 0, 3, z, DARK).fill(-1, 1, z, 0, 1, z, DARK)
    w.fill(-1, 2, 17, 0, 2, 18, DARK).fill(-1, 2, 19, 0, 2, 19, GOLD)                                   # the slug at the breech
    w.fill(-2, -5, 0, 1, -1, 12, "mat_cell").fill(-2, -3, 1, -2, -3, 11, "weapon_teal").fill(1, -3, 1, 1, -3, 11, "weapon_teal").fill(-2, -5, 0, 1, -5, 12, DARK)   # the flat cell
    w.fill(-3, 4, -10, -3, 5, -8, DARK).fill(-3, 4, 6, -3, 5, 8, DARK)                                  # the scope on the left side
    w.fill(-5, 4, -14, -4, 6, 12, "mat_optic").fill(-6, 3, 13, -3, 7, 16, "mat_optic").fill(-5, 4, 17, -4, 6, 17, "weapon_teal").fill(-5, 4, -15, -4, 6, -15, "weapon_teal")
    w.fill(-5, 7, -6, -4, 7, -5, GOLD).fill(-5, 7, 2, -4, 7, 3, GOLD)
    for (x, y, z), role in stock_part.cubes.items():
        w.cubes[(x, y, z - 2)] = "mat_stock" if role == MAT else role
    for i, (x0, x1, y, z0, z1) in enumerate(LANCE_LAMPS[:chips]):
        w.fill(x0, y, z0, x1, y, z1, f"lamp{i}")
    return w


for _n in range(len(LANCE_NODES)):
    ROLE_TEXTURE[f"node{_n}"] = "part_glow"
    TINT[f"node{_n}"] = TINT_NODE + _n
    LIT.add(f"node{_n}")


# ---- the Mag Driver (D339, D346): carried on the shoulder. A slab-sided beam with a hammer head; its back is the stock, a hook
# curved down behind the shoulder, with the magazine set into the curve. Whatever barrel is fitted it shows the one beam
# (D349); the hook is whichever of the three stocks is fitted (D348). The five lights of the channel, the hook's vents and
# the bore are the charge nodes; the magazine's windows are tinted one by one as rounds are spent (D351); the nine breech
# lamps are always on the model and dark where no chip is fitted, so there is one model a stock, not one a lamp count.
DRIVER_UNIT = 0.39  # 121 voxels: 47.2 of a model's 48 units
DRIVER_WINDOWS = 8  # the windows of the full hook; the short hook shows the first of them
TINT_ROUND = TINT_NODE + len(LANCE_NODES)  # window i takes tint 21 + i
DRIVER_LAMPS = [(-5, -5, 8, -8, -7), (4, 4, 8, -8, -7), (-5, -5, 6, -8, -7), (4, 4, 6, -8, -7), (-5, -5, 4, -8, -7), (4, 4, 4, -8, -7),
                (-3, -2, 11, -9, -9), (-1, 0, 11, -9, -9), (1, 2, 11, -9, -9)]
DRIVER_SHOULDER = (0, -3, 0)  # the middle of the saddle's underside: the point that rests on the shoulder


def driver_hook(w, stock):
    """stock 0 the Compact Stock (a short hook), 1 the Skeleton Stock (open ribs), 2 the Braced Stock (the full hook with a keel)."""
    cy, cz, end = -12, -12, (196 if stock == 0 else 236)
    mag_end = end - 12
    for y in range(-44, 15):
        for z in range(-44, -11):
            dy, dz = y + 0.5 - cy, z + 0.5 - cz
            r, th = math.hypot(dy, dz), math.degrees(math.atan2(dy, dz)) % 360
            if th < 90 or th > end:
                continue
            if stock == 2 and 23.5 < r <= 26 and 120 < th < end - 14:
                w.fill(-1, y, z, 0, y, z, "mat_stock")                                                    # the keel
                continue
            if r < 12 or r > 23.5:
                continue
            role = "mat_stock"
            if r < 13.1:
                role = DARK                                                                           # the padding
            elif r > 22.3:
                role = "node2" if (104 < th < end - 8 and int(th // 9) % 2 == 0) else GUNMETAL           # the spine and its vents
            if th > end - 5 or th < 94:
                role = GOLD
            mag = 15 <= r <= 20.6 and 116 <= th <= mag_end
            if stock == 1 and not mag and role == "mat_stock" and int(th // 11) % 2 == 1 and 100 < th < end - 6:
                continue                                                                              # open ribs
            w.fill(-5, y, z, 4, y, z, role)
            if mag:
                lip = th < 119 or th > mag_end - 3
                w.fill(-6, y, z, 5, y, z, GOLD if lip else "mat_cell")
                if not lip and 17 <= r <= 18.7 and (th - 120) % 13 < 7 and th >= 120:
                    window = f"round{min(DRIVER_WINDOWS - 1, int((th - 120) // 13))}"
                    w.fill(-6, y, z, -6, y, z, window).fill(5, y, z, 5, y, z, window)
                elif not lip and (r < 15.9 or r > 19.8):
                    w.fill(-6, y, z, -6, y, z, DARK).fill(5, y, z, 5, y, z, DARK)


def mag_driver(stock):
    w = Part("mag_driver")
    w.fill(-5, 0, -12, 4, 11, 78, "mat_barrel")                                                        # the beam
    w.cut(-5, 0, -12, -5, 0, 78).cut(4, 0, -12, 4, 0, 78).cut(-5, 11, -12, -5, 11, 78).cut(4, 11, -12, 4, 11, 78)
    w.fill(-6, -1, -12, 5, 12, -11, GOLD).fill(-6, -1, 11, 5, 12, 12, GOLD).fill(-5, 0, -10, 4, 11, 10, GUNMETAL)   # the jacket over the shoulder
    w.fill(-5, 4, 16, -5, 7, 68, DARK).fill(4, 4, 16, 4, 7, 68, DARK)                                   # the channel, each side
    for n, z in enumerate((18, 28, 38, 48, 58)):
        w.fill(-5, 5, z, -5, 6, z + 7, f"node{n}").fill(4, 5, z, 4, 6, z + 7, f"node{n}")
    for z in range(48, 67, 4):
        w.cut(-3, 11, z, 2, 11, z + 1)                                                                # vent notches
    w.fill(-7, -3, 70, 6, 14, 82, "mat_barrel")                                                        # the hammer head
    w.cut(-7, -3, 70, -7, -3, 82).cut(6, -3, 70, 6, -3, 82).cut(-7, 14, 70, -7, 14, 82).cut(6, 14, 70, 6, 14, 82).cut(-7, -3, 70, 6, -2, 70).cut(-7, 13, 70, 6, 14, 70)
    w.fill(-7, -2, 81, 6, 13, 82, GOLD).fill(-5, 0, 82, 4, 11, 82, GUNMETAL).fill(-2, 3, 82, 1, 8, 82, DARK).fill(-1, 4, 82, 0, 7, 82, "node4")
    for z in (73, 77):
        w.fill(-7, 2, z, -7, 9, z + 1, DARK).fill(6, 2, z, 6, 9, z + 1, DARK)
    for z in range(38, 64, 5):
        w.fill(-4, -3, z, 3, -1, z + 1, DARK)                                                         # cooling fins
    w.fill(-1, -2, 37, 0, -1, 65, GUNMETAL)
    w.fill(-1, 12, 24, 0, 15, 25, DARK).fill(-1, 12, 44, 0, 15, 45, DARK).fill(-1, 16, 24, 0, 17, 45, GUNMETAL).fill(-1, 17, 30, 0, 17, 39, GOLD)   # carry handle
    driver_hook(w, stock)
    w.fill(-3, 12, -3, 2, 15, -3, GOLD).fill(-3, 12, 2, 2, 15, 2, GOLD).fill(-2, 12, -2, 1, 15, 1, "core_glow")       # the Core's cradle
    w.fill(-2, 12, -2, 1, 12, 1, GUNMETAL).fill(-2, 15, -2, 1, 15, 1, GUNMETAL).fill(-1, 15, -1, 0, 15, 0, "core_glow")
    w.fill(-6, -3, -10, 5, -1, 10, "mat_stock").fill(-5, -3, -9, 4, -3, 9, DARK).fill(-6, -2, -10, 5, -2, -10, GOLD).fill(-6, -2, 10, 5, -2, 10, GOLD)   # the saddle
    w.fill(-6, -6, -6, -6, -3, 6, "mat_stock").fill(-6, -6, -6, -6, -6, 6, DARK)
    w.fill(-2, -3, 22, 1, -1, 34, GUNMETAL)                                                            # the grip under the beam
    for i in range(9):
        back = i // 2
        w.fill(-2, -4 - i, 26 - back, 1, -4 - i, 30 - back, "mat_grip")
        if i % 3 == 2:
            w.fill(-2, -4 - i, 30 - back, 1, -4 - i, 30 - back, DARK)
    w.fill(-2, -13, 22, 1, -13, 26, DARK)
    w.fill(-1, -8, 31, 0, -8, 35, DARK).fill(-1, -8, 35, 0, -4, 35, DARK).fill(-1, -6, 32, 0, -5, 32, GOLD)
    w.fill(4, 11, 28, 9, 12, 30, DARK).fill(10, 10, 24, 13, 14, 38, "mat_optic").fill(11, 11, 39, 12, 13, 39, "weapon_teal").fill(11, 11, 23, 12, 13, 23, "weapon_teal")   # the boxed sight
    w.fill(10, 15, 28, 13, 15, 29, GOLD).fill(10, 15, 33, 13, 15, 34, GOLD)
    for i, (x0, x1, y, z0, z1) in enumerate(DRIVER_LAMPS):
        w.fill(x0, y, z0, x1, y, z1, f"lamp{i}")
    return w


for _n in range(DRIVER_WINDOWS):
    ROLE_TEXTURE[f"round{_n}"] = "part_glow"
    TINT[f"round{_n}"] = TINT_ROUND + _n
    LIT.add(f"round{_n}")


# ---- the Siege Launcher (D532 to D545): the Siege Tube of tools/preview/launcher_refined.html, over the right shoulder. One great
# round tube; the drum of four beside it behind the shoulder, with a pip for each rocket and a chamber cap that shows the
# warhead's metal while its rocket is in; the guide box by the eye, its screen facing back with a reticle; four strakes that
# brighten while a rocket is guided; a flared exhaust; the loaded rocket in the mouth, its warhead in the Warhead's metal
# (Standard a rounded nose, Breacher a fluted spike, Frag a grooved ball), dark while the drum is empty. The Wide Bore is wider
# with a flared mouth, the Long Tube longer. One model a barrel shape and warhead; the rest is tinted. Nine breech lamps sit on
# the jacket's outer side behind the guide box, dark where no chip is fitted.
LAUNCHER_BARRELS = ["", "wide_bore", "long_tube"]  # the item's "launcher" property is barrel * 3 + warhead, by these orders
LAUNCHER_WARHEADS = ["standard_warhead", "breacher_warhead", "frag_warhead"]
TINT_STRAKE = TINT_ROUND + DRIVER_WINDOWS  # 29: the strakes, bright while guided
TINT_CHAMBER = TINT_STRAKE + 1             # 30 to 33: chamber k's cap, the Warhead's metal while loaded
TINT_CHAMBER_LIGHT = TINT_CHAMBER + 4      # 34 to 37: chamber k's light, teal while loaded
TINT_LOAD_HEAD, TINT_LOAD_BODY, TINT_LOAD_LIGHT, TINT_LOAD_GOLD = TINT_CHAMBER_LIGHT + 4, TINT_CHAMBER_LIGHT + 5, TINT_CHAMBER_LIGHT + 6, TINT_CHAMBER_LIGHT + 7  # 38 to 41: the rocket in the mouth
LAUNCHER_SHOULDER = (0, -3, 0)  # on the shoulder's middle, as on the page: the tube four voxels outboard of it, clear of the head
LAUNCHER_UNIT = 0.26  # 183 voxels with the Long Tube: 47.6 of a model's 48 units


def js_round(x):
    return math.floor(x + 0.5)


def tube_ring(w, xc, yc, z0, z1, r1, r0, role):
    """A ring (or with r0 below zero a disc) across the length: every voxel whose middle lies within r1 and beyond r0 of (xc, yc)."""
    for x in range(math.floor(xc - r1 - 1), math.ceil(xc + r1) + 1):
        for y in range(math.floor(yc - r1 - 1), math.ceil(yc + r1) + 1):
            d = math.hypot(x + 0.5 - xc, y + 0.5 - yc)
            if d > r1 or d <= r0:
                continue
            if role is None:
                w.cut(x, y, z0, x, y, z1)
            else:
                w.fill(x, y, z0, x, y, z1, role)


def warhead_len(r, kind):
    return js_round(r * 2.6) if kind == 1 else js_round(r * 1.6)


def launcher_warhead(w, xc, yc, z_tip, r, kind, head="mat_optic", light="weapon_teal", ember="ember", gold=GOLD):
    length = warhead_len(r, kind)
    for i in range(length + 1):
        z, f = z_tip - i, i / length
        if kind == 0:
            rr = r * math.sqrt(min(1, f * 1.15))
        elif kind == 1:
            rr = max(0.7, r * f)
        else:
            rr = r * math.sqrt(max(0, 1 - (1 - f) * (1 - f)))
        tube_ring(w, xc, yc, z, z, rr + 0.01, -1, head)
        if kind == 1 and i % 3 == 1:
            tube_ring(w, xc, yc, z, z, rr + 0.01, rr - 1.2, DARK)
        if kind == 2 and i % 2 == 1:
            tube_ring(w, xc, yc, z, z, rr + 0.01, rr - 1, DARK)
    tube_ring(w, xc, yc, z_tip - length - 1, z_tip - length - 1, r + 0.01, -1, gold)
    if kind == 0:
        tube_ring(w, xc, yc, z_tip, z_tip, max(0.8, r * 0.35), -1, light)
    if kind == 1:
        tube_ring(w, xc, yc, z_tip, z_tip, 0.8, -1, gold)
    if kind == 2:
        tube_ring(w, xc, yc, z_tip - length + 2, z_tip - length + 2, r + 0.01, r - 1, ember)


def launcher_drum(w, dx, dy, dr, pips=True):
    """The launcher's drum of four about (dx, dy): its body, gold ends, a dark band, chamber k's cap and light, a pip a rocket on
    the outer face, the teal hub behind. A piece of its own (D607): it turns a quarter round with each shot. The pips stand off
    its face and stay on the body as a gauge (D609): turned half round they would sink into the tube."""
    tube_ring(w, dx, dy, -36, -10, dr, -1, "mat_cell")
    tube_ring(w, dx, dy, -37, -37, dr + 1, -1, GOLD)
    tube_ring(w, dx, dy, -9, -9, dr + 1, -1, GOLD)
    tube_ring(w, dx, dy, -23, -23, dr + 0.6, dr - 1, DARK)
    for k in range(4):
        ka = math.pi / 4 + k * math.pi / 2
        cx, cy = dx + math.cos(ka) * 4, dy + math.sin(ka) * 4
        tube_ring(w, cx, cy, -9, -8, 2.4, -1, f"chamber{k}")
        tube_ring(w, cx, cy, -7, -7, 1.2, -1, f"chamber_light{k}")
        px = math.floor(dx - dr - 1)
        if pips:
            w.fill(px, dy - 4 + k * 2, -30, px, dy - 4 + k * 2, -27, f"round{k}")
    tube_ring(w, dx, dy, -38, -38, 1.5, -1, "weapon_teal")


def launcher_drum_axis(bar):
    """Where the drum turns about, in the launcher's voxels as siege_launcher() returns them (after its shift of four): x, y."""
    R = 10 + [(0, 0), (2, -10), (-1, 26)][bar][0]
    return (-R - 8 - 4, R - 1 - 2)


def siege_launcher(bar, war, piece="all"):
    """bar: 0 any ordinary barrel, 1 the Wide Bore, 2 the Long Tube; war: 0 Standard, 1 Breacher, 2 Frag. piece: "all" the whole
    launcher (frames and icons); "body" all but the drum, and nothing where the drum turns; "drum" the drum alone (D607)."""
    w = Part("siege_launcher")
    grow, longer = [(0, 0), (2, -10), (-1, 26)][bar]
    R = 10 + grow
    yc, z0, z1 = R - 1, -46, 110 + longer
    tube_ring(w, 0, yc, z0 + 7, z1 - 8, R, R - 2, "mat_barrel")                                     # the tube
    tube_ring(w, 0, yc, -14, 16, R + 1.2, R - 1, GUNMETAL)                                          # the jacket over the shoulder
    tube_ring(w, 0, yc, -15, -15, R + 2, R - 1, GOLD)
    tube_ring(w, 0, yc, 17, 17, R + 2, R - 1, GOLD)
    for z in range(30, z1 - 20 + 1, 16):                                                          # bands
        tube_ring(w, 0, yc, z, z + 1, R + 1.2, R - 1, GOLD)
        tube_ring(w, 0, yc, z + 3, z + 3, R + 0.6, R - 1, DARK)
    for st in range(4):                                                                           # the strakes
        a = math.pi / 4 + st * math.pi / 2
        sx, sy = js_round(math.cos(a) * (R + 0.6) - 0.5), js_round(yc + math.sin(a) * (R + 0.6) - 0.5)
        w.fill(sx, sy, 22, sx, sy, z1 - 24, "strake")
    flare = 1.4 if bar == 1 else 0
    tube_ring(w, 0, yc, z1 - 8, z1, R + 2.2 + flare, R - 2, "mat_barrel")                           # the muzzle
    tube_ring(w, 0, yc, z1 - 8, z1 - 8, R + 2.6 + flare, R - 2, GOLD)
    tube_ring(w, 0, yc, z1, z1, R + 2.6 + flare, R - 2, GOLD)
    tube_ring(w, 0, yc, z1, z1, R - 2, R - 3, "weapon_teal")
    # the rocket in the mouth: always drawn, dark while the drum is empty
    launcher_warhead(w, 0, yc, z1 - 3, R - 4, war, head="load_head", light="load_light", ember="load_light", gold="load_gold")
    tube_ring(w, 0, yc, z1 - 30, z1 - 4 - warhead_len(R - 4, war) - 2, R - 4, -1, "load_body")
    tube_ring(w, 0, yc, z0, z0 + 6, R + 2.2, R - 1, DARK)                                           # the exhaust
    tube_ring(w, 0, yc, z0, z0, R + 2.6, R + 1, GOLD)
    tube_ring(w, 0, yc, z0 + 3, z0 + 3, R - 1, -1, "ember")
    tube_ring(w, 0, yc, z0 + 6, z0 + 6, R - 1, -1, DARK)
    for f in range(4):
        fa = f * math.pi / 2
        fx, fy = js_round(math.cos(fa) * (R + 3) - 0.5), js_round(yc + math.sin(fa) * (R + 3) - 0.5)
        w.fill(min(0, fx), min(yc, fy), z0 + 1, max(0, fx), max(yc, fy), z0 + 2, GUNMETAL)
    # the drum of four: chamber k's cap and light show its rocket, a pip each on the outer face
    dx, dy, dr = -R - 8, yc - 2, 7.5
    launcher_drum(w, dx, dy, dr)
    drum = Part("siege_launcher_drum")
    launcher_drum(drum, dx, dy, dr, pips=False)
    w.fill(js_round(dx) + 4, dy - 2, -34, -R + 1, dy + 2, -12, GUNMETAL)
    # the guide box by the eye; its screen faces back with a reticle
    gx = R + 2
    w.fill(gx - 1, yc + 1, 22, gx, yc + 2, 26, DARK).fill(gx + 1, yc - 2, 16, gx + 6, yc + 5, 44, GUNMETAL).fill(gx + 2, yc - 1, 45, gx + 5, yc + 4, 45, DARK).fill(gx + 3, yc, 45, gx + 4, yc + 3, 45, "weapon_teal")
    w.fill(gx + 1, yc - 2, 15, gx + 6, yc + 5, 15, DARK).fill(gx + 2, yc + 1, 15, gx + 5, yc + 2, 15, "reticle").fill(gx + 3, yc - 1, 15, gx + 4, yc + 4, 15, "reticle")
    w.fill(gx + 1, yc + 6, 26, gx + 6, yc + 6, 27, GOLD).fill(gx + 1, yc + 6, 36, gx + 6, yc + 6, 37, GOLD)
    # the Core's cradle on top of the jacket
    cy0 = yc + R + 1
    w.fill(-3, cy0, -2, 2, cy0 + 3, -2, GOLD).fill(-3, cy0, 3, 2, cy0 + 3, 3, GOLD).fill(-2, cy0, -1, 1, cy0 + 3, 2, "core_glow")
    w.fill(-2, cy0, -1, 1, cy0, 2, GUNMETAL).fill(-2, cy0 + 3, -1, 1, cy0 + 3, 2, GUNMETAL).fill(-1, cy0 + 3, 0, 0, cy0 + 3, 1, "core_glow")
    # the saddle, the grip under the tube, a brace, and the stock block behind the shoulder
    sw, sy = 7, -1
    w.fill(-sw, sy - 2, -12, sw - 1, sy, 12, "mat_stock").fill(-sw + 1, sy - 2, -11, sw - 2, sy - 2, 11, DARK).fill(-sw, sy - 1, -12, sw - 1, sy - 1, -12, GOLD).fill(-sw, sy - 1, 12, sw - 1, sy - 1, 12, GOLD)
    w.fill(-sw, sy - 5, -7, -sw, sy - 2, 7, "mat_stock").fill(-sw, sy - 5, -7, -sw, sy - 5, 7, DARK)
    gz, gy, rows = 32, -4, 10
    w.fill(-2, gy + 1, gz - 8, 1, gy + 3, gz + 4, GUNMETAL)
    for i in range(rows):
        back = i // 2
        w.fill(-2, gy - i, gz - 4 - back, 1, gy - i, gz - back, "mat_grip")
        if i % 3 == 2:
            w.fill(-2, gy - i, gz - back, 1, gy - i, gz - back, DARK)
    bb = (rows - 1) // 2
    w.fill(-2, gy - rows, gz - 4 - bb, 1, gy - rows, gz - bb, DARK)
    w.fill(-1, gy - 4, gz + 1, 0, gy - 4, gz + 5, DARK).fill(-1, gy - 4, gz + 5, 0, gy, gz + 5, DARK).fill(-1, gy - 2, gz + 2, 0, gy - 1, gz + 2, GOLD)
    w.fill(-1, -10, 66, 0, -1, 68, DARK).fill(-1, -10, 66, 0, -10, 68, GOLD).fill(-2, -2, 64, 1, -1, 70, GUNMETAL)
    w.fill(-4, -14, -32, 3, -2, -18, "mat_stock").fill(-3, -14, -18, 2, -12, -14, "mat_stock").fill(-4, -14, -32, 3, -14, -18, DARK).fill(-4, -6, -32, 3, -6, -18, GOLD)
    # nine breech lamps on the jacket's outer side, ahead of the drum: three rows of three, standing out of the jacket
    lx = -math.floor(R + 1.2) - 1
    for i in range(9):
        row, col = i // 3, i % 3
        y, z = yc + 3 - row * 3, -2 + col * 4
        w.fill(lx, y, z, lx, y, z + 1, f"lamp{i}")
    shifted = Part("siege_launcher" if piece != "drum" else "siege_launcher_drum")
    if piece == "drum":
        shifted.cubes = {(x - 4, y, z): role for (x, y, z), role in drum.cubes.items()}
    else:  # the body leaves out every voxel the drum fills, the bracket's end in it among them, so nothing stays where the drum turns
        shifted.cubes = {(x - 4, y, z): role for (x, y, z), role in w.cubes.items() if piece == "all" or (x, y, z) not in drum.cubes}
    return shifted


def flight_rocket(war):
    """The Blast Rocket in flight (D545), the page's rocket: a finned body in the Cell's metal (tint 0), its warhead in the
    Warhead's (tint 1), gold bands, an ember at its tail. Two voxels a pixel in the world: about four fifths of a block long."""
    w = Part(f"rocket_flight_{war}")
    tube_ring(w, 0, 0, -12, 6, 3, -1, "rk_body")
    tube_ring(w, 0, 0, -6, -6, 3.2, -1, GOLD)
    tube_ring(w, 0, 0, 4, 4, 3.2, -1, GOLD)
    launcher_warhead(w, 0, 0, 13, 3, war, head="rk_head", light="rk_teal", ember="ember")
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        w.fill(min(0, dx * 5), min(0, dy * 5), -13, max(-1, dx * 5), max(-1, dy * 5), -8, DARK)  # the fins
    tube_ring(w, 0, 0, -14, -14, 2.2, -1, "ember")
    return w


ROLE_TEXTURE["rk_body"] = "part_metal"
TINT["rk_body"] = 0
ROLE_TEXTURE["rk_head"] = "part_metal"
TINT["rk_head"] = 1
ROLE_TEXTURE["rk_teal"] = "part_teal"
LIT.add("rk_teal")
ROLE_TEXTURE["ember"] = "part_ember"
LIT.add("ember")
ROLE_TEXTURE["reticle"] = "part_reticle"
LIT.add("reticle")
ROLE_TEXTURE["strake"] = "part_glow"
TINT["strake"] = TINT_STRAKE
LIT.add("strake")
for _k in range(4):
    ROLE_TEXTURE[f"chamber{_k}"] = "part_metal"
    TINT[f"chamber{_k}"] = TINT_CHAMBER + _k
    ROLE_TEXTURE[f"chamber_light{_k}"] = "part_glow"
    TINT[f"chamber_light{_k}"] = TINT_CHAMBER_LIGHT + _k
    LIT.add(f"chamber_light{_k}")
for _role, _tint, _tex in (("load_head", TINT_LOAD_HEAD, "part_metal"), ("load_body", TINT_LOAD_BODY, "part_metal"), ("load_light", TINT_LOAD_LIGHT, "part_glow"), ("load_gold", TINT_LOAD_GOLD, "part_metal")):
    ROLE_TEXTURE[_role] = _tex
    TINT[_role] = _tint
LIT.add("load_light")
LIT.add(SPARK)  # the Blast Powder's charged sparks glow, as the Frag Warhead's ember ring does


def frame():
    """The Spine Rail frame: fixed colours, never tinted."""
    f = Part("frame").fill(-2, 0, -10, 1, 3, 12, GUNMETAL).cut(-1, 3, -10, 0, 3, 12)
    for z in range(-8, 13, 4):
        f.cut(-2, 3, z, 1, 3, z)
    f.fill(-3, 1, -9, -3, 2, 11, GOLD).fill(2, 1, -9, 2, 2, 11, GOLD).fill(-2, 0, -12, 1, 5, -10, GUNMETAL).fill(-1, 6, -12, 0, 6, -11, GOLD)
    f.fill(-2, -2, -4, 1, -1, -1, DARK).cut(-1, -2, -3, 0, -1, -2).fill(-1, -2, -3, 0, -1, -3, GOLD)
    return f


def rifle_frame():
    """The rifle's rail, back block and trigger alone: what the PLAN tab's weapon is built on (D273)."""
    f = Part("frame_pulse_repeater_rifle").fill(-2, 0, -12, 1, 3, 14, GUNMETAL).cut(-1, 3, -12, 0, 3, 14)
    for z in range(-10, 15, 4):
        f.cut(-2, 3, z, 1, 3, z)
    f.fill(-3, 1, -11, -3, 2, 13, GOLD).fill(2, 1, -11, 2, 2, 13, GOLD)
    f.fill(-2, 0, -15, 1, 5, -13, GUNMETAL).fill(-1, 6, -15, 0, 6, -14, GOLD)
    f.fill(-2, -2, -7, 1, -1, -4, DARK).cut(-1, -2, -6, 0, -1, -5).fill(-1, -2, -6, 0, -1, -6, GOLD)
    return f


def lance_frame():
    """The Lance's rail, back block and trigger alone."""
    f = Part("frame_longshot_lance").fill(-2, 0, -14, 1, 3, 14, GUNMETAL).cut(-1, 3, -14, 0, 3, 14)
    for z in range(-12, 15, 4):
        f.cut(-2, 3, z, 1, 3, z)
    f.fill(-3, 1, -13, -3, 2, 13, GOLD).fill(2, 1, -13, 2, 2, 13, GOLD)
    f.fill(-2, 0, -17, 1, 5, -15, GUNMETAL).fill(-1, 6, -17, 0, 6, -16, GOLD)
    f.fill(-2, -2, -9, 1, -1, -6, DARK).cut(-1, -2, -8, 0, -1, -7).fill(-1, -2, -8, 0, -1, -8, GOLD)
    return f


# ---- the PLAN tab's weapon (D273): built from the frame, the Core and each fitted part's own model, so a part's shape shows.
# A part's voxels are drawn where the Laser Pistol has that part; SEATS shifts them to where each other weapon has it, and
# OWN_SEATS places the parts drawn in a space of their own (the Lance's rails and Long Scope). x the width, y up, z forward.
SEATS = {
    "laser_pistol": {"CORE": (0, 0, 0), "BARREL": (0, 0, 0), "CELL": (0, 0, 0), "GRIP": (0, 0, 0), "OPTIC": (0, 0, 0)},
    "pulse_repeater_rifle": {"CORE": (0, 0, -1), "BARREL": (0, 0, 2), "CELL": (0, 0, 9), "GRIP": (0, 0, -3), "OPTIC": (0, 0, -2), "STOCK": (0, 0, 0)},
    "longshot_lance": {"CORE": (0, 0, -3), "BARREL": (0, 0, 2), "CELL": (0, 0, 8), "GRIP": (0, 0, -5), "OPTIC": (0, 0, -3), "STOCK": (0, 0, -2)},
}
# the PLAN tab draws a Mag Driver as its own whole model (D355), so these seats and its frame are never drawn: they give its
# parts a place in the seats file like every weapon's, on the Lance's frame
SEATS["mag_driver"] = dict(SEATS["longshot_lance"])
# the PLAN tab draws an Arc Disruptor as its own whole model too (D443): its seats and frame, the rifle's, are never drawn
SEATS["arc_disruptor"] = dict(SEATS["pulse_repeater_rifle"])
OWN_SEATS = {"longshot_rails": (0, 0, 15), "snap_rails": (0, 0, 15), "breach_head": (0, 0, 15), "skewer_head": (0, 0, 15), "long_scope": (-5, 5, -14)}  # its widest stage against the rail's side strip
# the Siege Launcher is drawn whole too (its own model): on the Lance's frame as the Mag Driver's are, its two barrels begin at the
# rail's end, and a warhead sits where the Lance's optic does, in the optic's place as in the Assembler
SEATS["siege_launcher"] = dict(SEATS["longshot_lance"], WARHEAD=SEATS["longshot_lance"]["OPTIC"])
OWN_SEATS.update({"wide_bore": (0, 0, 15), "long_tube": (0, 0, 15)})


def bounds(part):
    """A part's box in voxels as (min x, min y, min z, max x, max y, max z), the far faces counted: what model() centres it by."""
    boxes = part.boxes()
    return ([min(b[i] for b in boxes) for i in range(3)] + [max(b[i + 3] for b in boxes) + 1 for i in range(3)])


def seats(all_parts, frames):
    """weapon_seats.json: every part's box, each weapon's frame, and where each kind of part sits on each weapon."""
    return {
        "parts": {p.name: bounds(p) for p in all_parts},
        "frames": {name: {"model": f.name, "box": bounds(f)} for name, f in frames.items()},
        "seats": {name: {kind: list(at) for kind, at in by_kind.items()} for name, by_kind in SEATS.items()},
        "own": {name: list(at) for name, at in OWN_SEATS.items()},
    }


# ---- models ------------------------------------------------------------------------------------------------------------------
def face_uv(face, x0, y0, z0, x1, y1, z1):
    """Texture coordinates for a face, taken from the face's own position so the pixel pattern follows the voxels; a span
    never runs past the tile's edge (a face longer than the tile would sample the atlas's neighbours)."""
    def span(a0, a1):
        u0 = a0 % 16
        return u0, min(16, u0 + (a1 - a0))
    if face in ("north", "south"):
        u0, u1 = span(x0, x1)
        v0, v1 = span(16 - y1, 16 - y0) if y1 % 16 else (0, min(16, y1 - y0))
        return [u0, v0, u1, v1]
    if face in ("east", "west"):
        u0, u1 = span(z0, z1)
        v0, v1 = span(16 - y1, 16 - y0) if y1 % 16 else (0, min(16, y1 - y0))
        return [u0, v0, u1, v1]
    u0, u1 = span(x0, x1)
    v0, v1 = span(z0, z1)
    return [u0, v0, u1, v1]


WEAPON_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.28, 0.28, 0.28]},
    "ground": {"scale": [0.2, 0.2, 0.2], "translation": [0, 2, 0]},
    "fixed": {"rotation": [0, 90, 0], "scale": [0.4, 0.4, 0.4]},
    # D359. A weapon's muzzle is the model's +z and its top +y. In first person the view looks down -z, so half a turn about y
    # points the muzzle forward. In third person the game first turns a held item a quarter back about x and half about y
    # (v -> (-x, -z, -y) in the arm's space, where forward is -z and up is -y); a quarter about x and then half about y of
    # our own before that sends the muzzle forward and the top up. The left hand's entries equal the right's: the game
    # mirrors them itself.
    "thirdperson_righthand": {"rotation": [90, 180, 0], "translation": [0, 3, 1], "scale": [0.27, 0.27, 0.27]},
    "thirdperson_lefthand": {"rotation": [90, 180, 0], "translation": [0, 3, 1], "scale": [0.27, 0.27, 0.27]},
    "firstperson_righthand": {"rotation": [0, 180, 0], "translation": [1, 2, 0], "scale": [0.3, 0.3, 0.3]},
    "firstperson_lefthand": {"rotation": [0, 180, 0], "translation": [1, 2, 0], "scale": [0.3, 0.3, 0.3]},
}


FACE_STEP = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0), "down": (0, -1, 0), "up": (0, 1, 0)}


def covered(part, box, face):
    """Whether every voxel beside this face of the box is filled, so the face can never be seen. A see-through voxel hides only another's."""
    x0, y0, z0, x1, y1, z1 = box[:6]
    dx, dy, dz = FACE_STEP[face]
    xs = [x0 - 1] if dx < 0 else [x1 + 1] if dx > 0 else range(x0, x1 + 1)
    ys = [y0 - 1] if dy < 0 else [y1 + 1] if dy > 0 else range(y0, y1 + 1)
    zs = [z0 - 1] if dz < 0 else [z1 + 1] if dz > 0 else range(z0, z1 + 1)
    clear = box[6] in SEE_THROUGH if len(box) > 6 else False
    return all((x, y, z) in part.cubes and (clear or part.cubes[(x, y, z)] not in SEE_THROUGH) for x in xs for y in ys for z in zs)


def model(part, display=None, unit=1.0, centre=None, hide_covered=False):
    """unit: model units a voxel. Other than 1, the pixel pattern is taken from the voxels themselves, so it never stretches.
    centre: another part whose bounds place this one, so models that differ in one piece keep everything else where it was.
    hide_covered: leave out the faces wholly against other voxels, for a large solid model with nothing see-through."""
    boxes = part.boxes()
    measured = (centre or part).boxes()
    xs = [b[0] for b in measured] + [b[3] + 1 for b in measured]
    ys = [b[1] for b in measured] + [b[4] + 1 for b in measured]
    zs = [b[2] for b in measured] + [b[5] + 1 for b in measured]
    # centre the part in the 16-unit model space
    off = (8 - unit * (min(xs) + max(xs)) / 2, 8 - unit * (min(ys) + max(ys)) / 2, 8 - unit * (min(zs) + max(zs)) / 2)
    extent = unit * max(max(xs) - min(xs), max(ys) - min(ys), max(zs) - min(zs))
    assert extent <= 48, f"{part.name}: {extent} model units long; a model holds 48"
    elements, textures = [], {}
    for (x0, y0, z0, x1, y1, z1, role) in boxes:
        tex = ROLE_TEXTURE[role]
        textures[tex] = f"bsp_weapons:item/{tex}"
        fx0, fy0, fz0 = x0 * unit + off[0], y0 * unit + off[1], z0 * unit + off[2]
        fx1, fy1, fz1 = (x1 + 1) * unit + off[0], (y1 + 1) * unit + off[1], (z1 + 1) * unit + off[2]
        uv = (int(fx0), int(fy0), int(fz0), int(fx1), int(fy1), int(fz1)) if unit == 1 else (x0, y0, z0, x1 + 1, y1 + 1, z1 + 1)
        faces = {}
        for face in ("north", "south", "east", "west", "up", "down"):
            if hide_covered and covered(part, (x0, y0, z0, x1, y1, z1, role), face):
                continue
            f = {"uv": face_uv(face, *uv), "texture": f"#{tex}"}
            if role in TINT:
                f["tintindex"] = TINT[role]
            faces[face] = f
        if not faces:
            continue
        element = {"from": [fx0, fy0, fz0], "to": [fx1, fy1, fz1], "faces": faces}
        if role in LIT:
            element["forge_data"] = {"block_light": 15, "sky_light": 15}
        elements.append(element)
    textures["particle"] = textures.get("part_metal", next(iter(textures.values())))
    gui_scale = round(min(1.4, 0.625 * 16 / max(1, extent)), 3)
    return {
        "credit": "BSP-Weapons, tools/gen_part_models.py",
        "gui_light": "side",
        "textures": textures,
        "elements": elements,
        "display": display or {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [gui_scale, gui_scale, gui_scale]},
            "ground": {"scale": [0.25, 0.25, 0.25], "translation": [0, 3, 0]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.5, 0.5, 0.5]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
            "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]},
        },
    }, len(boxes)


# ---- the turrets' items (D739 to D741): the shapes of tools/preview/turret_icons_concepts.html, voxel for voxel ---------------------
class TurretPart(Part):
    """A Part with the page's round and edged shapes, merged into boxes that draw the fewest faces: whichever order of the three axes gives
    least, where a box may run on through a voxel nobody can see (one with a solid voxel on all six sides)."""

    def ring(self, axis, u, v, a, b, r1, r0, role):
        for i in range(math.floor(u - r1 - 1), math.floor(u + r1 + 1) + 1):
            for j in range(math.floor(v - r1 - 1), math.floor(v + r1 + 1) + 1):
                if not r0 <= math.hypot(i - u, j - v) <= r1:
                    continue
                for w in range(a, b + 1):
                    at = (i, j, w) if axis == "z" else (i, w, j) if axis == "y" else (w, i, j)
                    if role is None:
                        self.cubes.pop(at, None)
                    else:
                        self.cubes[at] = role
        return self

    def strut(self, y0, z0, y1, z1, r, x0, x1, role):
        """A round bar from (y0, z0) to (y1, z1), as wide as x0 to x1."""
        n = math.ceil(math.hypot(y1 - y0, z1 - z0) * 2)
        for i in range(n + 1):
            self.disc_x(y0 + (y1 - y0) * i / n, z0 + (z1 - z0) * i / n, x0, x1, r, role)
        return self

    def disc_x(self, y, z, x0, x1, r, role):
        for i in range(math.floor(y - r - 1), math.floor(y + r + 1) + 2):
            for j in range(math.floor(z - r - 1), math.floor(z + r + 1) + 2):
                if math.hypot(i - y, j - z) <= r:
                    for x in range(x0, x1 + 1):
                        self.cubes[(x, i, j)] = role
        return self

    def edged(self, x0, y0, z0, x1, y1, z1, role, edge):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.cubes[(x, y, z)] = edge if (x in (x0, x1)) + (y in (y0, y1)) + (z in (z0, z1)) >= 2 else role
        return self

    def boxes(self):
        if getattr(self, "merged", None) and self.merged[0] == self.cubes:
            return self.merged[1]
        solid = {k for k, r in self.cubes.items() if r not in SEE_THROUGH}
        unseen = {k for k in solid if all((k[0] + d[0], k[1] + d[1], k[2] + d[2]) in solid for d in FACE_STEP.values())}
        best = None
        orders = ((0, 1, 2), (0, 2, 1), (1, 0, 2), (1, 2, 0), (2, 0, 1), (2, 1, 0))
        for order, hidden in [(o, u) for o in orders for u in (unseen, frozenset())]:
            left, out = {k: r for k, r in self.cubes.items() if k not in hidden}, []
            for key in sorted(left, key=lambda k: tuple(k[a] for a in order)):
                if key not in left:
                    continue
                role, lo, hi = left[key], list(key), list(key)

                def slab(a, at):
                    spans = [range(lo[i], hi[i] + 1) if i != a else (at,) for i in range(3)]
                    return [(x, y, z) for x in spans[0] for y in spans[1] for z in spans[2]]
                for a in order:
                    for step, end in ((1, hi), (-1, lo)):
                        while all(self.cubes.get(k) == role or k in hidden for k in slab(a, end[a] + step)) and any(k in left for k in slab(a, end[a] + step)):
                            end[a] += step
                for x in range(lo[0], hi[0] + 1):
                    for y in range(lo[1], hi[1] + 1):
                        for z in range(lo[2], hi[2] + 1):
                            left.pop((x, y, z), None)
                out.append((*lo, *hi, role))
            drawn = sum(not covered(self, box, face) for box in out for face in FACE_STEP)
            if best is None or (drawn, len(out)) < best[0]:
                best = ((drawn, len(out)), out)
        self.merged = (dict(self.cubes), best[1])
        return best[1]


def turret_yoke(v):
    v.ring("y", 0, 0, 0, 1, 10, 0, INK).ring("y", 0, 0, 2, 2, 10.3, 0, EDGE).ring("y", 0, 0, 3, 3, 9.4, 0, SLATE).ring("y", 0, 0, 4, 4, 7, 0, COAL)
    for i in range(8):
        a = i * math.pi / 4 + 0.39
        v.fill(js_round(math.sin(a) * 7.6), 4, js_round(math.cos(a) * 7.6), js_round(math.sin(a) * 7.6), 4, js_round(math.cos(a) * 7.6), STEEL)
    for s in (-1, 1):
        def side(x0, y0, z0, x1, y1, z1, role):
            v.fill(min(s * x0, s * x1), y0, z0, max(s * x0, s * x1), y1, z1, role)
        for y in range(3, 18):
            f = js_round(6 - max(0, y - 5) * 0.32)
            side(8, y, -f, 10, y, f, COAL)
            side(10, y, f, 10, y, f, EDGE)
            side(10, y, -f, 10, y, -f, ASH)
        side(8, 17, -2, 9, 17, 2, SLATE)
        side(10, 17, -2, 10, 17, 2, EDGE)
        side(11, 5, -4, 11, 8, 4, SLATE)
        side(11, 6, -3, 11, 7, -1, CELL)
        side(11, 6, 1, 11, 7, 3, CELL)
        side(11, 9, -2, 11, 10, 2, MAT)
        v.ring("x", 13, 0, min(s * 11, s * 12), max(s * 11, s * 12), 2.6, 0, STEEL).ring("x", 13, 0, s * 12, s * 12, 2.6, 1.9, EDGE).ring("x", 13, 0, s * 7, s * 7, 2, 0, STEEL)
        side(7, 4, -8, 7, 9, -8, PIPE)
        side(7, 9, -8, 9, 9, -8, PIPE)
        side(9, 9, -8, 9, 9, -5, PIPE)
        side(6, 4, 7, 6, 7, 7, PIPE)
        side(6, 7, 7, 8, 7, 7, PIPE)
    v.fill(-7, 5, -2, 7, 6, 3, INK).fill(-6, 7, -1, 6, 7, 2, SLATE).fill(-2, 5, 4, 2, 6, 4, EDGE)


def turret_mantis(v):
    v.ring("y", 0, 0, 3, 5, 6, 0, COAL).ring("y", 0, 0, 6, 6, 6.6, 0, EDGE).ring("y", 0, 0, 7, 7, 5.4, 0, SLATE)

    def block(x0, y0, z0, x1, y1, z1, role):
        v.fill(min(x0, x1), y0, min(z0, z1), max(x0, x1), y1, max(z0, z1), role)
    for a in (-1, 1):
        for b in (-1, 1):
            for i in range(6):
                y, p = max(0, 4 - i), 4 + i
                block(a * p, y, b * p, a * p, y + (1 if i < 5 else 0), b * p, ASH)
                block(a * (p - 1), y, b * p, a * (p - 1), y + 1, b * p, COAL)
                block(a * p, y, b * (p - 1), a * p, y + 1, b * (p - 1), COAL)
            block(a * 8, 0, b * 8, a * 10, 0, b * 10, SLATE)
    v.fill(-1, 4, 6, 1, 4, 7, CELL).fill(-1, 4, -7, 1, 4, -6, CELL)
    for s in (-1, 1):
        lo, hi = (lambda a, b: min(s * a, s * b)), (lambda a, b: max(s * a, s * b))
        v.strut(8, 1, 13, -7, 1.7, lo(2, 3), hi(2, 3), COAL).strut(13, -7, 17, 1, 1.7, lo(4, 5), hi(4, 5), SLATE).strut(9, 4, 15, 0, 0.6, s * 4, s * 4, STEEL)
        v.ring("x", 13, -7, lo(2, 3), 6 if s > 0 else hi(2, 3), 1.9, 0, STEEL)
        for y, z in ((13, -7), (17, 1)):
            v.ring("x", y, z, lo(4, 6), hi(4, 6), 2.1, 0, STEEL).ring("x", y, z, s * 6, s * 6, 2.1, 1.4, EDGE)
        for y in range(13, 22):
            h = 4 - abs(y - 17) * 0.5
            back, front = math.ceil(-h), math.floor(h)
            v.fill(s * 8, y, back, s * 8, y, front, COAL).fill(s * 8, y, front, s * 8, y, front, EDGE).fill(s * 8, y, back, s * 8, y, back, EDGE)
        v.fill(s * 7, 17, 0, s * 7, 17, 1, STEEL).fill(s * 9, 15, 0, s * 9, 16, 1, CELL).fill(s * 9, 18, -1, s * 9, 19, 1, MAT)
        v.fill(s * 3, 14, -9, s * 3, 17, -9, PIPE).fill(s * 3, 17, -9, s * 3, 17, -5, PIPE)
    v.fill(-1, 10, -3, 1, 10, -2, ASH).fill(-3, 13, -7, 3, 13, -7, STEEL)


def turret_muzzle(v, sort, bore, z):
    """sort: 0 Standard, 1 Focused (the Prongs, D737), 2 Scatter (the Cluster, D738)."""
    if sort == 1:
        v.ring("z", 0, 0, z, z + 1, 2.9, 0, EDGE)
        for x, y in ((0, 3), (-3, -2), (3, -2)):
            inner = 3 * ((x > 0) - (x < 0))
            v.fill(x, y, z + 1, x, y, z + 8, ASH).fill(inner, y, z + 2, inner, y, z + 4, SLATE).fill(x, y, z + 8, x, y, z + 8, STEEL)
        v.fill(0, 0, z + 2, 0, 0, z + 6, CELL if bore == CELL else STEEL)
    elif sort == 2:
        v.ring("z", 0, 0, z, z, 4.3, 0, EDGE).ring("z", 0, 0, z + 1, z + 5, 4.3, 0, COAL).ring("z", 0, 0, z + 3, z + 3, 4.3, 3.6, INK).ring("z", 0, 0, z + 6, z + 6, 4.3, 0, ASH)
        for x, y in ((0, 0), (0, 3), (0, -3), (3, 2), (3, -1), (-3, 1), (-3, -2)):
            v.fill(x, y, z + 6, x, y, z + 6, bore)
    else:
        v.ring("z", 0, 0, z, z, 3, 0, EDGE).ring("z", 0, 0, z + 1, z + 4, 3, 0, COAL).ring("z", 0, 0, z + 5, z + 5, 2.3, 0, ASH).ring("z", 0, 0, z + 5, z + 5, 1, 0, bore)
        for s in (-1, 1):
            v.fill(s * 3, 0, z + 2, s * 3, 0, z + 3, bore)


def turret_laser(v, sort):
    v.ring("z", 0, 0, 0, 1, 3.6, 0, ASH).ring("z", 0, 0, 2, 11, 2.4, 0, SLATE)
    for z in range(3, 12, 2):
        v.ring("z", 0, 0, z, z, 3, 0, INK)
    for s in (-1, 1):
        v.fill(s * 3, 0, 3, s * 3, 0, 11, CELL)
    v.fill(-1, 3, 4, 1, 3, 7, MAT).ring("z", 0, 0, 12, 17, 1.5, 0, STEEL).ring("z", 0, 0, 14, 15, 2.3, 0, CELL).fill(0, -3, 2, 0, -3, 14, PIPE).fill(0, -2, 14, 0, -2, 14, PIPE)
    turret_muzzle(v, sort, CELL, 18)


def turret_cannon(v, sort):
    v.edged(-3, -3, -5, 3, 3, 1, COAL, SLATE).fill(-3, -3, 1, 3, 3, 1, EDGE).fill(4, -1, -4, 4, 1, 0, VOID).fill(4, 0, -4, 4, 0, -1, BRASS).fill(4, 0, 0, 4, 0, 0, PALE)
    v.fill(-1, 4, -3, 1, 4, -1, MAT).fill(-4, -1, -3, -4, 1, -1, STEEL).ring("z", 0, 0, 2, 11, 2.9, 0, SLATE)
    for z in range(3, 11, 3):
        for x, y in ((3, 0), (-3, 0), (0, 3), (2, 2), (-2, 2)):
            v.fill(x, y, z, x, y, z + 1, VOID)
    v.ring("z", 0, 0, 12, 17, 1.6, 0, STEEL).fill(0, -4, 1, 0, -4, 13, PIPE).fill(0, -3, 13, 0, -2, 13, PIPE)
    turret_muzzle(v, sort, VOID, 18)


def turret_bore(v):
    v.ring("z", 0, 0, 0, 1, 6, 0, ASH).ring("z", 0, 0, 2, 15, 4.7, 0, SLATE)
    for z in (3, 5, 12):
        v.ring("z", 0, 0, z, z, 5.5, 0, INK)
    v.fill(-2, 5, 7, 2, 5, 10, MAT)
    for s in (-1, 1):
        v.fill(s * 5, -1, 7, s * 5, 1, 10, CELL)
    v.ring("z", 0, 0, 15, 15, 6.7, 0, EDGE).ring("z", 0, 0, 16, 22, 6.4, 0, COAL).ring("z", 0, 0, 23, 23, 5.7, 0, ASH).ring("z", 0, 0, 17, 23, 3.3, 0, None).ring("z", 0, 0, 16, 16, 3.3, 0, VOID)
    for z in (17, 20):
        for s in (-1, 1):
            v.fill(s * 6, -2, z, s * 6, 2, z + 1, VOID).fill(-2, s * 6, z, 2, s * 6, z + 1, VOID)


def turret_feed(v):
    v.edged(-5, 0, -4, 5, 9, 4, COAL, EDGE).fill(-4, 10, -3, 4, 10, 3, ASH).fill(-1, 11, -1, 1, 11, 1, STEEL).fill(-3, 4, 5, 3, 6, 5, MAT).fill(-3, 2, 5, 3, 2, 5, CELL).fill(-6, 3, -2, -6, 6, 2, SLATE)
    for i, (x, y) in enumerate(((6, 8), (8, 9), (10, 9), (12, 8), (13, 6), (14, 4), (14, 2), (15, 0))):
        v.fill(x, y, -3, x, y, 2, BRASS if i % 2 else PALE).fill(x, y, 3, x, y, 4, STEEL).fill(x, y - 1, -2, x, y - 1, 1, INK)


def turret_drive(v):
    v.ring("y", 0, 0, 0, 2, 9.4, 5.6, SLATE).ring("y", 0, 0, 3, 3, 8, 6, EDGE)
    for i in range(16):
        x, z = js_round(math.sin(i * math.pi / 8) * 10.4), js_round(math.cos(i * math.pi / 8) * 10.4)
        v.fill(x, 0, z, x, 2, z, STEEL)
    v.ring("y", 0, 0, 0, 0, 5.5, 0, INK)
    for x in (-5, 5):
        v.ring("y", x, 0, 1, 9, 3, 0, COAL).ring("y", x, 0, 10, 10, 2.4, 0, EDGE).ring("y", x, 0, 11, 11, 1, 0, STEEL).ring("y", x, 0, 5, 5, 3, 0, CELL)
        v.fill(x - 1, 7, 3, x + 1, 8, 3, MAT).ring("y", x, 0, 3, 3, 3, 0, ASH)
    v.fill(-1, 2, -1, 1, 3, 1, STEEL)


def turret_sensor(v):
    eye = "turret_eye"
    v.edged(-7, 0, -5, 7, 9, 3, COAL, ASH).fill(-7, 10, -4, 7, 10, 5, INK).fill(-7, 10, 5, 7, 10, 5, EDGE)
    v.ring("z", -2, 5, 4, 5, 4.2, 0, INK).ring("z", -2, 5, 6, 6, 4.2, 3.1, EDGE).ring("z", -2, 5, 5, 5, 3, 0, eye).ring("z", -2, 5, 6, 6, 1, 0, "power_on")
    v.ring("z", 5, 7, 4, 4, 1.2, 0, eye).ring("z", 5, 3, 4, 4, 1.2, 0, eye).fill(6, 11, -3, 6, 16, -3, STEEL).fill(6, 17, -3, 6, 17, -3, CELL)
    v.fill(-8, 3, -3, -8, 6, 1, CELL).fill(8, 3, -3, 8, 6, 1, MAT).fill(-4, -2, -3, 4, -1, 1, SLATE)


def turret_plate(v, heavy):
    w, h, thick = (9, 18, 2) if heavy else (7, 15, 1)

    def back(y):
        return js_round(math.sin(y / h * math.pi) * 3)

    def face(y):
        return back(y) + thick + 1
    for y in range(h + 1):
        half, z = w - max(0, 3 - y) - max(0, y - h + 3), back(y)
        v.fill(-half, y, z, half, y, z + thick, SLATE)
        for x in (-half, half):
            v.fill(x, y, z + thick, x, y, z + thick, EDGE)
        if y in (0, h):
            v.fill(-half, y, z, half, y, z + thick, EDGE)
    for x in (2 - w, w - 2):
        for y in (4, h - 4):
            v.fill(x, y, face(y), x, y, face(y), STEEL)
    if heavy:
        for y in range(4, 15):
            half, z = 5 - max(0, 6 - y) - max(0, y - 12), face(y)
            v.fill(-half, y, z, half, y, z + 1, COAL).fill(-half, y, z + 1, -half, y, z + 1, EDGE).fill(half, y, z + 1, half, y, z + 1, EDGE)
        for y in (7, 8, 10, 11):
            v.fill(-3, y, face(y) + 2, 3, y, face(y) + 2, ASH if y % 3 == 1 else INK)
        v.fill(-2, 9, face(9) + 2, 2, 9, face(9) + 2, MAT).fill(-7, 8, -2, 7, 10, 2, INK)
    else:
        v.fill(-3, 7, face(7), 3, 8, face(7), MAT)
        for y in (5, 10):
            v.fill(-4, y, face(y), 4, y, face(y), INK)
        v.fill(-4, 6, -1, 4, 9, 1, INK)


def turret_full_shield(v):
    v.ring("y", 0, 0, 0, 1, 8, 0, INK).ring("y", 0, 0, 2, 2, 8.4, 0, EDGE).ring("y", 0, 0, 3, 4, 6.6, 0, COAL).ring("y", 0, 0, 5, 5, 4, 0, SLATE).ring("y", 0, 0, 6, 9, 2.2, 0, CELL)
    v.ring("y", 0, 0, 7, 7, 3, 0, INK).ring("y", 0, 0, 10, 10, 2.2, 0, EDGE).fill(-2, 3, 7, 2, 4, 7, MAT)
    for a in range(0, 90, 3):
        y, p = js_round(math.sin(math.radians(a)) * 11) + 3, js_round(math.cos(math.radians(a)) * 11 * 0.86)
        for x, z in ((p, 0), (-p, 0), (0, p), (0, -p)):
            v.fill(x, y, z, x, y, z, CELL)
    v.ring("y", 0, 0, 8, 8, 9, 8.2, CELL)


def turret_barrel_shield(v):
    for cx, cy in ((0, 6), (0, -6), (5, 3), (5, -3), (-5, 3), (-5, -3)):  # the middle tile is open (D725)
        for x in range(-2, 3):
            for y in range(-3, 4):
                d = abs(x) * 0.6 + abs(y)
                if d <= 3.2:
                    z = 3 if abs(cx) > 3 else 4
                    v.fill(cx + x, cy + y, z, cx + x, cy + y, z, CELL if d > 2.1 or abs(x) == 2 else FIELD)
    for s in (-1, 1):
        v.edged(min(s * 9, s * 11), -4, -5, max(s * 9, s * 11), 4, 2, INK, EDGE).fill(s * 10, -2, 3, s * 10, 2, 3, CELL).fill(s * 12, -1, -3, s * 12, 1, 0, MAT)
    v.fill(-9, -9, -4, 9, -8, -1, COAL).fill(-9, -8, -4, -9, -4, -1, COAL).fill(9, -8, -4, 9, -4, -1, COAL).fill(-3, -10, -4, 3, -10, -1, EDGE).fill(-6, -9, 0, 6, -9, 0, ASH)


def turret_round(v):
    """D740, the Belt: five shells on their links."""
    for i, y in enumerate((0, 1, 3, 5, 6)):
        x = i * 5
        v.ring("z", x, y, 0, 0, 2.3, 0, PALE).ring("z", x, y, 1, 9, 2.3, 0, BRASS).ring("z", x, y, 1, 1, 2.3, 1.6, COAL).ring("z", x, y, 10, 10, 2.3, 0, EDGE)
        v.ring("z", x, y, 11, 13, 1.7, 0, STEEL).ring("z", x, y, 14, 15, 1, 0, ASH).fill(x, y, 16, x, y, 16, ASH)
        if i < 4:
            v.fill(x + 1, y - 3, 3, x + 5, y - 2, 4, INK).fill(x + 1, y - 3, 7, x + 5, y - 2, 8, INK)


def turret_engram(v):
    """D741, the Turret Glyph: two barrels between two arms, on the base."""
    v.fill(0, 0, 0, 15, 2, 19, COAL).cut(0, 0, 0, 1, 2, 1).fill(2, 2, 2, 13, 2, 16, SLATE).fill(3, 3, 3, 12, 3, 12, INK).fill(3, 2, 14, 12, 2, 14, EDGE)
    for x in (2, 6, 10):
        v.fill(x, 0, 19, x + 2, 2, 20, EDGE).fill(x, 2, 17, x + 2, 2, 18, EDGE)
    for z, row in enumerate(("..........", ".##....##.", ".##.##.##.", ".##o##o##.", ".##.##.##.", ".##....##.", "..######..", ".oooooooo.")):
        for x, c in enumerate(row):
            if c != ".":
                v.fill(3 + x, 4, 3 + z, 3 + x, 4, 3 + z, GLYPH if c == "#" else PALE)


def siege_engram(v):
    """D915, the Turret Glyph with three barrels on a wider base."""
    v.fill(0, 0, 0, 15, 2, 19, COAL).cut(0, 0, 0, 1, 2, 1).fill(2, 2, 2, 13, 2, 16, SLATE).fill(3, 3, 3, 12, 3, 12, INK).fill(3, 2, 14, 12, 2, 14, EDGE)
    for x in (2, 6, 10):
        v.fill(x, 0, 19, x + 2, 2, 20, EDGE).fill(x, 2, 17, x + 2, 2, 18, EDGE)
    for z, row in enumerate(("##..##..##", "##..##..##", "##..##..##", "##..##..##", ".########.", "###oooo###", "##########", "oooooooooo")):
        for x, c in enumerate(row):
            if c != ".":
                v.fill(3 + x, 4, 3 + z, 3 + x, 4, 3 + z, GLYPH if c == "#" else PALE)


# ---- the turret components (D818: Loose Pieces, tools/preview/turret_components_concepts.html) and the Component Factory's two upgrades
# (tools/preview/component_factory_refined.html), voxel for voxel -------------------------------------------------------------------
def rounded(x):  # as the page rounds: a half goes up
    return math.floor(x + 0.5)


def component_plate(v):
    for z in range(-7, 8):
        w = 10 - max(0, abs(z) - 4)
        v.fill(-w, 0, z, w, 2, z, SLATE).fill(-w, 1, z, -w, 1, z, EDGE).fill(w, 1, z, w, 1, z, EDGE)
    v.fill(-7, 1, 7, 7, 1, 7, EDGE).fill(-7, 1, -7, 7, 1, -7, EDGE).fill(-5, 3, -3, 5, 3, 3, COAL).fill(-4, 3, -2, 4, 3, 2, ASH)
    for x in (-8, 8):
        for z in (-3, 3):
            v.fill(x, 3, z, x, 3, z, STEEL)


def component_gear(v):
    v.ring("z", 0, 0, -1, 1, 7.2, 2.2, STEEL).ring("z", 0, 0, -1, 1, 5.4, 4.2, ASH).ring("z", 0, 0, -2, 2, 3.2, 1.8, EDGE)
    for i in range(10):
        x, y = math.sin(i * math.pi / 5) * 8.4, math.cos(i * math.pi / 5) * 8.4
        v.fill(rounded(x - 0.5), rounded(y - 0.5), -1, rounded(x + 0.5), rounded(y + 0.5), 1, STEEL)


def component_coil(v):
    v.ring("y", 0, 0, 0, 1, 6.6, 1.6, INK).ring("y", 0, 0, 12, 13, 6.6, 1.6, INK).ring("y", 0, 0, 1, 1, 6.6, 5.9, EDGE).ring("y", 0, 0, 12, 12, 6.6, 5.9, EDGE).ring("y", 0, 0, -1, 14, 2, 1, STEEL)
    for y in range(2, 12):
        v.ring("y", 0, 0, y, y, 5.6 if y % 2 else 5, 1.6, WOUND if y % 2 else UNDER)
    v.fill(3, 14, 3, 3, 16, 3, PALE).fill(-3, 14, 3, -3, 16, 3, PALE)


def component_wafer(v):
    v.ring("y", 0, 0, 0, 0, 9, 0, INK).ring("y", 0, 0, 1, 1, 9, 0, ASH)
    for k in [k for k in v.cubes if abs(k[0]) <= 2 and k[2] in (8, 9)]:
        del v.cubes[k]
    for x in range(-7, 8):
        for z in range(-7, 8):
            if math.hypot(x, z) < 7.8 and (x + 21) % 3 and (z + 21) % 3:
                k = ((x + 21) // 3 * 5 + (z + 21) // 3 * 3) % 7
                v.fill(x, 1, z, x, 1, z, LAMP if k == 0 else PALE if k == 3 else COAL)


def component_motor(v):
    v.ring("z", 0, 0, -9, -9, 3, 1.3, PALE).ring("z", 0, 0, -8, -7, 5, 0, ASH).ring("z", 0, 0, -6, 5, 5.4, 0, SLATE).ring("z", 0, 0, -6, -6, 5.6, 4, EDGE).ring("z", 0, 0, 5, 5, 5.6, 4, EDGE)
    v.ring("z", 0, 0, 6, 7, 4, 0, ASH).ring("z", 0, 0, 8, 13, 1.3, 0, STEEL).ring("z", 0, 0, 10, 12, 3.2, 1.3, PALE)
    for z in (-4, -2, 0, 2):
        for s in (-1, 1):
            v.fill(s * 5, -2, z, s * 5, 2, z, WOUND)
    v.fill(-5, -7, -5, 5, -6, 4, COAL).fill(-3, 5, -4, 3, 7, 1, COAL).fill(-3, 8, -4, 3, 8, 1, EDGE).fill(-2, 6, 2, 2, 6, 2, LAMP)


def component_board(v):
    v.fill(-10, 0, -7, 10, 1, 6, COAL).fill(-10, 1, -7, 10, 1, -7, EDGE).fill(-10, 1, -7, -10, 1, 6, EDGE).fill(10, 1, -7, 10, 1, 6, EDGE)
    for x in range(-8, 9, 2):
        v.fill(x, 0, 7, x, 1, 8, PALE)
    v.fill(-3, 2, -4, 3, 3, 2, INK).fill(-2, 4, -3, 2, 4, 1, SLATE).fill(-1, 4, -2, 1, 4, 0, LAMP)
    for z in (-3, -1, 1):
        v.fill(-7, 1, z, -4, 1, z, EDGE).fill(4, 1, z, 7, 1, z, EDGE)
    for x in (-8, 8):
        v.ring("y", x, -3, 2, 4, 1.5, 0, WOUND).fill(x, 2, 2, x, 2, 4, LAMP)
    for x in (-2, 0, 2):
        v.fill(x, 1, 3, x, 1, 6, EDGE)


def component_emitter(v):
    v.ring("y", 0, 0, 0, 1, 6.6, 0, INK).ring("y", 0, 0, 2, 2, 6.8, 0, EDGE).ring("y", 0, 0, 3, 6, 4.6, 0, WOUND).ring("y", 0, 0, 4, 4, 5.2, 0, UNDER).ring("y", 0, 0, 6, 6, 5.2, 0, UNDER)
    v.ring("y", 0, 0, 7, 7, 5, 0, ASH).ring("y", 0, 0, 8, 13, 1.9, 0, LAMP).ring("y", 0, 0, 14, 15, 1, 0, LAMP)
    for i in range(3):
        a = i * math.pi * 2 / 3 + 0.5
        for y in range(7, 17):
            r = 5 - max(0, y - 12) * 0.5
            x, z = rounded(math.sin(a) * r), rounded(math.cos(a) * r)
            v.fill(x, y, z, x + 1, y, z, PALE if y > 14 else STEEL)


EMBER = "turret_eye"  # the orange of a turret that fires


def hub_wireless(v):
    v.edged(-5, -8, -4, 5, -7, 4, INK, EDGE).fill(-3, -6, -2, 3, -4, 2, SLATE).fill(-1, -5, 3, 1, -5, 3, LAMP).fill(0, -3, 0, 0, 6, 0, STEEL)
    for y, r in ((-1, 3.6), (2, 3.1), (5, 2.3)):
        v.ring("y", 0, 0, y, y, r, r - 1.2, PALE)
    v.fill(-1, 7, -1, 1, 9, 1, LAMP)
    for x in (-5, 5):
        v.fill(x, -6, 0, x, -1, 0, ASH)


def hub_radius(v):
    v.edged(-5, -8, -5, 5, -7, 3, INK, EDGE).fill(-1, -6, -2, 1, -3, 0, STEEL)
    for z in range(4):  # a dish that opens to the front, with a lit ring in it and a lit horn before it
        v.ring("z", 0, 3, z - 1, z - 1, 2.7 + z * 1.7, 0 if z == 0 else 1 + z * 1.6, SLATE)
    v.ring("z", 0, 3, 3, 3, 7.8, 6.6, EDGE).ring("z", 0, 3, 1, 1, 4.4, 3.2, LAMP).fill(0, 3, 0, 0, 3, 5, STEEL).fill(-1, 2, 6, 1, 4, 7, LAMP)


def hub_volley(v):
    v.edged(-7, -4, -3, 7, 0, 3, SLATE, EDGE)
    for x in (-5, 0, 5):
        v.fill(x - 1, -8, -1, x + 1, -5, 1, STEEL).ring("y", x, 0, -9, -9, 2, 0, EDGE).fill(x, -3, 4, x, -1, 4, EMBER)
        for y in range(1, 6):  # three pipes that meet in one coupling
            at = rounded(x * (1 - y * 0.13))
            v.fill(at, y, 0, at + (0 if x == 0 else 1 if x < 0 else 0), y, 0, PIPE)
    v.ring("y", 0, 0, 6, 8, 3.2, 0, INK).ring("y", 0, 0, 9, 9, 3.2, 0, EDGE).ring("y", 0, 0, 10, 10, 1.6, 0, EMBER)


def hidden_deployment(v):
    """A geared motor lying to the front, as tools/preview/hidden_base_refined.html has it: its gear before, two gold bands, a foot and a pipe."""
    v.edged(-6, -9, -7, 6, -6, 1, COAL, ASH).ring("z", 0, 0, -10, -9, 3.2, 0, ASH).ring("z", 0, 0, -8, 2, 5, 0, SLATE)
    for z in (-6, 1):
        v.ring("z", 0, 0, z, z, 5.7, 4.4, EDGE)
    for x, y in ((-5, 3), (5, 3), (-5, -3), (5, -3), (0, 6)):
        v.fill(x, y, -4, x, y, -1, STEEL)
    v.ring("z", 0, 0, 3, 5, 5.7, 0, EDGE)
    for x, y in ((0, 7), (0, -7), (7, 0), (-7, 0), (5, 5), (-5, 5), (5, -5), (-5, -5)):
        v.fill(min(x, x - (x > 0) + (x < 0)), min(y, y - (y > 0) + (y < 0)), 3, max(x, x - (x > 0) + (x < 0)), max(y, y - (y > 0) + (y < 0)), 5, EDGE)
    v.ring("z", 0, 0, 6, 6, 3.7, 0, INK).ring("z", 0, 0, 7, 7, 1.7, 0, EMBER).fill(4, 6, -8, 4, 7, -1, PIPE).fill(4, 4, -9, 4, 6, -9, PIPE)


def hidden_detection(v):
    """A lens held before a dish, which leans back a little on its stand."""
    v.edged(-5, -11, -6, 5, -9, 2, COAL, EDGE).fill(-3, -8, 0, 3, -8, 1, EMBER).fill(-1, -8, -4, 1, -3, -2, STEEL)
    v.ring("z", 0, 0, -5, -2, 3, 0, SLATE).ring("z", 0, 0, -4, -4, 3.7, 2.4, EDGE)
    for z, r in enumerate((3.4, 5.2, 6.6, 7.6)):
        v.ring("z", 0, 0, z - 1, z - 1, r, 0 if z == 0 else r - 2.4, SLATE)
    v.ring("z", 0, 0, 3, 3, 8.4, 6.9, EDGE).ring("z", 0, 0, 0, 4, 2, 0, ASH).ring("z", 0, 0, 5, 6, 3, 1.9, EDGE).ring("z", 0, 0, 5, 7, 1.9, 0, LAMP)
    for x, y in ((0, 1), (-1, -1), (1, -1)):
        v.fill(x * 6, y * 6 if x == 0 else y * 4, 3, x * 6, y * 6 if x == 0 else y * 4, 5, STEEL)
        for k in range(3, 6):
            v.fill(x * k, y * k if x == 0 else rounded(y * k * 0.67), 5, x * k, y * k if x == 0 else rounded(y * k * 0.67), 5, STEEL)


def factory_second_line(v):
    v.edged(-10, 13, -4, 10, 16, 4, COAL, EDGE).ring("y", 0, 0, 0, 1, 7, 0, INK).ring("y", 0, 0, 2, 2, 7, 0, EDGE).ring("y", 0, 0, 3, 3, 4.6, 0, LAMP)
    for s in (-1, 1):
        for y in range(5, 13):
            x = s * rounded(2 + (y - 5) * 0.7)
            v.fill(x, y, 0, x + 1, y, 1, EDGE if y < 8 else STEEL)
        v.fill(s * 2, 4, 0, s * 2, 4, 0, LAMP).fill(s * 9, 0, -3, s * 9, 12, -2, SLATE)
    v.fill(-9, 0, -3, 9, 1, -2, SLATE)


def factory_speed(v):
    v.ring("y", 0, 0, 0, 2, 5, 0, EDGE).ring("y", 0, 0, 3, 15, 3.4, 0, LAMP).ring("y", 0, 0, 16, 18, 5, 0, EDGE).ring("y", 0, 0, 19, 20, 2.4, 0, STEEL).ring("y", 0, 0, -2, -1, 2.4, 0, STEEL)
    for y in (5, 9, 13):
        v.ring("y", 0, 0, y, y, 4.4, 3.2, ASH)
    for s in (-1, 1):
        v.fill(s * 5, 2, 0, s * 5, 16, 0, INK)


def turret_wrench(v, body=True, wheel=True):
    """D783, the Spanner: a ribbed grip, a shaft with two lit strips, a heavy head with a fixed and a moving jaw, and the worm wheel under them. The strips take the colour of its mode."""
    if not body:
        v.ring("x", 23, 0, -1, 1, 3.2, 0, BRASS).ring("x", 23, 0, 0, 0, 3.2, 2.4, INK)
        return
    v.fill(-2, 1, -1, 2, 11, 1, COAL).edged(-2, 0, -2, 2, 1, 2, SLATE, EDGE)
    for y in (3, 5, 7, 9):
        v.fill(-2, y, -2, 2, y, 2, INK)
    v.fill(-1, 11, -1, 1, 21, 1, SLATE).fill(-1, 11, -1, 1, 11, 1, EDGE).fill(0, 13, -2, 0, 18, -2, CELL).fill(0, 13, 2, 0, 18, 2, CELL)
    v.fill(3, 11, 0, 3, 20, 0, PIPE).fill(2, 11, 0, 2, 11, 0, PIPE)
    # the head: near black, gold along its outer edges only
    v.fill(-5, 20, -2, 5, 24, 2, SLATE).fill(-5, 20, 2, 5, 20, 2, EDGE).fill(-5, 20, -2, 5, 20, -2, EDGE).fill(5, 20, -2, 5, 24, -2, EDGE).fill(5, 20, 2, 5, 24, 2, EDGE)
    v.fill(-6, 23, -2, -3, 31, 2, COAL).fill(-6, 23, 2, -6, 31, 2, EDGE).fill(-6, 23, -2, -6, 31, -2, EDGE).fill(-6, 31, -1, -1, 33, 1, STEEL).fill(-6, 33, -1, -1, 33, 1, PALE)
    v.fill(2, 25, -1, 5, 27, 1, ASH).fill(1, 28, -1, 5, 30, 1, STEEL).fill(1, 30, -1, 5, 30, 1, PALE)
    if wheel:
        v.ring("x", 23, 0, -1, 1, 3.2, 0, BRASS).ring("x", 23, 0, 0, 0, 3.2, 2.4, INK)
    for x in (-3, 3):
        v.fill(x, 22, 3, x, 22, 3, PALE).fill(x, 22, -3, x, 22, -3, PALE)


def wrench_display():
    """Held as a tool is: along the hand, its head up; across its slot from corner to corner."""
    def hand(turn, x, y, z, scale):
        return {"rotation": [0, -90, turn], "translation": [x, y, z], "scale": [scale] * 3}, {"rotation": [0, 90, -turn], "translation": [x, y, z], "scale": [scale] * 3}
    third, first = hand(10, 0, 4, 0.5, 0.55), hand(-20, 1.13, 3.2, 1.13, 0.44)
    return {"gui": {"rotation": [12, 335, 315], "translation": [0, 0, 0], "scale": [0.55] * 3}, "ground": {"scale": [0.3] * 3, "translation": [0, 3, 0]},
            "fixed": {"rotation": [0, 180, 45], "scale": [0.55] * 3}, "thirdperson_righthand": third[0], "thirdperson_lefthand": third[1], "firstperson_righthand": first[0], "firstperson_lefthand": first[1]}


# each turret item: its shape, and how it stands in a slot (degrees about x and y)
TURRET_UP, TURRET_LONG, TURRET_FACE = (28, 325), (24, 304), (16, 326)
TURRET_ITEMS = {
    "heavy_turret_chassis": (turret_yoke, TURRET_UP), "light_turret_chassis": (turret_mantis, TURRET_UP),
    "turret_laser_barrel": (lambda v: turret_laser(v, 0), TURRET_LONG), "turret_focused_laser_barrel": (lambda v: turret_laser(v, 1), TURRET_LONG),
    "turret_scatter_laser_barrel": (lambda v: turret_laser(v, 2), TURRET_LONG), "turret_siege_bore": (turret_bore, TURRET_LONG),
    "turret_autocannon_barrel": (lambda v: turret_cannon(v, 0), TURRET_LONG), "turret_focused_autocannon_barrel": (lambda v: turret_cannon(v, 1), TURRET_LONG),
    "turret_scatter_autocannon_barrel": (lambda v: turret_cannon(v, 2), TURRET_LONG), "turret_feed": (turret_feed, TURRET_UP),
    "turret_drive": (turret_drive, TURRET_UP), "turret_sensor": (turret_sensor, TURRET_UP),
    "light_turret_armour": (lambda v: turret_plate(v, False), TURRET_FACE), "heavy_turret_armour": (lambda v: turret_plate(v, True), TURRET_FACE),
    "turret_full_shield": (turret_full_shield, TURRET_UP), "turret_barrel_shield": (turret_barrel_shield, TURRET_FACE),
    "turret_round": (turret_round, (26, 306)), "anti_personnel_turret_engram": (turret_engram, (52, 24)), "siege_turret_engram": (siege_engram, (52, 24)),
    "turret_plate": (component_plate, (28, 325)), "servo_gear": (component_gear, (14, 328)), "field_coil": (component_coil, (28, 325)), "logic_wafer": (component_wafer, (48, 336)),
    "servo_motor": (component_motor, (24, 312)), "control_board": (component_board, (48, 336)), "emitter": (component_emitter, (28, 325)),
    "second_line": (factory_second_line, (22, 328)), "speed_upgrade": (factory_speed, (22, 328)),
    "wireless_upgrade": (hub_wireless, (22, 328)), "radius_upgrade": (hub_radius, (14, 328)), "volley_upgrade": (hub_volley, (22, 328)),
    "deployment_upgrade": (hidden_deployment, (22, 328)), "detection_upgrade": (hidden_detection, (22, 328)),
}


def turret_item(name):
    v = TurretPart(name)
    TURRET_ITEMS[name][0](v)
    return v


def turret_display(part, pose):
    """The item fills its slot as it does on the page, whatever its size, and is no larger in the hand, on the ground or in a frame than a sixteen-voxel part."""
    lo, hi = [min(k[i] for k in part.cubes) for i in range(3)], [max(k[i] for k in part.cubes) + 1 for i in range(3)]
    half = [(b - a) / 2 for a, b in zip(lo, hi)]
    (sx, cx), (sy, cy) = [(math.sin(math.radians(a)), math.cos(math.radians(a))) for a in pose]
    # the game turns about y first and then about x: how far the box's corners then reach across and up
    across = half[0] * abs(cy) + half[2] * abs(sy)
    up = half[0] * abs(sx * sy) + half[1] * abs(cx) + half[2] * abs(sx * cy)
    slot, fit = round(8 / (1.06 * max(across, up)), 3), min(1, 16 / max(b - a for a, b in zip(lo, hi)))
    def size(c):
        return [round(c * fit, 4)] * 3
    hand = {"rotation": [8, 200 if pose == TURRET_LONG else 335, 0], "translation": [0, 2, 0], "scale": size(0.5)}
    third = {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": size(0.375)}
    return {"gui": {"rotation": [*pose, 0], "translation": [0, 0, 0], "scale": [slot] * 3}, "ground": {"scale": size(0.3), "translation": [0, 3, 0]},
            "fixed": {"rotation": [0, 180, 0], "scale": size(0.55)}, "thirdperson_righthand": third, "thirdperson_lefthand": third, "firstperson_righthand": hand, "firstperson_lefthand": hand}


def bore_point(part, unit, centre):
    """Where a weapon's bore leaves its model, in the model's own units as model() places it: the middle of the barrel's front
    (the slot-tinted barrel's voxels within four of its tip) and the tip itself. The first-person motion aims this point (R10)."""
    measured = centre.boxes()
    lo = [min(b[i] for b in measured) for i in range(3)]
    hi = [max(b[i + 3] for b in measured) + 1 for i in range(3)]
    off = [8 - unit * (lo[i] + hi[i]) / 2 for i in range(3)]
    barrel = [k for k, r in part.cubes.items() if r == "mat_barrel"]
    tip = max(k[2] for k in barrel) + 1
    front = [k for k in barrel if k[2] >= tip - 4]
    mid = [(min(k[i] for k in front) + max(k[i] for k in front) + 1) / 2 for i in range(2)]
    return [round(mid[0] * unit + off[0], 4), round(mid[1] * unit + off[1], 4), round(tip * unit + off[2], 4)]


# ---- textures: 16 x 16 PNGs, three pixel shades of one colour --------------------------------------------------------------------
def png(width, height, rgba_rows):
    def chunk(kind, data):
        c = kind + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)
    raw = b"".join(b"\x00" + bytes(row) for row in rgba_rows)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")


def texture(colour, shades, alpha=255):
    rows = []
    r, g, b = (colour >> 16) & 255, (colour >> 8) & 255, colour & 255
    for y in range(16):
        row = []
        for x in range(16):
            h = hash01(x, y)
            f = shades[0] if h < 0.5 else (shades[1] if h < 0.82 else shades[2])
            row += [min(255, int(r * f)), min(255, int(g * f)), min(255, int(b * f)), alpha]
        rows.append(row)
    return png(16, 16, rows)


def main():
    models_dir = ASSETS / "models/item"
    textures_dir = ASSETS / "textures/item"
    for d in (models_dir, textures_dir):
        d.mkdir(parents=True, exist_ok=True)
    # remove only what this script writes (gen_block_models.py writes the machines' item models)
    for old in list(models_dir.glob("*.json")) + list(textures_dir.glob("part_*.png")):
        if old.name not in ("weapon_assembler.json", "weapon_enhancer.json", "weapon_fabricator.json", "range_target.json", "faraday_warden.json", "turret_assembler.json", "turret_base.json", "turret_ai.json", "turret_cable.json", "anti_personnel_turret.json", "component_factory.json"):
            old.unlink()
    for name, (colour, shades) in TEXTURES.items():
        (textures_dir / f"{name}.png").write_bytes(texture(colour, shades))
    for name, colour, alpha in GLASS_TEXTURES:
        (textures_dir / f"{name}.png").write_bytes(texture(colour, (1.0, 0.9, 1.0), alpha))
    print(f"textures: {len(TEXTURES) + len(GLASS_TEXTURES)}")
    all_parts = parts()
    by_name = {p.name: p for p in all_parts}
    # the Arc Disruptor's two emitters (D438)
    for emitter_part in (arc_emitter("flood_cage", 1), arc_emitter("needle_coil", 2)):
        all_parts.append(emitter_part)
        by_name[emitter_part.name] = emitter_part
    for part in all_parts + [engram(), engram("pulse_repeater_rifle_engram", twin=True), engram("longshot_lance_engram", prongs=True), engram("mag_driver_engram", hammer=True), engram("arc_disruptor_engram", cage=True), engram("arc_grenade_engram", throw=True), engram("plasma_grenade_engram", dome=True), engram("siege_launcher_engram", tube=True), blast_rocket(), rocket_casing(), blast_powder(), catalyst(), energy_round(), heavy_slug(), augment_chip(), blank_engram(), job_card(False), job_card(True), test_dummy(), damping_ring(1), damping_ring(2), damping_ring(3)]:
        data, n = model(part)
        if part.name in ("blank_job_card", "job_card"):
            card_display(data)
        (models_dir / f"{part.name}.json").write_text(json.dumps(data, indent=2) + "\n")
        print(f"{part.name}: {len(part.cubes)} voxels -> {n} cubes, gui scale {data['display']['gui']['scale'][0]}")
    for name, (_, pose) in TURRET_ITEMS.items():
        part = turret_item(name)
        data, n = model(part, turret_display(part, pose), hide_covered=True)
        (models_dir / f"{name}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
        print(f"{name}: {len(part.cubes)} voxels -> {n} cubes, {sum(len(e['faces']) for e in data['elements'])} faces, gui scale {data['display']['gui']['scale'][0]}")
    part = TurretPart("turret_wrench")
    turret_wrench(part)
    # drawn by code from two pieces, its body and its worm wheel, which turns (client/TurretItemRenderer)
    (models_dir / "turret_wrench.json").write_text(json.dumps({"parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_turret_slate"}, "display": wrench_display()}, indent=2) + "\n")
    boxes = part.boxes()
    middle = [8 - (min(b[a] for b in boxes) + max(b[a + 3] for b in boxes) + 1) / 2 + at + 0.5 for a, at in ((1, 23), (2, 0))]
    assert middle == [14.5, 8], f"client/TurretItemRenderer turns the wheel about y 14.5, z 8; it is at {middle}"
    for name, keep in (("body", {"wheel": False}), ("wheel", {"body": False})):
        piece = TurretPart(f"turret_wrench_{name}")
        turret_wrench(piece, **keep)
        data, n = model(piece, wrench_display(), centre=part, hide_covered=True)
        (models_dir / f"turret_wrench_{name}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
        print(f"turret_wrench_{name}: {len(piece.cubes)} voxels -> {n} cubes, {sum(len(e['faces']) for e in data['elements'])} faces")
    # the Arc Grenade (D472 to D475): its item model says it is drawn by code (client/GrenadeItemRenderer), which draws the body
    # with the tab shut and then the ball turning; a thrown one (client/ArcGrenadeRenderer) is drawn from the body with the tab
    # open, lamps lit or dark as it blinks, and the ball lit or dark. Every piece is placed by the whole grenade, so they line up
    whole = arc_grenade()
    data, n = model(whole)
    (models_dir / "arc_grenade.json").write_text(json.dumps({"parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_teal"}, "display": data["display"]}, indent=2) + "\n")
    for piece in (arc_grenade("arc_grenade_body", ball=None), arc_grenade("arc_grenade_thrown_on", ball=None, lamps="halo_on", tab_open=True),
                  arc_grenade("arc_grenade_thrown_off", ball=None, lamps="halo_off", tab_open=True), arc_grenade_ball(), arc_grenade_ball("arc_grenade_ball_off", "halo_off")):
        pdata, _ = model(piece, data["display"], 1.0, whole)
        (models_dir / f"{piece.name}.json").write_text(json.dumps(pdata, separators=(",", ":")) + "\n")
    print(f"arc_grenade: {len(whole.cubes)} voxels -> {n} cubes, drawn by code from five pieces")
    # the Plasma Grenade (D683 to D686), drawn by code in the same way (client/PlasmaFlask)
    whole, pieces = plasma_grenade()
    data, n = model(whole)
    (models_dir / "plasma_grenade.json").write_text(json.dumps({"parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_plasma"}, "display": data["display"]}, indent=2) + "\n")
    for piece in pieces:
        pdata, _ = model(piece, data["display"], 1.0, whole)
        (models_dir / f"{piece.name}.json").write_text(json.dumps(pdata, separators=(",", ":")) + "\n")
    print(f"plasma_grenade: {len(whole.cubes)} voxels -> {n} cubes, drawn by code from {len(pieces)} pieces")
    # the Grounding Charm: its bead dims as it wears, by the game's own "damage" property (the share of its points gone)
    fresh = grounding_charm()
    data, n = model(fresh)
    # each threshold is rounded down, so the share the game works out for exactly that many points is never just under it
    data["overrides"] = [{"predicate": {"damage": math.floor(w / 30 * 10000) / 10000}, "model": f"bsp_weapons:item/grounding_charm_w{w}"} for w in CHARM_WEAR]
    (models_dir / "grounding_charm.json").write_text(json.dumps(data, indent=2) + "\n")
    for w in CHARM_WEAR:
        worn, _ = model(grounding_charm(w), centre=fresh)
        (models_dir / f"grounding_charm_w{w}.json").write_text(json.dumps(worn, indent=2) + "\n")
    print(f"grounding_charm: {len(fresh.cubes)} voxels -> {n} cubes, {1 + len(CHARM_WEAR)} models")
    # the three frames the PLAN tab builds a weapon on, and where each part sits on each (not items: the client asks for these models by name)
    pistol_frame = frame()
    pistol_frame.name = "frame_laser_pistol"
    driver_frame = lance_frame()
    driver_frame.name = "frame_mag_driver"
    emp_frame = rifle_frame()
    emp_frame.name = "frame_arc_disruptor"
    siege_frame = lance_frame()
    siege_frame.name = "frame_siege_launcher"
    frames = {"laser_pistol": pistol_frame, "pulse_repeater_rifle": rifle_frame(), "longshot_lance": lance_frame(), "mag_driver": driver_frame, "arc_disruptor": emp_frame, "siege_launcher": siege_frame}
    for f in frames.values():
        data, n = model(f)
        (models_dir / f"{f.name}.json").write_text(json.dumps(data, indent=2) + "\n")
    (ASSETS / "weapon_seats.json").write_text(json.dumps(seats(all_parts, frames), indent=1) + "\n")
    print(f"frames: {len(frames)}, weapon_seats.json: {len(all_parts)} parts")
    # one item model per catalyst id, each the shared vial model (the tint handler colours the motes per item)
    for name in ("lapis_catalyst", "magnatite_catalyst", "illyrium_catalyst", "allthemodium_catalyst"):
        (models_dir / f"{name}.json").write_text(json.dumps({"parent": "bsp_weapons:item/catalyst"}, indent=2) + "\n")
    print("catalyst item models: 4")
    # the pistol once for each number of lit lamps; the item's "chips" property picks the model (the highest match wins)
    pistol_parts = [frame(), by_name["weapon_core"], by_name["focused_barrel"], by_name["energy_cell"], by_name["standard_grip"], by_name["scope"]]
    for chips in range(len(LAMPS) + 1):
        pistol = weapon("laser_pistol", pistol_parts, chips)
        data, n = model(pistol, WEAPON_DISPLAY)
        if chips == 0:
            data["overrides"] = [{"predicate": {"bsp_weapons:chips": c}, "model": f"bsp_weapons:item/laser_pistol_chips_{c}"} for c in range(1, len(LAMPS) + 1)]
        (models_dir / ("laser_pistol.json" if chips == 0 else f"laser_pistol_chips_{chips}.json")).write_text(json.dumps(data, indent=2) + "\n")
    print(f"laser_pistol: {len(pistol.cubes)} voxels -> {n} cubes with every lamp lit, {len(LAMPS) + 1} models")
    # the rifle once for each stock and each number of lit lamps; "stock" and "chips" pick the model (the last match wins, so
    # the list runs stock by stock, lamps rising). It is held a third larger, so a voxel is the pistol's size in the hand (D192).
    # in a slot, on the ground and in a frame it is fitted to the pistol's length instead
    fit = 40 / (63 * RIFLE_UNIT)
    display = {k: dict(v, scale=[round(c * (1 / RIFLE_UNIT if "person" in k else fit), 4) for c in v["scale"]]) for k, v in WEAPON_DISPLAY.items()}
    def rifle_name(stock, chips):
        return "pulse_repeater_rifle" if stock == 0 and chips == 0 else f"pulse_repeater_rifle_s{stock}_c{chips}"
    overrides = [{"predicate": {"bsp_weapons:stock": st, "bsp_weapons:chips": c}, "model": f"bsp_weapons:item/{rifle_name(st, c)}"}
                 for st in range(len(RIFLE_STOCKS)) for c in range(len(RIFLE_LAMPS) + 1) if (st, c) != (0, 0)]
    longest = rifle(by_name["braced_stock"], len(RIFLE_LAMPS))  # every rifle model is placed by this one's bounds, so the grip stays in the hand whatever the stock
    for st, stock_name in enumerate(RIFLE_STOCKS):
        for chips in range(len(RIFLE_LAMPS) + 1):
            r = rifle(by_name[stock_name], chips)
            data, n = model(r, display, RIFLE_UNIT, longest)
            if (st, chips) == (0, 0):
                data["overrides"] = overrides
            (models_dir / f"{rifle_name(st, chips)}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")  # thirty models: written close
    zs = [z for (_, _, z) in r.cubes]
    print(f"pulse_repeater_rifle: {len(r.cubes)} voxels -> {n} cubes with the Braced Stock and every lamp lit, {max(zs) - min(zs) + 1} voxels long, {len(overrides) + 1} models")
    # the Lance the same way: thirty models, placed by the longest, a voxel the pistol's size in the hand, fitted to the pistol's length elsewhere
    longest = lance(by_name["braced_stock"], len(LANCE_LAMPS))
    zs = [z for (_, _, z) in longest.cubes]
    length = max(zs) - min(zs) + 1
    fit = 40 / (length * LANCE_UNIT)
    display = {k: dict(v, scale=[round(c * (1 / LANCE_UNIT if "person" in k else fit), 4) for c in v["scale"]]) for k, v in WEAPON_DISPLAY.items()}
    def lance_name(stock, chips):
        return "longshot_lance" if stock == 0 and chips == 0 else f"longshot_lance_s{stock}_c{chips}"
    overrides = [{"predicate": {"bsp_weapons:stock": st, "bsp_weapons:chips": c}, "model": f"bsp_weapons:item/{lance_name(st, c)}"}
                 for st in range(len(RIFLE_STOCKS)) for c in range(len(LANCE_LAMPS) + 1) if (st, c) != (0, 0)]
    for st, stock_name in enumerate(RIFLE_STOCKS):
        for chips in range(len(LANCE_LAMPS) + 1):
            l = lance(by_name[stock_name], chips)
            data, n = model(l, display, LANCE_UNIT, longest)
            if (st, chips) == (0, 0):
                data["overrides"] = overrides
            (models_dir / f"{lance_name(st, chips)}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
    print(f"longshot_lance: {len(l.cubes)} voxels -> {n} cubes with the Braced Stock and every lamp lit, {length} voxels long, {len(overrides) + 1} models")

    # the Arc Disruptor: a model for each stock and each emitter, placed by the longest; "stock" and "emitter" pick it
    longest = arc_disruptor(by_name["braced_stock"], 2)
    zs = [z for (_, _, z) in longest.cubes]
    length = max(zs) - min(zs) + 1
    fit = 40 / (length * ARC_UNIT)
    display = {k: dict(v, scale=[round(c * (1 / ARC_UNIT if "person" in k else fit), 4) for c in v["scale"]]) for k, v in WEAPON_DISPLAY.items()}
    # the item's own model says it is drawn by code (client/ArcRenderer): that draws the body for the stock and emitter fitted,
    # then the ball, a model of its own, turned in its cage (D403). All of them are placed by the longest, so they line up
    (models_dir / "arc_disruptor.json").write_text(json.dumps({"parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_metal"}, "display": display}, indent=2) + "\n")
    for st, stock_name in enumerate(RIFLE_STOCKS):
        for em in range(len(ARC_EMITTERS)):
            a = arc_disruptor(by_name[stock_name], em, ball=False)
            data, n = model(a, display, ARC_UNIT, longest)
            (models_dir / f"arc_disruptor_body_s{st}_e{em}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
    for em in range(len(ARC_EMITTERS)):
        data, _ = model(arc_orb(em), display, ARC_UNIT, longest)
        (models_dir / f"arc_orb_e{em}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
    print(f"arc_disruptor: {len(a.cubes)} voxels -> {n} cubes with the Braced Stock and the Needle Coil, {length} voxels long, nine bodies and three balls")
    # where the client's layer lays it on a back (D395): a point on the rail about the middle of its length, from the model's
    # middle in model units, and the voxels from there to the side that lies on the back
    b = bounds(longest)
    centre = [(b[i] + b[i + 3]) / 2 for i in range(3)]
    arc_fit = {"unit": ARC_UNIT, "middle": [round((ARC_BACK[i] - centre[i]) * ARC_UNIT, 4) for i in range(3)], "length": length, "height": b[4] - b[1], "depth": ARC_DEPTH}
    print(f"arc_disruptor: bounds {b}, middle at {arc_fit['middle']}")

    # the Mag Driver: one model a stock. It is drawn on the shoulder and across the back by the client's own layer, which
    # asks for the bare model, so its two in-hand transforms in third person draw nothing; in first person it is raised
    # to the shoulder; in a slot, on the ground and in a frame it is fitted to the pistol's length like the others
    longest = mag_driver(2)
    b = bounds(longest)
    length = b[5] - b[2]
    fit = 40 / (length * DRIVER_UNIT)
    display = {k: dict(v, scale=[round(c * (1 / DRIVER_UNIT if "person" in k else fit), 4) for c in v["scale"]]) for k, v in WEAPON_DISPLAY.items()}
    # first person: the saddle's underside about where the right shoulder is from the eye (0.36 right, 0.32 down, 0.1 behind,
    # in blocks), worked from the game's own first-person place for a held item (0.56, -0.52, -0.72) and the saddle's place in
    # the model after the half turn
    display["firstperson_righthand"] = dict(display["firstperson_righthand"], translation=[-4.25, 2.15, 6.4])
    display["firstperson_lefthand"] = dict(display["firstperson_lefthand"], translation=[-4.25, 2.15, 6.4])
    def driver_name(stock):
        return "mag_driver" if stock == 0 else f"mag_driver_s{stock}"
    # in a player's hand the client's own layer draws it on the shoulder, so a player's weapon takes a model whose two
    # third-person in-hand transforms draw nothing (the item's "shouldered" property); a mob or an armour stand that holds one
    # shows it in the hand like any weapon (D366). The last match wins: stock by stock, then the same for a player
    overrides = [{"predicate": {"bsp_weapons:stock": st}, "model": f"bsp_weapons:item/{driver_name(st)}"} for st in (1, 2)]
    overrides += [{"predicate": {"bsp_weapons:stock": st, "bsp_weapons:shouldered": 1}, "model": f"bsp_weapons:item/{driver_name(st)}_shouldered"} for st in (0, 1, 2)]
    nothing = {hand: dict(display[hand], scale=[0, 0, 0]) for hand in ("thirdperson_righthand", "thirdperson_lefthand")}
    for st in range(len(RIFLE_STOCKS)):
        (models_dir / f"{driver_name(st)}_shouldered.json").write_text(json.dumps({"parent": f"bsp_weapons:item/{driver_name(st)}", "display": nothing}, indent=2) + "\n")
    for st in range(len(RIFLE_STOCKS)):
        d = mag_driver(st)
        data, n = model(d, display, DRIVER_UNIT, longest)
        if st == 0:
            data["overrides"] = overrides
        (models_dir / f"{driver_name(st)}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
        print(f"mag_driver, stock {st}: {len(d.cubes)} voxels -> {n} cubes")
    # where the client's layer finds the shoulder on the model: the saddle's underside, from the model's middle, in model units
    centre = [(b[i] + b[i + 3]) / 2 for i in range(3)]
    shoulder = [round((DRIVER_SHOULDER[i] - centre[i]) * DRIVER_UNIT, 4) for i in range(3)]
    middle = [round(((0, -10, 22)[i] - centre[i]) * DRIVER_UNIT, 4) for i in range(3)]
    driver_fit = {"unit": DRIVER_UNIT, "shoulder": shoulder, "middle": middle, "length": length, "height": b[4] - b[1]}
    print(f"mag_driver: {length} voxels long, bounds {b}, shoulder at {shoulder}, middle at {middle}")

    # the Siege Launcher: one model a barrel shape and warhead, all placed by the box that holds every one of them, so the
    # saddle stays on the shoulder whatever is fitted. Drawn on the shoulder and across the back by the client's layer, as the
    # Mag Driver is; in first person the saddle's underside sits where the Mag Driver's does
    shapes = [siege_launcher(bar, war) for bar in range(3) for war in range(3)]
    lo = [min(min(c[i] for c in sh.cubes) for sh in shapes) for i in range(3)]
    hi = [max(max(c[i] for c in sh.cubes) for sh in shapes) for i in range(3)]
    envelope = Part("siege_launcher_envelope").fill(lo[0], lo[1], lo[2], lo[0], lo[1], lo[2], GUNMETAL).fill(hi[0], hi[1], hi[2], hi[0], hi[1], hi[2], GUNMETAL)
    b = bounds(envelope)
    length = b[5] - b[2]
    fit = 40 / (length * LAUNCHER_UNIT)
    display = {k: dict(v, scale=[round(c * (1 / LAUNCHER_UNIT if "person" in k else fit), 4) for c in v["scale"]]) for k, v in WEAPON_DISPLAY.items()}
    centre = [(b[i] + b[i + 3]) / 2 for i in range(3)]
    shoulder = [round((LAUNCHER_SHOULDER[i] - centre[i]) * LAUNCHER_UNIT, 4) for i in range(3)]
    # first person: the game places a held item at (0.56, -0.52, -0.72) from the eye and then the model by its transform (a
    # half turn about y, then the scale); the translation that brings the saddle's underside to (0.36, -0.32, 0.1) is worked
    # out from those, as the Mag Driver's was (the same sums give its -4.25, 2.15, 6.4)
    k = display["firstperson_righthand"]["scale"][0]
    turned = (-k * shoulder[0], k * shoulder[1], -k * shoulder[2])
    first = [round(16 * (t - g) - q, 2) for t, g, q in zip((0.36, -0.32, 0.1), (0.56, -0.52, -0.72), turned)]
    # the left hand: the game places it at -0.56 and turns the translation's x round, but not the model, so its x is worked on
    # its own, the saddle further out (0.49) so the drum and the Wide Bore's flared mouth, on the inner side in that hand, stay
    # as clear of the crosshair as in the right (about four degrees)
    first_left = [round(-16 * (-0.49 + 0.56) + turned[0], 2), first[1], first[2]]
    display["firstperson_righthand"] = dict(display["firstperson_righthand"], translation=first)
    display["firstperson_lefthand"] = dict(display["firstperson_lefthand"], translation=first_left)
    # the item's own model says it is drawn by code (client/LauncherRenderer, D607): that draws the body for the barrel and warhead
    # fitted, then the drum, a model of its own, turned about its axis a quarter for each rocket spent. All are placed by the
    # envelope, so they line up. A player's launcher is drawn by the shoulder layer: its shouldered model draws nothing in a
    # third-person hand
    nothing = {hand: dict(display[hand], scale=[0, 0, 0]) for hand in ("thirdperson_righthand", "thirdperson_lefthand")}
    (models_dir / "siege_launcher.json").write_text(json.dumps({"parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_metal"}, "display": display,
        "overrides": [{"predicate": {"bsp_weapons:shouldered": 1}, "model": "bsp_weapons:item/siege_launcher_shouldered"}]}, indent=2) + "\n")
    (models_dir / "siege_launcher_shouldered.json").write_text(json.dumps({"parent": "bsp_weapons:item/siege_launcher", "display": nothing}, indent=2) + "\n")
    for n in range(9):
        body = siege_launcher(n // 3, n % 3, "body")
        data, cubes = model(body, display, LAUNCHER_UNIT, envelope, hide_covered=True)
        (models_dir / f"siege_launcher_body_{n}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
        print(f"siege_launcher {LAUNCHER_BARRELS[n // 3] or 'standard barrel'}, {LAUNCHER_WARHEADS[n % 3]}: {len(body.cubes)} voxels -> {cubes} cubes, and the drum")
    measured = envelope.boxes()
    off = [8 - LAUNCHER_UNIT * (min(bx[i] for bx in measured) + max(bx[i + 3] for bx in measured) + 1) / 2 for i in range(3)]
    drum_axes = []
    for bar in range(3):
        data, cubes = model(siege_launcher(bar, 0, "drum"), display, LAUNCHER_UNIT, envelope, hide_covered=True)
        (models_dir / f"siege_launcher_drum_b{bar}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
        ax = launcher_drum_axis(bar)
        drum_axes.append([round(ax[0] * LAUNCHER_UNIT + off[0], 4), round(ax[1] * LAUNCHER_UNIT + off[1], 4)])
    print(f"siege_launcher: three drums, {cubes} cubes the last, turning about {drum_axes}")
    # across the back as the page lays it (D544): upright, its underside (saddle, grip, stock) on the back and its top away, the
    # muzzle up over the right shoulder; the middle is on the tube's axis 27 voxels along (the page's 32, five back, so the
    # exhaust ends just above the soles on a player's own body); the depth runs from there down to the underside. On the left
    # shoulder it is drawn mirrored, the tube outboard
    yc = 9
    middle = [round(((-4, yc, 27)[i] - centre[i]) * LAUNCHER_UNIT, 4) for i in range(3)]
    launcher_fit = {"unit": LAUNCHER_UNIT, "shoulder": shoulder, "middle": middle, "length": length, "height": b[4] - b[1], "depth": yc - b[1],
                    "upright": True, "mirror_left": True}
    print(f"siege_launcher: {length} voxels long, bounds {b}, shoulder at {shoulder}, middle at {middle}, first person at {first}, left {first_left}")
    (ASSETS / "shoulder_weapons.json").write_text(json.dumps({"mag_driver": driver_fit, "arc_disruptor": arc_fit, "siege_launcher": launcher_fit}, indent=1) + "\n")
    # where each class's bore leaves its model, for the first-person motion's aim (WP-14b, R10): its model, as the item's first-person
    # display places it, turns about the hand so this point's line meets the point under the crosshair
    bores = {
        "laser_pistol": bore_point(weapon("laser_pistol", pistol_parts, 0), 1.0, weapon("laser_pistol", pistol_parts, 0)),
        "pulse_repeater_rifle": bore_point(rifle(by_name["compact_stock"], 0), RIFLE_UNIT, rifle(by_name["braced_stock"], len(RIFLE_LAMPS))),
        "longshot_lance": bore_point(lance(by_name["compact_stock"], 0), LANCE_UNIT, lance(by_name["braced_stock"], len(LANCE_LAMPS))),
        "arc_disruptor": bore_point(arc_disruptor(by_name["compact_stock"], 0), ARC_UNIT, arc_disruptor(by_name["braced_stock"], 2)),
        "mag_driver": bore_point(mag_driver(0), DRIVER_UNIT, mag_driver(2)),
        "siege_launcher": bore_point(siege_launcher(0, 0), LAUNCHER_UNIT, envelope),
    }
    # and where the launcher's drum turns about, a barrel shape each (D607), in the model's own units: x, y; it turns about z
    (ASSETS / "first_person.json").write_text(json.dumps({"bores": bores, "launcher_drums": drum_axes}, indent=1) + "\n")
    print("first_person.json: " + ", ".join(f"{k} {v}" for k, v in bores.items()))
    # the rocket in flight, one model a warhead, drawn by code (client/RocketRenderer), its two metals tinted there
    for war in range(3):
        data, n = model(flight_rocket(war))
        (models_dir / f"rocket_flight_{war}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")
    print(f"rocket_flight: three, {n} cubes the last")


if __name__ == "__main__":
    main()
