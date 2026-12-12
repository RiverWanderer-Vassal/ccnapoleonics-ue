// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Manual (#282, stage 1): the MANUAL override sets and ends a side's Manual; its moves are logged overrides; a game with
 *  Manual replays identically and copies with it. Prints ALL OK. */
public final class ManualTest {
  static int fail;
  static void check(boolean ok, String what) { if (!ok) { fail++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  public static void main(String[] a) {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(3)); g.start(); Random r = new Random(3);
    Game g0 = g;   // the per-side checks below run without MANUAL_ALL (one side at a time, as before 0.1.160)
    g = Game.replay(g.scenario, java.util.Collections.singletonList(g.encodedHistory().get(0).replace("|MANUAL_ALL", "")), new Random(3));
    check(g0.option(Game.MANUAL_ALL) && !g.option(Game.MANUAL_ALL), "the test game without MANUAL_ALL");
    for (int i = 0; i < 40; i++) RandomPlayer.step(g, r);
    Side s = g.active();
    // MANUAL_ALL (new games from 0.1.160): both sides into Manual together, and back together
    { Game m = new Game(Scenario.parse(Scenario.ROLICA), new Random(4)); m.start(); Random rm = new Random(4); for (int i = 0; i < 40; i++) RandomPlayer.step(m, rm);
      Side s0 = s; s = m.active();
      check(m.option(Game.MANUAL_ALL), "new games: Manual for the whole table");
      m.apply(new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "1", "a test"));
      check(m.manual(s) && m.manual(s.other()), "MANUAL_ALL: both sides in Manual");
      m.apply(new Action(Action.Type.OVERRIDE, s.other().name(), "MANUAL", s.other().name(), "0", "back"));
      check(!m.manual(s) && !m.manual(s.other()), "MANUAL_ALL: both back to the rules"); s = s0; }
    check(!g.manual(s) && !g.anyManual(), "no side starts in Manual");
    g.apply(new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "1", "a test"));
    check(g.manual(s) && g.anyManual() && !g.manual(s.other()), "Manual on for " + s + " only");
    boolean twice = false; try { g.apply(new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "1", "again")); } catch (IllegalArgumentException e) { twice = true; }
    check(twice, "Manual on twice is refused");
    Piece u = null; for (Piece p : g.pieces()) if (p.side == s && !p.gone && !p.isLeader() && p.blocks > 1) { u = p; break; }
    int b0 = u.blocks;
    g.apply(new Action(Action.Type.OVERRIDE, s.name(), "BLOCKS", String.valueOf(u.id), String.valueOf(b0 - 1), "Manual"));
    check(u.blocks == b0 - 1, "a hit taken in Manual");
    g.apply(new Action(Action.Type.OVERRIDE, s.name(), "ORDERED", String.valueOf(u.id), u.ordered ? "0" : "1", "Manual"));
    // stage 2: dice rolled by hand, against a target and alone; a card discarded by name
    Piece t = null; for (Piece p : g.pieces()) if (p.side != s && !p.gone && !p.isLeader() && p.hex != null) { t = p; break; }
    int rolls0 = g.rolls.size();
    g.apply(new Action(Action.Type.OVERRIDE, s.name(), "ROLL", "4", String.valueOf(u.id), String.valueOf(t.id), "Manual"));
    Combat.Roll mr = g.rolls.get(g.rolls.size() - 1);
    check(g.rolls.size() == rolls0 + 1 && mr.faces.size() == 4 && mr.result != null && g.lastStepRevealed(), "4 dice rolled at a target, the result counted, a reveal");
    g.apply(new Action(Action.Type.OVERRIDE, s.name(), "ROLL", "16", "0", "0", "Manual"));
    check(g.rolls.get(g.rolls.size() - 1).faces.size() == 16, "16 dice rolled alone");
    boolean big = false; try { g.apply(new Action(Action.Type.OVERRIDE, s.name(), "ROLL", "17", "0", "0", "Manual")); } catch (IllegalArgumentException e) { big = true; }
    check(big, "17 dice refused");
    Card hc = g.hand(s).get(0); int hn = g.hand(s).size();
    g.apply(new Action(Action.Type.OVERRIDE, s.name(), "DISCARDC", s.name(), hc.name(), "Manual"));
    check(g.hand(s).size() == hn - 1 && g.discardPile().contains(hc), "a card discarded by name");
    // stage 3: the return-to-rules check, a resumed turn, the Manual spans, Supervised Manual's monitor
    check(g.returnCheck().isEmpty(), "the return check passes on a sound position");
    Card lost = g.deck.remove(0);
    check(!g.returnCheck().isEmpty(), "a card missing is found by the return check");
    g.deck.add(0, lost);
    Side o = s.other();
    g.apply(new Action(Action.Type.OVERRIDE, o.name(), "MANUAL", o.name(), "2", "supervised"));
    check(g.supervised(o) && g.manual(o), "Supervised Manual on for " + o);
    Piece ou = null; Board.Hex far = null;
    for (Piece p : g.pieces()) if (p.side == o && !p.gone && !p.isLeader() && p.hex != null) {
      for (Board.Hex h : g.board.allHexes()) if (Board.distance(h, p.hex) >= 5 && g.unitAt(h) == null && g.leaderAt(h) == null) { far = h; break; }
      if (far != null) { ou = p; break; }
    }
    int logN = g.log().size();
    g.apply(new Action(Action.Type.OVERRIDE, o.name(), "PLACE", String.valueOf(ou.id), far.toString(), "Manual"));
    boolean breach = false; for (String l : g.log().subList(logN, g.log().size())) if (l.toLowerCase().contains("monitor")) breach = true;
    check(breach, "the monitor reports a move the rules would not allow");
    g.apply(new Action(Action.Type.OVERRIDE, o.name(), "MANUAL", o.name(), "0", "back"));
    Side act = g.active();
    g.apply(new Action(Action.Type.OVERRIDE, act.name(), "PHASE", "TURN", act.name(), "rules back on"));
    check(g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD && g.active() == act, "resumed at the start of " + act + "'s turn");
    check(!g.manualSpans().isEmpty(), "the Manual actions are marked: " + g.manualSpans());
    Game c = GameCopy.copyable(g) ? GameCopy.copy(g, new Random(1)) : null;
    check(c == null || c.manual(s), "a copy keeps Manual");
    Game re = Game.replay(g.scenario, g.encodedHistory());
    check(re.manual(s) && re.log().equals(g.log()), "replays identically, Manual included");
    g.apply(new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "0", "back to the rules"));
    check(!g.manual(s) && !g.anyManual(), "back to the rules");
    boolean logged = false; for (String l : g.log()) if (l.contains("Manual")) logged = true;
    check(logged, "Manual is marked in the log");
    for (int i = 0; i < 60 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
    check(Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()), "play goes on and replays after Manual");
    System.out.println(fail == 0 ? "ALL OK" : fail + " FAILED");
    if (fail > 0) System.exit(1);
  }
}
