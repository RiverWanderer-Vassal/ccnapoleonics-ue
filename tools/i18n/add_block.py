# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Add a feature's block of new keys to every language (cc-ue-core docs/ownership.md, "Adding strings").

python3 add_block.py <block.json>

<block.json> maps each key to {lang: text} for all 11 languages. Each key goes after the last key of its prefix
family (the key without its last part: ui.flow.over.title joins ui.flow.over.*); a new family goes at the end of the
file. Keys already present are replaced in place. Then run write_props.py and check.py for each language.
"""
import json, sys, os
LANGS = ['en', 'da', 'de', 'es', 'fr', 'it', 'ja', 'ko', 'nl', 'pl', 'zh']
here = os.path.dirname(os.path.abspath(__file__))
block = json.load(open(sys.argv[1], encoding='utf-8'))
for k, v in block.items():
    missing = [l for l in LANGS if l not in v]
    if missing: sys.exit('%s: no %s' % (k, ', '.join(missing)))
def fam(k): return k.rsplit('.', 1)[0]
for lang in LANGS:
    p = os.path.join(here, lang + '.json')
    d = json.load(open(p, encoding='utf-8'))
    items = list(d.items())
    for k, v in block.items():
        t = v[lang]
        keys = [x for x, _ in items]
        if k in d:
            items[keys.index(k)] = (k, t); d[k] = t; continue
        at = max((i for i, x in enumerate(keys) if fam(x) == fam(k)), default=None)
        if at is None: items.append((k, t))
        else: items.insert(at + 1, (k, t))
        d[k] = t
    with open(p, 'w', encoding='utf-8') as f:
        f.write(json.dumps(dict(items), ensure_ascii=False, indent=1) + '\n')
    print(lang, len(items))
