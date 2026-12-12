// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.io.File;
import java.util.*;

/**
 * Done for the turn, Mark's answers of 10 Nov 2026 (Q32-Q33), shown since 11 Nov 2026 by a grey hex outline (no longer
 * a grey cast over the unit, Q31): finds in random Base Game games (GMT 90 deck)
 *   1. a Tactician card's default action, its card selected: the eligible Leaders lit, the turn's done units in grey
 *      outline; then a Leader chosen: every other Leader in grey until he has moved (Q32);
 *   2. Artillery Reposition offered for an artillery unit that has battled: that unit lit, in blue (Q33);
 * renders 1 and 2, and checks the rules at every such decision met.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/GreyShot2.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -cp "build/mod:$V/*" ccnue.ui.GreyShot2 <outdir> [seeds]
 */
public final class GreyShot2 {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    int seeds = a.length > 1 ? Integer.parseInt(a[1]) : 60;
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    boolean shotDefault = false, shotRepo = false; int defaults = 0, movers = 0, repos = 0;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (!sc.collection.startsWith("Core")) continue;
      for (int seed = 1; seed <= seeds; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(Collections.singleton("DECK:GMT90"));
        Random r = new Random(seed * 17L);
        for (int step = 0; step < 1500 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          Map<String, List<Integer>> dflt = defaults(d);
          if (!dflt.isEmpty()) {   // Q32: a card selected for its default action, its Leaders lit
            defaults++;
            String card = dflt.keySet().iterator().next(); Set<Integer> cands = new HashSet<>(dflt.get(card));
            int greyUnits = 0;
            for (Piece p : g.pieces()) {
              if (p.gone || p.hex == null) continue;
              boolean grey = BoardCanvas.doneShown(g, p, cands);
              check(grey == (BoardCanvas.pieceState(g, p, cands) == BoardCanvas.UnitState.DONE), "Q32 the grey outline exactly when done: " + p);
              if (cands.contains(p.id)) check(!grey, "Q32 an eligible Leader lit: " + sc.code + " seed " + seed + " step " + step + " " + p);
              else check(grey == BoardCanvas.doneShown(g, p) || (p.isLeader() && !g.tacticiansOn(p).isEmpty()), "Q32 others as before: " + p);
              if (grey && !p.isLeader()) greyUnits++;
            }
            if (!shotDefault && greyUnits >= 3 && cands.size() >= 2) {
              System.out.println("DEFAULT " + sc.code + " seed " + seed + " step " + step + " card " + card + " leaders " + cands);
              shoot(text, seed, step, out + "/grey2_default_leaders.png", Tactician.valueOf(card));
              shotDefault = true;
            }
          }
          Integer mover = BoardCanvas.defaultMover(g);
          if (mover != null) {   // Q32: one chosen: the other Leaders greyed until he has moved
            movers++;
            for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.isLeader()) check(BoardCanvas.doneShown(g, p, Collections.emptySet()) == (p.id != mover), "Q32 the chosen Leader lit, the others greyed: " + p);
          }
          if (d != null && d.kind == Decision.Kind.RESPOND) for (String o : d.options) {   // Q33
            String[] f = GamePanel.bare(o).split(":");
            if (f.length != 3 || !f[0].equals("TAC") || !f[1].equals("ARTILLERY_REPOSITION")) continue;
            Piece p = g.piece(Integer.parseInt(f[2]));
            repos++;
            check(!BoardCanvas.doneShown(g, p, Collections.emptySet()), "Q33 offered: lit " + p);
            BoardCanvas.UnitState rs = BoardCanvas.pieceState(g, p, Collections.emptySet());
            check(rs == BoardCanvas.UnitState.ORDERED || rs == BoardCanvas.UnitState.MOVED, "Q33 offered: a blue outline " + p + " " + rs);
            if (!shotRepo && p.battled && BoardCanvas.doneShown(g, p)) {
              System.out.println("REPOSITION " + sc.code + " seed " + seed + " step " + step + " " + p);
              shoot(text, seed, step, out + "/grey2_reposition.png", null);
              shotRepo = true;
            }
          }
          RandomPlayer.step(g, r);
        }
        if (shotDefault && shotRepo && System.getProperty("all") == null) break;
      }
      if (shotDefault && shotRepo && System.getProperty("all") == null) break;
    }
    System.out.println("default-action windows " + defaults + ", Leaders moving " + movers + ", Reposition offers " + repos + "; checks " + checks + ", failed " + fails
        + (shotDefault ? "" : ", NO default-action shot") + (shotRepo ? "" : ", NO Reposition shot"));
    System.exit(fails == 0 && shotDefault && shotRepo ? 0 : 1);
  }

  /** The default actions offered (card -> its Leaders), as GamePanel.defaultActions reads them. */
  static Map<String, List<Integer>> defaults(Decision d) {
    Map<String, List<Integer>> m = new LinkedHashMap<>();
    if (d == null || d.kind != Decision.Kind.RESPOND) return m;
    for (String o : d.options) { String[] p = GamePanel.bare(o).split(":"); if (p.length == 3 && p[0].equals("DEFAULT")) m.computeIfAbsent(p[1], k -> new ArrayList<>()).add(Integer.parseInt(p[2])); }
    return m;
  }

  /** Replays the same game to the step and renders it (with the card selected for its default action). */
  static void shoot(String text, int seed, int upTo, String file, Tactician dflt) throws Exception {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(Collections.singleton("DECK:GMT90"));
    Random r = new Random(seed * 17L);
    for (int step = 0; step < upTo; step++) RandomPlayer.step(g, r);
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    s.panel.refresh(); s.panel.board.cwClosedAt = g.rolls.size();
    if (dflt != null) { s.panel.highlightTac = dflt; s.panel.defaultChosen = true; }
    if (Boolean.getBoolean("ccnue.debug")) for (Piece p : g.pieces()) if (!p.gone && p.hex != null) System.out.println("  " + p + " shown done " + s.panel.board.shownDone(p) + " lit for the default action " + s.panel.defaultLeaderCandidates().contains(p.id));
    Standalone.snap(s, file);
  }
}
