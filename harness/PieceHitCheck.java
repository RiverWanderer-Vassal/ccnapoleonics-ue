// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Action;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * A click means the topmost piece drawn at that point (core PieceHit v0.251.1; Mark, 2 Jan 2027: "by which drawn layer
 * occurs first (highest) at the click point"; "Ability to order the unit with attached leader, the unit and leader
 * individually or the leader alone is fundamental"). In every view (Blocks, Figures, One block, Labels; flat and tilted):
 * the middle of every drawn Leader and unit is pressable and means that piece, and each shows enough to press (15%, 9 mm²).
 * Then, in an ordering with orders to spare: the unit click orders the unit (its Leader with it), the Leader click orders
 * him alone, both clicks order both, a click on an ordered piece takes its order back and says so, a lone Leader orders.
 *   xvfb-run -a java -cp "build/mod:out:$V/*" ccnue.ui.PieceHitCheck   (prints ALL OK)
 */
public final class PieceHitCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "ALL OK" : "FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }

  static final String[][] VIEWS = { { "BLOCKS", "flat" }, { "BLOCKS", "tilted" }, { "FIGURES", "flat" }, { "FIGURES", "tilted" },
    { "ONE_ICONS", "flat" }, { "ONE_ICONS", "tilted" }, { "ONE_NUMBER", "flat" }, { "LABELS", "flat" } };

  static void view(String pieces, boolean tilted) {
    ViewOptions.fiveChoices = true; ViewOptions.setPieces(pieces); ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilted);
  }
  static void paint(BoardCanvas b) {
    BufferedImage im = new BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics(); try { b.paintComponent(g); } finally { g.dispose(); }
  }
  static MouseEvent at(JComponent on, Point2D p, int count) { return new MouseEvent(on, MouseEvent.MOUSE_RELEASED, 1000, 0, (int) Math.round(p.getX()), (int) Math.round(p.getY()), count, false, MouseEvent.BUTTON1); }
  /** Press the piece's middle as drawn now: the click the player makes. */
  static boolean press(Standalone s, BoardCanvas b, int id) {
    paint(b);
    Point2D m = b.hits.middle(id); if (m == null) return false;
    MouseEvent e = at(b, m, 1); Board.Hex h = b.clickHex(e.getPoint()); if (h == null) return false;
    b.click(h, e); return true;
  }
  static Standalone panel(Game g) {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); return s;
  }

  /** A game at an ordering with two or more orders to give, none given yet, with a unit and its attached Leader to order. */
  static Game find(Scenario sc, long seed) {
    Game g = new Game(sc, new Random(seed)); g.start(); Random r = new Random(seed);
    for (int i = 0; i < 500 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d != null && d.kind == Kind.ORDER && d.max >= 2 && g.cardOrders() == 0)
        for (int id : d.pieces) { Piece l = g.piece(id); if (!l.isLeader() || l.hex == null) continue; Piece u = g.unitAt(l.hex); if (u != null && u.side == l.side && d.pieces.contains(u.id)) return g; }
      try { RandomPlayer.step(g, r); } catch (RuntimeException ex) { return null; }
    }
    return null;
  }

  static void run() throws Exception {
    // 1. every view: every drawn Leader and unit can be pressed and means itself
    Scenario b2 = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B002")) b2 = Scenario.parse(t);
    for (String[] v : VIEWS) {
      view(v[0], "tilted".equals(v[1]));
      Game g = new Game(b2, new Random(1)); g.start();
      Standalone s = panel(g); BoardCanvas b = s.panel.board; paint(b);
      double px = BoardCanvas.UNITS_PER_MM * b.scale, floor = 9 * px * px;
      String tag = v[0] + " " + v[1] + ": ";
      int pieces = 0, bad = 0; double least = 1;
      for (Piece p : g.pieces()) {
        if (p.gone || p.hex == null) continue;
        pieces++;
        Point2D m = b.hits.middle(p.id);
        double share = b.hits.shownShare(p.id), area = b.hits.shownArea(p.id);
        least = Math.min(least, share);
        boolean ok = m != null && share >= 0.15 && area >= floor;
        if (ok) { MouseEvent e = at(b, m, 1); Board.Hex h = b.clickHex(e.getPoint()); Piece l = g.leaderAt(p.hex), u = g.unitAt(p.hex);
          ok = p.hex.equals(h) && (!p.isLeader() || u == null || b.onLeader(h, e)) && (p.isLeader() || l == null || !b.onLeader(h, e)); }
        if (!ok) { bad++; if (bad <= 3) System.out.println("  " + tag + I18n.piece(g, p) + " at " + p.hex + ": middle " + m + ", shows " + Math.round(share * 100) + "%, " + Math.round(area / (px * px)) + " mm²"); }
      }
      check(pieces > 10 && bad == 0, tag + pieces + " pieces, each pressable and meaning itself (" + bad + " not; least shown " + Math.round(least * 100) + "%)");
    }

    // 2. ordering: the unit with its Leader, the Leader alone, both, take-back; in flat and tilted Blocks and in Labels
    int games = 0;
    for (String code : new String[] { "B002", "B001", "B003", "B005", "B008" }) for (long seed = 1; seed <= 6 && games < 3; seed++) {
      Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) sc = Scenario.parse(t);
      if (sc == null) continue;
      Game g0 = find(sc, seed); if (g0 == null) continue;
      games++;
      for (String[] v : new String[][] { { "BLOCKS", "flat" }, { "BLOCKS", "tilted" }, { "LABELS", "flat" }, { "FIGURES", "flat" } }) {
        view(v[0], "tilted".equals(v[1]));
        Game g = g0.quickCopy(); Decision d = g.decision();
        Piece l = null, u = null;
        for (int id : d.pieces) { Piece q = g.piece(id); if (!q.isLeader() || q.hex == null) continue; Piece qu = g.unitAt(q.hex); if (qu != null && qu.side == q.side && d.pieces.contains(qu.id)) { l = q; u = qu; break; } }
        Standalone s = panel(g); BoardCanvas b = s.panel.board;
        String tag = code + "/" + seed + " " + v[0] + " " + v[1] + " " + u.type.code + " with " + I18n.piece(g, l) + ": ";
        int lid = l.id, uid = u.id;
        check(press(s, b, uid), tag + "the unit pressed");
        Game n = s.game();
        check(n.piece(uid).ordered && !n.piece(lid).ordered && n.cardOrders() == 1, tag + "the unit click orders the unit, one order (Leader " + n.piece(lid).ordered + ", orders " + n.cardOrders() + ")");
        press(s, b, uid); n = s.game();
        check(!n.piece(uid).ordered && n.cardOrders() == 0, tag + "a click on it again takes the order back");
        check(String.valueOf(s.panel.flashText).contains(I18n.t("ui.order.takenBack", I18n.piece(n, n.piece(uid)))), tag + "and says so (" + s.panel.flashText + ")");
        check(press(s, b, lid), tag + "the Leader pressed");
        n = s.game();
        check(n.piece(lid).ordered && !n.piece(uid).ordered, tag + "the Leader click orders him alone");
        press(s, b, uid); n = s.game();
        check(n.piece(lid).ordered && n.piece(uid).ordered && n.cardOrders() == 2, tag + "both clicks order both: two orders (" + n.cardOrders() + ")");
        boolean spare = n.decision() != null && n.decision().kind == Kind.ORDER && !BoardCanvas.ordersFull(n, n.decision());
        press(s, b, lid); n = s.game();
        if (spare) check(!n.piece(lid).ordered && n.piece(uid).ordered, tag + "orders to spare: the Leader click takes his order back, the unit keeps its own");
        else check(n.piece(lid).ordered && n.piece(uid).ordered && n.decision() != null && n.decision().kind == Kind.MOVE, tag + "every order given: the Leader click goes on to movement (" + (n.decision() == null ? null : n.decision().kind) + ")");
      }
    }
    check(games >= 2, "games reached an ordering with a unit and its Leader to order (" + games + ")");
  }
}
