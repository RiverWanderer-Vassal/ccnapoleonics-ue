# Confirmed rolls (spec, Mark, 17 Nov 2026)

**The premise:** "I get to see what's happening, and I approve the changed state." No dice are rolled until the side about to
roll has set everything up and pressed to roll. Every change the other side makes is seen and acknowledged before play
goes on. This gives the pace of a VASSAL game, with time for Tactician cards and for changes of mind.

Rule option `CONFIRM_ROLLS`, chosen when a game is set out (both players play the same way). New games online between
people have it on by default. Saved games replay as they were.

## One combat

1. **The attacker sets up:**
   - He chooses the attacker and the target, and plays his cards on the attack.
   - The dice to be rolled, with their reasons, are shown to **both** players and update as he goes.
   - Until he presses Ready he may change his mind: another target, or none. Cards played on the attack come back to his hand (Mark, 17 Nov 2026) if he cancels the attack, if he takes the card back, or if the piece it was played for (an Artillery unit in a Grand Battery, say) is taken out of the attack. They are spent only when the attack goes ahead.
   - With **Touch move** on, nothing comes back: a card played stays played and a declared attack stands.
2. **The attacker confirms:** "Ready: 4 dice".
3. **The defender confirms:**
   - He is asked every time, card or not, so the pause says nothing about his hand.
   - He plays a reaction (First Strike, Battlefield Smoke, square, Retire and Reform, Hasty Square…) or none, and confirms.
4. **If the defender's play changed the roll**, the attacker acknowledges the new state in one of two ways:
   - **Seen**, a button that shows the new dice count;
   - or **a card in answer** (Battlefield Smoke against a First Strike, say). That goes back to the defender to acknowledge.

   This goes back and forth until a side presses Seen with nothing new played.
5. **The last button rolls.** Nothing rolls on its own.
6. **Battle back:** the same steps with the roles reversed. The defender sets up and confirms (the existing battle-back
   choice), the attacker sees it and may answer, and so on, then the roll.
7. **Leader checks:**
   - The side that caused the check rolls it, with a button. This is the side whose hits fell on the unit, so it is the attacker for the attack and the defender for the battle back.
   - The Leader's owner sees it first.
   - It is still a button pressed by that side (as now with the Leader pause).
   - **Hold the Line Leader:** the owner chooses the timing:
     - **before the check**, while the Leader is certainly there;
     - **or after it**, risking the roll: if the Leader survives he may not need the card.

     So when Hold the Line Leader could be played (judged from what the other side can see), the owner is asked before the check: play it now, or wait. If he waits and the Leader survives, it is offered again at the retreat, as now.
8. **Moves that follow combat** (retreats, Take Ground, Breakthrough, a Leader's retreat) need no approval. The display
   leaves enough time to take in each change: the dice settle, then the hits come off, then the move.
9. **Bonus attacks and Grand Battery:** the same steps.

## Computer, hot seat and email

- **Against the computer:**
  - The bot confirms and acknowledges at once, never waiting, and never sees more than a player would.
  - The person still sees each step and confirms his own.
- **Hot seat:** every step is asked, on the one screen.
- **By email** (Mark, 17 Nov 2026):
  - A pure acknowledgement ("Seen", with nothing that could be played) is not sent across: it would cost an email and decide nothing. Players are trusted not to look ahead in a log they are stepping through.
  - **Decisions on the other player's behalf:** the player whose turn it is may take the battle back and the other combat-phase decisions for the other player, but never card play: cards stay hidden, so a card reaction is still the other player's own. The other player usually accepts these when he steps through the log. He may override one at that point in the log, and play goes on from there in his way. (A follow-up to this spec: building the override means play after that point is replaced.)
- **Hidden information is never revealed:** a pause or a prompt depends only on what the other side can see.

## Engine shape

- **New decisions**, answered with `RESPOND`:
  - `CONFIRM` for the attacker: `READY`, or `CANCEL` back to the combat choice, logged;
  - `CONFIRM` for the defender: `SEEN` or a reaction;
  - `ACK` for an answer: `SEEN` or a card in answer.
- **Hold the Line Leader before a Leader check:** `RESPOND HTL_NOW` / `HTL_WAIT`.
- Each step is a logged action, so replays, undo and online play work as for every other step. A bot's answer is
  immediate, and pure acknowledgements by email are skipped.
- The dice preview is the existing `previewDice` with its reasons, shown on both boards from the decision itself, so
  nothing new travels between the players.
