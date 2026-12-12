// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * A battle plan for one side of one scenario, written before play (bot thread, 15 Nov 2026: Mark's idea of a plan per
 * scenario, drawn from how the battle went in tournament play and the general guidance). The Stronger keeps its own
 * search; the plan only adds a term to its position score: press where the plan attacks, keep out of reach where it
 * holds, take and keep its objectives. "No plan survives contact with the enemy": the plan is phased, and its switches
 * change a section's posture when the battle turns (banners, contact, turn).
 *
 * <p>Text format (one item a line; '#' starts a comment):
 * <pre>
 * phase Opening until myturn>=5 or contact
 *   LEFT attack          (attack, advance, hold or refuse; LEFT/CENTER/RIGHT from this side's own view)
 *   CENTER hold
 *   objective 3,9        (a hex to take or keep)
 * phase Assault          (the last phase has no until)
 *   ...
 * switch if behind>=2: CENTER attack, RIGHT attack     (overrides while its condition holds)
 * </pre>
 * Conditions: myturn>=N (this side's turns), mybanners>=N, theirbanners>=N, ahead>=N, behind>=N (banner difference),
 * contact (a unit of each side adjacent), joined with "or".
 */
public final class BattlePlan {
  public enum Posture { ATTACK, ADVANCE, HOLD, REFUSE }
  static final double W_ATTACK = Double.parseDouble(System.getProperty("ai.plan.attack", "0.6")), W_HOLD = Double.parseDouble(System.getProperty("ai.plan.hold", "0.3")),
    W_REFUSE = Double.parseDouble(System.getProperty("ai.plan.refuse", "0.3")), W_OBJ = Double.parseDouble(System.getProperty("ai.plan.obj", "1.5")),
    SCALE = Double.parseDouble(System.getProperty("ai.plan.scale", "1"));   // the whole plan term, for dose tests (Mark, 15 Nov 2026: a bad plan, or a good one overdone?)

  static final class Phase { String name; List<String> until = new ArrayList<>(); EnumMap<Board.Flank, Posture> sections = new EnumMap<>(Board.Flank.class); List<Board.Hex> objectives = new ArrayList<>(); }
  static final class Switch { List<String> when = new ArrayList<>(); EnumMap<Board.Flank, Posture> sections = new EnumMap<>(Board.Flank.class); }
  final List<Phase> phases = new ArrayList<>(); final List<Switch> switches = new ArrayList<>();
  public final String text;

  BattlePlan(String text) { this.text = text; }

  /** The plan shipped for a scenario and side (ccnue/plans/&lt;code&gt;-&lt;SIDE&gt;.plan), or null. Read once. */
  public static BattlePlan forScenario(String code, Side side) {
    String key = code + "-" + side;
    synchronized (SHIPPED) {
      if (!SHIPPED.containsKey(key)) { String t = Scenario.resource("ccnue/plans/" + key + ".plan"); BattlePlan p = null; try { p = t == null ? null : parse(t); } catch (RuntimeException e) { p = null; } SHIPPED.put(key, p); }
      return SHIPPED.get(key);
    }
  }
  static final Map<String, BattlePlan> SHIPPED = new HashMap<>();

  public static BattlePlan parse(String text) {
    BattlePlan p = new BattlePlan(text); Phase cur = null;
    for (String raw : text.split("\n")) {
      String l = raw.replaceAll("#.*", "").trim(); if (l.isEmpty()) continue;
      String[] w = l.split("\\s+");
      if (w[0].equalsIgnoreCase("phase")) {
        cur = new Phase(); p.phases.add(cur);
        int u = l.toLowerCase(Locale.ROOT).indexOf(" until ");
        cur.name = u < 0 ? l.substring(6).trim() : l.substring(6, u).trim();
        if (u >= 0) for (String c : l.substring(u + 7).split("\\s+or\\s+")) cur.until.add(c.trim().toLowerCase(Locale.ROOT));
      } else if (w[0].equalsIgnoreCase("switch")) {
        Switch s = new Switch(); int colon = l.indexOf(':'); if (colon < 0) throw new IllegalArgumentException("switch without ':' : " + l);
        String cond = l.substring(0, colon).replaceFirst("(?i)^switch\\s+if\\s+", "");
        for (String c : cond.split("\\s+or\\s+")) s.when.add(c.trim().toLowerCase(Locale.ROOT));
        for (String part : l.substring(colon + 1).split(",")) { String[] sp = part.trim().split("\\s+"); if (sp.length == 2) s.sections.put(flank(sp[0]), Posture.valueOf(sp[1].toUpperCase(Locale.ROOT))); }
        p.switches.add(s);
      } else if (w[0].equalsIgnoreCase("objective")) {
        if (cur == null) throw new IllegalArgumentException("objective before a phase");
        String[] cr = w[1].split(","); cur.objectives.add(Board.hex(Integer.parseInt(cr[0].trim()), Integer.parseInt(cr[1].trim())));
      } else if (w.length == 2 && cur != null) {
        cur.sections.put(flank(w[0]), Posture.valueOf(w[1].toUpperCase(Locale.ROOT)));
      } else throw new IllegalArgumentException("plan line not understood: " + l);
    }
    if (p.phases.isEmpty()) throw new IllegalArgumentException("a plan needs a phase");
    return p;
  }
  static Board.Flank flank(String s) { s = s.toUpperCase(Locale.ROOT); return s.startsWith("C") ? Board.Flank.CENTER : Board.Flank.valueOf(s); }

  static boolean holds(Game g, Side me, String c) {
    if (c.equals("contact")) { for (Piece p : g.own(me)) if (!p.isLeader() && p.hex != null && HeuristicBot.distEnemy(g, p.hex, me) == 1) return true; return false; }
    String[] kv = c.split(">="); if (kv.length != 2) return false; int n = Integer.parseInt(kv[1].trim());
    int mb = g.banners(me), ob = g.banners(me.other());
    switch (kv[0].trim()) {
      case "myturn": return (g.turn() + 1) / 2 >= n;
      case "mybanners": return mb >= n;
      case "theirbanners": return ob >= n;
      case "ahead": return mb - ob >= n;
      case "behind": return ob - mb >= n;
      default: return false;
    }
  }

  /** The phase in force: the first whose "until" has not yet been met (phases only move forward as turns and banners do). */
  Phase phase(Game g, Side me) {
    for (Phase p : phases) { boolean done = false; for (String c : p.until) if (holds(g, me, c)) done = true; if (!done) return p; }
    return phases.get(phases.size() - 1);
  }

  /** Each section's posture now: the phase's, with any switch whose condition holds laid over it. */
  public EnumMap<Board.Flank, Posture> postures(Game g, Side me) {
    EnumMap<Board.Flank, Posture> m = new EnumMap<>(phase(g, me).sections);
    for (Switch s : switches) { boolean on = false; for (String c : s.when) if (holds(g, me, c)) on = true; if (on) m.putAll(s.sections); }
    return m;
  }
  public String phaseName(Game g, Side me) { return phase(g, me).name; }

  /** The plan's term in the position score, from me's view. */
  public double score(Game g, Side me) {
    EnumMap<Board.Flank, Posture> post = postures(g, me); double v = 0;
    for (Piece p : g.own(me)) {
      if (p.isLeader() || p.hex == null || p.gone) continue;
      Posture ps = null; for (Board.Flank f : g.board.flanks(p.hex, me)) { Posture q = post.get(f); if (q != null) { ps = q; break; } }
      if (ps == null) continue;
      int d = Math.min(4, HeuristicBot.distEnemy(g, p.hex, me)); double close = (4 - d) / 4.0;
      // artillery presses by fire, not by closing (15 Nov 2026: Lindenau's plans drew the batteries out of the gun line):
      // within its range is enough, and adjacent to the enemy is no better
      if (p.arm() == Types.Arm.ARTILLERY) close = d <= HeuristicBot.range(p) && d > 1 ? 0.75 : d == 1 ? 0.25 : 0;
      switch (ps) {
        case ATTACK: v += W_ATTACK * close; break;
        case ADVANCE: v += W_ATTACK * 0.5 * close; break;
        case HOLD: v -= W_HOLD * Math.min(2, HeuristicBot.threat(g, p, p.hex)); break;
        case REFUSE: v -= W_HOLD * Math.min(2, HeuristicBot.threat(g, p, p.hex)); v += W_REFUSE * d / 4.0; break;
      }
    }
    for (Board.Hex h : phase(g, me).objectives) {
      Piece u = g.unitAt(h);
      if (u != null && u.side == me) { v += W_OBJ; continue; }
      int d = 99; for (Piece p : g.own(me)) if (!p.isLeader() && p.hex != null && !p.gone) d = Math.min(d, Board.distance(p.hex, h));
      if (d <= 3) v += W_OBJ * 0.5 * (4 - d) / 4.0;
    }
    return v * SCALE;
  }
}
