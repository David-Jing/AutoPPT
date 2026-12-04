package autoppt.core.model;

import autoppt.core.ports.PortFailure;
import java.util.Objects;

/** A library file a refresh skipped, with why: {@code Malformed} or {@code NeedsAppUpdate}. */
public record SkippedFile(String path, PortFailure.Kind reason) {
  public SkippedFile {
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(reason, "reason");
  }
}
