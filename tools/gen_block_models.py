#!/usr/bin/env python3
"""Writes the Weapon Assembler's block model, blockstates and item model (owner decisions D51, D55 to D60). The machine is
a 32 x 24 x 16 voxel table, the same shape as tools/preview/assembler_refined.html with the arms folded, merged into cubes
and written as one block model that spans the two block spaces (x 0 to 32) from the left space. Its front is the model's
south face (+z), so a player facing the machine sees the pod on their left; the blockstate turns it for each facing. The
companion block has an empty model. Textures come from tools/gen_part_models.py (run it first). Edit this script, never
the output.

  python3 tools/gen_block_models.py
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_part_models import Part, GUNMETAL, GOLD, DARK, TEAL, RED, LIGHT, VIOLET, GLASS, ROLE_TEXTURE, WARDEN_LIT, face_uv, png  # noqa: E402

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_weapons"
GLOW = "machine_glow"  # the display grid's brighter pixels, unlit: drawn with the teal texture here
ROLE_TEXTURE[GLOW] = "part_teal"


def machine(parked=True):
    """Front is +z (south). x 0..31 across both spaces, y 0..23, z 0..15. parked=True adds the two arms' moving pieces folded
    (upper arm, elbow, forearm, tip), as the item shows them; the placed block leaves them to its renderer."""
    b = Part("weapon_assembler")
    # the base: feet, vents, a gold seam at the top
    b.fill(0, 0, 0, 31, 7, 15, GUNMETAL).fill(0, 0, 0, 31, 0, 15, DARK).fill(0, 7, 0, 31, 7, 15, GOLD).fill(1, 1, 1, 30, 6, 14, GUNMETAL)
    for z in (2, 5, 8, 11, 13):
        b.fill(0, 2, z, 0, 5, z, DARK).fill(31, 2, z, 31, 5, z, DARK)
    for x in (2, 5, 8, 11, 13):
        b.fill(x, 2, 15, x, 5, 15, DARK)                                                        # front vents under the pod
    b.fill(18, 2, 15, 29, 5, 15, DARK).fill(19, 3, 15, 28, 4, 15, LIGHT)                        # the service hatch under the console
    # the pod, left half: the lit plate, the back housing, the glass shell over the front and top
    b.fill(2, 8, 6, 13, 8, 13, TEAL).fill(3, 8, 7, 12, 8, 12, DARK).fill(4, 8, 8, 11, 8, 11, TEAL)
    b.fill(0, 8, 0, 15, 19, 5, GUNMETAL).fill(1, 9, 1, 14, 18, 4, DARK).fill(0, 19, 0, 15, 19, 5, LIGHT)
    b.fill(2, 10, 6, 13, 17, 6, DARK).fill(3, 11, 6, 12, 16, 6, GUNMETAL).fill(4, 12, 6, 11, 15, 6, TEAL).fill(5, 13, 6, 10, 14, 6, DARK)
    b.fill(0, 8, 6, 15, 19, 15, GLASS).cut(1, 8, 6, 14, 18, 14)                                   # the shell
    b.fill(0, 8, 15, 15, 8, 15, GOLD).fill(0, 8, 6, 0, 8, 15, GOLD).fill(15, 8, 6, 15, 8, 15, GOLD)   # its foot
    b.fill(0, 19, 15, 15, 19, 15, GOLD).fill(0, 19, 6, 0, 19, 15, GOLD).fill(15, 19, 6, 15, 19, 15, GOLD)  # and crown
    b.fill(0, 8, 15, 0, 19, 15, GOLD).fill(15, 8, 15, 15, 19, 15, GOLD)                            # corner posts
    # the console, right half: a stepped desk, the display grid, the readout, buttons, dials, the lever, the lamp
    b.fill(16, 8, 0, 31, 10, 15, GUNMETAL).fill(16, 11, 0, 31, 12, 11, GUNMETAL).fill(16, 13, 0, 31, 14, 7, GUNMETAL).fill(16, 15, 0, 31, 15, 3, GUNMETAL)
    b.fill(17, 11, 8, 30, 11, 11, LIGHT).fill(17, 13, 4, 30, 13, 7, LIGHT)
    b.fill(18, 12, 4, 29, 12, 7, DARK).fill(18, 14, 0, 29, 14, 3, DARK)
    for gx in range(18, 30):
        for gz in range(4, 8):
            b.fill(gx, 12, gz, gx, 12, gz, TEAL if (gx + gz) % 2 == 0 else GLOW)                    # the display grid
    b.fill(19, 15, 0, 28, 15, 3, TEAL).fill(20, 15, 1, 27, 15, 2, DARK).fill(21, 15, 2, 26, 15, 2, GLOW)  # the upper readout
    for bx in range(17, 31, 2):
        b.fill(bx, 11, 14, bx, 11, 14, GOLD).fill(bx, 11, 13, bx, 11, 13, RED if bx % 4 == 1 else GOLD)   # two button banks
    b.fill(17, 11, 15, 30, 11, 15, LIGHT)
    for dx in (19, 23, 27):
        b.fill(dx - 1, 12, 9, dx + 1, 12, 11, DARK).fill(dx, 12, 10, dx, 12, 10, GOLD).fill(dx, 13, 10, dx, 13, 10, TEAL)  # dials
    b.fill(30, 11, 9, 30, 14, 9, GOLD).fill(30, 15, 9, 30, 15, 9, RED)                               # the lever
    b.fill(16, 16, 0, 31, 16, 2, GUNMETAL).fill(28, 17, 1, 30, 18, 1, DARK).fill(29, 17, 2, 29, 18, 2, TEAL)  # the lamp housing
    # the hologram panel above the console: a checker of teal, tilted back; static here (the live hologram is a later pass)
    for px in range(18, 30):
        for py in range(17, 23):
            if (px + py) % 2 == 0:
                b.fill(px, py, 3 + (py - 17) // 2, px, py, 3 + (py - 17) // 2, GLOW)
    # the two arms, folded: posts, gold shoulder rings, upper arms back, forearms down
    for ax in (2, 12):
        b.fill(ax, 19, 2, ax + 1, 20, 3, GUNMETAL).fill(ax - 1, 21, 1, ax + 2, 21, 4, GOLD).cut(ax, 21, 2, ax + 1, 21, 3)
        b.fill(ax, 22, 2, ax + 1, 23, 3, GUNMETAL)
        if parked:
            b.fill(ax, 22, 4, ax + 1, 23, 9, GUNMETAL).fill(ax, 21, 9, ax + 1, 21, 9, GOLD)
            b.fill(ax, 15, 9, ax + 1, 20, 9, GUNMETAL).fill(ax, 14, 9, ax + 1, 14, 9, TEAL)
    return b


def enhancer(parked=True):
    """The Weapon Enhancer, the Spire (D84; tools/preview/enhancer_refined.html): 16 x 32 x 16 from the lower space, the
    gauge lit to eleven of sixteen. Drawn with the front at z 0 and mirrored at the end so the front is the model's south
    face (+z) like the assembler's. parked=True adds the ring parked under the arm and the drum with three chips in its
    bays, for the item; the placed block's model leaves them out, because the game draws them moving (R17, R18)."""
    b = Part("weapon_enhancer")
    b.fill(0, 0, 0, 15, 6, 15, GUNMETAL).fill(0, 0, 0, 15, 0, 15, DARK).fill(0, 6, 0, 15, 6, 15, GOLD).fill(1, 6, 1, 14, 6, 14, LIGHT)   # the base, gold seam
    b.fill(4, 2, 0, 11, 4, 0, DARK).fill(5, 3, 0, 10, 3, 0, DARK).fill(5, 3, 0, 8, 3, 0, GOLD)                                          # the charge window
    for z in (2, 13):
        b.fill(0, 1, z, 0, 4, z, DARK).fill(15, 1, z, 15, 4, z, DARK)                                                                  # vents
    b.fill(0, 1, 5, 0, 5, 10, GOLD).fill(0, 2, 6, 0, 4, 9, DARK).fill(0, 3, 7, 0, 3, 8, VIOLET)                                          # the core hatch, left
    b.fill(15, 1, 5, 15, 5, 10, GOLD).fill(15, 2, 6, 15, 4, 9, DARK).fill(15, 2, 6, 15, 2, 9, LIGHT)                                     # the repair hopper, right
    b.fill(3, 7, 10, 12, 25, 15, GUNMETAL).fill(3, 7, 10, 12, 7, 15, LIGHT).fill(4, 8, 9, 11, 24, 9, DARK)                               # the spine and its face plate
    for y in range(9, 25):
        b.fill(6, y, 9, 9, y, 9, GOLD if y <= 19 else DARK)                                                                              # the energy gauge
    b.fill(2, 9, 11, 2, 24, 11, GOLD).fill(13, 9, 11, 13, 24, 11, GOLD)                                                                  # gold stripes
    for vy in range(10, 25, 4):
        b.fill(2, vy, 13, 2, vy + 1, 13, DARK).fill(13, vy, 13, 13, vy + 1, 13, DARK)                                                    # side vents
    b.fill(4, 25, 9, 11, 25, 9, GOLD)                                                                                                     # the lip over the plate
    b.fill(3, 26, 2, 12, 27, 15, GUNMETAL).fill(3, 27, 2, 12, 27, 2, GOLD).fill(3, 26, 2, 12, 26, 2, LIGHT)                              # the top arm
    b.fill(7, 23, 4, 8, 25, 5, GUNMETAL).fill(6, 21, 3, 9, 22, 6, GOLD).cut(7, 21, 4, 8, 22, 5)                                          # the clamp and its jaws
    b.fill(5, 7, 2, 10, 8, 7, GOLD).cut(6, 7, 3, 9, 8, 6).fill(6, 7, 3, 9, 7, 6, DARK).fill(7, 7, 4, 8, 7, 5, TEAL)                      # the socket, teal seat lamp
    if parked:
        b.fill(3, 24, 0, 12, 24, 9, GOLD).cut(4, 24, 1, 11, 24, 8).fill(7, 24, 0, 8, 24, 0, TEAL).fill(7, 24, 9, 8, 24, 9, TEAL).fill(3, 24, 4, 3, 24, 5, TEAL).fill(12, 24, 4, 12, 24, 5, TEAL)  # the ring, parked
        b.fill(5, 28, 2, 10, 30, 7, GUNMETAL)                                                                                                 # the drum
        for q in ((5, 2), (10, 2), (5, 7), (10, 7)):
            b.cut(q[0], 28, q[1], q[0], 30, q[1])
        b.fill(6, 31, 3, 9, 31, 6, GOLD).fill(7, 31, 4, 8, 31, 5, DARK)                                                                       # its cap
        b.cut(7, 28, 2, 8, 30, 2).fill(7, 28, 2, 8, 28, 2, GUNMETAL).fill(7, 29, 2, 8, 29, 2, GOLD).fill(7, 30, 2, 7, 30, 2, GOLD)            # front bay: a Piercing shard
        b.cut(10, 28, 4, 10, 30, 5).fill(10, 28, 4, 10, 28, 5, GUNMETAL).fill(10, 29, 4, 10, 29, 5, RED).fill(10, 30, 5, 10, 30, 5, RED)      # right bay: Overcharge
        b.cut(5, 28, 4, 5, 30, 5).fill(5, 28, 4, 5, 28, 5, GUNMETAL).fill(5, 29, 4, 5, 29, 5, TEAL).fill(5, 30, 4, 5, 30, 4, TEAL)            # left bay: Coolant
        b.cut(7, 28, 7, 8, 30, 7).fill(7, 28, 7, 8, 28, 7, DARK)                                                                             # back bay: empty
    b.cubes = {(x, y, 15 - z): r for (x, y, z), r in b.cubes.items()}
    return b


