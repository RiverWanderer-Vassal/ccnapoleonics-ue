#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Command cards and unit stickers from GMT's print files (Mark, 18 Dec 2026).

The sources are the compact set cut from GMT's print PDFs, one image per type (iCloud CCUE/CCN/src/gmt-print-art, also
the project's ccn-sources/gmt-print-art; its SOURCES.md says where each came from):
  cards/card_<ID>.jpg, card_<ID>_blank.jpg, card_BACK.jpg   the 2026 Command cards, 750 x 1050 (300 dpi), the blanks with
                                                            the vector text taken out (section digits and badges kept)
  stickers/<nat>_<CODE>.png                                 French, British and Portuguese stickers, 600 dpi, cut on
                                                            their own vector box (LDR: the general)

Cards: written into <art> as JPEG (as the print's own pictures), replacing the 400 x 560 scans and their inpainted
blanks (card_<ID>.png / _blank.png); CardFaces draws translated faces on the blanks at the blank's own scale. The print's
Short Supply goes to card_SHORT_SUPPLY_updated.jpg and the older scan stays (that face is withdrawn for now and left out
of the module: tools/package.sh).
Stickers: copied to <sticker dir>, to be given to build_nations.py as the first arc26 source (before art_src/arc_art and
art_src/arc); the Portuguese foot artillery is left out (the print sheet's gunners differ from the 2026 Army Reference
Card's, which the module keeps).

Usage: print_art.py <gmt-print-art dir> <art dir> <sticker dir>
"""
import glob, os, shutil, sys

SKIP_STICKERS = {'port_FA'}


def main(src, art, stk):
    n = 0
    for f in sorted(glob.glob(os.path.join(src, 'cards', 'card_*.jpg'))):
        stem = os.path.basename(f)[:-4]
        dest = 'card_SHORT_SUPPLY_updated' if stem == 'card_SHORT_SUPPLY' else stem
        for old in (dest + '.png', dest + '.jpg'):
            p = os.path.join(art, old)
            if os.path.exists(p): os.remove(p)
        shutil.copyfile(f, os.path.join(art, dest + '.jpg')); n += 1
    os.makedirs(stk, exist_ok=True)
    m = 0
    for f in sorted(glob.glob(os.path.join(src, 'stickers', '*_*.png'))):
        if os.path.basename(f)[:-4] in SKIP_STICKERS: continue
        shutil.copyfile(f, os.path.join(stk, os.path.basename(f))); m += 1
    print('cards', n, 'stickers', m)


if __name__ == '__main__':
    if len(sys.argv) != 4: sys.exit(__doc__)
    main(*sys.argv[1:])
