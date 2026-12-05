package autoppt.core.testing;

import autoppt.core.time.TimeLimits;
import java.time.Duration;

/**
 * Time limits for tests only (performance-design D2). It lives in testFixtures so no production
 * code can use it; a guard test checks that.
 *
 * <p>Pick {@link #generous()} unless the test's subject is a time limit. A slow CI runner can take
 * a second or more for a first request, so a short limit turns an error-mapping, parsing or happy
 * path test into a timeout. Use {@link #scaled(double)} only in a test about a limit, and then only
 * for the call under test: the server or fake for that call stalls far past the limit, and the
 * setup (server start, a warm-up request, stubs, earlier writes) runs outside the short limit.
 */
public final class TestTimeLimits {

  private TestTimeLimits() {}

  /**
   * The production limits of contract C1 (5 s to 5 minutes), for every test whose subject is not a
   * time limit. Several seconds per call is room for a slow CI runner, and a call that answers at
   * once costs nothing more.
   */
  public static TimeLimits generous() {
    return TimeLimits.standard();
  }

  /**
   * Every standard limit multiplied by the factor, for example 0.01 makes 60 s 600 ms. Only for a
   * test whose subject is a limit; see the class comment.
   */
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
