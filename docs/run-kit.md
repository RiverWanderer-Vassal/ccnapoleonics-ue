# CCN UE run-kit: headless games for testing and balance work

For anyone testing CCN UE without VASSAL's screen, first the Inspired Tacticians (IT) engineer's gameflow and balance tests (Mark, 4 Nov 2026). Everything here is test/tool code: nothing in it changes the module.

## 1. Set up (a cloud session)
1. Attach `RiverWanderer-Vassal/ccnapoleonics-ue` (this one) and clone it under `/home/claude`. Core is already in it (`core/`, at the pinned release); a cc-ue-core clone is needed only to bump it.
2. JDK 17 is in the workspace. VASSAL is **not** needed for headless games (only for the real-VASSAL harness).
3. Build the engine, core (`core/`, at the pinned release: `core/SYNCED_FROM.txt`) and the run-kit:
```
cd /home/claude/ccnapoleonics-ue
O=/tmp/ccnrk; rm -rf $O; mkdir -p $O
javac -Xlint:-options --release 11 -d $O $(find engine/src core engine/test/ccnue/results -name '*.java') engine/test/ccnue/engine/QuatreBrasPolicy.java engine/test/ccnue/engine/FoyChoiceTest.java
mkdir -p $O/ccnue/i18n $O/ccnue/scenarios $O/ccnue/rules
cp engine/src/ccnue/i18n/*.properties $O/ccnue/i18n/; cp engine/src/ccnue/scenarios/* $O/ccnue/scenarios/
```

