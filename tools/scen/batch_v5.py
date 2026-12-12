# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Batch draft of v6 scenarios from v5.1 saves (Mark, 3 Nov 2026: the v5.1 saves are the definitive copies).
python3 batch_v5.py <collection> <campaign> <out dir> <save.vsav>...
For each save: decode, dump the pieces (java V5Pieces), pull the NOTES text (title, history, battle notes), run
v5_to_v6.py, then fill in what the notes give: name, date, commanders, cards, Tactician cards, first player, banners,
special rules; the history goes to <code>.notes.txt. Objectives and rule options still need a hand check (# TODO lines)."""
import sys, os, re, subprocess, zipfile
HERE = os.path.dirname(os.path.abspath(__file__))
V = os.environ.get('VASSAL_LIB') or subprocess.check_output([os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'vassal-lib.sh')], text=True).strip()
collection, campaign, out = sys.argv[1:4]
os.makedirs(out, exist_ok=True)

def decode(path):
    z = zipfile.ZipFile(path); raw = z.read('savedGame').decode('latin-1')
    key = int(raw[5:7], 16); body = raw[7:]
    return bytes(int(body[i:i + 2], 16) ^ key for i in range(0, len(body) - 1, 2)).decode('utf-8', 'replace')

for path in sys.argv[4:]:
    base = os.path.basename(path)
    code = re.match(r'([A-Z]+\d+)', base).group(1)
    dec = decode(path)
    w = os.path.join(out, code)
    open(w + '.dec', 'w', encoding='utf-8').write(dec)
    subprocess.run(['java', '-cp', '/tmp/v5p:' + V + '/*', 'V5Pieces', w + '.dec', w + '.jsonl'], check=True, stderr=subprocess.DEVNULL)
    i = dec.find('\x1bNOTES\t')
    notes = dec[i + 7:dec.find('\x1b', i + 1)] if i >= 0 else ''
    notes = notes.replace('\\P', '\n').replace('\r', '').replace('|', '\n')
    title = notes.strip().split('\n')[0].strip()
    open(w + '.notes', 'w', encoding='utf-8').write(notes)
    draft = subprocess.run(['python3', os.path.join(HERE, 'v5_to_v6.py'), w + '.jsonl', w + '.notes', code, collection],
                           capture_output=True, text=True)
    lines = draft.stdout.rstrip('\n').split('\n')
    err = draft.stderr
    # name and date from the title line: "B004 - Corunna - 16 January 1809"
    m = re.match(r'\s*[A-Z]+\d+\s*-\s*(.*?)\s*-\s*(\d{1,2}\s+\w+\s+\d{4}.*)$', title)
    name, date = (m.group(1), m.group(2)) if m else (re.sub(r'^\s*[A-Z]+\d+\s*-\s*', '', title), '')
    tac = {}
    for nat_line in re.finditer(r'(\w[\w ]*?) Army\s*\n(.*?)(?:\n\s*\n|\Z)', notes, re.S):
        t = re.search(r'(\d+)\s+Tactician', nat_line.group(2))
        if t: tac[nat_line.group(1).strip().upper().split()[-1]] = t.group(1)
    hist = ''
    h = re.search(r'Historical Background\s*\n(.*?)(?:The stage is set|Battle Notes)', notes, re.S)
    if h:
        paras = [' '.join(l.strip() for l in p.split('\n')).strip() for p in re.split(r'\n\s*\n', h.group(1).strip())]
        # the v5 text is broken at the printed line ends: join lines, keep paragraph breaks where a line ends a sentence short
        text = []
        for p in paras:
            if p: text.append(p)
        hist = '\n\n'.join(text)
    res = []
    clean = []
    for l in lines:
        if l.startswith('rule: '):
            t = l[6:].rstrip('\\ ').strip()
            if not t or t.lower() == 'none' or t.lower().startswith(('vassal', 'note (official')): continue   # v5 module notes are not rules
            t = re.sub(r'\s*Vassal (?:module )?note:.*$', '', t, flags=re.I).strip()
            l = 'rule: ' + t
        clean.append(l)
    lines = clean
    for l in lines:
        if l.startswith('name: '): l = 'name: ' + name
        elif l.startswith('date: '): l = 'date: ' + date
        elif l.startswith('collection: '):
            res.append(l); res.append('campaign: ' + campaign); res.append('designer: Richard Borg'); res.append('official: yes'); continue
        res.append(l)
    # Tactician cards after the sides
    sides = [i for i, l in enumerate(res) if l.startswith('side: ')]
    if not sides: print('%s  NO SIDES (the converter found no armies): %s' % (code, err.strip()[:200])); continue
    k = max(sides)
    for sd_line in [l for l in res if l.startswith('side: ')]:
        sd, nat = sd_line.split()[1], sd_line.split()[3]
        n = tac.get(nat) or tac.get(sd_line.split()[2].upper())
        if n: k += 1; res.insert(k, 'tactician: %s %s' % (sd, n))
    open(w + '.txt', 'w', encoding='utf-8').write('\n'.join(res) + '\n')
    # (names are placed by v5_to_v6.py itself, labels.py; fix_labels.py would move every label of a repeated name to one hex)
    if hist: open(w + '.notes.txt', 'w', encoding='utf-8').write(hist + '\n')
    rules = [l for l in res if l.startswith('rule: ')]
    print('%s  %s (%s)  units=%d leaders=%d rules=%d %s' % (code, name, date, sum(l.startswith('unit:') for l in res), sum(l.startswith('leader:') for l in res), len(rules), ('ERR ' + err.strip().replace('\n', '; ')) if err.strip() else ''))
