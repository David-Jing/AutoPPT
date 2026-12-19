package autoppt.core.run;

import autoppt.core.Messages;
import autoppt.core.config.LayoutKind;
import autoppt.core.layout.LayoutException;
import autoppt.core.layout.PassageLayout;
import autoppt.core.log.LogRef;
import autoppt.core.log.SafeThrowableFormatter;
import autoppt.core.model.Passage;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.RowId;
import autoppt.core.model.SlideRef;
import autoppt.core.model.SlidesFile;
import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.time.RetryOnce;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The thin Make slides run with one passage row (functional-spec SM4, W6, R16, R17). The order is:
 * check access and read the template, then fetch and lay out the passage, then copy, clear the
 * copy's speaker notes, write, finish and mark finished. Nothing is written in Drive before the row
 * has a plan. The copy is never retried; clearing the notes and the row write are retried once by
 * {@link RetryOnce}. Writes are not paced (Changed 2026-12-06, simplification).
 *
 * <p>All or nothing (changed 2026-12-06, the developer's decisions): a failure before the copy ends
 * the run as before, with no PPT. Any failure after the copy stops the run, moves the copy to the
 * Trash and says "Couldn't make the slides. Try again. ..." with Try again. Three keep their own
 * message: a lost connection leaves the copy marked in progress, and an expired sign-in and a full
 * Drive still trash it. A failed Trash adds nothing to the message. "Ask the developer for a new
 * setup file." also offers Try again. U4 completes the run.
 */
public final class MakeSlidesRun {

  private static final Logger LOG = LoggerFactory.getLogger(MakeSlidesRun.class);
  private static final Set<Kind> STOPS_THE_RUN =
      Set.of(Kind.ConnectionLost, Kind.SignInExpired, Kind.DriveFull);

  /**
   * What stops the run when a Google call fails: the kinds above plus {@code KeyRejected}, the
   * Google client refused (contract C2). An ESV {@code KeyRejected} stays a row Problem.
   */
  private static final Set<Kind> STOPS_A_GOOGLE_CALL =
      Set.of(Kind.ConnectionLost, Kind.SignInExpired, Kind.DriveFull, Kind.KeyRejected);

  private static final SafeThrowableFormatter SAFE_TEXT = new SafeThrowableFormatter();

  private final TemplateReaderPort reader;
  private final TemplateCopyPort copier;
  private final SlideWriterPort writer;
  private final BibleSource bible;
  private final RetryOnce retry;
  private final PassageLayout layout;

  /** Where each log line goes: the class logger, or a test's list. */
  private final BiConsumer<Level, String> log;

  /** A run over these ports; the notes clear and the row write go through {@code retry}. */
  public MakeSlidesRun(
      TemplateReaderPort reader,
      TemplateCopyPort copier,
      SlideWriterPort writer,
      BibleSource bible,
      RetryOnce retry,
      PassageLayout layout) {
    this(
        reader,
        copier,
        writer,
        bible,
        retry,
        layout,
        (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** A run whose log lines go to {@code log}; for tests, since core tests have no log provider. */
  MakeSlidesRun(
      TemplateReaderPort reader,
      TemplateCopyPort copier,
      SlideWriterPort writer,
      BibleSource bible,
      RetryOnce retry,
      PassageLayout layout,
      BiConsumer<Level, String> log) {
    this.log = log;
    this.reader = reader;
    this.copier = copier;
    this.writer = writer;
    this.bible = bible;
    this.retry = retry;
    this.layout = layout;
  }

  /** A stop: the kind, the plain notice for the status area, and whether to offer Try again. */
  private static final class Stop extends Exception {
    private static final long serialVersionUID = 1L;
    final Kind kind;
    final List<String> notices;
    final boolean tryAgain;

    Stop(Kind kind, List<String> notices) {
      this(kind, notices, notices.contains(Messages.get("run.newSetupFile")));
    }

    Stop(Kind kind, List<String> notices, boolean tryAgain) {
      super(kind.name(), null, false, false);
      this.kind = kind;
      this.notices = notices;
      this.tryAgain = tryAgain;
    }
  }

  /** What one run has done so far. */
  private static final class Attempt {
    SlidesFile copy;
    URI link;
    boolean finished;
    boolean rowEnded;
    boolean ended;
    boolean tryAgain;
  }

  /**
   * Runs one row and reports every event to the listener. It never throws: an unexpected error from
   * an adapter or the layout ends the run STOPPED with {@code Unexpected} (after the copy, as any
   * failure after the copy does), unless the copy was already marked finished, in which case the
   * run ends FINISHED with its link. The row gets exactly one terminal event and {@code runEnded}
   * is sent exactly once.
   */
  public void run(RunRequest request, RunListener listener) {
    RowId row = request.row();
    Attempt attempt = new Attempt();
    log.accept(Level.INFO, startLog(request));
    try {
      log.accept(Level.INFO, "run row start " + rowRef(request));
      listener.rowStarted(row);
      TemplateInfo template = readTemplate(request.templateId(), attempt);
      Optional<PlannedRow> plan = prepare(request, template, listener, attempt);
      if (plan.isEmpty()) {
        end(listener, attempt, finished(attempt), "nothing made");
        return;
      }
      writeAndFinish(request, plan.get(), listener, attempt);
    } catch (Stop stop) {
      stopped(listener, request, attempt, stop);
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run unexpected\n" + SAFE_TEXT.format(e));
      if (attempt.finished) {
        // The copy is already marked finished: the PPT is complete, so the run is not a stop.
        rowEnd(attempt, "run row done " + rowRef(request), () -> listener.rowDone(row));
        end(listener, attempt, finished(Optional.of(attempt.link), List.of()), "finished");
        return;
      }
      Stop stop =
          attempt.copy != null
              ? afterCopy(Kind.Unexpected, attempt)
              : new Stop(Kind.Unexpected, List.of(Messages.get("run.unexpected")));
      stopped(listener, request, attempt, stop);
    }
  }

  private void stopped(RunListener listener, RunRequest request, Attempt attempt, Stop stop) {
    rowSkipped(listener, request, stop.kind, attempt);
    end(
        listener,
        attempt,
        new RunOutcome(
            RunOutcome.Kind.STOPPED,
            Optional.empty(),
            Optional.of(stop.kind),
            stop.notices,
            stop.tryAgain),
        "stopped " + stop.kind);
  }

  private TemplateInfo readTemplate(String templateId, Attempt attempt) throws Stop {
    try {
      reader.checkAccess(templateId);
      return reader.read(templateId);
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run template" + codeKind(failure));
      if (STOPS_A_GOOGLE_CALL.contains(failure.kind())) {
        throw stop(failure.kind(), attempt);
      }
      if (failure.kind() == Kind.TimedOut) {
        // Not a template that is not shared: the generic message, with Try again (item 21).
        throw new Stop(Kind.TimedOut, List.of(Messages.get("run.couldNotMake")), true);
      }
      throw new Stop(failure.kind(), List.of(Messages.get("run.shareTemplate")));
    }
  }

  private Optional<PlannedRow> prepare(
      RunRequest request, TemplateInfo template, RunListener listener, Attempt attempt)
      throws Stop {
    List<Passage> pieces = new ArrayList<>();
    for (String piece : pieces(request.passageField())) {
      try {
        pieces.add(bible.passage(piece));
        log.accept(Level.INFO, passageLog(request.row(), piece) + " ok");
      } catch (PortFailure failure) {
        log.accept(Level.INFO, passageLog(request.row(), piece) + codeKind(failure));
        if (STOPS_THE_RUN.contains(failure.kind())) {
          throw stop(failure.kind(), attempt);
        }
        String reason = passageReason(failure.kind(), piece);
        attempt.tryAgain = reason.equals(Messages.get("run.newSetupFile"));
        problem(listener, request, failure.kind().name(), failure.code(), reason, attempt);
        return Optional.empty();
      }
    }
    try {
      // The slice's one passage row, untitled as in U2; Step 11 lays out each row by its kind.
      PlannedRow plan =
          layout.layout(
              request.row(), LayoutKind.PASSAGE, request.tag(), Optional.empty(), pieces, template);
      log.accept(Level.INFO, "run layout " + rowRef(request) + " slides=" + plan.slides().size());
      return Optional.of(plan);
    } catch (LayoutException e) {
      log.accept(Level.WARN, layoutLog(request, e));
      problem(listener, request, "Layout", e.reason().name(), e.getMessage(), attempt);
      return Optional.empty();
    }
  }

  /** Sends the row's Problem once, with its log line: kind, code and the plain reason. */
  private void problem(
      RunListener listener,
      RunRequest request,
      String kind,
      String code,
      String reason,
      Attempt attempt) {
    rowEnd(
        attempt,
        Level.WARN,
        problemLog(request, kind, code, reason),
        () -> listener.rowProblem(request.row(), reason));
  }

  private void writeAndFinish(
      RunRequest request, PlannedRow plan, RunListener listener, Attempt attempt) throws Stop {
    SlidesFile copy;
    try {
      copy = copier.copyTemplate(request.templateId());
      attempt.copy = copy;
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run copy" + codeKind(failure));
      boolean share = failure.kind() == Kind.AccessDenied || failure.kind() == Kind.NotFound;
      throw new Stop(
          failure.kind(),
          List.of(share ? Messages.get("run.shareTemplate") : stopNotice(failure.kind())));
    }
    try {
      attempt.link = writer.link(copy);
      clearNotes(copy);
      List<SlideRef> written = write(request, copy, plan);
      writer.finish(copy, written);
      writer.markFinished(copy);
      attempt.finished = true;
    } catch (PortFailure failure) {
      throw afterCopy(failure.kind(), attempt);
    }
    rowEnd(attempt, "run row done " + rowRef(request), () -> listener.rowDone(request.row()));
    end(listener, attempt, finished(Optional.of(attempt.link), List.of()), "finished");
  }

  /**
   * Clears the copy's speaker notes before the row write (W6 step 5a), retried once like a row
   * write.
   */
  private void clearNotes(SlidesFile copy) throws PortFailure {
    try {
      retry.run(
          () -> {
            copier.clearNotes(copy);
            return null;
          });
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run notes" + codeKind(failure));
      throw failure;
    }
  }

  private List<SlideRef> write(RunRequest request, SlidesFile copy, PlannedRow plan)
      throws PortFailure {
    try {
      List<SlideRef> written = retry.run(() -> writer.writeRow(copy, plan));
      log.accept(Level.INFO, "run write " + rowRef(request) + " slides=" + written.size());
      return written;
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run write " + rowRef(request) + codeKind(failure));
      throw failure;
    }
  }

  private Stop stop(Kind kind, Attempt attempt) {
    return new Stop(kind, List.of(stopNotice(kind)));
  }

  /**
   * The stop for any failure after the copy (all or nothing, changed 2026-12-06). A lost connection
   * keeps its message and leaves the copy marked in progress; an expired sign-in and a full Drive
   * keep their messages; every other failure gives the generic message with Try again. Except for a
   * lost connection the copy is moved to the Trash, and a failed Trash adds nothing: the copy stays
   * marked in progress.
   */
  private Stop afterCopy(Kind kind, Attempt attempt) {
    if (kind == Kind.ConnectionLost) {
      return stop(kind, attempt);
    }
    try {
      copier.trashCopy(attempt.copy);
      log.accept(Level.INFO, "run copy trashed");
    } catch (PortFailure failure) {
      log.accept(Level.WARN, "run copy trash failed" + codeKind(failure));
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run copy trash failed\n" + SAFE_TEXT.format(e));
    }
    if (kind == Kind.SignInExpired || kind == Kind.DriveFull) {
      return stop(kind, attempt);
    }
    return new Stop(kind, List.of(Messages.get("run.couldNotMake")), true);
  }

  private void rowSkipped(RunListener listener, RunRequest request, Kind kind, Attempt attempt) {
    rowEnd(
        attempt,
        "run row skipped " + rowRef(request) + " kind=" + kind,
        () -> listener.rowSkipped(request.row()));
  }

  private void rowEnd(Attempt attempt, String line, Runnable event) {
    rowEnd(attempt, Level.INFO, line, event);
  }

  /**
   * Sends the row's terminal event once, done, problem or skipped, and logs its line just before.
   * An error inside the listener is logged, never thrown, so it cannot turn a finished run into a
   * stopped one.
   */
  private void rowEnd(Attempt attempt, Level level, String line, Runnable event) {
    if (attempt.rowEnded) {
      return;
    }
    attempt.rowEnded = true;
    log.accept(level, line);
    try {
      event.run();
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run listener failed\n" + SAFE_TEXT.format(e));
    }
  }

  private static String stopNotice(Kind kind) {
    return switch (kind) {
      case ConnectionLost -> Messages.get("run.connectionLost");
      case SignInExpired -> Messages.get("run.signInAgain");
      case DriveFull -> Messages.get("run.driveFull");
      case KeyRejected -> Messages.get("run.newSetupFile");
      default -> Messages.get("run.copyFailed");
    };
  }

  private static String passageReason(Kind kind, String piece) {
    return switch (kind) {
      case NotFound -> Messages.get("run.notFound", piece);
      case TooLarge -> Messages.get("run.tooLarge");
      case RateLimited -> Messages.get("run.rateLimited");
      case KeyRejected -> Messages.get("run.newSetupFile");
      case TimedOut, ServerBusy -> Messages.get("run.passageFailed");
      default -> Messages.get("run.plainProblem");
    };
  }

  // The log lines (functional-spec R3, FR15.4 as changed 2026-12-05). A row line holds the row id
  // and the whole passage field as typed, both through LogRef; a fetch line holds the piece. No
  // line holds passage or verse text, and none holds a secret: LogRef runs the redactor.

  /** {@code run start rows=1 template=<id>}. */
  static String startLog(RunRequest request) {
    return "run start rows=1 template=" + LogRef.clean(request.templateId());
  }

  /** {@code row="<id>" ref="<field as typed>"}, the start of every row line. */
  static String rowRef(RunRequest request) {
    return rowId(request.row()) + " " + LogRef.of(request.passageField());
  }

  /** {@code run passage row="<id>" ref="<piece>"}; the caller adds {@code ok} or the failure. */
  static String passageLog(RowId row, String piece) {
    return "run passage " + rowId(row) + " " + LogRef.of(piece);
  }

  /**
   * {@code row="<id>"}: the row id cleaned and quoted like a typed reference (changed 2026-12-05),
   * so a line break in it cannot start a new log line.
   */
  private static String rowId(RowId row) {
    return "row=" + LogRef.quoted(row.value());
  }

  /**
   * The WARN line for a row Problem: {@code run problem row="<id>" ref="..." kind=<kind>
   * code=<code> reason="<the plain reason>"}. A layout Problem has {@code kind=Layout} and the
   * layout reason code.
   */
  static String problemLog(RunRequest request, String kind, String code, String reason) {
    return "run problem "
        + rowRef(request)
        + " kind="
        + kind
        + " code="
        + code
        + " reason="
        + LogRef.quoted(reason);
  }

  /**
   * The WARN line for a layout failure: {@code run layout cannot-measure row="<id>" ref="..."
   * reason=<CODE>} and the template detail, if any. The plain row message is on the Problem line.
   */
  static String layoutLog(RunRequest request, LayoutException e) {
    String line = "run layout cannot-measure " + rowRef(request) + " reason=" + e.reason().name();
    return e.detail().isEmpty() ? line : line + " " + e.detail();
  }

  private static String codeKind(PortFailure failure) {
    return " code=" + failure.code() + " kind=" + failure.kind();
  }

  /** The pieces of the field, split on a semicolon only (frontend-components form validation). */
  static List<String> pieces(String field) {
    List<String> pieces = new ArrayList<>();
    for (String piece : field.split(";")) {
      if (!piece.isBlank()) {
        pieces.add(piece.strip());
      }
    }
    return pieces;
  }

  private static RunOutcome finished(Optional<URI> link, List<String> notices) {
    return new RunOutcome(RunOutcome.Kind.FINISHED, link, Optional.empty(), notices);
  }

  private static RunOutcome finished(Attempt attempt) {
    return new RunOutcome(
        RunOutcome.Kind.FINISHED, Optional.empty(), Optional.empty(), List.of(), attempt.tryAgain);
  }

  /** Sends runEnded once; an error inside the listener is logged, never thrown. */
  private void end(RunListener listener, Attempt attempt, RunOutcome outcome, String how) {
    if (attempt.ended) {
      return;
    }
    attempt.ended = true;
    log.accept(Level.INFO, "run end outcome=" + outcome.kind() + " how=" + how);
    try {
      listener.runEnded(outcome);
    } catch (RuntimeException e) {
      log.accept(Level.ERROR, "run listener failed\n" + SAFE_TEXT.format(e));
    }
  }
}
