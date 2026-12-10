# Commands & Colors: Napoleonics - Ultimate Edition (was CCN UE) — handover (2 Nov 2026, build 6.0.0a22)

## Version numbers
- 0.0.x for builds; 0.x.0 for each major feature (the GMT / Tactician deck will be 0.1.0); 1.0.0 = first production release.
- The Module's About image (Mark, 22 Nov 2026): `aboutImage="ue_tile.png"` on the GameModule element (VASSAL 3.8.3+: the macOS Dock icon, VASSAL's own About and the setup wizard's sidebar). Made by `tools/build_ue_tile.py art/box_base.jpg art/ue_tile.png`: square, the base cover's title and art framed on navy, a large "UE" lower left, the lower right plain for VASSAL's Dock badge. No legacy About Screen is added (on VASSAL 3.8.0–3.8.2 it would add a second About beside the module's own). The About page keeps `about.png`.
- `tools/build_about.py art_src/boxes art/about.png <version>` puts the version on the About screen: rebuild it when the version changes.

## What exists
- **Build 6.0.0a20**: `Dropbox/CCN/CCNapoleonics6alpha.vmod` (20 MB), built against VASSAL 3.8.0 for Java 11. `CHANGELOG.txt`, `CREDITS.txt` and `SOUND_CREDITS.txt` are inside the vmod.
- **Source**: inside the vmod under `src/`, with local git history in the workspace. The private GitHub repo `RiverWanderer-Vassal/ccnapoleonics6` is not created yet: Mark creates it empty, then Claude pushes `main`.
- **Scope**:
  - 15 Standard scenarios: Core B001–B003, Spanish S101–S103, Russian R201–R203, Austrian A301–A303, Prussian P401–P403. All national rules are enforced.
  - EPIC Austerlitz (EPIC01) as a preview, played with the standard one-card turn.
- **Enforcement**: hard. An umpire override covers anything else; it is logged and agreed by a connected opponent.

## Architecture
- **Engine** (`engine/src/ccnue/engine`, pure Java): a game is the scenario text plus a list of actions with the dice and draws recorded. Saves, logs, PBEM, network play and undo all replay that record.
- **Messages**: language-free `Msg(key, args)`, rendered per client (`Text`). The bundles are generated from `tools/i18n/<lang>.json` with `write_props.py`, and `check.py <lang>` validates them.
- **UI** (`vassal/src/ccnue/ui`, Swing). Board geometry is per board type (`BoardCanvas.Geo`: STANDARD 13 × 9 and EPIC 20 × 11).
- **Scenario text keys**:
  - Basic: code, collection, campaign, designer, official, name, date, `board: C R`, `side: SIDE Name NATION cards=N [first] commander=X`, banners, terrain, label, unit (`blocks=N`, `conscript`), leader, rule.
  - Objectives: `objective: TOP|BOTTOM|BOTH temporary|permanent [each|group|majority|clear|eachclear] [hidden] [need=N] [worth=K] [all=K] [start=SIDE] hexes…`, and `objectivesatstart: yes`.
  - Tactician cards at start (GMT deck): `tactician: SIDE N` (from the v5 / EPIC v4 Scenario Options, `setupTacAllies` / `setupTacFrench`).
  - National rules: `exit: SIDE [flank=F] per=N after=K`, `ironwill: SIDE N`, `guerrilla: SIDE start pool`, `motherrussia: SIDE [faces]`, `battalionmass: SIDE`.
  - Terrain details: `fieldworks: c,r DIRS`, `fords: stop|free`, `streams: free`, `rivertile: c,r tile rot`.
  - Other: `unitrule: swiss SIDE N`.
- **Terrain tiles that play as others** (`Terrain.rules()`): Walled Farm plays as Church, Walled Garden as Forest (and ignores 1 flag), Lake as River. Use `Board.terrain()` for rules and `Board.tile()` for names and pictures.

## a16–a20 summary
- **Scenarios and armies**:
  - 15 scenarios converted from the v5 setups (`tools/scen/v5_to_v6.py`; pass `epic` as the 5th argument for the EPIC board).
  - Units for Spanish, Russian, Austrian and Prussian armies from the 2026 ARCs (`tools/scen/arc2026.json`).
  - National rules, and the unofficial Late War and Suvorov variants with their player aids.
