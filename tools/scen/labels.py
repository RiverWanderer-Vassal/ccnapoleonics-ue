# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Where a v5 place-name label belongs on the v6 board (Mark, 10 Nov 2026: Vimeiro's name sat a row below its town).
v5 draws a name between hexes, above or below what it names, so the hex nearest the text is often the wrong one. A name
goes to the nearest hex of the terrain it names (a river name to a river hex, a hill name to a hill, a wood to a forest,
a village to a building) within about one hex of the text, else the nearest hex. Used by v5_to_v6.py and fix_labels.py;
engine/test ScenarioLabelTest checks the results."""
import re
BUILDINGS = {'TOWN', 'WINDMILL', 'WALLED_FARM', 'WALLED_GARDEN', 'CHURCH', 'ORCHARD', 'SAND_QUARRY'}
WATER = {'RIVER', 'FORDABLE_RIVER', 'FORD', 'BRIDGE', 'LAKE', 'FROZEN_LAKE'}
HILLS = {'HILL', 'RUGGED_HILL'}
def kind(name):
    """What a name says it names: water, hill, forest, marsh, or None (a place: a building, else anything)."""
    n = name.lower()
    if re.search(r'\b(river|stream|brook|creek|rio|arroyo|canal|mere|lake|pond|ford)\b', n): return 'water'
    if re.search(r'\b(hill|hills|heights|ridge|ridgeline|plateau|knoll)\b', n): return 'hill'
    if re.search(r'\b(wood|woods|forest|copse|grove)\b', n): return 'forest'
    if re.search(r'\b(marsh|marshes|swamp|swamps|bog)\b', n): return 'marsh'
    return None
def fits(k, t):
    if k == 'water': return t in WATER
    if k == 'hill': return t in HILLS
    if k == 'forest': return t == 'FOREST'
    if k == 'marsh': return t == 'MARSH'
    return t in BUILDINGS
def place(name, x, y, tiles, centres, reach, taken=()):
    """tiles: hex -> terrain; centres: hex -> (x, y) on the v5 map; reach: one hex's width. The hex for the name."""
    k = kind(name); near = sorted(centres, key=lambda h: (centres[h][0] - x) ** 2 + (centres[h][1] - y) ** 2)
    first = near[0]
    if fits(k, tiles.get(first)) or (k in (None, 'hill', 'forest') and tiles.get(first) in BUILDINGS): return first
    for h in near:
        if ((centres[h][0] - x) ** 2 + (centres[h][1] - y) ** 2) ** 0.5 > reach * 1.15: break
        if h not in taken and fits(k, tiles.get(h)): return h
    return first
