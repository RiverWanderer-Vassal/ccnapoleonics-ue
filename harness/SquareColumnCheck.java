// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Decision.Kind;
import ccue.engine.Side;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The square track in Classic Vassal's commander column (Mark, 6 Dec 2026): two slots a row (4 rows, 6 in Epic and Grand
 *  Battles), the next free marker ringed when a square is offered, a click (hand in view) or a drag onto the unit under
 *  attack forms it, a drop elsewhere does not; the counters filter the hand window; pictures of the column.
 *  xvfb-run java -Dccnue.art=art -cp "build/mod:out:$V/*" ccnue.ui.SquareColumnCheck <out-folder> */
public final class SquareColumnCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static Standalone s; static GamePanel p;
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, System.getProperty("ccnue.art", "art"));
    GamePanel.classicLook = true; GamePanel.extras = false; GamePanel.v4Hands = true;
    String out = a.length > 0 ? a[0] : "/tmp";
    // a base game played at random until a square is offered for the second time (the first is formed)
    Game g = null; Random r = new Random(7); int formed = 0;
    for (long seed = 1; seed < 400 && g == null; seed++) {
      Game x = new Game(Scenario.parse(Scenario.ROLICA)); x.start(new HashSet<>(Arrays.asList("REACT_PAUSE", "DECK:GMT90"))); r = new Random(seed); formed = 0;
      for (int i = 0; i < 4000 && x.phase() != Game.Phase.OVER; i++) {
        Decision d = x.decision();
        if (d != null && d.kind == Kind.RESPOND && d.options.contains("SQUARE")) {
          if (formed == 1) { g = x; break; }
          x.apply(new Action(Action.Type.RESPOND, "SQUARE")); formed++; continue;
        }
        RandomPlayer.step(x, r);
      }
    }
    check(g != null, "fixture: a game with a square formed and a second offered");
    if (g == null) { System.exit(1); }
    final Game gm = g; Decision d = g.decision(); Side side = d.side; Piece du = g.piece(d.pieces.get(0));
    build(gm);
    GamePanel.LeaderColumn lc = p.leaders;
    shot(out, "column-standard.png");
    List<Rectangle> sl = lc.slotSpots.get(side);
    check(sl != null && sl.size() == Math.min(4, g.squareTrack(side).length), "the track's slots, " + (sl == null ? 0 : sl.size()) + " of " + g.squareTrack(side).length);
    int next = lc.nextFreeSlot(gm, side);
    Method fs = Game.class.getDeclaredMethod("freeSquareSlot", Side.class); fs.setAccessible(true);
    int eng = (Integer) fs.invoke(gm, side);
    check(next == eng && next >= 0, "the ringed marker is the slot the engine fills next (" + (next + 1) + ", engine " + (eng + 1) + ")");
    // the counters filter the hand window; again shuts it
    SwingUtilities.invokeAndWait(() -> p.showHandOnly(side, "TAC"));
    GamePanel.CardWindow w = p.handWinFor(side);
    check(w.isOpen() && "TAC".equals(w.bar.only), "the red counter: the hand window, Tactician cards only");
    SwingUtilities.invokeAndWait(() -> p.showHandOnly(side, "CMD"));
    check(w.isOpen() && "CMD".equals(w.bar.only), "the green counter: Command cards only");
    SwingUtilities.invokeAndWait(() -> p.showHandOnly(side, "CMD"));
    check(!w.isOpen(), "the green counter again: the window shuts");
    SwingUtilities.invokeAndWait(() -> p.showHandOnly(side, null));
    check(w.isOpen() && w.bar.only == null && p.handInView(side), "the commander: the whole hand, in view");
    // the hand window's Square Action button: the side's own square marker, numbered for the next square (Mark, 6 Dec 2026)
    Thread.sleep(1500);
    final BufferedImage[] tbShot = new BufferedImage[1]; final Icon[] got = new Icon[1];
    SwingUtilities.invokeAndWait(() -> {
      JToolBar tb = null; for (Component k : ((Container) w.win.getContentPane()).getComponents()) if (k instanceof JToolBar) tb = (JToolBar) k;
      if (tb != null) { for (Component k : tb.getComponents()) if (k instanceof JButton) { got[0] = ((JButton) k).getIcon(); break; }
        tbShot[0] = new BufferedImage(tb.getWidth(), tb.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = tbShot[0].createGraphics(); tb.printAll(g2); g2.dispose(); }
    });
    ImageIcon want = GamePanel.squareButtonIcon(gm, side, 26);   // 26 in the v4 hand bar (Mark, Vimeiro c5d88b: "still too large")
    check(got[0] instanceof ImageIcon && want != null && same((ImageIcon) got[0], want), "the Square Action button shows " + gm.scenario.sideNation.get(side) + "'s square marker " + (next + 1));
    ImageIcon other = GamePanel.squareButtonIcon(gm, side.other(), 26);
    check(other != null && !same(other, want), "the other side's button shows its own army's marker (" + gm.scenario.sideNation.get(side.other()) + ")");
    if (tbShot[0] != null) javax.imageio.ImageIO.write(tbShot[0], "png", new java.io.File(out, "hand-square-button.png"));
    // a drop away from the unit under attack does nothing
    Rectangle r1 = sl.get(next);
    int before = gm.historySize();
    drag(lc, r1, hexScreen(gm, otherHex(gm, du)));
    check(gm.historySize() == before && !gm.piece(du.id).inSquare(), "a marker dropped elsewhere: no square");
    // the click forms the square (hand in view: no confirmation)
    click(lc, r1);
    Card[] tr = gm.squareTrack(side);
    check(gm.piece(du.id).inSquare() && tr[next] != null, "a click on the ringed marker: " + du.type + " in square, a card under marker " + (next + 1));
    shot(out, "column-after-click.png");
    // the drag: the same offer replayed, the marker dropped on the unit
    List<String> h = gm.encodedHistory(); Game g2 = Game.replay(gm.scenario, h.subList(0, before));
    build(g2); lc = p.leaders; SwingUtilities.invokeAndWait(() -> { if (!p.handInView(side)) p.showHandOnly(side, null); });
    check(p.handInView(side), "fixture: the hand in view again");
    Piece du2 = g2.piece(du.id);
    drag(lc, lc.slotSpots.get(side).get(next), hexScreen(g2, du2.hex));
    check(g2.piece(du.id).inSquare(), "a marker dragged onto the " + du.type + ": in square");
    // Epic: six rows at most
    Scenario ep = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC15")) ep = Scenario.parse(t);
    Game ge = new Game(ep); ge.start(new HashSet<>()); build(ge);
    shot(out, "column-epic.png");
    for (Side sd : Side.values()) { List<Rectangle> es = p.leaders.slotSpots.get(sd);
      int rows = es == null ? 0 : es.size();
      check(es != null && es.size() == Math.min(6, ge.squareTrack(sd).length), "Epic " + sd + ": " + (es == null ? 0 : es.size()) + " slots in " + rows + " rows"); }
    // Grand Battles: a square card from the Commander in Chief lies across its slot, a corps commander's along it
    Scenario gbs = null; for (String t : Scenario.builtIn()) { Scenario x = Scenario.parse(t); if (x.code.startsWith("GB")) { gbs = x; break; } }
    if (gbs != null) {
      Game gb = new Game(gbs); gb.start(new HashSet<>(Arrays.asList("PLAYERS:8")));
      Field trf = Game.class.getDeclaredField("squareTrack"); trf.setAccessible(true);
      Field owf = Game.class.getDeclaredField("squareOwner"); owf.setAccessible(true);
      @SuppressWarnings("unchecked") Map<Side, Card[]> trm = (Map<Side, Card[]>) trf.get(gb);
      @SuppressWarnings("unchecked") Map<String, String> owm = (Map<String, String>) owf.get(gb);
      for (Side sd : Side.values()) { Card[] t = trm.get(sd); if (t.length > 1) { t[0] = Card.values()[0]; t[1] = Card.values()[1]; owm.put(sd + ":0", "CIC"); owm.put(sd + ":1", "L"); } }
      check("CIC".equals(gb.squareOwner(Side.TOP, 0)) && "L".equals(gb.squareOwner(Side.TOP, 1)), "Grand Battles: the engine says whose hand gave each square card");
      build(gb); shot(out, "column-gb.png");
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void build(Game g) throws Exception {
    if (p != null) SwingUtilities.invokeAndWait(() -> { for (Side sd : Side.values()) p.handWinFor(sd).close(); });
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    s = k.newInstance(g);
    SwingUtilities.invokeAndWait(() -> {
      p = new GamePanel(s); s.panel = p; p.tourStep = -1; p.tourShown = true;
      JFrame f = new JFrame(); f.setContentPane(p); f.setSize(1440, 875); f.setVisible(true);
      Standalone.layout(p); p.refresh(); Standalone.layout(p);
    });
    for (int i = 0; i < 3; i++) { Thread.sleep(250); SwingUtilities.invokeAndWait(() -> { p.refresh(); Standalone.layout(p); p.leaders.paintImmediately(0, 0, p.leaders.getWidth(), p.leaders.getHeight()); }); }
  }
  static Point hexScreen(Game g, Board.Hex h) {
    Point[] o = new Point[1];
    try { SwingUtilities.invokeAndWait(() -> { java.awt.geom.Point2D c = p.board.toScreen(p.board.centre(h).getX(), p.board.centre(h).getY()); Point q = new Point((int) c.getX(), (int) c.getY()); SwingUtilities.convertPointToScreen(q, p.board); o[0] = q; }); } catch (Exception e) { throw new RuntimeException(e); }
    return o[0];
  }
  static Board.Hex otherHex(Game g, Piece du) { for (Board.Hex h : g.board.allHexes()) if (!h.equals(du.hex) && Math.abs(h.c - du.hex.c) > 4) return h; return null; }
  static void click(GamePanel.LeaderColumn lc, Rectangle r) throws Exception {
    Point c = new Point(r.x + r.width / 2, r.y + r.height / 2);
    SwingUtilities.invokeAndWait(() -> {
      lc.dispatchEvent(new MouseEvent(lc, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, c.x, c.y, 1, false, MouseEvent.BUTTON1));
      lc.dispatchEvent(new MouseEvent(lc, MouseEvent.MOUSE_RELEASED, 0, 0, c.x, c.y, 1, false, MouseEvent.BUTTON1));
    });
  }
  static void drag(GamePanel.LeaderColumn lc, Rectangle r, Point screen) throws Exception {
    Point c = new Point(r.x + r.width / 2, r.y + r.height / 2);
    SwingUtilities.invokeAndWait(() -> {
      Point at = new Point(screen); SwingUtilities.convertPointFromScreen(at, lc);
      Point los = lc.getLocationOnScreen();
      lc.dispatchEvent(new MouseEvent(lc, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, c.x, c.y, los.x + c.x, los.y + c.y, 1, false, MouseEvent.BUTTON1));
      lc.dispatchEvent(new MouseEvent(lc, MouseEvent.MOUSE_DRAGGED, 0, MouseEvent.BUTTON1_DOWN_MASK, (c.x + at.x) / 2, (c.y + at.y) / 2, los.x + (c.x + at.x) / 2, los.y + (c.y + at.y) / 2, 0, false, MouseEvent.BUTTON1));
      lc.dispatchEvent(new MouseEvent(lc, MouseEvent.MOUSE_DRAGGED, 0, MouseEvent.BUTTON1_DOWN_MASK, at.x, at.y, screen.x, screen.y, 0, false, MouseEvent.BUTTON1));
      p.paintImmediately(0, 0, p.getWidth(), p.getHeight());
      lc.dispatchEvent(new MouseEvent(lc, MouseEvent.MOUSE_RELEASED, 0, 0, at.x, at.y, screen.x, screen.y, 1, false, MouseEvent.BUTTON1));
    });
  }
  static boolean same(ImageIcon a, ImageIcon b) {
    if (!(a.getImage() instanceof BufferedImage) || !(b.getImage() instanceof BufferedImage)) return false;
    BufferedImage x = (BufferedImage) a.getImage(), y = (BufferedImage) b.getImage();
    if (x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight()) return false;
    for (int j = 0; j < x.getHeight(); j++) for (int i = 0; i < x.getWidth(); i++) if (x.getRGB(i, j) != y.getRGB(i, j)) return false;
    return true;
  }
  static void shot(String out, String name) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      Rectangle b = new Rectangle(0, 0, Math.min(p.getWidth(), 700), p.getHeight());
      BufferedImage im = new BufferedImage(b.width, b.height, BufferedImage.TYPE_INT_RGB);
      Graphics2D g2 = im.createGraphics(); p.printAll(g2); g2.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new java.io.File(out, name)); } catch (java.io.IOException e) { throw new RuntimeException(e); }
    });
  }
}
