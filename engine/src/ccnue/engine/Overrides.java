// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.Arm;
import ccnue.engine.Types.Nation;
import ccnue.engine.Types.UnitType;
import java.util.*;

/**
 * Umpire overrides: deliberate, logged departures from the enforced rules (errata, house rules, engine faults).
 * Encoded as OVERRIDE|side|op|args...|reason. The network layer handles the opponent's agreement before
 * an override is sent; the engine only applies it, logs it prominently and counts it.
 */
public final class Overrides {
  private Overrides() {}

  /** Games started after 0.1.125 (#164): a PLACE override on an ordered unit of the side on turn, in its movement phase, counts
   *  the hexes as moved (Friedland, 9 Nov 2026: a unit placed 3 hexes on fired with its standing dice). */
  static final String PLACE_MOVES = "PLACE_MOVES";
  static final List<String> OPS = Arrays.asList("PLACE", "BLOCKS", "REMOVE", "RESTORE", "BANNER", "ORDERED", "FRESH", "SQUARE", "PHASE", "CARD", "OPTION", "CATCHUP", "RESUME", "DRAW", "DISCARD");

  /**
   * The optional rules that may be changed during a game (the scenario and the deck are fixed at the start). With the
   * GMT deck, Grand Battery and Garrison are part of the deck's rules and stay on; the Tactician Short Supply and Call
   * Forward Reserves faces only matter with the GMT deck, the base Short Supply face only with the base deck.
   */
  public static List<String> changeableOptions(Game g) {
    List<String> l = new ArrayList<>();
    if (!g.gmtDeck()) { l.add("GRAND_BATTERY"); l.add("GARRISON"); }
    if (inSetUp(g)) for (String v : Types.ARMY_VARIANTS) if (variantApplies(g, v)) l.add(v);   // they change units: only until the set-up is done
    // a game begun before 0.1.312 can take up the corrected square rule (a block for each hex of retreat) from here on,
    // never back (Mark, 3 Dec 2026, d9c25e: "Reserve inf in square - only 1 hit from a flag!!!!! should have been 2")
    if (!g.option(Game.SQ_HEXES)) l.add(Game.SQ_HEXES);
    // the faces in this deck that may still be chosen (the designer's Short Supply faces are withdrawn for now: Game.WITHDRAWN_FACES)
    List<String> faces = new ArrayList<>();
    for (String c : g.gmtDeck() ? new String[] { "TACTICIAN_SHORT_SUPPLY", "CALL_FORWARD_RESERVES" } : new String[] { "SHORT_SUPPLY" })
      if (Game.faceOffered(c)) faces.add("SWAP_FACE:" + c);
    if (!faces.isEmpty()) { l.add("CLASSIC_CARDS"); l.addAll(faces); }
    return l;
  }
  /** The text key naming an option ("opt.GRAND_BATTERY", "opt.SWAP_FACE.SHORT_SUPPLY"). */
  public static String optKey(String o) { return "opt." + o.replace(':', '.'); }
  static boolean changeable(Game g, String o) {
    if (changeableOptions(g).contains(o)) return true;
    // a game saved before the designer's Short Supply faces were withdrawn replays its face changes as they were made
    if (g.option(Game.FACES_WITHDRAWN)) return false;
    return o.equals("CLASSIC_CARDS") || o.equals(g.gmtDeck() ? "SWAP_FACE:TACTICIAN_SHORT_SUPPLY" : "SWAP_FACE:SHORT_SUPPLY");
  }
  /**
   * Still in the pre-battle set-up (Mother Russia and the like): no Command card has been asked for or played yet. Army
   * variants change unit sizes, so they can only be changed until then (Mark, 3 Nov 2026: the Suvorov milestone is the
   * end of the Mother Russia phase).
   */
  public static boolean inSetUp(Game g) {
    if (g.historySize() == 0) return true;
    for (Action a : g.history) if (a.type == Action.Type.PLAY_CARD) return false;
    Decision d = g.decision();
    return d == null || d.kind != Decision.Kind.PLAY_CARD;
  }
  static boolean variantApplies(Game g, String v) {
    Nation n = v.equals("LATE_WAR") ? Nation.SPANISH : v.equals("SUVOROV") ? Nation.RUSSIAN : null;
    if (n == null) return true;
    for (Piece p : g.pieces) if (p.nation == n) return true;
    return false;
  }
  /** After an army variant is switched: every unit takes the type the variants now in force give it (blocks kept, within the new maximum). */
  static void retype(Game g) {
    for (Piece p : g.pieces) if (p.type != null && !p.type.is(Types.Trait.GARRISON)) {
      UnitType v = Types.type(p, g.options);
      if (v != p.type) { p.type = v; p.blocks = Math.min(p.blocks, v.blocks); }
    }
  }

