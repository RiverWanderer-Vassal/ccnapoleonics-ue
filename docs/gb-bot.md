# The computer opponent in two-player Community Grand Battles

Mark, 11 Nov 2026: "do add a bot for the community Grand Battles 2 player game".

## What the format is
A Grand Battle scenario (GB01, GX01, GX02: the 26-hex board) chosen with **2 players** plays one of the two Community formats (chooser: Players 2, Format):
- **McGilchrist's two boards** (`PLAYERS:2,GBP:MCG`, `TwoBoards`). The six sections form two boards of three. The CIC plays a hand card and a Courier Rack card, one on each board, and says which goes where.
- **GG's three wide sections** (`PLAYERS:2,GBP:GG`). The board plays as an EPIC battlefield under the EPIC two-player rules (`Epic`). The hand card and the rack card may not be two Section cards for the same section. A Tactic card orders in one section the player chooses, not the other card's.

There is one seat a side (the CIC), so the 8-player machinery does not apply:
- Corps Commanders' hands, the CIC's hand-out, the initiative roll and the Community hand limit (`GrandBattle.on` is 8 players only; `CorpsLimitProc`) do not apply.
- The Square Track takes its card from the CIC's hand, as in EPIC.

**Editions.** Both formats are built on the 2025 rule book. The chooser shows no edition for them, so a game from the chooser is always 2nd edition. The engine still accepts `GB1` with them (it logs the EPIC 1st edition), so the tests play both.

## What stopped the computer before
The heuristic bot already answered every decision of these games. Against random play it won all 24 games of a first check, with no stalls or refusals. Three things made it a poor opponent:
1. **Which card goes on which board** (McGilchrist) was its largest random fallback: 358 of 7,516 choices in 12 games.
2. **Cards were judged one at a time.** The hand card was picked as if it were the only card, and the rack card on its own. Neither choice looked at the other card, the board each would go on, or whether both cards would order the same units.
3. **The wide board.** Far from the enemy, a unit's best battle is worth nothing to the standard bot. The bot then saw nothing in cards that bring units up, played flat-valued cards (Counter-attack, Élan) instead, and declined to order units forward (its order threshold).

The chooser offered no computer opponent for Grand Battles.

## How it plays now (`GbPlan`, inside `HeuristicBot`)
A **turn plan** answers the four decisions the format adds. Every other decision (orders, moves, battles, reactions, Tactician cards) is the standard bot's.
- **Hand card:** the bot tries every hand card with every rack card the rules let go with it. It tries every placing of each pair: each board on McGilchrist's boards, each section for a Tactic card on GG's. It plays the hand card of the best pair.
- **Rack card:** the best partner for the hand card actually played.
- **Boards** (McGilchrist): the better of the two ways round.
- **Section** (GG Tactic card; McGilchrist Force March): the best section, given where the other card orders.

A plan's worth is the units its two cards could order. Each unit counts once, given to the card it is worth more to; a unit on the line between McGilchrist's boards may go to either. The worth comes from the standard bot's unit potential: the expected hits of its best battle now or after a move, getting out of danger, and objectives. By card:
- **Section cards:** that many units of their section, on their board.
- **Tactic cards:** up to four units of their troop type in their board or section, at the standard bot's weights:
  - Fire and Hold: not next to the enemy;
  - Give Them the Cold Steel: only next to it.
- **Take Command:** the best Leader and the units around him.
- **Counter-attack:** the other side's last card, mirrored. That card was played face up; with nothing to copy, Counter-attack is worth nothing.
- **Élan:** about two thirds of the hand in units of its board or section.
- **Rally:** the damaged units in its board or section.
- **The rest** (First Strike, Short Supply): the standard bot's fixed worth.

**Closing the distance** (two-player Grand Battles only): beyond 3 hexes from the nearest enemy unit, each hex a unit can close is worth 0.12, both to its order and to its move (`-Dai.gbApproach`).

