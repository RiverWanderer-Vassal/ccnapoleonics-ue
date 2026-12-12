// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccue.engine.GameError;

import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.io.*;
import java.util.*;

/**
 * The rules matrix (Mark, 5 Nov 2026: "a test suite for each card play, each movement possible and each combination of
 * combat - units and terrain"). Four parts, each run on its own or all together:
 *
 *   combat   every unit type of every nation battles INTO each terrain (from clear ground) and OUT of it (onto clear
 *            ground), in melee and, for units with a range, at range 2. The engine's dice are compared with the Terrain
 *            Effects chart as the module shows it on its hover cards (ccnue.ui.ReferencePages.TERRAIN), which was typed in
 *            from the 2026 chart apart from the engine's own terrain rules: a difference is either a rules fault or a
 *            chart fault, and is listed for review.
 *   move     each unit type on a battlefield made all of one terrain (apart from its own hex): where it may go is
 *            compared with the chart's movement rule for that terrain (no effect, must stop, prohibited).
 *   cards    every Command card of each deck (base 70; Generals, Marshals & Tacticians 75 and 90, with the Tactician
 *            deck) is played once in every Base Game scenario and the turn is finished at random: nothing may fail.
 *   los      hill-to-hill line of sight (Eylau playtest, 11 Nov 2026, FIX_1111C): the Hill line-of-sight aid's diagram
 *            hex by hex, then every pair of hill hexes at range 2 to 6 on random hill layouts, with and without
 *            FIX_1111C. A Hill hex now blocks between two units on hills unless all three are on one connected hill
 *            (the plateau); the cases this changes are counted as deliberate fixes, anything else is a difference.
 *   soak     every Base Game scenario with each deck is played to the end at random and replayed from its record: the
 *            replay must reach the same result. Repeats with new seeds for as long as asked (minutes).
 *
 * Usage (compiled with the module classes, from the repository root, with art/ not needed):
 *   java -cp build/mod:harness-out ccnue.engine.RulesMatrix [combat|move|cards|soak|all] [soak minutes] [report file]
 * The report lists every case that differs; the summary line counts them. Differences are findings for review, not
 * failures by themselves: the chart's footnotes (light infantry in woods, cavalry into towns and so on) are listed with
 * the case so they can be ruled on.
 */
public final class RulesMatrix {
  static PrintWriter out;
  static int cases, diffs, fails;
  static final Map<String, Integer> diffByKind = new TreeMap<>();

  public static void main(String[] a) throws Exception {
    String what = a.length > 0 ? a[0] : "all";
    int minutes = a.length > 1 ? Integer.parseInt(a[1]) : 5;
    out = new PrintWriter(new FileWriter(a.length > 2 ? a[2] : "rules-matrix.txt"), true);
    long t0 = System.currentTimeMillis();
    if (what.equals("all") || what.equals("combat")) combat();
    if (what.equals("all") || what.equals("move")) move();
    if (what.equals("all") || what.equals("cards")) cards();
    if (what.equals("all") || what.equals("los")) los();
    if (what.equals("all") || what.equals("soak")) soak(minutes);
    String sum = String.format("rules matrix: %d cases, %d differences to review %s, %d failures%s (%.0f s)", cases, diffs, diffByKind, fails, losFixed > 0 ? ", " + losFixed + " deliberate line-of-sight fixes (FIX_1111C)" : "", (System.currentTimeMillis() - t0) / 1000.0);
    out.println(); out.println(sum); out.close();
    System.out.println(sum);
  }

  // ------------------------------------------------------------------ set-up

