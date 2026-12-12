#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Epic v4 save -> CCN UE converted position (Overrides CONVERT payload).

Input: the piece dump of a v4 save (harness/V4Dump.java: map, x,y, location, BasicName, name, properties, markers),
the UE scenario's pieces and card names (ccnue.legacy.V4Import prints them), and the side and turn that now start.
Units are matched to the UE scenario's pieces of the same side and type by the smallest total distance from where
they set up (same-type units are interchangeable); v4 Leaders carry no names, so they are matched the same way.
Prints the payload and a report of every match for checking.

  v4_to_ue.py dump.tsv uepieces.tsv SIDE TURN > payload.txt
"""
import sys, re, itertools

V4_TYPES = {  # v4 BasicName -> UE type code (by army)
    'Line Infantry': 'LN', 'Light Infantry': 'LT', 'Grenadier Infantry': 'GR', 'Young Guard': 'YG', 'Old Guard': 'OG',
    'Militia Infantry': 'MI', 'Foot Artillery': 'FA', 'Horse Artillery': 'HA', 'Guard Foot Artillery': 'GFA',
    'Guard Horse Artillery': 'GHA', 'Light Cavalry': 'LC', 'Heavy Cavalry': 'HC', 'Cuirassier Cavalry': 'CU',
    'Guard Heavy Cavalry': 'GHC', 'Guard Light Cavalry': 'GLC', 'Lancer Cavalry': 'LNCR', 'Light Lancer Cavalry': 'LNCR',
    'Light Guard Infantry': 'GLT', 'Grenadier Guard Infantry': 'GG', 'Light Cossack Cavalry': 'COS',
    'Guard Cuirassier Cavalry': 'GCU',
}
ARMY = {'French': ('BOTTOM', 'FRENCH'), 'Russian': ('TOP', 'RUSSIAN')}


def hex_of(x, y):
    """Epic Map pixels -> UE hex (c, r): rows 75.8 px apart from y=132 (row 1 at the top); odd rows full, columns
    87.5 px apart from x=103, even rows offset by half a hex."""
    r = round((y - 132) / 75.8) + 1
    base = 103 if r % 2 == 1 else 103 + 43.75
    c = round((x - base) / 87.5) + 1
    return c, r


def dist(a, b):
    def cube(c, r):  # offset rows, odd rows full (shifted left): convert to cube coordinates
        q = c - (r - (r & 1 ^ 1)) // 2
        return q, r, -q - r
    (q1, r1, s1), (q2, r2, s2) = cube(*a), cube(*b)
    return max(abs(q1 - q2), abs(r1 - r2), abs(s1 - s2))


def assign(cost):
    """Minimum-cost assignment (rows to columns, rows <= columns): Hungarian method via scipy when present."""
    try:
        from scipy.optimize import linear_sum_assignment
        r, c = linear_sum_assignment(cost)
        return dict(zip(r, c))
    except ImportError:
        best = None
        for perm in itertools.permutations(range(len(cost[0])), len(cost)):
            v = sum(cost[i][perm[i]] for i in range(len(cost)))
            if best is None or v < best[0]: best = (v, perm)
        return dict(enumerate(best[1]))


def norm(s):
    return re.sub(r'[^a-z0-9]', '', s.lower())


def main(dump, uefile, side, turn):
    rows = [l.rstrip('\n').split('\t') for l in open(dump, encoding='utf-8')]
    ue = [l.rstrip('\n').split('\t') for l in open(uefile, encoding='utf-8')]
    pieces = [u for u in ue if u[0].isdigit()]
    cards = {norm(u[2]): u[1] for u in ue if u[0] == 'CARD'}
    tacs = {norm(u[2]): u[1] for u in ue if u[0] == 'TAC'}
    cards.update({'counterattack': cards.get('counterattack', 'COUNTER_ATTACK')})
    rep = []
    # units and Leaders on the battlefield (rows 1-11)
    groups = {}
    for r in rows:
        if r[0] != 'Main Map': continue
        name = r[3]
        army = name.split(' ')[0]
        if army not in ARMY: continue
        x, y = map(int, r[1].split(','))
        rest = name[len(army) + 1:]
        if rest == 'Leader': code = 'LDR'
        elif rest in V4_TYPES: code = V4_TYPES[rest]
        else: continue
        sd, nat = ARMY[army]
        strength = int(re.search(r'Strength=(\d+)', '\t'.join(r)).group(1)) if 'Strength=' in '\t'.join(r) else 1
        on = 100 <= y <= 930
        if not on: continue   # off the battlefield: on a banner track (eliminated)
        groups.setdefault((sd, nat, code), []).append((hex_of(x, y), strength, name))
    payload, seen = [], set()
    for key in sorted(set(list(groups) + [(u[1], u[2], u[3]) for u in pieces if u[4] != '-'])):
        ups = [u for u in pieces if (u[1], u[2], u[3]) == key]
        vs = groups.get(key, [])
        if len(vs) > len(ups):
            rep.append('UNMATCHED %s: %d in v4, %d in UE' % (key, len(vs), len(ups))); vs = vs[:len(ups)]
        start = [tuple(map(int, u[4].split(','))) if u[4] != '-' else (99, 99) for u in ups]
        if vs:
            m = assign([[dist(v[0], s) for s in start] for v in vs])
        else:
            m = {}
        used = set()
        for i, v in enumerate(vs):
            u = ups[m[i]]; used.add(m[i])
            payload.append('U%s=%d,%d,%d' % (u[0], v[0][0], v[0][1], v[1]))
            rep.append('%-8s %-10s %-4s %-14s set up %-6s now %d,%d blocks %d' % (key[0], key[1], key[2], u[5] if u[5] != 'null' else '', u[4], v[0][0], v[0][1], v[1]))
        for j, u in enumerate(ups):
            if j not in used:
                payload.append('G%s' % u[0]); rep.append('%-8s %-10s %-4s %-14s set up %-6s now gone' % (key[0], key[1], key[2], u[5] if u[5] != 'null' else '', u[4]))
    # banners: enemy units on each side's banner track (French track at the bottom edge, Allies' at the top)
    fr = sum(1 for r in rows if r[0] == 'Main Map' and r[3].startswith('Russian') and V4_TYPES.get(r[3][8:]) and int(r[1].split(',')[1]) > 930)
    al = sum(1 for r in rows if r[0] == 'Main Map' and r[3].startswith('French') and V4_TYPES.get(r[3][7:]) and int(r[1].split(',')[1]) < 100)
    payload.append('B=TOP:%d,BOTTOM:%d' % (al, fr)); rep.append('banners: Allies %d, French %d' % (al, fr))
    def cardlist(pred, table):
        out = []
        for r in rows:
            if pred(r):
                k = norm(r[3])
                if k not in table: rep.append('UNKNOWN CARD ' + r[3]); continue
                out.append(table[k])
        return out
    is_cmd = lambda r: 'Cardtype=Command' in r
    is_tac = lambda r: 'Cardtype=Tactician' in r
    payload.append('HBOTTOM=' + ','.join(cardlist(lambda r: r[0] == 'French Hand' and is_cmd(r), cards)))
    payload.append('HTOP=' + ','.join(cardlist(lambda r: r[0] == 'Allies Hand' and is_cmd(r), cards)))
    payload.append('TBOTTOM=' + ','.join(cardlist(lambda r: r[0] == 'French Hand' and is_tac(r), tacs)))
    payload.append('TTOP=' + ','.join(cardlist(lambda r: r[0] == 'Allies Hand' and is_tac(r), tacs)))
    payload.append('R=' + ','.join(cardlist(lambda r: r[0] == 'Courier Rack' and is_cmd(r), cards)))
    # discards: the discard pile, and cards played and waiting to be discarded (play areas)
    disc = cardlist(lambda r: (r[0] == 'Epic Command Cards' and r[2] in ('Discard Pile', 'offboard') and is_cmd(r))
                    or (r[0] == 'Main Map' and is_cmd(r)), cards)
    payload.append('D=' + ','.join(disc))
    payload.append('E=' + ','.join(cardlist(lambda r: r[0] == 'Epic Command Cards' and r[2] == 'Tactician Discard Pile' and is_tac(r), tacs)))
    payload.append('A=%s,%s' % (side, turn))
    print(';'.join(payload))
    sys.stderr.write('\n'.join(rep) + '\n')


if __name__ == '__main__':
    main(*sys.argv[1:5])
