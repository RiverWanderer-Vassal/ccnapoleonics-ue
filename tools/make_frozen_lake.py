#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The Frozen Lake tile, made from the Lake tile so it needs no art of its own (Mark, 6 Nov 2026: "create a frozen
looking version of the lake tile"; Eylau playtest, 11 Nov 2026: "Frozen Lake graphic? Please."). The standard lake tile
in ice colours, with a light crackle texture:

- the water turns to pale blue ice, its own light and shade kept as the ice's texture (so it still reads as the lake);
- the dark shore line round the water stays, a little cooled, with a thin frost just inside it;
- a light crackle across the ice: a net of fine cracks (cells round scattered points, as ice crazes), each a hair-thin
  shade line with a lighter edge beside it, faint enough to read as texture, not as lines drawn on the tile;
- the grass and the islands' rocks are left as they are.

Seeded, so every build makes the same image. Uses only Pillow.

Usage: make_frozen_lake.py <art dir>   (reads tile_Lake.png, writes tile_LakeFrozen.png)
"""
import math
import os
import random
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter


def water_mask(src):
    """The open water: blue clearly above red, not the grey rocks (low saturation) nor the grass (green above blue)."""
    w, h = src.size
    m = Image.new('L', (w, h), 0)
    px, mm = src.load(), m.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a > 0 and b > r + 15 and b >= g - 5 and max(r, g, b) - min(r, g, b) > 25 and 0.3 * r + 0.59 * g + 0.11 * b > 68:   # not the dark shore line
                mm[x, y] = 255
    return m


def crackle(w, h, inside, rnd, cells):
    """Fine cracks between cells round scattered points (a Voronoi net), only where inside is set."""
    pts = [(rnd.uniform(0, w), rnd.uniform(0, h)) for _ in range(cells)]
    owner = [[0] * w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            best, bi = 1e18, 0
            for i, (px, py) in enumerate(pts):
                d = (x - px) ** 2 + (y - py) ** 2
                if d < best:
                    best, bi = d, i
            owner[y][x] = bi
    line = Image.new('L', (w, h), 0)
    lm, im = line.load(), inside.load()
    for y in range(h - 1):
        for x in range(w - 1):
            if im[x, y] and (owner[y][x] != owner[y][x + 1] or owner[y][x] != owner[y + 1][x]):
                lm[x, y] = 255
    # not every edge of the net: a crackle has gaps; and a few longer cracks run on across the cells
    gaps = Image.new('L', (w, h), 255)
    gd = ImageDraw.Draw(gaps)
    for _ in range(cells * 2):
        cx, cy, r = rnd.uniform(0, w), rnd.uniform(0, h), rnd.uniform(3, 7)
        gd.ellipse((cx - r, cy - r, cx + r, cy + r), fill=0)
    line = ImageChops.multiply(line, gaps)
    ld = ImageDraw.Draw(line)
    for _ in range(3):
        x, y = rnd.uniform(w * 0.3, w * 0.7), rnd.uniform(h * 0.3, h * 0.7)
        ang = rnd.uniform(0, 2 * math.pi)
        for _ in range(rnd.randint(6, 10)):
            ang += rnd.uniform(-0.6, 0.6)
            nx, ny = x + 5 * math.cos(ang), y + 5 * math.sin(ang)
            if not (0 <= nx < w and 0 <= ny < h) or not im[int(nx), int(ny)]:
                break
            ld.line([(x, y), (nx, ny)], fill=255, width=1)
            x, y = nx, ny
    return ImageChops.multiply(line, inside)


def main(art):
    src = Image.open(os.path.join(art, 'tile_Lake.png')).convert('RGBA')
    w, h = src.size
    water = water_mask(src)
    water = water.filter(ImageFilter.MaxFilter(3)).filter(ImageFilter.MinFilter(3))   # small holes closed
    soft = water.filter(ImageFilter.GaussianBlur(1.0))
    out = src.copy()
    px, op, sm = src.load(), out.load(), soft.load()
    for y in range(h):
        for x in range(w):
            k = sm[x, y] / 255.0
            r, g, b, a = px[x, y]
            if k <= 0:
                continue
            lum = (0.3 * r + 0.59 * g + 0.11 * b) / 255.0
            t = min(1.0, max(0.0, (lum - 0.29) / 0.07))   # the water's light and shade (it spans about 0.30 to 0.35) over the ice's range
            ice = (int(150 + 85 * t), int(190 + 55 * t), int(220 + 32 * t))
            op[x, y] = tuple(int(c0 * (1 - k) + c1 * k) for c0, c1 in zip((r, g, b), ice)) + (a,)
    rnd = random.Random(1807)
    # a thin frost just inside the shore
    inner = water.filter(ImageFilter.MinFilter(5))
    rim = ImageChops.subtract(water, inner).filter(ImageFilter.GaussianBlur(1.2))
    frost = Image.new('RGBA', (w, h), (250, 253, 255, 0))
    frost.putalpha(rim.point(lambda v: int(v * 0.4)))
    out = Image.alpha_composite(out, frost)
    # the crackle: shade lines with a light edge beside them
    cracks = crackle(w, h, inner, rnd, 40)
    shade = Image.new('RGBA', (w, h), (70, 105, 135, 0)); shade.putalpha(cracks.point(lambda v: int(v * 0.24)))
    light = Image.new('RGBA', (w, h), (255, 255, 255, 0)); light.putalpha(ImageChops.offset(cracks, 1, 1).point(lambda v: int(v * 0.3)))
    out = Image.alpha_composite(out, light)
    out = Image.alpha_composite(out, shade)
    # a faint sheen across the ice, from the top left
    sheen = Image.new('L', (w, h), 0)
    sd = ImageDraw.Draw(sheen)
    for i in range(6):
        sd.line([(w * 0.15 + i * 9, h * 0.25), (w * 0.55 + i * 9, h * 0.75)], fill=40, width=3)
    sheen = ImageChops.multiply(sheen.filter(ImageFilter.GaussianBlur(3)), inner)
    shine = Image.new('RGBA', (w, h), (255, 255, 255, 0)); shine.putalpha(sheen)
    out = Image.alpha_composite(out, shine)
    out.save(os.path.join(art, 'tile_LakeFrozen.png'))


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else 'art')
