# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Blank faces for the green GMT-deck Command cards (gmt_<NAME>.jpg) and the Tactician cards (tac_<NAME>.jpg,
tac_<NAME>_classic.jpg), so that CardFaces can draw them in the module's other languages, as card_blanks.py does for
the base deck.

For each scan in <art>: find the printed title and text lines (dark ink on the parchment, told apart from the art by
size), erase them (inpainting the parchment) and write <stem>_blank.png (lossless) plus gmt_layout.json with, per stem:
  w, h     the scan's size
  title    the printed title's box, body the printed text's box, area both together
  lines    the erased line boxes
  room     where translated text may be drawn (the parchment between the title's top and the art below the text)
  keep     art inside the room that the text must go round (the bonus-die badge, the Command stars), x0,y0,x1,y1,...
  ts, bs   the printed title and text line pitch (px), so a translation starts at the printed size

The boxes as reviewed are pinned in tools/i18n/gmt_layout.json: a rebuild uses them, so it erases exactly what was
checked. Detection is only used for a scan not in it (and with --repin, which rewrites the pinned file).

The scans carry an EXIF orientation that the module (Java ImageIO) does not apply, so they are read as stored.
Usage: python3 gmt_blanks.py <art dir> [--repin]"""
import json, os, re, sys
import numpy as np, cv2

HERE = os.path.dirname(os.path.abspath(__file__))
PINNED = os.path.join(HERE, 'gmt_layout.json')

def read(path):   # as stored, as Java sees it
    return cv2.imread(path, cv2.IMREAD_COLOR | cv2.IMREAD_IGNORE_ORIENTATION)

# Reviewed corrections to the detection (the stems' text blocks as printed):
#   the largest gap allowed between paragraphs, and the lowest line top that is still text (art below it)
GAP = {'gmt_GIVE_THEM_COLD_STEEL': 26}
LAST = {'gmt_FIRE_AND_HOLD': 345, 'tac_LEADER_ORDERS_FALL_BACK': 345}

def detect(img, stem=''):
    H, W = img.shape[:2]
    gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    bg = cv2.medianBlur(gray, 31)
    dark = ((bg.astype(int) - gray.astype(int)) > 45).astype(np.uint8)
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)
    art = ((hsv[:, :, 1] > 110) & (hsv[:, :, 2] > 115)).astype(np.uint8)   # the red arrows and coloured pictures: not ink
    ink = dark.copy(); ink[cv2.dilate(art, np.ones((5, 5), np.uint8)) > 0] = 0
    M = 24   # the torn parchment edge and the border are neither
    for a in (ink, art, dark): a[:M, :] = 0; a[-M:, :] = 0; a[:, :M] = 0; a[:, -M:] = 0
    def comps(mask, k):
        n, _, st, _ = cv2.connectedComponentsWithStats(cv2.dilate(mask, np.ones(k, np.uint8)))
        return [[int(st[i][0]), int(st[i][1]), int(st[i][0] + st[i][2]), int(st[i][1] + st[i][3])] for i in range(1, n) if st[i][4] >= 25 and st[i][2] >= 6]
    # art: anything (dark or coloured) that makes a large blob: hat, arrows, picture, badge
    solid = cv2.morphologyEx((gray < 80).astype(np.uint8), cv2.MORPH_OPEN, np.ones((7, 7), np.uint8))   # the hat: thick and black
    solid[:M, :] = 0; solid[-M:, :] = 0
    big = [b for b in comps(dark | art | solid, (1, 1)) if b[3] - b[1] > 64 or b[2] - b[0] > 120]
    big += [b for b in comps(solid, (1, 1)) if (b[2] - b[0]) * (b[3] - b[1]) >= 300]   # the hat, however small
    diff = bg.astype(int) - gray.astype(int)
    crisp = lambda b: (diff[b[1]:b[3], b[0]:b[2]] > 85).sum() >= 12   # printed ink, not a soft shadow
    small = [b for b in comps(ink, (1, 11)) if b[3] - b[1] <= 60 and crisp(b)]
    # the bonus-die badge (top left) and the Command stars (top right) are art, whatever their size
    corner = lambda b: (b[2] < 112 and b[3] <= 64) or (b[0] > W - 62 and b[1] < 115)
    # the bonus-die badge: blue discs; the Command stars: yellow
    B, G, R = (img[:, :, i].astype(int) for i in range(3))
    def bbox(mask, x0, y0, least):
        ys, xs = np.nonzero(mask)
        return [int(xs.min()) + x0, int(ys.min()) + y0, int(xs.max()) + 1 + x0, int(ys.max()) + 1 + y0] if len(xs) >= least else None
    disc = bbox(((B - R > 25) & (B > 80))[:90, :120], 0, 0, 300)
    if disc: big.append(disc)
    stars = bbox(((R > 170) & (G > 140) & (B < 110))[22:120, W - 75:W - 22], W - 75, 22, 200)
    if stars: big.append(stars)
    small = [b for b in small if not corner(b)]
    over = lambda a, b: a[0] < b[2] and b[0] < a[2] and a[1] < b[3] and b[1] < a[3]
    def inside(b, g):   # most of the line's box lies within the art's box (a line that only grazes it is text)
        ix = max(0, min(b[2], g[2]) - max(b[0], g[0])) * max(0, min(b[3], g[3]) - max(b[1], g[1]))
        return ix > 0.3 * (b[2] - b[0]) * (b[3] - b[1])
    small = [b for b in small if not any(inside(b, g) for g in big)]
    if not small: return None
    # the text block: the first vertically contiguous run of lines, top down
    small.sort(key=lambda b: b[1])
    run = [small[0]]
    for b in small[1:]:
        bot = max(r[3] for r in run)
        tall = max(r[3] - r[1] for r in run if r[3] >= bot - 8) >= 22   # the last line is a title line: the gap to the text may be wide
        if b[1] > LAST.get(stem, H) or b[1] - bot > (45 if tall else GAP.get(stem, 14)) or any(g[3] - g[1] > 40 and g[1] >= run[0][1] and g[3] <= b[1] + 4 and g[0] < b[2] and b[0] < g[2] for g in big): break
        run.append(b)
    # merge the word blobs of a line
    lines = []
    for b in sorted(run, key=lambda b: (b[1] + b[3]) / 2):
        for l in lines:
            if min(l[3], b[3]) - max(l[1], b[1]) > 0.5 * min(l[3] - l[1], b[3] - b[1]):
                l[:] = [min(l[0], b[0]), min(l[1], b[1]), max(l[2], b[2]), max(l[3], b[3])]; break
        else: lines.append(list(b))
    lines.sort(key=lambda l: l[1])
    title = []
    for l in lines:   # title lines: tall italic, at the top of the block
        if l[3] - l[1] >= 22 and (not title or (l[1] - title[-1][3] < 20 and l[3] - l[1] >= 0.6 * (title[0][3] - title[0][1]))): title.append(l)
        else: break
    body = lines[len(title):]
    box = lambda ls: [min(l[0] for l in ls), min(l[1] for l in ls), max(l[2] for l in ls), max(l[3] for l in ls)] if ls else None
    tb, bb, area = box(title), box(body), box(lines)
    # room: down to the art below (picture, arrows, hat), at most to the card's lower margin
    below = [g for g in big if g[1] > area[1] + 10 and g[3] > area[3]]
    # and the first rows below the text that carry art (an engraving whose strokes make no large blob)
    rows = (dark[:, 40:W - 40] | art[:, 40:W - 40]).mean(axis=1)
    g16 = gray.astype(np.int16)
    edge = [y for y in range(area[3] + 4, H - 26) if (np.abs(g16[y, 40:W - 40] - g16[y - 3, 40:W - 40]) > 10).mean() > 0.4]   # a picture's straight top edge
    dense = sorted([y for y in range(area[3] + 4, H - 26) if rows[y - 2:y + 3].min() > 0.04][:1] + edge[:1])
    y1 = min([g[1] for g in below] + dense[:1] + [H - 26]) - 6
    room = [30, max(16, area[1] - 4), W - 30, max(area[3] + 2, y1)]
    within = lambda g: any(g[0] >= l[0] - 3 and g[1] >= l[1] - 3 and g[2] <= l[2] + 3 and g[3] <= l[3] + 3 for l in lines)
    keep = [g for g in big if over(g, room) and not within(g)]   # (a symbol within a line of text goes with it)
    keep = [g for g in keep if not any(h is not g and h[0] <= g[0] and h[1] <= g[1] and h[2] >= g[2] and h[3] >= g[3] for h in keep)]
    pitch = lambda ls: float(np.median([b[1] - a[1] for a, b in zip(ls, ls[1:])])) if len(ls) > 1 else (ls[0][3] - ls[0][1]) * 1.15 if ls else 0
    return {'w': W, 'h': H, 'area': area, 'title': tb, 'body': bb, 'lines': lines, 'room': room,
            'keep': [v for g in keep for v in g], 'ts': round(pitch(title), 1), 'bs': round(pitch(body), 1)}

def erase(img, L):
    """Ink inside the line boxes (and only there), dilated, inpainted; the kept art untouched."""
    H, W = img.shape[:2]
    gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    bg = cv2.medianBlur(gray, 31)
    ink = ((bg.astype(int) - gray.astype(int)) > 24).astype(np.uint8) * 255
    ink = cv2.dilate(ink, np.ones((5, 5), np.uint8))
    sel = np.zeros((H, W), np.uint8)
    for x0, y0, x1, y1 in L['lines']:
        sel[max(0, y0 - 5):min(H, y1 + 5), max(0, x0 - 3):min(W, x1 + 3)] = 1
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)   # coloured art (arrows, badge, stars) is never erased
    col = ((hsv[:, :, 1] > 110) & (hsv[:, :, 2] > 55)).astype(np.uint8)
    n, lab, st, _ = cv2.connectedComponentsWithStats(col)
    art = np.isin(lab, [i for i in range(1, n) if st[i][4] >= 150]).astype(np.uint8)   # not the brown edge of a letter
    hat = cv2.morphologyEx((gray < 80).astype(np.uint8), cv2.MORPH_OPEN, np.ones((7, 7), np.uint8))
    # a symbol printed within a line of text (Rally's unit symbols) goes with the text
    n, lab, st, _ = cv2.connectedComponentsWithStats(art | hat)
    inline = [i for i in range(1, n) if any(st[i][0] >= x0 - 3 and st[i][1] >= y0 - 3 and st[i][0] + st[i][2] <= x1 + 3
                                            and st[i][1] + st[i][3] <= y1 + 3 for x0, y0, x1, y1 in L['lines'])]
    if inline:
        drop = np.isin(lab, inline); art[drop] = 0; hat[drop] = 0
        ink[cv2.dilate(drop.astype(np.uint8), np.ones((5, 5), np.uint8)) > 0] = 255
    box = sel.copy()
    sel[(art | hat) > 0] = 0
    # a letter printed over an arrow: its dark strokes (and their dark-red fringe) go, refilled from the arrow
    over = cv2.dilate(((gray < 75) & (cv2.dilate(art, np.ones((5, 5), np.uint8)) > 0) & (hat == 0)).astype(np.uint8), np.ones((3, 3), np.uint8))
    mask = np.maximum(ink * sel, over * box * 255)
    out = cv2.inpaint(img, mask, 3, cv2.INPAINT_TELEA)
    # a light blur over the cleaned strokes hides inpainting seams
    sm = cv2.GaussianBlur(out, (0, 0), 2.2)
    m3 = cv2.GaussianBlur(cv2.merge([mask, mask, mask]).astype(np.float32) / 255.0, (0, 0), 3)
    m3 *= cv2.merge([sel, sel, sel]).astype(np.float32)
    return (out * (1 - m3) + sm * m3).astype(np.uint8)

def main():
    art = sys.argv[1]; repin = '--repin' in sys.argv
    pinned = {} if repin or not os.path.exists(PINNED) else json.load(open(PINNED))
    layout = {}
    for fn in sorted(os.listdir(art)):
        m = re.match(r'((?:gmt|tac)_[A-Z_]+?(?:_classic)?)\.jpg$', fn)
        if not m or fn in ('gmt_BACK.jpg', 'tac_BACK.jpg'): continue   # the card backs
        stem = m.group(1)
        img = read(os.path.join(art, fn))
        L = pinned.get(stem) or detect(img, stem)
        if not L: print('no text', stem); continue
        cv2.imwrite(os.path.join(art, stem + '_blank.png'), erase(img, L))
        layout[stem] = L
        print(stem, 'title', L['title'], 'body', L['body'], 'room', L['room'], '' if stem in pinned else '(detected)')
    text = '{\n' + ',\n'.join(' %s: %s' % (json.dumps(k), json.dumps(v, separators=(', ', ': '))) for k, v in layout.items()) + '\n}\n'
    open(os.path.join(art, 'gmt_layout.json'), 'w').write(text)   # one card per line
    if repin: open(PINNED, 'w').write(text)

if __name__ == '__main__':
    main()
