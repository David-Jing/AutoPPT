package autoppt.library;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import autoppt.core.config.Configuration;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.CountingPrivateFiles;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.Hymn;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.SkippedFile;
import autoppt.core.model.Written;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.testing.U2;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@U2
class LibrarySyncTest {

  private static final Duration LIMIT = FileService.LIMIT;

  /** The refresh's or the full download's limit, only in a test about that limit. */
  private static final Duration SHORT = Duration.ofSeconds(2);

  /** How long a stalled file waits: far past the short limit and the standard 5 s refresh. */
  private static final int STALL_MILLIS = 30_000;

  /**
   * The most a refresh that timed out may take on a slow runner: far below the stall, and below the
   * short limit plus the 5 s grace that a call which did not stop would add.
   */
  private static final long BOUND_MILLIS = 5_000;

  private static final String TOKEN = "library-token-saved-123";
  private static final String REPO = "/repos/church/AutoPPTData";
  private static final String COMMIT = "c".repeat(40);
  private static final String TREE = "d".repeat(40);
  private static final String TOP = "church-AutoPPTData-ccccccc/";
  private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  @TempDir Path temp;

  private final WireMockServer api =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private final WireMockServer archiveHost =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private AppDataLocation location;
  private PrivateFiles privateFiles;
  private LibrarySync library;

