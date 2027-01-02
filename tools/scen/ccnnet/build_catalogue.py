# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Merge commandsandcolors.net's scenario data (catalogue.json from fetch_pages.py) with the v5 module's scenario list
(v5_scenarios.xml: set, period, date, type, historical winner) into engine/src/ccnue/scenarios/catalogue.tsv.
Columns: code, title, url, games, top%, bottom%, avgVpTop, avgVpBottom, author, box, category, armies(;), tags(;),
v5 set, v5 period, v5 type, historical winner, last game.
The v5 list's historical winner has errors and cannot be edited in v4 or v5 (Mark, 2 Jan 2027: Alentejo, Portuguese v
Spanish, said French), so our own list, winners.tsv (code, winner, why; art-gmt cc-napoleonics/sources), wins over it.
WINNERS names that file; without it the build stops, so a rebuild cannot lose the corrections. Last, every winner that
is not one of the battle's own armies is listed.
  CAT=.../ccnnet-pages/catalogue.json WINNERS=.../sources/winners.tsv python3 build_catalogue.py v5_scenarios.xml"""
# Authors' full names where the site shows a short user name (Mark, 13 Nov 2026: "Mark McG = Mark McGilchrist (credits)")
FULL_NAMES = {'Mark McG': 'Mark McGilchrist'}
import json, re, sys, os
cat = json.load(open(os.environ.get('CAT','catalogue.json')))
v5 = {}
src = sys.argv[1] if len(sys.argv) > 1 else '/mnt/user-data/uploads/CCN/_v6tmp/v5_scenarios.xml'
for m in re.finditer(r'<napoleonics\.Scenario ([^>]*?)/?>', open(src, encoding='utf-8').read()):
    a = dict(re.findall(r'(\w+)="([^"]*)"', m.group(1)))
    v5[a.get('codex', '')] = a
if 'WINNERS' not in os.environ: sys.exit('set WINNERS to art-gmt cc-napoleonics/sources/winners.tsv')
winners = {}
for l in open(os.environ['WINNERS'], encoding='utf-8'):
    if l.strip() and not l.startswith('#'):
        f = l.rstrip('\n').split('\t'); winners[f[0]] = f[1]
unknown = sorted(set(winners) - set(cat))
if unknown: sys.exit('winners.tsv: no such battle: ' + ', '.join(unknown))
def clean(x): return str(x or '').replace('\t', ' ').replace('\n', ' ').strip()
rows = []
for code, d in sorted(cat.items()):
    a = v5.get(code, {})
    rows.append([code, d.get('title', ''), d.get('url', ''), d.get('games', 0), d.get('top', 0), d.get('bottom', 0), d.get('avg_vp_top', ''), d.get('avg_vp_bottom', ''),
                 FULL_NAMES.get(d.get('author', ''), d.get('author', '')), d.get('box', ''), d.get('category', ''), ';'.join(d.get('armies', [])), ';'.join(d.get('tags', [])),
                 a.get('set', ''), a.get('period', ''), a.get('type', ''), winners.get(code, a.get('winner', '')), d.get('last_game', '')])
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..', 'engine', 'src', 'ccnue', 'scenarios', 'catalogue.tsv')
with open(out, 'w', encoding='utf-8') as f:
    f.write('# Scenario catalogue from commandsandcolors.net (statistics and scenario pages) and the v5 module. Built by tools/scen/ccnnet/build_catalogue.py\n')
    for r in rows: f.write('\t'.join(clean(x) for x in r) + '\n')
print(len(rows), 'rows ->', out)
# The check that found Alentejo: a winner whose army is not in the battle
NATIONS = ('British', 'Portuguese', 'French', 'Spanish', 'Russian', 'Austrian', 'Prussian')
files = {re.sub(r'^[A-Z](?=\d{3}$)', '', n[:-4]): os.path.join(os.path.dirname(out), n)
         for n in os.listdir(os.path.dirname(out)) if re.fullmatch(r'[A-Z]+\d+\.txt', n)}
for r in rows:
    if r[0] not in files: continue
    armies = set(re.findall(r'^(?:\w+ \w+: )?unit: \w+ ([A-Z]+) ', open(files[r[0]], encoding='utf-8').read(), re.M))
    bad = [w for w in r[16].split('-') if w in NATIONS and w.upper() not in armies]
    if bad: print('winner not in the battle:', r[0], r[1], '->', r[16])