def fabricator(parked=True):
    """The Weapon Fabricator, the Gantry Printer (D108; tools/preview/fabricator_refined.html): 32 x 16 x 16 from the tower
    space, the bed bare, the gauge lit to four of six. Drawn with the front at z 0 as the page draws it and mirrored at the
    end so the front is the model's south face (+z) like the other machines'. parked=True adds the bridge and head parked
    at the back, for the item; the placed block's model leaves them out, because the game draws them moving (R25)."""
    b = Part("weapon_fabricator")
    b.fill(0, 0, 0, 31, 5, 15, GUNMETAL).fill(0, 0, 0, 31, 0, 15, DARK).fill(0, 5, 0, 31, 5, 15, GOLD).fill(1, 5, 1, 30, 5, 14, LIGHT)   # the base, gold seam
    for z in range(2, 14, 3):
        b.fill(0, 1, z, 0, 4, z, DARK).fill(31, 1, z, 31, 4, z, DARK)                                                                    # side vents
    for x in range(8, 30, 3):
        b.fill(x, 1, 0, x, 4, 0, DARK)                                                                                                    # front vents
    b.fill(6, 6, 3, 25, 6, 12, DARK)                                                                                                       # the bed
    for gx in range(7, 25, 3):
        for gz in range(4, 12, 3):
            b.fill(gx, 6, gz, gx, 6, gz, TEAL)                                                                                            # its teal grid
    for cx, cz in ((5, 2), (26, 2), (5, 13), (26, 13)):
        b.fill(cx, 6, cz, cx, 15, cz, GUNMETAL).fill(cx, 15, cz, cx, 15, cz, GOLD)                                                      # the four posts
    b.fill(5, 15, 2, 5, 15, 13, GOLD).fill(26, 15, 2, 26, 15, 13, GOLD).fill(5, 14, 3, 5, 14, 12, LIGHT).fill(26, 14, 3, 26, 14, 12, LIGHT)  # the rails
    b.fill(0, 6, 4, 4, 15, 15, GUNMETAL).fill(0, 6, 4, 4, 6, 15, LIGHT)                                                                   # the tower
    b.fill(1, 7, 3, 3, 14, 3, DARK)
    for y in range(8, 14):
        b.fill(1, y, 3, 3, y, 3, GOLD if y <= 11 else DARK)                                                                               # the energy gauge on its front
    b.fill(0, 15, 5, 4, 15, 10, GOLD).cut(1, 15, 6, 3, 15, 9).fill(1, 15, 6, 3, 15, 9, DARK).fill(1, 15, 7, 3, 15, 8, VIOLET)             # the hopper on top, an ingot in it
    b.fill(0, 8, 7, 0, 13, 12, DARK).fill(0, 9, 8, 0, 12, 11, TEAL).fill(0, 10, 9, 0, 11, 10, GUNMETAL)                                   # the spool on the left side
    b.fill(0, 11, 13, 0, 11, 14, GUNMETAL).fill(1, 11, 13, 4, 11, 13, GUNMETAL)                                                           # its feed tube
    b.fill(27, 6, 0, 31, 7, 6, GUNMETAL).fill(27, 8, 3, 31, 8, 6, GUNMETAL).fill(28, 8, 0, 30, 8, 2, LIGHT).fill(28, 9, 3, 30, 9, 6, DARK).fill(29, 9, 4, 29, 9, 5, TEAL)  # the console
    b.fill(28, 9, 1, 28, 9, 1, GOLD).fill(30, 9, 1, 30, 9, 1, RED)                                                                        # its two buttons
    b.fill(31, 8, 1, 31, 10, 1, GOLD).fill(31, 11, 1, 31, 11, 1, RED).fill(27, 9, 1, 27, 9, 1, GOLD)                                     # the lever and the job lamp
    b.fill(27, 6, 11, 31, 9, 15, GUNMETAL).fill(27, 10, 11, 31, 10, 15, GOLD).cut(28, 10, 12, 30, 10, 14).fill(28, 10, 12, 30, 10, 14, DARK)  # the tray, back right
    if parked:
        b.fill(5, 13, 12, 26, 13, 13, GUNMETAL).fill(5, 13, 12, 26, 13, 12, GOLD).fill(5, 12, 12, 5, 12, 13, GUNMETAL).fill(26, 12, 12, 26, 12, 13, GUNMETAL)  # the bridge, parked at the back
    if parked:
        b.fill(23, 10, 12, 24, 12, 13, GUNMETAL).fill(23, 13, 12, 24, 13, 13, GOLD).fill(23, 9, 12, 24, 9, 13, TEAL)                          # the head on it, nozzle down
    b.cubes = {(x, y, 15 - z): r for (x, y, z), r in b.cubes.items()}
    return b


# R7, D654: the card reader on the console's top, in the page's own fractions of a voxel, front at z 0 as fabricator() draws:
# a gunmetal block, the dark slot along its top, a gold back edge and the lamp on its front face, unlit
# (beside the reader the lever hid it from in front). fabricator/JobLook has the same
# numbers for the card and the lit lamp, which the game draws
READER = [(27.9, 10, 4.8, 31.1, 11.4, 6.6, GUNMETAL), (28.1, 11.4, 5.45, 30.9, 11.5, 5.95, DARK), (27.9, 11.4, 6.4, 31.1, 11.5, 6.6, GOLD), (29, 10.4, 4.6, 30, 11.1, 4.8, DARK)]


