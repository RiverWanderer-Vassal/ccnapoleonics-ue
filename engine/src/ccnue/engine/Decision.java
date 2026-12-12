// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import java.util.*;

/** What the engine is waiting for: who must act, what kind of input, and the legal choices. */
public final class Decision {
  public enum Kind {
    PLAY_CARD,        // active player plays a Command card (cards = hand)
    ORDER,            // select units/leaders to order (pieces = orderable), ORDERS_DONE to finish
    ORDER_SECTION,    // Force March: choose a section (options = LEFT/CENTER/RIGHT)
    MOVE,             // move ordered pieces, MOVES_DONE to finish
    COMBAT,           // pick an ordered unit and a target, COMBAT_DONE to finish
    RESPOND,          // defender's response to a declared melee (options)
    IGNORE_FLAGS,     // owner chooses how many flags to ignore (0..max)
    RETREAT,          // owner chooses the next retreat hex (hexes)
    LEADER_CHECK,
    BATTLE_BACK,      // the defender may battle back: RESPOND BB:YES / BB:NO / BB:TURN (yes, and don't ask again this turn)     // the other side rolls a Leader casualty check: RESPOND LEADER_CHECK (pieces = the Leader) — a pause so both see it
    LEADER_RETREAT,   // owner chooses a leader's retreat destination (hexes; "OFF" in options for off-map)
    ADVANCE,          // take ground / breakthrough hex (hexes), or DECLINE
    BONUS_ATTACK,     // cavalry bonus attack target (hexes), or DECLINE
    CHOOSE_CARD,      // Scout: keep one of the drawn cards (cards)
    SELECT_PIECE,     // generic piece pick (Short Supply target, Élan / Rally allocation)
    SELECT_HEX,       // generic hex pick (Short Supply destination)
    GAME_OVER,
    ASSIGN            // EPIC with 4 players: the Commander in Chief keeps one of the two cards and gives the other to his sub-commander (options "0" / "1": the card he keeps)
  }

  public final Kind kind;
  public final Side side;
  /** English prompt (logs, tests); the UI renders {@link #msg} in the reader's language. */
  public final String prompt;
  public final Msg msg;
  public final List<Hex> hexes = new ArrayList<>();
  public final List<Integer> pieces = new ArrayList<>();
  public final List<Card> cards = new ArrayList<>();
  public final List<String> options = new ArrayList<>();
  public int max;             // IGNORE_FLAGS maximum, or remaining selections
  public boolean canDecline;  // DECLINE allowed

  public Decision(Kind k, Side s, Msg msg, String english) { kind = k; side = s; this.msg = msg; this.prompt = english; }
  @Override public String toString() {
    return kind + " (" + side + "): " + prompt + (hexes.isEmpty() ? "" : " hexes=" + hexes) + (pieces.isEmpty() ? "" : " pieces=" + pieces)
        + (options.isEmpty() ? "" : " options=" + options) + (cards.isEmpty() ? "" : " cards=" + cards);
  }
}