  /**
   * A converted position, as one override. The payload is entries separated by ';':
   * U&lt;id&gt;=c,r,blocks (a unit or Leader on the battlefield), G&lt;id&gt; (gone), B=TOP:n,BOTTOM:m (banners),
   * H&lt;SIDE&gt;=CARD,... (Command hand), T&lt;SIDE&gt;=TACTICIAN,... (Tactician hand), D=CARD,... (Command discards),
   * E=TACTICIAN,... (Tactician discards), Q=SIDE,... (temporary objectives those sides hold now already count),
   * R=CARD,... (the EPIC Courier Rack), A=SIDE,turn (the side whose turn now starts, and the turn counter),
 * N&lt;SIDE&gt;=c,r,blocks,... (Cossacks Mother Russia brought on in the old game: new pieces, as the rule makes them).
   * The decks are what is left of the game's full decks; cards are drawn at random when they are drawn, so their order
   * does not matter.
   */
  /** CONVERT_TOTAL: B= was the old track's whole count; the temporary banners held now are part of it, so the plain
   *  banners are what is left (and the track's plain marks with them). */
  static void convertTotal(Game g) {
    for (Side s : Side.values()) {
      int plain = g.banners.get(s), held = g.banners(s) - plain, left = Math.max(0, plain - held);
      if (left == plain) continue;
      g.banners.put(s, left);
      List<Game.BannerMark> t = g.bannerTrack.get(s);
      if (t != null) for (int i = t.size() - 1; i >= 0 && t.size() > left; i--) if (t.get(i).nation == null) t.remove(i);
    }
  }
  static void convert(Game g, String payload) {
    Map<String, String> m = new LinkedHashMap<>();
    for (String e : payload.split(";")) { if (e.isEmpty()) continue; int i = e.indexOf('='); m.put(i < 0 ? e : e.substring(0, i), i < 0 ? "" : e.substring(i + 1)); }
    for (Map.Entry<String, String> e : m.entrySet()) {
      String k = e.getKey();
      if (k.startsWith("U")) {
        Piece p = g.piece(Integer.parseInt(k.substring(1))); String[] v = e.getValue().split(",");
        if (p.inSquare()) g.returnSquareCard(p);
        p.gone = false; p.exited = false; p.hex = Board.hex(Integer.parseInt(v[0]), Integer.parseInt(v[1]));
        if (!p.isLeader() && v.length > 2) p.blocks = Math.max(1, Math.min(g.option(Game.OWN_STRENGTH) ? p.maxBlocks() : p.type.blocks, Integer.parseInt(v[2])));
      } else if (k.startsWith("G")) {
        Piece p = g.piece(Integer.parseInt(k.substring(1)));
        if (p.inSquare()) g.returnSquareCard(p);
        p.gone = true; p.hex = null;
      }
    }
    for (Side s : Side.values()) if (m.containsKey("N" + s)) {   // Mother Russia's Cossacks (NationalRules: a new piece)
      String[] v = m.get("N" + s).split(",");
      for (int i = 0; i + 2 < v.length; i += 3) {
        int id = 0; for (Piece p : g.pieces) id = Math.max(id, p.id);
        Piece c = new Piece(id + 1, s, g.scenario.sideNation.get(s), Types.type(Nation.RUSSIAN, "COS"), null, Board.hex(Integer.parseInt(v[i]), Integer.parseInt(v[i + 1])));
        c.blocks = Math.max(1, Math.min(c.type.blocks, Integer.parseInt(v[i + 2])));
        g.pieces.add(c);
      }
    }
    if (m.containsKey("B")) for (String b : m.get("B").split(",")) { String[] v = b.split(":"); g.banners.put(Side.valueOf(v[0]), Integer.parseInt(v[1])); }
    // the banner track (Mark, 9 Nov 2026): V<SIDE>=NATION:CODE:strength,... the units (CODE LDR: leaders) on the side's
    // track in the old game, in order; any further banners the side holds show as plain banners
    for (Side s : Side.values()) {
      if (!m.containsKey("V" + s) && !m.containsKey("B")) continue;
      List<Game.BannerMark> t = g.bannerTrack.computeIfAbsent(s, k -> new ArrayList<>()); t.clear();
      if (m.containsKey("V" + s)) for (String e : list(m.get("V" + s))) { String[] v = e.split(":"); t.add(new Game.BannerMark(Nation.valueOf(v[0]), v[1], v.length > 2 ? Integer.parseInt(v[2]) : 1, 0, null)); }
      while (t.size() < g.banners.get(s)) t.add(new Game.BannerMark(null, null, 0, 0, null));
    }
    List<Card> held = new ArrayList<>(); List<Tactician> tHeld = new ArrayList<>();
    for (Side s : Side.values()) {
      if (m.containsKey("H" + s)) { g.hands.get(s).clear(); for (String c : list(m.get("H" + s))) g.hands.get(s).add(Card.valueOf(c)); }
      held.addAll(g.hands.get(s));
      if (m.containsKey("T" + s)) { g.tacHands.get(s).clear(); g.tacOwner.get(s).clear(); for (String t : list(m.get("T" + s))) g.addTac(s, Tactician.valueOf(t), "CIC"); }
      tHeld.addAll(g.tacHands.get(s));
    }
    if (m.containsKey("D")) { g.discard.clear(); for (String c : list(m.get("D"))) g.discard.add(Card.valueOf(c)); }
    if (m.containsKey("E")) { g.tacDiscard.clear(); for (String t : list(m.get("E"))) g.tacDiscard.add(Tactician.valueOf(t)); }
    if (m.containsKey("R")) { g.rack.clear(); for (String c : list(m.get("R"))) g.rack.add(Card.valueOf(c)); }   // EPIC: the Courier Rack
    // the decks: the full decks less what is held and discarded (and on a Square Track)
    g.deck.clear(); for (Card c : Card.values()) for (int i = 0; i < c.countIn(g.deckName()); i++) g.deck.add(c);
    List<Card> out = new ArrayList<>(held); out.addAll(g.discard); out.addAll(g.rack); for (Card[] tr : g.squareTrack.values()) for (Card c : tr) if (c != null) out.add(c);
    for (Card c : out) g.deck.remove(c);
    if (g.gmtDeck()) {
      g.tacDeck.clear(); for (Tactician t : Tactician.values()) for (int i = 0; i < t.count; i++) g.tacDeck.add(t);
      List<Tactician> tout = new ArrayList<>(tHeld); tout.addAll(g.tacDiscard);
      for (Tactician t : tout) g.tacDeck.remove(t);
    }
    // Q=SIDE,...: the temporary objectives these sides hold now were already scored in the old game (their banners stand)
    if (m.containsKey("Q")) for (String sd : list(m.get("Q"))) g.objectivesAlreadyHeld(Side.valueOf(sd));
    if (m.containsKey("A")) { String[] v = m.get("A").split(","); g.convertTurn(Side.valueOf(v[0]), Integer.parseInt(v[1])); }
  }
  /**
   * Whether a hand correction needs the opponent's approval first (#167, Mark, 10 Nov 2026, Q39): never when one person
   * is at the computer (solo, hot-seat: the same player holds both sides' Commander in Chief); in a multiplayer game
   * only when it is competitive. Before, any override was put to a connected opponent.
   */
  public static boolean handFixNeedsApproval(Game g, boolean bothCicsHere) {
    return !bothCicsHere && g.option("COMPETITIVE");
  }
  /**
   * The Command hands besides the Commander in Chief's that a hand correction may name (ANSWERS_1110): the Grand Battle
   * Corps Commanders' (L, C, R) and McGilchrist's four-player sub-commander's (SUB). Empty in other games: in a standard
   * EPIC game of 2 or 4 players only the Commander in Chief's hand is corrected (Q39), Command and Tactician cards
   * alike ({@link #tacFixSeats}: his one Tactician hand).
   */
  public static List<String> handFixSeats(Game g) {
    List<String> l = new ArrayList<>();
    if (!g.option(Game.ANSWERS_1110)) return l;
    if (GrandBattle.on(g)) { l.add("L"); l.add("C"); l.add("R"); }
    else if (TwoBoards.four(g)) l.add("SUB");
    return l;
  }
  /**
   * The seats whose Tactician cards a hand correction may draw or discard (ANSWERS_1110): with private hands (EPIC 6 and 8
   * players, four-player boards) each seat that holds them; otherwise the side's one hand ("CIC"). A Grand Battle
   * Commander in Chief never draws Tactician cards (Mark, 10 Nov 2026), so he is never one. Empty without the GMT deck.
   */
  public static List<String> tacFixSeats(Game g, Side s) {
    List<String> l = new ArrayList<>();
    if (!g.gmtDeck()) return l;
    l.addAll(g.privateTac() ? g.tacSeats() : Collections.singletonList("CIC"));
    if (GrandBattle.on(g)) l.remove("CIC");
    return l;
  }
  /** A hand correction on a named seat's hand (ANSWERS_1110). */
  static Msg seatFix(Game g, String op, Side s, boolean tac, String seat) {
    Object who = Msg.k("seat." + seat);
    if (tac) {
      if ("DRAW".equals(op)) { if (g.tacDeck.isEmpty() && g.tacDiscard.isEmpty()) throw g.err("err.notLegalNow"); g.drawTactician(s, seat); return Msg.of("ov.drawnTacSeat", s, who); }
      List<Tactician> h = g.privateTac() ? g.tacticianHand(s, seat) : g.tacHands.get(s); if (h.isEmpty()) throw g.err("err.notLegalNow");
      Tactician t = h.get(g.rand(h.size())); g.removeTac(s, t, g.privateTac() ? seat : null); g.tacDiscard.add(t);
      return Msg.of("ov.discardRandomSeat", t, s, who);
    }
    List<Card> h = "CIC".equals(seat) ? g.hands.get(s) : GrandBattle.hand(g, s, seat);
    if ("DRAW".equals(op)) { if (!g.cardsLeft()) throw g.err("err.notLegalNow"); h.add(g.hiddenHands() ? g.drawCard(s, seat, 1) : g.drawCard()); return Msg.of("ov.drawnSeat", s, who); }
    if (h.isEmpty()) throw g.err("err.notLegalNow");
    Card c = h.remove(g.rand(h.size())); g.discard.add(c);
    return Msg.of("ov.discardRandomSeat", c, s, who);
  }
  static List<String> list(String s) { List<String> l = new ArrayList<>(); for (String x : s.split(",")) if (!x.isEmpty()) l.add(x); return l; }

