// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.awt.Point;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import VASSAL.counters.*;
import javax.swing.KeyStroke;

/**
 * An Epic CCN UE game played again in the Epic v4 module (CCNapoEpic4), through that module's own controls, so that
 * Vassal writes a genuine Epic v4 log of it (Mark, 17 Dec 2026, Epic Medellín: the narrated export left the cards
 * outside their play slots, the decks, discards and Courier Rack unchanged, and a unit off its hex).
 *
 * As {@link V4Play}, with Epic v4's own procedures: both Commanders-in-Chief join (v4's Join actions), each side's set-up
 * is confirmed on its tag, the Move First C-i-C deals with v4's "Deal Cards (2 Player Game)" (hands, Tactician cards
 * and the Courier Rack, steered to deal what the UE game dealt); each turn the hand card and the Courier Rack card are
 * played to their section's slot below the board with the card's own "Play to ..." command; the turn ends with the
 * hand window's "Draw & End Turn" (which releases the played cards, draws and refills the rack, steered likewise).
 * The grid is Epic v4's own: every counter goes to its hex's centre as v4's board snaps it.
 */
public class EpicPlay extends V4Play {
  EpicPlay(Path ueLog, Path v4mod, Path out, PrintStream say) {
    super(ueLog, v4mod, out, say);
    grid = new ccue.vlog.OffsetGrid(102.25, 146, 87.5, 134, 75.78);
    cols = 25; rows = 9;
    cmdDeck = "Command Deck"; tacDeck = "Tactician Deck"; tacDiscard = "Tactician Discard Pile";
    tacPlay = "Play Card Action"; tacDiscardAfter = false;   // Epic v4: playTac below marks the unit, then discards the card
  }

  public static void main(String[] a) throws Exception {
    if (a.length < 3) { System.out.println("usage: EpicPlay <UE .vlog> <CCN Epic v4 .vmod> <out .vlog>"); System.exit(64); }
    int code = 1;
    try {
      EpicPlay p = new EpicPlay(Paths.get(a[0]), Paths.get(a[1]), Paths.get(a[2]), System.out);
      p.run();
      System.out.println("V4PLAY " + (p.problems.isEmpty() ? "OK" : "PROBLEMS " + p.problems.size()) + " " + a[2]);
      for (String s : p.problems) System.out.println("PROBLEM " + s);
      code = p.problems.isEmpty() ? 0 : 2;
    } catch (Throwable t) { System.out.println("V4PLAY FAILED " + t); t.printStackTrace(System.out); }
    System.out.flush();
    Runtime.getRuntime().halt(code);
  }

  @Override void run() throws Exception {
    readUe();
    cols = g.board.cols; rows = g.board.rows;
    startVassal();
    loadSetup();
    iconic();
    seats();
    join();
    nameTags();
    markerHome();
    beginLog();
    setUpSides();
    for (Combat.Roll r : g.rolls) if (r.title != null && r.title.key.equals("roll.motherRussia")) motherRussia(r);   // rolled in the opening step
    if (Boolean.getBoolean("v4play.dump")) dump();
    replay();
    finishLog();
  }