def with_reader(model):
    """The Fabricator's block model with the reader's boxes, mirrored like the rest so the front is the south face."""
    for (x0, y0, z0, x1, y1, z1, role) in READER:
        z0, z1 = round(16 - z1, 3), round(16 - z0, 3)
        tex = ROLE_TEXTURE[role]
        faces = {face: {"uv": [round(v, 3) for v in face_uv(face, x0, y0, z0, x1, y1, z1)], "texture": f"#{tex}"} for face in ("north", "south", "east", "west", "up", "down")}
        model["elements"].append({"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces})
    return model


def target():
    """D293: the Range Target, as tools/preview/dummy_target_refined.html draws it. A cased block with its edges taken off;
    on the front (+z) a red centre, a gold ring and a teal ring; vents and gold studs on the sides; a lens on top; a port behind."""
    p = Part("range_target").fill(0, 0, 0, 15, 15, 15, GUNMETAL)
    for i in range(16):
        for a, b in ((0, 0), (15, 0), (0, 15), (15, 15)):
            p.cut(i, a, b, i, a, b).cut(a, i, b, a, i, b).cut(a, b, i, a, b, i)
    for x in range(1, 15):
        for y in range(1, 15):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            role = RED if d < 1.6 else DARK if d < 3.2 else GOLD if d < 4.7 else DARK if d < 6.0 else TEAL if d < 7.2 else None
            if role:
                p.fill(x, y, 15, x, y, 15, role)
    for y in (4, 7, 10):
        p.fill(0, y, 4, 0, y, 11, DARK).fill(15, y, 4, 15, y, 11, DARK)
    for a in (2, 13):
        for b in (2, 13):
            p.fill(0, a, b, 0, a, b, GOLD).fill(15, a, b, 15, a, b, GOLD)
    p.fill(5, 15, 5, 10, 15, 10, DARK).fill(6, 16, 6, 9, 16, 9, GOLD).fill(7, 16, 7, 8, 16, 8, TEAL)
    return p.fill(6, 6, 0, 9, 9, 0, DARK).fill(7, 7, 0, 8, 8, 0, GOLD)


def cyl(p, cx, cz, r, y0, y1, role, r0=0.0):
    """An upright round section about (cx, cz); r0 leaves a hole."""
    reach = int(r) + 2
    for x in range(-reach, reach):
        for z in range(-reach, reach):
            d = ((x + 0.5) ** 2 + (z + 0.5) ** 2) ** 0.5
            if r0 <= d <= r:
                p.fill(cx + x, y0, cz + z, cx + x, y1, cz + z, role)
    return p


WARDEN_CHARGES, WARDEN_RINGS = 8, 3


def warden(charges=0, rings=0):
    """D417, D428: the Faraday Warden, the Ground Anvil of tools/preview/emp_protection_refined.html. A dark base with eight
    small lamps front and back (one a charge) and three cartridge seats a side (one a ring), a bronze coil round a dark core
    between four brass posts, and a domed top that is lit with a charge in it and dark with none. The same from every side
    that matters, so it has no facing. Every voxel's key says which piece it belongs to: see warden_pieces."""
    p = Part("faraday_warden")
    p.fill(0, 0, 0, 15, 5, 15, GUNMETAL).cut(0, 5, 0, 15, 5, 0).cut(0, 5, 15, 15, 5, 15).cut(0, 5, 0, 0, 5, 15).cut(15, 5, 0, 15, 5, 15)
    p.fill(0, 0, 0, 15, 0, 15, DARK).fill(1, 5, 1, 14, 5, 14, "brass").fill(2, 5, 2, 13, 5, 13, GUNMETAL)
    for i in range(WARDEN_CHARGES):                                                                 # eight small lamps front and back
        role = "lamp_on" if i < charges else "lamp_off"
        p.fill(1 + i * 2, 2, 0, 1 + i * 2, 2, 0, role).fill(1 + i * 2, 3, 0, 1 + i * 2, 3, 0, DARK)
        p.fill(14 - i * 2, 2, 15, 14 - i * 2, 2, 15, role).fill(14 - i * 2, 3, 15, 14 - i * 2, 3, 15, DARK)
    for z, n in ((2, 1), (7, 2), (12, 3)):                                                         # three cartridges a side
        for x in (0, 15):
            p.fill(x, 1, z - 1, x, 4, z + 1, "iron").fill(x, 2, z, x, 3, z, f"ring_{n}" if n <= rings else "seat")
    for y in range(6, 12):                                                                         # the coil
        cyl(p, 8, 8, 6.1 if y % 2 else 6.6, y, y, "bronze_dark" if y % 2 else "bronze", 4.4)
    cyl(p, 8, 8, 4.4, 6, 12, DARK)
    cyl(p, 8, 8, 4.2, 12, 12, "brass", 3.2)
    lit = charges > 0                                                                              # the top: a dome that glows with charge
    cyl(p, 8, 8, 3.2, 12, 13, "halo_on" if lit else "halo_off")
    cyl(p, 8, 8, 2.6, 14, 14, "core_on" if lit else "core_off")
    cyl(p, 8, 8, 1.6, 15, 15, "core_on" if lit else "core_off")
    for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):                                              # four posts
        p.fill(x, 6, z, x + 1, 12, z + 1, "brass").fill(x, 9, z, x + 1, 9, z + 1, DARK).fill(x, 13, z, x + 1, 13, z + 1, "iron")
    return p


def only(part, name, roles):
    """The voxels of a part that have one of these roles, as a part of their own."""
    out = Part(name)
    out.cubes = {k: r for k, r in part.cubes.items() if r in roles}
    return out


def lit_model(part):
    """A block model whose lit textures are drawn at full brightness and unshaded, as the Range Target's rings are."""
    data, n = block_model(part, False)
    lit = {f"#part_{r}" for r in WARDEN_LIT}
    for element in data["elements"]:
        if element["faces"]["north"]["texture"] in lit:
            element["shade"] = False
            element["forge_data"] = {"block_light": 15, "sky_light": 15}
    return data, n


def warden_models(models, states, item_models):
    """The Warden's block is drawn from pieces chosen by its state (charges 0 to 8, rings 0 to 3): the body always; the top lit
    or dark; lamp n lit when it holds at least n charges; seat n lit when at least n rings count. The item is the block whole,
    charged and with its three rings, so the icon shows what it is."""
    lights = {"lamp_on", "lamp_off", "seat", "ring_1", "ring_2", "ring_3", "core_on", "core_off", "halo_on", "halo_off"}
    dark, full = warden(0, 0), warden(WARDEN_CHARGES, WARDEN_RINGS)
    body = Part("faraday_warden")
    body.cubes = {k: r for k, r in dark.cubes.items() if r not in lights}
    data, n = block_model(body, False)
    data["parent"] = "minecraft:block/block"
    (models / "faraday_warden.json").write_text(json.dumps(data, indent=2) + "\n")
    multipart = [{"apply": {"model": "bsp_weapons:block/faraday_warden"}}]
    count = 1

    def piece(name, part, when):
        nonlocal count
        d, _ = lit_model(part)
        (models / f"{name}.json").write_text(json.dumps(d, indent=2) + "\n")
        multipart.append({"when": when, "apply": {"model": f"bsp_weapons:block/{name}"}})
        count += 1

    some = "|".join(str(c) for c in range(1, WARDEN_CHARGES + 1))
    piece("faraday_warden_top_on", only(full, "top", {"core_on", "halo_on"}), {"charges": some})
    piece("faraday_warden_top_off", only(dark, "top", {"core_off", "halo_off"}), {"charges": "0"})
    for i in range(1, WARDEN_CHARGES + 1):
        on, off = warden(i, 0), warden(i - 1, 0)
        lamp = {k for k in on.cubes if on.cubes[k] != off.cubes[k] and on.cubes[k] == "lamp_on"}  # the lamp alone: the first charge also lights the top, which is a piece of its own
        lit_part, unlit_part = Part("lamp"), Part("lamp")
        lit_part.cubes = {k: on.cubes[k] for k in lamp}
        unlit_part.cubes = {k: off.cubes[k] for k in lamp}
        piece(f"faraday_warden_lamp_{i}_on", lit_part, {"charges": "|".join(str(c) for c in range(i, WARDEN_CHARGES + 1))})
        piece(f"faraday_warden_lamp_{i}_off", unlit_part, {"charges": "|".join(str(c) for c in range(0, i))})
    for i in range(1, WARDEN_RINGS + 1):
        on, off = warden(0, i), warden(0, i - 1)
        seat = {k for k in on.cubes if on.cubes[k] != off.cubes[k]}
        lit_part, unlit_part = Part("seat"), Part("seat")
        lit_part.cubes = {k: on.cubes[k] for k in seat}
        unlit_part.cubes = {k: off.cubes[k] for k in seat}
        piece(f"faraday_warden_ring_{i}_on", lit_part, {"rings": "|".join(str(c) for c in range(i, WARDEN_RINGS + 1))})
        piece(f"faraday_warden_ring_{i}_off", unlit_part, {"rings": "|".join(str(c) for c in range(0, i))})
    (states / "faraday_warden.json").write_text(json.dumps({"multipart": multipart}, indent=2) + "\n")
    whole, nw = lit_model(full)
    whole["parent"] = "minecraft:block/block"
    (models / "faraday_warden_whole.json").write_text(json.dumps(whole, indent=2) + "\n")
    (item_models / "faraday_warden.json").write_text(json.dumps({"parent": "bsp_weapons:block/faraday_warden_whole"}, indent=2) + "\n")
    print(f"faraday_warden: {len(full.cubes)} voxels -> {n} cubes in the body, {nw} whole; {count} models, blockstate 1, item model 1")


def gui_transform(part, fill=15.0, round_y=225):
    """The item model's gui transform (D124): the machine seen as every block item is (30 degrees down, 225 degrees round),
    scaled so its projection fills `fill` of the slot's 16 px and moved so the projection's centre sits on the slot's. The game
    scales, then turns (X then Y, as its rotationXYZ does), then moves by the translation, then the slot flips y; so the
    translation is minus the turned, scaled offset of the model's centre from (8, 8, 8), and the flip changes no extent."""
    import math
    xs = [k[0] for k in part.cubes] + [k[0] + 1 for k in part.cubes]
    ys = [k[1] for k in part.cubes] + [k[1] + 1 for k in part.cubes]
    zs = [k[2] for k in part.cubes] + [k[2] + 1 for k in part.cubes]
    ax, ay = math.radians(30), math.radians(round_y)

    def turn(v):
        x, y, z = v
        x, z = x * math.cos(ay) + z * math.sin(ay), -x * math.sin(ay) + z * math.cos(ay)   # round Y
        y, z = y * math.cos(ax) - z * math.sin(ax), y * math.sin(ax) + z * math.cos(ax)    # then down about X
        return x, y, z

    corners = [turn((x - 8, y - 8, z - 8)) for x in (min(xs), max(xs)) for y in (min(ys), max(ys)) for z in (min(zs), max(zs))]
    w = max(c[0] for c in corners) - min(c[0] for c in corners)
    h = max(c[1] for c in corners) - min(c[1] for c in corners)
    scale = round(fill / max(w, h), 3)
    centre = turn(((min(xs) + max(xs)) / 2 - 8, (min(ys) + max(ys)) / 2 - 8, (min(zs) + max(zs)) / 2 - 8))
    return {"rotation": [30, round_y, 0], "translation": [round(-centre[0] * scale, 2), round(-centre[1] * scale, 2), 0], "scale": [scale, scale, scale]}


def turret_assembler(models, states, item_models, turns):
    """The Turret Assembler's blockstates and its item (D742). Its two shapes are OBJ files that tools/gen_turret_models.js writes: the
    fixed frame, which the block is, and the machine with its arms at rest, which its item shows. Neither is made of voxels."""
    (states / "turret_assembler.json").write_text(json.dumps({"variants": {f"facing={facing}": ({"model": "bsp_weapons:block/turret_assembler", "y": y} if y else {"model": "bsp_weapons:block/turret_assembler"})
                                                                          for facing, y in turns.items()}}, indent=2) + "\n")
    (models / "turret_assembler_part.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_turret_coal"}, "elements": []}, indent=2) + "\n")
    (states / "turret_assembler_part.json").write_text(json.dumps({"variants": {"": {"model": "bsp_weapons:block/turret_assembler_part"}}}, indent=2) + "\n")

    class Whole:  # the machine's corners, for the slot's fit: two blocks wide and deep, a little under two high
        cubes = {(x, y, z): 0 for x in (0, 31) for y in (0, 30) for z in (-16, 15)}

    def held(turn, size, up, left=False):  # the machine about its own middle, which is a block to the side of the model's; the game mirrors a left hand's turn and shift itself
        import math
        a, b = math.radians(-turn[1] if left else turn[1]), math.radians(turn[0])
        x, y, z = 8, 7.5, -8
        x, z = x * math.cos(a) + z * math.sin(a), -x * math.sin(a) + z * math.cos(a)
        y, z = y * math.cos(b) - z * math.sin(b), y * math.sin(b) + z * math.cos(b)
        return {"rotation": turn, "translation": [round((x if left else -x) * size, 2), round(up - y * size, 2), round(-z * size, 2)], "scale": [size] * 3}

    (item_models / "turret_assembler.json").write_text(json.dumps({
        "parent": "bsp_weapons:block/turret_assembler_parked", "gui_light": "side",
        "display": {
            "gui": gui_transform(Whole, 15.0, 45),  # its console is on the south side
            "ground": held([0, 0, 0], 0.14, 2), "fixed": held([0, 180, 0], 0.32, 0),
            "thirdperson_righthand": held([75, 45, 0], 0.19, 2.5), "thirdperson_lefthand": held([75, 45, 0], 0.19, 2.5, True),
            "firstperson_righthand": held([0, 45, 0], 0.2, 0), "firstperson_lefthand": held([0, 45, 0], 0.2, 0, True),
        },
    }, indent=2) + "\n")
    # the finished turret (D792): its own head and barrels as built, drawn by code about its middle (client/TurretItemRenderer)
    def head(turn, size, up=0, ahead=0):
        return {"rotation": turn, "translation": [0, up, ahead], "scale": [size] * 3}
    (item_models / "anti_personnel_turret.json").write_text(json.dumps({"parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_turret_slate"}, "display": {
        "gui": head([24, -80, 0], 0.53), "ground": head([0, 0, 0], 0.4, 3), "fixed": head([0, 100, 0], 0.55),
        "thirdperson_righthand": head([75, 180, 0], 0.4, 3, 1), "thirdperson_lefthand": head([75, 180, 0], 0.4, 3, 1),
        "firstperson_righthand": head([0, 170, 0], 0.45, 3), "firstperson_lefthand": head([0, 190, 0], 0.45, 3)}}, indent=2) + "\n")
    # a Siege turret (D915): folded, with its foot, drawn by the same code
    (item_models / "siege_turret.json").write_text(json.dumps({"parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_turret_slate"}, "display": {
        "gui": head([26, -52, 0], 0.5), "ground": head([0, 0, 0], 0.5, 4), "fixed": head([0, 100, 0], 0.55),
        "thirdperson_righthand": head([75, 180, 0], 0.42, 3, 1), "thirdperson_lefthand": head([75, 180, 0], 0.42, 3, 1),
        "firstperson_righthand": head([0, 160, 0], 0.24, 3), "firstperson_lefthand": head([0, 200, 0], 0.24, 3)}}, indent=2) + "\n")
    print("turret_assembler: blockstates 2; item models 3")


