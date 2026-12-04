package autoppt.core.config;

import java.util.Objects;

/**
 * The values of layout.yaml (contract C7), in points.
 *
 * @param verseGap the space between two paragraphs
 * @param safetyMargin taken off the box height
 * @param sideInset taken off each side of the box width, for the text box's inner padding in Google
 *     Slides; optional in layout.yaml, {@link #DEFAULT_SIDE_INSET} when absent (provisional until
 *     spike S1 measures it with the safety margin)
 * @param sourceIndent the indent of a quote's source line (U3)
 * @param emptyRoleText the text of an empty schedule role (U3)
 */
public record LayoutSettings(
    double verseGap,
    double safetyMargin,
    double sideInset,
    double sourceIndent,
    String emptyRoleText) {

  /** 0.1 inch, Google Slides' usual inner padding on each side of a text box; provisional. */
  public static final double DEFAULT_SIDE_INSET = 7.2;

  public LayoutSettings {
    if (verseGap < 0 || safetyMargin < 0 || sideInset < 0 || sourceIndent < 0) {
      throw new IllegalArgumentException("layout values must not be negative");
    }
    Objects.requireNonNull(emptyRoleText, "emptyRoleText");
  }
}
