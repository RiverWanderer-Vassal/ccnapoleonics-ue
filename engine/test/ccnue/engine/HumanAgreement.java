// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;


import ccue.engine.Side;
import ccue.vlog.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * How often the bot would choose what strong players chose (bot thread, 14 Nov 2026; Mark: "we seem to be optimising
 * Standard but learning nothing new"). Reads CCN v4/v5 tournament logs (tools/ai: crawl_ccnnet.py, fetch_logs.py; the
 * logs are other players' games, git-ignored, no names kept) and rebuilds the board at every attack a player made:
 *  - pieces: the scenario's UE set-up, each unit matched to the log's piece on the same starting hex (v5's board grid),
 *    then moved as the log's move commands move it; off the board or onto another map counts as gone;
 *  - strength: the set-up's, updated whenever the chat names the unit with its blocks ("... [3]");
 *  - the attack: the module's Attacker and Target markers give the two hexes, the chat line the attacker's blocks;
 *  - moved this turn: the unit's hex differs from its hex at the start of the turn.
 * For each attack it asks the bot to score every legal target of that attacker (HeuristicBot.battleScore, the Standard's
 * terms) and records whether the player's target was the bot's first choice and its rank, by attacker arm and target arm.
 *
 *   java -cp <classes> ccnue.engine.HumanAgreement <dir of .vlog> <dir of extracted .json> [--standard] [--csv out.csv]
 */
public final class HumanAgreement {
  static final OffsetGrid GRID = new OffsetGrid(75, 118.5, 87, 133, 75.33);
  static final Pattern ATTACK = Pattern.compile("\\(([^)]+)\\) attacks from (.*?)\\[(\\d+)\\]"), TARGET = Pattern.compile("\\(([^)]+)\\) targets (.*?)\\[(\\d+)\\]"),
    TURN = Pattern.compile("\\*\\*\\* (.+?) Turn (\\d+) \\*\\*\\*");

  public static void main(String[] a) throws Exception {
    boolean standard = Arrays.asList(a).contains("--standard"); String csv = null;
    for (int i = 0; i < a.length; i++) if (a[i].equals("--summary")) SUMMARY = a[i + 1];
    for (int i = 0; i < a.length; i++) if (a[i].equals("--csv")) csv = a[i + 1];
    Map<String, String> codeOf = new HashMap<>(), verOf = new HashMap<>();
    for (Path j : Files.newDirectoryStream(Paths.get(a[1]), "*.json")) {
      String t = Files.readString(j); Matcher f = Pattern.compile("\"file\": \"([^\"]+)\"").matcher(t), c = Pattern.compile("\"code\": \"([^\"]*)\"").matcher(t);
      if (f.find() && c.find()) codeOf.put(f.group(1), norm(c.group(1)));
      Matcher ver = Pattern.compile("\"version\": \"([^\"]*)\"").matcher(t); if (f.find(0) && ver.find()) verOf.put(f.group(1), ver.group(1));
    }
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    Tally all = new Tally(); Map<String, Tally> byKind = new TreeMap<>(); List<String> rows = new ArrayList<>(); OPTS.clear();
    OPTS.add("case,game,chosen,expHits,tArt,tCav,tInf,tBlocks,pKill,tSupport,tIgnore,melee,backDice,moved,aArt,aCav,dist,botScore");
    int logs = 0, used = 0;
    for (Path v : Files.newDirectoryStream(Paths.get(a[0]), "*.vlog")) {
      String code = codeOf.get(v.getFileName().toString()); logs++;
      String ver = verOf.getOrDefault(v.getFileName().toString(), "");
      if ((code == null || !texts.containsKey(code)) && (ver.startsWith("4.") || ver.startsWith("5."))) code = identify(v, texts);
      else if (code != null && !texts.containsKey(code)) code = null;   // no scenario named in the log: find it by its set-up
      if (code == null) continue;
      try { if (game(v, texts.get(code), standard, all, byKind, rows)) used++; } catch (Exception e) { System.err.println("skip " + v.getFileName() + ": " + e); }
    }
    System.out.printf("%d logs, %d read with a UE scenario; %d attacks scored (%d with one legal target only)%n", logs, used, all.n, all.single);
    System.out.printf("bot's first choice = the player's: %.1f%% of attacks with a choice; player's target in the bot's top two: %.1f%%; mean rank %.2f of %.1f targets%n",
        100.0 * all.top / Math.max(1, all.n - all.single), 100.0 * all.top2 / Math.max(1, all.n - all.single), all.rankSum / Math.max(1, all.n - all.single), all.optSum / Math.max(1, all.n - all.single));
    System.out.println("by attacker > target arm (attacks with a choice: agree%, mean rank):");
    for (Map.Entry<String, Tally> e : byKind.entrySet()) { Tally t = e.getValue(); int c = t.n - t.single; if (c >= 5) System.out.printf("  %-14s %4d  %5.1f%%  %.2f%n", e.getKey(), c, 100.0 * t.top / c, t.rankSum / c); }
    if (csv != null) Files.write(Paths.get(csv), rows);
    for (int i = 0; i < a.length; i++) if (a[i].equals("--opts")) Files.write(Paths.get(a[i + 1]), OPTS);
    if (SUMMARY != null) for (String l : SUM) System.out.println(l);
    for (int i = 0; i < a.length; i++) if (a[i].equals("--positions")) { Files.write(Paths.get(a[i + 1]), POS); System.out.println(POS.size() - 1 + " positions written, from " + posGames + " games with a winner"); }
  }

  /** One row per legal target of every attack scored (--opts file.csv): its features and whether the player chose it. */
  static final List<String> OPTS = new ArrayList<>(); static int caseNo;
  /**
   * One row per side at each turn start of a game the log shows won (--positions file.csv): the position score's terms
   * ({@link EvalFeatures}) from that side's view, and whether that side won. For fitting the Stronger's score to how
   * players' games went (bot thread, 15 Nov 2026).
   */
  static final List<String> POS = new ArrayList<>(Collections.singletonList("game,scenario,side,turn,won," + String.join(",", EvalFeatures.NAMES)));
  static int posGames;
  /** --summary CODE[,CODE...]: a per-game summary of that scenario's logs (who won, where each side battled, units lost, cards played). */
  static final boolean DEBUG_OFF = Boolean.getBoolean("ha.off");
  static String SUMMARY; static final List<String> SUM = new ArrayList<>();
  static final Pattern PLAYS = Pattern.compile("\\((\\w+)\\) plays (.+?) from");
  static final Pattern BANNER_ADD = Pattern.compile("adds a Victory Banner to the (\\S+) Side"), BANNER_DEL = Pattern.compile("removes a Victory Banner from the (\\S+) Side");

  static final class Tally { int n, single, top, top2; double rankSum, optSum; }

  static final class Tracked { final String id; Piece ue; int x, y; String map; boolean gone, escaped; Tracked(String id) { this.id = id; } }

  /** One log: returns whether it was read. */
  static boolean game(Path v, String scText, boolean standard, Tally all, Map<String, Tally> byKind, List<String> rows) throws Exception {
    List<String> fl = SavedGame.flat(SavedGame.text(Files.readAllBytes(v)));
    List<String> setup = new ArrayList<>(); for (String e : fl) if (!e.startsWith("LOG")) setup.add(e);
    Scenario sc = Scenario.parse(scText); Game g0 = new Game(sc, new Random(1)); g0.start(new LinkedHashSet<>());
    // match each UE unit to a log piece on its starting hex
    Map<String, List<LegacyPiece>> atHex = new HashMap<>();
    for (LegacyPiece p : LegacyPiece.all(setup)) if ("Main Map".equals(p.map)) { int[] h = GRID.hex(p.x, p.y); atHex.computeIfAbsent(h[0] + "," + h[1], k -> new ArrayList<>()).add(p); }
    Map<String, Tracked> byId = new HashMap<>(); Map<Integer, Tracked> byUe = new HashMap<>();
    int units = 0;
    for (Piece p : g0.pieces()) {
      if (p.gone || p.hex == null || p.type == null) continue; units++;
      List<LegacyPiece> c = atHex.get(p.hex.c + "," + p.hex.r); if (c == null) continue;
      LegacyPiece best = null; String word = stem(p.type.name);
      for (LegacyPiece lp : c) { if (byId.containsKey(lp.id)) continue; if (lp.name != null && lp.name.toLowerCase(Locale.ROOT).contains(word)) { best = lp; break; } if (best == null && lp.name != null && !lp.name.matches("(?i).*(marker|banner|attacker|target|order).*")) best = lp; }
      if (best == null) continue;
      Tracked t = new Tracked(best.id); t.ue = p; t.x = best.x; t.y = best.y; t.map = best.map; byId.put(best.id, t); byUe.put(p.id, t);
    }
    if (byUe.size() < units * 0.9) return false;   // a set-up that does not match well enough
    // Leaders too (15 Nov 2026), so that a lost Leader counts as the other side's banner: the log piece on his hex named for him
    for (Piece p : g0.pieces()) {
      if (p.gone || p.hex == null || !p.isLeader()) continue;
      List<LegacyPiece> c = atHex.get(p.hex.c + "," + p.hex.r); if (c == null) continue;
      LegacyPiece best = null;
      for (LegacyPiece lp : c) {
        if (byId.containsKey(lp.id) || lp.name == null) continue;
        if ((p.name != null && lp.name.contains(p.name)) || lp.name.matches("(?i).*(leader|general|marshal).*") && !lp.name.matches("(?i).*(banner|vp|marker).*")) { best = lp; break; }
      }
      if (best == null) continue;
      Tracked t = new Tracked(best.id); t.ue = p; t.x = best.x; t.y = best.y; t.map = best.map; byId.put(best.id, t); byUe.put(p.id, t);
    }
    Map<Integer, Integer> blocks = new HashMap<>(); for (Piece p : g0.pieces()) if (p.type != null) blocks.put(p.id, p.blocks);
    Map<String, int[]> markers = new LinkedHashMap<>(); Map<String, String> markerName   // in the order last placed or moved (latest() takes the last)
    = new HashMap<>();
    Map<Integer, String> turnStart = new HashMap<>();
    String pendingAtk = null; int pendingBlocks = 0; Side pendingSide = null;
    Map<String, Integer> attacksBy = new TreeMap<>(); Map<String, Integer> cardsBy = new TreeMap<>();
    Map<String, Integer> tally = new HashMap<>(); Map<String, Side> sideOf = new HashMap<>(); List<String[]> pos = new ArrayList<>(); int turnNo = 0;
    for (String e : fl) {
      if (!e.startsWith("LOG\t")) continue;
      String b = e.substring(4);
      if (b.startsWith("M/")) {
        String[] f = b.split("/", -1); if (f.length < 5) continue;
        Tracked t = byId.get(f[1]);
        int x = parse(f[3]), y = parse(f[4]);
        if (t != null) {
          boolean wasOn = !t.gone; t.map = f[2]; t.x = x; t.y = y; t.gone = !"Main Map".equals(f[2]) || !onBoard(sc, x, y);
          // off the map at its own side's edge: escaped (a Leader leaving the battlefield), not lost; a lost piece goes to the
          // other side's banner track at the far edge (Mark, 15 Nov 2026: tell an escaped Leader from an eliminated one)
          t.escaped = t.gone && "Main Map".equals(f[2]) && (t.ue.side == Side.TOP ? y < 80 : y > 760);
          if (DEBUG_OFF && wasOn && t.gone) System.err.println("OFF\t" + (t.ue.isLeader() ? "LEADER" : "UNIT") + "\t" + t.ue.side + "\t" + f[2] + "\t" + x + "," + y);
        }
        if (markerName.containsKey(f[1])) { markers.remove(f[1]); } if (markerName.containsKey(f[1])) markers.put(f[1], "Main Map".equals(f[2]) ? new int[] { x, y } : null);
      } else if (b.startsWith("+/")) {
        for (LegacyPiece lp : LegacyPiece.all(List.of(b))) if (lp.name != null && (lp.name.equals("Attacker") || lp.name.equals("Target"))) { markerName.put(lp.id, lp.name); markers.put(lp.id, "Main Map".equals(lp.map) ? new int[] { lp.x, lp.y } : null); }
      } else if (b.startsWith("-/")) {
        String id = b.split("/", -1)[1]; markers.remove(id); Tracked t = byId.get(id); if (t != null) t.gone = true;
      } else if (b.startsWith("CHAT")) {
        String t = b.replaceAll("<[^>]*>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
        if (t.contains("UNDO:")) { pendingAtk = null; continue; }
        Matcher m = TURN.matcher(t);
        if (m.find()) {
          turnStart.clear(); for (Tracked k : byUe.values()) turnStart.put(k.ue.id, k.map + k.x + "," + k.y);
          turnNo++; if (turnNo > 1) pos.add(position(scText, byUe, blocks, tally, sideOf, turnNo));
          continue;
        }
        Matcher pm = PLAYS.matcher(t); if (SUMMARY != null && pm.find()) cardsBy.merge(pm.group(1) + " " + pm.group(2), 1, Integer::sum);
        Matcher bm = BANNER_ADD.matcher(t); if (bm.find()) { tally.merge(bm.group(1), 1, Integer::sum); continue; }
        bm = BANNER_DEL.matcher(t); if (bm.find()) { tally.merge(bm.group(1), -1, Integer::sum); continue; }
        m = ATTACK.matcher(t);
        if (m.find()) {
          pendingAtk = latest(markers, markerName, "Attacker"); pendingBlocks = Integer.parseInt(m.group(3));
          if (pendingAtk != null) for (Tracked k : byUe.values()) { if (k.gone) continue; int[] h = GRID.hex(k.x, k.y); if ((h[0] + "," + h[1]).equals(pendingAtk)) { sideOf.putIfAbsent(m.group(1), k.ue.side); break; } }
          continue;
        }
        m = TARGET.matcher(t);
        if (m.find() && pendingAtk != null) {
          String tgt = latest(markers, markerName, "Target"); int tBlocks = Integer.parseInt(m.group(3));
          score(scText, sc, byUe, blocks, turnStart, pendingAtk, pendingBlocks, tgt, tBlocks, standard, all, byKind, rows, v.getFileName().toString());
          if (SUMMARY != null && tgt != null) {   // where each side battled, from its own side of the table
            Side as = null; for (Tracked k : byUe.values()) { if (k.gone) continue; int[] h = GRID.hex(k.x, k.y); if ((h[0] + "," + h[1]).equals(pendingAtk)) { as = k.ue.side; break; } }
            if (as != null) for (Board.Flank f : g0.board.flanks(Board.parse(tgt), as)) attacksBy.merge(as + " " + f, 1, Integer::sum);
          }
          pendingAtk = null;
        }
      }
    }
    // the winner: the side whose banners (by name, as the players added them) reached the scenario's target
    // (a unit taken off the map is a banner for the other side; Leaders are not tracked, so a lost Leader is missed)
    Side won = null; Map<Side, Integer> fin = bannerCount(byUe, tally, sideOf);
    for (Side sd : Side.values()) if (fin.get(sd) >= g0.bannersNeeded(sd)) won = won == null ? sd : null;
    if (SUMMARY != null && Arrays.asList(SUMMARY.split(",")).contains(sc.code)) {
      Map<String, Integer> lost = new TreeMap<>(); for (Tracked k : byUe.values()) if (k.gone) lost.merge(k.ue.side + " " + (k.ue.isLeader() ? "LEADER" : k.ue.arm()), 1, Integer::sum);
      Map<Side, String> nameOf = new EnumMap<>(Side.class); for (Map.Entry<String, Side> e : sideOf.entrySet()) nameOf.put(e.getValue(), e.getKey());
      SUM.add(sc.code + " game " + Integer.toHexString(v.getFileName().toString().hashCode()) + ": winner " + (won == null ? "unclear" : nameOf.getOrDefault(won, won.name())) + "; banners " + fin
          + "; turns " + turnNo + "; sides " + nameOf + "\n  battles (by side, target's section from that side): " + attacksBy + "\n  units lost: " + lost + "\n  cards played: " + cardsBy);
    }
    if (won != null && sideOf.size() == 2) {
      posGames++;
      for (String[] r : pos) if (r != null) for (int k = 0; k < 2; k++) {
        Side sd = Side.valueOf(r[2 * k]);
        POS.add(v.getFileName().toString().hashCode() + "," + sc.code + "," + sd + "," + turnNo(r) + "," + (sd == won ? 1 : 0) + "," + r[2 * k + 1]);
      }
    }
    return true;
  }

  static String turnNo(String[] r) { return r[4]; }

  /** Each side's banners so far: the other side's units off the map, and the banners the players added (objectives). */
  static Map<Side, Integer> bannerCount(Map<Integer, Tracked> byUe, Map<String, Integer> tally, Map<String, Side> sideOf) {
    Map<Side, Integer> n = new EnumMap<>(Side.class); for (Side sd : Side.values()) n.put(sd, 0);
    for (Tracked k : byUe.values()) if (k.gone && !k.escaped) n.merge(k.ue.side.other(), 1, Integer::sum);
    for (Map.Entry<String, Integer> e : tally.entrySet()) { Side sd = sideOf.get(e.getKey()); if (sd != null) n.merge(sd, e.getValue(), Integer::sum); }
    for (Side sd : Side.values()) n.put(sd, Math.max(0, n.get(sd)));
    return n;
  }

  /** The position at a turn start: the units where the log has them, the blocks last reported, the banners so far; the score's terms from both sides' view. */
  static String[] position(String scText, Map<Integer, Tracked> byUe, Map<Integer, Integer> blocks, Map<String, Integer> tally, Map<String, Side> sideOf, int turnNo) {
    if (sideOf.size() < 2) return null;   // the side names are not known yet (no attack by each side)
    Game g = new Game(Scenario.parse(scText), new Random(1)); g.start(new LinkedHashSet<>());
    for (Piece p : g.pieces()) {
      if (p.type == null) { p.gone = true; p.hex = null; continue; }
      Tracked t = byUe.get(p.id);
      if (t == null || t.gone) { p.gone = true; p.hex = null; continue; }
      int[] h = GRID.hex(t.x, t.y); p.hex = Board.hex(h[0], h[1]); p.gone = false; p.blocks = blocks.getOrDefault(p.id, p.blocks);
    }
    g.banners.putAll(bannerCount(byUe, tally, sideOf));
    EvalFeatures ef = new EvalFeatures(); String[] r = new String[5];
    for (int k = 0; k < 2; k++) {
      Side sd = k == 0 ? Side.TOP : Side.BOTTOM; double[] f = ef.of(g, sd); StringBuilder b = new StringBuilder();
      for (int j = 0; j < f.length; j++) { if (j > 0) b.append(','); b.append(String.format(Locale.ROOT, "%.4f", f[j])); }
      r[2 * k] = sd.name(); r[2 * k + 1] = b.toString();
    }
    r[4] = String.valueOf(turnNo);
    return r;
  }

  static String latest(Map<String, int[]> markers, Map<String, String> names, String name) {
    String hex = null;
    for (Map.Entry<String, int[]> e : markers.entrySet()) if (name.equals(names.get(e.getKey())) && e.getValue() != null) { int[] h = GRID.hex(e.getValue()[0], e.getValue()[1]); hex = h[0] + "," + h[1]; }
    return hex;
  }

  static int parse(String s) { try { return Integer.parseInt(s); } catch (RuntimeException e) { return -1; } }
  static boolean onBoard(Scenario sc, int x, int y) { if (x < 0 || y < 0) return false; int[] h = GRID.hex(x, y); return h[0] >= 1 && h[1] >= 1 && h[1] <= 9 && h[0] <= 13; }

  /** Rebuilds the position and scores the attacker's targets. */
  static void score(String scText, Scenario sc, Map<Integer, Tracked> byUe, Map<Integer, Integer> blocks, Map<Integer, String> turnStart, String atkHex, int atkBlocks,
      String tgtHex, int tgtBlocks, boolean standard, Tally all, Map<String, Tally> byKind, List<String> rows, String file) {
    if (atkHex == null || tgtHex == null) return;
    Game g = new Game(Scenario.parse(scText), new Random(1)); g.start(new LinkedHashSet<>());   // the same set-up as the matched game (same seed), so piece ids match
    for (Piece p : g.pieces()) {
      if (p.type == null) { p.gone = true; p.hex = null; continue; }   // Leaders are not tracked yet
      Tracked t = byUe.get(p.id);
      if (t == null || t.gone) { p.gone = true; p.hex = null; continue; }
      int[] h = GRID.hex(t.x, t.y); p.hex = Board.hex(h[0], h[1]); p.gone = false;
      p.blocks = blocks.getOrDefault(p.id, p.blocks); p.ordered = false; p.moved = 0; p.battled = false;
    }
    Piece atk = g.unitAt(Board.parse(atkHex)), tgt = g.unitAt(Board.parse(tgtHex));
    if (atk == null || tgt == null || atk.side == tgt.side) return;
    atk.blocks = atkBlocks; tgt.blocks = tgtBlocks; blocks.put(atk.id, atkBlocks); blocks.put(tgt.id, tgtBlocks);
    Tracked ta = byUe.get(atk.id); String start = turnStart.get(atk.id);
    if (ta != null && start != null && !start.equals(ta.map + ta.x + "," + ta.y)) atk.moved = 1;
    atk.ordered = true;
    List<Board.Hex> opts = Combat.targets(g, atk);
    if (!opts.contains(tgt.hex)) return;   // the rebuilt position does not allow the player's target: skip it
    HeuristicBot bot = standard ? HeuristicBot.standard() : new HeuristicBot();
    List<double[]> sc2 = new ArrayList<>(); double mine = Double.NaN, best = -1e9; Piece bestT = null;
    for (Board.Hex h : opts) { double v = bot.battleScore(g, atk, h, List.of(atk.id)); if (Double.isNaN(v)) v = -99; sc2.add(new double[] { v }); if (h.equals(tgt.hex)) mine = v; if (v > best) { best = v; bestT = g.unitAt(h); } }
    int rank = 1; for (double[] x : sc2) if (x[0] > mine + 1e-9) rank++;
    if (opts.size() > 1) {
      caseNo++; int k = 0;
      for (Board.Hex h : opts) {
        Piece t = g.unitAt(h); if (t == null) { k++; continue; }
        boolean melee = Board.distance(atk.hex, h) == 1; int dc = Combat.diceVs(g, atk, atk.hex, h, melee, true);
        double hp = HeuristicBot.hitP(atk, t, melee), pKill = 0;
        for (int j = t.blocks; j <= dc; j++) pKill += HeuristicBot.binom(dc, j) * Math.pow(hp, j) * Math.pow(1 - hp, dc - j);
        int back = melee ? Combat.diceVs(g, t, h, atk.hex, true, true) : 0;
        OPTS.add(String.join(",", String.valueOf(caseNo), String.valueOf(file.hashCode()), h.equals(tgt.hex) ? "1" : "0",
            String.format(Locale.ROOT, "%.3f", dc * hp), t.arm() == Types.Arm.ARTILLERY ? "1" : "0", t.arm() == Types.Arm.CAVALRY ? "1" : "0", t.arm() == Types.Arm.INFANTRY ? "1" : "0",
            String.valueOf(t.blocks), String.format(Locale.ROOT, "%.3f", pKill), String.valueOf(HeuristicBot.support(g, t.side, h, t)), String.valueOf(HeuristicBot.flagsIgnored(g, t)),
            melee ? "1" : "0", String.valueOf(back), String.valueOf(atk.moved > 0 ? 1 : 0), atk.arm() == Types.Arm.ARTILLERY ? "1" : "0", atk.arm() == Types.Arm.CAVALRY ? "1" : "0",
            String.valueOf(Board.distance(atk.hex, h)), String.format(Locale.ROOT, "%.3f", sc2.get(k)[0])));
        k++;
      }
    }
    String kind = arm(atk) + ">" + arm(tgt) + (Board.distance(atk.hex, tgt.hex) == 1 ? " melee" : " fire");
    Tally k = byKind.computeIfAbsent(kind, z -> new Tally());
    for (Tally t : new Tally[] { all, k }) {
      t.n++; if (opts.size() == 1) { t.single++; continue; }
      if (rank == 1) t.top++; if (rank <= 2) t.top2++; t.rankSum += rank; t.optSum += opts.size();
    }
    Piece bt = bestT;
    rows.add(String.join(",", file.hashCode() + "", sc.code, kind, String.valueOf(opts.size()), String.valueOf(rank),
        bt == null ? "-" : arm(bt), String.valueOf(tgt.blocks), bt == null ? "-" : String.valueOf(bt.blocks),
        String.valueOf(HeuristicBot.support(g, tgt.side, tgt.hex, tgt)), bt == null ? "-" : String.valueOf(HeuristicBot.support(g, bt.side, bt.hex, bt)),
        String.valueOf(Board.distance(atk.hex, tgt.hex)), bt == null ? "-" : String.valueOf(Board.distance(atk.hex, bt.hex)),
        String.format(Locale.ROOT, "%.2f", mine), String.format(Locale.ROOT, "%.2f", best)));
  }

  static String arm(Piece p) { return p.arm() == Types.Arm.ARTILLERY ? "ART" : p.arm() == Types.Arm.CAVALRY ? "CAV" : "INF"; }

  /**
   * The built-in scenario whose set-up the log's opening position matches (for logs that do not name their scenario): at
   * least 90% of the scenario's units stand on a hex with a log piece of their kind; of those, the one matching the most
   * units (so a smaller scenario that the set-up happens to contain loses). Null when none does.
   */
  static String identify(Path v, Map<String, String> texts) {
    try {
      List<String> fl = SavedGame.flat(SavedGame.text(Files.readAllBytes(v)));
      List<String> setup = new ArrayList<>(); for (String e : fl) if (!e.startsWith("LOG")) setup.add(e);
      Map<String, List<String>> atHex = new HashMap<>(); int logUnits = 0;
      for (LegacyPiece p : LegacyPiece.all(setup)) {
        if (!"Main Map".equals(p.map) || p.name == null || p.name.matches("(?i).*(marker|banner|attacker|target|order|card|leader|medal|turn).*")) continue;
        int[] h = GRID.hex(p.x, p.y); if (h[0] < 1 || h[1] < 1 || h[1] > 9 || h[0] > 13) continue;
        atHex.computeIfAbsent(h[0] + "," + h[1], k -> new ArrayList<>()).add(p.name); logUnits++;
      }
      if (logUnits < 10) return null;
      String best = null; int bestHit = 0;
      for (Map.Entry<String, String> t : texts.entrySet()) {
        Game g0; try { g0 = new Game(Scenario.parse(t.getValue()), new Random(1)); g0.start(new LinkedHashSet<>()); } catch (RuntimeException e) { continue; }
        int units = 0, hit = 0;
        for (Piece p : g0.pieces()) {
          if (p.gone || p.hex == null || p.type == null) continue; units++;
          List<String> c = atHex.get(p.hex.c + "," + p.hex.r); if (c == null) continue;
          String word = stem(p.type.name);
          for (String n : c) if (n.toLowerCase(Locale.ROOT).contains(word)) { hit++; break; }
        }
        if (units == 0 || hit < units * 0.9) continue;
        if (hit > bestHit) { bestHit = hit; best = t.getKey(); }
      }
      return best;
    } catch (Exception e) { return null; }
  }

  /** The word that names a unit type in the old modules' piece names: the last word, lower case, without a plural s ("Cossacks" for "Russian Light Cossack Cavalry", "Grenzers" for "Austrian Grenzer Light Infantry"). */
  static String stem(String typeName) { String w = typeName.substring(typeName.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT); return w.endsWith("s") && w.length() > 4 ? w.substring(0, w.length() - 1) : w; }

  static String norm(String code) {
    String c = code.replace(" ", ""); Matcher m = Pattern.compile("^([A-Z]{1,2})(\\d{3})").matcher(c); if (m.find()) return m.group(1) + m.group(2);
    m = Pattern.compile("^(\\d{3})").matcher(c);
    if (m.find()) { char d = m.group(1).charAt(0); String p = d == '0' ? "B" : d == '1' ? "S" : d == '2' ? "R" : d == '3' ? "A" : d == '4' ? "P" : d == '5' ? "M" : "?"; return p + m.group(1); }
    return c;
  }
}
