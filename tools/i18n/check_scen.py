#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Scenario text against its scenario: every scen.<code>.<part> text of tools/i18n/gmt/<lang>.gmt.json must sit on
the English line it translates.

The module looks a scenario's text up by place (Text.scenarioPart: name, date, label.<hex>, rule.N, tour.N, faq.N,
history), so a key under the wrong number shows the wrong rule in every language, and check.py cannot see it. This
reads each scenario as a new game does (plain lines and "since OPTION:" lines; "until" and "old" lines are for games
started before the option) and fails when
  - the English text of a key is not the scenario's own line at that place (history: the <code>.notes.txt text),
  - a scenario with any text translated lacks one of its rules, tour stops or rulings (labels are not required:
    a label that is only a place name stays as it is),
  - a key points past the scenario's last rule, tour stop or ruling, or at a hex without a label,
  - a language lacks a key the English file has, or has one it does not.
Usage: python3 check_scen.py [scenario folder] [gmt folder]; prints "scenario text problems: N" and exits 1 when N > 0.
A scenario whose file is not in the folder is listed and skipped.
"""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
SCEN = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', '..', 'engine', 'src', 'ccnue', 'scenarios')
GMT = sys.argv[2] if len(sys.argv) > 2 else os.path.join(HERE, 'gmt')
LANGS = ['da', 'de', 'es', 'fr', 'it', 'ja', 'ko', 'nl', 'pl', 'zh']


def read(code):
    """The lines a new game reads: {'name':..,'date':..,'rule':[..],'tour':[..],'faq':[..],'label':{hex: name}}."""
    s = {'name': None, 'date': None, 'rule': [], 'tour': [], 'faq': [], 'label': {}}
    with open(os.path.join(SCEN, code + '.txt'), encoding='utf-8') as f:
        for ln in f:
            ln = ln.rstrip('\n')
            if re.match(r'^(until|old) ', ln): continue
            ln = re.sub(r'^since [A-Za-z_0-9]+: ?', '', ln)
            m = re.match(r'^#?(name|date|rule|tour|faq|label): ?(.*)$', ln)
            if not m: continue
            key, val = m.group(1), m.group(2).strip()
            if key in ('name', 'date'): s[key] = val
            elif key == 'rule': s['rule'].append(val)
            elif key == 'tour': s['tour'].append(val.split('|', 1)[1].strip() if '|' in val else val)
            elif key == 'faq': s['faq'].append(val.split('|', 2)[2].strip() if val.count('|') >= 2 else val)
            elif key == 'label' and ' ' in val:
                at, name = val.split(' ', 1); s['label'][at] = name.strip()
    return s


def main():
    en = json.load(open(os.path.join(GMT, 'en.gmt.json'), encoding='utf-8'))
    keys = sorted(k for k in en if k.startswith('scen.'))
    problems, skipped = [], []
    by = {}
    for k in keys:
        code, part = k.split('.', 2)[1:]
        by.setdefault(code, {})[part] = en[k]
    for code, parts in sorted(by.items()):
        notes = os.path.join(SCEN, code + '.notes.txt')
        if 'history' in parts and os.path.exists(notes):
            if parts['history'].strip() != open(notes, encoding='utf-8').read().strip():
                problems.append(f'scen.{code}.history: not the text of {code}.notes.txt')
        if not os.path.exists(os.path.join(SCEN, code + '.txt')):
            skipped.append(code); continue
        s = read(code)
        for part, text in sorted(parts.items()):
            k = f'scen.{code}.{part}'
            if part in ('name', 'date'):
                if s[part] != text: problems.append(f'{k}: English is not the scenario\'s {part} ("{s[part]}")')
            elif part.startswith('label.'):
                want = s['label'].get(part[6:])
                if want is None: problems.append(f'{k}: the scenario has no label at {part[6:]}')
                elif want != text: problems.append(f'{k}: English is not the scenario\'s label ("{want}")')
            elif re.match(r'^(rule|tour|faq)\.\d+$', part):
                kind, n = part.split('.'); n = int(n)
                if n < 1 or n > len(s[kind]): problems.append(f'{k}: the scenario has {len(s[kind])} {kind} lines')
                elif s[kind][n - 1] != text: problems.append(f'{k}: English is not the scenario\'s {kind} {n} ("{s[kind][n - 1][:60]}…")')
        for kind in ('rule', 'tour', 'faq'):
            have = {int(p.split('.')[1]) for p in parts if re.match(rf'^{kind}\.\d+$', p)}
            for n in range(1, len(s[kind]) + 1):
                if n not in have: problems.append(f'scen.{code}.{kind}.{n}: not translated, though {code} has other text translated')
    for l in LANGS:
        d = json.load(open(os.path.join(GMT, l + '.gmt.json'), encoding='utf-8'))
        mine = {k for k in d if k.startswith('scen.')}
        for k in sorted(set(keys) - mine): problems.append(f'{l}: lacks {k}')
        for k in sorted(mine - set(keys)): problems.append(f'{l}: has {k}, which the English file does not')
        for k in sorted(mine & set(keys)):
            if not str(d[k]).strip(): problems.append(f'{l}: {k} is empty')
    for p in problems: print(p)
    if skipped: print('no scenario file, not checked: ' + ' '.join(skipped))
    print(f'scenario text problems: {len(problems)} ({len(by)} scenarios, {len(keys)} texts)')
    return 1 if problems else 0


if __name__ == '__main__':
    sys.exit(main())