- **Interface**:
  - Scenario browser grouping by box, campaign, year, armies, official or designer.
  - Battle notes as a button and as the first Player Aids tab.
  - Mini aids on hover for units and terrain.
  - Hands beside the commanders; solo options for showing hands and a random First Strike.
- **Board and effects**:
  - Objective banners in hex corners.
  - Animated moves, and lost blocks that topple and fade.
  - Movement sounds from CC0 recordings.
- **Fixes**: Force March (Light infantry may move 2 and fire), Grand Battery partner selection.

## EPIC: next step (Grand Battles rulebook 2025, §4 "EPIC with 2 Players")
- **Each turn**: one card from the hand plus one card from the Courier Rack.
  - The rack starts with 5 face-up cards and is refilled to 5 when only 2 remain, after the end-of-turn draws.
  - Two Section cards must be for different sections. The exception applies when every card is for one section.
  - Tactic cards order only in one chosen section.
  - Multi-section cards order as printed; with a Tactic card in the same section the counts add, and the Tactic card's special action applies only to the units it ordered.
- **Corps Command Stars** (Scout, Elan, Leadership, Take Command): up to 3 extra March Moves in the card's section.
  - A March Move unit is not adjacent to the enemy, moves its normal allowance without ending adjacent to the enemy, and does not battle.
  - If the stars are not used, the player draws a Tactician card.
- **Squares**: a side may have one fewer unit in square than its starting cards. Counters 5 and 6 are used.
- **Decks**: needs the GM&T Command deck (green) and Tactician deck (red). These overlap the open "deck choice" item.
- **Engine work**: track which card ordered each piece (today a single `effective` card), add two-card Orders capacity, and add a rack decision.

## Mark's rule options (2 Nov, evening) — to implement
- **Grand Battery and Garrison:** always on with the GMT/Tactician deck and in EPIC/Grand Battles (Grand Battery is forced in EPIC from a22; Garrison is not built yet).
- **Grand Battles edition (1st/2nd):**
  - French Conscripts retreat 1 or 2 hexes (EPIC 2nd edition).
  - Squares may form from March Moves: 2nd edition default on, can be switched off.
- **Scenario-level options**, shown in the browser per scenario:
  - Waterloo (standard): British impetuous cavalry, off by default.
  - British Allied Line retreat: 1 hex (Grand Battle) or 2 (standard).
- **Iconic Commanders:** an option, off in standard scenarios where the iconic CiC commands. Rules, from the Special rules aid:
  - Napoleon: +1 card then discard 1 at the start; with Scout, keep both drawn and discard 1 from hand.
  - Wellington: redeploy up to 4 hexes before the battle.
  - Blücher: spend Iron Will to take a block from a unit forced to retreat.
  - Archduke Charles/John: 3 Hungarian Line Infantry (5 blocks, +1 die).
  - Kutuzov: +1 Mother Russia die.
- **Decks for EPIC (and later Grand Battles):** the green GMT Command deck plus the Tactician deck, not the base (blue) deck. Mark: 95-card deck. Card scans: `CCN HQ/CCC_COMMAND_DECK_jpegs` and `CCM_Tactician_Deck_JPEGs`. EPIC01 currently plays with the base deck.
- **Grand Battles:** 2-player and 4-player options.
- **Multiplayer EPIC/GB section rules** (with Corps Commanders): Mother Russia dice and Guerrilla counters are divided by section. They don't apply to the two-player game built so far.

