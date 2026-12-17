// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.awt.Point;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import VASSAL.counters.*;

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
    tacPlay = "Play Card Action"; tacDiscardAfter = false;   // Epic v4: the turn's end discards the played Tactician cards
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
    seats();
    join();
    nameTags();
    markerHome();
    beginLog();
    setUpSides();
    if (Boolean.getBoolean("v4play.dump")) dump();
    replay();
    finishLog();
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

  /** Epic v4's Dice Tray buttons: x1 to x16. */
  @Override void dice(int n) throws Exception { press(map("Dice Tray"), "x" + n); }

  /** The defender's flags ignored: Epic v4's chat-only "ignore 1 flag", once for each flag (it has no "ignore N"). */
  @Override void ignoreFlags(Piece p, int n) throws Exception {
    if (p == null || n < 1) return;
    as(p.side);
    VASSAL.build.module.map.MassKeyCommand one = null;
    for (VASSAL.build.module.map.MassKeyCommand k : gm.getAllDescendantComponentsOf(VASSAL.build.module.map.MassKeyCommand.class))
      if ("Ignore a flag (chat only)".equals(k.getConfigureName())) one = k;
    if (one == null) { problem("Epic v4 has no \"Ignore a flag\""); return; }
    final VASSAL.build.module.map.MassKeyCommand k = one;
    for (int i = 0; i < n; i++) onEdt(() -> { k.apply(); return null; });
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
  boolean dealt, played;
  Card handCard, rackCard;
  String scoutPlace;   // the section of this turn's Scout card
  final Map<Side, List<Card>> rackTurn = new EnumMap<>(Side.class);

  @Override void playCard(Side s, List<Card> before, List<Card> after) { }   // Epic: both cards at once (epicCards)

  @Override void epicCards(Side actor, Action act, Map<Side, List<Card>> handsBefore, List<Card> rackBefore) throws Exception {
    List<Msg> msgs = g.logMsgs();
    boolean deal = false;
    for (int i = msgsSeen; i < msgs.size(); i++) if (msgs.get(i).key.equals("log.handsDealt")) deal = true;
    stepMsgs = new ArrayList<>(msgs.subList(msgsSeen, msgs.size()));
    stepRackBefore = new ArrayList<>(rackBefore);
    msgsSeen = msgs.size();
    if (deal && !dealt) { dealt = true; deal(); }
    // the cards of this turn, as they leave the hand and the rack
    List<Card> fromHand = minus(handsBefore.get(actor), g.hand(actor)), fromRack = minus(rackBefore, g.rack());
    if (act.type == Action.Type.PLAY_CARD && fromHand.size() == 1) turnCard = handCard = fromHand.get(0);
    if (fromRack.size() == 1) rackCard = fromRack.get(0);
    Card[] cs = g.epicCards();
    if (played || cs == null || handCard == null) return;
    for (int i = 0; i < cs.length; i++) if (cs[i] == null || g.epicPlace(i) == null) return;   // a card or a section still to choose
    played = true;
    turnCard = handCard;
    List<Integer> order = new ArrayList<>(); for (int i = 0; i < cs.length; i++) if (cs[i] != null) order.add(i);
    if (g.rackTakenFirst() != null || (cs.length > 1 && cs[0] == rackCard && cs[1] != rackCard)) Collections.reverse(order);
    for (int i : order) {
      if (cs[i].title.startsWith("Scout")) scoutPlace = g.epicPlace(i);
      play(actor, cs[i], cs[i] == handCard && !(cs[i] == rackCard && i == 1), g.epicPlace(i));
    }
  }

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
    if (keyNamed(card, k) == null) { problem(c.title + " in v4's " + m.getMapName() + " has no \"" + k + "\" (" + describeKeys(card) + ")"); return; }
    key(card, k);
    waitQuiet(500);
    debug("played " + c.title + " from " + m.getMapName() + ": " + k);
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
    List<String> cmd = new ArrayList<>(names(g.rack())), tac = new ArrayList<>();   // v4 deals the Courier Rack first, then the Move First side
    for (Side s : new Side[] { first, first.other() }) { cmd.addAll(names(g.hand(s))); tac.addAll(tacNames(g.tacticianHand(s))); }
    steerStream(cmdDeck, cmd); steerStream(tacDeck, tac);
    as(first); showHand(first);
    GamePiece t = tag(first);
    if (t == null || keyNamed(t, "Deal Cards (2 Player Game)") == null) { problem("v4 offers no Deal Cards (" + (t == null ? "no tag" : describeKeys(t)) + ")"); return; }
    key(t, "Deal Cards (2 Player Game)");
    waitQuiet(1500);
    checkStreams("the deal"); checkSteered("the deal");
    if (DEBUG) onEdt(() -> {
      for (Side s : Side.values()) for (GamePiece p : pieces(handMap(s))) {
        String by = null; for (GamePiece q = p; q instanceof Decorator; q = ((Decorator) q).getInner()) if (q instanceof Obscurable) by = String.valueOf(get(q, "obscuredBy"));
        debug("hand " + v4side.get(s) + " " + name(p) + " obscuredBy=" + by + " me=" + VASSAL.build.GameModule.getUserId() + " side=" + VASSAL.build.module.PlayerRoster.getMySide() + " keys=" + describeKeys(p));
      }
      return null; });
    checkHands(); checkRack();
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
    Card scoutKept = null;
    if (scoutPlace != null && !saidThisStep("log.guerrillaGained") && gained.size() == 1) {
      List<Card> other = minus(g.discardPile(), discardBefore);
      if (handCard != null) other.remove(handCard);
      if (rackCard != null) other.remove(rackCard);
      if (other.size() == 1) { scoutKept = gained.get(0); cmd.add(other.get(0).title); }
      else problem("the Scout's other card is not in the UE discard pile (" + other + ")");
    }
    cmd.addAll(names(rackGained));   // v4 refills the Courier Rack after the draws
    if (!cmd.isEmpty()) steerStream(cmdDeck, cmd);   // as one stream: v4 draws the rack's three after a single shuffle
    List<String> tac = new ArrayList<>(tacNames(tacGained)), otherTac = tacNames(tacMissing(s.other()));
    if (!otherTac.isEmpty() && !tac.isEmpty()) {   // Élan deals both sides one: Epic v4 deals the turn's own draws, then the other side's, then this side's
      String last = tac.remove(tac.size() - 1); tac.addAll(otherTac); tac.add(last);
    } else tac.addAll(otherTac);
    if (!tac.isEmpty()) steerStream(tacDeck, tac);
    debug("turn end of " + v4side.get(s) + ": draws " + gained + " + " + tacGained + ", rack " + rackNow);
    pressTip(handMap(s), "End current turn");
    waitQuiet(1000);
    scoutChoice(s);
    if (scoutKept != null) scoutKeep(s, scoutKept);
    if (DEBUG) onEdt(() -> {
      for (String d : new String[] { cmdDeck, tacDeck, "Discard Pile", tacDiscard }) { Deck dk = deck(d); debug("deck " + d + " " + (dk == null ? "?" : dk.getPieceCount())); }
      debug("gActiveSide=" + gm.getProperty("gActiveSide"));
      return null; });
    checkStreams("the turn end of " + v4side.get(s)); checkSteered("the turn end of " + v4side.get(s));
    tacticianDrawsLeft(tacBefore);
    turnCard = null; handCard = null; rackCard = null; played = false; scoutPlace = null;
    shownOrdered.clear();
    checkBoard("the end of " + v4side.get(s) + "'s turn " + g.turnNumber());
    checkHands(); checkRack();
  }
}
