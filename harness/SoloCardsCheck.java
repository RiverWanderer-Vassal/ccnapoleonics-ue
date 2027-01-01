// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.util.*;

/**
 * Auto discard of the Command cards played to the table (Mark, 11 Nov 2026), headless, on the card clock
 * (CardPlays.clock). This screen plays the bottom side; the other side's moves come from a random player.
 * <ul>
 * <li>The rule ({@link Controller#soloScreen}): both sides here, or against the computer with nobody else seated.</li>
 * <li>Against the computer (a standard scenario and an EPIC one): every card played lands and goes by itself, after
 *     the turn's cards are all played; they go in the order they landed, one after another, each held at least HOLD_MS;
 *     in EPIC the Courier Rack card lands beside the first and both are on the table together.</li>
 * <li>A two-player game (another person plays the other side): no card goes by itself; a landed card waits for its click
 *     (or for the next card or turn), however long.</li>
 * </ul>
 * Run after tools/dev_build.sh, from the repo root:
 *   javac -cp "build/mod:$V/*" -d /tmp/scc harness/SoloCardsCheck.java
 *   java -Djava.awt.headless=true -Dccnue.art=art -cp "/tmp/scc:build/mod:$V/*" ccnue.ui.SoloCardsCheck
 * (art/ is needed: a card with no face is not landed. Expect ALL OK.)
 */
