package autoppt.app.startup;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.AppInfo;
import autoppt.app.log.LogCapture;
import autoppt.app.startup.StartupViewModel.Phase;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.ScriptedReleaseChecker;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.Version;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.startup.SavedData;
import autoppt.core.startup.Startup;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

@U2
class StartupViewModelTest {

  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final List<StartupViewModel.State> states = new ArrayList<>();
  private final List<String> opened = new ArrayList<>();
  private List<String> mainNotes;
  private SavedData saved = new SavedData(true, true, true, true);
  private boolean savedReadFailsOnce;
  private final ScriptedReleaseChecker releases = new ScriptedReleaseChecker();

  private final StartupViewModel model =
      new StartupViewModel(
          new Startup(
              probe,
              releases,
              library,
              () -> {
                if (savedReadFailsOnce) {
                  savedReadFailsOnce = false;
                  throw new IllegalStateException("saved data could not be read");
                }
                return saved;
              },
              new Configuration(library),
              new Version(0, 1, 0)),
          work,
          duration -> {},
          new UiText());

  private final StartupViewModel.Listener listener =
      new StartupViewModel.Listener() {
        @Override
        public void changed(StartupViewModel.State state) {
          states.add(state);
        }

        @Override
        public void openWizard(int firstStep) {
          opened.add("wizard " + firstStep);
        }

        @Override
        public void openMainWindow(ConfigurationSnapshot configuration, List<String> notes) {
          opened.add("main window");
          mainNotes = notes;
        }

        @Override
        public void openLink(URI link) {
          opened.add("open " + link);
        }

        @Override
        public void quit() {
          opened.add("quit");
        }
      };

  private List<Phase> phases() {
    return states.stream().map(StartupViewModel.State::phase).distinct().toList();
  }

  private StartupViewModel.State last() {
    return states.getLast();
  }

  @Test
  void theStatusLinesShowInOrderAndTheMainWindowOpensFromABackgroundTask() {
    // Changed 2026-12-25, u4-service-builder code-generation, Step 18: the main window, not the
    // slice window, opens after start-up.
    model.start(listener);

    assertThat(phases())
        .containsExactly(
            Phase.CHECKING_CONNECTION, Phase.CHECKING_UPDATES, Phase.GETTING_READY, Phase.DONE);
    assertThat(states.get(0).message()).isEqualTo("Checking your internet connection\u2026");
    assertThat(states.get(0).version()).isEqualTo("Version " + AppInfo.VERSION);
    assertThat(states.get(0).tryAgainShown()).isFalse();
    assertThat(opened).containsExactly("main window");
    assertThat(mainNotes).isEmpty();
    assertThat(work.started()).containsExactly(TaskKind.STARTUP);
  }

  @Test
  void noConnectionShowsTryAgainAndQuitAndTryAgainChecksAgain() {
    work.hold(TaskKind.NO_CONNECTION_RECHECK);
    probe.thenAnswer(false);

    model.start(listener);

    assertThat(last().phase()).isEqualTo(Phase.NO_CONNECTION);
    assertThat(last().message())
        .isEqualTo("\u26a0 You're not connected to the internet. Connect, then choose Try again.");
    assertThat(last().tryAgainShown()).isTrue();
    assertThat(last().quitShown()).isTrue();
    model.escape();
    assertThat(opened).isEmpty();

    model.tryAgain();
    assertThat(opened).containsExactly("main window");
  }

  @Test
  void theStartupCheckAndEachTryAgainLogTheirConnectionResultAtInfoOnce() {
    work.hold(TaskKind.NO_CONNECTION_RECHECK);
    probe.thenAnswer(false, true);
    try (LogCapture log = LogCapture.of(Startup.class)) {

      model.start(listener);
      model.tryAgain();

      assertThat(log.infoAndAbove())
          .filteredOn(line -> line.contains("connection"))
          .containsExactly(
              "INFO startup connection connected=false", "INFO startup connection connected=true");
    }
  }

  @Test
  void noConnectionChecksAgainByItselfAfterFiveSeconds() {
    work.hold(TaskKind.NO_CONNECTION_RECHECK);
    probe.thenAnswer(false, false);

    model.start(listener);
    assertThat(work.heldCount(TaskKind.NO_CONNECTION_RECHECK)).isEqualTo(1);
    assertThat(work.runHeld(TaskKind.NO_CONNECTION_RECHECK)).isTrue();
    assertThat(last().phase()).isEqualTo(Phase.NO_CONNECTION);
    assertThat(opened).isEmpty();

    assertThat(work.runHeld(TaskKind.NO_CONNECTION_RECHECK)).isTrue();
    assertThat(opened).containsExactly("main window");
    assertThat(probe.calls()).isEqualTo(3);
  }

  @Test
  void missingSavedDataOpensTheWizardAtTheFirstMissingStep() {
    saved = new SavedData(true, false, false, true);

    model.start(listener);

    assertThat(opened).containsExactly("wizard 2");
    assertThat(library.calls()).isEmpty();
  }

  @Test
  void aRefreshNeedingTheFullDownloadShowsS1dWithProgressThenOpens() {
    library.refreshResult(RefreshResult.needsFullDownload());

    model.start(listener);

    assertThat(phases()).contains(Phase.DOWNLOADING);
    assertThat(states.stream().filter(s -> s.phase() == Phase.DOWNLOADING))
        .extracting(StartupViewModel.State::progress)
        .contains(0.5, 1.0);
    assertThat(states.stream().filter(s -> s.phase() == Phase.DOWNLOADING).findFirst().get())
        .extracting(StartupViewModel.State::message)
        .isEqualTo("Checking for updates\u2026");
    assertThat(library.calls()).containsExactly("refresh", "firstDownload");
    assertThat(opened).containsExactly("main window");
    assertThat(mainNotes).isEmpty();
  }

