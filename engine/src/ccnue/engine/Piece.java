// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;

/** A unit (group of blocks) or a leader block. */
public final class Piece implements ccue.engine.Msg.Ref {
  @Override public int id() { return id; }
  public final int id;
  public final Side side;
  public final Nation nation;
  public UnitType type;         // null for a leader
  public String name;           // leader name, or null (Inspired Tacticians: a Leader of Honor may take a leader's place)
  public Hex hex;               // null when off the battlefield
  public int blocks;
  public boolean gone;          // eliminated or off-map
  public int exitGroup;         // the scenario exit (1 + its index) whose named command this piece belongs to (EPIC22: Stengel), or 0
  public String tag;            // the scenario's named command this unit belongs to (tag:, R216 Krasnoi: Davout), or null
  public boolean exited;        // left the battlefield over its own baseline
  public boolean exitEnemy;     // ... or over the enemy's (GX01 cavalry exits)
  public boolean retreat2;      // scenario rule: retreats 2 hexes for each flag (keeps its melee bonus), e.g. 1792 French Line
  public boolean conscript;     // French Conscripts: no extra melee die against infantry
  /** A scenario's unit that does not get its type's extra melee die against infantry but retreats as its type does
   *  (scenario flag "nomeleebonus", SCEN_1111: KB02's Hanoverian Legion, SS01's Poles, YK01's Bavarians, MM05's Maratha). */
  public boolean noInfBonus;
  /** Carries the French Conscript counter as the scenario's marker only, without the Conscript rules (scenario flag
   *  "conscriptmarker", SCEN_1111: KB02, "so designated with a Conscript marker"). */
  public boolean conscriptMarker;
  /** No extra melee die against infantry: a Conscript, or a scenario's "nomeleebonus" unit. */
  public boolean noMeleeVsInf() { return conscript || noInfBonus; }
  /** Shown with the round French Conscript counter beside its blocks (on the board and the setup sheet). */
  public boolean conscriptCounter() { return conscript || conscriptMarker; }
  /** The scenario's own rules for this unit (SCEN_1117 unit-line flags: rounddown, nosquare, nomove, outfree, hatable,
   *  rangedplus, guardart, ignorecav, noexitbanner, range=N, stay=HEX+HEX). */
  public final java.util.Set<String> sr = new java.util.TreeSet<>();
  /** May move onto a town or church and still battle: Loop-Hole Buildings played on it, or the scenario's standing
   *  rule (loophole: SIDE, NC03 Saragossa: the Spanish infantry "always" have it in buildings). */
  public boolean loopHoles() { return tac == Tactician.LOOP_HOLE_BUILDINGS || sr.contains("loophole"); }
  public boolean noBanner;      // removed without giving a banner (e.g. the Swiss at Bailen)
  /** Waiting off the battlefield until a scenario event places it (GX02): "flank", "marker" or "counter"; null otherwise.
   *  Stays set once placed: a Flank March unit is never ordered by a Command card. */
  public String reserve;
  public int squareSlot;        // 0 = not in square, else 1..4
  /** Archduke Charles or John (Iconic): Hungarian line infantry, 5 blocks and +1 die in all combat while it lasts. */
  public boolean hungarian;
  /** Ignores one more flag (GX01 Community option: the Duchy of Warsaw units). */
  public boolean ignore1;
  /** Russian Suvorov variant: a Paper Strength marker from Mother Russia instead of a 5th block: Line Infantry +1 die in
   *  melee, Light Infantry +1 die in ranged combat (Mark, 6 Nov 2026). */
  public boolean paperMarker;
  /**
   * Carries the Paper Strength marker on the board (Mark, 22 Dec 2026: "the PS block is just an extra block. The unit needs
   * to be marked with a PS marker"): a paper-strength unit (Russian Line or Light Infantry, Foot Artillery) that began the
   * battle above its deployed strength (Mother Russia, a Paper Strength upgrade, the scenario), so players know it may be
   * restored to that extra block (Tactics.restoreCap); or, with the Suvorov variant, a unit with the +1 die marker. The
   * extra block itself is an ordinary block. Stays with the unit until it is eliminated.
   */
  public boolean paperStrength() {
    if (type == null || isLeader()) return false;
    if (paperMarker) return true;
    int began = startBlocks >= 0 ? startBlocks : blocks;
    return type.paper && began > type.deployBlocks();
  }
  /** The most blocks the unit may have (rallying): a Hungarian line infantry unit's five. */
  public int full() { return hungarian ? Math.max(5, type.blocks) : type.blocks; }
  /** The most blocks this unit may have: its type's full strength, or more where the scenario or a rule began it stronger
   *  (Göhrde's 4-block Hanoverian Light Infantry, SS01, a Hungarian unit). */
  public int maxBlocks() { return Math.max(full(), startBlocks); }
  /** Its blocks when the battle began (the scenario's strengths, Mother Russia, the Hungarian choice), or -1 for a
   *  piece that came into play later. */
  public int startBlocks = -1;
  /** The most blocks Leader Unit Reform restores it to by type: its deployed strength (a Hungarian unit's five). */
  int deployCap() { return hungarian ? full() : type.deployBlocks(); }

