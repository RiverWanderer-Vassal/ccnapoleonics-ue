<!-- Design by Fable for the bot thread, 18 Nov 2026: an independent proposal, not yet reviewed or built. -->
# CCN Stronger bot: whole-turn (formation) planning — design

Independent design, 18 Nov 2026. Read-only review of `ccnapoleonics-ue` at 0.1.178 (core pinned v0.10.1).
Nothing here has been built or measured; every number marked "estimate" is one.

## 1. Diagnosis: why the bot orders five and moves none

The fault is structural, not a weight. Three facts from the code:

1. **The rollout continues with a unit-at-a-time policy.** `ccue.ai.Lookahead.rollout` applies one candidate, then
   plays the rest of the turn with `Adapter.rolloutPolicy` = a fresh `HeuristicBot` (`LookaheadBot.java:144`).
   `HeuristicBot.move` (`:569`) moves each unit only if `hexValue` there beats standing by `W_MOVE_GAIN`, and
   `hexValue` (`:532`) subtracts danger for that unit alone. So the candidate "unit A steps into contact" is always
   scored in a world where B, C, D stay back: A stands alone in reach, and `eval` charges it `threat`. The coordinated
   world (all five go, two attacks land on one target, everyone ends supported) is never sampled by any candidate.
2. **The differences are below the noise.** A single step changes `eval` by a few tenths of a block; the dice in the
   rest of the turn move it by several blocks; 12 rollouts per candidate (`deeper(3)`) cannot separate them, so
   "moves done" (no risk term at all) wins ties.
3. **The plan term rewards each unit separately.** `BattlePlan.score` (`:112-118`) gives `W_ATTACK * (4-d)/4` per
   unit. One unit walking forward alone earns as much as one of five walking forward together: piecemeal advance is
   what that term asks for. That is consistent with the Campo Maior result (faster, and it lost), though 3/8 against
   7/8 is far too few games to lean on.

So more eval terms or more samples will not fix it (and `scoreAhead`, `scoreFlags`, `lastBanner`, `onStandard`
all measured neutral or worse). What has to change is **what the rest of the turn looks like inside a rollout**,
and **what "forward" means for a group**.

## 2. The idea in one paragraph

Build a few whole-turn plans at the first ORDER decision of the turn. A plan is a scripted order list and move
list (deterministic: no dice in those phases, so it is verified legal on a scratch copy) plus an adaptive strike
list. Score the plans against each other by rollouts on common seeds, with the opponent's reply turn played out.
The winning plan then does two things for the rest of the turn: **(a) it becomes this side's rollout policy** in
the existing per-step search, and **(b) its next action is a candidate with a margin in its favour**. The per-step
search stays in charge and can deviate, but each step is now judged in the world where the formation carries on
together. This is policy improvement over a formation policy instead of over a one-unit policy. A small
stateless "operation" layer above it (mass, then assault) decides which plans are generated against a fortified
objective and replaces the per-unit posture reward with a quorum reward.

Hierarchy: `Operation` (strategy: where, and mass or assault) → `TurnPlan` (formation: who goes, where, who
strikes what, in what order) → existing per-step search (unit) → `HeuristicBot` (reactions, fallback).

## 3. Data structures (all game-side, package `ccnue.engine`)

