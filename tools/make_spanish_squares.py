#!/usr/bin/env python3
"""The Spanish army's SQUARE 1-4 counters (yellow, red base) from the Spanish Expansion's counter sheet 2 front.

Usage: tools/make_spanish_squares.py <CNN-SP-TileSheet-2F.jpg> <art dir>
Writes square_SPA_1.png ... square_SPA_4.png at 60x60, the size of square_TOP_k / square_BOTTOM_k
(BoardCanvas.squareMarker; 5 and 6 are drawn on the 4 as for the other sets).
Mark, 17 Dec 2026: "the Spanish square markers are not RED ... Use the square marker of the lead Army - yellow for spanish."
On Mark's iMac the sheet is ~/Documents/C&C Napoleonics/CCN HQ/EXP1/CNN-SP-TileSheet-2F.jpg (also iCloud CCUE/CCN/src/sp-squares).
"""
import os
import sys
from PIL import Image

# the counter column on the 1627x1182 sheet: cut lines at x 411 and 504, y 622, 716, 810, 904, 997
X0, X1 = 411, 504
YS = [622, 716, 810, 904, 997]

def main():
    sheet, out = sys.argv[1], sys.argv[2]
    im = Image.open(sheet).convert("RGB")
    if im.size != (1627, 1182):
        sys.exit("unexpected sheet size %s (expected 1627x1182)" % (im.size,))
    for k in range(4):
        c = im.crop((X0 + 2, YS[k] + 2, X1 - 1, YS[k + 1] - 1)).resize((60, 60), Image.LANCZOS)
        p = os.path.join(out, "square_SPA_%d.png" % (k + 1))
        c = c.convert("RGBA"); c.info.pop("icc_profile", None); c.save(p)   # no ICC profile: the packager repacks losslessly
        print("wrote", p)

if __name__ == "__main__":
    main()
