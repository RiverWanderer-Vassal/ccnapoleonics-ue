#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The Castle tile, from GMT's 2026 Terrain Tile Effects Chart (Mark, 12 Nov 2026, Q105: "Castle tile from Terrain
chart"). The chart's second page shows each tile beside its row; this takes the picture on the Castle row, converts it
from CMYK, fits it to the hex and writes art/tile_Castle.png at the size of the other tiles (325 x 375, cut with the
same hex mask as tools/build_tiles.py). GMT art: art/ is git-ignored.

Usage: make_castle_tile.py <CCN_2026_Terrain_Tile_Effects_Chart.pdf> <art dir>   (needs PyMuPDF and Pillow)
"""
import io, math, os, sys
import pymupdf
from PIL import Image, ImageDraw

W_OUT, H_OUT = 325, 375


def hexmask(w, h, inset=1):
    m = Image.new('L', (w, h), 0)
    pts = [(w / 2 + (w / 2 / math.cos(math.radians(30)) - inset) * math.cos(math.radians(a)), h / 2 + (h / 2 - inset) * math.sin(math.radians(a))) for a in range(-90, 270, 60)]
    ImageDraw.Draw(m).polygon(pts, fill=255)
    return m


def castle_image(pdf):
    """The picture on the Castle row: the image whose box is level with the word Castle and nearest to its left."""
    doc = pymupdf.open(pdf)
    for page in doc:
        words = [r for r in page.search_for('Castle')]
        if not words:
            continue
        label = words[0]
        best = None
        for img in page.get_images(full=True):
            xref = img[0]
            for r in page.get_image_rects(xref):
                if r.y0 - 20 <= (label.y0 + label.y1) / 2 <= r.y1 + 20 and r.x1 <= label.x0 + 5:
                    d = label.x0 - r.x1
                    if best is None or d < best[0]:
                        best = (d, xref)
        if best:
            pix = pymupdf.Pixmap(doc, best[1])
            if pix.n - pix.alpha >= 4:
                pix = pymupdf.Pixmap(pymupdf.csRGB, pix)
            return Image.open(io.BytesIO(pix.tobytes('png'))).convert('RGB')
    raise SystemExit('No Castle row found in ' + pdf)


def main():
    pdf, art = sys.argv[1], sys.argv[2]
    im = castle_image(pdf)
    w, h = im.size
    want = W_OUT / H_OUT   # the hex's box, width over height
    if w / h > want:   # too wide: trim the sides
        nw = int(h * want); im = im.crop(((w - nw) // 2, 0, (w - nw) // 2 + nw, h))
    else:
        nh = int(w / want); im = im.crop((0, (h - nh) // 2, w, (h - nh) // 2 + nh))
    t = im.resize((W_OUT, H_OUT), Image.LANCZOS).convert('RGBA')
    t.putalpha(hexmask(W_OUT, H_OUT))
    out = os.path.join(art, 'tile_Castle.png')
    t.save(out)
    print('wrote', out, t.size)


if __name__ == '__main__':
    main()
