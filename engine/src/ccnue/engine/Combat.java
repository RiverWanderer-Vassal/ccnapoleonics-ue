// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Game.Proc;
import ccnue.engine.Types.*;
import java.util.*;

/** Ranged and melee combat, line of sight, battle dice, retreats and leader casualty/escape. */
public final class Combat {
  /**
   * The roll the step now waiting is for (CCN 5.2 dice ribbon): {piece that rolls, the rules' dice, step answer index}, or
   * null when the step is not a roll. The answer index names the step's own answer in {@link #RIBBON_ANSWERS}: the
   * attacker's Ready, the defender's confirmation (Confirmed rolls), a square's first strike, a Leader casualty check.
   */
  public static int[] ribbonStep(Game g) {
    Decision d = g.decision(); if (d == null || d.msg == null) return null;
    String k = d.msg.key; Object[] a = d.msg.args;
    try {
      if (d.kind == Kind.RESPOND && "prompt.confirmAttack".equals(k) && d.options.contains("READY")) return new int[] { d.pieces.get(0), ((Number) a[2]).intValue(), 0 };
      if (d.kind == Kind.RESPOND && "prompt.respondAttack".equals(k) && d.options.contains("NONE")) return new int[] { ((Msg.P) a[2]).id, ((Number) a[3]).intValue(), 1 };
      if (d.kind == Kind.RESPOND && "prompt.squareFirst".equals(k) && d.options.contains("SEEN")) return new int[] { d.pieces.get(0), ((Number) a[1]).intValue(), 2 };
      if (d.kind == Kind.LEADER_CHECK && d.options.contains("LEADER_CHECK")) { Piece l = g.piece(d.pieces.get(0)); return new int[] { l.id, Inspired.luckyDice(g, l, ((Number) a[1]).intValue()), 3 }; }
    } catch (RuntimeException e) { return null; }
    return null;
  }
  public static final String[] RIBBON_ANSWERS = { "READY", "NONE", "SEEN", "LEADER_CHECK" };
  /** The dice piece p rolls now: n, or the count agreed for it by the DICE override (CCN 5.2 dice ribbon), used once. */
  static int agreed(Game g, Piece p, int n) {
    if (g.agreedDice == null || p == null || g.agreedDice[0] != p.id) return n;
    int m = g.agreedDice[1]; g.agreedDice = null; return m;
  }

  /** Impetuous cavalry (B015 British): a victorious unit must take ground, and the extra hex when it can. */
  static boolean impetuousCav(Game g, Piece a) { return a.arm() == Arm.CAVALRY && ((g.scenario.impetuous.contains(a.side) && scenarioImpetuous(g, a)) || Community.impetuousBritish(g, a)); }
  /** The scenario's impetuous rule for this unit. REVIEW_1118 took it out of B015 only; IMP_KEEP (new games, upgradable)
   *  keeps it in the other scenarios that have it (MD15 Waterloo (Alternate): "Any victorious British cavalry unit",
   *  so British cavalry only, not the Allied units; Mark's MD15 game, 30 Nov 2026: "enforce Impetuous British Cavalry"). */
  static boolean scenarioImpetuous(Game g, Piece a) {
    if (!g.option(Game.REVIEW_1118) || g.option(IMPETUOUS_OPT)) return true;
    return g.option(Game.IMP_KEEP) && !"B015".equals(g.scenario.code) && a.nation == Nation.BRITISH;
  }
  /** B015 Waterloo, 2026 scenario revision (Mark, 18 Nov 2026): Impetuous British Cavalry is removed as standard and kept
   *  as an optional rule (new games, REVIEW_1118). */
  static final String IMPETUOUS_OPT = "B015_IMPETUOUS";

  private Combat() {}

  /** A dice roll as shown to players. */
  public static final class Roll {
    public final Side side; public final Msg title; public final List<Face> faces; public final int targetId; public Msg result;
    /** Lancers: the dice that stood (flags taken out) and the re-rolled dice (null when nothing was re-rolled). For the dice tray. */
    public List<Face> kept, reroll;
    /** Results recording (cc-ue-core docs/results-hooks.md), a record only: the faces that could score on this roll as
     *  the rules decided it (null: not a roll for hits), and every die thrown with re-rolls (null: just the faces). */
    public Set<Face> hitFaces; public List<Face> thrown;
    Roll(Side s, Msg t, List<Face> f, int target) { side = s; title = t; faces = new ArrayList<>(f); targetId = target; }
    /** Where the target stood when the dice were thrown (for the screen's dice tray: a target eliminated by the roll has
     *  left the battlefield by the time the tray is drawn, Mark, 9 Nov 2026). */
    public Board.Hex at;
    /** Epic and Grand Battles: the section an Élan or Rally card was played in, where its dice land on the screen (Mark,
     *  EPIC15 Friedland, 30 Nov 2026 [t11.2.343]: "Roll dice in applicable section - e.g. Elan, Rally, LUR"). Not saved:
     *  the screen only. */
    public Board.Flank section;
    @Override public String toString() { return title + ": " + Orders.faces(faces) + (result == null ? "" : " — " + result); }
  }

  /** A roll into the game's record, noting where its target stands now. */
  static void addRoll(Game g, Roll r) { if (r.targetId > 0) { Piece t = g.piece(r.targetId); if (t != null) r.at = t.hex; } g.rolls.add(r); }

  // =============================================================== line of sight

  /** Line of sight between hex centres. strict = Combined Arms (nothing at all may be in the way). */
  public static boolean los(Game g, Hex from, Hex to, boolean strict) { return los(g, from, to, strict, true); }
  /** overhead = artillery on a hill may fire over adjacent friendly troops (not when joining a Grand Battery). */
  public static boolean los(Game g, Hex from, Hex to, boolean strict, boolean overhead) {
    if (Board.distance(from, to) <= 1) return true;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    return !blockedLine(g, from, to, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny, strict, overhead)
        || !blockedLine(g, from, to, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny, strict, overhead);
  }
  /**
   * The line of sight thread (Mark, 20 Nov 2026): null when from sees to (the rules' line of sight for ranged combat),
   * otherwise the hexes that block it, on either of the two lines just either side of the centre line (empty when only
   * the battlefield's side edge is in the way).
   */
  public static Set<Hex> losBlockers(Game g, Hex from, Hex to, boolean strict) {
    if (los(g, from, to, strict)) return null;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    Set<Hex> out = new LinkedHashSet<>();
    blockedLine(g, from, to, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny, strict, true, out);
    blockedLine(g, from, to, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny, strict, true, out);
    return out;
  }
  /** Its melee sabres score hits: its type's rule, or a militia unit in a building where the scenario says so
   *  (militiasabre: SIDE, NC03 Saragossa: "Spanish militia units inside a building will hit with sabres"). */
  static boolean sabres(Game g, Piece u) {
    if (u.type.sabreHits()) return true;
    return u.type.is(Trait.MILITIA) && g.scenario.militiaSabre == u.side && u.hex != null && Tactics.building(g.board.terrain(u.hex));
  }
  /** Do the Field Works on target protect it from an attack out of from? Null when target has no Field Works. */
  public static Boolean fieldWorksProtect(Game g, Hex target, Hex from) {
    if (target == null || from == null || !g.board.hasFieldWorks(target)) return null;
    return fwFront(g, target, from);
  }
  private static boolean blockedLine(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1, boolean strict, boolean overheadOk) {
    return blockedLine(g, from, to, x0, y0, x1, y1, strict, overheadOk, null);
  }
  /** out == null: true at the first thing in the way; otherwise every blocking hex is added to out. */
  private static boolean blockedLine(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1, boolean strict, boolean overheadOk, Set<Hex> out) {
    int steps = 200;
    Set<Hex> seen = new LinkedHashSet<>();
    boolean blocked = false;
    for (int i = 1; i < steps; i++) {
      double t = (double) i / steps;
      Hex h = g.board.hexAt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
      if (h == null) { if (out == null) return true; blocked = true; continue; } // the side edge of the battlefield
      if (!h.equals(from) && !h.equals(to)) seen.add(h);
    }
    boolean fromHill = g.board.terrain(from) == Terrain.HILL, toHill = g.board.terrain(to) == Terrain.HILL;
    Piece shooter = g.unitAt(from);
    for (Hex h : seen) {
      if (!blocks(g, from, to, h, fromHill, toHill, shooter, strict, overheadOk)) continue;
      if (out == null) return true;
      out.add(h); blocked = true;
    }
    return blocked;
  }
  private static boolean blocks(Game g, Hex from, Hex to, Hex h, boolean fromHill, boolean toHill, Piece shooter, boolean strict, boolean overheadOk) {
    Terrain t = g.board.terrain(h);
    if (t == Terrain.FOREST || t == Terrain.TOWN || t == Terrain.CHURCH || t == Terrain.ORCHARD || t == Terrain.RUGGED_HILL) return true;
    if (t == Terrain.HILL && (strict || !(fromHill && toHill))) return true;
    // FIX_1111C (Eylau playtest, 11 Nov 2026: "different hill (not plateau) blocks LoS"; the Hill line-of-sight aid):
    // between two units on hills a Hill hex blocks unless it and both ends are on the same connected hill (the plateau)
    if (t == Terrain.HILL && g.option(Game.FIX_1111C) && !(sameHill(g.board, from, h) && sameHill(g.board, from, to))) return true;
    { Scenario.WaterRule w = g.scenario.waterRules.get(h); if (w != null && w.noLos) return false; }   // MM15: units down in the Ravine do not block (SCEN_1123B)
    if (g.occupied(h)) {
      boolean overhead = !strict && overheadOk && fromHill && t != Terrain.HILL && Board.distance(from, h) == 1 && shooter != null
          && shooter.arm() == Arm.ARTILLERY && isFriendlyHex(g, h, shooter.side);
      if (!overhead) return true;
    }
    return false;
  }
  /** Are a and b on one connected hill (Hill hexes joined hex to hex, the plateau)? Both must be Hill hexes. */
  public static boolean sameHill(Board b, Hex a, Hex c) {
    if (b.terrain(a) != Terrain.HILL || b.terrain(c) != Terrain.HILL) return false;
    if (a.equals(c)) return true;
    Set<Hex> seen = new HashSet<>(); Deque<Hex> q = new ArrayDeque<>(); q.add(a); seen.add(a);
    while (!q.isEmpty()) {
      Hex h = q.poll();
      for (Hex n : b.neighbours(h)) if (b.terrain(n) == Terrain.HILL && seen.add(n)) { if (n.equals(c)) return true; q.add(n); }
    }
    return false;
  }
  private static boolean isFriendlyHex(Game g, Hex h, Side s) {
    Piece u = g.unitAt(h), l = g.leaderAt(h);
    return (u == null || u.side == s) && (l == null || l.side == s);
  }

  // =============================================================== eligibility

  static boolean canBattle(Game g, Piece p) {
    if (p.isLeader() || p.gone || !p.ordered || p.battled || p.noBattle || p.shortSupplied || p.march || p.otm) return false;
    if (g.cardFor(p) == Card.LA_GRANDE_MANOEUVRE && !g.lgmSingle(p)) return false;   // its one unit of your choice battles as normal
    if (g.cardFor(p) == Card.GIVE_THEM_COLD_STEEL && p.moved > 0) return false;
    if (p.form > 0 && !SpecialRules.formationMayBattle(g, p)) return false;   // A319: as many of the formation as the card ordered
    return true;
  }
  /** Card fixes from the shakedown (Mark, 10 Nov 2026), new games and upgradable: Light Infantry Skirmish fires after a
   *  2- or 3-hex move; Infantry Forward Leader's extra hex does not stop ranged fire; Leadership with no Leaders orders 1
   *  unit; Charge if Charged's defender gets no bonus from the attacker's Command card; a defender's Battle Back Bonus or
   *  Cavalry Leader counts for the one battle back it was played for. */
  static final String CARDS_2611 = "CARDS_2611";
  /** Cavalry Leader, Infantry Melee Leader and Infantry Ranged Leader on an attacker: for one combat only, not a bonus
   *  combat after it (Mark, 10 Nov 2026: "a common player error"). New games and upgradable. */
  static final String LEADER_ONE = "LEADER_ONE";
  /** Field Works in a Town or Forest (Austrian Expansion pp. 7–8; Mark, 10 Nov 2026): the town's or forest's own dice
   *  reduction still applies through a field works hexside (it was the field works' reduction instead); new games. */
  static final String FW_TERRAIN = "FW_TERRAIN";
  static boolean oneCombatCard(Tactician t) { return t == Tactician.CAVALRY_LEADER || t == Tactician.INFANTRY_MELEE_LEADER || t == Tactician.INFANTRY_RANGED_LEADER; }
  /** The attacker's one-combat card is used once its dice are rolled. */
  static void spendAttackCard(Game g, Piece a) {
    if (a.tac != null && oneCombatCard(a.tac) && g.option(LEADER_ONE)) a.tacSpent = true;
    // ONE_BATTLE (Mark, 16 Nov 2026, Friedland [t6.4.35]: "Tactician Card effects are for a single battle only"; Break The
    // Square worked again in the Bonus Attack): the other combat cards are used up by their battle's dice too
    if (a.tac != null && g.option(Game.ONE_BATTLE) && (a.tac == Tactician.BREAK_THE_SQUARE || a.tac == Tactician.ARTILLERY_COMBAT_BONUS
        || a.tac == Tactician.SAPPERS || a.tac == Tactician.SUPERB_INFANTRY_TRAINING)) a.tac = null;
  }
  /** Is a's melee now its bonus melee attack (the procedure running is that bonus melee)? */
  static boolean inBonusMelee(Game g, Piece a) { Proc top = g.procs.peek(); return top instanceof MeleeProc && ((MeleeProc) top).bonus && ((MeleeProc) top).attId == a.id; }
  static boolean rangedAllowed(Game g, Piece p) {
    if ((p.arm() == Arm.CAVALRY && !SpecialRules.dismounted(g, p)) || SpecialRules.noInfantryFire(g, p)) return false;   // AC02: dismounted cavalry fires (SCEN_1123B)   // BH10: no infantry fire in the storm (SCEN_1117)
    Card c = g.cardFor(p);
    if (c == Card.GIVE_THEM_COLD_STEEL) return false;
    if (c == Card.BAYONET_CHARGE && p.arm() == Arm.INFANTRY) return false;
    if (g.option(CARDS_2611) && Tactics.skirmishFires(g, p)) return true;   // the card: moves up to 3 and fires
    int moved = p.moved;
    if (g.option(CARDS_2611) && p.tac == Tactician.INFANTRY_FORWARD_LEADER && Tactics.attachedLeader(g, p) != null) moved = Math.max(0, moved - 1);   // the extra hex
    if (p.arm() == Arm.INFANTRY && moved >= 2 && c != Card.FORCE_MARCH) return false;   // Force March: fast infantry may move 2 and still battle
    // Highland Infantry under Force March: "may move 2 hexes and still melee combat" (British ARC): no fire after 2 hexes
    // unless an attached Leader makes it fast anyway (rules review, 18 Nov 2026)
    if (g.option(Game.REVIEW_1118) && c == Card.FORCE_MARCH && moved >= 2 && p.type.code.equals("HI") && Tactics.attachedLeader(g, p) == null) return false;
    return true;
  }
  static boolean meleeAllowed(Game g, Piece p) { return g.cardFor(p) != Card.FIRE_AND_HOLD && p.tac != Tactician.LIGHT_INFANTRY_SKIRMISH; }   // skirmishers: ranged only

  /** Legal target hexes for an ordered unit. */
  /**
   * The British Rocket Battery's ranged fire (Army Reference Card, page 2; Mark, 10 Nov 2026), new games: no line of
   * sight needed, no lone Leader as a target, terrain does not reduce its dice, two matching unit symbols per hit, the
   * target may not ignore flags for any reason, and two sabres hit the Rocket Battery itself. Melee is as Horse Artillery.
   */
  static final String ROCKETS = "ROCKETS";
  static boolean rocketFire(Game g, Piece a, boolean melee) { return !melee && a.type != null && a.type.is(Trait.ROCKET) && g.option(ROCKETS); }

  public static List<Hex> targets(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (!canBattle(g, p)) return l;
    boolean adjUnit = g.adjacentToEnemyUnit(p.hex, p.side);
    if (meleeAllowed(g, p)) for (Hex n : g.board.neighbours(p.hex)) {
      Piece u = g.unitAt(n), ld = g.leaderAt(n);
      if ((u != null && u.side != p.side) || (u == null && ld != null && ld.side != p.side)) {
        if (diceVs(g, p, p.hex, n, true, true) > 0 || p.inSquare()) l.add(n);
      }
    }
    if (!adjUnit && !p.meleeOnly && rangedAllowed(g, p)) {
      Hex raft = SpecialRules.raftHex(g, p); if (raft != null) l.add(raft);   // WO02: the raft bridge (SCEN_1117)
      int range = SpecialRules.range(g, p);
      for (Piece e : g.pieces) {
        if (e.gone || e.side == p.side || e.hex == null) continue;
        if (e.isLeader() && g.unitAt(e.hex) != null) continue;
        boolean rocket = rocketFire(g, p, false);
        if (rocket && e.isLeader()) continue;   // may not target a lone Leader
        int d = Board.distance(p.hex, e.hex);
        if (d < 2 || d > range || l.contains(e.hex)) continue;
        { Scenario.WaterRule w = g.scenario.waterRules.get(e.hex); if (w != null && w.adjOnly) continue; }   // MM15: the Ravine, from next to it only (SCEN_1123B)
        if (!rocket && !los(g, p.hex, e.hex, false)) continue;   // rockets need no line of sight
        int dice = diceVs(g, p, p.hex, e.hex, false, true);
        if (dice <= 0 || (e.isLeader() && dice < 2)) dice = Math.max(dice, cardDice(g, p, e.hex));   // TAC_ENABLES: with a card it could
        if (dice <= 0) continue;
        if (e.isLeader() && dice < 2) continue;
        l.add(e.hex);
      }
    }
    return l;
  }
  /**
   * Why an ordered unit that may battle has no target although an enemy unit is next to it, or in range and sight: it
   * would roll no dice (Marc's Crossing the Douro, vassal-module-issues #195: a one-block Portuguese Line in the
   * fordable river, -1 die, with a French battery two hexes away). The message, or null when the unit has a target, may
   * not battle anyway, or has no enemy unit it could otherwise battle.
   */
  public static Msg noDiceWhy(Game g, Piece p) {
    if (p == null || p.hex == null || !canBattle(g, p) || !targets(g, p).isEmpty()) return null;
    if (meleeAllowed(g, p)) for (Hex n : g.board.neighbours(p.hex)) {
      Piece u = g.unitAt(n);
      if (u == null || u.side == p.side) continue;
      List<Object> why = new ArrayList<>();
      int d = dice(g, p, p.hex, n, true, true, why);
      if (d <= 0) return Msg.of("prompt.noBattleDice", Msg.p(p), Msg.p(u), whyOf(why, d));
    }
    if (g.adjacentToEnemyUnit(p.hex, p.side) || p.meleeOnly || !rangedAllowed(g, p) || rocketFire(g, p, false)) return null;
    int range = SpecialRules.range(g, p);
    Piece best = null; int bestD = 0;
    for (Piece e : g.pieces) {   // the nearest enemy unit it could fire on but for its dice, as targets() looks
      if (e.gone || e.side == p.side || e.hex == null || e.isLeader()) continue;
      int d = Board.distance(p.hex, e.hex);
      if (d < 2 || d > range || (best != null && d >= bestD)) continue;
      { Scenario.WaterRule w = g.scenario.waterRules.get(e.hex); if (w != null && w.adjOnly) continue; }
      if (!los(g, p.hex, e.hex, false)) continue;
      best = e; bestD = d;
    }
    if (best == null) return null;
    List<Object> why = new ArrayList<>();
    int d = dice(g, p, p.hex, best.hex, false, true, why);
    return d <= 0 ? Msg.of("prompt.noBattleDice", Msg.p(p), Msg.p(best), whyOf(why, d)) : null;
  }

  /** TAC_ENABLES (Mark, 17 Nov 2026, Czarnowo [t4.3.104]: "the RU GR can battle in ranged combat if SIT or IRL is played
   *  but the module skips straight to the end turn phase"): the ranged dice p would have with a combat card its side holds
   *  and may play on it when the fire is declared (Superb Infantry Training on infantry that moved, Infantry Ranged Leader
   *  on infantry with its Leader), or 0. The card is then offered in the fire's own window (Tactics.forAttack). */
  static int cardDice(Game g, Piece p, Hex target) {
    if (!g.option(Game.TAC_ENABLES) || !Tactics.on(g) || !Tactics.newTiming(g) || p.tac != null || p.arm() != Arm.INFANTRY || !Tactics.free(g, p)) return 0;
    int best = 0;
    for (String o : Tactics.forAttack(g, p.side, Tactics.Window.DECLARE, p, false, target)) {
      Tactician t; try { t = Tactician.valueOf(o.split(":")[1].split("@")[0]); } catch (RuntimeException ex) { continue; }
      if (t != Tactician.SUPERB_INFANTRY_TRAINING && t != Tactician.INFANTRY_RANGED_LEADER) continue;
      p.tac = t;
      try { best = Math.max(best, diceVs(g, p, p.hex, target, false, true)); } finally { p.tac = null; }
    }
    return best;
  }
  /** Ordered artillery that may join a melee by p against target as Combined Arms. */
  public static List<Integer> combinedArmsCandidates(Game g, Piece p, Hex target) {
    List<Integer> l = new ArrayList<>();
    if (p.arm() == Arm.ARTILLERY || Board.distance(p.hex, target) != 1) return l;
    for (Piece a : g.own(p.side)) {
      if (a == p || a.arm() != Arm.ARTILLERY || !canBattle(g, a)) continue;
      if (a.type.is(Trait.ROCKET) && g.option(ROCKETS)) continue;   // the Rocket Battery: no Combined Arms
      int d = Board.distance(a.hex, target);
      if (d > SpecialRules.range(g, a)) continue;
      if (d > 1 && (!rangedAllowed(g, a) || g.adjacentToEnemyUnit(a.hex, a.side))) continue;
      if (!los(g, a.hex, target, true)) continue;
      if (diceVs(g, a, a.hex, target, d == 1, true) <= 0) continue;
      l.add(a.id);
    }
    return l;
  }

  // =============================================================== battle dice

  /** Battle dice an ordered unit would roll against a target hex (UI preview; Combined Arms not included). */
  public static int previewDice(Game g, Piece a, Hex target, List<Object> why) {
    return dice(g, a, a.hex, target, Board.distance(a.hex, target) == 1, true, why);
  }
  /** The battle in progress, in a line for the defender's prompt (Mark, 11 Nov 2026: "Need summary of what the attack is
   *  in the action / prompt area"): attacker, target, melee or fire, its dice with the partners joining, and why (blocks,
   *  nation, terrain, card ...), as the log will give them. Null when no battle is in progress. */
  public static Msg attackSummary(Game g) {
    Object[] bp = g.battleInProgress(); if (bp == null) return null;
    Piece a = g.piece((Integer) bp[0]); Hex t = (Hex) bp[1];
    Piece du = g.unitAt(t); if (du == null) du = g.leaderAt(t);
    if (a == null || du == null || a.gone || a.hex == null) return null;
    @SuppressWarnings("unchecked") List<Integer> partners = (List<Integer>) bp[2];
    boolean ranged = (Boolean) bp[3];
    List<Object> why = new ArrayList<>();
    int n;
    try {
      n = dice(g, a, a.hex, t, !ranged, true, why);
      int extra = 0;
      for (Integer id : partners) { Piece b = g.piece(id); if (!b.gone && b.hex != null) extra += dice(g, b, b.hex, t, du, !ranged && Board.distance(b.hex, t) == 1, true, null); }
      if (extra > 0) { why.add(Msg.of(ranged ? "why.grandBattery" : "why.combinedArms", extra)); n += extra; }
    } catch (RuntimeException e) { return null; }
    return Msg.of(ranged ? "prompt.fireSummary" : "prompt.meleeSummary", Msg.p(a), Msg.p(du), n, whyOf(why, n));
  }
  /** The battle in progress: its dice with the partners joining (Combined Arms, the Grand Battery), the reasons in why;
   *  -1 when none. Czarnowo, 17 Nov 2026, [t3.4.125]: "combined arms does not tell me the full number of dice on my unit". */
  public static int battleDiceNow(Game g, List<Object> why) {
    Object[] bp = g.battleInProgress(); if (bp == null) return -1;
    Piece a = g.piece((Integer) bp[0]); Hex t = (Hex) bp[1];
    Piece du = g.unitAt(t); if (du == null) du = g.leaderAt(t);
    if (a == null || du == null || a.gone || a.hex == null) return -1;
    @SuppressWarnings("unchecked") List<Integer> partners = (List<Integer>) bp[2];
    boolean ranged = (Boolean) bp[3];
    int n = previewDice(g, a, t, why), extra = 0;
    for (Integer id : partners) { Piece b = g.piece(id); if (!b.gone && b.hex != null) extra += dice(g, b, b.hex, t, du, !ranged && Board.distance(b.hex, t) == 1, true, null); }
    if (extra > 0) { if (why != null) why.add(Msg.of(ranged ? "why.grandBattery" : "why.combinedArms", extra)); n += extra; }
    return n;
  }
  /** A melee's dice with these Combined Arms partners joining (the screen's preview on the target, Mark 11 Nov 2026). */
  public static int meleeDiceWith(Game g, Piece a, Hex target, Collection<Integer> cac) {
    int n = dice(g, a, a.hex, target, true, true, null);
    Piece tu = g.unitAt(target);
    for (Integer id : cac) { Piece art = g.piece(id); if (!art.gone && art.hex != null) n += dice(g, art, art.hex, target, tu, Board.distance(art.hex, target) == 1, true, null); }
    return n;
  }

