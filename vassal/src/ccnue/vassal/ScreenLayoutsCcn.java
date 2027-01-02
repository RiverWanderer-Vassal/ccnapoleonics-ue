// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.configure.Configurer;
import ccnue.ui.I18n;
import ccue.setup.Profile;
import ccue.ui.BattlefieldWindow;
import ccue.ui.ChatPlace;
import ccue.ui.ScreenLayouts;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;

/**
 * CCN's layouts for each set of screens (core v0.49.0 ScreenLayouts; Mark, 26 Nov 2026: "can we do anything to help folks
 * get their preferred laptop and desktop configs auto setup on start?"). What CCN keeps for a set of screens: where the
 * chat sits, the main window, the hand layout, the hand, second hand and rack windows, and the battlefield's own window.
 * Plugging in a monitor or unplugging it puts back what was left on that set of screens; a set seen for the first time
 * after another kind (a laptop's screen, then a big one) starts from that kind's layout ({@link #start}); the very first
 * set this computer shows keeps the layout the player has now.
 */
final class ScreenLayoutsCcn {
  private ScreenLayoutsCcn() {}
  static String lastSig;

  static void install(CCNUEModule m, GameModule gm) {
    ScreenLayouts.add(ScreenLayouts.chat());
    // the main window: kept per set of screens and put back when the screens change, but not at launch, where it fits
    // the page it shows (Mark, 9 Dec 2026; CCNUEModule.fitWindow)
    ScreenLayouts.Part main = ScreenLayouts.window("main", gm::getPlayerWindow);
    ScreenLayouts.add(ScreenLayouts.part("main", main::get, v -> { if (m.layoutsStarted) main.set(v); }));
    ScreenLayouts.add(ScreenLayouts.part("handLayout", () -> value(gm, "ccnue.HAND_LAYOUT"), v -> set(m, gm, "ccnue.HAND_LAYOUT", v)));
    ScreenLayouts.add(ScreenLayouts.part("cardWindows", () -> node("ccnue/cardWindows"), v -> { putNode("ccnue/cardWindows", v); windows(m); }));
    ScreenLayouts.add(ScreenLayouts.part("battlefield", () -> (BattlefieldWindow.wanted() ? "1" : "0") + "|" + node(BattlefieldWindow.prefsNode), v -> {
      int bar = v.indexOf('|'); if (bar < 0) return;
      putNode(BattlefieldWindow.prefsNode, v.substring(bar + 1));
      BattlefieldWindow.setWanted(v.startsWith("1"));
      windows(m);
    }));
    // the hand column's width (#155; Mark, 22 Dec 2026: "You store user preferences per screen setup that they use, with
    // basic defaults for small screen and desktop sized"): the width dragged on this set of screens; none kept: the start
    // from the window's height (one sideways card on a laptop, about 190 px on a 4K desk screen)
    ScreenLayouts.add(ScreenLayouts.part("handColumn", () -> node(ccnue.ui.GamePanel.HAND_NODE), v -> {
      if (v == null || v.isEmpty()) Preferences.userRoot().node(ccnue.ui.GamePanel.HAND_NODE).remove("w"); else putNode(ccnue.ui.GamePanel.HAND_NODE, v);
      if (m.panel != null) SwingUtilities.invokeLater(m.panel::applyHandWidth);
    }));
    // the tutorial's windows as the player left them (with a battlefield, and the coach on its own; Marc Gliddon, alpha,
    // 23 Dec 2026, issue 165): a set of screens with none kept opens them at their own fitted size
    ScreenLayouts.add(ScreenLayouts.part("lessonWindows", () -> node(ccnue.ui.LessonWindow.NODE), v -> {
      if (v == null || v.isEmpty()) clearNode(ccnue.ui.LessonWindow.NODE); else putNode(ccnue.ui.LessonWindow.NODE, v);
    }));
    ScreenLayouts.firstTime = sig -> {
      clearNode(ccnue.ui.LessonWindow.NODE);   // another set of screens' lesson windows would not fit these
      // a set of screens seen for the first time: the hand column starts from its height, not another set's width
      Preferences.userRoot().node(ccnue.ui.GamePanel.HAND_NODE).remove("w");
      if (m.panel != null) SwingUtilities.invokeLater(m.panel::applyHandWidth);
      boolean known = lastSig != null;   // a new set of screens after another: its kind's layout when the kind changed
      if (known && ScreenLayouts.looksLikeLaptop(sig) != ScreenLayouts.looksLikeLaptop(lastSig))
        start(m, ScreenLayouts.looksLikeLaptop(sig) ? Profile.Screen.LAPTOP : Profile.Screen.DESKTOP);
    };
    ScreenLayouts.onSwitch = sig -> {
      lastSig = sig;
      if (m.panel != null && m.panel.isShowing()) m.panel.note(I18n.t("ui.screens.switched"));
    };
    // once the main window is up and VASSAL has put it where it was: put back this set of screens' layout, then watch
    javax.swing.Timer t = new javax.swing.Timer(1500, null);
    t.addActionListener(e -> {
      if (!gm.getPlayerWindow().isShowing()) return;
      t.stop();
      ScreenLayouts.start("ccnue");
      lastSig = ScreenLayouts.signature();
      m.layoutsStarted = true;
      PreGameBar.apply();   // the kept chat place may have just opened the chat: none on the Start Screen
      if (m.shownCard != null) m.fitWindow(m.shownCard);   // the launch size: the page shown, within the screen
    });
    t.start();
  }

