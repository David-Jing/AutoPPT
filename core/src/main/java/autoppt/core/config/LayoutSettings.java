package autoppt.core.config;

import java.util.Objects;

/**
 * The values of layout.yaml (contract C7), in points.
 *
 * @param verseGap the space between two paragraphs, written as each later paragraph's space above
 * @param safetyMargin taken off the box height. The Slides API does not expose a text box's insets,
 *     so this must cover the box's top and bottom inset (3.6 pt each in the v3 template's {@code
 *     {Text}} box, 45700 EMU) plus any measurement error (changed 2026-12-05, manual test)
 * @param sideInset taken off each side of the box width, for the text box's inner padding in Google
 *     Slides; optional in layout.yaml, {@link #DEFAULT_SIDE_INSET} when absent (provisional until
 *     spike S1 measures it with the safety margin)
 * @param sourceIndent the indent of a quote's source line (U3)
 * @param emptyRoleText the text of an empty schedule role (U3)
 * @param referenceRightIndent the reference line's distance from the right edge of the box, written
 *     as its paragraph's indentEnd and taken off its wrap width; optional in layout.yaml, {@link
 *     #DEFAULT_REFERENCE_RIGHT_INDENT} when absent (added 2026-12-05)
 */
public record LayoutSettings(
    double verseGap,
    double safetyMargin,
    double sideInset,
    double sourceIndent,
    String emptyRoleText,
    double referenceRightIndent) {

  /** The reference line's right indent when layout.yaml does not give one. */
  public static final double DEFAULT_REFERENCE_RIGHT_INDENT = 18;

  /** Layout values with the default reference right indent. */
  public LayoutSettings(
      double verseGap,
      double safetyMargin,
      double sideInset,
      double sourceIndent,
      String emptyRoleText) {
    this(
        verseGap,
        safetyMargin,
        sideInset,
        sourceIndent,
        emptyRoleText,
        DEFAULT_REFERENCE_RIGHT_INDENT);
  }

  /** 0.1 inch, Google Slides' usual inner padding on each side of a text box; provisional. */
  public static final double DEFAULT_SIDE_INSET = 7.2;

  public LayoutSettings {
    if (verseGap < 0 || safetyMargin < 0 || sideInset < 0 || sourceIndent < 0) {
      throw new IllegalArgumentException("layout values must not be negative");
    }
    Objects.requireNonNull(emptyRoleText, "emptyRoleText");
  }
}
