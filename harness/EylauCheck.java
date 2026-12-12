// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Types.*;
import ccnue.results.GameFigures;
import ccnue.results.MatchScore;
import java.awt.event.MouseEvent;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Mark's Eylau game (R207 against the computer, 0.1.137, 11 Nov 2026; harness/fixtures/R207-Eylau-26111101.hist) and his
 * UI notes from it, checked headless:
 * <ol>
 * <li>dice rings: only the dice that took effect (no overkill, no flags on a unit the hits eliminated, ignored flags
 *     unringed), and the option off by default, a display option (not a game one);</li>
 * <li>battle back: the die and the battle back's dice on the unit it would battle back against; a click there battles
 *     back; Don't battle back in the strip;</li>
 * <li>take ground: the combat's dice cleared from the board;</li>
 * <li>the roll icon: gone once the attacker's dice are thrown;</li>
 * <li>pacing: First Strike, its hit, then the attacker's dice, then the Leader casualty check (played in real time);</li>
 * <li>the Statistics: every roll recounted here from the dice themselves (its own die and its own hit faces, not the
 *     results service's), against the figures counted by hand from the battle log, against GameFigures (the game-over
 *     window and the Match tie-break) and against the Statistics page.</li>
 * </ol>
 * Run after tools/dev_build.sh, from the repo root:
 *   javac -cp "build/mod:$V/*" -d build/mod harness/EylauCheck.java
 *   java -Djava.awt.headless=true -Dccnue.art=<art> -cp "build/mod:$V/*" ccnue.ui.EylauCheck      (about 15 s)
 */
