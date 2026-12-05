package autoppt.core.time;

import java.time.Duration;

/** Waits for a time; injected so tests do not wait (performance-design D3). */
@FunctionalInterface
public interface Sleeper {
  /** Waits for the given time, or throws if the thread is interrupted first. */
  void sleep(Duration duration) throws InterruptedException;

  /** The real sleeper. */
  static Sleeper system() {
    return duration -> Thread.sleep(duration);
  }
}
