#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
# Build CCNapoleonicsUltimate.vmod: engine + UI + VASSAL classes, art, buildFile, moduledata.
#   tools/package.sh <ver>          the full module and the source bundle (commit first: the bundle holds the history)
#   tools/package.sh <ver> --guest  the Guest Module, build/CCNapoleonicsUltimate-Guest.vmod (Mark, 22 Nov 2026: "can CCN
#     have a guest like Ancients (lite version)?"; cc-ue-core standards, "The Guest Module"): the same code, name and
#     version WITHOUT the set-up code (ccnue/vassal/Setup), the scenario library, the computer players and their battle
#     plans, the box covers and the source; it joins games and opens game files (each game carries its scenario text).
#     A Guest removes data, not classes: only Setup and the computer players' classes go, and the check below loads it
#     under VASSAL's own loader and opens its pages. Library name "... Ultimate Edition Guest"; no bundle.
#   tools/package.sh <ver> --public --style V4|V5  the same public build "for v4 players" / "for v5 players"
#     (CCNapoleonicsUltimate-v4.vmod, -v5.vmod): its first opening takes that style without asking; same name and room.
#   tools/package.sh <ver> --public the public build, build/CCNapoleonicsUltimate-Public.vmod (Mark, 23 Nov 2026, "I take
#     the recommendation"): the same code, name and version WITHOUT the computer players, their battle plans, the
#     figures' art and the source; it sets up and plays every game, and finds itself public by the missing bot class
#     (CCNUEModule.PUBLIC: no computer opponent, no visual extras beyond v5's sounds). No bundle.
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
VER=${1:-0.0.0}; GUEST=""; [ "$2" = "--guest" ] && GUEST=1; PUB=""; [ "$2" = "--public" ] && PUB=1
# the alpha build (Mark, 19 Dec 2026: "Only the limited scenarios are there and they are encrypted"): the full build with
# only the scenarios of tools/alpha/<wave>.txt, locked by tools/alpha/lock.py (keys: ALPHA_KEYS_FILE, private), no source
ALPHA=""; DAYS=""; [ "$2" = "--alpha-days" ] && { DAYS=1; set -- "$1" --alpha; }   # the 12 days of Christmas: no scenario in the module (tools/alpha/days.py)
[ "$2" = "--alpha" ] && { ALPHA=1; ALPHA_WAVES=${ALPHA_WAVES:-w0}; ALPHA_KEYS_FILE=${ALPHA_KEYS_FILE:-$HOME/.config/ccue/alpha-keys.json}; [ -f "$ALPHA_KEYS_FILE" ] || { echo "no alpha keys at $ALPHA_KEYS_FILE (set ALPHA_KEYS_FILE)"; exit 1; }; }
OUT=CCNapoleonicsUltimate.vmod; [ -n "$GUEST" ] && OUT=CCNapoleonicsUltimate-Guest.vmod; [ -n "$PUB" ] && OUT=CCNapoleonicsUltimate-Public.vmod; [ -n "$ALPHA" ] && OUT=CCNapoleonicsUltimate-Alpha.vmod
# the public build "for v4 players" or "for v5 players" (Mark, 23 Nov 2026: "downloaded and catalogued as such but ...
# execute as a module of one unified name"): --public --style V4|V5. The same module (name, room, saves) with the first
# opening's style question answered (ccnue/style-preset.txt); the library lists it by its own name, as the Guest
PRESET=""; [ "$3" = "--style" ] && PRESET=$(echo "$4" | tr a-z A-Z)
if [ -n "$PRESET" ]; then
  case "$PRESET" in V4|V5) ;; *) echo "--style takes V4 or V5"; exit 1;; esac
  [ -n "$PUB" ] || { echo "--style is for the public build (--public --style V4|V5)"; exit 1; }
  OUT=CCNapoleonicsUltimate-$(echo $PRESET | tr A-Z a-z).vmod
