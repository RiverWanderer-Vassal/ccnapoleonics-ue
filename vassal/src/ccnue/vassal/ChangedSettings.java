// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.ui.I18n;
import ccnue.ui.Tip;
import ccnue.ui.ViewOptions;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.configure.Configurer;

/**
 * What I've changed (Mark, 26 Nov 2026: "there are an awful lot of display options. I need some way to wrangle them"):
 * every saved setting of this module that is not at its default, with what it is, what the default is, a Reset for each
 * and Reset all. Opened from the Display menu and from the top of Preferences' display tab. The defaults are the ones
 * Restore default settings uses (CCNUEModule.restorable); VASSAL's own settings are not touched. Possibly core: the
 * seam is a list of (setting, default) pairs and the runnables that apply the settings.
 */
final class ChangedSettings {
  private ChangedSettings() {}

  /** A setting's name as the player sees it (a sub-option's is beside its tick, not in VASSAL's name). */
  static String name(Configurer c) {
    if (c instanceof CCNUEModule.SubOption) return ((CCNUEModule.SubOption) c).text.getText();
    String n = c.getName();
    return n == null || n.trim().isEmpty() ? c.getKey() : n.trim().replaceAll(":$", "");
  }
  static String shown(Object v) {
    if (v == null) return "";
    String s = String.valueOf(v);
    if ("true".equalsIgnoreCase(s)) return I18n.t("ui.changed.on");
    if ("false".equalsIgnoreCase(s)) return I18n.t("ui.changed.off");
    return s;
  }
  static boolean differs(Configurer c, Object def) {
    String now = c.getValueString();
    return now != null && def != null && !now.equals(String.valueOf(def));
  }
  /** The settings away from their default, as (configurer, default) pairs. */
  static List<Object[]> changed(List<Object[]> restorable) {
    List<Object[]> l = new ArrayList<>();
    for (Object[] d : restorable) if (d[0] instanceof Configurer && differs((Configurer) d[0], d[1])) l.add(d);
    return l;
  }
  static void reset(GameModule gm, List<Object[]> which, List<Runnable> apply) {
    for (Object[] d : which) ((Configurer) d[0]).setValue(d[1]);
    for (Runnable r : apply) try { r.run(); } catch (RuntimeException e) { }
    try { gm.getPrefs().save(); } catch (Exception e) { }
  }

