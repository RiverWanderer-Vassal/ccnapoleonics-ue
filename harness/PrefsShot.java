// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
/**
 * The display settings in groups and What I've changed (Mark, 26 Nov 2026), in VASSAL: loads the packaged .vmod as
 * LoadCheck does, changes three display settings, then saves pictures of Preferences' display tab (top and scrolled) and
 * of the What I've changed window, and prints the tab's headings and the changed list. Usage (as LoadCheck):
 *   javac -cp "$V/*" -d out harness/PrefsShot.java
 *   HOME=<empty dir> xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=<same> -cp "out:$V/*" PrefsShot build/CCNapoleonicsUltimate.vmod <outdir>
 */
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import javax.swing.*; import VASSAL.build.GameModule;
public class PrefsShot {
  static JButton button(Container c, String t) { for (Component x : c.getComponents()) { if (x instanceof JButton && t.equals(((JButton) x).getText())) return (JButton) x; if (x instanceof Container) { JButton b = button((Container) x, t); if (b != null) return b; } } return null; }
  static void shot(Window w, File f) throws Exception {
    BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); w.printAll(g); g.dispose(); });
    javax.imageio.ImageIO.write(im, "png", f); System.out.println("SHOT " + f);
  }
  static <T> java.util.List<T> all(Component c, Class<T> k) { java.util.List<T> l = new java.util.ArrayList<>(); if (k.isInstance(c)) l.add(k.cast(c)); if (c instanceof Container) for (Component x : ((Container) c).getComponents()) l.addAll(all(x, k)); return l; }
  static void layoutAll(Component c) { c.doLayout(); if (c instanceof Container) for (Component x : ((Container) c).getComponents()) layoutAll(x); }
  public static void main(String[] a) throws Exception {
    File out = new File(a[1]); out.mkdirs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { } }).start();
    for (int i = 0; i < 240 && GameModule.getGameModule() == null; i++) Thread.sleep(500);
    for (int i = 0; i < 25; i++) { Thread.sleep(1000);
      SwingUtilities.invokeLater(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog) { JButton c = button(((JDialog) w).getContentPane(), "Cancel"); if (c != null && ((JDialog) w).getTitle() != null && ((JDialog) w).getTitle().contains("username")) c.doClick(); } }); }
    GameModule gm = GameModule.getGameModule();
    ClassLoader cl = gm.getDataArchive().getClass().getClassLoader();
    SwingUtilities.invokeAndWait(() -> {
      gm.getPrefs().getOption("ccnue.SOUND").setValue(Boolean.FALSE);
      gm.getPrefs().getOption("ccnue.TILT").setValue(Boolean.TRUE);
      gm.getPrefs().getOption("ccnue.ARROWS").setValue(Boolean.FALSE);
    });
    SwingUtilities.invokeLater(() -> gm.getPrefs().getEditor().getEditAction().actionPerformed(null));
    Thread.sleep(3000);
    JDialog pd = null;
    for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog && all(w, JTabbedPane.class).size() > 0) pd = (JDialog) w;
    if (pd == null) { System.out.println("PREFS NOT OPEN"); System.exit(1); }
    final JDialog d = pd;
    String uiTab = a.length > 2 ? a[2] : "Game Display";
    SwingUtilities.invokeAndWait(() -> {
      d.setSize(1000, 860);
      JTabbedPane tp = all(d, JTabbedPane.class).get(0);
      for (int i = 0; i < tp.getTabCount(); i++) { System.out.println("TAB " + tp.getTitleAt(i)); if (tp.getTitleAt(i).equals(uiTab)) tp.setSelectedIndex(i); }
      d.validate();
    });
    Thread.sleep(800);
    shot(d, new File(out, "prefs_display_top.png"));
    JScrollPane sp = null; for (JScrollPane s : all(d, JScrollPane.class)) if (s.isShowing()) sp = s;
    for (JLabel l : all(d, JLabel.class)) if (l.isShowing() && l.getFont().isBold() && l.getBorder() != null) System.out.println("HEADING " + l.getText());
    for (JButton b : all(d, JButton.class)) if (b.isShowing()) System.out.println("BUTTON " + b.getText());
    if (sp != null) {   // the whole tab at its own size
      final Component view = sp.getViewport().getView(); final BufferedImage[] im = new BufferedImage[1];
      SwingUtilities.invokeAndWait(() -> { Dimension ps = view.getPreferredSize(); System.out.println("TAB SIZE " + ps.width + "x" + ps.height);
        view.setSize(ps); layoutAll(view); im[0] = new BufferedImage(ps.width, ps.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im[0].createGraphics(); g.setColor(new Color(238, 238, 238)); g.fillRect(0, 0, ps.width, ps.height); view.printAll(g); g.dispose(); });
      javax.imageio.ImageIO.write(im[0], "png", new File(out, "prefs_display_full.png")); System.out.println("SHOT full");
    }
    if (false) {
      final JScrollPane fs = sp; int max = fs.getVerticalScrollBar().getMaximum(), step = fs.getViewport().getHeight() - 40;
      for (int y = step, k = 1; y < max && k < 8; y += step, k++) { final int fy = y; SwingUtilities.invokeAndWait(() -> fs.getVerticalScrollBar().setValue(fy)); Thread.sleep(300); shot(d, new File(out, "prefs_display_" + k + ".png")); }
    }
    // What I've changed, from its button on the tab
    JButton ch = null; for (JButton b : all(d, JButton.class)) if (b.getText() != null && b.getText().startsWith("What I")) ch = b;
    if (ch == null) { System.out.println("NO CHANGED BUTTON"); System.exit(1); }
    final JButton fch = ch; SwingUtilities.invokeLater(fch::doClick);
    Thread.sleep(1500);
    for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog && "What I've changed".equals(((JDialog) w).getTitle())) {
      shot(w, new File(out, "changed.png"));
      for (JLabel l : all(w, JLabel.class)) System.out.println("CHANGED " + l.getText().replaceAll("<[^>]+>", ""));
      JButton r = button(((JDialog) w).getContentPane(), "Reset");
      if (r != null) { SwingUtilities.invokeAndWait(r::doClick); Thread.sleep(500); shot(w, new File(out, "changed_after_reset.png"));
        System.out.println("AFTER RESET sound " + gm.getPrefs().getValue("ccnue.SOUND") + " tilt " + gm.getPrefs().getValue("ccnue.TILT") + " arrows " + gm.getPrefs().getValue("ccnue.ARROWS")); }
    }
    System.exit(0);
  }
}
