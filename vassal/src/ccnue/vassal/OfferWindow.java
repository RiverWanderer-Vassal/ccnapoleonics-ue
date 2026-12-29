package ccnue.vassal;

import ccnue.engine.Scenario;
import ccnue.ui.I18n;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The Offer screen (Mark, 28 Dec 2026: "Build Offer and Join … for v4 generally"; "how to deselect offering?"): the
 *  battle on the board goes up on every ticked channel that can play it; the first opponent to arrive takes it and the
 *  others are withdrawn. Each channel has a tick box, remembered between sessions; unticking one withdraws just that
 *  channel, Withdraw offer withdraws them all. */
final class OfferWindow extends ccue.vassal.OfferScreen<Scenario> {
  /** The channels a build adds besides v4 rooms (the dev copy's Yuki site): each is asked whether it can play. */
  static final List<java.util.function.Supplier<OfferChannel>> extra = new ArrayList<>();

  /** Every channel this player has. */
  static List<OfferChannel> channels() {
    List<OfferChannel> l = new ArrayList<>();
    if (CCNUEModule.alpha() && !CCNUEModule.alphaDeveloper()) return l;   // (the 12 days alpha: a developer's only, as the v4 rooms)
    if (VASSAL.build.GameModule.getGameModule() != null && OnlineTable.server() != null && !OnlineTable.direct()) l.add(new UeChannel());
    l.addAll(V4Channel.available());
    for (java.util.function.Supplier<OfferChannel> s : extra) { OfferChannel c = s.get(); if (c != null) l.add(c); }
    return l;
  }
  /** Can any channel play this battle at this side (the browser's Where › Offer)? */
  static boolean any(Scenario sc, int side) {
    for (OfferChannel c : channels()) if (c.canPlay(sc, side)) return true;
    return false;
  }

  // the unticked channels, by id, in the module's own settings (hidden: no row in the Settings window)
  static VASSAL.configure.StringConfigurer offPref() {
    VASSAL.build.GameModule gm = VASSAL.build.GameModule.getGameModule();
    if (gm == null) return null;
    VASSAL.configure.Configurer c = gm.getPrefs().getOption("ccnue.OFFER_OFF");
    if (c instanceof VASSAL.configure.StringConfigurer) return (VASSAL.configure.StringConfigurer) c;
    VASSAL.configure.StringConfigurer s = new VASSAL.configure.StringConfigurer("ccnue.OFFER_OFF", null, "");
    gm.getPrefs().addOption(null, s);
    return s;
  }
  static Set<String> off() {
    VASSAL.configure.StringConfigurer s = offPref();
    Set<String> o = new HashSet<>();
    if (s != null && s.getValueString() != null) for (String x : s.getValueString().split(",")) if (!x.trim().isEmpty()) o.add(x.trim());
    return o;
  }
  static void setOff(Set<String> o) {
    VASSAL.configure.StringConfigurer s = offPref(); if (s == null) return;
    s.setValue(String.join(",", new TreeSet<>(o))); CCNUEModule.savePrefs();
  }

  static final Host<Scenario> HOST = new Host<Scenario>() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public String name(Scenario sc) { return sc.name; }
    @Override public Set<String> off() { return OfferWindow.off(); }
    @Override public void setOff(Set<String> o) { OfferWindow.setOff(o); }
  };
  // core OfferScreen (v0.145.0) holds the screen (ticks, live, taken, win, status) and its rules
  OfferWindow(Component owner, Scenario sc, int side) { super(owner, sc, side, channels(), HOST); }

  /** Opens the screen and puts the offer up on every ticked channel. */
  static OfferWindow open(Component owner, Scenario sc, int side) {
    OfferWindow o = new OfferWindow(owner, sc, side);
    if (!o.start()) { V4Launch.message(owner, I18n.t("ui.offer.none"), true); return null; }
    return o;
  }
}