  static void apply(Game g, Action a) {
    Side by = Side.valueOf(a.arg(0));
    String op = a.arg(1);
    String reason = a.arg(a.args.size() - 1);
    if (reason == null || reason.trim().isEmpty()) throw g.err("err.overrideReason");
    Msg what; OrderCardProc choose = null; Piece elimNow = null;
    if ("RESUME".equals(op)) {   // the end of a catch-up: part of its override, not a new one
      if (!g.catchUp || !g.procs.isEmpty()) throw g.err("err.notLegalNow");
      g.endCatchUp(); return;
    }
    Msg monitor = g.supervised(by) ? monitor(g, op, a) : null;
    // hidden hands: the service deals and holds the cards, so no correction may name a card in a hand or the deck (a
    // random draw or discard, or a discarded card taken back, still works: the service deals or shows the card)
    if (g.hiddenHands() && ("CONVERT".equals(op) || "RETURNC".equals(op) || "DISCARDC".equals(op) || "DISCARDT".equals(op)
        || ("CARD".equals(op) && a.args.size() > 5 && "DECK".equals(a.arg(4))))) throw g.err("err.notLegalNow");
    switch (op) {
      case "UNDEAL": {   // v4 bridge (Mark, 28 Dec 2026, the 11 discards before the draw): the battle shown before the v4
        // room has drawn its hands, with no cards dealt. Every card dealt goes back to its deck, quietly: no log line, no
        // override counted, as if no deal had been made (the room's own deal is read when it comes)
        if (g.hiddenHands()) throw g.err("err.notLegalNow");
        for (Side s : Side.values()) {
          g.deck.addAll(g.hands.get(s)); g.hands.get(s).clear();
          g.tacDeck.addAll(g.tacHands.get(s)); g.tacHands.get(s).clear(); g.tacOwner.get(s).clear();
        }
        g.deck.addAll(g.rack); g.rack.clear();
        return;
      }
      case "CATCHUP": {   // the side whose turn has just ended completes what it was still entitled to (Mark, 3 Nov 2026)
        if (!g.catchUpAvailable()) throw g.err("err.notLegalNow");
        Side s = g.lastTurn.side; Card c = g.lastTurn.played;
        g.overrides++;
        g.log("log.override", g.overrides, by, Msg.of("ov.catchUp", s, c), reason.trim());
        g.startCatchUp();
        return;
      }
      case "MANUAL": { // side on(1)/supervised(2)/off(0): the side plays in Manual (#282): its moves are its own, each a
        // logged override; Supervised Manual (stage 3): the rules monitor reports in the log where a move differs from the rules
        Side s = Side.valueOf(a.arg(2)); boolean on = !"0".equals(a.arg(3)), sup = "2".equals(a.arg(3));
        if (on == g.manual.contains(s) && !(on && sup && !g.supervised.contains(s) && g.option(Game.MANUAL_ALL))) throw g.err("err.notLegalNow");   // (MANUAL_ALL: a side in Manual with the other may still turn to Supervised)
        // MANUAL_ALL (Mark, 16 Nov 2026, Friedland [t6.4.58]: "once on for one it should be on for all"): both sides go into
        // Manual together and come back to the rules together, so either player may correct and either may end it
        List<Side> sides = g.option(Game.MANUAL_ALL) ? Arrays.asList(Side.values()) : Collections.singletonList(s);
        for (Side x : sides) {
          if (on) { if (g.manual.isEmpty()) g.manualCards = g.commandCardsCounted(); g.manual.add(x); if (sup && x == s) g.supervised.add(x); }
          else { g.manual.remove(x); g.supervised.remove(x); if (g.manual.isEmpty()) g.manualCards = -1; }
        }
        g.overrides++;
        g.log("log.override", g.overrides, by, Msg.of(on ? (sup ? "ov.manualSupervised" : "ov.manualOn") : "ov.manualOff", s), reason.trim());
        return;
      }
      case "PLACE": { // id hex
        Piece p = g.piece(Integer.parseInt(a.arg(2))); Hex h = Board.parse(a.arg(3));
        if (!g.board.onBoard(h)) throw g.err("err.offBattlefield");
        if (!p.isLeader() && g.unitAt(h) != null && g.unitAt(h) != p) throw g.err("err.hexHasUnit");
        if (p.isLeader() && g.leaderAt(h) != null && g.leaderAt(h) != p) throw g.err("err.hexHasLeader");
        // PLACE id hex ALONE (Rules OFF, Mark, 17 Nov 2026): the unit without its Leader, who stays where he is
        boolean alone = a.args.size() > 5 && "ALONE".equals(a.arg(4));
        Piece rider = p.isLeader() || alone ? null : g.leaderAt(p.hex);
        Hex from = p.hex;
        p.hex = h; if (rider != null && rider.side == p.side) rider.hex = h;
        // a unit of the side on turn placed by override in its movement phase has moved there (#164; new games): its
        // battle dice and whether it may still battle follow the hexes moved, as for any move
        // (Mark, 10 Nov 2026) ... until it is placed back on the hex it stood on at the start of the turn, still in the
        // movement phase: then it has not moved
        if (g.option(PLACE_MOVES) && !p.isLeader() && p.ordered && p.side == g.active && g.phase == Game.Phase.MOVE && from != null && !from.equals(h)) {
          if (p.turnFrom == null) p.turnFrom = from;
          if (h.equals(p.turnFrom)) { p.moved = 0; p.moveDone = p.stopped = p.fwCrossed = false; }
          else p.moved += Board.distance(from, h);
        }
        what = Msg.of("ov.placed", Msg.p(p), h); break;
      }
      case "BLOCKS": {
        Piece p = g.piece(Integer.parseInt(a.arg(2))); int n = Integer.parseInt(a.arg(3));
        if (p.isLeader() || n < 1 || n > (g.option(Game.OWN_STRENGTH) ? p.maxBlocks() : p.type.blocks)) throw g.err("err.blocksRange");
        what = Msg.of("ov.blocks", Msg.p(p), n, p.blocks); p.blocks = n; break;
      }
      case "REMOVE": {
        Piece p = g.piece(Integer.parseInt(a.arg(2)));
        if (p.inSquare()) g.returnSquareCard(p);
        p.gone = true; p.hex = null; what = Msg.of("ov.removed", Msg.p(p)); break;
      }
      case "RESTORE": {
        Piece p = g.piece(Integer.parseInt(a.arg(2))); Hex h = Board.parse(a.arg(3));
        if (!p.gone) throw g.err("err.onBattlefield");
        if ((!p.isLeader() && g.unitAt(h) != null) || (p.isLeader() && g.leaderAt(h) != null)) throw g.err("err.hexOccupied");
        p.gone = false; p.hex = h; if (!p.isLeader()) p.blocks = Math.max(1, Math.min(g.option(Game.OWN_STRENGTH) ? p.maxBlocks() : p.type.blocks, Integer.parseInt(a.arg(4))));
        what = Msg.of("ov.restored", Msg.p(p), h); break;
      }
      case "RECALL": { // id hex blocks (Rules OFF): a piece brought back from off the battlefield, its banner taken off the track
        Piece p = g.piece(Integer.parseInt(a.arg(2))); Hex h = Board.parse(a.arg(3));
        if (!p.gone) throw g.err("err.onBattlefield");
        if (!g.board.onBoard(h)) throw g.err("err.offBattlefield");
        if ((!p.isLeader() && g.unitAt(h) != null) || (p.isLeader() && g.leaderAt(h) != null)) throw g.err("err.hexOccupied");
        boolean track = g.takeOffTrack(p);
        p.gone = false; p.hex = h; if (!p.isLeader()) p.blocks = Math.max(1, Math.min(g.option(Game.OWN_STRENGTH) ? p.maxBlocks() : p.type.blocks, Integer.parseInt(a.arg(4))));
        g.refreshObjectives();
        what = Msg.of(track ? "ov.recalledTrack" : "ov.restored", Msg.p(p), h); break;
      }
      case "ELIM": { // id (Rules OFF): eliminated onto the enemy's Banner track, its banner to the enemy
        Piece p = g.piece(Integer.parseInt(a.arg(2)));
        if (p.gone) throw g.err("err.notLegalNow");
        what = Msg.of("ov.elimTrack", Msg.p(p), p.side.other()); elimNow = p; break;
      }
      case "MARKER": { // kind ... (Rules OFF, Mark, 17 Nov 2026: markers and counters set by hand)
        String k = a.arg(2);
        switch (k) {
          case "PAPER": { Piece p = g.piece(Integer.parseInt(a.arg(3))); p.paperMarker = "1".equals(a.arg(4)); what = Msg.of(p.paperMarker ? "ov.paperOn" : "ov.paperOff", Msg.p(p)); break; }
          case "ELAN": { Piece p = g.piece(Integer.parseInt(a.arg(3))); p.elanBonus = "1".equals(a.arg(4)); what = Msg.of(p.elanBonus ? "ov.elanOn" : "ov.elanOff", Msg.p(p)); break; }
          case "FW": {   // hex 1 side | hex 0: field works facing the other side's baseline (as Mother Russia builds them), or none
            Hex h = Board.parse(a.arg(3));
            if ("1".equals(a.arg(4))) {
              Side fs = Side.valueOf(a.arg(5));
              for (String dir : fs == Side.TOP ? new String[] { "SE", "SW" } : new String[] { "NE", "NW" }) { Hex n = Board.step(h, dir); if (n != null) g.board.addFieldWorks(h, n); }
              what = Msg.of("ov.fwOn", h);
            } else { if (!g.board.hasFieldWorks(h)) throw g.err("err.notLegalNow"); g.board.removeFieldWorks(h); what = Msg.of("ov.fwOff", h); }
            break;
          }
          case "IRONWILL": case "GUERRILLA": {   // side delta
            Side s = Side.valueOf(a.arg(3)); int d = Integer.parseInt(a.arg(4));
            java.util.Map<Side, Integer> m = k.equals("IRONWILL") ? g.ironWill : g.guerrilla;
            int n = Math.max(0, m.getOrDefault(s, 0) + d); m.put(s, n);
            what = Msg.of(k.equals("IRONWILL") ? "ov.ironWill" : "ov.guerrilla", s, n); break;
          }
          default: throw g.err("err.notLegalNow");
        }
        break;
      }
      case "BANNER": {
        Side s = Side.valueOf(a.arg(2)); int d = Integer.parseInt(a.arg(3));
        g.banners.put(s, Math.max(0, g.banners.get(s) + d));
        what = Msg.of("ov.banners", s, (d >= 0 ? "+" : "") + d);
        // on the track too (Mark, 20 Nov 2026: "if manual mode adds a VB it needs adding on the track as well"): a plain
        // banner in the next place for each added; each taken off removes the last plain banner (else the last banner)
        java.util.List<Game.BannerMark> t = g.bannerTrack.computeIfAbsent(s, x -> new java.util.ArrayList<>());
        java.util.List<Msg> bl = g.bannerLog.computeIfAbsent(s, x -> new java.util.ArrayList<>());
        for (int i = 0; i < d; i++) { t.add(new Game.BannerMark(null, null, 0, g.turn(), what)); bl.add(what); }
        for (int i = 0; i < -d && !t.isEmpty(); i++) {
          int j = t.size() - 1; for (int q = t.size() - 1; q >= 0; q--) if (t.get(q).unit == null && t.get(q).hex == null) { j = q; break; }
          t.remove(j); if (j < bl.size()) bl.remove(j);
        }
        while (t.size() > g.banners.get(s)) { t.remove(t.size() - 1); if (bl.size() > t.size()) bl.remove(bl.size() - 1); }
        break;
      }
      case "ORDERED": {
        Piece p = g.piece(Integer.parseInt(a.arg(2))); p.ordered = "1".equals(a.arg(3));
        what = Msg.of(p.ordered ? "ov.ordered" : "ov.unordered", Msg.p(p));
        if (p.ordered && OrderCardProc.asks(g, p)) choose = new OrderCardProc(p.id);
        break;
      }
      case "FRESH": {
        Piece p = g.piece(Integer.parseInt(a.arg(2)));
        if (p.gone) throw g.err("err.notLegalNow");
        p.moveDone = false; p.battled = false; p.noBattle = false; p.moved = 0; p.stopped = false;
        if (p.side == g.active && (g.phase == Game.Phase.MOVE || g.phase == Game.Phase.COMBAT)) p.ordered = true;   // its own turn: it is simply ordered again
        else g.push(new ExtraAction(p.id));   // otherwise it acts now, out of turn, then play resumes where it was
        what = Msg.of("ov.fresh", Msg.p(p)); break;
      }
      case "SQUARE": {
        Piece p = g.piece(Integer.parseInt(a.arg(2)));
        if ("0".equals(a.arg(3))) { if (!p.inSquare()) throw g.err("err.notInSquare"); g.returnSquareCard(p); what = Msg.of("ov.outOfSquare", Msg.p(p)); }
        else {
          if (g.option(Game.MANUAL_TOOLS) && NationalRules.battalionMass(g, p) && !p.inSquare()) {   // a Battalion Mass counter, as the rules form it
            if (g.battalionMassFree(p.side) <= 0) throw g.err("err.cannotSquare");
            p.squareSlot = 100 + NationalRules.massCounters(g, p.side) + 1; what = Msg.of("ov.inSquare", Msg.p(p)); break;
          }
          List<Card> hand = g.hands.get(p.side); Card[] tr = g.squareTrack.get(p.side);
          int slot = -1; for (int i = 0; i < tr.length; i++) if (tr[i] == null) { slot = i; break; }
          if (p.isLeader() || p.arm() != Arm.INFANTRY) throw g.err("err.onlyInfantrySquare");
          if (slot < 0 || hand.isEmpty() || p.inSquare()) throw g.err("err.cannotSquare");
          tr[slot] = hand.remove(g.rand(hand.size())); p.squareSlot = slot + 1; what = Msg.of("ov.inSquare", Msg.p(p));
        }
        break;
      }
      case "PHASE": {
        String ph = a.arg(2); g.procs.clear();
        if ("MOVE".equals(ph)) { g.phase = Game.Phase.MOVE; g.moveDecision(); }
        else if ("COMBAT".equals(ph)) { g.phase = Game.Phase.COMBAT; g.combatDecision(); }
        else if ("ENDTURN".equals(ph)) { g.endTurn(); }
        else if ("TURN".equals(ph)) { Side ts = Side.valueOf(a.arg(3)); g.resumeTurn(ts); what = Msg.of("ov.phase.TURN", ts); break; }   // rules back on (#282): this side's turn from its start
        else throw g.err("err.notLegalNow");
        what = Msg.of("ov.phase." + ph); break;
      }
      case "CARD": { // side card [DECK] : return a discarded card to a hand; DECK: a card from the draw deck instead, not
        // named in the log (it is that side's hidden card): Friedland, 9 Nov 2026, the two cards the Epic v4 conversion missed
        Side s = Side.valueOf(a.arg(2)); Card c = Card.valueOf(a.arg(3));
        boolean fromDeck = a.args.size() > 5 && "DECK".equals(a.arg(4));   // (the last argument is always the reason)
        if (fromDeck) { if (!g.deck.remove(c)) throw g.err("err.cardNotDiscarded"); g.hands.get(s).add(c); what = Msg.of("ov.cardFromDeck", s); break; }
        if (!g.discard.remove(c)) throw g.err("err.cardNotDiscarded");
        g.hands.get(s).add(c); what = Msg.of("ov.card", c, s); break;
      }
      case "DRAW": case "DISCARD": { // side [TAC] (#167, Mark, 10 Nov 2026): a hand short or long by mistake. A card drawn is
        // not named (it is that side's hidden card); a card discarded at random goes face up on the discard pile and is
        // named. Command cards in the Commander in Chief's hand, or Tactician cards (TAC). For test and unlocked games:
        // not in a competitive game
        // ANSWERS_1110 (Mark, 10 Nov 2026): every hand, named by a further "@seat" argument (a Corps Commander's or the
        // sub-commander's Command hand, a seat's Tactician cards), and in a competitive game too, by agreement: the
        // module sends it to the opponent to approve first, as a catch-up
        boolean all = g.option(Game.ANSWERS_1110);
        if (g.option("COMPETITIVE") && !all) throw g.err("err.notLegalNow");
        Side s = Side.valueOf(a.arg(2));
        boolean tac = a.args.size() > 4 && "TAC".equals(a.arg(3));
        if (tac && !g.gmtDeck()) throw g.err("err.notLegalNow");
        String seat = null;
        for (int i = 3; i < a.args.size() - 1; i++) if (a.arg(i) != null && a.arg(i).startsWith("@")) seat = a.arg(i).substring(1);
        if (seat != null) {
          if (!all || !(tac ? tacFixSeats(g, s) : handFixSeats(g)).contains(seat)) throw g.err("err.notLegalNow");
          what = seatFix(g, op, s, tac, seat); break;
        }
        if (tac && all && !tacFixSeats(g, s).contains("CIC")) throw g.err("err.notLegalNow");   // a seat's cards: name the seat (a Grand Battle CIC holds none)
        if ("DRAW".equals(op)) {
          if (tac) { if (g.tacDeck.isEmpty() && g.tacDiscard.isEmpty()) throw g.err("err.notLegalNow"); g.drawTactician(s); what = Msg.of("ov.drawnTac", s); }
          else { if (!g.cardsLeft()) throw g.err("err.notLegalNow"); g.hands.get(s).add(g.drawCard(s)); what = Msg.of("ov.drawn", s); }
        } else if (tac) {
          List<Tactician> h = g.tacHands.get(s); if (h.isEmpty()) throw g.err("err.notLegalNow");
          int i = g.rand(h.size()); Tactician t = h.get(i);
          g.removeTac(s, t, g.tacOwner.get(s).get(i)); g.tacDiscard.add(t); what = Msg.of("ov.discardRandom", t, s);
        } else {
          List<Card> h = g.hands.get(s); if (h.isEmpty()) throw g.err("err.notLegalNow");
          Card c = h.remove(g.rand(h.size())); g.discard.add(c); what = Msg.of("ov.discardRandom", c, s);
        }
        break;
      }
      case "ROLL": { // n attackerId targetId (#282 Manual stage 2): n dice (1-16) rolled through the module's dice (secured
        // online), shown in the dice tray; against a target, the hits and flags it scores are counted (the player applies them)
        int n = Integer.parseInt(a.arg(2));
        if (n < 1 || n > 16) throw g.err("err.notLegalNow");
        int att = a.args.size() > 4 ? Integer.parseInt(a.arg(3)) : 0, tid = a.args.size() > 5 ? Integer.parseInt(a.arg(4)) : 0;
        Piece ap = att > 0 ? g.piece(att) : null, tp = tid > 0 ? g.piece(tid) : null;
        List<Types.Face> f = g.rollDice(n);
        Combat.Roll r = new Combat.Roll(by, ap != null && tp != null ? Msg.of("roll.manualAttack", Msg.p(ap), Msg.p(tp)) : Msg.of("roll.manual", n), f, tid);
        StringBuilder faces = new StringBuilder(); for (Types.Face x : f) faces.append(faces.length() == 0 ? "" : " ").append(x.sym());
        if (tp != null && !tp.isLeader() && ap != null && ap.hex != null && tp.hex != null) {
          boolean melee = Board.distance(ap.hex, tp.hex) == 1;
          r.hitFaces = Combat.hitFaces(SpecialRules.hitArm(g, tp), melee, true);
          int hits = Combat.countHits(f, SpecialRules.hitArm(g, tp), melee, true), flags = Combat.count(f, Types.Face.FLAG);
          r.result = Msg.of("roll.manualResult", hits, flags);
          what = Msg.of("ov.rollAt", n, faces.toString(), Msg.p(tp), hits, flags);
        } else if (tp != null && tp.isLeader()) {   // a Leader check: sabres
          r.hitFaces = Combat.SABRES;
          r.result = Msg.of("roll.manualSabres", Combat.count(f, Types.Face.SABRE));
          what = Msg.of("ov.rollLeader", n, faces.toString(), Msg.p(tp), Combat.count(f, Types.Face.SABRE));
        } else what = Msg.of("ov.roll", n, faces.toString());
        Combat.addRoll(g, r);
        break;
      }
      case "DICE": { // pieceId n (CCN 5.2 dice ribbon, Mark 22 Nov 2026): the roll the step waits on made with n dice, not
        // the rules' count; agreed by the opponent before the dice are thrown (online), taken as agreed otherwise. The
        // step goes on at once with that count.
        int[] st = Combat.ribbonStep(g); int pid = Integer.parseInt(a.arg(2)), n = Integer.parseInt(a.arg(3));
        if (st == null || st[0] != pid || n < 1 || n > 16 || n == st[1] || g.decision().side != by || g.procs.isEmpty()) throw g.err("err.notLegalNow");
        g.overrides++;
        g.log("log.override", g.overrides, by, Msg.of("ov.diceAgreed", n, Msg.p(g.piece(pid)), st[1]), reason.trim());
        if (monitor != null) g.log("log.monitor", monitor);
        g.agreedDice = new int[] { pid, n };
        if (!g.procs.peek().accept(g, new Action(Action.Type.RESPOND, Combat.RIBBON_ANSWERS[st[2]]))) { g.agreedDice = null; throw g.err("err.notLegalNow"); }
        return;   // (the step goes on in the pump that follows every action)
      }
      case "DISCARDC": { // side card: a Command card of this side's hand discarded by name (#282 Manual stage 2)
        Side s = Side.valueOf(a.arg(2)); Card c = Card.valueOf(a.arg(3));
        if (!g.hands.get(s).remove(c)) throw g.err("err.notLegalNow");
        g.discard.add(c); what = Msg.of("ov.discardCard", c, s); break;
      }
      case "RETURNC": { // side card: a Command card of this side's hand put back on the draw deck (a draw the players never
        // made: the classic-log reader, when a hand the log keeps a card short is back at its legal size)
        Side s = Side.valueOf(a.arg(2)); Card c = Card.valueOf(a.arg(3));
        if (!g.hands.get(s).remove(c)) throw g.err("err.notLegalNow");
        g.deck.add(c); what = Msg.of("ov.returnCard", c, s); break;
      }
      case "DISCARDT": { // side tactician: a Tactician card of this side's hand discarded by name (Rules OFF and Manual;
        // Mark, P406 Halle, 4 Dec 2026: "In rules off mode, need an option to discard any card from hand - right click option on cards")
        Side s = Side.valueOf(a.arg(2)); Tactician t = Tactician.valueOf(a.arg(3));
        List<Tactician> h = g.tacHands.get(s); int i = h.indexOf(t); if (i < 0) throw g.err("err.notLegalNow");
        g.removeTac(s, t, g.tacOwner.get(s).get(i)); g.tacDiscard.add(t); what = Msg.of("ov.discardCard", t, s); break;
      }
      case "CONVERT": { // source payload : a position brought over from another module (Mark, 8 Nov 2026: Epic v4 Friedland)
        convert(g, a.arg(3));
        g.overrides++;
        g.log("log.override", g.overrides, by, Msg.of("ov.converted", a.arg(2)), reason.trim());
        g.refreshObjectives();
        if (g.option(Game.CONVERT_TOTAL) && a.arg(3).matches("(^|.*;)B=.*")) convertTotal(g);
        return;   // the converted turn starts with its own decision
      }
      case "OPTION": { // name on(1)/off(0): an optional rule changed during the game (Mark, 3 Nov 2026: logged as an override)
        String o = a.arg(2); boolean on = "1".equals(a.arg(3));
        if (!changeable(g, o)) throw g.err("err.notLegalNow");
        if (on == g.option(o)) throw g.err("err.notLegalNow");
        if (on) g.options.add(o); else g.options.remove(o);
        if (Types.ARMY_VARIANTS.contains(o)) retype(g);
        what = Msg.of(on ? "ov.optionOn" : "ov.optionOff", Msg.k(optKey(o))); break;
      }
      default: throw g.err("err.notLegalNow");
    }
    g.overrides++;
    g.log("log.override", g.overrides, by, what, reason.trim());
    if (monitor != null) g.log("log.monitor", monitor);   // Supervised Manual: in the log, so both players (and a director) see it
    if (elimNow != null) { g.eliminateToTrack(elimNow); if (g.phase == Game.Phase.OVER) return; }   // its banner after the override's line
    g.refreshObjectives();
    // games from the 10 Nov 2026 batch (#166): an override does not move the game on by itself. Cancelling the order of the
    // last unit that could move (or battle) used to end the phase, and the turn with it, so the unit ordered again was no
    // longer under the turn's card; now the phase stays open until the player ends it
    if (g.option(Game.RULES_1110B) && !"PHASE".equals(op) && (g.phase == Game.Phase.MOVE || g.phase == Game.Phase.COMBAT)) g.overrideHold = true;
    if (choose != null) { g.push(choose); g.pump(); return; }   // the card it is under (ANSWERS_1110)
    if (g.procs.isEmpty() && !"PHASE".equals(op)) g.phaseDecision();
  }

