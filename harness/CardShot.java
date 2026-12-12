// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.ui.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
/**
 * Cards played and the log, headless (#157, #158, #177, #183; Mark, 9-10 Nov 2026): a GMT-deck game played at random to
 * a Command card played over one section, a Counter-attack, a Tactician card played in combat, then the panel at
 * 1440x875 at moments of each animation (the animation clock is set by hand), the Counter-attack hover, a unit's hover
 * with the card it has had this turn, and the log with the lines since the viewer's last action banded.
 * Run after tools/dev_build.sh, from the repo root with art/ in place:
 *   javac -cp "build/mod:$V/*" -d /tmp/cs harness/CardShot.java
 *   xvfb-run -a java -cp "/tmp/cs:build/mod:$V/*" CardShot shots [seed]
 */
public class CardShot {
  static Field clock; static Method snap; static Constructor<Standalone> k; static Field panelF, tourF;
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    long seed = a.length > 1 ? Long.parseLong(a[1]) : 1;
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    System.setProperty("ccnue.w", "1440"); System.setProperty("ccnue.h", "875");
    clock = Class.forName("ccnue.ui.CardPlays").getDeclaredField("clock"); clock.setAccessible(true);
    snap = Standalone.class.getDeclaredMethod("snap", Standalone.class, String.class); snap.setAccessible(true);
    k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    panelF = Standalone.class.getDeclaredField("panel"); panelF.setAccessible(true);
    tourF = GamePanel.class.getDeclaredField("tourStep"); tourF.setAccessible(true);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
    try {
      commandCard(out, seed);
      if (a.length > 2 && a[2].equals("landed")) { System.exit(0); }   // only the Command card and its acknowledgement
      counterAttack(out, seed);
      tactician(out, seed);
    } catch (Throwable t) { t.printStackTrace(); System.exit(1); }
    System.exit(0);
  }
  static Game newGame(long sd) { Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(sd)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90"))); return g; }
  static Object[] open(Game g) throws Exception {
    Standalone s = k.newInstance(g); GamePanel p = new GamePanel(s); panelF.set(s, p); tourF.setInt(p, -1);
    clock.setLong(null, 1_000_000L); p.refresh(); p.refresh();
    return new Object[] { s, p };
  }
  static void at(long ms) throws Exception { clock.setLong(null, 1_000_000L + ms); }
  static void shot(Object[] sp, String f) throws Exception { snap.invoke(null, sp[0], f); System.out.println("wrote " + f); }

  /** A section card played: in flight, landed over its section, sent off. */
  static void commandCard(String out, long seed) throws Exception {
    for (long sd = seed; sd < seed + 100; sd++) {
      Game g = newGame(sd); Random r = new Random(sd);
      for (int i = 0; i < 400 && g.decision() != null; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.PLAY_CARD && g.turnNumber() >= 3) {
          Card pick = null;
          for (Card c : d.cards) if (c.section && (c.orders(ccnue.engine.Board.Flank.LEFT) > 0) != (c.orders(ccnue.engine.Board.Flank.RIGHT) > 0) && c.orders(ccnue.engine.Board.Flank.CENTER) == 0) pick = c;
          if (pick != null) {
            Object[] sp = open(g);
            g.apply(new Action(Action.Type.PLAY_CARD, pick.name()));
            ((GamePanel) sp[1]).refresh();
            System.out.println("command: " + d.side + " plays " + pick);
            at(220); shot(sp, out + "/cardlog_command_flight.png");
            at(1500); shot(sp, out + "/cardlog_command_landed.png");
            sendOff(sp); at(1500 + 300); shot(sp, out + "/cardlog_command_off.png");
            landed(out, sd, i);
            return;
          }
        }
        RandomPlayer.step(g, r);
      }
    }
    System.out.println("no section card found");
  }
  /**
   * The landed card acknowledged (#157, Mark 10 Nov 2026): the same game and card again; the card dragged aside and left
   * there, then dragged over the decks window (held there: the drop hint), then dropped on it (gone to the played pile).
   * Then the hand in its own window: the card played from it is not landed on that player's battlefield.
   * Real mouse events on the battlefield, on the event thread.
   */
  static void landed(String out, long sd, int steps) throws Exception {
    Object[] sp = replayTo(sd, steps); Game g = gameOf(sp);
    Card pick = sectionPick(g);
    g.apply(new Action(Action.Type.PLAY_CARD, pick.name()));
    GamePanel p = (GamePanel) sp[1]; p.refresh();
    at(1500); shot(sp, out + "/landed_0_landed.png");
    BoardCanvas b = p.board();
    Point c = cardCentre(b);
    if (c == null) { System.out.println("no landed card"); return; }
    Point aside = new Point(c.x - 330, c.y - 170);
    mouse(b, java.awt.event.MouseEvent.MOUSE_PRESSED, c); mouse(b, java.awt.event.MouseEvent.MOUSE_DRAGGED, new Point(c.x - 60, c.y - 30)); mouse(b, java.awt.event.MouseEvent.MOUSE_DRAGGED, aside);
    shot(sp, out + "/landed_1_dragging.png");
    mouse(b, java.awt.event.MouseEvent.MOUSE_RELEASED, aside);
    shot(sp, out + "/landed_2_moved_aside.png");
    Point c2 = cardCentre(b);
    System.out.println("moved aside: " + c + " -> " + c2);
    Field tf = GamePanel.class.getDeclaredField("table"); tf.setAccessible(true); Component table = (Component) tf.get(p);
    Rectangle tb = SwingUtilities.convertRectangle(table.getParent(), table.getBounds(), b);
    Point onDeck = new Point(tb.x + tb.width / 2, tb.y + tb.height / 2);
    mouse(b, java.awt.event.MouseEvent.MOUSE_PRESSED, c2); mouse(b, java.awt.event.MouseEvent.MOUSE_DRAGGED, new Point(c2.x + 40, c2.y)); mouse(b, java.awt.event.MouseEvent.MOUSE_DRAGGED, onDeck);
    shot(sp, out + "/landed_3_over_decks.png");
    mouse(b, java.awt.event.MouseEvent.MOUSE_RELEASED, onDeck);
    shot(sp, out + "/landed_4_dropped.png");
    System.out.println("after the drop, a card on the battlefield: " + (cardCentre(b) != null));
    // the hand in its own window: no landing for the cards played from it on this screen
    Object[] sq = replayTo(sd, steps); GamePanel q = (GamePanel) sq[1]; Game h = gameOf(sq);
    Field hw = GamePanel.class.getDeclaredField("handWin"); hw.setAccessible(true); Object win = hw.get(q);
    Method op = win.getClass().getDeclaredMethod("open"); op.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { op.invoke(win); } catch (Exception e) { throw new RuntimeException(e); } });
    h.apply(new Action(Action.Type.PLAY_CARD, sectionPick(h).name())); q.refresh();
    at(1500); shot(sq, out + "/landed_5_hand_window.png");
    System.out.println("hand window open: a card on the battlefield: " + (cardCentre(q.board()) != null));
    Method cl = win.getClass().getDeclaredMethod("close"); cl.setAccessible(true); cl.invoke(win);
  }
  static Card sectionPick(Game g) {
    Card pick = null;
    for (Card c : g.decision().cards) if (c.section && (c.orders(ccnue.engine.Board.Flank.LEFT) > 0) != (c.orders(ccnue.engine.Board.Flank.RIGHT) > 0) && c.orders(ccnue.engine.Board.Flank.CENTER) == 0) pick = c;
    return pick != null ? pick : g.decision().cards.get(0);
  }
  /** The game sd played at random for this many steps (to the same PLAY_CARD decision as commandCard), opened in a panel. */
  static Object[] replayTo(long sd, int steps) throws Exception {
    Game g = newGame(sd); Random r = new Random(sd);
    for (int i = 0; i < steps; i++) RandomPlayer.step(g, r);
    return open(g);
  }
  static Game gameOf(Object[] sp) { return ((Standalone) sp[0]).game(); }
  /** The landed Command card's centre on the battlefield canvas, or null. */
  @SuppressWarnings("unchecked")
  static Point cardCentre(BoardCanvas b) throws Exception {
    Field pf = BoardCanvas.class.getDeclaredField("plays"); pf.setAccessible(true); Object plays = pf.get(b);
    Field rf = plays.getClass().getDeclaredField("rects"); rf.setAccessible(true);
    Map<Object, java.awt.geom.Rectangle2D> rs = (Map<Object, java.awt.geom.Rectangle2D>) rf.get(plays);
    if (rs.isEmpty()) return null;
    java.awt.geom.Rectangle2D r = rs.values().iterator().next();
    Field ox = BoardCanvas.class.getDeclaredField("ox"), oy = BoardCanvas.class.getDeclaredField("oy"), sc = BoardCanvas.class.getDeclaredField("scale");
    ox.setAccessible(true); oy.setAccessible(true); sc.setAccessible(true);
    double s = sc.getDouble(b);
    return new Point((int) Math.round(r.getCenterX() * s + ox.getDouble(b)), (int) Math.round(r.getCenterY() * s + oy.getDouble(b)));
  }
  static void mouse(Component c, int id, Point at) throws Exception {
    int mods = id == java.awt.event.MouseEvent.MOUSE_RELEASED ? 0 : java.awt.event.InputEvent.BUTTON1_DOWN_MASK;
    int button = id == java.awt.event.MouseEvent.MOUSE_DRAGGED ? java.awt.event.MouseEvent.NOBUTTON : java.awt.event.MouseEvent.BUTTON1;
    java.awt.event.MouseEvent e = new java.awt.event.MouseEvent(c, id, System.currentTimeMillis(), mods, at.x, at.y, 1, false, button);
    SwingUtilities.invokeAndWait(() -> c.dispatchEvent(e));
  }
  /** The panel at 1440x875 with the log scrolled to its end, then the log's column cut out (and the whole panel). */
  static void logShot(Object[] sp, String f) throws Exception {
    Exception[] err = new Exception[1];
    SwingUtilities.invokeAndWait(() -> { try { logShotNow(sp, f); } catch (Exception e) { err[0] = e; } });   // the text views lay out on the event thread only
    if (err[0] != null) throw err[0];
  }
  static void logShotNow(Object[] sp, String f) throws Exception {
    GamePanel p = (GamePanel) sp[1]; p.refresh();
    p.setSize(1440, 875); layout(p);
    Field lf = GamePanel.class.getDeclaredField("log"); lf.setAccessible(true); JTextPane log = (JTextPane) lf.get(p);
    Rectangle end = log.modelToView2D(log.getDocument().getLength()).getBounds(); end.height += 4;
    log.scrollRectToVisible(end); layout(p);
    BufferedImage im = new BufferedImage(1440, 875, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); p.printAll(g); g.dispose();
    ImageIO.write(im, "png", new File(f.replace(".png", "_panel.png")));
    Point o = SwingUtilities.convertPoint(log.getParent(), 0, 0, p); Dimension d = log.getParent().getSize();
    int x = Math.max(0, o.x - 6), y = Math.max(0, o.y - 20);
    ImageIO.write(im.getSubimage(x, y, Math.min(1440 - x, d.width + 12), Math.min(875 - y, d.height + 26)), "png", new File(f));
    System.out.println("wrote " + f);
  }
  static void layout(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) layout((Container) k); }
  static void sendOff(Object[] sp) throws Exception {
    Field pf = BoardCanvas.class.getDeclaredField("plays"); pf.setAccessible(true);
    Object plays = pf.get(((GamePanel) sp[1]).board());
    Method so = plays.getClass().getDeclaredMethod("sendOffAll"); so.setAccessible(true);
    at(1500); so.invoke(plays);
  }

  /** Counter-attack: its hover in the hand, then played (landed overprinted; the In Play area overprinted). */
  static void counterAttack(String out, long seed) throws Exception {
    for (long sd = seed; sd < seed + 400; sd++) {
      Game g = newGame(sd); Random r = new Random(sd);
      for (int i = 0; i < 600 && g.decision() != null; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.PLAY_CARD && d.cards.contains(Card.COUNTER_ATTACK) && g.counterAttackCopy(d.side) != null) {
          BufferedImage hv = CardFaces.counterHover(g, d.side);
          ImageIO.write(hv, "png", new File(out + "/cardlog_counter_hover.png")); System.out.println("wrote counter hover: copies " + g.counterAttackCopy(d.side));
          Object[] sp = open(g);
          g.apply(new Action(Action.Type.PLAY_CARD, Card.COUNTER_ATTACK.name()));
          ((GamePanel) sp[1]).refresh();
          at(1500); shot(sp, out + "/cardlog_counter_landed.png");
          return;
        }
        RandomPlayer.step(g, r);
      }
    }
    System.out.println("no Counter-attack found");
  }

  /** A Tactician card played on a unit in combat: held beside it, shrinking onto it; then the unit's hover. */
  static void tactician(String out, long seed) throws Exception {
    for (long sd = seed; sd < seed + 400; sd++) {
      Game g = newGame(sd); Random r = new Random(sd);
      for (int i = 0; i < 2000 && g.decision() != null && g.decision().kind != Decision.Kind.GAME_OVER; i++) {
        Decision d = g.decision();
        String opt = null;
        if (d.kind == Decision.Kind.RESPOND && g.phase() == Game.Phase.COMBAT)
          for (String o : d.options) { String[] f = o.split("@")[0].split(":"); if (f.length == 3 && f[0].equals("TAC")) { opt = o; break; } }
        if (opt != null) {
          int id = Integer.parseInt(opt.split("@")[0].split(":")[2]);
          Game probe = Game.replay(g.scenario, g.encodedHistory());
          try { probe.apply(new Action(Action.Type.RESPOND, opt)); } catch (RuntimeException ex) { RandomPlayer.step(g, r); continue; }
          Object[] sp = open(g);   // (the panel may answer a question of its own on opening: the option must still be there)
          if (g.decision() == null || !g.decision().options.contains(opt)) continue;
          g.apply(new Action(Action.Type.RESPOND, opt));
          ((GamePanel) sp[1]).refresh();
          System.out.println("tactician: " + opt + " on " + g.piece(id));
          at(900); shot(sp, out + "/cardlog_tac_held.png");
          at(480 + 1100 + 300); shot(sp, out + "/cardlog_tac_shrink.png");
          at(5000); shot(sp, out + "/cardlog_tac_after.png");
          // the unit's hover: the card it has had this turn
          Piece pc = g.piece(id);
          Method hh = BoardCanvas.class.getDeclaredMethod("hoverHtml", ccnue.engine.Board.Hex.class); hh.setAccessible(true);
          String html = (String) hh.invoke(((GamePanel) sp[1]).board(), pc.hex);
          System.out.println("hover: " + html.replaceAll("<[^>]+>", " | "));
          JLabel lab = new JLabel(html); lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc)); lab.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
          Dimension ps = lab.getPreferredSize(); lab.setSize(ps);
          BufferedImage im = new BufferedImage(ps.width, ps.height, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); lab.printAll(gr); gr.dispose();
          ImageIO.write(im, "png", new File(out + "/cardlog_tac_hover.png"));
          // the log: on until the other side answers (a retreat, a battle back); the lines since its last action banded
          for (int j = 0; j < 200 && g.decision() != null && (g.decision().side == null || g.decision().side == g.active()); j++) RandomPlayer.step(g, r);
          logShot(sp, out + "/cardlog_log_bands.png");
          for (int j = 0; j < 400 && g.decision() != null && g.decision().kind != Decision.Kind.PLAY_CARD; j++) RandomPlayer.step(g, r);
          logShot(sp, out + "/cardlog_log_turn.png");
          return;
        }
        RandomPlayer.step(g, r);
      }
    }
    System.out.println("no Tactician card found");
  }
}
