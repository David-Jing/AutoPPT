package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import autoppt.app.RecordingAuth;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.editor.EditorPanel;
import autoppt.app.editor.EditorView;
import autoppt.app.editor.ScheduleRolesViewModel;
import autoppt.app.run.ProgressLines;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.settings.SettingsViewModel;
import autoppt.app.settings.UpdateChecks;
import autoppt.app.ui.Contrast;
import autoppt.app.ui.StatusDot;
import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.EditorKind;
import autoppt.core.dates.ServiceDate;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.FakeHymnStore;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.FakeServiceStore;
import autoppt.core.fakes.FakeSlidesCleaner;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.FailingPrivateFiles;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.hymns.ReloadAllHymns;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.hymns.ShareKind;
import autoppt.core.layout.HymnLayout;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.SimpleSlideLayout;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.model.Written;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.run.MakeSlidesRun;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.service.AddSlideMenu;
import autoppt.core.service.HymnRowState;
import autoppt.core.service.LocalHymnEdit;
import autoppt.core.service.RowSnapshot;
import autoppt.core.service.ServiceLoad;
import autoppt.core.service.ServiceSnapshot;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import autoppt.core.setup.SetupService;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.RetryOnce;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The main window's view model against the fakes, with background work run on the calling thread
 * and no window (functional-spec W1, W3 to W5, W8, R5, R7, R8, R13, R16; performance-design D3,
 * D4). Added 2026-12-25, u4-service-builder code-generation, Step 13. Written after the code.
 */
class MainWindowViewModelTest {

  /** Wednesday 23 September 2026 in Toronto; the coming Sunday is the 27th. */
  private static final Clock WEDNESDAY =
      Clock.fixed(Instant.parse("2026-09-23T14:00:00Z"), ZoneId.of("America/Toronto"));

  /** The bible-passage type's slide tag in ConfigFiles. */
  private static final String TAG = "autoppt:title-text 2";

  private static final URI COPY_LINK =
      URI.create("https://docs.google.com/presentation/d/copy1/edit");

  private static final String SAVE_FAILED_SUMMARY =
      "\u26a0 Your changes couldn't be saved on this computer.";

  @TempDir Path dir;

  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final FakeServiceStore store = new FakeServiceStore();
  private final FakeLibrarySync library = ConfigFiles.libraryWithConfig(new FakeLibrarySync());
  private final FakeBibleSource bible =
      new FakeBibleSource()
          .with(
              new Passage(
                  "John 8:12",
                  "John 8:12",
                  List.of(new VerseRange(43008012, 43008012)),
                  List.of(new Verse(8, 12, "I am the light"))));
  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final ConnectionMonitor monitor =
      new ConnectionMonitor(probe, work, duration -> {}, System::nanoTime);
  private final List<MainWindowViewModel.State> states = new ArrayList<>();
  private final List<String> errors = new ArrayList<>();
  private final List<String> covers = new ArrayList<>();
  private final FakeGoogleSlides slides = new FakeGoogleSlides(template());
  private final List<ProgressViewModel> progresses = new ArrayList<>();
  private final List<String> events = new ArrayList<>();
  private final List<String> copies = new ArrayList<>();
  private final List<String> places = new ArrayList<>();
  // The recovered-service lines, and whether the window had opened when each came (Added
  // 2026-12-26, u4-service-builder code-generation, review-02 answers).
  private final List<String> recoveredLines = new ArrayList<>();
  private final List<Boolean> openedWhenRecovered = new ArrayList<>();
  private final RecordingAuth auth = new RecordingAuth(new FakeGoogleAuth());
  // The hymn actions (Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 14).
  private final FakeHymnStore hymnStore =
      new FakeHymnStore().withHymn("amazing", "sha").withHymn("other", "sha-other");
  private final List<MainWindowViewModel.HymnProblem> problems = new ArrayList<>();
  private UserSettings settings;
  private FailingPrivateFiles disk;
  private ConfigurationSnapshot config;

  @BeforeEach
  void setUp() throws Exception {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    disk = FailingPrivateFiles.at(location, PlatformPermissions.forThisSystem());
    PrivateFiles files = disk.files();
    files.createFolders();
    settings = new UserSettings(location, files);
    settings.saveName("Grace");
    config = new Configuration(library).load();
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            covers.add("cover");
          }

