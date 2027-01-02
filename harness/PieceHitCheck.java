// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.Hex;
import ccue.ui.PieceHit;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/**
 * Core v0.251.0 and v0.251.1 in the 12 Days build (Mark, 2 Jan 2027: "do this by which drawn layer occurs first (highest)
 * at the click point"; "Take the order back, visibly"). In every view, flat and tilted (Blocks, Labels, v5 counters,
 * Figures), after a paint: a press in the middle of every drawn Leader and unit means that piece; none shows under 15% or
 * under 9 mm²; then while ordering, the unit click orders the unit (its Leader with it, one order), the Leader click the
 * Leader alone, a lone Leader can be ordered; a click on an ordered piece takes its order back only after the double-click
 * time, with "Order taken back from ...", and a double-click keeps it.
 *   xvfb-run -a java -cp "build/mod:out:$V/*" ccnue.ui.PieceHitCheck [scenario code] [shots folder]
 */
public final class PieceHitCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    String want = a.length > 0 && !a[0].isEmpty() ? a[0] : null, shots = a.length > 1 ? a[1] : null;
    if (shots != null) new File(shots).mkdirs();
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
    List<String> codes = new ArrayList<>();
    for (String t : Scenario.builtIn()) { Scenario sc = Scenario.parse(t); if (want == null ? codes.size() < Integer.getInteger("n", 1) && hasAttached(sc, t) : sc.code.equals(want)) codes.add(t); }
    for (String text : codes) run(text, shots);
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static boolean hasAttached(Scenario sc, String text) {
    Game g = new Game(sc, new Random(1)); g.start(Collections.emptySet());
    for (Piece p : g.pieces()) if (p.isLeader() && !p.gone && p.hex != null && g.unitAt(p.hex) != null && g.unitAt(p.hex).side == p.side) return true;
    return false;
  }

  static final String[][] VIEWS = { { "Blocks" }, { "Labels", "LABELS" }, { "Counters", "V5" }, { "Figures", "FIGURES" } };

  static void run(String text, String shots) throws Exception {
    Scenario sc = Scenario.parse(text);
    for (String[] v : VIEWS) for (boolean tilt : new boolean[] { false, true }) {
      for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.LABELS, ViewOptions.Opt.V5, ViewOptions.Opt.FIGURES }) ViewOptions.setQuiet(o, false);
      if (v.length > 1) ViewOptions.setQuiet(ViewOptions.Opt.valueOf(v[1]), true);
      ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilt);
      String view = sc.code + " " + v[0] + (tilt ? " tilted" : " flat");
      Game g = new Game(sc, new Random(seedFor(sc))); g.start(Collections.emptySet());
      Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
      Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1]; JFrame[] f = new JFrame[1];
      SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; f[0] = new JFrame(); f[0].add(p[0]); f[0].setSize(1440, 875); f[0].setVisible(true); p[0].refresh(); });
      Thread.sleep(600);
      BoardCanvas b = p[0].board();
      paint(b, shots == null ? null : shots + "/" + view.replace(' ', '_') + ".png");
      PieceHit ph = b.pieceHit;
      check(view + ": pieces recorded", !ph.isEmpty());
      double pxPerMm = BoardCanvas.UNITS_PER_MM * b.scale;
      int[] cnt = new int[2]; double[] least = { 1, 1 };
      SwingUtilities.invokeAndWait(() -> {   // on Swing's thread: the board repaints (and records) there
        for (Piece q : g.pieces()) {
          if (q.gone || q.hex == null) continue;
          Point2D m = ph.middle(q.id);
          check(view + ": " + q.id + " " + I18n.piece(g, q) + " shows somewhere", m != null);
          if (m == null) continue;
          check(view + ": a press in the middle of " + I18n.piece(g, q) + " means it", ph.at(m.getX(), m.getY()) == q.id);
          double share = ph.shownShare(q.id), mm2 = ph.shownArea(q.id) / (pxPerMm * pxPerMm);
          check(view + ": " + I18n.piece(g, q) + " shows " + Math.round(share * 100) + "% (at least 15%)", share >= 0.15);
          check(view + ": " + I18n.piece(g, q) + " shows " + Math.round(mm2) + " mm² (at least 9)", mm2 >= 9);
          int ki = q.isLeader() ? 1 : 0; cnt[ki]++; least[ki] = Math.min(least[ki], share);
        }
      });
      int units = cnt[0], leaders = cnt[1]; double minShareU = least[0], minShareL = least[1];
      System.out.println(String.format("%s: %d units (least shown %.0f%%), %d Leaders (least shown %.0f%%), %.2f px/mm", view, units, minShareU * 100, leaders, minShareL * 100, pxPerMm));
      // ordering: the first hex with a unit and its attached Leader that the card could order
      orderChecks(view, g, s, p[0], b);
      SwingUtilities.invokeAndWait(() -> f[0].dispose());
    }
  }

  /** A seed whose opening hand has a card ordering three or more in a section with an attached Leader (else 3). */
  static long seedFor(Scenario sc) {
    for (long seed = 3; seed < 60; seed++) {
      Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet());
      if (g.decision() == null || g.decision().kind != Decision.Kind.PLAY_CARD) continue;
      for (Card cd : g.hand(g.active())) {
        Game t = g.quickCopy(); if (t == null) break;
        try { t.apply(new Action(Action.Type.PLAY_CARD, cd.name())); } catch (RuntimeException ex) { continue; }
        while (t.decision() != null && t.decision().kind == Decision.Kind.RESPOND) { try { t.apply(new Action(Action.Type.RESPOND, "PASS")); } catch (RuntimeException ex) { break; } }
        Decision d = t.decision(); if (d == null || d.kind != Decision.Kind.ORDER || d.max < 3) continue;
        for (int id : d.pieces) { Piece q = t.piece(id); if (q.isLeader() || q.hex == null) continue; Piece l = t.leaderAt(q.hex); if (l != null && l.side == q.side && d.pieces.contains(l.id)) return seed; }
      }
    }
    return 3;
  }
  static void paint(BoardCanvas b, String file) throws Exception {
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { java.awt.Graphics2D g2 = im.createGraphics(); b.paint(g2); g2.dispose(); });
    if (file != null) javax.imageio.ImageIO.write(im, "png", new File(file));
  }
  static MouseEvent at(BoardCanvas b, Point2D pt, int count) {
    return new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, (int) Math.round(pt.getX()), (int) Math.round(pt.getY()), count, false, MouseEvent.BUTTON1);
  }
  static Point2D mid(BoardCanvas b, int id) throws Exception { Point2D[] r = new Point2D[1]; SwingUtilities.invokeAndWait(() -> r[0] = b.pieceHit.middle(id)); return r[0]; }
  static void clickAt(BoardCanvas b, Point2D pt, int count) throws Exception {
    SwingUtilities.invokeAndWait(() -> { MouseEvent e = at(b, pt, count); Hex h = b.clickHex(e.getPoint()); if (h != null) b.click(h, e); });
  }

  static void orderChecks(String view, Game g, Standalone s, GamePanel p, BoardCanvas b) throws Exception {
    // play a card that orders units in a section holding an attached Leader (the first that does)
    Piece unit = null, ldr = null;
    if (g.decision() == null || g.decision().kind != Decision.Kind.PLAY_CARD) { System.out.println(view + ": no card to play first (" + (g.decision() == null ? "none" : g.decision().kind) + "), ordering not checked"); return; }
    List<String> hand = new ArrayList<>(); for (Card cd : g.hand(g.active())) hand.add(cd.name());
    for (String opt : hand) {
      Game t = g.quickCopy(); if (t == null) break;
      try { t.apply(new Action(Action.Type.PLAY_CARD, opt)); } catch (RuntimeException ex) { continue; }
      while (t.decision() != null && t.decision().kind == Decision.Kind.RESPOND) { try { t.apply(new Action(Action.Type.RESPOND, "PASS")); } catch (RuntimeException ex) { break; } }
      Decision d = t.decision();
      if (d == null || d.kind != Decision.Kind.ORDER || d.max < 3) continue;
      for (int id : d.pieces) { Piece q = t.piece(id); if (q.isLeader() || q.hex == null) continue; Piece l = t.leaderAt(q.hex);
        if (l != null && l.side == q.side && d.pieces.contains(l.id)) { unit = g.piece(q.id); ldr = g.piece(l.id); break; } }
      if (unit == null) continue;
      String o = opt;
      SwingUtilities.invokeAndWait(() -> { s.act(new Action(Action.Type.PLAY_CARD, o)); p.refresh(); });
      while (g.decision() != null && g.decision().kind == Decision.Kind.RESPOND) SwingUtilities.invokeAndWait(() -> { s.act(new Action(Action.Type.RESPOND, "PASS")); p.refresh(); });
      break;
    }
    if (unit == null || g.decision() == null || g.decision().kind != Decision.Kind.ORDER) { System.out.println(view + ": no card orders an attached Leader's section, ordering not checked"); return; }
    paint(b, null);
    Point2D um = mid(b, unit.id), lm = mid(b, ldr.id);
    check(view + ": unit and Leader both show", um != null && lm != null);
    if (um == null || lm == null) return;
    // the unit click: the unit ordered, its Leader rides (one order)
    clickAt(b, um, 1); paint(b, null);
    check(view + ": unit click orders the unit", g.piece(unit.id).ordered);
    check(view + ": unit click does not order the Leader on his own", !(g.piece(ldr.id).ordered && g.piece(ldr.id).detachOrdered));
    // the Leader click: the Leader alone
    lm = mid(b, ldr.id);
    clickAt(b, lm, 1); paint(b, null);
    check(view + ": Leader click orders the Leader alone", g.piece(ldr.id).ordered);
    // a click on the ordered unit: nothing at once, taken back after the double-click time, and said
    if (!BoardCanvas.ordersFull(g, g.decision())) {
      int hist = g.historySize();
      um = mid(b, unit.id);
      clickAt(b, um, 1);
      check(view + ": the take-back waits", g.piece(unit.id).ordered && g.historySize() == hist && b.orderTakeBack.waiting());
      Thread.sleep(ccue.ui.OrderedClick.WAIT_MS + 250); SwingUtilities.invokeAndWait(() -> { });
      check(view + ": the order is taken back after the wait", !g.piece(unit.id).ordered);
      check(view + ": and said: \"" + p.flashText + "\"", p.flashText != null && p.flashText.equals(I18n.t("ui.order.takenBack", I18n.piece(g, g.piece(unit.id)))));
      // ordered again, then a double-click on it: kept (the ordering ends)
      paint(b, null); um = mid(b, unit.id);
      clickAt(b, um, 1); paint(b, null);
      check(view + ": ordered again", g.piece(unit.id).ordered);
      if (!BoardCanvas.ordersFull(g, g.decision())) {
        um = mid(b, unit.id);
        clickAt(b, um, 1); clickAt(b, um, 2);
        Thread.sleep(ccue.ui.OrderedClick.WAIT_MS + 250); SwingUtilities.invokeAndWait(() -> { });
        check(view + ": a double-click keeps the order", g.piece(unit.id).ordered);
      }
    } else System.out.println(view + ": every order given after two clicks, take-back not checked here");
  }
}
