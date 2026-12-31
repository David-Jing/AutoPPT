package autoppt.core.update;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import java.net.URI;
import java.util.Map;
import java.util.Optional;

/**
 * What the update check found in the latest published release (FR16.3, FR16.5; NFR10.1;
 * security-design S2): a newer version with this computer's zip, a version that is not newer, a
 * newer version with no usable zip for this computer, or a tag that is not a version. Added
 * 2026-12-31, u7-packaging code-generation, Step 3.
 */
public sealed interface ReleaseChoice {

  /** Newer, with only this computer's link, keyed by {@link Platform#id()}. */
  record Newer(ReleaseInfo release) implements ReleaseChoice {}

  /** The same version as this app, or an older one. */
  record NotNewer(Version latest) implements ReleaseChoice {}

  /** Newer, but with no zip for this computer under the release link prefix. */
  record NoZip(Version latest) implements ReleaseChoice {}

  /** The release's tag is not a version. */
  record BadTag(String tag) implements ReleaseChoice {}

  /**
   * Chooses from the latest release's tag and its files, {@code assets} mapping each file name to
   * its link. Only a link that starts with {@code linkPrefix} is used.
   */
  static ReleaseChoice choose(
      Version current,
      String tag,
      Map<String, URI> assets,
      Optional<Platform> platform,
      String linkPrefix) {
    Version latest;
    try {
      latest = Version.parse(tag);
    } catch (IllegalArgumentException e) {
      return new BadTag(tag);
    }
    if (latest.compareTo(current) <= 0) {
      return new NotNewer(latest);
    }
    if (platform.isEmpty()) {
      return new NoZip(latest);
    }
    URI link = assets.get(platform.get().zipName(latest));
    if (link == null || !link.toString().startsWith(linkPrefix)) {
      return new NoZip(latest);
    }
    return new Newer(new ReleaseInfo(latest, Map.of(platform.get().id(), link)));
  }
}