  // ---- per-turn state (reset at end of each turn) ----
  public boolean ordered, viaLeadership, detachOrdered, elanBonus;
  /** A319 Macdonald's formation this turn (SCEN_1116): 0 not in it, 1 ordered with the formation, 2 ordered by the card. */
  public int form;
  /** EPIC: ordered to March Move by a card's Corps Command Stars (may not battle, nor move next to the enemy). */
  public boolean march;
  /** Ordered "on the move" (Breakthrough): moves as ordered, may not battle this turn. */
  public boolean otm;
  /** EPIC initiative roll, sabre: ordered to melee where it stands (no move, no ranged combat). */
  public boolean meleeOnly;
  /** EPIC: the card that ordered this piece this turn (null in the standard game, where the turn's card applies). */
  public Card orderCard;
  /** Which of the turn's EPIC cards ordered it (0 or 1; -1 none): its holder's seat moves and battles it. */
  public int orderIdx = -1;
  /** A Leader's last retreat or escape, from his hex to where he went (the lowest-risk route the engine took to the chosen
   *  hex): for the screen's animation only, never part of the game's state. */
  public transient java.util.List<Board.Hex> retreatPath;
  public int moved;             // hexes moved this turn
  public boolean moveDone, battled, noBattle, stopped;
  /** Crossed a field works hexside this turn (moving, taking ground or on a breakthrough): it moves no further this turn. */
  public boolean fwCrossed;
  /** Moved through water that breaks a Bayonet Charge this turn (waterrule breakbayonet, NC03 the Huerva): no 2-hex
   *  move and battle, no Guard die. */
  public boolean chargeBroken;
  public boolean joinedUnorderedLeader; // moved onto a lone, unordered leader: may battle, may not take ground
  public boolean shortSupplied;
  /** GMT deck: the Tactician card played on this piece this turn (one per piece), or null. */
  public Tactician tac;
  /** Ordered by Leader Bonus Orders: in addition to the Command card's orders, without its bonuses. */
  public boolean extraOrder;
  /** Light Infantry Skirmish: the hex it started from (it may go back there after its ranged combat). */
  public Hex skirmishFrom;
  /** The hex it stood on when it first moved (or was placed by override) this turn, or null: a unit placed back there
   *  by override in the movement phase has not moved (#164, Mark, 10 Nov 2026). */
  public Hex turnFrom;
  /** Its strength at the start of the combat in which it last lost blocks (core "The Victory Banner track": a unit is
   *  shown at its strength at the start of the combat that eliminated it, Mark 31 Dec 2026), before that combat's hits
   *  and any retreat losses; for a loss outside a combat, just before it. lostCombat: that combat's number. */
  public int lostFrom, lostCombat;

