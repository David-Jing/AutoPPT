package autoppt.core.testing;

import autoppt.core.time.TimeLimits;
import java.time.Duration;

/**
 * Scaled time limits for tests only (performance-design D2). It lives in testFixtures so no
 * production code can use it; a guard test checks that.
 */
public final class TestTimeLimits {

  private TestTimeLimits() {}

  /** Every standard limit multiplied by the factor, for example 0.01 makes 60 s 600 ms. */
  public static TimeLimits scaled(double factor) {
    if (!(factor > 0) || factor > 1) {
      throw new IllegalArgumentException("factor must be above 0 and at most 1");
    }
    TimeLimits standard = TimeLimits.standard();
    return new TimeLimits(
        scale(standard.quickCheck(), factor),
        scale(standard.serviceCall(), factor),
        scale(standard.googleCall(), factor),
        scale(standard.signIn(), factor),
        scale(standard.fullDownload(), factor));
  }

  private static Duration scale(Duration limit, double factor) {
    return Duration.ofMillis(Math.max(1, Math.round(limit.toMillis() * factor)));
  }
}
