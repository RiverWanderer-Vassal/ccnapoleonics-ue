#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The 2026 sticker icons (Light Infantry bugle, Grenadier grenade, Heavy Cavalry helmet, Horse Artillery horse head):
found on a sticker and painted out, so the figure cut-outs (fig_*) are made from a sticker without its icon (Mark,
11 Nov 2026: the figures kept a faint ring where the old clean-up removed the bugle).

The icons are flat, solid prints, the same on every army's stickers. Their shapes are taken at build time from the ARC
crops themselves (GMT art is not stored in the repo): TEMPLATES names a sticker and a box holding each icon clear of the
figures. find() matches each template's dark shape (and its mirror image) over the sticker's dark pixels in its top
60%, at scales 0.6-1.5, by intersection over union (FFT correlation), and returns the icon's pixel mask where the best
match is close. paint_out() fills
the mask, grown by 2 px, with the sticker's own flat sky and sand colours, from the nearest such pixel in the same row,
so the background runs on unbroken and the cut-out sees no trace of the icon.

  python3 sticker_icons.py <arc dir> <out dir>   writes <out>/<name> with the icon painted out, and lists what it found
"""
import os, sys, glob
import numpy as np
from PIL import Image
from scipy import ndimage
from scipy.signal import fftconvolve

# icon: (sticker, box x0 y0 x1 y1 on it, units that carry it)
TEMPLATES = {
    'bugle': ('fre_LT.png', (128, 4, 185, 50), ('LT', 'GLT', 'YG', 'RL', 'GRZ')),
    'grenade': ('fre_GR.png', (138, 4, 185, 70), ('GR', 'GG', 'OG')),
    'helmet': ('fre_HC.png', (0, 4, 50, 70), ('HC', 'CU', 'GHC', 'GCU')),
    'horse': ('brit_HA.png', (95, 4, 175, 80), ('HA', 'GHA', 'RA')),
}
BG_SKY = (199, 234, 251)
MIN_IOU = 0.5      # the icon's dark shape against the sticker's dark pixels, for a match


def background(a):
    """Pixels of the sticker's flat sky and sand (the most common light colours)."""
    from collections import Counter
    c = Counter(map(tuple, a.reshape(-1, 3).astype(int)))
    flats = [np.array(k) for k, n in c.most_common(8) if sum(k) > 450 and n > 200]
    m = np.zeros(a.shape[:2], bool)
    for f in flats: m |= (np.abs(a.astype(int) - f).max(2) <= 4)
    return m, flats