  /** The lines of recordWritten and recordDeleted. */
  private final List<String> copyLog = new ArrayList<>();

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
    library = libraryWith(LIMIT, privateFiles::writeAtomically);
  }

  private LibraryEndpoints endpoints() {
    return new LibraryEndpoints(
        URI.create(("http://127.0.0.1:" + api.port()) + "/"),
        URI.create(("http://127.0.0.1:" + archiveHost.port())));
  }

  private LibrarySync libraryWith(Duration limit, LibrarySync.StagingWriter writer) {
    return new LibrarySync(
        secrets,
        endpoints(),
        location,
        privateFiles,
        Clock.fixed(NOW, ZoneOffset.UTC),
        writer,
        limit,
        (level, line) -> copyLog.add(level + " " + line));
  }

  /**
   * One request to each fake server outside any short limit: a slow runner's first request can take
   * over a second. Nothing is stubbed, so each answers 404; the requests are then forgotten.
   */
  private void warmUp() throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      for (WireMockServer server : List.of(api, archiveHost)) {
        client.send(
            HttpRequest.newBuilder(URI.create(server.baseUrl() + "/warm-up"))
                .timeout(Duration.ofSeconds(10))
                .build(),
            HttpResponse.BodyHandlers.discarding());
        server.resetRequests();
      }
    }
  }

  /** The library as a new start makes it, with the app's own staging writes. */
  private LibrarySync restarted(PrivateFiles files) {
    return new LibrarySync(secrets, endpoints(), location, files, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @AfterEach
  void stop() {
    api.stop();
    archiveHost.stop();
  }

  // ------------------------------------------------------------------ helpers

  private static String hymn(String id, String title) {
    return """
        ---
        schemaVersion: 1
        id: %s
        title: %s
        language: en
        ---
        Love incarnate, Love divine

        Love shall be our token
        """
        .formatted(id, title);
  }

  private static final String APP_YAML =
      """
      schemaVersion: 1
      templates:
        - id: "template-1"
          language: en
      """;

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

  /** The archive served for the listed commit, through the 302 to the archive host. */
  private void stubArchive(byte[] archive) {
    stubCommit();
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
        get(urlPathEqualTo(link)).willReturn(aResponse().withStatus(200).withBody(archive)));
  }

  private static byte[] archiveOf(Map<String, String> files) {
    TestArchive archive = new TestArchive().paxGlobalHeader(COMMIT).folder(TOP);
    files.forEach((path, content) -> archive.file(TOP + path, content));
    return archive.gzipped();
  }

  /** A complete cache made by a full download of the files. */
  private void downloaded(Map<String, String> files) throws PortFailure {
    stubArchive(archiveOf(files));
    library.firstDownload(ProgressListener.none());
    assertThat(library.cacheComplete()).isTrue();
    api.resetRequests();
    archiveHost.resetRequests();
  }

  /** The listing: the commit, then its tree with the files and their SHAs. */
  private void stubListing(Map<String, String> files) {
    stubCommit();
    ObjectNode tree = JSON.createObjectNode().put("sha", TREE).put("truncated", false);
    ArrayNode entries = tree.putArray("tree");
    entries.addObject().put("path", "hymns").put("type", "tree").put("sha", "e".repeat(40));
    files.forEach(
        (path, content) ->
            entries.addObject().put("path", path).put("type", "blob").put("sha", sha(content)));
    api.stubFor(
        get(urlPathEqualTo(REPO + "/git/trees/" + TREE))
            .willReturn(aResponse().withStatus(200).withBody(tree.toString())));
  }

  private void stubBlob(String content, int delayMillis) {
    api.stubFor(
        get(urlPathEqualTo(REPO + "/git/blobs/" + sha(content)))
            .willReturn(aResponse().withStatus(200).withBody(content).withFixedDelay(delayMillis)));
  }

  private int blobRequests(String content) {
    return api.findAll(getRequestedFor(urlPathEqualTo(REPO + "/git/blobs/" + sha(content)))).size();
  }

  private List<String> titles() {
    return library.cachedHymns().stream().map(Hymn::title).toList();
  }

  private Path libraryFolder() {
    return location.libraryFolder();
  }

  private static Map<String, String> files(String... pathsAndContents) {
    Map<String, String> files = new LinkedHashMap<>();
    for (int i = 0; i < pathsAndContents.length; i += 2) {
      files.put(pathsAndContents[i], pathsAndContents[i + 1]);
    }
    return files;
  }

  // ------------------------------------------------------------------ full download

  @Test
  void theFullDownloadStripsTheTopFolderKeepsHymnsAndConfigAndWritesTheMarker() throws Exception {
    String hymn = hymn("love-incarnate", "Love Incarnate");
    stubArchive(
        archiveOf(
            files(
                "README.md", "# the library",
                "hymns/love-incarnate.md", hymn,
                "config/app.yaml", APP_YAML,
                "config/presets/normal.yaml", "schemaVersion: 1\nrows: []\n",
                "images/logo.png", "not an image")));
    List<Double> progress = new ArrayList<>();

    library.firstDownload(progress::add);

    assertThat(library.cacheComplete()).isTrue();
    assertThat(library.cachedHymns())
        .singleElement()
        .satisfies(
            h -> {
              assertThat(h.hymnId()).isEqualTo("love-incarnate");
              assertThat(h.sha()).isEqualTo(sha(hymn));
              assertThat(h.blocks()).hasSize(2);
              assertThat(h.blocks().get(0).lines()).containsExactly("Love incarnate, Love divine");
            });
    assertThat(library.cachedFile("config/app.yaml"))
        .hasValueSatisfying(
            f -> {
              assertThat(f.content()).isEqualTo(APP_YAML);
              assertThat(f.schemaVersion()).isEqualTo(1);
              assertThat(f.sha()).isEqualTo(sha(APP_YAML));
            });
    assertThat(library.cachedFile("config/presets/normal.yaml")).isPresent();
    assertThat(library.cachedFile("README.md")).isEmpty();
    assertThat(libraryFolder().resolve("images")).doesNotExist();
    assertThat(libraryFolder().resolve(TOP)).doesNotExist();
    assertThat(libraryFolder().resolve(LibrarySync.SWAPPING)).doesNotExist();
    assertThat(progress.get(0)).isEqualTo(0.0);
    assertThat(progress.get(progress.size() - 1)).isEqualTo(1.0);
    assertThat(progress).isSorted().anyMatch(p -> p > 0.05 && p < 0.95);
    // One archive request, for the listed commit and not for its tree.
    api.verify(1, getRequestedFor(urlPathEqualTo(REPO + "/tarball/" + COMMIT)));
    api.verify(0, getRequestedFor(urlPathMatching(".*/git/trees/.*")));
  }

  @Test
  void theArchiveRedirectIsFollowedByHandWithoutTheAuthorizationHeader() throws Exception {
    stubArchive(archiveOf(files("hymns/a.md", hymn("a", "A"))));

    library.firstDownload(ProgressListener.none());

    assertThat(api.findAll(getRequestedFor(urlPathEqualTo(REPO + "/tarball/" + COMMIT))))
        .singleElement()
        .satisfies(r -> assertThat(r.getHeader("Authorization")).isEqualTo("Bearer " + TOKEN));
    assertThat(archiveHost.findAll(anyRequestedFor(anyUrl())))
        .singleElement()
        .satisfies(
            r -> {
              assertThat(r.containsHeader("Authorization")).isFalse();
              assertThat(r.getUrl()).contains("token=short-lived");
            });
  }

  @Test
  void aRedirectToAnyOtherHostIsRefusedAndNotFollowed() {
    stubCommit();
    api.stubFor(
        get(urlPathEqualTo(REPO + "/tarball/" + COMMIT))
            .willReturn(
                aResponse()
                    .withStatus(302)
                    .withHeader("Location", ("http://127.0.0.1:" + api.port()) + "/elsewhere")));
    api.stubFor(get(urlPathEqualTo("/elsewhere")).willReturn(aResponse().withStatus(200)));

    PortFailure failure =
        catchThrowableOfType(
            PortFailure.class, () -> library.firstDownload(ProgressListener.none()));

    assertThat(failure.kind()).isEqualTo(Kind.Unexpected);
    assertThat(failure.code()).isEqualTo("LIBRARY_DOWNLOAD_REDIRECT_REFUSED");
    api.verify(0, getRequestedFor(urlPathEqualTo("/elsewhere")));
    assertThat(archiveHost.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    assertThat(library.cacheComplete()).isFalse();
  }

  @Test
  void linksAndPathsWithDotDotInTheArchiveAreIgnoredAndTheRestIsKept() throws Exception {
    byte[] archive =
        new TestArchive()
            .paxGlobalHeader(COMMIT)
            .folder(TOP)
            .file(TOP + "hymns/a.md", hymn("a", "A"))
            .symlink(TOP + "hymns/link.md", "../../../../secrets.json")
            .file(TOP + "../config/escaped.yaml", "schemaVersion: 1\n")
            .file(TOP + "config/app.yaml", APP_YAML)
            .gzipped();
    stubArchive(archive);

    library.firstDownload(ProgressListener.none());

    assertThat(library.cachedHymns()).extracting(Hymn::hymnId).containsExactly("a");
    assertThat(library.cachedFile("hymns/link.md")).isEmpty();
    assertThat(library.cachedFile("config/escaped.yaml")).isEmpty();
    assertThat(library.cachedFile("config/app.yaml")).isPresent();
    assertThat(libraryFolder().resolve("hymns/link.md")).doesNotExist();
    assertThat(location.root().resolve("escaped.md")).doesNotExist();
    assertThat(temp.resolve("escaped.md")).doesNotExist();
    assertThat(libraryFolder().resolve("escaped.md")).doesNotExist();
  }

  /** Valid YAML just over the 1 MB parse limit, so only its size makes it unreadable. */
  private static String oversized(String yaml) {
    return yaml + "# " + "x".repeat(1_000_000) + "\n";
  }

  @Test
  void anOversizedBlockingConfigWithNoReadableCopyIsStoredAndBlocksTheConfiguration()
      throws Exception {
    String bigApp = oversized(APP_YAML);
    String bigHymn = oversized(hymn("big", "Big"));
    stubArchive(
        archiveOf(
            files(
                "hymns/a.md", hymn("a", "A"),
                "hymns/big.md", bigHymn,
                "config/app.yaml", bigApp)));

    PortFailure failure =
        catchThrowableOfType(
            PortFailure.class, () -> library.firstDownload(ProgressListener.none()));

    assertThat(failure).isNotNull();
    assertThat(failure.kind()).isEqualTo(Kind.NeedsAppUpdate);
    assertThat(failure.code()).isEqualTo("LIBRARY_CONFIG_UNREADABLE");
    assertThat(library.cacheComplete()).isTrue();
    // Stored, so the configuration reports it; the oversized hymn is skipped.
    assertThat(library.cachedFile("config/app.yaml"))
        .hasValueSatisfying(
            f -> {
              assertThat(f.content()).isEqualTo(bigApp);
              assertThat(f.sha()).isEqualTo(sha(bigApp));
            });
    assertThat(Files.readString(libraryFolder().resolve(LibrarySync.MARKER)))
        .contains(sha(bigApp))
        .doesNotContain(sha(bigHymn));
    assertThat(library.cachedFile("hymns/big.md")).isEmpty();
    assertThat(titles()).containsExactly("A");
  }

  @Test
  void aRefreshThatBringsAnUnreadableBlockingConfigWithNoReadableCopyBlocksTheConfiguration()
      throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "A"), "config/app.yaml", APP_YAML));
    String bigTypes = oversized("schemaVersion: 1\ntypes: []\n");
    stubListing(
        files(
            "hymns/a.md",
            hymn("a", "A"),
            "config/app.yaml",
            APP_YAML,
            Configuration.SLIDE_TYPES,
            bigTypes));
    stubBlob(bigTypes, 0);

    PortFailure failure = catchThrowableOfType(PortFailure.class, () -> library.refresh());

    assertThat(failure).isNotNull();
    assertThat(failure.kind()).isEqualTo(Kind.NeedsAppUpdate);
    assertThat(failure.code()).isEqualTo("LIBRARY_CONFIG_UNREADABLE");
    assertThat(library.cachedFile(Configuration.SLIDE_TYPES))
        .hasValueSatisfying(f -> assertThat(f.content()).isEqualTo(bigTypes));
  }

  @Test
  void anOversizedConfigOrHymnNeverReplacesAReadableCopy() throws Exception {
    downloaded(
        files(
            "hymns/a.md", hymn("a", "Old A"),
            "hymns/big.md", hymn("big", "Old Big"),
            "config/app.yaml", APP_YAML));
    stubArchive(
        archiveOf(
            files(
                "hymns/a.md", hymn("a", "New A"),
                "hymns/big.md", oversized(hymn("big", "New Big")),
                "config/app.yaml", oversized(APP_YAML))));

    library.firstDownload(ProgressListener.none());

    assertThat(library.cachedFile("config/app.yaml"))
        .hasValueSatisfying(
            f -> {
              assertThat(f.content()).isEqualTo(APP_YAML);
              assertThat(f.sha()).isEqualTo(sha(APP_YAML));
            });
    assertThat(titles()).containsExactly("New A", "Old Big");
  }

  @Test
  void anArchiveWithASecondTopFolderIsMalformedAndTheOldCacheStays() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "Old A"), "config/app.yaml", APP_YAML));
    byte[] twoTops =
        new TestArchive()
            .paxGlobalHeader(COMMIT)
            .file(TOP + "hymns/a.md", hymn("a", "New A"))
            .file("other-top/hymns/b.md", hymn("b", "B"))
            .gzipped();
    stubArchive(twoTops);

    PortFailure failure =
        catchThrowableOfType(
            PortFailure.class, () -> library.firstDownload(ProgressListener.none()));

    assertThat(failure.kind()).isEqualTo(Kind.Malformed);
    assertThat(failure.code()).isEqualTo("LIBRARY_ARCHIVE_LAYOUT");
    assertThat(library.cacheComplete()).isTrue();
    assertThat(titles()).containsExactly("Old A");
  }

  // ------------------------------------------------------------------ refresh

  @Test
  void aRefreshFetchesOnlyTheChangedFilesWithTheTokenAndSwapsInTheNewSet() throws Exception {
    // The file service's SHA of "hello\n", as git computes it.
    assertThat(sha("hello\n")).isEqualTo("ce013625030ba8dba906f756967f9e9ca394464a");
    downloaded(
        files(
            "hymns/a.md", hymn("a", "Old A"),
            "hymns/b.md", hymn("b", "B"),
            "config/app.yaml", APP_YAML));
    String newA = hymn("a", "New A");
    String newC = hymn("c", "C");
    stubListing(files("hymns/a.md", newA, "hymns/c.md", newC, "config/app.yaml", APP_YAML));
    stubBlob(newA, 0);
    stubBlob(newC, 0);

    RefreshResult result = library.refresh();

    assertThat(result.fullDownloadNeeded()).isFalse();
    assertThat(result.changedPaths()).containsExactly("hymns/a.md", "hymns/c.md");
    assertThat(result.skipped()).isEmpty();
    assertThat(titles()).containsExactly("New A", "C");
    assertThat(library.cachedFile("hymns/b.md")).isEmpty();
    assertThat(libraryFolder().resolve("hymns/b.md")).doesNotExist();
    assertThat(blobRequests(newA)).isEqualTo(1);
    assertThat(blobRequests(APP_YAML)).isZero();
    assertThat(api.findAll(getRequestedFor(urlPathMatching(".*/git/blobs/.*"))))
        .allSatisfy(r -> assertThat(r.getHeader("Authorization")).isEqualTo("Bearer " + TOKEN))
        .allSatisfy(r -> assertThat(r.getUrl()).doesNotContain(TOKEN));
    String marker = Files.readString(libraryFolder().resolve(LibrarySync.MARKER));
    assertThat(marker).contains(sha(newA)).contains(sha(newC)).doesNotContain(sha(hymn("b", "B")));
    assertThat(libraryFolder().resolve(LibrarySync.SWAPPING)).doesNotExist();
  }

  @Test
  void moreThanTwentyChangedFilesAskForTheFullDownloadAndFetchNothing() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "A")));
    Map<String, String> many = new LinkedHashMap<>();
    for (int i = 1; i <= LibrarySync.MAX_REFRESH_FILES + 1; i++) {
      many.put("hymns/h" + i + ".md", hymn("h" + i, "Hymn " + i));
    }
    stubListing(many);

    RefreshResult result = library.refresh();

    assertThat(result.fullDownloadNeeded()).isTrue();
    assertThat(api.findAll(getRequestedFor(urlPathMatching(".*/git/blobs/.*")))).isEmpty();
    assertThat(titles()).containsExactly("A");
  }

  @Test
  void anInterruptedRefreshKeepsTheOldSetAndTheOldMarker() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "Old A"), "hymns/b.md", hymn("b", "Old B")));
    library = libraryWith(SHORT, privateFiles::writeAtomically);
    byte[] markerBefore = Files.readAllBytes(libraryFolder().resolve(LibrarySync.MARKER));
    String newA = hymn("a", "New A");
    String newB = hymn("b", "New B");
    stubListing(files("hymns/a.md", newA, "hymns/b.md", newB));
    stubBlob(newA, 0);
    stubBlob(newB, STALL_MILLIS);
    long start = System.nanoTime();

    PortFailure failure = catchThrowableOfType(PortFailure.class, () -> library.refresh());

    assertThat(failure.kind()).isEqualTo(Kind.TimedOut);
    assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(BOUND_MILLIS);
    assertThat(titles()).containsExactlyInAnyOrder("Old A", "Old B");
    assertThat(Files.readAllBytes(libraryFolder().resolve(LibrarySync.MARKER)))
        .isEqualTo(markerBefore);
    assertThat(library.cacheComplete()).isTrue();
  }

  @Test
  void aLaterRefreshCatchesUpFromTheFilesAlreadyStaged() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "Old A"), "hymns/b.md", hymn("b", "Old B")));
    library = libraryWith(SHORT, privateFiles::writeAtomically);
    String newA = hymn("a", "New A");
    String newB = hymn("b", "New B");
    stubListing(files("hymns/a.md", newA, "hymns/b.md", newB));
    stubBlob(newA, 0);
    stubBlob(newB, STALL_MILLIS);
    assertThatThrownBy(() -> library.refresh()).isInstanceOf(PortFailure.class);
    assertThat(libraryFolder().resolve(LibrarySync.STAGING).resolve("hymns/a.md")).exists();
    stubBlob(newB, 0);
    // The later refresh is not about the limit; the staged files are on disk.
    library = libraryWith(LIMIT, privateFiles::writeAtomically);

    RefreshResult result = library.refresh();

    assertThat(result.changedPaths()).containsExactly("hymns/a.md", "hymns/b.md");
    assertThat(titles()).containsExactly("New A", "New B");
    // The file that arrived before the limit is not fetched again.
    assertThat(blobRequests(newA)).isEqualTo(1);
  }

  @Test
  void aStartThatFindsTheSwappingMarkerTreatsTheCacheAsNotComplete() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "A")));
    // A crash during the swap leaves the renamed marker and no complete one.
    Files.move(
        libraryFolder().resolve(LibrarySync.MARKER), libraryFolder().resolve(LibrarySync.SWAPPING));

    assertThat(library.cacheComplete()).isFalse();
    assertThat(library.cachedHymns()).isEmpty();
    assertThat(library.refresh().fullDownloadNeeded()).isTrue();
    assertThat(api.findAll(anyRequestedFor(anyUrl()))).isEmpty();

    library.firstDownload(ProgressListener.none());

    assertThat(library.cacheComplete()).isTrue();
    assertThat(libraryFolder().resolve(LibrarySync.SWAPPING)).doesNotExist();
    assertThat(titles()).containsExactly("A");
  }

  @Test
  void theFullDownloadAndARefreshForceOnlyTheMarkerToDisk() throws Exception {
    CountingPrivateFiles counting =
        CountingPrivateFiles.at(location, PlatformPermissions.forThisSystem());
    AtomicInteger forced = counting.forcedWrites();
    LibrarySync sync = restarted(counting.files());
    Map<String, String> set = new LinkedHashMap<>();
    for (int i = 1; i <= 500; i++) {
      set.put("hymns/h" + i + ".md", hymn("h" + i, "Hymn " + i));
    }
    set.put("config/app.yaml", APP_YAML);
    stubArchive(archiveOf(set));

    sync.firstDownload(ProgressListener.none());

    assertThat(sync.cachedHymns()).hasSize(500);
    assertThat(forced).as("forced writes in the full download: complete.json only").hasValue(1);

    String changed = hymn("h1", "Hymn 1, changed");
    set.put("hymns/h1.md", changed);
    stubListing(set);
    stubBlob(changed, 0);
    forced.set(0);

    RefreshResult result = sync.refresh();

    assertThat(result.changedPaths()).containsExactly("hymns/h1.md");
    assertThat(forced).as("forced writes in the refresh: complete.json only").hasValue(1);
  }

  /**
   * After a crash the forced marker can list a file whose content never reached the disk. A start
   * that finds such a file treats the cache as not complete, and the full download repairs it.
   */
  private void aFileThatNoLongerMatchesTheMarker(ThrowingConsumer<Path> damage) throws Exception {
    downloaded(
        files(
            "hymns/a.md", hymn("a", "A"),
            "hymns/b.md", hymn("b", "B"),
            "config/app.yaml", APP_YAML));
    damage.accept(libraryFolder());
    LibrarySync atStart = restarted(privateFiles);

    assertThat(atStart.cacheComplete()).isFalse();
    assertThat(atStart.cachedHymns()).isEmpty();
    assertThat(atStart.cachedFile("hymns/b.md")).isEmpty();
    assertThat(atStart.refresh().fullDownloadNeeded()).isTrue();
    assertThat(api.findAll(anyRequestedFor(anyUrl()))).isEmpty();

    atStart.firstDownload(ProgressListener.none());

    assertThat(atStart.cacheComplete()).isTrue();
    assertThat(atStart.cachedHymns()).extracting(Hymn::title).containsExactly("A", "B");
    assertThat(atStart.cachedFile("config/app.yaml"))
        .hasValueSatisfying(f -> assertThat(f.content()).isEqualTo(APP_YAML));
    assertThat(restarted(privateFiles).cacheComplete()).isTrue();
  }

  @FunctionalInterface
  private interface ThrowingConsumer<T> {
    void accept(T value) throws Exception;
  }

  @Test
  void aCachedFileWhoseBytesChangedMakesTheCacheNotComplete() throws Exception {
    aFileThatNoLongerMatchesTheMarker(
        library -> {
          Path a = library.resolve("hymns/a.md");
          byte[] content = Files.readAllBytes(a);
          Files.write(a, Arrays.copyOf(content, content.length / 2));
        });
  }

  @Test
  void aCachedFileThatIsGoneMakesTheCacheNotComplete() throws Exception {
    aFileThatNoLongerMatchesTheMarker(library -> Files.delete(library.resolve("config/app.yaml")));
  }

  @Test
  void oneBadHymnIsSkippedAndATooNewFileNeverReplacesAReadableCopy() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "Good A"), "config/app.yaml", APP_YAML));
    String brokenA = "no front matter here\n";
    String withExtras =
        hymn("d", "D")
            .replace("language: en\n", "language: en\ncomposer: Rossetti\ntags: [x, y]\n");
    String tooNewHymn = hymn("e", "E").replace("schemaVersion: 1", "schemaVersion: 2");
    String tooNewApp = APP_YAML.replace("schemaVersion: 1", "schemaVersion: 2");
    stubListing(
        files(
            "hymns/a.md", brokenA,
            "hymns/d.md", withExtras,
            "hymns/e.md", tooNewHymn,
            "config/app.yaml", tooNewApp));
    stubBlob(brokenA, 0);
    stubBlob(withExtras, 0);
    stubBlob(tooNewHymn, 0);
    stubBlob(tooNewApp, 0);

    RefreshResult result = library.refresh();

    assertThat(result.changedPaths()).containsExactly("hymns/d.md");
    assertThat(result.skipped())
        .containsExactlyInAnyOrder(
            new SkippedFile("hymns/a.md", Kind.Malformed),
            new SkippedFile("hymns/e.md", Kind.NeedsAppUpdate),
            new SkippedFile("config/app.yaml", Kind.NeedsAppUpdate));
    assertThat(result.tooNew()).containsExactlyInAnyOrder("hymns/e.md", "config/app.yaml");
    assertThat(library.cachedHymns())
        .extracting(Hymn::hymnId, Hymn::title)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("a", "Good A"),
            org.assertj.core.groups.Tuple.tuple("d", "D"));
    Hymn d = library.cachedHymns().get(1);
    assertThat(d.extraFrontMatter())
        .containsExactly(Map.entry("composer", "Rossetti"), Map.entry("tags", List.of("x", "y")));
    assertThat(library.cachedFile("config/app.yaml"))
        .hasValueSatisfying(f -> assertThat(f.content()).isEqualTo(APP_YAML));
  }

  @Test
  void listingErrorsMapToTheirFailureKindsAndKeepTheCache() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "A")));
    record Case(int status, Map<String, String> headers, String body, Kind kind) {}
    long reset = NOW.getEpochSecond() + 30;
    List<Case> cases =
        List.of(
            new Case(401, Map.of(), "{\"message\": \"Bad credentials\"}", Kind.KeyRejected),
            new Case(404, Map.of(), "{\"message\": \"Not Found\"}", Kind.KeyRejected),
            new Case(
                403,
                Map.of(),
                "{\"message\": \"Resource not accessible by personal access token\"}",
                Kind.KeyRejected),
            new Case(
                403,
                Map.of("x-ratelimit-remaining", "0", "x-ratelimit-reset", Long.toString(reset)),
                "{\"message\": \"API rate limit exceeded\"}",
                Kind.RateLimited),
            new Case(429, Map.of("Retry-After", "12"), "{}", Kind.RateLimited),
            new Case(503, Map.of(), "busy", Kind.ServerBusy));
    for (Case c : cases) {
      var reply = aResponse().withStatus(c.status()).withBody(c.body());
      c.headers().forEach(reply::withHeader);
      api.stubFor(get(urlPathEqualTo(REPO + "/commits/main")).willReturn(reply));

      PortFailure failure = catchThrowableOfType(PortFailure.class, () -> library.refresh());

      assertThat(failure.kind()).as("status %d", c.status()).isEqualTo(c.kind());
      assertThat(failure.code()).doesNotContain(TOKEN);
    }
    api.stubFor(
        get(urlPathEqualTo(REPO + "/commits/main"))
            .willReturn(
                aResponse()
                    .withStatus(403)
                    .withHeader("x-ratelimit-remaining", "0")
                    .withHeader("x-ratelimit-reset", Long.toString(reset))));
    assertThat(catchThrowableOfType(PortFailure.class, () -> library.refresh()).waitHint())
        .contains(Duration.ofSeconds(30));
    api.stubFor(
        get(urlPathEqualTo(REPO + "/commits/main"))
            .willReturn(aResponse().withStatus(200).withBody(new byte[11 * 1024 * 1024])));
    PortFailure tooLarge = catchThrowableOfType(PortFailure.class, () -> library.refresh());
    assertThat(tooLarge.kind()).isEqualTo(Kind.Malformed);
    assertThat(library.cacheComplete()).isTrue();
    assertThat(titles()).containsExactly("A");
  }

  // ------------------------------------------------------------------ a hymn saved or deleted

  private static Written written(String path, String content) {
    return new Written(path, content.getBytes(StandardCharsets.UTF_8), sha(content));
  }

  private void assertNoRequest() {
    assertThat(api.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    assertThat(archiveHost.findAll(anyRequestedFor(anyUrl()))).isEmpty();
  }

  @Test
  void aSavedHymnIsInTheCopyAtOnceAndTheCopyStaysComplete() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "Old A"), "config/app.yaml", APP_YAML));
    assertThat(titles()).containsExactly("Old A");
    String newA = hymn("a", "New A");
    String added = hymn("b", "Added B");

    library.recordWritten(written("hymns/a.md", newA));
    library.recordWritten(written("hymns/b.md", added));

    assertThat(library.cachedHymns())
        .extracting(Hymn::title, Hymn::sha)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("New A", sha(newA)),
            org.assertj.core.groups.Tuple.tuple("Added B", sha(added)));
    assertThat(Files.readString(libraryFolder().resolve("hymns/a.md"))).isEqualTo(newA);
    assertThat(library.cacheComplete()).isTrue();
    // A new start checks every file against the marker.
    assertThat(restarted(privateFiles).cacheComplete()).isTrue();
    assertThat(library.cachedFile("config/app.yaml")).isPresent();
    assertThat(copyLog).isEmpty();
    assertNoRequest();
  }

  @Test
  void aDeletedHymnIsGoneFromTheCopyAndTheCopyStaysComplete() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "A"), "hymns/b.md", hymn("b", "B")));
    assertThat(titles()).containsExactly("A", "B");

    library.recordDeleted("hymns/a.md");

    assertThat(titles()).containsExactly("B");
    assertThat(libraryFolder().resolve("hymns/a.md")).doesNotExist();
    assertThat(Files.readString(libraryFolder().resolve(LibrarySync.MARKER)))
        .doesNotContain("hymns/a.md")
        .contains("hymns/b.md");
    assertThat(library.cacheComplete()).isTrue();
    assertThat(restarted(privateFiles).cacheComplete()).isTrue();
    // A second delete of the same file changes nothing.
    library.recordDeleted("hymns/a.md");
    assertThat(titles()).containsExactly("B");
    assertThat(copyLog).isEmpty();
    assertNoRequest();
  }

  @Test
  void bytesThatDoNotMatchTheShaMakeTheNextStartRepairTheCopy() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "Old A")));

    library.recordWritten(
        new Written(
            "hymns/a.md",
            hymn("a", "Half written").getBytes(StandardCharsets.UTF_8),
            sha(hymn("a", "New A"))));

    assertThat(restarted(privateFiles).cacheComplete()).isFalse();
  }

  @Test
  void aFileThatCannotBeChangedIsLoggedAndNotThrown() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "A"), "config/app.yaml", APP_YAML));
    byte[] markerBefore = Files.readAllBytes(libraryFolder().resolve(LibrarySync.MARKER));
    // A folder with something in it where the hymn file goes can be neither replaced nor deleted.
    Path blocked = libraryFolder().resolve("hymns/b.md");
    Files.createDirectories(blocked.resolve("inside"));

    library.recordWritten(written("hymns/b.md", hymn("b", "B")));
    library.recordDeleted("hymns/b.md");

    assertThat(copyLog)
        .hasSize(2)
        .allSatisfy(
            line ->
                assertThat(line)
                    .startsWith("WARN library call=record-")
                    .contains("path=hymns/b.md kind=Unexpected code=LIBRARY_DISK")
                    .doesNotContain(temp.toString(), "Love"));
    assertThat(Files.readAllBytes(libraryFolder().resolve(LibrarySync.MARKER)))
        .isEqualTo(markerBefore);
    assertThat(titles()).containsExactly("A");
  }

  @Test
  void onlyAHymnFileCanBeRecorded() throws Exception {
    downloaded(files("hymns/a.md", hymn("a", "A"), "config/app.yaml", APP_YAML));

    for (String path : List.of("config/app.yaml", "hymns/../config/app.yaml", "hymns/a.txt")) {
      assertThatThrownBy(() -> library.recordWritten(written(path, "x")))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> library.recordDeleted(path))
          .isInstanceOf(IllegalArgumentException.class);
    }

    assertThat(library.cachedFile("config/app.yaml"))
        .hasValueSatisfying(f -> assertThat(f.content()).isEqualTo(APP_YAML));
    assertThat(library.cacheComplete()).isTrue();
  }

  @Test
  void aCopyThatIsNotCompleteIsLeftForTheFullDownload() {
    library.recordWritten(written("hymns/a.md", hymn("a", "A")));

    assertThat(libraryFolder().resolve(LibrarySync.MARKER)).doesNotExist();
    assertThat(libraryFolder().resolve("hymns/a.md")).doesNotExist();
    assertThat(library.cacheComplete()).isFalse();
    assertThat(copyLog)
        .containsExactly("WARN library call=record-written path=hymns/a.md kind=NotComplete");
  }

  // ------------------------------------------------------------------ token check

  @Test
  void theTokenCheckUsesTheCandidateValuesAndRejectsWhatTheServiceRefuses() throws Exception {
    String candidate = "/repos/new-church/NewData/commits/main";
    api.stubFor(
        get(urlPathEqualTo(candidate))
            .withHeader("Authorization", equalTo("Bearer candidate-token"))
            .willReturn(aResponse().withStatus(200).withBody("{}")));
    api.stubFor(
        get(urlPathEqualTo(candidate))
            .withHeader("Authorization", equalTo("Bearer refused-token"))
            .willReturn(aResponse().withStatus(401)));
    api.stubFor(
        get(urlPathEqualTo("/repos/new-church/Missing/commits/main"))
            .willReturn(aResponse().withStatus(404)));

    library.checkToken("candidate-token", "new-church/NewData");
    PortFailure refused =
        catchThrowableOfType(
            PortFailure.class, () -> library.checkToken("refused-token", "new-church/NewData"));
    PortFailure missing =
        catchThrowableOfType(
            PortFailure.class, () -> library.checkToken("candidate-token", "new-church/Missing"));
    PortFailure badRepository =
        catchThrowableOfType(
            PortFailure.class, () -> library.checkToken("candidate-token", "../../elsewhere"));

    assertThat(refused.kind()).isEqualTo(Kind.KeyRejected);
    assertThat(missing.kind()).isEqualTo(Kind.KeyRejected);
    assertThat(badRepository.kind()).isEqualTo(Kind.KeyRejected);
    assertThat(api.findAll(anyRequestedFor(anyUrl())))
        .hasSize(3)
        .noneMatch(r -> r.getHeader("Authorization").contains(TOKEN));
  }
}
