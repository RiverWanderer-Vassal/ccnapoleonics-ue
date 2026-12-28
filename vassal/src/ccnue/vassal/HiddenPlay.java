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

  /** The game, side and service seats this computer holds now, and their keys (per pile and seat, "H:TOP": H the
   *  Command cards, T the Tactician cards, each its own service game; with six or eight players or a Grand Battle each
   *  commander is a seat of his own, "TOP_L"). */
  private String gid, tgid; private Side side; private Set<String> seats = Collections.emptySet();
  private final Map<String, Hands.SeatKey> keys = new ConcurrentHashMap<>();
  private static String ks(char pile, String seat) { return pile + ":" + seat; }
  private boolean keyed(char pile) { for (String x : seats) if (keys.containsKey(ks(pile, x))) return true; return false; }
  private boolean allKeyed(char pile) { for (String x : seats) if (!keys.containsKey(ks(pile, x))) return false; return true; }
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
    if (!ccnue.ui.ScenarioBrowser.HIDDEN_HANDS_OFFERED) return false;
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
    for (String x : HiddenHands.seats(HiddenHands.probeOf(sc, o))) seats.add(new HandService.Seat(x, HiddenHands.sideOf(x).name(), false));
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
  void attach(Game g, Set<String> mine) {
    if (g == null || !g.hiddenHands()) return;
    String id = g.hiddenGame(), tid = g.hiddenGame('T');
    Side me = mine.isEmpty() ? null : HiddenHands.sideOf(mine.iterator().next());
    if (!id.equals(gid) || me != side) { gid = id; tgid = tid; side = me; keys.clear(); open.clear(); published = false; claimRefused = null; }
    seats = Collections.unmodifiableSet(new LinkedHashSet<>(mine));
    g.hiddenView(this::opener, me, published);
    if (me != null && !claiming && claimRefused == null && (!allKeyed('H') || (tid != null && !allKeyed('T')))) claim(g.hiddenModule(), seats);
    if (!published && g.phase() == Game.Phase.OVER && !finishing) finish();
  }
  /** This computer's card k of a pile, opened with the seat's key (or published), or null. */
  String[] opener(char pile, int k) {
    String[] o = open.get(at(pile, k));
    if (o != null) return o;
    Game g = m.game; String game = gameOf(pile);
    if (g == null || game == null || !g.hiddenHands()) return null;
    String owner = g.hiddenOwner(pile, k);
    if (owner == null || !seats.contains(owner)) return null;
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

  private Hands.SeatKey keyOf(Identity id, String module, String game) { return Hands.seatKey(id.secret(Hands.VERSION), module, game); }

  private void claim(String module, Set<String> mine) {
    claiming = true; final String hg = gid, tg = tgid; final Side me = side; final Map<String, Hands.SeatKey> have = new HashMap<>(keys);
    new Thread(() -> {
      String refused = null; Map<String, Hands.SeatKey> got = new HashMap<>(); Map<String, List<Hands.Slot>> held = new HashMap<>();
      AccountIdentity ai = AccountIdentity.get();
      List<Identity> ids = new ArrayList<>(); ids.add(ai.current()); if (ai.current() != ai.local()) ids.add(ai.local()); else if (ai.account() != null) ids.add(ai.account());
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
            } catch (ccue.vassal.DiceService.Refused e) { refused = e.status == 409 ? "taken" : e.getMessage(); }
            catch (Exception e) { refused = null; LOG.info("CCNue: hidden hands: claim not made now (" + e + ")"); break outer; }
          }
          if (refused != null) break outer;
        }
      }
      final String why = refused;
      SwingUtilities.invokeLater(() -> {
        claiming = false;
        if (!hg.equals(gid) || me != side) return;
        keys.putAll(got);
        for (Map.Entry<String, List<Hands.Slot>> e : held.entrySet()) openHeld(e.getKey().charAt(0), e.getKey().substring(2), e.getValue());
        if (why != null) { claimRefused = why; m.panelFlash(ccnue.ui.I18n.t("ui.hidden.claimRefused")); }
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
    if (pile == 'H' && !game.equals(gid)) { gid = game; Set<String> mine = m.handSeats(); seats = Collections.unmodifiableSet(new LinkedHashSet<>(mine)); side = mine.isEmpty() ? null : HiddenHands.sideOf(mine.iterator().next()); }
    if (pile == 'T' && !game.equals(tgid)) tgid = game;
    final String gameId = game;
    final int next = g.hiddenLastDeal(pile) + 1; final String hash = Fair.actionHash(a.core());
    m.serviceBusy = true; m.waitKey = n instanceof HiddenHands.NeedDeal ? "Cards" : n instanceof HiddenHands.NeedBack ? "Shuffle" : "Moment"; m.panelFlash(m.waitWords());
    new Thread(() -> {
      Exception err = null;
      try {
        if (n instanceof HiddenHands.NeedDeal) {
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n;
          int last = lastDeal.getOrDefault(pile, 0);
          HandService.Deal d = HandService.deal(gameId, Math.max(next, last + 1), hash, nd.seat, nd.count);
          lastDeal.merge(pile, d.d, Math::max);
          a.withDeal(pile, HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          if (seats.contains(nd.seat)) openHeld(pile, nd.seat, d.cards);
        } else if (n instanceof HiddenHands.NeedReveal) {
          HiddenHands.NeedReveal nr = (HiddenHands.NeedReveal) n;
          for (int i = 0; i < nr.ks.size(); i++) {
            int k = nr.ks.get(i);
            if (seats.contains(nr.owners.get(i)) && opener(pile, k) != null) continue;   // (own: added below)
            Hands.Card c = HandService.reveal(gameId, k, hash, nr.reason);
            a.withReveal(pile, HiddenHands.revealText(c.k, c.card, c.salt));
          }
          HiddenHands.revealOwn(g, a, nr);
        } else if (n instanceof HiddenHands.NeedBack) {
          List<Hands.Card> back = new ArrayList<>(); StringBuilder ks = new StringBuilder();
          for (String[] c : ((HiddenHands.NeedBack) n).cards) { back.add(new Hands.Card(Integer.parseInt(c[0]), c[1], c[2])); if (ks.length() > 0) ks.append(','); ks.append(c[0]); }
          HandService.giveBack(gameId, hash, back);
          a.withBack(pile, ((HiddenHands.NeedBack) n).n, ks.toString());
        } else if (n instanceof HiddenHands.NeedHandOver) {   // a card this computer's seat hands to another seat of its side
          HiddenHands.NeedHandOver nh = (HiddenHands.NeedHandOver) n;
          if (!seats.contains(nh.from)) throw new IllegalStateException("card " + nh.k + " is not this computer's to hand on");
          String[] p = pass(gameId, nh.k, nh.to, hash);
          if (!nh.from.equals(p[1]) || !nh.to.equals(p[2])) throw new IllegalStateException("the service passed card " + nh.k + " from " + p[1] + " to " + p[2]);
          if (!Fair.serviceSigned(HiddenHands.passMessage(Fair.SERVICE_MODULE, gameId, hash, nh.from, nh.to, nh.k, p[3]), p[4])) throw new IllegalStateException("the service's pass does not check out");
          a.withHandOver(pile, HiddenHands.passText(nh.k, nh.to, p[3], p[4]));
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
  /** The service passes held card k to seat to (fairplay-service src/hands.js, POST /pass; not in core's HandService
   *  yet, a seeding candidate): {k, from, to, fp, sig}. The new seat's computer fetches it with its own key. */
  static String[] pass(String game, int k, String to, String actionHash) throws Exception {
    String body = "{\"k\":" + k + ",\"to\":\"" + to + "\",\"actionHash\":\"" + actionHash.toLowerCase() + "\"}";
    java.net.http.HttpResponse<String> res = PASS_HTTP.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(ccue.vassal.DiceService.url.replaceAll("/+$", "") + "/games/" + game + "/hands/pass"))
        .timeout(java.time.Duration.ofSeconds(10)).header("content-type", "application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
    String b = res.body();
    if (res.statusCode() != 200 && res.statusCode() != 201) throw new ccue.vassal.DiceService.Refused(res.statusCode(), field(b, "error"));
    return new String[] { field(b, "k"), field(b, "from"), field(b, "to"), field(b, "fp"), field(b, "sig") };
  }
  private static final java.net.http.HttpClient PASS_HTTP = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build();
  static String field(String json, String name) {
    java.util.regex.Matcher x = java.util.regex.Pattern.compile("\"" + name + "\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|(-?\\d+))").matcher(json == null ? "" : json);
    if (!x.find()) return json == null ? "" : name.equals("error") ? json : "";
    return x.group(2) != null ? x.group(2) : x.group(3);
  }
  /** The highest deal number the service gave this computer (numbers used by undone actions stay used). */
  private final Map<Character, Integer> lastDeal = new ConcurrentHashMap<>();
}