  /**
   * The layout a kind of screen starts from (the Quick setup's "Where do you usually play?", and a new set of screens of
   * the other kind): a laptop has today's defaults (the chat below the battlefield, the hands as the layout chooses, the
   * battlefield in the main window); a desk the chat in a column on the right, the room the big screen has.
   */
  static void start(CCNUEModule m, Profile.Screen s) {
    boolean desk = s == Profile.Screen.DESKTOP;
    ChatPlace.setPlace(desk ? ChatPlace.Place.RIGHT : ChatPlace.Place.BELOW);
    GameModule gm = GameModule.getGameModule();
    if (!desk && gm != null) {
      set(m, gm, "ccnue.HAND_LAYOUT", "AUTO");
      if (BattlefieldWindow.wanted() || BattlefieldWindow.isOpen()) { BattlefieldWindow.setWanted(false); windows(m); }
    }
  }

  static void windows(CCNUEModule m) { if (m.panel != null) SwingUtilities.invokeLater(m.panel::windowLayoutRestored); }

  static String value(GameModule gm, String key) { Configurer c = gm.getPrefs().getOption(key); return c == null ? null : c.getValueString(); }
  /** An enum preference by its value or its mode name (HAND_LAYOUT's labels are translated). */
  static void set(CCNUEModule m, GameModule gm, String key, String v) {
    Configurer c = gm.getPrefs().getOption(key); if (c == null || v == null) return;
    if (c instanceof VASSAL.configure.StringEnumConfigurer && "ccnue.HAND_LAYOUT".equals(key)) {
      String[] vals = ((VASSAL.configure.StringEnumConfigurer) c).getValidValues(), modes = ccue.ui.HandWin.choices(ccnue.ui.ViewOptions.HAND_LAYOUTS);
      for (int i = 0; i < modes.length && i < vals.length; i++) if (modes[i].equals(v)) v = vals[i];
    }
    if (v.equals(c.getValueString())) return;
    boolean hand = "ccnue.HAND_LAYOUT".equals(key);
    if (hand) CCNUEModule.handQuiet = true;
    try { c.setValue(v); } finally { if (hand) CCNUEModule.handQuiet = false; }
    for (Runnable r : m.prefsApply) try { r.run(); } catch (RuntimeException e) { }
  }

  /** A java.util.prefs node's values as one line ("k=v" joined by tabs), and back. */
  static String node(String path) {
    try {
      Preferences p = Preferences.userRoot().node(path);
      StringBuilder b = new StringBuilder();
      String[] keys = p.keys(); java.util.Arrays.sort(keys);
      for (String k : keys) { if (b.length() > 0) b.append('\t'); b.append(k).append('=').append(p.get(k, "")); }
      return b.toString();
    } catch (Exception e) { return null; }
  }
  static void clearNode(String path) { try { Preferences.userRoot().node(path).clear(); } catch (Exception ignored) { } }
  static void putNode(String path, String v) {
    if (v == null || v.isEmpty()) return;
    Preferences p = Preferences.userRoot().node(path);
    for (String kv : v.split("\t")) { int i = kv.indexOf('='); if (i > 0) p.put(kv.substring(0, i), kv.substring(i + 1)); }
  }
}
