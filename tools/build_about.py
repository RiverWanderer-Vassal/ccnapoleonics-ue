# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The About screen (art/about.png): the base game box at the top with the seven expansion boxes fanned out behind it,
the Commands & Colors: Napoleonics logotype (as on the 2026 combat tables player aid) and the credits.
python3 build_about.py <boxes dir> <out.png> <version>
<boxes dir> holds bgg_base.jpg, bgg_exp1.jpg … bgg_exp7.jpg (box covers, GMT Games) and logo_ccn.png (the logotype as
an alpha mask). GMT art: kept out of the repo (art_src/boxes is git-ignored)."""
import sys, os, math
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np

src, out, ver = sys.argv[1], sys.argv[2], sys.argv[3]
W, H = 900, 640
NAVY, NAVY2, GOLD, CREAM = (16, 28, 64), (38, 58, 112), (217, 165, 32), (246, 236, 214)

# background: GMT navy, lighter at the top, a gold rule frame
bg = Image.new('RGB', (W, H), NAVY)
px = np.zeros((H, W, 3), float)
for c in range(3):
    px[..., c] = np.linspace(NAVY2[c], NAVY[c], H)[:, None]
yy, xx = np.mgrid[0:H, 0:W]
glow = np.exp(-(((xx - W / 2) / 360.0) ** 2 + ((yy - 190) / 220.0) ** 2)) * 38   # soft light behind the boxes
px = np.clip(px + glow[..., None], 0, 255)
bg = Image.fromarray(px.astype(np.uint8)).convert('RGBA')

def box(name, h):
    im = Image.open(os.path.join(src, name)).convert('RGBA')
    w = round(im.width * h / im.height)
    im = im.resize((w, h), Image.LANCZOS)
    d = ImageDraw.Draw(im); d.rectangle((0, 0, w - 1, h - 1), outline=(0, 0, 0, 160), width=1)
    return im

def place(canvas, im, cx, cy, angle):
    """Paste a box rotated by angle (degrees, + = clockwise lean) centred at (cx, cy), with a soft shadow."""
    r = im.rotate(-angle, resample=Image.BICUBIC, expand=True)
    sh = Image.new('RGBA', r.size, (0, 0, 0, 0)); a = r.split()[3].point(lambda v: int(v * 0.55))
    sh.putalpha(a); sh = sh.filter(ImageFilter.GaussianBlur(7))
    canvas.alpha_composite(sh, (int(cx - r.width / 2 + 6), int(cy - r.height / 2 + 9)))
    canvas.alpha_composite(r, (int(cx - r.width / 2), int(cy - r.height / 2)))

# the fan: expansions 1–7 from left to right, pivoting about a point below the base box, outermost first so each
# nearer box overlaps the one outside it
fan = Image.new('RGBA', (W, H), (0, 0, 0, 0))
pivot = (W / 2, 440)                       # well below the base box: the boxes splay out like a hand of cards
angles = [-54, -36, -18, 0, 18, 36, 54]    # exp4 stands straight up behind the base game, its title above it
order = sorted(range(7), key=lambda i: -abs(angles[i]))
for i in order:
    a = angles[i]
    im = box('bgg_exp%d.jpg' % (i + 1), 206)
    rad = 318
    cx = pivot[0] + rad * math.sin(math.radians(a)); cy = pivot[1] - rad * math.cos(math.radians(a))
    place(fan, im, cx, cy, a)
# fade the fan out above the logotype
fa = np.array(fan); ramp = np.clip((332 - np.arange(H)) / 34.0, 0, 1)
fa[..., 3] = (fa[..., 3] * ramp[:, None]).astype(np.uint8); fan = Image.fromarray(fa)
bg.alpha_composite(fan)
# the base game in front
place(bg, box('bgg_base.jpg', 232), W / 2, 210, 0)

# logotype in cream, below the boxes
logo = Image.open(os.path.join(src, 'logo_ccn.png')).split()[3]
lh = 104; lw = round(logo.width * lh / logo.height)
logo = logo.resize((lw, lh), Image.LANCZOS)
lay = Image.new('RGBA', (lw, lh), CREAM + (0,)); lay.putalpha(logo)
shadow = Image.new('RGBA', (lw, lh), (0, 0, 0, 0)); shadow.putalpha(logo.point(lambda v: int(v * 0.7))); shadow = shadow.filter(ImageFilter.GaussianBlur(2))
ly = 334
bg.alpha_composite(shadow, ((W - lw) // 2 + 2, ly + 2)); bg.alpha_composite(lay, ((W - lw) // 2, ly))

d = ImageDraw.Draw(bg)
serif = '/usr/share/fonts/truetype/freefont/FreeSerifItalic.ttf'
sans = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
def centred(text, y, font, fill):
    w = d.textlength(text, font=font); d.text(((W - w) / 2, y), text, font=font, fill=fill)
centred('Ultimate Edition for Vassal  ·  v%s' % ver, 446, ImageFont.truetype(serif, 26), GOLD)
d.line((250, 486, 650, 486), fill=GOLD + (160,), width=1)
small = ImageFont.truetype(sans, 13)
lines = ['Standard, EPIC and Grand Battles  ·  11 languages',
         'Game design: Richard Borg  ·  Published by GMT Games',
         'Unofficial: not a GMT product, and not endorsed by GMT Games or Richard Borg.',
         'Game and box art © GMT Games, used with GMT’s permission for Vassal modules.']
for k, t in enumerate(lines):
    centred(t, 496 + k * 21, small, CREAM)   # (about_version.py repaints these lines too)
d.rectangle((6, 6, W - 7, H - 7), outline=GOLD, width=2)
bg.convert('RGB').save(out, optimize=True)
print('wrote', out, bg.size)
