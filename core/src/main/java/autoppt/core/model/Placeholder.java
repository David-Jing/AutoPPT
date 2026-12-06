package autoppt.core.model;

import java.util.Objects;
import java.util.Optional;

/**
 * One placeholder in a template slide, such as {@code {Text}}, with the style its text has once the
 * template's inheritance is applied (the template reader resolves it).
 *
 * @param name the placeholder as written, for example "{Text}"
 * @param box the box width, height and font size; empty when the template does not say
 * @param fontFamily the font of the placeholder's text; empty when the template does not say
 * @param bold whether the placeholder's text is bold; false when the template does not say
 */
public record Placeholder(
    String name, Optional<BoxSize> box, Optional<String> fontFamily, boolean bold) {
  public Placeholder {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(box, "box");
    Objects.requireNonNull(fontFamily, "fontFamily");
  }

  /** A placeholder whose text is not bold. */
  public Placeholder(String name, Optional<BoxSize> box, Optional<String> fontFamily) {
    this(name, box, fontFamily, false);
  }
}
