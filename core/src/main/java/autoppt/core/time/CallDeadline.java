package autoppt.core.time;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The hard whole-call deadline every adapter uses (performance-design D2, contract C1). The call
 * runs on its own virtual thread as a future; the caller waits for it until the limit, and at the
 * limit the future is cancelled, which interrupts the call's thread. An HTTP client waiting on a
 * {@code sendAsync} future cancels that exchange when interrupted, so a reply that dribbles its
 * body cannot outlast the limit. It lives in {@code core} so that {@code google}, {@code esv} and
 * {@code library} share one mechanism without depending on each other (ADR-001).
 *
 * <p>After cancelling, the caller waits for the call's thread to end, up to {@link #GRACE}, before
 * it returns (review R7-04): work that does not stop at once on interrupt, such as a file write,
 * cannot then carry on after the caller has returned and released its own locks. A call still
 * running after the grace is logged at WARN and left; the caller still returns {@code TimedOut}.
 */
public final class CallDeadline {

  private static final Logger LOG = LoggerFactory.getLogger(CallDeadline.class);

  /** The longest wait, after the limit, for a cancelled call to stop. */
  public static final Duration GRACE = Duration.ofSeconds(5);

  private CallDeadline() {}

  /**
   * Runs the call with the limit.
   *
   * @param limit the whole-call limit, from {@link TimeLimits}
   * @param code the stable code of the call, for example {@code SLIDES_WRITE}; failures made here
   *     use it as a prefix
   * @return what the call returned
   * @throws PortFailure {@code TimedOut} at the limit; the call's own failure unchanged; {@code
   *     Unexpected} for any other exception from the call, or when the waiting thread is
   *     interrupted
   */
  public static <T> T run(Duration limit, String code, RetryPolicy.PortCall<T> call)
      throws PortFailure {
    return run(limit, GRACE, code, call);
  }

  /** {@link #run(Duration, String, RetryPolicy.PortCall)} with its own grace, for tests. */
  static <T> T run(Duration limit, Duration grace, String code, RetryPolicy.PortCall<T> call)
      throws PortFailure {
    Objects.requireNonNull(limit, "limit");
    Objects.requireNonNull(grace, "grace");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(call, "call");
    FutureTask<T> task = new FutureTask<>(call::call);
    Thread worker = Thread.ofVirtual().name("autoppt-call-" + code).start(task);
    try {
      return task.get(limit.toNanos(), TimeUnit.NANOSECONDS);
    } catch (TimeoutException e) {
      task.cancel(true);
      awaitStopped(worker, grace, code);
      throw new PortFailure(Kind.TimedOut, code + "_TIMED_OUT");
    } catch (InterruptedException e) {
      task.cancel(true);
      awaitStopped(worker, grace, code);
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.Unexpected, code + "_INTERRUPTED", e);
    } catch (ExecutionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof PortFailure failure) {
        throw failure;
      }
      if (cause instanceof Error error) {
        throw error;
      }
      throw new PortFailure(Kind.Unexpected, code + "_UNEXPECTED", cause);
    }
  }

  /** Waits up to the grace for the cancelled call's thread to end. */
  private static void awaitStopped(Thread worker, Duration grace, String code) {
    boolean stopped;
    try {
      stopped = worker.join(grace);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      stopped = !worker.isAlive();
    }
    if (!stopped) {
      LOG.warn("call={} cancelled-call-still-running grace-ms={}", code, grace.toMillis());
    }
  }
}
