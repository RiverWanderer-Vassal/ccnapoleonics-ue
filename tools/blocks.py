# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The unit and Leader block pictures (art/mini_<nation>_<CODE>.png), drawn true to the rule book (Mark, 11 Nov 2026).

Sizes (2026 rule book): infantry 18 x 18 x 8 mm, cavalry 22 x 22 x 8, artillery 28 wide x 22 high x 8, Leaders 22 wide
x 28 high x 8. Every block is drawn at one scale, PX_PER_MM, so they compare as on the table.

Projection: oblique (cabinet), the front face square on and true to size, the depth drawn at half its length at THETA =
30 degrees above the horizontal, receding up and to the right. The 8 mm thickness so shows as 4 mm along the receding
edges: the side face 4 cos 30 = 3.46 mm across, the top 4 sin 30 = 2 mm up. (The GMT player aids show blocks only as
flat squares; 30 degrees keeps the look of the earlier pictures, whose top and side were drawn at about that angle.)

Picture layout, in px (BoardCanvas reads the same numbers, ART_*):
  CLEAR (1 px) clear on the left, top and bottom; the face's top-left corner at (CLEAR, CLEAR + DEPTH_Y);
  picture width = face + PAD_W (20), height = face + PAD_H (12).

Style (Mark's options 1 + 2 + 3, 11 Nov 2026): the sticker to a 1 mm border of the block's colour on the face; a slightly
darker line along the bottom and right edges, so the block sits on the board; faint wood grain on the top and side, along
the block's depth, varied per block (seeded from the file name); the matte top a touch lighter than the front (top_colour).
No white highlight lines and no alpha holes (0.1.134). The faces are drawn at SS x supersampling and box-averaged down;
the sticker is resized once, from its source straight to its final size, keeping its proportions.
"""
import colorsys, math, os, zlib
import numpy as np
from PIL import Image

PX_PER_MM = 5            # the stickers' own resolution (90 px infantry HQ stickers on a 16 mm sticker area): no upscaling
DEPTH_MM = 8.0
THETA = math.radians(30)
RECEDE_MM = DEPTH_MM / 2                                   # cabinet: depth at half length
DEPTH_X = RECEDE_MM * math.cos(THETA) * PX_PER_MM          # 17.32 px
DEPTH_Y = RECEDE_MM * math.sin(THETA) * PX_PER_MM          # 10 px
CLEAR = 1
PAD_W, PAD_H = 20, 12    # CLEAR + DEPTH_X + the rest of the last column; CLEAR + DEPTH_Y + CLEAR
BORDER_MM = 1.0          # the block's colour round the sticker
EDGE_MM = 0.4            # the darker line along the bottom and right edges
EDGE_DARK = 0.78
GRAIN_AMP = 0.055        # faint
SS = 8

MM = {'inf': (18, 18), 'cav': (22, 22), 'art': (28, 22), 'ldr': (22, 28)}   # face, wide x high (mm)

# Block colours (Mark, 11 Nov 2026): the front face of each army's blocks, from his Pantone Uncoated codes as sampled on
# his chart (Spanish 109 U, British 199 U, French 288 U, Russian 347 U, Prussian 411 U, a warm brownish grey that must
# read apart from the French navy); the Portuguese and Austrian blocks keep their earlier colours. BoardCanvas.nationColor
# holds the same values for what the module draws in block colours.
BASE = {
    'fre': (0x36, 0x4f, 0x81),
    'brit': (0xdc, 0x43, 0x59),
    'port': (116, 72, 38),
    'span': (0xf8, 0xcf, 0x46),
    'rus': (0x3f, 0x9a, 0x5d),
    'aut': (214, 214, 206),
    'prus': (0x6e, 0x60, 0x5b),
}
LIT_K = 0.30    # the lit top: the front's lightness (HLS) lifted this far towards white, same hue and saturation
SIDE_K = 0.62   # the side in shade: the front's colour at this fraction


def derive(front):
    """(front, lit top, side) from a block's front colour, the same way for every army; top_colour then mixes the matte
    top 55-65% of the way from the front towards the lit colour."""
    h, l, s = colorsys.rgb_to_hls(*(c / 255.0 for c in front))
    lit = tuple(round(c * 255) for c in colorsys.hls_to_rgb(h, l + (1 - l) * LIT_K, s))
    side = tuple(round(c * SIDE_K) for c in front)
    return tuple(front), lit, side


NATION = {k: derive(v) for k, v in BASE.items()}   # prefix: (front, lit top, side)
ARM = {'LN': 'inf', 'LT': 'inf', 'RL': 'inf', 'GR': 'inf', 'GG': 'inf', 'HI': 'inf', 'MI': 'inf', 'YG': 'inf', 'OG': 'inf',
       'GLT': 'inf', 'GRZ': 'inf', 'RI': 'inf', 'SW': 'inf',
       'LC': 'cav', 'HC': 'cav', 'CU': 'cav', 'LNCR': 'cav', 'GLC': 'cav', 'GHC': 'cav', 'COS': 'cav', 'MLNCR': 'cav', 'MC': 'cav', 'GCU': 'cav',
       'FA': 'art', 'HA': 'art', 'GFA': 'art', 'GHA': 'art', 'RA': 'art', 'LDR': 'ldr'}


def top_colour(edge, top, name):
    """Matte top face, a touch lighter than the front, with a small per-block variation so the blocks don't look
    stamped out (Mark, 10 Nov 2026: no glare lines along the top edges)."""
    r = zlib.crc32(os.path.basename(name).encode())
    k = 0.55 + (r % 11) / 100.0                       # 55-65% of the way from the front colour to the old lit top
    j = ((r >> 8) % 9 - 4) / 100.0                     # +-4% brightness
    return tuple(max(0, min(255, round((e + (t - e) * k) * (1 + j)))) for e, t in zip(edge, top))


def face_px(kind):
    w, h = MM[kind]
    return w * PX_PER_MM, h * PX_PER_MM


def _grain(along, across, rng):
    """Wood grain, about 0..1 (1 = a dark late-wood line), from mm coordinates along and across the grain: lines at
    uneven spacing and of uneven strength, gently wavy, over a broad change of tone."""
    p = rng.uniform(0, 2 * math.pi, 8)
    period = rng.uniform(0.8, 1.2)
    warp = 0.30 * np.sin(along * rng.uniform(0.2, 0.45) + p[0]) + 0.12 * np.sin(along * rng.uniform(0.8, 1.3) + p[1])
    c = across + warp
    c = c + 0.30 * np.sin(c * 1.3 + p[2]) / 1.3 + 0.12 * np.sin(c * 2.9 + p[3]) / 2.9   # uneven spacing (still monotonic)
    ring = (0.5 + 0.5 * np.cos(2 * math.pi * c / period)) ** 5
    line = np.floor(c / period + 0.5)
    strength = 0.2 + 0.8 * (0.5 + 0.5 * np.sin(line * 12.9898 + p[4]) * np.cos(line * 4.1414 + p[5]))
    tone = 0.35 * (0.5 + 0.5 * np.sin(across * 0.35 + 0.25 * along + p[6]))           # broad figure
    return ring * strength + tone


def block(sticker_path, kind, nation, out, crop=0):
    """Draws one block picture: kind 'inf' | 'cav' | 'art' | 'ldr'; crop = px trimmed from each edge of the sticker
    source first (the 2026 card crops keep the card's thin dark frame)."""
    edge, lit, side = NATION[nation]
    top = top_colour(edge, lit, out)
    fw, fh = face_px(kind)
    W, H = fw + PAD_W, fh + PAD_H
    x0, y0 = CLEAR, CLEAR + DEPTH_Y
    dx, dy = DEPTH_X, DEPTH_Y
    rng = np.random.RandomState(zlib.crc32(os.path.basename(out).encode()) & 0x7fffffff)

    # supersampled pixel centres, in picture px
    ys, xs = np.mgrid[0:H * SS, 0:W * SS].astype(np.float64)
    xs = (xs + 0.5) / SS; ys = (ys + 0.5) / SS
    px = PX_PER_MM
    # face
    face = (xs >= x0) & (xs < x0 + fw) & (ys >= y0) & (ys < y0 + fh)
    # top: (x0, y0) + u (fw, 0) + v (dx, -dy), u, v in [0, 1]
    tv = (y0 - ys) / dy
    tu = (xs - x0 - tv * dx) / fw
    topm = (tv >= 0) & (tv <= 1) & (tu >= 0) & (tu <= 1)
    # side: (x0 + fw, y0) + u (dx, -dy) + v (0, fh)
    su = (xs - x0 - fw) / dx
    sv = (ys - y0 + su * dy) / fh
    sidem = (su >= 0) & (su <= 1) & (sv >= 0) & (sv <= 1)

    rgb = np.zeros((H * SS, W * SS, 3)); a = np.zeros((H * SS, W * SS))
    # top, grain along the depth: along = v (mm of depth), across = u (mm of width)
    g = _grain(tv * DEPTH_MM, tu * fw / px, rng)
    m = topm
    rgb[m] = np.array(top, float) * (1 - GRAIN_AMP * g[m])[:, None]; a[m] = 1
    # side, grain along the depth: along = u, across = v (mm of height); its own pattern
    g = _grain(su * DEPTH_MM, sv * fh / px + 50, rng)
    m = sidem & ~face
    shade = 1 - GRAIN_AMP * g
    e = EDGE_MM * px
    dark = (sv * fh >= fh - e) | (su * dx >= dx - e * math.cos(THETA))   # the side's bottom and right edges
    shade = np.where(dark, shade * EDGE_DARK, shade)
    rgb[m] = np.array(side, float) * shade[m][:, None]; a[m] = 1
    # face: the block's colour, its bottom edge a little darker (its right edge meets the shaded side)
    m = face
    fshade = np.where(ys >= y0 + fh - e, EDGE_DARK, 1.0)
    rgb[m] = np.array(edge, float) * fshade[m][:, None]; a[m] = 1

    # box-average down (premultiplied), so edges are antialiased with no ringing and the inside stays opaque
    pre = rgb * a[..., None]
    pre = pre.reshape(H, SS, W, SS, 3).mean(axis=(1, 3)); al = a.reshape(H, SS, W, SS).mean(axis=(1, 3))
    col = np.where(al[..., None] > 0, pre / np.maximum(al, 1e-9)[..., None], 0)
    img = Image.fromarray(np.dstack([np.clip(np.round(col), 0, 255), np.round(al * 255)]).astype(np.uint8), 'RGBA')

    # the sticker, to a 1 mm border, resized once from its source, keeping its own proportions (never stretched): it is
    # fitted inside the face less the border and centred, so a sticker a shade wider or taller than the face's
    # proportions (the 2026 cards print them to within 2-3%) shows a pixel more of the block's colour on two sides
    b = int(round(BORDER_MM * px))
    st = Image.open(sticker_path).convert('RGBA')
    if crop: st = st.crop((crop, crop, st.width - crop, st.height - crop))
    aw, ah = fw - 2 * b, fh - 2 * b
    k = min(aw / st.width, ah / st.height)
    sw, sh = max(1, round(st.width * k)), max(1, round(st.height * k))
    st = st.resize((sw, sh), Image.LANCZOS)
    img.alpha_composite(st, (int(x0) + b + (aw - sw) // 2, int(round(y0)) + b + (ah - sh) // 2))
    img.save(out, optimize=True)
    return img
