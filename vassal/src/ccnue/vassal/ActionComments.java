// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.ChatLog;

import ccnue.engine.Game;
import ccnue.ui.I18n;
import java.awt.BorderLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * A comment on the action just made (Mark, 15 Nov 2026: "make it easy to provide an in game comment against any action
 * that's just occurred, to be dumped in the vassal chat log"). F8, the comment button on the battlefield or More… ›
 * Comment on the last action: a small window names the last action, the player picks what the comment is about (a bug,
 * the rules, the display, an idea, a note) and writes it. It goes into the chat for everyone, so it is in the VASSAL log,
 * the saved chat and the test report ({@link TestReports}):
 * <pre>&lt;Mark&gt; - #comment rules on "French Line Infantry at E5 retreats 1 hex": should it retreat 2?  [t3.2.57]</pre>
 * The action is named in English (the log's language) and the index at the end is the chat's own ({@link ChatLog}).
 *
 * Possibly core: the game supplies the last action's text and index; the rest is VASSAL's chat.
 */
final class ActionComments {
  private ActionComments() {}

  // the line, its kinds and its reading back are core's (cc-ue-core v0.9.0, ccue.vassal.ActionComments); the window is CCN's
  static final String TAG = ccue.vassal.ActionComments.TAG;
  /** Core's kinds and "bot", the computer opponent's play (Mark, 16 Nov 2026, Rolica [t5.5.101]: "no dropdown for feedback on
   *  the bot behavior"), before "note" (the default, last). Core's reader takes any word, so reports read it as the others.
   *  Possibly core: a candidate for core's KINDS. */
  static final String[] KINDS;
  static {
    String[] k = ccue.vassal.ActionComments.KINDS; java.util.List<String> l = new java.util.ArrayList<>(java.util.Arrays.asList(k));
    if (!l.contains("bot")) l.add(Math.max(0, l.size() - 1), "bot");
    KINDS = l.toArray(new String[0]);
  }
  /** A comment line in the chat: name, kind, action (may be absent), text, index. */
  static final Pattern LINE = ccue.vassal.ActionComments.LINE;
  static final int ACTION_CHARS = ccue.vassal.ActionComments.ACTION_CHARS;

  /** The comment window (event thread). */
  static void show(CCNUEModule m) {
    Game g = m.game;
    if (g == null) return;
    String idx = g.positionIndex();
    String english = lastAction(g, false), shown = lastAction(g, true);
    JPanel p = new JPanel(new BorderLayout(6, 6));
    String head = shown == null ? I18n.t("ui.comment.noAction") : I18n.t("ui.comment.after", shown) + (idx == null ? "" : "  [" + idx + "]");
    JLabel lab = new JLabel("<html><div style='width:360px'>" + esc(head) + "</div></html>");
    p.add(lab, BorderLayout.NORTH);
    JComboBox<String> kind = new JComboBox<>();
    for (String k : KINDS) kind.addItem(I18n.t("ui.comment.kind." + k));
    kind.setSelectedIndex(KINDS.length - 1);
    JPanel kp = new JPanel(new BorderLayout(6, 0)); kp.add(new JLabel(I18n.t("ui.comment.about")), BorderLayout.WEST); kp.add(kind, BorderLayout.CENTER);
    JTextArea text = new JTextArea(4, 36); text.setLineWrap(true); text.setWrapStyleWord(true);
    JPanel mid = new JPanel(new BorderLayout(0, 6)); mid.add(kp, BorderLayout.NORTH); mid.add(new JScrollPane(text), BorderLayout.CENTER);
    p.add(mid, BorderLayout.CENTER);
    JLabel note = new JLabel("<html><div style='width:360px;color:#666'>" + esc(I18n.t("ui.comment.note")) + "</div></html>");
    p.add(note, BorderLayout.SOUTH);
    JOptionPane op = new JOptionPane(p, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION, null,
        new Object[] { I18n.t("ui.comment.send"), I18n.t("ui.comment.cancel") }, null);
    Window owner = SwingUtilities.getWindowAncestor(m.holder);
    JDialog d = op.createDialog(owner, I18n.t("ui.comment.title"));
    d.setModal(true);
    // Ctrl/Cmd+Enter sends (Enter is a new line)
    KeyStroke send = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
    text.getInputMap().put(send, "ccnueSend");
    text.getActionMap().put("ccnueSend", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { op.setValue(I18n.t("ui.comment.send")); } });
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowOpened(java.awt.event.WindowEvent e) { text.requestFocusInWindow(); } });
    d.setVisible(true);
    Object v = op.getValue();
    d.dispose();
    if (!I18n.t("ui.comment.send").equals(v)) return;
    String said = text.getText().trim().replaceAll("\\s*\\n\\s*", " / ");
    if (said.isEmpty()) return;
    post(line(KINDS[Math.max(0, kind.getSelectedIndex())], english, said, idx));
  }

  /** The chat line for a comment (without the player's name, which VASSAL's chat puts in front). */
  static String line(String kind, String action, String text, String idx) { return ccue.vassal.ActionComments.line(kind, action, text, idx); }

  /** Into the chat, for everyone and the log, as the player's own line. */
  static void post(String body) {
    GameModule gm = GameModule.getGameModule();
    VASSAL.build.module.Chatter ch = gm == null ? null : gm.getChatter();
    if (ch == null) return;
    ch.send("<" + OnlineTable.me() + "> - " + body);
  }

  /** The last action's first log line (in English, or in the player's language), or null before the first. */
  static String lastAction(Game g, boolean local) {
    int step = g.historySize() - 1;
    if (step < 0) return null;
    List<String> l = g.log(); List<ccue.engine.Msg> ms = g.logMsgs();
    int at = -1;
    for (int i = 0; i < l.size(); i++) if (g.logStep(i) == step) { at = i; break; }
    if (at < 0) at = l.size() - 1;
    if (at < 0) return null;
    String t = l.get(at);
    if (local && at < ms.size()) { try { t = I18n.r(g, ms.get(at)); } catch (RuntimeException e) { } }
    return t.replaceAll("<[^>]+>", "").trim();
  }

  /** The comments in this game's chat, as lines for the report: "[t3.2.57] Mark (rules) on "…": text". */
  /** The comments in the reports; the computer opponent's kind under its name (Mark, 17 Nov 2026, Czarnowo [t4.4.120]:
   *  "Relabel this category 'Computer Opponent'"); the chat line keeps the word "bot". */
  static List<String> inChat() {
    List<String> l = new java.util.ArrayList<>();
    for (String s : ccue.vassal.ActionComments.fromChat(ChatLog.saved())) l.add(s.replaceFirst("\\*\\* \\(bot\\)", "** (Computer Opponent)"));
    return l;
  }


  static String shorten(String s, int n) { return s.length() <= n ? s : s.substring(0, n - 1) + "…"; }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }
}
