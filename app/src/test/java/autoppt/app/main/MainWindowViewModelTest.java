package autoppt.app.main;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.dates.ServiceDate;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.FakeServiceStore;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.Passage;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.RowId;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.service.RowSnapshot;
import autoppt.core.service.ServiceLoad;
import autoppt.core.service.ServiceSnapshot;
import autoppt.core.settings.UserSettings;
import autoppt.core.testing.ConfigFiles;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
  private UserSettings settings;
  private ConfigurationSnapshot config;

  @BeforeEach
  void setUp() throws Exception {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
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

  private MainWindowViewModel model() {
    return new MainWindowViewModel(
        work,
        store,
        settings,
        library,
        new Configuration(library),
        bible,
        monitor,
        new ErrorModel("1.0.0", new Redactor()),
        new UiText(),
        WEDNESDAY);
  }

  private MainWindowViewModel opened(Optional<String> startNote) {
    MainWindowViewModel model = model();
    model.open(
        new MainWindowViewModel.Listener() {
          @Override
          public void changed(MainWindowViewModel.State state) {
            states.add(state);
          }

          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {
            errors.add(
                problem.summary()
                    + " | "
                    + supportText
                        .lines()
                        .filter(l -> l.startsWith("Error code"))
                        .findFirst()
                        .orElse(""));
          }
        },
        config,
        startNote);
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
    assertThat(state.greeting()).isEqualTo("Hi Grace");
    assertThat(state.serviceDate()).isEqualTo(LocalDate.of(2026, 9, 27));
    assertThat(state.pastDateLine()).isEmpty();
    assertThat(state.rows())
        .extracting(MainWindowViewModel.RowView::name)
        .containsExactly("Bible Passage");
    assertThat(state.selected()).contains(state.rows().getFirst().id());
    assertThat(state.bottomNote()).isEqualTo("Couldn't check for hymn updates");
    assertThat(state.makeSlidesEnabled()).isTrue();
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
            new MainWindowViewModel.RowView(
                new RowId("r1"), "Reading", "John 8:12", Optional.empty()));
    assertThat(model.state().pastDateLine())
        .isEqualTo(
            "This date has passed. Choose New service to start this week's service, or change the"
                + " date.");
    assertThat(store.saved()).isEmpty();

    model.setDate(LocalDate.of(2026, 9, 27));
    assertThat(model.state().pastDateLine()).isEmpty();
    assertThat(store.saved()).hasSize(1);
  }

  @Test
  void anUnreadableServiceFileStartsANewServiceAndSaysSoOnce() {
    store.loading(ServiceLoad.recoveredFromBadFile());

    MainWindowViewModel model = opened(Optional.of("start note"));

    assertThat(model.state().rows()).hasSize(1);
    assertThat(model.state().bottomNote())
        .isEqualTo("Your saved service couldn't be opened, so a new one was started.");
    assertThat(errors).isEmpty();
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

  @Test
  void withNoRowsMakeSlidesIsOffAndThePanelSaysHowToStart() {
    MainWindowViewModel model = opened();

    model.remove(firstRow(model));

    assertThat(model.state().makeSlidesEnabled()).isFalse();
    assertThat(model.state().selected()).isEmpty();
    assertThat(model.state().emptyService())
        .isEqualTo(
            "This service has no slides yet. Choose New service to start from the usual slides,"
                + " or add slides one at a time with + Add slide.");

    model.newService();
    assertThat(model.state().rows()).hasSize(1);
    assertThat(model.state().emptyService()).isEmpty();
    assertThat(model.state().makeSlidesEnabled()).isTrue();
  }

  @Test
  void aServiceThatCannotBeReadAtAllStartsANewOneUnsavedWithTheErrorDialog() {
    FakeServiceStore broken = new FakeServiceStore();
    broken.loadFails(true);
    MainWindowViewModel model =
        new MainWindowViewModel(
            work,
            broken,
            settings,
            library,
            new Configuration(library),
            bible,
            monitor,
            new ErrorModel("1.0.0", new Redactor()),
            new UiText(),
            WEDNESDAY);
    List<String> shown = new ArrayList<>();
    model.open(
        new MainWindowViewModel.Listener() {
          @Override
          public void changed(MainWindowViewModel.State state) {}

          @Override
          public void showError(ErrorModel.Problem problem, String supportText) {
            shown.add(problem.summary());
            assertThat(supportText)
                .contains("Error code: SERVICE_READ_FAILED")
                .doesNotContain("cannot read");
          }
        },
        config,
        Optional.empty());

    assertThat(model.state().rows()).hasSize(1);
    assertThat(shown).containsExactly("\u26a0 Something went wrong.");
    assertThat(broken.saved()).isEmpty();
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

  // Check for updates (W8).

  @Test
  void checkForUpdatesSaysCheckingThenUpToDateAndTheButtonIsOffWhileItRuns() {
    MainWindowViewModel model = opened();
    work.hold(TaskKind.CHECK_FOR_UPDATES);

    model.checkForUpdates();
    assertThat(model.state().checkingForUpdates()).isTrue();
    assertThat(model.state().bottomNote()).isEqualTo("Checking for updates\u2026");

    work.runHeld(TaskKind.CHECK_FOR_UPDATES);
    assertThat(model.state().checkingForUpdates()).isFalse();
    assertThat(model.state().bottomNote()).isEqualTo("Hymns are up to date.");
  }

  @Test
  void eachFailureOfCheckForUpdatesHasItsLineAndALostConnectionShowsTheCover() {
    MainWindowViewModel model = opened();

    library.refreshFailures().failNext(Kind.KeyRejected);
    model.checkForUpdates();
    assertThat(model.state().bottomNote()).isEqualTo("Ask the developer for a new setup file.");

    library.refreshFailures().failNext(Kind.ServerBusy);
    model.checkForUpdates();
    assertThat(model.state().bottomNote()).isEqualTo("Couldn't check for hymn updates");

    library.refreshFailures().failNext(Kind.ConnectionLost);
    model.checkForUpdates();
    assertThat(model.state().bottomNote()).isEqualTo("The internet connection was lost");
    assertThat(covers).containsExactly("cover");

    library.refreshResult(new RefreshResult(List.of(), List.of(), List.of("hymns/x.md")));
    model.checkForUpdates();
    assertThat(model.state().bottomNote()).startsWith("A newer version of AutoPPT is needed");
  }

  @Test
  void aFullDownloadShowsItsProgressAndTheConfigurationAndHymnsAreReadAgain() {
    MainWindowViewModel model = opened();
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
    assertThat(model.state().bottomNote()).isEqualTo("Hymns are up to date.");
  }
}
