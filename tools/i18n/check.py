# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Check a translation JSON against en.json: same keys, same {n} placeholders, valid plural blocks, HTML tags kept.
Usage: python3 check.py <lang>   (reads tools/i18n/<lang>.json). Prints problems; exit 1 if any."""
import json, re, sys, os
D = os.path.dirname(os.path.abspath(__file__))
lang = sys.argv[1]
en = json.load(open(os.path.join(D, 'en.json')))
tr = json.load(open(os.path.join(D, lang + '.json')))
# GMT's wording is in the private art repo: tools/get-scenarios.sh puts it in tools/i18n/gmt/
for _d, _l in ((en, 'en'), (tr, lang)):
    _g = os.path.join(D, 'gmt', _l + '.gmt.json')
    if not os.path.isfile(_g): sys.exit('missing %s: run tools/get-scenarios.sh' % _g)
    _d.update(json.load(open(_g, encoding='utf-8')))
CATS = {'pl': {'one', 'few', 'many', 'other'}, 'ja': {'other'}, 'ko': {'other'}, 'zh': {'other'}}.get(lang, {'one', 'other'})
bad = 0
def args(s): return sorted(set(re.findall(r'\{(\d+)', s)))
def tags(s): return sorted(re.findall(r'</?[a-zA-Z][^>]*>', s))
ENGLISH_ONLY = ()   # every key is translated, the Tactician card wording (tactext.*) included
for k, v in en.items():
    if k.startswith(ENGLISH_ONLY) and k not in tr: continue
    if k not in tr: print('MISSING', k); bad += 1; continue
    t = tr[k]
    if not isinstance(t, str) or not t.strip(): print('EMPTY', k); bad += 1; continue
    if args(v) != args(t): print('ARGS', k, args(v), args(t)); bad += 1
    for m in re.finditer(r'\{\d+\|([^{}]*(?:\{[^{}]*\}[^{}]*)*)\}', t):
        cats = set(o.split(':', 1)[0].strip() for o in m.group(1).split('|'))
        if 'other' not in cats and not (lang == 'pl' and 'many' in cats): print('PLURAL-no-other', k); bad += 1
        extra = cats - CATS - {'other', 'zero'}
        if extra: print('PLURAL-cats', k, extra); bad += 1
    if len(tags(v)) != len(tags(t)): print('HTML', k); bad += 1
for k in tr:
    if k not in en: print('EXTRA', k)
print(lang, 'problems:', bad, 'of', len(en))
sys.exit(1 if bad else 0)