          @Override
          public void restored() {}
        });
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

  private final RunFactory runs =
      snapshot ->
          new MakeSlidesRun(
              slides,
              slides,
              slides,
              bible,
              new RetryOnce(duration -> {}),
              snapshot,
              new PassageLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
              new HymnLayout(
                  TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts(), new Random(1)),
              new TextBlockLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
              new SimpleSlideLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
              new FakeSlidesCleaner(),
              MonotonicClock.system());

  private MainWindowViewModel model(FakeServiceStore serviceStore) {
    return new MainWindowViewModel(
        work,
        serviceStore,
        settings,
        library,
        new Configuration(library),
        bible,
        monitor,
        runs,
        auth,
        new ShareHymn(hymnStore, library, MonotonicClock.system()),
        new ErrorModel("1.0.0", new Redactor()),
        new UiText(),
        WEDNESDAY);
  }

  /** The window's listener: records the states, the errors, the dialogs and the links. */
  private class Recording implements MainWindowViewModel.Listener {
    @Override
    public void changed(MainWindowViewModel.State state) {
      states.add(state);
    }

    @Override
    public void showError(ErrorModel.Problem problem, String supportText) {
      errors.add(
          problem.summary()
              + " | "
              + supportText.lines().filter(l -> l.startsWith("Error code")).findFirst().orElse(""));
    }

    @Override
    public void openProgress(ProgressViewModel progress) {
      progresses.add(progress);
      progress.attach(
          new ProgressViewModel.Listener() {
            @Override
            public void changed(ProgressViewModel.State state) {}

            @Override
            public void openLink(URI link) {}

            @Override
            public void copy(String copied) {
              copies.add(copied);
            }

            @Override
            public void openLogFolder() {}

            @Override
            public void close() {
              events.add("progress closed");
            }
          });
    }

    @Override
    public void openLink(URI link) {
      events.add("open " + link);
    }

    @Override
    public void openSignInAgain() {
      events.add("sign in again");
    }

    @Override
    public void showServiceRecovered(String line) {
      recoveredLines.add(line);
      openedWhenRecovered.add(!states.isEmpty() && states.getLast().opened());
    }

    @Override
    public void place(Theme theme, Optional<WindowBounds> bounds) {
      places.add(theme + " " + bounds.map(Object::toString).orElse("centred"));
    }

    @Override
    public void showHymnProblem(MainWindowViewModel.HymnProblem problem) {
      problems.add(problem);
    }
  }

  private MainWindowViewModel opened(Optional<String> startNote) {
    MainWindowViewModel model = model(store);
    model.open(new Recording(), config, startNote);
    return model;
  }

  private MainWindowViewModel opened() {
    return opened(Optional.empty());
  }

  private MainWindowViewModel.State last() {
    return states.getLast();
  }

  private static ServiceSnapshot saved(LocalDate date, RowSnapshot... rows) {
    return new ServiceSnapshot(
        new ServiceDate(date, date.plusWeeks(1), "written"), List.of(rows), Map.of());
  }

  private static RowId firstRow(MainWindowViewModel model) {
    return model.state().rows().getFirst().id();
  }

  // Opening (W1, R5, R7).

  @Test
  void withNoSavedServiceTheDefaultSlideListOpensOnTheComingSundayAndIsSaved() {
    MainWindowViewModel model = opened(Optional.of("Couldn't check for hymn updates"));

    MainWindowViewModel.State state = model.state();
    assertThat(state.opened()).isTrue();
    // The new passage row warns, so Make slides is off (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 10-11).
    assertThat(state.makeSlidesEnabled()).isFalse();
    assertThat(state.makeSlidesTip()).isEqualTo(FIX_FIRST);
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
    assertThat(state.signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGNED_IN);
    assertThat(state.serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
    assertThat(state.pastDateLine()).isEmpty();
    assertThat(state.rows())
        .extracting(MainWindowViewModel.RowView::name)
        .containsExactly("Bible Passage");
    assertThat(state.selected()).contains(state.rows().getFirst().id());
    assertThat(state.bottomNote()).isEqualTo("Couldn't check for hymn updates");
    assertThat(store.saved()).hasSize(1);
    assertThat(work.started()).containsExactly(TaskKind.SERVICE_LOAD, TaskKind.SERVICE_SAVE);
  }

  @Test
  void aSavedServiceOpensAsItWasLeftWithThePastDateLineAndIsNotSavedAgain() {
    RowSnapshot row =
        RowSnapshot.empty(new RowId("r1"), "bible-passage", "Reading").withPassage("John 8:12");
    store.loading(ServiceLoad.loaded(saved(LocalDate.of(2026, 9, 20), row)));

    MainWindowViewModel model = opened();

    assertThat(model.state().serviceDate()).isEqualTo(LocalDate.of(2026, 9, 20));
    assertThat(model.state().rows())
        .containsExactly(
            // Named by its type, not its title (Changed 2026-12-25, u4-service-builder
            // code-generation, Step 20 feedback 3).
            new MainWindowViewModel.RowView(
                new RowId("r1"), "Bible Passage", "John 8:12", Optional.empty()));
    assertThat(model.state().pastDateLine())
        .isEqualTo(
            "This date has passed. Choose New service to start this week's service, or change the"
                + " date.");
    assertThat(store.saved()).isEmpty();

    model.setDate(LocalDate.of(2026, 9, 27));
    assertThat(model.state().pastDateLine()).isEmpty();
    assertThat(store.saved()).hasSize(1);
  }

  private static final String RECOVERED =
      "Your saved service couldn't be opened, so a new one was started.";

  /**
   * Changed 2026-12-26, u4-service-builder code-generation, review-02 answers: the line has its own
   * dialog, and the start-up note stays in the bottom bar. Written before the code.
   */
  @Test
  void anUnreadableServiceFileStartsANewServiceAndSaysSoOnceInItsOwnDialog() {
    store.loading(ServiceLoad.startedFresh());

    MainWindowViewModel model = opened(Optional.of("start note"));

    assertThat(model.state().rows()).hasSize(1);
    assertThat(model.state().bottomNote()).isEqualTo("start note");
    // Said after the window showed the new service.
    assertThat(recoveredLines).containsExactly(RECOVERED);
    assertThat(openedWhenRecovered).containsExactly(true);
    assertThat(errors).isEmpty();
    assertThat(store.saved()).hasSize(1);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, review-02 answers. */
  @Test
  void openingWithNoFileOrWithTheSavedServiceNeverSaysItWasRecovered() {
    opened();
    store.loading(ServiceLoad.loaded(goodService()));
    opened();

    assertThat(recoveredLines).isEmpty();
  }

  /** Added 2026-12-26, u4-service-builder code-generation, review-02 answers. */
  @Test
  void aSecondOpeningNeverSaysTheServiceWasRecoveredAgain() {
    store.loading(ServiceLoad.startedFresh());
    MainWindowViewModel model = opened();

    model.open(new Recording(), config, Optional.of("second note"));

    assertThat(recoveredLines).containsExactly(RECOVERED);
    assertThat(model.state().bottomNote()).isEqualTo("second note");
  }

  @Test
  void aSavedHymnRowFollowsTheSharedLibrary() {
    library.withHymn(
        new Hymn(
            "amazing",
            "Amazing Grace (shared)",
            "en",
            List.of(),
            List.of(new HymnBlock(List.of("Amazing grace"))),
            Optional.empty(),
            Optional.empty(),
            "sha"));
    RowSnapshot hymnRow =
        RowSnapshot.empty(new RowId("h"), "bible-passage", "")
            .withHymn("amazing", new autoppt.core.service.HymnCopy("Old copy", List.of()));
    store.loading(ServiceLoad.loaded(saved(LocalDate.of(2026, 9, 27), hymnRow)));

    MainWindowViewModel model = opened();

    assertThat(model.row(new RowId("h")).orElseThrow().hymnCopy().orElseThrow().title())
        .isEqualTo("Amazing Grace (shared)");
    assertThat(model.hymns()).hasSize(1);
  }

  // Editing and saving (W3, W5, D3, R13).

  @Test
  void aChangeDuringASaveGivesExactlyOneMoreSaveWithTheLatestService() {
    MainWindowViewModel model = opened();
    work.hold(TaskKind.SERVICE_SAVE);
    RowId row = firstRow(model);

    model.setTitle(row, "One");
    model.setTitle(row, "Two");
    model.setTitle(row, "Three");
    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isEqualTo(1);

    work.runHeld(TaskKind.SERVICE_SAVE);
    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isEqualTo(1);
    work.runHeld(TaskKind.SERVICE_SAVE);

    assertThat(work.heldCount(TaskKind.SERVICE_SAVE)).isZero();
    assertThat(store.saved())
        .extracting(saved -> saved.rows().getFirst().title())
        .containsExactly("", "One", "Three");
  }

  @Test
  void addingRemovingAndMovingRowsSelectsAndSaves() {
    MainWindowViewModel model = opened();
    RowId first = firstRow(model);

    model.add("bible-passage");
    RowId added = model.state().selected().orElseThrow();
    model.moveUp(added);
    assertThat(model.state().rows().getFirst().id()).isEqualTo(added);

    model.remove(added);
    assertThat(model.state().selected()).contains(first);
    assertThat(store.saved()).hasSize(4);
  }

  @Test
  void theFirstFailedSaveOpensTheErrorDialogOnceThenTheLineStaysUntilASaveWorks() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    store.savesFail(true);

    model.setTitle(row, "One");
    model.setTitle(row, "Two");

    assertThat(errors).containsExactly(SAVE_FAILED_SUMMARY + " | Error code: SERVICE_SAVE_FAILED");
    assertThat(model.state().bottomNote()).isEqualTo("\u26a0 Changes not saved");

    store.savesFail(false);
    model.setTitle(row, "Three");

    assertThat(model.state().bottomNote()).isEmpty();
    assertThat(store.saved().getLast().rows().getFirst().title()).isEqualTo("Three");
    assertThat(errors).hasSize(1);
  }

  // A row with a warning keeps Make slides off (Added 2026-12-25, u4-service-builder
  // code-generation, Step 20 feedback 10-11; written before the code).

  private static final String FIX_FIRST = "Fix the rows marked \u26a0 first.";

  @Test
  void aWarnedRowKeepsMakeSlidesOffWithItsReasonUntilEveryWarningIsFixed() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    assertThat(model.state().makeSlidesEnabled()).isFalse();
    assertThat(model.state().makeSlidesTip()).isEqualTo(FIX_FIRST);

    model.setPassage(row, "John 8:12");
    assertThat(model.state().makeSlidesEnabled()).isTrue();
    assertThat(model.state().makeSlidesTip()).isEmpty();
    // The view was told, not only the model.
    assertThat(last().makeSlidesEnabled()).isTrue();

    // A passage the check did not find warns the row.
    model.setPassage(row, "Jhon 3:16");
    model.passageFieldLeft(row);
    assertThat(last().makeSlidesEnabled()).isFalse();
    assertThat(last().makeSlidesTip()).isEqualTo(FIX_FIRST);

    // One warned row among good ones is enough.
    model.setPassage(row, "John 8:12");
    model.add("bible-passage");
    assertThat(model.state().makeSlidesEnabled()).isFalse();
    assertThat(model.state().makeSlidesTip()).isEqualTo(FIX_FIRST);

    model.remove(model.state().selected().orElseThrow());
    assertThat(model.state().makeSlidesEnabled()).isTrue();
    assertThat(model.state().makeSlidesTip()).isEmpty();
  }

  @Test
  void makeSlidesDoesNotStartWhileARowWarns() {
    MainWindowViewModel model = opened();

    model.makeSlides();

    assertThat(progresses).isEmpty();
    assertThat(work.started()).doesNotContain(TaskKind.RUN);
    assertThat(slides.calls()).isEmpty();
  }

  // Rows with nothing to make keep Make slides off (Added 2026-12-25, u4-service-builder
  // code-generation, Step 20 feedback 12; written before the code).

  private static final String NOTHING_TO_MAKE = "Add something to make first.";

  @Test
  void aServiceWithNothingToMakeKeepsMakeSlidesOffUntilAnItemHasText() throws Exception {
    library.withFile(
        new LibraryFile(Configuration.SLIDE_TYPES, "b-announcements", 1, ANNOUNCEMENT_TYPES));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    RowId passage = firstRow(model);
    model.add("announcements");
    RowId notices = model.state().selected().orElseThrow();
    // The passage row has a warning and something to make.
    assertThat(model.state().makeSlidesTip()).isEqualTo(FIX_FIRST);

    model.remove(passage);

    assertThat(model.state().makeSlidesEnabled()).isFalse();
    assertThat(model.state().makeSlidesTip()).isEqualTo(NOTHING_TO_MAKE);
    assertThat(last().makeSlidesTip()).isEqualTo(NOTHING_TO_MAKE);

    model.setItems(notices, List.of("", "  \n "));
    assertThat(model.state().makeSlidesTip()).isEqualTo(NOTHING_TO_MAKE);
    model.makeSlides();
    assertThat(progresses).isEmpty();
    assertThat(work.started()).doesNotContain(TaskKind.RUN);

    model.setItems(notices, List.of("", "Choir"));
    assertThat(model.state().makeSlidesEnabled()).isTrue();
    assertThat(model.state().makeSlidesTip()).isEmpty();
  }

  @Test
  void aWarningWinsOverNothingToMakeInMakeSlidesTooltip() throws Exception {
    // Without numberedItems the empty Announcements row is warned for a missing setting.
    library.withFile(
        new LibraryFile(
            Configuration.SLIDE_TYPES,
            "b-announcements",
            1,
            ANNOUNCEMENT_TYPES.replace("    numberedItems: false\n", "")));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    RowId passage = firstRow(model);
    model.add("announcements");

    model.remove(passage);

    assertThat(model.state().rows()).hasSize(1);
    assertThat(model.state().rows().getFirst().warning()).isPresent();
    assertThat(model.state().makeSlidesEnabled()).isFalse();
    assertThat(model.state().makeSlidesTip()).isEqualTo(FIX_FIRST);
  }

  @Test
  void withNoRowsMakeSlidesIsOffAndThePanelSaysHowToStart() {
    MainWindowViewModel model = opened();

    model.remove(firstRow(model));

    assertThat(model.state().makeSlidesEnabled()).isFalse();
    // Off for having no rows, not for a warning (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 10-11).
    assertThat(model.state().makeSlidesTip()).isEmpty();
    assertThat(model.state().selected()).isEmpty();
    assertThat(model.state().emptyService())
        .isEqualTo(
            "This service has no slides yet. Choose New service to start from the usual slides,"
                + " or add slides one at a time with + Add slide.");

    model.newService();
    assertThat(model.state().rows()).hasSize(1);
    assertThat(model.state().emptyService()).isEmpty();
    // The new passage row has no passage yet (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 10-11).
    assertThat(model.state().makeSlidesEnabled()).isFalse();
    model.setPassage(firstRow(model), "John 8:12");
    assertThat(model.state().makeSlidesEnabled()).isTrue();
  }

  @Test
  void aServiceThatFailsUnexpectedlyStartsANewOneSavedWithTheErrorDialog() {
    FakeServiceStore broken = new FakeServiceStore();
    broken.loadFails(true);
    MainWindowViewModel model = model(broken);
    List<String> support = new ArrayList<>();
    model.open(
        new Recording() {
          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {
            super.showError(problem, supportText);
            support.add(supportText);
          }
        },
        config,
        Optional.empty());

    assertThat(model.state().rows()).hasSize(1);
    assertThat(errors)
        .containsExactly("\u26a0 Something went wrong. | Error code: SERVICE_READ_FAILED");
    assertThat(support).singleElement().asString().doesNotContain("cannot read");
    assertThat(broken.saved()).hasSize(1);
  }

  /** Added 2026-12-25, u4-service-builder code-generation, review-01. */
  @Test
  void aHymnReadFailureLeavesTheSavedServiceUntouched() {
    store.loading(ServiceLoad.loaded(goodService()));
    library.cachedHymnsFail(true);

    assertTheServiceIsNeverWritten();
  }

  /** Added 2026-12-25, u4-service-builder code-generation, review-01. */
  @Test
  void aSettingsReadFailureLeavesTheSavedServiceUntouched() {
    store.loading(ServiceLoad.loaded(goodService()));
    settings =
        new UserSettings(AppDataLocation.at(dir.resolve("AutoPPT")), disk.files()) {
          @Override
          public Theme theme() {
            throw new IllegalStateException("cannot read the settings");
          }
        };

    assertTheServiceIsNeverWritten();
  }

  private static ServiceSnapshot goodService() {
    RowSnapshot row =
        RowSnapshot.empty(new RowId("r1"), "bible-passage", "Reading").withPassage("John 8:12");
    return saved(LocalDate.of(2026, 9, 27), row);
  }

  /**
   * The window opens with a new default service and the error dialog; then neither opening, an edit
   * nor closing writes the service, and the window still closes and saves its place. From the first
   * edit on the bottom bar says "Changes not saved", with no second dialog. Changed 2026-12-25,
   * u4-service-builder code-generation, review-01.
   */
  private void assertTheServiceIsNeverWritten() {
    String readFailed = "\u26a0 Something went wrong. | Error code: SERVICE_READ_FAILED";
    String notSaved = "\u26a0 Changes not saved";
    MainWindowViewModel model = opened();

    assertThat(model.state().rows())
        .extracting(MainWindowViewModel.RowView::name)
        .containsExactly("Bible Passage");
    assertThat(errors).containsExactly(readFailed);
    assertThat(store.saved()).isEmpty();
    assertThat(model.state().bottomNote()).isNotEqualTo(notSaved);

    model.setTitle(firstRow(model), "Typed this session");
    assertThat(model.state().bottomNote()).isEqualTo(notSaved);
    // The view was told, not only the model.
    assertThat(last().bottomNote()).isEqualTo(notSaved);
    assertThat(store.saved()).isEmpty();
    assertThat(errors).containsExactly(readFailed);

    model.add("bible-passage");
    assertThat(model.state().rows()).hasSize(2);
    assertThat(last().bottomNote()).isEqualTo(notSaved);
    assertThat(store.saved()).isEmpty();

    WindowBounds bounds = new WindowBounds(10, 20, 1000, 650);
    model.close(
        bounds,
        new MainWindowViewModel.Closing() {
          @Override
          public boolean quitAnyway() {
            return true;
          }

          @Override
          public void quit() {
            events.add("quit");
          }
        });

    assertThat(store.saved()).isEmpty();
    assertThat(work.started()).doesNotContain(TaskKind.SERVICE_SAVE);
    assertThat(events).containsExactly("quit");
    assertThat(settings.windowBounds()).contains(bounds);
    assertThat(errors).containsExactly(readFailed);
  }

  /** Added 2026-12-25, u4-service-builder code-generation, review-01. */
  @Test
  void checkingForUpdatesAfterAReadFailureIsNotTheOperatorsChange() {
    library.cachedHymnsFail(true);
    MainWindowViewModel model = opened();
    library.cachedHymnsFail(false);

    model.checkForUpdates();

    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
    assertThat(model.updateStatus().line()).isEqualTo("\u2714 Hymns are up to date.");
    assertThat(store.saved()).isEmpty();
    // Nor does it bring up "Changes not saved" (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 review fixes).
    assertThat(model.state().bottomNote()).isNotEqualTo("\u26a0 Changes not saved");
    assertThat(last().bottomNote()).isNotEqualTo("\u26a0 Changes not saved");
  }

  // Passage checks (W4, D4, R8).

  @Test
  void aPassageNotFoundWarnsTheRowAndAFoundOneDoesNot() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);

    model.setPassage(row, "Jhon 3:16");
    model.passageFieldLeft(row);
    assertThat(model.state().rows().getFirst().warning()).contains("We couldn't find 'Jhon 3:16'");

    model.setPassage(row, "John 8:12");
    model.passageFieldLeft(row);
    assertThat(model.state().rows().getFirst().warning()).isEmpty();
    assertThat(bible.queries()).containsExactly("Jhon 3:16", "John 8:12");
  }

  @Test
  void checksRunOneAtATimeWithTheLatestTextOfEachWaitingRowAndALateResultIsIgnored() {
    MainWindowViewModel model = opened();
    RowId first = firstRow(model);
    model.add("bible-passage");
    RowId second = model.state().selected().orElseThrow();
    work.hold(TaskKind.PASSAGE_CHECK);

    model.setPassage(first, "Jhon 1:1");
    model.passageFieldLeft(first);
    model.setPassage(second, "Mark 1:1");
    model.passageFieldLeft(second);
    model.setPassage(second, "Luke 1:1");
    model.passageFieldLeft(second);
    // The first row's text changes while its check runs: that result comes too late.
    model.setPassage(first, "John 8:12");

    work.runHeld(TaskKind.PASSAGE_CHECK);
    work.runHeld(TaskKind.PASSAGE_CHECK);

    assertThat(work.heldCount(TaskKind.PASSAGE_CHECK)).isZero();
    assertThat(bible.queries()).containsExactly("Jhon 1:1", "Luke 1:1");
    assertThat(model.state().rows().get(0).warning()).isEmpty();
    assertThat(model.state().rows().get(1).warning()).contains("We couldn't find 'Luke 1:1'");
  }

  @Test
  void aLostConnectionDuringACheckShowsTheCoverAndLeavesNoWarning() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    bible.failing("John 3:16", Kind.ConnectionLost);
    bible.failing("John 3:17", Kind.ServerBusy);

    model.setPassage(row, "John 3:16");
    model.passageFieldLeft(row);
    assertThat(covers).containsExactly("cover");
    assertThat(model.state().rows().getFirst().warning()).isEmpty();

    model.setPassage(row, "John 3:17");
    model.passageFieldLeft(row);
    assertThat(model.state().rows().getFirst().warning()).isEmpty();

    model.setPassage(row, "  ;  ");
    model.passageFieldLeft(row);
    assertThat(bible.queries()).containsExactly("John 3:16", "John 3:17");
  }

  // Check for updates (W8), shown in Settings (Changed 2026-12-25, u4-service-builder
  // code-generation, Step 20 feedback 4).

  private static final String START_NOTE = "Couldn't check for hymn updates";

  private static UpdateChecks.Status checking() {
    return new UpdateChecks.Status("Checking for updates\u2026", true);
  }

  private static UpdateChecks.Status ended(String line) {
    return new UpdateChecks.Status(line, false);
  }

  /**
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 5: a check that works takes away the
   * "Couldn't check for hymn updates" note.
   */
  @Test
  void checkForUpdatesSaysCheckingThenUpToDateInSettingsAndClearsTheCouldNotCheckNote() {
    MainWindowViewModel model = opened(Optional.of(START_NOTE));
    assertThat(model.updateStatus()).isEqualTo(ended(""));
    work.hold(TaskKind.CHECK_FOR_UPDATES);

    model.checkForUpdates();
    model.checkForUpdates();
    assertThat(model.updateStatus()).isEqualTo(checking());
    assertThat(work.heldCount(TaskKind.CHECK_FOR_UPDATES)).isEqualTo(1);
    assertThat(model.state().bottomNote()).isEqualTo(START_NOTE);

    work.runHeld(TaskKind.CHECK_FOR_UPDATES);
    assertThat(model.updateStatus()).isEqualTo(ended("\u2714 Hymns are up to date."));
    assertThat(model.state().bottomNote()).isEmpty();
    // The view was told, not only the model.
    assertThat(last().bottomNote()).isEmpty();
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void settingsShowsTheResultWhileItIsOpenAndStartsEmptyWhenOpenedAgain() {
    MainWindowViewModel model = opened();
    List<UpdateChecks.Status> first = new ArrayList<>();
    model.watchUpdates(first::add);

    model.checkForUpdates();
    assertThat(first.getLast()).isEqualTo(ended("\u2714 Hymns are up to date."));

    model.stopWatchingUpdates();
    List<UpdateChecks.Status> second = new ArrayList<>();
    model.watchUpdates(second::add);
    assertThat(second).containsExactly(ended(""));
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void aCheckThatEndsAfterSettingsClosedLeavesTheNextOpeningsLineEmpty() {
    MainWindowViewModel model = opened();
    work.hold(TaskKind.CHECK_FOR_UPDATES);
    model.watchUpdates(status -> {});
    model.checkForUpdates();
    model.stopWatchingUpdates();

    work.runHeld(TaskKind.CHECK_FOR_UPDATES);

    List<UpdateChecks.Status> reopened = new ArrayList<>();
    model.watchUpdates(reopened::add);
    assertThat(reopened).containsExactly(ended(""));
  }

  /**
   * Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. (Changed
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up: the reopened
   * line says the check is running; it was empty.)
   */
  @Test
  void aCheckStillRunningWhenSettingsReopensShowsItsResultIfItEndsWhileOpen() {
    MainWindowViewModel model = opened();
    work.hold(TaskKind.CHECK_FOR_UPDATES);
    model.watchUpdates(status -> {});
    model.checkForUpdates();
    model.stopWatchingUpdates();

    List<UpdateChecks.Status> reopened = new ArrayList<>();
    model.watchUpdates(reopened::add);
    // The line says the check is still running, and the button stays off (Changed 2026-12-26,
    // u4-service-builder code-generation, Step 20 feedback 15-20 follow-up).
    assertThat(reopened).containsExactly(checking());

    work.runHeld(TaskKind.CHECK_FOR_UPDATES);
    assertThat(reopened.getLast()).isEqualTo(ended("\u2714 Hymns are up to date."));
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  @Test
  void aFailedCheckKeepsTheCouldNotCheckNoteUntilOneWorks() {
    MainWindowViewModel model = opened(Optional.of(START_NOTE));
    library.refreshFailures().failNext(Kind.ServerBusy);

    model.checkForUpdates();
    assertThat(model.state().bottomNote()).isEqualTo(START_NOTE);

    model.checkForUpdates();
    assertThat(model.state().bottomNote()).isEmpty();
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  @Test
  void aWorkingCheckLeavesAnyOtherStartUpNote() {
    for (String other :
        List.of(
            "Ask the developer for a new setup file.",
            "A newer version of AutoPPT is needed for some of the shared library. Ask the"
                + " developer for the new version.")) {
      MainWindowViewModel model = opened(Optional.of(other));

      model.checkForUpdates();

      assertThat(model.updateStatus()).isEqualTo(ended("\u2714 Hymns are up to date."));
      assertThat(model.state().bottomNote()).isEqualTo(other);
    }
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5. */
  @Test
  void changesNotSavedStillShowsAfterAWorkingCheck() {
    MainWindowViewModel model = opened(Optional.of(START_NOTE));
    store.savesFail(true);
    model.setTitle(firstRow(model), "One");

    model.checkForUpdates();
    assertThat(model.state().bottomNote()).isEqualTo("\u26a0 Changes not saved");

    store.savesFail(false);
    model.setTitle(firstRow(model), "Two");
    assertThat(model.state().bottomNote()).isEmpty();
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. */
  @Test
  void eachFailureOfCheckForUpdatesHasItsLineAndALostConnectionShowsTheCover() {
    MainWindowViewModel model = opened(Optional.of("start note"));

    library.refreshFailures().failNext(Kind.KeyRejected);
    model.checkForUpdates();
    assertThat(model.updateStatus()).isEqualTo(ended("Ask the developer for a new setup file."));

    library.refreshFailures().failNext(Kind.ServerBusy);
    model.checkForUpdates();
    assertThat(model.updateStatus()).isEqualTo(ended("Couldn't check for hymn updates"));

    library.refreshFailures().failNext(Kind.NeedsAppUpdate);
    model.checkForUpdates();
    assertThat(model.updateStatus().line()).startsWith("A newer version of AutoPPT is needed");

    library.refreshFailures().failNext(Kind.ConnectionLost);
    model.checkForUpdates();
    assertThat(model.updateStatus()).isEqualTo(ended("The internet connection was lost"));
    assertThat(covers).containsExactly("cover");

    library.refreshResult(new RefreshResult(List.of(), List.of(), List.of("hymns/x.md")));
    model.checkForUpdates();
    assertThat(model.updateStatus().line()).startsWith("A newer version of AutoPPT is needed");
    assertThat(model.updateStatus().running()).isFalse();
    assertThat(model.state().bottomNote()).isEqualTo("start note");
  }

  /**
   * Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. Settings opened again
   * starts with an empty line, and a check that ended while it was closed leaves it empty (Changed
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20: it saw the last line).
   * Opened again while the check still runs, it says so (Changed 2026-12-26, u4-service-builder
   * code-generation, Step 20 feedback 15-20 follow-up).
   */
  @Test
  void settingsIsToldWhenTheUpdateLineChangesAndStartsEmptyWhenOpenedAgain() {
    MainWindowViewModel model = opened();
    work.hold(TaskKind.CHECK_FOR_UPDATES);
    List<UpdateChecks.Status> first = new ArrayList<>();
    model.watchUpdates(first::add);

    model.checkForUpdates();
    assertThat(first).containsExactly(ended(""), checking());

    // Settings closes while the check runs, and is opened again before it ends.
    model.stopWatchingUpdates();
    List<UpdateChecks.Status> second = new ArrayList<>();
    model.watchUpdates(second::add);
    // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up.
    assertThat(second).containsExactly(checking());

    // The check ends while Settings is closed.
    model.stopWatchingUpdates();
    work.runHeld(TaskKind.CHECK_FOR_UPDATES);
    assertThat(first).hasSize(2);
    assertThat(second).hasSize(1);

    List<UpdateChecks.Status> third = new ArrayList<>();
    model.watchUpdates(third::add);
    assertThat(third).containsExactly(ended(""));
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. */
  @Test
  void aFullDownloadShowsItsProgressAndTheConfigurationAndHymnsAreReadAgain() {
    MainWindowViewModel model = opened(Optional.of(START_NOTE));
    List<UpdateChecks.Status> told = new ArrayList<>();
    model.watchUpdates(told::add);
    library.refreshResult(RefreshResult.needsFullDownload());
    library.withHymn(
        new Hymn(
            "new",
            "New Hymn",
            "en",
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.empty(),
            "s"));

    model.checkForUpdates();

    assertThat(library.calls()).containsExactly("refresh", "firstDownload");
    assertThat(states).anySatisfy(state -> assertThat(state.downloading()).isTrue());
    assertThat(states).anySatisfy(state -> assertThat(state.downloadProgress()).isEqualTo(0.5));
    assertThat(model.state().downloading()).isFalse();
    assertThat(model.hymns()).extracting(Hymn::hymnId).containsExactly("new");
    assertThat(told).containsExactly(ended(""), checking(), ended("\u2714 Hymns are up to date."));
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
    assertThat(model.state().bottomNote()).isEmpty();
  }

  // Making slides (W6, R16, R20; added 2026-12-25, Step 14). The name suggestions (R27) are
  // removed (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 6-8).

  @Test
  void aFinishedRunShowsItsProgressAndOpensThePpt() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    // The progress dialog names the row by its type, not its title (Changed 2026-12-25,
    // u4-service-builder code-generation, Step 20 feedback 5).
    model.setTitle(row, "Monthly Scripture");
    model.setPassage(row, "John 8:12");

    model.makeSlides();

    ProgressViewModel.State progress = progresses.getFirst().state();
    assertThat(progress.running()).isFalse();
    assertThat(progress.rows())
        .extracting(
            ProgressViewModel.RowLine::word,
            ProgressViewModel.RowLine::name,
            ProgressViewModel.RowLine::summary)
        .containsExactly(tuple("Done", "Bible Passage", "John 8:12"));
    assertThat(progress.count()).isEqualTo("1 of 1 rows finished");
    assertThat(progress.openInBrowser()).isTrue();
    assertThat(events).containsExactly("open " + COPY_LINK);
    assertThat(model.state().makeSlidesEnabled()).isTrue();
  }

  @Test
  void aRunThatMadeNoSlidesOpensNothing() {
    MainWindowViewModel model = opened();
    // A passage the run finds wrong: the field was not left, so no check has warned the row
    // (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).
    model.setPassage(firstRow(model), "Jhon 3:16");

    model.makeSlides();

    ProgressViewModel.State progress = progresses.getFirst().state();
    assertThat(progress.firstLine())
        .isEqualTo(
            "\u26a0 No slides were made. Fix the rows marked Problem, then choose Make slides"
                + " again.");
    assertThat(progress.rows().getFirst().detail()).isEqualTo("We couldn't find 'Jhon 3:16'");
    assertThat(progress.openInBrowser()).isFalse();
    assertThat(events).isEmpty();
  }

  @Test
  void aLostConnectionStopShowsTheCoverAndTryAgainRunsTheServiceAsItIsNow() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    model.setPassage(row, "John 8:12");
    slides.accessFailures().failNext(Kind.TimedOut);

    model.makeSlides();
    ProgressViewModel first = progresses.getFirst();
    assertThat(first.state().firstLine())
        .isEqualTo(
            "\u26a0 The run stopped: Couldn't make the slides. Try again. If it keeps happening,"
                + " contact the developer.");
    assertThat(first.state().tryAgain()).isTrue();

    first.tryAgain();

    assertThat(events).containsExactly("progress closed", "open " + COPY_LINK);
    assertThat(progresses).hasSize(2);
    assertThat(work.started()).filteredOn(kind -> kind == TaskKind.RUN).hasSize(2);

    bible.failing("John 8:12", Kind.ConnectionLost);
    model.makeSlides();
    assertThat(progresses.getLast().state().firstLine())
        .isEqualTo("\u26a0 The run stopped: The internet connection was lost");
    assertThat(covers).containsExactly("cover");
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11. */
  @Test
  void anEmptyAnnouncementsRowIsDoneInTheProgressDialogAndTheOtherRowsAreMade() throws Exception {
    library.withFile(
        new LibraryFile(Configuration.SLIDE_TYPES, "b-announcements", 1, ANNOUNCEMENT_TYPES));
    // The settings check still covers the empty row, so its layout value is there.
    library.withFile(
        new LibraryFile(
            Configuration.LAYOUT, "d-announcements", 1, ConfigFiles.LAYOUT + "paragraphGap: 12\n"));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    model.setPassage(firstRow(model), "John 8:12");
    model.add("announcements");
    assertThat(model.state().rows().getLast().warning()).isEmpty();
    assertThat(model.state().makeSlidesEnabled()).isTrue();

    model.makeSlides();

    assertThat(progresses.getFirst().state().rows())
        .extracting(ProgressViewModel.RowLine::name, ProgressViewModel.RowLine::word)
        .containsExactly(tuple("Bible Passage", "Done"), tuple("Announcements", "Done"));
    assertThat(slides.writtenRows()).hasSize(1);
    assertThat(events).containsExactly("open " + COPY_LINK);
  }

  // What the slide list and the editors read (added 2026-12-25, Step 16; R6, R10, R11).

  @Test
  void addSlideListsTheNamedTypesAndThePassageHelpIsThePlainText() {
    MainWindowViewModel model = opened();

    assertThat(model.addSlideMenu().slides())
        .containsExactly(new AddSlideMenu.Choice("bible-passage", "Bible Passage"));
    assertThat(model.addSlideMenu().statics()).isEmpty();
    assertThat(model.passageHelp())
        .isEqualTo(
            "What works: Genesis 1:1-10, John 3:16, 18, Psalm 23; Romans 8:28. What doesn't:"
                + " Chinese book names, other translations. Separate passages with a semicolon.");
  }

  @Test
  void aPassageRowsEditorHasATitleItsWarningLineAndTheScheduleDate() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);

    EditorView editor = model.editor(row).orElseThrow();

    assertThat(editor.heading()).isEqualTo("Bible Passage");
    assertThat(editor.kind()).contains(EditorKind.PASSAGE);
    assertThat(editor.typeGone()).isFalse();
    assertThat(editor.titleField()).isTrue();
    assertThat(editor.titleMaxLength()).hasValue(40);
    assertThat(editor.openingPassage()).isFalse();
    assertThat(editor.warningLine()).isEqualTo("\u26a0 Choose a passage");
    assertThat(editor.scheduleDateLine())
        .isEqualTo("Date: Sunday 4 Oct 2026 (set from the service date)");
    assertThat(editor.templateId()).isPresent();

    model.setTitle(row, "Monthly Scripture");
    model.setPassage(row, "John 8:12");
    EditorView typed = model.editor(row).orElseThrow();
    // The heading is the type's name (Changed 2026-12-25, u4-service-builder code-generation,
    // Step 20 feedback 3).
    assertThat(typed.heading()).isEqualTo("Bible Passage");
    assertThat(typed.warningLine()).isEmpty();
    assertThat(model.editor(new RowId("not-there"))).isEmpty();
  }

  @Test
  void aRowWhoseTypeIsGoneHasTheGoneNoteAndNoEditor() {
    store.loading(
        ServiceLoad.loaded(
            saved(LocalDate.of(2026, 9, 27), RowSnapshot.empty(new RowId("g"), "gone", "Old"))));
    MainWindowViewModel model = opened();

    EditorView editor = model.editor(new RowId("g")).orElseThrow();

    assertThat(editor.typeGone()).isTrue();
    assertThat(editor.kind()).isEmpty();
    assertThat(editor.titleField()).isFalse();
    // The saved title is on the right in the list (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 3).
    assertThat(editor.heading()).isEqualTo("Slide no longer available");
    assertThat(model.state().rows())
        .extracting(MainWindowViewModel.RowView::name, MainWindowViewModel.RowView::summary)
        .containsExactly(tuple("Slide no longer available", "Old"));
    assertThat(editor.warningLine())
        .isEqualTo("\u26a0 This slide type is no longer available. Remove this row.");
  }

  /** A bible passage (the preset's row) and the sermon, in place of ConfigFiles' types. */
  private static final String SERMON_TYPES =
      ConfigFiles.TYPES
          + "  - key: sermon\n    name: \"Sermon\"\n    tag: \"autoppt:title-text 13\"\n"
          + "    passageTag: \"autoppt:title-text 4\"\n    layoutKind: sermon\n"
          + "    editor: sermon\n    titleMaxLength: 120\n    titleSmallScale: 0.8\n";

  @Test
  void theSermonsEditorHasItsTitleSpeakerAndPassageAndTheRowShowsItsTitle() throws Exception {
    // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-sermon", 1, SERMON_TYPES));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    model.add("sermon");
    RowId sermon = model.state().selected().orElseThrow();

    EditorView view = model.editor(sermon).orElseThrow();
    assertThat(view.heading()).isEqualTo("Sermon");
    assertThat(view.kind()).contains(EditorKind.SERMON);
    assertThat(view.titleField()).isTrue();
    // A sermon with no title or speaker warns (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 9).
    assertThat(view.warningLine()).isEqualTo("\u26a0 Type the sermon title and speaker.");

    EditorPanel panel = new EditorPanel(model, new UiText(), null, null, null, null);
    panel.show(Optional.of(view), "");
    field(panel.component(), "editor.title").setText("The Light");
    field(panel.component(), "header.speaker").setText("Pastor Lee");
    field(panel.component(), "editor.passage").setText("John 8:12");

    RowSnapshot typed = model.row(sermon).orElseThrow();
    assertThat(typed.title()).isEqualTo("The Light");
    assertThat(typed.speaker()).isEqualTo("Pastor Lee");
    assertThat(typed.passage()).isEqualTo("John 8:12");
    assertThat(model.state().rows().getLast())
        .isEqualTo(
            new MainWindowViewModel.RowView(sermon, "Sermon", "The Light", Optional.empty()));
  }

  /** A bible passage (the preset's row) and Chinese Monthly Scripture. */
  private static final String CHINESE_TYPES =
      ConfigFiles.TYPES
          + "  - key: chinese-monthly-scripture\n    name: \"Chinese Monthly Scripture\"\n"
          + "    tag: \"autoppt:title-text 2\"\n    layoutKind: title-only\n"
          + "    editor: title-only\n    titleMaxLength: 35\n    titleSmallScale: 0.85\n";

  @Test
  void theChineseRowHasNoSettingInTheProgressDialogOrTheSupportText() throws Exception {
    // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-chinese", 1, CHINESE_TYPES));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    model.setPassage(firstRow(model), "John 8:12");
    model.add("chinese-monthly-scripture");
    RowId chinese = model.state().selected().orElseThrow();
    // The Chinese row is written first, so the stop names it.
    model.moveTo(chinese, 0);
    assertThat(model.state().rows().getFirst().summary()).isEqualTo("\u270e");
    slides.writeFailures().failAlways(Kind.ServerBusy);

    model.makeSlides();

    ProgressViewModel progress = progresses.getFirst();
    assertThat(progress.state().rows().getFirst())
        .extracting(ProgressViewModel.RowLine::name, ProgressViewModel.RowLine::summary)
        .containsExactly("Chinese Monthly Scripture", "");
    progress.copySupportDetails();
    assertThat(copies).hasSize(1);
    assertThat(copies.getFirst().lines()).contains("Row: Chinese Monthly Scripture");
  }

  @Test
  void aScreenReaderHearsInTheProgressDialogTheFullSettingThatIsCutOnTheScreen() {
    // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9. Changed
    // 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25: the dialog cuts the
    // setting it draws, as the slide list does.
    MainWindowViewModel model = opened();
    String passage = "John 8:12; John 8:12; John 8:12";
    model.setPassage(firstRow(model), passage);
    assertThat(model.state().rows().getFirst().summary()).isEqualTo(passage);

    model.makeSlides();

    ProgressViewModel.RowLine line = progresses.getFirst().state().rows().getFirst();
    assertThat(line.summary()).isEqualTo(passage);
    assertThat(ProgressLines.spoken(line, new UiText())).contains(passage);
  }

  /**
   * A blank name has no key in the row, so the editor must not write "" back over the space just
   * typed; doing so while the field is telling of the change throws. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes; written before the code.
   */
  @Test
  void aSpaceTypedIntoAnEmptyRoleFieldStaysAndSavesNoName() throws Exception {
    String types =
        ConfigFiles.TYPES
            + "  - key: next-week-schedule\n    name: \"Next Week's Schedule\"\n"
            + "    tag: \"autoppt:schedule\"\n    layoutKind: schedule\n"
            + "    editor: schedule\n";
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-schedule", 1, types));
    config = new Configuration(library).load();
    FakeGoogleSlides template =
        new FakeGoogleSlides(
            new TemplateInfo(
                "t1", List.of(), List.of(new ScheduleRole("Presider", "{Presider}")), List.of()));
    EditorPanel[] shown = new EditorPanel[1];
    MainWindowViewModel model = model(store);
    // As the window does, the editor is updated on every change.
    model.open(
        new Recording() {
          @Override
          public void changed(MainWindowViewModel.State state) {
            if (shown[0] != null) {
              shown[0].show(state.selected().flatMap(model::editor), state.emptyService());
            }
          }
        },
        config,
        Optional.empty());
    model.add("next-week-schedule");
    RowId schedule = model.state().selected().orElseThrow();
    shown[0] =
        new EditorPanel(
            model,
            new UiText(),
            new ScheduleRolesViewModel(work, template, monitor, new UiText()),
            null,
            null,
            null);
    shown[0].show(model.editor(schedule), "");
    // The roles reach the view model in a later event (Step 20 review fixes).
    SwingUtilities.invokeAndWait(() -> {});
    JTextField presider = field(shown[0].component(), "schedule.role.{Presider}");

    presider.setText(" ");

    assertThat(presider.getText()).isEqualTo(" ");
    assertThat(model.row(schedule).orElseThrow().names()).isEmpty();
  }

  /** The text field with this component name inside the container. */
  private static JTextField field(Container container, String name) {
    return find(container, name).orElseThrow(() -> new AssertionError("no text field " + name));
  }

  private static Optional<JTextField> find(Container container, String name) {
    for (Component child : container.getComponents()) {
      if (child instanceof JTextField found && name.equals(found.getName())) {
        return Optional.of(found);
      }
      if (child instanceof Container inner) {
        Optional<JTextField> deeper = find(inner, name);
        if (deeper.isPresent()) {
          return deeper;
        }
      }
    }
    return Optional.empty();
  }

  @Test
  void aDraggedRowMovesToTheDropLineAndIsSavedOnce() {
    MainWindowViewModel model = opened();
    RowId first = firstRow(model);
    model.setTitle(first, "One");
    model.add("bible-passage");
    model.setTitle(model.state().selected().orElseThrow(), "Two");
    model.add("bible-passage");
    model.setTitle(model.state().selected().orElseThrow(), "Three");
    int saves = store.saved().size();

    // Dropped on the line after the last row. The rows are told apart by their titles (Changed
    // 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3).
    model.moveTo(first, 3);
    assertThat(titles(model)).containsExactly("Two", "Three", "One");
    assertThat(model.state().selected()).contains(first);
    assertThat(store.saved()).hasSize(saves + 1);

    // Dropped on the line above the first row.
    model.moveTo(first, 0);
    assertThat(titles(model)).containsExactly("One", "Two", "Three");

    // Dropped on its own place: nothing moves and nothing is saved.
    model.moveTo(first, 1);
    assertThat(store.saved()).hasSize(saves + 2);
  }

  // Undo and redo (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback;
  // written before the code).

  /** Each listed row's title, in list order. */
  private static List<String> titles(MainWindowViewModel model) {
    return model.state().rows().stream().map(view -> title(model, view.id())).toList();
  }

  private static String title(MainWindowViewModel model, RowId row) {
    return model.row(row).orElseThrow().title();
  }

  @Test
  void undoOfARemoveBringsTheRowBackAtItsPlaceAndSaves() {
    MainWindowViewModel model = opened();
    model.add("bible-passage");
    RowId second = model.state().selected().orElseThrow();
    model.setTitle(second, "Two");
    model.add("bible-passage");
    RowId third = model.state().selected().orElseThrow();
    model.setTitle(third, "Three");
    model.select(second);
    model.remove(second);
    assertThat(titles(model)).containsExactly("", "Three");
    int saves = store.saved().size();

    model.undo();

    assertThat(titles(model)).containsExactly("", "Two", "Three");
    assertThat(model.state().selected()).contains(third);
    assertThat(store.saved()).hasSize(saves + 1);
    assertThat(store.saved().getLast().rows())
        .extracting(RowSnapshot::title)
        .containsExactly("", "Two", "Three");

    model.redo();
    assertThat(titles(model)).containsExactly("", "Three");
    assertThat(store.saved()).hasSize(saves + 2);
  }

  @Test
  void undoTakesBackAddMovesTheDateAHymnAndNewServiceOneAtATime() {
    MainWindowViewModel model = opened();
    Hymn hymn =
        new Hymn(
            "h1", "Hymn One", "en", List.of(), List.of(), Optional.empty(), Optional.empty(), "s");
    List<ServiceSnapshot> before = new ArrayList<>();
    before.add(store.saved().getLast());
    model.add("bible-passage");
    RowId added = model.state().selected().orElseThrow();
    before.add(store.saved().getLast());
    model.moveUp(added);
    before.add(store.saved().getLast());
    model.moveDown(added);
    before.add(store.saved().getLast());
    model.moveTo(added, 0);
    before.add(store.saved().getLast());
    model.setDate(LocalDate.of(2026, 10, 4));
    before.add(store.saved().getLast());
    model.chooseHymn(added, hymn);
    before.add(store.saved().getLast());
    model.newService();

    for (int i = before.size() - 1; i >= 0; i--) {
      model.undo();
      assertThat(store.saved().getLast()).as("step " + i).isEqualTo(before.get(i));
    }
    assertThat(model.state().rows()).hasSize(1);
    assertThat(model.state().serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
  }

  @Test
  void typingInOneFieldIsOneStepAndTypingInAnotherRowIsAnother() {
    MainWindowViewModel model = opened();
    RowId first = firstRow(model);
    model.add("bible-passage");
    RowId second = model.state().selected().orElseThrow();
    model.setTitle(first, "a");
    model.setTitle(first, "ab");
    model.setTitle(first, "abc");
    model.setTitle(second, "x");
    model.setTitle(second, "xy");

    model.undo();
    assertThat(title(model, second)).isEmpty();
    assertThat(title(model, first)).isEqualTo("abc");

    model.undo();
    assertThat(title(model, first)).isEmpty();

    model.undo();
    assertThat(model.state().rows()).hasSize(1);
    // The added row is gone: the row now last is selected.
    assertThat(model.state().selected()).contains(first);
  }

  @Test
  void typingInOneItemIsOneStepAndAddingMovingOrRemovingAnItemIsItsOwn() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    model.setItems(row, List.of(""));
    model.setItems(row, List.of("x"));
    model.setItems(row, List.of("xy"));
    model.setItems(row, List.of("xy", ""));
    model.setItems(row, List.of("xy", "z"));
    model.setItems(row, List.of("z", "xy"));

    List<List<String>> undone = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      model.undo();
      undone.add(model.row(row).orElseThrow().items());
    }

    assertThat(undone)
        .containsExactly(
            List.of("xy", "z"), List.of("xy", ""), List.of("xy"), List.of(""), List.of());
  }

  // "Edit all…" (Added 2026-12-25 as "Paste several…", u4-service-builder code-generation, Step 20
  // feedback 10-11; Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback
  // 15-20).

  @Test
  void theEditedListReplacesTheRowsItemsAndOneUndoBringsThemBack() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    model.setItems(row, List.of("Choir", "Lunch"));
    int saves = store.saved().size();

    model.setAllItems(row, List.of("Tea", "Choir", "Prayer"));

    assertThat(model.row(row).orElseThrow().items()).containsExactly("Tea", "Choir", "Prayer");
    assertThat(store.saved()).hasSize(saves + 1);
    assertThat(store.saved().getLast().rows().getFirst().items())
        .containsExactly("Tea", "Choir", "Prayer");

    model.undo();
    assertThat(model.row(row).orElseThrow().items()).containsExactly("Choir", "Lunch");
  }

  @Test
  void theEditedListIsItsOwnUndoStepNotPartOfTheTypingBeforeIt() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    // An item first, then typing in it: a run with the item's key, which the edit must not join
    // (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
    model.setItems(row, List.of(""));
    model.setItems(row, List.of("Choir"));

    model.setAllItems(row, List.of("Choir", "Tea"));
    model.undo();

    assertThat(model.row(row).orElseThrow().items()).containsExactly("Choir");
  }

  /**
   * A bible passage (the preset's row) and Announcements. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 10-11.
   */
  private static final String ANNOUNCEMENT_TYPES =
      ConfigFiles.TYPES
          + "  - key: announcements\n    name: \"Announcements\"\n"
          + "    tag: \"autoppt:title-text 2\"\n    layoutKind: text-blocks\n"
          + "    editor: text-blocks\n    titleMaxLength: 50\n    titleSmallScale: 0.8\n"
          + "    numberedItems: false\n";

  @Test
  void theEditAllButtonFillsTheBoxWithTheItemsAndDoneReplacesThem() throws Exception {
    // Numbered, as Supplications is: the numbers are not in the items, so not in the box.
    library.withFile(
        new LibraryFile(
            Configuration.SLIDE_TYPES,
            "b-announcements",
            1,
            ANNOUNCEMENT_TYPES.replace("numberedItems: false", "numberedItems: true")));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    model.add("announcements");
    RowId row = model.state().selected().orElseThrow();
    model.setItems(row, List.of("Choir", "Lunch"));
    List<Optional<String>> answers =
        new ArrayList<>(
            List.of(Optional.empty(), Optional.of("Tea\n\n  \nChoir\n\nPrayer\nat 9\n")));
    List<String> filled = new ArrayList<>();
    EditorPanel panel =
        new EditorPanel(
            model,
            new UiText(),
            null,
            null,
            (parent, current) -> {
              filled.add(current);
              return answers.removeFirst();
            },
            null);
    panel.show(model.editor(row), "");
    JButton editAll = button(panel.component(), "text.pasteSeveral");
    assertThat(editAll.getText()).isEqualTo("Edit all\u2026");

    // Cancel changes nothing.
    editAll.doClick(0);
    assertThat(model.row(row).orElseThrow().items()).containsExactly("Choir", "Lunch");

    editAll.doClick(0);
    assertThat(model.row(row).orElseThrow().items())
        .containsExactly("Tea", "Choir", "Prayer\nat 9");
    assertThat(filled).containsExactly("Choir\n\nLunch", "Choir\n\nLunch");
    assertThat(answers).isEmpty();
  }

  /** Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void doneWithTheBoxAsItWasFilledSavesNothingAndMakesNoUndoStep() throws Exception {
    library.withFile(
        new LibraryFile(Configuration.SLIDE_TYPES, "b-announcements", 1, ANNOUNCEMENT_TYPES));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    model.add("announcements");
    RowId row = model.state().selected().orElseThrow();
    // An item with a blank line typed in its box stays one item when nothing is edited.
    model.setItems(row, List.of("Choir\n\nat 9"));
    EditorPanel panel =
        new EditorPanel(
            model, new UiText(), null, null, (parent, current) -> Optional.of(current), null);
    panel.show(model.editor(row), "");
    int saves = store.saved().size();
    int told = states.size();

    button(panel.component(), "text.pasteSeveral").doClick(0);

    assertThat(model.row(row).orElseThrow().items()).containsExactly("Choir\n\nat 9");
    assertThat(store.saved()).hasSize(saves);
    assertThat(states).hasSize(told);
    // No undo step of its own: undo takes back the typing before it.
    model.undo();
    assertThat(model.row(row).orElseThrow().items()).isEmpty();
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void doneWithABlankBoxRemovesEveryItemAsOneUndoStep() throws Exception {
    library.withFile(
        new LibraryFile(Configuration.SLIDE_TYPES, "b-announcements", 1, ANNOUNCEMENT_TYPES));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    model.add("announcements");
    RowId row = model.state().selected().orElseThrow();
    model.setItems(row, List.of("Choir", "Lunch"));
    EditorPanel panel =
        new EditorPanel(
            model, new UiText(), null, null, (parent, current) -> Optional.of("\n  \n\n"), null);
    panel.show(model.editor(row), "");

    button(panel.component(), "text.pasteSeveral").doClick(0);

    assertThat(model.row(row).orElseThrow().items()).isEmpty();
    model.undo();
    assertThat(model.row(row).orElseThrow().items()).containsExactly("Choir", "Lunch");
  }

  /**
   * The button with this component name inside the container. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 10-11.
   */
  private static JButton button(Container container, String name) {
    return findButton(container, name).orElseThrow(() -> new AssertionError("no button " + name));
  }

  private static Optional<JButton> findButton(Container container, String name) {
    for (Component child : container.getComponents()) {
      if (child instanceof JButton found && name.equals(found.getName())) {
        return Optional.of(found);
      }
      if (child instanceof Container inner) {
        Optional<JButton> deeper = findButton(inner, name);
        if (deeper.isPresent()) {
          return deeper;
        }
      }
    }
    return Optional.empty();
  }

  /**
   * Edit all with the same items changes, saves and tells nothing (Changed 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 15-20: was pasting no items). It makes no
   * undo step either (Changed 2026-12-26, u4-service-builder code-generation, review-03 answers).
   */
  @Test
  void settingTheSameItemsChangesAndSavesNothing() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    List<String> before = model.row(row).orElseThrow().items();
    model.setItems(row, List.of("Choir"));
    int saves = store.saved().size();
    int told = states.size();

    model.setAllItems(row, List.of("Choir"));

    assertThat(model.row(row).orElseThrow().items()).containsExactly("Choir");
    assertThat(store.saved()).hasSize(saves);
    assertThat(states).hasSize(told);
    // Undo takes back the change before it.
    model.undo();
    assertThat(model.row(row).orElseThrow().items()).isEqualTo(before);
  }

  @Test
  void aNewChangeAfterUndoClearsRedoAndUndoingTheRemovalOfTheOnlyRowSelectsIt() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    model.setTitle(row, "One");
    model.undo();
    model.redo();
    assertThat(title(model, row)).isEqualTo("One");

    model.undo();
    model.setPassage(row, "John 8:12");
    model.redo();
    assertThat(title(model, row)).isEmpty();
    assertThat(model.row(row).orElseThrow().passage()).isEqualTo("John 8:12");

    model.remove(row);
    assertThat(model.state().selected()).isEmpty();
    model.undo();
    assertThat(model.state().selected()).contains(row);
  }

  @Test
  void withNothingToUndoOrNothingChangedUndoDoesNothingAndSavesNothing() {
    // A hymn row whose shared hymn changes before Check for updates, so the check changes the
    // service (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
    library.withHymn(sharedHymn("Amazing Grace"));
    RowSnapshot hymnRow =
        RowSnapshot.empty(new RowId("h"), "bible-passage", "")
            .withHymn("amazing", new autoppt.core.service.HymnCopy("Amazing Grace", List.of()));
    store.loading(
        ServiceLoad.loaded(
            saved(LocalDate.of(2026, 9, 27), goodService().rows().getFirst(), hymnRow)));
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    // Opening, selecting, a passage check, Check for updates and a change that leaves the service
    // as it was record nothing.
    model.select(row);
    model.passageFieldLeft(row);
    library.withHymn(sharedHymn("Amazing Grace, new words"));
    model.checkForUpdates();
    assertThat(model.row(new RowId("h")).orElseThrow().hymnCopy().orElseThrow().title())
        .isEqualTo("Amazing Grace, new words");
    model.moveUp(row);
    model.setTitle(row, "Reading");
    assertThat(bible.queries()).containsExactly("John 8:12");
    int saves = store.saved().size();

    model.undo();
    model.redo();

    assertThat(store.saved()).hasSize(saves);
    assertThat(titles(model)).containsExactly("Reading", "");
  }

  /**
   * The shared library's hymn "amazing" under this title. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes.
   */
  private static Hymn sharedHymn(String title) {
    return new Hymn(
        "amazing",
        title,
        "en",
        List.of(),
        List.of(new HymnBlock(List.of("Amazing grace"))),
        Optional.empty(),
        Optional.empty(),
        "sha");
  }

  // Typing on two visits is two undo steps (Added 2026-12-25, u4-service-builder code-generation,
  // Step 20 review fixes; written before the code).

  @Test
  void typingAgainAfterSelectingAnotherRowIsANewUndoStep() {
    MainWindowViewModel model = opened();
    RowId first = firstRow(model);
    model.add("bible-passage");
    RowId second = model.state().selected().orElseThrow();
    model.select(first);
    model.setTitle(first, "a");

    model.select(second);
    model.select(first);
    model.setTitle(first, "ab");
    model.undo();

    assertThat(title(model, first)).isEqualTo("a");
  }

  @Test
  void typingAgainAfterAnotherFieldHadTheFocusIsANewUndoStep() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    PropertyChangeListener focus = MainWindow.fieldFocus(model);
    JTextField titleField = new JTextField();
    JTextField passageField = new JTextField();
    focus.propertyChange(focused(titleField));
    model.setTitle(row, "a");
    // A button takes the focus and gives it back: still the same visit.
    focus.propertyChange(focused(new JButton()));
    focus.propertyChange(focused(titleField));
    model.setTitle(row, "ab");

    focus.propertyChange(focused(passageField));
    focus.propertyChange(focused(titleField));
    model.setTitle(row, "abc");

    model.undo();
    assertThat(title(model, row)).isEqualTo("ab");
    model.undo();
    assertThat(title(model, row)).isEmpty();
  }

  /** The focus manager's report that the component now has the focus for good. */
  private static PropertyChangeEvent focused(Component component) {
    return new PropertyChangeEvent(
        KeyboardFocusManager.class, "permanentFocusOwner", null, component);
  }

  @Test
  void undoOfNewServiceBringsACheckedPassageWarningBack() {
    MainWindowViewModel model = opened();
    RowId row = firstRow(model);
    model.setPassage(row, "Jhon 3:16");
    model.passageFieldLeft(row);
    model.newService();

    model.undo();

    assertThat(model.state().rows().getFirst().id()).isEqualTo(row);
    assertThat(model.state().rows().getFirst().warning()).contains("We couldn't find 'Jhon 3:16'");
    // No new check was needed.
    assertThat(bible.queries()).containsExactly("Jhon 3:16");
  }

  @Test
  void aScheduleNameTypedAndDeletedLeavesNoUndoStep() throws Exception {
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-schedule", 1, SCHEDULE_TYPES));
    config = new Configuration(library).load();
    MainWindowViewModel model = opened();
    model.add("next-week-schedule");
    RowId schedule = model.state().selected().orElseThrow();
    model.setRoleName(schedule, "{Presider}", "Al");
    model.setRoleName(schedule, "{Presider}", "");

    model.undo();

    // The undo takes back the added row, not a change that shows nothing.
    assertThat(model.state().rows()).hasSize(1);
  }

  /** A bible passage (the preset's row) and Next Week's Schedule. */
  private static final String SCHEDULE_TYPES =
      ConfigFiles.TYPES
          + "  - key: next-week-schedule\n    name: \"Next Week's Schedule\"\n"
          + "    tag: \"autoppt:schedule\"\n    layoutKind: schedule\n"
          + "    editor: schedule\n";

  /**
   * The roles the schedule editor reads reach the service builder, so the every-name-empty warning
   * counts only the template's roles; with the roles read already, a new editor is not built twice.
   */
  @Test
  void theScheduleWarningCountsOnlyTheTemplatesRolesOnceTheEditorHasReadThem() throws Exception {
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-schedule", 1, SCHEDULE_TYPES));
    config = new Configuration(library).load();
    RowSnapshot gone =
        RowSnapshot.empty(new RowId("s"), "next-week-schedule", "")
            .withNames(Map.of("{Old}", "Al"));
    store.loading(ServiceLoad.loaded(saved(LocalDate.of(2026, 9, 27), gone, gone2())));
    FakeGoogleSlides template =
        new FakeGoogleSlides(
            new TemplateInfo(
                "t1", List.of(), List.of(new ScheduleRole("Presider", "{Presider}")), List.of()));
    MainWindowViewModel model = opened();
    assertThat(model.state().rows().getFirst().warning()).isEmpty();
    ScheduleRolesViewModel roles =
        new ScheduleRolesViewModel(work, template, monitor, new UiText());
    EditorPanel panel = new EditorPanel(model, new UiText(), roles, null, null, null);

    panel.show(model.editor(new RowId("s")), "");
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(model.state().rows())
        .extracting(MainWindowViewModel.RowView::warning)
        .containsExactly(
            Optional.of("Type at least one name."), Optional.of("Type at least one name."));
    assertThat(last().rows().getFirst().warning()).contains("Type at least one name.");

    // The second schedule row's editor, with the roles read already.
    panel.show(model.editor(new RowId("s2")), "");
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(components(panel.component(), "schedule.role.{Presider}")).hasSize(1);
    assertThat(template.calls()).filteredOn("read"::equals).hasSize(1);
  }

  /** A second schedule row with a name for a role that is gone. */
  private static RowSnapshot gone2() {
    return RowSnapshot.empty(new RowId("s2"), "next-week-schedule", "")
        .withNames(Map.of("{Old}", "Bea"));
  }

  /** Every component with this name inside the container. */
  private static List<Component> components(Container container, String name) {
    List<Component> found = new ArrayList<>();
    for (Component child : container.getComponents()) {
      if (name.equals(child.getName())) {
        found.add(child);
      }
      if (child instanceof Container inner) {
        found.addAll(components(inner, name));
      }
    }
    return found;
  }

  /**
   * A theme switch reaches only the parts in a window, so the panel gives its own parts the new
   * theme when it next shows them. Added 2026-12-25, u4-service-builder code-generation, Step 20
   * review fixes; written before the code.
   */
  @Test
  void anEditorKeptAcrossAThemeSwitchTakesTheNewThemeBeforeItShows() throws Exception {
    LookAndFeel before = UIManager.getLookAndFeel();
    try {
      Themes.apply(Theme.LIGHT);
      MainWindowViewModel model = opened();
      RowId row = firstRow(model);
      EditorPanel panel = new EditorPanel(model, new UiText(), null, null, null, null);
      panel.show(model.editor(row), "");
      JTextField title = field(panel.component(), "editor.title");

      Themes.apply(Theme.DARK);
      panel.show(model.editor(row), "");

      assertThat(field(panel.component(), "editor.title")).isSameAs(title);
      assertThat(title.getBackground().getRGB())
          .isEqualTo(UIManager.getColor("TextField.background").getRGB());

      // The empty-service text is kept too: it was made under the light theme.
      panel.show(Optional.empty(), "Nothing here yet.");
      JTextArea empty = (JTextArea) components(panel.component(), "main.emptyService").getFirst();
      assertThat(empty.getForeground().getRGB())
          .isEqualTo(UIManager.getColor("TextArea.foreground").getRGB());
    } finally {
      UIManager.put("Spinner.editorAlignment", null);
      UIManager.setLookAndFeel(before);
    }
  }

  @Test
  void undoIsRefusedWhileClosing() {
    MainWindowViewModel model = opened();
    model.add("bible-passage");
    model.close(
        new WindowBounds(10, 20, 1000, 650),
        new MainWindowViewModel.Closing() {
          @Override
          public boolean quitAnyway() {
            return true;
          }

          @Override
          public void quit() {
            events.add("quit");
          }
        });
    int saves = store.saved().size();

    model.undo();

    assertThat(model.state().rows()).hasSize(2);
    assertThat(store.saved()).hasSize(saves);
  }

  @Test
  void aSignInStopOffersSignInAgainWhichClosesTheDialogAndOpensTheSignInStep() {
    MainWindowViewModel model = opened();
    model.setPassage(firstRow(model), "John 8:12");
    slides.accessFailures().failNext(Kind.SignInExpired);

    model.makeSlides();
    ProgressViewModel progress = progresses.getFirst();
    assertThat(progress.state().firstLine())
        .isEqualTo("\u26a0 The run stopped: Please sign in with Google again.");
    assertThat(progress.state().signInAgain()).isTrue();

    work.hold(TaskKind.SIGN_OUT);
    progress.signInAgain();

    // The sign-out comes first, off the Swing thread; the step opens only when it is done (R23).
    assertThat(events).containsExactly("progress closed");
    assertThat(work.heldCount(TaskKind.SIGN_OUT)).isEqualTo(1);
    work.runHeld(TaskKind.SIGN_OUT);
    assertThat(auth.calls()).singleElement().asString().startsWith("signOut");
    assertThat(events).containsExactly("progress closed", "sign in again");
    assertThat(model.state().rows())
        .extracting(MainWindowViewModel.RowView::summary)
        .containsExactly("John 8:12");
  }

  // Opening (W1 steps 4 and 5; added 2026-12-25, Step 18).

  @Test
  void theSavedThemeAndWindowPlaceAreGivenToTheWindowWhenTheServiceIsRead() throws Exception {
    settings.saveTheme(Theme.DARK);
    settings.saveWindowBounds(new WindowBounds(40, 50, 1200, 800));

    opened();

    assertThat(places).containsExactly("DARK WindowBounds[x=40, y=50, width=1200, height=800]");
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. */
  @Test
  void withNothingSavedTheWindowIsLightAndCentred() {
    opened();

    assertThat(places).containsExactly("LIGHT centred");
  }

  // The sign-in status at the bottom right (added 2026-12-25, u4-service-builder code-generation,
  // Step 20 feedback 4; written before the code).

  @Test
  void aLostConnectionShowsOfflineUntilItReturns() {
    MainWindowViewModel model = opened();
    assertThat(model.state().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGNED_IN);

    monitor.reportLost();
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.OFFLINE);

    monitor.checkNow();
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGNED_IN);
  }

  @Test
  void aRunStoppedByAnExpiredSignInNeedsSigningInUntilItWorksAndOfflineWins() {
    MainWindowViewModel model = opened();
    model.setPassage(firstRow(model), "John 8:12");
    slides.accessFailures().failNext(Kind.SignInExpired);

    model.makeSlides();
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGN_IN_NEEDED);

    monitor.reportLost();
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.OFFLINE);
    monitor.checkNow();
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGN_IN_NEEDED);

    model.signedInAgain();
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGNED_IN);
    assertThat(model.state().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGNED_IN);
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. */
  @Test
  void aFinishedRunAfterASignInStopShowsSignedInAgain() {
    MainWindowViewModel model = opened();
    model.setPassage(firstRow(model), "John 8:12");
    slides.accessFailures().failNext(Kind.SignInExpired);
    model.makeSlides();
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGN_IN_NEEDED);

    model.makeSlides();

    assertThat(events).containsExactly("open " + COPY_LINK);
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGNED_IN);
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. */
  @Test
  void aRunStoppedForAnotherReasonLeavesSigningInNeeded() {
    MainWindowViewModel model = opened();
    model.setPassage(firstRow(model), "John 8:12");
    slides.accessFailures().failNext(Kind.SignInExpired).failNext(Kind.TimedOut);
    model.makeSlides();

    model.makeSlides();

    assertThat(slides.calls()).containsExactly("checkAccess", "checkAccess");
    assertThat(last().signInStatus()).isEqualTo(MainWindowViewModel.SignInStatus.SIGN_IN_NEEDED);
  }

  @Test
  void eachSignInStatusShowsItsDotLineAndAccessibleName() {
    UiText text = new UiText();
    JLabel label = new JLabel();

    MainWindow.showSignIn(label, MainWindowViewModel.SignInStatus.SIGNED_IN, text);
    assertSignInLabel(
        label, StatusDot.GREEN, "Signed in with Google", "Signed in Signed in with Google");

    MainWindow.showSignIn(label, MainWindowViewModel.SignInStatus.OFFLINE, text);
    assertSignInLabel(
        label, StatusDot.AMBER, "No internet connection", "Offline No internet connection");

    MainWindow.showSignIn(label, MainWindowViewModel.SignInStatus.SIGN_IN_NEEDED, text);
    assertSignInLabel(
        label, StatusDot.RED, "Sign in again needed", "Sign in needed Sign in again needed");
  }

  private static void assertSignInLabel(
      JLabel label, StatusDot dot, String line, String accessibleName) {
    assertThat(label.getIcon()).isEqualTo(dot.sized(label.getFont()));
    assertThat(label.getText()).isEqualTo(line);
    assertThat(label.getAccessibleContext().getAccessibleName()).isEqualTo(accessibleName);
  }

  // The notes under fields that may be left empty (Added 2026-12-26, u4-service-builder
  // code-generation, Step 20 feedback 13-14; written before the code).

  /** One type for each editor; the bible passage is ConfigFiles' own. */
  private static final String EVERY_EDITOR_TYPES =
      ConfigFiles.TYPES
          + editorType("call-to-worship", "reference-passage", "reference-passage")
          + editorType("sermon", "sermon", "sermon")
          + editorType("announcements", "text-blocks", "text-blocks")
          + editorType("catechism", "text-blocks", "catechism")
          + editorType("spiritual-wisdom", "quote", "quote")
          + editorType("worship-header", "header", "header")
          + editorType("next-week-schedule", "schedule", "schedule")
          + editorType("chinese-monthly-scripture", "title-only", "title-only")
          + editorType("hymn", "hymn", "hymn")
          + editorType("doxology", "static", "null");

  private static String editorType(String key, String layoutKind, String editor) {
    return "  - key: "
        + key
        + "\n    name: \""
        + key
        + "\"\n    tag: \"autoppt:title-text 2\"\n    layoutKind: "
        + layoutKind
        + "\n    editor: "
        + editor
        + "\n    titleMaxLength: 50\n    titleSmallScale: 0.8\n";
  }

  private static final String NO_TITLE = "Leave empty for no title on the slides.";

  private MainWindowViewModel openedWithEveryEditor() throws Exception {
    library.withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b-every", 1, EVERY_EDITOR_TYPES));
    config = new Configuration(library).load();
    return opened();
  }

  private EditorPanel everyEditorPanel(MainWindowViewModel model) {
    return new EditorPanel(
        model,
        new UiText(),
        new ScheduleRolesViewModel(work, slides, monitor, new UiText()),
        null,
        null,
        null);
  }

  /** Adds a row of the type, shows its editor and gives back the editor's notes, top down. */
  private static List<JTextArea> emptyNotes(
      MainWindowViewModel model, EditorPanel panel, String type) {
    model.add(type);
    panel.show(model.editor(model.state().selected().orElseThrow()), "");
    return emptyNotes(panel.component());
  }

  private static List<JTextArea> emptyNotes(Container container) {
    List<JTextArea> found = new ArrayList<>();
    for (Component child : container.getComponents()) {
      if (child instanceof JTextArea note
          && note.getName() != null
          && note.getName().endsWith(".emptyNote")) {
        found.add(note);
      } else if (child instanceof Container inner) {
        found.addAll(emptyNotes(inner));
      }
    }
    return found;
  }

  @Test
  void eachFieldThatMayBeLeftEmptyHasANoteSayingWhatThatDoes() throws Exception {
    MainWindowViewModel model = openedWithEveryEditor();
    EditorPanel panel = everyEditorPanel(model);

    assertThat(emptyNotes(model, panel, "bible-passage"))
        .extracting(JTextArea::getText)
        .containsExactly(NO_TITLE);
    assertThat(emptyNotes(model, panel, "sermon"))
        .extracting(JTextArea::getText)
        .containsExactly("Leave empty to make no passage slides.");
    assertThat(emptyNotes(model, panel, "announcements"))
        .extracting(JTextArea::getText)
        .containsExactly(NO_TITLE, "Leave empty to skip these slides.");
    assertThat(emptyNotes(model, panel, "catechism"))
        .extracting(JTextArea::getText)
        .containsExactly(NO_TITLE);
    assertThat(emptyNotes(model, panel, "spiritual-wisdom"))
        .extracting(JTextArea::getText)
        .containsExactly(NO_TITLE, "Leave empty for no source line.");
    assertThat(emptyNotes(model, panel, "worship-header"))
        .extracting(JTextArea::getText)
        .containsExactly(NO_TITLE);
    assertThat(emptyNotes(model, panel, "next-week-schedule"))
        .extracting(JTextArea::getText)
        .containsExactly("An empty role shows N/A on the slide.");
    assertThat(emptyNotes(model, panel, "chinese-monthly-scripture"))
        .extracting(JTextArea::getText)
        .containsExactly(NO_TITLE);
    // No Title field, and an empty passage or hymn is warned.
    assertThat(emptyNotes(model, panel, "call-to-worship")).isEmpty();
    assertThat(emptyNotes(model, panel, "hymn")).isEmpty();
    assertThat(emptyNotes(model, panel, "doxology")).isEmpty();
  }

  @Test
  void theSchedulesNoteNamesTheTextAnEmptyRoleShows() throws Exception {
    library.withFile(
        new LibraryFile(
            Configuration.LAYOUT, "d-tbd", 1, ConfigFiles.LAYOUT.replace("\"N/A\"", "\"TBD\"")));
    MainWindowViewModel model = openedWithEveryEditor();

    assertThat(emptyNotes(model, everyEditorPanel(model), "next-week-schedule"))
        .extracting(JTextArea::getText)
        .containsExactly("An empty role shows TBD on the slide.");
  }

  /** The slide list's setting grey, read on the editor's background, in both themes. */
  @Test
  void theNotesAreTheMutedGreyOfTheSlideListAndFollowAThemeSwitch() throws Exception {
    LookAndFeel before = UIManager.getLookAndFeel();
    try {
      MainWindowViewModel model = openedWithEveryEditor();
      Themes.apply(Theme.LIGHT);
      EditorPanel panel = everyEditorPanel(model);
      List<JTextArea> notes = emptyNotes(model, panel, "spiritual-wisdom");
      assertThat(notes).hasSize(2);
      RowId row = model.state().selected().orElseThrow();

      for (Theme theme : List.of(Theme.LIGHT, Theme.DARK, Theme.LIGHT)) {
        // The same editor is kept, so its notes take the new theme's grey.
        Themes.apply(theme);
        panel.show(model.editor(row), "");

        Color text = UIManager.getColor("Label.foreground");
        Color background = UIManager.getColor("Panel.background");
        Color grey =
            Contrast.muted(UIManager.getColor("Label.disabledForeground"), text, background, 4.5);
        assertThat(grey.getRGB()).as("%s grey", theme).isNotEqualTo(text.getRGB());
        assertThat(emptyNotes(panel.component()))
            .as("%s", theme)
            .containsExactlyElementsOf(notes)
            .extracting(note -> note.getForeground().getRGB())
            .containsOnly(grey.getRGB());
      }
    } finally {
      UIManager.put("Spinner.editorAlignment", null);
      UIManager.setLookAndFeel(before);
    }
  }

  // The hymn editor (U5 W1, W3, W4 steps 1 to 3, W6, W7; added 2026-12-30, u5-hymns-and-sharing
  // code-generation, Step 13). Written after the code.

  private static final String SHARED_LYRICS = "Amazing grace\nhow sweet the sound";

  private static Hymn hymn(String id, String title, String sha, String line) {
    return new Hymn(
        id,
        title,
        "en",
        List.of(),
        List.of(new HymnBlock(List.of(line.split("\n")))),
        Optional.empty(),
        Optional.empty(),
        sha);
  }

  private static final Hymn AMAZING = hymn("amazing", "Amazing Grace", "sha", SHARED_LYRICS);

  private static final Hymn OTHER = hymn("other", "Other Hymn", "sha-other", "Other line");

  /** The window with a new hymn row, the last row and the selected one, and no hymn in it. */
  private MainWindowViewModel openedWithHymnRow() throws Exception {
    library.withHymn(AMAZING).withHymn(OTHER);
    MainWindowViewModel model = openedWithEveryEditor();
    model.add("hymn");
    return model;
  }

  /** The same, with "Amazing Grace" chosen in the row. */
  private MainWindowViewModel openedWithAmazingGrace() throws Exception {
    MainWindowViewModel model = openedWithHymnRow();
    model.chooseHymn(selectedRow(model), AMAZING);
    return model;
  }

  private static RowId selectedRow(MainWindowViewModel model) {
    return model.state().selected().orElseThrow();
  }

  private static HymnRowState hymnState(MainWindowViewModel model, RowId row) {
    return model.editor(row).orElseThrow().hymnState().orElseThrow();
  }

  private Optional<LocalHymnEdit> savedEdit(RowId row) {
    return store.saved().getLast().rows().stream()
        .filter(saved -> saved.id().equals(row))
        .findFirst()
        .orElseThrow()
        .hymnEdit();
  }

  /** The shared library's copy on this computer comes to hold this version. */
  private void libraryGets(Hymn hymn) {
    library
        .onWritten(hymn)
        .recordWritten(new Written("hymns/" + hymn.hymnId() + ".md", new byte[0], hymn.sha()));
  }

  @Test
  void anEditOfTheLyricsMarksTheRowIsSavedWithTheServiceAndIsOneUndoStep() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    assertThat(hymnState(model, row).hasChanges()).isFalse();
    assertThat(hymnState(model, row).canDelete()).isTrue();

    model.editHymnLyrics(row, "Amazing grace!");
    model.editHymnLyrics(row, "Amazing grace!!");

    assertThat(hymnState(model, row).hasChanges()).isTrue();
    assertThat(hymnState(model, row).canSave()).isTrue();
    assertThat(hymnState(model, row).canDiscard()).isTrue();
    assertThat(savedEdit(row)).map(LocalHymnEdit::lyrics).contains("Amazing grace!!");

    model.undo();
    assertThat(hymnState(model, row).hasChanges()).isFalse();
    assertThat(savedEdit(row)).isEmpty();
  }

  @Test
  void typingTheSharedTextBackRemovesTheMark() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "Amazing grace");

    model.editHymnLyrics(row, SHARED_LYRICS);

    assertThat(hymnState(model, row).hasChanges()).isFalse();
    assertThat(hymnState(model, row).canDiscard()).isFalse();
    assertThat(savedEdit(row)).isEmpty();
  }

  @Test
  void choosingAnotherHymnOverChangesAsksFirstAndTheRowStaysAsItWas() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");
    RowSnapshot edited = model.row(row).orElseThrow();

    // The view asks "Choose another hymn?"; on Cancel it calls nothing more.
    assertThat(model.chooseHymn(row, OTHER)).contains("Amazing Grace");
    assertThat(model.askNewHymn(row)).contains("Amazing Grace");
    // The row's own hymn asks nothing.
    assertThat(model.chooseHymn(row, AMAZING)).isEmpty();

    assertThat(model.row(row)).contains(edited);
  }

  @Test
  void undoAfterAConfirmedPickBringsTheEditBack() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");

    model.chooseHymnConfirmed(row, OTHER);
    assertThat(model.row(row).orElseThrow().hymnId()).contains("other");
    assertThat(hymnState(model, row).hasChanges()).isFalse();
    model.undo();

    assertThat(model.row(row).orElseThrow().hymnId()).contains("amazing");
    assertThat(savedEdit(row)).map(LocalHymnEdit::lyrics).contains("My words");
  }

  @Test
  void addHymnPutsTheNewHymnInTheRowWithTheMarkAsOneUndoStep() throws Exception {
    MainWindowViewModel model = openedWithHymnRow();
    RowId row = selectedRow(model);
    assertThat(model.askNewHymn(row)).isEmpty();

    model.addNewHymn(row, "Love Incarnate", "Love came down");

    assertThat(hymnState(model, row).isNewHymn()).isTrue();
    assertThat(hymnState(model, row).canSave()).isTrue();
    assertThat(hymnState(model, row).canDelete()).isFalse();
    assertThat(model.state().rows().getLast().summary()).contains("Love Incarnate");
    assertThat(savedEdit(row)).flatMap(LocalHymnEdit::title).contains("Love Incarnate");
    assertThat(model.askNewHymn(row)).contains("Love Incarnate");

    model.undo();
    assertThat(savedEdit(row)).isEmpty();
  }

  @Test
  void discardOnANewHymnLeavesChooseAHymnAndNothingToUndo() throws Exception {
    MainWindowViewModel model = openedWithHymnRow();
    RowId row = selectedRow(model);
    model.addNewHymn(row, "Love Incarnate", "Love came down");

    model.discardHymnEdit(row);

    assertThat(model.state().rows().getLast().warning()).contains("Choose a hymn");
    assertThat(savedEdit(row)).isEmpty();
    RowSnapshot discarded = model.row(row).orElseThrow();
    int saves = store.saved().size();
    model.undo();
    assertThat(model.row(row)).contains(discarded);
    assertThat(store.saved()).hasSize(saves);
  }

  @Test
  void useMyTextOnTheNewerVersionRemovesTheBadgeAndTurnsDeleteOn() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");
    Hymn newer = hymn("amazing", "Amazing Grace", "sha2", "Their words");
    libraryGets(newer);
    model.checkForUpdates();
    assertThat(hymnState(model, row).newerVersion()).map(Hymn::sha).contains("sha2");
    assertThat(hymnState(model, row).canDelete()).isFalse();

    model.useMyTextOnNewer(row);

    assertThat(hymnState(model, row).newerVersion()).isEmpty();
    assertThat(hymnState(model, row).canDelete()).isTrue();
    assertThat(savedEdit(row)).flatMap(LocalHymnEdit::basedOnSha).contains("sha2");
    model.undo();
    assertThat(hymnState(model, row).newerVersion()).isPresent();
  }

  @Test
  void onlyAHymnRowHasAHymnStateAndARowWithNoHymnHasNoButtons() throws Exception {
    MainWindowViewModel model = openedWithHymnRow();

    assertThat(model.editor(firstRow(model)).orElseThrow().hymnState()).isEmpty();
    HymnRowState empty = hymnState(model, selectedRow(model));
    assertThat(empty.canSave()).isFalse();
    assertThat(empty.canDiscard()).isFalse();
    assertThat(empty.canDelete()).isFalse();
    assertThat(model.editor(selectedRow(model)).orElseThrow().lyricsEditable()).isFalse();
    assertThat(model.editor(selectedRow(model)).orElseThrow().actionLine()).isEmpty();
  }

  // Save, Add and Delete for everyone (U5 W2, W4 steps 4 to 6, W5, W7 step 6, R10, R11; added
  // 2026-12-30, u5-hymns-and-sharing code-generation, Step 14). Written after the code.

  private static final String SAVED = "\u2714 Saved for everyone.";

  /** A further hymn row, the last and selected one, with this hymn chosen. */
  private RowId addHymnRow(MainWindowViewModel model, Hymn hymn) {
    model.add("hymn");
    model.chooseHymn(selectedRow(model), hymn);
    return selectedRow(model);
  }

  private String actionLine(MainWindowViewModel model, RowId row) {
    return model.editor(row).orElseThrow().actionLine();
  }

  private List<String> lyricsCopy(MainWindowViewModel model, RowId row) {
    return model.row(row).orElseThrow().hymnCopy().orElseThrow().blocks().stream()
        .flatMap(block -> block.lines().stream())
        .toList();
  }

  @Test
  void aSaveThatWorksDropsTheMarkAndTheOtherRowsOfTheHymnFollowOrShowTheBadge() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId saving = selectedRow(model);
    RowId following = addHymnRow(model, AMAZING);
    RowId editedToo = addHymnRow(model, AMAZING);
    model.editHymnLyrics(editedToo, "Another text");
    model.select(saving);
    model.editHymnLyrics(saving, "My words");
    // What the saved file reads as; the fake store's first version is "sha1".
    library.onWritten(hymn("amazing", "Amazing Grace", "sha1", "My words"));

    model.shareHymn(saving, ShareKind.SAVE);

    assertThat(hymnStore.calls())
        .containsExactly(new FakeHymnStore.Call("save", "amazing", Optional.of("sha"), "Grace"));
    assertThat(actionLine(model, saving)).isEqualTo(SAVED);
    assertThat(hymnState(model, saving).hasChanges()).isFalse();
    assertThat(savedEdit(saving)).isEmpty();
    assertThat(lyricsCopy(model, saving)).containsExactly("My words");
    assertThat(lyricsCopy(model, following)).containsExactly("My words");
    assertThat(hymnState(model, editedToo).newerVersion()).map(Hymn::sha).contains("sha1");
    assertThat(problems).isEmpty();

    // A success clears the undo history (R14).
    RowSnapshot after = model.row(saving).orElseThrow();
    model.undo();
    assertThat(model.row(saving)).contains(after);
  }

  @Test
  void aSaveSomeoneElseBeatKeepsTheEditAndSaysSo() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");
    hymnStore.withHymn("amazing", "saved by someone else");

    model.shareHymn(row, ShareKind.SAVE);

    assertThat(problems)
        .containsExactly(
            new MainWindowViewModel.HymnProblem(
                row,
                ShareKind.SAVE,
                "Hymn not saved",
                "\u26a0 Someone else saved this hymn first. Choose Check for updates to see their"
                    + " version, then choose Use my text on the newer version, or Discard my"
                    + " changes.",
                true));
    assertThat(actionLine(model, row)).isEmpty();
    assertThat(savedEdit(row)).map(LocalHymnEdit::lyrics).contains("My words");
    assertThat(hymnState(model, row).canSave()).isTrue();
    // Nothing was saved, so the typing can still be undone.
    model.undo();
    assertThat(hymnState(model, row).hasChanges()).isFalse();
  }

  @Test
  void anAddThatWorksGivesTheRowItsHymnAndShowsTheSavedLine() throws Exception {
    MainWindowViewModel model = openedWithHymnRow();
    RowId row = selectedRow(model);
    model.addNewHymn(row, "Love Incarnate", "Love came down");

    model.shareHymn(row, ShareKind.ADD);

    assertThat(model.row(row).orElseThrow().hymnId()).contains("love-incarnate");
    assertThat(savedEdit(row)).isEmpty();
    assertThat(hymnState(model, row).isNewHymn()).isFalse();
    assertThat(actionLine(model, row)).isEqualTo(SAVED);
    assertThat(model.hymns()).extracting(Hymn::hymnId).contains("love-incarnate");
  }

  @Test
  void anAddRefusedForATakenIdIsSavedAfterCheckForUpdatesUnderTheNextId() throws Exception {
    hymnStore.withHymn("love-incarnate", "theirs");
    MainWindowViewModel model = openedWithHymnRow();
    RowId row = selectedRow(model);
    model.addNewHymn(row, "Love Incarnate", "Love came down");

    model.shareHymn(row, ShareKind.ADD);

    assertThat(problems.getLast().title()).isEqualTo("Hymn not saved");
    assertThat(problems.getLast().message())
        .isEqualTo(
            "\u26a0 Someone else added a hymn with this title first. Choose Check for updates,"
                + " then Save for everyone again to add yours as a separate hymn.");
    assertThat(problems.getLast().checkForUpdates()).isTrue();
    assertThat(hymnState(model, row).isNewHymn()).isTrue();

    libraryGets(hymn("love-incarnate", "Love Incarnate", "theirs", "Their words"));
    model.checkForUpdatesFromProblem();
    assertThat(actionLine(model, row)).isEmpty();
    model.shareHymn(row, ShareKind.ADD);

    assertThat(model.row(row).orElseThrow().hymnId()).contains("love-incarnate-2");
    assertThat(actionLine(model, row)).isEqualTo(SAVED);
  }

  @Test
  void aDeleteThatWorksLeavesEveryRowItsLyricsWithTheGoneNote() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId deleting = selectedRow(model);
    RowId other = addHymnRow(model, AMAZING);
    model.editHymnLyrics(other, "My words");
    model.select(deleting);

    model.shareHymn(deleting, ShareKind.DELETE);

    assertThat(hymnStore.calls())
        .containsExactly(new FakeHymnStore.Call("delete", "amazing", Optional.of("sha"), "Grace"));
    assertThat(actionLine(model, deleting)).isEqualTo("\u2714 Deleted for everyone.");
    assertThat(model.editor(deleting).orElseThrow().hymnGone()).isTrue();
    assertThat(model.editor(other).orElseThrow().hymnGone()).isTrue();
    assertThat(lyricsCopy(model, deleting)).containsExactly("Amazing grace", "how sweet the sound");
    assertThat(savedEdit(other)).map(LocalHymnEdit::lyrics).contains("My words");
    assertThat(model.hymns()).extracting(Hymn::hymnId).containsExactly("other");
  }

  @Test
  void aRefusedOrFailedActionSaysWhyInItsOwnWords() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);

    hymnStore.withHymn("amazing", "changed by someone else");
    model.shareHymn(row, ShareKind.DELETE);
    hymnStore.failures().failNext(Kind.ServerBusy);
    model.shareHymn(row, ShareKind.DELETE);
    model.editHymnLyrics(row, "My words");
    hymnStore.failures().failNext(Kind.ServerBusy);
    model.shareHymn(row, ShareKind.SAVE);
    hymnStore.failures().failNext(Kind.KeyRejected);
    model.shareHymn(row, ShareKind.SAVE);
    assertThat(covers).isEmpty();
    hymnStore.failures().failNext(Kind.ConnectionLost);
    model.shareHymn(row, ShareKind.SAVE);

    assertThat(problems)
        .extracting(
            MainWindowViewModel.HymnProblem::title,
            MainWindowViewModel.HymnProblem::message,
            MainWindowViewModel.HymnProblem::checkForUpdates)
        .containsExactly(
            tuple(
                "Hymn not deleted",
                "\u26a0 Someone else changed this hymn first. Choose Check for updates to see their"
                    + " version, then delete it again if you still want to.",
                true),
            tuple(
                "Hymn not deleted", "\u26a0 Couldn't delete the hymn. Nothing was changed.", false),
            tuple(
                "Hymn not saved",
                "\u26a0 Couldn't save the hymn for everyone. Your text is kept.",
                false),
            tuple("Hymn not saved", "\u26a0 Ask the developer for a new setup file.", false),
            tuple("Hymn not saved", "\u26a0 The internet connection was lost", false));
    assertThat(covers).containsExactly("cover");
    assertThat(savedEdit(row)).map(LocalHymnEdit::lyrics).contains("My words");
  }

  @Test
  void whileASaveRunsItsRowIsOffAndOtherRowsCannotSaveOrDelete() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId saving = selectedRow(model);
    model.editHymnLyrics(saving, "My words");
    RowId other = addHymnRow(model, OTHER);
    model.editHymnLyrics(other, "Other words");
    model.select(saving);
    work.hold(TaskKind.HYMN_SHARE);

    model.shareHymn(saving, ShareKind.SAVE);
    model.shareHymn(other, ShareKind.SAVE);

    assertThat(work.heldCount(TaskKind.HYMN_SHARE)).isEqualTo(1);
    EditorView busy = model.editor(saving).orElseThrow();
    assertThat(busy.lyricsEditable()).isFalse();
    assertThat(busy.hymnState().orElseThrow().canSave()).isFalse();
    assertThat(busy.hymnState().orElseThrow().canDiscard()).isFalse();
    assertThat(busy.hymnState().orElseThrow().canDelete()).isFalse();
    assertThat(busy.actionLine()).isEqualTo("Saving for everyone\u2026");
    EditorView free = model.editor(other).orElseThrow();
    assertThat(free.lyricsEditable()).isTrue();
    assertThat(free.hymnState().orElseThrow().canSave()).isFalse();
    assertThat(free.hymnState().orElseThrow().canDiscard()).isTrue();
    assertThat(free.hymnState().orElseThrow().canDelete()).isFalse();
    assertThat(free.actionLine()).isEmpty();

    // The line of the running save stays when another row is selected meanwhile.
    model.select(other);
    model.select(saving);
    assertThat(actionLine(model, saving)).isEqualTo("Saving for everyone\u2026");
    work.runHeld(TaskKind.HYMN_SHARE);

    assertThat(model.editor(saving).orElseThrow().lyricsEditable()).isTrue();
    assertThat(hymnState(model, other).canSave()).isTrue();
    assertThat(actionLine(model, saving)).isEqualTo(SAVED);
  }

  @Test
  void theSavedLineGoesWhenTheOperatorTypesSelectsAnotherRowOrChoosesAnotherHymn()
      throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");
    library.onWritten(hymn("amazing", "Amazing Grace", "sha1", "My words"));
    model.shareHymn(row, ShareKind.SAVE);

    model.editHymnLyrics(row, "More words");
    assertThat(actionLine(model, row)).isEmpty();

    library.onWritten(hymn("amazing", "Amazing Grace", "sha2", "More words"));
    model.shareHymn(row, ShareKind.SAVE);
    assertThat(actionLine(model, row)).isEqualTo(SAVED);
    model.select(firstRow(model));
    model.select(row);
    assertThat(actionLine(model, row)).isEmpty();

    model.editHymnLyrics(row, "Last words");
    library.onWritten(hymn("amazing", "Amazing Grace", "sha3", "Last words"));
    model.shareHymn(row, ShareKind.SAVE);
    assertThat(actionLine(model, row)).isEqualTo(SAVED);
    model.chooseHymn(row, OTHER);
    assertThat(actionLine(model, row)).isEmpty();
  }

  @Test
  void aResultForARowRemovedMeanwhileTouchesNoRow() throws Exception {
    MainWindowViewModel model = openedWithHymnRow();
    RowId row = selectedRow(model);
    model.addNewHymn(row, "Love Incarnate", "Love came down");
    work.hold(TaskKind.HYMN_SHARE);
    model.shareHymn(row, ShareKind.ADD);
    model.remove(row);
    List<RowSnapshot> rows = store.saved().getLast().rows();

    work.runHeld(TaskKind.HYMN_SHARE);

    assertThat(store.saved().getLast().rows()).isEqualTo(rows);
    assertThat(model.row(row)).isEmpty();
    assertThat(problems).isEmpty();
    assertThat(model.editor(selectedRow(model)).orElseThrow().actionLine()).isEmpty();
    // The hymn itself was added.
    assertThat(model.hymns()).extracting(Hymn::hymnId).contains("love-incarnate");
  }

  @Test
  void checkForUpdatesFromTheProblemDialogShowsTheCheckOnTheLineAndWhyItFailed() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");
    hymnStore.withHymn("amazing", "sha2");
    model.shareHymn(row, ShareKind.SAVE);
    work.hold(TaskKind.CHECK_FOR_UPDATES);
    library.refreshFailures().failNext(Kind.ServerBusy);

    model.checkForUpdatesFromProblem();
    assertThat(actionLine(model, row)).isEqualTo("Checking for updates\u2026");
    work.runHeld(TaskKind.CHECK_FOR_UPDATES);
    assertThat(actionLine(model, row)).isEqualTo("Couldn't check for hymn updates");

    libraryGets(hymn("amazing", "Amazing Grace", "sha2", "Their words"));
    model.checkForUpdatesFromProblem();
    work.runHeld(TaskKind.CHECK_FOR_UPDATES);
    assertThat(actionLine(model, row)).isEmpty();
    assertThat(hymnState(model, row).newerVersion()).map(Hymn::sha).contains("sha2");
  }

  // Reload all hymns, from Settings (U5 W8, R15, R16; added 2026-12-30, u5-hymns-and-sharing
  // code-generation, Step 17). Written after the code.

  /** Settings open over the window, answering "Reset all local hymn edits" to the question. */
  private SettingsViewModel settingsOver(MainWindowViewModel main) {
    SettingsViewModel screen =
        new SettingsViewModel(
            work,
            settings,
            new SetupService(
                bible,
                library,
                new FileSecretStore(
                    AppDataLocation.at(dir.resolve("AutoPPT")), disk.files(), new Redactor()),
                new Redactor()),
            auth,
            monitor,
            new ErrorModel("1.0.0", new Redactor()),
            new UiText(),
            new ReloadAllHymns(library, MonotonicClock.system()),
            library,
            new Configuration(library),
            main);
    screen.open(
        new SettingsViewModel.Listener() {
          @Override
          public void changed(SettingsViewModel.State state) {}

          @Override
          public void applyTheme(Theme theme) {}

          @Override
          public void showReplaceResult(String line) {}

          @Override
          public void close() {}

          @Override
          public void openSignInAgain() {}

          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {}

          @Override
          public boolean confirmReload() {
            return true;
          }

          @Override
          public void showReloadFailed() {
            events.add("reload failed");
          }
        });
    return screen;
  }

  @Test
  void aReloadThatWorksClearsEveryEditAndNothingCanBeUndone() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId edited = selectedRow(model);
    model.editHymnLyrics(edited, "My words");
    model.add("hymn");
    RowId added = selectedRow(model);
    model.addNewHymn(added, "Love Incarnate", "Love came down");
    libraryGets(hymn("amazing", "Amazing Grace", "sha2", "Their words"));
    SettingsViewModel screen = settingsOver(model);

    screen.reloadAllHymns();

    assertThat(screen.state().reloadLine())
        .isEqualTo("\u2714 Every hymn now matches the shared library.");
    assertThat(savedEdit(edited)).isEmpty();
    assertThat(lyricsCopy(model, edited)).containsExactly("Their words");
    assertThat(hymnState(model, edited).hasChanges()).isFalse();
    assertThat(savedEdit(added)).isEmpty();
    assertThat(model.row(added).orElseThrow().hymnId()).isEmpty();
    assertThat(model.editor(added).orElseThrow().warningLine()).contains("Choose a hymn");
    RowSnapshot after = model.row(edited).orElseThrow();
    model.undo();
    assertThat(model.row(edited)).contains(after);
    assertThat(savedEdit(added)).isEmpty();
  }

  @Test
  void aFailedReloadLeavesEveryEditAndHymnAsTheyWere() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");
    RowSnapshot before = model.row(row).orElseThrow();
    List<Hymn> hymns = model.hymns();
    library.downloadFailures().failNext(Kind.ServerBusy);
    SettingsViewModel screen = settingsOver(model);

    screen.reloadAllHymns();

    assertThat(events).containsExactly("reload failed");
    assertThat(screen.state().reloadLine()).isEmpty();
    assertThat(model.row(row)).contains(before);
    assertThat(model.hymns()).isEqualTo(hymns);
    model.undo();
    assertThat(hymnState(model, row).hasChanges()).isFalse();
  }

  @Test
  void reloadAndCheckForUpdatesAndAHymnActionNeverRunTogether() throws Exception {
    MainWindowViewModel model = openedWithAmazingGrace();
    RowId row = selectedRow(model);
    model.editHymnLyrics(row, "My words");
    library.onWritten(hymn("amazing", "Amazing Grace", "sha1", "My words"));
    SettingsViewModel screen = settingsOver(model);
    work.hold(TaskKind.CHECK_FOR_UPDATES).hold(TaskKind.HYMN_SHARE).hold(TaskKind.HYMN_RELOAD);

    model.checkForUpdates();
    assertThat(screen.state().reloadEnabled()).isFalse();
    work.runHeld(TaskKind.CHECK_FOR_UPDATES);
    assertThat(screen.state().reloadEnabled()).isTrue();

    model.shareHymn(row, ShareKind.SAVE);
    assertThat(screen.state().reloadEnabled()).isFalse();
    work.runHeld(TaskKind.HYMN_SHARE);
    assertThat(screen.state().reloadEnabled()).isTrue();

    screen.reloadAllHymns();
    model.checkForUpdates();
    assertThat(work.heldCount(TaskKind.CHECK_FOR_UPDATES)).isZero();
    assertThat(model.updateStatus().running()).isFalse();
  }
}
