package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeHymnStore;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.FakeServiceStore;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.log.Redactor;
import autoppt.core.model.RowId;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.time.MonotonicClock;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Closing the main window (W5 step 4, performance-design D3 closing, R31): the quit question during
 * a run, then the final service save, then the settings save with the window's size and position,
 * then the quit. No window is opened. Added 2026-12-25, u4-service-builder code-generation, Step
 * 18. Written after the code.
 */
class CloseOrderTest {

  private static final Clock WEDNESDAY =
      Clock.fixed(Instant.parse("2026-09-23T14:00:00Z"), ZoneId.of("America/Toronto"));
  private static final WindowBounds BOUNDS = new WindowBounds(10, 20, 1000, 650);

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeServiceStore store = new FakeServiceStore();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final List<String> events = new ArrayList<>();
  private UserSettings settings;
  private MainWindowViewModel model;

  /** The screen flow's side of closing: the answer to the quit question, and the quit. */
  private final class Host implements MainWindowViewModel.Closing {
    private final boolean quitAnyway;

    Host(boolean quitAnyway) {
      this.quitAnyway = quitAnyway;
    }

    @Override
    public boolean quitAnyway() {
      events.add("asked");
      return quitAnyway;
    }

    @Override
    public void quit() {
      events.add("quit");
    }
  }

  @BeforeEach
  void setUp() throws Exception {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    settings = new UserSettings(location, files);
    ConnectionMonitor monitor =
        new ConnectionMonitor(new FakeConnectivityProbe(), work, duration -> {}, System::nanoTime);
    // The run is held in these tests, so it is never built.
    RunFactory runs =
        snapshot -> {
          throw new AssertionError("the run is not made in these tests");
        };
    model =
        new MainWindowViewModel(
            work,
            store,
            settings,
            library,
            new Configuration(library),
            new FakeBibleSource(),
            monitor,
            runs,
            new RecordingAuth(new FakeGoogleAuth()),
            new ShareHymn(new FakeHymnStore(), library, MonotonicClock.system()),
            new ErrorModel("1.0.0", new Redactor()),
            new UiText(),
            WEDNESDAY);
    model.open(
        new MainWindowViewModel.Listener() {
          @Override
          public void changed(MainWindowViewModel.State state) {}

          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {
            events.add("error");
          }

          @Override
          public void openProgress(ProgressViewModel progress) {}

          @Override
          public void openLink(URI link) {}

          @Override
          public void openSignInAgain() {}

          @Override
          public void place(Theme theme, Optional<WindowBounds> bounds) {}

          @Override
          public void showServiceRecovered(String line) {}

          @Override
          public void showHymnProblem(MainWindowViewModel.HymnProblem problem) {}
        },
        new Configuration(library).load(),
        Optional.empty());
  }

  private RowId firstRow() {
    return model.state().rows().getFirst().id();
  }

  private List<TaskKind> savesAfterOpening() {
    // The first SERVICE_LOAD and SERVICE_SAVE are the opening's.
    return work.started().subList(2, work.started().size());
  }

  @Test
  void withNoRunTheFinalServiceSaveRunsThenTheSettingsSaveThenTheAppQuits() {
    model.setTitle(firstRow(), "Last words");
    work.hold(TaskKind.SERVICE_SAVE).hold(TaskKind.SETTINGS_SAVE);

    model.close(BOUNDS, new Host(false));

    assertThat(events).isEmpty();
    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isEqualTo(1);
    assertThat(work.heldCount(TaskKind.SETTINGS_SAVE)).isZero();

    work.runHeld(TaskKind.SERVICE_SAVE);
    assertThat(store.saved().getLast().rows().getFirst().title()).isEqualTo("Last words");
    assertThat(work.heldCount(TaskKind.SETTINGS_SAVE)).isEqualTo(1);
    assertThat(events).isEmpty();

    work.runHeld(TaskKind.SETTINGS_SAVE);
    assertThat(events).containsExactly("quit");
    assertThat(settings.windowBounds()).contains(BOUNDS);
    assertThat(savesAfterOpening())
        .containsExactly(TaskKind.SERVICE_SAVE, TaskKind.SERVICE_SAVE, TaskKind.SETTINGS_SAVE);
  }

