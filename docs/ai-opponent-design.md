# CCN v6: an AI opponent (design note, 2 Nov 2026)

## What the engine already gives us
- **Every choice is a `Decision`.** There is a small set of kinds: PLAY_CARD, ORDER, ORDER_SECTION, MOVE, COMBAT, RESPOND, IGNORE_FLAGS, RETREAT, LEADER_RETREAT, ADVANCE, BONUS_ATTACK, CHOOSE_CARD, SELECT_PIECE and SELECT_HEX.
  - Each decision lists its legal options.
  - `RandomPlayer` already answers every kind, so a bot only has to answer them better.
- **Games are deterministic.** A game is the scenario plus its actions, with the dice recorded. A bot's moves are therefore saved, replayed and synced online like a human's, and need no special network code.
- **The rules data is ready to use.**
  - `Combat.dice(...)` gives the exact dice for any attacker, target and situation, including terrain, Leaders and cards.
  - `Combat.targets`, `Game.reachable`, `Orders.orderable` and `Orders.remaining` give the legal sets.
- **Missing: a cheap copy of the game state for look-ahead.**
  - Today a copy means replaying the history, which takes milliseconds per hundred actions. That is fine for one-ply checks but too slow for deep search.
  - First job: a `Game.copy()` that clones the pieces, board marks, hands, deck, procs and objectives. `restore()` already copies most of this.

## Recommended approach: a heuristic bot first, then sampled look-ahead
A Commands & Colors turn is a long chain: card, then orders, then moves, then battles, with dice in between. Full game-tree search is impractical. What works in practice is three layers:

