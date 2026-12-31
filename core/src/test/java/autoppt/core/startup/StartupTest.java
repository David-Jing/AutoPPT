package autoppt.core.startup;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.config.Configuration;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.ScriptedReleaseChecker;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

@U2
class StartupTest {

  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final ScriptedReleaseChecker releases = new ScriptedReleaseChecker();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final List<StartupStatus> statuses = new ArrayList<>();
  private SavedData saved = new SavedData(true, true, true, true);

  private Startup startup() {
    return new Startup(
        probe, releases, library, () -> saved, new Configuration(library), new Version(0, 1, 0));
  }

  private StartupResult run() {
    return startup().run(statuses::add);
  }

  @Test
  void notConnectedStopsAtTheFirstLine() {
    probe.connected(false);

    assertThat(run()).isEqualTo(new StartupResult.NoConnection());
    assertThat(statuses).containsExactly(StartupStatus.CHECKING_CONNECTION);
    assertThat(library.calls()).isEmpty();
  }

  @Test
  void missingDataOpensTheWizardAtTheFirstMissingStep() {
    releases.failures().failNext(Kind.TimedOut);
    saved = new SavedData(false, false, false, false);
    assertThat(run()).isEqualTo(new StartupResult.Wizard(1));

    saved = new SavedData(true, false, false, true);
    assertThat(run()).isEqualTo(new StartupResult.Wizard(2));

    saved = new SavedData(true, true, false, true);
    assertThat(run()).isEqualTo(new StartupResult.Wizard(3));
    assertThat(library.calls()).isEmpty();
  }

  @Test
  void completeCacheIsRefreshedAndTheAppGetsReady() {
    StartupResult result = run();

    assertThat(result).isInstanceOf(StartupResult.Ready.class);
    assertThat(((StartupResult.Ready) result).notes()).isEmpty();
    assertThat(statuses)
        .containsExactly(
            StartupStatus.CHECKING_CONNECTION,
            StartupStatus.CHECKING_UPDATES,
            StartupStatus.GETTING_READY);
    assertThat(library.calls()).containsExactly("refresh");
    assertThat(releases.calls()).isEqualTo(1);
  }

  @Test
  void failedRefreshFallsBackToTheCacheWithANote() {
    library.refreshFailures().failNext(Kind.ServerBusy).failNext(Kind.KeyRejected);

    assertThat(((StartupResult.Ready) run()).notes())
        .containsExactly(StartupNote.COULD_NOT_CHECK_UPDATES);
    assertThat(((StartupResult.Ready) run()).notes())
        .containsExactly(StartupNote.NEW_SETUP_FILE_NEEDED);
  }

  @Test
  void tooNewFilesWithACachedCopyGiveTheNewerVersionNote() {
    library.refreshResult(new RefreshResult(List.of(), List.of(), List.of("hymns/x.md")));

    assertThat(((StartupResult.Ready) run()).notes())
        .containsExactly(StartupNote.NEWER_VERSION_NEEDED);
  }

  @Test
  void tooNewConfigurationWithNoReadableCopyIsUpdateRequired() {
    library.refreshFailures().failNext(Kind.NeedsAppUpdate);
    assertThat(run()).isEqualTo(new StartupResult.UpdateRequired());

    library.withFile(
        new LibraryFile(
            Configuration.APP,
            "sha",
            2,
            ConfigFiles.APP.replace("schemaVersion: 1", "schemaVersion: 2")));
    assertThat(run()).isEqualTo(new StartupResult.UpdateRequired());
  }

  @Test
  void incompleteCacheRunsTheFullDownloadAndItsFailureIsLibraryNotAvailable() {
    saved = new SavedData(true, true, true, false);
    library.downloadFailures().failNext(Kind.ServerBusy);

    assertThat(run()).isEqualTo(new StartupResult.LibraryNotAvailable(Kind.ServerBusy));
    assertThat(statuses).contains(StartupStatus.DOWNLOADING);

    assertThat(startup().retryDownload(statuses::add)).isInstanceOf(StartupResult.Ready.class);
    assertThat(library.calls()).containsExactly("firstDownload", "firstDownload");
  }

