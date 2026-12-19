// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccue.engine.Side;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.SwingUtilities;
import ccue.film.Callout;
import ccue.film.FilmText;
import ccue.film.Frames;

/**
 * A game as a film, made in the module (Mark, 30 Nov 2026: "why doesn't the CCN Report a game feature have a video
 * option"; ported from CCA UE's GameFilm, the parity standard). Reads a CCN UE game (a .ccnfilm the module writes: the
 * scenario's own text and the game's steps), replays it one action at a time through the engine and films the
 * battlefield as each one plays out: its moves, the battle close-up, volleys, dice and lost blocks at their true speed,
 * 25 frames a second on the film clock ({@link Clock}), then its log lines held to be read; the waits between actions
 * are cut. The game's sounds go onto the video's own sound track at the moments they are made (never out of this
 * computer's speakers), and the battle log is a subtitle track (off until turned on). Needs ffmpeg.
 * <p>The frame follows core's film standards: the title card over the darkened opening position (about 15 s, its
 * overlay fading as play begins, the module and version faint in the corner meanwhile); on a standard board the left
 * column with each army's panel (top army at the top, bottom army mirrored at the foot, a gold border on the army on
 * turn), the battle's name and date and its GMT box between them, and the card in play right of the battlefield by
 * the army on turn; on Epic and Grand Battle boards the armies along the top and the cards beside the log; the log
 * strip across the foot; at the end the result and the battle in figures, then the credits rolling up the strip.
 * <pre>
 *   java -Djava.awt.headless=true -Dccnue.vmod=&lt;module&gt; (or -Dccnue.art=&lt;folder&gt;) -cp &lt;module classes&gt;:&lt;VASSAL lib&gt;/*
 *        ccnue.ui.GameFilm &lt;game.ccnfilm&gt; &lt;video file, without .mp4&gt;
 *   -Dw -Dh (default 2560x1440, core "Films at 1440p"); -Dfigures=1|0; -Dpieces=BLOCKS|FIGURES|LABELS|V5; -Dview=VASSAL (the only view a film offers; Mark, 18 Dec 2026: no GMT view in films); -Dtilt=1|0; -Dplayers=TOP=name|BOTTOM=name; -Dplayed=ms;
 *   -Dversion=x.y.z; -Dccnue.opts=NAME=1,...; -Dkeep=1 keeps the working files. Prints "PROGRESS done total" as it goes,
 *   then "VIDEO &lt;file&gt; &lt;seconds&gt; s", or "ERROR ...".
 * </pre>
 * Possibly core with CCA's (cc-ue-core docs/seeding.md, "Game film"): the frame list, holds, sound track, subtitles,
 * title card, credits and ffmpeg step know no rules; the board, the panels and what a step is are CCN's.
 */
public final class GameFilm {
  static final int FPS = 25, STEP_MS = 1000 / FPS, RATE = 44100;
  /** The film's style: CCN's (core ccue.film.FilmStyle.ccn()), any part changed with -D (film.callout, film.lucky, prose,
   *  film.figures, film.credits). */
  static final ccue.film.FilmStyle STYLE = ccue.film.FilmStyle.ccn().withProperties();
  /** ffmpeg on this computer (core ccue.film.Ffmpeg): the one the player pointed to, -Dccnue.ffmpeg, the PATH, the usual places. */
  static final ccue.film.Ffmpeg FFMPEG = new ccue.film.Ffmpeg("ccnue/film", "ccnue.ffmpeg");
  /** Where the film clock starts (any time well away from now). */
  static final long FILM_T0 = 1_000_000_000L;
  /** The longest an action's animation is filmed for (a guard: nothing plays this long). */
  static final int MAX_ANIM_MS = 30_000;
  /** The opening titles (core "Battle film opening: timing and music"), their fade, the result and the credits. */
  static final double TITLE_S = 9, TITLE_FADE_S = 1.8, TITLE_LATE_S = 4, TITLE_TEXT_AT = 0.38, RESULT_S = 5;   // the credits' and figures' pace: STYLE (Mark, 2 Dec 2026: "slow the final credits to half that speed")
  static final String GAME = "Commands & Colors: Napoleonics", GAME_PROSE = "Commands & Colors Napoleonics", GAME_DESIGNER = "Richard Borg", PUBLISHER = "GMT Games";
  /** The film's watermark (core "A film carries its module and version"): over the opening only. */
  static String watermark() { String v = System.getProperty("version", ""); return "ccn-ue for Vassal" + (v.isEmpty() ? "" : " " + v); }

  // ---------------------------------------------------------------- music (as CCA's films: made by tools/make_film_music.py
  // from nothing, so a film can go on YouTube; Mark, 2 Dec 2026: "needs to consider intro/interlude music too")
  /** The opening's pieces, by name (art/film_intro_&lt;name&gt;.wav, 18 s: the titles and their fade). */
  public static final String[] MUSIC = { "marseillaise", "french_march", "french_cavalry", "british_fifes", "british_grenadiers", "prussian", "russian", "austrian", "spanish" };
  /** The pieces that suit each nation's army: Portugal's marched with Britain's and Spain's. */
  static final Map<Types.Nation, String> MUSIC_NATION = new EnumMap<>(Types.Nation.class);
  static {
    MUSIC_NATION.put(Types.Nation.FRENCH, "marseillaise|french_march|french_cavalry"); MUSIC_NATION.put(Types.Nation.BRITISH, "british_fifes|british_grenadiers");
    MUSIC_NATION.put(Types.Nation.PORTUGUESE, "british_fifes|spanish"); MUSIC_NATION.put(Types.Nation.SPANISH, "spanish");
    MUSIC_NATION.put(Types.Nation.RUSSIAN, "russian"); MUSIC_NATION.put(Types.Nation.AUSTRIAN, "austrian"); MUSIC_NATION.put(Types.Nation.PRUSSIAN, "prussian");
  }
  /** The music well under the game's own sounds (CCA's level: Mark, 1 Dec 2026, "how about -12db ?"). */
  static final float MUSIC_DB = -14f;
  /** A sound read from the art (the music), not a game sound: its name in the sound track starts with this. */
  static final String ART_SOUND = "@";
  /** The opening's piece: -Dmusic=&lt;a piece&gt;, none, else (auto) one at random among those that suit the armies. */
  static String music(Scenario sc) {
    String m = System.getProperty("music", "auto").trim().toLowerCase(Locale.ROOT);
    if (m.equals("none") || m.equals("0") || m.equals("off")) return null;
    if (!Arrays.asList(MUSIC).contains(m)) { List<String> c = musicFor(sc); m = c.get(new Random().nextInt(c.size())); }
    return "film_intro_" + m + ".wav";
  }
  static List<String> musicFor(Scenario sc) {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    for (Side sd : Side.values()) { Types.Nation n = sc.sideNation.get(sd); String c = n == null ? null : MUSIC_NATION.get(n); if (c != null) out.addAll(Arrays.asList(c.split("\\|"))); }
    if (out.isEmpty()) out.add("french_march");
    return new ArrayList<>(out);
  }

  final int w, h; final double u;
  final Game g; final GamePanel p;

  GameFilm(Game g, int w, int h) {
    this.g = g; this.w = w; this.h = h; this.u = h / 1080.0;
    p = new GamePanel(new Watcher(g)); p.board.film = true; p.board.filmU = h / 864.0;   // the track and other screen-scale panels about as big in the frame as at the table
    p.board.filmCardPlays = g.board.isEpic(); p.board.plays.filmIn = p.board.filmCardPlays;   // Epic and Grand Battles: the turn's cards land on the battlefield over their sections
    p.setSize(w, h); Standalone.layout(p);
  }

  /** The film's host: it only watches. It never acts, holds no seat, and keeps the battlefield the right way up. */
  static final class Watcher implements Controller {
    final Game g; Watcher(Game g) { this.g = g; }
    @Override public Game game() { return g; }
    @Override public boolean canAct(Side s) { return false; }
    @Override public Side viewSide() { return Side.BOTTOM; }
    @Override public void act(Action a) { }
    @Override public void requestUndo() { }
    @Override public void requestOverride(Action a) { }
    @Override public boolean tourWanted() { return false; }
    @Override public boolean isHotSeat() { return false; }
    @Override public boolean isObserver() { return true; }
    @Override public String playerName(Side s) { return PLAYERS.get(s); }
  }

  // ---------------------------------------------------------------- the frame

  static final Color DARK = new Color(0x1d2419), PARCH = GamePanel.PARCH, GOLD = new Color(0xd9a520), INK = new Color(0x2b2418);
  /** The side layout (core "Battle film side panels"): standard boards with room beside them for the left column. */
  boolean side;
  /** The battlefield's place in the frame, and the strip's top. */
  int bx, by, bw, bh, stripY;
  /** The end of the film: the strip empty (no log, no card) for the credits. */
  boolean endStrip;
  /** The left column: not drawn under the titles; fading in from this film time (ms), -1 drawn in full. */
  boolean noColumn; long columnFrom = -1;
  /** The left column still fading in (the held frames are drawn on meanwhile, not repeated). */
  boolean columnFading() { return side && columnFrom >= 0 && Clock.now() - columnFrom < 1000; }

  /** How far the battlefield is zoomed in on a fight now: 0 not at all, 1 fully (the close-up camera's zoom). */
  double zoomed;
  double zoomedIn() {
    BoardCanvas b = p.board;
    if (!b.camera.active() || b.userZoom <= 1.001) return 0;
    double k = Math.min(1, (b.userZoom - 1) / 0.6); return k * k * (3 - 2 * k);
  }
  void layout() {
    double bW = p.board.boardW(), bH = p.board.boardH();
    int strip = (int) Math.round(190 * u), bar = (int) Math.round(84 * u), m = (int) Math.round(6 * u);
    boolean wide = g.board.isEpic();
    side = false;
    if (!wide && bW > 0 && bH > 0) {
      double hb = h - strip - 2 * m, wb = hb * bW / bH, col = (w - wb) / 2;
      side = col >= 300 * u;
    }
    canvas = null;
    if (side) { by = m; stripY = h - strip; bh = stripY - m - by; bw = (int) Math.round(bh * bW / bH); bx = (w - bw) / 2; }
    else {
      by = bar; bx = 0; bw = w;
      java.awt.geom.Rectangle2D c = wide ? p.board.filmContent() : null;
      double vW = p.board.viewW(), vH = p.board.viewH();
      if (c != null && c.getWidth() > 0 && c.getHeight() > 0 && vW > 0 && vH > 0) {
        // Epic and Grand Battles: the hexes, pieces and edge tracks fill the frame's width, the picture's margins and a
        // tilted board's near corners cropped, the battlefield up under the armies' bar and the rest of the height the log's
        // (Mark, 17 Dec 2026, Epic Medellín film: "The Epic map can be zoomed slightly more. It is ok to crop the corners,
        // as long as the hex board and pieces are not cropped (including casualties). ... there is room to shift the board
        // up and have more room for the text log below"). The board is drawn on a canvas a little larger than the frame,
        // fitted as at the table (so the close-up camera works as ever), and the frame shows its middle.
        double f = (w - 2.0 * m) / c.getWidth();
        if (by + 2 * m + c.getHeight() * f > h - strip) f = (h - strip - by - 2.0 * m) / c.getHeight();
        int cw = (int) Math.ceil(vW * f), ch = (int) Math.ceil(vH * f);
        double fit = Math.min(cw / vW, ch / vH);   // what the board's own fit makes of that canvas
        int cx = (int) Math.round((w - c.getWidth() * fit) / 2 - c.getX() * fit - (cw - vW * fit) / 2);
        int cy = (int) Math.round(by + m - c.getY() * fit - (ch - vH * fit) / 2);
        canvas = new Rectangle(cx, cy, cw, ch);
        stripY = Math.min(h - strip, (int) Math.ceil(by + 2 * m + c.getHeight() * fit)); bh = stripY - m - by;
      } else {
        int fit = bW > 0 ? (int) Math.ceil(bH * w / bW) : h - bar - strip;
        stripY = Math.max(h - (int) Math.round(330 * u), Math.min(h - strip, by + fit + m)); bh = stripY - m - by;
      }
    }
  }
  /** A wide battlefield's canvas in the frame (larger than the frame, cropped to it: see {@link #layout}), or null. */
  Rectangle canvas;

