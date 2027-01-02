// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.Action;
import ccue.engine.RuleVersions;
import java.util.*;

/**
 * Module versions (#360, core standard "Module versions: joining and opening"; the list itself is core's RuleVersions,
 * v0.249.0): a newer module plays every older game; an older one is not expected to play a newer game, and says so plainly
 * instead of failing part-way. Each game records the version it was made with and the oldest that can play it, worked out
 * here from the rule options and the actions it uses, never newer than this module (a build numbered below an entry still
 * plays its own games). <b>Every new option, action type or override gets an entry here with the version that brings it</b>:
 * VersionsTest fails on an option a new game switches on that has none.
 * Versions of the entries added on 2 Jan 2027 were read from the first release that started games with them (the release
 * tags of this repository and of ccnapoleonics-ue-archive); everything from before 0.1.146, when this list began, is old().
 * Game-only: CCN's options and actions.
 */
final class Versions {
  private Versions() {}
  /** Games that use nothing listed below: any module can play them (one from before these records ignores them). */
  static final String BASELINE = "0.1.0";
  static final RuleVersions LIST = new RuleVersions(BASELINE);
  static {
    // options from before this list (0.1.130 to 0.1.142, and the module's own: dice, bots, matches, decks, optional rules)
    LIST.old(
      "RETREAT_ROUTES", "SEEDED", "LEADER_PAUSE", "AUTO_IGNORE", "CFR_RB", "REACT_PAUSE", "MARCH", "GUSEC", "TACTIC_SEC",
      "TAC_TIMING", "TAC_TIMING2", "CFR_HEXES", "FALLBACK_STAY", "FW_HALT", "CT_LAST", "SQUARE_KEEPS_CARD", "ICONIC",
      "OBJ_HELD_START", "ELAN_FIRST", "GU_ROLL", "ROCKETS", "ELAN_WILD", "RU_MI_DOWN", "CARDS_2611", "CA_COPY",
      "LEADER_ONE", "FW_TERRAIN", "PLACE_MOVES", "LIS_MOVE", "SHAKEDOWN_1110", "RULES_1110B", "SHAKEDOWN_1110C",
      "TC_1110", "ANSWERS_1110", "ANSWERS_1110B", "SCEN_1110", "IW_PRUSSIAN", "SCEN_1111", "SCEN_1113", "SCEN_1114",
      "SCEN_1115", "SCEN_1116", "SCEN_1117", "SCEN_1118", "FIX_1111", "FIX_1111B", "IFL_ENGINE", "IFL_HOLD",
      "FIX_1111C", "ANSWERS_1112", "VB_REOCCUPY", "DICE", "AI", "MATCH", "PLAYERS", "SOLO", "DECK", "GRAND_BATTERY",
      "GARRISON", "CLASSIC_CARDS", "SWAP_FACE", "LATE_WAR", "SUVOROV", "NO_HIDDEN_HANDS");
    LIST.option("TC_1115", "0.1.153");
    LIST.option("FALLBACK_ONCE", "0.1.157");   // Leader Orders a Fall Back rolls once
    LIST.option("CT_OTHER_COPY", "0.1.157");
    LIST.option("STOP_HALT", "0.1.159");
    LIST.option("LBO_ORDERING", "0.1.159");
    LIST.option("FALLBACK_AFTER", "0.1.159");
    LIST.option("ONE_BATTLE", "0.1.160");
    LIST.option("SHORT_IGNORE", "0.1.160");
    LIST.option("TAC_ENABLES", "0.1.170");   // a unit that could battle only with a card held is offered
    LIST.option("MR_ANY_ORDER", "0.1.171");   // the Mother Russia dice in any order
    LIST.option("MANUAL_TOOLS", "0.1.175");   // Rules OFF: Battalion Mass squares by counter
    LIST.option("MR_FIRST", "0.1.178");   // the hands dealt after the Mother Russia roll
    LIST.option("DEAL_LAST", "0.1.189");   // every format deals after its counters and the Mother Russia roll
    LIST.option("MAJ_MORE", "0.1.178");   // Majority objectives: more hexes than the other side
    LIST.option("CFR_ONE_LEADER", "0.1.181");   // Call Forward Reserves: a unit with its Leader does not join another Leader
    LIST.option("TC_CHOICE", "0.1.181");   // Take Command: an order taken back goes to the Leader only when no other unit could take it
    LIST.option("OWN_STRENGTH", "0.1.181");   // Manual: a unit's own strength (Göhrde, SS01) is its limit
    LIST.option("LATE_ORDERS", "0.1.185");   // spare orders in the movement phase and before the first combat
    LIST.option("IW_SQUARE", "0.1.192");   // a square may spend Iron Will counters on its flags
    LIST.option("GAR_FLAGS", "0.1.237");   // Garrison: the original rule's flags (Hougoumont game fixes)
    LIST.option("GAR_RETREAT", "0.1.237");   // Garrison: retreat out of the garrisoned hex
    LIST.option("LBO_CONVERT", "0.1.237");   // Leader Bonus Orders converted
    LIST.option("BB_NOCONFIRM", "0.1.237");   // no confirmation for a battle back with no dice
    LIST.option("CDG_VIT_AUTO", "0.1.268");   // CDG rulings (Vitoria, extra cards, reshuffle)
    LIST.option("CDG_RESHUFFLE", "0.1.268");
    LIST.option("CDG_EXTRA", "0.1.268");
    LIST.option("ARR_FIRSTHEX", "0.1.276");   // a marked entry hex is the first hex of movement (MD15)
    LIST.option("IMP_KEEP", "0.1.281");   // the British impetuous rule kept outside B015
    LIST.option("ARR_MOVED", "0.1.281");   // a piece still on its entry hex has moved one hex
    LIST.option("ELAN_FIRST_CA", "0.1.285");   // Élan first, also when a Counter-attack copies it (Epic Friedland fixes)
    LIST.option("LEADERSHIP_SEC", "0.1.285");   // Epic and Grand Battles: Leadership in a section with one of your Leaders
    LIST.option("IIL_GROUND", "0.1.286");   // Inspired Infantry Leader not offered when the ground to take is forest, town or church
    LIST.option("FS_NO_STAND", "0.1.324");   // Prussian Line Infantry: no +1 melee die on First Strike / Infantry Fight First
    LIST.option("IIL_LIGHT", "0.1.287");   // ... but still offered to Light Infantry taking ground into a forest
    LIST.option("SCEN_1201", "0.1.290");   // every Leader of Honor a scenario's rules name (honor lines)
    LIST.option("SCEN_1214", "0.1.385");   // Victory Banner objectives on each scenario's own terms (VB_FORMAL option)
    LIST.option("SCEN_1228", "0.1.523");   // battle-notes corrections: Iron Will and Mother Russia counts, BH14 and BH15 set-ups
    LIST.option("SCEN_1229", "0.1.523");   // Crossing the Douro's Oporto on both its hexes; no formal-definitions option in Community battles
    LIST.option("SCEN_1231", "0.1.538");   // terrain special rules as written (streams freed only of the stop keep their dice)
    LIST.option("GU_ORDERS_ONLY", "0.1.395");   // a stopped card: no orders or Corps Command Stars, end-of-turn draws as normal (Borg)
    LIST.option("GU_FIRST", "0.1.397");   // Epic: the Guerrilla Action asked once, before any card is ordered
    LIST.option("EPIC_ONEPASS", "0.1.397");   // Epic: section chosen on the card as played, Courier Rack card first or second
    LIST.option("EPIC_ONEPASS_ALL", "0.1.398");   // the same card play with 4 to 8 players and in Grand Battles (Corps Commanders too)
    LIST.option("ROLL_FIRST", "0.1.231");   // Rally and Elan roll before Leader Unit Reform is played
    LIST.option("TAC_BONUS", "0.1.192");   // combat Tactician cards when a bonus attack is declared
    LIST.option("REVIEW_1118", "0.1.181");   // rules review fixes of 18 Nov 2026
    LIST.option("FW_OUT", "0.1.181");   // cavalry battling out across Field Works: as the 2026 Terrain chart
    LIST.option("FW_FRONT", "0.1.181");   // in front of Field Works: the facing diagrams' area
    LIST.option("TC_REVERT", "0.1.169");   // Take Command: an order moved to the Leader comes back for another unit
    LIST.option("SQ_FH", "0.1.168");   // a square may leave under Fire and Hold
    LIST.option("CONFIRM_ROLLS", "0.1.164");   // Confirmed rolls (docs/confirmed-rolls.md)
    LIST.option("CONFIRM_LIGHT", "0.1.232");   // light confirmations: the defender asked only with a choice (v4 profile)
    LIST.option("REACT_FIT", "0.1.162");   // the reaction pause only when a reaction that fits could be held
    LIST.option("MANUAL_ALL", "0.1.160");   // Manual for both sides together
    LIST.option("BLOCKED_IGNORE", "0.1.157");   // no room to retreat: every flag it may ignore, without asking
    LIST.option("HIDDEN_HANDS", "0.1.538");   // cards dealt to their holder only, on for new two-computer games (Mark, 31 Dec 2026)
    LIST.option("CONVERT_TOTAL", "0.1.542");   // a converted v4 position: its banner count already holds the temporary objective banners
    LIST.option("SCEN_0102", "0.1.547");   // GG07 Marengo: six French cards after turn 3, the brook's western hexes fordable
    LIST.option("SCEN_0102B", "0.1.549");   // GG07 Marengo: battling into the Fontanone costs no die, only out of it
    LIST.option("EVAC_LIST", "0.1.546");   // a unit evacuated off the board (PF04) is no longer offered by the step before; no unit left to battle ends the turn
    LIST.option("FIRST_REDRAW", "0.1.541");   // Vitoria: a hand with no card allowed for the first turn is shown and drawn again
    LIST.option("HANDS_ROLLS", "0.1.540");   // hidden hands: each card tied to the dice rolled so far
    LIST.option("BB_ASK", "0.1.538");   // asked at every battle back, with Decline (core v0.209.3)
    LIST.option("REACT_SEEN", "0.1.524");   // reaction pause judged on the discard piles only, not the attacker's own hand (core v0.202.3)
    LIST.option("FEWEST_IGNORE", "0.1.523");   // short retreat: the fewest free flags that save blocks, then as far as is free (Mark, 29 Dec 2026)
    LIST.option("HTL_NEEDED", "0.1.156");   // Hold the Line Leader offered only when it would save a flag
    LIST.option("SQ_1115", "0.1.153");   // leaving square in the movement phase
    // found missing on 2 Jan 2027 (core v0.249.0's check)
    LIST.option("SCEN_1123", "0.1.235");   // scenario fixes of 23 Nov 2026
    LIST.option("SCEN_1123B", "0.1.238");
    LIST.option("SCEN_1123C", "0.1.241");
    LIST.option("SQ_HEXES", "0.1.312");   // a square loses a block for each hex of retreat (Mark, 3 Dec 2026)
    LIST.option("ROUTE_BEST", "0.1.346");   // retreats take the best legal route
    LIST.option("RETREAT_THROUGH", "0.1.370");   // retreat through an objective
    LIST.option("SQ_SPARE", "0.1.431");   // a square on a spare marker
    LIST.option("EPIC_CA_END", "0.1.484");   // Epic card rule
    LIST.option("SQ_AUTO", "0.1.491");   // automatic square
    LIST.option("FACES_WITHDRAWN", "0.1.497");   // the designer's Short Supply faces withdrawn
    LIST.option("ONE_LEADER_CHECK", "0.1.521");   // one Leader check
    LIST.option("EPIC_AF_DISCARD", "0.1.521");   // Epic card rule
    LIST.option("GB1_PLAYED_ONCE", "0.1.521");   // Grand Battles rule
    LIST.option("GB1_FULL_PLAYS", "0.1.521");   // Grand Battles rule
    LIST.option("BOUNCE_ALWAYS", "0.1.533");   // a square's flags against cavalry never ignored
    LIST.option("TYPE_SECTIONS", "0.1.533");   // cards naming a unit type need a section with some
    LIST.option("UPDATED_FACES", "0.1.468");   // module: updated card faces
    LIST.option("END_CONFIRM", "0.1.476");   // module: confirm the end of a turn
    LIST.option("ICONIC_OFF", "0.1.484");   // module: iconic units turned off
    LIST.option("HIDDEN_TAC", "0.1.538");   // module: hidden Tactician hands (with HIDDEN_HANDS)
    LIST.option("TOURNAMENT", "0.1.523");   // module: a tournament game
    LIST.option("VB_FORMAL", "0.1.385");   // scenario option: GMT's formal Victory Banner definitions
    LIST.option("SQ_ORIGINAL", "0.1.385");   // scenario option: the Sand Quarry as first written
    LIST.other("OVERRIDE", "MANUAL", "0.1.146");   // Manual mode (#282)
    LIST.other("OVERRIDE", "ROLL", "0.1.146");   // Manual: dice rolled by hand (#282 stage 2)
    LIST.other("OVERRIDE", "DISCARDC", "0.1.146");   // Manual: a card discarded by name
    LIST.other("OVERRIDE", "RETURNC", "0.1.335");   // classic-log reader: a draw the players never made, put back on the deck
    LIST.other("OVERRIDE", "MANUAL:2", "0.1.146");   // Supervised Manual (#282 stage 3)
    LIST.other("OVERRIDE", "PHASE:TURN", "0.1.146");   // rules back on at the start of a side's turn
    LIST.other("OVERRIDE", "PLACE:ALONE", "0.1.175");   // Rules OFF: a unit moved without its Leader
    LIST.other("OVERRIDE", "RECALL", "0.1.175");   // Rules OFF: a piece brought back, its banner off the track
    LIST.other("OVERRIDE", "ELIM", "0.1.175");   // Rules OFF: eliminated onto the enemy's Banner track
    LIST.other("OVERRIDE", "MARKER", "0.1.175");   // Rules OFF: markers and counters set by hand
    LIST.other("OVERRIDE", "DISCARDT", "0.1.323");   // Rules OFF / Manual: a Tactician card discarded by name
    LIST.other("OVERRIDE", "DICE", "0.1.230");   // CCN 5.2 dice ribbon: a count other than the rules', agreed
    LIST.other("ACTION", "MOVE:unsquare", "0.1.153");     // leaving square in the movement phase
    LIST.other("ACTION", "SETTING:STANDING", "0.1.232");  // standing instructions (v4 profile)
  }

