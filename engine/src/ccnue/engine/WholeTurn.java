// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import java.util.*;

/**
 * Whole-turn plans for Bernabotte (bot thread, 26 Dec 2026; design "Bernabotte whole-turn plan: design for step 4"):
 * once the card is played, every unit it can order is given one job for the turn (battle a named enemy unit from a named
 * hex, or no order at all), plans come from a few recipes, each plan and each of today's three stances is played out on
 * private copies of the game, and the best is committed for the turn. Battles are re-assigned when a target has gone.
 * Day 1 prototype: not used by any level; benches only.
 */
public final class WholeTurn {
  /** One unit's job: move to {@code to} (its own hex: stay) and battle {@code target} (null: none). */
  public static final class Job { final int id; final Hex to, target; final double hits; Job(int id, Hex to, Hex target, double hits) { this.id = id; this.to = to; this.target = target; this.hits = hits; }
    @Override public String toString() { return id + "@" + to + (target == null ? "" : ">" + target); } }
  /** A plan: its recipe's name and a job per unit to order, in order. */
  public static final class Plan { public final String recipe; final LinkedHashMap<Integer, Job> jobs = new LinkedHashMap<>(); Plan(String r) { recipe = r; }
    String key() { return new TreeMap<>(jobs).values().toString(); }
    @Override public String toString() { return recipe + " " + jobs.values(); } }

  /** A place a unit could stand this turn and the best battle from there against each enemy hex. */
  static final class Opt { final int id; final Hex at; final Map<Hex, Double> hits = new LinkedHashMap<>(); Opt(int id, Hex at) { this.id = id; this.at = at; } }

  /** The options of every unit the side could still order (g: the card played, orders being given). */
  static Map<Integer, List<Opt>> options(Game g0, Side me) {
    Game g = GameCopy.copy(g0, new Random(1));
    Map<Integer, List<Opt>> out = new LinkedHashMap<>();
    Set<Integer> can = new LinkedHashSet<>();
    for (Piece p : g.pieces()) if (p.side == me && p.hex != null && !p.gone && !p.isLeader() && p.ordered) can.add(p.id());
    if (g.phase() == Game.Phase.ORDER) for (int id : Orders.orderable(g)) { Piece p = g.piece(id); if (p != null && !p.isLeader()) can.add(id); }
    for (int id : can) {
      Piece p = g.piece(id); Hex h0 = p.hex; int m0 = p.moved; boolean o0 = p.ordered;
      p.ordered = true;
      Map<Hex, Integer> reach = new LinkedHashMap<>(); reach.put(h0, 0);
      try { for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (g.unitAt(e.getKey()) == null) reach.putIfAbsent(e.getKey(), e.getValue()); } catch (RuntimeException e) { }
      List<Opt> l = new ArrayList<>();
      for (Map.Entry<Hex, Integer> e : reach.entrySet()) {
        p.hex = e.getKey(); p.moved = m0 + e.getValue();
        Opt o = new Opt(id, e.getKey());
        try { for (Hex t : Combat.targets(g, p)) { Piece u = g.unitAt(t); if (u == null) continue; boolean melee = Board.distance(p.hex, t) == 1;
            int dice = HeuristicBot.dice(g, p, p.hex, t, melee); if (dice > 0) o.hits.put(t, dice * HeuristicBot.hitP(p, u, melee)); } } catch (RuntimeException ex) { }
        l.add(o);
      }
      p.hex = h0; p.moved = m0; p.ordered = o0;
      out.put(id, l);
    }
    return out;
  }

  /** How many more units the side may order now (those already ordered count as given). */
  static int slots(Game g, Side me) {
    int n = 0; for (Piece p : g.pieces()) if (p.side == me && p.hex != null && !p.gone && !p.isLeader() && p.ordered) n++;
    if (g.phase() == Game.Phase.ORDER) try { n += Orders.remaining(g); } catch (RuntimeException e) { }
    return n;
  }

