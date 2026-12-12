#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The French Conscript counter (Mark, 11 Nov 2026: "The conscript units should be shown"), cut from GMT's 2026 French
Army Reference Card: the round counter printed beside its Conscripts note (page 1, under the Infantry & Artillery
table), a blue disc with a dotted white ring, "FRENCH CONSCRIPTS" and two figures. It is the largest clean print of the
counter we have (about 95 px across at the card's 300 dpi; the one in the Line Infantry row is half that, and the
EPIC sheet scans give about 36 px). The counter sheets (the 2010 French sticker sheets) do not carry it.

The page's own raster is read as it is embedded (pdfimages, no resampling), the disc found by its blue, and cut on its
dark outline with a round, anti-aliased alpha mask. Pixels are kept as printed: no resize, no sharpening.

Usage: make_conscript_marker.py <CCN_2026_French_Army_Reference_Card.pdf> <art dir>   (writes marker_conscript.png)
"""
import math
import os
import subprocess
import sys
import tempfile

from PIL import Image, ImageDraw


def page_raster(pdf):
    """Page 1's embedded image, losslessly (the card is one 2550 x 3300 scan per page)."""
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(['pdfimages', '-f', '1', '-l', '1', '-png', pdf, os.path.join(tmp, 'p')], check=True)
        files = sorted(f for f in os.listdir(tmp) if f.endswith('.png'))
        im = Image.open(os.path.join(tmp, files[0])).convert('RGB')
        im.load()
        return im


def is_blue(p):
    r, g, b = p
    return b > 150 and r < 90 and 70 < g < 150


def find_disc(im):
    """The Conscripts note's counter: the largest blob of the counter's blue, round and 70-130 px across, in the lower
    third of the page (the table's own icons above it are half the size)."""
    w, h = im.size
    px = im.load()
    seen = bytearray(w * h)
    best = None
    y0 = h * 2 // 3
    for y in range(y0, h, 2):
        for x in range(0, w, 2):
            if seen[y * w + x] or not is_blue(px[x, y]):
                continue
            # flood fill (4-neighbour, on the 2-px lattice and its neighbours) to the blob's box
            stack = [(x, y)]; seen[y * w + x] = 1
            x0 = x1 = x; ya = yb = y; n = 0
            while stack:
                cx, cy = stack.pop(); n += 1
                x0 = min(x0, cx); x1 = max(x1, cx); ya = min(ya, cy); yb = max(yb, cy)
                for nx, ny in ((cx + 1, cy), (cx - 1, cy), (cx, cy + 1), (cx, cy - 1)):
                    if 0 <= nx < w and y0 <= ny < h and not seen[ny * w + nx] and is_blue(px[nx, ny]):
                        seen[ny * w + nx] = 1; stack.append((nx, ny))
            bw, bh = x1 - x0 + 1, yb - ya + 1
            if 70 <= bw <= 130 and abs(bw - bh) <= 4 and (best is None or n > best[0]):
                best = (n, x0, ya, x1, yb)
    if best is None:
        sys.exit('no Conscript counter found on page 1')
    _, x0, ya, x1, yb = best
    return (x0 + x1 + 1) / 2.0, (ya + yb + 1) / 2.0, (x1 - x0 + 1) / 2.0


def outline_radius(im, cx, cy, rb):
    """The counter's dark outline just outside the blue: per ray, the last pixel clearly darker than the paper within a
    few pixels of the blue's edge; the median over 72 rays."""
    px = im.load(); rs = []
    for k in range(72):
        a = 2 * math.pi * k / 72; last = rb
        for i in range(int(rb * 10) - 20, int(rb * 10) + 60):
            r = i / 10.0
            x, y = int(round(cx + r * math.cos(a))), int(round(cy + r * math.sin(a)))
            if sum(px[x, y]) < 3 * 225:
                last = r
        rs.append(last)
    rs.sort()
    return rs[len(rs) // 2]


def main(pdf, art):
    im = page_raster(pdf)
    cx, cy, rb = find_disc(im)
    r = outline_radius(im, cx, cy, rb) + 0.5            # the outline's outer edge
    side = int(math.ceil(2 * r)) + 2
    left, top = int(round(cx - side / 2.0)), int(round(cy - side / 2.0))
    out = im.crop((left, top, left + side, top + side)).convert('RGBA')
    S = 8   # the round mask, supersampled for a smooth edge
    m = Image.new('L', (side * S, side * S), 0)
    ox, oy = (cx - left) * S, (cy - top) * S
    ImageDraw.Draw(m).ellipse([ox - r * S, oy - r * S, ox + r * S, oy + r * S], fill=255)
    out.putalpha(m.resize((side, side), Image.LANCZOS))
    dst = os.path.join(art, 'marker_conscript.png')
    out.save(dst, optimize=True)
    print('marker_conscript.png: %d px, disc %.1f px across (centre %.1f, %.1f on page 1)' % (side, 2 * r, cx, cy))


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
