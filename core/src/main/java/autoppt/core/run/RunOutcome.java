package autoppt.core.run;

import autoppt.core.ports.PortFailure;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * How a run ended (contract C3).
 *
 * @param link the PPT link; empty for a STOPPED run
 * @param stopReason empty for a FINISHED run
 * @param notices the plain lines for the status area
 * @param tryAgain the status area offers Try again, which runs Make slides again with the same
 *     input (changed 2026-12-06, the developer's decision)
 */
public record RunOutcome(
    Kind kind,
    Optional<URI> link,
    Optional<PortFailure.Kind> stopReason,
    List<String> notices,
    boolean tryAgain) {

  /** FINISHED or STOPPED. */
  public enum Kind {
    /** Every row was handled and the PPT is marked finished. */
    FINISHED,
    /** A stop condition ended the run early. */
    STOPPED
  }

  public RunOutcome {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(link, "link");
    Objects.requireNonNull(stopReason, "stopReason");
    notices = List.copyOf(notices);
  }

  /** An outcome that offers no Try again. */
  public RunOutcome(
      Kind kind, Optional<URI> link, Optional<PortFailure.Kind> stopReason, List<String> notices) {
    this(kind, link, stopReason, notices, false);
  }
}
