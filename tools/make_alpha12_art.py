#!/usr/bin/env python3
"""The 12 Days of Christmas banner's art (alpha builds; Mark, 20 Dec 2026), copied into art/.

    python3 tools/make_alpha12_art.py <12days-art/build folder> art

The folder (iCloud CCUE/CCN/src/12days-art/build, and the private art-gmt repo's 12days-art/build on branch
claude/12days-art) holds the finished pieces: alpha12_bust.jpg (Lefèvre's 1809 Napoleon with a Santa hat and beard),
alpha12_sack.png (a red sack with the GMT box covers), alpha12_napoleonics.png (GMT's script lettering in gold) and the
Caladea fonts with their licence. Their sources and the scripts that made them are in the same folder's parent
(SOURCES.md files). ccnue.ui.ChristmasBanner draws the banner from them.
"""
import shutil, sys, pathlib

FILES = ["alpha12_bust.jpg", "alpha12_sack.png", "alpha12_napoleonics.png",
         "alpha12_caladea.ttf", "alpha12_caladea_bold.ttf", "alpha12_caladea_italic.ttf", "alpha12_caladea_OFL.txt"]

def main():
    if len(sys.argv) != 3: sys.exit(__doc__)
    src, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    missing = [f for f in FILES if not (src / f).is_file()]
    if missing: sys.exit("missing in %s: %s" % (src, ", ".join(missing)))
    out.mkdir(parents=True, exist_ok=True)
    for f in FILES: shutil.copyfile(src / f, out / f)
    print("copied %d files to %s" % (len(FILES), out))

if __name__ == "__main__": main()
