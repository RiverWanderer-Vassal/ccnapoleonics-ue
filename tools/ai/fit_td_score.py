#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""TD(0)-style corrections for LearnedScore (bot thread, 11 Dec 2026): instead of who won (noisy; fitted win scores
played worse, docs/ai-tactics.md), fit what Stronger's own score will read at the side's next turn start:
  score_next - score = sum_i w_i * f_i  (+ intercept), ridge-regularised, held out by game.
The w are corrections in blocks: what the hand score misses one turn ahead. Terminal rows are skipped.
usage: fit_td_score.py data.csv --out model.txt [--l2 10] [--clip 20]"""
import argparse, csv, zlib
import numpy as np
ap = argparse.ArgumentParser(); ap.add_argument('data'); ap.add_argument('--out'); ap.add_argument('--l2', type=float, default=10.0); ap.add_argument('--clip', type=float, default=20.0)
a = ap.parse_args()
rows = {}
with open(a.data, newline='') as fh:
    r = csv.reader(fh); head = next(r); names = head[6:]
    for row in r:
        if len(row) == len(head): rows.setdefault((row[0], row[1], row[2]), []).append(row)
X, d, g = [], [], []
for k, rs in rows.items():
    if len(rs) > 100: continue
    rs.sort(key=lambda x: int(x[3]))
    for p, q in zip(rs, rs[1:]):
        dv = float(q[5]) - float(p[5])
        if abs(dv) > 500: continue
        X.append([float(v) for v in p[6:]]); d.append(max(-a.clip, min(a.clip, dv))); g.append(k[0])
X, d = np.array(X), np.array(d)
test = np.array([zlib.crc32(x.encode()) % 5 == 0 for x in g])
F = np.column_stack([np.ones(len(d)), X])
def fit(F, y):
    pen = np.full(F.shape[1], a.l2); pen[0] = 0
    return np.linalg.solve(F.T @ F + np.diag(pen), F.T @ y)
w = fit(F[~test], d[~test])
base = np.mean((d[test] - np.mean(d[~test])) ** 2); res = np.mean((d[test] - F[test] @ w) ** 2)
print(f'{len(d)} transitions; held-out MSE: intercept only {base:.2f}, with terms {res:.2f} (R2 {1 - res / base:.3f})')
w = fit(F, d)
lines = [f'# TD corrections in blocks (fit_td_score.py), l2={a.l2}, {len(d)} transitions']
for n, x in zip(names, w[1:]):
    lines.append(f'{n} = {x:.6f}'); print(f'  {n:10s} {x:+.4f}')
if a.out: open(a.out, 'w').write('\n'.join(lines) + '\n')
