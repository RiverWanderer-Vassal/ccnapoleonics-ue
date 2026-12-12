# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Helper: apply exact replacements to a Java file and record English bundle entries (en.json)."""
import json, os, sys
EN = os.path.join(os.path.dirname(__file__), 'en.json')
def bundle():
    return json.load(open(EN)) if os.path.exists(EN) else {}
def add(entries):
    b = bundle(); b.update(entries); json.dump(b, open(EN, 'w'), indent=1, ensure_ascii=False)
def apply(path, reps, entries=None):
    s = open(path).read()
    for old, new in reps:
        if old not in s: raise SystemExit('NOT FOUND in %s:\n%s' % (path, old))
        s = s.replace(old, new)
    open(path, 'w').write(s)
    if entries: add(entries)
