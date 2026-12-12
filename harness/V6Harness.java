// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.engine.Side;
import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.vassal.CCNUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Headless check of the v6 module inside the real VASSAL Player: start, play, save, reload, compare. */
public class V6Harness {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]);
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/harness.log"), true, "UTF-8");
    killDialogs();
    if (System.getProperty("harness.locale") != null) VASSAL.i18n.Resources.setLocale(new java.util.Locale(System.getProperty("harness.locale")));
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    log.println("MODULE LOADED in " + (System.currentTimeMillis() - t0) + "ms: " + GameModule.getGameModule().getGameName() + " " + GameModule.getGameModule().getGameVersion());
    GameModule gm = GameModule.getGameModule();
    log.println("CCNue component present: " + (CCNUEModule.getInstance() != null));
    log.println("ARCNOTES english=" + ccnue.ui.I18n.english() + " lang=" + ccnue.ui.I18n.language() + " aut LN=" + java.util.Arrays.toString(Scenario.arcNotes(Types.Nation.AUSTRIAN, "LN")));
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    idle();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(Integer.getInteger("w", 1600), Integer.getInteger("h", 1000)));
    snap(gm, out + "/1_start_screen.png");
    CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, java.util.Set.class); s.setAccessible(true); String want = System.getProperty("scen", "Rolica (French First"); String key = null;
        java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true);
        for (Object k : ((java.util.Map<?, ?>) sm.invoke(null)).keySet()) { String ks = String.valueOf(k); if (ks.endsWith("(" + want + ")")) { key = ks; break; } if (ks.startsWith(want) && key == null) key = ks; }
        log.println("SCENARIO " + key);
        java.util.Set<String> opts = new java.util.TreeSet<>(); for (String o : System.getProperty("opts", "").split(",")) if (!o.isEmpty()) opts.add(o);
        log.println("OPTIONS " + opts);
        s.invoke(m, key, opts); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    log.println("SET OUT: history " + m.game().historySize() + " decision " + m.game().decision());
    snap(gm, out + "/2a_tour_before_start.png");
    if (m.game().historySize() == 0) { SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); }
    for (int w = 0; w < 100 && m.game().historySize() == 0; w++) Thread.sleep(150);   // a secure-dice start waits for the service
    log.println("STARTED: decision " + m.game().decision());
    snap(gm, out + "/2_rolica_opening.png");
    Random r = new Random(42);
    int done = 0, rejected = 0;
    for (int i = 0; i < steps && m.game().phase() != Game.Phase.OVER; i++) {
      final Action[] act = new Action[1];
      SwingUtilities.invokeAndWait(() -> {
        act[0] = RandomPlayer.choose(m.game(), r);
        try { m.act(act[0]); } catch (IllegalArgumentException e) { log.println("REJECTED " + act[0] + ": " + e.getMessage()); }
      });
      done++;
      waitService(m);
      if (i == steps / 2) { idle(); snap(gm, out + "/3_midgame.png"); }
    }
    idle();
    snap(gm, out + "/4_after_play.png");
    List<String> before = m.game().encodedHistory(); List<String> logBefore = new ArrayList<>(m.game().log());
    { int[] rc = m.game().randomCounts(); log.println("DICE secured " + rc[0] + " unsecured " + rc[1] + " service game " + m.game().diceGame()); }
    log.println("PLAYED " + done + " actions; history " + before.size() + "; turn " + m.game().turnLabel() + "; banners " + m.game().banners(Side.TOP) + "-" + m.game().banners(Side.BOTTOM));
    File save = new File(out + "/rolica_test.vsav");
    SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } });
    log.println("SAVED " + save.length() + " bytes");
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false));
    idle();
    log.println("CLOSED: game is " + (m.game() == null ? "null" : "still present"));
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(save));
    idle(); Thread.sleep(1500); idle();
    List<String> after = m.game() == null ? null : m.game().encodedHistory();
    log.println("RELOADED history " + (after == null ? "null" : after.size()) + " equal=" + before.equals(after) + " logEqual=" + (m.game() != null && logBefore.equals(m.game().log())));
    snap(gm, out + "/5_reloaded.png");
    if (Boolean.getBoolean("harness.times")) {   // results timeline: play on after the reload, undo once, play on again
      boolean undone = false;
      for (int i = 0; i < 30 && m.game().phase() != Game.Phase.OVER && (!undone || i < 12); i++) {
        SwingUtilities.invokeAndWait(() -> { try { m.act(RandomPlayer.choose(m.game(), r)); } catch (IllegalArgumentException e) { log.println("REJECTED " + e.getMessage()); } });
        if (!undone && i >= 3) { int h0 = m.game().historySize(); SwingUtilities.invokeAndWait(m::requestUndo); idle(); undone = m.game().historySize() < h0; if (undone) log.println("UNDO " + h0 + " -> " + m.game().historySize()); }
      }
      idle();
      log.println("HISTORY after play-on " + m.game().historySize());
      SwingUtilities.invokeAndWait(() -> {   // undone steps leave the VASSAL log: its actions are the game's from where the log began
        try {
          java.lang.reflect.Field fo = VASSAL.build.module.BasicLogger.class.getDeclaredField("logOutput"); fo.setAccessible(true);
          int n = 0; for (Object c : (List<?>) fo.get(gm.getBasicLogger())) if (c instanceof CCNUEModule.ActionCmd) n++;
          log.println("LOG ACTIONS " + n + " (history " + m.game().historySize() + ")");
        } catch (Exception e) { e.printStackTrace(log); }
      });
      File logs = ccue.vassal.LogFolders.of("Napoleonics");
      java.nio.file.Files.walk(logs.toPath()).filter(p -> p.toString().matches(".*\\.(times|seats|undo)$")).sorted().forEach(p -> {
        try { log.println("FILE " + logs.toPath().relativize(p)); for (String l : java.nio.file.Files.readAllLines(p)) log.println("  " + l); } catch (IOException e) { e.printStackTrace(log); }
      });
    }
    if (Boolean.getBoolean("harness.undo")) {   // #332: undo back (solo: past dice too), through VASSAL's own Undo button as well, then redo it all
      List<String> h0 = m.game().encodedHistory();
      final int[] logged0 = { actionsLogged(gm) };
      JButton vb = null; for (Component k : gm.getToolBar().getComponents()) if (k instanceof JButton && ((JButton) k).getAction() != null && ((JButton) k).getAction().getClass().getName().startsWith("ccnue")) vb = (JButton) k;
      log.println("VASSAL UNDO BUTTON routed=" + (vb != null) + " enabled=" + (vb != null && vb.isEnabled()));
      int dice = 0;
      for (int i = 0; i < 8; i++) {
        int n = m.game().historySize(); if (m.game().stepRevealed(n - 1)) dice++;
        final JButton b = vb;
        if (i % 2 == 0 && b != null) SwingUtilities.invokeAndWait(b::doClick); else SwingUtilities.invokeAndWait(m::requestUndo);
        idle();
        log.println("UNDO " + n + " -> " + m.game().historySize() + " canRedo=" + m.canRedo());
      }
      log.println("UNDONE past dice steps: " + dice + "; log actions " + actionsLogged(gm) + " (was " + logged0[0] + ")");
      snap(gm, out + "/6_undone.png");
      int redos = 0; while (m.canRedo() && redos < 20) { SwingUtilities.invokeAndWait(m::requestRedo); idle(); redos++; }
      log.println("REDONE " + redos + "; history equal=" + h0.equals(m.game().encodedHistory()) + "; log actions " + actionsLogged(gm) + " (was " + logged0[0] + ")");
      SwingUtilities.invokeAndWait(m::requestUndo); idle();
      SwingUtilities.invokeAndWait(() -> { try { m.act(RandomPlayer.choose(m.game(), r)); } catch (IllegalArgumentException e) { log.println("REJECTED " + e.getMessage()); } }); idle();
      log.println("NEW ACTION after undo: canRedo=" + m.canRedo());
      snap(gm, out + "/7_redone.png");
    }
    if (Boolean.getBoolean("harness.manual")) {   // #282 stage 1: Manual on (a reason asked), a hit and an order in Manual with no dialog, back to the rules
      ccnue.ui.GamePanel gp = (ccnue.ui.GamePanel) find(gm.getPlayerWindow(), ccnue.ui.GamePanel.class);
      java.lang.reflect.Method sm = ccnue.ui.GamePanel.class.getDeclaredMethod("setManual", List.class, boolean.class); sm.setAccessible(true);
      List<Side> both = Arrays.asList(Side.values());
      SwingUtilities.invokeAndWait(() -> { try { sm.invoke(gp, both, true); } catch (Exception e) { e.printStackTrace(log); } }); idle();
      log.println("MANUAL ON: " + m.game().manual(Side.TOP) + " " + m.game().manual(Side.BOTTOM));
      Piece u = null; for (Piece p : m.game().pieces()) if (!p.gone && !p.isLeader() && p.blocks > 1 && p.side == m.game().active()) { u = p; break; }
      final Piece fu = u; int b0 = u.blocks;
      java.lang.reflect.Method ow = ccnue.ui.GamePanel.class.getDeclaredMethod("overrideWithReason", String.class, String[].class); ow.setAccessible(true);
      long t0m = System.currentTimeMillis();
      SwingUtilities.invokeAndWait(() -> { try { ow.invoke(gp, "BLOCKS", new String[] { String.valueOf(fu.id), String.valueOf(fu.blocks - 1) }); } catch (Exception e) { e.printStackTrace(log); } }); idle();
      log.println("MANUAL HIT: " + b0 + " -> " + u.blocks + " in " + (System.currentTimeMillis() - t0m) + " ms");
      SwingUtilities.invokeAndWait(() -> { try { sm.invoke(gp, both, false); } catch (Exception e) { e.printStackTrace(log); } }); idle();
      log.println("MANUAL OFF: " + m.game().manual(Side.TOP) + " " + m.game().manual(Side.BOTTOM));
      snap(gm, out + "/8_manual.png");
    }
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
  static Component find(Container c, Class<?> k) { for (Component x : c.getComponents()) { if (k.isInstance(x)) return x; if (x instanceof Container) { Component f = find((Container) x, k); if (f != null) return f; } } return null; }
  static int actionsLogged(GameModule gm) throws Exception {
    final int[] n = { 0 };
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field fo = VASSAL.build.module.BasicLogger.class.getDeclaredField("logOutput"); fo.setAccessible(true); for (Object c : (List<?>) fo.get(gm.getBasicLogger())) if (c instanceof CCNUEModule.ActionCmd) n[0]++; } catch (Exception e) { e.printStackTrace(log); } });
    return n[0];
  }
  /** Wait while the module is getting a roll from the dice service. */
  static void waitService(Object m) throws Exception {
    java.lang.reflect.Field f = m.getClass().getDeclaredField("serviceBusy"); f.setAccessible(true);
    for (int w = 0; w < 200; w++) { final boolean[] b = new boolean[1]; SwingUtilities.invokeAndWait(() -> { try { b[0] = f.getBoolean(m); } catch (Exception e) { } }); if (!b[0]) return; Thread.sleep(50); }
  }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static void snap(GameModule gm, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        JFrame w = gm.getPlayerWindow(); w.validate();
        BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); w.getRootPane().paint(g); g.dispose();
        ImageIO.write(im, "png", new File(f));
      } catch (Exception e) { e.printStackTrace(log); }
    });
  }
  static void buttons(Container c, List<JButton> out) { for (Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof Container) buttons((Container) k, out); } }
  static String texts(Container c) { StringBuilder sb = new StringBuilder(); for (Component k : c.getComponents()) { if (k instanceof JLabel) sb.append(((JLabel) k).getText()).append(" | "); if (k instanceof JComboBox) sb.append("combo:").append(((JComboBox<?>) k).getItemCount()).append(" | "); if (k instanceof Container) sb.append(texts((Container) k)); } return sb.toString(); }
  static void choose(Container c) {
    for (Component k : c.getComponents()) {
      if (k instanceof JComboBox) { JComboBox<?> cb = (JComboBox<?>) k; for (int i = 0; i < cb.getItemCount(); i++) if (String.valueOf(cb.getItemAt(i)).contains(System.getProperty("side", "Solo"))) cb.setSelectedIndex(i); }
      if (k instanceof JRadioButton && String.valueOf(((JRadioButton) k).getText()).contains(System.getProperty("side", "Solo"))) ((JRadioButton) k).setSelected(true);
      if (k instanceof Container) choose((Container) k);
    }
  }
  static void killDialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) {
            JDialog d = (JDialog) w;
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            StringBuilder sb = new StringBuilder(); for (JButton b : bs) sb.append("[").append(b.getText()).append("] ");
            log.println("DIALOG: '" + d.getTitle() + "' " + sb + texts(d.getContentPane()));
            choose(d.getContentPane());
            JButton pick = null;
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches("(?i)ok|finish|yes|close|continue|beenden|ja|schlie.en|fertig|oui|termin.")) { pick = b; break; } }
            final JButton p = pick;
            SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
}
