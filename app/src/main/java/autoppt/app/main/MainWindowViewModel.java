package autoppt.app.main;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.editor.EditorView;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.run.ToUi;
import autoppt.app.settings.HymnReloads;
import autoppt.app.settings.UpdateChecks;
import autoppt.app.ui.Dates;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.EditorKind;
import autoppt.core.config.SettingsCheck;
import autoppt.core.config.SlideType;
import autoppt.core.config.TemplateRef;
import autoppt.core.errors.ErrorModel;
import autoppt.core.hymns.HymnShareRequest;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.hymns.ShareKind;
import autoppt.core.hymns.ShareOutcome;
import autoppt.core.model.Hymn;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.run.RunOutcome;
import autoppt.core.run.RunRequest;
import autoppt.core.service.AddSlideMenu;
import autoppt.core.service.HymnRowState;
import autoppt.core.service.PassageProblem;
import autoppt.core.service.RowSnapshot;
import autoppt.core.service.ServiceBuilder;
import autoppt.core.service.ServiceLoad;
import autoppt.core.service.ServiceSnapshot;
import autoppt.core.service.ServiceStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import jakarta.inject.Inject;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The main window, with no Swing in it (functional-spec W1, W3 to W5, W8; performance-design D1, D3
 * to D5). Added 2026-12-25, u4-service-builder code-generation, Step 13.
 *
 * <p>It is the only caller of {@link ServiceBuilder} (D5). Every method runs on the Swing thread;
 * every slow task (reading and saving the service, a passage check, Check for updates) runs through
 * {@link BackgroundWork}, and its end comes back on the Swing thread. After each change it tells
 * the view the whole state again.
 *
 * <p>It keeps the service from before each of the operator's changes, so {@link #undo()} and {@link
 * #redo()} can go back and forward through them; opening, selecting, passage check results and the
 * hymn refresh after Check for updates are not steps. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback.
 *
 * <p>Check for updates is asked for in Settings, through {@link UpdateChecks}: its line and whether
 * it runs go there, not to the bottom bar. The bottom bar's right end shows the {@link
 * SignInStatus} instead of a greeting. Changed 2026-12-25, u4-service-builder code-generation, Step
 * 20 feedback 4.
 */
public final class MainWindowViewModel implements UpdateChecks, HymnReloads {

  /** One row as the slide list shows it. */
  public record RowView(RowId id, String name, String summary, Optional<String> warning) {}

  /**
   * The sign-in status at the bottom bar's right end. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 4.
   */
  public enum SignInStatus {
    /** Signed in with Google. */
    SIGNED_IN,
    /** The connection monitor reports the connection lost; this wins over the others. */
    OFFLINE,
    /**
     * A run stopped because the sign-in expired, and since then neither signing in again has worked
     * nor a run has finished. Changed 2026-12-25, u4-service-builder code-generation, Step 20
     * feedback 4.
     */
    SIGN_IN_NEEDED
  }

  /**
   * What the main window shows.
   *
   * @param pastDateLine the line under the date when it has passed (R7); empty otherwise
   * @param emptyService the panel's text when the service has no rows; empty otherwise
   * @param bottomNote the one note in the bottom bar; empty for none
   * @param signInStatus the status at the bottom bar's right end (Changed 2026-12-25,
   *     u4-service-builder code-generation, Step 20 feedback 4)
   * @param downloading the full download runs, so its dialog shows (W8 step 2)
   * @param makeSlidesEnabled off while there are no rows, while a run goes, while any row warns
   *     (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) and while
   *     no row has anything to make (Changed 2026-12-25, u4-service-builder code-generation, Step
   *     20 feedback 12)
   * @param makeSlidesTip Make slides' tooltip while a warned row or nothing to make keeps it off,
   *     the warning's first; empty otherwise (Changed 2026-12-25, u4-service-builder
   *     code-generation, Step 20 feedback 10-11 and feedback 12)
   */
  public record State(
      boolean opened,
      LocalDate serviceDate,
      String pastDateLine,
      List<RowView> rows,
      Optional<RowId> selected,
      String emptyService,
      String bottomNote,
      SignInStatus signInStatus,
      boolean downloading,
      double downloadProgress,
      boolean makeSlidesEnabled,
      String makeSlidesTip) {
    public State {
      rows = List.copyOf(rows);
    }
  }

  /**
   * What the "Hymn not saved" or "Hymn not deleted" dialog shows (U5 functional-spec R10). Added
   * 2026-12-30, u5-hymns-and-sharing code-generation, Step 14.
   *
   * @param row the row the action started in
   * @param kind the action, so the view can give the focus back to its button
   * @param title the dialog's title
   * @param message the dialog's text
   * @param checkForUpdates the buttons are Check for updates, the default, and Close; else OK
   */
  public record HymnProblem(
      RowId row, ShareKind kind, String title, String message, boolean checkForUpdates) {}

  /** The view, told on the Swing thread. */
  public interface Listener {
    void changed(State state);

    /** Opens the error dialog (R28). */
    void showError(ErrorModel.Problem problem, String supportText);

    /** Opens the progress dialog of a run over the main window, blocking it (W6 step 2, M4). */
    void openProgress(ProgressViewModel progress);

    /** A run finished with a PPT: open it in the default browser (W6 step 5, AC12.1.1). */
    void openLink(URI link);

    /**
     * Sign in again was chosen after a sign-in stop and the sign-out is done: open the
     * sign-in-again step (M8b, R20, R23).
     */
    void openSignInAgain();

    /**
     * The saved settings were read: apply the theme and place the window at its saved size and
     * position, if any, then show it (W1 steps 4 and 5). Added 2026-12-25, Step 18.
     */
    void place(Theme theme, Optional<WindowBounds> bounds);

    /**
     * The saved service could not be opened, so a new one was started: say {@code line} once, in a
     * small dialog over the main window. Called at most once, after the window shows the new
     * service. Added 2026-12-26, u4-service-builder code-generation, review-02 answers.
     */
    void showServiceRecovered(String line);

    /**
     * A hymn action was refused or failed: open "Hymn not saved" or "Hymn not deleted" over the
     * main window (U5 R10). Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 14.
     */
    void showHymnProblem(HymnProblem problem);
  }

