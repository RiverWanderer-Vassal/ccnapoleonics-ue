# Scenario special rules: what the module enforces (11 Nov 2026; seventh pass SCEN_1123B, 23 Nov 2026)

Mark, 11 Nov 2026: "Implement the rules for Davout's Line units. In general don't omit any special rules. For remaining
incomplete scenarios divide the list into Scenario to be completed (ie a solution is feasible) and scenarios - blocked
(infeasible) and scenario where a question needs to be answered by me."

**Sources, in order:** GMT's printed scenario (the scenario booklet and the expansion rule books); then the scenario's
battle-notes page on commandsandcolors.net (`tools/scen/ccnnet/pages/<CODE>.html`, numbered pages for GMT scenarios).
Where neither settles a rule it is a question for Mark. Hexes are named as `Board.coord()` names them (A9 is the top
left; lower-case letters are the short rows).

**How the list was made:** every `rule:` line marked "(Not enforced by the module.)" or "(The module ...)"; every
battle-notes special rule compared with the scenario's `rule:` lines (a script matched each bullet to its closest rule
line; the 96 weakest matches were read by hand); and the engine gaps found on the way.

**Classes:**
- **Done**: enforced in this PR (option `SCEN_1113`; games begun before it replay as they were).
- **(a) to be completed**: a solution is feasible in this engine.
- **(b) blocked**: infeasible, with the reason.
- **(c) question for Mark**: the sources do not settle the rule (the note is the question).

Plays are the commandsandcolors.net game count (catalogue.tsv); within each class the most-played scenarios come first.

## Counts

| Class | Rows below |
|---|---|
| Done in the first PR (#242, SCEN_1113) | 13 (15 rules in 9 scenarios, and an exit bug in 4 more) |
| Done in the second PR (SCEN_1114) | 15 rows (17 scenarios, and the Counter-attack answer) |
| Done in the third PR (SCEN_1115) | 6 rows (8 scenarios) |
| Done in the fourth PR (SCEN_1116) | 10 scenarios |
| Done in the fifth PR (SCEN_1117) | 25 scenarios (and 3 more set-up fixes) |
| Done in the sixth PR (SCEN_1118) | 3 scenarios (TC01, MB04, PM01) |
| Done in the seventh pass (SCEN_1123B) | 30 scenarios |
| (a) to be completed | PS04's reinforcements and MM16's Gudin (both wait on a question) |
| (b) blocked | 0 |
| (c) question for Mark | 29 |

No rule was found infeasible: every (a) item can be built with the engine's existing pieces (scenario keys, a
procedure before or during a turn, a reserve of units that enters later, unit flags). The one limit worth stating is
for S116: a face-down choice is hidden as the hands are (the UI shows it only to its side and the log does not name it
until both have chosen), but both clients hold the game state, so a modified client could read it, as it could read a
hand. A cryptographic commit-and-reveal would close that, and it is the same work for the hands; it is not a rule gap.

## Done in the first PR (#242, SCEN_1113)

| Scenario | Rule | How |
|---|---|---|
| R216 Krasnoi (42 plays) | Davout's six Line units (the two-block LN at d6, E5, d4, E3, d2, D1) are the only units that exit, from the French baseline hex D1: a French banner when two have exited and one for each after. | `tag: Davout <hexes>` names the command; `exit: ... tag=Davout` lets only those units leave and counts only them. Before, any French infantry could exit there and counted. |
| R216 Krasnoi | The Russian player loses a Command card, selected at random, for each of Davout's Line units that exits. | `exitcard: TOP tag=Davout`: a random card from the Russian hand to the discards, logged. |
| R216 Krasnoi | The Russians gain one banner for every two of Davout's Line units eliminated. | `tagbanners: TOP tag=Davout per=2`; a Davout unit gives no banner of its own (the battle-notes discussion: "each 2 block French LI units are only worth half a banner each total - not in addition to the usual banners"). |
| S116 Vitoria (70 plays) | Each player simultaneously selects one Command card face down; the lower printed number of units moves first (a tie: the British); each must use his card on his first turn; Counter-Attack, Élan, First Strike, Leadership and Rally may not be selected; other Tactic cards order the maximum allowed. | `firstcard: exclude=...`. Before the first turn the British, then the French, choose a card (CHOOSE_CARD, shown to that side only; the log says only that a card was chosen); both are then revealed with their counts and the mover is set; each side's first PLAY_CARD offers only its card. Counts: see the question below. |
| R204 Mohrungen (75 plays) | The Flanking Force moves one hex along the French baseline from M1 toward Mohrungen (I1) for each Scout card played by either side and each Russian Leadership card; on Mohrungen the Russians gain three banners at once. It cannot be eliminated and is not stopped. | `flankforce: TOP path=13,9+...+9,9 banners=3 scout=BOTH leadership=TOP`. Drawn on the board as a Russian Leader block; logged at each step. A Counter-attack that becomes a Scout counts as a Scout (see the question). |
| MD20 Amstetten (32 plays) | The Russian Reinforcement Force moves from the Allies' left corner (M9) along their baseline toward Amstetten (I9) for each Scout or Leadership card played by either side; three Russian banners on Amstetten. | The same `flankforce:` key (`scout=BOTH leadership=BOTH`). |
| P412 Lübeck (47 plays) | The Prussians hold a Temporary Victory Banner as long as no French unit exits through the North Gate (E9 to I9); they start with it. | Objective kind `noexit` with `start=TOP opt=SCEN_1113`: held from the start, lost (and never regained) when a French unit leaves the battlefield. |
| P420 Wavre (55 plays) | The French gain a Temporary Victory Banner for each French unit on a bridge **or across the Dyle**. | A second objective over the 40 hexes on the Prussian side of the Dyle (the battlefield north of the river and bridge hexes, found by a flood fill from the Prussian baseline), `opt=SCEN_1113`. Before, the bridges only. |
| S115 Albuera (76 plays) | Stewart's Folly: when the French play a Cavalry Charge not negated by a Guerrilla counter, the British may not form square that turn, nor play a First Strike Command card. | `nosquare: TOP card=CAVALRY_CHARGE`: on such a French turn the British melee responses offer no square (Command card, Hasty Square or a Leader of Honor's) and no First Strike Command card. A negated card orders nothing, so no melee follows. |
| E601 Austerlitz (Sokolnitz & Telnitz) (61 plays) | The Allies gain a Temporary Victory Banner for each unit across the Goldbach, excluding Cossack units or units occupying buildings. | An `each` objective over the 24 hexes on the French side of the Goldbach (A3 to M1, less Sokolnitz and the castle), with the new `nocossack` flag, `opt=SCEN_1113`. |
| P406 Halle (Afternoon) (42), P412 Lübeck (47), A309 Rohr (74), AK01 Raab (6) | An exit over the enemy baseline from one of the marked hexes is worth one banner. | **Engine bug found**: each `exit: ... enemy hex=` line paid its own banner, so one exit paid as many banners as the scenario has exit hexes (5 in P412, 4 in P406 and AK01, 3 in A309). Now one banner per exit. |
| (all) | Objectives may carry `opt=OPTION`, so a scenario can add one without changing saved games. | Scenario and Game. |
| (tour) | A rule that names hexes lights them. | The special-rules tour lights Davout's units and their exit hex (R216 rules 1 to 3), the Flanking Force's path (R204, MD20), and the North Gate hexes with the P412 rule. |

