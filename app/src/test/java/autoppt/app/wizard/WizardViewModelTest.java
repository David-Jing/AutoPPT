package autoppt.app.wizard;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.startup.AppSavedDataReader;
import autoppt.app.ui.UiText;
import autoppt.app.wizard.WizardViewModel.Library;
import autoppt.app.wizard.WizardViewModel.SignIn;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.app.work.TestUiThread;
import autoppt.app.work.VirtualThreadBackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SignInResult;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.settings.UserSettings;
import autoppt.core.setup.SetupService;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@U2
class WizardViewModelTest {

  private static final String SETUP =
      "schemaVersion: 1\n"
          + "googleClientId: client-id-1\n"
          + "googleClientSecret: client-secret-1\n"
          + "esvKey: esv-key-1\n"
          + "libraryToken: library-token-1\n"
          + "libraryRepository: owner/AutoPPTData\n";
  private static final SetupKeys KEYS =
      new SetupKeys("client-id-0", "client-secret-0", "esv-key-0", "library-0", "owner/data");

  @TempDir Path dir;

  private final FakeBibleSource bible = new FakeBibleSource();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final FakeGoogleAuth google = new FakeGoogleAuth();
  private final RecordingAuth auth = new RecordingAuth(google);
  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final List<WizardViewModel.State> states = new ArrayList<>();
  private final List<String> events = new ArrayList<>();
  private final AtomicReference<WizardViewModel.State> latest = new AtomicReference<>();
  private FileSecretStore secrets;
  private UserSettings settings;
  private ConnectionMonitor monitor;
  private boolean cacheComplete;

  @BeforeEach
  void folders() throws IOException {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    secrets = new FileSecretStore(location, files, new Redactor());
    settings = new UserSettings(location, files);
  }

  private WizardViewModel model(BackgroundWork background) {
    monitor = new ConnectionMonitor(probe, background, duration -> {}, System::nanoTime);
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            events.add("cover");
          }

