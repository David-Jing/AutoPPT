package autoppt.core.model;

import java.util.Objects;

/**
 * A style over the characters {@code start} (inclusive) to {@code end} (exclusive) of one
 * placeholder's text (contract C4).
 */
public record StyledRange(String placeholder, int start, int end, Style style) {
  public StyledRange {
    Objects.requireNonNull(placeholder, "placeholder");
    Objects.requireNonNull(style, "style");
    if (start < 0 || end < start) {
      throw new IllegalArgumentException("bad range " + start + ".." + end);
    }
  }
}
