package autoppt.core.service;

import java.util.Objects;

/**
 * What a passage check found wrong (functional-spec W4 step 2, R9 item 4): a piece the scripture
 * service could not find, or a passage too long for one request. Added 2026-12-25,
 * u4-service-builder code-generation, Step 10.
 *
 * @param piece the piece not found, as typed; empty for a passage too long
 */
public record PassageProblem(Kind kind, String piece) {

  /** NOT_FOUND or TOO_LARGE. */
  public enum Kind {
    NOT_FOUND,
    TOO_LARGE
  }

  public PassageProblem {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(piece, "piece");
  }

  public static PassageProblem notFound(String piece) {
    return new PassageProblem(Kind.NOT_FOUND, piece);
  }

  public static PassageProblem tooLarge() {
    return new PassageProblem(Kind.TOO_LARGE, "");
  }
}