def component_factory(models, states, item_models, turns):
    """The Component Factory (D826), whose shapes are OBJ files tools/gen_turret_models.js writes. The ground's own mesh shows its
    cabinet, its shutter or its second room, its cells and its lights, each light by a picture that pulses or blinks by itself."""
    import math
    light_texture("factory_work", lambda f: [dim(BLUE, 0.7 + 0.3 * math.sin(f / 10 * 2 * math.pi))] * 16, 10, 4)
    light_texture("factory_wait", lambda f: [dim(0xE08A3C, 0.35 if f else 1)] * 16, 2, 12)
    light_texture("factory_off", lambda f: [UNLIT] * 16, 1, 1)
    (ASSETS / "textures/block/factory_glass.png").write_bytes(png(16, 16, [[v for _ in range(16) for v in (0x9F, 0xD8, 0xEC, 26)] for _ in range(16)]))

    def shape(name, piece, lamp=None, layer="solid"):
        file = "component_factory" + (f"_{piece}" if piece else "")
        textures = {"particle": "bsp_weapons:item/part_turret_coal", **({"lamp": f"bsp_weapons:{lamp}"} if lamp else {})}
        (models / f"component_factory{'_' + name if name else ''}.json").write_text(json.dumps({"loader": "forge:obj", "model": f"bsp_weapons:models/block/{file}.obj", "render_type": f"minecraft:{layer}",
            "automatic_culling": False, "shade_quads": True, "ambientocclusion": False, "textures": textures}, indent=2) + "\n")

    when = [("", {}), ("glass_1", {}), ("second", {"second": "true"}), ("glass_2", {"second": "true"}), ("shut", {"second": "false"})]
    for piece in ("", "second", "shut"):
        shape(piece, piece)
    for n in (1, 2):
        shape(f"glass_{n}", f"glass_{n}", "block/factory_glass", "translucent")
        shape(f"cell_{n}", f"cell_{n}")
        shape(f"cell_{n}_none", f"cell_{n}_none")
        when += [(f"cell_{n}", {f"cell_{n}": "true"}), (f"cell_{n}_none", {f"cell_{n}": "false"})]
        for lamp in ("off", "work"):  # a cell glows while the machine has power
            shape(f"cell_{n}_{lamp}", f"cell_{n}_light", f"block/factory_{lamp}")
            when.append((f"cell_{n}_{lamp}", {f"cell_{n}": "true", "line_1": "off" if lamp == "off" else "wait|work"}))
    for piece, also in (("line_1", {}), ("line_2", {}), ("room_2", {"second": "true"})):
        for lamp in ("off", "wait", "work"):
            shape(f"{piece}_{lamp}", piece, f"block/factory_{lamp}")
            when.append((f"{piece}_{lamp}", {"line_1" if piece == "line_1" else "line_2": lamp, **also}))
    shape("parked", "parked", "item/part_turret_cell")
    multipart = [{"when": {"facing": facing, **also}, "apply": {"model": f"bsp_weapons:block/component_factory{'_' + name if name else ''}", **({"y": y} if y else {})}} for facing, y in turns.items() for name, also in when]
    (states / "component_factory.json").write_text(json.dumps({"multipart": multipart}, indent=2) + "\n")
    (models / "component_factory_part.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_turret_coal"}, "elements": []}, indent=2) + "\n")
    (states / "component_factory_part.json").write_text(json.dumps({"variants": {"": {"model": "bsp_weapons:block/component_factory_part"}}}, indent=2) + "\n")

    class Whole:
        cubes = {(x, y, z): 0 for x in (0, 31) for y in (0, 31) for z in (0, 15)}

    def held(turn, size, up, left=False):  # about the machine's own middle, a block to the side of the model's
        a, b = math.radians(-turn[1] if left else turn[1]), math.radians(turn[0])
        x, y, z = 8, 8, 0
        x, z = x * math.cos(a) + z * math.sin(a), -x * math.sin(a) + z * math.cos(a)
        y, z = y * math.cos(b) - z * math.sin(b), y * math.sin(b) + z * math.cos(b)
        return {"rotation": turn, "translation": [round((x if left else -x) * size, 2), round(up - y * size, 2), round(-z * size, 2)], "scale": [size] * 3}

    (item_models / "component_factory.json").write_text(json.dumps({
        "parent": "bsp_weapons:block/component_factory_parked", "gui_light": "side",
        "display": {
            "gui": gui_transform(Whole, 15.0, 35), "ground": held([0, 0, 0], 0.14, 2), "fixed": held([0, 180, 0], 0.32, 0),
            "thirdperson_righthand": held([75, 45, 0], 0.19, 2.5), "thirdperson_lefthand": held([75, 45, 0], 0.19, 2.5, True),
            "firstperson_righthand": held([0, 45, 0], 0.2, 0), "firstperson_lefthand": held([0, 45, 0], 0.2, 0, True),
        },
    }, indent=2) + "\n")
    print(f"component_factory: blockstates 2, {len(when)} pieces; item models 1")


def hub_pictures():
    """The Hub's three screens: a sweep over the base in the middle, its turrets' charge on the left and their list on the right; blue, orange with red while a turret fights, or dark."""
    import math
    size, red, back = 64, 0xE0503C, 0x0D1417
    def picture(kind, f, n, col, fight):
        px = [[back] * size for _ in range(size)]
        def fill(x, y, w, h, c):
            for j in range(max(0, round(y)), min(size, round(y + h))):
                for i in range(max(0, round(x)), min(size, round(x + w))):
                    px[j][i] = c
        if kind == "mid":
            turn, mid, far = f / n * 2 * math.pi, 32, 28
            for y in range(size):
                for x in range(size):
                    dx, dy = x + .5 - mid, y + .5 - mid
                    r = math.hypot(dx, dy)
                    if any(abs(r - far * q) < .7 for q in (1, .62, .28)):
                        px[y][x] = dim(col, .45)
                    behind = (turn - math.atan2(dy, dx)) % (2 * math.pi)  # the sweep, and what it leaves behind it
                    if r < far and behind < .9:
                        px[y][x] = dim(col, 1 if behind * r < 1.4 else max(.12, .5 - behind * .45))
            for i in range(7):
                fill(mid + math.cos(i * .9) * far * .5 - 1.5, mid + math.sin(i * .9) * far * .5 - 1.5, 3, 3, BLUE)
            for i in range(3 if fight else 0):
                a = i * 1.1 + .3 * math.sin(turn)
                fill(mid + math.cos(a) * far * .84 - 2, mid + math.sin(a) * far * .84 - 2, 4, 4, red)
        elif kind == "left":
            for i in range(8):
                v = .5 + .35 * abs(math.sin(i * 2.3)) + .05 * math.sin(f / n * 2 * math.pi + i)
                fill(4 + i * 7, 7, 5, 50, dim(col, .25))
                fill(4 + i * 7, 7 + 50 * (1 - v), 5, 50 * v, red if fight and i == 5 else col)
        else:
            for i in range(8):
                c = red if fight and i == 5 and f % 2 else col
                fill(4, 6 + i * 7, 4, 4, c)
                fill(12, 7 + i * 7, 22 + i * 17 % 28, 2, dim(c, .75))
        return px
    d = ASSETS / "textures/block"
    for kind, frames, ticks in (("mid", 24, 3), ("left", 8, 5), ("right", 2, 10)):
        for light, col in (("watch", BLUE), ("shoot", ORANGE)):
            rows = [[v for c in row for v in (c >> 16 & 255, c >> 8 & 255, c & 255, 255)] for f in range(frames) for row in picture(kind, f, frames, col, light == "shoot")]
            (d / f"hub_{kind}_{light}.png").write_bytes(png(size, size * frames, rows))
            (d / f"hub_{kind}_{light}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": ticks}}, indent=2) + "\n")


