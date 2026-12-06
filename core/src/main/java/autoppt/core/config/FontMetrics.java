package autoppt.core.config;

import java.util.Objects;
import java.util.Optional;

/**
 * How a template font renders in Google Slides compared with its measurement font (fonts.yaml's
 * optional {@code metrics}, added 2026-12-05; provisional until spike S1 measures them).
 *
 * @param lineHeight the line height as a multiple of the font size; when set it replaces the
 *     measurement font's own line height (Century Gothic is about 1.23, TeX Gyre Adventor 0.92)
 * @param widthScale multiplies the measured width of the text; 1.0 keeps it
 */
public record FontMetrics(Optional<Double> lineHeight, double widthScale) {

  /** The most either value may be, to catch a typing error. */
  public static final double MOST = 5;

  /** The measurement font's own line height and width. */
  public static final FontMetrics MEASURED = new FontMetrics(Optional.empty(), 1.0);

  public FontMetrics {
    Objects.requireNonNull(lineHeight, "lineHeight");
    if (lineHeight.isPresent() && !inRange(lineHeight.get())) {
      throw new IllegalArgumentException("line height must be above 0 and at most " + MOST);
    }
    if (!inRange(widthScale)) {
      throw new IllegalArgumentException("width scale must be above 0 and at most " + MOST);
    }
  }

  private static boolean inRange(double value) {
    return value > 0 && value <= MOST;
  }
}
