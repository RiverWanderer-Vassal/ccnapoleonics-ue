// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The alpha build in real Vassal (Mark, 19 Dec 2026: "Only the limited scenarios are there and they are encrypted").
 * Run 1 (fresh Vassal home, mode "none"): the alpha window opens at start (no key held), and the only scenario offered
 * is Roliça (built into the code). Then the wave key is stored as the service would store it: the five locked
 * scenarios appear and each one sets out. Run 2 (same home, mode "cached", service unreachable): the stored key still
 * opens all six, so testers can play offline.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccue.diceUrl=<url> -cp "build/mod:$V/*:out" ccnue.vassal.AlphaCheck <vmod> <out> none|cached [keyhex]
 */
public final class AlphaCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1], mode = a[2], key = a.length > 3 ? a[3] : null;
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/alpha.log", true), true, "UTF-8");
    log.println("== AlphaCheck " + mode + " (service " + ccue.vassal.DiceService.url + ")");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 180000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    Thread.sleep(12000);   // the start-up check runs in the background; its window (if any) is answered by OnlineCheck
    int bad = 0;
    log.println("ALPHA BUILD " + CCNUEModule.alpha() + ", waves held " + ccue.vassal.AlphaContent.get().waves());
    if (!CCNUEModule.alpha()) { log.println("FAIL not an alpha build"); bad++; }
    if ("none".equals(mode)) {
      List<String> cached = codes(); CCNUEModule.reloadScenarios(); List<String> before = codes();
      log.println("NO KEY (as first read): " + cached);
      log.println("NO KEY: scenarios " + before);
      if (!before.equals(List.of("B001"))) { log.println("FAIL without a key only Roliça should be offered"); bad++; }
      if (key == null) { log.println("FAIL no key given"); Runtime.getRuntime().halt(1); }
      final String k = key;
      SwingUtilities.invokeAndWait(() -> { Map<String, String> keys = new HashMap<>(); keys.put("w0", k); ccue.vassal.AlphaContent.get().replace(keys); try { gm.getPrefs().save(); } catch (Exception e) { e.printStackTrace(log); } });
      CCNUEModule.reloadScenarios();
    } else ccue.vassal.AlphaContent.get();
    List<String> now = codes();
    log.println("WITH KEY: scenarios " + now);
    List<String> want = List.of("B001", "B003", "B004", "B007", "B010", "EPIC02");
    if (!now.equals(want)) { log.println("FAIL expected " + want); bad++; }
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); Thread.sleep(1500);
    java.lang.reflect.Method start = CCNUEModule.class.getDeclaredMethod("startNew", String.class); start.setAccessible(true);
    for (String sk : new ArrayList<>(CCNUEModule.scenarios().keySet())) {
      final String[] fail = { null };
      SwingUtilities.invokeAndWait(() -> { try { start.invoke(m, sk); if (m.panel != null) m.panel.refresh(); }
        catch (Throwable e) { Throwable c = e.getCause() != null ? e.getCause() : e; fail[0] = String.valueOf(c); c.printStackTrace(log); } });
      Thread.sleep(500);
      String code = m.game == null ? null : m.game.scenario.code;
      if (fail[0] == null && (code == null || m.panel == null)) fail[0] = "no game or battlefield";
      log.println((fail[0] == null ? "SET OUT " : "FAIL ") + code + " " + sk + (fail[0] == null ? "" : ": " + fail[0]));
      if (fail[0] != null) bad++;
      if ("none".equals(mode) && code != null) { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(1440, 875, java.awt.image.BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); gm.getPlayerWindow().paint(g); g.dispose(); });
        javax.imageio.ImageIO.write(im, "png", new File(out, code + ".png")); }
    }
    log.println("CHECK " + mode + ": " + (bad == 0 ? "ALL OK" : bad + " problem(s)"));
    Thread.sleep(500); Runtime.getRuntime().halt(bad == 0 ? 0 : 1);
  }
  static List<String> codes() {
    List<String> c = new ArrayList<>();
    for (String t : CCNUEModule.scenarios().values()) c.add(ccnue.engine.Scenario.parse(t).code);
    Collections.sort(c); return c;
  }
}