  /** The terrain chart as the module shows it (ReferencePages.TERRAIN, read by reflection: it lives in the UI). */
  static String[][] chart() {
    try {
      java.lang.reflect.Field f = Class.forName("ccnue.ui.ReferencePages").getDeclaredField("TERRAIN"); f.setAccessible(true);
      return (String[][]) f.get(null);
    } catch (Exception e) { throw new IllegalStateException("ccnue.ui.ReferencePages.TERRAIN not found: compile with the module classes", e); }
  }
  static final int COLS = 13, ROWS = 9;
  static Game game(String sideTop, String sideBottom, boolean topFirst, String body) {
    String sc = "name: Matrix\nboard: " + COLS + " " + ROWS + "\nside: TOP " + sideTop + " cards=6" + (topFirst ? " first" : "") + "\nside: BOTTOM " + sideBottom + " cards=5" + (topFirst ? "" : " first") + "\nbanners: 9\n" + body;
    Game g = new Game(Scenario.parse(sc), new Random(1)); g.start();
    g.options.remove(Combat.REACT_PAUSE); g.options.remove(Combat.LEADER_PAUSE);
    return g;
  }
  static String sideLine(Nation n) { String t = n.name().charAt(0) + n.name().substring(1).toLowerCase(Locale.ROOT); return t + " " + n.name(); }
  static Nation other(Nation n) { return n == Nation.FRENCH ? Nation.BRITISH : Nation.FRENCH; }
  /** Order the active side's piece p with a card that reaches its section, and go on to the given phase. */
  static void orderAndGo(Game g, Piece p, Kind until) {
    Side s = g.active();
    Card c = Card.FORWARD;   // two units in each section: always reaches p
    g.hands.get(s).set(0, c);
    g.apply(new Action(Action.Type.PLAY_CARD, c.name()));
    for (int i = 0; i < 20 && g.decision() != null && g.decision().kind != until; i++) {
      Decision d = g.decision();
      if (d.kind == Kind.ORDER) { if (!p.ordered && d.pieces.contains(p.id)) g.apply(new Action(Action.Type.ORDER, String.valueOf(p.id))); else g.apply(new Action(Action.Type.ORDERS_DONE)); }
      else if (d.kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
      else if (d.kind == Kind.RESPOND && d.options.contains("PASS")) g.apply(new Action(Action.Type.RESPOND, "PASS"));
      else break;
    }
  }
  /** A hex at distance d from h, straight up the board (so the hexes between are clear and the line of sight open). */
  static Hex away(Game g, Hex h, int d) {
    Hex best = null;
    for (Hex x : g.board.allHexes()) if (Board.distance(h, x) == d && x.r < h.r && (best == null || Math.abs(x.c - h.c) < Math.abs(best.c - h.c))) best = x;
    return best;
  }

  // ------------------------------------------------------------------ combat

  static int parseMod(String v, boolean melee) {
    if (v == null || v.isEmpty()) return Integer.MIN_VALUE;   // no entry: as into
    if (v.startsWith("NA")) return Integer.MAX_VALUE;           // may not battle
    boolean mOnly = v.contains("ᴹ"), rOnly = v.contains("ᴿ");
    String n = v.replace("–", "-").replaceAll("[^0-9-]", "");
    int m = n.isEmpty() || n.equals("-") ? 0 : Integer.parseInt(n);
    if ((mOnly && !melee) || (rOnly && melee)) return 0;
    return m;
  }
  static String footnotes(String v) { return v == null ? "" : v.replaceAll("[^¹²³⁴⁵⁶⁷⁸ᴹᴿ]", ""); }

  static void combat() {
    String[][] chart = chart();
    out.println("== COMBAT: dice into and out of each terrain, against the Terrain Effects chart");
    for (UnitType t : Types.allTypes()) {
      if (t.is(Trait.GARRISON)) continue;
      for (String[] row : chart) {
        String terr = row[0]; if (terr.equals("CLEAR")) continue;
        Board.Terrain tr = Board.Terrain.valueOf(terr);
        int col = t.arm == Arm.INFANTRY ? 2 : t.arm == Arm.CAVALRY ? 3 : 4;
        for (boolean melee : new boolean[] { true, false }) {
          if (!melee && t.range < 2) continue;
          for (boolean into : new boolean[] { true, false }) {
            String cell = into ? row[col] : (row[col + 3].isEmpty() ? null : row[col + 3]);
            if (!into && cell == null) continue;   // no "out" row for this terrain: nothing to check
            if (terr.equals("HILL")) cell = into ? (t.arm == Arm.ARTILLERY ? "0" : "–1") : (t.arm == Arm.CAVALRY ? "–1" : "0");   // up onto / down from a hill
            int mod = parseMod(cell, melee);
            if (row[1].equals("prohibited")) continue;                 // no unit can stand there: a target there never arises
            if (!into && mod == Integer.MAX_VALUE) continue;          // "NA" out of a terrain: this arm may not be there (see move)
            caseCombat(t, tr, melee, into, mod, cell, row);
          }
        }
      }
    }
  }
  static void caseCombat(UnitType t, Board.Terrain tr, boolean melee, boolean into, int mod, String cell, String[] row) {
    cases++;
    String id = t.nation + " " + t.code + (melee ? " melee " : " fire@2 ") + (into ? "into " : "out of ") + tr;
    try {
      int[] base = dice(t, null, melee, into), here = dice(t, tr, melee, into);
      String fn = footnotes(cell);
      if (mod == Integer.MAX_VALUE) {   // the chart: may not battle
        if (here[1] == 1) note("may-not-battle", id + ": chart says NA" + fn + ", engine allows " + here[0] + " dice");
        return;
      }
      int expect = Math.max(0, base[0] + mod);
      if (base[1] == 0) { note("base", id + ": cannot battle at all on clear ground (setup)"); return; }
      if (expect > 0 && here[1] == 0) { note("cannot-target", id + ": chart " + cell + " (" + (expect) + " dice expected), engine gives no target"); return; }
      if (t.is(Trait.COSSACK) && melee && (tr == Board.Terrain.FOREST || tr == Board.Terrain.WALLED_GARDEN)) return;   // Russian card: Cossacks ignore the forest melee reduction, into and out of it (Mark, 27 Nov 2026: "2 because cossacks ignore forest reductions")
      if (t.is(Trait.ROCKET) && !melee) { if (here[1] == 1 && here[0] != base[0]) note("dice", id + ": British card: terrain does not reduce rocket fire, engine " + here[0] + " (clear " + base[0] + ")"); return; }
      if (here[1] == 1 && here[0] != expect) note("dice", id + ": chart " + cell + " -> " + base[0] + (mod >= 0 ? "+" : "") + mod + " = " + expect + ", engine " + here[0] + (fn.isEmpty() ? "" : "   [footnote " + fn + "]"));
    } catch (RuntimeException e) { fails++; out.println("FAIL " + id + ": " + e); }
  }
  /** {dice, 1 if the target can be battled} for unit type t battling a line infantry unit, with terrain tr (or none)
   *  on the target's hex (into) or the attacker's (out of). */
  static int[] dice(UnitType t, Board.Terrain tr, boolean melee, boolean into) {
    Nation en = other(t.nation);
    Hex a = Board.hex(7, 6);
    String body = "unit: TOP " + t.nation + " " + t.code + " 7,6\n";
    Game probe = game(sideLine(t.nation), sideLine(en), true, body + "unit: BOTTOM " + en + " LN 1,1\n");
    Hex target = melee ? away(probe, a, 1) : away(probe, a, 2);
    String terr = tr == null ? "" : "terrain: " + tr + " " + (into ? target : a) + "\n";
    Game g = game(sideLine(t.nation), sideLine(en), true, body + "unit: BOTTOM " + en + " LN " + target + "\n" + terr);
    Piece p = g.unitAt(a);
    orderAndGo(g, p, Kind.COMBAT);
    if (g.decision() == null || g.decision().kind != Kind.COMBAT) return new int[] { 0, 0 };
    if (!Combat.targets(g, p).contains(target)) return new int[] { 0, 0 };
    return new int[] { Combat.previewDice(g, p, target, new ArrayList<>()), 1 };
  }
  static void note(String kind, String s) { diffs++; diffByKind.merge(kind, 1, Integer::sum); out.println("  " + s); }

  // ------------------------------------------------------------------ line of sight between hills

  static int losFixed;
  static Game losGame(String terrain, boolean fix) {
    Game g = game("Russian RUSSIAN", "French FRENCH", false, (terrain.isEmpty() ? "" : "terrain: HILL " + terrain + "\n") + "unit: TOP RUSSIAN LN 1,1\nunit: BOTTOM FRENCH LN 13,9\n");
    if (!fix) g.options.remove(Game.FIX_1111C); else g.options.add(Game.FIX_1111C);
    return g;
  }
  static void los() {
    out.println("== LOS: line of sight between hills (FIX_1111C), against the Hill line-of-sight aid");
    // the aid's "Plateau and same hill" diagram (the rule book's), its rows from the top at board rows 3 to 7
    String aid = "5,3 6,3 8,3 9,3 4,4 5,4 8,4 5,5 6,5 6,6";
    Hex f = Board.hex(6, 5);
    int[][] open = { { 5, 3 }, { 4, 4 }, { 6, 3 }, { 8, 4 }, { 10, 5 }, { 7, 6 }, { 6, 7 }, { 3, 7 } };
    int[][] shut = { { 3, 3 }, { 4, 3 }, { 10, 3 }, { 3, 4 }, { 9, 4 }, { 3, 5 }, { 4, 5 }, { 3, 6 }, { 9, 6 }, { 7, 7 }, { 8, 7 }, { 9, 7 }, { 10, 7 }, { 9, 3 } };
    Game g = losGame(aid, true); g.board.setTerrain(Board.hex(8, 6), Board.Terrain.FOREST);
    for (int[] h : open) { cases++; if (!Combat.los(g, f, Board.hex(h[0], h[1]), false)) note("los-aid", "aid diagram: " + g.board.coord(Board.hex(h[0], h[1])) + " should be in sight"); }
    for (int[] h : shut) { cases++; if (Combat.los(g, f, Board.hex(h[0], h[1]), false)) note("los-aid", "aid diagram: " + g.board.coord(Board.hex(h[0], h[1])) + " should be blocked"); }
    // every pair of hill hexes at range 2 to 6 on random hill layouts (clumps of 1 to 4 hexes)
    int pairs = 0, both = 0, neither = 0, diffHill = 0, crossed = 0; List<String> examples = new ArrayList<>();
    Random r = new Random(1111);
    for (int layout = 0; layout < 300; layout++) {
      Set<Hex> hills = new LinkedHashSet<>();
      Game probe = losGame("", true);
      List<Hex> all = probe.board.allHexes();
      for (int k = 0, n = 3 + r.nextInt(5); k < n; k++) {
        Hex h = all.get(r.nextInt(all.size())); hills.add(h);
        for (int j = r.nextInt(4); j > 0; j--) { List<Hex> nb = probe.board.neighbours(h); h = nb.get(r.nextInt(nb.size())); if (probe.board.onBoard(h)) hills.add(h); }
      }
      StringBuilder t = new StringBuilder(); for (Hex h : hills) t.append(h.c).append(',').append(h.r).append(' ');
      Game nw = losGame(t.toString().trim(), true), od = losGame(t.toString().trim(), false);
      for (Hex a : hills) for (Hex b : hills) {
        int d = Board.distance(a, b); if (d < 2 || d > 6) continue;
        pairs++; cases++;
        boolean n = Combat.los(nw, a, b, false), o = Combat.los(od, a, b, false);
        if (n && o) both++;
        else if (!n && !o) neither++;
        else if (n) note("los", "layout " + layout + ": " + nw.board.coord(a) + " to " + nw.board.coord(b) + " in sight only with FIX_1111C");
        else {
          losFixed++;
          if (!Combat.sameHill(nw.board, a, b)) diffHill++; else crossed++;
          if (examples.size() < 12) examples.add("layout " + layout + " (hills " + t.toString().trim() + "): " + nw.board.coord(a) + " to " + nw.board.coord(b) + (Combat.sameHill(nw.board, a, b) ? " (same hill, across another hill)" : " (different hills)"));
        }
      }
    }
    out.println("  hill-to-hill pairs: " + pairs + "; in sight before and after: " + both + "; blocked before and after: " + neither
      + "; blocked now, in sight before (deliberate fixes): " + losFixed + " (" + diffHill + " between different hills, " + crossed + " on one hill across another)");
    for (String e : examples) out.println("    fix: " + e);
  }

  // ------------------------------------------------------------------ movement

  static void move() {
    String[][] chart = chart();
    out.println("== MOVE: each unit type on a battlefield all of one terrain, against the chart's movement rule");
    for (UnitType t : Types.allTypes()) {
      if (t.is(Trait.GARRISON)) continue;
      for (String[] row : chart) {
        String terr = row[0]; String rule = row[1];
        if (terr.equals("CLEAR") || terr.equals("BRIDGE") || terr.equals("FORD")) continue;   // a crossing needs its river: not a whole battlefield
        cases++;
        String id = t.nation + " " + t.code + " on " + terr + " (" + rule + ")";
        try {
          Hex a = Board.hex(7, 5); Nation en = other(t.nation);
          StringBuilder hs = new StringBuilder("terrain: " + terr);
          for (int c = 1; c <= COLS; c++) for (int r = 1; r <= ROWS; r++) { Hex h = Board.hex(c, r); if (!h.equals(a) && !(c == 1 && r == 1)) hs.append(' ').append(h); }
          Game g = game(sideLine(t.nation), sideLine(en), true, "unit: TOP " + t.nation + " " + t.code + " " + a + "\nunit: BOTTOM " + en + " LN 1,1\n" + hs + "\n");
          Piece p = g.unitAt(a);
          orderAndGo(g, p, Kind.MOVE);
          if (g.decision() == null || g.decision().kind != Kind.MOVE) { note("setup", id + ": no movement phase"); continue; }
          Map<Hex, Integer> reach = g.reachable(p);
          int far = 0; for (int d : reach.values()) far = Math.max(far, d);
          int ring = g.board.neighbours(a).size();
          // footnotes 6 and 8 (marsh, sand quarry): artillery may not enter; the chart shows it as "NA" battling out
          if (t.arm == Arm.ARTILLERY && row[7].startsWith("NA")) rule = "prohibited";
          if (rule.equals("prohibited")) { if (!reach.isEmpty()) note("move", id + ": prohibited, engine lets it reach " + reach.size() + " hexes"); }
          else if (rule.startsWith("stop")) { if (far > 1 || reach.size() != ring) note("move", id + ": must stop on entering, engine reaches " + reach.size() + " hexes up to " + far + " away" + (rule.length() > 4 ? "   [footnote " + rule.substring(4) + "]" : "")); }
          else if (rule.equals("none")) { if (far != Math.min(t.move, 4) && far < t.move) note("move", id + ": no effect, engine reaches only " + far + " of " + t.move + " hexes"); }
        } catch (RuntimeException e) { fails++; out.println("FAIL " + id + ": " + e); }
      }
    }
  }

  // ------------------------------------------------------------------ cards

  static final String[] DECKS = { "", "DECK:GMT75", "DECK:GMT90" };
  static List<String> coreGame() {
    List<String> l = new ArrayList<>();
    for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if ("Base Game".equals(s.collection)) l.add(t); }
    return l;
  }
  static void cards() {
    out.println("== CARDS: every Command card of each deck played in every Base Game scenario, the turn finished at random");
    for (String text : coreGame()) {
      Scenario sc = Scenario.parse(text);
      for (String deck : DECKS) {
        for (Card c : Card.values()) {
          int n = deck.isEmpty() ? c.count : deck.endsWith("75") ? c.gmt75 : c.gmt90;
          if (n == 0) continue;
          cases++;
          String id = sc.code + " " + (deck.isEmpty() ? "base" : deck.substring(5)) + " " + c;
          try {
            Game g = new Game(sc, new Random(c.ordinal() * 31 + 7));
            Set<String> opts = new HashSet<>(); if (!deck.isEmpty()) opts.add(deck);
            g.start(opts);
            Random r = new Random(c.ordinal());
            // to the first card play, then this card in the hand and played
            for (int i = 0; i < 50 && g.decision() != null && g.decision().kind != Kind.PLAY_CARD; i++) { Action x = RandomPlayer.choose(g, r); if (x == null) break; try { g.apply(x); } catch (RuntimeException e) { } }
            if (g.decision() == null || g.decision().kind != Kind.PLAY_CARD) { note("setup", id + ": no card play reached"); continue; }
            Side s = g.decision().side;
            g.hands.get(s).set(0, c);
            try { g.apply(new Action(Action.Type.PLAY_CARD, c.name())); }
            catch (GameError e) { throw new IllegalStateException(e.getMessage() + " (decision " + g.decision().kind + " " + g.decision().side + ", active " + g.active() + ", hand " + g.hands.get(s) + ", phase " + g.phase() + ")"); }
            int turn = g.turn(), steps = 0;
            while (g.phase() != Game.Phase.OVER && g.turn() == turn && steps++ < 400) {
              Decision d = g.decision(); if (d == null) break;
              Action x = RandomPlayer.choose(g, r); if (x == null) break;
              try { g.apply(x); } catch (GameError e) { /* a rejected random choice: choose again */ }
            }
            if (g.turn() == turn && g.phase() != Game.Phase.OVER) note("stuck", id + ": the turn did not end in 400 steps (decision " + (g.decision() == null ? "none" : g.decision().kind) + ")");
            // (no replay check here: the card was put in the hand by the test, which the record does not hold; the soak replays)
          } catch (RuntimeException e) { fails++; out.println("FAIL " + id + ": " + e); e.printStackTrace(out); }
        }
      }
    }
    tacticians();
  }
  /** Each Tactician card, put in the hand of the side to play in every Base Game scenario (GMT 90 deck), and three turns
   *  played at random: it must never fail, and should be offered and played somewhere. */
  static void tacticians() {
    Map<String, Integer> offered = new TreeMap<>(), played = new TreeMap<>();
    for (String text : coreGame()) {
      Scenario sc = Scenario.parse(text);
      for (Tactician t : Tactician.values()) for (int rep = 0; rep < 3; rep++) {
        cases++;
        String id = sc.code + " Tactician " + t + " #" + rep;
        try {
          Game g = new Game(sc, new Random(t.ordinal() * 101 + rep)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
          Random r = new Random(t.ordinal() * 7 + rep);
          for (Side sd : Side.values()) { List<Tactician> h = g.tacHands.get(sd); if (!h.isEmpty()) h.set(0, t); else g.addTac(sd, t, null); }
          int turn0 = g.turn();
          for (int i = 0; i < 1500 && g.phase() != Game.Phase.OVER && g.turn() < turn0 + 6; i++) {
            Decision d = g.decision(); if (d == null) break;
            for (String o : d.options) if (o.contains(t.name())) { offered.merge(t.name(), 1, Integer::sum); break; }
            ccnue.engine.Action x = null;
            for (String o : d.options) if (o.contains(t.name()) && r.nextInt(2) == 0) { x = new ccnue.engine.Action(d.kind == Kind.RESPOND ? Action.Type.RESPOND : Action.Type.RESPOND, o); break; }
            if (x != null) { try { g.apply(x); played.merge(t.name(), 1, Integer::sum); continue; } catch (GameError e) { } }
            x = RandomPlayer.choose(g, r); if (x == null) break;
            try { g.apply(x); } catch (GameError e) { }
          }
        } catch (RuntimeException e) { fails++; out.println("FAIL " + id + ": " + e); e.printStackTrace(out); }
      }
    }
    for (Tactician t : Tactician.values())
      out.println(String.format("  %-26s offered %5d, played %4d%s", t.name(), offered.getOrDefault(t.name(), 0), played.getOrDefault(t.name(), 0), played.containsKey(t.name()) ? "" : "   <- never played: review"));
    for (Tactician t : Tactician.values()) if (!played.containsKey(t.name())) note("tactician-unplayed", t.name() + " was never played in " + 3 * coreGame().size() + " games");
  }

  // ------------------------------------------------------------------ soak

  static void soak(int minutes) {
    out.println("== SOAK: every Base Game scenario with each deck, played out at random and replayed (" + minutes + " min)");
    long end = System.currentTimeMillis() + minutes * 60_000L; long seed = 1; int games = 0, finished = 0;
    List<String> scen = coreGame();
    outer:
    while (true) {
      for (String text : scen) for (String deck : DECKS) {
        if (System.currentTimeMillis() > end) break outer;
        Scenario sc = Scenario.parse(text); seed++; games++; cases++;
        String id = sc.code + " " + (deck.isEmpty() ? "base" : deck.substring(5)) + " seed " + seed;
        try {
          Game g = new Game(sc, new Random(seed)); Set<String> opts = new HashSet<>(); if (!deck.isEmpty()) opts.add(deck); g.start(opts);
          Random r = new Random(seed * 7919);
          for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) { Action x = RandomPlayer.choose(g, r); if (x == null) break; try { g.apply(x); } catch (GameError e) { } }
          if (g.phase() == Game.Phase.OVER) finished++; else note("unfinished", id + ": not finished in 20000 steps");
          Game h = new Game(sc, new Random(0));
          for (String e : g.encodedHistory()) h.applyRecorded(Action.decode(e));
          if (h.phase() != g.phase() || !String.valueOf(h.winner()).equals(String.valueOf(g.winner())) || h.banners(Side.TOP) != g.banners(Side.TOP) || h.banners(Side.BOTTOM) != g.banners(Side.BOTTOM))
            note("replay", id + ": replay ends differently (" + g.winner() + " " + g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM) + " vs " + h.winner() + " " + h.banners(Side.TOP) + "-" + h.banners(Side.BOTTOM) + ")");
        } catch (RuntimeException e) { fails++; out.println("FAIL " + id + ": " + e); e.printStackTrace(out); }
      }
    }
    out.println("  soak: " + games + " games, " + finished + " finished");
  }
}
