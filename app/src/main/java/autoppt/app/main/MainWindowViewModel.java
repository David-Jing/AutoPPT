package autoppt.app.main;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.errors.ErrorModel;
import autoppt.core.model.Hymn;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.RowId;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.service.PassageProblem;
import autoppt.core.service.RowSnapshot;
import autoppt.core.service.ServiceBuilder;
import autoppt.core.service.ServiceLoad;
import autoppt.core.service.ServiceSnapshot;
import autoppt.core.service.ServiceStore;
import autoppt.core.settings.UserSettings;
import jakarta.inject.Inject;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The main window, with no Swing in it (functional-spec W1, W3 to W5, W8; performance-design D1, D3
 * to D5). Added 2026-12-25, u4-service-builder code-generation, Step 13.
 *
 * <p>It is the only caller of {@link ServiceBuilder} (D5). Every method runs on the Swing thread;
 * every slow task (reading and saving the service, a passage check, Check for updates) runs through
 * {@link BackgroundWork}, and its end comes back on the Swing thread. After each change it tells
 * the view the whole state again.
 */
public final class MainWindowViewModel {

  /** One row as the slide list shows it. */
  public record RowView(RowId id, String name, String summary, Optional<String> warning) {}

  /**
   * What the main window shows.
   *
   * @param pastDateLine the line under the date when it has passed (R7); empty otherwise
   * @param emptyService the panel's text when the service has no rows; empty otherwise
   * @param bottomNote the one note in the bottom bar; empty for none
   * @param checkingForUpdates Check for updates runs, so its button is off (AC7.6.1)
   * @param downloading the full download runs, so its dialog shows (W8 step 2)
   */
  public record State(
      boolean opened,
      String greeting,
      LocalDate serviceDate,
      String pastDateLine,
      List<RowView> rows,
      Optional<RowId> selected,
      String emptyService,
      String bottomNote,
      boolean checkingForUpdates,
      boolean downloading,
      double downloadProgress,
      boolean makeSlidesEnabled) {
    public State {
      rows = List.copyOf(rows);
    }
  }

  /** The view, told on the Swing thread. */
  public interface Listener {
    void changed(State state);

    /** Opens the error dialog (R28). */
    void showError(ErrorModel.Problem problem, String supportText);
  }

  private final BackgroundWork work;
  private final ServiceStore store;
  private final UserSettings settings;
  private final LibrarySyncPort library;
  private final Configuration configuration;
  private final BibleSource bible;
  private final ConnectionMonitor monitor;
  private final ErrorModel errors;
  private final UiText text;
  private final Clock clock;

  private Listener listener;
  private ServiceBuilder builder;
  private boolean opened;
  private String greeting = "";
  private Optional<RowId> selected = Optional.empty();
  private String note = "";
  private List<Hymn> hymns = List.of();

  // Saving (D3).
  private boolean changedSinceSaveStarted;
  private boolean saveFailing;

  // Passage checks (D4): the latest text of each row waiting to be checked.
  private final Map<RowId, String> waitingChecks = new LinkedHashMap<>();

  // Check for updates (W8).
  private boolean downloading;
  private double downloadProgress;

  @Inject
  public MainWindowViewModel(
      BackgroundWork work,
      ServiceStore store,
      UserSettings settings,
      LibrarySyncPort library,
      Configuration configuration,
      BibleSource bible,
      ConnectionMonitor monitor,
      ErrorModel errors,
      UiText text) {
    // The coming Sunday and the past date are worked out in the computer's time zone.
    this(
        work,
        store,
        settings,
        library,
        configuration,
        bible,
        monitor,
        errors,
        text,
        Clock.systemDefaultZone());
  }

