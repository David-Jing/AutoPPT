package autoppt.core.ports;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import java.util.Optional;

/** Implemented in library (ReleaseChecker). U2 owns the signature, U7 builds the implementation. */
public interface ReleaseCheckerPort {
  /**
   * One request to the public latest-release endpoint, within the start-up short limit {@link
   * autoppt.core.startup.StartupTimeLimit#SHORT_CALL} that the connection check also uses (FR16.3).
   * Empty when the latest published release is not newer than currentVersion, or when it has no zip
   * for this computer. A failure, a timeout included, is thrown as a {@link PortFailure}, and the
   * caller stays silent (FR16.5). Changed 2026-12-31, u7-packaging code-generation, Step 1.
   */
  Optional<ReleaseInfo> newerThan(Version currentVersion) throws PortFailure;
}
