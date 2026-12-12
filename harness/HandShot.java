// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.ui.*;
import java.util.List;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;
/**
 * The hands headless (#hand-cards, Mark, 10 Nov 2026): a GMT-deck Rolica played at random to a move or combat with a
 * unit selected that a Tactician card can go on, then the panel in each hand layout at 1440x875 and the hand and Courier
 * Rack windows at several sizes. Run after tools/dev_build.sh, from the repo root with art/ in place:
 *   javac -cp "build/mod:$V/*" -d /tmp/hs harness/HandShot.java
 *   xvfb-run -a java -cp "/tmp/hs:build/mod:$V/*" HandShot shots [seed]
 */
public class HandShot {
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    long seed = a.length > 1 ? Long.parseLong(a[1]) : 1;
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Game g = null; Integer sel = null;
    for (long sd = seed; sd < seed + 200 && sel == null; sd++) {
      g = new Game(Scenario.parse(Scenario.ROLICA), new Random(sd)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
      Random r = new Random(sd);
      for (int i = 0; i < 4000 && sel == null && g.decision() != null && g.decision().kind != Decision.Kind.GAME_OVER; i++) {
        Decision d = g.decision();
        if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && d.side != null && g.tacticianHand(d.side).size() >= 3)
          for (int id : d.pieces) { Piece p = g.piece(id); if (p != null && !p.gone && p.hex != null && !g.tacInPlace(d.side, p).isEmpty() && g.tacInPlace(d.side, p).size() < g.tacticianHand(d.side).size()) { sel = id; break; } }
        if (sel == null) RandomPlayer.step(g, r);
      }
    }
    if (sel == null) { System.out.println("no state found"); System.exit(1); }
    System.out.println("state: " + g.decision().kind + " " + g.decision().side + " tac " + g.tacticianHand(g.decision().side) + " on " + sel + " -> " + g.tacInPlace(g.decision().side, g.piece(sel)));
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g);
    GamePanel p = new GamePanel(s);
    Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
    Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(p, -1);
    Field sf = BoardCanvas.class.getDeclaredField("selected"); sf.setAccessible(true); sf.set(p.board(), sel);
    Method snap = Standalone.class.getDeclaredMethod("snap", Standalone.class, String.class); snap.setAccessible(true);
    System.setProperty("ccnue.w", "1440"); System.setProperty("ccnue.h", "875");
    Method ph = GamePanel.class.getDeclaredMethod("placeHands"); ph.setAccessible(true);
    for (String m : new String[] { "COLUMN", "ROWS", "BAND" }) {
      ViewOptions.setHandLayout(m); p.refresh(); ph.invoke(p);
      snap.invoke(null, s, out + "/panel_" + m.toLowerCase() + ".png");
    }
    // the hand and the Courier Rack in windows of their own: the bars painted at each size
    Class<?> hb = Class.forName("ccnue.ui.GamePanel$HandBar");
    Constructor<?> hk = hb.getDeclaredConstructor(GamePanel.class, int.class); hk.setAccessible(true);
    int[][] sizes = { { 720, 170 }, { 1100, 150 }, { 300, 520 }, { 220, 90 }, { 1400, 520 }, { 560, 330 } };
    String[] names = { "default", "wide_short", "tall_narrow", "tiny", "large", "medium" };
    for (int i = 0; i < sizes.length; i++) shot((JComponent) hk.newInstance(p, 5), sizes[i][0], sizes[i][1], out + "/win5_" + names[i] + ".png");
    // the flash: painted with no unit selected, then with the unit selected (the card is offered: it begins to flash),
    // then at the top of the first pulse; in the hand's window and in a row along the battlefield
    for (int role : new int[] { 5, 1 }) {
      JComponent bar = (JComponent) hk.newInstance(p, role);
      int w = role == 5 ? 720 : 1100, h = role == 5 ? 220 : 112;
      sf.set(p.board(), null); shot(bar, w, h, null);
      sf.set(p.board(), sel); shot(bar, w, h, null);
      Thread.sleep(150); shot(bar, w, h, out + "/flash" + role + "_peak.png");
      Thread.sleep(1000); shot(bar, w, h, out + "/flash" + role + "_after.png");
    }
    privacyCheck(g, sel, hk, out);
    // the Courier Rack window: an EPIC game played on until the rack holds cards
    Game e = null;
    for (String t : Scenario.builtIn()) if (t.contains("EPIC01")) { e = new Game(Scenario.parse(t), new Random(seed)); break; }
    if (e != null) {
      e.start(); Random r = new Random(seed);
      for (int i = 0; i < 3000 && e.rack().size() < 3 && e.decision() != null && e.decision().kind != Decision.Kind.GAME_OVER; i++) RandomPlayer.step(e, r);
      System.out.println("rack: " + e.rack() + " slots " + e.rackSlots());
      Standalone s2 = k.newInstance(e); GamePanel p2 = new GamePanel(s2); f.set(s2, p2); ts.setInt(p2, -1); p2.refresh();
      for (int i = 0; i < sizes.length; i++) shot((JComponent) hk.newInstance(p2, 6), sizes[i][0], sizes[i][1] - 26, out + "/win6_" + names[i] + ".png");
      ViewOptions.setHandLayout("BAND"); p2.refresh(); ph.invoke(p2);
      snap.invoke(null, s2, out + "/panel_epic_band.png");
    }
    System.exit(0);
  }
  /** A viewer: the sides he may act for, and whether he is an observer or replaying a log. */
  static final class View implements Controller {
    final Game g; final Set<Side> acts; final boolean observer, replay;
    View(Game g, Set<Side> acts, boolean observer, boolean replay) { this.g = g; this.acts = acts; this.observer = observer; this.replay = replay; }
    @Override public Game game() { return g; }
    @Override public boolean canAct(Side s) { return acts.contains(s); }
    @Override public Side viewSide() { return acts.size() == 1 ? acts.iterator().next() : g.decision().side; }
    @Override public void act(Action a) { }
    @Override public void requestUndo() { }
    @Override public void requestOverride(Action a) { }
    @Override public boolean isHotSeat() { return acts.size() == 2; }
    @Override public boolean isObserver() { return observer; }
    @Override public boolean replayingLog() { return replay; }
    @Override public Side playerSide() { return acts.size() == 1 ? acts.iterator().next() : null; }
  }
  /**
   * The offer cues (offset, gold bar, gold edge, dimming, flash) are the holder's alone (Mark, 10 Nov 2026): never on a
   * hand the viewer does not hold, sees face down, or that is not on its own decision. The opponent is given the very
   * card offered to the side deciding, so a cue keyed by the card's name would show on his hand. Each view paints each
   * hand in the column, both rows and the hand's window; a cue is a card offered (the bar's record, which drives the
   * flash), a card out of line with the others, or the cue gold. A control (the decider's own hand) must show cues.
   */
  @SuppressWarnings("unchecked")
  static void privacyCheck(Game g, int sel, Constructor<?> hk, String out) throws Exception {
    Side D = g.decision().side, O = D == Side.TOP ? Side.BOTTOM : Side.TOP;
    String o0 = g.tacInPlace(D, g.piece(sel)).get(0); String name = o0.split(":")[1].split("@")[0];
    Field th = Game.class.getDeclaredField("tacHands"); th.setAccessible(true);
    Field tw = Game.class.getDeclaredField("tacOwner"); tw.setAccessible(true);
    ((Map<Side, List<Tactician>>) th.get(g)).get(O).add(Tactician.valueOf(name));
    ((Map<Side, List<String>>) tw.get(g)).get(O).add("CIC");
    Field sf = BoardCanvas.class.getDeclaredField("selected"); sf.setAccessible(true);
    Field pin = GamePanel.class.getDeclaredField("pinnedHand"); pin.setAccessible(true);
    Field pinT = GamePanel.class.getDeclaredField("pinnedTurn"); pinT.setAccessible(true);
    Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true);
    Class<?> hb = hk.getDeclaringClass();
    Field offerNow = hb.getDeclaredField("offerNow"); offerNow.setAccessible(true);
    Field rects = hb.getDeclaredField("rects"); rects.setAccessible(true);
    Field onRack = hb.getDeclaredField("onRack"); onRack.setAccessible(true);
    Object[][] views = {   // name, sides acting, observer, replay, SOLO_SHOW_HANDS, hand shown, cues expected
      { "opponent-sees-decider", EnumSet.of(O), false, false, false, D, false },
      { "opponent-own-hand", EnumSet.of(O), false, false, false, O, false },
      { "solo-shown-other-hand", EnumSet.of(D, O), false, false, true, O, false },
      { "solo-other-hand", EnumSet.of(D, O), false, false, false, O, false },
      { "observer-decider", EnumSet.noneOf(Side.class), true, false, false, D, false },
      { "observer-opponent", EnumSet.noneOf(Side.class), true, false, false, O, false },
      { "replay-decider", EnumSet.of(O), false, true, false, D, false },
      { "control-own-hand", EnumSet.of(D), false, false, false, D, true },
      { "control-solo-shown", EnumSet.of(D, O), false, false, true, D, true },
    };
    int fails = 0;
    for (Object[] v : views) {
      ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, (Boolean) v[4]);
      GamePanel p = new GamePanel(new View(g, (Set<Side>) v[1], (Boolean) v[2], (Boolean) v[3]));
      ts.setInt(p, -1); p.refresh(); sf.set(p.board(), sel);
      boolean any = false;
      for (int role : new int[] { 0, 1, 2, 5 }) {
        pin.set(p, v[5]); pinT.setInt(p, g.turnNumber());
        JComponent bar = (JComponent) hk.newInstance(p, role);
        int w = role == 0 ? 120 : 1100, h = role == 0 ? 860 : role == 5 ? 220 : 112;
        shot(bar, w, h, null); sf.set(p.board(), sel);   // twice: the second paint is the one a flash would show in
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); bar.printAll(gr); gr.dispose();
        boolean offered = !((Set<?>) offerNow.get(bar)).isEmpty();
        Set<Integer> line = new HashSet<>(); List<Rectangle> rs = (List<Rectangle>) rects.get(bar); List<Boolean> rk = (List<Boolean>) onRack.get(bar);
        for (int i = 0; i < rs.size(); i++) if (!rk.get(i)) line.add(role == 0 ? rs.get(i).x : rs.get(i).y);
        int gold = 0; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if ((im.getRGB(x, y) & 0xffffff) == 0xd9a520) gold++;
        boolean cue = offered || line.size() > 1 || gold > 0;
        any |= cue;
        if (cue && !(Boolean) v[6]) { fails++; System.out.println("LEAK " + v[0] + " role " + role + ": offered " + offerNow.get(bar) + ", out of line " + (line.size() > 1) + ", gold px " + gold); ImageIO.write(im, "png", new File(out + "/leak_" + v[0] + "_" + role + ".png")); }
      }
      if ((Boolean) v[6] && !any) { fails++; System.out.println("CONTROL FAILED " + v[0] + ": no cue on the decider's own hand"); }
      System.out.println("view " + v[0] + ": " + (any ? "cues" : "no cues"));
    }
    ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, false);
    System.out.println(fails == 0 ? "PRIVACY OK" : "PRIVACY FAILED " + fails);
    if (fails > 0) System.exit(1);
  }
  static void shot(JComponent bar, int w, int h, String file) throws Exception {
    bar.setSize(w, h);
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); bar.printAll(gr); gr.dispose();
    if (file != null) ImageIO.write(im, "png", new File(file));
  }
}
