package autoppt.library;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import autoppt.core.ports.ReleaseCheckerPort;
import jakarta.inject.Inject;
import java.util.Objects;
import java.util.Optional;

/**
 * U2's update check (functional-spec SM1): it always reports that no newer version is published and
 * calls nothing, so start-up shows "Checking for updates…" without a new-version screen. The real
 * {@code ReleaseChecker}, with its one request to the latest-release endpoint, is U7's.
 */
public final class FakeReleaseChecker implements ReleaseCheckerPort {

  @Inject
  public FakeReleaseChecker() {}

  @Override
  public Optional<ReleaseInfo> newerThan(Version currentVersion) {
    Objects.requireNonNull(currentVersion, "currentVersion");
    return Optional.empty();
  }
}