### Level 1: heuristic player (first deliverable)
1. **Evaluation of a position (from one side's view).**
   - Victory Banner difference, weighted heavily near the target.
   - Material: blocks, weighted by unit value (Guard and artillery higher, and a unit's last block counts more because it is a banner).
   - Objective control and threat: who can reach or contest each objective hex next turn.
   - Exposure: the expected hits each unit can take next enemy turn, from `Combat.dice` against it from every enemy that could reach.
   - Leader safety, and squares in use against the cards they lock up.
2. **Card choice.**
   - For each card in hand, estimate the best result of playing it: which units it can order, the expected hits from the best battles they could make, the moves to objectives, and the risk.
   - Keep cards for later. Value a Probe or Attack in a section where we are strong, and hold First Strike and Counter-attack.
3. **Orders and moves.**
   - Pick units that can battle with the most expected hits, or reach objectives, or escape danger.
   - Within a unit, choose the destination by evaluating the position after a one-unit move: battle hex, terrain cover, support (adjacent friends), and line of sight.
4. **Battles.**
   - Choose the order of battles and targets to maximise expected banners. Finish weak units first, use Combined Arms and Grand Battery when they add dice, and take ground or break through when the follow-up melee is good.
5. **Responses.**
   - Square: when facing cavalry with more expected hits than the cost of the card.
   - Retire and Reform: when the cavalry melee is likely to eliminate the unit.
   - First Strike: when the expected hits before the melee change its outcome.
   - Ignore flags and retreat paths: toward safety, support and objectives.

This level plays a sensible game and is fast. Expected outcome: it beats random every time and gives a beginner a fair game.

### Level 2: sampled one-turn look-ahead
- At the few decisions that matter most (which card, which set of units to order, which battle first), try each candidate on a copy of the game.
- Play the rest of the turn with the Level 1 policy and sample the dice 20–50 times.
- Score each candidate by the average evaluation after the opponent's best Level 1 reply.
- Unknown cards (the opponent's hand and the deck) are filled by sampling from the cards not yet seen. This is "determinisation": draw a plausible hidden hand each time.

### Level 3: information-set Monte Carlo tree search (optional, later)
- Search over card and order choices at the turn level, with determinised hidden cards, Level 1 playouts and the evaluation function at a cut-off depth.
- Needs `Game.copy()` to be fast, in microseconds.
- Worth it only if Level 2 still loses to experienced players.

## Why not a trained neural network now?
- Training needs millions of games and a fixed rules set. Ours is still growing: Epic, Tactician cards and more nations.
- A trained bot is hard to explain or tune ("why did it do that?").
- The heuristic bot's evaluation function is a good basis for learning later. Self-play can tune its weights automatically (a few dozen parameters) with no network at all.

## How it fits the module
- **Opponent options:** Human (hot-seat or online), AI (style × level), or Card-driven solo, Mark's CDG mode as in the CCA module. The CDG mode is a separate, simpler bot: it plays the card the solo rules dictate and the human resolves its choices.
- **Hidden information:** the AI must not peek. It only reads its own hand, public cards and known discards. The engine already knows what is public.
- **Pacing:** the bot answers with a short delay. Moves are animated like a human's, and each choice can be shown in the log ("AI: Attack Center — 3 units can battle for 5.5 expected hits").
- **Difficulty:** levels plus a "temperature" (sometimes choose the second-best option).
- **Testing:** bot against random and bot against bot over all scenarios, with win rates per side compared to the historical results on commandsandcolors.net. That comparison also flags scenario setup errors.

## Mark's decisions (2 Nov 2026)
- **Two uses:**
  - The AI is a solo opponent.
  - It is also a stand-in seat when an online player drops. It must be able to take over mid-turn, including the defender's choices, and see only that player's own hand.
- **Trained on competitive games.**
- **Several opponent styles.**
- **Three standard opponent kinds:**
  - Human (hot-seat or online).
  - AI (style × level).
  - Card-driven solo (CDG), kept as its own mode, as in the CCA module.
- **Training data:** the games already collected for the CCN Dashboard reports are used:
  - tournament logs (OT, MT and IC; Standard v3/v4/v5 and Epic);
  - CACCN league logs (856 unique vlogs, 288 matched to games).
  - The existing log readers (`analyse_std.py`, `analyse_v3.py`) already extract cards, rolls, targets and banners. The training converter extends them to full positions and choices.
- **Stand-in mid-game:** only when both players agree. This is never automatic.
- **The AI explains its choices in the log**, for example "AI: Attack Center — 3 units can battle for 5.5 expected hits; holds First Strike".

## Learning from competitive games
**Sources:**
- VASSAL logs and saves of tournament games (MT/OT/IC on commandsandcolors.net) and league games (CACCN, CCA league).
- Once players use v6, its own game records. These are exact: every card, order, move, target and die.

**Converter (v5 to v6):**
- The logs are replayed through VASSAL.
- At each step, record the board position and what the player chose: card played, units ordered, destinations, targets, responses.
- Map these onto v6 decisions using the same position-to-hex code as the scenario converter (`tools/scen`).
- Positions that don't map cleanly are dropped, not guessed.

**What the games train:**
1. **Evaluation weights.** Fit the evaluation so that it predicts who went on to win from each position. This is a few dozen numbers, cheap and explainable.
2. **Policy priors.** A model of "what a strong player does here" at each decision kind: card choice, which units to order, target choice. The bot uses it to rank candidates. The look-ahead (Level 2/3) then checks the top few, so the bot does not copy mistakes blindly.
3. **Self-play refinement.** Bot-against-bot games over all scenarios tune the weights further and expose weak spots.

**Measures:**
- How often the bot picks the card or target the human picked (held-out games).
- Win rate against earlier versions.
- Per-scenario side balance compared with the ccn.net results.

**Consent (proposal):**
1. **v6 games: a notice on first start, with an opt-out.** (Decided 2 Nov 2026, in line with how Board Game Arena works.)
   - The first-start notice and the module terms say that game records may be used to train the AI opponent, without names or chat.
   - A Preferences switch, "Don't use my games for AI training", is off by default and can be changed at any time.
   - The game record carries each side's setting. If either player opted out, the game is not used.
2. **Past Dashboard games: used anonymised, with no waiting period.** (Decided 2 Nov 2026.)
   - The games are public: they were shared as part of the league and the tournaments.
   - Training uses them with names and chat removed.
   - A line on C&C.net's privacy or Dashboard page says so.
   - A player may opt out of having their own performance shown publicly on the Dashboard. Their games still go into training without their name, because nothing there identifies them.
   - Learned style groups must each contain at least 5 players, so that no style describes a single person.
3. **Named styles ("plays like X")** only with that player's written permission.
4. **The stored training set holds no names.** Each player gets a random id. The name-to-id key stays with Mark, so opt-outs can still be removed.
(Not legal advice. UK GDPR treats online handles as personal data, which is why names are stripped and opt-outs are honoured.)

## Opponent styles
Each style is the same engine with different evaluation weights and priors.
- **Balanced:** the default, trained on the strongest players' games.
- **Aggressive:** values hits and banners now over unit safety; presses melee and Take Ground; spends cards fast.
- **Methodical:** values formation, support and terrain; holds good cards; waits for the enemy to come on.
- **Objective hunter:** heavy weight on objective hexes and exits; plays to the scenario's victory conditions.
- **Historical:** per-scenario leanings from the battle notes (for example, an Allied side at Austerlitz that attacks the French right as the historical plan did).
- **Learned styles:** groups of real players found by grouping playing patterns (card timing, aggression, cavalry use). These are shown under descriptive names, never player names unless agreed.

Strength levels (Level 1/2/3 and "temperature") are separate from style. The result is a grid such as "Aggressive, Level 2".

## Effort estimate
1. `Game.copy()` with tests: 1 day.
2. Level 1 heuristics for all decision kinds: about 4–6 days, then tuning against the 15 scenarios.
3. Level 2 look-ahead: 2–3 days.
4. UI (opponent choice, AI thinking indicator, log explanations): 1 day.
5. v5 log converter and training pipeline: about 5–7 days, then training runs.
6. Styles (weight sets and grouping by playing pattern): 2–3 days once training works.

## Level 2 as built (6 Nov 2026)
`LookaheadBot` (`engine/src/ccnue/engine`), with `GameCopy` as the cheap copy of a game the first section asked for (a deep copy of every field, about 50 µs; only when no rules procedure is in progress, which is the case at the card, order, move and combat decisions). It follows the Level 2 plan: candidates at the decisions that matter, the rest of the turn by the Level 1 policy on copies with sampled dice and a sampled hidden hand, scored by a position evaluation. Two things found on the way: scoring after the opponent's sampled reply turn (the plan's "after the opponent's best reply") was no better than a static score of the position at the end of the bot's own turn and twice as slow, so the static score counts what the enemy could hit next turn instead; and a candidate set drawn only from the heuristic's own favourite moves gives the search nothing new to find, so each unit also offers the best hex to strike from and the hex nearest the enemy. The measurements are in the pull request that added it (`docs/run-kit.md` says how to repeat them).

## Open questions for Mark
- None at present.
