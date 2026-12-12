// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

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
  CAVALRY_LEADER("Cavalry Leader", 2, When.EITHER);

  /** Who plays a card, and broadly when. */
  public enum When { ORDERED_UNIT, OWN_TURN, OFF_TURN, EITHER }

  public final String title; public final int count; public final When when;
  Tactician(String t, int n, When w) { title = t; count = n; when = w; }
  @Override public String toString() { return title; }
}
