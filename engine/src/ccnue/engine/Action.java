// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * One player input. Encoded as {@code TYPE|arg|arg...|~r1,r2,...} where the optional {@code ~} part carries the
 * random numbers (dice faces, card draws) the originating client generated, so every client and every replay
 * reaches the same state. Games started from 0.1.20 carry a seed instead ({@code |~S<prov>:<seed>[:<proof>]}): every
 * random number of the action is drawn from it, and its provenance says who made it (L: this client alone, P: both
 * players' clients together, S: the dice service), so a roll can be shown as secured or not.
 */
public final class Action {
  public enum Type {
    PLAY_CARD, ORDER, UNORDER, ORDER_SECTION, ORDERS_DONE,
    MOVE, MOVES_DONE,
    ATTACK, COMBAT_DONE,
    RESPOND, IGNORE_FLAGS, RETREAT, LEADER_RETREAT, ADVANCE, DECLINE, BONUS_ATTACK,
    CHOOSE_CARD, SELECT_PIECE, SELECT_HEX, ASSIGN,
    OVERRIDE, CONCEDE,
    SETTING   // a player's standing choice made outside a decision, e.g. SETTING|BOTTOM|FS_ASK (ask about First Strike again)
  }

  public final Type type;
  public final List<String> args;
  final List<Integer> rolls;        // recorded randomness
  int rollCursor;
  /** The action's random seed (hex), its provenance (L, P, S) and proof (P: the requester's value, the responder's chain link, its commitment). */
  String seed, proof; char prov;
  /** This application drew random numbers (from the seed). */
  boolean drew;
  private ccue.engine.Draws draws;
  /** Hidden hands (HiddenHands): for each pile (H the Command cards, T the Tactician cards) the service's deals made for
   *  this action ("d!seat!slots!sig"), the hidden cards it reveals ("k!card!salt") and the played cards it gave back to
   *  the service's deck for a reshuffle ("k,k,.."). Carried after the seed as {@code |~HD..}, {@code |~HR..},
   *  {@code |~HB..} (and {@code |~TD..} ...); not part of core(), which the deals are bound to. */
  final TreeMap<Character, List<String>> hdeals = new TreeMap<>(), hreveals = new TreeMap<>(), hgives = new TreeMap<>();
  final TreeMap<Character, List<String>> hback = new TreeMap<>();   // (one list per reshuffle the action makes, in order)
  /** Not sent: the place in the game the parts above were asked for (HiddenHands.askAgain). */
  transient String askedAt;
  /** The piles' tags, in the order their parts are written. */
  static final char[] PILES = { 'H', 'T' };

  public Action(Type t, String... a) { type = t; args = new ArrayList<>(Arrays.asList(a)); rolls = new ArrayList<>(); }
  private Action(Type t, List<String> a, List<Integer> r) { type = t; args = a; rolls = r; }

  public String arg(int i) { return i < args.size() ? args.get(i) : null; }
  public int intArg(int i) { return Integer.parseInt(args.get(i)); }

  public String encode() {
    String w = ccue.engine.Wire.encode(type.name(), args, rolls, seed, prov, proof);
    if (!hiddenParts()) return w;
    StringBuilder b = new StringBuilder(w);
    for (char p : PILES) {
      for (String d : hdeals.getOrDefault(p, Collections.emptyList())) b.append("|~").append(p).append('D').append(d);
      for (String r : hreveals.getOrDefault(p, Collections.emptyList())) b.append("|~").append(p).append('R').append(r);
      for (String x : hback.getOrDefault(p, Collections.emptyList())) b.append("|~").append(p).append('B').append(x);
      for (String x : hgives.getOrDefault(p, Collections.emptyList())) b.append("|~").append(p).append('G').append(x);
    }
    return b.toString();
  }
  /** Hidden hands: this action carries deals, reveals or cards given back. */
  public boolean hiddenParts() { return !hdeals.isEmpty() || !hreveals.isEmpty() || !hback.isEmpty() || !hgives.isEmpty(); }
  /** Hidden hands: a Command card play whose only hidden part is the played card itself shown (card and salt): Back may
   *  take it back, and the card goes back into the hand, hidden again (core v0.237.0; Mark, 1 Jan 2027, 12:01: "a played
   *  card is revealed. However, that should not stop the card from being taken back to hand and hidden again!"). A play
   *  that also deals, gives back or hands on a card is not this. */
  public boolean onlyPlayedCardShown() {
    if (type != Type.PLAY_CARD || args.isEmpty() || !hdeals.isEmpty() || !hback.isEmpty() || !hgives.isEmpty() || hreveals.isEmpty()) return false;
    for (Map.Entry<Character, List<String>> e : hreveals.entrySet()) {
      if (e.getKey() != 'H' || e.getValue().size() != 1) return false;
      String[] f = e.getValue().get(0).split("!", 3);
      if (f.length != 3 || !f[1].equals(arg(0))) return false;
    }
    return true;
  }
  public List<String> hiddenDeals() { return hiddenDeals('H'); }
  public List<String> hiddenReveals() { return hiddenReveals('H'); }
  public String hiddenBack() { return hiddenBack('H'); }
  public List<String> hiddenDeals(char pile) { return Collections.unmodifiableList(hdeals.getOrDefault(pile, Collections.emptyList())); }
  public List<String> hiddenReveals(char pile) { return Collections.unmodifiableList(hreveals.getOrDefault(pile, Collections.emptyList())); }
  public String hiddenBack(char pile) { List<String> l = hback.get(pile); return l == null || l.isEmpty() ? null : l.get(0); }
  /** Every reshuffle's cards given back, in the order the action reshuffles. */
  public List<String> hiddenBacks(char pile) { return Collections.unmodifiableList(hback.getOrDefault(pile, Collections.emptyList())); }
  /** Hidden cards handed to another seat of the side: "k!seat!locked copy". */
  public List<String> hiddenHandOvers(char pile) { return Collections.unmodifiableList(hgives.getOrDefault(pile, Collections.emptyList())); }
  public Action withHandOver(char pile, String x) { List<String> l = hgives.computeIfAbsent(pile, z -> new ArrayList<>()); if (!l.contains(x)) l.add(x); return this; }
  /** Adds a deal the service made for this action (HiddenHands.dealText). */
  public Action withDeal(String d) { return withDeal('H', d); }
  public Action withDeal(char pile, String d) { hdeals.computeIfAbsent(pile, x -> new ArrayList<>()).add(d); return this; }
  /** Adds a revealed hidden card (HiddenHands.revealText). */
  public Action withReveal(String r) { return withReveal('H', r); }
  public Action withReveal(char pile, String r) { List<String> l = hreveals.computeIfAbsent(pile, x -> new ArrayList<>()); if (!l.contains(r)) l.add(r); return this; }
  /** Records the cards given back to the service's deck (their k, comma-separated). */
  public Action withBack(String ks) { return withBack('H', ks); }
  public Action withBack(char pile, String ks) { hback.computeIfAbsent(pile, z -> new ArrayList<>()).add(ks); return this; }
  /** The cards given back at the action's n-th reshuffle of a pile (from 0); any later ones are dropped (worked out again). */
  public Action withBack(char pile, int n, String ks) { List<String> l = hback.computeIfAbsent(pile, z -> new ArrayList<>()); while (l.size() > n) l.remove(l.size() - 1); l.add(ks); return this; }
  /** The action itself, without its randomness (what a secure seed is bound to). */
  public String core() { return ccue.engine.Wire.core(type.name(), args); }
  public String seed() { return seed; }
  public char provenance() { return prov; }
  public String proof() { return proof; }
  /** Attach a seed made outside the engine (both clients together, or the service). */
  public Action withSeed(char prov, String seed, String proof) { this.prov = prov; this.seed = seed; this.proof = proof; draws = null; return this; }
  /** The service's attempt number for this action number (2 or more: a re-roll after an undo), or 1. */
  public int attempt() { return 1; }
  /** The dice service's number for this action (its proof is "n:signature"), or 0. */
  public int serviceN() { return ccue.engine.Wire.serviceN(prov, proof); }
  /** Secured: made by both clients together or by the service (and checked when applied). */
  public boolean secured() { return seed != null && (prov == 'P' || prov == 'S'); }

  void resetDraws() { rollCursor = 0; draws = null; drew = false; }
  /** The next random number below n from the seed (core's Draws: SHA-256 in counter mode, without bias). */
  int next(int n) { if (draws == null) draws = new ccue.engine.Draws(seed); return draws.next(n); }
  public static Action decode(String s) {
    Action h = new Action(Type.CONCEDE);   // (holds the hidden parts while the rest is read)
    int at = -1;
    for (char p : PILES) { int i = s.indexOf("|~" + p); if (i >= 0 && i + 3 < s.length() && "DRBG".indexOf(s.charAt(i + 3)) >= 0 && (at < 0 || i < at)) at = i; }
    if (at >= 0) {   // hidden hands' parts come last
      for (String p : s.substring(at + 1).split("\\|")) {
        if (p.length() < 3 || p.charAt(0) != '~' || new String(PILES).indexOf(p.charAt(1)) < 0) throw new IllegalArgumentException("bad action: " + s);
        char pile = p.charAt(1); String v = p.substring(3);
        switch (p.charAt(2)) {
          case 'D': h.withDeal(pile, v); break;
          case 'R': h.withReveal(pile, v); break;
          case 'B': h.withBack(pile, v); break;
          case 'G': h.withHandOver(pile, v); break;
          default: throw new IllegalArgumentException("bad action: " + s);
        }
      }
      s = s.substring(0, at);
    }
    ccue.engine.Wire.Parts w = ccue.engine.Wire.decode(s);
    Action x = new Action(Type.valueOf(w.type), w.args, w.rolls);
    if (w.seed != null) x.withSeed(w.prov, w.seed, w.proof);
    x.hdeals.putAll(h.hdeals); x.hreveals.putAll(h.hreveals); for (Map.Entry<Character, List<String>> e : h.hback.entrySet()) x.hback.put(e.getKey(), new ArrayList<>(e.getValue())); x.hgives.putAll(h.hgives);
    return x;
  }
  /** A copy without recorded randomness (for re-validation). */
  public Action fresh() { return new Action(type, new ArrayList<>(args), new ArrayList<>()); }   // (no seed either)
  @Override public String toString() { return encode(); }
}
