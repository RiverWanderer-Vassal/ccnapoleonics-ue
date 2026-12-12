#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Automatic checks of the figure cut-outs (fig_*) made from the 2026 card stickers (Mark, 11 Nov 2026: background left
in the crook of an arm, a lower leg lost, cream trousers eaten). For each sticker, at the sticker's own resolution:
  pocket   background-coloured pixels (exact sky or sand) left inside the figure in a patch of 6 px or more
  feet     the figure's lowest drawn pixel (outline or uniform, in the parts kept) missing from the cut-out: per column,
           the cut-out's bottom more than 3 px above the drawing's
  legs     drawn pixels in the lower 40% of the figures (clearly not background) left out of the cut-out (over 1%)
  holes    holes in the cut-out (enclosed by figure) made mostly of ground-mark pixels (cutouts.ground_marks)
  vs_prev  the lower 40% of the cut-out covering less than 90% of the previous cut-out's (when one is given)
python3 figure_qa.py <arc dir> <arc_art dir> [<previous art dir>]   prints one line per sticker, flags first
"""
import os, sys, glob
import numpy as np
from PIL import Image
from scipy import ndimage
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import cutouts, sticker_icons


def source(name, arc, arc_art):
    for d in (arc_art, arc):
        p = os.path.join(d, name + '.png')
        if os.path.exists(p): return p


def check(name, arc, arc_art, prev=None):
    code = name.split('_', 1)[1]
    a = np.asarray(Image.open(source(name, arc, arc_art)).convert('RGB')).astype(float)
    m, _, _ = sticker_icons.find(a, code, arc)
    if m is not None: a, _ = sticker_icons.paint_out(a, m)
    fig = np.asarray(cutouts.cutout_flat(Image.fromarray(a.astype(np.uint8)), name=name, keep_frame=True))
    al = fig[..., 3] > 127
    a = a.astype(int)
    H, W = a.shape[:2]
    top, _ = cutouts.strip_top_row(a)
    pal = cutouts.flat_palette(a, top)
    d, _ = cutouts.flat_distance_split(a, pal, top)
    flags = []
    # pocket: exact background colour kept
    exact = (d <= 2) & al
    lab, n = ndimage.label(exact)
    sizes = ndimage.sum(exact, lab, range(1, n + 1)) if n else []
    big = [int(s) for s in sizes if s >= 6]
    if big: flags.append('pocket %s px' % '+'.join(map(str, sorted(big, reverse=True)[:4])))
    # drawn pixels: clearly not background, in parts connected to what was kept
    # drawn: clearly not background, inside the figures' silhouette (so not the strip's edge or lettering, and not a
    # loose ground mark), above the strip
    marks = cutouts.ground_marks(a, top)
    # and the grass tufts cutout_flat takes off (sand-hued shades 2 px or more off the figure)
    M = np.zeros((H, W), bool)
    for c in cutouts.FLAT_BG[1:]:
        c = np.array(c, float); kk = (a * c).sum(2) / (c * c).sum()
        M |= (kk >= 0.70) & (kk <= 0.97) & (np.abs(a - kk[..., None] * c).max(2) <= 6)
    M[:int(H * 0.5)] = False
    marks |= M & (ndimage.distance_transform_edt(~(al & ~M)) >= 2)
    drawn = (d > cutouts.FLAT_EDGE) & ~marks & cutouts.silhouette((d <= cutouts.FLAT_TOL) | marks, top)
    # ground-mark coloured pixels the cut took out from inside the figures' outline (a khaki or sand-shaded part of a
    # uniform would show here)
    holes = ndimage.binary_fill_holes(al) & ~al
    hl, hn = ndimage.label(holes)
    bad = [int((hl == i).sum()) for i in range(1, hn + 1) if (hl == i).sum() >= 10 and (marks[hl == i]).mean() > 0.5]
    if bad: flags.append('holes punched by ground marks: %s px' % '+'.join(map(str, bad)))
    drawn[max(0, top - 1):] = False
    # only drawing joined to what was kept (a separate ground shadow or tuft is not the figure)
    lab, n = ndimage.label(drawn, structure=np.ones((3, 3)))
    ids = np.unique(lab[al & drawn]); drawn &= np.isin(lab, ids[ids > 0])
    ys, xs = np.where(al)
    if not len(ys): return ['EMPTY']
    y0, y1 = ys.min(), ys.max()
    lower = np.zeros_like(al); lower[int(y1 - 0.4 * (y1 - y0)):, :] = True
    lost = drawn & ~al & lower
    # feet: per column bottom
    miss = 0
    for x in range(W):
        dy = np.where(drawn[:, x])[0]; ay = np.where(al[:, x])[0]
        if len(dy) and dy.max() > y0 + 0.6 * (y1 - y0):
            if not len(ay) or ay.max() < dy.max() - 3: miss += 1
    if miss >= 2: flags.append('feet: %d columns' % miss)
    share = lost.sum() / max(1, (drawn & lower).sum())
    if share > 0.01: flags.append('legs: %.1f%% of drawn px lost' % (100 * share))
    if prev:
        p = os.path.join(prev, 'fig_%s.png' % name)
        if os.path.exists(p):
            new = Image.open(prev and p).convert('RGBA')
            cur = Image.fromarray(fig).crop(Image.fromarray(fig).getbbox())
            new = new.resize(cur.size, Image.LANCZOS)
            pa = np.asarray(new)[..., 3] > 127; ca = np.asarray(cur)[..., 3] > 127
            h = ca.shape[0]; lo = slice(int(h * 0.6), h)
            if pa[lo].sum() and ca[lo].sum() < 0.9 * pa[lo].sum():
                flags.append('vs_prev: lower part %.0f%% of previous' % (100 * ca[lo].sum() / pa[lo].sum()))
    return flags


if __name__ == '__main__':
    arc, arc_art = sys.argv[1], sys.argv[2]
    prev = sys.argv[3] if len(sys.argv) > 3 else None
    names = sorted(set(os.path.basename(f)[:-4] for f in glob.glob(os.path.join(arc, '*_*.png')) + glob.glob(os.path.join(arc_art, '*_*.png'))))
    nflag = 0
    for nm in names:
        f = check(nm, arc, arc_art, prev)
        nflag += bool(f)
        print('%s\t%s' % (nm, '; '.join(f) if f else 'ok'))
    print('flagged %d of %d' % (nflag, len(names)))
