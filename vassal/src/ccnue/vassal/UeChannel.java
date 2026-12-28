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
  private boolean seated;

  @Override public String id() { return "ue"; }
  @Override public String name() { return I18n.t("ui.offer.chanUE"); }
  @Override public boolean canPlay(Scenario sc, int side) { return sc != null; }

  @Override public void offer(Scenario sc, int side, Listener l) {
    java.awt.Component owner = V4Channel.owner();
    OnlineTable.host(owner, sc.name, () -> { }, () -> {
      ChatServerConnection s = OnlineTable.server();
      Room r = s == null ? null : s.getRoom();
      if (r == null || OnlineTable.lobby(r)) { l.failed(I18n.t("ui.online.notConnected")); return; }
      room = r.getName();
      l.opened(new Invitation(this, room));
      watch = new Timer(1500, e -> {   // the first player who comes into the room
        ChatServerConnection c = OnlineTable.server();
        Room now = c == null || !c.isConnected() ? null : c.getRoom();
        if (now == null || !room.equals(now.getName())) { stopWatch(); if (!seated) l.failed(I18n.t("ui.offer.leftRoom")); return; }
        String me = OnlineTable.me(), who = null;
        Player self = c.getUserInfo();
        for (Player p : now.getPlayerList()) if (p != null && (self == null ? !me.equals(p.getName()) : !p.equals(self))) { who = p.getName(); break; }
        if (who != null && !seated) { seated = true; l.seated(who); l.begun(); stopWatch(); }
      });
      watch.start();
    });
  }

  @Override public void join(Invitation inv, int side, Listener l) {
    l.failed(I18n.t("ui.offer.joinHere"));   // (joining a UE room is Join an open game's own list)
  }

  @Override public void withdraw() {
    stopWatch();
    ChatServerConnection s = OnlineTable.server();
    if (s == null || !s.isConnected() || room == null) return;
    Room now = s.getRoom();
    if (now == null || !room.equals(now.getName())) return;
    for (Room r : s.getAvailableRooms()) if (r != null && OnlineTable.lobby(r)) { s.setRoom(r); return; }
  }

  private void stopWatch() { if (watch != null) { watch.stop(); watch = null; } }
}
