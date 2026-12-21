# GMT Command deck + Tactician deck — build spec (2 Nov 2026)

Sources (kept out of git, in `docs/ref/`): the Generals, Marshals & Tacticians rule book (2nd printing, 2023), and the
commandsandcolors.net card pages (Command Cards G.M.T., Tactician Cards), which carry Richard Borg's FAQ rulings.

## Deck choice (a game option, set at start)
- **Base deck** (blue, 70): as now. Grand Battery and Garrison optional.
- **GMT deck** (green): 90 cards, or the 75-card **compact** deck (designer note: both tested with Tacticians), plus the
  50-card Tactician deck. Grand Battery and Garrison always on. EPIC and Grand Battles always use the GMT deck.
- The GMT Command deck has no First Strike or Short Supply; the Tactician deck has its own First Strike and Short Supply
  cards (separate cards with Tactician timing: First Strike as an off-turn reaction, Short Supply before ordering,
  alongside the Command card). The base deck keeps its own First Strike and Short Supply Command cards.

| Command card | 90 | 75 |
|---|---|---|
| Scout L / C / R | 2 each | 2 each |
| Probe L / C / R | 5 / 6 / 5 | 4 / 6 / 4 |
| Attack L / C / R | 5 / 6 / 5 | 4 / 6 / 4 |
| Assault L / C / R | 3 each | 2 each |
| Coordinated Advance, Flank Attack, Forward, Counter-attack | 2 each | 2 each |
| Recon in Force | 4 | 3 |
| Bayonet Charge, Fire and Hold | 3 | 2 |
| Bombard | 2 | 2 |
| Cavalry Charge, Leadership | 3 | 3 |
| Elan, La Grande Manoeuvre, Rally | 2 | 1 |
| Force March | 4 | 2 |
| Give Them the Cold Steel | 1 | 1 |
| Take Command Any / L / C / R | 3 / 1 / 1 / 1 | same |

New Command cards: **Take Command** (Any / Left / Center / Right): order one Leader and units in up to 3 adjacent,
linked, contiguous hexes (a chain may cross sections; each ordered unit adjacent to another, one adjacent to the Leader);
an attached unit is ordered while the Leader stays with it. Or order 1 unit of your choice. "Leader of honor" (4 hexes)
is for a later expansion: not used.

## Tactician cards: drawing
- Start: each side takes the scenario's Tactician cards (`tactician: SIDE N`, done for all 16 scenarios). Source: the
  v5 and EPIC v4 modules' Scenario Options (`setupTacAllies` / `setupTacFrench` in each scenario save), which follow the
  scenario notes and the Commander Tactician Rating card. EP601 Austerlitz also sets iconic Kutuzov and Napoleon on and
  Grand Battles 2nd edition; v4 has per-section counts for multiplayer (`setupTacFrenchLeft` …).
- End of own turn, a side draws 1 when its Command card says so: Scout, Give Them the Cold Steel, La Grande Manoeuvre,
  Leadership, Rally; **Elan: both sides draw 1**, and both decks are reshuffled with their discards first.
- No hand limit. Playing one does not refill. Hidden from the opponent.
- One Tactician card per lone Leader / unit (with or without Leader) per turn. Second card trumps the first; card beats
  rules; terrain restrictions still apply. "Equal to command" counts Command cards only.
- **Default action** (any card): after all combat, before drawing, discard it to move a Leader up to 3 hexes.

## Tactician cards: when they are played (27 kinds, 50 cards)
**Active side, on an ordered unit** (offered during orders / movement / combat for that unit):
Artillery Combat Bonus (2), Artillery Reposition (2: move 3 no battle, or move 2 after battling; not with Bombard,
Fire and Hold or La Grande Manoeuvre), Break the Square (2: just before the cavalry rolls against a square),
Cavalry Forward (2: +1 move or +1 breakthrough hex), Infantry Forward Leader (2), Infantry Melee Leader (2),
Infantry Ranged Leader (2), Inspired Infantry Leader (2: take ground and a second melee), Light Infantry Skirmish (2),
Loop-Hole Buildings (1), Sappers (1: target hex terrain only), Superb Infantry Training (2),
Leader Bonus Orders (3: one extra Leader / unit with Leader, no Command card bonus).

**Active side, at a moment of its turn**: Leader Unit Reform (3: before ordering; 2 dice, flag or unit symbol = 1 block),
Short Supply (1: before ordering; any unit not in square to a vacant baseline hex of its section, Leader goes with it),
Call Forward Reserves (2: end of turn before drawing), Capable Tactician (2: end of turn; take any card from the
Tactician discards, not playable this turn; after Elan the discards are empty).

**Off-turn side, reacting to a declared attack** (before the dice): First Strike (1), Infantry Combat First (2),
Artillery Canister (2), Charge if Charged (2: simultaneous cavalry melee; a lancer rerolls flags; blocks lost for hexes
neither can retreat), Leader Orders a Fall Back (2: unit with Leader falls back 2 hexes; only unit symbols hit; no
take ground / bonus melee), Hasty Square (1: square without a card on the track). After the dice: Hold the Line Leader
(2: ignore all flags if adjacent to or with a friendly Leader). When battling back: Battle Back Bonus (2).

