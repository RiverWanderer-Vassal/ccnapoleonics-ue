#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The v4-style hand windows' and Special Window's art (Mark, 23 Nov 2026: "support the UI/UX for hand windows and the
special window" of v4.2.11), copied from the v4.2.11 module's images folder (tag v4.2.11 of
RiverWanderer-Vassal/ccnapoleonics, dist/images; a copy is kept in iCloud CCUE/CCN/src/v4-hand-art) into art/ (git-ignored:
some icons are drawn from GMT card art). Usage: tools/v4_hand_art.py <v4 dist/images> art"""
import shutil, sys, os
from PIL import Image
src, out = sys.argv[1], sys.argv[2]
MAP = {   # v4 file -> art name
    "Icon_FlipCard.png": "v4h_flip.png", "Discard for Square.jpg": "v4h_square.png", "icon-Elan.png": "v4h_elan.png",
    "Scout Card Icon.jpg": "v4h_scout.png", "icn_hourglass.png": "v4h_endturn.png", "icn_camera_black.png": "v4h_camera.png",
    "GMTCarddraw icon.jpg": "v4h_drawcmd.png", "TacticianCardBack icon.jpg": "v4h_drawtac.png", "icn_handDiscard.png": "v4h_discard.png",
    "Special 32x32.jpg": "v4h_special.png",
    "Talavera v2.jpg": "v4h_bg_allies.jpg", "Bataille_de_Marengo v2.jpg": "v4h_bg_french.jpg", "Eylau_cemetery _attack.jpg": "v4h_bg_special.jpg",
}
os.makedirs(out, exist_ok=True)
for f, n in MAP.items():
    p = os.path.join(src, f)
    if n.endswith(".jpg"): shutil.copyfile(p, os.path.join(out, n))
    else:   # a JPEG has no transparency; its sRGB profile is dropped (the package's lossless check would see oxipng change it)
        im = Image.open(p).convert("RGB" if f.endswith(".jpg") else "RGBA"); im.info.pop("icc_profile", None); im.save(os.path.join(out, n))
    print(n)
