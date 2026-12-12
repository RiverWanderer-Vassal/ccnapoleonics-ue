#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Leaders of Honor portraits (Mark, 6 Nov 2026): the Personality card portraits of the Inspired Tacticians repo
(art/portraits: crops of public-domain paintings; Sharpe AI-generated, directed by Mark), as loh_<Name>.png in the
module's art folder, 84 x 106 like the historical commander portraits. The module shows them on the Leaders of Honor
panel. art/ is git-ignored; run this after tools/build_art.py.

Usage: make_loh_portraits.py <inspired-tacticians/art/portraits> <art dir>
"""
import os
import sys
import unicodedata

from PIL import Image

# roster name -> portrait file (where the file is not simply the name)
FILES = {'Wellesley': 'Wellington.jpg', 'Ostermann': 'Ostermann-tolstoi.jpg', 'Davout': 'davout_portrait.jpg',
         'd’Erlon': 'derlon_portrait.png', 'Reille': 'reille_portrait.jpg', 'St Cyr': 'StCyr.jpg'}
NAMES = ['Charles', 'Alten', 'Craufurd', 'Hill', 'Picton', 'Ponsonby', 'Sharpe', 'Somerset', 'Uxbridge', 'Wellesley',
         'Augereau', 'Davout', 'Eugène', 'Foy', 'Junot', 'Kellermann', 'Lannes', 'Lasalle', 'Marmont', 'Masséna', 'Mortier',
         'Murat', 'Napoleon', 'Ney', 'Oudinot', 'Poniatowski', 'Reille', 'Soult', 'St Cyr', 'Suchet', 'Vandamme', 'Victor',
         'd’Erlon', 'Blücher', 'Bülow', 'Bagration', 'Barclay', 'Chichagov', 'Dokhturov', 'Langeron', 'Miloradovich',
         'Ostermann', 'Raevsky', 'Tuchkov', 'Wittgenstein', 'Romana']


def key(name):
    """The file key the module uses: accents and spaces and apostrophes removed (Eugène -> Eugene, d’Erlon -> dErlon)."""
    s = unicodedata.normalize('NFKD', name).encode('ascii', 'ignore').decode()
    return ''.join(ch for ch in s if ch.isalnum())


def main(src, out):
    missing = []
    for n in NAMES:
        f = os.path.join(src, FILES.get(n, key(n) + '.jpg'))
        if not os.path.exists(f):
            missing.append(n); continue
        im = Image.open(f).convert('RGB')
        w, h = im.size
        tw, th = 84, 106
        scale = max(tw / w, th / h)   # fill, then crop to the head and shoulders (top-centred)
        im = im.resize((max(tw, round(w * scale)), max(th, round(h * scale))), Image.LANCZOS)
        x = (im.size[0] - tw) // 2
        im.crop((x, 0, x + tw, th)).save(os.path.join(out, 'loh_%s.png' % key(n)))
    print('Leaders of Honor portraits: %d written%s' % (len(NAMES) - len(missing), (', missing: ' + ', '.join(missing)) if missing else ''))


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else 'art')
