# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Resolve unit properties (marker traits through prototypes) from the v5 module buildFile: python3 v5units.py buildFile.xml [name...]"""
import re, html, sys, json
s = open(sys.argv[1], encoding='utf-8', errors='ignore').read()
protos = {}
for m in re.finditer(r'<VASSAL.build.module.PrototypeDefinition[^>]*name="([^"]*)"[^>]*>(.*?)</VASSAL.build.module.PrototypeDefinition>', s, re.S):
    protos[html.unescape(m.group(1))] = html.unescape(m.group(2))
slots = {}
for m in re.finditer(r'<VASSAL.build.widget.PieceSlot entryName="([^"]*)"[^>]*>(.*?)</VASSAL.build.widget.PieceSlot>', s, re.S):
    slots.setdefault(html.unescape(m.group(1)), html.unescape(m.group(2)))

def traits(defn):
    """Split a VASSAL piece definition into (type, state) trait type strings, outermost first."""
    d = defn.strip()
    if d.startswith('+/null/'): d = d[7:]
    parts = d.split('\t', 1)
    types = parts[0]
    out = []
    # type list is nested with increasing backslash escaping; split on '\t' after unescaping successive levels
    level = types
    while True:
        i = level.find('\t')
        if i < 0: out.append(level); break
        out.append(level[:i]); level = unesc(level[i + 1:])
    return out
def unesc(x):
    r = []; i = 0
    while i < len(x):
        if x[i] == '\\' and i + 1 < len(x): r.append(x[i + 1]); i += 2
        else: r.append(x[i]); i += 1
    return ''.join(r)

def props(defn, seen=None, acc=None):
    acc = {} if acc is None else acc
    for t in traits(defn):
        if t.startswith('mark;'):
            body = t[5:]
            # mark;name,name2 with values in state; we only get names here
            for n in body.split(','):
                acc.setdefault(n, None)
        elif t.startswith('prototype;'):
            p = t[10:].split(';')[0].strip()
            if p in protos: props(protos[p], seen, acc)
        elif t.startswith('PROP;') or t.startswith('calcProp;'):
            f = t.split(';'); acc.setdefault(f[1], ('calc:' if t.startswith('calc') else 'dyn:') + (f[2] if len(f) > 2 else ''))
    return acc
if __name__ == '__main__':
    for n in sys.argv[2:]:
        print(n, json.dumps(props(slots[n]), ensure_ascii=False)[:3000])
