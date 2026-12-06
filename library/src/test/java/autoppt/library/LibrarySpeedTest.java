package autoppt.library;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.testing.U2;
import autoppt.core.time.TimeLimits;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The library's own speed (performance-requirements NFR3.1 to NFR3.3): with an in-process WireMock
 * library that answers at once, the time measured is the code's own. Each bound is the one the
 * requirement states. The standard time limits are used, so a slow run fails on the bound and not
 * on a scaled-down limit. No warm-up run: each check measures the first call, as a launch makes it.
 */
@U2
class LibrarySpeedTest {

  private static final int HYMNS = 500;
  private static final String TOKEN = "library-token-saved-123";
  private static final String REPO = "/repos/church/AutoPPTData";
  private static final String COMMIT = "c".repeat(40);
  private static final String TREE = "d".repeat(40);
  private static final String TOP = "church-AutoPPTData-ccccccc/";
  private static final String APP_YAML =
      """
      schemaVersion: 1
      templates:
        - id: "template-1"
          language: en
      """;
  private static final ObjectMapper JSON = new ObjectMapper();

  @TempDir Path temp;

  private final WireMockServer api =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private final WireMockServer archiveHost =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private AppDataLocation location;
  private PrivateFiles privateFiles;

  private final SecretStore secrets =
      new SecretStore() {
        @Override
        public Optional<Secrets> load() {
          return Optional.of(
              new Secrets(
                  new SetupKeys("client", "secret", "esv", TOKEN, "church/AutoPPTData"),
                  Optional.empty()));
        }

        @Override
        public void saveKeys(SetupKeys keys) {}

        @Override
        public void saveRefreshToken(String refreshToken) {}

        @Override
        public void removeRefreshToken() {}
      };

  @BeforeEach
  void start() throws IOException {
    api.start();
    archiveHost.start();
    location = AppDataLocation.at(temp.resolve("AutoPPT"));
    privateFiles = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    privateFiles.createFolders();
  }

  @AfterEach
  void stop() {
    api.stop();
    archiveHost.stop();
  }

  private LibrarySync library() {
    LibraryEndpoints endpoints =
        new LibraryEndpoints(
            URI.create(("http://127.0.0.1:" + api.port()) + "/"),
            URI.create(("http://127.0.0.1:" + archiveHost.port())));
    return new LibrarySync(
        secrets, endpoints, TimeLimits.standard(), location, privateFiles, Clock.systemUTC());
  }

  private static String hymn(int number, String firstLine) {
    return """
        ---
        schemaVersion: 1
        id: hymn-%03d
        title: Hymn %d
        language: en
        ---
        [v1]
        %s
        Love incarnate, Love divine

        [c]
        Love shall be our token
        """
        .formatted(number, number, firstLine);
  }

  /** A library of 500 small hymns and its configuration, keyed by path. */
  private static Map<String, String> library500() {
    Map<String, String> files = new LinkedHashMap<>();
    for (int i = 1; i <= HYMNS; i++) {
      files.put("hymns/hymn-%03d.md".formatted(i), hymn(i, "Verse one"));
    }
    files.put("config/app.yaml", APP_YAML);
    return files;
  }

  private static String sha(String content) {
    return LibraryPaths.blobSha(content.getBytes(StandardCharsets.UTF_8));
  }

  private void stubCommit() {
    api.stubFor(
        get(urlPathEqualTo(REPO + "/commits/main"))
            .willReturn(
                aResponse()
                    .withStatus(200)
                    .withHeader("x-ratelimit-remaining", "4999")
                    .withBody(
                        "{\"sha\": \"%s\", \"commit\": {\"tree\": {\"sha\": \"%s\"}}}"
                            .formatted(COMMIT, TREE))));
  }