  /** The oldest module that can play a game with these options and this history (never newer than this module). */
  static String needs(Set<String> options, List<String> history) {
    List<String[]> used = new ArrayList<>();
    for (String h : history) {
      try {
        Action a = Action.decode(h);
        used.add(new String[] { "ACTION", a.type.name() });
        if (a.type == Action.Type.MOVE && a.args.size() > 1 && "unsquare".equals(a.arg(1))) used.add(new String[] { "ACTION", "MOVE:unsquare" });
        if (a.type == Action.Type.SETTING && a.args.size() > 1 && "STANDING".equals(a.arg(1))) used.add(new String[] { "ACTION", "SETTING:STANDING" });
        if (a.type == Action.Type.OVERRIDE && a.args.size() > 1) {
          used.add(new String[] { "OVERRIDE", a.arg(1) });
          for (int k = 2; k <= 4 && k < a.args.size(); k++) used.add(new String[] { "OVERRIDE", a.arg(1) + ":" + a.arg(k) });   // an operation's new form
        }
      } catch (RuntimeException e) { /* an action this module cannot read: the record it came with says what it needs */ }
    }
    return LIST.needs(options, used, CCNUEModule.VERSION);
  }
  static String max(String a, String b) { return RuleVersions.max(a, b); }
  /** Numeric, part by part: 0.1.146 after 0.1.99. */
  static int compare(String a, String b) { return RuleVersions.compare(a, b); }
}
