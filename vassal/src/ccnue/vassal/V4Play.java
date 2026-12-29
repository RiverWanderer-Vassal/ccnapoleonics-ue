// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Action;
import ccnue.engine.Types.Nation;
import ccue.results.GameLog;
import java.awt.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import VASSAL.build.module.PlayerRoster;
import VASSAL.command.Command;
import VASSAL.counters.*;

/**
 * A CCN UE game played again in the classic v4.2.11 module, through that module's own controls, so that Vassal itself
 * writes a genuine v4 log of it (Mark, 1 Dec 2026: "go through the module's procedures to set up the decks"; the forged
 * export left the set-up screen up and put the cards in the wrong places).
 *
 * Runs in a Vassal Player of its own (a separate Java process with its own Vassal home, so the player's own Vassal
 * settings are never touched):
 * <pre>java -Xss64m -Duser.home=&lt;temp&gt; -cp "&lt;Vassal lib&gt;/*:&lt;UE .vmod&gt;" ccnue.vassal.V4Play &lt;UE .vlog&gt; &lt;v4.2.11 .vmod&gt; &lt;out .vlog&gt;</pre>
 * It loads the scenario's own set-up, takes both seats under the players' names, chooses the deck on v4's set-up screen,
 * draws each opening hand with the hand window's own button, and then for each UE action does what a v4 player does: plays
 * the card from the hand (the opponent discards it), orders units, moves them, drags the Attacker and Target counters,
 * rolls with the toolbar's dice buttons, takes hits with each unit's Take Hit, retreats, and ends the turn with the hand
 * window's End Turn button. Vassal's random numbers are steered so that v4 deals the same cards and rolls the same dice as
 * the UE game did. After each turn the v4 board, hands and banners are checked against the UE game; any difference is
 * reported.
 */
public class V4Play {
  // ---------- v4.2.11's places and names ----------
  static final String MAIN = "Main Map";
  /** The board's hex grid (v4.2.11's; Epic v4 has its own) and its size in hexes. */
  ccue.vlog.OffsetGrid grid = ccnue.legacy.V5Export.GRID;
  int cols = 13, rows = 9;
  /** Where the Attacker and Target counters wait between attacks. */
  int markerX = 1175, attackerY = 517, targetY = 480;
  /** The decks' names. */
  String cmdDeck = "Draw Deck", tacDeck = "Tactic Draw Deck", tacDiscard = "Tactic Discard Pile";
  static final String[] DECK_ITEM = { "Base Game (70 Command Cards)", "G, M & T Decks (75 Command Cards & Tactician Deck)", "G, M & T Decks (90 Command Cards & Tactician Deck)" };
  /** v4's die faces by nextInt(6): ART, CAV, XSW (sabre), FLG, INF, INF. */
  static int face(Types.Face f) {
    switch (f) { case ARTILLERY: return 0; case CAVALRY: return 1; case SABRE: return 2; case FLAG: return 3; default: return 4; }
  }

  final Path ueLog, v4mod, out;
  final List<String> problems = new ArrayList<>(), steps = new ArrayList<>();
  final PrintStream say;
  GameLog log; Scenario sc; Game g;
  final Map<Side, String> v4side = new EnumMap<>(Side.class), playerId = new EnumMap<>(Side.class), playerName = new EnumMap<>(Side.class);
  /** UE piece id to v4 counter id, and what the v4 board shows of it (kept as the driver changes it). */
  final Map<Integer, String> v4 = new HashMap<>();
  final Map<Integer, Hex> shownHex = new HashMap<>();
  final Map<Integer, Integer> shownBlocks = new HashMap<>();
  final Set<Integer> shownGone = new HashSet<>(), shownOrdered = new HashSet<>();
  int step = -1;
  final Set<Integer> garrisonMissed = new HashSet<>();
  /** The Victory Banners each side gained in this step: an exiting unit goes to the banner track only if its side scored. */
  final Map<Side, Integer> exitBanners = new EnumMap<>(Side.class);

  V4Play(Path ueLog, Path v4mod, Path out, PrintStream say) { this.ueLog = ueLog; this.v4mod = v4mod; this.out = out; this.say = say; }

  public static void main(String[] a) throws Exception {
    if (a.length < 3) { System.out.println("usage: V4Play <UE .vlog> <CCN v4.2.11 .vmod> <out .vlog>"); System.exit(64); }
    int code = 1;
    try {
      V4Play p = new V4Play(Paths.get(a[0]), Paths.get(a[1]), Paths.get(a[2]), System.out);
      p.run();
      System.out.println("V4PLAY " + (p.problems.isEmpty() ? "OK" : "PROBLEMS " + p.problems.size()) + " " + a[2]);
      for (String s : p.problems) System.out.println("PROBLEM " + s);
      code = p.problems.isEmpty() ? 0 : 2;
    } catch (Throwable t) { System.out.println("V4PLAY FAILED " + t); t.printStackTrace(System.out); }
    System.out.flush();
    Runtime.getRuntime().halt(code);   // Vassal's own threads would keep the process alive
  }

  void problem(String s) { String m = (step >= 0 ? "step " + step + ": " : "") + s; problems.add(m); say.println("PROBLEM " + m); }
  void note(String s) { steps.add(s); say.println(s); }

  // ====================================================================================================================
  void run() throws Exception {
    readUe();
    startVassal();
    noClocks();
    loadSetup();
    seats();
    nameTags();
    chooseDeck();
    beginLog();
    openingHands();
    openingTacticians();
    if (Boolean.getBoolean("v4play.dump")) dump();
    replay();
    finishLog();
  }

  void readUe() throws IOException {
    log = GameLog.read(ueLog, "CCN6S", "CCN6A");
    if (log == null) throw new IOException(ueLog + ": no CCN UE game in it");
    sc = Scenario.parse(ReportGame.scenarioText(ueLog, log.scenarioRef));   // the game's own copy first: a 12 Days battle's is encrypted
    g = new Game(sc, new Random(0));
    g.applyRecorded(Action.decode(log.history.get(0)));
    v4sides();
    // the players: the UE log's seats (PLAYER <id> <name> <side>)
    String text = GameLog.decode(ueLog);
    for (String part : text.split("\u001b")) {
      String c = part.startsWith("LOG\t") ? part.substring(4) : part;
      if (!c.startsWith("PLAYER\t")) continue;
      String[] f = c.split("\t"); if (f.length < 4) continue;
      String side = f[3].replaceAll("\\\\+$", "");
      for (Side s : Side.values()) if (side.equalsIgnoreCase(v4side.get(s)) || side.equalsIgnoreCase(g.sideName(s))) { playerName.put(s, f[2]); }
    }
    // a player's own log holds only its own PLAYER line: the opponent comes from the seats (CCN6P) or the log's name,
    // CCN<code>-<top>Vs<bottom>-<key> (Mark, 5 Dec 2026: v4's leader icons showed "French player" or nothing)
    String[] both = ReportGame.logPlayers(ueLog, g);
    for (String known : new ArrayList<>(playerName.values())) both = ReportGame.spelled(both, known);
    if (both != null) for (int k = 0; k < 2; k++) if (both[k] != null && !both[k].trim().isEmpty()) playerName.putIfAbsent(k == 0 ? Side.TOP : Side.BOTTOM, both[k].trim());
    for (Side s : Side.values()) {
      playerName.putIfAbsent(s, v4side.get(s) + " player");
      playerId.put(s, "ue-" + v4side.get(s).toLowerCase(Locale.ROOT));
    }
    note("UE game " + sc.code + ", " + log.history.size() + " actions; " + v4side.get(Side.BOTTOM) + ": " + playerName.get(Side.BOTTOM) + ", " + v4side.get(Side.TOP) + ": " + playerName.get(Side.TOP));
  }

  /** Each UE side's v4 side: the side with French units is v4's "French", the other "Allies". */
  void v4sides() {
    for (Side s : Side.values()) {
      boolean french = false;
      for (Piece p : g.pieces()) if (p.side == s && p.nation == Nation.FRENCH) french = true;
      v4side.put(s, french ? "French" : "Allies");
    }
    if (v4side.get(Side.TOP).equals(v4side.get(Side.BOTTOM))) v4side.put(Side.TOP, "Allies");
  }

  /** Hosting a v4 room (live bridge): the UE player's own side, the only seat this player takes; null when replaying a log. */
  Side hostSide;
  /** Hosting: the deck to choose on v4's set-up screen ("BASE", "GMT75", "GMT90"); null: the UE game's. */
  String deckWanted;

  /** Hosting a v4 room: the scenario's set-up and its sides, read from UE's own copy of the scenario (no UE log). */
  void hostScenario(String code, String v4sideWanted, String name) {
    sc = Scenario.parse(ccnue.results.CcnResults.scenarioText(code));
    g = new Game(sc, new Random());
    v4sides();
    // started with the deck chosen, so the hand sizes (Tactician cards with the GMT deck) are the scenario's
    String deck = deckWanted == null ? null : "GMT75".equals(deckWanted) ? "DECK:GMT75" : "GMT90".equals(deckWanted) ? "DECK:GMT90" : null;
    g.start(deck == null ? Collections.emptySet() : Collections.singleton(deck));
    hostSide = v4sideWanted.equals(v4side.get(Side.TOP)) ? Side.TOP : Side.BOTTOM;
    for (Side s : Side.values()) { playerName.put(s, s == hostSide ? name : v4side.get(s) + " player"); playerId.put(s, s == hostSide ? secret : "ue-" + v4side.get(s).toLowerCase(Locale.ROOT)); }
  }

