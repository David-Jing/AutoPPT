package autoppt.core.model;

import java.util.Objects;
import java.util.Optional;

/**
 * One placeholder in a template slide, such as {@code {Text}}.
 *
 * @param name the placeholder as written, for example "{Text}"
 * @param box the box width, height and font size; empty when the template does not say
 * @param fontFamily the font of the placeholder's text; empty when the template does not say
 */
public record Placeholder(String name, Optional<BoxSize> box, Optional<String> fontFamily) {
  public Placeholder {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(box, "box");
    Objects.requireNonNull(fontFamily, "fontFamily");
  }
}
