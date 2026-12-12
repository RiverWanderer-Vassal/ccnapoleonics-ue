// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Inspired Tacticians v6 (game option IT6): Mark's unofficial expansion for CCN (game-only; never "fan"). Source: the v6
 * knowledge export (4 Nov 2026), project doc claude/ccn-ue-inspired-tacticians.md.
 *
 * <p>Selected leaders are Leaders of Honor (scenario lines "honor: SIDE Name [replaces=Other]"), each with a two-sided
 * Personality card (Front / Fatigued). All costs are Tactician cards (discard one):
 * <ul>
 * <li><b>Inspired Action</b>: a Take Command card issued to the leader: pay a Tactician card (the ordered units may also
 *   perform the card's action up to the cap, fixed now; one free Signature Action this turn) or spend nothing and draw a
 *   Tactician card at the end of the turn. Fatigued: cap one lower.</li>
 * <li><b>Signature Action</b> (discard; the free one after a paid Inspired Action), <b>Coup de Main</b> (free, then flip;
 *   once a battle, again under Death or Glory), <b>Leader Bonus Orders</b> (discard), <b>Reposition</b> (end of turn,
 *   Front only, free): together at most one a leader a turn.</li>
 * <li><b>Lucky Generals</b> (Front): his 1-die casualty check becomes a 2-dice check, then flip; not in the battle where
 *   he fell.</li>
 * <li><b>Death or Glory</b> (Fatigued, own turn): discard a Tactician card: Front again, its actions free this turn
 *   (still one a turn), the card discarded at the end of the turn.</li>
 * <li><b>Recover</b>: Élan (each side) and Capable Tactician may flip a Fatigued card instead of their Tactician card.</li>
 * </ul>
 * Options: IT6_TUCK (a Tactician card dealt face down under each Leader of Honor, usable only for his costs) and
 * IT6_SECREC (any end-of-turn Tactician draw may be forgone to Recover). Scenario rules for the expansion: "itrule:
 * marchsquare squareflag" (EPIC21 taster: infantry may leave square with a March Move; infantry in square ignore 1 more
 * flag against cavalry). The roster below has all 46 Personality cards; "honor: SIDE Name offboard" starts a Leader of
 * Honor off the board (GX01 Barclay, see Community.honorRemoved). Not yet: private Tactician hands (Epic and Grand
 * Battles with 4 to 8 players), Sharpe's own rules.
 */
final class Inspired {
  private Inspired() {}

  static final String OPT = "IT6", TUCK = "IT6_TUCK", SEC_RECOVER = "IT6_SECREC";

