# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Battle notes from GMT's scenario books (text PDFs), for tools/scen/audit_sources.py.

python3 tools/scen/book_notes.py <book.pdf> <PREFIX> <first number> > book.jsonl   (needs pdfplumber)

Books (iCloud CCUE/CCN/sources/scenarios): base B001-B015, Exp 1 (Spanish language) S101-S118, Exp 2 R201-R220,
Exp 3 A301-A320, Exp 4 (Spanish language) P401-P420, Exp 5 M501-M518. Scenarios are numbered in the order they appear.
The Battle Notes are a box of two columns inside a page column: words are placed by their position on the page.
"""
import re, sys, json
import pdfplumber

CMD = re.compile(r'^•\s*(Commanders?|Comandantes?)\s*:?\s*(.*)$', re.I)
CARDS = re.compile(r'^•\s*([0-9]+)\s+(Command Cards?|Cartas? de (?:Mando|Orden))', re.I)
TAC = re.compile(r'^•\s*(?:Optional:?\s+|Opcional(?:es)?:?\s+)?([0-9]+)\s+(Tactician Cards?|Cartas? (?:de )?T[aá]ctic)', re.I)
FIRST = re.compile(r'^•\s*(Moves? First|Mueve[n]? primero|Juega primero|Empieza|Comienza|Inicia|Mueve en primer)', re.I)
BAN = re.compile(r'^([0-9]+)\s+(Victory Banners?|Victory Points|Estandartes? de Victoria|Banderas? de Victoria|Puntos de Victoria)', re.I)
END = re.compile(r'(The stage is set|Todo est[aá] preparado|El escenario est|Est[aá] todo preparado|La suerte est|Se ha preparado)', re.I)


def lines_of(words, x0, x1, y0, y1):
    ws = [w for w in words if w['x0'] >= x0 and w['x0'] < x1 and w['top'] >= y0 and w['top'] < y1]
    ws.sort(key=lambda w: (round(w['top'] / 3), w['x0']))
    out = []
    for w in ws:
        if out and abs(out[-1][0] - w['top']) < 3: out[-1][1].append(w)
        else: out.append([w['top'], [w]])
    return out


def text(ws): return ' '.join(w['text'] for w in ws)


def parse(path):
    pdf = pdfplumber.open(path); out = []
    pages = [(p.width, p.height, p.extract_words(keep_blank_chars=False, use_text_flow=False, x_tolerance=1.5)) for p in pdf.pages]
    for pi, (W, H, words) in enumerate(pages):
        for i, w in enumerate(words):
            if not (w['text'] in ('Battle', 'Notas') and i + 1 < len(words) and words[i + 1]['text'] in ('Notes', 'de') and abs(words[i + 1]['top'] - w['top']) < 2): continue
            if w['text'] == 'Notas' and not any(i + k < len(words) and words[i + k]['text'].lower().startswith('batalla') for k in (2, 3)): continue
            if w.get('height', 10) < 9: continue   # body text mentioning "battle notes"
            x0 = w['x0'] - 4; x1 = W / 2 + 4 if w['x0'] < W / 2 - 20 else W
            body = lines_of(words, x0, x1, w['bottom'] + 1, H)
            # the side columns: the x of each army header (first line) or each Commander bullet
            cmdx = sorted({round(ws[0]['x0']) for t, ws in body[:14] for k, q in enumerate(ws) if CMD.match(text(ws[k:k + 3])) or (q['text'] == '•' and k + 1 < len(ws) and re.match(r'Comm?and[ae]nte?s?:?$|Commanders?:?$', ws[k + 1]['text']))} |
                          {round(q['x0']) for t, ws in body[:14] for k, q in enumerate(ws) if q['text'] == '•' and k + 1 < len(ws) and re.match(r'Comm?and[ae]nte?s?:?$|Commanders?:?$', ws[k + 1]['text'])})
            colb = cmdx[1] - 3 if len(cmdx) > 1 else (x0 + x1) / 2
            sides = [{'head': '', 'lines': []}, {'head': '', 'lines': []}]; notes = []; banners = None; kind = None; vy = None
            for t, ws in body:
                full = text(ws)
                if re.match(r'^(Victory|Victoria)$', full) or re.match(r'^(Victory|Victoria)$', text([q for q in ws if q['x0'] >= colb])) and not [q for q in ws if q['x0'] < colb]:
                    vy = t; break
                if full.startswith('*') or (notes and not full.startswith('•') and not [q for q in ws if q['x0'] >= colb - 2 and q['x0'] <= colb + 2]):
                    if full.startswith('*') or notes: notes.append(full) if full.startswith('*') else notes.__setitem__(-1, notes[-1] + ' ' + full); continue
                for n, part in enumerate(([q for q in ws if q['x0'] < colb], [q for q in ws if q['x0'] >= colb])):
                    p = text(part).strip()
                    if not p: continue
                    if p.startswith('•'): sides[n]['lines'].append(p)
                    elif sides[n]['lines']: sides[n]['lines'][-1] += ' ' + p
                    else: sides[n]['head'] = (sides[n]['head'] + ' ' + p).strip()
            if len(cmdx) <= 1:   # the sides stacked one above the other (base game, Spanish-language books)
                sides = []; pend = ''; notes = []
                for t, ws in body:
                    if vy is not None and t >= vy: break
                    full = text(ws)
                    if full.startswith('*'): notes.append(full); continue
                    if notes and not full.startswith('•') and not sides: notes[-1] += ' ' + full; continue
                    if CMD.match(full): sides.append({'head': pend.strip(), 'lines': [full]}); pend = ''
                    elif full.startswith('•') and sides: sides[-1]['lines'].append(full)
                    elif sides and sides[-1]['lines'] and not pend and full[:1].islower(): sides[-1]['lines'][-1] += ' ' + full
                    else: pend += ' ' + full
            rules = []
            if vy is not None:
                rest = lines_of(words, x0, x1, vy + 1, H)
                for t, ws in rest[:6]:
                    m = BAN.match(text(ws))
                    if m: banners = int(m.group(1)); kind = m.group(2); break
                # special rules: in this column, then the next column / page if they run on
                regions = [(x0, x1, vy + 1, pi)]
                if x1 < W: regions.append((W / 2 - 4, W, 0, pi))
                regions.append((0, W / 2 + 4, 0, pi + 1))
                on = False; done = False
                for rx0, rx1, ry0, rp in regions:
                    if rp >= len(pages) or done: break
                    for t, ws in lines_of(pages[rp][2], rx0, rx1, ry0, pages[rp][1]):
                        s = text(ws)
                        if re.match(r'^(Special Rules|Reglas Especiales)$', s, re.I): on = True; continue
                        if not on: continue
                        if END.search(s) or re.match(r'^© ?20|^Command & Colors|^Commands & Colors', s): done = True; break
                        rules.append(s)
                    if not on: break
            sc = {'page': pi + 1, 'banners': banners, 'kind': kind, 'notes': notes, 'rules': re.sub(r'\s+', ' ', ' '.join(rules)).replace('- ', '').strip(), 'sides': []}
            for sd in sides:
                d = {'head': sd['head'], 'first': False, 'extra': []}
                for t in sd['lines']:
                    if CMD.match(t): d['commander'] = CMD.match(t).group(2).strip()
                    elif CARDS.match(t): d['cards'] = int(CARDS.match(t).group(1))
                    elif TAC.match(t): d['tactician'] = int(TAC.match(t).group(1))
                    elif FIRST.match(t): d['first'] = True
                    if re.search(r'([0-9]+|ninguna) (Iron Will|Fichas? de Voluntad)', t, re.I): d['ironwill'] = re.search(r'([0-9]+|ninguna) (Iron Will|Fichas? de Voluntad)', t, re.I).group(1).replace('ninguna', '0')
                    else: d['extra'].append(t.lstrip('• '))
                sc['sides'].append(d)
            out.append(sc)
    return out


if __name__ == '__main__':
    p, pre, first = sys.argv[1], sys.argv[2], int(sys.argv[3])
    for n, sc in enumerate([x for x in parse(p) if any(s.get('commander') for s in x['sides'])]):
        sc['code'] = '%s%03d' % (pre, first + n)
        print(json.dumps(sc, ensure_ascii=False))
