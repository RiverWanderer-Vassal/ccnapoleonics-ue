#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The official "May Ignore" flag (Mark, 1 Dec 2026: "use the official GMT ignore flag icon please"), cut from GMT's
2026 French Army Reference Card (the Grenadier row's May Ignore column), on a transparent background.

python3 tools/make_ignore_flag.py <art/aid_FRENCH-1.png> <art dir>   -> <art dir>/ui_ignore_flag.png

The page is the 300 dpi card scan that tools/build_aids.py writes (2550 x 3300). GMT art: never committed.
"""
import sys, os
from PIL import Image

src, out = sys.argv[1], sys.argv[2]
im = Image.open(src).convert('RGB')
if im.size != (2550, 3300): sys.exit('expected the 300 dpi card page (2550 x 3300), got %s' % (im.size,))
box = (815, 818, 955, 950)   # inside the cell's rules, below "1 Flag" (its g ends at 813)
c = im.crop(box)
w, h = c.size
px = c.load()
# the tight box of the mark (anything not near white)
xs, ys = [], []
for y in range(h):
    for x in range(w):
        r, g, b = px[x, y]
        if min(r, g, b) < 200: xs.append(x); ys.append(y)
if not xs: sys.exit('no mark found')
x0, y0, x1, y1 = min(xs), min(ys), max(xs) + 1, max(ys) + 1
c = c.crop((x0, y0, x1, y1))
# white to transparent, keeping the anti-aliased edges (alpha from the distance to white)
o = Image.new('RGBA', c.size)
sp, op = c.load(), o.load()
for y in range(c.size[1]):
    for x in range(c.size[0]):
        r, g, b = sp[x, y]
        a = 255 - min(r, g, b)
        if a <= 6: op[x, y] = (0, 0, 0, 0); continue
        k = a / 255.0
        # un-blend from white: colour = (c - (1 - k) * 255) / k
        op[x, y] = tuple(max(0, min(255, int(round((v - (1 - k) * 255) / k)))) for v in (r, g, b)) + (min(255, int(a * 1.0)),)
os.makedirs(out, exist_ok=True)
o.save(os.path.join(out, 'ui_ignore_flag.png'))
print('ui_ignore_flag.png', o.size, 'from', (box[0] + x0, box[1] + y0, box[0] + x1, box[1] + y1))
