package ccnue.vassal;

import ccnue.engine.Scenario;
import java.util.*;
import javax.swing.*;

/** The Offer screen with stand-in channels (Mark, 28 Dec 2026, Offer and Join): every ticked channel that can play the
 *  battle is offered; the first to report an opponent seated keeps it and every other is withdrawn; unticking one
 *  withdraws just that one; a channel that cannot play the battle is not listed; Withdraw offer takes all down.
 *  Run: xvfb-run -a java -cp "<out>:build/mod:$V/*" ccnue.vassal.OfferCheck  (prints ALL OK) */
public class OfferCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL: " + what); } }

  static final class Fake implements OfferChannel {
    final String id; final boolean can; Listener l; int offers, withdraws, chosen;
    Fake(String id, boolean can) { this.id = id; this.can = can; }
    public String id() { return id; }
    public String name() { return "Fake " + id; }
    public boolean canPlay(Scenario sc, int side) { return can; }
    public void offer(Scenario sc, int side, Listener l) { this.l = l; offers++; l.opened(new Invitation(this, id + "-room")); }
    public void join(Invitation inv, int side, Listener l) { this.l = l; }
    public void withdraw() { withdraws++; }
    public void chosen() { chosen++; }
  }

  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

  public static void main(String[] a) throws Exception {
    Scenario sc = Scenario.parse(Scenario.builtIn().get(0));
    // 1. two places, one that cannot play: the first arrival wins
    Fake x = new Fake("x", true), y = new Fake("y", true), z = new Fake("z", false);
    OfferWindow.extra.clear(); OfferWindow.extra.add(() -> x); OfferWindow.extra.add(() -> y); OfferWindow.extra.add(() -> z);
    OfferWindow[] w = new OfferWindow[1];
    edt(() -> w[0] = OfferWindow.open(null, sc, 0));
    edt(() -> { });
    check(w[0] != null && w[0].ticks.size() == 2, "the two places that can play are listed (" + (w[0] == null ? null : w[0].ticks.size()) + ")");
    check(x.offers == 1 && y.offers == 1 && z.offers == 0, "both are offered, the third not");
    x.l.seated("Lars"); edt(() -> { }); edt(() -> { });
    check(w[0].taken == x, "the first to arrive takes the battle");
    check(y.withdraws == 1 && x.withdraws == 0, "the other place is withdrawn, the taken one kept");
    check(x.chosen == 1 && y.chosen == 0, "the place that won is told it was chosen (after the others are withdrawn)");
    y.l.seated("Too late"); edt(() -> { });
    check(w[0].taken == x, "a later arrival elsewhere changes nothing");
    x.l.begun(); edt(() -> { }); edt(() -> { });
    check(!w[0].win.isDisplayable(), "the screen goes once the battle begins");

    // 2. unticking withdraws just that place; Withdraw offer takes the rest down
    Fake p = new Fake("p", true), q = new Fake("q", true);
    OfferWindow.extra.clear(); OfferWindow.extra.add(() -> p); OfferWindow.extra.add(() -> q);
    edt(() -> w[0] = OfferWindow.open(null, sc, 1));
    edt(() -> w[0].ticks.get(p).doClick());
    check(p.withdraws == 1 && q.withdraws == 0 && w[0].live.size() == 1, "unticking one withdraws only it");
    edt(() -> w[0].ticks.get(p).doClick());
    check(p.offers == 2 && w[0].live.size() == 2, "ticking it again offers it again");
    edt(() -> w[0].withdraw.doClick());
    check(p.withdraws == 2 && q.withdraws == 1 && w[0].live.isEmpty() && !w[0].win.isDisplayable(), "Withdraw offer withdraws every place and closes");

    // 3. a place that fails is no longer live, and its arrival can't win
    Fake f = new Fake("f", true), g = new Fake("g", true);
    OfferWindow.extra.clear(); OfferWindow.extra.add(() -> f); OfferWindow.extra.add(() -> g);
    edt(() -> w[0] = OfferWindow.open(null, sc, 0));
    f.l.failed("no module"); edt(() -> { });
    check(!w[0].live.contains(f) && w[0].live.contains(g), "a failed place drops out");
    f.l.seated("ghost"); edt(() -> { });
    check(w[0].taken == null, "a failed place cannot take the battle");
    g.l.seated(""); edt(() -> { });
    check(w[0].taken == g, "the other place still can");
    edt(() -> w[0].withdraw.doClick());

    // 4. no place at all: nothing opens
    OfferWindow.extra.clear(); OfferWindow.extra.add(() -> new Fake("n", false));
    check(!OfferWindow.any(sc, 0) || !V4Channel.available().isEmpty(), "no place can play: Offer is not offered");
    System.out.println(fails == 0 ? "OfferCheck ALL OK (" + checks + ")" : "OfferCheck FAILED " + fails + " of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}