public final class SoloCardsCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  /** This screen's seat: the bottom side; {@code solo} says whether the other side is the computer's. */
  static final class Seat implements Controller {
    final Game g; final boolean solo;
    Seat(Game g, boolean solo) { this.g = g; this.solo = solo; }
    @Override public Game game() { return g; }
    @Override public boolean canAct(Side s) { return s == Side.BOTTOM; }
    @Override public Side viewSide() { return Side.BOTTOM; }
    @Override public void act(Action a) { g.apply(a); }
    @Override public void requestUndo() { }
    @Override public void requestOverride(Action a) { }
    @Override public boolean isHotSeat() { return false; }
    @Override public Side playerSide() { return Side.BOTTOM; }
    @Override public boolean soloScreen() { return Controller.soloScreen(false, Side.BOTTOM, solo ? Side.TOP : null, false); }
  }

  public static void main(String[] a) throws Exception {
    javax.swing.SwingUtilities.invokeAndWait(() -> { try { run(); } catch (Throwable t) { t.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));   // (the art folder by default, as Standalone)
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true); ViewOptions.setQuiet(ViewOptions.Opt.SOLO_AUTO_DISCARD, true);

    // ---- the rule
    check(Controller.soloScreen(true, null, null, false), "rule: both sides on this screen (solo, hot-seat)");
    check(Controller.soloScreen(false, Side.BOTTOM, Side.TOP, false), "rule: one side against the computer");
    check(!Controller.soloScreen(false, Side.BOTTOM, null, false), "rule: not against another player");
    check(!Controller.soloScreen(false, Side.BOTTOM, Side.TOP, true), "rule: not with another person seated (a partner against the computer)");
    check(!Controller.soloScreen(true, null, null, true), "rule: not when others hold seats");
    check(!Controller.soloScreen(false, null, null, false), "rule: not an observer");

    // ---- against the computer
    for (String code : new String[] { "MB02", "EPIC01" }) {
      Run r = play(code, true, 60);
      check(r.cards >= 6, code + " vs computer: cards landed " + r.cards);
      check(r.allAuto, code + " vs computer: every card goes by itself");
      check(r.notGone == 0, code + " vs computer: every card has gone (" + r.notGone + " left)");
      check(r.inOrder, code + " vs computer: they go in the order they landed (" + r.order + ")");
      check(r.oneAfterAnother, code + " vs computer: one after another (each when the one before has gone)");
      check(r.minHeld >= CardPlays.FLY_MS + CardPlays.HOLD_MS, code + " vs computer: each held to be read (least " + r.minHeld + " ms from its play)");
      check(r.goneWhilePlaying == 0, code + " vs computer: none goes while the turn's cards are being played (" + r.goneWhilePlaying + ")");
      check(r.bothSides, code + " vs computer: the computer's cards and the player's");
      check(r.pastTurn == 0, code + " vs computer: no card stays past its turn's end (Mark, 31 Dec 2026) (" + r.pastTurn + ")");
      if (code.startsWith("EPIC")) check(r.together >= 3, code + " vs computer: the Courier Rack card lands beside the first, both on the table together (" + r.together + " turns)");
    }

    // ---- two people
    for (String code : new String[] { "MB02", "EPIC01" }) {
      Run r = play(code, false, 30);
      check(r.cards >= 4, code + " two players: cards landed " + r.cards);
      check(r.noneAuto, code + " two players: the other player's card never goes by itself (this player's own does: Mark, 16 Nov 2026)");
      check(r.pastTurn == 0, code + " two players: no card stays past its turn's end (Mark, 31 Dec 2026) (" + r.pastTurn + ")");
      check(r.waited, code + " two players: a landed card waits for its click (still there " + (WAIT_MS / 1000) + " s on)");
      check(r.caption, code + " two players: it shows how to put it away");
    }
  }

  static final long STEP_MS = 1200, TICK = 25, WAIT_MS = 15000;

  static final class Run {
    int cards, notGone, goneWhilePlaying, together, pastTurn; boolean allAuto = true, noneAuto = true, inOrder = true, oneAfterAnother = true, bothSides, waited, caption;
    long minHeld = Long.MAX_VALUE; String order = "";
  }

  static Run play(String code, boolean solo, int turns) {
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) sc = s; }
    Game g = new Game(sc, new Random(5)); g.start();
    Seat seat = new Seat(g, solo);
    GamePanel panel = new GamePanel(seat);
    CardPlays cp = panel.board.plays;
    long t = 1_000_000; CardPlays.clock = t;
    cp.update(g, false);
    Random rnd = new Random(9);
    Run r = new Run();
    List<CardPlays.Play> arrived = new ArrayList<>();
    Map<CardPlays.Play, Long> gone = new IdentityHashMap<>();
    Set<Side> sides = EnumSet.noneOf(Side.class);
    Map<CardPlays.Play, Integer> turnOf = new IdentityHashMap<>();
    Set<CardPlays.Play> byTurnEnd = Collections.newSetFromMap(new IdentityHashMap<>());
    int startTurn = g.turn();
    boolean waitTested = false;
    for (int i = 0; i < 20000 && g.winner() == null && g.turn() - startTurn < turns; i++) {
      RandomPlayer.step(g, rnd);
      cp.update(g, false);
      for (CardPlays.Play p : cp.plays) if (p.command && !arrived.contains(p)) { arrived.add(p); turnOf.put(p, g.turn()); sides.add(p.side); if (p.auto) { if (p.side == Side.TOP) r.noneAuto = false; } else r.allAuto = false; }
      // a turn's end sends every card off, on every screen (Mark, 31 Dec 2026); the computer waits for its card first in
      // the module (ComputerSeat.CARD_WAIT_MS), which this loop does not: those cards are not held to be read here
      for (CardPlays.Play p : cp.plays) if (p.command && p.offAt > 0 && !gone.containsKey(p)) { gone.put(p, p.offAt); byTurnEnd.add(p); }   // (sent off by the game, not by its clock: a step that played it may end the turn too)
      for (CardPlays.Play p : cp.plays) if (p.command && p.offAt == 0 && turnOf.get(p) != null && turnOf.get(p) != g.turn()) r.pastTurn++;
      int landed = 0, thisTurn = 0; for (CardPlays.Play p : cp.plays) if (p.command && p.offAt == 0) { landed++; if (turnOf.get(p) != null && turnOf.get(p) == g.turn()) thisTurn++; }
      if (thisTurn >= 2) r.together++;   // (EPIC: both cards are given their sections as they are played, so "while the cards are being played" is over at once)
      // two people: a card on the table is still there long after, with nothing played
      int theirs = 0; for (CardPlays.Play p : cp.plays) if (p.command && p.offAt == 0 && p.side == Side.TOP) theirs++;
      if (!solo && !waitTested && theirs > 0 && !g.cardsBeingPlayed()) {
        waitTested = true;
        List<CardPlays.Play> was = new ArrayList<>(); for (CardPlays.Play p : cp.plays) if (p.command && p.offAt == 0 && p.side == Side.TOP) was.add(p);
        for (long w = 0; w < WAIT_MS; w += TICK) { t += TICK; CardPlays.clock = t; cp.tick(); }
        boolean all = true; for (CardPlays.Play p : was) if (!cp.plays.contains(p) || p.offAt != 0) all = false;
        r.waited = all;
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(1440, 875, java.awt.image.BufferedImage.TYPE_INT_RGB);
        panel.board.setSize(1200, 800);
        java.awt.Graphics2D gr = im.createGraphics(); cp.paint(gr); gr.dispose();
        r.caption = !was.isEmpty() && !was.get(0).auto;
      }
      // the time to the next step (the computer's pace), card clock ticking
      for (long w = 0; w < STEP_MS; w += TICK) {
        t += TICK; CardPlays.clock = t;
        for (CardPlays.Play p : cp.plays) if (p.command && p.offAt == 0 && p.autoOffAt > 0 && t >= p.autoOffAt && g.cardsBeingPlayed() && turnOf.get(p) == g.turn()) r.goneWhilePlaying++;
        cp.tick();
        for (CardPlays.Play p : cp.plays) if (p.offAt > 0 && !gone.containsKey(p)) gone.put(p, p.offAt);
      }
    }
    // let the last ones go
    if (solo) for (long w = 0; w < 20000; w += TICK) { t += TICK; CardPlays.clock = t; cp.release(t); cp.tick(); for (CardPlays.Play p : cp.plays) if (p.offAt > 0 && !gone.containsKey(p)) gone.put(p, p.offAt); }
    r.cards = arrived.size(); r.bothSides = sides.size() == 2;
    long prev = -1; StringBuilder ord = new StringBuilder();
    for (CardPlays.Play p : arrived) {
      Long at = gone.get(p);
      if (at == null) { if (solo) r.notGone++; continue; }
      if (ord.length() < 120) ord.append(p.card).append(' ');
      if (prev >= 0 && at < prev) r.inOrder = false;
      if (prev >= 0 && at - prev < CardPlays.OFF_MS - TICK) r.oneAfterAnother = false;
      if (!byTurnEnd.contains(p)) r.minHeld = Math.min(r.minHeld, at - p.t0);
      prev = at;
    }
    r.order = ord.toString().trim();
    CardPlays.clock = 0;
    return r;
  }
}
