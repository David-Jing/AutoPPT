package autoppt.core.log;

import autoppt.core.ports.PortFailure;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * The safe text of an exception for the log and the support details (security-design S3): the error
 * code and failure kind, then the class name of each exception in the cause chain and its
 * suppressed exceptions, with their stack frames. No exception message is ever written, because a
 * message can hold a reply body, a secret or passage text.
 */
public final class SafeThrowableFormatter {

  private static final String UNEXPECTED_CODE = "UNEXPECTED";

  /** The safe text of the throwable. */
  public String format(Throwable throwable) {
    StringBuilder out = new StringBuilder();
    PortFailure failure = firstPortFailure(throwable);
    if (failure == null) {
      out.append("code=").append(UNEXPECTED_CODE).append(" kind=Unexpected");
    } else {
      out.append("code=").append(failure.code()).append(" kind=").append(failure.kind());
    }
    out.append('\n');
    Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    append(out, throwable, "", "", seen);
    return out.toString();
  }

  private void append(
      StringBuilder out, Throwable throwable, String label, String indent, Set<Throwable> seen) {
    if (!seen.add(throwable)) {
      out.append(indent).append(label).append("[circular reference]\n");
      return;
    }
    out.append(indent).append(label).append(throwable.getClass().getName()).append('\n');
    for (StackTraceElement frame : throwable.getStackTrace()) {
      out.append(indent).append("\tat ").append(frame).append('\n');
    }
    for (Throwable suppressed : throwable.getSuppressed()) {
      append(out, suppressed, "Suppressed: ", indent + "\t", seen);
    }
    Throwable cause = throwable.getCause();
    if (cause != null) {
      append(out, cause, "Caused by: ", indent, seen);
    }
  }

  private static PortFailure firstPortFailure(Throwable throwable) {
    Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    for (Throwable t = throwable; t != null && seen.add(t); t = t.getCause()) {
      if (t instanceof PortFailure failure) {
        return failure;
      }
    }
    return null;
  }
}
