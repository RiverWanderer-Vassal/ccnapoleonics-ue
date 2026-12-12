#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Reads ccnue.results.Factorial's CSV: main effects, two-way interactions and the mixes (bot thread).

   python3 tools/ai/factorial.py factorial.csv [--stalls half|loss|drop]
A stalled game (no result by the step limit) counts as half a win by default (Fable review, 13 Nov 2026: dropping them
biases against a stall breaker); --stalls loss gives the pessimistic line. A main effect is the score with the idea on
minus off, over all games; an interaction AxB is how much more A helps when B is on than when it is off. 95% intervals
are about 2 SE; nothing is called out below 2 SE, and the best of many mixes is expected to look good by chance.
"""
import csv, sys, math, itertools
mode = sys.argv[sys.argv.index('--stalls') + 1] if '--stalls' in sys.argv else 'half'
allrows = list(csv.DictReader(open(sys.argv[1])))
head = list(allrows[0].keys()); L = head[head.index('cfg') + 1:head.index('score')]
names = dict(A='threatMap', B='withdraw', C='artyRule', D='cavRank', E='realMoves+staging', F='waves', G='squareCalc', H='pace', I='scoreAhead', J='scoreFlags', K='paceNeed')
rows, y = [], []
for r in allrows:
    if r['status'] == 'ok': rows.append(r); y.append(float(r['score']))
    elif r['status'] == 'stuck' and mode != 'drop': rows.append(r); y.append(0.5 if mode == 'half' else 0.0)
n = len(y); mean = sum(y) / n
sd = math.sqrt(sum((v - mean) ** 2 for v in y) / (n - 1)); se = 2 * sd / math.sqrt(n)
stuck = sum(1 for r in allrows if r['status'] == 'stuck'); failed = sum(1 for r in allrows if r['status'] not in ('ok', 'stuck'))
fb = sum(int(r.get('fallbacks') or 0) for r in allrows); rj = sum(int(r.get('rejects') or 0) for r in allrows)
lo, hi = mean - 2 * sd / math.sqrt(n), mean + 2 * sd / math.sqrt(n)
print(f"{len(allrows)} games ({stuck} stalled, counted as {mode}; {failed} failed; {fb} fallbacks, {rj} rejects): score {mean:.3f} (95% {lo:.3f}-{hi:.3f}) against the bot on main; effect SE {se:.3f}")
def eff(sign):
    on = [v for v, s in zip(y, sign) if s > 0]; off = [v for v, s in zip(y, sign) if s < 0]
    return sum(on) / len(on) - sum(off) / len(off)
if L:
    print("main effects (score with the idea on minus off):")
    for k in L:
        e = eff([1 if r[k] == '1' else -1 for r in rows]); print(f"  {k} {names.get(k, k):<18} {e:+.3f}  {'*' if abs(e) > 2 * se else ''}")
    if len(L) > 1:
        print("interactions (how much more A helps when B is on; SE about 2x the main effects'):")
        for a, b in itertools.combinations(L, 2):
            e = 2 * eff([(1 if r[a] == '1' else -1) * (1 if r[b] == '1' else -1) for r in rows])
            print(f"  {a}x{b} {e:+.3f}  {'*' if abs(e) > 4 * se else ''}")
cfg = {}; st = {}
for r, v in zip(rows, y): cfg.setdefault(r['cfg'], []).append(v)
for r in allrows: st.setdefault(r['cfg'], 0); st[r['cfg']] += r['status'] == 'stuck'
def label(c): c = int(c); return ''.join(k for i, k in enumerate(L) if c >> i & 1) or '(none)'
print("mixes by score (games, stalled):")
for c, v in sorted(cfg.items(), key=lambda kv: -sum(kv[1]) / len(kv[1])):
    print(f"  {label(c):<8} {sum(v) / len(v):.3f} ({len(v)}, stalled {st[c]})")
