// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;
import ccue.ai.AiReply;

import ccnue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Ask an AI (paste mode, #391; cc-ue-core docs/ai-seat.md section 4b): the position and the decision in hand are copied
 * as text for any chat AI; its reply is pasted back, read, shown, and played only when the player presses Play. A plan
 * plays step by step as the game reaches each step; reactions (retreats, squares, flags, First Strike) stay the
 * player's. Nothing here bypasses the engine: every step is an ordinary action, checked as a click would be.
 */
final class AskAiWindow {
  private static AskAiWindow open;
  private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userNodeForPackage(AskAiWindow.class);

  final GamePanel panel; final Controller c; final JDialog d;
  final JTextField model = new JTextField(PREFS.get("askAi.model", ""), 16);
  final JCheckBox primer = new JCheckBox(I18n.t("ui.askAi.primer"));
  final JTextArea reply = new JTextArea(8, 60), result = new JTextArea(6, 60);
  final JButton copy = new ccue.ui.ReadableButton(I18n.t("ui.askAi.copy")), read = new ccue.ui.ReadableButton(I18n.t("ui.askAi.read")), play = new ccue.ui.ReadableButton(I18n.t("ui.askAi.play"));
  final JLabel status = new JLabel(" ");
  /** What was copied: the game's history size and the side it was for (a reply to an older position is refused). */
  int copiedAt = -1; Side side; String gameId;
  AiReply parsed; final Deque<String> plan = new ArrayDeque<>(); javax.swing.Timer runner;
  final Set<String> primed = new HashSet<>();   // games already given the primer in this session

  static void show(GamePanel p) {
    if (open != null && open.d.isDisplayable()) { open.d.toFront(); open.refreshPrimer(); return; }
    open = new AskAiWindow(p);
  }

  private AskAiWindow(GamePanel p) {
    panel = p; c = p.c;
    d = new JDialog(SwingUtilities.getWindowAncestor(p), I18n.t("ui.askAi.title"), Dialog.ModalityType.MODELESS);
    JPanel top = new JPanel(new BorderLayout(6, 6));
    JLabel intro = new JLabel("<html><div style='width:520px'>" + I18n.t("ui.askAi.intro") + "</div></html>");
    top.add(intro, BorderLayout.NORTH);
    JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    row.add(new JLabel(I18n.t("ui.askAi.model"))); row.add(model); row.add(primer); row.add(copy);
    top.add(row, BorderLayout.CENTER);
    reply.setLineWrap(true); reply.setWrapStyleWord(true);
    result.setEditable(false); result.setLineWrap(true); result.setWrapStyleWord(true); result.setBackground(new Color(0xf6f0dc));
    JPanel mid = new JPanel(new BorderLayout(4, 4));
    mid.add(new JLabel(I18n.t("ui.askAi.replyLabel")), BorderLayout.NORTH);
    mid.add(new JScrollPane(reply), BorderLayout.CENTER);
    JPanel bottom = new JPanel(new BorderLayout(4, 4));
    JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT)); btns.add(read); btns.add(play);
    bottom.add(btns, BorderLayout.NORTH); bottom.add(new JScrollPane(result), BorderLayout.CENTER); bottom.add(status, BorderLayout.SOUTH);
    JPanel all = new JPanel(new BorderLayout(8, 8)); all.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
    all.add(top, BorderLayout.NORTH); all.add(mid, BorderLayout.CENTER); all.add(bottom, BorderLayout.SOUTH);
    copy.setToolTipText(Tip.wrap(I18n.t("ui.askAi.copyTip"))); play.setToolTipText(Tip.wrap(I18n.t("ui.askAi.playTip")));
    ccue.ui.FrontDoor.available(play, false, null);
    copy.addActionListener(e -> copyRequest());
    read.addActionListener(e -> readReply());
    play.addActionListener(e -> playIt());
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { stop(); open = null; } });
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    d.setContentPane(all); d.pack(); d.setLocationRelativeTo(p); refreshPrimer(); d.setVisible(true);
  }

  void refreshPrimer() { Game g = c.game(); primer.setSelected(g == null || !primed.contains(id(g))); }
  static String id(Game g) { return g.scenario.code + "@" + System.identityHashCode(g); }

  /** The side the AI answers for: the side to act now, if this player may act for it. */
  Side mySide(Game g) {
    Decision dd = g.decision();
    if (dd != null && dd.side != null && c.canAct(dd.side)) return dd.side;
    return c.playerSide();
  }

  void copyRequest() {
    Game g = c.game(); if (g == null) return;
    Side s = mySide(g);
    if (s == null || g.decision() == null || g.decision().side != s) { status.setText(I18n.t("ui.askAi.notYours")); return; }
    String text = AiText.request(g, s, primer.isSelected());
    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
    if (primer.isSelected()) primed.add(id(g));
    primer.setSelected(false);
    copiedAt = g.historySize(); side = s; gameId = id(g); parsed = null; ccue.ui.FrontDoor.available(play, false, null); result.setText("");
    status.setText(I18n.t("ui.askAi.copied", text.length()));
    PREFS.put("askAi.model", model.getText().trim());
  }

  void readReply() {
    Game g = c.game(); if (g == null) return;
    parsed = AiReply.parse(reply.getText()); plan.clear(); ccue.ui.FrontDoor.available(play, false, null);
    if (!parsed.ok()) { result.setText(I18n.t("ui.askAi.problem", parsed.problem)); return; }
    if (copiedAt < 0 || !id(g).equals(gameId)) { result.setText(I18n.t("ui.askAi.outOfDate")); return; }
    StringBuilder b = new StringBuilder();
    if (parsed.isPlan()) {
      b.append(I18n.t("ui.askAi.plan")).append('\n');
      for (String st : parsed.plan) b.append("  ").append(st).append('\n');
      plan.addAll(parsed.plan);
    } else {
      if (g.historySize() != copiedAt) { result.setText(I18n.t("ui.askAi.outOfDate")); return; }
      List<AiText.Option> opts = AiText.options(g);
      if (parsed.choice < 1 || parsed.choice > opts.size()) { result.setText(I18n.t("ui.askAi.noChoice", parsed.choice, opts.size())); return; }
      b.append(I18n.t("ui.askAi.choice", opts.get(parsed.choice - 1).text)).append('\n');
    }
    if (!parsed.reason.isEmpty()) b.append(I18n.t("ui.askAi.reason", parsed.reason));
    result.setText(b.toString()); ccue.ui.FrontDoor.available(play, true, null);
  }

  String who() { String m = model.getText().trim(); return m.isEmpty() ? "AI" : m; }

  void playIt() {
    Game g = c.game(); if (g == null || parsed == null) return;
    ccue.ui.FrontDoor.available(play, false, null);
    c.aiNote(I18n.t("ui.askAi.note", who(), (parsed.isPlan() ? String.join("; ", parsed.plan) : "CHOICE " + parsed.choice) + (parsed.reason.isEmpty() ? "" : " (" + parsed.reason + ")")));
    if (!parsed.isPlan()) {
      if (g.historySize() != copiedAt) { status.setText(I18n.t("ui.askAi.outOfDate")); return; }
      List<AiText.Option> opts = AiText.options(g);
      panel.act(opts.get(parsed.choice - 1).action);
      status.setText(" "); return;
    }
    // a plan: one step each time the game is ready for it (dice and animations finish between steps)
    final int startTurn = g.turn(); final Side who = side;
    final int[] lastSize = { -1 }, waited = { 0 };
    stop();
    runner = new javax.swing.Timer(250, null);
    runner.addActionListener(e -> {
      Game gg = c.game();
      if (gg == null || gg.phase() == Game.Phase.OVER) { finish(I18n.t("ui.askAi.done")); return; }
      if (plan.isEmpty()) { finish(I18n.t("ui.askAi.done")); return; }
      if (panel.board().busy()) return;   // the last step is still being shown
      if (gg.historySize() == lastSize[0]) { if (++waited[0] > 40) finish(I18n.t("ui.askAi.stopped", I18n.t("ui.askAi.refused"))); return; }   // refused, or no answer for 10 s
      waited[0] = 0;
      Decision dd = gg.decision();
      if (dd == null) return;
      if (dd.side != who) { if (gg.turn() != startTurn || dd.kind == Decision.Kind.PLAY_CARD) finish(I18n.t("ui.askAi.leftover", plan.size())); return; }
      if (!AiText.PLAN_KINDS.contains(dd.kind)) return;   // a reaction: the player answers it
      if (dd.kind == Decision.Kind.PLAY_CARD && gg.turn() != startTurn) { finish(I18n.t("ui.askAi.leftover", plan.size())); return; }
      AiText.Step s = AiText.step(gg, plan.peek());
      if (s.problem != null) { finish(I18n.t("ui.askAi.stopped", s.problem)); return; }
      if (s.consumed) plan.poll();
      if (s.action != null) { lastSize[0] = gg.historySize(); panel.act(s.action); }
    });
    runner.start();
  }

  void finish(String why) { stop(); status.setText(why); }
  void stop() { if (runner != null) { runner.stop(); runner = null; } }
}
