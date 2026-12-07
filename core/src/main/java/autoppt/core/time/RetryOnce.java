package autoppt.core.time;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.Optional;

/**
 * The one retry rule (contract C2, performance-design D3; Changed 2026-12-06, simplification). Used
 * for {@code SlideWriterPort.writeRow} and {@code TemplateCopyPort.clearNotes} only. A call that
 * fails with {@code RateLimited} or {@code ServerBusy} is made once more after a short wait: the
 * service's wait hint capped at 5 seconds, or 2 seconds when it sent none. Any other failure, and a
 * second failure, is thrown as it is. The template copy is never retried.
 */
public final class RetryOnce {

  /** One call to retry. */
  @FunctionalInterface
  public interface PortCall<T> {
    /** Makes the call once; a {@link PortFailure} decides whether it is retried. */
    T call() throws PortFailure;
  }

  static final Duration LONGEST_WAIT = Duration.ofSeconds(5);
  static final Duration DEFAULT_WAIT = Duration.ofSeconds(2);

  private final Sleeper sleeper;

  /** A retry rule that waits with {@code sleeper}, so tests do not wait. */
  @Inject
  public RetryOnce(Sleeper sleeper) {
    this.sleeper = sleeper;
  }

  /** Runs the call, once more after a short wait when the rule says so. */
  public <T> T run(PortCall<T> call) throws PortFailure {
    try {
      return call.call();
    } catch (PortFailure failure) {
      if (failure.kind() != Kind.RateLimited && failure.kind() != Kind.ServerBusy) {
        throw failure;
      }
      pause(waitFor(failure));
      return call.call();
    }
  }

  private static Duration waitFor(PortFailure failure) {
    Optional<Duration> hint = failure.waitHint();
    if (hint.isEmpty()) {
      return DEFAULT_WAIT;
    }
    return hint.get().compareTo(LONGEST_WAIT) > 0 ? LONGEST_WAIT : hint.get();
  }

  private void pause(Duration wait) throws PortFailure {
    try {
      sleeper.sleep(wait);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.Unexpected, "RETRY_INTERRUPTED", e);
    }
  }
}