_cache = {}
def template(name, arc):
    if name in _cache: return _cache[name]
    src, box, units = TEMPLATES[name]
    a = np.asarray(Image.open(os.path.join(arc, src)).convert('RGB')).astype(int)
    if a.shape[0] > 300:   # a 600 dpi GMT print sticker: the boxes are on the ARC crops, about 190 px high
        f = a.shape[0] / 190.0; box = tuple(int(round(v * f)) for v in box)
    bgm, _ = background(a)
    t = a[box[1]:box[3], box[0]:box[2]]
    m = ~bgm[box[1]:box[3], box[0]:box[2]]
    # the icon: the largest non-background blob in the box (its anti-aliased rim included)
    lab, n = ndimage.label(m)
    sizes = ndimage.sum(m, lab, range(1, n + 1))
    m = lab == (int(np.argmax(sizes)) + 1)
    m = ndimage.binary_fill_holes(m)
    ys, xs = np.where(m)
    t = t[ys.min():ys.max() + 1, xs.min():xs.max() + 1]; m = m[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    _cache[name] = (t.astype(float), m)
    return _cache[name]


def dark(a):
    a = a.astype(float)
    lum = (a[..., 0] * 3 + a[..., 1] * 6 + a[..., 2]) / 10
    return (lum < 80) & (a.max(-1) - a.min(-1) < 60)


def match(D, T):
    """(IoU, y, x): the best placement of the icon's dark shape T over the sticker's dark pixels D, scored by
    intersection over union within T's box (FFT correlations): a hat or a coat is dark too, but not in the icon's shape."""
    H, W = D.shape; h, w = T.shape
    if h > H or w > W: return 0.0, 0, 0
    Df = D.astype(float); Tf = T.astype(float)
    inter = fftconvolve(Df, Tf[::-1, ::-1], mode='valid')
    dbox = fftconvolve(Df, np.ones((h, w)), mode='valid')
    iou = inter / np.maximum(Tf.sum() + dbox - inter, 1)
    y, x = np.unravel_index(np.argmax(iou), iou.shape)
    return float(iou[y, x]), int(y), int(x)


def find(a, code, arc):
    """The icon's mask on sticker a (H x W x 3) for a unit type code, or None; with the match's IoU and placement."""
    H, W = a.shape[:2]
    D = dark(a[: int(H * 0.6)])
    best = (0.0, None)
    for name, (src, box, units) in TEMPLATES.items():
        if code not in units: continue
        t0, m0 = template(name, arc)
        T0 = dark(t0) & m0
        for flip in (False, True):
            Tf = T0[:, ::-1] if flip else T0
            for k in np.arange(0.6, 1.51, 0.05):
                h = max(4, int(round(Tf.shape[0] * k))); w = max(4, int(round(Tf.shape[1] * k)))
                T = np.asarray(Image.fromarray(Tf.astype(np.uint8) * 255).resize((w, h), Image.BILINEAR)) > 127
                sc, y, x = match(D, T)
                if sc > best[0]:
                    Mf = m0[:, ::-1] if flip else m0   # the whole icon (the grenade's flame too), same box as T
                    M = np.asarray(Image.fromarray(Mf.astype(np.uint8) * 255).resize((w, h), Image.BILINEAR)) > 127
                    best = (sc, (name, flip, k, y, x, M))
    if best[1] is None or best[0] < MIN_IOU: return None, best[0], None
    name, flip, k, y, x, T = best[1]
    mask = np.zeros((H, W), bool); mask[y:y + T.shape[0], x:x + T.shape[1]] = T
    # the whole printed icon: the template's shape where it matched, and the non-background pixels within 3 px of it
    # (its anti-aliased rim), in its box
    bgm, _ = background(a)
    box = np.zeros((H, W), bool); box[max(0, y - 4):y + T.shape[0] + 4, max(0, x - 4):x + T.shape[1] + 4] = True
    mask = (ndimage.binary_dilation(mask, iterations=3) & ~bgm & box) | mask
    return mask, best[0], (name, flip, round(float(k), 2), x, y)


def paint_out(a, mask):
    """Fill mask (grown by 2 px) with the flat background colour of the nearest background pixel in the same row."""
    a = a.copy()
    bgm, _ = background(a)
    m = ndimage.binary_dilation(mask, iterations=2)
    H, W = m.shape
    for y in np.where(m.any(1))[0]:
        good = np.where(bgm[y] & ~m[y])[0]
        if not len(good): continue
        for x in np.where(m[y])[0]:
            j = good[np.argmin(np.abs(good - x))]
            a[y, x] = a[y, j]
    return a, m


if __name__ == '__main__':
    arc, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    for f in sorted(glob.glob(os.path.join(arc, '*_*.png'))):
        code = os.path.basename(f)[:-4].split('_', 1)[1]
        a = np.asarray(Image.open(f).convert('RGB')).astype(float)
        mask, sc, info = find(a, code, arc)
        if '--all' in sys.argv and mask is None and not any(code in u for _, _, u in TEMPLATES.values()): continue
        if mask is None:
            if any(code in u for _, _, u in TEMPLATES.values()): print('NO ICON FOUND', os.path.basename(f), round(sc, 2))
            continue
        b, m = paint_out(a, mask)
        Image.fromarray(b.astype(np.uint8)).save(os.path.join(out, os.path.basename(f)))
        print(os.path.basename(f), info, 'IoU %.2f' % sc, 'px', int(m.sum()))
