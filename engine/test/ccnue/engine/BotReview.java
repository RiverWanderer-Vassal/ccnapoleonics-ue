// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;


import ccue.engine.Side;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Games for Mark to review (bot thread, 17 Nov 2026; the review loop suggested on the VASSAL forum's "AI/Computer
 * Opponents" thread: play many games, flag a few for a person to comment on). The current Stronger plays itself in every
 * chosen scenario; for each game it records, per side, the turns it spent doing nothing with units ordered (passive
 * turns), the ordered units that neither moved nor battled (wasted orders), and the units it lost while they were weak
 * and next to the enemy at the start of its own turn and stayed (left exposed). Each game is scored for how badly its
 * loser played by those counts; the worst are written out with their battle logs, each own turn of the loser marked.
 *
 *   java -cp <classes> ccnue.engine.BotReview [--scen core|exp|community|all|<codes>] [--games N] [--seed S]
 *        [--threads T] [--level x1|stronger] [--hours H] [--out DIR] [--pick K] [--deck GMT90|GMT75|BASE]
 *
 * --deck picks the Command card deck (default GMT90, which brings the Tactician cards; GMT75 likewise; BASE has no
 * Tacticians). The balance baseline of Nov 2026 is GMT90.
 *
 * Output in --out: games.csv (every game), picks.tsv (the worst K), and for each pick <code>-<seed>.game (one encoded
 * action per line, replayable with Game.replay) and <code>-<seed>.log.txt (the battle log with action indexes, the
 * loser's passive turns and exposed losses marked "<<").
 */
public final class BotReview {
  /** Command card deck for every game: GMT90 (default), GMT75 or BASE. */
  static volatile String deck = "GMT90";
  static final class Rec {
    String code, name; long seed; Side winner; int rounds, mbT, mbB; boolean ok;
    int[] passive = new int[2], wasted = new int[2], exposed = new int[2], turns = new int[2];
    List<String> hist, marks = new ArrayList<>();
    double bad;
    Map<Integer, String> stepMarks = new HashMap<>();
  }

  public static void main(String[] a) throws Exception {
    String scen = "core", level = "x1", out = "review-out"; int games = 2, threads = 2, pick = 12; long seed0 = 2026111700L; double hours = 0;
    for (int i = 0; i < a.length; i++) switch (a[i]) {
      case "--scen": scen = a[++i]; break;
      case "--games": games = Integer.parseInt(a[++i]); break;
      case "--seed": seed0 = Long.parseLong(a[++i]); break;
      case "--threads": threads = Integer.parseInt(a[++i]); break;
      case "--level": level = a[++i]; break;
      case "--hours": hours = Double.parseDouble(a[++i]); break;
      case "--out": out = a[++i]; break;
      case "--pick": pick = Integer.parseInt(a[++i]); break;
      case "--deck": deck = a[++i].toUpperCase(Locale.ROOT); break;
    }
    if (!deck.equals("GMT90") && !deck.equals("GMT75") && !deck.equals("BASE")) throw new IllegalArgumentException("--deck must be GMT90, GMT75 or BASE, not " + deck);
    Path dir = Paths.get(out); Files.createDirectories(dir);
    List<String> texts = new ArrayList<>();
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t); String col = sc.collection == null ? "" : sc.collection;
      if (col.contains("EPIC") || col.contains("Grand Battles") || sc.code.startsWith("EPIC") || sc.code.startsWith("GB")) continue;
      boolean in = scen.equals("all") || scen.equals("core") && col.equals("Base Game") || scen.equals("exp") && col.startsWith("Expansion")
        || scen.equals("community") && col.equals("Community") || Arrays.asList(scen.split(",")).contains(sc.code);
      if (in) texts.add(t);
    }
    final String lv = level; final long deadline = hours > 0 ? System.currentTimeMillis() + (long) (hours * 3600_000) : Long.MAX_VALUE;
    ExecutorService ex = Executors.newFixedThreadPool(threads);
    List<Future<Rec>> fs = new ArrayList<>();
    for (int g = 0; g < games; g++) for (int k = 0; k < texts.size(); k++) {
      final String text = texts.get(k); final long seed = seed0 + 1000L * g + k;
      fs.add(ex.submit(() -> System.currentTimeMillis() > deadline ? null : play(text, seed, lv)));
    }
    ex.shutdown();
    List<Rec> recs = new ArrayList<>();
    StringBuilder csv = new StringBuilder("scenario,seed,winner,rounds,bannersTop,bannersBottom,passiveTop,passiveBottom,wastedTop,wastedBottom,exposedTop,exposedBottom,turnsTop,turnsBottom,bad,status\n");
    Path csvPath = dir.resolve("games.csv");
    for (Future<Rec> f : fs) {
      Rec r; try { r = f.get(); } catch (ExecutionException e) { continue; }
      if (r == null) continue;
      recs.add(r);
      csv.append(String.join(",", r.code, String.valueOf(r.seed), String.valueOf(r.winner), String.valueOf(r.rounds), String.valueOf(r.mbT), String.valueOf(r.mbB),
        String.valueOf(r.passive[0]), String.valueOf(r.passive[1]), String.valueOf(r.wasted[0]), String.valueOf(r.wasted[1]), String.valueOf(r.exposed[0]), String.valueOf(r.exposed[1]),
        String.valueOf(r.turns[0]), String.valueOf(r.turns[1]), String.format(Locale.ROOT, "%.1f", r.bad), r.ok ? "ok" : "stuck")).append('\n');
      Files.write(csvPath, csv.toString().getBytes(StandardCharsets.UTF_8));
    }
    recs.sort((x, y) -> Double.compare(y.bad, x.bad));
    StringBuilder tsv = new StringBuilder("scenario\tname\tseed\tloser\tbad\tpassive\twasted\texposed\trounds\tbanners\n");
    Set<String> seenScen = new HashSet<>(); int n = 0;
    for (Rec r : recs) {
      if (n >= pick || !r.ok || r.winner == null) continue;
      if (!seenScen.add(r.code)) continue;   // one game a scenario, so the picks range widely
      n++; int L = r.winner == Side.TOP ? 1 : 0;
      tsv.append(String.join("\t", r.code, r.name, String.valueOf(r.seed), r.winner.other().name(), String.format(Locale.ROOT, "%.1f", r.bad),
        String.valueOf(r.passive[L]), String.valueOf(r.wasted[L]), String.valueOf(r.exposed[L]), String.valueOf(r.rounds), r.mbT + "-" + r.mbB)).append('\n');
      Files.write(dir.resolve(r.code + "-" + r.seed + ".game"), String.join("\n", r.hist).concat("\n").getBytes(StandardCharsets.UTF_8));
      Files.write(dir.resolve(r.code + "-" + r.seed + ".log.txt"), logOf(r).getBytes(StandardCharsets.UTF_8));
    }
    Files.write(dir.resolve("picks.tsv"), tsv.toString().getBytes(StandardCharsets.UTF_8));
    System.out.println("BotReview: " + recs.size() + " games, " + n + " picked, output in " + dir);
  }

  static Rec play(String text, long seed, String level) {
    Rec r = new Rec(); Scenario sc = Scenario.parse(text); r.code = sc.code; r.name = sc.name; r.seed = seed;
    Game g = new Game(sc, new Random(seed)); g.start(deck.equals("BASE") ? new LinkedHashSet<>() : new LinkedHashSet<>(Collections.singletonList("DECK:" + deck)));
    Random rt = new Random(seed * 7919 + 13), rb = new Random(seed * 104729 + 3);
    LookaheadBot top = level.equals("stronger") ? LookaheadBot.stronger() : new LookaheadBot(), bot = level.equals("stronger") ? LookaheadBot.stronger() : new LookaheadBot();
    int steps = 0, rejects = 0;
    while (g.phase() != Game.Phase.OVER && steps < 30000) {
      Decision d = g.decision(); Action act = d.side == Side.TOP ? top.choose(g, rt) : bot.choose(g, rb);
      try { g.apply(act); steps++; rejects = 0; } catch (RuntimeException e) { if (++rejects > 200) break; }
    }
    r.ok = g.phase() == Game.Phase.OVER; r.winner = g.winner(); r.rounds = g.turn() / 2;
    r.mbT = g.banners(Side.TOP); r.mbB = g.banners(Side.BOTTOM); r.hist = g.encodedHistory();
    measure(sc, r);
    int L = r.winner == Side.TOP ? 1 : r.winner == Side.BOTTOM ? 0 : -1;
    r.bad = L < 0 ? 0 : r.passive[L] * 1.0 + r.wasted[L] * 0.3 + r.exposed[L] * 1.5 + Math.max(0, Math.abs(r.mbT - r.mbB) - 2) * 0.5;
    return r;
  }

  /** Replays the game and counts, for each side's turns, passivity, wasted orders and units left exposed and lost. */
  static void measure(Scenario sc, Rec r) {
    Game g = new Game(sc, new Random(0));
    Side turnSide = null; int turnStart = -1; Set<Integer> ordered = new HashSet<>(), acted = new HashSet<>();
    Map<Side, Set<Integer>> weak = new EnumMap<>(Side.class), still = new EnumMap<>(Side.class);
    for (Side s : Side.values()) { weak.put(s, new HashSet<>()); still.put(s, new HashSet<>()); }
    for (int i = 0; i < r.hist.size(); i++) {
      Action a = Action.decode(r.hist.get(i));
      Decision d = i == 0 ? null : g.decision();
      if (a.type == Action.Type.PLAY_CARD && d != null) {
        if (turnSide != null) { close(r, turnSide, turnStart, ordered, acted); still.get(turnSide).removeAll(acted); }
        turnSide = d.side; turnStart = i; ordered.clear(); acted.clear();
        weak.get(d.side).clear(); still.get(d.side).clear();
        for (Piece p : g.own(d.side)) if (!p.isLeader() && p.hex != null && !p.gone && p.blocks <= 1 && HeuristicBot.distEnemy(g, p.hex, d.side) <= 1) { weak.get(d.side).add(p.id); still.get(d.side).add(p.id); }
        r.turns[d.side == Side.TOP ? 0 : 1]++;
      }
      if (a.type == Action.Type.ORDER && d != null && d.side == turnSide) { Piece p = g.piece(Integer.parseInt(a.args.get(0))); if (!p.isLeader()) ordered.add(p.id); }
      if ((a.type == Action.Type.MOVE || a.type == Action.Type.ATTACK) && d != null && d.side == turnSide) acted.add(Integer.parseInt(a.args.get(0)));
      g.applyRecorded(a);
      // a unit weak and next to the enemy at the start of its own turn, left where it was that turn, and lost before its next
      for (Side s : Side.values()) for (Iterator<Integer> it = still.get(s).iterator(); it.hasNext(); ) {
        int id = it.next(); Piece p = g.piece(id);
        if (p.gone && !(s == turnSide && acted.contains(id))) { r.exposed[s == Side.TOP ? 0 : 1]++; r.stepMarks.put(i, "exposed: " + p.label() + " left weak next to the enemy and lost"); it.remove(); }
      }
    }
    if (turnSide != null) close(r, turnSide, turnStart, ordered, acted);
  }
  static void close(Rec r, Side s, int start, Set<Integer> ordered, Set<Integer> acted) {
    int k = s == Side.TOP ? 0 : 1; int w = 0; for (int id : ordered) if (!acted.contains(id)) w++;
    r.wasted[k] += w;
    if (!ordered.isEmpty() && acted.isEmpty()) { r.passive[k]++; r.stepMarks.put(start, "passive: " + ordered.size() + " ordered, none moved or battled"); }
    else if (w >= 2) r.stepMarks.put(start, "wasted: " + w + " of " + ordered.size() + " ordered neither moved nor battled");
  }

  static String logOf(Rec r) {
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(r.code)) sc = s; }
    Game g = new Game(sc, new Random(0)); StringBuilder b = new StringBuilder(); int seen = 0;
    Side loser = r.winner == null ? null : r.winner.other();
    b.append(r.name).append(" (").append(r.code).append("), seed ").append(r.seed).append(": ").append(r.winner).append(" wins ").append(r.mbT).append("-").append(r.mbB)
      .append(" in ").append(r.rounds).append(" rounds; loser ").append(loser).append("\n\n");
    for (int i = 0; i < r.hist.size(); i++) {
      String mk = r.stepMarks.get(i);
      if (mk != null) b.append("  << [").append(i).append("] ").append(mk).append("\n");
      g.applyRecorded(Action.decode(r.hist.get(i)));
      List<String> l = g.log(); for (; seen < l.size(); seen++) b.append('[').append(i).append("] ").append(l.get(seen)).append('\n');
    }
    return b.toString();
  }
}
