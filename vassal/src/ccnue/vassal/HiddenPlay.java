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
 */
final class HiddenPlay {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(HiddenPlay.class);
  private final CCNUEModule m;
  HiddenPlay(CCNUEModule m) { this.m = m; }

  /** The game, seat and keys this computer holds now (one per pile: H the Command cards, T the Tactician cards, each
   *  its own service game). */
  private String gid, tgid; private Side side;
  private final Map<Character, Hands.SeatKey> keys = new ConcurrentHashMap<>();
  /** This player's cards opened so far (and every card once published): pile+k to {card, salt}. Memory only. */
  private final Map<String, String[]> open = new ConcurrentHashMap<>();
  private volatile boolean published, claiming, fetching, finishing;
  /** Why the seat could not be claimed (another computer has it), or null. */
  volatile String claimRefused;
  private static String at(char pile, int k) { return pile + ":" + k; }
  private String gameOf(char pile) { return pile == 'T' ? tgid : gid; }

  // ---------------------------------------------------------------- start

  /** Whether a new game with these options would use hidden hands: two sides, the service, not against the computer,
   *  not switched off for a casual game, and a format the engine supports. */
  static boolean wanted(Scenario sc, Set<String> options, boolean sides) {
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
    for (Side s : Side.values()) seats.add(new HandService.Seat(Game.hiddenSeat(s), s.name(), false));
    HandService.register(gid, HiddenHands.deckOf(sc, options), seats);
    List<String> tac = HiddenHands.tacDeckOf(sc, options);
    if (tac.isEmpty()) return null;
    String t = ccue.vassal.DiceService.newGame(label);
    HandService.register(t, tac, seats);
    return HiddenHands.TAC_OPTION + ":" + t;
  }

  // ---------------------------------------------------------------- the game shown

  /** Called whenever the game shown changes or this player's side does: installs this computer's view, and claims
   *  the seat (once) and fetches its cards in the background. */
  void attach(Game g, Side me) {
    if (g == null || !g.hiddenHands()) return;
    String id = g.hiddenGame(), tid = g.hiddenGame('T');
    if (!id.equals(gid) || me != side) { gid = id; tgid = tid; side = me; keys.clear(); open.clear(); published = false; claimRefused = null; }
    g.hiddenView(this::opener, me, published);
    if (me != null && !claiming && (!keys.containsKey('H') || (tid != null && !keys.containsKey('T')))) claim(g.hiddenModule(), me);
    if (!published && g.phase() == Game.Phase.OVER && !finishing) finish(me);
  }
  /** This computer's card k of a pile, opened with the seat's key (or published), or null. */
  String[] opener(char pile, int k) {
    String[] o = open.get(at(pile, k));
    if (o != null) return o;
    Game g = m.game; Hands.SeatKey sk = keys.get(pile); String game = gameOf(pile);
    if (g == null || sk == null || game == null || !g.hiddenHands() || g.hiddenOwner(pile, k) != side) return null;
    Hands.Slot s = g.hiddenSlot(pile, k);
    if (s == null) return null;
    if (s.locked == null) { fetchHeld(); return null; }   // dealt before this seat was claimed: the service sends it now
    try {
      Hands.Card c = Hands.unlock(sk, s, Hands.context(g.hiddenModule(), game, k, Game.hiddenSeat(side)));
      o = new String[] { c.card, c.salt }; open.put(at(pile, k), o); return o;
    } catch (java.security.GeneralSecurityException e) { LOG.warn("CCNue: hidden hands: card " + pile + k + " does not open: " + e.getMessage()); return null; }
  }

  private Hands.SeatKey keyOf(Identity id, String module, String game) { return Hands.seatKey(id.secret(Hands.VERSION), module, game); }