  /** Epic v4's Iconic Commanders (Scenario Options: Napoleon's extra card in the deal, Kutuzov's) set as the UE game
   *  plays them, so v4 deals what UE dealt (a bot game without the option: v4's set-ups have Napoleon on). */
  void iconic() throws Exception {
    boolean on = g.option("ICONIC");
    boolean nap = on && sc.iconic.containsValue("NAPOLEON"), kut = on && sc.iconic.containsValue("KUTUZOV");
    debug("iconic: UE option " + on + ", Napoleon " + nap + ", Kutuzov " + kut);
    onEdt(() -> {
      for (String[] kv : new String[][] { { "isNapoleon", String.valueOf(nap) }, { "setupNapoleon", String.valueOf(nap) }, { "isKutusov", String.valueOf(kut) }, { "setupKutusov", String.valueOf(kut) } }) {
        for (VASSAL.build.module.properties.GlobalProperty mp : VASSAL.build.GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class))
          if (kv[0].equals(mp.getConfigureName()) && !kv[1].equals(String.valueOf(mp.getPropertyValue()))) { debug("v4 " + kv[0] + " " + mp.getPropertyValue() + " -> " + kv[1]); mp.setPropertyValue(kv[1]); }
      }
      // Epic v4 4.0.8's Raab set-up leaves its Mother Russia option blank, not "-" (none), which holds the deal for a
      // Mother Russia roll no army makes: its players pick "-" in Scenario Options, as here
      if (sc.motherRussia.isEmpty())
        for (VASSAL.build.module.properties.GlobalProperty mp : VASSAL.build.GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class))
          if ("setupMR".equals(mp.getConfigureName()) && String.valueOf(mp.getPropertyValue()).isEmpty()) { debug("v4 setupMR blank -> -"); mp.setPropertyValue("-"); }
      return null;
    });
  }

  /** Acting as a side's player also means v4's own idea of who is at the keyboard: its side-change actions (the
   *  player's name tag, "Mark B (Allies C-i-C)", in v4's reports), as when a player takes that seat. */
  @Override void as(Side s) {
    Side was = me;
    super.as(s);
    if (was == s || gm == null) return;
    try {
      String from = was == null ? null : v4side.get(was);
      if (javax.swing.SwingUtilities.isEventDispatchThread()) role(from); else onEdt(() -> { role(from); return null; });
    } catch (Exception e) { problem("v4's side change for " + v4side.get(s) + ": " + e); }
  }
  void role(String from) {
    String to = VASSAL.build.module.PlayerRoster.getMySide();   // the hands follow the seat: v4's own hand opens, the other's shuts
    for (VASSAL.build.module.PrivateMap m : gm.getAllDescendantComponentsOf(VASSAL.build.module.PrivateMap.class)) m.sideChanged(from, to);
    for (VASSAL.build.module.StartupGlobalKeyCommand k : gm.getAllDescendantComponentsOf(VASSAL.build.module.StartupGlobalKeyCommand.class))
      if ("sideChange".equals(k.getAttributeValueString("whenToApply"))) k.apply();
  }

  /** v4's board snaps a counter to its hex's centre: the grid's point, as the board's own grid has it. */
  @Override int[] px(int c, int r) {
    int[] p = grid.pixel(c, r);
    VASSAL.build.module.Map m = map(MAIN);
    if (m != null) { Point s = m.snapTo(new Point(p[0], p[1])); return new int[] { s.x, s.y }; }
    return p;
  }

  /** Each Commander-in-Chief takes his place as a v4 player does when joining (v4's joinActions: his tag named, the
   *  side's player count raised). */
  void join() throws Exception {
    Side first = sc.first != null ? sc.first : Side.BOTTOM;
    for (Side s : new Side[] { first, first.other() }) {
      as(s);
      onEdt(() -> { gm.fireKeyStroke(VASSAL.tools.NamedKeyStroke.of("joinActions")); return null; });
      waitQuiet(800);
    }
    note("both Commanders-in-Chief joined");
  }

  /** The Attacker and Target counters' home on Epic v4's board (where the set-up leaves them). */
  void markerHome() throws Exception {
    onEdt(() -> {
      for (GamePiece p : pieces(map(MAIN))) {
        if (name(p).equals("Attacker")) { markerX = p.getPosition().x; attackerY = p.getPosition().y; }
        if (name(p).equals("Target")) targetY = p.getPosition().y;
      }
      return null;
    });
    debug("Attacker and Target at x " + markerX + ", y " + attackerY + " and " + targetY);
  }

  /** A side's C-i-C tag ("side red R" and the like), where v4 keeps the side's set-up and deal commands. */
  GamePiece tag(Side s) {
    for (GamePiece v : pieces(map(MAIN))) if (String.valueOf(v.getProperty("BasicName")).startsWith("side ") && v4side.get(s).equals(v.getProperty("Side"))) return v;
    return null;
  }
  void sendKey(GamePiece v, String named) throws Exception {
    onEdt(() -> { send(v.keyEvent(VASSAL.tools.NamedKeyStroke.of(named).getKeyStroke())); return null; });
    waitQuiet(500);
  }

  /** Each side confirms its set-up on its tag (v4's "click to set up": its Guerrilla or Iron Will counters, its
   *  Tactician draw), as the players do before the deal. */
  void setUpSides() throws Exception {
    Side first = sc.first != null ? sc.first : Side.BOTTOM;
    for (Side s : new Side[] { first, first.other() }) {
      GamePiece t = tag(s);
      if (t == null) { problem("v4 has no tag for " + v4side.get(s)); continue; }
      Object d = t.getProperty("dSetup");
      if (d == null || !String.valueOf(d).contains("SETUP")) continue;
      as(s);
      sendKey(t, "clickSetup");
    }
    chatDebug();
  }

  /** A live room, before the deal: this side's pre-battle steps (Mother Russia: the roll, then its blocks, Cossacks and
   *  field works) made in Epic v4 as the UE game made them, so v4's own set-up ends and the deal can come. The room's
   *  reading takes them back from v4's log (the roll's dice are this side's own, as a player's are). */
  void preBattle(Side s) throws Exception {
    confirmSetup(s);   // (Epic v4 lays the side's Mother Russia store down with its set-up: one confirmed before the other player came in may not have held)
    waitQuiet(800);
    for (Combat.Roll r : g.rolls) if (r.side == s && r.title != null && r.title.key.equals("roll.motherRussia")) motherRussia(r);
    for (Msg m : g.logMsgs()) {
      if (!(m.key.equals("log.motherRussiaBlock") || m.key.equals("log.motherRussiaMarker") || m.key.equals("log.motherRussiaCossack") || m.key.equals("log.motherRussiaWorks"))) continue;
      Piece p = m.key.equals("log.motherRussiaWorks") ? null : piece(m.args[0]);
      Side side = p != null ? p.side : m.args[0] instanceof Side ? (Side) m.args[0] : null;
      if (side == s) mrResult(m);
    }
    confirmSetup(s);
  }
  /** Is a side still setting up in Epic v4 (its Mother Russia roll or counters to come)? */
  boolean settingUp(Side s) throws Exception {
    return (Boolean) onEdt(() -> "true".equals(String.valueOf(gm.getProperty("g" + v4side.get(s) + "SettingUp"))));
  }

  /** The pre-battle Mother Russia roll: Epic v4's "Mother Russia!" on the side's Paper Strength store (which holds the
   *  deal until it is rolled); the blocks, Cossacks and field works it brings follow as the UE game placed them. */
  final Set<Combat.Roll> mrDone = Collections.newSetFromMap(new IdentityHashMap<>());
  void motherRussia(Combat.Roll r) throws Exception {
    if (!mrDone.add(r)) return;
    as(r.side);   // (its command is the side's own: offered to that side's player only)
    GamePiece store = null;
    for (GamePiece p : pieces(map(MAIN))) if (keyNamed(p, "Mother Russia!") != null && (store == null || v4side.get(r.side).equals(p.getProperty("Side")))) store = p;
    if (store == null && DEBUG) for (GamePiece p : pieces(map(MAIN))) if (String.valueOf(p.getProperty("BasicName")).contains("Mother")) debug("store? " + p.getProperty("BasicName") + " Side=" + p.getProperty("Side") + " keys " + describeKeys(p) + " setupMR=" + gm.getProperty("setupMR") + " me=" + VASSAL.build.module.PlayerRoster.getMySide());
    if (store == null || keyNamed(store, "Mother Russia!") == null) { problem("Epic v4 offers no Mother Russia roll for " + v4side.get(r.side) + (store == null ? "" : " (" + describeKeys(store) + ")")); return; }
    as(r.side);
    debug("Mother Russia store " + store.getProperty("BasicName") + " stock " + store.getProperty("stockCnt") + ", UE rolls " + r.faces);
    for (Types.Face f : r.faces) rng.queue.add(face(f));
    key(store, "Mother Russia!");
    waitQuiet(800);
    checkSteered("the Mother Russia roll " + r.faces);
  }

  /** A Mother Russia result, with Epic v4's own counters from the roll (each shows its die: RuLN3 infantry, RuFA3
   *  artillery, CAV cavalry, XSW sabre, FLG flag, the flag being any of them): dropped on the unit for a block, on the
   *  empty hex for a Cossack (a flag then takes its "Cossack" command), on the unit's hex for field works. */
  void mrResult(Msg m) throws Exception {
    Piece p = m.key.equals("log.motherRussiaWorks") ? null : piece(m.args[0]);
    Side side = p != null ? p.side : (Side) m.args[0];
    String want; Point at; GamePiece unit = null;
    if (m.key.equals("log.motherRussiaCossack") || m.key.equals("log.motherRussiaWorks")) {
      Hex h = (Hex) m.args[1]; int[] px = px(h.c, h.r); at = new Point(px[0], px[1]);
      want = m.key.equals("log.motherRussiaCossack") ? "CAV" : "XSW";
    } else {
      unit = v4.get(p.id) == null ? null : byId(v4.get(p.id));
      if (unit == null && p.hex != null) {   // Epic v4 swapped the counter since (its set-up's Mother Russia units): the one in its hex
        int[] hp = px(p.hex.c, p.hex.r);
        for (GamePiece q : pieces(map(MAIN))) if (isArmy(q) && !isLeader(q) && sameNation(p, q) && !v4.containsValue(q.getId()) && Math.abs(q.getPosition().x - hp[0]) < 5 && Math.abs(q.getPosition().y - hp[1]) < 5) unit = q;
        if (unit != null) { debug("Mother Russia: " + p.label() + "'s Epic v4 counter is now " + unit.getId()); v4.put(p.id, unit.getId()); }
      }
      if (unit == null) { problem("Mother Russia: no v4 counter for " + p.label() + " (id " + p.id + ", v4 " + v4.get(p.id) + ", at " + p.hex + ")"); return; }
      at = unit.getPosition();
      want = "1".equals(String.valueOf(unit.getProperty("ART"))) ? "RuFA3" : "RuLN3";
    }
    GamePiece counter = null;
    for (GamePiece q : pieces(map(MAIN))) if ("Paper Strength counter".equals(name(q))) {
      String cn = String.valueOf(q.getProperty("custom_Name"));
      if (cn.equals(want)) { counter = q; break; }
      if (cn.equals("FLG") && counter == null) counter = q;
    }
    boolean exact = counter != null && want.equals(String.valueOf(counter.getProperty("custom_Name")));
    if (!exact && unit != null && String.valueOf(p.blocks).equals(String.valueOf(unit.getProperty("Strength")))) {   // Epic v4 applied it itself ("All Mother Russia results have been applied automatically"): the flag is for another unit
      shownBlocks.put(p.id, p.blocks); debug("Mother Russia: Epic v4 already gave " + p.label() + " its block"); return;
    }
    if (counter == null && m.key.equals("log.motherRussiaCossack")) {
      for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null && !v4.containsValue(q.getId()) && name(q).contains("Cossack") && Math.abs(q.getPosition().x - at.x) < 20 && Math.abs(q.getPosition().y - at.y) < 20) {
        v4.put(p.id, q.getId()); shownBlocks.put(p.id, p.blocks); shownHex.put(p.id, p.hex); debug("Mother Russia: Epic v4 placed the Cossack itself"); return;
      }
    }
    if (counter == null) { problem("Mother Russia: no Epic v4 counter from the roll for " + (p != null ? p.label() : "the field works") + " (" + want + ")"); return; }
    boolean flag = "FLG".equals(String.valueOf(counter.getProperty("custom_Name")));
    String cid = counter.getId();
    as(side);
    Set<String> before = new HashSet<>(); for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null) before.add(q.getId());
    move(Collections.singletonList(counter), map(MAIN), at);
    waitQuiet(400);
    GamePiece still = byId(cid);
    if (still != null && still.getMap() != null && flag) {   // a flag: its command for the result
      String k = want.equals("CAV") ? "Cossack" : want.equals("XSW") ? "Fieldworks" : "Paper Strength";
      if (keyNamed(still, k) != null) { key(still, k); waitQuiet(400); }
    }
    still = byId(cid);
    if (still != null && still.getMap() != null && flag && unit != null && !m.key.equals("log.motherRussiaCossack") && !m.key.equals("log.motherRussiaWorks")) {
      // a flag dropped on a Foot Artillery unit: Epic v4 upgrades the unit (a new counter) but its "Delete when Paper
      // Strength has been applied" looks for PaperStrength_Level 1, which the artillery counter does not carry, so the
      // flag stays behind on the hex: taken off, as its player would
      GamePiece unitNow = null;
      for (GamePiece q : pieces(map(MAIN))) if (q != still && isArmy(q) && !isLeader(q) && name(q).equals(name(unit)) && Math.abs(q.getPosition().x - at.x) < 5 && Math.abs(q.getPosition().y - at.y) < 5) unitNow = q;
      if (unitNow != null && String.valueOf(p.blocks).equals(String.valueOf(unitNow.getProperty("Strength")))) {
        final GamePiece gone = still;
        onEdt(() -> { VASSAL.command.Command c = new VASSAL.command.RemovePiece(gone); c.execute(); VASSAL.build.GameModule.getGameModule().sendAndLog(c); return null; });
        waitQuiet(300);
        debug("Mother Russia: the flag left on " + p.label() + "'s hex taken off");
        still = byId(cid);
      }
    }
    if (still != null && still.getMap() != null) problem("Mother Russia: Epic v4's " + counter.getProperty("custom_Name") + " counter stayed on the battlefield (" + describeKeys(still) + ")");
    if (m.key.equals("log.motherRussiaCossack")) {
      for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null && !before.contains(q.getId()) && name(q).contains("Cossack") && Math.abs(q.getPosition().x - at.x) < 20 && Math.abs(q.getPosition().y - at.y) < 20) {
        v4.put(p.id, q.getId()); shownBlocks.put(p.id, p.blocks); shownHex.put(p.id, p.hex);
        debug("Mother Russia: Cossack placed at " + at);
      }
      if (!v4.containsKey(p.id)) problem("Mother Russia: no Cossack unit came of Epic v4's counter at " + p.hex);
    } else if (p != null) {
      shownBlocks.put(p.id, p.blocks);
      GamePiece now = byId(v4.get(p.id));
      if (now == null || now.getMap() == null) {   // Epic v4 replaces the unit with its Mother Russia counter (one block more)
        now = null;
        for (GamePiece q : pieces(map(MAIN))) if (q.getId() != null && !before.contains(q.getId()) && name(q).equals(name(unit)) && Math.abs(q.getPosition().x - at.x) < 5 && Math.abs(q.getPosition().y - at.y) < 5) now = q;
        if (now == null) { problem("Mother Russia: " + p.label() + "'s Epic v4 counter went and none came in its place"); return; }
        v4.put(p.id, now.getId());
      }
      Object st = now.getProperty("Strength");
      debug("Mother Russia: " + p.label() + " now " + st + " in v4, " + p.blocks + " in UE" + (p.paperMarker ? " (marker)" : ""));
    }
  }

  /** Epic v4's Dice Tray buttons: x1 to x16. */
  @Override void dice(int n) throws Exception { press(map("Dice Tray"), "x" + n); }

  /** "Ignore a flag (chat only)", Epic v4's chat line for a flag ignored, once per flag. Epic v4 4.0.8's own command
   *  shows the picture "flaghex v2.png", which the module lacks (a broken picture: Mark, 18 Dec 2026), so the line is
   *  written here in Epic v4's own words with its flag die face (flg.png). */
  @Override void ignoreFlags(Piece p, int n) throws Exception {
    if (p == null || n < 1) return;
    as(p.side);
    String img = gm.getDataArchive().contains("images/flaghex v2.png") ? "flaghex v2.png" : "flg.png";   // a later Epic v4 with the picture: its own
    for (int i = 0; i < n; i++) onEdt(() -> {
      VASSAL.command.Command c = new VASSAL.build.module.Chatter.DisplayText(gm.getChatter(), "* <img src=\"" + img + "\" width=\"22\" height=\"22\"> "
        + VASSAL.build.module.GlobalOptions.getInstance().getPlayerId() + " ignore <b>1</b> flag *");
      c.execute(); send(c); return null; });
  }

  /** Epic v4's Leader Check: its main map key (the attack marker on the exposed leader's hex offers it once the hits
   *  are on), which rolls the one or two dice in the Dice Tray. */
  @Override void leaderCheck(Combat.Roll r) throws Exception {
    VASSAL.build.module.map.MassKeyCommand lc = null;
    for (VASSAL.build.module.map.MassKeyCommand k : gm.getAllDescendantComponentsOf(VASSAL.build.module.map.MassKeyCommand.class))
      if (String.valueOf(k.getConfigureName()).startsWith("Leader Check on current exposed leader")) lc = k;
    if (lc == null) { problem("Epic v4 has no Leader Check"); return; }
    final VASSAL.build.module.map.MassKeyCommand k = lc;
    onEdt(() -> { k.apply(); return null; });
    waitQuiet(800);
  }

  /** The screen sections where the UE game put the Guerrilla counters at the start (its log.extra.GS lines, read from a
   *  game of its own played up to the first turn), as v4's prompt names them. */
  List<String> guerrilla;
  List<String> guerrillaSections() {
    if (guerrilla != null) return guerrilla;
    guerrilla = new ArrayList<>();
    try {
      Game t = new Game(sc, new Random(0));
      t.applyRecorded(Action.decode(log.history.get(0)));
      for (int i = 1; i < log.history.size() && t.turnNumber() <= 1 && i < 10; i++) {
        t.applyRecorded(Action.decode(log.history.get(i)));
        for (Msg m : t.logMsgs()) if (m.key.equals("log.extra.GS") && m.args.length > 1) guerrilla.add(screen((Side) m.args[0], String.valueOf(m.args[1])));
        if (!guerrilla.isEmpty()) break;
      }
    } catch (Exception e) { problem("the UE game's Guerrilla counters could not be read: " + e); }
    return guerrilla;
  }
  /** A side's section (LEFT, CENTER, RIGHT) as v4 names it on the screen: the top player's Left is the screen's Right. */
  static String screen(Side s, String section) {
    if (section.equals("CENTER")) return "Center";
    boolean left = section.equals("LEFT"); if (s == Side.TOP) left = !left;
    return left ? "Left" : "Right";
  }

  /** v4's set-up questions, answered as the UE game played: where the Guerrilla counters go. */
  @Override boolean answer(java.awt.Dialog w, java.awt.Container c, String text) {
    if (!text.contains("to receive a Guerrilla counter")) return false;
    List<String> want = guerrillaSections();
    String item = want.size() == 1 ? want.get(0) : want.size() == 2 ? want.get(0) + " & " + want.get(1) : null;
    javax.swing.JComboBox<?> cb = item == null ? null : combo(c, item);
    if (cb == null && want.size() == 2) cb = combo(c, item = want.get(1) + " & " + want.get(0));
    javax.swing.AbstractButton ok = find(c, "OK", false);
    if (cb == null || ok == null) { problem("v4 asks where the Guerrilla counters go, and offers no " + want + combos(c)); return false; }
    final javax.swing.JComboBox<?> box = cb; final String pick = item;
    javax.swing.SwingUtilities.invokeLater(() -> { for (int i = 0; i < box.getItemCount(); i++) if (pick.equals(String.valueOf(box.getItemAt(i)))) box.setSelectedIndex(i); ok.doClick(0); });
    say.println("dialog: Guerrilla counters to screen " + pick);
    return true;
  }

  /** The side's hand window open, as its player has it: Epic v4's hand buttons chain named keys, and with the module's
   *  "hot keys on closed windows: Never" a button in a closed hand window ignores them (Draw &amp; End Turn stops halfway). */
  @Override void showHand(Side s) throws Exception {
    if (handMap(s).getView().isShowing()) return;
    VASSAL.build.module.Map m = handMap(s);
    onEdt(() -> { m.getLaunchButton().doClick(0); return null; });
    waitQuiet(300);
  }

  // ====================================================================================================================
  // the cards

  int msgsSeen;
  List<Msg> stepMsgs = new ArrayList<>();
  List<Card> stepRackBefore = new ArrayList<>();
  boolean saidThisStep(String key) { for (Msg m : stepMsgs) if (m.key.equals(key)) return true; return false; }
  boolean dealt, played, turnBegun;
  final Map<Side, List<Card>> dealDiscards = new EnumMap<>(Side.class);
  final List<Card> dealtExtra = new ArrayList<>();
  /** A card discarded from the hand after the deal, with the card's own Discard. */
  void discardDealt(Side s, Card c) throws Exception {
    as(s); showHand(s);
    GamePiece card = cardIn(handMap(s), c);
    if (card != null && keyNamed(card, "Discard & End Turn") != null) { key(card, "Discard & End Turn"); waitQuiet(500); return; }   // Napoleon's Scout (its End Turn waits for it)
    if (card == null || keyNamed(card, "Discard") == null) { problem("the deal's discard: no " + c.title + " to discard in v4's " + v4side.get(s) + " Hand" + (card == null ? "" : " (" + describeKeys(card) + ")")); return; }
    key(card, "Discard"); waitQuiet(500);
  }
  Card handCard, rackCard;
  /** The hand as the turn began (Napoleon's Scout: both cards kept, one card discarded from the hand). */
  List<Card> turnStartHand = new ArrayList<>();
  boolean napScout;
  String scoutPlace;   // the section of this turn's Scout card
  final Map<Side, List<Card>> rackTurn = new EnumMap<>(Side.class);

  @Override void playCard(Side s, List<Card> before, List<Card> after) { }   // Epic: both cards at once (epicCards)

  /** The live bridge: the other player's steps are read, not made here: their log lines are seen (a Napoleon's Scout of
   *  theirs is not this player's next turn's: the bridge test, 22 Dec 2026). */
  @Override void seen() {
    super.seen(); if (bridgeSide == null) return;
    List<Msg> msgs = g.logMsgs();
    for (int i = msgsSeen; i < msgs.size(); i++) if (msgs.get(i).key.equals("log.handsDealt")) dealt = true;   // (dealt in v4 already)
    msgsSeen = msgs.size();
  }
  /** The live bridge, Back: the turn's cards and their end-of-turn notes as they were before the step (a step taken
   *  back and made again would count a card's unused stars twice: the bridge test, 25 Dec 2026). */
  @Override Object[] snapshot() {
    Object[] b = super.snapshot();
    Object[] e = { handCard, rackCard, played, turnBegun, scoutPlace, napScout, zoneDrawLost, handEnd, rackEnd, ueEnds == null ? null : ueEnds.clone(),
      new ArrayList<>(starsUnusedBy), new ArrayList<>(turnStartHand), dealt };
    return new Object[] { b, e };
  }
  @SuppressWarnings("unchecked")
  @Override void restore(Object[] s, Game back) {
    Object[] e = (Object[]) s[1];
    handCard = (Card) e[0]; rackCard = (Card) e[1]; played = (Boolean) e[2]; turnBegun = (Boolean) e[3]; scoutPlace = (String) e[4]; napScout = (Boolean) e[5];
    zoneDrawLost = (Integer) e[6]; handEnd = (Card) e[7]; rackEnd = (Card) e[8]; ueEnds = (Card[]) e[9];
    starsUnusedBy.clear(); starsUnusedBy.addAll((List<Card>) e[10]); turnStartHand = new ArrayList<>((List<Card>) e[11]); dealt = (Boolean) e[12];
    super.restore((Object[]) s[0], back);   // (its seen() counts the log lines of the game without the step)
  }
  @Override String drawOneText() { return "Draw Command card"; }   // (Epic v4: the hand's "Draw a Command Card")
  @Override void otherTurnOver() {
    turnCard = null; handCard = null; rackCard = null; played = false; scoutPlace = null; napScout = false; zoneDrawLost = 0; handEnd = null; rackEnd = null; ueEnds = null; starsUnusedBy.clear();
  }
  @Override void epicCards(Side actor, Action act, Map<Side, List<Card>> handsBefore, List<Card> rackBefore) throws Exception {
    List<Msg> msgs = g.logMsgs();
    boolean deal = false;
    for (int i = msgsSeen; i < msgs.size(); i++) if (msgs.get(i).key.equals("log.handsDealt")) deal = true;
    stepMsgs = new ArrayList<>(msgs.subList(msgsSeen, msgs.size()));
    for (Msg m : stepMsgs) if (m.key.equals("log.starsUnused") && m.args.length > 1 && m.args[1] instanceof Card) starsUnusedBy.add((Card) m.args[1]);
    stepRackBefore = new ArrayList<>(rackBefore);
    msgsSeen = msgs.size();
    if (deal && !dealt) { dealt = true; if (bridgeSide == null) deal(); }   // (a live room: dealt in v4 by the side that moves first, hostOpeningHand)
    // the cards of this turn, as they leave the hand and the rack
    List<Card> fromHand = minus(handsBefore.get(actor), g.hand(actor)), fromRack = minus(rackBefore, g.rack());
    if (act.type == Action.Type.PLAY_CARD && fromHand.size() == 1) { turnCard = handCard = fromHand.get(0); turnStartHand = new ArrayList<>(handsBefore.get(actor)); }
    if (saidThisStep("log.scoutKeepBoth")) napScout = true;
    if (fromRack.size() == 1) rackCard = fromRack.get(0);
    Card[] cs = g.epicCards();
    if (played || cs == null || handCard == null) return;
    for (int i = 0; i < cs.length; i++) if (cs[i] == null || g.epicPlace(i) == null) return;   // a card or a section still to choose
    played = true; turnBegun = true;
    turnCard = handCard;
    List<Integer> order = new ArrayList<>(); for (int i = 0; i < cs.length; i++) if (cs[i] != null) order.add(i);
    if (g.rackTakenFirst() != null || (cs.length > 1 && cs[0] == rackCard && cs[1] != rackCard)) Collections.reverse(order);
    for (int i : order) {
      if (g.epicEndAs(i) != null && g.epicEndAs(i).isScout()) scoutPlace = g.epicPlace(i);   // (a Counter-attack copying a Scout: Epic v4 scouts too)
      play(actor, cs[i], cs[i] == handCard && !(cs[i] == rackCard && i == 1), g.epicPlace(i));
    }
    // two cards in one section (Epic v4 greys the second play out; dragged): v4 keeps one card's end-of-turn flags per
    // section card zone (SaveForEndofTurn: zTacDraw), the last one's, so the first card's own Tactician draw is lost,
    // drawn after the turn end from the hand as v4's players would
    for (int i : order) { if (cs[i] == handCard && handEnd == null) handEnd = g.epicEndAs(i); else rackEnd = g.epicEndAs(i); }
    ueEnds = new Card[cs.length]; for (int i = 0; i < cs.length; i++) ueEnds[i] = cs[i] == null ? null : g.epicEndAs(i);
    if (order.size() == 2) {
      Card a = cs[order.get(0)], b = cs[order.get(1)]; String pa = g.epicPlace(order.get(0));
      a = g.epicEndAs(order.get(0)); b = g.epicEndAs(order.get(1));
      if (!"CIC".equals(pa) && pa.equals(g.epicPlace(order.get(1))) && a.drawsTactician() && !b.drawsTactician() && a != Card.ELAN) zoneDrawLost = 1;
    }
  }
  /** Tactician draws Epic v4 will not deal at this turn's end (two cards in one section's zone). */
  int zoneDrawLost;
  /** The turn's cards in the UE game's own order (its epicCards, as they end the turn): the order it draws in. */
  Card[] ueEnds;
  /** The cards whose Corps Command Stars went unused this turn, in the order the UE game draws in lieu of them. */
  final List<Card> starsUnusedBy = new ArrayList<>();
  /** The end-of-turn card of the hand card and the rack card (a Counter-attack's copy, CA_END). */
  Card handEnd, rackEnd;

  /** A card played from the hand or the Courier Rack to its section's slot (or in front of the C-i-C). */
  void play(Side s, Card c, boolean fromHand, String place) throws Exception {
    VASSAL.build.module.Map m = fromHand ? handMap(s) : map("Courier Rack");
    GamePiece card = cardIn(m, c);
    if (card == null) { problem("no " + c.title + " in v4's " + m.getMapName() + " to play"); return; }
    String k = playKey(s, place);
    as(s); showHand(s);
    for (int i = 0; i < 20 && keyNamed(card, k) == null; i++) waitQuiet(250);   // v4 still settling the last card's play
    if (keyNamed(card, k) == null) for (KeyCommand kc : keys(card))   // Counter-attack copying a multi-section card: Epic v4 plays it to a C-i-C slot
      if (kc.getName() != null && (kc.getName().startsWith("Play to CiC") || kc.getName().startsWith("Play for CiC"))) { debug(c.title + ": " + kc.getName() + " for " + k); k = kc.getName(); break; }
    KeyCommand kc0 = keyNamed(card, k);
    if ((kc0 == null || !kc0.isEnabled()) && !"CIC".equals(place)) {
      // no play command offered (a first-turn Counter-attack, nothing to copy: Epic v4 hides its plays), or it is greyed
      // out (Epic v4 takes one Commander-in-Chief card per section: "CiC play - Right occupied", where the UE rules let
      // a Tactic card and a Take Command card for that section go together): the player drags the card to the section's
      // card zone, as here, beside a card already there
      Point at = zoneCentre("Cmd" + screen(s, place));
      if (at != null && kc0 != null) at = new Point(at.x + 40, at.y + 20);
      if (at == null) { problem(c.title + " in v4's " + m.getMapName() + " has no \"" + k + "\" and v4 has no card zone for " + place + " (" + describeKeys(card) + ")"); return; }
      move(Collections.singletonList(card), map(MAIN), at);
      waitQuiet(500);
      debug("dragged " + c.title + " from " + m.getMapName() + " to " + place + " at " + at);
      return;
    }
    if (keyNamed(card, k) == null) {
      StringBuilder pr = new StringBuilder();
      for (String q : new String[] { "Side", "handSide", "inHand", "Obscured", "CardAction_Level", "gActiveSide", "gCiCPlayStatus", "handSection", "CurrentZone", "playerSide" }) pr.append(' ').append(q).append('=').append(onEdt(() -> card.getProperty(q)));
      problem(c.title + " in v4's " + m.getMapName() + " has no \"" + k + "\" (" + describeKeys(card) + ";" + pr + ")"); return;
    }
    key(card, k);
    waitQuiet(500);
    debug("played " + c.title + " from " + m.getMapName() + ": " + k);
  }
  /** The middle of a named zone of the main map's board (Epic v4's card zones, CmdLeft and so on). */
  Point zoneCentre(String name) throws Exception {
    return (Point) onEdt(() -> {
      for (VASSAL.build.module.map.boardPicker.Board b : map(MAIN).getBoards()) {
        if (!(b.getGrid() instanceof VASSAL.build.module.map.boardPicker.board.ZonedGrid)) continue;
        for (VASSAL.build.module.map.boardPicker.board.mapgrid.Zone z : ((VASSAL.build.module.map.boardPicker.board.ZonedGrid) b.getGrid()).getZonesList())
          if (name.equals(z.getName())) { java.awt.Rectangle r = z.getBounds(); return new Point((int) r.getCenterX(), (int) r.getCenterY()); }
      }
      return null;
    });
  }
  /** v4's command for a section: its screen side (the top player's Left is the screen's right). */
  String playKey(Side s, String place) {
    if ("CIC".equals(place)) return "Play for CiC";
    if ("CENTER".equals(place)) return "Play to Center";
    boolean left = "LEFT".equals(place);
    if (s == Side.TOP) left = !left;
    return left ? "Play to Screen Left" : "Play to Screen Right";
  }

  /** v4's deal, steered to the UE game's hands, Tactician cards and Courier Rack. */
  void deal() throws Exception {
    Side first = sc.first != null ? sc.first : Side.BOTTOM;
    List<String> cmd = new ArrayList<>(names(g.rack())), tac = new ArrayList<>();   // v4 deals the Courier Rack first
    // (the cards discarded since the deal, before any card is played: the deal's discards, Napoleon's side's; UE may
    // have made them already, in the step that dealt)
    Side nap = null; for (Map.Entry<Side, String> e : sc.iconic.entrySet()) if ("NAPOLEON".equals(e.getValue())) nap = e.getKey();
    if (nap != null) for (Card c : g.discardPile()) if (!dealDiscards.getOrDefault(nap, Collections.emptyList()).contains(c)) { dealtExtra.add(c); dealDiscards.computeIfAbsent(nap, k -> new ArrayList<>()).add(c); }
    // (v4 deals the Allies' hand, then the French's, whoever moves first: DrawAllies, then DrawFrench; EPIC03, French first)
    Side allies = "Allies".equals(v4side.get(Side.TOP)) ? Side.TOP : Side.BOTTOM;
    for (Side s : new Side[] { allies, allies.other() }) { cmd.addAll(names(g.hand(s))); cmd.addAll(names(dealDiscards.getOrDefault(s, Collections.emptyList()))); tac.addAll(tacNames(g.tacticianHand(s))); }
    steerStream(cmdDeck, cmd); steerStream(tacDeck, tac);
    if (!pressDeal(first)) return;
    checkStreams("the deal"); checkSteered("the deal");
    // the card a side discards after the deal (Napoleon, Iconic: one more, then one discarded), as UE's player chose
    for (Map.Entry<Side, List<Card>> e : dealDiscards.entrySet()) for (Card c : e.getValue()) discardDealt(e.getKey(), c);
    dealDiscards.clear();
    if (DEBUG) onEdt(() -> {
      for (Side s : Side.values()) for (GamePiece p : pieces(handMap(s))) {
        String by = null; for (GamePiece q = p; q instanceof Decorator; q = ((Decorator) q).getInner()) if (q instanceof Obscurable) by = String.valueOf(get(q, "obscuredBy"));
        debug("hand " + v4side.get(s) + " " + name(p) + " obscuredBy=" + by + " me=" + VASSAL.build.GameModule.getUserId() + " side=" + VASSAL.build.module.PlayerRoster.getMySide() + " keys=" + describeKeys(p));
      }
      return null; });
    checkHands(); checkRack();
  }
  /** Epic v4's "Deal Cards (2 Player Game)", pressed by the side that moves first; false when v4 offers none. */
  boolean pressDeal(Side first) throws Exception {
    as(first); showHand(first);
    GamePiece t = tag(first);
    if (t != null && keyNamed(t, "Deal Cards (2 Player Game)") == null) {
      // (a set-up with Corps Commanders' tags as well: the side's tag that offers the deal)
      for (GamePiece v : pieces(map(MAIN))) if (String.valueOf(v.getProperty("BasicName")).startsWith("side ") && v4side.get(first).equals(v.getProperty("Side"))) {
        debug("tag " + v.getProperty("BasicName") + " @" + v.getPosition() + ": " + describeKeys(v) + " dSetup=" + v.getProperty("dSetup") + " dStart=" + v.getProperty("dStart") + " Side=" + v.getProperty("Side") + " gActiveSide=" + v.getProperty("gActiveSide") + " setting " + v.getProperty("gAlliesSettingUp") + "/" + v.getProperty("gFrenchSettingUp") + " counts " + v.getProperty("gAlliesCount") + "/" + v.getProperty("gFrenchCount") + "/" + v.getProperty("zHandCount"));
        if (keyNamed(v, "Deal Cards (2 Player Game)") != null) { t = v; break; }
      }
    }
    if (t != null && keyNamed(t, "Deal Cards (2 Player Game)") == null) twoPlayers();
    if (t == null || keyNamed(t, "Deal Cards (2 Player Game)") == null) { problem("v4 offers no Deal Cards (" + (t == null ? "no tag" : describeKeys(t)) + ")"); return false; }
    key(t, "Deal Cards (2 Player Game)");
    waitQuiet(1500);
    return true;
  }

  // ====================================================================================================================
  // a live Epic v4 room (the bridge): each player sits down, sets up and (the side that moves first) deals, as in v4

  /** This side's C-i-C takes his seat as an Epic v4 player does on joining (v4's joinActions) and confirms the side's
   *  set-up on its tag ("click to set up"). The room's game is the truth: v4's own Scenario Options stand. */
  @Override void hostSeat() throws Exception {
    Side s = hostSide; as(s);
    onEdt(() -> { gm.fireKeyStroke(VASSAL.tools.NamedKeyStroke.of("joinActions")); return null; });
    waitQuiet(800);
    markerHome();
    confirmSetup(s);
    if (!sc.motherRussia.isEmpty()) note("Mother Russia is rolled in Epic v4 by each side's player");
    note("took the seat of " + v4side.get(s) + " and set its side up");
  }
  /** The side's "click to set up" on its tag, while the tag still asks for it. */
  void confirmSetup(Side s) throws Exception {
    as(s);
    GamePiece t = (GamePiece) onEdt(() -> tag(s));
    Object d = t == null ? null : t.getProperty("dSetup");
    if (d != null && String.valueOf(d).contains("SETUP")) sendKey(t, "clickSetup");
    debug("set-up of " + v4side.get(s) + ": " + d + " -> " + (t == null ? null : t.getProperty("dSetup")));
  }
  /** Epic v4 has one deck, so no choice on a set-up screen. */
  @Override void chooseDeck() { note("Epic v4 plays its own deck"); }
  /** The deal: Epic v4 deals both hands and the Courier Rack at once, by the side that moves first, once both sides are
   *  set up (the other player sits down and sets up first). */
  @Override void hostOpeningHand() throws Exception {
    Side first = sc.first != null ? sc.first : Side.BOTTOM;
    if (handHeld(hostSide)) { note("the hands are already dealt in the room's game"); return; }
    confirmSetup(hostSide);   // (a set-up confirmed before the other player came in may not have held)
    if (hostSide != first) { note("the deal is the " + v4side.get(first) + " C-i-C's, in Epic v4"); return; }
    for (int i = 0; i < 1200; i++) {   // (up to ten minutes for the other side's set-up)
      GamePiece o = (GamePiece) onEdt(() -> tag(first.other()));
      Object d = o == null ? null : o.getProperty("dSetup");
      if (o != null && (d == null || !String.valueOf(d).contains("SETUP")) && !settingUp(first.other())) break;   // (and its Mother Russia done)
      Thread.sleep(500);
    }
    if (pressDeal(first)) note("dealt the hands and the Courier Rack");
  }

  /** A set-up for more players (Raab, Möckern, Friedland: Corps Commanders' hands): Epic v4's Player Count set to 2, as
   *  a C-i-C does before the deal ("2 Players"; the deal offers "Deal Cards (2 Player Game)" only then). */
  void twoPlayers() throws Exception {
    GamePiece tg = tag(sc.first != null ? sc.first : Side.BOTTOM);
    GamePiece pc = (GamePiece) onEdt(() -> {   // (each hand window has its own count: the one beside the deal's tag)
      GamePiece any = null;
      for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece p : pieces(m)) if (keyNamed(p, "2 Players") != null) { if (tg != null && m == tg.getMap()) return p; if (any == null) any = p; }
      return any;
    });
    debug("deal tag on " + (tg == null || tg.getMap() == null ? null : tg.getMap().getMapName() + " @" + tg.getPosition() + " zone " + tg.getProperty(VASSAL.counters.BasicPiece.CURRENT_ZONE)) + "; 2 Players on " + onEdt(() -> { StringBuilder b = new StringBuilder();
      for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) for (GamePiece p : pieces(m)) if (keyNamed(p, "2 Players") != null) b.append(m.getMapName()).append(" @").append(p.getPosition()).append(" zone ").append(p.getProperty(VASSAL.counters.BasicPiece.CURRENT_ZONE)).append("; ");
      for (VASSAL.build.module.properties.GlobalProperty mp : VASSAL.build.GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class))
        if (mp.getConfigureName().equals("zHandCount")) b.append(" zHandCount in ").append((mp.getAncestor() instanceof VASSAL.build.module.map.boardPicker.board.mapgrid.Zone ? ((VASSAL.build.module.map.boardPicker.board.mapgrid.Zone) mp.getAncestor()).getName() : String.valueOf(mp.getAncestor()))).append('=').append(mp.getPropertyValue());
      return b.toString(); }));
    if (pc == null) { debug("no Player Count piece offers 2 Players"); return; }
    key(pc, "2 Players");
    waitQuiet(1000);
    debug("player count set to 2: " + onEdt(() -> { StringBuilder b = new StringBuilder();
      for (VASSAL.build.module.properties.GlobalProperty mp : VASSAL.build.GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class))
        if (mp.getConfigureName().matches("zHandCount|gHandCount|gAlliesCount|gFrenchCount|gStarted")) b.append(mp.getConfigureName()).append('=').append(mp.getPropertyValue()).append(' ');
      return b.toString(); }) + " keys " + describeKeys(pc));
  }

  /** Epic v4's Scout widget, when its Scout card offers a special choice (Medellín's Guerrilla counter in place of the
   *  Scout's two-card draw): the choice the UE player made. */
  void scoutChoice(Side s) throws Exception {
    GamePiece gac = null, std = null;
    for (GamePiece p : pieces(handMap(s))) {
      if ("Scout Option2".equals(name(p))) gac = p;
      if ("Scout Option1".equals(name(p))) std = p;
    }
    if (gac == null && std == null) return;
    if (saidThisStep("log.guerrillaGained")) {
      if (gac == null) { problem("UE took a Guerrilla counter but v4 offers none"); return; }
      String sec = null;
      for (String k : new String[] { "Screen Left", "Center", "Screen Right" }) if (keyNamed(gac, k) != null) { if (sec == null) sec = k; else sec = ""; }
      if (sec != null && sec.isEmpty()) {   // more than one section: the Scout card's
        sec = null;
        if (scoutPlace != null) sec = "CENTER".equals(scoutPlace) ? "Center" : playKey(s, scoutPlace).replace("Play to ", "");
      }
      if (sec == null) { problem("v4's Guerrilla choice offers no section (" + describeKeys(gac) + ")"); return; }
      key(gac, sec);
    } else {
      if (std == null) { problem("UE made the Scout's two-card draw but v4 offers no such choice"); return; }
      sendKey(std, "clickAction");
    }
    waitQuiet(1000);
  }

  /** Epic v4's Square Action: the hand's cards attached to its controls, one chosen by Random(cards) (steered to the
   *  UE game's card), onto the Square Track. */
  @Override void square(Side s, Card c) throws Exception {
    as(s); showHand(s);
    boolean[] hit = pickAttached(c);
    pressTip(handMap(s), "Put a random Command Card on the Square Track");
    waitQuiet(800);
    rng.pick = null;
    if (!hit[0]) problem("the square card of " + v4side.get(s) + ": v4 did not choose " + c.title);
  }
  /** Steers Epic v4's next Random(n) over a hand's attached cards (its random square card and random discard) to this card. */
  boolean[] pickAttached(Card c) {
    boolean[] hit = { false };
    rng.pick = bound -> {
      for (GamePiece p : pieces(map(MAIN))) for (GamePiece q = p; q instanceof Decorator; q = ((Decorator) q).getInner()) {
        if (!(q instanceof VASSAL.counters.Attachment)) continue;
        List<GamePiece> l = ((VASSAL.counters.Attachment) q).getAttachList();
        if (l.size() != bound) continue;
        for (int i = 0; i < l.size(); i++) if (norm(name(l.get(i))).equals(norm(c.title))) { hit[0] = true; return i; }
      }
      if (DEBUG) say.println("  . pick(" + bound + "): no attachment of that size holds " + c.title);
      return -1;
    };
    return hit;
  }
  /** A scenario rule's random loss of a Command card (Medellín: the Spanish hand shrinks as their units fall, UE's
   *  log.handLoss): the hand's Special Actions "Discard a Command card", steered to the UE game's card. */
  @Override boolean lostOther(Side s, Card c, Action act) throws Exception {
    if (act.type == Action.Type.CHOOSE_CARD && !turnBegun) {   // the deal's discard (Napoleon, Iconic)
      if (!dealt) { dealDiscards.computeIfAbsent(s, k -> new ArrayList<>()).add(c); return true; }   // (made once v4 has dealt)
      if (dealtExtra.remove(c)) return true;   // (discarded in v4 with the deal)
      discardDealt(s, c); return true;
    }
    if (!saidThisStep("log.handLoss")) return false;
    as(s); showHand(s);
    VASSAL.build.module.DoActionButton discard = null;
    for (VASSAL.build.module.DoActionButton d : handMap(s).getAllDescendantComponentsOf(VASSAL.build.module.DoActionButton.class))
      if ("Discard a Command card".equals(d.getAttributeValueString("text"))) discard = d;
    if (discard == null) { problem("Epic v4's " + v4side.get(s) + " Hand has no Discard a Command card"); return true; }
    boolean[] hit = pickAttached(c);
    final VASSAL.build.module.DoActionButton d = discard;
    onEdt(() -> { d.getLaunchButton().doClick(0); return null; });
    waitQuiet(800);
    rng.pick = null;
    if (!hit[0]) problem("the card " + v4side.get(s) + " lost: Epic v4 did not discard " + c.title);
    return true;
  }

  /** The Scout's two cards in the side's Scout Draw Window: the one the UE player kept goes to the hand (v4's "Draw to
   *  CiC"); v4 discards the other itself. */
  void scoutKeep(Side s, Card keep) throws Exception {
    VASSAL.build.module.Map w = map(v4side.get(s) + " Scout Draw Window");
    GamePiece pick = null;
    if (w != null) for (GamePiece p : pieces(w)) if (pick == null && norm(name(p)).equals(norm(keep.title))) pick = p;
    if (pick == null) { problem("the kept Scout card " + keep.title + " is not in v4's Scout Draw Window (" + (w == null ? "no window" : describe(pieces(w))) + ")"); return; }
    key(pick, "Draw to CiC");
    waitQuiet(1000);
    if (DEBUG) for (GamePiece p : pieces(w)) debug("left in the Scout Draw Window: " + name(p) + " keys=" + describeKeys(p));
  }

  /** A Tactician card the UE game drew that Epic v4's turn end did not deal: the hand's Special Actions "Draw Tactician
   *  card" (the menu Epic v4 gives for scenario rules and corrections). */
  @Override void tacticianDrawsLeft(Map<Side, List<Tactician>> before) throws Exception {
    for (Side s : Side.values()) for (Tactician t : tacMissing(s)) {
      Deck d = deck(tacDeck); boolean held = false;
      if (d != null) for (int i = 0; i < d.getPieceCount(); i++) if (norm(name(d.getPieceAt(i))).equals(norm(t.title))) held = true;
      if (!held) { problem(v4side.get(s) + " Hand lacks " + t.title + ", which Epic v4's Tactician deck no longer holds"); continue; }
      as(s); showHand(s);
      VASSAL.build.module.map.MassKeyCommand draw = null;
      for (VASSAL.build.module.map.MassKeyCommand k : handMap(s).getAllDescendantComponentsOf(VASSAL.build.module.map.MassKeyCommand.class))
        if ("Draw a Tactician Card".equals(k.getConfigureName())) draw = k;
      if (draw == null) { problem("Epic v4's " + v4side.get(s) + " Hand has no Draw Tactician card"); continue; }
      steerDraw(tacDeck, Collections.singletonList(t.title));
      final VASSAL.build.module.map.MassKeyCommand k = draw;
      onEdt(() -> { k.apply(); return null; });
      waitQuiet(500);
      checkSteered("the Tactician draw of " + v4side.get(s));
    }
  }

  /** A leader who left the battlefield without giving a banner (a retreat off the board): beside his own side's banner
   *  track, past its last slot (Epic v4's tracks have no spare slots beyond the scenario's banner count). */
  /** A Tactician card played to the battlefield, as Epic v4's players do it (Medellín, Mark 18 Dec 2026: "you aren't
   *  placing the TC marker on the benefitting unit, nor clearing them or the Tactician cards after they are played"):
   *  "Play Card Action" puts the card in its section's TC box and Epic v4 drops a Tactician Card Marker beside it; the
   *  marker goes onto the unit the card helped (its "Apply Tactician Card" marks the unit, which Epic v4 clears at the
   *  turn's end, and deletes the marker), any other unit it helped gets the unit's own "Apply Tactician Card", a marker
   *  with no unit to go to is cleared, and the card goes to the Tactician discards. */
  @Override void playTac(Side s, Tactician t) throws Exception {
    Set<String> markersBefore = new HashSet<>(); for (GamePiece m : tcMarkers()) markersBefore.add(m.getId());
    super.playTac(s, t);
    GamePiece card = null;
    for (GamePiece c : pieces(map(MAIN))) if (isTactician(c) && !(c.getParent() instanceof Deck) && norm(name(c)).equals(norm(t.title))) card = c;
    if (card == null) return;   // a default action, or a card Epic v4 already put away (Capable Tactician)
    GamePiece marker = null; for (GamePiece m : tcMarkers()) if (!markersBefore.contains(m.getId())) marker = m;
    List<GamePiece> units = new ArrayList<>(); List<Piece> helped = new ArrayList<>();
    for (Piece p : g.pieces()) if (g.tacticiansOn(p).contains(t) && tacMarked.add(p.id + ":" + t.name())) { GamePiece v = byId(v4.get(p.id)); if (v != null && v.getMap() == map(MAIN)) { units.add(v); helped.add(p); } }
    as(s);
    // Leader Unit Reform: Epic v4's marker rolls the two reform dice itself as it is applied (its "Leader Unit Reform"
    // chat line), so the UE game's reform roll goes to it, not to the Dice Tray
    if (t == Tactician.LEADER_UNIT_REFORM && marker != null && !units.isEmpty()) {
      Combat.Roll r = lurRoll; if (r == null) for (Combat.Roll x : g.rolls) if (x.title != null && x.title.key.equals("roll.reform") && !lurDone.contains(x)) r = x;
      if (r != null) { for (Types.Face f : r.faces) rng.queue.add(face(f)); lurDone.add(r); lurRoll = null; }
      for (Piece p : helped) shownBlocks.put(p.id, p.blocks);   // Epic v4's marker rallies the blocks itself (not again as Recover Hit)
    }
    // the card to the Tactician discards first: while it lies beside its marker, the marker offers only "Return to Hand"
    GamePiece on = byId(card.getId());
    if (on != null && on.getMap() == map(MAIN)) {
      stroke(on, 68, 130); waitQuiet(200);
      on = byId(card.getId());
      if (on != null && on.getMap() == map(MAIN)) problem(t.title + " stayed on the battlefield after its play");
    }
    if (marker == null) return;
    if (units.isEmpty()) { stroke(marker, 86, 130); waitQuiet(200); }
    else {
      for (GamePiece u : units.subList(0, units.size() - 1)) for (KeyCommand k : keys(u)) if (k.getName() != null && k.getName().startsWith("Apply Tactician Card") && !k.getName().contains("Leader")) { final GamePiece uu = u; onEdt(() -> { send(uu.keyEvent(k.getKeyStroke())); return null; }); break; }
      move(Collections.singletonList(marker), map(MAIN), units.get(units.size() - 1).getPosition());
      waitQuiet(200);
      GamePiece still = byId(marker.getId());
      if (still != null && still.getMap() != null) { stroke(still, 80, 520); waitQuiet(200); }
    }
    GamePiece still = byId(marker.getId());
    if (still != null && still.getMap() != null) problem("the Tactician Card Marker of " + t.title + " stayed on the battlefield");
  }
  void stroke(GamePiece p, int code, int mods) throws Exception { onEdt(() -> { send(p.keyEvent(KeyStroke.getKeyStroke(code, mods))); return null; }); }
  /** A March Move, marked with Epic v4's own March Move command (its star on the unit, cleared at the turn's end; Mark,
   *  18 Dec 2026: "place march moves markers when used!"). A Leader marching alone takes "March Move (Leader)"; a Leader
   *  riding with a marching unit goes with it unmarked, as in Epic v4. */
  @Override void marchMark(Piece p, GamePiece v) throws Exception {
    boolean leader = p.isLeader();
    if (leader && !p.detachOrdered && g.unitAt(p.hex) != null) return;
    // the card's own Corps Command Star, dropped on the unit (Epic v4 lays three stars by the card in its section and
    // counts those still there at the turn's end: three left = the Card Draw option, a Tactician card in lieu)
    String place = p.orderIdx >= 0 ? g.epicPlace(p.orderIdx) : null;
    String sec = place == null || place.equals("CIC") ? null : screen(p.side, place);
    GamePiece star = null; StringBuilder seen = new StringBuilder();
    for (GamePiece q : pieces(map(MAIN))) if ("March Move marker".equals(name(q))) {
      Object qs = q.getProperty("Section"); seen.append(qs).append(' ');
      if (sec == null ? star == null : sec.equals(String.valueOf(qs))) star = q;
    }
    if (star != null) {
      final String id = star.getId();
      move(Collections.singletonList(star), map(MAIN), v.getPosition());
      waitQuiet(200);
      GamePiece left = byId(id);
      debug("march move " + p.label() + ": star of " + sec + " (stars " + seen.toString().trim() + ") -> TCstate " + v.getProperty("TCstate_Level") + (left != null && left.getMap() != null ? ", star still down" : ""));
      if (!"1".equals(String.valueOf(v.getProperty("TCstate_Level")))) return;
    } else debug("march move " + p.label() + ": no star for " + sec + " (stars " + seen.toString().trim() + ")");
    for (KeyCommand k : keys(v)) {
      String n = k.getName(); if (n == null || !n.startsWith("March Move")) continue;
      if (n.contains("(Leader)") != leader) continue;
      onEdt(() -> { send(v.keyEvent(k.getKeyStroke())); return null; }); waitQuiet(100);
      debug("march move " + p.label() + ": " + n + " -> TCstate " + v.getProperty("TCstate_Level"));
      return;
    }
    problem(p.label() + " made a March Move but Epic v4 offers no March Move for it");
  }
  /** A Guerrilla counter played against the active side's card (Mark, 18 Dec 2026: "don't forget to update the game when
   *  a Guerrilla Action counter is used"): the Spanish player plays it from Epic v4's Guerrilla Action store (Ctrl+P on
   *  the store, which takes one from the store's count and lays the counter on the card), and the active player rolls
   *  its defence die with the counter's "Roll to Defend"; Epic v4 then removes the counter on a sabre or cancels the
   *  card. Without the separate roll option UE logs play and roll as one line: the counter goes down just before. */
  @Override void otherMsg(Msg m) throws Exception {
    if (m.key.equals("log.motherRussiaBlock") || m.key.equals("log.motherRussiaMarker") || m.key.equals("log.motherRussiaCossack") || m.key.equals("log.motherRussiaWorks")) { mrResult(m); return; }
    if (m.key.equals("log.guerrillaPlayed") && m.args.length > 1 && m.args[0] instanceof Side) guerrillaCounter((Side) m.args[0], m.args[1]);
    if (m.key.equals("log.ironWill") && m.args.length > 1 && m.args[0] instanceof Side && m.args[1] instanceof Number) ironWill((Side) m.args[0], ((Number) m.args[1]).intValue());
    if (m.key.equals("log.noQuarter") && m.args.length > 0 && m.args[0] instanceof Side) ironWill((Side) m.args[0], 1);
  }
  /** Iron Will counters spent (flags ignored beyond the free ones, Blücher's No Quarter): Epic v4's Iron Will Store plays
   *  one with its "Play Counter" (Ctrl+P, while the fight's Attacker and Target are down), which takes one from the store
   *  and lays the counter on the fight's hex, and the counter is then discarded, as v4's players click it away. */
  void ironWill(Side s, int n) throws Exception {
    if (bridgeSide != null && s != bridgeSide) return;   // the v4 player spends their own
    as(s);
    for (int k = 0; k < n; k++) {
      GamePiece store = null;
      for (GamePiece st : pieces(map(MAIN))) if ("Iron Will Store".equals(name(st)) && v4side.get(s).equals(String.valueOf(st.getProperty("Side")))) {
        int left; try { left = Integer.parseInt(String.valueOf(st.getProperty("stockCnt"))); } catch (NumberFormatException e) { left = 1; }
        if (left > 0) { store = st; break; }
      }
      if (store == null) { problem(v4side.get(s) + " spent an Iron Will counter but Epic v4 has none left in its store"); return; }
      Set<String> before = new HashSet<>(); for (GamePiece p : pieces(map(MAIN))) before.add(p.getId());
      stroke(store, 80, 130); waitQuiet(300);
      GamePiece played = null; for (GamePiece p : pieces(map(MAIN))) if (!before.contains(p.getId()) && name(p).startsWith("Iron Will")) played = p;
      debug("iron will: store " + store.getProperty("stockCnt") + " -> " + (played == null ? "nothing" : "counter at " + played.getPosition()));
      if (played == null) { problem("Epic v4's Iron Will Store would not play a counter (" + describeKeys(store) + ")"); return; }
      stroke(played, 68, 195); waitQuiet(300);
    }
  }
  GamePiece gaCounter; boolean gaStopped;
  /** The counter comes from the store of the screen section where the targeted card lies (Epic v4's store plays only
   *  into its own section's card zone, "Cmd" + its section). */
  void guerrillaCounter(Side sp, Object target) throws Exception {
    if (gaCounter != null && byId(gaCounter.getId()) != null && gaCounter.getMap() != null) return;
    String zone = null;
    if (target instanceof Card) for (GamePiece c : pieces(map(MAIN))) {
      Object z = c.getProperty("CurrentZone");
      if ("Command".equals(String.valueOf(c.getProperty("Cardtype"))) && z != null && String.valueOf(z).startsWith("Cmd") && norm(name(c)).equals(norm(((Card) target).title))) zone = String.valueOf(z);
    }
    if (zone == null) { problem(v4side.get(sp) + " played a Guerrilla counter against " + target + ", which is not in an Epic v4 card zone"); return; }
    as(sp);
    Set<String> before = new HashSet<>(); for (GamePiece p : pieces(map(MAIN))) if (p.getProperty("GAmkr") != null) before.add(p.getId());
    for (GamePiece st : pieces(map(MAIN))) {
      if (st.getProperty("GAstore") == null || !v4side.get(sp).equals(String.valueOf(st.getProperty("Side")))) continue;
      if (!zone.equals("Cmd" + st.getProperty("scrSection"))) continue;
      stroke(st, 80, 130); waitQuiet(300);
      for (GamePiece p : pieces(map(MAIN))) if (p.getProperty("GAmkr") != null && !before.contains(p.getId())) gaCounter = p;
      debug("guerrilla store " + name(st) + " section=" + st.getProperty("scrSection") + " card zone " + zone + " -> " + (gaCounter == null ? "nothing" : name(gaCounter) + " at " + gaCounter.getPosition() + " zone " + gaCounter.getProperty("CurrentZone")));
      if (gaCounter != null) return;
    }
    problem(v4side.get(sp) + " played a Guerrilla counter in " + zone + " but Epic v4's Guerrilla Action store there would not play one");
  }
  /** Epic v4's dice control (gDiceControl, gDiceLoc) back to free rolling, sent to the room like any other change. */
  void clearDiceControl() throws Exception {
    onEdt(() -> {
      for (VASSAL.build.module.properties.GlobalProperty mp : VASSAL.build.GameModule.getGameModule().getAllDescendantComponentsOf(VASSAL.build.module.properties.GlobalProperty.class))
        if (mp.getConfigureName().equals("gDiceControl") || mp.getConfigureName().equals("gDiceLoc")) {
          VASSAL.command.Command c = mp.setPropertyValue(""); if (c != null) VASSAL.build.GameModule.getGameModule().sendAndLog(c);
        }
      return null;
    });
    debug("dice control cleared: " + gm.getProperty("gDiceControl"));
  }
  final Set<Combat.Roll> lurDone = Collections.newSetFromMap(new IdentityHashMap<>());
  Combat.Roll lurRoll;
  @Override void roll(Combat.Roll r) throws Exception {
    if (r.title != null && r.title.key.equals("roll.reform")) {   // Leader Unit Reform: rolled by Epic v4's marker (playTac)
      if (lurDone.contains(r)) checkSteered("the Leader Unit Reform roll " + r.faces); else lurRoll = r;
      return;
    }
    if (r.title != null && r.title.key.equals("roll.motherRussia")) { motherRussia(r); return; }
    if (r.title == null || !r.title.key.equals("roll.guerrilla")) { super.roll(r); return; }
    if (gaCounter == null || byId(gaCounter.getId()) == null) {
      Object target = null;   // the card, from the roll's own log line (play and roll in one line)
      for (Msg m : g.logMsgs()) if (m.key.startsWith("log.guerrilla") && !m.key.equals("log.guerrillaGained") && m.args.length > 1) target = m.args[1];
      guerrillaCounter(r.side.other(), target);
    }
    if (gaCounter == null) { super.roll(r); return; }
    as(r.side);
    for (Types.Face f : r.faces) rng.queue.add(face(f));
    if (keyNamed(gaCounter, "Roll to Defend") != null) key(gaCounter, "Roll to Defend"); else stroke(gaCounter, 82, 520);
    waitQuiet(500);
    checkSteered("the Guerrilla defence roll " + r.faces);
    // a failed defence leaves the counter on the cancelled card, holding Epic v4's dice control: its player discards it
    // (else the next roll asks for the counter's dice button, and no second Guerrilla counter can be played)
    GamePiece still = byId(gaCounter.getId());
    for (Side who : new Side[] { r.side, r.side.other() }) {
      if (still == null || still.getMap() == null) break;
      as(who); if (keyNamed(still, "Discard") != null) { key(still, "Discard"); waitQuiet(300); }
      still = byId(gaCounter.getId());
    }
    as(r.side);
    debug("guerrilla counter after the roll: " + (still == null || still.getMap() == null ? "gone" : "at " + still.getPosition()) + ", dice control " + gm.getProperty("gDiceControl"));
    // the counter gone, Epic v4 keeps its dice control at the counter's 1 die, and its dice buttons then refuse any other
    // roll ("Dice control active"): clear it, as the counter's own Clear would have
    if ((still == null || still.getMap() == null) && !String.valueOf(gm.getProperty("gDiceControl")).matches("|0|null")) clearDiceControl();
    if (still != null && still.getMap() != null) problem("Epic v4's Guerrilla Action counter stayed on the card after its defence roll");
    gaCounter = null;
    if (!r.faces.contains(Types.Face.SABRE)) gaStopped = true;
  }

  /** Epic v4's banner tracks closed up, in the order the banners were won (Mark, 18 Dec 2026: "eliminated leader skips
   *  a vb slot", as the classic module did before settleTracks): when a unit and its Leader fall in one step Epic v4
   *  sets the Leader one slot too far (Medellín turn 27: Trias on slot 13, slot 12 empty). Epic v4's slots are
   *  "<side> VB Slot/<n>" pieces along the track, all banner slots; a counter stands on a slot when within a few
   *  pixels of it. */
  @Override void settleTracks() throws Exception {
    for (String track : new String[] { "French", "Allies" }) {
      List<GamePiece> sl = new ArrayList<>();
      for (GamePiece q : pieces(map(MAIN))) if (name(q).startsWith(track + " VB Slot")) sl.add(q);
      if (sl.isEmpty()) continue;
      sl.sort(Comparator.comparingInt((GamePiece q) -> q.getPosition().x));
      sl.removeIf(q -> near(q) == null && foreign(q));   // a banner the scenario starts with (Epic v4's own counter) keeps its slot
      List<Integer> order = trackOrder.computeIfAbsent(track, k -> new ArrayList<>());
      Map<Integer, Integer> at = new HashMap<>();   // UE piece id -> slot index
      for (int i = 0; i < sl.size(); i++) { Integer id = near(sl.get(i)); if (id != null) at.put(id, i); }
      order.removeIf(id -> !at.containsKey(id));
      List<Integer> fresh = new ArrayList<>(at.keySet()); fresh.removeAll(order);
      fresh.sort(Comparator.comparingInt(at::get));
      order.addAll(fresh);
      for (int i = 0; i < order.size() && i < sl.size(); i++) {
        int id = order.get(i);
        if (at.get(id) == i) continue;
        GamePiece v = byId(v4.get(id)); if (v == null) continue;
        Piece p = null; for (Piece q : g.pieces()) if (q.id == id) p = q;
        if (p != null) as(p.side);
        move(Collections.singletonList(v), map(MAIN), sl.get(i).getPosition());
        note((p == null ? "a counter" : p.label()) + " closed up to banner slot " + (i + 1) + " of the " + track + " track");
      }
    }
  }
  /**
   * The banners the objectives give (a temporary objective held at the start of a side's turn, a permanent one won), as
   * Epic v4's players show them: a "<nation> Victory Banner" counter from v4's palette on the first free slot of the
   * side's track, taken off again when a temporary one is lost. Units and Leaders on the track are their own banners. In
   * a live room only this player's own track (each player moves their own counters).
   */
  @Override void objectiveBanners() throws Exception {
    if (g.beforeFirstCard()) return;   // (the banners a battle starts with are on the track in Epic v4's own set-up)
    for (Side s : Side.values()) {
      if (bridgeSide != null && s != bridgeSide) continue;
      String track = v4side.get(s); if (track == null) continue;
      List<GamePiece> sl = new ArrayList<>();
      for (GamePiece q : pieces(map(MAIN))) if (name(q).startsWith(track + " VB Slot")) sl.add(q);
      if (sl.isEmpty()) continue;
      sl.sort(Comparator.comparingInt((GamePiece q) -> q.getPosition().x));
      List<GamePiece> free = new ArrayList<>(), vbs = new ArrayList<>(); int have = 0;
      for (GamePiece q : sl) {
        GamePiece on = onSlot(q);
        if (on == null) { free.add(q); continue; }
        have++; if (name(on).endsWith(" Victory Banner")) vbs.add(on);
      }
      int d = g.banners(s) - have;
      for (; d > 0 && !free.isEmpty(); d--) {
        GamePiece at = free.remove(0);
        String nation = bannerNation(s, vbs);
        GamePiece np = null;
        for (VASSAL.build.widget.PieceSlot x : gm.getAllDescendantComponentsOf(VASSAL.build.widget.PieceSlot.class))
          if ((nation + " Victory Banner").equals(x.getConfigureName()) && x.getPiece() != null) { np = PieceCloner.getInstance().clonePiece(x.getPiece()); break; }
        if (np == null) { problem("Epic v4 has no " + nation + " Victory Banner counter"); break; }
        as(s);
        final GamePiece fp = np; final Point pt = at.getPosition();
        onEdt(() -> { send(map(MAIN).placeOrMerge(fp, new Point(pt))); return null; });
        note("an objective's banner: " + nation + " Victory Banner counter on the " + track + " track");
      }
      for (; d < 0 && !vbs.isEmpty(); d++) {
        GamePiece gone = vbs.remove(vbs.size() - 1);
        as(s);
        onEdt(() -> { VASSAL.command.Command c = new VASSAL.command.RemovePiece(gone); c.execute(); gm.sendAndLog(c); return null; });
        note("an objective's banner lost: a Victory Banner taken off the " + track + " track");
      }
    }
  }
  /** The counter on a banner slot, if any. */
  GamePiece onSlot(GamePiece slot) {
    Point s = slot.getPosition();
    for (GamePiece v : pieces(map(MAIN))) if (v != slot && !name(v).contains("VB Slot") && !name(v).startsWith("Highlight") && Math.abs(v.getPosition().x - s.x) < 20 && Math.abs(v.getPosition().y - s.y) < 20) return v;
    return null;
  }
  /** The nation whose Victory Banner counters a side's track takes: those already there, else the side's own army. */
  String bannerNation(Side s, List<GamePiece> vbs) {
    if (!vbs.isEmpty()) return name(vbs.get(0)).replace(" Victory Banner", "");
    Map<String, Integer> n = new HashMap<>();
    for (Piece p : g.pieces()) if (p.side == s && p.nation != null) n.merge(p.nation.label, 1, Integer::sum);
    String best = s == g.scenario.frenchSide() ? "French" : "Austrian"; int bn = 0;
    for (Map.Entry<String, Integer> e : n.entrySet()) if (e.getValue() > bn) { best = e.getKey(); bn = e.getValue(); }
    return best;
  }
  boolean foreign(GamePiece slot) {
    Point s = slot.getPosition();
    for (GamePiece v : pieces(map(MAIN))) if (v != slot && !name(v).contains("VB Slot") && !name(v).startsWith("Highlight") && Math.abs(v.getPosition().x - s.x) < 20 && Math.abs(v.getPosition().y - s.y) < 20) return true;
    return false;
  }
  /** The UE piece whose Epic v4 counter stands on this slot. */
  Integer near(GamePiece slot) {
    Point s = slot.getPosition();
    for (Map.Entry<Integer, String> e : v4.entrySet()) {
      GamePiece v = byId(e.getValue());
      if (v != null && v.getMap() == slot.getMap() && Math.abs(v.getPosition().x - s.x) < 20 && Math.abs(v.getPosition().y - s.y) < 20) return e.getKey();
    }
    return null;
  }

  final Set<String> tacMarked = new HashSet<>();
  List<GamePiece> tcMarkers() { List<GamePiece> l = new ArrayList<>(); for (GamePiece p : pieces(map(MAIN))) if ("Tactician Card Marker".equals(name(p))) l.add(p); return l; }

  @Override void leaderOff(Piece p) throws Exception {
    if (p == null || v4.get(p.id) == null || shownGone.contains(p.id)) return;
    // Epic v4's track pieces are "<side> VB Slot/<n>", one per banner the side needs, with no spare (non-banner) slot:
    // the Leader stands just past the track's last slot, as Epic v4's players set him
    List<GamePiece> all = new ArrayList<>();
    for (GamePiece q : pieces(map(MAIN))) if (name(q).startsWith(v4side.get(p.side) + " VB Slot")) all.add(q);
    if (all.isEmpty()) { problem(p.label() + " left the battlefield but Epic v4 has no banner track for " + v4side.get(p.side)); return; }
    all.sort(Comparator.comparingInt((GamePiece q) -> q.getPosition().x));
    Point last = all.get(all.size() - 1).getPosition(), prev = all.size() > 1 ? all.get(all.size() - 2).getPosition() : new Point(last.x - 40, last.y);
    Point at = new Point(last.x + (last.x - prev.x), last.y);
    GamePiece v = byId(v4.get(p.id));
    if (v == null) { problem(p.label() + " left the battlefield but is not on Epic v4's board"); return; }
    as(p.side);
    move(Collections.singletonList(v), map(MAIN), at);
    shownGone.add(p.id); shownBlocks.put(p.id, 0);
    note(p.label() + " left the battlefield: beside the " + v4side.get(p.side) + " banner track");
  }

  void checkRack() {
    List<String> ue = new ArrayList<>(); for (Card c : g.rack()) ue.add(norm(c.title));
    List<String> vv = new ArrayList<>(); for (GamePiece p : pieces(map("Courier Rack"))) if (p.getProperty("Cardtype") != null) vv.add(norm(name(p)));
    Collections.sort(ue); Collections.sort(vv);
    if (!ue.equals(vv)) problem("the Courier Rack is " + ue + " in UE, " + vv + " in v4");
  }

  // ====================================================================================================================
  // the turn's end

  @Override void endTurn(Side s, Map<Side, List<Card>> before, List<Card> discardBefore, Action act, Map<Side, List<Tactician>> tacBefore) throws Exception {
    List<Card> gained = minus(g.hand(s), before.get(s));
    List<Tactician> tacGained = tacMissing(s);
    as(s); showHand(s);
    List<Card> rackNow = new ArrayList<>(g.rack()), rackGained = minus(rackNow, stepRackBefore);
    List<String> cmd = new ArrayList<>(names(gained));
    // a Scout's two-card draw (no Guerrilla counter instead): the kept card and the other, which UE discarded
    Card scoutKept = null, napDiscard = null;
    if (napScout) {   // Napoleon (Iconic): both cards to the hand, then any one card discarded from it
      List<Card> base = new ArrayList<>(turnStartHand); if (handCard != null) base.remove(handCard);
      List<Card> kept = minus(g.hand(s), base), leftBase = minus(base, g.hand(s));
      if (leftBase.size() == 1) napDiscard = leftBase.get(0);
      else {
        List<Card> out = minus(g.discardPile(), discardBefore); if (handCard != null) out.remove(handCard); if (rackCard != null) out.remove(rackCard);
        if (out.size() == 1) napDiscard = out.get(0);
      }
      List<Card> drawn = new ArrayList<>(kept); if (napDiscard != null && leftBase.isEmpty()) drawn.add(napDiscard);
      if (drawn.size() != 2 || napDiscard == null) problem("Napoleon's Scout: the two cards drawn and the discard are not clear (kept " + kept + ", discard " + napDiscard + ")");
      cmd = new ArrayList<>(names(drawn));
    } else
    if (scoutPlace != null && !saidThisStep("log.guerrillaGained") && gained.size() == 1) {
      List<Card> other = minus(g.discardPile(), discardBefore);
      if (handCard != null) other.remove(handCard);
      if (rackCard != null) other.remove(rackCard);
      if (other.size() == 1) { scoutKept = gained.get(0); cmd.add(other.get(0).title); }
      else problem("the Scout's other card is not in the UE discard pile (" + other + ")");
    }
    cmd.addAll(names(rackGained));   // v4 refills the Courier Rack after the draws
    int cmdHand = cmd.size() - rackGained.size();   // (the hand's draws; the rack is refilled after the Tactician draws)
    List<String> tac = new ArrayList<>(tacNames(tacGained)), otherTac = tacNames(tacMissing(s.other()));
    if (!otherTac.isEmpty() && !tac.isEmpty()) {
      // Élan deals both sides one: Epic v4 deals the cards' own Tactician draws, then Élan's, the French's then the
      // Allies' whoever played it (Raab: French Élan, French first; Eggmühl: Austrian Élan, French first), after this
      // side's draws in lieu of March Moves (its End of Turn: Draw1TacticianCardActions, DrawInLieuOfMarchMoves, then the close-out)
      int stars = 0; for (Msg m : stepMsgs) if ((m.key.equals("log.starsDrawSide") || m.key.equals("log.starsDraw")) && m.args.length > 0 && m.args[0] == s) stars++;
      if (stars == 0) stars = Math.min(starsUnusedBy.size(), tac.size());   // (the in-lieu draws logged in the step that declined the stars)
      int cut = Math.max(0, tac.size() - stars);
      List<String> own = new ArrayList<>(tac.subList(0, cut)), after = new ArrayList<>(tac.subList(cut, tac.size()));
      // Élan's or the Scout's stars unused, Élan beside a Scout: Epic v4 draws nothing in lieu of them (Ligny; Eggmühl, bridge, 22 Dec 2026; beside other
      // cards it does: Raab, Laon, Friedland, Medellín): drawn from the hand below (tacticianDrawsLeft)
      Card hc = handEnd != null ? handEnd : handCard, rc = rackEnd != null ? rackEnd : rackCard, beside = hc == Card.ELAN ? rc : hc;
      if (starsUnusedBy.size() == after.size() && beside != null && beside.isScout()) for (int i = after.size() - 1; i >= 0; i--) if (starsUnusedBy.get(i) == Card.ELAN || starsUnusedBy.get(i).isScout()) { debug("in lieu of " + starsUnusedBy.get(i) + "'s stars: " + after.get(i) + " from the hand"); after.remove(i); }
      // the UE game drew in card order (a hand card's own Tactician draw before an Élan on the rack); Epic v4 draws every
      // card's own draw first (Draw1TacticianCardActions: Austerlitz, Leadership then Élan) and deals Élan's in its close
      // out (DrawElanCiC: French, then Allies)
      int pos = 0; Card[] ec = ueEnds != null ? ueEnds : new Card[] { handEnd != null ? handEnd : handCard, rackEnd != null ? rackEnd : rackCard };   // the UE game's epicCards, in its order (a rack card taken first: Austerlitz, bridge)
      for (Card c : ec) { if (c == Card.ELAN) break; if (c != null && c.drawsTactician()) pos++; }
      pos = Math.min(pos, Math.max(0, own.size() - otherTac.size()));
      List<String> ownElan = new ArrayList<>(own.subList(pos, Math.min(own.size(), pos + otherTac.size())));
      List<String> icon = new ArrayList<>(own); for (String x : ownElan) icon.remove(x);
      tac = new ArrayList<>(icon);
      tac.addAll(after);   // (End of Turn Phase 2: DrawInLieuOfMarchMoves, then EndTurnResets, whose close-out deals Élan's: Raab, 22 Dec 2026)
      if ("French".equals(v4side.get(s))) { tac.addAll(ownElan); tac.addAll(otherTac); } else { tac.addAll(otherTac); tac.addAll(ownElan); }
    } else tac.addAll(otherTac);
    for (int i = 0; i < zoneDrawLost && !tac.isEmpty() && otherTac.isEmpty(); i++) tac.remove(0);   // drawn below (tacticianDrawsLeft)
    // as one stream: v4 draws the rack's three after a single shuffle. The rack's part waits for the Tactician draws, which
    // come between: both decks can hold as many cards then, and a shuffle does not say which deck it is (Ligny, 22 Dec 2026)
    if (!cmd.isEmpty()) steerStream(cmdDeck, cmd, tac.isEmpty() ? -1 : cmdHand, tacDeck);
    if (!tac.isEmpty()) steerStream(tacDeck, tac);   // (after the Command stream, which a shuffle tries first)
    debug("tactician draws: own " + tacNames(tacGained) + ", other " + otherTac + ", in order " + tac + " (stars unused by " + starsUnusedBy + ")");
    debug("turn end of " + v4side.get(s) + ": draws " + gained + " + " + tacGained + ", rack " + rackNow);
    pressTip(handMap(s), "End current turn");
    waitQuiet(1000);
    scoutChoice(s);
    if (scoutKept != null) scoutKeep(s, scoutKept);
    if (napDiscard != null) {   // Epic v4 holds its End of Turn (Tactician draws, the Courier Rack, the side switch) until the discard
      waitQuiet(500); discardDealt(s, napDiscard); waitQuiet(500);
      for (int i = 0; i < 40 && v4side.get(s).equals(String.valueOf(onEdt(() -> gm.getProperty("gActiveSide")))); i++) waitQuiet(250);
    }
    if (DEBUG) onEdt(() -> {
      for (String d : new String[] { cmdDeck, tacDeck, "Discard Pile", tacDiscard }) { Deck dk = deck(d); debug("deck " + d + " " + (dk == null ? "?" : dk.getPieceCount())); }
      debug("gActiveSide=" + gm.getProperty("gActiveSide"));
      return null; });
    // a card stopped by a Guerrilla counter: Epic v4 also cancels the turn's Tactician draws, where UE (Mark's ruling of
    // 17 Dec 2026, Borg's FAQ: only the orders are lost) still draws the printed ones: drawn from the hand, as Epic v4's
    // own tip says
    if (gaStopped) rng.streams.remove(tacDeck);   // Epic v4 dealt none: drawn below
    tacTailLeft(s);
    checkStreams("the turn end of " + v4side.get(s)); checkSteered("the turn end of " + v4side.get(s));
    tacticianDrawsLeft(tacBefore);
    gaStopped = false;
    turnCard = null; handCard = null; rackCard = null; played = false; scoutPlace = null; napScout = false; zoneDrawLost = 0; handEnd = null; rackEnd = null; ueEnds = null; starsUnusedBy.clear();
    shownOrdered.clear();
    checkBoard("the end of " + v4side.get(s) + "'s turn " + g.turnNumber());
    checkHands(); checkRack(); checkCleared("the end of " + v4side.get(s) + "'s turn " + g.turnNumber());
  }
  /** The turn end's last Tactician cards Epic v4 did not deal (its end-of-turn flags are kept per card zone: Ligny, an
   *  Élan whose own stars went unused, 22 Dec 2026): when every card left undealt is one a hand still lacks, they are
   *  drawn from the hand below (tacticianDrawsLeft), not a problem. */
  @SuppressWarnings("unchecked")
  void tacTailLeft(Side s) {
    Object[] st = rng.streams.get(tacDeck); Deck d = deck(tacDeck); if (st == null || d == null) return;
    List<String> w = (List<String>) st[0]; int drawn = (Integer) st[1] - d.getPieceCount();
    if (drawn < 0 || drawn >= w.size()) return;
    List<String> lack = new ArrayList<>(); for (Side x : Side.values()) for (Tactician t : tacMissing(x)) lack.add(norm(t.title));
    for (String n : w.subList(drawn, w.size())) if (!lack.remove(norm(n))) return;
    debug("Tactician cards Epic v4 did not deal at the turn end, drawn from the hand: " + w.subList(drawn, w.size()));
    rng.streams.remove(tacDeck);
  }
  /** Nothing of the turn's Tactician cards or March Moves left on the battlefield. */
  void checkCleared(String when) {
    for (GamePiece p : pieces(map(MAIN))) {
      if (isTactician(p) && p.getProperty("Cardtype") != null && !(p.getParent() instanceof Deck)) problem("at " + when + " " + name(p) + " still lies on the battlefield");
      if (p.getProperty("GAmkr") != null && !"".equals(String.valueOf(p.getProperty("GAmkr")))) problem("at " + when + " a Guerrilla Action counter is still on the battlefield");
      if ("Tactician Card Marker".equals(name(p))) problem("at " + when + " a Tactician Card Marker (" + p.getProperty("TCname") + ") is still on the battlefield");
      Object lv = p.getProperty("TCstate_Level");
      if (lv != null && !"1".equals(String.valueOf(lv)) && !"".equals(String.valueOf(lv))) problem("at " + when + " " + name(p) + " still carries a Tactician or March Move mark");
    }
    tacMarked.clear();
    if (Boolean.getBoolean("v4play.debug")) for (String track : new String[] { "French", "Allies" }) {
      StringBuilder b = new StringBuilder();
      for (GamePiece q : pieces(map(MAIN))) if (name(q).startsWith(track + " VB Slot")) {
        b.append(" | ").append(name(q)).append(" @").append(q.getPosition().x).append(",").append(q.getPosition().y).append(" L").append(q.getProperty("_Level")).append(" free=").append(q.getProperty("isSlotFree"));
        for (GamePiece v : pieces(map(MAIN))) if (v != q && Math.abs(v.getPosition().x - q.getPosition().x) < 30 && Math.abs(v.getPosition().y - q.getPosition().y) < 30 && !name(v).contains("VB Slot")) b.append(" <").append(name(v)).append(" @").append(v.getPosition().x).append(",").append(v.getPosition().y).append(">");
      }
      debug("track " + track + b);
    }
    if (lurRoll != null) { problem("at " + when + " the Leader Unit Reform roll " + lurRoll.faces + " found no Epic v4 marker to roll it"); lurRoll = null; }
  }
}
