package autoppt.app.settings;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.FailingPrivateFiles;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.hymns.ReloadAllHymns;
import autoppt.core.log.Redactor;
import autoppt.core.model.Hymn;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.setup.SetupService;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.time.MonotonicClock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Settings dialog's view model against the fakes, with background work on the calling thread
 * (functional-spec W9, R25; performance-design D3). Added 2026-12-25, u4-service-builder
 * code-generation, Step 15. Written after the code.
 */
class SettingsViewModelTest {

  /** A made-up setup file for the fakes; no real value. */
  private static final String SETUP =
      "schemaVersion: 1\n"
          + "googleClientId: client-id-1\n"
          + "googleClientSecret: client-secret-1\n"
          + "esvKey: esv-key-1\n"
          + "libraryToken: library-token-1\n"
          + "libraryRepository: owner/AutoPPTData\n";

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeBibleSource bible = new FakeBibleSource();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final RecordingAuth auth = new RecordingAuth(new FakeGoogleAuth());
  private final List<String> events = new ArrayList<>();
  private final List<String> covers = new ArrayList<>();
  private final List<String> supportTexts = new ArrayList<>();
  // Reload all hymns (Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 17).
  private final MainWindowStandIn mainWindow = new MainWindowStandIn();
  private final List<SettingsViewModel.State> states = new ArrayList<>();
  private boolean confirmReload = true;
  private SettingsViewModel.Listener view;
  private UserSettings settings;
  private FailingPrivateFiles disk;
  private SettingsViewModel model;

  @BeforeEach
  void setUp() throws Exception {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    disk = FailingPrivateFiles.at(location, PlatformPermissions.forThisSystem());
    PrivateFiles files = disk.files();
    files.createFolders();
    settings = new UserSettings(location, files);
    settings.saveName("Grace");
    ConnectionMonitor monitor =
        new ConnectionMonitor(new FakeConnectivityProbe(), work, duration -> {}, System::nanoTime);
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            covers.add("cover");
          }

