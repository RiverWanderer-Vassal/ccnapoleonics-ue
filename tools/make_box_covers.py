#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The GMT box covers for Buy the game (Help > About; core `Boxes`, Mark 20 Nov 2026: "use the same Buy game pop as CCA
... link the box images each to its GMT games page").

Sources, Mark's own copies of GMT's box art (on his iMac):
  ~/Documents/C&C Napoleonics/Source Files/GMT images/
      Base Box Image.jpg, exp1 Spanish.jpg, exp 2 russian.jpg, exp 3 - Austrian.jpg, exp 4 - prussian box.jpg,
      Exp5 Box.jpg, Grand Battles.png
  ~/Documents/C&C Napoleonics/CCNEpiccover.webp   (Expansion #6, EPIC Napoleonics)

Each is copied as it is, except where it has a white margin round the box (the Austrian and Prussian pictures), which
is cut off and saved as PNG, and the EPIC cover, which Java cannot read as WebP and is saved as PNG. No resize.

Usage: make_box_covers.py <GMT images dir> <CCNEpiccover.webp> <art dir>
       (writes box_base, box_exp1 ... box_exp7, .jpg or .png)
"""
import os
import shutil
import sys

from PIL import Image, ImageChops

SOURCES = [
    ('box_base', 'Base Box Image.jpg'),
    ('box_exp1', 'exp1 Spanish.jpg'),
    ('box_exp2', 'exp 2 russian.jpg'),
    ('box_exp3', 'exp 3 - Austrian.jpg'),
    ('box_exp4', 'exp 4 - prussian box.jpg'),
    ('box_exp5', 'Exp5 Box.jpg'),
    ('box_exp7', 'Grand Battles.png'),
]


def margin(im):
    """The box inside a white margin, or None when the picture is the box edge to edge."""
    rgb = im.convert('RGB')
    d = ImageChops.difference(rgb, Image.new('RGB', rgb.size, (255, 255, 255))).convert('L').point(lambda v: 255 if v > 24 else 0)
    b = d.getbbox()
    return None if b is None or b == (0, 0) + rgb.size else b


def main(gmt, epic, art):
    for name, src in SOURCES:
        path = os.path.join(gmt, src)
        im = Image.open(path)
        b = margin(im)
        for ext in ('.jpg', '.png'):
            old = os.path.join(art, name + ext)
            if os.path.exists(old):
                os.remove(old)
        if b is None:
            shutil.copyfile(path, os.path.join(art, name + os.path.splitext(src)[1].lower()))
        else:
            im.convert('RGB').crop(b).save(os.path.join(art, name + '.png'))
    Image.open(epic).convert('RGB').save(os.path.join(art, 'box_exp6.png'))
    print('box covers written to', art)


if __name__ == '__main__':
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
