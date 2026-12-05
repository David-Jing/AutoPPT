package autoppt.core.time;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

/**
 * The one retry rule (contract C2, performance-design D3). Used for {@code
 * SlideWriterPort.writeRow} and {@code TemplateCopyPort.clearNotes} only, both idempotent. {@code
 * RateLimited}, {@code ServerBusy} and {@code TimedOut} are retried up to 3 times. {@code
 * ServerBusy} and {@code TimedOut} wait 1, 2 and 4 s; a {@code RateLimited} with no wait hint waits
 * 10, 20 and 40 s, so the waits cover Slides' 60-second quota window; each of these waits gets up
 * to 20% random extra. A {@code RateLimited} wait hint is waited as given, and a hint over 60 s
 * stops the retries (changed 2026-12-05, review A-08). The waits happen between attempts, outside
 * each call's own time limit.
 */
public final class RetryPolicy {

  /** One call to retry. */
  @FunctionalInterface
  public interface PortCall<T> {
    /** Makes the call once; a {@link PortFailure} decides whether it is retried. */
    T call() throws PortFailure;
  }

  static final int RETRIES = 3;
  static final Duration LONGEST_HINT = Duration.ofSeconds(60);
  private static final Set<Kind> RETRYABLE =
      Set.of(Kind.RateLimited, Kind.ServerBusy, Kind.TimedOut);
  private static final double JITTER = 0.2;
  private static final long FIRST_WAIT_MILLIS = 1_000;
  private static final long RATE_LIMITED_FIRST_WAIT_MILLIS = 10_000;

  private final Sleeper sleeper;
  private final JitterSource jitter;

  /** A retry rule that waits with {@code sleeper} and takes its extra from {@code jitter}. */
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
    if (hint.isPresent()) {
      return hint.get().compareTo(LONGEST_HINT) > 0 ? Optional.empty() : hint;
    }
    long firstWaitMillis =
        failure.kind() == Kind.RateLimited ? RATE_LIMITED_FIRST_WAIT_MILLIS : FIRST_WAIT_MILLIS;
    long baseMillis = firstWaitMillis << attempt;
    return Optional.of(
        Duration.ofMillis(Math.round(baseMillis * (1 + JITTER * jitter.nextFraction()))));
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