  static JDialog open;
  static void show(GameModule gm, List<Object[]> restorable, List<Runnable> apply) { show(gm, restorable, apply, null); }
  /**
   * Opens the window over {@code from}'s window when that is a dialog (the Settings window): Vassal's Settings window is
   * modal, so a window owned by the player window opened behind it and took no clicks, and the button seemed to do
   * nothing (Mark, 22 Dec 2026). A child of the Settings window is not blocked by it.
   */
  static void show(GameModule gm, List<Object[]> restorable, List<Runnable> apply, Component from) {
    Window over = from == null ? null : SwingUtilities.getWindowAncestor(from);
    Window owner = over instanceof Dialog ? over : gm == null ? null : gm.getPlayerWindow();
    if (open != null) {
      if (open.getOwner() == owner) { open.toFront(); return; }
      open.dispose(); open = null;   // open over another window, which the Settings window now blocks: open it afresh here
    }
    JDialog d = new JDialog(owner, I18n.t("ui.changed.title"), Dialog.ModalityType.MODELESS);
    JPanel list = new JPanel(new GridBagLayout());
    JLabel intro = new JLabel("<html><div style='width:560px'>" + I18n.t("ui.changed.intro") + "</div></html>");
    intro.setBorder(BorderFactory.createEmptyBorder(10, 12, 6, 12));
    JButton all = new ccue.ui.ReadableButton(I18n.t("ui.changed.resetAll")), close = new ccue.ui.ReadableButton(I18n.t("ui.changed.close"));
    Runnable[] fill = new Runnable[1];
    fill[0] = () -> {
      list.removeAll();
      List<Object[]> ch = changed(restorable);
      GridBagConstraints g = new GridBagConstraints(); g.gridy = 0; g.insets = new Insets(3, 6, 3, 6); g.anchor = GridBagConstraints.WEST;
      if (ch.isEmpty()) { g.gridx = 0; list.add(new JLabel(I18n.t("ui.changed.none")), g); }
      else {
        String[] head = { I18n.t("ui.changed.where"), I18n.t("ui.changed.setting"), I18n.t("ui.changed.now"), I18n.t("ui.changed.default"), "" };
        for (int i = 0; i < head.length; i++) { JLabel h = new JLabel(head[i]); h.setFont(h.getFont().deriveFont(Font.BOLD)); g.gridx = i; list.add(h, g); }
        for (Object[] row : ch) {
          Configurer c = (Configurer) row[0]; g.gridy++;
          g.gridx = 0; list.add(new JLabel(ViewOptions.groupOfKey(c.getKey()).text()), g);
          g.gridx = 1; g.weightx = 1; JLabel n = new JLabel("<html><div style='width:300px'>" + name(c) + "</div></html>"); list.add(n, g); g.weightx = 0;
          g.gridx = 2; list.add(new JLabel(shown(c.getValueString())), g);
          g.gridx = 3; list.add(new JLabel(shown(row[1])), g);
          JButton r = new ccue.ui.ReadableButton(I18n.t("ui.changed.reset"));
          r.addActionListener(e -> { List<Object[]> one = new ArrayList<>(); one.add(row); reset(gm, one, apply); fill[0].run(); });
          g.gridx = 4; list.add(r, g);
        }
      }
      g.gridy++; g.gridx = 0; g.weighty = 1; list.add(Box.createVerticalGlue(), g);
      ccue.ui.FrontDoor.available(all, !ch.isEmpty(), null);
      list.revalidate(); list.repaint();
    };
    fill[0].run();
    all.addActionListener(e -> { reset(gm, changed(restorable), apply); fill[0].run(); });
    close.addActionListener(e -> d.dispose());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT)); buttons.add(all); buttons.add(close);
    JScrollPane sp = new JScrollPane(list); sp.setBorder(BorderFactory.createEmptyBorder()); sp.getVerticalScrollBar().setUnitIncrement(16);
    d.getContentPane().add(intro, BorderLayout.NORTH); d.getContentPane().add(sp, BorderLayout.CENTER); d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.setSize(820, 520); d.setLocationRelativeTo(owner);
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { open = null; } });
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    open = d; d.setVisible(true); d.toFront();
  }

  /** A group's heading on the display tab. */
  static final class Heading extends Configurer {
    final JLabel l;
    Heading(String text) {
      super("ccnue.heading." + text, "");
      l = new JLabel(text); l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize2D() + 1f));
      l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(10, 0, 2, 0), BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(150, 150, 150))));
    }
    @Override public String getValueString() { return ""; }
    @Override public void setValue(String s) { }
    @Override public void setValue(Object o) { }
    @Override public Component getControls() { return l; }
  }
  /** What I've changed, at the top of the display tab: the button and how many settings are away from their default. */
  static final class Row extends Configurer {
    final JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    final JLabel count = new JLabel();
    final List<Object[]> restorable;
    Row(GameModule gm, List<Object[]> restorable, List<Runnable> apply) {
      super("ccnue.CHANGED_SETTINGS", "");
      this.restorable = restorable;
      JButton b = new ccue.ui.ReadableButton(I18n.t("ui.changed.menu")); b.setToolTipText(Tip.wrap(I18n.t("ui.changed.menuTip")));
      b.addActionListener(e -> show(gm, restorable, apply, b));
      p.setOpaque(false); p.add(b); p.add(count);
      p.addHierarchyListener(e -> { if (p.isShowing()) recount(); });
    }
    void recount() { int n = changed(restorable).size(); count.setText(I18n.t("ui.changed.count", n)); }
    @Override public String getValueString() { return ""; }
    @Override public void setValue(String s) { }
    @Override public void setValue(Object o) { }
    @Override public Component getControls() { return p; }
  }
}
