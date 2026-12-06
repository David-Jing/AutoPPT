package autoppt.core.startup;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.config.Configuration;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.ScriptedReleaseChecker;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.Version;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import autoppt.core.time.MonotonicClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

@U2
class StartupTest {

  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final ScriptedReleaseChecker releases = new ScriptedReleaseChecker();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final List<StartupStatus> statuses = new ArrayList<>();
  private SavedData saved = new SavedData(true, true, true, true);
  private long now;

  private Startup startup() {
    return new Startup(
        probe,
        releases,
        library,
        () -> saved,
        new Configuration(library),
        () -> now,
        new Version(0, 1, 0));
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

  @Test
  void eachStepIsTimedAndAStepOverBudgetIsFlagged() {
    probe.connected(true);
    Startup startup =
        new Startup(
            () -> {
              now += 6_000_000_000L;
              return true;
            },
            releases,
            library,
            () -> saved,
            new Configuration(library),
            () -> now,
            new Version(0, 1, 0));

    startup.run(statuses::add);

    assertThat(startup.timings())
        .extracting(StepTiming::step)
        .contains("probe", "refresh", "ready");
    assertThat(startup.timings().getFirst().overBudget()).isTrue();
    assertThat(startup.timings().get(1).overBudget()).isFalse();
  }

  // NFR2.2 budgets: connection check 1 s, update check 1 s, refresh 3 s. The fakes move the test
  // clock on, so nothing sleeps.

  private static final long MS = 1_000_000L;

  private Startup startupWhereChecksTake(long probeMillis, long updateMillis) {
    return new Startup(
        () -> {
          now += probeMillis * MS;
          return true;
        },
        current -> {
          now += updateMillis * MS;
          return Optional.empty();
        },
        library,
        () -> saved,
        new Configuration(library),
        () -> now,
        new Version(0, 1, 0));
  }

  private static StepTiming timing(Startup startup, String step) {
    return startup.timings().stream().filter(t -> t.step().equals(step)).findFirst().orElseThrow();
  }

  @Test
  void connectionAndUpdateChecksOverOneSecondAreOverBudget() {
    Startup startup = startupWhereChecksTake(1_001, 1_001);

    startup.run(statuses::add);

    assertThat(timing(startup, "probe").budget()).isEqualTo(Duration.ofSeconds(1));
    assertThat(timing(startup, "probe").overBudget()).isTrue();
    assertThat(timing(startup, "update").budget()).isEqualTo(Duration.ofSeconds(1));
    assertThat(timing(startup, "update").overBudget()).isTrue();
  }

  @Test
  void connectionAndUpdateChecksUnderOneSecondAreWithinBudget() {
    Startup startup = startupWhereChecksTake(999, 999);

    startup.run(statuses::add);

    assertThat(timing(startup, "probe").overBudget()).isFalse();
    assertThat(timing(startup, "update").overBudget()).isFalse();
  }

  @Test
  void aRefreshOverThreeSecondsIsOverBudgetAndOneUnderIsNot() {
    Startup startup = startupWhereChecksTake(0, 0);

    library.whileRefreshing(() -> now += 3_001 * MS);
    startup.run(statuses::add);
    assertThat(timing(startup, "refresh").budget()).isEqualTo(Duration.ofSeconds(3));
    assertThat(timing(startup, "refresh").overBudget()).isTrue();

    library.whileRefreshing(() -> now += 2_999 * MS);
    startup.run(statuses::add);
    assertThat(timing(startup, "refresh").overBudget()).isFalse();
  }

  /**
   * NFR2.3 and performance-design D6: with fakes that answer at once, start-up's own code finishes
   * within 1 second, measured on the real monotonic clock. No warm-up run: the first run is the one
   * a launch makes.
   */
  @Test
  void startUpWithFakesThatAnswerAtOnceFinishesWithinOneSecond() {
    Startup startup =
        new Startup(
            probe,
            releases,
            library,
            () -> saved,
            new Configuration(library),
            MonotonicClock.system(),
            new Version(0, 1, 0));

    long begin = System.nanoTime();
    StartupResult result = startup.run(statuses::add);
    Duration took = Duration.ofNanos(System.nanoTime() - begin);

    assertThat(result).isInstanceOf(StartupResult.Ready.class);
    assertThat(took).isLessThan(Duration.ofSeconds(1));
  }
}
