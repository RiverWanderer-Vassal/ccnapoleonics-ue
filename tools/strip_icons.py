# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""RETIRED (11 Nov 2026): build_nations.py now paints each sticker's icon out before cutting the figures
(tools/sticker_icons.py), so the cut-outs carry no icon and no ring; these fixes were for the old cut-outs' positions and
must not be run on the new ones. Kept for the record.

Remove the ARC sticker symbols (Light Infantry bugle, Grenadier grenade, ...) that the figure cut-outs kept.
Detached symbols are dropped as whole alpha blobs; symbols touching a figure are cleared above a hand-checked boundary
so no figure pixel is touched.  python3 strip_icons.py <art dir>   (run after build_nations.py)"""
import sys, os
import numpy as np
from PIL import Image
from scipy import ndimage

def blobs(a):
    lab, n = ndimage.label(a[:, :, 3] > 20, structure=np.ones((3, 3)))
    return lab, ndimage.find_objects(lab)

def drop_blob(a, box):
    """Clear every blob whose bounding box lies inside box = (x0, y0, x1, y1)."""
    lab, objs = blobs(a)
    for i, o in enumerate(objs):
        if o[1].start >= box[0] and o[0].start >= box[1] and o[1].stop <= box[2] and o[0].stop <= box[3]:
            a[lab == i + 1, 3] = 0

def clear(a, erase):
    """Clear the pixels where erase(x, y, rgb) is True, then the faint halo (alpha < 160) left within 3 px of them."""
    H, W = a.shape[:2]
    ys, xs = np.mgrid[0:H, 0:W]
    m = erase(xs, ys, a[:, :, :3].astype(int).mean(2))
    a[m, 3] = 0
    near = ndimage.binary_dilation(m, iterations=3) & ~m
    a[near & (a[:, :, 3] < 160), 3] = 0

FIXES = {
    # grenade to the right of the second grenadier
    'fig_aut_GR.png': lambda a: drop_blob(a, (125, 45, 168, 110)),
    # bugle top right, standing on the second man's bayonet: clear above a line parallel to the rifle
    'fig_aut_GRZ.png': lambda a: clear(a, lambda x, y, l: (x >= 118) & (y <= 42) & (y < 58 - 0.576 * (x - 128) - 4)
                                 & ((y <= 35) | (x >= 130) | ((y <= 37) & (l < 110)))),
    # bugle top left, just above the kneeling man's plume (which starts on row 47)
    'fig_rus_GLT.png': lambda a: clear(a, lambda x, y, l: (x < 55) & (y < 47)),
    # bugle top right, detached
    'fig_span_LT.png': lambda a: drop_blob(a, (110, 0, 165, 55)),
}

if __name__ == '__main__':
    sys.exit('strip_icons.py is retired: build_nations.py paints the icons out before cutting (tools/sticker_icons.py)')
    d = sys.argv[1]
    for f, fix in FIXES.items():
        p = os.path.join(d, f)
        if not os.path.exists(p): print('missing', f); continue
        a = np.array(Image.open(p).convert('RGBA'))
        before = int((a[:, :, 3] > 20).sum()); fix(a); after = int((a[:, :, 3] > 20).sum())
        # trim to the remaining figure
        ys, xs = np.where(a[:, :, 3] > 0)
        a = a[max(0, ys.min() - 1): ys.max() + 2, max(0, xs.min() - 1): xs.max() + 2]
        Image.fromarray(a).save(p)
        print(f, 'removed', before - after, 'px')
