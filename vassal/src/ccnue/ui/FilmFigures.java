// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Msg;
import ccue.engine.Side;
import ccue.results.RollInfo;
import java.util.*;

/**
 * "The battle in figures" at the end of a film, in the core order (CCA's, the parity standard; Mark, 28 Nov 2026):
 * turns; orders used; First Strikes; battle dice (melee and ranged) and the luckiest side; hits scored against those expected; objectives;
 * then CCN's own (squares formed, Combined Arms attacks, flags ignored, retreats, Leader casualty checks survived); blocks
 * and Leaders lost last. Every figure a whole number (Mark, 2 Dec 2026: "no need for fractions either - round it - so
 * the luck differential too"); a line that would read nothing but noughts is left out.
 */
public final class FilmFigures {
  private FilmFigures() {}
  static final Side[] SIDES = { Side.TOP, Side.BOTTOM };
  static int ix(Object s) { return s == Side.TOP || "TOP".equals(String.valueOf(s)) ? 0 : 1; }

  /** The card's lines: {style, text} (core ccue.film.FilmCards). */
  public static List<String[]> lines(Game g) {
    String a = I18n.side(g, Side.TOP), b = I18n.side(g, Side.BOTTOM);
    int[] turns = new int[2], fs = new int[2], squares = new int[2], ca = new int[2], ignored = new int[2],
        retreats = new int[2], checks = new int[2], dice = new int[2], hits = new int[2], melee = new int[2], ranged = new int[2];
    double[] expect = new double[2];
    int[][] ou = orders(g); int[] ordered = ou[0], used = ou[1];
    for (Msg m : g.logMsgs()) {
      Object o = m.args.length > 0 ? m.args[0] : null; Piece p = StoryReader.piece(g, o);
      switch (m.key) {
        case "log.turn": if (o != null) turns[ix(o)]++; break;
        case "log.playsFirstStrike": if (o != null) fs[ix(o)]++; break;
        case "log.formsSquare": case "log.hastySpare": if (p != null) squares[ix(p.side)]++; break;
        case "log.meleeAttackCA": case "log.bonusAttackCA": if (p != null) ca[ix(p.side)]++; break;
        case "log.ignoresFlags": if (p != null) ignored[ix(p.side)] += m.args.length > 1 && m.args[1] instanceof Integer ? (Integer) m.args[1] : 1; break;
        case "log.retreatsTo": case "log.retiresTo": case "log.retreatsOntoLeader": case "log.retiresOntoLeader": if (p != null) retreats[ix(p.side)]++; break;
        case "log.leaderSurvives": if (p != null) checks[ix(p.side)]++; break;
        default:
      }
    }
    // the battle dice: every roll for hits but a Leader's casualty check (GameFigures.luck)
    ccnue.results.CcnResults hooks = new ccnue.results.CcnResults(); List<String> die = hooks.die();
    for (int i = 0; i < g.rolls.size(); i++) {
      RollInfo x; try { x = hooks.roll(g, i); } catch (RuntimeException e) { continue; }
      if ("leader-check".equals(x.purpose) || x.hits < 0) continue;
      double e = x.expectedHits(die); if (Double.isNaN(e)) continue;
      int s = "TOP".equals(x.side) ? 0 : 1;
      dice[s] += x.faces.size(); hits[s] += x.hits; expect[s] += e;
      if ("ranged".equals(x.purpose)) ranged[s] += x.faces.size(); else if ("melee".equals(x.purpose) || "battle-back".equals(x.purpose) || "first-strike".equals(x.purpose)) melee[s] += x.faces.size();
    }
    List<String[]> out = new ArrayList<>();
    out.add(new String[] { "H", I18n.t("ui.film.stats") });
    out.add(new String[] { "B", turns[0] == turns[1] ? I18n.t("ui.film.statTurnsEach", turns[0]) : I18n.t("ui.film.statTurnsSides", a, turns[0], b, turns[1]) });
    if (ordered[0] + ordered[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statOrders", a, used[0], ordered[0], b, used[1], ordered[1]) });
    if (fs[0] + fs[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statFirstStrikes", a, fs[0], b, fs[1]) });
    // battle dice, a line for each side, melee and ranged apart, the luckiest side's figure at the end of its own line (Mark,
    // 2 Dec 2026: "separate battle dice onto two lines by side. Luckiest on one of those lines"); the luck differential is
    // its hits over those expected against the other side's, in whole hits
    long diff = expect[0] > 0 || expect[1] > 0 ? Math.round((hits[0] - expect[0]) - (hits[1] - expect[1])) : 0;
    for (int i = 0; i < 2; i++) {
      String dl = I18n.t("ui.film.statDiceSide", i == 0 ? a : b, melee[i] + ranged[i], melee[i], ranged[i]);
      if (diff != 0 && (diff > 0) == (i == 0)) dl += "    " + I18n.t("ui.film.statLuckiest", i == 0 ? a : b, Math.abs(diff));
      out.add(new String[] { "B", dl });
    }
    if (expect[0] > 0 || expect[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statHits", a, hits[0], expected(hits[0], expect[0]), b, hits[1], expected(hits[1], expect[1])) });
    int[] obj = { ccnue.results.GameFigures.objectiveBanners(g, Side.TOP), ccnue.results.GameFigures.objectiveBanners(g, Side.BOTTOM) };
    if (obj[0] + obj[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statObjectives", a, obj[0], b, obj[1]) });
    if (squares[0] + squares[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statSquares", a, squares[0], b, squares[1]) });
    if (ca[0] + ca[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statCombinedArms", a, ca[0], b, ca[1]) });
    if (ignored[0] + ignored[1] + retreats[0] + retreats[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statFlags", a, ignored[0], retreats[0], b, ignored[1], retreats[1]) });
    if (checks[0] + checks[1] > 0) out.add(new String[] { "B", I18n.t("ui.film.statLeaderChecks", a, checks[0], b, checks[1]) });
    Game start = ccnue.results.GameFigures.startOf(g);
    out.add(new String[] { "B", I18n.t("ui.film.statBlocks", a, ccnue.results.GameFigures.blocksLost(start, g, Side.TOP), b, ccnue.results.GameFigures.blocksLost(start, g, Side.BOTTOM))
        + "    " + I18n.t(ccnue.results.GameFigures.hasGuard(g) ? "ui.film.statLeaders" : "ui.film.statLeadersOnly", a, ccnue.results.GameFigures.leadersAndGuardLost(g, Side.TOP), b, ccnue.results.GameFigures.leadersAndGuardLost(g, Side.BOTTOM)) });
    return out;
  }
  /**
   * Orders possible, used and given by each side ({possible[TOP, BOTTOM], used[TOP, BOTTOM], ordered[TOP, BOTTOM]}): each
   * turn's ordered units (a Leader only when ordered on his own) against those that then moved or attacked, artillery
   * joining an attack (Combined Arms, Grand Battery) counting as used. Possible is the most units the card could have
   * ordered that turn, from the units able to take its orders (Orders.remaining at the order step), never fewer than were
   * ordered (Mark, 3 Dec 2026, MD15 v BernaBot 3cec77 [t24.3.488]: "Orders used is still wrong, surely?": it counted out of
   * the orders given, not out of those possible, so orders never given did not show). The film's end card and the game-over window both use it, so they agree (Mark, 2 Dec 2026,
   * Rolica v Bernabot [t23.1.340]: "Add Orders used out of (potential) ... to the game over summary").
   */
  public static int[][] orders(Game g) {
    int[] ordered = new int[2], used = new int[2], possible = new int[2];
    // replayed, each turn's ordered pieces against those that then moved or attacked
    try {
      Game r = new Game(g.scenario, new Random(0)); List<String> hist = g.encodedHistory();
      Set<Integer> turnOrdered = new HashSet<>(), turnActed = new HashSet<>(); Side turnSide = null; String turnLabel = ""; int turnPossible = 0;
      for (String h : hist) {
        int m0 = r.logMsgs().size();
        try { r.applyRecorded(Action.decode(h)); } catch (RuntimeException e) { continue; }
        for (int k = m0; k < r.logMsgs().size(); k++) {
          Msg m = r.logMsgs().get(k);
          if (m.key.equals("log.turn")) {
            if (turnSide != null) {
              if (Boolean.getBoolean("film.debug")) for (int id : turnOrdered) if (!turnActed.contains(id)) System.out.println("UNUSED " + turnLabel + ": " + I18n.piece(r, r.piece(id)));
              possible[ix(turnSide)] += Math.max(turnPossible, turnOrdered.size());
              ordered[ix(turnSide)] += turnOrdered.size(); turnOrdered.retainAll(turnActed); used[ix(turnSide)] += turnOrdered.size(); }
            turnLabel = r.log().get(k); turnPossible = 0;
            turnOrdered = new HashSet<>(); turnActed = new HashSet<>(); turnSide = m.args.length > 0 && m.args[0] instanceof Side ? (Side) m.args[0] : r.active();
          } else if (m.key.equals("log.moves") || m.key.equals("log.movesWith") || m.key.equals("log.movesOn")) {
            Piece p = StoryReader.piece(r, m.args[0]); if (p != null) turnActed.add(p.id);
          } else if (StoryReader.ATTACKS.contains(m.key) || m.key.equals("log.grandBattery")) {
            refs(r, m, turnActed);   // the attacker and any artillery joining it (Combined Arms, Grand Battery: Mark, 2 Dec 2026, "artillery didn't attack ?? really?")
          }
        }
        // the units ordered; a Leader only when ordered on his own, not one who goes with the unit he is attached to (Mark,
        // 2 Dec 2026: "leaders that start attached and aren't separately ordered shouldn't be tracked separately.. The
        // important thing is what the unit does")
        if (turnSide != null) for (Piece p : r.pieces()) if (p.side == turnSide && p.ordered && !p.gone && !(p.isLeader() && withUnit(r, p))) turnOrdered.add(p.id);
        // an order taken back (unordered, a spare order moved to another unit, a Leader leaving a unit he ordered) is no
        // order given (Mark, 3 Dec 2026, MD15 3cec77 French turn 13: two Line orders taken back still counted as unused)
        if (turnSide != null) for (Piece p : r.pieces()) if (p.side == turnSide && !p.ordered && !p.gone && !turnActed.contains(p.id)) turnOrdered.remove(p.id);
        // the orders the card could still give at its order step, with those already given
        ccnue.engine.Decision d = r.decision();
        if (turnSide != null && d != null && d.kind == ccnue.engine.Decision.Kind.ORDER && d.side == turnSide) {
          int now = 0; for (Piece p : r.pieces()) if (p.side == turnSide && p.ordered && !p.gone && !(p.isLeader() && withUnit(r, p))) now++;
          turnPossible = Math.max(turnPossible, now + Math.max(0, d.max));
        }
      }
      if (turnSide != null) { possible[ix(turnSide)] += Math.max(turnPossible, turnOrdered.size()); ordered[ix(turnSide)] += turnOrdered.size(); turnOrdered.retainAll(turnActed); used[ix(turnSide)] += turnOrdered.size(); }
    } catch (RuntimeException e) { Arrays.fill(ordered, 0); Arrays.fill(possible, 0); }
    return new int[][] { possible, used, ordered };
  }
  /** Every piece named in a log line, its joined lists included. */
  static void refs(Game g, Msg m, Set<Integer> into) {
    for (Object o : m.args) {
      if (o instanceof Msg) refs(g, (Msg) o, into);
      else if (o instanceof Msg.Join || o instanceof Collection) for (Object x : o instanceof Msg.Join ? ((Msg.Join) o).parts : (Collection<?>) o) { if (x instanceof Msg) refs(g, (Msg) x, into); else { Piece p = StoryReader.piece(g, x); if (p != null) into.add(p.id); } }
      else { Piece p = StoryReader.piece(g, o); if (p != null) into.add(p.id); }
    }
  }
  /** Is this Leader with a unit of his own side (attached)? */
  static boolean withUnit(Game g, Piece l) {
    if (l.hex == null) return false;
    for (Piece q : g.pieces()) if (q != l && !q.gone && !q.isLeader() && q.side == l.side && l.hex.equals(q.hex)) return true;
    return false;
  }
  static String expected(int hits, double expect) { long e = Math.round(expect); return e == hits ? I18n.t("ui.film.statAsExpected") : I18n.t("ui.film.statExpected", e); }

  /**
   * How the scenario's special rules played out, for the end of the film (Mark, 3 Dec 2026: "end of game special rules
   * idea - say something meaningful - in this case, what turn did the Prussians arrive - and what are the chances of
   * that?"; core film standard "The special rules, as they played out"). Each reinforcement group: the side's turn it
   * arrived in; for a timeline (dice) arrival also the chance of it coming that early or that late from the scenario's
   * own dice, or the chance of it never coming when it did not. A rule with nothing to report is left out; empty when
   * no rule has anything to say.
   */
  public static List<String[]> rules(Game g) {
    List<String[]> out = new ArrayList<>();
    Scenario sc = g.scenario; Scenario.Timeline t = sc.timeline;
    int[] turns = new int[2]; int rolls = 0; Set<Integer> arrived = new HashSet<>();
    for (Msg m : g.logMsgs()) {
      Object o = m.args.length > 0 ? m.args[0] : null;
      switch (m.key) {
        case "log.turn": if (o != null) turns[ix(o)]++; break;
        case "log.timelineRoll": rolls++; break;
        case "log.arrival": case "log.arrivalTurn": case "log.arrivalCards": case "log.arrivalNow": {
          if (!(o instanceof Side)) break;
          Side s = (Side) o; int idx = -1;
          for (int i = 0; i < sc.arrivals.size(); i++) { Scenario.Arrival r = sc.arrivals.get(i);
            if (r.side == s && !arrived.contains(i) && (!"log.arrival".equals(m.key) || m.args.length < 2 || Objects.equals(m.args[1], r.at))) { idx = i; break; } }
          if (idx < 0) break;
          arrived.add(idx); Scenario.Arrival r = sc.arrivals.get(idx);
          String who = group(g, r), when = I18n.side(g, s); int turn = Math.max(1, turns[ix(s)]);
          if ("log.arrival".equals(m.key) && t != null && t.side == s && rolls > 0) {
            double soon = arrivedBy(t, r.at, rolls), late = 1 - arrivedBy(t, r.at, rolls - 1);
            String line = soon < late && soon < 0.4 ? I18n.t("ui.film.ruleEarly", who, when, turn, pct(soon))
                : late < soon && late < 0.4 ? I18n.t("ui.film.ruleLate", who, when, turn, pct(late))
                : I18n.t("ui.film.ruleExpected", who, when, turn);
            out.add(new String[] { "B", line });
          } else out.add(new String[] { "B", I18n.t("ui.film.ruleArrived", who, when, turn) });
          break;
        }
        default:
      }
    }
    if (t != null && rolls > 0) for (int i = 0; i < sc.arrivals.size(); i++) {
      Scenario.Arrival r = sc.arrivals.get(i);
      if (arrived.contains(i) || r.side != t.side || r.turn > 0 || r.endTurn > 0 || r.trigger || r.at <= 0) continue;
      out.add(new String[] { "B", I18n.t("ui.film.ruleNever", group(g, r), g.timeline(), r.at, pct(1 - arrivedBy(t, r.at, rolls))) });
    }
    if (!out.isEmpty()) out.add(0, new String[] { "H", I18n.t("ui.film.rulesHead") });
    return out;
  }
  /** A reinforcement group by its nation ("Prussian"), else its side. */
  static String group(Game g, Scenario.Arrival r) {
    return r.nation != null ? I18n.text().rawOr("nation." + r.nation.name(), r.nation.name()) : I18n.side(g, r.side);
  }
  /** The chance a timeline has reached {@code at} within {@code n} of its rolls, from its dice and face. */
  static double arrivedBy(Scenario.Timeline t, int at, int n) {
    if (n <= 0) return at <= 0 ? 1 : 0;
    int k = 0; for (Types.Face f : Types.Face.DIE) if (f == t.face) k++;
    double p = k / (double) Types.Face.DIE.length;
    return t.not ? ccue.film.Luck.atLeast(n, at, Math.pow(1 - p, t.dice)) : ccue.film.Luck.atLeast(n * t.dice, at, p);
  }
  /** A chance as a whole percentage, never 0 or 100 for what could have gone either way. */
  static int pct(double p) { return (int) Math.max(1, Math.min(99, Math.round(p * 100))); }
}
