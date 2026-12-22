#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The Community rules' own documents as pages for the module (ccnue.ui.CommunityRules; Mark, 22 Dec 2026: "The rules for
these need to be accessible too, not just in the rules engine and a tooltip. Original rules are available for most").

    python3 tools/make_community_rules.py <folder> art

<folder> holds Mark Benson's originals under fixed names (iCloud CCUE/CCN/src/community-rules, also the project's
ccn-ue-art/community-rules; its SOURCES.md says where each came from). Each PDF becomes art/crule_<id>-<n>.jpg, one
picture a page at 200 dpi. They are Community rules, not GMT's (GMT's rule books stay on GMT's website, RuleBook).
Needs pdftoppm (poppler) and Pillow.
"""
import os, subprocess, sys, tempfile
from PIL import Image

DOCS = {   # id -> file in <folder>; the ids are CommunityRules.SETS' page prefixes
    "grumblers": "grumblers.pdf",
    "suvorov": "suvorov.pdf",
    "borodino": "borodino-notes.pdf",
    "dispatches": "dispatches.pdf",
    "it6": "it6-quatre-bras.pdf",
}

def main(src, art):
    os.makedirs(art, exist_ok=True)
    for key, name in DOCS.items():
        pdf = os.path.join(src, name)
        if not os.path.isfile(pdf): sys.exit("missing " + pdf)
        for old in os.listdir(art):
            if old.startswith("crule_" + key + "-"): os.remove(os.path.join(art, old))
        with tempfile.TemporaryDirectory() as tmp:
            subprocess.run(["pdftoppm", "-r", "200", "-png", pdf, os.path.join(tmp, "p")], check=True)
            pages = sorted(f for f in os.listdir(tmp) if f.endswith(".png"))
            for i, f in enumerate(pages, 1):
                im = Image.open(os.path.join(tmp, f)).convert("RGB")
                out = os.path.join(art, "crule_%s-%d.jpg" % (key, i))
                im.save(out, quality=88)
                print(out, im.size)

if __name__ == "__main__":
    if len(sys.argv) != 3: sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
