package ccnue.vassal;

import ccnue.engine.Scenario;
import ccnue.ui.I18n;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** v4 rooms on the Vassal server as an Offer channel: the classic CCN v4.2.11 module, or Epic v4 for two-player Epic
 *  battles. Offer hosts the battle in a room of its own (Join › Legacy (v4) › Host a v4 game…); Join plays in a room
 *  a v4 player opened ("Play in this room"). The same hidden v4 player and bridge as those buttons: no second path. */
final class V4Channel implements OfferChannel {
  final LegacyRooms.Set set;
  V4Watch.Run run;   // (the harness, harness/UeSide, reaches its room window)
  /** Each set's battles, read once from its module's New Game menu (the module file and its time stamp). */
  private static final Map<String, Map<String, LegacyRooms.Battle>> battles = new HashMap<>();

  V4Channel(LegacyRooms.Set set) { this.set = set; }

  /** The channels this player has: one per v4 module chosen (none in the 12 days alpha, but for a developer). */
  static java.util.List<OfferChannel> available() {
    java.util.List<OfferChannel> l = new java.util.ArrayList<>();
    for (LegacyRooms.Set st : LegacyRooms.offered()) l.add(new V4Channel(st));
    return l;
  }

  @Override public String id() { return set.epic() ? "v4epic" : "v4"; }
  @Override public String name() { return I18n.t(set.epic() ? "ui.offer.chanEpic" : "ui.offer.chanV4"); }

  static synchronized Map<String, LegacyRooms.Battle> battles(LegacyRooms.Set set) {
    File m = set.module(); if (m == null) return new HashMap<>();
    String key = set + "|" + m + "|" + m.lastModified();
    return battles.computeIfAbsent(key, k -> {
      Map<String, LegacyRooms.Battle> out = new HashMap<>();
      for (LegacyRooms.Battle b : LegacyRooms.battles(m, set)) out.put(b.sc.code, b);
      return out;
    });
  }

  @Override public boolean canPlay(Scenario sc, int side) { return sc != null && battles(set).containsKey(sc.code); }

  private Listener mine(Listener l) {
    return new Listener() {   // (the run knows nothing of channels: the invitation is made ours here)
      @Override public void opened(Invitation inv) { l.opened(new Invitation(V4Channel.this, inv.text)); }
      @Override public void seated(String who) { l.seated(who); }
      @Override public void begun() { l.begun(); }
      @Override public void failed(String why) { l.failed(why); }
    };
  }

  /** The room's name: the battle's own, with a short tag so two offers of one battle stay apart. */
  static String fixedRoom;   // (the harness's own room name)
  static String roomName(Scenario sc) { if (fixedRoom != null) return fixedRoom; return sc.name + " (UE " + Integer.toString(100 + new Random().nextInt(900)) + ")"; }

  @Override public void offer(Scenario sc, int side, Listener l) {
    LegacyRooms.Battle b = battles(set).get(sc.code);
    if (b == null) { l.failed(I18n.t("ui.v4host.none")); return; }
    String deck = "BASE";
    try { deck = new ccnue.engine.Game(sc, new Random(0)).deckName(); } catch (RuntimeException ignored) { }
    run = V4Watch.Run.host(owner(), set.module(), roomName(sc), b.v4[side == 1 ? 1 : 0], sc.code, deck);
    run.offer = mine(l); run.holdPreview = true;
    run.start();
  }

  @Override public void chosen() { V4Watch.Run r = run; if (r != null) r.release(); }

  @Override public void join(Invitation inv, int side, Listener l) {
    // (the v4 player's side names: the room's battle is only known once in it, so the player's choice is "French" or "Allies")
    run = V4Watch.Run.play(owner(), set.module(), inv.text, side == 1 ? "Allies" : "French");   // (0 French, 1 Allies)
    run.offer = mine(l);
    run.start();
  }

  @Override public void withdraw() {
    V4Watch.Run r = run; run = null;
    if (r != null) { r.offer = null; r.stop(); }
  }

  static java.awt.Component owner() {
    VASSAL.build.GameModule gm = VASSAL.build.GameModule.getGameModule();
    return gm == null ? null : gm.getPlayerWindow();
  }
}
