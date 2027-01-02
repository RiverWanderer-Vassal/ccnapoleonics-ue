// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import ccue.engine.Side;
import ccue.table.Identity;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;

/**
 * The online rehearsal's fault (1 Jan 2027): a busy dice site's answer to the hand claim must never show "Another computer
 * already holds your side's cards" nor lock the claim; only a real refusal does. A stand-in site answers the claim with
 * 429, 500, 503, 403 or 409. Checks: busy answers set no refusal, flash nothing, try only the first identity, and a
 * refresh comes by itself after the wait; 403 and 409 try both identities and refuse. No Vassal, no real site.
 *   java -cp "build/mod:out:$V/*" ccnue.vassal.ClaimRetryCheck     (prints ALL OK)
 */
public final class ClaimRetryCheck {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL  " + what); } }

  static volatile int answer; static final AtomicInteger asked = new AtomicInteger();

  public static void main(String[] a) throws Exception {
    HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv.createContext("/", ex -> { asked.incrementAndGet(); byte[] b = "{\"error\":\"stand-in\"}".getBytes(); ex.sendResponseHeaders(answer, b.length); ex.getResponseBody().write(b); ex.close(); });
    srv.start();
    ccue.vassal.DiceService.url = "http://127.0.0.1:" + srv.getAddress().getPort();
    for (int status : new int[] { 429, 500, 503, 403, 409 }) one(status);
    srv.stop(0);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }

  static void one(int status) throws Exception {
    List<String> flashes = Collections.synchronizedList(new ArrayList<>()); AtomicInteger refreshes = new AtomicInteger();
    List<Identity> ids = Arrays.asList(Identity.fresh(), Identity.fresh());
    HiddenPlay.Host host = new HiddenPlay.Host() {
      public Game game() { return null; }
      public List<Identity> identities() { return ids; }
      public void busy(boolean on) { }
      public void flash(String s) { flashes.add(s); }
      public void waiting(String k) { }
      public void warn(String s) { flashes.add(s); }
      public void refresh() { refreshes.incrementAndGet(); }
      public void act(Action x) { }
    };
    HiddenPlay h = new HiddenPlay(host);
    java.lang.reflect.Method sw = HiddenPlay.class.getDeclaredMethod("switchTo", String.class, String.class, Side.class); sw.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { sw.invoke(h, "g" + status, null, Side.values()[0]); } catch (Exception e) { throw new RuntimeException(e); } });
    java.lang.reflect.Method cl = HiddenPlay.class.getDeclaredMethod("claim", String.class, Set.class); cl.setAccessible(true);
    java.lang.reflect.Field claiming = HiddenPlay.class.getDeclaredField("claiming"); claiming.setAccessible(true);
    java.lang.reflect.Field retryF = HiddenPlay.class.getDeclaredField("retry"); retryF.setAccessible(true);
    answer = status; asked.set(0);
    SwingUtilities.invokeAndWait(() -> { try { cl.invoke(h, "ccnue", Collections.singleton("A1")); } catch (Exception e) { throw new RuntimeException(e); } });
    long t0 = System.currentTimeMillis();
    while ((boolean) claiming.get(h) && System.currentTimeMillis() - t0 < 10_000) Thread.sleep(20);
    SwingUtilities.invokeAndWait(() -> { });
    ccue.vassal.ClaimRetry r = (ccue.vassal.ClaimRetry) retryF.get(h);
    boolean busy = status == 429 || status >= 500;
    if (busy) {
      check(h.claimRefused == null, status + ": no refusal");
      check(flashes.isEmpty(), status + ": nothing said to the player (" + flashes + ")");
      check(asked.get() == 1, status + ": only the first identity asked (" + asked.get() + " asks)");
      check(r.fails() == 1 && !r.due(), status + ": waits before asking again");
      int before = refreshes.get(); Thread.sleep(ccue.vassal.ClaimRetry.FIRST_GAP_MS + 700);
      check(refreshes.get() > before && r.due(), status + ": asks again by itself after the wait");
    } else {
      check("taken".equals(h.claimRefused), status + ": refused as taken (" + h.claimRefused + ")");
      check(asked.get() == 2, status + ": both identities tried (" + asked.get() + ")");
      check(flashes.size() == 1, status + ": the player told once");
      check(r.fails() == 0, status + ": no wait, a real refusal");
    }
  }
}
