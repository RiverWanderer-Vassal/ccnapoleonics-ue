#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The full-width artillery stickers (28 x 22 mm blocks, a 26 x 20 mm sticker), stitched (Mark, 11 Nov 2026: "take the
HQ (player aid) label, stitch in the best available alternative and then refine the stitched in part to make it seamless
with the player aid art").

The 2026 Army Reference Cards print each artillery sticker twice: in the Unit column as a square middle (sharp, about
187 px high), and on the block beside the range chart as the whole wide sticker (the same 2026 art, 210-245 px wide).
tools/arc_stickers.py cuts both (<arc>/<prefix>_<CODE>.png the whole sticker, <arc>/square/<prefix>_<CODE>.png the
middle). This script keeps the square middle as it is and adds the two side strips from the whole sticker:
  1. registration: the whole sticker is resized (one Lanczos resize) at the scale and offset where it best matches the
     square (normalised cross-correlation on the picture above the name band, scale searched in 0.25% steps);
  2. tone: none needed (the card prints both from one file: the flat colours are the same values); the strips' flat
     areas are set exactly to the square's sky, sand and band colours where the resize left them a shade off;
  3. seam: the square is laid over the strips with a 10 px cross-fade inside its edges;
  4. the name band: the square's band, where its lettering lines up with the whole sticker's, else the whole sticker's;
     the band's flat colour is evened across the join (one colour, as printed).
No stretching and no cropping of the picture: the result has the whole sticker's proportions at the square's scale.
Where the square does not match the whole sticker (match below MIN_MATCH: the column's square is the whole sticker squeezed, or redrawn with the figures
moved closer together), there is nothing to stitch: the whole sticker from the block face is used as it is, and if
the face lacks the square's 2026 icon (the French Horse Artillery's horse head), the icon is laid on it (graft_icon).

