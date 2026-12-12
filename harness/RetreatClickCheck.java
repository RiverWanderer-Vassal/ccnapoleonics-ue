// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Action;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Point-and-click retreats (Mark, 1 Dec 2026: "the possible destinations (including stay put or stopping on a lone
 * leader) should be highlighted for a point and click retreat decision"). At every flags question of a few recorded and
 * random games: the hexes lit are the ones the engine's own answers reach, and a click on each makes that retreat.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SectionOnCardCheck.java harness/RetreatClickCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.RetreatClickCheck [games]
 */
public final class RetreatClickCheck {
  static int fails, checks, asked, clicked;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) throws Exception {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 6;
    SwingUtilities.invokeAndWait(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    List<String> hist = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/EPIC15-Friedland-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario fr = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC15")) fr = Scenario.parse(t);
    run(fr, hist, "Friedland"); forced(fr, hist, "Friedland");
    for (String f : new String[] { "B001-Bernabot-26120101", "B002-Rolica2-26111201", "M518-Hougoumont-26112301", "MD15-Paul-26113001", "R207-Eylau-26111101" }) {
      List<String> hh = new ArrayList<>(); String code = f.substring(0, f.indexOf('-'));
      for (String l : Files.readAllLines(Paths.get("harness/fixtures/" + f + ".hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hh.add(l);
      Scenario s0 = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) s0 = Scenario.parse(t);
      if (s0 == null) { System.out.println("no scenario " + code); continue; }
      try { run(s0, hh, f); forced(s0, hh, f); } catch (RuntimeException ex) { System.out.println(f + ": " + ex); }
    }
    List<Scenario> all = new ArrayList<>(); for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (!s.code.startsWith("EPIC") && !s.code.startsWith("GB")) all.add(s); }
    Random r = new Random(11);
    for (int i = 0; i < games; i++) {
      Scenario s = all.get(r.nextInt(all.size()));
      Game g = Game.replay(s, Collections.<String>emptyList(), new Random(i));
      Random rr = new Random(100 + i);
      for (int n = 0; n < 900 && g.decision() != null && g.decision().kind != Kind.GAME_OVER; n++) { try { RandomPlayer.step(g, rr); } catch (RuntimeException e) { break; } }
      run(s, g.encodedHistory(), s.code + " seed " + i);
    }
    System.out.println("flags questions " + asked + ", lit hexes clicked " + clicked);
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  /** A retreat with one way open is announced (core standard): the prompt says so under NO CHOICE, the unit waits. */
  static void forced(Scenario sc, List<String> hist, String name) throws Exception {
    Game walk = Game.replay(sc, Collections.<String>emptyList()); int found = 0;
    for (int i = 0; i < hist.size() && found < 2; i++) {
      int before = walk.logMsgs().size();
      walk.applyRecorded(Action.decode(hist.get(i)));
      boolean f = false; for (int k = before; k < walk.logMsgs().size(); k++) if (walk.logMsgs().get(k).key.equals("log.retreatOnlyWay")) f = true;
      if (!f) continue;
      found++;
      final int step = i;
      Game x = Game.replay(sc, hist.subList(0, step));
      SectionOnCardCheck.Panelled[] pp = { null }; SwingUtilities.invokeAndWait(() -> pp[0] = new SectionOnCardCheck.Panelled(x));
      String[] got = new String[3];
      SwingUtilities.invokeAndWait(() -> { x.applyRecorded(Action.decode(hist.get(step))); pp[0].s.panel.refresh(); got[0] = pp[0].s.panel.board.forcedNoticeText(); got[1] = pp[0].s.panel.promptTag.getText(); got[2] = pp[0].s.panel.promptText.getText(); });
      System.out.println(name + " step " + step + ": notice " + got[0] + " | tag " + got[1] + " | " + got[2]);
      check(got[0] != null && got[2] != null && got[2].contains(got[0]), name + " step " + step + ": forced retreat announced");
      long[] wait = { 0 }; SwingUtilities.invokeAndWait(() -> { Object[] fn = pp[0].s.panel.board.forcedNotice; wait[0] = fn == null ? 0 : (Long) fn[4] - Clock.now(); });
      check(wait[0] >= BoardCanvas.FORCED_MS - 100, name + " step " + step + ": shown for at least " + BoardCanvas.FORCED_MS + " ms (" + wait[0] + ")");
      Thread.sleep(Math.max(0, wait[0]) + 400);
      SwingUtilities.invokeAndWait(() -> got[0] = pp[0].s.panel.board.forcedNoticeText());
      check(got[0] == null, name + " step " + step + ": the notice ends");
    }
    if (found == 0) System.out.println(name + ": no forced retreat");
  }
  static void run(Scenario sc, List<String> hist, String name) throws Exception {
    Game walk = Game.replay(sc, Collections.<String>emptyList());
    List<Integer> at = new ArrayList<>();
    for (int i = 0; i < hist.size(); i++) {
      Decision d = walk.decision();
      if (d != null && d.kind == Kind.IGNORE_FLAGS && !d.options.contains("SQUARE") && d.max > 0) at.add(i);
      walk.applyRecorded(Action.decode(hist.get(i)));
    }
    for (int step : at.subList(0, Math.min(at.size(), 6))) {
      asked++;
      Game x0 = Game.replay(sc, hist.subList(0, step));
      Map<Hex, Object[]> ends = ends(x0);
      if (ends == null) { check(false, name + " step " + step + ": the hexes never came"); continue; }
      Decision d = x0.decision(); int unit = d.pieces.get(0); Hex from = x0.piece(unit).hex;
      StringBuilder sb = new StringBuilder();
      for (Map.Entry<Hex, Object[]> e : ends.entrySet()) sb.append(e.getKey()).append("=").append(e.getValue()[0]).append(Boolean.TRUE.equals(e.getValue()[2]) ? "S" : "").append(Boolean.TRUE.equals(e.getValue()[3]) ? "L" : "").append(" ");
      System.out.println(name + " step " + step + ": " + I18n.piece(x0, x0.piece(unit)) + " at " + from + ", flags max " + d.max + " " + d.options + ": " + sb);
      // every engine answer that ends somewhere else appears among the hexes
      for (int k = 0; k <= d.max; k++) {
        Game t; try { t = x0.tryOn(Collections.singletonList(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)))); } catch (RuntimeException ex) { continue; }
        Decision n = t.decision(); Piece q = t.piece(unit);
        if (q.gone || q.hex == null) continue;
        if (n != null && n.kind == Kind.RETREAT && n.pieces.contains(unit)) { for (Hex h : n.hexes) check(ends.containsKey(h), name + " step " + step + ": ignoring " + k + " can end at " + h + ", lit"); }
        else if (n == null || n.kind != Kind.IGNORE_FLAGS || !n.pieces.contains(unit)) check(ends.containsKey(q.hex), name + " step " + step + ": ignoring " + k + " ends at " + q.hex + ", lit");
      }
      // a click on each lit hex makes that retreat
      for (Map.Entry<Hex, Object[]> e : ends.entrySet()) {
        Game x = Game.replay(sc, hist.subList(0, step));
        SectionOnCardCheck.Panelled[] pp = { null }; SwingUtilities.invokeAndWait(() -> pp[0] = new SectionOnCardCheck.Panelled(x)); SectionOnCardCheck.Panelled p = pp[0];
        Map<Hex, Object[]> m = ends(p);
        SwingUtilities.invokeAndWait(() -> { try { p.s.panel.board.flagClick(x.decision(), e.getKey(), m.get(e.getKey())); SectionOnCardCheck.flush(); } catch (Exception ex) { ex.printStackTrace(); } });
        Piece q = x.piece(unit); Decision n = x.decision();
        boolean stillAsked = n != null && (n.kind == Kind.RETREAT || n.kind == Kind.IGNORE_FLAGS) && n.pieces.contains(unit);
        check(!stillAsked && (q.gone || e.getKey().equals(q.hex)), name + " step " + step + ": clicked " + e.getKey() + " -> unit at " + q.hex + (q.gone ? " (gone)" : "") + (stillAsked ? ", still asked " + n.kind : ""));
        clicked++;
      }
    }
  }
  static Map<Hex, Object[]> ends(Game x) throws Exception { return ends(new SectionOnCardCheck.Panelled[1], x); }
  static Map<Hex, Object[]> ends(SectionOnCardCheck.Panelled[] holder, Game x) throws Exception {
    SectionOnCardCheck.Panelled[] p = { null };
    SwingUtilities.invokeAndWait(() -> p[0] = new SectionOnCardCheck.Panelled(x));
    return ends(p[0]);
  }
  static Map<Hex, Object[]> ends(SectionOnCardCheck.Panelled p) throws Exception {
    @SuppressWarnings("unchecked") Map<Hex, Object[]>[] m = new Map[1];
    SwingUtilities.invokeAndWait(() -> p.s.panel.board.flagEnds());
    for (int i = 0; i < 600; i++) {
      SwingUtilities.invokeAndWait(() -> { if (p.s.panel.board.flagReady != null) m[0] = p.s.panel.board.flagEnds(); });
      if (m[0] != null) return m[0];
      Thread.sleep(50);
    }
    return null;
  }
}
