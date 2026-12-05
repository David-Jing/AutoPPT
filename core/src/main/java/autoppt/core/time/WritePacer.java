package autoppt.core.time;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Lets at most 50 Slides write requests ({@code clearNotes}, {@code writeRow}, {@code finish},
 * {@code markFinished}) through in any rolling 60 seconds, below Slides' 60 writes per minute per
 * user, so a run soon after another does not hit the quota (contract C2 Pacing, performance-design
 * D3; added 2026-12-05, review A-08).
 *
 * <p>A call that would pass the limit waits, through the injected {@link Sleeper}, until the oldest
 * write in the window is 60 seconds old. Each attempt of a retried call is one write. A write that
 * fails still counts, because the request was sent. The wait happens before the call, outside its
 * own time limit. Calls are let through one at a time.
 */
public final class WritePacer {

  static final int LIMIT = 50;
  static final Duration WINDOW = Duration.ofSeconds(60);

  private final MonotonicClock clock;
  private final Sleeper sleeper;

  /** The start times of the writes still in the window, oldest first, at most {@link #LIMIT}. */
  private final Deque<Long> starts = new ArrayDeque<>();

  /** A pacer that keeps its window by {@code clock} and waits with {@code sleeper}. */
  @Inject
  public WritePacer(MonotonicClock clock, Sleeper sleeper) {
    this.clock = clock;
    this.sleeper = sleeper;
  }

  /**
   * Waits for room in the window if needed, then makes the call. The call's own failure is thrown
   * as it is; an interrupted wait is {@code Unexpected} and the call is not made.
   */
  public synchronized <T> T run(RetryPolicy.PortCall<T> call) throws PortFailure {
    starts.addLast(nextStart());
    return call.call();
  }

  /** The time this write may start, after waiting for it when the window is full. */
  private long nextStart() throws PortFailure {
    long now = clock.nanoTime();
    long window = WINDOW.toNanos();
    while (!starts.isEmpty() && now - starts.peekFirst() >= window) {
      starts.removeFirst();
    }
    if (starts.size() < LIMIT) {
      return now;
    }
    long readyAt = starts.peekFirst() + window;
    pause(Duration.ofNanos(readyAt - now));
    starts.removeFirst();
    // Never earlier than the moment the oldest write left the window, even if the clock lags.
    return Math.max(clock.nanoTime(), readyAt);
  }

  private void pause(Duration wait) throws PortFailure {
    try {
      sleeper.sleep(wait);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.Unexpected, "PACING_INTERRUPTED", e);
    }
  }
}