fi
# the Module's About image (buildFile aboutImage): drawn here from the base box cover when art/ has none, so no build
# needs a manual step (Mark, 22 Nov 2026)
[ -f "$ROOT/art/ue_tile.png" ] || python3 "$ROOT/tools/build_ue_tile.py" "$ROOT/art/box_base.jpg" "$ROOT/art/ue_tile.png" || { echo "art/ue_tile.png missing and could not be drawn from art/box_base.jpg (the buildFile names it as the About image)"; exit 1; }
# the official "May Ignore" mark (Mark, 1 Dec 2026), cut from the French Army Reference Card page that build_aids.py wrote
[ -f "$ROOT/art/ui_ignore_flag.png" ] || python3 "$ROOT/tools/make_ignore_flag.py" "$ROOT/art/aid_FRENCH-1.png" "$ROOT/art" || { echo "art/ui_ignore_flag.png missing: run tools/make_ignore_flag.py art/aid_FRENCH-1.png art"; exit 1; }
# the films' opening music and ending sound, played on the CC0 VSCO-2 CE samples by tools/make_film_music.py (Mark, 2 Dec 2026)
[ -z "$DAYS" ] || [ -f "$ROOT/art/alpha12_bust.jpg" ] || { echo "art/alpha12_*.png missing: run tools/make_alpha12_art.py <iCloud CCUE/CCN/src/12days-art/build> art"; exit 1; }
[ -f "$ROOT/art/crule_grumblers-1.jpg" ] || { echo "art/crule_*.jpg missing: run tools/make_community_rules.py <iCloud CCUE/CCN/src/community-rules> art"; exit 1; }
[ -f "$ROOT/art/marker_paper.png" ] || { echo "art/marker_paper.png missing: run tools/make_paper_marker.py \"<v4.2 images>/mother russia full.png\" art (also iCloud CCUE/CCN/src/paper-strength-art)"; exit 1; }
[ -f "$ROOT/art/sqtrack_slot_6.png" ] || { echo "art/sqtrack_slot_*.png missing: run tools/make_square_track.py <CCN_Rulebook_6th-Printing.pdf> art"; exit 1; }
[ -f "$ROOT/art/film_end.wav" ] || { echo "art/film_*.wav missing: run tools/make_film_music.py <VSCO-2-CE samples> art (the CC0 library: github.com/sgossner/VSCO-2-CE)"; exit 1; }
rm -rf $ROOT/build/mod $ROOT/build/vmod && mkdir -p $ROOT/build/mod $ROOT/build/vmod/images
sed -i "s/public static final String VERSION = \"[^\"]*\"/public static final String VERSION = \"$VER\"/" $ROOT/vassal/src/ccnue/vassal/CCNUEModule.java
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
mkdir -p $ROOT/build/mod/ccnue/i18n && cp $ROOT/engine/src/ccnue/i18n/*.properties $ROOT/build/mod/ccnue/i18n/
# no rules pages: GMT's rule books are linked, never carried (GMT's Fan Creation Policy; Mark, 12 Dec 2026)
rm -rf $ROOT/build/mod/ccnue/rules
mkdir -p $ROOT/build/mod/ccnue/scenarios && cp $ROOT/engine/src/ccnue/scenarios/*.txt $ROOT/engine/src/ccnue/scenarios/*.tsv $ROOT/build/mod/ccnue/scenarios/
cp $ROOT/engine/src/ccnue/scenarios/*.tournament.json $ROOT/build/mod/ccnue/scenarios/ 2>/dev/null || true   # tournament schedules (core ccue.tournament), full builds
mkdir -p $ROOT/build/mod/ccnue/plans && cp $ROOT/engine/src/ccnue/plans/*.plan $ROOT/build/mod/ccnue/plans/   # battle plans for the Stronger (bot thread, 15 Nov 2026)
mkdir -p $ROOT/build/mod/ccnue/lessons && cp $ROOT/engine/src/ccnue/lessons/*.txt $ROOT/build/mod/ccnue/lessons/   # the tutorial's lessons
mkdir -p $ROOT/build/mod/ccnue/ai && cp $ROOT/engine/src/ccnue/ai/*.txt $ROOT/build/mod/ccnue/ai/   # paste mode for outside AIs: the primer (#391)
# every compiled package: the module's own (ccnue) and core's (ccue, since core v0.2.0's engine split). 0.1.72 left ccue
# out and could not start (Mark, 6 Nov 2026), so the list is taken from what was compiled, and checked below
PKGS=$(cd $ROOT/build/mod && ls -d */ | tr -d /)
for p in $PKGS; do cp -r $ROOT/build/mod/$p $ROOT/build/vmod/; done
# the Guest: what it leaves out (the set-up code, the library, the computer players and their plans); core's seat
# interfaces (Bot, Coaching, Rules) stay so the seat code links
GUEST_GONE='^ccnue/vassal/Setup[.$]|^ccnue/scenarios/|^ccnue/plans/|^ccnue/engine/(HeuristicBot|LookaheadBot|TurnPlanner|Ismcts|LearnedScore|RandomPlayer|SeatBots|BattlePlan|EvalFeatures)[.$]|^ccue/ai/(Lookahead|Fit|Features|Match|Cases|Record|Candidate|Guard|Search|TrainingData|AiReply|RulesSoak)[.$]|^src/|^art/box_|^art/cdg_rules_'
if [ -n "$GUEST" ]; then
  rm -rf $ROOT/build/vmod/ccnue/scenarios $ROOT/build/vmod/ccnue/plans $ROOT/build/vmod/ccnue/vassal/Setup*.class
  for c in HeuristicBot LookaheadBot TurnPlanner Ismcts LearnedScore RandomPlayer SeatBots BattlePlan EvalFeatures; do rm -f $ROOT/build/vmod/ccnue/engine/$c.class $ROOT/build/vmod/ccnue/engine/$c\$*.class; done
  for c in Lookahead Fit Features Match Cases Record Candidate Guard Search TrainingData AiReply RulesSoak; do rm -f $ROOT/build/vmod/ccue/ai/$c.class $ROOT/build/vmod/ccue/ai/$c\$*.class; done