          @Override
          public void restored() {
            events.add("uncover");
          }
        });
    return new WizardViewModel(
        background,
        new SetupService(bible, library, secrets, new Redactor()),
        settings,
        auth,
        library,
        new Configuration(library),
        new AppSavedDataReader(secrets, settings, () -> cacheComplete),
        monitor,
        new UiText());
  }

  private WizardViewModel model() {
    return model(work);
  }

  private final WizardViewModel.Listener listener =
      new WizardViewModel.Listener() {
        @Override
        public void changed(WizardViewModel.State state) {
          states.add(state);
          latest.set(state);
        }

        @Override
        public void finished(ConfigurationSnapshot configuration) {
          events.add("finished " + configuration.app().templates().getFirst().id());
        }

        @Override
        public void signedInAgain() {
          events.add("signedInAgain");
        }
      };

  private WizardViewModel.State last() {
    return states.getLast();
  }

  private Path setupFile() throws IOException {
    Path file = dir.resolve("autoppt-setup.yaml");
    Files.writeString(file, SETUP, StandardCharsets.UTF_8);
    return file;
  }

  private void savedKeysAndName() throws Exception {
    secrets.saveKeys(KEYS);
    settings.saveName("Grace");
  }

  @Test
  void itOpensAtTheFirstMissingStepWithWhatIsSavedFilledIn() throws Exception {
    savedKeysAndName();
    WizardViewModel model = model();

    model.open(listener, 3);
    assertThat(last().step()).isEqualTo(3);
    assertThat(last().name()).isEqualTo("Grace");
    assertThat(last().nextEnabled()).isFalse();

    model.back();
    assertThat(last().step()).isEqualTo(2);
    assertThat(last().nextEnabled()).isTrue();
    model.back();
    assertThat(last().step()).isEqualTo(1);
    assertThat(last().scriptureLine()).isEqualTo("\u2714 Scripture text is ready");
    assertThat(last().libraryLine()).isEqualTo("\u2714 Shared library access is ready");
    assertThat(last().backEnabled()).isFalse();
    assertThat(last().deleteOffered()).isFalse();

    model.next();
    model.next();
    assertThat(last().step()).isEqualTo(3);
    assertThat(work.started()).containsExactly(TaskKind.LOAD);
  }

  @Test
  void aSetupFileIsCheckedWithItsCandidateValuesAndSavedOnlyWhenBothPass() throws Exception {
    WizardViewModel model = model();
    model.open(listener, 1);
    assertThat(last().nextEnabled()).isFalse();
    assertThat(last().scriptureLine()).isEmpty();
    Path file = setupFile();

    model.setupFileChosen(file);
    assertThat(bible.checkedKeys()).containsExactly("esv-key-1");
    assertThat(last().scriptureLine()).isEqualTo("\u2714 Scripture text is ready");
    assertThat(last().nextEnabled()).isTrue();
    assertThat(last().deleteOffered()).isTrue();
    assertThat(secrets.load().orElseThrow().keys().esvKey()).isEqualTo("esv-key-1");

    model.deleteSetupFile();
    assertThat(file).doesNotExist();
    assertThat(last().deleteLine()).isEqualTo("\u2714 The setup file was deleted.");

    bible.keyCheck().failNext(Kind.KeyRejected);
    Files.writeString(file, SETUP.replace("esv-key-1", "esv-key-2"), StandardCharsets.UTF_8);
    model.setupFileChosen(file);
    assertThat(last().scriptureLine())
        .isEqualTo(
            "\u26a0 The scripture key doesn't work. Ask the developer for a new setup file.");
    assertThat(last().libraryLine()).isEqualTo("\u2714 Shared library access is ready");
    assertThat(last().nextEnabled()).isFalse();
    assertThat(secrets.load().orElseThrow().keys().esvKey()).isEqualTo("esv-key-1");
    assertThat(work.started()).contains(TaskKind.SETUP_CHECK, TaskKind.SAVE);

    Path notSetup = dir.resolve("notes.txt");
    Files.writeString(notSetup, "just: [unclosed", StandardCharsets.UTF_8);
    model.setupFileChosen(notSetup);
    assertThat(last().setupMessage())
        .isEqualTo(
            "\u26a0 This isn't a setup file AutoPPT can read. Ask the developer for a new setup"
                + " file.");
    assertThat(last().nextEnabled()).isFalse();

    bible.keyCheck().failNext(Kind.ConnectionLost);
    model.setupFileChosen(file);
    assertThat(events).containsExactly("cover");
    assertThat(last().step()).isEqualTo(1);
    assertThat(last().setupMessage()).isEmpty();
    assertThat(secrets.load().orElseThrow().keys().esvKey()).isEqualTo("esv-key-1");
  }

  @Test
  void theNameStepNeedsANameAndSavesItBeforeSignIn() throws Exception {
    secrets.saveKeys(KEYS);
    WizardViewModel model = model();
    model.open(listener, 2);
    assertThat(last().nextEnabled()).isFalse();

    model.nameChanged("   ");
    assertThat(last().nextEnabled()).isFalse();
    model.next();
    assertThat(last().step()).isEqualTo(2);

    model.nameChanged(" Grace ");
    model.next();
    assertThat(last().step()).isEqualTo(3);
    assertThat(settings.name()).contains("Grace");
    assertThat(work.started()).containsExactly(TaskKind.LOAD, TaskKind.SAVE);
    assertThat(last().signInEnabled()).isTrue();
    model.back();
    assertThat(last().step()).isEqualTo(2);
  }

  @Test
  void signInResultsShowTheirLinesAndOnlySignedInTurnsNextOn() throws Exception {
    savedKeysAndName();
    WizardViewModel model = model();
    model.open(listener, 3);

    google.nextResult(SignInResult.CANCELLED);
    model.signIn();
    assertThat(last().signInLine())
        .isEqualTo("\u26a0 If Google showed an error, ask the developer for a new setup file.");
    assertThat(last().nextEnabled()).isFalse();

    google.nextResult(SignInResult.MISSING_ACCESS);
    model.signIn();
    assertThat(last().signInLine())
        .isEqualTo("\u26a0 Please allow all the requested access and sign in again.");
    assertThat(last().step()).isEqualTo(3);

    google.signInFailures().failNext(Kind.KeyRejected);
    model.signIn();
    assertThat(last().signInLine())
        .isEqualTo(
            "\u26a0 This setup file doesn't work with Google sign-in. Ask the developer for a new"
                + " setup file.");

    google.nextResult(SignInResult.SIGNED_IN);
    model.signIn();
    assertThat(last().signIn()).isEqualTo(SignIn.SIGNED_IN);
    assertThat(last().signInLine()).isEqualTo("\u2714 Signed in with Google");
    assertThat(last().nextEnabled()).isTrue();
    assertThat(last().signInEnabled()).isFalse();
    assertThat(work.started()).filteredOn(kind -> kind == TaskKind.SIGN_IN).hasSize(4);
  }

  @Test
  void cancelDuringTheWaitEndsItOffTheUiThreadAndKeepsTheStep() throws Exception {
    savedKeysAndName();
    google.waitUntilCancelled();
    try (TestUiThread ui = new TestUiThread()) {
      VirtualThreadBackgroundWork background = new VirtualThreadBackgroundWork(ui);
      WizardViewModel model = model(background);
      ui.call(() -> model.open(listener, 3), Duration.ofSeconds(5));
      await(state -> !state.loading());

      ui.call(model::signIn, Duration.ofSeconds(5));
      assertThat(google.awaitWaiting(Duration.ofSeconds(5))).isTrue();
      WizardViewModel.State waiting = await(state -> state.signIn() == SignIn.WAITING);
      assertThat(waiting.signInLine())
          .isEqualTo("\u27f3 Waiting for you to sign in in your browser\u2026");
      assertThat(waiting.signInEnabled()).isFalse();
      assertThat(waiting.backEnabled()).isFalse();
      assertThat(waiting.cancelEnabled()).isTrue();

      ui.call(model::cancelSignIn, Duration.ofSeconds(5));
      WizardViewModel.State cancelled = await(state -> state.signIn() == SignIn.IDLE);
      assertThat(cancelled.signInLine())
          .isEqualTo("\u26a0 If Google showed an error, ask the developer for a new setup file.");
      assertThat(cancelled.step()).isEqualTo(3);
      assertThat(cancelled.backEnabled()).isTrue();
      assertThat(google.cancelCalls()).isEqualTo(1);
      assertThat(auth.calls())
          .hasSize(2)
          .allSatisfy(call -> assertThat(call).doesNotEndWith(TestUiThread.NAME));
      background.shutdown();
    }
  }

  @Test
  void theLibraryStepDownloadsWithProgressAndTryAgainRestartsAFailedDownload() throws Exception {
    savedKeysAndName();
    secrets.saveRefreshToken("refresh-1");
    library.downloadFailures().failNext(Kind.TimedOut);
    WizardViewModel model = model();
    model.open(listener, 3);
    assertThat(last().signIn()).isEqualTo(SignIn.SIGNED_IN);

    model.next();
    assertThat(last().step()).isEqualTo(4);
    assertThat(last().library()).isEqualTo(Library.FAILED);
    assertThat(last().libraryMessage())
        .isEqualTo(
            "\u26a0 The download took too long. Check your connection and choose Try again.");
    assertThat(last().tryAgainShown()).isTrue();
    assertThat(last().backEnabled()).isTrue();
    assertThat(last().finishEnabled()).isFalse();

    model.tryAgain();
    assertThat(states).extracting(WizardViewModel.State::progress).contains(0.5);
    assertThat(last().library()).isEqualTo(Library.READY);
    assertThat(last().libraryMessage()).isEqualTo("\u2714 Shared library is ready");
    assertThat(last().finishEnabled()).isTrue();

    model.finish();
    assertThat(events).containsExactly("finished t1");
    assertThat(work.started()).filteredOn(kind -> kind == TaskKind.DOWNLOAD).hasSize(2);
  }

  @Test
  void aTooNewLibraryHasNoTryAgainAndALostConnectionRestartsTheDownloadWhenItReturns()
      throws Exception {
    savedKeysAndName();
    secrets.saveRefreshToken("refresh-1");
    library.downloadFailures().failNext(Kind.NeedsAppUpdate).failNext(Kind.ConnectionLost);
    WizardViewModel model = model();
    model.open(listener, 3);

    model.next();
    assertThat(last().libraryMessage())
        .isEqualTo(
            "This version of AutoPPT can't read the shared library. Ask the developer for the new"
                + " version.");
    assertThat(last().tryAgainShown()).isFalse();

    model.back();
    model.next();
    assertThat(events).containsExactly("cover");
    assertThat(last().library()).isEqualTo(Library.DOWNLOADING);

    monitor.checkNow();
    assertThat(events).containsExactly("cover", "uncover");
    assertThat(last().library()).isEqualTo(Library.READY);

    model.back();
    model.next();
    assertThat(last().library()).isEqualTo(Library.READY);
    assertThat(library.calls()).filteredOn("firstDownload"::equals).hasSize(3);
  }

  @Test
  void theSignInAgainVariantShowsOnlyStepThreeAndReturnsAfterSigningIn() throws Exception {
    savedKeysAndName();
    WizardViewModel model = model();

    model.openSignInAgain(listener);
    assertThat(last().step()).isEqualTo(3);
    assertThat(last().signInAgain()).isTrue();
    assertThat(last().againLine()).isEqualTo("\u26a0 Please sign in with Google again.");
    assertThat(last().backEnabled()).isFalse();

    model.back();
    assertThat(last().step()).isEqualTo(3);
    model.signIn();
    assertThat(last().nextEnabled()).isTrue();
    model.next();
    assertThat(events).containsExactly("signedInAgain");
    assertThat(library.calls()).doesNotContain("firstDownload");
  }

  /**
   * The focus moves the window makes for the states so far, in order, as WizardWindow applies them;
   * a move onto a control that is off is marked "(off)".
   */
  private List<String> focusMoves() {
    WizardKeyboard.FocusMover mover = new WizardKeyboard.FocusMover();
    List<String> moves = new ArrayList<>();
    for (WizardViewModel.State state : states) {
      mover
          .next(WizardKeyboard.of(state))
          .ifPresent(control -> moves.add(control + (isOn(control, state) ? "" : " (off)")));
    }
    return moves;
  }

  private static boolean isOn(WizardKeyboard.Control control, WizardViewModel.State state) {
    return switch (control) {
      case BROWSE -> state.browseEnabled();
      case BACK -> state.backEnabled();
      case NEXT -> state.nextEnabled();
      case FINISH -> state.finishEnabled();
      case SIGN_IN -> state.signInEnabled();
      case SIGN_IN_CANCEL -> state.cancelEnabled();
      case TRY_AGAIN -> state.tryAgainShown();
      case DELETE_SETUP_FILE -> state.deleteOffered();
      case NAME, PROGRESS -> true;
    };
  }

  @Test
  void stepOneFocusesBrowseOnlyOnceTheFirstLoadHasEnded() throws Exception {
    // R8-05: Browse is off while the saved data loads, so the focus is moved when it comes on.
    work.hold(TaskKind.LOAD);
    WizardViewModel model = model();
    model.open(listener, 1);
    assertThat(last().browseEnabled()).isFalse();
    assertThat(focusMoves()).isEmpty();

    assertThat(work.runHeld(TaskKind.LOAD)).isTrue();

    assertThat(last().browseEnabled()).isTrue();
    assertThat(focusMoves()).containsExactly("BROWSE");
  }

  @Test
  void stepOneFocusesBrowseAgainWhenASetupFileCheckEndsAndNextIsTheDefault() throws Exception {
    WizardViewModel model = model();
    model.open(listener, 1);
    work.hold(TaskKind.SETUP_CHECK);
    model.setupFileChosen(setupFile());
    assertThat(last().checking()).isTrue();
    assertThat(focusMoves()).containsExactly("BROWSE");

    assertThat(work.runHeld(TaskKind.SETUP_CHECK)).isTrue();

    assertThat(last().nextEnabled()).isTrue();
    assertThat(focusMoves()).containsExactly("BROWSE", "BROWSE");
    assertThat(WizardKeyboard.of(last()).defaultButton()).contains(WizardKeyboard.Control.NEXT);
  }

  @Test
  void aFailedDownloadWithTryAgainMakesTryAgainTheDefaultWithTheFocus() throws Exception {
    savedKeysAndName();
    secrets.saveRefreshToken("refresh-1");
    library.downloadFailures().failNext(Kind.TimedOut);
    WizardViewModel model = model();
    model.open(listener, 3);

    model.next();

    WizardKeyboard.Keyboard keyboard = WizardKeyboard.of(last());
    assertThat(keyboard.defaultButton()).contains(WizardKeyboard.Control.TRY_AGAIN);
    assertThat(focusMoves()).endsWith("TRY_AGAIN");
  }

  @Test
  void aFailedDownloadWithNoTryAgainMakesBackTheDefaultWithTheFocus() throws Exception {
    // R8-06: NeedsAppUpdate hides Try again; Back is the first button on, so Enter chooses it.
    savedKeysAndName();
    secrets.saveRefreshToken("refresh-1");
    library.downloadFailures().failNext(Kind.NeedsAppUpdate);
    WizardViewModel model = model();
    model.open(listener, 3);

    model.next();

    assertThat(last().tryAgainShown()).isFalse();
    assertThat(last().backEnabled()).isTrue();
    WizardKeyboard.Keyboard keyboard = WizardKeyboard.of(last());
    assertThat(keyboard.defaultButton()).contains(WizardKeyboard.Control.BACK);
    assertThat(keyboard.order()).containsExactly(WizardKeyboard.Control.BACK);
    assertThat(focusMoves()).endsWith("BACK");
  }

  /** Waits for a state the predicate accepts, from a view model running on real threads. */
  private WizardViewModel.State await(Predicate<WizardViewModel.State> wanted)
      throws InterruptedException {
    long end = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    while (System.nanoTime() < end) {
      WizardViewModel.State state = latest.get();
      if (state != null && wanted.test(state)) {
        return state;
      }
      Thread.sleep(5);
    }
    throw new AssertionError("no such state; last was " + latest.get());
  }
}