def turret_hub(models, states, item_models, turns):
    """The Turret Controller Hub (D807, D811), whose shapes are OBJ files tools/gen_turret_models.js writes. The ground's own mesh shows
    all of it that stands still: the console, each hollow with its upgrade or without, its lights and its three screens. Its levers,
    the keys that go down, the mast's rings and the dishes are drawn by its renderer."""
    import math
    pulse = lambda c, n, low: lambda f: [dim(c, low + (1 - low) * (.5 + .5 * math.sin(f / n * 2 * math.pi)))] * 16
    light_texture("hub_watch", pulse(BLUE, 12, .55), 12, 4)
    light_texture("hub_shoot", pulse(ORANGE, 8, .4), 8, 1)
    light_texture("hub_volley", pulse(ORANGE, 12, .6), 12, 4)
    light_texture("hub_off", lambda f: [UNLIT] * 16, 1, 1)
    light_texture("hub_screen_off", lambda f: [0x08090A] * 16, 1, 1)
    hub_pictures()

    def shape(name, piece, lamp=None):
        textures = {"particle": "bsp_weapons:item/part_turret_coal", **({"lamp": f"bsp_weapons:block/{lamp}"} if lamp else {})}
        (models / f"turret_hub{'_' + name if name else ''}.json").write_text(json.dumps({"loader": "forge:obj", "model": f"bsp_weapons:models/block/turret_hub{'_' + piece if piece else ''}.obj", "render_type": "minecraft:solid",
            "automatic_culling": False, "shade_quads": True, "ambientocclusion": False, "textures": textures}, indent=2) + "\n")

    when = [("", {})]
    shape("", "")
    for light in ("off", "watch", "shoot"):
        shape(f"lamps_{light}", "lamps", f"hub_{light}")
        when.append((f"lamps_{light}", {"light": light}))
        for screen in ("left", "mid", "right"):
            shape(f"{screen}_{light}", f"screen_{screen}", "hub_screen_off" if light == "off" else f"hub_{screen}_{light}")
            when.append((f"{screen}_{light}", {"light": light}))
    for up in ("wireless", "radius_1", "radius_2", "volley"):
        shape(up, up)
        shape(f"{up}_none", f"{up}_none")
        when += [(up, {up: "true"}), (f"{up}_none", {up: "false"})]
        if up.startswith("radius"):
            continue  # a dish swings, its light with it: drawn by the Hub's renderer
        for lit in ("off", "on"):  # a fitted upgrade glows while the Hub works
            shape(f"{up}_{lit}", f"{up}_light", "hub_off" if lit == "off" else "hub_volley" if up == "volley" else "hub_watch")
            when.append((f"{up}_{lit}", {up: "true", "light": "off" if lit == "off" else "watch|shoot"}))
    multipart = [{"when": {"facing": facing, **also}, "apply": {"model": f"bsp_weapons:block/turret_hub{'_' + name if name else ''}", **({"y": y} if y else {})}} for facing, y in turns.items() for name, also in when]
    (states / "turret_hub.json").write_text(json.dumps({"multipart": multipart}, indent=2) + "\n")
    (models / "turret_hub_part.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_turret_coal"}, "elements": []}, indent=2) + "\n")
    (states / "turret_hub_part.json").write_text(json.dumps({"variants": {"": {"model": "bsp_weapons:block/turret_hub_part"}}}, indent=2) + "\n")
    shape("item", "item")

    def held(turn, size, up):
        return {"rotation": turn, "translation": [0, up, 0], "scale": [size] * 3}

    (item_models / "turret_hub.json").write_text(json.dumps({
        "loader": "forge:composite", "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_turret_coal"},
        "children": {name: {"parent": f"bsp_weapons:block/turret_hub_{name}"} for name in ("item", "lamps_watch", "left_watch", "mid_watch", "right_watch")},
        "display": {
            "gui": held([24, 28, 0], .33, -.6), "ground": held([0, 0, 0], .14, 2), "fixed": held([0, 180, 0], .32, 0),
            "thirdperson_righthand": held([75, 45, 0], .19, 2.5), "thirdperson_lefthand": held([75, 45, 0], .19, 2.5),
            "firstperson_righthand": held([0, 45, 0], .2, 2), "firstperson_lefthand": held([0, 45, 0], .2, 2),
        },
    }, indent=2) + "\n")
    print(f"turret_hub: blockstates 2, {len(when)} pieces; item models 1")


def turret_base(models, states, item_models):
    """The turret's base and the unseen upper half of the turret on it (D700, D720). The base's shapes are OBJ files that
    tools/gen_turret_models.js writes, one for each quarter turn of its front; here each way it can stand picks its shape and the
    game's own turn of it. TurretMount says the same of the turret, and a test holds the two together."""
    faces = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
    lay = {"up": (0, 0), "down": (180, 0), "north": (90, 0), "south": (90, 180), "west": (90, 270), "east": (90, 90)}

    def rx(v, q):  # a blockstate's own turns, clockwise, a quarter at a time
        for _ in range(q // 90): v = (v[0], v[2], -v[1])
        return v

    def ry(v, q):
        for _ in range(q // 90): v = (-v[2], v[1], v[0])
        return v

    def clockwise(v, axis):  # as Direction.getClockWise(axis)
        order = {"x": ["up", "north", "down", "south"], "y": ["north", "east", "south", "west"], "z": ["up", "east", "down", "west"]}[axis]
        name = next(n for n in order if faces[n] == v)
        return faces[order[(order.index(name) + 1) % 4]]

    variants = {}
    for facing, up in faces.items():
        x, y = lay[facing]
        assert ry(rx((0, 1, 0), x), y) == up, facing
        axis, front = "xyz"[[abs(c) for c in up].index(1)], faces["south" if up[1] else "down"]
        for turn in range(4):
            shape = next(t for t in range(4) if ry(rx([(0, 0, 1), (1, 0, 0), (0, 0, -1), (-1, 0, 0)][t], x), y) == front)
            for light in ("false", "true"):
                v = {"model": f"bsp_weapons:block/turret_base_{'mantis' if light == 'true' else 'yoke'}_{shape}"}
                if x: v["x"] = x
                if y: v["y"] = y
                variants[f"facing={facing},light={light},turn={turn}"] = v
            front = clockwise(front, axis)
    (states / "turret_base.json").write_text(json.dumps({"variants": variants}, indent=2) + "\n")
    (models / "turret_body.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_turret_coal"}, "elements": []}, indent=2) + "\n")
    (states / "turret_body.json").write_text(json.dumps({"variants": {"": {"model": "bsp_weapons:block/turret_body"}}}, indent=2) + "\n")

    class Base:
        cubes = {(x, y, z): 0 for x in (0, 15) for y in (0, 8) for z in (0, 15)}

    (item_models / "turret_base.json").write_text(json.dumps({
        "parent": "bsp_weapons:block/turret_base_yoke_0", "gui_light": "side",
        "display": {
            "gui": gui_transform(Base, 15.0, 45),
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.3] * 3}, "fixed": {"rotation": [0, 180, 0], "translation": [0, 2, 0], "scale": [0.55] * 3},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.38] * 3},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.4] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 2, 0], "scale": [0.4] * 3},
        },
    }, indent=2) + "\n")
    print("turret_base: blockstates 2, 48 ways to stand; item models 1")


# ---- the turret's AI block and its cable (D762, D768, D769), box for box as tools/preview/turret_ai_refined.html draws them --------
INK, COAL, SLATE, ASH, STEEL, TGOLD, PALE, PIPE, VOID = (f"part_turret_{n}" for n in ("ink", "coal", "slate", "ash", "steel", "gold", "pale", "pipe", "void"))
STRIPS = 5  # an AI block's strips of light, each with three rows of its texture
BLUE, ORANGE, UNLIT, AMBER = 0x9FD8EC, 0xFF8A3D, 0x1B2226, 0xD0A652


def boxed(boxes, turn=0):
    """Elements of (width, height, depth, texture, x, y, z[, row, rows]) about the block's middle line, y from its floor, turned
    ``turn`` quarters about it. A box with a row is a light: it shows those rows of its texture and glows in the dark."""
    out = []
    for w, h, d, tex, x, y, z, *light in boxes:
        for _ in range(turn % 4):
            w, d, x, z = d, w, z, -x
        lo, hi = (x - w / 2 + 8, y - h / 2, z - d / 2 + 8), (x + w / 2 + 8, y + h / 2, z + d / 2 + 8)
        faces = {}
        for face in ("north", "south", "east", "west", "up", "down"):
            if light:
                uv = [0, light[0], 16, light[0] + light[1]]
            else:
                a, b = {"n": ((lo[0], hi[0]), (lo[1], hi[1])), "e": ((lo[2], hi[2]), (lo[1], hi[1])), "u": ((lo[0], hi[0]), (lo[2], hi[2]))}[{"north": "n", "south": "n", "east": "e", "west": "e"}.get(face, "u")]
                (u0, u1), (v0, v1) = [(max(0.0, min(16.0, p)), max(0.0, min(16.0, q))) for p, q in (a, b)]
                if u1 <= u0: u0, u1 = 0, 1
                if v1 <= v0: v0, v1 = 0, 1
                uv = [u0, 16 - v1, u1, 16 - v0]
            faces[face] = {"uv": [round(c, 3) for c in uv], "texture": f"#{tex}"}
        e = {"from": [round(c, 3) for c in lo], "to": [round(c, 3) for c in hi], "faces": faces}
        if light:
            e["shade"] = False
            e["forge_data"] = {"block_light": 15, "sky_light": 15}
        out.append(e)
    return out


def boxed_model(elements, lights=None, extra=None):
    used = sorted({f["texture"][1:] for e in elements for f in e["faces"].values()})
    textures = {t: (lights if t == "light" else f"bsp_weapons:item/{t}") for t in used}
    textures["particle"] = f"bsp_weapons:item/{COAL}"
    return {"credit": "BSP-Weapons, tools/gen_block_models.py", "render_type": "minecraft:solid", "ambientocclusion": False, "textures": textures, "elements": elements, **(extra or {})}


