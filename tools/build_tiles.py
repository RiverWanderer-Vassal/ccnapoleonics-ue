# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Terrain tiles from GMT's printed tile sheets and Alessandro Crespi's tile art (Mark, 10 Nov 2026). Writes into art/
(git-ignored, GMT art): several pictures per terrain, tile_Hill.png, tile_Hill_2.png ..., which BoardCanvas cycles
through on each battlefield; the river pieces from the clean tile art.

python3 tools/build_tiles.py <sheets dir> <eps dir> <art dir>
  sheets: the scanned sheets (Dropbox CCN/_v6src: CCN_handover_2026-11-10.zip, handover/attachments): 40-47 base
          game, 20-21 Spanish Expansion; hexes ~324 px across, white (base) or dark (Spanish) cut lines.
  eps:    Crespi's tiles (Rivers-Straight-1sm.eps ...); needs Ghostscript and PyMuPDF.
"""
import sys, os, glob, math, subprocess, tempfile
from PIL import Image, ImageDraw
import numpy as np

W_OUT, H_OUT = 325, 375   # 2.5 x the module's 130 x 150
# which cut tiles make each terrain (sheet_index as cut below); the first is tile_X.png
PICK = {
    'tile_Hill': ['42_%02d' % i for i in range(15)] + ['47_%02d' % i for i in range(7)] + ['21_%02d' % i for i in range(6)] + ['44_07', '44_08'],
    'tile_Forest': ['40_%02d' % i for i in range(15)] + ['44_%02d' % i for i in range(7)] + ['21_%02d' % i for i in range(6, 10)],
    'tile_HillRugged': ['46_%02d' % i for i in range(9)] + ['44_10', '44_11'],
    'tile_Town': ['45_01', '45_00', '20_04'],
    'tile_TownWindmill': ['44_12'],
    'tile_SandQuarry': ['45_03'],
    'tile_WalledFarm': ['20_05', '20_02'],
}
EPS = {'tile_River': ['Rivers-Straight-1sm', 'Rivers-Straight-2sm', 'Rivers-Straight-3sm'], 'tile_RiverBend': ['Rivers-Curve-1sm'],
       'tile_RiverY': ['RiverBranchTile-2sm'], 'tile_RiverYRight': ['RiverBranchTile-1sm'], 'tile_RiverFord': ['RiverFordTile-1sm'],
       'tile_RiverBridge': ['BridgeTile-1sm'], 'tile_RiverEnd': ['RiverSourceTile-2sm']}

def runs(mask):
    ys = np.where(mask)[0]; out = []
    if len(ys) == 0: return out
    s = p = ys[0]
    for y in ys[1:]:
        if y != p + 1: out.append((s, p)); s = y
        p = y
    out.append((s, p)); return out

def hexmask(w, h, inset=1):
    m = Image.new('L', (w, h), 0)
    pts = [(w / 2 + (w / 2 / math.cos(math.radians(30)) - inset) * math.cos(math.radians(a)), h / 2 + (h / 2 - inset) * math.sin(math.radians(a))) for a in range(-90, 270, 60)]
    ImageDraw.Draw(m).polygon(pts, fill=255); return m

def cut_sheet(f):
    """Every whole hex on a sheet, found from its vertical cut lines; cut 3.5% inside the line (no pale rim)."""
    im = Image.open(f).convert('RGB'); a = np.asarray(im).astype(int)
    line = a.max(2) < 110 if os.path.basename(f).startswith('2') else (a.min(2) > 200)
    segs = []
    for x in range(2, a.shape[1] - 2):
        for s, e in runs(line[:, x - 1:x + 2].any(1)):
            if 160 < e - s < 215 and line[s:e, x].mean() > 0.6: segs.append((x, (s + e) / 2, e - s))
    segs.sort(); merged = []
    for sg in segs:
        if merged and abs(merged[-1][0] - sg[0]) <= 3 and abs(merged[-1][1] - sg[1]) < 20: continue
        merged.append(sg)
    W = 323.5; centres = []
    for x, yc, L in merged:
        for dx in (-W / 2, W / 2):
            cx = x + dx
            if any(abs(m[0] - (cx + dx)) < 8 and abs(m[1] - yc) < 20 for m in merged) and not any(abs(c[0] - cx) < 20 and abs(c[1] - yc) < 20 for c in centres): centres.append((cx, yc, L))
    out = {}
    for i, (cx, cy, L) in enumerate(sorted(centres, key=lambda c: (round(c[1] / 100), c[0]))):
        H = L * 2 * 0.965; Wd = H * math.sqrt(3) / 2
        t = im.crop((int(cx - Wd / 2), int(cy - H / 2), int(cx + Wd / 2), int(cy + H / 2))).resize((W_OUT, H_OUT), Image.LANCZOS)
        t.putalpha(hexmask(W_OUT, H_OUT)); out['%s_%02d' % (os.path.basename(f)[:2], i)] = t
    return out

def eps_tile(path):
    import pymupdf
    with tempfile.TemporaryDirectory() as d:
        pdf = os.path.join(d, 't.pdf')
        subprocess.run(['gs', '-q', '-dSAFER', '-dBATCH', '-dNOPAUSE', '-dEPSCrop', '-sDEVICE=pdfwrite', '-dDownsampleColorImages=false', '-sOutputFile=' + pdf, path], check=True)
        p = pymupdf.open(pdf)[0]; z = 400 / p.rect.height
        pm = p.get_pixmap(matrix=pymupdf.Matrix(z, z), alpha=True); png = os.path.join(d, 't.png'); pm.save(png)
        t = Image.open(png).convert('RGBA'); t.load()
    # 3% inside the art's soft edge, then the module's own hex mask: neighbouring river tiles meet with no pale seam
    t = t.crop(t.getchannel('A').point(lambda v: 255 if v > 250 else 0).getbbox())   # the art itself, not the empty page round it
    w, h = t.size; k = 0.03
    t = t.crop((int(w * k), int(h * k), int(w * (1 - k)), int(h * (1 - k)))).resize((W_OUT, H_OUT), Image.LANCZOS)
    t.putalpha(hexmask(W_OUT, H_OUT, inset=-6)); return t   # a hair past the hex edge, as the old tiles: the board's hex lines do not show through at the joins

if __name__ == '__main__':
    sheets, eps, art = sys.argv[1:4]
    cut = {}
    for f in sorted(glob.glob(os.path.join(sheets, '[24][0-7]_*tiles*.jpg'))): cut.update(cut_sheet(f))
    n = 0
    def save(t, base, i):
        global n
        for old in glob.glob(os.path.join(art, base + '_[0-9]*.png')) if i == 0 else []: os.remove(old)   # a rebuild replaces the old set
        t.info.pop('icc_profile', None)   # the scans' profile is plain sRGB: left out, so the packaging's lossless repack is pixel-identical
        t.save(os.path.join(art, base + ('.png' if i == 0 else '_%d.png' % (i + 1))), optimize=True); n += 1
    for base, ids in PICK.items():
        for i, k in enumerate([k for k in ids if k in cut]): save(cut[k], base, i)
    for base, names in EPS.items():
        for i, nm in enumerate(names):
            m = glob.glob(os.path.join(eps, '*' + nm + '.eps'))
            if m: save(eps_tile(m[0]), base, i)
    print('tiles written:', n)