  /** Candidate plans from the recipes (day 1: focus on one enemy unit; every unit battles). */
  public static List<Plan> plans(Game g, Side me) {
    Map<Integer, List<Opt>> opts = options(g, me); int k = slots(g, me);
    Set<Integer> pre = new HashSet<>(); for (Piece p : g.pieces()) if (p.side == me && p.hex != null && !p.gone && !p.isLeader() && p.ordered) pre.add(p.id());
    List<Plan> out = new ArrayList<>(); Set<String> seen = new HashSet<>();
    // every unit battles: each unit's best battle, from distinct hexes, the best k
    Plan all = new Plan("every unit battles"); fill(all, opts, k, null, pre, g); if (!all.jobs.isEmpty() && seen.add(all.key())) out.add(all);
    // focus: the most attackers on one enemy unit, chosen by expected hits against its blocks
    Map<Hex, Double> pressure = new HashMap<>();
    for (List<Opt> l : opts.values()) { Map<Hex, Double> best = new HashMap<>(); for (Opt o : l) for (Map.Entry<Hex, Double> e : o.hits.entrySet()) best.merge(e.getKey(), e.getValue(), Math::max);
      for (Map.Entry<Hex, Double> e : best.entrySet()) pressure.merge(e.getKey(), e.getValue(), Double::sum); }
    List<Hex> targets = new ArrayList<>(pressure.keySet());
    targets.sort(Comparator.comparingDouble(t -> -pressure.get(t) / Math.max(1, g.unitAt(t).blocks)));
    for (int i = 0; i < Math.min(4, targets.size()); i++) { Plan f = new Plan("most attackers on one unit"); fill(f, opts, k, targets.get(i), pre, g); if (!f.jobs.isEmpty() && seen.add(f.key())) out.add(f); }
    Plan cu = new Plan("close up"); fill(cu, opts, k, null, pre, g, true); if (!cu.jobs.isEmpty() && seen.add(cu.key())) out.add(cu);
    return out;
  }

  /** Give jobs: first the units that can battle {@code focus} (most hits first), then each other unit's best battle; distinct hexes. */
  static void fill(Plan pl, Map<Integer, List<Opt>> opts, int k, Hex focus, Set<Integer> pre, Game g) { fill(pl, opts, k, focus, pre, g, false); }
  static void fill(Plan pl, Map<Integer, List<Opt>> opts, int k, Hex focus, Set<Integer> pre, Game g, boolean onlyClose) {
    Set<Hex> taken = new HashSet<>(); Set<Integer> done = new HashSet<>();
    for (int round = focus == null ? 1 : 0; round < 2 && !onlyClose; round++) {
      while (pl.jobs.size() < k) {
        Job best = null;
        for (Map.Entry<Integer, List<Opt>> e : opts.entrySet()) { if (done.contains(e.getKey())) continue;
          for (Opt o : e.getValue()) { if (taken.contains(o.at) && !o.at.equals(g.piece(e.getKey()).hex)) continue;
            for (Map.Entry<Hex, Double> t : o.hits.entrySet()) { if (round == 0 && !t.getKey().equals(focus)) continue;
              double v = t.getValue() - 0.01 * Board.distance(o.at, g.piece(e.getKey()).hex);
              if (best == null || v > best.hits) best = new Job(e.getKey(), o.at, t.getKey(), v); } } }
        if (best == null) break;
        pl.jobs.put(best.id, best); done.add(best.id); taken.add(best.to);
      }
    }
    // close up (Fable, 26 Dec 2026): a unit with no battle moves to the reachable place nearest the plan's main target that
    // is outside enemy fire reach (or in cover if none is), if that is nearer than where it stands; otherwise no job
    Hex main = focus; if (main == null) { double bh = 0; for (Job j : pl.jobs.values()) if (j.target != null && j.hits > bh) { bh = j.hits; main = j.target; } }
    if (closeUp) for (Map.Entry<Integer, List<Opt>> e : opts.entrySet()) { if (pl.jobs.size() >= k) break; if (done.contains(e.getKey())) continue;
      Piece p = g.piece(e.getKey()); Hex aim = main != null ? main : nearestEnemy(g, p); if (aim == null) continue;
      int here = Board.distance(p.hex, aim); Opt best = null; int bd = here; boolean bSafe = false; int bCover = -1;
      for (Opt o : e.getValue()) { if (o.at.equals(p.hex) || taken.contains(o.at)) continue; int dd = Board.distance(o.at, aim); if (dd >= here) continue;
        boolean safe = !inFire(g, o.at, p.side); int cov = HeuristicBot.terrainCover(g, o.at);
        boolean better = best == null || (safe && !bSafe) || (safe == bSafe && (safe ? dd < bd : cov > bCover || (cov == bCover && dd < bd)));
        if (better) { best = o; bd = dd; bSafe = safe; bCover = cov; } }
      if (best == null || (!bSafe && bCover <= 0 && !closeAny)) continue;
      pl.jobs.put(e.getKey(), new Job(e.getKey(), best.at, null, 0)); done.add(e.getKey()); taken.add(best.at); }
    // units the card has already ordered keep a job (stay) so the executor knows them
    for (int id : pre) if (!pl.jobs.containsKey(id)) pl.jobs.put(id, new Job(id, g.piece(id).hex, null, 0));
  }