  static int half(Game g, int blocks, UnitType t) { return roundsDown(g, t) ? blocks / 2 : (blocks + 1) / 2; }
  /** Russian Militia Infantry fire on the move rounding down (Russian Army Reference Card, 2026 revision; Mark's
   *  shakedown, 10 Nov 2026): new games and upgradable; earlier games rounded up, as other Russian infantry. */
  static final String RU_MI_DOWN = "RU_MI_DOWN";
  public static boolean roundsDown(Game g, UnitType t) {
    return t.roundsDownMoving() || (g != null && g.option(RU_MI_DOWN) && t == Types.type(Nation.RUSSIAN, "MI", Collections.<String>emptyList()));   // not the Suvorov variant's (rounds up: Mark, 10 Nov 2026)
  }

  /** The attack dice of a on th now, with their reasons (log readers' traces). */
  public static int diceWhy(Game g, Piece a, Hex th, List<Object> why) { return dice(g, a, a.hex, th, g.unitAt(th), Board.distance(a.hex, th) == 1, true, why); }
  static int diceVs(Game g, Piece a, Hex ah, Hex th, boolean melee, boolean active) {
    return dice(g, a, ah, th, melee, active, null);
  }

  /** Battle dice for attacker a (in hex ah) against whatever is in th. active = the active player's ordered attack. */
  static int dice(Game g, Piece a, Hex ah, Hex th, boolean melee, boolean active, List<Object> why) { return dice(g, a, ah, th, g.unitAt(th), melee, active, why); }
  /** As {@link #dice(Game, Piece, Hex, Hex, boolean, boolean, List)} against unit tu, which need not stand in th any more
   *  (Leader Orders a Fall Back: the hex attacked, after its unit has fallen back from it). */
  static int dice(Game g, Piece a, Hex ah, Hex th, Piece tu, boolean melee, boolean active, List<Object> why) { return dice(g, a, ah, th, tu, melee, active, why, false); }
  /** strikingFirst: the unit battles first on a First Strike or Infantry Fight First card (FS_NO_STAND: a unit's melee
   *  bonus that is for its own attack, the Prussian Line Infantry's +1 lost when it moved, is not given). */
  static int dice(Game g, Piece a, Hex ah, Hex th, Piece tu, boolean melee, boolean active, List<Object> why, boolean strikingFirst) {
    Arm ta = tu != null ? tu.arm() : Arm.LEADER;
    UnitType t = a.type; int range = Board.distance(ah, th);
    int n;
    boolean capped = false;
    // the base, itemised (Mark, 9 Nov 2026: "4 blocks, +1 British Line Infantry" rather than "5 base")
    List<Msg> parts = new ArrayList<>(); int unitDie = 0;
    switch (t.arm) {
      case INFANTRY:
        if (melee) {
          n = a.blocks; parts.add(Msg.of("why.blocks", a.blocks));
          unitDie = (strikingFirst && g.option(Game.FS_NO_STAND) && t.meleeMoved < 0 && t.melee > 0 ? 0 : t.melee) + (ta == Arm.INFANTRY && (!a.noMeleeVsInf() || SpecialRules.leaderBonus(g, a)) && !SpecialRules.meleeBonusLost(g, a) ? t.meleeVsInf : 0) + (active && a.moved > 0 ? t.meleeMoved : 0);
        } else if (a.moved > 0) {
          n = a.tac == Tactician.SUPERB_INFANTRY_TRAINING ? a.blocks : SpecialRules.sr(a, "rounddown") ? a.blocks / 2 : half(g, a.blocks, t);   // MM05, SS01: rounding down (SCEN_1117)   // Superb Infantry Training: not halved
          parts.add(Msg.of(a.tac == Tactician.SUPERB_INFANTRY_TRAINING ? "why.blocks" : "why.movedHalf", n)); unitDie = t.rangedMoving;
        } else { n = a.blocks; parts.add(Msg.of("why.blocks", a.blocks)); unitDie = t.rangedStanding; }
        break;
      case CAVALRY:
        if (SpecialRules.dismounted(g, a)) {   // AC02: on foot (SCEN_1123B)
          if (!melee && a.moved > 0) { n = a.blocks / 2; parts.add(Msg.of("why.movedHalf", n)); }
          else { n = a.blocks - 1; parts.add(Msg.of("why.blocks", a.blocks)); parts.add(Msg.of("why.dismounted")); }
          break;
        }
        n = a.blocks; parts.add(Msg.of("why.blocks", a.blocks)); unitDie = t.melee + (active && a.moved > 0 ? t.meleeMoved : 0); break;
      default: n = Types.artilleryDice(SpecialRules.artTable(a), a.blocks, range, a.moved > 0); parts.add(Msg.of("why.range", range, n)); unitDie = melee ? t.melee : 0;
    }
    unitDie += SpecialRules.unitDie(a, melee);   // SS01 Saxon Light Infantry, DM01 Guard artillery (SCEN_1117)
    if (unitDie != 0) { n += unitDie; parts.add(Msg.of(unitDie > 0 ? "why.unitPlus" : "why.unitMinus", Math.abs(unitDie), Msg.k("unitname." + t.nation.name() + "." + t.code))); }
    if (why != null) why.addAll(parts);
    if (a.inSquare() || (tu != null && tu.inSquare() && t.arm == Arm.CAVALRY && melee && a.tac != Tactician.BREAK_THE_SQUARE)) { n = Math.min(n, 1); capped = true; if (why != null) why.add(Msg.of("why.squareMax")); }
    if (active && !capped) {
      int add = 0; Card c = g.cardFor(a); Terrain at = g.board.terrain(ah), tt = g.board.terrain(th);
      List<Msg> named = new ArrayList<>();   // each card by name (#127, Mark, 9 Nov 2026: "+1 Leadership, +1 Infantry Ranged Leader")
      int cardAdd = 0;
      if (c == Card.BAYONET_CHARGE && melee && t.arm == Arm.INFANTRY && t.is(Trait.GUARD) && !a.chargeBroken) cardAdd += 1;
      if (c == Card.BOMBARD && t.arm == Arm.ARTILLERY && a.moved == 0) cardAdd += t.is(Trait.GUARD) || SpecialRules.sr(a, "guardart") ? 3 : 2;
      if (c == Card.CAVALRY_CHARGE && t.arm == Arm.CAVALRY && !(breaksCharge(g, ah) && !SpecialRules.chargeOut(g, a, ah)) && !breaksCharge(g, th) && at != Terrain.TOWN && tt != Terrain.TOWN && at != Terrain.CHURCH && tt != Terrain.CHURCH && at != Terrain.SAND_QUARRY && tt != Terrain.SAND_QUARRY)
        cardAdd += t.is(Trait.GUARD) ? 2 : 1;
      if (c == Card.FIRE_AND_HOLD && !melee) cardAdd += 1;
      if (c == Card.GIVE_THEM_COLD_STEEL && melee && !(g.option(CARDS_2611) && inBonusMelee(g, a))) cardAdd += 1;   // the bonus melee: its standard dice (the card)
      if (cardAdd > 0) { add += cardAdd; named.add(Msg.of("why.unitPlus", cardAdd, Msg.k("card." + c.name()))); }
      if (a.elanBonus) { add += 1; named.add(Msg.of("why.unitPlus", 1, Msg.k("card.ELAN"))); }
      if (c == Card.LEADERSHIP && a.viaLeadership && g.leaderAt(ah) != null && g.leaderAt(ah).ordered) { add += 1; named.add(Msg.of("why.unitPlus", 1, Msg.k("card.LEADERSHIP"))); }   // not Take Command
      int tx = Tactics.extraDice(g, a, melee, active);
      if (tx > 0) { add += tx; named.add(Msg.of("why.unitPlus", tx, Msg.k("tac." + a.tac.name()))); }
      if (add > 0) { n += add; if (why != null) why.addAll(named); }
    }
    // the defender's cards (Battle Back Bonus, Cavalry Leader) add their die too (games from 0.1.69; before, they were
    // spent for nothing); never to a unit in square or against one (Mark, 5 Nov 2026: no card augments the square's 1 die)
    if (!active && !capped && Tactics.newTiming(g)) {
      int add = Tactics.extraDice(g, a, melee, false);
      if (add > 0) { n += add; if (why != null) why.add(Msg.of("why.unitPlus", add, Msg.k("tac." + a.tac.name()))); }
    }
    if (a.hungarian && !capped) { n += 1; if (why != null) why.add(Msg.of("why.hungarian")); }
    if (!capped && SpecialRules.elite(g, a)) { n += 1; if (why != null) why.add(Msg.of("why.elite")); }   // PF02: Elite Troops, next to a Guard unit
    if (!capped && active && SpecialRules.coordDie(g, a)) { n += 1; if (why != null) why.add(Msg.of("why.coordinated")); }   // PF08 (SCEN_1123B)   // Archduke (Iconic): +1 die in all combat
    if (a.paperMarker && !capped && (melee ? a.type.code.equals("LN") : a.type.code.equals("LT"))) { n += 1; if (why != null) why.add(Msg.of("why.paperMarker")); }   // Suvorov: Paper Strength marker
    int red = rocketFire(g, a, melee) ? 0 : terrainReduction(g, a, ah, th, melee);   // terrain does not reduce rocket fire
    if (red > 0) { n -= red; if (why != null) why.add(Msg.of("why.terrain", red)); }
    if (!melee && SpecialRules.fog(g)) { n -= 1; if (why != null) why.add(Msg.of("why.fog")); }   // BH01: fog, ranged fire -1 die (SCEN_1116)
    if (SpecialRules.artMinus(g, a, melee) > 0) { n -= 1; if (why != null) why.add(Msg.of("why.weather")); }   // BH10: rain (SCEN_1117)
    return Math.max(0, n);
  }

  /** The dice's reasons, each number said once (core "Commentary never says a number twice", Mark, 30 Nov 2026): a count
   *  that is only the unit's blocks reads "one per block", a count that is only the artillery's range table "range 3". */
  static Object whyOf(List<Object> why, int n) {
    if (why.size() == 1 && why.get(0) instanceof Msg) {
      Msg m = (Msg) why.get(0);
      if ("why.blocks".equals(m.key) && m.args.length > 0 && Integer.valueOf(n).equals(m.args[0])) return Msg.of("why.perBlock");
      if ("why.range".equals(m.key) && m.args.length > 1 && Integer.valueOf(n).equals(m.args[1])) return Msg.of("why.rangeOnly", m.args[0]);
    }
    return Msg.join(why);
  }
  /** Sappers' "enemy on any non-clear terrain": the target hex's terrain, a scenario watercourse, and (SHAKEDOWN_1110C,
   *  Mark, 10 Nov 2026) field works on a clear hex when the attack crosses their hexside. */
  static boolean sappersTarget(Game g, Hex ah, Hex th) {
    if (g.board.terrain(th) != Terrain.CLEAR || (g.option(Game.SHAKEDOWN_1110) && g.scenario.waterRules.containsKey(th))) return true;
    return g.option(Game.SHAKEDOWN_1110C) && fwFront(g, th, ah);
  }
  static int terrainReduction(Game g, Piece a, Hex ah, Hex th, boolean melee) {
    Arm arm = SpecialRules.hitArm(g, a); Terrain tt = g.board.terrain(th), at = g.board.terrain(ah);   // AC02: dismounted cavalry as infantry (SCEN_1123B)
    int r = 0;
    if (g.scenario.breached(th, ah)) tt = Terrain.CLEAR;   // NC03: through a breach, open ground (fwFront gives no Field Works either)
    // Sappers (SHAKEDOWN_1110): "when targeting an enemy on any non-clear terrain, will ignore all terrain combat
    // reductions in melee": battling out of a marsh or stream (and up a steep hill) too, not only the target hex's
    if (melee && a.tac == Tactician.SAPPERS && g.option(Game.SHAKEDOWN_1110) && sappersTarget(g, ah, th)) return 0;
    // a watercourse with its own rules (GX01): as a fordable river for the arms it restricts, open ground for the rest
    Scenario.WaterRule wt = g.scenario.waterRules.get(th), wa = g.scenario.waterRules.get(ah);
    boolean ownT = wt != null, ownA = wa != null;
    if (ownT) { tt = Terrain.CLEAR; if (wt.battle.contains(arm) && (melee || arm == Arm.CAVALRY || (wt.intoAll && SpecialRules.on(g))) && !fwFront(g, th, ah) && !(melee && a.tac == Tactician.SAPPERS)) r += 1; }
    if (ownA) { at = Terrain.CLEAR; Integer o = wa.out.get(arm); if (o != null) r += o; else if (wa.battle.contains(arm) && (melee || !wa.meleeOnly)) r += 1; }
    // EPIC06: a steep hill (entered as a hill): Infantry -1 battling up and hill to hill, Cavalry -2 up, down and hill to hill
    boolean steep = (g.scenario.steepHills.contains(th) || g.scenario.steepHills.contains(ah)) && arm != Arm.ARTILLERY && !fwFront(g, th, ah);
    if (steep && (tt == Terrain.HILL || at == Terrain.HILL)) {
      if (arm == Arm.CAVALRY) r += 2;
      else if (tt == Terrain.HILL) r += 1;
      return r;
    }
    boolean fw = fwFront(g, th, ah);
    boolean sappers = melee && (a.tac == Tactician.SAPPERS || SpecialRules.sappers(g, a));   // PF03, PF08: every infantry unit a sapper (SCEN_1123B)   // Sappers: the target hex's terrain does not reduce the melee dice
    boolean down = false;
    // FW_OUT (2026 Terrain Tile Effects Chart; Mark, 18 Nov 2026): cavalry battling out across a Field Works hexside take
    // the Field Works' -2 in place of their own hex's reductions (downhill included); on a Town or Forest with Field Works
    // the terrain's own reductions apply instead (as battling in, FW_TERRAIN), so the -2 is not added
    boolean fwOutHex = arm == Arm.CAVALRY && fwFront(g, ah, th);
    boolean fwOutTerrain = g.option(FW_TERRAIN) && (at == Terrain.TOWN || at == Terrain.CHURCH || at == Terrain.FOREST);
    boolean fwOutReplaces = fwOutHex && g.option(Game.FW_OUT) && !fwOutTerrain;
    if (sappers) { }
    else if (fw && !(g.option(FW_TERRAIN) && (tt == Terrain.TOWN || tt == Terrain.CHURCH || tt == Terrain.FOREST))) r += arm == Arm.INFANTRY ? 1 : arm == Arm.CAVALRY ? 2 : 0;
    else switch (tt) {
      case FOREST: if (!(melee && a.type.is(Trait.COSSACK))) r += arm == Arm.CAVALRY ? 2 : 1; break;
      case TOWN: case CHURCH: r += arm == Arm.INFANTRY ? 2 : arm == Arm.CAVALRY ? 3 : 1; break;
      case ORCHARD: r += 1; break;
      case HILL:
        if (at != Terrain.HILL) r += arm == Arm.ARTILLERY ? 0 : 1;
        else if (arm == Arm.INFANTRY && !melee) r += 1;
        break;
      case FORDABLE_RIVER: if (g.scenario.streamsFree || g.scenario.streamsNoReduction) break;
      case MARSH: if (melee || arm == Arm.CAVALRY) r += 1; break;
      case SAND_QUARRY: r += arm == Arm.CAVALRY ? 2 : arm == Arm.ARTILLERY ? 1 : (melee == !g.option(Game.SQ_ORIGINAL) ? 0 : 1); break;   // SQ_ORIGINAL: the 2012-2016 rule book's infantry -1 in melee, not ranged
      default:
        if (at == Terrain.HILL && arm == Arm.CAVALRY && !fwOutReplaces) { r += 1; down = true; } // down hill
    }
    // REVIEW_1118 (Mark, 18 Nov 2026: "terrain DRM reductions are cumulative"): cavalry battling down off a hill take
    // the -1 into any terrain, on top of the target hex's own reduction
    if (!down && !fwOutReplaces && g.option(Game.REVIEW_1118) && arm == Arm.CAVALRY && at == Terrain.HILL && tt != Terrain.HILL) r += 1;
    r += SpecialRules.extraReduction(g, a, ah, th, melee);   // LC02: The Point redoubt (SCEN_1117)
    // battling out of terrain
    if (!SpecialRules.sr(a, "outfree") && !fwOutReplaces) switch (at) {   // MM12: the guns in the castle battle out of it unreduced (SCEN_1117)
      case FOREST: if (!(melee && a.type.is(Trait.COSSACK) && g.option(Game.REVIEW_1118))) r += arm == Arm.CAVALRY ? 2 : arm == Arm.ARTILLERY ? 1 : 0; break;   // Cossacks ignore the Forest melee reduction out of it too (Russian rules p. 6; Mark, 18 Nov 2026)
      case TOWN: case CHURCH: r += arm == Arm.CAVALRY ? 3 : arm == Arm.ARTILLERY ? 1 : 0; break;
      case MARSH: r += 1; break;
      case ORCHARD: r += arm == Arm.INFANTRY ? 0 : 1; break;
      case SAND_QUARRY: r += arm == Arm.CAVALRY ? 2 : arm == Arm.INFANTRY && g.option(Game.SQ_ORIGINAL) ? 1 : 0; break;   // SQ_ORIGINAL: infantry battling out -1 (2012-2016 rule book)
      case FORDABLE_RIVER: if (!g.scenario.streamsNoReduction) r += 1; break;
      default:
    }
    if (fwOutHex && !(g.option(Game.FW_OUT) && fwOutTerrain)) r += 2;
    return r;
  }
  /** EPIC, Mark's ruling (6 Nov 2026): a square may not take a side's last Command card; the Commander in Chief needs at
   *  least two cards in hand to form one. New games; earlier games replay as they were (which let a square take the last
   *  card and left the side nothing to play, as EPIC16 Medellín's shrinking Spanish hand showed). */
  static final String SQUARE_KEEPS_CARD = "SQUARE_KEEPS_CARD";
  /** EPIC10, EPIC20: a stream that breaks a Cavalry Charge. */
  static boolean breaksCharge(Game g, Hex h) { Scenario.WaterRule w = h == null ? null : g.scenario.waterRules.get(h); return w != null && w.breakCharge; }
  /** Is the attack or target at x in front of the Field Works on h? FW_FRONT (new games): the facing diagrams' area
   *  (Board.fieldWorksFront); earlier games: the hexside on the target's neighbour nearest x. */
  static boolean fwFront(Game g, Hex h, Hex x) {
    if (!g.board.hasFieldWorks(h) || g.scenario.breached(h, x)) return false;   // NC03: a breach
    return g.option(Game.FW_FRONT) ? g.board.fieldWorksFront(h, x) : g.board.fieldWorksBetween(h, firstStepToward(g, h, x));
  }
  static Hex firstStepToward(Game g, Hex from, Hex to) {
    Hex best = null; int bd = 99;
    for (Hex n : g.board.neighbours(from)) { int d = Board.distance(n, to); if (d < bd) { bd = d; best = n; } }
    return best == null ? from : best;
  }

  /** The faces countHits scores for this target (results recording). */
  static Set<Face> hitFaces(Arm target, boolean melee, boolean sabres) {
    Set<Face> s = EnumSet.noneOf(Face.class);
    if (target == Arm.INFANTRY) s.add(Face.INFANTRY); else if (target == Arm.CAVALRY) s.add(Face.CAVALRY); else if (target == Arm.ARTILLERY) s.add(Face.ARTILLERY);
    if (melee && sabres) s.add(Face.SABRE);
    return s;
  }
  static final Set<Face> SABRES = Collections.unmodifiableSet(EnumSet.of(Face.SABRE));
  /** Every die thrown when flags were re-rolled (Lancers): the first throw, then the new dice. */
  static List<Face> thrown(List<Face> first, List<Face> after) {
    if (after == first) return null;
    List<Face> t = new ArrayList<>(first);
    for (int i = 0; i < first.size(); i++) if (first.get(i) == Face.FLAG) t.add(after.get(i));
    return t;
  }

  static int countHits(List<Face> faces, Arm target, boolean melee, boolean sabres) {
    int h = 0;
    for (Face f : faces) {
      if (f == Face.INFANTRY && target == Arm.INFANTRY) h++;
      else if (f == Face.CAVALRY && target == Arm.CAVALRY) h++;
      else if (f == Face.ARTILLERY && target == Arm.ARTILLERY) h++;
      else if (f == Face.SABRE && melee && sabres) h++;
    }
    return h;
  }
  static String plural(int n, String w) { return n + " " + w + (n == 1 ? "" : "s"); }
  static int count(List<Face> faces, Face f) { int n = 0; for (Face x : faces) if (x == f) n++; return n; }

  // =============================================================== declaration

  /** Games from 0.1.192: the combat cards may be played when a bonus attack is declared. */
  public static final String TAC_BONUS = "TAC_BONUS";
  static void declare(Game g, Piece att, Hex target, List<Integer> cac) {
    if (att.side != g.active) throw g.err("err.notYourUnit");
    if (!targets(g, att).contains(target)) throw g.err("err.cannotBattle", Msg.p(att));
    boolean melee = Board.distance(att.hex, target) == 1;
    if (SpecialRules.afraid(g, att, target)) return;
    if (SpecialRules.raftFire(g, att, target)) return;   // WO02: fire on the raft bridge (SCEN_1117)   // MD08: afraid Spanish cavalry (SCEN_1116)
    if (!melee && !cac.isEmpty()) {
      if (!g.option("GRAND_BATTERY")) throw g.err("err.noGrandBattery");
      if (!validGrandBattery(g, att, target, cac)) throw g.err("err.badGrandBattery");
    } else {
      List<Integer> legal = melee ? combinedArmsCandidates(g, att, target) : Collections.emptyList();
      for (Integer id : cac) if (!legal.contains(id)) throw g.err("err.badCombinedArms");
    }
    att.battled = true; g.iflMover = -1;   // a battle: no unit is moving any more (IFL_ENGINE)
    for (Integer id : cac) g.piece(id).battled = true;
    g.battleRollStart = g.rolls.size();
    // after this combat: Artillery Reposition may move 2 hexes; a skirmisher may go back to where it started
    if (att.tac == Tactician.ARTILLERY_REPOSITION && att.moved <= att.type.move) g.push(new Tactics.MoveAfterProc(att.id, "REPOSITION"));
    if (att.tac == Tactician.LIGHT_INFANTRY_SKIRMISH && att.skirmishFrom != null && !att.skirmishFrom.equals(att.hex)) g.push(new Tactics.MoveAfterProc(att.id, "SKIRMISH"));
    // the cards' own timing (games from 0.1.69): Artillery Reposition may be played after this combat to move 2 hexes
    if (g.option(Game.REVIEW_1118)) for (Integer id : cac) { Piece b = g.piece(id); if (b.tac == Tactician.ARTILLERY_REPOSITION && b.moved <= b.type.move) g.push(new Tactics.MoveAfterProc(b.id, "REPOSITION")); }   // a joining battery's own card
    if ((att.tac == null && !Tactics.forAttack(g, att.side, Tactics.Window.AFTER_BATTLE, att, melee, target).isEmpty()) || !Tactics.forPartners(g, att.side, Tactics.Window.AFTER_BATTLE, cac).isEmpty()) g.push(new Tactics.WindowProc(Tactics.Window.AFTER_BATTLE, att.side, att.id, melee, target, cac));
    g.combatNo++;   // a new combat: the Banner track's strength is taken at its start
    if (melee) g.push(new MeleeProc(att.id, target, cac, false));
    else g.push(new RangedProc(att.id, target, cac));
    if (g.option(Game.CONFIRM_ROLLS)) g.push(new ReadyProc(att.id, target, cac));   // Confirmed rolls: the attacker's Ready, after his cards
    // ... and the combat cards when the combat is declared, before the defender reacts and before any dice
    if (!Tactics.forAttack(g, att.side, Tactics.Window.DECLARE, att, melee, target).isEmpty() || !Tactics.forPartners(g, att.side, Tactics.Window.DECLARE, cac).isEmpty()) g.push(new Tactics.WindowProc(Tactics.Window.DECLARE, att.side, att.id, melee, target, cac));
    if (SpecialRules.coordOffer(g, att)) g.push(new SpecialRules.CoordProc(att.id));   // PF08: Coordinated Attack, asked first (SCEN_1123B)
  }

