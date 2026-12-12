// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.Game;
import ccnue.results.BattleReport;
import ccnue.results.CcnResults;
import ccnue.ui.I18n;
import ccue.engine.Side;
import ccue.ui.ReportDialog;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * Report a game (cc-ue-core standards, "Report a game"; Mark, 26 Nov 2026: "a report a game link - and that report
 * thing needs to be able to chain multiple game logs together or print one individual file"). Core's ReportDialog picks
 * the game (the open game, one file, several logs joined in play order, or a match) and the level; this makes CCN's
 * report from it, with the battle report the game-end window already writes (BattleReport):
 * <ul>
 *   <li>Overview: the heading, the result and the figures (Victory Banners, dice luck, objectives, losses);</li>
 *   <li>Extended: and the battle turn by turn (the cards played and what each turn won or lost);</li>
 *   <li>Full: and the whole battle log, every line with its action index.</li>
 * </ul>
 * A match puts both games' reports in one file. Everything goes into one folder per report set under
 * Documents/C&amp;C Ultimate Edition for Vassal/Napoleonics/Reports: Report.md, and Joined.vlog for joined logs when asked.
 * The logs it was made from are never copied there: a game's log lives only in its own game folder (Mark, MD15 v Richard,
 * 1 Dec 2026: the copy beside Report.md looked like the log had been moved, "it should not be there should it?"). Video (ffmpeg installed): each game also as a film made in the module (ccnue.ui.GameFilm,
 * ported from CCA; Mark, 30 Nov 2026: "why doesn't the CCN Report a game feature have a video option"), saved beside
 * the report as &lt;battle&gt;.mp4, Figures or Blocks as the player chooses.
 */
final class ReportGame {
  private ReportGame() {}

  static File reports() { return new File(AutoLog.base(), "Reports"); }

  static void show(CCNUEModule m, ReportDialog.Source pre) {
    ccnue.ui.Coach.signal("report.open");   // the module tutorial
    ReportDialog.Spec s = new ReportDialog.Spec();
    s.t = (k, x) -> I18n.t(k, x);
    s.openGame = m.game == null ? null : m.game.scenario.name;
    s.where = reports().getPath();
    s.folder = AutoLog.base();
    s.videoOffered = !GUEST_NO_VIDEO;   // always offered (as CCA 0.1.241; Mark was confused when it was hidden): without ffmpeg the player is asked where it is
    if (pre != null) s.source = pre;
    s.make = r -> make(m, r);
    ReportDialog.show(GameModule.getGameModule().getPlayerWindow(), s);
  }

  static void make(CCNUEModule m, ReportDialog.Request r) {
    Game open = r.source == ReportDialog.Source.OPEN ? m.game : null;
    String[] openPlayers = open == null ? null : new String[] { m.shownPlayer(Side.TOP), m.shownPlayer(Side.BOTTOM) };
    String me = m.localName();
    boolean video = r.video && (ccnue.ui.GameFilm.available() || findFfmpeg());   // no ffmpeg found: point to it, or the report without a video
    String[] figures = video ? askLook(r.level) : null;   // the video's look, asked before the work starts
    if (video && figures == null) return;
    List<Game> games = new ArrayList<>(); List<String[]> players = new ArrayList<>(); List<Long> played = new ArrayList<>();
    new SwingWorker<File, Void>() {
      @Override protected File doInBackground() throws Exception {
        if (open != null) { games.add(open); players.add(openPlayers); played.add(System.currentTimeMillis()); }
        else {
          games.add(load(r.game)); players.add(spelled(logPlayers(r.game, games.get(0)), me)); played.add(r.game.toFile().lastModified());
          if (r.returnGame != null) { games.add(load(r.returnGame)); players.add(spelled(logPlayers(r.returnGame, games.get(1)), me)); played.add(r.returnGame.toFile().lastModified()); }
        }
        Game g0 = games.get(0);
        String day = java.time.LocalDate.now().toString();
        File dir = unique(new File(reports(), safe(g0.scenario.name) + " " + day));
        Files.createDirectories(dir.toPath());
        StringBuilder md = new StringBuilder();
        for (int i = 0; i < games.size(); i++) {
          if (games.size() > 1) md.append(i == 0 ? "" : "\n---\n\n").append("*").append(i == 0 ? "First game" : "Return game").append("*\n\n");
          md.append(level(BattleReport.markdown(games.get(i), players.get(i), CCNUEModule.VERSION, null, java.time.LocalDate.now()), games.get(i), r.level));
        }
        Files.write(new File(dir, "Report.md").toPath(), md.toString().getBytes(StandardCharsets.UTF_8));
        // the joined log when asked (a new file); the game logs themselves stay in their own folders, never copied here
        if (r.source == ReportDialog.Source.CHAIN && r.saveJoined) Files.copy(r.game, new File(dir, "Joined.vlog").toPath(), StandardCopyOption.REPLACE_EXISTING);
        return dir;
      }
      @Override protected void done() {
        try {
          File dir = get();
          GameModule.getGameModule().warn(ccue.ui.StartStrings.t((k, x) -> I18n.t(k, x), "report.where", dir.getPath()));
          if (figures != null) video(games, players, played, dir, figures);   // the video then opens the folder when it is made
          else try { java.awt.Desktop.getDesktop().open(dir); } catch (Exception e) { /* the chat line says where */ }
        } catch (Exception x) {
          Throwable c = x.getCause() != null ? x.getCause() : x;
          GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", "Report.md", String.valueOf(c.getMessage())));
        }
      }
    }.execute();
  }

