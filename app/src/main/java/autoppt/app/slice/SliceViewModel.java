package autoppt.app.slice;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskContext;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.Messages;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.TemplateRef;
import autoppt.core.dates.ServiceDate;
import autoppt.core.dates.ServiceDates;
import autoppt.core.model.RowId;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.run.RunListener;
import autoppt.core.run.RunOutcome;
import autoppt.core.run.RunRequest;
import autoppt.core.settings.UserSettings;
import jakarta.inject.Inject;
import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The temporary slice window (functional-spec W6, SM4, R15, R23; frontend-components Q4), with no
 * Swing in it. The Make slides run, the sign-out before Sign in again, and reading the name each
 * run as a {@link BackgroundWork} task, never on the UI thread: the sign-out waits for any token
 * refresh in flight, up to the 30-second call limit. The run's row events are moved to the UI
 * thread as they happen (contract C3); its end arrives as the task's result. Every method runs on
 * the UI thread.
 */
public final class SliceViewModel {

  /** The slide type of the slice's one row (functional-spec W6). */
  static final String SLIDE_TYPE = "bible-passage";

  /** The template language of U2's one template. */
  static final String LANGUAGE = "en";

  static final RowId ROW = new RowId("slice-1");

  /**
   * What the window shows. An empty line is not shown.
   *
   * @param link the PPT link, once a run finished with a slide
   * @param notices the status area's notices, for example a start-up note or the run's stop
   * @param tryAgainShown the run ended with a message that offers Try again (changed 2026-12-06)
   */
  public record State(
      String greeting,
      String passage,
      String fieldWarning,
      boolean running,
      boolean makeSlidesEnabled,
      String rowLine,
      Optional<URI> link,
      List<String> notices,
      boolean signInAgainShown,
      boolean signInAgainEnabled,
      boolean tryAgainShown,
      boolean tryAgainEnabled) {
    public State {
      Objects.requireNonNull(link, "link");
      notices = List.copyOf(notices);
    }
  }

  /** The view and the screen flow, told on the UI thread. */
  public interface Listener {
    void changed(State state);

    /** A run finished with a slide: open the PPT in the default browser (W6 step 8). */
    void openLink(URI link);

    /** Copy link was chosen. */
    void copyLink(URI link);

    /** A run ended: the focus returns to the passage field. */
    void focusPassage();

    /** The sign-out is done: open the sign-in-again screen (M8b). */
    void openSignInAgain();
  }

  private final BackgroundWork work;
  private final RunFactory runs;
  private final GoogleAuthPort auth;
  private final UserSettings settings;
  private final ConnectionMonitor monitor;
  private final UiText text;

  private Listener listener;
  private ConfigurationSnapshot configuration;
  private String greeting = "";
  private String passage = "";
  private String fieldWarning = "";
  private boolean running;
  private String rowLine = "";
  private URI link;
  private final List<String> notices = new ArrayList<>();
  private boolean signInAgainShown;
  private boolean signingOut;
  private boolean tryAgainShown;

  @Inject
  public SliceViewModel(
      BackgroundWork work,
      RunFactory runs,
      GoogleAuthPort auth,
      UserSettings settings,
      ConnectionMonitor monitor,
      UiText text) {
    this.work = work;
    this.runs = runs;
    this.auth = auth;
    this.settings = settings;
    this.monitor = monitor;
    this.text = text;
  }

  /** Opens the window with the configuration and start-up's notes; the name is read off-thread. */
  public void open(Listener viewListener, ConfigurationSnapshot snapshot, List<String> startNotes) {
    this.listener = Objects.requireNonNull(viewListener, "listener");
    this.configuration = Objects.requireNonNull(snapshot, "snapshot");
    notices.clear();
    notices.addAll(startNotes);
    changed();
    work.run(
        TaskKind.LOAD,
        context -> settings.name().orElse(""),
        new TaskListener<String>() {
          @Override
          public void succeeded(String name) {
            greeting = name.isBlank() ? "" : text.get("slice.greeting", name);
            changed();
          }

          @Override
          public void failed(PortFailure failure) {
            // No greeting; the window works without it.
          }
        });
  }

