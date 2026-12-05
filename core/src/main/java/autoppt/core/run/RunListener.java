package autoppt.core.run;

import autoppt.core.model.RowId;

/**
 * Receives the events of a Make slides run (contract C3). Called from the run's background thread;
 * the view moves each event to the Swing thread. It holds no run rules.
 */
public interface RunListener {
  /** The run has started work on this row. */
  void rowStarted(RowId row);

  /** This row's slides are written. */
  void rowDone(RowId row);

  /** This row failed; {@code plainReason} is the plain line shown beside it. */
  void rowProblem(RowId row, String plainReason);

  /** Only after the run has stopped (FR12.3). */
  void rowSkipped(RowId row);

  /** Chinese Monthly Scripture. */
  void rowToDoInGoogleSlides(RowId row, String instruction);

  /** The last event of a run: how it ended. */
  void runEnded(RunOutcome outcome);
}
