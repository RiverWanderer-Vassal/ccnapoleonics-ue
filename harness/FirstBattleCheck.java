// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The First battle path (FirstBattle; Mark, 13 Dec 2026): the starter battles are in the module, even (Balance High) and
 * short; the Start here window offers each and hands its code on; the browser opened on a starter has it chosen, a side
 * at random, Bernabot and Here; every step a player meets has its own hint, and the other side's turn says so.
 * Optionally pictures (xvfb) into a folder: the Start here window, the browser on a starter, the hint window.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SheetShot.java harness/FirstBattleCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.FirstBattleCheck [shots folder]
 */
public final class FirstBattleCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static void shot(Component c, File f) throws Exception {
    BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); c.paint(g); g.dispose(); javax.imageio.ImageIO.write(im, "png", f);
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    File dir = a.length > 0 ? new File(a[0]) : null; if (dir != null) dir.mkdirs();
    List<String> texts = Scenario.builtIn();
    List<Scenario> st = FirstBattle.starters(texts);
    check(st.size() == FirstBattle.STARTERS.size(), "every starter is in the module (" + st.size() + ")");
    for (Scenario s : st) {
      check(Balance.of(s) == Balance.Band.HIGH, s.code + " is even (Balance High)");
      check(s.banners <= 6 && s.cols < 20, s.code + " is a short standard battle (" + s.banners + " banners)");
    }
    // every step a player meets in a standard battle has its own hint; the other side's turn and the end say so
    for (Decision.Kind k : new Decision.Kind[] { Decision.Kind.PLAY_CARD, Decision.Kind.ORDER, Decision.Kind.MOVE, Decision.Kind.COMBAT, Decision.Kind.RESPOND,
        Decision.Kind.IGNORE_FLAGS, Decision.Kind.RETREAT, Decision.Kind.BATTLE_BACK, Decision.Kind.ADVANCE, Decision.Kind.BONUS_ATTACK, Decision.Kind.CHOOSE_CARD })
      check(I18n.has("ui.first.hint." + k.name()), "a hint for " + k);
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(5)); g.start();
    Side me = g.decision().side;
    check(FirstBattle.text(g, me).contains(I18n.t("ui.first.hint.PLAY_CARD")), "the player to act is told to play a card");
    check(FirstBattle.text(g, me.other()).contains(I18n.t("ui.first.hint.WAIT")), "the other player is told it is Bernabot's turn");
    check(FirstBattle.text(g, me).contains(I18n.t("ui.first.goal", g.scenario.banners)), "the goal names the banners to win");
    // the module rebuilds its Game at every action, Back and Reset: the hints follow the game, not the object
    Game rebuilt = Game.replay(g.scenario, g.encodedHistory());
    check(FirstBattle.same(g, rebuilt), "a rebuilt game is the same game for the hints");
    Game other = new Game(Scenario.parse(Scenario.ROLICA), new Random(6)); other.start();
    check(!g.firstAction().equals(other.firstAction()) == !FirstBattle.same(g, other), "a new game is another game for the hints");
    String[] played = { null };
    SwingUtilities.invokeAndWait(() -> {
      try {
        JFrame owner = new JFrame(); owner.setBounds(0, 0, 1440, 875); owner.setVisible(true);
        FirstBattle.Host h = new FirstBattle.Host();
        h.scenarioTexts = texts; h.lessonsDone = new HashSet<>(FirstBattle.RULES_LESSONS);
        h.play = c -> played[0] = c;
        FirstBattle.show(owner, h);
        JDialog d = FirstBattle.open;
        check(d != null && d.isShowing(), "Start here opens");
        if (dir != null) shot(d.getContentPane(), new File(dir, "first-start-here.png"));
        JButton b = find(d.getContentPane(), "first.play.B004");
        check(b != null, "Corunna is offered");
        if (b != null) b.doClick();
        check("B004".equals(played[0]), "choosing it hands its code on: " + played[0]);
        check(!d.isDisplayable(), "and closes the window");
        // the browser opened on that starter
        ScenarioBrowser.presetFirstBattle("B004");
        ScenarioBrowser br = new ScenarioBrowser(texts, null, Collections.emptySet(), "first", (x, y) -> {});
        JFrame bf = new JFrame(); bf.setContentPane(br); bf.setBounds(0, 0, 1440, 875); bf.setVisible(true); bf.validate();
        check(br.selected != null && "B004".equals(br.selected.code), "the browser has it chosen: " + (br.selected == null ? null : br.selected.code));
        check(br.sideButtons.get(ScenarioBrowser.RANDOM).isSelected(), "a side at random");
        check(br.opponent.getSelectedIndex() == 1, "Bernabot as the opponent");
        check(br.whereHere.isSelected(), "played here");
        if (dir != null) { BufferedImage im = new BufferedImage(1440, 875, BufferedImage.TYPE_INT_RGB); Graphics2D gg = im.createGraphics(); br.paint(gg); gg.dispose(); javax.imageio.ImageIO.write(im, "png", new File(dir, "first-browser.png")); }
        bf.dispose();
        ScenarioBrowser again = new ScenarioBrowser(texts, null, Collections.emptySet(), "first", (x, y) -> {});
        check(ScenarioBrowser.firstBattle == null, "the preset is taken once");
        // the hint window over a game against Bernabot
        FirstBattle.currentGame = () -> g; FirstBattle.mySide = () -> me;
        boolean[] over = { false };
        FirstBattle.watch(owner, g, me, true, true, () -> over[0] = true, () -> { });
        check(FirstBattle.current != null && FirstBattle.current.win.isShowing(), "the hint window opens in a battle against Bernabot");
        if (dir != null && FirstBattle.current != null) shot(FirstBattle.current.win.getContentPane(), new File(dir, "first-hints.png"));
        Rectangle w = FirstBattle.current.win.getBounds();
        check(w.x + w.width <= 1440 && w.width < 440, "narrow, at the screen's right edge: " + w);
        FirstBattle.current.close();
        FirstBattle.watch(owner, g, me, true, true, () -> { }, () -> { });
        check(FirstBattle.current == null, "hidden for this game stays hidden");
        Game g2 = new Game(Scenario.parse(Scenario.ROLICA), new Random(6)); g2.start();
        FirstBattle.watch(owner, g2, me, false, true, () -> { }, () -> { });
        check(FirstBattle.current == null, "no hints against a person");
        // the Start Screen's Start here: step N of 3, framed in gold (option A, 15 Dec 2026)
        Set<String> none = new TreeSet<>(), rules = new TreeSet<>(FirstBattle.RULES_LESSONS), all = new TreeSet<>(rules);
        for (ccnue.lessons.Lesson l : LessonGame.library()) if ("module".equals(l.course)) all.add(l.id);
        check(FirstBattle.suggested(none, false) == 1 && FirstBattle.suggested(none, true) == 2 && FirstBattle.suggested(rules, false) == 2
            && FirstBattle.suggested(all, false) == 3, "step N of 3: 1 new, 2 after the rules or knowing the game, 3 after both");
        JPanel row = new JPanel(new FlowLayout()); JButton sh = new JButton("Start here · step 1 of 3"); row.add(sh); row.add(new JButton("Browse scenarios"));
        FirstBattle.goldFrame(row, sh.getText()); FirstBattle.goldFrame(row, sh.getText());
        check(row.getComponentCount() == 2 && "first.gold".equals(row.getComponent(0).getName()) && sh.getParent() == row.getComponent(0)
            && ((Container) row.getComponent(0)).getComponentCount() == 1, "Start here framed in gold once, in its place");
        owner.dispose();
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + ")" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static JButton find(Container c, String name) {
    for (Component x : c.getComponents()) {
      if (x instanceof JButton && name.equals(x.getName())) return (JButton) x;
      if (x instanceof Container) { JButton b = find((Container) x, name); if (b != null) return b; }
    }
    return null;
  }
}
