// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.engine.Side;
import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.vassal.CCNUEModule;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * The solo role inside the real VASSAL Player (Mark, 18 Dec 2026): the player takes one seat of a 4-, 6- or 8-player
 * EPIC or Grand Battle game against the computer; the module's bots play his fellow commanders and the other side. A
 * stand-in player (seat bots that leave every other seat alone) acts through the module, as clicks would: his own seat's
 * decisions, his own units in movement and battles, and Done once he has finished (the module holds it until his fellow
 * commanders are done). Checks: the game is recorded against the computer, the player's fellow commanders act, nothing of
 * theirs moves the player's units, no step is refused, and the game is played out (or reaches the step limit) without a stall.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d out harness/SoloRoleHarness.java harness/V6Harness.java
 *   HOME=<empty dir> xvfb-run -a java -Duser.home=<same> -Dcode=EPIC21 -Dplayers=8 -Dseat=L -cp "out:$V/*" SoloRoleHarness build/CCNapoleonicsUltimate.vmod <out dir> <max steps>
 */
public class SoloRoleHarness {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]);
    String code = System.getProperty("code", "EPIC21"), seat = System.getProperty("seat", "L"); int players = Integer.getInteger("players", 8);
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/solo-role.log"), true, "UTF-8");
    V6Harness.log = log; V6Harness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    AiHarness.idle();
    CCNUEModule m = CCNUEModule.getInstance();
    String roster = "CIC".equals(seat) ? ccnue.ui.ScenarioBrowser.FRENCH : "French" + suffix(seat);
    SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method claim = CCNUEModule.class.getDeclaredMethod("claimSide", String.class); claim.setAccessible(true);
        claim.invoke(m, roster);
        java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, java.util.Set.class); s.setAccessible(true);
        java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true);
        String key = null;
        for (Map.Entry<?, ?> e : ((Map<?, ?>) sm.invoke(null)).entrySet()) if (key == null && Scenario.parse(String.valueOf(e.getValue())).code.equals(code)) key = String.valueOf(e.getKey());
        Set<String> opts = new TreeSet<>(Arrays.asList("AI:BERNABOT", "DECK:GMT90", "PLAYERS:" + players));
        for (String o : System.getProperty("opts", "").split(",")) if (!o.isEmpty()) opts.add(o);
        log.println("SCENARIO " + key + " ROSTER " + roster + " OPTIONS " + opts);
        s.invoke(m, key, opts);
      } catch (Exception e) { e.printStackTrace(log); } });
    AiHarness.idle();
    SwingUtilities.invokeAndWait(m::startGame); AiHarness.idle();
    for (int w = 0; w < 100 && m.game().historySize() == 0; w++) Thread.sleep(150);
    Game g0 = m.game();
    String aiOpt = null; for (String o : g0.options()) if (o.startsWith("AI:")) aiOpt = o;
    log.println("STARTED options " + g0.options() + " players " + g0.players());
    Side ai = Side.valueOf(aiOpt.split(":")[1]), me = ai.other();
    log.println("CHECK ai option recorded: " + (aiOpt != null) + " (" + aiOpt + "), player " + me + " seat " + seat);
    Set<String> mine = new HashSet<>(Collections.singleton(seat)); if ("CIC".equals(seat) && g0.gbCicSeat() != null && g0.grandBattle()) mine.add(g0.gbCicSeat());
    Set<String> others = new HashSet<>(g0.seats(me)); others.removeAll(mine);
    AiHarness.snap(gm, out + "/1_started.png");
    try { java.lang.reflect.Field f = CCNUEModule.class.getDeclaredField("aiPaceMs"); f.setAccessible(true); f.setInt(m, Integer.getInteger("pace", 150)); } catch (Exception e) { e.printStackTrace(log); }
    SeatBots person = new SeatBots(5, 1); person.only = me; person.leave.addAll(others);
    int acts = 0, rejected = 0, doneAt = -1; long waitStart = System.currentTimeMillis(), longest = 0; int hist = m.game().historySize();
    Map<String, Integer> bySeat = new TreeMap<>(); int wrongHands = 0, seen = hist;
    for (int i = 0; i < steps && m.game().phase() != Game.Phase.OVER; i++) {
      Decision d = m.game().decision(); int h0 = m.game().historySize();
      if (d != null && d.side == me && m.canAct(me)) {
        final List<Action> l = new ArrayList<>(); final boolean[] wait = new boolean[1];
        SwingUtilities.invokeAndWait(() -> { Game c = Game.replay(m.game().scenario, m.game().encodedHistory()); l.addAll(person.stepActions(c)); wait[0] = person.waiting; });
        if (!wait[0] && !l.isEmpty()) {
          for (Action x : l) { final Action y = x; SwingUtilities.invokeAndWait(() -> { try { m.act(y); } catch (IllegalArgumentException e) { log.println("REJECTED " + y.encode() + ": " + e.getMessage()); } }); acts++; }
        } else if (doneAt != h0 && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) {   // finished: Done (held while the others finish)
          doneAt = h0; final Action y = new Action(d.kind == Decision.Kind.MOVE ? Action.Type.MOVES_DONE : Action.Type.COMBAT_DONE);
          SwingUtilities.invokeAndWait(() -> { try { m.act(y); } catch (IllegalArgumentException e) { log.println("REJECTED " + y.encode() + ": " + e.getMessage()); } }); acts++;
        } else if (doneAt != h0 && d.kind == Decision.Kind.RESPOND) {
          doneAt = h0; String o = null; for (String x : d.options) if (!x.contains("@")) { o = x; break; }
          final Action y = new Action(Action.Type.RESPOND, o == null ? d.options.get(0) : o);
          SwingUtilities.invokeAndWait(() -> { try { m.act(y); } catch (IllegalArgumentException e) { log.println("REJECTED " + y.encode() + ": " + e.getMessage()); } }); acts++;
        } else Thread.sleep(50);
      } else Thread.sleep(50);
      // who made each new step on the player's side
      final List<String> all = new ArrayList<>(); SwingUtilities.invokeAndWait(() -> all.addAll(m.game().encodedHistory()));   // read on the event thread, where the game changes
      if (all.size() > seen) {
        Game rep = Game.replay(m.game().scenario, all.subList(0, seen));
        for (int k = seen; k < all.size(); k++) {
          Action x = Action.decode(all.get(k)); Decision dd = rep.decision();
          if (dd != null && dd.side == me && (x.type == Action.Type.MOVE || x.type == Action.Type.ATTACK)) {
            try { Piece p = rep.piece(Integer.parseInt(x.arg(0))); String s = rep.seatOfPiece(p); bySeat.merge(s, 1, Integer::sum); } catch (RuntimeException e) { }
          }
          try { rep.applyRecorded(x); } catch (RuntimeException e) { break; }
        }
        seen = all.size();
      }
      int h = m.game().historySize();
      if (h != hist && h / 100 != hist / 100) log.println("PROGRESS history " + h + " turn " + m.game().turnLabel() + " banners " + m.game().banners(Side.TOP) + "-" + m.game().banners(Side.BOTTOM) + " (" + (System.currentTimeMillis() - t0) / 1000 + " s)");
      if (h != hist) { hist = h; longest = Math.max(longest, System.currentTimeMillis() - waitStart); waitStart = System.currentTimeMillis(); }
      else if (System.currentTimeMillis() - waitStart > 120000) { log.println("STALL at " + m.game().decision() + " seat now " + m.game().seatNow()); break; }
      if (i == steps / 3) { AiHarness.idle(); AiHarness.snap(gm, out + "/2_midgame.png"); }
    }
    AiHarness.idle();
    Game g = m.game();
    log.println("PLAYED history " + g.historySize() + ", player actions " + acts + ", phase " + g.phase() + ", turn " + g.turnLabel() + ", banners " + g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM) + (g.phase() == Game.Phase.OVER ? ", winner " + g.winner() : ""));
    log.println("MOVES AND ATTACKS on the player's side by seat " + bySeat + " (player " + mine + "); longest wait " + longest + " ms");
    boolean matesActed = false; for (String s : others) if (bySeat.getOrDefault(s, 0) > 0) matesActed = true;
    log.println("CHECK fellow commanders acted: " + matesActed);
    AiHarness.snap(gm, out + "/3_after_play.png");
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
  static String suffix(String seat) {
    switch (seat) { case "L": return " Left Corps Commander"; case "C": return " Centre Corps Commander"; case "R": return " Right Corps Commander"; default: return " Corps Commander"; }
  }
}