  /**
   * What closing asks of the screen flow (W5 step 4, D3, R31). Added 2026-12-25, u4-service-builder
   * code-generation, Step 18.
   */
  public interface Closing {
    /** A run is going: ask "Slides are being made. Quit anyway?"; true for Quit anyway. */
    boolean quitAnyway();

    /** The final saves are done (or failed): quit as today. */
    void quit();
  }

  private static final Logger LOG = LoggerFactory.getLogger(MainWindowViewModel.class);

  /** The template language of the one template today (as U2's slice window). */
  static final String LANGUAGE = "en";

  private final BackgroundWork work;
  private final ServiceStore store;
  private final UserSettings settings;
  private final LibrarySyncPort library;
  private final Configuration configuration;
  private final BibleSource bible;
  private final ConnectionMonitor monitor;
  private final RunFactory runs;
  private final GoogleAuthPort auth;
  private final ShareHymn sharing;
  private final ErrorModel errors;
  private final UiText text;
  private final Clock clock;

  private Listener listener;

  // Closing (D3): set once the window closes; edits are then ignored and no save is queued.
  private Closing closing;
  private WindowBounds closingBounds;
  private boolean signingOut;
  private ServiceBuilder builder;

  /** The configuration in use: the one opened with, or the one read again by W8. */
  private ConfigurationSnapshot current;

  private boolean opened;
  private Optional<RowId> selected = Optional.empty();
  private String note = "";
  private List<Hymn> hymns = List.of();

  // Set once the recovered-service line has been said; it is never said again in this session
  // (Added 2026-12-26, u4-service-builder code-generation, review-02 answers).
  private boolean serviceRecoveredShown;

  // Undo and redo, for as long as the window is open; never saved.
  private final UndoHistory history = new UndoHistory();

  // The text field that last had the focus, to tell one visit from the next (Added 2026-12-25,
  // u4-service-builder code-generation, Step 20 review fixes).
  private Object focusedField;

  // Saving (D3).
  // Set when the hymns or settings read threw before service.json was read. It is then not written
  // for the rest of the session: a service.json that was never read is never replaced. The
  // operator's changes only bring up "Changes not saved" (review-01).
  private boolean serviceNeverRead;
  // Set while a service save runs, until its end reaches the Swing thread. The background work
  // frees the kind before that, so asking whether it runs would miss it (Added 2026-12-25,
  // u4-service-builder code-generation, Step 20 review fixes).
  private boolean savePending;
  private boolean changedSinceSaveStarted;
  private boolean saveFailing;

  // Passage checks (D4): the latest text of each row waiting to be checked.
  private final Map<RowId, String> waitingChecks = new LinkedHashMap<>();

  // Hymn actions (U5 D3, R11; added 2026-12-30, u5-hymns-and-sharing code-generation, Step 14).
  // The row whose save or delete runs; at most one action runs at a time.
  private Optional<RowId> sharingRow = Optional.empty();
  // The line under the hymn buttons, and the row it belongs to.
  private String actionLine = "";
  private Optional<RowId> actionLineRow = Optional.empty();
  // The row of the last problem shown, and whether the check started from its dialog runs.
  private Optional<RowId> problemRow = Optional.empty();
  private boolean checkingFromProblem;

  // Check for updates (W8). The line and the flag are Settings' (UpdateChecks); they are kept for
  // as long as the app runs.
  private boolean downloading;
  private double downloadProgress;
  private String updateLine = "";
  private boolean checkingUpdates;
  private Consumer<UpdateChecks.Status> updateWatcher = status -> {};

  // Settings' Reload all hymns button follows the check and the hymn actions (U5 R16; added
  // 2026-12-30, u5-hymns-and-sharing code-generation, Step 17).
  private Runnable reloadWatcher = () -> {};

  // A run stopped because the sign-in expired, and since then neither signing in again has worked
  // nor a run has finished.
  private boolean signInNeeded;

  @Inject
  public MainWindowViewModel(
      BackgroundWork work,
      ServiceStore store,
      UserSettings settings,
      LibrarySyncPort library,
      Configuration configuration,
      BibleSource bible,
      ConnectionMonitor monitor,
      RunFactory runs,
      GoogleAuthPort auth,
      ShareHymn sharing,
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
        runs,
        auth,
        sharing,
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
      RunFactory runs,
      GoogleAuthPort auth,
      ShareHymn sharing,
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
    this.runs = runs;
    this.auth = auth;
    this.sharing = sharing;
    this.errors = errors;
    this.text = text;
    this.clock = clock;
    // The sign-in status follows the connection (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 4).
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            changed();
          }

