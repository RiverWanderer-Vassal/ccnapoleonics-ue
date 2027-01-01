// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.Action;
import java.util.*;

/**
 * Module versions (#360, core standard "Module versions: joining and opening"): a newer module plays every older game;
 * an older one is not expected to play a newer game, and says so plainly instead of failing part-way. Each game records
 * the version it was made with and the oldest that can play it, worked out here from the rule options and the actions it
 * uses. <b>Every new option, action type or override gets an entry here with the version that brings it.</b>
 * Game-only: CCN's options and actions (the compare and the message are possibly core).
 */
final class Versions {
  private Versions() {}
  /** Games that use nothing listed below: any module can play them (one from before these records ignores them). */
  static final String BASELINE = "0.1.0";
  /** Rule options (the START action's options) by the version that brought them. */
  static final Map<String, String> OPTION = new HashMap<>();
  /** Action types by the version that brought them. */
  static final Map<String, String> ACTION = new HashMap<>();
  /** Overrides (OVERRIDE|side|op|…) by the version that brought them. */
  static final Map<String, String> OVERRIDE = new HashMap<>();
  static {
    OPTION.put("TC_1115", "0.1.153");
    OPTION.put("FALLBACK_ONCE", "0.1.157");  // Leader Orders a Fall Back rolls once
    OPTION.put("CT_OTHER_COPY", "0.1.157");
    OPTION.put("STOP_HALT", "0.1.159");
    OPTION.put("LBO_ORDERING", "0.1.159");
    OPTION.put("FALLBACK_AFTER", "0.1.159");
    OPTION.put("ONE_BATTLE", "0.1.160");
    OPTION.put("SHORT_IGNORE", "0.1.160");
    OPTION.put("TAC_ENABLES", "0.1.170");    // a unit that could battle only with a card held is offered
    OPTION.put("MR_ANY_ORDER", "0.1.171");   // the Mother Russia dice in any order
    OPTION.put("MANUAL_TOOLS", "0.1.175");   // Rules OFF: Battalion Mass squares by counter
    OPTION.put("MR_FIRST", "0.1.178");       // the hands dealt after the Mother Russia roll
    OPTION.put("DEAL_LAST", "0.1.189");      // every format deals after its counters and the Mother Russia roll
    OPTION.put("MAJ_MORE", "0.1.178");       // Majority objectives: more hexes than the other side
    OPTION.put("CFR_ONE_LEADER", "0.1.181"); // Call Forward Reserves: a unit with its Leader does not join another Leader
    OPTION.put("TC_CHOICE", "0.1.181");      // Take Command: an order taken back goes to the Leader only when no other unit could take it
    OPTION.put("OWN_STRENGTH", "0.1.181");   // Manual: a unit's own strength (Göhrde, SS01) is its limit
    OPTION.put("LATE_ORDERS", "0.1.185");    // spare orders in the movement phase and before the first combat
    OPTION.put("IW_SQUARE", "0.1.192");      // a square may spend Iron Will counters on its flags
    OPTION.put("GAR_FLAGS", "0.1.237");      // Garrison: the original rule's flags (Hougoumont game fixes)
    OPTION.put("GAR_RETREAT", "0.1.237");    // Garrison: retreat out of the garrisoned hex
    OPTION.put("LBO_CONVERT", "0.1.237");    // Leader Bonus Orders converted
    OPTION.put("BB_NOCONFIRM", "0.1.237");   // no confirmation for a battle back with no dice
    OPTION.put("CDG_VIT_AUTO", "0.1.268");   // CDG rulings (Vitoria, extra cards, reshuffle)
    OPTION.put("CDG_RESHUFFLE", "0.1.268");
    OPTION.put("CDG_EXTRA", "0.1.268");
    OPTION.put("ARR_FIRSTHEX", "0.1.276");   // a marked entry hex is the first hex of movement (MD15)
    OPTION.put("IMP_KEEP", "0.1.281");       // the British impetuous rule kept outside B015
    OPTION.put("ARR_MOVED", "0.1.281");      // a piece still on its entry hex has moved one hex
    OPTION.put("ELAN_FIRST_CA", "0.1.285");  // Élan first, also when a Counter-attack copies it (Epic Friedland fixes)
    OPTION.put("LEADERSHIP_SEC", "0.1.285"); // Epic and Grand Battles: Leadership in a section with one of your Leaders
    OPTION.put("IIL_GROUND", "0.1.286");     // Inspired Infantry Leader not offered when the ground to take is forest, town or church
    OPTION.put("FS_NO_STAND", "0.1.324");    // Prussian Line Infantry: no +1 melee die on First Strike / Infantry Fight First
    OPTION.put("IIL_LIGHT", "0.1.287");      // ... but still offered to Light Infantry taking ground into a forest
    OPTION.put("SCEN_1201", "0.1.290");      // every Leader of Honor a scenario's rules name (honor lines)
    OPTION.put("SCEN_1214", "0.1.385");      // Victory Banner objectives on each scenario's own terms (VB_FORMAL option)
    OPTION.put("SCEN_1228", "0.1.523");      // battle-notes corrections: Iron Will and Mother Russia counts, BH14 and BH15 set-ups
    OPTION.put("SCEN_1229", "0.1.523");      // Crossing the Douro's Oporto on both its hexes; no formal-definitions option in Community battles
    OPTION.put("SCEN_1231", "0.1.538");      // terrain special rules as written (streams freed only of the stop keep their dice)
    OPTION.put("GU_ORDERS_ONLY", "0.1.395");    // a stopped card: no orders or Corps Command Stars, end-of-turn draws as normal (Borg)
    OPTION.put("GU_FIRST", "0.1.397");          // Epic: the Guerrilla Action asked once, before any card is ordered
    OPTION.put("EPIC_ONEPASS", "0.1.397");      // Epic: section chosen on the card as played, Courier Rack card first or second
    OPTION.put("EPIC_ONEPASS_ALL", "0.1.398");  // the same card play with 4 to 8 players and in Grand Battles (Corps Commanders too)
    OPTION.put("ROLL_FIRST", "0.1.231");     // Rally and Elan roll before Leader Unit Reform is played
    OPTION.put("TAC_BONUS", "0.1.192");      // combat Tactician cards when a bonus attack is declared
    OPTION.put("REVIEW_1118", "0.1.181");    // rules review fixes of 18 Nov 2026
    OPTION.put("FW_OUT", "0.1.181");         // cavalry battling out across Field Works: as the 2026 Terrain chart
    OPTION.put("FW_FRONT", "0.1.181");       // in front of Field Works: the facing diagrams' area
    OPTION.put("TC_REVERT", "0.1.169");      // Take Command: an order moved to the Leader comes back for another unit
    OPTION.put("SQ_FH", "0.1.168");          // a square may leave under Fire and Hold
    OPTION.put("CONFIRM_ROLLS", "0.1.164");  // Confirmed rolls (docs/confirmed-rolls.md)
    OPTION.put("CONFIRM_LIGHT", "0.1.232");  // light confirmations: the defender asked only with a choice (v4 profile)
    OPTION.put("REACT_FIT", "0.1.162");      // the reaction pause only when a reaction that fits could be held
    OPTION.put("MANUAL_ALL", "0.1.160");     // Manual for both sides together   // not room to retreat in full: the free flags ignored first     // the combat Tactician cards count for one battle // Leader Orders a Fall Back: dice and hits first, then the fall back   // Leader Bonus Orders while ordering, until movement starts      // no Take Ground out of terrain that stopped the unit's move  // Capable Tactician may take the other Capable Tactician card
    OPTION.put("BLOCKED_IGNORE", "0.1.157"); // no room to retreat: every flag it may ignore, without asking
    OPTION.put("HIDDEN_HANDS", "0.1.538"); // cards dealt to their holder only, on for new two-computer games (Mark, 31 Dec 2026)
    OPTION.put("CONVERT_TOTAL", "0.1.542"); // a converted v4 position: its banner count already holds the temporary objective banners
    OPTION.put("FIRST_REDRAW", "0.1.541"); // Vitoria: a hand with no card allowed for the first turn is shown and drawn again
    OPTION.put("HANDS_ROLLS", "0.1.540"); // hidden hands: each card tied to the dice rolled so far
    OPTION.put("BB_ASK", "0.1.538"); // asked at every battle back, with Decline (core v0.209.3)
    OPTION.put("REACT_SEEN", "0.1.524"); // reaction pause judged on the discard piles only, not the attacker's own hand (core v0.202.3)
    OPTION.put("FEWEST_IGNORE", "0.1.523"); // short retreat: the fewest free flags that save blocks, then as far as is free (Mark, 29 Dec 2026)
    OPTION.put("HTL_NEEDED", "0.1.156"); // Hold the Line Leader offered only when it would save a flag
    OPTION.put("SQ_1115", "0.1.153");    // leaving square in the movement phase    // Take Command: an order taken back goes to the Leader
    OVERRIDE.put("MANUAL", "0.1.146");   // Manual mode (#282)
    OVERRIDE.put("ROLL", "0.1.146");     // Manual: dice rolled by hand (#282 stage 2)
    OVERRIDE.put("DISCARDC", "0.1.146"); // Manual: a card discarded by name
    OVERRIDE.put("RETURNC", "0.1.335"); // classic-log reader: a draw the players never made, put back on the deck
    OVERRIDE.put("MANUAL:2", "0.1.146"); // Supervised Manual (#282 stage 3)
    OVERRIDE.put("PHASE:TURN", "0.1.146"); // rules back on at the start of a side's turn
    OVERRIDE.put("PLACE:ALONE", "0.1.175"); // Rules OFF: a unit moved without its Leader
    OVERRIDE.put("RECALL", "0.1.175");   // Rules OFF: a piece brought back, its banner off the track
    OVERRIDE.put("ELIM", "0.1.175");     // Rules OFF: eliminated onto the enemy's Banner track
    OVERRIDE.put("MARKER", "0.1.175");   // Rules OFF: markers and counters set by hand
    OVERRIDE.put("DISCARDT", "0.1.323"); // Rules OFF / Manual: a Tactician card discarded by name
    OVERRIDE.put("DICE", "0.1.230");     // CCN 5.2 dice ribbon: a count other than the rules', agreed
  }

