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
 * on its local dev server, with a high ROLL_LIMITER and --var REQUIRE_SIGNIN:Waterloo200, as nobody signs in here): seats claimed before the start, the opening, draws, reveals and
 * reshuffles through the service, a finished game published, and the watch's warning when the opponent has a card shown
 * that no rule called for. No Vassal and no art needed.
 *   java -Dccue.diceUrl=http://127.0.0.1:8787 -Dccue.diceKey=KEY -cp "build/mod:out:$V/*" ccnue.vassal.HiddenServiceCheck [steps] [scenario codes, comma] [options, comma]
 */
public final class HiddenServiceCheck {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }

  /** One player's computer. */
  static final class Client implements HiddenPlay.Host {
    final Side side; final Set<String> cards, asks; final Identity id; final HiddenPlay hidden; final HeuristicBot bot = new HeuristicBot(); volatile Game game; Client other;
    volatile boolean busy, waiting; volatile String trouble; final List<String> warned = new ArrayList<>();
    Client(Side s, Set<String> cards, Set<String> asks) throws Exception { this(s, cards, asks, Identity.fresh()); }
    Client(Side s, Set<String> cards, Set<String> asks, Identity id) { side = s; this.cards = cards; this.asks = asks; this.id = id; hidden = new HiddenPlay(this); }
    /** The game saved and opened again on a computer that knows only the player's identity and the file. */
    Client reopened(Scenario sc, String t) {
      Client c = new Client(side, cards, asks, id); List<String> h = new ArrayList<>(game.encodedHistory());
      c.game = Game.replayHidden(Scenario.parse(t), h, c.hidden::opener, side, false); saved.add(new Object[] { side, String.join("\n", h), hiddenNow(game, side) }); return c;
    }
    /** The player has left the seat (Choose side). */ volatile boolean gone;
    @Override public boolean holds(String seat) { return !gone && cards.contains(seat); }
    @Override public boolean asksAs(String seat) { return !gone && asks.contains(seat); }
    @Override public Game game() { return game; }
    @Override public List<Identity> identities() { return Collections.singletonList(id); }
    @Override public void busy(boolean on) { busy = on; }
    @Override public void flash(String s) { }
    @Override public void waiting(String kind) { }
    @Override public void warn(String s) { warned.add(s); }
    @Override public void refresh() { if (gone) return; if (game.hiddenHands()) hidden.attach(game, cards, asks); }
    /** As CCNUEModule.startWith. */
    void start(Action a) {
      waiting = true;
      try { game.applyRecorded(a); } catch (HiddenHands.Need n) { hidden.resolve(game, a, n, () -> start(a), e -> { trouble = "start: " + e; waiting = false; }); return; }
      sent(a);
    }
    /** As CCNUEModule.actLocal. */
    @Override public void act(Action a) { long t0 = System.nanoTime(); try { act0(a); } finally { slowest = Math.max(slowest, (System.nanoTime() - t0) / 1000000); } }
    void act0(Action a) {
      waiting = true;
      try {
        hidden.attach(game, cards, asks); HiddenHands.prepare(game, a);
        Game c = game.stepCopy(); STEP[c == null ? 1 : 0]++; if (c == null && Boolean.getBoolean("trace")) System.out.println("NO COPY at " + game.historySize() + " " + game.phase() + " for " + a.core()); if (c != null && !text(c).equals(text(game))) { STEP[2]++; System.out.println("COPY DIFFERS at " + game.historySize() + " " + firstDiff(text(c), text(game))); }
        if (c != null) { Action t = Action.decode(a.encode()); try { c.applyRecorded(t); } catch (HiddenHands.Need n) { if (a.seed() == null && t.seed() != null) a.withSeed('L', t.seed(), null); throw n; /* the dice this need was found with stay */ } catch (RuntimeException e) { } }
        game.apply(a);
      } catch (HiddenHands.Need n) { if (Boolean.getBoolean("trace")) System.out.println("  need " + a.type + " " + n.getMessage() + " parts " + a.hiddenDeals().size() + "/" + a.hiddenReveals().size() + "/" + a.hiddenHandOvers((char) 72).size() + " T " + a.hiddenDeals((char) 84).size()); hidden.resolve(game, a, n, () -> act(a), e -> { trouble = a.type + ": " + e; waiting = false; }); return; }
      catch (RuntimeException e) { waiting = false; refused = String.valueOf(e.getMessage()); return; }
      sent(a);
    }
    static String text(Game g) { try { java.lang.reflect.Method m = Game.class.getDeclaredMethod("stateText"); m.setAccessible(true); return ((String) m.invoke(g)).replaceFirst("\\|\\d+\n", "\n"); /* a copy has no history, so it counts the deck as before the start */ } catch (Exception e) { return e.toString(); } }
    static String firstDiff(String x, String y) { int i = 0; while (i < Math.min(x.length(), y.length()) && x.charAt(i) == y.charAt(i)) i++; int b = Math.max(0, i - 60); return x.substring(b, Math.min(x.length(), i + 80)) + " <> " + y.substring(b, Math.min(y.length(), i + 80)); }
    /** Steps tried on a copy, steps where none could be made, copies that differed from the game; the slowest step. */
    static final int[] STEP = new int[3]; static long slowest;
    volatile String refused;
    void sent(Action a) { other.game.applyRecorded(Action.decode(a.encode())); refresh(); other.refresh(); waiting = false; }
  }
  /** Every save made: whose, its text, and the cards then unseen by that player (pile+k). */
  static final List<Object[]> saved = new ArrayList<>();
  static Set<String> hiddenNow(Game g, Side me) { Set<String> l = new TreeSet<>(); for (char p : new char[] { 'H', 'T' }) for (String x : g.hiddenSeats()) for (Hands.Slot s : g.hiddenHeld(p, x)) l.add(p + ":" + s.k); return l; }
  /** Bernabotte plays (-Dplayer=bot; else random legal choices): from the player's own copy, with only the cards it holds. */
  static final boolean BOT = "bot".equals(System.getProperty("player"));
  static Action pick(Client me, Random r) { return BOT ? SeatBots.withSeat(me.game.decision(), me.bot.choose(me.game, r)) : RandomPlayer.choose(me.game, r); }
  static final int REOPEN = Integer.getInteger("reopen", 0);   // both players save, quit and open the game again every so many steps
  /** The Command-card deals the game used, or the cards it gave back, as the module tells the service. */
  @SuppressWarnings("unchecked") static String numbers(Game g, String field) throws Exception {
    java.lang.reflect.Field h = Game.class.getDeclaredField("hh"); h.setAccessible(true); java.lang.reflect.Method m = HiddenHands.class.getDeclaredMethod("pile", char.class); m.setAccessible(true);
    Object p = m.invoke(h.get(g), (char) 72); java.lang.reflect.Field f = p.getClass().getSuperclass().getDeclaredField(field); f.setAccessible(true); return Hands.numberText((Collection<Integer>) f.get(p));
  }
  static int rollsOf(Game g) throws Exception {
    java.lang.reflect.Field h = Game.class.getDeclaredField("hh"); h.setAccessible(true); java.lang.reflect.Field f = HiddenHands.class.getDeclaredField("rolls"); f.setAccessible(true); return f.getInt(h.get(g));
  }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  static void settle(Client c) throws Exception { for (int i = 0; i < 6000 && (c.waiting || c.busy); i++) Thread.sleep(5); if (c.trouble != null) throw new IllegalStateException(c.trouble); if (c.waiting) throw new IllegalStateException("still waiting"); }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCNue"; HiddenPlay.WATCH_MS = 0; if (!Boolean.getBoolean("dealsOnly")) ccue.vassal.HandWatch.QUIET_MS = 0;
    int steps = args.length > 0 ? Integer.parseInt(args[0]) : 200; Set<String> codes = new HashSet<>(Arrays.asList((args.length > 1 ? args[1] : "BH01").split(",")));
    for (String t0 : Scenario.builtIn()) { String t = System.getProperty("exclude") == null ? t0 : t0.replaceAll("(?m)^firstcard:.*$", "firstcard: exclude=" + System.getProperty("exclude")); if (codes.contains(Scenario.parse(t).code)) game(t, steps, args.length > 2 ? args[2].split(",") : new String[0]); }
    System.out.println("tried on a copy " + Client.STEP[0] + " times, no copy " + Client.STEP[1] + ", copies that differ " + Client.STEP[2] + ", slowest step " + Client.slowest + " ms"); if (Client.STEP[2] > 0) fails++;
    System.out.println(fails == 0 ? "HiddenServiceCheck ALL OK (" + oks + ")" : "HiddenServiceCheck FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }
  static Client A, B;
  static void game(String t, int steps, String[] more) throws Exception {
    Scenario sc = Scenario.parse(t); Set<String> o = new TreeSet<>(Arrays.asList(more)); o.remove("");
    Game probe = HiddenHands.probeOf(sc, o); Map<Side, Set<String>> cards = new EnumMap<>(Side.class);
    for (Side s : Side.values()) { cards.put(s, new LinkedHashSet<>()); for (String x : HiddenHands.seats(probe)) if (HiddenHands.sideOf(x) == s) cards.get(s).add(x); }
    A = new Client(Side.TOP, cards.get(Side.TOP), cards.get(Side.TOP)); B = new Client(Side.BOTTOM, cards.get(Side.BOTTOM), cards.get(Side.BOTTOM)); A.other = B; B.other = A;
    Random r = new Random(sc.code.hashCode());
    A.game = new Game(Scenario.parse(t), new Random(1)); B.game = new Game(Scenario.parse(t), new Random(2));
    String gid = DiceService.newGame("hidden hands check"); o.add("DICE:" + gid); o.add(HiddenHands.OPTION);
    String tac = HiddenPlay.register(gid, sc, o, "hidden hands check"), tid = tac == null ? null : tac.substring(HiddenHands.TAC_OPTION.length() + 1); if (tac != null) o.add(tac); if (HiddenPlay.tied(gid)) o.add(HiddenHands.ROLLS);   // each card tied to the dice (service 0.6.72)
    int high = 1;   // (the start may use roll 1)
    Map<String, Hands.SeatKey> keys = A.hidden.claimNew(gid, tid, A.asks);
    edt(() -> { A.hidden.starting(gid, tid, A.cards, A.asks, keys); A.start(Game.startAction(o)); }); settle(A);
    int n = 0, refused = 0, at = 0, reopens = 0; saved.clear(); long t0 = System.currentTimeMillis();
    for (; n < steps && A.game.phase() != Game.Phase.OVER; n++) {
      if (REOPEN > 0 && n > 0 && n % REOPEN == 0 && n != at) {   // both save, quit and open the file again
        at = n; String was = A.game.stateDigest(); Client a2 = A.reopened(sc, t), b2 = B.reopened(sc, t); a2.other = b2; b2.other = a2; A = a2; B = b2;
        check(A.game.stateDigest().equals(was) && B.game.stateDigest().equals(was), sc.code + " step " + n + ": the reopened game is the game saved");
        edt(() -> { A.refresh(); B.refresh(); }); reopens++;
      }
      Decision d = A.game.decision(); if (d == null || d.side == null) break;
      Client me = d.side == Side.TOP ? A : B; Action[] a = new Action[1];
      for (int i = 0; i < 400; i++) { boolean[] ok = { true }; edt(() -> { me.refresh(); for (Card c : me.game.hand(me.side)) if (c.isHidden()) ok[0] = false; for (Tactician c : me.game.tacticianHand(me.side)) if (c.isHidden()) ok[0] = false; }); if (ok[0]) break; Thread.sleep(10); }
      edt(() -> { for (Card c : me.game.hand(me.side)) check(!c.isHidden(), sc.code + ": own hand seen"); for (Card c : me.other.game.hand(me.side)) check(c.isHidden() || known(me.other.game, me.side, c), sc.code + ": the other computer does not see it");
        for (int i = 0; i < 20 && a[0] == null; i++) { Action x = me.game.hiddenOnlyChoice(); if (x == null) x = i < 3 ? pick(me, r) : RandomPlayer.choose(me.game, r); if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) a[0] = x; } });
      if (a[0] == null) break;
      me.refused = null; Decision md = me.game.decision(); if (a[0].type == Action.Type.RESPOND && "FIRST_STRIKE".equals(a[0].arg(0)) && !me.game.hand(me.side).contains(Card.FIRST_STRIKE)) { n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + md); continue; }
      if (n % 3 == 0) { edt(() -> HiddenHands.prepare(me.game, a[0])); DiceService.Roll roll = DiceService.roll(gid, ++high, Fair.actionHash(a[0].core())); a[0].withSeed('S', roll.seed, roll.n + ":" + roll.sig); }   // the service's dice, as the module asks for them
      edt(() -> me.act(a[0])); settle(me);
      if (me.refused != null) { if (Boolean.getBoolean("show")) System.out.println("REFUSED " + a[0].core() + " at " + md + ": " + me.refused); n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + md + ": " + me.refused); continue; }
      check(A.game.stateDigest().equals(B.game.stateDigest()), sc.code + " step " + n + ": both computers agree");
    }
    for (int i = 0; i < 40; i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
    check(A.warned.isEmpty() && B.warned.isEmpty(), sc.code + ": no warning in an honest game " + A.warned + B.warned);
    boolean gap = false; for (ccue.engine.Msg m : A.game.logMsgs()) if ("log.handsUnused".equals(m.key)) gap = true;
    check(!gap, sc.code + ": no draw asked for and not used in an honest game");
    System.out.println(sc.code + " " + String.join(",", more) + ": " + n + " steps, " + A.game.hiddenLastDeal('H') + " deals, " + refused + " refused, " + reopens + " times saved and reopened, " + (System.currentTimeMillis() - t0) / 1000 + " s, " + A.game.phase());
    if (A.game.phase() == Game.Phase.OVER) {
      for (int i = 0; i < 400 && !(A.game.hiddenPublished() && B.game.hiddenPublished()); i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
      check(A.game.hiddenPublished() && B.game.hiddenPublished(), sc.code + ": the finished game shows every card");
      // no save held a card its player could not see: each such card's salt (16 random bytes, now published) is not in it
      Map<String, String[]> all = new HashMap<>(); int looked = 0;
      for (Hands.Card c : HandService.published(gid)) all.put("H:" + c.k, new String[] { c.card, c.salt });
      if (tid != null) for (Hands.Card c : HandService.published(tid)) all.put("T:" + c.k, new String[] { c.card, c.salt });
      for (Object[] f : saved) for (String k : (Set<String>) f[2]) { String[] c = all.get(k); check(c != null, sc.code + ": card " + k + " published"); if (c != null) { looked++; check(!((String) f[1]).contains(c[1]), sc.code + ": a save holds no unseen card (" + k + ")"); } }
      if (!saved.isEmpty()) System.out.println("  " + looked + " unseen cards looked for in " + saved.size() + " saves");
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
    // a player asks for their next card early (a changed module could): the real draw then leaves a gap, and both are told
    int had = A.warned.size();
    Decision d0 = A.game.decision(); boolean top = d0.side == Side.TOP; Client asker = top ? A : B;
    HandService.deal(gid, Fair.actionHash("another place"), Fair.actionHash("EARLY"), top ? "TOP" : "BOTTOM", 1, numbers(A.game, "used"), numbers(A.game, "back"), rollsOf(A.game), -1, HandService.Caller.seat(top ? "TOP" : "BOTTOM", Hands.seatKey(asker.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid)));
    for (int j = 0; j < 400 && (A.warned.size() == had || B.warned.isEmpty()); j++) {
      Decision d = A.game.decision(); Client me = d.side == Side.TOP ? A : B; if (A.game.phase() == Game.Phase.OVER) break;
      edt(() -> { Action x = me.game.hiddenOnlyChoice(); if (x == null) x = RandomPlayer.choose(me.game, r); if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) me.act(x); }); settle(me);
      edt(A::refresh); edt(B::refresh); edt(() -> { });
    }
    check(A.warned.size() == had + 1 && B.warned.size() == 1, sc.code + ": both players are told of a card asked for early " + A.warned + B.warned);
    left(sc, t, gid);
  }
  /** Seats left by their players' own choice: the next player gets the cards, and learns that the other side has seen them. */
  static void left(Scenario sc, String t, String gid) throws Exception {
    if (!HiddenPlay.tied(gid) || A.game.phase() == Game.Phase.OVER) return;
    final Client c = new Client(Side.TOP, A.cards, A.asks); c.other = B; c.game = at(t, c);
    for (int i = 0; i < 30; i++) { edt(c::refresh); Thread.sleep(20); }
    edt(() -> check(c.game.hand(Side.TOP).stream().noneMatch(x -> !x.isHidden() && !B.game.hand(Side.TOP).contains(x)), sc.code + ": a seat whose player is there can't be taken"));
    leave(A); leave(B);   // both leave, and TOP's old player takes the other side
    final Client d = new Client(Side.TOP, A.cards, A.asks), a2 = new Client(Side.BOTTOM, B.cards, B.asks, A.id); d.other = a2; a2.other = d; d.game = at(t, d); a2.game = at(t, a2);
    for (int i = 0; i < 70; i++) { edt(a2::refresh); if (i > 30) edt(d::refresh); Thread.sleep(20); }
    edt(() -> { for (Card x : d.game.hand(Side.TOP)) check(!x.isHidden(), sc.code + ": the next player has the seat's cards"); for (Tactician x : d.game.tacticianHand(Side.TOP)) check(!x.isHidden(), sc.code + ": and its Tactician cards"); for (Card x : a2.game.hand(Side.BOTTOM)) check(!x.isHidden(), sc.code + ": and so has the other seat's"); });
    check(d.warned.size() == 1 && a2.warned.isEmpty(), sc.code + ": and is told, once, that the other side held it before " + d.warned + a2.warned);
  }
  /** The game as it stands, opened on that player's computer. */
  static Game at(String t, Client c) { return Game.replayHidden(Scenario.parse(t), new ArrayList<>(A.game.encodedHistory()), c.hidden::opener, c.side, false); }
  static void leave(Client c) throws Exception { edt(() -> { Runnable l = c.hidden.leaving(); c.gone = true; l.run(); }); Thread.sleep(600); }
  static boolean known(Game g, Side s, Card c) { return g.hand(s).contains(c) && !c.isHidden() && g.hiddenShown().values().stream().anyMatch(x -> x[0].equals(c.name())); }
}