  // ---------------------------------------------------------------- the video (ccnue.ui.GameFilm)

  /** The Guest build makes no videos (join-only: no Report beyond the open game's text). */
  static final boolean GUEST_NO_VIDEO = CCNUEModule.GUEST;
  /** Video ticked but no ffmpeg found: say so and let the player point to it (kept for later), or go on without a
   *  video (as CCA). True when a video can be made. */
  static boolean findFfmpeg() {
    java.awt.Component owner = GameModule.getGameModule().getPlayerWindow();
    Object[] opts = { I18n.t("ui.film.findFfmpeg"), I18n.t("ui.film.noVideo") };
    while (true) {
      int k = JOptionPane.showOptionDialog(owner, "<html><body style='width:380px'>" + I18n.t("ui.film.needFfmpeg") + "</body></html>", I18n.t("ui.film.title"),
          JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
      if (k != 0) return false;
      File f = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.film.findFfmpeg"), new File("/usr/local/bin"), null);
      if (f == null) return false;
      if (ccnue.ui.GameFilm.use(f)) return true;
    }
  }
  /** The film's look: the view and the pieces, in the terms of setting up a game (Mark, 1 Dec 2026: "use the same terms
   *  that we use to set up a game, so that two sets of options that define the board view"; not the player's own screen).
   *  The view GMT (the default) or Vassal, the tilted 3D view only with Vassal (as the scenario chooser's tilt button);
   *  the pieces as the game names them. Both open on GMT and Blocks every time (Mark, 2 Dec 2026: the dialog had opened on
   *  Vassal, the last film's choice; GMT is the default); the music and the tilt are kept for the next film. Null if
   *  cancelled. */
  static String[] askLook(ReportDialog.Level level) {
    java.util.prefs.Preferences fp = java.util.prefs.Preferences.userRoot().node("ccnue/film");
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    JLabel vh = new JLabel(I18n.t("ui.browser.view")); vh.setFont(vh.getFont().deriveFont(java.awt.Font.BOLD)); p.add(vh);
    boolean vassal = false;
    JRadioButton gmt = new JRadioButton("GMT", !vassal), vas = new JRadioButton("Vassal", vassal);
    ButtonGroup vg = new ButtonGroup(); vg.add(gmt); vg.add(vas); p.add(gmt); p.add(vas);
    boolean tiltOk = !ccnue.ui.ViewOptions.locked(ccnue.ui.ViewOptions.Opt.TILT);
    JCheckBox tilt = new JCheckBox(I18n.t("ui.film.optTilt"), fp.getBoolean("tilt", false));
    tilt.setBorder(BorderFactory.createEmptyBorder(0, 22, 0, 0));
    if (tiltOk) { p.add(tilt); Runnable en = () -> tilt.setEnabled(vas.isSelected()); vas.addActionListener(e -> en.run()); gmt.addActionListener(e -> en.run()); en.run(); }
    p.add(Box.createVerticalStrut(10));
    JLabel ph = new JLabel(I18n.t("ui.film.optPieces")); ph.setFont(ph.getFont().deriveFont(java.awt.Font.BOLD)); p.add(ph);
    String[] modes = ccnue.ui.ViewOptions.pieceModes(); String was = "BLOCKS";
    if (!Arrays.asList(modes).contains(was)) was = "BLOCKS";
    ButtonGroup pg = new ButtonGroup(); List<JRadioButton> pr = new ArrayList<>();
    for (String m : modes) { JRadioButton b = new JRadioButton(ccnue.ui.ViewOptions.pieceName(m), m.equals(was)); pg.add(b); pr.add(b); p.add(b); }
    // the opening's music (as CCA's films): one to suit the armies at random, a piece by name, or none
    p.add(Box.createVerticalStrut(10));
    JLabel mh = new JLabel(I18n.t("ui.film.music")); mh.setFont(mh.getFont().deriveFont(java.awt.Font.BOLD)); p.add(mh);
    List<String> mk = new ArrayList<>(); mk.add("auto"); mk.addAll(Arrays.asList(ccnue.ui.GameFilm.MUSIC)); mk.add("none");
    javax.swing.JComboBox<String> music = new javax.swing.JComboBox<>(); for (String m : mk) music.addItem(I18n.t("ui.film.music." + m));
    music.setSelectedIndex(Math.max(0, mk.indexOf(fp.get("music", "auto")))); music.setAlignmentX(0f); music.setMaximumSize(music.getPreferredSize()); p.add(music);
    // how long: the highlights (the turns that won banners or lost Leaders, the rest told in brief between them) or the
    // whole game, at first as the report's level asks (Full: the whole game); and the battlefield tour before the battle
    p.add(Box.createVerticalStrut(10));
    JLabel lh = new JLabel(I18n.t("ui.film.length")); lh.setFont(lh.getFont().deriveFont(java.awt.Font.BOLD)); p.add(lh);
    boolean whole = level == ReportDialog.Level.FULL;
    JRadioButton hiB = new JRadioButton(I18n.t("ui.film.lengthHighlights"), !whole), fullB = new JRadioButton(I18n.t("ui.film.lengthFull"), whole);
    ButtonGroup lgp = new ButtonGroup(); lgp.add(hiB); lgp.add(fullB); p.add(hiB); p.add(fullB);
    JCheckBox tour = new JCheckBox(I18n.t("ui.film.optTour"), fp.getBoolean("tour", true)); p.add(Box.createVerticalStrut(6)); p.add(tour);
    for (java.awt.Component c : p.getComponents()) if (c instanceof JComponent) ((JComponent) c).setAlignmentX(0f);
    // the animation and sound, each effect on or off (Mark, 2 Dec 2026: "animation and sound options to cover the
    // available animations (arrows for attack direction on or off, shot/volleys on/off, cavalry/HA movement & (any) melee
    // dust etc like CCA)"), in a column of their own beside the rest; kept for the next film
    JPanel fx = new JPanel(); fx.setLayout(new BoxLayout(fx, BoxLayout.Y_AXIS));
    JLabel fh = new JLabel(I18n.t("ui.film.fx.head")); fh.setFont(fh.getFont().deriveFont(java.awt.Font.BOLD)); fx.add(fh);
    Map<String, JCheckBox> fxBox = new LinkedHashMap<>();
    // the combat panel (a film style, Mark, 3 Dec 2026) is off until chosen; the zoom on the map is the default
    for (String e : ccnue.ui.GameFilm.EFFECTS) { JCheckBox b = new JCheckBox(I18n.t("ui.film.fx." + e), fp.getBoolean("fx." + e, !"panel".equals(e))); fxBox.put(e, b); fx.add(b); }
    { JCheckBox cu = fxBox.get("closeup"), fig = fxBox.get("cufigures"), pan = fxBox.get("panel");   // figures or blocks: a choice for the close-up only
      Runnable en = () -> { boolean panel = pan != null && pan.isSelected(); if (cu != null) cu.setEnabled(!panel); if (fig != null) fig.setEnabled(!panel && cu != null && cu.isSelected()); };
      if (cu != null) cu.addItemListener(e -> en.run()); if (pan != null) pan.addItemListener(e -> en.run()); en.run(); }
    for (java.awt.Component c : fx.getComponents()) if (c instanceof JComponent) ((JComponent) c).setAlignmentX(0f);
    JPanel both = new JPanel(); both.setLayout(new BoxLayout(both, BoxLayout.X_AXIS));
    p.setAlignmentY(0f); fx.setAlignmentY(0f); both.add(p); both.add(Box.createHorizontalStrut(24)); both.add(fx);
    Object[] opts = { I18n.t("ui.film.make"), I18n.t("ui.film.close") };
    int k = JOptionPane.showOptionDialog(GameModule.getGameModule().getPlayerWindow(), both, I18n.t("ui.film.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (k != 0) return null;
    String view = vas.isSelected() ? "VASSAL" : "GMT", pieces = "BLOCKS";
    for (int i = 0; i < pr.size(); i++) if (pr.get(i).isSelected()) pieces = modes[i];
    boolean t = tiltOk && vas.isSelected() && tilt.isSelected();
    String mus = mk.get(Math.max(0, music.getSelectedIndex()));
    fp.put("view", view); fp.put("pieces", pieces); fp.put("music", mus); if (tiltOk) fp.putBoolean("tilt", tilt.isSelected());
    fp.putBoolean("tour", tour.isSelected());
    StringBuilder fxs = new StringBuilder();
    for (Map.Entry<String, JCheckBox> e : fxBox.entrySet()) { fp.putBoolean("fx." + e.getKey(), e.getValue().isSelected()); fxs.append(fxs.length() == 0 ? "" : ",").append(e.getKey()).append('=').append(e.getValue().isSelected() ? 1 : 0); }
    String lvl = level == ReportDialog.Level.OVERVIEW ? "overview" : level == ReportDialog.Level.FULL ? "full" : "extended";
    return new String[] { view, t ? "1" : "0", pieces, mus, hiB.isSelected() ? "highlights" : "full", lvl, tour.isSelected() ? "1" : "0", fxs.toString() };
  }
  private static Process filming;
  /** Each game as a film, one after another, in a JVM of its own at low priority (the game stays smooth), with a
   *  progress window and Stop; the report's folder opens when the last is made. A match is one film (core film standard
   *  "A match is one film", core v0.77.0; Mark, 4 Dec 2026: "MAKE IT one video though! not two spliced together - so
   *  heading Game 1 / Game 2 / end credits just once - at the end! battle summaries for each but then finally a match
   *  summary"): the first game filmed with -Dmatch=1, the return game with -Dmatch=2 and the first's result, joined. */
  static void video(List<Game> games, List<String[]> players, List<Long> played, File dir, String[] look) {
    if (ccue.ui.OneWindow.front("ccn.film")) return;
    JProgressBar bar = new JProgressBar(0, 1); bar.setStringPainted(true); bar.setIndeterminate(true); bar.setPreferredSize(new java.awt.Dimension(380, 24));
    JButton stop = new ccue.ui.ReadableButton(I18n.t("ui.film.cancel"));
    JDialog dlg = new JDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.film.title"), java.awt.Dialog.ModalityType.MODELESS);
    ccue.ui.OneWindow.track("ccn.film", dlg);
    JPanel pp = new JPanel(new java.awt.BorderLayout(8, 8)); pp.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    pp.add(bar, java.awt.BorderLayout.CENTER); pp.add(stop, java.awt.BorderLayout.EAST);
    dlg.setContentPane(pp); dlg.pack(); dlg.setLocationRelativeTo(GameModule.getGameModule().getPlayerWindow()); dlg.setVisible(true);
    boolean[] stopped = { false };
    stop.addActionListener(e -> { stopped[0] = true; Process p = filming; if (p != null) p.destroy(); });
    Thread t = new Thread(() -> {
      String error = null; List<String> made = new ArrayList<>();
      try {
        String vmod = GameModule.getGameModule().getDataArchive().getName();
        for (int i = 0; i < games.size() && !stopped[0]; i++) {
          Game g = games.get(i);
          File in = File.createTempFile("ccnue-film", ".ccnfilm"); in.deleteOnExit();
          ccnue.ui.GameFilm.writeInput(in, g.scenario, g.encodedHistory());
          boolean match = games.size() > 1;
          String name = safe(g.scenario.name.isEmpty() ? g.scenario.code : g.scenario.name) + (match ? " " + I18n.t(i == 0 ? "ui.film.firstGame" : "ui.film.returnGame") : "");
          String[] pl = players.get(i);
          List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
              "-Xmx2500m", "-Djava.awt.headless=true", "-Dccnue.vmod=" + vmod, "-Dview=" + look[0], "-Dtilt=" + look[1], "-Dpieces=" + look[2], "-Dmusic=" + (look.length > 3 ? look[3] : "auto"), "-Dversion=" + CCNUEModule.VERSION,
              "-Dmode=" + (look.length > 4 ? look[4] : "full"), "-Dlevel=" + (look.length > 5 ? look[5] : "full"), "-Dtour=" + (look.length > 6 ? look[6] : "1"),
              "-Dplayed=" + played.get(i), "-Dccnue.opts=" + options()));
          if (pl != null) cmd.add("-Dplayers=TOP=" + nz(pl[0]) + "|BOTTOM=" + nz(pl[1]));
          if (match) { cmd.add("-Dmatch=" + (i + 1)); if (i == 1) cmd.add("-Dmatch.first=" + matchFirst(games.get(0), players.get(0))); }
          if (look.length > 7) for (String kv : look[7].split(",")) if (kv.matches("[a-z]+=[01]")) cmd.add("-D" + kv);   // the animation and sound
          String ff = ccnue.ui.GameFilm.ffmpeg(); if (ff != null) cmd.add("-Dccnue.ffmpeg=" + ff);
          cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path") + File.pathSeparator + vmod, "ccnue.ui.GameFilm", in.getPath(), new File(dir, name).getPath()));
          final int n = i;
          filming = new ProcessBuilder(ccue.engine.Workers.niced(cmd)).redirectErrorStream(true).start();
          try (java.io.BufferedReader rd = new java.io.BufferedReader(new java.io.InputStreamReader(filming.getInputStream(), StandardCharsets.UTF_8))) {
            String l;
            while ((l = rd.readLine()) != null) {
              if (l.startsWith("PROGRESS ")) { String[] q = l.split(" "); int d = Integer.parseInt(q[1]), tot = Integer.parseInt(q[2]);
                SwingUtilities.invokeLater(() -> { bar.setIndeterminate(false); bar.setMaximum(Math.max(1, tot)); bar.setValue(d); bar.setString(I18n.t("ui.film.making", d, tot) + (games.size() > 1 ? " (" + (n + 1) + "/" + games.size() + ")" : "")); }); }
              else if (l.startsWith("VIDEO ")) made.add(l.substring(6).replaceFirst(" \\d+ s$", ""));
              else if (l.startsWith("ERROR ") && error == null) error = l.substring(6);
            }
          }
          int rc = filming.waitFor(); in.delete();
          if (rc != 0 && error == null && !stopped[0]) error = "exit " + rc;
          if (error != null) break;
        }
        if (error == null && !stopped[0] && games.size() > 1 && made.size() == 2) {   // the match's two parts joined into its one film
          Game g0 = games.get(0);
          File one = new File(dir, safe(g0.scenario.name.isEmpty() ? g0.scenario.code : g0.scenario.name) + ".mp4");
          String j = join(made.get(0), made.get(1), one);
          if (j == null) { new File(made.get(0)).delete(); new File(made.get(1)).delete(); made.clear(); made.add(one.getPath()); }
          else error = j;
        }
      } catch (Exception e) { error = String.valueOf(e.getMessage()); }
      final String err = error;
      SwingUtilities.invokeLater(() -> {
        dlg.dispose();
        if (stopped[0]) return;
        if (err != null) { JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.film.failed", err), I18n.t("ui.film.title"), JOptionPane.ERROR_MESSAGE); return; }
        GameModule.getGameModule().warn(I18n.t("ui.film.made", dir.getPath()));
        try { java.awt.Desktop.getDesktop().open(dir); } catch (Exception e) { /* the chat line says where */ }
      });
    }, "ccnue-film");
    t.setDaemon(true); t.start();
  }
  static String nz(String s) { return s == null ? "" : s.replace("|", "/"); }
  /** A match's first game for the return game's film: TOP army, player, banners, BOTTOM army, player, banners. */
  static String matchFirst(Game g, String[] pl) {
    StringBuilder b = new StringBuilder();
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      String who = pl != null && pl[s == Side.TOP ? 0 : 1] != null && !pl[s == Side.TOP ? 0 : 1].isEmpty() ? pl[s == Side.TOP ? 0 : 1] : I18n.side(g, s);
      b.append(b.length() == 0 ? "" : "\t").append(I18n.side(g, s)).append('\t').append(who.replace('\t', ' ')).append('\t').append(g.banners(s));
    }
    return b.toString();
  }
  /** Two films joined into one (ffmpeg concat, no re-encoding: same size and codecs); null, or what went wrong. */
  static String join(String a, String b, File out) {
    try {
      File list = File.createTempFile("ccnue-match", ".txt");
      Files.write(list.toPath(), ("file '" + new File(a).getAbsolutePath().replace("'", "'\\''") + "'\nfile '" + new File(b).getAbsolutePath().replace("'", "'\\''") + "'\n").getBytes(StandardCharsets.UTF_8));
      Process p = new ProcessBuilder(ccnue.ui.GameFilm.ffmpeg(), "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", list.getPath(), "-map", "0", "-c", "copy", "-movflags", "+faststart", out.getPath())
          .redirectErrorStream(true).start();
      String err = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
      int rc = p.waitFor(); list.delete();
      return rc == 0 && out.isFile() ? null : "ffmpeg: " + err;
    } catch (Exception e) { return String.valueOf(e.getMessage()); }
  }
  /** The player's display options, for the film (NAME=1,NAME=0,...). */
  static String options() {
    StringBuilder b = new StringBuilder();
    for (ccnue.ui.ViewOptions.Opt o : ccnue.ui.ViewOptions.Opt.values()) b.append(b.length() == 0 ? "" : ",").append(o.name()).append('=').append(ccnue.ui.ViewOptions.on(o) ? 1 : 0);
    return b.toString();
  }

  /**
   * Who played a game read from a file, {TOP, BOTTOM} (null where unknown): the seats it recorded (CCN6P, the names as
   * the players gave them), else the log's own name, CCN&lt;code&gt;-&lt;top&gt;Vs&lt;bottom&gt;-&lt;key&gt; (its folder's too).
   * Mark's MD15 film of 1 Dec 2026 had no player names: a report made from the log passed none.
   */
  /** A name taken from a log's file name has lost its spaces ("MarkB"): this player's own name as they spell it. */
  static String[] spelled(String[] p, String me) {
    if (p == null || me == null || me.trim().isEmpty()) return p;
    for (int k = 0; k < p.length; k++) if (p[k] != null && p[k].equals(ccue.vassal.LogNames.part(me))) p[k] = me.trim();
    return p;
  }
  static String[] logPlayers(Path file, Game g) {
    String[] out = new String[2];
    try {
      String text = ccue.results.GameLog.decode(file);
      for (String part : text.split("\u001b")) {
        int i = part.indexOf(CCNUEModule.P_SEATS); if (i < 0) continue;
        for (String e : part.substring(i + CCNUEModule.P_SEATS.length()).replaceAll("\\\\+$", "").split("\u0002")) {
          int j = e.indexOf('\u0001'); if (j <= 0) continue;
          String seat = e.substring(0, j), who = e.substring(j + 1).replaceAll("\\\\+$", "").trim();
          for (int k = 0; k < 2; k++) if (!who.isEmpty() && seat.equalsIgnoreCase(g.scenario.sideNation.get(k == 0 ? Side.TOP : Side.BOTTOM) == ccnue.engine.Types.Nation.FRENCH ? "French" : "Allies")) out[k] = who;
        }
      }
    } catch (Exception e) { /* the name then */ }
    java.util.regex.Pattern np = java.util.regex.Pattern.compile("CCN[^-]*-(.+?)Vs(.+?)-[^-]+(?:-\\d+)?(?:\\.vlog|\\.vsav)?");
    for (String n : new String[] { file.getFileName().toString(), file.getParent() == null ? "" : file.getParent().getFileName().toString() }) {
      java.util.regex.Matcher m = np.matcher(n); if (!m.matches()) continue;
      for (int k = 0; k < 2; k++) if (out[k] == null && !"Open".equals(m.group(k + 1))) out[k] = m.group(k + 1);
      break;
    }
    return out[0] == null && out[1] == null ? null : out;
  }

  /** A game replayed from a save or log (core GameLog with CCN's results hooks), on the scenario text the game itself
   *  carried (CCN6V, #360) when it has one: the built-in scenario may have changed since, and the cards would then be
   *  dealt differently. */
  static Game load(Path file) throws Exception { Object[] ss = scenarioAndSteps(file); @SuppressWarnings("unchecked") List<String> st = (List<String>) ss[1]; return Game.replay((ccnue.engine.Scenario) ss[0], st); }
  /** A save's or log's scenario (the text it carried, else the built-in one) and its steps: {Scenario, List of steps}. */
  static Object[] scenarioAndSteps(Path file) throws Exception {
    CcnResults h = new CcnResults();
    String text = ccue.results.GameLog.decode(file);
    ccue.results.GameLog gl = ccue.results.GameLog.parse(text, h.stateTag(), h.actionTag());
    if (gl == null || gl.scenarioRef == null) throw new java.io.IOException(file.getFileName() + ": no CCN UE game in it");
    String carried = null;
    for (String part : text.split("\u001b")) {
      int i = part.indexOf(CCNUEModule.P_VERSION); if (i < 0) continue;
      String[] f = part.substring(i + CCNUEModule.P_VERSION.length()).split("\t", 4);
      java.util.regex.Matcher b64 = java.util.regex.Pattern.compile("^[A-Za-z0-9+/=]+").matcher(f.length == 4 ? f[3] : "");
      if (b64.find()) try { carried = new String(java.util.Base64.getDecoder().decode(b64.group()), StandardCharsets.UTF_8); } catch (IllegalArgumentException e) { /* the built-in one */ }
    }
    // Vassal escapes the separators of commands nested in a log with backslashes: a step read straight out of the
    // file can end with them (the START step's seed did, in Mark's Rolica log 22ec58), so they come off here
    List<String> steps = new ArrayList<>(); for (String x : gl.history) steps.add(x.replaceAll("\\\\+$", ""));
    return new Object[] { ccnue.engine.Scenario.parse(carried != null ? carried : CcnResults.scenarioText(gl.scenarioRef.replaceAll("\\\\+$", ""))), steps };
  }

  /** The battle report cut to the level: Overview stops before the turn by turn, Full adds the whole battle log. */
  static String level(String md, Game g, ReportDialog.Level l) {
    if (l == ReportDialog.Level.OVERVIEW) { int i = md.indexOf("## Turn by turn"); return i < 0 ? md : md.substring(0, i); }
    if (l == ReportDialog.Level.FULL) return md + "\n## The whole battle\n\n```\n" + BattleReport.logText(g) + "```\n";
    return md;
  }
  static String safe(String s) { return s.replaceAll("[\\\\/:*?\"<>|]", "-").trim(); }
  static File unique(File f) { File x = f; for (int n = 2; x.exists(); n++) x = new File(f.getPath() + " (" + n + ")"); return x; }
}