  /**
   * The rules monitor (Supervised Manual, #282 stage 3): this Manual move judged by the rules, before it is made. A move
   * on the battlefield is within the rules when the unit is ordered, its side on turn in movement, and the hex one the
   * rules would let it reach; dice rolled at a target, when as many as the rules give; anything else is an umpire's change
   * the rules do not make. Reported, never stopped.
   */
  static Msg monitor(Game g, String op, Action a) {
    try {
      switch (op) {
        case "MANUAL": case "PHASE": return null;
        case "PLACE": {
          Piece p = g.piece(Integer.parseInt(a.arg(2))); Hex h = Board.parse(a.arg(3));
          boolean ok = p.ordered && p.side == g.active && g.phase == Game.Phase.MOVE && g.reachable(p).containsKey(h);
          return Msg.of(ok ? "mon.moveOk" : "mon.moveBreach", Msg.p(p), h);
        }
        case "ROLL": {
          int n = Integer.parseInt(a.arg(2)); int att = a.args.size() > 5 ? Integer.parseInt(a.arg(3)) : 0, tid = a.args.size() > 5 ? Integer.parseInt(a.arg(4)) : 0;
          Piece ap = att > 0 ? g.piece(att) : null, tp = tid > 0 ? g.piece(tid) : null;
          if (ap == null || tp == null || tp.isLeader() || tp.hex == null) return Msg.of("mon.umpire");
          int rules; try { rules = Combat.previewDice(g, ap, tp.hex, null); } catch (RuntimeException e) { rules = 0; }
          return Msg.of(rules == n ? "mon.diceOk" : "mon.diceBreach", n, rules);
        }
        default: return Msg.of("mon.umpire");
      }
    } catch (RuntimeException e) { return Msg.of("mon.umpire"); }
  }

