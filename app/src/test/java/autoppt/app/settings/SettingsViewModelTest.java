package autoppt.app.settings;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.FailingPrivateFiles;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.setup.SetupService;
import autoppt.core.testing.ConfigFiles;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
            new UiText());
    model.open(
        new SettingsViewModel.Listener() {
          @Override
          public void changed(SettingsViewModel.State state) {}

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
        });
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
}
