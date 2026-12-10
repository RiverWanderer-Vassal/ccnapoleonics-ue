# CCN computer opponent: tactics reference (Mark, 12 Nov 2026)

Mark's guidance on how strong players use units, for the bots (`HeuristicBot`, `LookaheadBot`). Bot thread; direction in cc-ue-core `docs/ai-opponent.md`.

**The working rule: rank, never forbid.** Tips such as "keep Conscripts out of melee" are not bot rules. The bot ranks every option by its expected outcome: the engine's own dice (`Combat.dice`, with every nation's modifiers), the target's strength, what follows up, and the risk. A weak option can still be the best one available, or the only one. A tip becomes either a term in that ranking, or a position test (`Cases`) checking that the ranking comes out right. The commandsandcolors.net Units pages hold unit notes, not strategy (their Strategy sections are empty).

## Infantry
- **Conscripts and other Line without the melee bonus** (French Conscripts, Portuguese Line and others without +1 in melee against infantry) are worse than normal French Line **only when battling infantry**. A full-strength unit still has a good chance of several hits, all the more against an under-strength target. Militia rarely find melee better than ranged combat, but melee may be their only option.
  - *Bot:* battle choice already uses the engine's dice. **To check:** move choices must not shy away from melee on the type alone, and a full-strength Conscript against a 1–2 block infantry unit should rank the melee high.
- **Light Infantry are good at move and fire.** The +1 die for Light Infantry, Rifles, Grenzers and any Guard keeps ranged combat effective after moving. Even at 1 block, the nations that round up still roll 2 dice (the same as terrain). Spanish Light Infantry lose out when moving.
  - *Bot:* **to check:** the move step must value "move, then fire" for these units, not prefer standing.
- **Line Infantry** hold good ground (towns, hills, woods). In attack they are slow: Bayonet Charge or Force March closes the gap from range 3 to 1. Prussian Line gain a melee die when they do not move or are battling back, so holding ground pays. (Rules notes from the Units pages, read with the rule above.)

## Cavalry: one of the most subtle parts of the game
Cavalry has many uses; the bot should weigh each, not follow one script.
1. **Straight attacks**, especially when boosted by cards. Often best against **other cavalry or artillery**.
2. **Pinning infantry in square.** Worth it when the infantry is a weak target, or when other arms can follow up and exploit the square, especially infantry or artillery in melee.
   - **Beware infantry in terrain** that gives it 1 die while the cavalry gets 0 once the infantry is in square (or goes to square).
   - **Break the Square** helps (Tactician deck).
3. **Screening**, especially with Cossacks or weak units:
   - to stop enemy units moving into a preferred attacking position;
   - above all, to curtail ranged combat.
   Screening artillery is more dangerous: do it only with a good reaction card and cavalry of at least 3–4 blocks. Screening infantry is more often done when Retire and Reform offers a chance of escape.
4. **Light Cavalry can attack earlier:** its reach brings it into battle first.
5. **Seizing objectives:** cavalry, Light Cavalry above all, gets there quickest. But it is more easily forced out of building hexes, especially by infantry (the building's −3 against cavalry). Only infantry can leave a Garrison behind. If another unit takes over the position in the same turn, the banner is kept (Expansion 7's clarification on Victory Banner objectives; confirmed by Mark, 12 Nov 2026). So cavalry can seize an objective and hand it to infantry in the same turn without losing the banner.
- *Bot today:* cavalry attacks are ranked by expected hits. Defender squares are decided by tournament frequencies (weak units nearly always, strong ones about half the time); Retire and Reform at 2 blocks or fewer.
- *To build:*
  - **Square follow-up value:** a charge that forces a square, ranked with the follow-up attacks it enables (the infantry and artillery that can then battle the square this turn or next).
  - **Terrain check:** no charge where the square's terrain leaves the cavalry at 0 dice; Break the Square in hand changes that.
  - **Screening value:** enemy ranged combat curtailed and enemy approach hexes blocked, against the risk to the screen (artillery: needs 3+ blocks and a reaction card; infantry: Retire and Reform as an escape).
  - **Target preference:** cavalry against cavalry or artillery.

## Double attacks (Mark's guideline from his own play)
- **Rank double attacks on one target as attractive.** Cavalry against artillery is a case in point: two attacks hedge better against First Strike and artillery canister, and are more likely overall to eliminate the target.
- **Against infantry, the best double attack is cavalry plus something else** (see pinning squares above).
- **Subtleties:**
  - A defending unit with a Leader attached is more resilient.
  - The Tactician deck gives such units more possibilities.
- *Bot today:* battles are chosen one at a time by expected hits, so a second attack on the same target is valued only after the first is rolled. *To build:* a battle plan for the turn that values two or more attacks on one target by the chance of eliminating it (and the banner), with the risk of a reaction card spread over them. This is part of "whole-turn plans" (Direction, point 3).

## Mitigating First Strike and similar cards (Mark, 12 Nov 2026)
- **Attack the weaker unit:** the fewer hits the target can put on the attacker when it battles first, the less a First Strike costs.
- **Bolster the attacker:** a unit that can ignore flags (an attached Leader, support) still goes ahead with its attack after the target's first strike.
- **Multiple attacks on one target:**
  - with the base deck, bear in mind a possible First Strike against each of two attacks (two copies);
  - with the Tactician deck, the defender can benefit from only one Tactician card per turn, so a second attack is safer.