  /** A Personality card as printed. */
  static final class Profile {
    final String name; final Card inspired; final int cap; final Tactician sig, coup; final boolean sigAdj, coupAdj; final String fell;
    Profile(String n, Card i, int c, Tactician s, boolean sa, Tactician co, boolean ca, String fell) { name = n; inspired = i; cap = c; sig = s; sigAdj = sa; coup = co; coupAdj = ca; this.fell = fell; }
  }
  static final Map<String, Profile> ROSTER = new LinkedHashMap<>();
  /** Other spellings of a Leader of Honor's name in the scenarios (the card's name is the key). */
  static final Map<String, String> ALIAS = new HashMap<>();
  static {
    String[][] a = { { "Wellington", "Wellesley" }, { "Archduke Charles", "Charles" }, { "Eugene", "Eugène" }, { "Eugène de Beauharnais", "Eugène" },
      { "Massena", "Masséna" }, { "Blucher", "Blücher" }, { "Bulow", "Bülow" }, { "d'Erlon", "d’Erlon" }, { "D'Erlon", "d’Erlon" }, { "Drouet d'Erlon", "d’Erlon" },
      { "Saint-Cyr", "St Cyr" }, { "St. Cyr", "St Cyr" }, { "Gouvion Saint-Cyr", "St Cyr" }, { "Ostermann-Tolstoi", "Ostermann" }, { "Ostermann-Tolstoy", "Ostermann" }, { "Tolstoi", "Ostermann" }, { "Tolstoy", "Ostermann" },
      { "Raevski", "Raevsky" }, { "Rayevsky", "Raevsky" }, { "Davoût", "Davout" }, { "Barclay de Tolly", "Barclay" }, { "La Romana", "Romana" },
      { "Napoleon I", "Napoleon" }, { "Lord Uxbridge", "Uxbridge" }, { "St-Cyr", "St Cyr" } };
    for (String[] x : a) ALIAS.put(x[0], x[1]);
  }
  /** The roster name for a scenario leader's name (or itself). */
  static String canon(String n) { return n == null ? null : ALIAS.getOrDefault(n, n); }
  static void p(String n, Card i, int c, Tactician s, boolean sa, Tactician co, boolean ca, String fell) { ROSTER.put(n, new Profile(n, i, c, s, sa, co, ca, fell)); }
  static {
    // the full v6 roster (inspired-tacticians repo, docs/v6-knowledge-export.md section 8; 6 Nov 2026): name, Inspired
    // Action card, Front cap, Signature Action (and whether it may go on an adjacent unit), Coup de Main (adjacent),
    // the battle where he fell (no Lucky Generals there)
    p("Charles", Card.RALLY, 4, Tactician.BATTLE_BACK_BONUS, true, Tactician.LEADER_ORDERS_FALL_BACK, false, null);   // Austrian
    p("Alten", Card.RALLY, 2, Tactician.LIGHT_INFANTRY_SKIRMISH, true, Tactician.HASTY_SQUARE, true, null);   // British
    p("Craufurd", Card.FORCE_MARCH, 4, Tactician.LIGHT_INFANTRY_SKIRMISH, true, Tactician.SAPPERS, true, "Ciudad Rodrigo");   // British
    p("Hill", Card.FORCE_MARCH, 3, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.CALL_FORWARD_RESERVES, false, null);   // British
    p("Picton", Card.GIVE_THEM_COLD_STEEL, 3, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.INSPIRED_INFANTRY_LEADER, false, "Waterloo");   // British
    p("Ponsonby", Card.CAVALRY_CHARGE, 2, Tactician.CAVALRY_LEADER, false, Tactician.BREAK_THE_SQUARE, true, "Waterloo");   // British
    p("Sharpe", Card.FIRE_AND_HOLD, 2, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.LEADER_ORDERS_FALL_BACK, false, null);   // British
    p("Somerset", Card.CAVALRY_CHARGE, 2, Tactician.CAVALRY_FORWARD, true, Tactician.LEADER_UNIT_REFORM, false, null);   // British
    p("Uxbridge", Card.CAVALRY_CHARGE, 3, Tactician.CAVALRY_LEADER, false, Tactician.CHARGE_IF_CHARGED, true, null);   // British
    p("Wellesley", Card.FIRE_AND_HOLD, 4, Tactician.BATTLE_BACK_BONUS, true, Tactician.CALL_FORWARD_RESERVES, false, null);   // British
    p("Augereau", Card.BAYONET_CHARGE, 2, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.INSPIRED_INFANTRY_LEADER, false, null);   // French
    p("Davout", Card.FORCE_MARCH, 5, Tactician.BATTLE_BACK_BONUS, true, Tactician.CALL_FORWARD_RESERVES, false, null);   // French
    p("Eugène", Card.BAYONET_CHARGE, 2, Tactician.CAVALRY_FORWARD, true, Tactician.HOLD_THE_LINE_LEADER, false, null);   // French
    p("Foy", Card.ELAN, 2, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.HOLD_THE_LINE_LEADER, false, null);   // French
    p("Junot", Card.FIRE_AND_HOLD, 2, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.INSPIRED_INFANTRY_LEADER, false, null);   // French
    p("Kellermann", Card.CAVALRY_CHARGE, 3, Tactician.CAVALRY_FORWARD, true, Tactician.BREAK_THE_SQUARE, true, null);   // French
    p("Lannes", Card.BAYONET_CHARGE, 4, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.INSPIRED_INFANTRY_LEADER, false, "Aspern-Essling");   // French
    p("Lasalle", Card.CAVALRY_CHARGE, 3, Tactician.CAVALRY_FORWARD, true, Tactician.CHARGE_IF_CHARGED, true, "Wagram");   // French
    p("Marmont", Card.BOMBARD, 2, Tactician.ARTILLERY_REPOSITION, true, Tactician.LEADER_UNIT_REFORM, false, null);   // French
    p("Masséna", Card.ELAN, 4, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.HOLD_THE_LINE_LEADER, false, null);   // French
    p("Mortier", Card.RALLY, 2, Tactician.ARTILLERY_COMBAT_BONUS, true, Tactician.SAPPERS, true, null);   // French
    p("Murat", Card.CAVALRY_CHARGE, 4, Tactician.CAVALRY_LEADER, false, Tactician.CHARGE_IF_CHARGED, true, null);   // French
    p("Napoleon", Card.LA_GRANDE_MANOEUVRE, 5, Tactician.ARTILLERY_COMBAT_BONUS, true, Tactician.FIRST_STRIKE, true, null);   // French
    p("Ney", Card.BAYONET_CHARGE, 4, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.LEADER_UNIT_REFORM, false, null);   // French
    p("Oudinot", Card.ELAN, 2, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.INSPIRED_INFANTRY_LEADER, false, null);   // French
    p("Poniatowski", Card.ELAN, 2, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.SAPPERS, true, "Leipzig");   // French
    p("Reille", Card.FIRE_AND_HOLD, 2, Tactician.INFANTRY_RANGED_LEADER, false, Tactician.SAPPERS, true, null);   // French
    p("Soult", Card.ELAN, 3, Tactician.ARTILLERY_COMBAT_BONUS, true, Tactician.CALL_FORWARD_RESERVES, false, null);   // French
    p("St Cyr", Card.LA_GRANDE_MANOEUVRE, 2, Tactician.ARTILLERY_REPOSITION, true, Tactician.HOLD_THE_LINE_LEADER, false, null);   // French
    p("Suchet", Card.RALLY, 3, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.SAPPERS, true, null);   // French
    p("Vandamme", Card.BAYONET_CHARGE, 3, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.INSPIRED_INFANTRY_LEADER, false, null);   // French
    p("Victor", Card.FIRE_AND_HOLD, 3, Tactician.ARTILLERY_REPOSITION, true, Tactician.HOLD_THE_LINE_LEADER, false, null);   // French
    p("d’Erlon", Card.BAYONET_CHARGE, 2, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.SAPPERS, true, null);   // French
    p("Blücher", Card.ELAN, 4, Tactician.CAVALRY_FORWARD, true, Tactician.LEADER_UNIT_REFORM, false, null);   // Prussian
    p("Bülow", Card.BAYONET_CHARGE, 2, Tactician.LOOP_HOLE_BUILDINGS, true, Tactician.SAPPERS, true, null);   // Prussian
    p("Bagration", Card.ELAN, 4, Tactician.BATTLE_BACK_BONUS, true, Tactician.INSPIRED_INFANTRY_LEADER, false, "Borodino");   // Russian
    p("Barclay", Card.LA_GRANDE_MANOEUVRE, 3, Tactician.LIGHT_INFANTRY_SKIRMISH, true, Tactician.LEADER_ORDERS_FALL_BACK, false, null);   // Russian
    p("Chichagov", Card.FIRE_AND_HOLD, 2, Tactician.BATTLE_BACK_BONUS, true, Tactician.HOLD_THE_LINE_LEADER, false, null);   // Russian
    p("Dokhturov", Card.FIRE_AND_HOLD, 3, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.HASTY_SQUARE, true, null);   // Russian
    p("Langeron", Card.BAYONET_CHARGE, 2, Tactician.LOOP_HOLE_BUILDINGS, true, Tactician.HOLD_THE_LINE_LEADER, false, null);   // Russian
    p("Miloradovich", Card.ELAN, 2, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.LEADER_UNIT_REFORM, false, null);   // Russian
    p("Ostermann", Card.RALLY, 2, Tactician.INFANTRY_RANGED_LEADER, false, Tactician.HOLD_THE_LINE_LEADER, false, null);   // Russian
    p("Raevsky", Card.BOMBARD, 3, Tactician.ARTILLERY_COMBAT_BONUS, true, Tactician.HOLD_THE_LINE_LEADER, false, null);   // Russian
    p("Tuchkov", Card.BAYONET_CHARGE, 2, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.CALL_FORWARD_RESERVES, false, "Borodino");   // Russian
    p("Wittgenstein", Card.FORCE_MARCH, 3, Tactician.INFANTRY_MELEE_LEADER, false, Tactician.SAPPERS, true, null);   // Russian
    p("Romana", Card.RALLY, 2, Tactician.INFANTRY_FORWARD_LEADER, false, Tactician.LEADER_ORDERS_FALL_BACK, false, null);   // Spanish
  }