**Mother Russia flag:** the bot now answers it (infantry, then artillery, light, Cossacks, works). It was a random fallback in every format.

**Unchanged:**
- Standard and EPIC games: the plan and the approach term are off outside two-player Grand Battles.
- "Computer (Stronger)": in these games it plays as Standard does. The look-ahead searches only standard two-player games, as for EPIC.

## Safety
- **Only legal choices.** The plan only ever answers with a card from the decision's cards or an option from its options. Its own rules (which rack cards go with a hand card, which sections a Tactic card may take) are used only to judge plans, never to build an answer. If an answer were refused, `HeuristicBot.choose` would fall back to a random legal one; the tests count any refusal as a failure.
- **No peeking.** The plan reads the side's own hand, the Courier Rack (face up), the battlefield and the other side's last card (played face up). `NoPeekTest` now also plays GB01, GX01 and GX02 in both formats. At each position checked, it swaps the other side's hand and both decks for others from the unseen pool. The positions include the plan's own decisions. Both bots must choose the same action with the same reason.

## Tests (11 Nov 2026)
`ccnue.engine.GbBotTest` covers every Grand Battle scenario (GB01, GX01, GX02), both formats and both editions, with the bot on each side.

Results with one game per scenario, format, edition and side (24 games a line):

| Opponent | Games | Bot's score | Stuck | Refused | Replays differ | Random fallbacks | Median turns a side |
|---|---|---|---|---|---|---|---|
| Random play | 24 | 24 won (100%, 95% interval 86–100%); 6/6 in each format and edition | 0 | 0 | 0 | 0 of 13,395 | 24 |
| Itself | 24 | 12–12 (each format and edition 3/6) | 0 | 0 | 0 | 0 of 41,956 | 39 |
| The bot without the plan (yardstick) | 24 | 16–8 (67%, 95% interval 47–82%; GG 1st 3/6, GG 2nd 4/6, McGilchrist 1st 5/6, 2nd 4/6) | 0 | 0 | 0 | 0 (the yardstick: 415 random board choices) | 36 |

**The yardstick over 72 games** (three per scenario, format, edition and side): the bot with the plan won 49–23. Its score was 68%, 95% interval 57–78%, so it is BETTER. It gained most on McGilchrist's boards (29 of 36), where the old bot placed the cards at random. On GG's sections it won 20 of 36: 12 of 18 in the 2nd edition, 8 of 18 in the 1st. There were no stalls, refusals or replay differences.

- **Refused** counts every action from either bot that the engine refused. A refusal would be a rule breach, and there were none.
- **Replays differ:** each finished game was replayed from its history and gave the same log.

**Other tests, 11 Nov 2026:** all passed.
- NoPeekTest: ALL OK. 288 positions, 192 of them in two-player Grand Battles, 140 of those at the plan's decisions; 0 different choices.
- GrandBattleTest, TwoBoardsTest, CatchUpTest, MultiplayerTest and EngineTest.
- `tools/dev_build.sh`.

Run: `java -cp <classes> ccnue.engine.GbBotTest 1 --vs random` (or `bot`, `noplan`, `all`). A bot-against-bot game takes about a minute.

## Limits
- **No look-ahead.** The plan judges what the cards could order now; it does not play the turn out.
- **No cards held back.** The best pair is played now, even if a better pair could come next turn.
- **The two-card plan applies only to two-player Grand Battles.** EPIC with two players plays the same card rules (`Epic`) and could use it next. Four-player Grand Battles (McGilchrist's sub-commander) have no computer seat.
- **The approach term is simple.** It counts hexes to the nearest enemy unit and ignores terrain on the way and the shape of the line. Bot-against-bot games run longer than human games.
- **The Courier Rack is judged only for this turn.** The bot does not weigh what its choice leaves on the rack for the opponent.
- **Core:** the plan is game-only (CCN's cards and sections). The seam it uses, a turn's cards judged together with each unit counted once, is a possible core candidate if CCA's EPIC Ancients bot wants the same.
