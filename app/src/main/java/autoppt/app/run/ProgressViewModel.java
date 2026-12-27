package autoppt.app.run;

import autoppt.app.ui.UiText;
import autoppt.core.errors.ErrorModel;
import autoppt.core.model.RowId;
import autoppt.core.ports.PortFailure;
import autoppt.core.run.RunListener;
import autoppt.core.run.RunOutcome;
import autoppt.core.run.SupportFacts;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The progress dialog of one Make slides run, with no Swing in it (functional-spec R17 to R21,
 * frontend-components ProgressDialog, contract C3, performance-design D8). Added 2026-12-25,
 * u4-service-builder code-generation, Step 14.
 *
 * <p>It runs on the Swing thread only: the row events arrive there through {@link ToUi}, and the
 * end through the run task's end. It keeps each row's state and the outcome, shows the run's own
 * words, and holds no run rules.
 */
public final class ProgressViewModel implements RunListener {

  /**
   * One row of the service, named as the slide list names it: its type's name and its main setting
   * (empty for none, and for Chinese Monthly Scripture, whose "✎" is only the slide list's mark).
   * Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5.
   */
  public record Row(RowId id, String name, String summary, String passageField) {
    public Row {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(summary, "summary");
      Objects.requireNonNull(passageField, "passageField");
    }
  }

  /** A row's state (R17). */
  public enum RowState {
    WAITING(""),
    IN_PROGRESS("\u27f3"),
    DONE("\u2714"),
    PROBLEM("\u26a0"),
    SKIPPED("\u2013"),
    TO_DO("\u270e");

    /** The symbol shown before the word; none for Waiting. */
    public final String symbol;

    RowState(String symbol) {
      this.symbol = symbol;
    }
  }

  /**
   * One line of the row list. Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback 5.
   *
   * @param summary the row's whole main setting, shown at the right of its line and cut there;
   *     empty for none (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback
   *     25)
   * @param detail the Problem's plain reason or the To do instruction; empty otherwise
   */
  public record RowLine(
      RowId id,
      RowState state,
      String symbol,
      String word,
      String name,
      String summary,
      String detail) {}

  /**
   * What the dialog shows. A button that is off is not shown, except Close, which is off during the
   * run (R20).
   *
   * @param firstLine empty while the run goes and after a run that made a PPT (R18, R19)
   * @param nothingToMake the run ended with every row empty, so the first line says that and has no
   *     icon (R37; Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12)
   * @param summaryLines the run's notices, the stop's message left out after a stop (R21)
   */
  public record State(
      boolean running,
      List<RowLine> rows,
      int finishedRows,
      int totalRows,
      String count,
      String firstLine,
      boolean nothingToMake,
      List<String> summaryLines,
      boolean openInBrowser,
      boolean copyLink,
      boolean copySupportDetails,
      boolean openLogFolder,
      boolean tryAgain,
      boolean signInAgain,
      boolean close) {
    public State {
      rows = List.copyOf(rows);
      summaryLines = List.copyOf(summaryLines);
    }
  }

  /** The dialog, told on the Swing thread. */
  public interface Listener {
    void changed(State state);

    /** Open in browser was chosen. */
    void openLink(URI link);

    /** Copy link or Copy details for support was chosen: put the text on the clipboard. */
    void copy(String text);

    /** Open log folder was chosen. */
    void openLogFolder();

    /** The dialog closes: Close, Escape after the run, Try again or Sign in again. */
    void close();
  }

  /** What the main window does for Try again and Sign in again, after the dialog closes. */
  public interface Window {
    /** Make slides again with the service as it is now (R20). */
    void tryAgain();

    /** Opens the sign-in-again step (M8b, R20). */
    void signInAgain();
  }

  private record Line(RowState state, String detail) {}

  private static final String WARNING = "\u26a0 ";

  private final List<Row> rows;
  private final Map<RowId, Line> lines = new LinkedHashMap<>();
  private final Window window;
  private final ErrorModel errors;
  private final UiText text;

  private Listener listener;
  private RunOutcome outcome;

  /** The dialog of a run over these rows, in list order; every row is Waiting at first. */
  public ProgressViewModel(List<Row> rows, Window window, ErrorModel errors, UiText text) {
    this.rows = List.copyOf(rows);
    this.window = Objects.requireNonNull(window, "window");
    this.errors = Objects.requireNonNull(errors, "errors");
    this.text = Objects.requireNonNull(text, "text");
    for (Row row : this.rows) {
      lines.put(row.id(), new Line(RowState.WAITING, ""));
    }
  }

  /** The dialog is shown: it is told the state now and after each change. */
  public void attach(Listener viewListener) {
    listener = Objects.requireNonNull(viewListener, "listener");
    changed();
  }