  Piece(int id, Side side, Nation nation, UnitType type, String name, Hex hex) {
    this.id = id; this.side = side; this.nation = nation; this.type = type; this.name = name; this.hex = hex;
    this.blocks = type == null ? 1 : type.deployBlocks();
  }
  public boolean isLeader() { return type == null; }
  public Arm arm() { return type == null ? Arm.LEADER : type.arm; }
  public boolean inSquare() { return squareSlot > 0; }
  public void resetTurn() {
    ordered = viaLeadership = detachOrdered = elanBonus = march = otm = meleeOnly = false; orderCard = null; orderIdx = -1; moved = 0; moveDone = battled = noBattle = stopped = fwCrossed = chargeBroken = false;
    joinedUnorderedLeader = shortSupplied = false; form = 0; tac = null; tacSpent = false; extraOrder = false; skirmishFrom = null; turnFrom = null;
  }
  /** The defender's Battle Back Bonus or Cavalry Leader has been used in its battle back (CARDS_2611: once). */
  public boolean tacSpent;
  /** Catch-up: take another piece's per-turn state (the record of the turn it ended with). */
  void copyTurn(Piece q) {
    ordered = q.ordered; march = q.march; otm = q.otm; meleeOnly = q.meleeOnly; viaLeadership = q.viaLeadership; detachOrdered = q.detachOrdered; elanBonus = q.elanBonus; orderCard = q.orderCard; orderIdx = q.orderIdx;
    moved = q.moved; moveDone = q.moveDone; battled = q.battled; noBattle = q.noBattle; stopped = q.stopped; fwCrossed = q.fwCrossed; chargeBroken = q.chargeBroken;
    joinedUnorderedLeader = q.joinedUnorderedLeader; shortSupplied = q.shortSupplied; form = q.form; tac = q.tac; tacSpent = q.tacSpent; extraOrder = q.extraOrder; skirmishFrom = q.skirmishFrom; turnFrom = q.turnFrom;
  }
  /** Event-text name: "French Line Infantry unit", or the leader's name. */
  public String label() {
    if (type == null) return name;
    String n = type.displayName();
    return (n.endsWith("s") ? n : n + " unit");
  }
  /** A copy with the blocks the board shows (blocks whose dice have not landed yet still standing), for drawing and hover
   *  cards; never put back into a game. */
  public Piece shownAs(int shownBlocks) { Piece p = copy(); p.blocks = shownBlocks; return p; }
  Piece copy() {
    Piece p = new Piece(id, side, nation, type, name, hex);
    p.reserve = reserve; p.blocks = blocks; p.gone = gone; p.exited = exited; p.exitEnemy = exitEnemy; p.noBanner = noBanner; p.conscript = conscript; p.noInfBonus = noInfBonus; p.conscriptMarker = conscriptMarker; p.retreat2 = retreat2; p.squareSlot = squareSlot; p.ordered = ordered; p.orderCard = orderCard; p.orderIdx = orderIdx; p.viaLeadership = viaLeadership;
    p.detachOrdered = detachOrdered; p.elanBonus = elanBonus; p.march = march; p.otm = otm; p.meleeOnly = meleeOnly; p.moved = moved; p.moveDone = moveDone; p.battled = battled;
    p.noBattle = noBattle; p.stopped = stopped; p.fwCrossed = fwCrossed; p.chargeBroken = chargeBroken; p.joinedUnorderedLeader = joinedUnorderedLeader; p.shortSupplied = shortSupplied; p.form = form;
    p.tac = tac; p.tacSpent = tacSpent; p.extraOrder = extraOrder; p.skirmishFrom = skirmishFrom; p.turnFrom = turnFrom; p.exitGroup = exitGroup; p.hungarian = hungarian; p.ignore1 = ignore1; p.paperMarker = paperMarker; p.lostFrom = lostFrom; p.lostCombat = lostCombat; p.startBlocks = startBlocks; p.tag = tag; p.sr.addAll(sr);
    return p;
  }
  @Override public String toString() { return "#" + id + " " + label() + (hex == null ? "" : " @" + hex); }
}
