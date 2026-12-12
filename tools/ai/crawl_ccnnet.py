# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Collect the .vlog (and zipped log) attachment links from the C&C.net Napoleonics forums.

Forums: General (4, where the tournament round reports and their logs are posted:
about 550 topics), Online Games and Tournaments (19), Maps & Scenarios (9),
Opponents Wanted (15) and The Boardgame (1). Topic lists are cached per forum in
ai-logs/topics-<forum>.tsv; the per-topic links in ai-logs/vlog_index.json
(topics already crawled are skipped). Writes ai-logs/urls.txt.
Logs are other players' games: kept out of the repo (ai-logs is git-ignored), no names kept.
"""
import re, subprocess, time, json, os, html
B = "https://www.commandsandcolors.net"
FORUMS = ['4-general', '19-online-games-and-tournaments', '9-maps-scenarios', '15-opponents-wanted', '1-the-boardgame']
os.makedirs('ai-logs', exist_ok=True)

def get(u):
    r = subprocess.run(['curl', '-sS', '--max-time', '40', '-L', u], capture_output=True)
    return r.stdout.decode('utf-8', 'replace')

def topics(forum):
    f = f'ai-logs/topics-{forum}.tsv'
    old = 'ai-logs/topics.tsv'
    if forum == '4-general' and not os.path.exists(f) and os.path.exists(old):
        os.replace(old, f)
    if not os.path.exists(f):
        pat = re.compile(r'href="(/napoleonics/forum/' + forum + r'/\d+-[^"?#]+\.html)"')
        first = get(B + f'/napoleonics/forum/{forum}.html')
        last = max([int(x) for x in re.findall(r'start=(\d+)', first)] + [0])   # the last page's offset
        found = set(pat.findall(first))
        for st in range(20, last + 1, 20):
            for _ in range(3):   # the site resets connections now and then
                new = set(pat.findall(get(B + f'/napoleonics/forum/{forum}.html?start={st}')))
                if new: break
                time.sleep(3)
            found |= new; time.sleep(0.4)
        bySlug = {}   # deep listing pages repeat one topic under many message ids: keep one per slug
        for t in sorted(found): bySlug.setdefault(t.rsplit('/', 1)[-1].split('-', 1)[-1], t)
        open(f, 'w').write('\n'.join(sorted(bySlug.values())) + '\n')
    return [l.split('\t')[0].strip() for l in open(f) if l.strip()]

LINK = re.compile(r'href="([^"]+?\.(?:vlog|zip))"', re.I)
idx = json.load(open('ai-logs/vlog_index.json')) if os.path.exists('ai-logs/vlog_index.json') else {}
for forum in FORUMS:
    ts = topics(forum)
    print(forum, len(ts), 'topics', flush=True)
    for i, t in enumerate(ts):
        if t in idx: continue
        seen, start, title = set(), 0, None
        while True:
            h = get(B + t + (f"?start={start}" if start else ""))
            if title is None:
                m = re.search(r'<title>([^<]*)</title>', h); title = m.group(1) if m else ''
            for u in LINK.findall(h):
                u = html.unescape(u)
                if u.startswith('/'): u = B + u
                if 'commandsandcolors.net' in u and '/attachments/' in u: seen.add(u)
            if f"start={start+10}" not in h or start > 2000: break
            start += 10; time.sleep(0.3)
        idx[t] = {'title': title, 'vlogs': sorted(seen)}
        print(forum, i, len(seen), title[:60], flush=True)
        if i % 20 == 0: json.dump(idx, open('ai-logs/vlog_index.json', 'w'), indent=1)
        time.sleep(0.3)
json.dump(idx, open('ai-logs/vlog_index.json', 'w'), indent=1)
urls = sorted(set(u for v in idx.values() for u in v['vlogs']))
open('ai-logs/urls.txt', 'w').write('\n'.join(urls) + '\n')
print('total', len(urls))
