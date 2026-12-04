package autoppt.core.fakes;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.ReleaseCheckerPort;
import java.util.Map;
import java.util.Optional;

/** An update check whose latest published release is set by the test. */
public final class ScriptedReleaseChecker implements ReleaseCheckerPort {

  private final FailureScript failures = new FailureScript();
  private volatile Version latest = new Version(0, 0, 0);
  private volatile int calls;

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
      return Optional.of(new ReleaseInfo(latest, Map.of()));
    }
    return Optional.empty();
  }
}
