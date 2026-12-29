// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import ccnue.engine.*;
import ccue.engine.Side;

/**
 * Live bridge test: a scripted v4 player. A plain v4.2.11 client (driven through V4Play, so with v4's own controls only)
 * joins the room UE's hidden player hosts on a private server, takes its side, draws its own hand, and then plays its
 * side's steps at random when told ("PLAY"), keeping its own copy of the game ("STATE &lt;file&gt;" from the bridge,
 * "ACT &lt;action&gt;" for the UE player's steps). Lines: "V4OPP ready", "V4OPP did &lt;action&gt;", "V4OPP done",
 * "V4OPP diff &lt;what&gt;". Run by harness/BridgeDrive.
 *   java -Duser.home=&lt;tmp&gt; -cp "&lt;out&gt;:build/mod:$V/*" ccnue.vassal.V4Opp &lt;v4 .vmod&gt; &lt;room&gt; &lt;host:port&gt; &lt;v4 side&gt; &lt;scenario code&gt; [seed]
 */
public class V4Opp {
  static void say(String s) { System.out.println("V4OPP " + s); System.out.flush(); }

  public static void main(String[] a) throws Exception {
    int code = 0;
    try { run(a); } catch (Throwable t) { say("FAILED " + t); t.printStackTrace(System.out); code = 1; }
    System.out.flush(); Runtime.getRuntime().halt(code);
  }

