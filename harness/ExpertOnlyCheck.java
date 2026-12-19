// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import ccnue.ui.ViewOptions;
import ccnue.ui.ViewOptions.Opt;
import ccue.setup.Profile;
import java.io.*;
import javax.swing.*;

/**
 * Zoom and figures are switched on by hand only (Mark, 16 Dec 2026: "these settings should only be enabled manually in a
 * kind of expert mode"; core standard "Zoom and figures are switched on by hand"). On a new install the battle close-up,
 * its "in figures" sub-option and the Figures view are all off; no Quick setup answer other than Units: Figures switches
 * any of them on (every Show level, play level, help level, play style and earlier module tried); and a close-up the
 * player switched on by hand stays on through every Show level.
 *   xvfb-run -a java -Duser.home=<new empty folder> -cp "build/mod:$V/*:out" ccnue.vassal.ExpertOnlyCheck <vmod> <out>
 */
public final class ExpertOnlyCheck {
  static PrintStream log; static int fails;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/expert-only.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    Thread.sleep(3000);
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    QuickSetupCcn q = new QuickSetupCcn(m);
    SwingUtilities.invokeAndWait(() -> {
      check("new install: close-up off", !ViewOptions.on(Opt.BATTLE_CLOSEUP));
      check("new install: close-up in figures off", !ViewOptions.on(Opt.CLOSEUP_FIGURES));
      check("new install: units not figures (" + ViewOptions.pieces() + ")", !"FIGURES".equals(ViewOptions.pieces()));
      check("new install reads as Show Standard (" + q.current().show + ")", q.current().show == Profile.Show.STANDARD);
      // every answer but Units: Figures, one at a time and then each Show level again on top
      for (Profile.Show s : Profile.Show.values()) apply(q, p -> p.show = s, "show " + s);
      for (Profile.Automation x : Profile.Automation.values()) apply(q, p -> p.automation = x, "automation " + x);
      for (Profile.BoardHelp x : Profile.BoardHelp.values()) apply(q, p -> p.help = x, "help " + x);
      for (Profile.Style x : Profile.Style.values()) apply(q, p -> p.style = x, "style " + x);
      for (Profile.Experience x : Profile.Experience.values()) apply(q, p -> p.experience = x, "experience " + x);
      for (Profile.Show s : Profile.Show.values()) apply(q, p -> p.show = s, "show again " + s);
      // the Show level read back as set (the close-up plays no part in it)
      for (Profile.Show s : Profile.Show.values()) { Profile p = q.current(); p.show = s; q.apply(p); check("show " + s + " reads back (" + q.current().show + ")", q.current().show == s); }
      // the close-up switched on by hand stays on through every Show level
      gm.getPrefs().setValue(QuickSetupCcn.key(Opt.BATTLE_CLOSEUP), true); gm.getPrefs().setValue(QuickSetupCcn.key(Opt.CLOSEUP_FIGURES), true);
      for (Runnable r : m.prefsApply) r.run();
      for (Profile.Show s : Profile.Show.values()) {
        Profile p = q.current(); p.show = s == q.current().show ? (s == Profile.Show.BRISK ? Profile.Show.CINEMATIC : Profile.Show.BRISK) : s; q.apply(p); p = q.current(); p.show = s; q.apply(p);
        check("by hand, kept at show " + s, ViewOptions.on(Opt.BATTLE_CLOSEUP) && ViewOptions.on(Opt.CLOSEUP_FIGURES));
      }
    });
    log.println(fails == 0 ? "ALL OK" : fails + " FAILED"); Thread.sleep(500); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }
  static void apply(QuickSetupCcn q, java.util.function.Consumer<Profile> f, String what) {
    Profile p = q.current(); f.accept(p); q.apply(p);
    check(what + ": close-up off", !ViewOptions.on(Opt.BATTLE_CLOSEUP));
    check(what + ": close-up in figures off", !ViewOptions.on(Opt.CLOSEUP_FIGURES));
    check(what + ": units not figures (" + ViewOptions.pieces() + ")", !"FIGURES".equals(ViewOptions.pieces()));
  }
  static void check(String what, boolean ok) { if (!ok) fails++; log.println((ok ? "ok   " : "FAIL ") + what); }
}
