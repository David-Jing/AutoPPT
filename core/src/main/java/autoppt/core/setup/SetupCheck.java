package autoppt.core.setup;

import java.util.Objects;

/**
 * The two checks of a setup file (functional-spec W2, R10). The keys are saved only when both
 * passed.
 */
public record SetupCheck(Result scripture, Result library) {

  /** How one check ended. */
  public enum Result {
    PASSED,
    /** The service refused the value: name the part, ask for a new setup file. */
    REJECTED,
    /** The check took too long: check the connection and drop the file in again. */
    TIMED_OUT,
    /** Any other failure. */
    FAILED
  }

  public SetupCheck {
    Objects.requireNonNull(scripture, "scripture");
    Objects.requireNonNull(library, "library");
  }

  public boolean passed() {
    return scripture == Result.PASSED && library == Result.PASSED;
  }
}