  /** A Personality card in play. */
  static final class Honor {
    final int leader; final Side side; final String name;
    boolean fatigued, discarded, coupUsed, sigUsed, freeSig, pendingDraw, dog, recovered, inspiredDone;
    int cap = -1; Card inspired; Tactician tucked;
    /** GX01 (Mark's notes): once in the battle he may flip his card, Front to Fatigued, for a free Infantry Forward Leader
     *  as his Signature Action (honor line "flipifl"); flipUsed once done. */
    boolean flipIfl, flipUsed;
    Honor(int leader, Side side, String name) { this.leader = leader; this.side = side; this.name = name; }
    Honor copy() {
      Honor h = new Honor(leader, side, name); h.flipIfl = flipIfl; h.flipUsed = flipUsed;
      h.fatigued = fatigued; h.discarded = discarded; h.coupUsed = coupUsed; h.sigUsed = sigUsed; h.freeSig = freeSig; h.pendingDraw = pendingDraw;
      h.dog = dog; h.recovered = recovered; h.inspiredDone = inspiredDone; h.cap = cap; h.inspired = inspired; h.tucked = tucked;
      return h;
    }
    Profile profile() { return ROSTER.get(name); }
    /** Front up (or played face up by Death or Glory this turn). */
    boolean front() { return !fatigued || dog; }
  }

  /** Playtest counts per side (Mark: logging wanted from playtests). */
  static final String[] STATS = { "turns", "emptyHandTurns", "inspiredPaid", "inspiredUnpaid", "signatureActions", "coupsDeMain",
    "leaderBonusOrders", "repositions", "luckyGenerals", "deathOrGlory", "recovers", "tuckedUsed", "flips" };
  static final int TURNS = 0, EMPTY = 1, PAID = 2, UNPAID = 3, SIGS = 4, COUPS = 5, LBO = 6, REPO = 7, LUCKY = 8, DOG = 9, RECOVERS = 10, TUCKED = 11, FLIPS = 12;

  static final class State {
    final LinkedHashMap<Integer, Honor> honors = new LinkedHashMap<>();
    final EnumMap<Side, int[]> stats = new EnumMap<>(Side.class);
    final EnumMap<Side, Integer> skip = new EnumMap<>(Side.class);
    boolean afterDone, endAsked; Integer lucky;
    State() { for (Side s : Side.values()) { stats.put(s, new int[STATS.length]); skip.put(s, 0); } }
    State copy() {
      State c = new State();
      for (Map.Entry<Integer, Honor> e : honors.entrySet()) c.honors.put(e.getKey(), e.getValue().copy());
      for (Side s : Side.values()) { c.stats.put(s, stats.get(s).clone()); c.skip.put(s, skip.get(s)); }
      c.afterDone = afterDone; c.endAsked = endAsked; c.lucky = lucky;
      return c;
    }
  }

  static boolean on(Game g) { return g.it != null; }
  static void stat(Game g, Side s, int i) { g.it.stats.get(s)[i]++; }

  /** The Personality card of this leader, if it is in play. */
  static Honor honor(Game g, Piece l) {
    if (g.it == null || l == null || !l.isLeader() || l.gone || l.hex == null) return null;   // off the board: not yet in play (GX01 Barclay)
    Honor h = g.it.honors.get(l.id);
    return h == null || h.discarded ? null : h;
  }
  static List<Honor> active(Game g, Side s) {
    List<Honor> l = new ArrayList<>();
    if (g.it == null) return l;
    for (Honor h : g.it.honors.values()) if (h.side == s && !h.discarded && !g.piece(h.leader).gone && g.piece(h.leader).hex != null) l.add(h);
    return l;
  }

  // ------------------------------------------------------------------ set-up

