# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Board art for the Breakthrough maps, made from the EPIC board (art/board_epic.jpg, 20 x 11, no printed lines):
art/board_bt_wide.jpg (17 x 13: MD18 Waterloo, MM07 Hohenlinden) and art/board_bt_deep.jpg (13 x 17: MD02 Vimeiro,
MD04 Corunna, MD05 Talavera). Whole hex columns are taken out of the middle of the board (the grid repeats every hex
across, 87.5 px) and whole pairs of rows are repeated in the middle (the grid repeats every two rows down, 151.6 px), so
the grid, the margins and the corner logos stay as printed. The module draws the section lines itself (BoardCanvas).
python3 tools/build_bt_art.py [art dir, default art/]"""
import sys, os
import numpy as np
from PIL import Image
art = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'art')
src = np.asarray(Image.open(os.path.join(art, 'board_epic.jpg')).convert('RGB')).astype(np.float32)
H, W = src.shape[:2]                     # 880 x 1800
# the "Commands & Colors EPIC Napoleonics" titles in two corners are covered with the same corner four rows further
# in (the grid and the board's edge repeat every two rows down, 151.6 px), so the hex outlines and margins match: these
# boards are not the EPIC board
for (x0, x1, y0, y1, d) in ((40, 272, 38, 96, 303), (1525, 1762, 782, 846, -303)):
    src[y0:y1, x0:x1] = src[y0 + d:y1 + d, x0:x1]
HEX, PAIR = 87.5, 2 * 75.8               # a hex across (two doubled-x steps of 43.75), two rows down

def remap(a, mx, my):
    """Bilinear sampling of a at columns mx and rows my (separable: each output column and row maps to one source)."""
    def axis(m, n):
        m = np.clip(m, 0, n - 1); i0 = np.floor(m).astype(int); i1 = np.minimum(i0 + 1, n - 1); return i0, i1, (m - i0)[..., None]
    y0, y1, fy = axis(my, a.shape[0]); x0, x1, fx = axis(mx, a.shape[1])
    rows = a[y0] * (1 - fy[:, None]) + a[y1] * fy[:, None]
    out = rows[:, x0] * (1 - fx[None]) + rows[:, x1] * fx[None]
    return np.clip(out + 0.5, 0, 255).astype(np.uint8)

def build(cols, rows, name):
    dropx = (20 - cols) * HEX            # taken out at the middle
    addy = (rows - 11) // 2 * PAIR       # repeated at the middle
    w, h = int(round(W - dropx)), int(round(H + addy))
    cx, cy = W / 2, H / 2                # seams in the open grass, clear of the logos at the corners
    xs = np.arange(w, dtype=np.float32); ys = np.arange(h, dtype=np.float32)
    mx = np.where(xs < cx, xs, xs + dropx).astype(np.float32)
    # the rows below the seam move down by addy; the band [cy, cy + addy) repeats the pair of rows just above the seam
    my = np.where(ys < cy, ys, np.where(ys < cy + addy, cy - PAIR + np.mod(ys - cy, PAIR), ys - addy)).astype(np.float32)
    out = remap(src, mx, my)
    Image.fromarray(out).save(os.path.join(art, name), quality=92, subsampling=0)
    print(name, w, h)

build(17, 13, 'board_bt_wide.jpg')
build(13, 17, 'board_bt_deep.jpg')
