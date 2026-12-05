package autoppt.core.time;

/** A monotonic clock in nanoseconds, injected so tests control time (performance-design D6). */
@FunctionalInterface
public interface MonotonicClock {
  /** The current reading in nanoseconds; only differences between readings mean anything. */
  long nanoTime();

  /** The system's monotonic clock. */
  static MonotonicClock system() {
    return System::nanoTime;
  }
}
