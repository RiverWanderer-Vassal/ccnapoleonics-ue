// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Decision;
import ccnue.engine.Decision.Kind;
import ccue.engine.Side;
import java.util.*;
import javax.swing.*;

/** Reactions asked only when there is a real choice (core v0.202.2, Mark 31 Dec 2026: "just follow the memoir 44
 *  pattern"): no "Skip pauses…" menu; a tick "Only ask when I hold a reaction card" on the pause; with it on, a pause the
 *  player holds no card for is answered "Stand and fight" at once; one with First Strike in hand is always asked. The 12
 *  Days alpha (the option locked) keeps its skip menu and no tick. Against the bot or in solo (core standards row
 *  "Reactions", point 4, v0.260.0), a pause the player holds nothing for is never asked, whatever the setting, and the
 *  tick is not shown: the checks above are made with a human opponent, then again solo.
 *  xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.ReactionAskCheck */
public final class ReactionAskCheck {
  static int fails, checks; static Scenario sc;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static boolean pause(Decision d) { return d != null && d.kind == Kind.RESPOND && d.side == Side.TOP && GamePanel.plainPause(d); }
  static boolean bare(Decision d) { return d.options.stream().allMatch(x -> x.equals("NONE") || x.startsWith("NONE:")); }

  public static void main(String[] a) throws Exception {
    sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) sc = Scenario.parse(t);
    List<Game> empty = new ArrayList<>(), held = new ArrayList<>();
    for (int seed = 1; seed < 300 && (empty.size() < 20 || held.size() < 10); seed++) {
      Game x = new Game(sc, new Random(seed)); x.start(Collections.emptySet()); Random rnd = new Random(seed);
      for (int i = 0; i < 3000 && x.phase() != Game.Phase.OVER && x.decision() != null; i++) {
        Decision d = x.decision();
        if (pause(d)) {
          if (bare(d) && empty.size() < 20) empty.add(Game.replay(sc, x.encodedHistory()));
          else if (d.options.contains("FIRST_STRIKE") && held.size() < 10) held.add(Game.replay(sc, x.encodedHistory()));
        }
        RandomPlayer.step(x, rnd);
      }
    }
    check(empty.size() >= 10, "pauses with no reaction card in hand found: " + empty.size());
    check(held.size() >= 3, "pauses with First Strike in hand found: " + held.size());
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String tick = I18n.t("ui.opt.REACT_ONLY_HELD"), skip = I18n.t("ui.panel.respond.skipMenu");
    for (boolean on : new boolean[] { false, true }) {
      ViewOptions.setQuiet(ViewOptions.Opt.REACT_ONLY_HELD, on);
      for (Game g : empty) run(g, on, false, tick, skip, false);
      for (Game g : held) run(g, on, true, tick, skip, false);
      for (Game g : empty.subList(0, Math.min(5, empty.size()))) run(g, on, false, tick, skip, true);
      for (Game g : held) run(g, on, true, tick, skip, true);
    }
    ViewOptions.lock(EnumSet.of(ViewOptions.Opt.REACT_ONLY_HELD));   // the 12 Days alpha
    for (Game g : empty.subList(0, Math.min(5, empty.size()))) {
      Game r = Game.replay(sc, g.encodedHistory());
      SwingUtilities.invokeAndWait(() -> {
        GamePanel p = panel(r, false);
        check(find(p.prompt, skip) != null && tickBox(p.prompt, tick) == null, "alpha: the skip menu stays, no tick");
      });
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run(Game g0, boolean on, boolean holds, String tick, String skip, boolean solo) throws Exception {
    Game g = Game.replay(sc, g0.encodedHistory());
    int before = g.historySize();
    String who = solo ? "solo, " : "";
    SwingUtilities.invokeAndWait(() -> {
      GamePanel p = panel(g, !solo);
      if (solo) {
        check(tickBox(p.prompt, tick) == null, who + (holds ? "First Strike held" : "nothing held") + ", setting " + (on ? "on" : "off") + ": no tick (human opponents only)");
        return;
      }
      if (on && !holds) return;
      check(tickBox(p.prompt, tick) != null, (holds ? "First Strike held" : "nothing held") + ", setting " + (on ? "on" : "off") + ": the tick is on the prompt, " + (tickBox(p.prompt, tick) != null && tickBox(p.prompt, tick).isSelected() == on ? "showing the setting" : "WRONG STATE"));
      check(find(p.prompt, skip) == null, "no \"" + skip + "\" menu");
    });
    SwingUtilities.invokeAndWait(() -> { });   // the answer is sent from a later event
    SwingUtilities.invokeAndWait(() -> { });
    boolean answered = g.historySize() > before;
    check(answered == ((on || solo) && !holds), who + (holds ? "First Strike held" : "nothing held") + ", setting " + (on ? "on" : "off") + ": " + (answered ? "stood and fought at once" : "asked"));
  }
  static GamePanel panel(Game g, boolean humanOpponent) {
    Standalone s = humanOpponent ? new Standalone(g) {   // this screen plays the French; a person plays the Allies elsewhere
      @Override public boolean canAct(Side x) { return x == Side.TOP; }
      @Override public boolean isHotSeat() { return false; }
      @Override public Side playerSide() { return Side.TOP; }
      @Override public boolean soloScreen() { return false; }
    } : new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); return s.panel;
  }
  static JCheckBox tickBox(java.awt.Container c, String label) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof JCheckBox && ((JCheckBox) k).getText().equals(label)) return (JCheckBox) k;
      if (k instanceof java.awt.Container) { JCheckBox r = tickBox((java.awt.Container) k, label); if (r != null) return r; }
    }
    return null;
  }
  static JButton find(java.awt.Container c, String label) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof JButton && k.isVisible() && ((JButton) k).getText().replaceAll("<[^>]*>", "").trim().equals(label)) return (JButton) k;
      if (k instanceof java.awt.Container) { JButton r = find((java.awt.Container) k, label); if (r != null) return r; }
    }
    return null;
  }
}
