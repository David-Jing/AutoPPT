package autoppt.core.time;

import java.util.concurrent.ThreadLocalRandom;

/** The random part of a retry wait, a fraction from 0 (inclusive) to 1 (exclusive). */
@FunctionalInterface
public interface JitterSource {
  double nextFraction();

  /** A real random source. */
  static JitterSource random() {
    return () -> ThreadLocalRandom.current().nextDouble();
  }
}
