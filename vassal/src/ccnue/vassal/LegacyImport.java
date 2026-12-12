// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.legacy.CcnLegacy;
import ccnue.legacy.VassalSave;
import ccnue.ui.I18n;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * File › Convert a v4 or v5.1 game… (Mark, 23 Nov 2026: "I want the new module to be able to convert a saved game from
 * 4.2.11 or 5.1.0beta17. That's it."). A saved game or log of those modules is read without them, its scenario found in
 * this module's library (the player may choose another), and the battle set out; when the player starts it, the old
 * position is put on the battlefield by the CONVERT override (logged, as every override), from the side's turn start.
 */
final class LegacyImport {
  private LegacyImport() { }
  /** A conversion waiting for "Start game". */
  static final class Pending { final String source, payload; final ccue.engine.Side by; Pending(String s, String p, ccue.engine.Side b) { source = s; payload = p; by = b; } }

  static void choose(CCNUEModule m, Component owner) {
    File f = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.legacy.chooseTitle"), null, I18n.t("ui.legacy.fileType"), "vsav", "vlog");
    if (f == null) return;
    m.panelFlash(I18n.t("ui.legacy.reading", f.getName()));
    new Thread(() -> {   // a log of a long game is several MB: read off the UI thread
      VassalSave s = null; Exception err = null; CcnLegacy.Result id = null;
      try { s = VassalSave.read(f); if (CcnLegacy.supported(s)) { s.playToEnd(); id = CcnLegacy.identify(s, new ArrayList<>(CCNUEModule.scenarios().values())); } }
      catch (Exception | LinkageError e) { err = e instanceof Exception ? (Exception) e : new Exception(e.toString()); }
      final VassalSave sv = s; final Exception fail = err; final CcnLegacy.Result r = id;
      SwingUtilities.invokeLater(() -> show(m, owner, f, sv, r, fail));
    }, "ccnue-legacy").start();
  }

  static void show(CCNUEModule m, Component owner, File f, VassalSave s, CcnLegacy.Result id, Exception err) {
    if (err != null || s == null) { JOptionPane.showMessageDialog(owner, I18n.t("ui.legacy.unreadable", f.getName(), err == null ? "" : err.getMessage()), I18n.t("ui.legacy.title"), JOptionPane.WARNING_MESSAGE); return; }
    if (!CcnLegacy.supported(s)) {
      JOptionPane.showMessageDialog(owner, "<html><body style='width:380px'>" + I18n.t("ui.legacy.notSupported", s.moduleName.isEmpty() ? "?" : s.moduleName, s.moduleVersion.isEmpty() ? "?" : s.moduleVersion) + "</body></html>", I18n.t("ui.legacy.title"), JOptionPane.WARNING_MESSAGE);
      return;
    }
    if (id.candidates.isEmpty()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.legacy.noScenario"), I18n.t("ui.legacy.title"), JOptionPane.WARNING_MESSAGE); return; }
    // the scenario: the best match first; the others to choose from
    JComboBox<String> pick = new JComboBox<>();
    for (CcnLegacy.Candidate c : id.candidates) pick.addItem(c.scenario.code + "  " + c.scenario.name + "  (" + I18n.t("ui.legacy.terrainMatch", Math.round(c.terrain * 100)) + ")");
    JTextArea rep = new JTextArea(12, 56); rep.setEditable(false); rep.setLineWrap(true); rep.setWrapStyleWord(true);
    Runnable refresh = () -> {
      CcnLegacy.Candidate c = id.candidates.get(Math.max(0, pick.getSelectedIndex()));
      CcnLegacy.Result r = CcnLegacy.convert(s, c.text);
      StringBuilder b = new StringBuilder();
      b.append(I18n.t("ui.legacy.summary", r.matched, r.units)).append('\n');
      if (!CcnLegacy.good(c)) b.append(I18n.t("ui.legacy.weakMatch")).append('\n');
      for (String l : CcnLegacy.lines(r)) b.append("• ").append(l).append('\n');
      rep.setText(b.toString()); rep.setCaretPosition(0);
    };
    pick.addActionListener(e -> refresh.run()); refresh.run();
    JPanel p = new JPanel(new BorderLayout(6, 6));
    JPanel top = new JPanel(new BorderLayout(6, 4));
    top.add(new JLabel("<html><body style='width:420px'>" + I18n.t("ui.legacy.found", f.getName(), s.moduleVersion, s.log ? I18n.t("ui.legacy.log") : I18n.t("ui.legacy.save")) + "</body></html>"), BorderLayout.NORTH);
    top.add(pick, BorderLayout.SOUTH);
    p.add(top, BorderLayout.NORTH);
    JScrollPane sp = new JScrollPane(rep); sp.setPreferredSize(new Dimension(520, 220)); sp.setBorder(BorderFactory.createTitledBorder(I18n.t("ui.legacy.report")));
    p.add(sp, BorderLayout.CENTER);
    p.add(new JLabel("<html><body style='width:420px'>" + I18n.t("ui.legacy.howTo") + "</body></html>"), BorderLayout.SOUTH);
    Object[] opts = { I18n.t("ui.legacy.setOut"), I18n.t("ui.legacy.cancel") };
    int a = JOptionPane.showOptionDialog(owner, p, I18n.t("ui.legacy.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
    if (a != 0) return;
    CcnLegacy.Candidate c = id.candidates.get(Math.max(0, pick.getSelectedIndex()));
    CcnLegacy.Result r = CcnLegacy.convert(s, c.text);
    String key = CCNUEModule.keyOf(c.text);
    if (key == null) return;
    m.startNew(key, r.options);
    m.pendingConvert = new Pending(f.getName() + " (" + r.source + ")", r.payload, r.active);
    m.panelFlash(I18n.t("ui.legacy.ready"));
  }

  /** At "Start game": the old position on the battlefield (the CONVERT override, in the game's record). */
  static void apply(CCNUEModule m, ccnue.engine.Game g) {
    Pending p = m.pendingConvert; m.pendingConvert = null;
    if (p == null) return;
    try { g.apply(new ccnue.engine.Action(ccnue.engine.Action.Type.OVERRIDE, p.by.name(), "CONVERT", p.source, p.payload, I18n.t("ui.legacy.reason"))); }
    catch (RuntimeException e) { m.panelFlash(I18n.t("ui.legacy.failed", I18n.err(g, e))); }
  }
}
