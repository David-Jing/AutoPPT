package autoppt.core.run;

import autoppt.core.Messages;
import autoppt.core.layout.LayoutException;
import autoppt.core.layout.PassageLayout;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The thin Make slides run with one passage row (functional-spec SM4, W6, R16, R17). The order is:
 * check access and read the template, then fetch and lay out the passage, then copy, write, finish
 * and mark finished. Nothing is written in Drive before the row has a plan. The copy is never
 * retried; the row write is retried by {@link RetryPolicy}. U4 completes the run.
 */
public final class MakeSlidesRun {

  private static final Logger LOG = LoggerFactory.getLogger(MakeSlidesRun.class);
  private static final Set<Kind> STOPS_THE_RUN =
      Set.of(Kind.ConnectionLost, Kind.SignInExpired, Kind.DriveFull);

  private final TemplateReaderPort reader;
  private final TemplateCopyPort copier;
  private final SlideWriterPort writer;
  private final BibleSource bible;
  private final RetryPolicy retry;
  private final PassageLayout layout;

  public MakeSlidesRun(
      TemplateReaderPort reader,
      TemplateCopyPort copier,
      SlideWriterPort writer,
      BibleSource bible,
      RetryPolicy retry,
      PassageLayout layout) {
    this.reader = reader;
    this.copier = copier;
    this.writer = writer;
    this.bible = bible;
    this.retry = retry;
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

  /** Runs one row and reports every event to the listener; it never throws. */
  public void run(RunRequest request, RunListener listener) {
    RowId row = request.row();
    LOG.info("run start rows=1");
    listener.rowStarted(row);
    try {
      TemplateInfo template = readTemplate(request.templateId());
      Optional<PlannedRow> plan = prepare(request, template, listener);
      if (plan.isEmpty()) {
        end(listener, finished(Optional.empty(), List.of()), "nothing made");
        return;
      }
      writeAndFinish(request, plan.get(), listener);
    } catch (Stop stop) {
      listener.rowSkipped(row);
      end(
          listener,
          new RunOutcome(
              RunOutcome.Kind.STOPPED, Optional.empty(), Optional.of(stop.kind), stop.notices),
          "stopped " + stop.kind);
    }
  }

  private TemplateInfo readTemplate(String templateId) throws Stop {
    try {
      reader.checkAccess(templateId);
      return reader.read(templateId);
    } catch (PortFailure failure) {
      LOG.warn("run template code={} kind={}", failure.code(), failure.kind());
      if (STOPS_THE_RUN.contains(failure.kind())) {
        throw stop(failure.kind(), Optional.empty());
      }
      throw new Stop(failure.kind(), List.of(Messages.get("run.shareTemplate")));
    }
  }

  private Optional<PlannedRow> prepare(
      RunRequest request, TemplateInfo template, RunListener listener) throws Stop {
    List<Passage> pieces = new ArrayList<>();
    for (String piece : pieces(request.passageField())) {
      try {
        pieces.add(bible.passage(piece));
      } catch (PortFailure failure) {
        LOG.info("run passage code={} kind={}", failure.code(), failure.kind());
        if (STOPS_THE_RUN.contains(failure.kind())) {
          throw stop(failure.kind(), Optional.empty());
        }
        listener.rowProblem(request.row(), passageReason(failure.kind(), piece));
        return Optional.empty();
      }
    }
    try {
      return Optional.of(layout.layout(request.row(), request.tag(), pieces, template));
    } catch (LayoutException e) {
      listener.rowProblem(request.row(), e.getMessage());
      return Optional.empty();
    }
  }

  private void writeAndFinish(RunRequest request, PlannedRow plan, RunListener listener)
      throws Stop {
    SlidesFile copy;
    try {
      copy = copier.copyTemplate(request.templateId());
    } catch (PortFailure failure) {
      LOG.warn("run copy code={} kind={}", failure.code(), failure.kind());
      boolean share = failure.kind() == Kind.AccessDenied || failure.kind() == Kind.NotFound;
      throw new Stop(
          failure.kind(),
          List.of(share ? Messages.get("run.shareTemplate") : stopNotice(failure.kind())));
    }
    List<SlideRef> written;
    try {
      written = retry.run(() -> writer.writeRow(copy, plan));
    } catch (PortFailure failure) {
      LOG.warn("run write code={} kind={}", failure.code(), failure.kind());
      if (STOPS_THE_RUN.contains(failure.kind())) {
        throw stop(failure.kind(), Optional.of(copy));
      }
      listener.rowProblem(request.row(), Messages.get("run.plainProblem"));
      end(listener, finished(Optional.empty(), List.of(incomplete(copy))), "row failed after copy");
      return;
    }
    try {
      writer.finish(copy, written);
      writer.markFinished(copy);
    } catch (PortFailure failure) {
      LOG.warn("run finish code={} kind={}", failure.code(), failure.kind());
      throw stop(failure.kind(), Optional.of(copy));
    }
    listener.rowDone(request.row());
    end(listener, finished(Optional.of(writer.link(copy)), List.of()), "finished");
  }

  private Stop stop(Kind kind, Optional<SlidesFile> copy) {
    List<String> notices = new ArrayList<>();
    notices.add(stopNotice(kind));
    copy.ifPresent(c -> notices.add(incomplete(c)));
    return new Stop(kind, notices);
  }

  private String incomplete(SlidesFile copy) {
    return Messages.get("run.incompleteCopy", writer.link(copy));
  }

  private static String stopNotice(Kind kind) {
    return switch (kind) {
      case ConnectionLost -> Messages.get("run.connectionLost");
      case SignInExpired -> Messages.get("run.signInAgain");
      case DriveFull -> Messages.get("run.driveFull");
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

  private static RunOutcome finished(Optional<java.net.URI> link, List<String> notices) {
    return new RunOutcome(RunOutcome.Kind.FINISHED, link, Optional.empty(), notices);
  }

  private static void end(RunListener listener, RunOutcome outcome, String how) {
    LOG.info("run end outcome={} how={}", outcome.kind(), how);
    listener.runEnded(outcome);
  }
}