  /** For tests: the clock gives today's date. */
  MainWindowViewModel(
      BackgroundWork work,
      ServiceStore store,
      UserSettings settings,
      LibrarySyncPort library,
      Configuration configuration,
      BibleSource bible,
      ConnectionMonitor monitor,
      ErrorModel errors,
      UiText text,
      Clock clock) {
    this.work = work;
    this.store = store;
    this.settings = settings;
    this.library = library;
    this.configuration = configuration;
    this.bible = bible;
    this.monitor = monitor;
    this.errors = errors;
    this.text = text;
    this.clock = clock;
  }

  // Opening the main window (W1).

  /** What the opening task read, off the Swing thread. */
  private record Opened(ServiceLoad service, List<Hymn> hymns, String name) {}

  /**
   * Opens the window with the configuration and start-up's note (W1). The service, the hymns and
   * the name are read in the background; until then the window shows no rows.
   */
  public void open(
      Listener viewListener, ConfigurationSnapshot snapshot, Optional<String> startNote) {
    listener = Objects.requireNonNull(viewListener, "listener");
    builder = new ServiceBuilder(snapshot, clock);
    note = startNote.orElse("");
    changed();
    work.run(
        TaskKind.SERVICE_LOAD,
        context -> new Opened(store.load(), library.cachedHymns(), settings.name().orElse("")),
        new TaskListener<Opened>() {
          @Override
          public void succeeded(Opened read) {
            opened(read);
          }

          @Override
          public void failed(PortFailure failure) {
            // The file could be neither read nor kept aside: a new service, and the error dialog.
            builder.newService();
            opened = true;
            selectFirst();
            changed();
            // Nothing is saved, so the file that could not be read is not replaced.
            listener.showError(
                errors.unexpected(),
                errors.supportText(ErrorModel.SERVICE_READ_FAILED, causeOf(failure)));
          }
        });
  }

  private void opened(Opened read) {
    greeting = read.name().isBlank() ? "" : text.get("main.greeting", read.name());
    hymns = read.hymns();
    Optional<ServiceSnapshot> saved = read.service().service();
    if (saved.isPresent()) {
      builder.open(saved.get());
    } else {
      // No file, or one kept as service.json.bad: a new service from the default slide list.
      builder.newService();
      if (read.service().recovered()) {
        note = text.get("main.serviceRecovered");
      }
    }
    builder.matchHymns(hymns);
    opened = true;
    selectFirst();
    changed();
    if (saved.isEmpty()) {
      save();
    }
  }

  // Editing the service (W2, W3). Each change is shown and saved.

  /** New service, after the user confirmed it (R3). */
  public void newService() {
    builder.newService();
    builder.matchHymns(hymns);
    waitingChecks.clear();
    selectFirst();
    edited();
  }

  public void select(RowId row) {
    selected = Optional.of(row);
    changed();
  }

  /** Adds a row of the type after the selected row, and selects it (W3). */
  public void add(String typeKey) {
    selected = Optional.of(builder.add(typeKey, selected));
    edited();
  }

  /** Removes the row at once and selects the next one (R3). */
  public void remove(RowId row) {
    Optional<RowId> next = builder.remove(row);
    waitingChecks.remove(row);
    if (selected.equals(Optional.of(row))) {
      selected = next;
    }
    edited();
  }

  public void moveUp(RowId row) {
    builder.moveUp(row);
    edited();
  }

  public void moveDown(RowId row) {
    builder.moveDown(row);
    edited();
  }

  public void setDate(LocalDate date) {
    builder.setDate(date);
    edited();
  }

  public void setTitle(RowId row, String title) {
    builder.setTitle(row, title);
    edited();
  }

  public void setPassage(RowId row, String passage) {
    builder.setPassage(row, passage);
    edited();
  }

  public void setItems(RowId row, List<String> items) {
    builder.setItems(row, items);
    edited();
  }

  public void setText(RowId row, String body) {
    builder.setText(row, body);
    edited();
  }

  public void setSource(RowId row, String source) {
    builder.setSource(row, source);
    edited();
  }

  public void setRoleName(RowId row, String placeholderKey, String name) {
    builder.setRoleName(row, placeholderKey, name);
    edited();
  }

