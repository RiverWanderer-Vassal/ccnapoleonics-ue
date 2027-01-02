// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;

import ccnue.engine.Action;
import ccnue.engine.Game;

/** What the view needs from its host (VASSAL, or the stand-alone window). */
public interface Controller {
  Game game();
  /** Before the panel draws the game: hidden hands' view of this computer's own cards brought up to date. */
  default void beforeRefresh() { }
  /** May the local user act for this side? (Solo/hot-seat: both; observers: neither.) */
  boolean canAct(Side s);
  /** The side drawn at the bottom of the screen, whose hand is shown. */
  Side viewSide();
  /** Apply a local action and send it to the other players. Throws IllegalArgumentException if illegal. */
  void act(Action a);
  /** Whether a click on an ordered unit ends the ordering and picks it up (display option CLICK_THROUGH; lessons: always). */
  default boolean clickThrough() { return ccnue.ui.ViewOptions.on(ccnue.ui.ViewOptions.Opt.CLICK_THROUGH); }
  /** Whether this action could be taken here (a lesson step may not take it at all); games: always. */
  default boolean accepts(ccnue.engine.Action a) { return true; }
  /** The avatar of the player of this side, or null (the computer opponent's: BernaBot's is Bernadotte as an automaton). */
  default java.awt.image.BufferedImage avatar(Side s) { return null; }
  /** A flare (Alt or Option + click, as in VASSAL): shown here at once and sent to the other players (never logged). */
  default void flare(ccnue.engine.Board.Hex h) { }
  /** A line of sight thread shared with the other players (Cmd / Ctrl held, LosThread): live only, never logged. */
  default void shareLos(ccnue.engine.Board.Hex from, ccnue.engine.Board.Hex to) { }
  /** The tentative move on this screen (id null: none), to the other players online: shown there too, never logged. */
  default void sharePending(int history, Integer id, ccnue.engine.Board.Hex to) { }
  /** Rules OFF asked for and not yet answered by the other player (the button waits, greyed). */
  default boolean manualRequested() { return false; }
  /** Review games (#464): open a .game to step through and comment on; whether one is open. */
  default void openReview() { }
  default boolean reviewing() { return false; }
  /** Is another player (not an observer) connected now? (Log pointer flashes: a game by email when not.) */
  default boolean otherPlayerConnected() { return false; }
  /** The pointer (core v0.64.0): the side of the player named who and whether he is its Commander in Chief (the side's
   *  only player in a two-player game), as { Side, Boolean }, or null (an observer, or not known). */
  default Object[] seatOf(String who) { return null; }
  /** The name this screen's player shows in games (its own pointer carries it), or null. */
  default String myName() { return null; }
  /** The request to turn the rules off, taken back while it waits. */
  default void cancelManualRequest() { }
  /** Ask to undo the last step (the host decides whether the opponent must agree). */
  void requestUndo();
  /** May the last step be undone here now (the Undo button's state)? */
  default boolean canUndo() { Game g = game(); return g != null && g.historySize() > 1 && !g.lastStepRevealed(); }
  /** Is there an undone step to put back (Redo)? */
  default boolean canRedo() { return false; }
  /** Put back the step undone last, as it was played. */
  default void requestRedo() { }
  /** Why the last step can't be undone now (null: it can; empty: nothing to undo, or no reason to give). */
  default String undoWhyNot() { return canUndo() ? null : ""; }
  /** The shortest history Undo may go back to here now (Back and Reset): the history's size when nothing may be undone. */
  default int undoFloor() { Game g = game(); return g == null ? 0 : !canUndo() ? g.historySize() : Math.max(1, g.undoLimit(null)); }
  /** How many undone steps Redo can put back, one at a time. */
  default int redoSteps() { return canRedo() ? 1 : 0; }
  /** Propose an umpire override (the host gets the opponent's agreement when one is present). */
  void requestOverride(Action overrideAction);
  /** Player clocks (core PlayerClocks, standards "Player clocks"; online games from their start): this side's
   *  thinking time as h:mm:ss, or null when the game has no clocks; whether they are paused, and by whom; Pause / Resume. */
  default String clockText(Side s) { return null; }
  default boolean clocksPaused() { return false; }
  default String clocksPausedBy() { return null; }
  default void toggleClocks() { }
  /** Each second while the clocks show: hold them while the battlefield shows dice or moves. */
  default void afterClockTick() { }
  /** Play by email: may this player make the absent opponent's choice on the battlefield (a retreat's hex, a Leader's
   *  retreat, the hexes of an ignore-flags choice), as an answer assumed for them? Only choices that need no hidden card. */
  default boolean answersFor(ccnue.engine.Decision d) { return false; }
  /** Display name of the player on a side, if known. */
  default String playerName(Side s) { return null; }
  /** Offer a change of side (VASSAL: player roster). */
  default void changeSide() { }
  /** Label for the local player's current side. */
  default String sideLabel() { return "Both sides (hot-seat)"; }
  /** The game was set out but not started (the scenario tour runs first): deal, set up and start it now. */
  default void startGame() { }
  /** Whether "Start game" is this screen's to press: the game was set out here (a copy that came from the host waits for it). */
  default boolean canStartGame() { return true; }
  /** The options a game set out here will start with, or null (then the game's own are what was chosen). */
  default java.util.Set<String> setOutOptions() { return null; }
  /** Whether the scenario tour should be shown before this game starts (the tour setting). */
  default boolean tourWanted() { return true; }
  /** The tour card's "Don't show these in future games" (core standards, "Tours on for everyone, off in one click"; Mark,
   *  24 Nov 2026): null where the tours cannot be turned off (no tick shown), else whether they are off. */
  default Boolean toursOff() { return null; }
  default void setToursOff(boolean off) { }
  /** True when the local player controls both sides. */
  default boolean isHotSeat() { return true; }
  /** Solo (Mark, 11 Nov 2026): no other person plays in this game. This screen plays both sides (solo, hot-seat), or one
   *  side against the computer with every other seat the computer's or played from here. Never with another player. */
  default boolean soloScreen() { return soloScreen(isHotSeat() && !isObserver() && canAct(Side.TOP) && canAct(Side.BOTTOM), playerSide(), null, false); }
  /** The rule: both sides played here, or this screen's side against the computer's; and no other person seated. */
  static boolean soloScreen(boolean bothHere, Side mine, Side computer, boolean othersSeated) {
    return !othersSeated && (bothHere || mine != null && computer == mine.other());
  }
  /** Watching, not playing (the only case where the battlefield may be turned by hand). */
  default boolean isObserver() { return false; }
  /** True while a log file is being stepped through (VASSAL's log replay). */
  default boolean replayingLog() { return false; }
  /** The side the local player holds, or null (solo, observer). */
  default Side playerSide() { return null; }
  /**
   * Play by email: answers the local player may assume for the opponent's reaction (each {label, action}), so play goes
   * on; the opponent can answer differently when the log reaches them. Only answers that need no hidden information.
   */
  default java.util.List<Object[]> assumable() { return java.util.Collections.emptyList(); }
  default void assume(Action a) { }
  /** Stepping through a received log: the step just shown was an answer assumed for the local player. */
  default boolean canAnswerDifferently() { return false; }
  /** What was assumed for the local player: the question and the answer. */
  default String assumedText() { return ""; }
  /** Take that assumed answer back and answer here: the rest of the received log is dropped. */
  default void answerDifferently() { }
  /** Multiplayer: may the local player move and battle with this unit (his seat's units only)? */
  default boolean canActPiece(ccnue.engine.Piece p) { return true; }
  /** May this player order or unorder a piece at this hex although the ordering card is another general's (team play:
   *  a hex shared with, or next to, this general's section)? */
  default boolean mayOrderAt(ccnue.engine.Board.Hex h) { return false; }
  /** Multiplayer: the local player is his side's Commander in Chief (he ends each phase), or a sub-commander. */
  default boolean isCic() { return true; }
  /** The local player's seat ("CIC", "SUB", ...). */
  default String mySeatName() { return "CIC"; }
  /** Does the local player play this seat of the side (his own, or one nobody holds while he is its CIC)? */
  default boolean holdsSeat(Side s, String seat) { return true; }
  /** Multiplayer: the seat-swapping choices (hot-seat into an empty seat on the player's side, or back). */
  default void seatsMenu(javax.swing.JMenu m) { }
  /** Open the dice service's record of a game in the browser. */
  default void openDiceAudit(String game) { }
  /** The game is over: show the score and what next (play again, change sides for a Match, save and exit). */
  default void gameOverDialog() { }
  /** The game just over was the second of a Match: its result can be shown. */
  default boolean matchOver() { return false; }
  default void matchDialog() { }
  /** Start the game again (the same sides, or the sides changed), after asking. */
  default boolean canRestart() { return false; }
  /** Online with others at the table (#361): Get the game from… is offered. */
  default boolean online() { return false; }
  /** Join a game… during a game (#361; rejoining after a dropped connection: your own room first). */
  default void joinGame() { }
  /** Get the game from…: this copy replaced by another player's (the host's by default), a pull, not logged. */
  default void getGame() { }
  /** Whether Join a game… is offered (the module, not the stand-alone window). */
  default boolean canJoinGame() { return false; }
  /** Save scenario (Mark, 20 Nov 2026): the module may write the battle as it stands as a scenario of the player's own
   *  (Full module only); the item is greyed once the first Command card is played. */
  default boolean canSaveScenario() { return false; }
  default void saveScenario() { }
  default void restart(boolean swap) { }
  /** Playing the computer: a line under "Waiting for..." while it is choosing ("The computer is thinking..."), or null. */
  default String opponentNote() { return null; }
  /** This player's last step is still being answered elsewhere: the words shown meanwhile, or null. Until then the prompt has
   *  no buttons and no click makes a step (Mark, 28 Dec 2026: End turn stayed up and could be pressed twice). */
  default String stepWaiting() { return null; }
  /** Playing the computer: its automatic roll at the start of its turn (the reinforcement timeline) waits while the last
   *  turn's dice are read; the player lets it go (Mark, MD15 v BernaBot, 3 Dec 2026). */
  default void releaseComputerRoll() { }
  default boolean computerRollReleased() { return true; }
  /** Moves are tentative until another unit is picked or movement is finished (a game); a lesson sends each at once, so
   *  its step sees the move (Mark, 13 Nov 2026). */
  default boolean tentativeMoves() { return true; }
  /** A line for the table's chat and log: an outside AI's advice was played (paste mode, #391). */
  default void aiNote(String text) { }
  /** The computer player's step bar (core BotStepBar: Pause, Next move, Auto, speed), or null with no computer player. */
  default ccue.ui.BotStepBar.Host botSteps() { return null; }
}
