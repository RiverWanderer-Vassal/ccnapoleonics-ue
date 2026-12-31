// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Types.*;
import ccue.engine.Side;
import java.util.*;

/** REACT_SEEN (core v0.202.3, "Reactions: asked only when there is a real choice"): the hidden-reaction pause is judged
 *  on the discard pile only, never on the First Strike copies in the attacking side's own hand (their absence from the
 *  pause would tell the defender where they are). New games have it, the 12 Days alpha's (Game.alphaRules) and saved
 *  games don't. Random Base Game positions, every attacker beside an enemy unit.
 *  java -cp "build/mod:<out>:$V/*" ccnue.engine.ReactionSeenCheck */
public final class ReactionSeenCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) {
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) sc = Scenario.parse(t);
    Game n = new Game(sc, new Random(1)); n.start(Collections.emptySet());
    check(n.option(Game.REACT_SEEN), "a new game has REACT_SEEN");
    Game.alphaRules = true; Game al = new Game(sc, new Random(1)); al.start(Collections.emptySet()); Game.alphaRules = false;
    check(!al.option(Game.REACT_SEEN), "a 12 Days alpha game does not");
    int asked = 0, leakCases = 0, oldCases = 0;
    for (int seed = 1; seed <= 150; seed++) {
      for (boolean seen : new boolean[] { true, false }) {
        Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet());
        if (!seen) g.options.remove(Game.REACT_SEEN);
        Random rnd = new Random(seed);
        for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          if (i % 7 == 0) for (Piece at : g.pieces()) {
            if (at.isLeader() || at.hex == null) continue;
            for (Board.Hex h : g.board.neighbours(at.hex)) {
              Piece du = g.unitAt(h); if (du == null || du.side == at.side) continue;
              boolean squareFirst = du.inSquare() && at.arm() == Arm.CAVALRY, folly = g.noSquareTurn(du.side);
              if (squareFirst || folly || g.solo != null || g.hands.get(du.side).isEmpty()) continue;
              int total = Card.FIRST_STRIKE.countIn(g.deckName());
              int gone = Collections.frequency(g.discard, Card.FIRST_STRIKE), mine = Collections.frequency(g.hands.get(at.side), Card.FIRST_STRIKE);
              boolean got = new Combat.MeleeProc(at.id, h, new ArrayList<>(), false).hiddenReactionFits(g, at, du);
              int pub = g.publicCopies(Card.FIRST_STRIKE); boolean want = seen ? pub < total : gone + mine < total;
              check(got == want, "seed " + seed + (seen ? " seen" : " old") + ": pause " + got + ", expected " + want + " (discard " + gone + ", attacker holds " + mine + " of " + total + ")");
              if (got) asked++;
              if (gone < total && gone + mine >= total) { if (seen) leakCases++; else oldCases++; }
            }
          }
          RandomPlayer.step(g, rnd);
        }
      }
    }
    check(leakCases > 0, "positions where the attacker held the last First Strike copies were met (" + leakCases + ")");
    System.out.println("pauses " + asked + "; attacker holding the last copies: " + leakCases + " asked with REACT_SEEN, " + oldCases + " not asked without");
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}
