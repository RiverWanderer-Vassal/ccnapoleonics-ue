// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * The 50 Tactician cards of the Generals, Marshals & Tacticians expansion (27 kinds). {@link #when} says when a card is
 * played: by the side on turn (its ordered units, or a moment of its turn), by the side not on turn (reacting to an
 * attack), or by either side. Rules: GM&T rule book (2023) and Richard Borg's rulings on commandsandcolors.net.
 */
public enum Tactician {
  ARTILLERY_COMBAT_BONUS("Artillery Combat Bonus", 2, When.ORDERED_UNIT),
  ARTILLERY_REPOSITION("Artillery Reposition", 2, When.ORDERED_UNIT),
  BREAK_THE_SQUARE("Break The Square", 2, When.ORDERED_UNIT),
  CAVALRY_FORWARD("Cavalry Forward", 2, When.ORDERED_UNIT),
  INFANTRY_FORWARD_LEADER("Infantry Forward Leader", 2, When.ORDERED_UNIT),
  INFANTRY_MELEE_LEADER("Infantry Melee Leader", 2, When.ORDERED_UNIT),
  INFANTRY_RANGED_LEADER("Infantry Ranged Leader", 2, When.ORDERED_UNIT),
  INSPIRED_INFANTRY_LEADER("Inspired Infantry Leader", 2, When.ORDERED_UNIT),
  LIGHT_INFANTRY_SKIRMISH("Light Infantry Skirmish", 2, When.ORDERED_UNIT),
  LOOP_HOLE_BUILDINGS("Loop-Hole Buildings", 1, When.ORDERED_UNIT),
  SAPPERS("Sappers", 1, When.ORDERED_UNIT),
  SUPERB_INFANTRY_TRAINING("Superb Infantry Training", 2, When.ORDERED_UNIT),
  LEADER_BONUS_ORDERS("Leader Bonus Orders", 3, When.OWN_TURN),
  LEADER_UNIT_REFORM("Leader Unit Reform", 3, When.OWN_TURN),
  SHORT_SUPPLY("Short Supply", 1, When.OWN_TURN),
  CALL_FORWARD_RESERVES("Call Forward Reserves", 2, When.OWN_TURN),
  CAPABLE_TACTICIAN("Capable Tactician", 2, When.OWN_TURN),
  FIRST_STRIKE("First Strike", 1, When.OFF_TURN),
  INFANTRY_COMBAT_FIRST("Infantry Combat First", 2, When.OFF_TURN),
  ARTILLERY_CANISTER("Artillery Canister", 2, When.OFF_TURN),
  CHARGE_IF_CHARGED("Charge if Charged", 2, When.OFF_TURN),
  LEADER_ORDERS_FALL_BACK("Leader Orders a Fall Back", 2, When.OFF_TURN),
  HASTY_SQUARE("Hasty Square", 1, When.OFF_TURN),
  HOLD_THE_LINE_LEADER("Hold the Line Leader", 2, When.OFF_TURN),
  BATTLE_BACK_BONUS("Battle Back Bonus", 2, When.OFF_TURN),
  BATTLEFIELD_SMOKE("Battlefield Smoke", 1, When.EITHER),
  CAVALRY_LEADER("Cavalry Leader", 2, When.EITHER),
  // hidden hands (HiddenHands): stand-ins for Tactician cards this computer may not see; in no deck (count 0)
  T01("Hidden card", 0, When.EITHER), T02("Hidden card", 0, When.EITHER), T03("Hidden card", 0, When.EITHER), T04("Hidden card", 0, When.EITHER), T05("Hidden card", 0, When.EITHER), T06("Hidden card", 0, When.EITHER), T07("Hidden card", 0, When.EITHER), T08("Hidden card", 0, When.EITHER), T09("Hidden card", 0, When.EITHER), T10("Hidden card", 0, When.EITHER), T11("Hidden card", 0, When.EITHER), T12("Hidden card", 0, When.EITHER), T13("Hidden card", 0, When.EITHER), T14("Hidden card", 0, When.EITHER), T15("Hidden card", 0, When.EITHER), T16("Hidden card", 0, When.EITHER), T17("Hidden card", 0, When.EITHER), T18("Hidden card", 0, When.EITHER), T19("Hidden card", 0, When.EITHER), T20("Hidden card", 0, When.EITHER), T21("Hidden card", 0, When.EITHER), T22("Hidden card", 0, When.EITHER), T23("Hidden card", 0, When.EITHER), T24("Hidden card", 0, When.EITHER), T25("Hidden card", 0, When.EITHER), T26("Hidden card", 0, When.EITHER), T27("Hidden card", 0, When.EITHER), T28("Hidden card", 0, When.EITHER), T29("Hidden card", 0, When.EITHER), T30("Hidden card", 0, When.EITHER), T31("Hidden card", 0, When.EITHER), T32("Hidden card", 0, When.EITHER), T33("Hidden card", 0, When.EITHER), T34("Hidden card", 0, When.EITHER), T35("Hidden card", 0, When.EITHER), T36("Hidden card", 0, When.EITHER), T37("Hidden card", 0, When.EITHER), T38("Hidden card", 0, When.EITHER), T39("Hidden card", 0, When.EITHER), T40("Hidden card", 0, When.EITHER), T41("Hidden card", 0, When.EITHER), T42("Hidden card", 0, When.EITHER), T43("Hidden card", 0, When.EITHER), T44("Hidden card", 0, When.EITHER), T45("Hidden card", 0, When.EITHER), T46("Hidden card", 0, When.EITHER), T47("Hidden card", 0, When.EITHER), T48("Hidden card", 0, When.EITHER), T49("Hidden card", 0, When.EITHER), T50("Hidden card", 0, When.EITHER);

  /** Who plays a card, and broadly when. */
  public enum When { ORDERED_UNIT, OWN_TURN, OFF_TURN, EITHER }

  public final String title; public final int count; public final When when;
  Tactician(String t, int n, When w) { title = t; count = n; when = w; }
  /** A stand-in for a card this computer may not see (hidden hands), not a card of the deck. */
  public boolean isHidden() { return ordinal() >= T01.ordinal(); }
  /** The cards of the deck (no stand-ins). */
  public static List<Tactician> cards() { List<Tactician> l = new ArrayList<>(); for (Tactician t : values()) if (!t.isHidden()) l.add(t); return l; }
  @Override public String toString() { return title; }
}
