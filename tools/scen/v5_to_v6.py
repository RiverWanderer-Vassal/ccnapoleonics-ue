# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Convert a v5 scenario (pieces dumped by java/V5Pieces + the save's battle notes) into a v6 scenario text draft.
python3 v5_to_v6.py <pieces.jsonl> <notes.txt> <code> <collection>  > scenario.txt
Objectives, exits and national-rule lines are added by hand afterwards (see the generated '# TODO' lines)."""
import sys, json, re, math
from collections import Counter, defaultdict

pj, notesf, code, collection = sys.argv[1:5]
MODE = sys.argv[5] if len(sys.argv) > 5 else ''
EPIC = MODE in ('epic', 'gb', 'xgbb', 'xgbw')   # the EPIC board of the Epic v4 module (20 x 11)
GB = MODE == 'gb'   # the Grand Battle board (26 x 11; grid fitted to GBAusterlitz)
# the extended Grand Battle maps (28 x 11, own board art): Borodino (xGBB.jpg) and Waterloo (map_xgbR2.jpg), grids fitted to the saves
XGB = {'xgbb': (96, 134, '9 19 28 37 47', 'board_xgb_borodino.jpg'), 'xgbw': (99, 137, '9 17 26 35 43', 'board_xgb_waterloo.jpg')}.get(MODE)
COLS, ROWS = (28, 11) if XGB else (26, 11) if GB else (20, 11) if EPIC else (13, 9)
Y0, DY, X0, XE, DX = (XGB[1], 75.8, XGB[0], XGB[0] + 43.75, 87.5) if XGB else (133, 75.8, 95, 138.75, 87.5) if GB else (134, 75.8, 103, 146.5, 87.5) if EPIC else (133, 75.33, 75, 118.5, 87)
notes = open(notesf, encoding='utf-8').read()

NATIONS = ['French', 'British', 'Portuguese', 'Spanish', 'Russian', 'Austrian', 'Prussian']
NATIONS_UP = [x.upper() for x in NATIONS]
TYPE = {  # v5 piece name (without nation) -> v6 code
    'Line Infantry': 'LN', 'Light Infantry': 'LT', 'Grenadier Infantry': 'GR', 'Militia Infantry': 'MI',
    'Swiss Infantry': 'SW', 'Young Guard': 'YG', 'Old Guard': 'OG', 'Rifle Light Infantry': 'RL', 'Grenzer Light Infantry': 'GRZ', 'Reserve Infantry': 'RI', 'Militia Cavalry': 'MC', 'Militia Lancer Cavalry': 'MLNCR', 'Militia Light Lancer Cavalry': 'MLNCR', 'Guard Cuirassier Cavalry': 'GCU', 'Light Guard Infantry': 'GLT', 'Grenadier Guard Infantry': 'GG', 'Guard Grenadier Infantry': 'GG',
    'Highland Infantry': 'HI', 'Light Cavalry': 'LC', 'Heavy Cavalry': 'HC', 'Cuirassier Cavalry': 'CU',
    'Light Lancer Cavalry': 'LNCR', 'Light Cossack Cavalry': 'COS', 'Guard Heavy Cavalry': 'GHC',
    'Guard Light Cavalry': 'GLC', 'Foot Artillery': 'FA', 'Horse Artillery': 'HA', 'Guard Foot Artillery': 'GFA', 'Guard Horse Artillery': 'GHA',
}

def hexof(x, y):
    r = round((y - Y0) / DY) + 1
    c = round((x - X0) / DX) + 1 if r % 2 == 1 else round((x - XE) / DX) + 1
    return c, r
def nearest_hex(x, y):
    best = None
    for r in range(1, ROWS + 1):
        for c in range(1, COLS + 1):
            hx = X0 + DX * (c - 1) if r % 2 == 1 else XE + DX * (c - 1)
            hy = Y0 + DY * (r - 1)
            d = (hx - x) ** 2 + (hy - y) ** 2
            if best is None or d < best[0]: best = (d, c, r)
    return best[1], best[2]

pieces = []
for line in open(pj, encoding='utf-8'):
    p = json.loads(line); tr = p['traits']; base = tr[-1]
    st = base[1].split(';')
    if not st or st[0] != 'Main Map': continue
    x, y = int(st[1]), int(st[2])
    name = base[0].split(';')[4] if len(base[0].split(';')) > 4 else ''
    name = name.split('/')[0]
    img = base[0].split(';')[3] if len(base[0].split(';')) > 3 else ''
    rot = None; labels = []
    for t, s in tr:
        if t.startswith('rotate;'):
            try: rot = int(s)
            except ValueError: rot = None
        if t.startswith('label;'): labels.append(s)
    pieces.append(dict(name=name, img=img, x=x, y=y, rot=rot, labels=labels, traits=tr))

terrain = defaultdict(list); fieldworks = []; labels = {}; raw_labels = []; units = []; leaders = []
rivers = []; river_ends = []
rivertiles = {}   # the set-up's own river tile and turn per hex (forks and ends cannot be worked out from the neighbours)
for p in pieces:
    n = p['name']; c, r = hexof(p['x'], p['y'])
    on = 1 <= r <= ROWS and 1 <= c <= (COLS if r % 2 == 1 else COLS - 1)
    if n.startswith('Label') and p['labels']:
        txt = next((l for l in p['labels'] if l.strip() and not l.strip().startswith(('{', '<'))), '').strip()
        if txt and txt not in ('true', 'false'):
            raw_labels.append((txt, p['x'], p['y']))   # placed once the terrain is known (labels.py)
        continue
    # a terrain tile can carry its own name (Mark, 10 Nov 2026: Talavera's Portina Brook is on its river tile, not a
    # Label piece); banners, highlights and stars carry side names, not place names
    if not n.startswith(('banner', 'Highlight', 'Star', 'Green Star', 'Grey Star')):
        for t, s in p['traits']:
            if t.startswith('label;') and 'Change Label' in t and s.strip() and not s.strip().startswith(('{', '<')) and s.strip() not in ('true', 'false'):
                nm = s.strip(); raw_labels.append((nm.title() if nm.isupper() else nm, p['x'], p['y']))
    if not on: continue
    m = re.match(r'(Hill|Forest|Town)? ?-? ?Fieldworks ?(\d)', n)
    if m:
        under = {'Hill': 'HILL', 'Forest': 'FOREST', 'Town': 'TOWN'}.get(m.group(1) or '', None)
        if under: terrain[under].append((c, r))
        k = int(m.group(2)); rot = p['rot'] or 0
        # v5 hexsides 1=NE 2=E 3=SE 4=SW 5=W 6=NW; at rotation 0 the works cover sides 2..k+1, clockwise per step
        sides = [((1 + rot + i) % 6) + 1 for i in range(k)]
        names = {1: 'NE', 2: 'E', 3: 'SE', 4: 'SW', 5: 'W', 6: 'NW'}
        fieldworks.append(((c, r), [names[s] for s in sides]))
        continue
    if n in ('Forest',): terrain['FOREST'].append((c, r))
    elif n == 'Hill': terrain['HILL'].append((c, r))
    elif n == 'Rugged Hill': terrain['RUGGED_HILL'].append((c, r))
    elif n in ('Town', 'Castle', 'Tower'): terrain['TOWN'].append((c, r))   # a castle or tower plays as a town (as B006's Fortress of Almeida)
    elif n == 'Church': terrain['CHURCH'].append((c, r))
    elif n == 'Orchard': terrain['ORCHARD'].append((c, r))
    elif n == 'Walled Farm': terrain['WALLED_FARM'].append((c, r))
    elif n == 'Walled Garden': terrain['WALLED_GARDEN'].append((c, r))
    elif n == 'Lake': terrain['LAKE'].append((c, r))
    elif n == 'Frozen Lake': terrain['FROZEN_LAKE'].append((c, r))   # 2026 Terrain Chart (EPIC13 Eylau)
    elif n == 'Sand Quarry': terrain['SAND_QUARRY'].append((c, r))
    elif n == 'Windmill': terrain['WINDMILL'].append((c, r))   # a Building type hex that plays as a Town (2026 Terrain Chart)
    elif n == 'Fortress of Almeida': terrain['TOWN'].append((c, r)); print('# FORTRESS %d,%d' % (c, r), file=sys.stderr)
    elif n.startswith('Highlight '): print('# HIGHLIGHT %s %d,%d' % (n.split()[1], c, r), file=sys.stderr)
    elif n == 'Marsh': terrain['MARSH'].append((c, r))
    elif n.startswith('Bridge'): terrain['BRIDGE'].append((c, r)); rivertiles[(c, r)] = (p['img'].replace('tile_RiverY (right).png', 'tile_RiverYRight.png'), p['rot'])
    elif n.startswith('River Ford'): terrain['FORD'].append((c, r))
    elif n.startswith('River'):
        rivertiles[(c, r)] = (p['img'].replace('tile_RiverY (right).png', 'tile_RiverYRight.png'), p['rot'])
        # a river's source (River End tile) is impassable like a river unless the scenario makes the entire river fordable (Mark, 3 Nov 2026)
        (river_ends if 'End' in n or 'End' in p['img'] else rivers).append((c, r))
    else:
        nat = next((x for x in NATIONS if n.startswith(x + ' ')), None)
        marks = {t.split(';')[1]: st for t, st in p['traits'] if t.startswith('mark;')}
        if not nat and marks.get('Army') in NATIONS and marks.get('UNIT') == '1':
            # a unit fighting with another army's blocks (e.g. Hanoverian Line Infantry: Portuguese, brown blocks)
            t = next((k for k in sorted(TYPE, key=len, reverse=True) if n.endswith(' ' + k)), None)
            if t: nat = marks['Army']; n = nat + ' ' + t; print('# AS %s: %s %d,%d' % (marks['Army'], p['name'], c, r), file=sys.stderr)
        if not nat and n.startswith(('Hanoverian ', 'Brunswick ', 'Nassau ', 'Dutch ')):   # GG03: the brown blocks, Portuguese rules
            nat = 'Portuguese'; n = 'Portuguese ' + n.split(' ', 1)[1]; print('# AS Portuguese: %s %d,%d' % (p['name'], c, r), file=sys.stderr)
        if not nat:
            if n and not n.startswith(('stack', 'deck', 'side ', 'French VB', 'Allies VB', 'Stats', 'TacPrompt', 'Start Panel', 'Orders Helper', 'Allies Icon', 'French Icon')): print('# OTHER PIECE', n, '%d,%d' % (c, r), file=sys.stderr)
            continue
        rest = n[len(nat) + 1:]
        props = {t.split(';')[1]: st for t, st in p['traits'] if t.startswith(('PROP;', 'mark;'))}
        if rest == 'Leader':
            nm = props.get('LeaderName') or props.get('dName')
            # GB saves keep the name in the "Change Label" trait's text (e.g. Poniatowski), not a property
            if not nm: nm = next((l.strip() for t, l in p['traits'] if t.startswith('label;') and 'changeLabel' in t and l.strip() and not l.strip().startswith('{')), None)
            leaders.append([nat.upper(), (nm or (nat + ' Leader')).replace(' ', '_'), (c, r)])
        elif rest == 'Garrison':   # a Garrison block (GMT deck) left in a building
            units.append([nat.upper(), 'GAR', (c, r), None])
        elif rest == 'Rocket Artillery':
            units.append([nat.upper(), 'RB', (c, r), props.get('Strength')])
        elif rest == 'Royal Carabinier Cavalry':   # JM02: the Spanish cuirassiers without cuirasses, 4 blocks
            units.append([nat.upper(), 'HC', (c, r), '4'])
        elif rest.startswith('Veteran ') and rest[8:] in TYPE:   # AC04, JM03: Spanish veterans rated as their Portuguese equivalents
            units.append(['SPANISH' if TYPE[rest[8:]] == 'GR' else 'PORTUGUESE', TYPE[rest[8:]], (c, r), props.get('Strength')])   # (no Portuguese Grenadiers)
        elif rest in TYPE and nat == 'Spanish' and TYPE[rest] == 'HA':   # no Spanish horse artillery: British blocks stand in (AC03, JM02, JM03)
            units.append(['BRITISH', 'HA', (c, r), props.get('Strength')])
        elif rest in TYPE:
            units.append([nat.upper(), TYPE[rest], (c, r), props.get('Strength')])
        elif rest.endswith(' (Conscript)') and rest[:-12] in TYPE:   # French conscripts: the unit type with the conscript flag
            units.append([nat.upper(), TYPE[rest[:-12]], (c, r), props.get('Strength'), 'conscript'])
        else:
            print('# UNKNOWN PIECE', n, (c, r), file=sys.stderr)

# sides: which army is at the top
rows = defaultdict(list)
for u in units: rows[u[0]].append(u[2][1])
french = 'FRENCH'; french_head = 'French'
if french not in rows:   # a battle without the French (Kolin, Balaclava, Campo Maior...): the army lower on the map takes its place
    avg = {n: sum(v) / len(v) for n, v in rows.items()}; cnt = Counter(u[0] for u in units)
    low = [n for n in avg if avg[n] >= (ROWS + 1) / 2] or list(avg)
    french = max(low, key=lambda n: cnt[n]); french_head = french.capitalize(); rows.setdefault(french, [ROWS])
allied = Counter(u[0] for u in units if u[0] != french).most_common(1)[0][0]
# the Allied army as the battle notes head it (e.g. "British Army" also when most of its blocks are brown Portuguese ones)
heads = [h.strip() for h in re.findall(r'^\s*([A-Z][\w\- ]*?) Army\b', notes, re.M) if h.strip().upper() not in ('FRENCH', french)]
allied_head = heads[0] if heads else allied.capitalize()
if allied_head.upper() in NATIONS_UP: allied = allied_head.upper()
top = french if sum(rows[french]) / len(rows[french]) < (ROWS + 1) / 2 else allied
bottom = allied if top == french else french
side_of = lambda nat: 'TOP' if (nat == french) == (top == french) else 'BOTTOM'

def section(title):
    m = re.search(title + r'\s*\n(.*?)(?:\n\s*\n|$)', notes, re.S)
    return m.group(1) if m else ''
def army_block(nat):
    head = french_head if nat == french else allied_head
    m = re.search(re.escape(head) + r' Army[^\n]*\n(?:[^•\n][^\n]*\n)*(.*?)(?:\n\s*\n|\Z)', notes, re.S)
    return m.group(1) if m else ''
def info(nat):
    b = army_block(nat)
    cmd = re.search(r'Commander:\s*(.+)', b); cards = re.search(r'(\d+) Command Cards', b)
    return (cmd.group(1).strip() if cmd else ''), (int(cards.group(1)) if cards else 5), ('Move First' in b)
vb = re.search(r'Victory\s*\n\s*(\d+)', notes)
title = notes.strip().split('\n')[0]
m = re.match(r'\s*\w+\s*-?\s*(.*?)\s*-\s*(\d.*)$', title)
name, date = (m.group(1), m.group(2)) if m else (title, '')

out = []
out.append('code: ' + code)
out.append('collection: ' + collection)
out.append('name: ' + name)
out.append('date: ' + date)
out.append('board: %d %d' % (COLS, ROWS))
if XGB: out.append('sections: ' + XGB[2]); out.append('boardart: ' + XGB[3])
for sd, nat in (('TOP', top), ('BOTTOM', bottom)):
    cmd, cards, first = info(nat)
    out.append('side: %s %s %s cards=%d%s commander=%s' % (sd, (french_head if nat == french else allied_head).replace(' ', '_'), nat, cards, ' first' if first else '', cmd.replace(' ', '_')))
out.append('banners: ' + (vb.group(1) if vb else '6'))
fordable = 'fordable' in notes.lower() and 'impassable' not in notes.lower()
rk = 'FORDABLE_RIVER' if fordable else 'RIVER'
if 'fordable' in notes.lower() and 'impassable' in notes.lower(): out.append('# TODO river: notes mention both fordable and impassable rivers - split by hand')
terrain[rk] += rivers
terrain['RIVER' if rk == 'FORDABLE_RIVER' and not re.search(r'\b(entire|all)\b', notes.lower()) else rk] += river_ends
for k in ('FOREST', 'HILL', 'RUGGED_HILL', 'TOWN', 'WINDMILL', 'CHURCH', 'WALLED_FARM', 'WALLED_GARDEN', 'ORCHARD', 'LAKE', 'FROZEN_LAKE', 'MARSH', 'SAND_QUARRY', 'FORDABLE_RIVER', 'RIVER', 'BRIDGE', 'FORD'):
    if terrain[k]: out.append('terrain: %s %s' % (k, ' '.join('%d,%d' % h for h in sorted(set(terrain[k]), key=lambda h: (h[1], h[0])))))
for (c, r), (img, rot) in sorted(rivertiles.items(), key=lambda kv: (kv[0][1], kv[0][0])):
    if img: out.append('rivertile: %d,%d %s %d' % (c, r, img[0].lower() + img[1:], (6 - (rot or 0)) % 6))   # v5 turns the other way
for (h, sides) in fieldworks: out.append('fieldworks: %d,%d %s' % (h[0], h[1], ' '.join(sides)))
import os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import labels as labelplace
tiles = {h: k for k, hs in terrain.items() for h in hs}
centres = {(c, r): (X0 + DX * (c - 1) if r % 2 == 1 else XE + DX * (c - 1), Y0 + DY * (r - 1))
           for r in range(1, ROWS + 1) for c in range(1, COLS + 1)}
for txt, lx, ly in raw_labels: labels[labelplace.place(txt, lx, ly, tiles, centres, DX, labels)] = txt
for (c, r), t in sorted(labels.items(), key=lambda kv: (kv[0][1], kv[0][0])): out.append('label: %d,%d %s' % (c, r, t))
import os
ARC = {(u['nation'], u['code']): u['blocks'] - (1 if u.get('paper') else 0) for u in json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'arc2026.json')))}
ARC[('FRENCH', 'SW')] = ARC[('SPANISH', 'SW')] = 5
for u in sorted(units, key=lambda u: (side_of(u[0]), u[2][1], u[2][0])):
    nat, cd, (c, r), st = u[:4]
    std = ARC.get((nat, cd))
    if std is None: print('# NO ARC TYPE', nat, cd, file=sys.stderr)
    extra = '' if st is None or std is None or int(st) == std else ' blocks=' + st
    if len(u) > 4: extra += ' ' + u[4]
    out.append('unit: %s %s %s %d,%d%s' % (side_of(nat), nat, cd, c, r, extra))
for nat, nm, (c, r) in leaders:
    # a v5 leader piece's nation is only its look; the side is the army whose units it stands with
    u = next((x for x in units if x[2] == (c, r)), None)
    lnat = u[0] if u else nat
    out.append('leader: %s %s %s %d,%d' % (side_of(lnat), lnat, nm, c, r))
sr = notes[notes.find('Special Rules') + len('Special Rules'):] if 'Special Rules' in notes else ''
for para in re.split(r'\n\s*\n', sr):
    t = ' '.join(l.strip() for l in para.strip().split('\n')).strip(' •-')
    if t and t.lower() != 'none': out.append('rule: ' + t)
print('\n'.join(out))