  /** {@code refresh}: an action's first frame (the screen takes in the new position and starts its animations and
   *  sounds); the frames after it only draw the animation on. */
  BufferedImage frame(List<String> caption, boolean refresh) {
    if (refresh) { rackBefore = rackSeen; rackSeen = new ArrayList<>(g.rack()); p.refresh(); }
    p.setSize(w, h); Standalone.layout(p);
    layout();
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D gr = im.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    gr.setColor(DARK); gr.fillRect(0, 0, w, h);
    // a fight's close-up fills the frame right of the left column (CCA's films, Mark, 29 Nov 2026: "use the card area not
    // the left area ... It's ok to overlay the card area and then let it show again"): the battlefield widens over the
    // card's column as the camera zooms in, so the fight is centred in all the room there is, and narrows as it zooms out
    zoomed = side ? zoomedIn() : 0;
    int bwNow = bw + (int) Math.round((w - bx - bw) * zoomed);
    p.board.filmView = canvas == null ? null : new java.awt.geom.Rectangle2D.Double(-canvas.x, by - canvas.y, w, stripY - by);   // the dice tray stays in the part seen
    if (canvas != null) {   // cropped to the band between the armies' bar and the log
      p.board.setSize(canvas.width, canvas.height); p.board.doLayout();
      Graphics2D bg = (Graphics2D) gr.create(); bg.clipRect(0, by, w, stripY - by); bg.translate(canvas.x, canvas.y); p.board.printAll(bg); bg.dispose();
    } else { p.board.setSize(bwNow, bh); p.board.doLayout(); Graphics2D bg = (Graphics2D) gr.create(bx, by, bwNow, bh); p.board.printAll(bg); bg.dispose(); }
    if (side) {   // the battle's panel from the first frame; the armies' hidden under the titles and the tour, then in over the battle's first second (core film standards)
      double t = noColumn ? 0 : columnFrom < 0 ? 1 : Math.min(1, (Clock.now() - columnFrom) / 1000.0);
      if (t >= 1) paintColumns(gr);
      else { paintBattle(gr); if (t > 0) { BufferedImage lay = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); Graphics2D lg = lay.createGraphics();
        lg.setRenderingHints(gr.getRenderingHints()); paintColumns(lg); lg.dispose();
        Graphics2D cg = (Graphics2D) gr.create(); cg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) t)); cg.drawImage(lay, 0, 0, null); cg.dispose(); } }
    } else { paintTopBar(gr); battleRect = null; }
    if (endStrip) { if (!side) paintBoxCorner(gr); gr.dispose(); return im; }
    int cardsW = side ? 0 : paintStripCard(gr);
    gr.setColor(PARCH); gr.fillRect(0, stripY, w - cardsW, h - stripY);
    paintLog(gr, caption, w - cardsW);
    if (!side) { paintRack(gr); paintArrivals(gr); paintCardFlights(gr); }   // over the battlefield and the strip
    headBottom = by; headRect = null;
    if (canvas != null) p.board.paintCombatPanel(gr, canvas.x, canvas.y, new java.awt.geom.Rectangle2D.Double(0, by, w, bh), u);
    else p.board.paintCombatPanel(gr, bx, by, bwNow, bh, u);   // the film's combat panel (a style), over the battlefield
    paintHeadline(gr);
    paintCallout(gr);
    gr.dispose();
    return im;
  }

  // ---------------------------------------------------------------- callouts over the battlefield
  /** The moments a film calls out over the battlefield in a titled box (CCA's films: "Leader evades…", "&lt;unit&gt;
   *  cannot retreat!"; Mark, 1 Dec 2026, from the MD15 film), by the log line that tells of it: the title's key, and
   *  whether it is bad news (red) or not (gold). The box holds the line itself under the title. */
  static final Map<String, String[]> CALLOUTS = new HashMap<>();
  static {
    for (String k : new String[] { "log.cannotRetreat", "log.cannotRetreatHexes", "log.cannotRetreatWhy", "log.squareNoRetreatLoses", "log.leaderNoRetreat" }) CALLOUTS.put(k, new String[] { "ui.film.call.noRetreat", "red", "after" });
    CALLOUTS.put("log.leaderHit", new String[] { "ui.film.call.leaderLost", "red", "after" });
    CALLOUTS.put("log.leaderSurvives", new String[] { "ui.film.call.leaderSafe", "gold", "after" });
    CALLOUTS.put("log.formsSquare", new String[] { "ui.film.call.square", "gold", "before" });
    CALLOUTS.put("log.hastySpare", new String[] { "ui.film.call.square", "gold", "before" });
    CALLOUTS.put("log.fmSquare", new String[] { "ui.film.call.square", "gold", "before" });
    CALLOUTS.put("log.playsFirstStrike", new String[] { "ui.film.call.firstStrike", "gold", "before" });
    CALLOUTS.put("log.strikesFirst", new String[] { "ui.film.call.firstStrike", "gold", "before" });   // a Tactician's First Strike, Canister, Coup de Main
  }
  /** How long a callout shows, its fade, and how much longer its step is held to read it. */
  static final long CALL_MS = 4200, CALL_FADE_MS = 350, CALL_EXTRA_MS = 1000;
  /** A callout's call (Mark, 2 Dec 2026: "flag up lucky multiple hits/blocked retreats. in a period appropriate popup
   *  and sound"): a bugle call for a lucky roll (its hits and any blocks lost for want of a retreat), cut short. */
  static final Map<String, String> CALL_SOUND = new HashMap<>();
  static { CALL_SOUND.put("ui.film.call.lucky", "bugle"); }
  static final long CALL_SOUND_MS = 2200; static final float CALL_DB = -5f;
  Callout callout; long calloutFrom = -1;
  /** The callouts still to come in this step, each once the one before it has gone. */
  final Deque<Callout> callQueue = new ArrayDeque<>();
  /** The step's callouts: [0] the one shown as the step begins (a First Strike, a square: what is about to happen), [1]
   *  those shown once the dice have settled and the moves are made, in turn (the board never runs ahead of the game:
   *  a lucky roll, then a unit that cannot retreat, a Leader lost or spared). Each is {title, the line, "red"|"gold",
   *  title key}. */
  static List<List<Callout>> calloutsIn(Game g, int lines0, int rolls0) {
    List<Callout> before = new ArrayList<>(), after = new ArrayList<>();
    stepLines0 = lines0; luckyBlocked = false;
    Callout lucky = STYLE.luckyCallout ? lucky(g, rolls0) : null; if (lucky != null) after.add(lucky);
    boolean told = lucky != null && luckyBlocked;   // one combined callout, never a second box for the retreat
    List<String> log = g.log(); List<ccue.engine.Msg> msgs = g.logMsgs();
    if (msgs.size() == log.size()) {
      Set<String> seen = new HashSet<>();
      for (int k = Math.min(lines0, log.size()); k < log.size(); k++) {
        String[] c = CALLOUTS.get(msgs.get(k).key); if (c == null || told && "ui.film.call.noRetreat".equals(c[0])) continue;
        boolean pre = "before".equals(c[2]);
        if (pre ? !before.isEmpty() : !seen.add(c[0])) continue;   // one of each kind a step
        String pl = prose(g, msgs.get(k), true);   // a callout never lists the dice
        (pre ? before : after).add(callout(I18n.t(c[0]), pl != null ? pl : log.get(k), c[1], c[0], !pre));
      }
    }
    return Arrays.asList(before, after);
  }
  /** The step's luckiest roll, called out when the blocks it took, its hits and the blocks lost by a unit that could not
   *  retreat from its flags together (Mark, 2 Dec 2026: "lucky retreat hits are included in lucky hits as a combined
   *  thing"), come to two or more that it had a 1 in 12 chance or less of taking (CCA's films' lucky roll). With blocks
   *  lost for want of a retreat, a flag counts as a hit would. Null: no such roll. */
  /** A callout of this game's: its tone, and the call heard with it (CALL_SOUND). */
  static Callout callout(String title, String line, String colour, String key, boolean after) {
    return new Callout(title, line, "red".equals(colour) ? Callout.Tone.RED : Callout.Tone.GOLD, key, after, CALL_SOUND.get(key), CALL_SOUND_MS);
  }
  /** The last lucky roll found counted blocks lost for want of a retreat (one combined callout, never a second box). */
  static boolean luckyBlocked;
  static Callout lucky(Game g, int rolls0) {
    ccnue.results.CcnResults hooks = new ccnue.results.CcnResults(); List<String> die = hooks.die();
    // the blocks each unit lost this step because it could not retreat
    Map<Integer, Integer> blocked = new HashMap<>();
    List<ccue.engine.Msg> msgs = g.logMsgs();
    for (int k = Math.max(0, msgs.size() - 400); k < msgs.size(); k++) {
      ccue.engine.Msg m = msgs.get(k); int at = "log.cannotRetreatWhy".equals(m.key) ? 5 : "log.cannotRetreatHexes".equals(m.key) ? 3 : "log.squareNoRetreatLoses".equals(m.key) ? 1 : -1;
      if (at < 0 || k < stepLines0 || m.args.length <= at || !(m.args[at] instanceof Integer)) continue;
      Integer id = Sounds.pieceId(m.args[0]); if (id != null) blocked.merge(id, (Integer) m.args[at], Integer::sum);
    }
    double best = ccue.film.Luck.CALL_AT; Callout out = null;
    for (int i = Math.max(0, rolls0); i < g.rolls.size(); i++) {
      ccue.results.RollInfo x; try { x = hooks.roll(g, i); } catch (RuntimeException e) { continue; }
      if (x == null || x.hitFaces == null || "leader-check".equals(x.purpose) || x.hits < 0) continue;
      int lost = x.flags > 0 ? blocked.getOrDefault(g.rolls.get(i).targetId, 0) : 0;
      int took = x.hits + lost, need = x.hits + (lost > 0 ? x.flags : 0), n = x.faces.size();
      if (took < 2 || need < 1 || n < need) continue;
      Set<String> scoring = new HashSet<>(x.hitFaces); if (lost > 0) scoring.add("FLAG");
      double p = ccue.results.RollInfo.chance(die, scoring);
      if (p <= 0 || p >= 1) continue;
      double atLeast = ccue.film.Luck.atLeast(n, need, p);
      if (atLeast > best) continue;
      best = atLeast;
      String who = I18n.side(g, "TOP".equals(x.side) ? Side.TOP : Side.BOTTOM);
      // the outcome and its theme only, never a tally of hits, dice or odds (Mark, 3 Dec 2026: "don't, it's boring and
      // unnecessary. just stick with outcome and theme"; core film standard)
      Piece t = null; try { t = g.piece(g.rolls.get(i).targetId); } catch (RuntimeException e) { }
      String line = t == null ? I18n.t("ui.film.call.luckyFortune", who)
          : I18n.t(t.gone ? "ui.film.call.luckyDestroys" : lost > 0 ? "ui.film.call.luckyBroken" : "ui.film.call.luckyStrikes", who, StoryReader.name(g, t));
      out = callout(I18n.t("ui.film.call.lucky"), line, "gold", "ui.film.call.lucky", true); luckyBlocked = lost > 0;
    }
    return out;
  }
  /** Where this step's log lines begin (set as each step is read). */
  static int stepLines0;
  /** Shows a callout now, its call heard with it (when the film has sound). */
  void startCallout(Callout c) {
    callout = c; calloutFrom = Clock.now();
    List<Object[]> h = Sounds.heardInFilm;
    if (c != null && c.sound != null && h != null && effect("sound")) synchronized (h) { h.add(new Object[] { Clock.now() + 120, c.sound, CALL_DB, c.soundMs }); }
  }
  /** The next callout waiting, once the one showing has gone (false: none left). */
  boolean nextCallout() {
    if (calloutShowing() || callQueue.isEmpty()) return false;
    startCallout(callQueue.poll()); return true;
  }
  boolean calloutShowing() { return callout != null && Clock.now() - calloutFrom < CALL_MS; }
  void paintCallout(Graphics2D gr) {
    if (!calloutShowing()) return;
    long t = Clock.now() - calloutFrom;
    double a = Math.min(1, Math.min(t / (double) CALL_FADE_MS, (CALL_MS - t) / (double) CALL_FADE_MS)); if (a <= 0) return;
    // a period notice (Mark, 2 Dec 2026: "in a period appropriate popup"), drawn by core's Callout in the film's style
    Font hf = serif(Font.BOLD, 34), bf = serif(Font.PLAIN, 26);
    int bwMax = (int) Math.min(bw * 0.62, 860 * u);
    int[] sz = callout.size(gr, hf, bf, u, bwMax, STYLE.callout); int boxW = sz[0], boxH = sz[1];   // wrapped, never cut
    int visibleW = bw + (int) Math.round((w - bx - bw) * zoomed);
    int x0 = bx + (visibleW - boxW) / 2, y0 = headBottom + (int) Math.round(26 * u);   // under a headline showing
    int[] at = clearSpot(boxW, boxH, x0, y0, headRect);
    double pop = Math.min(1, t / 220.0), sc = 0.85 + 0.15 * (1 - Math.pow(1 - pop, 3));
    callout.paint(gr, hf, bf, u, at[0], at[1], boxW, boxH, STYLE.callout, a, sc);
  }

  // ---------------------------------------------------------------- headlines over the battlefield
  /** The action's headlines (StoryReader.headlines, as CCA's films; Mark, 24 Nov 2026: "Main headlines of the action
   *  should appear over the board"): one or two lines across the top of the battlefield, the main one large, the score
   *  under it, shown once the step's dice and moves have played out and faded after {@link #HEAD_MS}. */
  static final long HEAD_MS = 3200, HEAD_FADE_MS = 450;
  List<String> head = Collections.emptyList(); long headFrom = -1, headMs = HEAD_MS;
  /** Where the headline band ends (a callout goes under it). */
  int headBottom;
  void showHeadline(List<String> lines, long ms) { head = lines == null ? Collections.emptyList() : lines; headFrom = Clock.now(); headMs = ms; }
  boolean headlineShowing() { return !head.isEmpty() && headFrom >= 0 && Clock.now() - headFrom < headMs; }
  void paintHeadline(Graphics2D gr) {
    if (!headlineShowing()) return;
    long t = Clock.now() - headFrom;
    double a = Math.min(1, Math.min(t / (double) HEAD_FADE_MS, (headMs - t) / (double) HEAD_FADE_MS)); if (a <= 0) return;
    int visibleW = bw + (int) Math.round((w - bx - bw) * zoomed);
    Font mf = serif(Font.BOLD, 46), sf = serif(Font.BOLD, 30);
    FontMetrics mm = gr.getFontMetrics(mf), sm = gr.getFontMetrics(sf);
    int padX = (int) Math.round(28 * u), maxW = visibleW - 2 * padX - (int) Math.round(60 * u);
    List<String[]> rows = new ArrayList<>();   // {text, "m"|"s"}: wrapped, never cut
    for (int i = 0; i < head.size(); i++) for (String l : wrap(head.get(i), i == 0 ? mm : sm, maxW)) rows.add(new String[] { l, i == 0 ? "m" : "s" });
    int tw = 0, th = 0; for (String[] r : rows) { FontMetrics fm = r[1].equals("m") ? mm : sm; tw = Math.max(tw, fm.stringWidth(r[0])); th += fm.getHeight(); }
    int padY = (int) Math.round(12 * u), boxW = tw + 2 * padX, boxH = th + 2 * padY;
    int[] at = clearSpot(boxW, boxH, bx + (visibleW - boxW) / 2, by + (int) Math.round(16 * u), null); int x = at[0], y = at[1];
    Graphics2D g2 = (Graphics2D) gr.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
    int arc = (int) Math.round(16 * u);
    g2.setColor(new Color(18, 16, 22, 215)); g2.fillRoundRect(x, y, boxW, boxH, arc, arc);
    g2.setColor(GOLD); g2.setStroke(new BasicStroke((float) (2.2 * u))); g2.drawRoundRect(x, y, boxW, boxH, arc, arc);
    int ly = y + padY;
    for (String[] r : rows) {
      boolean m = r[1].equals("m"); FontMetrics fm = m ? mm : sm; g2.setFont(m ? mf : sf);
      g2.setColor(m ? new Color(0xf3e7c4) : GOLD); g2.drawString(r[0], x + (boxW - fm.stringWidth(r[0])) / 2, ly + fm.getAscent()); ly += fm.getHeight();
    }
    g2.dispose();
    headBottom = y + boxH; headRect = new java.awt.geom.Rectangle2D.Double(x, y, boxW, boxH);
  }
  /** The headline's box this frame, or null (a callout keeps clear of it). */
  java.awt.geom.Rectangle2D headRect;
  /**
   * Where a box laid over the battlefield goes: where it was meant to be ({@code x0}, {@code y0}) unless it would cover the
   * dice on the battlefield or a unit in the fight (BoardCanvas.filmKeep), else the first of the top, middle and foot of
   * the battlefield seen, centred, then at its left and right, that covers none, else the one that covers least (Mark,
   * 2 Dec 2026: "don't cover up dice results or pieces involved in a melee - with any other elements such as captions").
   * {@code avoid}: another box it must not cover. Returns {x, y}.
   */
  int[] clearSpot(int boxW, int boxH, int x0, int y0, java.awt.geom.Rectangle2D avoid) {
    int visibleW = bw + (int) Math.round((w - bx - bw) * zoomed), m = (int) Math.round(16 * u);
    int[] s = Callout.clearSpot(new Rectangle(bx, by, visibleW, stripY - by), m, boxW, boxH, x0, y0, new ArrayList<>(p.board.filmKeep), avoid);
    if ((s[0] != x0 || s[1] != y0) && Boolean.getBoolean("film.debug")) System.out.println("MOVED box " + boxW + "x" + boxH + " to " + s[0] + "," + s[1] + " at " + Clock.now());
    return s;
  }

  // ---------------------------------------------------------------- the armies' panels and the battle

  static final Side[] SIDES = { Side.TOP, Side.BOTTOM };
  static Color nation(Game g, Side s) { Types.Nation n = g.scenario.sideNation.get(s); return n == null ? Color.GRAY : BoardCanvas.nationColour(n); }
  Font serif(int style, double px) { return new Font(Font.SERIF, style, (int) Math.round(px * u)); }
  Font sans(int style, double px) { return new Font(Font.SANS_SERIF, style, (int) Math.round(px * u)); }

  /** The battle's panel in the left column, where the armies' panels leave it (set as a frame is drawn; null without the
   *  column): the game and scenario details, up from the opening's first frame (core "Battle film opening: the game and
   *  scenario details at once"; Mark, 6 Dec 2026: "in videos, the game and scenario details (e.g. as shown) should fade in
   *  immediately"). The titles leave it as it is ({@code FilmRun.Host.titleClear}). */
  Rectangle battleRect;
  /** The battle's panel alone (the opening and the tour: the armies' panels come with the battle). */
  void paintBattle(Graphics2D gr) {
    int colW = bx, pad = (int) Math.round(14 * u);
    int topH = armyPanel(gr, Side.TOP, pad, pad, colW - 2 * pad, true);
    int botH = armyPanel(gr, Side.BOTTOM, pad, 0, colW - 2 * pad, true);
    int y = pad + topH + pad, room = stripY - pad - botH - pad - y;
    battleRect = new Rectangle(0, y - pad / 2, colW, Math.max(0, room + pad));
    battlePanel(gr, pad, y, colW - 2 * pad, room);
  }
  /** The left column (top army, battle, bottom army) and the card in play on the right, by the army on turn. */
  void paintColumns(Graphics2D gr) {
    int colW = bx, pad = (int) Math.round(14 * u);
    int topH = armyPanel(gr, Side.TOP, pad, pad, colW - 2 * pad, false);
    int botH = armyPanel(gr, Side.BOTTOM, pad, 0, colW - 2 * pad, true);
    armyPanel(gr, Side.BOTTOM, pad, stripY - pad - botH, colW - 2 * pad, false);
    battleRect = new Rectangle(0, pad + topH + pad / 2, colW, Math.max(0, stripY - pad - botH - pad - (pad + topH + pad) + pad));
    battlePanel(gr, pad, pad + topH + pad, colW - 2 * pad, stripY - pad - botH - pad - (pad + topH + pad));
    // the card in play, right of the battlefield, at the top or foot by the army on turn
    BufferedImage card = zoomed > 0 ? null : cardNow(); if (card == null) return;   // under a close-up's battlefield meanwhile
    int rx = bx + bw, rw = w - rx, cw = rw - 2 * pad, ch = (int) Math.round(cw * card.getHeight() / (double) card.getWidth());
    int maxH = (stripY - 3 * pad) / 2; if (ch > maxH) { ch = maxH; cw = (int) Math.round(ch * card.getWidth() / (double) card.getHeight()); }
    int cx = rx + (rw - cw) / 2, cy = g.active() == Side.TOP ? pad : stripY - pad - ch;
    drawCard(gr, card, cx, cy, cw, ch);
  }
  /** The card in play now (the one the army on turn played), greyed for a Counter-Attack's copy as the table shows it. */
  BufferedImage cardNow() {
    Card c = g.played(); if (c == null) return null;
    return CardFaces.image(c);
  }
  static void drawCard(Graphics2D gr, BufferedImage card, int x, int y, int cw, int ch) {
    Graphics2D g2 = (Graphics2D) gr.create();
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g2.setColor(new Color(0, 0, 0, 120)); g2.fillRoundRect(x + 4, y + 6, cw, ch, 14, 14);
    g2.drawImage(stepDown(card, cw, ch), x, y, null);
    g2.dispose();
  }
  /** A large picture brought down to its drawn size by halves (sharp, not grainy). */
  static BufferedImage stepDown(BufferedImage src, int tw, int th) {
    BufferedImage cur = src;
    while (cur.getWidth() / 2 >= tw && cur.getHeight() / 2 >= th) cur = scaled(cur, cur.getWidth() / 2, cur.getHeight() / 2);
    return scaled(cur, Math.max(1, tw), Math.max(1, th));
  }
  static BufferedImage scaled(BufferedImage cur, int cw, int ch) {
    BufferedImage o = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = o.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(cur, 0, 0, cw, ch, null); g.dispose(); return o;
  }

  /**
   * An army's panel, CCA's layout (Mark, 1 Dec 2026, from the MD15 film against Richard: "leader icons, national banners
   * rather than blank blue/red, fitting text and banner spots within the left hand panels, showing player names"): the
   * panel in the army's colour; the commander's portrait beside the army's name, the commander in gold and "Played by";
   * then "VICTORY BANNERS n/N" and the slots, each banner won showing the army's own Victory Banner. Eight slots or fewer
   * (most scenarios) four to a row at full size; 9 to 12 six to a row and 13 or more seven, smaller (Mark: "save it for
   * 9+"). A banner earned only by two exits (M510) is never shown in part ("there's no such thing as a half-banner, it
   * is 1 or nothing"): its slot stays empty, outlined in gold with "1/2", and the count says "1 of 2 exits". The bottom
   * army's mirrors the top one's (slots, count, then the portrait row at the foot). A gold border while it is on turn.
   * Nothing wraps: the lines shrink to fit, then end in "…" (Mark's rule for the side panels). {@code measure}: only its
   * height. Returns its height.
   */
  int armyPanel(Graphics2D gr, Side s, int x, int y, int cw, boolean measure) {
    boolean mirror = s == Side.BOTTOM;
    int pad = (int) Math.round(13 * u), gap = (int) Math.round(7 * u);
    String name = I18n.side(g, s), cmd = g.scenario.commander.getOrDefault(s, "").replace('_', ' '), pl = PLAYERS.getOrDefault(s, "");
    // the player's name alone, no "Played by" (Mark, 2 Dec 2026: "just name in italics ? or normal but in ~ Mark B ~"):
    // italics, or -Dplayerstyle=tilde for "~ Mark B ~"
    boolean tilde = "tilde".equals(System.getProperty("playerstyle"));
    String played = pl.isEmpty() ? "" : tilde ? "~ " + pl + " ~" : pl;
    BufferedImage por = portrait(s);
    int ph = (int) Math.round(96 * u), pw = por == null ? 0 : (int) Math.round(ph * por.getWidth() / (double) por.getHeight());
    int tx = x + pad + (pw > 0 ? pw + (int) Math.round(12 * u) : 0), tw = x + cw - pad - tx;
    Font nameF = fitFont(gr, serif(Font.BOLD, 34), name, tw, (int) Math.round(20 * u));
    Font cmdF = fitFont(gr, sans(Font.BOLD, 22), cmd, tw, (int) Math.round(14 * u));
    Font plF = fitFont(gr, sans(tilde ? Font.PLAIN : Font.ITALIC, 20), played, tw, (int) Math.round(13 * u));
    int need = g.bannersNeeded(s), have = g.banners(s);
    int[] part = exitProgress(s);
    String count = I18n.t("ui.film.bannersCount", have, need) + (part == null ? "" : " \u00b7 " + I18n.t("ui.film.bannerPart", part[0], part[1]));
    Font countF = fitFont(gr, sans(Font.BOLD, 19), count, cw - 2 * pad, (int) Math.round(12 * u));
    int slots = Math.max(need, have), perRow = slots <= 4 ? Math.max(1, slots) : slots <= 8 ? 4 : slots <= 12 ? 6 : 7;
    int rows = slots <= 0 ? 0 : (slots + perRow - 1) / perRow;
    int cols = Math.max(4, perRow), sw = (cw - 2 * pad - (cols - 1) * gap) / cols, sh = (int) Math.round(sw * 40 / 44.0);
    FontMetrics nf = gr.getFontMetrics(nameF), cf = gr.getFontMetrics(cmdF), pf = gr.getFontMetrics(plF), kf = gr.getFontMetrics(countF);
    int textH = nf.getHeight() + (cmd.isEmpty() ? 0 : cf.getHeight()) + (played.isEmpty() ? 0 : pf.getHeight());
    int headH = Math.max(pw > 0 ? ph : 0, textH), gridH = rows == 0 ? 0 : rows * sh + (rows - 1) * gap;
    int hgt = pad + headH + gap + kf.getHeight() + (rows > 0 ? gap + gridH : 0) + pad;
    if (measure) return hgt;
    Color nc = nation(g, s);
    Shape box = new java.awt.geom.RoundRectangle2D.Double(x, y, cw, hgt, 18 * u, 18 * u);
    Color lite = shade(nc, 0.95), dark = shade(nc, 0.6);
    gr.setPaint(new GradientPaint(0, y, mirror ? dark : lite, 0, y + hgt, mirror ? lite : dark)); gr.fill(box);
    boolean onTurn = g.phase() != Game.Phase.OVER && g.active() == s;
    gr.setStroke(new BasicStroke((float) ((onTurn ? 3.5 : 1.5) * u))); gr.setColor(onTurn ? GOLD : new Color(255, 255, 255, 90)); gr.draw(box);
    int[] cy = { y + pad };
    Runnable head = () -> {
      int top = cy[0];
      if (pw > 0) {
        int py = top + (headH - ph) / 2;
        gr.drawImage(stepDown(por, pw, ph), x + pad, py, null);
        gr.setColor(GOLD); gr.setStroke(new BasicStroke((float) (2.5 * u))); gr.drawRect(x + pad, py, pw, ph);
      }
      int ty = top + (headH - textH) / 2;
      gr.setFont(nameF); gr.setColor(Color.WHITE); gr.drawString(ellipsize(name, nf, tw), tx, ty + nf.getAscent()); ty += nf.getHeight();
      if (!cmd.isEmpty()) { gr.setFont(cmdF); gr.setColor(GOLD); gr.drawString(ellipsize(cmd, cf, tw), tx, ty + cf.getAscent()); ty += cf.getHeight(); }
      if (!played.isEmpty()) { gr.setFont(plF); gr.setColor(new Color(0xebe4d2)); gr.drawString(ellipsize(played, pf, tw), tx, ty + pf.getAscent()); }
      cy[0] += headH + gap;
    };
    Runnable countRow = () -> { gr.setFont(countF); gr.setColor(new Color(0xf0ebdc)); gr.drawString(ellipsize(count, kf, cw - 2 * pad), x + pad, cy[0] + kf.getAscent()); cy[0] += kf.getHeight() + gap; };
    Runnable grid = () -> {
      if (rows == 0) return;
      BufferedImage flag = BoardCanvas.vbImage(g, s); BufferedImage fl = flag == null ? null : stepDown(flag, sw, sh);
      for (int i = 0; i < slots; i++) {
        int r = i / perRow, k = i % perRow, rr = mirror ? rows - 1 - r : r;   // the bottom army's fill from the bottom row
        int sx = x + pad + k * (sw + gap), sy = cy[0] + rr * (sh + gap);
        if (i < have) {
          if (fl != null) gr.drawImage(fl, sx, sy, null); else { gr.setColor(nc); gr.fillRect(sx, sy, sw, sh); }
          gr.setColor(GOLD); gr.setStroke(new BasicStroke((float) (2.5 * u))); gr.drawRect(sx, sy, sw, sh);
        } else if (i == have && part != null) {   // a banner on its way (one exit of two): never part of a flag
          dashed(gr, sx, sy, sw, sh, GOLD);
          Font hf = sans(Font.BOLD, Math.max(10, sw / u / 3)); gr.setFont(hf); FontMetrics hm = gr.getFontMetrics(); String t = part[0] + "/" + part[1];
          gr.setColor(GOLD); gr.drawString(t, sx + (sw - hm.stringWidth(t)) / 2, sy + (sh + hm.getAscent() - hm.getDescent()) / 2);
        } else dashed(gr, sx, sy, sw, sh, new Color(255, 255, 255, 150));
      }
      cy[0] += gridH + gap;
    };
    if (!mirror) { head.run(); countRow.run(); grid.run(); }
    else { grid.run(); countRow.run(); head.run(); }
    return hgt;
  }
  static Color shade(Color c, double f) { return new Color((int) (c.getRed() * f), (int) (c.getGreen() * f), (int) (c.getBlue() * f), 240); }
  void dashed(Graphics2D gr, int x, int y, int w0, int h0, Color c) {
    float d = (float) (5 * u);
    gr.setColor(c); gr.setStroke(new BasicStroke((float) (1.6 * u), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] { d, d }, 0f)); gr.drawRect(x, y, w0, h0);
  }
  /** A banner part earned (exits that pay one banner for every per= units, M510/M511): {exits counted, per}, or null. */
  int[] exitProgress(Side s) {
    for (Scenario.Exit e : g.scenario.exits) {
      if (e.side != s || e.per <= 1 || e.group()) continue;
      int m = 0;
      for (Piece q : g.pieces()) {
        if (!q.exited || q.side != s || q.isLeader() || q.exitEnemy != e.enemy) continue;
        if (e.arm != null && q.arm() != e.arm) continue;
        if (e.noCossack && q.type != null && q.type.is(Types.Trait.COSSACK)) continue;
        if (e.tag != null && !e.tag.equals(q.tag)) continue;
        m++;
      }
      if (!e.enemy) m -= e.after;
      if (m > 0 && m % e.per != 0) return new int[] { m % e.per, e.per };
    }
    return null;
  }
  /**
   * The commander's portrait. Both armies' from the same kind of source (Mark, 1 Dec 2026: "the portrait of Napoleon is
   * the game one. They should use the same type of source"): paintings when both commanders have one (the scenario's
   * historical portrait, a Leaders of Honor portrait, a public domain hist_ one, or a scenario portrait that is a
   * painting), otherwise the game's Leader art for both; the army's flag where there is neither.
   */
  BufferedImage portrait(Side s) {
    if (portraits == null) {
      portraits = new EnumMap<>(Side.class);
      BufferedImage a = painting(Side.TOP), b = painting(Side.BOTTOM);
      boolean paint = a != null && b != null;
      for (Side sd : SIDES) {
        BufferedImage im = paint ? (sd == Side.TOP ? a : b) : gameArt(sd);
        if (im == null) im = BoardCanvas.vbImage(g, sd);
        if (im != null) portraits.put(sd, im);
      }
    }
    return portraits.get(s);
  }
  private Map<Side, BufferedImage> portraits;
  /** Paintings are the size of the historical portraits (84 x 106); the game's Leader art is half that. */
  static boolean isPainting(BufferedImage im) { return im != null && im.getHeight() >= 90; }
  BufferedImage painting(Side s) {
    String h = g.scenario.historical.get(s); BufferedImage im = h == null ? null : Art.get(h);
    if (isPainting(im)) return im;
    String c = g.scenario.commander.getOrDefault(s, "").replace('_', ' ').trim(); Types.Nation n = g.scenario.sideNation.get(s);
    if (!c.isEmpty()) {
      String k = HonorPanel.key(BoardCanvas.LOH_ALIAS.getOrDefault(c, FILM_LOH.getOrDefault(c, c)));
      im = GamePanel.namesake(c, n) != null ? null : Art.get("loh_" + k + ".png"); if (isPainting(im)) return im;   // not his namesake's (P406 Eugen)
      im = Art.get("hist_" + nat(n) + "_" + HonorPanel.key(c) + ".jpg"); if (isPainting(im)) return im;
    }
    String pn = g.scenario.portrait.get(s); im = pn == null ? null : Art.get(pn);
    if (isPainting(im)) return im;
    im = c.isEmpty() ? null : Art.get("ldr_" + nat(n) + "_" + HonorPanel.key(c) + "_1815.png");   // Lawrence's Wellington
    return isPainting(im) ? im : null;
  }
  BufferedImage gameArt(Side s) {
    String c = g.scenario.commander.getOrDefault(s, ""); Types.Nation n = g.scenario.sideNation.get(s);
    BufferedImage im = GamePanel.commanderPortrait(c, n);
    if (im != null && !isPainting(im)) return im;
    String pn = g.scenario.portrait.get(s); BufferedImage sp = pn == null ? null : Art.get(pn);
    if (sp != null && !isPainting(sp)) return sp;
    return im != null ? im : sp;
  }
  /** Commanders whose Leaders of Honor portrait is named otherwise. */
  static final Map<String, String> FILM_LOH = new HashMap<>();
  static { FILM_LOH.put("Wellington", "Wellesley"); }
  static String nat(Types.Nation n) { return n == Types.Nation.FRENCH ? "FRA" : n == Types.Nation.BRITISH ? "ENG" : n == Types.Nation.PRUSSIAN ? "PRU" : n == Types.Nation.AUSTRIAN ? "AUS" : n == Types.Nation.RUSSIAN ? "RUS" : n == Types.Nation.SPANISH ? "SPA" : "DBL"; }
  /** The battle between the panels: its name in gold (no filler, shrunk to fit), its date, and its GMT box. */
  void battlePanel(Graphics2D gr, int x, int y, int cw, int room) {
    if (room <= 0) return;
    String name = shortName(g.scenario.name.isEmpty() ? g.scenario.code : g.scenario.name);
    Font dateF = serif(Font.PLAIN, 26), nameF = fitFont(gr, serif(Font.BOLD, 40), name, cw, (int) Math.round(16 * u));
    FontMetrics nf = gr.getFontMetrics(nameF), df = gr.getFontMetrics(dateF);
    String shown = ellipsize(name, nf, cw);
    int cy = y + (int) Math.round(10 * u);
    gr.setFont(nameF); gr.setColor(GOLD); gr.drawString(shown, x + (cw - nf.stringWidth(shown)) / 2, cy + nf.getAscent()); cy += nf.getHeight();
    if (!g.scenario.date.isEmpty()) { gr.setFont(dateF); gr.setColor(new Color(0xe8e0c8)); Font fd = fitFont(gr, dateF, g.scenario.date, cw, (int) Math.round(12 * u)); gr.setFont(fd); df = gr.getFontMetrics(fd); String d = ellipsize(g.scenario.date, df, cw); gr.drawString(d, x + (cw - df.stringWidth(d)) / 2, cy + df.getAscent()); cy += df.getHeight(); }
    // a GMT scenario's box; a commandsandcolors.net one the C&C.net logo (Mark, 1 Dec 2026)
    BufferedImage box = g.scenario.official ? GmtBoxes.cover(g.scenario.box()) : Art.get("ccnnet_logo.png");
    int left = y + room - cy - (int) Math.round(16 * u);
    if (box != null && left > 60 * u) {
      int bh0 = left, bw0 = (int) Math.round(bh0 * box.getWidth() / (double) box.getHeight());
      int maxW = g.scenario.official ? cw : (int) (cw * 0.8);
      if (bw0 > maxW) { bw0 = maxW; bh0 = (int) Math.round(bw0 * box.getHeight() / (double) box.getWidth()); }
      gr.drawImage(stepDown(box, bw0, bh0), x + (cw - bw0) / 2, cy + (int) Math.round(8 * u) + (left - bh0) / 2, null);
    }
  }
  /** A colour laid at this alpha (0-255) over another. */
  static Color over(Color c, int alpha, Color under) {
    double a = alpha / 255.0;
    return new Color((int) Math.round(c.getRed() * a + under.getRed() * (1 - a)), (int) Math.round(c.getGreen() * a + under.getGreen() * (1 - a)), (int) Math.round(c.getBlue() * a + under.getBlue() * (1 - a)));
  }
  /** The text colour wanted, or dark grey where it would not stand out from the background (WCAG contrast under 3:1): the
   *  Victory Banners count in gold on the Spanish yellow (Mark, 17 Dec 2026, Epic Medellín film: "yellow background demands
   *  a contrasting colour (dark grey?) for the victory banners part"). Possibly core (docs/seeding.md, film text). */
  static Color readable(Color want, Color bg) { return contrast(want, bg) >= 3.0 ? want : contrast(INK_GREY, bg) >= contrast(want, bg) ? INK_GREY : want; }
  static final Color INK_GREY = new Color(0x2a2a2a);
  static double contrast(Color a, Color b) { double la = lum(a), lb = lum(b); return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05); }
  static double lum(Color c) { return 0.2126 * lin(c.getRed()) + 0.7152 * lin(c.getGreen()) + 0.0722 * lin(c.getBlue()); }
  static double lin(int v) { double x = v / 255.0; return x <= 0.03928 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4); }
  /** Epic and Grand Battle boards: the armies along the top, one half each. */
  void paintTopBar(Graphics2D gr) {
    int bar = by, pad = (int) Math.round(16 * u);
    for (int i = 0; i < 2; i++) {
      Side s = SIDES[i]; int x0 = i * w / 2, x1 = (i + 1) * w / 2;
      Color nc = nation(g, s); gr.setColor(new Color(nc.getRed(), nc.getGreen(), nc.getBlue(), 150)); gr.fillRect(x0, 0, x1 - x0, bar);
      Color bg = over(nc, 150, DARK);
      if (g.phase() != Game.Phase.OVER && g.active() == s) { gr.setColor(GOLD); gr.setStroke(new BasicStroke((float) (3 * u))); gr.drawRect(x0 + 2, 2, x1 - x0 - 4, bar - 4); }
      String c = g.banners(s) + "/" + g.bannersNeeded(s);   // after the army's Victory Banner (Mark, 17 Dec 2026: "represent with a VB icon, to save space")
      Font f = serif(Font.BOLD, 30); FontMetrics cf = gr.getFontMetrics(sans(Font.BOLD, 28)), hf = gr.getFontMetrics(sans(Font.BOLD, 26));
      Color ink = readable(Color.WHITE, bg); int gap = (int) Math.round(6 * u), sep = (int) Math.round(15 * u);
      // the commander in a gilt oval (the side panels' portrait; Mark, 17 Dec 2026: "historical cic icons"), the army and
      // its player, then straight after them (Mark: "line up after the names. if need be use two lines Nationality/ player
      // then Command icon (number) Tactician icon (number) SQUARE TRACK VB symbol n/z"): the hand (its cards come out of
      // it, paintArrivals), the Tactician cards, the Infantry in Square track and the Victory Banners
      // the right-hand army mirrored (Mark, 18 Dec 2026: "order the side on the right in the reverse field order to the one
      // on the left - ie. commander portrait far right... through to banner/target on the left"; "Swap wellington and lars"):
      // its portrait at the far right, its names right-aligned before it (the player before the commander), then its
      // cards, square track and Victory Banners towards the middle
      boolean mir = i == 1;
      int xl = x0 + pad, nameRight = x1 - pad; BufferedImage por = portrait(s);
      if (por != null) {
        int oh = bar - (int) Math.round(10 * u), ow = (int) Math.round(oh * 0.8), oy = (bar - oh) / 2;
        int px0 = xl; if (mir) { px0 = x1 - pad - ow; xl = px0; }
        Graphics2D q = (Graphics2D) gr.create(); q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        java.awt.geom.Ellipse2D ov = new java.awt.geom.Ellipse2D.Double(xl, oy, ow, oh);
        q.setColor(new Color(0, 0, 0, 120)); q.fill(new java.awt.geom.Ellipse2D.Double(xl + 2 * u, oy + 3 * u, ow, oh));
        Shape clip = q.getClip(); q.clip(ov);
        double sc = Math.max(ow / (double) por.getWidth(), oh / (double) por.getHeight()); int dw = (int) Math.round(por.getWidth() * sc), dh = (int) Math.round(por.getHeight() * sc);
        q.drawImage(stepDown(por, dw, dh), xl + (ow - dw) / 2, oy, null); q.setClip(clip);
        q.setStroke(new BasicStroke((float) (3 * u))); q.setColor(new Color(0xc9a24a)); q.draw(ov);
        q.setStroke(new BasicStroke((float) (1 * u))); q.setColor(new Color(0x6b4e17)); q.draw(new java.awt.geom.Ellipse2D.Double(xl + 2 * u, oy + 2 * u, ow - 4 * u, oh - 4 * u));
        q.dispose();
        if (mir) { nameRight = px0 - (int) Math.round(12 * u); xl = x0 + pad; } else xl += ow + (int) Math.round(12 * u);
      }
      // the army over its player, on two lines, so the row after them has room for a Grand Battle's six square slots
      // (Mark, 17 Dec 2026: "to make room for a potential 6 track display (Grand Battles) - so me nationality and name on
      // separate lines")
      int right = x1 - pad, ih = (int) Math.round(bar * 0.66);
      // the second line is the army's historical commander, not its player (Mark, 17 Dec 2026: "give me the historical
      // leaders instead of the players"); a name too long for the room before the Command card icon, which stands where it
      // always does, ends in "…" (Mark: "should a name exceed the available space, use an ellipse to truncate the name")
      // the player after the commander (Mark, 17 Dec 2026: "add player name with centre dot separator")
      String pl = PLAYERS.getOrDefault(s, ""), army = I18n.side(g, s), cmd = g.scenario.commander.getOrDefault(s, "").replace('_', ' ').trim();
      int itemsW = barItems(gr, s, 0, 0, bar, ih, ink, bg, cf, hf, true, 0, mir);
      int nameW = Math.max((int) Math.round(40 * u), mir ? nameRight - (xl + itemsW + sep) : right - itemsW - sep - xl);
      // names too long for their room, in this order (Mark, 17 Dec 2026): the cards and counts move right into the square
      // track's unused room; both lines 12% smaller; the commander cut to 8 letters and "…"; the player cut as far as
      // needed (to 3 letters, then the commander further); the army's name last of all
      Font fa = f, fp = serif(Font.PLAIN, 24);
      pairShift = 0;
      java.util.function.BinaryOperator<String> two = (cc, pp) -> mir ? line2(pp, cc) : line2(cc, pp);
      int need = nameNeed(gr, fa, fp, army, two.apply(cmd, pl));
      if (need > nameW) { pairShift = Math.min(pairSlack(s, bar), need - nameW); nameW += pairShift; }
      if (need > nameW) { fa = fa.deriveFont(fa.getSize2D() * 0.88f); fp = fp.deriveFont(fp.getSize2D() * 0.88f); need = nameNeed(gr, fa, fp, army, two.apply(cmd, pl)); }
      FontMetrics am = gr.getFontMetrics(fa), pm = gr.getFontMetrics(fp);
      String c2 = cmd, p2 = pl;
      // refinements: a commander of several words keeps his surname first ("Gregorio de la Cuesta" -> "Cuesta"), and is
      // cut only as far as needed, never below 8 letters, before the player is cut
      if (need > nameW && c2.contains(" ")) { String last = c2.substring(c2.lastIndexOf(' ') + 1); if (last.length() > 1) c2 = last; }
      while (gr.getFontMetrics(fp).stringWidth(two.apply(c2, p2)) > nameW && c2.replace("…", "").length() > 8) c2 = cut(c2.replace("…", ""), c2.replace("…", "").length() - 1);
      while (gr.getFontMetrics(fp).stringWidth(two.apply(c2, p2)) > nameW && p2.length() > 3) p2 = cut(p2.replace("…", ""), p2.replace("…", "").length() - 1);
      while (gr.getFontMetrics(fp).stringWidth(two.apply(c2, p2)) > nameW && c2.replace("…", "").length() > 1) c2 = cut(c2.replace("…", ""), c2.replace("…", "").length() - 1);
      String l2 = ellipsize(two.apply(c2, p2), pm, nameW);
      int lineGap = (int) Math.round(2 * u), textH = am.getAscent() + am.getDescent() + (l2.isEmpty() ? 0 : lineGap + pm.getAscent() + pm.getDescent());
      int ty = (bar - textH) / 2;
      String a2 = ellipsize(army, am, nameW);
      int ax = mir ? nameRight - am.stringWidth(a2) : xl, lx = mir ? nameRight - pm.stringWidth(l2) : xl;
      gr.setFont(fa); gr.setColor(ink); gr.drawString(a2, ax, ty + am.getAscent());
      if (!l2.isEmpty()) { gr.setFont(fp); gr.drawString(l2, lx, ty + am.getAscent() + am.getDescent() + lineGap + pm.getAscent()); }
      if (mir) barItems(gr, s, xl, 0, bar, ih, ink, bg, cf, hf, false, 0, true);
      else barItems(gr, s, right - itemsW, 0, bar, ih, ink, bg, cf, hf, false, right, false);
    }
  }
  /** The cards and counts' move to the right (into the square track's unused room) for this frame's names. */
  int pairShift;
  static String cut(String t, int n) { return t.length() <= n ? t : t.substring(0, Math.max(0, n)).trim() + "…"; }
  static String line2(String cmd, String pl) { return cmd.isEmpty() ? pl : pl.isEmpty() ? cmd : cmd + " · " + pl; }
  static int nameNeed(Graphics2D gr, Font fa, Font fp, String army, String second) {
    return Math.max(gr.getFontMetrics(fa).stringWidth(army), gr.getFontMetrics(fp).stringWidth(second));
  }
  /** The square track's unused room in the bar (six slots kept for Grand Battles; this scenario's track at its right). */
  int pairSlack(Side s, int bh) {
    int n = g.squareTrack(s).length, sh2 = bh - (int) Math.round(18 * u), sw2 = (int) Math.round(sh2 * 377 / 528.0), sg = (int) Math.round(3 * u);
    return n >= 6 ? 0 : n == 0 ? 6 * sw2 + 5 * sg : (6 - n) * (sw2 + sg);
  }
  /** The top bar's row after the names, from x, in the band y..y+bh: the hand, the Tactician cards, the square track and
   *  the Victory Banners. Returns its width; with measure nothing is drawn. */
  int barItems(Graphics2D gr, Side s, int x, int y, int bh, int ih, Color ink, Color bg, FontMetrics cf, FontMetrics hf, boolean measure, int right, boolean mirror) {
    // laid out from the bar's right end (Mark, 17 Dec 2026: "VB should be right justified"; then "right shift the square
    // tracks towards the VB area, allowing half a VB banner space between the two. Move the card / counts the same, with
    // the same spacer distance between the end of that pair and the start of the square track")
    int gap = (int) Math.round(6 * u), sep = (int) Math.round(12 * u), iw = (int) Math.round(ih * 0.68);
    BufferedImage vb = BoardCanvas.vbImage(g, s);   // the army's Victory Banner and its count (Mark: "represent with a VB icon, to save space")
    int vh = ih, vw = vb == null ? 0 : (int) Math.round(vh * vb.getWidth() / (double) vb.getHeight());
    String c = g.banners(s) + "/" + g.bannersNeeded(s);
    int vbW = (vw > 0 ? vw + gap : 0) + cf.stringWidth(c), spacer = Math.max(sep, vw / 2);
    int pairW = countIcon(gr, CardFaces.back(), String.valueOf(g.hand(s).size()), 0, y, bh, iw, ih, ink, hf, s, true) + sep
        + countIcon(gr, CardFaces.tacticianBack(), String.valueOf(g.tacticianHand(s).size()), 0, y, bh, iw, ih, ink, hf, null, true);
    Card[] sq = g.squareTrack(s);
    int sh2 = bh - (int) Math.round(18 * u), sw2 = (int) Math.round(sh2 * 377 / 528.0), sg = (int) Math.round(3 * u), sy = y + (bh - sh2) / 2;
    // room for a six-slot track (Grand Battles) whatever this scenario's track, so every Epic/GB film's bar is laid out
    // the same (Mark, 17 Dec 2026: "allow room for a six slot square track in both cases"); the track sits at its right end
    int trackW = sq.length == 0 ? 0 : sq.length * sw2 + (sq.length - 1) * sg, roomW = 6 * sw2 + 5 * sg;
    int total = pairW + spacer + roomW + spacer + vbW;
    if (measure) return total;
    int vbX, trackX, pairX;
    if (mirror) {   // the right-hand army, from x at the bar's middle: Victory Banners, square track (at its left end), Tactician cards, hand
      vbX = x; trackX = x + vbW + spacer; pairX = x + vbW + spacer + roomW + spacer - pairShift;
      int px = countIcon(gr, CardFaces.tacticianBack(), String.valueOf(g.tacticianHand(s).size()), pairX, y, bh, iw, ih, ink, hf, null, false) + sep;
      countIcon(gr, CardFaces.back(), String.valueOf(g.hand(s).size()), px, y, bh, iw, ih, ink, hf, s, false);
    } else {
      vbX = right > 0 ? Math.max(x + total - vbW, right - vbW) : x + total - vbW;
      trackX = vbX - spacer - trackW; pairX = vbX - spacer - roomW - spacer - pairW + pairShift;
      int px = countIcon(gr, CardFaces.back(), String.valueOf(g.hand(s).size()), pairX, y, bh, iw, ih, ink, hf, s, false) + sep;
      countIcon(gr, CardFaces.tacticianBack(), String.valueOf(g.tacticianHand(s).size()), px, y, bh, iw, ih, ink, hf, null, false);
    }
    if (trackW > 0) {   // the game's own Infantry in Square track (the rule book's slots, in the army's colour; as Classic Vassal's column)
      BufferedImage back = CardFaces.back(); Types.Nation nat = g.scenario.sideNation.get(s);
      for (int k = 0; k < sq.length; k++) {   // slot k holds the card set aside for square marker k + 1
        int sx = trackX + k * (sw2 + sg);
        BufferedImage slot = trackSlot(nat, k + 1);
        if (slot != null) gr.drawImage(stepDown(slot, sw2, sh2), sx, sy, null);
        if (sq[k] != null && back != null) gr.drawImage(stepDown(back, sw2, sh2), sx, sy, null);   // the card under the square fills its slot
        else {   // free: the army's numbered square token on its dashed place (Mark, 17 Dec 2026: "fill with numbered square tokens when not occupied by a card")
          BufferedImage tk = BoardCanvas.squareMarker(nat, k + 1);
          // on the slot's grey dashed place (x 32-131, y 262-361 of the 377x528 art), a little larger than it (Mark, 17 Dec
          // 2026: "the gray outlined square ... is just a little smaller than what the square counters need to size to")
          if (tk != null) { int z = (int) Math.round(sw2 * 111 / 377.0); double cx = sx + sw2 * 81.5 / 377.0, cy = sy + sh2 * 311.5 / 528.0;
            gr.drawImage(stepDown(tk, z, z), (int) Math.round(cx - z / 2.0), (int) Math.round(cy - z / 2.0), null); }
        }
      }
    }
    int vx = vbX;
    if (vb != null) { Graphics2D vg = (Graphics2D) gr.create(); vg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); vg.drawImage(stepDown(vb, vw, vh), vx, y + (bh - vh) / 2, null); vg.dispose(); vx += vw + gap; }
    gr.setFont(cf.getFont()); gr.setColor(readable(GOLD, bg)); gr.drawString(c, vx, y + (bh + cf.getAscent() - cf.getDescent()) / 2);
    return vx + cf.stringWidth(c) - x;
  }
  /** Square track slot k (the rule book's, upright), its blue in the army's colour (French: the book's own); null without the art. */
  BufferedImage trackSlot(Types.Nation n, int k) {
    return trackSlots.computeIfAbsent((n == null ? "-" : n.name()) + k, key -> {
      BufferedImage src = Art.get("sqtrack_slot_" + Math.max(1, Math.min(6, k)) + ".png"); if (src == null) return null;
      if (n == Types.Nation.FRENCH || n == null) return src;
      Color to = BoardCanvas.nationColor(n); BufferedImage o = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
      for (int y = 0; y < src.getHeight(); y++) for (int x = 0; x < src.getWidth(); x++) {
        int argb = src.getRGB(x, y), r = (argb >> 16) & 255, gg = (argb >> 8) & 255, b = argb & 255;
        if (b > r + 60 && b > gg + 30) { double f = Math.min(1.6, (r + gg + b) / (1.0 + 76 + 143 + 1));
          argb = (argb & 0xff000000) | (Math.min(255, (int) (to.getRed() * f)) << 16) | (Math.min(255, (int) (to.getGreen() * f)) << 8) | Math.min(255, (int) (to.getBlue() * f)); }
        o.setRGB(x, y, argb);
      }
      return o;
    });
  }
  final Map<String, BufferedImage> trackSlots = new HashMap<>();
  /** A card back and its count, from x (frame) in the band y..y+bh of the top bar; returns where it ends. The hand's is
   *  remembered for its cards to come out of (hand: its side; null: not the hand). */
  int countIcon(Graphics2D gr, BufferedImage back, String n, int x, int y, int bh, int iw, int ih, Color ink, FontMetrics hf, Side hand, boolean measure) {
    int gap = (int) Math.round(6 * u);
    Rectangle icon = new Rectangle(x, y + (bh - ih) / 2, iw, ih);
    if (!measure) {
      if (hand != null) handIcons.put(hand, icon);
      if (back != null) { Graphics2D ig = (Graphics2D) gr.create(); ig.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        ig.setColor(new Color(0, 0, 0, 110)); ig.fillRoundRect(icon.x + 3, icon.y + 3, iw, ih, 6, 6); ig.drawImage(stepDown(back, iw, ih), icon.x, icon.y, null); ig.dispose(); }
      else { gr.setColor(PARCH); gr.fillRoundRect(icon.x, icon.y, iw, ih, 6, 6); }
      gr.setFont(hf.getFont()); gr.setColor(ink); gr.drawString(n, x + iw + gap, y + (bh + hf.getAscent() - hf.getDescent()) / 2);
    }
    return x + iw + gap + hf.stringWidth(n);
  }
  /** Epic and Grand Battle films: where the box cover stands in the bottom right corner (set by the opening frame), or null. */
  Rectangle boxRect;
  /**
   * The expansion's box (a commandsandcolors.net scenario: the C&C.net logo) in the bottom right corner of an Epic or
   * Grand Battle film's opening and ending frames (Mark, 17 Dec 2026: "at the start of epic / gb mode video, show the
   * expansion cover bottom right. It fades as the initial text rolls in. At the end it shows in that position again as
   * the game credits roll in, and stays there"). Under the titles it is left undarkened (titleClear) and goes as they
   * give way to the battle; at the end it is on the last position under the result and the credits.
   */
  void paintBoxCorner(Graphics2D gr) {
    BufferedImage box = g.scenario.official ? GmtBoxes.cover(g.scenario.box()) : Art.get("ccnnet_logo.png");
    if (box == null) return;
    // clear of the module and version in the corner (watermark), centred over it in the strip above it (Mark, 17 Dec
    // 2026: "centre the game box image clear of the software version")
    int pad = (int) Math.round(16 * u), gap = (int) Math.round(6 * u);
    Font wf = new Font(Font.SANS_SERIF, Font.PLAIN, (int) Math.round(h / 77.0)); FontMetrics wm = gr.getFontMetrics(wf);
    int wmTop = h - Math.max(3, wm.getDescent() + 4) - wm.getAscent(), wmW = wm.stringWidth(watermark()), wmR = w - (int) Math.round(12 * h / 1080.0);
    int top = stripY + gap, bot = wmTop - gap;
    int bh0 = bot - top, bw0 = (int) Math.round(bh0 * box.getWidth() / (double) box.getHeight());
    int maxW = (int) Math.round(w * 0.22); if (bw0 > maxW) { bw0 = maxW; bh0 = (int) Math.round(bw0 * box.getHeight() / (double) box.getWidth()); }
    if (bh0 <= 0) return;
    int x = Math.min(w - pad - bw0, wmR - wmW / 2 - bw0 / 2), y = top + (bot - top - bh0) / 2;
    Graphics2D t = (Graphics2D) gr.create(); t.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    if (g.scenario.official) { t.setColor(new Color(0, 0, 0, 130)); t.fillRect(x + (int) Math.round(5 * u), y + (int) Math.round(7 * u), bw0, bh0); }
    t.drawImage(stepDown(box, bw0, bh0), x, y, null); t.dispose();
    boxRect = new Rectangle(x, y, bw0, bh0);
  }
  /** Where each army's hand icon stands in the top bar (frame coordinates), as last painted. */
  final Map<Side, Rectangle> handIcons = new EnumMap<>(Side.class);
  /** Epic and Grand Battle boards: the card in play at the right of the strip. Returns the width it takes. */
  int paintStripCard(Graphics2D gr) {
    List<Card> cs = cardsNow(); int sh = h - stripY, pad = (int) Math.round(10 * u);
    stripSlots.clear();
    List<BufferedImage> cards = new ArrayList<>(); List<Card> of = new ArrayList<>();
    for (Card c : cs) { BufferedImage im = CardFaces.image(c); if (im != null) { cards.add(im); of.add(c); } }
    if (cards.isEmpty()) return 0;
    // the turn's cards side by side (Epic: the hand's card and the Courier Rack's; Mark, 17 Dec 2026, Epic Medellín film:
    // "show the card played ("taken") from the Courier rack, as well as the card played from hand"), no taller than the
    // strip's old height so the log keeps its width; in the order they stood across the battlefield, and a card still on
    // the battlefield leaves its place empty until it has flown there (Mark, 17 Dec 2026: "cards must look as though moved
    // to the corner, not displayed twice")
    int ch = Math.min(sh - 2 * pad, (int) Math.round(220 * u)), total = pad;
    int[] cws = new int[cards.size()];
    for (int i = 0; i < cards.size(); i++) { BufferedImage c = cards.get(i); cws[i] = (int) Math.round(ch * c.getWidth() / (double) c.getHeight()); total += cws[i] + pad; }
    gr.setColor(DARK); gr.fillRect(w - total, stripY, total, sh);
    int x = w - total + pad, y = stripY + (sh - ch) / 2;
    for (int i = 0; i < cards.size(); i++) {
      stripSlots.put(of.get(i), new Rectangle(x, y, cws[i], ch));
      if (!p.board.plays.onBoard(of.get(i))) drawCard(gr, cards.get(i), x, y, cws[i], ch);
      x += cws[i] + pad;
    }
    return total;
  }
  /** Where each of the turn's cards stands in the strip (frame coordinates), as last painted. */
  final Map<Card, Rectangle> stripSlots = new EnumMap<>(Card.class);
  /** The Command cards on the table now: the card played and, Epic, the Courier Rack card with it (or taken first), in
   *  the order they stood across the battlefield. */
  List<Card> cardsNow() {
    List<Card> cs = new ArrayList<>(g.inPlay()); if (cs.isEmpty() && g.played() != null) cs.add(g.played());
    if (g.rackTakenFirst() != null && !cs.contains(g.rackTakenFirst())) cs.add(g.rackTakenFirst());
    cs.sort(Comparator.comparingDouble(c -> p.board.plays.cornerX(g, c)));
    return cs;
  }
  /** The cards flying from the battlefield to their places in the strip (the board drew them landed; see CardPlays.flights). */
  void paintCardFlights(Graphics2D gr) {
    double ox = canvas != null ? canvas.x : bx, oy = canvas != null ? canvas.y : by;
    for (Object[] f : p.board.plays.flights()) {
      CardPlays.Play cp = (CardPlays.Play) f[0]; java.awt.geom.Rectangle2D land = (java.awt.geom.Rectangle2D) f[1];
      Rectangle slot = stripSlots.get(cp.card); if (slot == null) continue;
      java.awt.geom.Point2D c = p.board.toScreen(land.getCenterX(), land.getCenterY());
      double k = p.board.scaleAt(new java.awt.geom.Point2D.Double(land.getCenterX(), land.getCenterY()));
      java.awt.geom.Rectangle2D from = new java.awt.geom.Rectangle2D.Double(ox + c.getX() - land.getWidth() * k / 2, oy + c.getY() - land.getHeight() * k / 2, land.getWidth() * k, land.getHeight() * k);
      CardPlays.drawFlight(gr, cp.shown, from, CardPlays.fitted(cp.shown, slot), (double) f[2], cp.shown != cp.im ? null : p.board.sideColor(cp.side));
    }
  }

  /** The Courier Rack before this step and after it (taken at each step's first frame). */
  List<Card> rackBefore = new ArrayList<>(), rackSeen = new ArrayList<>();
  /** The rack as shown while a card is played out of it, and the play it is shown for. */
  List<Card> rackShown = new ArrayList<>(); Object rackFor;
  /** Where the card taken from the rack stood in it, as last painted (frame coordinates). */
  final Map<Card, Rectangle> rackSlots = new EnumMap<>(Card.class);
  static final int RACK_SLIDE_MS = 500, RACK_STAY_MS = 300;
  /**
   * The Courier Rack, while a card is played out of it (Mark, 17 Dec 2026, Epic film: "when the card is played from the
   * Courier rack, the rack appears from the bottom right (shift in horizontal) and the card plays from there, using the
   * space occupied by the 2 played cards and the right of the text. It is withdrawn once the card is played from it"):
   * it slides in from the right over the strip's cards and the right of the log, the card flies out of its slot onto the
   * battlefield, and the rack slides away.
   */
  void paintRack(Graphics2D gr) {
    rackSlots.clear();
    CardPlays.Play rp = p.board.plays.rackPlay(); if (rp == null) return;
    long el = CardPlays.now() - rp.t0, inAt = -CardPlays.RACK_IN_MS, outAt = CardPlays.FLY_MS + RACK_STAY_MS;
    double show = el < inAt + RACK_SLIDE_MS ? CardPlays.ease((el - inAt) / (double) RACK_SLIDE_MS) : el < outAt ? 1 : 1 - CardPlays.ease((el - outAt) / (double) RACK_SLIDE_MS);
    if (show <= 0) return;
    if (rackFor != rp) { rackFor = rp; rackShown = new ArrayList<>(rackBefore); if (!rackShown.contains(rp.card)) rackShown.add(0, rp.card); }
    int sh = h - stripY, pad = (int) Math.round(12 * u), base = (int) Math.round(30 * u), gap = (int) Math.round(10 * u), slots = Math.max(5, rackShown.size());
    BufferedImage back = CardFaces.back(); double ratio = back != null ? back.getWidth() / (double) back.getHeight() : 0.68;
    int ch = sh - 2 * pad - base, cw = (int) Math.round(ch * ratio);
    int rw = 2 * pad + slots * cw + (slots - 1) * gap;
    if (rw > w * 0.75) { cw = (int) ((w * 0.75 - 2 * pad - (slots - 1) * gap) / slots); ch = (int) Math.round(cw / ratio); rw = 2 * pad + slots * cw + (slots - 1) * gap; }
    int rx = (int) Math.round(w - rw * show), ry = stripY;
    Graphics2D t = (Graphics2D) gr.create();
    t.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    t.setColor(new Color(0, 0, 0, 120)); t.fillRect(rx - (int) Math.round(8 * u), ry, (int) Math.round(8 * u), sh);   // its shadow on the log
    t.setPaint(new GradientPaint(rx, ry, new Color(0x24365e), rx, ry + sh, new Color(0x16213d))); t.fillRect(rx, ry, rw, sh);
    t.setColor(GOLD); t.setStroke(new BasicStroke((float) (2 * u))); t.drawLine(rx, ry, rx, ry + sh);
    t.setColor(new Color(0x0f1830)); t.fillRect(rx, ry + sh - base, rw, base);
    String name = I18n.t("ui.panel.rack"); Font nf = serif(Font.ITALIC | Font.BOLD, 24); t.setFont(nf); FontMetrics fm = t.getFontMetrics();
    t.setColor(GOLD); t.drawString(name, rx + (rw - fm.stringWidth(name)) / 2, ry + sh - base + (base + fm.getAscent() - fm.getDescent()) / 2);
    int y = ry + pad, taken = rackShown.indexOf(rp.card);   // (the deck has two of some cards: the first one is taken)
    for (int k = 0; k < slots; k++) {
      Rectangle r = new Rectangle(rx + pad + k * (cw + gap), y, cw, ch);
      Card c = k < rackShown.size() ? rackShown.get(k) : null;
      if (k == taken) rackSlots.put(c, r);
      if (c == null || k == taken && el >= 0) { t.setColor(new Color(0, 0, 0, 80)); t.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10); continue; }   // the taken card on its way out, or out
      BufferedImage im = CardFaces.image(c); if (im != null) drawCard(t, im, r.x, r.y, r.width, r.height);
    }
    t.dispose();
  }
  /** The Command cards on their way onto the battlefield (CardPlays.filmIn): out of their army's hand icon, or out of the
   *  Courier Rack's slot. */
  void paintArrivals(Graphics2D gr) {
    double ox = canvas != null ? canvas.x : bx, oy = canvas != null ? canvas.y : by;
    for (Object[] f : p.board.plays.arriving) {
      CardPlays.Play cp = (CardPlays.Play) f[0]; java.awt.geom.Rectangle2D land = (java.awt.geom.Rectangle2D) f[1]; double t = (double) f[2];
      if (t < 0) continue;   // still in the rack, drawn there
      Rectangle src = cp.rack ? rackSlots.get(cp.card) : handIcons.get(cp.side);
      if (src == null && cp.rack) src = new Rectangle(w - (int) Math.round(120 * u), stripY + (int) Math.round(20 * u), (int) Math.round(100 * u), (int) Math.round(150 * u));
      if (src == null) continue;
      java.awt.geom.Point2D c = p.board.toScreen(land.getCenterX(), land.getCenterY());
      double k = p.board.scaleAt(new java.awt.geom.Point2D.Double(land.getCenterX(), land.getCenterY()));
      java.awt.geom.Rectangle2D to = new java.awt.geom.Rectangle2D.Double(ox + c.getX() - land.getWidth() * k / 2, oy + c.getY() - land.getHeight() * k / 2, land.getWidth() * k, land.getHeight() * k);
      CardPlays.drawFlight(gr, cp.shown, src, to, t, cp.shown != cp.im ? null : p.board.sideColor(cp.side));
    }
  }

  /** The battle's name without filler ("Battle of", a leading "The"). */
  static String shortName(String n) { return n.replaceFirst("^(?i)the\\s+", "").replaceFirst("^(?i)battle of\\s+", "").trim(); }
  static Font fitFont(Graphics2D gr, Font f, String t, int width, int min) { return FilmText.fitFont(gr, f, t, width, min); }
  static String ellipsize(String t, FontMetrics fm, int width) { return FilmText.ellipsize(t, fm, width); }
  /** Pieces sharing a line, each a fair share of the width (a piece shorter than its share keeps all of it). */
  static String fairShare(String[] parts, String sep, FontMetrics fm, int width) { return FilmText.fairShare(parts, sep, fm, width); }

  // ---------------------------------------------------------------- the log strip

  /** The step's log lines, wrapped (core "Wrap, never truncate"); a step longer than the strip scrolls up through it
   *  while it is held (waits 2 s, then a line every 1.6 s), and its hold lasts until the last line has been read. */
  long logFrom; boolean scrolling;
  Font logFont() { return serif(Font.PLAIN, 27); }
  /**
   * The strip as a running battle log, CCA's (core film standards): each step's lines come in at the foot, fading in as
   * they rise, and the earlier ones move up, paler, so a line stays on screen for several steps. One column across the
   * strip's whole width, its sentences run on in paragraphs (see {@link #captionLines}): Mark, 2 Dec 2026, "the two column
   * summary thing was a misunderstanding. It is too confusing to read. just use the width to have longer lines of texts".
   * A step longer than the strip is read from its top, then moves up a line at a time at reading pace; the lines glide up
   * rather than jump ("scroll gracefully").
   */
  void paintLog(Graphics2D gr, List<String> caption, int pw) {
    if (caption != scrolled) {   // a new step: its lines join the log
      scrolled = caption; scrollFrom = Clock.now();
      if (!caption.isEmpty()) { if (!logLines.isEmpty()) logLines.add(null); newFrom = logLines.size(); logLines.addAll(caption); }
      else newFrom = logLines.size();
      while (logLines.size() > 60) { logLines.remove(0); newFrom--; }
      newFrom = Math.max(0, newFrom);
    }
    int cy = stripY, cap = h - stripY;
    Font plain = logFont(); FontMetrics fm = gr.getFontMetrics(plain); int lh = fm.getHeight(), gapH = lh / 3;
    int px = (int) Math.round(30 * u);
    int colW = pw - 2 * px;
    List<Object[]> rows = new ArrayList<>(); int newRow = -1;   // {text, new}; null text: the gap between two steps
    for (int i = 0; i < logLines.size(); i++) {
      String l = logLines.get(i);
      if (l == null) { rows.add(new Object[] { null, false }); continue; }
      if (i == newFrom) newRow = rows.size();
      for (String wl : wrap(l, fm, colW)) rows.add(new Object[] { wl, i >= newFrom });
    }
    if (newRow < 0) newRow = rows.size();
    double[] top = new double[rows.size() + 1]; double yy = 0;
    for (int r = 0; r < rows.size(); r++) { top[r] = yy; yy += rows.get(r)[0] == null ? gapH : lh; }
    top[rows.size()] = yy;
    double room = cap - 22 * u, end = Math.max(0, yy - room), target;
    overflow = yy - top[newRow] > room;
    if (!overflow) target = end;   // the new lines fit: the log's foot at the strip's foot
    else target = Math.min(end, top[newRow] + Math.max(0, Clock.now() - scrollFrom - SCROLL_WAIT_MS) * lh / (double) SCROLL_LINE_MS);
    long now = Clock.now(); double dt = logAt == 0 ? 1e9 : now - logAt; logAt = now;
    logPos = target + (logPos - target) * Math.exp(-Math.max(0, dt) / LOG_GLIDE_MS);
    if (Math.abs(logPos - target) < 0.5) logPos = target;
    scrolling = target < end - 0.5 || logPos != target || Clock.now() - scrollFrom < LOG_FADE_MS;
    Shape clip = gr.getClip();
    double y0 = cy + 10 * u + fm.getAscent() - logPos;
    gr.setFont(plain);
    gr.clipRect(0, cy + 4, pw, cap - 8);
    for (int r = 0; r < rows.size(); r++) {
      Object[] row = rows.get(r); if (row[0] == null) continue;
      double y = y0 + top[r]; if (y < cy - lh || y > cy + cap + lh) continue;
      Color c = INK;
      if (!(Boolean) row[1]) c = new Color(c.getRed(), c.getGreen(), c.getBlue(), 120);
      else { double fa = Math.min(1, Math.max(0, (Clock.now() - scrollFrom) / (double) LOG_FADE_MS)); c = new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(255 * (0.15 + 0.85 * fa))); }
      gr.setColor(c); gr.drawString((String) row[0], px, (float) y);
    }
    gr.setClip(clip);
    // the strip's top edge fades, so a line passes out of view rather than being cut
    gr.setPaint(new GradientPaint(0, cy, PARCH, 0, cy + (int) (22 * u), new Color(PARCH.getRGB() & 0xffffff, true)));
    gr.fillRect(0, cy, pw, (int) (22 * u));
  }
  /** The running log's lines (null: the gap between two steps), where this step's lines start, and its glide. */
  private final List<String> logLines = new ArrayList<>(); private int newFrom; private double logPos; private long logAt;
  private List<String> scrolled; private long scrollFrom; boolean overflow;
  /** A long step waits this long before it moves up, then a line every SCROLL_LINE_MS; the glide's and the fade's times. */
  static final int SCROLL_WAIT_MS = 2000, SCROLL_LINE_MS = 1600;
  static final double LOG_GLIDE_MS = 380, LOG_FADE_MS = 600;
  /** The log's lines a film leaves out: those that speak to the player at the table ("Confirm the orders, or change
   *  them", Mark's MD15 film, 1 Dec 2026) and an order taken back (core: a film shows the action end to end, not its
   *  corrections). */
  static final Set<String> NOT_FILMED = new HashSet<>(Arrays.asList("log.preOrdered", "log.fsSkip3", "log.lateUnordered", "log.override", "log.monitor"));
  /** A turn's heading as the log writes it ("— French turn 2 —"). */
  static final java.util.regex.Pattern TURN_HEAD = java.util.regex.Pattern.compile("^\u2014 .* \u2014$");
  /** The log lines that start a new paragraph of the strip: a turn, a card played, orders given, an attack, the cards
   *  drawn, the end of the battle. What follows one (the dice, hits, retreats, battle back, moves) runs on after it. */
  static final Set<String> NEW_PARAGRAPH = new HashSet<>(Arrays.asList("log.turn", "log.plays", "log.epicPlaysIn", "log.epicPlaysCic", "log.epicPlaysAsIn", "log.epicPlaysAsCic", "log.playsFirstStrike", "log.orders",
      "log.meleeAttack", "log.meleeAttackCA", "log.bonusAttack", "log.bonusAttackCA", "log.firesAt", "log.firesAtAll", "log.firesAtLeader",
      "log.turnDrawCards", "log.turnDrawTactician"));
  /**
   * The step's lines as the film shows them, in paragraphs: two or more sentences share a line unless they start a
   * different group of actions (Mark, 2 Dec 2026: "two or more sentences can share the same line where it's not a
   * completely different group of actions"). A turn's heading stands on its own.
   * @param sentences set to how many sentences the step has (its reading time)
   */
  static List<String> captionLines(Game g, int lines0, int[] sentences) {
    List<String> out = new ArrayList<>(); List<String> log = g.log(); List<ccue.engine.Msg> msgs = g.logMsgs();
    boolean keyed = msgs.size() == log.size(), alone = false; int n = 0;
    for (int k = Math.min(lines0, log.size()); k < log.size(); k++) {
      String key = keyed ? msgs.get(k).key : null;
      String line = log.get(k).trim();
      if ("log.override".equals(key)) { Object w = msgs.get(k).args.length > 2 ? msgs.get(k).args[2] : null; line = correction(g, msgs.get(k)); key = w instanceof ccue.engine.Msg && "ov.rollAt".equals(((ccue.engine.Msg) w).key) ? "log.meleeAttack" : "log.loses"; if (line == null) continue; }   // a correction told as the play it stands for
      else if (key != null && NOT_FILMED.contains(key)) continue;
      else if (keyed) { String pl = prose(g, msgs.get(k)); if (pl != null) line = pl; }
      if (line.isEmpty()) continue;
      n++;
      boolean head = "log.turn".equals(key);
      if (out.isEmpty() || alone || head || !keyed || NEW_PARAGRAPH.contains(key) || END_KEYS.contains(key)) out.add(line);
      else out.set(out.size() - 1, out.get(out.size() - 1) + " " + line);
      alone = head;
    }
    if (sentences != null) sentences[0] = n;
    return out;
  }
  static final Set<String> END_KEYS = ccnue.results.BattleReport.END;
  /** The film's plainer telling of a roll or a blocked retreat (Mark, 2 Dec 2026: "The general text and some popups -
   *  like blocked retreats - is full of dice analysis - can it be more general prose ?"): who did what and what came of
   *  it, without the dice count, modifiers, faces or the retreat sum (the dice themselves are on the battlefield). Null:
   *  the line as the log has it. Off with -Dprose=0. */
  static String prose(Game g, ccue.engine.Msg m) { return STYLE.plainProse ? prose(g, m, true) : null; }
  /** A line in plain words, with no dice: always for a callout, which never lists the dice (core standard "A film popup
   *  says the outcome and its theme, never the dice"; Mark, 3 Dec 2026: "CCN leader survive/hit panel still reports the
   *  dice roll eg (inf, inf)"); null: the log's own line has none. */
  static String prose(Game g, ccue.engine.Msg m, boolean any) {
    Object[] a = m.args;
    try {
      switch (m.key) {
        case "log.firesAt": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.fires", a[0], a[1], outcome(a[6], a[7])));
        case "log.firesAtAll": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.fires", a[0], a[1], I18n.t("ui.film.p.allHit")));
        case "log.meleeRoll": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.melee", a[0], outcome(a[4], a[5])));
        case "log.meleeRollAll": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.melee", a[0], I18n.t("ui.film.p.allHit")));
        case "log.battlesBack": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.back", a[0], outcome(a[3], a[4])));
        case "log.strikesFirst": case "log.squareFirst": case "log.squareFirstBounce": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.first", a[0], outcome(a[3], a[4])));
        case "log.cannotRetreatWhy": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.noRoom", a[0], a[5]));
        case "log.cannotRetreatHexes": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.noRoom", a[0], a[3]));
        case "log.leaderHit": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.leaderHit", a[0]));
        case "log.leaderSurvives": return I18n.r(g, ccue.engine.Msg.of("ui.film.p.leaderSafe", a[0]));
        default: return null;
      }
    } catch (RuntimeException e) { return null; }   // an older log's line, as it was written
  }
  static String outcome(Object h, Object f) {
    int hits = h instanceof Integer ? (Integer) h : 0, flags = f instanceof Integer ? (Integer) f : 0;
    if (hits == 0 && flags == 0) return I18n.t("ui.film.p.miss");
    if (flags == 0) return I18n.t("ui.film.p.hits", hits);
    if (hits == 0) return I18n.t("ui.film.p.flags", flags);
    return I18n.t("ui.film.p.and", I18n.t("ui.film.p.hits", hits), I18n.t("ui.film.p.flags", flags));
  }
  /** A correction made with the rules off, as the play it stands for (never "OVERRIDE" or "Manual"): dice rolled at a
   *  unit as that unit attacked, blocks taken off as blocks lost; anything else left out. */
  static String correction(Game g, ccue.engine.Msg m) {
    if (m.args.length < 3 || !(m.args[2] instanceof ccue.engine.Msg)) return null;
    ccue.engine.Msg w = (ccue.engine.Msg) m.args[2];
    try {
      if ("ov.rollAt".equals(w.key) && w.args.length >= 5) {
        Piece tp = StoryReader.piece(g, w.args[2]); int tid = tp == null ? -1 : tp.id;
        for (int i = g.rolls.size() - 1; i >= 0; i--) {
          Combat.Roll r = g.rolls.get(i);
          if (r.targetId == tid && r.title != null && "roll.manualAttack".equals(r.title.key)) {
            // the reply to the attack rolled by hand just before it is the target battling back
            Piece ap = StoryReader.piece(g, r.title.args[0]); boolean back = false;
            for (int j = i - 1; j >= 0 && j >= i - 3 && ap != null; j--) { Combat.Roll q = g.rolls.get(j); if (q.title != null && "roll.manualAttack".equals(q.title.key) && q.targetId == ap.id) { back = true; break; } }
            String head = back ? I18n.r(g, ccue.engine.Msg.of("roll.battlesBack", r.title.args[0])) : I18n.r(g, ccue.engine.Msg.of("roll.attacks", r.title.args[0], r.title.args[1]));
            return head + ": " + I18n.r(g, ccue.engine.Msg.of("roll.manualResult", w.args[3], w.args[4])) + ".";
          }
        }
        return null;
      }
      if ("ov.blocks".equals(w.key) && w.args.length >= 3 && w.args[1] instanceof Integer && w.args[2] instanceof Integer) {
        int to = (Integer) w.args[1], was = (Integer) w.args[2];
        return to < was ? I18n.r(g, ccue.engine.Msg.of("log.loses", w.args[0], was - to)) : null;
      }
    } catch (RuntimeException e) { return null; }
    return null;
  }
  static List<String> wrap(String text, FontMetrics fm, int width) { return FilmText.wrap(text, fm, width); }
  /** How long a step's result is held to be read: a moment for the eye, more for each line and roll, never long. */
  static double hold(Action a, int newLines, int newRolls, double played) {
    if (newLines == 0 && newRolls == 0) return 0.15;
    double t = 0.7 + 0.45 * newLines + (newRolls > 0 ? 0.6 : 0);
    if (a.type == Action.Type.PLAY_CARD) t += 1.2;   // the card is read
    return Math.max(0.3, Math.min(5.0, t - Math.min(played, 1.5)));
  }

  // ---------------------------------------------------------------- the frames to ffmpeg

  static BufferedImage copy(BufferedImage im) { return FilmText.copy(im); }
  /** The module and version, faint, right-aligned in the bottom right corner (core "A film carries its module and version"). */
  static void watermark(BufferedImage im, double alpha) {
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    int fs = (int) Math.round(im.getHeight() / 77.0); g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, fs));
    FontMetrics fm = g.getFontMetrics(); String t = watermark();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, alpha))));
    g.setColor(new Color(120, 116, 108));
    g.drawString(t, im.getWidth() - fm.stringWidth(t) - (int) Math.round(12 * im.getHeight() / 1080.0), im.getHeight() - Math.max(3, fm.getDescent() + 4));
    g.dispose();
  }

  // ---------------------------------------------------------------- the titles and the end

  /** Who held each side ("TOP" and "BOTTOM"), from -Dplayers. */
  static final Map<Side, String> PLAYERS = new EnumMap<>(Side.class);
  static void readPlayers(String spec) {
    if (spec == null) return;
    for (String kv : spec.split("\\|")) { int i = kv.indexOf('='); if (i <= 0) continue;
      try { String n = kv.substring(i + 1).trim(); if (!n.isEmpty()) PLAYERS.put(Side.valueOf(kv.substring(0, i).trim()), n); } catch (IllegalArgumentException e) { } }
  }
  /** "First to 6 Victory Banners wins", or each army's own target when they differ. */
  static String victoryLine(Game g) {
    int a = g.bannersNeeded(Side.TOP), b = g.bannersNeeded(Side.BOTTOM);
    if (a == b) return a > 0 ? I18n.t("ui.film.target", a) : null;
    return I18n.t("ui.film.targetPair", I18n.t("ui.film.targetSide", I18n.side(g, Side.TOP), a), I18n.t("ui.film.targetSide", I18n.side(g, Side.BOTTOM), b));
  }
  /** The scenario's collection line: a GMT box by its title, else the collection, any trailing designer taken off. */
  static String collectionLine(Scenario sc) {
    if (sc.official) return GmtBoxes.title(sc.box());
    // a Community scenario says where it comes from (Mark, 2 Dec 2026: "\"community\" need to be explicit commandsandcolors.net")
    if (sc.collection == null || sc.collection.trim().isEmpty() || sc.collection.trim().equalsIgnoreCase("Community")) return "commandsandcolors.net";
    String c = sc.collection == null ? "" : sc.collection.trim();
    if (!sc.designer.isEmpty() && c.endsWith(sc.designer)) c = c.substring(0, c.length() - sc.designer.length()).replaceAll("[,\\s\u2013-]+$", "");
    return c;
  }
  static String designer(Scenario sc) { return sc.designer.isEmpty() ? GAME_DESIGNER : sc.designer; }

  /** Lines of a card (core ccue.film.FilmCards): {style, text[, LATE]}; T title, D date, B body, V gold body, S small
   *  italic, H heading, R result, G gap. */
  static final String LATE = ccue.film.FilmCards.LATE;
  /** The title card (core "Battle film title card"). */
  static List<String[]> openingLines(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    l.add(new String[] { "T", sc.name.isEmpty() ? sc.code : sc.name });
    if (!sc.date.isEmpty()) l.add(new String[] { "D", sc.date });   // the battle's date under its name (Mark, 2 Dec 2026)
    l.add(new String[] { "B", I18n.t("ui.film.armies", I18n.side(g, Side.TOP), I18n.side(g, Side.BOTTOM)) });
    if (Integer.getInteger("match", 0) > 0) l.add(new String[] { "R", I18n.t("ui.film.matchLine") });   // a match: one film of both games
    String target = victoryLine(g); if (target != null) l.add(new String[] { "V", target });
    l.add(new String[] { "B", I18n.t("ui.film.scenarioBy", GAME_PROSE, designer(sc)) });
    String coll = collectionLine(sc); if (!coll.isEmpty()) l.add(new String[] { "S", coll });
    long played = Long.getLong("played", 0L);
    int seated = g.board.isEpic() ? g.tablePlayers() : 0;
    String date = played > 0 ? new java.text.SimpleDateFormat("d MMMM yyyy", Locale.UK).format(new Date(played)) : null;
    // when and who played: a third field "late", faded in over the last seconds of the title (Mark, 2 Dec 2026)
    if (date != null) l.add(new String[] { "B", seated > 2 ? I18n.t("ui.film.playedPlayers", date, seated) : I18n.t("ui.film.played", date), LATE });
    else if (seated > 2) l.add(new String[] { "S", I18n.t("ui.film.playersOnly", seated), LATE });
    // who played (Ilerda's "Jim v Mark B"): the top army's player first; two-player games only
    if (seated <= 2 && PLAYERS.containsKey(Side.TOP) && PLAYERS.containsKey(Side.BOTTOM)) l.add(new String[] { "B", I18n.t("ui.film.playersVs", PLAYERS.get(Side.TOP), PLAYERS.get(Side.BOTTOM)), LATE });
    return l;
  }
  /** A match's game heading (core "A match is one film"): "Game 1", who led which army, when it was played. */
  static List<String[]> headingLines(Game g) {
    List<String[]> l = new ArrayList<>();
    l.add(new String[] { "T", I18n.t("ui.film.gameN", Math.max(1, Integer.getInteger("match", 1))) });
    String top = I18n.side(g, Side.TOP), bot = I18n.side(g, Side.BOTTOM);
    if (PLAYERS.containsKey(Side.TOP) && PLAYERS.containsKey(Side.BOTTOM))
      l.add(new String[] { "B", I18n.t("ui.film.playersVs", I18n.t("ui.film.playerArmy", PLAYERS.get(Side.TOP), top), I18n.t("ui.film.playerArmy", PLAYERS.get(Side.BOTTOM), bot)) });
    else l.add(new String[] { "B", I18n.t("ui.film.armies", top, bot) });
    long played = Long.getLong("played", 0L);
    if (played > 0) l.add(new String[] { "B", I18n.t("ui.film.played", new java.text.SimpleDateFormat("d MMMM yyyy", Locale.UK).format(new Date(played))) });
    return l;
  }
  /** The first game of a match, as -Dmatch.first gives it: TOP army, player, banners, BOTTOM army, player, banners. */
  static String[] matchFirst() { String[] f = System.getProperty("match.first", "").split("\t", -1); return f.length == 6 ? f : null; }
  /** The match summary after the return game's result: each game's result and the match's. */
  static List<String[]> matchLines(Game g) {
    List<String[]> l = new ArrayList<>();
    l.add(new String[] { "T", I18n.t("ui.film.matchHead") });
    Map<String, Integer> total = new LinkedHashMap<>();
    String[] g1 = matchFirst();
    if (g1 != null) {
      l.add(new String[] { "B", I18n.t("ui.film.matchGame", 1, I18n.t("ui.film.matchSide", g1[1], g1[0], g1[2]), I18n.t("ui.film.matchSide", g1[4], g1[3], g1[5])) });
      try { total.merge(g1[1], Integer.parseInt(g1[2]), Integer::sum); total.merge(g1[4], Integer.parseInt(g1[5]), Integer::sum); } catch (NumberFormatException e) { }
    }
    String p1 = PLAYERS.getOrDefault(Side.TOP, I18n.side(g, Side.TOP)), p2 = PLAYERS.getOrDefault(Side.BOTTOM, I18n.side(g, Side.BOTTOM));
    l.add(new String[] { "B", I18n.t("ui.film.matchGame", 2, I18n.t("ui.film.matchSide", p1, I18n.side(g, Side.TOP), g.banners(Side.TOP)), I18n.t("ui.film.matchSide", p2, I18n.side(g, Side.BOTTOM), g.banners(Side.BOTTOM))) });
    total.merge(p1, g.banners(Side.TOP), Integer::sum); total.merge(p2, g.banners(Side.BOTTOM), Integer::sum);
    List<Map.Entry<String, Integer>> t = new ArrayList<>(total.entrySet()); t.sort((x, y) -> y.getValue() - x.getValue());
    if (t.size() == 2) { l.add(new String[] { "G", "" }); l.add(new String[] { "R", t.get(0).getValue().equals(t.get(1).getValue()) ? I18n.t("ui.film.matchLevel", t.get(0).getValue())
        : I18n.t("ui.film.matchWon", t.get(0).getKey(), t.get(0).getValue(), t.get(1).getValue()) }); }
    return l;
  }
  /** The result and the battle in figures (core "The battle in figures"). */
  static List<String[]> resultLines(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    ccnue.results.MatchScore.Figures f = ccnue.results.GameFigures.of(g);
    l.add(new String[] { "T", sc.name.isEmpty() ? sc.code : sc.name });
    if (!sc.date.isEmpty()) l.add(new String[] { "D", sc.date });
    String top = I18n.side(g, Side.TOP), bot = I18n.side(g, Side.BOTTOM);
    String result;
    if (f.winner >= 0) { Side wsd = f.winner == 0 ? Side.TOP : Side.BOTTOM; result = I18n.t("ui.film.won", I18n.side(g, wsd), g.banners(wsd), g.banners(wsd.other())); }
    else if (g.phase() == Game.Phase.OVER) result = I18n.t("ui.film.draw", f.banners[0], f.banners[1]);
    else result = I18n.t("ui.film.unfinished", top, f.banners[0], bot, f.banners[1]);
    l.add(new String[] { "R", result });
    l.add(new String[] { "G", "" });
    l.addAll(FilmFigures.lines(g));   // the battle in figures, in the core order (CCA's)
    l.addAll(FilmFigures.rules(g));   // how the special rules played out (core "The special rules, as they played out")
    return l;
  }
  /** The credits: the players, the game, the software. */
  static List<String[]> creditLines(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    String[] g1 = Integer.getInteger("match", 0) == 2 ? matchFirst() : null;
    if (!PLAYERS.isEmpty()) {
      l.add(new String[] { "H", I18n.t("ui.film.players") });
      for (Side s : SIDES) if (PLAYERS.containsKey(s)) {   // in a match, the army each led in each game
        String pl = PLAYERS.get(s), was = g1 == null ? null : pl.equals(g1[1]) ? g1[0] : pl.equals(g1[4]) ? g1[3] : null;
        l.add(new String[] { "B", was != null ? I18n.t("ui.film.matchPlayer", pl, was, I18n.side(g, s)) : I18n.side(g, s) + ": " + pl });
      }
      l.add(new String[] { "G", "" });
    }
    l.add(new String[] { "H", I18n.t("ui.film.creditsGame") });
    l.add(new String[] { "B", I18n.t("ui.film.gameBy", GAME, GAME_DESIGNER, PUBLISHER) });
    l.add(new String[] { "B", I18n.t("ui.film.scenarioCredit", sc.name.isEmpty() ? sc.code : sc.name, designer(sc)) });
    l.add(new String[] { "G", "" });
    l.add(new String[] { "H", I18n.t("ui.film.creditsSoftware") });
    l.add(new String[] { "B", I18n.t("ui.film.softwareUe") });
    l.add(new String[] { "S", I18n.t("ui.film.softwareTools") });
    return l;
  }
  // ---------------------------------------------------------------- making it

  /** ffmpeg is installed (checked once per session). */
  public static boolean available() { return FFMPEG.available(); }
  /** The ffmpeg the player pointed to (kept for every later session); false if it cannot be run. */
  public static boolean use(File f) { return FFMPEG.use(f); }
  /** ffmpeg on this computer, or null. */
  public static String ffmpeg() { return FFMPEG.path(); }
  /** Art read from the module file. */
  static void useModule(File vmod) throws IOException {
    java.util.zip.ZipFile z = new java.util.zip.ZipFile(vmod);
    Art.setLoader(n -> { try { java.util.zip.ZipEntry e = z.getEntry("art/" + n); if (e == null) e = z.getEntry("images/" + n); if (e == null) e = z.getEntry("sounds/" + n); return e == null ? null : z.getInputStream(e); } catch (IOException ex) { return null; } });
  }
  /** The film's effects (Make video's Animation and sound): -Dmoves, -Dcloseup, -Darrows, -Dshots, -Dmeleedust, -Dmovedust, -Dsound = 1|0. */
  public static final String[] EFFECTS = { "moves", "closeup", "cufigures", "panel", "arrows", "shots", "meleedust", "movedust", "sound" };
  static boolean effect(String k) { return !"0".equals(System.getProperty(k)); }
  /** -Dccnue.opts=NAME=1,NAME=0,...: the player's own display options; the action animated and heard as Make video chose. */
  static void useOptions(String spec) {
    if (spec != null) for (String kv : spec.split(",")) {
      String[] q = kv.split("="); if (q.length != 2) continue;
      try { ViewOptions.setQuiet(ViewOptions.Opt.valueOf(q[0].trim()), "1".equals(q[1].trim())); } catch (IllegalArgumentException e) { }
    }
    // the animation and sound, as Make video's choices (Mark, 2 Dec 2026: "animation and sound options to cover the
    // available animations ... like CCA"); each on unless turned off
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
    ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, effect("moves"));
    ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, effect("closeup"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, effect("sound"));
    // the close-up in figures, or keeping the pieces the film shows (Mark, 2 Dec 2026: "Closeup keeping blocks should be
    // a selectable option")
    ViewOptions.setQuiet(ViewOptions.Opt.CLOSEUP_FIGURES, effect("cufigures"));
    BoardCanvas.filmAttackArrows = effect("arrows"); BoardCanvas.moveDust = effect("movedust");
    CombatAnim.shotsOn = effect("shots"); CombatAnim.meleeDustOn = effect("meleedust");
    // the fights: the zoom on the map (the close-up), or each told whole in a combat panel beside it (core FilmStyle.Combat;
    // Mark, 3 Dec 2026: "a style option for the popups that the video uses where the combat is fully contained"); off
    // unless Make video asks for it (-Dpanel=1, or -Dfilm.combat=panel)
    if ("1".equals(System.getProperty("panel"))) STYLE.combat = ccue.film.FilmStyle.Combat.PANEL;
    BoardCanvas.filmPanel = STYLE.combat == ccue.film.FilmStyle.Combat.PANEL;
    if (BoardCanvas.filmPanel) ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
    BoardCanvas.filmRoller = PLAYERS::get;
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.SOUND_KEY_ONLY, ViewOptions.Opt.DICE_PREVIEW, ViewOptions.Opt.ORDER_HINTS, ViewOptions.Opt.CHOICE_BUBBLE, ViewOptions.Opt.SOLO_SHOW_HANDS }) ViewOptions.setQuiet(o, false);
    if (System.getProperty("figures") != null) ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, "1".equals(System.getProperty("figures")));
    // the film's own look, chosen in Make video in the terms of setting up a game (Mark, 1 Dec 2026: "use the same terms
    // that we use to set up a game"), never the player's screen: the pieces (GMT blocks, Figures, Legacy v4, Legacy v5)
    // and the view, always Vassal's battlefield (no GMT view in films: Mark, 18 Dec 2026), flat unless the tilted 3D view is asked for
    String pc = System.getProperty("pieces"); if (pc != null && Arrays.asList(ViewOptions.PIECES).contains(pc)) ViewOptions.setPieces(pc);
    String view = System.getProperty("view");
    if (view != null) ViewOptions.setQuiet(ViewOptions.Opt.TILT, !"GMT".equals(view) && "1".equals(System.getProperty("tilt")));
  }

  /** The film's input, written by the module: "CCNFILM 1", the scenario's text in Base64, then one step a line. */
  public static void writeInput(File to, Scenario sc, List<String> steps) throws IOException {
    StringBuilder b = new StringBuilder("CCNFILM 1\n").append(Base64.getEncoder().encodeToString(sc.source.getBytes(StandardCharsets.UTF_8))).append('\n');
    for (String s : steps) b.append(s.replace("\n", " ")).append('\n');
    Files.write(to.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
  }

  public static void main(String[] a) {
    try { run(a); }
    catch (Throwable t) {
      Throwable c = t; while ((c instanceof java.lang.reflect.InvocationTargetException || c.getClass() == RuntimeException.class) && c.getCause() != null) c = c.getCause();
      String at = ""; for (StackTraceElement e : c.getStackTrace()) if (e.getClassName().startsWith("ccnue.") || e.getClassName().startsWith("ccue.")) { at = " at " + e.getClassName().replaceAll(".*\\.", "") + "." + e.getMethodName() + ":" + e.getLineNumber(); break; }
      System.out.println("ERROR " + c + at); t.printStackTrace(System.out); System.exit(1);
    }
  }

  static boolean keepWork;
  static void run(String[] a) throws Exception {
    useOptions(System.getProperty("ccnue.opts"));
    if (System.getProperty("ccnue.vmod") != null) useModule(new File(System.getProperty("ccnue.vmod")));
    else Standalone.setArt(System.getProperty("ccnue.art", "art"));
    readPlayers(System.getProperty("players"));
    List<String> in = Files.readAllLines(Paths.get(a[0]), StandardCharsets.UTF_8);
    if (in.size() < 2 || !in.get(0).startsWith("CCNFILM")) { System.out.println("ERROR not a CCN UE film input: " + a[0]); System.exit(2); }
    Scenario sc = Scenario.parse(new String(Base64.getDecoder().decode(in.get(1).trim()), StandardCharsets.UTF_8));
    List<String> hist = new ArrayList<>(); for (String s : in.subList(2, in.size())) if (!s.trim().isEmpty()) hist.add(s);
    String ff = ffmpeg();
    if (ff == null) { System.out.println("ERROR ffmpeg is not installed"); System.exit(1); }
    File base = new File(a[1]);
    int w = Integer.getInteger("w", 2560) & ~1, h = Integer.getInteger("h", 1440) & ~1;

    StoryReader story = new StoryReader(sc, hist);   // read once, before filming: headlines, highlights, interludes
    List<Object[]> heard = new ArrayList<>(); Sounds.heardInFilm = heard;
    Clock.startFilm(FILM_T0); ccue.ui.CloseUpCamera.clock = Clock::now;
    CardPlays.clock = 0;
    Game g = new Game(sc, new Random(0));
    final GameFilm[] f = new GameFilm[1];
    SwingUtilities.invokeAndWait(() -> f[0] = new GameFilm(g, w, h));
    // the running order is core's (ccue.film.FilmRun, the same for every module); this game supplies its board, its
    // steps and its lines (Host)
    ccue.film.FilmRun run = new ccue.film.FilmRun(new Host(f[0], sc, hist, story, heard), STYLE, ff);
    run.titleS = TITLE_S; run.titleFadeS = TITLE_FADE_S; run.titleLateS = TITLE_LATE_S; run.titleTextAt = TITLE_TEXT_AT; run.resultS = RESULT_S;
    run.taleWordsS = TALE_WORDS_S; run.segueMinMs = SEGUE_MIN_MS; run.segueMaxMs = SEGUE_MAX_MS; run.master = MASTER;
    double length;
    try { length = run.run(base); }
    catch (ccue.film.FilmRun.Failed e) { keepWork = true; System.out.println("ERROR " + e.getMessage()); System.exit(1); return; }
    Sounds.heardInFilm = null;
    System.out.println("SOUNDS " + heard.size());
    if (Boolean.getBoolean("film.debug")) synchronized (heard) { for (Object[] e : heard) System.out.println("HEARD " + (((Long) e[0]) - FILM_T0) + " " + e[1] + " " + e[2] + (e.length > 3 ? " len=" + e[3] : "")); }
    System.out.println("VIDEO " + new File(base.getPath() + ".mp4").getAbsolutePath() + " " + Math.round(length) + " s");
    System.exit(0);
  }

  /** What this game gives core's film run: its board as filmed, the film clock, what a step is, its lines and sounds. */
  static final class Host implements ccue.film.FilmRun.Host {
    final GameFilm f; final Game g; final Scenario sc; final List<String> hist; final StoryReader story; final List<Object[]> heard;
    Map<Integer, Board.Hex> was = new HashMap<>();
    Host(GameFilm f, Scenario sc, List<String> hist, StoryReader story, List<Object[]> heard) { this.f = f; this.g = f.g; this.sc = sc; this.hist = hist; this.story = story; this.heard = heard; }
    /** A step of this game as filmed. */
    final class CStep extends ccue.film.FilmRun.Step {
      Action act; int step0, sentences, newRolls, floor; Callout call; List<Callout> after; List<String> hl;
      CStep(int next, List<String> caption) { super(next, caption); }
    }
    @Override public int width() { return f.w; }
    @Override public int height() { return f.h; }
    @Override public double u() { return f.u; }
    @Override public int boardTop() { return f.by; }
    @Override public int stripY() { return f.stripY; }
    @Override public long t0() { return FILM_T0; }
    @Override public long now() { return Clock.now(); }
    @Override public void advance(long ms) { Clock.advance(ms); }
    @Override public boolean tick() { return f.p.board.filmTick(); }
    @Override public boolean pending() { return Clock.pending(); }
    @Override public boolean drawingOn() {
      return f.scrolling || f.p.board.busy() || !f.p.board.clouds.isEmpty() || f.columnFading() || f.calloutShowing() || !f.callQueue.isEmpty() || f.headlineShowing();
    }
    @Override public void held() { f.nextCallout(); }
    @Override public boolean reading() { return f.scrolling || f.calloutShowing() || !f.callQueue.isEmpty(); }
    @Override public BufferedImage frame(List<String> caption, boolean first) { return f.frame(caption, first); }
    @Override public java.awt.Rectangle titleClear() { return f.side ? f.battleRect : f.boxRect; }
    @Override public BufferedImage openingFrame() {   // the strip dark; under the titles the column holds the battle's panel only
      f.endStrip = true; f.noColumn = true; BufferedImage im = f.frame(Collections.emptyList(), true); f.endStrip = false; f.noColumn = false; f.p.board.filmTick(); return im;
    }
    @Override public BufferedImage endFrame() { f.endStrip = true; return f.frame(Collections.emptyList(), false); }
    @Override public void battleBegins() { f.columnFrom = Clock.now(); }
    /** The battlefield tour under its own music, then the battle (CCA's FilmTour; Mark, 27 Nov 2026); the title goes
     *  straight into its first stop. */
    @Override public ccue.film.FilmRun.Tour tour() throws Exception {
      List<FilmTour.Stop> stops = FilmTour.wanted() ? FilmTour.stops(f) : Collections.emptyList();
      if (stops.isEmpty()) return null;
      BufferedImage[][] pics = FilmTour.prepare(f, stops);
      return new ccue.film.FilmRun.Tour() {
        @Override public double seconds() { return FilmTour.seconds(stops); }
        @Override public BufferedImage first() { return pics[1][0]; }
        @Override public void play(Frames out) throws Exception { FilmTour.play(f, stops, pics, out); }
      };
    }
    @Override public int size() { return hist.size(); }
    // the turn being filmed, for the progress window's "Turn 12 of 14" (core FilmRun.Host.turn; Mark, 18 Dec 2026)
    @Override public int turn(int at) { return num(story.turnAt.get(at)); }
    @Override public int turns() { int n = 0; for (String l : story.turnAt.values()) n = Math.max(n, num(l)); return n; }
    int num(String l) { try { return l == null ? 0 : Integer.parseInt(l.trim()); } catch (NumberFormatException e) { return 0; } }
    /** The scenario set out: the steps before the first that plays a card, orders, moves or attacks, applied unseen. */
    @Override public int opening() {
      int applied = 0;
      while (applied < hist.size() && Action.decode(hist.get(applied)).type != Action.Type.PLAY_CARD && Action.decode(hist.get(applied)).type != Action.Type.ORDER
          && Action.decode(hist.get(applied)).type != Action.Type.MOVE && Action.decode(hist.get(applied)).type != Action.Type.ATTACK) g.applyRecorded(Action.decode(hist.get(applied++)));
      return applied;
    }
    /** The whole game, or its highlights (whole turns, each from its card). */
    @Override public List<int[]> stretches() {
      return "highlights".equals(System.getProperty("mode")) ? story.stretches("overview".equals(System.getProperty("level"))) : Collections.singletonList(new int[] { 0, hist.size() });
    }
    @Override public ccue.film.FilmRun.Interlude skip(int at, int to) {
      was = new HashMap<>(); for (Piece pc : g.pieces()) if (!pc.gone && pc.hex != null) was.put(pc.id, pc.hex);
      int applied = at;
      while (applied < to) {
        int st = applied; Action act = Action.decode(hist.get(applied++));
        try { g.applyRecorded(act); } catch (RuntimeException e) { if (repeatsRecent(hist, st)) continue; throw e; }
      }
      List<List<String>> told = story.interlude(at, to, g);
      return new ccue.film.FilmRun.Interlude(told.get(0), told.get(1));
    }
    /** CCA's segue (Mark, 25 Nov 2026: "skip long periods of minimal action"): the board jumps to the position after it,
     *  each unit that moved meanwhile draws an arrow in its army's colour from where it stood, a red cross marks where
     *  each unit fell, the headline over the battlefield says which turns were left out and the score now. */
    @Override public void beginInterlude(ccue.film.FilmRun.Interlude told, long ms) {
      BoardCanvas b = f.p.board;
      b.filmJump(); f.callout = null; f.callQueue.clear();
      f.frame(told.tale, true);   // the new position, with no slide
      long t0 = Clock.now() + 400, end = Clock.now() + ms - 500; int k = 0;
      List<Piece> moved = new ArrayList<>();
      for (Piece pc : g.pieces()) { Board.Hex h0 = was.get(pc.id); if (h0 != null && !pc.gone && pc.hex != null && !h0.equals(pc.hex)) moved.add(pc); }
      // one thick arrow per army and section where two or more units went that way (the original video thread: "thick
      // per-section advance and retire arrows"), a thin one for a unit on its own
      Map<String, List<Piece>> bySection = new LinkedHashMap<>();
      for (Piece pc : moved) {
        Board.Hex h0 = was.get(pc.id); java.util.EnumSet<Board.Section> sec = g.board.screenSections(h0);
        bySection.computeIfAbsent(pc.side + "/" + (sec.isEmpty() ? "" : sec.iterator().next()), x -> new ArrayList<>()).add(pc);
      }
      long step = bySection.isEmpty() ? 0 : Math.min(400, 1600 / bySection.size());
      for (List<Piece> grp : bySection.values()) {
        double fx = 0, fy = 0, tx = 0, ty = 0;
        for (Piece pc : grp) { java.awt.geom.Point2D a = b.centre(was.get(pc.id)), z = b.centre(pc.hex); fx += a.getX(); fy += a.getY(); tx += z.getX(); ty += z.getY(); }
        int n = grp.size();
        if (n == 1) { Piece pc = grp.get(0); b.filmArrows.add(new Object[] { b.centre(was.get(pc.id)), b.centre(pc.hex), t0 + step * k++, end, BoardCanvas.nationColour(pc.nation) }); continue; }
        b.filmArrows.add(new Object[] { new java.awt.geom.Point2D.Double(fx / n, fy / n), new java.awt.geom.Point2D.Double(tx / n, ty / n), t0 + step * k++, end,
            BoardCanvas.nationColour(grp.get(0).nation), Math.min(3.0, 1.6 + 0.2 * n) });
      }
      long cross = t0 + step * k + 300;
      if (Boolean.getBoolean("film.debug")) System.out.println("SEGUE moved " + moved.size() + " was " + was.size() + " arrows " + b.filmArrows.size() + " at " + Clock.now());
      for (Piece pc : g.pieces()) { Board.Hex h0 = was.get(pc.id); if (h0 != null && (pc.gone || pc.hex == null)) b.filmCrosses.add(new Object[] { b.centre(h0), cross, end }); }
      f.showHeadline(told.head, ms);
    }
    /** Moves played as waves: highlights films (Overview and Extended). */
    boolean waves() { return "highlights".equals(System.getProperty("mode")); }
    @Override public void endInterlude() { f.p.board.filmArrows.clear(); f.p.board.filmCrosses.clear(); }
    @Override public ccue.film.FilmRun.Step play(int at) {
      int applied = at, step0 = applied, lines0 = g.log().size(), rolls0 = g.rolls.size();
      Action act = Action.decode(hist.get(applied++));
      try { g.applyRecorded(act); }
      catch (RuntimeException e) { if (repeatsRecent(hist, step0)) return null; throw e; }   // an action sent twice is dropped, as the table dropped it
      // the units ordered one after another: one step, one hold (as CCA's films)
      while ((act.type == Action.Type.ORDER || act.type == Action.Type.UNORDER) && applied < hist.size()) {
        Action nx = Action.decode(hist.get(applied)); if (nx.type != Action.Type.ORDER && nx.type != Action.Type.UNORDER) break;
        g.applyRecorded(nx); applied++;
      }
      // highlights: a run of moves is one wave (Mark, 17 Dec 2026: "the overview needs to be more aggressive in
      // summarising the longer movement sequences"): the moves walk out together, the order they were made in kept in
      // the strip, one hold; never past an attack, a card or anything else (the film never cuts into a fight)
      int wave = 1;
      if (act.type == Action.Type.MOVE && waves()) {
        while (applied < hist.size() && wave < WAVE_MAX) {
          Action nx = Action.decode(hist.get(applied)); if (nx.type != Action.Type.MOVE) break;
          try { g.applyRecorded(nx); } catch (RuntimeException e) { if (!repeatsRecent(hist, applied)) throw e; }
          applied++; wave++;
        }
      }
      f.p.board.filmBurst = applied - step0;
      int[] sentences = new int[1];
      // a correction made with the rules off (OVERRIDE) is the end result of the step before it, never a step of its
      // own, and the film never shows the rules off (Mark, 2 Dec 2026: "It should have consolidated that correction
      // (between turn end and a play of command card) into the previous turn's combat phase. and not shown the rules off
      // mode"; core "Classic-log films": end results, not corrections). Its log lines are left out; a turn's heading that
      // came before it moves after it, so the correction closes the turn before.
      boolean folded = false;
      while (applied < hist.size() && Action.decode(hist.get(applied)).type == Action.Type.OVERRIDE) {
        try { g.applyRecorded(Action.decode(hist.get(applied))); } catch (RuntimeException e) { if (!repeatsRecent(hist, applied)) throw e; }
        applied++; folded = true;
      }
      List<String> caption = captionLines(g, lines0, sentences);
      if (folded) { List<String> heads = new ArrayList<>(); for (Iterator<String> it = caption.iterator(); it.hasNext(); ) { String c = it.next(); if (TURN_HEAD.matcher(c).matches()) { heads.add(c); it.remove(); } } caption.addAll(heads); }
      CStep s = new CStep(applied, caption);
      s.act = act; s.step0 = step0; s.sentences = wave > 1 ? Math.min(sentences[0], 2) : sentences[0]; s.newRolls = g.rolls.size() - rolls0;
      List<List<Callout>> calls = calloutsIn(g, lines0, rolls0);
      s.call = calls.get(0).isEmpty() ? null : calls.get(0).get(0); s.after = calls.get(1);
      s.floor = g.turnRollStart > rolls0 && s.newRolls > 0 ? rolls0 : -1;   // dice thrown before the turn ended in this step
      return s;
    }
    @Override public void begin(ccue.film.FilmRun.Step st) {
      CStep s = (CStep) st;
      if (Boolean.getBoolean("film.debug")) { List<Callout> all = new ArrayList<>(); if (s.call != null) all.add(s.call); all.addAll(s.after);
        for (Callout c : all) System.out.println("CALL " + s.step0 + " at " + String.format(Locale.ROOT, "%.1f", (Clock.now() - FILM_T0) / 1000.0) + " " + c.title + " | " + c.line); }
      f.p.board.filmRollFloor = s.floor; f.logFrom = Clock.now(); f.callQueue.clear(); if (s.call != null) f.startCallout(s.call);
    }
    /** The step's headline, once its dice and moves have played out (never "falls" before the roll that decides it); a
     *  callout saying the same leaves the headline its score alone; the callouts that tell what the dice did come up with
     *  it, one after another. */
    @Override public void settle(ccue.film.FilmRun.Step st) {
      CStep s = (CStep) st;
      List<String> hl = null; for (int k = s.step0; k < s.next; k++) if (story.headlines.containsKey(k)) hl = story.headlines.get(k);
      boolean lost = false; for (Callout c : s.after) lost |= "ui.film.call.leaderLost".equals(c.key);
      if (hl != null && lost) hl = hl.size() > 1 ? hl.subList(1, hl.size()) : null;
      s.hl = hl;
      if (hl != null) f.showHeadline(hl, HEAD_MS);
      if (!s.after.isEmpty()) { f.callout = null; f.callQueue.addAll(s.after); f.nextCallout(); }
    }
    @Override public double hold(ccue.film.FilmRun.Step st, double played) {
      CStep s = (CStep) st;
      return hold(s.act, s.sentences, s.newRolls, played) + (s.call != null || !s.after.isEmpty() ? CALL_EXTRA_MS / 1000.0 : 0) + (s.hl != null ? 1.2 : 0);
    }
    static double hold(Action a, int newLines, int newRolls, double played) { return GameFilm.hold(a, newLines, newRolls, played); }
    @Override public List<String[]> openingLines() { return GameFilm.openingLines(g); }
    @Override public List<String[]> resultLines() { return GameFilm.resultLines(g); }
    @Override public List<String[]> creditLines() { return GameFilm.creditLines(g); }
    @Override public List<String[]> headingLines() { return GameFilm.headingLines(g); }
    @Override public List<String[]> matchLines() { return GameFilm.matchLines(g); }
    /** The scenario's music for the opening, another for the tour and interludes, the closing chord at the end. */
    @Override public String music(String kind, String not) {
      String m;
      switch (kind) {
        case "intro": m = GameFilm.music(sc); break;
        case "interlude": m = interludeMusic(sc, not == null ? null : not.substring(ART_SOUND.length())); break;
        case "end": m = "0".equals(System.getProperty("endsound")) ? null : "film_end.wav"; break;
        default: m = null;
      }
      return m == null ? null : ART_SOUND + m;
    }
    @Override public float musicDb() { return MUSIC_DB; }
    @Override public List<Object[]> heard() { return heard; }
    @Override public float[] decode(String name, int rate) { return GameFilm.decode(name); }
    @Override public void mark(BufferedImage im, double alpha, double scale) { watermark(im, alpha); }
    @Override public String title() { return sc.name.isEmpty() ? sc.code : sc.name + (sc.date.isEmpty() ? "" : " - " + sc.date); }
  }
  /** The music under an interlude or the tour: another piece that suits the armies than {@code not} where there is one
   *  (none when the film has no music). */
  static String interludeMusic(Scenario sc, String not) {
    String m = System.getProperty("music", "auto").trim().toLowerCase(Locale.ROOT);
    if (m.equals("none") || m.equals("0") || m.equals("off")) return null;
    List<String> c = new ArrayList<>(); for (String x : musicFor(sc)) c.add("film_intro_" + x + ".wav");
    if (c.size() > 1) c.remove(not);
    return c.get(new Random().nextInt(c.size()));
  }
  /** Words read a second in an interlude's story; its shortest and longest time on screen. */
  /** The most moves one wave of a highlights film walks out together. */
  static final int WAVE_MAX = 12;
  static final double TALE_WORDS_S = 3.2; static final long SEGUE_MIN_MS = 5000, SEGUE_MAX_MS = 11000;
  /** Whether the step at {@code i} repeats one of the three before it (an action the table sent twice). */
  static boolean repeatsRecent(List<String> hist, int i) {
    for (int k = i - 1; k >= Math.max(0, i - 3); k--) if (hist.get(k).equals(hist.get(i))) return true;
    return false;
  }

  // ---------------------------------------------------------------- the sound track

  /** The film's level overall (CCA's). */
  static final float MASTER = 0.5f;
  /** A sound as mono samples at {@link #RATE} (null: none or unreadable). */
  static float[] decode(String name) {
    byte[] data;
    if (name.startsWith(ART_SOUND)) { try (InputStream in = Art.stream(name.substring(1))) { data = in == null ? null : in.readAllBytes(); } catch (IOException e) { data = null; } }
    else data = Sounds.data(name);
    return data == null ? null : ccue.film.SoundMix.decode(data, RATE);
  }
}