  // =============================================================== Confirmed rolls (docs/confirmed-rolls.md)

  /** The attacker's Ready: the attack is set up (its cards played), its dice shown to both players; Ready lets the defender
   *  see it. Until the defender answers, the attacker may still take it back (Undo), cards included, unless Touch move. */
  static final class ReadyProc implements Proc {
    final int attId; final Hex target; final List<Integer> cac; boolean done;
    ReadyProc(int a, Hex t, List<Integer> cac) { attId = a; target = t; this.cac = new ArrayList<>(cac); }
    @Override public Decision run(Game g) {
      Piece a = g.piece(attId);
      if (done || a.gone) return null;
      int n = 0;
      try {
        boolean melee = Board.distance(a.hex, target) == 1;
        Piece du = g.unitAt(target); if (du == null) du = g.leaderAt(target);
        n = dice(g, a, a.hex, target, melee, true, null);
        for (Integer id : cac) { Piece b = g.piece(id); if (!b.gone && b.hex != null && du != null) n += dice(g, b, b.hex, target, du, melee && Board.distance(b.hex, target) == 1, true, null); }
      } catch (RuntimeException e) { n = 0; }
      Piece tp = g.unitAt(target); if (tp == null) tp = g.leaderAt(target);
      Decision d = g.dec(Kind.RESPOND, a.side, "prompt.confirmAttack", Msg.p(a), tp != null ? Msg.p(tp) : target, n);   // the unit attacked, not the hex
      d.options.add("READY"); d.pieces.add(a.id); d.hexes.add(target);
      return d;
    }
    @Override public boolean accept(Game g, Action act) {
      if (done || act.type != Action.Type.RESPOND || !"READY".equals(act.arg(0))) return false;
      done = true; return true;
    }
  }

  /** "Seen": a side acknowledges a change the other side has made (a card played, a square formed): the piece now rolling
   *  and its dice are shown; the button lets the combat go on. */
  static final class AckProc implements Proc {
    final Side side; final int pieceId, dice; boolean done;
    /** A square battling first against the cavalry that attacked it: that cavalry unit (its die is drawn on it), or -1. */
    final int against;
    AckProc(Side side, int pieceId, int dice) { this(side, pieceId, dice, -1); }
    AckProc(Side side, int pieceId, int dice, int against) { this.side = side; this.pieceId = pieceId; this.dice = dice; this.against = against; }
    @Override public Decision run(Game g) {
      if (done) return null;
      // the square's first strike (Rolica playtest, 22 Nov 2026, [t3.5.153]: "the battle mode should have switched
      // immediately to show 1 dice against the french cavalry ... the side being attacked confirms the dice"): the cavalry's
      // side confirms the square's roll, as for any other attack; the die is on the cavalry unit. Same answer (SEEN) on the wire.
      Piece av = against < 0 ? null : g.piece(against);
      Decision d = av != null && av.hex != null
          ? g.dec(Kind.RESPOND, side, "prompt.squareFirst", Msg.p(g.piece(pieceId)), dice, Msg.p(av))
          : g.dec(Kind.RESPOND, side, "prompt.ackChange", Msg.p(g.piece(pieceId)), dice);
      d.options.add("SEEN"); d.pieces.add(pieceId);
      if (av != null && av.hex != null) { d.pieces.add(av.id); d.hexes.add(av.hex); }
      return d;
    }
    @Override public boolean accept(Game g, Action act) {
      if (done || act.type != Action.Type.RESPOND || !"SEEN".equals(act.arg(0))) return false;
      done = true; return true;
    }
  }
  /** A defender's answer that strikes first (its own steps follow, with the attacker's answer to it). */
  /** A side's standing instructions (fix 6) applied to the defender's reactions r: NEVER takes that reaction out (CARDS:
   *  every reaction card); ALWAYS gives the reaction to make at once (a square before Retire and Reform), or null when the
   *  defender is asked as usual. */
  static String standingAnswer(Game g, Side s, List<String> r) {
    if ("NEVER".equals(g.standing(s, "SQUARE"))) r.remove("SQUARE");
    if ("NEVER".equals(g.standing(s, "RETIRE"))) r.remove("RETIRE");
    if (noCards(g, s)) r.removeIf(x -> !x.equals("SQUARE") && !x.equals("RETIRE"));
    for (String k : new String[] { "SQUARE", "RETIRE" }) if ("ALWAYS".equals(g.standing(s, k)) && r.contains(k)) return k;
    return null;
  }
  /** The side's standing instruction: no reaction cards (so no pause for them either). */
  /**
   * A hidden reaction (First Strike and the like) not offered because of the side's own "don't ask" choice: noted for this
   * turn, so that side's player can be told and offered the choice back (Marc, #188). Never logged: it says nothing of a hand.
   */
  static void fsSkipped(Game g, Side s) { if (g.skippingFirstStrike(s)) g.fsSkippedTurn.put(s, g.turn); }
  static boolean noCards(Game g, Side s) { return "NEVER".equals(g.standing(s, "CARDS")); }
  static boolean strikesFirst(String r) {
    return r.equals("FIRST_STRIKE") || r.startsWith("TAC:FIRST_STRIKE") || r.startsWith("TAC:INFANTRY_COMBAT_FIRST") || r.startsWith("TAC:ARTILLERY_CANISTER")
        || (r.startsWith("LOH:COUP:") && r.contains(":FIRST_STRIKE:"));
  }

  // =============================================================== shared resolution

  /** Removes blocks; returns blocks lost. Eliminates the unit (banner) at zero. */
  static int applyHits(Game g, Piece u, int hits, Side by) {
    int lost = Math.min(hits, u.blocks);
    if (lost > 0 && (g.combatNo == 0 || u.lostCombat != g.combatNo)) { u.lostFrom = u.blocks; u.lostCombat = g.combatNo; }   // the first loss of this combat
    u.blocks -= lost;
    SpecialRules.firstBlock(g, u, lost, by);   // KB02: a banner for a unit's first block (SCEN_1117)
    if (lost > 0) { if (u.blocks > 0) g.log("log.losesLeft", Msg.p(u), lost, u.blocks); else g.log("log.loses", Msg.p(u), lost); }
    // M501 Sahagun: a banner for each enemy block eliminated (the unit's own elimination then gives none)
    if (lost > 0 && by != null && g.scenario.blockBanners && !u.noBanner) for (int i = 0; i < lost && g.phase() != Game.Phase.OVER; i++) g.gainBanner(by, new Msg("why.block", Msg.p(u)));
    return lost;
  }

