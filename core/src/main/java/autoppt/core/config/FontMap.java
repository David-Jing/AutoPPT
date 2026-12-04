package autoppt.core.config;

import java.util.Map;
import java.util.Optional;

/**
 * The fonts.yaml map from a font used in a placeholder box to its measurement font (C7, FR13.4).
 */
public record FontMap(Map<String, String> fonts) {
  public FontMap {
    fonts = Map.copyOf(fonts);
  }

  /** The measurement font for the font, if fonts.yaml has one. */
  public Optional<String> measurementFont(String family) {
    return Optional.ofNullable(fonts.get(family));
  }
}