  public void setSpeaker(RowId row, String speaker) {
    builder.setSpeaker(row, speaker);
    edited();
  }

  /** The hymn picked in the read-only picker (R12). */
  public void chooseHymn(RowId row, Hymn hymn) {
    builder.chooseHymn(row, hymn);
    edited();
  }

  /** The shared library's hymns, for the picker. */
  public List<Hymn> hymns() {
    return hymns;
  }

  /** The row as it is now, for its editor. */
  public Optional<RowSnapshot> row(RowId id) {
    return builder.rows().stream().filter(r -> r.id().equals(id)).findFirst();
  }

  private void edited() {
    changed();
    save();
  }

  // Saving (W5, D3, R13).

  /** One save at a time; a change while one runs gets one more save right after it. */
  private void save() {
    if (work.isRunning(TaskKind.SERVICE_SAVE)) {
      changedSinceSaveStarted = true;
      return;
    }
    ServiceSnapshot snapshot = builder.snapshot();
    work.run(
        TaskKind.SERVICE_SAVE,
        context -> {
          store.save(snapshot);
          return null;
        },
        new TaskListener<Void>() {
          @Override
          public void succeeded(Void nothing) {
            saveEnded(Optional.empty());
          }

          @Override
          public void failed(PortFailure failure) {
            saveEnded(Optional.of(failure));
          }
        });
  }

  private void saveEnded(Optional<PortFailure> failure) {
    boolean firstFailure = failure.isPresent() && !saveFailing;
    saveFailing = failure.isPresent();
    changed();
    if (firstFailure) {
      listener.showError(
          errors.saveFailed(),
          errors.supportText(ErrorModel.SERVICE_SAVE_FAILED, causeOf(failure.get())));
    }
    if (changedSinceSaveStarted) {
      changedSinceSaveStarted = false;
      save();
    }
  }

  // Passage checks (W4, D4, R8).

  /** A passage field lost focus: its text is checked, one check at a time. */
  public void passageFieldLeft(RowId row) {
    Optional<String> field = row(row).map(RowSnapshot::passage);
    if (field.isEmpty() || field.get().replace(";", "").isBlank()) {
      return;
    }
    if (work.isRunning(TaskKind.PASSAGE_CHECK)) {
      // Replaces any older text waiting for this row.
      waitingChecks.put(row, field.get());
      return;
    }
    check(row, field.get());
  }

  private void check(RowId row, String field) {
    work.run(
        TaskKind.PASSAGE_CHECK,
        context -> checkPieces(field),
        new TaskListener<Optional<PassageProblem>>() {
          @Override
          public void succeeded(Optional<PassageProblem> problem) {
            if (row(row).isPresent()) {
              builder.applyCheck(row, field, problem);
            }
            checkEnded();
          }

          @Override
          public void failed(PortFailure failure) {
            if (failure.kind() == Kind.ConnectionLost) {
              monitor.reportLost();
            }
            checkEnded();
          }
        });
  }

  /**
   * Each piece of the field, split on ";", fetched in turn. A piece not found or too long is the
   * problem; a lost connection is thrown; any other failure leaves no warning, because Make slides
   * checks every row again.
   */
  private Optional<PassageProblem> checkPieces(String field) throws PortFailure {
    for (String piece : field.split(";")) {
      if (piece.isBlank()) {
        continue;
      }
      try {
        bible.passage(piece.strip());
      } catch (PortFailure failure) {
        switch (failure.kind()) {
          case NotFound -> {
            return Optional.of(PassageProblem.notFound(piece.strip()));
          }
          case TooLarge -> {
            return Optional.of(PassageProblem.tooLarge());
          }
          case ConnectionLost -> throw failure;
          default -> {
            return Optional.empty();
          }
        }
      }
    }
    return Optional.empty();
  }