  public State state() {
    return new State(
        greeting,
        passage,
        fieldWarning,
        running,
        !running,
        rowLine,
        Optional.ofNullable(link),
        notices,
        signInAgainShown,
        signInAgainShown && !signingOut && !running,
        tryAgainShown,
        tryAgainShown && !running);
  }

  public void passageChanged(String typed) {
    passage = typed == null ? "" : typed;
    changed();
  }

  /** Make slides (W6 step 1): an empty field shows "Choose a passage" and nothing runs (R15). */
  public void makeSlides() {
    // The previous run's task may still hold the kind after its end (review R8-03).
    if (running || work.isRunning(TaskKind.RUN)) {
      return;
    }
    if (passage.isBlank()) {
      fieldWarning = text.get("slice.choosePassage");
      changed();
      return;
    }
    Optional<RunRequest> request = request();
    if (request.isEmpty()) {
      rowLine = text.get("slice.rowProblem", Messages.get("run.unexpected"));
      changed();
      return;
    }
    running = true;
    fieldWarning = "";
    rowLine = text.get("slice.rowInProgress");
    link = null;
    notices.clear();
    signInAgainShown = false;
    tryAgainShown = false;
    changed();
    boolean started =
        work.run(
            TaskKind.RUN,
            context -> {
              ToUi toUi = new ToUi(context);
              // The option is read here, off the Swing thread (U4 Step 7, until Step 18).
              RunRequest built = request.get();
              RunRequest withOption =
                  new RunRequest(
                      built.templateId(),
                      built.serviceDate(),
                      built.rows(),
                      settings.deleteLastWeeks());
              runs.create(configuration).run(withOption, toUi);
              return toUi.outcome();
            },
            new TaskListener<RunOutcome>() {
              @Override
              public void succeeded(RunOutcome outcome) {
                // Delivered after the kind is freed, so Make slides can start the next run at once.
                runEnded(outcome);
              }

              @Override
              public void failed(PortFailure failure) {
                // MakeSlidesRun never throws; this is a failure to build the run.
                runEnded(
                    new RunOutcome(
                        RunOutcome.Kind.STOPPED,
                        Optional.empty(),
                        Optional.of(failure.kind()),
                        List.of(Messages.get("run.unexpected"))));
              }
            });
    if (!started) {
      running = false;
      changed();
    }
  }

  Optional<RunRequest> request() {
    Optional<String> template =
        configuration.app().template(LANGUAGE).map(TemplateRef::presentationId);
    if (template.isEmpty() || configuration.slideType(SLIDE_TYPE).isEmpty()) {
      return Optional.empty();
    }
    // The slice's one untitled passage row, for the coming Sunday (U3 Step 11).
    ServiceDate date = new ServiceDates(Clock.systemDefaultZone()).today();
    List<RunRequest.Row> rows = new ArrayList<>();
    rows.add(RunRequest.Row.passage(ROW, SLIDE_TYPE, "", passage));
    if (S2Rows.on()) {
      // Developer only: the spike S2 rows (U3 Q15).
      rows.addAll(S2Rows.rows());
    }
    // The delete-last-week option is set when the run starts, off the Swing thread.
    return Optional.of(new RunRequest(template.get(), date, rows, false));
  }

  /**
   * Try again (changed 2026-12-06): the same as Make slides, with what is in the field now. Offered
   * only when the run's end says so.
   */
  public void tryAgain() {
    if (!state().tryAgainEnabled()) {
      return;
    }
    makeSlides();
  }

  /** Copy link: the same checked link that was opened. */
  public void copyLink() {
    if (link != null) {
      listener.copyLink(link);
    }
  }