          @Override
          public void restored() {
            changed();
          }
        });
  }

  // Opening the main window (W1).

  /**
   * What the opening task read, off the Swing thread: the service, or the unexpected failure that
   * stopped it being read; the hymns, the theme and the window's saved place. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 4.
   */
  private record Opened(
      Optional<ServiceLoad> service,
      Optional<Exception> unreadable,
      List<Hymn> hymns,
      Theme theme,
      Optional<WindowBounds> bounds) {}

  /** Reads everything the window opens with; the service last, so a failure keeps the rest. */
  private Opened read() {
    List<Hymn> cached = library.cachedHymns();
    Theme theme = settings.theme();
    Optional<WindowBounds> bounds = settings.windowBounds();
    try {
      return new Opened(Optional.of(store.load()), Optional.empty(), cached, theme, bounds);
    } catch (RuntimeException e) {
      // Only the class is logged, never a message (S1).
      LOG.warn("service not read class={}", e.getClass().getName());
      return new Opened(Optional.empty(), Optional.of(e), cached, theme, bounds);
    }
  }

  /**
   * Opens the window with the configuration and start-up's note (W1). The service and the hymns are
   * read in the background; until then the window shows no rows. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 4.
   */
  public void open(
      Listener viewListener, ConfigurationSnapshot snapshot, Optional<String> startNote) {
    listener = Objects.requireNonNull(viewListener, "listener");
    builder = new ServiceBuilder(snapshot, clock);
    history.clear();
    current = snapshot;
    note = startNote.orElse("");
    changed();
    work.run(
        TaskKind.SERVICE_LOAD,
        context -> read(),
        new TaskListener<Opened>() {
          @Override
          public void succeeded(Opened read) {
            listener.place(read.theme(), read.bounds());
            if (read.unreadable().isPresent()) {
              unreadable(read);
            } else {
              opened(read);
            }
          }

          @Override
          public void failed(PortFailure failure) {
            // The hymns or the settings read threw, so service.json was never read: the defaults
            // and the dialog, and service.json is left as it is for this session.
            serviceNeverRead = true;
            listener.place(Theme.LIGHT, Optional.empty());
            unreadable(
                new Opened(
                    Optional.empty(),
                    Optional.of(failure),
                    List.of(),
                    Theme.LIGHT,
                    Optional.empty()));
          }
        });
  }

  /**
   * An unexpected failure stopped the window opening with the saved service: a new service and the
   * error dialog. The new service is saved only when service.json itself failed to read. When the
   * hymns or settings read threw first, service.json was never read, and {@code serviceNeverRead}
   * keeps it from being written; opening is not the operator's change, so the bottom bar does not
   * say "Changes not saved" yet. Changed 2026-12-25, u4-service-builder code-generation, review-01.
   */
  private void unreadable(Opened read) {
    hymns = read.hymns();
    builder.newService();
    builder.matchHymns(hymns);
    opened = true;
    selectFirst();
    changed();
    if (!serviceNeverRead) {
      save();
    }
    Exception cause = read.unreadable().get();
    Throwable shown = cause instanceof PortFailure failure ? causeOf(failure) : cause;
    listener.showError(
        errors.unexpected(), errors.supportText(ErrorModel.SERVICE_READ_FAILED, shown));
  }

  private void opened(Opened read) {
    hymns = read.hymns();
    ServiceLoad load = read.service().orElseThrow();
    Optional<ServiceSnapshot> saved = load.service();
    if (saved.isPresent()) {
      builder.open(saved.get());
    } else {
      // No file, or one that could not be read: a new service from the default slide list.
      builder.newService();
    }
    builder.matchHymns(hymns);
    opened = true;
    selectFirst();
    changed();
    if (saved.isEmpty()) {
      save();
    }
    // The saved service could not be opened: said once, in its own dialog over the window now
    // shown, and the bottom bar keeps start-up's note (Changed 2026-12-26, u4-service-builder
    // code-generation, review-02 answers).
    if (load.recovered() && !serviceRecoveredShown) {
      serviceRecoveredShown = true;
      listener.showServiceRecovered(text.get("main.serviceRecovered"));
    }
  }

  // Editing the service (W2, W3). Each change is shown and saved.

  /**
   * Whether edits are refused: before the service is read, and once the window is closing (D3;
   * Changed 2026-12-25, Step 18).
   */
  private boolean refused() {
    return !opened || closing != null;
  }

  /** New service, after the user confirmed it (R3). */
  public void newService() {
    if (refused()) {
      return;
    }
    record(
        Optional.empty(),
        () -> {
          builder.newService();
          builder.matchHymns(hymns);
        });
    waitingChecks.clear();
    selectFirst();
    edited();
  }

  /**
   * Selects the row. Typing after another row was selected is a new undo step (Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes).
   */
  public void select(RowId row) {
    if (!selected.equals(Optional.of(row))) {
      history.endRun();
    }
    selected = Optional.of(row);
    changed();
  }

  /**
   * A text field got the focus for good. Another field than the last ends the run of typing, so
   * typing on two visits to a field is never one undo step. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes.
   */
  public void fieldFocused(Object field) {
    if (field != focusedField) {
      focusedField = field;
      history.endRun();
    }
  }

  /**
   * The template's schedule roles were read: the schedule's warning then counts only the names
   * saved under them, as the run does. Added 2026-12-25, u4-service-builder code-generation, Step
   * 20 review fixes.
   */
  public void templateRolesRead(List<ScheduleRole> roles) {
    if (builder == null) {
      return;
    }
    builder.templateRolesRead(roles);
    changed();
  }

  /** Adds a row of the type after the selected row, and selects it (W3). */
  public void add(String typeKey) {
    if (refused()) {
      return;
    }
    record(Optional.empty(), () -> selected = Optional.of(builder.add(typeKey, selected)));
    edited();
  }

  /** Removes the row at once and selects the next one (R3). */
  public void remove(RowId row) {
    if (refused()) {
      return;
    }
    ServiceSnapshot before = builder.snapshot();
    Optional<RowId> next = builder.remove(row);
    history.record(before, Optional.empty());
    waitingChecks.remove(row);
    if (selected.equals(Optional.of(row))) {
      selected = next;
    }
    edited();
  }

  public void moveUp(RowId row) {
    edit(Optional.empty(), () -> builder.moveUp(row));
  }

  public void moveDown(RowId row) {
    edit(Optional.empty(), () -> builder.moveDown(row));
  }

  public void setDate(LocalDate date) {
    edit(Optional.empty(), () -> builder.setDate(date));
  }

  public void setTitle(RowId row, String title) {
    edit(field(row, "title"), () -> builder.setTitle(row, title));
  }

  public void setPassage(RowId row, String passage) {
    edit(field(row, "passage"), () -> builder.setPassage(row, passage));
  }

  public void setItems(RowId row, List<String> items) {
    if (refused()) {
      return;
    }
    edit(itemField(row, items), () -> builder.setItems(row, items));
  }

  /**
   * "Edit all…": the row's whole item list replaced, as one change and so one undo step of its own;
   * nothing happens when the list is the same. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 10-11. Changed 2026-12-26, u4-service-builder
   * code-generation, Step 20 feedback 15-20: it replaces the items, where it added to them.
   */
  public void setAllItems(RowId row, List<String> items) {
    if (refused() || row(row).map(RowSnapshot::items).filter(items::equals).isPresent()) {
      return;
    }
    // No edit key: it is never joined with the typing before it.
    edit(Optional.empty(), () -> builder.setItems(row, items));
  }

  public void setText(RowId row, String body) {
    edit(field(row, "text"), () -> builder.setText(row, body));
  }

  public void setSource(RowId row, String source) {
    edit(field(row, "source"), () -> builder.setSource(row, source));
  }

  public void setRoleName(RowId row, String placeholderKey, String name) {
    edit(
        field(row, "names/" + placeholderKey),
        () -> builder.setRoleName(row, placeholderKey, name));
  }

  public void setSpeaker(RowId row, String speaker) {
    edit(field(row, "speaker"), () -> builder.setSpeaker(row, speaker));
  }

  // The hymn editor (U5 W1, W3, W4 steps 1 to 3, W6, W7; added 2026-12-30, u5-hymns-and-sharing
  // code-generation, Step 13).

  /** The lyrics box as typed (W1); a run of typing is one undo step (R14). */
  public void editHymnLyrics(RowId row, String typed) {
    clearActionLine();
    edit(field(row, "lyrics"), () -> builder.editLyrics(row, typed));
  }

  /**
   * The hymn picked in the drop-down. When the pick would lose typed lyrics, nothing changes and
   * the row's title is returned, so the view asks "Choose another hymn?" (W6, R13) and then calls
   * {@link #chooseHymnConfirmed}; else the hymn is chosen and nothing is returned. Picking the
   * row's own hymn does nothing.
   */
  public Optional<String> chooseHymn(RowId row, Hymn hymn) {
    if (refused() || row(row).flatMap(RowSnapshot::hymnId).equals(Optional.of(hymn.hymnId()))) {
      return Optional.empty();
    }
    Optional<String> unsaved = builder.unsavedHymnTitle(row);
    if (unsaved.isEmpty()) {
      chooseHymnConfirmed(row, hymn);
    }
    return unsaved;
  }

  /** The hymn takes the row's place, edit and all; undo brings them back (W6 step 3). */
  public void chooseHymnConfirmed(RowId row, Hymn hymn) {
    clearActionLine();
    edit(Optional.empty(), () -> builder.chooseHymn(row, hymn));
  }

  /**
   * "New hymn\u2026" was picked: the row's title when the view must ask "Choose another hymn?"
   * before the New hymn dialog, else nothing (W4 step 1, R13).
   */
  public Optional<String> askNewHymn(RowId row) {
    return refused() ? Optional.empty() : builder.unsavedHymnTitle(row);
  }

  /** Add hymn in the New hymn dialog: the new hymn goes in this row only (W4 step 3). */
  public void addNewHymn(RowId row, String title, String lyrics) {
    clearActionLine();
    edit(Optional.empty(), () -> builder.addNewHymn(row, title, lyrics));
  }

  /**
   * Discard my changes, after the view's confirmation (W3). It is not an undo step, and it clears
   * the undo history, so undo never brings the discarded text back (R14).
   */
  public void discardHymnEdit(RowId row) {
    if (refused()) {
      return;
    }
    builder.discardHymnEdit(row);
    history.clear();
    edited();
  }

  /** Use my text on the newer version (W7 step 3). */
  public void useMyTextOnNewer(RowId row) {
    edit(Optional.empty(), () -> builder.useMyTextOnNewer(row));
  }

  // Save, Add and Delete for everyone (U5 W2, W4 steps 4 to 6, W5, W7 step 6, R6 to R11; added
  // 2026-12-30, u5-hymns-and-sharing code-generation, Step 14).

  /** What a hymn action left behind, read off the Swing thread. */
  private record Shared(HymnShareRequest request, ShareOutcome outcome, List<Hymn> hymns) {}

  /**
   * Save for everyone (a new hymn's first save is {@code ADD}) or Delete for everyone, after the
   * view's confirmation. The row is frozen into the request here; the saved name is added in the
   * task, because settings are never read on the Swing thread. Nothing happens while another action
   * runs (D2, D3).
   */
  public void shareHymn(RowId row, ShareKind kind) {
    if (refused() || sharingRow.isPresent()) {
      return;
    }
    HymnShareRequest frozen = builder.shareRequest(row, kind, "");
    sharingRow = Optional.of(row);
    checkingFromProblem = false;
    showActionLine(row, text.get(kind == ShareKind.DELETE ? "hymn.deleting" : "hymn.saving"));
    changed();
    reloadWatcher.run();
    work.run(
        TaskKind.HYMN_SHARE,
        context -> {
          HymnShareRequest request =
              new HymnShareRequest(
                  frozen.row(),
                  frozen.kind(),
                  frozen.hymn(),
                  frozen.versionSha(),
                  settings.name().orElse(""));
          ShareOutcome outcome = sharing.run(request);
          return new Shared(request, outcome, library.cachedHymns());
        },
        new TaskListener<Shared>() {
          @Override
          public void succeeded(Shared done) {
            hymnShared(done);
          }

          @Override
          public void failed(PortFailure failure) {
            hymnShared(new Shared(frozen, new ShareOutcome.Failed(failure.kind()), hymns));
          }
        });
  }

  /**
   * The action ended: the row it started in changes if it still holds the same hymn (D4), every
   * other row of the hymn follows the library, and a refusal or a failure opens its dialog.
   */
  private void hymnShared(Shared done) {
    HymnShareRequest request = done.request();
    sharingRow = Optional.empty();
    reloadWatcher.run();
    boolean touched = builder.applyShare(request, done.outcome());
    hymns = done.hymns();
    builder.matchHymns(hymns);
    Optional<String> problem = problemKey(request.kind(), done.outcome());
    boolean delete = request.kind() == ShareKind.DELETE;
    String line = "";
    if (problem.isEmpty() && touched) {
      line = text.get(delete ? "hymn.deleted" : "hymn.saved");
    }
    showActionLine(request.row(), line);
    if (problem.isEmpty()) {
      // Undo never brings back a saved edit or a deleted version (R14).
      history.clear();
      edited();
      return;
    }
    changed();
    if (done.outcome() instanceof ShareOutcome.Failed failed
        && failed.kind() == Kind.ConnectionLost) {
      monitor.reportLost();
    }
    problemRow = Optional.of(request.row());
    listener.showHymnProblem(
        new HymnProblem(
            request.row(),
            request.kind(),
            text.get(delete ? "hymn.notDeletedTitle" : "hymn.notSavedTitle"),
            text.get(problem.get()),
            done.outcome() instanceof ShareOutcome.Refused));
  }

  /** The message of R10 for a refusal or a failure; none when the action worked. */
  private static Optional<String> problemKey(ShareKind kind, ShareOutcome outcome) {
    return switch (outcome) {
      case ShareOutcome.Saved saved -> Optional.empty();
      case ShareOutcome.Added added -> Optional.empty();
      case ShareOutcome.Deleted deleted -> Optional.empty();
      case ShareOutcome.Refused refused ->
          Optional.of(
              switch (kind) {
                case SAVE -> "hymn.saveRefused";
                case ADD -> "hymn.addRefused";
                case DELETE -> "hymn.deleteRefused";
              });
      case ShareOutcome.Failed failed ->
          Optional.of(
              switch (failed.kind()) {
                case KeyRejected -> "hymn.keyRejected";
                case ConnectionLost -> "hymn.connectionLost";
                default -> kind == ShareKind.DELETE ? "hymn.deleteFailed" : "hymn.saveFailed";
              });
    };
  }

  /**
   * Check for updates from the "Hymn not saved" or "Hymn not deleted" dialog: Settings' check, with
   * the line under the row's hymn buttons saying it runs and, when it fails, why (W7 step 6).
   */
  public void checkForUpdatesFromProblem() {
    if (refused() || problemRow.isEmpty()) {
      return;
    }
    checkingFromProblem = true;
    showActionLine(problemRow.get(), text.get("main.checkingUpdates"));
    changed();
    // A check that already runs is not started again; its end ends this line too.
    checkForUpdates();
  }

  /** The check is over: the line of one started from the problem dialog says {@code line}. */
  private void problemCheckEnded(String line) {
    if (checkingFromProblem) {
      checkingFromProblem = false;
      actionLine = line;
    }
  }

  private void showActionLine(RowId row, String line) {
    actionLineRow = Optional.of(row);
    actionLine = line;
  }

  /**
   * Takes a finished line away: the operator typed, chose a hymn or selected another row (R11). The
   * line of an action or a check that still runs stays.
   */
  private void clearActionLine() {
    if (!checkingFromProblem && !actionLineRow.equals(sharingRow)) {
      actionLineRow = Optional.empty();
      actionLine = "";
    }
  }

  /** The row's mark and buttons; the row whose action runs has Discard off too (D3, R11). */
  private HymnRowState hymnStateOf(RowId row) {
    HymnRowState state = builder.state(row, sharingRow.isPresent());
    if (!sharingRow.equals(Optional.of(row))) {
      return state;
    }
    return new HymnRowState(
        state.hasChanges(),
        state.isNewHymn(),
        state.gone(),
        state.newerVersion(),
        false,
        false,
        false);
  }

  /**
   * One change of the service, shown and saved; refused while closing. Typing with the same edit
   * key is one undo step. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  private void edit(Optional<String> editKey, Runnable change) {
    if (refused()) {
      return;
    }
    record(editKey, change);
    edited();
  }

  // Undo and redo (added 2026-12-25, u4-service-builder code-generation, Step 20 feedback).

  /**
   * Takes back the operator's last change of the service; it is saved like any other change.
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  public void undo() {
    goTo(history::undo);
  }

  /**
   * Makes again the change the last undo took back. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback.
   */
  public void redo() {
    goTo(history::redo);
  }

  /**
   * Shows and saves the service the history gives for the one there is now. The selected row stays
   * when it is still there; else the row now at its place, or the last one, is selected. Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
   */
  private void goTo(Function<ServiceSnapshot, Optional<ServiceSnapshot>> step) {
    if (refused()) {
      return;
    }
    Optional<ServiceSnapshot> other = step.apply(builder.snapshot());
    if (other.isEmpty()) {
      return;
    }
    int place = selected.map(this::placeOf).orElse(0);
    builder.restore(other.get());
    builder.matchHymns(hymns);
    List<RowSnapshot> rows = builder.rows();
    if (selected.filter(id -> placeOf(id) >= 0).isEmpty()) {
      selected =
          rows.isEmpty()
              ? Optional.empty()
              : Optional.of(rows.get(Math.clamp(place, 0, rows.size() - 1)).id());
    }
    edited();
  }

  /**
   * Runs one change by the operator and keeps the service as it was before it for undo, unless the
   * change left it as it was. Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback.
   */
  private void record(Optional<String> editKey, Runnable change) {
    ServiceSnapshot before = builder.snapshot();
    change.run();
    if (!builder.snapshot().equals(before)) {
      history.record(before, editKey);
    }
  }

  /**
   * The edit key of one field of one row. Changed 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback.
   */
  private static Optional<String> field(RowId row, String name) {
    return Optional.of(row.value() + "/" + name);
  }

  /**
   * Typing changes one item's text, and that item is the field. Adding, moving or removing an item
   * changes more than that, so it has no key and is an undo step of its own. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback.
   */
  private Optional<String> itemField(RowId row, List<String> items) {
    List<String> now = row(row).map(RowSnapshot::items).orElse(List.of());
    if (now.size() != items.size()) {
      return Optional.empty();
    }
    List<Integer> changed =
        IntStream.range(0, items.size())
            .filter(i -> !items.get(i).equals(now.get(i)))
            .boxed()
            .toList();
    return changed.size() == 1 ? field(row, "items/" + changed.getFirst()) : Optional.empty();
  }

  /**
   * The row's place in the list; -1 when it is not in the service. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback.
   */
  private int placeOf(RowId id) {
    List<RowSnapshot> rows = builder.rows();
    for (int i = 0; i < rows.size(); i++) {
      if (rows.get(i).id().equals(id)) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Signing in again worked: the status no longer asks for it (W9 step 6). Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 4.
   */
  public void signedInAgain() {
    signInNeeded = false;
    changed();
  }

  /** The shared library's hymns, for the hymn editor's drop-down. */
  public List<Hymn> hymns() {
    return hymns;
  }

  /** The row as it is now, for its editor. */
  public Optional<RowSnapshot> row(RowId id) {
    return builder.rows().stream().filter(r -> r.id().equals(id)).findFirst();
  }

  // What the slide list and the editor panel show (Step 16; R6, R10, R11, R12).

  /**
   * The slide types' names, for the slide list's least width; none before the list opens. Added
   * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
   */
  public List<String> slideTypeNames() {
    return builder == null ? List.of() : builder.typeNames();
  }

  /** "+ Add slide": the named types in file order, the static ones apart (R11). */
  public AddSlideMenu addSlideMenu() {
    return builder.addSlideMenu();
  }

  /** The `?` pop-up of a passage field (M3c, AC5.2.2). */
  public String passageHelp() {
    return text.get("passage.help");
  }

  /**
   * What an empty schedule role shows on the slide, for the schedule editor's note; empty when
   * layout.yaml has none. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback
   * 13-14.
   */
  public Optional<String> emptyRoleText() {
    return current.layout().emptyRoleText();
  }

  /** What the editor panel shows for the row; empty when the row is not in the service. */
  public Optional<EditorView> editor(RowId id) {
    return row(id).map(this::editorOf);
  }

  private EditorView editorOf(RowSnapshot row) {
    Optional<SlideType> type = current.slideType(row.type());
    Optional<EditorKind> kind = type.flatMap(SlideType::editorKind);
    boolean hymn = kind.equals(Optional.of(EditorKind.HYMN));
    // The type's name, hymn rows included (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 3).
    String heading = builder.listName(row);
    LocalDate nextSunday = builder.serviceDate().plusWeeks(1);
    Optional<HymnRowState> hymnState = hymn ? Optional.of(hymnStateOf(row.id())) : Optional.empty();
    return new EditorView(
        row,
        heading,
        kind,
        type.isEmpty(),
        builder.hasTitleField(row),
        type.map(SlideType::titleMaxLength).orElse(OptionalInt.empty()),
        type.filter(t -> t.tags().contains(SettingsCheck.OPENING_PASSAGE_TAG)).isPresent(),
        type.flatMap(SlideType::numberedItems).orElse(false),
        hymn && builder.isHymnGone(row),
        builder.warning(row).map(warning -> text.get("editor.warning", warning)).orElse(""),
        text.get("schedule.date", Dates.display(nextSunday)),
        templateId(),
        // Added 2026-12-30, u5-hymns-and-sharing code-generation, Steps 13 and 14.
        hymnState,
        // A row with a hymn, and no action of its own (R11).
        hymnState.isPresent()
            && !sharingRow.equals(Optional.of(row.id()))
            && (row.hymnId().isPresent() || hymnState.get().isNewHymn()),
        actionLineRow.equals(Optional.of(row.id())) ? actionLine : "");
  }

  /** The presentation id of the template in use, when app.yaml has one. */
  public Optional<String> templateId() {
    return current.app().template(LANGUAGE).map(TemplateRef::presentationId);
  }

  /**
   * A row dragged to a place in the list (W3, FR3.4): {@code dropIndex} is where the drop line was,
   * counted in the list before the move. Saved once.
   */
  public void moveTo(RowId row, int dropIndex) {
    if (refused()) {
      return;
    }
    int from = placeOf(row);
    if (from < 0) {
      return;
    }
    int to = Math.max(0, Math.min(dropIndex, builder.rows().size()));
    int target = to > from ? to - 1 : to;
    if (target == from) {
      return;
    }
    record(
        Optional.empty(),
        () -> {
          for (int at = from; at < target; at++) {
            builder.moveDown(row);
          }
          for (int at = from; at > target; at--) {
            builder.moveUp(row);
          }
        });
    selected = Optional.of(row);
    edited();
  }

  private void edited() {
    changed();
    save();
  }

  // Saving (W5, D3, R13).

  /**
   * One save at a time; a change while one runs gets one more save right after it. Nothing is
   * written while service.json was never read: a change then only brings up "Changes not saved" in
   * the bottom bar, for the rest of the session, with no dialog. Changed 2026-12-25,
   * u4-service-builder code-generation, review-01. A save runs until its end arrives (Changed
   * 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
   */
  private void save() {
    if (closing != null) {
      // While closing only the final save runs (D3).
      return;
    }
    if (serviceNeverRead) {
      // A service.json that was never read is never replaced. No save runs in this session, so
      // saveEnded never clears the line or opens the save-failed dialog (R13).
      saveFailing = true;
      changed();
      return;
    }
    if (savePending) {
      changedSinceSaveStarted = true;
      return;
    }
    ServiceSnapshot snapshot = builder.snapshot();
    // Set first: the end may arrive before run returns, as it does in the tests.
    savePending = true;
    boolean started =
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
    if (!started) {
      savePending = false;
    }
  }

  private void saveEnded(Optional<PortFailure> failure) {
    savePending = false;
    if (closing != null) {
      // The save that ran when the window closed: the final save comes right after it.
      changedSinceSaveStarted = false;
      finalSave();
      return;
    }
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

  // Closing the window (W5 step 4, D3 closing, R31; added 2026-12-25, Step 18).

  /**
   * The window is closed: during a run the quit question first, and Keep making slides changes
   * nothing. Then edits are refused, the final service save runs (after any save already running),
   * then the settings save with the window's size and position, and then the app quits. A failed
   * save is logged and does not stop the quit; the last good file stays (NFR11.1). When
   * service.json was never read there is no final service save. Changed 2026-12-25,
   * u4-service-builder code-generation, review-01. A save whose end has not arrived is still
   * running, so the final save waits for it and runs once (Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes).
   */
  public void close(WindowBounds bounds, Closing host) {
    Objects.requireNonNull(bounds, "bounds");
    Objects.requireNonNull(host, "host");
    if (closing != null) {
      return;
    }
    if (work.isRunning(TaskKind.RUN) && !host.quitAnyway()) {
      return;
    }
    closing = host;
    closingBounds = bounds;
    waitingChecks.clear();
    if (!opened || serviceNeverRead) {
      // The service was never read: there is nothing of the operator's to save, and a
      // service.json that was never read is never replaced.
      settingsSave();
      return;
    }
    if (!savePending) {
      finalSave();
    }
    // Otherwise the running save's end starts the final save (saveEnded).
  }

  private void finalSave() {
    ServiceSnapshot snapshot = builder.snapshot();
    boolean started =
        work.run(
            TaskKind.SERVICE_SAVE,
            context -> {
              store.save(snapshot);
              return null;
            },
            new TaskListener<Void>() {
              @Override
              public void succeeded(Void nothing) {
                settingsSave();
              }

              @Override
              public void failed(PortFailure failure) {
                LOG.warn("final service save failed code={}", failure.code());
                settingsSave();
              }
            });
    if (!started) {
      settingsSave();
    }
  }

  /**
   * The settings save with the window's place, after the final service save (D3). When Settings'
   * own save still runs, the same kind is refused; the window's place is then saved as the next
   * task of the service-save kind, which the final save has just freed. `UserSettings` writes one
   * change at a time, so the two saves never lose each other's change (Changed 2026-12-25, after
   * the code-generation review: the window's place used to go unsaved then).
   */
  private void settingsSave() {
    if (!boundsSave(TaskKind.SETTINGS_SAVE) && !boundsSave(TaskKind.SERVICE_SAVE)) {
      closing.quit();
    }
  }

  private boolean boundsSave(TaskKind kind) {
    WindowBounds bounds = closingBounds;
    return work.run(
        kind,
        context -> {
          settings.saveWindowBounds(bounds);
          return null;
        },
        new TaskListener<Void>() {
          @Override
          public void succeeded(Void nothing) {
            closing.quit();
          }

          @Override
          public void failed(PortFailure failure) {
            LOG.warn("window size not saved code={}", failure.code());
            closing.quit();
          }
        });
  }

  /** True once the window is closing. */
  public boolean closing() {
    return closing != null;
  }

  // Passage checks (W4, D4, R8).

  /** A passage field lost focus: its text is checked, one check at a time. */
  public void passageFieldLeft(RowId row) {
    if (refused()) {
      return;
    }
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

  /**
   * The update check as Settings shows it. Added 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback 4.
   */
  @Override
  public UpdateChecks.Status updateStatus() {
    return new UpdateChecks.Status(updateLine, checkingUpdates);
  }

  /**
   * Tells the watcher the update check's status now and after each change. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 4. Settings watches each time it opens, so
   * the line starts empty; only a check that ends while it is open shows there (Changed 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 15-20). While a check is still running,
   * the line starts with the same "Checking for updates…" the check shows (Changed 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 15-20 follow-up).
   */
  @Override
  public void watchUpdates(Consumer<UpdateChecks.Status> watcher) {
    updateWatcher = Objects.requireNonNull(watcher, "watcher");
    updateLine = checkingUpdates ? text.get("main.checkingUpdates") : "";
    updateWatcher.accept(updateStatus());
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4. */
  @Override
  public void stopWatchingUpdates() {
    updateWatcher = status -> {};
  }

  /**
   * Keeps the update check's line and whether it runs, and tells the watcher. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 4.
   */
  private void updateCheck(String line, boolean running) {
    updateLine = line;
    checkingUpdates = running;
    updateWatcher.accept(updateStatus());
    reloadWatcher.run();
  }

  /**
   * Check for updates (W8): while it runs, Settings says so and its button is off. A check that
   * works takes the "Couldn't check for hymn updates" note off the bottom bar; any other note
   * stays. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
   */
  @Override
  public void checkForUpdates() {
    // Not while Reload all hymns runs: both write the same copy of the library (U5 Step 17).
    if (refused()
        || work.isRunning(TaskKind.CHECK_FOR_UPDATES)
        || work.isRunning(TaskKind.HYMN_RELOAD)) {
      return;
    }
    updateCheck(text.get("main.checkingUpdates"), true);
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
            String line =
                switch (failure.kind()) {
                  case KeyRejected -> text.get("note.newSetupFile");
                  case NeedsAppUpdate -> text.get("note.newerVersion");
                  case ConnectionLost -> text.get("main.connectionLost");
                  default -> text.get("note.couldNotCheckUpdates");
                };
            if (failure.kind() == Kind.ConnectionLost) {
              monitor.reportLost();
            }
            problemCheckEnded(line);
            // Closes the full-download dialog if it was open.
            changed();
            updateCheck(line, false);
          }
        });
  }

  private void downloadStep(boolean running, double progress) {
    downloading = running;
    downloadProgress = progress;
    changed();
  }

  private void updatesChecked(Updated updated) {
    libraryRead(updated.config(), updated.hymns());
    problemCheckEnded("");
    changed();
    updateCheck(
        updated.result().tooNew().isEmpty()
            ? text.get("main.upToDate")
            : text.get("note.newerVersion"),
        false);
    // The copies of the hymn rows may have changed, so save. That is not the operator's change:
    // where service.json was never read it must not bring up "Changes not saved".
    if (!serviceNeverRead) {
      save();
    }
  }

  /**
   * This computer's copy of the library was read again (W8 steps 4 and 6): a changed configuration
   * is used, every hymn row is matched again, and start-up's note that the updates could not be
   * checked goes.
   */
  private void libraryRead(Optional<ConfigurationSnapshot> config, List<Hymn> read) {
    config.ifPresent(
        changedConfig -> {
          builder.configurationChanged(changedConfig);
          current = changedConfig;
        });
    hymns = read;
    builder.matchHymns(hymns);
    // Start-up's note that the updates could not be checked is no longer true (Changed
    // 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
    if (note.equals(text.get("note.couldNotCheckUpdates"))) {
      note = "";
    }
  }

  // Reload all hymns, asked for in Settings (U5 W8, R15; added 2026-12-30, u5-hymns-and-sharing
  // code-generation, Step 17).

  @Override
  public boolean reloadBlocked() {
    return checkingUpdates || sharingRow.isPresent();
  }

  @Override
  public void watchReloadBlocked(Runnable watcher) {
    reloadWatcher = Objects.requireNonNull(watcher, "watcher");
  }

  @Override
  public void stopWatchingReloadBlocked() {
    reloadWatcher = () -> {};
  }

  /** Every edit goes, and undo never brings one back (R14, R15). */
  @Override
  public void hymnsReloaded(Optional<ConfigurationSnapshot> configurationRead, List<Hymn> read) {
    if (refused()) {
      return;
    }
    builder.clearHymnEdits();
    history.clear();
    libraryRead(configurationRead, read);
    changed();
    if (!serviceNeverRead) {
      save();
    }
  }

  // Making slides (W6, R16; D8). The name suggestions (R27) are removed (Changed 2026-12-25,
  // u4-service-builder code-generation, Step 20 feedback 6-8).

  /**
   * Make slides (W6): the service as it is now goes to one {@code RUN} task, and the progress
   * dialog shows the run. Nothing happens while the button is off (R16), so no run starts while a
   * row warns (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11) or
   * while there is nothing to make (Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback 12).
   */
  public void makeSlides() {
    if (!state().makeSlidesEnabled()) {
      return;
    }
    Optional<String> template = current.app().template(LANGUAGE).map(TemplateRef::presentationId);
    if (template.isEmpty()) {
      // app.yaml has no template for the language: a fault in the shared library.
      listener.showError(
          errors.unexpected(),
          errors.supportText(new PortFailure(Kind.Malformed, "CONFIG_NO_TEMPLATE")));
      return;
    }
    ServiceSnapshot service = builder.snapshot();
    ConfigurationSnapshot config = current;
    // The delete-last-week option is read off the Swing thread, inside the task.
    RunRequest built = builder.toRunRequest(service, template.get(), false);
    List<ProgressViewModel.Row> rows = new ArrayList<>();
    for (RowSnapshot row : service.rows()) {
      // Named as in the slide list, with no "✎" for Chinese Monthly Scripture (Changed 2026-12-25,
      // u4-service-builder code-generation, Step 20 feedback 5).
      rows.add(
          new ProgressViewModel.Row(
              row.id(), builder.listName(row), builder.progressSummary(row), row.passage()));
    }
    ProgressViewModel progress =
        new ProgressViewModel(
            rows,
            new ProgressViewModel.Window() {
              @Override
              public void tryAgain() {
                makeSlides();
              }

              @Override
              public void signInAgain() {
                signOutThenSignInAgain();
              }
            },
            errors,
            text);
    listener.openProgress(progress);
    work.run(
        TaskKind.RUN,
        context -> {
          RunRequest request =
              new RunRequest(
                  built.templateId(),
                  built.serviceDate(),
                  built.rows(),
                  settings.deleteLastWeeks());
          ToUi toUi = new ToUi(context, progress);
          runs.create(config).run(request, toUi);
          return toUi.outcome();
        },
        new TaskListener<RunOutcome>() {
          @Override
          public void succeeded(RunOutcome outcome) {
            runEnded(progress, outcome);
          }

          @Override
          public void failed(PortFailure failure) {
            // MakeSlidesRun never throws; this is a failure to build the run.
            runEnded(progress, ToUi.unexpectedEnd(failure.kind()));
          }
        });
    // Make slides is off while the run goes.
    changed();
  }

  /**
   * Sign in again after a sign-in stop (R20, R23): the saved sign-in is removed first, off the
   * Swing thread, because the sign-out waits for any token refresh in flight; when it is done the
   * sign-in-again step opens. The service stays as it is. As U2's slice window did (Changed
   * 2026-12-25, Step 18).
   */
  void signOutThenSignInAgain() {
    if (signingOut || closing != null) {
      return;
    }
    signingOut = true;
    boolean started =
        work.run(
            TaskKind.SIGN_OUT,
            context -> {
              auth.signOut();
              return null;
            },
            new TaskListener<Object>() {
              @Override
              public void succeeded(Object ignored) {
                signedOut();
              }

              @Override
              public void failed(PortFailure failure) {
                // The sign-out is local; the sign-in that follows saves a new sign-in either way.
                signedOut();
              }
            });
    if (!started) {
      signingOut = false;
    }
  }

  private void signedOut() {
    signingOut = false;
    listener.openSignInAgain();
  }

  private void runEnded(ProgressViewModel progress, RunOutcome outcome) {
    progress.runEnded(outcome);
    if (outcome.stopReason().filter(kind -> kind == Kind.ConnectionLost).isPresent()) {
      monitor.reportLost();
    }
    // The status asks to sign in again until that works, or until a run finishes, which has used
    // Google; any other end leaves it as it is (Changed 2026-12-25, u4-service-builder
    // code-generation, Step 20 feedback 4).
    if (outcome.kind() == RunOutcome.Kind.FINISHED) {
      signInNeeded = false;
    } else if (outcome.stopReason().filter(kind -> kind == Kind.SignInExpired).isPresent()) {
      signInNeeded = true;
    }
    changed();
    if (outcome.kind() == RunOutcome.Kind.FINISHED) {
      outcome.link().ifPresent(listener::openLink);
    }
  }

  // What the view shows.

  public State state() {
    if (builder == null) {
      return new State(
          false,
          LocalDate.now(clock),
          "",
          List.of(),
          Optional.empty(),
          "",
          note,
          signInStatus(),
          false,
          0,
          false,
          "");
    }
    List<RowView> rows = new ArrayList<>();
    for (RowSnapshot row : builder.rows()) {
      rows.add(
          new RowView(
              row.id(), builder.listName(row), builder.rowSummary(row), builder.warning(row)));
    }
    boolean empty = opened && rows.isEmpty();
    // A warned row keeps Make slides off, and then only the tooltip says why (Changed 2026-12-25,
    // u4-service-builder code-generation, Step 20 feedback 10-11). So does a service with nothing
    // to make; a warning's words win (Changed 2026-12-25, u4-service-builder code-generation, Step
    // 20 feedback 12).
    boolean ready = opened && closing == null && !rows.isEmpty() && !work.isRunning(TaskKind.RUN);
    boolean warned = rows.stream().anyMatch(row -> row.warning().isPresent());
    boolean nothing = builder.rows().stream().allMatch(builder::makesNoSlides);
    String tip = "";
    if (ready && warned) {
      tip = text.get("main.makeSlidesFix");
    } else if (ready && nothing) {
      tip = text.get("main.makeSlidesNothing");
    }
    return new State(
        opened,
        builder.serviceDate(),
        builder.dateHasPassed() ? text.get("main.datePassed") : "",
        rows,
        selected,
        empty ? text.get("main.emptyService") : "",
        saveFailing ? text.get("main.changesNotSaved") : note,
        signInStatus(),
        downloading,
        downloadProgress,
        ready && !warned && !nothing,
        tip);
  }

  /**
   * Offline wins while the connection is lost. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 4.
   */
  private SignInStatus signInStatus() {
    if (!monitor.isConnected()) {
      return SignInStatus.OFFLINE;
    }
    return signInNeeded ? SignInStatus.SIGN_IN_NEEDED : SignInStatus.SIGNED_IN;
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
    // Another row is selected, however it came to be (U5 R11).
    if (!actionLineRow.equals(selected)) {
      clearActionLine();
    }
    if (listener != null) {
      listener.changed(state());
    }
  }
}
