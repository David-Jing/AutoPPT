package autoppt.app.work;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.settings.UpdateChecks;
import autoppt.app.ui.UiText;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.FakeHymnStore;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.FakeSlidesCleaner;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.hymns.ShareKind;
import autoppt.core.layout.HymnLayout;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.SimpleSlideLayout;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.RowId;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.SlidesCleanerPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.run.MakeSlidesRun;
import autoppt.core.service.ServiceStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.RetryOnce;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * No port call, and no read or write of the user settings or the service file, is made on the UI
 * thread (contract C1, NFR2.1; review R8-08). The guard is checked once, then one end-to-end flow
 * of the main window (opening, a passage check, the saves, Make slides, Sign in again after a
 * sign-in stop, Check for updates, a lost connection and closing) runs on {@link
 * VirtualThreadBackgroundWork} with a {@link TestUiThread}, as in the app, with every port it
 * reaches wrapped by {@link UiThreadGuard} (Changed 2026-12-25, u4-service-builder code-generation,
 * Step 18: rewritten for the main window when the slice window was removed).
 */
@U2
class PortCallsOffUiThreadTest {

  private static final Duration LIMIT = Duration.ofSeconds(5);
  private static final String TAG = "autoppt:title-text 2";

  @TempDir Path dir;

  private final UiThreadGuard guard = new UiThreadGuard();
  private final TestUiThread ui = new TestUiThread();
  private final VirtualThreadBackgroundWork work = new VirtualThreadBackgroundWork(ui);
  private final FakeConnectivityProbe probeFake = new FakeConnectivityProbe();
  private final FakeLibrarySync libraryFake = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final FakeGoogleAuth googleFake = new FakeGoogleAuth();
  private final FakeBibleSource bibleFake =
      new FakeBibleSource()
          .with(
              new Passage(
                  "John 8:12",
                  "John 8:12",
                  List.of(new VerseRange(43008012, 43008012)),
                  List.of(new Verse(8, 12, "I am the light"))));
  private final FakeGoogleSlides slidesFake = new FakeGoogleSlides(template());
  private final ConnectivityProbe probe = guard.guard(ConnectivityProbe.class, probeFake);
  private final GoogleAuthPort auth = guard.guard(GoogleAuthPort.class, googleFake);
  private final BibleSource bible = guard.guard(BibleSource.class, bibleFake);
  private final LibrarySyncPort library = guard.guard(LibrarySyncPort.class, libraryFake);
  private final List<String> events = new CopyOnWriteArrayList<>();
  private UserSettings settings;
  private ServiceStore store;
  private ConnectionMonitor monitor;

  @BeforeEach
  void setUp() throws IOException {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    settings = guard.settings(location, files);
    store = guard.serviceStore(location, files);
    monitor = new ConnectionMonitor(probe, work, duration -> Thread.sleep(10), System::nanoTime);
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            events.add("lost");
          }

          @Override
          public void restored() {
            events.add("restored");
          }

