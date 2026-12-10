#!/usr/bin/env python3
"""Make the in-game rule books, one per game format, from docs/rules/rules-src.txt (see its header for the markup).
Writes engine/src/ccnue/rules/<key>.html (shown in the module) and, with --review, one page holding them all."""
import html, re, sys, os
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, 'docs/rules/rules-src.txt'); OUT = os.path.join(ROOT, 'engine/src/ccnue/rules')
FORMATS = [  # key, variables
  ('epic2', dict(E=1, p=2)), ('epic4', dict(E=1, p=4)), ('epic6', dict(E=1, p=6)), ('epic8', dict(E=1, p=8)),
  ('gb8', dict(GB=1, G=1, p=8)), ('gb8-1st', dict(GB=1, G=1, ED1=1, p=8)),
  ('gb6', dict(GB=1, G=1, p=6)), ('gb6-1st', dict(GB=1, G=1, ED1=1, p=6)),
  ('gb-mcg2', dict(GB=1, MCG=1, p=2)), ('gb-mcg4', dict(GB=1, MCG=1, p=4)),
  ('gb-gg2', dict(GB=1, GG=1, p=2)), ('gb-gg4', dict(GB=1, GG=1, p=4)),
]
# pages of their own, each from its own source (same markup, no format variables)
STANDALONE = [('solo-po3', 'docs/rules/solo-po3-src.txt'), ('solo-cdg', 'docs/rules/solo-cdg-src.txt')]
CSS = """body { font-family: SansSerif; font-size: 12pt; margin: 10px; }
h1 { font-size: 17pt; color: #1f3a5f; margin-bottom: 4px; }
h2 { font-size: 14pt; color: #1f3a5f; margin-top: 14px; margin-bottom: 4px; }
h3 { font-size: 12pt; color: #1f3a5f; margin-top: 10px; margin-bottom: 2px; }
p { margin-top: 3px; margin-bottom: 5px; }
ul { margin-top: 2px; margin-bottom: 5px; }
.chg { background-color: #fbefd0; }
.note { background-color: #e6eef8; color: #24384f; }
.ex { color: #555555; font-style: italic; }
.key { font-size: 10pt; color: #555555; }"""

def select(lines, v):
    env = dict(E=0, GB=0, G=0, MCG=0, GG=0, ED1=0, p=0); env.update(v); env['EP'] = env['E'] or env['GG']
    out, stack = [], []   # stack of (this branch on, any branch taken, parent on)
    on = True
    for l in lines:
        if l.startswith('@#'): continue
        m = re.match(r'@(if|elif|else|end)\b\s*(.*)', l)
        if m:
            k, e = m.groups()
            if k == 'if':
                c = on and bool(eval(e, {}, env)); stack.append([c, c, on]); on = c
            elif k == 'elif':
                t = stack[-1]; c = t[2] and not t[1] and bool(eval(e, {}, env)); t[0] = c; t[1] = t[1] or c; on = c
            elif k == 'else':
                t = stack[-1]; c = t[2] and not t[1]; t[0] = c; t[1] = True; on = c
            else:
                t = stack.pop(); on = t[2]
            continue
        if on: out.append(l.replace('{p}', str(env['p'])))
    assert not stack, 'unclosed @if'
    return out

def inline(t):
    return html.escape(t).replace('›', '&rsaquo;').replace('…', '&hellip;')

def render(lines):
    h, ul, para = [], False, []
    def endp():
        if para: h.append('<p>' + ' '.join(para) + '</p>'); para.clear()
    def endul():
        nonlocal ul
        if ul: h.append('</ul>'); ul = False
    for l in lines:
        s = l.rstrip()
        if not s: endp(); endul(); continue
        for pre, tag in (('# ', 'h1'), ('## ', 'h2'), ('### ', 'h3')):
            if s.startswith(pre): endp(); endul(); h.append(f'<{tag}>{inline(s[len(pre):])}</{tag}>'); break
        else:
            if s.startswith('- '):
                endp()
                if not ul: h.append('<ul>'); ul = True
                t = s[2:]
                if t.startswith('! '): h.append(f'<li><span class="chg">{inline(t[2:])}</span></li>')
                else: h.append(f'<li>{inline(t)}</li>')
                continue
            endul()
            if s.startswith('! '): endp(); h.append(f'<p class="chg">{inline(s[2:])}</p>')
            elif s.startswith('> '): endp(); h.append(f'<p class="note">{inline(s[2:])}</p>')
            elif s.startswith('^ '): endp(); h.append(f'<p class="ex">{inline(s[2:])}</p>')
            else: para.append(inline(s))
    endp(); endul()
    # a key under the title
    i = next(k for k, x in enumerate(h) if x.startswith('<h1>'))
    h.insert(i + 1, '<p class="key"><span class="chg">&nbsp;Changed from the rule book&nbsp;</span> &nbsp; <span class="note">&nbsp;How this module plays it&nbsp;</span></p>')
    return '\n'.join(h)

def page(body, title):
    return f'<html><head><meta charset="utf-8"><title>{html.escape(title)}</title><style>\n{CSS}\n</style></head><body>\n{body}\n</body></html>\n'

def main():
    src = open(SRC, encoding='utf-8').read().split('\n')
    os.makedirs(OUT, exist_ok=True)
    allb = []
    for key, v in FORMATS:
        body = render(select(src, v))
        title = re.search(r'<h1>(.*?)</h1>', body).group(1)
        open(os.path.join(OUT, key + '.html'), 'w', encoding='utf-8').write(page(body, html.unescape(title)))
        allb.append((key, title, body))
        print(key, len(body))
    for key, path in STANDALONE:
        body = render(select(open(os.path.join(ROOT, path), encoding='utf-8').read().split('\n'), {}))
        title = re.search(r'<h1>(.*?)</h1>', body).group(1)
        open(os.path.join(OUT, key + '.html'), 'w', encoding='utf-8').write(page(body, html.unescape(title)))
        allb.append((key, title, body))
        print(key, len(body))
    if '--review' in sys.argv:
        p = sys.argv[sys.argv.index('--review') + 1]
        toc = ''.join(f'<li><a href="#{k}">{t}</a></li>' for k, t, _ in allb)
        parts = ''.join(f'<hr><a name="{k}"></a>{b}' for k, _, b in allb)
        open(p, 'w', encoding='utf-8').write(page('<h1>CCN UE: rule books by format</h1><ul>' + toc + '</ul>' + parts, 'Rule books by format'))
main()
