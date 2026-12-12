# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Fetch every scenario page listed on commandsandcolors.net's statistics page and extract its catalogue data.
python3 fetch_pages.py  -> pages/<code>.html and catalogue.json"""
import json, re, html, os, time, subprocess
stats = json.load(open('stats.json'))
os.makedirs('pages', exist_ok=True)
BOXES = ['Base Game'] + ['Expansion %d' % i for i in range(1, 8)]
def text_lines(s):
    s = re.sub(r'<script.*?</script>', '', s, flags=re.S); s = re.sub(r'<style.*?</style>', '', s, flags=re.S)
    t = html.unescape(re.sub('<[^>]+>', '\n', s))
    return [l.strip() for l in t.split('\n') if l.strip()]
out = {}
for code, st in stats.items():
    f = 'pages/%s.html' % code
    if (not os.path.exists(f) or os.path.getsize(f) < 1000) and not os.environ.get('NOFETCH'):
        subprocess.run(['curl', '-sS', '-m', '60', '-o', f, st['url']])
        time.sleep(0.4)
    try: L = text_lines(open(f, encoding='utf-8', errors='replace').read()); i = L.index('Details')
    except Exception: out[code] = dict(st, armies=[], tags=[]); continue   # page not fetched (yet): statistics only
    d = dict(st); d['armies'] = []; d['tags'] = []
    j = i + 1
    while j < len(L) and L[j] != 'Total Plays:':
        l = L[j]
        if l == 'Written by:': d['author'] = L[j + 1]; j += 2; continue
        if l.startswith('Published:'): d['published'] = l.split(':', 1)[1].strip()
        elif l in BOXES: d['box'] = l
        elif l.startswith('Banners:'): d['banners'] = l.split(':', 1)[1].strip()
        elif l.startswith('Army:'): d['armies'].append(l.split(':', 1)[1].strip())
        elif ':' in l and not l.startswith(('Category', 'Last Updated', 'Hits')): d['tags'].append(l)
        j += 1
    try:
        k = L.index('Total Plays:'); vp = [L[x + 1] for x in range(k, min(k + 12, len(L))) if L[x] == 'Avg VP:']
        if len(vp) >= 2: d['avg_vp_top'], d['avg_vp_bottom'] = vp[0], vp[1]
    except ValueError: pass
    out[code] = d
json.dump(out, open(os.environ.get('OUT', 'catalogue.json'), 'w'), ensure_ascii=False, indent=1)
print(len(out), 'scenarios')
