# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Fail when a text a player can meet has no translation.
1. Every key of en.json is in every other language file, with a value.
2. Every key the code keeps an English fallback for (the { "key", "English" } tables in core/, vassal/ and engine/, such as
   ccue.vassal.AlphaAccess.EN) is in en.json, so check 1 covers it. Without this a window can be English in every language
   and check.py cannot see it (the 12 Days window, 22 Dec 2026). Keys no CCN player can meet are listed in
   fallback_exempt.txt, one per line; a line ending in * exempts a prefix.
Usage: python3 check_coverage.py   (needs no GMT files). Prints problems; exit 1 if any."""
import glob, json, os, re, sys
D = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(D, '..', '..')
LANGS = ['da', 'de', 'es', 'fr', 'it', 'ja', 'ko', 'nl', 'pl', 'zh']
en = json.load(open(os.path.join(D, 'en.json'), encoding='utf-8'))
bad = 0
for l in LANGS:
    tr = json.load(open(os.path.join(D, l + '.json'), encoding='utf-8'))
    for k in en:
        v = tr.get(k)
        if not isinstance(v, str) or not v.strip(): print('MISSING', l, k); bad += 1
exempt, prefixes = set(), []
for line in open(os.path.join(D, 'fallback_exempt.txt'), encoding='utf-8'):
    line = line.split('#')[0].strip()
    if line.endswith('*'): prefixes.append(line[:-1])
    elif line: exempt.add(line)
PAIR = re.compile(r'\{\s*"([a-z][A-Za-z0-9]*(?:\.[A-Za-z0-9_]+)+)"\s*,\s*"')
seen = {}
for top in ('core', 'vassal', 'engine'):
    for f in glob.glob(os.path.join(ROOT, top, '**', '*.java'), recursive=True):
        for k in PAIR.findall(open(f, encoding='utf-8', errors='ignore').read()): seen.setdefault(k, os.path.relpath(f, ROOT))
for k, f in sorted(seen.items()):
    if k in en or k in exempt or any(k.startswith(p) for p in prefixes): continue
    print('ENGLISH-ONLY', k, '(' + f + ')'); bad += 1
print('coverage problems:', bad, '(%d texts, %d fallback keys)' % (len(en), len(seen)))
sys.exit(1 if bad else 0)
