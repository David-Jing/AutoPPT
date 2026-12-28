package autoppt.core.check;

import java.util.List;
import java.util.Objects;

/**
 * The result of one run of Check template (BR5.4).
 *
 * @param problems every problem found, in the order the report lists them; empty when it passes
 * @param notices the heads-ups, by slide number then tag, which never change the outcome
 */
public record CheckReport(List<Problem> problems, List<Notice> notices, Outcome outcome) {
  public CheckReport {
    problems = List.copyOf(problems);
    notices = List.copyOf(notices);
    Objects.requireNonNull(outcome, "outcome");
  }

  /** The report of a comparison that ran: passed when there is no problem, else failed. */
  static CheckReport compared(List<Problem> problems, List<Notice> notices) {
    return new CheckReport(problems, notices, problems.isEmpty() ? Outcome.PASSED : Outcome.FAILED);
  }

  public enum Outcome {
    PASSED,
    FAILED,
    /**
     * The request, the configuration or the template could not be read, so nothing was compared.
     */
    COULD_NOT_RUN
  }
}
