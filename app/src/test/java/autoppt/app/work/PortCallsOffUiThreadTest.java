package autoppt.app.work;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.cover.CoverViewModel;
import autoppt.app.slice.RunFactory;
import autoppt.app.slice.SliceViewModel;
import autoppt.app.startup.AppSavedDataReader;
import autoppt.app.startup.StartupViewModel;
import autoppt.app.ui.UiText;
import autoppt.app.wizard.WizardViewModel;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.ScriptedReleaseChecker;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.model.Version;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.ReleaseCheckerPort;
import autoppt.core.ports.SignInResult;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.run.MakeSlidesRun;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.secrets.SecretStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.setup.SetupService;
import autoppt.core.startup.SavedData;
import autoppt.core.startup.SavedDataReader;
import autoppt.core.startup.Startup;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import autoppt.core.time.RetryPolicy;
import autoppt.core.time.WritePacer;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * No port call, and no read or write of the saved data, the user settings or the secret store, is
 * ever made on the UI thread (contract C1; review R8-08). Every view model runs here on {@link
 * VirtualThreadBackgroundWork} with a {@link TestUiThread}, as in the app, and every port it can
 * reach is wrapped by {@link UiThreadGuard}, which records each call's thread. The Swing views hold
 * no port at all.
 */
@U2
class PortCallsOffUiThreadTest {

  private static final Duration LIMIT = Duration.ofSeconds(5);
  private static final Path SOURCES = Path.of("src/main/java/autoppt/app");
  private static final String TAG = "autoppt:title-text 2";
  private static final String SETUP =
      "schemaVersion: 1\n"
          + "googleClientId: client-id-1\n"
          + "googleClientSecret: client-secret-1\n"
          + "esvKey: esv-key-1\n"
          + "libraryToken: library-token-1\n"
          + "libraryRepository: owner/AutoPPTData\n";

  @TempDir Path dir;

  private final UiThreadGuard guard = new UiThreadGuard();
  private final TestUiThread ui = new TestUiThread();
  private final VirtualThreadBackgroundWork work = new VirtualThreadBackgroundWork(ui);
  private final FakeConnectivityProbe probeFake = new FakeConnectivityProbe();
  private final FakeLibrarySync libraryFake = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final FakeGoogleAuth googleFake = new FakeGoogleAuth();
  private final FakeBibleSource bibleFake =
      new FakeBibleSource()
          .with(new Passage("John 8:12", "John 8:12", List.of(new Verse(12, "I am the light"))));
  private final FakeGoogleSlides slidesFake = new FakeGoogleSlides(template());
  private final ConnectivityProbe probe = guard.guard(ConnectivityProbe.class, probeFake);
  private final LibrarySyncPort library = guard.guard(LibrarySyncPort.class, libraryFake);
  private final GoogleAuthPort auth = guard.guard(GoogleAuthPort.class, googleFake);
  private final BibleSource bible = guard.guard(BibleSource.class, bibleFake);
  private final List<String> events = new CopyOnWriteArrayList<>();
  private SecretStore secrets;
  private UserSettings settings;
  private ConnectionMonitor monitor;