- *Bot today (#292):* the melee ranking weighs the chance the other side holds First Strike, times what the target's dice would do to the attacker, so a weaker target already costs less. *To build:*
  - less weight when the attacker can ignore a flag;
  - in the turn plan, the chance of First Strike counted once per copy across several attacks (base deck), and the one-Tactician-card-per-turn limit.

**Measured (12 Nov 2026, first level, 420 games):** counting cheaper First Strikes when the attacker can ignore a flag made no difference (210 won, 50%). First Strike moments are too rare to move results on their own, so the mitigation waits for the turn plan, where several attacks and their risks are weighed together.

## Cards: perfect awareness (Mark, 12 Nov 2026)
Whatever is decided about peeking, the bots always play with perfect awareness of their own cards and of the cards the other player could hold at any moment. For example, if both First Strikes have been played and there has been no reshuffle since, no one can be holding one.
- *Look-ahead:* done by construction. It fills the other hand only from cards it has not seen (the draw deck, that hand, the Square Tracks), never from the discards. `CardCountTest`: with every First Strike discarded, 0 of 300 sampled hands hold one; with one unseen, 28 of 300 do.
- *First level (`HeuristicBot`):* does not think about the other hand at all; for instance, it never weighs the chance of First Strike against an attack. *To build:* the chance that the other side holds each reaction card (from the unseen pool and the hand size), used in its attack ranking and its card keeping. It plays the look-ahead's rollouts too, so this helps both.

## Why and how to attack (Mark, 13 Nov 2026; Dom Rougier's "Why Attack?", BoardGameGeek 2011, and community advice)
**Why:**
- **The initiative:** attacking makes the opponent react, and you choose the sector and match strong units against weak ones.
- **Card advantage:** focusing on one section makes the opponent spend that section's cards just to survive. Once those run out, his units there are helpless.
- **Combined arms:** infantry fire, artillery and cavalry in the same turn break a line. Sitting back lets the opponent's artillery pick off isolated units.
- **National strengths:** some armies must close to use their best bonus (French Line's melee die); others stand and fire (British).
- **Objectives:** passive play often loses on banners even with the army intact.

**How:**
- **Mass before engaging:** gather the attacking force 3–4 hexes from the enemy line, out of musket range but close enough to strike together.
- **Momentum cards** (Bayonet Charge, Cavalry Charge, La Grande Manoeuvre) close the last gap, so the enemy gets no free volley at the advancing columns. Keep them for that.
- **Soften first:** artillery and Light Infantry skirmishers strip blocks or force retreats before the main line commits to melee.

**The article in full** (commandsandcolors.net, "Strategy - Why Attack?"):
- **Three bands:** Bayonet (1 hex), Musket (2), Engagement (3). Outside Engagement range, manoeuvre freely: only artillery can reach you there.
- **The musket gate:** do not enter Musket range unless you hold **at least two cards that can order units in that section**. Stopping under musket fire is costly.
- **Keep a reply:** with an enemy in Engagement range, keep a card that lets you answer an advance at once.
- **Hand first:** build your hand for the section you mean to attack before committing, and attack only where you are strong. For an infantry attack, hold at least two 3+ unit cards (Attack, Assault or specials), so you can strike from several sides.
- **Feints:** move into Engagement range to threaten and draw out the opponent's reserves.
- **Reserves:** infantry fights trade banners about evenly, so the side with more in hand for the follow-up wins.
- **Flanks and local superiority:** attack a flank, using terrain and your own units to block enemy line of sight. Aim for ground, not annihilation: an even trade that forces the enemy out of position is good. Then bring up reserves to exploit the gap.
- **Unit roles:** use cavalry in attacks whenever possible; charges force squares, which cost the defender cards. Cavalry also screens line of sight, but never where three enemies can fire on it. Artillery supports the attack rather than leading it: move it into Engagement range to break up the defence for a final combined-arms charge.

**From the BoardGameGeek Strategy forums and the commandsandcolors.net forum (13 Nov 2026):**
- **Card discipline:** build up cards for a single wing; defence is strong and attacking is hard. Don't use up all of a flank's cards and leave it unable to respond. Anticipate what the opponent can hold. Don't stand where you can simply be bayonetted.
- **Combined arms:** artillery in a melee hits on sabres too, so against infantry 1 in 2 per die instead of 1 in 3. The defender battles back once instead of twice, and cannot ignore flags from both attacks. Firing the artillery first instead can push the target out of the melee's reach.
- **Artillery can win by sitting back and firing.** The side under fire must advance, or pull back to a reverse slope; standing still loses blocks.
- **Moving and firing is expensive** for most units (about 2 dice at full strength, less with terrain), and it invites a full-strength return volley. Positions matter more than in the other C&C games.
- **Use cavalry to tie infantry up in square,** so other units can close in. Artillery weakens the attack point first.
- **Attacking artillery must be decisive,** or its battle back hurts. Only cavalry can strike it from a distance.
- **On good ground, often defend:** let the enemy attack your towns at −2, keep defenders supported or led so they hold, and answer with combined arms in your turn.
- **On the attack,** manoeuvre infantry so it is ready when Bayonet Charge or Force March comes (Leaders matter for Force March). Inspired Infantry (Tactician) works well against a weak unit first, then the bonus attack on a stronger one. Take out enemy artillery before moving infantry up: cavalry with Cavalry Charge and horse artillery.

**Yuki Minakami's guides:** an 8-video YouTube playlist, "Commands & Colors Napoleonics Strategies and Tactics" (for example, infantry squares: when and why), and a Roliça playthrough with explanation of tactics. Video only; not yet read for the bot (no transcripts reachable from the bot's workspace).

*Bot (13 Nov 2026):*
- Both bots were found trading long-range artillery fire while their infantry stood still, so the games run long.
- A move-judging bug (every move counted as 1 hex) had been the only thing pulling units forward. With it fixed, nothing did.
- *To build, in this order:*
  - **staging** (first version measured 13 Nov: 222 of 420 against the old first level, UNCLEAR): infantry and cavalry value the band 3–4 hexes from the enemy;
  - **the musket gate:** enter range 2 only with two or more cards in hand that order that section; otherwise hold at 3;
  - **the strike:** a momentum card is valued by the staged units it can bring into battle this turn, and is kept until then;
  - **focus:** card choice favours the section already engaged, and weighs the chance that the opponent is out of that section's cards (card counting);
  - **soften first:** fire before melee on the same target.

## Posture: attack or defend (Mark, 12 Nov 2026)
Many scenarios set one side up to defend. The battle notes (historical text) are a guide. Typically the defending side:
- holds the more defensible terrain;
- occupies, or is close to, the key objectives the other side is incentivised to take;
- is the weaker side.

Some scenarios have both features on both sides. So the bot reads posture from context (the map, the objectives, each side's strength), not from a fixed rule.
- *To build:* a posture per side, worked out at the start (objectives held or near, cover held, blocks and Command cards against the other side's), and revised as the battle turns. Posture tilts the score:
  - **defending:** holding cover and objectives, and the danger to own units, weigh more;
  - **attacking:** closing in and the chances on the enemy weigh more.

  It is the attack–defend style dial (cc-ue-core `docs/ai-opponent.md`, "Style dials"), set by the battlefield instead of by the player. Measured scenario by scenario, since its whole point is that scenarios differ.

## Leaders
- Attach Leaders to the units you mean to order with the matching cards: an attached Leader changes the dice under those cards and lets the unit ignore a flag.
- Keep lone Leaders out of the open, with a clear escape route: since Expansion 5 they can be targeted by ranged combat.
- *Bot:* the fitted score (12 Nov 2026) weighed a Leader with his unit at about 5.5 blocks, against 0.4 by hand. That is a pointer, not yet a change: the fitted score as a whole played worse.

## Yuki Minakami's video guides (read 13 Nov 2026)
Eight strategy videos on Yuki's YouTube channel ("Commands & Colors Napoleonics Tactics" and "Card Strategies"), read from their transcripts. His points in our words, each with what it means for the bot. His own framing matches ours: tools to weigh, not rules to memorise.

### Infantry against infantry: bring cavalry (video "Attacking Infantry with Cavalry Support")
- Ranged combat is strong and units weaken as they lose blocks, so a head-on infantry advance up to a defended line loses: the defender fires first at full dice from where it stands.
- Replace one attacking infantry unit with cavalry and the same attack wins. The cavalry forces squares (one die, no movement, flags count as hits, a Command card lost) and **sits adjacent to infantry to switch off its ranged combat**, even when no square is formed. The infantry then melees the squares.
- Pick the end of the enemy line: the unsupported unit, and away from the others' fire.
- Cavalry is tougher than it looks next to infantry: one hit face against two, and Retire and Reform.
- *Bot:* the square follow-up value and screening value under Cavalry "To build" are exactly this. Add **adjacency switches off ranged fire** to the screening value, and value an attack on the unsupported end unit.

### Threat zones and positioning (video "Positioning Basics")
- Map the enemy's threat: every hex his stationary infantry (range 2), artillery (by range and dice, after terrain) and cavalry (move plus one) can hit, weighted by dice.
- Move out of threatened hexes when the threat is strong (several units, close range); a single distant artillery die is no reason to bend the plan.
- **Lone infantry stays out of the enemy cavalry's reach** unless supported: a square without friends nearby rarely gets out of it.
- Expand your own threat zone, best from cover and with strong units (Light Infantry in a wood covering two hexes at 4–5 dice), and take unthreatened defensive hexes early.
- Positioning is an early-game matter; once the fighting starts, the combat sums decide.
- *Bot:* a **threat map** (enemy expected dice per hex, cavalry reach included) is the missing piece under staging: a staging hex should be outside the enemy's strong zones, and a lone infantry hex inside cavalry reach should cost. Our own zone, weighted by dice and cover, is the matching gain.

### Section cards and command continuity (video "Section Cards")
- In the base deck 48 of 70 cards are section cards, more than in most of the series, so plans break easily.
- **Command continuity:** an attack needs the cards to order the same units for several turns in a row. Build the hand first; don't push on a flank hoping to draw what you need. Until then, manoeuvre elsewhere.
- Defenders have the edge: they fire standing, battle back for free, and hold the terrain, so attacking costs more cards than defending.
- *Bot:* this is the musket gate (2+ cards for the section before stepping into range 2). Extend it to the **strike itself**: count the turns of orders the hand can give the section, not only whether there are two cards.

### Artillery targeting (video "Artillery Targeting Priority")
- Expected dice per block: 3 against infantry, 6 against cavalry or artillery; and artillery loses no dice until its last block. So counter-battery fire is usually a poor use of orders.
- A flag is often worth more than a hit: an **unsupported foot artillery** that retreats costs its owner two Command cards to come back. A target that ignores flags (terrain, Leader, Guard) is not worth it at long range.
- Cavalry is a better long-range target than artillery: both hits and flags hurt it.
- *Bot:* targeting by expected **effect** (dice lost by the target, plus the value of a retreat of that unit), not by expected hits. This is the "artillery flag targeting" item in the work order, and it explains the artillery duels seen in self-play.

### Squares, the infantry side (video "Infantry Squares, Part 1")
- Weigh the cavalry's dice (strength, terrain, cards), the chance of a flag and so a breakthrough with bonus combat (nil if the cavalry would end in a wood), whether the infantry can ignore flags, and the hand: a square costs a random card, which may be the only card for that flank.
- A strong unit that can ignore flags may refuse the square and battle back.
- *Bot:* squares today follow tournament frequencies. Replace them with this sum: expected loss without a square (hits, flag, breakthrough and bonus combat) against the square's cost (the chance of losing a card that matters, the unit disabled).

### Squares, the cavalry side (video "Infantry Squares, Part 2")
- **Disrupt first, destroy second.** Once a square is formed, move the cavalry on to force another one; leave the square to infantry and artillery melee. The square fires first and its flag cannot be ignored, which both stops the attack and frees the square to end.
- Cavalry plus artillery combined arms is best used to **force** a square, not to break one: a forced square is a sure gain even if the attack bounces.
- Terrain: on a hill or in a wood the square rolls 1 and the cavalry 0; in a river neither rolls, so the square is forced risk-free.
- *Bot:* rank cavalry orders by the square they force (a unit disabled, a card taken), not by hits on an existing square.

### Leaders with artillery and cavalry (videos "How to Use Leaders", Parts 1 and 2)
- Ignoring one flag matters more than it looks: the big drop in probability is between one flag and two.
- **With artillery:** the safest place for a Leader (few hit faces, far from the enemy), and it makes the battery stable without two supporting units, which saves orders on spread-out maps and with small hands. With horse artillery, it lets the battery move ahead alone. It also deters cavalry charges.
- **With cavalry:** less useful (cavalry retreats cost little, Retire and Reform ignores flags, and a square's flag can never be ignored), except in cavalry against cavalry, where it guards against breakthrough and bonus combat.
- Leadership becomes a weak Bombard or Cavalry Charge when several Leaders are attached to artillery or cavalry.
- *Bot:* rank Leader attachment by the unit's exposure to flags (unsupported artillery under cavalry threat first), not only by the cards that order it.

## Loss autopsy and the combined test (bot thread, 13 Nov 2026)
Mark: "are you looking at the reasons for failure? ... each idea individually may fail, but in combination you may find success." Two tools answer that:
- `engine/test/ccnue/engine/Autopsy.java`: bot self-play, winner against loser. It shows where blocks and banners go, judged by where each unit stood at its side's last hand-over. It also tallies melee exchanges, and artillery firing at artillery. Cavalry melee is split by target, by support, by first or repeat attack, and by the cavalry's losses in the opponent's next turn.
- `engine/test/ccnue/results/Factorial.java` with `tools/ai/factorial.py`: every game plays one of the 2^k on/off mixes of the ideas, against the bot on main. Each idea is then judged on all the games, and pairs that only work together show up as interactions.

**What the first autopsy found** (89 games, first level against itself):
- The loser's blocks go mostly in the enemy's turn, to units standing where the enemy can reach them. In order of the gap from the winner:
  - infantry move-and-fire reach;
  - weak units left in range;
  - long-range artillery;
  - lost Leaders;
  - cavalry reach.
- Cheap counter-battery fire (1–2 dice at a supported battery of 2+ blocks) scores 0.15 hits a shot.
- Infantry melee into a softened target trades about 6:1; into a fresh one about 3:1.

**Cavalry** (148 games):
- Against unsupported artillery and cavalry it pays well:
  - against artillery, 1.58 blocks taken for 0.79 lost over two turns, with 47% of targets eliminated;
  - against cavalry, 1.23 for 0.68.
- Against supported targets it does worse.
- Two-thirds of the bot's charges go into infantry, about 0.6 for 0.85 over two turns. That pays only if the square is exploited.
- Repeat attacks on one target hardly ever happen: 15 of about 700.

**Mark (13 Nov 2026):**
- **Artillery:** counter-battery fire can be worth it with many dice; the payoff is artillery dominance in that sector. It is generally not worth firing 1 or 2 dice at a supported battery of more than one block.
- **Cavalry:** about 0.7 taken for 0.45 lost is a fair trade over many games. Cavalry against cavalry is notoriously dicey. Artillery risks a full-strength battle back, then the same again as an attack in the opponent's turn.
- **The key mitigations:**
  - unsupported non-infantry targets;
  - reaction cards (the Tactician deck, First Strike);
  - more than one attack on the target.

**Results (13 Nov 2026):**
- **Combined test:** 934 finished games, 32 mixes, against the bot on main.
  - Main effects, with a standard error of 0.033:
    - threat map +0.050, the largest;
    - artillery rule +0.015;
    - withdraw, cavalry ranking, and real moves with staging about 0.
  - Interactions of about +0.04: threat map with artillery, withdraw with artillery, artillery with cavalry, withdraw with staging. Staging works against the threat map and the artillery rule (about −0.04).
  - No effect clears two standard errors on its own. The pairs suggest that the threat map, artillery, cavalry and withdraw belong together.
- **Head to head:** that mix (ABCD) against the bot on main, 420 games.
  - It won 224 and lost 162: 58% of finished games.
  - But 34 games (8%) stalled at the step limit, against about 1–2% normally. The median rose to 96 turns a side, against 66.
  - The caution works, but it sometimes freezes both sides. **Pace is the next fix:**
    - caution eases when there is no contact;
    - waves are run when the hand allows (BGG, "Managing the flow of battle").

**The ideas under test** (switches in `HeuristicBot`, all off by default; with all off the bot plays as before):
- **A** `threatMap`: what the enemy can bring to a hex next turn.
- **B** `withdraw`: weak units in reach get out.
- **C** `artyRule`: artillery by effect, as above, with a retreat counted.
- **D** `cavRank`: cavalry with Mark's mitigations; infantry only when a square can be exploited; an existing square left to infantry and artillery.
- **E**: real-length moves with staging.

## BoardGameGeek strategy forum (read 13 Nov 2026)
The CCN Strategy forum on BoardGameGeek (forum 67), read in full where it bears on play, summarised in our words. "Why Attack?" is Dom Rougier's (@Domfluff, January 2011); his "The burden of attack" (January 2011) is its companion.

**Ranges and the attack** (Dom Rougier):
- Think in three ranges: bayonet (1 hex), musket (2), engagement (3).
  - Outside engagement range you manoeuvre freely, with only artillery sniping.
  - Never step into musket range without two cards for that section.
  - With the enemy in engagement range, keep a card that can answer an advance.
- Attack where you are strong. Outnumber locally, and keep reserves: an infantry-only attack trades banners about evenly.
- Attack a flank or a line end. Use terrain and your own units to block lines of sight, and keep the return fire down.
- Infantry and cavalry together is far better than infantry alone.
  - The cavalry forces the square decision, takes a card, blocks line of sight, and forces the enemy to melee it rather than fire.
  - Put it next to at most two enemy units, never three.
  - A square next to cavalry cannot end square.
- Infantry attacks: at least two units, a Light and a Line if possible. The Light fires a standing volley first, then the Line charges.
  - If both attackers are weakened or flee, abandon the attack.
  - Never stand in musket range without orders.
- **Artillery:**
  - weakens and disrupts first (retreats and holes in the line), then supports the melee;
  - its best range is 3, where muskets cannot answer;
  - canister deters cavalry;
  - counter-battery fire is mostly ineffectual, so infantry is its main target.
- **Cavalry against artillery is risky:** artillery fights at full dice whatever its blocks, so a charge that rolls no flag is usually devastated. Shoot cavalry that has room to Retire and Reform; do not charge it.

**Attack waves and hand management** (Angelus Seniores, "Managing the flow of battle"):
- A battle runs in waves: a run of cards on one section over successive turns.
- **Before a wave:**
  - hold 2–3 cards for the point of attack and keep 1–2 to guard elsewhere;
  - count only on the hand you hold, never on the draw;
  - an opening hand with 3–4 cards for one section means attack at once.
- **During a wave:**
  - after each draw, press on with 2+ cards, or with one card when little damage remains;
  - otherwise use the last card to pull the units out of range, ending the wave.
- **Between waves:** rebuild the hand and rotate damaged units out; attacking with damaged units fails.
- **Where to strike:**
  - points near a section boundary, where cards from two sections can order;
  - supporting fire from the next section;
  - best of all, a section just after the opponent's own wave there has spent his cards for it.
- **Defending against a wave:** an outpost that falls back trades space for time and makes the attacker spend cards on movement.
- Keep units on hexes that straddle two sections (John R, "A Few Basic Tricks on the Attack").

**Squares** (several threads; Guillaume Gleize):
- Strong players often force squares and do **not** finish them. They keep cavalry adjacent so the owner fights the battle with fewer cards, and one cavalry unit can pin two squares.
- Once the opponent is down to his minimum hand, he can form no more squares. Then charge.
- If he tries hard to drive the cavalry off, the card held up mattered.
- Austrian infantry do not lose a card for their square.
- Don't form square when artillery can join a combined-arms attack. The square's 1 die doesn't limit the artillery, which then hits on sabres too.

**Artillery and Leaders:**
- Against artillery:
  - weaken it first, after which even 3-block cavalry can finish it;
  - a Cavalry Charge with a First Strike in hand;
  - combined arms with several batteries;
  - better still, win where the enemy guns are not.
- Leaders:
  - morale anchors (ignore a flag), best with artillery or a reserve cavalry unit;
  - rarely at the head of an infantry attack;
  - a lone Leader can support from behind two units, and blocks line of sight.
- Late in a battle, a combined-arms attack on artillery can be the right try for the final banner.
- **Count the opponent's Tactic cards:** with none left there is no First Strike.

**For the bot:**
- The wave rules are the "command continuity" item: an attack value that counts the turns of orders in hand, and pulls the units out with the last card.
- **Pinning squares** is a new option for cavRank: holding a square and its lost card, rather than attacking it.
- "Next to at most two enemies" is a check for cavalry's target hex.
- Section-boundary hexes are worth more, as a small term in hexValue.

## Squares: deciding from the rules (Mark, 13 Nov 2026)
The bot today squares by tournament-like frequencies: weak units nearly always, strong ones about half the time. Mark: that is common sense, but the rules themselves press against squaring, above all for a unit in a forest (or similar terrain) or a supported one. Cossacks ignore the forest penalty, so against them a more conservative choice (square) may be needed.
- *To build:* replace the frequencies with the expected loss either way, from the engine's own dice.
  - **Without a square:** the cavalry's dice after terrain, the chance of a flag and so a breakthrough with bonus combat, less the flags the unit can ignore (support, a Leader, its type).
  - **With a square:** a random card lost (with the chance it is one that matters), the unit disabled, the square's first strike, and the artillery that could join a combined-arms attack against it.

## Commands & Colors Discord: "Napoleonics Implementation" (read 13 Nov 2026)
A 2024 thread on the C&C Discord (Napoleonics channel), started by Mega Wolf, with Minakami Yuki.
- **Mega Wolf** built a headless CCN engine, about 1,000 random games a second on one core, and learned a target score from features:
  - attack dice, the target's health, sabres, melee;
  - flags that could be blocked, retreat room.
  It went first as a weighted sum, then as a small neural net. Choosing targets alone reached about 60% against near-random play. He lists the next features he would add:
  - sections and recent cards;
  - line of sight;
  - blocked retreats;
  - the banner count (do not risk the decisive unit);
  - threats to own units.
- **Yuki:**
  - expected block loss against what a loss costs the target (3 dice per infantry block, 6 per artillery block, and artillery losing nothing until its last);
  - bonus-combat momentum against weak units;
  - offensive against defensive play.
- *For us:*
  - The ideas match the artillery rule and the threat map.
  - A learned score remains an option once the hand-built ranking stops paying: we have the headless engine and thousands of games an hour.

## Sources for the bot (for the module credits)
- Mark Benson: tactical guidance throughout (12–13 Nov 2026).
- Yuki Minakami: *Commands & Colors Napoleonics* strategy and tactics videos (YouTube): cavalry support, positioning, section cards, artillery targeting, squares (two parts), Leaders (two parts).
- Dom Rougier: "Why Attack?" and "The burden of attack" (BoardGameGeek, 2011).
- BoardGameGeek CCN Strategy forum: Angelus Seniores ("Managing the flow of battle"), John R ("A Few Basic Tricks on the Attack"), Guillaume Gleize and other community members.
- commandsandcolors.net: community advice, the Units pages (unit notes).
- The Commands & Colors Discord: Mega Wolf's "Napoleonics Implementation" thread (2024), with Minakami Yuki.

**Before the bot is released:** remind Mark to tell Yuki Minakami that his videos are credited (Mark, 13 Nov 2026).

## Waves, squares, pace and the adoption gate (bot thread, 13 Nov 2026, evening)
**Three more switches:**
- **F** `waves`: attack waves (BGG). Step into musket range with 2+ cards for that section; infantry in the open pulls out when none are left.
- **G** `squareCalc`: squares by the expected loss each way, from the engine's dice and flag rules (Mark's rules point).
- **H** `pace`: own turns since the last block lost, read from the log, and only after first contact. Caution eases for sound units, and closing in counts more.

**Results:**
- **Factorial** (ABCD fixed; F, G and H varied; 934 games): F +0.033, G 0.000, H −0.040, F×H +0.052.
  - With H on, no game stalled.
  - The FGH cell scored 0.617, but that is in line with the best of 8 cells by chance.
- **All seven on the same seeds:** 840 games, 0.564, 0 stalls. In-sample.

**Fable review (13 Nov 2026):** adopt after fixes, gated on fresh seeds. The fixes, done:
- the idle count is now from the game log, so it replays exactly;
- pace spares weak units and also feeds ordering;
- squares use the engine's flag rules, the attacker's own dice and the battle back;
- `holdsFlags` follows the engine (church, walled garden, castle, scenario hexes, support, Leader, type);
- threat-ahead is capped at the top three;
- wave cards no longer count First Strike, Rally or Short Supply;
- the wave pull-out is for infantry in the open only;
- the harness counts fallbacks and rejects, takes fresh seeds, and scores stalls as half a win.

**The gate**, set before looking. On fresh seeds (`--seeds 100000`), with stalls counted as half a win, a mix passes against main if:
- the lower 95% bound is above 0.50;
- stalls are at most 1%;
- there are no fallbacks or rejects.

Runs:
1. Control: all off against main, about 0.50.
2. ABCDFGH, 1,500 games.
3. ABCD and ABCDH, 1,500 each.
4. The F, G, H factorial on fresh seeds, to keep or drop F and G.
5. A sanity run against the look-ahead.

**Gate results:**
- Control: all off against main, 480 games: 0.500.
- **ABCDFGH: 1,500 games, 0.559 (95% 0.533–0.585), 3 stalls, no fallbacks. Passed.**

**Fresh factorial** (ABCD fixed; F, G and H varied; 960 games):
- F −0.015, G +0.037, H **−0.090** (about 2.8 SE);
- G×H −0.150;
- cells: FG 0.679, G 0.642, none 0.575, FGH 0.442. Cell rankings are not stable between runs.

**Fable's second review:**
- The pass stands. Pooled, ABCDFGH is 0.550 over 1,620 games.
- Pace hurts now because it drives ordering. It makes the bot the attacker whenever the board is quiet, and quiet spells are about 28% of turns.
- Hold the release for ABCDG.
- **Rule for ABCDG**, set before looking: lower bound above 0.50, score at least 0.559, stalls at most 2%. If it passes, ABCDG ships; otherwise ABCDFGH.

**Better stall breakers to try next:**
1. Ease only when level or behind on banners, after 8–10 quiet turns.
2. Pull to the staging band, released by two or more section cards.

## The new Standard and the Stronger level (bot thread, 14 Nov 2026)
- **New Standard against the Stronger:** 210 games, Core, both sides, fresh seeds. It scored 0.257 (95% 0.197–0.318), with no stalls or fallbacks. The level names still hold.
- **The Stronger built on the new Standard** (`LookaheadBot.onStandard()`: candidates, fallback and rollouts from `HeuristicBot.standard()`) against the current Stronger: 210 games, 0.490 (95% 0.421–0.560), no stalls or fallbacks. **No measurable gain: not adopted.**
  - The Stronger's choices rest on its own position score and its search, so a better first level does not carry over through the rollouts.
  - Gains for the Stronger have to come through its score or its candidates. One option is giving its score the threat-map and flag terms.
- **Score terms for the Stronger** (14 Nov 2026): 240 games against the current Stronger, Core, fresh seeds, a 2×2 factorial.
  - **I** `scoreAhead` (move-and-fire reach): −0.033.
  - **J** `scoreFlags` (flag exposure): −0.100.
  - Cells: I 0.533, none 0.517, J 0.467, IJ 0.383. SE 0.065.
  - **Neither is adopted;** both stay off.
  - The Stronger's search seems to deal with these dangers already. More of the same in its score double-counts them, and the flag term makes it timid.

## Learning from the players' choices (bot thread, 14 Nov 2026, evening)
- **Source:** C&C.net tournament logs (v4/v5), rebuilt board by board at each attack the player marked (`HumanAgreement`, engine/test). 287 logs read, 179 on a scenario the UE has, 1,335 attacks; 547 with a choice of target, in 131 games.
- **With the wider crawl** (1,283 logs; 368 read, 286 games with a choice of target, 1,135 such attacks; logs that do not name their scenario now found by their set-up): fitted 75%, bot 65%, the same weights.
- **Agreement:** the first level names the player's target in 75% of attacks with a choice (63% counting ties against it). Most disagreements: the player shot at artillery or cavalry where the bot shot at infantry, and picked the weaker target (3.07 against 3.76 blocks).
- **Fitted target score** (conditional logit, `tools/ai/fit_targets.py`; held out by game, 5 folds): 73% against the bot's 63%. Players weigh, in order:
  - the kill chance (+1.9);
  - the distance (−1.8 a hex: they shoot at what is close);
  - the target's blocks (−1.1 a block);
  - the expected hits (+1.2);
  - artillery (−0.8, once the kill chance is counted).
  - Support, flags ignored, battle back and cavalry count for little.
- **In play (switch L `humanTarget`: each unit takes the players' target, the first level still decides which unit battles):** 960 games against the Standard, Core, fresh seeds: 0.515 (95% lower bound 0.483), no stalls, fallbacks or rejects. **Not adopted:** players' target choice alone is not what separates them from the bot. It stays as a switch for the Stronger's candidates.
- **Deeper search for the Stronger** (`LookaheadBot.deeper(3)`: three times the rollouts) against the Stronger: **67 games on 8 Core scenarios, 0.657 (95% lower bound 0.542), no stalls, fallbacks or rejects: adopted** (15 Nov 2026). The module now plays the Stronger as deeper(3), with one rollout thread per spare core (2–4), so the wait stays about the same on a 4-core machine. By scenario: B001 0.71 (14), B002 0.71 (14), B003 0.55 (11), B004 1.0 (8), B009 0.25 (8), B010 0.63 (8), B011 1.0 (3), B005 0 (1).
- **Fitting the Stronger's position score to players' games** (`HumanAgreement --positions`, `tools/ai/fit_eval_human.py`; 5,548 positions from 157 won games, held out by game): the **hand-tuned score predicts who won best** (log loss 0.426, 78% called right), ahead of a fresh fit (0.446–0.454), the hand score with fitted corrections (0.451) and the self-play fit (0.465). The Stronger's score already reads players' positions well; its gains come from search, not from re-weighting its score.
- **Pace:** human games on B001 and B003 last 12–17 rounds (a round is one turn each). The Stronger against itself takes about the same (B001 median 17). The Standard against itself takes 60–70 rounds: it is far more passive than players.
- **Logs not yet used:** 518 Standard v3 logs (tournaments 2014–2021) and about 230 Epic v2/v3 logs. v3 has no attack lines in the chat, so reading them needs the Attacker/Target marker pieces and the blocks from the pieces. That is a further step.
- **More logs:** the first crawl read only the General forum (its topic list repeats one thread under thousands of message ids past page 20, so it has about 550 real topics). It now covers the General forum plus Online Games and Tournaments, Maps & Scenarios, Opponents Wanted and The Boardgame (`tools/ai/crawl_ccnnet.py`).

## A language model choosing the cards (bot thread, 15 Nov 2026)
- **Test** (`LlmMatch`, engine/test; never in the module): Claude Sonnet 5.5 picks the Command card and states a plan each turn. It sees only what a player at the table could: the board, banners, its own hand with the card text, the other side's card count, the recent log and its own last plan. The Stronger (single search) does everything else, and the opponent is the same Stronger choosing its own cards.
- **Result:** 36 games on B001–B004, B009 and B010, both sides: **0.417** (95% 0.25–0.58). By scenario: B001 0.50, B002 0.17, B003 0.33, B004 0.67, B009 0.50, B010 0.33. One answer in 1,032 was unusable.
- **Cost:** 1,032 calls (about 29 a game), 2.67M input and 0.63M output tokens, about $11.60 (32 cents a game) at list price. Each call takes several seconds.
- **Reading:** the model's plans read like a careful player's. It often keeps Bayonet Charge, Leadership and First Strike "for when contact is made". But its card choice did not beat the search's own, and may be worse. The search knows exactly what each card lets its units do next; the model reasons from a description. A plan the executor does not follow (orders and targets are still the Stronger's own) is a likely weakness of this split.
- **Not pursued for now.** The deeper search is the proven gain. A model that steers the orders and targets as well would cost several times as much per game, and would need a key or a service in the module.
- **Full-sight bot** (`LookaheadBot.allSeeing(factor, full)`, Factorial `--me lookahead-full-x3`): built but not run, at Mark's word. Seeing the hand alone scored 50% on 12 Nov.

## Battle plans per scenario (bot thread, 15 Nov 2026; Mark's idea)
- **Idea:** a plan for each side of a scenario, written before play from how it went in tournament play and from the general guidance. The Stronger keeps its own search and tactics. The plan (`BattlePlan`) only adds a term to its position score: press where the plan attacks, keep out of reach where it holds, take its objectives. It is phased, with switches for when the battle turns ("no plan survives contact with the enemy", Mark).
- **First scenario: Roliça (B001)**, the most-played tournament scenario we have logs for (40 games in IC2021 and OT2025; 16 v4/v5 logs). Fable wrote the plans from the map, the 16 games (cards played turn by turn, squares, banners) and this document. Plans: `engine/src/ccnue/plans/B001-*.plan`; rationale: `docs/plans/B001-rationale.md`.
- **Results** (Stronger with the plan against the Stronger without, single search):
  - Baseline: the British win 47% of 79 games when both sides are the plain Stronger.
  - British plan: 0.625 (40 games), then 0.617 (60 games, fresh seeds): about **+0.15**.
  - French plan v1: 0.45 against a baseline of 0.53 (−0.08). Its "hold" postures made the French timid on the ridge, where every firing hex is within the British army's reach.
  - French plan v2 (no holds; the left leans forward; a guard on the hill (12,9) the British plan goes for): 0.567 (+0.04).
  - British plan with French v2: **0.592 over 120 games (95% 0.50–0.68). Adopted:** the Stronger level (`LookaheadBot.stronger()`: the three-times search, with the shipped plan where there is one) now uses it.
- **Lessons for writing plans:** "attack" and "advance" help an army that must take ground; "hold" hurts a defender whose good positions are within the enemy's reach. Leave sections the evidence doesn't speak to unnamed, since the search plays them well. Objectives are the plan's strongest lever.
- **Next:** more scenarios, starting with the most-played in tournaments; a check at the three-times search; Mark's playtests.

### Battle plans on four more scenarios (bot thread, 15–16 Nov 2026)
- **Plans** written by Fable from each scenario's logs, plus the map and this document: Vimiero (B003, 18 v4/v5 logs), Pordenone (A306, 26), Laon French Left (P417, 28), Lindenau (M509). Lindenau's first plans had no logs; the second used 9 v3 games (MT16 and the CACCN league), read with `V3Extract` once `IdentV3` could tell v3 scenarios by their set-up (630 of 724 v3 logs identified).
- **Each side credited against its own baseline:** the plain Stronger against itself on the same seeds, 80 games.
  - **Vimiero** (British win 34% when both sides are plain): British plan +0.06 to +0.12; French plan about 0.
  - **Pordenone** (Austrians win 64%): Austrian plan −0.09, and −0.19 with the gun fix; French plan 0.
  - **Lindenau** (Austrians 51%): v1 Austrian −0.04, French −0.15; v2 Austrian −0.01, French −0.06.
  - **Laon:** 0.41 after 39 games (Prussian plan 0.30, no baseline yet); stopped.
- **Execution fix:** "attack" and "advance" no longer pull artillery forward. A battery counts as pressing once in range; adjacent is no better. Roliça's plans keep their gain under it: 0.575 over 80 games, British 0.60, French 0.55.
- **Lesson:** a raw side-by-side score misleads, because scenarios favour one side. Vimiero's French plan "scored 0.68" because the French win 66% anyway. Always credit a plan against the same side's baseline.
- **Conclusion so far:** only Roliça's plans pass, 1 scenario of 5. The others are near zero or negative, and plans written without logs hurt. Per-scenario plans are not a general lever for the Stronger. Roliça's stay in. No more are written until we find why Roliça works: an army that must take a clear objective against a smaller defender?
- **A position score fitted to players' games** (`tools/ai/models/ccn-human-1.txt`): 271 won games from tournaments and the league, with Leaders tracked and escaped Leaders told apart. Held out, it predicts winners a little better than the hand-set score (log loss 0.508 against 0.518). **In play it lost 14 of 15** against the Stronger: it values a banner at less than a block and Leaders at nothing, so the bot trades units recklessly. Not used. Predicting who wins is not the same as choosing moves well.
- **Players' target choice** on the larger set (4,383 attacks in 416 games): fitted 74%, the bot 65%. The weights match the earlier fit.

### Mark's Rolica playtest of 15 Nov 2026 (cc-ue-issues #14)
- **Replayed** from the report's actions (394, exact). At each moment Mark commented on, today's bot still made the same choice. All three choices came from the heuristic's reaction rules, which the search never sees.
- **Fixes:** cavalry attacked by infantry Retires and Reforms when the dice outnumber its blocks, and never spends Leader Orders a Fall Back when Retire and Reform is free. A unit on its last block takes a free retreat rather than ignore the flag, unless it is in cover or on an objective (`HeuristicBot.reactions`, `retireOnDice`). The moments are kept as cases `rolica-15nov-1..3`.
- **Measured:** 115 paired games on the core scenarios against the bot before the fixes, with the same seeds as a control run of the old bot against itself. The control scored 0.47, which is the harness's lean and within its noise. Against that control, the fixes scored −0.035 (standard error 0.033). The outcome differed in only 14 of the 115 games. They are kept because they are what players expect, at no measurable cost.
- **"Last banner"** weight (when one more loss ends the game, a unit at risk counts as the game): −0.05 (standard error 0.05). Off (`LookaheadBot.lastBanner`).
- **Note for every test:** an A/A control (the same bot on both sides) scored 0.47 over 115 games. Compare against the control on the same seeds, not against 0.50.

### Mark's Rolica playtest of 16 Nov 2026 (cc-ue-issues #16)
- **Loop-Hole Buildings:** played only on a unit that has moved onto a town or church. The bot had played it before moving, on a unit in square in the open.
- **Leader Orders a Fall Back:** kept for a unit that would likely not survive standing (2 blocks or fewer, or half the attack's dice at least its blocks). The bot had given up a forest hex and its battle back with a 4-block line.
- **Front units move first** (`LookaheadBot.frontFirst`): a unit with an ordered, unmoved friend next to it that is nearer the enemy waits until that friend has moved. Mark: Wellesley's line sidestepped along the stream before the units ahead of it moved forward from the same card.
- Cases `rolica-16nov-1..3`.
- **Measured** against the A/A control on the same seeds (116 paired games):
  - the two card rules changed no core game's outcome;
  - front units first: −0.009 (standard error 0.059), with the outcome differing in 47 games.
  - Neutral, so kept as the play Mark expects.
- **Engine fault found on the way:** Leader Orders a Fall Back rolled again after each Leader check. Reported to the CCN UE thread on #16.

### Mark's playtests of 16 Nov 2026, afternoon (cc-ue-issues #18, #19)
- **Orders to spare are used** (`LookaheadBot.fullOrders`, and the heuristic under `reactions`): an ordered unit may still stand, so the bot no longer stops ordering while the card allows more. A Leader on his own is ordered so he can rejoin a unit. Mark: La Grande Manoeuvre ordered one unit of five and left the French Leader alone in the open.
- **Light Infantry Skirmish** only for a unit that cannot already fire from where it stands.
- Cases `rolica-16nov-4..5`.
- **Measured** against an A/A control rerun on the same build and seeds, 120 paired games: +0.050 (standard error 0.062), with the outcome differing in 56 games. The raw score was 0.558, against 0.508 for the control.
- **Still open:** under Élan the British ordered five units and moved none (#18); French cavalry left idle and exposed (#19). Both are the one-unit-at-a-time passivity, which needs whole-turn (formation) planning.
- **A/A control:** 0.508 on this build, against 0.47 earlier. The control moves with the build, so rerun it whenever the heuristic changes.

### Mark's Czarnowo playtest of 17 Nov 2026 (cc-ue-issues #21), the first not at Roliça
- **An objective held by a doomed unit is at risk with it** (`LookaheadBot.objectiveRisk`): a unit standing on an objective hex adds the objective's banner times the chance it is lost there (expected hits against its blocks). Mark: a 1-block Light Infantry retook a field works hex next to the French line; it was eliminated for a banner and the French banner came back.
- Cases `czarnowo-17nov-1..2`. Case 2 (attack the 1-block line not in square, not the square) already passed.
- **Measured** against the A/A control on the same build and seeds, 120 paired games: +0.058 (standard error 0.061), with the outcome differing in 53 games. Against the previous change: +0.008 (standard error 0.040). Raw score 0.567.

### Mark's Czarnowo playtests of 17 Nov 2026, afternoon (cc-ue-issues #24, #25), and the review games
- **Orders to spare, narrowed.** Mark: "questionable fruitless ordering of Pahlen and the Russian Light on the hill".
  - A Leader on his own is ordered only when he stands 2 or more hexes from his units. Once ordered, he joins a unit he can reach, or else moves to the reachable hex nearest them (`LookaheadBot.towardFriends`).
  - A unit is ordered with orders to spare only when the heuristic sees something for it to gain (potential above 0).
  - Case `czarnowo-17nov-3`.
- **Measured** against an A/A control rerun on this build, same seeds, 120 paired games: −0.008 (standard error 0.063). Neutral; kept as play Mark expects. The control scored 0.517 raw.
- **Bombard at Czarnowo (#25):** Bombard, Attack Center, Probe and Leadership all scored within 0.2. When nothing differs, playing the weakest card is defensible, so this is not a case.
- **Review games:** 869 games of the Stronger against itself (`BotReview`), 182 standard scenarios, 0 stuck. Mark's iMac played about 700 of them.
  - Median 18 rounds; 60 games reached 40 rounds or more.
  - The stalemates are scenario-specific: Wavre WO03 (up to 624 rounds), Campo Maior MM12, EA02, Raszyn SS01, Austerlitz Right Flank PS04, LC02, MB04 and Gebora MD08.
  - In these the attacker never commits against fortified objectives.
- **Tried for the stalemates and dropped:**
  - A pace dial (danger weighed less after round 20): 44 against 42 rounds on the six slowest scenarios, no shorter.
  - Rollouts on the Standard: +0.017 (standard error 0.053), a few rounds longer.

### Fable's review of 43 review games (18 Nov 2026)
- **Method.** Fable read the marked battle logs as a strong player would and replayed each game in the engine to back its claims. It found five patterns:
  1. free ranged shots declined (44 times);
  2. charge cards played with no charge;
  3. turns thrown away (17% of turns; 46 plays of a card that ordered nothing, and Rally with nothing to rally);
  4. movement Tactician cards unused (Infantry Forward Leader 23 of 26 plays, Cavalry Forward 13 of 25);
  5. weak units moved next to the enemy.
- **Checked against the current Stronger (three-times search) at each moment.**
  - It fires at the declined-shot moments, so those came from the review's cheaper search (x1).
  - It still plays Rally with nothing to rally.
- **Fixed** (`LookaheadBot.cardSense`, `freeFire`):
  - no Rally when no unit is under strength;
  - combat never ends while an ordered unit has a ranged shot (no battle back, nothing to lose).
  - Cases `review-1118-1..2`.
- **Measured** against the A/A control on the same seeds, 120 paired games: −0.042 (standard error 0.061). Against the previous version: −0.033 (standard error 0.041). Within noise; kept, as both moves are never right.
- **Next:** patterns 2–4 (charge discipline, dead cards while behind, movement cards), and Fable's whole-turn planning design (`/tmp/fable-design`, to be reviewed before building).
- **Factorial:** `lookahead-caution:<threat>,<chance>`, for the overnight weight sweep.
