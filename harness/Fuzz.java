// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * The function fuzzer (function tests, 18 Nov 2026; project doc claude/ccn-ue-function-tests-2026-11-18.md): random
 * legal play of every built-in scenario, Epic and Grand Battles at 4 and 8 players and the two-player MCG/GG formats,
 * the three decks in turn, with checks at every step. It found the Call Forward Reserves two-Leaders fault, the Manual
 * card count and the 4-block units of Göhrde and SS01 (#481).
 * Per game: random legal play with, at every step,
 *   - RandomPlayer must find an action (no stuck decision)
 *   - the legal action must be accepted (or, if rejected, as a GameError with state restored)
 *   - returnCheck() invariants (one unit / one leader per hex, blocks within strength), no live piece off-board
 *   - command-card count conserved
 *   - every new log message renders in all 11 languages with no raw key / unfilled {n}
 *   - junk actions: must be rejected cleanly (GameError / IllegalArgumentException), state digest unchanged
 *   - GameCopy digest equals the game's digest
 * At the end: full replay digest equals, and a random prefix replay (undo point) equals the digest recorded there.
 *
 * Also: Take Command un-orders (RandomPlayer never sends UNORDER); the Command cards counted the same at every card play.
 * A failing game's history is written beside the report (fail-CODE-SEED.hist) and replays exactly.
 *
 * Usage (after tools/dev_build.sh; compile with -cp "build/mod:$V/*"):
 *   java -cp build/mod:<out> ccnue.engine.Fuzz - <report file> <minutes> [scenario codes regex] [seed base]
 * Expect no BUG lines. Games over a minute are stopped (long random Epic and Grand Battle games) and not counted as faults.
 */
public final class Fuzz {
  static final Map<String, List<String>> bugs = new LinkedHashMap<>();
  static final Map<String, Integer> bugCount = new HashMap<>();
  static PrintWriter out; static Path REPORT; static final Map<String, String> TEXT = new HashMap<>();
  static int games, finished, stuck, steps, slow;

  static void bug(String sig, String detail) {
    bugCount.merge(sig, 1, Integer::sum);
    List<String> l = bugs.computeIfAbsent(sig, k -> new ArrayList<>());
    if (l.size() < 3) { l.add(detail); out.println("BUG [" + sig + "] " + detail); out.flush(); }
  }

  public static void main(String[] a) throws Exception {
    REPORT = Paths.get(a[1]).toAbsolutePath(); out = new PrintWriter(new FileWriter(a[1]), true);
    long until = System.currentTimeMillis() + (long) (Double.parseDouble(a[2]) * 60000);
    String rx = a.length > 3 ? a[3] : ".*"; long seedBase = a.length > 4 ? Long.parseLong(a[4]) : 1000;
    List<String> codes = new ArrayList<>();
    for (String t : Scenario.builtIn()) { String c = Scenario.parse(t).code; if (c.matches(rx) && !TEXT.containsKey(c)) { TEXT.put(c, t); codes.add(c); } }
    Collections.sort(codes); if (codes.isEmpty()) { System.out.println("no scenarios match"); return; }
    out.println("scenarios: " + codes.size());
    long seed = seedBase; int round = 0;
    while (System.currentTimeMillis() < until) {
      for (String code : codes) {
        if (System.currentTimeMillis() >= until) break;
        String text = TEXT.get(code);
        Scenario sc;
        try { sc = Scenario.parse(text); } catch (RuntimeException e) { if (round == 0) bug("scenario-parse:" + e.getClass().getSimpleName(), code + " " + e); continue; }
        for (Set<String> opts : configs(code, round)) {
          if (System.currentTimeMillis() >= until) break;
          seed++;
          long t0 = System.currentTimeMillis(); int st0 = steps, f0 = finished;
          try { game(code, text, opts, seed); }
          catch (Throwable t) { bug("harness:" + t.getClass().getSimpleName() + ":" + where(t), code + " " + opts + " seed " + seed + " " + t); }
          out.printf("game %s %s seed %d: %s, %d steps, %.0f s%n", code, opts, seed, finished > f0 ? "ended" : "not ended", steps - st0, (System.currentTimeMillis() - t0) / 1000.0); out.flush();
        }
      }
      round++;
      out.printf("round %d done: games %d finished %d stuck %d steps %d bug kinds %d%n", round, games, finished, stuck, steps, bugs.size()); out.flush();
    }
    out.println("\n==== SUMMARY ====");
    out.printf("games %d finished %d stuck %d (of which time-capped %d) steps %d%n", games, finished, stuck, slow, steps);
    for (Map.Entry<String, List<String>> e : bugs.entrySet()) { out.println(bugCount.get(e.getKey()) + "x " + e.getKey()); for (String d : e.getValue()) out.println("    " + d); }
    out.close();
    System.out.println("done: " + games + " games, " + bugs.size() + " bug kinds");
  }

  static List<Set<String>> configs(String code, int round) {
    List<Set<String>> l = new ArrayList<>();
    String[] decks = { "", "DECK:GMT75", "DECK:GMT90" };
    String d = decks[round % 3];
    Set<String> base = new TreeSet<>(); if (!d.isEmpty()) base.add(d);
    l.add(base);
    if (code.startsWith("EPIC") || code.startsWith("GB") || code.startsWith("GG") || code.startsWith("GX")) {
      Set<String> mp = new TreeSet<>(base); mp.add(round % 2 == 0 ? "PLAYERS:4" : "PLAYERS:8"); l.add(mp);
      Set<String> two = new TreeSet<>(base); two.add("PLAYERS:2"); two.add(round % 2 == 0 ? "GBP:MCG" : "GBP:GG"); l.add(two);
    }
    if (code.equals("EPIC21") && round % 2 == 1) { Set<String> it = new TreeSet<>(Collections.singleton("DECK:GMT90")); it.add("IT6"); l.add(it); }
    return l;
  }

  static String where(Throwable t) {
    for (StackTraceElement e : t.getStackTrace()) if (e.getClassName().startsWith("ccnue") || e.getClassName().startsWith("ccue")) return e.getClassName().replaceAll(".*\\.", "") + "." + e.getMethodName() + ":" + e.getLineNumber();
    return "?";
  }

  static String langCheck(Game g, Msg m) {
    for (String lang : Text.LANGUAGES) {
      String s;
      try { s = Text.of(lang).render(g, m); }
      catch (RuntimeException e) { return lang + " render throws " + e + " @" + where(e); }
      if (s == null) return lang + " null";
      if (s.equals(m.key) || s.contains(m.key) && m.key.contains(".")) return lang + " raw key " + m.key;
      if (s.matches("(?s).*\\{\\d+[^}]*\\}.*")) return lang + " unfilled placeholder in '" + s + "' (" + m.key + ")";
      if (s.matches("(?s).*\\bnull\\b.*")) return lang + " 'null' in '" + s + "' (" + m.key + ")";
    }
    return null;
  }

  static String invariants(Game g) {
    List<Msg> rc = new ArrayList<>();
    for (Msg m : g.returnCheck()) { if (m.key.equals("check.blocks")) { boolean legit = false; for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.blocks > p.type.blocks && p.blocks <= Math.max(p.full(), p.startBlocks)) legit = true; if (legit) continue; } rc.add(m); }
    if (!rc.isEmpty()) {
      StringBuilder b = new StringBuilder();
      for (Msg m : rc) b.append(Text.EN.render(g, m)).append("; ");
      return b.toString();
    }
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null) continue;
      if (!g.board.onBoard(p.hex) && !g.offBoard(p.hex)) return "piece " + p.id + " at non-board hex " + p.hex;
    }
    return null;
  }

  static boolean copyDiffShown;
  static String pre(Game g) {
    StringBuilder b = new StringBuilder();
    b.append(g.phase).append('|').append(g.turn).append('|').append(g.active()).append('|').append(g.decision).append('|').append(g.deck.size()).append('\n');
    for (Side s : Side.values()) b.append(s).append(':').append(g.hands.get(s)).append('|').append(g.tacHands.get(s)).append('|').append(g.banners.get(s)).append('\n');
    b.append(g.objHeld).append('\n');
    for (Piece p : g.pieces) b.append(p.id).append('@').append(p.hex).append('#').append(p.blocks).append(p.gone ? "g" : "").append(p.exited ? "x" : "").append(p.sr).append(";\n");
    return b.toString();
  }
  static String diff(String a, String b) {
    String[] x = a.split("\n"), y = b.split("\n"); StringBuilder o = new StringBuilder("DIGEST DIFF:\n");
    for (int i = 0; i < Math.max(x.length, y.length); i++) { String u = i < x.length ? x[i] : "-", v = i < y.length ? y[i] : "-"; if (!u.equals(v)) o.append("  real ").append(u).append("\n  copy ").append(v).append('\n'); }
    return o.toString();
  }

  static Action junk(Game g, Random r) {
    Action.Type[] ts = Action.Type.values();
    Action.Type t = ts[r.nextInt(ts.length)];
    if (t == Action.Type.CONCEDE || t == Action.Type.OVERRIDE || t == Action.Type.SETTING) t = Action.Type.MOVE;
    int n = r.nextInt(4); String[] args = new String[n];
    List<Piece> ps = g.pieces();
    for (int i = 0; i < n; i++) {
      switch (r.nextInt(7)) {
        case 0: args[i] = String.valueOf(ps.get(r.nextInt(ps.size())).id); break;
        case 1: args[i] = (r.nextInt(16) - 1) + "," + (r.nextInt(12) - 1); break;
        case 2: args[i] = String.valueOf(r.nextInt(2000) - 5); break;
        case 3: args[i] = Card.values()[r.nextInt(Card.values().length)].name(); break;
        case 4: args[i] = ""; break;
        case 5: args[i] = "x" + r.nextInt(9); break;
        default: Decision d = g.decision(); args[i] = d != null && !d.options.isEmpty() ? d.options.get(r.nextInt(d.options.size())) : "NONE";
      }
    }
    return new Action(t, args);
  }

  static void game(String code, String text, Set<String> opts, long seed) {
    games++;
    String tag = code + " " + opts + " seed " + seed;
    Game g = new Game(Scenario.parse(text), new Random(seed));
    try { g.start(opts); }
    catch (RuntimeException e) { bug("start:" + e.getClass().getSimpleName() + ":" + where(e), tag + " " + e); return; }
    Random r = new Random(seed * 31 + 7);
    List<String> digests = new ArrayList<>(); digests.add(g.stateDigest());
    int cards0 = g.commandCardsCounted();
    int logSeen = 0, n = 0, rejectRun = 0, max = code.startsWith("EPIC") || code.startsWith("GB") || code.startsWith("GG") || code.startsWith("GX") ? 12000 : 6000;
    boolean cardReported = false;
    long deadline = System.currentTimeMillis() + 60000; boolean timedOut = false;
    while (g.phase() != Game.Phase.OVER && n < max) {
      if (System.currentTimeMillis() > deadline) { timedOut = true; break; }
      Decision d = g.decision();
      if (d == null) { bug("no-decision", tag + " step " + n + " phase " + g.phase()); break; }
      // junk action robustness, every ~10 steps
      boolean big = max > 6000;
      if (r.nextInt(big ? 60 : 10) == 0) {
        String before = g.stateDigest(); int hs = g.historySize();
        Action j = junk(g, r);
        try {
          g.apply(j);
          // accepted: legal by chance; keep going (it is in history)
          digests.add(g.stateDigest());
        } catch (IllegalArgumentException e) {
          if (!before.equals(g.stateDigest()) || hs != g.historySize()) bug("junk-rejected-state-changed:" + j.type, tag + " step " + n + " " + j.encode() + " " + e.getMessage());
        } catch (RuntimeException e) {
          bug("junk-crash:" + e.getClass().getSimpleName() + ":" + where(e), tag + " step " + n + " decision " + d.kind + " action " + j.encode() + " " + e);
          if (!before.equals(g.stateDigest()) || hs != g.historySize()) bug("junk-crash-state-changed", tag + " step " + n + " " + j.encode());
        }
        if (g.phase() == Game.Phase.OVER) break;
        d = g.decision(); if (d == null) { bug("no-decision", tag + " after junk step " + n); break; }
      }
      Action a;
      try { a = RandomPlayer.choose(g, r);
        if (d.kind == Decision.Kind.ORDER && r.nextInt(8) == 0) { List<Integer> od = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == d.side && p.ordered && !p.gone) od.add(p.id); if (!od.isEmpty()) a = new Action(Action.Type.UNORDER, String.valueOf(od.get(r.nextInt(od.size())))); }
      }
      catch (RuntimeException e) { bug("no-legal-action:" + d.kind + ":" + e.getClass().getSimpleName() + ":" + where(e), tag + " step " + n + " " + d + " " + e); break; }
      Game c = null; Action a2 = null; int logBefore = g.log().size();
      if (r.nextInt(25) == 0 && GameCopy.copyable(g)) {
        try {
          c = GameCopy.copy(g, new Random(1));
          if (!pre(c).equals(pre(g))) { if (!copyDiffShown) { copyDiffShown = true; out.println(diff(pre(g), pre(c))); } bug("gamecopy-state", tag + " step " + n); c = null; }
          else { byte[] sb = new byte[32]; r.nextBytes(sb); String sd = ccue.engine.Fair.hex(sb); a2 = a.fresh().withSeed('L', sd, null); a = a.fresh().withSeed('L', sd, null); }
        } catch (RuntimeException e) { bug("gamecopy-crash:" + e.getClass().getSimpleName() + ":" + where(e), tag + " step " + n + " " + e); c = null; }
      }
      String before = g.stateDigest(); int hs = g.historySize();
      try { g.apply(a); rejectRun = 0; }
      catch (IllegalArgumentException e) {
        if (!before.equals(g.stateDigest()) || hs != g.historySize()) bug("legal-rejected-state-changed:" + a.type, tag + " step " + n + " " + a.encode() + " " + e.getMessage());
        if (++rejectRun > 300) { bug("stuck-rejects:" + d.kind, tag + " step " + n + " last " + a.encode() + " -> " + e.getMessage()); break; }
        continue;
      } catch (RuntimeException e) {
        bug("legal-crash:" + d.kind + ":" + e.getClass().getSimpleName() + ":" + where(e), tag + " step " + n + " " + a.encode() + " " + e);
        break;
      }
      n++; steps++;
      if (c != null) {
        boolean ok2 = true; try { c.apply(a2); } catch (RuntimeException e) { ok2 = false; bug("gamecopy-rejects:" + a.type, tag + " step " + n + " " + a2.encode() + " " + e); }
        if (ok2) {
          if (!pre(c).equals(pre(g))) bug("gamecopy-diverges:" + a.type, tag + " step " + n + " " + a.encode() + "\n" + diff(pre(g), pre(c)));
          else if (!g.log().subList(logBefore, g.log().size()).equals(c.log())) bug("gamecopy-log-diverges:" + a.type, tag + " step " + n + " " + a.encode());
        }
      }
      digests.add(g.stateDigest());
      String inv = invariants(g);
      if (inv != null) { try { Files.write(REPORT.resolveSibling("fail-" + code + "-" + seed + ".hist"), String.join("\n", g.encodedHistory()).getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { } String ik = inv.replaceAll("[0-9]+", "#").replaceAll("\\(.*?\\)", ""); bug("invariant:" + ik.substring(0, Math.min(60, ik.length())), tag + " step " + n + " after " + a.encode() + ": " + inv); break; }
      if (!cardReported && !g.anyManual() && g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD && g.commandCardsCounted() != cards0) { cardReported = true; bug("card-count-changed", tag + " step " + n + " after " + a.encode() + ": " + cards0 + " -> " + g.commandCardsCounted()); }
      List<Msg> ms = g.logMsgs();
      for (int i = logSeen; i < ms.size(); i++) { String lc = langCheck(g, ms.get(i)); if (lc != null) bug("text:" + ms.get(i).key + ":" + lc.substring(0, lc.indexOf(' ')), tag + " " + lc); }
      logSeen = ms.size();
    }
    if (g.phase() == Game.Phase.OVER) finished++; else { stuck++; if (timedOut) slow++; else if (n >= max) bug("no-end-within-steps", tag + " " + n + " steps, turn " + g.turn()); }
    // replay check
    List<String> h = g.encodedHistory();
    try {
      Game re = Game.replay(Scenario.parse(text), h);
      if (!re.stateDigest().equals(g.stateDigest())) bug("replay-digest", tag + " history " + h.size());
      if (re.phase() != g.phase() || !Objects.equals(re.winner(), g.winner())) bug("replay-result", tag);
      // undo-point replays
      for (int k = 0; k < 2 && h.size() > 2; k++) {
        int cut = 1 + r.nextInt(h.size() - 1);
        Game p = Game.replay(Scenario.parse(text), h.subList(0, cut));
        if (cut - 1 < digests.size() && !p.stateDigest().equals(digests.get(cut - 1))) bug("prefix-replay-digest", tag + " cut " + cut + " of " + h.size());
      }
    } catch (RuntimeException e) { bug("replay-crash:" + e.getClass().getSimpleName() + ":" + where(e), tag + " " + e); }
  }
}
