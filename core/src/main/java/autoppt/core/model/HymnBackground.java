package autoppt.core.model;

import java.util.Objects;

/** One slide of the hymn-background pool: its index within the pool, from 0 (contract C5, C10). */
public record HymnBackground(int index, String objectId) {
  public HymnBackground {
    Objects.requireNonNull(objectId, "objectId");
    if (index < 0) {
      throw new IllegalArgumentException("index must not be negative");
    }
  }
}