Usage: stitch_artillery.py <arc dir> <out dir> [--report <tsv>]
Writes <out>/<prefix>_<CODE>.png for every square/<prefix>_<CODE>.png that has a whole sticker beside it.
"""
import glob, os, sys
from collections import Counter
import numpy as np
from PIL import Image, ImageFilter

FEATHER = 10
MIN_MATCH = 0.95   # below this the square is not a crop of the whole sticker (some are redrawn for the column)


def grey(a):
    return a[..., 0] * 0.3 + a[..., 1] * 0.59 + a[..., 2] * 0.11


def ncc(a, b):
    a = a - a.mean(); b = b - b.mean()
    d = np.sqrt((a * a).sum() * (b * b).sum())
    return float((a * b).sum() / d) if d else 0.0


def band_top(a):
    """First row of the red name band from 60% height down (median of the middle half)."""
    h, w = a.shape[:2]
    mid = a[:, w // 4: 3 * w // 4]
    red = ((mid[..., 0] > 170) & (mid[..., 1] < 110) & (mid[..., 2] < 110)).mean(1)
    for y in range(int(h * 0.6), h):
        if red[y] > 0.6: return y
    return h


def register(sq, whole):
    """(scale, dx, dy, score): whole resized by scale and placed at (-dx, -dy) so its pixels under the square match it."""
    hs, ws = sq.shape[:2]
    top = band_top(sq) - 3
    s_g = grey(sq[:top].astype(float))
    hw, ww = whole.shape[:2]
    k0 = hs / float(hw)
    best = (-2, None)
    for k in np.arange(k0 * 0.94, k0 * 1.06, k0 * 0.0025):
        W = int(round(ww * k)); H = int(round(hw * k))
        if W < ws or H < hs - 6: continue
        r = np.asarray(Image.fromarray(whole).resize((W, H), Image.LANCZOS)).astype(float)
        g = grey(r)
        for dy in range(-4, max(-3, H - hs) + 5):
            for dx in range(0, W - ws + 1):
                y0 = dy
                if y0 < 0 or y0 + top > H: continue
                c = ncc(g[y0:y0 + top, dx:dx + ws][::2, ::2], s_g[::2, ::2]) if True else 0
                if c > best[0]: best = (c, (k, dx, dy, W, H))
    c, (k, dx, dy, W, H) = best
    # refine dx, dy at full resolution
    return k, dx, dy, W, H, c


def stitch(sq_path, whole_path, out_path):
    sq = np.asarray(Image.open(sq_path).convert('RGB')).astype(float)
    whole = np.asarray(Image.open(whole_path).convert('RGB'))
    hs, ws = sq.shape[:2]
    k, dx, dy, W, H, score = register(sq, whole)
    big = np.asarray(Image.open(whole_path).convert('RGB').resize((W, H), Image.LANCZOS)).astype(float)
    # the canvas: the whole sticker's width at the square's scale, the square's own height
    canvas = np.zeros((hs, W, 3))
    ys0 = dy
    part = big[max(0, ys0): ys0 + hs]
    if ys0 < 0:   # whole sticker starts lower than the square: pad its top row
        part = np.vstack([np.repeat(part[:1], -ys0, 0), part])
    if part.shape[0] < hs:
        part = np.vstack([part, np.repeat(part[-1:], hs - part.shape[0], 0)])
    canvas[:] = part[:hs]
    # tone: the card prints the square and the block face from one file, so their flat colours are the same values
    # (sky 199 234 251, sand 229 228 197 and 218 214 173, band 237 28 36): no colour fit is needed. The resize leaves
    # flat areas a little off their value near edges; strip pixels within 8 of a flat colour of the square are set to it,
    # so sky, sand and band run on unbroken
    flat = [np.array(c, float) for c, n in Counter(map(tuple, sq.reshape(-1, 3).astype(int))).most_common(4)]
    side = np.ones(W, bool); side[dx + FEATHER: dx + ws - FEATHER] = False
    for c in flat:
        m = (np.abs(canvas - c).max(2) <= 8) & side[None, :]
        canvas[m] = c
    fit = None
    # the square over the strips, cross-faded over FEATHER px inside its left and right edges
    wgt = np.ones(ws)
    ramp = (np.arange(FEATHER) + 0.5) / FEATHER
    if dx > 0: wgt[:FEATHER] = ramp
    if dx + ws < W: wgt[-FEATHER:] = ramp[::-1]
    canvas[:, dx:dx + ws] = canvas[:, dx:dx + ws] * (1 - wgt[None, :, None]) + sq * wgt[None, :, None]
    # the name band: one flat colour across the join (the square's band colour, measured on its plain red)
    bt = band_top(sq)
    band = canvas[bt:]
    sqb = sq[bt:]
    plain = (sqb[..., 0] > 170) & (sqb[..., 1] < 110) & (sqb[..., 2] < 110)
    col = np.median(sqb[plain], 0) if plain.any() else None
    if col is not None:
        bp = (band[..., 0] > 150) & (band[..., 1] < 130) & (band[..., 2] < 130)
        m = bp & side[None, :]
        band[m] = col
    out = Image.fromarray(np.clip(np.round(canvas), 0, 255).astype(np.uint8), 'RGB')
    out.save(out_path)
    return dict(scale=k, dx=dx, dy=dy, size=(W, hs), score=score, fit=fit, strips=(dx, W - dx - ws))


def graft_icon(sq, wa, name, arc):
    """A block face drawn without its 2026 icon (the French Horse Artillery's horse head): the square's icon, scaled by
    the two prints' heights, laid on the face at the same place relative to the sticker's centre and top. The icon is a
    flat silhouette, so its pixels are copied as they are (one resize)."""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import sticker_icons
    code = name[:-4].split('_', 1)[1]
    ms, _, _ = sticker_icons.find(sq, code, arc)
    mw, _, _ = sticker_icons.find(wa, code, arc)
    if ms is None or mw is not None: return wa, False
    k = wa.shape[0] / float(sq.shape[0])
    ys, xs = np.where(ms)
    box = (xs.min(), ys.min(), xs.max() + 1, ys.max() + 1)
    icon = Image.fromarray(sq[box[1]:box[3], box[0]:box[2]].astype(np.uint8))
    alpha = Image.fromarray((ms[box[1]:box[3], box[0]:box[2]] * 255).astype(np.uint8))
    w, h = round(icon.width * k), round(icon.height * k)
    icon = np.asarray(icon.resize((w, h), Image.LANCZOS)).astype(float)
    al = np.asarray(alpha.resize((w, h), Image.LANCZOS)).astype(float)[..., None] / 255
    cx = (box[0] + box[2]) / 2.0 - sq.shape[1] / 2.0
    x0 = int(round(wa.shape[1] / 2.0 + cx * k - w / 2.0)); y0 = int(round(box[1] * k))
    wa = wa.copy()
    wa[y0:y0 + h, x0:x0 + w] = wa[y0:y0 + h, x0:x0 + w] * (1 - al) + icon * al
    return wa, True


def main():
    arc, out = sys.argv[1], sys.argv[2]
    rep = sys.argv[sys.argv.index('--report') + 1] if '--report' in sys.argv else None
    os.makedirs(out, exist_ok=True)
    lines = ['file\tresult\tsquare\twhole\tscale\tdx\tdy\tsize\taspect\tmatch\tstrips L R']
    for sq in sorted(glob.glob(os.path.join(arc, 'square', '*.png'))):
        name = os.path.basename(sq); whole = os.path.join(arc, name)
        if not os.path.exists(whole): print('no whole sticker for', name); continue
        r = stitch(sq, whole, os.path.join(out, name))
        W, H = r['size']
        how = 'stitched'
        if r['score'] < MIN_MATCH:   # the square is redrawn for the column, not cut from the sticker: the whole one as is
            wa = np.asarray(Image.open(whole).convert('RGB')).astype(float)
            how = 'whole (square redrawn)'
            wa, grafted = graft_icon(np.asarray(Image.open(sq).convert('RGB')).astype(float), wa, name, arc)
            if grafted: how += ', icon from the square'
            Image.fromarray(wa.astype(np.uint8)).save(os.path.join(out, name))
            W, H = Image.open(whole).size
        line = '%s\t%s\t%dx%d\t%dx%d\t%.4f\t%d\t%d\t%dx%d\t%.3f\t%.3f\t%d %d' % (
            name, how, *Image.open(sq).size, *Image.open(whole).size, r['scale'], r['dx'], r['dy'], W, H, W / H, r['score'], *r['strips'])
        print(line); lines.append(line)
    if rep: open(rep, 'w').write('\n'.join(lines) + '\n')


if __name__ == '__main__':
    main()
