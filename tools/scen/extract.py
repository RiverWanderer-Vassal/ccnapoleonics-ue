# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""List pieces on the Main Map of a decoded v5 save, with hex (col,row): python3 extract.py decoded.txt"""
import sys, re, json
s = open(sys.argv[1]).read()
out = []
for c in s.split('\x1b'):
    if not c.startswith('+/'): continue
    m = re.search(r'Main Map;(-?\d+);(-?\d+);', c)
    if not m: continue
    x, y = int(m.group(1)), int(m.group(2))
    names = re.findall(r'piece;[^;\t]*;[^;\t]*;([^;\t]*);([^;\t\\]*)', c)
    name = names[-1][1] if names else '?'
    img = names[-1][0] if names else ''
    r = round((y - 133) / 75.33) + 1
    if r % 2 == 1: col = round((x - 75) / 87) + 1
    else: col = round((x - 118.5) / 87) + 1
    out.append((r, col, name, img, x, y))
out.sort()
json.dump(out, sys.stdout if len(sys.argv) < 3 else open(sys.argv[2], 'w'))
if len(sys.argv) < 3: print()
