// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccue.vassal.ServerPlay;
import ccue.results.GameTimes;

import ccue.ui.Coach;
import ccue.ui.Tip;
import ccue.vassal.ChatLog;
import ccue.vassal.DiceService;   // core's dice client (core v0.6.5, #146)
import ccue.engine.Side;
import ccue.engine.Fair;

import ccnue.engine.Action;
import ccnue.engine.*;
import ccnue.engine.Types.*;
import ccnue.ui.*;
import java.awt.*;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.GameState;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.command.NullCommand;

/**
 * Commands & Colors: Napoleonics Ultimate Edition — the rules-enforced game, hosted in VASSAL.
 *
 * VASSAL provides the window, chat, server play, PBEM logs and save files; the shared rules engine
 * (ccnue.engine) holds the game. Every player input is one engine Action, carried in an
 * {@link ActionCmd} with the dice/draws its originating client generated, so all clients, logs and
 * saves replay to the same state. Saves store the scenario and the action history ({@link StateCmd}).
 */
public final class CCNUEModule extends AbstractConfigurable implements GameComponent, CommandEncoder, Controller {
  // Wire tags in saves and logs: kept as CCN6* so existing games still load (like the dice tag ccdice1).
  static final String P_ACTION = "CCN6A\t", P_STATE = "CCN6S\t", P_REQUEST = "CCN6Q\t", P_REPLY = "CCN6Y\t";
  /** An undo, sent to the other players only (never logged): the VASSAL log shows the game as finally played (Mark, 7 Nov 2026). */
  static final String P_UNDO = "CCN6U\t";
  /** The game's versions and its scenario text (#360): a new tag, so older modules skip it (VASSAL drops a command no
   *  encoder reads) and play the state that follows as before. Never rename it. */
  static final String P_VERSION = "CCN6V\t";
  /** Game fingerprints and their recovery notes (#362): unlogged, sent to the other players only; older modules skip
   *  them. Never rename it. */
  static final String P_SYNC = "CCN6F\t";
  /** Who took each seat, by name (Mark, 14 Nov 2026): VASSAL's roster keys seats to the password and rewrites its names
   *  as a game is opened, so this record is the module's own; sent with each seat taken and saved with the game. Older
   *  modules skip it. Never rename it. */
  static final String P_SEATS = "CCN6P\t";
  /** The game's times (Mark, 16 Nov 2026; {@link GameTimes}): the whole record after each saved or sent state, and in the
   *  starting state of the log being written, kept current, so one log file holds the whole game for posting. Older modules skip it
   *  and the actions are untouched. Never rename it. */
  static final String P_TIMES = "CCN6T\t";
  /** A game set out and not yet started (Mark, 16 Nov 2026, Corunna: the host rejoined and no one could start it): its
   *  chosen options travel with its state, so any player seated at the table can start it. Older modules skip it. Never
   *  rename it. */
  static final String P_SETOUT = "CCN6O\t";
  /** A flare (Alt / Option + click): the hex and who sent it; never logged (older modules skip it). */
  static final String P_FLARE = "CCN6L\t";
  /** A line of sight thread shared with Cmd / Ctrl (LosThread): who, from, to, and a flag kept for 0.1.214 (no longer used). Never logged. */
  static final String P_LOS = "CCN6H\t";
  /** A tentative move on the mover's screen, shown on the other players' screens too (Mark, MD15 vs Richard, 1 Dec 2026,
   *  [t4.3.83]: "opponent has clicked on a unit and it moved on his screen but not on mine"). Never logged. */
  static final String P_PENDING = "CCN6M\t";
  /** The pointer (Pointer.java), live: who, where, x, y, flashing, on. Never logged. */
  static final String P_POINTER = "CCN6W\t";
  /** A pointer flash, written into the log (stepping through a game by email shows it). */
  static final String P_POINTMARK = "CCN6K\t";
  /** The player clocks (core PlayerClocks; standards "Player clocks"): the game's key, the clocks' record and whether to say
   *  it (Pause / Resume). Beside the game record, never in it; older modules skip it. Never rename it. */
  static final String P_CLOCKS = "CCN6C\t";
  /** The Guest Module (cc-ue-core standards, "The Guest Module"; Mark, 22 Nov 2026: "can CCN have a guest like Ancients
   *  (lite version)?"): the same code, name and version built by `tools/package.sh <ver> --guest` WITHOUT the set-up code
   *  (ccnue.vassal.Setup), the scenario library and the computer players. So it is the Guest because it cannot set up a
   *  game, not because a file says so: found by loading the class (VASSAL's module class loader serves no class files as
   *  resources: CCA 0.1.38). It never starts a game, whatever options arrive with a set-out battle or a save of one. */
  static final boolean GUEST = !present("ccnue.vassal.Setup");
  static boolean present(String cls) {
    try { Class.forName(cls, false, CCNUEModule.class.getClassLoader()); return true; }
    catch (ClassNotFoundException | LinkageError e) { return false; }
  }
  static boolean guest() { return GUEST; }
  /** The alpha build (`tools/package.sh <ver> --alpha`; Mark, 19 Dec 2026): only the alpha's scenarios, locked, opened by
   *  keys the Fair Play service gives testers it is released to (Tools › Alpha access…). Found by its ccnue/alpha.txt. */
  private static Boolean alphaBuild;
  static boolean alpha() {
    if (alphaBuild == null) {
      boolean a = false;
      try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("ccnue/alpha.txt")) { a = in != null; } catch (Exception e) { a = false; }
      alphaBuild = a;
    }
    return alphaBuild;
  }
  /** The 12 days of Christmas alpha (Mark, 19 Dec 2026): its calendar (core AlphaDays), when the build carries
   *  ccnue/alpha-days.txt ("<day> <code>..." lines; day 0 the tutorial's lesson ids), else null. Read once. */
  private static ccue.vassal.AlphaDays alphaDays; private static boolean alphaDaysRead;
  /** In the 12 days alpha, whether the service names this player a developer: a member of a developers' group, joined
   *  with its code (Have a code?; Mark, 21 Dec 2026: the v4 connection "only for developers identified by code entry"). */
  static boolean alphaDeveloper() {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
    return st != null && st.json != null && st.json.matches("(?s).*\"developer\"\\s*:\\s*true.*");
  }
  /** In the 12 Days alpha, whether the service gives this player every lesson in the days' order: a code holder (early
   *  testers, Mark, developers; Mark, 21 Dec 2026: "an unrestricted release of all the tutorials, also accessible to
   *  testers, including me on my existing code"). */
  static boolean alphaTutorials() {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
    return st != null && st.json != null && st.json.matches("(?s).*\"tutorials\"\\s*:\\s*true.*");
  }
  /** The lessons as the 12 Days bring them: Christmas Eve's, then each day's new ones (what its battles ask for, as the
   *  training path asks for them before a battle starts). */
  static List<Map.Entry<String, List<String>>> alphaDayPlan() {
    List<Map.Entry<String, List<String>>> out = new ArrayList<>();
    List<String> eve = new ArrayList<>(); eve.add("alpha-00"); eve.addAll(ALPHA_LESSONS.isEmpty() ? ccnue.ui.Training.CORE : ALPHA_LESSONS);
    out.add(new java.util.AbstractMap.SimpleEntry<>(I18n.t("ui.browser.day0", ccnue.ui.ScenarioBrowser.DAY_DATES.getOrDefault(0, "")), eve));
    Map<String, Scenario> byCode = new HashMap<>();
    for (String t : allTexts()) try { Scenario sc = Scenario.parse(t); byCode.putIfAbsent(sc.code, sc); } catch (RuntimeException e) { }
    Map<Integer, List<String>> days = new TreeMap<>();
    for (Map.Entry<String, Integer> e : ccnue.ui.ScenarioBrowser.DAYS.entrySet()) {
      List<String> dl = ALPHA_DAY_LESSONS.getOrDefault(e.getKey(), java.util.Collections.emptyList());
      Scenario sc = byCode.get(e.getKey());
      List<String> ids = sc == null ? dl : ccnue.ui.Training.needed(sc, false, java.util.Collections.emptySet(), dl);
      List<String> day = days.computeIfAbsent(e.getValue(), k -> new ArrayList<>());
      for (String id : ids) if (!day.contains(id)) day.add(id);
    }
    for (Map.Entry<Integer, List<String>> e : days.entrySet())
      out.add(new java.util.AbstractMap.SimpleEntry<>(I18n.t("ui.browser.dayN", e.getKey(), ccnue.ui.ScenarioBrowser.DAY_DATES.getOrDefault(e.getKey(), "")), e.getValue()));
    return out;
  }
  /** The lessons' texts from the server (Mark, 21 Dec 2026: "put wording and step fixes on the server, as long as my
   *  cost-free use is not put at risk"): one small zip, asked for once a start and only fetched when it changed. */
  static final String LESSONS_ZIP = "lessons.zip";
  /** The module's language files from the server's lessons.zip (i18n/ccnue_<lang>.properties, made with the module they
   *  were written for: Mark, 22 Dec 2026, the 12 Days' scenario text and translation fixes reach testers without a new
   *  module). Layered over the module's own; a reviewer's file in the Vassal folder still has the last word. */
  static volatile Map<String, byte[]> alphaText = new HashMap<>();
  static volatile boolean overridesSet;
  static InputStream textOverride(String lang) {
    byte[] a = alphaText.get(lang);
    File f = new File(VASSAL.Info.getConfDir(), "ccnue/ccnue_" + lang + ".properties");
    InputStream r = null; try { r = f.exists() ? new FileInputStream(f) : null; } catch (IOException e) { r = null; }
    if (a == null) return r;
    InputStream z = new java.io.ByteArrayInputStream(a);
    return r == null ? z : new java.io.SequenceInputStream(new java.io.SequenceInputStream(z, new java.io.ByteArrayInputStream("\n".getBytes())), r);
  }
  static void alphaLessonsFromCache() {
    java.io.File f = new java.io.File(ccue.vassal.AlphaDays.cacheDir("CCNue"), LESSONS_ZIP);
    if (!f.isFile()) return;
    Map<String, String> texts = new HashMap<>(); Map<String, byte[]> text = new HashMap<>();
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
      // texts written for an older module never cover this one's own (for.txt: the version they were written for)
      java.util.zip.ZipEntry fe = z.getEntry("for.txt"); String forV = null;
      if (fe != null) try (InputStream in = z.getInputStream(fe)) { forV = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim(); }
      if (forV == null || versionBefore(forV, VERSION)) { LOG.info("CCNue: alpha: the server's lessons are for " + forV + ", older than " + VERSION + ": the module's own are used"); return; }
      for (java.util.Enumeration<? extends java.util.zip.ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
        java.util.zip.ZipEntry e = en.nextElement(); String n = e.getName().replaceAll("^.*/", "");
        if (!e.isDirectory() && n.matches("ccnue_[a-z]{2}\\.properties") && e.getSize() < 2_000_000) {
          try (InputStream in = z.getInputStream(e)) { text.put(n.substring(6, 8), in.readAllBytes()); } continue; }
        if (e.isDirectory() || !n.matches("[A-Za-z0-9_-]+\\.txt") || e.getSize() > 200_000) continue;
        try (InputStream in = z.getInputStream(e)) { texts.put("ccnue/lessons/" + n, new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)); }
      }
    } catch (Exception e) { LOG.info("CCNue: alpha: lessons from the server not read: " + e.getMessage()); return; }
    if (!texts.isEmpty()) ccnue.engine.LessonGame.override = texts::get;
    if (!text.isEmpty()) {   // the module's words from the server: scenario text, card wording, fixed translations
      alphaText = text;
      if (overridesSet) javax.swing.SwingUtilities.invokeLater(() -> { Text.setOverrides(CCNUEModule::textOverride); I18n.setLanguage(I18n.language()); });
    }
  }
  /** Whether version a ("0.1.480") comes before b. */
  static boolean versionBefore(String a, String b) {
    String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? verPart(x[i]) : 0, q = i < y.length ? verPart(y[i]) : 0;
      if (p != q) return p < q;
    }
    return false;
  }
  private static int verPart(String s) { try { return Integer.parseInt(s.replaceAll("\\D.*", "")); } catch (NumberFormatException e) { return 0; } }
  /** Asks the server for newer lesson texts (off the event thread). */
  // ---- "Anyone up for a game?" (Mark, 22 Dec 2026: "build it now, we can always disable it if there are problems"):
  // the service posts the ask in one channel of the games server; it comes down when someone joins this player's game
  // (OnlineTable.someoneJoined), when they take it down or ask again, or after two hours.
  /** Whether the service offers asking (its off switch: /alpha/status "lfg"). */
  static boolean alphaAskOn() {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
    return st != null && st.name != null && st.json != null && st.json.matches("(?s).*\"lfg\"\\s*:\\s*true.*");
  }
  private static volatile boolean alphaAsked;
  private static String jsonStr(String v) {
    StringBuilder b = new StringBuilder("\"");
    for (char c : String.valueOf(v).toCharArray()) { if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
    return b.append('"').toString();
  }
  /** POSTs to the service's /alpha/<path>; the status code, or -1 when it could not be reached. */
  private static int alphaPost(String path, String fields) {
    try {
      String secret = ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current());
      String body = "{\"module\":\"" + ccue.engine.Fair.SERVICE_MODULE + "\",\"secret\":" + jsonStr(secret) + fields + "}";
      return java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build().send(
          java.net.http.HttpRequest.newBuilder(java.net.URI.create(ccue.vassal.DiceService.url.replaceAll("/+$", "") + "/alpha/" + path))
              .timeout(java.time.Duration.ofSeconds(20)).header("content-type", "application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(),
          java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode();
    } catch (Exception e) { LOG.info("CCNue: alpha: " + path + ": " + e.getMessage()); return -1; }
  }
  /** The window: which battle (an open day's, or any), which side, a note; Post, or take the last ask down. */
  static void alphaAsk(java.awt.Component near) {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
    if (st == null || st.name == null) { JOptionPane.showMessageDialog(near, I18n.t("ui.lfg.signIn"), I18n.t("ui.lfg.title"), JOptionPane.INFORMATION_MESSAGE); return; }
    List<String[]> battles = new ArrayList<>(); battles.add(new String[]{ I18n.t("ui.lfg.any"), "", "0" });
    for (int i = 1; i < st.steps.size(); i++) { ccue.vassal.AlphaDays.Step s = st.steps.get(i); if (!s.open) continue;
      for (String c : s.scenarios) { String n = alphaScenarioName(c); battles.add(new String[]{ I18n.t("ui.lfg.dayBattle", i, n), n, String.valueOf(i) }); } }
    JComboBox<String> battle = new JComboBox<>(battles.stream().map(b -> b[0]).toArray(String[]::new));
    if (battles.size() > 1) battle.setSelectedIndex(battles.size() - 1);   // the newest day's battle first
    String[][] sides = { { I18n.t("ui.lfg.either"), "" }, { ccnue.ui.ScenarioBrowser.sideText(ccnue.ui.ScenarioBrowser.FRENCH), "the French" }, { ccnue.ui.ScenarioBrowser.sideText(ccnue.ui.ScenarioBrowser.ALLIES), "the Allies" } };
    JComboBox<String> side = new JComboBox<>(java.util.Arrays.stream(sides).map(x -> x[0]).toArray(String[]::new));
    JTextField note = new JTextField(30);
    ((javax.swing.text.AbstractDocument) note.getDocument()).setDocumentFilter(new javax.swing.text.DocumentFilter() {
      @Override public void replace(FilterBypass fb, int o, int l, String t, javax.swing.text.AttributeSet a) throws javax.swing.text.BadLocationException {
        if (t != null && fb.getDocument().getLength() - l + t.length() > 140) t = t.substring(0, Math.max(0, 140 - fb.getDocument().getLength() + l)); super.replace(fb, o, l, t, a); }
    });
    JPanel p = new JPanel(new java.awt.GridBagLayout()); java.awt.GridBagConstraints g = new java.awt.GridBagConstraints();
    g.gridx = 0; g.gridy = 0; g.gridwidth = 2; g.anchor = java.awt.GridBagConstraints.WEST; g.insets = new java.awt.Insets(0, 0, 10, 0);
    JLabel intro = new JLabel("<html><div style='width:340px'>" + I18n.t("ui.lfg.intro") + "</div></html>"); p.add(intro, g);
    g.gridwidth = 1; g.insets = new java.awt.Insets(3, 0, 3, 8);
    String[] labels = { "ui.lfg.battle", "ui.lfg.side", "ui.lfg.note" }; java.awt.Component[] fields = { battle, side, note };
    for (int i = 0; i < 3; i++) { g.gridy = i + 1; g.gridx = 0; g.fill = java.awt.GridBagConstraints.NONE; p.add(new JLabel(I18n.t(labels[i])), g);
      g.gridx = 1; g.fill = java.awt.GridBagConstraints.HORIZONTAL; p.add(fields[i], g); }
    String post = I18n.t("ui.lfg.post"), down = I18n.t("ui.lfg.takeDown"), cancel = I18n.t("ui.panel.cancel");
    Object[] opts = alphaAsked ? new Object[]{ post, down, cancel } : new Object[]{ post, cancel };
    int k = JOptionPane.showOptionDialog(near, p, I18n.t("ui.lfg.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, post);
    if (k < 0 || opts[k] == cancel) return;
    boolean off = opts[k] == down;
    String[] b = battles.get(Math.max(0, battle.getSelectedIndex())); String sd = sides[Math.max(0, side.getSelectedIndex())][1];
    String room = OnlineTable.hostedRoom();
    String fields2 = off ? "" : ",\"battle\":" + jsonStr(b[1]) + ",\"day\":" + b[2] + ",\"side\":" + jsonStr(sd) + ",\"note\":" + jsonStr(note.getText().trim()) + (room == null ? "" : ",\"room\":" + jsonStr(room));
    new Thread(() -> {
      int code = alphaPost(off ? "lfg-off" : "lfg", fields2);
      if (code == 200) alphaAsked = !off;
      String msg = code == 200 ? I18n.t(off ? "ui.lfg.down" : room == null ? "ui.lfg.posted" : "ui.lfg.postedRoom") : code == 429 ? I18n.t("ui.lfg.tooSoon") : code == 403 ? I18n.t("ui.lfg.off") : I18n.t("ui.lfg.failed");
      SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(near, "<html><div style='width:340px'>" + msg + "</div></html>", I18n.t("ui.lfg.title"), code == 200 ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE));
    }, "ccnue-alpha-ask").start();
  }
  /** Someone joined this player's game: their ask comes down (quietly, in the background). */
  static void alphaAskOff() {
    if (!alphaAsked) return; alphaAsked = false;
    new Thread(() -> alphaPost("lfg-off", ""), "ccnue-alpha-ask-off").start();
  }
  static void alphaLessonsFetch() {
    try {
      java.io.File dir = ccue.vassal.AlphaDays.cacheDir("CCNue"), f = new java.io.File(dir, LESSONS_ZIP);
      String have = "";
      if (f.isFile()) { java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256"); for (byte b : md.digest(java.nio.file.Files.readAllBytes(f.toPath()))) have += String.format("%02x", b); }
      String secret = ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current());
      String body = "{\"module\":\"" + ccue.engine.Fair.SERVICE_MODULE + "\",\"secret\":\"" + secret + "\",\"have\":\"" + have + "\"}";
      java.net.http.HttpResponse<byte[]> r = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build().send(
          java.net.http.HttpRequest.newBuilder(java.net.URI.create(ccue.vassal.DiceService.url.replaceAll("/+$", "") + "/alpha/lessons"))
              .timeout(java.time.Duration.ofSeconds(15)).header("content-type", "application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(),
          java.net.http.HttpResponse.BodyHandlers.ofByteArray());
      if (r.statusCode() != 200 || r.body() == null || r.body().length == 0 || r.body().length > 5_000_000) return;
      dir.mkdirs(); java.io.File tmp = new java.io.File(dir, LESSONS_ZIP + ".new");
      java.nio.file.Files.write(tmp.toPath(), r.body());
      java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      alphaLessonsFromCache();
    } catch (Exception e) { LOG.info("CCNue: alpha: lessons not fetched: " + e.getMessage()); }
  }
  /** One battle of the calendar: "CODE", or "CODE:bot=SIDE" when Bernabotte always plays that side (ScenarioBrowser.FIXED_BOT). */
  static void alphaDayBattle(String word, int d, List<String> dayLessons) {
    String[] cw = word.split(":"); String c = cw[0];
    for (int q = 1; q < cw.length; q++) if (cw[q].startsWith("bot=")) try { ccnue.ui.ScenarioBrowser.FIXED_BOT.put(c, ccue.engine.Side.valueOf(cw[q].substring(4))); } catch (IllegalArgumentException x) { }
    ccnue.ui.ScenarioBrowser.DAYS.put(c, d); if (!dayLessons.isEmpty()) ALPHA_DAY_LESSONS.put(c, dayLessons);
  }
  static synchronized ccue.vassal.AlphaDays alphaDays() {
    if (!alphaDaysRead) { alphaDaysRead = true;
      String t = null;
      try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("ccnue/alpha-days.txt")) { t = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); } catch (Exception e) { t = null; }
      if (t != null) {
        alphaDays = new ccue.vassal.AlphaDays("CCNue", ccue.vassal.AlphaDays.cacheDir("CCNue"), ccue.vassal.AlphaContent.get());
        ccue.vassal.AlphaAccess.days = alphaDays;
        ccue.vassal.AlphaAccess.daysHost = new AlphaDaysHost();
        ccnue.ui.LessonWindow.dayPlan = () -> alphaTutorials() ? alphaDayPlan() : null;
        OnlineTable.someoneJoined = CCNUEModule::alphaAskOff;
        alphaLessonsFromCache();
        ccue.vassal.AlphaDays ad = alphaDays;   // a day's battles start once the service says it is open to this player
        ccnue.ui.ScenarioBrowser.dayOpen = d -> { ccue.vassal.AlphaDays.Status st = ad.last(); return st != null && st.open(d); };
        java.time.LocalDate start = null;
        // Roliça (in the code) is listed from Christmas Eve for the lessons, and starts on its day like the rest (Mark, 21 Dec
        // 2026: "Christmas Eve being tutorial only! no scenarios")
        for (String line : t.split("\\R")) {
          line = line.replaceAll("#.*", "").trim(); if (line.isEmpty()) continue;
          String[] w = line.split("\\s+");
          if (w[0].equals("start")) { start = java.time.LocalDate.parse(w[1]); ALPHA_START = start; continue; }
          int d; try { d = Integer.parseInt(w[0]); } catch (NumberFormatException e) { continue; }
          if (start != null) ccnue.ui.ScenarioBrowser.DAY_DATES.put(d, start.plusDays(d).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH)));
          if (d == 0) {   // the lessons; a word starting with a capital is an optional Christmas Eve battle (GG00, Mark 24 Dec 2026)
            for (int i = 1; i < w.length; i++) if (!Character.isUpperCase(w[i].charAt(0))) ALPHA_LESSONS.add(w[i]); else alphaDayBattle(w[i], 0, java.util.Collections.emptyList());
            continue;
          }
          List<String> dayLessons = new ArrayList<>();   // "@lesson": what the day brings, asked for before its battles
          for (int i = 1; i < w.length; i++) if (w[i].startsWith("@")) dayLessons.add(w[i].substring(1));
          for (int i = 1; i < w.length; i++) if (!w[i].startsWith("@")) alphaDayBattle(w[i], d, dayLessons);
        }
      }
    }
    return alphaDays;
  }
  /** The 12 Days window's CCN parts (core AlphaDaysWindow): title, the box cover, battle names, and its buttons. */
  static final class AlphaDaysHost implements ccue.vassal.AlphaAccess.DaysHost {
    public String title() { return I18n.t("ui.alpha.ccnTitle"); }
    public java.awt.Image banner() { return ccnue.ui.GmtBoxes.cover("box_base"); }
    @Override public javax.swing.JComponent bannerPanel() { return ccnue.ui.ChristmasBanner.create(ALPHA_START, CCNUEModule::alphaAsk, CCNUEModule::alphaAskOn, () -> { CCNUEModule m = getInstance(); if (m != null) m.showTutorial(); }); }
    public String scenarioName(String code) {
      String n = alphaScenarioName(code);
      return code.startsWith("EPIC") && !n.toLowerCase(java.util.Locale.ROOT).startsWith("epic") ? "Epic " + n : n;
    }
    // the trial's own introduction first (lesson alpha-00; Mark, 20 Dec 2026), not one of the lessons the server counts
    public void openCourse() { CCNUEModule m = getInstance(); if (m != null) m.showTutorial("alpha-00," + String.join(",", ALPHA_LESSONS.isEmpty() ? ccnue.ui.Training.CORE : ALPHA_LESSONS)); }
    // Join a game from the calendar (Mark, 21 Dec 2026: "I think we'll need a join button here")
    @Override public Runnable join() { return () -> { CCNUEModule m = getInstance(); if (m != null) m.joinGame(); }; }
    @Override public String joinLabel() { return I18n.t("ui.join.title"); }
    // each day's tile lists the lessons it brings (Mark, 22 Dec 2026: "I do not see lessons available in the 12 days
    // panel beyond christmas eve"; "for testing, i need to access them before the release")
    @Override public List<String[]> dayLessons(int day) {
      // the plan parses every scenario: once for the window's tiles, not once a tile
      long now = System.currentTimeMillis();
      if (plan == null || now - planAt > 5000) { plan = alphaDayPlan(); planAt = now; }
      Set<String> before = new HashSet<>(); List<String> ids = null;
      String want = I18n.t("ui.browser.dayN", day, ccnue.ui.ScenarioBrowser.DAY_DATES.getOrDefault(day, ""));
      for (int i = 0; i < plan.size(); i++) {
        if (i > 0 && plan.get(i).getKey().equals(want)) { ids = plan.get(i).getValue(); break; }
        before.addAll(plan.get(i).getValue());
      }
      if (ids == null) return null;
      CCNUEModule m = getInstance(); Set<String> done = m == null ? java.util.Collections.emptySet() : m.lessonsDoneAll();
      List<String[]> out = new ArrayList<>();
      for (String id : ids) if (!before.contains(id)) out.add(new String[]{ id, ccnue.ui.Training.title(id), done.contains(id) ? "done" : "" });
      return out;
    }
    private List<Map.Entry<String, List<String>>> plan; private long planAt;
    @Override public boolean lessonsAhead() { return alphaTutorials(); }
    @Override public void openLesson(String id) { CCNUEModule m = getInstance(); if (m != null) m.showTutorial(id); }
    @Override public String lessonsHeading() { return I18n.t("ui.alpha.dayLessons"); }
    public void play(String code) {
      CCNUEModule m = getInstance(); if (m == null) return;
      ccnue.ui.ScenarioBrowser.presetScenario(code); m.browseFromFront();
    }
  }
  /** A battle's short name for the 12 Days window: from the scenario when this player has it, else from the catalogue. */
  static synchronized String alphaScenarioName(String code) {
    if (ALPHA_NAMES.isEmpty()) for (String t : allTexts()) {
      try { Scenario sc = Scenario.parse(t); if (!sc.name.isEmpty()) ALPHA_NAMES.putIfAbsent(sc.code, sc.name); } catch (RuntimeException e) { }
    }
    String have = ALPHA_NAMES.get(code); if (have != null) return have;
    String k = code.matches("[A-Z]\\d{3}") ? code.substring(1) : code;
    String[] row = Scenario.catalogueAll().get(k);
    return row == null || row.length < 2 ? code : catalogueShortName(row[1]);
  }
  private static final Map<String, String> ALPHA_NAMES = new HashMap<>();
  /** "001 Roliça (French First Position) (17 August 1808)" → "Roliça (French First Position)". */
  static String catalogueShortName(String n) {
    String s = n.replaceFirst("^\\S+\\s+", "").replaceFirst("\\s*\\([^()]*\\d{4}\\)\\s*$", "").trim();
    return s.isEmpty() ? n : s;
  }
  /** The days alpha's first day (alpha-days.txt "start"), or null. */
  static volatile java.time.LocalDate ALPHA_START;
  /** The tutorial lessons that open Day 1 (the alpha's day 0). */
  static final Set<String> ALPHA_LESSONS = new LinkedHashSet<>();
  /** The days alpha: each battle's day lessons ("@lesson" on its day in alpha-days.txt: the variants of Days 9-12). */
  static final Map<String, List<String>> ALPHA_DAY_LESSONS = new HashMap<>();
  /** A lesson finished: told to the service in the days alpha (off the event thread). */
  /**
   * The 12 Days trial's lessons the server counts as done, for the Tutorial's ticks on any computer (Mark, 22 Dec 2026:
   * "it resolves a potential confusion"): every lesson of a lessons step the server calls done, from its last answer.
   * The server says how many of a step's lessons are done, not which, so a step part done ticks only what this computer did.
   */
  static Set<String> alphaLessonsDoneOnServer() {
    Set<String> out = new TreeSet<>();
    try {
      ccue.vassal.AlphaDays d = alphaDays(); ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
      if (st != null) for (ccue.vassal.AlphaDays.Step x : st.steps)
        if ("lessons".equals(x.kind) && (x.done || x.need > 0 && x.have >= x.need)) out.addAll(x.lessons.isEmpty() && x.day(st.steps) == 0 ? ALPHA_LESSONS : x.lessons);
      List<String> all = serverLessons(st); if (all != null) out.addAll(all);
    } catch (RuntimeException e) { /* no ticks from the server: this computer's own record still shows */ }
    return out;
  }
  /** Every lesson the service holds for this player, done on any computer (fairplay-service 0.6.43, "lessonsDone"; #ccnue,
   *  Allan, 23 Dec 2026: "Am now on a different PC. The stuff I did this afternoon hasn't transfered"), or null from a
   *  service that does not list them (it then takes only the Christmas Eve lessons). */
  static List<String> serverLessons(ccue.vassal.AlphaDays.Status st) {
    if (st == null || st.json == null) return null;
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"lessonsDone\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(st.json);
    if (!m.find()) return null;
    List<String> l = new ArrayList<>();
    java.util.regex.Matcher q = java.util.regex.Pattern.compile("\"([a-z0-9][a-z0-9-]{0,39})\"").matcher(m.group(1));
    while (q.find()) l.add(q.group(1));
    return l;
  }
  /** Whether the service keeps every lesson (and not only the Christmas Eve ones). */
  static boolean serverKeepsAllLessons(ccue.vassal.AlphaDays d) { return d != null && serverLessons(d.last()) != null; }
  static void alphaLessonDone(String id) {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null;
    if (d == null || !ALPHA_LESSONS.contains(id) && !serverKeepsAllLessons(d)) return;
    new Thread(() -> { try { d.lessonDone(ccue.vassal.DiceService.url, ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current()), id);
        SwingUtilities.invokeLater(() -> { CCNUEModule m = getInstance(); if (m != null) m.alphaRefreshed(); }); }
      catch (Exception e) { LOG.info("CCNue: alpha: lesson " + id + " not counted yet (told again at the next start): " + e); } }, "ccnue-alpha-lesson").start();
  }
  /** The games already told to the service this session. */
  private final Set<String> alphaGamesTold = new HashSet<>();
  /** Finished games not yet counted by the service, kept until it takes them ("code|game id|result" lines): sent again
   *  at every start, so a game finished offline, or before its day opened, still counts (Marc, tester, 22 Dec 2026:
   *  two Roliça games finished, "it still says i need to play one more game"). */
  static final String ALPHA_PENDING = "alphaPending";
  static java.util.prefs.Preferences alphaPrefs() { return java.util.prefs.Preferences.userRoot().node("ccnue/alpha"); }
  static synchronized java.util.List<String> alphaPending() {
    String v = alphaPrefs().get(ALPHA_PENDING, "");
    java.util.List<String> l = new java.util.ArrayList<>(); for (String x : v.split("\n")) if (!x.trim().isEmpty()) l.add(x.trim()); return l;
  }
  static synchronized void alphaPendingSet(java.util.List<String> l) {
    if (l.isEmpty()) alphaPrefs().remove(ALPHA_PENDING); else alphaPrefs().put(ALPHA_PENDING, String.join("\n", l));
    try { alphaPrefs().flush(); } catch (java.util.prefs.BackingStoreException e) { /* kept in memory until Vassal quits */ }
  }
  /** A finished game with Fair Play dice: told to the service in the days alpha (off the event thread). Called when the
   *  game ends here and when a finished game is opened, not only from the Score button (before 0.1.491 it was only
   *  from Score…, so a game closed without it never counted). */
  void alphaGameDone() {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null;
    if (d == null || game == null || game.phase() != Game.Phase.OVER || replayingLog()) return;
    String gid = game.diceGame(), code = game.scenario.code;
    if (gid == null || !alphaGamesTold.add(gid)) return;
    String result = game.winner() == null ? "" : String.valueOf(game.winner());
    String entry = code + "|" + gid + "|" + result;
    synchronized (CCNUEModule.class) { java.util.List<String> l = alphaPending(); if (!l.contains(entry)) { l.add(entry); alphaPendingSet(l); } }
    new Thread(() -> alphaSendPending(d), "ccnue-alpha-game").start();
  }
  /** Sends the finished games still waiting (off the event thread), then shows the counted ones. */
  void alphaSendPending(ccue.vassal.AlphaDays d) {
    String secret; try { secret = ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current()); } catch (RuntimeException e) { return; }
    if (alphaSendPending(d, ccue.vassal.DiceService.url, secret)) SwingUtilities.invokeLater(this::alphaRefreshed);
  }
  /** Each waiting game counted, or refused for good, leaves the list; "not opened yet" (a day not open for this player),
   *  not signed in and no connection keep it for the next start. True when any was counted. */
  static boolean alphaSendPending(ccue.vassal.AlphaDays d, String url, String secret) {
    boolean any = false;
    for (String e : alphaPending()) {
      String[] f = e.split("\\|", -1); if (f.length < 3) { alphaPendingDrop(e); continue; }
      try {
        d.gameDone(url, secret, f[0], f[1], f[2].isEmpty() ? null : f[2]);
        alphaPendingDrop(e); any = true;
      } catch (ccue.vassal.DiceService.Refused r) {
        java.util.logging.Logger.getLogger("ccnue.alpha").log(java.util.logging.Level.INFO, "game " + e + " not counted: " + r.status + " " + r.getMessage());
        if (r.status == 400) alphaPendingDrop(e);   // too few secured rolls, another scenario, a third player: never counts
        if (r.status == 401 || r.status >= 500) break;   // not signed in, or the service is busy: all wait for the next start
      } catch (Exception x) {
        java.util.logging.Logger.getLogger("ccnue.alpha").log(java.util.logging.Level.INFO, "game " + e + " not sent", x); break;
      }
    }
    return any;
  }
  /** Signed in, or keys changed: finished games still waiting are sent now (a game finished before signing in with Discord). */
  void alphaResend() { ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; if (d != null && !alphaPending().isEmpty()) new Thread(() -> alphaSendPending(d), "ccnue-alpha-games").start(); }
  static synchronized void alphaPendingDrop(String e) { java.util.List<String> l = alphaPending(); if (l.remove(e)) alphaPendingSet(l); }
  /** New steps may be open, or keys gone: the library is read again and a browser already built is built afresh, so it
   *  shows them at once (Mark, 20 Dec 2026: battles of days not open yet were listed in full from files and keys
   *  held before server 0.6.29, until Vassal was restarted). */
  void alphaRefreshed() { alphaPurge(); reloadScenarios(); rebuildBrowser(); alphaBoxesSync(); }
  /** The boxes answer kept by the service with the player's Discord sign-in (fairplay-service 0.6.45; Mark, 24 Dec 2026:
   *  "The data needs to be server based and associated with discord id"): the service's answer wins on every computer;
   *  an answer only here is sent. An older service sends none, and the answer stays here. */
  void alphaBoxesSync() {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
    if (st == null || quickSetup == null || st.json == null) return;
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"boxes\"\\s*:\\s*(null|\"([0-7,]*)\")").matcher(st.json);
    if (!m.find()) return;   // a service before 0.6.45
    java.util.SortedSet<Integer> server = m.group(2) == null ? null : boxesOf(m.group(2)), local = quickSetup.owned();
    if (server != null && !server.equals(local)) { ccue.setup.Profile p = quickSetup.stored(); p.owned = server; p.ownedAsked = true; quickSetup.store(p); }
    else if (server == null && local != null) alphaBoxesSend(local);
  }
  static java.util.SortedSet<Integer> boxesOf(String item) {
    java.util.SortedSet<Integer> o = new java.util.TreeSet<>(); for (String x : item.split(",")) if (x.matches("[0-7]")) o.add(Integer.parseInt(x)); return o;
  }
  /** Tells the service the boxes this player owns; refused after Christmas Day for a change (the next status puts the
   *  service's answer back here). */
  static void alphaBoxesSend(java.util.SortedSet<Integer> owned) {
    if (owned == null || !alpha() || alphaDays() == null) return;
    StringBuilder id = new StringBuilder(); for (int b : owned) id.append(id.length() == 0 ? "" : ",").append(b);
    int tz = java.time.ZonedDateTime.now().getOffset().getTotalSeconds() / 60;
    new Thread(() -> {
      try {
        String secret = ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current());
        if (secret == null) return;
        String body = "{\"module\":\"" + ccue.engine.Fair.SERVICE_MODULE + "\",\"secret\":\"" + secret.replace("\\", "").replace("\"", "") + "\",\"kind\":\"boxes\",\"id\":\"" + id + "\",\"tz\":" + tz + "}";
        java.net.http.HttpResponse<String> r = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build().send(
          java.net.http.HttpRequest.newBuilder(java.net.URI.create(ccue.vassal.DiceService.url.replaceAll("/+$", "") + "/alpha/progress")).timeout(java.time.Duration.ofSeconds(20))
            .header("content-type", "application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) LOG.info("CCNue: alpha: boxes not kept by the service (" + r.statusCode() + "): " + r.body());
        if (r.statusCode() == 200 || r.statusCode() == 409) {   // the service's answer, back on this computer
          alphaDays().sync(ccue.vassal.DiceService.url, secret);
          SwingUtilities.invokeLater(() -> { CCNUEModule m = getInstance(); if (m != null) m.alphaBoxesSync(); });
        }
      } catch (Exception e) { LOG.info("CCNue: alpha: boxes not sent yet (sent again at the next start): " + e); }
    }, "ccnue-alpha-boxes").start();
  }
  /** The cached files of the steps not open to this player and with no key: not held before their day (they come
   *  again when it opens; Mark, 20 Dec 2026: "I trust that file is not a playable scenario"). */
  static void alphaPurge() {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
    if (st == null) return;
    java.io.File dir = ccue.vassal.AlphaDays.cacheDir("CCNue");
    for (ccue.vassal.AlphaDays.Step s : st.steps) if (!s.open && !st.keys.containsKey(s.id))
      for (String c : s.scenarios) for (String n : new String[] { c + ".txt.enc", c + ".notes.txt.enc" }) { java.io.File f = new java.io.File(dir, n); if (f.isFile() && !f.delete()) f.deleteOnExit(); }
  }
  /** Set while the browser is built again in place (no intro, no server-games check, the same card kept on show). */
  private boolean rebuilding;
  /** The browser built again from the library as it is now, when one was built and no game is on. */
  void rebuildBrowser() {
    if (game != null || startCard == null || guest()) return;
    rebuilding = true;
    try { showStart(); } catch (RuntimeException e) { LOG.error("CCNue: browser rebuild failed", e); } finally { rebuilding = false; }
  }
  /** The label a new Fair Play game carries: the scenario's name; in the alpha led by "[<code>]", which the service
   *  checks before a finished game counts toward the next day. Never a player's name (privacy notice, #488). */
  static String serviceLabel(Game g, String name) {
    String n = name == null ? "CCN UE" : name;
    return alpha() && g != null && g.scenario != null ? "[" + g.scenario.code + "] " + n : n;
  }
  /** Tools › Alpha access… (core AlphaAccess). */
  void alphaAccess() { ccue.vassal.AlphaAccess.window("CCNue", GameModule.getGameModule().getPlayerWindow(), (k, x) -> I18n.t(k, x), this::alphaChanged); }
  /** New keys: the browser lists the newly opened scenarios. */
  void alphaChanged() { if (alphaDays() != null) { alphaRefreshed(); alphaResend(); alphaTellLessons(); return; }
    try { GameModule.getGameModule().warn(ccue.vassal.AlphaAccess.t((k, x) -> I18n.t(k, x), "ui.alpha.restart")); } catch (RuntimeException e) { } }
  /** Once a session, after the service has answered: the lessons done on this computer that a service keeping every
   *  lesson (0.6.43) does not hold yet, so they are ticked on any computer (#ccnue, Allan, 23 Dec 2026). */
  void alphaTellLessons() {
    ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; List<String> onServer = d == null ? null : serverLessons(d.last());
    if (onServer == null || alphaLessonsTold) return;
    alphaLessonsTold = true;
    List<String> todo = new ArrayList<>(); for (String id : lessonsDone()) if (!onServer.contains(id) && id.matches("[a-z0-9][a-z0-9-]{0,39}") && todo.size() < 150) todo.add(id);
    if (todo.isEmpty()) return;
    new Thread(() -> {
      for (String id : todo) try { d.lessonDone(ccue.vassal.DiceService.url, ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current()), id); }
        catch (Exception e) { LOG.info("CCNue: alpha: lesson " + id + " not told: " + e.getMessage()); if (e instanceof ccue.vassal.DiceService.Refused) break; }
    }, "ccnue-alpha-all-lessons").start();
  }
  private boolean alphaLessonsTold;
  private boolean alphaChecked;
  /** The 12 Days window waits for a first-run screen (the test notice, the Quick setup) that opens it when done (Marc,
   *  tester, 22 Dec 2026: the window opened over them, and they could not be used until it was closed). */
  private boolean alphaHeld;
  /** The public build (Mark, 23 Nov 2026, "I take the recommendation": vassalengine.org): `tools/package.sh <ver> --public`
   *  leaves the computer players out of the file, so it is found as the Guest is, by loading a class. No computer
   *  opponent (a full build's game against one opens with that seat empty), and none of the visual extras beyond v5's
   *  sounds (figures, battle close-up, combat and move animation, dice on the battlefield). The full build (Mark and
   *  named testers) has everything, and says so on About. */
  static final boolean PUBLIC = !GUEST && !present("ccnue.engine.HeuristicBot");
  /** Settings: BernaBot searches one tree per spare core (up to 8) instead of the standard 3 (Mark, 11 Dec 2026). */
  static volatile boolean botDeeper = true;   // deeper search by default: 8 trees beat 3, 53.6% of 1,446 paired games (Mark, 17 Dec 2026)
  /** The player's style, chosen when the module is first opened (Preferences changes it from the next opening):
   *  0 came from v4, 1 came from v5 (v5.1's look, toolbar and Game Options), 2 the new look (this module's own). */
  static int STYLE = 2;
  static final String[] STYLE_CODES = { "V4", "V5", "NEW" };
  /** v5.1's look (the v4 and v5 styles): its toolbar, Game Options tab, keys, hand windows and dice ribbon. */
  static boolean v5Look() { return STYLE < 2; }
  /** Setting out and starting a battle: ccnue.vassal.Setup, found by name; null in the Guest Module. */
  interface SetupHook { void startNew(String scen, Set<String> options); void beginGame(Game g, Set<String> options, boolean tryService); }
  final SetupHook setup = findSetup();
  SetupHook findSetup() {
    try { return (SetupHook) Class.forName("ccnue.vassal.Setup").getDeclaredConstructor(CCNUEModule.class).newInstance(this); }
    catch (ReflectiveOperationException | LinkageError | ClassCastException e) { return null; }
  }
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CCNUEModule.class);
  /** Where to get the module, for the "needs a newer version" message; empty: no link. */
  static final String DOWNLOAD_URL = "";
  public static final String VERSION = "0.1.549";

  static final Map<String, String> SCENARIOS = new LinkedHashMap<>();
  /** The built-in scenarios (read from the module archive once it is known). */
  static synchronized Map<String, String> scenarios() {
    if (SCENARIOS.isEmpty()) for (String t : allTexts()) {
      try {
        Scenario sc = Scenario.parse(t); String k = sc.name + (sc.date.isEmpty() ? "" : " — " + sc.date);
        if (SCENARIOS.containsKey(k)) k += " (" + sc.code + ")";   // the same battle in another format (EPIC01 and GB01 Austerlitz): saves keep the first one's key
        SCENARIOS.put(k, t);
      }
      catch (RuntimeException e) { System.err.println("CCNue: bad scenario: " + e); }
    }
    return SCENARIOS;
  }
  private static Set<String> codes;
  /** Is this a scenario code of the module's (or the player's own) scenarios? (Recently played's seeding from old logs.) */
  static synchronized boolean knownCode(String code) {
    if (codes == null || codes.isEmpty()) {
      Set<String> c = new HashSet<>();
      for (String t : scenarios().values()) try { c.add(Scenario.parse(t).code); } catch (RuntimeException e) { }
      codes = c;
    }
    return codes.contains(code);
  }
  /** The module's scenarios, then (Full module only) the player's own from Documents/CCNUE Scenarios (UserScenarios). */
  static List<String> allTexts() {
    if (guest()) return new ArrayList<>();   // the Guest Module has no library: every game carries its own scenario text (CCN6V)
    List<String> l = new ArrayList<>(Scenario.builtIn()); if (canMakeScenarios()) l.addAll(UserScenarios.texts());
    // the days alpha: Roliça (written into the code) only once its day is open to this player, like the rest
    if (alpha() && alphaDays() != null && ccue.vassal.AlphaContent.get().key("s0") == null) l.remove(Scenario.ROLICA);
    return l;
  }
  /** Save scenario and New scenario (Mark, 20 Nov 2026): the Full module only, never a Guest build. */
  static boolean canMakeScenarios() { return !guest() && !alpha(); }   // never in the alpha (Mark, 19 Dec 2026: "The scenario builder should be disabled in this release")
  /** Read the scenarios again (after Save scenario). */
  static synchronized void reloadScenarios() { SCENARIOS.clear(); synchronized (CCNUEModule.class) { ALPHA_NAMES.clear(); } scenarios(); }
  static String keyOf(String text) { for (Map.Entry<String, String> e : scenarios().entrySet()) if (e.getValue().equals(text)) return e.getKey(); return null; }

  private static CCNUEModule instance;
  /** The live bridge (a game against a v4 player through UE's hidden v4 player, V4Bridge): where this player's steps
   *  go instead of the server; null otherwise. */
  static volatile java.util.function.Consumer<String> bridgeOut;
  /** The live bridge: the battle is on the board but the v4 player has not joined or drawn their cards yet. */
  static volatile boolean bridgeWaiting;
  /** A v4 game: the v4 player has still to take, in v4, the hits of the UE player's dice (the owner removes the blocks). */
  static volatile boolean bridgeHits;

  /** The live bridge: the game as read from the v4 room (the scenario's text, the whole history), this player's side. */
  static void bridgeState(String code, String text, List<String> history, String v4side) { bridgeState(code, text, history, v4side, false); }
  /** Epic v4 room, before the deal: this player's own pre-battle steps (Mother Russia), made here on the battle as set out,
   *  then sent to the hidden v4 player with the Draw (as an Epic v4 player rolls and places them before the deal). */
  static volatile boolean bridgePre;
  static void bridgeState(String code, String text, List<String> history, String v4side, boolean preview) {
    CCNUEModule m = instance; if (m == null) return;
    if (preview && bridgePre && m.game != null && code.equals(m.game.scenario.code)) return;   // (the player's own Mother Russia under way: kept)
    m.carried.put(code, text);
    m.keepCarried = true;
    try { m.loadState(code, history); } finally { m.keepCarried = false; }
    if (m.game != null && v4side != null) m.claimSide(v4side, false);   // the roster's side names are v4's ("French", "Allies")
    bridgePre = false;
    if (preview && m.game != null && !history.isEmpty() && preFor(m.game, m.mySide())) {
      // the reading's roll is no one's: this player's own, rolled afresh here (each player makes their own rolls)
      String st = history.get(0); int cut = st.indexOf("|~"); if (cut > 0) st = st.substring(0, cut);
      try {
        Game g2 = new Game(m.game.scenario, new java.security.SecureRandom());
        g2.apply(Action.decode(st));
        m.keepCarried = true;
        try { m.loadState(code, g2.encodedHistory()); } finally { m.keepCarried = false; }
        if (v4side != null) m.claimSide(v4side, false);
        bridgePre = preFor(m.game, m.mySide());
      } catch (RuntimeException e) { bridgePre = false; }
    }
  }
  /** A pre-battle Mother Russia step of this side's, still to make. */
  static boolean preFor(Game g, Side s) {
    Decision d = g == null ? null : g.decision();
    return s != null && d != null && d.side == s && d.msg != null && d.msg.key.startsWith("prompt.motherRussia");
  }
  /** The Draw: this player's pre-battle steps are all made (none was needed, or the last is done). */
  static boolean preDone() { CCNUEModule m = instance; return !bridgePre || m == null || !preFor(m.game, m.mySide()); }
  /** Rejoining a v4 room (Mark, 21 Dec 2026): the game on the board is a v4 game (played through the bridge, now out of
   *  its room) and this player holds a side in it: {scenario code, v4 side name}, else null. */
  static String[] rejoinable() {
    CCNUEModule m = instance;
    if (m == null || m.game == null || bridgeOut != null || !m.game.option(Game.HOLD_END) || m.game.phase() == Game.Phase.OVER) return null;
    Side s = m.mySide(); if (s == null) return null;
    return new String[] { m.game.scenario.code, m.rosterName(s) };
  }
  /** The game on the board as a state file for the hidden v4 player (the scenario's text and the history). */
  static void writeState(java.nio.file.Path f) throws IOException {
    CCNUEModule m = instance; if (m == null || m.game == null) throw new IOException("no game");
    StringBuilder b = new StringBuilder();
    b.append("SCENARIO ").append(m.game.scenario.code).append('\n');
    b.append("TEXT ").append(Base64.getEncoder().encodeToString(m.game.scenario.source.getBytes(java.nio.charset.StandardCharsets.UTF_8))).append('\n');
    for (String x : m.game.encodedHistory()) b.append("H ").append(x).append('\n');
    java.nio.file.Files.write(f, b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }
  /** The live bridge: one step of the v4 player's, as read from the v4 room. */
  static void bridgeAct(String enc, Side from) {
    CCNUEModule m = instance; if (m == null || m.game == null) return;
    ActionCmd c = new ActionCmd(from == null ? "" : from.name(), enc);
    try { GameModule.getGameModule().getLogger().log(c); } catch (RuntimeException ignored) { }
    m.receive(c);
  }
  String scenarioName;
  /** Play by email held on the server (ServerPlay; Mark, 7 Dec 2026). */
  final ServerPlay server = new ServerPlay(new ServerHost(this));   // core v0.240.0 (shared services, step 2)
  Game game;
  GamePanel panel;
  /** While a kept screen layout sets the hand layout: the setting changes, the hand is not docked or put out. */
  static volatile boolean handQuiet;
  JPanel holder;
  JPanel startCard;
  int requestSeq;
  /** This session's prefix for request ids: random, never GameModule.getUserId(), which is the player's VASSAL password
   *  (cc-ue-core docs/fair-play.md, "The player's password"; CCA 0.1.84). */
  static final String REQ = Fair.nonce().substring(0, 12);
  final Map<String, Action> pendingOverrides = new HashMap<>();
  /** Game over, play again, Match, save and exit (Mark, 11 Nov 2026). */
  final GameFlow flow = new GameFlow(this);

  // ---------------------------------------------------------------- secure dice between the two clients (see Fair)
  /** This client's chain for this session: its secret, its published commitment and the links used so far. */
  String mySecret, myCommit; int myUsed;
  /** The opponent's commitment and the furthest link of it seen this session (later answers must go further down). */
  String peerCommit, peerMax;
  /** Actions waiting for the opponent's answer: request id -> action (with the value sent). */
  final Map<String, Action> rollPending = new HashMap<>();
  final Map<String, String> rollValue = new HashMap<>(), rollPin = new HashMap<>();
  /** Actions waiting for the opponent's commitment before they can be sent as requests. */
  final List<Action> awaitingCommit = new ArrayList<>();
  javax.swing.Timer rollTimer;
  static final int ROLL_WAIT_MS = 20000;

  void resetSecure() { mySecret = myCommit = peerCommit = peerMax = null; myUsed = 0; rollPending.clear(); rollValue.clear(); awaitingCommit.clear(); if (rollTimer != null) rollTimer.stop(); }
  /** Publish this client's commitment (made once per session) to the opponent. */
  void sendCommit() {
    if (mySide() == null || GameModule.getGameModule().getServer() == null) return;
    if (mySecret == null) { mySecret = Fair.secret(); myCommit = Fair.link(mySecret, 0); myUsed = 0; }
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("c" + (++requestSeq), "COMMIT", mySide().name(), myCommit));
  }
  /** Both players online with sides: rolls and draws are agreed between the two clients. */
  boolean securePlay() { return game != null && game.options().contains("SEEDED") && opponentPresent(); }
  /** Would this action roll dice or draw cards? (tried on a copy of the game; harnesses) */
  boolean needsRandom(Action a) {
    try { return game.trial(Action.decode(a.core())).lastStepRevealed(); }   // on a quick copy (Game.trial)
    catch (RuntimeException ex) { return false; }
  }
  /** Ask the opponent's client for its answer to an action that rolls or draws. */
  void requestRoll(Action a) {
    if (peerCommit == null) { waitsFor(a); awaitingCommit.add(a); sendCommit(); startRollTimer(); return; }
    String id = REQ + "-r" + (++requestSeq), value = Fair.nonce();
    waitsFor(a); rollPending.put(id, a); rollValue.put(id, value); rollPin.put(id, peerCommit);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "ROLL", mySide().name(), a.core() + "\u0001" + value + "\u0001" + peerCommit));
    // on the prompt line only (Corunna, Mark, 16 Nov 2026 [t6.2.217]: 30 such lines in the chat); a slow roll still says so in the chat
    if (panel != null) panel.note(waitWords()); else panelFlash(waitWords());
    startRollTimer();
  }
  void startRollTimer() {
    if (rollTimer == null) { rollTimer = new javax.swing.Timer(ROLL_WAIT_MS, e -> rollTimeout()); rollTimer.setRepeats(false); }
    rollTimer.restart();
  }
  /** No answer from the opponent's client: the player may roll here instead (marked unsecured). */
  void rollTimeout() {
    if (rollPending.isEmpty() && awaitingCommit.isEmpty()) return;
    List<Action> waiting = new ArrayList<>(rollPending.values()); waiting.addAll(awaitingCommit);
    int ok = JOptionPane.showConfirmDialog(holder, I18n.t(game.diceGame() != null ? "ui.module.secureNoAnswerService" : "ui.module.secureNoAnswer"), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION);
    if (ok != JOptionPane.YES_OPTION) { startRollTimer(); return; }
    rollPending.clear(); rollValue.clear(); awaitingCommit.clear();
    // the opponent's client isn't answering: the dice service instead, or an unsecured roll by agreement
    for (Action a : waiting) { Action x = Action.decode(a.core()); if (game.diceGame() != null) serviceRoll(x, null); else unsecuredByAgreement(x); }
  }
  /** The opponent's client asks for our answer: check it, make the seed, apply the action and send it to everyone. */
  void answerRoll(RequestCmd r) {
    String[] p = r.payload.split("\u0001");
    if (p.length != 3 || myCommit == null || !p[2].equals(myCommit)) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); sendCommit(); return; }
    Action x;
    try {
      x = Action.decode(p[0]);
      Decision d = game.decision();
      if (x.type != Action.Type.OVERRIDE && (d == null || d.side == null || !d.side.name().equals(r.from))) throw new IllegalArgumentException("not their decision");
      String link = Fair.link(mySecret, myUsed + 1);
      x.withSeed('P', Fair.seed(p[1], link, x.core()), p[1] + ":" + link + ":" + myCommit);
      game.applyRecorded(x);
      myUsed++;
    } catch (RuntimeException ex) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); return; }
    GameModule.getGameModule().sendAndLog(new ActionCmd(r.from, x.encode()));
    timesNow();
    sync.sent();
    AutoLog.actions(false);   // the opponent's action, secured here
    AutoLog.flushSoon();
    if (panel != null) panel.refresh();
  }
  /** A secured action arrived: if it answers one of ours, its link must be a fresh one of the opponent's chain. */
  void checkSecured(Action a) {
    if (a.provenance() != 'P' || a.proof() == null) return;
    String[] f = a.proof().split(":");
    if (f.length != 3) return;
    String core = a.core();
    String done = null; for (Map.Entry<String, Action> e : rollPending.entrySet()) if (e.getValue().core().equals(core)) done = e.getKey();
    if (done == null) return;   // not ours (an observer, or the opponent's own request answered by us)
    boolean ok = f[0].equals(rollValue.get(done)) && f[2].equals(peerCommit) && Fair.stepsTo(f[1], peerMax == null ? peerCommit : peerMax, Fair.CHAIN) > 0;
    rollPending.remove(done); rollValue.remove(done);
    if (ok) peerMax = f[1];
    else GameModule.getGameModule().warn(I18n.t("ui.module.secureFailed"));
    if (rollPending.isEmpty() && rollTimer != null) rollTimer.stop();
  }

  public static CCNUEModule getInstance() { return instance; }

  // ---------------------------------------------------------------- Buildable / Configurable

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }
  public static String getConfigureTypeName() { return "CCN Ultimate Edition rules engine"; }
  @Override public void removeFrom(Buildable parent) { }

  @Override public void addTo(Buildable parent) {
    // the module's name in the Mac Dock, not "java" (core DockName; Mark, 8 Dec 2026: "How about module just restart
    // itself with the fix?"): on stock Vassal the Player restarts once through a link named after the module
    if (ccue.vassal.DockName.restart(GameModule.getGameModule().getGameName(), DOCK_NAME_PREF)) return;
    instance = this;
    // Bernabotte may learn from game files sent for support (core v0.117.0; Mark, 26 Dec 2026): the notice says so
    ccue.ui.PrivacyNotice.learnFromGames();
    ccnue.ui.BoardCanvas.stepsWaiting = this::stepsWaiting;   // the board is busy while received steps wait their turn
    dropSideWizard();
    BugReports.install(); BugReports.installFeedback();   // + Feedback… in the tutorial and the scenario browser (core v0.41.0)   // errors in this module's code come to its own issue form first (VASSAL 3.8 bug handlers)
    ccue.vassal.HangWatch.start("CCN UE " + VERSION, AutoLog::base);   // a stuck event thread: every thread's stack written to the logs folder (exit hang, 13 Nov 2026)
    // language: reviewer overrides from <VASSAL conf dir>/ccnue/ccnue_<lang>.properties, then VASSAL's own language preference
    // language bundles live in the module archive (VASSAL's class loader does not serve them as resources)
    Text.setResourceLoader(name -> { try { return GameModule.getGameModule().getDataArchive().getInputStream(name); } catch (IOException e) { return null; } });
    java.util.function.Function<String, InputStream> cp = Scenario.loader;
    Scenario.loader = name -> { try { return GameModule.getGameModule().getDataArchive().getInputStream(name); } catch (IOException e) { return cp.apply(name); } };
    // the alpha build: its scenarios travel locked (<name>.enc), opened with the keys the service gave this player (core
    // AlphaContent; Mark, 19 Dec 2026: "Only the limited scenarios are there and they are encrypted")
    // and only from the module file: never the class path, which on a developer's machine holds every scenario open
    if (alpha()) { java.util.function.Function<String, InputStream> arch = name -> { try { return GameModule.getGameModule().getDataArchive().getInputStream(name); } catch (IOException e) { return null; } };
      Scenario.loader = alphaDays() != null ? alphaDays().wrap(arch) : ccue.vassal.AlphaContent.get().wrap(arch); }
    Text.setOverrides(CCNUEModule::textOverride); overridesSet = true;
    I18n.setLanguage(VASSAL.i18n.Resources.getLocale().getLanguage());
    migratePrefs(GameModule.getGameModule());   // before any setting is read (the look, the start-up page): a renamed module keeps them
    readStyle(GameModule.getGameModule());
    if (v5Look()) { ViewOptions.legacyNames = true; ccnue.ui.GamePanel.extras = false; ccnue.ui.ScenarioBrowser.fiveTwo = true; }
    if (PUBLIC) ViewOptions.lock(OFF_PUBLIC);
    if (alpha()) { ViewOptions.lock(java.util.EnumSet.of(ViewOptions.Opt.REACT_ONLY_HELD)); Game.alphaRules = true; ccue.ui.ReadableButton.setMasked(false); }   // (and its greyed buttons unmasked: core v0.210.0)   // the 12 Days alpha keeps its skip menu and pauses
    ViewOptions.fiveChoices = !alpha() && !v5Look();   // core "Pieces choices" (Mark, 31 Dec 2026): the new look of the full build
    ccnue.ui.GamePanel.v4Profile = STYLE == 0; ScenarioBrowser.defaultConfirmLight = STYLE == 0;
    // the tabs named and ordered by core (SettingsTabs, register settings.coreTabs; Napoleonics' keys were already core's)
    PREFS_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.SETUP, I18n::t); UI_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.DISPLAY, I18n::t);
    SYSTEM_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.SYSTEM, I18n::t);
    GameModule gm = GameModule.getGameModule();
    ccue.vassal.SettingsOrder.open(gm.getPrefs(), I18n::t);   // the four Settings tabs in core's order before any setting (v0.226.0)
    gm.addCommandEncoder(this);
    gm.getGameState().addGameComponent(this);
    // the art in art/ and the sounds in sounds/, never images/: Vassal slices every picture in images/ into tiles on a
    // new version's first opening, and nothing here draws from its tiles (core standards, "Art outside images/";
    // Mark, 25 Nov 2026). images/ keeps only the About picture and the module's icon; an older module's layout read too
    Art.setLoader(name -> {
      String first = name.matches("(?i).*\\.(wav|mp3|ogg)$") ? "sounds/" : "art/";
      for (String dir : new String[] { first, "images/" })
        try { return gm.getDataArchive().getInputStream(dir + name); } catch (IOException e) { }
      return null;
    });
    holder = new JPanel(new CardLayout());
    holder.setMinimumSize(new Dimension(300, 200));   // lets VASSAL's server controls split open beside the game
    // the blank page, also shown while the window is fitted at launch (heldCard): white, so the window growing goes unnoticed (Mark, 24 Dec 2026)
    JPanel empty = new JPanel(); empty.setBackground(Color.WHITE); holder.add(empty, "empty");
    // VASSAL's chat (server play, PBEM messages) where the player chose: below the game (a slim strip until playing online,
    // when it opens to a few lines), beside it, in its own window or folded to the typing line (core v0.46.0 ChatPlace;
    // Mark, 24 Nov 2026: "I think we need detach and/or placement options"; it replaces CCN's own chat window)
    JComponent chat = gm.getChatter();
    gm.getPlayerWindow().getControlPanel().add(ccue.vassal.ChatPlaceLink.install("ccnue", I18n.t("ui.prefs.tabUi"), I18n::t, holder), BorderLayout.CENTER);
    { // where the chat sits is listed in What I've changed and put back by Restore default settings (Mark, 26 Nov 2026: "Why is the chat window coming up separately")
      VASSAL.configure.Configurer chatPick = gm.getPrefs().getOption("ccnue.CHAT_PLACE");
      if (chatPick != null) restorable.add(new Object[] { chatPick, ccue.ui.ChatPlace.t("ui.chat.place.BELOW") });
    }
    startDiscord();   // the player's Discord status: "Playing Vassal · C&C Napoleonics · Ligny (1815)" (core v0.50.0)
    // the chat indexed with the game's position (t3.2.57) and saved beside the game's log (Mark, 11 Nov 2026)
    ChatLog.position = () -> game == null ? null : game.positionIndex();
    ChatLog.install(chat);
    AutoLog.names = () -> game == null ? null : new String[] { game.scenario.code, logPlayer(Side.TOP), logPlayer(Side.BOTTOM), gameKey(game) };
    // every window ends with the game's short id ("Chat · CCN B003 b0fa9e"), the main window names the battle (core
    // WindowNames/MainTitle v0.257.0; Mark approved the picture, 2 Jan 2027 14:44)
    SwingUtilities.invokeLater(() -> ccue.vassal.MainTitle.install(GameModule.getGameModule(), "CCN", GameModule.getGameModule() == null ? null : GameModule.getGameModule().getGameName(),
        () -> game == null ? null : (game.scenario.code + " " + gameKey(game)).trim(), () -> game == null ? null : game.scenario.name, I18n::t));
    { // Recently played (core RecentlyPlayed, v0.262.0): kept in the module's own preferences folder; a new list starts from
      // the games already in the player's game folder (off the event thread: a big folder takes a moment)
      ccue.ui.RecentlyPlayed rp = new ccue.ui.RecentlyPlayed(new File(VASSAL.Info.getConfDir(), "ccnue/recently-played.txt"));
      ScenarioBrowser.recent = rp;
      if (rp.isNew()) { Thread t = new Thread(() -> rp.seedFrom(AutoLog.base(), "CCN", CCNUEModule::knownCode), "CCN recently played"); t.setDaemon(true); t.start(); }
    }
    if (!GUEST && !alpha()) {   // tournament schedules (core ccue.tournament; Mark, 30 Dec 2026: "Keep them out of the alpha"): full builds only
      ccnue.ui.Tournaments.init(VERSION, new File(VASSAL.Info.getConfDir(), "ccnue/tournaments").toPath());
      Thread tf = new Thread(ccnue.ui.Tournaments::refresh, "CCN tournaments"); tf.setDaemon(true); tf.start();
      ccue.vassal.TournamentSignIn.wire(ccnue.ui.Tournaments.P, holder, I18n::t);   // who the player is: their Discord sign-in and C&C.net name
    }
    // Preferences (Mark, 5 Nov 2026): three tabs. Game Setup, what each new game starts with, in the order the scenario
    // chooser asks; Game Display; Game System, set once (the logs folder, portraits, restore the defaults). Sub-options
    // hang under their parent, indented with a branch mark and greyed out while the parent does not call for them.
    if (!v5Look()) uiTab = new ArrayList<>();   // the display tab in groups, laid out once all are made (flushUiTab)
    ViewOptions.logWindow = !alpha();   // core v0.225.0 battle log in a window of its own; 12 Days unchanged
    ViewOptions.panelResetNotes = !alpha();   // Reset and Battle notes in the commands panel (as Ancients); 12 Days unchanged
    ViewOptions.unitSummary = !alpha();   // core v0.224.0 Unit summary on hover (Mark, 1 Jan 2027); 12 Days keeps its choice
    if (ViewOptions.unitSummary) {   // one setting, on by default, a new name so no older choice is read; Shift always works
      final VASSAL.configure.BooleanConfigurer us = new VASSAL.configure.BooleanConfigurer("ccnue." + ccue.ui.UnitDetails.SUMMARY_PREF, I18n.t("ui.unitDetails.summary"), true);
      opt(gm, UI_TAB, us, Boolean.TRUE);
      if (us.getControls() instanceof javax.swing.JComponent) ((javax.swing.JComponent) us.getControls()).setToolTipText(I18n.t("ui.unitDetails.summaryTip"));
      Runnable apply = () -> { boolean on = !Boolean.FALSE.equals(us.getValue()); ccue.ui.UnitDetails.setSummary(on);
        ViewOptions.setQuiet(ViewOptions.Opt.TOOLTIPS, on); ViewOptions.setQuiet(ViewOptions.Opt.HOVER_MINIMAL, true); };
      apply.run(); prefsApply.add(apply); us.addPropertyChangeListener(e -> apply.run());
      ViewOptions.summarySaver = on -> { us.setValue(on); savePrefs(); };
      LessonWindow.hoverKeeper = m -> { us.setValue(!"NONE".equals(m)); savePrefs(); };
    } else { final String[] names = new String[3]; final VASSAL.configure.StringEnumConfigurer hc;
    { // Unit details (core UnitDetails; Mark, 31 Dec 2026, "Build as shown"): With Shift key (default), On hover, Off.
      // The same stored choice as the old Hover pieces (Mark, 4 Nov 2026: Full, Summary, None in place of two ticks):
      // With Shift key is the old Summary label plus the full details while Shift is held; On hover the old Full; Off None.
      String[] modes = ccue.ui.UnitDetails.MODES;   // SHIFT, HOVER, OFF: names[0] Summary + Shift, [1] Full, [2] None
      for (int i = 0; i < 3; i++) names[i] = I18n.t("ui.unitDetails." + modes[i]);
      String before = gm.getPrefs().getStoredValue("ccnue.HOVER_PIECES");   // the old choice, in the old words
      VASSAL.configure.StringConfigurer moved = new VASSAL.configure.StringConfigurer("ccnue." + ccue.ui.UnitDetails.MOVED, null, "");
      gm.getPrefs().addOption(null, moved);
      hc = new VASSAL.configure.StringEnumConfigurer("ccnue.HOVER_PIECES", I18n.t("ui.unitDetails.label"), names);
      opt(gm, UI_TAB, hc, names[0]);
      if (moved.getValueString() == null || moved.getValueString().isEmpty()) {   // once: from the old choice (None stays Off)
        String old = before == null ? null : before.equals(I18n.t("ui.prefs.hover.NONE")) || before.equals(names[2]) ? "NONE" : "FULL";
        if (before == null) {   // older still: the two ticks
          Object full = gm.getPrefs().getValue("ccnue.TOOLTIPS"), min = gm.getPrefs().getValue("ccnue.HOVER_MINIMAL");
          old = Boolean.FALSE.equals(full) && !Boolean.TRUE.equals(min) ? "NONE" : null;
        }
        hc.setValue(names[Arrays.asList(modes).indexOf(ccue.ui.UnitDetails.fromOld(old).name())]); moved.setValue("1"); savePrefs();
      } else if (hc.getValueString() == null || !Arrays.asList(names).contains(hc.getValueString())) hc.setValue(names[0]);   // another language's words
      Runnable apply = () -> { int i = Math.max(0, Arrays.asList(names).indexOf(hc.getValueString()));
        ccue.ui.UnitDetails.set(ccue.ui.UnitDetails.Mode.valueOf(modes[i]));
        ViewOptions.setQuiet(ViewOptions.Opt.TOOLTIPS, i != 2); ViewOptions.setQuiet(ViewOptions.Opt.HOVER_MINIMAL, i == 0); };
      apply.run(); prefsApply.add(apply); hc.addPropertyChangeListener(e -> apply.run());
      // a lesson's hover choice (LessonWindow, "keep: HOVER_PIECES"; Mark, 22 Dec 2026): kept for every game
      LessonWindow.hoverKeeper = m -> { int i = Arrays.asList("SUMMARY", "FULL", "NONE").indexOf(m); if (i >= 0) { hc.setValue(names[i]); savePrefs(); } };
    } }
    VASSAL.configure.StringEnumConfigurer piecesCfg = null; String[] piecesNames = null;
    final java.util.EnumMap<ViewOptions.Opt, VASSAL.configure.BooleanConfigurer> subCfgs = new java.util.EnumMap<>(ViewOptions.Opt.class);
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) {   // the display ticks (the game's own are placed below)
      if (o == ViewOptions.Opt.TOOLTIPS || o == ViewOptions.Opt.HOVER_MINIMAL || o == ViewOptions.Opt.AUTO_LOG || GAME_OPTS.contains(o) || o == ViewOptions.Opt.HISTORICAL_PORTRAITS || ViewOptions.MANUAL.contains(o)) continue;
      if (o == ViewOptions.Opt.LABELS || o == ViewOptions.Opt.V5) continue;   // with FIGURES: the Pieces choice
      if (o == ViewOptions.Opt.CARD_ZOOM) { cardZoomPref(gm); continue; }   // Enlarge cards on hover: a choice of three (core CardZoom)
      if (o == ViewOptions.Opt.CARD_HINTS) { cardHintPref(gm); continue; }   // the put-away hint: On hover / Always / Off (core CardLanding.Hint)
      if (ViewOptions.locked(o) && o != ViewOptions.Opt.FIGURES) continue;   // not in this build (CCN 5.2)
      // 5.2: drag and drop is always on, not a preference (a saved or default "off" re-applied at each game start turned
      // it off again: Mark, 20 Nov 2026, "pressing on a unit just moves the map")
      if (v5Look() && o == ViewOptions.Opt.DRAG_MOVE) continue;
      if (v5Look() && o == ViewOptions.Opt.TABLE_PACE) continue;   // 5.2: the Legacy dice are the board game's pace
      if (o == ViewOptions.Opt.FIGURES) {   // Pieces: Blocks, Figures or Labels (#323, Mark, 13 Nov 2026); a new key, set once from the old tick
        String[] modes = ViewOptions.pieceModes();
        String[] pn = new String[modes.length]; for (int i = 0; i < pn.length; i++) pn[i] = ViewOptions.pieceName(modes[i]);
        VASSAL.configure.StringEnumConfigurer pc = new VASSAL.configure.StringEnumConfigurer("ccnue.PIECES", I18n.t("ui.pieces"), pn);
        String first = v5Look() ? pn[Arrays.asList(modes).indexOf(STYLE == 0 ? "LABELS" : "V5")] : pn[0];   // the v4 and v5 styles: their counters (Mark, 18 Nov 2026)
        opt(gm, UI_TAB, pc, first);
        String carried = ViewOptions.carriedPiece(pc.getValueString());   // the earlier list's choice, carried over (core "Pieces choices")
        if (carried != null && Arrays.asList(modes).contains(carried)) pc.setValue(pn[Arrays.asList(modes).indexOf(carried)]);
        if (pc.getValueString() == null || !Arrays.asList(pn).contains(pc.getValueString())) pc.setValue(Boolean.TRUE.equals(gm.getPrefs().getValue("ccnue.FIGURES")) && Arrays.asList(modes).contains("FIGURES") ? pn[Arrays.asList(modes).indexOf("FIGURES")] : first);
        Runnable ap = () -> ViewOptions.setPieces(modes[Math.max(0, Arrays.asList(pn).indexOf(pc.getValueString()))]);
        ap.run(); prefsApply.add(ap); pc.addPropertyChangeListener(e -> ap.run());
        piecesCfg = pc; piecesNames = pn; piecesCfg52 = pc; pieceModes52 = modes;
        continue;
      }
      if (o == ViewOptions.Opt.FIGURE_BASES && piecesCfg != null) {   // under Pieces, for Figures (Mark, 10 Nov 2026)
        SubOption so = new SubOption("ccnue." + o.name(), I18n.t("ui.opt." + o.name())); so.setValue(o.def);
        opt(gm, UI_TAB, so, o.def);
        Runnable ap = () -> ViewOptions.setQuiet(o, Boolean.TRUE.equals(so.booleanValue()));
        ap.run(); prefsApply.add(ap); so.addPropertyChangeListener(e -> ap.run());
        final VASSAL.configure.StringEnumConfigurer fc = piecesCfg; final String figName = piecesNames[1];
        subOf(so, fc, () -> figName.equals(fc.getValueString()));
        continue;
      }
      if (o == ViewOptions.Opt.DICE_ON_BOARD) {   // "Dice animation: to the table / to the dice tray" (Mark, 10 Nov 2026)
        String[] dn = { I18n.t("ui.diceAnim.TRAY"), I18n.t("ui.diceAnim.TABLE") };
        // Mark, 11 Nov 2026: "Dice to table by default". A new key, so the new default reaches every player once (the
        // old key held the tray, the default until then, for anyone who had saved the preferences)
        VASSAL.configure.StringEnumConfigurer dc = new VASSAL.configure.StringEnumConfigurer("ccnue.DICE_ANIMATION_2", I18n.t("ui.diceAnim"), dn);
        dc.setValue(dn[1]); opt(gm, UI_TAB, dc, dn[1]);
        Runnable ap = () -> ViewOptions.setQuiet(o, dn[1].equals(dc.getValueString()));
        ap.run(); prefsApply.add(ap); dc.addPropertyChangeListener(e -> ap.run());
        final VASSAL.configure.BooleanConfigurer sw = subCfgs.get(ViewOptions.Opt.COMBAT_WINDOW);
        if (sw != null) subOf(dc, sw, () -> Boolean.TRUE.equals(sw.booleanValue()));   // where the dice go: only while they are shown
        continue;
      }
      if (ViewOptions.PARENT.containsKey(o) && subCfgs.get(ViewOptions.PARENT.get(o)) != null && o != ViewOptions.Opt.DICE_ON_BOARD) {
        // a sub-option (Mark, 14 Dec 2026: "sub options aren't clearly marked as such"): under its parent with the branch
        // mark, greyed while the parent is off
        boolean def = v5Look() ? ON_52.contains(o) || o.def && !OFF_PUBLIC.contains(o) : o.def;
        SubOption so = new SubOption("ccnue." + o.name(), I18n.t("ui.opt." + o.name())); so.setValue(def);
        opt(gm, UI_TAB, so, def);
        Runnable ap = () -> ViewOptions.setQuiet(o, Boolean.TRUE.equals(so.booleanValue()));
        ap.run(); prefsApply.add(ap); so.addPropertyChangeListener(e -> ap.run());
        final VASSAL.configure.BooleanConfigurer pc = subCfgs.get(ViewOptions.PARENT.get(o));
        subOf(so, pc, () -> Boolean.TRUE.equals(pc.booleanValue()));
        subCfgs.put(o, so);
        continue;
      }
      // Choices beside the unit: off by default from 11 Nov 2026 (Mark); a new key, so the new default reaches everyone once.
      // Battle close-up: on by default from 16 Nov 2026 (Mark), likewise under a new key; off by default from 16 Dec 2026
      // (Mark: switched on by hand only), on the same key, so a player's saved choice is kept.
      VASSAL.configure.BooleanConfigurer c = o == ViewOptions.Opt.CHOICE_BUBBLE ? boolOpt(gm, UI_TAB, o, null, "ccnue.CHOICE_BUBBLE_2")
          : o == ViewOptions.Opt.BATTLE_CLOSEUP ? boolOpt(gm, UI_TAB, o, null, "ccnue.BATTLE_CLOSEUP_2")
          // Leader names: off by default from 30 Dec 2026 (Mark: "Leader name labels in game are off by default, with an
          // option to have them on"); a new key, so the new default reaches everyone once
          : o == ViewOptions.Opt.LEADER_NAMES ? boolOpt(gm, UI_TAB, o, null, "ccnue.LEADER_NAMES_2")
          // Victory Banners along the board edge: on by default in the v4 and v5 styles (Mark, 23 Nov 2026: "banners along the
          // board edge for v4/v5 by default"); a new key there, so it reaches every v4 and v5 player once
          : o == ViewOptions.Opt.EDGE_BANNERS && v5Look() ? boolOpt(gm, UI_TAB, o, null, "ccnue.EDGE_BANNERS_V4V5") : boolOpt(gm, UI_TAB, o, null);
        if (o == ViewOptions.Opt.EDGE_BANNERS) edgeBannersCfg = c;
        if (o == ViewOptions.Opt.BATTLE_CLOSEUP) closeUpCfg = c;
        subCfgs.put(o, c);   // a parent of sub-options (ViewOptions.PARENT)
        if (o == ViewOptions.Opt.TABLE_PACE && subCfgs.get(ViewOptions.Opt.DICE_PREVIEW) != null) {   // the board game's pace hides
          // the counts, so their tick greys while it is on (Mark, 14 Dec 2026)
          final VASSAL.configure.BooleanConfigurer tp = c;
          subOf(subCfgs.get(ViewOptions.Opt.DICE_PREVIEW), tp, () -> !Boolean.TRUE.equals(tp.booleanValue()));
        }
    }
    // ---- The game's question is hard to miss (Mark, 22 Dec 2026; core PromptAttention): the prompt strip's gold edge while
    // the game waits for this screen's answer, strongly in the first games / always / never
    { final String[] ak = { "FIRST_GAMES", "ALWAYS", "NEVER" }; final String[] an = new String[3];
      for (int i = 0; i < 3; i++) an[i] = I18n.t("ui.attention." + ak[i]);
      VASSAL.configure.StringEnumConfigurer ac = new VASSAL.configure.StringEnumConfigurer("ccnue.PROMPT_ATTENTION", I18n.t("ui.attention.pref"), an);
      ac.setValue(an[0]); opt(gm, UI_TAB, ac, an[0]);
      Runnable ap = () -> ccue.ui.PromptAttention.setMode(ccue.ui.PromptAttention.Mode.valueOf(ak[Math.max(0, Arrays.asList(an).indexOf(ac.getValueString()))]));
      ap.run(); prefsApply.add(ap); ac.addPropertyChangeListener(e -> ap.run());
    }
    // ---- the answers' side in the question strip (Mark, 22 Dec 2026: "a left hand mode that reverses the order to put the
    // buttons from the left"): right by default; left puts the way on first at the left end
    { final String[] sk = { "RIGHT", "LEFT" }; final String[] sn = new String[2];
      for (int i = 0; i < 2; i++) sn[i] = I18n.t("ui.answers." + sk[i]);
      VASSAL.configure.StringEnumConfigurer sc = new VASSAL.configure.StringEnumConfigurer("ccnue.ANSWERS_SIDE", I18n.t("ui.answers.pref"), sn);
      sc.setValue(sn[0]); opt(gm, UI_TAB, sc, sn[0]);
      Runnable ap = () -> ccnue.ui.GamePanel.setAnswersLeft(Arrays.asList(sn).indexOf(sc.getValueString()) == 1);
      ap.run(); prefsApply.add(ap); sc.addPropertyChangeListener(e -> ap.run());
    }
    // ---- Graphics (Mark, 17 Dec 2026: "can we disable some options, like the more intensive graphics on computers that
    // don't have the horsepower"; "not just allow - actually turn off and grey out the option to switch it on"; he chose
    // "Measure the drawing speed"; core GraphicsPower): Automatic (light on a computer measured as slow) / Full / Light
    { final String[] gk = { "AUTO", "FULL", "LIGHT" }; final String[] gn = new String[3];
      for (int i = 0; i < 3; i++) gn[i] = I18n.t("ui.light." + gk[i]);
      VASSAL.configure.StringEnumConfigurer gc = new VASSAL.configure.StringEnumConfigurer("ccnue.GRAPHICS", I18n.t("ui.light.pref"), gn);
      gc.setValue(gn[0]); opt(gm, UI_TAB, gc, gn[0]);
      Runnable ap = () -> ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.valueOf(gk[Math.max(0, Arrays.asList(gn).indexOf(gc.getValueString()))]));
      ap.run(); prefsApply.add(ap); gc.addPropertyChangeListener(e -> ap.run());
      graphicsCfg = gc; final VASSAL.configure.StringEnumConfigurer pcf = piecesCfg; final String[] pnf = piecesNames;
      // hidden: the real frames found this computer too slow in an earlier session (cleared by choosing Full)
      final VASSAL.configure.BooleanConfigurer slow = new VASSAL.configure.BooleanConfigurer("ccnue.GRAPHICS_SLOW_2", "", false);   // _2: verdicts of 0.1.396, made at the screen's pixel count and from whole-board redraws, are dropped (Mark, 18 Dec 2026)
      gm.getPrefs().addOption(null, slow);
      ccue.ui.GraphicsPower.restore(Boolean.TRUE.equals(slow.booleanValue()));
      ccue.ui.GraphicsPower.setSaver(v -> SwingUtilities.invokeLater(() -> { slow.setValue(v); savePrefs(); }));
      gc.addPropertyChangeListener(e -> { if (gn[1].equals(gc.getValueString()) && Boolean.TRUE.equals(slow.booleanValue())) slow.setValue(false); });
      ccue.ui.GraphicsPower.addListener(() -> SwingUtilities.invokeLater(() -> {
        LOG.info("CCNue: " + ccue.ui.GraphicsPower.summary());
        ViewOptions.lightChanged(); lightPrefs(subCfgs, pcf, pnf);
        if (ccue.ui.GraphicsPower.light() && panel != null) panel.note(I18n.t("ui.light.now"));
      }));
      lightPrefs(subCfgs, pcf, pnf);
    }
    // no saver: nothing in a game writes back to the preferences (Mark, 5 Nov 2026)
    // ---- Manual (#282 stage 3, Mark 13 Nov 2026: "manual options should be on a separate Settings tab"); correction mode
    // is chosen in the game only
    { String manualTab = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.MANUAL, I18n::t);
      for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.CLICK_O_MATIC, ViewOptions.Opt.MANUAL_HINTS, ViewOptions.Opt.MANUAL_HOVER }) boolOpt(gm, manualTab, o, null); }
    // ---- Game Setup
    boolOpt(gm, PREFS_TAB, ViewOptions.Opt.QUICK_START, null);
    if (v5Look()) {   // v5.1's look, dice (Mark, 22 Nov 2026): each player's own choice, the v4/v5 ribbon by default
      String[] dm = { I18n.t("ui.prefs.diceLegacy"), I18n.t("ui.prefs.diceModerated") };
      VASSAL.configure.StringEnumConfigurer dmc = new VASSAL.configure.StringEnumConfigurer("ccnue.DICE_MODE_52", I18n.t("ui.prefs.diceMode"), dm);
      String dd = dm[STYLE == 0 ? 0 : 1];
      dmc.setValue(dd); opt(gm, UI_TAB, dmc, dd);
      Runnable ap = () -> { ccnue.ui.GamePanel.moderated = dm[1].equals(dmc.getValueString()); V5Toolbar.diceMode(); if (panel != null) SwingUtilities.invokeLater(() -> panel.refresh()); };
      ap.run(); prefsApply.add(ap); dmc.addPropertyChangeListener(e -> ap.run());
      diceModeCfg = dmc;
      // hand windows (Mark, 23 Nov 2026): v4's, one per side with its painting and toolbar, or v5.1's one hand window.
      // In the v4 and v5 styles the style's own hand windows, with no other choice shown (Mark, 29 Nov 2026: "for v4/5 mode
      // do not show the other possible hand options")
      ccnue.ui.GamePanel.v4Hands = STYLE == 0;
    }
    { // the No Battle sign (Mark, 23 Nov 2026): the module's crossed sabres, or v5's blue disc (the v4 and v5 styles' own);
      // stored as a code, so a change of language keeps it
      String[] nb = { I18n.t("ui.nobattle.sabres"), I18n.t("ui.nobattle.blue") };
      VASSAL.configure.StringEnumConfigurer nbc = new VASSAL.configure.StringEnumConfigurer("ccnue.NO_BATTLE_SIGN_LABEL", I18n.t("ui.nobattle.pref"), nb);
      VASSAL.configure.StringConfigurer nbCode = new VASSAL.configure.StringConfigurer("ccnue.NO_BATTLE_SIGN", null, "");
      gm.getPrefs().addOption(null, nbCode);
      String stored = nbCode.getValueString();
      int ni = "SABRES".equals(stored) ? 0 : "BLUE".equals(stored) ? 1 : STYLE < 2 ? 1 : 0;
      nbc.setValue(nb[ni]); opt(gm, UI_TAB, nbc, nb[STYLE < 2 ? 1 : 0]); nbc.setValue(nb[ni]);
      Runnable nap = () -> { int k = Arrays.asList(nb).indexOf(nbc.getValueString()); if (k < 0) return;
        nbCode.setValue(k == 0 ? "SABRES" : "BLUE"); ccnue.ui.BoardCanvas.sabreNoBattle = k == 0; if (panel != null) SwingUtilities.invokeLater(() -> panel.repaint()); };
      nap.run(); prefsApply.add(nap); nbc.addPropertyChangeListener(e -> nap.run());
      noBattleCfg = nbc;
    }
    { // the player's style (audit fix 1, Mark 23 Nov 2026): came from v4, from v5, or the new look. Chosen when the module is
      // first opened (readStyle); changed here, it sets its bundle (counters, dice) now and the look at the next opening
      String[] pf = { I18n.t("ui.style.v4"), I18n.t("ui.style.v5"), I18n.t("ui.style.new") };
      VASSAL.configure.StringEnumConfigurer pfc = new VASSAL.configure.StringEnumConfigurer("ccnue.STYLE", I18n.t("ui.style.label"), pf);
      pfc.setValue(pf[STYLE]); opt(gm, UI_TAB, pfc, null);
      pfc.setValue(pf[STYLE]);   // the stored style is the one in force (its label is in the language of the day)
      profileCfg = pfc;
      pfc.addPropertyChangeListener(e -> {
        int i = Arrays.asList(pf).indexOf(pfc.getValueString());
        if (profileQuiet || i < 0 || styleCode == null || STYLE_CODES[i].equals(styleCode.getValueString())) return;
        int was = Arrays.asList(STYLE_CODES).indexOf(styleCode.getValueString());
        styleCode.setValue(STYLE_CODES[i]); applyProfile(i);
        ccnue.ui.GamePanel.v4Profile = i == 0; ScenarioBrowser.defaultConfirmLight = i == 0;
        if ((was < 2) != (i < 2)) SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(gm.getPlayerWindow(), I18n.t("ui.style.restart"), I18n.t("ui.style.title"), JOptionPane.INFORMATION_MESSAGE));
      });
      // the override hint on the prompt strip, the first three refusals (fix 7)
      VASSAL.configure.IntConfigurer hl = new VASSAL.configure.IntConfigurer("ccnue.V4_HINTS_LEFT", "", 3);
      gm.getPrefs().addOption(null, hl);
      try { ccnue.ui.GamePanel.v4HintsLeft = Integer.parseInt(String.valueOf(hl.getValue())); } catch (RuntimeException e) { ccnue.ui.GamePanel.v4HintsLeft = 3; }
      ccnue.ui.GamePanel.v4HintsSaver = n -> hl.setValue(n);
    }
    if (styleJustAsked) { applyProfile(STYLE); if (STYLE == 0) v4Welcome = true; }   // the first opening: the style's bundle; a v4 player's aid at the first game (fix 7)
    {   // the scenario tours (both builds: Mark, 23 Nov 2026, "tutorial and tours back in"; offered in the new look, v5's has the Scenario Notes)
      Tours.register(gm);
      restorable.add(new Object[] { Tours.mode(), Tours.defaultLabel() });
    }
    soloWatch.start(); aiTimer.start(); seatWatch.start();   // a solo player moves aside when sides are taken before the start
    { // the deck, the GMT rules with the base deck under it, and the card faces the scenario chooser starts with
      String[] decks = { I18n.t("ui.browser.deck.base"), I18n.t("ui.browser.deck.gmt90"), I18n.t("ui.browser.deck.gmt75") };
      String[] faces = { I18n.t("ui.browser.faces.updated"), I18n.t("ui.browser.faces.classic") };
      VASSAL.configure.StringEnumConfigurer dd = new VASSAL.configure.StringEnumConfigurer("ccnue.DEFAULT_DECK", I18n.t("ui.prefs.defaultDeck"), decks);
      // Classic faces by default for everyone (Mark, 21 Dec 2026: "classic should be the default for the overall UE module,
      // at least until an official announcement"): a new key, so a player who kept the old default (Updated Design) starts
      // on Classic too; ccnue.DEFAULT_FACES is no longer read
      VASSAL.configure.StringEnumConfigurer df = new VASSAL.configure.StringEnumConfigurer("ccnue.CARD_FACES", I18n.t("ui.prefs.defaultFaces"), faces);
      VASSAL.configure.BooleanConfigurer gr = new SubOption("ccnue.DEFAULT_GMT_RULES", I18n.t("ui.prefs.gmtRulesBase"));
      dd.setValue(decks[0]); df.setValue(faces[1]);
      opt(gm, PREFS_TAB, dd, decks[0]); opt(gm, PREFS_TAB, gr, Boolean.FALSE); opt(gm, PREFS_TAB, df, faces[1]);
      subOf(gr, dd, () -> decks[0].equals(dd.getValueString()));   // the GMT decks always play the GMT rules
      Runnable apply = () -> { ScenarioBrowser.defaultDeck = Math.max(0, Arrays.asList(decks).indexOf(dd.getValueString())); { int fi = Arrays.asList(faces).indexOf(df.getValueString()); ScenarioBrowser.defaultFaces = fi < 0 ? 1 : fi; }
        ScenarioBrowser.defaultGmtRules = Boolean.TRUE.equals(gr.booleanValue()); };
      apply.run(); prefsApply.add(apply);
    }
    { // Players (Mark, 12 Nov 2026: "I can set 'Standard' and suboption Bot ... and then this will be my default PLAYERS
      // settings"): the side the chooser opens on (Random draws it at the start), the solo play (Standard or Power of Three;
      // the CDG Solo System when CCN has it) and, with a side taken, the computer opponent
      String[] sides = { ScenarioBrowser.SOLO, ScenarioBrowser.FRENCH, ScenarioBrowser.ALLIES, ScenarioBrowser.RANDOM };
      String[] sideLabels = new String[sides.length]; for (int i = 0; i < sides.length; i++) sideLabels[i] = ScenarioBrowser.sideText(sides[i]);
      String[] modes = { I18n.t("ui.prefs.soloMode.STANDARD"), I18n.t("ui.prefs.soloMode.PO3"), I18n.t("ui.prefs.soloMode.CDG") };
      String[] opps = { I18n.t("ui.browser.opponent.HUMAN"), I18n.t("ui.browser.opponent.BERNABOT") };   // one Bernabot (Mark, 11 Dec 2026)
      VASSAL.configure.StringEnumConfigurer ds = new VASSAL.configure.StringEnumConfigurer("ccnue.DEFAULT_SIDE", I18n.t("ui.prefs.defaultSide"), sideLabels);
      VASSAL.configure.StringEnumConfigurer sm = new VASSAL.configure.StringEnumConfigurer("ccnue.DEFAULT_SOLO_MODE", I18n.t("ui.prefs.soloMode"), modes);
      VASSAL.configure.StringEnumConfigurer dop = new VASSAL.configure.StringEnumConfigurer("ccnue.DEFAULT_OPPONENT", I18n.t("ui.prefs.defaultOpponent"), opps);
      // where a game against a person opens (Mark, 14 Nov 2026: "by default, online"); solo and computer games are played here
      String[] wheres = { ScenarioBrowser.ONLINE, ScenarioBrowser.HERE, ScenarioBrowser.EMAIL };
      String[] whereLabels = { I18n.t("ui.where.ONLINE"), I18n.t("ui.where.PASS"), I18n.t("ui.where.EMAIL") };
      VASSAL.configure.StringEnumConfigurer dw = new VASSAL.configure.StringEnumConfigurer("ccnue.DEFAULT_WHERE", I18n.t("ui.prefs.defaultWhere"), whereLabels);
      ds.setValue(sideLabels[0]); sm.setValue(modes[0]); dop.setValue(opps[0]); dw.setValue(whereLabels[0]);
      ScenarioBrowser.computerOpponent = !PUBLIC;   // the public build has no computer opponent (Mark, 23 Nov 2026)
      opt(gm, PREFS_TAB, ds, sideLabels[0]); opt(gm, PREFS_TAB, sm, modes[0]); if (ScenarioBrowser.computerOpponent) opt(gm, PREFS_TAB, dop, opps[0]); opt(gm, PREFS_TAB, dw, whereLabels[0]);
      if (ScenarioBrowser.computerOpponent) subOf(dop, ds, () -> !sideLabels[0].equals(ds.getValueString()));   // a computer opponent plays the other side
      if (ScenarioBrowser.computerOpponent) {   // BernaBot's deeper search (Mark, 11 and 17 Dec 2026)
        VASSAL.configure.BooleanConfigurer deep = new VASSAL.configure.BooleanConfigurer("ccnue.BOT_DEEPER", I18n.t("ui.prefs.botDeeper"), true);
        // On by default (8 trees beat 3, 53.6% of 1,446 paired games; Mark, 17 Dec 2026); a computer with 4 cores or fewer
        // cannot run more than the standard 3 searches, so there it is off and greyed (Mark, 17 Dec 2026).
        boolean roomy = AiRecord.treesFor(Runtime.getRuntime().availableProcessors()) > AiRecord.TREES;
        opt(gm, PREFS_TAB, deep, Boolean.TRUE); if (!roomy) deep.setValue(Boolean.FALSE);
        subOf(deep, dop, () -> roomy && !opps[0].equals(dop.getValueString()));
        Runnable ap = () -> botDeeper = roomy && Boolean.TRUE.equals(deep.booleanValue()); ap.run(); prefsApply.add(ap);
      }
      java.util.function.BooleanSupplier person = () -> !sideLabels[0].equals(ds.getValueString()) && (!ScenarioBrowser.computerOpponent || opps[0].equals(dop.getValueString()));
      subOf(dw, ds, person); subOf(dw, dop, person);   // a person: either may change it
      subOf(sm, ds, () -> sideLabels[0].equals(ds.getValueString()));   // solo play: both sides
      Runnable apply = () -> {
        int i = Arrays.asList(sideLabels).indexOf(ds.getValueString()); ScenarioBrowser.defaultSide = sides[Math.max(0, i)];
        ScenarioBrowser.defaultOpponent = i <= 0 || !ScenarioBrowser.computerOpponent ? 0 : opponentIndex(opps, dop.getValueString());
        ScenarioBrowser.defaultSoloMode = Math.max(0, Arrays.asList(modes).indexOf(sm.getValueString()));
        ScenarioBrowser.defaultWhere = wheres[Math.max(0, Arrays.asList(whereLabels).indexOf(dw.getValueString()))];
      };
      apply.run(); prefsApply.add(apply);
    }
    { // the rest of what a new game starts with in the scenario chooser (Mark, 5 Nov 2026): changed there for that game only
      VASSAL.configure.BooleanConfigurer cm = new VASSAL.configure.BooleanConfigurer("ccnue.DEFAULT_COMMUNITY", I18n.t("ui.browser.fanToo"), true);
      VASSAL.configure.BooleanConfigurer co = new VASSAL.configure.BooleanConfigurer("ccnue.DEFAULT_COMPETITIVE", I18n.t("ui.browser.competitive"), false);
      VASSAL.configure.BooleanConfigurer tm = new SubOption("ccnue.DEFAULT_TOUCH_MOVE", I18n.t("ui.browser.touchMove"));
      opt(gm, PREFS_TAB, cm, Boolean.TRUE); opt(gm, PREFS_TAB, co, Boolean.FALSE); opt(gm, PREFS_TAB, tm, Boolean.FALSE);
      subOf(tm, co, () -> Boolean.TRUE.equals(co.booleanValue()));
      // EPIC and Grand Battles each with their own edition (2nd by default); under the 2nd, the 1st edition's squares
      String[] eds = { I18n.t("ui.browser.ed2"), I18n.t("ui.browser.ed1") };
      VASSAL.configure.StringEnumConfigurer ee = new VASSAL.configure.StringEnumConfigurer("ccnue.DEFAULT_EDITION", I18n.t("ui.prefs.editionEpic"), eds);
      VASSAL.configure.BooleanConfigurer es = new SubOption("ccnue.DEFAULT_SQUARES_EPIC", I18n.t("ui.prefs.squares1"));
      String oldEd = gm.getPrefs().getStoredValue("ccnue.DEFAULT_EDITION");   // the one edition before: both formats start from it
      VASSAL.configure.StringEnumConfigurer ge = new VASSAL.configure.StringEnumConfigurer("ccnue.DEFAULT_EDITION_GB", I18n.t("ui.prefs.editionGrand"), eds);
      VASSAL.configure.BooleanConfigurer gs = new SubOption("ccnue.DEFAULT_SQUARES_GB", I18n.t("ui.prefs.squares1"));
      ee.setValue(eds[0]); ge.setValue(oldEd != null && Arrays.asList(eds).contains(oldEd) ? oldEd : eds[0]);
      opt(gm, PREFS_TAB, ee, eds[0]); opt(gm, PREFS_TAB, es, Boolean.FALSE); opt(gm, PREFS_TAB, ge, eds[0]); opt(gm, PREFS_TAB, gs, Boolean.FALSE);
      subOf(es, ee, () -> eds[0].equals(ee.getValueString())); subOf(gs, ge, () -> eds[0].equals(ge.getValueString()));
      VASSAL.configure.BooleanConfigurer hi = new VASSAL.configure.BooleanConfigurer("ccnue.DEFAULT_HISTORICAL", I18n.t("ui.prefs.historical"), false);
      opt(gm, PREFS_TAB, hi, Boolean.FALSE);
      Runnable apply = () -> {
        ScenarioBrowser.defaultCompetitive = Boolean.TRUE.equals(co.booleanValue());
        ScenarioBrowser.defaultTouchMove = Boolean.TRUE.equals(tm.booleanValue()); ScenarioBrowser.defaultHistorical = Boolean.TRUE.equals(hi.booleanValue());
        ScenarioBrowser.defaultCommunity = !Boolean.FALSE.equals(cm.booleanValue());
        ScenarioBrowser.defaultEditionEpic = Math.max(0, Arrays.asList(eds).indexOf(ee.getValueString()));
        ScenarioBrowser.defaultEditionGrand = Math.max(0, Arrays.asList(eds).indexOf(ge.getValueString()));
        ScenarioBrowser.defaultSquaresEpic = Boolean.TRUE.equals(es.booleanValue()); ScenarioBrowser.defaultSquaresGrand = Boolean.TRUE.equals(gs.booleanValue());
      };
      apply.run(); prefsApply.add(apply);
    }
    { // Scenario view (Mark, 10 Nov 2026): the chooser's preview painted (VASSAL), as GMT's setup sheet (GMT) or as the
      // game pieces to set out; and Terrain only. Mark, 11 Nov 2026: "by default, GMT, but can be switched to vassal as
      // a default in preferences". The chooser opens on this default; its switch changes the view for this VASSAL
      // session only, as the Community tick does, and never the default. The stored values stay "VASSAL", "GMT" and
      // the Game pieces name, so a player's earlier choice is kept
      String[] views = { "Vassal", "GMT", I18n.t("ui.browser.view.pieces") };   // the chooser's order (its indices); "Vassal" shown as written (core standard; the stored "VASSAL" of earlier modules is read as it)
      String[] shown = { views[1], views[0], views[2] };                        // the preference's: GMT first
      VASSAL.configure.StringEnumConfigurer sv = new VASSAL.configure.StringEnumConfigurer("ccnue.SCENARIO_VIEW", I18n.t("ui.prefs.scenarioView"), shown);
      sv.setValue(views[1]); opt(gm, UI_TAB, sv, views[1]);
      VASSAL.configure.BooleanConfigurer to = new VASSAL.configure.BooleanConfigurer("ccnue.SCENARIO_TERRAIN_ONLY", I18n.t("ui.browser.terrainOnly"), false);
      opt(gm, UI_TAB, to, Boolean.FALSE);
      Runnable apply = () -> {
        if ("VASSAL".equals(sv.getValueString())) sv.setValue(views[0]);
        int i = Arrays.asList(views).indexOf(sv.getValueString());
        ScenarioBrowser.setDefaultView(i < 0 ? 1 : i); ScenarioBrowser.terrainOnly = Boolean.TRUE.equals(to.booleanValue());
      };
      apply.run(); prefsApply.add(apply);
      ScenarioBrowser.onTerrainOnly = t -> to.setValue(t);
    }
    boolOpt(gm, PREFS_TAB, ViewOptions.Opt.SOLO_SHOW_HANDS, null);
    boolOpt(gm, PREFS_TAB, ViewOptions.Opt.PASS_AND_PLAY, null);   // pass and play (core HandOver, Mark 6 Dec 2026)
    boolOpt(gm, PREFS_TAB, ViewOptions.Opt.SOLO_AUTO_DISCARD, null);   // on by default (Mark, 11 Nov 2026)
    boolOpt(gm, PREFS_TAB, ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE, null);
    if (!ViewOptions.locked(ViewOptions.Opt.AI_WHY)) boolOpt(gm, PREFS_TAB, ViewOptions.Opt.AI_WHY, null);
    boolOpt(gm, PREFS_TAB, ViewOptions.Opt.TEST_REPORTS, null);   // the alpha's test reports (Mark, 15 Nov 2026)
    // a Match's tie-breaks, each switchable, in the module's order (Mark, 11 Nov 2026), together under a heading (Mark,
    // 19 Dec 2026: "consolidate the tie breaks features"), the Guard's choice under the Leaders' (marked, greyed while off)
    if (!v5Look()) gm.getPrefs().addOption(PREFS_TAB, new ChangedSettings.Heading(I18n.t("ui.match.tieMenu")));
    { VASSAL.configure.BooleanConfigurer leadersCfg = null;
      for (ViewOptions.Opt o : ViewOptions.MATCH_TIES) {
        if (o == ViewOptions.Opt.MATCH_BY_GUARD && leadersCfg != null) {
          SubOption so = new SubOption("ccnue." + o.name(), I18n.t("ui.opt." + o.name())); so.setValue(o.def);
          opt(gm, PREFS_TAB, so, o.def);
          Runnable ap = () -> ViewOptions.setQuiet(o, Boolean.TRUE.equals(so.booleanValue()));
          ap.run(); prefsApply.add(ap); so.addPropertyChangeListener(e -> ap.run());
          final VASSAL.configure.BooleanConfigurer pc = leadersCfg;
          subOf(so, pc, () -> Boolean.TRUE.equals(pc.booleanValue()));
          continue;
        }
        VASSAL.configure.BooleanConfigurer c = boolOpt(gm, PREFS_TAB, o, o.text());
        if (o == ViewOptions.Opt.MATCH_BY_LEADERS) leadersCfg = c;
      }
    }
    { // the computer opponent's pace (Mark, 6 Nov 2026, 0.1.75: "Bot moves too quickly"): the pause after each of its steps,
      // twice as long after dice or a card so they can be read, and the same pause before it answers the player
      String[] paces = { I18n.t("ui.prefs.aiPace.slow"), I18n.t("ui.prefs.aiPace.normal"), I18n.t("ui.prefs.aiPace.fast") };
      VASSAL.configure.StringEnumConfigurer pc = new VASSAL.configure.StringEnumConfigurer("ccnue.AI_PACE", I18n.t("ui.prefs.aiPace"), paces);
      pc.setValue(paces[1]); if (ScenarioBrowser.computerOpponent) opt(gm, PREFS_TAB, pc, paces[1]);
      aiPacePref = pc; aiPaces = paces;
      Runnable ap = () -> { int i = Arrays.asList(paces).indexOf(pc.getValueString()); aiPaceMs = AI_PACE_MS[i < 0 ? 1 : i]; };
      ap.run(); pc.addPropertyChangeListener(e -> ap.run()); prefsApply.add(ap);
    }
    // ---- Game System
    { // where the game logs go: every game is logged (Mark, 5 Nov 2026). The folder is made when the first log is written,
      // not before; a folder that cannot be written falls back to the default, with a message
      FolderOption lf = new FolderOption("ccnue.LOG_FOLDER", I18n.t("ui.prefs.logFolder"), AutoLog.defaultBase().getPath());
      opt(gm, SYSTEM_TAB, lf, AutoLog.defaultBase().getPath());
      Runnable apply = () -> {
        String v = lf.getValueString();
        if (AutoLog.oldDefault(v)) { AutoLog.chosen = null; lf.setValue(AutoLog.defaultBase().getPath()); return; }   // the old default (Documents/CCNUE Logs) is not a choice: the new default (Mark, 24 Nov 2026)
        AutoLog.chosen = v == null || v.trim().isEmpty() ? null : new File(v.trim());
      };
      apply.run(); lf.addPropertyChangeListener(e -> apply.run()); prefsApply.add(apply);
    }
    { // the CCN v5 module for the "_v5" logs (cc-ue-core docs/legacy-logs.md): its set-ups are read from the player's own
      // copy (281 MB, not shipped with UE); empty: the newest CCN v5 module in VASSAL's module library
      FolderOption vm = new FolderOption("ccnue.V5_MODULE", I18n.t("ui.prefs.v5Module"), "", true);
      opt(gm, SYSTEM_TAB, vm, "");
      Runnable apply = () -> { String v = vm.getValueString(); AutoLog.v5Chosen = v == null || v.trim().isEmpty() ? null : new File(v.trim()); };
      apply.run(); vm.addPropertyChangeListener(e -> apply.run()); prefsApply.add(apply);
    }
    { // the CCN v4 and Epic v4 modules for the "_v4" logs (Mark, 30 Nov 2026); empty: the newest in VASSAL's module library
      FolderOption v4 = new FolderOption("ccnue.V4_MODULE", I18n.t("ui.prefs.v4Module"), "", true);
      opt(gm, SYSTEM_TAB, v4, "");
      FolderOption e4 = new FolderOption("ccnue.EPIC4_MODULE", I18n.t("ui.prefs.epic4Module"), "", true);
      opt(gm, SYSTEM_TAB, e4, "");
      Runnable apply = () -> {
        String a = v4.getValueString(), b = e4.getValueString();
        AutoLog.v4Chosen = a == null || a.trim().isEmpty() ? null : new File(a.trim());
        AutoLog.epic4Chosen = b == null || b.trim().isEmpty() ? null : new File(b.trim());
      };
      apply.run(); v4.addPropertyChangeListener(e -> apply.run()); e4.addPropertyChangeListener(e -> apply.run()); prefsApply.add(apply);
    }
    { // the wash under figures, for tuning (Mark, 10 Nov 2026): four numbers 0–255
      VASSAL.configure.StringConfigurer fw = new VASSAL.configure.StringConfigurer("ccnue.FIGURE_WASH", I18n.t("ui.prefs.figureWash"), "176, 114, 70, 120");
      opt(gm, SYSTEM_TAB, fw, "176, 114, 70, 120");
      Runnable apply = () -> { ccnue.ui.BoardCanvas.setFigureWash(fw.getValueString()); for (java.awt.Window w : java.awt.Window.getWindows()) w.repaint(); };
      apply.run(); fw.addPropertyChangeListener(e -> apply.run()); prefsApply.add(apply);
    }
    boolOpt(gm, SYSTEM_TAB, ViewOptions.Opt.HISTORICAL_PORTRAITS, null);
    { // the intro screen at start-up (Mark, 12 Nov 2026): its "Don't display again" clears it; ticked again here
      // the Start Screen opens at start-up by default; untick it and the module opens at the scenario browser (core
      // standard; Mark, 2 Dec 2026: "just make sure users get either the start screen (unless deselected) OR the scenario
      // browser, not nothing"; the player's own choice is kept: no reset)
      showIntroPref = new VASSAL.configure.BooleanConfigurer("ccnue.SHOW_INTRO", I18n.t("ui.intro.prefShow"), Boolean.TRUE);
      opt(gm, SYSTEM_TAB, showIntroPref, Boolean.TRUE);
      introSeenPref = new VASSAL.configure.StringConfigurer("ccnue.INTRO_SEEN", "", "");   // the last version shown (hidden): a new one shows it once
      gm.getPrefs().addOption(null, introSeenPref);
      lessonsDonePref = new VASSAL.configure.StringConfigurer("ccnue.LESSONS_DONE", "", "");   // the lessons finished (hidden)
      gm.getPrefs().addOption(null, lessonsDonePref);
      // the First battle path (FirstBattle; Mark, 13 Dec 2026): a battle against Bernabot finished, its hints wanted,
      // Start here no longer wanted (all hidden)
      firstDonePref = new VASSAL.configure.BooleanConfigurer("ccnue.FIRST_BATTLE_DONE", "", Boolean.FALSE);
      gm.getPrefs().addOption(null, firstDonePref);
      firstHintsPref = new VASSAL.configure.BooleanConfigurer("ccnue.FIRST_BATTLE_HINTS", "", Boolean.TRUE);
      gm.getPrefs().addOption(null, firstHintsPref);
      firstNeverPref = new VASSAL.configure.BooleanConfigurer("ccnue.FIRST_BATTLE_HIDE", "", Boolean.FALSE);
      gm.getPrefs().addOption(null, firstNeverPref);
      // Start here only for a new player (Mark, 15 Dec 2026, option A): "new" when the module first opened on this
      // computer with this version or later, "old" for a player who had it before; and whether it has opened by itself
      firstNewPref = new VASSAL.configure.StringConfigurer("ccnue.FIRST_BATTLE_NEW", "", "");
      gm.getPrefs().addOption(null, firstNewPref);
      firstOpenedPref = new VASSAL.configure.BooleanConfigurer("ccnue.FIRST_BATTLE_OPENED", "", Boolean.FALSE);
      gm.getPrefs().addOption(null, firstOpenedPref);
    }
    if (ccue.vassal.DockName.offered()) { // the module's name in the Mac Dock (core DockName): from the next opening
      opt(gm, SYSTEM_TAB, new VASSAL.configure.BooleanConfigurer(DOCK_NAME_PREF, I18n.t("ui.prefs.dockName"), Boolean.TRUE), Boolean.TRUE);
    }
    if (updatesPublished()) { // a check for a new version at start-up (core ModuleUpdate; Mark, 26 Nov 2026: on by default)
      updateCheckPref = new VASSAL.configure.BooleanConfigurer("ccnue.UPDATE_CHECK", st("update.checkPref"), Boolean.TRUE);
      opt(gm, SYSTEM_TAB, updateCheckPref, Boolean.TRUE);
    }
    // the Quick setup (core v0.40.0, Mark 22 Nov 2026): its answers (hidden) and the player's names on this tab
    quickSetup = ccue.vassal.QuickSetupLink.install("ccnue", SYSTEM_TAB, CCNUEModule::setupText);
    // not answered yet: look for a classic CCN module in the background, for the Quick setup's Experience answer (Mark, 19 Dec 2026)
    if (quickSetup != null && !quickSetup.answered() && !guest() && !java.awt.GraphicsEnvironment.isHeadless()) EarlierModules.start();
    // a player who set the module up before the boxes question (a registered tester) is never locked out of a battle
    // (Mark, 24 Dec 2026: "We do not want to punish people who do answer"; the coordinator's reading, Mark's thumbs up)
    // decided once, on the first start of a build with the question: Quick setup answered before it = set up before
    boxesExemptPref = new VASSAL.configure.BooleanConfigurer("ccnue.BOXES_EXEMPT", "", Boolean.FALSE);
    gm.getPrefs().addOption(null, boxesExemptPref);
    VASSAL.configure.BooleanConfigurer boxesSeen = new VASSAL.configure.BooleanConfigurer("ccnue.BOXES_SEEN", "", Boolean.FALSE);
    gm.getPrefs().addOption(null, boxesSeen);
    // a test copy (version "...-test"; Mark, 24 Dec 2026: "I need to test this setup before it goes live to testers"): a tick
    // on the System tab treats this computer as a new player's for the boxes, without touching its settings or progress
    if (VERSION.contains("test")) {
      boxesAsNewPref = new VASSAL.configure.BooleanConfigurer("ccnue.BOXES_AS_NEW", I18n.t("ui.boxes.asNew"), Boolean.FALSE);
      opt(gm, SYSTEM_TAB, boxesAsNewPref, Boolean.FALSE);
      // ticking it forgets this computer's boxes answer, as a new player's would be, so the question comes at the next start
      boxesAsNewPref.addPropertyChangeListener(e -> {
        if (!Boolean.TRUE.equals(e.getNewValue()) || quickSetup == null) return;
        ccue.setup.Profile pr = quickSetup.stored(); pr.ownedAsked = false; pr.owned = new java.util.TreeSet<>(); quickSetup.store(pr);
        boxesAskedThisRun = false;
        LOG.info("CCNue: boxes: test copy as a new player; the boxes answer is forgotten");
      });
    }
    ScenarioBrowser.gmtDeckOwned = () -> { if (boxesExempt() || quickSetup == null) return true; Set<Integer> o = quickSetup.owned(); return o == null || o.contains(5); };
    if (!Boolean.TRUE.equals(boxesSeen.getValue())) {
      if (quickSetup != null && exemptAtFirstStart(quickSetup.answered(), quickSetup.owned())) boxesExemptPref.setValue(Boolean.TRUE);
      boxesSeen.setValue(Boolean.TRUE);
    }
    { // the Fair Play service's address (Mark, 5 Nov 2026: kept, so it can be changed should the service move; left as it is)
      VASSAL.configure.StringConfigurer du = new VASSAL.configure.StringConfigurer("ccnue.DICE_URL", I18n.t("ui.prefs.fairPlayUrl"), DiceService.HOME);
      opt(gm, SYSTEM_TAB, du, DiceService.HOME);
      String v0 = du.getValueString();
      if (v0 == null || v0.trim().isEmpty()) du.setValue(DiceService.HOME);
      Runnable apply = () -> { String v = du.getValueString(); if (System.getProperty("ccue.diceUrl") == null && v != null && !v.trim().isEmpty()) DiceService.url = v.trim(); };
      apply.run(); du.addPropertyChangeListener(e -> apply.run()); prefsApply.add(apply);
    }
    opt(gm, SYSTEM_TAB, new RestoreDefaults(), null);
    { // hover delay: VASSAL's own module-wide setting (General tab, key PreferredDelay). VASSAL registers it only for a
      // map's mouse-over stack viewer; this module draws its own battlefield, so it registers the same setting itself
      String label, tab; try { label = VASSAL.i18n.Resources.getString("CounterDetailViewer.delay_prompt"); tab = VASSAL.i18n.Resources.getString("Prefs.general_tab"); }
      catch (RuntimeException e) { label = "Delay before automatic stack display (ms)"; tab = "General"; }
      VASSAL.configure.IntConfigurer hd = new VASSAL.configure.IntConfigurer(VASSAL.build.module.map.CounterDetailViewer.PREFERRED_DELAY, label, ViewOptions.hoverDelay());
      gm.getPrefs().addOption(tab, hd);
      Runnable ap = () -> ViewOptions.setHoverDelay(hd.getIntValue(ViewOptions.hoverDelay()));
      ap.run(); prefsApply.add(ap);
    }
    SwingUtilities.invokeLater(() -> syncMute(gm));   // after VASSAL's own options are registered
    { // Double-click: no effect / skip to the next phase (always) / only if it can be undone
      String[] modes = ViewOptions.DOUBLE_CLICK_MODES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.dblclick." + modes[i]);
      VASSAL.configure.StringEnumConfigurer dc = new VASSAL.configure.StringEnumConfigurer("ccnue.DOUBLE_CLICK", I18n.t("ui.dblclick"), labels);
      dc.setValue(labels[2]);
      opt(gm, UI_TAB, dc, labels[2]);
      java.util.function.Consumer<String> apply = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ViewOptions.setDoubleClick(modes[i], false); };
      apply.accept(dc.getValueString());
      prefsApply.add(() -> apply.accept(dc.getValueString()));
    }
    { // Hand layout (Mark, 5 Nov 2026): Auto, a column down the left, or rows along the battlefield
      // In its own window first (core v0.261.2; Mark, 2 Jan 2027: "can't find hand window as a card option"): chosen here it
      // puts the hand out; a docked layout chosen here docks it. Shown as In its own window while the hand is out.
      String[] modes = ccue.ui.HandWin.choices(ViewOptions.HAND_LAYOUTS), labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.handLayout." + modes[i]);
      VASSAL.configure.StringEnumConfigurer hl = new VASSAL.configure.StringEnumConfigurer("ccnue.HAND_LAYOUT", I18n.t("ui.handLayout"), labels);
      hl.setValue(labels[1]);
      opt(gm, UI_TAB, hl, labels[1]);
      java.util.function.Function<String, String> modeOf = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) return modes[i]; return null; };
      Runnable ap = () -> { String md = modeOf.apply(hl.getValueString()); if (md != null && !ccue.ui.HandWin.WINDOW.equals(md)) ViewOptions.setHandLayout(md); };
      ap.run(); prefsApply.add(ap);
      java.util.prefs.Preferences cw = java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows");
      ccue.ui.HandWin.adoptDefault(cw, "hand");
      boolean[] quiet = { false };
      if (cw.getBoolean("hand.detached", ccue.ui.HandWin.DEFAULT_OUT) && !ccue.ui.HandWin.WINDOW.equals(modeOf.apply(hl.getValueString()))) { quiet[0] = true; hl.setValue(labels[0]); quiet[0] = false; }
      hl.addPropertyChangeListener(e -> {
        if (quiet[0] || handQuiet) return;   // a kept screen layout restored: only the docked layout, never a dock
        String md = modeOf.apply(hl.getValueString()); if (md == null) return;
        if (panel != null) SwingUtilities.invokeLater(() -> panel.chooseHandLayout(md));
        else if (ccue.ui.HandWin.WINDOW.equals(md)) cw.putBoolean("hand.detached", true);
        else { cw.putBoolean("hand.detached", false); cw.putBoolean("hand.outDefault", true); ViewOptions.setHandLayout(md); }
      });
    }
    { // Counter-Attack's overprint (Mark, 10 Nov 2026): over the picture, across the middle, or none
      String[] modes = ViewOptions.CA_OVERPRINTS, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.caOver." + modes[i]);
      // a new key, so the old default Off stored with everyone's preferences gives way to Over the picture (Mark, 3 Dec 2026:
      // "it is not on by default it seems - not easy to see what card is available for counter attack")
      VASSAL.configure.StringEnumConfigurer co = new VASSAL.configure.StringEnumConfigurer("ccnue.CA_OVERPRINT_2", I18n.t("ui.caOver"), labels);
      co.setValue(labels[0]); opt(gm, UI_TAB, co, labels[0]);   // Over the picture by default: the card it would copy named on it in the hand
      Runnable ap = () -> { String v = co.getValueString(); for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ViewOptions.setCaOverprint(modes[i]); };
      ap.run(); prefsApply.add(ap); co.addPropertyChangeListener(e -> ap.run());
    }
    { // Place names during the game (Mark, 10 Nov 2026, Q28): Show (default) or Hide; every name shows before the start
      String[] modes = ViewOptions.PLACE_NAMES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.placeNames." + modes[i]);
      VASSAL.configure.StringEnumConfigurer pn = new VASSAL.configure.StringEnumConfigurer("ccnue.PLACE_NAMES", I18n.t("ui.placeNames"), labels);
      // Q83 (Mark, 11 Nov 2026): the old "Place names and objective outlines" tick off, Place names never set: Hide, once
      String carried = ViewOptions.placeNamesCarried(gm.getPrefs().getStoredValue("ccnue.PLACE_NAMES"), gm.getPrefs().getStoredValue("ccnue." + ViewOptions.Opt.PLACE_LABELS.name()));
      pn.setValue(labels[0]); opt(gm, UI_TAB, pn, labels[0]);
      if (carried != null) pn.setValue(labels[Arrays.asList(modes).indexOf(carried)]);   // stored with the preferences from now on
      Runnable ap = () -> { String v = pn.getValueString(); for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ViewOptions.setPlaceNames(modes[i]); };
      ap.run(); prefsApply.add(ap); pn.addPropertyChangeListener(e -> ap.run());
    }
    if (v5Look()) v5GameOptions(gm); else flushUiTab(gm);
    ScreenLayoutsCcn.install(this, gm);   // a layout for each set of screens (core v0.49.0; Mark, 26 Nov 2026)
    ccnue.ui.GamePanel.changedSettings = () -> ChangedSettings.show(gm, restorable, prefsApply);
    AutoLog.quietPrompts();   // games are logged automatically: no "Start new logfile?" question
    quickStart(gm);
    SwingUtilities.invokeLater(() -> {   // VASSAL's Retire button: only while playing online, where sides can change hands
      VASSAL.build.module.ServerConnection sv = gm.getServer();
      if (sv != null) sv.addPropertyChangeListener(VASSAL.build.module.ServerConnection.CONNECTED, ev -> SwingUtilities.invokeLater(this::updateRetire));
      updateRetire();
    });
    addHelpMenu();
    // Tools › Start Screen and Convert a v4 or v5.1 game…, below the dividing line, as CCA's Tools (Mark, 29 Nov 2026:
    // "this menu is for files not utility options! Tools menu would be better - see CCA and make that core"; core
    // standards, "Module utilities in Tools"); no Start Screen button on the toolbar ("do not have Start Screen as a
    // module toolbar button")
    SwingUtilities.invokeLater(this::addToolsMenu);
    SwingUtilities.invokeLater(() -> GameModule.getGameModule().warn(NOTICE));
    if (guest()) SwingUtilities.invokeLater(() -> GameModule.getGameModule().warn(I18n.t("ui.guest.line")));   // the Guest Module says what it is
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.module.playerAids"));
    aids.setToolTipText(Tip.wrap(I18n.t("ui.module.playerAidsTip")));
    PlayerAids.game = () -> game;
    ScenarioBrowser.inMainRoom = OnlineTable::inMainRoom;   // #355
    // a player at the table on another version of the module: said once, in a line (#360)
    new javax.swing.Timer(3000, e -> {
      for (VASSAL.chat.Player p : OnlineTable.others()) {
        String v = OnlineTable.versionOf(p);
        if (v != null && !v.equals(VERSION) && versionWarned.add(p.getId() + "@" + v)) { GameModule.getGameModule().warn(I18n.t("ui.module.otherVersion", p.getName(), v, VERSION)); versionDialog(p.getName(), v); }
      }
      noteSeatHeld();   // a seat held here, at this table: a later rejoin is no password clash
    }).start();
    // the browser's footer (#352 revised): Join a game… and Open a file… beside Start Game
    ScenarioBrowser.onJoin = this::joinOnline;
    // New scenario (Mark, 20 Nov 2026): the editor, Full module only; it saves to My scenarios like Save scenario
    ScenarioBrowser.onNewScenario = !canMakeScenarios() ? null : text -> ScenarioEditor.open(holder, text, localName(), (code, t) -> { java.io.File f = UserScenarios.save(code, t); reloadScenarios(); return f.getPath(); });
    ScenarioBrowser.fairPlayNote = CCNUEModule::fairPlayNoteNeeded;
    ScenarioBrowser.onDisconnect = OnlineTable::disconnect;
    ScenarioBrowser.onOpen = () -> openFile(holder);   // Here: VASSAL's "Load Game or Log" (not the legacy continuation); or Online
    ccnue.ui.GamePanel.reportIssue = txt -> BugReports.reportIssue(txt);
    ccnue.ui.GamePanel.comment = () -> ActionComments.show(this);   // F8, the battlefield's comment button, More… (Mark, 15 Nov 2026)
    ccue.ui.GraphicsCards.start();   // the graphics card(s) for reports, read in the background (Mark, 25 Dec 2026)
    ccnue.ui.GamePanel.debugHeader = () -> "[" + BugReports.MODULE + " " + VERSION + "]\n" + BugReports.environment() + "\nScenario: " + BugReports.scenario() + "\nGame log: " + BugReports.logPath();
    ccnue.ui.GamePanel.undoneText = () -> String.join("", ccue.vassal.GameFiles.undos());
    ccnue.ui.GamePanel.botWhyText = g -> { try { return ccue.vassal.GameFiles.lastWhy(AiRecord.gameKey(g.encodedHistory()), g.historySize(), 25); } catch (RuntimeException e) { return java.util.Collections.emptyList(); } };
    ccnue.ui.GamePanel.afterRefresh = () -> { syncVassalUndo(); if (v5Look()) V5Toolbar.update(this); tickClocks(); };
    // results timeline (cc-ue-core docs/results-format.md): the history size and this computer's side and seats
    AutoLog.historySize = () -> game == null ? 0 : game.historySize();
    AutoLog.game = () -> game;
    AutoLog.seat = this::timelineSeat;
    aids.addActionListener(e -> PlayerAids.toggle(gm.getPlayerWindow()));
    if (v5Look()) V5Toolbar.install(this, gm.getToolBar());   // the v4 and v5 styles: v5's toolbar (its Player Aids among it)
    else {   // the new look: Player Aids on the battlefield (off it, Help has it: Mark, 12 Dec 2026); Display before a game
      // (the side panel has its own in a game)
      JToolBar tb = gm.getToolBar(); tb.add(aids); PreGameBar.game.add(aids);
      int pre = tb.getComponentCount(); tb.add(preGameDisplayButton(I18n.t("ui.panel.display"), null)); PreGameBar.markPre(tb, pre); PreGameBar.apply();
    }
    // no Play online or Resync on the toolbar (#361, Mark 14 Nov 2026): hosting and joining go through Browse scenarios ›
    // Online and Join a game, and a copy out of step is mended by Get the game from… (More…), a pull, not a push
  }

  /**
   * One button for online play: shows VASSAL's server panel (rooms and players) beside the game, connects to the
   * VASSAL server, and says what to do next. VASSAL's own controls (the plug icon, Alt+S) still work the same way.
   */
  static final int CHAT_ONLINE = 130;
  /** Open a chat strip below the game to at least h pixels (core ChatPlace: a column, window or folded line stays). */
  void openChat(int h) { ccue.ui.ChatPlace.openAtLeast(h); }


  void playOnline() {
    GameModule gm = GameModule.getGameModule();
    openChat(CHAT_ONLINE);
    boolean shown = showServerPanel();
    VASSAL.build.module.ServerConnection server = gm.getServer();
    boolean was = server != null && server.isConnected();
    if (server != null && !was) server.setConnected(true);
    String msg = I18n.t(was ? "ui.module.onlineAlready" : "ui.module.onlineSteps");
    if (!shown) msg = msg.replace("</html>", "<br><br>" + I18n.t("ui.module.serverButton") + "</html>");
    JOptionPane.showMessageDialog(gm.getPlayerWindow(), msg, I18n.t("ui.module.playOnline"), JOptionPane.INFORMATION_MESSAGE);
  }

  /**
   * Show VASSAL's server panel (rooms and players), whatever state it is in: never built yet (VASSAL builds it beside
   * the game, or in its own window if the player chose separate windows), hidden beside the game, or a closed window.
   * Unlike VASSAL's own toolbar button this only ever opens it. Returns whether it is now on screen.
   */
  boolean showServerPanel() {
    GameModule gm = GameModule.getGameModule();
    VASSAL.chat.ui.ChatServerControls sc = gm.getServerControls();
    if (sc == null) return false;
    JPanel cp = sc.getControls();
    pinServerToolbar();
    try {
      if (cp.getTopLevelAncestor() == null) sc.toggleVisible();   // first time: VASSAL builds it
      VASSAL.tools.swing.SplitPane sp = null;
      try { java.lang.reflect.Field f = VASSAL.chat.ui.ChatServerControls.class.getDeclaredField("splitPane"); f.setAccessible(true); sp = (VASSAL.tools.swing.SplitPane) f.get(sc); } catch (Exception e) { }
      if (sp != null) {
        sp.showRight();
        final VASSAL.tools.swing.SplitPane split = sp;
        SwingUtilities.invokeLater(() -> {   // give it room: about 520 px at the right
          split.revalidate();
          int w = split.getWidth();
          if (w > 900 && (split.getDividerLocation() > w - 300 || split.getDividerLocation() < 300)) split.setDividerLocation(w - 520);
        });
      } else {
        java.awt.Window w = SwingUtilities.getWindowAncestor(cp);
        if (w != null && w != gm.getPlayerWindow()) { w.setVisible(true); w.toFront(); }   // VASSAL set to separate windows
      }
      return cp.getTopLevelAncestor() != null && (cp.isVisible() || (sp != null && sp.isRightVisible()));
    } catch (RuntimeException e) { return false; }
  }

  /**
   * VASSAL's server panel has a toolbar that can be dragged off by its grip (it looks like a detach button). Off the
   * panel it became a small, thin, empty window with nothing to put it back (Mark, 10 Nov 2026, #170). Keep it on the
   * panel, and put back one already dragged off. VASSAL's own server button (Alt+S) still shows and hides the panel.
   */
  static void pinServerToolbar() { ccue.vassal.OnlineButton.pinToolbar(); }

  /**
   * VASSAL's server button on the toolbar (the two arrows) toggled a server panel that has no place beside the
   * Ultimate Edition's battlefield: nothing showed, and on a Mac it could hang the module (Mark, 17 Nov 2026). The
   * button now opens a small menu instead: connect or disconnect, Join a game…, leave this game's room for the Main
   * Room, and the rooms and players in a window of their own. The button is VASSAL's; only what it does here changes.
   */
  boolean serverButtonHooked;
  /** The Online button is core's (ccue.vassal.OnlineButton, v0.225.0, from this module); the game adds Join a game… and
   *  its own turn-based game and Discord items. */
  void hookServerButton() {
    if (serverButtonHooked) return;
    serverButtonHooked = ccue.vassal.OnlineButton.hook(new ccue.vassal.OnlineButton.Host() {
      public String t(String key, Object... args) { return I18n.t(key, args); }
      public String joinLabel() { return I18n.t("ui.browser.joinGame"); }
      public void joinGame() { CCNUEModule.this.joinGame(); }
      public void more(JPopupMenu m, java.awt.Window owner) {   // the Guest too: it joins and plays turn-based games a full module began (Mark, 8 Dec 2026: "absolutelY!")
        JMenuItem held = new JMenuItem(I18n.t("ui.server.menu")); held.setToolTipText(Tip.wrap(I18n.t("ui.server.menuTip"))); held.addActionListener(e -> server.choose(owner)); m.add(held);
        JMenuItem diff = new JMenuItem(I18n.t("ui.server.answerDifferently")); diff.setEnabled(server.active()); diff.addActionListener(e -> server.answerDifferently(owner)); m.add(diff);
        JMenuItem claim = new JMenuItem(I18n.t("ui.server.claim")); claim.setEnabled(server.mayClaim()); claim.addActionListener(e -> server.claim(owner)); m.add(claim);
        JMenuItem notes = new JMenuItem(I18n.t("ui.discord.menu")); notes.setToolTipText(Tip.wrap(I18n.t("ui.discord.menuTip"))); notes.addActionListener(e -> server.discordNotes(owner)); m.add(notes);
      }
    });
  }

  /** Help menu entries (after the buildFile's About / rules links): player aids, buy the game, this scenario's page. */
  /** Help › Rules (Mark, 12 Nov 2026: "the help page can link to these rules from a rules submenu, once a game starts only
   *  relevant rules need be available"): the Rules of Play always; with no game, every rule page the module has; in a
   *  game, only its own (its format's rule book, its solo system). */
  final VASSAL.tools.menu.MenuProxy rulesMenu = new VASSAL.tools.menu.MenuProxy(I18n.t("ui.rules.menu"));
  /** One page of the Rules submenu: the rule book it opens can change with the game (EPIC for 2, 4, 6 or 8 players...). */
  static final class RulesItem extends AbstractAction {
    final String prefix; String key;
    RulesItem(String label, String prefix, String key) { super(label); this.prefix = prefix; this.key = key; }
    @Override public void actionPerformed(java.awt.event.ActionEvent e) { ccnue.ui.RuleBook.show(GameModule.getGameModule().getPlayerWindow(), key); }
  }
  final List<RulesItem> rulesItems = new ArrayList<>();
  /** Help › Rules › Solo Rules (CDG) (Mark, 29 Nov 2026: "include a link to the solo rules and relevant player sheet"):
   *  GMT's published CDG Solo System Pack 2 Rules Summary and playsheets (which hold the CCN and EPIC Napoleonics ones),
   *  in the browser; the module carries no copy (GMT's Fan Creation Policy; Mark, 12 Dec 2026). In a game, only the
   *  format's own is live, and only with the CDG Solo System. */
  static final class PdfItem extends AbstractAction {
    final String file; final boolean epic;
    PdfItem(String label, String file, boolean epic) { super(label); this.file = file; this.epic = epic; }
    static boolean present(String file) {
      try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("art/" + file)) { return in != null; } catch (Exception e) { return false; }
    }
    /** The public builds (Guest, Public) carry no PDF: GMT's own published Pack 2 Rules Summary and playsheets (which hold
     *  the CCN and EPIC Napoleonics ones) open in the browser (Mark, 29 Nov 2026: "just provide links to the GMT published
     *  rules then", with these links). */
    static final String[] GMT_CDG_URLS = { "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_Pack2_Final_Rules.pdf",
        "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_System_Pack2_Playsheets.pdf" };
    @Override public void actionPerformed(java.awt.event.ActionEvent e) {
      Coach.signal("rules.open");   // the module tutorial
      // GMT's published copies, never a copy in the module (GMT's Fan Creation Policy; Mark, 12 Dec 2026)
      for (String u : GMT_CDG_URLS) VASSAL.tools.BrowserSupport.openURL(u);
    }
  }
  final List<PdfItem> pdfItems = new ArrayList<>();
  /** Help › Rules: built once; in a game the pages that are not its own are greyed. The menu's items are never taken out
   *  or put back once it is on the menu bar: VASSAL hung on exit twice in the Rolica playtest (Mark, 13 Nov 2026) after
   *  0.1.139 began rebuilding the submenu as the game closed, and changing a macOS screen menu bar while the program is
   *  quitting is a known way to hang it. */
  void refreshRulesMenu() {
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(this::refreshRulesMenu); return; }
    if (rulesItems.isEmpty()) {
      rulesMenu.add(new VASSAL.tools.menu.MenuItemProxy(new AbstractAction(I18n.t("ui.rules.rulesOfPlay")) {
        @Override public void actionPerformed(java.awt.event.ActionEvent e) { Coach.signal("rules.open"); VASSAL.tools.BrowserSupport.openURL(RULES_URL); }
      }));
      rulesMenu.add(new VASSAL.tools.menu.MenuItemProxy(new AbstractAction(I18n.t("ui.rules.tacticians")) {   // Expansion 5 (12 Dec 2026)
        @Override public void actionPerformed(java.awt.event.ActionEvent e) { Coach.signal("rules.open"); VASSAL.tools.BrowserSupport.openURL(ccnue.ui.RuleBook.TACTICIANS); }
      }));
      rulesItems.add(new RulesItem(I18n.t("ui.rules.epic"), "epic", "epic2"));
      rulesItems.add(new RulesItem(I18n.t("ui.rules.grand"), "gb", "gb8"));
      rulesItems.add(new RulesItem(I18n.t("ui.rules.soloPo3"), "solo-po3", "solo-po3"));
      for (RulesItem it : rulesItems) if (ccnue.ui.RuleBook.urls(it.key) != null) rulesMenu.add(new VASSAL.tools.menu.MenuItemProxy(it));
      for (PdfItem it : new PdfItem[] { new PdfItem(I18n.t("ui.rules.cdgPdf"), "cdg_rules_ccn.pdf", false), new PdfItem(I18n.t("ui.rules.cdgPdfEpic"), "cdg_rules_ccn_epic.pdf", true) })
        { pdfItems.add(it); rulesMenu.add(new VASSAL.tools.menu.MenuItemProxy(it)); }
    }
    boolean cdgGame = game != null && "solo-cdg".equals(game.soloRulesKey()), epicGame = game != null && game.rulesKey() != null;
    for (PdfItem it : pdfItems) it.setEnabled(game == null || (cdgGame && it.epic == epicGame));
    String own = game == null ? null : game.rulesKey(), solo = game == null ? null : game.soloRulesKey();
    for (RulesItem it : rulesItems) {
      String k = it.prefix.startsWith("solo-") ? (it.prefix.equals(solo) ? solo : null) : own != null && own.startsWith(it.prefix) ? own : null;
      if (game == null) { it.key = it.prefix.equals("epic") ? "epic2" : it.prefix.equals("gb") ? "gb8" : it.prefix; it.setEnabled(true); }
      else { if (k != null && ccnue.ui.RuleBook.urls(k) != null) it.key = k; it.setEnabled(k != null && ccnue.ui.RuleBook.urls(k) != null); }
    }
  }
  /** Tools: the module's utilities below Vassal's dividing line (Start Screen, Convert a v4 or v5.1 game… in the full
   *  module), and Vassal's Load Continuation, Refresh Counters and Debug Window hidden, as CCA (core standards, "Module
   *  utilities in Tools"). Vassal builds the menu itself, so its items are hidden again each time it opens. */
  void addToolsMenu() {
    try {
      JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
      if (mb == null) return;
      JMenu tools = null; String toolsName = VASSAL.i18n.Resources.getString("General.tools");
      for (int i = 0; i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i); if (m != null && toolsName.equals(m.getText())) tools = m; }
      if (tools == null) return;
      for (int i = 0; i < tools.getItemCount(); i++) if (tools.getItem(i) != null && st("start.title").equals(tools.getItem(i).getText())) return;
      List<JMenuItem> mine = new ArrayList<>();
      JMenuItem start = new JMenuItem(st("start.title")); start.setToolTipText(Tip.wrap(st("start.toolbarTip"))); start.addActionListener(e -> showFront()); mine.add(start);
      if (alpha()) { JMenuItem al = new JMenuItem(ccue.vassal.AlphaAccess.t((k, x) -> I18n.t(k, x), "ui.alpha.menu")); al.setToolTipText(Tip.wrap(ccue.vassal.AlphaAccess.t((k, x) -> I18n.t(k, x), "ui.alpha.menuTip"))); al.addActionListener(e -> alphaAccess()); mine.add(al); }
      if (!guest() && !PUBLIC) mine.add(new ccue.vassal.ModuleMenus.Tools().startHereAsNew(I18n::t, this::previewFirstBattle));   // core v0.225.0
      { JMenuItem held = new JMenuItem(I18n.t("ui.server.menu")); held.setToolTipText(Tip.wrap(I18n.t("ui.server.menuTip"))); held.addActionListener(e -> server.choose(GameModule.getGameModule().getPlayerWindow())); mine.add(held);
        JMenuItem notes = new JMenuItem(I18n.t("ui.discord.menu")); notes.setToolTipText(Tip.wrap(I18n.t("ui.discord.menuTip"))); notes.addActionListener(e -> server.discordNotes(GameModule.getGameModule().getPlayerWindow())); mine.add(notes); }
      if (!guest()) { JMenuItem conv = new JMenuItem(I18n.t("ui.legacy.menu")); conv.addActionListener(e -> LegacyImport.choose(CCNUEModule.this, GameModule.getGameModule().getPlayerWindow())); mine.add(conv);
        JMenuItem v4log = new JMenuItem(I18n.t("ui.v4log.menu")); v4log.setToolTipText(Tip.wrap(I18n.t("ui.v4log.tip"))); v4log.addActionListener(e -> V4Launch.choose(CCNUEModule.this, GameModule.getGameModule().getPlayerWindow())); mine.add(v4log); }   // (watching a v4 room: Join's "Legacy (v4)" tab, Mark 8 Dec 2026)
      ccue.vassal.ModuleMenus.Tools tl = new ccue.vassal.ModuleMenus.Tools();   // core: after Vassal's line, its unused entries hidden
      for (JMenuItem it : mine) tl.add(it);
      // Make a Game Report… in core's words, in the full build only (Mark, 31 Dec 2026: "Implement the game report item
      // in main ccn but not 12 days")
      if (!alpha() && !guest()) tl.gameReport(k -> st(k), () -> showReportDialog(null));
      // Tools › Claim the game (out of time), as in the other UE games (overnight review, 1 Jan 2027); greyed unless the
      // opponent's time for a turn-based move has run out. Full build only (it is in the online menu too)
      JMenuItem claimTools = null;
      if (!alpha() && !guest() && server != null) { final ServerPlay sp = server; claimTools = tl.item(I18n.t("ui.server.claim"), null, () -> sp.claim(GameModule.getGameModule().getPlayerWindow())); }
      tl.install(tools);
      if (claimTools != null) { final JMenuItem ct = claimTools; final ServerPlay sp = server; ct.setEnabled(sp.mayClaim());
        tools.addMenuListener(new javax.swing.event.MenuListener() {
          public void menuSelected(javax.swing.event.MenuEvent e) { ct.setEnabled(sp.mayClaim()); }
          public void menuDeselected(javax.swing.event.MenuEvent e) { }
          public void menuCanceled(javax.swing.event.MenuEvent e) { } }); }
      // Window: every open window by name, to bring one back from behind the board (Mark, Epic Medellín, 17 Dec 2026)
      { String help = null; try { help = VASSAL.i18n.Resources.getString("General.help"); } catch (RuntimeException e) { }
        ccue.vassal.WindowMenu.install(mb, I18n.t("ui.window.menu"), I18n.t("ui.window.none"), help); }
      // the Mac's own menu bar shows a tooltip's HTML as text: plain tips there, now and each time a menu opens
      Tip.plainMenuTips(mb);
      if (Tip.nativeMenuBar()) for (int i = 0; i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i); if (m != null) m.addMenuListener(new javax.swing.event.MenuListener() {
        public void menuSelected(javax.swing.event.MenuEvent e) { Tip.plainMenuTips(mb); }
        public void menuDeselected(javax.swing.event.MenuEvent e) { }
        public void menuCanceled(javax.swing.event.MenuEvent e) { } }); }
    } catch (RuntimeException e) { /* no Tools menu: Vassal laid out its menus differently */ }
  }
  /** Help, in core's standard order (core ModuleMenus; standards "Help menu"): Rules ›, this scenario's page on
   *  commandsandcolors.net (Mark, 1 Dec 2026: "just Scenario Page (top menu, below rules)"; not in the Guest), Ask AI ›,
   *  Player Aids, the Guest's own (the welcome, the tutorial) or Community ›, Submit › and Game results, then Report an
   *  issue, Privacy, Update this module and About (which holds the credits, Find a copy and the licence). */
  /** Help › Battle notes of this game (full build), or null. */
  javax.swing.Action battleNotesAction;
  void addHelpMenu() {
    ccue.vassal.ModuleMenus.Help h = new ccue.vassal.ModuleMenus.Help().scenarioPageInCommunity(!alpha());   // in Community with the game-finish Log result button (Mark, 30 Dec 2026); the 12 Days alpha unchanged
    rulesMenu.setText(I18n.t("ui.rules.menu"));   // the field is made before the strings are loaded (it showed "ui.rules.menu")
    refreshRulesMenu(); h.menu(ccue.vassal.ModuleMenus.Place.RULES, rulesMenu);
    if (!guest()) h.item(ccue.vassal.ModuleMenus.Place.SCENARIO_PAGE, I18n.t("ui.module.menuScenarioPage"), () -> VASSAL.tools.BrowserSupport.openURL(scenarioUrl()));
    // Help › Ask AI (Mark, 18 Dec 2026): the AI notebook for the rules of the game being played (its format's own where
    // there is one) and for using the module, with a line saying what is being played copied to paste (AiNotebooks)
    h.menu(ccue.vassal.ModuleMenus.Place.ASK_AI, AI_NOTEBOOKS.menu(k -> I18n.t("ui." + k), this::aiFormat, this::aiContext));
    h.item(ccue.vassal.ModuleMenus.Place.PLAYER_AIDS, I18n.t("ui.module.menuPlayerAids"), () -> PlayerAids.show(GameModule.getGameModule().getPlayerWindow()));
    // Help › Battle notes of this game, as in the other UE games (overnight review, 1 Jan 2027); greyed while no game is
    // open. Full build only: the 12 Days and the Guest keep their menus
    if (!alpha() && !guest()) { battleNotesAction = h.item(ccue.vassal.ModuleMenus.Place.OWN_AIDS, I18n.t("ui.module.menuBattleNotes"), () -> { if (game != null) ccnue.ui.BattleNotes.show(GameModule.getGameModule().getPlayerWindow(), game); }); battleNotesAction.setEnabled(game != null); }
    // the Guest (Mark, 22 Nov 2026, as CCA's: "the basic Help and About"): Rules, Player Aids, Tutorial, Report an issue,
    // Privacy and About
    if (guest()) {
      h.item(ccue.vassal.ModuleMenus.Place.GUEST, ccue.ui.GuestIntro.t((k, a) -> I18n.has(k) ? I18n.t(k, a) : null, "intro.menu"), () -> showGuestWelcome(null));   // the Guest welcome again (core GuestIntro)
      h.item(ccue.vassal.ModuleMenus.Place.GUEST, I18n.t("ui.intro.tutorial"), this::showTutorial);
    } else addHelpExtras(h);
    addHelpRest(h);
    h.install();
    // the module's own Dock icon (core DockIcon, standards "The module's own Dock icon"; Mark, 8 Dec 2026): images/ue_tile.png
    ccue.vassal.DockIcon.install();
  }
  /** Mark's notebooks (Gemini Notebook, public), until ai/notebooks.json has been read; the module notebook is added there. */
  static final AiNotebooks AI_NOTEBOOKS = new AiNotebooks("ccn", Map.of(
      "rules", "https://notebook.google.com/notebook/99e87f41-106d-4447-adfd-4beda7be25b8")).refresh();
  /** The game's format for Ask AI: its solitaire system, Epic or Grand Battle key, or null (a standard game, or none). */
  String aiFormat() { return aiFormat(game); }
  static String aiFormat(Game g) {
    if (g == null) return null;
    String solo = g.soloRulesKey();
    return solo != null ? solo : g.rulesKey();
  }
  /** The line Ask AI copies: game, format, scenario, and whose turn and phase it is. */
  String aiContext() { ccue.ui.Coach.signal("askai.open"); return aiContext(game); }   // asked as the menu item is chosen: the module tutorial's signal
  static String aiContext(Game g) {
    if (g == null || g.scenario == null) return I18n.t("ui.askNb.contextNone");
    String f = aiFormat(g);
    String fmt = f == null ? I18n.t("ui.askNb.fmt.base") : f.startsWith("solo") ? I18n.t("ui.askNb.fmt.solo")
        : f.startsWith("epic") ? I18n.t("ui.askNb.fmt.epic", g.players()) : I18n.t("ui.askNb.fmt.gb", g.players());
    String sc = g.scenario.name + (g.scenario.date == null || g.scenario.date.isEmpty() ? "" : " (" + g.scenario.date + ")");
    if (g.phase() == Game.Phase.OVER) return I18n.t("ui.askNb.contextOver", fmt, sc);
    String side = g.sideName(g.active());
    return I18n.t("ui.askNb.context", fmt, sc, side == null ? "" : side, g.turnNumber(), I18n.t("ui.panel.phase." + g.phase()));
  }
  /** Help's entries beyond the Guest's: Community, Submit and Game results. */
  void addHelpExtras(ccue.vassal.ModuleMenus.Help h) {
    // the Highlighting Key is a Player Aids tab, and this scenario's page is its own entry below Rules (Mark, 1 Dec 2026:
    // "the highlighting key can go on the player aid"; "I still want the community sub-menu - just the scenario item standalone")
    h.links(ccue.vassal.ModuleMenus.Place.COMMUNITY, I18n.t("ui.module.menuCommunity"), new String[][] {
        { "commandsandcolors.net", "https://www.commandsandcolors.net/napoleonics" },
        { "Rules FAQ", "https://www.commandsandcolors.net/napoleonics/the-game/main/faqs.html" },
        { "BGG Game Page", "https://boardgamegeek.com/boardgame/62222/commands-colors-napoleonics/forums/66" },
        // VASSAL's own forum for module questions (Mark, 13 Nov 2026: "Link to vassal module support forum under community too")
        { "Vassal Module Support forum", "https://forum.vassalengine.org/c/module-support/11" } });
    // Submit: a scenario, a variation or a feature request, sent from the module as a request (pilot 13 Nov 2026; relay only 13 Dec 2026)
    List<String> labels = new ArrayList<>(); List<Runnable> runs = new ArrayList<>();
    for (String kind : BugReports.SUBMIT_FORMS) { labels.add(I18n.t("ui.submit." + kind)); runs.add(() -> BugReports.submit(kind)); }
    h.submenu(ccue.vassal.ModuleMenus.Place.SUBMIT, I18n.t("ui.submit.menu"), labels, runs);
    // the results service is parked (Mark, 16 Nov 2026): Help › Game results… and its uploads only with -Dccnue.results=on
    if (GameResults.enabled()) {
      h.item(ccue.vassal.ModuleMenus.Place.RESULTS, I18n.t("ui.results.menu"), () -> GameResults.showDialog(GameModule.getGameModule().getPlayerWindow()));
      GameResults.sendQueued(false);   // games that could not be sent last time (offline): sent now, quietly
    }
  }
  /** Help's last entries, in both builds: Report an issue, Privacy, Update this module and About. */
  void addHelpRest(ccue.vassal.ModuleMenus.Help h) {
    h.item(ccue.vassal.ModuleMenus.Place.REPORT, I18n.t("ui.panel.reportIssue"), () -> BugReports.reportIssue(game == null ? null : ccnue.ui.GamePanel.debugText(game)));
    // Help › Privacy… (cc-ue-core docs/privacy.md, #488): always reachable, in a game or not
    h.item(ccue.vassal.ModuleMenus.Place.PRIVACY, I18n.t("ui.privacy.menu"), () -> ccue.ui.PrivacyNotice.show(GameModule.getGameModule().getPlayerWindow(), I18n::t));
    // Help › Update this module… (core ModuleUpdate; Mark, 26 Nov 2026: "instead of going to the vassal page"), in the
    // released builds only (the Guest, for now)
    if (updatesPublished()) h.item(ccue.vassal.ModuleMenus.Place.UPDATE, st("update.menu"), this::showUpdate);
    // About where the system puts it (core standards; Mark, 20 Nov 2026): Vassal's own About entry on every system (on a
    // Mac the application menu's, which VASSAL names after the module; elsewhere the last item of Help, in place of
    // About VASSAL, core v0.87.0)
    h.about(aboutTitle(), this::showAbout);
  }
  /** Help › About's name: the Guest Module's own ("About the CCN UE Guest Module"), else the module's. */
  static String aboutTitle() { return guest() ? I18n.t("ui.guest.aboutTitle") : I18n.t("ui.about.menu", MODULE_NAME); }
  /** GMT Games' Fan Creation Policy notice (Mark, 12 Dec 2026): these three lines, in Help › About (wrapped, never cut
   *  off), LICENSE.txt and the README. */
  public static final String[] GMT_NOTICE = {
      "Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).",
      "All original game content for Commands & Colors: Napoleonics is copyright and TM GMT Games, LLC, and may be used only under that policy.",
      "An unofficial community project; not an official GMT Games release." };
  /** About's own last line in place of the notice's third (Mark, 12 Dec 2026: the About picture's wording, "nice and
   *  succinct"; "let's not keep repeating 'unofficial'"). LICENSE.txt and the README keep the notice's three lines. */
  /** About's last line in place of the notice's third (Mark, 12 Dec 2026: "let's not keep repeating 'unofficial'"; the
   *  About picture's old wording, "nice and succinct"). LICENSE.txt and the README keep the notice's three lines. */
  static final String ABOUT_UNOFFICIAL = "Unofficial: not a GMT product, and not endorsed by GMT Games or Richard Borg.";
  /** GMT's notice as About shows it (an HTML line, which wraps; Mark, 12 Dec 2026): "Produced under GMT Games' Fan
   *  Creation Policy", the policy's name a link ({@link ccnue.ui.AboutLinks}), the copyright line, and
   *  {@link #ABOUT_UNOFFICIAL}. */
  static String gmtNoticeHtml() {
    return "Produced under GMT Games' " + ccnue.ui.AboutLinks.POLICY_LINK + ".<br>"
        + GMT_NOTICE[1].replace("&", "&amp;").replace("<", "&lt;") + "<br>" + ABOUT_UNOFFICIAL;
  }
  /** The notice in the chat at start-up: GMT's three lines, then where the licence is. */
  static final String NOTICE = String.join(" ", GMT_NOTICE) + " See Help \u203a About \u203a Licence.";
  /** Help > Licence: LICENSE.txt from the module, in English (the legal text is not translated). */
  void showLicence() {
    String text;
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("LICENSE.txt")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { text = NOTICE; }
    JTextArea ta = new JTextArea(text, 30, 80); ta.setEditable(false); ta.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12)); ta.setCaretPosition(0);
    JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), new JScrollPane(ta), I18n.t("ui.module.menuLicence"), JOptionPane.PLAIN_MESSAGE);
  }
  static final String GMT_URL = "https://www.gmtgames.com/p-1251-commands-colors-napoleonics.aspx";
  static final String MODULE_NAME = "Commands & Colors: Napoleonics - Ultimate Edition for Vassal";   // (Mark, 16 Dec 2026)
  /** The style, from the preferences (a code, so a change of language keeps it); asked once, when the module is first
   *  opened, before anything is built (the look follows it). No question for a test run with no screen, or one that
   *  names the style (-Dccnue.style=V4|V5|NEW). */
  static VASSAL.configure.StringConfigurer styleCode; static boolean styleJustAsked;
  /** The style a download comes with (tools/package.sh --style, ccnue/style-preset.txt: V4 or V5), or null: asked. Only the
   *  first opening reads it; the player's own choice (Preferences) is kept from then on. */
  static String stylePreset(GameModule gm) {
    try (java.io.InputStream in = gm.getDataArchive().getInputStream("ccnue/style-preset.txt")) {   // the module file's own (VASSAL's loader does not serve it as a class resource)
      return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim().toUpperCase(java.util.Locale.ROOT);
    } catch (Exception e) { return null; }   // not there: the full and plain public builds ask
  }
  static void readStyle(GameModule gm) {
    styleCode = new VASSAL.configure.StringConfigurer("ccnue.STYLE_CODE", "", "");
    gm.getPrefs().addOption(null, styleCode);
    String forced = System.getProperty("ccnue.style");
    int i = Arrays.asList(STYLE_CODES).indexOf(forced != null ? forced.toUpperCase(java.util.Locale.ROOT) : String.valueOf(styleCode.getValueString()));
    if (i < 0 && forced == null) {   // the "for v4 players" and "for v5 players" downloads (Mark, 23 Nov 2026): the answer comes with the file
      String preset = stylePreset(gm);
      int k = preset == null ? -1 : Arrays.asList(STYLE_CODES).indexOf(preset);
      if (k >= 0) { i = k; styleCode.setValue(STYLE_CODES[k]); styleJustAsked = true; }
    }
    if (i < 0 && forced == null && !java.awt.GraphicsEnvironment.isHeadless() && !guest()) {
      String[] pf = { I18n.t("ui.style.v4"), I18n.t("ui.style.v5"), I18n.t("ui.style.new") };
      i = JOptionPane.showOptionDialog(null, I18n.t("ui.style.ask"), I18n.t("ui.style.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, pf, pf[2]);   // Enter: the new look, a first timer's answer (release check, 13 Dec 2026)
      if (i >= 0) { styleCode.setValue(STYLE_CODES[i]); styleJustAsked = true; }   // closed: asked again next time, the new look till then
    }
    STYLE = i < 0 ? 2 : i;
  }
  /** Display options on by default in v5.1's look (as v5 has them). */
  static final Set<ViewOptions.Opt> ON_52 = EnumSet.of(ViewOptions.Opt.MOVE_SIGNS, ViewOptions.Opt.RED_LINES);   // v5.1 draws red section lines
  /** Not in CCN 5.2 (Mark, 20 Nov 2026: "no special effects beyond the sounds found in v5"; "Bot will not be included"):
   *  off, and not offered. Dice go to the dice tray, as in v5. */
  static final Set<ViewOptions.Opt> OFF_PUBLIC = EnumSet.of(ViewOptions.Opt.BATTLE_CLOSEUP, ViewOptions.Opt.CLOSEUP_FIGURES, ViewOptions.Opt.ANIMATION, ViewOptions.Opt.FIGURES,
      ViewOptions.Opt.FIGURE_BASES, ViewOptions.Opt.DICE_ON_BOARD, ViewOptions.Opt.MOVE_ANIM, ViewOptions.Opt.AI_WHY);
  static final String RULES_URL = ccnue.ui.RuleBook.RULES;
  /** Help > About (Mark, 9 Nov 2026): the About picture with buttons straight to the rules, the player aids and the game
   *  at GMT (VASSAL's own About screen shows only the picture). */
  void showAbout() { showAboutPage(); }
  /** The How to play videos (CCA #20, section 0: a constant, so it can change without touching anything else); empty
   *  until they are published, and the button is greyed (Mark, 12 Nov 2026). */
  static final String HOW_TO_PLAY_URL = "";
  /** The intro screen is shown once per VASSAL session at most. */
  boolean introShown;
  VASSAL.configure.BooleanConfigurer showIntroPref; VASSAL.configure.StringConfigurer introSeenPref;
  /** The Quick setup (core QuickSetupLink): on a new install before the Start Screen; again from the Start Screen. */
  ccue.vassal.QuickSetupLink quickSetup;
  /** Opens the Quick setup; the About page follows whether it is applied or skipped (Mark, 22 Nov 2026). */
  void showQuickSetup(boolean intro) {
    if (quickSetup == null) { frontOrBrowser(); return; }
    java.awt.image.BufferedImage pic = null;
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/about.png")) { pic = javax.imageio.ImageIO.read(in); } catch (IOException | RuntimeException e) { }
    java.util.SortedSet<Integer> before = quickSetup.owned(); boolean fixed = boxesFixed();
    quickSetup.open(GameModule.getGameModule().getPlayerWindow(), new QuickSetupCcn(this), k -> setupText(k), pic, p -> {
      // the 12 Days: the boxes are fixed after Christmas Day (Mark, 24 Dec 2026): an answer given before stays
      if (p != null && fixed && before != null && !before.equals(p.owned)) { p.owned = new java.util.TreeSet<>(before); p.ownedAsked = true; quickSetup.store(p); }
      if (p != null && p.ownedAsked) alphaBoxesSend(p.owned);
      SwingUtilities.invokeLater(this::frontOrBrowser);
    });
  }
  /**
   * The Guest welcome (core GuestIntro v0.75.0; Mark, 3 Dec 2026: "an intro to the module for the guest users. fire it
   * every time with an option to skip and simple choices as to how they want to see their game (two or three buttons at
   * the most)"; "a 'Get you up and running' tour ... assume transferring from Vassal v4/5"). Each time the Guest opens,
   * before the Start Screen ({@code after}); Help › Welcome to the Guest edition… again. The looks show a French Line
   * unit in each piece mode the build has (Blocks, Figures, Labels), chosen as the Quick setup's Units answer.
   */
  void showGuestWelcome(Runnable after) {
    ccue.ui.GuestIntro.Spec s = new ccue.ui.GuestIntro.Spec();
    s.words = (k, a) -> I18n.has(k) ? I18n.t(k, a) : null; s.privacy = k -> I18n.t(k);
    s.game = "Commands & Colors: Napoleonics"; s.version = VERSION;
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/about.png")) { s.picture = javax.imageio.ImageIO.read(in); } catch (IOException | RuntimeException e) { }
    java.util.List<String> modes = Arrays.asList(ccnue.ui.ViewOptions.pieceModes());
    QuickSetupCcn q = new QuickSetupCcn(this);
    s.look(ccue.setup.Profile.Units.BLOCKS, ccnue.ui.Art.get("mini_fre_LN.png"));
    if (modes.contains("FIGURES")) s.look(ccue.setup.Profile.Units.FIGURES, ccnue.ui.Art.get("fig_fre_LN.png"));
    if (modes.contains("LABELS")) s.look(ccue.setup.Profile.Units.LABELS, ccnue.ui.Art.get("label_fre_LN.png"));
    try { s.current = q.current().units; } catch (RuntimeException e) { }
    s.choose = u -> QuickSetupCcn.choosePieces(u, storedStyle());
    s.sideA = new Color(0x2a4a8c); s.sideB = new Color(0xa3261c); s.ground = new Color(0xb9c98a);
    s.parts.addAll(ccue.ui.GuestIntro.standardWindow(s, I18n.has("intro.buttons") ? I18n.t("intro.buttons") : "Back and Reset (take back an action, or the phase), Turn rules off… (Manual, for putting something right by hand, as at the table), Display… (how the battlefield looks) and More… (player aids, the game's options, comments)"));
    s.tips.addAll(ccue.ui.GuestIntro.standardTips(s, true));
    if (after != null) s.after = after;
    ccue.ui.GuestIntro.show(GameModule.getGameModule().getPlayerWindow(), s);
  }
  /**
   * The intro screen (Mark, 12 Nov 2026, after CCA's Guest start screen, ccancients-ue #20 section 0): the About picture
   * as the module's front door, with How to play (video) and Tutorial (both greyed until they exist), Start game (a new
   * game, joining on the server, or opening a game file), Credits, Buy the game, Licence and Close, a What's new line for
   * this version and "Don't display again". It opens when the module starts on the scenario chooser, unless the player
   * ticked "Don't display again" (Preferences › Game System brings it back); a new version shows it once anyway, for its
   * What's new. Help › About opens the same screen.
   */
  boolean maybeShowIntro() {
    if (introShown || GraphicsEnvironment.isHeadless()) return false;
    introShown = true;
    boolean on = showIntroPref == null || Boolean.TRUE.equals(showIntroPref.getValue());
    boolean fresh = introSeenPref != null && !VERSION.equals(introSeenPref.getValueString());
    // a new install: the start-up page never shown on this computer (core quick-setup.md); the Quick setup comes first
    String seen = introSeenPref == null ? null : introSeenPref.getValueString();
    boolean setup = quickSetup != null && !guest() && quickSetup.showAtStart(seen == null || seen.isEmpty());   // (the Guest has its welcome instead; Quick setup… stays on its Start Screen)
    // a new player or not, decided once: a computer that never showed the start-up page is a new install
    if (firstNewPref != null && (firstNewPref.getValueString() == null || firstNewPref.getValueString().isEmpty()))
      firstNewPref.setValue(seen == null || seen.isEmpty() ? "new" : "old");
    if (introSeenPref != null) introSeenPref.setValue(VERSION);
    // the 12 days alpha opens on the browser and its 12 Days window (Mark, 20 Dec 2026: "the start screen is an unneeded
    // distraction"); the Quick setup still comes first on a new install
    boolean show = (on || fresh || setup || guest()) && !(alpha() && alphaDays() != null && !setup);   // the Guest: its welcome every time (core GuestIntro)
    Runnable open = setup ? () -> showQuickSetup(true) : guest() ? () -> showGuestWelcome(this::showFront) : this::frontOrBrowser;
    // never left on the empty card: should the Start Screen fail to open, the scenario browser shows instead
    Runnable door = () -> { try { open.run(); } catch (RuntimeException | LinkageError e) { e.printStackTrace(); show("start"); } };   // (showStart and showGuestStart have made the card)
    // the alpha's notice first, once (Mark, 16 Nov 2026: accept to play, or quit); then the Quick setup on a new install,
    // then the front door
    if (guest() && TestReports.noticeNeeded()) {   // the Guest: its welcome first, then the test-report notice once, then the Start Screen
      SwingUtilities.invokeLater(() -> { try { showGuestWelcome(() -> TestReports.notice(GameModule.getGameModule().getPlayerWindow(), this::showFront)); } catch (RuntimeException | LinkageError e) { e.printStackTrace(); show("start"); } });
      return true;
    }
    // in the 12 Days trial the window waits for these screens: the notice, then the Quick setup's end, open it
    if (TestReports.noticeNeeded()) {
      Runnable after = show ? door : noStartScreen() ? this::alphaAtStart : null;
      alphaHeld = noStartScreen();
      SwingUtilities.invokeLater(() -> TestReports.notice(GameModule.getGameModule().getPlayerWindow(), after)); return show;
    }
    if (show) { alphaHeld = noStartScreen(); SwingUtilities.invokeLater(door); return true; }
    return false;
  }
  /** The Start Screen's words (core StartStrings: the game's translation, else English). */
  static String st(String key, Object... args) { return ccue.ui.StartStrings.t((k, x) -> I18n.t(k, x), key, args); }
  /** The Start Screen (core standards, "The Start Screen and About"; Mark, 26 Nov 2026: "separating a simplified About
   *  screen from the initial screen, and having an easy way to switch between that initial screen and the scenario
   *  browser / game start"; "just call it Start Screen"; inside the main window: "yes, good idea"): a card in the
   *  module's own window, where the scenario browser is, never a dialog. */
  JPanel frontCard;
  /** A newer version found by the start-up check (core ModuleUpdate), or null. */
  ccue.vassal.ModuleUpdate.Release newerRelease;
  boolean updateChecked;
  /** The build this module checks for updates (cc-ue-issues releases/versions.json). */
  static String updateBuild() { return GUEST ? "guest" : PUBLIC ? "public" : "full"; }
  /** Whether this build is released to the public, so Update this module and the start-up check are offered (Mark,
   *  26 Nov 2026: "for the time being - only the guest module will be released to the public"). */
  static boolean updatesPublished() { return GUEST; }
  /** A game arriving (opened, or from the server) leaves the Start Screen. */
  void closeFrontDoor() { if (frontCard != null && frontCard.isShowing()) show(game != null ? "game" : startCard != null ? "start" : "empty"); }
  /** Help › About and the Mac's About open the slim About; the start-up path opens the Start Screen. */
  void showAbout(boolean intro) { if (intro && !noStartScreen()) showFront(); else showAboutPage(); }
  /** The 12 days alpha shows no Start Screen by itself (Mark, 20 Dec 2026: "for 12 days, I don't want to see the normal
   *  start screen"): the module opens on the scenario browser, whose ‹ Start Screen button still leads there. */
  boolean noStartScreen() { return alpha() && alphaDays() != null; }
  /** Where the module goes by itself (after the Quick setup, at start-up): the Start Screen, or in the 12 days alpha the
   *  scenario browser. */
  void frontOrBrowser() { if (boxesFirst(this::frontOrBrowser)) return; if (!noStartScreen()) showFront(); else { if (game == null && startCard != null) show("start"); else browseFromFront(); alphaAtStart(); } }
  java.awt.image.BufferedImage aboutPicture() {
    // the stream closed once read (ImageIO.read does not close it): an archive stream left open holds the module file's
    // read lock, and VASSAL's quit then waited for ever to close the module (the exit hang, Rolica playtest, 13 Nov 2026)
    try (InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("images/about.png")) { return javax.imageio.ImageIO.read(in); }
    catch (IOException | RuntimeException ex) { return null; }
  }
  /** The slim About (core FrontDoor.about): the module, its version, Credits, Find a copy, Licence, Privacy. */
  void showAboutPage() {
    if (ccue.ui.OneWindow.front("ccn.about")) return;   // one window of each kind (core standards)
    java.awt.Window owner = GameModule.getGameModule().getPlayerWindow();
    ccue.ui.FrontDoor.AboutSpec a = new ccue.ui.FrontDoor.AboutSpec();
    a.t = I18n::t; a.title = aboutTitle(); a.name = MODULE_NAME;
    a.picture = aboutPicture(); a.pictureAreas = ccnue.ui.GmtBoxes.aboutAreas();   // each box opens its own GMT page
    // the Guest moniker (core "The Guest Module"), the full build's label for the testers, else the version
    a.versionLine = guest() ? I18n.t("ui.guest.title", VERSION) : !PUBLIC ? I18n.t("ui.about.fullBuild", VERSION) : "Ultimate Edition for Vassal \u00b7 v" + VERSION;
    // all About's words are here, readable, none in the picture (Mark, 12 Dec 2026: "rationalise why text is in the top
    // box"): what the module is and covers, then GMT's notice, once each
    a.line = st("about.line") + "<br><br>" + gmtNoticeHtml();   // no scope line (Mark, 13 Dec 2026: "drop that")
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.about.credits"), null, () -> showCredits(owner)));
    if (!guest()) a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.box.find"), null, () -> ccnue.ui.GmtBoxes.show(owner)));   // the Guest carries no box covers
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.module.menuLicence"), null, this::showLicence));
    a.closeLabel = I18n.t("ui.about.close");
    // VASSAL's logo and version, small, right-justified on the footer (core ModuleAbout; Mark, 20 Nov 2026)
    a.footerRight = ccue.vassal.ModuleAbout.vassalBadge(new Color(0x9aa4c0));
    JDialog d = ccue.ui.FrontDoor.about(owner, a);
    ccnue.ui.AboutLinks.apply(d);   // the policy's name clickable
    if (a.picture != null) ccnue.ui.AboutLinks.liftBoxes(d, a.pictureAreas, ccnue.ui.GmtBoxes.aboutLifts(), a.picture.getWidth());   // the box under the pointer comes to the front
    ccue.ui.OneWindow.track("ccn.about", d);
  }
  /** Shows the Start Screen in the module's window (built afresh, so its greyed verbs and update line are current). */
  void showFront() {
    TestReports.startUp();   // a game Vassal closed under last time: its report offered (once a session)
    GameModule gm = GameModule.getGameModule();
    boolean busy = game != null && game.phase() != Game.Phase.OVER;
    ccue.ui.FrontDoor.Spec s = new ccue.ui.FrontDoor.Spec();
    s.t = I18n::t; s.title = st("start.title"); s.name = MODULE_NAME;
    s.picture = aboutPicture(); s.pictureAreas = ccnue.ui.GmtBoxes.aboutAreas();
    s.versionLine = guest() ? I18n.t("ui.guest.title", VERSION) : !PUBLIC ? I18n.t("ui.about.fullBuild", VERSION) : null;   // else the picture carries it
    s.privacy = false;   // on About (Mark, 26 Nov 2026)
    if (!guest()) { s.whatsNew = whatsNew(); s.whatsNewLabel = I18n.t("ui.intro.whatsNew", VERSION); }
    if (newerRelease != null) { s.updateText = st("start.updateLine", newerRelease.version); s.updateLink = st("start.updateLink"); s.onUpdate = this::showUpdate; }
    s.busy = busy; s.busyTip = I18n.t("ui.intro.startBusy");
    // the verbs (core standards, "Starting up" and "The Start Screen and About"): Back to the game while one is in
    // progress; Browse scenarios (the default), Join a game, Open a file, Report a game, Learn
    if (busy) s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.backToGame"), st("start.backToGameTip"), () -> show("game")).always());
    // games on the server waiting for this player (Mark, 7 Dec 2026): first, and the default, when there are any
    java.util.List<String> waitingGames = ServerPlay.waiting;
    frontWaiting = waitingGames == null ? 0 : waitingGames.size();
    boolean anyWaiting = waitingGames != null && !waitingGames.isEmpty();
    if (anyWaiting) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t(waitingGames.size() == 1 ? "ui.server.waiting1" : "ui.server.waiting", waitingGames.size()),
        "<html>" + I18n.t("ui.server.waitingTip") + "<br>" + ServerPlay.waitingList() + "</html>", () -> server.chooseWaiting(holder)).always());
    boolean first = !busy && offerFirstBattle();
    String firstLabel = first ? I18n.t("ui.first.buttonStep", FirstBattle.suggested(lessonsDone(), knowsBoardGame())) : null;
    if (first) s.verbs.add(ccue.ui.FrontDoor.Action.staying(firstLabel, I18n.t("ui.first.buttonTip"), this::showFirstBattle));   // the First battle path: first, and the default, for a new player
    if (!guest()) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.intro.newGame"), I18n.t("ui.intro.newGameTip"), this::browseFromFront));
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.intro.join"), I18n.t("ui.intro.joinTip"), this::joinOnline));
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.intro.open"), I18n.t("ui.intro.openTip"), () -> openFile(holder)));
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.report"), st("start.reportTip"), () -> showReportDialog(null)).always());
    boolean lessons = !ccnue.engine.LessonGame.library().isEmpty();
    if (guest()) s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.intro.tutorial"), I18n.t(lessons ? "ui.intro.tutorialTip" : "ui.intro.tutorialSoon"), this::showTutorial).enabled(lessons).always());
    else s.verbs.add(new ccue.ui.FrontDoor.Action(I18n.t("ui.intro.learn"), I18n.t("ui.intro.learnTip"), (w, btn) -> {
      JPopupMenu m = new JPopupMenu();
      JMenuItem tut = new JMenuItem(I18n.t("ui.intro.tutorial")); tut.setEnabled(lessons); tut.setToolTipText(Tip.wrap(I18n.t(lessons ? "ui.intro.tutorialTip" : "ui.intro.tutorialSoon")));
      tut.addActionListener(ev -> showTutorial()); m.add(tut);
      JMenuItem video = new JMenuItem(I18n.t("ui.intro.howToPlay")); video.setEnabled(!HOW_TO_PLAY_URL.isEmpty()); video.setToolTipText(Tip.wrap(I18n.t(HOW_TO_PLAY_URL.isEmpty() ? "ui.intro.howToPlaySoon" : "ui.intro.howToPlayTip")));
      video.addActionListener(ev -> VASSAL.tools.BrowserSupport.openURL(HOW_TO_PLAY_URL)); m.add(video);
      m.show(btn, 0, btn.getHeight());
    }).always());
    s.defaultVerb = 0;   // Back to the game, games waiting for you, or Browse scenarios: whichever comes first
    // Quick setup…, About…, Quit (Quit only with no game in progress: the game's own close asks about saving)
    if (quickSetup != null) s.buttons.add(ccue.ui.FrontDoor.Action.staying(ccue.setup.SetupStrings.t((k, x) -> I18n.t(k, x), "setup.aboutButton"),
        ccue.setup.SetupStrings.t((k, x) -> I18n.t(k, x), "setup.aboutTip"), () -> showQuickSetup(true)));
    s.buttons.add(ccue.ui.FrontDoor.Action.staying(st("start.about"), st("start.aboutTip"), this::showAboutPage));
    if (!busy) s.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.intro.quit"), I18n.t("ui.intro.quitTip"), () -> {
      JFrame w = gm.getPlayerWindow(); w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)); }));
    // "Start at the scenario browser next time": the old "Don't display again" (Preferences › Game System has it too)
    s.intro = true; s.dontShowLabel = st("start.startAtBrowser");
    s.dontShow = showIntroPref != null && !Boolean.TRUE.equals(showIntroPref.getValue());
    s.onDontShow = v -> { if (showIntroPref != null) showIntroPref.setValue(!v); };
    if (frontCard != null) holder.remove(frontCard);
    frontCard = ccue.ui.FrontDoor.card(s, null);
    if (s.picture != null) ccnue.ui.AboutLinks.liftBoxes(frontCard, s.pictureAreas, ccnue.ui.GmtBoxes.aboutLifts(), s.picture.getWidth());   // the box under the pointer comes to the front, as on About
    holder.add(frontCard, "front");
    show("front");
    JButton def = ccue.ui.FrontDoor.defaultButton(frontCard);
    if (def != null) { gm.getPlayerWindow().getRootPane().setDefaultButton(def); SwingUtilities.invokeLater(def::requestFocusInWindow); }
    if (first) {
      FirstBattle.goldFrame(frontCard, firstLabel);   // Start here outlined in gold (Mark, 15 Dec 2026)
      // it opens by itself once, after the Quick setup of a new install (or once as a new player from Tools)
      boolean auto = firstPreviewOpen || !on(firstOpenedPref, false);
      if (auto) { firstPreviewOpen = false; if (firstOpenedPref != null) firstOpenedPref.setValue(Boolean.TRUE); SwingUtilities.invokeLater(() -> { if (frontCard != null && frontCard.isShowing()) showFirstBattle(); }); }
    }
    checkForUpdate();
    checkServerGames();
    alphaAtStart();
  }
  /** The alpha's check at start, once a session, from the first page shown: in the 12 Days trial the 12 Days window,
   *  which opens proceedings at every start (Mark, 20 Dec 2026: "it is the main dashboard for the user during this
   *  exercise"; 0.1.452 to 0.1.455 asked it only from the Start Screen, which the trial no longer shows). */
  void alphaAtStart() {
    if (!alpha() || alphaChecked || GraphicsEnvironment.isHeadless()) return;
    if (boxesFirst(this::alphaAtStart)) return;
    alphaChecked = true; ccue.vassal.AlphaDays d = alphaDays();   // the days calendar known to core before it asks
    new Thread(CCNUEModule::alphaLessonsFetch, "ccnue-alpha-lesson-texts").start();
    if (d != null && !alphaPending().isEmpty()) new Thread(() -> alphaSendPending(d), "ccnue-alpha-games").start();   // finished games not counted yet
    Runnable open = () -> ccue.vassal.AlphaAccess.checkAtStart("CCNue", GameModule.getGameModule().getPlayerWindow(), (k, x) -> I18n.t(k, x), this::alphaChanged);
    // the trial's lessons done on this computer but not counted by the server (sent while offline, or from an earlier
    // build) are told again first, so the 12 Days window shows them (Mark, 20 Dec 2026: "I did movement lesson but it
    // didn't catch on that I'd completed it")
    java.util.List<String> again = new java.util.ArrayList<>();
    ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
    boolean counted = st != null && !st.steps.isEmpty() && st.steps.get(0).done;
    List<String> onServer = serverLessons(st);
    // a service that keeps every lesson (0.6.43) is told each lesson done here that it does not hold yet, those done
    // before it kept them too, so they are ticked on any computer (#ccnue, Allan, 23 Dec 2026)
    if (d != null && onServer != null) { alphaLessonsTold = true; for (String id : lessonsDone()) if (!onServer.contains(id) && id.matches("[a-z0-9][a-z0-9-]{0,39}") && again.size() < 150) again.add(id); }
    else if (d != null && !counted) for (String id : lessonsDone()) if (ALPHA_LESSONS.contains(id)) again.add(id);
    if (again.isEmpty()) { open.run(); return; }
    new Thread(() -> {
      for (String id : again) try { d.lessonDone(ccue.vassal.DiceService.url, ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current()), id); }
        catch (Exception e) { LOG.info("CCNue: alpha: lesson " + id + " not told again: " + e.getMessage()); if (e instanceof ccue.vassal.DiceService.Refused) break; }
      SwingUtilities.invokeLater(open);
    }, "ccnue-alpha-lessons").start();
  }
  /** Games on the server waiting for this player: asked when the Start Screen or the browser shows (at most every two
   *  minutes); the Start Screen is redrawn with them, and the first time a session the chat says so too. */
  boolean waitingAnnounced; javax.swing.Timer waitingTimer;
  /** The count the Start Screen's "Your move" button shows. */
  int frontWaiting;
  void checkServerGames() {
    if (GraphicsEnvironment.isHeadless()) return;
    if (waitingTimer == null) {   // and every five minutes while Vassal runs, so the Dock count stays true during a game
      waitingTimer = new javax.swing.Timer(300_000, e -> { ServerPlay.checkedAt = 0; checkServerGames(); });
      waitingTimer.start();
    }
    if (System.currentTimeMillis() - ServerPlay.checkedAt < 120_000) return;
    ServerPlay.checkedAt = System.currentTimeMillis();
    ServerPlay.checkWaiting(() -> {
      java.util.List<String> w = ServerPlay.waiting;
      ServerPlay.badge(GameModule.getGameModule().getPlayerWindow());   // the count on the Dock icon, as Mail's
      // the scenario browser too: closing a game comes back to it, not to the Start Screen (Mark, 7 Dec 2026)
      boolean any = w != null && !w.isEmpty();
      ccnue.ui.ScenarioBrowser.setWaiting(any ? I18n.t(w.size() == 1 ? "ui.server.waiting1" : "ui.server.waiting", w.size()) : null,
          any ? "<html>" + I18n.t("ui.server.waitingTip") + "<br>" + ServerPlay.waitingList() + "</html>" : null, () -> server.chooseWaiting(holder));
      if (frontCard != null && frontCard.isShowing() && frontWaiting != (w == null ? 0 : w.size())) showFront();
      if (guest() && startCard != null && startCard.isShowing() && frontWaiting != (w == null ? 0 : w.size())) showGuestStart();   // the button and the Dock count agree
      if (w == null || w.isEmpty()) return;
      if (!waitingAnnounced) { waitingAnnounced = true; GameModule.getGameModule().warn(I18n.t(w.size() == 1 ? "ui.server.waitingChat1" : "ui.server.waitingChat", w.size())); }
    });
  }
  /** Browse scenarios: the browser (VASSAL's new game first when none is set up, so it is logged and saved). */
  void browseFromFront() {
    GameModule.getGameModule().getPlayerWindow().getRootPane().setDefaultButton(null);
    if (game != null) { show("game"); return; }
    GameState gs = GameModule.getGameModule().getGameState();
    if (!gs.isGameStarted()) gs.setup(true); else if (startCard != null) show("start"); else showStart();
  }
  /** The browser on the start card now, so that a scenario preset after it was built (the 12 Days window's Play) is taken. */
  ScenarioBrowser startBrowser;
  /** The button at the browser's top left and on the toolbar: back to the Start Screen. */
  JComponent backToFront() { return ccue.ui.FrontDoor.backButton(st("start.back"), st("start.backTip"), this::showFront); }
  /** The start-up check for a newer version (core ModuleUpdate; on by default, Preferences › Game System), once a session. */
  VASSAL.configure.BooleanConfigurer updateCheckPref;
  static final String DOCK_NAME_PREF = "ccnue.DOCK_NAME";
  void checkForUpdate() {
    if (updateChecked || GraphicsEnvironment.isHeadless() || !updatesPublished()) return;
    updateChecked = true;
    if (updateCheckPref != null && !Boolean.TRUE.equals(updateCheckPref.getValue())) return;
    ccue.vassal.ModuleUpdate.checkAtStart("ccn", updateBuild(), VERSION, r -> { newerRelease = r; if (frontCard != null && frontCard.isShowing()) showFront(); });
  }
  /** Report a game (core ReportDialog; ReportGame). */
  void showReportDialog(ccue.ui.ReportDialog.Source pre) { ReportGame.show(this, pre); }
  /** Help › Update this module… (core ModuleUpdate; Mark, 26 Nov 2026). */
  void showUpdate() {
    ccue.vassal.ModuleUpdate.showDialog(GameModule.getGameModule().getPlayerWindow(), "ccn", updateBuild(), VERSION, newerRelease, (k, x) -> I18n.t(k, x));
  }
  /** The Guest's start card (it has no scenario browser): what it is, and Join a game, Open a file and the Tutorial. */
  void showGuestStart() {
    if (startCard != null) holder.remove(startCard);
    startCard = new JPanel(new GridBagLayout());
    startCard.setBackground(new Color(0x2f3b2a));
    JPanel box = new JPanel(); box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS)); box.setOpaque(false);
    Color fg = new Color(0xf2ead8), gold = new Color(0xe8c870);
    JLabel t = new JLabel(I18n.t("ui.guest.title", VERSION)); t.setForeground(gold); t.setFont(t.getFont().deriveFont(Font.BOLD, 20f)); t.setAlignmentX(0.5f);
    JLabel l = new JLabel("<html><body style='width:460px;text-align:center'>" + I18n.t("ui.guest.line") + "</body></html>"); l.setForeground(fg); l.setFont(l.getFont().deriveFont(14f)); l.setAlignmentX(0.5f);
    JPanel verbs = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8)); verbs.setOpaque(false); verbs.setAlignmentX(0.5f);
    boolean lessons = !ccnue.engine.LessonGame.library().isEmpty();
    JButton join = new ccue.ui.ReadableButton(I18n.t("ui.intro.join")), open = new ccue.ui.ReadableButton(I18n.t("ui.intro.open")), tut = new ccue.ui.ReadableButton(I18n.t("ui.intro.tutorial"));
    join.setToolTipText(Tip.wrap(I18n.t("ui.intro.joinTip"))); open.setToolTipText(Tip.wrap(I18n.t("ui.intro.openTip")));
    ccue.ui.FrontDoor.available(tut, lessons, null); tut.setToolTipText(Tip.wrap(I18n.t(lessons ? "ui.intro.tutorialTip" : "ui.intro.tutorialSoon")));
    join.addActionListener(e -> joinOnline()); open.addActionListener(e -> openFile(holder)); tut.addActionListener(e -> showTutorial());
    // turn-based games a full module began (Mark, 8 Dec 2026): "Your move: N" when some wait for this player
    java.util.List<String> waitingGames = ServerPlay.waiting; int nw = waitingGames == null ? 0 : waitingGames.size(); frontWaiting = nw;
    JButton turns = new ccue.ui.ReadableButton(nw == 0 ? I18n.t("ui.server.menu") : I18n.t(nw == 1 ? "ui.server.waiting1" : "ui.server.waiting", nw));
    turns.setToolTipText(Tip.wrap(I18n.t("ui.server.menuTip")));
    turns.addActionListener(e -> { if (nw > 0) server.chooseWaiting(holder); else server.choose(GameModule.getGameModule().getPlayerWindow()); });
    for (JButton b : new JButton[] { turns, join, open, tut }) { b.setFont(b.getFont().deriveFont(Font.BOLD, 15f)); b.setMargin(new Insets(6, 16, 6, 16)); verbs.add(b); }
    box.add(t); box.add(Box.createVerticalStrut(10)); box.add(l); box.add(Box.createVerticalStrut(14)); box.add(verbs);
    GridBagConstraints bc = new GridBagConstraints(); bc.gridy = 0; bc.anchor = GridBagConstraints.NORTHWEST; bc.weightx = 1; bc.insets = new Insets(8, 10, 0, 10);
    startCard.add(backToFront(), bc);   // ‹ Start Screen (core standards)
    GridBagConstraints xc = new GridBagConstraints(); xc.gridy = 1; xc.weighty = 1;
    startCard.add(box, xc);
    holder.add(startCard, "start");
    show(maybeShowIntro() ? "empty" : "start");
  }
  /** A Fair Play game has been started on this computer (privacy notice, #488): the note under Start Game is shown until then. */
  static final String FAIR_PLAY_NOTED = "fairPlayStarted";
  static boolean fairPlayNoteNeeded() { return !"yes".equals(java.util.prefs.Preferences.userRoot().node("ccnue/privacy").get(FAIR_PLAY_NOTED, "")); }
  static void fairPlayStarted() { try { java.util.prefs.Preferences.userRoot().node("ccnue/privacy").put(FAIR_PLAY_NOTED, "yes"); } catch (RuntimeException ignored) { } }
  /** The lessons finished on this computer (a hidden preference: the ticks on the course list). */
  VASSAL.configure.StringConfigurer lessonsDonePref;
  VASSAL.configure.BooleanConfigurer firstDonePref, firstHintsPref, firstNeverPref;
  static boolean on(VASSAL.configure.BooleanConfigurer c, boolean dflt) { return c == null ? dflt : Boolean.TRUE.equals(c.getValue()); }
  /** The Start Screen offers Start here (FirstBattle): full builds with a computer opponent, the new look (never to a
   *  player who chose the v4 or v5 look: Mark, 13 Dec 2026), until a battle against Bernabot is finished or the player
   *  says not to show it again. */
  boolean offerFirstBattle() {
    if (guest() || PUBLIC || FirstBattle.starters(allTexts()).isEmpty()) return false;
    if (firstPreview) return true;   // Tools › Start here as a new player: this session only, nothing saved
    // only a new player (Mark, 15 Dec 2026, option A: "never shown to players who already have games")
    return firstNewPref != null && "new".equals(firstNewPref.getValueString())
        && storedStyle() == 2 && !on(firstDonePref, false) && !on(firstNeverPref, false);
  }
  VASSAL.configure.StringConfigurer firstNewPref; VASSAL.configure.BooleanConfigurer firstOpenedPref;
  /** Tools › Start here as a new player: the Start Screen as a new player sees it, this session only; and Start here opening by itself once. */
  boolean firstPreview, firstPreviewOpen;
  void previewFirstBattle() { firstPreview = true; firstPreviewOpen = true; showFront(); }
  Set<String> lessonsDone() {
    Set<String> done = new TreeSet<>();
    String v = lessonsDonePref == null ? null : lessonsDonePref.getValueString();
    if (v != null) for (String x : v.split(",")) if (!x.trim().isEmpty()) done.add(x.trim());
    return done;
  }
  /** The lessons done, as the lessons list ticks them: this computer's record and, in the days alpha, what the service
   *  counted (a battle no longer asks for a lesson the list shows as done). */
  Set<String> lessonsDoneAll() { Set<String> d = lessonsDone(); d.addAll(alphaLessonsDoneOnServer()); return d; }
  boolean knowsBoardGame() {
    try { return new QuickSetupCcn(this).read().experience == ccue.setup.Profile.Experience.BOARD_GAME; } catch (RuntimeException e) { return false; }
  }
  void showFirstBattle() {
    FirstBattle.Host h = new FirstBattle.Host();
    h.knowsBoardGame = knowsBoardGame();
    h.lessonsDone = lessonsDone();
    h.scenarioTexts = allTexts();
    h.openCourse = this::showTutorial;
    h.play = code -> {
      ScenarioBrowser.presetFirstBattle(code);
      if (startCard != null) { holder.remove(startCard); startCard = null; }   // a fresh browser takes the preset
      browseFromFront();
      if (startCard == null && GameModule.getGameModule().getGameState().isGameStarted()) showStart();
    };
    h.hintsOn = () -> on(firstHintsPref, true);
    h.setHints = x -> { if (firstHintsPref != null) firstHintsPref.setValue(x); if (!x) FirstBattle.closeHints(); };
    h.never = () -> { if (firstNeverPref != null) firstNeverPref.setValue(Boolean.TRUE); firstPreview = false; showFront(); };
    FirstBattle.show(GameModule.getGameModule().getPlayerWindow(), h);
  }
  /** Five times a second (aiTimer): the first battles' hint window, when one is wanted. */
  void watchFirstBattle() {
    if (PUBLIC || guest() || on(firstDonePref, false)) return;
    if (!firstPreview && (firstNewPref == null || !"new".equals(firstNewPref.getValueString()))) return;   // a new player's (option A, 15 Dec 2026)
    Side ai = aiSide();
    // a battle against Bernabot played to its end: Start here and the hints have done their job (hints shown or not)
    if (game != null && game.phase() == Game.Phase.OVER && ai != null && mySide() == ai.other() && !replayingLog()) {
      if (firstDonePref != null) firstDonePref.setValue(Boolean.TRUE);
      return;
    }
    if (!on(firstHintsPref, true) || storedStyle() != 2) return;
    if (FirstBattle.currentGame == null) { FirstBattle.currentGame = () -> game; FirstBattle.mySide = this::mySide; }
    FirstBattle.watch(GameModule.getGameModule().getPlayerWindow(), panel != null && holder.isShowing() && panel.isShowing() ? game : null, mySide(),
        ai != null && mySide() == ai.other() && !replayingLog(), true,
        () -> { if (firstDonePref != null) firstDonePref.setValue(Boolean.TRUE); },
        () -> { if (firstHintsPref != null) firstHintsPref.setValue(Boolean.FALSE); });
  }
  void showTutorial() { showTutorial(null); }
  /** The tutorial; with a course ("base", "module") its first lesson not yet done starts at once (Start here). */
  void showTutorial(String course) {
    // the module course: a step may ask for the Start Screen, the scenario browser, the Quick setup or About
    // a lesson's "keep:" tick box (Mark, 22 Dec 2026: "maybe the lesson gives them a chance to leave it at red"): the
    // player's own choice, kept for every game (the one place a lesson writes a setting)
    LessonWindow.keeper = (o, v) -> { VASSAL.configure.BooleanConfigurer c = optCfgs.get(o); if (c != null) { c.setValue(v); savePrefs(); } };
    LessonWindow.opener = what -> {
      switch (what) {
        case "front": showFront(); break;
        // a lesson's browser starts with no search or filter left from before (Mark, 20 Dec 2026: "I was still filtering
        // on Rolica when I moved on to try the next lesson")
        case "browser": case "browser.reset": browseFromFront(); SwingUtilities.invokeLater(ccnue.ui.ScenarioBrowser::tutorialReset); break;
        case "setup": showQuickSetup(false); break;
        case "about": showAboutPage(); break;
        case "game": if (game != null) show("game"); break;
        default:
      }
    };
    Set<String> done = new TreeSet<>();
    String v = lessonsDonePref == null ? null : lessonsDonePref.getValueString();
    if (v != null) for (String x : v.split(",")) if (!x.trim().isEmpty()) done.add(x.trim());
    done.addAll(alphaLessonsDoneOnServer());
    LessonWindow.showCourses(GameModule.getGameModule().getPlayerWindow(), done, id -> { done.add(id); if (lessonsDonePref != null) lessonsDonePref.setValue(String.join(",", done)); alphaLessonDone(id); }, course,
        course == null ? null : () -> { if (offerFirstBattle()) showFirstBattle(); });   // from Start here: back to it, the step ticked
  }
  /**
   * The training path (Mark, 20 Dec 2026; ccnue.ui.Training): a battle that uses what the player has not yet learned
   * (the GMT deck, an army's own rules, EPIC or Grand Battles) offers those lessons first. The alpha asks for them; a
   * full build lets the player play anyway. True: start the battle.
   */
  boolean trainedFor(String text, ScenarioBrowser b) {
    if (guest() || GraphicsEnvironment.isHeadless()) return true;
    Scenario sc; try { sc = Scenario.parse(text); } catch (RuntimeException e) { return true; }
    Set<String> opts = new TreeSet<>(); if (b != null) { opts.addAll(b.chosenOptions()); if (b.updatedFacesChosen()) opts.add("UPDATED_FACES"); }
    java.util.List<String> miss = ccnue.ui.Training.missing(sc, b != null && b.gmtDeckChosen(), opts,
        alphaDays() == null ? java.util.Collections.emptyList() : ALPHA_DAY_LESSONS.getOrDefault(sc.code, java.util.Collections.emptyList()), lessonsDoneAll());
    if (miss.isEmpty()) return true;
    boolean must = alpha();
    StringBuilder html = new StringBuilder("<html><body style='width:420px'><p>").append(I18n.t(must ? "ui.train.intro" : "ui.train.introFull")).append("</p><ul>");
    for (String id : miss) html.append("<li>").append(ccnue.ui.Training.title(id).replace("&", "&amp;").replace("<", "&lt;")).append("</li>");
    html.append("</ul></body></html>");
    JDialog d = new JDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.train.title"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel p = new JPanel(new BorderLayout(10, 10)); p.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
    p.add(new JLabel(html.toString()), BorderLayout.CENTER);
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    int[] pick = { 0 };
    JButton take = new ccue.ui.ReadableButton(I18n.t("ui.train.take")), anyway = new ccue.ui.ReadableButton(I18n.t("ui.train.anyway")), later = new ccue.ui.ReadableButton(I18n.t("ui.train.later"));
    take.addActionListener(e -> { pick[0] = 1; d.dispose(); }); anyway.addActionListener(e -> { pick[0] = 2; d.dispose(); }); later.addActionListener(e -> d.dispose());
    bs.add(take); if (!must) bs.add(anyway); bs.add(later);
    p.add(bs, BorderLayout.SOUTH); d.setContentPane(p); d.getRootPane().setDefaultButton(take);
    d.pack(); d.setLocationRelativeTo(GameModule.getGameModule().getPlayerWindow()); d.setVisible(true);
    if (pick[0] == 1) SwingUtilities.invokeLater(() -> showTutorial(String.join(",", miss)));
    return pick[0] == 2;
  }
  VASSAL.configure.BooleanConfigurer boxesExemptPref, boxesAsNewPref;
  /** Set up before the boxes question (a registered tester), unless a test copy is told to act as a new player. */
  boolean boxesExempt() {
    if (boxesAsNewPref != null && Boolean.TRUE.equals(boxesAsNewPref.getValue())) return false;
    return boxesExemptPref != null && Boolean.TRUE.equals(boxesExemptPref.getValue());
  }
  boolean boxesAskedThisRun;
  /** The boxes question on its own, once a start, until it is answered (Mark, 24 Dec 2026: "This will need to be part
   *  of the setup"): a player whose Quick setup came before it, or who skipped the setup. {@code then} runs after. */
  boolean boxesFirst(Runnable then) {
    if (boxesAskedThisRun || quickSetup == null || guest() || GraphicsEnvironment.isHeadless()) return false;
    // a player set up before the question (a registered tester) is asked only in Quick setup… (Mark, 24 Dec 2026: "testers
    // only get asked if they go back into quick setup"), and nothing is locked for them meanwhile
    if (boxesExempt()) { LOG.info("CCNue: boxes: not asked at start (set up before the question)"); return false; }
    QuickSetupCcn g = new QuickSetupCcn(this);
    // a test copy acting as a new player's computer is asked whether or not its Quick setup was answered before (Mark,
    // 24 Dec 2026, testing 0.1.506-test: the 12 Days window opened and the question never came)
    boolean asNew = boxesAsNewPref != null && Boolean.TRUE.equals(boxesAsNewPref.getValue());
    boolean ask = asNew ? !g.boxes().isEmpty() && !quickSetup.stored().ownedAsked : quickSetup.askBoxesAtStart(g);
    LOG.info("CCNue: boxes: " + (ask ? "asked at start" : "not asked at start") + (asNew ? " (test copy as a new player)" : "")
        + " answered=" + quickSetup.answered() + " boxesAsked=" + quickSetup.stored().ownedAsked);
    if (!ask) return false;
    boxesAskedThisRun = true;
    quickSetup.askBoxes(GameModule.getGameModule().getPlayerWindow(), g, o -> { alphaBoxesSend(o); SwingUtilities.invokeLater(then); });
    return true;
  }
  /** In the 12 Days, the boxes may be changed until the end of Christmas Day on this computer's clock; an answer not yet
   *  given may still be given (Mark, 24 Dec 2026: "only amendable up to the end of xmas day, local time"). */
  boolean boxesFixed() { return boxesNextChange() != null; }
  /**
   * The first day the boxes answer may change again, or null when it may change now (a first answer always may). In the
   * 12 Days it is fixed from the end of Christmas Day until Twelfth Night is over (Mark, 24 Dec 2026); otherwise free
   * (Mark, 25 Dec 2026: "Dont bother and dont impose a restriction"). The service's word first (its clock, the player's
   * first time zone; fairplay 0.6.64 boxesNext), else this computer's dates ({@link #boxesNext}).
   */
  java.time.LocalDate boxesNextChange() {
    if (quickSetup == null || quickSetup.owned() == null || !alpha() || ALPHA_START == null) return null;
    ccue.vassal.AlphaDays ad = alphaDays(); ccue.vassal.AlphaDays.Status st = ad == null ? null : ad.last();
    if (st != null && st.json != null) {
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"boxesNext\"\\s*:\\s*(null|\"(\\d{4}-\\d\\d-\\d\\d)\")").matcher(st.json);
      if (m.find()) {
        java.time.LocalDate next = m.group(2) == null ? null : java.time.LocalDate.parse(m.group(2));
        return next == null || !java.time.LocalDate.now().isBefore(next) ? null : next;   // past it here, the service's next status agrees
      }
    }
    return boxesNext(ALPHA_START, java.time.LocalDate.now());
  }
  /** The 12 Days rule on this computer's dates: fixed from start + 2 (the day after Christmas Day) until start + 13
   *  (6 January, Twelfth Night over); null (a change may be made) before and after. */
  static java.time.LocalDate boxesNext(java.time.LocalDate start, java.time.LocalDate today) {
    if (start == null || today.isBefore(start.plusDays(2))) return null;
    java.time.LocalDate reopen = start.plusDays(13);
    return today.isBefore(reopen) ? reopen : null;
  }
  /** A day for the boxes notes, in the module's language ("6 January 2027"). */
  static String boxesDay(java.time.LocalDate d) {
    String l = I18n.language();
    return d.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).withLocale(l == null || l.isEmpty() || l.startsWith("en") ? java.util.Locale.UK : java.util.Locale.forLanguageTag(l)));
  }
  /** The game's words for core's Quick setup: in the 12 Days the boxes note says until when the answer may change. */
  static String setupText(String key, Object... args) {
    // the 12 Days' own question (Mark, 24 Dec 2026: "ask people to answer accurately ... emphasising that playing with
    // others is still possible and that owners of the base game will still get a playable scenario each day")
    if ("setup.boxes.text".equals(key) && alpha() && ALPHA_START != null) return I18n.t("ui.boxes.textAlpha");
    if ("setup.boxes.note".equals(key)) {
      CCNUEModule m = getInstance();
      java.time.LocalDate next = m == null ? null : m.boxesNextChange();
      boolean xmas = alpha() && ALPHA_START != null && java.time.LocalDate.now().isBefore(ALPHA_START.plusDays(13));   // until Twelfth Night is over
      if (xmas) return next != null ? I18n.t("ui.boxes.noteFixed", boxesDay(next)) : I18n.t("ui.boxes.noteAlpha");
      if (alpha() && ALPHA_START != null) return I18n.t("ui.boxes.noteAny");   // after Twelfth Night: any time, still on the service
    }
    return I18n.t(key, args);
  }
  /** Community battles open to everyone whatever boxes they own: false (Mark, 24 Dec 2026, asked whether they stay open:
   *  "I guess not"). One switch, should that change. */
  static final boolean COMMUNITY_OPEN = false;
  /**
   * GMT asks that at least one player in each game owns the game (Mark, 24 Dec 2026: "One player"). A battle played alone
   * (solo or against Bernabotte) needs the player's own boxes (Scenario.boxesMissing: units, arrivals, terrain, the GMT
   * deck, EPIC and Grand Battles); against a person nothing is asked (either player's copy will do). Lessons never ask.
   * Never locked: a player who set the module up before the question (BOXES_EXEMPT), or one with early access to the 12
   * Days by a code. Not answered yet: the question comes now, so skipping it gains nothing (Mark, 24 Dec 2026: "We do not
   * want to punish people who do answer"). True: start the battle.
   */
  /** What starting a battle does about the boxes: "play", "ask" (the question first: never answered) or "lock". Played
   *  with a person, by a player set up before the question (exempt) or with early access by a code: play. */
  /** A battle starts once the boxes allow it, then the lessons: the lessons are never asked for while the boxes lock it. */
  static boolean mayStart(java.util.function.BooleanSupplier boxes, java.util.function.BooleanSupplier lessons) { return boxes.getAsBoolean() && lessons.getAsBoolean(); }
  static String boxesDecision(boolean alone, boolean exempt, boolean early, Scenario sc, Set<Integer> owned, boolean gmt) {
    if (!alone || exempt || early || (COMMUNITY_OPEN && !sc.official)) return "play";
    if (sc.boxesMissing(owned == null ? java.util.Collections.singleton(0) : owned, gmt).isEmpty()) return "play";
    return owned == null ? "ask" : "lock";
  }
  /** Decided once, on the first start of a build with the boxes question: a Quick setup answered (or skipped) before it,
   *  with no boxes answer, is a player set up before the question (a registered tester), never locked out. */
  static boolean exemptAtFirstStart(boolean answered, Set<Integer> owned) { return answered && owned == null; }
  boolean ownsBoxesFor(String text, ScenarioBrowser b) {
    if (guest() || GraphicsEnvironment.isHeadless() || quickSetup == null || b == null) return true;
    ccue.vassal.AlphaDays ad = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = ad == null ? null : ad.last();
    Scenario sc; try { sc = Scenario.parse(text); } catch (RuntimeException e) { return true; }
    boolean gmt = b.gmtDeckChosen();
    Set<Integer> owned = quickSetup.owned();
    String how = boxesDecision(b.playsSolo(), boxesExempt(), st != null && st.earlyUpTo > 0 && !(boxesAsNewPref != null && Boolean.TRUE.equals(boxesAsNewPref.getValue())), sc, owned, gmt);
    if ("play".equals(how)) return true;
    java.util.SortedSet<Integer> miss = sc.boxesMissing(owned == null ? java.util.Collections.singleton(0) : owned, gmt);
    java.awt.Window w = GameModule.getGameModule().getPlayerWindow();
    if ("ask".equals(how)) {   // never asked: ask now, then try the battle again
      quickSetup.askBoxes(w, new QuickSetupCcn(this), o -> { alphaBoxesSend(o); if (o != null) SwingUtilities.invokeLater(b::pressStart); });
      return false;
    }
    StringBuilder html = new StringBuilder("<html><body style='width:420px'><p>").append(I18n.t("ui.boxes.lockIntro")).append("</p><ul>");
    for (int i : miss) html.append("<li>").append(ccnue.ui.GmtBoxes.title(i).replace("&", "&amp;").replace("<", "&lt;")).append("</li>");
    html.append("</ul>");
    // only the GMT deck missing: say the base deck opens it (the deck chosen, not the battle, needs Expansion #5)
    if (gmt && !sc.boxesNeeded(false).contains(5) && sc.boxesMissing(owned == null ? java.util.Collections.singleton(0) : owned, false).isEmpty())
      html.append("<p>").append(I18n.t("ui.boxes.baseDeck")).append("</p>");
    html.append("<p>").append(I18n.t("ui.boxes.lockPerson")).append("</p>");
    java.time.LocalDate nextChange = boxesNextChange();   // once a month: when "Change my boxes…" comes back
    if (nextChange != null) html.append("<p>").append(I18n.t("ui.boxes.nextChange", boxesDay(nextChange))).append("</p>");
    html.append("</body></html>");
    JDialog d = new JDialog(w, I18n.t("ui.boxes.lockTitle"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel p = new JPanel(new BorderLayout(10, 10)); p.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
    p.add(new JLabel(html.toString()), BorderLayout.CENTER);
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    int[] pick = { 0 };
    JButton find = new ccue.ui.ReadableButton(I18n.t("ui.boxes.find")), change = new ccue.ui.ReadableButton(I18n.t("ui.boxes.change")), close = new ccue.ui.ReadableButton(I18n.t("ui.boxes.close"));
    find.addActionListener(e -> ccnue.ui.GmtBoxes.show(find));
    change.addActionListener(e -> { pick[0] = 1; d.dispose(); }); close.addActionListener(e -> d.dispose());
    bs.add(find); if (!boxesFixed()) bs.add(change); bs.add(close);
    p.add(bs, BorderLayout.SOUTH); d.setContentPane(p); d.getRootPane().setDefaultButton(close);
    d.pack(); d.setLocationRelativeTo(w); d.setVisible(true);
    if (pick[0] == 1) quickSetup.askBoxes(w, new QuickSetupCcn(this), o -> { alphaBoxesSend(o); if (o != null && sc.boxesMissing(o, gmt).isEmpty()) SwingUtilities.invokeLater(b::pressStart); });
    return false;
  }
  /** What's new: this version's change log entry, then the earlier ones newest first (CHANGELOG.txt in the module), or null. */
  String whatsNew() {
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("CHANGELOG.txt")) {
      // this version first, then every earlier one, newest first (Mark, 20 Nov 2026; core standards)
      return ccue.ui.FrontDoor.whatsNewAll(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), VERSION);
    } catch (Exception e) { return null; }
  }
  /** The credits (About › Credits): the game, the module, the art, the portraits and the Community scenarios' designers. */
  void showCredits(java.awt.Window owner) {
    Set<String> designers = new TreeSet<>();
    for (String t : scenarios().values()) { try { Scenario sc = Scenario.parse(t); if (!sc.official && !sc.designer.isEmpty()) designers.add(sc.designer); } catch (RuntimeException e) { } }
    // the credits (Mark, 13 Nov 2026): the Ultimate Edition's own, its play-testers first; then the CCN VASSAL module v5,
    // which it is built on, with that module's people and play-testers; on the About page's colours, rolling up when
    // taller than the window (ScrollingCredits)
    StringBuilder b = new StringBuilder();
    b.append("<h1>Commands &amp; Colors: Napoleonics</h1>");
    b.append("<p class='sub'>Game design: Richard Borg &middot; Published by GMT Games, LLC</p>");
    {
    b.append("<h2>Ultimate Edition for Vassal</h2>");
    b.append("<p class='names'>Module: Mark Benson, with Claude</p>");
    b.append("<h2>Ultimate Edition play-testing</h2>");
    b.append("<p class='names'>").append(twoUp("Allan Blackwell", "Marc Gliddon", "Lars-Peder Jensen", "Nick Parry")).append("</p>");   // (Mark, 16 Nov 2026: two to a line; Allan and Marc, 24 Dec 2026)
    // the computer opponent and the sources its play draws on (Mark, 13 Nov 2026: credit them with every bot change)
    if (!PUBLIC) {   // the public build has no computer opponent
    b.append("<h2>Computer opponent</h2>");
    b.append("<p class='names'>Design &amp; development: Claude (Anthropic), directed by Mark Benson<br>Tactical guidance: Mark Benson</p>");
    b.append("<p class='sub'>Strategy sources: Minakami Yuki, Commands &amp; Colors Napoleonics strategy and tactics videos (YouTube) &middot; "
        + "Dom Rougier, &ldquo;Why Attack?&rdquo; and &ldquo;The burden of attack&rdquo; (BoardGameGeek) &middot; "
        + "the BoardGameGeek CCN Strategy forum (Angelus Seniores, John R, Guillaume Gleize and others) &middot; "
        + "the Commands &amp; Colors Discord &middot; the commandsandcolors.net community, and the players of its "
        + "tournaments, whose game logs the computer opponent was measured against</p>");
    }
    b.append("<hr>");
    // CCN UE is built on the rules logic and interface design of the CCN VASSAL module v5: its credits still apply (Mark,
    // 11 Nov 2026; "Credits CCN-Vassal v5.pdf" in v5.1.0 beta18)
    }
    b.append("<h2>Built on the CCN Vassal module, version 5</h2>");
    b.append("<p class='sub'>The Ultimate Edition takes its rules logic and its interface design from version 5.</p>");
    b.append("<p class='names'>Module design &amp; development: Mark Benson<br>commandsandcolors.net integration &amp; v5 game piece graphics: Alessandro Crespi<br>Scenario Browser: Bart de Groot</p>");
    b.append("<h2>Version 5 play-testing &amp; creative input</h2>");
    b.append("<p class='names'>Marianne Benson &middot; Alessandro Crespi &middot; Paul Evans &middot; "
        + "Jim Fardette &middot; Jarib Flores &middot; Guillaume Gleize &middot; Marc Gliddon &middot; Vince Hughes &middot; Lars-Peder Jensen &middot; "
        + "Josh Kelso &middot; Thomas Kenny &middot; Richard Levell &middot; Grant Linneberg &middot; Torbj&ouml;rn Lundberg &middot; Dorian M &middot; "
        + "Mark McGilchrist &middot; Minakami Yuki &middot; Nick Parry &middot; Robin Reeves &middot; Bill Simoni &middot; Stephen Thompson &middot; "
        + "Paul Tomlinson &middot; Renaud Verlaque</p>");
    b.append("<p class='note'>&hellip;and everyone who has used the beta modules and earlier versions. Thank you!</p>");
    b.append("<h2>Earlier versions</h2>");
    b.append("<p class='names'>Version 3 module design &amp; development: Michel Dippel</p>");
    b.append("<p class='sub'>The Vassal development team, for Vassal, the platform this module runs on.</p>");
    b.append("<hr>");
    b.append("<h2>Art</h2><p class='sub'>Game and box art &copy; GMT Games, used with GMT&rsquo;s permission for Vassal modules.</p>");
    b.append("<p class='sub'>").append(I18n.t("ui.about.creditsPortraits")).append("</p>");
    if (!designers.isEmpty()) b.append("<h2>").append(I18n.t("ui.about.creditsCommunity")).append("</h2><p class='names'>").append(String.join(" &middot; ", designers)).append("</p>");
    b.append("<p class='note'><br>Unofficial: not a GMT product, and not endorsed by GMT Games or Richard Borg.</p>");
    ccue.ui.ScrollingCredits.show(owner, I18n.t("ui.about.credits"), b.toString(), I18n.t("ui.about.close"));
  }
  /** Names two to a line (the credits' play-testers; Mark, 16 Nov 2026: "two up, if space allows"). */
  static String twoUp(String... names) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < names.length; i++) b.append(i == 0 ? "" : i % 2 == 0 ? "<br>" : " &middot; ").append(names[i]);
    return b.toString();
  }
  /** commandsandcolors.net scenario page: core scenarios B001.. are maps/001.html; other codes (e.g. MB03) are used as they are. */
  String scenarioUrl() {
    String base = "https://www.commandsandcolors.net/napoleonics/maps/";
    if (game == null || game.scenario.code.isEmpty()) return base;
    return ccnue.ui.BattleNotes.scenarioUrl(game.scenario);   // the catalogue's page (Mark, 20 Nov 2026)
  }

  /**
   * Sound: VASSAL's "Mute module sounds" (Preferences › Sounds) mutes the module too, from the start of each session.
   * Nothing in a game changes it (Mark, 5 Nov 2026: the preferences are the starting values, the game's choices are its
   * own); the game's Sound effects tick is for that game only.
   */
  void syncMute(GameModule gm) {
    try {
      VASSAL.configure.Configurer mute = gm.getPrefs().getOption(VASSAL.build.module.GlobalOptions.SOUND_GLOBAL_MUTE);
      if (mute == null) return;
      Runnable ap = () -> { if (Boolean.TRUE.equals(mute.getValue())) ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false); };   // muted in VASSAL: no sound
      ap.run(); prefsApply.add(ap);
    } catch (Exception | LinkageError e) { }
  }

  /**
   * Preferences are the lasting choice and take effect when a gaming session starts (a new game, or a save or log
   * opened); the Display options and double-click menus on the battlefield are a choice for this session only, and are
   * not saved (Mark, 5 Nov 2026). The exceptions are VASSAL's own: its sound mute and its hover delay.
   */
  final List<Runnable> prefsApply = new ArrayList<>();
  /** The module's three tabs in VASSAL's Preferences (Mark, 5 Nov 2026): what a new game starts with, the display, and
   *  what is set once (the logs folder, portraits, restoring the defaults). */
  static String PREFS_TAB = "Game Setup", UI_TAB = "Game Display", SYSTEM_TAB = "Game System";
  /** CCN 5.2: every preference by its key, and the Game System tab's in order (shown after v5.1's Game Options). */
  final Map<String, VASSAL.configure.Configurer> byKey52 = new HashMap<>();
  final List<VASSAL.configure.Configurer> system52 = new ArrayList<>();
  /**
   * CCN 5.2's Preferences (Mark, 20 Nov 2026: "mirror the Preferences of the VASSAL v5.1 module"): v5.1's Game Options
   * tab, in its order and with its wording (Reference Manual 4.9), each bound to the same setting in this module; then
   * Game System (the logs, the v5 module, the Fair Play address, restore the defaults). v5.1 options this module has no
   * use for are left out: Name (VASSAL's own, Personal tab), Tip or Quote, the Combat Assist widgets (the die on the
   * piece instead), Module Diagnostics. Every other option keeps its default, unseen.
   */
  void v5GameOptions(GameModule gm) {
    String tab = I18n.t("ui.v5prefs.tab");
    VASSAL.preferences.PrefsEditor ed = gm.getPrefs().getEditor();
    // Classic Vassal (v4 style, new features not opted in): v4.2.11's Game Options only (Mark, 29 Nov 2026: "If v4 is set -
    // settings gives just the v4 game options"): the UE settings that stand for them, plus the style and the opt-in; every
    // other setting keeps its value and works as before, unseen
    java.util.Set<String> v4Keys = new java.util.HashSet<>(Arrays.asList("ccnue.STYLE", "ccnue.UE_FEATURES", "ccnue.ACTIVE_DICE_V4",
        "ccnue." + ViewOptions.Opt.SOLO_SHOW_HANDS.name(), "ccnue." + ccue.ui.CardZoom.PREF, "ccnue." + ViewOptions.Opt.MOVE_SIGNS.name()));
    boolean[] v4Only = { false }, v5Only = { false };
    // v5.1's Game Options are this tab; in the classic v5 style the UE's own extras are left out
    java.util.Set<String> notV5 = new java.util.HashSet<>(Arrays.asList("ccnue.ACTIVE_DICE_V4", "ccnue.HAND_WINDOWS_LABEL", "ccnue.NO_BATTLE_SIGN_LABEL"));
    java.util.function.BiConsumer<String, String> show = (key, label) -> {
      VASSAL.configure.Configurer c = byKey52.get(key);
      if (c == null) return;
      if (v4Only[0] && !v4Keys.contains(key) || v5Only[0] && notV5.contains(key)) { c.getControls(); return; }
      if (label != null) { if (c instanceof SubOption) ((SubOption) c).text.setText(I18n.t(label)); else c.setName(I18n.t(label)); }
      { c.getControls(); ed.addOption(tab, c, null); };
    };
    java.util.function.Function<Object[], VASSAL.configure.BooleanConfigurer> own = a -> {   // { key, label, default, apply }
      @SuppressWarnings("unchecked") java.util.function.Consumer<Boolean> ap = (java.util.function.Consumer<Boolean>) a[3];
      VASSAL.configure.BooleanConfigurer c = new VASSAL.configure.BooleanConfigurer((String) a[0], I18n.t((String) a[1]), (Boolean) a[2]);
      gm.getPrefs().addOption(null, c); restorable.add(new Object[] { c, a[2] });
      Runnable r = () -> ap.accept(Boolean.TRUE.equals(c.booleanValue()));
      r.run(); prefsApply.add(r); c.addPropertyChangeListener(e -> r.run());
      c.getControls(); if ((!v4Only[0] || v4Keys.contains((String) a[0])) && !(v5Only[0] && notV5.contains((String) a[0]))) ed.addOption(tab, c, null);
      return c;
    };
    // Disable Welcome Message: the welcome screen's own setting, the other way up
    VASSAL.configure.BooleanConfigurer nw = new VASSAL.configure.BooleanConfigurer("ccnue.DISABLE_WELCOME", I18n.t("ui.v5prefs.disableWelcome"), false);
    nw.setValue(showIntroPref != null && Boolean.FALSE.equals(showIntroPref.getValue()));
    nw.addPropertyChangeListener(e -> { if (showIntroPref != null) showIntroPref.setValue(!Boolean.TRUE.equals(nw.booleanValue())); });
    { nw.getControls(); ed.addOption(tab, nw, null); };
    show.accept("ccnue.STYLE", null);   // came from v4, from v5, or the new look (audit fix 1)
    // Classic Vassal (Mark, 28 Nov 2026: v4 players "must be presented with this toolbar, with the same underlying
    // features. access to new features will be via a master option"): the v4 style shows the Epic v4 toolbar unless this
    // master option is on; it takes effect when the module next starts (the toolbar is laid out once)
    // The v5 style the same (Mark, 29 Nov 2026: "If v4 is set - settings gives just the v4 game options and likewise for
    // v5"): v5's own toolbar, the classic board (leaders at the side, no HUD) and v5.1's Game Options only, unless opted in
    if (STYLE == 0 || STYLE == 1) {
      boolean[] first = { true };
      own.apply(new Object[] { "ccnue.UE_FEATURES", "ui.v4tb.ueFeatures", Boolean.FALSE, (java.util.function.Consumer<Boolean>) v -> {
        if (first[0]) { first[0] = false; V5Toolbar.classic = STYLE == 0 && !v; ccnue.ui.GamePanel.classicLook = !v; return; }
        if (ccnue.ui.GamePanel.classicLook == v) GameModule.getGameModule().warn(I18n.t("ui.v4tb.ueFeaturesRestart"));
      } });
    }
    v4Only[0] = STYLE == 0 && V5Toolbar.classic;
    v5Only[0] = STYLE == 1 && ccnue.ui.GamePanel.classicLook;
    show.accept("ccnue.DICE_MODE_52", null);
    // the v4 ribbon with the attack's dice as a hint (Mark, 27 Nov 2026: "no dice counts before the dice ... that's an
    // option ... there can be an 'active dice' hints for v4 too"): off by default, as v4 was; the v5 dice show them anyway
    { VASSAL.configure.BooleanConfigurer ad = own.apply(new Object[] { "ccnue.ACTIVE_DICE_V4", "ui.v5prefs.activeDice", Boolean.FALSE, (java.util.function.Consumer<Boolean>) v -> { ccnue.ui.GamePanel.activeDice = v; if (panel != null) SwingUtilities.invokeLater(() -> panel.refresh()); } });
      ccnue.ui.GamePanel.activeDiceSaver = v -> ad.setValue(v); }   // also ticked in Display › Combat and dice (Mark, 6 Dec 2026)
    show.accept("ccnue.HAND_WINDOWS_LABEL", null);
    show.accept("ccnue.NO_BATTLE_SIGN_LABEL", null);   // the No Battle sign: sabres or v5's blue   // v4's hand windows or v5's
    show.accept("ccnue.DEFAULT_WHERE", "ui.v5prefs.offline");
    own.apply(new Object[] { "ccnue.CONFIRM_ONLINE", "ui.v5prefs.confirmOnline", Boolean.TRUE, (java.util.function.Consumer<Boolean>) v -> ScenarioBrowser.defaultConfirmOnline = v });
    own.apply(new Object[] { "ccnue.CONFIRM_HERE", "ui.v5prefs.confirmSolo", Boolean.TRUE, (java.util.function.Consumer<Boolean>) v -> ScenarioBrowser.defaultConfirmSolo = v });
    show.accept("ccnue.DEFAULT_DECK", "ui.v5prefs.deck");
    show.accept("ccnue.DEFAULT_GMT_RULES", "ui.v5prefs.gmtRules");
    show.accept("ccnue." + ViewOptions.Opt.SOLO_SHOW_HANDS.name(), "ui.v5prefs.thirdPlayer");
    show.accept("ccnue." + ccue.ui.CardZoom.PREF, null);   // Enlarge cards on hover (core CardZoom), its own name
    show.accept("ccnue." + ccue.ui.CardLanding.HINT_PREF, null);   // Played card: how to put it away (core CardLanding.Hint), its own name
    // Mouse-Click Battlefield Actions: off is v4's drag and drop (within the rules; Ctrl or Cmd to override)
    // clicks and drag and drop both, always (Mark, 20 Nov 2026: "DnD not working - is there an option I have to turn on?
    // ... pressing on a unit just moves the map"): a press on a piece that may move now drags it, elsewhere the map pans;
    // so v5's Mouse-Click Battlefield Actions choice is not offered
    ViewOptions.setQuiet(ViewOptions.Opt.DRAG_MOVE, true);
    show.accept("ccnue." + ViewOptions.Opt.MOVE_SIGNS.name(), "ui.v5prefs.signs");
    show.accept("ccnue." + ViewOptions.Opt.HEX_COORDS.name(), "ui.v5prefs.hexLocation");
    { // Show unit blocks as: Icons (v5's default) or Number; Show unit code
      String[] as = { I18n.t("ui.v5prefs.blocksIcons"), I18n.t("ui.v5prefs.blocksNumber") };
      VASSAL.configure.StringEnumConfigurer bs = new VASSAL.configure.StringEnumConfigurer("ccnue.BLOCKS_AS", I18n.t("ui.v5prefs.blocksAs"), as);
      bs.setValue(as[0]); gm.getPrefs().addOption(null, bs); restorable.add(new Object[] { bs, as[0] });
      VASSAL.configure.BooleanConfigurer uc = new VASSAL.configure.BooleanConfigurer("ccnue.UNIT_CODE", I18n.t("ui.v5prefs.unitCode"), false);
      gm.getPrefs().addOption(null, uc); restorable.add(new Object[] { uc, Boolean.FALSE });
      Runnable r = () -> ViewOptions.setV5Counters(as[1].equals(bs.getValueString()), Boolean.TRUE.equals(uc.booleanValue()));
      r.run(); prefsApply.add(r); bs.addPropertyChangeListener(e -> r.run()); uc.addPropertyChangeListener(e -> r.run());
      bs.getControls(); uc.getControls(); if (!v4Only[0]) { ed.addOption(tab, bs, null); ed.addOption(tab, uc, null); }
    }
    show.accept("ccnue.PIECES", "ui.v5prefs.layout");   // GMT, Legacy v4 or Legacy v5: the battlefield and the chooser's VASSAL view
    show.accept("ccnue.HOVER_PIECES", "ui.v5prefs.hover");
    // Show leader name on block: always before the game starts; during it, only when ticked (v5's default: off)
    own.apply(new Object[] { "ccnue.LEADER_NAMES_2", "ui.v5prefs.leaderNames", Boolean.FALSE, (java.util.function.Consumer<Boolean>) v -> ViewOptions.setQuiet(ViewOptions.Opt.LEADER_NAMES, v) });
    String sys = SYSTEM_TAB;
    for (VASSAL.configure.Configurer c : system52) {
      if (c == showIntroPref || "ccnue.FIGURE_WASH".equals(c.getKey()) || ("ccnue." + ViewOptions.Opt.HISTORICAL_PORTRAITS.name()).equals(c.getKey())) continue;
      { c.getControls(); ed.addOption(sys, c, null); };
    }
  }
  /** The display tab's settings as they are made, shown in groups by {@link #flushUiTab} (null once shown, and in the v4 and
   *  v5 looks, whose tabs are v5.1's own). */
  List<VASSAL.configure.Configurer> uiTab;
  /**
   * The display tab in groups (Mark, 26 Nov 2026: "an awful lot of display options. I need some way to wrangle them"):
   * What I've changed first, then a heading for each group (ViewOptions.Group, as the Display menu's sub-menus) with its
   * settings in the order they were made.
   */
  void flushUiTab(GameModule gm) {
    List<VASSAL.configure.Configurer> l = uiTab; uiTab = null; if (l == null) return;
    VASSAL.preferences.PrefsEditor ed = gm.getPrefs().getEditor();
    ed.addOption(UI_TAB, new ChangedSettings.Row(gm, restorable, prefsApply), null);
    for (ViewOptions.Group g : ViewOptions.Group.values()) {
      boolean first = true;
      for (VASSAL.configure.Configurer c : l) {
        if (ViewOptions.groupOfKey(c.getKey()) != g) continue;
        if (first) { ed.addOption(UI_TAB, new ChangedSettings.Heading(g.text()), null); first = false; }
        c.getControls(); ed.addOption(UI_TAB, c, null);
      }
    }
  }
  /** Every CCN UE preference with its default, for Restore default settings (VASSAL's own are left alone). */
  final List<Object[]> restorable = new ArrayList<>();
  <C extends VASSAL.configure.Configurer> C opt(GameModule gm, String tab, C c, Object def) {
    if (v5Look() && tab != null) {   // v5.1's Game Options tab in its own order (v5GameOptions); the rest unseen
      c.getControls();   // made now, as a shown option's are: sub-options and the Game Options tab use them
      gm.getPrefs().addOption(null, c); byKey52.put(c.getKey(), c);
      if (tab.equals(SYSTEM_TAB)) system52.add(c);
    } else if (uiTab != null && UI_TAB.equals(tab)) { c.getControls(); gm.getPrefs().addOption(null, c); uiTab.add(c); }   // shown in its group (flushUiTab); its controls made now, as a shown option's are (sub-options use them)
    else gm.getPrefs().addOption(tab, c);
    if (def != null) restorable.add(new Object[] { c, def });
    return c;
  }
  /** Each view option's own setting, for a lesson's "keep:" (LessonWindow.keeper). */
  final java.util.EnumMap<ViewOptions.Opt, VASSAL.configure.BooleanConfigurer> optCfgs = new java.util.EnumMap<>(ViewOptions.Opt.class);
  /** A view option's tick on a tab, applied at the start of each session. */
  VASSAL.configure.BooleanConfigurer boolOpt(GameModule gm, String tab, ViewOptions.Opt o, String name) { return boolOpt(gm, tab, o, name, "ccnue." + o.name()); }
  VASSAL.configure.BooleanConfigurer boolOpt(GameModule gm, String tab, ViewOptions.Opt o, String name, String key) {
    boolean def = v5Look() ? ON_52.contains(o) || o.def && !OFF_PUBLIC.contains(o) : o.def;   // v5.1's look: v5's display, its effects off till chosen
    VASSAL.configure.BooleanConfigurer cfg = new VASSAL.configure.BooleanConfigurer(key, name != null ? name : I18n.t("ui.opt." + o.name()), def);
    opt(gm, tab, cfg, def);
    optCfgs.put(o, cfg);
    Runnable ap = () -> ViewOptions.setQuiet(o, Boolean.TRUE.equals(cfg.booleanValue()));
    ap.run(); prefsApply.add(ap);
    return cfg;
  }
  /**
   * A sub-option (Mark, 5 Nov 2026): its tick under its parent's control with a branch mark and its name beside it, as
   * in the scenario chooser, and greyed out while the parent does not call for it. Its row spans VASSAL's two columns
   * (no name in the left one) and lines its tick up with the control above when laid out; any other VASSAL simply
   * shows it at the left.
   */
  static final class SubOption extends VASSAL.configure.BooleanConfigurer {
    final JLabel text, mark = new JLabel("\u2514");
    final Component strut = Box.createHorizontalStrut(0);
    JPanel row;
    Component above;   // the parent's control, to line up under
    SubOption(String key, String name) {
      super(key, "", false);
      text = new JLabel(name);
      text.addMouseListener(new java.awt.event.MouseAdapter() {
        @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (text.isEnabled()) setValue(!Boolean.TRUE.equals(booleanValue())); }
      });
    }
    @Override public Component getControls() {
      if (row == null) {
        Component box = super.getControls();
        row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0)) {
          @Override public void doLayout() {
            if (above != null && above.getParent() == getParent()) {
              int w = Math.max(0, above.getX() - getX() - 2 - mark.getPreferredSize().width - 8);
              if (strut.getPreferredSize().width != w) { Dimension d = new Dimension(w, 0); ((Box.Filler) strut).changeShape(d, d, d); SwingUtilities.invokeLater(this::revalidate); }
            }
            super.doLayout();
          }
        };
        row.setOpaque(false); row.add(strut); row.add(mark); row.add(box); row.add(text);
      }
      return row;
    }
    @Override public void setEnabled(boolean e) { super.setEnabled(e); text.setEnabled(e); mark.setEnabled(e); }
  }
  /** A folder: its path, which need not exist yet (made when first used), and a Choose… button (Mark, 5 Nov 2026; VASSAL's
   *  own folder setting shows nothing for a folder that does not exist). Stored as the path, as VASSAL's was. */
  static final class FolderOption extends VASSAL.configure.Configurer {
    JTextField field;   // made after VASSAL's constructor has set the value
    JPanel row;
    boolean typing;
    /** A .vmod file rather than a folder (the CCN v5 module for _v5 logs). */
    boolean vmod;
    FolderOption(String key, String name, String def, boolean vmod) { this(key, name, def); this.vmod = vmod; }
    FolderOption(String key, String name, String def) {
      super(key, name, def);
      field = new JTextField(def, 32);
      field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
        void changed() { typing = true; try { FolderOption.this.setValue((Object) field.getText()); } finally { typing = false; } }
        @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { changed(); }
        @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { changed(); }
        @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { changed(); }
      });
    }
    @Override public String getValueString() { return value == null ? null : value.toString(); }
    @Override public void setValue(String s) { setValue((Object) s); }
    @Override public void setValue(Object o) {
      String s = o instanceof File ? ((File) o).getPath() : o == null ? "" : o.toString();
      super.setValue((Object) s);
      if (field != null && !typing && !s.equals(field.getText())) SwingUtilities.invokeLater(() -> { if (!s.equals(field.getText())) field.setText(s); });
    }
    @Override public Component getControls() {
      if (row == null) {
        JButton choose = new ccue.ui.ReadableButton(I18n.t("ui.prefs.choose"));
        choose.addActionListener(e -> {
          File at = new File(field.getText().trim());
          while (at != null && !at.isDirectory()) at = at.getParentFile();   // start from the nearest folder that exists
          File got = vmod ? ccue.ui.FilePicker.openOne(row, I18n.t("ui.prefs.choose"), at, "Vassal module (.vmod)", "vmod")
                          : ccue.ui.FilePicker.folder(row, I18n.t("ui.prefs.choose"), at, I18n.t("ui.prefs.choose"));
          if (got != null) field.setText(got.getPath());
        });
        row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0)); row.setOpaque(false); row.add(field); row.add(choose);
      }
      return row;
    }
  }
  /** A sub-option greyed out while its parent does not call for it; follows the parent's control as it is changed in
   *  the dialog (VASSAL holds back the preference's own change events until OK). */
  /** Preferences › Graphics, for the Display menu's Light note. */
  VASSAL.configure.StringEnumConfigurer graphicsCfg;
  /** Light graphics (core GraphicsPower): each heavy option's control greyed, with the reason as its hover, while the
   *  computer is judged too slow; its sub-options greyed with it; the Figures entry of Pieces greyed. The saved values stay. */
  static void lightPrefs(java.util.Map<ViewOptions.Opt, VASSAL.configure.BooleanConfigurer> cfgs, VASSAL.configure.StringEnumConfigurer pieces, String[] pieceNames) {
    VASSAL.configure.Configurer dice = gm().getPrefs().getOption("ccnue.DICE_ANIMATION_2");
    java.util.List<Object[]> heavy = new ArrayList<>();   // { configurer, its option }
    for (ViewOptions.Opt o : ViewOptions.HEAVY) if (cfgs.get(o) != null) heavy.add(new Object[] { cfgs.get(o), o });
    if (dice != null) heavy.add(new Object[] { dice, ViewOptions.Opt.DICE_ON_BOARD });
    for (java.util.Map.Entry<ViewOptions.Opt, ViewOptions.Opt> e : ViewOptions.PARENT.entrySet())   // sub-options of a heavy one
      if (ViewOptions.HEAVY.contains(e.getValue()) && cfgs.get(e.getKey()) != null) heavy.add(new Object[] { cfgs.get(e.getKey()), e.getValue() });
    for (Object[] h : heavy) {
      VASSAL.configure.Configurer c = (VASSAL.configure.Configurer) h[0]; ViewOptions.Opt o = (ViewOptions.Opt) h[1];
      boolean off = ViewOptions.heavyOff(o);
      Component ctl = c.getControls();
      for (JComponent x : all(ctl, JComponent.class)) {
        if (off) { x.setEnabled(false); x.setToolTipText(ccue.ui.Tip.wrap(ViewOptions.lightTip())); }
        else if (x.getToolTipText() != null && x.getToolTipText().equals(ccue.ui.Tip.wrap(ViewOptions.lightTip()))) x.setToolTipText(null);
      }
      if (!off) {   // back as the parents say
        if (c instanceof VASSAL.configure.BooleanConfigurer && !(c instanceof SubOption)) ((VASSAL.configure.BooleanConfigurer) c).setEnabled(true);
        else if (c instanceof SubOption) { ViewOptions.Opt sub = null; for (java.util.Map.Entry<ViewOptions.Opt, VASSAL.configure.BooleanConfigurer> e : cfgs.entrySet()) if (e.getValue() == c) sub = e.getKey();
          VASSAL.configure.BooleanConfigurer pc = sub == null ? null : cfgs.get(ViewOptions.PARENT.get(sub)); ((SubOption) c).setEnabled(pc == null || Boolean.TRUE.equals(pc.booleanValue())); }
        else if (c instanceof VASSAL.configure.StringEnumConfigurer) { VASSAL.configure.BooleanConfigurer sw = cfgs.get(ViewOptions.Opt.COMBAT_WINDOW); ((VASSAL.configure.StringEnumConfigurer) c).setEnabled(sw == null || Boolean.TRUE.equals(sw.booleanValue())); }
      }
    }
    if (pieces != null && pieceNames != null) {   // Pieces: the Figures entry greyed (it reads as Blocks meanwhile)
      String fig = ViewOptions.pieceName("FIGURES"); boolean off = ViewOptions.heavyOff(ViewOptions.Opt.FIGURES);
      for (JComboBox<?> cb : all(pieces.getControls(), JComboBox.class)) {
        @SuppressWarnings("unchecked") JComboBox<Object> box = (JComboBox<Object>) cb;
        if (!(box.getRenderer() instanceof LightRenderer)) box.setRenderer(new LightRenderer(box.getRenderer()));
        ((LightRenderer) box.getRenderer()).grey = off ? fig : null;
        box.setToolTipText(off ? ccue.ui.Tip.wrap(I18n.t("ui.light.figures") + " " + ViewOptions.lightTip()) : null);
        box.repaint();
      }
    }
  }
  /** A list renderer that greys one entry (the Figures piece style under light graphics). */
  static final class LightRenderer implements ListCellRenderer<Object> {
    final ListCellRenderer<Object> base; String grey;
    @SuppressWarnings("unchecked") LightRenderer(ListCellRenderer<?> b) { base = (ListCellRenderer<Object>) b; }
    @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean foc) {
      @SuppressWarnings("unchecked") Component c = base.getListCellRendererComponent((JList<Object>) l, v, i, sel, foc);
      boolean g = grey != null && grey.equals(String.valueOf(v));
      c.setEnabled(!g); c.setForeground(g ? java.awt.Color.GRAY : l.getForeground());
      return c;
    }
  }
  static void subOf(VASSAL.configure.Configurer child, VASSAL.configure.Configurer parent, java.util.function.BooleanSupplier on) {
    Runnable r = () -> {
      boolean e = on.getAsBoolean();
      if (child instanceof VASSAL.configure.BooleanConfigurer) ((VASSAL.configure.BooleanConfigurer) child).setEnabled(e);
      else if (child instanceof VASSAL.configure.StringEnumConfigurer) ((VASSAL.configure.StringEnumConfigurer) child).setEnabled(e);
    };
    Component pc = parent.getControls();
    if (child instanceof SubOption) ((SubOption) child).above = pc;
    for (AbstractButton b : all(pc, AbstractButton.class)) b.addItemListener(ev -> SwingUtilities.invokeLater(r));
    for (JComboBox<?> c : all(pc, JComboBox.class)) c.addActionListener(ev -> SwingUtilities.invokeLater(r));
    parent.addPropertyChangeListener(ev -> r.run()); r.run();
  }
  static <T> List<T> all(Component c, Class<T> k) {
    List<T> l = new ArrayList<>();
    if (k.isInstance(c)) l.add(k.cast(c));
    if (c instanceof Container) for (Component x : ((Container) c).getComponents()) l.addAll(all(x, k));
    return l;
  }
  /** Game System › Restore default settings (Mark, 5 Nov 2026): every CCN UE setting back to its default in the open
   *  dialog; OK keeps them (from the next game), Cancel undoes it. VASSAL's own settings are not touched. */
  final class RestoreDefaults extends VASSAL.configure.Configurer {
    final JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    RestoreDefaults() {
      super("ccnue.RESTORE_DEFAULTS", "");
      JButton b = new ccue.ui.ReadableButton(I18n.t("ui.prefs.restore"));
      JLabel done = new JLabel(" ");
      b.setToolTipText(Tip.wrap(I18n.t("ui.prefs.restoreTip")));
      b.addActionListener(e -> {
        for (Object[] d : restorable) ((VASSAL.configure.Configurer) d[0]).setValue(d[1]);
        ccue.ui.ScreenLayouts.forget();   // the layouts kept for each set of screens too (core v0.49.0)
        try { java.util.prefs.Preferences.userRoot().node(ccnue.ui.LessonWindow.NODE).clear(); } catch (Exception ignored) { }   // and the lesson windows' sizes
        done.setText(I18n.t("ui.prefs.restored"));
      });
      p.setOpaque(false); p.add(b); p.add(done);
    }
    @Override public String getValueString() { return ""; }
    @Override public void setValue(String s) { }
    @Override public void setValue(Object o) { }
    @Override public Component getControls() { return p; }
  }
  /** View options that belong with the game set-up rather than the display. */
  static final Set<ViewOptions.Opt> GAME_OPTS = ViewOptions.GAME;
  /** Names the module had before (VASSAL keeps each module's preferences under its name). */
  static final String[] OLD_NAMES = { "Commands & Colors: Napoleonics Ultimate Edition", "Commands & Colors: Napoleonics - UE", "Commands & Colors: Napoleonics - Ultimate Edition" };   // newest first (core v0.6.4 names, #146; renamed again 0.1.393, Mark 16 Dec 2026)
  /**
   * The module was renamed (0.1.18: "… - UE"): once, its preferences (player name and password, display settings) are
   * carried over from the old name, so nothing has to be set again.
   */
  static void migratePrefs(GameModule gm) {
    try {
      VASSAL.preferences.Prefs prefs = gm.getPrefs();
      File now = prefs.getFile();
      if (now == null || prefs.getStoredValue("ccnue.QUICK_START") != null || prefs.getStoredValue("ccnue.INTRO_SEEN") != null) return;   // already has this module's settings
      for (String old : OLD_NAMES) {
        File f = new File(now.getParentFile(), VASSAL.preferences.Prefs.sanitize(old));
        if (!f.exists() || f.equals(now)) continue;
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(f)) { p.load(in); }
        java.lang.reflect.Field sv = VASSAL.preferences.Prefs.class.getDeclaredField("storedValues"); sv.setAccessible(true);
        Properties stored = (Properties) sv.get(prefs);
        for (String k : p.stringPropertyNames()) {
          VASSAL.configure.Configurer c = prefs.getOption(k);
          if (c != null) c.setValue(p.getProperty(k)); else stored.setProperty(k, p.getProperty(k));
        }
        // (not saved here: VASSAL saves the preferences, the module's own included, once they are registered)
        return;
      }
    } catch (Exception | LinkageError e) { /* the settings start afresh */ }
  }

  /**
   * Straight to the scenario chooser: when the module opens, a new game is started at once instead of VASSAL's welcome
   * wizard (setting, on by default). A player who has not yet given VASSAL a name is asked for it first, as VASSAL does when its wizard is off.
   */
  void quickStart(GameModule gm) {
    try {
      java.lang.reflect.Field f = GameModule.class.getDeclaredField("wizardSupport"); f.setAccessible(true);
      f.set(gm, new VASSAL.build.module.WizardSupport() {
        @Override public void showWelcomeWizard() {
          if (!ViewOptions.on(ViewOptions.Opt.QUICK_START)) { super.showWelcomeWizard(); return; }
          gm.getPlayerWindow().setVisible(true);
          if (!gm.isRealName()) try { new VASSAL.tools.UsernameAndPasswordDialog(gm.getPlayerWindow()).setVisible(true); } catch (Exception | LinkageError e) { }   // as VASSAL does without its wizard
          SwingUtilities.invokeLater(() -> { if (game == null && !gm.getGameState().isGameStarted()) gm.getGameState().setup(true); });
        }
      });
    } catch (Exception | LinkageError e) { /* another VASSAL version: its wizard as usual */ }
    // with VASSAL's welcome wizard switched off (Preferences › General) the wizard code above never runs: start the new
    // game here instead, once the window is up, unless a saved game or log is being opened
    // Never an empty window (Mark, 2 Dec 2026: "make sure users get either the start screen (unless deselected) OR the
    // scenario browser, not nothing"): with Quick start off, or VASSAL's wizard closed without a game, the module still
    // opens at the Start Screen or the scenario browser (no VASSAL game behind it until a scenario is started)
    // Waits only for what must come first: a modal dialog (VASSAL's name dialog, the alpha notice) and, when the module's
    // Quick start is off, VASSAL's own welcome wizard. Any other window open at start-up (the chat in its own window, a
    // tool window) no longer holds the Start Screen back (Mark, 3 Dec 2026, iMac: "needs to appear on opening the
    // module": with Vassal's wizard off it took up to two minutes). Every step is written to the errorLog with its time.
    final long t0 = System.currentTimeMillis();
    javax.swing.Timer t = new javax.swing.Timer(250, null);
    String[] lastWait = { "" };
    t.addActionListener(e -> {
      JFrame pw = gm.getPlayerWindow();
      if (pw == null || !pw.isShowing()) return;   // still loading: look again shortly
      long ms = System.currentTimeMillis() - t0;
      String waitFor = startUpBlocker(ms);
      if (waitFor != null) {
        if (!waitFor.equals(lastWait[0])) { lastWait[0] = waitFor; LOG.info("CCNue: start-up waits for " + waitFor + " (" + ms + " ms)"); }
        return;
      }
      t.stop();
      if (game != null || gm.getGameState().isGameStarted()) { LOG.info("CCNue: start-up: a game is already set up (" + ms + " ms)"); startUpShown(t0); return; }
      if (gm.getGameFileMode() == GameModule.GameFileMode.LOADED_GAME || (gm.getGameFile() != null && !gm.getGameFile().isEmpty())) { LOG.info("CCNue: start-up: opening " + gm.getGameFile() + " (" + ms + " ms)"); return; }
      LOG.info("CCNue: start-up: " + (ViewOptions.on(ViewOptions.Opt.QUICK_START) ? "new game, Start Screen or browser" : "Start Screen or browser, no game yet") + " (" + ms + " ms)");
      if (ViewOptions.on(ViewOptions.Opt.QUICK_START)) gm.getGameState().setup(true);
      else if (startCard == null) showStart();
      startUpShown(t0);
    });
    t.setInitialDelay(250);
    t.start();
  }
  /** Light graphics (core GraphicsPower; Mark, 17 Dec 2026, "Measure the drawing speed"): a few seconds after the Start
   *  Screen is up, a battlefield-like drawing at the benchmark size is timed on a background thread. Once per session. */
  static boolean graphicsMeasured;
  void measureGraphics() {
    if (graphicsMeasured || Boolean.getBoolean("ccnue.noGraphicsMeasure")) return;
    graphicsMeasured = true;
    javax.swing.Timer d = new javax.swing.Timer(4000, e -> {
      JFrame pw = gm().getPlayerWindow();
      if (pw == null) return;
      // the 13" laptop's battlefield (1440x875, the module's benchmark), whatever the screen: the timed drawing is done in
      // memory by the processor, while a Retina or 5K screen is drawn by the graphics chip, so timing the screen's own
      // pixel count judged Mark's 8-core 5K iMac slow (18 Dec 2026)
      int w = 1440, h = 875;
      ccue.ui.GraphicsPower.measure(w, h, ccue.ui.GraphicsPower.typicalFrame(w, h), () -> LOG.info("CCNue: " + ccue.ui.GraphicsPower.summary() + " (" + w + "x" + h + ")"));
    });
    d.setRepeats(false); d.start();
  }
  /** What the start-up must still wait for, or null: a modal dialog, or (Quick start off) VASSAL's welcome wizard, for up
   *  to two minutes; never an ordinary window. */
  static String startUpBlocker(long ms) {
    for (java.awt.Window w : java.awt.Window.getWindows()) {
      if (!w.isShowing() || !(w instanceof java.awt.Dialog)) continue;
      java.awt.Dialog d = (java.awt.Dialog) w;
      boolean wizard = !ViewOptions.on(ViewOptions.Opt.QUICK_START) && d.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("wizard");
      if (d.isModal() || wizard && ms < 120000) return "\"" + d.getTitle() + "\"" + (d.isModal() ? " (modal)" : "");
    }
    return null;
  }
  /** A check a few seconds on that the window is not left empty: the Start Screen or the browser is shown, and when it
   *  appeared is written to the errorLog. */
  void startUpShown(long t0) {
    javax.swing.Timer c = new javax.swing.Timer(400, null);
    int[] n = { 0 };
    c.addActionListener(e -> {
      boolean front = frontCard != null && frontCard.isShowing(), start = startCard != null && startCard.isShowing(), playing = game != null && game.historySize() > 0;
      if (front || start || playing) { c.stop(); LOG.info("CCNue: start-up: " + (front ? "Start Screen" : start ? "scenario browser" : "game") + " showing " + (System.currentTimeMillis() - t0) + " ms after the module loaded"); measureGraphics(); return; }
      if (++n[0] < 15) return;   // six seconds: the alpha notice may still be on its way
      c.stop();
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && w instanceof java.awt.Dialog && ((java.awt.Dialog) w).isModal()) { LOG.info("CCNue: start-up: \"" + ((java.awt.Dialog) w).getTitle() + "\" is up; the Start Screen follows it"); return; }
      LOG.warn("CCNue: start-up: the window was still empty after " + (System.currentTimeMillis() - t0) + " ms; showing the Start Screen");
      try { if (startCard == null) showStart(); else frontOrBrowser(); } catch (RuntimeException | LinkageError ex) { LOG.error("CCNue: start-up: Start Screen failed", ex); show("start"); }
    });
    c.start();
  }

  /**
   * VASSAL's Retire button (switch sides, become an observer) is hidden: the module's own side button does the same job, solo,
   * hot-seat and online. (VASSAL's own dialog could leave the window locked: Mark, 3 Nov 2026.) The CCN v5 modules hide it
   * with an empty Player Roster button fired from a gated button; here the button is simply hidden.
   */
  /**
   * VASSAL's own "Choose side" step is taken out (Mark, 9 Nov 2026, Friedland: Lars-Peder took Allies from the module's
   * question and was then offered only Observer by VASSAL's wizard, which had been set to show before his choice). Sides
   * are taken with the module's own question (a game in progress opened without one), the scenario chooser and Change
   * side…; a player VASSAL recognises from the save keeps his side as before.
   */
  static void dropSideWizard() {
    try {
      GameModule gm = GameModule.getGameModule();
      for (PlayerRoster r : gm.getComponentsOf(PlayerRoster.class)) gm.getGameState().removeGameSetupStep(r);
    } catch (RuntimeException e) { /* VASSAL keeps its step */ }
  }
  void updateRetire() {
    dropSideWizard();   // (again, in case the roster was added after this module)
    pinServerToolbar();
    hookServerButton();
    GameModule gm = GameModule.getGameModule();
    // Vassal's Retire stays hidden: the module's own side button does the same job online, without Vassal's dialog (which
    // could lock the window: Mark, 3 Nov 2026). Core RetireHidden (v0.225.0) hides it again whenever Vassal shows it, as
    // it did after a game started; the 12 Days build hides it as before (Mark, 31 Dec 2026: leave 12 Days alone)
    if (!alpha()) { ccue.vassal.RetireHidden.keep(); return; }
    try {
      for (PlayerRoster r : gm.getComponentsOf(PlayerRoster.class)) {
        javax.swing.AbstractButton b = ccue.vassal.VassalHooks.retireButton(r);
        if (b != null && b.isVisible()) { b.setVisible(false); gm.getToolBar().revalidate(); gm.getToolBar().repaint(); }
      }
    } catch (RuntimeException e) { /* leave it as Vassal shows it */ }
  }

  // ---------------------------------------------------------------- GameComponent

  @Override public void setup(boolean gameStarting) {
    resetSecure();
    if (battleNotesAction != null) SwingUtilities.invokeLater(() -> battleNotesAction.setEnabled(game != null));
    if (gameStarting) SwingUtilities.invokeLater(() -> { for (Runnable r : prefsApply) r.run(); });   // the session starts with the preferences
    if (!gameStarting) {
      server.close();   // a game held on the server: stop listening
      java.io.File logWas = AutoLog.current;
      AutoLog.end(game);   // the game closed (or VASSAL quit): its chat and battle log saved beside its log
      // closed before its end with actions taken here: its test report is offered (Mark, 6 Dec 2026), modal, so a quitting
      // Vassal waits for the answer and the send
      try { if (game != null) TestReports.closed(this, logWas); } catch (RuntimeException | LinkageError e) { e.printStackTrace(); }
      game = null; scenarioName = null;   // (Help › Rules: greyed pages enabled again a moment later, below; nothing taken out)
      ccue.ui.WindowNames.refresh();   // the battle closed: the windows lose its id
      // a game closed (Mark, 8 Nov 2026): its other windows close and the scenario chooser comes back, unless VASSAL is
      // opening another game or log in its place (then a restore or a new game follows at once)
      ccnue.ui.GameWindows.closeAll(panel);
      SwingUtilities.invokeLater(() -> { if (game == null) { refreshRulesMenu(); show("empty"); SwingUtilities.invokeLater(() -> { if (game == null && !GameModule.getGameModule().getGameState().isGameStarted()) showStart(); }); } });
      return;
    }
    if (game == null) { // a new game: show the scenario chooser until someone starts (or a restore arrives)
      SwingUtilities.invokeLater(() -> { if (game == null) showStart(); });
    }
  }

  @Override public Command getRestoreCommand() {
    if (game == null) return new NullCommand();
    // a save holds every step received, shown or not, without applying any: Vassal calls this from setModified after
    // every log write (core LogSaver), so a flush here applied all waiting steps at once (core v0.126.0, found by CCM)
    List<String> h = game.encodedHistory();
    for (ActionCmd c : showQueue.pending()) h.add(c.action);
    return stateCommand(h);
  }
  /** The game's state as sent and saved: its versions and scenario text first (#360), then the state itself. */
  Command stateCommand(List<String> history) {
    Command c = new VersionCmd(madeWith == null ? VERSION : madeWith, Versions.needs(game == null ? Collections.emptySet() : game.options(), history), scenarioName, scenarioText(scenarioName));
    c = c.append(new StateCmd(scenarioName, history));
    if (!seatNames.isEmpty()) c = c.append(new SeatsCmd(seatNames));
    if (history.isEmpty() && game != null && game.historySize() == 0 && pendingOptions != null && pendingOptions.stream().noneMatch(o -> o.startsWith("AI:")))
      c = c.append(new SetOutCmd(scenarioName, pendingOptions));   // the set-out game's options travel with it
    return c.append(timesAll()).append(clocksCmd());
  }
  /**
   * The state, logged on its own (Mark, 16 Nov 2026): the state sent at the start and at a play-by-email fork is headed
   * by its VersionCmd, which is not logged, and VASSAL logs a command only when its head is, so from 0.1.146 a log
   * begun by hand before the start lost the START (the opponent opened an empty game). A lone state, as before 0.1.146.
   */
  void logState(List<String> history) {
    VASSAL.build.module.BasicLogger bl = GameModule.getGameModule().getBasicLogger();
    try { if (bl != null && bl.isLogging()) bl.log(new StateCmd(scenarioName, new ArrayList<>(history))); } catch (RuntimeException e) { }
  }
  /** The game's short key (Mark, 16 Nov 2026): 6 hex digits from its first action (the START, with its seed), the same on
   *  every computer from the start of the game; it names the game's logs and its test report. "" before the START. */
  static String gameKey(Game g) { String k = g == null ? "" : GameTimes.keyOf(g.firstAction()); return k.length() < 6 ? "" : k.substring(0, 6); }
  /** The whole times record of the game in play (an empty command when there is none). */
  static Command timesAll() { String k = GameTimes.key(); return k.isEmpty() ? new NullCommand() : new TimesCmd(k, GameTimes.all()); }
  /** Time the game's new actions here, now (not while a log is stepped through), and keep the log's record current. */
  void timesNow() { timesNow(false); }
  /** received: an action that arrived. With no one else at the table it came from a log being stepped through (VASSAL
   *  no longer counts the last step as replaying while it runs), so it keeps the time it carries in the file. */
  void timesNow(boolean received) {
    if (game == null) return;
    boolean stepped = replayingLog() || received && OnlineTable.others().isEmpty();
    GameTimes.seen(game.firstAction(), game.historySize(), stepped);
    timesIntoLog();
    if (!stepped) TestReports.acted(this);   // played here: its report is offered at a close or crash too (Mark, 6 Dec 2026)
  }
  private String logBase; private Object logSet;
  /**
   * A log begun by hand (play by email): its starting state gets the game's times as they are now, as the automatic log
   * does at each save (AutoLog.flush), so the file holds every move's time when VASSAL writes it. The log's entries
   * stay as they were (core's log readers take each entry as one command).
   */
  void timesIntoLog() {
    if (AutoLog.current != null) return;   // the automatic log does this itself
    GameModule gm = GameModule.getGameModule(); VASSAL.build.module.BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    if (bl == null || !bl.isLogging() || bl.isReplaying() || GameTimes.key().isEmpty()) return;
    try {
      java.lang.reflect.Field f = VASSAL.build.module.BasicLogger.class.getDeclaredField("beginningState"); f.setAccessible(true);
      Object cur = f.get(bl);
      if (!(cur instanceof Command)) return;
      if (cur != logSet) logBase = gm.encode((Command) cur);   // a log begun since: its own starting state
      Command c = logBase == null ? null : gm.decode(logBase);
      if (c == null) return;
      c.append(timesAll()); c.append(clocksCmd()); f.set(bl, c); logSet = c;
    } catch (ReflectiveOperationException | RuntimeException e) { /* the times stay in the next save */ }
  }

  // ---------------------------------------------------------------- encoding

  @Override public String encode(Command c) {
    if (c instanceof ActionCmd) return P_ACTION + ((ActionCmd) c).side + "\t" + ((ActionCmd) c).action;
    if (c instanceof StateCmd) { StateCmd s = (StateCmd) c; return P_STATE + s.scenario + "\t" + String.join("\u0001", s.history); }
    if (c instanceof SyncCmd) { SyncCmd y = (SyncCmd) c; return P_SYNC + y.kind + "\t" + y.from + "\t" + y.n + "\t" + y.fa + "\t" + y.fs + "\t" + (y.list == null ? "-" : "L" + String.join("\u0001", y.list)); }
    if (c instanceof SeatsCmd) { List<String> e = new ArrayList<>(); for (Map.Entry<String, String> x : ((SeatsCmd) c).names.entrySet()) e.add(x.getKey() + "\u0001" + x.getValue()); return P_SEATS + String.join("\u0002", e); }
    if (c instanceof PointerCmd) { PointerCmd p = (PointerCmd) c; return P_POINTER + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y + "\t" + (p.flash ? 1 : 0) + "\t" + (p.on ? 1 : 0); }
    if (c instanceof PointMarkCmd) { PointMarkCmd p = (PointMarkCmd) c; return P_POINTMARK + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y + (p.live == null ? "" : "\t" + (p.live ? "live" : "pbem")); }
    if (c instanceof LosCmd) { LosCmd l = (LosCmd) c; return P_LOS + l.who + "\t" + l.from + "\t" + l.to + "\t" + (l.fort ? 1 : 0); }
    if (c instanceof PendingCmd) { PendingCmd m = (PendingCmd) c; return P_PENDING + m.history + "\t" + m.id + "\t" + m.to; }
    if (c instanceof FlareCmd) return P_FLARE + ((FlareCmd) c).hex + "\t" + ((FlareCmd) c).who;
    if (c instanceof SetOutCmd) return P_SETOUT + ((SetOutCmd) c).scenario + "\t" + String.join("\u0001", ((SetOutCmd) c).options);
    if (c instanceof ClocksCmd) { ClocksCmd k = (ClocksCmd) c; return P_CLOCKS + k.game.replace('\t', ' ') + "\t" + k.record + "\t" + (k.said ? "1" : "0"); }
    if (c instanceof TimesCmd) return P_TIMES + ((TimesCmd) c).key + "\t" + ((TimesCmd) c).payload;
    if (c instanceof VersionCmd) { VersionCmd v = (VersionCmd) c; return P_VERSION + v.madeWith + "\t" + v.needs + "\t" + v.scenario + "\t" + Base64.getEncoder().encodeToString(v.text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    if (c instanceof UndoCmd) { UndoCmd u = (UndoCmd) c; return P_UNDO + u.from + "\t" + u.scenario + "\t" + String.join("\u0001", u.history); }
    if (c instanceof RequestCmd) { RequestCmd r = (RequestCmd) c; return P_REQUEST + r.id + "\t" + r.kind + "\t" + r.from + "\t" + r.payload; }
    if (c instanceof ReplyCmd) { ReplyCmd r = (ReplyCmd) c; return P_REPLY + r.id + "\t" + r.accepted; }
    return null;
  }

  @Override public Command decode(String s) {
    if (s.startsWith(P_ACTION)) { String[] p = s.substring(P_ACTION.length()).split("\t", 2); return new ActionCmd(p[0], p[1]); }
    if (s.startsWith(P_STATE)) {
      String[] p = s.substring(P_STATE.length()).split("\t", 2);
      List<String> h = p.length < 2 || p[1].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p[1].split("\u0001")));
      return new StateCmd(p[0], h);
    }
    if (s.startsWith(P_SYNC)) {
      String[] p = s.substring(P_SYNC.length()).split("\t", 6);
      if (p.length < 6) return null;
      List<String> list = null;
      if (p[5].startsWith("L")) { String b = p[5].substring(1); list = b.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(b.split("\u0001"))); }
      int n; try { n = Integer.parseInt(p[2]); } catch (NumberFormatException e) { return null; }
      return new SyncCmd(p[0], p[1], n, p[3], p[4], list);
    }
    if (s.startsWith(P_SEATS)) {
      Map<String, String> m = new TreeMap<>();
      for (String e : s.substring(P_SEATS.length()).split("\u0002")) { int i = e.indexOf('\u0001'); if (i > 0) m.put(e.substring(0, i), e.substring(i + 1)); }
      return new SeatsCmd(m);
    }
    if (s.startsWith(P_POINTER)) {
      String[] p = s.substring(P_POINTER.length()).split("\t"); if (p.length < 6) return null;
      try { return new PointerCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), p[4].equals("1"), p[5].equals("1")); } catch (NumberFormatException e) { return null; }
    }
    if (s.startsWith(P_POINTMARK)) {
      String[] p = s.substring(P_POINTMARK.length()).split("\t"); if (p.length < 4) return null;
      try { return new PointMarkCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), p.length > 4 ? (Boolean) "live".equals(p[4]) : null); } catch (NumberFormatException e) { return null; }
    }
    if (s.startsWith(P_LOS)) { String[] p = s.substring(P_LOS.length()).split("\t", -1); return p.length < 4 ? null : new LosCmd(p[0], p[1], p[2], p[3].equals("1")); }
    if (s.startsWith(P_PENDING)) { String[] p = s.substring(P_PENDING.length()).split("\t", -1); try { return p.length < 3 ? null : new PendingCmd(Integer.parseInt(p[0]), p[1], p[2]); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_FLARE)) { String[] p = s.substring(P_FLARE.length()).split("\t", 2); return new FlareCmd(p[0], p.length > 1 ? p[1] : ""); }
    if (s.startsWith(P_SETOUT)) { String[] p = s.substring(P_SETOUT.length()).split("\t", 2); Set<String> o = new TreeSet<>(); if (p.length > 1 && !p[1].isEmpty()) o.addAll(Arrays.asList(p[1].split("\u0001"))); return new SetOutCmd(p[0], o); }
    if (s.startsWith(P_CLOCKS)) { String[] p = s.substring(P_CLOCKS.length()).split("\t", -1); return p.length < 3 ? null : new ClocksCmd(p[0], p[1], "1".equals(p[2])); }
    if (s.startsWith(P_TIMES)) { String[] p = s.substring(P_TIMES.length()).split("\t", 2); return new TimesCmd(p[0], p.length > 1 ? p[1] : ""); }
    if (s.startsWith(P_VERSION)) {
      String[] p = s.substring(P_VERSION.length()).split("\t", 4);
      String text = ""; try { text = p.length > 3 ? new String(Base64.getDecoder().decode(p[3]), java.nio.charset.StandardCharsets.UTF_8) : ""; } catch (IllegalArgumentException e) { }
      return new VersionCmd(p[0], p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : "", text);
    }
    if (s.startsWith(P_UNDO)) {
      String[] p = s.substring(P_UNDO.length()).split("\t", 3);
      List<String> h = p.length < 3 || p[2].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p[2].split("\u0001")));
      return new UndoCmd(p[0], p[1], h);
    }
    if (s.startsWith(P_REQUEST)) { String[] p = s.substring(P_REQUEST.length()).split("\t", 4); return new RequestCmd(p[0], p[1], p[2], p.length > 3 ? p[3] : ""); }
    if (s.startsWith(P_REPLY)) { String[] p = s.substring(P_REPLY.length()).split("\t", 2); return new ReplyCmd(p[0], Boolean.parseBoolean(p[1])); }
    return null;
  }

  // ---------------------------------------------------------------- commands

  /** One player input. Executed on receiving clients and on log replay; the sender has already applied it. */
  public static final class ActionCmd extends Command {
    final String side, action;
    ActionCmd(String side, String action) { this.side = side; this.action = action; }
    @Override protected void executeCommand() { if (instance != null) instance.receive(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public String getDetails() { return action; }
  }

  /** Whole-game state: scenario + action history (saves, joins, resync, agreed undo). */
  /** A fingerprint note (#362): FP after a move, ASK for the table's list, LIST in reply. Never logged. */
  public static final class SyncCmd extends Command {
    final String kind, from, fa, fs; final int n; final List<String> list;
    SyncCmd(String kind, String from, int n, String fa, String fs, List<String> list) { this.kind = kind; this.from = from; this.n = n; this.fa = fa == null ? "" : fa; this.fs = fs == null ? "" : fs; this.list = list; }
    @Override protected void executeCommand() { if (instance != null) instance.onSync(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** Who took each seat (roster side → name), sent with each seat taken and saved after the state. */
  public static final class SeatsCmd extends Command {
    final Map<String, String> names;
    SeatsCmd(Map<String, String> names) { this.names = new TreeMap<>(names); }
    @Override protected void executeCommand() { if (instance != null) { instance.seatNames.clear(); instance.seatNames.putAll(names); } }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** Another player's pointer (P_POINTER): shown here as a pointing finger. Never logged. */
  public static final class PointerCmd extends Command {
    final String who, where; final double x, y; final boolean flash, on;
    PointerCmd(String who, String where, double x, double y, boolean flash, boolean on) { this.who = who; this.where = where; this.x = x; this.y = y; this.flash = flash; this.on = on; }
    @Override protected void executeCommand() { if (instance != null && !instance.replayingLog()) ccue.ui.Pointer.show(who, where, x, y, flash, on); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A pointer flash in the log (P_POINTMARK): shown while the log is stepped through. By default (Mark, 22 Nov 2026:
   *  "pointer can on by default for PBEM logs, ie created without another live connected, non-observer player") a flash
   *  made with no other player connected is shown and one made in a live game is hidden; the player's own choice in
   *  More… › Game options decides either way. {@code live} is null for flashes logged before 0.1.222 (hidden). */
  public static final class PointMarkCmd extends Command {
    final String who, where; final double x, y; final Boolean live;
    PointMarkCmd(String who, String where, double x, double y, Boolean live) { this.who = who; this.where = where; this.x = x; this.y = y; this.live = live; }
    @Override protected void executeCommand() { if (instance != null && instance.replayingLog() && showLogPointer(live)) ccue.ui.Pointer.markFromLog(who, where, x, y); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** A line of sight thread from another player (P_LOS): shown on this board for a while. Never logged. */
  public static final class LosCmd extends Command {
    final String who, from, to; final boolean fort;
    LosCmd(String who, String from, String to, boolean fort) { this.who = who == null ? "" : who; this.from = from; this.to = to; this.fort = fort; }
    @Override protected void executeCommand() {
      if (instance == null || instance.panel == null || instance.replayingLog()) return;
      try { ccnue.engine.Board.Hex a = Board.parse(from), b = Board.parse(to); SwingUtilities.invokeLater(() -> instance.panel.board().losFrom(who, a, b)); } catch (RuntimeException e) { }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** Another player's tentative move (P_PENDING): the unit shown at the hex it is going to, or back where it stands when
   *  id is empty. Only while the game is at that history size; never logged. */
  public static final class PendingCmd extends Command {
    final int history; final String id, to;
    PendingCmd(int history, String id, String to) { this.history = history; this.id = id == null ? "" : id; this.to = to == null ? "" : to; }
    @Override protected void executeCommand() {
      if (instance == null || instance.panel == null || instance.replayingLog()) return;
      try {
        Integer pid = id.isEmpty() ? null : Integer.valueOf(id); ccnue.engine.Board.Hex h = to.isEmpty() ? null : Board.parse(to);
        SwingUtilities.invokeLater(() -> instance.panel.board().remotePending(history, pid, h));
      } catch (RuntimeException e) { }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A flare from another player (P_FLARE): shown on this board at that hex. Never logged. */
  public static final class FlareCmd extends Command {
    final String hex, who;
    FlareCmd(String hex, String who) { this.hex = hex; this.who = who == null ? "" : who; }
    @Override protected void executeCommand() {
      if (instance == null || instance.panel == null) return;
      try { ccnue.engine.Board.Hex h = Board.parse(hex); SwingUtilities.invokeLater(() -> instance.panel.flareAt(h, who)); } catch (RuntimeException e) { }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A game set out, not started: its chosen options (P_SETOUT), so a seated player here can start it. Never logged. */
  public static final class SetOutCmd extends Command {
    final String scenario; final Set<String> options;
    SetOutCmd(String scenario, Set<String> options) { this.scenario = scenario; this.options = new TreeSet<>(options); }
    @Override protected void executeCommand() { if (instance != null) instance.onSetOut(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  // ---------------------------------------------------------------- player clocks (core PlayerClocks; standards "Player clocks")
  /** The clocks, or null: online games only, from their start (an email, file, hot-seat or solo game has none, nor one
   *  that goes online part-way). They travel beside the record (ClocksCmd), never in it, so play and replay are untouched. */
  ccue.engine.PlayerClocks clocks;
  /** The game the clocks (or their absence) belong to (its key), and the step they last saw. */
  String clocksGame; int clocksStep = -1;
  boolean clocksHeld() { return game == null || game.phase() == Game.Phase.OVER || panel != null && panel.board().busy(); }
  void tickClocks() {
    if (game == null || game.historySize() == 0 || replayingLog()) return;
    String key = gameKey(game); if (key.isEmpty()) return;
    long now = System.currentTimeMillis();
    if (!key.equals(clocksGame)) {   // a new game: clocks when it starts online
      clocksGame = key; clocksStep = -1;
      clocks = opponentPresent() && game.historySize() <= 3 ? new ccue.engine.PlayerClocks(Side.TOP.name(), Side.BOTTOM.name()) : null;
    }
    if (clocks == null) return;
    clocks.hold(clocksHeld(), now);
    if (game.historySize() != clocksStep) {   // a step: the clock flips to the side the game now waits on (and a pause ends)
      clocksStep = game.historySize();
      Decision d = game.decision();
      clocks.waitOn(d == null || d.side == null ? null : d.side.name(), now);
    }
  }
  Command clocksCmd() { return clocks == null || clocksGame == null ? new NullCommand() : new ClocksCmd(clocksGame, clocks.encode(System.currentTimeMillis()), false); }
  @Override public void afterClockTick() { if (clocks != null && game != null) clocks.hold(clocksHeld(), System.currentTimeMillis()); }
  @Override public String clockText(Side s) {
    if (clocks == null || game == null || !gameKey(game).equals(clocksGame)) return null;
    return ccue.engine.PlayerClocks.format(clocks.ms(s.name(), System.currentTimeMillis()));
  }
  @Override public boolean clocksPaused() { return clocks != null && clocks.paused(); }
  @Override public String clocksPausedBy() { return clocks == null ? null : clocks.pausedBy(); }
  @Override public void toggleClocks() {
    if (clocks == null || observer() || ReviewGame.on()) return;
    long now = System.currentTimeMillis(); String me = localName();
    if (clocks.paused()) { clocks.resume(now); panelFlash(I18n.t("ui.clock.resumedBy", me)); } else { clocks.pause(me, now); panelFlash(I18n.t("ui.clock.pausedBy", me)); }
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new ClocksCmd(clocksGame, clocks.encode(now), true)); }   // the table pauses together
    catch (RuntimeException e) { }
    if (panel != null) panel.repaint();
  }
  /** The clocks beside the game: in saves and logs (restored on loading), and to the table on Pause / Resume. */
  public static final class ClocksCmd extends Command {
    final String game, record; final boolean said;
    ClocksCmd(String game, String record, boolean said) { this.game = game == null ? "" : game; this.record = record == null ? "" : record; this.said = said; }
    @Override protected void executeCommand() {
      CCNUEModule m = instance; if (m == null) return;
      ccue.engine.PlayerClocks c = ccue.engine.PlayerClocks.decode(record, System.currentTimeMillis()); if (c == null) return;
      boolean wasPaused = m.clocks != null && m.clocks.paused();
      m.clocks = c; m.clocksGame = game; m.clocksStep = m.game != null ? m.game.historySize() : -1;
      if (said && c.paused() != wasPaused) m.panelFlash(I18n.t(c.paused() ? "ui.clock.pausedBy" : "ui.clock.resumedBy", c.pausedBy() == null || c.pausedBy().isEmpty() ? "?" : c.pausedBy()));
      if (m.panel != null) m.panel.repaint();
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return !said; }
  }
  /** The game's times (P_TIMES): merged into this client's record when it is this game's. */
  public static final class TimesCmd extends Command {
    final String key, payload;
    TimesCmd(String key, String payload) { this.key = key == null ? "" : key; this.payload = payload == null ? "" : payload; }
    @Override protected void executeCommand() { GameTimes.merge(key, payload); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** The game's versions and scenario text (#360), sent and saved just before its state. */
  public static final class VersionCmd extends Command {
    final String madeWith, needs, scenario, text;
    VersionCmd(String madeWith, String needs, String scenario, String text) { this.madeWith = madeWith; this.needs = needs; this.scenario = scenario; this.text = text == null ? "" : text; }
    @Override protected void executeCommand() { if (instance != null) instance.onVersion(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  public static final class StateCmd extends Command {
    final String scenario; final List<String> history;
    StateCmd(String scenario, List<String> history) { this.scenario = scenario; this.history = history; }
    @Override protected void executeCommand() { if (instance != null) instance.loadState(scenario, history); }
    @Override protected Command myUndoCommand() { return null; }
  }

  /** An undo: the game back to this history. Sent to the other players only, never logged: the undone steps leave the
   *  VASSAL log too, so a replay shows the game as finally played; they are kept for debugging beside the log. */
  public static final class UndoCmd extends Command {
    final String from, scenario; final List<String> history;
    UndoCmd(String from, String scenario, List<String> history) { this.from = from; this.scenario = scenario; this.history = history; }
    @Override protected void executeCommand() { if (instance != null) instance.receiveUndo(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** Ask the opponent to agree to an undo or override. Sent to others only (never logged). */
  public static final class RequestCmd extends Command {
    final String id, kind, from, payload;
    RequestCmd(String id, String kind, String from, String payload) { this.id = id; this.kind = kind; this.from = from; this.payload = payload; }
    @Override protected void executeCommand() { if (instance != null) instance.onRequest(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  public static final class ReplyCmd extends Command {
    final String id; final boolean accepted;
    ReplyCmd(String id, boolean accepted) { this.id = id; this.accepted = accepted; }
    @Override protected void executeCommand() { if (instance != null) instance.onReply(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }

  // ---------------------------------------------------------------- state handling

  // ---------------------------------------------------------------- module versions (#360)
  /** The version this game was made with (null: a game from before 0.1.146, which did not record it). */
  String madeWith;

  /** A player at the table on another version (Mark and Lars, EPIC15 Friedland, 30 Nov 2026: 0.1.280 against 0.1.279, twice,
   *  with only a chat line): said in a window as well, once a player and version, naming who should update. The rules
   *  can differ between versions, so the two screens may not agree on the game. */
  void versionDialog(String who, String theirs) {
    int c = compareVersions(theirs, VERSION);
    String msg = I18n.t(c < 0 ? "ui.module.versionOlderThem" : "ui.module.versionOlderMe", who, theirs, VERSION);
    javax.swing.JOptionPane pane = new javax.swing.JOptionPane(ccue.ui.Tip.wrap(msg), javax.swing.JOptionPane.WARNING_MESSAGE);
    javax.swing.JDialog dlg = pane.createDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.module.versionTitle"));
    dlg.setModal(false); dlg.setVisible(true);
  }
  /** "0.1.279" against "0.1.280": negative when a is older. */
  static int compareVersions(String a, String b) {
    String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? verPart(x[i]) : 0, q = i < y.length ? verPart(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }
  private static int num(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (NumberFormatException e) { return 0; } }
  final Set<String> versionWarned = new HashSet<>();
  /** Scenario texts carried by the games opened or received here, by scenario: the game is played on the text it was
   *  made with, never on a different copy in this module's library. */
  final Map<String, String> carried = new HashMap<>();
  /** A turn-based game's room gave the scenario text (a Guest): loadState keeps it. */
  boolean keepCarried;
  /** The versions just received, for the state that follows them. */
  VersionCmd pendingVersion;
  String scenarioText(String scen) { String t = carried.get(scen); return t != null && !t.isEmpty() ? t : libraryText(scen); }
  /** The library's text for a save's scenario key. A key is "name — date", with " (CODE)" added when another scenario
   *  already had that name and date, so a key can gain or lose its code as scenarios are added, renamed or moved: an old
   *  save whose key is no longer listed is found by the code in its key (release check 13 Dec 2026:
   *  a GX02 Waterloo game saved as "Waterloo — 18 June 1815 (GX02)" no longer opened; backward compatibility, Mark 8 Dec). */
  static String libraryText(String key) {
    if (key == null) return null;
    String t = scenarios().get(key); if (t != null) return t;
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.*) \\(([A-Za-z0-9]+)\\)$").matcher(key);
    if (m.matches()) { for (String x : scenarios().values()) { try { if (Scenario.parse(x).code.equalsIgnoreCase(m.group(2))) return x; } catch (RuntimeException e) { } } return scenarios().get(m.group(1)); }
    return null;
  }
  void onVersion(VersionCmd v) { pendingVersion = v; }
  /** The game needs a newer module than this one: said plainly, and the game is not opened. */
  boolean tooNew(VersionCmd v) {
    if (v == null || v.needs.isEmpty() || Versions.compare(v.needs, VERSION) <= 0) return false;
    String msg = I18n.t("ui.module.needsNewer", MODULE_NAME, v.needs, VERSION) + (DOWNLOAD_URL.isEmpty() ? "" : "<br><br>" + I18n.t("ui.module.getNewer", DOWNLOAD_URL));
    GameModule.getGameModule().warn(I18n.t("ui.module.needsNewerShort", v.needs, VERSION));
    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), "<html>" + msg + "</html>", I18n.t("ui.module.needsNewerTitle"), JOptionPane.WARNING_MESSAGE));
    return true;
  }
  void loadState(String scen, List<String> history) {
    showQueue.clear(); ccnue.ui.BoardCanvas.brisk = false;   // the whole game comes with the state: steps still waiting are in it or replaced
    rebuildWhy = null;
    if (!undoing) clearRedo();   // a save, a resync, the other player's undo: nothing can be redone
    VersionCmd v = pendingVersion; pendingVersion = null;
    if (v != null && !v.scenario.equals(scen)) v = null;
    if (tooNew(v)) return;
    if (v != null) { if (!v.text.isEmpty()) carried.put(scen, v.text); madeWith = v.madeWith.isEmpty() ? null : v.madeWith; }
    else if (!keepCarried && (game == null || !scen.equals(scenarioName))) { madeWith = null; carried.remove(scen); }   // a game from before 0.1.146: the library's text
    String text = scenarioText(scen);
    if (text == null) { GameModule.getGameModule().warn(I18n.t(guest() ? "ui.guest.noText" : "ui.module.unknownScenario", scen)); return; }
    if (guest() && computerGame(history)) { GameModule.getGameModule().warn(I18n.t("ui.guest.computerGame")); return; }   // core standard "The Guest Module" (5): no computer player
    // another game arrives (a restart or the return game of a Match, from the other player): this game's log ends here,
    // and the new one is logged on its own
    if (game != null && !history.isEmpty() && !history.get(0).equals(game.firstAction())) AutoLog.end(game);
    if (!history.isEmpty() || !scen.equals(scenarioName)) pendingOptions = null;   // a started or other game: nothing to start here (a set-out game's options follow it: SetOutCmd)
    if (game == null || !scen.equals(scenarioName) || !history.isEmpty() && !history.get(0).equals(game.firstAction())) seatNames.clear();   // another game: its own record follows, if it has one
    try {
      // the live game goes on with fresh randomness: with Random(0), as replays use, every load or undo made the same
      // local seeds again, so the dice of solo and hot-seat games repeated after each one (Mark's Game 004, 0.1.77)
      game = Game.replay(Scenario.parse(text), history, new java.security.SecureRandom()); refreshRulesMenu();
      scenarioName = scen;
      GameTimes.game(game.firstAction());
      closeFrontDoor();   // a game opened or arriving from the server skips the start-up page
    } catch (RuntimeException ex) {
      rebuildWhy = I18n.err(game, ex);
      GameModule.getGameModule().warn(I18n.t("ui.module.rebuildFailed", rebuildWhy));
      return;
    }
    boolean ask = !undoing && !undoReceived;   // an undo (this player's or the other's) is the same game: no side question
    if (ask && OnlineTable.others().isEmpty()) GameTimes.resumed(game.firstAction(), game.historySize());   // a save or log opened to play on: a new session from the next move here
    SwingUtilities.invokeLater(() -> { showGame(); if (ask) { askSideSoon(); seatOwnerSoon(); } AutoLog.begin(scenarioName); AutoLog.flushSoon(); if (ask) alphaGameDone(); });   // the seat question first: an unseated save's log is named "Open", not this player twice   // a saved game opened: logged from here (not while a log is replayed)
  }
  /** Whether a game's record has a computer player (its START carries "AI:<side>:<level>:<version>"). */
  static boolean computerGame(List<String> history) {
    if (history.isEmpty()) return false;
    try { for (String x : Action.decode(history.get(0)).args) if (x.startsWith("AI:")) return true; return false; }
    catch (RuntimeException e) { return history.get(0).contains("AI:"); }
  }
  /** A game in progress opened with no seat taken here (a save with its seats left open, as the converted Friedland:
   *  Mark, 9 Nov 2026): ask which side to take rather than quietly playing both sides (hot-seat) and turning the board
   *  each turn. Asked once the roster from the save is in (a moment later); cancelling keeps hot-seat. */
  void askSideSoon() {
    // until it is answered nothing is shown or playable (Mark, 9 Nov 2026: the French hand showed behind the question)
    seatQuestion = game != null && game.historySize() > 0 && !replayingLog();
    javax.swing.Timer t = new javax.swing.Timer(1200, e -> {
      try {
        if (watchOnJoin && game != null && rosterSide() == null) { watchOnJoin = false; claimSide(ScenarioBrowser.OBSERVER); return; }   // Join › Watch (#352)
        if (game == null || game.historySize() == 0 || replayingLog() || rosterSide() != null || panel == null || !panel.isShowing()) return;
        // both sides held by others (a save made for named players): VASSAL's own prompt covers it; only Observer is left
        Set<String> taken = takenChoices(); if (taken.contains(ScenarioBrowser.FRENCH) && taken.contains(ScenarioBrowser.ALLIES)) return;
        changeSide();   // still watching while the question is open
      } finally { seatQuestion = false; if (panel != null) panel.refresh(); }
    });
    t.setRepeats(false); t.start();
  }
  /** Join › Watch (#352): the game received on joining is watched (an observer), with no side question. */
  volatile boolean watchOnJoin;
  /** Join (#352): this module's games open on the server; the one picked is entered (VASSAL synchronises it), then a seat. */
  void joinOnline() {
    // a game in progress here (not on the server): joining another closes it; it is in the logs (Mark, 14 Nov 2026)
    if (game != null && game.historySize() > 0 && game.phase() != Game.Phase.OVER && OnlineTable.others().isEmpty()) {
      int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.join.closesGame"), I18n.t("ui.join.title"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
      if (ok != JOptionPane.OK_OPTION) return;
    }
    openChat(CHAT_ONLINE);
    OnlineTable.join(holder, watch -> {
      watchOnJoin = watch;
      // the game comes from the players in the room (VASSAL synchronises); then a seat, or Watch (an observer)
      final long t0 = System.currentTimeMillis(); final Game before = game;
      javax.swing.Timer t = new javax.swing.Timer(500, null);
      t.addActionListener(e -> {
        boolean came = game != null && game != before;
        if (!came && System.currentTimeMillis() - t0 < 60000) return;
        t.stop(); if (!came) return;
        seatClash = null;   // a new table (or the same again): checked afresh
        String rec = recordedHolder();
        if (rec != null) {   // the game says whose seat it is (0.1.148 on): another name, at the table, is a clash
          boolean there = false; for (VASSAL.chat.Player p : OnlineTable.others()) if (rec.equals(p.getName())) there = true;
          if (there) { seatClash = rec; watchOnJoin = false; if (panel != null) panel.refresh(); clashNote(true); return; }
          if (!askHolder(rec)) { watchOnJoin = false; return; }
        } else if (!seatRecorded()) {   // a game from before the record: who is at the table, and the seats held here
          String clash = heldHere() ? null : clashHolder();   // a seat held here before: a rejoin after a dropped connection
          if (clash != null) { seatClash = clash; watchOnJoin = false; if (panel != null) panel.refresh(); clashNote(true); return; }
        }
        if (watchOnJoin) { watchOnJoin = false; claimSide(ScenarioBrowser.OBSERVER); if (panel != null) panel.refresh(); }
        else if (rosterSide() == null && !seatQuestion) {
          // both seats held (#352): the table is entered as a watcher, with no question (the room is not locked, so
          // others can watch and a seated player can rejoin after a dropped connection)
          Set<String> taken = takenChoices();
          if (taken.contains(ScenarioBrowser.FRENCH) && taken.contains(ScenarioBrowser.ALLIES)) {
            claimSide(ScenarioBrowser.OBSERVER); GameModule.getGameModule().warn(I18n.t("ui.join.full")); if (panel != null) panel.refresh();
          } else changeSide();
        }
      });
      t.start();
    }, this::playOnline);
  }
  /** New game › By email (#352): the game is logged as it is played; after your turn, send that log. */
  void byEmailNote() {
    File f = AutoLog.current;
    JOptionPane.showMessageDialog(holder, I18n.t("ui.email.note", f == null ? I18n.t("ui.email.noLog") : f.getName(), f == null ? AutoLog.base().getPath() : f.getParent()), I18n.t("ui.where.EMAIL"), JOptionPane.INFORMATION_MESSAGE);
  }
  /** A saved game in progress has just been opened and the side question may still come: watch only meanwhile. */
  volatile boolean seatQuestion;

  /**
   * Why the last action received was refused by this computer's rules check, or null if it was applied; and why the
   * last loadState could not rebuild its history. Turn-based games report another seat's refused move to the room
   * (ServerPlay, rules flags: Mark, 8 Dec 2026, "detect and record cheating").
   */
  volatile String refusedWhy, rebuildWhy;

  // ---------------------------------------------------------------- steps shown in turn (cause before effect)
  /**
   * Steps from the other player and from a log being stepped through, waiting their turn: each is applied only once the
   * board has taken in and shown the one before (its dice landed, hits fallen, moves made, sounds heard), as the game
   * rooms' steps already were (ServerPlay.startPlayer). Applied on arrival, a step replaced the dice of the one still
   * being shown while its hits fell, and several at once showed their hits and moves before their dice (review of
   * 14 Dec 2026, findings 1 and 2; Mark: "a viewer always sees a cause before its effect"). The rules are in
   * core's ccue.show.StepQueue with this board's gate, ccnue.ui.ShowSteps (brisk pace from a few waiting, a jump only past its backlog, a 9 s safety net). On the event thread.
   */
  final ccue.show.StepQueue<ActionCmd> showQueue = ccnue.ui.ShowSteps.queue(
      () -> panel == null || game == null || panel.board().caughtUp(),
      () -> panel != null && game != null && (panel.board().animating() || ccnue.ui.Sounds.pending()),
      c -> { if (game != null) applyReceived(c); }, System::currentTimeMillis);
  /** Steps are waiting their turn (the board counts as busy meanwhile: BoardCanvas.stepsWaiting). */
  boolean stepsWaiting() { return showQueue.waiting(); }
  /** Every step waiting applied now, in order (before a save, an undo, a restart, this player's own step). */
  void showAll() { showQueue.flush(); ccnue.ui.BoardCanvas.brisk = false; }

  /** Runs {@code r} once no received step waits its turn (at once if none; all applied after a minute at most). */
  void afterShowQueue(Runnable r) {
    if (!showQueue.waiting()) { r.run(); return; }
    long t0 = System.currentTimeMillis();
    javax.swing.Timer t = new javax.swing.Timer(100, null);
    t.addActionListener(e -> {
      if (showQueue.waiting() && System.currentTimeMillis() - t0 < 60000) return;
      t.stop(); showAll(); r.run();
    });
    t.start();
  }

  void receive(ActionCmd c) {
    refusedWhy = null;
    if (game == null) { GameModule.getGameModule().warn(I18n.t("ui.module.actionBeforeSetup")); return; }
    if (panel != null && SwingUtilities.isEventDispatchThread() && ccnue.ui.ViewOptions.on(ccnue.ui.ViewOptions.Opt.ANIMATION)) {
      showQueue.offer(c); return;
    }
    showAll();
    applyReceived(c);
  }
  /** One step from the other player or a log, applied here. */
  void applyReceived(ActionCmd c) {
    refusedWhy = null;
    if (game == null) return;
    clearRedo();   // another player's step: nothing here can be redone
    Action a0;
    try { a0 = Action.decode(c.action); }
    catch (RuntimeException ex) {   // an action this module cannot read: sent from a newer module (#360, #362)
      GameModule.getGameModule().warn(I18n.t("ui.sync.newerAction", VERSION));
      return;
    }
    try {
      Action a = a0;
      Decision asked = game.decision();
      game.applyRecorded(a);
      sync.applied();
      checkSecured(a);
      Side m = mySide();
      if (c.side.endsWith("*") && m != null && c.side.startsWith(m.name())) {
        assumedAt = game.historySize();
        String q = asked == null ? "" : asked.msg != null ? I18n.r(game, asked.msg) : String.valueOf(asked.prompt);
        String ans = a.type == Action.Type.RESPOND && "LEADER_CHECK".equals(a.arg(0)) ? I18n.t("ui.panel.assumeLeaderCheck")
            : a.type == Action.Type.RESPOND && asked != null ? GamePanel.respondLabel(game, asked, a.arg(0))
            : a.type == Action.Type.IGNORE_FLAGS && asked != null ? GamePanel.ignoreLabel(asked, Integer.parseInt(a.arg(0)))
            : a.type == Action.Type.LEADER_RETREAT && "OFF".equals(a.arg(0)) ? I18n.t("ui.panel.retreatOff")
            : (a.type == Action.Type.RETREAT || a.type == Action.Type.LEADER_RETREAT) ? I18n.t("ui.panel.assumedRetreat", I18n.place(game, Board.parse(a.arg(0))))
            : a.type.name();
        assumedText = q.replaceFirst("^[^:\uFF1A]*[:\uFF1A]\\s*", "") + " → " + ans;
        GameModule.getGameModule().warn(I18n.t("ui.module.assumedForYou", assumedText));
      }
    } catch (RuntimeException ex) {
      refusedWhy = I18n.err(game, ex);
      // at a table with fingerprints the copies are mended (#362); otherwise the player is told and offered the game
      if (OnlineTable.others().isEmpty()) outOfStep(refusedWhy);
      else sync.stuck();   // mended with a one-line note (#362)
    }
    timesNow(true);   // the time it arrived here
    AutoLog.actions(false);
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); AutoLog.flushSoon(); flow.afterAction(); ccue.vassal.UeDiscordStatus.changed(); });
  }

  /**
   * Open a file, Here or Online (Mark, 16 Nov 2026: "I would like to open a file to go online"). Here: VASSAL's own "Load
   * Game or Log", as before. Online: the save is chosen, a room of its own is made on the server ("Mark B's Game -
   * Friedland", as Browse scenarios › Online makes), and the game is opened in it, so whoever joins receives it and takes
   * a seat. Not while in the Main Room's way: the room comes first, then the game.
   */
  void openFile(Component owner) {
    GameModule gm = GameModule.getGameModule();
    String[] opts = { I18n.t("ui.openWhere.here"), I18n.t("ui.openWhere.online"), I18n.t("ui.panel.cancel") };
    int w = JOptionPane.showOptionDialog(owner, I18n.t("ui.openWhere.body"), I18n.t("ui.openWhere.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (w == 0) { gm.getGameState().loadGame(false); return; }
    if (w != 1) return;
    File f = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.openWhere.title"), AutoLog.base(), I18n.t("ui.openWhere.files"), "vsav", "vlog");
    if (f == null) return;
    String battle = f.getName().replaceFirst("\\.(vsav|vlog)$", "");
    try {   // the battle's name for the room, from the game in the file
      String ref = ccue.results.GameLog.parse(String.join("\u001b", ccue.vlog.SavedGame.flat(ccue.results.GameLog.decode(f.toPath()))), P_STATE.trim(), P_ACTION.trim()).scenarioRef;
      if (ref != null && !ref.isEmpty()) battle = ref.replaceFirst("\\s+\u2014\\s+.*$", "");
    } catch (Exception | LinkageError ignored) { }
    OnlineTable.host(owner, battle, this::playOnline, () -> gm.getGameState().loadGameInBackground(f));
  }

  void startNew(String scen) { startNew(scen, Collections.emptySet()); }
  /** A 12 days battle whose day has not opened for this player (scenario key): said, and not set out. */
  boolean alphaNotYet(String scen) {
    String t = scenarios().get(scen); if (t == null || ccnue.ui.ScenarioBrowser.DAYS.isEmpty()) return false;
    String code; try { code = Scenario.parse(t).code; } catch (RuntimeException e) { return false; }
    if (!ccnue.ui.ScenarioBrowser.notYet(code)) return false;
    Integer d = ccnue.ui.ScenarioBrowser.DAYS.get(code);
    panelFlash(ccnue.ui.ScenarioBrowser.lockedText(d));
    return true;
  }
  /** Options chosen in the browser for a game set out for its tour and not yet started. */
  Set<String> pendingOptions;
  /** An old game to put on the battlefield when this one starts (File › Convert a v4 or v5.1 game…). */
  LegacyImport.Pending pendingConvert;
  void startNew(String scen, Set<String> options) {
    if (scen == null) return;
    if (alphaNotYet(scen)) return;
    pendingConvert = null;
    if (setup == null) { panelFlash(I18n.t("ui.guest.cannotStart")); return; }   // the Guest Module sets out nothing
    setup.startNew(scen, options);
  }
  @Override public boolean tourWanted() { return scenarioName != null && Tours.wanted(scenarioName); }
  @Override public Boolean toursOff() { return Tours.mode() == null ? null : Tours.off(); }
  @Override public void setToursOff(boolean off) { Tours.setOff(off); }
  /** "Start game" at the end of (or during) the scenario tour. */
  @Override public Set<String> setOutOptions() { return pendingOptions; }
  @Override public boolean canStartGame() { return pendingOptions != null && !observer() && !guest(); }
  /** A set-out game arrived with its options: a player seated here may start it (the copy it came from may have left). */
  void onSetOut(SetOutCmd c) {
    if (game == null || game.historySize() > 0 || !c.scenario.equals(scenarioName)) return;
    pendingOptions = new TreeSet<>(c.options);
    LOG.info("CCNue: set-out game " + c.scenario + " arrived with its options; it can be started here");
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); });
  }
  VASSAL.configure.StringEnumConfigurer diceModeCfg;
  VASSAL.configure.BooleanConfigurer edgeBannersCfg;
  VASSAL.configure.BooleanConfigurer closeUpCfg;
  VASSAL.configure.StringEnumConfigurer noBattleCfg;
  VASSAL.configure.StringEnumConfigurer profileCfg, piecesCfg52; String[] pieceModes52;

  /**
   * The pre-game bar's Display button (Mark, 9 Dec 2026): before a game there is no battlefield and no side panel, so
   * the look is chosen here: the Style (v4, v5 or the new look), the Pieces (as the browser's map and the next game draw
   * them), and every display setting in Preferences. Each choice is the player's saved preference, as in Preferences.
   */
  JButton preGameDisplayButton(String text, Icon icon) {
    JButton b = new ccue.ui.ReadableButton(text);
    if (icon != null) { b.setIcon(icon); b.setHorizontalTextPosition(SwingConstants.RIGHT); }
    b.setToolTipText(Tip.wrap(I18n.t("ui.pregame.displayTip")));
    b.setFocusable(false);
    b.addActionListener(e -> {
      JPopupMenu pm = new JPopupMenu();
      if (profileCfg != null) {
        JMenu sm = new JMenu(I18n.t("ui.pregame.style")); sm.setToolTipText(Tip.wrap(I18n.t("ui.pregame.styleTip"))); ButtonGroup g = new ButtonGroup();
        for (String v : profileCfg.getValidValues()) {
          JRadioButtonMenuItem it = new JRadioButtonMenuItem(v, v.equals(profileCfg.getValueString()));
          it.addActionListener(ev -> { profileCfg.setValue(v); savePrefs(); ScenarioBrowser.lookChanged(); });
          g.add(it); sm.add(it);
        }
        pm.add(sm);
      }
      if (piecesCfg52 != null) {
        JMenu pc = new JMenu(I18n.t("ui.pieces")); ButtonGroup g = new ButtonGroup();
        for (String v : piecesCfg52.getValidValues()) {
          JRadioButtonMenuItem it = new JRadioButtonMenuItem(v, v.equals(piecesCfg52.getValueString()));
          it.addActionListener(ev -> { piecesCfg52.setValue(v); savePrefs(); ScenarioBrowser.lookChanged(); });
          g.add(it); pc.add(it);
        }
        pm.add(pc);
      }
      pm.addSeparator();
      JMenuItem all = new JMenuItem(I18n.t("ui.pregame.allSettings"));
      all.addActionListener(ev -> { try { gm().getPrefs().getEditor().getEditAction().actionPerformed(new java.awt.event.ActionEvent(b, java.awt.event.ActionEvent.ACTION_PERFORMED, "prefs")); } catch (RuntimeException ex) { LOG.warn("CCNue: Preferences did not open", ex); } });
      pm.add(all);
      pm.show(b, 0, b.getHeight());
    });
    return b;
  }
  static GameModule gm() { return GameModule.getGameModule(); }
  static void savePrefs() { try { gm().getPrefs().save(); } catch (Exception e) { /* written again on exit */ } }
  /** The player's style as stored: 0 v4, 1 v5, 2 the new look (what the next opening uses; STYLE is this session's). */
  static int storedStyle() { int i = styleCode == null ? -1 : Arrays.asList(STYLE_CODES).indexOf(String.valueOf(styleCode.getValueString())); return i < 0 ? STYLE : i; }
  /** Sets the style as Preferences would (its bundle now, the look at the next opening, with the restart note when the
   *  look changes): the Quick setup's v4 and v5 answers (Mark, 24 Nov 2026: "let's make this as intuitive and as easy as possible"). */
  void setStyle(int i) {
    if (profileCfg == null || i < 0 || i >= STYLE_CODES.length) return;
    String[] v = profileCfg.getValidValues(); if (i < v.length) profileCfg.setValue(v[i]);
  }
  /** Set while the profile's own choice is changed by code (the bundle is set only when the player changes it). */
  boolean profileQuiet;
  /**
   * The profile's bundle (audit fix 1): 0 coming from v4 (Legacy v4 counters, the v4 dice ribbon with no counts, v4's keys,
   * light confirmations), 1 from v5 (Legacy v5 counters, the one Roll button with the counts) and 2 the new look (its own pieces).
   * The keys and confirmations follow the profile itself; pieces and dice are set here, and stay the player's to change.
   */
  void applyProfile(int i) {
    if (i < 0) return;
    if (diceModeCfg != null) { String[] dm = diceModeCfg.getValidValues(); diceModeCfg.setValue(dm[i == 0 ? 0 : 1]); }
    if (edgeBannersCfg != null && i < 2) { edgeBannersCfg.setValue(true); ViewOptions.setQuiet(ViewOptions.Opt.EDGE_BANNERS, true); }   // the v4 and v5 styles: banners along the board edge
    if (noBattleCfg != null) { String[] nb = noBattleCfg.getValidValues(); noBattleCfg.setValue(nb[i < 2 ? 1 : 0]); }   // the v4 and v5 styles: v5's blue sign
    if (i < 2 && ccnue.ui.GamePanel.v4Hands != (i == 0)) { ccnue.ui.GamePanel.v4Hands = i == 0; if (panel != null) SwingUtilities.invokeLater(() -> panel.handStyleChanged()); }   // the style's own hand windows
    if (piecesCfg52 != null && pieceModes52 != null) {
      int at = i == 2 ? 0 : Arrays.asList(pieceModes52).indexOf(i == 0 ? "LABELS" : "V5");   // the new look: its own pieces
      String[] names = piecesCfg52.getValidValues();
      if (at >= 0 && at < names.length) piecesCfg52.setValue(names[at]);
    }
  }
  /** A v4 player's first game: the Coming from v4 aid is shown when the game starts (fix 7). */
  boolean v4Welcome;
  @Override public void startGame() {
    LOG.info("CCNue: Start game pressed (game " + (game == null ? "none" : game.historySize() + " actions") + ", options " + (pendingOptions == null ? "none" : "set") + ", side " + mySide() + ", busy " + serviceBusy + ")");
    if (game == null || game.historySize() > 0 || pendingOptions == null || serviceBusy || guest()) return;
    if (game.scenario != null && ccnue.ui.ScenarioBrowser.notYet(game.scenario.code)) { panelFlash(I18n.t("ui.browser.lockedDetail", I18n.t("ui.browser.dayN", ccnue.ui.ScenarioBrowser.DAYS.get(game.scenario.code), ccnue.ui.ScenarioBrowser.DAY_DATES.getOrDefault(ccnue.ui.ScenarioBrowser.DAYS.get(game.scenario.code), "")))); return; }
    Set<String> o = pendingOptions; pendingOptions = null;
    if (v4Welcome && o.contains(ccnue.engine.Game.CONFIRM_ROLLS)) { o = new TreeSet<>(o); o.add(ccnue.engine.Game.CONFIRM_LIGHT); }   // the answer just given: light confirmations from this game
    beginGame(game, o);
    if (v4Welcome) { v4Welcome = false; SwingUtilities.invokeLater(() -> { if (panel != null) PlayerAids.showV4(panel); }); }
  }
  void beginGame(Game g, Set<String> options) { beginGame(g, options, true); }
  /** Starts the game (the full module only: ccnue.vassal.Setup; the Guest Module cannot). */
  void beginGame(Game g, Set<String> options, boolean tryService) { if (setup != null) setup.beginGame(g, options, tryService); }
  /** Start with a prepared START action (its seed from the dice service). */
  void startWith(Action start) {
    if (game.hiddenHands() || start.args.contains(HiddenHands.OPTION)) {   // hidden hands: the opening deal from the service
      try { game.applyRecorded(start); }
      catch (HiddenHands.Need n) {
        hidden.resolve(game, start, n, () -> { try { startWith(start); } catch (IllegalArgumentException ex) { refusedLater(ex); } }, ex -> panelFlash(I18n.t("ui.hidden.serviceDown", FairPlayRefusals.why(ex))));
        return;
      }
    } else
    game.applyRecorded(start);
    afterStart();
  }
  /** The chooser's "Play in Manual": this player's sides go into Manual as soon as the game has started. */
  boolean startInManual;
  void afterStart() {
    Game g = game; String scen = scenarioName;
    if (startInManual) {
      startInManual = false;
      for (Side s : Side.values()) if (canAct(s) && !g.manual(s)) { try { g.apply(new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "1", I18n.t("ui.manual.startedReason"))); } catch (RuntimeException ex) { } }
    }
    Tours.played(scen);
    LegacyImport.apply(this, g);   // a converted game: the old position, from its side's turn start
    // Starting is sent as a full state so the opening deal travels with it
    madeWith = VERSION;   // (#360) this game was made here
    GameTimes.game(g.firstAction()); timesNow();   // timed from START
    GameModule.getGameModule().sendAndLog(stateCommand(g.encodedHistory()));
    logState(g.encodedHistory());
    showGame();
    server.afterStart();   // New game › By email: the game is held on the server from here
    SwingUtilities.invokeLater(() -> AutoLog.begin(scen, true));   // every game is logged (Documents/C&C Ultimate Edition for Vassal/Napoleonics), timed from START
  }

  // ---------------------------------------------------------------- game fingerprints and recovery (#362)
  final TableSync sync = new TableSync(new TableSync.Seam() {
    @Override public List<String> history() { return game == null ? Collections.emptyList() : game.encodedHistory(); }
    @Override public String stateDigest() { return game == null ? "" : game.stateDigest(); }
    @Override public void adopt(List<String> list) { adoptTable(list); }
    @Override public String describe(String action) { try { return Action.decode(action).type.name().toLowerCase(Locale.ROOT).replace('_', ' '); } catch (RuntimeException e) { return action; } }
    @Override public void note(String text) { GameModule.getGameModule().warn(text); }
    @Override public void reportDifference(String details) {
      int c = JOptionPane.showConfirmDialog(holder, I18n.t("ui.sync.reportAsk"), I18n.t("ui.sync.reportTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
      if (c == JOptionPane.YES_OPTION) BugReports.reportIssue(details + "\n" + (panel == null ? "" : ccnue.ui.GamePanel.debugHeader.get()));
    }
    @Override public void send(String kind, int n, String fa, String fs, List<String> list) {
      VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer();
      if (sv != null && sv.isConnected()) sv.sendToOthers(new SyncCmd(kind, myId(), n, fa, fs, list));
    }
    @Override public String myId() { VASSAL.chat.ChatServerConnection s = OnlineTable.server(); VASSAL.chat.Player me = s == null ? null : s.getUserInfo(); return me == null ? "" : me.getId(); }
    @Override public String hostId() { return OnlineTable.hostId(); }
    @Override public boolean online() { return game != null && !OnlineTable.others().isEmpty(); }
  });
  void onSync(SyncCmd y) {
    if (game == null) return;
    SwingUtilities.invokeLater(() -> {
      if (game == null) return;
      // a fingerprint is checked once the steps waiting their turn have been applied (they are not missing, only not yet
      // shown); a list or a difference first applies them, so it compares the whole game
      if (!"FP".equals(y.kind)) showAll();
      switch (y.kind) {
        case "FP": afterShowQueue(() -> { if (game != null) sync.onFp(y.from, y.n, y.fa, y.fs); }); break;
        case "ASK": sync.onAsk(y.from); break;
        case "LIST": if (y.list != null) sync.onList(y.from, y.list); break;
        case "DIFF": sync.onDiff(y.n); break;
        default: break;
      }
    });
  }
  /** This copy rebuilt on the table's list (#362): stepped back to where the copies agree and replayed; recorded in this
   *  player's log (not sent: the others have it already), with no side question. */
  void adoptTable(List<String> list) {
    boolean was = undoReceived; undoReceived = true;
    try { loadState(scenarioName, new ArrayList<>(list)); } finally { undoReceived = was; }
    sync.applied();
    VASSAL.build.module.BasicLogger bl = GameModule.getGameModule().getBasicLogger();
    try { if (bl != null && bl.isLogging()) bl.log(new StateCmd(scenarioName, new ArrayList<>(list))); } catch (RuntimeException e) { }
    AutoLog.flushSoon();
    if (panel != null) panel.refresh();
  }
  // ---------------------------------------------------------------- Get the game from… (#361): a pull, not a push
  @Override public boolean online() { return !OnlineTable.others().isEmpty(); }
  @Override public void joinGame() { joinOnline(); }
  @Override public boolean canJoinGame() { return true; }
  @Override public boolean canSaveScenario() { return canMakeScenarios() && game != null; }
  /** Save scenario: asks for its name, writes Documents/CCNUE Scenarios/<code>.txt (ScenarioWriter) and lists it in the
   *  scenario browser under My scenarios. Nothing is sent to the other players: it is the player's own file. */
  @Override public void saveScenario() {
    Game g = game; if (g == null || !g.beforeFirstCard()) return;
    JTextField nameF = new JTextField(I18n.t("ui.scenario.copyOf", g.scenario.name), 28), byF = new JTextField(localName(), 28);
    int ok = JOptionPane.showConfirmDialog(holder, new Object[] { I18n.t("ui.scenario.name"), nameF, I18n.t("ui.scenario.designer"), byF, I18n.t("ui.scenario.saveNote") },
        I18n.t("ui.scenario.save"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (ok != JOptionPane.OK_OPTION || nameF.getText().trim().isEmpty()) return;
    String code = ScenarioWriter.newCode(java.time.LocalDateTime.now());
    try {
      File f = UserScenarios.save(code, ScenarioWriter.write(g, code, nameF.getText(), byF.getText()));
      reloadScenarios();
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saved", nameF.getText().trim(), f.getPath()), I18n.t("ui.scenario.save"), JOptionPane.INFORMATION_MESSAGE);
    } catch (Exception e) {
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saveFailed", String.valueOf(e.getMessage())), I18n.t("ui.scenario.save"), JOptionPane.ERROR_MESSAGE);
    }
  }
  /** The host by default (the room's owner); at a table of three or more, the player picks whose copy to take. */
  @Override public void getGame() {
    List<VASSAL.chat.Player> others = OnlineTable.others();
    if (others.isEmpty()) { JOptionPane.showMessageDialog(holder, I18n.t("ui.module.getGameNone"), I18n.t("ui.module.getGame"), JOptionPane.INFORMATION_MESSAGE); return; }
    String owner = OnlineTable.owner();
    VASSAL.chat.Player host = others.get(0); for (VASSAL.chat.Player p : others) if (p.getId().equals(owner)) host = p;
    VASSAL.chat.Player from = host;
    if (others.size() > 1) {
      List<String> names = new ArrayList<>(); for (VASSAL.chat.Player p : others) names.add(p == host && p.getId().equals(owner) ? I18n.t("ui.module.getGameHost", p.getName()) : p.getName());
      Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.getGameAsk"), I18n.t("ui.module.getGame"), JOptionPane.QUESTION_MESSAGE, null, names.toArray(), names.get(others.indexOf(host)));
      if (pick == null) return;
      from = others.get(names.indexOf(pick.toString()));
    }
    pullFrom(from);
  }
  void pullFrom(VASSAL.chat.Player from) {
    GameModule.getGameModule().warn(I18n.t("ui.module.gotGame", from.getName()));
    OnlineTable.pullFrom(from);
  }
  /** Out of step (#361): said once for each place the copies part, with Get the game from the host offered. */
  int outOfStepAt = -1;
  void outOfStep(String why) {
    GameModule.getGameModule().warn(I18n.t("ui.module.outOfStep", why));
    if (game == null || outOfStepAt == game.historySize() || OnlineTable.others().isEmpty()) return;
    outOfStepAt = game.historySize();
    SwingUtilities.invokeLater(() -> {
      List<VASSAL.chat.Player> others = OnlineTable.others(); if (others.isEmpty()) return;
      String owner = OnlineTable.owner(); VASSAL.chat.Player host = others.get(0); for (VASSAL.chat.Player p : others) if (p.getId().equals(owner)) host = p;
      String now = I18n.t("ui.module.getGameNow", host.getName()), later = I18n.t("ui.module.getGameLater");
      int c = JOptionPane.showOptionDialog(holder, I18n.t("ui.module.outOfStepBody", why), I18n.t("ui.module.outOfStepTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, new Object[] { now, later }, now);
      if (c == 0) pullFrom(host);
    });
  }

  /** Paste mode (#391): an outside AI's advice played, said in the chat (this computer's log of the session). */
  @Override public void aiNote(String text) { GameModule.getGameModule().warn(text); }

  // ---------------------------------------------------------------- UI

  void show(String card) {
    if ("start".equals(card) && startBrowser != null) startBrowser.applyFirstBattle();   // a scenario preset since the browser was built
    SwingUtilities.invokeLater(ccue.vassal.UeDiscordStatus::changed);   // the Start Screen, the browser or the battle: the Discord status follows (once the card shows)
    // at launch a page waits, blank, until the window is fitted to it (fitWindow): laid out first in the window's old
    // size, the browser squeezed its parts on top of each other until the fit (Mark, 24 Dec 2026: "misformatted
    // (overprinting) text on text until it fully initialises")
    boolean hold = !launchFitted && !"game".equals(card) && !"empty".equals(card) && !GraphicsEnvironment.isHeadless();
    heldCard = hold ? card : null;
    if (hold && holdTimer == null) { holdTimer = new javax.swing.Timer(8000, e -> revealHeld()); holdTimer.setRepeats(false); holdTimer.start(); }   // never longer than this
    ((CardLayout) holder.getLayout()).show(holder, hold ? "empty" : card); holder.revalidate(); holder.repaint();
    PreGameBar.card(card);   // the game toolbar on the battlefield only; the pre-game bar elsewhere (Mark, 9 Dec 2026)
    if (!"empty".equals(card)) { shownCard = card; SwingUtilities.invokeLater(() -> fitWindow(card)); }
    // the 12 Days window no longer holds the module up (core v0.114.1), so a battle started, opened or joined from a menu
    // while it shows closes it, never left over the battlefield (Mark, 24 Dec 2026)
    if ("game".equals(card) && alpha()) ccue.vassal.AlphaAccess.closeDays();
    if (!"front".equals(card)) try { GameModule.getGameModule().getPlayerWindow().getRootPane().setDefaultButton(null); } catch (RuntimeException e) { }   // Enter is the Start Screen's only there
  }

  void showStart() {
    if (guest()) { showGuestStart(); return; }
    if (!rebuilding) checkServerGames();   // the Start Screen may be skipped (Start at the scenario browser): the chat still says so
    if (startCard != null) holder.remove(startCard);
    startCard = new JPanel(new GridBagLayout());
    startCard.setBackground(new Color(0x2f3b2a));
    ScenarioBrowser[] ref = new ScenarioBrowser[1];
    ScenarioBrowser.offerable = OfferWindow.channels().isEmpty() ? null : sc -> OfferWindow.any(sc, 0);   // Where › Offer: only with a place to offer
    ScenarioBrowser b = new ScenarioBrowser(new ArrayList<>(scenarios().values()), currentChoice(), takenChoices(), VERSION,
        (text, side) -> {
          // GMT: solo and computer battles need the player's own boxes; then the training path: the lessons this battle
          // uses come first (ccnue.ui.Training). Boxes first, so lessons are never offered for a battle the boxes would
          // still lock (Mark, 24 Dec 2026: "if I take the lessons ... I still won't be able to play")
          if (!mayStart(() -> ownsBoxesFor(text, ref[0]), () -> trainedFor(text, ref[0]))) return;
          GameState gs = GameModule.getGameModule().getGameState();
          if (!gs.isGameStarted()) gs.setup(true);   // shown after a game was closed: VASSAL's new game first, so it is logged and saved
          claimSide(side, false); startNew(keyOf(text), ref[0].chosenOptions());
          startInManual = ref[0].manualStart();   // (#282 stage 3) Manual from the first move: set once the game has started
          // Where (#352): Online opens the game on the server in a room of its own; By email says where its log goes
          String where = ref[0].where();
          if (ScenarioBrowser.ONLINE.equals(where) && game != null) SwingUtilities.invokeLater(() -> OnlineTable.host(holder, game.scenario.name, this::playOnline));
          // Offer (Mark, 28 Dec 2026): up on every ticked place that can play it; the first opponent to arrive takes it
          else if (ScenarioBrowser.OFFER.equals(where) && game != null) { Scenario osc = game.scenario; int seat = mySide() == Side.TOP ? 1 : 0; SwingUtilities.invokeLater(() -> OfferWindow.open(holder, osc, seat)); }
          // By email: held on the server (no files to swap) once the game starts; the log file still as before
          else if (ScenarioBrowser.EMAIL.equals(where)) { server.wanted = aiSide() == null; if (!server.wanted) SwingUtilities.invokeLater(this::byEmailNote); } });
    ref[0] = b; startBrowser = b;
    // the browser fills the window (with a margin), so the battlefield preview is as large as the screen allows
    // ‹ Start Screen at its top left (core standards, "The Start Screen and About")
    GridBagConstraints bc = new GridBagConstraints(); bc.gridy = 0; bc.anchor = GridBagConstraints.WEST; bc.insets = new Insets(8, 10, 0, 10);
    startCard.add(backToFront(), bc);
    GridBagConstraints gc = new GridBagConstraints(); gc.gridy = 1; gc.fill = GridBagConstraints.BOTH; gc.weightx = gc.weighty = 1; gc.insets = new Insets(6, 10, 10, 10);
    // the browser's own size: what its layout needs, at least 960 x 640 (the window fits it at launch, within the screen)
    Dimension nat = b.getPreferredSize();
    b.setPreferredSize(new Dimension(Math.max(960, nat.width), Math.max(640, nat.height)));
    startCard.add(b, gc);
    holder.add(startCard, "start");
    // the start-up page is the front door (#352 revised, Mark 14 Nov 2026): nothing opens behind it, and the browser
    // comes when it closes
    if (rebuilding) { if ("start".equals(shownCard)) show("start"); else { holder.revalidate(); holder.repaint(); } return; }
    show(maybeShowIntro() ? "empty" : "start");
    if (noStartScreen() && !alphaHeld) alphaAtStart();   // the browser is the trial's first page: the 12 Days window over it, after any first-run screen
  }
  /** The card the window shows now (not the empty one). */
  String shownCard;
  /** The kept layouts have been put back (ScreenLayoutsCcn): the launch size may be set after them, not before. */
  boolean layoutsStarted;
  /**
   * The window fits the page it shows (Mark, 9 Dec 2026: "when a module launches it should display it's window at the
   * lesser of max screen bound (height or width) and 'to fit' the contents of the panel being displayed"): the Start
   * Screen and the browser get the room they ask for, no more than the screen's usable area, the window centred on its
   * screen. At launch this is the size, whatever size the window had last time; later, the window only grows to fit a
   * page (it never shrinks what the player made bigger). The battlefield asks for the whole screen (maximised once).
   */
  void fitWindow(String card) {
    if (!layoutsStarted) return;   // ScreenLayoutsCcn calls again once the kept layouts are back
    try { fitTo(card); } finally { revealHeld(); }   // the page waiting for the launch fit shows now, at its size
  }
  /** The page shown at launch waits behind the blank card until the window has its launch size (show). */
  String heldCard; javax.swing.Timer holdTimer;
  void revealHeld() {
    String c = heldCard; if (c == null) return;
    heldCard = null;
    ((CardLayout) holder.getLayout()).show(holder, c); holder.revalidate(); holder.repaint();
    JButton def = GameModule.getGameModule().getPlayerWindow().getRootPane().getDefaultButton();
    if (def != null) SwingUtilities.invokeLater(def::requestFocusInWindow);   // the Start Screen's focus, asked while it was hidden
  }
  /** A page by its card name (it may be hidden). */
  Component cardPage(String card) { return "start".equals(card) ? startCard : "front".equals(card) ? frontCard : "game".equals(card) ? panel : null; }
  void fitTo(String card) {
    if ("game".equals(card)) { maximiseOnce(); return; }
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if (w == null || !w.isShowing() || (w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 && launchFitted) return;
    Component page = heldCard != null ? cardPage(heldCard) : null;
    if (page == null) for (Component c : holder.getComponents()) if (c.isVisible()) page = c;
    if (page == null || holder.getWidth() <= 0) return;
    Dimension want = page.getPreferredSize(), now = w.getSize();
    int ww = now.width - holder.getWidth() + want.width, wh = now.height - holder.getHeight() + want.height;
    GraphicsConfiguration gc = w.getGraphicsConfiguration();
    Rectangle scr = gc.getBounds(); Insets si = Toolkit.getDefaultToolkit().getScreenInsets(gc);
    Rectangle use = new Rectangle(scr.x + si.left, scr.y + si.top, scr.width - si.left - si.right, scr.height - si.top - si.bottom);
    ww = Math.min(ww, use.width); wh = Math.min(wh, use.height);
    if (launchFitted) { ww = Math.max(ww, now.width); wh = Math.max(wh, now.height); if (ww == now.width && wh == now.height) return; }
    launchFitted = true;
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) w.setExtendedState(Frame.NORMAL);
    w.setBounds(use.x + (use.width - ww) / 2, use.y + (use.height - wh) / 2, ww, wh);
    w.validate();
  }
  boolean launchFitted;
  /** Open the window maximised once (the game); later the player's own sizing is kept. */
  void maximiseOnce() {
    if (windowSized) return;
    windowSized = true;
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) == 0) w.setExtendedState(w.getExtendedState() | Frame.MAXIMIZED_BOTH);
  }

  // ---------------------------------------------------------------- sides (VASSAL player roster)

  PlayerRoster roster() { List<PlayerRoster> l = GameModule.getGameModule().getComponentsOf(PlayerRoster.class); return l.isEmpty() ? null : l.get(0); }
  static String toRoster(String choice) {
    if (choice != null && (choice.startsWith("French ") || choice.startsWith("Allies "))) return choice;   // seats: the roster name is the choice
    switch (choice) { case ScenarioBrowser.FRENCH: return "French"; case ScenarioBrowser.ALLIES: return "Allies"; case ScenarioBrowser.FRENCH_SUB: return ScenarioBrowser.FRENCH_SUB; case ScenarioBrowser.ALLIES_SUB: return ScenarioBrowser.ALLIES_SUB; case ScenarioBrowser.SOLO: return PlayerRoster.SOLO; default: return PlayerRoster.OBSERVER; }
  }
  static String toChoice(String rosterSide) {
    if (rosterSide == null) return null;
    if (rosterSide.equalsIgnoreCase("French")) return ScenarioBrowser.FRENCH;
    if (rosterSide.equalsIgnoreCase("Allies")) return ScenarioBrowser.ALLIES;
    for (String sd : ScenarioBrowser.SEAT_CHOICES) if (rosterSide.equalsIgnoreCase(sd)) return sd;
    if (rosterSide.equals(PlayerRoster.OBSERVER)) return ScenarioBrowser.OBSERVER;
    return ScenarioBrowser.SOLO;
  }
  String currentChoice() { return toChoice(rosterSide()); }
  /** Same password as a seated player who is at the table (Mark, 14 Nov 2026): VASSAL keys each seat to the password, so
   *  this screen would be taken for that player. Watched only, here, until the player sets a password of their own; the
   *  roster is never touched (it is the seated player's). A rejoin (same name, or the holder not at the table) is no clash. */
  volatile String seatClash;
  /** The side VASSAL's roster gives this screen, or Observer while its password clashes with a seated player's. */
  String rosterSide() { return seatClash != null ? PlayerRoster.OBSERVER : mySideNow(); }
  /** VASSAL's side for this screen, once its roster id is settled ({@link #seatId}). */
  static String mySideNow() { seatId(); return PlayerRoster.getMySide(); }
  /** The name of the seated player at the table who has this screen's password, if any. VASSAL writes this screen's
   *  name into the roster entry of its password as the game arrives, so the holder's name is gone from the roster: a
   *  player at the table with no roster entry of their own is the one whose seat this password took (everyone seated or
   *  watching has an entry). Only when the roster gives this screen a seat (not Observer). */
  String clashHolder() {
    PlayerRoster pr = roster(); String side = mySideNow();
    if (pr == null || side == null || side.equals(PlayerRoster.OBSERVER)) return null;
    Set<String> named = new HashSet<>(); for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (pi.playerName != null) named.add(pi.playerName);
    for (VASSAL.chat.Player p : OnlineTable.others()) if (p.getName() != null && !named.contains(p.getName())) return p.getName();
    return null;
  }
  /** Seats this computer has held, by table (room) and side (Mark, 14 Nov 2026: recovery from a disconnect): a rejoin
   *  to a seat held here is never a password clash, even with a same-password watcher at the table. Kept beside the
   *  game logs (not in VASSAL's settings), the last 50, so it lasts through a restart of VASSAL. */
  final Set<String> seatsHeld = new LinkedHashSet<>();
  boolean seatsLoaded;
  static File seatsFile() { return new File(AutoLog.base(), ".seats-held.txt"); }
  String seatKey() {
    VASSAL.chat.ChatServerConnection s = OnlineTable.server(); String side = mySideNow();
    if (s == null || !s.isConnected() || s.getRoom() == null || OnlineTable.lobby(s.getRoom()) || side == null || side.equals(PlayerRoster.OBSERVER)) return null;
    return s.getRoom().getName() + "\t" + side;
  }
  Set<String> seatsHeld() {
    if (!seatsLoaded) { seatsLoaded = true; try { File f = seatsFile(); if (f.isFile()) seatsHeld.addAll(java.nio.file.Files.readAllLines(f.toPath(), java.nio.charset.StandardCharsets.UTF_8)); } catch (Exception e) { } }
    return seatsHeld;
  }
  void noteSeatHeld() {
    if (seatClash != null || game == null) return;
    String k = seatKey(); if (k == null || seatsHeld().contains(k)) return;
    seatsHeld.add(k); while (seatsHeld.size() > 50) seatsHeld.remove(seatsHeld.iterator().next());
    try { File f = seatsFile(); f.getParentFile().mkdirs(); java.nio.file.Files.write(f.toPath(), seatsHeld, java.nio.charset.StandardCharsets.UTF_8); } catch (Exception e) { }
  }
  boolean heldHere() { String k = seatKey(); return k != null && seatsHeld().contains(k); }
  void clashNote() { clashNote(!OnlineTable.others().isEmpty()); }
  void clashNote(boolean atTable) {
    String side = mySideNow(), sd = side == null ? "" : ScenarioBrowser.sideText(toChoice(side));
    JOptionPane.showMessageDialog(holder, I18n.t(atTable ? "ui.join.samePassword" : "ui.seat.notYours", seatClash, sd), I18n.t("ui.join.samePasswordTitle"), JOptionPane.WARNING_MESSAGE);
  }
  /**
   * The roster id this screen's seats use (Mark, 8 Dec 2026, "Use Discord sign-in as player identity"). Signed in with
   * Discord: the account's ({@link ccue.vassal.AccountIdentity#rosterId}), the same on every computer, so a seat
   * follows the player and no password is ever shared or saved for it. A seat this game holds under the Vassal password
   * (an older game, or one taken without Discord) stays on that password, which the module never changes. A password
   * that copies an account's roster id (it starts "ue1:" and is not this player's) never takes a seat. VASSAL's own
   * temporary id for a seat it matched another way is kept.
   */
  static String seatId() {
    String pw = GameModule.getUserId(), temp = GameModule.getTempUserId();
    String rid; boolean on;
    try { ccue.vassal.AccountIdentity ai = ccue.vassal.AccountIdentity.get(); rid = ai.rosterId(); on = ai.signedIn(); }
    catch (RuntimeException e) { rid = null; on = false; }
    if (temp != null && !temp.equals(pw) && !temp.startsWith(ccue.vassal.AccountIdentity.ROSTER_PREFIX)) return temp;
    String own = pw == null || (pw.startsWith(ccue.vassal.AccountIdentity.ROSTER_PREFIX) && !pw.equals(rid)) ? "ue0:unusable-password" : pw;
    boolean hasRid = false, hasPw = false;
    List<PlayerRoster> rl = GameModule.getGameModule().getComponentsOf(PlayerRoster.class);
    if (!rl.isEmpty()) for (PlayerRoster.PlayerInfo pi : rl.get(0).getPlayers()) {
      if (pi.playerId == null) continue;
      if (rid != null && pi.playerId.equals(rid)) hasRid = true;
      if (pi.playerId.equals(own)) hasPw = true;
    }
    String id = hasRid ? rid : hasPw ? own : on && rid != null ? rid : own;
    if (!id.equals(pw)) GameModule.setTempUserId(id); else if (temp != null) GameModule.clearTempUserId();
    return id;
  }
  /** Who took each seat, by roster side (P_SEATS): the module's own record, saved with the game. */
  final Map<String, String> seatNames = new TreeMap<>();
  /** Whether the game records who took the seat the roster gives this screen. */
  boolean seatRecorded() { String side = mySideNow(); return side != null && seatNames.containsKey(side); }
  /** The recorded holder of the seat VASSAL's roster gives this screen (by its password), when that is another name. */
  String recordedHolder() {
    String side = mySideNow(); if (side == null || side.equals(PlayerRoster.OBSERVER)) return null;
    String n = seatNames.get(side); return n == null || n.equals(localName()) ? null : n;
  }
  /** "This seat is Mark's and your password matches: are you Mark?" Yes (a renamed player): the seat is recorded under
   *  this name, logged. No: this screen watches (seatClash). Returns true when the seat is this player's. */
  boolean askHolder(String rec) {
    String side = mySideNow(), sd = ScenarioBrowser.sideText(toChoice(side));
    int a = JOptionPane.showConfirmDialog(holder, I18n.t("ui.seat.areYou", rec, sd), I18n.t("ui.join.samePasswordTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (a == JOptionPane.YES_OPTION) {
      Map<String, String> seats = new TreeMap<>(seatNames); seats.put(side, localName());
      Command c = new SeatsCmd(seats); c.execute(); GameModule.getGameModule().sendAndLog(c);
      return true;
    }
    seatClash = rec; if (panel != null) panel.refresh(); clashNote(false);
    return false;
  }
  /** A game opened here (a save or log, by email or later): the seat VASSAL gives this screen by its password is
   *  checked against who took it. Online, Join checks it (with the players at the table). */
  void seatOwnerSoon() {
    if (!OnlineTable.others().isEmpty()) return;
    javax.swing.Timer t = new javax.swing.Timer(1500, e -> {
      if (game == null || replayingLog() || seatClash != null || !OnlineTable.others().isEmpty()) return;
      String rec = recordedHolder(); if (rec != null) askHolder(rec);
    });
    t.setRepeats(false); t.start();
  }
  /** A game started solo: no side may be taken (Mark, 4 Nov 2026). */
  boolean soloGame() { return game != null && game.option("SOLO"); }
  Set<String> takenChoices() {
    Set<String> t = new HashSet<>(); PlayerRoster pr = roster(); if (pr == null) return t;
    if (soloGame()) { t.add(ScenarioBrowser.FRENCH); t.add(ScenarioBrowser.ALLIES); t.addAll(Arrays.asList(ScenarioBrowser.SEAT_CHOICES)); }
    if (aiSide() != null) { t.add(toChoice(rosterName(aiSide()))); t.add(ScenarioBrowser.SOLO); }   // the computer's side is taken
    String me = seatId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (!me.equals(pi.playerId) && pi.getSide() != null) {
      String c = toChoice(pi.getSide()); if (ScenarioBrowser.FRENCH.equals(c) || ScenarioBrowser.ALLIES.equals(c)) t.add(c);
      // solo and sides don't mix (Mark, 3 Nov 2026): no solo once someone holds a side, no side once someone plays solo
      if (ScenarioBrowser.FRENCH.equals(c) || ScenarioBrowser.ALLIES.equals(c)) t.add(ScenarioBrowser.SOLO);
      if (ScenarioBrowser.SOLO.equals(c) && !pi.getSide().equals(PlayerRoster.OBSERVER)) { t.add(ScenarioBrowser.FRENCH); t.add(ScenarioBrowser.ALLIES); t.add(ScenarioBrowser.SOLO); }
    }
    return t;
  }
  /**
   * A battlefield set out but not started, held solo: when other players take sides, the solo player moves to the one
   * side left, or to observer when both are taken (Mark, 4 Nov 2026). Checked every couple of seconds.
   */
  final javax.swing.Timer soloWatch = new javax.swing.Timer(2000, e -> checkSoloEject());
  void checkSoloEject() {
    if (game == null || game.historySize() > 0 || !ScenarioBrowser.SOLO.equals(currentChoice())) return;
    PlayerRoster pr = roster(); if (pr == null) return;
    String me = seatId(); boolean fr = false, al = false;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      if (me.equals(pi.playerId) || pi.getSide() == null) continue;
      if (pi.getSide().equalsIgnoreCase("French")) fr = true;
      if (pi.getSide().equalsIgnoreCase("Allies")) al = true;
    }
    if (!fr && !al) return;
    String to = fr && al ? ScenarioBrowser.OBSERVER : fr ? ScenarioBrowser.ALLIES : ScenarioBrowser.FRENCH;
    claimSide(to);
    GameModule.getGameModule().warn(I18n.t("ui.module.soloMoved", choiceLabel(to)));
  }
  /** A side or a seat (not hot-seat or Observer): one player each. */
  static boolean isSeat(String choice) { return choice != null && (choice.startsWith("French") || choice.startsWith("Allies")); }
  /** The player at the table, other than this one, who holds choice, or null. */
  String holderOf(String choice) {
    PlayerRoster pr = roster(); if (pr == null) return null;
    String me = seatId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (!me.equals(pi.playerId) && pi.getSide() != null && choice.equals(toChoice(pi.getSide()))) return pi.playerName;
    return null;
  }
  /**
   * One player per seat (as CCA UE 0.1.116, from Mark's Issus Epic game, 21 Nov 2026: two players held one seat). A seat
   * chosen from a list that was open while someone else took it is refused in claimSide; two claims that cross on the
   * network are settled here, every 1.5 s: of two players in one seat, the one whose VASSAL id sorts later gives it up
   * (every copy agrees which), is told so and offered the free seats.
   */
  void seatGuard() {
    if (seatGuardBusy || seatClash != null) return;
    PlayerRoster pr = roster(); if (pr == null) return;
    String mine = currentChoice(); if (!isSeat(mine)) return;
    String me = seatId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      if (me.equals(pi.playerId) || pi.getSide() == null || !mine.equals(toChoice(pi.getSide()))) continue;
      if (me.compareTo(pi.playerId) < 0) continue;   // ours: the other copy gives it up
      boolean here = false;   // only a player at the table now (a saved game's roster keeps those who have left)
      for (VASSAL.chat.Player p : OnlineTable.others()) if (p.getName() != null && p.getName().equals(pi.playerName)) here = true;
      if (!here) continue;
      seatGuardBusy = true;
      String who = pi.playerName;
      claimSide(ScenarioBrowser.OBSERVER, false);
      SwingUtilities.invokeLater(() -> {
        try {
          GameModule.getGameModule().warn(I18n.t("ui.module.seatTaken", ScenarioBrowser.sideText(mine), who));
          if (panel != null) panel.refresh();
          changeSide();
        } finally { seatGuardBusy = false; }
      });
      return;
    }
  }
  boolean seatGuardBusy;
  final javax.swing.Timer seatWatch = new javax.swing.Timer(1500, e -> seatGuard());
  /** Take a side in the player roster (sent to the other players and logged). */
  void claimSide(String choice) { claimSide(choice, true); }
  void claimSide(String choice, boolean check) {
    PlayerRoster pr = roster(); if (pr == null || choice == null || seatClash != null) return;
    String now = currentChoice();
    if (choice.equals(now)) return;
    String held = check && isSeat(choice) ? holderOf(choice) : null;
    if (held != null) {   // taken while the list of seats was open: never two players in one seat
      String what = ScenarioBrowser.sideText(choice);
      GameModule.getGameModule().warn(I18n.t("ui.module.seatTaken", what, held));
      JOptionPane.showMessageDialog(holder, I18n.t("ui.module.seatTaken", what, held), I18n.t("ui.panel.changeSide"), JOptionPane.INFORMATION_MESSAGE);
      SwingUtilities.invokeLater(this::changeSide);
      return;
    }
    GameModule gm = GameModule.getGameModule();
    String uid = seatId();
    Command c = new PlayerRoster.Remove(pr, uid);
    String name = localName();   // the name to show in games (Quick setup; else VASSAL's name)
    c = c.append(new PlayerRoster.Add(pr, uid, name, toRoster(choice)));
    // the module's own record of who took the seat (VASSAL's roster names change as a game is opened)
    Map<String, String> seats = new TreeMap<>(seatNames);
    String was = mySideNow(); if (was != null && name.equals(seats.get(was))) seats.remove(was);
    if (!ScenarioBrowser.OBSERVER.equals(choice)) seats.put(toRoster(choice), name);
    if (!seats.equals(seatNames)) c = c.append(new SeatsCmd(seats));
    c.execute();
    gm.sendAndLog(c);
  }
  /** The other army's roster side for a two-player side ("French" and "Allies"), else null (seats of larger tables stay). */
  static String otherArmy(String rosterSide) {
    if ("French".equalsIgnoreCase(rosterSide)) return "Allies";
    if ("Allies".equalsIgnoreCase(rosterSide)) return "French";
    return null;
  }
  /**
   * Swap sides at an online table in one step (Halle return game, Mark v toganalper, 4 Dec 2026): every player holding
   * French or Allies takes the other, in one command sent to the table, with the seat record swapped to match. Each
   * player taking the other's seat in turn could not work: the seat was still held, so both claims were refused
   * ("French is already taken") and both players stayed where they were.
   */
  void swapSidesAtTable() {
    showAll();
    PlayerRoster pr = roster(); if (pr == null || seatClash != null) return;
    Command c = null;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers().clone()) {
      String to = otherArmy(pi.getSide()); if (to == null || pi.playerId == null) continue;
      Command one = new PlayerRoster.Remove(pr, pi.playerId).append(new PlayerRoster.Add(pr, pi.playerId, pi.playerName, to));
      c = c == null ? one : c.append(one);
    }
    if (c == null) return;
    Map<String, String> seats = new TreeMap<>();
    for (Map.Entry<String, String> e : seatNames.entrySet()) { String to = otherArmy(e.getKey()); seats.put(to != null ? to : e.getKey(), e.getValue()); }
    if (!seats.equals(seatNames)) c = c.append(new SeatsCmd(seats));
    c.execute();
    GameModule.getGameModule().sendAndLog(c);
  }
  @Override public void changeSide() {
    if (seatClash != null) { clashNote(); return; }
    Set<String> taken = takenChoices(); String cur = currentChoice();
    List<String> opts = new ArrayList<>();
    for (String o : new String[] { ScenarioBrowser.FRENCH, ScenarioBrowser.ALLIES, ScenarioBrowser.SOLO, ScenarioBrowser.OBSERVER }) if (!taken.contains(o)) opts.add(o);
    // shown translated; the choice IDs (also the roster mapping) stay as they are
    List<String> labels = new ArrayList<>();
    for (String o : opts) labels.add(choiceLabel(o));
    String initial = choiceLabel(cur != null && opts.contains(cur) ? cur : opts.get(0));
    Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.playAs"), I18n.t("ui.module.changeSide"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), initial);
    if (pick == null) return;
    Runnable left = hidden.leaving(); claimSide(opts.get(labels.indexOf(pick.toString()))); left.run();   // hidden hands: the seat left is free for another player
    if (game != null) AutoLog.seatsNow(game.historySize());   // the results timeline: seats from the next action on
    if (panel != null) { Side m = mySide(); panel.board().setFlipped(m == Side.TOP); panel.refresh(); }
  }
  static String choiceLabel(String choice) {
    switch (choice) {
      case ScenarioBrowser.FRENCH: return I18n.t("army.French");
      case ScenarioBrowser.ALLIES: return I18n.t("ui.module.choiceAllies");
      case ScenarioBrowser.SOLO: return I18n.t("ui.module.choiceSolo");
      case ScenarioBrowser.OBSERVER: return I18n.t("ui.module.choiceObserver");
      default: return choice;
    }
  }
  @Override public boolean isHotSeat() { return mySide() == null && !observer() && !seatsHeldByOthers() && !seatQuestion; }
  /** Other players hold a side in the roster (a game in progress opened before you have claimed your seat, Mark, 9 Nov
   *  2026): until you take a side you only watch, so no hand is shown and nothing can be played. */
  boolean seatsHeldByOthers() {
    if (game == null || game.historySize() == 0) return false;
    PlayerRoster pr = roster(); if (pr == null) return false;
    String me = seatId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (pi.getSide() != null && !me.equals(pi.playerId)) {
      String c = toChoice(pi.getSide()); if (ScenarioBrowser.FRENCH.equals(c) || ScenarioBrowser.ALLIES.equals(c)) return true;
    }
    return false;
  }
  @Override public boolean isObserver() { return observer(); }
  /** Solo, hot-seat, or against the computer with nobody else seated (CardPlays' Auto discard, Mark, 11 Nov 2026). */
  @Override public boolean soloScreen() {
    if (game == null || observer() || replayingLog()) return false;
    return Controller.soloScreen(isHotSeat() && canAct(Side.TOP) && canAct(Side.BOTTOM), mySide(), aiSide(), othersSeated());
  }
  /** Another person holds a side or a seat of one in the roster (not an observer). */
  boolean othersSeated() {
    PlayerRoster pr = roster(); if (pr == null || game == null) return false;
    String me = seatId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      if (pi.getSide() == null || me.equals(pi.playerId)) continue;
      String sd = pi.getSide().toLowerCase(Locale.ROOT);
      for (Side s : Side.values()) if (sd.startsWith(rosterName(s).toLowerCase(Locale.ROOT))) return true;
    }
    return false;
  }
  @Override public boolean replayingLog() { VASSAL.build.module.BasicLogger bl = GameModule.getGameModule().getBasicLogger(); return bl != null && bl.isReplaying(); }
  @Override public Side playerSide() { return mySide(); }
  @Override public void openDiceAudit(String g) { VASSAL.tools.BrowserSupport.openURL(DiceService.auditUrl(g)); }
  @Override public String sideLabel() { String c = currentChoice(); return c == null ? ScenarioBrowser.SOLO : c; }

  /** The game last put on Recently played. */
  String recentKey;
  boolean reviewKeys;
  void showGame() {
    if (battleNotesAction != null) battleNotesAction.setEnabled(game != null);
    if (game == null) return;
    ccue.ui.WindowNames.refresh();   // a battle open: the windows carry its id
    { String k = game.scenario.code + "|" + gameKey(game);   // a game started or opened to play on: Recently played (once per game)
      if (!replayingLog() && !k.equals(recentKey) && ScenarioBrowser.recent != null) { recentKey = k; ScenarioBrowser.recent.played(game.scenario.code); } }
    // stepping through a log: a full state in it (e.g. after an undo) only updates the game on show; the view stays as it is
    if (panel != null && replayingLog() && holder.isShowing()) { panel.refresh(); return; }
    if (panel == null) { panel = new GamePanel(this); holder.add(panel, "game"); installPointer(); }
    Side mine = mySide();
    panel.board().setFlipped(mine == Side.TOP);
    panel.refresh();
    show("game");
    maximiseOnce();
    flow.matchBegins();   // a Match game opened here: tie-breaks that differ from the standard, before the first move
  }
  boolean windowSized;

  // ---------------------------------------------------------------- Discord status

  /** The Discord asset key of this module's box art in the shared "Vassal" Discord application (Mark uploads it). */
  static final String DISCORD_ASSET = "ccn";

  /**
   * The player's Discord status (core v0.50.0 UeDiscordStatus; Mark, 27 Nov 2026; asset key "ccn", Mark: "just ccn will do"): "Playing Vassal", then
   * "C&C Napoleonics · Ligny (1815)" and "Solo · vs Bernabot · Turn 6 · French 3 – 2 British" (the battle and score from
   * the level "The game and the battle" up; the other players' names only at "Everything"). Set in Game System.
   */
  /**
   * A link the games server names for the 12 Days (its status answer's {@code links}: {"trial": ..., "findGame": ...};
   * fairplay-service 0.6.56), so a link can change without a build (Mark, 24 Dec 2026: "Module trial link should also
   * back link to bgg"); the fallback when the server names none, or before it has answered. Only https addresses.
   */
  public static String alphaLink(String key, String fallback) {
    try {
      ccue.vassal.AlphaDays d = alpha() ? alphaDays() : null; ccue.vassal.AlphaDays.Status st = d == null ? null : d.last();
      if (st == null || st.json == null) return fallback;
      java.util.regex.Matcher lm = java.util.regex.Pattern.compile("\"links\"\\s*:\\s*\\{([^{}]*)\\}").matcher(st.json);
      if (!lm.find()) return fallback;
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*\"(https://[^\"\\\\\\s]+)\"").matcher(lm.group(1));
      return m.find() ? m.group(1) : fallback;
    } catch (RuntimeException e) { return fallback; }
  }
  /** The 12 Days alpha's public download (the GitHub "alpha" release, replaced in place at each build). */
  static final String ALPHA_DOWNLOAD = "https://github.com/RiverWanderer-Vassal/ccnapoleonics-ue/releases/download/alpha/CCNapoleonicsUltimate-Alpha.vmod";
  /** The Vassal Integration Services Discord (Mark's permanent invite, to #welcome), home of #12-days-of-napoleonics. */
  static final String ALPHA_DISCORD_SERVER = "https://discord.gg/qRaz8XsRjk";
  /** Mark's invite straight to #12-days-of-napoleonics (24 Dec 2026), which Discord ends on 23 Jan 2027 21:37 UTC. */
  static final String ALPHA_DISCORD_CHANNEL = "https://discord.gg/W9FskVVQ6";
  static final java.time.Instant ALPHA_DISCORD_CHANNEL_ENDS = java.time.Instant.parse("2027-01-23T21:00:00Z");
  /** Find a game in the alpha: the 12 Days channel while its invite lasts, then the server's permanent invite. */
  public static String alphaDiscord() { return java.time.Instant.now().isBefore(ALPHA_DISCORD_CHANNEL_ENDS) ? ALPHA_DISCORD_CHANNEL : ALPHA_DISCORD_SERVER; }
  void startDiscord() {
    ccue.vassal.UeDiscordStatus.Config c = new ccue.vassal.UeDiscordStatus.Config();
    c.name = "C&C Napoleonics";
    c.discordAsset = DISCORD_ASSET;
    c.moduleUrl = ccue.vassal.UeDiscordStatus.releasesPage(DISCORD_ASSET);   // Get the module: the Guest releases (Mark, 27 Nov 2026)
    // Find a game: core's default, the C&C Discord
    if (alpha()) {
      // the 12 Days (Mark, 24 Dec 2026: "Anyone up for a game/ Find a game... ???" then "build the fixes"): the profile's
      // buttons lead to the alpha, not the Guest page and the C&C Discord: Get the module = the public alpha download,
      // Find a game = #12-days-of-napoleonics on Vassal Integration Services, where the 12 Days asks are posted
      c.moduleUrl = ALPHA_DOWNLOAD;
      c.findGameUrl = alphaLink("findGame", alphaDiscord());
    }
    c.prefsTab = SYSTEM_TAB;
    c.strings = I18n::t;
    c.game = new ccue.vassal.UeDiscordStatus.Game() {
      boolean inBattle() { return game != null && panel != null && panel.isShowing(); }
      @Override public String scenario() {
        if (!inBattle()) return null;
        Scenario s = game.scenario;
        String name = s == null || s.name == null || s.name.isEmpty() ? scenarioName : s.name;
        int year = s == null ? 0 : s.year();
        return name == null ? null : year > 0 && !name.contains(String.valueOf(year)) ? name + " (" + year + ")" : name;
      }
      @Override public String progress() {
        if (!inBattle()) return null;
        Game g = game;
        String turn = I18n.t("ui.discord.turn", g.turnLabel());
        String score = I18n.t("ui.discord.score", g.sideName(Side.TOP), g.banners(Side.TOP), g.banners(Side.BOTTOM), g.sideName(Side.BOTTOM));
        return turn + " · " + score;
      }
      @Override public String bot() { return inBattle() && aiSide() != null ? aiName() : null; }
      @Override public boolean reviewing() { return replayingLog(); }
      /** The box the scenario needs (Scenario.box(); Mark, 27 Nov 2026): ccn for the Base Game, ccn1 to ccn7. */
      @Override public String picture() {
        Scenario s = inBattle() ? game.scenario : null;
        if (s == null) return null;
        int box = s.box();
        return box == 0 ? DISCORD_ASSET : DISCORD_ASSET + box;
      }
      @Override public String pictureText() {
        Scenario s = inBattle() ? game.scenario : null;
        return s == null ? null : ccnue.ui.GmtBoxes.title(s.box());
      }
    };
    ccue.vassal.UeDiscordStatus.start(c);
  }

  // ---------------------------------------------------------------- Controller

  @Override public Game game() { return game; }
  /** Hidden hands: this computer's seat, key and own cards (HiddenPlay). */
  final HiddenPlay hidden = new HiddenPlay(HiddenPlay.of(this));
  @Override public void beforeRefresh() {
    if (game == null || !game.hiddenHands()) return;
    hidden.attach(game, handSeats(), askSeats(game));
    // hidden hands: a question asked only because a hidden card could be one that fits, when this player holds none
    // that does, is answered at once with its one other choice (the pause itself tells the opponent nothing)
    Set<String> mine = handSeats();
    Action only = game.hiddenOnlyChoice(mine::contains);
    if (only != null && onlyAt != game.historySize() && !serviceBusy) {
      onlyAt = game.historySize();
      SwingUtilities.invokeLater(() -> { if (game.hiddenOnlyChoice(mine::contains) != null && !serviceBusy) try { actLocal(only); } catch (IllegalArgumentException ex) { refusedLater(ex); } });
    }
  }
  private int onlyAt = -1;

  /** The engine side this client plays, or null for solo/hot-seat (both) or observer. */
  /** {side, seats} this computer's player holds now, for the results timeline: "*" a whole side (a two-player game);
   *  playing both sides here, "TOP+BOTTOM"; an observer, null. */
  String[] timelineSeat() {
    if (game == null) return null;
    Side m = mySide();
    if (m == null) return isHotSeat() ? new String[] { "TOP+BOTTOM", "*" } : null;
    return new String[] { m.name(), game.players() < 4 ? "*" : mySeat() };
  }
  Side mySide() {
    if (game == null) return null;
    String s = rosterSide();
    if (s == null) return null;
    for (Side sd : Side.values()) { if (rosterName(sd).equalsIgnoreCase(s)) return sd; for (String[] x : SEAT_SUFFIX) if ((rosterName(sd) + x[1]).equalsIgnoreCase(s)) return sd; }
    return null;
  }
  /** Hidden hands: the side whose hand this computer holds: its side when it sits as Commander in Chief (or in a
   *  two-player game), else null (Mark, 22 Nov 2026: teammates do not see the Commander in Chief's hand, so a
   *  commander's computer neither claims the seat nor answers for it). */
  Side handSide(Game game) {
    Side m = mySide();
    if (m == null || game == null || game.players() < 4) return m;
    return "CIC".equals(rosterSeat()) ? m : null;
  }
  /** Hidden hands: the service seats whose cards this computer holds. In two- and four-player games the side's one
   *  seat, only on the Commander in Chief's computer ({@link #handSide(Game)}); where each commander holds cards of his own
   *  (EPIC with six or eight players, Grand Battles) the seats this player sits in, and as Commander in Chief also those
   *  nobody else holds (he plays them). */
  Set<String> handSeats() { return handSeats(game); }
  /** The seats this computer asks the service as: those whose cards it holds and, with four players, a commander's own
   *  seat, which has no cards (HiddenHands.askSeats). */
  Set<String> askSeats(Game game) {
    Set<String> l = new LinkedHashSet<>(handSeats(game)); Side m = mySide();
    if (m != null && game != null && l.isEmpty()) { String x = m.name() + "_" + rosterSeat(); if (HiddenHands.askSeats(game).contains(x)) l.add(x); }
    return l;
  }
  /** The same for a game about to start (a probe with its options: Setup). */
  Set<String> handSeats(Game game) {
    Set<String> l = new LinkedHashSet<>(); Side m = mySide();
    if (m == null || game == null) return l;
    if (!HiddenHands.perSeat(game)) { Side h = handSide(game); if (h != null) l.add(game.hiddenSeatOf(h, "CIC")); return l; }
    Set<String> mine = new LinkedHashSet<>(); mine.add(rosterSeat()); mine.addAll(mySeats()); mine.add(mySeat());
    if ("CIC".equals(rosterSeat())) { for (String x : game.seats(m)) if (!seatPresent(m, x)) mine.add(x); for (String x : game.tacPlaySeats()) if (!seatPresent(m, x)) mine.add(x); }
    Set<String> known = new HashSet<>(game.hiddenSeats());
    for (String x : mine) { String k = game.hiddenSeatOf(m, x); if (known.contains(k)) l.add(k); }
    return l;
  }
  /** The seat the local player holds on his side: "SUB" for a sub-commander, "CIC" otherwise. */
  String mySeat() {
    String r = rosterSeat(); Side m = mySide();
    if (game != null && m != null) {
      String h = game.hotSeatOf(m, r); if (h != null) return h;   // hot-seating in another seat
      // Grand Battles with six players: the CIC also plays a Corps Commander; he sits in that seat except for his own
      // part of the turn (handing out the cards, the Scout choice)
      String auto = game.gbCicSeat();
      if ("CIC".equals(r) && auto != null && game.grandBattle() && !seatPresent(m, auto) && !game.cicRoleNow(m)) return auto;
    }
    return r;
  }
  /** The seat the local player took in the roster ("CIC" for the plain side). */
  String rosterSeat() {
    String s = rosterSide(); if (s == null) return "CIC";
    for (String[] x : SEAT_SUFFIX) if (s.endsWith(x[1])) return x[0];
    return "CIC";
  }
  /** Hot-seat (Mark, 4 Nov 2026): set your hand aside and take an empty seat on your side, then go back to your own. */
  @Override public void seatsMenu(JMenu menu) {
    Side m = mySide();
    if (game != null && m != null && game.players() >= 4) {
      String mine = rosterSeat(), now = mySeat();
      if (!now.equals(mine)) { JMenuItem back = new JMenuItem(I18n.t("ui.module.hotSeatBack", I18n.t("seat." + mine))); back.addActionListener(e -> act(new Action(Action.Type.SETTING, m.name(), "HOTSEAT", mine, ""))); menu.add(back); }
      for (String x : game.seats(m)) {
        if (x.equals(mine) || x.equals(now) || seatPresent(m, x) || game.hotSeatTaken(m, x)) continue;
        JMenuItem it = new JMenuItem(I18n.t("ui.module.hotSeatTake", I18n.t("seat." + x)));
        it.addActionListener(e -> act(new Action(Action.Type.SETTING, m.name(), "HOTSEAT", mine, x)));
        menu.add(it);
      }
    }
    if (menu.getItemCount() == 0) { JMenuItem none = new JMenuItem(I18n.t("ui.module.hotSeatNone")); none.setEnabled(false); menu.add(none); }
  }
  /** Roster side suffixes of the seats below the Commander in Chief (who holds the plain "French" / "Allies" side). */
  static final String[][] SEAT_SUFFIX = { { "PRU", " Prussian Commander" }, { "L", " Left Corps Commander" }, { "C", " Centre Corps Commander" }, { "R", " Right Corps Commander" }, { "SUB", " Corps Commander" },
      { "SUB", " Sub-commander" }, { "L", " Left" }, { "C", " Centre" }, { "R", " Right" } };   // the names before 0.1.59 (Mark, 4 Nov 2026: "Left Corps Commander" etc.), still read
  String seatRoster(Side s, String seat) { for (String[] x : SEAT_SUFFIX) if (x[0].equals(seat)) return rosterName(s) + x[1]; return rosterName(s); }
  /** Someone holds this seat of this side (otherwise the Commander in Chief plays it too). */
  boolean seatPresent(Side s, String seat) {
    if (soloRole() && (s == aiSide() || !mySeats().contains(seat))) return true;   // the solo role: the computer's commanders hold them
    PlayerRoster pr = roster(); if (pr == null) return false;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) for (String[] x : SEAT_SUFFIX) if (x[0].equals(seat) && (rosterName(s) + x[1]).equalsIgnoreCase(pi.getSide())) return true;
    return false;
  }
  @Override public boolean isCic() { return game == null || game.players() < 4 || mySide() == null || "CIC".equals(rosterSeat()) && game.hotSeatOf(mySide(), "CIC") == null; }
  @Override public String mySeatName() { return mySeat(); }
  @Override public boolean holdsSeat(Side s, String seat) {
    if (game == null || game.players() < 4 || mySide() == null) return true;
    if (mySide() != s) return false;
    return seat.equals(mySeat());   // another seat's hand only by hot-seating in it
  }
  @Override public boolean canActPiece(Piece p) {
    if (game == null || game.players() < 4 || mySide() == null) return true;
    String seat = game.seatOfPiece(p);
    if (seat.equals(mySeat()) || ("CIC".equals(mySeat()) && !seatPresent(p.side, seat))) return true;
    // a general whose section takes in the piece's hex or a hex next to it may act too (Mark, 22 Nov 2026: "allow it";
    // core standards "Who controls a unit in team play")
    return p.side == mySide() && game.sectionNear(mySeat(), p.hex, p.side);
  }
  /** An ORDER or UNORDER from a general who does not hold the card, for a piece in a hex shared with (or next to) his section. */
  boolean otherGeneralOrder(Action a) {
    try { Piece p = game.piece(Integer.parseInt(a.arg(0))); return p != null && mayOrderAt(p.hex); } catch (RuntimeException e) { return false; }
  }
  @Override public boolean mayOrderAt(ccnue.engine.Board.Hex h) {
    if (game == null || game.players() < 6 || mySide() == null || h == null) return false;
    Decision d = game.decision();
    if (d == null || d.kind != Decision.Kind.ORDER || d.side != mySide() || canAct(d.side)) return false;
    boolean any = false;
    for (Piece q : new Piece[] { game.unitAt(h), game.leaderAt(h) }) if (q != null && q.side == mySide() && (d.pieces.contains(q.id) || q.ordered)) any = true;
    return any && game.sectionNear(mySeat(), h, mySide());
  }
  /** Someone holds the sub-commander's seat of this side (otherwise the Commander in Chief plays it too). */
  boolean subPresent(Side s) {
    PlayerRoster pr = roster(); if (pr == null) return false;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) for (String[] x : SEAT_SUFFIX) if (x[0].equals("SUB") && (rosterName(s) + x[1]).equalsIgnoreCase(pi.getSide())) return true;
    return false;
  }
  /** A side's player in the log name: the computer "AI", the roster's player, this computer's player when he plays both
   *  sides (solo, hot-seat), else "Open" (nobody has taken the side yet: an email game). */
  String logPlayer(Side s) {
    if (s == aiSide()) return aiName();   // by its name (Mark, 15 Nov 2026), BernaBot or OrangeBot
    return humanPlayer(s);
  }
  /** A side's player as shown (the game-over and Match windows, the battle report): the computer by its name, marked
   *  (AI) (Mark, 15 Nov 2026: "call it by its name; here BernaBot (AI)"). */
  String shownPlayer(Side s) { return s == aiSide() ? aiName() + " (AI)" : logPlayer(s); }
  String humanPlayer(Side s) {
    String n = playerName(s); if (n != null && !n.trim().isEmpty()) return n;
    // a saved game opened with its seats still to choose (Friedland, 16 Nov 2026: logged as "MarkBVsMarkB"): open, filled
    // in when the seats are taken (AutoLog.fillOpen); otherwise solo or hot-seat, this player for both
    if (mySide() == null && !observer() && !seatQuestion) return localName();
    return "Open";
  }
  /** The pointer (Pointer.java): live to the other players online, and its flashes into the log (by email). */
  @Override public void openReview() { ReviewGame.open(this); }
  @Override public boolean reviewing() { return ReviewGame.on(); }
  @Override public boolean otherPlayerConnected() { return otherPlayerLive(); }
  @Override public String myName() { return localName(); }
  @Override public Object[] seatOf(String who) {
    if (game == null || who == null) return null;
    String rs = who.equals(localName()) ? rosterSide() : null;
    PlayerRoster pr = roster();
    if (rs == null && pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (who.equals(pi.playerName) && pi.getSide() != null) rs = pi.getSide();
    if (rs == null) for (Map.Entry<String, String> e : seatNames.entrySet()) if (who.equals(e.getValue())) rs = e.getKey();
    if (rs == null) return null;
    for (Side sd : Side.values()) {
      if (rosterName(sd).equalsIgnoreCase(rs)) return new Object[] { sd, Boolean.TRUE };
      for (String[] x : SEAT_SUFFIX) if ((rosterName(sd) + x[1]).equalsIgnoreCase(rs)) return new Object[] { sd, Boolean.FALSE };
    }
    return null;
  }
  void installPointer() {
    ccue.ui.WindowRules.install();   // no window of the module above another program's (core v0.31.0)
    if (!reviewKeys) { reviewKeys = true; KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> ReviewGame.key(this, e)); }
    ccue.ui.Pointer.install(new ccue.ui.Pointer.Link() {
      public void send(String where, double x, double y, boolean flash, boolean on) {
        try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new PointerCmd(me(), where, x, y, flash, on)); } catch (RuntimeException e) { }
      }
      public void mark(String where, double x, double y) {
        if (game == null || game.historySize() == 0 || replayingLog() || observer()) return;
        try { GameModule.getGameModule().sendAndLog(new PointMarkCmd(me(), where, x, y, otherPlayerLive())); } catch (RuntimeException e) { }
      }
      public String me() { return localName(); }
    });
  }
  /** The computer opponent's avatar (Mark, 17 Nov 2026: BernaBot, his namesake Marshal Bernadotte: François Kinson's portrait
   *  of 1818, public domain via Wikimedia Commons, with a cog for the automaton; CREDITS.txt). OrangeBot has none yet. */
  @Override public java.awt.image.BufferedImage avatar(Side s) {
    if (game == null || s == null || s != aiSide()) return null;
    return BOT_NAME.equals(aiName()) ? ccnue.ui.Art.get("avatar_BernaBot.png") : null;
  }
  /** Alt / Option + click (Mark, 17 Nov 2026: as VASSAL's flare): here at once, and to the other players online. */
  @Override public void flare(ccnue.engine.Board.Hex h) {
    if (panel == null || h == null) return;
    String who = localName(); panel.flareAt(h, who);
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new FlareCmd(h.toString(), who)); } catch (RuntimeException e) { }
  }
  /** A line of sight thread drawn with Cmd / Ctrl held: to the other players online (LosThread). */
  @Override public void shareLos(ccnue.engine.Board.Hex from, ccnue.engine.Board.Hex to) {
    if (from == null || to == null) return;
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new LosCmd(localName(), from.toString(), to.toString(), false)); } catch (RuntimeException e) { }
  }
  /** The tentative move on this screen (or none), to the other players online so both screens show the same board. */
  @Override public void sharePending(int history, Integer id, ccnue.engine.Board.Hex to) {
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new PendingCmd(history, id == null ? "" : id.toString(), to == null ? "" : to.toString())); } catch (RuntimeException e) { }
  }
  /** The name shown in games: the Quick setup's "Name to show in games" (Preferences › Game System), else VASSAL's name
   *  (read only; VASSAL's own setting is never changed). */
  static String localName() {
    // signed in with Discord: the account's player name, the same on every computer (Mark, 8 Dec 2026)
    try { String an = ccue.vassal.AccountIdentity.get().name(); if (an != null && !an.isEmpty()) return an; } catch (RuntimeException e) { /* not yet */ }
    CCNUEModule me = getInstance();
    String n = me != null && me.quickSetup != null ? me.quickSetup.displayName() : null;
    if (n == null || n.isEmpty()) { Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); n = rn == null ? "" : rn.toString(); }
    return n.isEmpty() ? "Player" : n;
  }
  String rosterName(Side s) { return game.scenario.sideNation.get(s) == Nation.FRENCH ? "French" : "Allies"; }
  /** Is another player (not an observer) connected to this game now? A pointer flash made then is a live game's. */
  static boolean otherPlayerLive() {
    try {
      VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer();
      if (sv == null || !sv.isConnected()) return false;
      int seated = 0;
      for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
        for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (pi.getSide() != null && !pi.getSide().isEmpty() && !PlayerRoster.OBSERVER.equals(pi.getSide())) seated++;
      return seated > 1;   // this player is one of them (an observer's flashes are not logged)
    } catch (RuntimeException e) { return false; }
  }
  /** Is a logged pointer flash shown? The player's choice this session, else shown for a game by email, hidden for a live
   *  game's (and for flashes logged before 0.1.222, which do not say). */
  static boolean showLogPointer(Boolean live) {
    ccnue.ui.ViewOptions.Opt o = ccnue.ui.ViewOptions.Opt.LOG_POINTERS;
    if (ccnue.ui.ViewOptions.chosen(o)) return ccnue.ui.ViewOptions.on(o);
    return Boolean.FALSE.equals(live);
  }

  boolean observer() {
    String s = rosterSide();
    return s != null && mySide() == null && !s.toLowerCase(Locale.ROOT).startsWith("solo") && !s.toLowerCase(Locale.ROOT).startsWith("referee") && !s.toLowerCase(Locale.ROOT).startsWith("moderator");
  }

  @Override public boolean canAct(Side s) {
    if (game == null || s == null || observer() || ReviewGame.on()) return false;   // a review game (#464): both sides watch
    if (bridgeOut != null && bridgeWaiting && !(bridgePre && preFor(game, s))) return false;   // a v4 room, the cards not drawn yet: nobody's move (Mark's test, 21 Dec 2026), but this player's own Mother Russia
    if (soloGame() && mySide() != null) return false;   // a solo game: a side taken later only watches
    Side m = mySide();
    if (m == null) return !seatsHeldByOthers() && !seatQuestion;   // solo / hot-seat: every seat (not while others hold the sides: watching)
    if (m != s) return false;
    // EPIC with 4 players: the seat that must act now (a sub-commander's turn falls to the CIC when no one holds that seat)
    Decision d = game.decision();
    if (game.players() < 4 || d == null || d.side != s) return true;
    String need = game.seatNow();
    if ("ANY".equals(need) && d.kind == Decision.Kind.RESPOND && soloRole() && matesIdleAt != game.historySize()) return false;   // his fellow commanders' Tactician cards first
    // mySeats(): a Grand Battle CIC who also plays a Corps Commander answers as CIC while sitting in that seat (the
    // other side's attacks: a stall found by the solo-role harness, 18 Dec 2026)
    return "ANY".equals(need) || need.equals(mySeat()) || mySeats().contains(need) || ("CIC".equals(mySeat()) && !seatPresent(s, need));
  }
  @Override public Side viewSide() {
    Side m = mySide();
    if (m != null) return m;
    Decision d = game.decision();
    return d != null && d.side != null ? d.side : game.active() == null ? Side.BOTTOM : game.active();
  }
  @Override public String playerName(Side s) {
    if (s != null && s == aiSide()) return aiName();
    for (VASSAL.build.module.PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (rosterName(s).equalsIgnoreCase(pi.getSide())) return pi.playerName;
    return null;
  }

  @Override public void act(Action a) {
    // by email: nothing is played while the moves made since the last visit are still being shown, or it would land on a
    // partly replayed game and be lost when the room's record rebuilds it (Neptune's two-copy test, 31 Dec 2026: a
    // Concede shown as "Game over" and then gone). The replay itself goes through the room, not here. Full build only.
    if (!alpha() && server.playingBack()) { panelFlash(I18n.t("ui.server.playBackWait")); return; }
    showAll();   // never on a position missing a step already received
    if (bridgeOut != null && bridgeWaiting && !(bridgePre && preFor(game, mySide()))) { panelFlash(I18n.t("ui.v4host.notYet")); return; }   // the v4 player still to come
    if (bridgeOut != null && bridgeHits) { panelFlash(I18n.t("ui.v4host.waitHits")); return; }   // "boardgame pace": in step with the v4 player
    // an action made while the one before is still being checked on a worker waits its turn and is then checked
    // afresh, on the position it will meet (as CCA 0.1.137; nothing is dropped)
    if (checking || !queued.isEmpty() && !queueDraining) { queued.add(a); return; }
    assuming = false;
    Decision d = game.decision();
    // play by email (Mark, 27 Nov 2026: "answering for absent opponent is the main vassal advantage for PBEM too"): a
    // retreat chosen on the battlefield for the absent opponent goes as an answer assumed for them
    if (d != null && !canAct(d.side) && answersFor(d) && (a.type == Action.Type.RETREAT || a.type == Action.Type.LEADER_RETREAT)) { assume(a); return; }
    // against a v4 player (the live bridge) the game's rule handling is the reading's: v4 has no standing choices, and
    // one here (the newer rule handling taken on a player's turn, an automatic answer) would part the two games
    if (a.type == Action.Type.SETTING && bridgeOut != null) return;
    if (a.type == Action.Type.SETTING && (mySide() == null || mySide().name().equals(a.arg(0)))) { actLocal(a); return; }   // a player's own standing choice
    boolean otherGeneral = d != null && !canAct(d.side) && (a.type == Action.Type.ORDER || a.type == Action.Type.UNORDER) && otherGeneralOrder(a);
    if (a.type != Action.Type.OVERRIDE && !otherGeneral && (d == null || !canAct(d.side))) throw new IllegalArgumentException(I18n.t("ui.module.notYourDecision"));
    if ((a.type == Action.Type.MOVES_DONE || a.type == Action.Type.COMBAT_DONE) && soloRole() && d.side == mySide() && matesIdleAt != game.historySize()) {   // the solo role: the phase ends once his fellow commanders are done too
      pendingDone = a; panelFlash(I18n.t("ui.module.matesFinishing")); if (panel != null) panel.refresh(); return;
    }
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(waitWords()); return; }
    if (aiSide() != null) { actLocal(a); return; }   // against the computer: every roll here
    if (bridgeOut != null) { actLocal(a); return; }   // against a v4 player (the live bridge): rolled here, as v4 rolls
    // legal, and does it roll or draw? Answered on a quick copy (Game.quickCopy, a fraction of a millisecond). Where the
    // game cannot be copied now (a procedure under way) or the copy refuses, the answer needs a replay of the whole game
    // (a second or more late in a Grand Battle), made on a worker (core standard "Use every core; nothing slow on the
    // event thread"; Mark, 24 Nov 2026); the click is acknowledged and the action goes on when the answer is back.
    Boolean quick = quickRandom(a);
    if (quick == null) { checkOnWorker(a); return; }
    actChecked(a, quick);
  }
  /** Does the action roll or draw, from a quick copy of the game: null when the copy cannot say (no copy now, or the
   *  copy refuses it, which only a full replay confirms). */
  Boolean quickRandom(Action a) {
    Game c = game.stepCopy();
    if (c == null) return null;
    try { return kept(a, game.historySize(), tryStep(c, game.deckSize(), a)); }
    catch (RuntimeException ex) { return null; }
  }
  /** The step made on a copy of the game: what the player sees happening in it, "Dice", "Shuffle", "Cards" (drawn) or
   *  "Moment" (rolls and draws nothing, or something else is asked for); with "!" when the step rolls or draws. Words about
   *  the game, never about how the dice are made (Mark, 28 Dec 2026: "secure roll" is jargon to a player). deck: the cards
   *  left before it. Throws when the step is not legal. */
  static String tryStep(Game c, int deck, Action a) {
    Action t = Action.decode(a.core()); int rolls = c.rolls.size(), log = c.logMsgs().size();
    if (c.hiddenHands()) {   // hidden hands: own cards named are shown; a draw or a reshuffle goes to the service
      HiddenHands.prepare(c, t);
      try { c.applyRecorded(t); }
      catch (HiddenHands.NeedDeal n) { return "Cards!"; }
      catch (HiddenHands.NeedBack n) { return "Shuffle!"; }
      catch (HiddenHands.NeedReveal | HiddenHands.NeedHandOver n) { return t.seed() != null ? "Moment!" : "Moment"; }
      return seenIn(c, rolls, log, deck) + (t.seed() != null ? "!" : "");
    }
    c.applyRecorded(t); return seenIn(c, rolls, log, deck) + (c.lastStepRevealed() ? "!" : "");
  }
  static String seenIn(Game c, int rolls, int log, int deck) {
    if (c.rolls.size() > rolls) return "Dice";
    List<ccue.engine.Msg> l = c.logMsgs();
    for (int i = Math.min(log, l.size()); i < l.size(); i++) if (l.get(i).key.equals("log.deckExhausted") || l.get(i).key.equals("log.elanReshuffle")) return "Shuffle";
    return c.deckSize() < deck ? "Cards" : "Moment";
  }
  /** The last step tried, and what is seen in it; the words while such a step is on its way. */
  String triedStep = "", triedKind = "Moment", waitKey = "Moment";
  boolean kept(Action a, int at, String k) { triedStep = at + " " + a.core(); triedKind = k.replace("!", ""); return k.endsWith("!"); }
  void waitsFor(Action a) { waitKey = triedStep.equals(game.historySize() + " " + a.core()) ? triedKind : "Moment"; }
  String waitWords() { return I18n.t("ui.module.wait" + waitKey); }
  /** An action being checked on a worker (a full replay): others made meanwhile wait in {@link #queued}. */
  boolean checking;
  final ArrayDeque<Action> queued = new ArrayDeque<>();
  boolean queueDraining;
  /** How many actions were checked on a worker (harnesses). */
  int workerChecks;
  void checkOnWorker(Action a) {
    workerChecks++;
    final Game at = game; final List<String> h = at.encodedHistory(); final String core = a.core(); final Scenario sc = at.scenario;
    checking = true; if (panel != null) panel.refresh();
    ccue.engine.Workers.run(() -> {
      Game r = at.hiddenHands() ? Game.replayHidden(sc, h, hidden::opener, mySide(), false) : Game.replay(sc, h);   // hidden hands: as this computer sees it
      return tryStep(r, r.deckSize(), Action.decode(core));   // legal? (throws if not)
    }, SwingUtilities::invokeLater, kind -> {
      checking = false;
      // another seat acted, or the game was undone or reloaded, meanwhile: checked again on the new position
      if (game != at || game.historySize() != h.size()) { queued.addFirst(a); drainQueued(); return; }
      try { actChecked(a, kept(a, h.size(), kind)); } catch (IllegalArgumentException ex) { refusedLater(ex); }
      drainQueued();
    }, ex -> { checking = false; refusedLater(ex); if (panel != null) panel.refresh(); drainQueued(); });
  }
  /** The waiting actions, each in its turn, once nothing is being checked (on the event thread). */
  void drainQueued() {
    if (queueDraining) return;
    queueDraining = true;
    try {
      while (!checking && !queued.isEmpty()) {
        Action next = queued.poll();
        try { act(next); } catch (IllegalArgumentException ex) { refusedLater(ex); }
      }
    } finally { queueDraining = false; }
    if (panel != null) panel.refresh();
  }
  /** An action refused after the click that made it had returned: shown as a refusal at the click is. */
  void refusedLater(Throwable ex) {
    if (panel != null) panel.refused(I18n.err(game, ex)); else panelFlash(I18n.err(game, ex));
  }
  /** The rest of {@link #act}, once it is known whether the action rolls or draws. */
  void actChecked(Action a, boolean random) {
    // playing online against a connected opponent: an action that rolls or draws is agreed with the opponent's client
    if (random && securePlay() && !game.hiddenHands()) { requestRoll(Action.decode(a.core())); return; }   // (hidden hands: the service, which deals the cards, makes the seed too)
    // the opponent not connected (email, offline): the dice service makes the seed
    if (random && game.diceGame() != null) { serviceRoll(Action.decode(a.core()), null); return; }
    // a game begun solo, now played from one side: register it with the dice service now and secure rolls from here on
    if (random && mySide() != null && game.diceGame() == null && !registerTried()) { registerThenRoll(Action.decode(a.core())); return; }
    // a two-sided game with neither: an unsecured roll only by agreement
    if (random && mySide() != null) { unsecuredByAgreement(Action.decode(a.core())); return; }
    actLocal(a);
  }
  /**
   * Falling back to an unsecured roll needs both players' agreement (Mark, 3 Nov 2026). With the opponent connected,
   * their client is asked; otherwise (email, offline) the roll is made here, marked unsecured, and the opponent is asked
   * to accept it when the log reaches them.
   */
  void unsecuredByAgreement(Action a) {
    if (game.option("COMPETITIVE")) { assuming = false; panelFlash(I18n.t("ui.module.competitiveSecureOnly")); return; }   // competitive: secured rolls only, the game waits
    if (opponentPresent()) {
      String id = REQ + "-u" + (++requestSeq);
      pendingUnsecured.put(id, a);
      GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "UNSECURED", mySide().name(), a.core()));
      panelFlash(I18n.t("ui.module.unsecuredAsked"));
      return;
    }
    int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.unsecuredOffline"), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
    if (ok == JOptionPane.YES_OPTION) { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }
  }
  final Map<String, Action> pendingUnsecured = new HashMap<>();
  /** Registration with the dice service was tried for this game (once per session). */
  String registerTriedFor = "";
  /** Registration was tried for this game (by its opening action), once per session. */
  boolean registerTried() { List<String> h = game.encodedHistory(); return !h.isEmpty() && h.get(0).equals(registerTriedFor); }
  void registerThenRoll(Action x) {
    List<String> h0 = game.encodedHistory(); registerTriedFor = h0.isEmpty() ? "" : h0.get(0); serviceBusy = true; waitsFor(x); panelFlash(waitWords());
    final boolean wasAssuming = assuming;
    String label = serviceLabel(game, scenarioName); final boolean solo = mySide() == null || aiSide() != null;
    new Thread(() -> {
      String gid = null; Exception err = null; try { gid = DiceService.newGame(label, solo); } catch (Exception e) { err = e; }
      final String g = gid; final Exception fail = err;
      SwingUtilities.invokeLater(() -> {
        serviceBusy = false;
        if (g != null) {
          assuming = false;   // the registration itself is nobody's assumed answer
          try { actLocal(new Action(Action.Type.SETTING, "ALL", "DICE", g)); } catch (RuntimeException ex) { assuming = wasAssuming; unsecuredByAgreement(x); return; }
          assuming = wasAssuming; serviceRoll(x, null);
        } else { assuming = wasAssuming; FairPlayRefusals.handle(fail, holder); unsecuredByAgreement(x); }
      });
    }, "ccnue-dice-register").start();
  }
  /** Waiting for the dice service. */
  boolean serviceBusy;
  /** The highest dice-service number this client has been given (numbers used by undone actions stay used). */
  int serviceHigh;
  /**
   * Ask the dice service for this action's seed (in the background), then apply it as usual. start: the options of a
   * game being started (the opening deal), or null. If the service cannot be reached, the player may roll here instead.
   */
  void serviceRoll(Action x, Set<String> start) {
    String gid = start != null ? null : game.diceGame();
    if (start != null) for (String o : start) if (o.startsWith("DICE:")) gid = o.substring(5);
    final String g = gid; final int seq = start != null ? 1 : Math.max(game.nextServiceSeq(), serviceHigh + 1); final String hash = Fair.actionHash(x.core());
    serviceBusy = true; if (start != null) waitKey = "Cards"; else waitsFor(x); panelFlash(waitWords());   // (start: the opening deal)
    new Thread(() -> {
      DiceService.Roll r = null; Exception err = null;
      for (int attempt = 0; attempt < 2 && r == null; attempt++) {   // a network failure is tried once more
        try { r = DiceService.roll(g, seq, hash); err = null; }
        catch (DiceService.Refused e) { err = e; break; }
        catch (Exception e) { err = e; }
      }
      final DiceService.Roll res = r; final Exception fail = err;
      SwingUtilities.invokeLater(() -> {
        serviceBusy = false;
        if (res != null) {
          serviceHigh = Math.max(serviceHigh, res.n);
          x.withSeed('S', res.seed, res.n + ":" + res.sig);
          try { if (start != null) startWith(x); else actLocal(x); return; }
          catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); return; }
        }
        // capacity limits and network trouble: the player may roll here (unsecured); a refused number is a fault to report
        boolean fault = fail instanceof DiceService.Refused && !((DiceService.Refused) fail).capacity() && ((DiceService.Refused) fail).status == 409;
        String why = fail == null ? "" : (fail instanceof DiceService.Refused ? ((DiceService.Refused) fail).status + ": " : "") + fail.getMessage();
        Action local = Action.decode(x.core());
        if (start != null) {   // the opening deal: start without the service (rolls are then secured between the clients, or agreed)
          panelFlash(I18n.t("ui.module.serviceNotUsed", FairPlayRefusals.banned(fail) ? FairPlayRefusals.why(fail) : why));
          Set<String> o2 = new TreeSet<>(start); o2.removeIf(z -> z.startsWith("DICE:"));
          beginGame(game, o2, false);
          SwingUtilities.invokeLater(() -> FairPlayRefusals.handle(fail, holder));
          return;
        }
        // banned (core v0.95.0): said plainly once in the chat, not "could not be reached"; then the usual agreement
        if (FairPlayRefusals.handle(fail, holder)) { unsecuredByAgreement(local); return; }
        JOptionPane.showMessageDialog(holder, I18n.t(fault ? "ui.module.serviceRefused" : "ui.module.serviceDown", why), I18n.t("ui.module.secureTitle"), fault ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE);
        unsecuredByAgreement(local);
      });
    }, "ccnue-dice").start();
  }
  /** A game between two players begun with sign-in required (FairPlaySignIn.OPTION; Mark, 31 Dec 2026: "make it
   *  mandatory", solo aside): nobody acts in it without signing in with Discord; the action is made once they have. */
  private boolean signInFirst(Action a) {
    if (game == null || !game.option(ccue.vassal.FairPlaySignIn.OPTION) || mySide() == null || a.type == Action.Type.CONCEDE || a.type == Action.Type.SETTING
        || ccue.vassal.AccountIdentity.get().signedIn()) return false;
    SwingUtilities.invokeLater(() -> ccue.vassal.FairPlaySignIn.gate(holder, I18n::t, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, null));
    return true;
  }

  /** Apply here and send to everyone (randomness, if any, made by this client: unsecured). */
  /** The live bridge: the history size at which no reaction to the v4 player's attack was last passed on. */
  int bridgeNoneAt = -1;
  void actLocal(Action a) {
    if (signInFirst(a)) return;
    Decision d = game.decision();
    if (bridgeOut != null && a.type == Action.Type.RESPOND && "NONE".equals(a.arg(0)) && d != null && d.side != null && game.active() != d.side) {
      // no reaction to the v4 player's attack: the dice are theirs, rolled in v4, and come back with the step as read
      // from the room (so it is not made here, where it would roll its own)
      if (bridgeNoneAt != game.historySize()) { bridgeNoneAt = game.historySize(); bridgeOut.accept(a.encode()); }
      return;
    }
    if (bridgeOut != null && bridgePre) {   // this player's Mother Russia before the deal: made here, sent with the Draw
      game.apply(a); clearRedo();
      if (panel != null) { if (SwingUtilities.isEventDispatchThread()) panel.refresh(); else SwingUtilities.invokeLater(panel::refresh); }
      if (!preFor(game, mySide())) SwingUtilities.invokeLater(() -> GameModule.getGameModule().warn(I18n.t("ui.v4host.preDone")));
      return;
    }
    if (game.hiddenHands()) {   // hidden hands: own cards named are shown; what the service must do first is asked, then the action is made again
      hidden.attach(game, handSeats(), askSeats(game));
      HiddenHands.prepare(game, a);
      try {
        Game c = game.stepCopy();   // what the action needs, found on a quick copy where there is one (no replay of the real game)
        if (c != null) { Action t = Action.decode(a.encode()); try { c.applyRecorded(t); } catch (HiddenHands.Need n) { if (a.seed() == null && t.seed() != null) a.withSeed('L', t.seed(), null); throw n; /* the dice this need was found with stay */ } catch (RuntimeException e) { /* the real game decides */ } }
        game.apply(a);
      }
      catch (HiddenHands.Need n) { hidden.resolve(game, a, n, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { refusedLater(ex); } }, ex -> panelFlash(I18n.t("ui.hidden.serviceDown", FairPlayRefusals.why(ex)))); return; }
    } else
    game.apply(a); // throws if illegal; on success a carries its recorded dice/draws
    clearRedo();   // a new action: what was undone can't be redone
    String sd = d == null || d.side == null ? "" : d.side.name();
    if (assuming) { assuming = false; sd += "*"; }   // an answer assumed for the opponent (play by email)
    if (bridgeOut != null) {   // the live bridge: to the hidden v4 player, who does it in v4; logged here only
      try { GameModule.getGameModule().getLogger().log(new ActionCmd(sd, a.encode())); } catch (RuntimeException ignored) { }
      bridgeOut.accept((sd.endsWith("*") ? "*" : "") + a.encode());
    } else GameModule.getGameModule().sendAndLog(new ActionCmd(sd, a.encode()));
    timesNow();
    sync.sent();   // its fingerprints follow it (#362)
    server.sent(sd);   // a game held on the server (play by email): the room gets it too
    AutoLog.actions(true);
    AutoLog.flushSoon();
    if (panel != null) { if (SwingUtilities.isEventDispatchThread()) panel.refresh(); else SwingUtilities.invokeLater(panel::refresh); }
    flow.afterAction();
  }

  // ------------------------------------------------------------------ play by email: assumed answers and forks
  /** The next action sent is an answer assumed for the opponent. */
  boolean assuming;
  /** History size just after a received answer that was assumed for the local player (the fork point), or -1. */
  int assumedAt = -1;
  String assumedText = "";
  @Override public String assumedText() { return assumedText; }
  /** Kinds of the opponent's decision that can be assumed without hidden information. */
  @Override public List<Object[]> assumable() {
    List<Object[]> l = new ArrayList<>();
    Side m = mySide(); Decision d = game == null ? null : game.decision();
    // never against the computer: a game with a bot is always played here, never by email (core principle; Mark, 3 Dec
    // 2026: "there's no assume with bots - bots are "here" games always"); answersFor already left the bot's side out
    if (m == null || d == null || d.side == null || d.side == m || aiSide() != null || opponentPresent() || observer()) return l;
    switch (d.kind) {
      case RESPOND:   // the First Strike / reaction pause: assume no reaction (the opponent's hand is not looked at)
        if (d.options.contains("NONE")) l.add(new Object[] { I18n.t("ui.panel.assumeNoReaction"), new Action(Action.Type.RESPOND, "NONE") });
        break;
      case BATTLE_BACK:
        l.add(new Object[] { I18n.t("ui.panel.assumeBattleBack"), new Action(Action.Type.RESPOND, "BB:YES") });
        l.add(new Object[] { I18n.t("ui.panel.assumeNoBattleBack"), new Action(Action.Type.RESPOND, "BB:NO") });
        break;
      case LEADER_CHECK:
        l.add(new Object[] { I18n.t("ui.panel.assumeLeaderCheck"), new Action(Action.Type.RESPOND, "LEADER_CHECK") });
        break;
      case IGNORE_FLAGS: {   // the flags it may ignore (no Tactician card or Coup de Main: they are in the opponent's hand)
        if (d.options.contains("SQUARE")) {   // a square: lose a block a flag (Iron Will counters are on the table)
          int free = 0; for (String o : d.options) if (o.startsWith("NORMAL:")) free = Integer.parseInt(o.substring(7));
          l.add(new Object[] { I18n.t("ui.panel.assumePrefix", I18n.t("ui.panel.squareTakeLoss", free, d.max - free)), new Action(Action.Type.IGNORE_FLAGS, String.valueOf(free)) });
          break;
        }
        int normal = -1, lo = 0;
        for (String o : d.options) { if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7)); if (o.startsWith("MIN:")) lo = Integer.parseInt(o.substring(4)); }
        if (normal < 0) normal = d.max;
        for (int i = lo; i <= normal; i++) l.add(new Object[] { I18n.t("ui.panel.assumePrefix", ccnue.ui.GamePanel.ignoreLabel(d, i)), new Action(Action.Type.IGNORE_FLAGS, String.valueOf(i)) });
        break;
      }
      case LEADER_RETREAT:
        if (d.options.contains("OFF")) l.add(new Object[] { I18n.t("ui.panel.assumePrefix", I18n.t("ui.panel.retreatOff")), new Action(Action.Type.LEADER_RETREAT, "OFF") });
        break;
      default:
    }
    return l;
  }
  @Override public boolean answersFor(Decision d) {
    Side m = mySide();
    if (m == null || d == null || d.side == null || d.side == m || d.side == aiSide() || opponentPresent() || observer() || ReviewGame.on() || replayingLog()) return false;
    if (bridgeOut != null) return false;   // a v4 player answers on v4's board, never assumed here (Mark, 21 Dec 2026)
    if (game.players() >= 4) return false;   // team play: the side's other seats answer
    return d.kind == Decision.Kind.RETREAT || d.kind == Decision.Kind.LEADER_RETREAT || d.kind == Decision.Kind.IGNORE_FLAGS && !d.hexes.isEmpty();
  }
  @Override public void assume(Action a) {
    Decision d = game.decision(); Side m = mySide();
    if (d == null || m == null || d.side == m || aiSide() != null) return;   // never against the computer
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(waitWords()); return; }
    try {
      Game copy = null; try { copy = game.trial(Action.decode(a.core())); } catch (HiddenHands.Need n) { /* hidden hands: legal, and a card is dealt */ }   // legal? (a quick copy, Game.trial)
      boolean random = copy == null || copy.lastStepRevealed(), quick = copy != null && copy.historySize() <= 1;   // (a quick copy keeps no record)
      if (copy == null) kept(a, game.historySize(), "Cards!"); else kept(a, game.historySize(), seenIn(copy, quick ? 0 : game.rolls.size(), quick ? 0 : game.logMsgs().size(), game.deckSize()));
      assuming = true;
      if (bridgeOut != null) { assuming = false; return; }   // the live bridge: the v4 player answers on v4's board
      if (random && game.diceGame() == null && !registerTried()) { registerThenRoll(Action.decode(a.core())); return; }
      if (random && game.diceGame() != null) { serviceRoll(Action.decode(a.core()), null); return; }
      if (random) { unsecuredByAgreement(Action.decode(a.core())); if (assuming) assuming = false; return; }
      actLocal(a);
    } catch (RuntimeException ex) { assuming = false; panelFlash(I18n.err(game, ex)); }
  }
  @Override public boolean canAnswerDifferently() {
    return game != null && assumedAt > 0 && game.historySize() == assumedAt && mySide() != null && !observer();
  }
  @Override public void answerDifferently() {
    if (!canAnswerDifferently()) return;
    int dropped = 0;
    // drop the rest of the received log: VASSAL's step forward then has nothing left (greyed out)
    VASSAL.build.module.BasicLogger bl = GameModule.getGameModule().getBasicLogger();
    if (bl != null) {
      try {
        java.lang.reflect.Field in = VASSAL.build.module.BasicLogger.class.getDeclaredField("logInput"), nx = VASSAL.build.module.BasicLogger.class.getDeclaredField("nextInput"), st = VASSAL.build.module.BasicLogger.class.getDeclaredField("stepAction");
        in.setAccessible(true); nx.setAccessible(true); st.setAccessible(true);
        @SuppressWarnings("unchecked") List<Command> li = (List<Command>) in.get(bl);
        int next = nx.getInt(bl);
        if (li != null && next < li.size()) { dropped = li.size() - next; li.subList(next, li.size()).clear(); }
        Object sa = st.get(bl); if (sa instanceof javax.swing.Action) ((javax.swing.Action) sa).setEnabled(false);
      } catch (ReflectiveOperationException | RuntimeException ex) { /* the step button stays: stepping on would replay the sender's line */ }
    }
    assumedAt = -1;
    List<String> h = game.encodedHistory();
    List<String> back = new ArrayList<>(h.subList(0, h.size() - 1));
    loadState(scenarioName, back);
    GameModule.getGameModule().sendAndLog(stateCommand(back));
    logState(back);
    GameModule.getGameModule().warn(I18n.t("ui.module.forked", dropped));
    if (panel != null) panel.refresh();
    // as at the end of a replayed log: the game is now this player's to log (VASSAL asks, per its preference)
    if (bl != null && !bl.isReplaying()) {
      GameModule mod = GameModule.getGameModule();
      if (GameModule.GameFileMode.REPLAYING_GAME.equals(mod.getGameFileMode())) mod.setGameFileMode(GameModule.GameFileMode.REPLAYED_GAME);
      SwingUtilities.invokeLater(() -> bl.queryNewLogFile(false));
    }
  }

  boolean opponentPresent() {
    Side m = mySide();
    if (m == null || GameModule.getGameModule().getServer() == null || !GameModule.getGameModule().getServer().isConnected()) return false;
    for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (rosterName(m.other()).equalsIgnoreCase(pi.getSide())) return true;
    return false;
  }

  /** The other player's undo. */
  void receiveUndo(UndoCmd u) {
    showAll();   // the steps before it applied first, in order
    if (game == null) return;
    clearRedo();
    noteUndo(u.history, u.from);
    undoReceived = true;
    try { loadState(u.scenario, u.history); } finally { undoReceived = false; }
    if (panel != null) SwingUtilities.invokeLater(panel::refresh);
  }
  /** The steps an undo takes back: kept for debugging (beside the log, and in the bug report), and taken out of the VASSAL log. */
  void noteUndo(List<String> back, String who) {
    if (game == null) return;
    List<String> h = game.encodedHistory();
    if (back.size() >= h.size()) return;
    List<String> undone = new ArrayList<>(h.subList(back.size(), h.size()));
    AutoLog.undone(back.size(), undone, who);
  }
  /** Undo and Redo (Mark, 13 Nov 2026, #332; core's Undo): the side whose limit applies here, or null for no limit
   *  (solo and hot-seat). Against the computer, the person's side: the computer's decisions are reveals. */
  Side undoSide() {
    Side m = mySide();
    if (m != null) return m;
    Side ai = aiSide();
    return ai != null ? ai.other() : null;
  }
  /** Why the last step can't be undone here, or null if it can. */
  String undoRefusal() {
    if (game == null || game.historySize() <= 1 || replayingLog()) return "";
    if (observer() || seatQuestion) return I18n.t("ui.module.undoOwnOnly");
    if (game.option("TOUCH_MOVE")) return I18n.t("ui.module.undoTouchMove");   // touch move: nothing is taken back, card play included
    Side me = undoSide();
    int n = game.historySize();
    // a declared attack is the opponent's to answer: its attacker cannot take it back (or the cards and window answers
    // that went with it) while the other side is deciding how to react (Mark, 1 Dec 2026, Epic Friedland v Lars
    // [t12.4.395]: "I was able to undo a combat after I'd confirmed it ... should be the opponent only who can undo that")
    if (attackWithOpponent(game, me, this::canAct)) return I18n.t("ui.module.undoAttackDeclared");
    if (n > game.undoLimit(me)) return null;
    return game.stepRevealed(n - 1) ? I18n.t("ui.module.undoRevealed") : I18n.t("ui.module.undoOwnOnly");
  }
  /** An attack by side me is declared and the decision is now another player's (the defender's reaction). */
  static boolean attackWithOpponent(ccnue.engine.Game game, Side me, java.util.function.Predicate<Side> canAct) {
    Object[] bp = game.battleInProgress(); if (bp == null || me == null) return false;
    ccnue.engine.Piece at = game.piece((Integer) bp[0]); ccnue.engine.Decision d = game.decision();
    return at != null && at.side == me && d != null && d.side != null && d.side != me && !canAct.test(d.side);
  }
  @Override public boolean canUndo() { return undoRefusal() == null; }
  @Override public String undoWhyNot() { return undoRefusal(); }
  @Override public int undoFloor() { return game == null ? 0 : undoRefusal() != null ? game.historySize() : Math.max(1, game.undoLimit(undoSide())); }
  @Override public int redoSteps() { return canRedo() ? redo.size() : 0; }
  @Override public void requestUndo() {
    showAll();   // Back takes back the last step received too, never one still waiting its turn (review of 14 Dec 2026)
    String why = undoRefusal();
    if (why != null) { if (!why.isEmpty()) panelFlash(why); return; }
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(waitWords()); return; }
    List<String> h = game.encodedHistory();
    String first = h.get(0);
    redo.undone(h.get(h.size() - 1), h.size());
    undoing = true;
    try { applyUndo(new ArrayList<>(h.subList(0, h.size() - 1))); } finally { undoing = false; }
    redoGame = first;
  }
  /** VASSAL's own Undo button on the toolbar, now doing UE's undo (#332), and the action it carries. VASSAL greys its
   *  button because UE's steps carry no VASSAL undo (UE undoes by replaying the game): the button is given UE's undo,
   *  under the same limit, and an undo is never logged. VASSAL's own settings are not touched. */
  javax.swing.AbstractButton vassalUndo; javax.swing.Action ueUndo; boolean vassalUndoTried;
  void syncVassalUndo() {
    if (!vassalUndoTried) { vassalUndoTried = true; hookVassalUndo(); }
    if (ueUndo != null) ueUndo.setEnabled(canUndo());
  }
  void hookVassalUndo() {
    try {
      GameModule mod = GameModule.getGameModule();
      VASSAL.build.module.BasicLogger bl = mod.getBasicLogger();
      java.lang.reflect.Field f = VASSAL.build.module.BasicLogger.class.getDeclaredField("undoAction"); f.setAccessible(true);
      javax.swing.Action va = (javax.swing.Action) f.get(bl);
      for (java.awt.Component comp : mod.getToolBar().getComponents()) {
        if (!(comp instanceof javax.swing.AbstractButton) || ((javax.swing.AbstractButton) comp).getAction() != va) continue;
        javax.swing.AbstractButton b = (javax.swing.AbstractButton) comp;
        String tip = b.getToolTipText();
        javax.swing.Action a = new javax.swing.AbstractAction() {
          @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (panel != null) panel.undoPressed(); else requestUndo(); }
        };
        a.putValue(javax.swing.Action.NAME, va.getValue(javax.swing.Action.NAME));
        a.putValue(javax.swing.Action.SMALL_ICON, va.getValue(javax.swing.Action.SMALL_ICON));
        b.setAction(a); b.setToolTipText(tip); b.setFocusable(false);
        vassalUndo = b; ueUndo = a;
        return;
      }
    } catch (ReflectiveOperationException | RuntimeException ex) { /* VASSAL's button stays as it is */ }
  }
  /** The steps undone in this game, for Redo (never in a save; cleared by any other change to the game). */
  final ccue.engine.Undo.Redo redo = new ccue.engine.Undo.Redo();
  /** The game the redo list belongs to (its first action). */
  String redoGame;
  void clearRedo() { redo.clear(); redoGame = null; }
  /** An undo of this player's is being loaded (its redo list is kept); the other player's undo is being loaded. */
  boolean undoing, undoReceived;
  @Override public boolean canRedo() {
    return game != null && !replayingLog() && redoGame != null && game.historySize() > 0 && redoGame.equals(game.firstAction()) && redo.canRedo(game.historySize());
  }
  /** Redo: the next undone step put back as it was played, with its recorded results (nothing new is rolled or drawn). */
  @Override public void requestRedo() {
    showAll();
    if (!canRedo()) return;
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(waitWords()); return; }
    int n = game.historySize();
    String step = redo.redo(n);
    if (step == null) return;
    Decision d = game.decision();
    try { game.applyRecorded(Action.decode(step)); }
    catch (IllegalArgumentException ex) { clearRedo(); panelFlash(I18n.err(game, ex)); return; }
    Side actor = game.stepActor(game.historySize() - 1);
    String sd = actor != null ? actor.name() : d == null || d.side == null ? "" : d.side.name();
    GameModule.getGameModule().sendAndLog(new ActionCmd(sd, step));   // logged again: the log shows the game as finally played
    timesNow();
    sync.sent();
    server.sent(sd);
    GameModule.getGameModule().warn(I18n.t("ui.module.redone"));
    AutoLog.actions(true);
    AutoLog.flushSoon();
    if (panel != null) panel.refresh();
    flow.afterAction();
  }

  void applyUndo(List<String> back) {
    Side m = mySide();
    noteUndo(back, m == null ? "" : m.name());
    loadState(scenarioName, back);
    GameModule.getGameModule().sendAndLog(new UndoCmd(m == null ? "" : m.name(), scenarioName, back));   // not logged (UndoCmd)
    server.undone(back.size());
    GameModule.getGameModule().warn(I18n.t("ui.module.undone"));
  }

  @Override public boolean manualRequested() {
    for (Action a : pendingOverrides.values()) if (a.args.size() > 3 && "MANUAL".equals(a.arg(1)) && !"0".equals(a.arg(3))) return true;
    return false;
  }
  @Override public void cancelManualRequest() {
    pendingOverrides.values().removeIf(a -> a.args.size() > 3 && "MANUAL".equals(a.arg(1)) && !"0".equals(a.arg(3)));
    panelFlash(I18n.t("ui.rulesOff.cancelled")); if (panel != null) panel.refresh();
  }
  @Override public void requestOverride(Action a) {
    // Manual (#282): once agreed, the Manual side's own changes are made without asking again; going back to the rules
    // (tighter) needs no one's agreement
    if (a.args.size() > 1 && "MANUAL".equals(a.arg(1)) && "0".equals(a.arg(3))) { act(a); return; }
    if (a.args.size() > 1 && !"MANUAL".equals(a.arg(1)) && game.manual(Side.valueOf(a.arg(0)))) { act(a); return; }
    // competitive: a catch-up needs the opponent's agreement, so only with the opponent connected
    if (game.option("COMPETITIVE") && "CATCHUP".equals(a.arg(1)) && !opponentPresent()) { panelFlash(I18n.t("ui.module.competitiveCatchUp")); return; }
    // ... and so does a hand correction (ANSWERS_1110, Mark, 10 Nov 2026: "allow by agreement"), but only there (Q39):
    // never with one person at the computer (solo, hot-seat: he holds both Commanders in Chief), never in a game that
    // is not competitive; in a competitive game with the opponent connected, he is asked first
    if ("DRAW".equals(a.arg(1)) || "DISCARD".equals(a.arg(1))) {
      if (!Overrides.handFixNeedsApproval(game, isHotSeat())) { act(a); return; }
      if (!opponentPresent()) { panelFlash(I18n.t("ui.module.competitiveHandFix")); return; }
    }
    if (!opponentPresent()) { act(a); return; }
    // validate locally first by applying to a copy
    try { game.tryOn(Collections.singletonList(Action.decode(a.encode()))); }   // a quick copy; a full replay only if it refuses
    catch (HiddenHands.Need n) { /* hidden hands: legal, and its card is dealt when the action is made */ }
    String id = REQ + "-" + (++requestSeq);
    pendingOverrides.put(id, a);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "OVERRIDE", mySide().name(), a.encode()));
    panelFlash(I18n.t("ui.module.overrideProposed"));
  }

  void onRequest(RequestCmd r) {
    if (game == null || mySide() == null || mySide().name().equals(r.from)) return;
    if (r.kind.equals("COMMIT")) {   // the opponent's commitment: keep it, and send ours if they do not have it yet
      boolean fresh = !r.payload.equals(peerCommit);
      peerCommit = r.payload; peerMax = r.payload;
      if (fresh) sendCommit();
      if (!awaitingCommit.isEmpty()) { List<Action> w = new ArrayList<>(awaitingCommit); awaitingCommit.clear(); SwingUtilities.invokeLater(() -> { for (Action a : w) requestRoll(a); }); }
      return;
    }
    if (r.kind.equals("ROLL")) { SwingUtilities.invokeLater(() -> answerRoll(r)); return; }
    if (r.kind.equals("RESTART")) { SwingUtilities.invokeLater(() -> flow.answerRestart(r)); return; }   // play again / change sides / Match
    if (r.kind.equals("UNSECURED")) {
      SwingUtilities.invokeLater(() -> {
        int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.askUnsecured", I18n.side(game, Side.valueOf(r.from))), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, ok == JOptionPane.YES_OPTION));
      });
      return;
    }
    SwingUtilities.invokeLater(() -> {
      String who = I18n.side(game, Side.valueOf(r.from));
      String q = r.kind.equals("UNDO") ? I18n.t("ui.module.askUndo", who, r.payload) : diceAsk(who, r.payload) != null ? diceAsk(who, r.payload) : I18n.t("ui.module.askOverride", who, describeOverride(r.payload));
      int ok = JOptionPane.showConfirmDialog(holder, q, I18n.t("ui.module.requestTitle"), JOptionPane.YES_NO_OPTION);
      GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, ok == JOptionPane.YES_OPTION));
    });
  }
  /** A count other than the rules' asked for on the 5.2 dice ribbon (the DICE override): the question in plain words,
   *  with the rules' count (the opponent judges it, before any die is thrown), or null for any other override. */
  String diceAsk(String who, String enc) {
    try {
      Action a = Action.decode(enc);
      if (a.args.size() < 5 || !"DICE".equals(a.arg(1))) return null;
      int[] st = ccnue.engine.Combat.ribbonStep(game);
      ccnue.engine.Piece p = game.piece(Integer.parseInt(a.arg(2)));
      return I18n.t("ui.module.askDice", who, Integer.parseInt(a.arg(3)), I18n.piece(game, p), st == null ? 0 : st[1]);
    } catch (RuntimeException e) { return null; }
  }
  String describeOverride(String enc) {
    Action a = Action.decode(enc);
    return I18n.t("ui.module.overrideDetail", String.join(" ", a.args.subList(1, a.args.size() - 1)), a.args.get(a.args.size() - 1));
  }
  void onReply(ReplyCmd r) {
    if (flow.onReply(r)) return;   // a restart we asked for
    if (rollPending.containsKey(r.id)) {   // the opponent's client could not answer (e.g. it restarted): ask again with its new commitment
      Action a = rollPending.remove(r.id); rollValue.remove(r.id); String pin = rollPin.remove(r.id);
      SwingUtilities.invokeLater(() -> {
        if (peerCommit != null && !peerCommit.equals(pin)) requestRoll(a);   // their new commitment has arrived already
        else { peerCommit = null; awaitingCommit.add(a); }                   // it follows their refusal
      });
      return;
    }
    if (pendingUnsecured.containsKey(r.id)) {
      Action a = pendingUnsecured.remove(r.id);
      SwingUtilities.invokeLater(() -> {
        if (!r.accepted) { panelFlash(I18n.t("ui.module.unsecuredDeclined")); return; }
        try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
      });
      return;
    }
    if (!pendingOverrides.containsKey(r.id)) return;
    Action a = pendingOverrides.remove(r.id);
    SwingUtilities.invokeLater(() -> {
      if (!r.accepted) {
        // a count turned down on the 5.2 dice ribbon: the roller is told the rules' count, and rolls it (Mark, 22 Nov 2026)
        int[] st = a.args.size() > 2 && "DICE".equals(a.arg(1)) ? ccnue.engine.Combat.ribbonStep(game) : null;
        panelFlash(st != null ? I18n.t("ui.module.diceDeclined", st[1]) : I18n.t("ui.module.declined")); if (panel != null) panel.refresh(); return;
      }
      try { act(Action.decode(a.encode())); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
      if (panel != null) panel.refresh();
    });
  }
  // ---------------------------------------------------------------- the computer opponent (AI)
  /** The START option "AI:<side>:<level>:<version>" of a game against the computer, split, or null. */
  String[] aiOption() {
    if (game == null) return null;
    for (String o : game.options()) if (o.startsWith("AI:")) { String[] f = o.split(":"); if (f.length >= 3) return f; }
    return null;
  }
  /** The side the computer plays, or null. */
  Side aiSide() { if (PUBLIC) return null;   // no computer player in the public build: its seat is open
    String[] f = aiOption(); try { return f == null ? null : Side.valueOf(f[1]); } catch (RuntimeException e) { return null; } }
  /** The computer player's name (Mark, 14 Nov 2026: "the OrangeBot (weakest) and BernaBot (stronger) - use these as
   *  the player name"): on the side bar, in the log, in its messages and in the game's results. Names, not translated. */
  /** The computer player's name, the one place it is spelt (Mark, 22 Dec 2026: "I like Bernabotte"; BernaBot before). Only
   *  shown: nothing reads it back, so games, logs and results from before keep working. */
  static final String BOT_NAME = "Bernabotte";
  static String botName(String level) { return BOT_NAME; }   // one computer opponent from 11 Dec 2026 (Mark): games set up against OrangeBot carry on with BernaBot
  /** The Players preference's opponent: Human or Bernabot; a computer level saved before 11 Dec 2026 (OrangeBot, BernaBot (Stronger)) is Bernabot. */
  static int opponentIndex(String[] opps, String v) {
    int i = Arrays.asList(opps).indexOf(v); if (i >= 0) return i;
    return v != null && (v.equals(I18n.t("ui.browser.opponent.STANDARD")) || v.equals(I18n.t("ui.browser.opponent.STRONGER"))) ? 1 : 0;
  }
  String aiName() { return botName(aiLevel()); }
  /** STANDARD (the heuristic player) or STRONGER (the look-ahead player). */
  String aiLevel() { String[] f = aiOption(); return f == null ? "STANDARD" : f[2]; }
  boolean aiThinking; int aiGen; long aiNext; Game aiFor; Object aiBot;
  /** The computer's side in a game of 6 or 8 players: one bot for each of its commanders, each acting on its own (Mark, 18 Dec 2026). */
  SeatBots aiSeats;
  /** The pause after each of the computer's steps (Preferences: Slow, Normal, Fast), in ms. */
  static final int[] AI_PACE_MS = { 2500, 1200, 400 };
  int aiPaceMs = AI_PACE_MS[1];
  /** The history size after the computer's last step, and the one it last waited at before answering the player. */
  int aiAfterOwn = -1, aiWaitedAt = -1, aiRollsAt = -1;
  /** A further pause for each roll beyond the first since the computer last looked (First Strike, then the attacker's roll),
   *  so the dice tray can show each in turn (BoardCanvas.ROLL_STEP_MS). */
  long extraRollsMs() { int n = game.rolls.size(), x = aiRollsAt < 0 ? 0 : Math.max(0, Math.min(3, n - aiRollsAt - 1)); aiRollsAt = n; return (long) x * ccnue.ui.BoardCanvas.rollStepMs(); }
  /** Checked five times a second: when the decision is the computer's, it chooses in the background (on a copy of the
   *  game, so the display goes on) and its choice is applied here, after a short pause so each step can be seen. */
  final javax.swing.Timer aiTimer = new javax.swing.Timer(200, e -> aiStep());
  /** Stepping through the computer's turn (core v0.82.0 BotSteps): its chosen step, waiting for Next move, or null. */
  Runnable aiHeld;
  /** EPIC with 6 or 8 players: the computer's side is a bot for each commander, playing together (Mark, 18 Dec 2026).
   *  Paired games against one bot for the side: 6 players 60.5% of 580, 8 players 57.8% of 495; but on the Grand Battle
   *  board with eight seats 41.9% of 267, and at 4 players 45%, so those keep the one bot. */
  /** The solo role (Mark, 18 Dec 2026): against the computer in a game of 4, 6 or 8 players the player takes one seat;
   *  the computer plays the other side and the rest of the player's own side, a bot for each of his fellow commanders,
   *  playing together but never seeing his own Tactician cards (GameCopy.hideSeats). */
  boolean soloRole() { return game != null && game.players() > 2 && aiSide() != null && mySide() == aiSide().other(); }
  /** The seats the player holds in the solo role: his own, and the Corps Commander seat a Grand Battle CIC also plays. */
  Set<String> mySeats() {
    Set<String> l = new HashSet<>(); l.add(rosterSeat());
    String auto = game == null ? null : game.gbCicSeat();
    if ("CIC".equals(rosterSeat()) && auto != null && game.grandBattle()) l.add(auto);
    return l;
  }
  /** The player's fellow commanders (the solo role). */
  SeatBots aiMates;
  /** The history size at which the fellow commanders last found nothing to do (they wait for the player), or -1. */
  int matesIdleAt = -1;
  /** The player's Done for movement or battles, held until his fellow commanders have finished theirs. */
  Action pendingDone;
  /** Is it the fellow commanders' part now? Not on the player's own decision, nor once they wait for him (his held Done then goes). */
  boolean matesTurn(Decision d) {
    int h = game.historySize();
    if (pendingDone != null && (d.kind != Decision.Kind.MOVE && d.kind != Decision.Kind.COMBAT || (pendingDone.type == Action.Type.MOVES_DONE) != (d.kind == Decision.Kind.MOVE))) pendingDone = null;
    if (matesIdleAt == h) {
      if (pendingDone != null) { Action a = pendingDone; pendingDone = null; try { actLocal(a); } catch (RuntimeException ignored) { } if (panel != null) panel.refresh(); }
      return false;
    }
    String need = game.seatNow();
    return "ANY".equals(need) || !mySeats().contains(need);
  }
  /** The fellow commanders' step: on a copy with the player's own cards hidden; nothing to do means they wait for him. */
  void matesStep(Side me) {
    if (aiMates == null) {
      int cores = Runtime.getRuntime().availableProcessors();
      aiMates = new SeatBots(AiRecord.gameKey(game.encodedHistory()).hashCode() * 31L + 7, Math.max(1, Math.min(3, cores - 1)));
      aiMates.only = me; aiMates.leave.addAll(mySeats());
    }
    aiThinking = true; final int gen = ++aiGen; final Game live = game; final List<String> hist = live.encodedHistory(); final SeatBots b = aiMates; final Set<String> hide = mySeats();
    if (panel != null) panel.refresh();
    Thread t = new Thread(() -> {
      List<Action> l = new ArrayList<>(); boolean idle = false; Throwable err = null;
      try {
        Game copy = Game.replay(live.scenario, hist);
        GameCopy.hideSeats(copy, me, hide, new Random(AiRecord.gameKey(hist).hashCode() + hist.size()));
        synchronized (b) { l = b.stepActions(copy); idle = b.waiting || l.isEmpty(); }
      } catch (Throwable x) { err = x; }
      final List<Action> acts = l; final boolean wait = idle; final Throwable fail = err;
      SwingUtilities.invokeLater(() -> {
        aiThinking = false;
        if (gen != aiGen || game != live || game.historySize() != hist.size()) { if (panel != null) panel.refresh(); return; }   // the player acted meanwhile: think again
        aiNext = System.currentTimeMillis() + aiPaceMs;
        if (fail != null) { aiNext += 3000; panelFlash(I18n.t("ui.module.aiFailed", String.valueOf(fail))); if (panel != null) panel.refresh(); return; }
        if (wait) { matesIdleAt = hist.size(); if (panel != null) panel.refresh(); return; }
        Runnable apply = () -> { for (Action x : acts) if (game == live) aiApply(x, "", me); };
        if (!ccue.seat.BotSteps.SHARED.mayStep()) {
          aiHeld = () -> { if (gen != aiGen || game != live || !game.encodedHistory().equals(hist)) { if (panel != null) panel.refresh(); return; } apply.run(); };
          if (panel != null) panel.refresh();
          return;
        }
        apply.run();
      });
    }, "ccnue-ai-mates");
    t.setDaemon(true); t.start();
  }
  static boolean seatBotsHere(Game g) { return g.players() >= 6 && !g.board.isGrand(); }
  /** The computer's turn-ending step, waiting while its card is still shown (core v0.204.0, {@code ComputerSeat.CARD_WAIT_MS}), or null. */
  Runnable aiCardWait; long aiCardBy; Side aiCardSide;
  /**
   * Mark, 31 Dec 2026: "the bot should pause for 5 seconds before ending a turn if a card is still displayed on any other
   * player screen". A game against the computer is played on this screen (bot games are here games), so the card shown
   * is this battlefield's: the step that ends the computer's turn waits while its card is still landed here, up to 5 s,
   * and not at all once the player has put it away. The turn's end then clears it (core {@code CardLanding.sendOffAll}).
   */
  void cardWait(boolean ending, Side s, Game live, List<String> hist, int gen, Runnable apply) {
    if (!ending || !cardShown(s)) { apply.run(); return; }
    aiCardSide = s; aiCardBy = System.currentTimeMillis() + ccue.seat.ComputerSeat.CARD_WAIT_MS;
    aiCardWait = () -> { if (gen != aiGen || game != live || !game.encodedHistory().equals(hist)) { if (panel != null) panel.refresh(); return; } apply.run(); };
  }
  boolean cardShown(Side s) { return panel != null && s != null && panel.board().cardShown(s); }
  /** Does this step (and the ones chosen with it) end the turn? Tried on a copy of the game: the turn or the side to play changes. */
  static boolean endsTurn(Scenario sc, List<String> hist, Action a, List<Action> more) {
    try {
      Game p = Game.replay(sc, hist); int t = p.turn(); Side act = p.active();
      // on fresh copies: applying an action writes its dice on it, and the copy's are always the same, so the real step
      // must never be the object tried here (Mark's Marengo games, 2 Jan 2027: every roll Bernabotte set off was the same)
      p.apply(a.fresh()); for (Action x : more) p.apply(x.fresh());
      return p.turn() != t || p.active() != act || p.phase() == Game.Phase.OVER;
    } catch (RuntimeException ex) { return false; }
  }
  /**
   * Enlarge cards on hover (Mark, 31 Dec 2026, "zoom - yes happy"; core v0.205.0 CardZoom): Automatic (the default:
   * only a card too small to read on this screen), Always, Never, in place of the tick "Hover: enlarged cards". Every
   * player is moved to Automatic once, whatever the old tick said. The old tick follows it (on unless Never), so the
   * Classic look's settings and any test that reads it still agree.
   */
  void cardZoomPref(GameModule gm) {
    String[] modes = ccue.ui.CardZoom.MODES, labels = new String[modes.length];
    for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.cardZoom." + modes[i]);
    VASSAL.configure.StringConfigurer moved = new VASSAL.configure.StringConfigurer("ccnue." + ccue.ui.CardZoom.MOVED, null, "");
    gm.getPrefs().addOption(null, moved);
    VASSAL.configure.StringEnumConfigurer cz = new VASSAL.configure.StringEnumConfigurer("ccnue." + ccue.ui.CardZoom.PREF, I18n.t("ui.cardZoom.label"), labels);
    cz.setValue(labels[0]);
    opt(gm, UI_TAB, cz, labels[0]);
    java.util.function.Function<String, String> mode = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) return modes[i]; return modes[0]; };
    ccue.ui.CardZoom.migrateOnce(k -> k.equals(ccue.ui.CardZoom.MOVED) ? moved.getValueString() : mode.apply(cz.getValueString()),
        (k, v) -> { if (k.equals(ccue.ui.CardZoom.MOVED)) moved.setValue(v); else cz.setValue(labels[Arrays.asList(modes).indexOf(v)]); });
    Runnable ap = () -> { ccue.ui.CardZoom.set(ccue.ui.CardZoom.parse(mode.apply(cz.getValueString()))); ViewOptions.setQuiet(ViewOptions.Opt.CARD_ZOOM, ccue.ui.CardZoom.mode() != ccue.ui.CardZoom.Mode.NEVER); };
    ap.run(); prefsApply.add(ap); cz.addPropertyChangeListener(e -> ap.run());
    ccnue.ui.GamePanel.cardZoomSaver = m -> { cz.setValue(labels[Arrays.asList(modes).indexOf(m.name())]); savePrefs(); };
  }
  /** Played card: how to put it away: On hover (default) / Always / Off (core v0.207.0; Mark, 31 Dec 2026: "build this
   *  way, not forgetting card zoom"). The old tick's "off" is carried over once; the count of cards seen is kept. */
  void cardHintPref(GameModule gm) {
    String[] modes = ccue.ui.CardLanding.HINT_MODES, labels = new String[modes.length];
    for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.cardHint." + modes[i]);
    VASSAL.configure.StringConfigurer seen = new VASSAL.configure.StringConfigurer("ccnue." + ccue.ui.CardLanding.HINT_SEEN_PREF, null, "");
    gm.getPrefs().addOption(null, seen);
    String old = gm.getPrefs().getStoredValue("ccnue." + ViewOptions.Opt.CARD_HINTS.name());   // the old tick, if it was ever saved
    VASSAL.configure.StringEnumConfigurer ch = new VASSAL.configure.StringEnumConfigurer("ccnue." + ccue.ui.CardLanding.HINT_PREF, I18n.t("ui.cardHint.label"), labels);
    boolean fresh = gm.getPrefs().getStoredValue("ccnue." + ccue.ui.CardLanding.HINT_PREF) == null;
    String first = labels[ccue.ui.CardLanding.fromOldTick(old == null ? null : Boolean.valueOf(old)).ordinal()];
    ch.setValue(first);
    opt(gm, UI_TAB, ch, first);
    if (fresh) ch.setValue(first);
    java.util.function.Function<String, ccue.ui.CardLanding.Hint> mode = v -> { for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) return ccue.ui.CardLanding.Hint.valueOf(modes[i]); return ccue.ui.CardLanding.Hint.HOVER; };
    Runnable ap = () -> { ccue.ui.CardLanding.hint = mode.apply(ch.getValueString()); ViewOptions.setQuiet(ViewOptions.Opt.CARD_HINTS, ccue.ui.CardLanding.hint != ccue.ui.CardLanding.Hint.OFF); };
    ap.run(); prefsApply.add(ap); ch.addPropertyChangeListener(e -> ap.run());
    ccue.ui.CardLanding.hintSeen = () -> { try { return Integer.parseInt(seen.getValueString()); } catch (RuntimeException e) { return 0; } };
    ccue.ui.CardLanding.hintSeenSet = n -> { seen.setValue(Integer.toString(n)); savePrefs(); };
    ccnue.ui.GamePanel.cardHintSaver = m -> { ch.setValue(labels[m.ordinal()]); savePrefs(); };
  }
  void aiStep() {
    try { watchFirstBattle(); } catch (RuntimeException ignored) { }   // the first battles' hints (never in the bot's way)
    if (aiCardWait != null) {   // its turn's last step waits until its card has been put away, or 5 s
      if (System.currentTimeMillis() < aiCardBy && cardShown(aiCardSide)) return;
      Runnable r = aiCardWait; aiCardWait = null; r.run(); return;
    }
    Side s = aiSide();
    if (aiHeld != null) {   // paused: its step waits for Next move (at once) or Auto (after its pace), and the board's showing
      ccue.seat.BotSteps st = ccue.seat.BotSteps.SHARED;
      if (!st.mayStep() || (!st.granted() && System.currentTimeMillis() < aiNext)) return;
      if (panel != null && panel.board().busy() && System.currentTimeMillis() < aiNext + ccnue.ui.BoardCanvas.HOLD_MAX_MS) return;
      Runnable r = aiHeld; aiHeld = null; r.run(); return;
    }
    if (s == null || aiThinking || game == null || pendingOptions != null || mySide() != s.other()) return;
    Decision d = game.decision();
    boolean go = ccue.seat.BotSteps.SHARED.granted();   // Next move: no pace to wait out
    boolean mates = d != null && d.side == s.other() && soloRole();   // the solo role: the player's fellow commanders
    if (mates && !matesTurn(d)) return;
    if (d == null || (d.side != s && !mates) || game.phase() == Game.Phase.OVER || replayingLog() || (System.currentTimeMillis() < aiNext && !go)) return;
    if (game.anyManual()) return;   // the computer does not play while Manual is on (#282)
    // the board first shows each roll and its hits (Eylau playtest, 11 Nov 2026, [t3.4.80]): the computer waits for it
    if (panel != null && panel.board().busy() && System.currentTimeMillis() < aiNext + ccnue.ui.BoardCanvas.HOLD_MAX_MS) return;
    if (aiFor != game) { aiFor = game; aiBot = null; if (aiSeats != null) aiSeats.close(); aiSeats = null; if (aiMates != null) aiMates.close(); aiMates = null; matesIdleAt = -1; pendingDone = null; aiAfterOwn = aiWaitedAt = aiRollsAt = -1; ccue.seat.BotSteps.SHARED.reset(); }
    // its timeline roll waits while the player reads the last turn's dice, until the player presses (Mark, MD15 v
    // BernaBot, 3 Dec 2026: "clearing the dice at end of turn before I can read them")
    if (d.kind == Decision.Kind.RESPOND && d.options.size() == 1 && "TIMELINE_ROLL".equals(d.options.get(0)) && !computerRollReleased()
        && panel != null && panel.board().lastTurnDiceShowing()) return;
    // and its card waits until the player's last combat roll has been read: the card clears it (Mark, 3 Dec 2026)
    if (d.kind == Decision.Kind.PLAY_CARD && panel != null && panel.board().lastTurnDiceShowing() && !panel.board().lastDiceRead()) return;
    int h = game.historySize();
    if (h != aiAfterOwn && h != aiWaitedAt && !go) { aiWaitedAt = h; aiNext = System.currentTimeMillis() + aiPaceMs + extraRollsMs(); return; }   // the player has just acted: let it be seen first
    if (mates) { matesStep(s.other()); return; }
    if (aiBot == null) {
      // one Bernabot, whatever level the game was set up with (Mark, 11 Dec 2026): the strongest player; Epic, Grand Battle and
      // 3+ player games are Standard's inside it. Rollout threads: one per spare core, 2 to 4 (the display keeps going on the rest)
      // more cores, deeper search with Settings' option (Mark, 11 Dec 2026); its reasons are saved in the .why file (#449), so
      // a review needs no record of the trees (Mark, 16 Dec 2026)
      int cores = Runtime.getRuntime().availableProcessors(), trees = botDeeper ? AiRecord.treesFor(cores) : AiRecord.TREES, threads = AiRecord.threadsFor(cores, trees);
      if (System.getProperty("ai.la.threads") == null) System.setProperty("ai.la.threads", String.valueOf(Math.max(2, Math.min(4, cores - 1))));
      aiBot = AiRecord.bernabot(threads, trees);
    }
    if (aiSeats == null && seatBotsHere(game)) {   // a bot for each commander of its side (Mark, 18 Dec 2026)
      int cores = Runtime.getRuntime().availableProcessors();
      aiSeats = new SeatBots(AiRecord.gameKey(game.encodedHistory()).hashCode(), Math.max(1, Math.min(3, cores - 1))); aiSeats.only = s;
    }
    aiThinking = true; final int gen = ++aiGen; final Game live = game; final List<String> hist = live.encodedHistory(); final Object bot = aiBot; final SeatBots seats = seatBotsHere(game) ? aiSeats : null;
    if (panel != null) panel.refresh();
    Thread t = new Thread(() -> {
      Action a = null; String why = ""; Throwable err = null; List<Action> more = new ArrayList<>(); boolean ends = false;
      try {
        Game copy = Game.replay(live.scenario, hist);
        if (seats != null) {   // each commander's own bot; the step may hold a Dispatch before the decision
          List<Action> l; synchronized (seats) { l = seats.stepActions(copy); }
          if (!l.isEmpty()) { a = l.get(0); more.addAll(l.subList(1, l.size())); }
          why = "";
        } else {
        // the computer's Random comes from the game and the point reached (cc-ue-core docs/training-mode.md), so the record
        // replays its choice and reason exactly: training data and players' comments (ccnue.engine.AiRecord)
        Random rnd = ccue.ai.Coaching.botRandom(AiRecord.gameKey(hist), hist.size());
        if (bot instanceof ccue.ai.Bot) { @SuppressWarnings("unchecked") ccue.ai.Bot<Game, Action> b = (ccue.ai.Bot<Game, Action>) bot; a = b.choose(copy, rnd); why = b.reason(); }
        else if (bot instanceof LookaheadBot) { a = ((LookaheadBot) bot).choose(copy, rnd); why = ((LookaheadBot) bot).reason(); }
        else if (bot instanceof TurnPlanner) { a = ((TurnPlanner) bot).choose(copy, rnd); why = ((TurnPlanner) bot).reason(); }
        else { a = ((HeuristicBot) bot).choose(copy, rnd); why = ((HeuristicBot) bot).reason(); }
        a = SeatBots.withSeat(copy.decision(), a);   // each seat plays its own Tactician cards (6 or 8 players): the seat holding it
        }
        if (a != null) ends = endsTurn(live.scenario, hist, a, more);
      } catch (Throwable x) { err = x; }
      final Action act = a; final String w = why; final Throwable fail = err; final List<Action> rest = more; final boolean ending = ends;
      SwingUtilities.invokeLater(() -> {
        aiThinking = false;
        if (gen != aiGen || game != live || game.historySize() != hist.size()) { if (panel != null) panel.refresh(); return; }   // undone or reloaded meanwhile
        aiNext = System.currentTimeMillis() + aiPaceMs;
        if (act == null) { aiNext += 3000; if (fail != null) panelFlash(I18n.t("ui.module.aiFailed", String.valueOf(fail))); if (panel != null) panel.refresh(); return; }
        Runnable apply0 = () -> { aiApply(act, w); for (Action x : rest) if (game == live) aiApply(x, ""); };
        Runnable apply = () -> cardWait(ending, s, live, hist, gen, apply0);
        if (!ccue.seat.BotSteps.SHARED.mayStep()) {   // paused: held until Next move or Auto; dropped if the game moved meanwhile
          aiHeld = () -> { if (gen != aiGen || game != live || !game.encodedHistory().equals(hist)) { if (panel != null) panel.refresh(); return; } apply.run(); };
          if (panel != null) panel.refresh();
          return;
        }
        apply.run();
      });
    }, "ccnue-ai");
    t.setDaemon(true); t.start();
  }
  /** The computer's step, applied here as the player's own would be. */
  void aiApply(Action act, String w) { aiApply(act, w, aiSide()); }
  void aiApply(Action chosen, String w, Side by) {
        Action act = chosen.fresh();   // its dice are made now, in the real game: none left on it from thinking or trying it out
        ccue.seat.BotSteps.SHARED.stepped();
        try {
          int at = game.historySize();
          actLocal(act);
          aiAfterOwn = game.historySize();
          // the reason, kept beside the log whatever AI_WHY says (#449)
          try { ccue.vassal.GameFiles.why(AiRecord.gameKey(game.encodedHistory()), at, String.valueOf(by), act.encode(), w); } catch (RuntimeException ignored) { }
          if (game.lastStepRevealed() || act.type == Action.Type.PLAY_CARD) aiNext += aiPaceMs;   // dice or a card: twice the pause
          aiNext += extraRollsMs();
          if (ViewOptions.on(ViewOptions.Opt.AI_WHY) && w != null && !w.isEmpty()) GameModule.getGameModule().warn(I18n.t("ui.module.aiWhy", aiName(), w));
        } catch (RuntimeException ex) { aiNext += 500; }   // refused: it chooses again (its own fallback picks another legal answer)
        if (panel != null) panel.refresh();
  }
  /** The pace preference (Slow, Normal, Fast), set from the step bar too. */
  VASSAL.configure.StringEnumConfigurer aiPacePref; String[] aiPaces;
  /** Stepping through the computer's turn (core v0.82.0 BotStepBar): Pause, Next move, Auto and the pace. */
  final ccue.ui.BotStepBar.Host botStepHost = new ccue.ui.BotStepBar.Host() {
    public String botName() { return aiName(); }
    public boolean botToPlay() {
      Side s = aiSide(); Decision d = game == null || s == null ? null : game.decision();
      if (d != null && s != null && d.side == s.other() && soloRole() && game.phase() != Game.Phase.OVER && !replayingLog() && !game.anyManual())
        return game.historySize() != matesIdleAt && ("ANY".equals(game.seatNow()) || !mySeats().contains(game.seatNow()));   // the player's fellow commanders
      return d != null && d.side == s && mySide() == s.other() && game.phase() != Game.Phase.OVER && !replayingLog() && !game.anyManual();
    }
    public boolean thinking() { return aiThinking; }
    public boolean holding() { return aiHeld != null; }
    public int pace() { for (int i = 0; i < AI_PACE_MS.length; i++) if (AI_PACE_MS[i] == aiPaceMs) return i; return 1; }
    public void setPace(int i) { if (aiPacePref != null && i >= 0 && i < aiPaces.length) aiPacePref.setValue(aiPaces[i]); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  };
  @Override public ccue.ui.BotStepBar.Host botSteps() { return PUBLIC || !ScenarioBrowser.computerOpponent ? null : botStepHost; }
  @Override public void gameOverDialog() { if (game != null && game.phase() == Game.Phase.OVER) { alphaGameDone(); flow.showOver(); } }
  @Override public boolean matchOver() { Object[] mt = game == null ? null : ccue.results.MatchScore.parse(game.options()); return mt != null && mt[2] != null && game.phase() == Game.Phase.OVER; }
  @Override public void matchDialog() { flow.showMatch(); }
  @Override public boolean canRestart() { return !guest() && game != null && game.historySize() > 0 && !replayingLog() && !observer() && pendingOptions == null; }
  @Override public void restart(boolean swap) { showAll(); flow.restartAsked(swap); }
  /** The step at which the player let the computer's timeline roll go (-1: not yet). */
  int aiRollReleasedAt = -1;
  @Override public void releaseComputerRoll() { if (game != null) { aiRollReleasedAt = game.historySize(); aiNext = 0; aiWaitedAt = aiAfterOwn = game.historySize(); } }
  @Override public boolean computerRollReleased() { return game != null && aiRollReleasedAt == game.historySize(); }
  /** This player's roll or draw is with the dice service or the other player's computer. (An action being checked here is
   *  not: clicks made meanwhile wait their turn, see act.) */
  @Override public String stepWaiting() {
    return !rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy ? waitWords() : null;
  }
  @Override public String opponentNote() { return aiThinking && aiSide() != null ? I18n.t("ui.module.aiThinking", aiName()) : null; }

  void panelFlash(String s) { GameModule.getGameModule().warn(I18n.t("ui.module.flash", s)); }
}
