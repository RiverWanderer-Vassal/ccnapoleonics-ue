#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Cut the figure pictograms out of the HQ unit stickers: drop the sky/ground background,
the coloured bottom label strip and the small class icons, keeping only the figures."""
import sys, os, glob
import numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage

UP = 4   # work at 4x a label: thin legs and musket barrels survive the clean-up, and edges come out smooth

def cutout(path, bright_edges=False, out_scale=2.0, mask=None):
    """The figures cut out of a sticker, returned at out_scale x the sticker's size (default: twice, as for the 96 px
    labels). The work is done at about 4x a label (UP x the sticker: 4 for the ~96 px labels, 2 for the ~190 px 2026
    card stickers). mask: pixels (at the sticker's size) to leave out whatever they are, e.g. a painted-out icon."""
    im = Image.open(path).convert('RGBA') if isinstance(path, str) else path.convert('RGBA')
    UP = 4 if max(im.size) <= 160 else 2
    src_w, src_h = im.size
    im = im.resize((im.width * UP, im.height * UP), Image.LANCZOS)
    a = np.array(im).astype(int)
    h, w = a.shape[:2]
    rgb = a[..., :3]
    # 1) drop the bottom label strip: find the first row from the bottom third where the strip colour band starts
    strip = h
    for y in range(int(h * 0.62), h):
        row = rgb[y, int(w * .2):int(w * .8)]
        sat = row.max(1) - row.min(1)
        if np.mean(sat > 90) > 0.85 or np.mean(row.mean(1) < 60) > 0.8: strip = y; break
    rgb = rgb[:strip]; h = strip
    # per-row background colour, sampled from the sticker's left and right edges (sky gradient above, ground below)
    edge = np.concatenate([rgb[:, :4], rgb[:, -4:]], axis=1)          # h x 8 x 3
    rowbg = np.median(edge, axis=1)                                    # h x 3
    if bright_edges:
        # tightly framed stickers: figures touch the edges, so sample only the pale sky/sand edge pixels per row
        el = (edge[..., 0] * 3 + edge[..., 1] * 6 + edge[..., 2]) / 10
        es = edge.max(2) - edge.min(2)
        ok = (el > 150) & (es < 90)
        rb = np.full((h, 3), np.nan)
        for y in range(h):
            if ok[y].sum() >= 2: rb[y] = np.median(edge[y][ok[y]], axis=0)
        good = ~np.isnan(rb[:, 0])
        if good.any():
            ys = np.arange(h)
            for c in range(3): rb[:, c] = np.interp(ys, ys[good], rb[good, c])
            rowbg = rb
    # smooth over neighbouring rows so a figure touching the edge doesn't spoil a row's estimate
    k = 5 * UP
    pad = np.pad(rowbg, ((k, k), (0, 0)), mode='edge')
    rowbg = np.stack([np.median(pad[i:i + 2 * k + 1], axis=0) for i in range(h)])
    dist = np.sqrt(((rgb - rowbg[:, None, :]) ** 2).sum(2))
    light = dist < 34
    # ground that is lighter in the middle than at the edges: also match the ground colours of the lower rows
    ground = rowbg[int(h * 0.65):]
    gd = np.min(np.sqrt(((rgb[:, :, None, :] - ground[None, None, :, :]) ** 2).sum(3)), axis=2)
    light = light | ((gd < 26) & (np.arange(h)[:, None] > h * 0.45))
    # warm sand / earth in the lower half and pale sky in the upper half are background even when they differ from the
    # edge colour; neutral greys (trousers, gaiters, gun metal) are never background
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    lum = (r * 3 + g * 6 + b) / 10
    neutral = (np.abs(r - b) < 18) & (np.abs(r - g) < 18)
    sand = (r - b > 24) & (lum > 135) & (r - g < 45) & (np.arange(h)[:, None] > h * 0.42) & ~neutral
    sky = (b - r > 12) & (lum > 150) & (np.arange(h)[:, None] < h * 0.6) & ~neutral
    light = (light | sand | sky) & ~(neutral & (dist >= 16))
    # background = light pixels connected to the border
    lab, n = ndimage.label(light)
    border = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    bg = np.isin(lab, list(border))
    # enclosed pockets of sky/ground (between figures, behind guns): tinted pixels matching the background palette
    pal = rowbg[::3]
    pd = np.min(np.sqrt(((rgb[:, :, None, :] - pal[None, None, :, :]) ** 2).sum(3)), axis=2)
    sat = rgb.max(2) - rgb.min(2)
    pocket = (pd < 30) & (sat > 16)
    plab, pn = ndimage.label(pocket)
    if pn:
        psz = ndimage.sum(pocket, plab, range(1, pn + 1))
        big_p = np.zeros(pn + 1, bool); big_p[1:] = psz > h * w * 0.004
        bg = bg | big_p[plab]
    fg = ~bg
    fg = ndimage.binary_opening(fg, iterations=UP)
    fg = ndimage.binary_closing(fg, iterations=UP)
    lab2, n2 = ndimage.label(fg)
    if n2:
        sizes = ndimage.sum(fg, lab2, range(1, n2 + 1))
        keep = np.zeros(n2 + 1, bool)
        big = sizes.max()
        for i, s in enumerate(sizes, 1):
            ys, xs = np.where(lab2 == i)
            corner_icon = (ys.max() < h * 0.45 and s < big * 0.20) or (ys.max() < h * 0.48 and (xs.min() > w * 0.70 or xs.max() < w * 0.30) and s < big * 0.35)
            if bright_edges:
                thin = (ys.max() - ys.min()) < h * 0.04 and (xs.max() - xs.min()) > w * 0.15   # remnant of the name strip
                icon = s < big * 0.12 and ys.max() < h * 0.7 and (xs.min() > w * 0.66 or xs.max() < w * 0.34)
                corner_icon = corner_icon or thin or icon
            keep[i] = s > big * 0.03 and not corner_icon
        fg = keep[lab2]
    if mask is not None:
        mk = np.asarray(Image.fromarray(mask.astype(np.uint8) * 255).resize((src_w * UP, src_h * UP), Image.NEAREST)) > 0
        fg = fg & ~mk[:fg.shape[0], :fg.shape[1]]
    alpha = (fg * 255).astype(np.uint8)
    out = np.dstack([rgb.astype(np.uint8), alpha])
    o = Image.fromarray(out, 'RGBA')
    # soften the edge a little
    al = o.split()[3].filter(ImageFilter.GaussianBlur(0.6 * UP))
    o.putalpha(al)
    bb = o.getbbox()
    o = o.crop(bb) if bb else o
    k = out_scale / UP
    return o.resize((max(1, round(o.width * k)), max(1, round(o.height * k))), Image.LANCZOS)

if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    for f in sorted(glob.glob(os.path.join(src, 'label_*.png'))):
        o = cutout(f)
        o.save(os.path.join(out, os.path.basename(f).replace('label_', 'fig_')))
    print('figures:', len(glob.glob(os.path.join(out, 'fig_*.png'))))


# ---------------------------------------------------------------------------------------------------------------------
# Flat-colour stickers (the 2026 Army Reference Card crops; Mark, 11 Nov 2026: background left in the crook of an arm,
# a lower leg lost, cream trousers eaten by the sand). The 2026 art is printed in flat colours: the sky, the far and
# near sand and the name strip are each one exact value. So the background is found by colour, not by connection to
# the edge: every pixel within FLAT_TOL of a background colour, or of a blend of two of them (the horizon), is
# background wherever it is, enclosed pockets included, unless figure_pockets() finds it is a uniform painted in the
# sand's colours; anything further from all of them is figure. Edges get a soft alpha from
# the same distance and their colour is unmixed from the background, so no light halo is left. The name strip is
# background too: feet standing on it are kept, its lettering (well inside the strip) is dropped.

FLAT_TOL = 4       # max channel difference still counted as a background colour (the 2026 art is flat: the sand prints within 1-2; light cream and grey trousers come within 6-8 of it)
FLAT_EDGE = 30     # from FLAT_TOL to this the pixel is a blend of figure and background (soft alpha)


FLAT_BG = [(199, 234, 251), (229, 228, 197), (218, 214, 173)]   # the 2026 stickers' sky, far sand and near sand


def flat_palette(a, strip_top):
    """The background's flat colours: the 2026 sky and sands (the same values on every sticker of the cards; taking
    them from the sticker itself would also take a white uniform touching its edge), and the strip's own colour."""
    pal = [np.array(c, float) for c in FLAT_BG]
    H = a.shape[0]
    if strip_top < H:
        from collections import Counter
        s = Counter(map(tuple, a[strip_top:].reshape(-1, 3))).most_common(1)[0][0]
        pal.append(np.array(s, float))
    return pal


def flat_distance_split(a, pal, top):
    """flat_distance with the strip's colour (pal[3]) counted only in the strip and the 2 rows above it: above, a
    coat or facing of that colour (a yellow coat, a red coat, light blue facings) is figure."""
    d, near = flat_distance(a, pal[:3])
    if len(pal) > 3 and top < a.shape[0]:
        y0 = max(0, top - 2)
        d2, n2 = flat_distance(a[y0:], pal)
        d[y0:] = d2; near[y0:] = n2
    return d, near


def flat_distance(a, pal):
    """Per pixel: the smallest max-channel distance to a background colour, and that colour. A pixel next to the
    background (within 2 px of an exact background pixel) may also be a straight blend of two background colours that
    meet (the horizon, the strip's top edge), within FLAT_TOL / 2 of it; elsewhere a blend is figure (a grey shadow on
    white trousers lies near the line from sky to sand, but is not next to both)."""
    a = a.astype(float)
    d = np.full(a.shape[:2], 1e9)
    near = np.zeros(a.shape[:2] + (3,))
    for p in pal:
        dp = np.abs(a - p).max(2)
        m = dp < d; d = np.where(m, dp, d); near[m] = p
    exact = d <= 2
    by = ndimage.binary_dilation(exact, iterations=2)
    for i in range(len(pal)):
        for j in range(i + 1, len(pal)):
            p, q = pal[i], pal[j]; v = q - p
            t = np.clip(((a - p) * v).sum(2) / max(float((v * v).sum()), 1), 0, 1)
            proj = p + t[..., None] * v
            dp = np.abs(a - proj).max(2) * 2   # half the tolerance for blends
            m = (dp < d) & by; d = np.where(m, dp, d); near[m] = proj[m]
    return d, near


def strip_top_row(a):
    """First row of the coloured name strip (one flat colour across most of the row) from 60% height down, or H."""
    H, W = a.shape[:2]
    foot = np.concatenate([a[H - 3, 2:W // 8], a[H - 3, -W // 8:-2]]).astype(int)
    col = np.median(foot, axis=0)
    if (col.max() - col.min()) <= 70 or np.abs(foot - col).sum(1).mean() >= 30:
        return H, None                       # no coloured strip (a Leader)
    for y in range(int(H * 0.6), H):
        if np.mean(np.abs(a[y, 2:-2].astype(int) - col).max(1) <= FLAT_TOL) > 0.5: return y, col
    return H, None


CLOSE_R = 2          # px: gaps in the outline up to twice this are closed when finding the silhouette
HINTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'figure_hints.txt')


def _disk(r):
    y, x = np.mgrid[-r:r + 1, -r:r + 1]
    return x * x + y * y <= r * r + 1


def silhouette(bgm, top):
    """The figures' silhouette: everything not background-coloured above the strip, without loose ground marks
    (parts under 3% of the largest), with gaps in the outline of up to 2 * CLOSE_R px closed and holes filled."""
    ink = ~bgm; ink[top:] = False
    lab, n = ndimage.label(ink, structure=np.ones((3, 3)))
    if n:
        sizes = ndimage.sum(ink, lab, range(1, n + 1))
        ink = (sizes >= sizes.max() * 0.03)[lab - 1] & (lab > 0)
    p = CLOSE_R + 1
    closed = ndimage.binary_closing(np.pad(ink, p), structure=_disk(CLOSE_R))[p:-p, p:-p]
    return ndimage.binary_fill_holes(closed)


POCKET_MIN = 3       # px: background-coloured regions enclosed by the figures smaller than this stay figure (anti-alias specks)
TUFT_MAX = 150       # px: the largest grass tuft taken off a figure's feet
POCKET_SMALL = 25    # px: enclosed regions smaller than this are background unless ringed by pale or vivid colour


def ground_marks(a, top):
    """The grass and scuff marks drawn on the ground: the near or far sand's own hue, darker (70-97% of it), in the
    lower half above the strip. They are part of the background (the cut-outs stand on the board's own ground)."""
    H = a.shape[0]
    m = np.zeros(a.shape[:2], bool)
    for s in FLAT_BG[1:]:
        s = np.array(s, float)
        k = (a * s).sum(2) / (s * s).sum()                       # the shade: a ~ k * sand
        res = np.abs(a - k[..., None] * s).max(2)
        m |= (k >= 0.70) & (k <= 0.97) & (res <= 6)
    m[:int(H * 0.5)] = False; m[top:] = False
    # the soft rim of a figure's outline (a blend of the dark outline and the sand) looks like a darker sand too
    d0 = np.min([np.abs(a - np.array(c)).max(2) for c in FLAT_BG], axis=0)
    rim = m & ndimage.binary_dilation((d0 > FLAT_EDGE) & ~m)
    # strokes only: grey horses and grey or khaki uniforms have shades of the same hue, but in solid areas; a ground
    # mark is a small or thin stroke (a part of at most 40 px, or no more than about 2 px thick) lying on the open sand
    lab, n = ndimage.label(m, structure=np.ones((3, 3)))
    if not n: return m
    sand = np.zeros(a.shape[:2], bool)
    for s in FLAT_BG[1:]: sand |= np.abs(a - np.array(s)).max(2) <= FLAT_TOL
    touch = ndimage.binary_dilation(sand)
    keep = np.zeros(n + 1, bool)
    sizes = ndimage.sum(m, lab, range(1, n + 1))
    for i, o in enumerate(ndimage.find_objects(lab), 1):
        h = o[0].stop - o[0].start; w = o[1].stop - o[1].start
        part = lab[o] == i
        thin = ndimage.binary_erosion(part).sum() <= 0.15 * sizes[i - 1]
        keep[i] = (sizes[i - 1] <= 40 or thin) and (touch[o] & part).sum() >= 0.3 * sizes[i - 1] \
            and (rim[o] & part).sum() < 0.6 * sizes[i - 1]   # a stroke that is mostly an outline's rim is the figure's edge
    return keep[lab]


def background_mask(a, d, pal, top):
    """The background: every background-coloured pixel outside the silhouette, and every background-coloured region
    the figures enclose of POCKET_MIN px or more (the crook of an arm, the gap between legs); smaller enclosed specks
    are left to the figure (a glint of a white facing, a gap between fingers)."""
    bgm = (d <= FLAT_TOL) | ground_marks(a, top)
    sil = silhouette(bgm, top)
    bg = bgm & ~sil
    lab, n = ndimage.label(bgm & sil)
    if n:
        sizes = ndimage.sum(bgm & sil, lab, range(1, n + 1))
        lum = (a[..., 0] * 3 + a[..., 1] * 6 + a[..., 2]) / 10.0
        keep = np.zeros(n + 1, bool)
        for i, o in enumerate(ndimage.find_objects(lab), 1):
            if sizes[i - 1] < POCKET_MIN: continue
            if sizes[i - 1] >= POCKET_SMALL: keep[i] = True; continue
            # a small pocket is a gap (between spokes, fingers, straps) unless pale or vivid colour rings 25%
            # of it: then it is a highlight on white or cream cloth, or the pale edge of a trim, and stays
            sl = tuple(slice(max(0, x.start - 4), x.stop + 4) for x in o)
            part = lab[sl] == i
            # the colour round it, past the anti-aliased blend (2-3 px out, clearly not background)
            ring = ndimage.binary_dilation(part, iterations=3) & ~ndimage.binary_dilation(part, iterations=1) & (d[sl] > 12)
            sat = (a.max(2) - a.min(2))[sl][ring]
            bright = (lum[sl][ring] > 195) | (sat > 160)   # white or cream cloth, or a vivid trim (yellow lace)
            # a pocket of sky is always a gap (no cloth is that colour)
            skyp = (np.abs(a[sl][part] - np.array(FLAT_BG[0])).max(1) <= FLAT_TOL).mean() > 0.5
            keep[i] = ring.any() and (skyp or bright.mean() < 0.25)
        bg |= keep[lab] & (lab > 0)
    bg[top:] = bgm[top:]   # in the strip only its own colour: feet and wheels standing over it stay
    return bg, sil


def hint_points(name):
    """(x, y) points, in the sticker's own pixels, of sand-coloured gaps to remove from the named sticker's figures."""
    pts = []
    if name and os.path.exists(HINTS):
        for l in open(HINTS):
            l = l.split('#')[0].split()
            if len(l) == 3 and l[0] == name: pts.append((int(l[1]), int(l[2])))
    return pts


def cutout_flat(img, out_scale=1.0, mask=None, name=None, keep_frame=False):
    """The figures of a flat-colour sticker (PIL image, RGB), as RGBA at out_scale x its size, trimmed to the figures.
    mask: pixels to leave out whatever they are (a painted-out icon)."""
    a = np.asarray(img.convert('RGB')).astype(int)
    H, W = a.shape[:2]
    top, scol = strip_top_row(a)
    pal = flat_palette(a, top)
    d, bgc = flat_distance_split(a, pal, top)
    bg, sil = background_mask(a, d, pal, top)
    for x, y in hint_points(name):   # a gap the QA found that the method keeps: flood it to background
        cand = (d <= FLAT_TOL) & ~bg
        lab, _ = ndimage.label(cand)
        if 0 <= y < H and 0 <= x < W and lab[y, x]: bg[lab == lab[y, x]] = True
    # alpha: 0 on the background, 1 on the figure; a soft edge (from the colour distance) only in the 2 px of figure
    # next to background, so a white or cream uniform near the sand's colour stays solid inside
    edge = ndimage.binary_dilation(bg, iterations=2) & ~bg
    alpha = np.where(bg, 0.0, 1.0)
    alpha = np.where(edge, np.clip((d - FLAT_TOL) / float(FLAT_EDGE - FLAT_TOL), 0, 1), alpha)
    if mask is not None: alpha[mask[:H, :W]] = 0
    # grass tufts drawn against the feet: sand-hued shades (as ground_marks, without its stroke test) in the lower half
    M = np.zeros((H, W), bool)
    for c in FLAT_BG[1:]:
        c = np.array(c, float); kk = (a * c).sum(2) / (c * c).sum()
        M |= (kk >= 0.70) & (kk <= 0.97) & (np.abs(a - kk[..., None] * c).max(2) <= 6)
    M[:int(H * 0.5)] = False; M[top:] = False
    M &= alpha > 0
    F = (alpha > 0.5) & ~M
    # a tuft: a small patch (<= TUFT_MAX px) of these shades that lies on the open ground, i.e. much of its rim is
    # background; shading on a grey or khaki uniform is ringed by the rest of the figure
    distF = ndimage.distance_transform_edt(~F)
    # (the rim along every outline is of these shades too: patches are taken apart from it, 2 px or more off the figure)
    tl, tn = ndimage.label(M & (distF >= 2), structure=np.ones((3, 3)))
    for i, o in enumerate(ndimage.find_objects(tl), 1):
        sl = tuple(slice(max(0, x.start - 1), x.stop + 1) for x in o)
        part = tl[sl] == i
        if part.sum() > TUFT_MAX: continue
        ring = ndimage.binary_dilation(part, structure=np.ones((3, 3))) & ~part
        if not (ring.any() and (alpha[sl][ring] < 0.5).mean() >= 0.3): continue
        far = part & (distF[sl] >= 2)          # its pixels 2 px or more off the rest of the figure
        if (distF[sl][part]).max() >= 3:      # reaches out from the figure: a tuft; its rim against the figure stays
            alpha[sl][far] = 0
    solid = alpha > 0.5
    # the strip: only what reaches into it from above (feet, hooves, wheels, gun trails) within its top 35%; the
    # lettering lies lower and is not connected to anything above
    if top < H:
        keep_to = top + int((H - top) * 0.28)
        solid[keep_to:] = False; alpha[keep_to:] = 0
        # white lettering (on the red strips) is never figure; feet and wheels over the strip are dark or coloured
        lumS = (a[top:keep_to, :, 0] * 3 + a[top:keep_to, :, 1] * 6 + a[top:keep_to, :, 2]) / 10.0
        satS = a[top:keep_to].max(2) - a[top:keep_to].min(2)
        wl = (lumS > 200) & (satS < 60)
        solid[top:keep_to][wl] = False; alpha[top:keep_to][wl] = 0
        # from 3 rows above the strip down, a pixel stays only when it hangs from the figure above it (one of the
        # three pixels over it kept): feet, hooves and wheels over the strip stay, the strip's edge line goes
        for y in range(max(1, top - 3), keep_to):
            above = solid[y - 1]
            hang = above | np.r_[above[1:], False] | np.r_[False, above[:-1]]
            drop = solid[y] & ~hang
            solid[y][drop] = False; alpha[y][drop] = 0
            alpha[y][~hang] = 0
    # the figures: connected parts of at least 3% of the largest; specks and loose ground marks dropped
    lab, n = ndimage.label(solid, structure=np.ones((3, 3)))
    if n:
        sizes = ndimage.sum(solid, lab, range(1, n + 1)); big = sizes.max()
        keep = np.zeros(n + 1, bool)
        objs = ndimage.find_objects(lab)
        for i, s in enumerate(sizes, 1):
            o = objs[i - 1]; h = o[0].stop - o[0].start; w = o[1].stop - o[1].start
            edge = o[1].start == 0 or o[1].stop == W or o[0].start == 0
            keep[i] = s >= big * 0.03 and not (edge and s <= 3 * (h + w))   # a sliver of the printed frame (lines only)
        # parts within the strip rows must touch the rows above it
        if top < H:
            for i in range(1, n + 1):
                if keep[i] and np.where(lab == i)[0].min() >= top: keep[i] = False
        body = keep[lab]
        # soft edge pixels belong to a kept part when they touch it
        near = ndimage.binary_dilation(body, iterations=2)
        alpha = np.where(near, alpha, 0)
    # unmix the edge colours from the background behind them: c = a f + (1 - a) b  ->  f
    af = np.maximum(alpha, 1e-3)[..., None]
    fg = np.clip((a - (1 - alpha)[..., None] * bgc) / af, 0, 255)
    fg = np.where((alpha > 0.999)[..., None], a, fg)
    out = np.dstack([fg, alpha * 255]).round().astype(np.uint8)
    o = Image.fromarray(out, 'RGBA')
    if keep_frame: return o   # the sticker's own frame, for checks
    bb = o.getbbox()
    o = o.crop(bb) if bb else o
    if abs(out_scale - 1) > 1e-6:
        o = o.resize((max(1, round(o.width * out_scale)), max(1, round(o.height * out_scale))), Image.LANCZOS)
    return o