  private void claim(String module, Side me) {
    claiming = true; final String hg = gid, tg = tgid;
    new Thread(() -> {
      String refused = null; Map<Character, Hands.SeatKey> got = new HashMap<>(); Map<Character, List<Hands.Slot>> held = new HashMap<>();
      AccountIdentity ai = AccountIdentity.get();
      List<Identity> ids = new ArrayList<>(); ids.add(ai.current()); if (ai.current() != ai.local()) ids.add(ai.local()); else if (ai.account() != null) ids.add(ai.account());
      for (char pile : new char[] { 'H', 'T' }) {
        String game = pile == 'T' ? tg : hg; if (game == null) continue;
        for (Identity id : ids) {   // the identity the seat was claimed with (signing in mid-game changes the current one)
          Hands.SeatKey sk = keyOf(id, module, game);
          try {
            HandService.Claim c = HandService.claim(game, Game.hiddenSeat(me), sk);
            if (!Hands.claimSigned(module, game, c.seat, c.pub, c.sig)) { refused = "the service's answer does not check out"; continue; }
            got.put(pile, sk); held.put(pile, c.held); refused = null; break;
          } catch (ccue.vassal.DiceService.Refused e) { refused = e.status == 409 ? "taken" : e.getMessage(); }
          catch (Exception e) { refused = null; LOG.info("CCNue: hidden hands: claim not made now (" + e + ")"); break; }
        }
        if (refused != null) break;
      }
      final String why = refused;
      SwingUtilities.invokeLater(() -> {
        claiming = false;
        if (!hg.equals(gid) || me != side) return;
        keys.putAll(got);
        for (Map.Entry<Character, List<Hands.Slot>> e : held.entrySet()) openHeld(e.getKey(), e.getValue());
        if (why != null) { claimRefused = why; m.panelFlash(ccnue.ui.I18n.t("ui.hidden.claimRefused")); }
        if (!got.isEmpty()) refresh();
      });
    }, "ccnue-hands-claim").start();
  }
  private void openHeld(char pile, List<Hands.Slot> held) {
    Hands.SeatKey sk = keys.get(pile); String game = gameOf(pile); if (sk == null || game == null) return;
    for (Hands.Slot s : held) if (s.locked != null && !open.containsKey(at(pile, s.k))) {
      try { Hands.Card c = Hands.unlock(sk, s, Hands.context(Fair.SERVICE_MODULE, game, s.k, Game.hiddenSeat(side))); open.put(at(pile, s.k), new String[] { c.card, c.salt }); }
      catch (java.security.GeneralSecurityException e) { LOG.warn("CCNue: hidden hands: held card " + pile + s.k + " does not open"); }
    }
  }
  private void fetchHeld() {
    if (fetching || keys.isEmpty()) return;
    fetching = true; final String hg = gid, tg = tgid; final Side me = side;
    new Thread(() -> {
      Map<Character, List<Hands.Slot>> got = new HashMap<>();
      try {
        got.put('H', HandService.held(hg, Game.hiddenSeat(me)));
        if (tg != null) got.put('T', HandService.held(tg, Game.hiddenSeat(me)));
      } catch (Exception e) { LOG.info("CCNue: hidden hands: cards not fetched (" + e + ")"); }
      SwingUtilities.invokeLater(() -> { fetching = false; if (hg.equals(gid) && me == side && !got.isEmpty()) { for (Map.Entry<Character, List<Hands.Slot>> e : got.entrySet()) openHeld(e.getKey(), e.getValue()); refresh(); } });
    }, "ccnue-hands-held").start();
  }
  /** The game is over: this seat votes to publish every card; once both have, every card is shown here too. */
  private void finish(Side me) {
    finishing = true; final Map<Character, Hands.SeatKey> ks = new HashMap<>(keys); final String hg = gid, tg = tgid;
    new Thread(() -> {
      Map<String, String[]> all = new HashMap<>(); boolean ok = true;
      try {
        for (char pile : new char[] { 'H', 'T' }) {
          String game = pile == 'T' ? tg : hg; if (game == null) continue;
          if (me != null && ks.get(pile) != null) HandService.finish(game, Game.hiddenSeat(me), ks.get(pile));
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
        published = true; if (m.game != null) m.game.hiddenView(this::opener, side, true);
        // every card recorded in the game itself (checked against the deal on both computers): saves, logs, films,
        // reports and exports of the finished game then show them without asking the service
        Game g = m.game;
        if (g != null && g.hiddenHands() && !g.hiddenPublished()) {
          Map<Character, Map<Integer, String[]>> cards = new TreeMap<>();
          for (Map.Entry<String, String[]> e : all.entrySet()) cards.computeIfAbsent(e.getKey().charAt(0), x -> new TreeMap<>()).put(Integer.parseInt(e.getKey().substring(2)), e.getValue());
          try { m.actLocal(new Action(Action.Type.SETTING, "ALL", HiddenHands.PUBLISH, HiddenHands.publishText(cards))); }
          catch (RuntimeException ex) { LOG.info("CCNue: hidden hands: published cards not recorded (" + ex + ")"); }
        }
        refresh();
      });
    }, "ccnue-hands-finish").start();
  }
  private void refresh() { if (m.panel != null) m.panel.refresh(); }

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
    if (pile == 'H' && !game.equals(gid)) { gid = game; side = m.handSide(); }
    if (pile == 'T' && !game.equals(tgid)) tgid = game;
    final String gameId = game;
    final int next = g.hiddenLastDeal(pile) + 1; final String hash = Fair.actionHash(a.core());
    m.serviceBusy = true; m.panelFlash(ccnue.ui.I18n.t("ui.module.serviceWaiting"));
    new Thread(() -> {
      Exception err = null;
      try {
        if (n instanceof HiddenHands.NeedDeal) {
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n;
          int last = lastDeal.getOrDefault(pile, 0);
          HandService.Deal d = HandService.deal(gameId, Math.max(next, last + 1), hash, Game.hiddenSeat(nd.side), nd.count);
          lastDeal.merge(pile, d.d, Math::max);
          a.withDeal(pile, HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          if (nd.side == side && keys.get(pile) != null) openHeld(pile, d.cards);
        } else if (n instanceof HiddenHands.NeedReveal) {
          HiddenHands.NeedReveal nr = (HiddenHands.NeedReveal) n;
          for (int i = 0; i < nr.ks.size(); i++) {
            int k = nr.ks.get(i);
            if (nr.owners.get(i) == side && opener(pile, k) != null) continue;   // (own: added below)
            Hands.Card c = HandService.reveal(gameId, k, hash, nr.reason);
            a.withReveal(pile, HiddenHands.revealText(c.k, c.card, c.salt));
          }
          HiddenHands.revealOwn(g, a, nr);
        } else if (n instanceof HiddenHands.NeedBack) {
          List<Hands.Card> back = new ArrayList<>(); StringBuilder ks = new StringBuilder();
          for (String[] c : ((HiddenHands.NeedBack) n).cards) { back.add(new Hands.Card(Integer.parseInt(c[0]), c[1], c[2])); if (ks.length() > 0) ks.append(','); ks.append(c[0]); }
          HandService.giveBack(gameId, hash, back);
          a.withBack(pile, ks.toString());
        }
      } catch (Exception e) { err = e; }
      final Exception fault = err;
      SwingUtilities.invokeLater(() -> {
        m.serviceBusy = false;
        if (fault != null) { LOG.warn("CCNue: hidden hands: " + n.getMessage() + " not done (" + fault + ")"); fail.accept(fault); return; }
        retry.run();
      });
    }, "ccnue-hands").start();
    return true;
  }
  /** The highest deal number the service gave this computer (numbers used by undone actions stay used). */
  private final Map<Character, Integer> lastDeal = new ConcurrentHashMap<>();
}
