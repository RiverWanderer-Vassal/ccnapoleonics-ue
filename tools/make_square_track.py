# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The Infantry in Square Track's slots from the CCN rule book (Mark, 6 Dec 2026: "please use the games square track art
from the base, epic or grand battles rule book - colour adjusted for lead army on each side").

python3 tools/make_square_track.py <CCN_Rulebook_6th-Printing.pdf> art
Finds the rule book's picture of the track (page "Infantry in Square Track and Counters", the wide image of four card
slots on the blue board), cuts its four slots (SQUARE 1 to 4, a dashed marker place in each) and writes
art/sqtrack_slot_<n>.png for n = 1..6 (5 and 6, for Epic and Grand Battles, are slot 4 with its number redrawn) and
art/sqtrack_board.png (a patch of the board's blue). The module turns them on their side and tints the blue to each
side's lead army (GamePanel.LeaderColumn).
"""
import sys, io
import fitz
from PIL import Image, ImageDraw, ImageFont

pdf, out = sys.argv[1], sys.argv[2]
d = fitz.open(pdf)
best = None
for p in d:
    if 'square track' not in p.get_text().lower(): continue
    for im in p.get_images(full=True):
        info = d.extract_image(im[0])
        w, h = info['width'], info['height']
        if w > 2.4 * h and w >= 1200 and (best is None or w > best.width): best = Image.open(io.BytesIO(info['image'])).convert('RGB')
if best is None: sys.exit('no square track picture found in ' + pdf)
im = best
W, H = im.size
# the slots' edges along a line through their pale lower part, and the top and bottom along a slot's middle
row = [sum(im.getpixel((x, int(H * 0.7)))) > 500 for x in range(W)]
xs = [x for x in range(1, W) if row[x] != row[x - 1]]
col = [sum(im.getpixel((xs[0] + 40, y))) > 300 for y in range(H)]
y0 = next(y for y in range(H) if col[y]); y1 = H - 1 - next(y for y in range(H) if col[H - 1 - y])
slots = [(xs[i], y0, xs[i + 1], y1 + 1) for i in range(0, min(len(xs) - 1, 8), 2)]
assert len(slots) == 4, slots
for n, box in enumerate(slots, 1): im.crop(box).save(f'{out}/sqtrack_slot_{n}.png')
s4 = im.crop(slots[3]); sw, sh = s4.size
font = None
for f in ['/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf', '/Library/Fonts/Times New Roman Bold.ttf']:
    try: font = ImageFont.truetype(f, int(sh * 0.075)); break
    except OSError: pass
yellow = s4.getpixel((int(sw * 0.75), int(sh * 0.02) + 6))
for n in (5, 6):
    s = s4.copy(); dr = ImageDraw.Draw(s)
    nb = (int(sw * 0.86), int(sh * 0.012) + 4, int(sw * 0.97), int(sh * 0.095))   # the number in the yellow band
    dr.rectangle(nb, fill=yellow)
    t = str(n); tw = dr.textlength(t, font=font)
    dr.text((nb[0] + (nb[2] - nb[0] - tw) / 2, nb[1] - int(sh * 0.006)), t, fill=(20, 20, 20), font=font)
    # the dashed marker place's faint "SQUARE 4": its number redrawn too
    pb = (int(sw * 0.289), int(sh * 0.519), int(sw * 0.33), int(sh * 0.557))
    bg = s4.getpixel((pb[0] - 2, pb[3] + 6)); dr.rectangle(pb, fill=bg)
    try: f2 = ImageFont.truetype(font.path, int(sh * 0.034))
    except Exception: f2 = font
    dr.text((pb[0] + 1, pb[1] - 1), t, fill=(168, 170, 182), font=f2)
    s.save(f'{out}/sqtrack_slot_{n}.png')
im.crop((2, 2, 22, 22)).save(f'{out}/sqtrack_board.png')
print('square track slots', [b for b in slots], 'from', pdf)
