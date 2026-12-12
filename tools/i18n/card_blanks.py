# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Make blank card faces for translated rendering.
For each card scan in <art>, find the printed title and text with tesseract, erase them (inpainting the
parchment), and write card_<NAME>_blank.png plus card_layout.json with the title and text boxes.
Usage: python3 card_blanks.py <art dir>"""
import json, os, subprocess, sys, re, unicodedata
import numpy as np, cv2

art = sys.argv[1]
EN = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'en.json')))
def vocab(name):
    t = EN.get('card.' + name, '') + ' ' + EN.get('cardtext.' + name, '')
    t = unicodedata.normalize('NFKD', t).encode('ascii', 'ignore').decode()
    return set(re.sub(r'[^a-z0-9]', '', w.lower()) for w in t.replace('*', ' ').split()) - {''}
layout = {}
# The title and text boxes as reviewed (tools/i18n/card_layout.json): used instead of a fresh OCR pass, so a rebuild
# erases exactly what was checked before. OCR is only used for a card not in it.
PINNED = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'card_layout.json')
pinned = json.load(open(PINNED)) if os.path.exists(PINNED) else {}
for fn in sorted(os.listdir(art)):
    m = re.match(r'card_([A-Z_]+)\.png$', fn)
    if not m or m.group(1) == 'BACK' or fn.endswith('_blank.png'): continue
    name = m.group(1)
    voc = vocab(name)
    path = os.path.join(art, fn)
    img = cv2.imread(path)
    H, W = img.shape[:2]
    tsv = subprocess.run(['tesseract', path, '-', '--psm', '6', 'tsv'], capture_output=True, text=True).stdout
    words = []
    for line in tsv.splitlines()[1:]:
        f = line.split('\t')
        if len(f) < 12 or f[0] != '5': continue
        x, y, w, h, conf, txt = int(f[6]), int(f[7]), int(f[8]), int(f[9]), float(f[10]), f[11].strip()
        key = re.sub(r'[^a-z0-9]', '', txt.lower())
        if conf < 40 or not key or w > W * 0.8: continue
        if key not in voc and key.replace('i', '1') not in voc and key.replace('l', '1') not in voc: continue
        words.append((x, y, w, h, txt))
    if not words: print('no text', name); continue
    tmin = 30 if name in ('GIVE_THEM_COLD_STEEL', 'SHORT_SUPPLY') else 80
    title = [w for w in words if w[3] >= 27 and tmin <= w[1] <= 260]
    tbot = max([t[1] + t[3] for t in title], default=80)
    body = [w for w in words if w[3] < 27 and tbot - 4 <= w[1] <= 540 and not w[4].strip('.,').isdigit() or (w[3] < 27 and w[4].strip('.,').isdigit() and tbot <= w[1] <= 400)]
    def box(ws):
        if not ws: return None
        x0 = min(w[0] for w in ws); y0 = min(w[1] for w in ws); x1 = max(w[0] + w[2] for w in ws); y1 = max(w[1] + w[3] for w in ws)
        return [x0, y0, x1, y1]
    tb, bb = box(title), box(body)
    allb = box(title + body)
    if name in pinned:   # the reviewed boxes
        tb, bb = pinned[name]['title'], pinned[name]['body']
        allb = [min(b[0] for b in (tb, bb) if b), min(b[1] for b in (tb, bb) if b), max(b[2] for b in (tb, bb) if b), max(b[3] for b in (tb, bb) if b)]
    # erase: dark (ink) pixels inside the text area, dilated, then inpaint
    pad = 8
    x0, y0, x1, y1 = max(0, allb[0] - pad), max(0, allb[1] - pad), min(W, allb[2] + pad), min(H, allb[3] + pad)
    x0, x1 = min(x0, 34), max(x1, W - 34)
    roi = img[y0:y1, x0:x1]
    gray = cv2.cvtColor(roi, cv2.COLOR_BGR2GRAY)
    bg = cv2.medianBlur(gray, 31)
    ink = ((bg.astype(int) - gray.astype(int)) > (60 if name == 'GIVE_THEM_COLD_STEEL' else 28)).astype(np.uint8) * 255
    ink = cv2.dilate(ink, np.ones((5, 5), np.uint8), iterations=1)
    mask = np.zeros((H, W), np.uint8); mask[y0:y1, x0:x1] = ink
    mask[:84, :100] = 0   # keep the bonus-die badge
    out = cv2.inpaint(img, mask, 7, cv2.INPAINT_TELEA)
    # a light blur over the cleaned band hides inpainting seams
    band = out[y0:y1, x0:x1]
    sm = cv2.GaussianBlur(band, (0, 0), 2.2)
    m3 = cv2.GaussianBlur(cv2.merge([ink, ink, ink]).astype(np.float32) / 255.0, (0, 0), 3)
    blend = (band * (1 - m3) + sm * m3).astype(np.uint8)
    keep = np.zeros(band.shape[:2], bool); keep[:max(0, 84 - y0), :max(0, 100 - x0)] = True
    blend[keep] = band[keep]
    out[y0:y1, x0:x1] = blend
    cv2.imwrite(os.path.join(art, 'card_%s_blank.png' % name), out)   # lossless (no quality loss without Mark's review)
    layout[name] = {'w': W, 'h': H, 'area': [x0, y0, x1, y1], 'title': tb, 'body': bb}
    print(name, layout[name]['area'], 'title', tb, 'body', bb)
json.dump(layout, open(os.path.join(art, 'card_layout.json'), 'w'), indent=1)
