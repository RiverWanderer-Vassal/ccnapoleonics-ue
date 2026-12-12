# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Extract a CCN v4/v5 VASSAL log's chat into events (one JSON per log): turns, cards, attacks, rolls, hits, squares,
flags, Short Supply targets. Undone lines (UNDO: * <line>) remove the matching earlier event.
python3 -I extract.py <vlog> <out.json>"""
import sys, re, json, html, zipfile

def decode(b):
    if b.startswith(b'!VCSK'):
        key = int(b[5:7], 16); h = b[7:]
        return bytes(int(h[i:i + 2], 16) ^ key for i in range(0, len(h) - 1, 2)).decode('utf-8', 'replace')
    return b.decode('utf-8', 'replace')

NAT = r'(French|British|Portuguese|Spanish|Russian|Austrian|Prussian|Polish|Bavarian|Saxon|Westphalian|Dutch-Belgian|Brunswick|Hanoverian|Nassau|Italian|Neapolitan|Swedish|Allied|Coalition|Confederation)'
UNIT = re.compile(NAT + r' ([A-Za-z\'\- ]+?) \[(\d+)\]( \(Square)?')

def unit(t):
    m = UNIT.search(t)
    if not m: return None
    return {'nation': m.group(1), 'type': m.group(2).strip(), 'blocks': int(m.group(3)), 'square': bool(m.group(4))}

def arm(u):
    t = u['type']
    if 'Artillery' in t: return 'ART'
    if 'Cavalry' in t or 'Lancer' in t or 'Cossack' in t or 'Cuirassier' in t or 'Hussar' in t or 'Dragoon' in t: return 'CAV'
    return 'INF'

def main(src, dst):
    z = zipfile.ZipFile(src)
    meta = z.read('moduledata').decode('utf-8', 'replace') if 'moduledata' in z.namelist() else ''
    ver = re.search(r'<version>([^<]*)</version>', meta); name = re.search(r'<name>([^<]*)</name>', meta)
    s = decode(z.read('savedGame'))
    sc = re.search(r'GlobalProperty\t;scenarioName;([^;\x1b]*);Module', s)
    ev = []; turn = 0; side = None; players = {}
    for p in s.split('\x1b'):
        if not p.startswith('LOG\tCHAT'): continue
        raw = p[8:]
        icon = re.search(r'<img src="?([^" >]+)', raw)
        t = html.unescape(re.sub(r'<[^>]+>', '', raw)).replace('\\', '').strip()
        if t.startswith('<') or ' - ' in t[:60] and t.startswith('<'): continue
        if t.startswith('UNDO:'):
            orig = t[5:].strip(' *')
            for i in range(len(ev) - 1, -1, -1):
                if ev[i]['text'].strip(' *') == orig: del ev[i]; break
            continue
        if not t.startswith('*'): continue
        t = t[1:].strip()
        e = None
        m = re.search(r'\*\*\* (.+?) Turn (\d+) \*\*\*', t)
        if m: side = m.group(1); turn = int(m.group(2)); e = {'k': 'turn'}
        for pm in re.finditer(r'([^\s\[][^()\[\]*]{0,40}?) \(([A-Za-z\- ]+)\)', t):
            nm, sd = pm.group(1).strip(), pm.group(2).strip()
            if sd not in ('Square',) and not nm.startswith('Square'): players.setdefault(nm, sd)
        m = re.search(r'^(.+?) plays (.+?) from (.+?) Hand', t)
        if m and e is None:
            kind = 'tac' if icon and 'tactic' in icon.group(1).lower() else 'cmd'
            e = {'k': 'play', 'card': m.group(2).strip(), 'deck': kind, 'hand': m.group(3).strip()}
        m = re.search(r'\(([^)]+)\) attacks from (.*)', t)
        if m and e is None: e = {'k': 'attack', 'by': m.group(1), 'unit': unit(m.group(2))}
        m = re.search(r'\(([^)]+)\) targets (.*)', t)
        if m and e is None: e = {'k': 'target', 'by': m.group(1), 'unit': unit(m.group(2))}
        m = re.search(r'\(([^)]+)\) rolls (\d+) di(?:ce|e):(.*?)\]', t)
        if m and e is None:
            faces = dict((f, int(n)) for f, n in re.findall(r'([A-Z]{3})x(\d+)', m.group(3)))
            e = {'k': 'roll', 'by': m.group(1), 'n': int(m.group(2)), 'faces': faces}
        m = re.search(r'\(([^)]+)\) applies (\d+) hits?,? (eliminating )?(?:to )?(.*)', t)
        if m and e is None: e = {'k': 'hit', 'by': m.group(1), 'n': int(m.group(2)), 'elim': bool(m.group(3)), 'unit': unit(m.group(4))}
        m = re.search(r'\(([^)]+)\) Squares (.*)', t)
        if m and e is None: e = {'k': 'square', 'by': m.group(1), 'unit': unit(m.group(2))}
        m = re.search(r'\(([^)]+)\) Unsquares (.*)', t)
        if m and e is None: e = {'k': 'unsquare', 'by': m.group(1), 'unit': unit(m.group(2))}
        m = re.search(r'\(([^)]+)\) ignore (\d+) flags?', t)
        if m and e is None: e = {'k': 'ignore', 'by': m.group(1), 'n': int(m.group(2))}
        m = re.search(r'\(([^)]+)\) adds (.*) to Combined Arms', t)
        if m and e is None: e = {'k': 'combined', 'by': m.group(1), 'unit': unit(m.group(2))}
        m = re.search(r'\(([^)]+)\) rallies\s+(\d+) blocks? to (.*)', t)
        if m and e is None: e = {'k': 'rally', 'by': m.group(1), 'n': int(m.group(2)), 'unit': unit(m.group(3))}
        m = re.search(r'\(([^)]+)\) ends turn', t)
        if m and e is None: e = {'k': 'end', 'by': m.group(1)}
        if e is None:
            low = t.lower()
            if 'retreat' in low: e = {'k': 'retreat'}
            elif 'victory banner' in low or 'banner' in low: e = {'k': 'banner'}
            elif 'leader casualty' in low: e = {'k': 'lcc'}
            elif 'battle back' in low or 'battles back' in low: e = {'k': 'battleback'}
            elif 'first strike' in low: e = {'k': 'firststrike'}
            else: continue
        e['turn'] = turn; e['side'] = side; e['text'] = t[:200]
        ev.append(e)
    out = {'scenario': sc.group(1) if sc else '', 'code': sc.group(1).split(' - ')[0].strip() if sc else '', 'file': src.split('/')[-1], 'module': name.group(1) if name else '', 'version': ver.group(1) if ver else '', 'players': players, 'events': ev}
    json.dump(out, open(dst, 'w'))
    return out

if __name__ == '__main__':
    o = main(sys.argv[1], sys.argv[2])
    from collections import Counter
    print(o['module'], o['version'], o['players'], len(o['events']), Counter(e['k'] for e in o['events']).most_common())
