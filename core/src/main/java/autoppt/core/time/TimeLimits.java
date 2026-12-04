package autoppt.core.time;

import java.time.Duration;

/**
 * The whole-call time limits of contract C1 (performance-design D2). Production binds only {@link
 * #standard()}; nothing reads a property, variable or file to change a limit (NFR2.10).
 *
 * @param quickCheck the connectivity probe, the library refresh and the update check (5 s)
 * @param serviceCall an ESV passage, the ESV key check and the library token check (10 s)
 * @param googleCall every Google call, the access token and a hymn write (30 s)
 * @param signIn the wait for the browser sign-in (5 minutes)
 * @param fullDownload the first full library download and Reload all hymns (60 s)
 */
public record TimeLimits(
    Duration quickCheck,
    Duration serviceCall,
    Duration googleCall,
    Duration signIn,
    Duration fullDownload) {

  public TimeLimits {
    requirePositive(quickCheck, "quickCheck");
    requirePositive(serviceCall, "serviceCall");
    requirePositive(googleCall, "googleCall");
    requirePositive(signIn, "signIn");
    requirePositive(fullDownload, "fullDownload");
  }

  private static void requirePositive(Duration limit, String name) {
    java.util.Objects.requireNonNull(limit, name);
    if (limit.isZero() || limit.isNegative()) {
      throw new IllegalArgumentException(name + " must be positive");
    }
  }

  /** The limits of contract C1, the only ones production uses. */
  public static TimeLimits standard() {
    return new TimeLimits(
        Duration.ofSeconds(5),
        Duration.ofSeconds(10),
        Duration.ofSeconds(30),
        Duration.ofMinutes(5),
        Duration.ofSeconds(60));
  }
}
