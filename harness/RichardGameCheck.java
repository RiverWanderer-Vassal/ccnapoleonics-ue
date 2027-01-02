// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccue.engine.Side;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * The #comments of Mark's MD15 game with Richard (Riclev, Allies v Mark, French; CCN UE 0.1.294, 1 Dec 2026, game d743bc;
 * harness/fixtures/MD15-Riclev-26120101.hist), checked on two screens, one for each player:
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/RichardGameCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.RichardGameCheck
 */
public final class RichardGameCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static MouseEvent click(JComponent on) { return new MouseEvent(on, MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, 1, false); }
  static List<String> hist() throws Exception {
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Riclev-26120101.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    return h;
  }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return Scenario.parse(t); throw new IllegalArgumentException(code); }

  /** One player's screen in a two-player online game: acts for one side only; what it sends to the other screen. */
  static final class Seat implements Controller {
    Game game; GamePanel panel; final Side side; Seat other;
    final List<Object[]> pendingSent = new ArrayList<>();
    Seat(Game g, Side s) { game = g; side = s; }
    @Override public Game game() { return game; }
    @Override public boolean canAct(Side s) { return s == side; }
    @Override public Side viewSide() { return side; }
    @Override public Side playerSide() { return side; }
    @Override public boolean isHotSeat() { return false; }
    @Override public boolean online() { return true; }
    @Override public boolean otherPlayerConnected() { return true; }
    @Override public void act(Action a) { game.apply(a); if (other != null) { other.game.applyRecorded(Action.decode(a.encode())); other.panel.refresh(); other.panel.board.repaint(); } }
    @Override public void requestUndo() { }
    @Override public void requestOverride(Action a) { }
    @Override public void sharePending(int history, Integer id, Board.Hex to) {
      pendingSent.add(new Object[] { history, id, to });
      if (other != null) other.panel.board.remotePending(history, id, to);
    }
  }
  static Seat[] table(List<String> h) {
    Scenario sc = scen("MD15");
    Seat fr = new Seat(Game.replay(sc, h), Side.BOTTOM), al = new Seat(Game.replay(sc, h), Side.TOP);
    Side french = null; for (Side s : Side.values()) if (fr.game.scenario.sideNation.get(s) == Types.Nation.FRENCH) french = s;
    fr = new Seat(fr.game, french); al = new Seat(al.game, french.other());
    fr.other = al; al.other = fr;
    for (Seat s : new Seat[] { fr, al }) { s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true; s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); }
    return new Seat[] { fr, al };
  }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); sync(); finishCount(); orders(); dice(); arrival(); handCards(); turned(); mixed(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  /** [t4.3.83], [t6.1.136]: a move shown on the mover's screen is shown on the other screen too, at once. */
  static void sync() throws Exception {
    List<String> h = hist();
    check(h.get(6).equals("MOVE|4|1,7"), "fixture: the French Horse Artillery's move to 1,7 at step 6");
    Seat[] t = table(h.subList(0, 6)); Seat fr = t[0], al = t[1];
    BoardCanvas fb = fr.panel.board, ab = al.panel.board;
    fb.selected = 4; fb.click(Board.parse("1,7"), click(fb));
    check(fb.hasTentative() && fr.game.historySize() == 6, "French screen: the Horse Artillery shown at 1,7, its move tentative");
    fb.sharePendingIfChanged(fr.game, fr.game.decision());
    check(!fr.pendingSent.isEmpty() && Integer.valueOf(4).equals(fr.pendingSent.get(fr.pendingSent.size() - 1)[1]), "  the tentative move is sent to the other screen");
    check(ab.remotePendingValid(al.game, al.game.decision()) && Board.parse("1,7").equals(ab.remotePendHex), "Allied screen: the Horse Artillery shown at 1,7 too, before the French player picks another unit");
    fb.sharePendingIfChanged(fr.game, fr.game.decision());
    int sent = fr.pendingSent.size();
    fb.sharePendingIfChanged(fr.game, fr.game.decision());
    check(fr.pendingSent.size() == sent, "  sent once, not on every repaint");
    fb.click(Board.parse("1,7").equals(fr.game.piece(4).hex) ? null : fr.game.piece(4).hex, click(fb));   // back to its own hex: the move taken back
    fb.sharePendingIfChanged(fr.game, fr.game.decision());
    check(!fb.hasTentative() && !ab.remotePendingValid(al.game, al.game.decision()), "the move taken back (a click on its own hex): gone from the Allied screen too");
    fb.selected = 4; fb.click(Board.parse("1,7"), click(fb)); fb.sharePendingIfChanged(fr.game, fr.game.decision());
    fb.commitPending(); fb.sharePendingIfChanged(fr.game, fr.game.decision());
    check(al.game.historySize() == 7 && al.game.piece(4).hex.equals(Board.parse("1,7")) && !ab.remotePendingValid(al.game, al.game.decision()), "the move made: both games at step 7, the Horse Artillery at 1,7 on both");
    check(Board.parse("1,7").equals(ab.lastPos.get(4)), "  the Allied screen does not march it there a second time");
  }

  /** [t4.3.83] "on his game the status claim a unit could yet be moved": the unit shown at its new hex has moved. */
  static void finishCount() throws Exception {
    List<String> h = hist();
    Seat[] t = table(h.subList(0, 6)); Seat fr = t[0]; BoardCanvas fb = fr.panel.board;
    fr.panel.refresh(); String before = finishText(fr.panel);
    fb.selected = 4; fb.click(Board.parse("1,7"), click(fb)); fr.panel.refresh();
    String after = finishText(fr.panel);
    check(before != null && after != null && !before.equals(after), "the finish button counts the tentatively moved unit as moved: \"" + before + "\" -> \"" + after + "\"");
  }
  static String finishText(GamePanel p) {
    String fin = I18n.t("ui.panel.finishMovement");
    for (java.awt.Component x : p.promptButtons.getComponents()) if (x instanceof JButton) { String l = GamePanel.label((JButton) x); if (l != null && l.startsWith(fin)) return l; }
    return null;
  }

  /** [t1.2.5] "Other player could not see ordered units": a tour still open on that screen no longer hides them. */
  static void orders() throws Exception {
    List<String> h = hist();
    Seat[] t = table(h.subList(0, 2)); Seat al = t[1];
    check(al.panel.board.hexStates(new ArrayList<>()).values().stream().filter(x -> x == BoardCanvas.UnitState.ORDERED).count() == 5, "Allied screen: the 5 French units ordered for them are outlined as ordered");
    check(!al.panel.board.tourHidesStates(), "  and stay outlined while the scenario tour is still open there");
    Seat[] t0 = table(h.subList(0, 1));
    check(t0[1].panel.board.tourHidesStates(), "  (before the first card: a tour step shows its own hexes alone, as before)");
  }

  /** [t1.1.18] "dice disappeared before allowing us to see it", [t2.1.38] "never automatically progress". */
  static void dice() throws Exception {
    List<String> h = hist();
    int tl = -1; for (int i = 0; i < h.size(); i++) if (h.get(i).startsWith("RESPOND|TIMELINE_ROLL")) { tl = i; break; }
    check(tl == 18, "fixture: the first timeline roll at step 18 (" + tl + ")");
    Seat[] t = table(h.subList(0, tl + 1)); Seat al = t[1]; BoardCanvas ab = al.panel.board;
    check(!ab.ownStepSince(al.game, tl), "the automatic timeline roll is not the player's own step: the French dice before it are not swept away");
    ab.trayStart = Clock.now(); ab.diceStep = al.game.historySize(); ab.diceTimeline = true; ab.diceTurnStart = al.game.turnRollStart;
    check(!ab.diceSeen(), "dice just thrown: not yet seen, so no automatic step replaces them");
    ab.trayStart = Clock.now() - 2200 - (long) ab.trayExtra() * BoardCanvas.rollStepMs() - BoardCanvas.DICE_SEEN_MS - 10;
    check(ab.diceSeen(), "  seen once landed and shown for " + BoardCanvas.DICE_SEEN_MS + " ms");
    Seat[] t2 = table(h.subList(0, tl + 2)); BoardCanvas b2 = t2[1].panel.board;   // the card played after the roll
    check(h.get(tl + 1).startsWith("PLAY_CARD"), "fixture: the Allied card played right after the roll");
    b2.diceStep = tl + 1; b2.diceTimeline = true; b2.diceTurnStart = t2[1].game.turnRollStart; b2.trayStart = Clock.now();
    check(b2.diceAlpha(t2[1].game) == 1f, "the timeline dice are still shown after the card is played (they used to go then)");
  }

  /** [t10.1.283] "Need more flexibility on placing Prussian": any unit or Blücher may be set up next, on any marked hex. */
  static void arrival() throws Exception {
    List<String> h = hist();
    check(h.get(279).equals("SELECT_HEX|13,5"), "fixture: the Prussians set up from step 279");
    Game g = Game.replay(scen("MD15"), h.subList(0, 279));
    List<Object[]> ch = g.arrivalChoices();
    StringBuilder kinds = new StringBuilder(); for (Object[] x : ch) kinds.append(x[2]).append(" x").append(x[1]).append("; ");
    check(ch.size() == 4, "4 kinds to choose from: " + kinds);
    Object[] blu = null, lc = null; for (Object[] x : ch) { if (!((String) x[2]).startsWith("unit.")) blu = x; else if (((String) x[2]).endsWith(".LC")) lc = x; }
    check(blu != null && lc != null, "  Blücher and the Light Cavalry among them");
    Board.Hex bh = g.arrivalHexes((Integer) blu[0]).get(0);
    g.apply(new Action(Action.Type.SELECT_HEX, bh.toString(), "ARRIVE:" + blu[0]));
    check(g.leaderAt(bh) != null && g.leaderAt(bh).name.startsWith("Bl"), "Blücher set up first, alone at " + bh);
    Board.Hex lh = null; for (Board.Hex x : g.arrivalHexes((Integer) lc[0])) if (!x.equals(bh)) { lh = x; break; }
    g.apply(new Action(Action.Type.SELECT_HEX, lh.toString(), "ARRIVE:" + lc[0]));
    check(g.unitAt(lh) != null && g.unitAt(lh).type.code.equals("LC"), "then a Light Cavalry unit at " + lh);
    int left = 0; for (Object[] x : g.arrivalChoices()) left += (Integer) x[1];
    check(left == 5, "5 still to set up (" + left + ")");
    boolean refused = false; try { g.apply(new Action(Action.Type.SELECT_HEX, "1,1", "ARRIVE:" + g.arrivalChoices().get(0)[0])); } catch (RuntimeException e) { refused = true; }
    check(refused, "a hex that is not marked is refused");
    Game old = Game.replay(scen("MD15"), h);
    check(old.historySize() == h.size() && old.winner() != null, "the whole game (old log, set up in the scenario's order) still replays to the French win");
    // on the screen: a button per kind, the board lights the hexes of the kind picked, a click sets it up there
    Seat[] t = table(h.subList(0, 279)); Seat al = t[1]; al.panel.refresh();
    int kindsShown = 0; for (java.awt.Component x : al.panel.promptButtons.getComponents()) if (x instanceof JButton) kindsShown++;
    check(kindsShown >= 4, "Allied screen: a button for each kind (" + kindsShown + " buttons)");
    al.panel.board.arrivalKind = (String) blu[2]; al.panel.refresh();
    check(al.panel.promptText.getText().contains((String) blu[2]), "  the prompt names Blücher once he is picked: " + al.panel.promptText.getText().replaceAll("<[^>]+>", " ").trim());
    al.panel.board.click(bh, click(al.panel.board));
    check(al.game.leaderAt(bh) != null, "  a click on a marked hex sets him up there");
  }

  /** Richard [t0.1.0] "Cards seem to have a limit to how big they show, regardless of how big I make the black box". */
  static void handCards() {
    check(GamePanel.HandBar.WIN_MAX_CH >= 560, "hand window cards may grow to the card art's own size (" + GamePanel.HandBar.WIN_MAX_CH + ")");
  }

  /** [t0.1.0] Mark: "Pointer is on top when it should be on bottom - orientate pointer with map"; Richard: "Need to ensure
   *  place move with the upturned map"; Mark: "placenames being in the wrong locations when viewed from the British player
   *  perspective". The place names were worked out once, before the Allied screen turned the battlefield, and kept. */
  static void turned() throws Exception {
    Seat[] t = table(hist().subList(0, 2)); BoardCanvas fb = t[0].panel.board, ab = t[1].panel.board;
    fb.setFlipped(false); ab.setFlipped(false);
    java.awt.Graphics2D gr = new java.awt.image.BufferedImage(10, 10, 2).createGraphics();
    Map<Board.Hex, java.awt.geom.Point2D> up = new HashMap<>(ab.namePlaces(gr));
    ab.setFlipped(true);
    Map<Board.Hex, java.awt.geom.Point2D> fl = ab.namePlaces(gr);
    int far = 0; for (Map.Entry<Board.Hex, java.awt.geom.Point2D> e : fl.entrySet()) if (e.getValue().distance(ab.centre(e.getKey())) > BoardCanvas.R * 2.5) far++;
    check(!fl.isEmpty() && far == 0 && !up.equals(fl), "turned battlefield: every place name (" + fl.size() + ") moves with its place (" + far + " left at the far end)");
    // the pointer: a point on the French screen lands on the same hex of the turned Allied screen
    for (GamePanel q : new GamePanel[] { t[0].panel, t[1].panel }) q.board.paint(new java.awt.image.BufferedImage(q.board.getWidth(), q.board.getHeight(), 2).createGraphics());
    int ok = 0, bad = 0;
    for (Board.Hex h : t[0].game.board.allHexes()) {
      java.awt.geom.Point2D c = fb.centre(h), sc = fb.toScreen(c.getX(), c.getY());
      double[] f = fb.toBoardFraction(new java.awt.Point((int) sc.getX(), (int) sc.getY())); if (f == null) continue;
      if (h.equals(ab.hexAt(ab.fromBoardFraction(f[0], f[1])))) ok++; else bad++;
    }
    check(ok > 100 && bad == 0, "the pointer on the French screen shows on the same hex of the turned Allied screen (" + ok + " hexes, " + bad + " wrong)");
  }

  /** Runs the events waiting on the event thread (called from it). */
  static void pump() {
    java.awt.SecondaryLoop loop = java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
    SwingUtilities.invokeLater(loop::exit); loop.enter();
  }

  /** Pointer between screens with different view settings (Mark, 5 Dec 2026, Halle: "reciprocal miscalculation"). */
  static void mixed() throws Exception {
    Seat[] t = table(hist().subList(0, 2)); BoardCanvas fb = t[0].panel.board, ab = t[1].panel.board;
    for (boolean ff : new boolean[] { false, true }) for (boolean ft : new boolean[] { false, true }) for (boolean at : new boolean[] { false, true }) for (boolean fbn : new boolean[] { false, true }) for (boolean abn : new boolean[] { false, true }) {
      fb.setFlipped(ff); ab.setFlipped(!ff);
      int ok = 0, bad = 0;
      for (Board.Hex h : t[0].game.board.allHexes()) {
        ViewOptions.setQuiet(ViewOptions.Opt.EDGE_BANNERS, fbn); fb.tiltPreview = ft;
        fb.paint(new java.awt.image.BufferedImage(fb.getWidth(), fb.getHeight(), 2).createGraphics());
        java.awt.geom.Point2D c = fb.centre(h), sc = fb.toScreen(c.getX(), c.getY());
        double[] f = fb.toBoardFraction(new java.awt.Point((int) sc.getX(), (int) sc.getY())); if (f == null) continue;
        ViewOptions.setQuiet(ViewOptions.Opt.EDGE_BANNERS, abn); ab.tiltPreview = at;
        ab.paint(new java.awt.image.BufferedImage(ab.getWidth(), ab.getHeight(), 2).createGraphics());
        // the pointer marks the ground: the hex under it on the board, not a piece standing over it from the hex in front
        // (since 0.1.548 hexAt means the piece drawn there on the tilted board, core PressCheck)
        java.awt.Point ap = ab.fromBoardFraction(f[0], f[1]);
        if (h.equals(ab.groundHex(ap.getX() + 0.5, ap.getY() + 0.5))) ok++; else bad++;
        pump();   // this runs on the event thread: let the tilted board's finished pictures land, or every paint orders
        // another and they pile up unread (over 4 GB by the end; tools/tests.txt runs with the default memory)
      }
      check(bad == 0, "pointer flipped=" + ff + " senderTilt=" + ft + " receiverTilt=" + at + " senderBand=" + fbn + " receiverBand=" + abn + ": " + ok + " ok, " + bad + " wrong");
    }
    fb.tiltPreview = false; ab.tiltPreview = false;
  }
}
