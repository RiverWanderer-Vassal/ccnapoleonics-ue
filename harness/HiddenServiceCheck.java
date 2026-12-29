// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import ccue.vassal.DiceService;
import ccue.vassal.HandService;
import java.util.*;
import javax.swing.SwingUtilities;

/**
 * Hidden hands with the module's own part ({@link HiddenPlay}) on two computers and the real service (fairplay-service
 * on its local dev server, with a high ROLL_LIMITER): seats claimed before the start, the opening, draws, reveals and
 * reshuffles through the service, a finished game published, and the watch's warning when the opponent has a card shown
 * that no rule called for. No Vassal and no art needed.
 *   java -Dccue.diceUrl=http://127.0.0.1:8787 -Dccue.diceKey=KEY -cp "build/mod:out:$V/*" ccnue.vassal.HiddenServiceCheck [steps] [scenario codes, comma] [options, comma]
 */
public final class HiddenServiceCheck {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }

  /** One player's computer. */
  static final class Client implements HiddenPlay.Host {
    final Side side; final Set<String> cards, asks; final Identity id; final HiddenPlay hidden; volatile Game game; Client other;
    volatile boolean busy, waiting; volatile String trouble; final List<String> warned = new ArrayList<>();
    Client(Side s, Set<String> cards, Set<String> asks) throws Exception { side = s; this.cards = cards; this.asks = asks; id = Identity.fresh(); hidden = new HiddenPlay(this); }
    @Override public Game game() { return game; }
    @Override public List<Identity> identities() { return Collections.singletonList(id); }
    @Override public void busy(boolean on) { busy = on; }
    @Override public void flash(String s) { }
    @Override public void waiting(String kind) { }
    @Override public void warn(String s) { warned.add(s); }
    @Override public void refresh() { if (game.hiddenHands()) hidden.attach(game, cards, asks); }
    /** As CCNUEModule.startWith. */
    void start(Action a) {
      waiting = true;
      try { game.applyRecorded(a); } catch (HiddenHands.Need n) { hidden.resolve(game, a, n, () -> start(a), e -> { trouble = "start: " + e; waiting = false; }); return; }
      sent(a);
    }
    /** As CCNUEModule.actLocal. */
    @Override public void act(Action a) {
      waiting = true;
      try {
        hidden.attach(game, cards, asks); HiddenHands.prepare(game, a);
        Game c = game.quickCopy();
        if (c != null) { Action t = Action.decode(a.encode()); try { c.applyRecorded(t); } catch (HiddenHands.Need n) { if (a.seed() == null && t.seed() != null) a.withSeed('L', t.seed(), null); throw n; /* the dice this need was found with stay */ } catch (RuntimeException e) { } }
        game.apply(a);
      } catch (HiddenHands.Need n) { if (Boolean.getBoolean("trace")) System.out.println("  need " + a.type + " " + n.getMessage() + " parts " + a.hiddenDeals().size() + "/" + a.hiddenReveals().size() + "/" + a.hiddenHandOvers((char) 72).size() + " T " + a.hiddenDeals((char) 84).size()); hidden.resolve(game, a, n, () -> act(a), e -> { trouble = a.type + ": " + e; waiting = false; }); return; }
      catch (RuntimeException e) { waiting = false; refused = String.valueOf(e.getMessage()); return; }
      sent(a);
    }
    volatile String refused;
    void sent(Action a) { other.game.applyRecorded(Action.decode(a.encode())); refresh(); other.refresh(); waiting = false; }
  }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  static void settle(Client c) throws Exception { for (int i = 0; i < 6000 && (c.waiting || c.busy); i++) Thread.sleep(5); if (c.trouble != null) throw new IllegalStateException(c.trouble); if (c.waiting) throw new IllegalStateException("still waiting"); }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCNue"; HiddenPlay.WATCH_MS = 0;
    int steps = args.length > 0 ? Integer.parseInt(args[0]) : 200; Set<String> codes = new HashSet<>(Arrays.asList((args.length > 1 ? args[1] : "BH01").split(",")));
    for (String t : Scenario.builtIn()) if (codes.contains(Scenario.parse(t).code)) game(t, steps, args.length > 2 ? args[2].split(",") : new String[0]);
    System.out.println(fails == 0 ? "HiddenServiceCheck ALL OK (" + oks + ")" : "HiddenServiceCheck FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }
  static void game(String t, int steps, String[] more) throws Exception {
    Scenario sc = Scenario.parse(t); Set<String> o = new TreeSet<>(Arrays.asList(more)); o.remove("");
    Game probe = HiddenHands.probeOf(sc, o); Map<Side, Set<String>> cards = new EnumMap<>(Side.class);
    for (Side s : Side.values()) { cards.put(s, new LinkedHashSet<>()); for (String x : HiddenHands.seats(probe)) if (HiddenHands.sideOf(x) == s) cards.get(s).add(x); }
    Client A = new Client(Side.TOP, cards.get(Side.TOP), cards.get(Side.TOP)), B = new Client(Side.BOTTOM, cards.get(Side.BOTTOM), cards.get(Side.BOTTOM)); A.other = B; B.other = A;
    Random r = new Random(sc.code.hashCode());
    A.game = new Game(Scenario.parse(t), new Random(1)); B.game = new Game(Scenario.parse(t), new Random(2));
    String gid = DiceService.newGame("hidden hands check"); o.add("DICE:" + gid); o.add(HiddenHands.OPTION);
    String tac = HiddenPlay.register(gid, sc, o, "hidden hands check"), tid = tac == null ? null : tac.substring(HiddenHands.TAC_OPTION.length() + 1); if (tac != null) o.add(tac);
    Map<String, Hands.SeatKey> keys = A.hidden.claimNew(gid, tid, A.asks);
    edt(() -> { A.hidden.starting(gid, tid, A.cards, A.asks, keys); A.start(Game.startAction(o)); }); settle(A);
    int n = 0, refused = 0; long t0 = System.currentTimeMillis();
    for (; n < steps && A.game.phase() != Game.Phase.OVER; n++) {
      Decision d = A.game.decision(); if (d == null || d.side == null) break;
      Client me = d.side == Side.TOP ? A : B; Action[] a = new Action[1];
      for (int i = 0; i < 400; i++) { boolean[] ok = { true }; edt(() -> { me.refresh(); for (Card c : me.game.hand(me.side)) if (c.isHidden()) ok[0] = false; for (Tactician c : me.game.tacticianHand(me.side)) if (c.isHidden()) ok[0] = false; }); if (ok[0]) break; Thread.sleep(10); }
      edt(() -> { for (Card c : me.game.hand(me.side)) check(!c.isHidden(), sc.code + ": own hand seen"); for (Card c : me.other.game.hand(me.side)) check(c.isHidden() || known(me.other.game, me.side, c), sc.code + ": the other computer does not see it");
        for (int i = 0; i < 20 && a[0] == null; i++) { Action x = me.game.hiddenOnlyChoice(); if (x == null) x = RandomPlayer.choose(me.game, r); if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) a[0] = x; } });
      if (a[0] == null) break;
      me.refused = null; Decision md = me.game.decision(); if (a[0].type == Action.Type.RESPOND && "FIRST_STRIKE".equals(a[0].arg(0)) && !me.game.hand(me.side).contains(Card.FIRST_STRIKE)) { n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + md); continue; }
      edt(() -> me.act(a[0])); settle(me);
      if (me.refused != null) { n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + md + ": " + me.refused); continue; }
      check(A.game.stateDigest().equals(B.game.stateDigest()), sc.code + " step " + n + ": both computers agree");
    }
    for (int i = 0; i < 40; i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
    check(A.warned.isEmpty() && B.warned.isEmpty(), sc.code + ": no warning in an honest game " + A.warned + B.warned);
    boolean gap = false; for (ccue.engine.Msg m : A.game.logMsgs()) if ("log.handsUnused".equals(m.key)) gap = true;
    check(!gap, sc.code + ": no draw asked for and not used in an honest game");
    System.out.println(sc.code + " " + String.join(",", more) + ": " + n + " steps, " + A.game.hiddenLastDeal('H') + " deals, " + refused + " refused, " + (System.currentTimeMillis() - t0) / 1000 + " s, " + A.game.phase());
    if (A.game.phase() == Game.Phase.OVER) {
      for (int i = 0; i < 400 && !(A.game.hiddenPublished() && B.game.hiddenPublished()); i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
      check(A.game.hiddenPublished() && B.game.hiddenPublished(), sc.code + ": the finished game shows every card");
      return;
    }
    // the opponent has the service show one of this player's cards: the game goes on, and this player is told
    Hands.Slot s = A.game.hiddenHeld('H', Side.TOP).get(0);
    Hands.SeatKey bk = Hands.seatKey(B.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid);
    HandService.reveal(gid, s.k, Fair.actionHash("PEEK"), "a look", HandService.Caller.seat("BOTTOM", bk));
    for (int j = 0; j < 60 && A.warned.isEmpty(); j++) {
      Decision d = A.game.decision(); Client me = d.side == Side.TOP ? A : B; if (A.game.phase() == Game.Phase.OVER) break;
      edt(() -> { Action x = me.game.hiddenOnlyChoice(); if (x == null) x = RandomPlayer.choose(me.game, r); if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) me.act(x); }); settle(me);
      for (int i = 0; i < 4; i++) { Thread.sleep(25); edt(A::refresh); }
    }
    check(A.warned.size() == 1 && B.warned.isEmpty(), sc.code + ": the player is warned of the card shown " + A.warned);
  }
  static boolean known(Game g, Side s, Card c) { return g.hand(s).contains(c) && !c.isHidden() && g.hiddenShown().values().stream().anyMatch(x -> x[0].equals(c.name())); }
}