  public static boolean closeUp = !"0".equals(System.getProperty("ai.wt.close", "1"));
  /** Close up even when every nearer place is in enemy fire and open ground (off: no job then). */
  static boolean closeAny = Boolean.getBoolean("ai.wt.closeAny");
  static Hex nearestEnemy(Game g, Piece p) { Hex b = null; int bd = 99; for (Piece e : g.pieces()) if (e.side != p.side && e.hex != null && !e.gone && !e.isLeader()) { int d = Board.distance(p.hex, e.hex); if (d < bd) { bd = d; b = e.hex; } } return b; }
  /** An enemy unit could battle a unit on h from where it stands (melee next to it, or fire in range with line of sight). */
  static boolean inFire(Game g, Hex h, Side me) {
    for (Piece e : g.pieces()) { if (e.side == me || e.hex == null || e.gone || e.isLeader()) continue; int d = Board.distance(e.hex, h);
      if (d == 1) return true; if (d < 2 || e.arm() == Types.Arm.CAVALRY) continue; int r; try { r = SpecialRules.range(g, e); } catch (RuntimeException x) { continue; }
      if (r >= d && Combat.los(g, e.hex, h, false)) return true; }
    return false;
  }

  /** Plays a plan for the rest of its side's turn; everything else to {@code fallback}. */
  public static final class Policy implements ccue.ai.Bot<Game, Action> {
    final Plan plan; final Side me; final ccue.ai.Bot<Game, Action> fallback; final Set<Integer> tried = new HashSet<>(); String reason = "";
    public int replans;
    public Policy(Plan plan, Side me, ccue.ai.Bot<Game, Action> fallback) { this.plan = plan; this.me = me; this.fallback = fallback; }
    public String reason() { return reason; }
    public Action choose(Game g, Random r) {
      Decision d = g.decision();
      if (d == null || d.side != me) return fb(g, r);
      switch (d.kind) {
        case ORDER: {
          for (Job j : plan.jobs.values()) { Piece p = g.piece(j.id); if (p == null || p.ordered || !d.pieces.contains(j.id) || !tried.add(-1 - j.id)) continue;
            reason = plan.recipe + ": orders " + p.label(); return new Action(Action.Type.ORDER, String.valueOf(j.id)); }
          reason = plan.recipe + ": orders given"; return new Action(Action.Type.ORDERS_DONE);
        }
        case MOVE: {
          List<Job> js = new ArrayList<>(plan.jobs.values()); js.sort(Comparator.comparingInt(j -> -Board.distance(g.piece(j.id).hex == null ? j.to : g.piece(j.id).hex, j.to)));
          for (Job j : js) { Piece p = g.piece(j.id); if (p == null || p.hex == null || j.to.equals(p.hex) || !p.ordered || !tried.add(j.id)) continue;
            Map<Hex, Integer> reach; try { reach = g.reachable(p); } catch (RuntimeException e) { continue; }
            if (reach.containsKey(j.to) && g.unitAt(j.to) == null) { reason = plan.recipe + ": moves " + p.label(); return new Action(Action.Type.MOVE, String.valueOf(j.id), j.to.toString()); }
            tried.remove(j.id); }
          Action a = fb(g, r);
          if (a.type == Action.Type.MOVE) { int id = a.intArg(0); Job j = plan.jobs.get(id); if (j != null) return new Action(Action.Type.MOVES_DONE); }
          return a;
        }
        case COMBAT: {
          Job best = null; Hex at = null; double bv = -1e9;
          for (Job j : plan.jobs.values()) { Piece p = g.piece(j.id); if (p == null || p.hex == null || p.gone) continue;
            List<Hex> ts; try { ts = Combat.targets(g, p); } catch (RuntimeException e) { continue; } if (ts.isEmpty()) continue;
            Hex t = j.target != null && ts.contains(j.target) && g.unitAt(j.target) != null ? j.target : null;
            boolean re = false;
            if (t == null) { double hv = 0; for (Hex x : ts) { Piece u = g.unitAt(x); if (u == null) continue; boolean m = Board.distance(p.hex, x) == 1; double h = HeuristicBot.dice(g, p, p.hex, x, m) * HeuristicBot.hitP(p, u, m); if (h > hv) { hv = h; t = x; } } re = true; }
            if (t == null) continue;
            Piece u = g.unitAt(t); boolean melee = Board.distance(p.hex, t) == 1;
            double v = (melee ? 0 : 10) - u.blocks;   // fire first, then the weakest target
            if (v > bv) { bv = v; best = j; at = t; if (re) replans++; }
          }
          if (best != null) { reason = plan.recipe + ": " + g.piece(best.id).label() + " battles"; return new Action(Action.Type.ATTACK, String.valueOf(best.id), at.toString()); }
          return fb(g, r);
        }
        default: return fb(g, r);
      }
    }
    private Action fb(Game g, Random r) { Action a = fallback.choose(g, r); reason = fallback.reason(); return a; }
  }

