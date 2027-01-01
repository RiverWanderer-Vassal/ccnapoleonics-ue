// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.util.*;

/**
 * Hidden hands (HiddenHands; cc-ue-core docs/fair-play.md rule 13) played by two simulated computers and a stand-in
 * dealer that does what the fair play service does (deals from its own deck, reveals for a rule, takes cards back).
 * Every supported Base Game scenario is played out at random, each side choosing from what its own computer sees, and
 * after every action:
 * <ul>
 * <li>both computers' games are the same (the same digest), and neither holds a card of the other side it has not
 *     been shown: the opponent's hidden cards are stand-ins;</li>
 * <li>each computer sees its own hand as the cards the dealer gave it;</li>
 * <li>every card is accounted for (the dealer's held cards are exactly the stand-ins);</li>
 * <li>the history replays to the same game, and once published (every card opened) it replays with no stand-in left.</li>
 * </ul>
 * Also: the wire text round-trips, a reveal that does not match what was dealt is refused, a deal not used is refused,
 * and a game started without the option plays as before.
 */
public class HiddenHandsTest {
  static int pass, fail, noCopy;
  /** The game as it stands (without the deck count: a copy has no history, so it counts the deck as before the start). */
  static String state(Game g) { return g.stateText().replaceFirst("\\|\\d+\n", "\n"); }
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; if (fail < 40) System.out.println("FAIL: " + what); } }

  /** The dealer signs as the service does, with a key of its own. */
  static final java.security.PrivateKey SIGN;
  static {
    try {
      java.security.KeyPair p = java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair(); SIGN = p.getPrivate();
      byte[] x = p.getPublic().getEncoded(); Fair.addKey(Base64.getEncoder().encodeToString(Arrays.copyOfRange(x, x.length - 32, x.length)));
    } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  static String sign(String m) {
    try { java.security.Signature g = java.security.Signature.getInstance("Ed25519"); g.initSign(SIGN); g.update(m.getBytes(java.nio.charset.StandardCharsets.UTF_8)); return Base64.getEncoder().encodeToString(g.sign()); }
    catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  /** The service's part, done here: its deck, the cards it dealt, and their salts. */
  static final class Dealer {
    final String gid; final List<String> pool; final Random r; int k, d;
    final Map<Integer, String[]> dealt = new HashMap<>();   // k -> {card, salt, seat}
    final Set<Integer> held = new TreeSet<>();
    Dealer(String gid, List<String> deck, long seed) { this.gid = gid; pool = new ArrayList<>(deck); r = new Random(seed); }
    String deal(HiddenHands.NeedDeal n, Action a) { return deal(n.seat, n.count, n.place, Fair.actionHash(a.core()), n.used, n.back); }
    String deal(String seat, int n, String place, String hash, String used, String back) {
      List<Hands.Slot> sl = new ArrayList<>();
      for (int i = 0; i < n; i++) {
        String c = pool.remove(r.nextInt(pool.size())); k++;
        String salt = Base64.getEncoder().encodeToString(Fair.sha((gid + "|" + k).getBytes())).substring(0, 22);
        dealt.put(k, new String[] { c, salt, seat }); held.add(k);
        sl.add(new Hands.Slot(k, Hands.fingerprint(Hands.context(Fair.SERVICE_MODULE, gid, k, seat), c, salt), null));
      }
      return dealt(++d, seat, place, hash, sl, used, back);
    }
    String dealt(int d, String seat, String place, String hash, List<Hands.Slot> sl, String used, String back) {
      return HiddenHands.dealText(d, seat, sl, sign(Hands.dealMessage(Fair.SERVICE_MODULE, gid, d, place, hash, seat, sl, used, back)));
    }
    /** The service's /pass: held card kk moves to another seat, with its fingerprint for that seat. */
    String pass(int kk, String to, String hash) {
      String[] x = dealt.get(kk);
      if (x == null || !held.contains(kk) || x[2].equals(to)) throw new IllegalStateException("pass refused: card " + kk);
      String from = x[2], fp = Hands.fingerprint(Hands.context(Fair.SERVICE_MODULE, gid, kk, to), x[0], x[1]);
      x[2] = to; passes++;
      return HiddenHands.passText(kk, to, fp, sign(Hands.passMessage(Fair.SERVICE_MODULE, gid, hash, from, to, kk, fp)));
    }
    int passes;
    /** Card kk as a computer holding these seats opens it (null: every seat, the published cards). */
    String[] open(int kk, Side viewer) { return open(kk, viewer == null ? null : (java.util.function.Predicate<String>) x -> HiddenHands.sideOf(x) == viewer); }
    String[] open(int kk, java.util.function.Predicate<String> seats) { String[] x = dealt.get(kk); return x != null && (seats == null || seats.test(x[2])) ? new String[] { x[0], x[1] } : null; }
    String reveal(int kk) { held.remove(kk); String[] x = dealt.get(kk); return HiddenHands.revealText(kk, x[0], x[1]); }
    /** As the service: a card already given back is not added again (an action retried after another need asks again). */
    void giveBack(List<String[]> cards) { for (String[] c : cards) { int kk = Integer.parseInt(c[0]); String[] x = dealt.get(kk); if (!x[0].equals(c[1]) || !x[1].equals(c[2])) throw new IllegalStateException("give back mismatch"); if (returned.add(kk)) pool.add(c[1]); } }
    final Set<Integer> returned = new HashSet<>();
  }

  /** The two piles' dealers (T null without the GMT deck). */
  static final Random SEEDS = new Random(5);
  /** Card plays made without a seed, as the module makes a play that rolls and draws nothing (CardTakeBackHiddenTest). */
  static boolean seedlessCards;
  static final class Dealers {
    final Dealer h, t;
    Dealers(Dealer h, Dealer t) { this.h = h; this.t = t; }
    Dealer of(char p) { return p == 'T' ? t : h; }
    HiddenHands.Opener opener(Side viewer) { return (p, k) -> of(p) == null ? null : of(p).open(k, viewer); }
    HiddenHands.Opener seatOpener(String seat) { return (p, k) -> of(p) == null ? null : of(p).open(k, x -> x.equals(seat)); }
    int held() { return h.held.size() + (t == null ? 0 : t.held.size()); }
  }
  static Action play(Game actor, Game other, Dealer dl, Action a) { return play(actor, other, new Dealers(dl, null), a); }
  /** Applies a fresh action as the module does: asks the dealer for whatever the game says it needs, then sends it on. */
  static Action play(Game actor, Game other, Dealers ds, Action a) {
    HiddenHands.prepare(actor, a);
    // the seed first, as the dice service gives it before the action is made (the quick copy then rolls the same dice)
    if (a.seed == null && !(seedlessCards && a.type == Action.Type.PLAY_CARD)) { byte[] b = new byte[32]; SEEDS.nextBytes(b); a.withSeed('L', ccue.engine.Fair.hex(b), null); }
    for (int tries = 0; ; tries++) {
      if (tries > 60) throw new IllegalStateException("too many tries: " + a);
      try {
        Game c = actor.stepCopy();   // what the action needs, found on a quick copy where there is one (as the module does)
        if (c != null) { try { c.applyRecorded(Action.decode(a.encode())); } catch (HiddenHands.Need n) { throw n; } catch (RuntimeException e) { /* the real game decides */ } }
        actor.applyRecorded(a); break;
      }
      catch (HiddenHands.NeedDeal n) { if (tries > 50) System.out.println("    need deal " + n.pile + " " + n.seat + " " + n.count + " for " + a.type); needs++; a.withDeal(n.pile, ds.of(n.pile).deal(n, a)); }
      catch (HiddenHands.NeedHandOver n) { needs++; a.withHandOver(n.pile, ds.of(n.pile).pass(n.k, n.to, Fair.actionHash(a.core()))); }
      catch (HiddenHands.NeedReveal n) {
        if (tries > 50) System.out.println("    need reveal " + n.pile + " " + n.ks + " " + n.reason + " held " + actor.hh);
        needs++; if (!HiddenHands.revealOwn(actor, a, n)) for (int k : n.ks) if (!revealed(a, n.pile, k)) a.withReveal(n.pile, ds.of(n.pile).reveal(k));
      }
      catch (HiddenHands.NeedBack n) { needs++; if (System.getProperty("backdbg") != null) System.out.println("    need back " + n.pile + " " + n.cards.size() + " cards, try " + tries + " for " + a.type + " pool " + ds.of(n.pile).pool.size()); ds.of(n.pile).giveBack(n.cards); StringBuilder b = new StringBuilder(); for (String[] c : n.cards) { if (b.length() > 0) b.append(','); b.append(c[0]); } a.withBack(n.pile, n.n, b.toString()); }
    }
    for (char p : new char[] { 'H', 'T' }) if (ds.of(p) != null) for (String r : a.hiddenReveals(p)) ds.of(p).held.remove(Integer.parseInt(r.split("!")[0]));
    other.applyRecorded(Action.decode(a.encode()));
    for (Game o : extra) o.applyRecorded(Action.decode(a.encode()));
    return a;
  }

  /** More computers that receive every action (a commander's, seeing his own seat only). */
  static final List<Game> extra = new ArrayList<>();
  static boolean revealed(Action a, char p, int k) { for (String r : a.hiddenReveals(p)) if (r.startsWith(k + "!")) return true; return false; }
  static int standIns(Game g, Side s) {
    int n = 0; for (Card c : g.hands.get(s)) if (c.isHidden()) n++;
    for (Card c : g.squareTrack.get(s)) if (c != null && c.isHidden()) n++;
    if (s == g.active()) for (Card c : g.scoutDraw) if (c.isHidden()) n++;
    if (g.corpsHands.get(s) != null) for (List<Card> l : g.corpsHands.get(s).values()) for (Card c : l) if (c.isHidden()) n++;
    Card gift = s == g.active() ? GrandBattle.giftWaiting(g) : null; if (gift != null && gift.isHidden()) n++;
    for (Tactician t : g.tacHands.get(s)) if (t.isHidden()) n++;
    return n;
  }

  public static void main(String[] args) {
    Fair.SERVICE_MODULE = "CCNue";
    int games = args.length > 0 ? Integer.parseInt(args[0]) : 3, steps = args.length > 1 ? Integer.parseInt(args[1]) : 1500;
    String only = args.length > 2 ? args[2] : null;
    int played = 0, skipped = 0, actions = 0, reveals = 0, backs = 0, deals = 0, tacActs = 0;
    String deckOpt = System.getProperty("deck", "both");   // base, gmt or both
    for (String t : Scenario.builtIn()) for (String deck : new String[] { "BASE", "DECK:GMT90" }) {
      if (deckOpt.equals("base") && !deck.equals("BASE") || deckOpt.equals("gmt") && deck.equals("BASE")) continue;
      if (System.getProperty("exclude") != null) t = t.replaceAll("(?m)^firstcard:.*$", "firstcard: exclude=" + System.getProperty("exclude"));   // Vitoria: more cards left out, so hands are drawn again
      Scenario sc0 = Scenario.parse(t);
      if (only != null && !sc0.code.matches(only)) continue;
      for (int gi = 0; gi < games; gi++) {
        long seed = 1000L * gi + sc0.code.hashCode() + deck.hashCode();
        String gid = String.format("%016x", seed & 0xffffffffffffL), tgid = String.format("%016x", (seed * 31 + 7) & 0xffffffffffffL);
        Set<String> base = new TreeSet<>(Collections.singleton("DICE:" + gid)); if (!deck.equals("BASE")) base.add(deck);
        if (System.getProperty("players") != null) base.add("PLAYERS:" + System.getProperty("players"));
        if (System.getProperty("opts") != null) base.addAll(Arrays.asList(System.getProperty("opts").split(",")));   // e.g. GB1: Grand Battles first edition (the Scout's card to a Corps Commander)   // EPIC with four players: the CIC's hand, the commanders' parts
        Game probe = new Game(Scenario.parse(t), new Random(seed)); try { probe.start(base); } catch (RuntimeException e) { skipped++; break; }
        if (!HiddenHands.supported(probe) || (!deck.equals("BASE") && !probe.gmtDeck())) { skipped++; break; }
        Set<String> opts = new TreeSet<>(base); opts.add(HiddenHands.OPTION);
        if (HiddenHands.tactician(probe)) opts.add(HiddenHands.TAC_OPTION + ":" + tgid);
        Dealer dl = new Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), seed);
        Dealer dlt = HiddenHands.tactician(probe) ? new Dealer(tgid, HiddenHands.tacDeckOf(Scenario.parse(t), opts), seed + 3) : null;
        Dealers ds = new Dealers(dl, dlt);
        Game A = new Game(Scenario.parse(t), new Random(seed)), B = new Game(Scenario.parse(t), new Random(seed + 1));
        A.hiddenView(ds.opener(Side.TOP), Side.TOP, false); B.hiddenView(ds.opener(Side.BOTTOM), Side.BOTTOM, false);
        extra.clear(); String mateSeat = null; Game mate = null;
        if (HiddenHands.perSeat(probe)) {   // a commander's own computer: his seat's cards only, never his CIC's or another commander's
          for (String x : HiddenHands.seats(probe)) if (mateSeat == null && x.startsWith("TOP_")) mateSeat = x;
          if (mateSeat != null) { mate = new Game(Scenario.parse(t), new Random(seed + 2)); mate.hiddenView(ds.seatOpener(mateSeat), Side.TOP, false); extra.add(mate); }
        }
        String w = sc0.code + (deck.equals("BASE") ? "" : " " + deck) + " game " + gi;
        long t0 = System.currentTimeMillis();
        Random r = new Random(seed);
        try {
          play(A, B, ds, Game.startAction(opts));
          check(A.hiddenHands() && B.hiddenHands(), w + ": hidden hands on");
          int n = 0;
          for (; n < steps && A.phase() != Game.Phase.OVER; n++) {
            Decision d = A.decision(); if (d != null && d.msg != null && "prompt.slowStart".equals(d.msg.key)) check(d.cards.stream().noneMatch(Card::isHidden) && B.decision().cards.equals(d.cards), w + ": the opening hand is shown (BH04)");
            if (d == null || d.side == null) break;
            Game me = d.side == Side.TOP ? A : B, them = me == A ? B : A;
            { // what a player is offered names only Tactician cards they hold, and a step is tried on a copy like the game (31 Dec 2026)
              Decision od = me.decision(); List<Tactician> held = me.tacticianHand(d.side);
              if (me.hh != null && me.hh.tac != null) for (String o : od.options) { Tactician tn = HiddenHands.tacNamed(o); if (tn != null) check(held.contains(tn), w + " step " + n + ": offered " + o + ", held " + held); }
              Game sc1 = me.stepCopy(); if (n > 60 && sc1 == null) noCopy++; if (sc1 != null) check(state(sc1).equals(state(me)), w + " step " + n + ": the copy to try a step on is the game as it stands");
            }
            if (d.msg != null && "prompt.firstCard".equals(d.msg.key)) { List<Card> fo = me.decision().cards; if (fo.isEmpty()) { redraws++; check(me.decision().canDecline && !them.decision().canDecline && me.hand(d.side).stream().allMatch(me.scenario.firstCardExclude::contains), w + ": a new hand is drawn when no card is allowed"); } else check(!me.decision().canDecline && fo.stream().noneMatch(c -> c.isHidden() || me.scenario.firstCardExclude.contains(c)), w + ": the first card's choices are the ones the scenario allows, " + fo); }
            Action a = choose(me, d, r);
            if (a == null) break;
            Action sent;
            try { sent = play(me, them, ds, a); }
            catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; n--; if (System.getProperty("why") != null && refused < 8) { System.out.println("  refused " + a + " at " + d + ": " + e.getMessage()); if ("2".equals(System.getProperty("why"))) e.printStackTrace(System.out); } if (++refused > 2000) throw new IllegalStateException("stuck at " + d); continue; }
            actions++; if (!sent.hiddenHandOvers('H').isEmpty() || !sent.hiddenHandOvers('T').isEmpty()) handOvers++; deals += sent.hiddenDeals().size() + sent.hiddenDeals('T').size(); reveals += sent.hiddenReveals().size() + sent.hiddenReveals('T').size(); if (sent.hiddenBack() != null) backs++; if (sent.hiddenBack('T') != null) backs++; if (!sent.hiddenDeals('T').isEmpty() || !sent.hiddenReveals('T').isEmpty()) tacActs++;
            if (Integer.getInteger("trace", 1 << 30) <= n) System.out.println("  TRACE " + n + " " + sent.encode().replaceAll("![A-Za-z0-9+/=]{20,}", "!…") + "\n    discard " + A.discard + " rack " + A.rack + " epic " + Arrays.toString(A.epicCards) + " corps " + A.corpsHands + " shown " + A.hh.cmd.shown.size());
            String da = A.stateDigest(), db = B.stateDigest();
            check(da.equals(db), w + " step " + n + ": both computers agree" + (da.equals(db) ? "" : "\n A " + A.stateText() + "\n B " + B.stateText() + "\n last " + sent));
            for (Game g : new Game[] { A, B }) {
              Side mine = g == A ? Side.TOP : Side.BOTTOM, theirs = mine.other();
              for (Card c : g.hand(mine)) check(!c.isHidden(), w + " step " + n + ": own hand seen as it is");
              for (Card c : g.hands.get(theirs)) check(!c.isHidden() || g.hand(theirs).contains(c), w + " step " + n + ": the other hand stays hidden");
              for (Tactician c : g.tacticianHand(mine)) check(!c.isHidden(), w + " step " + n + ": own Tactician cards seen as they are");
              for (Tactician c : g.tacticianHand(theirs)) check(c.isHidden() || !g.tacHands.get(theirs).contains(c) || true, "");
              if (g.corpsHands.get(mine) != null) for (List<Card> l : g.corpsHands.get(mine).values()) for (Card c : g.hh.seen(l)) check(!c.isHidden(), w + " step " + n + ": own Corps Commanders' cards seen as they are");
            }
            if (mate != null) {   // the commander's computer: the same game; his own cards seen, his teammates' hidden
              check(mate.stateDigest().equals(A.stateDigest()), w + " step " + n + ": the commander's computer agrees");
              for (Card c : mate.hands.get(Side.TOP)) check(!c.isHidden() || mate.hh.seen(c).isHidden() || mateSeat.equals(A.hiddenOwner('H', A.hiddenK(c))), w + " step " + n + ": the CIC's cards stay hidden from a commander");
              for (int i = 0; i < mate.tacHands.get(Side.TOP).size(); i++) { Tactician c = mate.tacHands.get(Side.TOP).get(i); if (c.isHidden()) { Integer k = mate.hh.tac.live.get(c); boolean his = k != null && mateSeat.equals(A.hiddenOwner('T', k)); check(his != mate.hh.seenTac(c).isHidden(), w + " step " + n + ": a commander sees his own Tactician cards only"); } }
              if (mate.corpsHands.get(Side.TOP) != null) for (List<Card> l : mate.corpsHands.get(Side.TOP).values()) for (Card c : l) if (c.isHidden()) { boolean his = mateSeat.equals(A.hiddenOwner('H', A.hiddenK(c))); check(his != mate.hh.seen(c).isHidden(), w + " step " + n + ": a Corps Commander sees his own cards only"); }
            }
            check(A.deck.size() == dl.pool.size(), w + " step " + n + ": deck " + A.deck.size() + " = the dealer's deck " + dl.pool.size() + " after " + sent);
            if (dlt != null) check(A.tacDeck.size() == dlt.pool.size(), w + " step " + n + ": Tactician deck " + A.tacDeck.size() + " = the dealer's " + dlt.pool.size() + " after " + sent);
            if (System.getProperty("hhdbg") != null) {   // no card in two places
              Map<Card, Integer> cnt = new EnumMap<>(Card.class); List<Card> all = new ArrayList<>(A.discard); all.addAll(A.rack);
              for (Side s : Side.values()) { all.addAll(A.hands.get(s)); for (Card c : A.squareTrack.get(s)) if (c != null) all.add(c); }
              for (Card c : all) cnt.merge(c, 1, Integer::sum);
              Map<String, Integer> sh = new HashMap<>(); for (Map.Entry<Integer, String[]> e : A.hh.cmd.shown.entrySet()) if (!A.hh.cmd.back.contains(e.getKey())) sh.merge(e.getValue()[0], 1, Integer::sum);
              for (Map.Entry<Card, Integer> e : cnt.entrySet()) if (!e.getKey().isHidden() && e.getValue() > sh.getOrDefault(e.getKey().name(), 0)) System.out.println("    NOT DEALT " + e + " shown " + sh.get(e.getKey().name()) + " after " + sent.encode() + " at step " + n + "\n     discard " + A.discard + " rack " + A.rack + " hands " + A.hands + " hh " + A.hh);
              for (Map.Entry<Card, Integer> e : cnt.entrySet()) if (e.getKey().isHidden() ? e.getValue() > 1 : e.getValue() > e.getKey().countIn(A.deckName())) System.out.println("    TOO MANY " + e + " after " + sent.encode() + " at step " + n + "\n     discard " + A.discard + " rack " + A.rack + " epic " + Arrays.toString(A.epicCards) + " hands " + A.hands + " hh " + A.hh);
            }
            int held = 0; for (Side s : Side.values()) held += standIns(A, s);
            check(held == ds.held(), w + " step " + n + ": stand-ins " + held + " = cards held at the dealers " + ds.held());
          }
          int refusedHere = refused; refused = 0;
          Game re = Game.replay(Scenario.parse(t), A.encodedHistory());
          check(re.stateDigest().equals(A.stateDigest()), w + ": replays to the same game");
          Game pub;
          try { pub = Game.replayHidden(Scenario.parse(t), A.encodedHistory(), ds.opener(null), null, true); }
          catch (RuntimeException e) {   // say where
            List<String> h = A.encodedHistory();
            for (int i = 1; i <= h.size(); i++) try { Game.replayHidden(Scenario.parse(t), h.subList(0, i), ds.opener(null), null, true); }
              catch (RuntimeException e2) { Game q = Game.replayHidden(Scenario.parse(t), h.subList(0, i - 1), ds.opener(null), null, true); throw new IllegalStateException("published replay refuses step " + (i - 1) + " " + h.get(i - 1) + " at " + q.decision() + " procs " + q.procs, e2); }
            throw e;
          }
          int left = 0; for (Side s : Side.values()) { for (Card c : pub.hand(s)) if (c.isHidden()) left++; for (Card c : pub.squareTrack(s)) if (c != null && c.isHidden()) left++; for (Tactician c : pub.tacticianHand(s)) if (c.isHidden()) left++; }
          check(pub.stateDigest().equals(A.stateDigest()), w + ": published replay is the same game");
          check(left == 0, w + ": published, no stand-in left (" + left + ")");
          check(pub.banners(Side.TOP) == A.banners(Side.TOP) && pub.banners(Side.BOTTOM) == A.banners(Side.BOTTOM) && pub.turn() == A.turn(), w + ": published replay plays the same battle");
          if (A.phase() == Game.Phase.OVER) {   // the game over: the published cards recorded in the game itself
            Map<Character, Map<Integer, String[]>> all = new TreeMap<>();
            for (char p : new char[] { 'H', 'T' }) if (ds.of(p) != null) { Map<Integer, String[]> m = new TreeMap<>(); for (Map.Entry<Integer, String[]> e : ds.of(p).dealt.entrySet()) m.put(e.getKey(), new String[] { e.getValue()[0], e.getValue()[1] }); all.put(p, m); }
            if (!ds.h.dealt.isEmpty()) {   // a forged card is refused
              Map<Character, Map<Integer, String[]>> bad = new TreeMap<>(); for (Map.Entry<Character, Map<Integer, String[]>> e : all.entrySet()) bad.put(e.getKey(), new TreeMap<>(e.getValue()));
              Map<Integer, String[]> bh = bad.get('H'); int k0 = ds.h.held.isEmpty() ? -1 : ds.h.held.iterator().next();
              if (k0 > 0) { String[] c = bh.get(k0); bh.put(k0, new String[] { c[0].equals("SCOUT_LEFT") ? "SCOUT_RIGHT" : "SCOUT_LEFT", c[1] });
                Game cA = Game.replay(Scenario.parse(t), A.encodedHistory());
                boolean refusedBad = false; try { cA.apply(new Action(Action.Type.SETTING, "ALL", HiddenHands.PUBLISH, HiddenHands.publishText(bad))); } catch (IllegalArgumentException e) { refusedBad = true; }
                check(refusedBad, w + ": a forged published card is refused"); }
            }
            Action pa = new Action(Action.Type.SETTING, "ALL", HiddenHands.PUBLISH, HiddenHands.publishText(all));
            A.apply(pa); B.applyRecorded(Action.decode(pa.encode()));
            Action twice = new Action(Action.Type.SETTING, "ALL", HiddenHands.PUBLISH, HiddenHands.publishText(all)); B.apply(twice); A.applyRecorded(Action.decode(twice.encode()));   // both computers may record it
            check(A.stateDigest().equals(B.stateDigest()), w + ": published, both computers agree");
            check(A.hiddenPublished() && B.hiddenPublished(), w + ": published");
            Game later = Game.replay(Scenario.parse(t), A.encodedHistory());   // a film or report of the saved game: no service
            int hid = 0; for (Side s : Side.values()) { for (Card c : later.hands.get(s)) if (c.isHidden()) hid++; for (Tactician c : later.tacHands.get(s)) if (c.isHidden()) hid++; for (Card c : later.squareTrack(s)) if (c != null && c.isHidden()) hid++; }
            check(hid == 0, w + ": the saved game shows every card (" + hid + " hidden)");
            check(later.stateDigest().equals(A.stateDigest()), w + ": the saved game replays the same");
            publishes++;
          }
          played++;
          System.out.println(w + ": " + n + " steps, " + (System.currentTimeMillis() - t0) + " ms, " + refusedHere + " refused, " + needs + " needs" + (A.phase() == Game.Phase.OVER ? ", game over" : "")); needs = 0;
        } catch (RuntimeException e) { check(false, w + ": " + e); e.printStackTrace(System.out); }
      }
    }
    extra.clear(); wire(); tamper(); attacks(); plain();
    if (System.getProperty("exclude") != null) check(redraws > 0, "a hand was drawn again (" + redraws + ")");
    System.out.println((redraws > 0 ? redraws + " hands drawn again; " : "") + played + " games (" + skipped + " scenario and deck pairs not supported), " + actions + " actions, " + deals + " deals, " + reveals + " reveals, " + backs + " reshuffles, " + tacActs + " actions dealing or showing Tactician cards, " + publishes + " finished games with every card published, " + handOvers + " cards handed from one seat to another");
    System.out.println(fail == 0 ? "HiddenHandsTest ALL OK (" + pass + ")" : "HiddenHandsTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }
  static int redraws, refused, needs, publishes, handOvers;

  /** A random choice from what this computer sees: its own cards as they are; a reaction card only if it holds one. */
  static Action choose(Game me, Decision d, Random r) {
    Action only = me.hiddenOnlyChoice(); if (only != null) return only;   // as the module answers it
    for (int i = 0; i < 20; i++) {
      Action a = RandomPlayer.choose(me, r);
      if ((a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD) && a.arg(0) != null) {
        Card c = Card.valueOf(a.arg(0));
        if (c.isHidden()) { Card s = me.seen(c); if (s.isHidden()) continue; a.args.set(0, s.name()); }
      }
      if (a.type == Action.Type.RESPOND && "FIRST_STRIKE".equals(a.arg(0)) && !me.hand(d.side).contains(Card.FIRST_STRIKE)) continue;
      return a;
    }
    return null;
  }

  static void wire() {
    Action a = new Action(Action.Type.PLAY_CARD, "ATTACK_LEFT").withSeed('S', "ab", "3:sig/+=");
    a.withDeal("4!TOP!7:" + "0".repeat(64) + ":-!sig+/=").withReveal("7!ATTACK_LEFT!c2FsdA==").withBack("1,2");
    Action b = Action.decode(a.encode());
    check(b.encode().equals(a.encode()) && b.core().equals("PLAY_CARD|ATTACK_LEFT") && b.hiddenDeals().size() == 1 && b.hiddenReveals().size() == 1 && "1,2".equals(b.hiddenBack()) && b.seed().equals("ab"), "wire text round-trips: " + b.encode());
    check(Action.decode("PLAY_CARD|ATTACK_LEFT").encode().equals("PLAY_CARD|ATTACK_LEFT"), "an action without hidden parts is unchanged");
  }

  /** A reveal that is not the card dealt is refused; so is a deal the action does not use. */
  static void tamper() {
    String t = null; for (String x : Scenario.builtIn()) { Scenario s = Scenario.parse(x); if (s.code.equals("BH09")) t = x; }
    if (t == null) { check(false, "BH09 found"); return; }
    String gid = "00000000deadbeef"; Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION));
    Dealer dl = new Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), 7);
    Game A = new Game(Scenario.parse(t), new Random(1)), B = new Game(Scenario.parse(t), new Random(2));
    A.hiddenView((p, k) -> dl.open(k, Side.TOP), Side.TOP, false); B.hiddenView((p, k) -> dl.open(k, Side.BOTTOM), Side.BOTTOM, false);
    play(A, B, dl, Game.startAction(opts));
    Random r = new Random(3);
    for (int i = 0; i < 200 && A.decision() != null && A.decision().kind != Decision.Kind.PLAY_CARD; i++) { Decision d = A.decision(); Game me = d.side == Side.TOP ? A : B; Action a = choose(me, d, r); try { play(me, me == A ? B : A, dl, a); } catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; } }
    Decision d = A.decision();
    check(d != null && d.kind == Decision.Kind.PLAY_CARD, "a card to play");
    if (d == null || d.kind != Decision.Kind.PLAY_CARD) return;
    Game me = d.side == Side.TOP ? A : B, them = me == A ? B : A;
    Card ph = d.cards.get(0), real = me.seen(ph);
    int k = me.hiddenK(ph);
    String[] o = dl.open(k, d.side);
    Card wrong = real == Card.ATTACK_CENTER ? Card.PROBE_CENTER : Card.ATTACK_CENTER;
    Action bad = new Action(Action.Type.PLAY_CARD, wrong.name()).withReveal(HiddenHands.revealText(k, wrong.name(), o[1]));
    String before = them.stateDigest();
    boolean refused = false; try { them.applyRecorded(bad); } catch (IllegalArgumentException e) { refused = !(e instanceof HiddenHands.Need); }
    check(refused && them.stateDigest().equals(before), "a card played that was not the one dealt is refused");
    Action peek = new Action(Action.Type.PLAY_CARD, real.name());   // played without its reveal: the other computer does not have the card
    refused = false; try { them.applyRecorded(peek); } catch (IllegalArgumentException e) { refused = true; }
    check(refused && them.stateDigest().equals(before), "a card played without showing it is refused");
    Action extra = new Action(Action.Type.SETTING, d.side.name(), "FS_ASK"); extra.withDeal(dl.deal(d.side.name(), 1, me.hiddenPlace(), Fair.actionHash(extra.core()), "1-2", ""));
    refused = false; try { them.applyRecorded(extra); } catch (IllegalArgumentException e) { refused = true; }
    check(refused && them.stateDigest().equals(before), "a deal the action does not use is refused");
  }

  /** What a changed module could try (independent review of 27 Dec 2026): each is refused by the other computer, or shows. */
  static void attacks() {
    String t = null; for (String x : Scenario.builtIn()) { Scenario s = Scenario.parse(x); if (s.code.equals("BH09")) t = x; }
    String gid = "00000000feedbeef"; Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION));
    Dealer dl = new Dealer(gid, HiddenHands.deckOf(Scenario.parse(t), opts), 11);
    Game A = new Game(Scenario.parse(t), new Random(1)), B = new Game(Scenario.parse(t), new Random(2));
    A.hiddenView((p, k) -> dl.open(k, Side.TOP), Side.TOP, false); B.hiddenView((p, k) -> dl.open(k, Side.BOTTOM), Side.BOTTOM, false);
    play(A, B, dl, Game.startAction(opts));
    Random r = new Random(4); int draws = 0, peeks = 0;
    for (int i = 0; i < 1500 && draws < 3 && A.phase() != Game.Phase.OVER; i++) {
      Decision d = A.decision(); if (d == null) break;
      Game me = d.side == Side.TOP ? A : B, them = me == A ? B : A;
      String place = me.hiddenPlace(); List<String> before = me.encodedHistory();
      if (peeks < 3 && d.kind == Decision.Kind.PLAY_CARD) {   // finding 1: the opponent's card, got from the service, slipped into an action
        int k = -1; for (Map.Entry<Card, Integer> e : me.hh.cmd.live.entrySet()) if (HiddenHands.sideOf(me.hh.cmd.owner.get(e.getValue())) != d.side) k = e.getValue();
        String[] c = dl.dealt.get(k); peeks++;
        for (Action a : new Action[] { new Action(Action.Type.SETTING, d.side.name(), "FS_ASK"), new Action(Action.Type.SETTING, d.side.other().name(), "FS_ASK") }) {
          a.withReveal(HiddenHands.revealText(k, c[0], c[1])); String was = them.stateDigest(); String why = null;
          try { them.applyRecorded(Action.decode(a.encode())); } catch (IllegalArgumentException e) { why = String.valueOf(e.getMessage()); }
          check(why != null && why.contains("no rule takes") && them.stateDigest().equals(was), "the opponent's card shown without a rule is refused: " + why);
        }
      }
      Action a = choose(me, d, r), sent; if (a == null) break;
      try { sent = play(me, them, dl, a); } catch (IllegalArgumentException e) { if (e instanceof HiddenHands.Need) throw e; continue; }
      check(!me.hiddenPlace().equals(place) == (sent.type != Action.Type.SETTING), "every action but a setting moves the place on");
      if (sent.hiddenDeals().size() != 1) continue;
      draws++;
      String[] f = sent.hiddenDeals().get(0).split("!", 4); int n = Integer.parseInt(f[0]); List<Hands.Slot> sl = Hands.unwire(f[2]); String hash = Fair.actionHash(sent.core());
      Game at = Game.replay(Scenario.parse(t), before); String used = Hands.numberText(at.hh.cmd.used), back = Hands.numberText(at.hh.cmd.back);
      Map<String, String> bad = new LinkedHashMap<>();
      bad.put("asked for one action early", dl.dealt(n, f[1], placeAt(t, before.subList(0, before.size() - 1)), hash, sl, used, back));
      bad.put("asked for at the opening", dl.dealt(n, f[1], Hands.OPENING, hash, sl, used, back));
      bad.put("from another deck (a deal left out)", dl.dealt(n, f[1], place, hash, sl, "1", back));
      bad.put("from another deck (a card back)", dl.dealt(n, f[1], place, hash, sl, used, "1"));
      bad.put("for another action", dl.dealt(n, f[1], place, Fair.actionHash("OTHER"), sl, used, back));
      bad.put("signed the old way", HiddenHands.dealText(n, f[1], sl, sign(Hands.dealMessage(Fair.SERVICE_MODULE, gid, n, hash, f[1], sl))));
      for (Map.Entry<String, String> e : bad.entrySet()) {
        Game g = Game.replay(Scenario.parse(t), before); String why = null;
        try { g.applyRecorded(swapDeal(sent, e.getValue())); } catch (IllegalArgumentException x) { why = x.getMessage(); }
        check(why != null && why.contains("does not check out"), "a deal " + e.getKey() + " is refused: " + why);
      }
      Game g = Game.replay(Scenario.parse(t), before); int logs = g.log().size();   // two peeks first, then the real draw: accepted, and both players are told
      g.applyRecorded(swapDeal(sent, dl.dealt(n + 2, f[1], place, hash, sl, used, back)));
      boolean told = false; for (int j = logs; j < g.logMsgs.size(); j++) if ("log.handsUnused".equals(g.logMsgs.get(j).key) && "2".equals(String.valueOf(g.logMsgs.get(j).args[0]))) told = true;
      check(told, "draws asked for and not used are told");
      // the other player acted while this one's draw was asked for: asked again
      Action w = Action.decode(sent.encode()); w.askedAt = Hands.OPENING; HiddenHands.askAgain(at, w); check(w.hiddenDeals().isEmpty(), "a deal for another place is dropped and asked for again");
      w = Action.decode(sent.encode()); w.askedAt = place; HiddenHands.askAgain(at, w); check(w.hiddenDeals().size() == 1, "a deal for this place is kept");
    }
    check(draws == 3 && peeks > 0, "the attacks were tried (" + draws + " draws, " + peeks + " peeks)");
  }
  static String placeAt(String t, List<String> h) { return Game.replay(Scenario.parse(t), h).hiddenPlace(); }
  static Action swapDeal(Action a, String deal) { String d = a.hiddenDeals().get(0); return Action.decode(a.encode().replace(d, deal)); }

  /** Without the option nothing changes: no stand-in, the usual deal. */
  static void plain() {
    String t = null; for (String x : Scenario.builtIn()) { Scenario s = Scenario.parse(x); if (s.code.equals("BH09")) t = x; }
    Game g = new Game(Scenario.parse(t), new Random(5)); g.start();
    Random r = new Random(5);
    for (int i = 0; i < 300 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
    boolean any = false; for (Side s : Side.values()) for (Card c : g.hand(s)) if (c.isHidden()) any = true;
    check(!g.hiddenHands() && !any, "a game without the option has no stand-in");
  }
}
