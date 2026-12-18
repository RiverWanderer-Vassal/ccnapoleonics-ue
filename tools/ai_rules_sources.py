# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""A source for the RULES AI notebook (Help › Ask AI › Ask about the rules; Mark, 18 Dec 2026: "update the game
notebooklm to include all the variant rules covered by this module"): the variant, optional and Community rules the
module plays, in the module's own words, beside the published rule books the notebook already holds.

python3 tools/ai_rules_sources.py <out folder>

Writes official-variant-rules.md and unofficial-community-rules.md (two sources, so the unofficial one can be
unticked on its own; Mark, 18 Dec 2026). Only the module's own words (tools/i18n/en.json) and its unit tables: no GMT rule text.
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
d = json.load(open(os.path.join(ROOT, 'tools/i18n/en.json'), encoding='utf-8'))
def strip(s): return re.sub(r'\s+', ' ', re.sub(r'<[^>]+>', '', s)).strip()
def t(k): return strip(d.get(k, ''))

UNOFFICIAL_OPTS = {'GRUMBLERS', 'SQUARE_ADJ', 'DISPATCHES', 'GB1_CORPS_HAND', 'NAP_UNWELL', 'WARSAW', 'LAST_RESERVE',
                   'NIGHT_WITHDRAWAL', 'RUSSIAN_PAPER', 'WL_IMPETUOUS', 'ALLIED_RETREAT2', 'WL_GARDE', 'WL_BLUCHER', 'IT6',
                   'IT6_TUCK', 'IT6_SECREC', 'LATE_WAR', 'SUVOROV', 'FM_PRUSSIAN_PLAYER', 'OTM_MARCH', 'SQ_HEXES',
                   'FS_NO_STAND', 'B015_IMPETUOUS'}
SKIP = {'SWAP_FACE', 'CLASSIC_CARDS'}
def opts(unofficial):
    R = []
    for k, v in d.items():
        if not k.startswith('opt.') or k.endswith('.tip'): continue
        o = k[4:]
        if o.split('.')[0] in SKIP or o.startswith('SWAP_FACE') or (o in UNOFFICIAL_OPTS) != unofficial: continue
        tip = t(k + '.tip')
        R.append('- **%s**%s' % (strip(v), ': ' + tip if tip else ''))
    return R

# ---- OFFICIAL: the options GMT's books and the scenarios' battle notes give, scenario rules, solo ----
O = ['# Official: optional rules, scenario special rules and solitaire systems as played by the CCN UE Vassal module\n',
     'Part of the OFFICIAL group of sources. It lists, in the words the Commands & Colors: Napoleonics Ultimate Edition '
     '(CCN UE) Vassal module uses, the optional rules from GMT\'s rule books and from the scenarios\' own battle notes, the '
     'kinds of scenario special rule the module enforces, and the solitaire systems it plays. The full rules are in '
     'the GMT rule books and FAQs. Unofficial (Community) rules are in a separate source whose name starts "Unofficial".\n',
     '\n## Optional rules (official, or from a scenario\'s battle notes)\n'] + opts(False)
for k in ('ui.browser.gmtRulesTip', 'ui.browser.garrisonTip', 'ui.browser.grandBatteryTip'):
    if t(k): O.append('- ' + t(k))
if t('log.motherRussiaMarker'): O.append('\nMother Russia: ' + t('log.motherRussiaMarker').replace('{0}', 'A unit'))
O.append('\n## Scenario special rules the module enforces (by kind)\n')
for k, v in d.items():
    if k.startswith('ruletype.') and '{' not in v: O.append('- ' + strip(v))
O.append('\n## Solitaire systems (GMT\'s Power of Three and the CDG Solo System, Pack 2)\n')
for k in ('setup.solo.POWER_OF_THREE', 'setup.solo.CDG', 'ui.rules.cdgPdf', 'ui.rules.cdgPdfEpic', 'ui.opt.SOLO_RANDOM_FIRST_STRIKE',
          'ui.opt.SOLO_SHOW_HANDS', 'ui.opt.SOLO_AUTO_DISCARD'):
    if t(k): O.append('- ' + t(k))

