#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Leaders of Honor portraits that are not in the Inspired Tacticians set (Mark, 2 Dec 2026: "you'll have to try
wikimedia or somesuch"): Macdonald, Wrede, Nansouty, Thielmann and Schwarzenberg from public-domain works on Wikimedia
Commons, and Gudin from Mark's own Leaders of Honor collection. Written as loh_<Name>.png, 84 x 106 like
make_loh_portraits.py, cropped to the head and shoulders.

Sources (each file's Commons page, artist, date and licence are in SOURCES.md beside them): iCloud
CCUE/CCN/src/loh-portraits-wikimedia/, also the project's ccn-ue-art/loh-wikimedia/.

Usage: make_loh_extra.py <loh-portraits-wikimedia folder> <art dir>
"""
import os
import sys
from PIL import Image

# name -> (source file, crop box in the source's pixels: left, top, right, bottom; 84:106 aspect)
CROPS = {
    'Gudin': ('Gudin_mark.png', (50, 0, 524, 600)),            # Mark's Portraits PNG/Gudin.png, above its name banner
    'Macdonald': ('Macdonald.jpg', (350, 97, 1269, 1260)),     # Gros, 1817
    'Wrede': ('Wrede.jpg', (220, 66, 888, 911)),               # Hanfstaengl lithograph, 1828
    'Nansouty': ('Nansouty_alt.jpg', (8, 0, 320, 394)),        # Lanta / Petit engraving
    'Thielmann': ('Thielmann.jpg', (277, 0, 1083, 1020)),      # Wach, c. 1820
    'Schwarzenberg': ('Schwarzenberg.jpg', (85, 0, 690, 766)), # Hummel miniature, c. 1816
}


def main(src, out):
    done, missing = 0, []
    for name, (f, box) in CROPS.items():
        p = os.path.join(src, f)
        if not os.path.exists(p):
            missing.append(name); continue
        Image.open(p).convert('RGB').crop(box).resize((84, 106), Image.LANCZOS).save(os.path.join(out, 'loh_%s.png' % name))
        done += 1
    print('Leaders of Honor extra portraits: %d written%s' % (done, (', missing: ' + ', '.join(missing)) if missing else ''))


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
