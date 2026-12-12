#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The Classic Vassal toolbar's icons and the Courier Rack (Mark, 28 Nov 2026: v4 players get "the model Epic v4 toolbar
layout"), copied from the Epic v4 module's images folder (public repo RiverWanderer-Vassal/ccnapoleonicsEpic, dist/images;
a copy is kept in iCloud CCUE/CCN/src/v4-toolbar-art and /mnt/project-files/ccn-ue-art/v4-toolbar) into art/ (git-ignored:
the portraits and card icons come from GMT art). Usage: tools/v4_toolbar_art.py <Epic v4 dist/images> art"""
import shutil, sys, os
from PIL import Image
src, out = sys.argv[1], sys.argv[2]
MAP = {   # Epic v4 file -> art name
    "script_yellow.png": "v4tb_notes.png", "icn_clipboard_invoice.png": "v4tb_aids.png", "Card deck.png": "v4tb_manifest.png",
    "icn_bricks.png": "v4tb_options.png", "icon-epiccards.png": "v4tb_cardpiles.png", "icon-courier rack.jpg": "v4tb_courier.png",
    "Wellington by Goya 32.png": "v4tb_allies.png", "Napoleon by David 32.jpg": "v4tb_french.png",
    "CCN dice1.png": "v4tb_dice1.png", "CCN dice2v2.png": "v4tb_dice2.png", "Icon_LOS.png": "v4tb_los.png",
    "Icon_LOS active.png": "v4tb_los_on.png", "icn_zoom.png": "v4tb_zoom.png", "icn_map.png": "v4tb_map.png",
    "courier rack.jpg": "v4tb_bg_courier.jpg",
    # the hand windows' toolbar, as Epic v4 (Mark, 29 Nov 2026: "epicv4 implements the hand/card management in v5")
    "Icon_AL_Square32.png": "v4tb_h_square_al.png", "Icon_FR_Square.png": "v4tb_h_square_fr.png",
    "Pensive Napoleon (RBM) 32x32.png": "v4tb_h_remind.png", "icn_hourglassHand.png": "v4tb_h_endturn.png",
    "icn_hand.png": "v4tb_h_special.png", "GMTCarddraw icon.jpg": "v4tb_h_drawcmd.png",
    "TacticianCardBack icon.jpg": "v4tb_h_drawtac.png", "Discard Command Card.jpg": "v4tb_h_discmd.png",
    "Icon_discard.png": "v4tb_h_distac.png", "icn_handDiscard.png": "v4tb_h_discard.png",
}
os.makedirs(out, exist_ok=True)
for f, n in MAP.items():
    p = os.path.join(src, f)
    if n.endswith(".jpg"): shutil.copyfile(p, os.path.join(out, n))
    else:   # a JPEG has no transparency; its sRGB profile is dropped (the package's lossless check would see oxipng change it)
        im = Image.open(p).convert("RGB" if f.endswith(".jpg") else "RGBA"); im.info.pop("icc_profile", None); im.save(os.path.join(out, n))
    print(n)
# the Card Piles window's background: the painting between the Epic Sideboard's two rows of printed card slots (Mark,
# 29 Nov 2026: "use a background image as in Epic"); the slots and the title band are left out, the window draws its own
im = Image.open(os.path.join(src, "Epic Sideboard.jpg")).convert("RGB"); im.info.pop("icc_profile", None)
im.crop((0, 236, im.width, 520)).save(os.path.join(out, "v4tb_bg_sideboard.jpg"), quality=95)
print("v4tb_bg_sideboard.jpg")
