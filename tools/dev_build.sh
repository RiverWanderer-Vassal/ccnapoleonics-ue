#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
# Compile engine + UI + VASSAL classes into build/mod with the i18n bundles, rule books and scenarios (for tests and Standalone).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
rm -rf $ROOT/build/mod && mkdir -p $ROOT/build/mod
# javac with the JVM notices left out; a failed compile stops the build (overnight review, 1 Jan 2027: "grep ... || true"
# hid the failure and the build went on)
jc() { local out; out=$(mktemp); if javac "$@" >"$out" 2>&1; then grep -v "Picked up\|^Note" "$out" || true; rm -f "$out"; else grep -v "Picked up\|^Note" "$out"; rm -f "$out"; echo "javac failed: build stopped" >&2; exit 4; fi; }
jc -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java')
# the hidden v4 replay's silent sound classes (V4Launch puts them ahead of Vassal's own in that process only): shipped
# as ccnue/vassal/hush/*.bin so the player's own Vassal never loads them
rm -rf $ROOT/build/hush && mkdir -p $ROOT/build/hush $ROOT/build/mod/ccnue/vassal/hush && jc -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/hush $(find $ROOT/vassal/hush -name '*.java')
for c in $ROOT/build/hush/VASSAL/tools/*.class; do cp "$c" $ROOT/build/mod/ccnue/vassal/hush/$(basename "$c" .class).bin; done
compgen -G "$ROOT/engine/src/ccnue/scenarios/*.txt" >/dev/null && compgen -G "$ROOT/docs/rules/*-src.txt" >/dev/null && [ -f "$ROOT/art_extra/ccnnet_logo.png" ] || bash $ROOT/tools/get-scenarios.sh
bash $ROOT/tools/i18n/build_all.sh
(cd $ROOT && python3 tools/standards_check.py) || { echo "A core standard is missing (cc-ue-core docs/standards-register.md)"; exit 1; }
mkdir -p $ROOT/build/mod/ccnue/i18n $ROOT/build/mod/ccnue/scenarios
cp $ROOT/engine/src/ccnue/i18n/*.properties $ROOT/build/mod/ccnue/i18n/
cp $ROOT/engine/src/ccnue/scenarios/*.txt $ROOT/engine/src/ccnue/scenarios/*.tsv $ROOT/build/mod/ccnue/scenarios/
cp $ROOT/engine/src/ccnue/scenarios/*.tournament.json $ROOT/build/mod/ccnue/scenarios/ 2>/dev/null || true   # tournament schedules
mkdir -p $ROOT/build/mod/ccnue/plans && cp $ROOT/engine/src/ccnue/plans/*.plan $ROOT/build/mod/ccnue/plans/   # battle plans for the Stronger (bot thread, 15 Nov 2026)
mkdir -p $ROOT/build/mod/ccnue/lessons && cp $ROOT/engine/src/ccnue/lessons/*.txt $ROOT/build/mod/ccnue/lessons/   # the tutorial's lessons
mkdir -p $ROOT/build/mod/ccnue/ai && cp $ROOT/engine/src/ccnue/ai/*.txt $ROOT/build/mod/ccnue/ai/   # paste mode for outside AIs: the primer (#391)
