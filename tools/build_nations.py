# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Unit art from the sticker sources, for every army (the base game's included): mini blocks (tools/blocks.py), labels
and figure cut-outs.
python3 build_nations.py [--minis-only] <dir>:arc26|hq|arc ... <out dir>
  Sources in order of preference, first wins per unit (docs/handover.md, "Sticker sources"):
    art_src/arc_art:arc26  the artillery, full width (tools/stitch_artillery.py)
    art_src/arc:arc26      every other unit, cut from the 2026 Army Reference Cards (tools/arc_stickers.py), frame trimmed
    art_src/hq2:hq         the older HQ stickers (about 94 px, 1 px frame)
    art_src/hq:arc         the older ARC crops (about 191 px, 4 px frame kept)
  A unit in none of them keeps what build_art.py made from the v4 HQ images (the French Leader: the 2026 card prints a
  different, blurred picture).
  --minis-only writes only the mini_*.png block pictures.

Labels (label_*): the sticker at one scale for every army, LABEL_PX_PER_MM, so labels compare as the stickers do
(16 mm infantry, 20 mm cavalry, 26 x 20 mm artillery, 20 x 26 mm Leaders); one Lanczos resize from the source, never
up (a source smaller than that stays at its own size), proportions kept.
Figures (fig_*): cut from the source at its own resolution, with its icon (bugle, grenade, helmet, horse head) painted
out first (tools/sticker_icons.py) and masked out of the cut-out, so no trace of it is left; written at twice the
label's scale, as before. The 2026 card stickers (arc26) are flat-colour art and are cut by colour (cutouts.cutout_flat:
enclosed sky and sand pockets removed, cream trousers kept, feet on the name strip kept); the older sources keep the
edge-connected cut (cutouts.cutout)."""
import sys, os, glob, importlib.util
import numpy as np
from PIL import Image
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, here)
import blocks, sticker_icons
MINIS_ONLY = '--minis-only' in sys.argv
if MINIS_ONLY: sys.argv.remove('--minis-only')
def load(name):
    spec = importlib.util.spec_from_file_location(name, os.path.join(here, name + '.py')); m = importlib.util.module_from_spec(spec)
    return spec, m
spec, cut = load('cutouts'); spec.loader.exec_module(cut)
OUT = sys.argv[-1]
SOURCES = [a.rsplit(':', 1) for a in sys.argv[1:-1]]
NATION = blocks.NATION; ARM = blocks.ARM
FRAME = {'arc26': 0, 'hq': 1, 'arc': 4}   # px of printed frame each kind of source still carries
LABEL_PX_PER_MM = 6
STICKER_MM = {'inf': (16, 16), 'cav': (20, 20), 'art': (26, 20), 'ldr': (20, 26)}   # the face less a 1 mm border
# the icon templates come from the 2026 card stickers (the first arc26 source holding them)
ICONS = next((d for d, m in SOURCES if m == 'arc26' and os.path.exists(os.path.join(d, 'fre_LT.png'))), None)

n = 0
seen = set(); todo = []
for d, mode in SOURCES:
    for f in sorted(glob.glob(os.path.join(d, '*_*.png'))):
        k = os.path.basename(f)
        if k in seen: continue
        seen.add(k); todo.append((f, mode))
for f, mode in todo:
    nat, code = os.path.basename(f)[:-4].split('_', 1)
    if nat not in NATION or code not in ARM: print('skip', f); continue
    b = FRAME[mode]
    blocks.block(f, ARM[code], nat, os.path.join(OUT, 'mini_%s_%s.png' % (nat, code)), crop=b)
    n += 1
    if MINIS_ONLY: continue
    im = Image.open(f).convert('RGB')
    im = im.crop((b, b, im.width - b, im.height - b))
    # label: true scale, one resize, never up
    mw, mh = STICKER_MM[ARM[code]]
    k = min(1.0, min(mw * LABEL_PX_PER_MM / im.width, mh * LABEL_PX_PER_MM / im.height))
    lab = im.resize((round(im.width * k), round(im.height * k)), Image.LANCZOS) if k < 1 else im
    lab.save(os.path.join(OUT, 'label_%s_%s.png' % (nat, code)))
    # figure: the icon painted out of the source, then cut out at the source's resolution
    a = np.asarray(im).astype(float)
    mask = None
    if ICONS:
        mask, _, _ = sticker_icons.find(a, code, ICONS)
        if mask is not None:
            a, mask = sticker_icons.paint_out(a, mask)
    src = Image.fromarray(a.astype(np.uint8))
    if mode == 'arc26':   # flat-colour 2026 art: background by colour, enclosed pockets too; feet on the strip kept
        fig = cut.cutout_flat(src, out_scale=2 * k, name='%s_%s' % (nat, code))   # the painted-out icon is background colour now
    else:
        # drop the name strip before cutting out: the first row from 60% height down that is mostly the strip's colour
        c = np.asarray(src).astype(int); H = c.shape[0]; top = H
        foot = np.concatenate([c[H - 3, 2:c.shape[1] // 8], c[H - 3, -c.shape[1] // 8:-2]])
        strip = np.median(foot, axis=0)
        if (strip.max() - strip.min()) > 70 and np.abs(foot - strip).sum(1).mean() < 30:   # a coloured name strip
            for y in range(int(H * 0.6), H):
                if np.mean(np.abs(c[y, 2:-2] - strip).sum(1) < 60) > 0.5: top = y; break
        cut_at = max(1, top - 1)
        fm = mask[:cut_at] if mask is not None else None
        fig = cut.cutout(src.crop((0, 0, c.shape[1], cut_at)), bright_edges=(mode != 'hq'), out_scale=2 * k, mask=fm)
    fig.save(os.path.join(OUT, 'fig_%s_%s.png' % (nat, code)))
print('built', n)
