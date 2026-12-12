# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Re-place place-name labels in converted scenarios (Mark, 4 Nov 2026: labels sat a row too low or too high).
The v5 saves put a name between hexes, above or below its town, so the label goes to the nearest building hex
(town, windmill, farm, garden, church, orchard, sand quarry) within about one hex of the text, else the nearest hex.
python3 fix_labels.py <scenario.txt> <save dump.jsonl>   (rewrites the label lines in place; prints the changes)
The placement itself is labels.place (shared with v5_to_v6.py, 10 Nov 2026)."""
import sys, os, json, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import labels as labelplace
BUILDINGS = ('TOWN', 'WINDMILL', 'WALLED_FARM', 'WALLED_GARDEN', 'CHURCH', 'ORCHARD', 'SAND_QUARRY')
def grid(epic): return (134, 75.8, 103, 146.5, 87.5) if epic else (133, 75.33, 75, 118.5, 87)
def centre(c, r, g):
    Y0, DY, X0, XE, DX = g
    return (X0 + DX * (c - 1) if r % 2 == 1 else XE + DX * (c - 1), Y0 + DY * (r - 1))
def place(x, y, buildings, cols, rows, g):
    best = None
    for (c, r) in buildings:
        hx, hy = centre(c, r, g); d = ((hx - x) ** 2 + (hy - y) ** 2) ** 0.5
        if d <= g[4] * 1.15 and (best is None or d < best[0]): best = (d, c, r)
    if best: return best[1], best[2]
    for r in range(1, rows + 1):
        for c in range(1, cols + 1):
            hx, hy = centre(c, r, g); d = ((hx - x) ** 2 + (hy - y) ** 2) ** 0.5
            if best is None or d < best[0]: best = (d, c, r)
    return best[1], best[2]
def labels_from(jsonl):
    out = []
    for line in open(jsonl, encoding='utf-8'):
        p = json.loads(line); tr = p['traits']; st = tr[-1][1].split(';')
        nm = tr[-1][0].split(';')[4] if len(tr[-1][0].split(';')) > 4 else ''
        if st[0] != 'Main Map' or not nm.startswith('Label'): continue
        labs = [t[1] for t in tr if t[0].startswith('label;') and t[1].strip() and not t[1].strip().startswith(('{', '<'))]
        if labs and labs[-1] not in ('true', 'false'): out.append((labs[-1].strip(), int(st[1]), int(st[2])))
    return out
if __name__ == '__main__':
    path, jl = sys.argv[1], sys.argv[2]
    text = open(path, encoding='utf-8').read()
    m = re.search(r'^board:\s*(\d+)\s+(\d+)', text, re.M); cols, rows = int(m.group(1)), int(m.group(2))
    g = grid(rows > 9)
    tiles = {}
    for t in re.finditer(r'^terrain:\s*(\w+)\s+(.*)$', text, re.M):
        for h in t.group(2).split(): tiles[tuple(int(v) for v in h.split(','))] = t.group(1)
    centres = {(c, r): centre(c, r, g) for r in range(1, rows + 1) for c in range(1, cols + 1)}
    lines = text.split('\n')
    for name, x, y in labels_from(jl):
        c, r = labelplace.place(name, x, y, tiles, centres, g[4])
        for i, l in enumerate(lines):
            mm = re.match(r'^label:\s*(\d+),(\d+)\s+(.*)$', l)
            if mm and mm.group(3).strip() == name:
                if (int(mm.group(1)), int(mm.group(2))) != (c, r): print('%s: %s %s,%s -> %d,%d' % (path.split('/')[-1], name, mm.group(1), mm.group(2), c, r))
                lines[i] = 'label: %d,%d %s' % (c, r, name)
    open(path, 'w', encoding='utf-8').write('\n'.join(lines))
