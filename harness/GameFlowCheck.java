// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.LogNames;
import ccue.vassal.ChatLog;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.results.*;
import ccue.results.MatchScore;
import ccue.ui.EndDialog;
import ccue.results.MatchScore.Figures;
import ccue.results.MatchScore.Tie;
import ccnue.ui.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.text.html.*;

/**
 * The game flow of 11 Nov 2026, headless: a game played to its end (the computer player on both sides), its score and
 * figures; the return game of a Match (the START option carrying game 1's figures) played to its end and the Match
 * decided, with each tie-break; the chat indexed and saved; the log names; the battle log and battle report; and the
 * victory wording for a coalition. With an output folder, it also draws the game-over and Match-over windows over the
 * finished battlefield and the indexed chat at 1440x875.
 *
 * Run after tools/dev_build.sh, from the repo root (art/ in place for the pictures):
 *   javac -cp "build/mod:$V/*" -d /tmp/gfc harness/GameFlowCheck.java
 *   xvfb-run -a java -cp "/tmp/gfc:build/mod:$V/*" ccnue.vassal.GameFlowCheck [shots dir]
 */
public class GameFlowCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }

  public static void main(String[] a) {
    try { run(a); } catch (Throwable t) { t.printStackTrace(); System.out.println("FAILED: " + t); System.exit(2); }
  }
  static void run(String[] a) throws Exception {
    String shots = a.length > 0 ? a[0] : null;
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MB02")) text = t;
    Scenario sc = Scenario.parse(text);

    // ---- game 1, played to its end
    Game g1 = play(sc, Collections.emptySet(), 11);
    check(g1.phase() == Game.Phase.OVER, "game 1 ends (" + g1.historySize() + " actions, winner " + g1.winner() + ")");
    Figures f1 = GameFigures.of(g1);
    check(f1.banners[0] == g1.banners(Side.TOP) && f1.banners[1] == g1.banners(Side.BOTTOM), "figures: banners " + f1.banners[0] + "-" + f1.banners[1]);
    check(f1.winner == (g1.winner() == Side.TOP ? 0 : 1), "figures: the winner");
    check(f1.banners[f1.winner] >= g1.bannersNeeded() || !"banners".equals(f1.reason), "figures: the winner has the banners (" + f1.reason + ")");
    check(f1.blocksLost[0] > 0 && f1.blocksLost[1] > 0, "figures: blocks lost " + f1.blocksLost[0] + "/" + f1.blocksLost[1]);
    check(f1.expected[0] > 0 && f1.expected[1] > 0, "figures: luck " + f1.hits[0] + "/" + r2(f1.expected[0]) + ", " + f1.hits[1] + "/" + r2(f1.expected[1]));
    check(f1.objective[0] >= 0 && f1.leaders[0] >= 0, "figures: objective " + f1.objective[0] + "/" + f1.objective[1] + ", leaders+guard " + f1.leaders[0] + "/" + f1.leaders[1]);
    // blocks lost equal the blocks on the board at the start less the blocks now (nothing enters or leaves in MB02)
    Game s1 = Game.replay(sc, g1.encodedHistory().subList(0, 1));
    check(f1.blocksLost[0] == blocks(s1, Side.TOP) - blocks(g1, Side.TOP) && f1.blocksLost[1] == blocks(s1, Side.BOTTOM) - blocks(g1, Side.BOTTOM), "figures: blocks lost = start - end");

    // ---- the index: every action has one; the battle log carries it
    check("t0.1.0".equals(g1.stepIndex(0)), "index of START: " + g1.stepIndex(0));
    String last = g1.positionIndex();
    check(last != null && last.matches("t\\d+\\.\\d\\.\\d+") && last.endsWith("." + (g1.historySize() - 1)), "position index " + last);
    String bl = BattleReport.logText(g1);
    // the index at each line's end (Mark, 11 Nov 2026: "best as suffix"): "...  [t3.2.57]"
    check(bl.lines().allMatch(l -> l.matches(".*\\S  \\[t\\d+\\.\\d\\.(\\d+|-)\\]")), "battle log: every line indexed at its end (" + bl.lines().count() + " lines)");
    check(bl.contains("  [" + last + "]"), "battle log: the last action's index " + last);
    Game rp = Game.replay(sc, g1.encodedHistory());
    check(rp.positionIndex().equals(last) && BattleReport.logText(rp).equals(bl), "index the same after a replay");
    // and each action's index in the replayed log is the one it had (no line's suffix moved)
    { String[] la = bl.split("\\R"), lb = BattleReport.logText(rp).split("\\R"); boolean same = la.length == lb.length;
      for (int i = 0; same && i < la.length; i++) same = la[i].substring(la[i].lastIndexOf("  [")).equals(lb[i].substring(lb[i].lastIndexOf("  ["))); check(same, "replay: every line keeps its index suffix"); }

    // ---- game 2 of a Match: the START option carries game 1's figures; the engine ignores it
    String opt = MatchScore.option("abc", 2, f1);
    check(!opt.contains("|") && !opt.contains("~"), "Match option is wire-safe: " + opt);
    Game g2 = play(sc, Collections.singleton(opt), 12);
    Object[] mt = MatchScore.parse(g2.options());
    check(mt != null && "abc".equals(mt[0]) && (Integer) mt[1] == 2 && ((Figures) mt[2]).encode().equals(f1.encode()), "Match option read back from game 2");
    Game g2r = Game.replay(sc, g2.encodedHistory());
    check(g2r.phase() == g2.phase() && g2r.winner() == g2.winner() && MatchScore.parse(g2r.options()) != null, "game 2 replays with its Match option");
    check(g2.phase() == Game.Phase.OVER, "game 2 ends (winner " + g2.winner() + ")");
    Figures f2 = GameFigures.of(g2);
    MatchScore.Result res = MatchScore.decide(f1, f2, EnumSet.allOf(Tie.class));
    check(res.banners[0] == f1.banners[0] + f2.banners[1] && res.banners[1] == f1.banners[1] + f2.banners[0], "Match banners: player A " + res.banners[0] + ", player B " + res.banners[1]);
    check(res.banners[0] == res.banners[1] ? res.decidedBy != null || res.winner < 0 : res.winner == (res.banners[0] > res.banners[1] ? 0 : 1) && res.decidedBy == null, "Match winner " + res.winner + (res.decidedBy == null ? " on banners" : " by " + res.decidedBy));

    // ---- the game-over table follows the Match window's order (Mark, 11 Nov 2026): banners, then blocks, luck, objective, Leaders
    { List<String> labels = new ArrayList<>(); for (ccue.ui.EndDialog.Row r : GameFlow.scoreRows(f1, 10, true)) labels.add(r.label);
      check(labels.equals(Arrays.asList(ccnue.ui.I18n.t("ui.flow.row.banners", 10), ccnue.ui.I18n.t("ui.flow.row.blocks"), ccnue.ui.I18n.t("ui.flow.row.luck"), ccnue.ui.I18n.t("ui.flow.row.objective"), ccnue.ui.I18n.t("ui.flow.row.leaders"))), "game-over rows in the Match order: " + labels); }

    // ---- the tie-breaks, one by one (made-up figures: level on banners)
    Figures x = fig(5, 5, 1, 1, 2, 2, 20, 20, 30, 30, 30, 30), y = fig(5, 5, 1, 1, 2, 2, 20, 20, 30, 30, 30, 30);
    check(MatchScore.decide(x, y, EnumSet.allOf(Tie.class)).winner == -1, "tie: all level, a draw");
    Figures lx = fig(5, 5, 1, 1, 2, 2, 20, 20, 25, 33, 30, 30);   // player A 25+33=58/60, B 33+... see below
    Figures ly = fig(5, 5, 1, 1, 2, 2, 20, 20, 36, 26, 30, 30);   // A (side 1 in game 2) 26 -> A 51/60 = 85%, B 69/60 = 115%
    MatchScore.Result lr = MatchScore.decide(lx, ly, EnumSet.allOf(Tie.class));
    check(lr.decidedBy == Tie.LUCK && lr.winner == 0, "tie 2: the worse luck wins (" + Math.round(100 * lr.luck(0)) + "% against " + Math.round(100 * lr.luck(1)) + "%)");
    Figures sx = fig(5, 5, 1, 1, 2, 2, 20, 20, 29, 31, 30, 30), sy = fig(5, 5, 1, 1, 2, 2, 20, 20, 31, 29, 30, 30);   // 97% vs 103%: within 10 points
    check(MatchScore.decide(sx, sy, EnumSet.of(Tie.LUCK)).winner == -1, "tie 2: a gap of 10 points or less does not decide");
    Figures ox = fig(5, 5, 2, 1, 2, 2, 20, 20, 30, 30, 30, 30);
    MatchScore.Result orr = MatchScore.decide(ox, y, EnumSet.allOf(Tie.class));
    check(orr.decidedBy == Tie.OBJECTIVES && orr.winner == 0, "tie 3: more objective banners win");
    check(MatchScore.decide(lx, ly, EnumSet.of(Tie.OBJECTIVES, Tie.LEADERS, Tie.BLOCKS)).decidedBy != Tie.LUCK, "tie 2 switched off: not used");
    Figures hx = fig(5, 5, 1, 1, 3, 2, 20, 20, 30, 30, 30, 30);   // player A lost 3 (Old Guard twice), B 2
    MatchScore.Result hr = MatchScore.decide(hx, y, EnumSet.allOf(Tie.class));
    check(hr.decidedBy == Tie.LEADERS && hr.winner == 1, "tie 4: fewer Leaders and Guard lost wins");
    // the Guard counted with the Leaders, or not: its own choice (Mark, 19 Dec 2026)
    Figures gx = fig(5, 5, 1, 1, 3, 2, 20, 20, 30, 30, 30, 30); gx.guard[0] = 2;   // over both games A lost 3 Leaders and the Old Guard (2), B 4 Leaders
    MatchScore.Result gw = MatchScore.decide(gx, y, EnumSet.allOf(Tie.class), true), gn = MatchScore.decide(gx, y, EnumSet.allOf(Tie.class), false);
    check(gw.decidedBy == Tie.LEADERS && gw.winner == 1, "tie 4 with the Guard: A lost 5, B 4: B wins");
    check(gn.decidedBy == Tie.LEADERS && gn.winner == 0 && gn.lost(0) == 3 && gn.lost(1) == 4, "tie 4 without the Guard: A lost 3 Leaders, B 4: A wins");
    { Figures e = Figures.decode(gx.encode()); check(e.guard[0] == 2 && e.leaders[0] == 3, "the Guard's figure is kept in a Match's record"); }
    { String old14 = gx.encode().replaceFirst(",\\d+,\\d+$", ""); Figures e = Figures.decode(old14);
      check(e.guard[0] == 0 && e.leaders[0] == 3 && MatchScore.decide(e, y, EnumSet.allOf(Tie.class), false).winner == 1, "a game 1 recorded before the Guard's choice: Leaders and Guard as before"); }
    Figures bx = fig(5, 5, 1, 1, 2, 2, 18, 20, 30, 30, 30, 30);
    MatchScore.Result br = MatchScore.decide(bx, y, EnumSet.allOf(Tie.class));
    check(br.decidedBy == Tie.BLOCKS && br.winner == 0, "tie 1: fewer blocks lost wins");
    check(MatchScore.decide(bx, y, EnumSet.noneOf(Tie.class)).winner == -1, "no tie-breaks: a level Match is drawn");
    Figures w = fig(6, 5, 0, 3, 9, 0, 40, 10, 10, 50, 30, 30);
    check(MatchScore.decide(w, y, EnumSet.allOf(Tie.class)).winner == 0 && MatchScore.decide(w, y, EnumSet.allOf(Tie.class)).decidedBy == null, "banners decide before any tie-break");
    // the accepted defaults (Mark, 30 Dec 2026): total banners, then blocks lost; every tie-break named as one
    for (ccnue.ui.ViewOptions.Opt o : ccnue.ui.ViewOptions.MATCH_TIES) {
      check(o.def == (o == ccnue.ui.ViewOptions.Opt.MATCH_BY_BLOCKS), "default of " + o + ": " + o.def);
      if (o != ccnue.ui.ViewOptions.Opt.MATCH_BY_GUARD) check(o.text().equals(o.label) && o.text().startsWith("Match tie-break "), "label: " + o.text());
    }
    for (Tie t : Tie.values()) check(GameFlow.opt(t).def == t.standard() && GameFlow.before(GameFlow.opt(t)), "never set: " + t + " on in a Match begun before");
    check(GameFlow.before(ccnue.ui.ViewOptions.Opt.MATCH_BY_GUARD), "never set: the Guard counted in a Match begun before");
    check(Figures.decode(f2.encode()).encode().equals(f2.encode()), "figures encode and decode");

    // ---- Old Guard twice; Leaders count; exited units not lost
    Game og = null;
    for (String t : Scenario.builtIn()) {
      if (!t.contains("OG")) continue;
      Game q = new Game(Scenario.parse(t), new Random(1)); q.start();
      for (Piece p : q.pieces()) if (p.type != null && "OG".equals(p.type.code) && p.hex != null) og = q;
      if (og != null) break;
    }
    if (og != null) {
      Side s = null; Piece oldGuard = null, leader = null;
      for (Piece p : og.pieces()) if (p.type != null && "OG".equals(p.type.code) && p.hex != null) { oldGuard = p; s = p.side; break; }
      if (oldGuard != null) {
        for (Piece p : og.pieces()) if (p.side == s && p.isLeader() && p.hex != null) { leader = p; break; }
        int before = GameFigures.leadersAndGuardLost(og, s);
        oldGuard.gone = true; if (leader != null) leader.gone = true;
        check(GameFigures.leadersAndGuardLost(og, s) == before + 2 + (leader == null ? 0 : 1), "Old Guard counts twice, a Leader once (" + og.scenario.code + ")");
        check(GameFigures.guardLost(og, s) >= 2 && GameFigures.leadersAndGuardLost(og, s) - GameFigures.guardLost(og, s) >= (leader == null ? 0 : 1), "the Guard's part: the Old Guard twice, Leaders apart");
        oldGuard.exited = true;
        check(GameFigures.leadersAndGuardLost(og, s) == before + (leader == null ? 0 : 1), "a unit that left the battlefield is not lost");
      } else check(false, "no Old Guard on the battlefield in " + og.scenario.code);
    }

    // ---- the victory wording: a coalition named after one of its nations is called a side
    Game co = null; Side coSide = null;
    for (String t : Scenario.builtIn()) {
      Scenario q = Scenario.parse(t); Game c = new Game(q, new Random(1));
      for (Side s : Side.values()) if (Text.coalitionNamedForNation(c, s)) { co = c; coSide = s; break; }
      if (co != null) break;
    }
    if (co != null) {
      String won = Text.EN.render(co, new ccue.engine.Msg("prompt.wins", coSide));
      // every winner is "The ... side wins" since #249 (prompt.wins); a coalition by its own side name
      check(won.equals("The " + co.sideName(coSide) + " side wins"), "coalition: \"" + won + "\" (" + co.scenario.code + ")");
      Side other = coSide.other();
      String plain = Text.EN.render(co, new ccue.engine.Msg("prompt.wins", other));
      check(plain.startsWith("The ") && plain.endsWith(" side wins"), "single nation: \"" + plain + "\"");
    } else check(false, "no coalition side named for a nation found");

    // ---- the battle report
    String md = BattleReport.markdown(g1, new String[] { "Mark", "AI" }, "test", "x.jpg", LocalDate.of(2026, 11, 11));
    check(md.startsWith("# ") && md.contains("## Result") && md.contains("## Turn by turn") && md.contains("| Victory Banners |") && md.contains("(Mark)") && md.contains("`[t"), "battle report (" + md.length() + " chars)");

    // ---- log names
    check(LogNames.name("CCN", "MB02", "Mark B", "AI", LocalDate.of(2026, 11, 11), 3).equals("CCNMB02-MarkBVsAI-26111103"), "log name " + LogNames.name("CCN", "MB02", "Mark B", "AI", LocalDate.of(2026, 11, 11), 3));
    Path tmp = Files.createTempDirectory("gfc");
    Files.createDirectories(tmp.resolve("Game 004")); Files.createFile(tmp.resolve("Game 007.vlog")); Files.createDirectories(tmp.resolve("CCNMB02-MarkVsAI-2611100")); Files.createFile(tmp.resolve("Game 009 chat.txt"));
    check(LogNames.next(tmp.toFile()) == 8, "next number after Game 004/, Game 007.vlog: " + LogNames.next(tmp.toFile()));
    Files.createDirectories(tmp.resolve("CCNMB02-MarkVsAI-26111112"));
    check(LogNames.next(tmp.toFile()) == 13, "next number after a new name ...-26111112: " + LogNames.next(tmp.toFile()));
    // NN: the games with the same scenario, players and day (Q133)
    Path sd = Files.createTempDirectory("gfcnn");
    Files.createDirectories(sd.resolve("CCNB003-MarkVsAI-26111203")); Files.createDirectories(sd.resolve("CCNB003-MarkVsMark-26111205")); Files.createDirectories(sd.resolve("CCNB003-MarkVsAI-26111109"));
    String st = LogNames.stem("CCN", "B003", "Mark", "AI", LocalDate.of(2026, 11, 12));
    check(st.equals("CCNB003-MarkVsAI-261112") && LogNames.nextFor(sd.toFile(), st) == 4 && LogNames.nextFor(sd.toFile(), LogNames.stem("CCN", "B003", "Mark", "AI", LocalDate.of(2026, 11, 13))) == 1, "NN for the same scenario, players and day: " + LogNames.nextFor(sd.toFile(), st));
    check(LogNames.number("Game 002", true) == 2 && LogNames.number("Game 002.vlog", false) == 2 && LogNames.number("Game 002.vlog", true) == 0, "old names read");
    check(LogNames.beside(new File("/x/CCNMB02-AVsB-26111101.vlog"), " chat.txt").getName().equals("CCNMB02-AVsB-26111101 chat.txt"), "companion files by base name");

    // ---- the chat: indexed when sent, saved with the index at the end
    check(ChatLog.indexed("the hill?", "t3.2.57").equals("the hill?  [t3.2.57]"), "chat line indexed at its end");
    check(ChatLog.indexed("/roll 2d6", "t3.2.57").equals("/roll 2d6") && ChatLog.indexed("t1.1.4 noted", "t3.2.57").equals("t1.1.4 noted") && ChatLog.indexed("noted  [t1.1.4]", "t3.2.57").equals("noted  [t1.1.4]"), "console and indexed lines left alone");
    check(ChatLog.normalise("<Mark B> - the hill?  [t3.2.57]", "t4.1.60").equals("<Mark B> - the hill?  [t3.2.57]"), "saved: the sender's index at the end");
    check(ChatLog.normalise("<Mark B> - t3.2.57 the hill?", "t4.1.60").equals("<Mark B> - the hill?  [t3.2.57]"), "saved: an older client's index moved to the end");
    check(ChatLog.normalise("- CCNue: last step undone.", "t4.1.60").equals("- CCNue: last step undone.  [t4.1.60]"), "saved: the module's line takes the position now");
    Path chat = tmp.resolve("CCNMB02-MarkVsAI-26111112").resolve("CCNMB02-MarkVsAI-26111112 chat.txt");
    JTextPane[] pane = new JTextPane[1];
    SwingUtilities.invokeAndWait(() -> {
      JPanel c = new JPanel(); pane[0] = new JTextPane(); pane[0].setContentType("text/html");
      HTMLEditorKit kit = (HTMLEditorKit) pane[0].getEditorKit(); HTMLDocument doc = (HTMLDocument) pane[0].getDocument();
      try { for (int i = 0; i < 30; i++) kit.insertHTML(doc, doc.getLength(), "<br>", 0, 0, null); } catch (Exception e) { throw new RuntimeException(e); }
      c.add(new JScrollPane(pane[0])); c.add(new JTextField(30));
      ChatLog.position = () -> last;
      ChatLog.install(c);
      ChatLog.saveTo(chat);
    });
    String[] lines = { "<div class=\"mychat\">&lt;Mark B&gt; - " + ChatLog.indexed("is that hill an objective?", last) + "</div>", "<div class=\"sys\">- CCNue: last step undone.</div>",
        "<div class=\"other\">&lt;Opponent&gt; - " + ChatLog.indexed("yes: the gold outline", last) + "</div>" };
    for (String l : lines) SwingUtilities.invokeAndWait(() -> { try { HTMLEditorKit kit = (HTMLEditorKit) pane[0].getEditorKit(); kit.insertHTML((HTMLDocument) pane[0].getDocument(), pane[0].getDocument().getLength(), "\n" + l, 0, 0, null); } catch (Exception e) { throw new RuntimeException(e); } });
    SwingUtilities.invokeAndWait(() -> { });   // the scan runs after the inserts
    SwingUtilities.invokeAndWait(() -> { });
    List<String> saved = Files.exists(chat) ? Files.readAllLines(chat) : new ArrayList<>();
    check(saved.size() == 3 && saved.get(0).equals("<Mark B> - is that hill an objective?  [" + last + "]") && saved.get(1).equals("- CCNue: last step undone.  [" + last + "]") && saved.get(2).equals("<Opponent> - yes: the gold outline  [" + last + "]"), "chat saved beside the log: " + saved);
    ChatLog.saveTo(null);

    if (shots != null) {   // drawn on the event thread (Swing text layout is not safe off it)
      Exception[] err = new Exception[1];
      SwingUtilities.invokeAndWait(() -> { try { shots(shots, g1, g2, f1, f2, pane[0]); } catch (Exception e) { err[0] = e; } });
      if (err[0] != null) { err[0].printStackTrace(); check(false, "pictures: " + err[0]); }
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static int blocks(Game g, Side s) { int n = 0; for (Piece p : g.pieces()) if (p.side == s && !p.isLeader() && !p.gone && p.hex != null) n += p.blocks; return n; }
  static String r2(double v) { return String.valueOf(Math.round(v * 100) / 100.0); }
  /** Figures: banners A,B; objective; leaders; blocks lost; hits; expected (sides 0 and 1). */
  static Figures fig(int b0, int b1, int o0, int o1, int l0, int l1, int k0, int k1, double h0, double h1, double e0, double e1) {
    Figures f = new Figures(); f.banners[0] = b0; f.banners[1] = b1; f.objective[0] = o0; f.objective[1] = o1; f.leaders[0] = l0; f.leaders[1] = l1;
    f.blocksLost[0] = k0; f.blocksLost[1] = k1; f.hits[0] = h0; f.hits[1] = h1; f.expected[0] = e0; f.expected[1] = e1; return f;
  }
  /** The computer player on both sides until the game ends. */
  static Game play(Scenario sc, Set<String> options, long seed) {
    Game g = new Game(sc, new Random(seed)); g.start(options);
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed);
    for (int i = 0; i < 8000 && g.phase() != Game.Phase.OVER; i++) {
      try { g.apply(bot.choose(g, r)); } catch (RuntimeException e) { RandomPlayer.step(g, r); }
    }
    return g;
  }

  // ---------------------------------------------------------------- pictures at 1440x875
  static void shots(String dir, Game g1, Game g2, Figures f1, Figures f2, JTextPane chatPane) throws Exception {
    new File(dir).mkdirs();
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    GameFlow flow = new GameFlow(null);
    shot(g1, flow.overModel(g1, new String[] { "Mark", "OrangeBot" }), dir + "/flow1111_gameover.png", null);
    shot(g2, flow.matchModel(g2, f1, f2, "Mark", "OrangeBot"), dir + "/flow1111_matchover.png", null);
    shot(g1, null, dir + "/flow1111_chat.png", chatPane);
    // the game-over window of game 2 (with its Match result button)
    shot(g2, flow.overModel(g2, new String[] { "OrangeBot", "Mark" }), dir + "/flow1111_gameover_match2.png", null);
  }
  /** The finished battlefield at 1440x875 (the chat strip below it when given), with the window over it. */
  static void shot(Game g, EndDialog.Model m, String file, JTextPane chat) throws Exception {
    int W = 1440, H = 875, chatH = chat == null ? 0 : 150;
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g);
    GamePanel p = new GamePanel(s);
    Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
    Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(p, -1);
    p.refresh();
    p.setSize(W, H - chatH); lay(p); lay(p);
    Field lf = GamePanel.class.getDeclaredField("log"); lf.setAccessible(true);   // the battle log at its end, as in play
    JTextPane bl = (JTextPane) lf.get(p);
    if (bl.getParent() instanceof JViewport) { JViewport v = (JViewport) bl.getParent(); v.setViewPosition(new Point(0, Math.max(0, bl.getPreferredSize().height - v.getHeight()))); }
    BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics();
    p.printAll(gr);
    if (chat != null) {   // VASSAL's chat strip under the game, as in the module
      JScrollPane sp = new JScrollPane(chat); sp.setSize(W, chatH); lay(sp);
      chat.setSize(W - 20, chat.getPreferredSize().height);
      JViewport vp = sp.getViewport(); vp.setViewPosition(new Point(0, Math.max(0, chat.getPreferredSize().height - chatH + 4)));
      lay(sp);
      Graphics2D cg = (Graphics2D) gr.create(0, H - chatH, W, chatH); sp.printAll(cg); cg.dispose();
    }
    if (m != null) {
      BufferedImage d = EndDialog.render(m, 600);
      int x = (W - d.getWidth()) / 2, y = (H - d.getHeight()) / 2;
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRect(0, 0, W, H);
      gr.setColor(new Color(0, 0, 0, 120)); gr.fillRect(x + 6, y + 6, d.getWidth(), d.getHeight());
      gr.setColor(new Color(0x3a3a3a)); gr.fillRect(x - 1, y - 25, d.getWidth() + 2, 26);   // a title bar
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 13)); gr.drawString(m.title(), x + 10, y - 8);
      gr.drawImage(d, x, y, null);
    }
    gr.dispose();
    ImageIO.write(im, "png", new File(file));
    System.out.println("wrote " + file);
  }
  static void lay(Component c) { c.doLayout(); if (c instanceof Container) for (Component x : ((Container) c).getComponents()) lay(x); }
}