  /**
   * A unit ordered by override after the orders are done, that no card has ordered this turn (#166; Mark, 10 Nov 2026):
   * it takes the turn's last card, as before; in EPIC and Grand Battles, where more than one card may be in play
   * (ANSWERS_1110), the player chooses which card it is under. CHOOSE_CARD among the turn's cards (a Counter-Attack as
   * the card it copies).
   */
  static final class OrderCardProc implements Game.Proc {
    final int pid; boolean done;
    OrderCardProc(int pid) { this.pid = pid; }
    static List<Card> cards(Game g) {
      List<Card> l = new ArrayList<>();
      if (g.epicCards == null) return l;
      for (int i = 0; i < g.epicCards.length; i++) {
        Card c = g.epicCards[i];
        if (c == null) continue;
        Card e = c;
        if (c == Card.COUNTER_ATTACK) e = Epic.counterCopy(g, i);
        if (e != null && e != Card.FIRST_STRIKE && !l.contains(e)) l.add(e);
      }
      return l;
    }
    static boolean asks(Game g, Piece p) {
      return g.option(Game.ANSWERS_1110) && g.procs.isEmpty() && p.side == g.active && !p.extraOrder && p.orderCard == null && g.epicIdx < 0
          && (g.phase == Game.Phase.MOVE || g.phase == Game.Phase.COMBAT) && cards(g).size() > 1;
    }
    @Override public Decision run(Game g) {
      if (done) return null;
      Piece p = g.piece(pid);
      if (p.gone || !p.ordered || p.orderCard != null) return null;
      Decision d = g.dec(Decision.Kind.CHOOSE_CARD, p.side, "prompt.ovOrderCard", Msg.p(p));
      d.cards.addAll(cards(g)); d.pieces.add(pid);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.CHOOSE_CARD) return false;
      Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (!cards(g).contains(c)) return false;
      Piece p = g.piece(pid); p.orderCard = c; done = true;
      g.log("log.ovOrderCard", Msg.p(p), c);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { OrderCardProc c = new OrderCardProc(pid); c.done = done; return c; }
  }

