# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Board art for the Grand Battle maps, cut from the Epic v4 module's maps (Source Files/Boards):
art/board_grand.jpg (26 x 11) from map_gb.jpg, art/board_xgb_borodino.jpg and art/board_xgb_waterloo.jpg (28 x 11)
from xGBB.jpg and map_xgbR2, all cut at (27, 73).
The red dotted section lines printed on these maps are taken out (Mark, 4 Nov 2026: section lines are the standard
board's green); the module draws the lines itself, the Corps lines like the standard board's and the sub-section lines
lighter (BoardCanvas).
python3 tools/build_xgb_art.py "<Source Files/Boards>" [out dir, default art/]"""
import sys, os
import numpy as np, cv2
from PIL import Image
src = sys.argv[1]; out = sys.argv[2] if len(sys.argv) > 2 else os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'art')

def without_red_lines(im):
    """The printed red dots (bright red on green), inpainted from the grass around them. The red/blue side bands at the
    battlefield's left and right edges are kept."""
    a = np.asarray(im).astype(np.int16)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    red = (r > 100) & (r - g > 30) & (r - b > 40)   # bright red, and the brownish dots of a JPEG-damaged master (xGBB.jpg)
    red[:, :40] = False; red[:, -40:] = False
    # the dots' pinkish fringe: near each line, anything redder than the grass (grass is green over red by ~25)
    cols = np.where(red.sum(0) > 30)[0]
    band = np.zeros(red.shape, bool)
    for c in cols: band[:, max(0, c - 5):c + 6] = True
    fringe = band & (r - g > -12)
    mask = cv2.dilate((red | fringe).astype(np.uint8) * 255, np.ones((3, 3), np.uint8), iterations=1)
    bgr = cv2.cvtColor(np.asarray(im), cv2.COLOR_RGB2BGR)
    fixed = cv2.inpaint(bgr, mask, 3, cv2.INPAINT_TELEA)
    return Image.fromarray(cv2.cvtColor(fixed, cv2.COLOR_BGR2RGB)), int(red.sum())

for name, f, (x, y), w in [('board_grand.jpg', 'map_gb.jpg', (27, 73), 2325), ('board_xgb_borodino.jpg', 'xGBB.jpg', (27, 73), 2500), ('board_xgb_waterloo.jpg', 'map_xgbR2.jpg', (27, 73), 2500)]:
    png = os.path.join(src, os.path.splitext(f)[0] + '.png')   # a lossless master where there is one (map_xgbR2.png)
    im = Image.open(png if os.path.exists(png) and os.path.getsize(png) > 0 else os.path.join(src, f)).convert('RGB').crop((x, y, x + w, y + 880))
    im, n = without_red_lines(im)
    im.save(os.path.join(out, name), quality=95, subsampling=0)   # the crop is not on JPEG block edges: one save at q95, full colour
    print(name, im.size, 'red line pixels removed:', n)
