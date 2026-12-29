// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.ui.I18n;
import ccnue.ui.ViewOptions;
import java.util.List;
import VASSAL.build.GameModule;
import VASSAL.configure.Configurer;

/**
 * What I've changed (Mark, 26 Nov 2026: "there are an awful lot of display options. I need some way to wrangle them"):
 * core {@link ccue.vassal.ChangedSettings} (v0.128.0, moved there from here) with this module's words, groups and
 * sub-option names. The defaults are the ones Restore default settings uses (CCNUEModule.restorable).
 */
final class ChangedSettings {
  private ChangedSettings() {}

  static final ccue.vassal.ChangedSettings.Host HOST = new ccue.vassal.ChangedSettings.Host() {
    @Override public String text(String key, Object... args) { return I18n.t(key, args); }
    @Override public String where(String key) { return ViewOptions.groupOfKey(key).text(); }
    /** A sub-option's name is beside its tick, not in Vassal's name. */
    @Override public String name(Configurer c) { return c instanceof CCNUEModule.SubOption ? ((CCNUEModule.SubOption) c).text.getText() : null; }
    @Override public String prefix() { return "ccnue."; }
  };

  /** The settings away from their default (harness ScreenSwitchCheck). */
  static List<Object[]> changed(List<Object[]> restorable) { return ccue.vassal.ChangedSettings.changed(restorable); }
  static void show(GameModule gm, List<Object[]> restorable, List<Runnable> apply) { show(gm, restorable, apply, null); }
  static void show(GameModule gm, List<Object[]> restorable, List<Runnable> apply, java.awt.Component from) { ccue.vassal.ChangedSettings.show(gm, HOST, restorable, apply, from); }

  /** A group's heading on the display tab. */
  static final class Heading extends ccue.vassal.ChangedSettings.Heading { Heading(String text) { super("ccnue.", text); } }
  /** What I've changed, at the top of the display tab. */
  static final class Row extends ccue.vassal.ChangedSettings.Row { Row(GameModule gm, List<Object[]> restorable, List<Runnable> apply) { super(gm, HOST, restorable, apply); } }
}
