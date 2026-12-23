#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
# Writes engine/src/ccnue/i18n/ccnue_<lang>.properties for the 11 languages from tools/i18n/<lang>.json plus GMT's wording
# (tools/i18n/gmt, fetched by tools/get-scenarios.sh). The .properties files are generated and git-ignored.
set -euo pipefail
cd "$(dirname "$0")"
[ -f gmt/en.gmt.json ] || bash ../get-scenarios.sh
python3 check_coverage.py   # no text without a translation, none left to an English fallback in the code
python3 check_scen.py        # scenario text sits on the English line it translates (rule numbers, labels, backgrounds)
for l in da de en es fr it ja ko nl pl zh; do CCN_REQUIRE_GMT=1 python3 write_props.py $l $l.json >/dev/null; done
echo "wrote $(ls ../../engine/src/ccnue/i18n/ccnue_??.properties | wc -l) language files"