```java
/** One whole turn for one side on the card already played. Immutable once built. */
final class TurnPlan {
  enum Intent { BASE, ASSAULT, ASSAULT_OBJECTIVE, FIRE, STAGE, WITHDRAW }
  final Side side; final int turn;            // g.turn() it was made for
  final Intent intent; final String why;      // "assault on the Line at 7,5: 3 units, 4.1 expected hits"
  final List<Integer> orders;                 // unit ids, in order
  final List<Step> moves;                     // execution order (front first, vacated hexes respected)
  final List<Strike> strikes;                 // execution order; adaptive (skipped when no longer legal)
  final Hex focus; final int focusId;         // the target unit / objective hex, or null / -1
  double value, se; int samples;              // filled by TurnPlanner
  static final class Step   { final int id; final Hex to; }
  static final class Strike { final int id, targetId; final Hex at; final boolean melee, finisher; }
}

/** Plays a TurnPlan for its side; everything it does not cover is the first level's. One instance per rollout. */
final class PlanPolicy implements ccue.ai.Bot<Game, Action> {
  PlanPolicy(TurnPlan plan, HeuristicBot base);
  public Action choose(Game g, Random r);     // by decision kind, reading the game's state, never an index
  public String reason();
}

/** Builds candidate plans (no dice, no hidden cards). */
final class Formations {
  static List<TurnPlan> plans(Game g, Side me, HeuristicBot gen, Operation op, int max);   // 4-8 plans
  static List<Focus> foci(Game g, Side me, List<Piece> orderable, int k);
  static TurnPlan assault(Game g, Side me, Focus f, List<Piece> orderable, int maxOrders, HeuristicBot gen);
  static TurnPlan base(Game scratch, Side me, HeuristicBot gen);       // the first level's own turn, recorded
  static TurnPlan tidy(Game g, TurnPlan p, HeuristicBot gen);          // weak units out of contact (section 6.2)
  static final class Focus { Piece target; Hex hex; double mass, killP, value; List<int[]> slots; }
}

/** Scores plans by rollouts and keeps the turn's winner. */
final class TurnPlanner {
  TurnPlanner(LookaheadBot owner);
  TurnPlan live(Game g, Random r);            // the cached plan for g.turn(), or plan now; null when not worth it
  void score(Game g, Side me, List<TurnPlan> plans, long base);   // common seeds, successive halving
  double rollout(Game g, Side me, TurnPlan p, long seed);         // sample, play plan, reply turn, eval
}

/** The multi-turn intent against an objective, read from the position each turn (no stored state). */
final class Operation {
  enum Phase { NONE, MASS, ASSAULT }
  final Phase phase; final Hex objective; final Board.Flank section; final List<Integer> force;
  static Operation read(Game g, Side me, BattlePlan bp);
  double score(Game g, Side me);              // the quorum term (section 6.3)
}
```

`PlanPolicy.choose` by kind (state-based so it survives a deviation by the search or a dice upset):
- `ORDER`: the first id in `plan.orders` that is in `d.pieces` and not `ordered`; when none is left, `base.order`
  only if it finds potential above `W_MIN_ORDER`, else `ORDERS_DONE`.
- `MOVE`: the first `Step` whose piece has `moved == 0 && !moveDone` and whose `to` is in `g.reachable(p)`; a step
  whose hex is no longer reachable is dropped (that unit stands); then Leaders by `base.move`'s Leader block;
  then `MOVES_DONE`. Units ordered but not in the plan (a deviation) get `base.move`'s choice.
- `COMBAT`: the first `Strike` whose attacker has not battled and whose `at` is in `Combat.targets(g, p)` with
  `HeuristicBot.dice(...) > 0`; when the focus is gone or out of reach, `base.combat(g, d)`; then `COMBAT_DONE`.
- Everything else (RESPOND, RETREAT, ADVANCE, BONUS_ATTACK, IGNORE_FLAGS, Tactician windows): `base.choose`.
  Version 1 leaves take-ground and bonus attacks to the first level in rollouts and in the real game alike, so
  the two agree.

## 4. Generating plans cheaply

