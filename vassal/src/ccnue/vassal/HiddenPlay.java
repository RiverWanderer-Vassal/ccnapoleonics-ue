// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.Action;
import ccnue.engine.Game;
import ccnue.engine.HiddenHands;
import ccnue.engine.Scenario;
import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import ccue.vassal.AccountIdentity;
import ccue.vassal.HandService;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * This computer's part in hidden hands (engine: ccnue.engine.HiddenHands; cc-ue-core docs/fair-play.md rule 13). The
 * fair play service deals each Command card locked to its seat; this class holds the seat's key, opens this player's
 * own cards (kept in memory only, never in a save or log), asks the service for what an action needs (a deal, a card a
 * rule shows, cards back for a reshuffle), and at the end of the game asks for every card to be published so replays,
 * films and reports show them.
 *
 * <p>The seat's key comes from the player's table identity ({@link AccountIdentity}: the account's when signed in with
 * Discord, so the same on every computer; else this computer's own), never from Vassal's password. Every network call is
 * made off the event thread.
 *
 * <p>The service answers only a seat of the game, with its token (review of 27 Dec 2026): this computer asks as a seat it
 * holds, claimed before the game is dealt on the computer that starts it. It also reads the service's record as the game
 * goes on ({@link #watch}) and warns this player of a card of theirs shown that no rule called for.
 */
final class HiddenPlay {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(HiddenPlay.class);
  /** What this class needs of the module (a harness plays two of these against the real service: HiddenServiceCheck). */
  interface Host {
    Game game();
    /** The identities this player may hold a seat with, the current one first. */
    List<Identity> identities();
    void busy(boolean on);
    void flash(String s);
    /** The words while the service answers: "Cards", "Shuffle" or "Moment" (ui.module.wait*). */
    void waiting(String kind);
    /** Something the player must see (a window of its own). */
    void warn(String s);
    /** The same, with a line for both players in the chat and the log. */
    default void warn(String s, String line) { warn(s); }
    /** This player's name, for such a line. */
    default String me() { return ""; }
    /** The service gives this seat only to a signed-in player: offers to sign in, then runs once this player has. */
    default void signIn(Runnable then) { }
    void refresh();
    /** Whether this computer now holds that seat's cards (the roster). */
    default boolean holds(String seat) { return false; }
    /** Whether it asks the service as that seat (its card seats, and a four-player commander's own). */
    default boolean asksAs(String seat) { return holds(seat); }
    /** Applies an action here and sends it to everyone. */
    void act(Action a);
  }
  private final Host m;
  HiddenPlay(Host m) { this.m = m; }
  /** The module as the host. */
  static Host of(CCNUEModule m) {
    return new Host() {
      @Override public Game game() { return m.game; }
      @Override public List<Identity> identities() {
        AccountIdentity ai = AccountIdentity.get(); List<Identity> ids = new ArrayList<>(); ids.add(ai.current());
        if (ai.current() != ai.local()) ids.add(ai.local()); else if (ai.account() != null) ids.add(ai.account());
        return ids;
      }
      @Override public void busy(boolean on) { m.serviceBusy = on; }
      @Override public void flash(String s) { m.panelFlash(s); }
      @Override public void waiting(String kind) { m.waitKey = kind; m.panelFlash(m.waitWords()); }
      @Override public void warn(String s) {
        m.panelFlash(s);
        ccue.vassal.HandWarning.window(m.holder, ccnue.ui.I18n.t("ui.browser.hiddenHands"), s);
      }
      @Override public void warn(String s, String line) { ccue.vassal.HandWarning.line(line); warn(s); }
      @Override public String me() { return CCNUEModule.localName(); }
      @Override public void signIn(Runnable then) { ccue.vassal.FairPlaySignIn.offer(m.holder, ccnue.ui.I18n::t, then, null); }
      @Override public void refresh() { if (m.panel != null) m.panel.refresh(); }
      @Override public boolean holds(String seat) { return m.handSeats().contains(seat); }
      @Override public boolean asksAs(String seat) { return m.askSeats(m.game).contains(seat); }
      @Override public void act(Action a) { m.actLocal(a); }
    };
  }

  /** The game, side and service seats this computer holds now, and their keys (per pile and seat, "H:TOP": H the
   *  Command cards, T the Tactician cards, each its own service game; with six or eight players or a Grand Battle each
   *  commander is a seat of his own, "TOP_L"). */
  private String gid, tgid; private Side side; private Set<String> seats = Collections.emptySet();
  private final Map<String, Hands.SeatKey> keys = new ConcurrentHashMap<>();
  private static String ks(char pile, String seat) { return pile + ":" + seat; }
  /** The seats this computer asks the service as: its card seats, and with four players a commander's own (no cards). */
  private Set<String> asks = Collections.emptySet();
  private static final Set<String> TIED = ConcurrentHashMap.newKeySet();
  /** Whether the service ties the cards of a game just registered here to the dice: the start option to add then. */
  static boolean tied(String gid) { return TIED.contains(gid); }
  /** The token of the computer that starts a game, per service game, until it is dealt (memory only). */
  private static final Map<String, String> STARTERS = new ConcurrentHashMap<>();
  /** Another game on this computer: nothing of the last one is kept. */
  private void switchTo(String game, String tac, Side me) {
    gid = game; tgid = tac; side = me; keys.clear(); open.clear(); unusedSeen = -1; deckTold = false; lastWatch = 0; watchedAt = -1; seenTold = false; watcher = new ccue.vassal.HandWatch(); tacWatcher = new ccue.vassal.HandWatch(); published = false; claimRefused = null; retry = new ccue.vassal.ClaimRetry();
  }
  private boolean seatless() { return seats.isEmpty(); }
  private boolean keyed(char pile) { for (String x : seats) if (keys.containsKey(ks(pile, x))) return true; return false; }
  private boolean allKeyed(char pile) { for (String x : asks) if (!keys.containsKey(ks(pile, x))) return false; return true; }
  /** This player's cards opened so far (and every card once published): pile+k to {card, salt}. Memory only. */
  private final Map<String, String[]> open = new ConcurrentHashMap<>();
  private volatile boolean published, claiming, leaving, fetching, finishing, reseating; private volatile long seatLook;
  /** Why the seat could not be claimed (another computer has it), or null. */
  volatile String claimRefused;
  /** When the claim may be asked again after a busy site or a lost connection (core v0.247.0; never a refusal). */
  private volatile ccue.vassal.ClaimRetry retry = new ccue.vassal.ClaimRetry();
  /** The seat is refused until this player signs in with Discord (docs/fair-play.md rule 14). */
  private static final String SIGN_IN = "sign in";
  /** Whether this computer was signed in when the seat was refused: a sign-in since then claims it again. */
  private volatile boolean refusedSignedIn;
  /** Refused for want of a sign-in: offered (once), and the seat claimed again when it is done. */
  private void signInFirst(String game) {
    m.flash(ccnue.ui.I18n.t("ui.hidden.signIn"));
    m.signIn(() -> { if (game.equals(gid)) { claimRefused = null; refresh(); } });
  }
  /** The deals this game never used, as last seen (-1: the game has just come up), and whether the deck was found wrong. */
  private int unusedSeen = -1; private boolean deckTold;
  /** A card was asked for and never dealt since this was last looked at: both players see it (Mark, 31 Dec 2026; the
   *  battle log has the line). */
  private void unusedLook(Game g) {
    int n = g.hiddenUnused(); boolean more = unusedSeen >= 0 && n > unusedSeen; unusedSeen = n;
    if (more && !seatless()) SwingUtilities.invokeLater(() -> m.warn(ccnue.ui.I18n.t("ui.hidden.early")));
  }
  private static String at(char pile, int k) { return pile + ":" + k; }
  private String gameOf(char pile) { return pile == 'T' ? tgid : gid; }

  // ---------------------------------------------------------------- start

  /** Whether a new game with these options would use hidden hands: two sides, the service, not against the computer,
   *  not switched off for a casual game, and a format the engine supports. */
  static boolean wanted(Scenario sc, Set<String> options, boolean sides) {
    if (!ccnue.ui.ScenarioBrowser.hiddenHandsOffered()) return false;
    if (!sides || options.contains(NO_OPTION)) return false;
    for (String o : options) if (o.startsWith("AI:") || o.equals("SOLO")) return false;
    try {
      Set<String> o = new TreeSet<>(options); o.removeIf(x -> x.startsWith("DICE:") || x.equals(HiddenHands.OPTION) || x.startsWith(HiddenHands.TAC_OPTION + ":"));
      Game probe = new Game(sc); probe.start(o);
      return HiddenHands.supported(probe);
    } catch (RuntimeException e) { return false; }
  }
  /** The start option a player ticks off for a casual game (Mark, 22 Nov 2026: on by default with the service's dice). */
  static final String NO_OPTION = "NO_HIDDEN_HANDS";

  /** Registers a new game for hidden hands (blocks: call off the event thread): its Command deck and the two seats and,
   *  with the GMT deck, the Tactician deck in a second service game (the service deals from one deck per game), whose
   *  id it returns as the start option to add ("HIDDEN_TAC:id"), else null. */
  static String register(String gid, Scenario sc, Set<String> options, String label) throws Exception {
    List<HandService.Seat> seats = new ArrayList<>();
    Set<String> o = new TreeSet<>(options); o.removeIf(x -> x.startsWith("DICE:") || x.equals(HiddenHands.OPTION) || x.startsWith(HiddenHands.TAC_OPTION + ":"));
    Game probe = HiddenHands.probeOf(sc, o); List<String> names = new ArrayList<>(HiddenHands.seats(probe)); names.addAll(HiddenHands.askSeats(probe));
    for (String x : names) seats.add(new HandService.Seat(x, HiddenHands.sideOf(x).name(), false));
    String starter = HandService.newStarter();
    if (HandService.registerByRoll(gid, HiddenHands.deckOf(sc, options), seats, starter, null)) TIED.add(gid); STARTERS.put(gid, starter);
    List<String> tac = HiddenHands.tacDeckOf(sc, options);
    if (tac.isEmpty()) return null;
    String t = ccue.vassal.DiceService.newGame(label);
    starter = HandService.newStarter(); if (HandService.registerByRoll(t, tac, seats, starter, gid) != tied(gid)) throw new IllegalStateException("the two decks are not dealt alike"); STARTERS.put(t, starter);
    return HiddenHands.TAC_OPTION + ":" + t;
  }

  /** This computer's seats of a game just registered, claimed before it is dealt (blocks: off the event thread), so the
   *  opening can ask the service for what a rule needs and nobody gets to this player's hand first. mine: the seats it
   *  holds and asks as ({@code CCNUEModule.askSeats}). Throws when the service refuses. */
  Map<String, Hands.SeatKey> claimNew(String gid, String tgid, Set<String> mine) throws Exception {
    Map<String, Hands.SeatKey> got = new HashMap<>(); Identity id = m.identities().get(0);
    for (char pile : new char[] { 'H', 'T' }) {
      String game = pile == 'T' ? tgid : gid; if (game == null) continue;
      for (String seat : mine) {
        Hands.SeatKey sk = keyOf(id, Fair.SERVICE_MODULE, game); HandService.Claim c = HandService.claim(game, seat, sk);
        if (!Hands.claimSigned(Fair.SERVICE_MODULE, game, c.seat, c.pub, c.sig)) throw new IllegalStateException("the service's answer does not check out");
        got.put(ks(pile, seat), sk);
      }
    }
    return got;
  }
  /** The new game's keys taken over before its opening is dealt (event thread). */
  void starting(String game, String tac, Set<String> cardSeats, Set<String> askSeats, Map<String, Hands.SeatKey> got) {
    switchTo(game, tac, cardSeats.isEmpty() ? null : HiddenHands.sideOf(cardSeats.iterator().next()));
    seats = Collections.unmodifiableSet(new LinkedHashSet<>(cardSeats)); asks = Collections.unmodifiableSet(new LinkedHashSet<>(askSeats)); keys.putAll(got);
  }

  // ---------------------------------------------------------------- the game shown

  /** Called whenever the game shown changes or this player's side does: installs this computer's view, and claims
   *  the seat (once) and fetches its cards in the background. */
  void attach(Game g, Set<String> mine, Set<String> askAs) {
    if (g == null || !g.hiddenHands()) return;
    String id = g.hiddenGame(), tid = g.hiddenGame('T');
    Side me = mine.isEmpty() ? null : HiddenHands.sideOf(mine.iterator().next());
    if (!id.equals(gid) || me != side || !Objects.equals(tid, tgid)) switchTo(id, tid, me);
    seats = Collections.unmodifiableSet(new LinkedHashSet<>(mine)); asks = Collections.unmodifiableSet(new LinkedHashSet<>(askAs));
    g.hiddenView(this::opener, me, published);
    if (SIGN_IN.equals(claimRefused) && !refusedSignedIn && ccue.vassal.AccountIdentity.get().signedIn()) claimRefused = null;
    if (!asks.isEmpty() && !claiming && !leaving && claimRefused == null && retry.due() && (!allKeyed('H') || (tid != null && !allKeyed('T')))) claim(g.hiddenModule(), asks);
    unusedLook(g); watch(g);
    if (!published && g.phase() == Game.Phase.OVER && !finishing) finish();
  }
  /** Before this player changes seat by their own choice (another side or seat, or to watch): run what it returns
   *  afterwards, and the seats they left are given up, for the next signed-in player who takes them (Mark, 31 Dec 2026:
   *  "that's ok"). */
  Runnable leaving() {
    final String hg = gid, tg = tgid; final Map<String, Hands.SeatKey> had = new TreeMap<>(keys);
    if (hg == null || had.isEmpty() || published) return () -> { };
    return () -> {
      Game g = m.game(); if (g == null || !g.hiddenHands() || !hg.equals(g.hiddenGame()) || g.phase() == Game.Phase.OVER) return;
      final Map<String, Hands.SeatKey> go = new TreeMap<>();
      for (Map.Entry<String, Hands.SeatKey> e : had.entrySet()) if (!m.asksAs(e.getKey().substring(2))) go.put(e.getKey(), e.getValue());
      if (go.isEmpty()) return;
      leaving = true; for (String x : go.keySet()) keys.remove(x);
      new Thread(() -> {
        for (Map.Entry<String, Hands.SeatKey> e : go.entrySet())
          try { HandService.release(e.getKey().charAt(0) == 'T' ? tg : hg, e.getKey().substring(2), e.getValue()); } catch (Exception x) { LOG.info("CCNue: hidden hands: seat not given up (" + x + ")"); }
        SwingUtilities.invokeLater(() -> { leaving = false; refresh(); });
      }, "ccnue-hands-leave").start();
    };
  }
  /** This computer's card k of a pile, opened with the seat's key (or published), or null. */
  String[] opener(char pile, int k) {
    String[] o = open.get(at(pile, k));
    if (o != null) return o;
    Game g = m.game(); String game = gameOf(pile);
    if (g == null || game == null || !g.hiddenHands()) return null;
    String owner = g.hiddenOwner(pile, k);
    if (owner == null) return null;
    if (!seats.contains(owner)) {   // the seat was taken since the last refresh (Vassal's own Choose side when joining a room, or a seat changed): take it up, claim and refresh (Medieval's two-copy test, 31 Dec 2026)
      long t = System.currentTimeMillis();
      if (!reseating && t - seatLook > 250) { seatLook = t; if (m.holds(owner)) { reseating = true; SwingUtilities.invokeLater(() -> { reseating = false; m.refresh(); }); } }
      return null;
    }
    Hands.SeatKey sk = keys.get(ks(pile, owner));
    if (sk == null) return null;
    Hands.Slot s = g.hiddenSlot(pile, k);
    if (s == null) return null;
    if (s.locked == null) { fetchHeld(); return null; }   // dealt before this seat was claimed, or handed on from another seat: the service sends it now
    try {
      Hands.Card c = Hands.unlock(sk, s, Hands.context(g.hiddenModule(), game, k, owner));
      o = new String[] { c.card, c.salt }; open.put(at(pile, k), o); return o;
    } catch (java.security.GeneralSecurityException e) { LOG.warn("CCNue: hidden hands: card " + pile + k + " does not open: " + e.getMessage()); return null; }
  }

  private static Hands.SeatKey keyOf(Identity id, String module, String game) { return Hands.seatKey(id.secret(Hands.VERSION), module, game); }

  private void claim(String module, Set<String> mine) {
    claiming = true; final String hg = gid, tg = tgid; final Side me = side; final Map<String, Hands.SeatKey> have = new HashMap<>(keys);
    new Thread(() -> {
      String refused = null; boolean busy = false; Map<String, Hands.SeatKey> got = new HashMap<>(); Map<String, List<Hands.Slot>> held = new HashMap<>();
      List<Identity> ids = m.identities();
      outer:
      for (char pile : new char[] { 'H', 'T' }) {
        String game = pile == 'T' ? tg : hg; if (game == null) continue;
        for (String seat : mine) {
          if (have.containsKey(ks(pile, seat))) continue;
          for (Identity id : ids) {   // the identity the seat was claimed with (signing in mid-game changes the current one)
            Hands.SeatKey sk = keyOf(id, module, game);
            try {
              HandService.Claim c = HandService.claim(game, seat, sk);
              if (!Hands.claimSigned(module, game, c.seat, c.pub, c.sig)) { refused = "the service's answer does not check out"; continue; }
              got.put(ks(pile, seat), sk); held.put(ks(pile, seat), c.held); refused = null; break;
            } catch (Exception e) {
              ccue.vassal.ClaimRetry.Kind k = ccue.vassal.ClaimRetry.of(e);
              if (k == ccue.vassal.ClaimRetry.Kind.TRY_AGAIN) { refused = null; busy = true; LOG.info("CCNue: hidden hands: claim not made now, asked again shortly (" + e + ")"); break outer; }   // a busy site (429, 5xx) or no answer: never a refusal, never the other identity (online rehearsal, 1 Jan 2027)
              refused = k == ccue.vassal.ClaimRetry.Kind.SIGN_IN ? SIGN_IN : k == ccue.vassal.ClaimRetry.Kind.TAKEN ? "taken" : e.getMessage();
            }
          }
          if (refused != null) break outer;
        }
      }
      final String why = refused; final boolean wait = busy; final ccue.vassal.ClaimRetry r = retry;
      SwingUtilities.invokeLater(() -> {
        claiming = false;
        if (!hg.equals(gid) || me != side) return;
        if (wait) { javax.swing.Timer t = new javax.swing.Timer((int) r.tryAgainLater(), ev -> { if (hg.equals(gid) && r == retry) refresh(); }); t.setRepeats(false); t.start(); }
        else if (why != null || !got.isEmpty()) r.answered();
        keys.putAll(got);
        for (Map.Entry<String, List<Hands.Slot>> e : held.entrySet()) openHeld(e.getKey().charAt(0), e.getKey().substring(2), e.getValue());
        if (why != null) { claimRefused = why; if (SIGN_IN.equals(why)) { refusedSignedIn = ccue.vassal.AccountIdentity.get().signedIn(); signInFirst(hg); } else m.flash(ccnue.ui.I18n.t("ui.hidden.claimRefused")); }
        if (!got.isEmpty()) refresh();
      });
    }, "ccnue-hands-claim").start();
  }
  private void openHeld(char pile, String seat, List<Hands.Slot> held) {
    Hands.SeatKey sk = keys.get(ks(pile, seat)); String game = gameOf(pile); if (sk == null || game == null) return;
    for (Hands.Slot s : held) if (s.locked != null && !open.containsKey(at(pile, s.k))) {
      try { Hands.Card c = Hands.unlock(sk, s, Hands.context(Fair.SERVICE_MODULE, game, s.k, seat)); open.put(at(pile, s.k), new String[] { c.card, c.salt }); }
      catch (java.security.GeneralSecurityException e) { LOG.warn("CCNue: hidden hands: held card " + pile + s.k + " does not open"); }
    }
  }
  private void fetchHeld() {
    if (fetching || keys.isEmpty()) return;
    fetching = true; final String hg = gid, tg = tgid; final Side me = side; final Map<String, Hands.SeatKey> have = new HashMap<>(keys);
    new Thread(() -> {
      Map<String, List<Hands.Slot>> got = new HashMap<>();
      try {
        for (String x : have.keySet()) { char pile = x.charAt(0); String game = pile == 'T' ? tg : hg; if (game != null) got.put(x, HandService.held(game, x.substring(2))); }
      } catch (Exception e) { LOG.info("CCNue: hidden hands: cards not fetched (" + e + ")"); }
      SwingUtilities.invokeLater(() -> { fetching = false; if (hg.equals(gid) && me == side && !got.isEmpty()) { for (Map.Entry<String, List<Hands.Slot>> e : got.entrySet()) openHeld(e.getKey().charAt(0), e.getKey().substring(2), e.getValue()); refresh(); } });
    }, "ccnue-hands-held").start();
  }
  /** The game is over: this computer's seats vote to publish every card; once both armies have, every card is shown here too. */
  private void finish() {
    finishing = true; final Map<String, Hands.SeatKey> have = new HashMap<>(keys); final String hg = gid, tg = tgid;
    new Thread(() -> {
      Map<String, String[]> all = new HashMap<>(); boolean ok = true;
      try {
        for (char pile : new char[] { 'H', 'T' }) {
          String game = pile == 'T' ? tg : hg; if (game == null) continue;
          for (Map.Entry<String, Hands.SeatKey> e : have.entrySet()) if (e.getKey().charAt(0) == pile) HandService.finish(game, e.getKey().substring(2), e.getValue());
          List<Hands.Card> l = HandService.published(game);
          if (l.isEmpty()) ok = false;
          for (Hands.Card c : l) all.put(at(pile, c.k), new String[] { c.card, c.salt });
        }
      } catch (Exception e) { ok = false; LOG.info("CCNue: hidden hands: not published yet (" + e + ")"); }
      final boolean done = ok;
      SwingUtilities.invokeLater(() -> {
        finishing = false;
        if (!done || !hg.equals(gid)) return;
        open.putAll(all);
        published = true; if (m.game() != null) m.game().hiddenView(this::opener, side, true);
        // every card recorded in the game itself (checked against the deal on both computers): saves, logs, films,
        // reports and exports of the finished game then show them without asking the service
        Game g = m.game();
        if (g != null && g.hiddenHands() && !g.hiddenPublished()) {
          Map<Character, Map<Integer, String[]>> cards = new TreeMap<>();
          for (Map.Entry<String, String[]> e : all.entrySet()) cards.computeIfAbsent(e.getKey().charAt(0), x -> new TreeMap<>()).put(Integer.parseInt(e.getKey().substring(2)), e.getValue());
          try { m.act(new Action(Action.Type.SETTING, "ALL", HiddenHands.PUBLISH, HiddenHands.publishText(cards))); }
          catch (RuntimeException ex) { LOG.info("CCNue: hidden hands: published cards not recorded (" + ex + ")"); }
        }
        refresh();
      });
    }, "ccnue-hands-finish").start();
  }
  private void refresh() { m.refresh(); }

  // ---------------------------------------------------------------- an action that needs the service

  /** True when this computer's own action needs the service: it is asked in the background, the action is completed,
   *  and then retried. fail gets anything the service refused. */
  boolean resolve(Game g, Action a, HiddenHands.Need n, Runnable retry, Consumer<Exception> fail) {
    if (n instanceof HiddenHands.NeedReveal && HiddenHands.revealOwn(g, a, (HiddenHands.NeedReveal) n)) { SwingUtilities.invokeLater(retry); return true; }
    final char pile = n.pile;
    String game = g.hiddenGame(pile);
    if (game == null && !g.hiddenHands()) for (String o : a.args) {   // the opening deal: the games are named by the start
      if (pile == 'H' && o.startsWith("DICE:")) game = o.substring(5);
      if (pile == 'T' && o.startsWith(HiddenHands.TAC_OPTION + ":")) game = o.substring(HiddenHands.TAC_OPTION.length() + 1);
    }
    if (game == null) { fail.accept(new IllegalStateException("no game id")); return false; }
    if (!game.equals(gameOf(pile))) { fail.accept(new IllegalStateException("another game is on this computer")); return false; }   // (a new game's was taken over before its start: starting)
    final String gameId = game; final String hash = Fair.actionHash(a.core());
    m.busy(true); m.waiting(n instanceof HiddenHands.NeedDeal ? "Cards" : n instanceof HiddenHands.NeedBack ? "Shuffle" : "Moment");
    new Thread(() -> {
      Exception err = null;
      try {
        if (n instanceof HiddenHands.NeedDeal) {
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n; final ccue.vassal.HandWatch w = watcher(pile);
          String st = nd.place.equals(Hands.OPENING) ? STARTERS.get(gameId) : null;
          HandService.Deal d = HandService.deal(gameId, nd.place, hash, nd.seat, nd.count, nd.used, nd.back, nd.rolls, w.since(), st != null ? HandService.Caller.starter(st) : me(pile));
          if (d.news != null) SwingUtilities.invokeLater(() -> heard(pile, w, d.news));
          a.withDeal(pile, HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          if (seats.contains(nd.seat)) openHeld(pile, nd.seat, d.cards);
        } else if (n instanceof HiddenHands.NeedReveal) {
          HiddenHands.NeedReveal nr = (HiddenHands.NeedReveal) n;
          for (int i = 0; i < nr.ks.size(); i++) {
            int k = nr.ks.get(i);
            String[] own = seats.contains(nr.owners.get(i)) ? opener(pile, k) : null;
            if (own != null) { a.withReveal(pile, HiddenHands.revealText(k, own[0], own[1])); continue; }   // (also one this very action deals face up, which the game does not hold yet)
            Hands.Card c = HandService.reveal(gameId, k, hash, nr.reason, me(pile));
            a.withReveal(pile, HiddenHands.revealText(c.k, c.card, c.salt));
          }
        } else if (n instanceof HiddenHands.NeedBack) {
          List<Hands.Card> back = new ArrayList<>(); StringBuilder ks = new StringBuilder();
          for (String[] c : ((HiddenHands.NeedBack) n).cards) { back.add(new Hands.Card(Integer.parseInt(c[0]), c[1], c[2])); if (ks.length() > 0) ks.append(','); ks.append(c[0]); }
          HandService.giveBack(gameId, hash, back, me(pile));
          a.withBack(pile, ((HiddenHands.NeedBack) n).n, ks.toString());
        } else if (n instanceof HiddenHands.NeedHandOver) {   // a card this computer's seat hands to another seat of its side
          HiddenHands.NeedHandOver nh = (HiddenHands.NeedHandOver) n;
          if (!seats.contains(nh.from)) throw new IllegalStateException("card " + nh.k + " is not this computer's to hand on");
          HandService.Pass p = HandService.pass(gameId, nh.k, nh.to, hash, HandService.Caller.seat(nh.from, keys.get(ks(pile, nh.from))));
          if (!nh.from.equals(p.from) || !nh.to.equals(p.to)) throw new IllegalStateException("the service passed card " + nh.k + " from " + p.from + " to " + p.to);
          if (!Fair.serviceSigned(HiddenHands.passMessage(Fair.SERVICE_MODULE, gameId, hash, nh.from, nh.to, nh.k, p.fp), p.sig)) throw new IllegalStateException("the service's pass does not check out");
          a.withHandOver(pile, HiddenHands.passText(nh.k, nh.to, p.fp, p.sig));
        }
      } catch (Exception e) { err = e; }
      final Exception fault = err;
      SwingUtilities.invokeLater(() -> {
        m.busy(false);
        if (fault != null) { LOG.warn("CCNue: hidden hands: " + n.getMessage() + " not done (" + fault + ")"); fail.accept(fault); return; }
        retry.run();
      });
    }, "ccnue-hands").start();
    return true;
  }
  /** Who this computer is to the service: a seat it holds in that pile's game, with its token. */
  private HandService.Caller me(char pile) {
    for (String x : asks) { Hands.SeatKey sk = keys.get(ks(pile, x)); if (sk != null) return HandService.Caller.seat(x, sk); }
    throw new IllegalStateException(claimRefused != null ? "this computer holds no hand in this game" : "this computer's hand is not claimed yet");
  }

  // ---------------------------------------------------------------- the service's record, watched for this player

  private ccue.vassal.HandWatch watcher = new ccue.vassal.HandWatch(); private long lastWatch; private int watchedAt = -1; private volatile boolean watching;
  /** Asked again no sooner than this (after a failure; HandWatch.due says when it is needed at all). */
  static long WATCH_MS = 60_000;
  /** The deck the service deals from against the one this battle should have, worked out here from the scenario and the
   *  start options (Mark, 31 Dec 2026): a computer that starts a game with another deck is found out by the other one. */
  private void deckLook(char pile, String record) {
    if (deckTold) return;
    Game g = m.game(); Set<String> o = new TreeSet<>(startOptions(g));
    if (ccue.vassal.HandWatch.deckMatches(record, (pile == 'T' ? HiddenHands.tacDeckOf(g.scenario, o) : HiddenHands.deckOf(g.scenario, o)))) return;
    deckTold = true; LOG.warn("hidden hands: the registered deck is not this battle's");
    m.warn(ccnue.ui.I18n.t("ui.hidden.deck"), ccnue.ui.I18n.t("ui.hidden.deckLine"));
  }
  /** The options the game was started with, as recorded. */
  private static List<String> startOptions(Game g) {
    for (String h : g.encodedHistory()) { Action a = Action.decode(h); if (a.args.contains("START")) { List<String> l = new ArrayList<>(a.args); l.remove("START"); return l; } }
    return new ArrayList<>(g.options());
  }
  /** Follows the service's record for this player and warns of a card of theirs shown at another computer's asking that the
   *  game does not show, of their hand held by another computer, and of an opponent who held this seat before. What is new
   *  comes with each deal's reply; it is asked for only when the game comes up, or has gone on long without a deal (Mark,
   *  31 Dec 2026: "I do want it"; before, the whole record was read every minute). */
  private void watch(Game g) {
    if (published || keys.isEmpty() || seats.isEmpty()) return;
    final int at = g.historySize(); long now = System.currentTimeMillis();
    if (at != watchedAt) {
      watchedAt = at;
      for (char pile : new char[] { 'H', 'T' }) {
        List<ccue.vassal.HandWatch.Finding> f = watcher(pile).look(pubs(pile), k -> g.hiddenWasShown(pile, k), at);
        if (!f.isEmpty()) SwingUtilities.invokeLater(() -> tell(pile, f));
      }
    }
    if (watching || now - lastWatch < WATCH_MS && lastWatch > 0) return;
    final Map<Character, ccue.vassal.HandWatch> ask = new TreeMap<>(); final Map<Character, String> games = new TreeMap<>();
    for (char pile : new char[] { 'H', 'T' }) if (gameOf(pile) != null && watcher(pile).due(now, at)) { ask.put(pile, watcher(pile)); games.put(pile, gameOf(pile)); }
    if (ask.isEmpty()) return;
    watching = true; lastWatch = now;
    new Thread(() -> {
      final Map<Character, String> got = new TreeMap<>();
      try { for (char pile : ask.keySet()) got.put(pile, HandService.news(games.get(pile), ask.get(pile).since())); }
      catch (Exception e) { LOG.info("CCNue: hidden hands: record not read (" + e + ")"); }
      SwingUtilities.invokeLater(() -> { watching = false; for (Map.Entry<Character, String> e : got.entrySet()) heard(e.getKey(), ask.get(e.getKey()), e.getValue()); });
    }, "ccnue-hands-watch").start();
  }
  private ccue.vassal.HandWatch tacWatcher = new ccue.vassal.HandWatch();
  private ccue.vassal.HandWatch watcher(char pile) { return pile == 'T' ? tacWatcher : watcher; }
  private Map<String, String> pubs(char pile) {
    Map<String, String> p = new HashMap<>(); for (String x : seats) { Hands.SeatKey sk = keys.get(ks(pile, x)); if (sk != null) p.put(x, sk.pub); } return p;
  }
  /** News of a pile's record, asked for or with a deal's reply (event thread; w: the watcher it was asked for). */
  private void heard(char pile, ccue.vassal.HandWatch w, String news) {
    Game g = m.game();
    if (news == null || w != watcher(pile) || g == null || !g.hiddenHands() || seats.isEmpty()) return;
    deckLook(pile, news); tell(pile, w.hear(news, pubs(pile), k -> g.hiddenWasShown(pile, k), g.historySize(), System.currentTimeMillis()));
  }
  /** The other side's player held this seat before: said once, though each pile's record has it. */
  private boolean seenTold;
  private void tell(char pile, List<ccue.vassal.HandWatch.Finding> found) {
    for (ccue.vassal.HandWatch.Finding f : found) {
      if (f.kind == ccue.vassal.HandWatch.Kind.SEEN && (HiddenHands.sideOf(f.by) == HiddenHands.sideOf(f.seat) || seenTold)) continue;   // (a partner's seat: their own side)
      LOG.warn("CCNue: hidden hands: " + f + " in game " + gameOf(pile));
      if (f.kind == ccue.vassal.HandWatch.Kind.SEAT_TAKEN) m.warn(ccnue.ui.I18n.t("ui.hidden.seatTaken"), ccnue.ui.I18n.t("ui.hidden.seatLine", m.me()));
      else if (f.kind == ccue.vassal.HandWatch.Kind.SEEN) { seenTold = true; m.warn(ccnue.ui.I18n.t("ui.hidden.seen"), ccnue.ui.I18n.t("ui.hidden.seenLine", m.me())); }
      else { String[] c = open.get(at(pile, f.k)); String card = c == null ? "?" : pile == 'T' ? ccnue.ui.I18n.tactician(ccnue.engine.Tactician.valueOf(c[0])) : ccnue.ui.I18n.card(ccnue.engine.Card.valueOf(c[0])); m.warn(ccnue.ui.I18n.t("ui.hidden.shownEarly", card), ccnue.ui.I18n.t("ui.hidden.shownLine", m.me(), card)); }
    }
  }
}
