// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
/**
 * A layout for each set of screens (core v0.49.0 ScreenLayouts; Mark, 26 Nov 2026), in Vassal: loads the packaged .vmod
 * as LoadCheck does, then plays a monitor plugged in and unplugged by telling ScreenLayouts the screens changed (Xvfb
 * cannot plug a monitor in): the laptop's layout kept, the desk's starting layout, each put back on its screens. Also
 * checks the chat's place is listed in What I've changed and the Quick setup's screen answer. Prints OK or FAIL lines.
 *   javac -cp "$V/*" -d out harness/ScreenSwitchCheck.java
 *   HOME=<empty dir> xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=<same> -cp "out:$V/*" ScreenSwitchCheck build/CCNapoleonicsUltimate.vmod <outdir>
 */
import java.awt.*; import java.awt.image.BufferedImage; import java.io.File; import java.lang.reflect.*; import javax.swing.*; import VASSAL.build.GameModule;
public class ScreenSwitchCheck {
  static int bad;
  static void check(boolean ok, String what) { System.out.println((ok ? "OK   " : "FAIL ") + what); if (!ok) bad++; }
  static JButton button(Container c, String t) { for (Component x : c.getComponents()) { if (x instanceof JButton && t.equals(((JButton) x).getText())) return (JButton) x; if (x instanceof Container) { JButton b = button((Container) x, t); if (b != null) return b; } } return null; }
  static void collect(Container c, java.util.List<String> l) { for (Component x : c.getComponents()) { if (x instanceof AbstractButton) l.add(((AbstractButton) x).getText()); if (x instanceof Container) collect((Container) x, l); } }
  static Object call(Class<?> k, String m, Object... a) throws Exception {
    for (Method x : k.getDeclaredMethods()) if (x.getName().equals(m) && x.getParameterCount() == a.length) { x.setAccessible(true); return x.invoke(null, a); }
    throw new NoSuchMethodException(m);
  }
  static Object edt(Callable c) throws Exception { Object[] r = new Object[1]; Exception[] e = new Exception[1]; SwingUtilities.invokeAndWait(() -> { try { r[0] = c.call(); } catch (Exception x) { e[0] = x; } }); if (e[0] != null) throw e[0]; return r[0]; }
  interface Callable { Object call() throws Exception; }
  static void shot(Window w, File f) throws Exception {
    BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); w.printAll(g); g.dispose(); });
    javax.imageio.ImageIO.write(im, "png", f); System.out.println("SHOT " + f);
  }
  public static void main(String[] a) throws Exception {
    File out = new File(a[1]); out.mkdirs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { } }).start();
    for (int i = 0; i < 240 && GameModule.getGameModule() == null; i++) Thread.sleep(500);
    for (int i = 0; i < 25; i++) { Thread.sleep(1000);
      SwingUtilities.invokeLater(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog) { JButton c = button(((JDialog) w).getContentPane(), "Cancel"); if (c != null && ((JDialog) w).getTitle() != null && ((JDialog) w).getTitle().contains("username")) c.doClick(); } }); }
    GameModule gm = GameModule.getGameModule();
    System.out.println("LOADED " + gm); for (Window w : Window.getWindows()) if (w.isVisible()) System.out.println("WINDOW " + w.getClass().getSimpleName() + " " + (w instanceof Dialog ? ((Dialog) w).getTitle() + " modal=" + ((Dialog) w).isModal() : w instanceof Frame ? ((Frame) w).getTitle() : ""));
    for (int round = 0; round < 6; round++, Thread.sleep(2500)) for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog && ((Dialog) w).isModal()) {   // the first opening's Quick setup: Skip
      java.util.List<String> names = new java.util.ArrayList<>(); collect(((JDialog) w).getContentPane(), names); System.out.println("BUTTONS " + names);
      for (String t : new String[] { "New look", "Skip setup", "Cancel", "Accept" }) { JButton b = button(((JDialog) w).getContentPane(), t); if (b != null) SwingUtilities.invokeLater(b::doClick); }
    }
    Thread.sleep(1500);
    Object mod = null; for (Object o : gm.getComponentsOf(Object.class)) if (o.getClass().getName().equals("ccnue.vassal.CCNUEModule")) mod = o;
    ClassLoader cl = mod.getClass().getClassLoader();
    Class<?> sl = Class.forName("ccue.ui.ScreenLayouts", true, cl), cp = Class.forName("ccue.ui.ChatPlace", true, cl);
    Class<?> place = Class.forName("ccue.ui.ChatPlace$Place", true, cl);
    Field cur = sl.getDeclaredField("current"); cur.setAccessible(true);
    for (int i = 0; i < 20 && cur.get(null) == null; i++) Thread.sleep(500);
    edt(() -> call(sl, "stop"));   // the real screens are not looked at again: this check tells it the screens changed
    String lap = (String) cur.get(null); System.out.println("STARTED " + lap);
    check(lap != null, "ScreenLayouts started on " + lap);
    check((Boolean) call(sl, "known", lap), "this set of screens kept");
    java.util.function.Supplier<String> chat = () -> { try { return String.valueOf(call(cp, "place")); } catch (Exception e) { return "?"; } };
    java.util.function.Supplier<String> hand = () -> String.valueOf(gm.getPrefs().getOption("ccnue.HAND_LAYOUT").getValueString());
    Object[] places = place.getEnumConstants(); Object WINDOW = null; for (Object p : places) if (p.toString().equals("WINDOW")) WINDOW = p;
    String[] handVals = ((VASSAL.configure.StringEnumConfigurer) gm.getPrefs().getOption("ccnue.HAND_LAYOUT")).getValidValues();
    check(chat.get().equals("BELOW"), "chat below at first: " + chat.get());

    // on the laptop: the chat in its own window, the hands in a column
    final Object W = WINDOW;
    edt(() -> { call(cp, "setPlace", W); gm.getPrefs().getOption("ccnue.HAND_LAYOUT").setValue(handVals[2]); call(sl, "seen", lap); return null; });
    Thread.sleep(800);
    check(chat.get().equals("WINDOW") && hand.get().equals(handVals[2]), "laptop arranged: " + chat.get() + ", " + hand.get());

    // a monitor plugged in, the first time: the desk's layout (the chat on the right)
    String desk = "2560x1440+" + lap;
    edt(() -> call(sl, "seen", desk)); Thread.sleep(1200);
    check(chat.get().equals("RIGHT"), "new desk: chat on the right: " + chat.get());
    edt(() -> { gm.getPrefs().getOption("ccnue.HAND_LAYOUT").setValue(handVals[3]); call(sl, "seen", desk); return null; });
    Thread.sleep(500);
    shot(gm.getPlayerWindow(), new File(out, "desk.png"));

    // unplugged: the laptop's layout back
    edt(() -> call(sl, "seen", lap)); Thread.sleep(1200);
    check(chat.get().equals("WINDOW") && hand.get().equals(handVals[2]), "laptop's layout back: " + chat.get() + ", " + hand.get());
    // plugged in again: the desk's
    edt(() -> call(sl, "seen", desk)); Thread.sleep(1200);
    check(chat.get().equals("RIGHT") && hand.get().equals(handVals[3]), "desk's layout back: " + chat.get() + ", " + hand.get());
    check(String.valueOf(gm.getPrefs().getOption("ccnue.CHAT_PLACE").getValueString()).equals("On the right"), "Preferences shows it: " + gm.getPrefs().getOption("ccnue.CHAT_PLACE").getValueString());

    // What I've changed lists the chat's place
    Field rf = mod.getClass().getDeclaredField("restorable"); rf.setAccessible(true);
    Class<?> cs = Class.forName("ccnue.vassal.ChangedSettings", true, cl);
    java.util.List<?> ch = (java.util.List<?>) call(cs, "changed", rf.get(mod));
    boolean listed = false; for (Object r : ch) if (((VASSAL.configure.Configurer) ((Object[]) r)[0]).getKey().equals("ccnue.CHAT_PLACE")) listed = true;
    check(listed, "What I've changed lists where the chat sits (" + ch.size() + " changed)");

    // the Quick setup: the answer the screens suggest (Xvfb's one 1440 screen: a laptop)
    Class<?> qs = Class.forName("ccnue.vassal.QuickSetupCcn", true, cl);
    Constructor<?> k = qs.getDeclaredConstructors()[0]; k.setAccessible(true); Object q = k.newInstance(mod);
    Method cm = qs.getDeclaredMethod("current"); cm.setAccessible(true);
    Object prof = edt(() -> cm.invoke(q));
    check(String.valueOf(prof.getClass().getField("screen").get(prof)).equals("LAPTOP"), "Quick setup starts on Laptop here");
    Method off = qs.getDeclaredMethod("offersScreen"); off.setAccessible(true);
    check(Boolean.TRUE.equals(off.invoke(q)), "Quick setup asks where you play");

    // Restore default settings forgets the layouts
    edt(() -> call(sl, "forget")); check(!(Boolean) call(sl, "known", lap) && !(Boolean) call(sl, "known", desk), "forget clears them");
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}
