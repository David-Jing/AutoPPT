package autoppt.core.model;

import java.net.URI;
import java.util.Map;
import java.util.Objects;

/** A published release: its version and one download link per platform (contract C5). */
public record ReleaseInfo(Version version, Map<String, URI> downloadUrls) {
  public ReleaseInfo {
    Objects.requireNonNull(version, "version");
    downloadUrls = Map.copyOf(downloadUrls);
  }
}