def hidden_bases(models, states, item_models):
    """The hidden turret bases (D863, D874). A placed one is drawn by client/HiddenBaseModel, which cuts each space's share out of the
    pictures made here of a whole side, its doors and its back, 32 pixels a block; its item is an OBJ of tools/gen_turret_models.js."""
    import math
    grain = lambda x, y: (math.sin(x * 12.9898 + y * 78.233) * 43758.5453) % 1.0
    skin, slate, coal, ink, gold = 0x3E4145, 0x3A3F45, 0x24272B, 0x121416, 0xB08A3E
    d = ASSETS / "textures/block"

    def picture(name, side, colour, high=None):
        rows = []
        for y in range(high or side):
            row = []
            for x in range(side):
                c, k = colour(x, y)
                c = dim(c, k * (0.9 + 0.16 * grain(x, y)))
                row += [c >> 16 & 255, c >> 8 & 255, c & 255, 255]
            rows.append(row)
        (d / f"{name}.png").write_bytes(png(side, high or side, rows))

    def raised(x, y, lo, hi, colour, deep=1):
        """A plate standing out of its ground from lo to hi, lit from above, or None beside it."""
        if not (lo <= x < hi and lo <= y < hi):
            return None
        return colour, 1.45 if y < lo + deep else 0.55 if y >= hi - deep else 1.2 if x < lo + deep else 0.75 if x >= hi - deep else 1.0

    def panels(side, edges):
        def colour(x, y):
            if edges and (x < 2 or x >= side - 2):
                return gold, 1.15 if x in (0, side - 1) else 0.8
            if edges and y < 2 or not edges and min(x, y, side - 1 - x, side - 1 - y) < 2:
                return coal, 1.3 if y == 0 else 0.8
            u, v = x % 32, y % 32
            if (u in (5, 26)) and (v in (5, 26)):
                return gold, 1.0
            return raised(u, v, 8, 24, coal) or raised(u, v, 3, 29, slate) or (skin, 0.7 if u in (0, 31) or v in (0, 31) else 1.0)
        return colour

    def doors(side, opening):
        mid, o = side / 2, opening * 2
        def colour(x, y):
            px, py = x + 0.5 - mid, y + 0.5 - mid
            ax, ay = abs(px), abs(py)
            far = max(ax, ay)
            if far > mid - 1.0:
                return gold, 0.95
            if far > o:  # the rim, with a bolt in each corner and beside each door
                if far < o + 1:
                    return ink, 0.9
                at = mid - (mid - o) / 2
                if abs(ax - at) < 1.1 and abs(ay - at) < 1.1:
                    return gold, 1.0
                return skin, 1.25 if far > mid - 2 else 0.95
            if ax < 1:  # where the two doors meet
                return ink, 0.7
            if ax < 2 or ax > o - 1 or ay > o - 1:
                return gold, 1.1 if ax < 2 else 0.85
            half = o / 2
            if abs(ax - half) < 1:  # each door is in two pieces
                return ink, 1.3
            u, w = ax % half, half
            if 4 <= u < w - 3 and ay < o - 4:
                return coal, 1.4 if u < 5 else 0.7 if u >= w - 4 else 1.0
            return slate, 1.05
        return colour

    def leaves(side, opening):
        """Four pointed leaves that meet in the middle, each in three sections (D930), as tools/preview/siege_base_refined.html has them."""
        rim = doors(side, opening)
        mid, o = side / 2, opening * 2
        def colour(x, y):
            px, py = abs(x + 0.5 - mid), abs(y + 0.5 - mid)
            far, near = max(px, py), min(px, py)
            if far > o:
                return rim(x, y)
            cut = far - near  # how far from the line where two leaves meet
            if cut < 1:
                return ink, 0.7
            if cut < 2.5 or far > o - 1:
                return gold, 1.1 if cut < 2.5 else 0.85
            part = o / 3
            u = far % part
            if u < 1 and far > part - 1:  # where one section meets the next
                return ink, 1.3
            if part - 3 <= u < part - 1:
                return gold, 0.9
            if cut > 7 and 5 <= u < part - 6:
                return coal, 1.4 if u < 6 else 0.7 if u >= part - 7 else 1.0
            return slate, 1.05
        return colour

    items = ASSETS / "textures/item"
    rows = []
    for y in range(16):
        row = []
        for x in range(16):
            c = dim(skin, 0.86 + grain(x, y) * 0.2)
            row += [c >> 16 & 255, c >> 8 & 255, c & 255, 255]
        rows.append(row)
    (items / "part_turret_skin.png").write_bytes(png(16, 16, rows))
    for name, blocks, opening, deep in (("small_hidden_base", 2, 12.2, 2), ("large_hidden_base", 3, 18, 3), ("siege_hidden_base", 5, 30, 3)):
        picture(f"{name}_side", blocks * 32, panels(blocks * 32, True), deep * 32)
        picture(f"{name}_back", blocks * 32, panels(blocks * 32, False))
        picture(f"{name}_doors", blocks * 32, (leaves if blocks == 5 else doors)(blocks * 32, opening))
        (models / f"{name}.json").write_text(json.dumps({"loader": "bsp_weapons:hidden_base", "textures": {
            **{k: f"bsp_weapons:block/{name}_{k}" for k in ("side", "doors", "back")}, "particle": f"bsp_weapons:block/{name}_side"}}, indent=2) + "\n")
        (states / f"{name}.json").write_text(json.dumps({"variants": {"": {"model": f"bsp_weapons:block/{name}"}}}, indent=2) + "\n")
        k = 2 / blocks

        def held(turn, size, up):
            return {"rotation": turn, "translation": [0, up, 0], "scale": [round(size * k, 3)] * 3}

        (item_models / f"{name}.json").write_text(json.dumps({
            "loader": "forge:obj", "model": f"bsp_weapons:models/block/{name}_item.obj", "render_type": "minecraft:solid", "automatic_culling": False, "shade_quads": True,
            "gui_light": "side", "textures": {"particle": "bsp_weapons:item/part_turret_coal"},
            "display": {
                "gui": held([37, 32.3, 0], .29, 0), "ground": held([0, 0, 0], .16, 3), "fixed": held([0, 180, 0], .35, 0),
                "thirdperson_righthand": held([75, 45, 0], .2, 2.5), "thirdperson_lefthand": held([75, 45, 0], .2, 2.5),
                "firstperson_righthand": held([0, 45, 0], .22, 2), "firstperson_lefthand": held([0, 225, 0], .22, 2),
            },
        }, indent=2) + "\n")
    print("hidden bases: blockstates 3, pictures 9; item models 3")


def siege_turret(models, states):
    """A Siege turret's foot (D915), one of three by its chassis: OBJs of tools/gen_turret_models.js, one for each way it faces. Its other spaces draw nothing."""
    nothing = "bsp_weapons:block/siege_turret_space"
    (models / "siege_turret_space.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_turret_coal"}, "elements": []}, indent=2) + "\n")
    multipart = []
    for look in ("dreadnought", "breech", "trident"):
        for t, facing in enumerate(("south", "east", "north", "west")):
            (models / f"siege_{look}_{t}.json").write_text(json.dumps({"loader": "forge:obj", "model": f"bsp_weapons:models/block/siege_{look}_{t}.obj", "render_type": "minecraft:solid", "automatic_culling": False,
                "shade_quads": True, "ambientocclusion": False, "textures": {"particle": "bsp_weapons:item/part_turret_coal"}}, indent=2) + "\n")
            multipart.append({"when": {"part": "0", "look": look, "facing": facing}, "apply": {"model": f"bsp_weapons:block/siege_{look}_{t}"}})
    multipart.append({"when": {"part": "|".join(str(p) for p in range(1, 18))}, "apply": {"model": nothing}})
    (states / "siege_turret.json").write_text(json.dumps({"multipart": multipart}, indent=2) + "\n")
    print("siege turret: blockstate 1, models 13")


def light_texture(name, rows_of, frames, ticks):
    """A strip of 16 x 16 pictures one under another, each row one colour: rows_of(frame) gives the sixteen."""
    d = ASSETS / "textures/block"
    d.mkdir(parents=True, exist_ok=True)
    rows = []
    for f in range(frames):
        for c in rows_of(f):
            rows.append([v for _ in range(16) for v in (c >> 16 & 255, c >> 8 & 255, c & 255, 255)])
    (d / f"{name}.png").write_bytes(png(16, 16 * frames, rows))
    meta = d / f"{name}.png.mcmeta"
    if frames > 1:
        meta.write_text(json.dumps({"animation": {"frametime": ticks}}, indent=2) + "\n")
    elif meta.exists():
        meta.unlink()


def dim(colour, k):
    return sum(max(0, min(255, round((colour >> s & 255) * k))) << s for s in (16, 8, 0))