# ---- UNOFFICIAL: Community rules, army variants, Dispatches, Leaders of Honor ----
L = ['# Unofficial: Community rules, army variants, Dispatches and Leaders of Honor (CCN UE Vassal module)\n',
     'Part of the UNOFFICIAL group of sources: none of this is a GMT rule. These are "Community" rules by players, '
     'chiefly Mark Benson, played by the Commands & Colors: Napoleonics Ultimate Edition (CCN UE) Vassal module only '
     'when the players choose them. Where they differ from the official rules, the official rules are the default. '
     'Untick this source to ask about the official rules alone.\n',
     '\n## Community options (each can be switched on for a game)\n'] + opts(True)
for k in ('ui.browser.variantTip', 'ui.browser.communityRulesTip', 'ui.browser.historicalTip'):
    if t(k): L.append('- ' + t(k))

# army variants: unit values from the engine's table
L.append('\n## Army variants (Community): Spanish Late War and Russian Suvorov\n')
L.append('Each variant replaces the official values of that army\'s units with the ones below, and its player aid '
         'replaces the official one. Columns: blocks; hexes moved; hexes moved and still battle; flags it may ignore; '
         'range of ranged combat; extra dice (beyond one per block) in ranged combat standing / after moving; extra dice in melee; extra melee dice against infantry; hexes retreated per flag. The official tables in the rule book and the expansion player aids give the standard values.')
src = open(os.path.join(ROOT, 'engine/src/ccnue/engine/Types.java'), encoding='utf-8').read()
for var, title in (('LATE_WAR', 'Spanish Late War (a veteran Spanish army; trained units)'), ('SUVOROV', 'Russian Suvorov')):
    L.append('\n### %s\n' % title)
    L.append('| Unit | Blocks | Move | Move and battle | Ignores flags | Range | Extra ranged dice (stand/move) | Extra melee dice | Extra melee dice vs infantry | Retreat per flag |')
    L.append('|---|---|---|---|---|---|---|---|---|---|')
    for m in re.finditer(r'v\("%s", new UnitType\(\w, "(\w+)", "([^"]+)", \w, (-?\d+), (-?\d+), (-?\d+), (-?\d+), (-?\d+), (-?\d+), (-?\d+), (-?\d+), (-?\d+)[^;]*?\)(\.retreat\((\d+), \d+\))?' % var, src):
        code, name, b, mv, mb, ig, rg, rs, rm, mel, mi = m.groups()[:11]
        L.append('| %s | %s | %s | %s | %s | %s | %s / %s | %s | %s | %s |' % (name, b, mv, mb, ig, rg if rg != '0' else '-', rs, rm, mel, mi, m.group(13) or 'as official'))
for k in ('ui.aid.trained', 'opt.RUSSIAN_PAPER.tip'):
    if t(k): L.append('\n' + t(k).replace('{0}', 'A unit'))

# Dispatches
L.append('\n## Dispatches (Community pilot expansion for Epic and Grand Battles with 6 or 8 players)\n')
for k, v in d.items():
    if k.startswith('dsp.') or k in ('ui.dsp.rulesNote', 'ui.dsp.notNow', 'ui.dsp.councilBlocks', 'ui.dsp.menuTip'):
        if '{' in v: continue
        if k.startswith('dsp.text.'): L.append('- Dispatch "%s": %s' % (t('dsp.card.' + k.split('.')[-1]) or k.split('.')[-1].replace('_', ' ').title(), strip(v)))
        elif not k.startswith('dsp.card.'): L.append('- ' + strip(v))

for name, lines in (('official-variant-rules.md', O), ('unofficial-community-rules.md', L)):
    open(os.path.join(out, name), 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
    print(name, os.path.getsize(os.path.join(out, name)))