At the first ORDER decision the card is played (Élan's roll included), so `d.pieces` and `d.max` are known.
Generation works on **one scratch copy** (`GameCopy.copy` + `redeal`, so nothing it reads can depend on the real
hidden cards) and uses only the engine's own queries: `g.reachable(p)`, `HeuristicBot.dice` (= `Combat.diceVs`),
`canBattleAfter`, `hitP`, `threat`, `threatAhead`, `support`, `terrainCover`, `flagsIgnored`.

**Order legality without re-deriving card rules:** apply each `ORDER` to the scratch copy and re-read the
decision; a unit is orderable only while it is still in `d.pieces`. Multi-section cards, Élan's arm counts and
Take Command then need no special code. Same for moves: apply each `MOVE` to the scratch copy in sequence, so a
later unit's `reachable` sees the hexes earlier units vacated or took. A plan that fails to apply is discarded.

**Foci** (`Formations.foci`): for each enemy unit `t` within reach, collect every orderable unit `u` and hex `h`
(its own or reachable, with `p.moved` set to the path length as `hexValue` already does) from which `u` may battle
`t`. `mass` = sum of the best `dice * hitP` per unit, over the best `maxOrders` units; `killP` = normal
approximation of P(hits >= t.blocks); `value = W_BANNER * killP + mass - 0.3 * battleBack - firstStrikeRisk`,
+1 if `t` stands on an objective, +0.5 if `flagsIgnored(t) == 0` and its support is below 2. Keep the top 2
(3 under a momentum card). Cost: units x reachable hexes x enemies within 4, a few thousand `dice` calls
(estimate 5-20 ms; measure it first, see Risks).

**Plan set** (4 to 8, de-duplicated by their order+move lists):
1. `BASE`: the first level plays order and move on the scratch copy; record what it did. Always present: it is
   the anchor, and when it wins nothing changes.
2. `ASSAULT` on focus 1, 3. `ASSAULT` on focus 2 (section 6.1).
4. `FIRE`: every ordered unit takes its best standing or move-and-fire shot from the hex of least `threat`;
   nobody ends adjacent. The "harass" alternative, so an assault has to beat it.
5. `ASSAULT_OBJECTIVE` / `STAGE`: only when `Operation.phase` says so (section 6.3).
6. `WITHDRAW` variant of the best-prior plan when `tidy` had to give up an attacker to pull a weak unit out.
7. Under Bayonet Charge, Cavalry Charge, Élan, Counter-attack, La Grande Manoeuvre, Force March: an `ASSAULT`
   variant with **every** available order committed to one focus and its neighbour (the all-in plan).

A plan that brings fewer than two units to bear on its focus is not generated as `ASSAULT` (it is what `BASE`
already does).

## 5. Scoring plans

`TurnPlanner.rollout(g, me, plan, seed)` is a 30-line loop of the same shape as `Lookahead.rollout`:
`c = adapter.sample(g, me, rr)` (copy + redeal), then play with `PlanPolicy(plan)` for `me` and a fresh
`HeuristicBot` for the other side until `turn > turn0 + REPLY`, then `adapter.eval(c, me)` plus
`Operation.score`. It is game-side because core's loop takes one policy per side for all candidates; it is a
**possibly-core** piece (a `ccue.ai` "score policies instead of actions" entry) and should go on core's
`docs/seeding.md` candidates list by PR once it has earned its place here.

- **Whole plans, not steps.** 6 plans x 12 samples = 72 rollouts for the whole turn, against the present
  38-114 per *decision* over 8-15 decisions.
- **The opponent's reply is played** (`ai.plan.reply`, default 1). This is the honest price of ending the turn
  with a weak unit in contact or a lone unit forward: the sampled opponent actually attacks it, and the banner
  is actually lost, instead of `threat` charging half a banner at weight 0.5. It also runs the engine's
  start-of-turn objective scoring before `eval`, which matters in every fortified-objective scenario. `reply=1`
  was dropped for the per-step search on 16-60 games and the doc lists it for re-test; here it costs 72
  two-turn rollouts a turn, not thousands. **Caveat:** the reply is played by the passive first level, so
  punishment is understated; arm O in section 8 measures whether it earns its time. If it does not, fall back
  to `reply=0`.
- **Common seeds and successive halving:** all plans get 4 rollouts on the same seeds, the better half 4 more,
  the last two 8 more (the scheme of `Lookahead.halve`). Keep the paired difference and its standard error
  between the winner and `BASE`.
- **The gate:** the turn is plan-led only if the winner beats `BASE` by more than `ai.plan.gate` standard
  errors of the paired difference (default 1.0). Otherwise `live` = null and the turn is today's search,
  action for action. This keeps ordinary turns exactly as measured today and bounds the downside.
- **Cost (estimate):** a one-turn rollout is about 5 ms today (190 ms for 38); with the reply about 10-12 ms;
  72-96 rollouts = about 1 s on one thread, less with `ai.la.threads`. Count rollouts, never clock time, so
  games replay.

## 6. The specific mechanisms

### 6.1 Coordinated assault (`Formations.assault`)
1. **Slots:** melee slots = hexes adjacent to the focus that are empty or held by an orderable unit; fire slots =
   hexes within range with `dice > 0`.
2. **Assign** greedily by marginal gain, using the engine's dice at the real path length:
   - *Soften first:* artillery and infantry that can fire at the focus without moving (no battle back; the
     autopsy's 6:1 into a softened target against 3:1 into a fresh one). Artillery adjacent to a melee attacker
     is marked for Combined Arms (`Combat.combinedArmsCandidates`).
   - *Cavalry on infantry* only when `dice > 0` after the terrain, the target is not already in square, and at
     least one infantry or artillery strike on the same target follows it (the square exploited; `adjust`'s
     `follow` logic lifted from `HeuristicBot:638`). Cavalry goes to the slot adjacent to at most two enemy units.
   - *Infantry melee* by `dice * hitP - 0.3 * battleBack + 0.15 * cover(slot)`.
   - Stop adding attackers when expected hits reach `t.blocks + 1`; spare orders go to the second focus or to
     support.
3. **Support fill:** each remaining order goes to the hex that raises `support` of the front units to 2 (so they
   ignore a flag), preferring cover and hexes not adjacent to the enemy. A Leader with spare order joins the
   front unit most exposed to flags.
4. **Move sequence:** topological order on "A's destination is B's present hex" (B first), then nearest the
   enemy first. This is `frontFirst` done at plan level instead of by making units wait.
5. **Strike sequence:** ranged fire on the focus; then Combined Arms; then, if `holds(FIRST_STRIKE)` is above
   0.25, the melee attacker that can ignore a flag first; then cavalry on infantry (forces the square); then
   infantry melees by falling expected hits; **the finisher last**: the cavalry unit with a bonus attack to
   follow, or the infantry that should take ground onto an objective. Double attacks are thereby valued for what
   they are: the rollout sees the kill chance of the pair, not each attack alone.
6. **Cavalry follow-up:** the finisher is the unit whose breakthrough hex has `threat < blocks - 0.5` and a
   second target in reach; version 1 leaves the ADVANCE and BONUS_ATTACK answers to the first level.

### 6.2 No weak unit left in contact (`Formations.tidy`, and the reply rollout)
- After a plan's moves are placed on the scratch copy, list own units with `HeuristicBot.weak(p)` and
  `distEnemy == 1`, or `threat + threatAhead >= blocks - 0.5`.
- If the unit is ordered or an order is spare: give it a `Step` to the reachable hex of least
  `threat + threatAhead` (ties: support, cover), and a shot from there if it has one. It moves **last** only if
  it does not block a front unit, otherwise first.
- If no order is spare: emit **two** plans, one with the weakest attacker's order given to the withdrawal and one
  without, and let the rollouts with the reply turn choose. Rank, never forbid: a 1-block unit holding an
  objective or screening a battery may be right to stay.
- No new eval term. The reply rollout is what prices the exposure; `BotReview`'s `exposed` counter is the test.

### 6.3 Fortified objectives: mass, then assault together (`Operation`)
One card orders two to four units, so "together" is a multi-turn matter and a one-turn plan cannot supply it.
`Operation.read` is a pure function of the position (it must survive a reload, a stand-in taking over, and
`AiCasesTest` starting mid-game):
- **Objective:** for a side with `scenario.turnStartObjectives` it does not hold (or `BattlePlan` phase
  objectives), the objective cluster with the best ratio of own blocks within 4 hexes to defender blocks within
  1 hex weighted by `1 + terrainCover/2`. `NONE` when the side holds its objectives or has none.
- **Force:** own non-artillery, non-weak units in that section or on its boundary.
- **Quorum distance** `dq`: the third-smallest distance from a force unit to the nearest defender (second
  smallest if the force is three units).
- **Phase:** `ASSAULT` when at least three force units are within strike reach of the defenders
  (`dist <= moveBattle + 1`, or 3 with Bayonet Charge / Force March in hand) **and** the hand can carry it
  (`HeuristicBot.sectionCards(g, me, objective) >= 2`, a momentum card counting double); else `MASS`.
- **Plans generated:** `MASS` adds `STAGE` (rear force units first, to hexes exactly 3 from the nearest defender,
  or 2 in cover, of best mutual support and least `threatAhead`; artillery to range with a shot at the
  defenders; nobody enters range 2 in the open). `ASSAULT` adds `ASSAULT_OBJECTIVE` (focus = the defender on or
  beside the objective with the best `Focus.value`; at least `min(3, orders)` units into battle this turn, else
  not generated; finisher = infantry that takes ground onto the objective).
- **The quorum term** `Operation.score`, replacing the per-unit closeness for the force:
  `W_Q * (4 - min(4, dq)) / 4 * forceSize` for the formation as a whole, minus `W_PIECE` for every force unit
  nearer than `dq - 1` in the open while the phase is `MASS` (a unit ahead of the quorum earns nothing and
  costs). In `ASSAULT`: `W_CONTACT * min(n, 4)^2 / 4` for `n` force units adjacent to defenders, so the third and
  fourth units into contact are worth more than the first.
- The same quorum rule should replace `(4-d)/4` per unit in `BattlePlan.score`'s `ATTACK`/`ADVANCE` branch
  (`BattlePlan.java:112-118`): use `max(d, dq)` for the section. This is a six-line change and the first thing
  to try against Campo Maior on its own (arm P).

## 7. Fitting it into the code

All behind `public boolean turnPlans` on `LookaheadBot` (off by default; `stronger()` unchanged until measured).

| Where | Change |
|---|---|
| `LookaheadBot.choose` (`:118`) | Before `search.choose`: if `turnPlans` and the decision is a searchable ORDER, MOVE or COMBAT of this bot's side, `live = planner.live(g, r)`. Cached by `(g.turn(), side)`; dropped when the turn changes. No cache (reload, a case test) = plan now from the present state, taking units already ordered or moved as given. |
| `Adapter.rolloutPolicy(Side s)` (`:144`) | `live != null && s == live.side ? wrap(new PlanPolicy(live, base)) : wrap(base)`. Core calls it once per rollout, so each rollout has its own instance; `TurnPlan` is immutable, so threads are safe. |
| `LookaheadBot.candidates`, ORDER (`:189-222`) | Add the plan's next order if it is not among the top `CANDS`; offer "orders done" when the plan's list is exhausted. |
| `LookaheadBot.candidates`, MOVE (`:223-274`) | Add the plan's next `Step` (why: "... (plan: assault on X)"); skip the `frontFirst` wait for plan units, whose sequence already handles it. |
| `LookaheadBot.candidates`, COMBAT (`:275-289`) | None: every legal battle is already a candidate. The gain is in the rollout continuing with the plan's strikes. |
| Choice with a margin | In plan-led decisions call the public `search.score(g, me, cands, base)` and take the plan's candidate unless another beats it by `ai.plan.margin` (default 0.4 blocks). Core's `Candidate.prior` is carried but never used by `Lookahead`; a "prior blend" there is the possibly-core version of this (principle 4 of the core doc). |
| `Adapter.eval` (`:145-149`) | Add `Operation.score` when `turnPlans`; `BattlePlan.score` gets the quorum rule. |
| `reason()` | "follows the plan: <plan.why> [plan 6.2, base 4.9, n=16]"; the hidden reason log (#449) then shows the formation intent each turn. |
| Fallback | Unchanged: any exception in planning sets `live = null` and the turn is today's search; an illegal scripted action in a rollout is an abandoned rollout (counted), and in the real game core's refused-answer path falls to the first level. |

**Hidden information.** Generation reads the board, the bot's own hand (`sectionCards`) and public counts
(`holds`). Every scoring rollout starts from `Adapter.sample` (`GameCopy.redeal`), the reply turn's card comes
from the re-dealt hand, and the plan is one policy for all samples (it cannot be tailored to one deal). No class
here touches `g.hands.get(other)` or the deck. Add to `NoPeekTest`: with the hidden cards swapped for another
legal deal and the same `Random`, the chosen plan, its value and every action of the turn are identical. The
all-seeing development bot keeps its own path (`allSeeing` in `Adapter.sample`).

**Card step (second stage, not version 1).** At PLAY_CARD the plan does not yet exist, so a momentum card is
still valued by unit-at-a-time rollouts. Fix: a `LazyPlanPolicy` that, on its first ORDER decision inside a
rollout, builds the top-prior plan (no scoring) from the rollout's own state and follows it. It needs no
knowledge of which card the candidate played and handles Élan's roll naturally. Costs one generation per
rollout, so it depends on generation staying under about 2 ms; measure before building.

## 8. Measurement

The standard: paired games against an A/A control on the same seeds and build, mean paired difference with its
standard error; clean (0 stuck, 0 fallbacks, 0 rejects, abandoned rollouts no higher than control); pace.

**Harness changes (test tree only):** letters in `Factorial.ALL` and the `meL` line (`Factorial.java:~97`):
`M` plan as rollout policy, `N` plan candidate with margin, `O` reply-scored plans (off = `reply=0`), `P` quorum
posture. `BotReview --level plan`; add two counters to `BotReview.measure`: momentum-card turns with no move,
and assaults by number of units battling the same target. A `tools/ai/paired.py a.csv b.csv` joining on
scenario, side, seed if the paired sum is still done by hand.

**Step 0, before any strength run (half a day):**
- `PlanSoak`: in a few thousand positions from self-play, generate every plan and apply its order and move
  script on a copy: 0 refused actions. Time generation and one scored turn.
- Cases: a new case from cc-ue-issues #18 (Élan: five ordered, at least three must move or battle) and #19 (idle
  cavalry), plus one weak-unit-in-contact position from the review picks; all existing `ai-cases` still pass.

**Step 1, mechanism counters (cheap, low noise; `BotReview`, about 200 games, same seeds as a control run):**
passive turns, wasted orders, exposed losses (1.6 a game now), momentum turns with no move, double attacks.
These are the direct targets and move far more per game than the win rate does. If they do not move, stop.

**Step 2, strength (Core scenarios):** A/A control, then M, MN, MNO against the current Stronger, single search
first (cheaper), then at `deeper(3)`. 120 paired games has a standard error near 0.06, which can only see
effects above about 0.12; run **480 paired games** (four seed blocks: `--seeds 100000 ...`) for about 0.03.
Keep rule, set now: paired difference not below -1 SE, **and** the Step 1 counters improved, **and** the pace
no slower. Adopt on strength alone only above +2 SE on fresh seeds.

**Step 3, the stall set:** MM12, SS01, PS04, B007, B008, WO03, EA02, LC02, MB04, MD08; 8 seeds x 2 sides; cap
150 rounds (a capped game scores a half). Report per scenario: median rounds, share over 40 rounds, and the
**attacker's score against the attacker's own baseline** (the lesson from Vimiero). Arms: control, P alone,
MNO, MNOP. Pass: median rounds down by a third or more with the attacker's score not below its baseline by more
than 1 SE. Then re-run the core set with P on to check it costs nothing where there is no fortified objective
(`Operation.NONE` should make it a no-op there; verify by identical games).

**Then:** Mark's playtests on Roliça and Czarnowo, and a `BotReview` batch for his comments.

## 9. Smallest first version worth testing

**Arm M alone: `TurnPlan`, `PlanPolicy`, `Formations` with `BASE` + `ASSAULT` (two foci) + `FIRE` + `tidy`,
`TurnPlanner` with `reply=0`, and the one-line switch in `Adapter.rolloutPolicy`.** No candidate changes, no
margin, no `Operation`. About 500 lines. It tests the central claim directly: that the per-step search chooses
differently once the rest of the turn is played as a formation. Expected visible effect: under Élan and Bayonet
Charge the first move candidate now scores the whole assault against "moves done". If Step 1's counters do not
move with M, the remaining arms are unlikely to rescue it.

Independent of M and cheaper still: **arm P** (the quorum rule in `BattlePlan.score`), tested with the existing
Campo Maior attack plan on the stall set.

## 10. Order of work (about five days)

1. Day 1: `TurnPlan`, `PlanPolicy`, `Formations.base/foci/assault/tidy`; `PlanSoak`; timings.
2. Day 2: `TurnPlanner` (scoring, gate, cache), the `rolloutPolicy` switch, `reason()`; cases for #18 and #19;
   Step 1 counters for arm M.
3. Day 3: candidate injection and margin (N), reply scoring (O); Step 2 runs start (long; background).
4. Day 4: `Operation` (read, `STAGE`, `ASSAULT_OBJECTIVE`, quorum term), the `BattlePlan` quorum rule; Step 3.
5. Day 5: read the results, write them up in `docs/ai-tactics.md`, core `docs/seeding.md` PR for the two
   possibly-core seams (policy scoring, prior margin), credits unchanged (no new sources).
   `LazyPlanPolicy` for the card step only if the earlier arms pass.

Each arm is its own branch and PR (core `docs/workflow.md`); nothing ships in `stronger()` until its arm passes.

## 11. Risks

- **The plan space is narrower than the search's.** The Stronger's 65% over the first level comes from per-step
  choices. Hence the hybrid (plan as rollout policy and favoured candidate, search still deciding) and the gate
  against `BASE`, instead of executing plans outright. Pure execution is a later arm, not the default.
- **Optimism against a passive reply.** Rollouts are answered by the first level, which under-punishes. Reply
  scoring helps only partly. Watch the score against `--vs aggressive` as well as against the Stronger.
- **Generation cost.** `g.reachable` and `Combat.diceVs` per unit, hex and target may be slower than estimated
  on big boards. Cap targets to those within `moveBattle + range`, cache `reachable` per piece per plan pass.
- **Engine detail the script misses:** squares (ORDER with "unsquare"), Garrisons, field-works halts
  (`lastFwStop`), Leaders riding with units (`riderOf`), Tactician cards during movement, Austrian one-hex
  Bayonet Charge. Mitigation: everything is verified by applying on the scratch copy, and `PlanSoak` must show
  0 refusals before any strength run.
- **Self-agreement.** Candidates are scored by a rollout policy that follows the plan, which flatters the plan's
  own action. The margin makes that explicit; the paired control and Mark's games are the check.
- **Replay and determinism.** The plan draws one `nextLong` from the bot's stream at the first plan point of a
  turn; a bot rebuilt mid-turn plans again from the current state. Deterministic for the same call sequence, but
  a mid-turn reload may choose differently from the uninterrupted game (already true of the search's stream).
- **Stall fix by posture can still lose.** Massing costs turns while the defender's artillery fires. The quorum
  term must not freeze the attacker out of range for ever: `MASS` flips to `ASSAULT` on strike reach and cards,
  and a pace check (rounds on the stall set) is part of the pass rule.
- **Noise.** Most single changes here measure neutral at 120 games. The plan above judges mechanisms on their
  counters first and asks for 480 paired games before any claim on strength.
- **Scope.** Two-player standard games only (`searchable` already excludes Epic and Grand Battles; `GbPlan`
  remains the first level's card-pair plan there).
