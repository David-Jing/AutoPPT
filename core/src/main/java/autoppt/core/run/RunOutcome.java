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
 * @param notices for example a Trash failure, or where an incomplete copy is
 */
public record RunOutcome(
    Kind kind, Optional<URI> link, Optional<PortFailure.Kind> stopReason, List<String> notices) {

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
}
