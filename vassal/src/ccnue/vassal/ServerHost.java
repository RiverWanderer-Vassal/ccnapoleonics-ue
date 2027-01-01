// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.Action;
import ccnue.engine.Decision;
import ccnue.engine.Game;
import ccnue.engine.Scenario;
import ccnue.ui.I18n;
import ccue.engine.Side;
import ccue.vassal.RoomLink;
import ccue.vassal.ServerPlay;
import java.awt.Component;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Napoleonics' side of turn-based games on the server (core {@link ServerPlay}, v0.240.0; shared services, step 2): its
 * words, the game open now and its window. Everything a player sees is as before: the core class is this module's old
 * copy, with these parts asked for.
 */
final class ServerHost implements ServerPlay.Host {
  final CCNUEModule m;
  ServerHost(CCNUEModule m) { this.m = m; }

  @Override public String prefix() { return "ccnue"; }
  @Override public ccue.ui.Strings words() { return I18n::t; }
  @Override public Component holder() { return m.holder; }
  @Override public String version() { return CCNUEModule.VERSION; }
  @Override public String moduleName() { return CCNUEModule.MODULE_NAME; }
  @Override public String localName() { return CCNUEModule.localName(); }
  @Override public boolean gameOpen() { return m.game != null; }
  @Override public List<String> history() { return m.game.encodedHistory(); }
  @Override public int historySize() { return m.game.historySize(); }
  @Override public boolean lastStepRevealed() { return m.game.lastStepRevealed(); }
  @Override public RoomLink.Awaiting awaiting(String mover) { return awaiting(m.game, mover); }
  /** Whose decision comes next in g: the seat, the kind and the turn; null when the game is over. */
  static RoomLink.Awaiting awaiting(Game g, String mover) {
    if (g.winner() != null) return null;
    Decision d = g.decision();
    if (d == null || d.side == null) return new RoomLink.Awaiting(mover, "continue", String.valueOf(g.turn()));
    return new RoomLink.Awaiting(d.side.name(), d.kind.name().toLowerCase(), String.valueOf(g.turn()));
  }
  @Override public ServerPlay.Step replayed(String text, List<String> actions, String mover) {
    Game at = Game.replay(Scenario.parse(text), actions, new java.util.Random(0));
    return new ServerPlay.Step(at.lastStepRevealed(), awaiting(at, mover));
  }
  @Override public String firstSeat(String text) {
    Decision d0 = Game.replay(Scenario.parse(text), java.util.Collections.emptyList(), new java.util.Random(0)).decision();
    return d0 == null || d0.side == null ? null : d0.side.name();
  }
  @Override public boolean keptHere(String action) { return action.startsWith("SETTING|ALL|" + ccnue.engine.HiddenHands.PUBLISH + "|"); }
  @Override public String actionKind(String action) { return Action.decode(action).type.name(); }
  @Override public String[] firstRefused(String text, List<String> actions) {
    Game g;
    try { g = new Game(Scenario.parse(text), new java.util.Random(0)); } catch (RuntimeException e) { return null; }
    for (int i = 0; i < actions.size(); i++) {
      Action x;
      try { x = Action.decode(actions.get(i)); } catch (RuntimeException e) { return null; }   // a newer module's move: not flagged
      try { g.applyRecorded(x); } catch (RuntimeException e) { return new String[] { String.valueOf(i), I18n.err(g, e) }; }
    }
    return null;
  }
  @Override public boolean busy() { return m.panel != null && m.panel.board().busy() || ccnue.ui.Sounds.pending(); }
  @Override public void refresh() { if (m.panel != null) m.panel.refresh(); }
  @Override public String mySeat() { Side s = m.mySide(); return s == null ? null : s.name(); }
  @Override public boolean botGame() { return m.aiSide() != null; }
  @Override public void notOpened(Exception e) { m.byEmailNote(); FairPlayRefusals.handle(e, m.holder); }
  @Override public String serviceLabel() { return CCNUEModule.serviceLabel(m.game, m.scenarioName); }
  @Override public String diceGame() { return m.game.diceGame(); }
  @Override public Map<String, String> seatArmies() {
    Map<String, String> seats = new LinkedHashMap<>();
    for (Side s : Side.values()) seats.put(s.name(), m.game.scenario.sideNation.get(s).name());
    return seats;
  }
  @Override public String rosterName(String seat) { return m.rosterName(Side.valueOf(seat)); }
  @Override public String scenarioName() { return m.scenarioName; }
  @Override public String scenarioText(String scenario) { return m.scenarioText(scenario); }
  @Override public void carry(String scenario, String text) { m.carried.put(scenario, text); }
  @Override public String receive(String sd, String action) { m.receive(new CCNUEModule.ActionCmd(sd, action)); return m.refusedWhy; }
  @Override public void flash(String text) { m.panelFlash(text); }
  @Override public String load(String scenario, List<String> actions, boolean keepCarried) {
    m.undoReceived = true; m.keepCarried = keepCarried;
    try { m.loadState(scenario, actions); } finally { m.undoReceived = false; m.keepCarried = false; }
    return m.rebuildWhy;
  }
  @Override public void claimSide(String seat) { m.claimSide(CCNUEModule.toChoice(m.rosterName(Side.valueOf(seat))), false); }
  @Override public String refusalWhy(Exception e) { return FairPlayRefusals.signIn(e) || FairPlayRefusals.banned(e) ? FairPlayRefusals.why(e) : null; }
}