  /**
   * "Allow it to move and battle again" for a unit that cannot act now (the other side's turn, or before its own
   * movement): the unit moves and battles at once, out of turn, as an ordered unit without any Command card bonus; then
   * the game resumes exactly where it was (same side, same phase, same choice pending).
   */
  static final class ExtraAction implements Game.Proc {
    final int pid; int stage = -1; Side savedActive; Game.Phase savedPhase; Decision savedDecision;
    ExtraAction(int pid) { this.pid = pid; }
    @Override public Decision run(Game g) {
      Piece p = g.piece(pid);
      if (stage < 0) {
        savedActive = g.active; savedPhase = g.phase; savedDecision = g.decision;
        g.active = p.side; g.phase = Game.Phase.MOVE; p.ordered = true; p.extraOrder = true; stage = 0;
      }
      if (stage == 0) {
        if (!p.gone && g.canStillMove(p)) {
          Decision d = g.dec(Decision.Kind.MOVE, p.side, "prompt.extraMove", Msg.p(p)); d.pieces.add(pid); return d;
        }
        stage = 1;
      }
      if (stage == 1) {
        g.phase = Game.Phase.COMBAT;
        if (!p.gone && !p.battled && !p.noBattle && !p.isLeader() && !Combat.targets(g, p).isEmpty()) {
          Decision d = g.dec(Decision.Kind.COMBAT, p.side, "prompt.extraCombat", Msg.p(p)); d.pieces.add(pid); return d;
        }
      }
      // back to where the game was
      p.ordered = false; p.extraOrder = false; p.moveDone = true;
      g.active = savedActive; g.phase = savedPhase; g.decision = savedDecision;
      g.log("log.extraDone", Msg.p(p));
      stage = 2;
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      Piece p = g.piece(pid);
      if (stage == 0) {
        if (a.type == Action.Type.MOVES_DONE) { stage = 1; return true; }
        if (a.type != Action.Type.MOVE || a.intArg(0) != pid) return false;
        g.move(p, Board.parse(a.arg(1))); return true;
      }
      if (stage == 1) {
        if (a.type == Action.Type.COMBAT_DONE) { stage = 3; return true; }
        if (a.type != Action.Type.ATTACK || a.intArg(0) != pid) return false;
        List<Integer> cac = new ArrayList<>();
        for (int i = 2; i < a.args.size(); i++) cac.add(Integer.parseInt(a.args.get(i)));
        Combat.declare(g, p, Board.parse(a.arg(1)), cac); return true;
      }
      return false;
    }
    @Override public Game.Proc rebind(Game g) {
      ExtraAction c = new ExtraAction(pid); c.stage = stage; c.savedActive = savedActive; c.savedPhase = savedPhase; c.savedDecision = savedDecision; return c;
    }
  }
}
