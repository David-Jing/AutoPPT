package autoppt.core.run;

import autoppt.core.model.RowId;
import java.util.Objects;
import java.util.Optional;

/**
 * A stopped run's part of "Copy details for support". Fixed fields only: never an exception
 * message, a stack trace or typed text. {@code ErrorModel} adds the version, the operating system
 * and the Java version, and takes the row's name and passage field from the service by its id.
 *
 * @param errorCode {@code PortFailure.code()}, {@link #UNEXPECTED} for any other exception, or the
 *     run's own code when nothing failed or was thrown (for example {@code SETTING_MISSING})
 * @param exceptionClass the caught exception's class name; empty when the run stopped by its own
 *     rule
 * @param row the row being checked or written when the run stopped, when there was one
 * @param canonicalReference the reference ESV returned for that row, when the run had fetched it
 */
public record SupportFacts(
    String errorCode,
    String exceptionClass,
    Optional<RowId> row,
    Optional<String> canonicalReference) {

  /** The code of any failure that is not a port failure. */
  public static final String UNEXPECTED = "UNEXPECTED";

  public SupportFacts {
    Objects.requireNonNull(errorCode, "errorCode");
    Objects.requireNonNull(exceptionClass, "exceptionClass");
    Objects.requireNonNull(row, "row");
    Objects.requireNonNull(canonicalReference, "canonicalReference");
  }
}