**Either side**: Battlefield Smoke (1: after a combat is declared, before the roll; attacker max 2 dice, a Grand Battery
or Combined Arms total included; the attacker's own cards for that combat must be declared first),
Cavalry Leader (2: when a melee is announced; cavalry with attached Leader +1 die).

## Card faces: Classic or Updated Design (Mark, 2 Nov 2026)
- Leader Orders a Fall Back, Superb Infantry Training, Leader Unit Reform and Break the Square: the redrawn faces
  **supersede** the old ones (same intention, clearer wording). Always the new face.
- Short Supply (base Command card and Tactician card) and Call Forward Reserves: designer-approved **alternatives**.
  A variant at setup, **Classic** (default from 0.1.468; Mark, 21 Dec 2026: until an official announcement) or **Updated Design**, and each of these cards can be swapped individually.
- The engine follows the wording of the face in use; the rules text, prompts and card image come from that face.

## Card wording clarifications (Mark, 2 Nov 2026: newer card faces)
- **Leader Unit Reform:** play after playing a Command card, before any units are ordered. A reduced unit with an
  attached Leader or adjacent to a friendly Leader rolls 2 dice: each flag or *matching* unit symbol rallies 1 block,
  up to its original size.
- **Break the Square:** play when your ordered cavalry remains eligible to attack after surviving the square's battle;
  it then battles as normal (not reduced to 1 die).
- **Superb Infantry Training:** an ordered infantry unit's ranged dice are not *halved* when it moves (other movement
  effects still apply, e.g. British Line loses its standing +1).
- **Leader Orders a Fall Back:** falls back 2 hexes onto or through non-impassable terrain (not through units); only
  unit symbols hit; lancers do not reroll flags; no take ground or bonus melee.
- **Short Supply** exists twice: the **base game Command card** (blue deck; Updated face = the beige card) and the
  **Tactician card** (GMT deck; Updated face = the red card). Only the cards Mark sent are redrawn: Short Supply (both),
  Leader Orders a Fall Back, Superb Infantry Training, Leader Unit Reform, Call Forward Reserves, Break the Square.
  Engine: `Game.updatedFace(card)` (options `CLASSIC_CARDS`, `SWAP_FACE:<card>`); done for the base Short Supply
  (Updated: an enemy unit with an attached Leader may not be short supplied). Faces are in `art_src/cards/` (git-ignored).
- Earlier notes on the two Short Supply wordings:
  - printed: before ordering, 1 unit friend or foe to an enterable baseline hex of its section (owner's choice), else
    one row forward; not an enemy unit with an attached Leader, a lone Leader, or a unit in square;
  - alternative: as printed, and if the short-supplied unit is your own it may not battle this turn; not an enemy unit
    with an attached Leader, a lone Leader, or an infantry unit in square.
- **Call Forward Reserves** (designer-approved alternative card): end of turn before drawing, one friendly unit from your
  baseline to a hex in the same section: a hex with no terrain adjacent to a friendly Leader, or any hex with a lone
  friendly Leader (the Leader stays with an attached unit).

## Engine plan
1. `Card` gains the deck (BASE / GMT) and the GMT-only cards; `Game` builds the deck from the option; Take Command.
2. `Tactician` enum (27) with counts; tactician deck, discard, hands per side; start count from the scenario; draws at
   end of turn; Elan reshuffle of both decks; Capable Tactician choice.
3. Play windows as decisions: an optional "play a Tactician card" step at each window above (orders done, a unit ordered,
   a combat declared, dice rolled, battle back, end of turn), skipped silently when the side holds no playable card.
   Per-unit "one card per turn" marker; effects as per-piece flags read by movement and combat.
4. UI: Tactician hand below the Command hand; card table row for the Tactician deck and discards; prompts with
   "Play [card] / Pass".
5. Tests: one scripted test per card, plus FAQ rulings.

## Progress (3 Nov 2026): 0.1.0 complete
All of the plan above is built and tested, and released as 0.1.0:
- Deck option `DECK:GMT90` / `DECK:GMT75` (scenario browser "Command deck"; EPIC forces GMT90; GMT turns on GRAND_BATTERY
  and GARRISON). Faces: `CLASSIC_CARDS`, `SWAP_FACE:<SHORT_SUPPLY|TACTICIAN_SHORT_SUPPLY|CALL_FORWARD_RESERVES>`.
- All 27 Tactician cards (windows BEFORE_ORDERS / AFTER_ORDERS / END_TURN, melee responses, Hold the Line in the flag
  choice with `NORMAL:<n>` option for the usual maximum, battle back, smoke, Cavalry Leader).
- Garrison (`Types.garrison`, `Game.GarrisonProc`, static and rebindable): offered when an eligible unit leaves a
  building; no move (allowance 0), no take ground, no Short Supply / Call Forward Reserves / Fall Back; relieved by a
  friendly unit entering; eliminated if it must retreat; no banner; holds objectives.
- UI: Tactician hand in the hand column (owner only), Tactician deck/discard row on the card table, prompts show the
  playable cards' faces (click card, then target; or click the unit on the battlefield), labels for TAC / DEFAULT /
  TAKE / Garrison options.
- i18n: everything in 11 languages, including `tactext.*`.
- Tests: EngineTest 409, ScriptedRules 63; smoke 4 games x 16 scenarios x 3 decks, 0 failures, replays identical;
  real VASSAL harness (Rolica, GMT90, 351 actions) saves and reloads identically.

Later: Iconic Commanders, Grand Battles edition options, the 8-Garrison-marker limit (not enforced), AI opponent.
