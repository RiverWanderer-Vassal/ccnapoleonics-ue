// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import VASSAL.build.GameModule;
import java.awt.*; import java.awt.image.BufferedImage; import java.io.*; import java.util.*; import java.util.List; import javax.imageio.ImageIO; import javax.swing.*;
public class ServerShot {
  public static void main(String[] a) throws Exception {
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1600, 1000));
    Thread.sleep(1500);
    if (a.length > 2) {   // start a game first: the server controls must still open beside it
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
      Thread.sleep(800);
      ccnue.vassal.CCNUEModule m = ccnue.vassal.CCNUEModule.getInstance();
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method st = ccnue.vassal.CCNUEModule.class.getDeclaredMethod("startNew", String.class); st.setAccessible(true);
        java.lang.reflect.Method sm = ccnue.vassal.CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Object k : ((java.util.Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith(a[2])) key = String.valueOf(k);
        st.invoke(m, key); } catch (Exception e) { e.printStackTrace(); } });
      Thread.sleep(2500);
    }
    List<AbstractButton> bs = new ArrayList<>(); find(gm.getToolBar(), bs);
    for (AbstractButton b : bs) System.out.println("BTN '" + b.getText() + "' tip=" + b.getToolTipText());
    for (int i = 0; i < Integer.getInteger("pre", 0); i++) for (AbstractButton b : bs) if (String.valueOf(b.getToolTipText()).toLowerCase().contains("server controls")) { SwingUtilities.invokeAndWait(b::doClick); Thread.sleep(500); }
    if (Boolean.getBoolean("ours")) {   // our "Play online…" button (its message dialog is closed by the timer below)
      new javax.swing.Timer(1200, e -> { for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) { System.out.println("DIALOG closed"); w.dispose(); } }).start();
      for (AbstractButton b : bs) if (String.valueOf(b.getText()).startsWith("Play online")) { System.out.println("CLICK ours"); SwingUtilities.invokeLater(b::doClick); }
      Thread.sleep(2500);
      if (Boolean.getBoolean("twice")) { for (AbstractButton b : bs) if (String.valueOf(b.getText()).startsWith("Play online")) SwingUtilities.invokeLater(b::doClick); Thread.sleep(2500); }
    } else
    for (AbstractButton b : bs) if (String.valueOf(b.getToolTipText()).toLowerCase().contains("server controls")) { System.out.println("CLICK " + b.getToolTipText()); SwingUtilities.invokeAndWait(b::doClick); }
    Thread.sleep(1500);
    for (VASSAL.chat.ui.ChatServerControls sc : java.util.Collections.singletonList(gm.getServerControls())) {
      JPanel cp = sc.getControls(); Object sp = null; try { java.lang.reflect.Field f = VASSAL.chat.ui.ChatServerControls.class.getDeclaredField("splitPane"); f.setAccessible(true); sp = f.get(sc); } catch (Exception e) { }
      System.out.println("DIAG controls showing=" + cp.isShowing() + " visible=" + cp.isVisible() + " top=" + (cp.getTopLevelAncestor() == null ? null : cp.getTopLevelAncestor().getClass().getSimpleName()) + " parent=" + (cp.getParent() == null ? null : cp.getParent().getClass().getSimpleName()) + " split=" + sp + " size=" + cp.getSize() + " single=" + VASSAL.build.module.GlobalOptions.getInstance().isUseSingleWindow());
    }
    dump(gm.getPlayerWindow().getContentPane(), "");
    SwingUtilities.invokeAndWait(() -> { try { JFrame w = gm.getPlayerWindow(); w.validate(); BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); w.getRootPane().paint(g); g.dispose(); ImageIO.write(im, "png", new File(a[1])); } catch (Exception e) { e.printStackTrace(); } });
    Runtime.getRuntime().halt(0);
  }
  static void find(Container c, List<AbstractButton> o) { for (Component k : c.getComponents()) { if (k instanceof AbstractButton) o.add((AbstractButton) k); if (k instanceof Container) find((Container) k, o); } }
  static void dump(Container c, String ind) { if (ind.length() > 14) return; for (Component k : c.getComponents()) { System.out.println(ind + k.getClass().getSimpleName() + " " + k.getBounds().width + "x" + k.getBounds().height + " vis=" + k.isVisible()); if (k instanceof Container) dump((Container) k, ind + "  "); } }
}
