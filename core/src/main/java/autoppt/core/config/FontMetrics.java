package autoppt.core.config;

import java.util.Objects;
import java.util.Optional;

/**
 * How a template font renders in Google Slides compared with its measurement font (fonts.yaml's
 * {@code metrics}, contract C7). Both values are optional when read and have no fallback (BR8.1):
 * an absent value is empty here, and {@link SettingsCheck} reports it at Make slides.
 *
 * @param lineHeight the line height as a multiple of the font size (Century Gothic is about 1.23)
 * @param widthScale multiplies the measured width of the text
 */
public record FontMetrics(Optional<Double> lineHeight, Optional<Double> widthScale) {

  /** The most either value may be, to catch a typing error. */
  public static final double MOST = 5;

  /** A font fonts.yaml gives no metrics for: both values are missing. */
  public static final FontMetrics MISSING = new FontMetrics(Optional.empty(), Optional.empty());

  public FontMetrics {
    Objects.requireNonNull(lineHeight, "lineHeight");
    Objects.requireNonNull(widthScale, "widthScale");
    if (lineHeight.isPresent() && !inRange(lineHeight.get())) {
      throw new IllegalArgumentException("line height must be above 0 and at most " + MOST);
    }
    if (widthScale.isPresent() && !inRange(widthScale.get())) {
      throw new IllegalArgumentException("width scale must be above 0 and at most " + MOST);
    }
  }

  private static boolean inRange(double value) {
    return value > 0 && value <= MOST;
  }
}
