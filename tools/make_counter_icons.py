#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The Iron Will, Guerrilla Action and Battalion Mass counters, for the side bars' counts (Mark, 19 Nov 2026: "iron will -
use the games counter image for an icon (same applies to Battalion Mass and Guerrilla action token)"), large enough to
show on mouseover ("there's better art in GMT HQ": Mark's `~/Documents/C&C Napoleonics/CCN HQ` on his iMac).

Sources, the largest prints of each counter found (19 Nov 2026), each cut on its outer rim with a round, anti-aliased
alpha mask; no resize, no sharpening:
  Iron Will        the v4.2 module's rule page `rule_ironwill.jpg` (`~/Documents/C&C Napoleonics/CCNapoleonics4_2_0DEV92R/
                   images`), top right: 153 x 151 px
  Guerrilla Action the Spanish expansion's tile sheet `CCN HQ/EXP1/CNN-SP-TileSheet-2F.jpg`, the first counter of the
                   bottom row: 136 x 135 px
  Battalion Mass   the Austrian rule page picture `CCN HQ/rules/3austrian/rules3_05.png` (transparent), the first
                   counter: 120 x 119 px
(The classic 3.42 module's counters were 92 px.)

Usage: make_counter_icons.py <rule_ironwill.jpg> <CNN-SP-TileSheet-2F.jpg> <rules3_05.png> <art dir>
       (writes counter_IW.png, counter_GU.png, counter_BM.png)
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

# (left, top, right, bottom) of each counter in its source, on the outer edge of the rim
IW_BOX = (602, 66, 755, 217)
GU_BOX = (669, 1022, 805, 1157)
BM_BOX = (20, 14, 140, 133)


def round_cut(src, box):
    cut = Image.open(src).convert('RGBA').crop(box)
    s = 4
    mask = Image.new('L', (cut.width * s, cut.height * s), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, cut.width * s - 1, cut.height * s - 1), fill=255)
    mask = mask.resize(cut.size, Image.LANCZOS)
    alpha = cut.getchannel('A')   # a source already transparent keeps its own edge where it is tighter
    a = np.array(cut); a[..., 3] = np.minimum(np.asarray(alpha), np.asarray(mask))
    a[a[..., 3] == 0, :3] = 0   # clear pixels hold no colour (so packaging's lossless repack keeps every pixel)
    return Image.fromarray(a, 'RGBA')


def main(iw, gu, bm, art):
    round_cut(iw, IW_BOX).save(os.path.join(art, 'counter_IW.png'))
    round_cut(gu, GU_BOX).save(os.path.join(art, 'counter_GU.png'))
    round_cut(bm, BM_BOX).save(os.path.join(art, 'counter_BM.png'))
    print('counter_IW.png, counter_GU.png, counter_BM.png written to', art)


if __name__ == '__main__':
    if len(sys.argv) != 5:
        sys.exit(__doc__)
    main(*sys.argv[1:])
