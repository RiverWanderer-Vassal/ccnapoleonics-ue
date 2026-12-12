// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The alpha's test reports and comments (Mark, 15 Nov 2026): a game set out (Rolica), a comment on its first action
 * (ActionComments: into the chat with its index), played to its end by the bot through the module, and the test report
 * sent by itself to a local report relay (fairplay-service's wrangler dev with a stand-in for GitHub). Also the first
 * time's question, and a second copy of the same game refused locally. From 16 Nov 2026: the alpha's notice at start-up
 * (answered Accept), no question at the game's end, and the players' names out of the issue's text. From 6 Dec 2026: the
 * prompt (none at the game's end, Mark: "Wait for the close of the game or the module itself"; at the finished game's close a
 * summary and an email, Send), and the prompt at a close before the end
 * (Not now), with the in-play marker written and removed.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccue.reportRelay=http://127.0.0.1:8798 \
 *     -cp "build/mod:$V/*:out" ccnue.vassal.TestReportCheck <vmod> <out>
 */
public final class TestReportCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String out = a[1]; new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/testreport.log"), true, "UTF-8");
    TestReports.prefs().clear();
    OnlineCheck.log = log; OnlineCheck.who = "host"; closer();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); JFrame main = (JFrame) gm.getPlayerWindow();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "Mark"); main.setBounds(0, 0, 1440, 875); });
    // the alpha's notice at start-up: shown, modal, answered Accept
    JDialog nt = null;
    for (int i = 0; i < 40 && nt == null; i++) { Thread.sleep(300); for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && ccnue.ui.I18n.t("ui.notice.title").equals(((JDialog) x).getTitle())) nt = (JDialog) x; }
    log.println("CHECK notice at start-up: " + (nt != null) + (nt == null ? "" : ", modal " + nt.isModal()));
    if (nt != null) {
      shot(nt, out + "/notice.png");
      JDialog q = nt; SwingUtilities.invokeAndWait(() -> { JOptionPane op = find(q.getContentPane(), JOptionPane.class); op.setValue(ccnue.ui.I18n.t("ui.notice.accept")); });
      Thread.sleep(1500);
    }
    log.println("CHECK notice accepted: " + TestReports.prefs().get("notice", "") + ", agreed " + TestReports.prefs().get("agreed", ""));
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    CCNUEModule m = CCNUEModule.getInstance();
    OnlineCheck.setOut(gm, m); Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field ts = ccnue.ui.GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(m.panel, -1); } catch (Exception e) { } m.startGame(); });
    Thread.sleep(2500);
    log.println("CHECK started: history " + m.game.historySize() + ", comment hook " + (ccnue.ui.GamePanel.comment != null) + ", board button " + m.panel.board().commentButton());

    // a comment, as the window sends it
    String idx = m.game.positionIndex(), act = ActionComments.lastAction(m.game, false);
    String body = ActionComments.line("rules", act, "should this be \"two\" dice?", idx);
    SwingUtilities.invokeAndWait(() -> ActionComments.post(body)); Thread.sleep(800);
    List<String> cs = ActionComments.inChat();
    log.println("CHECK comment line: " + body);
    log.println("CHECK comment in the chat log: " + cs);

    // the comment window itself: a bug, typed, sent with its button
    SwingUtilities.invokeLater(() -> ActionComments.show(m)); Thread.sleep(1500);
    JDialog cw = null; for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && ccnue.ui.I18n.t("ui.comment.title").equals(((JDialog) x).getTitle())) cw = (JDialog) x;
    log.println("CHECK comment window shown: " + (cw != null));
    if (cw != null) {
      JDialog w = cw;
      SwingUtilities.invokeAndWait(() -> { find(w.getContentPane(), JTextArea.class).setText("The flag icon was\nhidden"); find(w.getContentPane(), JComboBox.class).setSelectedIndex(0); });
      shot(w, out + "/comment_window.png");
      SwingUtilities.invokeAndWait(() -> { List<Component> all = new ArrayList<>(); OnlineCheck.walk(w.getContentPane(), all); for (Component c : all) if (c instanceof JButton && ccnue.ui.I18n.t("ui.comment.send").equals(((JButton) c).getText())) ((JButton) c).doClick(); });
      Thread.sleep(1000);
      log.println("CHECK after the window: " + ActionComments.inChat());
    }

    // the question the first time: answered Send
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(5);
    for (int i = 0; i < 6000 && m.game.phase() != Game.Phase.OVER; i++) {
      Game g = m.game;
      SwingUtilities.invokeAndWait(() -> { try { m.actLocal(bot.choose(g, r)); } catch (RuntimeException e) { try { m.actLocal(RandomPlayer.choose(g, r)); } catch (RuntimeException e2) { } } });
    }
    log.println("CHECK over: " + (m.game.phase() == Game.Phase.OVER) + " after " + m.game.historySize() + " actions");
    // the game over: no prompt yet (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself")
    log.println("CHECK no prompt at the game's end: " + (prompt(10) == null));
    String key1 = TestReports.key(m.game);
    // the finished game closed: the prompt, answered with a summary and an email, then Send
    SwingUtilities.invokeLater(() -> gm.getGameState().setup(false));
    JDialog ask = prompt(20);
    log.println("CHECK prompt at the finished game's close: " + (ask != null) + (ask == null ? "" : ", modal " + ask.isModal()));
    if (ask != null) {
      JDialog w = ask;
      SwingUtilities.invokeAndWait(() -> { find(w.getContentPane(), JTextArea.class).setText("A test summary:\nthe retreat went well."); find(w.getContentPane(), JTextField.class).setText("tester@example.org"); });
      shot(w, out + "/prompt_over.png");
      click(w, ccnue.ui.I18n.t("ui.testPrompt.send"));
      for (int i = 0; i < 60 && w.isVisible(); i++) Thread.sleep(500);
      log.println("CHECK sent and closed: " + !w.isVisible());
    }
    Thread.sleep(2000);
    log.println("CHECK recorded " + TestReports.sent(key1) + ", email remembered " + ccue.vassal.Feedback.rememberedEmail() + ", game closed " + (m.game == null));

    // a new game, a few actions, closed before its end: the prompt again, answered Not now
    OnlineCheck.setOut(gm, m); Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> m.startGame()); Thread.sleep(2500);
    Random r2 = new Random(11);
    for (int i = 0; i < 12 && m.game != null && m.game.phase() != Game.Phase.OVER; i++) {
      Game g = m.game;
      SwingUtilities.invokeAndWait(() -> { try { m.actLocal(bot.choose(g, r2)); } catch (RuntimeException e) { } });
    }
    String key2 = TestReports.key(m.game);
    log.println("CHECK second game acted: " + ccue.vassal.TestReportPrompt.actedIn(key2) + ", marker " + new File(ccnue.vassal.AutoLog.base(), ".test-report-pending.txt").isFile());
    SwingUtilities.invokeLater(() -> gm.getGameState().setup(false));
    JDialog ask2 = prompt(20);
    log.println("CHECK prompt at the close: " + (ask2 != null));
    if (ask2 != null) { shot(ask2, out + "/prompt_closed.png"); click(ask2, ccnue.ui.I18n.t("ui.testPrompt.notNow")); Thread.sleep(1500); }
    Thread.sleep(1500);
    log.println("CHECK closed game: " + (m.game == null) + ", marker gone " + !new File(ccnue.vassal.AutoLog.base(), ".test-report-pending.txt").isFile());
    shot(main, out + "/after.png");
    Runtime.getRuntime().halt(0);
  }
  /** VASSAL's modal dialogs at start (the name and password) answered; the comment window left to the check. */
  static void closer() {
    Thread t = new Thread(() -> { while (true) { try { Thread.sleep(400);
      for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible() && ((JDialog) w).isModal() && !ccnue.ui.I18n.t("ui.comment.title").equals(((JDialog) w).getTitle()) && !ccnue.ui.I18n.t("ui.notice.title").equals(((JDialog) w).getTitle()) && !ccnue.ui.I18n.t("ui.testPrompt.title").equals(((JDialog) w).getTitle())) {
        JDialog d = (JDialog) w; log.println("DIALOG " + d.getTitle());
        SwingUtilities.invokeLater(() -> { List<Component> all = new ArrayList<>(); OnlineCheck.walk(d.getContentPane(), all);
          for (Component c : all) if (c instanceof JTextField && !(c instanceof JPasswordField) && ((JTextField) c).getText().isEmpty()) ((JTextField) c).setText("Mark"); else if (c instanceof JPasswordField) ((JPasswordField) c).setText("pw");
          String yes = "Game modified".equals(d.getTitle()) ? "(?i)no" : "(?i)ok|yes";   // VASSAL's "Save Game?" at a close: not saved
          for (Component c : all) if (c instanceof JButton && String.valueOf(((JButton) c).getText()).matches(yes)) { ((JButton) c).doClick(); return; }
          d.dispose(); });
        Thread.sleep(700);
      } } catch (Throwable e) { } } });
    t.setDaemon(true); t.start();
  }
  /** The test-report prompt, when it shows within about half a second times n. */
  static JDialog prompt(int n) throws InterruptedException {
    for (int i = 0; i < n; i++) { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && ccnue.ui.I18n.t("ui.testPrompt.title").equals(((JDialog) x).getTitle())) return (JDialog) x; Thread.sleep(500); }
    return null;
  }
  static void click(JDialog w, String label) throws Exception {
    SwingUtilities.invokeAndWait(() -> { List<Component> all = new ArrayList<>(); OnlineCheck.walk(w.getContentPane(), all); for (Component c : all) if (c instanceof JButton && label.equals(((JButton) c).getText())) { ((JButton) c).doClick(); return; } });
  }
  static <T> T find(Container c, Class<T> k) { for (Component x : c.getComponents()) { if (k.isInstance(x)) return k.cast(x); if (x instanceof Container) { T t = find((Container) x, k); if (t != null) return t; } } return null; }
  static void shot(Component c, String f) throws Exception {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> c.paintAll(im.getGraphics()));
    javax.imageio.ImageIO.write(im, "png", new File(f));
  }
}