  /** The oldest module that can play a game with these options and this history. */
  static String needs(Set<String> options, List<String> history) {
    String v = BASELINE;
    for (String o : options) v = max(v, OPTION.get(o));
    for (String h : history) {
      try {
        Action a = Action.decode(h);
        v = max(v, ACTION.get(a.type.name()));
        if (a.type == Action.Type.MOVE && a.args.size() > 1 && "unsquare".equals(a.arg(1))) v = max(v, "0.1.153");   // leaving square in the movement phase
        if (a.type == Action.Type.SETTING && a.args.size() > 1 && "STANDING".equals(a.arg(1))) v = max(v, "0.1.232");   // standing instructions (v4 profile)
        if (a.type == Action.Type.OVERRIDE && a.args.size() > 1) {
          v = max(v, OVERRIDE.get(a.arg(1)));
          for (int k = 2; k <= 4 && k < a.args.size(); k++) v = max(v, OVERRIDE.get(a.arg(1) + ":" + a.arg(k)));   // an operation's new form
        }
      } catch (RuntimeException e) { /* an action this module cannot read: the record it came with says what it needs */ }
    }
    return v;
  }
  static String max(String a, String b) { return b == null ? a : a == null ? b : compare(a, b) >= 0 ? a : b; }
  /** Numeric, part by part: 0.1.146 after 0.1.99. */
  static int compare(String a, String b) {
    String[] x = a.trim().split("\\."), y = b.trim().split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }
  static int num(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (NumberFormatException e) { return 0; } }
}
