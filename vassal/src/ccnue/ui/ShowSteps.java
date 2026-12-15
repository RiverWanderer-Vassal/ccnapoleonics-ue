// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.show.StepQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * CCN's steps waiting their turn on the board (cause before effect, 14 Dec 2026; Mark: "a viewer always sees a cause before
 * its effect"): core's {@link StepQueue} (cc-ue-core v0.96.0) with this board's gate. A step is applied once the board has
 * taken in the last ({@code caughtUp}, given at most {@link #TAKE_IN_MS} for its next frame) and is no longer showing it
 * ({@code animating}: dice, hits, moves, sounds), {@link #GAP_MS} apart. From {@link #BRISK} waiting the board moves at the
 * brisk pace ({@link BoardCanvas#brisk}); more than {@link #BACKLOG} are applied at once and shown as they stand; a step
 * never waits more than {@link #MAX_WAIT_MS}. VASSAL-free, so harness/VisualSyncCheck drives the queue the module uses.
 */
public final class ShowSteps {
  private ShowSteps() { }
  public static final int BACKLOG = 24, BRISK = 4, GAP_MS = 300;
  public static final long MAX_WAIT_MS = 9000;
  static final long TAKE_IN_MS = 1500;

  /** The queue; {@code caughtUp}: the board has taken in the last step applied; {@code animating}: still showing it. */
  @SuppressWarnings("unchecked")
  public static <S> StepQueue<S> queue(BooleanSupplier caughtUp, BooleanSupplier animating, Consumer<S> apply, LongSupplier now) {
    StepQueue<S>[] q = new StepQueue[1];
    long[] notTakenSince = { 0 };
    StepQueue.Gate gate = () -> {
      BoardCanvas.brisk = q[0] != null && q[0].size() >= BRISK;
      if (!caughtUp.getAsBoolean()) {
        if (notTakenSince[0] == 0) notTakenSince[0] = now.getAsLong();
        return now.getAsLong() - notTakenSince[0] < TAKE_IN_MS;
      }
      notTakenSince[0] = 0;
      return animating.getAsBoolean();
    };
    q[0] = new StepQueue<S>(gate, s -> { notTakenSince[0] = 0; apply.accept(s); BoardCanvas.brisk = q[0].size() >= BRISK; }, BACKLOG, GAP_MS, now).maxWait(MAX_WAIT_MS);
    return q[0];
  }
}
