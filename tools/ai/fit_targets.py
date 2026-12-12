# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Conditional logit over the targets of each human attack: which features explain the players' choices.
python3 fit_targets.py ha-opts.csv"""
import sys, csv, numpy as np
from scipy.optimize import minimize
rows = list(csv.DictReader(open(sys.argv[1])))
F = ['expHits','tArt','tCav','tBlocks','pKill','tSupport','tIgnore','melee','backDice','dist']
cases = {}
for r in rows: cases.setdefault(r['case'], []).append(r)
games = sorted({r['game'] for r in rows})
def mats(cs):
    out = []
    for c in cs:
        X = np.array([[float(r[f]) for f in F] for r in c]); y = np.array([int(r['chosen']) for r in c])
        if y.sum() != 1: continue
        out.append((X, y.argmax(), np.array([float(r['botScore']) for r in c])))
    return out
def nll(w, data, lam=0.5):
    s = 0
    for X, ch, _ in data:
        u = X @ w; u -= u.max(); s -= u[ch] - np.log(np.exp(u).sum())
    return s + lam * (w @ w)
def acc(w, data): return np.mean([ (X @ w).argmax() == ch for X, ch, _ in data])
def botacc(data): return np.mean([ b.argmax() == ch for X, ch, b in data])
# held-out by game: 5 folds
rng = np.random.default_rng(1); g = np.array(games); rng.shuffle(g); folds = np.array_split(g, 5)
accs, baccs = [], []
for k in range(5):
    test = set(folds[k]); tr = mats([c for c in cases.values() if c[0]['game'] not in test]); te = mats([c for c in cases.values() if c[0]['game'] in test])
    w = minimize(nll, np.zeros(len(F)), args=(tr,), method='L-BFGS-B').x
    accs.append(acc(w, te)); baccs.append(botacc(te))
alld = mats(list(cases.values()))
w = minimize(nll, np.zeros(len(F)), args=(alld,), method='L-BFGS-B').x
print(f"{len(alld)} attacks with a choice, {len(games)} games")
print(f"held-out agreement: fitted {np.mean(accs):.3f}  bot {np.mean(baccs):.3f}  (by fold: fitted {np.round(accs,2)}, bot {np.round(baccs,2)})")
for f, x in zip(F, w): print(f"  {f:9s} {x:+.3f}")
