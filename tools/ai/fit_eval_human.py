# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Fit the Stronger's position score (EvalFeatures terms) to who won the players' games.

python3 fit_eval_human.py positions.csv [--selfplay tools/ai/models/ccn-core-selfplay-1.txt] [--out model.txt] [--l2 1.0]

positions.csv comes from HumanAgreement --positions (one row per side at each turn start of a won game). Held out by
game (5 folds), it compares the log loss of: the fitted terms; the hand-tuned score with one scale fitted; the
self-play fit (its terms only: the scenario centres are for the bot's own games). With --out it writes the model fitted
on all games in ccue.ai.Fit.Model's format, for -Dai.la.model or Factorial --me lookahead-model:<file>.
"""
import sys, csv, numpy as np
from scipy.optimize import minimize
args = sys.argv[1:]
def opt(name, d=None):
    return args[args.index(name) + 1] if name in args else d
rows = list(csv.DictReader(open(args[0])))
DROP = ('hand', 'leader')   # not seen in the logs: the hands are hidden and Leaders are not tracked
F = [c for c in rows[0].keys() if c not in ('game', 'scenario', 'side', 'turn', 'won') + DROP]
X = np.array([[float(r[f]) for f in F] for r in rows]); y = np.array([int(r['won']) for r in rows]); g = np.array([r['game'] for r in rows])
HAND = dict(banner=4.0, close=1.5, block=1.0, fragile=0.8, threat=0.5, chance=0.3, leader=0.4, dist=0.05, support=0.1, cover=0.15, obj_held=2.4, obj_near=0.5, hand=0.3)
hand = X @ np.array([HAND[f] for f in F])   # the hand-tuned score without its hand and Leader terms
sp = {}
if opt('--selfplay'):
    for l in open(opt('--selfplay')):
        if '=' in l and not l.startswith('#'):
            k, v = l.rsplit('=', 1); sp[k.strip()] = float(v)
l2 = float(opt('--l2', 1.0))
def fit(Xt, yt, free=1):
    # the first `free` columns (the intercept, and the hand score in --residual) are not penalised
    Z = np.hstack([np.ones((len(Xt), 1)), Xt]); pen = np.r_[np.zeros(free), np.ones(Z.shape[1] - free)]
    def f(w):
        t = Z @ w; p = 1 / (1 + np.exp(-t))
        ll = -np.sum(yt * np.log(p + 1e-12) + (1 - yt) * np.log(1 - p + 1e-12)) + l2 * np.sum(pen * w ** 2)
        return ll, Z.T @ (p - yt) + 2 * l2 * pen * w
    return minimize(f, np.zeros(Z.shape[1]), jac=True, method='L-BFGS-B').x
def loss(t, yt):
    p = 1 / (1 + np.exp(-t)); return -np.mean(yt * np.log(p + 1e-12) + (1 - yt) * np.log(1 - p + 1e-12)), np.mean((p > 0.5) == yt)
games = np.unique(g); rng = np.random.default_rng(1); rng.shuffle(games); folds = np.array_split(games, 5)
res = {'fitted': [], 'hand (scaled)': [], 'hand + fitted corrections': [], 'self-play fit': [], 'coin': []}
XH = np.hstack([hand[:, None], X])
for k in range(5):
    te = np.isin(g, folds[k]); tr = ~te
    w = fit(X[tr], y[tr]); res['fitted'].append(loss(w[0] + X[te] @ w[1:], y[te]))
    wh = fit(hand[tr, None], y[tr]); res['hand (scaled)'].append(loss(wh[0] + wh[1] * hand[te], y[te]))
    wr = fit(XH[tr], y[tr], free=2); res['hand + fitted corrections'].append(loss(wr[0] + XH[te] @ wr[1:], y[te]))
    if sp: res['self-play fit'].append(loss(sp.get('(intercept)', 0) + X[te] @ np.array([sp.get(f, 0) for f in F]), y[te]))
    res['coin'].append((np.log(2), 0.5))
print(f"{len(rows)} positions (both sides' view) from {len(games)} games; held out by game, 5 folds")
for k, v in res.items():
    if v: print(f"  {k:26s} log loss {np.mean([a for a, b in v]):.3f}  called right {np.mean([b for a, b in v]):.1%}")
w = fit(X, y); wr = fit(XH, y, free=2)
print(f'weights fitted on all games; then the corrections to the hand score (its scale {wr[1]:.3f}); then the self-play fit:')
for f, x, c in zip(F, w[1:], wr[2:]): print(f"  {f:9s} {x:+.3f}   {c:+.3f}   {sp.get(f, float('nan')):+.3f}")
if '--residual' in args:   # write the hand score plus corrections, as terms: scale * hand weight + correction
    w = np.r_[wr[0], np.array([wr[1] * HAND[f] for f in F]) + wr[2:]]
if opt('--out'):
    with open(opt('--out'), 'w') as o:
        o.write(f"# CCN look-ahead position score fitted to players' games (fit_eval_human.py, {len(games)} C&C.net tournament games, v4/v5 logs).\n")
        o.write(f"(intercept) = {w[0]:.6f}\n")
        for f, x in zip(F, w[1:]): o.write(f"{f} = {x:.6f}\n")
    print('model written to', opt('--out'))
