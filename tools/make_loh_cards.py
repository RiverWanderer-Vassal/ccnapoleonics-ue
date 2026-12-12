#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Leaders of Honor Personality cards (Mark, 6 Nov 2026): each card's two sides, Front and Fatigued, rendered from the
Inspired Tacticians v6 card sources (cards/v6/*_L.dc.html, the same renderer as its print deck) as
pc_<Name>_F.png and pc_<Name>_B.png in the module's art folder (600 x 400). The module shows them in the Personality card
window opened from a Leader of Honor's block. art/ is git-ignored; run this after tools/build_art.py.

The cards' two small GMT card-back icons (Tactician and Command card) are taken from the module's own art (tac_BACK.jpg,
gmt_BACK.jpg), so no GMT art is needed from the Inspired Tacticians repo.

Usage: make_loh_cards.py <inspired-tacticians checkout> <art dir>
Needs Python 3 with playwright (Chromium) and Pillow.
"""
import importlib.util
import os
import subprocess
import sys
import unicodedata

from PIL import Image

NAMES = ['Charles', 'Alten', 'Craufurd', 'Hill', 'Picton', 'Ponsonby', 'Sharpe', 'Somerset', 'Uxbridge', 'Wellesley',
         'Augereau', 'Davout', 'Eugène', 'Foy', 'Junot', 'Kellermann', 'Lannes', 'Lasalle', 'Marmont', 'Masséna', 'Mortier',
         'Murat', 'Napoleon', 'Ney', 'Oudinot', 'Poniatowski', 'Reille', 'Soult', 'St Cyr', 'Suchet', 'Vandamme', 'Victor',
         'd’Erlon', 'Blücher', 'Bülow', 'Bagration', 'Barclay', 'Chichagov', 'Dokhturov', 'Langeron', 'Miloradovich',
         'Ostermann', 'Raevsky', 'Tuchkov', 'Wittgenstein', 'Romana']
STEM = {'Wellesley': 'Wellington'}   # roster name -> card file stem, where they differ beyond case and accents
ICONS = {'f31625cbc5792f4c8da3bafc1c689875.png': 'tac_BACK.jpg',   # Tactician card back
         'f822263c5c655764aae1c431ce4c09bb.png': 'gmt_BACK.jpg'}   # Command card back (the GMT deck's)


def key(name):
    """The file key the module uses: accents, spaces and apostrophes removed (Eugène -> Eugene, d’Erlon -> dErlon)."""
    s = unicodedata.normalize('NFKD', name).encode('ascii', 'ignore').decode()
    return ''.join(ch for ch in s if ch.isalnum())


RENDER = r'''
import os, sys, json
exec(open("foldL.py").read().split("W,H=120,80")[0])
from playwright.sync_api import sync_playwright
jobs = json.loads(sys.argv[1])
css = open(S + "fontface.css").read()
with sync_playwright() as p:
    br = p.chromium.launch(); pg = br.new_page(viewport={"width": 900, "height": 600})
    for f, kind, out in jobs:
        doc = '<html><head><style>body{margin:0}' + css + '</style></head><body><div style="width:900px;height:600px;overflow:hidden">' + renderL(f, kind) + '</div></body></html>'
        pg.set_content(doc); pg.evaluate("document.fonts.ready"); pg.wait_for_timeout(150)
        pg.screenshot(path=out, clip={"x": 0, "y": 0, "width": 900, "height": 600})
    br.close()
'''


def main(it, art):
    it = os.path.abspath(it); art = os.path.abspath(art)
    spec = importlib.util.spec_from_file_location("itbuild", os.path.join(it, "tools", "build.py"))
    b = importlib.util.module_from_spec(spec); spec.loader.exec_module(b)
    b.prepare()   # the Inspired Tacticians build folder (its build/, git-ignored there)
    for icon, src in ICONS.items():   # the module's card backs for the icons
        Image.open(os.path.join(art, src)).convert('RGBA').resize((102, 140), Image.LANCZOS).save(os.path.join(b.B, 'assets', icon))
    stems = {f[2:-len('_L.dc.html')].lower(): f for f in os.listdir(os.path.join(it, 'cards', 'v6')) if f.endswith('_L.dc.html') and f[1] == '_'}
    jobs, missing, tmp = [], [], os.path.join(b.B, 'pc')
    os.makedirs(tmp, exist_ok=True)
    for n in NAMES:
        f = stems.get(key(STEM.get(n, n)).lower())
        if f is None: missing.append(n); continue
        for kind, side in (('FrontL', 'F'), ('BackL', 'B')):
            jobs.append((f, kind, os.path.join(tmp, 'pc_%s_%s.png' % (key(n), side))))
    import json
    subprocess.run([sys.executable, '-c', RENDER, json.dumps(jobs)], cwd=b.B, env=dict(os.environ, IT_BUILD=b.B + os.sep), check=True)
    for _, _, out in jobs:
        Image.open(out).convert('RGB').resize((600, 400), Image.LANCZOS).save(os.path.join(art, os.path.basename(out)))
    print('Personality cards: %d written%s' % (len(jobs), (', missing: ' + ', '.join(missing)) if missing else ''))


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else 'art')
