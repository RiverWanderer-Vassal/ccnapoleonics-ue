// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import java.awt.event.MouseEvent;
import java.util.*;

/**
 * Combined Arms clicks (Mark, 19 Nov 2026: "inconsistent with other combats and ... too long winded"): from real combat
 * phases, (1) attacker, ringed artillery, target: the melee goes ahead at once with Combined Arms; (2) attacker, target:
 * it attacks alone at once; (3) with Confirmed rolls, a click on the target's die is Ready only once the pointer has moved.
 * Mark, 1 Dec 2026: (4) a click anywhere on the target's hex is Ready, and tilted the die is clickable; (5) artillery
 * clicked after the attack is declared joins it, and clicked again leaves it; (6) the attacker clicked asks, and a yes
 * cancels the whole attack (a no leaves it); (7) tilted, the Leader check's die is clickable.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/CombinedArmsClicks.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.CombinedArmsClicks [seeds]
 */
public final class CombinedArmsClicks {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }

  static MouseEvent at(BoardCanvas b, Hex h, double dy) {
    java.awt.geom.Point2D c = b.centre(h);
    int x = (int) Math.round(b.ox + c.getX() * b.scale), y = (int) Math.round(b.oy + (c.getY() + dy) * b.scale);
    return new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1);
  }
  static void click(BoardCanvas b, Hex h) { b.click(h, at(b, h, 0)); }
  static int count(Game g, String key) { int n = 0; for (ccue.engine.Msg m : g.logMsgs()) if (key.equals(m.key)) n++; return n; }

  public static void main(String[] a) throws Exception {
    int seeds = a.length > 0 ? Integer.parseInt(a[0]) : 30;
    int ca = 0, alone = 0, ready = 0; final int[] drops = { 0 }, tacBack = { 0 }, adds = { 0 }, cancels = { 0 }, tiltDie = { 0 }, lcDie = { 0 };
    for (String text : Scenario.builtIn()) {
      Scenario sc0 = Scenario.parse(text);
      if (!sc0.collection.startsWith("Base Game")) continue;
      if (ca >= 8 && alone >= 4 && ready >= 4 && drops[0] >= 2) break;
      for (int seed = 1; seed <= seeds && (ca < 8 || alone < 4 || ready < 4 || drops[0] < 2); seed++) for (boolean confirm : new boolean[] { false, true }) {
        Set<String> opts = new HashSet<>(Collections.singleton("DECK:GMT90")); if (confirm) opts.add(Game.CONFIRM_ROLLS);
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(opts);
        Random r = new Random(seed * 7L);
        for (int step = 0; step < 1500 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          if (d != null && d.kind == Decision.Kind.LEADER_CHECK && lcDie[0] < 3) {   // tilted, the Leader check's die is clickable (Austerlitz [t2.5.71])
            final Decision fd = d;
            javax.swing.SwingUtilities.invokeAndWait(() -> {
              Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
              try { Standalone.snap(s, System.getProperty("java.io.tmpdir") + "/ca_clicks.png"); } catch (Exception e) { throw new RuntimeException(e); }
              BoardCanvas b = s.panel.board; if (b.holdPrompt(fd)) return;
              ViewOptions.setQuiet(ViewOptions.Opt.TILT, true);
              Hex lh = fd.hexes.get(0); java.awt.geom.Point2D c0 = b.centre(lh), sc = b.toScreen(c0.getX(), c0.getY()); int hits = 0;
              for (int dx = -90; dx <= 90; dx += 3) for (int dy = -120; dy <= 60; dy += 3)
                if (lh.equals(b.dieHexAt(new java.awt.Point((int) sc.getX() + dx, (int) sc.getY() + dy)))) hits++;
              ViewOptions.setQuiet(ViewOptions.Opt.TILT, false);
              check(hits > 20, "tilted: the Leader check's die can be clicked (" + hits + " points)");
              lcDie[0]++;
            });
          }
          if (d != null && d.kind == Decision.Kind.COMBAT) {
            Piece att = null; Hex tgt = null; Integer art = null;
            for (int id : d.pieces) { Piece p = g.piece(id); if (p.arm() == Arm.ARTILLERY) continue;
              for (Hex t : Combat.targets(g, p)) if (Board.distance(p.hex, t) == 1) { List<Integer> c = Combat.combinedArmsCandidates(g, p, t); if (!c.isEmpty()) { att = p; tgt = t; art = c.get(0); break; } }
              if (att != null) break; }
            if (att != null) {
              final Piece fa = att; final Hex ft = tgt; final Integer fart = art; final boolean[] wc = new boolean[] { (seed + step) % 3 != 2 }; final boolean withCa0 = wc[0]; final int fmode = (seed + step) % 3;
              final boolean conf = confirm;
              final int[] res = new int[1];
              javax.swing.SwingUtilities.invokeAndWait(() -> {
                Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
                try { Standalone.snap(s, System.getProperty("java.io.tmpdir") + "/ca_clicks.png"); } catch (Exception e) { throw new RuntimeException(e); }
                BoardCanvas b = s.panel.board;
                int before = count(g, "log.meleeAttackCA"), beforeAll = count(g, "log.meleeAttack");
                int hist = g.historySize();
                List<Integer> all = Combat.combinedArmsCandidates(g, fa, ft);
                int mode = fmode;   // 0 artillery first, 1 target first, 2 alone
                click(b, fa.hex);
                check(Objects.equals(b.selected, fa.id), "attacker selected " + fa);
                if (mode == 0) {
                  check(BoardCanvas.prePartners(g, fa, b.cacChosen).contains(fart), "artillery offered before the target");
                  click(b, g.piece(fart).hex);
                  check(b.cacChosen.contains(fart), "artillery chosen");
                  click(b, ft);
                  if (all.size() > 1) { check(g.historySize() == hist && ft.equals(b.pendingTarget), "more artillery could join: the target waits"); b.click(ft, at(b, ft, 0.3)); }
                } else if (mode == 1) {
                  click(b, ft);
                  check(g.historySize() == hist && ft.equals(b.pendingTarget), "target first: it waits for the artillery");
                  click(b, fa.hex);   // the attacker: cancels the set-up, keeps it selected
                  check(b.pendingTarget == null && b.cacChosen.isEmpty() && Objects.equals(b.selected, fa.id), "the attacker clicked: set-up cancelled");
                  click(b, ft); click(b, g.piece(fart).hex);
                  check(b.cacChosen.contains(fart), "artillery chosen after the target");
                  b.click(ft, at(b, ft, 0.3));
                } else {
                  click(b, ft);
                  check(g.historySize() == hist && ft.equals(b.pendingTarget), "artillery could join: the target waits");
                  b.click(ft, at(b, ft, 0.3));   // again: alone
                }
                boolean withCaNow = mode != 2;
                check(g.historySize() > hist, "the attack goes ahead (mode " + mode + ")");
                if (conf) {
                  Decision n = g.decision();
                  boolean asked = n != null && n.msg != null && "prompt.confirmAttack".equals(n.msg.key);
                  check(asked, "Confirmed rolls: Ready asked");
                  if (asked && withCaNow) {   // the artillery clicked again: out of the attack, Ready asked again
                    int hand0 = g.tacticianHand(fa.side).size(); boolean played = false; 
                    for (String o : n.options) { String[] q = GamePanel.bare(o).split(":"); if (q.length == 3 && !q[0].equals("DEFAULT") && q[2].equals(String.valueOf(fart))) {
                      try { s.act(new Action(Action.Type.RESPOND, o)); played = true; } catch (IllegalArgumentException ex) { }
                      break; } }
                    Decision nn = s.game.decision();
                    if (played && !(nn != null && nn.msg != null && "prompt.confirmAttack".equals(nn.msg.key))) played = false;   // the card asked more: not this check
                    else if (played) { n = nn; check(s.game.tacticianHand(fa.side).size() == hand0 - 1, "a Tactician card played on the artillery"); }
                    check(s.panel.droppablePartners(n).contains(fart), "the artillery can come out");
                    b.click(g.piece(fart).hex, at(b, g.piece(fart).hex, 0));
                    Game g2 = s.game;   // Undo replays the game into a new one
                    Object[] bip = g2.battleInProgress(); Decision n2 = g2.decision();
                    @SuppressWarnings("unchecked") List<Integer> cac = bip == null ? null : (List<Integer>) bip[2];
                    check(cac != null && !cac.contains(fart) && n2 != null && n2.msg != null && "prompt.confirmAttack".equals(n2.msg.key), "the artillery is out and Ready is asked again: " + cac);
                    drops[0]++;
                    if (played) { check(g2.tacticianHand(fa.side).size() == hand0, "the card played on it is back in the hand"); tacBack[0]++; }
                    // and clicked once more: back in the attack, Ready asked again
                    Decision n3 = g2.decision();
                    check(s.panel.addablePartners(n3).contains(fart), "the artillery can go back in: " + s.panel.addablePartners(n3));
                    b.click(g2.piece(fart).hex, at(b, g2.piece(fart).hex, 0));
                    Object[] bip3 = s.game.battleInProgress(); Decision n4 = s.game.decision();
                    @SuppressWarnings("unchecked") List<Integer> cac3 = bip3 == null ? null : (List<Integer>) bip3[2];
                    check(cac3 != null && cac3.contains(fart) && n4 != null && n4.msg != null && "prompt.confirmAttack".equals(n4.msg.key), "the artillery is back in and Ready is asked again: " + cac3);
                    adds[0]++;
                  }
                  if (asked && !withCaNow) {   // declared alone: the artillery clicked now joins it
                    check(s.panel.addablePartners(n).contains(fart), "after declaring alone, the artillery can join: " + s.panel.addablePartners(n));
                    b.click(g.piece(fart).hex, at(b, g.piece(fart).hex, 0));
                    Object[] bip = s.game.battleInProgress(); Decision n2 = s.game.decision();
                    @SuppressWarnings("unchecked") List<Integer> cac = bip == null ? null : (List<Integer>) bip[2];
                    check(cac != null && cac.contains(fart) && n2 != null && n2.msg != null && "prompt.confirmAttack".equals(n2.msg.key), "the artillery joined the attack declared alone: " + cac);
                    adds[0]++;
                  }
                  {   // tilted, the target's die claims its clicks (it stands up over the hex behind)
                    Game gt = s.game; Decision nt = gt.decision();
                    if (nt != null && nt.msg != null && "prompt.confirmAttack".equals(nt.msg.key)) {
                      ViewOptions.setQuiet(ViewOptions.Opt.TILT, true);
                      java.awt.geom.Point2D c0 = b.centre(ft), sc = b.toScreen(c0.getX(), c0.getY()); int hits = 0;
                      for (int dx = -90; dx <= 90; dx += 3) for (int dy = -120; dy <= 40; dy += 3)
                        if (ft.equals(b.dieHexAt(new java.awt.Point((int) sc.getX() + dx, (int) sc.getY() + dy)))) hits++;
                      ViewOptions.setQuiet(ViewOptions.Opt.TILT, false);
                      check(hits > 20, "tilted: the target's die can be clicked (" + hits + " points)");
                      tiltDie[0]++;
                    }
                  }
                  if (mode == 1) {   // the attacker clicked: asked; no keeps the attack, yes cancels it (the cards back in the hand)
                    Decision nc = s.game.decision();
                    if (nc != null && nc.msg != null && "prompt.confirmAttack".equals(nc.msg.key)) {
                      int hc = s.game.historySize(); final boolean[] askedQ = { false };
                      s.panel.cancelAsk = () -> { askedQ[0] = true; return false; };
                      b.readyFrom = null; b.click(fa.hex, at(b, fa.hex, 0));
                      check(askedQ[0] && s.game.historySize() == hc && s.game.battleInProgress() != null, "the attacker clicked, answered no: the attack stands");
                      askedQ[0] = false; s.panel.cancelAsk = () -> { askedQ[0] = true; return true; };
                      b.click(fa.hex, at(b, fa.hex, 0));
                      Decision nd = s.game.decision();
                      check(askedQ[0] && s.game.battleInProgress() == null && nd != null && nd.kind == Decision.Kind.COMBAT, "the attacker clicked, answered yes: the attack is cancelled (" + (nd == null ? null : nd.kind) + ")");
                      s.panel.cancelAsk = null; cancels[0]++;
                    }
                  }
                  Game gg = s.game;
                  n = gg.decision(); asked = n != null && n.msg != null && "prompt.confirmAttack".equals(n.msg.key);
                  if (asked) {
                    int h0 = gg.historySize();
                    b.readyFrom = new java.awt.Point(-999, -999); b.lastMouse = new java.awt.Point(-999, -999);
                    b.click(ft, at(b, ft, -BoardCanvas.R * 0.72));
                    check(s.game.historySize() == h0, "the die not yet Ready: the pointer has not moved");
                    b.readyFrom = null;   // the pointer moved
                    b.click(ft, at(b, ft, (fmode % 2 == 0 ? 0.3 : -0.72) * BoardCanvas.R));   // the die, or anywhere on the hex (Mark, 1 Dec 2026)
                    check(s.game.historySize() > h0, "the target clicked after a move (" + (fmode % 2 == 0 ? "the hex" : "the die") + "): Ready");
                    res[0] = 2;
                  }
                } else {
                  check(withCaNow ? count(g, "log.meleeAttackCA") == before + 1 : count(g, "log.meleeAttack") == beforeAll + 1, "logged as " + (withCaNow ? "Combined Arms" : "a melee"));
                }
                final boolean withCa = withCaNow;
                res[0] += withCa ? 1 : 0;
              });
              if (withCa0) ca++; else alone++;
              if (res[0] >= 2) ready++;
              System.out.println(sc0.code + " seed " + seed + (confirm ? " confirm" : "") + (withCa0 ? " CA" : " alone") + " checks " + checks + " fails " + fails);
              break;
            }
          }
          RandomPlayer.step(g, r);
        }
      }
    }
    // an Artillery Combat Bonus played on the artillery when the attack is declared, then the artillery clicked again:
    // it comes out of the attack and the card is back in the hand
    int acb = 0;
    for (String text : Scenario.builtIn()) {
      Scenario sc0 = Scenario.parse(text);
      if (!sc0.collection.startsWith("Base Game") || acb >= 2) continue;
      for (int seed = 1; seed <= 40 && acb < 2; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90", Game.CONFIRM_ROLLS)));
        Random r = new Random(seed * 11L);
        for (int step = 0; step < 1500 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          if (d != null && d.kind == Decision.Kind.COMBAT && g.tacticianHand(d.side).contains(Tactician.ARTILLERY_COMBAT_BONUS)) {
            Piece att = null; Hex tgt = null; Integer art = null;
            for (int id : d.pieces) { Piece p = g.piece(id); if (p.arm() == Arm.ARTILLERY) continue;
              for (Hex t : Combat.targets(g, p)) if (Board.distance(p.hex, t) == 1) { List<Integer> c = Combat.combinedArmsCandidates(g, p, t); if (!c.isEmpty()) { att = p; tgt = t; art = c.get(0); break; } }
              if (att != null) break; }
            if (att != null) {
              final Piece fa = att; final Hex ft = tgt; final Integer fart = art; final int[] ok = { 0 };
              javax.swing.SwingUtilities.invokeAndWait(() -> {
                Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
                try { Standalone.snap(s, System.getProperty("java.io.tmpdir") + "/ca_clicks.png"); } catch (Exception e) { throw new RuntimeException(e); }
                BoardCanvas b = s.panel.board;
                int hand0 = g.tacticianHand(fa.side).size();
                click(b, fa.hex); click(b, g.piece(fart).hex); click(b, ft);
                if (ft.equals(b.pendingTarget)) b.click(ft, at(b, ft, 0.3));
                Decision n = s.game.decision(); String opt = null;
                if (n != null && n.kind == Decision.Kind.RESPOND) for (String o : n.options) if (GamePanel.bare(o).equals("TAC:ARTILLERY_COMBAT_BONUS:" + fart) || GamePanel.bare(o).endsWith("ARTILLERY_COMBAT_BONUS:" + fart)) opt = o;
                if (opt == null) { System.out.println("  no ACB offer on the artillery: " + (n == null ? null : n.options)); return; }
                s.act(new Action(Action.Type.RESPOND, opt));
                check(s.game.tacticianHand(fa.side).size() == hand0 - 1, "Artillery Combat Bonus played on the artillery");
                Decision n2 = s.game.decision();
                check(s.panel.droppablePartners(n2).contains(fart), "the artillery can come out after its card: " + (n2 == null ? null : n2.msg));
                b.click(g.piece(fart).hex, at(b, g.piece(fart).hex, 0));
                Object[] bip = s.game.battleInProgress();
                @SuppressWarnings("unchecked") List<Integer> cac = bip == null ? null : (List<Integer>) bip[2];
                check(cac != null && !cac.contains(fart), "the artillery is out of the attack: " + cac);
                check(s.game.tacticianHand(fa.side).contains(Tactician.ARTILLERY_COMBAT_BONUS) && s.game.tacticianHand(fa.side).size() == hand0, "its card is back in the hand");
                ok[0] = 1;
              });
              acb += ok[0];
              System.out.println(sc0.code + " seed " + seed + " Artillery Combat Bonus case " + (ok[0] == 1 ? "checked" : "skipped") + "; checks " + checks + " fails " + fails);
              break;
            }
          }
          RandomPlayer.step(g, r);
        }
      }
    }
    System.out.println("Artillery Combat Bonus taken back with its artillery: " + acb);
    System.out.println("Artillery added after declaring " + adds[0] + ", attacks cancelled by the attacker " + cancels[0] + ", tilted target dice " + tiltDie[0] + ", tilted Leader check dice " + lcDie[0]);
    System.out.println("Combined Arms clicks: with " + ca + ", artillery taken out after declaring " + drops[0] + " (with a Tactician card on it " + tacBack[0] + ")" + ", alone " + alone + ", Ready on the die " + ready + "; checks " + checks + ", failures " + fails);
    System.exit(fails > 0 || ca == 0 || alone == 0 || ready == 0 || drops[0] == 0 || acb == 0 || adds[0] == 0 || cancels[0] == 0 || tiltDie[0] == 0 ? 1 : 0);
  }
}
