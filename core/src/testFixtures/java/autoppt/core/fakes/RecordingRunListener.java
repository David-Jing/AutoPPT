package autoppt.core.fakes;

import autoppt.core.model.RowId;
import autoppt.core.run.RunListener;
import autoppt.core.run.RunOutcome;
import java.util.ArrayList;
import java.util.List;

/** Records every run event as a line, for example "problem r1 We couldn't find 'X'". */
public final class RecordingRunListener implements RunListener {

  private final List<String> events = new ArrayList<>();
  private RunOutcome outcome;

  public synchronized List<String> events() {
    return List.copyOf(events);
  }

  public synchronized RunOutcome outcome() {
    return outcome;
  }

  @Override
  public synchronized void rowStarted(RowId row) {
    events.add("started " + row.value());
  }

  @Override
  public synchronized void rowDone(RowId row) {
    events.add("done " + row.value());
  }

  @Override
  public synchronized void rowProblem(RowId row, String plainReason) {
    events.add("problem " + row.value() + " " + plainReason);
  }

  @Override
  public synchronized void rowSkipped(RowId row) {
    events.add("skipped " + row.value());
  }

  @Override
  public synchronized void rowToDoInGoogleSlides(RowId row, String instruction) {
    events.add("todo " + row.value() + " " + instruction);
  }

  @Override
  public synchronized void runEnded(RunOutcome runOutcome) {
    events.add("ended " + runOutcome.kind());
    outcome = runOutcome;
  }
}
