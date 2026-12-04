package autoppt.core.model;

/** Receives progress from 0 to 1, called from the downloading thread (contract C5). */
@FunctionalInterface
public interface ProgressListener {
  /** A fraction from 0 to 1. */
  void progress(double fraction);

  /** A listener that ignores progress. */
  static ProgressListener none() {
    return fraction -> {};
  }
}
