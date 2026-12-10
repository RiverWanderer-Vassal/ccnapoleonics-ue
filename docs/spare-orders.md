# Spare orders (LATE_ORDERS)

Mark's rulings of 18 Nov 2026. New games from 0.1.185; saved games replay as they were. Engine: `Game.lateFlex`,
`Game.lateOrderWindow`, `Orders.late`, `Tactics.lateNow`; test: `engine/test/ccnue/engine/LateOrdersTest.java`.

**Not in Touch move games**, nor yet in the EPIC, Grand Battle and multiplayer formats (those order through their own
cards and seats; they come next).

## Orders
- An order the Command card left unused may be given in the movement phase, and in the combat phase until the side's
  first combat is confirmed (Mark: "No ordering once the first combat has been designated and confirmed by the on-turn
  player"). On the board: click the unit (a Leader: his own figure); it is ordered and picked up to move.
- In the combat phase a spare order opens movement again; so does a click on an ordered unit that has not moved and has
  no target. A unit that has finished its move stays put.
- The movement and combat phases do not end by themselves while a spare order could still be given ("Moves done" /
  "Combat done" ends them).
- Not with Force March, Élan, Rally, Leadership or Give Them the Cold Steel (their orders are not counted one by one).
  Take Command: only while nothing in the command has moved.
- An order is taken back from the unit's right-click menu ("Cancel order"; until 0.1.234 by a second click on the unit picked up, which now puts it down: Mark, 23 Nov 2026, Hougoumont), when nothing in its chain has moved (Mark: "Only if
  nothing in the chain moved"): the unit, a Leader who was with it at the start of the turn, and under Take Command any
  piece of the command. Leader Bonus Orders and special rules' orders are never taken back. A unit that left its square
  keeps its order.

## Taking a move back
In the movement phase a click on the piece that has just moved takes the move back (an undo of that step, within Undo's
limits, so online too) and picks it up again: only the last step, a plain move that revealed nothing (no Garrison
choice, no dice, no card).

## Tactician cards
Played from the hand on the piece (not highlighted), in ordering, movement and the combat phase before the first combat:
- **Leader Bonus Orders** on a piece not yet ordered.
- **Short Supply** on a unit that has not moved.
- **Leader Unit Reform** on a unit that has not moved, with a Leader of its own who was with it or next to it **at the start
  of the turn** (his start-of-turn hex, not where he is now). The offer and the log name him and say which.
- On a unit given a spare order, before it moves: the cards the window after the orders offers.