## 2. Play games
```
java -cp $O ccnue.results.Play <scenario code> [--games N] [--seed S] [--opts A,B,...] [--policy class] [--steps MAX] [--out DIR]
```
- **Scenario codes:** the built-in scenarios (`engine/src/ccnue/scenarios/*.txt`, field `code:`), e.g. `B014` (Quatre Bras, standard), `EPIC01` (Austerlitz, Epic), `GB01`, `GX01`. The catalogue (`catalogue.tsv`) lists every CCN scenario, most not yet converted.
- **Options** (the START options, as the module's chooser sets them):
  - `DECK:GMT90` / `DECK:GMT75` (the GMT deck and Tacticians; Epic and Grand Battles always use the GMT deck)
  - `PLAYERS:2|4|6|8`, `CICSEC:LEFT|CENTER|RIGHT` (Epic/Grand Battle seats; a test can play all seats)
  - `MARCH` (Epic Corps Command Stars, March Move), `MARCH_SQUARE` (march from square)
  - `HISTORICAL_COMMAND`, `GARRISON`, `GRAND_BATTERY`, `CLASSIC_CARDS`, `SWAP_FACE:<card>`, `SEEDED`
  - Inspired Tacticians v6 (EPIC21 Quatre Bras taster): `IT6` (the expansion), `IT6_TUCK` (a tucked card per Leader of Honor), `IT6_SECREC` (Recover by forgoing any Tactician draw); `QB_RETREAT2` (EPIC21: Allied line infantry retreat 2 hexes a flag)
- **Output** in `--out` (default `play-out/`):
  - `<code>-<seed>.game`: each game as one state line; it replays exactly (`Game.replay`) and reads back with `ccue.results.Summarise`.
  - `json/<code>-<seed>.json`: the results summary (format `results/1`: result, banners, forces, dice with expected hits and luck by side, purpose and turn, cards played).
  - `<code>.csv`: one row per game, spreadsheet-ready.
  - The run line: games finished, stopped, replay mismatches (must be 0), wins per side.
- **Speed:** a random-play game takes about 3 seconds (Rolica, Quatre Bras, Austerlitz Epic).

## 3. Policies: who decides the moves
- The default is `RandomPlayer`: a uniformly random legal action at every decision. It proves the rules run end to end and that every decision has a legal way out; **it says nothing about balance** (random play makes games 10–20 times longer than real ones and ignores every tactical choice).
- For balance work, write a policy: a class implementing `ccnue.results.Play.Policy` (`Action choose(Game g, Random r)`, public no-argument constructor) and pass `--policy`. Read the decision with `g.decision()` (kind, legal pieces, hexes, cards, options) and build an `Action` as `RandomPlayer` does. A sensible baseline: play the card ordering most units, order units closest to the enemy, attack the weakest adjacent target, fire otherwise, retreat only when forced. Inspired Tacticians decisions (pay or draw, when to Coup de Main, when to Death or Glory) are exactly what a policy should vary.
- **The AI opponent, first level** (`ccnue.engine.HeuristicBot`, cc-ue-core `docs/ai-opponent.md`): a heuristic player for any scenario that answers every decision kind (cards and orders by the expected hits of the engine's own dice, moves weighing shots against threats, cover, support and objectives, defender reactions, Tactician windows, retreats), sees only its own hand, and falls back to a random legal choice for anything it has no rule for; `reason()` explains each choice. As a policy for both sides: `--policy 'ccnue.results.BotMatch$BotPolicy'`. Bot against random in every Base Game scenario, the bot on each side in turn (games must end and replay identically): `java -cp $O ccnue.results.BotMatch [games per scenario and side] [--opts DECK:GMT90] [--scen core|all|<collection>|<codes>] [--vs random|v1|<policy class>]`. `--vs v1` is the yardstick: `HeuristicBotV1` (`engine/test/ccnue/engine`) is a frozen copy of the bot as merged in #37, and a change to the bot should beat it clearly over both sides (two identical bots win 50%).
- **The AI opponent, second level** (`ccnue.engine.LookaheadBot`): a look-ahead player for the standard two-player game, built beside the heuristic bot so the two can be compared. At each of its own Command card, order, move and combat decisions it lists a few candidates (every card; the units with the most potential; for each ordered unit the heuristic's favourite hexes, the best hex to strike from and the nearest to the enemy or an objective; every attack, with and without Combined Arms) and plays each one out on private copies of the game (`GameCopy`: a deep copy in about 50 µs, checked against the real game at every step by `ccnue.engine.GameCopyTest`, expecting ALL OK) to the end of its turn, the rest of the turn and both sides' reactions played by the heuristic bot, with the dice sampled afresh each time and the hidden cards (the other hand, the decks, the Square Tracks) dealt again from the cards it cannot see; it never reads the real game's seeds or deck order. Each candidate's score is the mean position score (banners, blocks, fragile units, what each side could hit next turn, support, ground gained, objectives, cards) over `ai.la.samples` rollouts that share their seeds across candidates, and the two best get `ai.la.resample` more batches. Every other decision is the heuristic bot's. Settings are system properties (`-Dai.la.samples=4 -Dai.la.resample=2 -Dai.la.threads=1`, weights `ai.la.banner` and the rest in the source). As a policy for both sides: `--policy 'ccnue.results.BotMatch$LookaheadPolicy'`; measured with `BotMatch ... --bot lookahead` (which also reports the time per decision) and `BotStats ... --bot lookahead`; the two bots head to head: `BotMatch ... --bot lookahead --vs 'ccnue.results.BotMatch$BotPolicy'`.
- **Measuring the AI** (cc-ue-core `docs/ai-opponent.md`, "Measuring", 6 Nov 2026): judge a change on 200+ games against each yardstick:
  - `--vs v1`: the frozen first level, which is cautious;
  - `--vs aggressive`: `ccnue.engine.AggressiveBot`, which orders the units nearest the enemy, closes, and battles whenever it can;
  - the current default.

  `BotMatch` prints the score with its 95% interval and a verdict (BETTER, WORSE or UNCLEAR), and the median turns per side. That median is the pace gate; the tournament players' pace is about 14.
- **Safety tests** (each prints ALL OK):
  - `ccnue.engine.NoPeekTest`: the other side's hands and the deck order are swapped, and both bots must choose and score exactly the same;
  - `ccnue.engine.GameCopyFieldTest`: every field of a look-ahead copy equals the original's, by reflection.
- **Two-player Community Grand Battles** (`PLAYERS:2,GBP:MCG` or `GBP:GG`): the heuristic bot plans each turn's two cards with `ccnue.engine.GbPlan`; `ccnue.engine.GbBotTest [games] [--vs random|noplan|bot|all] [--scen …] [--fmt MCG,GG] [--ed 1|2]` plays every Grand Battle scenario both ways and both editions (ALL OK). Notes and results: `docs/gb-bot.md`.
- **`ccnue.engine.QuatreBrasPolicy`** (`engine/test/ccnue/engine`) is such a policy for EPIC21 with Inspired Tacticians: greedy cards, orders, moves and attacks; Leaders of Honor ride from their fixed scenario hexes to a suitable unit; every Inspired Tacticians choice set by `java -D…` properties (listed in its header), e.g.
  `java -Dtac.play=1.0 -Dtac.range=2 -Dit.coup=1.0 -Dit.sig=0.6 -Dit.dog=0.8 -Dit.dogMin=1 -cp $O ccnue.results.Play EPIC21 --games 200 --opts DECK:GMT90,IT6 --policy ccnue.engine.QuatreBrasPolicy`
  (about 2.5 s a game). On its own it wins EPIC21 for the French about 80% of the time, so compare setups by the change in results, not the level. Results of 5 Nov 2026 (1,200 games): project doc `claude/CCN UE IT6 EPIC21 headless results.md`.
- **`ccnue.engine.FoyChoiceTest`** forces the rare choice between Foy's Hold the Line Coup de Main and a Hold the Line Leader card and checks both outcomes (prints ALL OK).
- Per-side policies: decide by `g.decision().side`.

## 4. What the summaries count
- Every roll's purpose (ranged, melee, battle back, first strike, leader check, rally, card, special) and expected hits from the dice: **luck** = hits − expected. Over many random games luck sits near 0 (checked: B014 −0.5, EPIC01 0.0 per 100 dice over 20 games each).
- The faces that could hit come from the engine itself (`Combat.Roll.hitFaces`, recorded where each roll's hits are counted), so expected hits are exact; luck counts the dice's own score, before rules that cancel a hit (Cuirassiers against infantry fire). Leader checks, escapes and rolls at a lone Leader count as leader checks (a hit = the Leader fell). Why the game ended comes from `Game.endReason()` (banners, objective, concession). Checked over 360 random games of every scenario: replayed winner = live winner in every finished game; luck −0.08 per 100 over 54,728 dice; no unmapped roll titles.
- Inspired Tacticians playtest logging, in each summary's `extra.inspiredTacticians`: per side turns, empty-hand turns (side on turn with no Tactician card at its start), Inspired Actions paid / unpaid, Signature Actions, Coups de Main, Leader Bonus Orders, Repositions, Lucky Generals, Death or Glory, Recovers, tucked cards used, card flips; and each Personality card at the end (front, fatigued, discarded, eliminated).

## 5. CCN rules knowledge: where it is
- **The rules as the module plays them:** `docs/rules/rules-src.txt` (built into the in-game rule books: standard, Epic 2/4/6/8, Grand Battles), and the engine itself (`Game`, `Orders`, `Combat`, `Epic`, `GrandBattle`, `Tactics`/`Tactician`, `NationalRules`).
- **Decisions and rulings:** `docs/handover.md` (this repo); project docs `claude/ccn-v6-gmt-tactician-spec.md` (Tactician cards, timings), `claude/ccn-v6-multiplayer-spec.md` (Epic and Grand Battle seats), `claude/ccn-ue-questions-for-borg.md` (open readings).
- **Official sources:** commandsandcolors.net/napoleonics (rules, Grand Battles 1st Edition rules, rules and scenario FAQs, every scenario page); GMT rule books.
- **Scenarios:** `engine/src/ccnue/scenarios/<code>.txt` (board, units, cards, banners, objectives, `rule:` lines) and `<code>.notes.txt` (historical notes).

## 6. Quatre Bras Epic + Inspired Tacticians v6
- **EPIC21 Quatre Bras** (Epic): Wellington's relocation (up to 4 hexes in total before the battle), the Quatre Bras objective (1 British / 2 French, the British hold it from the start), the stream (movement not stopped, melee into or out at -1), the French time pressure (a British Scout card may take a Permanent Victory Banner at the end of the turn). State lines name it "Quatre Bras — 16 June 1815 (EPIC21)".
- **Inspired Tacticians v6** with `--opts DECK:GMT90,IT6` on EPIC21: Kellermann (for Guiton), Foy, Picton (for Kempt) and Alten (for Halkett), Front up. The engine is `Inspired.java`; the rules as built are in its header and in the project doc `claude/ccn-ue-inspired-tacticians.md`. Decisions a policy can vary, with their option strings:
  - Inspired Action, when a Take Command card is issued to a Leader of Honor: `PAY:<TACTICIAN>` or `PAY:TUCKED` (pay), or `UNPAID` (draw at the end of the turn); then the units the effect applies to (SELECT_PIECE, decline to stop).
  - In the Tactician windows (RESPOND): `LOH:SIG:<leader>:<card>:<unit>` (Signature Action), `LOH:COUP:…` (Coup de Main), `LOH:LBO:…` (Leader Bonus Orders), `LOH:REPO:<leader>:-:<leader>` (Reposition), `LOH:DOG:<leader>` (Death or Glory); a cost asks `PAY:…`.
  - Off turn: `LOH:COUP:<Alten>:HASTY_SQUARE:<unit>` among the melee responses; Foy's Hold the Line Leader: `IGNORE_FLAGS <all> COUP` when the decision lists `HOLD_THE_LINE_COUP:<leader>` (the player chooses between it and a Hold the Line Leader card); Death or Glory only in the window right after the Command card.
  - Lucky Generals before a 1-die casualty check: `LUCKY` / `NO_LUCKY`. Recover: `RECOVER:<leader>` / `DRAW` (and with Capable Tactician).
- Random play (`RandomPolicy`) takes Leader Bonus Orders and Repositions far more often than real players and rarely pays for Inspired Actions; use a policy for balance figures.

## 7. Logs for the v5 module (`_v5`)
A UE game as a log of the CCN v5 module (5.1), to step through there. Design: cc-ue-core `docs/legacy-logs.md`; the writer is core's `ccue.vlog`, and CCN's adapter is `ccnue.legacy.V5Export` (in the module, for the automatic `_v5` log beside each autolog).
```
java -cp "$O:$V/*" ccnue.results.V5Log <UE .vlog or .game> <CCN v5 .vmod> [<out .vlog>]   # default: <log>_v5.vlog
```
- The v5 module's own set-up save of the scenario (found in the `.vmod` by its code, e.g. `B001 - Rolica1.vsav`) is the starting state. It is not shipped with UE: the v5 set-ups come to 281 MB.
- Shown on the v5 table:
  - pieces: moves, movement trails, the ordered/moved highlight, Strength, the battled marker, and eliminated pieces on the scoring side's Victory Banner track;
  - combat: the Attacker and Target markers;
  - cards: the deck the UE game used, initialised into the Draw Deck as v5's panel does, then dealt, played to the side's played-card spot, discarded, reshuffled and drawn as in the UE game;
  - turns: the end-of-turn clear.
  v5's own reports cover turns, card plays and discards, and combat (may attack, the dice images and tallies, hits, hits applied); other UE log lines are plain report lines. Tactician cards and v5's scripted widgets (Combat Assist, the dice tray, global properties) are not driven.
- `$V` (VASSAL's lib folder) is needed only for its XZ reader: UE autologs are XZ-compressed.
- Checked (7 Nov 2026), and repeatable with cc-ue-core `tools/vlog/StepCheck.java`:
  - Game_002 (Roliça, 212 actions) stepped in VASSAL with the v5.1 module: 1,110 entries, 0 errors;
  - one computer-vs-computer game in each of the 63 scenarios in both UE and v5:
    - 62 exported with every UE piece matched, and each log reads back cleanly;
    - the 63rd, PD02, was a bot game abandoned at 20,001 actions. It still exported (120,001 entries, within a 1 GB heap).
  - Some v5 set-ups (GG00 Lost Battle) come with the deck already in the Draw Deck; the cards are dealt from there.
  - M504 (Göhrde): the v5 set-up has a British Rocket Artillery unit at hex 2,2 that the UE scenario does not. That is a scenario question, not an export fault.
- Speed: a 400-action game exports in under 4 s, written as it goes (core v0.6.2 and v0.6.3).

## 8. Statistics from posted logs (Mark, 16 Nov 2026)
Players post each game's log (the `.vlog` the module saves by itself) on commandsandcolors.net; the statistics are worked out from those logs by replaying them.
```
java -cp "$O:$V/*" ccnue.results.Stats <log files or folders>... [--csv games.csv] [--out json-folder]
```
- Each log is replayed by the engine; the summary (format `results/1`, as `Play` writes) gives the result, banners, forces, dice and luck per side, and the time played.
- **Times** come from the game's own CCN6T records (`ccnue.results.LogTimes`, from 0.1.155): the whole record in each save and in the log's starting state, which the module keeps current as play goes on, so a log begun by hand for play by email holds them too. Older logs use a `.times` file beside them if there is one.
- **Two players' copies of one game count once** (the same first eight actions): the longest copy is replayed and the times of both are merged, each move keeping its maker's time. Session breaks (a save or log opened to play on) are not counted as play, so play-by-email games give each side's own playing time.
- The CSV is `ccue.results.Summarise`'s columns plus `copies`, `players` (the seats' names from CCN6P), `min_per_turn` and `sessions`. `$V/*` (VASSAL's lib) is needed only for logs saved by VASSAL 3.8 (XZ-compressed).

## Ask an AI (paste mode, #391; cc-ue-core docs/ai-seat.md section 4b)
Any chat AI can play a side, or advise, with no API key and no cost beyond your chat plan. For testing only, never in tournaments.

**Mark's steps (in the module):**
1. Start a game (solo, hot-seat, or against nobody: you play both sides and let the AI decide for one).
2. When the AI's side has a decision (a card to play, usually), open the Ask an AI window (`ccnue.ui.AskAiWindow.show`, as `harness/AskAiCheck` does: it left the More… menu on 19 Dec 2026, Mark: "remove ask an AI from this menu").
3. Type the AI's name in **AI (for the log)** (e.g. "Claude", "ChatGPT", "Gemini"). It is remembered.
4. Leave **Include the primer** ticked the first time in a game (it is unticked after), and press **Copy for the AI**.
5. Open the AI's chat in your browser (claude.ai, chatgpt.com, gemini.google.com, chat.deepseek.com), paste (Cmd+V) and send.
   Keep one chat per game, so the AI keeps the primer and the earlier turns.
6. Copy the AI's whole answer, paste it into **The AI's reply** box and press **Read the reply**. The box below shows what
   it will do: one choice, or its plan for the turn (card, orders, moves, attacks), with its reason.
7. Check it, then press **Play**. A plan plays step by step as the game reaches each step. Retreats, squares, flags,
   First Strike and the other reactions are yours to answer as usual; the plan carries on after them.
8. Next turn: **Copy for the AI** again (the primer is not repeated), paste into the same chat, and so on.

**What you will see:**
- "The game has moved on since the position was copied": copy again before reading the reply.
- "The plan stopped: …": a step the AI wrote cannot be played (a hex it cannot reach, a card it does not hold). Play the
  rest of the turn yourself, or copy again and ask the AI for the rest.
- Each AI move is noted in the chat: "AI advice (Claude): … (its reason)".

**A sample exchange** (shortened):
```
You paste:   == POSITION == … == DECISION == British: play a Command card
             1. Play Scout Center  2. Play Counter-attack  3. Play Fire and Hold  4. Play Probe Left Flank  5. Play Probe Center
             == REPLY == Either answer … CHOICE <number>, or … PLAN …
The AI:      PLAN
             CARD Probe Center
             ORDER 7,2
             ORDER 8,2
             DONE
             ATTACK 7,2 -> 7,6
             ATTACK 8,2 -> 8,6
             REASON Both batteries fire on the French centre before the infantry advances.
```

**For developers:** `ccnue.engine.AiText` (the position, the numbered options, the plan steps and `line()`), `AiReply`
(the reply reader; game-neutral, a core candidate), `ccnue.ui.AskAiWindow`, the primer `engine/src/ccnue/ai/primer_en.txt`
(summarised and credited sources; keep it in step with docs/ai-tactics.md). Tests: `AiTextTest`; UI: `harness/AskAiCheck.java`.

## Bot development (bot thread; cc-ue-core docs/ai-opponent.md, "Direction")
- **Judge a look-ahead change** against the current look-ahead: `java -Dai.la.budget=40 -cp $O ccnue.results.BotMatch 7 --bot lookahead --vs lookahead0` (210 games over the Base Game scenarios; split the scenarios over two JVMs with `--scen`). About 50 s a game when both sides search.
- **Fit the position score:** `java -cp $O ccnue.results.FitEval 30 --out model.txt` (450 self-play games of the first-level bot, a quarter held out; it prints the fit beside the hand-tuned score). Use it with `-Dai.la.model=model.txt`. The first fit (`tools/ai/models/ccn-core-selfplay-1.txt`) predicts far better than the hand score (log loss 0.478 against 0.670) but **played worse** (30 of 84 against the current look-ahead, 12 Nov 2026): not the default.
- **All-seeing development bot:** `--bot allseeing` (sees the other side's hands; never the deck order or the dice). A test tool only, never offered to players (Mark, 12 Nov 2026).
- **Caution dial:** `--bot lookahead:<threat>,<chance>` sets the weights of danger to own units and chances on the enemy's for the measured bot only (default 0.5, 0.3). Balanced 0.4/0.4 played 95 of 208 against the default (46%, UNCLEAR, leaning worse; 12 Nov 2026): after the bot's turn the enemy moves first, so danger is real while chances can still slip away. The asymmetry stays.
- **Results of 12 Nov 2026** against the current look-ahead: successive halving 106 of 196 (54%, UNCLEAR); fitted score 30 of 84 (WORSE); all-seeing 91 of 182 (50%: hidden cards are not the bottleneck); card counting at first level 206 of 420 (neutral, kept as Mark's requirement).
