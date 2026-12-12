# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Combat Tables aid, Note 5: add Cossacks (Mark, 18 Nov 2026: "cossacks are a kind of militia but this is a miss";
a 5th-printing fix, put in the module now).

Usage: python3 tools/aid_note5_cossacks.py <art folder> [regular.otf bold.otf]

Run after tools/build_aids.py. Rewrites Note 5 of aid_TABLES-1.png (300 dpi, 2550 x 3300) in place, in TeX Gyre Termes
(the printed face is Minion; Termes is sized to the original line's width).
No errata note is added (Mark, 18 Nov 2026: only where the aid already had one). Running it again gives the same result.
The note keeps its two lines, so nothing below it moves.
"""
import glob, os, sys
from PIL import Image, ImageDraw, ImageFont
import numpy as np

ART = sys.argv[1]
def font(name):
    for d in ['/usr/share/texmf/fonts/opentype/public/tex-gyre', '/usr/local/texlive/*/texmf-dist/fonts/opentype/public/tex-gyre',
              '/Library/TeX/Root/texmf-dist/fonts/opentype/public/tex-gyre', os.path.expanduser('~/Library/Fonts'), '/Library/Fonts']:
        for f in glob.glob(os.path.join(d, name)): return f
    sys.exit('font not found: %s (pass the regular and bold font files)' % name)
REG = sys.argv[2] if len(sys.argv) > 3 else font('texgyretermes-regular.otf')
BOLD = sys.argv[3] if len(sys.argv) > 3 else font('texgyretermes-bold.otf')

p = os.path.join(ART, 'aid_TABLES-1.png')
im = Image.open(p); mode = im.mode; im = im.convert('RGB')
if im.size != (2550, 3300): sys.exit('unexpected size %s' % (im.size,))
LAB, ORIG = 'Note 5:', ' Rifle Light, Grenzer, and militia type units do not hit on sabers in melee'
TEXT = 'Rifle Light, Grenzer, Cossack, and militia type units do not hit on sabers in melee except vs a lone leader.'
X0, LIMIT, TOP1, PITCH = 262, 1540, 2466, 51          # the note's left edge, the column's right edge, line 1's top, line pitch
for sz in range(30, 60):                               # the size whose line 1 matches the printed line's width (1264 px)
    r, b = ImageFont.truetype(REG, sz), ImageFont.truetype(BOLD, sz)
    if b.getlength(LAB) + r.getlength(ORIG) >= 1264: break
lines, cur = [], ''
for w in TEXT.split():
    t = (cur + ' ' + w).strip(); off = b.getlength(LAB + ' ') if not lines else 0
    if cur and off + r.getlength(t) > LIMIT - X0: lines.append(cur); cur = w
    else: cur = t
lines.append(cur)
if len(lines) != 2: sys.exit('Note 5 no longer fits two lines: %s' % lines)
d = ImageDraw.Draw(im)
d.rectangle((258, 2460, 1560, 2560), fill=im.getpixel((1000, 2512)))
asc = b.getbbox('N')[1]                                # the font's own space above a capital
ink = (20, 20, 20)
for i, l in enumerate(lines):
    y = TOP1 + i * PITCH - asc; x = X0
    if i == 0: d.text((x, y), LAB, font=b, fill=ink); x += b.getlength(LAB + ' ')
    d.text((x, y), l, font=r, fill=ink)
im.convert(mode).save(p)
print('Note 5:', lines)