  @Test
  void aRefreshWithTooManyChangesRunsTheFullDownloadWithProgress() {
    library.refreshResult(RefreshResult.needsFullDownload());
    List<Double> progress = new ArrayList<>();
    StartupListener listener =
        new StartupListener() {
          @Override
          public void status(StartupStatus status) {
            statuses.add(status);
          }

          @Override
          public void progress(double fraction) {
            progress.add(fraction);
          }
        };

    StartupResult result = startup().run(listener);

    assertThat(result).isInstanceOf(StartupResult.Ready.class);
    assertThat(((StartupResult.Ready) result).notes()).isEmpty();
    assertThat(library.calls()).containsExactly("refresh", "firstDownload");
    assertThat(statuses)
        .containsExactly(
            StartupStatus.CHECKING_CONNECTION,
            StartupStatus.CHECKING_UPDATES,
            StartupStatus.DOWNLOADING,
            StartupStatus.GETTING_READY);
    assertThat(progress).containsExactly(0.5, 1.0);
  }

  // The new-version screen (FR16.4, FR16.5). Added 2026-12-31, U7 code-generation, Step 5.

  @Test
  void aNewerReleaseStopsAtTheNewVersionScreenBeforeTheLibrary() {
    Version newer = new Version(0, 2, 0);
    releases.latest(newer);

    ReleaseInfo release =
        new ReleaseInfo(newer, Map.of("macos-arm64", ScriptedReleaseChecker.link(newer)));

    assertThat(run()).isEqualTo(new StartupResult.NewVersion(release));
    assertThat(statuses)
        .containsExactly(StartupStatus.CHECKING_CONNECTION, StartupStatus.CHECKING_UPDATES);
    assertThat(library.calls()).isEmpty();
  }

  @Test
  void continueAfterTheNewVersionScreenRefreshesTheLibraryAndGetsReady() {
    releases.latest(new Version(0, 2, 0));
    Startup startup = startup();
    startup.run(statuses::add);

    StartupResult result = startup.continueAfterNewVersion(statuses::add);

    assertThat(result).isInstanceOf(StartupResult.Ready.class);
    assertThat(library.calls()).containsExactly("refresh");
    assertThat(releases.calls()).isEqualTo(1);
  }

  @Test
  void continueAfterTheNewVersionScreenOpensTheWizardWhenSetupDataIsMissing() {
    releases.latest(new Version(0, 2, 0));
    saved = new SavedData(true, false, false, true);
    Startup startup = startup();
    startup.run(statuses::add);

    assertThat(startup.continueAfterNewVersion(statuses::add))
        .isEqualTo(new StartupResult.Wizard(2));
    assertThat(library.calls()).isEmpty();
  }

  @Test
  void aTimedOutUpdateCheckCarriesOnSilently() {
    releases.latest(new Version(0, 2, 0));
    releases.failures().failNext(Kind.TimedOut);

    StartupResult result = run();

    assertThat(result).isInstanceOf(StartupResult.Ready.class);
    assertThat(((StartupResult.Ready) result).notes()).isEmpty();
    assertThat(library.calls()).containsExactly("refresh");
  }

  @Test
  void aFailedFullDownloadOverACompleteCacheOpensWithTheCacheForEveryKind() {
    library.refreshResult(RefreshResult.needsFullDownload());

    for (Kind kind : List.of(Kind.NeedsAppUpdate, Kind.KeyRejected, Kind.TimedOut)) {
      library.downloadFailures().failNext(kind);

      StartupResult result = run();

      assertThat(result).as(kind.name()).isInstanceOf(StartupResult.Ready.class);
      assertThat(((StartupResult.Ready) result).notes())
          .as(kind.name())
          .containsExactly(StartupNote.COULD_NOT_CHECK_UPDATES);
    }
    assertThat(library.calls())
        .containsExactly(
            "refresh", "firstDownload", "refresh", "firstDownload", "refresh", "firstDownload");
  }
}
