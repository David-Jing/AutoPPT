package autoppt.core.hymns;

import autoppt.core.ports.PortFailure;
import java.util.Objects;

/**
 * How a hymn action ended (U5 performance-design D2). Added 2026-12-29, u5-hymns-and-sharing
 * code-generation, Step 5.
 */
public sealed interface ShareOutcome {

  /** The hymn was saved; {@code sha} is its new version. */
  record Saved(String sha) implements ShareOutcome {
    public Saved {
      Objects.requireNonNull(sha, "sha");
    }
  }

  /** The new hymn was added under {@code hymnId}. */
  record Added(String hymnId, String sha) implements ShareOutcome {
    public Added {
      Objects.requireNonNull(hymnId, "hymnId");
      Objects.requireNonNull(sha, "sha");
    }
  }

  /** The hymn was deleted. */
  record Deleted() implements ShareOutcome {}

  /** Someone else was first; nothing changed. */
  record Refused() implements ShareOutcome {}

  /** Any other failure; nothing changed. */
  record Failed(PortFailure.Kind kind) implements ShareOutcome {
    public Failed {
      Objects.requireNonNull(kind, "kind");
    }
  }
}
