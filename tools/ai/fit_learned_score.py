#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Fit LearnedScore's corrections (bot thread, 10 Dec 2026) from LearnData's self-play positions.

logit P(side to move wins) = b + a * score + sum_i w_i * f_i, with Stronger's score as the main term and an L2 penalty
on the corrections w only, so the result stays the hand score unless the data clearly says otherwise. Held out by game.
Writes the corrections in blocks (w_i / a), the format LearnedScore.Model.parse reads.

usage: fit_learned_score.py data.csv [more.csv ...] --out model.txt [--l2 1.0] [--maxrows 200] [--only a,b,c]
"""
import argparse, csv, math, sys, zlib
import numpy as np


def load(paths, maxrows):
    names, X, y, s, g, fx = None, [], [], [], [], []
    for p in paths:
        with open(p, newline='') as fh:
            r = csv.reader(fh); head = next(r)
            if names is None: names = head[6:]
            rows = {}
            for row in r:
                if len(row) != len(head): continue
                rows.setdefault(row[0] + row[1], []).append(row)
            for k, rs in rows.items():
                if len(rs) > maxrows: continue   # a stalled game
                for row in rs:
                    y.append(float(row[4])); s.append(float(row[5])); X.append([float(v) for v in row[6:]]); g.append(k); fx.append(row[1] + ' ' + row[2])
    return names, np.array(X), np.array(y), np.array(s), g, fx


def fit(F, y, pen, iters=50):
    """Newton's method for logistic regression; pen[j] is the L2 weight on column j."""
    w = np.zeros(F.shape[1])
    for _ in range(iters):
        z = F @ w; p = 1 / (1 + np.exp(-np.clip(z, -30, 30)))
        grad = F.T @ (p - y) + pen * w
        H = (F * (p * (1 - p))[:, None]).T @ F + np.diag(pen + 1e-9)
        step = np.linalg.solve(H, grad); w -= step
        if np.max(np.abs(step)) < 1e-8: break
    return w


def logloss(F, y, w):
    p = 1 / (1 + np.exp(-np.clip(F @ w, -30, 30))); p = np.clip(p, 1e-9, 1 - 1e-9)
    return float(-np.mean(y * np.log(p) + (1 - y) * np.log(1 - p))), float(np.mean(((p > 0.5) == (y > 0.5))[y != 0.5]))


def main():
    ap = argparse.ArgumentParser(); ap.add_argument('data', nargs='+'); ap.add_argument('--out'); ap.add_argument('--l2', type=float, default=1.0)
    ap.add_argument('--maxrows', type=int, default=200); ap.add_argument("--only"); ap.add_argument("--fe", type=float, default=20.0)
    a = ap.parse_args()
    names, X, y, s, g, fx = load(a.data, a.maxrows)
    keys = sorted(set(fx)); ki = {k: i for i, k in enumerate(keys)}
    D = np.zeros((len(y), len(keys))); D[np.arange(len(y)), [ki[k] for k in fx]] = 1   # each scenario and side's own centre (balance)
    use = list(range(len(names))) if not a.only else [names.index(n) for n in a.only.split(',')]
    sd = X.std(axis=0) + 1e-9
    Z = X[:, use] / sd[use]
    test = np.array([zlib.crc32(k.encode()) % 5 == 0 for k in g])
    base = np.column_stack([np.ones(len(y)), s / 10, D])
    full = np.column_stack([base, Z])
    pen0 = np.concatenate([np.zeros(2), np.full(len(keys), a.fe)]); pen = np.concatenate([pen0, np.full(len(use), a.l2 * len(y) / 1000)])
    print(f'{len(y)} positions, {len(set(g))} games; held out {test.sum()}')
    wb = fit(base[~test], y[~test], pen0); print('hand score only:  log loss %.4f, right %.1f%%' % tuple(v * (100 if i else 1) for i, v in enumerate(logloss(base[test], y[test], wb))))
    wf = fit(full[~test], y[~test], pen); print('hand + learned:   log loss %.4f, right %.1f%%' % tuple(v * (100 if i else 1) for i, v in enumerate(logloss(full[test], y[test], wf))))
    wf = fit(full, y, pen)   # final fit on everything
    aw = wf[1] / 10   # logit per block of score
    print('logit per block of the hand score: %.4f (hand-only fit %.4f)' % (aw, wb[1] / 10))
    lines = ['# LearnedScore corrections in blocks (fit_learned_score.py), l2=%g, %d positions, %d games' % (a.l2, len(y), len(set(g)))]
    for j, i in enumerate(use):
        blocks = wf[2 + len(keys) + j] / sd[i] / aw
        lines.append('%s = %.6f' % (names[i], blocks)); print('  %-10s %+8.4f blocks per unit' % (names[i], blocks))
    if a.out: open(a.out, 'w').write('\n'.join(lines) + '\n')


if __name__ == '__main__':
    main()
