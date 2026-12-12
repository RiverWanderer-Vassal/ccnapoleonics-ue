// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The battlefield keeps its size through a whole game against BernaBot in the Classic Vassal look (Mark, 11 Dec 2026,
 * Rolica test report #113: "auto-sizing of screen is causing it to pop in and out constantly. Not playable"): a game's
 * steps replayed one by one, the player holding the bottom side and BernaBot the top, every component's size noted after
 * each step; the battlefield may give the prompt room once (its first longer sentence) and must never change again.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ClassicSteadyCheck.java
 *   xvfb-run java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.ClassicSteadyCheck harness/fixtures/B001-Rolica-26121101.hist B001 [classic|updated]
 */
public final class ClassicSteadyCheck {
  static int fails, checks;

  /** The person's screen: the bottom side theirs, BernaBot the top. */
  static final class Host implements Controller {
    Game game; final ccue.ui.BotStepBar.Host steps;
    Host(Game g) {
      game = g;
      steps = new ccue.ui.BotStepBar.Host() {
        public String botName() { return "BernaBot"; }
        public boolean botToPlay() { Decision d = game.decision(); return d != null && d.side == Side.TOP; }
        public void setPace(int i) { }
      };
    }
    public Game game() { return game; }
    public boolean canAct(Side s) { return s == Side.BOTTOM; }
    public Side viewSide() { return Side.BOTTOM; }
    public void act(Action a) { game.apply(a); }
    public void requestUndo() { }
    public void requestOverride(Action a) { game.apply(a); }
    public ccue.ui.BotStepBar.Host botSteps() { return steps; }
    public String playerName(Side s) { return s == Side.TOP ? "BernaBot" : "MarkB"; }
  }

  public static void main(String[] a) throws Exception {
    String look = a.length > 2 ? a[2] : "classic";
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(a[0], a[1], look); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " steps)" : fails + " CHANGED of " + checks + " steps");
    System.exit(fails == 0 ? 0 : 1);
  }

  static String sizes(Container c, String path, StringBuilder sb) {
    for (Component k : c.getComponents()) {
      if (!k.isVisible()) continue;
      String p = path + "/" + k.getClass().getSimpleName();
      sb.append(p).append(' ').append(k.getWidth()).append('x').append(k.getHeight()).append('\n');
      if (k instanceof Container && p.split("/").length < Integer.getInteger("depth", 7)) sizes((Container) k, p, sb);
    }
    return sb.toString();
  }

  static void run(String histFile, String code, String look) throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get(histFile))) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) sc = Scenario.parse(t);
    boolean classic = look.equals("classic");
    GamePanel.classicLook = classic; GamePanel.v4Profile = classic; GamePanel.v4Hands = classic;
    int start = 1;
    Game g = Game.replay(sc, hist.subList(0, start));
    Host h = new Host(g);
    GamePanel p = new GamePanel(h); p.tourStep = -1; p.tourShown = true;
    JFrame f = new JFrame(); f.setContentPane(p); f.setSize(1440, 875); f.setVisible(true);
    p.refresh(); Standalone.layout(f.getContentPane());
    Dimension b0 = null; String before = null; int grew = 0;
    for (int i = start; i <= hist.size(); i++) {
      h.game = Game.replay(sc, hist.subList(0, i));
      p.refresh(); if (p.botBar != null) p.botBar.refresh();
      f.validate(); Standalone.layout(f.getContentPane());
      Dimension b = p.board.getSize(); String now = sizes(p, "", new StringBuilder());
      checks++;
      // the bar may grow once, the first time a longer sentence needs it; it never gives the room back in the game
      if (b0 != null && !b.equals(b0) && (grew++ > 0 || b.height > b0.height || b.width != b0.width)) {
        fails++;
        System.out.println("FAIL step " + i + " (" + hist.get(i - 1).replaceAll("\\|~SL:.*", "") + "): battlefield " + b0.width + "x" + b0.height + " -> " + b.width + "x" + b.height
            + ", prompt " + p.promptText.getText().replaceAll("<[^>]*>","") + " icon " + (p.promptText.getIcon()==null?"none":p.promptText.getIcon().getIconHeight()) + " font " + p.promptText.getFont().getSize());
        Set<String> was = new LinkedHashSet<>(Arrays.asList(before.split("\n"))), is = new LinkedHashSet<>(Arrays.asList(now.split("\n")));
        for (String s : was) if (!is.contains(s)) System.out.println("   - " + s);
        for (String s : is) if (!was.contains(s)) System.out.println("   + " + s);
      }
      b0 = b; before = now;
    }
    // v4's look has no battlefield window (Mark, 11 Dec 2026, same report): its button, menu item and key do nothing
    checks++;
    p.battleWin.toggle(); p.refresh();
    boolean none = !BattlefieldWindow.isOpen(), off = !BattlefieldWindow.allowed();
    if (classic != (none && off)) { fails++; System.out.println("FAIL battlefield window in the " + look + " look: allowed " + !off + ", opened " + !none); }
    else System.out.println("ok   battlefield window in the " + look + " look: " + (classic ? "none" : "offered"));
    if (BattlefieldWindow.isOpen()) p.battleWin.toggle();
    checks++;   // nor the hand's detach button (two windows) that opened a window and shut it at once
    if (classic == GamePanel.handDetach()) { fails++; System.out.println("FAIL hand detach button in the " + look + " look: " + GamePanel.handDetach()); }
    else System.out.println("ok   hand detach button in the " + look + " look: " + (classic ? "none" : "offered"));
    f.dispose();
  }
}
