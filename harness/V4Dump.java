// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
/**
 * Epic v4 import, step 1 (9 Nov 2026, Friedland): load a v4 save in the v4 module headless and dump every piece (map,
 * x,y, location, BasicName, name, the listed properties, markers and dynamic properties) for tools/legacy/v4_to_ue.py.
 *   HOME=<dir> xvfb-run -a java -Xmx3g -Duser.home=<dir> -cp "out:$V/*" Dump <v4.vmod> <save.vsav> <out.tsv> "Army,Side,Strength,Cardtype"
 */
import java.awt.*; import java.io.*; import java.util.*; import javax.swing.*;
import VASSAL.build.GameModule; import VASSAL.build.module.Map; import VASSAL.counters.*;
public class Dump {   // (file V4Dump.java: compile it as Dump.java or rename)
  static JButton button(Container c, String t) { for (Component x : c.getComponents()) { if (x instanceof JButton && t.equals(((JButton) x).getText())) return (JButton) x; if (x instanceof Container) { JButton b = button((Container) x, t); if (b != null) return b; } } return null; }
  public static void main(String[] a) throws Exception {
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { e.printStackTrace(); } }).start();
    for (int i = 0; i < 600 && (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isShowing()); i++) Thread.sleep(500);
    Thread.sleep(5000);
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog) { System.out.println("DIALOG " + ((JDialog) w).getTitle()); JButton c = button(((JDialog) w).getContentPane(), "Cancel"); if (c != null && ((JDialog) w).getTitle() != null && ((JDialog) w).getTitle().contains("username")) c.doClick(); } });
    final GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInBackground(new File(a[1])));
    for (int i = 0; i < 240; i++) { Thread.sleep(500); if (gm.getGameState().isGameStarted() && gm.getGameState().getAllPieces().size() > 50) break; }
    Thread.sleep(8000);
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog) System.out.println("DIALOG2 " + ((JDialog) w).getTitle()); });
    PrintWriter out = new PrintWriter(new FileWriter(a[2]));
    String[] props = a.length > 3 ? a[3].split(",") : new String[0];
    SwingUtilities.invokeAndWait(() -> {
      for (GamePiece top : gm.getGameState().getAllPieces()) {
        java.util.List<GamePiece> list = new ArrayList<>(); if (top instanceof VASSAL.counters.Stack) list.addAll(((VASSAL.counters.Stack) top).asList()); else if (top.getParent() == null) list.add(top);
        for (GamePiece gp : list) {
          Map m = gp.getMap(); Point p = gp.getPosition();
          StringBuilder sb = new StringBuilder();
          sb.append(m == null ? "-" : m.getMapName()).append('\t').append(p.x).append(',').append(p.y).append('\t');
          String loc = ""; try { loc = m == null ? "" : m.locationName(p); } catch (Exception e) { }
          sb.append(loc).append('\t').append(gp.getProperty("BasicName")).append('\t').append(gp.getName());
          for (String k : props) sb.append('\t').append(k).append('=').append(gp.getProperty(k));
          GamePiece q = gp; StringBuilder tr = new StringBuilder();
          while (q instanceof Decorator) {
            if (q instanceof Marker) for (String k : ((Marker) q).getKeys()) tr.append(k).append(':').append(q.getProperty(k)).append(';');
            if (q instanceof DynamicProperty) tr.append(((DynamicProperty) q).getKey()).append('=').append(((DynamicProperty) q).getValue()).append(';');
            if (q instanceof Embellishment) tr.append("LAYER[").append(((Embellishment) q).getDescription()).append("]=").append(q.getProperty(((Embellishment) q).getDescription() + "_Level")).append(';');
            q = ((Decorator) q).getInner();
          }
          sb.append('\t').append(tr);
          out.println(sb);
        }
      }
      for (VASSAL.build.module.GlobalOptions o : gm.getComponentsOf(VASSAL.build.module.GlobalOptions.class)) { }
    });
    out.flush(); out.close();
    // global properties
    PrintWriter go = new PrintWriter(new FileWriter(a[2] + ".globals"));
    SwingUtilities.invokeAndWait(() -> {
      for (VASSAL.build.module.properties.GlobalProperty gp : gm.getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class)) go.println(gp.getConfigureName() + "=" + gp.getPropertyValue());
    });
    go.close();
    System.exit(0);
  }
}