## Done in the second PR (SCEN_1114, 12 Nov 2026)

Mark's standing rule (10 Nov 2026): "Setups are sometimes inaccurate - always check the battle notes (available on
commandsandcolors.net) and go off that". The questions where the module and the battle notes disagreed are settled
by the notes. A new scenario mechanism keeps saved games as they were: `since SCEN_1114: LINE` is read only in games
with the option, `until SCEN_1114: LINE` only in games without it (not for unit, leader, exit or tag lines).

| Scenario | Rule | How |
|---|---|---|
| R204 Mohrungen, MD20 Amstetten | Mark, 12 Nov 2026: "c./attack always does what the c/attacked card did - so yes for scout and flanking force." | Already so in SCEN_1113 (the marker moves on the card as it takes effect); now covered by a test. |
| BH04 Lützen | The four marked building hexes, worth 1 banner to the Allies if they occupy two; the Flossgraben fordable but closed to artillery; field works give no ignore-retreat bonus; optional: the French choose four Line Infantry units to be Conscripts. | A group objective (two of Klein Görschen C5, the windmill f4, Gross Görschen i4 and the walled farm c2); `waterrule: impassable=ARTILLERY`; `fieldworksnoflag:`; scenario option BH04_CONSCRIPTS with a pre-battle choice (`conscriptchoice:`). The battle-notes map outlines five hexes (also the church at K3); the notes say four buildings, so the church hex is left out (see the question below). |
| BH06, BH07 Bautzen | Mother Russia roll with 4 dice (BH06 also 3 Iron Will counters for Prussia). | `motherrussiabonus: TOP -1`; BH06 `ironwill: TOP 3`. |
| BH11 Dresden (Day 2) | One French banner per village beyond the second; the Allies hold a banner (from the start) while the French hold no village. | Group objectives need=3 and need=4; a `clear` objective held from the start. |
| E601 Austerlitz | Pre-battle Mother Russia roll, sabres and cavalry no effect; the Satschan Mere impassable. | `motherrussia: TOP INFANTRY ARTILLERY FLAG`; the Mere (M7) is the lake already. |
| GG01 Austerlitz | Pratzen Heights a Temporary Majority Group objective (1 banner) for either side. | `objective: BOTH temporary majority` over the 15 outlined hexes. |
| MD16 Hanau | Lamboi Bridge: a Temporary banner for the French. | It was already scored at turn start as the notes have it; the rule text is corrected. |
| P410, P411 Waren-Nossentin | Richard Borg's FAQ (15 Mar 2016): the open hexes behind the river tiles are part of the lakes, impassable. | Lake terrain on the five cut-off hexes of each map. |
| PM04 Lizaso | The streams have no effect. | The map has no stream hexes, so nothing to enforce; the rule text is added. |
| GG02 Waterloo (All in One) | The 3 marked buildings, 1 French Temporary banner each; the Prussian timeline (1 die each Allied turn, +1 without a Flag), Bülow's group at 10 and Zieten's at 12 in the green hexes, with Iron Will for Prussians only. | Objectives; the new `timeline:` and `arrival:` keys: a roll before the Allied card, then the units set up one by one on free marked hexes (a unit with no room is lost). |
| MD15 Waterloo (Alternate) | The Prussian timeline (2 dice, +1 per infantry symbol); at 8, 2 Line, 2 Reserve, 2 Light Cavalry and Blücher with 1 Iron Will, in the white hexes (adjacent hexes when they are full). "The marked hexes count as first hex of movement." | The same keys, `overflow` for the adjacent hexes; `firsthex` (ARR_FIRSTHEX, 0.1.276; Mark, 30 Nov 2026): a piece set up this turn and ordered moves one hex less. The white hexes are outlined on the battlefield and the timeline shown as a track until the Prussians arrive. |
| FG01 Alentejo | The majority group of the 3 Portuguese towns, Elvas and Campo Maior; the Portuguese Scout for a Permanent banner (draw 1); the Guadiana ford does not stop movement but battle restrictions apply; no Guerrilla rule. | Objective, `scoutbanner:` (as in EPIC21, never the winning banner), `waterrule:` on the ford, rule text. The Spanish Scout-for-Short-Supply rule: done in the fourth PR. |
| A317 St. Michael-Leoben | The Baggage Train (the white star at A9) moves one hex along the Austrian baseline in each Austrian movement phase, not through units; 2 Austrian banners on St. Michael. | `flankforce: ... everyturn blocked`; drawn as a white star; the tour lights its path. |
| MD16, MD17, MD22, MM06 | The Bavarian units use Russian rules: Line and Light Infantry at full strength, ignoring a flag (MD22: Württembergers use Prussian rules). | Already enforced: they are Russian Line and Light Infantry units with blocks=4 (the Russian unit type ignores a flag), and MD22's Württembergers are Prussian units. The "not enforced" notes were stale and are removed. |
| GG06 Fleurus | French balloon watching: on any Scout the French player may view the whole Allied hand. | `balloon: BOTTOM`: a view of the Allied hand shown to the French only; then the turn goes on. |

(MD07 was done in the third PR, below.) Earlier note: **MD07 Polotsk**. The battle-notes page is a different battle, Polotsk, 2nd day, 17 to 18 August 1812, on another map. Its rules are Swiss and Bavarian units, Wrede and Deroy, an 8-die Mother Russia roll, and the Spas and Prismenitza objectives. It needs a new set-up from the page's .vsav (Mark-McG's 2016 save, decoded) and map, with unit lines kept for old games: a rebuild, for the next PR.