  @BeforeEach
  void setUp() throws IOException {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    secrets = guard.guard(SecretStore.class, new FileSecretStore(location, files, new Redactor()));
    settings = guard.settings(location, files);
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
  void theGuardCatchesSettingsAndSecretCallsOnTheUiThread() throws Exception {
    onUi(
        () -> {
          settings.name();
          secrets.load();
        });

    assertThat(guard.violations())
        .containsExactly("UserSettings.name on test-ui", "SecretStore.load on test-ui");
  }

  private StartupViewModel.Listener startupListener() {
    return new StartupViewModel.Listener() {
      @Override
      public void changed(StartupViewModel.State state) {
        events.add("startup " + state.phase());
      }

      @Override
      public void openWizard(int firstStep) {
        events.add("wizard " + firstStep);
      }

      @Override
      public void openSlice(ConfigurationSnapshot configuration, List<String> notes) {
        events.add("slice");
      }

      @Override
      public void quit() {
        events.add("quit");
      }
    };
  }

  private StartupViewModel startup(SavedData saved) {
    SavedDataReader reader = guard.guard(SavedDataReader.class, () -> saved);
    return new StartupViewModel(
        new Startup(
            probe,
            guard.guard(ReleaseCheckerPort.class, new ScriptedReleaseChecker()),
            library,
            reader,
            new Configuration(library),
            System::nanoTime,
            new Version(0, 1, 0)),
        work,
        duration -> {},
        new UiText());
  }

  @Test
  void startUpWithNoConnectionThenAFailedDownloadAndTryAgainCallsNoPortOnTheUiThread()
      throws Exception {
    probeFake.thenAnswer(false);
    libraryFake.downloadFailures().failNext(Kind.TimedOut);
    StartupViewModel model = startup(new SavedData(true, true, true, false));

    onUi(() -> model.start(startupListener()));
    await(() -> events.contains("startup LIBRARY_NOT_AVAILABLE"), "LNA");
    onUi(model::tryAgain);
    await(() -> events.contains("slice"), "the slice window");

    assertThat(events).contains("startup NO_CONNECTION");
    assertNoCallOnTheUiThread(
        "ConnectivityProbe.isConnected", "SavedDataReader.read", "LibrarySyncPort.firstDownload");
  }

  @Test
  void startUpThatOpensTheWizardAndThatOpensTheSliceCallsNoPortOnTheUiThread() throws Exception {
    StartupViewModel toWizard = startup(new SavedData(true, false, false, true));
    onUi(() -> toWizard.start(startupListener()));
    await(() -> events.contains("wizard 2"), "the wizard");

    StartupViewModel toSlice = startup(new SavedData(true, true, true, true));
    onUi(() -> toSlice.start(startupListener()));
    await(() -> events.contains("slice"), "the slice window");

    assertNoCallOnTheUiThread(
        "ConnectivityProbe.isConnected",
        "ReleaseCheckerPort.newerThan",
        "SavedDataReader.read",
        "LibrarySyncPort.refresh");
  }

  @Test
  void theWholeWizardCallsNoPortAndTouchesNoSavedDataOnTheUiThread() throws Exception {
    AtomicReference<WizardViewModel.State> latest = new AtomicReference<>();
    WizardViewModel.Listener listener =
        new WizardViewModel.Listener() {
          @Override
          public void changed(WizardViewModel.State state) {
            latest.set(state);
          }

          @Override
          public void finished(ConfigurationSnapshot configuration) {
            events.add("finished");
          }

          @Override
          public void signedInAgain() {
            events.add("signedInAgain");
          }
        };
    WizardViewModel model =
        new WizardViewModel(
            work,
            new SetupService(bible, library, secrets, new Redactor()),
            settings,
            auth,
            library,
            new Configuration(library),
            guard.guard(
                SavedDataReader.class, new AppSavedDataReader(secrets, settings, () -> false)),
            monitor,
            new UiText());
    Path setupFile = dir.resolve("autoppt-setup.yaml");
    Files.writeString(setupFile, SETUP, StandardCharsets.UTF_8);

    onUi(() -> model.open(listener, 1));
    await(() -> latest.get() != null && !latest.get().loading(), "the first load");
    onUi(() -> model.setupFileChosen(setupFile));
    await(() -> latest.get().deleteOffered(), "the accepted setup file");
    onUi(model::deleteSetupFile);
    await(() -> !latest.get().deleteLine().isEmpty(), "the deleted setup file");
    onUi(model::next);
    onUi(() -> model.nameChanged("Grace"));
    onUi(model::next);
    await(() -> latest.get().step() == 3, "step 3");

    googleFake.waitUntilCancelled();
    onUi(model::signIn);
    assertThat(googleFake.awaitWaiting(LIMIT)).isTrue();
    onUi(model::cancelSignIn);
    await(() -> latest.get().signIn() == WizardViewModel.SignIn.IDLE, "the cancelled sign-in");
    googleFake.stopWaiting().nextResult(SignInResult.SIGNED_IN);
    onUi(model::signIn);
    await(() -> latest.get().signIn() == WizardViewModel.SignIn.SIGNED_IN, "the sign-in");

    libraryFake.downloadFailures().failNext(Kind.TimedOut);
    onUi(model::next);
    await(() -> latest.get().library() == WizardViewModel.Library.FAILED, "the failed download");
    onUi(model::tryAgain);
    await(() -> latest.get().finishEnabled(), "the downloaded library");
    onUi(model::finish);
    await(() -> events.contains("finished"), "finish");

    onUi(() -> model.openSignInAgain(listener));
    await(() -> latest.get().signInAgain() && !latest.get().loading(), "sign in again");

    assertNoCallOnTheUiThread(
        "SavedDataReader.read",
        "SecretStore.load",
        "SecretStore.saveKeys",
        "UserSettings.name",
        "UserSettings.saveName",
        "BibleSource.checkKey",
        "GoogleAuthPort.signIn",
        "GoogleAuthPort.cancelSignIn",
        "LibrarySyncPort.firstDownload",
        "LibrarySyncPort.cachedFile");
  }

  @Test
  void theSliceWindowsRunsAndSignInAgainCallNoPortOnTheUiThread() throws Exception {
    AtomicReference<SliceViewModel.State> latest = new AtomicReference<>();
    SliceViewModel.Listener listener =
        new SliceViewModel.Listener() {
          @Override
          public void changed(SliceViewModel.State state) {
            latest.set(state);
          }

          @Override
          public void openLink(URI link) {
            events.add("open");
          }

          @Override
          public void copyLink(URI link) {
            events.add("copy");
          }

          @Override
          public void focusPassage() {
            events.add("focus passage");
          }

          @Override
          public void openSignInAgain() {
            events.add("sign in again");
          }
        };
    RunFactory runs =
        snapshot ->
            new MakeSlidesRun(
                guard.guard(TemplateReaderPort.class, slidesFake),
                guard.guard(TemplateCopyPort.class, slidesFake),
                guard.guard(SlideWriterPort.class, slidesFake),
                bible,
                new RetryPolicy(duration -> {}, () -> 0),
                new WritePacer(() -> 0, duration -> {}),
                new PassageLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()));
    SliceViewModel model = new SliceViewModel(work, runs, auth, settings, monitor, new UiText());
    settings.saveName("Grace");
    ConfigurationSnapshot configuration = new Configuration(libraryFake).load();

    onUi(() -> model.open(listener, configuration, List.of()));
    await(() -> latest.get() != null && !latest.get().greeting().isEmpty(), "the greeting");
    onUi(() -> model.passageChanged("John 8:12"));
    onUi(model::makeSlides);
    await(() -> events.contains("open"), "the opened PPT");
    onUi(model::copyLink);

    slidesFake.accessFailures().failNext(Kind.SignInExpired);
    onUi(model::makeSlides);
    await(() -> latest.get().signInAgainEnabled(), "Sign in again");
    onUi(model::signInAgain);
    await(() -> events.contains("sign in again"), "the sign-out");
    onUi(model::signedInAgain);

    bibleFake.failing("John 8:12", Kind.ConnectionLost);
    onUi(model::makeSlides);
    await(() -> events.contains("lost"), "the lost run");

    assertThat(events).contains("copy");
    assertNoCallOnTheUiThread(
        "UserSettings.name",
        "TemplateReaderPort.checkAccess",
        "TemplateCopyPort.copyTemplate",
        "SlideWriterPort.writeRow",
        "BibleSource.passage",
        "GoogleAuthPort.signOut");
  }

