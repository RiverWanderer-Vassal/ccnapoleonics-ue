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
  /** The public tracker the report service opens issues in. */
  static final String ISSUES = "https://github.com/RiverWanderer-Vassal/vassal-module-issues";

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
    // reported at once by default (Mark, 19 Dec 2026: "should report immediately by default, deselectable via a check box
    // (unless there's no connection to github, when the option is unchecked and greyed out) and the Issue number be
    // recorded in chat"): ticked, unless the report service can't be reached (checked as the window opens)
    JCheckBox now = new JCheckBox(I18n.t("ui.comment.reportNow"), reachable != Boolean.FALSE);
    now.setToolTipText(ccnue.ui.Tip.wrap(I18n.t("ui.comment.reportNowTip")));
    if (reachable == Boolean.FALSE) offline(now);
    checkRelay(now);
    JPanel south = new JPanel(new BorderLayout(0, 4)); south.add(now, BorderLayout.NORTH); south.add(note, BorderLayout.CENTER);
    p.add(south, BorderLayout.SOUTH);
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
    String k = KINDS[Math.max(0, kind.getSelectedIndex())];
    post(line(k, english, said, idx));
    if (now.isSelected() && now.isEnabled()) report(m, g, k, english, said, idx);
  }

  // ---------------------------------------------------------------- reported at once (Mark, 19 Dec 2026)

  /** Could the report service be reached at the last check (null: not checked yet)? Reports go only through it (the
   *  module never talks to GitHub itself: cc-ue-core docs/reporting.md), so "no connection to GitHub" is this. */
  static volatile Boolean reachable;
  private static volatile long checkedAt;
  /** Asks the report service in the background (at most every 30 s); greys and unticks the box when it can't be reached. */
  static void checkRelay(JCheckBox box) {
    if (System.currentTimeMillis() - checkedAt < 30_000 && reachable != null) return;
    Thread t = new Thread(() -> {
      boolean ok;
      try { ccue.vassal.ReportRelay.reported(TestReports.RELAY_MODULE, "000000"); ok = true; }
      catch (ccue.vassal.ReportRelay.Failed f) { ok = f.status != 0; }   // an answer of any kind: it is there
      reachable = ok; checkedAt = System.currentTimeMillis();
      final boolean up = ok;
      SwingUtilities.invokeLater(() -> { if (!up) offline(box); else if (!box.isEnabled()) { box.setEnabled(true); box.setSelected(true); box.setToolTipText(ccnue.ui.Tip.wrap(I18n.t("ui.comment.reportNowTip"))); } });
    }, "comment report check");
    t.setDaemon(true); t.start();
  }
  static void offline(JCheckBox box) { box.setSelected(false); box.setEnabled(false); box.setToolTipText(ccnue.ui.Tip.wrap(I18n.t("ui.comment.offline"))); }

  /** The words of a comment's issue: the relay's feedback, from "In a game", with where it was made. */
  static java.util.Map<String, String> fields(String scenario, String gameKey, String kind, String action, String text, String idx, String environment) {
    java.util.Map<String, String> f = ccue.vassal.ReportRelay.fields();
    f.put("feedback", text);
    f.put("area", "In a game");
    f.put("category", "Comment: " + ("bot".equals(kind) ? "Computer Opponent" : kind));
    StringBuilder w = new StringBuilder(scenario == null ? "" : scenario);
    if (gameKey != null) w.append(w.length() > 0 ? ", " : "").append("game #").append(gameKey);
    if (idx != null) w.append(w.length() > 0 ? ", " : "").append("[").append(idx).append("]");
    if (action != null) w.append(w.length() > 0 ? ", " : "").append("after: ").append(shorten(action, ACTION_CHARS));
    f.put("where", w.toString());
    f.put("environment", environment);
    String home = System.getProperty("user.home");
    if (home != null && home.length() > 1) f.replaceAll((x, v) -> v == null ? null : v.replace(home, "~"));   // the tracker is public
    return f;
  }
  /** The issue's title: "[CCN UE 0.1.432] Comment (rules) [t3.2.57]: first words". */
  static String title(String kind, String text, String idx) {
    String first = text.split("\\R", 2)[0].trim();
    return "[" + BugReports.MODULE + " " + CCNUEModule.VERSION + "] Comment (" + ("bot".equals(kind) ? "Computer Opponent" : kind) + ")"
        + (idx == null ? "" : " [" + idx + "]") + ": " + shorten(first, 80);
  }
  /** The chat line naming the comment's issue, in English as the comment's own line (never a #comment line itself). */
  static String issueLine(int issue, String url, String idx) { return "Comment" + (idx == null ? "" : " [" + idx + "]") + " reported: issue #" + issue + " " + url; }

  /** Sends the comment as an issue in the background, with a picture of the battlefield and the game's actions; the chat names the issue. */
  static void report(CCNUEModule m, Game g, String kind, String action, String text, String idx) {
    String key; try { key = TestReports.key(g); } catch (RuntimeException e) { key = null; }
    java.util.Map<String, String> f = fields(BugReports.scenario(), key, kind, action, text, idx, BugReports.environment());
    String title = title(kind, text, idx);
    List<ccue.vassal.ReportRelay.Attachment> files = new ArrayList<>();
    try {
      java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
      javax.imageio.ImageIO.write(m.flow.picture(g), "jpg", b);
      if (b.size() > 0 && b.size() <= 2_000_000) files.add(new ccue.vassal.ReportRelay.Attachment("battlefield.jpg", b.toByteArray()));
    } catch (Exception | Error e) { /* no picture: the words go on their own */ }
    // the game so far, as the debug details of a problem report (every action, for replay; #157: Mark expects reports to
    // carry the game). A zip holding one module text file: the only shape the relay takes besides pictures.
    try { byte[] z = debugZip(ccnue.ui.GamePanel.debugText(g)); if (z.length <= 5 << 20) files.add(new ccue.vassal.ReportRelay.Attachment(GAME_ZIP, z)); }
    catch (Exception | Error e) { /* no game text: the words and picture go on their own */ }
    String email = ccue.vassal.Feedback.rememberedEmail();
    Thread t = new Thread(() -> {
      ccue.vassal.ReportRelay.Result r = null; String why = null;
      try { r = ccue.vassal.ReportRelay.send(TestReports.RELAY_MODULE, "feedback", title, f, email, files); }
      catch (ccue.vassal.ReportRelay.Failed x) { why = x.status == 0 ? x.getMessage() : x.status + ": " + x.getMessage(); if (x.status == 0) reachable = false; }
      final ccue.vassal.ReportRelay.Result res = r; final String err = why;
      SwingUtilities.invokeLater(() -> {
        if (res != null) post(issueLine(res.issue, res.url != null ? res.url : ISSUES + "/issues/" + res.issue, idx));
        else { GameModule gm = GameModule.getGameModule(); if (gm != null) gm.warn(I18n.t("ui.comment.notSent", err)); }
      });
    }, "comment report");
    t.setDaemon(true); t.start();
  }

  /** The comment report's game file: a zip with the debug details (module, decision, last log lines, every action). */
  static final String GAME_ZIP = "Game actions.zip", DEBUG_ENTRY = "Debug details.txt";
  static byte[] debugZip(String text) throws java.io.IOException {
    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
    try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(b, java.nio.charset.StandardCharsets.UTF_8)) {
      z.putNextEntry(new java.util.zip.ZipEntry(DEBUG_ENTRY));
      z.write(text.replace(System.getProperty("user.home", "\u0000"), "~").getBytes(java.nio.charset.StandardCharsets.UTF_8));   // the tracker is public
      z.closeEntry();
    }
    return b.toByteArray();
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
