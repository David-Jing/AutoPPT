package autoppt.core.config;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * One entry of slide-types.yaml (contract C7). The key is the identity of the type; the tags are a
 * property of it: one {@code tag}, or an ordered {@code tags} list for a static type that spans
 * several template slides. The layout kind stays the string as written ({@link LayoutKind#of} maps
 * it).
 *
 * @param titleMaxLength the most characters a title of this type may have, the hymn counter not
 *     counted; at least 1. Optional when read; {@link SettingsCheck} reports it missing for a type
 *     with a {Title} (BR8.4)
 * @param titleSmallScale the scale of a 2-line title: it is written at its {Title} box's template
 *     size times this, rounded down to a whole point; above 0 and at most 1. Optional when read;
 *     {@link SettingsCheck} reports it missing for a type whose title is measured (BR8.4, U3 Q13)
 */
public record SlideType(
    String key,
    List<String> tags,
    String layoutKind,
    Optional<String> editor,
    Optional<String> defaultTitle,
    OptionalInt titleMaxLength,
    OptionalDouble titleSmallScale) {
  public SlideType {
    Objects.requireNonNull(key, "key");
    tags = List.copyOf(tags);
    if (tags.isEmpty()) {
      throw new IllegalArgumentException("a slide type needs a tag");
    }
    Objects.requireNonNull(layoutKind, "layoutKind");
    Objects.requireNonNull(editor, "editor");
    Objects.requireNonNull(defaultTitle, "defaultTitle");
    Objects.requireNonNull(titleMaxLength, "titleMaxLength");
    if (titleMaxLength.isPresent() && titleMaxLength.getAsInt() < 1) {
      throw new IllegalArgumentException("titleMaxLength must be at least 1");
    }
    Objects.requireNonNull(titleSmallScale, "titleSmallScale");
    if (titleSmallScale.isPresent()
        && !(titleSmallScale.getAsDouble() > 0 && titleSmallScale.getAsDouble() <= 1)) {
      throw new IllegalArgumentException("titleSmallScale must be above 0 and at most 1");
    }
  }
}
