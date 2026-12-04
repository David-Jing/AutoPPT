package autoppt.core.ports;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import java.util.Optional;

/** Implemented in library (ReleaseChecker). U2 owns the signature, U7 builds the implementation. */
public interface ReleaseCheckerPort {
  /**
   * One request to the public latest-release endpoint. Time limit 5 s (FR16.3). Empty when the
   * latest published release is not newer than currentVersion. On TimedOut or any other failure,
   * the caller stays silent (FR16.5).
   */
  Optional<ReleaseInfo> newerThan(Version currentVersion) throws PortFailure;
}
