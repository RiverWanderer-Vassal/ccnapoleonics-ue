// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
/**
 * Release check (6 Nov 2026, after 0.1.72 could not start): loads the packaged .vmod in VASSAL on its own (nothing but
 * VASSAL on the classpath, as a player loads it), dismisses the first-run name dialog and saves a screenshot. Then look
 * in the fresh VASSAL home's errorLog for ERROR (none expected) and for the module's version line. Usage:
 *   javac -cp "$V/*" -d out harness/LoadCheck.java
 *   HOME=<empty dir> xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=<same> -cp "out:$V/*" LoadCheck build/CCNapoleonicsUltimate.vmod shot.png
 *   grep -E "ERROR|version" <same>/Library/.../errorLog (find <same> -name "errorLog*")
 */
import java.awt.*; import javax.swing.*; import VASSAL.build.GameModule;
public class LoadCheck {
  static JButton button(Container c, String t) { for (Component x : c.getComponents()) { if (x instanceof JButton && t.equals(((JButton) x).getText())) return (JButton) x; if (x instanceof Container) { JButton b = button((Container) x, t); if (b != null) return b; } } return null; }
  public static void main(String[] a) throws Exception {
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { } }).start();
    for (int i = 0; i < 240 && GameModule.getGameModule() == null; i++) Thread.sleep(500);
    for (int i = 0; i < 25; i++) { Thread.sleep(1000);
      SwingUtilities.invokeLater(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog) { JButton c = button(((JDialog) w).getContentPane(), "Cancel"); if (c != null && ((JDialog) w).getTitle() != null && ((JDialog) w).getTitle().contains("username")) c.doClick();
        JButton look = button(((JDialog) w).getContentPane(), "New look"); if (look != null) look.doClick(); } }); }   // the first-run layout question (v4 / v5 / New look) holds the module's build until answered
    // the edition and its pages under VASSAL's own loader (cc-ue-core standards, "A Guest removes data, not classes"):
    // which build this is, then the start page and About opened; any failure is printed and the pages line is not
    final Object[] mod = { null };
    for (Object o : GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.Buildable.class)) if (o.getClass().getName().equals("ccnue.vassal.CCNUEModule")) mod[0] = o;
    if (mod[0] == null) System.out.println("LOADCHECK NO MODULE COMPONENT");
    else {
      Class<?> c = mod[0].getClass();
      java.lang.reflect.Field f = c.getDeclaredField("GUEST"); f.setAccessible(true);
      System.out.println("LOADCHECK GUEST " + f.getBoolean(null));
      try { java.lang.reflect.Field pb = c.getDeclaredField("PUBLIC"); pb.setAccessible(true); System.out.println("LOADCHECK PUBLIC " + pb.getBoolean(null)); } catch (NoSuchFieldException e) { }
      try { java.lang.reflect.Field st = c.getDeclaredField("STYLE"); st.setAccessible(true); System.out.println("LOADCHECK STYLE " + st.getInt(null)); } catch (NoSuchFieldException e) { }   // 0 v4, 1 v5, 2 new
      final boolean[] ok = { true };
      SwingUtilities.invokeAndWait(() -> {
        try {
          java.lang.reflect.Method m = c.getDeclaredMethod("showAbout", boolean.class); m.setAccessible(true); m.invoke(mod[0], false);
          java.lang.reflect.Method st = c.getDeclaredMethod("showStart"); st.setAccessible(true); st.invoke(mod[0]);
        } catch (Throwable e) { ok[0] = false; System.out.println("LOADCHECK PAGE FAILED " + (e.getCause() != null ? e.getCause() : e)); }
      });
      Thread.sleep(2000);
      boolean about = false;
      for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog && ((JDialog) w).getTitle() != null && ((JDialog) w).getTitle().startsWith("About")) about = true;
      if (!about) System.out.println("LOADCHECK ABOUT NOT SHOWN");
      if (ok[0] && about) System.out.println("LOADCHECK PAGES OK");
      // the art and sounds from their own folders (art/, sounds/), not images/ (core standards, "Art outside images/")
      try {
        Class<?> art = c.getClassLoader().loadClass("ccnue.ui.Art");
        Object im = art.getMethod("get", String.class).invoke(null, "aid_AUSTRIAN-1.png");
        Object snd = art.getMethod("stream", String.class).invoke(null, "snd_banner_gain.wav");
        System.out.println(im != null && snd != null ? "LOADCHECK ART OK" : "LOADCHECK ART MISSING image " + (im != null) + " sound " + (snd != null));
        if (snd instanceof java.io.Closeable) ((java.io.Closeable) snd).close();
      } catch (Throwable e) { System.out.println("LOADCHECK ART FAILED " + e); }
    }
    Runtime.getRuntime().exec(new String[] { "import", "-window", "root", a[1] }).waitFor();
    System.exit(0);
  }
}