public final class EylauCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    try {
      SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); stats(); rings(); onEdt(); } catch (Exception e) { throw new RuntimeException(e); } });
      pacing();
    } catch (Throwable t) { t.printStackTrace(); fails++; }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static List<String> hist() throws Exception { return EylauShot.hist(); }
  static Game at(int k) throws Exception { return Game.replay(EylauShot.scen(), hist().subList(0, k)); }

  // ------------------------------------------------------------------ 7. the statistics, recounted
  /** The battle die, face by face, written out here (the 2026 rule book): Infantry twice, the others once. */
  static final Map<Face, Integer> DIE = new EnumMap<>(Face.class);
  static { DIE.put(Face.INFANTRY, 2); DIE.put(Face.CAVALRY, 1); DIE.put(Face.ARTILLERY, 1); DIE.put(Face.SABRE, 1); DIE.put(Face.FLAG, 1); }
  static final Set<String> MELEE = new HashSet<>(Arrays.asList("roll.attacks", "roll.battlesBack", "roll.strikesFirst", "roll.squareFirst", "roll.chargeIfCharged"));

  static void stats() throws Exception {
    List<String> h = hist(); Game g = at(h.size());
    double[] hits = new double[2], exp = new double[2]; int[] dice = new int[2], rolls = new int[2];
    int[][] faces = new int[2][Face.values().length];
    Map<Integer, double[][]> turns = new TreeMap<>();
    for (Combat.Roll r : g.rolls) {
      int s = r.side == ccue.engine.Side.TOP ? 0 : 1;
      List<Face> thrown = r.thrown != null ? r.thrown : r.faces;
      for (Face f : thrown) faces[s][f.ordinal()]++;
      String key = r.title == null ? "" : r.title.key;
      // a roll for hits at a unit: fire, melee, battle back, First Strike, Retire and Reform's roll (Leader rolls, rally and
      // reform rolls are not rolls for hits)
      Piece t = null; try { t = r.targetId >= 0 ? g.piece(r.targetId) : null; } catch (RuntimeException e) { t = null; }
      if (t == null || t.isLeader() || !(key.equals("roll.firesAt") || key.equals("roll.attacksRetire") || MELEE.contains(key))) continue;
      Set<Face> hit = EnumSet.noneOf(Face.class);
      hit.add(t.type.arm == Arm.INFANTRY ? Face.INFANTRY : t.type.arm == Arm.CAVALRY ? Face.CAVALRY : Face.ARTILLERY);
      if (key.equals("roll.attacksRetire")) hit = EnumSet.of(Face.CAVALRY);
      else if (MELEE.contains(key)) {
        Piece roller = ((ccue.engine.Msg.P) r.title.args[0]) == null ? null : g.piece(((ccue.engine.Msg.P) r.title.args[0]).id);
        if (roller == null || roller.type.sabreHits()) hit.add(Face.SABRE);
      }
      double per = 0; for (Face f : hit) per += DIE.get(f) / 6.0;
      int n = 0; for (Face f : thrown) if (hit.contains(f)) n++;
      rolls[s]++; dice[s] += thrown.size(); hits[s] += n; exp[s] += thrown.size() * per;
    }
    // the hand count from the English battle log (" battle.txt"), each line's faces against its target
    check(rolls[0] == 22 && dice[0] == 52 && hits[0] == 9 && Math.abs(exp[0] - 16.333) < 0.01, String.format(Locale.ROOT, "Russian: 22 rolls, 52 dice, 9 hits, 16.33 expected (recounted %d, %d, %.0f, %.2f)", rolls[0], dice[0], hits[0], exp[0]));
    check(rolls[1] == 33 && dice[1] == 113 && hits[1] == 38 && Math.abs(exp[1] - 38.333) < 0.01, String.format(Locale.ROOT, "French: 33 rolls, 113 dice, 38 hits, 38.33 expected (recounted %d, %d, %.0f, %.2f)", rolls[1], dice[1], hits[1], exp[1]));
    int[] all = new int[2]; for (int s = 0; s < 2; s++) for (int v : faces[s]) all[s] += v;
    check(all[0] == 58 && all[1] == 120, "every die thrown (Leader checks, rally and reform too): Russian 58, French 120 (" + all[0] + ", " + all[1] + ")");
    check(faces[0][Face.INFANTRY.ordinal()] == 22 && faces[0][Face.SABRE.ordinal()] == 6 && faces[1][Face.INFANTRY.ordinal()] == 39 && faces[1][Face.SABRE.ordinal()] == 22,
        "faces: Russian Inf 22, Saber 6; French Inf 39, Saber 22");
    MatchScore.Figures f = GameFigures.of(g);
    for (int s = 0; s < 2; s++) check(f.hits[s] == hits[s] && Math.abs(f.expected[s] - exp[s]) < 1e-6, "GameFigures (game-over window, tie-break) side " + s + ": " + f.hits[s] + " / " + f.expected[s]);
    String page = GameStats.html(g.scenario, h).replaceAll("<[^>]+>", "|").replace("&nbsp;", " ");
    check(page.contains("9 / 16.3  (55%)") && page.contains("38 / 38.3  (99%)"), "Statistics page: luck 9 / 16.3 (55%) and 38 / 38.3 (99%)");
    check(page.contains("22 / 19.3  (114%)") && page.contains("39 / 40.0  (98%)"), "Statistics page: Inf thrown / expected (two Infantry faces of six)");
    // the turn rows: the turn's own luck beside it, the running luck named apart (the bracket read as the turn's own)
    // (the summary keeps expected hits to two places: 1 / 0.33 is 303%)
    check(page.contains("1 dice: 1 / 0.3 (303%)") && page.contains(I18n.t("ui.aids.stats.soFar", "50%")), "Statistics page: side turn 2's Russian cell gives its own luck (303%) and 'so far 50%'");
    check(!page.contains("0 / 0.3  (71%)"), "Statistics page: no running luck in a turn's brackets");
    check(I18n.t("ui.aids.stats.dieNote").contains("1/3"), "Statistics page: the die's faces explained");
  }

  // ------------------------------------------------------------------ 1. which dice took effect
  static void rings() throws Exception {
    Game g = at(hist().size());
    int[][] want = { { 6, 2, 0 }, { 8, 1, 0 }, { 29, 0, 1 }, { 31, 0, 0 }, { 32, 3, 0 }, { 37, 1, 2 }, { 41, 1, 1 }, { 45, 0, 0 }, { 47, 0, 1 }, { 48, 2, 0 }, { 54, 1, 0 }, { 56, 0, 0 }, { 60, 2, 0 }, { 3, 0, 0 }, { 50, 0, 0 } };
    String[] why = { "Cossacks eliminated: 2 hits, flags none", "Grenadiers ignore their flag", "Line Infantry retreats on its flag", "Horse Artillery ignores the flag",
        "4 hits on 3 blocks: 3 ringed (overkill)", "battle back: 1 hit, 2 flags (retreat)", "battle back: 1 hit and its flag", "flag ignored (retreat would cost a block)", "flag: the artillery retreats",
        "3 hits on 2 blocks: 2 ringed", "2 hits on 1 block: 1", "a square ignores the flag", "eliminated: no flags", "Leader survives: no sabre ringed", "Leader survives (melee check)" };
    for (int i = 0; i < want.length; i++) {
      int[] e = DiceEffect.of(g, want[i][0]);
      check(e[0] == want[i][1] && e[1] == want[i][2], "roll " + want[i][0] + " " + g.rolls.get(want[i][0]) + ": " + why[i] + " -> " + Arrays.toString(e));
    }
    // while the flag is still to be answered (k=41: the Grenadiers to decide) the flag is ringed; once ignored, not
    Game mid = at(41);
    check(Arrays.equals(DiceEffect.of(mid, 8), new int[] { 1, 1 }), "Grenadiers' flag ringed until they ignore it");
    check(ViewOptions.Opt.RING_DICE.def == false && !ViewOptions.GAME.contains(ViewOptions.Opt.RING_DICE), "Ring the dice: a display option, off by default");
    check(!I18n.t("ui.opt.RING_DICE").startsWith("ui."), "Ring the dice: its label");
    // the ring lies round the die's base: wider than deep, below the die's middle, clear of the next die and the next row
    double u = 40; java.awt.geom.Ellipse2D r = BoardCanvas.baseRing(0, 0, u);
    check(r.getWidth() > r.getHeight() && r.getCenterY() > 0, "the ring traced at the die's base");
    check(r.getMaxX() + u * 0.055 < u * 1.62 - u * 0.62 - 0.12 * u * 0.62 && r.getMaxY() + u * 0.055 < u * 1.6 - u * 0.62, "the ring clear of the die beside it and the row below");
  }

  // ------------------------------------------------------------------ 2-4. battle back, take ground, the roll icon
  static Standalone panel(int k) throws Exception { Standalone s = EylauShot.at(k); s.panel.setSize(1440, 875); Standalone.layout(s.panel); return s; }
  static void onEdt() throws Exception {
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false);   // a still board for these
    // battle back (k=239: the French Foot Artillery may battle back against the Russian Light Cavalry with 3 dice)
    Standalone s = panel(239); Game g = s.game; Decision d = g.decision();
    check(d.kind == Decision.Kind.BATTLE_BACK && Integer.valueOf(3).equals(BoardCanvas.battleBackDice(d)), "battle back: 3 dice for the die on the target");
    Board.Hex att = d.hexes.get(0);
    check(g.unitAt(att) != null && g.unitAt(att).type.arm == Arm.CAVALRY, "battle back: its die on the Russian Light Cavalry (" + att + ")");
    boolean dont = false; for (java.awt.Component c : s.panel.promptButtons.getComponents()) if (c instanceof JButton && ((JButton) c).getText().equals(I18n.t("ui.panel.respond.BB_NO"))) dont = true;
    check(dont, "battle back: Don't battle back in the prompt strip");
    int before = g.historySize();
    s.panel.board.click(att, new MouseEvent(s.panel.board, MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, 1, false));
    check(g.historySize() == before + 1 && g.encodedHistory().get(before).startsWith("RESPOND|BB:YES"), "battle back: a click on the target battles back");
    // the roll icon: shown before the attacker rolls (k=40), gone once the dice are thrown (k=41)
    Standalone s40 = panel(40), s41 = panel(41);
    Object[] b40 = s40.panel.board.battleDice(s40.game), b41 = s41.panel.board.battleDice(s41.game);
    check(b40 != null && !Boolean.TRUE.equals(b40[3]) && b41 != null && Boolean.TRUE.equals(b41[3]), "the roll icon: before the roll it stays; once rolled, marked thrown (not drawn)");
    // take ground (k=187): the dice of the combat cleared; a retreat (k=241): still shown
    Standalone s187 = panel(187); paint(s187);
    check(s187.game.decision().kind == Decision.Kind.ADVANCE && s187.panel.board.cwRect == null, "take ground: the combat's dice cleared");
    Standalone s241 = panel(241); paint(s241);
    check(s241.panel.board.cwRect != null, "a retreat to choose: the dice still shown");
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
  }
  static void paint(Standalone s) {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(1440, 875, java.awt.image.BufferedImage.TYPE_INT_RGB);
    java.awt.Graphics2D gr = im.createGraphics(); s.panel.printAll(gr); gr.dispose();
  }

  // ------------------------------------------------------------------ 5. pacing, in real time
  static void pacing() throws Exception {
    Standalone[] s = new Standalone[1]; long[] t0 = new long[1]; int[] unit = new int[1];
    SwingUtilities.invokeAndWait(() -> { try {
      s[0] = panel(79); paint(s[0]);
      s[0].game.applyRecorded(ccnue.engine.Action.decode(hist().get(79)));   // First Strike played: its roll, the attacker's, a Leader casualty check
      t0[0] = System.currentTimeMillis(); s[0].panel.refresh();
      unit[0] = s[0].game.rolls.get(17).targetId;
    } catch (Exception e) { throw new RuntimeException(e); } });
    BoardCanvas b = s[0].panel.board; Piece u = s[0].game.piece(unit[0]);
    sample(s[0], t0[0], 800, () -> {
      check(b.holdPrompt(s[0].game.decision()) && s[0].panel.promptButtons.getComponentCount() == 0, "pacing: the Leader casualty check waits (no button yet)");
      check(u.blocks == 2 && b.shownBlocks(u) == 3, "pacing: the hit on Sacken's unit not yet shown while First Strike's die is in the air");
      check(b.rollStepMs() > BoardCanvas.settleMs() + BoardCanvas.LOSS_MS, "pacing: each roll is shown long enough for its dice to land and its hits to fall");
    });
    long[] when = b.lossTimes(s[0].game, unit[0], 1);
    check(when[0] >= b.trayStart + b.rollStepMs(), "pacing: the attacker's hit falls after its own dice, not with First Strike's");
    sample(s[0], t0[0], (int) (b.rollStepMs() + BoardCanvas.settleMs() + 600), () -> check(b.shownBlocks(u) == 2, "pacing: the hit taken once the attacker's dice have landed"));
    sample(s[0], t0[0], (int) (2L * b.rollStepMs() + 2600), () -> check(!b.busy() && s[0].panel.promptButtons.getComponentCount() > 0, "pacing: then the Leader casualty check"));
  }
  static void sample(Standalone s, long t0, int ms, Runnable r) throws Exception {
    while (System.currentTimeMillis() < t0 + ms) Thread.sleep(10);
    SwingUtilities.invokeAndWait(() -> { s.panel.refresh(); paint(s); r.run(); });
  }
}
