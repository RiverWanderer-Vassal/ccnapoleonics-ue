// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.LogNames;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Game;
import ccnue.results.BattleReport;
import ccnue.ui.I18n;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * Game results (cc-ue-core docs/results.md; Mark, 15 Nov 2026: "build our own logging - it will log more details of the
 * game, per design. If we can centre validation on C&C .net, then it will be easy to update cc .net stats in parallel").
 *
 * <ul>
 * <li><b>Help › Game results…</b>: the player's commandsandcolors.net username, linked once: the service gives a code, the
 *     player posts it on the site's forum, a moderator confirms it. "Record my games" (on) and "Hide my name" are here too.
 *     The player key the service issues is kept on this computer (Java preferences), never in a game, save or log.</li>
 * <li><b>At the end of each game played here</b>, every player's module sends it (the service keeps one record): the headline
 *     result and the seats, then the VASSAL log. This computer's seats are marked as this player's; the service attributes a
 *     seat only once that player's own module has sent the game too. Games against the computer and solo games are not
 *     recorded (Mark, 15 Nov 2026). The first time, the player is told what is recorded and chooses.</li>
 * <li>Offline: the game waits in the logs folder ({@code .results-queue}) and goes with the next one.</li>
 * </ul>
 * Possibly core (the client and the queue; the game supplies the result fields).
 */
final class GameResults {
  private GameResults() {}

  static final String HOME = "https://results.commandsandcolors.workers.dev";
  static final String MODULE = "CCNue";
  static String base() { String b = System.getProperty("ccue.resultsService"); return b != null && !b.trim().isEmpty() ? b.trim().replaceAll("/+$", "") : HOME; }
  static Preferences prefs() { return Preferences.userRoot().node("ccnue/results"); }
  static boolean recording() { return prefs().getBoolean("record", true) && !"off".equalsIgnoreCase(System.getProperty("ccnue.results", "")); }

  // ---------------------------------------------------------------- at the end of a game

  /** The game has just ended here, in play (event thread). */
  /** Parked (Mark, 16 Nov 2026: results are posted on commandsandcolors.net as the game's log instead): on only with
   *  -Dccnue.results=on. */
  static boolean enabled() { return "on".equals(System.getProperty("ccnue.results")); }

  static void gameOver(CCNUEModule m) {
    Game g = m.game;
    if (g == null || g.phase() != Game.Phase.OVER || m.replayingLog() || g.historySize() < 2 || !recording()) return;
    if (m.aiSide() != null || m.soloGame()) return;   // people's games only (Mark, 15 Nov 2026: "no solitaire games or bot games")
    if (m.canAct(Side.TOP) && m.canAct(Side.BOTTOM)) return;   // both sides played on this computer: solitaire and pass-and-play look the same
    String agreed = prefs().get("agreed", "");
    if (agreed.isEmpty()) { ask(m); return; }
    if (!"yes".equals(agreed)) return;
    queue(m, g);
  }

  /** The first time: what is recorded, and the choice. Not modal. */
  static void ask(CCNUEModule m) {
    String[] o = { I18n.t("ui.results.record"), I18n.t("ui.results.notNow"), I18n.t("ui.results.never") };
    JOptionPane op = new JOptionPane("<html><div style='width:520px'>" + esc(I18n.t("ui.results.ask")).replace("\n", "<br>") + "</div></html>", JOptionPane.INFORMATION_MESSAGE, JOptionPane.DEFAULT_OPTION, null, o, o[0]);
    JDialog d = op.createDialog(m.holder, I18n.t("ui.results.title")); d.setModal(false);
    op.addPropertyChangeListener(JOptionPane.VALUE_PROPERTY, ev -> {
      Object v = op.getValue(); if (v == null || v == JOptionPane.UNINITIALIZED_VALUE) return;
      d.dispose();
      if (o[2].equals(v)) { prefs().put("agreed", "no"); prefs().putBoolean("record", false); return; }
      if (!o[0].equals(v)) return;
      prefs().put("agreed", "yes");
      Game g = m.game; if (g != null && g.phase() == Game.Phase.OVER) queue(m, g);
    });
    d.setVisible(true);
  }

  /** The game's record into the queue, then everything queued is sent (in the background). */
  static void queue(CCNUEModule m, Game g) {
    try {
      AutoLog.flush();
      File log = AutoLog.current;
      String id = gameId(g);
      File q = queueDir(); q.mkdirs();
      Files.write(new File(q, id + ".json").toPath(), record(m, g, id).getBytes(StandardCharsets.UTF_8));
      if (log != null && log.isFile()) { File c = new File(q, id + ".vlog"); Files.copy(log.toPath(), c.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); AutoLog.scrub(c); }   // published: never the passwords
      // the timeline (when each action was made: the Dashboard's time per turn) and the module's summary (luck, cards, forces)
      File times = log == null ? null : LogNames.beside(log, ".times");
      String tl = times != null && times.isFile() ? new String(Files.readAllBytes(times.toPath()), StandardCharsets.UTF_8) : null;
      if (tl != null) Files.write(new File(q, id + ".times").toPath(), tl.getBytes(StandardCharsets.UTF_8));
      try {
        java.util.Map<String, Object> sum = ccnue.ui.GameStats.summary(g.scenario, g.encodedHistory(), tl == null ? null : ccue.results.Timeline.parse(tl), id, CCNUEModule.VERSION);
        Files.write(new File(q, id + ".summary.json").toPath(), ccue.results.Json.write(sum).getBytes(StandardCharsets.UTF_8));
      } catch (RuntimeException e) { /* the game still goes; the batch job makes the summary from the log */ }
    } catch (Exception e) { return; }
    sendQueued(true);
  }

  static File queueDir() { return new File(AutoLog.base(), ".results-queue"); }

  /** Sends what is queued, oldest first; a game sent leaves the queue. One chat line for the game just ended. */
  static void sendQueued(boolean say) {
    Thread t = new Thread(() -> {
      File[] fs = queueDir().listFiles((dir, n) -> n.endsWith(".json") && !n.endsWith(".summary.json"));
      if (fs == null) return;
      java.util.Arrays.sort(fs, java.util.Comparator.comparingLong(File::lastModified));
      String line = null;
      for (File f : fs) {
        String id = f.getName().substring(0, f.getName().length() - 5);
        try {
          String reply = call("POST", base() + "/games", Files.readAllBytes(f.toPath()), "application/json");
          String up = str(reply, "upload"), url = str(reply, "url"), su = str(reply, "summary"), tu = str(reply, "times");
          File v = new File(f.getParentFile(), id + ".vlog"), sf = new File(f.getParentFile(), id + ".summary.json"), tf = new File(f.getParentFile(), id + ".times");
          if (up != null && v.isFile()) call("PUT", up, gzip(Files.readAllBytes(v.toPath())), "application/gzip");
          if (su != null && sf.isFile()) call("PUT", su, Files.readAllBytes(sf.toPath()), "application/json");
          if (tu != null && tf.isFile()) call("PUT", tu, Files.readAllBytes(tf.toPath()), "text/plain");
          f.delete(); v.delete(); sf.delete(); tf.delete();
          line = I18n.t("ui.results.sent", url == null ? base() + "/games/" + id : url);
        } catch (IOException e) { line = I18n.t("ui.results.queued", e.getMessage()); break; }
      }
      if (say && line != null) { String l = line; SwingUtilities.invokeLater(() -> { GameModule gm = GameModule.getGameModule(); if (gm != null) gm.warn(l); }); }
    }, "ccnue results");
    t.setDaemon(true); t.start();
  }

  /** The record the service takes (POST /games). */
  static String record(CCNUEModule m, Game g, String id) {
    Side w = g.winner();
    String reason = null;
    List<Msg> ms = g.logMsgs();
    for (int i = ms.size() - 1; i >= 0; i--) if (BattleReport.END.contains(ms.get(i).key)) { reason = ms.get(i).key.replace("log.", ""); break; }
    String kind = !OnlineTable.others().isEmpty() ? "online" : m.aiSide() != null ? "ai" : m.soloGame() ? "solo" : "here";
    StringBuilder seats = new StringBuilder();
    for (Side s : Side.values()) {
      if (seats.length() > 0) seats.append(',');
      if (s == m.aiSide()) seats.append("{\"side\":").append(q(s.name())).append(",\"kind\":\"ai\",\"aiName\":").append(q(m.aiName())).append('}');
      else {
        boolean mine = m.canAct(s);
        String ccnet = mine ? prefs().get("ccnet", "") : "";
        seats.append("{\"side\":").append(q(s.name())).append(",\"kind\":\"human\",\"mine\":").append(mine).append(ccnet.isEmpty() ? "" : ",\"ccnet\":" + q(ccnet)).append('}');
      }
    }
    String format = g.board.isGrand() ? "grand" : g.board.isEpic() ? "epic" : "standard";
    return "{\"module\":" + q(MODULE) + ",\"version\":" + q(CCNUEModule.VERSION) + ",\"gameId\":" + q(id) + ",\"historyHash\":" + q(historyHash(g))
        + ",\"scenario\":" + q(String.valueOf(g.scenario.code)) + ",\"scenarioName\":" + q(m.scenarioName == null ? g.scenario.name : m.scenarioName)
        + ",\"format\":" + q(format) + ",\"kind\":" + q(kind) + ",\"ended\":" + q(java.time.Instant.now().toString()) + ",\"actions\":" + g.historySize()
        + ",\"topName\":" + q(String.valueOf(g.scenario.sideName.get(Side.TOP))) + ",\"bottomName\":" + q(String.valueOf(g.scenario.sideName.get(Side.BOTTOM)))
        + ",\"result\":{\"winner\":" + (w == null ? "null" : q(w.name())) + ",\"reason\":" + (reason == null ? "null" : q(reason))
        + ",\"bannersTop\":" + g.banners(Side.TOP) + ",\"bannersBottom\":" + g.banners(Side.BOTTOM) + ",\"target\":" + g.bannersNeeded() + ",\"sideTurns\":" + g.turn() + "}"
        + ",\"seats\":[" + seats + "]}";
  }

  /** The game's id: its scenario and first action (the start, with its seed), the same on every client. */
  static String gameId(Game g) { return LogNames.part(String.valueOf(g.scenario.code)) + "-" + sha(String.valueOf(g.scenario.code) + "\n" + g.firstAction()).substring(0, 24); }
  static String historyHash(Game g) { return sha(String.join("\n", g.encodedHistory())); }

  // ---------------------------------------------------------------- Help › Game results…

  static void showDialog(java.awt.Component owner) {
    JTextField name = new JTextField(prefs().get("ccnet", ""), 20);
    JTextField profile = new JTextField(prefs().get("ccnetProfile", ""), 32);   // the profile page's address (Mark, 15 Nov 2026: codes go in the profile)
    JCheckBox record = new JCheckBox(I18n.t("ui.results.recordMine"), recording());
    JCheckBox hide = new JCheckBox(I18n.t("ui.results.hide"), prefs().getBoolean("hidden", false));
    JLabel status = new JLabel(" ");
    JButton link = new ccue.ui.ReadableButton(I18n.t("ui.results.link")), open = new ccue.ui.ReadableButton(I18n.t("ui.results.openForum")), page = new ccue.ui.ReadableButton(I18n.t("ui.results.openResults"));
    String[] thread = { null };
    ccue.ui.FrontDoor.available(open, false, null);
    JPanel p = new JPanel(new java.awt.GridBagLayout());
    java.awt.GridBagConstraints c = new java.awt.GridBagConstraints(); c.anchor = java.awt.GridBagConstraints.WEST; c.insets = new java.awt.Insets(3, 3, 3, 3);
    c.gridx = 0; c.gridy = 0; c.gridwidth = 3; p.add(new JLabel("<html><div style='width:440px'>" + esc(I18n.t("ui.results.intro")) + "</div></html>"), c);
    c.gridy = 1; c.gridwidth = 1; p.add(new JLabel(I18n.t("ui.results.username")), c);
    c.gridx = 1; p.add(name, c); c.gridx = 2; p.add(link, c);
    c.gridx = 0; c.gridy = 2; c.gridwidth = 1; p.add(new JLabel(I18n.t("ui.results.profile")), c);
    c.gridx = 1; c.gridwidth = 2; p.add(profile, c);
    c.gridx = 0; c.gridy = 3; c.gridwidth = 3; p.add(status, c);
    c.gridy = 4; p.add(open, c);
    c.gridy = 5; p.add(record, c);
    c.gridy = 6; p.add(hide, c);
    c.gridy = 7; p.add(page, c);
    java.util.function.Consumer<String> show = s -> SwingUtilities.invokeLater(() -> status.setText("<html><div style='width:440px'>" + s + "</div></html>"));
    Runnable refresh = () -> new Thread(() -> {
      try {
        String key = prefs().get("key", ""); if (key.isEmpty()) { show.accept(esc(I18n.t("ui.results.notLinked"))); return; }
        String me = call("GET", base() + "/me", null, null);
        Matcher l = Pattern.compile("\\{\"id\":\\d+,\"site\":\"ccnet\",\"handle\":\"((?:[^\"\\\\]|\\\\.)*)\",\"status\":\"(\\w+)\"(?:,\"code\":\"([^\"]*)\")?(?:,\"thread\":\"([^\"]*)\")?").matcher(me);
        String h = null, st = null, code = null, th = null; while (l.find()) { h = unq(l.group(1)); st = l.group(2); code = l.group(3); th = l.group(4); }
        if (st == null) show.accept(esc(I18n.t("ui.results.notLinked")));
        else if ("verified".equals(st)) show.accept("<b>" + esc(I18n.t("ui.results.verified", h)) + "</b>");
        else { thread[0] = th; SwingUtilities.invokeLater(() -> ccue.ui.FrontDoor.available(open, thread[0] != null, null)); show.accept(esc(I18n.t("ui.results.pending", h)) + "<br><b style='font-size:120%'>" + esc(code) + "</b><br>" + esc(I18n.t("ui.results.postIt"))); }
      } catch (IOException e) { show.accept(esc(I18n.t("ui.results.offline", e.getMessage()))); }
    }, "ccnue results").start();
    link.addActionListener(e -> {
      String u = name.getText().trim(); if (u.isEmpty()) return;
      String pf = profile.getText().trim();
      prefs().put("ccnet", u); prefs().put("ccnetProfile", pf); ccue.ui.FrontDoor.available(link, false, null);
      new Thread(() -> {
        try {
          ensurePlayer();
          String r = call("POST", base() + "/links/code", ("{\"site\":\"ccnet\",\"username\":" + q(u) + (pf.isEmpty() ? "" : ",\"profileUrl\":" + q(pf)) + "}").getBytes(StandardCharsets.UTF_8), "application/json");
          thread[0] = str(r, "thread");
          if ("verified".equals(str(r, "status"))) show.accept("<b>" + esc(I18n.t("ui.results.verified", u)) + "</b>");
          else { SwingUtilities.invokeLater(() -> ccue.ui.FrontDoor.available(open, thread[0] != null, null)); show.accept(esc(I18n.t("ui.results.pending", u)) + "<br><b style='font-size:120%'>" + esc(str(r, "code")) + "</b><br>" + esc(I18n.t("ui.results.postIt"))); }
        } catch (IOException ex) { show.accept(esc(ex.getMessage())); }
        SwingUtilities.invokeLater(() -> ccue.ui.FrontDoor.available(link, true, null));
      }, "ccnue results").start();
    });
    open.addActionListener(e -> { if (thread[0] != null) VASSAL.tools.BrowserSupport.openURL(thread[0]); });
    page.addActionListener(e -> VASSAL.tools.BrowserSupport.openURL(base() + "/stats/scenarios?module=" + MODULE));
    record.addActionListener(e -> { prefs().putBoolean("record", record.isSelected()); if (record.isSelected() && prefs().get("agreed", "").equals("no")) prefs().put("agreed", "yes"); });
    hide.addActionListener(e -> {
      prefs().putBoolean("hidden", hide.isSelected());
      new Thread(() -> { try { if (!prefs().get("key", "").isEmpty()) call("PATCH", base() + "/me", ("{\"hidden\":" + hide.isSelected() + "}").getBytes(StandardCharsets.UTF_8), "application/json"); } catch (IOException ex) { show.accept(esc(ex.getMessage())); } }).start();
    });
    refresh.run();
    JOptionPane.showMessageDialog(owner, p, I18n.t("ui.results.title"), JOptionPane.PLAIN_MESSAGE);
  }

  /** A player key for this computer: asked of the service once, kept in this computer's preferences. */
  static void ensurePlayer() throws IOException {
    if (!prefs().get("key", "").isEmpty()) return;
    String r = call("POST", base() + "/players", "{}".getBytes(StandardCharsets.UTF_8), "application/json");
    String key = str(r, "playerKey"); if (key == null) throw new IOException("no key given");
    prefs().put("key", key); prefs().put("playerId", String.valueOf(str(r, "playerId")));
  }

  // ---------------------------------------------------------------- HTTP and small helpers

  static String call(String method, String url, byte[] body, String type) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    try {
      c.setRequestMethod(method.equals("PATCH") ? "POST" : method);
      if (method.equals("PATCH")) c.setRequestProperty("X-HTTP-Method-Override", "PATCH");
      c.setConnectTimeout(10000); c.setReadTimeout(60000);
      String key = prefs().get("key", ""); if (!key.isEmpty()) c.setRequestProperty("authorization", "Bearer " + key);
      if (body != null) { c.setDoOutput(true); c.setRequestProperty("content-type", type); c.setFixedLengthStreamingMode(body.length); try (OutputStream o = c.getOutputStream()) { o.write(body); } }
      int st = c.getResponseCode();
      String reply = read(st >= 400 ? c.getErrorStream() : c.getInputStream());
      if (st >= 400) { String err = str(reply, "error"); throw new IOException(err != null ? err : "HTTP " + st); }
      return reply;
    } finally { c.disconnect(); }
  }
  static String read(InputStream in) throws IOException { if (in == null) return ""; try (InputStream i = in) { return new String(i.readAllBytes(), StandardCharsets.UTF_8); } }
  static byte[] gzip(byte[] b) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); try (GZIPOutputStream z = new GZIPOutputStream(o)) { z.write(b); } return o.toByteArray(); }
  static String str(String json, String key) {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json == null ? "" : json);
    return m.find() ? unq(m.group(1)) : null;
  }
  static String unq(String s) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c != '\\' || i + 1 >= s.length()) { b.append(c); continue; }
      char n = s.charAt(++i);
      switch (n) { case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'r': b.append('\r'); break;
        case 'u': if (i + 4 < s.length()) { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; } break;
        default: b.append(n); }
    }
    return b.toString();
  }
  static String q(String s) { return ccue.vassal.ReportRelay.q(s); }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
  static String sha(String s) {
    try { byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)); StringBuilder b = new StringBuilder(); for (byte x : h) b.append(String.format("%02x", x)); return b.toString(); }
    catch (Exception e) { return Integer.toHexString(s.hashCode()); }
  }
}
