package autoppt.core.model;

import java.util.Objects;

/** A stable string for one row of the service (contract C5). */
public record RowId(String value) {
  public RowId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("row id must not be blank");
    }
  }
}