## Done in the third PR (SCEN_1115, 12 Nov 2026)

`since`/`until` lines may now also be unit and leader lines. When a game's set-up differs from the new one, the game makes
its pieces again, and it takes the whole map (terrain, labels, field works) from the scenario it plays.

| Scenario | Rule | How |
|---|---|---|
| MD07 Polotsk | The battle-notes version: another map and set-up, French Swiss (5 blocks), Bavarians on Russian rules (Line and Light Infantry at 4 blocks, ignoring a flag), Wrede and Deroy, an 8-die Mother Russia roll (sabres and cavalry no effect), Spas (J5) and Prismenitza (f6) Temporary objectives for both sides, the French move first, 4 and 3 Tactician cards. | The whole scenario as `since SCEN_1115` lines, the map and set-up taken from the page's .vsav (Mark-McG's 2016 save, decoded, checked against the page's map); the old version as `until` lines for saved games. Wittgenstein and Saint-Cyr as Leaders of Honor wait for their Personality cards. |
| KP01 Austerlitz | Davout, a Line Infantry and a Heavy Cavalry unit enter at the start of French turn 4 on the baseline of the French right section. | `arrival: ... turn=4` (J1 to M1, adjacent hexes when full). |
| BH11, BH12 Dresden | Mud: artillery moves at most 1 hex, whatever the card; BH11: heavy cavalry may not move three hexes on a Cavalry Charge. | `movecap: ARTILLERY max=1`; `nochargethree:`. BH11's battle notes have the mud rule too. |
| MM06 Hohenlinden | Snow: no unit moves more than 2 hexes except with La Grande Manoeuvre or a Tactician card. | `movecap: ALL max=2 except=LGM,TACTICIAN` (a Tactician card's extra hexes still count). |
| M501 Sahagun | The French gain 1 point for every cavalry or Leader block that leaves by the ford or the bridge on the left edge. | `exit: BOTTOM edge hex=… arm=CAVALRY leaders blocks` for A7 (bridge) and A3 (ford): off the side edge, a banner per block. |
| GG07 Marengo | French late reaction: 2 Tactician cards at the end of French turn 2 (with the Tactician deck), 3 more Command cards at the end of turn 3, and at the end of turn 4 two Line Infantry, a Horse Artillery and a Light Infantry with Desaix on adjacent baseline hexes (a unit with no adjacent free hex is lost). | `turndraw:`; `arrival: ... endturn=4 adjacent with=LT`. |

## Done in the fourth PR (SCEN_1116, 11 Nov 2026)

New keys (read only in games with the option): `formation:`, `afraid:`, `reachtrigger:` with `arrival: ... trigger`,
`artrange:`, `nostop:`, `fog:`, `scoutsection:`, `slowstart:`, `paperchoice:`, `scoutsupply:`, `waterrule: ... into=all`
and the objective kind `fewer`. Where the module's banners or Tactician cards differed from the battle notes, the notes
win (`since SCEN_1116:` lines).

| Scenario | Rule | How |
|---|---|---|
| A319 Wagram (Macdonald's Square) (41) | Macdonald's formation: the infantry units in contiguous hexes adjacent to Macdonald are all ordered when any is; they move one hex; only as many may battle as the card ordered; none may be ordered to break away; a unit retreated out of contact or in square is out of it. | `tag: Macdonald` (his eight Line Infantry units, d4 e4 f4 D3 G3 d2 e2 f2) and `formation: BOTTOM tag=Macdonald leader=MacDonald`. After the orders, if any unit of the formation (or Macdonald) is ordered, all the units linked to him are; each moves at most 1 hex and only to hexes that keep it linked to him (Macdonald alone: on or next to one of them); no exit. As many of the formation may battle as the card itself ordered of it, any of them (Borg's answer of 2014 on the battle-notes page: "any ordered unit may battle; the section ... does not restrict"). No formation once Macdonald is gone. See the question below. |
| BH09 Schöngrabern (11) | The Allies start with 1 banner, lost if the French occupy three hill hexes at their turn start (Temporary Group). 4 and 5 Tactician cards (battle notes). | Objective kind `fewer` (held from the start; checked only at the start of the French turn: lost with three French-held hills, held again with fewer). `tactician:` lines. See the question below. |
| MD08 Gebora (11) | Afraid Spanish cavalry: a Spanish or Portuguese cavalry unit that attacks an enemy unit rolls a die first; on a flag it flees the battlefield, no French banner. | `afraid: TOP SPANISH PORTUGUESE`: the roll before the attack (logged); on a flag the unit is removed, no banner, and does not attack. An attached Leader stays on the hex. |
| KB01 Quatre Bras (Alternate) (11) | Both sides' reinforcements arrive at once when a French unit comes within 5 hexes of the British edge or a British unit within 3 of the French edge (the designer: "both reinforcements arrive at the same time"); 2 Guard Grenadiers and a Foot Artillery in B9 to E9, 2 Cuirassiers and Kellermann in C1 to F1. | `reachtrigger: BOTTOM=5 TOP=3` (a French unit on row 5 or nearer, "the 5th hex row" in the notes' discussion; a British unit on the three French rows), checked after every action; then the British set up their three, then the French theirs, on free marked hexes (`arrival: ... trigger`). Once. The draw is still a question. |
| EA02 Castricum (11) | No artillery fires beyond 4 hexes; dunes do not stop infantry (only cavalry) and are impassable to guns; the Dutch fight on the French side; all Light Cavalry 3 blocks. | `artrange: 4`; `nostop: SAND_QUARRY INFANTRY` (sand quarries already bar artillery); **set-up fix**: the six Dutch (Portuguese) units were on the British side and are now French, and the two French Light Cavalry units have 3 blocks (the battle-notes map), as since/until unit lines. |
| BH01 Caldiero (9) | Fog: from the second Allied turn each player rolls a die at the end of his turn; a flag lifts it; while it lasts units move at most 1 hex and ranged fire is -1 die. 8 banners (battle notes; the module had 6). | `fog: from=3`: the roll at the end of every turn from the second Austrian turn; a cap of 1 hex for units (Leaders as normal) and -1 die for ranged fire. `banners: 8`. |
| BH03 Landshut (9) | The Austrians may play a Scout for 1 banner instead of its printed effects, once per section. 7 banners and 5 French Tactician cards (battle notes). | `scoutsection: TOP`: on a Scout card the Austrian chooses; the banner ends the turn (no orders, one card drawn, no Tactician card); once for each of the three Scout cards' sections. The banner may win the battle (the rule does not say otherwise). |
| BH04 Lützen (8) | Blücher's slow start: the French are shown the Prussian opening hand and may have any of it discarded and redrawn, unseen. | `slowstart: BOTTOM`: before the first turn the French see the Prussian hand and pick cards one at a time (Done ends); they are discarded and as many drawn. |
| BH02 Dürenstein (7) | No Mother Russia roll: the Allies choose 3 Line and 1 Light Infantry units for Paper Strength after seeing their hand; the creek: no effect on movement, battling in or out -1 die. 7 banners (battle notes). | `paperchoice: TOP LN LN LN LT` (a block each, or the Suvorov marker); `waterrule: ... into=all` (ranged fire into the creek is -1 die too; out of it was already). The Allied "no French unit in a section" banner is still a question. |
| FG01 Alentejo | For each Scout card the Spanish may first Short Supply any Portuguese unit except those in Elvas (g6) and Campo Maior (i4), then draw 1 card instead of 2. 8 banners (battle notes). | `scoutsupply: BOTTOM except=7,4+9,6`: a choice on a Spanish Scout; the unit chosen, the Portuguese place it on their baseline as Short Supply does; then the Scout's orders, and one card drawn. The tour lights the two exceptions. |

## Done in the fifth PR (SCEN_1117, 11 Nov 2026)

Mark, 11 Nov 2026: "Don't come back with 'not implemented' unless you can't understand the special rules without my
input." New keys (read only in games with the option): `thinice:`, `firereduce:`, `firstblock:`, `squaremove:`,
`openingcard:`, `tacexchange:`, `desert:`, `raft:`, `firstroll:`, `noretreat:`, `artminus:`, `infnofire:`, `redraw:`,
`meleebonusnear:`, `tacmove:`; and unit-line flags for a unit's own rules (`rounddown`, `nosquare`, `nomove`, `outfree`,
`hatable`, `rangedplus`, `guardart`, `ignorecav`, `noexitbanner`, `range=N`, `stay=HEX+HEX`, and plain `ignore1`),
given on `since SCEN_1117:` unit lines so saved games keep their pieces.

**Set-up bug found (all v5.1 conversions):** the converter put every army that is not French on the Allied side, so
the French side's allied contingents fought for the enemy. Fixed against the battle-notes maps: MM05 (the eight Maratha
Cossacks), SS01 (the Saxons and Von Dehrrn), DM01 (the two Italian units), LC02 (the seven US Militia), MB03 (the
Neapolitans' Spanish and Portuguese blocks), PS02 and PS03 (the Austrian Light Cavalry). Every scenario was scanned for
the pattern; EPIC17 (an official Grand Battle, Russians on the Allied side) is not affected; WO03's Portuguese are British allies.

| Scenario | Rule | How |
|---|---|---|
| PS04 Austerlitz (Right Flank) | Advanced rule, thin ice: a unit on a frozen lake loses a block at the end of each player turn it stays there, and one for each frozen lake hex it passes in a retreat; no Leader casualty check. | Scenario option PS04_THIN_ICE (`thinice:`): every unit on a frozen lake at the end of each player turn; in a retreat, each frozen hex passed (not the start or the end) costs a block when the retreat is over. The reinforcements wait for the question below. |
| MM05 Assaye | The Maratha Line Infantry round down firing on the move and may not form square. | Unit flags `rounddown nosquare`; the Cossacks to the Maratha side (above). |
| MM10 Balaclava | Rifle-armed Highlanders (British Line, range 3), ignoring 1 flag (2 against cavalry). | **Set-up fix:** the Highlanders (e8) were missing; now a British Line Infantry unit with `range=3 ignore1 ignorecav`. |
| MM12 Campo Maior | Portuguese artillery in the castle may not move and suffers no battle reduction for the castle. | Flags `nomove outfree` on the gun at g6. |
| DM01 Sacile | The Austrian Foot Artillery are Guard Foot Artillery (as per the Russian chart). | Flag `guardart`: ignores 2 flags, +1 die in melee, the Guard's Bombard bonus. The Italians to the French side (above). |
| KB02 Évora | No banner for the Portuguese Militia; the Portuguese-Spanish gain a banner for a unit's first block and another for its last; the Militia may not voluntarily leave Évora. | `firstblock: TOP`; Militia flags `nobanner stay=7,1+6,2+7,2` (moves only within Évora, G9 f8 g8; retreats as normal). |
| ML01 the Pyramids | The French square may move 1 hex when ordered; the Mamelukes may not form square; optional desert losses. | `squaremove: BOTTOM`; `nosquare` on the Mameluke infantry; scenario options ML01_DESERT_FRENCH and ML01_DESERT_MAMELUKE (`desert:`): a die per card in hand, each unit symbol a block from a unit of that arm, the owner choosing, never a unit's last block. |
| PM01 Sagunto | The half-strength Line unit may not rally above its strength, marked as different. | Already so (restore cap: the starting blocks); the Conscript marker on it. No Spanish Foot Artillery is on the map, so the Horse Artillery table rule has nothing to apply to; the gunboats are still (a). |
| PM02 Foz do Arouce | The French gun beyond the Ceira stays on that side and earns no banner by leaving; French units may not exit when retreating. | Flags `stay=8,9+9,9+10,9+11,9+12,9 noexitbanner` (H1 to L1); the retreat rule is the standard one (a retreat never leaves the battlefield: a block for each hex not taken, a banner if eliminated), as in B006. |
| SS01 Raszyn | The Saxon rules. | On the Spanish (yellow) blocks: Light Infantry `rangedplus` (4 blocks), Light Cavalry `blocks=4 ignore1`, artillery `retreat2`; Line Infantry are already 4 blocks, rounding down, 2 hexes a flag. The Saxons to the French side (above). |
| PS05 Austerlitz (Centre) | Advanced rule: the French start with La Grande Manoeuvre and 5 random cards. | Scenario option PS05_LGM (`openingcard:`). |
| LC02 Saratoga | Infantry firing on The Point lose one more die through the redoubt itself. | `firereduce: hex=11,7 arm=INFANTRY n=1 fw` (K3, only across its field works). The Militia to the American side (above). |
| MB02 Césanne | With the Tactician deck, one Tactician card mentioning cavalry or artillery may be exchanged at the end of the turn (after any reshuffle, before the draws). | `tacexchange:` (Artillery Canister, Artillery Combat Bonus, Artillery Reposition, Break The Square, Cavalry Forward, Cavalry Leader, Charge if Charged: the cards whose text says cavalry or artillery). |
| WO02 Crossing the Douro | The raft bridge: a French banner if destroyed by artillery fire (3 sabres in all), then a river. | `raft:`: French artillery may fire on the empty raft bridge hex (c6); the sabres add up; at 3 a banner and the hex becomes fordable river. |
| WO03 The Bridge at Almaraz | French reinforcements at French turn 4 by the marked hex (2 Line, a Horse Artillery, Colonel Aubert). | `arrival: ... turn=4 hexes=1,1 overflow` (A9, then the hexes next to it). The bridge is still a question. |
| EA01 Majadahonda | 2 French banners for the British Foot Artillery. | `elimbanners: BOTTOM ARTILLERY first=2 then=2` (the only British gun). The detachments are still a question. |
| E606 Austerlitz (Soult Attacks South) | Who moves first by 8 dice of sabres (the French on a tie); Allied units do not retreat (a block for each flag), an Allied lone Leader takes a casualty check and stays (Borg's FAQ); the building banners; the Goldbach; no Mother Russia roll. | `firstroll:`; `noretreat: BOTTOM`; rule text (the objective, `streams: free` and the absent roll were already right). The French retreat is still a question. |
| BH10 Katzbach | Artillery -1 die except in melee; infantry may not fire at range; La Grande Manoeuvre discarded and replaced when drawn. | `artminus:`, `infnofire:`, `redraw: LA_GRANDE_MANOEUVRE` (the deal too). |
| BH05 Lützen | French Line Infantry get the melee bonus only with or next to a friendly Leader; the Flossgraben stops movement but does not affect battle; the farm a walled garden; 8 banners (battle notes). | `meleebonusnear: BOTTOM LN`; a `waterrule` with no battle effect; the walled garden was already on the map. |
| MM11 Jemappes | Optional: the French may discard a Tactician card at the end of their turn to move one unit 1 hex. | Scenario option MM11_TAC_MOVE (`tacmove:`). |
| MM16 Valutino Gora | Gudin is a Leader of Honor. | **Set-up fix:** Gudin was missing; now at b2. As a Leader of Honor he needs a Personality card (none yet, as for Wittgenstein and Saint-Cyr in MD07). |
| PM04, WO04 | Battle-notes rules with no rule lines. | Rule text (WO04's six turns are still a question). GG02's text was already there. |

## Done in the sixth PR (SCEN_1118, 11 Nov 2026)

New keys (read only in games with the option, on `since SCEN_1118:` lines): `entry:` (with unit and leader lines whose
hex is `entry:GROUP`), `area:`, `flanking:`, `commandby:`, `withdraw:`, `openingcards:`, `hungarianunits:`,
`sidebanners:`, `gunboats:`, and `waterrule: ... chargeout`.

**Reinforcements that enter when ordered** (`entry:`): the group waits off the battlefield. When its conditions hold,
the side, after playing a section card, a troop-type card, La Grande Manoeuvre or Take Command, is offered the entry
before its other orders: it picks a unit or Leader, then a free entry hex where the card could order it there. The unit
is then ordered by the card, and the entry hex is the first hex of its move (it moves one hex less; a move after it
counts the entry for battle; terrain that stops movement stops it there; an entered unit cannot be un-ordered). A Leader
may enter with a unit that entered this turn (no order of his own) or alone (an order). Cards that order without a free
choice (Leadership, Force March, Cold Steel, Élan, Rally) bring no reinforcements; with Take Command the entry comes
before the Leader is chosen, so it is the card's one unit, or a reinforcement Leader as its commander.

| Scenario | Rule | How |
|---|---|---|
| TC01 Raszyn (2) | Austrian reinforcements at the 3rd Austrian turn (d'Este, Speth, a Light Cavalry, a Cuirassier, a Foot Artillery and 2 Line Infantry) and the 5th (Mondet, a Line Infantry and a Foot Artillery), from any hex of the Austrian baseline, as the card orders. | `entry: TOP group=d'Este turn=3 baseline=ALL` and `group=Mondet turn=5`; the units and Leaders on `entry:` lines. |
| TC01 | The Saxon commander affects Saxon units only, the Polish commanders Polish units only. | **Set-up from the battle-notes map:** the Saxons are the Line Infantry at f2, the Grenadiers at F1 and the Light Cavalry at G1 with Polentz (the yellow blocks). `tag: Polentz` names them, `commandby: tag=Polentz leaders=Polentz`: a Leader of the other contingent gives no flag to ignore (with the unit, or Hold the Line), does not order it with Leadership or Take Command (nor its own unit when he is attached to the other contingent's), does not let Force March infantry battle after 2 hexes, and does not count for Tactician cards (Leader Unit Reform, the Leader cards, Call Forward Reserves). |
| TC01 | Polish or Saxon units forced to withdraw through their own edge by a melee result may do so, cannot return, and give no banner. | `withdraw: BOTTOM`: when a melee retreat ends on their baseline with hexes still to go, the player chooses: leave the battlefield (no banner; an attached Leader leaves with it) or stay and lose the blocks. |
| TC01 | The Poles and Saxons start with First Strike and Counter-attack in hand, the Austrians with Bombard. | `openingcards:`; the rest of each hand at random. In the GMT decks First Strike is a Tactician card: the Poles get it in place of one Tactician card dealt. |
| TC01 | 9 banners for the Austrians, 7 for the Poles and Saxons (battle notes; the module had 6). | `banners: 9` and `sidebanners: BOTTOM 7`; the banner track and the victory check use each side's number. |
| TC01 | Optional: the two initial Austrian Line Infantry as Hungarian units. | Scenario option `TC01_HUNGARIAN` (`hungarianunits:`): the Line Infantry at I9 and L9 (the two on the battle-notes map with 5 blocks). |
| MB04 La Souffel (4) | The Kolbenbach is a fordable stream that does not affect infantry; it breaks a cavalry charge, but a unit on it at the start of its turn may charge out. | **Map fix:** A7, B7, C7 and d6 were impassable river; now a fordable stream (`terrain:` since/until lines, `feature: Kolbenbach`), `waterrule: stop=CAVALRY,ARTILLERY battle=CAVALRY,ARTILLERY breakcharge chargeout`. |
| MB04 | A Temporary banner to the Austrians at their turn start with four or more units on the French side of the Souffel, kept while four or more are across. | A hidden group objective (need=4) over the 38 hexes south of the Souffel (a flood fill from the French baseline that does not cross the river or its bridges). |
| MB04 | Prince Adam's division (Adam, Prussian Heavy and Light Cavalry and Horse Artillery) from Austrian turn 2 in the centre; or, by the flanking manoeuvre (2 dice before the card, a Cavalry result), after 3 banners by the 3 edge hexes between the Kolbenbach and the Souffel (a6, A5, a4). | `entry: ... baseline=CENTER mode=centre`, `flanking: TOP group=Adam dice=2 face=CAVALRY`, `entry: ... banners=3 noobj=BOTTOM hexes=1,4+1,5+1,6 mode=flank`. Before each Austrian card, while the whole division waits and the manoeuvre is not active, the Austrian may roll for it ("Not now" skips); the first roll ends the centre entry. |
| MB04 | Prince Emil's division (Emil, a Prussian Grenadier and a Portuguese Line Infantry) after 5 banners, on the Austrian baseline in the Austrian right section (A9 to D9). | `entry: TOP group=Emil banners=5 noobj=BOTTOM baseline=RIGHT`. |
| MB04 | Grandjean's division (Grandjean, a Light and a Line Infantry) on any French turn with an Austrian unit on the French side of the Souffel, via Bischheim. | `entry: BOTTOM group=Grandjean across=Souffel hexes=12,9` (L1); the Line Infantry a Conscript as the other French Line. |
| MB04 | "Once a reinforcement criterion is met, it is considered met for the rest of the game. Don't include the French objective in banner counts." | Checked after every action; once met, recorded and logged. The banners counted: all those gained by both sides, less the French side's objective banners. |
| PM01 Sagunto (1) | The gunboats: 3 boats off the eastern edge fire at French units 1 to 3 hexes inland (line of sight), 3-2-1 dice combined (2 or 3 boats), 2-1-1 alone; each target once (the designer on the page); not targetable; ordered whenever a French unit is in range. | `gunboats: TOP boats=3 range=3 combined=3,2,1 single=2,1,1`: at the start of each Spanish combat phase (and on a turn whose card orders nothing) the Spanish choose a target, then how many boats fire at it, until the boats are spent or Done. Range is the hex's column from the screen-left edge (the sea); the row between it and the edge must be clear of units and of terrain that blocks sight. The target hex's terrain reduces the dice as for foot artillery. |
| PM01 | Spanish Foot Artillery fire on the Horse Artillery table. | **Set-up fix:** the battle notes list 2 Spanish Foot Artillery (on the map at c6 and J7), missing from the module; added with the `hatable` flag. |
| BH06 | 3 Prussian Iron Will counters. | Already Prussian-only: IW_PRUSSIAN makes them so on a mixed army. Nothing to change. |

## Done in the seventh pass (SCEN_1123B, 23 Nov 2026)

Mark, 23 Nov 2026 (Hougoumont): "All special rules must be supported (core!!!!)". Every rule line still marked "(Not
enforced by the module", "(The module ...)" or "not in the module" was taken in turn. New games use option
`SCEN_1123B` (`since SCEN_1123B:` lines); saved games replay as they were. Tests: `ScenarioRules1123BTest`.

New keys: `arrival: ... cards= drawcards= drawtac= foediscard= defer leader=A+B`, `entry: ... card= nomove`,
`waterrule: ... adjonly nolos`, `fwwall:`, `apammo:`, `sappers:`, `coordinated:`, `linecounter:`, `dismounted:`,
`offbattery:`, `takelances:`, `shorefire:`, `mrtwice:`, `evacuate:`, `escape:`, `exit: ... hexes= opens= full`, and the
objective kinds `fewer`, `fewerfull`, `battery`, `uncontested`, `flankclear`, `zonemajority`.

| Scenario | Rule | How |
|---|---|---|
| M518, BH13, AC04, JM02, AC01, GG04, GG05, JM01, PF07, GG01, A307, BH03, BH15, BH02 | Batch 1: the baseline banner (Mark's ruling), the grand battery, the river sections, the Guard, Joseph, the left bank, the side-edge exits, Napoleon, Alexander's orders, the uncontested villages, Landshut unopposed, Conscripts near a Leader, the flank banner at any time. | See the commits of 23 Nov 2026. |
| AS01 | The corps arrive by the Command cards played. | `arrival: ... cards=`: the card played brings the arrival; the counts as on the page. |
| AC03 | French reinforcements on turns 2 and 3 through the blue hexes; held back while occupied. The Swiss desertion. | `arrival: ... defer`; `unitrule: swiss BOTTOM 2`. |
| GB10 | Kempt's Brigade enters on a Take Command card, on the four entry hexes; placing it is its move. | `entry: ... card=TAKE_COMMAND nomove`. |
| GG03 | Both Prussian Leaders with their force, the extra Tactician cards, the no-Prussians option. | `arrival: ... leader=A+B drawtac=`; option `GG03_NO_PRUSSIANS`. |
| PS04 | The four French reinforcements on turn 7 on their marked hexes. | `arrival: ... turn=7 defer`, unnamed Leaders (the map names none). |
| MD10, MM15 | The Semyonovka stream; Fieldworks hexsides as walls and the Ravine. | `waterrule: ... adjonly nolos`; `fwwall:`. |
| MD23 | The first-move roll in an Epic battle, a tie rolled again. | |
| PF03, PF08 | Armour-Piercing Ammunition, Sappers; the bridges (2 of 3, held from beside them), Coordinated Attack, Line Counterattack. | `apammo:`, `sappers:`, `zonemajority`, `coordinated:` (asked at each ordered unit's first combat), `linecounter:` (asked once the combat is over; a bonus-type melee). |
| AC02 | Dismounted cavalry. | `dismounted:`: melee blocks-1; fire at range 2, blocks-1 standing, half rounded down after moving; takes ground but no Breakthrough or bonus melee; terrain as infantry; no square against it; hit as infantry; Cavalry Charge and Cavalry Leader out of the decks. |
| YK02 | Macdonald's formation; the Lobau battery; the Guard's lances. | `formation:` (A319's) with the eight infantry of the hollow square round Macdonald (16,9 17,9 18,9 15,10 18,10 16,11 17,11 18,11: the save has no red labels); `offbattery:` at the start of the French combat phase when an order is spare in the left section (fixed 2 dice); `takelances: GLC LNCR`. |
| JM03 | The flotilla. | `shorefire:` on column 1 (the v4 save's red highlights): fired on when a French unit ends a move, retreat or advance there, and as each Spanish movement or combat phase opens; 2 dice, no terrain reduction. |
| GG04 | Mother Russia twice, once for each bank; sabres are Cossacks too. | `mrtwice: area=leftbank sabrecossack`: a roll for the left bank, then the right; a sabre offers field works or a Cossack. |
| AC01 | Zayas' withdrawal. | `exit: TOP hexes=9,1+10,1+11,1 opens=Freire full` (the v4 save's green hexes; Freire's four cavalry by `tag:`): closed to every move until each is down to one block or gone; a banner for each full-strength unit. |
| PF04 | The Spanish retreat and evacuation. | `evacuate: TOP town=6,5+7,5+8,5 foebanners=5`: the top row closed to Spanish moves until a French unit is in Bubierca or the French have 5 banners; then a Spanish unit on it is evacuated (an exit). |
| PF01 | Joseph's escape. | `escape:` along 6,5 7,5 8,5 9,5 9,4 10,3 11,3 11,2 12,1 (the clear hexes between the woods); the Guard Light Cavalry escorts him; captured with no escort; `nobanners:` both sides and `leaderwin:` so only his capture or escape decides. |

Left for Mark (questions below): AC04's starting banners and Stewart's red hexes, EA01's detachments, MD11's exit
markers, WO03's bridge reward, TC01's draw, MM16's Gudin card, GG09's command system, PS02 and PS03's advanced rules
(their text), MB04 and TC01's entry timing.

## Questions for Mark (c)

| Scenario | Rule | Question |
|---|---|---|
| R216 Krasnoi | Battle Notes: "Commander: Kutuzov". | You listed "the Russian commander taken as Miloradovich" with R216. The book and the battle notes both name Kutuzov as the Russian commander, and the module shows Kutuzov (the commander has no rules effect in this scenario; Miloradovich, spelled Miloradowich in the set-up, is on the map at F9). Should the module name Miloradovich as the commander, or is it something else, such as a Leaders of Honor or Inspired Tacticians rule? |
| S116 Vitoria | "The side that will move first is the side with the card that orders the lowest printed number of units ... Remaining Tactic Cards are assumed to order the maximum number of allowable units." | The module counts: section cards, their orders added over the sections (Scout 1, Probe 2, Attack 3, Recon in Force 3, Coordinated Advance 4, Flank Attack 4, Forward 6); Assault, "equal to command" (the cards in hand, this one included); Bayonet Charge, Bombard, Cavalry Charge, Fire and Hold and La Grande Manoeuvre 4; Force March, the side's infantry units in its section with the most; Give Them the Cold Steel, the side's units adjacent to the enemy at the reveal; Take Command 4 (the Leader and 3 hexes); Short Supply 0 (it orders no unit). Are Assault, Force March, Cold Steel, Take Command and Short Supply right? |
| S115 Albuera | "nor may he play a First Strike command card" | The module still lets the British play the Tactician deck's First Strike card (the rule names the Command card), and blocks Hasty Square (it forms a square). Right? |
| BH04 Lützen (8) | The battle notes say "four marked building hexes"; their map outlines five (also the church hex K3). | The module now uses the four buildings and leaves out K3. Right? |
| BH02 Dürenstein (7) | "The Allies receive one temporary victory banner immediately if no French unit occupies either of the right or left sections at any time." | Does it mean the Allies gain the banner as soon as there is no French unit in the right section or none in the left section (either one), and keep it while that lasts? |
| BH03 Landshut (9) | "If the French player is unopposed in the city they earn 2 victory banners instead." | Does "unopposed" mean the French hold every hex of Landshut, or that they hold the majority with no Austrian unit in the city? |
| E606 Austerlitz (Soult Attacks South) (17) | "French units may retreat without penalty toward the closest baseline hex regardless of nationality." | Does this mean a French unit may retreat toward whichever baseline is closer (its own or the Allies'), with no loss for blocked retreat? |
| GG06 Fleurus (45) | Battle notes: French Line Infantry "do not get +1 die when battling in melee against enemy infantry but still only retreat 1 hex per flag". The module makes them Conscripts (2-hex retreat), "as in the designer's set-up". | One hex per flag (the battle notes) or two (the set-up)? |
| KB01 Quatre Bras (Alternate) (11) | "If the British get 9 Victory Banners after the French have already done so but without holding Quatre Bras then the game is a draw." | Does the battle end at once as a draw when the British reach 9 in that case, or play on? |
| M518 Hougoumont (34) | "The French player gains 1 Victory Banner if 3 full strength British units do not occupy the British baseline." | Is it a Temporary banner checked at the start of the French turn (held while fewer than three full-strength British units are on the British baseline)? |
| MD07 1st Battle of Polotsk (18) | The battle-notes page has other rules than the module: French Swiss and Bavarian rules, Wittgenstein and Saint-Cyr Leaders of Honor, Mother Russia with 8 dice (sabres and cavalry no effect), "Spas and Prismenitza" Temporary objectives for both sides. The module has a Sudden Death in Polotsk and the Dvina impassable. | Which version is the one to play? |
| EA01 Majadahonda (4) | "Units with 2 blocks (detachments) do not give any Victory Banner if eliminated." | No unit in the set-up has two blocks. Which units are the detachments (are some meant to start with two blocks)? |
| WO03 The Bridge at Almaraz | "Destruction rules: RI unit occupies the bridge hex (with red border) for two turns." | What does destroying the bridge give the British (banners, or the battle)? |
| A319 Wagram (41) | "only the number of MacDonald infantry units equal to the number on the Command card may battle" | The module lets as many units of the formation battle as the card itself ordered of it, and any of them (Borg's later answer on the page: "any ordered unit may battle"; Bayernkini for Élan: "only the initial number of orders which you apply to the formation"). Borg's earlier answers say only units ordered in the card's section battle, and with Leadership only Macdonald's own unit. Count (as now) or only the units the card itself ordered? And may a unit Take Ground out of the formation (the module allows it)? |
| BH09 Schöngrabern (11) | "This banner is lost if the French player occupies three hill hexes with units at their turn start (Temporary Group Victory Banner)" | The module checks at each French turn start: lost with three French-held hills, held again at a later French turn start with fewer. Or is it lost for good? |
| MD08 Gebora (11) | "this unit flee immediately from battlefield" | A Leader attached to the fleeing cavalry stays on the hex (as a lone Leader). Right, or does he go with it? |
| KB01 Quatre Bras (11) | "comes within 5 hexes of the British edge" | Taken as a French unit on the 5th row from the British baseline or nearer (row 5 is the stream), checked after every move, retreat or advance; the British set up first. Right? |
| BH03 Landshut (9) | "play a scout card for 1 victory banner" | The module allows this banner to be the winning one (the time-pressure rule's "never the winning banner" is not stated here). Right? |
| Battle-notes headers | BH01 8 banners, BH02 7, BH03 7, FG01 8 (the module had 6); BH09 Tactician cards 4 and 5, BH03 French 5 (the module had none). | Taken from the battle notes for new games. Right? |
| PS04 Austerlitz (Right Flank) | The battle-notes map shows the French reinforcements in G1 (Line Infantry and a Leader), H1 (Line Infantry), I1 (Light Infantry and a Leader) and J1 (Heavy Cavalry and a Leader). | Which Leaders are they (the map gives no names)? The reinforcements wait for this; the thin ice can be done without it. |
| PS04 thin ice | "loses one block every end of players turn that it remains on the hex" | The module takes a block from every unit on a frozen lake at the end of each player's turn (both players' turns). Or only at the end of its own side's turns? |
| WO04 Castalla (1) | Battle notes: "Duration: 6 Turns". | What happens after six turns: who wins, or is it decided on banners then? |
| TC01 Raszyn (2) | "If no side gains required amount of VP the battle is draw." | The sources give the battle no other end (no turn limit, no deck end). When is it a draw: when the Command deck runs out, after a number of turns, or by agreement? Until then the module plays on. |
| TC01 Raszyn | The battle-notes map shows a Polish Light Cavalry unit at H1 (beside Polentz's Saxon cavalry at G1); the notes' unit list does not (5 Line Infantry, 2 Lancers, 3 Foot and 1 Horse Artillery, and the Saxon Line, Grenadiers and Light Cavalry), nor does the module. Garcia found it in the BGG PDF. | Add the Polish Light Cavalry at H1? |
| TC01 Raszyn | "Polish or Saxon units forced to withdraw through their edge of map ... are allowed to do this". | The module offers the choice (leave, or stay and lose the blocks) and an attached Leader leaves with the unit. Right, or does the Leader stay? |
| TC01 Raszyn | "starts with 1x First Strike" (written for the base deck). | With the GMT decks First Strike is a Tactician card: the module gives it to the Poles in place of one Tactician card dealt. Right? |
| MB04 La Souffel (4) | "After 3* or more new banners have been distributed" (Adam by the flank) and "5*" (Emil). | The module counts every banner gained in the battle by both sides from the start (not from the flanking manoeuvre's activation), less the banners the French hold from the town majority objective ("the French objective"). Right? |
| MB04 La Souffel | Grandjean "via Bischheim"; the criterion as once met, met. | Grandjean's units enter on Bischheim (L1) itself, which must be free then (the French Horse Artillery starts there); the criterion (an Austrian unit across on a French turn) stays met. Right? |
| PM01 Sagunto (1) | The gunboats' timing and sight. | The module fires them at the start of the Spanish combat phase, before land units, with sight along the hex row from the sea, and the target's terrain reducing the dice as for foot artillery. Right? |

| YK02 Wagram (French Left) | The eight red-labelled units of Macdonald's formation; the Lobau battery's dice. | The v4 save has no labels: the module takes the hollow square of eight infantry round Macdonald (16,9 17,9 18,9 15,10 18,10 16,11 17,11 18,11). The battery fires a fixed 2 dice (no terrain reduction) and uses a spare order of the left section. Right? |
| JM03 Sagunto | "Any French unit that enters any shore hex is targeted immediately with two artillery ranged fire dice." | The shore is column 1 (the v4 save's red hexes); the module fires when a unit ends a move, retreat or advance there (not when passing through), fixed 2 dice. Right? |
| AC02 Coruña | "The Cavalry Forward card can only be used in the first phase of movement." | The module lets Cavalry Forward add its hex of movement but no Breakthrough hex (dismounted cavalry make no Breakthrough). Right? |
| AC04 Albuera | "The British player starts with 2 Victory Banners" (Albuera) and "starts with 3" (the river). | The module gives the town objective worth 2 to whoever holds it (the Allies at the start) and the three river sections 1 each: 5 at the start. Or is the town worth 1, with 2 more banners from the start (6)? And which British units are in Stewart's red hexes (the module applies Stewart's Folly to all the British, the designer's simple version)? |
| PF04 Bubierca | "as soon as the French capture Bubierca" | The module activates the retreat when a French unit occupies any of the three town hexes. Right? |
| PF01 Vitoria | The 8-hex escape route "marked on the map by the terrain". | Taken as 6,5 7,5 8,5 9,5 9,4 10,3 11,3 11,2 12,1. Right? |
| GG09 Austerlitz (lighter) | The Allied Corps Commanders hold no Command cards (a corps with no order makes a march move). | A different command system from the official Grand Battle. Build it? |
| MD11 Golymin and Pultusk | "between and including the 2 Exit markers" | The markers are in no save the module has: which baseline hexes? (The module counts an exit from any Russian baseline hex.) |
| PS02, PS03 Kolin | "Advanced rules (Seven Years War squares, the Oblique Order banner, the Prussian opening hand)". | Their text is not in the battle notes the module has: where are they? |
| MB04, TC01 | Reinforcements enter "during the Movement phase and count as movement". | The module offers the entry after the card, before the other orders (the entry hex is the first hex of the move). Is that close enough, or must the entry wait for the movement phase? |

## To be completed (a)

Most played first; EPIC and GMT (Core and expansion) scenarios before Community ones where the counts are close.

| Scenario | Plays | Rule | Note |
|---|---|---|---|
| MM16 Valutino Gora | - | Gudin as a Leader of Honor. | Waits for his Personality card. |

The smaller items of earlier passes are done: BH04's Flossgraben, field works and Conscripts (SCEN_1114); BH06's Iron
Will is Prussian-only by IW_PRUSSIAN; TC01's two Bombard lines on the page are one rule (one Bombard card).

## Not counted

- Rule text that is a set-up note (block colours, Vassal notes) or history.
- Scenarios whose page is a different scenario of the same code (none now: Borodino is GX01, Mark, 18 Nov 2026).
- Core, Russian and Austrian set-ups against the books: thread `claude/book-check` (SCEN_1112).
