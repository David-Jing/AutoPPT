package autoppt.core.run;

import autoppt.core.model.RowId;

/**
 * Receives the events of a Make slides run (contract C3). Called from the run's background thread;
 * the view moves each event to the Swing thread. It holds no run rules.
 */
public interface RunListener {
  void rowStarted(RowId row);

  void rowDone(RowId row);

  void rowProblem(RowId row, String plainReason);

  /** Only after the run has stopped (FR12.3). */
  void rowSkipped(RowId row);

  /** Chinese Monthly Scripture. */
  void rowToDoInGoogleSlides(RowId row, String instruction);

  void runEnded(RunOutcome outcome);
}