fi
# tournaments stay out of the alpha (Mark, 30 Dec 2026: "Keep them out of the alpha"); the module never starts them there either
[ -z "$ALPHA" ] || rm -f $ROOT/build/vmod/ccnue/scenarios/tournaments.txt $ROOT/build/vmod/ccnue/scenarios/*.tournament.json
if [ -n "$DAYS" ]; then rm -rf $ROOT/build/alpha-days; python3 $ROOT/tools/alpha/days.py $ROOT/build/vmod "$ALPHA_KEYS_FILE" "$ROOT/build/mod:$V/*" $ROOT/tools/alpha/days.txt $ROOT/build/alpha-days || exit 1
elif [ -n "$ALPHA" ]; then python3 $ROOT/tools/alpha/lock.py $ROOT/build/vmod "$ALPHA_KEYS_FILE" "$ROOT/build/mod:$V/*" $ALPHA_WAVES; fi
# the public build: what it leaves out (the computer players, their plans, the figures and the computer players' avatars, the source)
PUB_GONE='^ccnue/plans/|^ccnue/engine/(HeuristicBot|LookaheadBot|TurnPlanner|Ismcts|LearnedScore|RandomPlayer|SeatBots|BattlePlan|EvalFeatures)[.$]|^ccue/ai/(Lookahead|Fit|Features|Match|Cases|Record|Candidate|Guard|Search|TrainingData|AiReply|RulesSoak)[.$]|^src/|^art/fig_|^art/avatar_|^art/cdg_rules_'
if [ -n "$PUB" ]; then
  rm -rf $ROOT/build/vmod/ccnue/plans
  for c in HeuristicBot LookaheadBot TurnPlanner Ismcts LearnedScore RandomPlayer SeatBots BattlePlan EvalFeatures; do rm -f $ROOT/build/vmod/ccnue/engine/$c.class $ROOT/build/vmod/ccnue/engine/$c\$*.class; done
  for c in Lookahead Fit Features Match Cases Record Candidate Guard Search TrainingData AiReply RulesSoak; do rm -f $ROOT/build/vmod/ccue/ai/$c.class $ROOT/build/vmod/ccue/ai/$c\$*.class; done
fi
# the art in art/ and the sounds in sounds/, not images/ (core standards, "Art outside images/"; Mark, 25 Nov 2026):
# Vassal slices every picture in images/ into tiles on a new version's first opening, and none of ours is drawn from
# them. images/ keeps only what Vassal itself shows: the About picture and the module's icon (buildFile aboutImage)
rm -rf $ROOT/build/vmod/images $ROOT/build/vmod/art $ROOT/build/vmod/sounds; mkdir -p $ROOT/build/vmod/images $ROOT/build/vmod/art $ROOT/build/vmod/sounds
cp $ROOT/art/* $ROOT/build/vmod/art/
cp $ROOT/art_extra/* $ROOT/build/vmod/art/ 2>/dev/null || true
for x in wav mp3 ogg; do mv $ROOT/build/vmod/art/*.$x $ROOT/build/vmod/sounds/ 2>/dev/null || true; done
[ -n "$PUB" ] && rm -f $ROOT/build/vmod/art/fig_* $ROOT/build/vmod/art/avatar_*
[ -z "$DAYS" ] && rm -f $ROOT/build/vmod/art/alpha12_*   # the 12 Days banner ships only in the days alpha
# the designer's Short Supply faces are withdrawn for now (Mark, 23 Dec 2026: "not in the public domain";
# ccnue.engine.Game.WITHDRAWN_FACES): their pictures stay out of the module (their wording: tools/i18n/write_props.py)
[ "${DESIGNER_SHORT_SUPPLY:-0}" = 1 ] || rm -f $ROOT/build/vmod/art/card_SHORT_SUPPLY_updated.* $ROOT/build/vmod/art/tac_SHORT_SUPPLY.* $ROOT/build/vmod/art/tac_SHORT_SUPPLY_blank.*
[ -n "$GUEST" ] && rm -f $ROOT/build/vmod/art/box_*   # no box covers in the Guest (data only: GmtBoxes stays)
# no GMT rule book, playbook or CDG Solo System PDF in any build (GMT's Fan Creation Policy; Mark, 12 Dec 2026): Help ›
# Rules opens GMT's published copies
find $ROOT/build/vmod -iname '*.pdf' -print -delete | sed 's|^|left out: |'
python3 $ROOT/tools/about_version.py $ROOT/art/about.png $ROOT/build/vmod/images/about.png $VER   # the About screen shows this version (Mark, 5 Nov 2026)
rm -f $ROOT/build/vmod/art/about.png; mv $ROOT/build/vmod/art/ue_tile.png $ROOT/build/vmod/images/
python3 -c "import mozjpeg_lossless_optimization, oxipng" 2>/dev/null || pip install -q --break-system-packages mozjpeg-lossless-optimization pyoxipng
python3 $ROOT/tools/images/lossless.py $ROOT/build/vmod/images && python3 $ROOT/tools/images/lossless.py $ROOT/build/vmod/art   # lossless only: every pixel checked identical (Mark, 4 Nov 2026: no quality loss without his review)
sed "s/@VERSION@/$VER/" $ROOT/module/buildFile.xml > $ROOT/build/vmod/buildFile.xml
sed "s/@VERSION@/$VER/; s/@DATE@/$(date +%s)000/" $ROOT/module/moduledata > $ROOT/build/vmod/moduledata
if [ -n "$GUEST" ]; then
  # the library lists it by its own name (core standards, "The Guest Module"): a localized <name> per VASSAL language;
  # the plain <name> and the buildFile's name stay the full module's, so saves, logs and rooms match
  sed -i.bak "s|<description>[^<]*</description>|<description>Taking Napoleonics fun to another level! (Guest)</description>|" $ROOT/build/vmod/moduledata && rm -f $ROOT/build/vmod/moduledata.bak
  GN=""; for L in en da de es fr it ja ko nl pl zh; do GN="$GN  <name lang=\"$L\">Commands \&amp; Colors: Napoleonics - Ultimate Edition for Vassal (Guest)</name>\n"; done
  sed -i "s|^\(  <name>[^<]*</name>\)\$|\1\n${GN%\\n}|" $ROOT/build/vmod/moduledata
  SRC=""   # no source in the Guest
elif [ -n "$PUB" ]; then
  SRC=""   # no source in the public build (it holds the computer players)
  if [ -n "$PRESET" ]; then
    echo "$PRESET" > $ROOT/build/vmod/ccnue/style-preset.txt
    LBL="Commands \&amp; Colors: Napoleonics - Ultimate Edition for Vassal, for ${PRESET/V/v} players"
    sed -i.bak "s|<description>[^<]*</description>|<description>Taking Napoleonics fun to another level! Set up for ${PRESET/V/v} players</description>|" $ROOT/build/vmod/moduledata && rm -f $ROOT/build/vmod/moduledata.bak
    GN=""; for L in en da de es fr it ja ko nl pl zh; do GN="$GN  <name lang=\"$L\">$LBL</name>\n"; done
    sed -i "s|^\(  <name>[^<]*</name>\)\$|\1\n${GN%\\n}|" $ROOT/build/vmod/moduledata
  fi
elif [ -n "$ALPHA" ]; then
  SRC=""   # no source in the alpha (the code is public on GitHub; the module stays small)
  # Mark, 20 Dec 2026: "The module name should have (alpha) and description needs to be 12 Days of Christmas Testing".
  # As the Guest: a localized <name> per Vassal language; the plain <name> stays the full module's, so saves, logs and rooms match
  # Mark, 20 Dec 2026 (later): "description - 12 Days of Christmas Napoleonics fun!"
  DESC="Taking Napoleonics fun to another level! (alpha)"; [ -n "$DAYS" ] && DESC="12 Days of Christmas Napoleonics fun!"
  sed -i.bak "s|<description>[^<]*</description>|<description>$DESC</description>|" $ROOT/build/vmod/moduledata && rm -f $ROOT/build/vmod/moduledata.bak
  GN=""; for L in en da de es fr it ja ko nl pl zh; do GN="$GN  <name lang=\"$L\">Commands \&amp; Colors: Napoleonics - Ultimate Edition for Vassal (alpha)</name>\n"; done
  sed -i "s|^\(  <name>[^<]*</name>\)\$|\1\n${GN%\\n}|" $ROOT/build/vmod/moduledata
else
  mkdir -p $ROOT/build/vmod/src && (cd $ROOT && tar cf - --exclude=engine/src/ccnue/rules engine/src core vassal/src engine/test module harness $(ls tools/*.py tools/*.sh tools/i18n/*.py tools/scen/*.py tools/rules/*.py 2>/dev/null)) | (cd $ROOT/build/vmod/src && tar xf -)   # the code only (never the GMT rules pages get-scenarios.sh puts in engine/src/ccnue/rules: GMT Fan Creation Policy) (the tools' data stays in the repository)
  SRC=src
fi
rm -f $ROOT/build/$OUT
# the full licence texts travel with every copy of the module (LICENSE-FAN-MODULE.md, section 1.4; Mark, 12 Dec 2026)
(cd $ROOT/build/vmod && cp $ROOT/module/CHANGELOG.txt $ROOT/module/CREDITS.txt $ROOT/module/SOUND_CREDITS.txt $ROOT/module/LICENSE.txt $ROOT/LICENSE-FAN-MODULE.md $ROOT/LICENSE-LGPL-2.1.txt . && zip -qr -X ../$OUT buildFile.xml moduledata images art sounds $PKGS $SRC CHANGELOG.txt CREDITS.txt SOUND_CREDITS.txt LICENSE.txt LICENSE-FAN-MODULE.md LICENSE-LGPL-2.1.txt)
# every class compiled must be in the module (a missing one stops the module loading in VASSAL); the Guest's left-out ones excepted
MISSING=$(comm -23 <(cd $ROOT/build/mod && find . -name '*.class' | sed 's|^\./||' | sort) <(unzip -Z1 $ROOT/build/$OUT | grep '\.class$' | sort) | { if [ -n "$GUEST" ]; then grep -Ev "$GUEST_GONE" || true; elif [ -n "$PUB" ]; then grep -Ev "$PUB_GONE" || true; else cat; fi; } | head -5)
if [ -n "$MISSING" ]; then echo "PACKAGE INCOMPLETE: classes missing from the .vmod:"; echo "$MISSING"; exit 1; fi
ls -la $ROOT/build/$OUT
# load it as a player would (VASSAL's own class loader, nothing else on the classpath): the edition must be the one
# built, and its start page and About must open (core standards, "A Guest removes data, not classes")
if command -v xvfb-run >/dev/null 2>&1; then
  mkdir -p $ROOT/build/loadcheck && javac -nowarn -cp "$V/*" -d $ROOT/build/loadcheck $ROOT/harness/LoadCheck.java 2>&1 | grep -v "Picked up" || true
  LH=$(mktemp -d); LC=$(cd /tmp && HOME=$LH timeout 300 xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=$LH -Dccnue.style=NEW -cp "$ROOT/build/loadcheck:$V/*" LoadCheck $ROOT/build/$OUT $LH/shot.png 2>&1 | grep LOADCHECK)
  echo "$LC"
  WANT="GUEST false"; [ -n "$GUEST" ] && WANT="GUEST true"
  PWANT="PUBLIC false"; [ -n "$PUB" ] && PWANT="PUBLIC true"
  echo "$LC" | grep -q "$WANT" && { [ -n "$GUEST" ] || echo "$LC" | grep -q "$PWANT"; } || { echo "WRONG EDITION UNDER VASSAL'S LOADER, build refused"; rm -f $ROOT/build/$OUT; exit 1; }
  echo "$LC" | grep -q "LOADCHECK PAGES OK" || { echo "THE START PAGE OR ABOUT FAILED UNDER VASSAL'S LOADER, build refused"; rm -f $ROOT/build/$OUT; exit 1; }
  ERR=$(find $LH -name 'errorLog*' -exec grep -h " ERROR " {} + 2>/dev/null | head -3)
  [ -z "$ERR" ] || { echo "ERRORS IN VASSAL'S LOG, build refused:"; echo "$ERR"; rm -f $ROOT/build/$OUT; exit 1; }
  rm -rf "$LH"
  # the board never runs ahead of the game (core standard, cause before effect, 14 Dec 2026): random games through every
  # intake (the module's step queue: bursts, a log, the computer player, clicks), dice on the battlefield, real time
  if [ -z "$GUEST$PUB$ALPHA" ] && [ "${SKIP_VISUAL_SYNC:-}" != 1 ]; then
    VS=$(mktemp -d); javac -nowarn -cp "$ROOT/build/mod:$V/*" -d $VS $ROOT/harness/VisualSyncCheck.java 2>&1 | grep -v "Picked up" || true
    VSR=$(cd $ROOT && timeout 900 xvfb-run -a java -Dccnue.art=art -cp "$VS:$ROOT/build/mod:$V/*" ccnue.ui.VisualSyncCheck 20 2>&1 | grep -E "^(INTAKES|VISUAL SYNC|FAIL)")
    echo "$VSR"; rm -rf "$VS"
    echo "$VSR" | grep -q "VISUAL SYNC OK" || { echo "THE BOARD RAN AHEAD OF THE GAME (harness/VisualSyncCheck), build refused"; rm -f $ROOT/build/$OUT; exit 1; }
  elif [ -z "$GUEST$PUB$ALPHA" ]; then echo "VISUAL SYNC CHECK SKIPPED (SKIP_VISUAL_SYNC=1): say so in the PR"; fi
fi
if [ -n "$PUB" ]; then   # the public build: no computer player, no figures, no source
  BAD=$(unzip -Z1 $ROOT/build/$OUT | grep -E "$PUB_GONE" || true)
  [ -z "$BAD" ] || { echo "COMPUTER PLAYER, FIGURES OR SOURCE IN THE PUBLIC BUILD, build refused:"; echo "$BAD" | head; rm -f $ROOT/build/$OUT; exit 1; }
  echo "Public build: no computer players, no figures, no source: OK"
  exit 0
fi
if [ -n "$ALPHA" ]; then   # the alpha: only its scenarios, every one locked; no source
  BAD=$(unzip -Z1 $ROOT/build/$OUT | grep -E '^src/|^ccnue/scenarios/.*\.txt$|\.tournament\.json$' | grep -vE '^ccnue/scenarios/index\.txt$' || true)
  [ -z "$BAD" ] || { echo "AN UNLOCKED SCENARIO OR SOURCE IN THE ALPHA, build refused:"; echo "$BAD" | head; rm -f $ROOT/build/$OUT; exit 1; }
  if [ -n "$DAYS" ]; then echo "Alpha days build: no scenario in the module, no source: OK; $(ls $ROOT/build/alpha-days/*.enc | wc -l) locked files for R2 in build/alpha-days (upload.sh, ALPHA-days.json)"
  else echo "Alpha build: $(unzip -Z1 $ROOT/build/$OUT | grep -c '^ccnue/scenarios/.*\.enc$') locked scenario files, nothing unlocked, no source: OK"; fi
  exit 0
fi
if [ -n "$GUEST" ]; then   # the Guest can set up nothing: no set-up class, no library, no computer player, no source
  BAD=$(unzip -Z1 $ROOT/build/$OUT | grep -E "$GUEST_GONE" || true)
  [ -z "$BAD" ] || { echo "SET-UP CODE, LIBRARY, COMPUTER PLAYER, BOX COVERS OR SOURCE IN THE GUEST MODULE, build refused:"; echo "$BAD" | head; rm -f $ROOT/build/$OUT; exit 1; }
  echo "Guest Module: no set-up code, no library, no computer players, no box covers, no source: OK"
  exit 0
fi
# full source backup: the git history (commit before packaging), kept beside the module in iCloud Drive CCUE/CCN/src (core v0.7.0)
(cd $ROOT && git bundle create -q $ROOT/build/ccnue-src.bundle --all) && ls -la $ROOT/build/ccnue-src.bundle
# the release guide (cc-ue-core docs/release-guide.md; Mark, 24 Nov 2026): the module description and reuse guide,
# build/<Module>-Guide.md, written from the source and the module just built; delivered beside the .vmod
python3 -I "$ROOT/tools/release_guide.py" "$VER"
