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
    return ccue.engine.DiceEffect.settle(hits, flags, lost, wiped, ignored, w != null, t.gone, t.blocks);
  }

  /** The dice as shown (Lancers: the dice that stood, then the re-rolled ones). */
  static List<Face> faces(Combat.Roll r) {
    if (r.reroll != null && r.kept != null && !r.reroll.isEmpty()) { List<Face> l = new ArrayList<>(r.kept); l.addAll(r.reroll); return l; }
    return r.faces;
  }

  /** The battle log's lines for roll i: {its own line, the next roll's line (or the log's end)}, or null (core
   *  {@link ccue.engine.DiceEffect#window}): its line shows its dice and names the piece its title names first. */
  static int[] window(Game g, int i) {
    return ccue.engine.DiceEffect.window(g.logMsgs(), g.rolls.size(), i, j -> {
      Combat.Roll r = g.rolls.get(j);
      int id = r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof Msg.P ? ((Msg.P) r.title.args[0]).id : -1;
      return m -> ccue.engine.DiceEffect.rollLine(m, r.faces, id);
    }, 80);
  }
  /** A piece reference's id (the log keeps each piece with its hex: an At), or -1. */
  static int pid(Object a) { return ccue.engine.DiceEffect.pid(a); }
}