  static void run(String[] a) throws Exception {
    Path v4mod = Paths.get(a[0]); String room = a[1], server = a[2], side = a[3], code = a[4];
    Random rnd = new Random(a.length > 5 ? Long.parseLong(a[5]) : 7);
    Path tmp = Files.createTempDirectory("v4opp");
    V4Play p = V4Play.forModule(null, v4mod, tmp.resolve("opp.vlog"), System.out);
    String name = "v4 opponent";
    p.secret = "v4opp-" + Long.toHexString(System.nanoTime());
    p.hostScenario(code, side, name);
    p.wizardSide = side; p.wizardFallback = null;
    p.startVassal();
    GameModule gm = p.gm;
    p.onEdt(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, name); gm.getPrefs().setValue(GameModule.SECRET_NAME, p.secret); return null; });
    ChatServerConnection sc = (ChatServerConnection) gm.getServer();
    Properties sp = new Properties(); sp.setProperty("type", "private");
    sp.setProperty("nodeHost", server.substring(0, server.lastIndexOf(':'))); sp.setProperty("nodePort", server.substring(server.lastIndexOf(':') + 1));
    p.onEdt(() -> { ((VASSAL.chat.HybridClient) sc).setDelegate(VASSAL.chat.ChatServerFactory.build(sp)); ((VASSAL.chat.HybridClient) sc).getDelegate().setConnected(true); return null; });
    for (int i = 0; i < 150 && !sc.isConnected(); i++) Thread.sleep(200);
    if (!sc.isConnected()) throw new IOException("could not connect");
    if (System.getProperty("v4opp.host") != null) { V4Room.host(p, sc, room, code); V4Room.lock(p, sc, false); }   // the v4 player opens the room and sets the battle up (UE plays in it)
    else { V4Room.join(p, sc, room); p.as(p.hostSide); p.hostSeat(); }
    p.bridgeSide = p.hostSide; p0side = p.hostSide;
    p.as(p.hostSide);
    if (System.getProperty("v4opp.host") == null) p.onEdt(() -> { p.matchPieces(); return null; });   // (the counters matched before Mother Russia makes any stronger)
    if (System.getProperty("v4opp.host") == null) {   // this side's Mother Russia, made in v4 before the deal, as its player does
      for (int k = 0; k < 50; k++) {
        ccnue.engine.Decision d = p.g.decision();
        if (d == null || d.side != p.hostSide || d.msg == null || !d.msg.key.startsWith("prompt.motherRussia")) break;
        Action x = choose(p.g, rnd); if (x == null) break; p.g.apply(x); say("pre " + x.encode());
      }
      p.preBattle(p.hostSide);
    }
    p.hostOpeningHand();
    say("ready");
    java.util.concurrent.BlockingQueue<String> q = new java.util.concurrent.LinkedBlockingQueue<>();
    Thread rd = new Thread(() -> { try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) { for (String l; (l = in.readLine()) != null; ) q.add(l); } catch (IOException ignored) { } q.add("EOF"); });
    rd.setDaemon(true); rd.start();
    boolean matched = false;
    while (true) {
      String line = q.poll(1, java.util.concurrent.TimeUnit.SECONDS);
      if (line == null) continue;
      if (line.equals("EOF")) break;
      try {
        if (line.equals("REMATCH")) { matched = false; say("rematch"); continue; }   // the bridge's game begun afresh (UE joined a game under way): pieces matched again by place
        if (line.startsWith("STATE ") || line.startsWith("SYNC ")) {   // SYNC: the game as the bridge has it, not compared
          Game g = load(Paths.get(line.substring(line.indexOf(' ') + 1).trim()));
          if (matched && line.startsWith("STATE ")) for (String d : diff(p.g, g)) say("diff " + d);
          p.g = g;
          if (!matched) { p.v4.clear(); p.onEdt(() -> { p.matchPieces(); return null; }); matched = true; }
          p.adopt(g, null);
          if (matched) p.ownLosses();   // the UE player's hits on its pieces: its own to take in v4
          say("adopted " + g.historySize());
        } else if (line.startsWith("ANSWER ")) {   // the UE player's answer to its attack: its dice, then the attack's (held, or rolled now)
          String[] x = line.substring(7).trim().split(" ");
          Action ans = Action.decode(x[0]);
          Deque<Types.Face> steer = new ArrayDeque<>();
          if (x.length > 1 && !x[1].equals("-")) for (String f : x[1].split(",")) steer.add(Types.Face.valueOf(f));
          int ueDice = steer.size();
          Game c = Game.replay(p.g.scenario, p.g.encodedHistory(), new Random(rnd.nextLong()));
          c.steerDie = () -> { Types.Face f = steer.pollFirst(); return f != null ? f : held.pollFirst(); };
          int r0 = p.g.rolls.size();
          c.apply(ans.fresh());
          List<String> hh = c.encodedHistory(); Action rec = Action.decode(hh.get(hh.size() - 1));
          boolean usedHeld = heldWas != null && held.isEmpty();
          p.step = p.g.historySize(); p.followed(rec);
          // its own dice of the step, not rolled yet (the attack's, when it waited for the answer)
          boolean skip = usedHeld;
          for (int i = r0; i < p.g.rolls.size(); i++) { Combat.Roll r = p.g.rolls.get(i); if (r.side != p.hostSide) continue; if (skip && r.faces.equals(heldWas)) { skip = false; continue; } p.roll(r); }
          if (usedHeld) heldWas = null;
          p.waitQuiet(300);
          say("answered " + rec.encode() + " (UE dice " + ueDice + ")");
        } else if (line.startsWith("ACT ")) {
          String e = line.substring(4).trim(); if (e.startsWith("*")) e = e.substring(1);
          p.followed(Action.decode(e));
        } else if (line.equals("PLAY") || line.startsWith("PLAY ")) {   // PLAY n: n steps only (a turn left part played)
          int limit = line.length() > 5 ? Integer.parseInt(line.substring(5).trim()) : 200;
          // a new turn of its own: v4 must have the other player's End Turn first (a v4 player sees it come)
          if (p.g.active() == p.hostSide && p.g.decision() != null && p.g.decision().kind == Decision.Kind.PLAY_CARD)
            for (int w = 0; w < 50; w++) {
              Object act = p.onEdt(() -> { VASSAL.build.module.properties.MutableProperty mp = VASSAL.build.module.properties.MutableProperty.Util.findMutableProperty("gActiveSide", Collections.singletonList(GameModule.getGameModule())); return mp == null ? null : mp.getPropertyValue(); });
              if (act == null || p.v4side.get(p.hostSide).equals(act)) break;
              Thread.sleep(200);
            }
          for (int k = 0; k < limit; k++) {
            Decision d = p.g.decision();
            if (d != null && d.side != p.hostSide && d.kind == Decision.Kind.RESPOND && d.options.contains("NONE") && p.g.active() == p.hostSide && realReaction(d)) {
              // its own attack, which the UE player may answer (First Strike, a square, a Tactician card): the v4 player waits
              // for the answer (-Dv4opp.waitReact), or rolls at once and keeps that roll for the attack (the dice stand)
              if (!Boolean.getBoolean("v4opp.waitReact")) {
                p.step = p.g.historySize(); p.answerOnly(new Action(Action.Type.RESPOND, "NONE"), p.hostSide);
                held.clear(); held.addAll(p.answerFaces); heldWas = new ArrayList<>(p.answerFaces);
                say("rolled " + held);
              }
              say("react");
              break;
            }
            if (d != null && d.side != p.hostSide && d.kind == Decision.Kind.RESPOND && d.options.contains("NONE") && p.g.active() == p.hostSide) {
              // its own attack: a v4 attacker rolls at once, without waiting for a reaction (the UE side's no reaction, with the dice)
              Game c = Game.replay(p.g.scenario, p.g.encodedHistory(), new Random(rnd.nextLong()));
              c.apply(new Action(Action.Type.RESPOND, "NONE"));
              List<String> hh = c.encodedHistory(); Action rec = Action.decode(hh.get(hh.size() - 1));
              p.step = p.g.historySize(); p.mirror(rec); p.waitQuiet(300);
              say("did " + rec.encode());
              continue;
            }
            if (d == null || d.side != p.hostSide || p.g.phase() == Game.Phase.OVER) break;
            // no reaction: a v4 player just lets the attack come (the other player's attack; its own turn's questions,
            // a garrison left in a town, it answers)
            if (d.kind == Decision.Kind.RESPOND && d.options.contains("NONE") && p.g.active() != p.hostSide) break;
            if (d.kind == Decision.Kind.COMBAT || d.kind == Decision.Kind.PLAY_CARD) { held.clear(); heldWas = null; }   // a roll held for an attack that did not go on: set aside
            Action rec = choose(p.g, rnd);
            if (rec == null) { say("no move at " + d.kind); break; }
            Side activeWas = p.g.active(); int turnWas = p.g.turnNumber();
            p.step = p.g.historySize();
            List<Types.Face> hw = heldWas; boolean[] skipped = { false };
            if (hw != null && held.isEmpty()) p.skipRoll = r -> { if (skipped[0] || r.side != p.hostSide || !r.faces.equals(hw)) return false; skipped[0] = true; return true; };   // rolled already, before the answer
            try { p.mirror(rec); } finally { p.skipRoll = null; if (skipped[0]) heldWas = null; }
            p.waitQuiet(300);
            say("did " + rec.encode());
            // an answer that ended the other player's turn: their End Turn comes first (a v4 player waits for it)
            if (activeWas != p.hostSide && (p.g.active() != activeWas || p.g.turnNumber() != turnWas)) { say("turnover"); break; }
          }
          say("done");
        }
      } catch (Exception | Error e) { say("error " + e); e.printStackTrace(System.out); say("done"); }
    }
  }

  /** The attack's roll made before the UE player's answer, not yet used, and as it was rolled. */
  static final Deque<Types.Face> held = new ArrayDeque<>(); static List<Types.Face> heldWas;
  static boolean realReaction(Decision d) { for (String o : d.options) if (!o.startsWith("NONE")) return true; return false; }
  /** A random legal step, with the dice and draws it makes recorded. */
  static final Map<String, Integer> COVER = new HashMap<>();
  /** The card an action plays (a Command card, or a Tactician card played as an answer), or null. */
  static String coverCard(Action x) {
    if (x.type == Action.Type.PLAY_CARD) return x.arg(0);
    if (x.type == Action.Type.RESPOND && x.arg(0) != null && x.arg(0).startsWith("TAC:")) return x.arg(0).substring(4);
    return null;
  }
  static Action choose(Game g, Random rnd) {
    // -Dv4opp.ssEnemy: Short Supply played whenever in hand, always on an enemy unit (the test of the owner moving it back)
    if (System.getProperty("v4opp.ssEnemy") != null) {
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.PLAY_CARD && g.hand(d.side).contains(Card.SHORT_SUPPLY)) {
        Game c = Game.replay(g.scenario, g.encodedHistory(), new Random(rnd.nextLong()));
        try { c.apply(new Action(Action.Type.PLAY_CARD, "SHORT_SUPPLY")); List<String> h = c.encodedHistory(); return Action.decode(h.get(h.size() - 1)); } catch (RuntimeException e) { }
      }
      if (d != null && d.kind == Decision.Kind.SELECT_PIECE && d.msg != null && "prompt.shortSupply".equals(d.msg.key))
        for (int id : d.pieces) if (g.piece(id).side != d.side) return new Action(Action.Type.SELECT_PIECE, String.valueOf(id));
    }
    // -Dv4opp.tcSame (Epic): Take Command played whenever in hand, the turn's other card put in its section (the misread
    // seen in a v4-hosted room: a v4 player's Take Command beside a second card in one section)
    if (Boolean.getBoolean("v4opp.tcSame")) {
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.PLAY_CARD) for (Card c : g.hand(d.side)) if (c.isTakeCommand()) {
        Game c2 = Game.replay(g.scenario, g.encodedHistory(), new Random(rnd.nextLong()));
        try { c2.apply(new Action(Action.Type.PLAY_CARD, c.name())); List<String> h = c2.encodedHistory(); return Action.decode(h.get(h.size() - 1)); } catch (RuntimeException e) { }
      }
      Card[] ec = g.epicCards(); String sec = null, other = null;
      boolean tcOpen = false;
      if (ec != null) for (int i = 0; i < ec.length; i++) if (ec[i] != null) { if (g.epicPlace(i) == null) { if (ec[i].isTakeCommand()) tcOpen = true; continue; } if (ec[i].isTakeCommand()) sec = g.epicPlace(i); else other = g.epicPlace(i); }
      if ((sec != null || other != null) && d != null) for (int t = 0; t < 60; t++) {
        Action x = RandomPlayer.choose(g, new Random(rnd.nextLong()));
        if (x == null) continue;
        String ex = x.encode();
        boolean ok = sec != null ? ex.contains("SEC:" + sec) : tcOpen && other != null ? ex.endsWith("|" + other) || ex.contains("SEC:" + other) : ex.contains("TAKE_COMMAND") && (ex.contains("SEC:" + other) || ex.contains("TAKE_COMMAND_" + other));
        if (!ok) continue;
        Game c2 = Game.replay(g.scenario, g.encodedHistory(), new Random(rnd.nextLong()));
        try { c2.apply(x); List<String> h = c2.encodedHistory(); return Action.decode(h.get(h.size() - 1)); } catch (RuntimeException e) { }
      }
    }
    // -Dv4opp.prefer=<regex>: an action whose encoding matches is taken when one is found (RESPOND|GUERRILLA, a card);
    // -Dv4opp.cover=true: of the cards that could be played, the one played least so far (every Command and Tactician
    // card tried); each card played prints "COVER <side> <card>"
    String prefer = System.getProperty("v4opp.prefer"); boolean cover = Boolean.getBoolean("v4opp.cover");
    if ((prefer != null || cover) && g.decision() != null) {
      List<Action> cand = new ArrayList<>(); Set<String> seen = new HashSet<>();
      for (int t = 0; t < 80; t++) { Action x = RandomPlayer.choose(g, new Random(rnd.nextLong())); if (x != null && seen.add(x.encode())) cand.add(x); }
      Decision d = g.decision();
      if (d.options != null) for (String o : d.options) { Action x = new Action(Action.Type.RESPOND, o); if (seen.add(x.encode())) cand.add(x); }
      Action best = null; int bestN = Integer.MAX_VALUE;
      for (Action x : cand) {
        String ex = x.encode();
        if (prefer != null && ex.matches("(?s).*(" + prefer + ").*")) { best = x; break; }
        String card = coverCard(x);
        if (cover && card != null) { int n = COVER.getOrDefault(card, 0); if (n < bestN) { bestN = n; best = x; } }
      }
      if (best != null) {
        Game c = Game.replay(g.scenario, g.encodedHistory(), new Random(rnd.nextLong()));
        try { c.apply(best); List<String> h = c.encodedHistory(); Action done = Action.decode(h.get(h.size() - 1));
          String card = coverCard(best); if (card != null) { COVER.merge(card, 1, Integer::sum); System.out.println("COVER " + d.side + " " + card); }
          return done; } catch (RuntimeException e) { }
      }
    }
    for (int t = 0; t < 20; t++) {
      Action x = RandomPlayer.choose(g, new Random(rnd.nextLong()));
      if (x == null) return null;
      if (x.type == Action.Type.PLAY_CARD && "FIRST_STRIKE".equals(x.arg(0)) && t < 19) continue;
      // -Dv4opp.aggr: fights wanted (First Strike tests): passing on orders, moves or fights only after 12 tries
      if (Boolean.getBoolean("v4opp.aggr") && t < 12 && (x.type == Action.Type.COMBAT_DONE || x.type == Action.Type.MOVES_DONE || x.type == Action.Type.ORDERS_DONE)) continue;   // its turn-less play: the v4 reader takes First Strike as a reply only
      Game c = Game.replay(g.scenario, g.encodedHistory(), new Random(rnd.nextLong()));
      Deque<Types.Face> hq = new ArrayDeque<>(held);
      if (!hq.isEmpty()) c.steerDie = hq::pollFirst;   // the attack's dice, rolled already
      try { c.apply(x); } catch (RuntimeException e) { continue; }
      if (!held.isEmpty() && hq.size() < held.size()) held.clear();
      List<String> h = c.encodedHistory();
      return Action.decode(h.get(h.size() - 1));
    }
    return null;
  }

  static Game load(Path f) throws IOException {
    String text = null; List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(f, StandardCharsets.UTF_8)) {
      if (l.startsWith("TEXT ")) text = new String(Base64.getDecoder().decode(l.substring(5)), StandardCharsets.UTF_8);
      else if (l.startsWith("H ")) h.add(l.substring(2));
    }
    return Game.replay(Scenario.parse(text), h);
  }

  /** What two copies of a game disagree on: units, hands, banners, whose turn. */
  static Side p0side;
  static List<String> diff(Game a, Game b) {
    List<String> l = new ArrayList<>();
    if (a == null) return l;
    if (a.turnNumber() != b.turnNumber() || a.active() != b.active()) l.add("turn " + a.turnNumber() + a.active() + " vs " + b.turnNumber() + b.active());
    Map<Integer, Piece> bp = new HashMap<>(); for (Piece q : b.pieces()) bp.put(q.id, q);
    for (Piece q : a.pieces()) {
      Piece r = bp.get(q.id); if (r == null) { l.add("piece " + q.id + " missing"); continue; }
      if (!Objects.equals(q.hex, r.hex) || q.blocks != r.blocks || q.gone != r.gone) l.add(q.label() + " " + q.hex + "/" + q.blocks + (q.gone ? " gone" : "") + " vs " + r.hex + "/" + r.blocks + (r.gone ? " gone" : ""));
    }
    for (Side s : Side.values()) {
      if (s != p0side) continue;   // the other player's hand: not the v4 player's to know (its copy draws with its own seeds)
      List<Card> x = new ArrayList<>(a.hand(s)), y = new ArrayList<>(b.hand(s)); Collections.sort(x); Collections.sort(y);
      if (!x.equals(y)) l.add("hand " + s + " " + x + " vs " + y);
      if (a.banners(s) != b.banners(s)) l.add("banners " + s + " " + a.banners(s) + " vs " + b.banners(s));
    }
    return l;
  }
}