  private void checkEnded() {
    changed();
    if (waitingChecks.isEmpty()) {
      return;
    }
    RowId next = waitingChecks.keySet().iterator().next();
    String field = waitingChecks.remove(next);
    check(next, field);
  }

  // Check for updates (W8).

  /** What the update check found, off the Swing thread. */
  private record Updated(
      RefreshResult result, Optional<ConfigurationSnapshot> config, List<Hymn> hymns) {}

  /** Check for updates (W8): the button is off and the bottom bar says so while it runs. */
  public void checkForUpdates() {
    if (work.isRunning(TaskKind.CHECK_FOR_UPDATES)) {
      return;
    }
    note = text.get("main.checkingUpdates");
    changed();
    work.run(
        TaskKind.CHECK_FOR_UPDATES,
        context -> {
          RefreshResult result = library.refresh();
          boolean configChanged =
              result.changedPaths().stream().anyMatch(p -> p.startsWith("config/"));
          if (result.fullDownloadNeeded()) {
            context.toUi(() -> downloadStep(true, 0));
            library.firstDownload(progress -> context.toUi(() -> downloadStep(true, progress)));
            context.toUi(() -> downloadStep(false, 1));
            configChanged = true;
          }
          Optional<ConfigurationSnapshot> config =
              configChanged ? Optional.of(configuration.load()) : Optional.empty();
          return new Updated(result, config, library.cachedHymns());
        },
        new TaskListener<Updated>() {
          @Override
          public void succeeded(Updated updated) {
            updatesChecked(updated);
          }

          @Override
          public void failed(PortFailure failure) {
            downloading = false;
            note =
                switch (failure.kind()) {
                  case KeyRejected -> text.get("note.newSetupFile");
                  case NeedsAppUpdate -> text.get("note.newerVersion");
                  case ConnectionLost -> text.get("main.connectionLost");
                  default -> text.get("note.couldNotCheckUpdates");
                };
            if (failure.kind() == Kind.ConnectionLost) {
              monitor.reportLost();
            }
            changed();
          }
        });
  }

  private void downloadStep(boolean running, double progress) {
    downloading = running;
    downloadProgress = progress;
    changed();
  }

  private void updatesChecked(Updated updated) {
    updated.config().ifPresent(builder::configurationChanged);
    hymns = updated.hymns();
    builder.matchHymns(hymns);
    note =
        updated.result().tooNew().isEmpty()
            ? text.get("main.upToDate")
            : text.get("note.newerVersion");
    // The copies of the hymn rows may have changed.
    edited();
  }

  // What the view shows.

  public State state() {
    if (builder == null) {
      return new State(
          false,
          "",
          LocalDate.now(clock),
          "",
          List.of(),
          Optional.empty(),
          "",
          note,
          false,
          false,
          0,
          false);
    }
    List<RowView> rows = new ArrayList<>();
    for (RowSnapshot row : builder.rows()) {
      rows.add(
          new RowView(
              row.id(), builder.rowName(row), builder.rowSummary(row), builder.warning(row)));
    }
    boolean empty = opened && rows.isEmpty();
    return new State(
        opened,
        greeting,
        builder.serviceDate(),
        builder.dateHasPassed() ? text.get("main.datePassed") : "",
        rows,
        selected,
        empty ? text.get("main.emptyService") : "",
        saveFailing ? text.get("main.changesNotSaved") : note,
        work.isRunning(TaskKind.CHECK_FOR_UPDATES),
        downloading,
        downloadProgress,
        opened && !rows.isEmpty() && !work.isRunning(TaskKind.RUN));
  }

  /** The exception a task threw (BackgroundWork wraps any other one in a PortFailure). */
  private static Throwable causeOf(PortFailure failure) {
    return failure.getCause() == null ? failure : failure.getCause();
  }

  private void selectFirst() {
    List<RowSnapshot> rows = builder.rows();
    selected = rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst().id());
  }

  private void changed() {
    if (listener != null) {
      listener.changed(state());
    }
  }
}
