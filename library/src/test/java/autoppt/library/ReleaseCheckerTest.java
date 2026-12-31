package autoppt.library;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.update.Platform;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The update check against recorded release replies (FR16.3, FR16.5; NFR9.1, NFR10.1). No test
 * calls the real address. Added 2026-12-31, u7-packaging code-generation, Step 4.
 */
class ReleaseCheckerTest {

  private static final String PATH = "/repos/David-Jing/AutoPPT/releases/latest";
  private static final Version CURRENT = new Version(1, 0, 0);

  private final WireMockServer api =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private final List<String> logged = new ArrayList<>();
  private ReleaseChecker checker;

  @BeforeEach
  void start() {
    api.start();
    checker =
        new ReleaseChecker(
            URI.create("http://127.0.0.1:" + api.port() + PATH),
            Optional.of(Platform.MACOS_ARM64),
            (level, line) -> logged.add(level + " " + line));
  }

  @AfterEach
  void stop() {
    api.stop();
  }

  private static String link(String file) {
    return ReleaseChecker.LINK_PREFIX + "v1.1.0/" + file;
  }

  /** A release reply with the tag and the files given as name and link pairs. */
  private void reply(String tag, String... files) {
    StringBuilder assets = new StringBuilder();
    for (int i = 0; i < files.length; i += 2) {
      if (!assets.isEmpty()) {
        assets.append(',');
      }
      assets
          .append("{\"name\":\"")
          .append(files[i])
          .append("\",\"browser_download_url\":\"")
          .append(files[i + 1])
          .append("\"}");
    }
    api.stubFor(
        get(urlPathEqualTo(PATH))
            .willReturn(
                aResponse()
                    .withStatus(200)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"tag_name\":\"" + tag + "\",\"assets\":[" + assets + "]}")));
  }

  private LoggedRequest onlyRequest() {
    List<LoggedRequest> requests = api.findAll(anyRequestedFor(anyUrl()));
    assertThat(requests).hasSize(1);
    return requests.get(0);
  }

  @Test
  void aNewerReleaseGivesOnlyThisComputersLinkWithNoKeySent() throws Exception {
    reply(
        "v1.1.0",
        "AutoPPT-1.1.0-windows-x64.zip",
        link("AutoPPT-1.1.0-windows-x64.zip"),
        "AutoPPT-1.1.0-macos-arm64.zip",
        link("AutoPPT-1.1.0-macos-arm64.zip"),
        "AutoPPT-1.1.0-macos-x64.zip",
        link("AutoPPT-1.1.0-macos-x64.zip"));

    Optional<ReleaseInfo> answer = checker.newerThan(CURRENT);

    assertThat(answer)
        .contains(
            new ReleaseInfo(
                new Version(1, 1, 0),
                Map.of("macos-arm64", URI.create(link("AutoPPT-1.1.0-macos-arm64.zip")))));
    LoggedRequest request = onlyRequest();
    assertThat(request.containsHeader("Authorization")).isFalse();
    assertThat(request.getHeader("User-Agent")).isEqualTo("AutoPPT/1.0.0");
    assertThat(request.getHeader("Accept")).isEqualTo("application/vnd.github+json");
    assertThat(logged).containsExactly("INFO update check result=newer version=1.1.0");
  }

  @Test
  void aNewerReleaseWithNoUsableZipForThisComputerGivesNothing() throws Exception {
    reply(
        "v1.1.0",
        "AutoPPT-1.1.0-windows-x64.zip",
        link("AutoPPT-1.1.0-windows-x64.zip"),
        "AutoPPT-1.1.0-macos-arm64.zip",
        "https://elsewhere.test/AutoPPT-1.1.0-macos-arm64.zip");

    assertThat(checker.newerThan(CURRENT)).isEmpty();
    assertThat(logged).containsExactly("INFO update check result=no-zip version=1.1.0");
  }

  @Test
  void aServerErrorIsServerBusyAndIsLoggedAsFailed() {
    api.stubFor(get(urlPathEqualTo(PATH)).willReturn(aResponse().withStatus(500)));

    PortFailure failure = catchThrowableOfType(PortFailure.class, () -> checker.newerThan(CURRENT));

    assertThat(failure).isNotNull();
    assertThat(failure.kind()).isEqualTo(Kind.ServerBusy);
    assertThat(logged)
        .containsExactly(
            "INFO update check result=failed version=none kind=ServerBusy code=RELEASE_500");
  }
}