  /**
   * Leader casualty check after a unit loses blocks. Returns true if a leader is still attached afterwards.
   * If the unit was eliminated, the surviving leader must retreat (a LeaderRetreatProc is pushed).
   */
  /** Games started from 0.1.39 pause before each Leader casualty check (Mark, 3 Nov 2026: both players must see it). */
  static final String LEADER_PAUSE = "LEADER_PAUSE";
  /** Games from 0.1.89: a unit eliminated as it falls back (Leader Orders a Fall Back) leaves its Leader where he fell back to. */
  static final String FALLBACK_STAY = "FALLBACK_STAY";
  /** Games from 0.1.90 (Mark, 8 Nov 2026): a unit that crosses a field works hexside, moving, taking ground or on its
   *  breakthrough, moves no further that turn (no Take Ground, no extra breakthrough hex); it may still make a Bonus Attack. */
  static final String FW_HALT = "FW_HALT";
  /** Games started from 0.1.39 ignore flags without asking when that is free and retreating would cost a block. */
  static final String AUTO_IGNORE = "AUTO_IGNORE";
  /**
   * Games started from 0.1.41 (Mark, 3 Nov 2026): every melee pauses for the defender while a First Strike or another
   * hidden reaction could be in its hand (judged only from public information, so the pause gives nothing away), with
   * standing choices to skip it; and battle back is the defender's choice.
   */
  static final String REACT_PAUSE = "REACT_PAUSE";
  /** A Leader casualty check: at once in older games, otherwise after a pause for the rolling side (pushed). */
  /** Inspired Tacticians: a Leader of Honor's Hold the Line Leader Coup de Main for this unit (Foy), or null. */
  static Inspired.Honor htlCoup(Game g, Piece u) { return Tactics.on(g) && Tactics.free(g, u) ? Inspired.offTurnCoup(g, Tactician.HOLD_THE_LINE_LEADER, u) : null; }
  static void leaderCheckSoon(Game g, Piece unit, Hex hex, Side roller, boolean unitGone) { leaderCheckSoon(g, unit, hex, roller, unitGone, false); }
  /** stay: a Leader who has already fallen back with his unit (Leader Orders a Fall Back) and survives its loss stays where
   *  he is: he does not retreat a second time (Mark, 8 Nov 2026; games from 0.1.89, FALLBACK_STAY). */
  static void leaderCheckSoon(Game g, Piece unit, Hex hex, Side roller, boolean unitGone, boolean stay) {
    if (!g.option(LEADER_PAUSE)) { leaderCheck(g, unit, hex, roller, unitGone, stay); return; }
    Piece l = g.leaderAt(hex); if (l == null || l.side == roller) return;
    LeaderCheckProc lp = new LeaderCheckProc(unit.id, l.id, hex, roller, unitGone); lp.stay = stay; g.push(lp);
    if (unitGone && Inspired.luckyEligible(g, l)) g.push(new Inspired.LuckyProc(l.id));   // asked first: his Lucky Generals
  }
  static final class LeaderCheckProc implements Proc {
    final int unitId, leaderId; final Hex hex; final Side roller; final boolean unitGone; int stage; boolean stay;
    LeaderCheckProc(int u, int l, Hex hex, Side roller, boolean gone) { unitId = u; leaderId = l; this.hex = hex; this.roller = roller; unitGone = gone; }
    /** Confirmed rolls (Mark, 17 Nov 2026): the unit's retreat waiting below this check, when Hold the Line Leader could
     *  save it, as far as the other side can see; its owner may play the card now, while the Leader is certainly there,
     *  or wait for the check (and, if the Leader survives, decide at the retreat). */
    RetreatProc htlRetreat(Game g) {
      if (!g.option(Game.CONFIRM_ROLLS) || unitGone) return null;
      Piece u = g.piece(unitId), l = g.piece(leaderId);
      if (u.gone || Tactics.attachedLeader(g, u) != l) return null;
      for (Proc p : g.procs) if (p instanceof RetreatProc) {
        RetreatProc rp = (RetreatProc) p;
        if (rp.unitId != unitId || rp.retire || rp.noIgnore || (rp.bounce && g.option(Game.REVIEW_1118)) || rp.stage != 0 || rp.flags <= 0 || rp.by == null || rp.by == u.side) continue;   // REVIEW_1118: not against a bounce flag
        int free = Math.min(rp.maxIgnore(g, u) + g.ironWillFor(u), rp.flags);
        if (g.option(Game.HTL_NEEDED) && free >= rp.flags) return null;   // the card would save nothing
        return RetreatProc.htlPublic(g, u) || htlCoup(g, u) != null ? rp : null;
      }
      return null;
    }
    @Override public Decision run(Game g) {
      Piece l = g.piece(leaderId);
      if (stage == 3) return null;   // waiting for the Hold the Line Leader answer
      if (stage == 4) stage = 0;     // answered: on to the check
      else if (stage == 0 && !l.gone && hex.equals(l.hex) && htlRetreat(g) != null) {
        Piece u = g.piece(unitId);
        stage = 3;
        Decision d = g.dec(Kind.RESPOND, u.side, "prompt.htlBeforeCheck", Msg.p(u), Msg.p(l));
        d.options.add("HTL_WAIT");
        if (Tactics.holdTheLine(g, u)) d.options.add("HOLD_THE_LINE_LEADER");
        Inspired.Honor hc = htlCoup(g, u); if (hc != null) d.options.add("HOLD_THE_LINE_COUP:" + hc.leader);
        d.pieces.add(u.id); d.hexes.add(hex);
        return d;
      }
      if (stage != 0 || l.gone || !hex.equals(l.hex)) return null;
      stage = 1;
      int n = unitGone ? 1 : 2;
      Decision d = g.dec(Kind.LEADER_CHECK, roller, unitGone ? "prompt.leaderCheckAlone" : "prompt.leaderCheck", Msg.p(l), n);
      d.pieces.add(l.id); d.hexes.add(hex); d.options.add("LEADER_CHECK");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage == 3 && a.type == Action.Type.RESPOND) {   // Hold the Line Leader now, or wait for the check
        String o = a.arg(0);
        if (o.equals("HTL_WAIT")) { stage = 4; return true; }
        RetreatProc rp = htlRetreat(g); Piece u = g.piece(unitId);
        if (rp == null) return false;
        if (o.equals("HOLD_THE_LINE_LEADER") && Tactics.holdTheLine(g, u)) {
          List<String> htl = g.tacHoldersFor(u.side, Tactician.HOLD_THE_LINE_LEADER, u);
          Tactics.spend(g, u.side, Tactician.HOLD_THE_LINE_LEADER, u, g.privateTac() && !htl.isEmpty() ? htl.get(0) : null);
        } else if (o.startsWith("HOLD_THE_LINE_COUP:") && htlCoup(g, u) != null) {
          Inspired.Honor h = htlCoup(g, u); g.tacUsedOn.add(u.id); g.noteTacOn(u, Tactician.HOLD_THE_LINE_LEADER);
          Inspired.coup(g, h, Tactician.HOLD_THE_LINE_LEADER, u);
        } else return false;
        rp.htlNow = true; stage = 4; return true;
      }
      if (stage != 1 || a.type != Action.Type.RESPOND || !"LEADER_CHECK".equals(a.arg(0))) return false;
      stage = 2;
      leaderCheck(g, g.piece(unitId), hex, roller, unitGone, stay);
      return true;
    }
  }
  static boolean leaderCheck(Game g, Piece unit, Hex hex, Side roller, boolean unitGone) { return leaderCheck(g, unit, hex, roller, unitGone, false); }
  static boolean leaderCheck(Game g, Piece unit, Hex hex, Side roller, boolean unitGone, boolean stay) {
    Piece l = g.leaderAt(hex);
    if (l == null || l.side == roller) return false;
    int n = agreed(g, l, Inspired.luckyDice(g, l, unitGone ? 1 : 2));   // Lucky Generals: a 2-dice check
    List<Face> f = g.rollDice(n);
    Roll r = new Roll(roller, Msg.of("roll.leaderCheck", Msg.p(l)), f, l.id); r.hitFaces = SABRES; addRoll(g, r);
    boolean hit = count(f, Face.SABRE) >= n;
    if (hit) { r.result = Msg.of("res.isHit", Msg.p(l)); g.log("log.leaderHit", Msg.p(l), Msg.dice(f)); g.eliminate(l, roller, "casualty"); return false; }
    r.result = Msg.of("res.survives", Msg.p(l)); g.log("log.leaderSurvives", Msg.p(l), Msg.dice(f));
    if (unitGone && !stay) { g.push(new LeaderRetreatProc(l.id, roller)); return false; }
    return !unitGone;
  }

  // =============================================================== ranged combat

  // =============================================================== Grand Battery (optional rule)

  /** Batteries that could join a ranged attack by artillery unit a as a Grand Battery (each in range and line of sight). */
  public static List<Integer> grandBatteryCandidates(Game g, Piece a, Hex target) {
    List<Integer> l = new ArrayList<>();
    if (!g.option("GRAND_BATTERY") || a.arm() != Arm.ARTILLERY || Board.distance(a.hex, target) < 2) return l;
    // 2026 rules: ordered artillery that moved may not fire as part of a Grand Battery; nor may a battery on a hill that
    // would have to fire over a friendly unit on a lower adjacent hex
    if (a.moved > 0 || !los(g, a.hex, target, false, false)) return l;
    // the Rocket Battery neither leads nor joins a Grand Battery (Mark, 10 Nov 2026), new games
    boolean rockets = g.option(ROCKETS);
    if (rockets && a.type != null && a.type.is(Trait.ROCKET)) return l;
    for (Piece o : g.own(a.side)) {
      if (rockets && o.type != null && o.type.is(Trait.ROCKET)) continue;
      if (o == a || o.arm() != Arm.ARTILLERY || o.moved > 0|| !canBattle(g, o) || !rangedAllowed(g, o) || g.adjacentToEnemyUnit(o.hex, o.side)) continue;
      int d = Board.distance(o.hex, target);
      if (d < 2 || d > SpecialRules.range(g, o) || !los(g, o.hex, target, false, false)) continue;
      if (diceVs(g, o, o.hex, target, false, true) <= 0) continue;
      l.add(o.id);
    }
    return l;
  }
  /** The batteries that may be added now to a Grand Battery the lead battery a is forming against target with chosen
   *  already in it: candidates adjacent to the lead battery or to a chosen battery (the batteries form one adjacent
   *  group: GM&T, Grand Battery). Mark's Austerlitz playtest (11 Nov 2026): a Horse Artillery unit that was not adjacent
   *  to the battery already firing was offered. The chosen batteries are included (to be taken off again). */
  public static List<Integer> grandBatteryLinkable(Game g, Piece a, Hex target, Collection<Integer> chosen) {
    List<Integer> cand = grandBatteryCandidates(g, a, target), l = new ArrayList<>();
    Set<Hex> group = new HashSet<>(); group.add(a.hex);
    for (Integer id : chosen) if (cand.contains(id)) group.add(g.piece(id).hex);
    for (Integer id : cand) {
      if (chosen.contains(id)) { l.add(id); continue; }
      Piece p = g.piece(id);
      for (Hex h : group) if (g.board.adjacent(h, p.hex)) { l.add(id); break; }
    }
    return l;
  }
  /** The largest Grand Battery the lead battery can form: every candidate linked to it through adjacent batteries. */
  public static List<Integer> grandBatteryDefault(Game g, Piece a, Hex target) {
    List<Integer> cand = grandBatteryCandidates(g, a, target), l = new ArrayList<>();
    Set<Hex> group = new HashSet<>(); group.add(a.hex);
    boolean grew = true;
    while (grew) {
      grew = false;
      for (Integer id : cand) {
        if (l.contains(id)) continue;
        Piece p = g.piece(id);
        for (Hex h : group) if (g.board.adjacent(h, p.hex)) { group.add(p.hex); l.add(id); grew = true; break; }
      }
    }
    return l;
  }
  /** Is this a legal Grand Battery (for the screen: the Battle button)? */
  public static boolean isGrandBattery(Game g, Piece a, Hex target, List<Integer> ids) { return !ids.isEmpty() && validGrandBattery(g, a, target, ids); }
  /** Dice a ranged attack would roll, with the given batteries joining (the screen's preview). */
  public static int rangedDice(Game g, Piece a, Hex target, List<Integer> battery) {
    int n = dice(g, a, a.hex, target, false, true, null);
    for (Integer id : battery) { Piece b = g.piece(id); n += dice(g, b, b.hex, target, false, true, null); }
    return n;
  }
  /** Every joining battery must be a candidate, and the batteries must form one adjacent group with the lead battery. */
  static boolean validGrandBattery(Game g, Piece a, Hex target, List<Integer> ids) {
    List<Integer> cand = grandBatteryCandidates(g, a, target);
    for (Integer id : ids) if (!cand.contains(id)) return false;
    Set<Hex> group = new HashSet<>(); group.add(a.hex);
    List<Piece> rest = new ArrayList<>(); for (Integer id : ids) rest.add(g.piece(id));
    boolean grew = true;
    while (grew && !rest.isEmpty()) {
      grew = false;
      for (Iterator<Piece> it = rest.iterator(); it.hasNext();) {
        Piece p = it.next();
        for (Hex h : group) if (g.board.adjacent(h, p.hex)) { group.add(p.hex); it.remove(); grew = true; break; }
      }
    }
    return rest.isEmpty();
  }

  static final class RangedProc implements Proc {
    final int attId; final Hex target; final List<Integer> battery; int stage;
    /** Battlefield Smoke against this fire (SHAKEDOWN_1110): the attack rolls at most 2 dice. Stage 2: waiting for the
     *  defender's answer; stage 3: answered, the fire goes on. */
    boolean smoke;
    RangedProc(int a, Hex t) { this(a, t, Collections.emptyList()); }
    RangedProc(int a, Hex t, List<Integer> battery) { attId = a; target = t; this.battery = new ArrayList<>(battery); }
    /** The fire's dice before Battlefield Smoke (the battery's included). */
    int rawDice(Game g, Piece a) {
      int n = dice(g, a, a.hex, target, false, true, null);
      for (Integer id : battery) { Piece b = g.piece(id); n += dice(g, b, b.hex, target, false, true, null); }
      return n;
    }
    /** The defender's Battlefield Smoke plays against this fire ("Play this card after a combat is declared, but before
     *  the dice roll"): a unit fired on. */
    static List<String> smokeOptions(Game g, Piece a, Piece du) {
      List<String> l = new ArrayList<>();
      if (du == null || !g.option(Game.SHAKEDOWN_1110) || !Tactics.on(g) || !Tactics.freeFor(g, du.side, a)) return l;
      for (String seat : g.tacPlaySeats()) {
        if (g.privateTac() && !g.tacSeatsFor(du.side, du).contains(seat)) continue;
        Collection<Tactician> h = g.tacOptionsHand(du.side, seat);
        if (h.contains(Tactician.BATTLEFIELD_SMOKE)) l.add("TAC:BATTLEFIELD_SMOKE" + (g.privateTac() ? "@" + seat : ""));
        if (!g.privateTac()) break;
      }
      return l;
    }
    /** Could the defender hold Battlefield Smoke, as far as anyone can see (the Tactician deck in play, a copy not yet
     *  discarded, Tactician cards in its hand)? The pause then tells the firer nothing. */
    static boolean smokePublic(Game g, Piece a, Piece du) {
      if (du == null || !g.option(Game.SHAKEDOWN_1110) || !Tactics.on(g) || !Tactics.freeFor(g, du.side, a)) return false;
      int held = 0; if (g.privateTac()) { for (String seat : g.tacSeatsFor(du.side, du)) held += g.tacticianHand(du.side, seat).size(); } else held = g.tacHands.get(du.side).size();
      if (held == 0) return false;
      int out = 0; for (Tactician t : g.tacDiscard) if (t == Tactician.BATTLEFIELD_SMOKE) out++;
      if (g.option(Game.REACT_FIT) && !g.option(Game.REACT_SEEN) && !g.privateTac()) for (Tactician t : g.tacHands.get(a.side)) if (t == Tactician.BATTLEFIELD_SMOKE) out++;   // (the firer's own copies)
      return out < Tactician.BATTLEFIELD_SMOKE.count;
    }
    @Override public Decision run(Game g) {
      if (stage == 1 || stage == 2) return null;
      Piece a = g.piece(attId);
      Piece tu = g.unitAt(target), tl = g.leaderAt(target);
      Piece def = tu != null ? tu : g.option(Game.SHAKEDOWN_1110C) ? tl : null;   // a lone Leader fired on: Battlefield Smoke too (SHAKEDOWN_1110C)
      boolean confirm = g.defenderConfirms();   // Confirmed rolls: the defender always confirms (not with light confirmations)
      if (stage == 0 && def != null && (confirm || (g.option(Game.SHAKEDOWN_1110) && rawDice(g, a) > 2))) {   // the defender's window, before the dice
        List<String> r = g.option(Game.SHAKEDOWN_1110) && rawDice(g, a) > 2 ? smokeOptions(g, a, def) : new ArrayList<>();
        if (noCards(g, def.side)) r.clear();   // a standing instruction: no reaction cards (fix 6)
        boolean skip = !confirm && g.option(REACT_PAUSE) && (g.skippingFirstStrike(def.side) || noCards(g, def.side));   // the player's standing choice: no pauses
        if (skip) { fsSkipped(g, def.side); r.clear(); if (g.fsSkip.getOrDefault(def.side, 0) == 1) g.fsSkipLeft.merge(def.side, -1, Integer::sum); }
        if (confirm || !r.isEmpty() || (!skip && g.option(REACT_PAUSE) && smokePublic(g, a, def))) {
          stage = 2;
          Decision d = g.dec(Kind.RESPOND, def.side, "prompt.respondAttack", def.side, Msg.p(def), Msg.p(a), confirm ? rawDice(g, a) : MeleeProc.attackDice(g, a, target));
          d.options.add("NONE"); d.options.addAll(r); d.pieces.add(def.id);
          if (g.option(REACT_PAUSE) && !confirm) { d.options.add("NONE:NEXT"); d.options.add("NONE:TURN"); d.options.add("NONE:ALWAYS"); }
          return d;
        }
      }
      stage = 1;
      List<Object> why = new ArrayList<>();
      int n = dice(g, a, a.hex, target, false, true, why);
      if (!battery.isEmpty()) {
        int extra = 0; List<Object> names = new ArrayList<>();
        for (Integer id : battery) { Piece b = g.piece(id); extra += dice(g, b, b.hex, target, false, true, null); names.add(Msg.p(b)); }
        n += extra; why.add(Msg.of("why.grandBattery", extra));
        g.log("log.grandBattery", Msg.join(names), battery.size(), Msg.p(a));
      }
      if (smoke && n > 2) { n = 2; why.add(Msg.of("why.smoke")); }
      n = agreed(g, a, n);
      if (n <= 0) { g.log("log.noDice", Msg.p(a)); return null; }
      List<Face> f = g.rollDice(n);
      spendAttackCard(g, a);   // a one-combat Leader card is used (LEADER_ONE)
      if (tu == null && tl != null) {
        g.attackFrom = a.hex; Roll r = new Roll(a.side, Msg.of("roll.firesAt", Msg.p(a), Msg.p(tl)), f, tl.id); r.hitFaces = SABRES; addRoll(g, r);
        g.log("log.firesAtLeader", Msg.p(a), Msg.p(tl), n, whyOf(why, n), Msg.dice(f));
        if (count(f, Face.SABRE) >= 2) { r.result = Msg.of("res.isHit", Msg.p(tl)); g.eliminate(tl, a.side, "hitByFire"); }
        else { r.result = Msg.of("res.mustRetreat", Msg.p(tl)); g.push(new LeaderRetreatProc(tl.id, a.side)); }
        return null;
      }
      boolean ap = SpecialRules.apAmmo(g, a, target);   // PF03: Armour-Piercing Ammunition, sabres hit (SCEN_1123B)
      g.attackFrom = a.hex; Roll r = new Roll(a.side, Msg.of("roll.firesAt", Msg.p(a), Msg.p(tu)), f, tu.id); r.hitFaces = hitFaces(SpecialRules.hitArm(g, tu), false, false); if (ap) r.hitFaces.add(Face.SABRE); addRoll(g, r);
      boolean rocket = rocketFire(g, a, false) && battery.isEmpty();
      int hits = countHits(f, SpecialRules.hitArm(g, tu), false, false) + (ap ? count(f, Face.SABRE) : 0);
      if (rocket) hits /= 2;   // two matching unit symbols for each hit
      if (hits > 0 && tu.type.is(Trait.CUIRASSIER) && a.arm() == Arm.INFANTRY) { hits--; g.log("log.cuirassiers"); }
      int flags = count(f, Face.FLAG);
      g.log(n >= 2 && hits == n && flags == 0 ? "log.firesAtAll" : "log.firesAt", Msg.p(a), Msg.p(tu), target, n, whyOf(why, n), Msg.dice(f), hits, flags);   // every die hits: the count said once
      r.result = Msg.of("res.hitsFlags", hits, flags);
      if (rocket) {
        int sab = count(f, Face.SABRE);
        if (hits == 0 && countHits(f, SpecialRules.hitArm(g, tu), false, false) > 0) g.log("log.rocketPair", Msg.p(a));
        if (flags > 0) g.log("log.rocketFlags", Msg.p(tu));
        if (sab >= 2) g.push(new RocketBackfire(a.id, tu.side));   // after the target's hits and retreat
        resolveOnUnit(g, tu, hits, flags, a.side, false, false, true);
        SpecialRules.explosive(g, a, target, hits);   // PF02: Explosive Ammunition
        return null;
      }
      resolveOnUnit(g, tu, hits, flags, a.side, false, false);
      SpecialRules.explosive(g, a, target, hits);   // PF02: Explosive Ammunition
      return null;
    }
    @Override public boolean accept(Game g, Action act) {
      if (stage != 2 || act.type != Action.Type.RESPOND) return false;
      Piece a = g.piece(attId), tu = g.unitAt(target);
      if (tu == null && g.option(Game.SHAKEDOWN_1110C)) tu = g.leaderAt(target);   // a lone Leader fired on
      if (tu == null) return false;
      String ans = act.arg(0);
      if (g.option(REACT_PAUSE) && ans.startsWith("NONE:")) {   // no card, and skip these pauses (as in melee)
        int m = ans.equals("NONE:NEXT") ? 1 : ans.equals("NONE:TURN") ? 2 : ans.equals("NONE:ALWAYS") ? 3 : 0;
        if (m == 0) return false;
        g.fsSkip.put(tu.side, m); if (m == 1) g.fsSkipLeft.put(tu.side, 1); if (m == 2) g.fsSkipTurn.put(tu.side, g.turn);
        g.log("log.fsSkip" + m, tu.side);
        stage = 3; return true;
      }
      if (ans.equals("NONE")) { stage = 3; return true; }
      if (!smokeOptions(g, a, tu).contains(ans)) return false;
      String[] so = Tactics.seatOf(ans);
      Tactics.spend(g, tu.side, Tactician.BATTLEFIELD_SMOKE, a, so[1]);
      smoke = true; stage = 3;
      if (g.option(Game.CONFIRM_ROLLS)) g.push(new AckProc(a.side, a.id, Math.min(2, rawDice(g, a))));   // the attacker sees it
      return true;
    }
  }

  /** Two sabres in a Rocket Battery's ranged fire: a hit on the Rocket Battery itself (after the target's result). */
  static final class RocketBackfire implements Proc {
    final int rbId; final Side by; boolean done;
    RocketBackfire(int rb, Side by) { rbId = rb; this.by = by; }
    @Override public Decision run(Game g) {
      if (done) return null;
      done = true;
      Piece rb = g.piece(rbId);
      if (rb.gone || g.phase == Game.Phase.OVER) return null;
      g.log("log.rocketBackfire", Msg.p(rb));
      Hex from = g.attackFrom; g.attackFrom = null;
      resolveOnUnit(g, rb, 1, 0, by, false, false);
      g.attackFrom = from;
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }

  /** Hits, leader check, then (as a pushed procedure) retreat. */
  static void resolveOnUnit(Game g, Piece u, int hits, int flags, Side by, boolean bounce) { resolveOnUnit(g, u, hits, flags, by, bounce, true); }
  /** As above; melee false for ranged fire (The Grumblers: an Old Guard unit retreating after melee costs a banner). */
  static void resolveOnUnit(Game g, Piece u, int hits, int flags, Side by, boolean bounce, boolean melee) { resolveOnUnit(g, u, hits, flags, by, bounce, melee, false); }
  /** As above; noIgnore: the unit may not ignore any of the flags (a Rocket Battery's fire). */
  static void resolveOnUnit(Game g, Piece u, int hits, int flags, Side by, boolean bounce, boolean melee, boolean noIgnore) {
    Hex hex = u.hex;
    hits = SpecialRules.shieldHits(g, u, hits, by);   // PF02: London Defences, King George III
    int lost = applyHits(g, u, hits, by);
    boolean gone = u.blocks == 0;
    boolean leaderOk = g.leaderAt(hex) != null && g.leaderAt(hex).side == u.side;
    if (gone) {
      boolean hadLeader = leaderOk;
      g.eliminate(u, by, "eliminated");
      if (g.phase == Game.Phase.OVER) return;
      if (hadLeader) leaderCheckSoon(g, u, hex, by, true);
      return;
    }
    if (g.option(LEADER_PAUSE)) {   // pushed: the retreat first onto the stack, so the paused check runs before it
      if (flags > 0) { RetreatProc rp = new RetreatProc(u.id, flags, bounce, lost > 0, by, false); rp.from = g.attackFrom; rp.melee = melee; rp.noIgnore = noIgnore; g.push(rp); }
      if (lost > 0 && leaderOk) leaderCheckSoon(g, u, hex, by, false);
      return;
    }
    if (lost > 0 && leaderOk) leaderOk = leaderCheck(g, u, hex, by, false);
    if (g.phase == Game.Phase.OVER) return;
    if (flags > 0) { RetreatProc rp = new RetreatProc(u.id, flags, bounce, lost > 0, by, false); rp.from = g.attackFrom; rp.melee = melee; rp.noIgnore = noIgnore; g.push(rp); }
  }

  // =============================================================== retreats

  /** Games started from 0.1.15 retreat by whole routes, fewest hits only (older saved games replay step by step). */
  static final String PATHS = "RETREAT_ROUTES";
  /** Start marker (games from 0.1.346; Mark, 7 Dec 2026: "optimise the path, to maximum benefit of the retreating
   *  player"): of the routes to one end hex, the one that overruns none of the side's own Garrisons and crosses the
   *  fewest thin-ice hexes (routePenalty). Older games keep the first route found. */
  static final String ROUTE_BEST = "ROUTE_BEST";
  /**
   * New games (Mark, 12 Dec 2026, Elchingen v Bernabot, game 932ad0): a unit retreating through an objective hex does not
   * occupy it. Temporary objective banners are looked at again only where the retreat ends, not on each hex it passes:
   * before, an Austrian Line unit retreating from 9,5 to 9,3 by way of the town at 8,4 took the French "no Austrian in a
   * town" banner away, though no Austrian unit ever stood in the town. Saved games replay as they were.
   */
  static final String RETREAT_THROUGH = "RETREAT_THROUGH";

  /**
   * New games (Mark, 28 Dec 2026: "Drop the second roll"): a Leader who has passed his casualty check for a combat roll makes
   * no second one when his unit then loses its last block because it cannot complete its retreat; he retreats 1 to 3 hexes
   * (4th edition rules: "Only one leader casualty check is required from a single combat dice roll"). One not yet checked
   * for that roll (flags alone) still checks with 1 die. Saved games replay as they were.
   */
  static final String ONE_LEADER_CHECK = "ONE_LEADER_CHECK";
  /**
   * New games: every flag an infantry unit in square rolls against cavalry is a bounce flag, which may not be ignored for any
   * reason, also when the square attacks or battles back; before, only when it battled first (4th edition rules: "Anytime an
   * infantry unit in square rolls a flag against an adjacent cavalry unit"; "All flags rolled in a square plus artillery
   * Combined Arms Combat are considered bounce flags"). Saved games replay as they were.
   */
  static final String BOUNCE_ALWAYS = "BOUNCE_ALWAYS";
  /** The flags unit by rolls in melee against unit on are bounce flags (BOUNCE_ALWAYS). */
  static boolean bounces(Game g, Piece by, Piece on) { return g.option(BOUNCE_ALWAYS) && by.arm() == Arm.INFANTRY && by.inSquare() && on.arm() == Arm.CAVALRY; }
  /** The unit left its Leader alone in hex: he checks, or, passed already for this roll, only retreats. */
  static void leaderLeft(Game g, Piece unit, Hex hex, Side roller, boolean passed) {
    Piece l = g.leaderAt(hex);
    if (passed && l != null && l.side == unit.side && g.option(ONE_LEADER_CHECK)) g.push(new LeaderRetreatProc(l.id, roller));
    else leaderCheckSoon(g, unit, hex, roller, true);
  }

  static final class RetreatProc implements Proc {
    final int unitId; final int flags; final boolean bounce, checkedLeader, retire; final Side by;
    /** Where the attack came from (field works only help against attacks through a fortified hexside). */
    Hex from;
    /** Where the retreating unit started (the short log line: e6 → e8). */
    Hex retreatFrom;
    int stage, ignored, left;
    /** SHORT_IGNORE: the flags it must ignore (as many as it may for free) because retreating in full would cost blocks. */
    int mustIgnore;
    /** The hexes of retreat the flags called for, as first worked out (-1: not yet): the log says why a retreat fell short (#183). */
    int need = -1;
    /** Blücher's No Quarter: the unit has had to retreat (so it is due once the retreat is over); asked already. */
    boolean nqDue, nqAsked;
    /** The retreat is a result of melee combat (The Grumblers: La Garde Recule!). */
    boolean melee;
    /** No flag may be ignored, for any reason (a Rocket Battery's fire). */
    boolean noIgnore;
    /** The unit lost blocks to this combat roll, so its Leader has made his check for it (ONE_LEADER_CHECK). */
    boolean rollChecked;
    RetreatProc(int u, int flags, boolean bounce, boolean checkedLeader, Side by, boolean retire) {
      unitId = u; this.flags = flags; this.bounce = bounce; this.checkedLeader = checkedLeader; this.by = by; this.retire = retire; rollChecked = checkedLeader && !retire;
    }
    /** Flags that may be ignored for free (unit, Leader, support, terrain). Iron Will counters come on top. */
    /** Could Hold the Line Leader still be played for this unit, as far as anyone can see: a friendly Leader with it or
     *  next to it, the Tactician deck in play and a copy of the card not yet in the discard pile. */
    static boolean htlPublic(Game g, Piece u) {
      if (!Tactics.on(g) || !Tactics.free(g, u)) return false;
      boolean near = Tactics.attachedLeader(g, u) != null;
      for (Hex n : g.board.neighbours(u.hex)) { Piece l = g.leaderAt(n); if (l != null && l.side == u.side && SpecialRules.commands(g, l, u)) near = true; }
      if (!near) return false;
      int out = 0; for (Tactician t : g.tacDiscard) if (t == Tactician.HOLD_THE_LINE_LEADER) out++;
      return out < Tactician.HOLD_THE_LINE_LEADER.count;
    }
    int maxIgnore(Game g, Piece u) {
      if (bounce || retire) return 0;
      int m = u.type.mayIgnore;
      if (u.ignore1) m++;   // GX01 Community option: the Duchy of Warsaw
      m += SpecialRules.extraIgnore(g, u, from);   // DM01 Guard artillery, MM10 Highlanders against cavalry (SCEN_1117)
      Terrain t = g.board.terrain(u.hex);
      boolean breach = from != null && g.scenario.breached(u.hex, from);   // NC03: battled through a breach, open ground
      if (!breach && (t == Terrain.CHURCH || g.board.tile(u.hex) == Terrain.WALLED_GARDEN)) m++;
      if (!breach && g.board.tile(u.hex) == Terrain.CASTLE) m++;   // a castle: 2 flags (2026 Terrain Tile Effects Chart)
      if (g.scenario.ignoreFlagBoth.contains(u.hex) || g.scenario.ignoreFlagHexes.get(u.hex) == u.side) m++;   // e.g. B006 the Fortress of Almeida
      if (SpecialRules.hitArm(g, u) != Arm.CAVALRY && from != null && !g.scenario.fieldWorksNoFlag && fwFront(g, u.hex, from)) m++;
      Piece l = g.leaderAt(u.hex); if (l != null && l.side == u.side && SpecialRules.commands(g, l, u)) m++;   // TC01: his own contingent (SCEN_1118)
      m += Inspired.squareFlag(g, u, from == null ? null : g.unitAt(from));   // Inspired Tacticians, EPIC21: a square holds against cavalry
      if (!u.inSquare()) {
        int sup = 0;
        for (Hex n : g.board.neighbours(u.hex)) {
          Piece su = g.unitAt(n), sl = g.leaderAt(n);
          if ((su != null && su.side == u.side) || (su == null && sl != null && sl.side == u.side)) sup++;
        }
        if (sup >= 2) m++;
      }
      return m;
    }
    @Override public Decision run(Game g) {
      Decision d = retreat(g);
      Piece u = g.piece(unitId);
      if (d == null && g.procs.peek() == this && g.phase != Game.Phase.OVER && noQuarter(g, u)) {   // the retreat is over: Blücher
        nqAsked = true; g.push(new NoQuarterProc(unitId, u.side.other())); return null;
      }
      return d;
    }
    /** Confirmed rolls: Hold the Line Leader was played before the Leader check; every flag is ignored. */
    boolean htlNow;
    Decision retreat(Game g) {
      Piece u = g.piece(unitId);
      if (u.gone) return null;
      if (stage == 0 && htlNow) { stage = 1; ignored = flags; left = 0; g.log("log.ignoresFlags", Msg.p(u), flags); }
      if (stage == 0) {
        stage = 1;
        if (retire) { left = 2; }
        else if (noIgnore) { left = u.inSquare() ? squareLoss(g, u, flags) : retreatHexes(u, flags); }   // a square loses a block for each flag (SQ_HEXES: each hex)
        else if (u.type.is(Trait.GARRISON) && g.option(Game.GAR_FLAGS)) { left = retreatHexes(u, flags); }   // GAR_FLAGS: a Garrison ignores no flag (it is eliminated below)
        else {
          // REVIEW_1118 (Core pp. 14, 19: a bounce flag "may not be ignored for any reason"; Mark, 18 Nov 2026): no Iron
          // Will counter and no Hold the Line Leader against a bounce flag
          boolean bounceLocked = bounce && g.option(Game.REVIEW_1118);
          int m = Math.min(maxIgnore(g, u) + (bounceLocked ? 0 : g.ironWillFor(u)), flags);
          boolean blockedAuto = false;
          // HTL_NEEDED: the card only when it would save a flag; from 0.1.192 (IW_SQUARE) also when it would save Iron Will
          // counters (Mark, 19 Nov 2026: "if spent then Iron Will will be saved")
          boolean saves = !g.option(Game.HTL_NEEDED) || (g.option(Game.IW_SQUARE) ? Math.min(maxIgnore(g, u), flags) : m) < flags;
          boolean htl = !bounceLocked && saves && flags > 0 && by != null && by != u.side && (Tactics.holdTheLine(g, u) || htlCoup(g, u) != null);   // Hold the Line Leader: all flags
          // games from 0.1.71 (Mark, 5 Nov 2026): every unit pauses when the card could still be played, as far as anyone
          // can see (a friendly Leader with it or next to it, a copy not yet discarded), so the pause tells nothing
          boolean htlPause = htl || (!bounceLocked && saves && Tactics.timing2(g) && flags > 0 && by != null && by != u.side && htlPublic(g, u));
          int normal = m;
          if (htl) m = flags;
          // a square (games from 0.1.69; Mark, 5 Nov 2026): it cannot retreat, so it is not asked to. It ignores what it may,
          // and loses a block for each other flag; it pauses only when Hold the Line Leader could still save it (a Leader
          // with it or next to it and a copy of the card not yet discarded: public knowledge, so the pause tells nothing)
          if (u.inSquare() && Tactics.newTiming(g)) {
            int free = Math.min(maxIgnore(g, u), flags);
            // IW_SQUARE (Mark, 19 Nov 2026, Schleiz [t2.4.52]): "It's ok to use Iron Will to ignore a flag when in square";
            // never against a bounce flag (REVIEW_1118)
            int iw = g.option(Game.IW_SQUARE) && !bounceLocked ? Math.min(g.ironWillFor(u), flags - free) : 0;
            boolean htlHere = by != null && by != u.side && (htlPublic(g, u) || htlCoup(g, u) != null);
            if (flags > free && by != null && (iw > 0 || htlHere)) {
              stage = 10;
              Decision d = g.dec(Kind.IGNORE_FLAGS, u.side, "prompt.squareFlags", Msg.p(u), flags, free);
              d.max = flags; d.pieces.add(u.id);
              d.options.add("SQUARE"); d.options.add("NORMAL:" + free);
              if (iw > 0) d.options.add("IW:" + iw);   // up to this many more flags ignored, an Iron Will counter each
              // Hold the Line Leader also where the counters could cover every flag: playing it saves them (Mark, 19 Nov 2026)
              if (Tactics.holdTheLine(g, u)) d.options.add("HOLD_THE_LINE_LEADER");
              Inspired.Honor hc = htlCoup(g, u); if (hc != null) d.options.add("HOLD_THE_LINE_COUP:" + hc.leader);
              return d;
            }
            ignored = free; if (free > 0) g.log("log.ignoresFlags", Msg.p(u), free);
            left = squareLoss(g, u, flags - free);   // one block for each flag (SQ_HEXES: for each hex of retreat)
            return retreat(g);
          }
          // games from 0.1.39 (Mark, 3 Nov 2026): when the unit may ignore every flag for free and retreating would cost
          // (not in a game steered by a classic log: its player chose, so the question is asked and the log answers)
          // it a block, it ignores them without asking
          if (m > 0 && (!htl || Tactics.timing2(g)) && g.option(AUTO_IGNORE) && !g.option(Game.FEWEST_IGNORE) && !g.steering() && g.option(PATHS) && !u.inSquare() && !u.type.is(Trait.GARRISON)
              && maxIgnore(g, u) >= flags) {
            int[] cost = new int[1]; bestRoutes(g, u, retreatHexes(u, flags), cost);
            if (cost[0] > 0) { ignored = flags; left = 0; g.log("log.autoIgnore", Msg.p(u), flags); return null; }
          }
          // BLOCKED_IGNORE (Mark, 16 Nov 2026): no room to retreat at all, so each flag not ignored costs a block; ignoring
          // every flag it may (for free: no Iron Will spent) is always best, and is done without asking. Hold the Line
          // Leader, where it could save more, keeps the question.
          // never when the other side could think Hold the Line Leader possible (htlPublic: a Leader with the unit or next
          // to it, a copy not yet discarded): skipping the prompt would show the hand (Mark, 16 Nov 2026)
          if (m > 0 && !htl && !htlPause && !(saves && by != null && by != u.side && (htlPublic(g, u) || htlCoup(g, u) != null)) && g.option(Game.BLOCKED_IGNORE) && g.option(PATHS) && !u.inSquare() && !u.type.is(Trait.GARRISON)
              && maxIgnore(g, u) >= m && m < flags) {
            boolean room = false;   // any end other than where it stands
            for (Hex h : bestRoutes(g, u, retreatHexes(u, flags), new int[1]).keySet()) if (!h.equals(u.hex)) room = true;
            if (!room) { ignored = m; g.log("log.ignoresFlags", Msg.p(u), m); left = retreatHexes(u, flags - m); blockedAuto = true; }
          }
          // SHORT_IGNORE (Mark, 16 Nov 2026, Friedland [t6.4.56]: "a forced retreat that causes hits MUST ignore as many flags
          // as possible before hits are applied. That can be automatic - but allow for Hold the Line Leader"): not room to
          // retreat in full, so it ignores every flag it may for free first, without asking unless the card could be played
          // (not in a game steered by a classic log: ignoring fewer flags and retreating in full is legal too, so the log answers)
          if (!blockedAuto && !g.steering() && g.option(Game.SHORT_IGNORE) && g.option(PATHS) && !u.inSquare() && !u.type.is(Trait.GARRISON)) {
            int free0 = Math.min(maxIgnore(g, u), flags);
            int[] cost = new int[1]; if (free0 > 0) bestRoutes(g, u, retreatHexes(u, flags), cost);
            if (free0 > 0 && cost[0] > 0 && g.option(Game.FEWEST_IGNORE)) free0 = fewestIgnore(g, u, flags, free0);   // only as many as save blocks
            // FEWEST_IGNORE: any more it could ignore (free flags beyond those, Iron Will) is voluntary, so it is asked, with
            // these as the least (Mark, 29 Dec 2026: "beyond that, any ignoring is voluntary"); nothing more: no question
            boolean more = g.option(Game.FEWEST_IGNORE) && m > free0;
            if (free0 > 0 && cost[0] > 0) {
              if (!more && !htl && !htlPause && !(saves && by != null && by != u.side && (htlPublic(g, u) || htlCoup(g, u) != null))) {
                ignored = free0; g.log("log.ignoresFlags", Msg.p(u), free0); left = retreatHexes(u, flags - free0); blockedAuto = true;
              } else mustIgnore = free0;
            }
          }
          if (!blockedAuto && (m > 0 || (htlPause && Tactics.timing2(g)))) {
            stage = 10;
            Decision d = g.dec(Kind.IGNORE_FLAGS, u.side, "prompt.ignoreFlags", Msg.p(u), flags, Tactics.timing2(g) ? normal : m);
            d.max = m; d.pieces.add(u.id);
            { int free0 = maxIgnore(g, u); if (m > free0) d.options.add("FREE:" + free0); }   // beyond these, each flag spends an Iron Will counter (shown on the choice: Mark, 19 Nov 2026)
            if (mustIgnore > 0) d.options.add("MIN:" + mustIgnore);   // SHORT_IGNORE: fewer is not a choice
            if (g.option(PATHS) && !u.inSquare() && !u.type.is(Trait.GARRISON))   // retreating in full: where it could end, on the board at once
              for (Hex h : bestRoutes(g, u, retreatHexes(u, flags - mustIgnore), new int[1]).keySet()) if (!h.equals(u.hex)) d.hexes.add(h); if (htl || (htlPause && Tactics.timing2(g))) { if (Tactics.holdTheLine(g, u)) d.options.add("HOLD_THE_LINE_LEADER"); Inspired.Honor hc = htlCoup(g, u); if (hc != null) d.options.add("HOLD_THE_LINE_COUP:" + hc.leader); d.options.add("NORMAL:" + normal); } return d;
          }
          if (!blockedAuto) left = retreatHexes(u, flags);
        }
      }
      if (stage == 10) return null; // waiting (accept handles)
      if (need < 0) need = left;
      if (left > 0 && !u.inSquare()) nqDue = true;   // it must retreat (a square does not: it loses blocks instead)
      // stepping
      if (left > 0 && u.type.is(Trait.GARRISON)) {   // a Garrison forced to retreat is eliminated (no banner)
        left = 0; g.log("log.garrisonLost", Msg.p(u)); g.eliminate(u, by, "eliminated"); return null;
      }
      if (g.option(PATHS)) return routeOrAsk(g, u);
      while (left > 0) {
        if (u.inSquare()) {
          int loss = Math.min(left, u.blocks); left = 0;
          g.log("log.squareNoRetreatLoses", Msg.p(u), loss);
          failLoss(g, u, loss); return null;
        }
        List<Hex> opts = retreatOptions(g, u);
        if (opts.isEmpty() && SpecialRules.withdraw(g, u, left, melee, by, checkedLeader, rollChecked)) { left = 0; return null; }   // TC01 (SCEN_1118)
        if (opts.isEmpty()) {
          int loss = Math.min(left, u.blocks);
          logShort(g, u, loss); left = 0;
          failLoss(g, u, loss); return null;
        }
        if (opts.size() == 1) { step(g, u, opts.get(0)); continue; }
        Decision d = g.dec(Kind.RETREAT, u.side, "prompt.retreat", Msg.p(u), left);
        d.hexes.addAll(opts); d.pieces.add(u.id);
        return d;
      }
      return null;
    }
    /**
     * Retreat by routes (games started from 0.1.15): the unit may end only where a route costs the fewest hits (Mark,
     * 3 Nov 2026: any line of retreat that costs more hits is not allowed). One such end hex: it retreats there at once.
     */
    Decision routeOrAsk(Game g, Piece u) {
      if (left > 0 && u.inSquare()) {
        int loss = Math.min(left, u.blocks); left = 0;
        g.log("log.squareNoRetreatLoses", Msg.p(u), loss);
        failLoss(g, u, loss); return null;
      }
      if (left > 0) {
        int[] cost = new int[1];
        Map<Hex, List<Hex>> best = bestRoutes(g, u, left, cost);
        if (best.size() > 1) {
          Decision d = g.dec(Kind.RETREAT, u.side, cost[0] > 0 ? "prompt.retreatBlocked" : "prompt.retreat", Msg.p(u), left, cost[0]);
          d.hexes.addAll(best.keySet()); d.pieces.add(u.id);
          return d;
        }
        List<Hex> only = best.values().iterator().next();
        // one way open: the log says why it went without asking, before it goes (Mark, 1 Dec 2026: a retreat with only one
        // path must not be "done without the players knowledge"; core standard "A forced retreat is announced")
        if (!only.isEmpty()) g.log("log.retreatOnlyWay", Msg.p(u), only.get(only.size() - 1), only.size());
        follow(g, u, only);
      }
      if (left > 0 && SpecialRules.withdraw(g, u, left, melee, by, checkedLeader, rollChecked)) { left = 0; return null; }   // TC01: off their own baseline (SCEN_1118)
      if (left > 0) {
        int loss = Math.min(left, u.blocks);
        logShort(g, u, loss); left = 0;
        failLoss(g, u, loss);
      }
      return null;
    }
    /** A retreat that falls short, with why (#183; Mark, 10 Nov 2026, Bussaco): the flags, the hexes each calls for, the
     *  hexes there was room for, and the blocks lost ("2 flags × 3 hexes = 6, room for 1: loses 5 blocks"). */
    void logShort(Game g, Piece u, int loss) {
      int total = need >= 0 ? need : left, room = Math.max(0, total - left), fl = Math.max(0, flags - ignored);
      int per = fl > 0 && total % fl == 0 && retreatHexes(u, fl) == total ? total / fl : 0;
      if (fl > 0 && per > 0) g.log("log.cannotRetreatWhy", Msg.p(u), fl, per, total, room, loss);
      else g.log("log.cannotRetreatHexes", Msg.p(u), total, room, loss);
    }
    /** The end hexes the retreat may take now, each with its route (for the board's point-and-click retreats; nothing is
     *  changed): at the flags question, a retreat in full (less the flags it must ignore); at a retreat's own question,
     *  the hexes it still has to go. */
    Map<Hex, List<Hex>> routesNow(Game g) {
      Piece u = g.piece(unitId);
      if (u == null || u.gone || u.hex == null || u.inSquare()) return Collections.emptyMap();
      int n = stage == 10 ? retreatHexes(u, flags - mustIgnore) : left;
      if (n <= 0) return Collections.emptyMap();
      return bestRoutes(g, u, n, new int[1]);
    }
    /** Along a route (RETREAT_THROUGH): the hexes passed are not occupied, so objectives are looked at once, at its end. */
    boolean passing;
    void follow(Game g, Piece u, List<Hex> route) {
      passing = g.option(RETREAT_THROUGH);
      try { for (Hex h : route) { if (left == 0) break; step(g, u, h); } }
      finally { if (passing) { passing = false; g.refreshObjectives(); } }
    }
    /** FEWEST_IGNORE: the fewest of the free flags (0 .. free) that lose no more blocks than ignoring them all, so the unit
     *  still retreats as far as is free (core FlagIgnore.fewest; Mark, 29 Dec 2026). 0 when ignoring saves nothing. */
    int fewestIgnore(Game g, Piece u, int flags, int free) {
      int[] lost = new int[free + 1];
      for (int k = 0; k <= free; k++) { int[] c = new int[1]; bestRoutes(g, u, retreatHexes(u, flags - k), c); lost[k] = c[0]; }
      int k = ccue.engine.FlagIgnore.fewest(lost, false, false);
      return k == ccue.engine.FlagIgnore.ASK ? 0 : k;
    }
    /**
     * The end hexes the unit may retreat to for the fewest hits, each with a route there. cost[0] is set to those hits
     * (hexes it cannot retreat). A unit that cannot move at all has its own hex as the one end hex.
     */
    Map<Hex, List<Hex>> bestRoutes(Game g, Piece u, int hexes, int[] cost) {
      Map<Hex, List<Hex>> best = new LinkedHashMap<>();
      cost[0] = Integer.MAX_VALUE;
      Piece rider = g.leaderAt(u.hex); if (rider != null && rider.side != u.side) rider = null;
      walk(g, u, rider, u.hex, hexes, new ArrayList<>(), best, cost, 0, new HashMap<>());
      return best;
    }
    /** What a step into n costs the retreating side beyond the hexes it cannot go (Mark, 7 Dec 2026: of the routes to one
     *  end hex, the one to the retreating player's maximum benefit): one of its own Garrisons overrun (GAR_RETREAT), or a
     *  frozen lake left behind on thin ice (PS04, a block). Nothing changes in the game. */
    int routePenalty(Game g, Piece u, Piece rider, Hex at, Hex n) {
      int p = 0;
      if (!g.option(ROUTE_BEST)) return 0;
      if (g.unitAt(n) != null && intoGarrison(g, u, rider, n)) p += 2;   // a whole unit of its own lost (no banner)
      if (SpecialRules.thinIce(g) && !at.equals(u.hex) && g.board.tile(at) == Terrain.FROZEN_LAKE) p += 1;   // iceStep: a block
      return p;
    }
    private void walk(Game g, Piece u, Piece rider, Hex at, int rem, List<Hex> route, Map<Hex, List<Hex>> best, int[] cost, int pen, Map<Hex, Integer> pens) {
      List<Hex> next = new ArrayList<>();
      if (rem > 0 && !SpecialRules.noRetreat(g, u)) for (Hex n : SpecialRules.retreatSteps(g, u, at, from)) {   // E606: the Allies stand (SCEN_1117); GG05: any way away from the attacker (SCEN_1123B)
        if (g.impassable(n, u) || (g.unitAt(n) != null && !intoGarrison(g, u, rider, n))) continue;
        Piece ld = g.leaderAt(n);
        if (ld != null && (ld.side != u.side || rider != null)) continue;
        if (retire && route.isEmpty() && rem == 2 && ld == null) {   // a retire must be able to make its second step
          boolean ok = false;
          for (Hex m : SpecialRules.retreatSteps(g, u, n, from)) if (!g.impassable(m, u) && g.unitAt(m) == null && (g.leaderAt(m) == null || (g.leaderAt(m).side == u.side && rider == null))) ok = true;
          if (!ok) continue;
        }
        next.add(n);
      }
      if (next.isEmpty()) {   // the retreat ends here: rem hexes it could not go are hits
        if (rem < cost[0]) { cost[0] = rem; best.clear(); pens.clear(); }
        if (rem == cost[0]) keep(best, pens, at, route, pen);
        return;
      }
      for (Hex n : next) {
        route.add(n);
        int np = pen + routePenalty(g, u, rider, at, n);
        Piece ld = g.leaderAt(n);
        if (ld != null && ld.side == u.side && !intoGarrison(g, u, rider, n)) {   // onto a lone friendly Leader: the retreat stops there
          if (0 < cost[0]) { cost[0] = 0; best.clear(); pens.clear(); }
          keep(best, pens, n, route, np);
        } else walk(g, u, rider, n, rem - 1, route, best, cost, np, pens);
        route.remove(route.size() - 1);
      }
    }
    /** The route to end hex at, unless one there already costs no more (the first found of equal ones, as before). */
    private static void keep(Map<Hex, List<Hex>> best, Map<Hex, Integer> pens, Hex at, List<Hex> route, int pen) {
      Integer had = pens.get(at);
      if (had == null || pen < had) { best.put(at, new ArrayList<>(route)); pens.put(at, pen); }
    }
    /** GAR_RETREAT: hex n holds a Garrison of u's side that u may retreat into or through (not a Garrison itself, and never
     *  two Leaders in one hex): the Garrison is eliminated, with no banner, and the retreat goes on (Mark, 23 Nov 2026: "No,
     *  eliminate the garrison and carry on the retreat"). */
    boolean intoGarrison(Game g, Piece u, Piece rider, Hex n) {
      if (!g.option(Game.GAR_RETREAT) || g.option(Game.GAR_ORIGINAL) || retire || u.type.is(Trait.GARRISON)) return false;
      Piece gu = g.unitAt(n); if (gu == null || gu.side != u.side || !gu.type.is(Trait.GARRISON)) return false;
      Piece ld = g.leaderAt(n);
      return ld == null || (ld.side == u.side && rider == null);
    }
    List<Hex> retreatOptions(Game g, Piece u) {
      List<Hex> l = new ArrayList<>();
      if (SpecialRules.noRetreat(g, u)) return l;   // E606: the Allies stand and lose blocks (SCEN_1117)
      for (Hex n : SpecialRules.retreatSteps(g, u, u.hex, from)) {
        if (g.impassable(n, u) || (g.unitAt(n) != null && !intoGarrison(g, u, g.leaderAt(u.hex), n))) continue;
        Piece ld = g.leaderAt(n);
        if (ld != null && (ld.side != u.side || g.leaderAt(u.hex) != null)) continue;
        if (retire && left == 2) { // first retire step must allow a second, unless onto a lone friendly leader
          if (ld == null) {
            boolean ok = false;
            for (Hex m : SpecialRules.retreatSteps(g, u, n, from)) if (!g.impassable(m, u) && g.unitAt(m) == null && (g.leaderAt(m) == null || (g.leaderAt(m).side == u.side && g.leaderAt(u.hex) == null))) ok = true;
            if (!ok) continue;
          }
        }
        l.add(n);
      }
      return l;
    }
    void step(Game g, Piece u, Hex to) {
      Piece rider = g.leaderAt(u.hex);
      Hex from = u.hex; if (retreatFrom == null) retreatFrom = from;
      Piece overrun = intoGarrison(g, u, rider != null && rider.side == u.side ? rider : null, to) ? g.unitAt(to) : null;   // GAR_RETREAT
      if (overrun != null) { g.log("log.garrisonOverrun", Msg.p(u), to); g.eliminate(overrun, u.side.other(), "eliminated"); }   // (a Garrison gives no banner)
      u.hex = to; if (rider != null && rider.side == u.side) rider.hex = to;
      SpecialRules.iceStep(g, u, from, retreatFrom);   // PS04: thin ice passed in a retreat (SCEN_1117)
      left--;
      if (melee && !retire) Community.gardeRecule(g, u, false);   // The Grumblers: La Garde Recule!
      if (melee && !retire) SpecialRules.takeLances(g, u, this.from);   // YK02: the Guard takes the Uhlans' lances (SCEN_1123B)
      Piece lone = g.leaderAt(to);
      if (lone != null && lone != rider && lone.side == u.side) {
        g.log(retire ? "log.retiresOntoLeader" : "log.retreatsOntoLeader", Msg.p(u), Msg.p(lone));
        left = 0;
      } else if (left == 0) g.log(retire ? "log.retiresTo" : "log.retreatsTo", Msg.p(u), to, retreatFrom);
      if (!passing) g.refreshObjectives();   // RETREAT_THROUGH: a route's hexes passed are not occupied (follow looks at its end)
    }
    /** Blücher (Iconic), "No Quarter" (Grand Battles rule book 2025, section 6; games from 0.1.74): after any retreat by
     *  an enemy unit (Mark, 6 Nov 2026: any retreat, retiring included, whatever caused it; asked after the retreat), the
     *  Prussian player may spend an Iron Will counter to eliminate one of its blocks. Not a square, which does not retreat. */
    boolean noQuarter(Game g, Piece u) {
      return nqDue && !nqAsked && !u.gone && !u.inSquare() && g.iconic(u.side.other(), "BLUCHER") && g.ironWill(u.side.other()) > 0;
    }
    void failLoss(Game g, Piece u, int loss) { failLoss(g, u, loss, false); }
    /** noQuarter: a block taken by Blücher's No Quarter, not by a retreat that could not be completed. */
    void failLoss(Game g, Piece u, int loss, boolean noQuarter) {
      Hex hex = u.hex;
      boolean hadLeader = g.leaderAt(hex) != null && g.leaderAt(hex).side == u.side;
      applyHits(g, u, loss, by);
      if (u.blocks == 0) {
        g.eliminate(u, by, "eliminated");
        if (g.phase == Game.Phase.OVER) return;
        if (hadLeader) leaderLeft(g, u, hex, by, rollChecked && !noQuarter);
      } else if (hadLeader && loss > 0 && !checkedLeader) leaderCheckSoon(g, u, hex, by, false);
    }
    @Override public boolean accept(Game g, Action a) {
      Piece u = g.piece(unitId);
      if (stage == 10 && a.type == Action.Type.RETREAT && g.option(PATHS)) {   // clicked an end hex: retreat in full, no flags ignored
        Hex h = Board.parse(a.arg(0));
        int full = retreatHexes(u, flags - mustIgnore);
        if (h.equals(u.hex) || !bestRoutes(g, u, full, new int[1]).containsKey(h)) return false;
        if (mustIgnore > 0) {   // SHORT_IGNORE: not in full; the flags it must ignore first, then the rest to the hex clicked if it can
          ignored = mustIgnore; g.log("log.ignoresFlags", Msg.p(u), mustIgnore); left = retreatHexes(u, flags - mustIgnore); stage = 1; nqDue = true;
          List<Hex> r = bestRoutes(g, u, left, new int[1]).get(h); if (r != null && !r.isEmpty()) follow(g, u, r);
          return true;
        }
        ignored = 0; left = full; stage = 1; nqDue = true;
        follow(g, u, bestRoutes(g, u, left, new int[1]).get(h));
        return true;
      }
      if (stage == 10) {
        if (a.type != Action.Type.IGNORE_FLAGS) return false;
        // a square ignores only what it may for free (its choice below offers no Iron Will), so Hold the Line Leader is
        // judged against that: a Prussian square with Iron Will counters could not play the card (GbBotTest, GX02, 18 Nov 2026)
        boolean sqChoice = u.inSquare() && Tactics.newTiming(g);
        int free = maxIgnore(g, u), n = a.intArg(0);
        boolean sqIw = sqChoice && g.option(Game.IW_SQUARE) && !(bounce && g.option(Game.REVIEW_1118));   // IW_SQUARE: the square's Iron Will counts, as in line
        int m = Math.min(free + (sqChoice && !sqIw ? 0 : g.ironWillFor(u)), flags);
        // from 0.1.192 (IW_SQUARE) the card is asked for by name ("HTL", or "COUP"), so it can be played where Iron Will
        // counters could also cover every flag, saving them (Mark, 19 Nov 2026: "if spent then Iron Will will be saved")
        boolean htlAsked = g.option(Game.IW_SQUARE) && ("HTL".equals(a.arg(1)) || "COUP".equals(a.arg(1)));
        if ((n > m || (htlAsked && n == flags)) && n <= flags && by != null && by != u.side && (Tactics.holdTheLine(g, u) || htlCoup(g, u) != null)) {   // beyond the usual: Hold the Line Leader
          boolean coup = htlCoup(g, u) != null && ("COUP".equals(a.arg(1)) || !Tactics.holdTheLine(g, u));   // the player's choice (Mark, 4 Nov 2026)
          if (!coup) {
            List<String> htl = g.tacHoldersFor(u.side, Tactician.HOLD_THE_LINE_LEADER, u);
            Tactics.spend(g, u.side, Tactician.HOLD_THE_LINE_LEADER, u, g.privateTac() && !htl.isEmpty() ? htl.get(0) : null);
          } else {   // a Leader of Honor's Coup de Main (Foy): free, then his card flips
            Inspired.Honor h = htlCoup(g, u); g.tacUsedOn.add(u.id); g.noteTacOn(u, Tactician.HOLD_THE_LINE_LEADER);
            Inspired.coup(g, h, Tactician.HOLD_THE_LINE_LEADER, u);
          }
          ignored = flags; left = 0; stage = 1; g.log("log.ignoresFlags", Msg.p(u), flags);
          return true;
        }
        if (u.inSquare() && Tactics.newTiming(g)) {   // the square's choice without the card: ignore what it may, a block for each other flag
          int fr = Math.min(free, flags);
          int iw = g.option(Game.IW_SQUARE) && !(bounce && g.option(Game.REVIEW_1118)) ? Math.min(g.ironWillFor(u), flags - fr) : 0;   // IW_SQUARE: Iron Will counters too
          if (n < fr || n > fr + iw) return false;
          ignored = n; left = squareLoss(g, u, flags - n); stage = 1;
          if (n > 0) g.log("log.ignoresFlags", Msg.p(u), n);
          if (n > fr) { int used = n - fr; g.spendIronWill(u, used); g.log("log.ironWill", u.side, used, g.ironWill(u.side)); }
          return true;
        }
        if (n < 0 || n > m) return false;
        if (n < mustIgnore) n = mustIgnore;   // SHORT_IGNORE: as many as it may, before any block is lost
        ignored = n; left = retreatHexes(u, flags - n); stage = 1;
        if (n > 0) g.log("log.ignoresFlags", Msg.p(u), n);
        if (n > free) { int used = n - free; g.spendIronWill(u, used); g.log("log.ironWill", u.side, used, g.ironWill(u.side)); }
        return true;
      }
      if (a.type != Action.Type.RETREAT) return false;
      Hex h = Board.parse(a.arg(0));
      if (g.option(PATHS)) {
        List<Hex> route = bestRoutes(g, u, left, new int[1]).get(h);
        if (route == null || route.isEmpty()) return false;
        follow(g, u, route);
        return true;
      }
      if (!retreatOptions(g, u).contains(h)) return false;
      step(g, u, h);
      return true;
    }
  }

  /** Blücher's No Quarter: the Prussian player may spend an Iron Will counter to eliminate one block of the retreating unit. */
  static final class NoQuarterProc implements Proc {
    final int unitId; final Side by; boolean done;
    NoQuarterProc(int unitId, Side by) { this.unitId = unitId; this.by = by; }
    @Override public Decision run(Game g) {
      Piece u = g.piece(unitId);
      if (done || u.gone || g.ironWill(by) <= 0) return null;
      Decision d = g.dec(Kind.RESPOND, by, "prompt.noQuarter", Msg.p(u), g.ironWill(by));
      d.options.add("NO_QUARTER"); d.options.add("NO_QUARTER_NO"); d.pieces.add(u.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if (!"NO_QUARTER".equals(o) && !"NO_QUARTER_NO".equals(o)) return false;
      done = true;
      if (o.equals("NO_QUARTER_NO")) return true;
      Piece u = g.piece(unitId);
      g.spendIronWillSide(by);
      g.log("log.noQuarter", by, Msg.p(u), g.ironWill(by));
      RetreatProc r = null; for (Proc p : g.procs) if (p instanceof RetreatProc && ((RetreatProc) p).unitId == unitId) { r = (RetreatProc) p; break; }
      if (r != null) r.failLoss(g, u, 1, true);
      return true;
    }
    @Override public Proc rebind(Game g) { NoQuarterProc c = new NoQuarterProc(unitId, by); c.done = done; return c; }
  }

  // =============================================================== leader retreat / escape

  static final class LeaderRetreatProc implements Proc {
    final int leaderId; final Side enemy; int stage;
    LeaderRetreatProc(int l, Side enemy) { leaderId = l; this.enemy = enemy; }

    /** All legal retreat paths (1-3 rearward steps); key = destination, value = path. "OFF" encoded as null key. */
    Map<Hex, List<Hex>> paths(Game g, Piece l, boolean[] off) {
      Map<Hex, List<Hex>> best = new LinkedHashMap<>();
      boolean noOff = SpecialRules.noLeaderOff(g, l);   // GG04: no French Leader leaves the board from the left bank (SCEN_1123B)
      off[0] = g.board.isBaseline(l.hex, l.side) && !noOff;
      if (off[0] || g.board.isBaseline(l.hex, l.side)) return best; // must retreat off the map (GG04: he cannot)
      boolean[] o = new boolean[2];   // [0] the baseline reached, [1] reached without passing an enemy
      explore(g, l, l.hex, new ArrayList<>(), best, o);
      off[0] = o[0];
      // games from the 10 Nov 2026 batch (#171): Leader Escape is for a retreat path occupied by the enemy ("will attempt to
      // escape through enemy units, if retreat path is occupied by enemy units"). When he can retreat, or leave the
      // battlefield, without passing an enemy, those are his only choices; otherwise every path is offered as before
      if (escapeOnlyIfBlocked(g)) {
        boolean clean = o[1];
        for (List<Hex> p : best.values()) if (blocked(g, p, l) == 0) clean = true;
        if (clean) { best.values().removeIf(p -> blocked(g, p, l) > 0); off[0] = o[1]; }
      }
      if (noOff) off[0] = false;
      return best;
    }
    /** RULES_1110B only: Leader Escape offered only when every retreat is blocked. Mark's answer of 10 Nov 2026 (#171,
     *  ANSWERS_1110) lets the player choose: the rule book's "The player who controls the leader determines the number of
     *  hexes he will move, and the path he will take as he retreats", and "When enemy units occupy a leader's designated
     *  retreat path, the retreating leader must attempt to escape". */
    static boolean escapeOnlyIfBlocked(Game g) { return g.option(Game.RULES_1110B) && !g.option(Game.ANSWERS_1110); }
    /** RULES_1110B and later: a lone enemy Leader does not block the path (Leader FAQ), and among routes to the same hex
     *  the one with the fewest escapes is taken. */
    static boolean newerPaths(Game g) { return g.option(Game.RULES_1110B); }
    private void explore(Game g, Piece l, Hex at, List<Hex> path, Map<Hex, List<Hex>> best, boolean[] off) {
      if (path.size() == 3) return;
      if (g.board.isBaseline(at, l.side) && !path.isEmpty()) { off[0] = true; if (blocked(g, path, l) == 0) off[1] = true; }
      boolean newer = newerPaths(g);
      for (Hex n : g.board.rearNeighbours(at, l.side)) {
        if (g.impassable(n, l)) continue;
        Piece eu = g.unitAt(n), el = g.leaderAt(n);
        // a lone enemy Leader: earlier games treat him as a wall; from the 10 Nov 2026 batch the Leader may escape through
        // his hex (the Leader FAQ: "Yes"; no dice, as a lone Leader does not battle)
        if (el != null && el.side != l.side && eu == null && !newer) continue;
        List<Hex> p = new ArrayList<>(path); p.add(n);
        boolean enemyHere = eu != null && eu.side != l.side;
        boolean canEnd = !enemyHere && (el == null) && (eu == null || eu.side == l.side);
        if (canEnd) {
          List<Hex> cur = best.get(n);
          if (cur == null || enemyCount(g, p, l) < enemyCount(g, cur, l)
              || (newer && enemyCount(g, p, l) == enemyCount(g, cur, l) && blocked(g, p, l) < blocked(g, cur, l))) best.put(n, p);
        }
        explore(g, l, n, p, best, off);
      }
    }
    /** Hexes on the path held by the enemy: a unit, or a lone Leader. */
    static int blocked(Game g, List<Hex> p, Piece l) {
      int n = 0;
      for (Hex h : p) { Piece u = g.unitAt(h), e = g.leaderAt(h); if ((u != null && u.side != l.side) || (u == null && e != null && e.side != l.side)) n++; }
      return n;
    }

    @Override public Decision run(Game g) {
      Piece l = g.piece(leaderId);
      if (l.gone) return null;
      if (stage == 1) return null;
      if (SpecialRules.leaderStays(g, l, enemy)) { stage = 1; return null; }   // E606: a check, and he stays (SCEN_1117)
      boolean[] off = new boolean[1];
      Map<Hex, List<Hex>> ps = paths(g, l, off);
      if (ps.isEmpty() && !off[0]) {
        g.log("log.leaderNoRetreat", Msg.p(l));
        g.eliminate(l, enemy, "noRetreat"); stage = 1; return null;
      }
      Decision d = g.dec(Kind.LEADER_RETREAT, l.side, off[0] ? "prompt.leaderRetreatOff" : "prompt.leaderRetreat", Msg.p(l));
      d.hexes.addAll(ps.keySet()); if (off[0]) d.options.add("OFF"); d.pieces.add(l.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.LEADER_RETREAT) return false;
      Piece l = g.piece(leaderId);
      boolean[] off = new boolean[1];
      Map<Hex, List<Hex>> ps = paths(g, l, off);
      if ("OFF".equals(a.arg(0))) {
        if (!off[0]) return false;
        // path to the baseline (if not already there) may cross enemy units
        if (!g.board.isBaseline(l.hex, l.side)) {
          List<Hex> best = null;
          for (List<Hex> p : ps.values()) if (g.board.isBaseline(p.get(p.size() - 1), l.side) && (best == null || enemyCount(g, p, l) < enemyCount(g, best, l))) best = p;
          List<Hex> route = best != null ? best : baselineRoute(g, l);
          if (route == null) return false;
          if (!runEscapes(g, l, route)) { stage = 1; return true; }
        }
        l.gone = true; l.hex = null; stage = 1;
        g.log("log.leaderOff", Msg.p(l));
        SpecialRules.leaderOff(g, l);   // GG04, GG05: Napoleon leaves the board (SCEN_1123B)
        return true;
      }
      Hex h = Board.parse(a.arg(0));
      List<Hex> p = ps.get(h);
      if (p == null) return false;
      Hex was = l.hex;
      List<Hex> route = new ArrayList<>(); route.add(was); route.addAll(p); l.retreatPath = route;   // shown as taken (Mark, 17 Nov 2026)
      if (!runEscapes(g, l, p)) { stage = 1; return true; }
      l.hex = h; stage = 1;
      Piece u = g.unitAt(h);
      if (u != null) g.log("log.leaderRetreatsJoins", Msg.p(l), h, Msg.p(u), was); else g.log("log.leaderRetreats", Msg.p(l), h, was);
      return true;
    }
    private List<Hex> baselineRoute(Game g, Piece l) {
      // any rearward route of <= 3 steps reaching the baseline (possibly through enemy units)
      Deque<List<Hex>> q = new ArrayDeque<>(); q.add(new ArrayList<>());
      List<Hex> pick = null;   // games from the 10 Nov 2026 batch (#171): the route with the fewest escapes, then the fewest enemy hexes
      while (!q.isEmpty()) {
        List<Hex> p = q.poll(); Hex at = p.isEmpty() ? l.hex : p.get(p.size() - 1);
        if (!p.isEmpty() && g.board.isBaseline(at, l.side)) {
          if (!newerPaths(g)) return p;
          if (pick == null || enemyCount(g, p, l) < enemyCount(g, pick, l) || (enemyCount(g, p, l) == enemyCount(g, pick, l) && blocked(g, p, l) < blocked(g, pick, l))) pick = p;
          continue;
        }
        if (p.size() == 3) continue;
        for (Hex n : g.board.rearNeighbours(at, l.side)) if (!g.impassable(n, l)) { List<Hex> np = new ArrayList<>(p); np.add(n); q.add(np); }
      }
      return pick;
    }
    static int enemyCount(Game g, List<Hex> p, Piece l) { int n = 0; for (Hex h : p) { Piece u = g.unitAt(h); if (u != null && u.side != l.side) n++; } return n; }
    /** Leader Escape through each enemy-occupied hex on the path. Returns false if the leader is eliminated. */
    private boolean runEscapes(Game g, Piece l, List<Hex> p) {
      for (Hex h : p) {
        Piece u = g.unitAt(h);
        if (u == null || u.side == l.side) continue;
        int n = Math.max(0, meleeDiceNoTerrain(u));
        List<Face> f = g.rollDice(n);
        Roll r = new Roll(u.side, Msg.of("roll.escape", Msg.p(l), Msg.p(u)), f, l.id); r.hitFaces = SABRES; addRoll(g, r);
        if (count(f, Face.SABRE) >= 1) {
          r.result = Msg.of("res.caught", Msg.p(l)); g.log("log.escapeCaught", Msg.p(l), Msg.p(u), Msg.dice(f));
          g.eliminate(l, u.side, "caughtEscaping"); return false;
        }
        r.result = Msg.of("res.escapes", Msg.p(l)); g.log("log.escapes", Msg.p(l), Msg.p(u), Msg.dice(f));
      }
      return true;
    }
    static int meleeDiceNoTerrain(Piece u) {
      UnitType t = u.type;
      if (t.arm == Arm.ARTILLERY) return Types.artilleryDice(t, u.blocks, 1, false) + t.melee;
      if (u.inSquare()) return 1;
      return u.blocks + t.melee;
    }
  }

  // =============================================================== melee

  static final class MeleeProc implements Proc {
    final int attId; final Hex target; final List<Integer> cac; final boolean bonus;
    int stage; String response = "NONE"; Hex attStart; int defId; boolean defIsLeader;
    boolean smoke, fellBack, forwardUsed, iilAsked, btsAsked, cfAsked, cfBreak;
    /** PF02 Breaking the Line: this attack drove an enemy unit out of a fortification; the attacker may take the hex and battle again. */
    boolean btl;   // Battlefield Smoke: the attack rolls at most 2 dice; Leader Orders a Fall Back: unit symbols only
    /** FIX_1111 (Mark's Austerlitz playtest, 11 Nov 2026): the attacker's Battlefield Smoke against the battle back
     *  ("after a combat is declared, but before the dice roll"): asked once the defender battles back; bbSmoke: played. */
    boolean bbSmokeAsked, bbSmoke;
    /** FIX_1111B (Mark, 11 Nov 2026): the attacker's Battlefield Smoke also before the defender strikes first (First Strike,
     *  Infantry Combat First, Artillery Canister: the defender's battle "after a combat is declared, but before the dice
     *  roll"); fsSmoke: played. Stage 63 rolls the first strike (asking first), 64 waits for the answer. */
    boolean fsSmokeAsked, fsSmoke;
    /** Confirmed rolls: the defender's answer changed the combat; the attacker acknowledges it before the dice. */
    boolean ackDue;
    MeleeProc(int a, Hex t, List<Integer> cac, boolean bonus) { attId = a; target = t; this.cac = new ArrayList<>(cac); this.bonus = bonus; }

    List<String> responses(Game g, Piece a, Piece du) {
      List<String> l = new ArrayList<>();
      if (du == null) return l;
      if (du.isLeader()) { if (g.option(Game.SHAKEDOWN_1110C) && dice(g, a, a.hex, target, true, true, null) + cacDice(g, target) > 2) l.addAll(RangedProc.smokeOptions(g, a, du)); return l; }   // a lone Leader: Battlefield Smoke only
      Side ds = du.side;
      if (du.arm() == Arm.CAVALRY && a.arm() == Arm.INFANTRY && canRetire(g, du)) l.add("RETIRE");
      boolean folly = g.noSquareTurn(ds);   // S115 Stewart's Folly (SCEN_1113): no square and no First Strike Command card this turn
      if (!folly && du.arm() == Arm.INFANTRY && a.arm() == Arm.CAVALRY && !SpecialRules.dismounted(g, a) && !du.inSquare() && canFormSquare(g, du, a)) l.add("SQUARE");
      boolean squareFirst = du.inSquare() && a.arm() == Arm.CAVALRY;
      if (!folly && !squareFirst && (g.solo == null ? g.mayHold(ds, Card.FIRST_STRIKE) : Solo.cdg(g) && g.solo.faceUpFs(ds) != null)) l.add("FIRST_STRIKE");   // (Power of Three: played at the start of the side's own turn; CDG: face up on the display)
      if (Tactics.on(g) && Tactics.free(g, du)) {   // Tactician reactions of the side attacked (private hands: by the attacked unit's commander)
        for (String seat : g.tacPlaySeats()) {
          if (g.privateTac() && !g.tacSeatsFor(ds, du).contains(seat)) continue;
          Collection<Tactician> h = g.tacOptionsHand(ds, seat);
          String sfx = g.privateTac() ? "@" + seat : "";
          if (!squareFirst && h.contains(Tactician.FIRST_STRIKE)) l.add("TAC:FIRST_STRIKE" + sfx);
          if (!squareFirst && du.arm() == Arm.INFANTRY && h.contains(Tactician.INFANTRY_COMBAT_FIRST)) l.add("TAC:INFANTRY_COMBAT_FIRST" + sfx);
          if (du.arm() == Arm.ARTILLERY && h.contains(Tactician.ARTILLERY_CANISTER)) l.add("TAC:ARTILLERY_CANISTER" + sfx);
          if (du.arm() == Arm.CAVALRY && a.arm() == Arm.CAVALRY && h.contains(Tactician.CHARGE_IF_CHARGED)) l.add("TAC:CHARGE_IF_CHARGED" + sfx);
          if (Tactics.attachedLeader(g, du) != null && !Game.isGarrison(du) && !du.inSquare() && h.contains(Tactician.LEADER_ORDERS_FALL_BACK) && canRetire(g, du)) l.add("TAC:LEADER_ORDERS_FALL_BACK" + sfx);
          if (!folly && du.arm() == Arm.INFANTRY && a.arm() == Arm.CAVALRY && !SpecialRules.dismounted(g, a) && !du.inSquare() && h.contains(Tactician.HASTY_SQUARE) && canHastySquare(g, du, a)) l.add("TAC:HASTY_SQUARE" + sfx);
          if (du.arm() == Arm.CAVALRY && Tactics.attachedLeader(g, du) != null && h.contains(Tactician.CAVALRY_LEADER)) l.add("TAC:CAVALRY_LEADER" + sfx);
          if (h.contains(Tactician.BATTLE_BACK_BONUS) && !Tactics.newTiming(g)) l.add("TAC:BATTLE_BACK_BONUS" + sfx);   // (new games: when it battles back)
          if (h.contains(Tactician.BATTLEFIELD_SMOKE) && Tactics.freeFor(g, du.side, a)) l.add("TAC:BATTLEFIELD_SMOKE" + sfx);
          if (Inspired.on(g) && du.arm() == Arm.INFANTRY && a.arm() == Arm.CAVALRY) {   // Inspired Tacticians' modified deck cards
            boolean hasty = !du.inSquare() && canHastySquare(g, du, a);
            if (h.contains(Tactician.BREAK_THE_SQUARE) && hasty) l.add("TAC:BREAK_THE_SQUARE" + sfx);   // Break The Square played as Hasty Square
            if (h.contains(Tactician.HASTY_SQUARE) && du.inSquare() && a.tac == Tactician.BREAK_THE_SQUARE) l.add("TAC:HASTY_SQUARE" + sfx);   // to cancel Break The Square
          }
          if (!g.privateTac()) break;
        }
        Inspired.Honor hs = Inspired.offTurnCoup(g, Tactician.HASTY_SQUARE, du);   // a Leader of Honor's Hasty Square (Alten)
        if (hs != null && !folly && du.arm() == Arm.INFANTRY && a.arm() == Arm.CAVALRY && !SpecialRules.dismounted(g, a) && !du.inSquare() && canHastySquare(g, du, a)) l.add("LOH:COUP:" + hs.leader + ":HASTY_SQUARE:" + du.id);
        // the other Leaders of Honor (full roster, 6 Nov 2026): Charge if Charged, Leader Orders a Fall Back, First Strike, Cavalry Leader
        l.addAll(Inspired.meleeOptions(g, a, du, squareFirst, Tactics.attachedLeader(g, du) != null && !Game.isGarrison(du) && !du.inSquare() && canRetire(g, du)));
      }
      return l;
    }
    /** The defender's cards for its battle back (games from 0.1.69): Battle Back Bonus. */
    static List<String> battleBackCards(Game g, Piece du) {
      List<String> l = new ArrayList<>();
      if (!Tactics.on(g) || !Tactics.newTiming(g) || !Tactics.free(g, du)) return l;
      for (String seat : g.tacPlaySeats()) {
        if (g.privateTac() && !g.tacSeatsFor(du.side, du).contains(seat)) continue;
        Collection<Tactician> h = g.tacOptionsHand(du.side, seat);
        if (h.contains(Tactician.BATTLE_BACK_BONUS)) l.add("TAC:BATTLE_BACK_BONUS" + (g.privateTac() ? "@" + seat : ""));
        if (!g.privateTac()) break;
      }
      Inspired.Honor hb = Inspired.offTurnSig(g, Tactician.BATTLE_BACK_BONUS, du);   // Charles, Wellesley, Davout, Bagration, Chichagov
      if (hb != null) l.add("LOH:SIG:" + hb.leader + ":BATTLE_BACK_BONUS:" + du.id);
      return l;
    }
    /**
     * Could the defender hold a hidden reaction (First Strike, or a reactive Tactician card)? Judged from public
     * information only (discard piles and hand sizes), so whether play pauses tells the attacker nothing.
     */
    /** The dice the attack will roll as it stands (#163: the defender's prompt says what is coming), or 0 if unknown. */
    static int attackDice(Game g, Piece a, Hex target) {
      try { return Math.max(0, previewDice(g, a, target, new ArrayList<>())); } catch (RuntimeException e) { return 0; }
    }
    static boolean hiddenReactionPossible(Game g, Piece a, Piece du) {
      Side ds = du.side;
      boolean squareFirst = du.inSquare() && a.arm() == Arm.CAVALRY;
      if (!squareFirst && !g.hands.get(ds).isEmpty()) {
        int gone = 0; for (Card c : g.discard) if (c == Card.FIRST_STRIKE) gone++;
        if (gone < Card.FIRST_STRIKE.countIn(g.deckName())) return true;
      }
      return Tactics.on(g) && Tactics.free(g, du) && !g.tacHands.get(ds).isEmpty();
    }
    /** REACT_FIT (Mark, 16 Nov 2026, Friedland: "prompted for an attack response too often"): the pause only when a
     *  reaction that could apply to this defender against this attacker could be in its side's hidden hands, judged from
     *  what the attacking side knows (the discard piles and the attacking side's own hands): a copy of First Strike, or of a
     *  reactive Tactician card that fits (Infantry Combat First for infantry, Artillery Canister for artillery, Charge if
     *  Charged for cavalry against cavalry, Hasty Square for infantry that could form one, Battlefield Smoke against more than
     *  2 dice, ...). Whether play pauses still tells the attacker nothing it could not work out. */
    boolean hiddenReactionFits(Game g, Piece a, Piece du) {
      Side ds = du.side;
      boolean squareFirst = du.inSquare() && a.arm() == Arm.CAVALRY, folly = g.noSquareTurn(ds);
      if (!folly && !squareFirst && !g.hands.get(ds).isEmpty() && g.solo == null) {
        int seen = 0;
        if (g.option(Game.REACT_SEEN)) seen = g.publicCopies(Card.FIRST_STRIKE);   // what both players know (core "Known and unknown cards")
        else { for (Card c : g.discard) if (c == Card.FIRST_STRIKE) seen++; for (Card c : g.hands.get(a.side)) if (c == Card.FIRST_STRIKE) seen++; }
        if (seen < Card.FIRST_STRIKE.countIn(g.deckName())) return true;
      }
      if (!Tactics.on(g) || !Tactics.free(g, du)) return false;
      int held = 0; if (g.privateTac()) { for (String seat : g.tacSeatsFor(ds, du)) held += g.tacticianHand(ds, seat).size(); } else held = g.tacHands.get(ds).size();
      if (held == 0) return false;
      List<Tactician> fit = new ArrayList<>();
      boolean leader = Tactics.attachedLeader(g, du) != null;
      if (!squareFirst) fit.add(Tactician.FIRST_STRIKE);
      if (!squareFirst && du.arm() == Arm.INFANTRY) fit.add(Tactician.INFANTRY_COMBAT_FIRST);
      if (du.arm() == Arm.ARTILLERY) fit.add(Tactician.ARTILLERY_CANISTER);
      if (du.arm() == Arm.CAVALRY && a.arm() == Arm.CAVALRY) fit.add(Tactician.CHARGE_IF_CHARGED);
      if (leader && !Game.isGarrison(du) && !du.inSquare() && canRetire(g, du)) fit.add(Tactician.LEADER_ORDERS_FALL_BACK);
      if (!folly && du.arm() == Arm.INFANTRY && a.arm() == Arm.CAVALRY && !SpecialRules.dismounted(g, a) && !du.inSquare() && canHastySquare(g, du, a)) { fit.add(Tactician.HASTY_SQUARE); if (Inspired.on(g)) fit.add(Tactician.BREAK_THE_SQUARE); }
      if (Inspired.on(g) && du.arm() == Arm.INFANTRY && du.inSquare() && a.tac == Tactician.BREAK_THE_SQUARE) fit.add(Tactician.HASTY_SQUARE);
      if (du.arm() == Arm.CAVALRY && leader) fit.add(Tactician.CAVALRY_LEADER);
      if (!Tactics.newTiming(g)) fit.add(Tactician.BATTLE_BACK_BONUS);
      if (Tactics.freeFor(g, du.side, a) && attackDice(g, a, du.hex) > 2) fit.add(Tactician.BATTLEFIELD_SMOKE);
      for (Tactician t : fit) {
        int seen = 0; for (Tactician x : g.tacDiscard) if (x == t) seen++;
        if (!g.privateTac() && !g.option(Game.REACT_SEEN)) for (Tactician x : g.tacHands.get(a.side)) if (x == t) seen++;
        if (seen < t.count) return true;
      }
      return false;
    }
    boolean canRetire(Game g, Piece c) {
      RetreatProc rp = new RetreatProc(c.id, 0, false, false, null, true); rp.left = 2;
      return !rp.retreatOptions(g, c).isEmpty();
    }
    /** Hasty Square: as forming square, but no Command card goes on the track (a square counter is still needed). */
    /** Inspired Tacticians' Hasty Square: in square under a spare marker (no Command card, no slot on the track); the
     *  attacking cavalry's Break The Square may not be played in this combat. */
    static void spareSquare(Game g, Piece du, Piece a) {
      int n = 0; for (Piece p : g.pieces) if (!p.gone && p.side == du.side && p.squareSlot >= 200 && p.squareSlot < FlankMarch.DIE_SQUARE) n++;
      du.squareSlot = 200 + n + 1;
      g.log("log.it.spareSquare", Msg.p(du));
      if (a.tac == Tactician.BREAK_THE_SQUARE) { a.tac = null; g.log("log.it.btsCancelled", Msg.p(a)); }
    }
    boolean canHastySquare(Game g, Piece inf, Piece cav) {
      if (SpecialRules.sr(inf, "nosquare")) return false;   // MM05, ML01 (SCEN_1117)
      Terrain t = g.board.terrain(inf.hex);
      if (t == Terrain.TOWN || t == Terrain.CHURCH || t == Terrain.MARSH) return false;
      if (g.board.hasFieldWorks(inf.hex) && g.board.fieldWorksBetween(inf.hex, cav.hex)) return false;
      if (g.option(Game.SQ_SPARE) && !Inspired.on(g)) return true;   // any spare marker, never a place on the track
      return g.freeSquareSlot(inf.side) >= 0;
    }
    boolean canFormSquare(Game g, Piece inf, Piece cav) {
      if (SpecialRules.sr(inf, "nosquare")) return false;   // MM05, ML01 (SCEN_1117)
      Terrain t = g.board.terrain(inf.hex);
      if (t == Terrain.TOWN || t == Terrain.CHURCH || t == Terrain.MARSH) return false;
      if (FlankMarch.usesDie(g, inf)) return FlankMarch.canSquare(g, inf) && !(g.board.hasFieldWorks(inf.hex) && g.board.fieldWorksBetween(inf.hex, cav.hex));   // GX02: an order die, not a card
      if (NationalRules.battalionMass(g, inf)) return NationalRules.massCounters(g, inf.side) < g.scenario.cards.get(inf.side)
          && !(g.board.hasFieldWorks(inf.hex) && g.board.fieldWorksBetween(inf.hex, cav.hex));
      if (Solo.cdg(g)) { if (g.solo.level(g, inf.side) <= (Epic.on(g) ? (g.option(SQUARE_KEEPS_CARD) ? 1 : 0) : 2)) return false; }   // CDG: by the Max Hand Size (Grand Battles: the CIC's display)
      else if (GrandBattle.on(g) || TwoBoards.four(g)) { if (!GrandBattle.canSquare(g, inf)) return false; }
      else if (g.solo == null && g.hands.get(inf.side).size() <= (TwoBoards.on(g) ? 1 : Epic.on(g) ? (g.option(SQUARE_KEEPS_CARD) ? 1 : 0) : 2)) return false;   // EPIC: a square even with one card in hand (new games, Mark's ruling of 6 Nov 2026: not the last card); McGilchrist two players: he keeps one
      if (g.board.hasFieldWorks(inf.hex) && g.board.fieldWorksBetween(inf.hex, cav.hex)) return false;
      Integer max = g.scenario.squareMax.get(inf.side);
      if (max != null && !g.option(Game.SQ_SPARE) && g.cardSquares(inf.side) >= max) return false;   // EPIC16: the Spanish, four Command cards at a time (SQ_SPARE: the track's places)
      return g.freeSquareSlot(inf.side) >= 0;
    }

    @Override public Decision run(Game g) {
      Piece a = g.piece(attId);
      while (true) {
        if (g.procs.peek() != this || g.phase == Game.Phase.OVER) return null;
        switch (stage) {
          case 0: {
            attStart = a.hex;
            Piece du = g.unitAt(target), dl = g.leaderAt(target);
            if (du == null && dl == null) return null;
            defIsLeader = du == null; defId = du != null ? du.id : dl.id;
            Msg.P what = Msg.p(du != null ? du : dl);
            List<Object> ca = new ArrayList<>();
            for (Integer id : cac) ca.add(Msg.p(g.piece(id)));
            String k = bonus ? "log.bonusAttack" : "log.meleeAttack";
            if (cac.isEmpty()) g.log(k, Msg.p(a), what, target); else g.log(k + "CA", Msg.p(a), what, target, Msg.join(ca));
            if (du == null && dl != null && g.option(Game.SHAKEDOWN_1110C)) {   // a lone Leader attacked: Battlefield Smoke (Mark, 10 Nov 2026)
              List<String> r = responses(g, a, dl);
              if (noCards(g, dl.side)) r.clear();   // a standing instruction: no reaction cards (fix 6)
              if (g.defenderConfirms()) {   // Confirmed rolls: the defender always confirms
                stage = 1;
                Decision d = g.dec(Kind.RESPOND, dl.side, "prompt.respondAttack", dl.side, Msg.p(dl), Msg.p(a), attackDice(g, a, target));
                d.options.add("NONE"); d.options.addAll(r); d.pieces.add(dl.id);
                return d;
              }
              boolean skip = g.option(REACT_PAUSE) && (g.skippingFirstStrike(dl.side) || noCards(g, dl.side));
              if (skip) { fsSkipped(g, dl.side); r.clear(); if (g.fsSkip.getOrDefault(dl.side, 0) == 1) g.fsSkipLeft.merge(dl.side, -1, Integer::sum); }
              boolean more = dice(g, a, a.hex, target, true, true, null) + cacDice(g, target) > 2;
              if (r.isEmpty() && (skip || !g.option(REACT_PAUSE) || !more || !RangedProc.smokePublic(g, a, dl))) { stage = 2; break; }
              stage = 1;
              Decision d = g.dec(Kind.RESPOND, dl.side, "prompt.respondAttack", dl.side, Msg.p(dl), Msg.p(a), attackDice(g, a, target));
              d.options.add("NONE"); d.options.addAll(r); d.pieces.add(dl.id);
              if (g.option(REACT_PAUSE)) { d.options.add("NONE:NEXT"); d.options.add("NONE:TURN"); d.options.add("NONE:ALWAYS"); }
              return d;
            }
            List<String> r = responses(g, a, du);
            String auto = du == null ? null : standingAnswer(g, du.side, r);   // the defender's standing instructions (fix 6)
            if (auto != null) {
              g.log("log.standingUsed." + auto, Msg.p(du));
              response = auto; if (g.option(Game.CONFIRM_ROLLS) && !strikesFirst(auto)) ackDue = true;   // the attacker sees the change
              stage = 2; break;
            }
            if (g.defenderConfirms() && du != null) {   // Confirmed rolls: the defender always confirms, card or not
              stage = 1;
              Decision d = g.dec(Kind.RESPOND, du.side, "prompt.respondAttack", du.side, Msg.p(du), Msg.p(a), attackDice(g, a, target));
              d.options.add("NONE"); d.options.addAll(r); d.pieces.add(du.id);
              return d;
            }
            if (g.option(REACT_PAUSE) && du != null) {
              boolean skip = g.skippingFirstStrike(du.side) || noCards(g, du.side);
              if (skip) {   // the player's standing choice: no pause for hidden reactions; public ones (square, retire) still asked
                fsSkipped(g, du.side);
                r.removeIf(x -> !x.equals("SQUARE") && !x.equals("RETIRE"));
                if (g.fsSkip.getOrDefault(du.side, 0) == 1) g.fsSkipLeft.merge(du.side, -1, Integer::sum);
              }
              if (r.isEmpty() && (skip || !(g.option(Game.REACT_FIT) ? hiddenReactionFits(g, a, du) : hiddenReactionPossible(g, a, du)))) { stage = 2; break; }
              stage = 1;
              Decision d = g.dec(Kind.RESPOND, du.side, "prompt.respondAttack", du.side, Msg.p(du), Msg.p(a), attackDice(g, a, target));
              d.options.add("NONE"); d.options.addAll(r); d.pieces.add(du.id);
              if (!skip) { d.options.add("NONE:NEXT"); d.options.add("NONE:TURN"); d.options.add("NONE:ALWAYS"); }
              return d;
            }
            if (r.isEmpty()) { stage = 2; break; }
            stage = 1;
            Decision d = g.dec(Kind.RESPOND, du.side, "prompt.respondAttack", du.side, Msg.p(du), Msg.p(a), attackDice(g, a, target));
            d.options.add("NONE"); d.options.addAll(r); d.pieces.add(du.id);
            return d;
          }
          case 1: return null; // waiting for RESPOND (accept advances)
          case 61: return null; // waiting for the battle back choice
          case 2: {
            Piece du = defIsLeader ? null : g.piece(defId);
            if (defIsLeader && response.startsWith("TAC:BATTLEFIELD_SMOKE")) {   // a lone Leader's Battlefield Smoke (SHAKEDOWN_1110C)
              String[] so = Tactics.seatOf(response); response = "NONE";
              Tactics.spend(g, g.piece(defId).side, Tactician.BATTLEFIELD_SMOKE, a, so[1]); smoke = true;
            }
            if (defIsLeader) { attackLoneLeader(g, a); stage = 5; break; }
            if (response.startsWith("LOH:SIG:")) {   // a Leader of Honor's Signature Action (Cavalry Leader): paid, then the battle goes on
              String o = response; response = "NONE";
              Inspired.accept(g, o);
              if (g.procs.peek() != this) return null;   // paying first
            }
            if (response.startsWith("LOH:")) {   // a Leader of Honor's Coup de Main: free, then his card flips
              String[] lf = response.split(":");
              Inspired.Honor h = g.it.honors.get(Integer.parseInt(lf[2]));
              Tactician lt = Tactician.valueOf(lf[3]);
              g.tacUsedOn.add(du.id); g.noteTacOn(du, lt);
              Inspired.coup(g, h, lt, du);
              response = "NONE";
              switch (lt) {
                case HASTY_SQUARE: spareSquare(g, du, a); break;   // a spare Square marker, no slot on the track
                case FIRST_STRIKE: response = "FIRST_STRIKE"; stage = 63; continue;
                case CHARGE_IF_CHARGED: chargeIfCharged(g, a, du); stage = 5; continue;
                case LEADER_ORDERS_FALL_BACK: fellBack = true; if (g.option(Game.FALLBACK_AFTER)) { stage = 72; continue; } stage = 70; g.push(new RetreatProc(du.id, 0, false, true, a.side, true)); continue;
                default:
              }
            }
            if (response.startsWith("TAC:")) {
              String[] so = Tactics.seatOf(response);
              Tactician t = Tactician.valueOf(so[0].substring(4));
              Tactics.spend(g, du.side, t, t == Tactician.BATTLEFIELD_SMOKE ? a : du, so[1]);
              response = "NONE";
              switch (t) {
                case FIRST_STRIKE: case INFANTRY_COMBAT_FIRST: case ARTILLERY_CANISTER:
                  response = "FIRST_STRIKE"; stage = 63; continue;
                case CHARGE_IF_CHARGED: chargeIfCharged(g, a, du); stage = 5; continue;
                case LEADER_ORDERS_FALL_BACK:
                  fellBack = true;
                  if (g.option(Game.FALLBACK_AFTER)) { stage = 72; continue; }   // the dice first, then the fall back
                  stage = 70;
                  g.push(new RetreatProc(du.id, 0, false, true, a.side, true));
                  continue;
                case HASTY_SQUARE: case BREAK_THE_SQUARE: {
                  if (Inspired.on(g)) { if (!du.inSquare()) spareSquare(g, du, a); else { a.tac = null; g.log("log.it.btsCancelled", Msg.p(a)); } break; }   // the modified card
                  if (g.option(Game.SQ_SPARE)) { int k = g.spareSquareMarker(du.side); du.squareSlot = Game.HASTY_MARKER + k; g.log("log.hastySpare", Msg.p(du)); break; }
                  int i = g.freeSquareSlot(du.side); du.squareSlot = i + 1;
                  g.log("log.formsSquare", Msg.p(du), du.squareSlot); break;
                }
                case BATTLEFIELD_SMOKE: smoke = true; break;
                default: du.tac = t;   // Cavalry Leader, Battle Back Bonus
              }
            }
            if ("RETIRE".equals(response)) { retireAndReform(g, a, du); stage = 5; break; }
            if ("SQUARE".equals(response)) formSquare(g, du, a);
            stage = 21;
            if (ackDue) {   // Confirmed rolls: the attacker acknowledges the defender's change, then the combat goes on
              ackDue = false;
              boolean sqFirst = du.inSquare() && a.arm() == Arm.CAVALRY;
              int n = sqFirst ? dice(g, du, du.hex, a.hex, true, false, null) : attackDice(g, a, target);
              if (smoke && !sqFirst) n = Math.min(n, 2);
              g.push(sqFirst ? new AckProc(a.side, du.id, n, a.id) : new AckProc(a.side, a.id, n)); return null;
            }
            break;
          }
          case 21: {
            Piece du = g.piece(defId);
            if (du.gone || !target.equals(du.hex)) { stage = 5; break; }
            if (du.inSquare() && a.arm() == Arm.CAVALRY) { strikeFirst(g, du, a, true); stage = 3; break; }
            if ("FIRST_STRIKE".equals(response)) {
              if (Solo.cdg(g)) g.solo.removeFs(g, du.side); else g.hands.get(du.side).remove(Card.FIRST_STRIKE);   // CDG: the face-up one, its slot refilled at the end of the turn
              g.discard.add(Card.FIRST_STRIKE); g.firstStrikeDraws.add(du.side);
              g.log("log.playsFirstStrike", du.side);
              stage = 63; break;
            }
            stage = 4; break;
          }
          case 3: {
            if (a.gone || !attStart.equals(a.hex)) {
              if (!cac.isEmpty()) g.log("log.caLost");
              return null;
            }
            // Break The Square, as its text says (games from 0.1.71): the cavalry survived the square's battle and can still
            // attack; it then rolls its full dice
            Piece sq = g.piece(defId);
            if (!btsAsked && Tactics.timing2(g) && !defIsLeader && a.arm() == Arm.CAVALRY && !sq.gone && target.equals(sq.hex) && sq.inSquare() && a.tac == null) {
              btsAsked = true;
              if (!Tactics.forAttack(g, a.side, Tactics.Window.SQUARE_BATTLED, a, true, target).isEmpty()) { g.push(new Tactics.WindowProc(Tactics.Window.SQUARE_BATTLED, a.side, a.id, true, target)); break; }
            }
            stage = 4; break;
          }
          case 4: {
            Piece du = g.piece(defId);
            if (du.gone || !target.equals(du.hex)) { stage = 5; break; }
            attackRoll(g, a, du);
            stage = 45; break;
          }
          case 45: {
            Piece du = g.piece(defId);
            boolean vacated = du.gone || !target.equals(du.hex);
            if (vacated) { stage = 5; break; }
            boolean bb = !"FIRST_STRIKE".equals(response) && !(du.inSquare() && a.arm() == Arm.CAVALRY) && !a.gone && attStart.equals(a.hex);
            // Battle Back Bonus in the strict sequence (Mark, 5 Nov 2026; games from 0.1.69): offered when the defender
            // decides to battle back, after the attacker's melee, its hits and any retreat
            List<String> bbb = bb && dice(g, du, du.hex, a.hex, true, false, null) > 0 ? battleBackCards(g, du) : Collections.emptyList();
            boolean confirmBb = g.option(Game.CONFIRM_ROLLS);   // Confirmed rolls: the defender sets up and confirms his battle back
            boolean ask = confirmBb || g.option(Game.BB_ASK) || g.option(Game.HOLD_END) || (g.option(REACT_PAUSE) && g.bbTurn.getOrDefault(du.side, -1) != g.turn);
            if (bb && dice(g, du, du.hex, a.hex, true, false, null) > 0 && (ask || !bbb.isEmpty())) {
              stage = 61;   // battle back is the defender's choice
              Decision d = g.dec(Kind.BATTLE_BACK, du.side, "prompt.battleBack", Msg.p(du), Msg.p(a), dice(g, du, du.hex, a.hex, true, false, null));
              d.options.add("BB:YES"); for (String o : bbb) d.options.add("BB:" + o); d.options.add("BB:NO"); if (g.option(REACT_PAUSE) && !confirmBb && !g.option(Game.HOLD_END) && !g.option(Game.BB_ASK)) d.options.add("BB:TURN");   // (boardgame pace with a v4 player: each battle back answered, and rolled, by its player)
              d.pieces.add(du.id); d.hexes.add(a.hex);
              return d;
            }
            if (bb) { stage = 6; break; }
            return null;
          }
          case 71: return null;   // the fall-back roll done (FALLBACK_ONCE)
          case 73: return null;   // FALLBACK_AFTER: rolled, the fall back (if any) follows
          case 72: { // FALLBACK_AFTER (Mark, 16 Nov 2026, Corunna [t5.4.193]): the attack rolls on the unit where it stands (only unit
            // symbols hit), its hits and the Leader check come first, and then the unit, if it survives, falls back. If the
            // unit is eliminated, its Leader checks alone and, surviving, retreats as any Leader left alone. No advance.
            stage = 73;
            Piece du = g.piece(defId);
            if (!du.gone && !a.gone) {
              int n = dice(g, a, a.hex, target, du, true, true, null) + cacDice(g, target, du);
              if (smoke) n = Math.min(n, 2);
              n = agreed(g, a, n);
              List<Face> f = g.rollDice(n);
              spendAttackCard(g, a);
              int hits = countHits(f, SpecialRules.hitArm(g, du), false, false);
              g.attackFrom = a.hex; Roll r = new Roll(a.side, Msg.of("roll.attacks", Msg.p(a), Msg.p(du)), f, du.id); r.hitFaces = hitFaces(SpecialRules.hitArm(g, du), false, false); addRoll(g, r);
              r.result = Msg.of("res.hitsFlags", hits, 0);
              g.log("log.fallBackRollFirst", Msg.p(a), n, Msg.dice(f), hits);
              if (hits < du.blocks) { RetreatProc fb = new RetreatProc(du.id, 0, false, true, a.side, true); fb.rollChecked = hits > 0; g.push(fb); }   // the fall back, after the hits and the Leader check
              resolveOnUnit(g, du, hits, 0, a.side, false);
            }
            return null;
          }
          case 70: { // Leader Orders a Fall Back: the attack still rolls, only unit symbols hit; no advance
            // FALLBACK_ONCE (cc-ue-issues #16, #19; Mark, 16 Nov 2026): rolled once. Before, the procedure stayed at this stage,
            // and each Leader check the roll called for brought it back here to roll again (three rolls at Roliça)
            if (g.option(Game.FALLBACK_ONCE)) stage = 71;
            Piece du = g.piece(defId);
            if (!du.gone && !a.gone) {
              // ANSWERS_1110 (Mark, 10 Nov 2026): the dice are those of the attack on the hex originally targeted (its
              // terrain, melee range), not on the hex the unit fell back to; before, the hex fallen back to. The hex attacked
              // decides for every unit in the attack (Q38): the Combined Arms dice (cacDice on target) and Cavalry Charge's
              // town and church check (dice() reads the target hex's terrain); Answers2Test checks both
              boolean orig = g.option(Game.ANSWERS_1110);
              int n = orig ? dice(g, a, a.hex, target, du, true, true, null) + cacDice(g, target, du) : dice(g, a, a.hex, du.hex, true, true, null) + cacDice(g, du.hex);
              if (smoke) n = Math.min(n, 2);
              n = agreed(g, a, n);
              List<Face> f = g.rollDice(n);
              spendAttackCard(g, a);   // a one-combat Leader card is used (LEADER_ONE)
              int hits = countHits(f, SpecialRules.hitArm(g, du), false, false);
              g.attackFrom = a.hex; Roll r = new Roll(a.side, Msg.of("roll.attacks", Msg.p(a), Msg.p(du)), f, du.id); r.hitFaces = hitFaces(SpecialRules.hitArm(g, du), false, false); addRoll(g, r);
              r.result = Msg.of("res.hitsFlags", hits, 0);
              g.log("log.fallBackRoll", Msg.p(a), n, Msg.dice(f), hits);
              if (g.option(FALLBACK_STAY) && hits >= du.blocks) {   // eliminated as it fell back: its Leader, who fell back with it, checks and stays
                Hex at = du.hex; Piece ld = g.leaderAt(at); boolean had = ld != null && ld.side == du.side;
                applyHits(g, du, hits, a.side); g.eliminate(du, a.side, "eliminated");
                if (g.phase != Game.Phase.OVER && had) leaderCheckSoon(g, du, at, a.side, true, true);
              } else resolveOnUnit(g, du, hits, 0, a.side, false);
            }
            return null;
          }
          case 5: { // successful melee? advance
            if (a.gone || !attStart.equals(a.hex)) return null;
            if (g.occupied(target)) return null;
            // Inspired Infantry Leader, by its own timing (games from 0.1.69): after a melee in which the enemy is eliminated or retreats
            if (!iilAsked && !bonus && a.tac == null) {
              iilAsked = true;
              if (!Tactics.forAttack(g, a.side, Tactics.Window.MELEE_WON, a, true, target).isEmpty()) { g.push(new Tactics.WindowProc(Tactics.Window.MELEE_WON, a.side, a.id, true, target)); break; }
            }
            btl = !bonus && SpecialRules.breakLine(g, a, target) && (a.arm() == Arm.CAVALRY || (a.arm() == Arm.INFANTRY && !a.inSquare())) && !g.impassable(target, a) && !Game.isGarrison(a);   // PF02: Breaking the Line
            boolean canAdvance = btl || (a.arm() == Arm.CAVALRY || (a.arm() == Arm.INFANTRY && !a.inSquare())) && !(a.joinedUnorderedLeader && !g.option(Game.REVIEW_1118))   // REVIEW_1118 (Mark, 18 Nov 2026): a unit that joined a Leader may Take Ground either way
                && !g.impassable(target, a) && !SpecialRules.noClimb(g, a, target) && !SpecialRules.fwCross(g, a.hex, target) && !Game.isGarrison(a) && !a.fwCrossed   // a unit that crossed field works this turn does not take ground; GG01 (SCEN_1123B)
                && !(g.option(Game.STOP_HALT) && a.turnFrom != null && !a.turnFrom.equals(a.hex) && g.stopsAt(a.hex, a));   // nor one stopped by the terrain it moved into (STOP_HALT)
            if (!canAdvance) return null;
            stage = 51;
            Decision d = g.dec(Kind.ADVANCE, a.side, a.arm() == Arm.CAVALRY && !bonus && !SpecialRules.dismounted(g, a) ? "prompt.breakthrough" : "prompt.takeGround", Msg.p(a));
            d.hexes.add(target); d.canDecline = !impetuousCav(g, a); d.pieces.add(a.id);
            return d;
          }
          case 51: return null; // waiting
          case 52: { // breakthrough extra hex
            stage = 521;
            Decision d = g.dec(Kind.ADVANCE, a.side, "prompt.extraHex", Msg.p(a));
            d.hexes.addAll(breakthroughHexes(g, a)); d.canDecline = !impetuousCav(g, a); d.pieces.add(a.id);
            if (d.hexes.isEmpty()) { stage = 53; break; }
            return d;
          }
          case 521: return null;
          case 522: {   // Cavalry Forward on the breakthrough (games from 0.1.71): one hex more, if the card was not used to move
            if (cfBreak && !forwardUsed) { forwardUsed = true; stage = 52; break; }
            if (!cfAsked && !forwardUsed && a.tac == null && !extraHexes(g, a).isEmpty() && !Tactics.forAttack(g, a.side, Tactics.Window.BREAKTHROUGH, a, true, a.hex).isEmpty()) {
              cfAsked = true; g.push(new Tactics.WindowProc(Tactics.Window.BREAKTHROUGH, a.side, a.id, true, a.hex));
              break;
            }
            if (cfAsked && !forwardUsed && a.tac == Tactician.CAVALRY_FORWARD) { cfBreak = true; break; }
            stage = 53; break;
          }
          case 53: { // bonus attack
            stage = 99;
            Terrain t = g.board.terrain(a.hex);
            if (!btl && (g.option(Game.IIL_LIGHT) ? Game.entryStopsBattle(a, t) : (t == Terrain.FOREST || t == Terrain.TOWN || t == Terrain.CHURCH))) return null;   // PF02 Breaking the Line: the second melee as the rule gives it   // IIL_LIGHT: Light Infantry may battle from a forest it took (taking ground follows the move rules)
            List<Hex> tg = new ArrayList<>();
            for (Hex n : g.board.neighbours(a.hex)) {
              Piece u = g.unitAt(n), l = g.leaderAt(n);
              if ((u != null && u.side != a.side) || (u == null && l != null && l.side != a.side)) if (diceVs(g, a, a.hex, n, true, true) > 0) tg.add(n);
            }
            if (tg.isEmpty()) return null;
            stage = 531;
            Decision d = g.dec(Kind.BONUS_ATTACK, a.side, "prompt.bonus", Msg.p(a));
            d.hexes.addAll(tg); d.canDecline = true; d.pieces.add(a.id);
            return d;
          }
          case 531: return null;
          case 63: {   // the defender strikes first
            Piece du = g.piece(defId);
            if (!fsSmokeAsked && g.option(Game.FIX_1111B) && !du.gone && !a.gone) {
              fsSmokeAsked = true;
              int n = dice(g, du, du.hex, a.hex, true, false, null);
              boolean confirm = g.option(Game.CONFIRM_ROLLS) && !(g.option(Game.BB_NOCONFIRM) && n == 0);   // Confirmed rolls: the attacker always sees the first strike coming (BB_NOCONFIRM: not one with no dice)
              if (n > 0 || !g.option(Game.BB_NOCONFIRM)) if (n > 2 || confirm) {
                List<String> r = n > 2 ? RangedProc.smokeOptions(g, du, a) : new ArrayList<>();
                boolean skip = !confirm && g.option(REACT_PAUSE) && g.skippingFirstStrike(a.side);
                if (skip) r.clear();
                if (confirm || !r.isEmpty() || (!skip && g.option(REACT_PAUSE) && RangedProc.smokePublic(g, du, a))) {
                  stage = 64;
                  Decision d = g.dec(Kind.RESPOND, a.side, "prompt.smokeFirstStrike", a.side, Msg.p(du), Msg.p(a), n);
                  d.options.add("NONE"); d.options.addAll(r); d.pieces.add(a.id); d.hexes.add(du.hex);
                  return d;
                }
              }
            }
            strikeFirst(g, du, a, false); stage = 3; break;
          }
          case 64: return null;   // waiting for the attacker's Battlefield Smoke answer
          case 6: { // battle back
            Piece du = g.piece(defId);
            if (!bbSmokeAsked && g.option(Game.FIX_1111) && !du.gone && !a.gone) {
              bbSmokeAsked = true;
              int n = dice(g, du, du.hex, a.hex, true, false, null);
              // Confirmed rolls: the attacker always sees the battle back coming; BB_NOCONFIRM: not when there is nothing to
              // see (no dice: reported in the log and status strip) nor a Battle Back Bonus battle back (Mark, 23 Nov 2026)
              boolean confirm = g.option(Game.CONFIRM_ROLLS) && !(g.option(Game.BB_NOCONFIRM) && (n == 0 || du.tac == Tactician.BATTLE_BACK_BONUS));
              if (n > 0 || !g.option(Game.BB_NOCONFIRM)) if (n > 2 || confirm) {
                List<String> r = n > 2 ? RangedProc.smokeOptions(g, du, a) : new ArrayList<>();   // the card of the unit battled back against, on the unit battling back
                boolean skip = !confirm && g.option(REACT_PAUSE) && g.skippingFirstStrike(a.side);
                if (skip) r.clear();
                if (confirm || !r.isEmpty() || (!skip && g.option(REACT_PAUSE) && RangedProc.smokePublic(g, du, a))) {
                  stage = 62;
                  Decision d = g.dec(Kind.RESPOND, a.side, "prompt.smokeBattleBack", a.side, Msg.p(du), Msg.p(a), n);
                  d.options.add("NONE"); d.options.addAll(r); d.pieces.add(a.id); d.hexes.add(du.hex);
                  return d;
                }
              }
            }
            battleBack(g, du, a);
            stage = 99; break;
          }
          default: return null;
        }
      }
    }

    /** The extra hexes after a breakthrough; impetuous British cavalry (GX02 Community option): those towards the nearest enemy. */
    List<Hex> breakthroughHexes(Game g, Piece a) {
      List<Hex> l = extraHexes(g, a);
      return Community.impetuousBritish(g, a) ? Community.towardsEnemy(g, a, l) : l;
    }
    List<Hex> extraHexes(Game g, Piece a) {
      List<Hex> l = new ArrayList<>();
      if (g.stopsAt(a.hex, a) || a.fwCrossed) return l;   // across field works: no further movement (Mark, 8 Nov 2026)
      Piece rider = g.leaderAt(a.hex); boolean carries = rider != null && rider.side == a.side;
      for (Hex n : g.board.neighbours(a.hex)) if (!g.impassable(n, a) && !SpecialRules.noClimb(g, a, n) && !SpecialRules.fwCross(g, a.hex, n) && g.unitAt(n) == null && (g.leaderAt(n) == null || (g.leaderAt(n).side == a.side && !(carries && g.option(CARDS_2611))))) l.add(n);   // with its Leader: not onto another Leader (two Leaders may not stack)
      return l;
    }

    void attackLoneLeader(Game g, Piece a, Piece... none) {
      Piece l = g.piece(defId);
      int n = dice(g, a, a.hex, target, true, true, null) + cacDice(g, target);
      if (smoke) n = Math.min(n, 2);   // Battlefield Smoke (SHAKEDOWN_1110C)
      n = agreed(g, a, n);
      List<Face> f = g.rollDice(n), first = null;
      spendAttackCard(g, a);   // a one-combat Leader card is used (LEADER_ONE)
      List<Face>[] lz = null;
      if (g.option(Game.REVIEW_1118) && SpecialRules.lancer(g, a) && count(f, Face.FLAG) > 0) {   // Melee table, Leader alone, Note 4 (Mark, 18 Nov 2026)
        List<Face> nf = new ArrayList<>();
        for (Face x : f) nf.add(x == Face.FLAG ? g.rollDie() : x);
        g.log("log.lancers", Msg.dice(f), Msg.dice(nf));
        lz = split(f, nf); first = f; f = nf;
      }
      g.attackFrom = a.hex; Roll r = new Roll(a.side, Msg.of("roll.attacks", Msg.p(a), Msg.p(l)), f, l.id); r.hitFaces = SABRES; addRoll(g, r);
      if (lz != null) { r.kept = lz[0]; r.reroll = lz[1]; r.thrown = thrown(first, f); }
      g.log("log.rollsAgainstLeader", Msg.p(a), n, Msg.p(l), Msg.dice(f));
      if (count(f, Face.SABRE) >= 1) { r.result = Msg.of("res.isHit", Msg.p(l)); g.eliminate(l, a.side, "hitInMelee"); }
      else { r.result = Msg.of("res.mustRetreat", Msg.p(l)); g.push(new LeaderRetreatProc(l.id, a.side)); }
    }

    int cacDice(Game g, Hex tgt) { return cacDice(g, tgt, g.unitAt(tgt)); }
    int cacDice(Game g, Hex tgt, Piece tu) {
      int n = 0;
      for (Integer id : cac) { Piece art = g.piece(id); if (!art.gone) n += dice(g, art, art.hex, tgt, tu, Board.distance(art.hex, tgt) == 1, true, null); }
      return n;
    }

    void retireAndReform(Game g, Piece a, Piece cav) {
      int n = agreed(g, a, dice(g, a, a.hex, target, true, true, null) + cacDice(g, target));
      List<Face> f = g.rollDice(n);
      spendAttackCard(g, a);   // a one-combat Leader card is used (LEADER_ONE)
      int hits = count(f, Face.CAVALRY);
      g.attackFrom = a.hex; Roll r = new Roll(a.side, Msg.of("roll.attacksRetire", Msg.p(a), Msg.p(cav)), f, cav.id); r.hitFaces = EnumSet.of(Face.CAVALRY); addRoll(g, r);
      r.result = Msg.of("res.retireHits", hits);
      g.log("log.retire", Msg.p(cav), Msg.p(a), n, Msg.dice(f), hits);
      Hex hex = cav.hex;
      int lost = applyHits(g, cav, hits, a.side);
      if (cav.blocks == 0) {
        boolean hadLeader = g.leaderAt(hex) != null;
        g.eliminate(cav, a.side, "eliminated"); if (g.phase == Game.Phase.OVER) return;
        if (hadLeader) leaderCheckSoon(g, cav, hex, a.side, true);
        return;
      }
      if (g.option(LEADER_PAUSE)) {   // the check (paused) follows the roll, before the retirement
        g.push(new RetreatProc(cav.id, 0, false, true, a.side, true));
        if (lost > 0) leaderCheckSoon(g, cav, hex, a.side, false);
        return;
      }
      // retire first, then leader check runs at the new hex? The check follows the roll: do it now.
      if (lost > 0) leaderCheck(g, cav, hex, a.side, false);
      if (g.phase == Game.Phase.OVER) return;
      RetreatProc rp = new RetreatProc(cav.id, 0, false, true, a.side, true);
      g.push(rp);
    }

    void formSquare(Game g, Piece inf, Piece cav) {
      if (FlankMarch.usesDie(g, inf)) { FlankMarch.formSquare(g, inf); return; }   // GX02: the Prussians place an order die
      if (NationalRules.battalionMass(g, inf)) {
        inf.squareSlot = 100 + NationalRules.massCounters(g, inf.side) + 1;
        g.log("log.battalionMass", Msg.p(inf)); return;
      }
      Card[] tr = g.squareTrack.get(inf.side);
      int i = g.freeSquareSlot(inf.side);
      Card c;
      if (Solo.cdg(g)) c = g.solo.squareCard(g, inf.side);   // CDG: the Max Hand Size falls; a random card by the chart (Grand Battles: the CIC's display)
      else if (GrandBattle.on(g) || TwoBoards.four(g)) c = GrandBattle.squareCard(g, inf, i);   // the unit's commander's card (or the CIC's)
      else if (g.solo != null) c = null;   // Power of Three: no Command card goes to the track
      else { List<Card> hand = g.hands.get(inf.side); c = hand.remove(g.randCard(hand)); }
      tr[i] = c; inf.squareSlot = i + 1;
      g.log("log.formsSquare", Msg.p(inf), inf.squareSlot);
    }

    /** Square fighting first, or First Strike. */
    void strikeFirst(Game g, Piece def, Piece a, boolean square) {
      List<Object> why = new ArrayList<>();
      int n = dice(g, def, def.hex, a.hex, g.unitAt(a.hex), true, false, why, !square);
      if (fsSmoke && !square && n > 2) n = 2;   // Battlefield Smoke (FIX_1111B)
      n = agreed(g, def, n);
      if (n <= 0) { g.log("log.noDice", Msg.p(def)); return; }
      List<Face> f = g.rollDice(n), first = null;
      List<Face>[] lz = null;
      if (!square && g.option(Game.REVIEW_1118) && SpecialRules.lancer(g, def) && !a.type.is(Trait.CUIRASSIER) && count(f, Face.FLAG) > 0) {   // Lancers: "when attacking or First Strike" (rules review, 18 Nov 2026)
        List<Face> nf = new ArrayList<>();
        for (Face x : f) nf.add(x == Face.FLAG ? g.rollDie() : x);
        g.log("log.lancers", Msg.dice(f), Msg.dice(nf));
        lz = split(f, nf); first = f; f = nf;
      }
      int hits = countHits(f, SpecialRules.hitArm(g, a), true, sabres(g, def));
      int flags = count(f, Face.FLAG);
      g.attackFrom = def.hex; Roll r = new Roll(def.side, Msg.of(square ? "roll.squareFirst" : "roll.strikesFirst", Msg.p(def)), f, a.id); r.hitFaces = hitFaces(SpecialRules.hitArm(g, a), true, sabres(g, def)); addRoll(g, r);
      if (lz != null) { r.kept = lz[0]; r.reroll = lz[1]; r.thrown = thrown(first, f); }
      r.result = Msg.of("res.hitsFlags", hits, flags);
      // First Strike: its dice itemised, as an attack's are (Mark, P406 Halle, 4 Dec 2026 [t4.4.153]: "PR line do not get +1
      // for standing with First Strike" - it had: 3 blocks, +1 Prussian Line Infantry, but the line said only "4 dice")
      if (square) g.log(flags > 0 ? "log.squareFirstBounce" : "log.squareFirst", Msg.p(def), n, Msg.dice(f), hits, flags);
      else g.log("log.strikesFirst", Msg.p(def), n, Msg.dice(f), hits, flags, whyOf(why, n));
      resolveOnUnit(g, a, hits, flags, def.side, square);
    }

    void attackRoll(Game g, Piece a, Piece du) {
      List<Object> why = new ArrayList<>();
      int base = dice(g, a, a.hex, target, true, true, why);
      int art = cacDice(g, target);
      int n = base + art;
      if (smoke && n > 2) { n = 2; why.add(Msg.of("why.smoke")); }
      n = agreed(g, a, n);
      if (n <= 0) { g.log("log.noDice", Msg.p(a)); return; }   // no dice: nothing is rolled, no effects (Rolica playtest)
      List<Face> f = g.rollDice(n), first = null;
      spendAttackCard(g, a);   // a one-combat Leader card is used (LEADER_ONE)
      List<Face>[] lz = null;
      if (SpecialRules.lancer(g, a) && !du.type.is(Trait.CUIRASSIER) && count(f, Face.FLAG) > 0) {
        List<Face> nf = new ArrayList<>();
        for (Face x : f) nf.add(x == Face.FLAG ? g.rollDie() : x);
        g.log("log.lancers", Msg.dice(f), Msg.dice(nf));
        lz = split(f, nf);
        first = f; f = nf;
      }
      int hits = countHits(f, SpecialRules.hitArm(g, du), true, sabres(g, a));
      int flags = count(f, Face.FLAG);
      g.attackFrom = a.hex; Roll r = new Roll(a.side, Msg.of("roll.attacks", Msg.p(a), Msg.p(du)), f, du.id); r.hitFaces = hitFaces(SpecialRules.hitArm(g, du), true, sabres(g, a)); addRoll(g, r);
      if (lz != null) { r.kept = lz[0]; r.reroll = lz[1]; r.thrown = thrown(first, f); }
      r.result = Msg.of("res.hitsFlags", hits, flags);
      if (art > 0) why.add(Msg.of("why.combinedArms", art));
      g.log(n >= 2 && hits == n && flags == 0 ? "log.meleeRollAll" : "log.meleeRoll", Msg.p(a), n, whyOf(why, n), Msg.dice(f), hits, flags);
      resolveOnUnit(g, du, hits, flags, a.side, bounces(g, a, du));
    }

    /** Charge if Charged: both cavalry units roll and battle at the same time; hits, then retreats, at once. */
    void chargeIfCharged(Game g, Piece a, Piece du) {
      int na = dice(g, a, a.hex, target, true, true, null) + cacDice(g, target), nd = dice(g, du, du.hex, a.hex, true, !g.option(CARDS_2611), null);   // the defender: no bonus from the attacker's card
      if (smoke) na = Math.min(na, 2);
      na = agreed(g, a, na);
      List<Face> ra0 = g.rollDice(na), fa = lancerReroll(g, a, du, ra0), rd0 = g.rollDice(nd), fd = lancerReroll(g, du, a, rd0);
      spendAttackCard(g, a);   // a one-combat Leader card is used (LEADER_ONE)
      int ha = countHits(fa, SpecialRules.hitArm(g, du), true, sabres(g, a)), fla = count(fa, Face.FLAG);
      int hd = countHits(fd, SpecialRules.hitArm(g, a), true, sabres(g, du)), fld = count(fd, Face.FLAG);
      Roll ra = new Roll(a.side, Msg.of("roll.attacks", Msg.p(a), Msg.p(du)), fa, du.id); ra.result = Msg.of("res.hitsFlags", ha, fla); addRoll(g, ra);
      Roll rd = new Roll(du.side, Msg.of("roll.chargeIfCharged", Msg.p(du)), fd, a.id); rd.result = Msg.of("res.hitsFlags", hd, fld); addRoll(g, rd);
      ra.hitFaces = hitFaces(SpecialRules.hitArm(g, du), true, sabres(g, a)); rd.hitFaces = hitFaces(SpecialRules.hitArm(g, a), true, sabres(g, du));
      ra.thrown = thrown(ra0, fa); rd.thrown = thrown(rd0, fd);
      if (fa != ra0) { List<Face>[] z = split(ra0, fa); ra.kept = z[0]; ra.reroll = z[1]; }
      if (fd != rd0) { List<Face>[] z = split(rd0, fd); rd.kept = z[0]; rd.reroll = z[1]; }
      g.log("log.chargeIfCharged", Msg.p(a), Msg.dice(fa), ha, fla, Msg.p(du), Msg.dice(fd), hd, fld);
      g.attackFrom = a.hex;
      resolveOnUnit(g, du, ha, fla, a.side, false);
      if (g.phase == Game.Phase.OVER) return;
      g.attackFrom = du.hex;
      resolveOnUnit(g, a, hd, fld, du.side, false);
    }
    /** The dice that stood and the re-rolled ones, from the roll before and after the flags were re-rolled. */
    @SuppressWarnings("unchecked")
    static List<Face>[] split(List<Face> before, List<Face> after) {
      List<Face> kept = new ArrayList<>(), again = new ArrayList<>();
      for (int i = 0; i < before.size(); i++) (before.get(i) == Face.FLAG ? again : kept).add(after.get(i));
      return new List[] { kept, again };
    }
    static List<Face> lancerReroll(Game g, Piece who, Piece vs, List<Face> f) {
      if (!SpecialRules.lancer(g, who) || vs.type.is(Trait.CUIRASSIER) || count(f, Face.FLAG) == 0) return f;
      List<Face> nf = new ArrayList<>(); for (Face x : f) nf.add(x == Face.FLAG ? g.rollDie() : x);
      g.log("log.lancers", Msg.dice(f), Msg.dice(nf));
      return nf;
    }

    void battleBack(Game g, Piece du, Piece a) {
      int n = dice(g, du, du.hex, a.hex, true, false, null);
      if (bbSmoke && n > 2) n = 2;   // Battlefield Smoke (FIX_1111)
      n = agreed(g, du, n);
      if (n <= 0) { g.log("log.noDice", Msg.p(du)); return; }
      List<Face> f = g.rollDice(n);
      int hits = countHits(f, SpecialRules.hitArm(g, a), true, sabres(g, du));
      int flags = count(f, Face.FLAG);
      g.attackFrom = du.hex; Roll r = new Roll(du.side, Msg.of("roll.battlesBack", Msg.p(du)), f, a.id); r.hitFaces = hitFaces(SpecialRules.hitArm(g, a), true, sabres(g, du)); addRoll(g, r);
      r.result = Msg.of("res.hitsFlags", hits, flags);
      g.log("log.battlesBack", Msg.p(du), n, Msg.dice(f), hits, flags);
      if (du.tac == Tactician.BATTLE_BACK_BONUS || du.tac == Tactician.CAVALRY_LEADER) du.tacSpent = true;   // used (read only with CARDS_2611)
      resolveOnUnit(g, a, hits, flags, du.side, bounces(g, du, a));
    }

    @Override public boolean accept(Game g, Action act) {
      Piece a = g.piece(attId);
      switch (stage) {
        case 1: {
          if (act.type != Action.Type.RESPOND) return false;
          Piece du = g.piece(defId);
          String ans = act.arg(0);
          if (g.option(REACT_PAUSE) && ans.startsWith("NONE:")) {   // decline, and skip the pauses: next combat too / this turn / until asked again
            int m = ans.equals("NONE:NEXT") ? 1 : ans.equals("NONE:TURN") ? 2 : ans.equals("NONE:ALWAYS") ? 3 : 0;
            if (m == 0) return false;
            g.fsSkip.put(du.side, m); if (m == 1) g.fsSkipLeft.put(du.side, 1); if (m == 2) g.fsSkipTurn.put(du.side, g.turn);
            g.log("log.fsSkip" + m, du.side);
            response = "NONE"; stage = 2; return true;
          }
          List<String> r = responses(g, a, du); r.add(0, "NONE");
          if (!r.contains(ans)) return false;
          if (g.option(Game.CONFIRM_ROLLS) && !ans.equals("NONE") && !strikesFirst(ans)) ackDue = true;   // the attacker sees the change
          response = ans; stage = 2; return true;
        }
        case 64: {   // the attacker's Battlefield Smoke against the first strike (FIX_1111B)
          if (act.type != Action.Type.RESPOND) return false;
          Piece du = g.piece(defId);
          String ans = act.arg(0);
          if (g.option(REACT_PAUSE) && ans.startsWith("NONE:")) {
            int m = ans.equals("NONE:NEXT") ? 1 : ans.equals("NONE:TURN") ? 2 : ans.equals("NONE:ALWAYS") ? 3 : 0;
            if (m == 0) return false;
            g.fsSkip.put(a.side, m); if (m == 1) g.fsSkipLeft.put(a.side, 1); if (m == 2) g.fsSkipTurn.put(a.side, g.turn);
            g.log("log.fsSkip" + m, a.side);
            stage = 63; return true;
          }
          if (ans.equals("NONE")) { stage = 63; return true; }
          if (!RangedProc.smokeOptions(g, du, a).contains(ans)) return false;
          String[] so = Tactics.seatOf(ans);
          Tactics.spend(g, a.side, Tactician.BATTLEFIELD_SMOKE, du, so[1]);
          fsSmoke = true; stage = 63;
          if (g.option(Game.CONFIRM_ROLLS)) g.push(new AckProc(du.side, du.id, Math.min(2, dice(g, du, du.hex, a.hex, true, false, null))));   // the defender sees it
          return true;
        }
        case 62: {   // the attacker's Battlefield Smoke against the battle back (FIX_1111)
          if (act.type != Action.Type.RESPOND) return false;
          Piece du = g.piece(defId);
          String ans = act.arg(0);
          if (g.option(REACT_PAUSE) && ans.startsWith("NONE:")) {
            int m = ans.equals("NONE:NEXT") ? 1 : ans.equals("NONE:TURN") ? 2 : ans.equals("NONE:ALWAYS") ? 3 : 0;
            if (m == 0) return false;
            g.fsSkip.put(a.side, m); if (m == 1) g.fsSkipLeft.put(a.side, 1); if (m == 2) g.fsSkipTurn.put(a.side, g.turn);
            g.log("log.fsSkip" + m, a.side);
            stage = 6; return true;
          }
          if (ans.equals("NONE")) { stage = 6; return true; }
          if (!RangedProc.smokeOptions(g, du, a).contains(ans)) return false;
          String[] so = Tactics.seatOf(ans);
          Tactics.spend(g, a.side, Tactician.BATTLEFIELD_SMOKE, du, so[1]);
          bbSmoke = true; stage = 6;
          if (g.option(Game.CONFIRM_ROLLS)) g.push(new AckProc(du.side, du.id, Math.min(2, dice(g, du, du.hex, a.hex, true, false, null))));   // the defender sees it
          return true;
        }
        case 61: {
          if (act.type != Action.Type.RESPOND || !act.arg(0).startsWith("BB:")) return false;
          Piece du = g.piece(defId);
          if (act.arg(0).startsWith("BB:LOH:")) {   // a Leader of Honor's Battle Back Bonus: paid, then battle back
            String o = act.arg(0).substring(3);
            if (!battleBackCards(g, du).contains(o)) return false;
            Inspired.accept(g, o);
            stage = 6; return true;
          }
          if (act.arg(0).startsWith("BB:TAC:")) {   // Battle Back Bonus, then battle back
            if (!battleBackCards(g, du).contains(act.arg(0).substring(3))) return false;
            String[] so = Tactics.seatOf(act.arg(0).substring(3));
            Tactician t = Tactician.valueOf(so[0].substring(4));
            Tactics.spend(g, du.side, t, du, so[1]); du.tac = t;
            stage = 6; return true;
          }
          switch (act.arg(0)) {
            case "BB:YES": stage = 6; return true;
            case "BB:TURN": g.bbTurn.put(du.side, g.turn); g.log("log.bbTurn", du.side); stage = 6; return true;
            case "BB:NO": g.log("log.bbDeclined", Msg.p(du)); stage = 99; return true;
            default: return false;
          }
        }
        case 51: {
          if (act.type == Action.Type.DECLINE) { if (impetuousCav(g, a)) return false; stage = 99; return true; }
          if (act.type != Action.Type.ADVANCE || !target.equals(Board.parse(act.arg(0)))) return false;
          Hex was = a.hex;
          moveWithLeader(g, a, target);
          boolean brk = a.arm() == Arm.CAVALRY && !bonus && !SpecialRules.dismounted(g, a);   // AC02: dismounted cavalry only takes ground (SCEN_1123B)
          g.log(brk ? "log.breakthrough" : "log.takesGround", Msg.p(a), target, was);
          if (btl) g.log("log.breakLine", Msg.p(a));
          if (brk) stage = 52;
          else if (btl) stage = 53;   // PF02 Breaking the Line: a second melee
          else if (a.arm() == Arm.INFANTRY && !bonus && a.tac == Tactician.INSPIRED_INFANTRY_LEADER && Tactics.attachedLeader(g, a) != null) stage = 53;   // a second melee
          else stage = 99;
          return true;
        }
        case 521: {
          if (act.type == Action.Type.DECLINE) { if (impetuousCav(g, a)) return false; stage = 53; return true; }
          if (act.type != Action.Type.ADVANCE) return false;
          Hex h = Board.parse(act.arg(0));
          if (!breakthroughHexes(g, a).contains(h)) return false;
          moveWithLeader(g, a, h); g.log("log.movesOn", Msg.p(a), h);
          if (!Tactics.timing2(g) && a.tac == Tactician.CAVALRY_FORWARD && !forwardUsed) { forwardUsed = true; stage = 52; return true; }   // one hex more
          stage = Tactics.timing2(g) ? 522 : 53; return true;   // games from 0.1.71: Cavalry Forward played now, for its breakthrough hex
        }
        case 531: {
          if (act.type == Action.Type.DECLINE) { stage = 99; return true; }
          if (act.type != Action.Type.BONUS_ATTACK) return false;
          Hex h = Board.parse(act.arg(0));
          stage = 99;
          // run the bonus melee as a child procedure
          // legality
          Piece u = g.unitAt(h), l = g.leaderAt(h);
          if (!(g.board.adjacent(a.hex, h) && ((u != null && u.side != a.side) || (u == null && l != null && l.side != a.side)))) { stage = 531; return false; }
          // Combined Arms may join a Bonus Attack; artillery used in the earlier attack has already battled and is excluded
          List<Integer> bcac = new ArrayList<>(), legal = combinedArmsCandidates(g, a, h);
          for (int i = 1; i < act.args.size(); i++) { int id = Integer.parseInt(act.args.get(i)); if (!legal.contains(id)) { stage = 531; return false; } bcac.add(id); }
          for (Integer id : bcac) g.piece(id).battled = true;
          g.marks.remove("COORDU:" + a.id);   // PF08: the Coordinated Attack die was for its first combat only
          g.combatNo++; g.push(new MeleeProc(a.id, h, bcac, true));
          if (g.option(Game.CONFIRM_ROLLS)) g.push(new ReadyProc(a.id, h, bcac));   // Confirmed rolls: the bonus attack too
          // TAC_BONUS (Mark, 19 Nov 2026, Schleiz [t5.4.165]: "Cavalry Leader should be playable right now"): the combat cards
          // when the bonus attack is declared, as for any attack
          if (g.option(TAC_BONUS) && (!Tactics.forAttack(g, a.side, Tactics.Window.DECLARE, a, true, h).isEmpty() || !Tactics.forPartners(g, a.side, Tactics.Window.DECLARE, bcac).isEmpty()))
            g.push(new Tactics.WindowProc(Tactics.Window.DECLARE, a.side, a.id, true, h, bcac));
          return true;
        }
        default: return false;
      }
    }

    static void moveWithLeader(Game g, Piece a, Hex to) {
      if (g.option(FW_HALT) && (g.board.fieldWorksBetween(to, a.hex) || g.board.fieldWorksBetween(a.hex, to))) a.fwCrossed = true;
      Piece l = g.leaderAt(a.hex);
      a.hex = to; if (l != null && l.side == a.side) l.hex = to;
      g.refreshObjectives();
    }
  }
  /** Hexes a unit retreats for its flags: its type's rate, French Conscripts 2 hexes for each flag (2026 French ARC). */
  /** The blocks a unit in square loses for the flags it does not ignore: one a flag, or (SQ_HEXES) one for each hex it
   *  would have retreated. */
  static int squareLoss(Game g, Piece u, int flags) { return flags <= 0 ? 0 : g.option(Game.SQ_HEXES) ? retreatHexes(u, flags) : flags; }
  static int retreatHexes(Piece u, int flags) {
    if ((u.conscript || u.retreat2) && flags > 0) return 2 * flags;
    return u.type.retreatHexes(flags);
  }
}