  /**
   * Sign in again (R23): signs out first, off the UI thread, because the sign-out waits for any
   * token refresh in flight; when it is done the sign-in-again screen opens. The passage stays.
   */
  public void signInAgain() {
    if (!state().signInAgainEnabled()) {
      return;
    }
    signingOut = true;
    changed();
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
                signingOut = false;
                changed();
                listener.openSignInAgain();
              }

              @Override
              public void failed(PortFailure failure) {
                // The sign-out is local; the sign-in that follows saves a new token either way.
                signingOut = false;
                changed();
                listener.openSignInAgain();
              }
            });
    if (!started) {
      signingOut = false;
      changed();
    }
  }

  /** The sign-in-again screen succeeded: back to the window with the passage as it was. */
  public void signedInAgain() {
    signInAgainShown = false;
    notices.clear();
    rowLine = "";
    changed();
    listener.focusPassage();
  }

  private void rowStarted() {
    rowLine = text.get("slice.rowInProgress");
    changed();
  }

  private void rowDone() {
    rowLine = text.get("slice.rowDone");
    changed();
  }

  private void rowProblem(String reason) {
    rowLine = text.get("slice.rowProblem", reason);
    for (String piece : pieces(passage)) {
      if (reason.equals(Messages.get("run.notFound", piece))) {
        fieldWarning = text.get("slice.notFound", reason);
      }
    }
    changed();
  }

  private void rowSkipped() {
    rowLine = text.get("slice.rowSkipped");
    changed();
  }

  private void runEnded(RunOutcome outcome) {
    running = false;
    notices.clear();
    notices.addAll(outcome.notices());
    link = outcome.link().orElse(null);
    Optional<PortFailure.Kind> stop = outcome.stopReason();
    signInAgainShown = stop.filter(kind -> kind == PortFailure.Kind.SignInExpired).isPresent();
    tryAgainShown = outcome.tryAgain();
    if (stop.filter(kind -> kind == PortFailure.Kind.ConnectionLost).isPresent()) {
      monitor.reportLost();
    }
    changed();
    if (link != null) {
      listener.openLink(link);
    }
    listener.focusPassage();
  }

  /** The pieces of the field, split on a semicolon only, as the run sends them. */
  private static List<String> pieces(String field) {
    List<String> pieces = new ArrayList<>();
    for (String piece : field.split(";")) {
      if (!piece.isBlank()) {
        pieces.add(piece.strip());
      }
    }
    return pieces;
  }

  private void changed() {
    if (listener != null) {
      listener.changed(state());
    }
  }

  /**
   * The run's listener on its background thread: each row event is moved to the UI thread. The
   * run's end is kept and returned by the task, so it reaches the window through the task's own
   * end, after the {@link TaskKind#RUN} kind is freed (review R8-03).
   */
  private final class ToUi implements RunListener {
    private final TaskContext context;
    private volatile RunOutcome outcome;

    ToUi(TaskContext context) {
      this.context = context;
    }

    /** The run's end; a stopped, unexpected end if the run sent none. */
    RunOutcome outcome() {
      RunOutcome sent = outcome;
      return sent != null
          ? sent
          : new RunOutcome(
              RunOutcome.Kind.STOPPED,
              Optional.empty(),
              Optional.of(PortFailure.Kind.Unexpected),
              List.of(Messages.get("run.unexpected")));
    }

    @Override
    public void rowStarted(RowId row) {
      context.toUi(SliceViewModel.this::rowStarted);
    }

    @Override
    public void rowDone(RowId row) {
      context.toUi(SliceViewModel.this::rowDone);
    }

    @Override
    public void rowProblem(RowId row, String plainReason) {
      context.toUi(() -> SliceViewModel.this.rowProblem(plainReason));
    }

    @Override
    public void rowSkipped(RowId row) {
      context.toUi(SliceViewModel.this::rowSkipped);
    }

    @Override
    public void rowToDoInGoogleSlides(RowId row, String instruction) {
      // Not used by the slice's passage row (U4).
    }

    @Override
    public void runEnded(RunOutcome outcome) {
      this.outcome = outcome;
    }
  }
}
