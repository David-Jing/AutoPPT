package autoppt.core.time;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * The hard whole-call deadline every adapter uses (performance-design D2, contract C1). The call
 * runs on its own virtual thread as a future; the caller waits for it until the limit, and at the
 * limit the future is cancelled, which interrupts the call's thread. An HTTP client waiting on a
 * {@code sendAsync} future cancels that exchange when interrupted, so a reply that dribbles its
 * body cannot outlast the limit. It lives in {@code core} so that {@code google}, {@code esv} and
 * {@code library} share one mechanism without depending on each other (ADR-001).
 */
public final class CallDeadline {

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
    Objects.requireNonNull(limit, "limit");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(call, "call");
    FutureTask<T> task = new FutureTask<>(call::call);
    Thread.ofVirtual().name("autoppt-call-" + code).start(task);
    try {
      return task.get(limit.toNanos(), TimeUnit.NANOSECONDS);
    } catch (TimeoutException e) {
      task.cancel(true);
      throw new PortFailure(Kind.TimedOut, code + "_TIMED_OUT");
    } catch (InterruptedException e) {
      task.cancel(true);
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
}
