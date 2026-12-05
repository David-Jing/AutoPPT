package autoppt.core.run;

import autoppt.core.Messages;
import autoppt.core.layout.LayoutException;
import autoppt.core.layout.PassageLayout;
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
import autoppt.core.time.RetryPolicy;
import autoppt.core.time.WritePacer;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The thin Make slides run with one passage row (functional-spec SM4, W6, R16, R17). The order is:
 * check access and read the template, then fetch and lay out the passage, then copy, clear the
 * copy's speaker notes, write, finish and mark finished. Nothing is written in Drive before the row
 * has a plan. The copy is never retried; clearing the notes and the row write are retried by {@link
 * RetryPolicy}. Every Slides write (notes, row, finish, mark) goes through the {@link WritePacer},
 * once per attempt, with the retry waits outside it. A {@code KeyRejected} from any Google call
 * stops the run with "Ask the developer for a new setup file."; one from the passage service stays
 * a row Problem (contract C2). U4 completes the run.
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
  private final RetryPolicy retry;
  private final WritePacer pacer;
  private final PassageLayout layout;

  /** A run over these ports; writes go through {@code retry} and {@code pacer}. */
  public MakeSlidesRun(
      TemplateReaderPort reader,
      TemplateCopyPort copier,
      SlideWriterPort writer,
      BibleSource bible,
      RetryPolicy retry,
      WritePacer pacer,
      PassageLayout layout) {
    this.reader = reader;
    this.copier = copier;
    this.writer = writer;
    this.bible = bible;
    this.retry = retry;
    this.pacer = pacer;
    this.layout = layout;
  }

  /** A stop: the kind and the plain notice for the status area. */
  private static final class Stop extends Exception {
    private static final long serialVersionUID = 1L;
    final Kind kind;
    final List<String> notices;

    Stop(Kind kind, List<String> notices) {
      super(kind.name(), null, false, false);
      this.kind = kind;
      this.notices = notices;
    }
  }

  /**
   * What one run has done so far. The copy's link is resolved once, right after the copy and before
   * anything irreversible, so no later step and no recovery path calls {@code writer.link} again.
   */
  private static final class Attempt {
    SlidesFile copy;
    URI link;
    boolean finished;
    boolean rowEnded;
    boolean ended;
  }

  /**
   * Runs one row and reports every event to the listener. It never throws: an unexpected error from
   * an adapter or the layout ends the run STOPPED with {@code Unexpected}, unless the copy was
   * already marked finished, in which case the run ends FINISHED with its link. The row gets
   * exactly one terminal event and {@code runEnded} is sent exactly once.
   */
  public void run(RunRequest request, RunListener listener) {
    RowId row = request.row();
    Attempt attempt = new Attempt();
    LOG.info("run start rows=1");
    try {
      listener.rowStarted(row);
      TemplateInfo template = readTemplate(request.templateId(), attempt);
      Optional<PlannedRow> plan = prepare(request, template, listener, attempt);
      if (plan.isEmpty()) {
        end(listener, attempt, finished(Optional.empty(), List.of()), "nothing made");
        return;
      }
      writeAndFinish(request, plan.get(), listener, attempt);
    } catch (Stop stop) {
      rowSkipped(listener, row, attempt);
      end(
          listener,
          attempt,
          new RunOutcome(
              RunOutcome.Kind.STOPPED, Optional.empty(), Optional.of(stop.kind), stop.notices),
          "stopped " + stop.kind);
    } catch (RuntimeException e) {
      LOG.error("run unexpected\n{}", SAFE_TEXT.format(e));
      if (attempt.finished) {
        // The copy is already marked finished: the PPT is complete, so the run is not a stop.
        rowEnd(attempt, () -> listener.rowDone(row));
        end(listener, attempt, finished(Optional.of(attempt.link), List.of()), "finished");
        return;
      }
      List<String> notices = new ArrayList<>();
      notices.add(Messages.get("run.unexpected"));
      if (attempt.copy != null) {
        notices.add(incomplete(attempt));
      }
      rowSkipped(listener, row, attempt);
      end(
          listener,
          attempt,
          new RunOutcome(
              RunOutcome.Kind.STOPPED, Optional.empty(), Optional.of(Kind.Unexpected), notices),
          "stopped Unexpected");
    }
  }

  private TemplateInfo readTemplate(String templateId, Attempt attempt) throws Stop {
    try {
      reader.checkAccess(templateId);
      return reader.read(templateId);
    } catch (PortFailure failure) {
      LOG.warn("run template code={} kind={}", failure.code(), failure.kind());
      if (STOPS_A_GOOGLE_CALL.contains(failure.kind())) {
        throw stop(failure.kind(), attempt);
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
      } catch (PortFailure failure) {
        LOG.info("run passage code={} kind={}", failure.code(), failure.kind());
        if (STOPS_THE_RUN.contains(failure.kind())) {
          throw stop(failure.kind(), attempt);
        }
        String reason = passageReason(failure.kind(), piece);
        rowEnd(attempt, () -> listener.rowProblem(request.row(), reason));
        return Optional.empty();
      }
    }
    try {
      return Optional.of(layout.layout(request.row(), request.tag(), pieces, template));
    } catch (LayoutException e) {
      rowEnd(attempt, () -> listener.rowProblem(request.row(), e.getMessage()));
      return Optional.empty();
    }
  }

  private void writeAndFinish(
      RunRequest request, PlannedRow plan, RunListener listener, Attempt attempt) throws Stop {
    SlidesFile copy;
    try {
      copy = copier.copyTemplate(request.templateId());
      attempt.copy = copy;
    } catch (PortFailure failure) {
      LOG.warn("run copy code={} kind={}", failure.code(), failure.kind());
      boolean share = failure.kind() == Kind.AccessDenied || failure.kind() == Kind.NotFound;
      throw new Stop(
          failure.kind(),
          List.of(share ? Messages.get("run.shareTemplate") : stopNotice(failure.kind())));
    }
    // Resolved once, before the notes, write, finish and mark: a link that cannot be built stops
    // the run while the copy is still marked in progress.
    attempt.link = writer.link(copy);
    clearNotes(copy, attempt);
    List<SlideRef> written;
    try {
      written = retry.run(() -> pacer.run(() -> writer.writeRow(copy, plan)));
    } catch (PortFailure failure) {
      LOG.warn("run write code={} kind={}", failure.code(), failure.kind());
      if (STOPS_A_GOOGLE_CALL.contains(failure.kind())) {
        throw stop(failure.kind(), attempt);
      }
      rowEnd(attempt, () -> listener.rowProblem(request.row(), Messages.get("run.plainProblem")));
      end(
          listener,
          attempt,
          finished(Optional.empty(), List.of(incomplete(attempt))),
          "row failed after copy");
      return;
    }
    try {
      pacer.run(
          () -> {
            writer.finish(copy, written);
            return null;
          });
      pacer.run(
          () -> {
            writer.markFinished(copy);
            return null;
          });
      attempt.finished = true;
    } catch (PortFailure failure) {
      LOG.warn("run finish code={} kind={}", failure.code(), failure.kind());
      throw stop(failure.kind(), attempt);
    }
    rowEnd(attempt, () -> listener.rowDone(request.row()));
    end(listener, attempt, finished(Optional.of(attempt.link), List.of()), "finished");
  }

  /**
   * Clears the copy's speaker notes before the first row write (W6 step 5a, contract C10), retried
   * and paced like a row write. Any failure after the retries stops the run with the copy left in
   * progress and reported as incomplete.
   */
  private void clearNotes(SlidesFile copy, Attempt attempt) throws Stop {
    try {
      retry.run(
          () ->
              pacer.run(
                  () -> {
                    copier.clearNotes(copy);
                    return null;
                  }));
    } catch (PortFailure failure) {
      LOG.warn("run notes code={} kind={}", failure.code(), failure.kind());
      if (STOPS_A_GOOGLE_CALL.contains(failure.kind())) {
        throw stop(failure.kind(), attempt);
      }
      throw new Stop(failure.kind(), List.of(Messages.get("run.notesFailed"), incomplete(attempt)));
    }
  }

  private Stop stop(Kind kind, Attempt attempt) {
    List<String> notices = new ArrayList<>();
    notices.add(stopNotice(kind));
    if (attempt.copy != null) {
      notices.add(incomplete(attempt));
    }
    return new Stop(kind, notices);
  }

  /** The incomplete-copy notice, from the link kept in the attempt; never calls the writer. */
  private static String incomplete(Attempt attempt) {
    return attempt.link == null
        ? Messages.get("run.incompleteCopyNoLink")
        : Messages.get("run.incompleteCopy", attempt.link);
  }

  private static void rowSkipped(RunListener listener, RowId row, Attempt attempt) {
    rowEnd(attempt, () -> listener.rowSkipped(row));
  }

  /**
   * Sends the row's terminal event once: done, problem or skipped. An error inside the listener is
   * logged, never thrown, so it cannot turn a finished run into a stopped one.
   */
  private static void rowEnd(Attempt attempt, Runnable event) {
    if (attempt.rowEnded) {
      return;
    }
    attempt.rowEnded = true;
    try {
      event.run();
    } catch (RuntimeException e) {
      LOG.error("run listener failed\n{}", SAFE_TEXT.format(e));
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

  /** Sends runEnded once; an error inside the listener is logged, never thrown. */
  private static void end(RunListener listener, Attempt attempt, RunOutcome outcome, String how) {
    if (attempt.ended) {
      return;
    }
    attempt.ended = true;
    LOG.info("run end outcome={} how={}", outcome.kind(), how);
    try {
      listener.runEnded(outcome);
    } catch (RuntimeException e) {
      LOG.error("run listener failed\n{}", SAFE_TEXT.format(e));
    }
  }
}