  /** Hosting or joining a live room: this side sits down as a player of that module does (EpicPlay: its C-i-C's seat
   *  and set-up); v4.2.11 needs nothing more than the seat. */
  void hostSeat() throws Exception {}
  /** The player for a v4 module: Epic v4's own (EpicPlay) or v4.2.11's. */
  static V4Play forModule(Path ueLog, Path v4mod, Path out, PrintStream say) {
    boolean epic = false;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(v4mod.toFile())) {
      java.util.zip.ZipEntry e = z.getEntry("moduledata");
      if (e != null) epic = ccnue.legacy.V5Export.Target.of(new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)) == ccnue.legacy.V5Export.Target.EPIC_V4;
    } catch (IOException ignored) { }
    return epic ? new EpicPlay(ueLog, v4mod, out, say) : new V4Play(ueLog, v4mod, out, say);
  }

  /** Hosting: the UE player's opening hand, drawn with v4's own buttons and v4's own shuffle (the room's game is the
   *  truth; the v4 player draws their own hand on joining, as v4 players do). */
  void hostOpeningHand() throws Exception {
    Side s = hostSide;
    if (handHeld(s)) { note("the hand of " + v4side.get(s) + " is already drawn in the room's game: no cards drawn"); return; }   // (a game under way: never a second hand)
    as(s); showHand(s);
    int n = g.hand(s).size(), t = g.tacticianHand(s).size();
    if (n == 0 && g.dealDeferredNow()) { n = g.dealSize(s); if (g.gmtDeck()) t = sc.tactician.getOrDefault(s, 0); }   // (Mother Russia first: UE deals after the roll, v4 players draw on sitting down)
    if (t == 0 && !g.gmtDeck()) { Deck td = deck(tacDeck); if (td != null && td.getPieceCount() > 0) t = sc.tactician.getOrDefault(s, 0); }   // (joining: the room's game was set up with the Tactician deck)
    if (n > 0) press(handMap(s), "Draw Command Card x" + n);
    if (t > 0) press(handMap(s), "Draw Tactician Card x" + t);
    waitQuiet(1000);
    note("drew the opening hand of " + v4side.get(s) + ": " + n + " Command cards" + (t > 0 ? ", " + t + " Tactician cards" : ""));
  }

  // ====================================================================================================================
  // Vassal

  GameModule gm;
  /** Vassal's random numbers, steered: dice faces queued before a roll, and card draws planned when the draw begins (from
   *  the deck as it then is: v4 may first gather or reshuffle cards). */
  final class SteerRandom extends Random {
    final Deque<Integer> queue = new ArrayDeque<>();
    final Deque<Object[]> draws = new ArrayDeque<>();   // {deck name, wanted card names}
    final Map<Deck, Object[]> side = new LinkedHashMap<>(); final Map<Deck, Integer> sideSize = new HashMap<>();
    int calls, free, planSize = -1;
    @SuppressWarnings("unchecked")
    /** Draw streams: a deck's next cards in the order a button deals them, whatever shuffles come between (deck name to
     *  {wanted card names, the deck's size when the stream began}). */
    final Map<String, Object[]> streams = new LinkedHashMap<>();
    /** A one-off choice by the module's own Random(n) (Epic v4's random card for a square): the number for this bound, or -1. */
    volatile java.util.function.IntUnaryOperator pick;
    @Override public int nextInt(int bound) {
      calls++;
      if (queue.isEmpty()) for (Map.Entry<String, Object[]> e : streams.entrySet()) {
        Deck de = deck(e.getKey()); if (de == null || de.getPieceCount() != bound) continue;
        List<String> w = (List<String>) e.getValue()[0]; int drawn = (Integer) e.getValue()[1] - bound;
        if (drawn < 0) { drawn = streamDrawn(de, w); e.getValue()[1] = bound + drawn; }   // the deck grew: a reshuffle
        if (drawn >= w.size() || streamHeld(e.getValue(), drawn, bound)) continue;
        plan(de, w.subList(drawn, w.size()));
        if (DEBUG) say.println("  . streamed " + e.getKey() + " " + w.subList(drawn, w.size()) + " at " + bound);
        break;
      }
      if (queue.isEmpty()) for (Iterator<Map.Entry<Deck, Object[]>> it = side.entrySet().iterator(); it.hasNext(); ) {
        Map.Entry<Deck, Object[]> e = it.next(); Deck de = e.getKey();
        if (de.getPieceCount() < sideSize.get(de)) { it.remove(); sideSize.remove(de); continue; }   // drawn
      }
      if (queue.isEmpty() && !draws.isEmpty()) {
        // every Global Key Command aimed at a deck that always shuffles shuffles it, whether it then draws or not: the
        // wanted card is put on top at each shuffle, and counted as drawn once the deck has lost cards since
        Object[] d = draws.peek(); Deck deck = deck((String) d[0]);
        if (deck == null || deck.getPieceCount() != bound) {
          // a button that draws from two decks shuffles the other one between its draws from the first (v4's Scout and
          // its turn-end draws: Command cards and a Tactician card): that deck's draw is planned on the side
          for (Object[] e : draws) {
            Deck de = deck((String) e[0]);
            if (de != null && de != deck && de.getPieceCount() == bound) { draws.remove(e); side.put(de, e); sideSize.put(de, bound); break; }
          }
        }
        if (deck != null && deck.getPieceCount() == bound) {
          if (planSize >= 0 && bound < planSize) { draws.poll(); planSize = -1; d = draws.peek(); deck = d == null ? null : deck((String) d[0]); }
          if (deck != null && deck.getPieceCount() == bound) { plan(deck, (List<String>) d[1]); planSize = bound; if (DEBUG) say.println("  . planned " + d[0] + " " + d[1] + " at " + bound); }
        }
      }
      if (queue.isEmpty()) for (Map.Entry<Deck, Object[]> e : side.entrySet()) if (e.getKey().getPieceCount() == bound) { plan(e.getKey(), (List<String>) e.getValue()[1]); break; }
      if (queue.isEmpty() && pick != null) { int r = pick.applyAsInt(bound); if (r >= 0) { pick = null; return r; } }
      Integer q = queue.poll();
      if (q == null) { free++; if (DEBUG && !draws.isEmpty()) say.println("  . free nextInt(" + bound + ") head " + draws.peek()[0] + " planSize " + planSize + " draws " + draws.size()); return super.nextInt(bound); }
      if (q < 0 || q >= bound) throw new IllegalStateException("steered " + q + " out of " + bound);
      return q;
    }
  }
  final SteerRandom rng = new SteerRandom();

  void startVassal() throws Exception {
    // this Player's own settings (its Vassal home is a temporary folder): no welcome wizard, no log prompts
    File prefs = prefsDir(); prefs.mkdirs();
    java.util.Properties gp = new java.util.Properties();
    gp.setProperty("welcomeWizard", "false"); gp.setProperty("RealName", playerName.get(Side.BOTTOM)); gp.setProperty("SecretName", secret);
    gp.setProperty("Locale", "en"); gp.setProperty("badDataAuditTrails", "false");
    try (OutputStream o = new FileOutputStream(new File(prefs, "V_Global"))) { gp.store(o, null); }
    if (HIDDEN) {
      Toolkit.getDefaultToolkit().addAWTEventListener(e -> {   // every window made invisible as it is built, before it can show
        if (e.getID() == java.awt.event.ContainerEvent.COMPONENT_ADDED && e.getSource() instanceof Window && ((java.awt.event.ContainerEvent) e).getChild() instanceof JRootPane) hush((Window) e.getSource());
        if (e.getID() == java.awt.event.WindowEvent.WINDOW_OPENED && e.getSource() instanceof Window) hush((Window) e.getSource());   // any other window, at once
      }, AWTEvent.CONTAINER_EVENT_MASK | AWTEvent.WINDOW_EVENT_MASK);
      java.security.CodeSource cs = VASSAL.tools.AudioSystemClip.class.getProtectionDomain().getCodeSource();
      boolean silent = cs != null && !String.valueOf(cs.getLocation()).contains("Vengine");
      System.out.println("silent sound classes: " + (silent ? "yes" : "NO (" + (cs == null ? "?" : cs.getLocation()) + ")"));
    }
    Thread t = new Thread(() -> {
      try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", v4mod.toString() }); } catch (Throwable e) { e.printStackTrace(System.out); }
    }, "v4-player");
    t.setDaemon(true); t.start();
    for (int i = 0; i < 600 && (GameModule.getGameModule() == null || GameModule.getGameModule().getGameState() == null); i++) Thread.sleep(200);
    gm = GameModule.getGameModule();
    if (gm == null) throw new IOException("Vassal did not open " + v4mod);
    startDialogPump();
    if (HIDDEN) mute();
    waitQuiet(3000);
    Field f = GameModule.class.getDeclaredField("RNG"); f.setAccessible(true); f.set(gm, rng);
    note("Vassal " + VASSAL.Info.getVersion() + " opened " + gm.getGameName() + " " + gm.getGameVersion());
  }

  /**
   * A window of this hidden Vassal, as it is built and before it is first shown (Mark, 2 Dec 2026: "the solution has to
   * be non-intrusive!"): no title bar (so macOS lets it sit off the screen), fully transparent, never focused, a utility
   * window (no taskbar button on Windows), and kept far off the screen. It still counts as shown, so v4's dialogs are
   * answered as before. With apple.awt.UIElement (set by V4Launch) there is no Dock icon or menu bar either.
   */
  static final Set<Window> HUSHED = Collections.newSetFromMap(new WeakHashMap<>());
  static void hush(Window w) {
    if (!HUSHED.add(w)) return;
    if (w.isDisplayable()) {   // already built: as much as can still be done
      w.setFocusableWindowState(false); w.setLocation(-30000, -30000);
      try { w.setOpacity(0f); } catch (Exception | Error e) { }
      return;
    }
    try { if (w instanceof Frame) ((Frame) w).setUndecorated(true); else if (w instanceof Dialog) ((Dialog) w).setUndecorated(true); } catch (Exception e) { }
    try { w.setType(Window.Type.UTILITY); } catch (Exception e) { }
    w.setAutoRequestFocus(false); w.setFocusableWindowState(false);
    try { w.setOpacity(0f); } catch (Exception | Error e) { }   // where the system can (not under every X server)
    w.setLocation(-30000, -30000);
    w.addComponentListener(new java.awt.event.ComponentAdapter() {
      @Override public void componentMoved(java.awt.event.ComponentEvent e) { if (w.getX() > -20000) w.setLocation(-30000, -30000); }
      @Override public void componentShown(java.awt.event.ComponentEvent e) { if (w.getX() > -20000) w.setLocation(-30000, -30000); }
    });
  }
  /**
   * No sounds from the hidden Vassal (Mark heard the first try): its "mute all sounds" setting, set again whenever Vassal
   * might have read it back from its preferences, and every sound clip of the module replaced by a silent one, so a
   * sound that is played without asking that setting is silent too.
   */
  static void mute() {
    try {
      Object go = VASSAL.build.module.GlobalOptions.getInstance();
      if (go != null) for (Method m : go.getClass().getMethods()) if (m.getName().equals("setSoundGlobalMute") && m.getParameterCount() == 1) m.invoke(go, Boolean.TRUE);
    } catch (Exception e) { }
    try {
      GameModule g = GameModule.getGameModule(); if (g == null || g.getDataArchive() == null) return;
      Object da = g.getDataArchive();
      for (Class<?> c = da.getClass(); c != null; c = c.getSuperclass()) {
        Field f; try { f = c.getDeclaredField("soundCache"); } catch (NoSuchFieldException e) { continue; }
        f.setAccessible(true);
        if (!(f.get(da) instanceof SilentClips)) { f.set(da, new SilentClips()); System.out.println("sounds muted: every clip silent"); }
        break;
      }
    } catch (Throwable e) { System.out.println("sound clips not replaced: " + e); }
  }
  /** Vassal's sound cache, answering every name with a clip that plays nothing. */
  static final class SilentClips extends HashMap<String, VASSAL.tools.AudioClip> {
    static final VASSAL.tools.AudioClip SILENT = (VASSAL.tools.AudioClip) java.lang.reflect.Proxy.newProxyInstance(VASSAL.tools.AudioClip.class.getClassLoader(),
      new Class<?>[] { VASSAL.tools.AudioClip.class }, (proxy, m, args) -> m.getReturnType() == boolean.class ? false : null);
    @Override public VASSAL.tools.AudioClip get(Object k) { return SILENT; }
  }

  /** Where Vassal keeps its settings under this process's home (as VASSAL.Info works it out once Vassal has started). */
  static File prefsDir() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), home = System.getProperty("user.home");
    if (os.contains("mac")) return new File(home, "Library/Application Support/VASSAL/prefs");
    if (os.contains("win")) { String ad = System.getenv("APPDATA"); return new File(ad != null ? ad : home, "VASSAL/prefs"); }
    return new File(home, ".VASSAL/prefs");
  }

  /**
   * No game clocks in an exported log (Mark, 28 Dec 2026: "There is no point in displaying time in v4/v5 vlog"): v4's
   * Game Clocks would time the hidden replay itself, a few seconds a turn, and show them to whoever opens the log. Its
   * own setting "Game Clocks ON [Startup Default]" (prefClocksOn, read when the set-up starts) is turned off in this
   * Player's own settings, as a player who doesn't want clocks does, so v4 never shows or starts them.
   */
  void noClocks() throws Exception {
    onEdt(() -> { gm.getPrefs().setValue("prefClocksOn", Boolean.FALSE); return null; });
  }

  /** Iron Will counters spent (flags ignored beyond the free ones, Blücher's No Quarter): v4's Iron Will Store plays
   *  one with its "Play Counter" (Ctrl+P, while the fight's Attacker and Target are down), which takes one from the store,
   *  lays the counter on the fight's hex and reports it in the chat, and the counter is then discarded (Ctrl+D), as v4's
   *  players click it away. The same in Epic v4. */
  void ironWill(Side s, int n) throws Exception {
    if (bridgeSide != null && s != bridgeSide) return;   // the v4 player spends their own
    as(s);
    for (int k = 0; k < n; k++) {
      GamePiece store = (GamePiece) onEdt(() -> {
        for (GamePiece st : pieces(map(MAIN))) if ("Iron Will Store".equals(name(st)) && v4side.get(s).equals(String.valueOf(st.getProperty("Side")))) {
          int left; try { left = Integer.parseInt(String.valueOf(st.getProperty("stockCnt")).trim()); } catch (NumberFormatException e) { left = 1; }
          if (left > 0) return st;
        }
        return null;
      });
      if (store == null) { problem(v4side.get(s) + " spent an Iron Will counter but v4 has none left in its store"); return; }
      Set<String> before = new HashSet<>(); onEdt(() -> { for (GamePiece p : pieces(map(MAIN))) before.add(p.getId()); return null; });
      stroke(store, 80, 130); waitQuiet(300);
      GamePiece played = (GamePiece) onEdt(() -> { GamePiece f = null; for (GamePiece p : pieces(map(MAIN))) if (!before.contains(p.getId()) && name(p).startsWith("Iron Will")) f = p; return f; });
      debug("iron will: store " + store.getProperty("stockCnt") + " -> " + (played == null ? "nothing" : "counter at " + played.getPosition()));
      if (played == null) { problem("v4's Iron Will Store would not play a counter (" + describeKeys(store) + ")"); return; }
      stroke(played, 68, 195); waitQuiet(300);
    }
  }
  void stroke(GamePiece p, int code, int mods) throws Exception { onEdt(() -> { send(p.keyEvent(KeyStroke.getKeyStroke(code, mods))); return null; }); }

  /** The scenario's own set-up, from v4's New Game menu. */
  void loadSetup() throws Exception {
    String name;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(v4mod.toFile())) { name = ccnue.legacy.V5Export.setupName(z, sc.code); }
    if (name == null) throw new IOException("v4 has no set-up for " + sc.code);
    Side seat = hostSide != null ? hostSide : sc.first != null ? sc.first : Side.BOTTOM;
    as(seat);   // the first seat (a host's only seat) is taken through v4's own side wizard
    wizardSide = v4side.get(seat);
    // a new game from v4's own menu of scenarios (File > New Game), as a player starts one: v4 then takes the game as
    // its own version's (opening the .vsav instead leaves it "incompatible", its commands locked)
    VASSAL.build.module.PredefinedSetup ps = null;
    for (VASSAL.build.module.PredefinedSetup x : gm.getAllDescendantComponentsOf(VASSAL.build.module.PredefinedSetup.class)) if (!x.isMenu() && name.equals(x.getFileName())) ps = x;
    if (ps == null) throw new IOException("v4's New Game menu has no " + name);
    final VASSAL.build.module.PredefinedSetup setup = ps;
    SwingUtilities.invokeLater(setup::launch);
    for (int i = 0; i < 600 && !(gm.getGameState().isGameStarted() && wizardDone); i++) Thread.sleep(200);
    if (!gm.getGameState().isGameStarted()) throw new IOException("the set-up " + name + " did not load");
    int last = -1, same = 0;   // the set-up finishes loading
    for (int i = 0; i < 300 && same < 10; i++) { Thread.sleep(300); int n = (Integer) onEdt(() -> pieces(map(MAIN)).size()); same = n == last ? same + 1 : 0; last = n; }
    waitQuiet(1000);
    name = ps.getAttributeValueString(VASSAL.build.module.PredefinedSetup.NAME) + " (" + name + ")";
    note("loaded the set-up " + name);
    if (hostSide == null) onEdt(() -> { honors(); return null; });   // a hosted v4 game keeps v4's own set-up as it is
    matchPieces();
  }

  /** Both seats, under the UE players' names (the first was taken through the wizard). */
  void seats() throws Exception {
    onEdt(() -> {
      PlayerRoster r = gm.getComponentsOf(PlayerRoster.class).get(0);
      for (Side s : Side.values()) {
        boolean has = false; for (PlayerRoster.PlayerInfo pi : r.getPlayers()) if (pi.playerId.equals(playerId.get(s))) has = true;
        if (!has) {   // the second player joins: their seat, and v4 told of the new side (it names the seat on the board)
          as(s); r.add(playerId.get(s), playerName.get(s), v4side.get(s));
          Method f = PlayerRoster.class.getDeclaredMethod("fireSideChange", String.class, String.class); f.setAccessible(true); f.invoke(r, PlayerRoster.OBSERVER, v4side.get(s));
        }
      }
      return null;
    });
  }

  /** Each side's leader icon named for its player, as v4 does when a player takes a seat ("setName" on the
   *  "<side>Controls" piece: the player's Name preference, else their Vassal name). */
  void nameTags() throws Exception {
    for (Side s : Side.values()) {
      as(s);
      onEdt(() -> {
        for (GamePiece p : pieces(map(MAIN))) if ((v4side.get(s) + "Controls").equals(p.getProperty("Type"))) {
          send(p.keyEvent(VASSAL.tools.NamedKeyStroke.of("setName").getKeyStroke()));
          Object n = p.getProperty("name");
          if (!playerName.get(s).equals(n)) problem(v4side.get(s) + "'s leader icon reads \"" + n + "\", not \"" + playerName.get(s) + "\"");
        }
        return null;
      });
    }
    note("leader icons named: " + v4side.get(Side.BOTTOM) + " " + playerName.get(Side.BOTTOM) + ", " + v4side.get(Side.TOP) + " " + playerName.get(Side.TOP));
  }

  Side me;
  /** Acts as that side's player from here on (Vassal's user id, name and side). */
  /** In a live room (the bridge): the only side this player holds; it never acts as the other player. */
  Side bridgeSide;
  /** v4's own idea of whose turn it is (its global property gActiveSide), or null. */
  String v4Active() throws Exception {
    return (String) onEdt(() -> {
      VASSAL.build.module.properties.MutableProperty mp = VASSAL.build.module.properties.MutableProperty.Util.findMutableProperty("gActiveSide", Collections.singletonList(GameModule.getGameModule()));
      Object v = mp == null ? null : mp.getPropertyValue(); return v == null ? null : v.toString();
    });
  }
  void as(Side s) {
    if (s == me) return;
    if (bridgeSide != null && s != bridgeSide) { if (me == bridgeSide) return; s = bridgeSide; }
    me = s;
    GameModule.setUserId(playerId.get(s)); GameModule.setTempUserId(playerId.get(s));
    GameModule.getGameModule().getPrefs().setValue(GameModule.REAL_NAME, playerName.get(s));
  }

  void chooseDeck() throws Exception {
    String deck = deckWanted != null ? deckWanted : g.deckName();
    String item = DECK_ITEM["GMT75".equals(deck) ? 1 : "GMT90".equals(deck) ? 2 : 0];
    as(hostSide != null ? hostSide : sc.first != null ? sc.first : Side.BOTTOM);
    GamePiece sw = null;
    for (GamePiece p : pieces(map(MAIN))) for (KeyCommand k : keys(p)) if (item.equals(k.getName())) sw = p;
    if (sw == null) {
      // a set-up with its deck already made up has no deck choice: v4's GG00 The Lost Battle (teaching scenario) deals from
      // a Draw Deck that is there from the start (Mark's 12 Days game, 24 Dec 2026: the _v4 log stopped here)
      Deck ready = deck(cmdDeck);
      if (ready != null && ready.getPieceCount() > 0) { note("the set-up's own deck (" + ready.getPieceCount() + " cards): no deck to choose"); return; }
      throw new IOException("v4's set-up screen has no \"" + item + "\"");
    }
    key(sw, item);
    note("chose the deck: " + item);
  }

  void beginLog() throws Exception {
    BasicLogger lg = gm.getBasicLogger();
    onEdt(() -> {
      set(lg, "outputFile", out.toFile());
      ((List<?>) get(lg, "logOutput")).clear();
      setInt(lg, "nextUndo", -1);
      set(lg, "beginningState", gm.getGameState().getRestoreCommand());
      setInt(lg, "dontUndoPast", 0);
      gm.setGameFile(out.getFileName().toString(), GameModule.GameFileMode.LOGGING_GAME);
      set(lg, "metadata", new VASSAL.build.module.metadata.SaveMetaData());
      return null;
    });
    if (!lg.isLogging()) throw new IOException("Vassal is not logging");
    note("logging to " + out);
  }

  void finishLog() throws Exception {
    BasicLogger lg = gm.getBasicLogger();
    onEdt(() -> { lg.write(); return null; });
    note("wrote " + out + " (" + Files.size(out) + " bytes)");
  }

  // ====================================================================================================================
  // matching the UE pieces to v4's counters

  void matchPieces() {
    List<GamePiece> army = new ArrayList<>();
    for (GamePiece p : pieces(map(MAIN))) if (isArmy(p)) army.add(p);
    Set<GamePiece> used = new HashSet<>();
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null) continue;
      GamePiece best = null;
      for (GamePiece v : army) {
        if (used.contains(v) || isLeader(v) != p.isLeader()) continue;
        Point at = v.getPosition(); int[] h = grid.hex(at.x, at.y);
        if (h[0] != p.hex.c || h[1] != p.hex.r) continue;
        if (!sameNation(p, v)) { if (best == null) best = v; continue; }
        best = v; break;
      }
      if (best == null) { problem("no v4 counter for " + p.label() + " at " + p.hex); continue; }
      used.add(best); v4.put(p.id, best.getId());
      shownHex.put(p.id, p.hex); shownBlocks.put(p.id, p.blocks);
      if (!p.isLeader()) { Object st = best.getProperty("Strength"); if (st != null && !String.valueOf(p.blocks).equals(String.valueOf(st))) problem(p.label() + " starts with " + p.blocks + " blocks, v4 with " + st); }
    }
    for (GamePiece v : army) if (!used.contains(v)) {
      Point at = v.getPosition(); int[] h = grid.hex(at.x, at.y);
      if (h[0] >= 1 && h[1] >= 1 && h[1] <= rows && h[0] <= cols) problem("v4 counter " + name(v) + " at " + h[0] + "," + h[1] + " is not in the UE game");
    }
    note("matched " + v4.size() + " pieces");
  }
  static final String[] NATIONS = { "French", "British", "Portuguese", "Spanish", "Russian", "Austrian", "Prussian", "Swedish", "Bavarian", "Saxon", "Polish", "Wurttemberg", "Neapolitan", "Dutch", "Brunswick", "Hanoverian", "Italian", "Ottoman", "Danish", "Westphalian", "Baden", "Hessian", "Allied", "Nassau", "Belgian" };
  static boolean isArmy(GamePiece p) {
    String n = name(p);
    if (n.contains(" Icon") || n.endsWith(" Slot") || n.endsWith(" VP") || n.contains("Victory Banner")) return false;
    for (String x : NATIONS) if (n.startsWith(x + " ")) return true;
    return n.contains("Cossack");   // (Epic v4: a Mother Russia Cossack, a counter that became a unit)
  }
  static boolean isLeader(GamePiece p) { return name(p).contains("Leader"); }
  static boolean sameNation(Piece p, GamePiece v) { String n = name(v).toLowerCase(Locale.ROOT); return n.startsWith(String.valueOf(p.nation).toLowerCase(Locale.ROOT)) || p.label().toLowerCase(Locale.ROOT).startsWith(n.split(" ")[0]); }

  /**
   * The scenario's Leaders of Honor with their portraits (Mark, 2 Dec 2026). v4's set-ups give them the generic leader
   * counter with the name as its label; v4 also has a Leader of Honor counter with each general's portrait, which a
   * player puts in by hand. Before the log begins, each leader the UE scenario names a Leader of Honor ("honor:") and
   * whose v4 label carries that name is replaced by v4's own counter for him, in the same place in its stack, so the
   * swap is part of the log's starting position and never a step in it. Leaders that are not Leaders of Honor in the
   * scenario keep the generic counter.
   */
  void honors() {
    if (sc.honors.isEmpty()) return;
    if (!g.honorsMatter()) { note("Leaders of Honor: base deck without Inspired Tacticians, so the generic counters are kept"); return; }   // Mark, 3 Dec 2026 (Game.honorShown)
    List<VASSAL.build.widget.PieceSlot> slots = new ArrayList<>();
    for (VASSAL.build.widget.PieceSlot x : gm.getAllDescendantComponentsOf(VASSAL.build.widget.PieceSlot.class)) {
      String t = x.getPiece() == null ? "" : x.getPiece().getType();
      if (t.contains("prototype;Leader of Honor")) slots.add(x);
    }
    for (String[] h : sc.honors) {
      String who = h[1], want = norm(who);
      GamePiece old = null;
      for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
        if (m.getMapName().endsWith("Hand") || m.getMapName().equals("HiddenDeckStorage")) continue;
        for (GamePiece v : pieces(m)) if (isArmy(v) && isLeader(v) && want.equals(norm(labelText(v)))) { old = v; break; }
        if (old != null) break;
      }
      if (old == null) { note("Leader of Honor " + who + ": no v4 leader labelled with his name (generic counter kept)"); continue; }
      String code = NATION_CODE.getOrDefault(name(old).split(" ")[0], "");
      VASSAL.build.widget.PieceSlot slot = null;
      for (VASSAL.build.widget.PieceSlot x : slots) if (want.equals(norm(x.getConfigureName()))) {
        if (slot == null || x.getPiece().getType().contains("ldr_" + code + "_")) slot = x;
      }
      if (slot == null) { note("Leader of Honor " + who + ": v4 has no portrait counter for him (generic counter kept)"); continue; }
      GamePiece np = PieceCloner.getInstance().clonePiece(slot.getPiece());
      gm.getGameState().addPiece(np);
      VASSAL.build.module.Map m = old.getMap(); Point at = old.getPosition(); VASSAL.counters.Stack st = old.getParent();
      if (st != null) { st.insert(np, st.indexOf(old)); st.remove(old); }
      else { m.removePiece(old); m.placeAt(np, at); }
      gm.getGameState().removePiece(old.getId());
      HONOR_AS.put(np.getId(), name(old));
      note("Leader of Honor " + who + ": v4's portrait counter in place of the " + name(old) + " on " + m.getMapName());
    }
  }
  static final Map<String, String> NATION_CODE = Map.ofEntries(Map.entry("French", "FRA"), Map.entry("British", "ENG"), Map.entry("Prussian", "PRU"),
    Map.entry("Russian", "RUS"), Map.entry("Austrian", "AUS"), Map.entry("Spanish", "SPA"), Map.entry("Portuguese", "POR"), Map.entry("Bavarian", "BAV"),
    Map.entry("Polish", "POL"), Map.entry("Dutch", "DBL"), Map.entry("Belgian", "DBL"));
  /** A counter's label as shown (its own text, without the HTML v4 styles some names with). */
  static String labelText(GamePiece p) {
    for (GamePiece q = p; q instanceof Decorator; q = ((Decorator) q).getInner())
      if (q instanceof Labeler) { String t = ((Labeler) q).getLabel(); if (t != null && !t.trim().isEmpty()) return t.replaceAll("<[^>]*>", "").trim(); }
    return "";
  }

  /** A UE piece that came onto the battlefield in the game: an unused v4 counter of its kind and nation, wherever it waits. */
  GamePiece arrival(Piece p) {
    Set<String> taken = new HashSet<>(v4.values());
    String label = p.label().toLowerCase(Locale.ROOT).replace(" unit", "");
    GamePiece best = null; int bestScore = -1;
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) {
      if (m.getMapName().endsWith("Hand") || m.getMapName().equals("HiddenDeckStorage")) continue;
      for (GamePiece v : pieces(m)) {
        if (taken.contains(v.getId()) || !isArmy(v) || isLeader(v) != p.isLeader() || !sameNation(p, v)) continue;
        if (m.getMapName().equals(MAIN)) { Point at = v.getPosition(); int[] h = grid.hex(at.x, at.y); if (h[0] >= 1 && h[0] <= cols && h[1] >= 1 && h[1] <= rows) continue; }   // on the battlefield already
        String n = name(v).toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*", "");
        int score = n.equals(label) ? 3 : label.contains(n) || n.contains(label) ? 2 : 1;
        if (p.isLeader() && p.name != null && name(v).contains(p.name)) score = 4;
        if (score > bestScore) { best = v; bestScore = score; }
      }
    }
    if (best == null && !p.isLeader()) best = fromPalette(p, label);
    return best;
  }
  /** A unit v4 keeps only in its piece palette (Epic v4's Cossacks, which Mother Russia brings on: its "Place Cossack"
   *  takes them from Units & Leaders): a new counter from the palette slot of that name, not yet on any map. */
  GamePiece fromPalette(Piece p, String label) {
    VASSAL.build.widget.PieceSlot best = null; int bestScore = 1;
    for (VASSAL.build.widget.PieceSlot ps : gm.getAllDescendantComponentsOf(VASSAL.build.widget.PieceSlot.class)) {
      String n = String.valueOf(ps.getConfigureName()).toLowerCase(Locale.ROOT).replaceAll("\\s*\\(.*", "");
      if (!n.startsWith(String.valueOf(p.nation).toLowerCase(Locale.ROOT))) continue;
      int score = n.equals(label) ? 3 : label.contains(n) || n.contains(label) ? 2 : 0;
      if (score > bestScore) { best = ps; bestScore = score; }
    }
    if (best == null) return null;
    GamePiece np = VASSAL.counters.PieceCloner.getInstance().clonePiece(best.getPiece());
    debug("from v4's palette: " + best.getConfigureName() + " for the arriving " + p.label());
    return np;
  }

  // ====================================================================================================================
  // the opening hands

  void openingHands() throws Exception {
    Side first = sc.first != null ? sc.first : Side.BOTTOM;
    for (Side s : new Side[] { first, first.other() }) {
      List<Card> hand = new ArrayList<>(g.hand(s));
      as(s);
      showHand(s);
      String button = "Draw Command Card x" + hand.size();
      steerDraw(names(hand));
      press(handMap(s), button);
      checkSteered("the opening hand of " + v4side.get(s));
    }
  }

  /** The scenario's Tactician cards: each side presses its hand's "Draw Tactician Card xN" (v4's initial Tactician draw,
   *  which also sets the hand's Tactician card count), steered to deal the cards the UE game dealt. */
  void openingTacticians() throws Exception {
    Side first = sc.first != null ? sc.first : Side.BOTTOM;
    for (Side s : new Side[] { first, first.other() }) {
      List<Tactician> hand = g.tacticianHand(s);
      if (hand.isEmpty()) continue;
      as(s); showHand(s);
      steerDraw(tacDeck, tacNames(hand));
      press(handMap(s), "Draw Tactician Card x" + hand.size());
      checkSteered("the opening Tactician cards of " + v4side.get(s));
    }
    checkHands();   // the opening hands, Command and Tactician cards
  }
  static List<String> tacNames(List<Tactician> l) { List<String> n = new ArrayList<>(); for (Tactician t : l) n.add(t.title); return n; }
  static List<Tactician> minusT(List<Tactician> a, List<Tactician> b) { List<Tactician> l = new ArrayList<>(a); for (Tactician t : b) l.remove(t); return l; }
  GamePiece tacIn(Side s, Tactician t) { for (GamePiece p : pieces(handMap(s))) if (isTactician(p) && norm(name(p)).equals(norm(t.title))) return p; return null; }

  /** Tactician cards played from a hand during the turn (v4: the card's Play, else its Discard) and cards taken back into
   *  a hand from the Tactician discards (Capable Tactician: v4's players drag it from the Tactic Discard Pile). */
  /** The Tactician cards that left the hands in this step, played now; the turn's end no longer sees them. */
  void playTacsNow(Map<Side, List<Tactician>> before) throws Exception {
    for (Side s : Side.values()) for (Tactician t : minusT(before.get(s), g.tacticianHand(s))) { playTac(s, t); before.get(s).remove(t); }
  }
  void playTac(Side s, Tactician t) throws Exception {
    GamePiece c = tacIn(s, t);
    if (c == null) { problem("no " + t.title + " in v4's " + v4side.get(s) + " Hand to play"); return; }
    as(s);
    boolean played = keyNamed(c, tacPlay) != null;
    String how = tacDefault.remove(t) && keyNamed(c, "Play Default Action") != null ? "Play Default Action" : played ? tacPlay : "Discard";   // discarded to move a unit: v4's default action
    key(c, how);
    if (played && tacDiscardAfter) {   // to the Tactic Discard Pile, as the UE game's card went
      GamePiece on = byId(c.getId());
      for (Side who : new Side[] { s, s.other() }) { as(who); if (on != null && keyNamed(on, "Discard") != null && !(on.getParent() instanceof Deck)) { key(on, "Discard"); break; } }
      as(s);
    }
  }
  void syncTacticians(Map<Side, List<Tactician>> before, boolean turnEnded) throws Exception {
    for (Side s : Side.values()) {
      for (Tactician t : minusT(before.get(s), g.tacticianHand(s))) playTac(s, t);
      for (Tactician t : minusT(g.tacticianHand(s), before.get(s))) {
        if (!fromDiscard(t)) continue;   // drawn from the deck: the turn's end (endTurn)
        Deck d = deck(tacDiscard); GamePiece c = null;
        if (d != null) for (int i = 0; i < d.getPieceCount(); i++) if (norm(name(d.getPieceAt(i))).equals(norm(t.title))) c = d.getPieceAt(i);
        // played this turn and not yet discarded (Epic v4 discards the played Tactician cards at the turn's end): from the table
        if (c == null) for (GamePiece p : pieces(map(MAIN))) if (isTactician(p) && !(p.getParent() instanceof Deck) && norm(name(p)).equals(norm(t.title))) c = p;
        if (c == null) { problem("v4's " + tacDiscard + " has no " + t.title + " to take back"); continue; }
        as(s); showHand(s);
        move(Collections.singletonList(c), handMap(s), tacSpot(s));
      }
    }
  }
  /** Whether this card came into a hand from the Tactician discards in this step (the UE discards hold one fewer). */
  int stepLogStart;
  boolean fromDiscard(Tactician t) {
    List<Msg> ms = g.logMsgs();   // an Élan reshuffle empties the discards into the deck: nothing came from them
    for (int i = Math.min(stepLogStart, ms.size()); i < ms.size(); i++) if (ms.get(i).key.equals("log.elanReshuffle")) return false;
    int was = 0, now = 0;
    for (Tactician x : tacDiscardBefore) if (x == t) was++;
    for (Tactician x : g.tacticianDiscard()) if (x == t) now++;
    if (now < was) { tacDiscardBefore.remove(t); return true; }
    return false;
  }
  List<Tactician> tacDiscardBefore = new ArrayList<>();
  /** v4's command that plays a Tactician card, and whether its player then discards it (Epic v4 discards at the turn's end). */
  String tacPlay = "Play"; boolean tacDiscardAfter = true;
  /** Tactician cards discarded in this step for their default action (to move a unit). */
  final List<Tactician> tacDefault = new ArrayList<>();
  /** Where a Tactician card goes in a hand: beside the hand's other Tactician cards. */
  Point tacSpot(Side s) {
    int x = 60, y = 330;
    for (GamePiece p : pieces(handMap(s))) if (isTactician(p)) { Point at = p.getPosition(); if (at.x + 85 > x) { x = at.x + 85; y = at.y; } }
    return new Point(x, y);
  }
  /** The UE hand's Tactician cards that v4's hand does not hold yet. */
  List<Tactician> tacMissing(Side s) {
    List<String> have = new ArrayList<>(); for (GamePiece p : pieces(handMap(s))) if (isTactician(p)) have.add(norm(name(p)));
    List<Tactician> l = new ArrayList<>(); for (Tactician t : g.tacticianHand(s)) if (!have.remove(norm(t.title))) l.add(t);
    return l;
  }
  /** Tactician cards drawn at the turn's end that the turn-end buttons did not deal: the hand's "Draw Tactician Card x1". */
  void tacticianDrawsLeft(Map<Side, List<Tactician>> before) throws Exception {
    for (Side s : Side.values()) {
      if (bridgeSide != null && s != bridgeSide) continue;   // the v4 player draws their own
      for (Tactician t : tacMissing(s)) {
        as(s); showHand(s);
        steerDraw(tacDeck, Collections.singletonList(t.title));
        press(handMap(s), "Draw Tactician Card x1");
        checkSteered("the Tactician draw of " + v4side.get(s));
      }
    }
  }

  /** A unit that leaves the battlefield for a Victory Banner (an exit hex): v4's players drag its block onto their own
   *  side's Victory Banner track, to the first free slot, where it counts as a banner. */
  void offBoard(Piece p) throws Exception {
    GamePiece v = byId(v4.get(p.id));
    GamePiece slot = null; int best = Integer.MAX_VALUE;
    for (GamePiece q : pieces(map(MAIN))) {
      if (!name(q).equals(v4side.get(p.side) + " VB Slot") || !"true".equals(String.valueOf(q.getProperty("isSlotFree")))) continue;
      int lv; try { lv = Integer.parseInt(String.valueOf(q.getProperty("_Level"))); } catch (NumberFormatException e) { continue; }
      if (lv > 1 && lv < best) { best = lv; slot = q; }
    }
    if (v == null || slot == null) { problem(p.label() + " left the battlefield but v4 has no free " + v4side.get(p.side) + " Victory Banner slot"); return; }
    as(p.side);
    move(Collections.singletonList(v), map(MAIN), slot.getPosition());
    shownGone.add(p.id); shownBlocks.put(p.id, 0);
    GamePiece now = byId(v.getId());
    note(p.label() + " left the battlefield: to the " + v4side.get(p.side) + " Victory Banner track (slot " + best + ", at " + (now == null ? "?" : now.getPosition()) + ")");
  }

  /** v4's Victory Banner slots of a track ("French" or "Allies"), by their _Level: 2..9 hold banners, 1 holds none. */
  List<GamePiece> slots(String track, boolean banner) {
    List<GamePiece> l = new ArrayList<>();
    for (GamePiece q : pieces(map(MAIN))) {
      if (!name(q).equals(track + " VB Slot")) continue;
      int lv; try { lv = Integer.parseInt(String.valueOf(q.getProperty("_Level"))); } catch (NumberFormatException e) { continue; }
      if ((lv > 1) == banner) l.add(q);
    }
    l.sort(Comparator.comparing((GamePiece q) -> { try { return Integer.parseInt(String.valueOf(q.getProperty("_Level"))); } catch (NumberFormatException e) { return 0; } }).thenComparing(q -> q.getPosition().x));
    return l;
  }

  /** A Leader who leaves the battlefield over his own baseline (a retreat or escape off the board) gives the enemy no
   *  banner: v4's players set him on a non-banner slot of his own side's track (Mark, 5 Dec 2026, Halle 1741a5: Dupont
   *  went to the Prussian banners through v4's Leader Hit). */
  void leaderOff(Piece p) throws Exception {
    if (p == null || v4.get(p.id) == null || shownGone.contains(p.id)) return;
    if (theirs(p)) { shownGone.add(p.id); shownBlocks.put(p.id, 0); return; }
    GamePiece v = byId(v4.get(p.id));
    GamePiece slot = null;
    for (GamePiece q : slots(v4side.get(p.side), false)) if (slot == null && occupant(q) == null) slot = q;
    if (v == null || slot == null) { problem(p.label() + " left the battlefield but v4 has no free non-banner slot for him"); return; }
    as(p.side);
    move(Collections.singletonList(v), map(MAIN), slot.getPosition());
    shownGone.add(p.id); shownBlocks.put(p.id, 0);
    note(p.label() + " left the battlefield: to a non-banner slot of the " + v4side.get(p.side) + " track");
  }
  /** The UE piece whose v4 counter stands on a slot, if any. */
  Integer occupant(GamePiece slot) {
    for (Map.Entry<Integer, String> e : v4.entrySet()) { GamePiece v = byId(e.getValue()); if (v != null && v.getMap() == slot.getMap() && v.getPosition().equals(slot.getPosition())) return e.getKey(); }
    return null;
  }

  /** The banners in the order they were won (Mark, 5 Dec 2026, Halle 1741a5: v4 put an eliminated Leader on the 4th
   *  slot with the 3rd still empty): each counter that reached a banner slot keeps its place in the line, and the
   *  line is closed up from the first slot. */
  final Map<String, List<Integer>> trackOrder = new HashMap<>();
  /** The objectives' banners on v4's tracks (Epic v4: EpicPlay; the classic module's players count them by hand). */
  void objectiveBanners() throws Exception { }
  void settleTracks() throws Exception {
    for (String track : new String[] { "French", "Allies" }) {
      List<GamePiece> sl = slots(track, true);
      List<Integer> order = trackOrder.computeIfAbsent(track, k -> new ArrayList<>());
      for (GamePiece q : sl) { Integer id = occupant(q); if (id != null && !order.contains(id)) order.add(id); }
      order.removeIf(id -> { GamePiece v = byId(v4.get(id)); if (v == null) return true; for (GamePiece q : sl) if (v.getPosition().equals(q.getPosition())) return false; return true; });
      for (int i = 0; i < order.size() && i < sl.size(); i++) {
        GamePiece v = byId(v4.get(order.get(i))); Point to = sl.get(i).getPosition();
        if (v == null || v.getPosition().equals(to)) continue;
        Piece p = null; for (Piece q : g.pieces()) if (q.id == order.get(i)) p = q;
        if (p != null) as(p.side);
        move(Collections.singletonList(v), map(MAIN), to);
        note((p == null ? "a counter" : p.label()) + " closed up to banner slot " + (i + 1) + " of the " + track + " track");
      }
    }
  }

  void dump() {
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece p : m.getPieces()) if (p instanceof Deck) {
      Deck d = (Deck) p; say.println("DUMP deck " + m.getMapName() + " / " + d.getDeckName() + " " + d.getPieceCount() + " at " + d.getPosition());
      if (d.getDeckName().contains("Tactic") && d.getPieceCount() > 0) { GamePiece c = d.getPieceAt(0); StringBuilder b = new StringBuilder(); for (KeyCommand k : keys(c)) b.append(k.getName()).append(" | "); say.println("DUMP   card " + name(c) + " keys: " + b); }
    }
    for (GamePiece p : pieces(map(MAIN))) if (name(p).contains("VB Slot") || name(p).contains("banner")) say.println("DUMP slot " + name(p) + " at " + p.getPosition() + " free=" + p.getProperty("isSlotFree") + " level=" + p.getProperty("_Level") + " zone=" + p.getProperty("CurrentZone") + " y=" + p.getProperty("zVBy"));
    for (Side s : Side.values()) { StringBuilder b = new StringBuilder(); for (Tactician t : g.tacticianHand(s)) b.append(t.title).append(", "); say.println("DUMP ue tac " + s + " " + v4side.get(s) + ": " + b); }
    for (Side s : Side.values()) for (GamePiece p : pieces(handMap(s))) say.println("DUMP hand " + v4side.get(s) + " " + name(p) + " at " + p.getPosition() + " Cardtype=" + p.getProperty("Cardtype") + " keys=" + Arrays.toString(Arrays.stream(keys(p)).map(KeyCommand::getName).toArray()));
  }

  void showHand(Side s) throws Exception {
    VASSAL.build.module.Map m = handMap(s);
    if (m.getView().isShowing()) return;
    pressTool("Show/Hide " + v4side.get(s) + " Hand");
  }
  VASSAL.build.module.Map handMap(Side s) { return map(v4side.get(s) + " Hand"); }
  /** Whether the side's v4 hand holds cards already (a room's game under way). */
  boolean handHeld(Side s) throws Exception {
    return (Boolean) onEdt(() -> { VASSAL.build.module.Map m = handMap(s); if (m == null) return false; for (GamePiece x : pieces(m)) if (x.getProperty("Cardtype") != null) return true; return false; });
  }

  // ====================================================================================================================
  // the game

  void replay() throws Exception {
    seen();
    int stop = Integer.getInteger("v4play.stop", log.history.size());
    for (step = 1; step < Math.min(stop, log.history.size()); step++) mirror(Action.decode(log.history.get(step)));
    step = -1;
    checkBoard("the end");
  }

  /** The live bridge: the game as the turn reader read it from the room's v4 log becomes this player's game; the v4
   *  board shows it already (the v4 player made those steps), so nothing is done in v4. */
  void adopt(Game read, Map<Integer, String> ids) {
    g = read;
    if (ids != null && !ids.isEmpty()) {
      // (a counter this player put on the v4 board that the reading has no id for, a Garrison marker, keeps its own: the
      // Epic bridge test, 27 Dec 2026: the UE player's Garrisons lost theirs at the next reading)
      Map<Integer, String> was = new HashMap<>(v4);
      v4.clear(); v4.putAll(ids);
      for (Map.Entry<Integer, String> e : was.entrySet()) if (!v4.containsKey(e.getKey()) && !v4.containsValue(e.getValue()) && byId(e.getValue()) != null) v4.put(e.getKey(), e.getValue());
    }
    // the live bridge: this player's own pieces stay as v4 shows them (each player takes their own hits, Mark 21 Dec
    // 2026): ownLosses() then does what the other player's steps did to them
    Map<Integer, Hex> keepHex = new HashMap<>(); Map<Integer, Integer> keepBlocks = new HashMap<>(); Set<Integer> keepGone = new HashSet<>();
    if (bridgeSide != null) for (Piece q : g.pieces()) if (q.side == bridgeSide && shownBlocks.containsKey(q.id)) {
      if (shownHex.containsKey(q.id)) keepHex.put(q.id, shownHex.get(q.id));
      keepBlocks.put(q.id, shownBlocks.get(q.id)); if (shownGone.contains(q.id)) keepGone.add(q.id);
    }
    shownHex.clear(); shownBlocks.clear(); shownGone.clear(); shownOrdered.clear();
    for (Piece q : g.pieces()) {
      if (keepBlocks.containsKey(q.id)) {
        shownBlocks.put(q.id, keepBlocks.get(q.id)); if (keepGone.contains(q.id)) shownGone.add(q.id);
        if (keepHex.containsKey(q.id)) shownHex.put(q.id, keepHex.get(q.id));
        if (q.ordered) shownOrdered.add(q.id);
        continue;
      }
      if (q.gone || q.hex == null) { shownGone.add(q.id); shownBlocks.put(q.id, 0); continue; }
      shownHex.put(q.id, q.hex); shownBlocks.put(q.id, q.blocks);
      if (q.ordered) shownOrdered.add(q.id);
    }
    seen();
  }
  /** The live bridge: this player's own losses (and moves) from the other player's steps, done in v4 as its owner does. */
  void ownLosses() throws Exception { if (bridgeSide != null) syncBoard(g.active()); }
  /** The live bridge: a step the v4 player made (read from the room's log) applied to this player's game only. */
  void followed(Action a) throws Exception {
    Side activeBefore = g.active(); int turnBefore = g.turnNumber();
    Map<Side, List<Card>> handsBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) handsBefore.put(s, new ArrayList<>(g.hand(s)));
    List<Card> discardBefore = new ArrayList<>(g.discardPile());
    Map<Side, List<Tactician>> tacBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) tacBefore.put(s, new ArrayList<>(g.tacticianHand(s)));
    tacDiscardBefore = new ArrayList<>(g.tacticianDiscard());
    scoutPair = scoutPair(); g.applyRecorded(a);
    for (Piece q : g.pieces()) {
      // the live bridge: each player takes the hits on their own pieces (Mark, 21 Dec 2026), so this player's own
      // losses from the other player's step are done below with v4's own commands
      if (bridgeSide != null && q.side == bridgeSide && v4.containsKey(q.id)) continue;
      if (q.gone || q.hex == null) { shownGone.add(q.id); shownBlocks.put(q.id, 0); continue; }
      shownHex.put(q.id, q.hex); shownBlocks.put(q.id, q.blocks);
    }
    if (bridgeSide != null) { syncBoard(activeBefore); objectiveBanners(); }
    seen();
    // the other player's step ended this player's turn (their retreat after the turn's last attack): v4's End Turn is
    // this player's own, as a v4 player presses it (the bridge test, 21 Dec 2026: pressed by the other player, v4 drew
    // the card into the hand masked by them, and its owner could not play it)
    boolean turnEnded = g.turnNumber() != turnBefore || g.active() != activeBefore;
    if (turnEnded && bridgeSide != null && activeBefore == bridgeSide) endTurn(activeBefore, handsBefore, discardBefore, a, tacBefore);
    else if (turnEnded) {
      turnCard = null; shownOrdered.clear(); otherTurnOver();
    }
  }
  /** The hand's button that draws one Command card (a First Strike's replacement). */
  String drawOneText() { return "Draw Command Card x1"; }
  /** The live bridge: the other player's turn is over (their cards' per-turn state, kept by a module's player, cleared). */
  void otherTurnOver() { }

  /** The UE game's log lines and rolls already done in v4 (the next action's are those after them). */
  int msgSeen, rollSeen;
  /** Everything the UE game holds so far counts as done in v4 (a game taken over from the turn reader: the live bridge). */
  void seen() { msgSeen = g.logMsgs().size(); rollSeen = g.rolls.size(); }

  /** One UE action, with its recorded dice and draws, applied to the UE game and done in v4 as a v4 player does it. */
  void mirror(Action act) throws Exception {
    {
      Side activeBefore = g.active(); int turnBefore = g.turnNumber();
      Map<Side, List<Card>> handsBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) handsBefore.put(s, new ArrayList<>(g.hand(s)));
      Map<Side, Card[]> trackBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) trackBefore.put(s, g.squareTrack(s));
      List<Card> discardBefore = new ArrayList<>(g.discardPile()), rackBefore = new ArrayList<>(g.rack());
      Map<Side, List<Tactician>> tacBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) tacBefore.put(s, new ArrayList<>(g.tacticianHand(s)));
      tacDiscardBefore = new ArrayList<>(g.tacticianDiscard()); tacDefault.clear(); stepLogStart = g.logMsgs().size();
      Map<Side, Integer> bannersBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) bannersBefore.put(s, g.banners(s));
      scoutPair = scoutPair(); String promptBefore = g.decision() == null || g.decision().msg == null ? null : g.decision().msg.key;
      if (g.historySize() > 0) syncStores();
      g.applyRecorded(act);
      exitBanners.clear(); for (Side s : Side.values()) exitBanners.put(s, g.banners(s) - bannersBefore.get(s));
      Side actor = g.stepActor(g.historySize() - 1); if (actor == null) actor = activeBefore;
      boolean turnEnded = g.turnNumber() != turnBefore || g.active() != activeBefore;

      // 0. an override (agreed by both players before UE sends it) writes no chat line: a v4 log is clean, with no
      // correction or override comments in it (Mark, 28 Dec 2026). Its changes reach the log as the pieces' own moves.
      // (Logs made before 28 Dec 2026 carry "Override agreed: <reason>" lines; the turn reader still reads them.)
      if (!(act.type == Action.Type.RESPOND && String.valueOf(act.arg(0)).startsWith("GUERRILLA"))) flushDiscard();   // (a Guerrilla counter passed on: the card goes)
      // 1. a Command card played: from the hand to the table, and the opponent discards it (as v4 players do)
      if (act.type == Action.Type.PLAY_CARD && !"RACK".equals(act.arg(1))) playCard(actor, handsBefore.get(actor), g.hand(actor));
      epicCards(actor, act, handsBefore, rackBefore);
      // 2. orders, as the turn goes (v4's End Turn clears them itself)
      if (!turnEnded) syncOrders(actor);
      // a unit out of square: v4's UnSquare (its card goes back to the hand), by a move or by its order (ORDER|id|unsquare:
      // Mark's MD15 v BernaBot 47b83f, step 170, left the French Assault Right Flank on v4's Square Track)
      if ((act.type == Action.Type.MOVE || act.type == Action.Type.ORDER) && "unsquare".equals(act.arg(1)) && v4.containsKey(act.intArg(0))) {
        Piece u = null; for (Piece p : g.pieces()) if (p.id == act.intArg(0)) u = p;
        as(u.side); GamePiece vp = byId(v4.get(u.id));
        if (vp != null && keyNamed(vp, "UnSquare") == null) sendKey(vp, "UnsquarePhase1");   // (Epic v4: no menu command, the named key of its UnSquare sequence; the Epic card test, 29 Dec 2026)
        else key(vp, "UnSquare");
      }
      // 3. an attack: the Attacker and Target counters
      if (act.type == Action.Type.ATTACK || act.type == Action.Type.BONUS_ATTACK) markers(actor, act);
      // 3a. the live bridge: Short Supply's unit named with the Target counter, as a v4 player does, since its owner moves
      // it back (each player moves their own pieces: Mark, 21 Dec 2026)
      if (bridgeSide != null) {
        Integer ss = null;
        if (act.type == Action.Type.SELECT_PIECE && "prompt.shortSupply".equals(promptBefore)) ss = act.intArg(0);
        else if (act.type == Action.Type.RESPOND && String.valueOf(act.arg(0)).startsWith("TAC:SHORT_SUPPLY:")) ss = Integer.parseInt(act.arg(0).split(":")[2].split("@")[0]);
        if (ss != null) targetOn(actor, ss);
      }
      // 3b. a Tactician card played as the answer (Leader Orders a Fall Back): on the table before the dice it brings,
      // as UE played it (Mark's Halle 1741a5: v4 showed it after the dice)
      if (act.type == Action.Type.RESPOND && String.valueOf(act.arg(0)).startsWith("TAC:")) playTacsNow(tacBefore);
      // First Strike, and a square's card: on the table before the dice, as UE played them (v4 showed First Strike after them)
      if (act.type == Action.Type.RESPOND && ("FIRST_STRIKE".equals(act.arg(0)) || "SQUARE".equals(act.arg(0)))) {
        for (Side who : Side.values()) {
          List<Card> lost = minus(handsBefore.get(who), g.hand(who)); if (lost.isEmpty()) continue;
          handChanges(Collections.singletonMap(who, handsBefore.get(who)), act);
          for (Card c : lost) handsBefore.get(who).remove(c);
        }
      }
      // 4. the action's dice, hits and retreats, in the order the UE game logged them
      List<Msg> msgs = g.logMsgs();
      for (; msgSeen < msgs.size(); msgSeen++) {
        Msg m = msgs.get(msgSeen);
        boolean dice = false; for (Object o : m.args) if (o instanceof Msg.Dice) dice = true;
        if (dice && rollSeen < g.rolls.size()) { Combat.Roll r = g.rolls.get(rollSeen++); if (skipRoll == null || !skipRoll.test(r)) roll(r); }
        if (m.key.equals("log.losesLeft") || m.key.equals("log.loses")) hits(piece(m.args[0]), ((Number) m.args[1]).intValue());
        else if (m.key.equals("log.retreatsTo") || m.key.equals("log.retreatOnlyWay")) retreat(piece(m.args[0]), (Hex) m.args[1]);
        else if (m.key.equals("log.ignoresFlags")) ignoreFlags(piece(m.args[0]), ((Number) m.args[1]).intValue());
        else if ((m.key.equals("log.tacDefault") || m.key.equals("log.tacMoveCard")) && m.args.length > 1 && m.args[1] instanceof Tactician) tacDefault.add((Tactician) m.args[1]);
        else if (m.key.equals("log.garrisonLeft")) garrison(piece(m.args[0]), (Hex) m.args[1]);
        else if (m.key.equals("log.leaderOff")) leaderOff(piece(m.args[0]));
        else if (m.key.equals("log.garrisonRelieved")) relieved((Hex) m.args[1]);
        else if (m.key.equals("log.timelineRoll") && m.args.length > 2 && m.args[2] instanceof Number) timeline((Side) m.args[0], ((Number) m.args[2]).intValue());
        else if (m.key.equals("log.ironWill") && m.args.length > 1 && m.args[0] instanceof Side && m.args[1] instanceof Number) ironWill((Side) m.args[0], ((Number) m.args[1]).intValue());
        else if (m.key.equals("log.noQuarter") && m.args.length > 0 && m.args[0] instanceof Side) ironWill((Side) m.args[0], 1);
        else otherMsg(m);
      }
      for (; rollSeen < g.rolls.size(); rollSeen++) if (skipRoll == null || !skipRoll.test(g.rolls.get(rollSeen))) roll(g.rolls.get(rollSeen));   // a roll without a log line
      // a square's card back in the hand without v4's UnSquare (the unit in square eliminated): taken back from the Square Track
      boolean unsquared = (act.type == Action.Type.MOVE || act.type == Action.Type.ORDER) && "unsquare".equals(act.arg(1));
      for (Side s : Side.values()) {
        Card[] was = trackBefore.get(s), now = g.squareTrack(s);
        for (int i = 0; i < was.length && i < now.length; i++) {
          if (was[i] == null || now[i] != null || unsquared) continue;
          if (count(g.hand(s), was[i]) <= count(handsBefore.get(s), was[i])) continue;   // not to the hand
          squareBack(s, was[i]);
          handsBefore.get(s).add(was[i]);   // not a draw
        }
      }
      // 5. whatever else changed on the battlefield: moves, arrivals, losses
      syncBoard(actor);
      settleTracks();
      objectiveBanners();
      syncTacticians(tacBefore, turnEnded);
      if (turnEnded && act.type == Action.Type.RESPOND && actor != activeBefore) {   // an answer that ends the turn (a square on the last attack): its card first
        Side who = activeBefore.other();
        handChanges(Collections.singletonMap(who, handsBefore.get(who)), act);
        for (Card c : minus(handsBefore.get(who), g.hand(who))) handsBefore.get(who).remove(c);   // only what left the hand: a turn-end draw (after First Strike) still counts
      }
      // (in the bridge the v4 player ends their own turn, with v4's End Turn: never this player for them)
      flushDiscard();
      if (turnEnded && (bridgeSide == null || activeBefore == bridgeSide)) endTurn(activeBefore, handsBefore, discardBefore, act, tacBefore);
      else if (turnEnded) { turnCard = null; shownOrdered.clear(); }
      else handChanges(handsBefore, act);
      chatDebug();
    }
  }

  /** Epic: this turn's cards from the hand and the Courier Rack, played once both and their sections are known (EpicPlay). */
  void epicCards(Side actor, Action act, Map<Side, List<Card>> handsBefore, List<Card> rackBefore) throws Exception { }

  Piece piece(Object ref) { int id = ((Msg.Ref) ref).id(); for (Piece p : g.pieces()) if (p.id == id) return p; return null; }

  void playCard(Side s, List<Card> before, List<Card> after) throws Exception {
    List<Card> gone = new ArrayList<>(before); for (Card c : after) gone.remove(c);
    if (gone.size() != 1) { problem("a card play that took " + gone.size() + " cards from the hand"); return; }
    turnCard = gone.get(0);
    as(s);
    GamePiece card = cardIn(handMap(s), gone.get(0), "Play");
    if (card == null) { problem("no " + gone.get(0).title + " in v4's " + v4side.get(s) + " Hand"); return; }
    key(card, "Play");
    if (guerrillaOpen()) { deferId = card.getId(); deferSide = s; return; }   // the Spanish player's Guerrilla counter plays onto the card on the table: discarded once that is settled
    as(s.other());
    GamePiece played = gm.getGameState().getPieceForId(card.getId());
    if (keyNamed(played, "Discard") != null) key(played, "Discard"); else if (bridgeSide == null) problem("the played " + gone.get(0).title + " has no Discard");
    as(s);
  }

  void sendKey(GamePiece v, String named) throws Exception {
    onEdt(() -> { send(v.keyEvent(VASSAL.tools.NamedKeyStroke.of(named).getKeyStroke())); return null; });
    waitQuiet(500);
  }
  /** v4's Guerilla Action and Iron Will stores counted as the UE game counts the side's counters: v4 lays no starting
   *  Guerrilla counters (its players add them, as its chat says), and a store's count moves only by its own commands
   *  once the game is under way ("up" and "down", its Draw and Remove Counter). Each player keeps their own store. */
  void syncStores() throws Exception {
    Decision d0 = g.decision();
    if (gaCounter != null || (d0 != null && d0.options != null && d0.options.contains("GUERRILLA_ROLL"))) return;
    for (Side s : Side.values()) {
      if (bridgeSide != null && s != bridgeSide) continue;
      for (GamePiece st : pieces(map(MAIN))) {
        String n = name(st); int want;
        if (!v4side.get(s).equals(String.valueOf(st.getProperty("Side")))) continue;
        if (n.startsWith("Gue") && n.endsWith("Store")) want = g.guerrilla(s);
        else if (n.equals("Iron Will Store")) want = g.ironWill(s);
        else continue;
        int have; try { have = Integer.parseInt(String.valueOf(st.getProperty("stockCnt")).trim()); } catch (NumberFormatException e) { continue; }
        if (have == want) continue;
        as(s);
        for (int k = 0; k < 20 && have != want; k++) { sendKey(st, have < want ? "up" : "down"); have += have < want ? 1 : -1; }
        debug(n + " of " + v4side.get(s) + " set to " + st.getProperty("stockCnt") + " (UE " + want + ")");
      }
    }
  }
  /** A live room, before the deal: this side's pre-battle steps (Mother Russia) made in v4 as the UE game made them. */
  void preBattle(Side s) throws Exception {
    if (v4.isEmpty()) onEdt(() -> { matchPieces(); return null; });
    for (Combat.Roll r : g.rolls) if (r.side == s && r.title != null && r.title.key.equals("roll.motherRussia")) mrRoll(r);
    for (Msg m : g.logMsgs()) if (isMrResult(m) && mrSide(m) == s) mrPlace(m);
    mrClear(s);
  }
  static boolean isMrResult(Msg m) { return m.key.equals("log.motherRussiaBlock") || m.key.equals("log.motherRussiaMarker") || m.key.equals("log.motherRussiaCossack") || m.key.equals("log.motherRussiaWorks"); }
  Side mrSide(Msg m) { Piece p = m.key.equals("log.motherRussiaWorks") ? null : piece(m.args[0]); return p != null ? p.side : m.args[0] instanceof Side ? (Side) m.args[0] : null; }
  final Set<Combat.Roll> mrRolled = Collections.newSetFromMap(new IdentityHashMap<>());
  final Set<Msg> mrPlaced = Collections.newSetFromMap(new IdentityHashMap<>());
  /** The Mother Russia roll (v4.2.11): the side's own roll of the dice its Paper Strength Store counts. */
  void mrRoll(Combat.Roll r) throws Exception {
    if (!mrRolled.add(r)) return;
    if (bridgeSide != null && r.side != bridgeSide) return;   // the v4 player rolls their own
    as(r.side);
    for (Types.Face f : r.faces) rng.queue.add(face(f));
    dice(r.faces.size());
    waitQuiet(500);
    checkSteered("the Mother Russia roll " + r.faces);
  }
  GamePiece mrStore(Side s) {
    for (GamePiece p : pieces(map(MAIN))) if ("Paper Strength Store".equals(name(p)) && v4side.get(s).equals(String.valueOf(p.getProperty("Side")))) return p;
    return null;
  }
  /** A Mother Russia result (v4.2.11): a Paper Strength counter from the side's store, dropped on the unit for a block
   *  (v4 upgrades the unit), on the empty hex for a Cossack (then "Convert to Cossack"), on the hex for field works. */
  void mrPlace(Msg m) throws Exception {
    if (!mrPlaced.add(m)) return;
    Side side = mrSide(m);
    if (side == null || (bridgeSide != null && side != bridgeSide)) return;
    boolean cossack = m.key.equals("log.motherRussiaCossack"), works = m.key.equals("log.motherRussiaWorks");
    Piece p = works ? null : piece(m.args[0]);
    GamePiece store = mrStore(side), unit = null; Point at;
    if (store == null) { problem("Mother Russia: v4 shows no Paper Strength Store for " + v4side.get(side)); return; }
    if (cossack || works) { Hex h = (Hex) m.args[1]; int[] q = px(h.c, h.r); at = new Point(q[0], q[1]); }
    else {
      unit = v4.get(p.id) == null ? null : byId(v4.get(p.id));
      if (unit == null) { problem("Mother Russia: no v4 counter for " + p.label()); return; }
      at = unit.getPosition();
    }
    as(side);
    Set<String> before = new HashSet<>(); for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null) before.add(q.getId());
    sendKey(store, "placeMarker"); sendKey(store, "down");
    GamePiece counter = null;
    for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null && !before.contains(q.getId()) && name(q).startsWith("Paper Strength counter")) counter = q;
    if (counter == null) { problem("Mother Russia: v4's Paper Strength Store would not give a counter (" + describeKeys(store) + ", stock " + store.getProperty("stockCnt") + ")"); return; }
    String cid = counter.getId();
    move(Collections.singletonList(counter), map(MAIN), at);
    waitQuiet(500);
    GamePiece still = byId(cid);
    if (cossack || works) {
      String want = cossack ? "Convert to Cossack" : null;
      if (still != null && works) for (KeyCommand k : keys(still)) if (k.getName() != null && k.getName().toLowerCase().contains("fieldworks") && want == null) want = k.getName();
      if (still == null || want == null || keyNamed(still, want) == null) { problem("Mother Russia: v4's counter offers no " + (cossack ? "Cossack" : "field works") + (still == null ? "" : " (" + describeKeys(still) + ")")); return; }
      key(still, want); waitQuiet(500);
      if (cossack) {
        for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null && !before.contains(q.getId()) && name(q).contains("Cossack") && Math.abs(q.getPosition().x - at.x) < 20 && Math.abs(q.getPosition().y - at.y) < 20) {
          v4.put(p.id, q.getId()); shownBlocks.put(p.id, p.blocks); shownHex.put(p.id, p.hex);
        }
        if (!v4.containsKey(p.id)) problem("Mother Russia: no Cossack unit came of v4's counter at " + p.hex);
      }
      return;
    }
    shownBlocks.put(p.id, p.blocks);
    GamePiece now = byId(v4.get(p.id));
    if (now == null || now.getMap() == null) {   // v4 replaces the unit with its stronger counter
      now = null;
      for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null && !before.contains(q.getId()) && !q.getId().equals(cid) && isArmy(q) && Math.abs(q.getPosition().x - at.x) < 5 && Math.abs(q.getPosition().y - at.y) < 5) now = q;
      if (now == null) { problem("Mother Russia: " + p.label() + "'s v4 counter went and none came in its place"); return; }
      v4.put(p.id, now.getId());
    }
    still = byId(cid);
    if (still != null && still.getMap() != null) problem("Mother Russia: v4's Paper Strength counter stayed on " + p.label() + " (" + describeKeys(still) + "), unit now " + now.getProperty("Strength"));
    debug("Mother Russia: " + p.label() + " now " + now.getProperty("Strength") + " in v4, " + p.blocks + " in UE");
  }
  /** The store's counters left after the results (the dice that brought nothing): taken down. */
  void mrClear(Side s) throws Exception {
    if (bridgeSide != null && s != bridgeSide) return;
    GamePiece st = mrStore(s); if (st == null) return;
    as(s);
    for (int k = 0; k < 20; k++) {
      int left; try { left = Integer.parseInt(String.valueOf(st.getProperty("stockCnt")).trim()); } catch (NumberFormatException e) { return; }
      if (left <= 0) return;
      sendKey(st, "down");
    }
  }
  String deferId; Side deferSide;
  /** Is a Guerrilla counter's play, or its defence roll, still to come for the card just played? */
  boolean guerrillaOpen() {
    Decision d = g.decision();
    return d != null && d.kind == Decision.Kind.RESPOND && d.options != null && (d.options.contains("GUERRILLA_ROLL") || (d.options.contains("GUERRILLA") && d.options.contains("PASS")));
  }
  /** The card held on the table for a Guerrilla counter, discarded by the opponent once the counter is settled. */
  void flushDiscard() throws Exception {
    if (deferId == null || guerrillaOpen()) return;
    GamePiece c = byId(deferId); Side s = deferSide; deferId = null;
    if (c == null || c.getMap() == null || keyNamed(c, "Discard") == null) return;
    as(s.other()); key(c, "Discard"); as(s);
    GamePiece left = gaLeft == null ? null : byId(gaLeft); gaLeft = null;
    for (Side who : Side.values()) if (left != null && left.getMap() != null && keyNamed(left, "Discard") != null) { as(who); key(left, "Discard"); waitQuiet(300); left = byId(left.getId()); }
    if (left != null && left.getMap() != null) {   // (its Discard refused once the card has gone: taken off, as its player would)
      final GamePiece gone = left;
      onEdt(() -> { Command rp = new VASSAL.command.RemovePiece(gone); rp.execute(); gm.sendAndLog(rp); return null; });
      waitQuiet(300);
      if (byId(gone.getId()) != null && byId(gone.getId()).getMap() != null) problem("v4's Guerrilla Action counter stayed on the table after its card was discarded");
    }
    as(s);
  }

  void syncOrders(Side actor) throws Exception {
    for (Piece p : g.pieces()) {
      String id = v4.get(p.id); if (id == null || p.gone || theirs(p)) continue;   // (the live bridge: the v4 player orders their own)
      boolean want = p.ordered, shown = shownOrdered.contains(p.id);
      if (want == shown) continue;
      as(p.side);
      GamePiece v = byId(id);
      // a Leader ordered to detach from an unordered unit: Epic v4's "Detach Leader", as its tip says ("Order" on a Leader
      // marks the unit he is with as well: Möckern, 22 Dec 2026)
      Piece with = p.isLeader() ? g.unitAt(p.hex) : null;
      if (want && with != null && !with.ordered && keyNamed(v, "Detach Leader") != null) key(v, "Detach Leader");
      else key(v, "Order");
      if (want && p.march) marchMark(p, v);
      if (want) shownOrdered.add(p.id); else shownOrdered.remove(p.id);
    }
  }
  /** A log line no step above acts on (EpicPlay: the Guerrilla counter played). */
  void otherMsg(Msg m) throws Exception {
    if (isMrResult(m)) { mrPlace(m); return; }
    if (m.key.equals("log.motherRussiaDone") && m.args.length > 0 && m.args[0] instanceof Side) { mrClear((Side) m.args[0]); return; }
    if (m.key.equals("log.guerrillaPlayed") && m.args.length > 1 && m.args[0] instanceof Side) guerrillaPlay((Side) m.args[0], m.args[1]);
  }
  /** A Guerrilla counter played against the active side's card (v4.2.11). */
  void guerrillaPlay(Side sp, Object target) throws Exception {
    if (bridgeSide != null && sp != bridgeSide) return;   // the v4 player plays their own
    if (gaCounter != null && byId(gaCounter.getId()) != null && gaCounter.getMap() != null) return;
    as(sp);
    GamePiece store = null;
    for (GamePiece st : pieces(map(MAIN))) if (name(st).startsWith("Gue") && name(st).endsWith("Store") && v4side.get(sp).equals(String.valueOf(st.getProperty("Side")))) store = st;
    if (store == null) { problem(v4side.get(sp) + " played a Guerrilla counter but v4 shows no Guerilla Action Store for them"); return; }
    Set<String> before = new HashSet<>(); for (GamePiece p : pieces(map(MAIN))) before.add(p.getId());
    if (keyNamed(store, "Play Counter") != null) key(store, "Play Counter"); else stroke(store, 80, 130);
    waitQuiet(400);
    for (GamePiece p : pieces(map(MAIN))) if (!before.contains(p.getId()) && name(p).startsWith("Guerrilla Action") && !(p.getParent() instanceof VASSAL.counters.Deck)) gaCounter = p;
    debug("guerrilla store " + store.getProperty("stockCnt") + " -> " + (gaCounter == null ? "nothing" : "counter at " + gaCounter.getPosition()));
    if (gaCounter == null) { waitQuiet(1500); for (GamePiece p : pieces(map(MAIN))) if (!before.contains(p.getId()) && name(p).startsWith("Guerrilla Action") && !(p.getParent() instanceof VASSAL.counters.Deck)) gaCounter = p; }
    if (gaCounter == null) {
      StringBuilder sb = new StringBuilder();
      for (VASSAL.build.module.Map mm : VASSAL.build.module.Map.getMapList()) for (GamePiece p : pieces(mm)) if (!before.contains(p.getId()) && mm == map(MAIN)) sb.append("NEW ").append(name(p)).append(' ');
      for (VASSAL.build.module.Map mm : VASSAL.build.module.Map.getMapList()) for (GamePiece p : pieces(mm)) if (name(p).toLowerCase().contains("guer"))
        sb.append(mm.getMapName()).append(':').append(name(p)).append(before.contains(p.getId()) ? "" : "(new)").append(" parent=").append(p.getParent() == null ? null : p.getParent().getClass().getSimpleName()).append(" at ").append(p.getPosition().x).append(',').append(p.getPosition().y).append(" zone=").append(p.getProperty("CurrentZone")).append("; ");
      for (GamePiece p : pieces(map(MAIN))) if ("Command".equals(String.valueOf(p.getProperty("Cardtype"))) && "true".equals(String.valueOf(p.getProperty("inBattle"))))
        sb.append(" CARD ").append(name(p)).append(" from=").append(p.getProperty("FromSide")).append(" obscured=").append(p.getProperty("ObscuredToOthers")).append(" zone=").append(p.getProperty("CurrentZone"));
      sb.append(" active=").append(gm.getProperty("gActiveSide")).append(" cNot=").append(store.getProperty("cNot" + gm.getProperty("gActiveSide"))).append(" storezone=").append(store.getProperty("CurrentZone")).append(store.getProperty("CurrentMap"));
      problem(v4side.get(sp) + " played a Guerrilla counter against " + target + " but v4's store would not play one (stock now " + store.getProperty("stockCnt") + ", " + describeKeys(store) + ") " + sb + " chat " + lastChat(3));
    }
  }
  GamePiece gaCounter;
  /** The Guerrilla counter's defence roll, made by the side whose card it targets with the counter's "Roll to Defend";
   *  a counter left after it (the card cancelled) is discarded, as v4's players click it away. */
  void guerrillaRoll(Combat.Roll r) throws Exception {
    if (gaCounter == null || byId(gaCounter.getId()) == null) {
      Object target = null;   // (play and roll in one log line)
      for (Msg m : g.logMsgs()) if (m.key.startsWith("log.guerrilla") && !m.key.equals("log.guerrillaGained") && m.args.length > 1) target = m.args[1];
      guerrillaPlay(r.side.other(), target);
    }
    if (gaCounter == null) for (GamePiece p : pieces(map(MAIN)))   // the v4 player's counter, on the table (the others wait in v4's Guerrilla Action deck)
      if (name(p).startsWith("Guerrilla Action") && !(p.getParent() instanceof VASSAL.counters.Deck) && keyNamed(p, "Roll to Defend") != null) gaCounter = p;
    if (gaCounter == null) { as(r.side); for (Types.Face f : r.faces) rng.queue.add(face(f)); dice(r.faces.size()); checkSteered("the Guerrilla defence roll " + r.faces); return; }
    as(r.side);
    for (Types.Face f : r.faces) rng.queue.add(face(f));
    if (keyNamed(gaCounter, "Roll to Defend") != null) key(gaCounter, "Roll to Defend"); else stroke(gaCounter, 82, 520);
    waitQuiet(500);
    checkSteered("the Guerrilla defence roll " + r.faces);
    GamePiece still = byId(gaCounter.getId());
    for (Side who : new Side[] { r.side, r.side.other() }) {
      if (still == null || still.getMap() == null) break;
      as(who); if (keyNamed(still, "Discard") != null) { key(still, "Discard"); waitQuiet(300); }
      still = byId(gaCounter.getId());
    }
    as(r.side);
    if (still != null && still.getMap() != null) gaLeft = still.getId();   // (the card cancelled: the counter goes with it, below)
    gaCounter = null;
  }
  String gaLeft;
  /** Did this side's Scout just take a Guerrilla counter in place of its two-card draw (the Spanish rule)? */
  boolean guerrillaTaken(Side s) {
    List<Msg> ms = g.logMsgs();
    for (int i = ms.size() - 1; i >= 0 && i >= ms.size() - 8; i--) if (ms.get(i).key.equals("log.guerrillaGained") && ms.get(i).args.length > 0 && ms.get(i).args[0] == s) return true;
    return false;
  }
  /** A Scout's Guerrilla counter (v4.2.11): the Scout's own "Spanish Army: Draw Guerilla Action Counter", which draws
   *  one Command card (steered to UE's) and adds a counter to the side's Guerilla Action Store. */
  void scoutGuerrilla(Side s, Card drawn, List<Tactician> tacGained) throws Exception {
    steerDraw(Collections.singletonList(drawn.title));
    if (!tacGained.isEmpty()) steerDraw(tacDeck, tacNames(tacGained));
    press(handMap(s), "Spanish Army: Draw Guerilla Action Counter");   // (draws the one card, adds a counter to the store)
    waitQuiet(1000);
    checkSteered("the Scout's Guerrilla draw of " + v4side.get(s));
  }
  static AbstractButton findMatch(Container c, String re) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && x.isShowing()) {
        String t = String.valueOf(((AbstractButton) x).getText()) + " " + ((AbstractButton) x).getToolTipText();
        if (t.replaceAll("<[^>]*>", "").matches(re)) return (AbstractButton) x;
      }
      if (x instanceof Container) { AbstractButton b = findMatch((Container) x, re); if (b != null) return b; }
    }
    return null;
  }
  /** The buttons a map's window shows, text / tooltip, for a problem line. */
  static String buttons(VASSAL.build.module.Map m) {
    StringBuilder sb = new StringBuilder();
    java.util.function.Consumer<Container>[] walk = new java.util.function.Consumer[1];
    walk[0] = c -> { for (Component x : c.getComponents()) { if (x instanceof AbstractButton) sb.append('[').append(String.valueOf(((AbstractButton) x).getText()).replaceAll("<[^>]*>", "")).append(" / ").append(String.valueOf(((AbstractButton) x).getToolTipText()).replaceAll("<[^>]*>", "")).append("] "); if (x instanceof Container) walk[0].accept((Container) x); } };
    if (m != null && m.getToolBar() != null) walk[0].accept(m.getToolBar());
    return sb.toString();
  }
  /** A unit ordered by an Epic March Move: v4.2.11 has no March Move (EpicPlay marks it). */
  void marchMark(Piece p, GamePiece v) throws Exception {}

  int lastAttacker = -1;
  void markers(Side actor, Action act) throws Exception {
    int aid = act.type == Action.Type.BONUS_ATTACK ? lastAttacker : act.intArg(0);
    String hex = act.type == Action.Type.BONUS_ATTACK ? act.arg(0) : act.arg(1);
    lastAttacker = aid;
    Piece atk = null; for (Piece p : g.pieces()) if (p.id == aid) atk = p;
    String[] h = hex.split(","); int[] tp = px(Integer.parseInt(h[0]), Integer.parseInt(h[1]));
    if (atk == null || v4.get(atk.id) == null) { problem("no attacker for " + act.args); return; }
    as(actor);
    Hex ah = shownHex.get(atk.id); int[] ap = px(ah.c, ah.r);
    List<GamePiece> ms = new ArrayList<>(); for (GamePiece p : pieces(map(MAIN))) if (name(p).equals("Attacker") || name(p).equals("Target")) ms.add(p);
    debug("markers: " + describe(ms));
    GamePiece a = marker("Attacker"), t = marker("Target");
    if (a == null) a = freshMarker("Attacker", attackerY);
    if (t == null) t = freshMarker("Target", targetY);
    if (a == null || t == null) { problem("v4's Attacker or Target counter is missing"); return; }
    Point tAt = t.getPosition();
    if (Math.abs(tAt.x - ap[0]) < 5 && Math.abs(tAt.y - ap[1]) < 5) {   // a Bonus Attack from the hex just taken, where the Target counter still lies: it moves on first
      move(Collections.singletonList(t), map(MAIN), new Point(tp[0], tp[1]));
      move(Collections.singletonList(a), map(MAIN), new Point(ap[0], ap[1]));
    } else {
      move(Collections.singletonList(a), map(MAIN), new Point(ap[0], ap[1]));
      move(Collections.singletonList(t), map(MAIN), new Point(tp[0], tp[1]));
    }
    // Combined Arms (Grand Battery): each artillery unit added to the attack with v4's own "Add to Attack" (its log line
    // "... adds <unit> to Combined Arms attack")
    if (act.type == Action.Type.ATTACK) for (int i = 2; i < act.args.size(); i++) {
      String v = v4.get(Integer.parseInt(act.arg(i)));
      GamePiece art = v == null ? null : byId(v);
      if (art == null || keyNamed(art, "Add to Attack") == null) { problem("v4 cannot add the Combined Arms artillery of " + act.args); continue; }
      key(art, "Add to Attack");
    }
    if (DEBUG) for (GamePiece p : pieces(map(MAIN))) if (isArmy(p) && Math.abs(p.getPosition().x - tp[0]) < 5 && Math.abs(p.getPosition().y - tp[1]) < 5) debug("target " + name(p) + " MarkerLevel=" + p.getProperty("MarkerLevel") + " gTargetLoc=" + gm.getProperty("gTargetLoc") + " gAttackClass=" + gm.getProperty("gAttackClass"));
  }
  /** The Target counter on a unit (Short Supply's), as a v4 player names it. */
  void targetOn(Side actor, int id) throws Exception {
    Hex h = shownHex.get(id); if (h == null) { Piece q = g.piece(id); h = q.hex; } if (h == null) return;
    as(actor);
    GamePiece t = marker("Target"); if (t == null) t = freshMarker("Target", targetY);
    if (t == null) { problem("v4's Target counter is missing"); return; }
    int[] tp = px(h.c, h.r);
    move(Collections.singletonList(t), map(MAIN), new Point(tp[0], tp[1]));
  }
  /**
   * A new Attacker or Target counter from v4's palette, put at its home on the table, as a v4 player drags one out when
   * v4 itself took it away (its Leader Casualty Check after the target unit was eliminated removes the Target counter).
   */
  GamePiece freshMarker(String n, int y) throws Exception {
    for (VASSAL.build.widget.PieceSlot x : gm.getAllDescendantComponentsOf(VASSAL.build.widget.PieceSlot.class)) {
      if (!n.equals(x.getConfigureName()) || x.getPiece() == null) continue;
      GamePiece np = PieceCloner.getInstance().clonePiece(x.getPiece());
      onEdt(() -> { send(map(MAIN).placeOrMerge(np, new Point(markerX, y))); return null; });
      debug("a fresh " + n + " counter from v4's palette");
      return np;
    }
    return null;
  }
  /** The Attacker or Target counter: the one at its home on the table if any, else any. */
  GamePiece marker(String n) {
    GamePiece any = null;
    for (GamePiece p : pieces(map(MAIN))) if (name(p).equals(n)) { if (p.getPosition().x == markerX) return p; any = p; }
    return any;
  }

  void roll(Combat.Roll r) throws Exception {
    as(r.side);
    int n = r.faces.size();
    if (r.title != null && r.title.key.equals("roll.leaderCheck")) {   // v4's Combat Tools > Leader Check rolls for the exposed leader
      hitsTaken(r.targetId);
      for (Types.Face f : r.faces) rng.queue.add(face(f));
      leaderCheck(r);
      checkSteered("the Leader Check " + r.faces);
      return;
    }
    if (r.title != null && r.title.key.equals("roll.motherRussia")) { mrRoll(r); return; }
    if (r.title != null && r.title.key.equals("roll.guerrilla")) {
      if (bridgeSide != null && r.side != bridgeSide) { gaCounter = null; return; }   // the v4 player rolls their own
      guerrillaRoll(r); return;
    }
    if (n < 1 || n > 16) { problem("a roll of " + n + " dice (v4 rolls 16 at most)"); return; }
    for (Types.Face f : r.faces) rng.queue.add(face(f));
    dice(n);
    checkSteered("the roll " + r.faces);
  }

  /** The live bridge: a Leader Check on the other player's leader waits until they have taken their hits in its hex in
   *  v4, as a v4 player waits before rolling it (each player takes their own hits: Mark, 21 Dec 2026). */
  static final long HITS_WAIT_MS = Long.getLong("v4room.hitsWaitMs", 120000);
  void hitsTaken(int leaderId) throws Exception {
    Piece l = null; for (Piece q : g.pieces()) if (q.id == leaderId) l = q;
    if (!theirs(l) || v4.get(leaderId) == null) return;
    final Piece leader = l;
    long until = System.currentTimeMillis() + HITS_WAIT_MS;
    while (System.currentTimeMillis() < until) {
      Boolean ok = (Boolean) onEdt(() -> {
        GamePiece lv = byId(v4.get(leader.id));
        if (lv == null || lv.getMap() == null) return true;
        Point at = lv.getPosition();
        for (Piece q : g.pieces()) {
          if (q.id == leader.id || q.side != leader.side || v4.get(q.id) == null) continue;
          GamePiece v = byId(v4.get(q.id));
          if (v == null || v.getMap() != lv.getMap() || Math.abs(v.getPosition().x - at.x) > 5 || Math.abs(v.getPosition().y - at.y) > 5) continue;
          if (q.gone || q.hex == null) return false;   // still on v4's board, eliminated in UE
          Object st = v.getProperty("Strength");
          if (st != null && !String.valueOf(q.blocks).equals(String.valueOf(st))) return false;
        }
        return true;
      });
      if (Boolean.TRUE.equals(ok)) return;
      Thread.sleep(250);
    }
    debug("the Leader Check went ahead without the other player's hits");
  }
  /** The live bridge: where the other player's units stood before this player's step (an eliminated unit's hex). */
  final Map<Integer, Hex> theirHex = new HashMap<>();
  void noteTheirHexes() { for (Piece q : g.pieces()) if (theirs(q) && q.hex != null && !q.gone) theirHex.put(q.id, q.hex); }
  /** The live bridge: the other player's units whose hits from this player's dice they have not yet taken in v4 (the
   *  owner removes the blocks, which keeps the players in step: Mark, 21 Dec 2026). */
  int hitsPending() throws Exception {
    return (Integer) onEdt(() -> {
      int n = 0;
      for (Piece q : g.pieces()) {
        if (!theirs(q) || q.isLeader() || v4.get(q.id) == null) continue;
        GamePiece v = byId(v4.get(q.id));
        if (v == null || v.getMap() != map(MAIN)) continue;
        if (q.gone || q.hex == null) {
          Hex was = theirHex.get(q.id); if (was == null) continue;
          int[] at = px(was.c, was.r); Point vp = v.getPosition();
          if (Math.abs(vp.x - at[0]) < 5 && Math.abs(vp.y - at[1]) < 5) n++;
          continue;
        }
        Object st = v.getProperty("Strength");
        try { if (st != null && Integer.parseInt(String.valueOf(st).trim()) > q.blocks) n++; } catch (NumberFormatException ignored) { }
      }
      return n;
    });
  }
  /** The live bridge, Back: what this player keeps of the board as shown in v4, before one of the UE player's steps. */
  Object[] snapshot() {
    return new Object[] { new HashMap<>(shownHex), new HashMap<>(shownBlocks), new HashSet<>(shownGone), new HashSet<>(shownOrdered), new HashMap<>(theirHex), turnCard, lastAttacker };
  }
  /** The live bridge, Back: the UE player's step taken back in v4 (its own commands undone there): the game without it,
   *  and the board as v4 showed it before the step. */
  @SuppressWarnings("unchecked")
  void restore(Object[] s, Game back) {
    g = back;
    shownHex.clear(); shownHex.putAll((Map<Integer, Hex>) s[0]);
    shownBlocks.clear(); shownBlocks.putAll((Map<Integer, Integer>) s[1]);
    shownGone.clear(); shownGone.addAll((Set<Integer>) s[2]);
    shownOrdered.clear(); shownOrdered.addAll((Set<Integer>) s[3]);
    theirHex.clear(); theirHex.putAll((Map<Integer, Hex>) s[4]);
    turnCard = (Card) s[5]; lastAttacker = (Integer) s[6];
    seen();
  }
  /** The live bridge: the UE player's answer to the v4 player's attack (First Strike, a square, a Tactician card), done
   *  in v4 as far as it is this player's own: its card played and its own dice rolled (a First Strike's, a square's),
   *  as a player answers at the table. The attack's dice are the v4 player's, rolled in v4 (before the answer or after
   *  it): the step comes back from the room's log with them, so this player's game is left as it was. Returns the
   *  answer as made here, with its own dice (refused: an exception). */
  Action answerOnly(Action act) throws Exception { return answerOnly(act, null); }
  /** The dice the last answerOnly rolled in v4 (its own side's), in order. */
  final List<Types.Face> answerFaces = new ArrayList<>();
  /** Tests (harness/V4Opp): a roll of the mirrored step not rolled in v4 (it was rolled there already). */
  java.util.function.Predicate<Combat.Roll> skipRoll;
  /** roller: whose dice are rolled in v4 (null: the side that answers). */
  Action answerOnly(Action act, Side roller) throws Exception {
    Game real = g; int ms = msgSeen, rs = rollSeen, st = step;
    Game c = Game.replay(g.scenario, g.encodedHistory(), new java.security.SecureRandom());
    Side who = c.decision() == null ? bridgeSide : c.decision().side;
    Map<Side, List<Card>> handsBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) handsBefore.put(s, new ArrayList<>(c.hand(s)));
    Map<Side, List<Tactician>> tacBefore = new EnumMap<>(Side.class); for (Side s : Side.values()) tacBefore.put(s, new ArrayList<>(c.tacticianHand(s)));
    int r0 = c.rolls.size();
    c.apply(act);
    g = c; step = c.historySize() - 1;
    try {
      String r = String.valueOf(act.arg(0));
      if (r.equals("FIRST_STRIKE") || r.equals("SQUARE")) handChanges(Collections.singletonMap(who, handsBefore.get(who)), act);
      if (r.startsWith("TAC:")) playTacsNow(tacBefore);
      // its own dice: the step's rolls of this side, up to the first of the other side's (the attack's own)
      Side by = roller == null ? who : roller; answerFaces.clear();
      for (int i = r0; i < c.rolls.size(); i++) { Combat.Roll x = c.rolls.get(i); if (x.side != by) break; roll(x); answerFaces.addAll(x.faces); }
      waitQuiet(300);
      // First Strike's replacement, drawn now from v4's deck as the card goes (as a v4 player does, and before the v4
      // player's End Turn deals theirs: the order the Rules give, a replacement before the opponent's draw; the reading
      // gives the UE game the card the log shows: the bridge test, 25 Dec 2026)
      if (r.equals("FIRST_STRIKE")) { as(who); showHand(who); press(handMap(who), drawOneText()); waitQuiet(500); }
    } finally { g = real; msgSeen = ms; rollSeen = rs; step = st; }
    List<String> h = c.encodedHistory();
    return Action.decode(h.get(h.size() - 1));
  }
  /** v4's Leader Check (its Combat Tools menu item). */
  void leaderCheck(Combat.Roll r) throws Exception { pressText("Leader Check"); }

  /** v4's dice buttons: the toolbar's for 1 to 8, the 7+ menu's beyond. */
  void dice(int n) throws Exception {
    if (n <= 8) pressTool(n == 1 ? "1 die" : n + " dice");
    else rollMany(n);
  }
  /** 9 to 16 dice: v4's own "x9"... command under the toolbar's 7+ menu (its Ctrl+9 for nine), run as that menu runs it. */
  void rollMany(int n) throws Exception {
    VASSAL.build.module.map.MassKeyCommand pick = null;
    for (VASSAL.build.module.map.MassKeyCommand k : gm.getAllDescendantComponentsOf(VASSAL.build.module.map.MassKeyCommand.class))
      if ((n + "d").equals(k.getConfigureName()) && (pick == null || k instanceof VASSAL.build.module.GlobalKeyCommand)) pick = k;
    if (pick == null) { problem("v4 has no command for " + n + " dice"); return; }
    final VASSAL.build.module.map.MassKeyCommand k = pick;
    onEdt(() -> { k.apply(); return null; });
  }
  /** A scenario's reinforcement timeline (MD15's Prussians): v4's counter on the board, raised with its Increase button. */
  void timeline(Side s, int add) throws Exception {
    if (add <= 0) return;
    GamePiece c = null; for (GamePiece p : pieces(map(MAIN))) if (keyNamed(p, "Reset Counter") != null) c = p;
    if (c == null) { debug("no reinforcement counter on v4's board"); return; }
    as(s);
    final GamePiece cc = c;
    for (int i = 0; i < add; i++) onEdt(() -> { send(cc.keyEvent(KeyStroke.getKeyStroke(81, 130))); return null; });
  }

  /** The defender says how many flags it ignores (v4's "ignore N flag(s)", a chat-only command). */
  void ignoreFlags(Piece p, int n) throws Exception {
    if (p == null || n < 1 || n > 6) return;
    if (bridgeSide != null && p.side != bridgeSide) return;   // the live bridge: the v4 player's unit stayed put, which says it in v4
    as(p.side);
    VASSAL.build.module.map.MassKeyCommand hit = null;
    for (VASSAL.build.module.map.MassKeyCommand k : gm.getAllDescendantComponentsOf(VASSAL.build.module.map.MassKeyCommand.class))
      if ("Ignore flags (chat only)".equals(k.getConfigureName()) && String.valueOf(k.getAttributeValueString("reportFormat")).contains("<b>" + n + "</b>")) hit = k;
    if (hit == null) { problem("v4 has no \"ignore " + n + " flags\""); return; }
    final VASSAL.build.module.map.MassKeyCommand k = hit;
    onEdt(() -> { k.apply(); return null; });
  }

  /** The live bridge: a piece of the v4 player's, which they handle themselves on v4's board (their hits, retreats and
   *  losses: Mark, 21 Dec 2026, "I would leave it to the v4 player to move their own pieces … as is applying their own
   *  hits"); the hidden player only notes what UE's game shows for it. */
  boolean theirs(Piece p) { return bridgeSide != null && p != null && p.side != bridgeSide; }

  void hits(Piece p, int n) throws Exception {
    if (p == null || v4.get(p.id) == null) { problem("hits on a piece v4 does not have"); return; }
    if (theirs(p)) { int left = Math.max(0, shownBlocks.getOrDefault(p.id, 1) - n); shownBlocks.put(p.id, left); if (left == 0) shownGone.add(p.id); return; }
    as(p.side);
    for (int i = 0; i < n; i++) {
      GamePiece v = byId(v4.get(p.id));
      int left = shownBlocks.getOrDefault(p.id, 1);
      if (left <= 0) break;
      key(v, p.isLeader() ? "Leader Hit" : "Take Hit");
      shownBlocks.put(p.id, left - 1);
      if (left - 1 == 0) shownGone.add(p.id);
    }
  }

  void retreat(Piece p, Hex to) throws Exception {
    if (p == null || v4.get(p.id) == null) return;
    Hex from = shownHex.get(p.id);
    if (from == null || from.equals(to)) return;
    if (theirs(p)) { shownHex.put(p.id, to); return; }
    as(p.side);
    List<Integer> group = new ArrayList<>(); group.add(p.id);
    for (Piece q : g.pieces()) if (q != p && q.isLeader() && q.side == p.side && from.equals(shownHex.get(q.id)) && to.equals(q.hex) && !shownGone.contains(q.id)) group.add(q.id);
    moveUe(group, to);
  }

  /** A unit leaves a Garrison as it steps out of a building (GMT): v4's own "Garrison Marker" command on the unit, used
   *  while it still stands in the hex (the UE game asks after the move, so syncBoard held the move back), places the
   *  nation's Garrison marker from v4's Markers palette there. */
  void garrison(Piece u, Hex at) throws Exception {
    Piece gar = null;
    for (Piece q : g.pieces()) if (!q.gone && at.equals(q.hex) && q.type != null && q.type.is(Types.Trait.GARRISON) && (!v4.containsKey(q.id) || byId(v4.get(q.id)) == null)) gar = q;   // (a v4 marker taken back by a Back leaves its id behind)
    if (u == null || gar == null || v4.get(u.id) == null) {
      StringBuilder at2 = new StringBuilder(); for (Piece q : g.pieces()) if (at.equals(q.hex)) at2.append(" #" + q.id + (q.gone ? " gone" : "") + (q.type == null ? "" : " " + q.type.code) + (v4.containsKey(q.id) ? " mapped@" + shownHex.get(q.id) : ""));
      problem("a Garrison v4 cannot place (no unit or Garrison): unit " + (u == null ? "none" : "#" + u.id + (v4.get(u.id) == null ? " unmapped" : "")) + ", at " + at + ":" + at2);
      return;
    }
    if (!at.equals(shownHex.get(u.id))) { problem(u.label() + " left " + at + " in v4 before its Garrison was placed"); return; }
    Set<String> before = new HashSet<>(); for (GamePiece v : pieces(map(MAIN))) before.add(v.getId());
    as(u.side);
    key(byId(v4.get(u.id)), "Garrison Marker");
    int[] px = px(at.c, at.r);
    GamePiece marker = null;
    for (GamePiece v : pieces(map(MAIN))) {
      if (before.contains(v.getId()) || !name(v).contains("Garrison")) continue;
      Point p = v.getPosition(); if (Math.abs(p.x - px[0]) < 30 && Math.abs(p.y - px[1]) < 30) marker = v;
    }
    if (marker == null) { problem("v4 placed no Garrison marker for " + u.label()); return; }
    v4.put(gar.id, marker.getId()); shownHex.put(gar.id, at); shownBlocks.put(gar.id, 1);
  }

  /** A unit moves into a hex its own Garrison holds and relieves it: the marker leaves the board (v4's Delete where the
   *  module offers it in play, else its Take Hit, which removes it). */
  void relieved(Hex at) throws Exception {
    for (Piece q : g.pieces()) {
      if (!q.gone || q.type == null || !q.type.is(Types.Trait.GARRISON) || shownGone.contains(q.id) || !at.equals(shownHex.get(q.id)) || v4.get(q.id) == null) continue;
      GamePiece v = byId(v4.get(q.id));
      as(q.side);
      key(v, keyNamed(v, "Delete") != null ? "Delete" : "Take Hit");
      shownBlocks.put(q.id, 0); shownGone.add(q.id);
    }
  }
  /** The unit (and whatever stands with it) that the UE game will ask about leaving a Garrison: held in its hex for now. */
  Hex garrisonAsked() {
    Decision d = g.decision();
    if (d == null || d.msg == null || !"prompt.garrison".equals(d.msg.key) || d.hexes.isEmpty()) return null;
    return d.hexes.get(0);
  }

  void moveUe(List<Integer> ids, Hex to) throws Exception {
    List<GamePiece> l = new ArrayList<>(); for (int id : ids) l.add(byId(v4.get(id)));
    int[] px = px(to.c, to.r);
    move(l, map(MAIN), new Point(px[0], px[1]));
    for (int id : ids) shownHex.put(id, to);
  }

  /** Moves, arrivals and losses the action made that the steps above did not show. */
  void syncBoard(Side actor) throws Exception {
    // arrivals
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null || v4.containsKey(p.id) || theirs(p)) continue;   // the other player brings on their own
      if (p.type != null && p.type.is(Types.Trait.GARRISON)) { if (garrisonMissed.add(p.id)) { StringBuilder had = new StringBuilder(); for (Piece q : g.pieces()) if (q.type != null && q.type.is(Types.Trait.GARRISON)) had.append(" #" + q.id + "@" + q.hex + (q.gone ? " gone" : "") + (v4.containsKey(q.id) ? " mapped@" + shownHex.get(q.id) : "")); problem("no v4 Garrison marker for the " + p.label() + " at " + p.hex + " (#" + p.id + "; Garrisons:" + had + ")"); } continue; }
      GamePiece v = arrival(p);
      if (v == null) { problem("no v4 counter for the arriving " + p.label()); continue; }
      v4.put(p.id, v.getId()); shownBlocks.put(p.id, p.blocks);
      as(p.side);
      int[] px = px(p.hex.c, p.hex.r);
      move(Collections.singletonList(v), map(MAIN), new Point(px[0], px[1]));
      if (v.getId() != null) v4.put(p.id, v.getId());   // (a counter new from the palette has its id once placed)
      shownHex.put(p.id, p.hex);
      Object st = v.getProperty("Strength");
      if (!p.isLeader() && st != null && !String.valueOf(p.blocks).equals(String.valueOf(st))) problem(p.label() + " arrives with " + p.blocks + " blocks, v4's counter has " + st);
    }
    // losses not logged as such (overrides, leaders)
    for (Piece p : g.pieces()) {
      if (!v4.containsKey(p.id) || shownGone.contains(p.id)) continue;
      int shown = shownBlocks.getOrDefault(p.id, p.blocks);
      int want = p.gone ? 0 : p.blocks;
      if (theirs(p)) { if (want != shown) { shownBlocks.put(p.id, want); if (want == 0) shownGone.add(p.id); } continue; }
      if (p.gone && p.exited && !p.isLeader() && exitBanners.getOrDefault(p.side, 0) > 0) { exitBanners.merge(p.side, -1, Integer::sum); offBoard(p); continue; }
      if (p.gone && (p.exited || p.hex != null && !p.isLeader() && p.blocks > 0)) { problem(p.label() + " left the battlefield (not driven yet)"); shownGone.add(p.id); continue; }
      if (want < shown) hits(p, shown - want);
      else if (want > shown) { as(p.side); for (int i = shown; i < want; i++) key(byId(v4.get(p.id)), "Recover Hit"); shownBlocks.put(p.id, want); }
    }
    // moves: each group of pieces that went from one hex to another together
    Hex held = garrisonAsked();
    Map<String, List<Integer>> groups = new LinkedHashMap<>();
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null || !v4.containsKey(p.id) || shownGone.contains(p.id)) continue;
      Hex from = shownHex.get(p.id);
      if (p.hex.equals(from)) continue;
      if (theirs(p)) { shownHex.put(p.id, p.hex); continue; }
      if (from != null && from.equals(held) && p.side == g.decision().side) continue;   // its Garrison choice comes first
      groups.computeIfAbsent(p.side + "|" + from + "|" + p.hex, k -> new ArrayList<>()).add(p.id);
    }
    for (List<Integer> ids : groups.values()) {
      Piece p = null; for (Piece q : g.pieces()) if (q.id == ids.get(0)) p = q;
      as(p.side);
      ids.sort(Comparator.comparing(id -> { for (Piece q : g.pieces()) if (q.id == id) return q.isLeader() ? 1 : 0; return 0; }));
      moveUe(ids, p.hex);
    }
  }

  Card turnCard;   // the Command card played this turn
  /** The two cards of a Scout's choice, while it is open (taken before the step that answers it). */
  List<Card> scoutPair;
  List<Card> scoutPair() { Decision d = g.decision(); return d != null && d.kind == Decision.Kind.CHOOSE_CARD && d.cards.size() == 2 && !(d.msg != null && "prompt.caCopy".equals(d.msg.key)) ? new ArrayList<>(d.cards) : null; }
  static List<Card> minus(List<Card> a, List<Card> b) { List<Card> l = new ArrayList<>(a); for (Card c : b) l.remove(c); return l; }

  /** The turn's end: v4's End Turn buttons, drawing the cards the UE game drew (Scout: two to the table, one kept; Élan:
   *  v4's Élan End Turn, which reshuffles); the other side draws for a First Strike it played. */
  void endTurn(Side s, Map<Side, List<Card>> before, List<Card> discardBefore, Action act, Map<Side, List<Tactician>> tacBefore) throws Exception {
    List<Card> gained = minus(g.hand(s), before.get(s));
    List<Tactician> tacGained = tacMissing(s);
    as(s);
    showHand(s);
    String tc = turnCard == null ? "" : norm(turnCard.title);
    if (tc.startsWith("scout") && gained.size() == 1 && guerrillaTaken(s)) {
      scoutGuerrilla(s, gained.get(0), tacGained);
    } else if (tc.startsWith("scout") && gained.size() == 1) {
      // the two cards come from the Scout's choice itself: the discard pile can't tell them apart from the played card when
      // both are the same card (two Scout Center cards), or when the played card was discarded at an earlier step (End
      // turn (draw), boardgame pace)
      List<Card> other;
      if (scoutPair != null && scoutPair.contains(gained.get(0))) { other = new ArrayList<>(scoutPair); other.remove(gained.get(0)); }
      else { other = minus(g.discardPile(), discardBefore); if (discardBefore.size() < g.discardPile().size() - 1) other.remove(turnCard); }
      List<String> two = new ArrayList<>(names(gained)); if (other.size() == 1) two.add(other.get(0).title);
      else problem("the Scout's other card is not in the UE discard pile (" + other + ")");
      for (String n : two) steerDraw(Collections.singletonList(n));
      if (!tacGained.isEmpty()) steerDraw(tacDeck, tacNames(tacGained));   // v4's Scout also draws the card's Tactician card
      press(handMap(s), "Standard Action: Draw 2, Choose 1");
      scoutChoose(s, gained.get(0));   // v4 deals the Scout's Tactician card once the Command card is chosen
      checkSteered("the Scout draw of " + v4side.get(s));
    } else if (tc.equals("lan") || tc.equals("elan")) {
      if (gained.size() == 1) steerDraw(names(gained)); else problem("Élan's turn end drew " + gained);
      // (the Tactician deck: v4's Élan macro deals the presser's own card first, then the other side's: "Elan...as French"
      // drawMyFrench, dealToAllies; the card test, 29 Dec 2026)
      // (as one stream: Élan's reshuffle of the Tactician discards comes between the button and its draws)
      List<String> elanTac = new ArrayList<>();
      for (Side x : new Side[] { s, s.other() }) for (Tactician t : x == s ? tacGained : tacMissing(x)) elanTac.add(t.title);
      if (!elanTac.isEmpty()) steerStream(tacDeck, elanTac);
      press(handMap(s), "Confirm Élan End Turn");
      // (Élan reshuffles the discards into the deck as it draws: the deck grows, so the draw can't be counted; the hand says)
      if (handIs(s)) { rng.side.clear(); rng.sideSize.clear(); }
      checkStreams("the Élan turn end of " + v4side.get(s)); checkSteered("the Élan turn end of " + v4side.get(s));
    } else if (gained.size() == 1 && tacGained.size() == 1) {   // a card that draws a Tactician card: v4's own End Turn for it
      steerDraw(names(gained)); steerDraw(tacDeck, tacNames(tacGained));
      press(handMap(s), "End Turn: Draw Command & Tactician Cards");
      checkSteered("the turn-end draws of " + v4side.get(s));
    } else if (gained.size() == 1) {
      steerDraw(names(gained));
      press(handMap(s), "End Turn: Draw Command Card");
      checkSteered("the turn-end draw of " + v4side.get(s));
    } else {
      problem(v4side.get(s) + " ended the turn drawing " + gained + " (not driven yet)");
      press(handMap(s), "End Turn Only");
    }
    // the other side's draws: a First Strike's replacement
    Side o = s.other(); List<Card> og = minus(g.hand(o), before.get(o));
    if (bridgeSide == null || o == bridgeSide) for (Card c : og) { as(o); showHand(o); steerDraw(Collections.singletonList(c.title)); press(handMap(o), "Draw Command Card x1"); checkSteered("the draw of " + v4side.get(o)); }
    tacticianDrawsLeft(tacBefore);
    turnCard = null;
    shownOrdered.clear();
    checkBoard("the end of " + v4side.get(s) + "'s turn " + g.turnNumber());
    checkHands();
  }

  /** Scout: the player clicks the card to keep among the two on the table. */
  void scoutChoose(Side s, Card keep) throws Exception {
    List<GamePiece> onTable = new ArrayList<>();
    for (GamePiece p : pieces(map(MAIN))) if (!(p.getParent() instanceof Deck) && Math.abs(p.getPosition().y - 284) < 3 && keyNamed(p, "Take to Hand") != null) onTable.add(p);
    GamePiece pick = null, other = null;
    for (GamePiece p : onTable) if (pick == null && norm(name(p)).equals(norm(keep.title))) pick = p; else if (keyNamed(p, "Discard") != null) other = p;
    if (pick == null) { problem("the kept Scout card " + keep.title + " is not on v4's table (" + describe(onTable) + ")"); return; }
    as(s);
    key(pick, "Take to Hand");
    if (other != null && !(byId(other.getId()).getParent() instanceof Deck) && keyNamed(byId(other.getId()), "Discard") != null && Math.abs(byId(other.getId()).getPosition().y - 284) < 3) key(byId(other.getId()), "Discard");
  }

  /** Cards that left or came into a hand in the middle of a turn: First Strike played, a card set on the Square Track. */
  void handChanges(Map<Side, List<Card>> before, Action act) throws Exception {
    for (Side s : before.keySet()) {
      List<Card> lost = minus(before.get(s), g.hand(s)), gained = minus(g.hand(s), before.get(s));
      if (act.type == Action.Type.PLAY_CARD && !"RACK".equals(act.arg(1)) && s == g.stepActor(step)) lost.remove(turnCard);
      String resp = act.type == Action.Type.RESPOND ? String.valueOf(act.arg(0)) : "";
      for (Card c : lost) {
        if (resp.equals("FIRST_STRIKE")) firstStrike(s, c);
        else if (resp.equals("SQUARE")) square(s, c);
        else if (!lostOther(s, c, act)) problem(v4side.get(s) + " lost " + c.title + " in the middle of a turn (" + act.type + " " + act.args + ", not driven yet)");
      }
      // cards coming back (a square's card after UnSquare) are checked with the hands at the turn's end
    }
  }

  /** A card lost from a hand some other way (a scenario rule): driven by a module that knows how, else false. */
  boolean lostOther(Side s, Card c, Action act) throws Exception { return false; }

  void firstStrike(Side s, Card c) throws Exception {
    as(s);
    GamePiece card = cardIn(handMap(s), c);
    if (card == null) { problem("no " + c.title + " in v4's " + v4side.get(s) + " Hand"); return; }
    debug("first strike keys: " + describeKeys(card));
    key(card, "Play");
    GamePiece played = byId(card.getId());
    debug("first strike played to " + (played.getMap() == null ? "?" : played.getMap().getMapName()) + " " + played.getPosition() + " gActiveSide=" + gm.getProperty("gActiveSide"));
    as(s.other());
    if (keyNamed(played, "Discard") != null) key(played, "Discard"); else problem("the played " + c.title + " has no Discard");
  }

  static int count(List<Card> l, Card c) { int n = 0; for (Card x : l) if (x == c) n++; return n; }
  /** A square's card back in its owner's hand without UnSquare: v4 returns it itself when it eliminates the unit; any other
   *  way (none seen yet), it is dragged from the Square Track as a v4 player would. Either way it is no draw. */
  void squareBack(Side s, Card c) throws Exception {
    GamePiece card = null;
    for (GamePiece p : pieces(map(MAIN))) if (norm(name(p)).equals(norm(c.title)) && String.valueOf(p.getProperty("CurrentZone")).contains("Square")) card = p;
    if (card == null) { debug(c.title + ": v4 took it back to the hand itself"); return; }   // v4's own elimination of a squared unit returns its card
    as(s); showHand(s);
    int x = 84, y = 116;
    for (GamePiece p : pieces(handMap(s))) if (!isTactician(p)) { Point at = p.getPosition(); if (at.x + 85 > x) { x = at.x + 85; y = at.y; } }
    move(Collections.singletonList(card), handMap(s), new Point(x, y));
  }
  /** v4's hand window Square button: a random card from the hand goes onto the Square Track (steered to UE's card). */
  void square(Side s, Card c) throws Exception {
    as(s); showHand(s);
    steerDraw(v4side.get(s) + " shuffle", Collections.singletonList(c.title));
    pressTip(handMap(s), "Put a random Command Card on the Square Track");
    checkSteered("the square card of " + v4side.get(s));
  }

  // ====================================================================================================================
  // checks: the v4 board against the UE game

  /** Rejoining a room: where the room's v4 board and the UE game differ, in words (no hex references). */
  List<String> rejoinDiffs() {
    List<String> l = new ArrayList<>();
    for (Piece p : g.pieces()) {
      String id = v4.get(p.id);
      boolean onBoard = !p.gone && p.hex != null;
      if (id == null) { if (onBoard) l.add("the " + p.label() + " has no counter on the room's battlefield"); continue; }
      GamePiece v = byId(id);
      if (v == null || v.getMap() != map(MAIN)) { if (onBoard) l.add("the " + p.label() + " is not on the room's battlefield"); continue; }
      if (!onBoard) continue;
      int[] want = px(p.hex.c, p.hex.r); Point at = v.getPosition();
      if (Math.abs(at.x - want[0]) > 5 || Math.abs(at.y - want[1]) > 5) { l.add("the " + p.label() + " stands elsewhere"); continue; }
      Object st = v.getProperty("Strength");
      if (!p.isLeader() && st != null && !String.valueOf(p.blocks).equals(String.valueOf(st).trim())) l.add("the " + p.label() + " has " + st + " blocks there, " + p.blocks + " in yours");
    }
    return l;
  }
  void checkBoard(String when) {
    if (Boolean.getBoolean("v4play.dump")) {
      StringBuilder b = new StringBuilder("DUMP track " + when + ":");
      for (GamePiece q : pieces(map(MAIN))) { Point at = q.getPosition(); if (at.y < 120 || at.y > 760) b.append(" | ").append(name(q)).append(" @").append(at.x).append(",").append(at.y).append(" L").append(q.getProperty("_Level")).append(" f").append(q.getProperty("isSlotFree")); }
      say.println(b);
    }
    int bad = 0;
    for (Piece p : g.pieces()) {
      String id = v4.get(p.id); if (id == null) continue;
      if (theirs(p)) continue;   // the live bridge: the other player shows their own pieces, in their own time
      GamePiece v = byId(id);
      if (v == null && p.gone && shownGone.contains(p.id) && p.type != null && p.type.is(Types.Trait.GARRISON)) continue;   // v4 deletes a Garrison marker when it goes
      if (v == null) { problem(when + ": v4 lost the counter of " + p.label()); bad++; continue; }
      if (p.gone) continue;
      if (p.hex == null) continue;
      int[] want = px(p.hex.c, p.hex.r); Point at = v.getPosition();
      if (v.getMap() == null || !MAIN.equals(v.getMap().getMapName()) || Math.abs(at.x - want[0]) > 25 || Math.abs(at.y - want[1]) > 25) {
        problem(when + ": " + p.label() + " is at " + p.hex + " in UE, at " + (v.getMap() == null ? "nowhere" : v.getMap().getMapName() + " " + at.x + "," + at.y) + " in v4"); bad++;
      }
      Object st = v.getProperty("Strength");
      if (!p.isLeader() && st != null && !String.valueOf(p.blocks).equals(String.valueOf(st))) { problem(when + ": " + p.label() + " has " + p.blocks + " blocks in UE, " + st + " in v4"); bad++; }
    }
    if (bad == 0) note("checked " + when + ": the board matches");
  }

  /** The side v4 calls Allies. */
  Side allies() { return "Allies".equals(v4side.get(Side.TOP)) ? Side.TOP : Side.BOTTOM; }
  /** Does v4's Command hand of this side hold the UE game's cards? */
  boolean handIs(Side s) {
    List<String> ue = new ArrayList<>(); for (String n : names(g.hand(s))) ue.add(norm(n));
    List<String> vv = new ArrayList<>(); for (GamePiece p : pieces(handMap(s))) if (name(p).length() > 0 && p.getProperty("Command") == null && !isTactician(p)) vv.add(norm(name(p)));
    Collections.sort(ue); Collections.sort(vv);
    return ue.equals(vv);
  }
  void checkHands() {
    for (Side s : Side.values()) {
      List<String> ue = new ArrayList<>(); for (String n : names(g.hand(s))) ue.add(norm(n));
      List<String> vv = new ArrayList<>(); for (GamePiece p : pieces(handMap(s))) if (name(p).length() > 0 && p.getProperty("Command") == null && !isTactician(p)) vv.add(norm(name(p)));
      Collections.sort(ue); Collections.sort(vv);
      if (!ue.equals(vv)) problem(v4side.get(s) + "'s hand is " + ue + " in UE, " + vv + " in v4");
      List<String> ut = new ArrayList<>(); for (Tactician t : g.tacticianHand(s)) ut.add(norm(t.title));
      List<String> vt = new ArrayList<>(); for (GamePiece p : pieces(handMap(s))) if (name(p).length() > 0 && isTactician(p)) vt.add(norm(name(p)));
      Collections.sort(ut); Collections.sort(vt);
      if (!ut.equals(vt)) problem(v4side.get(s) + "'s Tactician cards are " + ut + " in UE, " + vt + " in v4");
    }
  }
  static boolean isTactician(GamePiece p) { Object t = p.getProperty("Cardtype"); return t != null ? "Tactician".equals(String.valueOf(t)) : p.getPosition().y > 250; }

  // ====================================================================================================================
  // cards

  static String norm(String n) { return java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("\\(.*?\\)", "").replace("flank", "").replace("the ", "").replaceAll("[^a-z]", ""); }
  static List<String> names(List<Card> cs) { List<String> l = new ArrayList<>(); for (Card c : cs) l.add(c.title); return l; }

  GamePiece cardIn(VASSAL.build.module.Map m, Card c) {
    for (GamePiece p : pieces(m)) if (norm(name(p)).equals(norm(c.title))) return p;
    return null;
  }
  /** The card, a copy that offers this command first (two copies in a hand: one may be masked). */
  GamePiece cardIn(VASSAL.build.module.Map m, Card c, String key) {
    for (GamePiece p : pieces(m)) if (norm(name(p)).equals(norm(c.title)) && keyNamed(p, key) != null) return p;
    return cardIn(m, c);
  }

  /** Steers v4's next draw from the Command deck to deal these cards, in this order. */
  void steerDraw(List<String> wanted) { steerDraw(cmdDeck, wanted); }
  void steerDraw(String deck, List<String> wanted) { rng.draws.add(new Object[] { deck, new ArrayList<>(wanted) }); }
  /** Steers every draw from this deck until these cards are dealt, in this order (a button that deals several hands
   *  and shuffles between them). */
  void steerStream(String deck, List<String> wanted) { steerStream(deck, wanted, -1, null); }
  /** As above, the cards from the hold-th on only once the other deck's stream is dealt (-1: no hold). */
  void steerStream(String deck, List<String> wanted, int hold, String after) {
    Deck d = deck(deck);
    if (d == null) { problem("v4 has no deck " + deck); return; }
    rng.streams.put(deck, new Object[] { new ArrayList<>(wanted), d.getPieceCount(), hold, after });
  }
  /** A stream held until another deck's stream is dealt, while that deck holds as many cards as this shuffle's (else the
   *  shuffle can only be this deck's: Epic v4 may leave a Tactician draw to the hand). */
  @SuppressWarnings("unchecked")
  boolean streamHeld(Object[] st, int drawn, int bound) {
    if (st.length < 4 || st[3] == null || (Integer) st[2] < 0 || drawn < (Integer) st[2]) return false;
    Object[] o = rng.streams.get((String) st[3]); Deck od = o == null ? null : deck((String) st[3]);
    if (o == null || od == null || od.getPieceCount() != bound) return false;
    int d = (Integer) o[1] - od.getPieceCount();
    return d >= 0 && d < ((List<String>) o[0]).size();
  }
  /** How many of a stream's cards are dealt: the first k whose rest the deck still holds (a reshuffle, as Epic v4's
   *  Élan, brings the discards back into the deck between the draws, so the deck's size says nothing). */
  int streamDrawn(Deck d, List<String> w) {
    List<String> in = new ArrayList<>(); for (int i = 0; i < d.getPieceCount(); i++) in.add(norm(name(d.getPieceAt(i))));
    for (int k = 0; k <= w.size(); k++) {
      List<String> left = new ArrayList<>(in); boolean all = true;
      for (String x : w.subList(k, w.size())) if (!left.remove(norm(x))) { all = false; break; }
      if (all) return k;
    }
    return w.size();
  }
  /** The streams not dealt in full, reported and dropped. */
  void checkStreams(String what) {
    for (Map.Entry<String, Object[]> e : rng.streams.entrySet()) {
      Deck d = deck(e.getKey()); List<String> w = (List<String>) e.getValue()[0];
      int drawn = d == null ? 0 : (Integer) e.getValue()[1] - d.getPieceCount(), want = w.size();
      if (d != null && drawn < 0) drawn = streamDrawn(d, w);
      if (drawn != want) problem(what + ": v4 dealt " + drawn + " of the " + want + " cards the UE game drew from its " + e.getKey() + " (" + w + ")");
    }
    rng.streams.clear();
  }
  /** The random numbers that make a draw from this deck deal these cards: the draw shuffles the deck (Collections.shuffle:
   *  nextInt(n) .. nextInt(2), each swapping position i-1 with the number drawn) and takes the top ones. */
  void plan(Deck d, List<String> wanted) {
    List<GamePiece> list = new ArrayList<>(); for (int i = 0; i < d.getPieceCount(); i++) list.add(d.getPieceAt(i));
    List<GamePiece> want = new ArrayList<>();
    for (String w : wanted) {
      GamePiece hit = null; for (GamePiece p : list) if (!want.contains(p) && norm(name(p)).equals(norm(w))) { hit = p; break; }
      // not in the deck yet: a shuffle before the reshuffle that brings it (Élan), left unsteered; checkStreams and the
      // hand checks still catch a real miss (core's V4Driver.plan does the same from its next release)
      if (hit == null) { debug("v4's " + d.getDeckName() + " has no " + w + " to draw yet (" + list.size() + " cards in it): shuffle unsteered"); return; }
      want.add(hit);
    }
    int n = list.size(), k = want.size();
    for (int i = n; i > 1; i--) {
      int pos = i - 1, r;
      if (pos < k) r = list.indexOf(want.get(pos));
      else { r = pos; if (want.contains(list.get(pos))) for (int j = 0; j < i; j++) if (!want.contains(list.get(j))) { r = j; break; } }
      rng.queue.add(r);
      Collections.swap(list, pos, r);
    }
  }
  static Deck deck(String name) {
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece p : m.getPieces()) if (p instanceof Deck && name.equals(((Deck) p).getDeckName())) return (Deck) p;
    return null;
  }
  void checkSteered(String what) {
    if (rng.planSize >= 0 && !rng.draws.isEmpty()) { Deck d = deck((String) rng.draws.peek()[0]); if (d != null && d.getPieceCount() < rng.planSize) rng.draws.poll(); }
    rng.planSize = -1;
    for (Iterator<Map.Entry<Deck, Object[]>> it = rng.side.entrySet().iterator(); it.hasNext(); ) { Deck de = it.next().getKey(); if (de.getPieceCount() < rng.sideSize.get(de)) { it.remove(); rng.sideSize.remove(de); } }
    if (!rng.side.isEmpty()) { problem(what + ": v4 did not draw from " + rng.side.size() + " deck(s) as expected"); rng.side.clear(); rng.sideSize.clear(); }
    if (!rng.queue.isEmpty() || !rng.draws.isEmpty()) { problem(what + ": v4 did not draw or roll as expected (" + rng.queue.size() + " numbers and " + rng.draws.size() + " draws unused)"); rng.queue.clear(); rng.draws.clear(); }
  }

  // ====================================================================================================================
  // Vassal helpers

  static String name(GamePiece p) { String n = HONOR_AS.get(p.getId()); return n != null ? n : String.valueOf(Decorator.getInnermost(p).getName()); }
  /** The Leaders of Honor put in at the set-up: each answers to the generic leader's name it replaced ("British Leader"). */
  static final Map<String, String> HONOR_AS = new ConcurrentHashMap<>();
  /** A hex's centre on v4's board. */
  int[] px(int c, int r) { return grid.pixel(c, r); }
  static VASSAL.build.module.Map map(String n) { for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) if (m.getMapName().equals(n)) return m; return null; }
  static List<GamePiece> pieces(VASSAL.build.module.Map m) {
    List<GamePiece> l = new ArrayList<>();
    if (m == null) return l;
    for (GamePiece p : m.getAllPieces()) {
      if (p instanceof VASSAL.counters.Stack) { VASSAL.counters.Stack s = (VASSAL.counters.Stack) p; for (int i = 0; i < s.getPieceCount(); i++) l.add(s.getPieceAt(i)); }
      else l.add(p);
    }
    return l;
  }
  GamePiece byId(String id) { return gm.getGameState().getPieceForId(id); }
  static KeyCommand[] keys(GamePiece p) {
    try { Method m = Decorator.class.getDeclaredMethod("getKeyCommands"); m.setAccessible(true); return p instanceof Decorator ? (KeyCommand[]) m.invoke(p) : new KeyCommand[0]; }
    catch (Exception e) { return new KeyCommand[0]; }
  }
  static KeyCommand keyNamed(GamePiece p, String n) { if (p == null) return null; for (KeyCommand k : keys(p)) if (n.equals(k.getName())) return k; return null; }

  /** A piece's menu command, as a player choosing it from the piece's menu. */
  void key(GamePiece p, String n) throws Exception {
    KeyCommand k = keyNamed(p, n);
    if (k == null) {
      StringBuilder pr = new StringBuilder();
      for (String q : new String[] { "FromSide", "DeckName", "Obscured", "ObscuredToOthers", "noPlay", "handSide", "playerSide", "CurrentMap", "CurrentZone" })
        pr.append(q).append('=').append(onEdt(() -> p.getProperty(q))).append(' ');
      VASSAL.counters.Obscurable ob = (VASSAL.counters.Obscurable) Decorator.getDecorator(p, VASSAL.counters.Obscurable.class);
      if (ob != null) { java.lang.reflect.Field f = VASSAL.counters.Obscurable.class.getDeclaredField("obscuredBy"); f.setAccessible(true); pr.append("obscuredBy=").append(f.get(ob)).append(' '); }
      pr.append("mySide=").append(VASSAL.build.module.PlayerRoster.getMySide()).append(' ');
      problem(name(p) + " has no \"" + n + "\" (" + describeKeys(p) + pr.toString().trim() + ")");
      return;
    }
    onEdt(() -> { Command c = p.keyEvent(k.getKeyStroke()); send(c); return null; });
  }
  void move(List<GamePiece> ps, VASSAL.build.module.Map to, Point at) throws Exception {
    onEdt(() -> {
      DragBuffer.getBuffer().clear();
      for (GamePiece p : ps) DragBuffer.getBuffer().add(p);
      Command c = to.getPieceMover().movePieces(to, at);
      DragBuffer.getBuffer().clear();
      send(c);
      return null;
    });
  }
  void send(Command c) { if (c != null && !c.isNull()) gm.sendAndLog(c); }
  /** A chat line in v4's own form ("<name (side)> - words"), from a seat's player, into the log. */
  void say(Side s, String text) {
    Command c = new VASSAL.build.module.Chatter.DisplayText(gm.getChatter(), "&lt;" + playerName.get(s) + " (" + v4side.get(s) + ")&gt; - " + text);
    c.execute(); send(c);
  }

  /** A button in a map window's toolbar (shown or hidden, as v4's hand windows keep their End Turn buttons). */
  void press(VASSAL.build.module.Map m, String text) throws Exception {
    AbstractButton b = find(m.getToolBar(), text, false);
    if (b == null) for (Window w : Window.getWindows()) if (b == null) b = find(w, text, false);
    if (b == null) { problem("no button \"" + text + "\" in " + m.getMapName()); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  /** A button anywhere (a toolbar menu's item too), by the start of its text without its markup. */
  void pressText(String text) throws Exception {
    AbstractButton b = null;
    for (Window w : Window.getWindows()) if (b == null) b = findText(w, text);
    if (b == null) { problem("no button \"" + text + "\""); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  static AbstractButton findText(Container c, String text) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && !(x instanceof JMenuItem)) { String t = ((AbstractButton) x).getText(); if (t != null && t.replaceAll("<[^>]*>", "").replace("&nbsp", " ").trim().startsWith(text)) return (AbstractButton) x; }
      if (x instanceof Container) { AbstractButton b = findText((Container) x, text); if (b != null) return b; }
    }
    return null;
  }

  /** A button in a map window's toolbar, by the start of its tooltip. */
  void pressTip(VASSAL.build.module.Map m, String tip) throws Exception {
    AbstractButton b = findTip(m.getToolBar(), tip);
    if (b == null) for (Window w : Window.getWindows()) if (b == null) b = findTip(w, tip);
    if (b == null) { problem("no button \"" + tip + "...\" in " + m.getMapName()); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  static AbstractButton findTip(Container c, String tip) {
    if (c == null) return null;
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton) { String t = ((AbstractButton) x).getToolTipText(); if (t != null && t.replaceAll("<[^>]*>", "").trim().startsWith(tip)) return (AbstractButton) x; }
      if (x instanceof Container) { AbstractButton b = findTip((Container) x, tip); if (b != null) return b; }
    }
    return null;
  }

  // ---------- what v4 said (with -Dv4play.debug=true) ----------
  static final boolean DEBUG = Boolean.getBoolean("v4play.debug"), HIDDEN = Boolean.getBoolean("v4play.hidden");
  void debug(String s) { if (DEBUG) say.println("  . " + s); }
  int chatSeen;
  static String tree(Component c) {
    StringBuilder b = new StringBuilder(c.getClass().getSimpleName());
    if (c instanceof Container && ((Container) c).getComponentCount() > 0) {
      b.append('(');
      for (Component x : ((Container) c).getComponents()) b.append(tree(x)).append(' ');
      b.append(')');
    }
    return b.toString();
  }
  /** The chat's last n lines, for a problem line. */
  String lastChat(int n) throws Exception {
    String t = (String) onEdt(() -> { javax.swing.text.JTextComponent c = chatPane(); return c == null ? "" : c.getText(); });
    String[] ls = t.replaceAll("(?s)<head>.*?</head>", "").replaceAll("<[^>]*>", "").replace("&#160;", " ").replace("&lt;", "<").replace("&gt;", ">").split("\n");
    List<String> lines = new ArrayList<>(); for (String l : ls) if (!l.trim().isEmpty()) lines.add(l.trim());
    return String.join(" | ", lines.subList(Math.max(0, lines.size() - n), lines.size()));
  }
  void chatDebug() throws Exception {
    if (!DEBUG) return;
    String t = (String) onEdt(() -> { javax.swing.text.JTextComponent c = chatPane(); return c == null ? "" : c.getText(); });
    String[] ls = t.replaceAll("(?s)<head>.*?</head>", "").replaceAll("<[^>]*>", "").replace("&#160;", " ").replace("&lt;", "<").replace("&gt;", ">").split("\n");
    List<String> lines = new ArrayList<>(); for (String l : ls) if (!l.trim().isEmpty()) lines.add(l.trim());
    for (int i = Math.min(chatSeen, lines.size()); i < lines.size(); i++) say.println("  > " + lines.get(i));
    chatSeen = lines.size();
  }
  static javax.swing.text.JTextComponent chatPane() { for (Window w : Window.getWindows()) if (w instanceof JFrame) { javax.swing.text.JTextComponent t = pane(w); if (t != null) return t; } return null; }
  static javax.swing.text.JTextComponent pane(Container c) { for (Component x : c.getComponents()) { if (x instanceof JEditorPane) return (javax.swing.text.JTextComponent) x; if (x instanceof Container) { javax.swing.text.JTextComponent t = pane((Container) x); if (t != null) return t; } } return null; }
  static String describe(List<GamePiece> ps) { StringBuilder sb = new StringBuilder(); for (GamePiece p : ps) sb.append(name(p)).append('@').append(p.getPosition().x).append(',').append(p.getPosition().y).append(' '); return sb.toString(); }
  static String describeKeys(GamePiece p) { StringBuilder sb = new StringBuilder(); for (KeyCommand k : keys(p)) if (k.getName() != null && !k.getName().isEmpty()) sb.append(k.getName()).append("; "); return sb.toString(); }

  /** A button of the main toolbar, by its text or tooltip. */
  void pressTool(String text) throws Exception {
    AbstractButton b = null;
    for (Window w : Window.getWindows()) if (b == null && w.isShowing()) b = find(w, text, true);
    if (b == null) { problem("no toolbar button \"" + text + "\""); return; }
    final AbstractButton bb = b; onEdt(() -> { bb.doClick(0); return null; });
  }
  static AbstractButton find(Container c, String text, boolean tooltip) {
    if (c == null) return null;
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton) {
        AbstractButton b = (AbstractButton) x; String t = b.getText(), tip = b.getToolTipText();
        if (text.equals(t) || tooltip && tip != null && (tip.replaceAll("<[^>]*>", "").replace("&nbsp", " ").trim().startsWith(text) || tip.contains(">" + text + " ") || tip.contains(">" + text + "&"))) return b;
      }
      if (x instanceof Container) { AbstractButton b = find((Container) x, text, tooltip); if (b != null) return b; }
    }
    return null;
  }

  static Object get(Object o, String f) throws Exception { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); return x.get(o); }
  static void set(Object o, String f, Object v) throws Exception { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.set(o, v); }
  static void setInt(Object o, String f, int v) throws Exception { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.setInt(o, v); }

  interface EdtJob { Object run() throws Exception; }
  /** Runs on Swing's thread and waits; a dialog that comes up meanwhile is answered by the dialog pump. */
  Object onEdt(EdtJob j) throws Exception {
    final Object[] res = { null }; final Throwable[] err = { null }; final CountDownLatch done = new CountDownLatch(1);
    SwingUtilities.invokeLater(() -> { try { res[0] = j.run(); } catch (Throwable t) { err[0] = t; } finally { done.countDown(); } });
    if (!done.await(120, TimeUnit.SECONDS)) throw new IOException("Vassal did not answer in 2 minutes");
    if (err[0] instanceof Exception) throw (Exception) err[0];
    if (err[0] != null) throw new RuntimeException(err[0]);
    return res[0];
  }
  void waitQuiet(long ms) throws Exception { Thread.sleep(ms); onEdt(() -> null); }

  // ---------- dialogs: the side wizard, Vassal's questions, v4's alerts ----------
  /** the hidden player's own Vassal password: set in its preferences and typed into any password box v4 shows (a room's side wizard asks for one) */
  String secret = "ue-v4-" + Long.toHexString(System.nanoTime());
  /** the seat a room's player takes when its own side is already taken (a room's hidden player watches as an observer) */
  volatile String wizardFallback;
  volatile String wizardSide; volatile boolean wizardDone, wizardPressed; long wizardSeen;
  void startDialogPump() {
    Thread t = new Thread(() -> {
      Set<Window> seen = Collections.newSetFromMap(new WeakHashMap<>());
      Map<Window, Long> emptySince = new WeakHashMap<>();
      while (true) {
        try {
          Thread.sleep(150);
          if (HIDDEN) mute();
          for (Window w : Window.getWindows()) {
            if (!w.isShowing()) continue;
            if (w instanceof FileDialog) { SwingUtilities.invokeLater(w::dispose); problem("Vassal asked for a file"); continue; }
            if (!(w instanceof Dialog) || !((Dialog) w).isModal() || !(w instanceof RootPaneContainer)) continue;
            Container c = ((RootPaneContainer) w).getContentPane();
            if (c.getComponentCount() == 0) {   // a dialog still being built (Epic v4's prompts show empty for a moment)
              Long since = emptySince.putIfAbsent(w, System.currentTimeMillis());
              if (since == null || System.currentTimeMillis() - since < 5000) continue;
            }
            StringBuilder text = new StringBuilder(); collect(c, text);
            String tx = text.toString().replaceAll("\\s+", " ").trim();
            if (fillPasswords(c, secret) | fillName(c, playerName.get(Side.BOTTOM))) continue;
            if (answer((Dialog) w, c, tx)) continue;   // the dialog's OK or Finish comes alive on the next look
            JComboBox<?> side = wizardSide == null ? null : combo(c, wizardSide);
            if (side == null && wizardSide != null && wizardFallback != null && (side = combo(c, wizardFallback)) != null) { say.println("dialog: " + wizardSide + " is taken, joining as " + wizardFallback); wizardSide = wizardFallback; }
            AbstractButton b;
            if (side != null && (b = find(c, "Finish", false)) != null) {
              if (wizardDone || wizardPressed) continue;
              if (wizardSeen == 0) wizardSeen = System.currentTimeMillis();
              if (System.currentTimeMillis() - wizardSeen < 5000) continue;   // the set-up finishes loading behind the wizard first
              wizardPressed = true;
              final AbstractButton bb = b; final JComboBox<?> cb = side;
              SwingUtilities.invokeLater(() -> { for (int i = 0; i < cb.getItemCount(); i++) if (wizardSide.equals(String.valueOf(cb.getItemAt(i)))) cb.setSelectedIndex(i); bb.doClick(0); wizardDone = true; });
              say.println("dialog: took the seat " + wizardSide);
            } else if (tx.contains("Logfile") && (b = find(c, "No", false)) != null) { final AbstractButton bb = b; SwingUtilities.invokeLater(() -> bb.doClick(0)); }
            else if ("Welcome".equals(((Dialog) w).getTitle()) && (b = find(c, "Cancel", false)) != null) { final AbstractButton bb = b; SwingUtilities.invokeLater(() -> bb.doClick(0)); }
            else if ((b = find(c, "OK", false)) != null || (b = find(c, "Ok", false)) != null || (b = find(c, "Close", false)) != null) {
              final AbstractButton bb = b; SwingUtilities.invokeLater(() -> bb.doClick(0));
              if (tx.contains("Unable to Read File") && tx.contains(".wav")) { if (!seen.contains(w)) { seen.add(w); debug("v4 is missing a sound: " + tx); } continue; }   // v4.2.11's own missing Shuffle.wav
              if (!seen.contains(w)) { seen.add(w); if (step > 0) problem("v4 said: " + ((Dialog) w).getTitle() + " " + tx); else say.println("dialog: " + ((Dialog) w).getTitle() + " " + tx); }
            } else if (!seen.contains(w)) { seen.add(w); problem("a dialog the driver cannot answer: " + ((Dialog) w).getTitle() + " " + tx + combos(c) + buttons(c) + (DEBUG ? " [" + w.getClass().getName() + " " + tree(c) + "]" : "")); }
          }
        } catch (Throwable e) { /* keep pumping */ }
      }
    }, "v4-dialogs");
    t.setDaemon(true); t.start();
  }
  /** A module's own question, answered as the UE game played it (EpicPlay); true when answered. */
  boolean answer(Dialog w, Container c, String text) { return false; }
  static String buttons(Container c) {
    StringBuilder b = new StringBuilder();
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton) b.append(" [button: ").append(((AbstractButton) x).getText()).append(']');
      else if (x instanceof JList) { JList<?> l = (JList<?>) x; b.append(" [list:"); for (int i = 0; i < l.getModel().getSize(); i++) b.append(' ').append(l.getModel().getElementAt(i)); b.append(']'); }
      else if (x instanceof Container) b.append(buttons((Container) x));
    }
    return b.toString();
  }
  static String combos(Container c) {
    StringBuilder b = new StringBuilder();
    for (Component x : c.getComponents()) {
      if (x instanceof JComboBox) { JComboBox<?> k = (JComboBox<?>) x; b.append(" [choices:"); for (int i = 0; i < k.getItemCount(); i++) b.append(' ').append(k.getItemAt(i)); b.append(']'); }
      else if (x instanceof Container) b.append(combos((Container) x));
    }
    return b.toString();
  }
  /** Vassal's first-run "Set your username and password" box leaves the name empty (it then plays as "newbie"): the
   *  hidden player's own name is typed in, in a box that asks for a password only. */
  static boolean fillName(Container c, String name) {
    if (name == null || name.isEmpty() || !hasPassword(c)) return false;
    JTextField f = emptyName(c);
    if (f == null) return false;
    SwingUtilities.invokeLater(() -> f.setText(name));
    return true;
  }
  static boolean hasPassword(Container c) {
    for (Component x : c.getComponents()) { if (x instanceof JPasswordField) return true; if (x instanceof Container && hasPassword((Container) x)) return true; }
    return false;
  }
  static JTextField emptyName(Container c) {
    for (Component x : c.getComponents()) {
      if (x instanceof JTextField && !(x instanceof JPasswordField) && x.isShowing() && ((JTextField) x).isEditable() && ((JTextField) x).getText().trim().isEmpty()) return (JTextField) x;
      if (x instanceof Container) { JTextField f = emptyName((Container) x); if (f != null) return f; }
    }
    return null;
  }
  static boolean fillPasswords(Container c, String pw) {
    boolean any = false;
    for (Component x : c.getComponents()) {
      if (x instanceof JPasswordField) { JPasswordField f = (JPasswordField) x; if (f.isShowing() && f.isEditable() && f.getPassword().length == 0) { any = true; SwingUtilities.invokeLater(() -> f.setText(pw)); } }
      else if (x instanceof Container) any |= fillPasswords((Container) x, pw);
    }
    return any;
  }
  static void collect(Container c, StringBuilder sb) {
    for (Component x : c.getComponents()) {
      if (x instanceof JLabel) sb.append(((JLabel) x).getText()).append(' ');
      if (x instanceof javax.swing.text.JTextComponent && !(x instanceof JPasswordField)) sb.append(((javax.swing.text.JTextComponent) x).getText()).append(' ');   // never a password
      if (x instanceof JOptionPane) { Object m = ((JOptionPane) x).getMessage(); if (m instanceof String) sb.append(m).append(' '); }
      if (x instanceof Container) collect((Container) x, sb);
    }
  }
  static JComboBox<?> combo(Container c, String item) {
    for (Component x : c.getComponents()) {
      if (x instanceof JComboBox) { JComboBox<?> b = (JComboBox<?>) x; for (int i = 0; i < b.getItemCount(); i++) if (item.equals(String.valueOf(b.getItemAt(i)))) return b; }
      if (x instanceof Container) { JComboBox<?> b = combo((Container) x, item); if (b != null) return b; }
    }
    return null;
  }
}
