// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Msg;
import ccnue.engine.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Which dice of a roll took effect (Mark, Eylau playtest 11 Nov 2026, [t8.4.186]: "don't circle dice that have no effect -
 * e.g. overkills and flags for an eliminated unit. Uncircle flags that get ignored"). Display only: worked out from the
 * game's own record (the roll, and the battle log after it), never from the rules, and nothing is changed.
 * <ul>
 * <li>hits: no more than the blocks the target lost to them (an overkill beyond its last block is not a hit that counted;
 *     a hit cancelled by a rule, e.g. Cuirassiers, is not counted either);</li>
 * <li>flags: none on a unit the hits eliminated; less the flags the unit ignored, as soon as it ignores them;</li>
 * <li>a roll at a lone Leader or a Leader casualty check: its sabres only when the Leader fell; never its flags.</li>
 * </ul>
 * While the roll is still being resolved (the hits not yet taken) its hits count up to the target's blocks.
 */
final class DiceEffect {
  private DiceEffect() {}

  /** {hit dice, flag dice} of roll i that took effect (each at most the dice showing such a face). */
  static int[] of(Game g, int i) {
    Combat.Roll r = g.rolls.get(i);
    List<Face> dice = faces(r);
    int hitDice = 0, flagDice = 0;
    for (Face f : dice) { if (r.hitFaces != null && r.hitFaces.contains(f)) hitDice++; else if (f == Face.FLAG) flagDice++; }
    if (r.hitFaces == null) return new int[] { 0, 0 };   // not a roll for hits (rally, initiative, a card's roll)
    Piece t = null; try { t = r.targetId >= 0 ? g.piece(r.targetId) : null; } catch (RuntimeException e) { t = null; }
    String res = r.result == null ? "" : r.result.key;
    // a Leader: the sabres count only when he fell; a flag is no hit on him
    if ((t != null && t.isLeader()) || r.title != null && "roll.leaderCheck".equals(r.title.key))
      return new int[] { "res.isHit".equals(res) || "res.caught".equals(res) ? hitDice : 0, 0 };
    if (t == null) return new int[] { hitDice, flagDice };
    int hits = hitDice, flags = flagDice;
    if (r.result != null && r.result.args.length > 0 && r.result.args[0] instanceof Integer) hits = Math.min(hits, (Integer) r.result.args[0]);
    if ("res.hitsFlags".equals(res) && r.result.args.length > 1 && r.result.args[1] instanceof Integer) flags = Math.min(flags, (Integer) r.result.args[1]);
    if ("res.retireHits".equals(res) || (r.title != null && "roll.attacksRetire".equals(r.title.key))) flags = 0;   // Retire and Reform: it goes anyway
    // what the battle log says happened to the target after this roll (until the next roll)
    int[] w = window(g, i);
    List<Msg> log = g.logMsgs();
    int lost = -1; boolean wiped = false; int ignored = 0;
    if (w != null) {
      for (int k = w[0] + 1; k < w[1]; k++) {
        Msg m = log.get(k);
        if (m.args.length < 2 || pid(m.args[0]) != t.id) continue;
        if (lost < 0 && hits > 0 && (m.key.equals("log.losesLeft") || m.key.equals("log.loses"))) { lost = (Integer) m.args[1]; wiped = m.key.equals("log.loses"); }
        if ((m.key.equals("log.ignoresFlags") || m.key.equals("log.autoIgnore")) && m.args[1] instanceof Integer) ignored += (Integer) m.args[1];
      }
    }
    int effHits;
    if (lost >= 0) effHits = Math.min(hits, lost);
    else if (w != null && !t.gone) effHits = Math.min(hits, t.blocks);   // not taken yet (or nothing to take)
    else effHits = t.gone ? 0 : hits;
    int effFlags = wiped || (t.gone && lost < 0 && hits > 0) ? 0 : Math.max(0, flags - ignored);
    return new int[] { effHits, effFlags };
  }

  /** The dice as shown (Lancers: the dice that stood, then the re-rolled ones). */
  static List<Face> faces(Combat.Roll r) {
    if (r.reroll != null && r.kept != null && !r.reroll.isEmpty()) { List<Face> l = new ArrayList<>(r.kept); l.addAll(r.reroll); return l; }
    return r.faces;
  }

  /**
   * The battle log's lines for roll i: {its own line, the line of the next roll (or the log's end)}, or null when its
   * line is not found. Found by its dice, from the end of the log back (the rolls of a step are the last lines).
   */
  static int[] window(Game g, int i) {
    List<Msg> log = g.logMsgs();
    int end = log.size(), at = -1;
    for (int j = g.rolls.size() - 1; j >= i; j--) {
      int m = find(log, g.rolls.get(j), end);
      if (m < 0) { if (j == i) return null; continue; }   // a roll with no line of its own: the next one's window stays
      if (j == i) { at = m; break; }
      end = m;
    }
    return at < 0 ? null : new int[] { at, end };
  }
  private static int find(List<Msg> log, Combat.Roll r, int before) {
    for (int k = before - 1; k >= Math.max(0, before - 80); k--) {
      Msg m = log.get(k);
      for (Object a : m.args) if (a instanceof Msg.Dice && ((Msg.Dice) a).faces.equals(r.faces) && samePiece(m, r)) return k;
    }
    return -1;
  }
  /** The line names the piece that rolled (the roll's title names it first), when the title names one. */
  private static boolean samePiece(Msg m, Combat.Roll r) {
    if (r.title == null || r.title.args.length == 0 || !(r.title.args[0] instanceof Msg.P)) return true;
    int id = ((Msg.P) r.title.args[0]).id;
    for (Object a : m.args) if (pid(a) == id) return true;
    return false;
  }
  /** A piece reference's id (the log keeps each piece with its hex: an At), or -1. */
  static int pid(Object a) { return a instanceof Msg.P ? ((Msg.P) a).id : a instanceof Msg.Ref ? ((Msg.Ref) a).id() : -1; }
}
