# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Write a language's entries (JSON dict) as a UTF-8 .properties bundle: python3 write_props.py <lang> <in.json>"""
import json, sys, os
lang, src = sys.argv[1], sys.argv[2]
d = json.load(open(src))
# GMT's card, Tactician and Army Reference Card wording and scenario names are not in this public repo: tools/get-scenarios.sh
# fetches them from the private art repo into tools/i18n/gmt/<lang>.gmt.json, merged in here.
_g = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gmt', '%s.gmt.json' % lang)
if os.path.isfile(_g): d.update(json.load(open(_g, encoding='utf-8')))
# The designer's Short Supply wording (Command and Tactician) is withdrawn for now (Mark, 23 Dec 2026: "not in the public
# domain"; ccnue.engine.Game.WITHDRAWN_FACES): left out of the module unless DESIGNER_SHORT_SUPPLY=1.
WITHDRAWN = ('cardtext.SHORT_SUPPLY_updated', 'tactext.SHORT_SUPPLY')
if os.environ.get('DESIGNER_SHORT_SUPPLY') != '1':
    for k in WITHDRAWN: d.pop(k, None)
elif lang == 'en' or os.environ.get('CCN_REQUIRE_GMT'): sys.exit('missing %s: run tools/get-scenarios.sh' % _g)
out = os.path.join(os.path.dirname(__file__), '..', '..', 'engine', 'src', 'ccnue', 'i18n', 'ccnue_%s.properties' % lang)
os.makedirs(os.path.dirname(out), exist_ok=True)
def esc(v):
    v = v.replace('\\', '\\\\').replace('\n', '\\n')
    if v.startswith(' '): v = '\\' + v
    return v
groups = {}
for k in sorted(d): groups.setdefault(k.split('.')[0], []).append(k)
with open(out, 'w', encoding='utf-8') as f:
    f.write('# CCN UE text — %s. UTF-8. Template syntax: see ccnue.engine.Text.\n' % lang)
    if lang != 'en': f.write('# DRAFT translation (Claude) for community review. Corrections: copy this file to your VASSAL folder\n# (ccnue/ccnue_%s.properties) and edit; the module uses your copy over its own.\n' % lang)
    for g in groups:
        f.write('\n# --- %s\n' % g)
        for k in groups[g]: f.write('%s=%s\n' % (k.replace(':', '\\:').replace('=', '\\='), esc(d[k])))
print(out, len(d))