def alarms(models, states, item_models):
    """The two alarms (D891, D895). Their shapes are OBJs of tools/gen_turret_models.js; what moves is drawn by client/AlarmRenderer. The
    Fold-out Alarm's sides and back are pictures made here: they are seen only where nothing is beside it. Each stands on a floor; the state turns it."""
    write = lambda name, data: (models / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n")
    turned = {"up": {}, "down": {"x": 180}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "west": {"x": 90, "y": 270}, "east": {"x": 90, "y": 90}}
    lamps = ("off", "watch", "sound", "silent")
    slate, coal, ink, gold, steel = 0x3A3F45, 0x24272B, 0x121416, 0xB08A3E, 0x7C848B

    def picture(name, colour):
        (ASSETS / f"textures/block/{name}.png").write_bytes(png(32, 32, [[v for x in range(32) for c, k in [colour(x, y)] for v in (min(255, int((c >> 16 & 255) * k)), min(255, int((c >> 8 & 255) * k)), min(255, int((c & 255) * k)), 255)] for y in range(32)]))

    def flank(x, y):  # a plate held by four bolts, three slots in it, gold along its foot
        if y >= 30:
            return gold, 1.1 if y == 30 else .7
        if min(abs(x - 6), abs(x - 25)) < 1 and min(abs(y - 7), abs(y - 24)) < 1:
            return steel, 1.0
        if 5 <= x < 27 and 5 <= y < 27:
            return (ink, 1.0) if 10 <= x < 22 and y in (11, 12, 15, 16, 19, 20) else (coal, 1.4 if y == 5 or x == 5 else .8 if y == 26 or x == 26 else 1.1)
        return slate, .7 if x in (0, 31) or y == 0 else 1.0

    picture("fold_out_alarm_side", flank)
    picture("fold_out_alarm_back", lambda x, y: (coal, .8 if min(x, y, 31 - x, 31 - y) < 2 else 1.1) if min(x, y, 31 - x, 31 - y) != 4 else (gold, .8))
    shape = lambda file: {"loader": "forge:obj", "model": f"bsp_weapons:models/block/{file}.obj", "render_type": "minecraft:solid", "automatic_culling": False, "shade_quads": True, "ambientocclusion": False,
        "textures": {"particle": "bsp_weapons:item/part_turret_coal"}}
    write("alarm_beacon", shape("alarm_beacon_body"))
    case = {"render_type": "minecraft:solid", "ambientocclusion": False, "textures": {"side": "bsp_weapons:block/fold_out_alarm_side", "back": "bsp_weapons:block/fold_out_alarm_back", "particle": "bsp_weapons:item/part_turret_coal"},
        "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {d: {"uv": [0, 0, 16, 16], "texture": "#back" if d == "down" else "#side", "cullface": d} for d in ("down", "north", "south", "west", "east")}}]}
    write("fold_out_alarm_shut", {"loader": "forge:composite", "ambientocclusion": False, "textures": {"particle": "bsp_weapons:item/part_turret_coal"}, "children": {"case": case, "front": shape("fold_out_alarm_front")}})
    write("fold_out_alarm", {"loader": "bsp_weapons:disguised", "plain": "bsp_weapons:block/fold_out_alarm_shut", "textures": {"particle": "bsp_weapons:item/part_turret_coal"}})
    (states / "alarm_beacon.json").write_text(json.dumps({"variants": {f"facing={d},light={n}": {"model": "bsp_weapons:block/alarm_beacon", **t} for d, t in turned.items() for n in lamps}}, indent=2) + "\n")
    (states / "fold_out_alarm.json").write_text(json.dumps({"variants": {f"facing={d},light={n},out={o}": {"model": "bsp_weapons:block/fold_out_alarm", **t} for d, t in turned.items() for n in lamps for o in ("false", "true")}}, indent=2) + "\n")
    for name, size, up in (("alarm_beacon", .8, 0), ("fold_out_alarm", .72, -.5)):
        (item_models / f"{name}.json").write_text(json.dumps({**shape(f"{name}_item"), "gui_light": "side", "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, up, 0], "scale": [size] * 3}, "ground": {"translation": [0, 3, 0], "scale": [.3] * 3}, "fixed": {"scale": [.6] * 3},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [.375] * 3}, "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1, 0], "scale": [.28] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 1, 0], "scale": [.28] * 3}}}, indent=2) + "\n")
    print("alarms: blockstates 2; item models 2")


