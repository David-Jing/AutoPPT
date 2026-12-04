package autoppt.core.config;

import java.util.Objects;

/**
 * The values of layout.yaml (contract C7), in points.
 *
 * @param verseGap the space between two paragraphs
 * @param safetyMargin taken off the box height
 * @param sourceIndent the indent of a quote's source line (U3)
 * @param emptyRoleText the text of an empty schedule role (U3)
 */
public record LayoutSettings(
    double verseGap, double safetyMargin, double sourceIndent, String emptyRoleText) {
  public LayoutSettings {
    if (verseGap < 0 || safetyMargin < 0 || sourceIndent < 0) {
      throw new IllegalArgumentException("layout values must not be negative");
    }
    Objects.requireNonNull(emptyRoleText, "emptyRoleText");
  }
}
