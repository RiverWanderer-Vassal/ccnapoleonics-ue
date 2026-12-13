// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Reports only from the module (core v0.93.0, Mark 13 Dec 2026): Help › Report an issue… and Help › Submit › A scenario…
 *  open core's report window (no GitHub, no Add…), and Send report goes to the relay (a stand-in here), never a browser.
 *    xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.ReportRelayCheck <vmod> <out> */
public final class ReportRelayCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    new File(a[1]).mkdirs(); log = new PrintStream(new FileOutputStream(a[1] + "/report.log"), true, "UTF-8");
    List<String> got = Collections.synchronizedList(new ArrayList<>());
    com.sun.net.httpserver.HttpServer relay = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    relay.createContext("/", ex -> {
      String path = ex.getRequestURI().getPath(); byte[] body = ex.getRequestBody().readAllBytes();
      String text = new String(body, java.nio.charset.StandardCharsets.UTF_8);
      got.add(ex.getRequestMethod() + " " + path + (path.equals("/reports") ? " kind=" + text.replaceAll("(?s).*\"kind\"\\s*:\\s*\"([a-z]+)\".*", "$1") + " title=" + text.replaceAll("(?s).*\"title\"\\s*:\\s*\"([^\"]*)\".*", "$1") : " " + body.length));
      String reply = path.equals("/reports") ? "{\"reportId\":\"r\",\"uploadToken\":\"t\",\"uploads\":[]}" : path.endsWith("/submit") ? "{\"issue\":7,\"url\":\"https://example.invalid/7\"}" : "{}";
      byte[] o = reply.getBytes(java.nio.charset.StandardCharsets.UTF_8); ex.sendResponseHeaders(path.equals("/reports") ? 201 : 200, o.length); ex.getResponseBody().write(o); ex.close();
    });
    relay.start(); System.setProperty("ccue.reportRelay", "http://127.0.0.1:" + relay.getAddress().getPort());
    System.setProperty("ccnue.testReports", "off");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();   // Vassal's first-run dialogs answered
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    Thread.sleep(3000);
    closeVassalDialogs();
    Map<String, JMenuItem> items = new LinkedHashMap<>();
    SwingUtilities.invokeAndWait(() -> { JMenuBar mb = ((JFrame) GameModule.getGameModule().getPlayerWindow()).getJMenuBar();
      for (int i = 0; i < mb.getMenuCount(); i++) walk(mb.getMenu(i), "", items); });
    for (String k : items.keySet()) if (k.matches("(?i).*(report|submit|github).*")) log.println("MENU " + k);
    boolean github = items.keySet().stream().anyMatch(k -> k.contains("GitHub"));
    int ok = 0;
    ok += check(items, "Report an issue…", "Report an issue", null, a[1] + "/report_dialog.png", got, "problem");
    ok += check(items, "A scenario…", "Report an issue", "[Scenario] ", a[1] + "/submit_dialog.png", got, "request");
    log.println("RELAY " + got);
    log.println("CHECK " + (ok == 2 && !github ? "OK" : "FAIL") + " dialogs=" + ok + " GitHub in menus=" + github);
    Runtime.getRuntime().halt(0);
  }
  static int check(Map<String, JMenuItem> items, String label, String title, String titleStart, String shot, List<String> got, String kind) throws Exception {
    JMenuItem it = null; for (Map.Entry<String, JMenuItem> e : items.entrySet()) if (e.getKey().endsWith("› " + label) || e.getKey().equals(label)) it = e.getValue();
    if (it == null) { log.println("NO MENU ITEM " + label); return 0; }
    final JMenuItem item = it; SwingUtilities.invokeLater(item::doClick);
    JDialog dlg = null;
    for (long end = System.currentTimeMillis() + 20000; dlg == null && System.currentTimeMillis() < end; ) {
      Thread.sleep(250);
      for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing() && title.equals(((JDialog) w).getTitle())) dlg = (JDialog) w;
    }
    if (dlg == null) { log.println("NO DIALOG for " + label); return 0; }
    final JDialog d = dlg; List<AbstractButton> bs = new ArrayList<>(); List<JTextField> fs = new ArrayList<>(); List<JTextArea> as = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> collect(d.getContentPane(), bs, fs, as));
    StringBuilder b = new StringBuilder(); for (AbstractButton x : bs) if (x.getText() != null && !x.getText().isEmpty()) b.append("[").append(x.getText()).append("] ");
    String tf = fs.isEmpty() ? null : fs.get(0).getText();
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(d.getWidth(), d.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); d.paint(g); g.dispose(); });
    javax.imageio.ImageIO.write(im, "png", new File(shot));
    boolean bad = b.toString().matches("(?s).*(GitHub|Add…).*");
    log.println("DIALOG " + label + ": " + b + "title field '" + tf + "' GitHub/Add offered: " + bad);
    int before = got.size();
    SwingUtilities.invokeAndWait(() -> { if (!as.isEmpty()) as.get(0).setText("A check from the harness."); });
    AbstractButton send = null; for (AbstractButton x : bs) if ("Send report".equals(x.getText())) send = x;
    if (send == null) { log.println("NO SEND for " + label); return 0; }
    final AbstractButton s = send; SwingUtilities.invokeLater(s::doClick);
    for (long end = System.currentTimeMillis() + 20000; System.currentTimeMillis() < end && got.stream().skip(before).noneMatch(x -> x.endsWith("/submit 0") || x.contains("/submit")); ) Thread.sleep(250);
    Thread.sleep(1000); closeAll();
    List<String> mine = new ArrayList<>(got.subList(before, got.size()));
    boolean kindOk = mine.stream().anyMatch(x -> x.startsWith("POST /reports kind=" + kind + " title=" + (titleStart == null ? "" : titleStart.replace("[", "\\[").replace("]", "\\]"))) || x.startsWith("POST /reports kind=" + kind));
    boolean titleOk = titleStart == null || (tf != null && tf.startsWith(titleStart));
    log.println("SENT " + label + ": " + mine + " kind ok " + kindOk + " title ok " + titleOk);
    return !bad && kindOk && titleOk && mine.stream().anyMatch(x -> x.contains("/submit")) ? 1 : 0;
  }
  static void collect(Container c, List<AbstractButton> bs, List<JTextField> fs, List<JTextArea> as) {
    for (Component k : c.getComponents()) {
      if (k instanceof AbstractButton) bs.add((AbstractButton) k);
      else if (k instanceof JTextField) fs.add((JTextField) k);
      else if (k instanceof JTextArea && ((JTextArea) k).isEditable()) as.add((JTextArea) k);
      if (k instanceof Container) collect((Container) k, bs, fs, as);
    }
  }
  static void walk(JMenuItem m, String path, Map<String, JMenuItem> items) {
    String t = m.getText(); items.put(path + t, m);
    if (m instanceof JMenu) for (int i = 0; i < ((JMenu) m).getItemCount(); i++) { JMenuItem c = ((JMenu) m).getItem(i); if (c != null) walk(c, path + t + " › ", items); }
  }
  static void closeVassalDialogs() throws Exception {
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w.getClass().getSimpleName().equals("UsernameAndPasswordDialog")) w.dispose(); });
  }
  static void closeAll() throws Exception {
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w instanceof Dialog && w.isShowing()) w.dispose(); });
  }
}