  /** Before the battle (preview and start): leader blocks replaced by the Leaders of Honor ("replaces=Guiton"). */
  static void rename(Game g, Collection<String> opts) {
    if (!opts.contains(OPT)) return;
    for (String[] h : g.scenario.honors) {
      if (h[2] == null) continue;
      Side s = Side.valueOf(h[0]);
      for (Piece p : g.pieces) if (p.isLeader() && p.side == s && h[2].equals(p.name)) p.name = h[1];
    }
  }
  /** At the start: the Personality cards (Front up), and the tucked cards when that option is on. */
  static void setup(Game g) {
    if (!g.option(OPT) || g.scenario.honors.isEmpty() || !g.gmtDeck() || g.privateTac()) return;
    g.it = new State();
    for (String[] h : g.scenario.honors) {
      Side s = Side.valueOf(h[0]);
      Piece l = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == s && h[1].equals(p.name)) l = p;
      if (l == null && h.length > 3 && "offboard".equals(h[3]) && ROSTER.containsKey(canon(h[1]))) {   // starts off the board (GX01 Barclay)
        int id = 0; for (Piece p : g.pieces) id = Math.max(id, p.id);
        l = new Piece(id + 1, s, g.scenario.sideNation.get(s), null, h[1], null); l.reserve = "honor";
        g.pieces.add(l); g.log("log.honorOffboard", Msg.p(l));
      }
      if (l == null || !ROSTER.containsKey(canon(h[1]))) continue;
      Honor x = new Honor(l.id, s, canon(h[1]));
      x.flipIfl = h.length > 4 && "flipifl".equals(h[4]);
      g.it.honors.put(l.id, x);
      g.log("log.it.honor", s, Msg.p(l));
    }
    if (g.option(TUCK)) for (Honor x : g.it.honors.values()) {
      if (g.tacDeck.isEmpty()) { g.tacDeck.addAll(g.tacDiscard); g.tacDiscard.clear(); }
      if (g.tacDeck.isEmpty()) break;
      x.tucked = g.tacDeck.remove(g.rand(g.tacDeck.size()));
      g.log("log.it.tucked", x.side, Msg.p(g.piece(x.leader)));
    }
  }
  /** Scenario rules of the expansion (EPIC21 taster), only with the option. */
  static boolean rule(Game g, String r) { return g.it != null && g.scenario.itRules.contains(r); }
  static boolean marchSquare(Game g) { return rule(g, "marchsquare"); }
  /** EPIC21 taster: infantry in square ignore 1 additional flag when battled by cavalry (Combined Arms included). */
  static int squareFlag(Game g, Piece u, Piece by) { return (rule(g, "squareflag") || g.option(Community.SQUARES)) && u.inSquare() && u.arm() == Arm.INFANTRY && by != null && by.arm() == Arm.CAVALRY ? 1 : 0; }

  /** The start of a side's turn: per-turn state, and the playtest counts. */
  static void turnStart(Game g) {
    if (g.it == null) return;
    for (Honor h : g.it.honors.values()) { h.sigUsed = h.freeSig = h.pendingDraw = h.dog = h.recovered = h.inspiredDone = false; h.cap = -1; h.inspired = null; }
    g.it.afterDone = g.it.endAsked = false; g.it.lucky = null;
    for (Side s : Side.values()) g.it.skip.put(s, 0);
    stat(g, g.active, TURNS);
    if (g.tacHands.get(g.active).isEmpty()) stat(g, g.active, EMPTY);
  }

  // ------------------------------------------------------------------ paying

  /** The cards a side may pay a leader's cost with: its hand, and his tucked card. */
  static List<String> payOptions(Game g, Honor h) {
    List<String> l = new ArrayList<>();
    for (Tactician t : new LinkedHashSet<>(g.tacHands.get(h.side))) l.add("PAY:" + t.name());
    if (h.tucked != null) l.add("PAY:TUCKED");
    return l;
  }
  static boolean canPay(Game g, Honor h) { return !g.tacHands.get(h.side).isEmpty() || h.tucked != null; }
  static void pay(Game g, Honor h, String o) {
    if (o.equals("PAY:TUCKED")) { g.tacDiscard.add(h.tucked); h.tucked = null; stat(g, h.side, TUCKED); g.log("log.it.payTucked", h.side, Msg.p(g.piece(h.leader))); return; }
    Tactician t = Tactician.valueOf(o.substring(4));
    if (!g.removeTac(h.side, t, null)) throw g.err("err.notLegalNow");
    g.tacDiscard.add(t);
    g.log("log.it.pay", h.side, t, Msg.p(g.piece(h.leader)));
  }

  /** A cost, then what it buys. */
  static final class PayProc implements Game.Proc {
    final int leader; final String then; boolean done;
    PayProc(int leader, String then) { this.leader = leader; this.then = then; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Honor h = g.it.honors.get(leader);
      Decision d = g.dec(Kind.RESPOND, h.side, "prompt.it.pay", h.side, Msg.p(g.piece(leader)));
      d.options.addAll(payOptions(g, h));
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      Honor h = g.it.honors.get(leader);
      if (!payOptions(g, h).contains(a.arg(0))) return false;
      done = true;
      pay(g, h, a.arg(0));
      resolve(g, h, then);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { PayProc c = new PayProc(leader, then); c.done = done; return c; }
  }

  // ------------------------------------------------------------------ Inspired Action

  /** A Take Command card issued to a Leader of Honor: pay or draw, before any unit is ordered. */
  static void takeCommand(Game g, Piece l) {
    Honor h = honor(g, l);
    if (h == null || h.inspiredDone || h.profile() == null || h.recovered) return;
    g.push(new InspiredChoiceProc(h.leader));
  }
  /** Is a Leader of Honor's pay-or-draw choice waiting (ordering resumes after it)? */
  static boolean asking(Game g) { return !g.procs.isEmpty() && g.procs.peek() instanceof InspiredChoiceProc; }
  static final class InspiredChoiceProc implements Game.Proc {
    final int leader; boolean done;
    InspiredChoiceProc(int leader) { this.leader = leader; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Honor h = g.it.honors.get(leader);
      int cap = h.front() ? h.profile().cap : h.profile().cap - 1;
      Decision d = g.dec(Kind.RESPOND, h.side, "prompt.it.inspired", Msg.p(g.piece(leader)), h.profile().inspired, cap);
      d.options.addAll(payOptions(g, h)); d.options.add("UNPAID");
      d.pieces.add(leader);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      Honor h = g.it.honors.get(leader); String o = a.arg(0);
      if (!o.equals("UNPAID") && !payOptions(g, h).contains(o)) return false;
      done = true; h.inspiredDone = true;
      if (o.equals("UNPAID")) { h.pendingDraw = true; stat(g, h.side, UNPAID); g.log("log.it.unpaid", h.side, Msg.p(g.piece(leader))); }
      else {
        pay(g, h, o);
        h.cap = h.front() ? h.profile().cap : h.profile().cap - 1; h.inspired = h.profile().inspired;
        if (!h.sigUsed) h.freeSig = true;
        stat(g, h.side, PAID);
        g.log("log.it.paid", h.side, Msg.p(g.piece(leader)), h.inspired, h.cap);
      }
      Orders.orderDecision(g, null);   // back to ordering, as after any Take Command leader
      return true;
    }
    @Override public Game.Proc rebind(Game g) { InspiredChoiceProc c = new InspiredChoiceProc(leader); c.done = done; return c; }
  }

  /** The units the Take Command card ordered (not Leader Bonus Orders). */
  static boolean tcOrdered(Game g, Piece p) {
    if ((p.isLeader() && !leaderMoves(g, p)) || !p.ordered || p.extraOrder || p.gone || p.hex == null || p.side != g.active) return false;
    Card c = g.cardFor(p);
    return c != null && c.isTakeCommand();
  }
  /** La Grande Manoeuvre (Napoleon, St Cyr, Barclay): ordered Leaders may take its strategic move too. */
  static boolean leaderMoves(Game g, Piece p) { Honor h = null; for (Honor x : active(g, p.side)) if (x.inspired == Card.LA_GRANDE_MANOEUVRE && x.cap > 0) h = x; return h != null; }
  /** The Inspired Actions that give the ordered units a card's own action (as if that card had ordered them). */
  static boolean cardAction(Card c) {
    switch (c) { case CAVALRY_CHARGE: case GIVE_THEM_COLD_STEEL: case BAYONET_CHARGE: case FIRE_AND_HOLD: case FORCE_MARCH: case BOMBARD: case LA_GRANDE_MANOEUVRE: return true; default: return false; }
  }
  static boolean eligible(Game g, Card c, Piece p) {
    if (!tcOrdered(g, p)) return false;
    if (p.isLeader()) return c == Card.LA_GRANDE_MANOEUVRE;
    switch (c) {
      case CAVALRY_CHARGE: return p.arm() == Arm.CAVALRY;
      case GIVE_THEM_COLD_STEEL: return g.adjacentToEnemy(p.hex, p.side) && p.moved == 0;
      case FIRE_AND_HOLD: return Orders.tacticType(c, p) && !g.adjacentToEnemy(p.hex, p.side) && p.moved == 0;   // not adjacent to the enemy; may not move
      case BAYONET_CHARGE: case FORCE_MARCH: case BOMBARD: case LA_GRANDE_MANOEUVRE: return Orders.tacticType(c, p) && p.moved == 0;
      default: return true;
    }
  }

  /** After ordering: the paid Inspired Actions take effect (true when a procedure was pushed). */
  static boolean afterOrders(Game g) {
    if (g.it == null || g.it.afterDone) return false;
    g.it.afterDone = true;
    boolean any = false;
    for (Honor h : active(g, g.active)) if (h.cap > 0 && h.inspired != null) { g.push(new InspiredEffectProc(h.leader)); any = true; }
    return any;
  }
  static final class InspiredEffectProc implements Game.Proc {
    final int leader; int left = -1; boolean rolled, done; int[] symbols = new int[4];   // infantry, cavalry, artillery, flag
    InspiredEffectProc(int leader) { this.leader = leader; }
    Honor h(Game g) { return g.it.honors.get(leader); }
    List<Piece> candidates(Game g) {
      Honor h = h(g); List<Piece> l = new ArrayList<>();
      for (Piece p : g.own(h.side)) {
        if (!eligible(g, h.inspired, p)) continue;
        switch (h.inspired) {
          case CAVALRY_CHARGE: case GIVE_THEM_COLD_STEEL: case BAYONET_CHARGE: case FIRE_AND_HOLD: case FORCE_MARCH: case BOMBARD: case LA_GRANDE_MANOEUVRE:
            if (p.orderCard != h.inspired) l.add(p); break;
          case ELAN: if (!p.elanBonus && (symbols[3] > 0 || symbols[idx(p.arm())] > 0)) l.add(p); break;
          case RALLY: if (p.blocks < Tactics.restoreCap(g, p, true) && idx(p.arm()) < 3 && symbols[idx(p.arm())] > 0) l.add(p); break;
          default:
        }
      }
      return l;
    }
    static int idx(Arm a) { return a == Arm.INFANTRY ? 0 : a == Arm.CAVALRY ? 1 : a == Arm.ARTILLERY ? 2 : 3; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Honor h = h(g);
      if (left < 0) {
        left = h.cap;
        if (h.inspired == Card.ELAN || h.inspired == Card.RALLY) {   // dice: one per point of the cap
          List<Face> f = g.rollDice(h.cap);
          g.rolls.add(new Combat.Roll(h.side, Msg.of(h.inspired == Card.ELAN ? "roll.it.elan" : "roll.it.rally", Msg.p(g.piece(leader))), f, -1));
          for (Face x : f) switch (x) { case INFANTRY: symbols[0]++; break; case CAVALRY: symbols[1]++; break; case ARTILLERY: symbols[2]++; break; case FLAG: if (h.inspired == Card.ELAN) symbols[3]++; break; default: }
          g.log("log.it.roll", Msg.p(g.piece(leader)), h.inspired, Msg.dice(f));
          left = symbols[0] + symbols[1] + symbols[2] + symbols[3];
        }
      }
      List<Piece> c = left > 0 ? candidates(g) : Collections.emptyList();
      if (c.isEmpty()) { done = true; return null; }
      Decision d = g.dec(Kind.SELECT_PIECE, h.side, "prompt.it.effect." + h.inspired.name(), Msg.p(g.piece(leader)), left);
      for (Piece p : c) d.pieces.add(p.id);
      d.canDecline = true;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done) return false;
      if (a.type == Action.Type.DECLINE) { done = true; return true; }
      if (a.type != Action.Type.SELECT_PIECE) return false;
      Piece p = g.piece(a.intArg(0));
      if (p == null || !candidates(g).contains(p)) return false;
      Honor h = h(g);
      switch (h.inspired) {
        case CAVALRY_CHARGE: case GIVE_THEM_COLD_STEEL: case BAYONET_CHARGE: case FIRE_AND_HOLD: case FORCE_MARCH: case BOMBARD: case LA_GRANDE_MANOEUVRE:
          p.orderCard = h.inspired; break;
        case ELAN: { int i = idx(p.arm()); if (i < 3 && symbols[i] > 0) symbols[i]--; else symbols[3]--; p.elanBonus = true; break; }
        case RALLY: { symbols[idx(p.arm())]--; p.blocks++; break; }
        default:
      }
      left--;
      g.log("log.it.effect." + h.inspired.name(), Msg.p(p), Msg.p(g.piece(leader)));
      return true;
    }
    @Override public Game.Proc rebind(Game g) {
      InspiredEffectProc c = new InspiredEffectProc(leader); c.left = left; c.rolled = rolled; c.done = done; c.symbols = symbols.clone(); return c;
    }
  }

  // ------------------------------------------------------------------ Signature Actions, Coups de Main, and the rest

  /** May this leader take a Tactician-icon action now (one a turn; none after a Recover)? */
  static boolean ready(Honor h) { return !h.sigUsed && !h.recovered; }
  /** Units his card's action may be played on: his own unit, or (where the card says) an adjacent one too. */
  static List<Piece> targets(Game g, Honor h, Tactician t, boolean adj) {
    List<Piece> l = new ArrayList<>(); Piece ld = g.piece(h.leader);
    if (ld.hex == null) return l;
    Piece u = g.unitAt(ld.hex); if (u != null && u.side == h.side) l.add(u);
    if (adj) for (Hex n : g.board.neighbours(ld.hex)) { Piece v = g.unitAt(n); if (v != null && v.side == h.side) l.add(v); }
    return l;
  }
  /** Is the action affordable: free (the paid Inspired Action's, or Death or Glory) or a card to pay with? */
  static boolean affordable(Game g, Honor h) { return h.freeSig || h.dog || canPay(g, h); }

  /** The options a Tactician window adds for the side's Leaders of Honor ("LOH:KIND:leader[:CARD:piece]"). */
  static List<String> options(Game g, Side s, Tactics.Window w) {
    List<String> l = new ArrayList<>();
    if (g.it == null || s != g.active) return l;
    for (Honor h : active(g, s)) {
      Profile pr = h.profile(); if (pr == null) continue;
      Piece ld = g.piece(h.leader);
      if (ld.hex == null) continue;
      if (h.fatigued && !h.dog && canPay(g, h) && w == Tactics.Window.BEFORE_ORDERS) l.add("LOH:DOG:" + h.leader);   // alongside the Command card only (Mark, 4 Nov 2026)
      if (!ready(h)) continue;
      switch (w) {
        case BEFORE_ORDERS:
          if (affordable(g, h)) {
            if (Tactics.bonusOrderable(g, ld)) l.add("LOH:LBO:" + h.leader + ":LEADER_BONUS_ORDERS:" + ld.id);
            Piece u = g.unitAt(ld.hex); if (u != null && u.side == s && Tactics.bonusOrderable(g, u)) l.add("LOH:LBO:" + h.leader + ":LEADER_BONUS_ORDERS:" + u.id);
          }
          if (pr.coup == Tactician.LEADER_UNIT_REFORM && coupReady(h))   // Somerset, Marmont, Ney, Blücher, Miloradovich: a reduced unit with him or next to him
            for (Piece p : g.own(s)) if (Tactics.reformable(g, p) && Board.distance(ld.hex, p.hex) <= 1) l.add("LOH:COUP:" + h.leader + ":LEADER_UNIT_REFORM:" + p.id);
          break;
        case AFTER_ORDERS:
          if (affordable(g, h) && (pr.sig.when == Tactician.When.ORDERED_UNIT || pr.sig == Tactician.CAVALRY_LEADER))
            for (Piece p : targets(g, h, pr.sig, pr.sigAdj)) if (Tactics.onOrderedUnit(g, pr.sig, p)) l.add("LOH:SIG:" + h.leader + ":" + pr.sig.name() + ":" + p.id);
          if (h.flipIfl && !h.flipUsed && !h.fatigued)   // GX01: flip the card for a free Infantry Forward Leader (his own unit)
            for (Piece p : targets(g, h, Tactician.INFANTRY_FORWARD_LEADER, false)) if (Tactics.onOrderedUnit(g, Tactician.INFANTRY_FORWARD_LEADER, p)) l.add("LOH:FLIP:" + h.leader + ":INFANTRY_FORWARD_LEADER:" + p.id);
          if (h.front() && (!h.coupUsed || h.dog) && pr.coup.when == Tactician.When.ORDERED_UNIT)
            for (Piece p : targets(g, h, pr.coup, pr.coupAdj)) if (Tactics.onOrderedUnit(g, pr.coup, p)) l.add("LOH:COUP:" + h.leader + ":" + pr.coup.name() + ":" + p.id);
          break;
        case END_TURN:
          if (pr.coup == Tactician.CALL_FORWARD_RESERVES && coupReady(h))   // Hill, Wellesley, Davout, Soult, Tuchkov
            for (Piece p : g.own(s)) if (!reserveHexes(g, h, p).isEmpty()) l.add("LOH:COUP:" + h.leader + ":CALL_FORWARD_RESERVES:" + p.id);
          if (h.front() && !g.tacUsedOn.contains(ld.id) && !Tactics.leaderHexes(g, ld).isEmpty()) l.add("LOH:REPO:" + h.leader + ":-:" + ld.id);
          break;
      }
    }
    return l;
  }
  /** A window option of ours was chosen: pay where it costs, then resolve. */
  static void accept(Game g, String o) {
    String[] f = o.split(":");
    Honor h = g.it.honors.get(Integer.parseInt(f[2]));
    switch (f[1]) {
      case "DOG": g.push(new PayProc(h.leader, o)); return;
      case "SIG": case "LBO":
        if (h.freeSig || h.dog) { if (!h.dog) { h.freeSig = false; g.log("log.it.free", h.side, Msg.p(g.piece(h.leader))); } resolve(g, h, o); }
        else g.push(new PayProc(h.leader, o));
        return;
      default: resolve(g, h, o);   // COUP, REPO: free
    }
  }
  /** Resolve a paid-for (or free) action. */
  static void resolve(Game g, Honor h, String o) {
    String[] f = o.split(":");
    Piece ld = g.piece(h.leader);
    if (f[1].equals("DOG")) {
      h.dog = true; stat(g, h.side, DOG);
      g.log("log.it.dog", h.side, Msg.p(ld));
      return;
    }
    Tactician t = f[3].equals("-") ? null : Tactician.valueOf(f[3]);
    Piece p = g.piece(Integer.parseInt(f[4]));
    h.sigUsed = true;
    g.tacUsedOn.add(p.id); Piece al = Tactics.attachedLeader(g, p); if (al != null) g.tacUsedOn.add(al.id); g.noteTacOn(p, t);
    switch (f[1]) {
      case "SIG": stat(g, h.side, SIGS); g.log("log.it.signature", h.side, Msg.p(ld), t, Msg.p(p)); Tactics.apply(g, h.side, t, p); break;
      case "FLIP": h.flipUsed = true; h.fatigued = true; stat(g, h.side, SIGS); g.log("log.it.flipIfl", h.side, Msg.p(ld), t, Msg.p(p)); Tactics.apply(g, h.side, t, p); break;
      case "LBO": stat(g, h.side, LBO); g.log("log.it.signature", h.side, Msg.p(ld), t, Msg.p(p)); Tactics.apply(g, h.side, t, p); break;
      case "COUP": coup(g, h, t, p);
        if (t == Tactician.CALL_FORWARD_RESERVES) Tactics.pick(g, h.side, p, reserveHexes(g, h, p), "RESERVES");   // onto a hex with him or next to him
        else Tactics.apply(g, h.side, t, p);
        break;
      case "REPO": stat(g, h.side, REPO); g.log("log.it.reposition", h.side, Msg.p(ld)); Tactics.pick(g, h.side, ld, Tactics.leaderHexes(g, ld), "DEFAULT"); break;
      default: throw g.err("err.notLegalNow");
    }
  }
  /** A Coup de Main: free; then the card flips (not under Death or Glory). */
  static void coup(Game g, Honor h, Tactician t, Piece on) {
    h.sigUsed = true;
    stat(g, h.side, COUPS);
    g.log("log.it.coup", h.side, Msg.p(g.piece(h.leader)), t, on == null ? Msg.k("it.noUnit") : Msg.p(on));
    if (h.dog) return;
    h.coupUsed = true; flip(g, h);
  }
  static void flip(Game g, Honor h) {
    h.fatigued = !h.fatigued; stat(g, h.side, FLIPS);
    g.log(h.fatigued ? "log.it.fatigued" : "log.it.front", h.side, Msg.p(g.piece(h.leader)));
  }

  // ------------------------------------------------------------------ Coups de Main off turn (Quatre Bras: Hasty Square, Hold the Line Leader)

  /** Leaders of Honor whose Coup de Main is this off-turn card and may be played for this unit now. */
  /** His Coup de Main is available now (Front, not yet used this battle, or under Death or Glory). */
  static boolean coupReady(Honor h) { return h.front() && (!h.coupUsed || h.dog); }
  /** Call Forward Reserves as his Coup de Main: a unit from the baseline in his section, placed with him or next to him. */
  static List<Hex> reserveHexes(Game g, Honor h, Piece p) {
    List<Hex> l = new ArrayList<>(); Piece ld = g.piece(h.leader);
    if (ld.hex == null || p.isLeader() || Game.isGarrison(p) || !g.onField(p) || !Tactics.free(g, p) || p.hex.r != g.board.baselineRow(p.side)) return l;
    EnumSet<Board.Section> sec = g.board.screenSections(ld.hex); sec.retainAll(g.board.screenSections(p.hex)); if (sec.isEmpty()) return l;
    for (Hex x : g.board.allHexes()) {
      if (x.equals(p.hex) || Board.distance(x, ld.hex) > 1 || g.unitAt(x) != null || g.impassable(x, p)) continue;
      Piece lone = g.leaderAt(x); if (lone != null && (lone.side != p.side || (g.option(Game.CFR_ONE_LEADER) && Tactics.rider(g, p) != null))) continue;   // CFR_ONE_LEADER
      l.add(x);
    }
    return l;
  }
  /** A Leader of Honor eliminated: his card leaves play; Napoleon (The Emperor) concedes 3 banners and a Command card
   *  at random, Wellesley (Old Nosey) a Command card at random. */
  static void eliminated(Game g, Piece l, Side by) {
    Honor h = g.it.honors.get(l.id); if (h == null) return;
    boolean emperor = h.name.equals("Napoleon"), nosey = h.name.equals("Wellesley");
    if (!emperor && !nosey) return;
    if (emperor && by != null) { g.log("log.it.emperor", h.side, Msg.p(l)); for (int i = 0; i < 3 && g.phase != Game.Phase.OVER; i++) g.gainBanner(by, Msg.of("why.it.emperor", Msg.p(l))); }
    List<Card> hand = g.hands.get(h.side);
    if (!hand.isEmpty() && g.phase != Game.Phase.OVER) { g.discard.add(hand.remove(g.rand(hand.size()))); g.log("log.it.cardLost", h.side, Msg.p(l)); }
  }
  /** A Leader of Honor whose Signature Action is this card and may be paid for and played for this unit now (off turn:
   *  Battle Back Bonus, Cavalry Leader when attacked). */
  static Honor offTurnSig(Game g, Tactician t, Piece u) {
    if (g.it == null || u == null || u.isLeader()) return null;
    for (Honor h : active(g, u.side)) {
      Profile pr = h.profile();
      if (pr == null || pr.sig != t || h.side == g.active || !affordable(g, h)) continue;
      Piece ld = g.piece(h.leader); if (ld.hex == null) continue;
      if (ld.hex.equals(u.hex) || (pr.sigAdj && Board.distance(ld.hex, u.hex) == 1)) return h;
    }
    return null;
  }
  /** The defender's Leader of Honor options when a melee is declared against unit du (Coups: Charge if Charged, Leader
   *  Orders a Fall Back, First Strike; Signature: Cavalry Leader). Hasty Square is offered by the melee itself. */
  static List<String> meleeOptions(Game g, Piece a, Piece du, boolean squareFirst, boolean canFallBack) {
    List<String> l = new ArrayList<>();
    if (g.it == null || du == null) return l;
    Honor h;
    if (du.arm() == Arm.CAVALRY && a.arm() == Arm.CAVALRY && (h = offTurnCoup(g, Tactician.CHARGE_IF_CHARGED, du)) != null) l.add("LOH:COUP:" + h.leader + ":CHARGE_IF_CHARGED:" + du.id);
    if (canFallBack && (h = offTurnCoup(g, Tactician.LEADER_ORDERS_FALL_BACK, du)) != null && g.piece(h.leader).hex.equals(du.hex)) l.add("LOH:COUP:" + h.leader + ":LEADER_ORDERS_FALL_BACK:" + du.id);
    if (!squareFirst && (h = offTurnCoup(g, Tactician.FIRST_STRIKE, du)) != null) l.add("LOH:COUP:" + h.leader + ":FIRST_STRIKE:" + du.id);
    if (du.arm() == Arm.CAVALRY && (h = offTurnSig(g, Tactician.CAVALRY_LEADER, du)) != null && g.piece(h.leader).hex.equals(du.hex)) l.add("LOH:SIG:" + h.leader + ":CAVALRY_LEADER:" + du.id);
    return l;
  }
  static Honor offTurnCoup(Game g, Tactician t, Piece u) {
    if (g.it == null || u == null || u.isLeader()) return null;
    for (Honor h : active(g, u.side)) {
      Profile pr = h.profile();
      if (pr == null || pr.coup != t || !h.front() || (h.coupUsed && !h.dog) || h.side == g.active) continue;
      Piece ld = g.piece(h.leader); if (ld.hex == null) continue;
      boolean near = ld.hex.equals(u.hex) || ((pr.coupAdj || t == Tactician.HOLD_THE_LINE_LEADER) && Board.distance(ld.hex, u.hex) == 1);
      if (near) return h;
    }
    return null;
  }

  // ------------------------------------------------------------------ Lucky Generals

  static boolean luckyEligible(Game g, Piece l) {
    Honor h = honor(g, l);
    if (h == null || !h.front() || h.profile() == null) return false;
    String fell = h.profile().fell;
    return fell == null || !g.scenario.name.contains(fell);
  }
  /** Before his 1-die casualty check: the owner may make it a 2-dice check (then the card flips). */
  static final class LuckyProc implements Game.Proc {
    final int leader; boolean done;
    LuckyProc(int leader) { this.leader = leader; }
    @Override public Decision run(Game g) {
      if (done || !luckyEligible(g, g.piece(leader))) return null;
      Honor h = g.it.honors.get(leader);
      Decision d = g.dec(Kind.RESPOND, h.side, "prompt.it.lucky", Msg.p(g.piece(leader)));
      d.options.add("LUCKY"); d.options.add("NO_LUCKY"); d.pieces.add(leader);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("LUCKY".equals(a.arg(0)) || "NO_LUCKY".equals(a.arg(0)))) return false;
      done = true;
      if ("LUCKY".equals(a.arg(0))) { g.it.lucky = leader; Honor h = g.it.honors.get(leader); stat(g, h.side, LUCKY); g.log("log.it.lucky", h.side, Msg.p(g.piece(leader))); }
      return true;
    }
    @Override public Game.Proc rebind(Game g) { LuckyProc c = new LuckyProc(leader); c.done = done; return c; }
  }
  /** The dice of a casualty check (2 for his Lucky Generals; the card flips once it is made). */
  static int luckyDice(Game g, Piece l, int n) {
    if (g.it == null || g.it.lucky == null || l.id != g.it.lucky) return n;
    g.it.lucky = null;
    Honor h = g.it.honors.get(l.id);
    if (h != null && !h.dog) flip(g, h);
    return 2;
  }

  // ------------------------------------------------------------------ end of turn: Recover, draws, Death or Glory

  /** Tactician draws the side may forgo to Recover this end of turn (Élan; any draw with IT6_SECREC). */
  static int swappable(Game g, Side s) {
    int n = 0;
    List<Card> cards = new ArrayList<>();
    if (g.epicCards != null) { for (Card c : g.epicCards) if (c != null) cards.add(c); } else if (g.played != null) cards.add(g.played);
    boolean sec = g.option(SEC_RECOVER);
    for (Card c : cards) {
      if (!c.drawsTactician()) continue;
      if (c == Card.ELAN) n++;
      else if (sec && s == g.active) n++;
    }
    if (sec && s == g.active) { n += g.starsUnused.size(); for (Honor h : active(g, s)) if (h.pendingDraw) n++; }
    return n;
  }
  static List<Honor> fatigued(Game g, Side s) { List<Honor> l = new ArrayList<>(); for (Honor h : active(g, s)) if (h.fatigued && !h.dog) l.add(h); return l; }

  /** Before the end-of-turn draws: Recover choices (true when a procedure was pushed). */
  static boolean endTurn(Game g) {
    if (g.it == null || g.it.endAsked) return false;
    g.it.endAsked = true;
    boolean any = false;
    for (Side s : new Side[] { g.active, g.active.other() }) if (swappable(g, s) > 0 && !fatigued(g, s).isEmpty()) { g.push(new RecoverProc(s)); any = true; }
    return any;
  }
  static final class RecoverProc implements Game.Proc {
    final Side side; boolean done;
    RecoverProc(Side s) { side = s; }
    @Override public Decision run(Game g) {
      if (done || g.it.skip.get(side) >= swappable(g, side) || fatigued(g, side).isEmpty()) return null;
      Decision d = g.dec(Kind.RESPOND, side, "prompt.it.recover", side);
      d.options.add("DRAW");
      for (Honor h : fatigued(g, side)) { d.options.add("RECOVER:" + h.leader); d.pieces.add(h.leader); }
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if (o.equals("DRAW")) { done = true; return true; }
      if (!o.startsWith("RECOVER:")) return false;
      Honor h = g.it.honors.get(Integer.parseInt(o.substring(8)));
      if (h == null || !fatigued(g, side).contains(h)) return false;
      g.it.skip.merge(side, 1, Integer::sum);
      recover(g, h);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { RecoverProc c = new RecoverProc(side); c.done = done; return c; }
  }
  static void recover(Game g, Honor h) {
    h.fatigued = false; h.recovered = true; stat(g, h.side, RECOVERS); stat(g, h.side, FLIPS);
    g.log("log.it.recover", h.side, Msg.p(g.piece(h.leader)));
  }
  /** One of the side's end-of-turn Tactician draws is forgone for a Recover. */
  static boolean skipDraw(Game g, Side s) {
    if (g.it == null || g.it.skip.get(s) <= 0) return false;
    g.it.skip.merge(s, -1, Integer::sum);
    g.log("log.it.drawForgone", s);
    return true;
  }
  /** After the card draws: an unpaid Inspired Action's Tactician card; Death or Glory cards discarded. */
  static void afterDraws(Game g) {
    if (g.it == null) return;
    for (Honor h : active(g, g.active)) if (h.pendingDraw) {
      h.pendingDraw = false;
      if (skipDraw(g, h.side)) continue;
      g.drawTactician(h.side); g.log("log.it.draw", h.side, Msg.p(g.piece(h.leader)));
    }
    for (Honor h : g.it.honors.values()) if (h.dog && !h.discarded) { h.discarded = true; h.dog = false; g.log("log.it.discarded", h.side, Msg.p(g.piece(h.leader))); }
    for (Side s : Side.values()) g.it.skip.put(s, 0);
  }
  /** Capable Tactician: Recover instead of taking a card (its options). */
  static List<String> capableRecover(Game g, Side s) {
    List<String> l = new ArrayList<>();
    for (Honor h : fatigued(g, s)) l.add("RECOVER:" + h.leader);
    return l;
  }

  // ------------------------------------------------------------------ results

  /** Playtest counts for the results summaries: per side, and each leader's card at the end. */
  public static Map<String, Object> stats(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    if (g.it == null) return m;
    for (Side s : Side.values()) {
      Map<String, Object> x = new LinkedHashMap<>(); int[] v = g.it.stats.get(s);
      for (int i = 0; i < STATS.length; i++) x.put(STATS[i], v[i]);
      m.put(s.name(), x);
    }
    Map<String, Object> cards = new LinkedHashMap<>();
    for (Honor h : g.it.honors.values()) cards.put(h.name, g.piece(h.leader).gone ? "eliminated" : h.discarded ? "discarded" : h.fatigued ? "fatigued" : "front");
    m.put("cards", cards);
    return m;
  }
}