  @Test
  void aFailedFullDownloadOverACompleteCacheOpensWithTheNoteNeverLna() {
    library.refreshResult(RefreshResult.needsFullDownload());
    library.downloadFailures().failNext(Kind.NeedsAppUpdate);

    model.start(listener);

    assertThat(phases()).doesNotContain(Phase.LIBRARY_NOT_AVAILABLE, Phase.UPDATE_REQUIRED);
    assertThat(opened).containsExactly("main window");
    assertThat(mainNotes).containsExactly("Couldn't check for hymn updates");
  }

  @Test
  void aFailedFirstDownloadShowsLnaWithTheKindsMessageAndTryAgainRunsItAgain() {
    saved = new SavedData(true, true, true, false);
    library.downloadFailures().failNext(Kind.KeyRejected).failNext(Kind.TimedOut);

    model.start(listener);
    assertThat(last().phase()).isEqualTo(Phase.LIBRARY_NOT_AVAILABLE);
    assertThat(last().message())
        .isEqualTo(
            "\u26a0 Shared library access doesn't work. Ask the developer for a new setup file.");
    assertThat(last().tryAgainShown()).isTrue();
    assertThat(last().escapeQuits()).isTrue();

    model.tryAgain();
    assertThat(last().message())
        .isEqualTo(
            "\u26a0 The download took too long. Check your connection and choose Try again.");

    model.tryAgain();
    assertThat(opened).containsExactly("main window");
    assertThat(library.calls()).containsExactly("firstDownload", "firstDownload", "firstDownload");
  }

  @Test
  void anUnexpectedStartupFailureShowsTheGenericMessageAndTryAgainRunsNormalStartupAgain() {
    // R8-02: the saved data cannot be read once; that is not a failed library download.
    saved = new SavedData(true, false, false, true);
    savedReadFailsOnce = true;

    model.start(listener);
    assertThat(last().phase()).isEqualTo(Phase.LIBRARY_NOT_AVAILABLE);
    assertThat(last().message()).isEqualTo(new UiText().get("library.couldNotGet"));
    assertThat(last().tryAgainShown()).isTrue();
    assertThat(probe.calls()).isEqualTo(1);

    model.tryAgain();

    assertThat(probe.calls()).isEqualTo(2);
    assertThat(opened).containsExactly("wizard 2");
    assertThat(library.calls()).isEmpty();
  }

  // The new-version screen (M0c, FR16.4, NFR8.1, Q2 A). Added 2026-12-31, u7-packaging
  // code-generation, Step 6.

  private static final Version NEWER = new Version(0, 2, 0);

  @Test
  void aNewerReleaseShowsTheNewVersionScreenWithItsVersion() {
    releases.latest(NEWER);

    model.start(listener);

    assertThat(last().phase()).isEqualTo(Phase.NEW_VERSION);
    assertThat(last().message()).isEqualTo("A new version of AutoPPT is available (0.2.0)");
    assertThat(last().downloadAndContinueShown()).isTrue();
    assertThat(last().tryAgainShown()).isFalse();
    assertThat(last().quitShown()).isFalse();
    assertThat(last().nextStep()).isEmpty();
    assertThat(opened).isEmpty();
    assertThat(library.calls()).isEmpty();
  }

  @Test
  void downloadOpensTheLinkShowsTheNextStepLineAndKeepsTheScreen() {
    releases.latest(NEWER);
    model.start(listener);

    model.download();

    assertThat(opened).containsExactly("open " + ScriptedReleaseChecker.link(NEWER));
    assertThat(last().phase()).isEqualTo(Phase.NEW_VERSION);
    assertThat(last().downloadAndContinueShown()).isTrue();
    assertThat(last().nextStep())
        .isEqualTo(
            "The new version is downloading in your web browser. To update, quit AutoPPT and"
                + " follow Read me first.txt in the new download.");

    model.download();
    assertThat(opened).hasSize(2);
  }

  @Test
  void continueGoesOnToTheMainWindow() {
    releases.latest(NEWER);
    model.start(listener);

    model.continueStartup();

    assertThat(opened).containsExactly("main window");
    assertThat(library.calls()).containsExactly("refresh");
    assertThat(releases.calls()).isEqualTo(1);
  }

  @Test
  void escapeOnTheNewVersionScreenMeansContinue() {
    releases.latest(NEWER);
    model.start(listener);

    model.escape();

    assertThat(opened).containsExactly("main window");
    assertThat(last().phase()).isEqualTo(Phase.DONE);
  }

  @Test
  void aTooNewConfigurationShowsUpdateRequiredWithQuitOnlyAndEscapeQuits() {
    saved = new SavedData(true, true, true, false);
    library.downloadFailures().failNext(Kind.NeedsAppUpdate);

    model.start(listener);

    assertThat(last().phase()).isEqualTo(Phase.UPDATE_REQUIRED);
    assertThat(last().message())
        .isEqualTo(
            "This version of AutoPPT can't read the shared library. Ask the developer for the new"
                + " version.");
    assertThat(last().tryAgainShown()).isFalse();
    assertThat(last().quitShown()).isTrue();
    model.tryAgain();
    assertThat(library.calls()).containsExactly("firstDownload");
    model.escape();
    assertThat(opened).containsExactly("quit");
  }
}
