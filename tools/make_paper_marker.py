#!/usr/bin/env python3
"""The round Paper Strength counter (art/marker_paper.png) from the classic CCN modules' counter.

Mark, 22 Dec 2026: a Russian unit that has its extra block carries a Paper Strength marker, so players know it may be
restored to four blocks (and, with the Suvorov variant, which Line and Light Infantry have the +1 die). The counter is
the v4.2 module's "mother russia full.png" (60 x 59, the green "Paper Strength" disc), on Mark's iMac in
~/Documents/C&C Napoleonics/CCNapoleonics4_2_0DEV92R/images (also iCloud CCUE/CCN/src/paper-strength-art).
It is made square and enlarged to 128 px (Lanczos) so it scales smoothly on the board; outside the disc stays clear.

  python3 tools/make_paper_marker.py "<.../images/mother russia full.png>" art
"""
import os
import sys

from PIL import Image


def main(src, out_dir):
    im = Image.open(src).convert("RGBA")
    n = max(im.size)
    sq = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    sq.paste(im, ((n - im.width) // 2, (n - im.height) // 2))
    big = sq.resize((128, 128), Image.LANCZOS)
    os.makedirs(out_dir, exist_ok=True)
    big.save(os.path.join(out_dir, "marker_paper.png"))
    print("wrote", os.path.join(out_dir, "marker_paper.png"))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
