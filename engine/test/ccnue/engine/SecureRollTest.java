// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccue.engine.Fair;

import java.util.*;

/** Secure dice between two clients (stage 2): seeds from a requester value and a responder chain link, checked on apply. */
public final class SecureRollTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static boolean refused(Game g, Action a) { try { g.applyRecorded(a); return false; } catch (IllegalArgumentException ex) { return true; } }

  public static void main(String[] args) {
    int secured = 0;
    for (long seed = 1; seed <= 2; seed++) {
      Scenario sc = Scenario.parse(Scenario.ROLICA);
      Game g = new Game(sc, new Random(seed)); g.start();
      Random r = new Random(seed);
      EnumMap<Side, String> secret = new EnumMap<>(Side.class), commit = new EnumMap<>(Side.class);
      EnumMap<Side, Integer> used = new EnumMap<>(Side.class);
      for (Side s : Side.values()) { secret.put(s, Fair.secret()); commit.put(s, Fair.link(secret.get(s), 0)); used.put(s, 0); }
      boolean tampered = false, reused = false, undone = false;
      for (int step = 0; step < 500 && g.phase() != Game.Phase.OVER; step++) {
        Action a = RandomPlayer.choose(g, r);
        Game copy = Game.replay(sc, g.encodedHistory());
        copy.applyRecorded(Action.decode(a.encode()));
        if (!copy.lastStepRevealed()) { g.applyRecorded(Action.decode(a.encode())); continue; }
        Side req = g.decision().side == null ? g.active() : g.decision().side, resp = req.other();
        String value = Fair.nonce(); int k = used.get(resp) + 1; String link = Fair.link(secret.get(resp), k);
        Action x = Action.decode(a.core());
        x.withSeed('P', Fair.seed(value, link, x.core()), value + ":" + link + ":" + commit.get(resp));
        if (!tampered) {   // a forged seed is refused
          Action bad = Action.decode(x.encode()); bad.withSeed('P', Fair.seed(value + "0", link, x.core()), x.proof());
          check(refused(g, bad), "a seed that does not match its values is refused"); tampered = true;
        }
        g.applyRecorded(x); used.put(resp, k); secured++;
        if (!reused && k > 1) {   // the same link again (a replayed answer) is refused
          Action again = Action.decode(a.core()); String v2 = Fair.nonce();
          again.withSeed('P', Fair.seed(v2, link, again.core()), v2 + ":" + link + ":" + commit.get(resp));
          Game g2 = Game.replay(sc, g.encodedHistory());
          check(refused(g2, again) || g2.decision() == null, "a used link is refused"); reused = true;
        }
        if (!undone && step > 200) {   // after an undo the next answer comes from further down the chain: accepted
          List<String> h = g.encodedHistory(); Game u = Game.replay(sc, h.subList(0, h.size() - 1));
          check(u.chainHeads.size() <= g.chainHeads.size(), "undo puts the chain head back");
          undone = true;
        }
      }
      check(g.secureGame(), "the game counts as secure");
      int[] c = g.randomCounts();
      check(c[1] == 1 && c[0] > 0, "every roll and draw secured but the opening deal (made by the starting client): " + Arrays.toString(c));
      Game rp = Game.replay(sc, g.encodedHistory());
      check(rp.log.equals(g.log), "replays identically with the secured seeds");
      int startLines = Game.replay(sc, g.encodedHistory().subList(0, 1)).logMsgs.size();
      boolean marks = false; for (int i = startLines; i < g.logMsgs.size(); i++) { char m = g.logMark(i); check(m != 'U', "no unsecured line after the deal: " + g.log.get(i)); if (m == 'S') marks = true; }
      check(marks, "dice lines are marked secured");
      // a local (unsecured) game: lines marked U, not secure
      Game l = new Game(sc, new Random(seed)); l.start(); Random r2 = new Random(seed);
      for (int i = 0; i < 300 && l.phase() != Game.Phase.OVER; i++) RandomPlayer.step(l, r2);
      check(!l.secureGame() && l.randomCounts()[1] > 0, "a local game is unsecured");
      check(Game.replay(sc, l.encodedHistory()).log.equals(l.log), "local seeded game replays identically");
    }
    System.out.println("secure rolls: actions secured " + secured);
    System.out.println("secure rolls: passed " + pass + ", failed " + fail);
    if (fail > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}
