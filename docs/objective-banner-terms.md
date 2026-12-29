# Objective banners: the scenario's words or GMT's formal definitions (0.1.385, 0.1.386)

Mark, 14 Dec 2026: scenarios written before Expansion 5 (Generals, Marshals & Tacticians) often have objectives like
the formal Victory Banner objectives that expansion defined, but the formal rules do not apply to them by default.
Each scenario plays its objectives on its own terms; a scenario option, **GMT's formal Victory Banner definitions**
(`VB_FORMAL`), plays them under the formal definitions instead. Community scenarios likewise play their own words,
unless they name the official objective, when the official term applies. Scenarios with Sand Quarry tiles offer
**Sand Quarry as originally defined** (`SQ_ORIGINAL`).

Formal definitions used (Exp5 GM&T 2nd printing, "Victory Banner Explanations"; Exp7 Grand Battles rules):
- **Temporary Victory Banner Objective Hex**: gained the moment a unit occupies it, lost when it leaves. "(Turn Start)"
  objectives are only scored at the start of the side's turn.
- **Breakthrough Objective**: each ordered unit that exits from an enemy baseline hex gains a Permanent banner; the unit
  must start its turn on that baseline hex.
- **Time Pressure Objective**: after playing a Scout card, the player may take a Permanent banner and draw one
  Command card instead of two (no Corps Command stars); not allowed for the winning banner.

Sand Quarry: the 2026 chart (default) has infantry battling into the hex roll 1 die fewer in ranged combat only and
infantry battling out roll no fewer. The original rules (2012/2016 rule book) have infantry battling into it roll
1 die fewer in melee only and infantry battling out roll 1 die fewer in both. Cavalry, artillery and movement are the
same in both.

Almost every official objective before Expansion 5 already says "at the start of the turn" (the formal Turn Start
timing), so the formal option changes nothing there and those scenarios offer no option. 504 banner rules in the
library were read; the scenarios below are those where the words and the formal definition differ.

## Time pressure (Scout card banners)

| Scenario | The scenario's words (default) | Formal option |
|---|---|---|
| A318 Wagram (Gross-Enzersdorf), P407 Altenzaun, P420 Wavre | Every Scout card the defender plays gains a Permanent banner; the card is played as printed (2 cards drawn) | Take the banner and draw one card instead of two, not the winning banner |
| EPIC05 and GB05 Raab (after Expansion 5) | Time Pressure (Mark, 14 Dec 2026: a banner for a Scout card is Time Pressure): never the winning banner | (no option) |
| FG01 Alentejo (Community, unnamed) | Banner for a Scout card instead of the usual draw, the winning banner allowed | Not the winning banner |
| BH03 Landshut | One Scout banner per section | Time Pressure: any Scout card, not the winning banner |

## Breakthrough exits

| Scenario | Default | Formal option |
|---|---|---|
| A309, A313, A314, P406, P407, P412, P415, R210, R211 (official, before Expansion 5) | Any ordered unit exiting from the hexes the scenario gives gains its banner(s) | The unit must start its turn on the exit hex |
| AK01, BH07, MD09, MD10, MD12, MM16, GG05 (Community, unnamed) | As above | As above |
| EPIC10, GB08 Möckern (Mark, 14 Dec 2026: his directive applies) | Any ordered unit (not Cossacks) exiting from the French baseline | The unit must start its turn on the baseline |
| M510, M511, M515, M517 (Expansion 5, where the formal definitions began) | The formal rule: the unit must start its turn on the exit hex | (no option) |

Scenario banner counts are the same either way (e.g. M510/M511 a banner per two exits): the formal option changes
timing and the start-on-the-hex condition only.

## Hex objectives named "Temporary"/"Permanent" without "at the start of the turn"

Default now immediate (the formal definition, since the official name is used): EPIC09, EPIC10, GB08 and M510
(Expansion 5 and later); Community AK01, BH11, BH13 (battery), BH15, CK01, CS01, EA02, JH01, MD07, ML01, MM12,
MM14, MM18, PF08, PM03, TC01, WO01, YK02 (Aderklaa, Aspern/Essling). Games begun before 0.1.385 keep turn-start
scoring.

Immediate only with the formal option (the scenario's words describe the objective without naming the formal
term, or read as turn start): AC04 (three river sections), DM01 (bridges), HR01 (Puebla), R208 (Russian towns),
WO02 (Oporto), YK02 (Wagram, Breitenlee, Süssenbrunn).

### 29 Dec 2026 (`SCEN_1229`): Community battles without the option; Crossing the Douro

Mark, after playing Crossing the Douro (WO02): "Do it. Clarify the scenario note wording. Do not provide options".
- **No option in Community battles.** In new games the 14 Community battles above and in the lists before (AC04, AK01,
  BH03, BH07, DM01, FG01, GG05, HR01, MD09, MD10, MD12, MM16, WO02, YK02) no longer offer `VB_FORMAL`
  (`until SCEN_1229: scenoption: VB_FORMAL`): a Community battle plays its designer's words, and a formal definition
  only where those words name one. Their `since VB_FORMAL` lines stay for games begun with the option. The official
  battles written before Expansion 5 keep it.
- **WO02, the Town of Oporto.** Published 15 January 2012, when the only standard was the base game's: an objective is
  counted at the start of the owner's turn and kept only while occupied. Its one sentence ("The Town of Oporto is worth
  two Victory Banners") gives the two banners to the town as a whole, and the town is two adjacent town hexes, so it
  is scored as the base game scores Vimeiro's two town hexes: two banners while the British hold both at the start of
  their turn, lost at once if either is not occupied (`objective: TOP temporary group need=2 worth=2`). Before, only
  one of the two hexes was the objective, worth both banners. The note is reworded to say so.
- **The browser shows the rules in play.** The scenario browser read each battle with every `since` line, so an
  option's own rule, objective or terrain showed (details, Special rules tour, battle notes, map) while its box was
  not ticked. It now reads the battle as a game begun with the boxes as they stand would (`Scenario.copyFor`,
  `ScenarioBrowser.inPlayOptions`); `harness/OptionRulesShownCheck`.
- Writing nested conditional lines: put the option a new game may lack last
  (`since VB_FORMAL: until SCEN_1229: ...`, not the other way round), so the default reading still meets both names
  and `forOptions` knows them.

## Sand Quarry

AK01, B015, EA02, GG02, GG03, GX02, MB03, MD14, MD15: scenario option "Sand Quarry as originally defined".

## Special rules tour

Every objective is its own step: time pressure and exit rules are now "Objectives k of n" steps (exit steps light
the exit hexes or baseline), no longer folded into another rule's step (AK01, B006, MD12 and others).
