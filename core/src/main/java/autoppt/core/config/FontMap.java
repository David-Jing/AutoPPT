package autoppt.core.config;

import java.util.Map;
import java.util.Optional;

/**
 * The fonts.yaml map from a font used in a placeholder box to its measurement font (C7, FR13.4),
 * and the metrics of each font (added 2026-12-05; no fallback since U3, BR8.1).
 *
 * @param fonts the measurement font of each template font
 * @param metrics the metrics of a template font, for the fonts that have them; every key is also a
 *     key of {@code fonts}
 */
public record FontMap(Map<String, String> fonts, Map<String, FontMetrics> metrics) {
  public FontMap {
    fonts = Map.copyOf(fonts);
    metrics = Map.copyOf(metrics);
    if (!fonts.keySet().containsAll(metrics.keySet())) {
      throw new IllegalArgumentException("metrics for a font with no measurement font");
    }
  }

  /** A map with no metrics. */
  public FontMap(Map<String, String> fonts) {
    this(fonts, Map.of());
  }

  /** The measurement font for the font, if fonts.yaml has one. */
  public Optional<String> measurementFont(String family) {
    return Optional.ofNullable(fonts.get(family));
  }

  /** The font's metrics, or {@link FontMetrics#MISSING} when fonts.yaml gives none. */
  public FontMetrics metrics(String family) {
    return metrics.getOrDefault(family, FontMetrics.MISSING);
  }
}
