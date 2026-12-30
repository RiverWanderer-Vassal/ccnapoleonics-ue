// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;

/**
 * Command cards that name a kind of piece (Game.TYPE_SECTIONS; Mark, 30 Dec 2026): Force March, Bayonet Charge, Bombard,
 * Cavalry Charge, Fire and Hold, Leadership. Never played to a section with none of it while the side has some; with none
 * on the battlefield, 1 unit of the player's choice. Games begun before play as they did. Then random games of each format:
 * no such card orders in a section (or on a board) without its pieces, and every game replays the same.
 * Run: java -cp <classes> ccnue.engine.TypeSectionsTest (ALL OK).
 */
public final class TypeSectionsTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }

  static final Card[] TYPED = { Card.FORCE_MARCH, Card.BAYONET_CHARGE, Card.BOMBARD, Card.CAVALRY_CHARGE, Card.FIRE_AND_HOLD, Card.LEADERSHIP };
  static Game play(boolean on, String... units) { return play(Card.FORCE_MARCH, on, units); }
  static Game play(Card card, boolean on, String... units) {
    StringBuilder sb = new StringBuilder("code: TEST04\ncollection: Test\nofficial: no\nname: Force March\ndate: 30 December 2026\nboard: 13 9\n"
        + "side: TOP Austrian AUSTRIAN cards=5 commander=A\nside: BOTTOM French FRENCH cards=5 first commander=B\nbanners: 7\nunit: TOP AUSTRIAN LN 6,1\n");
    for (String u : units) sb.append("unit: BOTTOM FRENCH ").append(u).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(7)); g.start();
    if (!on) g.options.remove(Game.TYPE_SECTIONS);
    g.hands.get(Side.BOTTOM).set(0, card);
    g.apply(new Action(Action.Type.PLAY_CARD, card.name()));
    return g;
  }
  static boolean refused(Game g, String section) {
    try { g.apply(new Action(Action.Type.ORDER_SECTION, section)); return false; } catch (RuntimeException e) { return true; }
  }

  /** An Epic game at a Command card choice, the side's infantry only where wanted; its hand and Courier Rack as given. */
  static Game epic(Flank only, Card[] hand, Card[] rack) {
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t); if (!s.code.startsWith("EPIC")) continue;
      Game e = new Game(s, new Random(3)); e.start(new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:2")));
      Random r = new Random(3);
      for (int i = 0; i < 200 && e.phase() != Game.Phase.OVER && e.decision().kind != Kind.PLAY_CARD; i++) e.apply(RandomPlayer.choose(e, r));
      if (e.phase() == Game.Phase.OVER || e.decision().kind != Kind.PLAY_CARD) continue;
      for (Piece p : new ArrayList<>(e.own(e.active))) if (p.arm() == Types.Arm.INFANTRY && !(e.board.flanks(p.hex, e.active).contains(only) && e.board.flanks(p.hex, e.active).size() == 1)) { p.gone = true; p.hex = null; }
      if (e.forceMarchUnits(e.active, only).isEmpty()) continue;
      List<Card> h = e.hands.get(e.active); h.clear(); h.addAll(Arrays.asList(hand)); e.rack.clear(); e.rack.addAll(Arrays.asList(rack));
      e.cardDecision(); return e;
    }
    throw new IllegalStateException("no scenario");
  }
  static String error(Game g, Action a) { try { g.apply(a); return ""; } catch (ccue.engine.GameError e) { return e.getMessage(); } }
  static void pairs() {
    // infantry only in the centre: Force March not beside a card for the centre while another pair does
    Game g = epic(Flank.CENTER, new Card[] { Card.FORCE_MARCH, Card.PROBE_LEFT }, new Card[] { Card.ATTACK_CENTER, Card.PROBE_CENTER });
    check(!g.decision().cards.contains(Card.FORCE_MARCH) && g.decision().cards.contains(Card.PROBE_LEFT), "Epic: Force March not offered from the hand when every rack card takes the only section with infantry " + g.decision().cards);
    String m = error(g, new Action(Action.Type.PLAY_CARD, "FORCE_MARCH"));
    check(m.contains("must be played in a section") || m.contains("err.typeSection"), "Epic: refused with a plain message (" + m + ")");
    g = epic(Flank.CENTER, new Card[] { Card.FORCE_MARCH, Card.PROBE_LEFT }, new Card[] { Card.ATTACK_CENTER, Card.PROBE_RIGHT });
    check(g.decision().cards.contains(Card.FORCE_MARCH), "Epic: offered when a rack card goes elsewhere");
    g.apply(new Action(Action.Type.PLAY_CARD, "FORCE_MARCH"));
    check(g.decision().cards.equals(Arrays.asList(Card.PROBE_RIGHT)), "Epic: and then only that rack card " + g.decision().cards);
    g = epic(Flank.CENTER, new Card[] { Card.ATTACK_CENTER, Card.PROBE_LEFT }, new Card[] { Card.FORCE_MARCH, Card.PROBE_RIGHT });
    g.apply(new Action(Action.Type.PLAY_CARD, "ATTACK_CENTER"));
    check(!g.decision().cards.contains(Card.FORCE_MARCH), "Epic: Force March stays on the rack beside a Centre card " + g.decision().cards);
    m = ""; try { Epic.rackPick(g, new Action(Action.Type.CHOOSE_CARD, "FORCE_MARCH")); } catch (ccue.engine.GameError e) { m = e.getMessage(); }
    check(m.contains("must be played in a section") || m.contains("err.typeSection"), "Epic: from the rack too: refused with a plain message (" + m + ")");
    // the other card's section is open: the one with infantry is kept for Force March
    g = epic(Flank.CENTER, new Card[] { Card.LEADERSHIP, Card.PROBE_LEFT }, new Card[] { Card.FORCE_MARCH });
    g.epicCards = new Card[] { Card.LEADERSHIP, Card.FORCE_MARCH }; g.epicSec = new Flank[2];
    check(!Epic.allowed(g, 0).contains(Flank.CENTER) && Epic.allowed(g, 1).equals(Arrays.asList(Flank.CENTER)), "Epic: the other card leaves Force March its section " + Epic.allowed(g, 0) + " " + Epic.allowed(g, 1));
    g.options.remove(Game.TYPE_SECTIONS);
    check(Epic.playableHand(g, Arrays.asList(Card.FORCE_MARCH, Card.PROBE_LEFT)).contains(Card.FORCE_MARCH), "a game begun before: as it was");
    g.options.add(Game.TYPE_SECTIONS);
  }

  public static void main(String[] a) {
    check(Game.startAction(new TreeSet<>()).args.contains(Game.TYPE_SECTIONS), "new games have the rule");
    check(!Game.UPGRADABLE.contains(Game.TYPE_SECTIONS), "a game in progress stays as it was begun");
    // infantry in the centre and on the right, cavalry only on the left
    String[] mixed = { "LC 2,8", "LN 7,8", "LN 12,8" };
    Game g = play(true, mixed);
    check(g.decision().kind == Kind.ORDER_SECTION && g.decision().options.equals(Arrays.asList("CENTER", "RIGHT")), "the section without infantry is not offered " + g.decision().options);
    check(refused(g, "LEFT"), "and is refused");
    check(!refused(g, "RIGHT") && g.unitAt(Board.parse("12,8")).ordered && !g.unitAt(Board.parse("7,8")).ordered, "a section with infantry marches");
    g = play(false, mixed);
    check(g.decision().options.size() == 3 && !refused(g, "LEFT"), "a game begun before: every section, as it was");
    // no infantry at all: one unit
    g = play(true, "LC 2,8", "LC 7,8", "LC 12,8");
    check(g.decision().kind == Kind.ORDER && g.decision().max == 1 && g.decision().pieces.size() == 3, "no infantry at all: 1 unit of your choice (" + g.decision() + ")");

    // each card in a standard game with none of what it names: 1 unit of any kind
    for (Card c : TYPED) {
      String other = c == Card.CAVALRY_CHARGE ? "LN" : c == Card.FIRE_AND_HOLD || c == Card.LEADERSHIP ? "LC" : "LC", second = c == Card.LEADERSHIP ? "LN" : other;
      g = play(c, true, other + " 2,8", second + " 7,8", other + " 12,8");
      check(g.decision().kind == Kind.ORDER && g.decision().max == 1 && g.decision().pieces.size() == 3, c.title + ", none of what it names: 1 unit of your choice");
    }
    g = play(true, "LC 6,2", "LC 7,8", "LC 12,8");   // (one next to the enemy: the bot leaves a unit with nothing to gain unordered)
    Action bot = new HeuristicBot().choose(g, new Random(1)); g.apply(bot);
    check(bot.type == Action.Type.ORDER, "the bot orders its 1 unit (" + bot.encode() + ")");
    // "-Or- 1 unit of your choice" printed as a plain choice: always open
    g = play(Card.LA_GRANDE_MANOEUVRE, true, "LN 2,8", "LN 7,8", "LC 12,8");
    check(g.decision().kind == Kind.ORDER && g.decision().max == 3, "La Grande Manoeuvre: up to 4 units");
    Piece one = g.unitAt(Board.parse("7,8")); g.apply(new Action(Action.Type.ORDER, String.valueOf(one.id)));
    check(g.lgmSingle(one), "La Grande Manoeuvre: or 1 unit, which battles as normal");
    for (Card c : new Card[] { Card.TAKE_COMMAND_ANY, Card.TAKE_COMMAND_LEFT, Card.TAKE_COMMAND_CENTER, Card.TAKE_COMMAND_RIGHT }) {
      g = play(c, true, "LN 2,8", "LN 7,8", "LC 12,8");
      check(g.decision().kind == Kind.ORDER && g.decision().max == 1 && g.decision().pieces.size() == 3, c.title + ", no Leader: 1 unit, any section");
    }
    // no alternative printed: none given
    for (Card c : new Card[] { Card.GIVE_THEM_COLD_STEEL, Card.PROBE_LEFT }) {
      g = play(c, true, "LN 7,8", "LC 12,8");
      boolean none = g.active() != Side.BOTTOM || g.phase() != Game.Phase.ORDER; for (Piece q : g.pieces()) if (q.side == Side.BOTTOM && q.ordered) none = false;
      check(none, c.title + ", nobody it can order: no order in its place");
    }
    // Epic, 2 players, each card: the pair that would leave it no section with its pieces
    for (Card c : TYPED) {
      Game e = epic(Flank.CENTER, new Card[] { c, Card.PROBE_LEFT }, new Card[] { Card.ATTACK_CENTER });
      for (Piece p : new ArrayList<>(e.own(e.active))) if (Epic.ofType(p, c) && !e.board.flanks(p.hex, e.active).equals(EnumSet.of(Flank.CENTER))) { p.gone = true; p.hex = null; }
      if (!Epic.withType(e, c).equals(EnumSet.of(Flank.CENTER))) { System.out.println("     " + c.title + ": none in the centre here, not tried"); continue; }
      e.cardDecision(); boolean now = e.decision().cards.contains(c);
      e.options.remove(Game.TYPE_SECTIONS); e.cardDecision(); boolean was = e.decision().cards.contains(c);
      check(!now && was, "Epic, " + c.title + ": not beside the Centre card that takes its only section (begun before: " + (was ? "offered" : "not offered") + ")");
    }
    // Epic, 2 players: no infantry at all orders 1 unit too
    for (boolean on : new boolean[] { true, false }) {
      int seen = 0, ones = 0;
      for (String t : Scenario.builtIn()) {
        Scenario s = Scenario.parse(t); if (!s.code.startsWith("EPIC") || seen >= 6) continue;
        Game e = new Game(s, new Random(3)); e.start(new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:2")));
        if (!on) e.options.remove(Game.TYPE_SECTIONS);
        Random r = new Random(3);
        for (int i = 0; i < 200 && e.phase() != Game.Phase.OVER && e.decision().kind != Kind.PLAY_CARD; i++) e.apply(RandomPlayer.choose(e, r));
        if (e.phase() == Game.Phase.OVER || e.decision().kind != Kind.PLAY_CARD) continue;
        Side sd = e.active; List<Piece> foot = new ArrayList<>(); for (Piece p : e.own(sd)) if (p.arm() == Types.Arm.INFANTRY) foot.add(p);
        for (Piece p : foot) { p.gone = true; p.hex = null; }
        e.epicCards = new Card[] { Card.FORCE_MARCH }; e.epicSec = new Flank[] { Flank.CENTER }; e.epicSeat = new String[] { "CIC" }; e.phase = Game.Phase.ORDER;
        Epic.startCardGo(e, 0); seen++;
        if (e.decision() != null && e.decision().kind == Kind.ORDER && e.decision().max == 1) ones++;
      }
      check(seen > 0 && ones == (on ? seen : 0), "Epic, no infantry at all, " + (on ? "new" : "begun before") + ": 1 unit in " + ones + " of " + seen);
    }

    pairs();
    // random games
    List<String> epic = new ArrayList<>(), gb = new ArrayList<>(), std = new ArrayList<>();
    for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.startsWith("EPIC")) epic.add(t); else if (s.code.startsWith("GB")) gb.add(t); else if (std.size() < 40) std.add(t); }
    String[] fm = { "STD", "EPIC", "GB", "GB1", "MCG" };
    for (int f = 0; f < fm.length; f++) {
      int typed = 0, misplaced = 0, copied = 0, marches = 0, sections = 0, empty = 0, bad = 0; List<String> src = f == 0 ? std : f == 1 ? epic : gb;
      for (int k = 0; k < (f == 0 ? 24 : 12); k++) {
        Game x = new Game(Scenario.parse(src.get(k % src.size())), new Random(500 + k)); Random r = new Random(900 + k);
        Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90"));
        if (f == 1) o.add("PLAYERS:2"); if (f == 2 || f == 3) o.add("PLAYERS:8"); if (f == 3) { o.add("GB1"); o.add(GrandBattle.CORPS_HAND); } if (f == 4) { o.add("GBP:MCG"); o.add("PLAYERS:2"); }
        x.start(o); if (Boolean.getBoolean("before")) x.options.remove(Game.TYPE_SECTIONS);   // -Dbefore=true: how often it happened before
        try {
          for (int i = 0; i < 1500 && x.phase() != Game.Phase.OVER; i++) {
            Decision d = x.decision();
            if (d.kind == Kind.ORDER_SECTION && d.msg != null && "prompt.forceMarch".equals(d.msg.key)) { sections++; for (String s : d.options) if (x.forceMarchUnits(d.side, Flank.valueOf(s)).isEmpty()) bad++; }
            if (d.kind == Kind.ORDER_SECTION && f == 4 && x.epicCards[x.epicSecIdx] == Card.FORCE_MARCH) {
              int b = x.epicBoard[x.epicSecIdx]; sections++;
              Set<Flank> with = EnumSet.noneOf(Flank.class); for (Piece p : x.own(d.side)) if (p.arm() == Types.Arm.INFANTRY) with.addAll(TwoBoards.flanks(x.board, p.hex, d.side, b));
              for (String s : d.options) if (!with.isEmpty() && !with.contains(Flank.valueOf(s))) bad++;
            }
            if (d.kind == Kind.ORDER_SECTION && d.msg != null && "prompt.gbHalf".equals(d.msg.key) && x.epicCards[x.epicSecIdx] == Card.FORCE_MARCH) { sections++; if (d.options.size() != 2) bad++; }
            int before = x.log().size(), idx = x.epicIdx, turn = x.turn; Card eff = x.effective; String was = d + " cards " + Arrays.toString(x.epicCards) + " sections " + Arrays.toString(x.epicSec) + " seats " + Arrays.toString(x.epicSeat) + " hand " + x.hands.get(x.active) + " rack " + x.rack;
            x.apply(RandomPlayer.choose(x, r));
            if (x.epicIdx >= 0 && x.epicCards != null && (x.epicIdx != idx || x.turn != turn || x.effective != eff) && Orders.namesType(x.effective)) {
              typed++; boolean here = false, any = false;
              for (Piece p : x.own(x.active)) if (Epic.ofType(p, x.effective)) { any = true; if (Epic.inPlay(x, p)) here = true; }
              if (any && !here && x.epicCards[x.epicIdx] == Card.COUNTER_ATTACK) copied++;   // a Counter-attack plays only in the section facing the card it copies: as it was
              else if (any && !here) { misplaced++; System.out.println("misplaced: " + x.scenario.code + " " + x.effective + " cards " + Arrays.toString(x.epicCards) + " sections " + Arrays.toString(x.epicSec) + " seats " + Arrays.toString(x.epicSeat) + " from " + was); }
            }
            for (String l : x.log().subList(before, x.log().size())) if (l.startsWith("Force March orders all ")) { marches++; if (l.startsWith("Force March orders all 0")) { empty++; if (!x.noMarchers(d.side)) System.out.println("nobody: " + x.scenario.code + " " + was); } }
          }
          Game y = Game.replay(x.scenario, x.encodedHistory()); if (!y.log().equals(x.log())) { bad++; System.out.println("replay differs " + x.scenario.code); }
        } catch (RuntimeException e) { bad++; e.printStackTrace(System.out); }
      }
      check(bad == 0 && marches > 0 && empty == 0 && misplaced == 0, fm[f] + ": Force Marches " + marches + ", sections or halves asked " + sections + ", with nobody to march " + empty + "; cards naming a kind of piece " + typed + ", without any " + misplaced + " (a Counter-attack's copy " + copied + "), problems " + bad);
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}