  @Test
  void theCoverAndTheConnectionMonitorCallTheProbeOnlyOffTheUiThread() throws Exception {
    CoverViewModel cover = new CoverViewModel(monitor, new UiText());
    AtomicReference<CoverViewModel.State> latest = new AtomicReference<>();
    cover.setListener(
        new CoverViewModel.Listener() {
          @Override
          public void changed(CoverViewModel.State state) {
            latest.set(state);
          }

          @Override
          public void quit() {
            events.add("quit");
          }
        });
    probeFake.connected(false);

    onUi(monitor::reportLost);
    onUi(cover::tryAgain);
    await(() -> events.contains("checked false"), "the first check");
    probeFake.connected(true);
    onUi(cover::tryAgain);
    await(
        () -> latest.get() != null && latest.get().shown() == CoverViewModel.Shown.HIDDEN,
        "the cover to close");
    int before = probeFake.calls();
    onUi(monitor::start);
    await(() -> probeFake.calls() >= before + 2, "two monitor checks");
    monitor.stop();
    await(() -> !work.isRunning(TaskKind.CONNECTION_MONITOR), "the monitor to stop");

    assertNoCallOnTheUiThread("ConnectivityProbe.isConnected");
  }

  @Test
  void theSwingViewsHoldNoPortAndNeverSignOut() throws IOException {
    List<Path> views;
    try (Stream<Path> files = Files.walk(SOURCES)) {
      views =
          files
              .filter(
                  path -> path.getFileName().toString().matches(".*(Screen|Window|Cover)\\.java"))
              .sorted()
              .toList();
    }

    assertThat(views).hasSize(4);
    for (Path view : views) {
      String source = Files.readString(view, StandardCharsets.UTF_8);
      assertThat(source).as(view.toString()).doesNotContain("autoppt.core.ports", "signOut(");
    }
  }
}
