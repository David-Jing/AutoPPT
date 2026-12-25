package autoppt.app.run;

import autoppt.app.work.BackgroundWork.TaskContext;
import autoppt.app.work.TaskKind;
import autoppt.core.Messages;
import autoppt.core.model.RowId;
import autoppt.core.ports.PortFailure;
import autoppt.core.run.RunListener;
import autoppt.core.run.RunOutcome;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The run's listener on its background thread (performance-design D8, contract C3): each row event
 * is moved to the UI thread and handed to {@code target} there. The run's end is kept and returned
 * by the task, so it reaches the window through the task's own end, after the {@link TaskKind#RUN}
 * kind is freed (review R8-03). Moved 2026-12-25 from {@code SliceViewModel.ToUi},
 * u4-service-builder code-generation, Step 14; what it does is unchanged.
 */
public final class ToUi implements RunListener {

  private final TaskContext context;
  private final RunListener target;
  private volatile RunOutcome outcome;

  /** Hands each row event to {@code target} on the UI thread; {@code runEnded} is kept. */
  public ToUi(TaskContext context, RunListener target) {
    this.context = Objects.requireNonNull(context, "context");
    this.target = Objects.requireNonNull(target, "target");
  }

  /** The run's end; a stopped, unexpected end if the run sent none. */
  public RunOutcome outcome() {
    RunOutcome sent = outcome;
    return sent != null ? sent : unexpectedEnd(PortFailure.Kind.Unexpected);
  }

  /** A stopped end with the unexpected message, for a run that could not end by itself. */
  public static RunOutcome unexpectedEnd(PortFailure.Kind kind) {
    return new RunOutcome(
        RunOutcome.Kind.STOPPED,
        Optional.empty(),
        Optional.of(kind),
        List.of(Messages.get("run.unexpected")));
  }

  @Override
  public void rowStarted(RowId row) {
    context.toUi(() -> target.rowStarted(row));
  }

  @Override
  public void rowDone(RowId row) {
    context.toUi(() -> target.rowDone(row));
  }

  @Override
  public void rowProblem(RowId row, String plainReason) {
    context.toUi(() -> target.rowProblem(row, plainReason));
  }

  @Override
  public void rowSkipped(RowId row) {
    context.toUi(() -> target.rowSkipped(row));
  }

  @Override
  public void rowToDoInGoogleSlides(RowId row, String instruction) {
    context.toUi(() -> target.rowToDoInGoogleSlides(row, instruction));
  }

  @Override
  public void runEnded(RunOutcome outcome) {
    this.outcome = outcome;
  }
}