  // ---------------------------------------------------------------- judging

  /** Judge after the own turn (false) or after the enemy's reply and the own next turn (true). */
  public boolean deep = Boolean.getBoolean("ai.wt.deep");
  /** Play-outs in all, shared by successive halving. */
  public int budget = Integer.getInteger("ai.wt.budget", 160);
  public String chosen = "";
  public long nanos, choices;
  final Ismcts scorer = new Ismcts();

  /** A candidate: a plan, or one of today's stances (index into HeuristicBot stances). */
  static final class Cand { final Plan plan; final int stance; double sum; int n; Cand(Plan p, int s) { plan = p; stance = s; } String name() { return plan != null ? plan.recipe : "today (" + Ismcts.STYLE[stance] + ")"; } }

  /** The plan to commit to, or null for today's play (a stance won). g: own ORDER decision just after the card. */
  public Plan choose(Game g, Side me, long seed) {
    long t0 = System.nanoTime();
    try {
      List<Plan> ps = plans(g, me); if (ps.isEmpty()) { chosen = "today (no plan)"; return null; }
      List<Cand> cs = new ArrayList<>(); for (int i = 0; i < HeuristicBot.STANCES; i++) cs.add(new Cand(null, i)); for (Plan p : ps) cs.add(new Cand(p, -1));
      int rounds = Math.max(1, (int) Math.ceil(Math.log(cs.size()) / Math.log(2))), per = Math.max(2, budget / (cs.size() * rounds) * 1);
      List<Cand> field = new ArrayList<>(cs); int round = 0;
      while (field.size() > 1) {
        int n = Math.max(2, budget / Math.max(1, field.size() * rounds));
        for (int i = 0; i < n; i++) { long s = seed * 31 + round * 1000 + i; for (Cand c : field) { double v = playout(g, me, c, s); c.sum += v; c.n++; } }
        field.sort(Comparator.comparingDouble(c -> -c.sum / c.n));
        field = new ArrayList<>(field.subList(0, Math.max(1, field.size() / 2))); round++;
      }
      Cand w = field.get(0); chosen = w.name();
      if (Boolean.getBoolean("ai.wt.debug")) { StringBuilder sb = new StringBuilder("WT " + (deep ? "deep" : "shallow") + " plans " + ps.size() + ":"); for (Cand c : cs) sb.append(String.format(Locale.ROOT, " [%s %.2f/%d%s]", c.name(), c.n == 0 ? 0 : c.sum / c.n, c.n, c.plan == null ? "" : " " + c.plan.jobs.values())); System.out.println(sb + " -> " + chosen); }
      return w.plan;
    } finally { nanos += System.nanoTime() - t0; choices++; }
  }

  static ccue.ai.Bot<Game, Action> wrap(HeuristicBot b) { return new ccue.ai.Bot<Game, Action>() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } }; }

  double playout(Game g, Side me, Cand c, long seed) {
    Random r = new Random(seed); Game x = GameCopy.copy(g, r); GameCopy.redeal(x, me, r);
    HeuristicBot std = HeuristicBot.standard();
    HeuristicBot st = HeuristicBot.stance(c.stance < 0 ? 0 : c.stance); st.wertingen = true; st.cardKeep = st.spareReal = st.realReach = true;
    ccue.ai.Bot<Game, Action> sb = wrap(st), mine = c.plan != null ? new Policy(c.plan, me, sb) : sb;
    int changes = 0, steps = 0, fails = 0; Side act = x.active(); int stop = deep ? 3 : 1;
    while (x.phase() != Game.Phase.OVER && steps++ < 3000) {
      Decision d = x.decision(); if (d == null) break;
      if (x.active() != act) { act = x.active(); if (++changes >= stop) break; }
      Action a = fails > 0 ? RandomPlayer.choose(x, r) : changes == 0 && d.side == me ? mine.choose(x, r) : std.choose(x, r);
      try { x.apply(a); fails = 0; } catch (RuntimeException e) { if (++fails > 30) break; }
    }
    return scorer.valueOf(x, me);
  }
}