def turret_ai(models, states, item_models):
    import math
    strip = lambda per: [per(min(i // 3, STRIPS - 1)) for i in range(16)]
    # watching, a slow wave runs down the blades; shooting, a quick one; joined to no turret, the middle blade blinks gold
    light_texture("turret_ai_watch", lambda f: strip(lambda i: dim(BLUE, .45 + .55 * max(0, math.sin(2 * math.pi * f / 28 - i * .8)))), 28, 2)
    light_texture("turret_ai_shoot", lambda f: strip(lambda i: dim(ORANGE, .5 + .5 * math.sin(2 * math.pi * f / 10 - i * 1.2))), 10, 1)
    light_texture("turret_ai_off", lambda f: strip(lambda i: UNLIT), 1, 1)
    light_texture("turret_ai_unlinked", lambda f: strip(lambda i: UNLIT if i != 2 else dim(AMBER, 1 if f else .35)), 2, 12)
    # a cable's beads: rows 0 to 3 those of one line, 4 to 7 those of the other, the rest its box's
    beads = lambda colour, turn, f, n: [dim(colour, .22 + .78 * max(0, math.sin(2 * math.pi * f / n - off)) ** 2) for off in [turn] * 4 + [turn * 2.25] * 4 + [0] * 8]
    light_texture("turret_cable_watch", lambda f: beads(BLUE, 1.0, f, 18), 18, 2)
    light_texture("turret_cable_shoot", lambda f: beads(ORANGE, 1.0, f, 14), 14, 1)
    light_texture("turret_cable_off", lambda f: [UNLIT] * 16, 1, 1)

    body = [(16, 2.2, 16, INK, 0, y, 0) for y in (1.1, 14.9)] + [(13, 12, 13, VOID, 0, 8, 0)]
    pillar = lambda a, b: [(2.2, 11.6, 2.2, COAL, a * 6.7, 8, b * 6.7)] + [(2.8, 1.2, 2.8, PALE, a * 6.7, y, b * 6.7) for y in (3.4, 12.6)]
    for a, b in ((-1, -1), (-1, 1), (1, -1)):
        body += pillar(a, b)
    # the fourth corner is a pillar like the others, or the hollow the Wireless Upgrade stands in: a short aerial with three rings and a lit tip
    aerial = [(2.6, 1.6, 2.6, INK, 6.65, 3, 6.65), (2.7, .5, 2.7, TGOLD, 6.65, 4, 6.65), (.7, 7, .7, STEEL, 6.7, 7.6, 6.7), (.35, 9.8, .35, ASH, 5.5, 8.9, 5.5), (2.6, .6, 2.6, STEEL, 6.65, 13.5, 6.65)]
    aerial += [(w, .5, w, PALE, 6.7, y, 6.7) for y, w in ((5.6, 2.4), (7.2, 2.1), (8.8, 1.8))]
    tip = [(1.5, 1.7, 1.5, "light", 6.7, 11.6, 6.7, 6, 2)]
    body += [(14.2, .8, 14.2, SLATE if i % 2 else ASH, 0, 3.1 + i * 1.96, 0) for i in range(6)]
    side = [(15.9, .6, .3, TGOLD, 0, y, 8) for y in (2, 14)] + [(2.2, .7, .3, STEEL, i * 4, 15, 8) for i in (-1, 0, 1)]
    side += [(.9, 1, .6, TGOLD, x, 4.08 + i * 1.96, 6.7) for i in range(STRIPS) for x in (-5, 5)]
    lamps = [(9.6, .62, .5, "light", 0, 4.08 + i * 1.96, 6.5, i * 3, 2) for i in range(STRIPS)]
    port = [(7.4, 7.4, 2, INK, 0, 8, 7.2), (6.2, 6.2, .6, TGOLD, 0, 8, 8.1), (4.8, 4.8, .8, COAL, 0, 8, 8.2)]
    around = lambda boxes: [e for t in range(4) for e in boxed(boxes, t)]
    fixed, lit = boxed(body) + around(side), around(lamps)
    for e in fixed:  # its floor and lid are whole: not drawn against a base or the ground
        for face, edge, i in (("down", 0, 0), ("up", 16, 1)):
            if (e["from"] if i == 0 else e["to"])[1] == edge and e["to"][0] - e["from"][0] == 16:
                e["faces"][face]["cullface"] = face
    write = lambda name, data: (models / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n")
    write("turret_ai", boxed_model(fixed))
    write("turret_ai_port", boxed_model(boxed(port)))
    parts = [{"apply": {"model": "bsp_weapons:block/turret_ai"}}, {"when": {"wireless": "false"}, "apply": {"model": "bsp_weapons:block/turret_ai_corner"}}, {"when": {"wireless": "true"}, "apply": {"model": "bsp_weapons:block/turret_ai_aerial"}}]
    write("turret_ai_corner", boxed_model(boxed(pillar(1, 1))))
    write("turret_ai_aerial", boxed_model(boxed(aerial)))
    for lit_, light in (("on", "watch|shoot|unlinked"), ("off", "off")):
        write(f"turret_ai_aerial_{lit_}", boxed_model(boxed(tip), "bsp_weapons:block/" + ("hub_watch" if lit_ == "on" else "turret_ai_off")))
        parts.append({"when": {"wireless": "true", "light": light}, "apply": {"model": f"bsp_weapons:block/turret_ai_aerial_{lit_}"}})
    for light in ("off", "watch", "shoot", "unlinked"):
        write(f"turret_ai_{light}", boxed_model(lit, f"bsp_weapons:block/turret_ai_{light}"))
        parts.append({"when": {"light": light}, "apply": {"model": f"bsp_weapons:block/turret_ai_{light}"}})
    # a model's own way is south; a blockstate's turns are clockwise from above, and x 90 takes south up
    turns = {"south": {}, "west": {"y": 90}, "north": {"y": 180}, "east": {"y": 270}, "up": {"x": 90}, "down": {"x": 270}}
    for way, turn in turns.items():
        parts.append({"when": {way: "true"}, "apply": {"model": "bsp_weapons:block/turret_ai_port", **turn}})
    (states / "turret_ai.json").write_text(json.dumps({"multipart": parts}, indent=2) + "\n")

    lines = lambda depth, z: [(1.5, 1.5, depth, PIPE if s < 0 else ASH, s, 8, z) for s in (-1.9, 1.9)]
    arm = lines(6.5, 4.75) + [(6.2, 2.6, 1, SLATE, 0, 8, 7.5), (6.6, .6, 1.2, TGOLD, 0, 9.4, 7.4)]
    arm_lit = [(1.9, 1.9, .9, "light", s, 8, 5, 1 if s < 0 else 5, 2) for s in (-1.9, 1.9)]
    joint = [(6.4, 3.6, 6.4, COAL, 0, 8, 0), (4, .5, 4, TGOLD, 0, 9.9, 0)]
    joint_lit = [(2, .5, 2, "light", 0, 10.2, 0, 10, 2)]
    run = lines(3, 0) + [(6.2, 2.6, 1, SLATE, 0, 8, 0), (6.6, .6, 1.2, TGOLD, 0, 9.4, 0)]
    parts = []
    write("turret_cable_run", boxed_model(boxed(run)))
    for way in ("south", "east", "up"):
        parts.append({"when": {"joint": "false", way: "true"}, "apply": {"model": "bsp_weapons:block/turret_cable_run", **turns[way]}})
    for light in ("off", "watch", "shoot"):
        write(f"turret_cable_arm_{light}", boxed_model(boxed(arm + arm_lit), f"bsp_weapons:block/turret_cable_{light}"))
        write(f"turret_cable_joint_{light}", boxed_model(boxed(joint + joint_lit), f"bsp_weapons:block/turret_cable_{light}"))
        parts.append({"when": {"joint": "true", "light": light}, "apply": {"model": f"bsp_weapons:block/turret_cable_joint_{light}"}})
        for way, turn in turns.items():
            parts.append({"when": {way: "true", "light": light}, "apply": {"model": f"bsp_weapons:block/turret_cable_arm_{light}", **turn}})
    (states / "turret_cable.json").write_text(json.dumps({"multipart": parts}, indent=2) + "\n")

    held = lambda size: {"display": {
        "gui": {"rotation": [30, 225, 0], "scale": [size] * 3}, "ground": {"translation": [0, 3, 0], "scale": [size * .4] * 3}, "fixed": {"scale": [size * .8] * 3},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [size * .6] * 3},
        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [size * .64] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [size * .64] * 3}}, "gui_light": "side"}
    (item_models / "turret_ai.json").write_text(json.dumps(boxed_model(fixed + boxed(pillar(1, 1)) + lit, "bsp_weapons:block/turret_ai_watch", held(.6)), indent=2) + "\n")
    whole = boxed(run) + boxed(arm + arm_lit) + boxed(arm + arm_lit, 2)
    (item_models / "turret_cable.json").write_text(json.dumps(boxed_model(whole, "bsp_weapons:block/turret_cable_watch", held(.9)), indent=2) + "\n")
    print(f"turret_ai: {len(fixed) + len(lit)} cubes, turret_cable: {len(run)} to {len(joint) + 1 + 6 * (len(arm) + 2)}; blockstates 2; textures 7; item models 2")


def block_model(part, glass):
    """glass=False: every opaque cube, drawn solid; glass=True: the GLASS cubes alone, drawn translucent."""
    boxes = [b for b in part.boxes() if (b[6] == GLASS) == glass]
    elements, textures = [], {}
    for (x0, y0, z0, x1, y1, z1, role) in boxes:
        tex = ROLE_TEXTURE[role]
        textures[tex] = f"bsp_weapons:item/{tex}"
        faces = {}
        for face in ("north", "south", "east", "west", "up", "down"):
            faces[face] = {"uv": face_uv(face, x0, y0, z0, x1 + 1, y1 + 1, z1 + 1), "texture": f"#{tex}"}
        elements.append({"from": [x0, y0, z0], "to": [x1 + 1, y1 + 1, z1 + 1], "faces": faces})
    textures["particle"] = "bsp_weapons:item/part_gunmetal"
    return {"credit": "BSP-Weapons, tools/gen_block_models.py", "render_type": "minecraft:translucent" if glass else "minecraft:solid", "ambientocclusion": False, "textures": textures, "elements": elements}, len(boxes)


def main():
    models = ASSETS / "models/block"
    states = ASSETS / "blockstates"
    item_models = ASSETS / "models/item"
    for d in (models, states, item_models):
        d.mkdir(parents=True, exist_ok=True)
    m = machine()
    data, n = block_model(m, False)
    glass, ng = block_model(m, True)
    (models / "weapon_assembler_parked.json").write_text(json.dumps(data, indent=2) + "\n")
    bare, _ = block_model(machine(parked=False), False)
    (models / "weapon_assembler.json").write_text(json.dumps(bare, indent=2) + "\n")
    (models / "weapon_assembler_glass.json").write_text(json.dumps(glass, indent=2) + "\n")
    (models / "weapon_assembler_part.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_gunmetal"}, "elements": []}, indent=2) + "\n")
    # the front is the model's south face: south needs no turn, west a quarter, north a half, east three quarters; the glass is a second part
    turns = {"south": 0, "west": 90, "north": 180, "east": 270}
    multipart = []
    for facing, y in turns.items():
        for model in ("weapon_assembler", "weapon_assembler_glass"):
            apply = {"model": f"bsp_weapons:block/{model}"}
            if y:
                apply["y"] = y
            multipart.append({"when": {"facing": facing}, "apply": apply})
    (states / "weapon_assembler.json").write_text(json.dumps({"multipart": multipart}, indent=2) + "\n")
    n += ng
    (states / "weapon_assembler_part.json").write_text(json.dumps({"variants": {"": {"model": "bsp_weapons:block/weapon_assembler_part"}}}, indent=2) + "\n")
    (item_models / "weapon_assembler.json").write_text(json.dumps({
        "parent": "bsp_weapons:block/weapon_assembler_parked",
        "display": {
            "gui": gui_transform(m),
            "ground": {"scale": [0.15, 0.15, 0.15], "translation": [-1, 2, 0]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.3, 0.3, 0.3], "translation": [-3, -2, 0]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
            "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [-2, 0, 0], "scale": [0.25, 0.25, 0.25]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [-2, 0, 0], "scale": [0.25, 0.25, 0.25]},
        },
    }, indent=2) + "\n")
    # the Range Target (D293): one model, its front the south face, a variant a facing (its signal changes nothing seen)
    t = target()
    tdata, nt = block_model(t, False)
    tdata["parent"] = "minecraft:block/block"
    lit = {f"#{ROLE_TEXTURE[TEAL]}", f"#{ROLE_TEXTURE[RED]}"}
    for element in tdata["elements"]:  # the rings and the lens glow whatever the light
        if element["faces"]["north"]["texture"] in lit:
            element["shade"] = False
            element["forge_data"] = {"block_light": 15, "sky_light": 15}
    (models / "range_target.json").write_text(json.dumps(tdata, indent=2) + "\n")
    (states / "range_target.json").write_text(json.dumps({"variants": {f"facing={facing}": ({"model": "bsp_weapons:block/range_target", "y": y} if y else {"model": "bsp_weapons:block/range_target"})
                                                                         for facing, y in turns.items()}}, indent=2) + "\n")
    (item_models / "range_target.json").write_text(json.dumps({"parent": "bsp_weapons:block/range_target"}, indent=2) + "\n")
    print(f"range_target: {len(t.cubes)} voxels -> {nt} cubes; blockstate 1; item model 1")
    warden_models(models, states, item_models)
    print(f"weapon_assembler: {len(m.cubes)} voxels -> {n} cubes; blockstates 2; item model 1")
    turret_assembler(models, states, item_models, turns)
    component_factory(models, states, item_models, turns)
    turret_hub(models, states, item_models, turns)
    turret_base(models, states, item_models)
    turret_ai(models, states, item_models)
    hidden_bases(models, states, item_models)
    siege_turret(models, states)
    alarms(models, states, item_models)
    e = enhancer()
    data, ne = block_model(e, False)
    (models / "weapon_enhancer_parked.json").write_text(json.dumps(data, indent=2) + "\n")
    bare, nbe = block_model(enhancer(parked=False), False)
    (models / "weapon_enhancer.json").write_text(json.dumps(bare, indent=2) + "\n")
    (models / "weapon_enhancer_top.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_gunmetal"}, "elements": []}, indent=2) + "\n")
    variants = {}
    for facing, y in turns.items():
        v = {"model": "bsp_weapons:block/weapon_enhancer"}
        if y:
            v["y"] = y
        variants[f"facing={facing}"] = v
    (states / "weapon_enhancer.json").write_text(json.dumps({"variants": variants}, indent=2) + "\n")
    (states / "weapon_enhancer_top.json").write_text(json.dumps({"variants": {"": {"model": "bsp_weapons:block/weapon_enhancer_top"}}}, indent=2) + "\n")
    (item_models / "weapon_enhancer.json").write_text(json.dumps({
        "parent": "bsp_weapons:block/weapon_enhancer_parked",
        "display": {
            "gui": gui_transform(e),
            "ground": {"scale": [0.15, 0.15, 0.15], "translation": [0, 2, 0]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.28, 0.28, 0.28], "translation": [0, -3, 0]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
            "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -1, 0], "scale": [0.2, 0.2, 0.2]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, -1, 0], "scale": [0.2, 0.2, 0.2]},
        },
    }, indent=2) + "\n")
    print(f"weapon_enhancer: {len(e.cubes)} voxels -> {ne} cubes parked, {nbe} placed; blockstates 2; item model 1")
    f = fabricator()
    data, nf = block_model(f, False)
    (models / "weapon_fabricator_parked.json").write_text(json.dumps(with_reader(data), indent=2) + "\n")
    bare, nb = block_model(fabricator(parked=False), False)
    (models / "weapon_fabricator.json").write_text(json.dumps(with_reader(bare), indent=2) + "\n")
    (models / "weapon_fabricator_console.json").write_text(json.dumps({"textures": {"particle": "bsp_weapons:item/part_gunmetal"}, "elements": []}, indent=2) + "\n")
    variants = {}
    for facing, y in turns.items():
        v = {"model": "bsp_weapons:block/weapon_fabricator"}
        if y:
            v["y"] = y
        variants[f"facing={facing}"] = v
    (states / "weapon_fabricator.json").write_text(json.dumps({"variants": variants}, indent=2) + "\n")
    (states / "weapon_fabricator_console.json").write_text(json.dumps({"variants": {"": {"model": "bsp_weapons:block/weapon_fabricator_console"}}}, indent=2) + "\n")
    (item_models / "weapon_fabricator.json").write_text(json.dumps({
        "parent": "bsp_weapons:block/weapon_fabricator_parked",
        "display": {
            "gui": gui_transform(f),
            "ground": {"scale": [0.15, 0.15, 0.15], "translation": [-1, 2, 0]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.3, 0.3, 0.3], "translation": [-3, 0, 0]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
            "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [-2, 0, 0], "scale": [0.25, 0.25, 0.25]},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [-2, 0, 0], "scale": [0.25, 0.25, 0.25]},
        },
    }, indent=2) + "\n")
    print(f"weapon_fabricator: {len(f.cubes)} voxels -> {nf} cubes parked, {nb} placed; blockstates 2; item model 1")


if __name__ == "__main__":
    main()
