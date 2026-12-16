// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.Hex;
import java.util.*;
import javax.swing.*;

/**
 * The board never runs ahead of the game (core standard, Mark 25 Nov 2026: "a unit highlight going grey before the combat has
 * completely finished - including animations"; "hits applied before dice rolling"). Random games, dice thrown on the
 * battlefield, animation on, in real time; after every step that rolled:
 * - a block lost to a roll is still drawn in its unit, and does not fall, until that roll's dice have settled;
 * - the attack keeps its outlines (attacker, target) while the battle is being shown;
 * - a choice that follows the dice (flags, a retreat, a leader check, battle back) waits, and its prompt does not tell the
 *   result meanwhile;
 * - a banner won or lost is counted on the bars only once its cause has been shown;
 * - the battle log shows none of the step's lines until its dice have landed, then all of them;
 * - a unit's hover card tells the strength the board draws, not the strength the dice have not yet taken.
 * Then once the board has shown everything it must match the game exactly.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/VisualSyncCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "/tmp/h:build/mod:$V/*" ccnue.ui.VisualSyncCheck [rolled steps, default 40]
 */
public final class VisualSyncCheck {
  static int rolled, held, outlines, prompts, banners, settled, logHeld, cards, ghosts, lastBlock;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
    ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, true);
    ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true);
    int want = a.length > 0 ? Integer.parseInt(a[0]) : 40;
    long seed = 3;
    while (rolled < want && seed < 40) run(seed++, want);
    int direct = rolled;
    for (long qs = 41; rolled - direct < want / 2 && qs < 60; qs++) runQueued(qs, want / 2 - (rolled - direct));
    System.out.println("INTAKES: " + queued + " steps through the module's queue (" + bursts + " bursts from the other player, " + logSteps + " log steps, " + botSteps + " computer steps, " + flushes + " clicks that applied what waited, " + brisk + " times at the brisk pace; " + beatCount + " beats recorded, none before its cause)");
    System.out.println("VISUAL SYNC: " + rolled + " steps that rolled, " + held + " hits held until their dice landed, " + outlines + " attacks kept their outlines, "
        + prompts + " choices waited, " + banners + " banner changes waited, " + logHeld + " battle log steps waited, " + cards + " hover cards told the strength drawn, " + ghosts + " units or Leaders gone stood until their dice landed (" + lastBlock + " units with only the blocks still to fall), " + settled + " steps caught up exactly");
    if (rolled == 0 || held == 0 || logHeld == 0 || cards == 0 || outlines == 0 || settled == 0 || ghosts == 0 || lastBlock == 0 || queued == 0 || bursts == 0 || flushes == 0) { System.out.println("FAIL too few cases"); System.exit(1); }
    System.out.println("VISUAL SYNC OK");
    System.exit(0);
  }

  static void run(long seed, int want) throws Exception {
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p); g.start(); p.refresh();
      h[0] = g; h[1] = p;
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; BoardCanvas b = p.board();
    Random r = new Random(seed * 7);
    for (int step = 0; step < 3000 && g.phase() != Game.Phase.OVER && rolled < want; step++) {
      waitIdle(b);
      boolean[] rolledNow = new boolean[1];
      SwingUtilities.invokeAndWait(() -> {
        Action ra; try { ra = RandomPlayer.choose(g, r); } catch (RuntimeException e) { return; }
        if (ra == null) return;
        rolledNow[0] = applyAndCheck(g, p, b, ra);
      });
      if (!rolledNow[0]) continue;
      waitIdle(b);
      Thread.sleep(400);   // the banner flash's own timer
      SwingUtilities.invokeAndWait(() -> checkSettled(g, p, b));
    }
  }
  /** Applies one step as the table does (the game, then the panel's refresh) and checks the board holds what its dice have
   *  not yet shown. True when the step rolled. On the event thread. */
  static boolean applyAndCheck(Game g, GamePanel p, BoardCanvas b, Action ra) {
        Map<Integer, Integer> before = new HashMap<>();
        for (Piece q : g.pieces()) if (!q.isLeader()) before.put(q.id, q.gone ? 0 : b.shownBlocks(q));
        Map<Integer, Hex> at0 = new HashMap<>(); for (Piece q : g.pieces()) if (!q.gone && q.hex != null) at0.put(q.id, q.hex);
        int r0 = g.rolls.size(), hs0 = g.historySize();
        int[] vb = { g.banners(Side.TOP), g.banners(Side.BOTTOM) };
        try { g.apply(ra); } catch (RuntimeException e) { return false; }
        p.refresh();
        if (g.rolls.size() == r0 || g.historySize() - hs0 > 1 || b.trayStart <= 0) return false;
        rolled++;
        long now = System.currentTimeMillis();
        for (Piece q : g.pieces()) {
          if (q.isLeader() || q.gone || !before.containsKey(q.id)) continue;
          int was = before.get(q.id);
          if (q.blocks >= was) continue;
          boolean byRoll = false; long settle = Long.MAX_VALUE;
          for (int i = r0; i < g.rolls.size(); i++) if (g.rolls.get(i).targetId == q.id) { byRoll = true; settle = Math.min(settle, b.trayStart + (long) (i - b.trayFrom) * b.rollStepMs() + BoardCanvas.settleMs(g.rolls.get(i), i)); }
          if (!byRoll || settle <= now + 50) continue;
          check(b.shownBlocks(q) > q.blocks, "step " + g.historySize() + ": " + q + " drawn with its hits off while its dice are still landing (" + b.shownBlocks(q) + " shown, had " + was + ")");
          long[] falls = b.held.get(q.id);
          if (falls != null) for (long f : falls) check(f >= settle - 1, "step " + g.historySize() + ": a block of " + q + " falls " + (settle - f) + " ms before its dice have settled");
          held++;
          String card = b.hoverHtml(q.hex), shownCard = MiniAid.unit(g, b.shown(q), true), realCard = MiniAid.unit(g, q, true);
          check(card != null && card.contains(shownCard), "step " + g.historySize() + ": the hover card of " + q + " does not tell the strength drawn");
          check(shownCard.equals(realCard) || !card.contains(realCard), "step " + g.historySize() + ": the hover card of " + q + " tells the hits before its dice have landed");
          check(b.hoverSig(g, q.hex).contains(":" + b.shownBlocks(q)), "step " + g.historySize() + ": the hover card's strength is not the board's");
          cards++;
        }
        // a unit eliminated or a Leader lost by the step's dice still stands where it stood until they have landed
        // (cause before effect, 14 Dec 2026, findings 4 and 7), and the board paints it
        for (Piece q : g.pieces()) {
          Hex h0 = at0.get(q.id); if (!q.gone || h0 == null || q.exited) continue;
          if (b.diceUntil() <= System.currentTimeMillis() + 50) continue;
          if (!q.isLeader() && (b.held.get(q.id) == null)) continue;   // lost otherwise than to the dice
          Piece gh = b.ghostAt(g, h0, q.isLeader());
          check(gh != null, "step " + g.historySize() + ": " + q + " gone from the board before its dice have landed");
          // the unit stands with the blocks still to fall, never more (Mark, Roliça 227d83, 15 Dec 2026: "two blocks show
          // when only 1 remains"): the board draws shownBlocks of the copy ghostAt returns
          if (gh != null && !q.isLeader()) {
            int left = 0; long tNow = Clock.now(); for (long f : b.held.get(q.id)) if (f > tNow) left++;
            check(b.shownBlocks(gh) == left, "step " + g.historySize() + ": " + q + " eliminated is drawn with " + b.shownBlocks(gh) + " blocks while " + left + " are still to fall");
            lastBlock++;
          }
          ghosts++;
        }
        { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), java.awt.image.BufferedImage.TYPE_INT_ARGB);
          java.awt.Graphics2D gi = im.createGraphics(); b.paint(gi); gi.dispose(); }
        if (b.busy()) {
          int first = -1; java.util.List<ccue.engine.Msg> l = g.logMsgs();
          for (int i = 0; i < l.size(); i++) if (g.logStep(i) >= hs0) { first = i; break; }
          if (first >= 0) { check(p.logShown <= first, "step " + g.historySize() + ": the battle log tells the step's result before its dice have landed (" + p.logShown + " lines shown, the step's start at " + first + ")"); logHeld++; }
        }
        if (CombatAnim.of(g, g.rolls.get(r0), b::centre) != null) { check(b.combatHeld(g) != null, "step " + g.historySize() + ": the attack's outlines were dropped at once"); outlines++; }
        Decision d = g.decision();
        if (d != null && BoardCanvas.HOLD_KINDS.contains(d.kind) && b.busy()) {
          check(b.holdPrompt(d), "step " + g.historySize() + ": " + d.kind + " offered before the dice landed");
          String shown = p.promptText.getText(), result = d.msg == null ? "" : I18n.r(g, d.msg);
          check(result.isEmpty() || !shown.contains(result), "step " + g.historySize() + ": the prompt tells the result before the dice landed: " + shown);
          prompts++;
        }
        for (Side sd : Side.values()) {
          int now2 = g.banners(sd), was2 = vb[sd == Side.TOP ? 0 : 1];
          if (now2 != was2 && b.busy()) { check(p.heldBanners(sd) == now2 - was2, "step " + g.historySize() + ": a banner change shown on the bar before its cause (" + p.heldBanners(sd) + ")"); banners++; }
        }
        return true;
  }
  /** Once the board has shown everything it matches the game exactly. On the event thread. */
  static void checkSettled(Game g, GamePanel p, BoardCanvas b) {
        for (Piece q : g.pieces()) if (!q.isLeader() && !q.gone) check(b.shownBlocks(q) == q.blocks, q + " drawn with " + b.shownBlocks(q) + " blocks after the dice were shown, has " + q.blocks);
        check(b.combatHeld(g) == null, "the attack's outlines still held after it was shown");
        for (Piece q : g.pieces()) if (q.gone && q.hex == null) for (Hex hx : g.board.allHexes()) if (b.ghostAt(g, hx, q.isLeader()) != null && b.ghostAt(g, hx, q.isLeader()).id == q.id) check(false, q + " still drawn after its dice were shown");
        for (Side sd : Side.values()) check(p.heldBanners(sd) == 0, "a banner change still waiting after its cause was shown");
        Decision d2 = g.decision(); check(d2 == null || !b.holdPrompt(d2), "a choice still held after the dice were shown");
        check(p.logShown == g.logMsgs().size(), "the battle log still holds " + (g.logMsgs().size() - p.logShown) + " lines after the dice were shown");
        settled++;
  }

  /**
   * Every intake through the queue the module uses (core's StepQueue with ShowSteps' gate, as CCNUEModule.receive): the other player's commands in
   * bursts, a log stepped through one by one, the computer player stepping once the board is idle, and this player's own
   * click, which first applies what waits. The steps are chosen on a copy of the game played ahead (same dice), offered
   * to the queue and applied to the table's game when it lets them: each is checked as above when applied, none may be
   * applied while the board still shows the one before (but a click's flush), and the copy and the table end equal.
   */
  static int beatCount, queued, bursts, flushes, botSteps, logSteps, brisk;
  static void runQueued(long seed, int want) throws Exception {
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed));
      Game ahead = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 875); Standalone.layout(p); g.start(); ahead.start(); p.refresh();
      h[0] = g; h[1] = p; h[2] = ahead;
    });
    Game g = (Game) h[0], ahead = (Game) h[2]; GamePanel p = (GamePanel) h[1]; BoardCanvas b = p.board();
    boolean[] flushing = { false };
    @SuppressWarnings("unchecked") ccue.show.StepQueue<Action>[] q = new ccue.show.StepQueue[1];
    // the beat recorder (core ccue.show.Beats): each step applied is a beat caused by the one before being shown; a
    // frame watcher marks a step shown once the board has taken it in and stopped showing it. A click applies what
    // waits on purpose, so its steps have no cause.
    ccue.show.Beats beats = new ccue.show.Beats(System::currentTimeMillis); beats.on = true;
    int[] lastApplied = { -1 }; boolean[] lastShown = { true };
    javax.swing.Timer frames = new javax.swing.Timer(20, e -> {
      if (!lastShown[0] && b.caughtUp() && !b.animating() && !Sounds.pending()) { beats.instant("s" + lastApplied[0] + ".shown", "s" + lastApplied[0] + ".applied"); lastShown[0] = true; }
    });
    SwingUtilities.invokeAndWait(() -> {
      q[0] = ShowSteps.queue(b::caughtUp, () -> b.animating() || Sounds.pending(), a -> {
        if (!flushing[0]) check(!b.animating(), "step " + g.historySize() + " applied from the queue while the board still showed the one before");
        int k = g.historySize();
        // this moment is a frame too: the step before, taken in and no longer shown, is shown now (the frame watcher may
        // not have run since the board finished)
        if (!lastShown[0] && b.caughtUp() && !b.animating() && !Sounds.pending()) { beats.instant("s" + lastApplied[0] + ".shown", "s" + lastApplied[0] + ".applied"); lastShown[0] = true; }
        beats.instant("s" + k + ".applied", flushing[0] || lastApplied[0] < 0 ? null : "s" + lastApplied[0] + ".shown");
        applyAndCheck(g, p, b, a);
        lastApplied[0] = k; lastShown[0] = false;
        queued++;
      }, System::currentTimeMillis);
      frames.start();
      BoardCanvas.stepsWaiting = q[0]::waiting;
    });
    Random r = new Random(seed * 11);
    int start = rolled;
    for (int round = 0; round < 400 && ahead.phase() != Game.Phase.OVER && rolled - start < want; round++) {
      int kind = r.nextInt(10);
      int[] n = { kind < 4 ? 1 + r.nextInt(5) : 1 };
      boolean bot = kind == 6 || kind == 7, click = kind == 8, log = kind < 6 && kind >= 4;
      if (bot) waitIdle(b);   // the computer player waits for the board (ComputerSeat)
      boolean[] over = { false };
      SwingUtilities.invokeAndWait(() -> {
        if (click) { flushing[0] = true; q[0].flush(); flushing[0] = false; flushes++; }
        for (int i = 0; i < n[0]; i++) {
          Action a; try { a = RandomPlayer.choose(ahead, r); } catch (RuntimeException e) { over[0] = true; return; }
          if (a == null) { over[0] = true; return; }
          try { ahead.apply(a); } catch (RuntimeException e) { over[0] = true; return; }
          if (click) { flushing[0] = true; int k = g.historySize(); beats.instant("s" + k + ".applied", null); applyAndCheck(g, p, b, a); lastApplied[0] = k; lastShown[0] = false; flushing[0] = false; continue; }
          q[0].offer(a);
        }
        if (n[0] > 1) bursts++;
        if (bot) botSteps++;
        if (log) logSteps++;
        if (BoardCanvas.brisk) brisk++;
      });
      if (over[0]) break;
      Thread.sleep(log ? 250 : 60 + r.nextInt(400));
    }
    long t0 = System.currentTimeMillis();
    while (System.currentTimeMillis() - t0 < 120000) {
      boolean[] w = new boolean[1]; SwingUtilities.invokeAndWait(() -> w[0] = q[0].waiting()); if (!w[0]) break; Thread.sleep(100);
    }
    waitIdle(b); Thread.sleep(400);
    SwingUtilities.invokeAndWait(() -> {
      check(!q[0].waiting(), "steps still waiting two minutes on");
      frames.stop();
      java.util.List<String> f = beats.faults(120);
      check(f.isEmpty(), "a step applied before the one before it was shown: " + (f.isEmpty() ? "" : f.get(0) + " (" + f.size() + " in all)"));
      beatCount += beats.all().size();
      check(g.encodedHistory().equals(ahead.encodedHistory()), "the table's game differs from the steps offered (order lost)");
      checkSettled(g, p, b);
      BoardCanvas.stepsWaiting = () -> false;
    });
  }

  static void waitIdle(BoardCanvas b) throws Exception {
    long t0 = System.currentTimeMillis();
    while (System.currentTimeMillis() - t0 < 15000) {
      boolean[] busy = new boolean[1];
      SwingUtilities.invokeAndWait(() -> busy[0] = b.busy());
      if (!busy[0]) return;
      Thread.sleep(60);
    }
    check(false, "the board still busy 15 s on");
  }
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); System.exit(1); } }
}