## Screen layout (a33): 13-inch laptop is the benchmark
- At 1440 × 810 (13" MacBook less menu bar and VASSAL toolbars), standard boards are limited by height and EPIC boards by width.
- One strip for both sides (`StatusBar`, H = 50); the side deciding gets 62% in full, the other 38% compact. Fixed positions: the board never moves.
- Board side bands `BAND` = 32. Right column `EAST_W` = 232: card table (H = 206) + log + 2×2 buttons (Undo, Player Aids, Battle notes, More…).
- Tactician cards (to build): the card table's second pile row (`deckR(1)`/`discR(1)`) is reserved for the Tactician deck and discard; the hand column shows Tactician cards below the Command hand, like the Courier Rack.
- EPIC in play: the second card overlaps the first (hover magnifies each).

## AI opponent
See `claude/ccn-v6-ai-opponent-design.md`. The proposal is a heuristic Level 1 bot first, then sampled one-turn look-ahead, with `Game.copy()` as the first job.

## Still open
1. Counter-attack copying First Strike or Counter-attack orders nothing.
2. Leader retreat takes the route with the fewest Leader Escape rolls.
3. Fire and Hold "not adjacent" is checked when orders are given.
4. Event text locations use the French player's sections for both sides.
5. A Leader attached to a square cannot yet detach in the turn the unit leaves square.
6. PBEM: how to handle the defender's mid-turn choices (awaiting Mark).
7. Square markers for non-French armies use the red set.
8. Small figure-art leftovers: rus GFA/GHA strips (the bugle/grenade symbols were removed in a32).
9. pl: whether to change "Prusy" to "Królestwo Prus" (existing values were left unchanged).

## Next (Mark's list)
1. EPIC card play (above), then more EPIC scenarios (v4 setups EP602…; `CCN Epic01-12.pdf` scans in Expansion 7 folder).
2. Garrison option; deck choice base / 75 / 90 with Tactician cards.
3. AI opponent.
4. Pilot web app; Grand Battles multiplayer; results database.

## Tests
- `EngineTest`: 344 pass. `ScriptedRules`: 63 pass.
- ScenSmoke: all 16 scenarios × 25 random games finish, and every replay is identical.
- `harness/V6Harness` in real VASSAL 3.8.0 (`-Dscen=<name prefix>`) plays, saves and reloads identically (Rolica, Czarnowo, Bailén, Austerlitz).
- `check.py`: all 10 languages have 0 problems (910 keys).

## Build
- Art: `tools/build_art.py …`, then the sticker sources (below) and `tools/build_nations.py art_src/arc_art:arc26 art_src/arc:arc26 art_src/hq2:hq art_src/hq:arc <out>` (in that order, first wins per unit; every army's unit art, the base game's included), `tools/build_about.py art_src/boxes art/about.png alpha` (About screen; box covers from BGG, logotype cut from the Portuguese ARC + tables PDF page 2 at 300 dpi), and `tools/sounds_real.py`. `art/` is built locally and not stored in git (GMT art).
- Unit blocks (`mini_*.png`, 93): drawn by `tools/blocks.py` true to the rule book (faces 18/22/28 mm, 8 mm deep, cabinet projection at 30°, 5 px/mm); rebuild only them with `--minis-only` on both scripts: `python3 tools/build_art.py --minis-only <HQ vassal-V4> <Source Files> <out>` then `python3 tools/build_nations.py --minis-only art_src/arc_art:arc26 art_src/arc:arc26 art_src/hq2:hq art_src/hq:arc <out>`. The sticker is fitted inside the face less its 1 mm border keeping its own proportions (never stretched). BoardCanvas's `ART_*` constants describe the same layout. Block colours (Mark, 11 Nov 2026, Pantone Uncoated): the front face is `blocks.BASE` (French 288 U #364f81, British 199 U #dc4359, Spanish 109 U #f8cf46, Russian 347 U #3f9a5d, Prussian 411 U #6e605b; Portuguese and Austrian unchanged), the top and side derived from it (`derive`); `BoardCanvas.nationColor` holds the same values for markers, rings and the banner track, and `BoardCanvas.forText` darkens one under white text. The setup sheets (`SetupSheet`) and the Army Reference Card squares (`Blocks.fill`) keep GMT's printed colours.
- Sticker sources (Mark, 11 Nov 2026: the Light Infantry bugle blurred or missing): every unit's sticker comes from GMT's 2026 Army Reference Cards (300 dpi page scans, `CCN_2026_<Nation>_Army_Reference_Card.pdf` for all seven armies, about twice the HQ stickers' resolution, with the 2026 icons: bugle, grenade, helmet, horse head). Order, first wins per unit:
  1. `art_src/arc_art` (`tools/stitch_artillery.py art_src/arc art_src/arc_art --report art_src/arc_art/STITCH.tsv`): the artillery at full width (26 x 20 mm). The cards' Unit column prints artillery as a square: for the Russian, Austrian, Prussian, French GHA and British FA/RA it is the sticker's middle, kept and widened with the side strips of the same sticker printed on the range-chart block (registered by correlation, flat colours set to the square's own values, 10 px cross-fade); for the French FA/GFA/HA, British HA, Portuguese and Spanish FA the square is the whole sticker squeezed or redrawn (it does not match a middle), so the block face's whole sticker is used as it is (the French HA's face lacks the horse head: the square's icon is laid on it). Never stretched or cut.
  2. `art_src/arc` (`tools/arc_stickers.py <dir with the seven ARC PDFs> art_src/arc`): every other unit, cut on its frame from the page raster (pdfimages, no resampling); `SOURCES.tsv` gives page and box. Left out (`SKIP`): the French Leader (the card prints a different picture, enlarged and blurred), which keeps the v4 HQ sticker from `build_art.py`. The Russian Leader comes from the corrected Russian card Mark sent on 17 Nov 2026 (the earlier card cut him off at the horse's knees; page 2, box 125 2424 264 2607, 139 x 183): use that card in the ARC folder.
  3. `art_src/hq2:hq`, then `art_src/hq:arc`: the older HQ stickers and ARC crops, fallbacks only (no unit uses them now).
  Labels are at 6 px/mm (infantry 96, cavalry 120, artillery 156 x 120, Leaders 120 x 156), one resize, never up. Figures are cut at the source's resolution with the icon painted out first (`tools/sticker_icons.py`: the icons are matched by shape against templates taken from the ARC stickers and filled with the sky and sand colours), so no ring is left; `tools/strip_icons.py` is no longer run.
- Figure cut-outs (Mark, 11 Nov 2026: background left in the crook of an arm, a lower leg lost, cream trousers eaten): the 2026 card art is flat colour (sky 199 234 251, sands 229 228 197 and 218 214 173, one strip colour), so `cutouts.cutout_flat` keys the background by colour within 4 (cream and grey trousers come within 6-8 of the sand, so a wider tolerance eats them) and by the silhouette: background-coloured regions the figures enclose are removed (the crook of an arm, between legs), except small specks ringed by white or vivid colour (highlights on cream cloth, trim); the strip's colour counts only in the strip; grass strokes and tufts at the feet (darker shades of the sand) are taken off; feet, hooves and wheels standing over the strip are kept (a pixel there stays when it hangs from the figure above it; white lettering never). `tools/figure_qa.py art_src/arc art_src/arc_art [<previous art>]` checks every figure for leftover background pockets, lost feet or legs, holes, and shrinkage against the previous cut; `tools/figure_hints.txt` takes per-piece gap hints (none needed now). All sources are git-ignored (GMT art).
- `tools/package.sh <version>`.

## Packaging rules and source backup (Mark, 3 Nov 2026)
- Never compact or degrade anything that reaches the player without Mark's OK; treat any end-user impact as a red flag.
  Sounds are shipped at full quality. Images are no longer re-saved at packaging: Mark, 4 Nov 2026, "most definitely not ok with loss of quality without explicit review". Packaging now repacks them losslessly with tools/images/lossless.py (from cc-ue-core), which checks every pixel is identical and refuses otherwise. The earlier JPEG re-saving (tools/shrink_images.py, q80-85) is removed.
- The module bundles only the code (src/); the full source is backed up as a git bundle beside it in iCloud Drive `CCUE/CCN/src/` (never Dropbox: Mark, 16 Nov 2026):
  `CCUE/CCN/src/ccnue-src.bundle` (restore: `git clone ccnue-src.bundle ccnue`). Commit before packaging; package.sh makes the bundle.
  Generated art (art/) and the git-ignored GMT art are rebuilt from the sources in iCloud Drive `CCUE/CCN/src/` with tools/build_*.py.
