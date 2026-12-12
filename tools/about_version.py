# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Stamp the module version on the About screen (Mark, 5 Nov 2026: the About version follows every release).

python3 tools/about_version.py <about.png in> <about.png out> <version>
build_about.py draws "Ultimate Edition · v<version>" into the picture, and its sources (the box covers) are not kept
here. Its background is computed (a vertical navy gradient with a soft glow), so this repaints only the band of that
line, exactly as build_about.py made it, and draws the line again with the new version. Nothing else is touched; the
result is PNG (lossless).
"""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

src, out, ver = sys.argv[1], sys.argv[2], sys.argv[3]
CREDITS = ['Standard, EPIC and Grand Battles  ·  11 languages',
           'Game design: Richard Borg  ·  Published by GMT Games',
           'Unofficial: not a GMT product, and not endorsed by GMT Games or Richard Borg.',
           'Game and box art © GMT Games, used with GMT’s permission for Vassal modules.']
W, H = 900, 640
NAVY, NAVY2, GOLD = (16, 28, 64), (38, 58, 112), (217, 165, 32)
Y0, Y1, X0, X1 = 438, 482, 12, W - 12   # the version line's band: below the logotype, above the gold rule at 486

im = Image.open(src).convert('RGB')
assert im.size == (W, H), im.size
px = np.zeros((H, W, 3), float)
for c in range(3):
    px[..., c] = np.linspace(NAVY2[c], NAVY[c], H)[:, None]
yy, xx = np.mgrid[0:H, 0:W]
glow = np.exp(-(((xx - W / 2) / 360.0) ** 2 + ((yy - 190) / 220.0) ** 2)) * 38
bgarr = np.clip(px + glow[..., None], 0, 255).astype(np.uint8)
a = np.array(im)
# check the computed background matches the picture beside the text, so a different About picture is never painted over
side = np.abs(a[Y0:Y1, X0:200].astype(int) - bgarr[Y0:Y1, X0:200].astype(int)).max()
if side > 2:
    sys.exit('about_version: the About picture does not match build_about.py\'s background (%d); left as it is' % side)
a[Y0:Y1, X0:X1] = bgarr[Y0:Y1, X0:X1]
im = Image.fromarray(a)
d = ImageDraw.Draw(im)
f = ImageFont.truetype('/usr/share/fonts/truetype/freefont/FreeSerifItalic.ttf', 26)
t = ('for Vassal  ·  v%s' if ver.startswith('5.') else 'Ultimate Edition for Vassal  ·  v%s') % ver   # CCN 5.2 (5.x): no "Ultimate Edition" (Mark, 20 Nov 2026)   # the marketing name: About is the one place inside VASSAL it appears (Mark, 9 Nov 2026)
# letter-spaced (Mark, 15 Nov 2026: "separation is poor between e.g. ti and v0"): the italic's letters touch at 26 px, so
# each is set on its own with TRACK px more between them
TRACK = 1.6
def tracked_width(s):
    return sum(d.textlength(ch, font=f) for ch in s) + TRACK * (len(s) - 1)
x = (W - tracked_width(t)) / 2
for ch in t:
    d.text((x, 446), ch, font=f, fill=GOLD)
    x += d.textlength(ch, font=f) + TRACK
# the credits under the gold rule, as build_about.py sets them (repainted here too, so the About follows the names
# standard without the box covers: cc-ue-core docs/repo-standard.md, "Unofficial", Mark 9 Nov 2026)
CREAM = (246, 236, 214)
C0, C1 = 490, H - 10
a = np.array(im); a[C0:C1, X0:X1] = bgarr[C0:C1, X0:X1]; im = Image.fromarray(a); d = ImageDraw.Draw(im)
small = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', 13)
for k, line in enumerate(CREDITS):
    d.text(((W - d.textlength(line, font=small)) / 2, 496 + k * 21), line, font=small, fill=CREAM)
im.save(out)
print('About: v%s' % ver)
