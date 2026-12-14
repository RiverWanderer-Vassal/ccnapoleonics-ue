// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Steps waiting their turn on the board (cause before effect, 14 Dec 2026; Mark: "a viewer always sees a cause before its
 * effect"): the other player's commands, a log stepped through, a game room's moves. A step is applied only once the
 * board has taken in and shown the one before (its dice landed, hits fallen, moves made, sounds heard) and a moment has
 * passed, so a step with nothing to animate is still seen. From {@link #BRISK} waiting the board shows them briskly
 * ({@link BoardCanvas#brisk}); more than {@link #BACKLOG} (a log stepped to its end, a long catch-up) are applied at once
 * and shown as they stand. A step never waits more than {@link #MAX_WAIT_MS} for a board that never says it is done.
 *
 * <p>Same rules and API as core's {@code ccue.show.StepQueue} (cc-ue-core v0.96.0), kept here for the build before that
 * tag; the bump to v0.96.0 replaces this class with it. VASSAL-free, so harness/VisualSyncCheck drives the same queue
 * the module uses. On the event thread.
 */
public final class ShowQueue<S> {
  /** More waiting than this are applied at once and shown as they stand. */
  public static final int BACKLOG = 24;
  /** From this many waiting, moves go at the brisk pace. */
  public static final int BRISK = 4;
  /** The least time between two steps applied from the queue (a third of it at the brisk pace). */
  public static final int GAP_MS = 300;
  /** The longest a step waits for the board (a safety net, as the old 9 s holds). */
  public static final long MAX_WAIT_MS = 9000;
  /** How long a step not yet taken in by the board may hold the next (the board refreshes on the next frame). */
  static final long TAKE_IN_MS = 1500;

  private final ArrayDeque<S> waiting = new ArrayDeque<>();
  private final BooleanSupplier animating, caughtUp;
  private final Consumer<S> apply;
  private final LongSupplier now;
  private long last = Long.MIN_VALUE / 2, headSince, notTakenSince;
  private javax.swing.Timer timer;
  private boolean useTimer = true;
  /** Steps applied from the queue while the board still showed the one before (only after MAX_WAIT_MS). */
  public int forced;

  /** {@code caughtUp}: the board has taken in the last step applied; {@code animating}: it is still showing it. */
  public ShowQueue(BooleanSupplier caughtUp, BooleanSupplier animating, Consumer<S> apply, LongSupplier now) {
    this.caughtUp = caughtUp; this.animating = animating; this.apply = apply; this.now = now;
  }
  /** No Swing timer: the owner calls {@link #tick()}. */
  public ShowQueue<S> manual() { useTimer = false; return this; }

  public boolean waiting() { return !waiting.isEmpty(); }
  public int size() { return waiting.size(); }

  /** The board is still showing the last step, or has not yet taken it in. */
  public boolean showing() {
    if (!caughtUp.getAsBoolean()) { if (notTakenSince == 0) notTakenSince = now.getAsLong(); return now.getAsLong() - notTakenSince < TAKE_IN_MS; }
    notTakenSince = 0;
    return animating.getAsBoolean() || now.getAsLong() - last < (BoardCanvas.brisk ? GAP_MS / 3 : GAP_MS);
  }
  /** A step comes in: applied now if nothing waits and the board has shown the last, else queued. */
  public void offer(S s) {
    if (!waiting.isEmpty() || showing()) {
      if (waiting.isEmpty()) headSince = now.getAsLong();
      waiting.add(s); start(); return;
    }
    applyNow(s);
  }
  /** Every waiting step applied now, in order (before a save, an undo, this player's own step). A step that throws leaves
   *  the rest waiting, the timer running. */
  public void flush() {
    stop();
    try { while (!waiting.isEmpty()) applyNow(waiting.poll()); }
    finally { if (!waiting.isEmpty()) { headSince = now.getAsLong(); start(); } else BoardCanvas.brisk = false; }
  }
  /** The waiting steps dropped (a load that replaces the game). */
  public void clear() { stop(); waiting.clear(); BoardCanvas.brisk = false; }
  /** One look at the queue. */
  public void tick() {
    if (waiting.isEmpty()) { stop(); BoardCanvas.brisk = false; return; }
    if (waiting.size() > BACKLOG) { flush(); return; }
    BoardCanvas.brisk = waiting.size() >= BRISK;
    boolean showing = showing();
    if (showing && now.getAsLong() - headSince < MAX_WAIT_MS) return;
    if (showing) forced++;
    S s = waiting.poll(); headSince = now.getAsLong();
    try { applyNow(s); }
    finally { if (waiting.isEmpty()) stop(); }
  }

  private void applyNow(S s) { last = now.getAsLong(); notTakenSince = 0; apply.accept(s); }
  private void start() {
    if (!useTimer) return;
    if (timer == null) timer = new javax.swing.Timer(60, e -> tick());
    if (!timer.isRunning()) timer.start();
  }
  private void stop() { if (timer != null) timer.stop(); }
}
