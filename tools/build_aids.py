# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Player aids from the stand-alone 2026 cards (Mark, 4 Nov 2026: 300 dpi, exact).

Usage: python3 tools/build_aids.py <folder with the 2026 PDFs> <art folder> [dpi]

Sources (as supplied by Mark; any prefix before the name is ignored):
  CCN_2026_<Army>_Army_Reference_Card.pdf   French, British, Portuguese, Spanish, Russian, Austrian, Prussian
                                            (page 1 Infantry & Artillery, page 2 Cavalry; Portuguese and Spanish one page)
  CCN_2026_Combat_Tables.pdf                one page
  CCN_2026_Terrain_Tile_Effects_Chart.pdf   two pages
Each page is rendered once by pdftoppm straight to PNG: no lossy step at all (cc-ue-core docs/repo-standard.md,
"No quality loss"). The module loads aid_<NAME>-<n>.png before the older .jpg; a .jpg this replaces is moved to
<art folder>/../art_replaced so it is not packaged twice (nothing is deleted).
Aids with no stand-alone PDF here (Russian Suvorov, Spanish Late War, Special rules) keep their JPEGs.

Terrain pages 3 and 4 (Mark, 5 Nov 2026): the Hill Line of Sight and Field Works Facing diagrams, from Mark's
LoS_FieldWorks_Aid*.zip (in the same folder): output/CCN_Hill_LoS_diagrams.png -> aid_TERRAIN-3.png and
src/fieldworks_2x2.jpg -> aid_TERRAIN-4.jpg, copied byte for byte (no re-encoding).
From 9 Nov 2026 the LoS page is output/CCN_Hill_LoS_stacked.png (build_los_stacked.py: one diagram per row at
the full page width, for Field Works readability), used in preference to the side-by-side page.
"""
import glob, os, shutil, subprocess, sys

SRC, ART = sys.argv[1], sys.argv[2]
DPI = sys.argv[3] if len(sys.argv) > 3 else '300'
JOBS = [('French', 'FRENCH', 2), ('British', 'BRITISH', 2), ('Portuguese', 'PORTUGUESE', 1), ('Spanish', 'SPANISH', 1),
        ('Russian', 'RUSSIAN', 2), ('Austrian', 'AUSTRIAN', 2), ('Prussian', 'PRUSSIAN', 2)]
PDFS = [('CCN_2026_%s_Army_Reference_Card.pdf' % a, 'aid_' + n, pages) for a, n, pages in JOBS]
PDFS += [('CCN_2026_Combat_Tables.pdf', 'aid_TABLES', 1), ('CCN_2026_Terrain_Tile_Effects_Chart.pdf', 'aid_TERRAIN', 2)]

old = os.path.join(os.path.dirname(os.path.abspath(ART)), 'art_replaced')
for pdf, stem, pages in PDFS:
    found = sorted(glob.glob(os.path.join(SRC, '*' + pdf)))
    if not found:
        print('missing', pdf); continue
    for p in range(1, pages + 1):
        out = os.path.join(ART, '%s-%d' % (stem, p))
        subprocess.run(['pdftoppm', '-r', DPI, '-f', str(p), '-l', str(p), '-singlefile', '-png', found[0], out], check=True)
        jpg = out + '.jpg'
        if os.path.exists(jpg):
            os.makedirs(old, exist_ok=True); shutil.move(jpg, os.path.join(old, os.path.basename(jpg)))
        print('%s-%d.png' % (stem, p), os.path.getsize(out + '.png') // 1024, 'KB')

import zipfile
z = sorted(glob.glob(os.path.join(SRC, 'LoS_FieldWorks_Aid*.zip')) + glob.glob(os.path.join(SRC, '*LoS_FieldWorks_Aid*.zip')))
if not z:
    print('missing LoS_FieldWorks_Aid.zip')
else:
    with zipfile.ZipFile(z[-1]) as zf:
        for names, out in ((('output/CCN_Hill_LoS_stacked.png', 'output/CCN_Hill_LoS_diagrams.png'), 'aid_TERRAIN-3.png'), (('src/fieldworks_2x2.jpg',), 'aid_TERRAIN-4.jpg')):
            m = [n for name in names for n in zf.namelist() if n.endswith(name)]; name = names[0]
            if not m: print('missing', name, 'in', z[-1]); continue
            with zf.open(m[0]) as f, open(os.path.join(ART, out), 'wb') as o: shutil.copyfileobj(f, o)
            print(out, os.path.getsize(os.path.join(ART, out)) // 1024, 'KB')
