// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Pattern;
import javax.swing.SwingUtilities;

import VASSAL.build.GameModule;
import VASSAL.build.module.Chatter;
import VASSAL.chat.ChatServerConnection;
import VASSAL.command.Command;

/**
 * "Restore" for the live UE to v4 bridge (Mark, 7 Dec 2026: undo past the card draw is v4's biggest flaw; restoring an
 * undone draw is the top priority). Vassal's Undo takes back the undoer's own last command, whatever it revealed. In a
 * room, UE's hidden v4 player hears every command the v4 player sends; when an Undo takes back a command that revealed
 * something (a card drawn from a deck, a deck shuffled, dice rolled), the hidden player plays that same command again to
 * the room at once, with a line in the chat: the draw or the roll stands, as it would at a table. An Undo of anything
 * else (a move, a counter, a card played) is left alone: correcting a slip within a phase is ordinary play.
 *
 * Only the v4 player's commands are heard here (the room forwards them); the hidden player's own never reach the stack,
 * which matches the undoer's own Undo stack. Every restore is kept in the room's log (V4Live) so the reader sees it.
 */
final class V4Restore {
  /** A card leaving one of v4.2.11's draw decks (the certified v4: its own deck names), or a deck shuffled. */
  static final Pattern DRAW = Pattern.compile("OldDeckName;(Draw Deck|Tactic Draw Deck|CommandCardsNew|TacticCards|[A-Za-z]+ shuffle);");
  /** v4's own chat lines for a draw (End Turn, Scout, Tactician, the opening deal) and for a reshuffle. */
  static final Pattern DRAWN = Pattern.compile(" draws |reshuffles|Scout Action");
  /** v4's chat line for a card played from the hand. */
  static final Pattern PLAYED = Pattern.compile(" plays ");
  /** v4's dice: the tray's sound and its chat line. */
  static final Pattern DICE = Pattern.compile("Roll_Dice\\.mp3|\\brolls \\d+ dic");

  final GameModule gm; final V4Live live;
  final Deque<String> heard = new ArrayDeque<>();
  int restored;

  V4Restore(GameModule gm, V4Live live) { this.gm = gm; this.live = live; }

  void begin() {
    // registered after Vassal's own decoder and after V4Live: the Undo has been carried out and kept before a restore
    gm.getServer().addPropertyChangeListener(ChatServerConnection.INCOMING_MSG, e -> {
      if (e.getNewValue() instanceof String) { String m = (String) e.getNewValue(); SwingUtilities.invokeLater(() -> hear(m)); }
    });
  }

  /** On the EDT, in the order the room sent them. */
  void hear(String msg) {
    if (msg.startsWith("UNDO\t") || msg.startsWith("UNDO\u001b")) {
      String undone = heard.isEmpty() ? null : heard.pop();
      String what = undone == null ? null : reveals(undone);
      if (what != null) restore(undone, what);
      return;
    }
    if (msg.startsWith("SYNC") || msg.startsWith("begin_save")) return;   // a room's own business, never undone by a player
    heard.push(msg);
    while (heard.size() > 500) heard.removeLast();
  }

  /** What the command revealed ("draw", "dice"), or null. */
  static String reveals(String cmd) {
    if (DICE.matcher(cmd).find()) return "dice";
    if (!DRAW.matcher(cmd).find()) return null;
    // a v4 card keeps its last deck's name: a card played from the hand still carries "OldDeckName;Draw Deck". Taking a
    // played card back is UE's own Cancel (the card returns to the hand), so only a draw or a reshuffle is put back.
    if (DRAWN.matcher(cmd).find()) return "draw";
    return PLAYED.matcher(cmd).find() ? null : "draw";
  }

  void restore(String text, String what) {
    Command c = V4Live.unlog(gm.decode(text));
    if (c == null || c.isNull()) return;
    c.execute();
    gm.getServer().sendToOthers(c);
    live.own(c);
    // the room's chat is v4's, in English like the v4 module itself
    String line = "* UE: " + ("draw".equals(what) ? "an Undo never takes back a card draw: the cards drawn are put back as they were."
                                                  : "an Undo never takes back a dice roll: the roll stands.");
    Command chat = new Chatter.DisplayText(gm.getChatter(), line);
    chat.execute();
    gm.getServer().sendToOthers(chat);
    live.own(chat);
    restored++;
    V4Room.say("restored " + what + " " + restored);
  }
}
