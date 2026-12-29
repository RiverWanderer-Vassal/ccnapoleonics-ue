// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.GraphicsCards;

/**
 * The report's graphics line (GraphicsCards): the first call must return at once ("not read yet"), the cards must follow in
 * the background within seconds. Prints both lines and the times; "GRAPHICS OK" when the first call took under 200 ms and
 * the cards were read (or "not read" where the system has no tool for it, with -Dhw.allowNotRead=true).
 * .github/workflows/hover-windows.yml runs it with Vassal's own Java on Windows.
 */
public final class GraphicsCardsCheck {
  public static void main(String[] a) throws Exception {
    GraphicsCards.pipeline();   // Java's screen set up first, as it always is in the module before a report
    long t0 = System.nanoTime();
    String first = GraphicsCards.line();
    long firstMs = (System.nanoTime() - t0) / 1_000_000;
    System.out.println("first:  " + first + "  [" + firstMs + " ms]");
    String later = first; long t1 = System.nanoTime();
    while (later.contains("not read yet") && System.nanoTime() - t1 < 15_000_000_000L) { Thread.sleep(100); later = GraphicsCards.line(); }
    System.out.println("later:  " + later + "  [" + (System.nanoTime() - t0) / 1_000_000 + " ms]");
    boolean read = !later.contains("not read") || Boolean.getBoolean("hw.allowNotRead") && !later.contains("not read yet");
    System.out.println(firstMs < 200 && read ? "GRAPHICS OK" : "GRAPHICS FAILED");
    System.exit(0);
  }
}
