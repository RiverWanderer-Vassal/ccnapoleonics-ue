# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Scenario source audit (Nov 2026): compare every module scenario, as a new game sets it up, with its
commandsandcolors.net battle-notes page (tools/scen/ccnnet/pages/<code>.html).

python3 tools/scen/audit_sources.py [CODE ...] > audit.tsv

Checks per scenario: banners; each side's commander, Command cards, Tactician cards, who moves first; every
footnote ("* ...") and special-rule bullet on the page against the module's rule: lines; the unit and Leader counts
per nation and type (the page's unit tables) against the module's unit:/leader: lines (reserves and arrivals listed
separately, since the page counts them too). Output: one line per finding, TAB separated:
CODE  KIND  DETAIL  SITE  MODULE
"""
import re, html, os, sys, difflib
from collections import Counter

ROOT = os.path.dirname(os.path.abspath(__file__))
SCEN = os.path.join(ROOT, '..', '..', 'engine', 'src', 'ccnue', 'scenarios')
PAGES = os.path.join(ROOT, 'ccnnet', 'pages')

NAT = {'fre': 'FRENCH', 'fren': 'FRENCH', 'brit': 'BRITISH', 'bri': 'BRITISH', 'port': 'PORTUGUESE', 'por': 'PORTUGUESE',
       'spa': 'SPANISH', 'span': 'SPANISH', 'aut': 'AUSTRIAN', 'bav': 'BAVARIAN', 'rus': 'RUSSIAN', 'aus': 'AUSTRIAN', 'pru': 'PRUSSIAN'}
TYP = {'LI': 'LN', 'GN': 'GR', 'GHA1': 'GHA', 'LNCR1': 'LNCR', 'MLNCR1': 'MLNCR', 'RA': 'RB'}
BANCLS = {'bri': 'BRITISH', 'fre': 'FRENCH', 'por': 'PORTUGUESE', 'spa': 'SPANISH', 'rus': 'RUSSIAN', 'aus': 'AUSTRIAN', 'pru': 'PRUSSIAN'}


def page_code(code):
    """Module code -> page file name (the GMT numbered pages drop the letter)."""
    m = re.match(r'^[BSRAPME]([0-9]{3})$', code)
    return m.group(1) if m else code


def text(s):
    s = re.sub(r'<br\s*/?>', '\n', s)
    s = html.unescape(re.sub(r'<[^>]+>', ' ', s))
    return '\n'.join(re.sub(r'[ \t\xa0]+', ' ', l).strip() for l in s.split('\n'))


def site(code):
    f = os.path.join(PAGES, page_code(code) + '.html')
    if not os.path.exists(f): return None
    t = open(f, encoding='utf-8', errors='replace').read()
    d = {'sides': [], 'units': Counter(), 'leaders': Counter(), 'rules': [], 'foot': [], 'banners': None}
    m = re.search(r'Banners:\s*([0-9]+)', t)
    if m: d['banners'] = int(m.group(1))
    i = t.find('Battle Notes'); j = t.find('Special Rules', i)
    if j < 0: j = t.find('Victory', i)
    notes = t[i:j] if i >= 0 else ''
    for m in re.finditer(r'<p class="ban[0-9]_([a-z]+)">(.*?)</p>', notes, re.S):
        tx = text(m.group(2))
        sd = {'nation': BANCLS.get(m.group(1)), 'head': tx.split('\n')[0].strip(), 'first': False}
        for l in tx.split('\n'):
            l = l.strip().lstrip('•').strip()
            if re.match(r'\*\s*(Commander|Optional|[0-9]+ |Moves? First)', l, re.I): l = l.lstrip('*').strip()   # pages that bullet with *
            mm = re.match(r'Commander:?\s*(.*)', l, re.I)
            if mm: sd['commander'] = mm.group(1).strip()
            mm = re.match(r'(?:Optional\s+)?([0-9]+)\s+Command Cards?', l, re.I)
            if mm: sd['cards'] = int(mm.group(1))
            mm = re.match(r'(?:Optional\s+)?([0-9]+)\s+Tactician Cards?', l, re.I)
            if mm: sd['tactician'] = int(mm.group(1))
            if re.match(r'Moves? First', l, re.I): sd['first'] = True
            if l.startswith('*'): d['foot'].append(l.lstrip('*').strip())
            elif l and not re.match(r'(Commander|Optional|[0-9]+ |Moves? First)', l, re.I) and l != sd['head'] and len(l) > 25:
                d['foot'].append(l)   # other lines in a side's notes (Iron Will counters, Guerrilla, ...)
        d['sides'].append(sd)
    # the unit tables: a row of pictures then a row of counts
    for tb in re.finditer(r'<table.*?</table>', notes, re.S):
        rows = re.findall(r'<tr.*?</tr>', tb.group(0), re.S)
        for a, b in zip(rows, rows[1:]):
            imgs = re.findall(r'<td[^>]*>(.*?)</td>', a, re.S); cnts = re.findall(r'<td[^>]*>(.*?)</td>', b, re.S)
            if not any('units/' in x for x in imgs): continue
            for im, cn in zip(imgs, cnts):
                mm = re.search(r'units[a-z_]*/(?:label_)?([a-z]+)_([A-Za-z0-9]+)\.(?:png|jpg|gif)', im)
                n = re.sub(r'[^0-9]', '', text(cn))
                if not mm or not n: continue
                nat = NAT.get(mm.group(1)); ty = mm.group(2).upper(); ty = TYP.get(ty, ty)
                if ty == 'LDR': d['leaders'][nat] += int(n)
                else: d['units'][nat + '_' + ty] += int(n)
    k = t.find('Special Rules', i)
    if k >= 0:
        e = min(x for x in [t.find('FAQ', k), t.find('Previous article', k), t.find('Discuss this article', k)] if x > 0)
        tx = text(t[k + len('Special Rules'):e])
        for l in re.split(r'\n\s*•|^•', tx, flags=re.M):
            l = re.sub(r'\s+', ' ', l).strip()
            l = re.sub(r'\(\s*(Temporary Victory Banner[^)]*|Permanent Victory Banner[^)]*)\)\s*$', '', l).strip()
            if len(l) > 3 and not l.startswith('</'): d['rules'].append(l)
    return d


def module(code, legacy=False):
    f = os.path.join(SCEN, code + '.txt')
    if not os.path.exists(f) and code == 'B001': f = os.environ.get('B001', 'B001.txt')   # built into Scenario.java: set B001 to a copy of its text
    lines = open(f, encoding='utf-8').read().split('\n')
    d = {'sides': {}, 'units': Counter(), 'leaders': Counter(), 'rules': [], 'banners': None, 'later': Counter(), 'tactician': {}, 'unitflags': [], 'ironwill': {}, 'raw': []}
    for l in lines:
        l = l.strip()
        if not l or l.startswith('#'): continue
        m = re.match(r'^(since|until|old) ([A-Z_0-9]+): (.*)$', l)
        if m:
            if (m.group(1) == 'since') == legacy or m.group(1) == 'old': continue
            l = m.group(3)
        k, _, v = l.partition(':'); v = v.strip(); w = v.split(); d['raw'].append(l)
        if k == 'side':
            sd = {'nation': w[2] if len(w) > 2 else None, 'label': w[1], 'first': 'first' in w}
            for x in w:
                if x.startswith('cards='): sd['cards'] = int(x[6:])
                if x.startswith('commander='): sd['commander'] = x[10:].replace('_', ' ')
            d['sides'][w[0]] = sd
        elif k == 'tactician': d['tactician'][w[0]] = int(w[1])
        elif k == 'ironwill': d['ironwill'][w[0]] = int(w[1])
        elif k == 'banners': d['banners'] = int(w[0])
        elif k == 'unit':
            d['units'][w[1] + '_' + w[2]] += 1
            if len(w) > 4: d['unitflags'].append(' '.join(w[1:3] + w[4:]))
        elif k == 'leader': d['leaders'][w[1]] += 1
        elif k == 'rule': d['rules'].append(v)
        elif k in ('arrival', 'reinforce', 'reserve'): d['later'][v] += 1
    return d


def norm(s):
    import unicodedata
    s = ''.join(ch for ch in unicodedata.normalize('NFKD', s) if not unicodedata.combining(ch))
    s = s.lower().replace('’', "'").replace('portugese', 'portuguese')
    return re.sub(r'[^a-z0-9 ]+', ' ', s)


def best(rule, rules):
    a = set(norm(rule).split())
    sc = 0; bm = ''
    for r in rules:
        b = set(norm(r).split())
        if not a or not b: continue
        x = len(a & b) / len(a)
        if x > sc: sc, bm = x, r
    return sc, bm


def audit(code, out):
    s = site(code)
    if s is None: out.append((code, 'NO_PAGE', '', '', '')); return
    mo = module(code)
    if s['banners'] is not None and mo['banners'] != s['banners']:
        out.append((code, 'BANNERS', '', s['banners'], mo['banners']))
    # sides: match by nation, else by order (site lists the TOP army first)
    msides = list(mo['sides'].items())
    for idx, ss in enumerate(s['sides']):
        cand = [x for x in msides if x[1]['nation'] == ss['nation']]
        if len(cand) != 1: cand = [msides[idx]] if idx < len(msides) else []
        if not cand: out.append((code, 'SIDE?', ss['head'], '', '')); continue
        key, ms = cand[0]
        if 'cards' in ss and ss['cards'] != ms.get('cards'): out.append((code, 'CARDS', key, ss['cards'], ms.get('cards')))
        if 'tactician' in ss and ss['tactician'] != mo['tactician'].get(key): out.append((code, 'TACTICIAN', key, ss['tactician'], mo['tactician'].get(key)))
        if ss['first'] != ms['first']: out.append((code, 'FIRST', key, ss['first'], ms['first']))
        sc = ss.get('commander', ''); mc = ms.get('commander', '')
        if sc and norm(sc).split() != norm(mc).split(): out.append((code, 'COMMANDER', key, sc, mc))
    if not s['units']: out.append((code, 'NO_UNIT_TABLE', '', '', ''))
    for nt in sorted(set(s['units']) | set(mo['units'])) if s['units'] else []:
        if s['units'][nt] != mo['units'][nt]: out.append((code, 'UNITS', nt, s['units'][nt], mo['units'][nt]))
    for nt in sorted(set(s['leaders']) | set(mo['leaders'])) if s['units'] else []:
        if s['leaders'][nt] != mo['leaders'][nt]: out.append((code, 'LEADERS', nt, s['leaders'][nt], mo['leaders'][nt]))
    if mo['later']: out.append((code, 'LATER_UNITS', '; '.join(mo['later']), '', ''))
    for r in s['foot']:
        sc, bm = best(r, mo['rules'])
        if sc < 0.6: out.append((code, 'FOOTNOTE', '%.2f' % sc, r, bm))
    for r in s['rules']:
        sc, bm = best(r, mo['rules'])
        if sc < 0.6: out.append((code, 'RULE', '%.2f' % sc, r, bm))


# ---------------------------------------------------------------- GMT's books (tools/scen/book_notes.py output)

def load_books(d):
    """Book entries matched to module codes: in each book's range, in order, by the commanders' names."""
    import json
    ranges = {'base': ('B', 1, 15), 'spa': ('S', 101, 118), 'rus': ('R', 201, 220), 'aus': ('A', 301, 320), 'pru': ('P', 401, 420), 'gmt': ('M', 501, 518)}
    res = {}
    for b, (pre, lo, hi) in ranges.items():
        f = os.path.join(d, b + '.jsonl')
        if not os.path.exists(f): continue
        ents = [json.loads(l) for l in open(f, encoding='utf-8')]
        codes = ['%s%03d' % (pre, n) for n in range(lo, hi + 1)]
        mods = {}
        for c in codes:
            try: mods[c] = module(c)
            except Exception: mods[c] = None
        def sim(e, c):
            m = mods.get(c)
            if not m: return 0
            bc = set(norm(' '.join(s.get('commander', '') for s in e['sides'])).split())
            mc = set(norm(' '.join(s.get('commander', '') for s in m['sides'].values())).split())
            bc = {x for x in bc if len(x) > 2}; mc = {x for x in mc if len(x) > 2}
            return len(bc & mc) / max(1, len(bc))
        ci = 0
        for e in ents:
            # the next code, or skip one or two codes when they fit better
            best_c = None; bs = -1
            for k in range(ci, min(ci + 3, len(codes))):
                s = sim(e, codes[k]) - 0.01 * (k - ci)
                if s > bs: bs, best_c = s, k
            if best_c is None: break
            res[codes[best_c]] = e; ci = best_c + 1
    return res


def audit_book(code, e, out):
    mo = module(code)
    if e.get('banners') is not None and e.get('kind', 'Victory Banners').lower().startswith(('victory b', 'estandarte', 'bandera')) and mo['banners'] != e['banners']:
        out.append((code, 'BOOK_BANNERS', '', e['banners'], mo['banners']))
    msides = list(mo['sides'].items())
    for bs in e['sides']:
        if not bs.get('commander'): continue
        bc = set(x for x in norm(bs['commander']).split() if len(x) > 2)
        cand = sorted(msides, key=lambda kv: -len(bc & set(norm(kv[1].get('commander', '')).split())))
        key, ms = cand[0]
        if not bc & set(norm(ms.get('commander', '')).split()):
            # by army name
            for kv in msides:
                if kv[1]['label'].lower()[:4] in norm(bs['head']) or (kv[1]['nation'] or '').lower()[:4] in norm(bs['head']): key, ms = kv
            out.append((code, 'BOOK_COMMANDER', key, bs['commander'], ms.get('commander', '')))
        if bs.get('cards') is not None and bs['cards'] != ms.get('cards'): out.append((code, 'BOOK_CARDS', key, bs['cards'], ms.get('cards')))
        if bs.get('tactician') is not None and bs['tactician'] != mo['tactician'].get(key): out.append((code, 'BOOK_TACTICIAN', key, bs['tactician'], mo['tactician'].get(key)))
        if bs['first'] and not ms['first']: out.append((code, 'BOOK_FIRST', key, True, False))
        if bs.get('ironwill') is not None and int(bs['ironwill']) != mo['ironwill'].get(key, 0): out.append((code, 'BOOK_IRONWILL', key, bs['ironwill'], mo['ironwill'].get(key, 0)))
        for x in bs.get('extra', []):
            if re.match(r'(Comandante|Commander|[0-9]+ Cartas|Mueve)', x, re.I): continue
            sc, bm = best(x, mo['rules'] + mo['raw'])
            if sc < 0.6: out.append((code, 'BOOK_NOTE', key, x, bm))
    for x in e.get('notes', []):
        sc, bm = best(x, mo['rules'])
        if sc < 0.6: out.append((code, 'BOOK_FOOTNOTE', '%.2f' % sc, x, bm))
    if e.get('rules'):
        for r in re.split(r'\s*•\s*', e['rules']):
            r = r.strip()
            if len(r) < 8 or re.match(r'^(None|Ninguna)\.?$', r, re.I): continue
            sc, bm = best(r, mo['rules'])
            if sc < 0.5: out.append((code, 'BOOK_RULE', '%.2f' % sc, r, bm))


if __name__ == '__main__':
    codes = sys.argv[1:] or [l.strip() for l in open(os.path.join(SCEN, 'index.txt')) if l.strip()]
    out = []
    for c in codes: audit(c, out)
    bd = os.environ.get('BOOKS')
    if bd:
        bk = load_books(bd)
        for c in codes:
            if c in bk: audit_book(c, bk[c], out)
        for c in codes:
            if re.match(r'^[BSRAPM][0-9]{3}$', c) and c not in bk: out.append((c, 'BOOK_NOT_READ', '', '', ''))
    for o in out: print('\t'.join(str(x) for x in o))
