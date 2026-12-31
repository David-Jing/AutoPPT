package autoppt.core.fakes;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.ReleaseCheckerPort;
import autoppt.core.update.Platform;
import java.net.URI;
import java.util.Map;
import java.util.Optional;

/**
 * An update check whose latest published release is set by the test. A newer release has one link,
 * for an Apple Silicon Mac, as the real check gives only this computer's link (Changed 2026-12-31,
 * u7-packaging code-generation, Step 5).
 */
public final class ScriptedReleaseChecker implements ReleaseCheckerPort {

  private final FailureScript failures = new FailureScript();
  private volatile Version latest = new Version(0, 0, 0);
  private volatile int calls;

  /** The one link a newer release of this version holds. */
  public static URI link(Version version) {
    return URI.create(
        "https://example.test/releases/download/v"
            + version
            + "/"
            + Platform.MACOS_ARM64.zipName(version));
  }

  public ScriptedReleaseChecker latest(Version version) {
    latest = version;
    return this;
  }

  public FailureScript failures() {
    return failures;
  }

  public int calls() {
    return calls;
  }

  @Override
  public Optional<ReleaseInfo> newerThan(Version currentVersion) throws PortFailure {
    calls++;
    failures.throwIfScripted();
    if (latest.compareTo(currentVersion) > 0) {
      return Optional.of(new ReleaseInfo(latest, Map.of(Platform.MACOS_ARM64.id(), link(latest))));
    }
    return Optional.empty();
  }
}
