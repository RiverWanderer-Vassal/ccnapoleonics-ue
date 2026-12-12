// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
/**
 * Epic v4 import, step 3: load a UE history (start + the CONVERT override) in the packaged UE module, put each player on
 * his side (id|name|side, the ids from the old save's roster) and save it.
 *   HOME=<dir> xvfb-run -a java -Duser.home=<dir> -cp "out:$V/*" MakeSave build/CCNapoleonicsUltimate.vmod EPIC15 history.txt out.vsav "id|name|French" "id|name|Allies"
 */
import java.awt.*; import java.io.*; import java.nio.file.*; import java.util.*; import javax.swing.*;
import VASSAL.build.GameModule; import VASSAL.build.Buildable; import VASSAL.build.module.PlayerRoster; import VASSAL.command.Command;
public class MakeSave {
  static JButton button(Container c, String t) { for (Component x : c.getComponents()) { if (x instanceof JButton && t.equals(((JButton) x).getText())) return (JButton) x; if (x instanceof Container) { JButton b = button((Container) x, t); if (b != null) return b; } } return null; }
  static void fill(Container c) { for (Component x : c.getComponents()) { if (x instanceof javax.swing.text.JTextComponent && ((javax.swing.text.JTextComponent) x).isEditable()) ((javax.swing.text.JTextComponent) x).setText("Friedland, French turn 6, continued from Epic v4 (Mark and Lars)"); if (x instanceof Container) fill((Container) x); } }
  public static void main(String[] a) throws Exception {
    // a: vmod, scenarioKeyCode, historyFile, out.vsav, then id|name|side ...
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { } }).start();
    for (int i = 0; i < 240 && GameModule.getGameModule() == null; i++) Thread.sleep(500);
    for (int i = 0; i < 20; i++) { Thread.sleep(1000);
      SwingUtilities.invokeLater(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog) { JButton c = button(((JDialog) w).getContentPane(), "Cancel"); if (c != null && ((JDialog) w).getTitle() != null && ((JDialog) w).getTitle().contains("username")) c.doClick(); } }); }
    final GameModule gm = GameModule.getGameModule();
    System.out.println("module up"); System.out.flush();
    new Thread(() -> { try { while (true) { Thread.sleep(5000); StringBuilder sb = new StringBuilder("WINDOWS:"); for (Window w : Window.getWindows()) if (w.isVisible()) sb.append(" [").append(w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : w.getClass().getSimpleName()).append("]"); System.out.println(sb); System.out.flush(); } } catch (Exception e) { } }).start();
    final java.util.List<String> hist = Files.readAllLines(Paths.get(a[2]));
    final Object[] err = { null };
    SwingUtilities.invokeLater(() -> { try {
      if (!gm.getGameState().isGameStarted()) gm.getGameState().setup(true);
      Object mod = null; for (Buildable b : gm.getBuildables()) if (b.getClass().getName().equals("ccnue.vassal.CCNUEModule")) mod = b;
      Class<?> mc = mod.getClass();
      java.lang.reflect.Method sc = mc.getDeclaredMethod("scenarios"); sc.setAccessible(true);
      @SuppressWarnings("unchecked") Map<String, String> m = (Map<String, String>) sc.invoke(null);
      String key = null; for (Map.Entry<String, String> e : m.entrySet()) if (e.getValue().startsWith("code: " + a[1] + "\n")) key = e.getKey();
      System.out.println("scenario key " + key);
      java.lang.reflect.Method ls = mc.getDeclaredMethod("loadState", String.class, java.util.List.class); ls.setAccessible(true);
      ls.invoke(mod, key, hist);
      PlayerRoster pr = gm.getComponentsOf(PlayerRoster.class).get(0);
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) new PlayerRoster.Remove(pr, pi.playerId).execute();
      for (int i = 4; i < a.length; i++) { String[] p = a[i].split("\\|"); new PlayerRoster.Add(pr, p[0], p[1], p[2]).execute(); }
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) System.out.println("ROSTER " + pi.playerName + " -> " + pi.getSide());
    } catch (Throwable t) { err[0] = t; t.printStackTrace(); } });
    Thread.sleep(15000);
    System.out.println("saving"); System.out.flush();
    SwingUtilities.invokeLater(() -> { try { gm.getGameState().saveGame(new File(a[3])); } catch (Exception e) { e.printStackTrace(); } });
    for (int i = 0; i < 30 && !new File(a[3]).exists(); i++) {
      Thread.sleep(1000);
      SwingUtilities.invokeLater(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog && "Enter File Comments".equals(((JDialog) w).getTitle())) {
        JDialog d = (JDialog) w; fill(d.getContentPane());
        for (String t : new String[] { "Ok", "OK", "Save" }) { JButton b = button(d.getContentPane(), t); if (b != null) { b.doClick(); break; } }
      } });
    }
    Thread.sleep(3000);
    System.out.println("SAVED " + new File(a[3]).length());
    System.exit(0);
  }
}
