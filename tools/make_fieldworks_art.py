# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""GMT's Field Works tile art, cut from GMT's printed terrain tile sheet (Mark, 18 Dec 2026: "field works do not show
the actual GMT tiles, I've asked for this to be remedied so many times").

python3 tools/make_fieldworks_art.py <CNN-TileSheet-3F.jpg> art

The base game's sheet 3 (front) carries the Field Works tiles: the earthwork along three neighbouring hexsides (SW, SE
and E), on Clear and on a Hill. GMT's later tiles (2-, 3- and 4-sided, the 2026 printing) are the same earthwork run
along more or fewer sides, so the module builds any set of sides from this one tile:

  fw_join_cw.png, fw_join_ccw.png  the two halves of a hexside with fortified neighbours on that end (the SE side)
  fw_cap_cw.png,  fw_cap_ccw.png   a half that ends the run (the SW side's west half, the E side's north half)
  tile_FieldWorksClear.png         GMT's Clear Field Works ground: the tile with its earthwork side painted over from
                                   the tile's open half (the green under a Field Works tile on Clear)

Each half is the earthwork (and its shadow) lifted off the green as an overlay, turned to the SE side (direction 5,
screen directions 0 = E counter-clockwise), on the module's 325 x 375 tile canvas: BoardCanvas and SheetMap turn it to
each fortified side in 60-degree steps. The sheet is Mark's scan (iMac ~/Documents/C&C Napoleonics/CCN HQ/_done/,
also iCloud CCUE/CCN/src/fieldworks-art/ and the project's ccn-ue-art/fieldworks/).
"""
import sys, os, math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
sys.path.insert(0, os.path.dirname(__file__))
import build_tiles as bt

W, H = bt.W_OUT, bt.H_OUT          # 325 x 375, pointy-top hex filling the canvas
CX, CY, R = W / 2, H / 2, H / 2    # hex centre and radius (centre to corner)

def save(im, path):
    """Saved with fully clear pixels black, so the build's lossless repack (tools/images/lossless.py) finds every pixel
    the same."""
    a = np.array(im.convert('RGBA')); a[a[..., 3] == 0] = 0
    Image.fromarray(a).save(path)

def pt(angle_deg, rr=R * 1.2):
    a = math.radians(angle_deg); return (CX + rr * math.cos(a), CY - rr * math.sin(a))   # screen y down

def wedge(a0, a1):
    """A mask of the pie slice between directions a0 and a1 (degrees, counter-clockwise from E)."""
    m = Image.new('L', (W, H), 0)
    pts = [(CX, CY)] + [pt(a0 + (a1 - a0) * k / 8) for k in range(9)]
    ImageDraw.Draw(m).polygon(pts, fill=255); return m

def half(side, ccw):
    """Side side's half toward its counter-clockwise end (ccw) or its clockwise end."""
    m = 60 * side
    return wedge(m, m + 30) if ccw else wedge(m - 30, m)

def main(sheet, art):
    tiles = bt.cut_sheet(sheet)
    # the Clear Field Works tile: the plain tile with an earthwork on SW, SE, E; find it as the one whose west half is
    # plain green and whose south-east is dark brown
    def score(t):
        a = np.asarray(t.convert('RGB')).astype(float)
        se = np.asarray(half(5, False)) > 0; nw = np.asarray(half(2, False)) > 0
        brown = (a[..., 0] > a[..., 1]) & (a[..., 1] < 140)
        return brown[se].mean() - brown[nw].mean() - (a[..., 1][nw].std() / 255)
    tile = max(tiles.values(), key=score).convert('RGBA')
    a = np.asarray(tile).astype(float)
    # the earthwork runs from about 195 degrees (the SW side's west end, inset from its corner) round to about 45 (the E
    # side's north end); the tile is plain green from 45 to 195. The ground under the earthwork is that plain green
    # turned in: 195-300 from 120 degrees back, 300-405 from 120 degrees on (both wholly in the plain part)
    works = np.asarray(wedge(195, 405)) > 0
    from_back = tile.rotate(120, resample=Image.BICUBIC, center=(CX, CY))   # the content at a-120 now at a
    from_on = tile.rotate(-120, resample=Image.BICUBIC, center=(CX, CY))    # the content at a+120 now at a
    blur = lambda m: m.filter(ImageFilter.GaussianBlur(5))
    g = Image.composite(from_back, tile, blur(wedge(190, 300)))
    g = Image.composite(from_on, g, blur(wedge(300, 410)))
    hexm = np.asarray(bt.hexmask(W, H)) > 0
    g.putalpha(bt.hexmask(W, H)); save(g, os.path.join(art, 'tile_FieldWorksClear.png'))
    # the overlay: what differs from the ground (a heavy blur of the plain ground, so the grass's grain stays out)
    bg = np.asarray(g.convert('RGB').filter(ImageFilter.GaussianBlur(10))).astype(float)
    pix = a[..., :3]
    d = np.sqrt(((pix - bg) ** 2).sum(2))
    t0, t1 = 16.0, 70.0
    alpha = np.clip((d - t0) / (t1 - t0), 0, 1)
    alpha = np.asarray(Image.fromarray((alpha * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.8))).astype(float) / 255
    alpha[~works] = 0; alpha[~hexm] = 0
    safe = np.maximum(alpha, 1e-3)[..., None]
    col = np.clip(bg + (pix - bg) / safe, 0, 255)
    over = np.dstack([col, alpha * 255]).astype(np.uint8)
    ov = Image.fromarray(over, 'RGBA')
    def piece(side, ccw, cap=False):
        # a run's end reaches 15 degrees past its side's corner angle (the earthwork is inset from the hex edge)
        m = (wedge(60 * side, 60 * side + 45) if ccw else wedge(60 * side - 45, 60 * side)) if cap else half(side, ccw)
        p = Image.new('RGBA', (W, H), (0, 0, 0, 0)); p.paste(ov, (0, 0), m)
        return p.rotate(60 * (5 - side), resample=Image.BICUBIC, center=(CX, CY))   # PIL turns counter-clockwise
    save(piece(5, False), os.path.join(art, 'fw_join_cw.png'))
    save(piece(5, True), os.path.join(art, 'fw_join_ccw.png'))
    save(piece(4, False, cap=True), os.path.join(art, 'fw_cap_cw.png'))     # the SW side's west end: a run's clockwise end
    save(piece(0, True, cap=True), os.path.join(art, 'fw_cap_ccw.png'))     # the E side's north end: a run's counter-clockwise end
    print('wrote tile_FieldWorksClear.png and fw_{join,cap}_{cw,ccw}.png to', art)

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
