#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Every unit's sticker, cut from GMT's 2026 Army Reference Cards (Mark, 11 Nov 2026: the Light Infantry bugle blurred or
missing on the minis).

The cards are 300 dpi page scans (2550 x 3300 px, one embedded image per page, read losslessly with pdfimages). They
carry every unit's 2026 sticker, with its icons (Light Infantry bugle, Grenadier grenade, Heavy Cavalry helmet, Horse
Artillery horse head), at about twice the resolution of the older HQ stickers:
  - infantry, cavalry and Leaders: the sticker printed in the Unit column (about 192 px square; Leaders 148 x 192);
  - artillery: the Unit column prints only a square middle of the wide artillery sticker (and for some, a square
    redrawn with the figures moved in), so the whole sticker is cut from the block drawn beside the range chart, whose
    face carries it at full width (210-245 x 162-190, the sticker's 26 x 20 mm); the square goes to square/ for
    tools/stitch_artillery.py.
Each sticker is cut on its own edge: the printed frame (and any paper) is trimmed, nothing is resampled; the files
keep the card's pixels as they are. SKIP lists the ones an older source does better.

Usage: arc_stickers.py <dir with CCN_2026_<Nation>_Army_Reference_Card.pdf> <out dir>   (the build: art_src/arc)
Writes <out>/<prefix>_<CODE>.png (the module's names: fre_LT, brit_RA, ...), <out>/square/<prefix>_<CODE>.png and
<out>/SOURCES.tsv (card, page and box of each).
"""
import glob, os, subprocess, sys, tempfile
import numpy as np
from PIL import Image
from scipy import ndimage

# Unit column, top to bottom, per page. '=FA': the row's square middle of the artillery sticker, written to square/ (the
# sharpest print of that middle: stitch_artillery.py joins it to the block face's full width)
TABLE = {
    ('French', 1): ['LN', 'LT', 'GR', 'YG', 'OG', 'MI', '=FA', '=GFA', '=HA', '=GHA', 'LDR'],
    ('French', 2): ['LC', 'LNCR', 'GLC', 'HC', 'CU', 'GHC'],
    ('British', 1): ['LN', 'LT', 'RL', 'GR', 'GG', 'HI', '=FA', '=HA', '=RA', 'LDR'],
    ('British', 2): ['LC', 'HC', 'GHC'],
    ('Portuguese', 1): ['LN', 'LT', 'MI', 'LC', 'HC', '=FA', 'LDR'],
    ('Spanish', 1): ['LN', 'LT', 'GR', 'MI', 'LC', 'CU', 'HC', '=FA', 'LDR'],
    ('Russian', 1): ['LN', 'LT', 'GR', 'GLT', 'GG', 'MI', '=FA', '=GFA', '=HA', '=GHA'],
    ('Russian', 2): ['COS', 'LC', 'MLNCR', 'LNCR', 'GLC', 'HC', 'CU', 'GHC', 'GCU', 'LDR'],
    ('Austrian', 1): ['LN', 'LT', 'GRZ', 'GR', 'MI', '=FA', '=HA', 'LDR'],
    ('Austrian', 2): ['MC', 'LC', 'LNCR', 'HC', 'CU'],
    ('Prussian', 1): ['LN', 'LT', 'GR', 'GG', 'MI', 'RI', '=FA', '=HA', 'LDR'],
    ('Prussian', 2): ['LC', 'MLNCR', 'LNCR', 'HC', 'CU'],
}
# Artillery: the blocks beside the range charts, (page, a point inside the sticker's sky, code)
FACES = {
    'French': [(2, (280, 1973), 'FA'), (2, (589, 1972), 'GFA'), (2, (403, 2611), 'HA'), (2, (714, 2615), 'GHA')],
    'British': [(2, (490, 1245), 'FA'), (2, (490, 1840), 'HA'), (2, (470, 2575), 'RA')],
    # the Spanish and Portuguese cards' block faces carry each other's foot artillery (the Unit column, the Portuguese
    # sticker sheet and v4 agree: Portuguese gunners in blue, Spanish in brown; Mark, 18 Dec 2026): each is written
    # under the other army's name
    'Portuguese': [(1, (529, 2181), 'FA', 'span')],
    'Spanish': [(1, (526, 2483), 'FA', 'port')],
    'Russian': [(1, (333, 2853), 'FA'), (1, (628, 2853), 'GFA'), (2, (350, 2834), 'HA'), (2, (634, 2834), 'GHA')],
    'Austrian': [(2, (505, 1973), 'FA'), (2, (508, 2456), 'HA')],
    'Prussian': [(2, (506, 2041), 'FA'), (2, (509, 2527), 'HA')],
}
# stickers the cards print worse than an older source: left out, so the build keeps that one
SKIP = {'fre_LDR': "the French card's Leader is a different picture, enlarged and blurred; the v4 HQ sticker is sharper"}
PREFIX = {'French': 'fre', 'British': 'brit', 'Portuguese': 'port', 'Spanish': 'span', 'Russian': 'rus', 'Austrian': 'aut', 'Prussian': 'prus'}
ART_ASPECT = 20 / 26.0   # the artillery sticker, high / wide


def pages(pdf):
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(['pdfimages', '-png', pdf, os.path.join(tmp, 'p')], check=True)
        out = []
        for f in sorted(os.listdir(tmp)):
            im = Image.open(os.path.join(tmp, f)).convert('RGB'); im.load(); out.append(im)
        return out


def table_boxes(im):
    """The stickers in the Unit column (and the Leader's in the Leader row): solid boxes 60-400 px, left of x 700."""
    a = np.array(im).astype(int)
    ink = (a.sum(2) < 690) | ((a.max(2) - a.min(2)) > 40)
    lab, n = ndimage.label(ink)
    found = []
    for i, o in enumerate(ndimage.find_objects(lab)):
        h = o[0].stop - o[0].start; w = o[1].stop - o[1].start
        if 120 <= h <= 360 and 120 <= w <= 300 and o[1].start < 360 and (lab[o] == i + 1).mean() > 0.9:
            found.append((o[1].start, o[0].start, o[1].stop, o[0].stop))
    return sorted(found, key=lambda b: b[1])


def trim(im, box):
    """Shrink box to the artwork inside the printed frame. The frame can sit a pixel askew, and on some cards the art is
    printed a pixel or two past it (the British name strips show below their frame), so each side is probed at 40
    points along it: within the outer 6 px, the innermost frame pixel, where a frame pixel is black, or (round a
    Leader) unlike the art 12 px in at that point, or paper in the outermost 2 px. A point whose frame-like pixels run on
    past 6 px is art touching the edge (a figure) and is left out. The side is cut through the frame at the 80th
    percentile of the points (where the frame sits deepest), plus one pixel of blend between frame and art."""
    a = np.array(im).astype(int)
    x0, y0, x1, y1 = box
    lum = (a[..., 0] * 3 + a[..., 1] * 6 + a[..., 2]) / 10
    sat = a.max(2) - a.min(2)
    dark = (lum < 120) & (sat < 80); paper = (lum > 195) & (sat < 25)
    cut = []
    for s in range(4):
        n = (x1 - x0) if s < 2 else (y1 - y0)
        def px(t, k):   # pixel at position t along side s, k px in from its edge
            if s == 0: return y0 + k, x0 + t
            if s == 1: return y1 - 1 - k, x0 + t
            if s == 2: return y0 + t, x0 + k
            return y0 + t, x1 - 1 - k
        depths = []
        for t in np.linspace(n * 0.08, n * 0.92, 40).astype(int):
            art = a[px(t, 12)]
            def frame(k):
                y, x = px(t, k)
                return dark[y, x] or (paper[y, x] and k <= 1) or np.abs(a[y, x] - art).sum() > 110
            f = [frame(k) for k in range(9)]
            if f[6] and f[7]: continue          # art touching the edge
            inner = max([k for k in range(6) if f[k]], default=-1)
            depths.append(inner + 1)
        d = int(np.ceil(np.percentile(depths, 80))) if depths else 0
        cut.append(d + 1 if d else 0)
    return x0 + cut[2], y0 + cut[0], x1 - cut[3], y1 - cut[1]


def sky(a):
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    return (b > 205) & (g > 190) & (r > 140) & (r < 225) & (b - r > 18)


def face_box(im, pt):
    """The whole artillery sticker on a block's face: the sky's left, right and top edges (the sky fills the sticker's
    width), the bottom at the sticker's own proportions, set on the strongest edge nearby (the strip's foot)."""
    x, y = pt
    a = np.array(im.crop((x - 260, y - 160, x + 260, y + 260))).astype(int)
    m = sky(a)
    lab, n = ndimage.label(m)
    k = lab[160, 260]
    sizes = ndimage.sum(m, lab, range(1, n + 1))
    if k == 0 or sizes[k - 1] < 3000:   # the point fell on a figure or a patch of sky between figures: the largest sky
        k = int(np.argmax(sizes)) + 1
    ys, xs = np.where(lab == k)
    # the top-most rows of sky give the sticker's left and right edges (figures can cut the sky lower down)
    top = ys.min()
    band = (ys < top + 12)
    x0 = xs[band].min(); x1 = xs[band].max() + 1
    # the sky's first and last columns at the block's edge are the art's own, but below the sky the face's edge can
    # blend a pixel of the block's colour into the sticker's outer column: that column is the frame's, not the art's
    rows = slice(top + (x1 - x0) // 5, top + (x1 - x0) // 2)
    def edgy(col, inner):   # the edge column unlike the one inside it, down the sticker's middle
        return np.abs(a[rows, col] - a[rows, inner]).sum(1).mean() > 20
    if edgy(x0, x0 + 1): x0 += 1
    if edgy(x1 - 1, x1 - 2): x1 -= 1
    # the bottom: the foot of the red name strip (every army's artillery strip is red), found from the sticker's middle
    # width; it ends where the rows stop being red, or at the pale line between the sticker and a red (British) block
    est = top + round((x1 - x0) * ART_ASPECT)
    mid = a[:, x0 + (x1 - x0) // 30: x1 - (x1 - x0) // 30]
    r, g, b = mid[..., 0], mid[..., 1], mid[..., 2]
    redf = ((r > 170) & (g < 110) & (b < 110)).mean(1)
    lum = (r * 3 + g * 6 + b) / 10
    s0 = top + int((x1 - x0) * ART_ASPECT * 0.7)
    while redf[s0] < 0.45: s0 += 1                     # the strip's top
    y1 = s0
    n = mid.shape[1]; edge = np.r_[0:n // 10, n - n // 10:n]   # the band's plain ends, clear of its lettering
    while redf[y1] >= 0.45 and lum[y1, edge].mean() < 1.25 * lum[s0, edge].mean() + 5: y1 += 1
    if y1 - est > 2:   # a red block (British): the band runs on into the block's own red; the sticker's proportions
        y1 = est
    return x - 260 + x0, y - 160 + top, x - 260 + x1, y - 160 + y1


def main():
    src, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    rows = []; tiles = []
    for nat, pre in PREFIX.items():
        pdf = glob.glob(os.path.join(src, '*CCN_2026_%s_Army_Reference_Card.pdf' % nat))
        if not pdf: print('missing', nat); continue
        pg = pages(pdf[0])
        for (n2, page), codes in TABLE.items():
            if n2 != nat: continue
            boxes = table_boxes(pg[page - 1])
            if len(boxes) != len(codes):
                sys.exit('%s page %d: %d stickers found, %d expected' % (nat, page, len(boxes), len(codes)))
            for code, b in zip(codes, boxes):
                t = trim(pg[page - 1], b)
                rows.append((pre, code, nat, page, 'table', b, t))
        for page, pt, code, *to in FACES.get(nat, []):
            t = face_box(pg[page - 1], pt)
            if to:   # another army's sticker: written now, from this card's page
                pg[page - 1].crop(t).save(os.path.join(out, '%s_%s.png' % (to[0], code)))
                rows.append((to[0], code, nat, page, 'block face, written', t, t)); continue
            rows.append((pre, code, nat, page, 'block face', t, t))
        for pre_, code, nat_, page, kind, b, t in rows:
            if pre_ != pre or nat_ != nat: continue   # another card's row: written with its own card's page
            c = pg[page - 1].crop(t)
            if '%s_%s' % (pre, code) in SKIP: continue
            if code.startswith('='):
                os.makedirs(os.path.join(out, 'square'), exist_ok=True)
                c.save(os.path.join(out, 'square', '%s_%s.png' % (pre, code[1:])))
            else:
                c.save(os.path.join(out, '%s_%s.png' % (pre, code)))
    with open(os.path.join(out, 'SOURCES.tsv'), 'w') as f:
        f.write('file\tcard\tpage\tfrom\tbox (x0 y0 x1 y1)\tsize\n')
        for pre, code, nat, page, kind, b, t in rows:
            f.write('%s_%s.png\t%s\t%d\t%s\t%d %d %d %d\t%dx%d\n' % (pre, code, nat, page, kind, *t, t[2] - t[0], t[3] - t[1]))
    print('stickers:', len(rows))


if __name__ == '__main__':
    main()