          @Override
          public void checked(boolean connected) {
            events.add("checked " + connected);
          }
        });
  }

  @AfterEach
  void tearDown() {
    monitor.stop();
    work.shutdown();
    ui.close();
  }

  private static TemplateInfo template() {
    Placeholder text =
        new Placeholder(
            "{Text}", Optional.of(new BoxSize(800, 400, 28)), Optional.of("Century Gothic"));
    return new TemplateInfo(
        "t1",
        List.of(new TemplateSlide("s2", List.of(TAG), List.of(text), Set.of())),
        List.of(),
        List.of());
  }

  /** Runs the action on the UI thread, as a screen would. */
  private void onUi(Runnable action) throws Exception {
    ui.call(action, LIMIT);
  }

  /** Waits until the condition holds and the UI thread has run everything posted so far. */
  private void await(BooleanSupplier condition, String what) throws InterruptedException {
    long end = System.nanoTime() + LIMIT.toNanos();
    while (System.nanoTime() < end) {
      if (condition.getAsBoolean()) {
        ui.awaitIdle(LIMIT);
        return;
      }
      Thread.sleep(5);
    }
    throw new AssertionError("timed out waiting for " + what + "; events " + events);
  }

  private void assertNoCallOnTheUiThread(String... expectedCalls) {
    assertThat(guard.violations()).isEmpty();
    assertThat(guard.called()).contains(expectedCalls);
    assertThat(guard.calls()).noneMatch(call -> call.endsWith(" on " + TestUiThread.NAME));
  }

  @Test
  void theGuardCatchesAPortCallMadeInATaskListenerOnTheUiThread() throws Exception {
    // The negative check: a listener-side port call is a violation; the task-side one is not.
    work.run(
        TaskKind.PROBE,
        context -> probe.isConnected(),
        new BackgroundWork.TaskListener<Boolean>() {
          @Override
          public void succeeded(Boolean answer) {
            events.add("again " + probe.isConnected());
          }

          @Override
          public void failed(PortFailure failure) {
            events.add("failed");
          }
        });
    await(() -> !events.isEmpty(), "the listener");

    assertThat(events).containsExactly("again true");
    assertThat(guard.calls()).hasSize(2);
    assertThat(guard.calls().getFirst())
        .isEqualTo("ConnectivityProbe.isConnected on autoppt-probe");
    assertThat(guard.violations()).containsExactly("ConnectivityProbe.isConnected on test-ui");
  }

  @Test
  void theMainWindowsSavesChecksRunsSignInAgainAndClosingCallNoPortOnTheUiThread()
      throws Exception {
    AtomicReference<MainWindowViewModel.State> latest = new AtomicReference<>();
    AtomicReference<ProgressViewModel.State> progressState = new AtomicReference<>();
    AtomicReference<ProgressViewModel> progress = new AtomicReference<>();
    MainWindowViewModel.Listener listener =
        new MainWindowViewModel.Listener() {
          @Override
          public void changed(MainWindowViewModel.State state) {
            latest.set(state);
          }

          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {
            events.add("error");
          }

          @Override
          public void openProgress(ProgressViewModel opened) {
            progress.set(opened);
            opened.attach(
                new ProgressViewModel.Listener() {
                  @Override
                  public void changed(ProgressViewModel.State state) {
                    progressState.set(state);
                  }

                  @Override
                  public void openLink(URI link) {}

                  @Override
                  public void copy(String text) {}

                  @Override
                  public void openLogFolder() {}

                  @Override
                  public void close() {}
                });
          }

          @Override
          public void openLink(URI link) {
            events.add("open");
          }

          @Override
          public void openSignInAgain() {
            events.add("sign in again");
          }

          @Override
          public void place(Theme theme, Optional<WindowBounds> bounds) {
            events.add("placed");
          }

          @Override
          public void showServiceRecovered(String line) {}

          @Override
          public void showHymnProblem(MainWindowViewModel.HymnProblem problem) {
            events.add("hymn problem");
          }
        };
    RunFactory runs =
        snapshot ->
            new MakeSlidesRun(
                guard.guard(TemplateReaderPort.class, slidesFake),
                guard.guard(TemplateCopyPort.class, slidesFake),
                guard.guard(SlideWriterPort.class, slidesFake),
                bible,
                new RetryOnce(duration -> {}),
                snapshot,
                new PassageLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                new HymnLayout(
                    TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts(), new Random(1)),
                new TextBlockLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                new SimpleSlideLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                guard.guard(SlidesCleanerPort.class, new FakeSlidesCleaner()),
                MonotonicClock.system());
    MainWindowViewModel model =
        new MainWindowViewModel(
            work,
            store,
            settings,
            library,
            new Configuration(library),
            bible,
            monitor,
            runs,
            auth,
            // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 14.
            new ShareHymn(
                guard.guard(HymnStorePort.class, new FakeHymnStore()),
                library,
                MonotonicClock.system()),
            new ErrorModel("1.0.0", new Redactor()),
            new UiText());
    settings.saveName("Grace");
    ConfigurationSnapshot configuration = new Configuration(libraryFake).load();

    onUi(() -> model.open(listener, configuration, Optional.empty()));
    await(() -> latest.get() != null && latest.get().opened(), "the service");
    assertThat(events).contains("placed");
    RowId row = latest.get().rows().getFirst().id();

    onUi(() -> model.setPassage(row, "John 8:12"));
    onUi(() -> model.passageFieldLeft(row));
    await(() -> guard.called().contains("BibleSource.passage"), "the passage check");
    onUi(() -> model.setRoleName(row, "{Leader}", "Peter"));
    onUi(model::makeSlides);
    await(() -> events.contains("open"), "the opened PPT");

    slidesFake.accessFailures().failNext(Kind.SignInExpired);
    onUi(model::makeSlides);
    await(() -> progressState.get() != null && progressState.get().signInAgain(), "Sign in again");
    onUi(() -> progress.get().signInAgain());
    await(() -> events.contains("sign in again"), "the sign-out");

    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
    AtomicReference<UpdateChecks.Status> updates = new AtomicReference<>();
    onUi(() -> model.watchUpdates(updates::set));
    onUi(model::checkForUpdates);
    await(
        () -> guard.called().contains("LibrarySyncPort.refresh") && !updates.get().running(),
        "Check for updates");

    // A new hymn saved for everyone (Added 2026-12-30, u5-hymns-and-sharing code-generation, Step
    // 14): the name is read and the hymn sent in the task.
    onUi(() -> model.addNewHymn(row, "Love Incarnate", "Love came down"));
    onUi(() -> model.shareHymn(row, ShareKind.ADD));
    await(
        () -> latest.get().makeSlidesEnabled() && guard.called().contains("HymnStorePort.create"),
        "the added hymn");

    bibleFake.failing("John 8:12", Kind.ConnectionLost);
    onUi(model::makeSlides);
    await(() -> events.contains("lost"), "the lost run");
    await(() -> latest.get().makeSlidesEnabled(), "the end of the lost run");

    onUi(
        () ->
            model.close(
                new WindowBounds(10, 20, 1000, 650),
                new MainWindowViewModel.Closing() {
                  @Override
                  public boolean quitAnyway() {
                    events.add("asked");
                    return true;
                  }

                  @Override
                  public void quit() {
                    events.add("quit");
                  }
                }));
    await(() -> events.contains("quit"), "the closing saves");

    assertThat(events).doesNotContain("asked", "error", "hymn problem");
    assertNoCallOnTheUiThread(
        "ServiceStore.load",
        "ServiceStore.save",
        "UserSettings.name",
        "HymnStorePort.create",
        "LibrarySyncPort.recordWritten",
        // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4: the main
        // window reads the name only for a hymn action (Changed 2026-12-30,
        // u5-hymns-and-sharing Step 14).
        "UserSettings.theme",
        "UserSettings.windowBounds",
        "UserSettings.deleteLastWeeks",
        // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8: a run no
        // longer saves name suggestions.
        "UserSettings.saveWindowBounds",
        "LibrarySyncPort.cachedHymns",
        "LibrarySyncPort.refresh",
        "SlidesCleanerPort.mostRecentEarlier",
        "SlidesCleanerPort.leftoversInProgress",
        "TemplateReaderPort.checkAccess",
        "TemplateCopyPort.copyTemplate",
        "SlideWriterPort.writeRow",
        "BibleSource.passage",
        "GoogleAuthPort.signOut");
  }
}
