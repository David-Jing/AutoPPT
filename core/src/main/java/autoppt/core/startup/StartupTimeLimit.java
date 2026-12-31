package autoppt.core.startup;

import java.time.Duration;

/**
 * The one short time limit of the start-up network calls: the connection check and the update check
 * (NFR2.1, FR1.2, FR16.3). Each call uses it as its connect timeout, its request timeout and its
 * whole-call limit, so start-up never waits longer than this for either answer. It is not the
 * shared library's download limit. Added 2026-12-31, u7-packaging code-generation, Step 1.
 */
public final class StartupTimeLimit {

  /** The whole-call limit of each start-up network call. */
  public static final Duration SHORT_CALL = Duration.ofSeconds(5);

  private StartupTimeLimit() {}
}
