#!/usr/bin/env python3
"""Writes the icons of the mod's two effects (D436, D437): 18 x 18 pixels each, as the game draws an effect in the corner
of the screen and in the inventory.

  python3 tools/gen_effect_icons.py
"""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_weapons/textures/mob_effect"
TEAL, LIT, GOLD, OCHRE, DARK, STEEL, WHITE = "#19D3B0", "#7CFFE6", "#FFD23A", "#C79A1E", "#14181E", "#5B6470", "#D8FFF8"

# each entry: a colour and the rectangles drawn in it, (x, y, width, height), later entries over earlier ones
ICONS = {
    # Disrupted: a teal lightning bolt snapped in two, the halves knocked apart
    "disrupted": [
        (LIT, [(10, 1, 3, 1), (9, 2, 3, 1), (8, 3, 3, 1), (7, 4, 3, 1), (6, 5, 3, 1), (6, 6, 5, 1)]),
        (TEAL, [(9, 7, 2, 1)]),
        (TEAL, [(5, 10, 5, 1), (7, 11, 3, 1), (6, 12, 3, 1), (5, 13, 3, 1), (4, 14, 3, 1), (3, 15, 3, 1), (3, 16, 2, 1)]),
        (GOLD, [(12, 8, 1, 1), (13, 9, 1, 1), (3, 8, 1, 1), (2, 9, 1, 1)]),
    ],
    # Shocked: a gold arc jumping between two contacts
    "shocked": [
        (STEEL, [(1, 7, 3, 4), (14, 7, 3, 4)]),
        (DARK, [(1, 8, 2, 2), (15, 8, 2, 2)]),
        (GOLD, [(4, 9, 1, 1), (5, 8, 1, 1), (6, 7, 1, 1), (7, 8, 1, 1), (8, 9, 1, 1), (9, 10, 1, 1), (10, 11, 1, 1), (11, 10, 1, 1), (12, 9, 1, 1), (13, 8, 1, 1)]),
        (OCHRE, [(5, 9, 1, 1), (6, 8, 1, 1), (9, 11, 1, 1), (10, 10, 1, 1), (12, 8, 1, 1)]),
        (WHITE, [(7, 5, 1, 1), (11, 13, 1, 1), (8, 6, 1, 1)]),
    ],
}


def png(width, height, rgba_rows):
    def chunk(kind, data):
        c = kind + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)
    raw = b"".join(b"\x00" + bytes(row) for row in rgba_rows)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, layers in ICONS.items():
        rows = [[0, 0, 0, 0] * 18 for _ in range(18)]
        for colour, rects in layers:
            rgb = [int(colour[i:i + 2], 16) for i in (1, 3, 5)]
            for (x, y, w, h) in rects:
                for yy in range(y, y + h):
                    for xx in range(x, x + w):
                        rows[yy][xx * 4:xx * 4 + 4] = rgb + [255]
        (OUT / f"{name}.png").write_bytes(png(18, 18, rows))
        print(f"{name}.png: {sum(1 for r in rows for i in range(18) if r[i * 4 + 3])} pixels")


if __name__ == "__main__":
    main()