  private void stubArchive(Map<String, String> files) {
    stubCommit();
    TestArchive archive = new TestArchive().paxGlobalHeader(COMMIT).folder(TOP);
    files.forEach((path, content) -> archive.file(TOP + path, content));
    String link = "/church/AutoPPTData/legacy.tar.gz/" + COMMIT;
    api.stubFor(
        get(urlPathEqualTo(REPO + "/tarball/" + COMMIT))
            .willReturn(
                aResponse()
                    .withStatus(302)
                    .withHeader(
                        "Location",
                        ("http://127.0.0.1:" + archiveHost.port()) + link + "?token=short-lived")));
    archiveHost.stubFor(
        get(urlPathEqualTo(link))
            .willReturn(aResponse().withStatus(200).withBody(archive.gzipped())));
  }

  private void stubListingAndBlobs(Map<String, String> files) {
    stubCommit();
    ObjectNode tree = JSON.createObjectNode().put("sha", TREE).put("truncated", false);
    ArrayNode entries = tree.putArray("tree");
    entries.addObject().put("path", "hymns").put("type", "tree").put("sha", "e".repeat(40));
    files.forEach(
        (path, content) -> {
          entries.addObject().put("path", path).put("type", "blob").put("sha", sha(content));
          api.stubFor(
              get(urlPathEqualTo(REPO + "/git/blobs/" + sha(content)))
                  .willReturn(aResponse().withStatus(200).withBody(content)));
        });
    api.stubFor(
        get(urlPathEqualTo(REPO + "/git/trees/" + TREE))
            .willReturn(aResponse().withStatus(200).withBody(tree.toString())));
  }

  private static Duration timed(ThrowingRunnable action) throws Exception {
    long begin = System.nanoTime();
    action.run();
    return Duration.ofNanos(System.nanoTime() - begin);
  }

  @FunctionalInterface
  private interface ThrowingRunnable {
    void run() throws Exception;
  }

  /** NFR3.2: a full download of a 500-hymn archive that arrives at once adds under 3 seconds. */
  @Test
  void aFullDownloadOf500HymnsAddsUnderThreeSeconds() throws Exception {
    stubArchive(library500());
    LibrarySync library = library();

    Duration took = timed(() -> library.firstDownload(ProgressListener.none()));

    assertThat(library.cacheComplete()).isTrue();
    assertThat(library.cachedHymns()).hasSize(HYMNS);
    assertThat(took).isLessThan(Duration.ofSeconds(3));
  }

  /**
   * NFR3.1: a refresh of 20 changed hymns against a library that answers at once adds under 1
   * second.
   */
  @Test
  void aRefreshOfTwentyChangedFilesAddsUnderOneSecond() throws Exception {
    Map<String, String> files = library500();
    stubArchive(files);
    library().firstDownload(ProgressListener.none());
    for (int i = 1; i <= 20; i++) {
      files.put("hymns/hymn-%03d.md".formatted(i), hymn(i, "Verse one, changed"));
    }
    stubListingAndBlobs(files);
    LibrarySync library = library();

    RefreshResult[] result = new RefreshResult[1];
    Duration took = timed(() -> result[0] = library.refresh());

    assertThat(result[0].fullDownloadNeeded()).isFalse();
    assertThat(result[0].changedPaths()).hasSize(20);
    assertThat(took).isLessThan(Duration.ofSeconds(1));
  }

  /**
   * NFR3.3: reading a cache of 500 hymns and the configuration at start-up takes under 1 second.
   */
  @Test
  void readingACacheOf500HymnsTakesUnderOneSecond() throws Exception {
    stubArchive(library500());
    library().firstDownload(ProgressListener.none());
    LibrarySync atStartUp = library();

    int[] read = new int[1];
    Duration took =
        timed(
            () -> {
              read[0] = atStartUp.cachedHymns().size();
              assertThat(atStartUp.cachedFile("config/app.yaml")).isPresent();
            });

    assertThat(read[0]).isEqualTo(HYMNS);
    assertThat(took).isLessThan(Duration.ofSeconds(1));
  }
}
