package autoppt.library;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import autoppt.core.config.Configuration;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.Hymn;
import autoppt.core.model.ProgressListener;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.SkippedFile;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The library sync (S4, changed 2026-12-06, simplification): the whole archive into a temporary
 * folder, the configuration checked, the old cache deleted and the new folder renamed into place.
 */
@U2
class LibrarySyncTest {

  private static final String TOKEN = "library-token-saved-123";
  private static final String REPO = "/repos/church/AutoPPTData";
  private static final String TOP = "church-AutoPPTData-ccccccc/";
  private static final String LINK = "/church/AutoPPTData/legacy.tar.gz/main";

  @TempDir Path temp;

  private final WireMockServer api =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private final WireMockServer archiveHost =
      new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort().gzipDisabled(true));
  private AppDataLocation location;
  private LibrarySync library;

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
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    library =
        new LibrarySync(
            secrets,
            new LibraryEndpoints(
                URI.create("http://127.0.0.1:" + api.port() + "/"),
                URI.create("http://127.0.0.1:" + archiveHost.port())),
            TestTimeLimits.generous(),
            location,
            files);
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
        [v1]
        Love incarnate, Love divine
        """
        .formatted(id, title);
  }

  /** The five configuration files the app loads, and the given files. */
  private static Map<String, String> library(String... pathsAndContents) {
    Map<String, String> files = new LinkedHashMap<>();
    files.put(Configuration.APP, ConfigFiles.APP);
    files.put(Configuration.SLIDE_TYPES, ConfigFiles.TYPES);
    files.put(Configuration.NORMAL_PRESET, ConfigFiles.NORMAL);
    files.put(Configuration.LAYOUT, ConfigFiles.LAYOUT);
    files.put(Configuration.FONTS, ConfigFiles.FONTS);
    for (int i = 0; i < pathsAndContents.length; i += 2) {
      files.put(pathsAndContents[i], pathsAndContents[i + 1]);
    }
    return files;
  }

  private static byte[] archiveOf(Map<String, String> files) {
    TestArchive archive = new TestArchive().paxGlobalHeader("c".repeat(40)).folder(TOP);
    files.forEach((path, content) -> archive.file(TOP + path, content));
    return archive.gzipped();
  }

  /** The archive of {@code main}, served through the 302 to the archive host. */
  private void stubArchive(byte[] archive) {
    api.stubFor(
        get(urlPathEqualTo(REPO + "/tarball/main"))
            .willReturn(
                aResponse()
                    .withStatus(302)
                    .withHeader(
                        "Location",
                        "http://127.0.0.1:" + archiveHost.port() + LINK + "?token=short-lived")));
    archiveHost.stubFor(
        get(urlPathEqualTo(LINK)).willReturn(aResponse().withStatus(200).withBody(archive)));
  }

  /** A cache made by a sync of the files. */
  private void synced(Map<String, String> files) throws PortFailure {
    stubArchive(archiveOf(files));
    library.firstDownload(ProgressListener.none());
    api.resetRequests();
    archiveHost.resetRequests();
  }

  private List<String> titles() {
    return library.cachedHymns().stream().map(Hymn::title).toList();
  }

  private Path downloadFolder() {
    return location.root().resolve(LibrarySync.DOWNLOAD_FOLDER);
  }

  // ------------------------------------------------------------------ the sync

  @Test
  void aSyncStripsTheTopFolderKeepsHymnsAndConfigAndReportsProgress() throws Exception {
    stubArchive(
        archiveOf(
            library(
                "README.md", "# the library",
                "hymns/love-incarnate.md", hymn("love-incarnate", "Love Incarnate"),
                "images/logo.png", "not an image")));
    List<Double> progress = new ArrayList<>();
    assertThat(library.cacheComplete()).isFalse();

    library.firstDownload(progress::add);

    assertThat(library.cacheComplete()).isTrue();
    assertThat(titles()).containsExactly("Love Incarnate");
    assertThat(library.cachedFile(Configuration.APP))
        .hasValueSatisfying(
            f -> {
              assertThat(f.content()).isEqualTo(ConfigFiles.APP);
              assertThat(f.schemaVersion()).isEqualTo(1);
            });
    assertThat(library.cachedFile("README.md")).isEmpty();
    assertThat(location.libraryFolder().resolve("images")).doesNotExist();
    assertThat(downloadFolder()).doesNotExist();
    assertThat(progress.getFirst()).isEqualTo(0.0);
    assertThat(progress.getLast()).isEqualTo(1.0);
    assertThat(progress).isSorted();
  }

  @Test
  void theArchiveRedirectIsFollowedByHandWithoutTheAuthorizationHeader() throws Exception {
    stubArchive(archiveOf(library()));

    library.firstDownload(ProgressListener.none());

    assertThat(api.findAll(getRequestedFor(urlPathEqualTo(REPO + "/tarball/main"))))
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
    api.stubFor(
        get(urlPathEqualTo(REPO + "/tarball/main"))
            .willReturn(
                aResponse()
                    .withStatus(302)
                    .withHeader("Location", "http://127.0.0.1:" + api.port() + "/elsewhere")));

    PortFailure failure =
        catchThrowableOfType(
            PortFailure.class, () -> library.firstDownload(ProgressListener.none()));

    assertThat(failure.code()).isEqualTo("LIBRARY_DOWNLOAD_REDIRECT_REFUSED");
    api.verify(0, getRequestedFor(urlPathEqualTo("/elsewhere")));
    assertThat(library.cacheComplete()).isFalse();
  }

  @Test
  void aLaterSyncReplacesTheWholeCache() throws Exception {
    synced(library("hymns/a.md", hymn("a", "Old A"), "hymns/b.md", hymn("b", "B")));
    stubArchive(archiveOf(library("hymns/a.md", hymn("a", "New A"), "hymns/c.md", hymn("c", "C"))));

    RefreshResult result = library.refresh();

    assertThat(result.skipped()).isEmpty();
    assertThat(titles()).containsExactly("New A", "C");
    assertThat(location.libraryFolder().resolve("hymns/b.md")).doesNotExist();
    assertThat(downloadFolder()).doesNotExist();
  }

  @Test
  void aFailedDownloadKeepsTheOldCache() throws Exception {
    synced(library("hymns/a.md", hymn("a", "A")));
    api.stubFor(
        get(urlPathEqualTo(REPO + "/tarball/main")).willReturn(aResponse().withStatus(503)));

    PortFailure failure = catchThrowableOfType(PortFailure.class, () -> library.refresh());

    assertThat(failure.kind()).isEqualTo(Kind.ServerBusy);
    assertThat(library.cacheComplete()).isTrue();
    assertThat(titles()).containsExactly("A");
    assertThat(downloadFolder()).doesNotExist();
  }

  @Test
  void aConfigurationThatDoesNotLoadKeepsTheOldCache() throws Exception {
    synced(library("hymns/a.md", hymn("a", "A")));
    Map<String, String> tooNew = library("hymns/a.md", hymn("a", "New A"));
    tooNew.put(Configuration.APP, ConfigFiles.APP.replace("schemaVersion: 1", "schemaVersion: 2"));
    stubArchive(archiveOf(tooNew));

    PortFailure newer = catchThrowableOfType(PortFailure.class, () -> library.refresh());

    Map<String, String> missing = library("hymns/a.md", hymn("a", "New A"));
    missing.remove(Configuration.SLIDE_TYPES);
    stubArchive(archiveOf(missing));
    PortFailure incomplete = catchThrowableOfType(PortFailure.class, () -> library.refresh());

    assertThat(newer.kind()).isEqualTo(Kind.NeedsAppUpdate);
    assertThat(incomplete.kind()).isEqualTo(Kind.Malformed);
    assertThat(titles()).containsExactly("A");
    assertThat(library.cachedFile(Configuration.APP).orElseThrow().content())
        .isEqualTo(ConfigFiles.APP);
  }

  @Test
  void aBadOrTooNewHymnIsSkippedAndReportedAndTheRestIsKept() throws Exception {
    stubArchive(
        archiveOf(
            library(
                "hymns/a.md", hymn("a", "A"),
                "hymns/broken.md", "no front matter",
                "hymns/newer.md",
                    hymn("newer", "N").replace("schemaVersion: 1", "schemaVersion: 9"))));

    RefreshResult result = library.refresh();

    assertThat(titles()).containsExactly("A");
    assertThat(result.skipped())
        .extracting(SkippedFile::path)
        .containsExactlyInAnyOrder("hymns/broken.md", "hymns/newer.md");
    assertThat(result.tooNew()).containsExactly("hymns/newer.md");
  }

  @Test
  void aLeftoverDownloadFolderIsDeletedByTheNextSync() throws Exception {
    Files.createDirectories(downloadFolder().resolve("hymns"));
    Files.writeString(downloadFolder().resolve("hymns/half.md"), "half");
    stubArchive(archiveOf(library("hymns/a.md", hymn("a", "A"))));

    library.firstDownload(ProgressListener.none());

    assertThat(downloadFolder()).doesNotExist();
    assertThat(location.libraryFolder().resolve("hymns/half.md")).doesNotExist();
    assertThat(titles()).containsExactly("A");
  }

  @Test
  void linksAndPathsWithDotDotInTheArchiveAreIgnored() throws Exception {
    Map<String, String> files = library("hymns/a.md", hymn("a", "A"));
    TestArchive archive = new TestArchive().folder(TOP);
    files.forEach((path, content) -> archive.file(TOP + path, content));
    archive
        .symlink(TOP + "hymns/link.md", "../../../../secrets.json")
        .file(TOP + "../config/escaped.yaml", "schemaVersion: 1\n");
    stubArchive(archive.gzipped());

    library.firstDownload(ProgressListener.none());

    assertThat(titles()).containsExactly("A");
    assertThat(location.libraryFolder().resolve("hymns/link.md")).doesNotExist();
    assertThat(location.root().resolve("config/escaped.yaml")).doesNotExist();
  }

  // ------------------------------------------------------------------ token check, not in U2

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

    library.checkToken("candidate-token", "new-church/NewData");
    PortFailure refused =
        catchThrowableOfType(
            PortFailure.class, () -> library.checkToken("refused-token", "new-church/NewData"));

    assertThat(refused.kind()).isEqualTo(Kind.KeyRejected);
    assertThat(api.findAll(anyRequestedFor(anyUrl())))
        .hasSize(2)
        .noneMatch(r -> r.getHeader("Authorization").contains(TOKEN));
  }

  @Test
  void theReloadAndHymnWriteStepsAreNotBuiltInU2() {
    PortFailure reload =
        catchThrowableOfType(
            PortFailure.class, () -> library.downloadAllToTemporary(ProgressListener.none()));

    assertThat(reload.code()).isEqualTo("NOT_IN_U2");
    assertThatThrownBy(() -> library.recordDeleted("a"))
        .isInstanceOf(UnsupportedOperationException.class)
        .hasMessage("NOT_IN_U2");
  }
}
