# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Human tendencies from extracted logs (ev/*.json): what the bot can be compared against.
python3 -I human_stats.py <dir of event json> > report"""
import sys, json, glob, collections
sys.path.insert(0, 'tools/ai')
from extract import arm

C = collections.Counter
def hand_nations(ev, hand):
    """Nations of the side owning this hand: units it attacked from on its own turns."""
    s = set()
    for e in ev:
        if e['k'] == 'attack' and e['unit'] and e['side'] == hand: s.add(e['unit']['nation'])
    return s

files = sorted(glob.glob(sys.argv[1] + '/*.json'))
WANT = set(sys.argv[2].split(',')) if len(sys.argv) > 2 else None
import re
def norm(code, scen):
    c = (code or '').replace(' ', '')
    m = re.match(r'^([A-Z]{1,2})(\d{3})$', c)
    if m: return m.group(1) + m.group(2)
    m = re.match(r'^(\d{3})\b', (code or scen or '').strip())
    if m: return {'0': 'B', '1': 'S', '2': 'R', '3': 'A', '4': 'P', '5': 'M'}.get(m.group(1)[0], '?') + m.group(1)
    return c
cards = C(); tac = C(); ss_target = C(); tac_when = C()
cav_vs_inf = C()          # (target blocks, squared?) for cavalry attacks on infantry not already in square
target_blocks = C(); target_blocks_arm = C(); focus = C(); combined = 0; attacks = 0
ignore = C(); turns = []; games = 0; scout = C()
for f in files:
    g = json.load(open(f)); ev = g['events']
    if not ev or len(ev) < 50 or 'Epic' in g['module'] or g['version'].startswith('3'): continue
    if WANT and norm(g['code'], g.get('scenario', '')) not in WANT: continue
    games += 1; turns.append(max(e['turn'] for e in ev))
    for i, e in enumerate(ev):
        if e['k'] == 'play':
            if e['deck'] == 'cmd': cards[e['card']] += 1
            else:
                tac[e['card']] += 1
                own = e['hand'] == e['side']
                tac_when[(e['card'], 'own turn' if own else 'opponent turn')] += 1
                if e['card'] == 'Short Supply':
                    for x in ev[i + 1:i + 6]:
                        if x['k'] == 'target' and x['unit']:
                            mine = x['unit']['nation'] in hand_nations(ev, e['hand'])
                            ss_target[('own' if mine else 'enemy', arm(x['unit']), x['unit']['blocks'])] += 1
                            break
        if e['k'] == 'attack' and e['unit']:
            a = e['unit']; tgt = None
            for x in ev[i + 1:i + 4]:
                if x['k'] == 'target' and x['unit']: tgt = x; break
            if not tgt: continue
            attacks += 1; t = tgt['unit']
            target_blocks[t['blocks']] += 1; target_blocks_arm[(arm(a), arm(t), t['blocks'])] += 1
            if arm(a) == 'CAV' and arm(t) == 'INF' and not t['square']:
                sq = any(x['k'] == 'square' for x in ev[i + 1:i + 8] if x['k'] != 'roll') and not any(x['k'] == 'roll' for x in ev[i + 1:i + 2])
                # squared before the roll?
                sq = False
                for x in ev[i + 1:i + 10]:
                    if x['k'] == 'roll': break
                    if x['k'] == 'square': sq = True; break
                cav_vs_inf[(t['blocks'], 'square' if sq else 'no square')] += 1
        if e['k'] == 'combined': combined += 1
        if e['k'] == 'ignore': ignore[e['n']] += 1
    # Scout: draws 2 choose 1 counted elsewhere

print(f"games {games}, turns per side median {sorted(turns)[len(turns)//2] if turns else 0}")
print("\nCommand cards played:"); tot = sum(cards.values())
for k, v in cards.most_common(): print(f"  {k:32s} {v:5d}  {100*v/tot:5.1f}%")
print("\nTactician cards played:"); tt = sum(tac.values())
for k, v in tac.most_common(): print(f"  {k:32s} {v:5d}  {100*v/tt:5.1f}%")
print("\nTactician card timing:")
for k, v in sorted(tac_when.items()): print(f"  {k[0]:32s} {k[1]:14s} {v}")
print("\nShort Supply targets (own/enemy, arm, blocks):")
for k, v in ss_target.most_common(): print(f"  {k}  {v}")
print(f"\nAttacks {attacks}; target blocks: " + ", ".join(f"{b}: {100*v/attacks:.0f}%" for b, v in sorted(target_blocks.items())))
print(f"Combined Arms additions per 100 attacks: {100*combined/max(1,attacks):.1f}")
print("\nCavalry attacking infantry (not in square): did the infantry form square?")
for b in sorted(set(k[0] for k in cav_vs_inf)):
    s = cav_vs_inf[(b, 'square')]; n = cav_vs_inf[(b, 'no square')]
    print(f"  target {b} blocks: square {s}, no square {n}  ({100*s/max(1,s+n):.0f}% squared)")
print("\nFlags ignored per declaration:", dict(sorted(ignore.items())))
print("\nAttacks by attacker arm -> target arm (share of that attacker's attacks):")
by_a = C()
for (a, t, b), v in target_blocks_arm.items(): by_a[a] += v
pair = C()
for (a, t, b), v in target_blocks_arm.items(): pair[(a, t)] += v
for (a, t), v in sorted(pair.items()): print(f"  {a} -> {t}: {100*v/by_a[a]:.0f}%")
