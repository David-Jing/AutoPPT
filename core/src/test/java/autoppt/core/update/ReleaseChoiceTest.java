package autoppt.core.update;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The choice of what the update check found (FR16.3, FR16.5; NFR10.1; security-design S2). Written
 * before {@link ReleaseChoice} (u7-packaging code-generation, Step 3).
 */
class ReleaseChoiceTest {

  private static final String PREFIX = "https://example.test/releases/download/";
  private static final Version CURRENT = new Version(1, 2, 3);
  private static final Optional<Platform> MAC = Optional.of(Platform.MACOS_ARM64);

  /** The three zips a release holds, under the prefix. */
  private static Map<String, URI> assets(String version) {
    return Map.of(
        "AutoPPT-" + version + "-windows-x64.zip", link(version, "windows-x64"),
        "AutoPPT-" + version + "-macos-arm64.zip", link(version, "macos-arm64"),
        "AutoPPT-" + version + "-macos-x64.zip", link(version, "macos-x64"));
  }

  private static URI link(String version, String computer) {
    return URI.create(PREFIX + "v" + version + "/AutoPPT-" + version + "-" + computer + ".zip");
  }

  private static ReleaseChoice choose(String tag, Map<String, URI> assets, Optional<Platform> on) {
    return ReleaseChoice.choose(CURRENT, tag, assets, on, PREFIX);
  }

  @Test
  void aHigherMajorMinorOrPatchWithThisComputersZipIsNewer() {
    for (String version : new String[] {"2.0.0", "1.3.0", "1.2.4"}) {
      assertThat(choose("v" + version, assets(version), MAC))
          .isEqualTo(
              new ReleaseChoice.Newer(
                  new ReleaseInfo(
                      Version.parse(version),
                      Map.of("macos-arm64", link(version, "macos-arm64")))));
    }
  }

  @Test
  void aNewerReleaseHoldsOnlyThisComputersLink() {
    ReleaseChoice choice = choose("v1.2.4", assets("1.2.4"), Optional.of(Platform.WINDOWS_X64));

    assertThat(choice).isInstanceOf(ReleaseChoice.Newer.class);
    assertThat(((ReleaseChoice.Newer) choice).release().downloadUrls())
        .containsExactly(Map.entry("windows-x64", link("1.2.4", "windows-x64")));
  }

  @Test
  void theSameVersionIsNotNewer() {
    assertThat(choose("v1.2.3", assets("1.2.3"), MAC))
        .isEqualTo(new ReleaseChoice.NotNewer(CURRENT));
  }

  @Test
  void anOlderVersionIsNotNewer() {
    for (String version : new String[] {"1.2.2", "1.1.9", "0.9.9"}) {
      assertThat(choose("v" + version, assets(version), MAC))
          .isEqualTo(new ReleaseChoice.NotNewer(Version.parse(version)));
    }
  }

  @Test
  void aNewerReleaseWithoutThisComputersZipIsNoZip() {
    Map<String, URI> windowsOnly =
        Map.of("AutoPPT-1.2.4-windows-x64.zip", link("1.2.4", "windows-x64"));

    assertThat(choose("v1.2.4", windowsOnly, MAC))
        .isEqualTo(new ReleaseChoice.NoZip(new Version(1, 2, 4)));
  }

  @Test
  void aZipLinkOutsideTheReleasePrefixIsNoZip() {
    Map<String, URI> elsewhere =
        Map.of(
            "AutoPPT-1.2.4-macos-arm64.zip",
            URI.create("https://elsewhere.test/AutoPPT-1.2.4-macos-arm64.zip"));

    assertThat(choose("v1.2.4", elsewhere, MAC))
        .isEqualTo(new ReleaseChoice.NoZip(new Version(1, 2, 4)));
  }

  @Test
  void anUnknownComputerIsNoZip() {
    assertThat(choose("v1.2.4", assets("1.2.4"), Optional.empty()))
        .isEqualTo(new ReleaseChoice.NoZip(new Version(1, 2, 4)));
  }

  @Test
  void aTagThatIsNotAVersionIsBadTag() {
    for (String tag : new String[] {"latest", "1.0", "", "v1.2.4-beta"}) {
      assertThat(choose(tag, assets("1.2.4"), MAC)).isEqualTo(new ReleaseChoice.BadTag(tag));
    }
  }

  @Test
  void aTagWithOrWithoutTheLetterVReadsTheSame() {
    assertThat(choose("v1.2.4", assets("1.2.4"), MAC))
        .isEqualTo(choose("1.2.4", assets("1.2.4"), MAC));
  }
}
