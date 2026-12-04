package autoppt.core.time;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

/**
 * The one retry rule (contract C2, performance-design D3). Used for {@code
 * SlideWriterPort.writeRow} only: {@code RateLimited}, {@code ServerBusy} and {@code TimedOut} are
 * retried up to 3 times after waits of 1, 2 and 4 s, each with up to 20% random extra, or the
 * longer {@code RateLimited} wait hint. A wait hint over 60 s stops the retries.
 */
public final class RetryPolicy {

  /** One call to retry. */
  @FunctionalInterface
  public interface PortCall<T> {
    T call() throws PortFailure;
  }

  static final int RETRIES = 3;
  static final Duration LONGEST_HINT = Duration.ofSeconds(60);
  private static final Set<Kind> RETRYABLE =
      Set.of(Kind.RateLimited, Kind.ServerBusy, Kind.TimedOut);
  private static final double JITTER = 0.2;

  private final Sleeper sleeper;
  private final JitterSource jitter;

  @Inject
  public RetryPolicy(Sleeper sleeper, JitterSource jitter) {
    this.sleeper = sleeper;
    this.jitter = jitter;
  }

  /** Runs the call, retrying as the rule says; the last failure is thrown when it gives up. */
  public <T> T run(PortCall<T> call) throws PortFailure {
    for (int attempt = 0; ; attempt++) {
      try {
        return call.call();
      } catch (PortFailure failure) {
        Duration wait = waitBefore(attempt, failure).orElseThrow(() -> failure);
        pause(wait);
      }
    }
  }

  private Optional<Duration> waitBefore(int attempt, PortFailure failure) {
    if (attempt >= RETRIES || !RETRYABLE.contains(failure.kind())) {
      return Optional.empty();
    }
    Optional<Duration> hint = failure.waitHint();
    if (hint.isPresent() && hint.get().compareTo(LONGEST_HINT) > 0) {
      return Optional.empty();
    }
    long baseMillis = 1000L << attempt;
    long withJitter = Math.round(baseMillis * (1 + JITTER * jitter.nextFraction()));
    Duration wait = Duration.ofMillis(withJitter);
    if (hint.isPresent() && hint.get().compareTo(wait) > 0) {
      wait = hint.get();
    }
    return Optional.of(wait);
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
