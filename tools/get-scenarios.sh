#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
# The scenario set-ups and notes, and the rule-book sources and pages, are GMT Games' and the community designers' material,
# so they are not in this public repository: they live in the private art repo (RiverWanderer-Vassal/art-gmt,
# cc-napoleonics/scenarios, rules-src, rules-html, assets (art_extra images and art_src sounds), i18n: the GMT card, Tactician and Army Reference Card wording and scenario names). This fetches them (a shallow, sparse clone into
# ${VASSAL_ART_CACHE:-~/.cache/vassal-module-art}/art-gmt, never under iCloud, Dropbox or Documents; run again to update),
# checks cc-napoleonics/MANIFEST.sha256, and copies them to the git-ignored folders, which is git-ignored, so the build and the tests find them where
# they always did. Needs read access to art-gmt (the owner's account).
set -euo pipefail
cd "$(dirname "$0")/.."
REPO=RiverWanderer-Vassal/art-gmt; GAME=cc-napoleonics; SUB=$GAME/scenarios
CACHE=${VASSAL_ART_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/vassal-module-art}; CACHE=${CACHE/#\~/$HOME}
case "$CACHE" in *"Mobile Documents"*|*[Dd]ropbox*|*/Documents/*|*/Documents) echo "refusing an art cache under iCloud, Dropbox or Documents: $CACHE"; exit 2;; esac
CLONE="$CACHE/art-gmt"; export GIT_TERMINAL_PROMPT=0
if [ ! -d "$CLONE/.git" ]; then
  mkdir -p "$CACHE"
  git clone -q --depth 1 --filter=blob:none --sparse "https://github.com/$REPO.git" "$CLONE"
  git -C "$CLONE" sparse-checkout set --no-cone "/$SUB/" "/$GAME/rules-src/" "/$GAME/rules-html/" "/$GAME/i18n/" "/$GAME/assets/" "/$GAME/MANIFEST.sha256"
else
  git -C "$CLONE" sparse-checkout add "/$SUB/" "/$GAME/rules-src/" "/$GAME/rules-html/" "/$GAME/i18n/" "/$GAME/assets/" "/$GAME/MANIFEST.sha256"
  git -C "$CLONE" fetch -q --depth 1 origin HEAD
  git -C "$CLONE" reset -q --hard FETCH_HEAD
fi
[ -d "$CLONE/$SUB" ] || { echo "no $SUB in $REPO"; exit 1; }
( cd "$CLONE/$GAME" && python3 - <<'PY'
import hashlib, os, sys
bad = n = 0
for line in open('MANIFEST.sha256', encoding='utf-8'):
    if not line.strip(): continue
    h, f = line.rstrip('\n').split(None, 1); f = f.lstrip('*').removeprefix('./')
    if not f.startswith(('scenarios/', 'rules-src/', 'rules-html/', 'i18n/', 'assets/')): continue
    n += 1
    if not os.path.isfile(f) or hashlib.sha256(open(f, 'rb').read()).hexdigest() != h:
        bad += 1; print('MANIFEST MISMATCH:', f)
if bad or not n: sys.exit(1)
print(f'manifest: {n} files match')
PY
)
mkdir -p engine/src/ccnue/scenarios docs/rules engine/src/ccnue/rules tools/i18n/gmt art_extra art_src/snd
cp "$CLONE/$SUB"/* engine/src/ccnue/scenarios/
cp "$CLONE/$GAME/rules-src"/* docs/rules/
cp "$CLONE/$GAME/rules-html"/* engine/src/ccnue/rules/
cp "$CLONE/$GAME/i18n"/*.gmt.json tools/i18n/gmt/
cp "$CLONE/$GAME/assets/art_extra"/* art_extra/
cp "$CLONE/$GAME/assets/art_src_snd"/* art_src/snd/
echo "scenarios: $(ls engine/src/ccnue/scenarios | wc -l) files, rule books: $(ls docs/rules | wc -l) sources, $(ls engine/src/ccnue/rules | wc -l) pages"
