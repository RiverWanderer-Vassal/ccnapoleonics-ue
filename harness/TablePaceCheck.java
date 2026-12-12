// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** At the board game's pace in the new look (0.1.248, core v0.45.0): with TABLE_PACE on, the step that throws the dice
 *  shows a row of counts and no Ready button, no counts are shown, and pressing the rules' count rolls; with it off, the
 *  Ready button as before.
 *    xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.TablePaceCheck */
public final class TablePaceCheck {
  static Standalone s; static GamePanel p;
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    int ok = 0, bad = 0;
    for (int seed = 1; seed <= 6; seed++) for (boolean on : new boolean[] { true, false }) {
      ViewOptions.setQuiet(ViewOptions.Opt.TABLE_PACE, on);
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed)); g.start(new TreeSet<>(Collections.singleton(Game.CONFIRM_ROLLS)));
      HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed);
      int guard = 0;
      while (guard++ < 3000 && g.phase() != Game.Phase.OVER && Combat.ribbonStep(g) == null) g.apply(bot.choose(g, r));
      if (Combat.ribbonStep(g) == null) { System.out.println("skip seed " + seed); continue; }
      final Game g0 = g;
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
        s = k.newInstance(g0); p = new GamePanel(s); s.panel = p; p.board().setSize(1100, 760); p.board().layoutView(); p.refresh(); } catch (Exception e) { throw new RuntimeException(e); } });
      int[] st = Combat.ribbonStep(s.game());
      List<String> texts = new ArrayList<>(); Map<String, JButton> byText = new HashMap<>();
      SwingUtilities.invokeAndWait(() -> { for (Component c : p.promptButtons.getComponents()) { String t = c instanceof JButton ? ((JButton) c).getText() : c instanceof JLabel ? ((JLabel) c).getText() : null; if (t != null) { texts.add(t); if (c instanceof JButton) byText.put(t, (JButton) c); } } });
      String step = Combat.RIBBON_ANSWERS[st[2]], prompt = p.promptText.getText();
      boolean counts = byText.containsKey("1") && byText.containsKey("2");
      boolean promptCount = prompt != null && prompt.matches(".*\\b" + st[1] + "\\b.*(dice|die).*");
      String note = (on ? "on " : "off ") + step + " (" + st[1] + " dice): " + texts + " | " + prompt;
      boolean good = on ? counts && GamePanel.noCounts() : !counts && !GamePanel.noCounts();
      if (on && good) {   // the rules' count rolls
        int before = s.game().rolls.size(); final JButton b = byText.get(String.valueOf(st[1]));
        if (b == null) good = false; else { SwingUtilities.invokeAndWait(b::doClick); Thread.sleep(600); }
        int[] st2 = Combat.ribbonStep(s.game());
        boolean moved = s.game().rolls.size() > before || st2 == null || st2[2] != st[2];
        note += " -> pressed " + st[1] + ", moved on " + moved; if (!moved) good = false;
      }
      if (on && promptCount) { note += " [count in the prompt]"; good = false; }
      if (good) ok++; else bad++;
      System.out.println((good ? "ok   " : "FAIL ") + "seed " + seed + " " + note);
    }
    System.out.println("CHECK failures " + bad + " of " + (ok + bad));
    System.exit(0);
  }
}