  public State state() {
    List<RowLine> shown = new ArrayList<>();
    int finished = 0;
    for (Row row : rows) {
      Line line = lines.get(row.id());
      shown.add(
          new RowLine(
              row.id(),
              line.state(),
              line.state().symbol,
              word(line.state()),
              row.name(),
              row.summary(),
              line.detail()));
      if (line.state() != RowState.WAITING && line.state() != RowState.IN_PROGRESS) {
        finished++;
      }
    }
    String count = text.get("progress.count", finished, rows.size());
    if (outcome == null) {
      return new State(
          true,
          shown,
          finished,
          rows.size(),
          count,
          "",
          false,
          List.of(),
          false,
          false,
          false,
          false,
          false,
          false,
          false);
    }
    boolean stopped = outcome.kind() == RunOutcome.Kind.STOPPED;
    boolean made = outcome.link().isPresent();
    List<String> notices = outcome.notices();
    String firstLine = "";
    List<String> summary = notices;
    // A finished run with no PPT and no Problem row had nothing to make (R37, contract C3; Added
    // 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12).
    boolean nothingToMake =
        !stopped && !made && shown.stream().noneMatch(line -> line.state() == RowState.PROBLEM);
    if (stopped) {
      // The stop's message shows only in the first line (R21).
      firstLine = text.get("progress.stopped", notices.isEmpty() ? "" : plain(notices.getFirst()));
      summary = notices.isEmpty() ? List.of() : notices.subList(1, notices.size());
    } else if (nothingToMake) {
      firstLine = text.get("progress.nothingToMake");
    } else if (!made) {
      firstLine = text.get("progress.noSlides");
    }
    return new State(
        false,
        shown,
        finished,
        rows.size(),
        count,
        firstLine,
        nothingToMake,
        summary,
        made,
        made,
        stopped,
        stopped,
        outcome.tryAgain(),
        outcome.stopReason().filter(kind -> kind == PortFailure.Kind.SignInExpired).isPresent(),
        true);
  }

  // The run's events, on the Swing thread (contract C3).

  @Override
  public void rowStarted(RowId row) {
    set(row, RowState.IN_PROGRESS, "");
  }

  @Override
  public void rowDone(RowId row) {
    set(row, RowState.DONE, "");
  }

  @Override
  public void rowProblem(RowId row, String plainReason) {
    set(row, RowState.PROBLEM, plainReason);
  }

  @Override
  public void rowSkipped(RowId row) {
    set(row, RowState.SKIPPED, "");
  }

  @Override
  public void rowToDoInGoogleSlides(RowId row, String instruction) {
    set(row, RowState.TO_DO, instruction);
  }

  @Override
  public void runEnded(RunOutcome ended) {
    outcome = Objects.requireNonNull(ended, "outcome");
    changed();
  }

  // The buttons (R20). Each does nothing while it is off.

  public void openInBrowser() {
    if (state().openInBrowser()) {
      listener.openLink(outcome.link().get());
    }
  }

  public void copyLink() {
    if (state().copyLink()) {
      listener.copy(outcome.link().get().toString());
    }
  }

  /** The support text of R26, from the run's facts and the row they name. */
  public void copySupportDetails() {
    if (state().copySupportDetails()) {
      listener.copy(supportText());
    }
  }

  String supportText() {
    SupportFacts facts =
        outcome
            .support()
            .orElseGet(
                () ->
                    new SupportFacts(
                        ErrorModel.UNEXPECTED, "", Optional.empty(), Optional.empty()));
    Optional<ErrorModel.AffectedRow> affected =
        facts
            .row()
            .flatMap(id -> rows.stream().filter(row -> row.id().equals(id)).findFirst())
            .map(row -> new ErrorModel.AffectedRow(row.name(), row.summary(), row.passageField()));
    return errors.supportText(facts, affected);
  }

  public void openLogFolder() {
    if (state().openLogFolder()) {
      listener.openLogFolder();
    }
  }

  /** Try again: the dialog closes and the main window makes slides again (R20). */
  public void tryAgain() {
    if (state().tryAgain()) {
      listener.close();
      window.tryAgain();
    }
  }

  /** Sign in again: the dialog closes and the sign-in-again step opens (R20). */
  public void signInAgain() {
    if (state().signInAgain()) {
      listener.close();
      window.signInAgain();
    }
  }

  /** Close, or Escape: nothing while the run goes (R20). */
  public void close() {
    if (state().close()) {
      listener.close();
    }
  }

  /**
   * The stop's message without its own leading warning sign, since the first line has one (R19: "⚠
   * The run stopped: Please sign in with Google again.").
   */
  private static String plain(String message) {
    return message.startsWith(WARNING) ? message.substring(WARNING.length()) : message;
  }

  private void set(RowId row, RowState state, String detail) {
    if (lines.containsKey(row)) {
      lines.put(row, new Line(state, detail));
      changed();
    }
  }

  private String word(RowState state) {
    return switch (state) {
      case WAITING -> text.get("progress.waiting");
      case IN_PROGRESS -> text.get("progress.inProgress");
      case DONE -> text.get("progress.done");
      case PROBLEM -> text.get("progress.problem");
      case SKIPPED -> text.get("progress.skipped");
      case TO_DO -> text.get("progress.toDo");
    };
  }

  private void changed() {
    if (listener != null) {
      listener.changed(state());
    }
  }
}