          @Override
          public void restored() {}
        });
    SetupService setup =
        new SetupService(
            bible, library, new FileSecretStore(location, files, new Redactor()), new Redactor());
    model =
        new SettingsViewModel(
            work,
            settings,
            setup,
            auth,
            monitor,
            new ErrorModel("1.0.0", new Redactor()),
            new UiText(),
            new ReloadAllHymns(library, MonotonicClock.system()),
            library,
            new Configuration(library),
            mainWindow);
    view =
        new SettingsViewModel.Listener() {
          @Override
          public void changed(SettingsViewModel.State state) {
            states.add(state);
          }

          @Override
          public boolean confirmReload() {
            events.add("confirm reload");
            return confirmReload;
          }

          @Override
          public void showReloadFailed() {
            events.add("reload failed");
          }

          @Override
          public void applyTheme(Theme theme) {
            events.add("theme " + theme);
          }

          @Override
          public void showReplaceResult(String line) {
            events.add("result " + line);
          }

          @Override
          public void close() {
            events.add("close");
          }

          @Override
          public void openSignInAgain() {
            events.add("sign in again");
          }

          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {
            events.add("error " + problem.summary());
            supportTexts.add(supportText);
          }
        };
    model.open(view);
  }

  /** The main window as Reload all hymns sees it: whether it blocks, and what it was given. */
  private static final class MainWindowStandIn implements HymnReloads {
    private boolean blocked;
    private Runnable watcher = () -> {};
    private final List<List<String>> reloaded = new ArrayList<>();

    /** A check or a hymn action starts or ends. */
    void block(boolean on) {
      blocked = on;
      watcher.run();
    }

    @Override
    public boolean reloadBlocked() {
      return blocked;
    }

    @Override
    public void watchReloadBlocked(Runnable changed) {
      watcher = changed;
    }

    @Override
    public void stopWatchingReloadBlocked() {
      watcher = () -> {};
    }

    @Override
    public void hymnsReloaded(Optional<ConfigurationSnapshot> configuration, List<Hymn> hymns) {
      assertThat(configuration).isPresent();
      reloaded.add(hymns.stream().map(Hymn::hymnId).toList());
    }
  }

  private static final String RELOADED = "\u2714 Every hymn now matches the shared library.";

  private List<String> downloads() {
    return library.calls().stream().filter("firstDownload"::equals).toList();
  }

  private Path setupFile(String content) throws Exception {
    Path file = dir.resolve("autoppt-setup.yaml");
    Files.writeString(file, content, StandardCharsets.UTF_8);
    return file;
  }

  @Test
  void itOpensWithTheSavedValuesAndTheVersionLine() {
    SettingsViewModel.State state = model.state();

    assertThat(state.loaded()).isTrue();
    assertThat(state.deleteLastWeeks()).isTrue();
    assertThat(state.name()).isEqualTo("Grace");
    assertThat(state.theme()).isEqualTo(Theme.LIGHT);
    assertThat(state.versionLine()).isEqualTo("AutoPPT " + autoppt.app.AppInfo.VERSION);
  }

  @Test
  void theOptionIsSavedWhenItChanges() {
    model.setDeleteLastWeeks(false);
    assertThat(settings.deleteLastWeeks()).isFalse();

    model.setDeleteLastWeeks(true);
    assertThat(settings.deleteLastWeeks()).isTrue();
  }

  @Test
  void theThemeAppliesAtOnceAndIsSaved() {
    model.setTheme(Theme.DARK);

    assertThat(events).containsExactly("theme DARK");
    assertThat(settings.theme()).isEqualTo(Theme.DARK);
  }

  @Test
  void aChangeDuringASaveGivesExactlyOneMoreSaveWithTheLatestValues() {
    work.hold(TaskKind.SETTINGS_SAVE);

    model.setDeleteLastWeeks(false);
    model.setTheme(Theme.DARK);
    model.setDeleteLastWeeks(true);
    assertThat(work.heldCount(TaskKind.SETTINGS_SAVE)).isEqualTo(1);

    work.runHeld(TaskKind.SETTINGS_SAVE);
    assertThat(settings.deleteLastWeeks()).isFalse();
    assertThat(work.heldCount(TaskKind.SETTINGS_SAVE)).isEqualTo(1);
    work.runHeld(TaskKind.SETTINGS_SAVE);

    assertThat(work.heldCount(TaskKind.SETTINGS_SAVE)).isZero();
    assertThat(settings.deleteLastWeeks()).isTrue();
    assertThat(settings.theme()).isEqualTo(Theme.DARK);
  }

  @Test
  void aFailedSaveOpensTheErrorDialogAndTheOldValuesStayInTheFile() {
    disk.failWrites(true);

    model.setDeleteLastWeeks(false);

    assertThat(events).containsExactly("error \u26a0 Something went wrong.");
    assertThat(supportTexts)
        .singleElement()
        .asString()
        .contains("Error code: UNEXPECTED")
        .doesNotContain("disk full");
    assertThat(settings.deleteLastWeeks()).isTrue();
    assertThat(settings.name()).contains("Grace");

    disk.failWrites(false);
    model.setTheme(Theme.DARK);

    assertThat(events).containsExactly("error \u26a0 Something went wrong.", "theme DARK");
    assertThat(settings.deleteLastWeeks()).isFalse();
    assertThat(settings.theme()).isEqualTo(Theme.DARK);
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. */
  @Test
  void theNameIsSavedOnCloseAndAnEmptyNameKeepsTheSavedOne() {
    model.nameTyped("  Peter ");
    assertThat(settings.name()).contains("Grace");

    model.close();
    assertThat(settings.name()).contains("Peter");
    assertThat(events).containsExactly("close");

    model.nameTyped("   ");
    model.close();
    assertThat(settings.name()).contains("Peter");
    assertThat(events).containsExactly("close", "close");
  }

  @Test
  void replaceSetupFileShowsReplacedOrThePlainReasonAndALostConnectionShowsTheCover()
      throws Exception {
    model.replaceSetupFile(setupFile(SETUP));
    bible.keyCheck().failNext(Kind.KeyRejected);
    model.replaceSetupFile(setupFile(SETUP.replace("esv-key-1", "esv-key-2")));
    model.replaceSetupFile(setupFile("not: a setup file\n"));
    library.tokenCheckFailures().failNext(Kind.ConnectionLost);
    model.replaceSetupFile(setupFile(SETUP.replace("esv-key-1", "esv-key-3")));

    assertThat(events)
        .containsExactly(
            "result \u2714 Setup file replaced.",
            "result \u26a0 The scripture key doesn't work. Ask the developer for a new setup"
                + " file.",
            "result \u26a0 This isn't a setup file AutoPPT can read. Ask the developer for a new"
                + " setup file.");
    assertThat(covers).containsExactly("cover");
    assertThat(model.state().busy()).isFalse();
  }

  @Test
  void signOutRemovesTheSignInOffTheUiThreadThenClosesAndOpensTheSignInStep() {
    model.nameTyped("Peter");

    model.signOut();

    assertThat(auth.calls()).singleElement().asString().startsWith("signOut");
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
    assertThat(settings.name()).contains("Peter");
    assertThat(events).containsExactly("close", "sign in again");
    assertThat(work.started()).contains(TaskKind.SIGN_OUT);
  }

  // Reload all hymns (U5 functional-spec W8, R15, R16; added 2026-12-30, u5-hymns-and-sharing
  // code-generation, Step 17). Written after the code.

  @Test
  void aReloadThatWorksHandsOverTheNewHymnsAndSaysSoUntilSettingsOpensAgain() {
    library.withHymn(
        new Hymn(
            "a",
            "Amazing Grace",
            "en",
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            "sha"));
    assertThat(model.state().reloadEnabled()).isTrue();
    assertThat(model.state().reloadLine()).isEmpty();

    model.reloadAllHymns();

    assertThat(events).containsExactly("confirm reload");
    assertThat(downloads()).hasSize(1);
    assertThat(mainWindow.reloaded).containsExactly(List.of("a"));
    assertThat(states)
        .extracting(SettingsViewModel.State::reloadProgress)
        .containsSubsequence(0.0, 0.5, 1.0);
    assertThat(model.state().reloading()).isFalse();
    assertThat(model.state().reloadEnabled()).isTrue();
    assertThat(model.state().reloadLine()).isEqualTo(RELOADED);

    model.close();
    model.open(view);

    assertThat(model.state().reloadLine()).isEmpty();
  }

  @Test
  void aFailedReloadHandsOverNothingAndSaysSoAndALostConnectionShowsTheCover() {
    library.downloadFailures().failNext(Kind.ServerBusy);
    model.reloadAllHymns();
    assertThat(covers).isEmpty();
    library.downloadFailures().failNext(Kind.ConnectionLost);

    model.reloadAllHymns();

    assertThat(events)
        .containsExactly("confirm reload", "reload failed", "confirm reload", "reload failed");
    assertThat(covers).containsExactly("cover");
    assertThat(mainWindow.reloaded).isEmpty();
    assertThat(model.state().reloading()).isFalse();
    assertThat(model.state().reloadEnabled()).isTrue();
    assertThat(model.state().reloadLine()).isEmpty();
  }

  @Test
  void cancelDownloadsNothing() {
    confirmReload = false;

    model.reloadAllHymns();

    assertThat(events).containsExactly("confirm reload");
    assertThat(downloads()).isEmpty();
    assertThat(mainWindow.reloaded).isEmpty();
    assertThat(model.state().reloading()).isFalse();
  }

  @Test
  void theButtonIsOffWhileACheckOrAHymnActionRunsAndFollowsItsEnd() {
    mainWindow.block(true);

    assertThat(states.getLast().reloadEnabled()).isFalse();
    model.reloadAllHymns();
    assertThat(events).isEmpty();
    assertThat(downloads()).isEmpty();

    mainWindow.block(false);
    assertThat(states.getLast().reloadEnabled()).isTrue();
  }

  @Test
  void whileAReloadRunsItIsShownAsRunningAndCannotBeStartedAgain() {
    work.hold(TaskKind.HYMN_RELOAD);

    model.reloadAllHymns();
    model.reloadAllHymns();

    assertThat(events).containsExactly("confirm reload");
    assertThat(states.getLast().reloading()).isTrue();
    assertThat(states.getLast().reloadEnabled()).isFalse();
    assertThat(work.heldCount(TaskKind.HYMN_RELOAD)).isEqualTo(1);

    work.runHeld(TaskKind.HYMN_RELOAD);

    assertThat(states.getLast().reloading()).isFalse();
    assertThat(states.getLast().reloadLine()).isEqualTo(RELOADED);
  }
}