  @Test
  void aSaveRunningWhenTheWindowClosesIsFollowedByTheFinalSaveAndEditsAreThenIgnored() {
    work.hold(TaskKind.SERVICE_SAVE);
    RowId row = firstRow();
    model.setTitle(row, "One");

    model.close(BOUNDS, new Host(false));
    model.setTitle(row, "Typed while closing");
    model.add("bible-passage");

    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isEqualTo(1);
    work.runHeld(TaskKind.SERVICE_SAVE);
    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isEqualTo(1);
    work.runHeld(TaskKind.SERVICE_SAVE);

    assertThat(store.saved())
        .extracting(saved -> saved.rows().getFirst().title())
        .containsExactly("", "One", "One");
    assertThat(store.saved().getLast().rows()).hasSize(1);
    assertThat(events).containsExactly("quit");
    assertThat(model.state().makeSlidesEnabled()).isFalse();
  }

  @Test
  void duringARunKeepMakingSlidesChangesNothing() {
    model.setPassage(firstRow(), "John 8:12");
    work.hold(TaskKind.RUN);
    model.makeSlides();
    int saves = store.saved().size();

    model.close(BOUNDS, new Host(false));

    assertThat(events).containsExactly("asked");
    assertThat(model.closing()).isFalse();
    assertThat(store.saved()).hasSize(saves);
    assertThat(settings.windowBounds()).isEmpty();
    model.setTitle(firstRow(), "Still editing");
    assertThat(store.saved()).hasSize(saves + 1);
  }

  @Test
  void duringARunQuitAnywaySavesTheServiceAndTheSettingsThenQuits() {
    model.setPassage(firstRow(), "John 8:12");
    work.hold(TaskKind.RUN);
    model.makeSlides();

    model.close(BOUNDS, new Host(true));

    assertThat(events).containsExactly("asked", "quit");
    assertThat(store.saved().getLast().rows().getFirst().passage()).isEqualTo("John 8:12");
    assertThat(settings.windowBounds()).contains(BOUNDS);
  }

  @Test
  void aFailedFinalSaveIsLoggedAndTheAppStillQuitsWithoutTheErrorDialog() {
    store.savesFail(true);

    model.close(BOUNDS, new Host(false));

    assertThat(events).containsExactly("quit");
    assertThat(settings.windowBounds()).contains(BOUNDS);
  }

  @Test
  void aSettingsSaveStillRunningWhenTheWindowClosesDoesNotStopTheWindowPlaceBeingSaved() {
    // Added 2026-12-25 after the code-generation review: Settings' own save may still run.
    work.hold(TaskKind.SETTINGS_SAVE);
    work.run(TaskKind.SETTINGS_SAVE, context -> null, BackgroundWork.TaskListener.ignoring());

    model.close(BOUNDS, new Host(false));

    assertThat(events).containsExactly("quit");
    assertThat(settings.windowBounds()).contains(BOUNDS);
  }

  /**
   * A save frees its kind before its end reaches the Swing thread. Closing in that gap must wait
   * for the end, then make one final save, and quit only after it wrote. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes; written before the code.
   */
  @Test
  void closingBeforeARunningSavesEndArrivesWaitsForItAndRunsOneFinalSave() {
    work.holdEnds(TaskKind.SERVICE_SAVE);
    model.setTitle(firstRow(), "Last words");
    work.hold(TaskKind.SERVICE_SAVE);

    model.close(BOUNDS, new Host(false));
    work.deliverEnds(TaskKind.SERVICE_SAVE);

    assertThat(events).isEmpty();
    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isEqualTo(1);
    work.runHeld(TaskKind.SERVICE_SAVE);
    assertThat(events).containsExactly("quit");
    assertThat(store.saved().getLast().rows().getFirst().title()).isEqualTo("Last words");
    assertThat(savesAfterOpening())
        .containsExactly(TaskKind.SERVICE_SAVE, TaskKind.SERVICE_SAVE, TaskKind.SETTINGS_SAVE);
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void anEditBeforeARunningSavesEndArrivesIsSavedAfterIt() {
    work.holdEnds(TaskKind.SERVICE_SAVE);
    RowId row = firstRow();
    model.setTitle(row, "One");
    model.setTitle(row, "Two");
    assertThat(savesAfterOpening()).containsExactly(TaskKind.SERVICE_SAVE);

    work.deliverEnds(TaskKind.SERVICE_SAVE);

    assertThat(savesAfterOpening()).containsExactly(TaskKind.SERVICE_SAVE, TaskKind.SERVICE_SAVE);
    assertThat(store.saved().getLast().rows().getFirst().title()).isEqualTo("Two");
  }

  @Test
  void closingTwiceRunsTheClosingOnce() {
    work.hold(TaskKind.SERVICE_SAVE);

    model.close(BOUNDS, new Host(false));
    model.close(BOUNDS, new Host(false));
    work.runHeld(TaskKind.SERVICE_SAVE);

    assertThat(events).containsExactly("quit");
    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isZero();
  }
}
