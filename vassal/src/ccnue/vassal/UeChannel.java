package ccnue.vassal;

import ccnue.engine.Scenario;
import ccnue.ui.I18n;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** UE players as an Offer channel (Mark, 28 Dec 2026, "Find an opponent", the UE tick box): the battle on this board
 *  opened in a real-time room of its own on the Vassal server, as Where › Real-time does (OnlineTable.host); the first
 *  player to come into the room is the opponent. Withdrawn, this player goes back to the server's Main Room (Vassal's
 *  rooms are not closed; an empty room goes by itself). */
final class UeChannel implements OfferChannel {
  private Timer watch;
  private String room;
  private boolean seated, withdrawn, wasConnected, lost, hosted;

  @Override public String id() { return "ue"; }
  @Override public String name() { return I18n.t("ui.offer.chanUE"); }
  @Override public boolean canPlay(Scenario sc, int side) { return sc != null; }

  @Override public void offer(Scenario sc, int side, Listener l) {
    java.awt.Component owner = V4Channel.owner();
    ChatServerConnection s0 = OnlineTable.server(); wasConnected = s0 != null && s0.isConnected();
    OnlineTable.host(owner, sc.name, () -> { }, () -> {
      hosted = true;
      if (withdrawn) { leave(); return; }   // (stopped while it was still connecting: the room it just made is left at once)
      // the room is entered as the server answers (setRoom does not wait): looked for at each tick, up to 15 s
      final long since = System.currentTimeMillis();
      watch = new Timer(500, e -> {
        ChatServerConnection c = OnlineTable.server();
        Room now = c == null || !c.isConnected() ? null : c.getRoom();
        if (room == null) {
          if (now != null && !OnlineTable.lobby(now)) { room = now.getName(); l.opened(new Invitation(this, room)); ((Timer) e.getSource()).setDelay(1500); }
          else if (System.currentTimeMillis() - since > 15000) { stopWatch(); l.failed(I18n.t("ui.online.notConnected")); }
          return;
        }
        if (now == null || !room.equals(now.getName())) { stopWatch(); if (!seated) l.failed(I18n.t("ui.offer.leftRoom")); return; }
        String me = OnlineTable.me(), who = null;   // the first player who comes into the room
        Player self = c.getUserInfo();
        for (Player p : now.getPlayerList()) if (p != null && (self == null ? !me.equals(p.getName()) : !p.equals(self))) { who = p.getName(); break; }
        if (who != null && !seated) { seated = true; l.seated(who); l.begun(); stopWatch(); }
      });
      watch.start();
    }, false);
  }

  @Override public void join(Invitation inv, int side, Listener l) {
    l.failed(I18n.t("ui.offer.joinHere"));   // (joining a UE room is Join an open game's own list)
  }

  @Override public void withdraw() {
    withdrawn = true; stopWatch();
    if (hosted) leave();
  }
  @Override public void lost() { lost = true; withdraw(); }
  /** Out of the room, and off the server if this offer connected to it (a battle won elsewhere is played on this board:
   *  nothing of it may go to Vassal's Main Room), else back to the Main Room. The room's waiting window goes too. */
  private void leave() {
    OnlineTable.closeWaiting();
    ChatServerConnection s = OnlineTable.server();
    if (s == null || !s.isConnected()) return;
    if (!wasConnected || lost) { s.setConnected(false); return; }   // (the battle won elsewhere is played on this board)
    Room now = s.getRoom();
    if (now != null && OnlineTable.lobby(now)) return;
    for (Room r : s.getAvailableRooms()) if (r != null && OnlineTable.lobby(r)) { s.setRoom(r); return; }
  }

  private void stopWatch() { if (watch != null) { watch.stop(); watch = null; } }
}
